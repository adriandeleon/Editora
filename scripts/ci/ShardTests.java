package ci;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lib.Repo;

/**
 * Split the test classes into shards, and check afterwards that every one of them ran.
 *
 * <p>CI runs the Linux suite on several runners at once: each takes one shard, and a last job puts the
 * coverage back together (see {@code .github/workflows/ci.yml}). Surefire has no notion of a shard, so this
 * writes the list of classes a shard runs, in the form Surefire's {@code includesFile} reads:
 *
 * <pre>
 *   java scripts/ci/ShardTests.java list 2 4 &gt; target/shard-includes.txt
 *   ./mvnw -Dsurefire.includesFile=target/shard-includes.txt test
 * </pre>
 *
 * <p>The classes are the files under {@code src/test/java} that Surefire would pick by itself ({@code Test*},
 * {@code *Test}, {@code *Tests}, {@code *TestCase}). They are dealt out by how long they take, the longest
 * first and each to the shard with the least so far, so the shards finish together: a run waits for its
 * slowest shard. Dealt in turn from a sorted list, as they were at first, one shard of four carried 95 seconds
 * more than the average. The JavaFX classes ({@code *FxTest}, which take most of the time) are dealt
 * separately from the rest, so a lane that runs only one kind (the macOS FX shards) is balanced too.
 *
 * <p>The durations are in {@code scripts/ci/test-timings.txt}: the classes that take a second or more on a
 * Linux runner. A class that is not listed counts as {@value #DEFAULT_SECONDS} s, so a new class needs no line
 * and a stale file only costs balance. To refresh it from the reports of one or more runs:
 *
 * <pre>
 *   gh run download &lt;run-id&gt; --pattern 'test-shard-*' --dir target/ci-reports
 *   java scripts/ci/ShardTests.java timings target/ci-reports/test-shard-*&#47;surefire-reports &gt; scripts/ci/test-timings.txt
 * </pre>
 *
 * <p>A lane whose runners take very different times names its own file: the macOS FX lane reads
 * {@code scripts/ci/test-timings-macos-fx.txt} ({@code list 2 6 --timings <file> --forks 2}), because the
 * Linux durations left one of its shards five minutes behind the others. Its shards upload their reports, so:
 *
 * <pre>
 *   gh run download &lt;run-id&gt; --pattern 'surefire-reports-fx-macos-shard-*' --dir target/macos-reports
 *   java scripts/ci/ShardTests.java timings --runner macos-15 \
 *       $(find target/macos-reports -name 'TEST-*.xml' -printf '%h\n' | sort -u) &gt; scripts/ci/test-timings-macos-fx.txt
 * </pre>
 *
 * <p>Shard 1 also runs the {@link #ALONE} classes, one at a time in a JVM of their own, after its list. They count
 * against its share: the deal starts shard 1 with their seconds times {@code --forks} (the test JVMs its list
 * shares the runner between, 1 unless given), so it gets that much less of the rest.
 *
 * <p>A list of includes replaces Surefire's own, so a class missing from every list would silently stop
 * running. {@code check} is the guard, run on the reports of all shards together:
 *
 * <pre>
 *   java scripts/ci/ShardTests.java check target/surefire-reports
 * </pre>
 *
 * It fails when a class that declares a test has no report.
 *
 * <p>{@code budget} is run by each shard on its own reports, after its tests:
 *
 * <pre>
 *   java scripts/ci/ShardTests.java budget 500 target/surefire-reports &gt;&gt; "$GITHUB_STEP_SUMMARY"
 * </pre>
 *
 * It writes the shard's test time and its slowest classes as Markdown, and warns, as an annotation on the run,
 * when the shard's tests took longer than the budget or a class took far longer than its line in the timings
 * file. It does not fail: one runner is up to three times as fast as another on the same commit, so a gate on
 * time would fail on the slow ones. The warning is what says that the shards are running out of room, or that a
 * class got slower, before a shard runs into its step's limit.
 */
public final class ShardTests {

    private static final Pattern SUREFIRE_DEFAULT = Pattern.compile("^(Test.*|.*Test|.*Tests|.*TestCase)$");
    private static final Pattern DECLARES_A_TEST =
            Pattern.compile("@(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\\b");
    private static final Pattern ABSTRACT = Pattern.compile("^\\s*(public\\s+)?abstract\\s+class\\b", Pattern.MULTILINE);

