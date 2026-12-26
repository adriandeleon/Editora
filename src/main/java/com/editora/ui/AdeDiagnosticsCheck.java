package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.mcp.McpBridge;
import com.editora.objective.Evidence;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Asks the language servers about the files an objective changed since its base (C4, docs/design/ade/objectives.md).
 * Every error in such a file counts as new, whoever made it: what the servers would have said of the base is not known,
 * and a file the change touched should have none. A warning counts as new only on a line the change added or edited.
 * A file no server checks is named and left out; one whose server did not answer in time makes the check fail, since
 * nothing is known of it. Blocking: off the FX thread.
 */
final class AdeDiagnosticsCheck {

    /** Most changed files asked about; more make the check fail, the rest unknown. */
    static final int MAX_FILES = 100;

    /** Most problems listed in the output. */
    private static final int MAX_LISTED = 60;

    /** A folder's files on its language servers ({@link WindowlessMcpBridge}); tests fake it. */
    interface Files extends AutoCloseable {
        /** Has {@code file}'s server look at it as it is on disk; null when no server checks it. */
        @Nullable
        Asked ask(Path file);

        /** The problems last reported for {@code file}. */
        List<McpBridge.Diagnostic> problems(Path file);

        /** Lets go of the files asked about. */
        @Override
        void close();
    }

    /**
     * One file asked about.
     *
     * @param answered whether its server has reported on the text asked about
     * @param settled whether its server has no work left that could change the report
     */
    record Asked(BooleanSupplier answered, BooleanSupplier settled) {}

    /** What it found. {@code complete} is false when a file could not be checked in time. */
    record Found(Evidence.Issues issues, int checked, int left, boolean complete, String output) {}

    /** How long the servers get together, and how long their reports must stay quiet, in milliseconds. */
    private final long patience;

    private final long quiet;

    AdeDiagnosticsCheck() {
        this(5 * 60_000, 1_500);
    }

    AdeDiagnosticsCheck(long patience, long quiet) {
        this.patience = patience;
        this.quiet = quiet;
    }

