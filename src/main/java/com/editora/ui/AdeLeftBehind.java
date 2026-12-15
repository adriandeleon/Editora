package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Platform;

import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.session.SessionRecord;
import com.editora.todo.TodoMatch;
import com.editora.todo.TodoPattern;
import com.editora.todo.TodoPatterns;
import com.editora.todo.TodoScanner;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Left behind (T8 of docs/ade-ide-tools.md): the TODO, FIXME, XXX, HACK and NOTE comments and the skipped tests ({@code @Disabled},
 * {@code @Ignore}, {@code it.skip(}, {@code pytest.skip(} and the like) that a session's change <em>added</em>, so the
 * ship track can say so before Commit. Read from Git, so it survives a restart: a worktree session's change is its
 * branch against where it left its base, committed and uncommitted (the Diff pane's Branch scope, {@link
 * AdeSessionHeader#countedFrom}); a project-folder session's is what is uncommitted ({@link #baseOf}). Only the diff's
 * added lines count, so a TODO the file already had is not listed, and neither is one the change only moved or
 * re-indented within its file (its text is among the lines the change took out). It warns only and never stops a commit
 * (D6). Pure, but for {@link #await}.
 */
final class AdeLeftBehind {

    private AdeLeftBehind() {}

    /** The thread a scan runs on ({@link com.editora.perf.OffFx#then}). */
    static final String SITE = "AdeLeftBehind.scan";

    /** The most rows a scan returns: a session that added more has bigger problems than this list. */
    static final int MAX_ITEMS = 200;

    /** The most characters of a line a row keeps. */
    static final int MAX_TEXT = 160;

    /**
     * One line left behind: {@code file} at {@code line} and {@code col} (both 1-based), the {@code marker} found there
     * ("TODO", "FIXME", "HACK", "@Disabled", "it.skip(") and the line's text, stripped and cut at {@link #MAX_TEXT}.
     */
    record Item(Path file, int line, int col, String marker, String text) {}

    /**
     * The comment keywords that count: TODO, FIXME, XXX, HACK and NOTE, the TODO tool window's defaults but DONE, matched
     * as it matches them (whole word, case).
     */
    static final Set<String> KEYWORDS = Set.of("TODO", "FIXME", "XXX", "HACK", "NOTE");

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
     * Text that every marker holds: each keyword (its pattern is the whole word) and a literal piece of each {@link
     * #SKIPS} pattern. A line with none of them holds no marker, so {@link #find} skips the regexes for it: most of a
     * diff's lines. A new skip pattern adds its piece here; the skip tests fail without it.
     */
    private static final List<String> TRIGGERS = List.of(
            "TODO",
            "FIXME",
            "XXX",
            "HACK",
            "NOTE", // KEYWORDS
            "@", // @Disabled…, @Ignore, @pytest.mark…, @unittest…
            "skip", // pytest.skip(, .skipTest(, it.skip( and the like
            "Skip", // t.Skip(
            "xit",
            "xtest",
            "xdescribe",
            "xcontext",
            "xspecify", // xit( and the like
            "#["); // #[ignore]

    /** Whether {@code line} may hold a marker: it holds one of {@link #TRIGGERS}. Pure. */
    static boolean mayHold(String line) {
        for (String t : TRIGGERS) {
            if (line.contains(t)) {
                return true;
            }
        }
        return false;
    }

    /**
     * What {@code line} holds that counts as left behind, or null: a comment keyword ({@link #KEYWORDS}), else a test
     * skip (the first on the line). Pure.
     */
    static @Nullable Found find(String line) {
        if (!mayHold(line)) {
            return null;
        }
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
     * Every line left behind in {@code diff}, a reading of the folder {@code folder} (its paths are relative to it):
     * each added line that holds a marker ({@link #find}), in path and line order, at most {@link #MAX_ITEMS}. A
     * marker whose stripped line is also among the lines its file's diff took out was moved or re-indented, not added,
     * and is left out. A binary file has none. Pure.
     */
    static List<Item> fromDiff(Path folder, GitChanges.Result diff) {
        List<Item> out = new ArrayList<>();
        if (!diff.ok()) {
            return out;
        }
        for (GitChanges.FileDiff file : diff.files()) {
            if (file.binary() || file.added() == 0) {
                continue;
            }
            Map<String, Integer> removed = new HashMap<>();
            for (GitChanges.Line line : file.lines()) {
                if (line.kind() == GitChanges.Kind.REMOVED) {
                    removed.merge(line.text().strip(), 1, Integer::sum);
                }
            }
            // Under the folder as given, never against the working directory: a drive-less folder (\w on
            // Windows) or a relative one would gain a root the folder lacks, and where() would no longer find it there.
            Path path = folder.resolve(file.path()).normalize();
            for (GitChanges.Line line : file.lines()) {
                if (line.kind() != GitChanges.Kind.ADDED) {
                    continue;
                }
                String text = line.text();
                Found found = find(text);
                if (found == null) {
                    continue;
                }
                String key = text.strip();
                Integer moved = removed.get(key);
                if (moved != null) { // the same line went out of this file: moved or re-indented, not new
                    if (moved == 1) {
                        removed.remove(key);
                    } else {
                        removed.put(key, moved - 1);
                    }
                    continue;
                }
                out.add(new Item(path, line.newLine(), found.col(), found.marker(), cut(key)));
                if (out.size() >= MAX_ITEMS) {
                    return out;
                }
            }
        }
        return out;
    }

    /**
     * What {@code r}'s change is read against: for a worktree session, where its branch left its base (the header's
     * counts, the ship track); else {@code HEAD}, what is uncommitted in its folder (what its Commit takes). Pure.
     */
    static GitService.ChangesBase baseOf(SessionRecord r) {
        GitService.ChangesBase branch = AdeSessionHeader.countedFrom(r);
        return branch != null ? branch : GitService.ChangesBase.HEAD;
    }

    /** Reads a folder's changes against a base: the window's own Git ({@code AdeChatOwner.folderChanges}). */
    @FunctionalInterface
    interface Reader {
        /** Called on the FX thread; {@code done} is called back on it. */
        void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done);
    }

    /** How long {@link #await} waits for Git before it says nothing was left behind. */
    static final long WAIT_SECONDS = 30;

    /**
     * Blocking, off the FX thread: {@code folder}'s changes against {@code base} read through {@code reader} (asked on
     * the FX thread), then {@link #fromDiff}. None when Git does not answer within {@link #WAIT_SECONDS} or fails: Left
     * behind only warns. For the Commit question and {@code todo_scan}'s {@code added_by_session}.
     */
    static List<Item> await(Reader reader, Path folder, GitService.ChangesBase base) throws InterruptedException {
        if (Platform.isFxApplicationThread()) {
            throw new IllegalStateException("AdeLeftBehind.await waits for the FX thread: call it off it");
        }
        CompletableFuture<GitChanges.Result> read = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                reader.changes(folder, base, read::complete);
            } catch (RuntimeException e) {
                read.complete(GitChanges.Result.UNAVAILABLE);
            }
        });
        try {
            return fromDiff(folder, read.get(WAIT_SECONDS, TimeUnit.SECONDS));
        } catch (ExecutionException | TimeoutException e) {
            return List.of();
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