    private ShardTests() {}

    /**
     * Classes that run in a JVM of their own, after a shard's (the {@code alone} list, run by shard 1): their numbers
     * depend on what the JVM ran before them. {@code PerfBudgetFxTest} counts what the FX thread allocates per
     * keystroke, and JavaFX's headless window copies its pixels per frame through {@code ByteBuffer.asIntBuffer()},
     * one view object per pixel. The JIT removes those objects only while {@code HeapByteBuffer.asIntBuffer}'s
     * byte-order branch has seen one order; a test before it that used the other (AWT, JDI) leaves 34 MB a frame,
     * 41 MB a key against a 2.7 MB budget. {@code MapCardCostFxTest} measures live heap per Project Map card, which
     * what other classes left in the heap would blur.
     */
    static final List<String> ALONE =
            List.of("com/editora/ui/PerfBudgetFxTest.java", "com/editora/ui/MapCardCostFxTest.java");

    /** {@code classes} without the ones that run alone. */
    static List<String> withoutAlone(List<String> classes) {
        return classes.stream().filter(c -> !ALONE.contains(c)).toList();
    }

    static Path testRoot() {
        return Repo.root().resolve("src/test/java");
    }

    /** Paths below {@code root}, with {@code /} separators, of the files Surefire's default includes match; sorted. */
    static List<String> testClasses(Path root) {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString();
                        return name.endsWith(".java")
                                && SUREFIRE_DEFAULT.matcher(name.substring(0, name.length() - ".java".length()))
                                        .matches();
                    })
                    .map(p -> root.relativize(p).toString().replace(p.getFileSystem().getSeparator(), "/"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** What a class with no line in the timings file counts as: new, or too quick to be listed. */
    static final double DEFAULT_SECONDS = 0.1;

    /** {@code timings} lists the classes that take at least this long. */
    static final double LISTED_FROM_SECONDS = 1.0;

    static Path timingsFile() {
        return Repo.root().resolve("scripts/ci/test-timings.txt");
    }

    /** {@code path → seconds} from a timings file ({@code <seconds> <path>} lines, {@code #} comments); empty without one. */
    static Map<String, Double> timings(Path file) {
        if (!Files.isRegularFile(file)) {
            return Map.of();
        }
        var seconds = new HashMap<String, Double>();
        try {
            for (String line : Files.readAllLines(file)) {
                String text = line.strip();
                if (text.isEmpty() || text.startsWith("#")) {
                    continue;
                }
                String[] parts = text.split("\\s+", 2);
                seconds.put(parts[1], Double.parseDouble(parts[0]));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (RuntimeException e) {
            throw new IllegalStateException(file + ": expected '<seconds> <path>' lines: " + e.getMessage(), e);
        }
        return seconds;
    }

    /** The classes of shard {@code index} (1-based) of {@code count}, every class taking the same time. */
    static List<String> shard(List<String> classes, int index, int count) {
        return shard(classes, index, count, Map.of());
    }

    /** The classes of shard {@code index} (1-based) of {@code count}, dealt by the {@code seconds} each takes. */
    static List<String> shard(List<String> classes, int index, int count, Map<String, Double> seconds) {
        return shard(classes, index, count, seconds, 0);
    }

    /**
     * The classes of shard {@code index} (1-based) of {@code count}, dealt by the {@code seconds} each takes, with
     * shard 1 starting the deal of the FX classes {@code head} seconds in: what the {@link #ALONE} classes it also
     * runs cost it (see {@link #aloneLoad}).
     */
    static List<String> shard(List<String> classes, int index, int count, Map<String, Double> seconds, double head) {
        var fx = classes.stream().filter(c -> c.endsWith("FxTest.java")).toList();
        var rest = classes.stream().filter(c -> !c.endsWith("FxTest.java")).toList();
        var dealt = new ArrayList<String>();
        dealt.addAll(deal(fx, count, seconds, head).get(index - 1));
        dealt.addAll(deal(rest, count, seconds, 0).get(index - 1));
        dealt.sort(null);
        return dealt;
    }

    /**
     * What the {@link #ALONE} classes cost shard 1, in the seconds of a shard's load: their own seconds (they run
     * one after the other) times the {@code forks} the rest of its list shares the runner between. A timings file
     * with no line for them leaves the deal as it was; the Linux one has theirs, from shard 1's reports, so that
     * shard's job (its Test step and then theirs) takes as long as the others'.
     */
    static double aloneLoad(Map<String, Double> seconds, int forks) {
        return forks * ALONE.stream().mapToDouble(c -> seconds.getOrDefault(c, 0.0)).sum();
    }

    /**
     * {@code classes} in {@code count} shards: the longest first, each to the shard with the least so far (the
     * first of them when several have the same). With every class taking the same time that deals them in turn.
     */
    static List<List<String>> deal(List<String> classes, int count, Map<String, Double> seconds) {
        return deal(classes, count, seconds, 0);
    }

    /** As {@link #deal(List, int, Map)}, with the first shard starting {@code head} seconds in. */
    static List<List<String>> deal(List<String> classes, int count, Map<String, Double> seconds, double head) {
        var order = new ArrayList<>(classes);
        order.sort(Comparator.comparingDouble((String c) -> -seconds.getOrDefault(c, DEFAULT_SECONDS))
                .thenComparing(Comparator.naturalOrder()));
        var shards = new ArrayList<List<String>>();
        for (int i = 0; i < count; i++) {
            shards.add(new ArrayList<>());
        }
        double[] load = new double[count];
        load[0] = head;
        for (String c : order) {
            int lightest = 0;
            for (int i = 1; i < count; i++) {
                if (load[i] < load[lightest]) {
                    lightest = i;
                }
            }
            shards.get(lightest).add(c);
            load[lightest] += seconds.getOrDefault(c, DEFAULT_SECONDS);
        }
        return shards;
    }

    /** The seconds the classes of a shard are expected to take together. */
    static double load(List<String> shard, Map<String, Double> seconds) {
        return shard.stream().mapToDouble(c -> seconds.getOrDefault(c, DEFAULT_SECONDS)).sum();
    }

    /**
     * The timings file for the reports in {@code reportDirs}: each directory is one measurement of the classes
     * it reports on (one shard of one run), and a class measured several times gets the mean. Only classes still
     * in {@code classes} that take {@link #LISTED_FROM_SECONDS} or more are listed.
     */
    static List<String> timingLines(List<String> classes, List<Path> reportDirs) {
        var total = new HashMap<String, Double>();
        var measurements = new HashMap<String, Integer>();
        for (Path dir : reportDirs) {
            measured(dir).forEach((path, s) -> {
                total.merge(path, s, Double::sum);
                measurements.merge(path, 1, Integer::sum);
            });
        }
        var lines = new ArrayList<String>();
        var known = new HashSet<>(classes);
        for (var entry : new TreeMap<>(total).entrySet()) {
            double mean = entry.getValue() / measurements.get(entry.getKey());
            if (mean >= LISTED_FROM_SECONDS && known.contains(entry.getKey())) {
                lines.add(String.format(Locale.ROOT, "%.1f %s", mean, entry.getKey()));
            }
        }
        return lines;
    }

    /**
     * The seconds each test class in {@code reportDir} took, by its path below {@code src/test/java}: what
     * {@link #timings} reads, so the two can be compared. A nested class's report counts toward its outer class.
     */
    static Map<String, Double> measured(Path reportDir) {
        var seconds = new TreeMap<String, Double>();
        for (Path report : SurefireReports.files(reportDir)) {
            String name = report.getFileName().toString();
            name = name.substring("TEST-".length(), name.length() - ".xml".length());
            String path = name.split("\\$", 2)[0].replace('.', '/') + ".java"; // a nested class reports as Outer$Nested
            seconds.merge(path, SurefireReports.seconds(report), Double::sum);
        }
        return seconds;
    }

    /** A class is slower than its timing when it took more than this many times its listed seconds… */
    static final double SLOWER_FACTOR = 2.0;

    /** …and at least this many seconds more: a 2 s class that took 5 is noise, not a regression. */
    static final double SLOWER_SECONDS = 30.0;

    /**
     * The classes of {@code measured} that took over {@link #SLOWER_FACTOR} times their {@code listed} seconds and
     * {@link #SLOWER_SECONDS} more, the furthest over first: {@code "<path> took <s> s, listed at <s> s"}.
     */
    static List<String> slowerThanListed(Map<String, Double> measured, Map<String, Double> listed) {
        return measured.entrySet().stream()
                .filter(e -> {
                    double was = listed.getOrDefault(e.getKey(), DEFAULT_SECONDS);
                    return e.getValue() > SLOWER_FACTOR * was && e.getValue() - was > SLOWER_SECONDS;
                })
                .sorted(Comparator.comparingDouble(
                        (Map.Entry<String, Double> e) -> -(e.getValue() - listed.getOrDefault(e.getKey(), DEFAULT_SECONDS))))
                .map(e -> String.format(Locale.ROOT, "%s took %.0f s, listed at %.1f s",
                        e.getKey(), e.getValue(), listed.getOrDefault(e.getKey(), DEFAULT_SECONDS)))
                .toList();
    }

    /**
     * The budget report of one shard: its total against {@code budget} seconds and its slowest classes as Markdown
     * on {@code out}, and a GitHub warning on {@code err} for a total over the budget and for each class slower
     * than its timing.
     */
    static void budget(double budget, Map<String, Double> measured, Map<String, Double> listed, PrintStream out,
            PrintStream err) {
        double total = measured.values().stream().mapToDouble(Double::doubleValue).sum();
        out.println(String.format(Locale.ROOT, "### Test time: %.0f s of this shard's %.0f s budget", total, budget));
        out.println();
        out.println("| Slowest classes | Took | Listed |");
        out.println("|---|---:|---:|");
        measured.entrySet().stream()
                .sorted(Comparator.comparingDouble((Map.Entry<String, Double> e) -> -e.getValue()))
                .limit(10)
                .forEach(e -> out.println(String.format(Locale.ROOT, "| %s | %.0f s | %s |", e.getKey(), e.getValue(),
                        listed.containsKey(e.getKey()) ? String.format(Locale.ROOT, "%.1f s", listed.get(e.getKey())) : "—")));
        if (total > budget) {
            err.println(String.format(Locale.ROOT,
                    "::warning title=Test shard over its time budget::This shard's tests took %.0f s, over the %.0f s"
                            + " that leave room for a runner half again as slow before the step's limit. Refresh"
                            + " scripts/ci/test-timings.txt if the shards are uneven, else make the slowest classes"
                            + " faster or add a shard (see scripts/ci/ShardTests.java).",
                    total, budget));
        }
        for (String slower : slowerThanListed(measured, listed)) {
            err.println("::warning title=Test class slower than its timing::" + slower
                    + " in scripts/ci/test-timings.txt: it got slower, or what ran before it in the JVM slowed it");
        }
    }

    /** The classes that declare a test of their own and have no Surefire report. */
    static List<String> unreported(List<String> classes, Path reportDir, Path root) {
        Set<String> reported = new HashSet<>();
        for (Path report : SurefireReports.files(reportDir)) {
            String name = report.getFileName().toString();
            name = name.substring("TEST-".length(), name.length() - ".xml".length());
            reported.add(name.split("\\$", 2)[0]); // a nested class reports as Outer$Nested
        }
        var missing = new ArrayList<String>();
        for (String path : classes) {
            String name = path.substring(0, path.length() - ".java".length()).replace('/', '.');
            if (reported.contains(name)) {
                continue;
            }
            String source;
            try {
                source = Files.readString(root.resolve(path));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            if (DECLARES_A_TEST.matcher(source).find() && !ABSTRACT.matcher(source).find()) {
                missing.add(name);
            }
        }
        return missing;
    }

    /**
     * The words of {@code args} from {@code from} on, with each {@code --name value} pair among them taken out into
     * {@code options}; {@code null} when an option has no value or is not one of {@code known}.
     */
    static List<String> withoutOptions(String[] args, int from, Set<String> known, Map<String, String> options) {
        var words = new ArrayList<String>();
        for (int i = from; i < args.length; i++) {
            if (args[i].startsWith("--")) {
                if (!known.contains(args[i]) || i + 1 >= args.length) {
                    return null;
                }
                options.put(args[i], args[++i]);
            } else {
                words.add(args[i]);
            }
        }
        return words;
    }

    private static final Set<String> DEAL_OPTIONS = Set.of("--timings", "--forks");

    static int run(String[] args, PrintStream out, PrintStream err) {
        var options = new HashMap<String, String>();
        var words = args.length == 0
                ? null
                : withoutOptions(args, 1, args[0].equals("timings") ? Set.of("--runner") : DEAL_OPTIONS, options);
        Path timingsFile = options.containsKey("--timings") ? Path.of(options.get("--timings")) : timingsFile();
        int forks = Integer.parseInt(options.getOrDefault("--forks", "1"));
        if (words != null && words.size() == 2 && args[0].equals("list")) {
            int index = Integer.parseInt(words.get(0));
            int count = Integer.parseInt(words.get(1));
            if (index < 1 || index > count) {
                err.println("shard " + index + " of " + count + " does not exist");
                return 2;
            }
            var seconds = timings(timingsFile);
            out.println(String.join(
                    "\n",
                    shard(withoutAlone(testClasses(testRoot())), index, count, seconds, aloneLoad(seconds, forks))));
            return 0;
        }
        if (args.length == 1 && args[0].equals("alone")) {
            out.println(String.join("\n", testClasses(testRoot()).stream().filter(ALONE::contains).toList()));
            return 0;
        }
        if (words != null && words.size() == 1 && args[0].equals("loads")) {
            int count = Integer.parseInt(words.get(0));
            var classes = withoutAlone(testClasses(testRoot()));
            var seconds = timings(timingsFile);
            double head = aloneLoad(seconds, forks);
            for (int index = 1; index <= count; index++) {
                var shard = shard(classes, index, count, seconds, head);
                double load = load(shard, seconds) + (index == 1 ? head : 0);
                out.println(String.format(Locale.ROOT, "shard %d of %d: %d classes, %.0f s%s", index, count,
                        shard.size(), load, index == 1 && head > 1 ? " (the classes that run alone included)" : ""));
            }
            return 0;
        }
        if (words != null && words.size() == 2 && args[0].equals("budget")) {
            budget(Double.parseDouble(words.get(0)), measured(Path.of(words.get(1))), timings(timingsFile), out, err);
            return 0;
        }
        if (words != null && !words.isEmpty() && args[0].equals("timings")) {
            var dirs = words.stream().map(Path::of).toList();
            var lines = timingLines(testClasses(testRoot()), dirs);
            if (lines.isEmpty()) {
                err.println("no Surefire report of a test class taking " + LISTED_FROM_SECONDS + " s or more in " + dirs);
                return 1;
            }
            out.println("# Seconds each test class takes on a " + options.getOrDefault("--runner", "Linux")
                    + " CI runner, for scripts/ci/ShardTests.java to deal the");
            out.println("# classes out by. A class under " + LISTED_FROM_SECONDS + " s is left out and counts as "
                    + DEFAULT_SECONDS + " s. Written by `ShardTests.java timings`");
            out.println("# (see that file's comment for the commands); do not edit by hand.");
            out.println(String.join("\n", lines));
            return 0;
        }
        if (args.length == 2 && args[0].equals("check")) {
            var classes = testClasses(testRoot());
            var missing = unreported(classes, Path.of(args[1]), testRoot());
            if (!missing.isEmpty()) {
                out.println(missing.size() + " test class(es) ran on no shard:");
                for (String name : missing) {
                    out.println("  " + name);
                    err.println("::error title=Test class did not run::" + name + " has no Surefire report");
                }
                return 1;
            }
            out.println("All " + classes.size() + " test classes are accounted for.");
            return 0;
        }
        err.println("usage: java scripts/ci/ShardTests.java list <index> <count> [--timings <file>] [--forks <n>]");
        err.println("       java scripts/ci/ShardTests.java alone");
        err.println("       java scripts/ci/ShardTests.java loads <count> [--timings <file>] [--forks <n>]");
        err.println("       java scripts/ci/ShardTests.java budget <seconds> <surefire-reports-dir> [--timings <file>]");
        err.println("       java scripts/ci/ShardTests.java timings [--runner <name>] <surefire-reports-dir>...");
        err.println("       java scripts/ci/ShardTests.java check <surefire-reports-dir>");
        return 2;
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }
}
