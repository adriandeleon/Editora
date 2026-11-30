package ci;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lib.Proc;
import lib.Repo;

/**
 * The paths whose changes wait for adl's review ({@code .github/risk-paths.txt}), and the {@code Risk review} check
 * that holds a pull request touching them until it carries the {@code adl-reviewed} label
 * ({@code .github/workflows/risk-review.yml}).
 *
 * <pre>
 *   java scripts/ci/RiskPaths.java check &lt;numstat.txt&gt; &lt;reviewed: true|false&gt;
 *   java scripts/ci/RiskPaths.java stale      the globs that match no tracked file
 * </pre>
 *
 * <p>{@code check} reads {@code git diff --numstat} output and exits 1, unless the pull request is reviewed, when a
 * changed file is in a group or the change is large: more than {@link #SIZE_LIMIT} lines added and removed in
 * production code ({@code src/main/**}, {@code scripts/**}, {@code packaging/**}, without tests). Fewer than one pull
 * request in twenty was that large in the 150 before 29 November 2026, and a change that size is the one nobody
 * reads closely.
 */
public final class RiskPaths {

    static final String REVIEWED_LABEL = "adl-reviewed";

    /** Changed production lines above which a pull request waits for review wherever it is. */
    static final int SIZE_LIMIT = 2000;

    static final String LARGE_GROUP = "large change";

    private static final List<PathMatcher> PRODUCTION =
            List.of(matcher("src/main/**"), matcher("scripts/**"), matcher("packaging/**"));
    private static final PathMatcher TESTS = matcher("**/*Test.java");

    /** One {@code git diff --numstat} line: lines added and removed (0 for a binary file) and the path. */
    record Change(int added, int removed, String path) {}

    /** A {@code [name]} group of the file and its globs. */
    record Group(String name, List<String> globs) {}

    /** The groups, and the {@code !} globs that take paths back out of them. */
    record Rules(List<Group> groups, List<String> excludes) {

        /** Each group a changed file falls in, with those files, in the file's order. */
        Map<String, List<String>> match(List<String> files) {
            List<PathMatcher> out = excludes.stream().map(RiskPaths::matcher).toList();
            var hits = new LinkedHashMap<String, List<String>>();
            for (Group group : groups) {
                List<PathMatcher> in = group.globs().stream().map(RiskPaths::matcher).toList();
                for (String file : files) {
                    Path path = Path.of(file);
                    if (in.stream().anyMatch(m -> m.matches(path)) && out.stream().noneMatch(m -> m.matches(path))) {
                        hits.computeIfAbsent(group.name(), k -> new ArrayList<>()).add(file);
                    }
                }
            }
            return hits;
        }

        /** The globs (excludes with their {@code !}) that match none of {@code tracked}. */
        List<String> stale(List<String> tracked) {
            var all = new ArrayList<String>();
            groups.forEach(g -> all.addAll(g.globs()));
            excludes.forEach(e -> all.add("!" + e));
            var stale = new ArrayList<String>();
            for (String glob : all) {
                PathMatcher m = matcher(glob.startsWith("!") ? glob.substring(1) : glob);
                if (tracked.stream().noneMatch(f -> m.matches(Path.of(f)))) {
                    stale.add(glob);
                }
            }
            return stale;
        }
    }

    private RiskPaths() {}

    static List<Change> numstat(List<String> lines) {
        var changes = new ArrayList<Change>();
        for (String line : lines) {
            String[] parts = line.split("\t", 3);
            if (parts.length == 3) {
                changes.add(new Change(count(parts[0]), count(parts[1]), parts[2].strip()));
            }
        }
        return changes;
    }

    private static int count(String field) {
        return field.equals("-") ? 0 : Integer.parseInt(field.strip());
    }

    /** Lines added and removed in production code, tests left out. */
    static int productionLines(List<Change> changes) {
        int lines = 0;
        for (Change c : changes) {
            Path path = Path.of(c.path());
            if (PRODUCTION.stream().anyMatch(m -> m.matches(path)) && !TESTS.matches(path)) {
                lines += c.added() + c.removed();
            }
        }
        return lines;
    }

    /** {@link Rules#match}, plus the {@value #LARGE_GROUP} group when the change is over {@link #SIZE_LIMIT}. */
    static Map<String, List<String>> findings(Rules rules, List<Change> changes) {
        var hits = rules.match(changes.stream().map(Change::path).sorted().distinct().toList());
        int lines = productionLines(changes);
        if (lines > SIZE_LIMIT) {
            hits.put(LARGE_GROUP, List.of(lines + " production lines changed (limit " + SIZE_LIMIT + ")"));
        }
        return hits;
    }

    static PathMatcher matcher(String glob) {
        return FileSystems.getDefault().getPathMatcher("glob:" + glob);
    }

    static Rules parse(List<String> lines) {
        var groups = new ArrayList<Group>();
        var excludes = new ArrayList<String>();
        String name = null;
        List<String> globs = null;
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                if (name != null) {
                    groups.add(new Group(name, List.copyOf(globs)));
                }
                name = line.substring(1, line.length() - 1).strip();
                globs = new ArrayList<>();
            } else if (line.startsWith("!")) {
                excludes.add(line.substring(1).strip());
            } else if (globs == null) {
                throw new IllegalArgumentException("a glob before the first [group]: " + line);
            } else {
                globs.add(line);
            }
        }
        if (name != null) {
            groups.add(new Group(name, List.copyOf(globs)));
        }
        return new Rules(List.copyOf(groups), List.copyOf(excludes));
    }

    /** Prints what the check found; the exit code: 1 when risky files changed and the pull request is not reviewed. */
    static int report(Map<String, List<String>> hits, boolean reviewed, PrintStream out) {
        if (hits.isEmpty()) {
            out.println("No risk path changed: this pull request merges on green CI.");
            return 0;
        }
        out.println("Risk paths changed:");
        hits.forEach((group, files) -> {
            out.println("  [" + group + "]");
            files.forEach(f -> out.println("    " + f));
        });
        if (reviewed) {
            out.println("Labelled " + REVIEWED_LABEL + " since the last push: reviewed.");
            return 0;
        }
        out.println("::error title=Waits for adl's review::This pull request changes " + String.join(", ", hits.keySet())
                + ". It merges once adl has reviewed it and labelled it " + REVIEWED_LABEL
                + " (a new push takes the label off).");
        return 1;
    }

    static Rules load() {
        try {
            return parse(Files.readAllLines(Repo.root().resolve(".github/risk-paths.txt")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<String> trackedFiles() {
        var result = Proc.run(List.of("git", "-C", Repo.root().toString(), "ls-files"));
        if (result.code() != 0) {
            throw new IllegalStateException("git ls-files failed: " + result.err());
        }
        return result.out().lines().toList();
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 3 && args[0].equals("check")) {
            List<Change> changes = numstat(Files.readAllLines(Path.of(args[1])));
            System.exit(report(findings(load(), changes), Boolean.parseBoolean(args[2]), System.out));
        } else if (args.length == 1 && args[0].equals("stale")) {
            List<String> stale = load().stale(trackedFiles());
            stale.forEach(System.out::println);
            System.exit(stale.isEmpty() ? 0 : 1);
        } else {
            System.err.println("usage: RiskPaths check <numstat.txt> <reviewed> | stale");
            System.exit(2);
        }
    }
}
