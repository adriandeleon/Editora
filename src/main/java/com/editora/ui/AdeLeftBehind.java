package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.diff.BoundedDiff;
import com.editora.todo.TodoMatch;
import com.editora.todo.TodoPattern;
import com.editora.todo.TodoPatterns;
import com.editora.todo.TodoScanner;
import com.github.difflib.patch.AbstractDelta;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Left behind (T8 of docs/ade-ide-tools.md): the TODO, FIXME and XXX comments and the skipped tests ({@code @Disabled},
 * {@code @Ignore}, {@code it.skip(}, {@code pytest.skip(} and the like) that a session's agent <em>added</em>, so the
 * ship track can say so before Commit. A line counts only when the agent's changes added it: each file is compared with
 * its text before the first kept turn that wrote it ({@link AgentChangeSets#sessionBefore}), so a TODO the file already
 * had is not listed, and neither is one the change only moved or re-indented (its text is among the lines the change
 * took out). It warns only and never stops a commit (D6). Pure, but for {@link #read}.
 */
final class AdeLeftBehind {

    private AdeLeftBehind() {}

    /** The thread a scan runs on ({@link com.editora.perf.OffFx#then}). */
    static final String SITE = "AdeLeftBehind.scan";

    /** The most rows a scan returns: a session that added more has bigger problems than this list. */
    static final int MAX_ITEMS = 200;

    /** The largest file read for a scan; a larger one is left out (the Diff pane shows its change anyway). */
    static final long MAX_FILE_BYTES = 4L * 1024 * 1024;

    /** The most characters of a line a row keeps. */
    static final int MAX_TEXT = 160;

    /**
     * One line left behind: {@code file} at {@code line} and {@code col} (both 1-based), the {@code marker} found there
     * ("TODO", "FIXME", "XXX", "@Disabled", "it.skip(") and the line's text, stripped and cut at {@link #MAX_TEXT}.
     */
    record Item(Path file, int line, int col, String marker, String text) {}

    /** The comment keywords that count: TODO, FIXME and XXX, as the TODO tool window matches them (whole word, case). */
    static final Set<String> KEYWORDS = Set.of("TODO", "FIXME", "XXX");

    private static final List<TodoPatterns.Compiled> COMMENTS = comments();

    private static List<TodoPatterns.Compiled> comments() {
        List<TodoPattern> kept = new ArrayList<>();
        for (TodoPattern p : TodoPatterns.defaults()) {
            if (KEYWORDS.contains(p.getName())) {
                kept.add(p);
            }
        }
        return TodoPatterns.compile(kept);
    }

    /**
     * The test skips that count, per language: JUnit's {@code @Disabled} and {@code @Ignore}; pytest's and unittest's
     * skips; Jest, Mocha, Vitest and Jasmine's {@code .skip(} and {@code x}-prefixed blocks; Go's {@code t.Skip(};
     * Rust's {@code #[ignore]}. Case-sensitive.
     */
    private static final List<Pattern> SKIPS = List.of(
            Pattern.compile("@Disabled(?:If|On|For)?\\w*\\b"),
            Pattern.compile("@Ignore\\b"),
            Pattern.compile("@pytest\\.mark\\.(?:skip|skipif|xfail)\\b"),
            Pattern.compile("@unittest\\.(?:skip|skipIf|skipUnless|expectedFailure)\\b"),
            Pattern.compile("\\bpytest\\.skip\\s*\\("),
            Pattern.compile("\\.skipTest\\s*\\("),
            Pattern.compile("\\b(?:it|test|describe|context|suite|specify)\\.skip\\s*\\("),
            Pattern.compile("\\bx(?:it|test|describe|context|specify)\\s*\\("),
            Pattern.compile("\\bt\\.Skip(?:f|Now)?\\s*\\("),
            Pattern.compile("#\\[ignore\\b"));

    /**
     * What {@code line} holds that counts as left behind, or null: a comment keyword ({@link #KEYWORDS}), else a test
     * skip (the first on the line). Pure.
     */
    static @Nullable Found find(String line) {
        List<TodoMatch> hits = TodoScanner.scan(line, COMMENTS);
        if (!hits.isEmpty()) {
            TodoMatch first = hits.get(0);
            return new Found(first.patternName(), first.col());
        }
        Found best = null;
        for (Pattern p : SKIPS) {
            Matcher m = p.matcher(line);
            if (m.find() && (best == null || m.start() + 1 < best.col())) {
                best = new Found(m.group().replaceAll("\\s+", ""), m.start() + 1);
            }
        }
        return best;
    }

    /** A marker found on a line, at {@code col} (1-based). */
    record Found(String marker, int col) {}

    /**
     * The lines of {@code now} that {@code file}'s change from {@code before} (null: the change created it) added and
     * that hold a marker ({@link #find}), in order. A line whose stripped text is also among the lines the change took
     * out was moved or re-indented, not added, and is left out. Pure.
     */
    static List<Item> added(Path file, @Nullable String before, String now) {
        List<String> old = AdeHunks.lines(before == null ? "" : before);
        List<String> next = AdeHunks.lines(now);
        List<Item> out = new ArrayList<>();
        List<AbstractDelta<String>> deltas =
                BoundedDiff.orChangedMiddle(old, next).getDeltas();
        Map<String, Integer> removed = new HashMap<>();
        for (AbstractDelta<String> d : deltas) {
            for (String line : d.getSource().getLines()) {
                removed.merge(line.strip(), 1, Integer::sum);
            }
        }
        for (AbstractDelta<String> d : deltas) {
            int at = d.getTarget().getPosition();
            List<String> lines = d.getTarget().getLines();
            for (int i = 0; i < lines.size(); i++) {
                String raw = lines.get(i);
                String text = raw.endsWith("\n") ? raw.substring(0, raw.length() - 1) : raw;
                Found found = find(text);
                if (found == null) {
                    continue;
                }
                Integer moved = removed.get(text.strip());
                if (moved != null) { // the same line went out elsewhere: moved or re-indented, not new
                    if (moved == 1) {
                        removed.remove(text.strip());
                    } else {
                        removed.put(text.strip(), moved - 1);
                    }
                    continue;
                }
                out.add(new Item(file, at + i + 1, found.col(), found.marker(), cut(text.strip())));
            }
        }
        return out;
    }

    /**
     * Every line left behind in the files of {@code before} (each file's text before the session's first change to it;
     * null: the session created it), their texts now read by {@code read} (null: the file is gone). Files in the
     * order given, at most {@link #MAX_ITEMS} rows. Pure.
     */
    static List<Item> scan(Map<Path, @Nullable String> before, Function<Path, @Nullable String> read) {
        List<Item> out = new ArrayList<>();
        for (Map.Entry<Path, @Nullable String> e : before.entrySet()) {
            String now = read.apply(e.getKey());
            if (now == null) {
                continue;
            }
            for (Item item : added(e.getKey(), e.getValue(), now)) {
                if (out.size() >= MAX_ITEMS) {
                    return out;
                }
                out.add(item);
            }
        }
        return out;
    }

    /** {@link #scan} of {@code changes}' files as they are on disk now. Off the FX thread: it reads files. */
    static List<Item> scan(@Nullable AgentChangeSets changes) {
        return changes == null ? List.of() : scan(changes.sessionBefore(), AdeLeftBehind::read);
    }

    /** {@code file}'s text on disk; null when it is gone, unreadable, or larger than {@link #MAX_FILE_BYTES}. */
    static @Nullable String read(Path file) {
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > MAX_FILE_BYTES) {
                return null;
            }
            return Files.readString(file);
        } catch (IOException | RuntimeException e) {
            return null; // binary or unreadable: nothing to list
        }
    }

    /** Where {@code item} is, as a row and the prompt say it: "src/App.java:12", relative to {@code root} when under it. */
    static String where(Item item, @Nullable Path root) {
        Path file = item.file();
        String name = root != null && file.startsWith(root)
                ? root.relativize(file).toString().replace('\\', '/')
                : file.toString();
        return name + ":" + item.line();
    }

    /** A row's text: "TODO · src/App.java:12 · // TODO handle null". Pure. */
    static String row(Item item, @Nullable Path root) {
        return item.marker() + " · " + where(item, root) + " · " + item.text();
    }

    /**
     * Ask the Agent's prompt for {@code items} (D6: a draft, never sent): finish each one or remove it, with the list,
     * each at its file and line. Pure.
     */
    static String prompt(List<Item> items, @Nullable Path root) {
        StringBuilder out = new StringBuilder(tr("ade.leftBehind.prompt"));
        StringBuilder list = new StringBuilder();
        for (Item item : items) {
            list.append(where(item, root)).append("  ").append(item.text()).append('\n');
        }
        AdeAskAgent.fenced(out, list.toString());
        return out.toString();
    }

    private static String cut(String text) {
        return text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT - 1) + "…";
    }
}