    /**
     * Asks {@code files} about {@code changed} (paths in {@code folder}, each with its changed lines); null when {@code
     * stopped} says so meanwhile.
     */
    @Nullable
    Found run(Path folder, Map<String, Lines> changed, Files files, BooleanSupplier stopped) {
        Map<String, Asked> asked = new LinkedHashMap<>();
        List<String> left = new ArrayList<>();
        List<String> late = new ArrayList<>();
        for (String name : changed.keySet()) {
            if (stopped.getAsBoolean()) {
                return null;
            }
            if (asked.size() >= MAX_FILES) {
                late.add(name);
                continue;
            }
            Asked a = files.ask(folder.resolve(name));
            if (a == null) {
                left.add(name);
            } else {
                asked.put(name, a);
            }
        }
        long deadline = System.nanoTime() + patience * 1_000_000;
        long calmSince = System.nanoTime();
        List<McpBridge.Diagnostic> before = List.of();
        while (true) {
            if (stopped.getAsBoolean()) {
                return null;
            }
            boolean all = asked.values().stream()
                    .allMatch(a -> a.answered().getAsBoolean() && a.settled().getAsBoolean());
            List<McpBridge.Diagnostic> now = new ArrayList<>();
            asked.keySet().forEach(name -> now.addAll(files.problems(folder.resolve(name))));
            long at = System.nanoTime();
            if (!all || !now.equals(before)) {
                calmSince = at;
                before = now;
            }
            if (all && at - calmSince >= quiet * 1_000_000) {
                break;
            }
            if (at > deadline) {
                asked.forEach((name, a) -> {
                    if (!a.answered().getAsBoolean() || !a.settled().getAsBoolean()) {
                        late.add(name);
                    }
                });
                break;
            }
            try {
                Thread.sleep(Math.min(100, Math.max(1, quiet / 4)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        int errors = 0;
        int warnings = 0;
        int fresh = 0;
        List<String> lines = new ArrayList<>();
        for (String name : asked.keySet()) {
            Lines edited = changed.get(name);
            for (McpBridge.Diagnostic d : files.problems(folder.resolve(name))) {
                boolean error = d.severity().equalsIgnoreCase("ERROR");
                if (!error && !d.severity().equalsIgnoreCase("WARNING")) {
                    continue; // a hint is no problem
                }
                errors += error ? 1 : 0;
                warnings += error ? 0 : 1;
                boolean isNew = error || (edited != null && edited.touches(d.line(), d.endLine()));
                fresh += isNew ? 1 : 0;
                if (lines.size() < MAX_LISTED) {
                    lines.add(name + ":" + d.line() + ":" + d.col() + " "
                            + d.severity().toLowerCase(Locale.ROOT) + ": "
                            + d.message().strip().replaceAll("\\s+", " "));
                }
            }
        }
        for (String name : late) {
            lines.add(tr("ade.objective.diagnostics.late", name));
        }
        for (String name : left) {
            lines.add(tr("ade.objective.diagnostics.left", name));
        }
        return new Found(
                new Evidence.Issues(errors, warnings, fresh),
                asked.size() - (int) late.stream().filter(asked::containsKey).count(),
                left.size() + late.size(),
                late.isEmpty(),
                String.join("\n", lines));
    }

    /** The lines of a file the change added or edited, as {@code [first, last]} pairs, 1-based. */
    record Lines(List<int[]> ranges) {
        boolean touches(int from, int to) {
            return ranges.stream().anyMatch(r -> from <= r[1] && Math.max(from, to) >= r[0]);
        }
    }

    private static final Pattern HUNK = Pattern.compile("^@@ -\\d+(?:,\\d+)? \\+(\\d+)(?:,(\\d+))? @@");

    /**
     * The files of {@code folder} that differ from {@code baseTree} (its whole repository's tree) in {@code nowTree}
     * (the folder's own), those deleted left out, each with its changed lines; null when Git cannot say.
     */
    static @Nullable Map<String, Lines> changed(AdeWorktrees.Git git, Path folder, String baseTree, String nowTree) {
        ProcessRunner.Result prefix = git.run(folder, false, "rev-parse", "--show-prefix");
        if (!prefix.ok()) {
            return null;
        }
        String rel = prefix.out().strip();
        String base = baseTree;
        if (!rel.isEmpty()) {
            ProcessRunner.Result sub = git.run(
                    folder,
                    false,
                    "rev-parse",
                    "--verify",
                    "--quiet",
                    baseTree + ":" + rel.substring(0, rel.length() - 1));
            base = sub.ok() && !sub.out().isBlank() ? sub.out().strip() : AdeWorkspaceRevisions.EMPTY_TREE;
        }
        ProcessRunner.Result names =
                git.run(folder, false, "diff", "--name-only", "-z", "--no-renames", "--diff-filter=d", base, nowTree);
        ProcessRunner.Result diff = git.run(
                folder,
                false,
                "diff",
                "--no-color",
                "--no-ext-diff",
                "--no-textconv",
                "--no-renames",
                "--diff-filter=d",
                "--unified=0",
                base,
                nowTree);
        return names.ok() && diff.ok() ? changed(names.out(), diff.out()) : null;
    }

    /** {@link #changed} from what Git printed: {@code names} NUL-separated, {@code diff} the same files in order. */
    static @Nullable Map<String, Lines> changed(String names, String diff) {
        Map<String, Lines> out = new LinkedHashMap<>();
        List<String> order = new ArrayList<>();
        for (String name : names.split("\0")) {
            if (!name.isEmpty()) {
                order.add(name);
                out.put(name, new Lines(new ArrayList<>()));
            }
        }
        int file = -1;
        for (String line : diff.split("\n", -1)) {
            if (line.startsWith("diff --git ")) { // a line of a file starts with +, - or \
                file++;
                continue;
            }
            Matcher m = line.startsWith("@@ ") ? HUNK.matcher(line) : null;
            if (m != null && m.find() && file >= 0 && file < order.size()) {
                int from = Integer.parseInt(m.group(1));
                int count = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
                Lines lines = out.get(order.get(file));
                if (count > 0 && lines != null) {
                    lines.ranges().add(new int[] {from, from + count - 1});
                }
            }
        }
        return file + 1 == order.size() ? out : null;
    }
}
