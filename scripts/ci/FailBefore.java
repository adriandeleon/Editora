package ci;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.w3c.dom.Element;

/**
 * The decisions behind the "fails before" check ({@code scripts/ci/fail-before.sh}): a bug fix ships a test that
 * fails on the code before the fix (AGENTS.md, change checklist). The shell script puts the pull request's tests
 * on top of the base commit's code ({@link #CODE_ROOTS}), runs them, and asks this class what the result means.
 *
 * <pre>
 *   java scripts/ci/FailBefore.java applies "&lt;pr title&gt;" &lt;head branch&gt; "&lt;label,label&gt;"   yes | no: reason
 *   java scripts/ci/FailBefore.java tests &lt;name-status.txt&gt;     the test classes the change adds or edits
 *   java scripts/ci/FailBefore.java roots                         the folders that go back to the base commit
 *   java scripts/ci/FailBefore.java added &lt;name-status.txt&gt;     the files the change added in those folders
 *   java scripts/ci/FailBefore.java build &lt;name-status.txt&gt;     yes | no: does the change edit pom.xml
 *   java scripts/ci/FailBefore.java verdict &lt;surefire-reports&gt; &lt;compiled: true|partial|false&gt;
 * </pre>
 *
 * <p>{@code verdict} exits 1 only when the tests ran on the old code and every one of them passed: then none of
 * them shows the bug. A test that does not compile against the old code (it calls a helper the fix adds) and a run
 * where every test skipped are inconclusive, reported as a warning, not a failure. So is a pass when some of the
 * change's test classes had to be left out ({@code partial}): the one left out may be the one that shows the bug.
 */
public final class FailBefore {

    /** The label that exempts a fix whose bug cannot be tested automatically (the pull request says why). */
    static final String EXEMPT_LABEL = "no-regression-test";

    private static final Pattern FIX_TITLE = Pattern.compile("^fix(\\([^)]*\\))?!?:.*", Pattern.DOTALL);
    private static final String TEST_ROOT = "src/test/java/";

    /**
     * What "the code before the fix" is: every folder a fix can change and a test can read, taken from the base
     * commit. Not only {@code src/main}: a fix to a screenshot script, a workflow or the user guide is tested by a
     * test that reads that file (ShotScriptTest, ReleaseSupplyChainTest, the guide guards), and with only
     * {@code src/main} rolled back that test ran against the fixed file and passed (#1963; the native image's
     * metadata, #2558). The tests, their
     * resources and the build files stay as the change has them; when every test passes that way and the change
     * edits pom.xml ({@link #editsBuild}), the shell script runs them once more with the old one.
     */
    static final List<String> CODE_ROOTS = List.of("src/main/", "src/native/", "scripts/", ".github/", "user-docs/");

    /** What running the pull request's tests on the old code showed. */
    enum Verdict {
        /** At least one test failed: the change does fix something a test can see. */
        FAILS_BEFORE,
        /** Every test that ran passed: no test shows the bug. */
        PASSES_BEFORE,
        /** The tests did not compile against the old code, or none of them ran. */
        INCONCLUSIVE
    }

    /** The counts behind a {@link Verdict}, and the failing tests by {@code Class#method}. */
    record Outcome(Verdict verdict, int ran, List<String> failed) {}

    private FailBefore() {}

    /** Null when the check applies to this pull request, otherwise why it does not. */
    static String exemption(String title, String branch, Set<String> labels) {
        if (labels.contains(EXEMPT_LABEL)) {
            return "labelled " + EXEMPT_LABEL;
        }
        boolean fix = FIX_TITLE.matcher(title.strip().toLowerCase(Locale.ROOT)).matches()
                || branch.startsWith("fix/");
        return fix ? null : "not a fix (title does not start with fix: and branch is not fix/…)";
    }

    /**
     * The test classes ({@code com.editora.FooTest}) a change adds or edits, from {@code git diff --name-status
     * --no-renames} output. Deleted tests and files that are not {@code *Test.java} are left out.
     */
    static List<String> testClasses(List<String> nameStatus) {
        var classes = new TreeSet<String>();
        for (String line : nameStatus) {
            String[] parts = line.strip().split("\\s+", 2);
            if (parts.length < 2 || !(parts[0].equals("A") || parts[0].equals("M"))) {
                continue;
            }
            String path = parts[1];
            if (path.startsWith(TEST_ROOT) && path.endsWith("Test.java")) {
                String name = path.substring(TEST_ROOT.length(), path.length() - ".java".length());
                classes.add(name.replace('/', '.'));
            }
        }
        return List.copyOf(classes);
    }

    /**
     * The files a change adds under {@link #CODE_ROOTS}, from {@code git diff --name-status --no-renames} output.
     * Checking the roots out of the base commit puts back what the change edited or deleted but leaves what it
     * added, so the shell script removes these.
     */
    static List<String> addedCode(List<String> nameStatus) {
        var added = new TreeSet<String>();
        for (String line : nameStatus) {
            String[] parts = line.strip().split("\\s+", 2);
            if (parts.length == 2 && parts[0].equals("A") && CODE_ROOTS.stream().anyMatch(parts[1]::startsWith)) {
                added.add(parts[1]);
            }
        }
        return List.copyOf(added);
    }

    /**
     * Whether the change edits the root {@code pom.xml}. A fix to the build is tested by a test that reads the pom
     * (BuildHygieneTest), which passes "before" as long as the fixed pom is there (#2557).
     */
    static boolean editsBuild(List<String> nameStatus) {
        return nameStatus.stream().anyMatch(line -> line.strip().matches("M\\s+pom\\.xml"));
    }

    /** {@code partial}: some of the change's test classes did not compile on the old code and were left out. */
    static Outcome verdict(Path reportDir, boolean compiled, boolean partial) {
        if (!compiled) {
            return new Outcome(Verdict.INCONCLUSIVE, 0, List.of());
        }
        int ran = 0;
        var failed = new ArrayList<String>();
        for (Path report : SurefireReports.files(reportDir)) {
            for (Element testCase : SurefireReports.testCases(report)) {
                if (!SurefireReports.children(testCase, "skipped").isEmpty()) {
                    continue;
                }
                ran++;
                if (!SurefireReports.children(testCase, "failure").isEmpty()
                        || !SurefireReports.children(testCase, "error").isEmpty()) {
                    failed.add(testCase.getAttribute("classname") + "#" + testCase.getAttribute("name"));
                }
            }
        }
        if (!failed.isEmpty()) {
            return new Outcome(Verdict.FAILS_BEFORE, ran, List.copyOf(failed));
        }
        return new Outcome(ran == 0 || partial ? Verdict.INCONCLUSIVE : Verdict.PASSES_BEFORE, ran, List.of());
    }

    /** Prints the verdict for people (and GitHub annotations); the exit code: 1 for {@code PASSES_BEFORE}. */
    static int report(Outcome outcome, PrintStream out) {
        switch (outcome.verdict()) {
            case FAILS_BEFORE -> {
                out.println("Fails before the fix, as it should: " + outcome.failed().size() + " of " + outcome.ran()
                        + " tests fail on the old code.");
                outcome.failed().forEach(name -> out.println("  " + name));
                return 0;
            }
            case PASSES_BEFORE -> {
                out.println("::error title=No test fails before the fix::All " + outcome.ran()
                        + " tests the change adds or edits pass on the code before it, so none of them shows the bug."
                        + " Add a test that fails without the fix. If the bug cannot be tested, or a test the change"
                        + " does not touch already fails without it, label the pull request " + EXEMPT_LABEL
                        + " and say in it why (or which test).");
                return 1;
            }
            default -> {
                out.println("::warning title=Fails-before check inconclusive::The tests do not compile against the old"
                        + " code, or some did not and the rest pass there, or none of them ran, so this check cannot tell"
                        + " whether they show the bug. Make sure one of them would have failed.");
                return 0;
            }
        }
    }

    public static void main(String[] args) {
        if (args.length == 0) {
            usage();
        }
        switch (args[0]) {
            case "applies" -> {
                if (args.length != 4) {
                    usage();
                }
                var labels = new TreeSet<String>();
                for (String label : args[3].split(",")) {
                    if (!label.isBlank()) {
                        labels.add(label.strip());
                    }
                }
                String why = exemption(args[1], args[2], labels);
                System.out.println(why == null ? "yes" : "no: " + why);
            }
            case "tests" -> {
                if (args.length != 2) {
                    usage();
                }
                try {
                    testClasses(Files.readAllLines(Path.of(args[1]))).forEach(System.out::println);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            case "roots" -> {
                if (args.length != 1) {
                    usage();
                }
                CODE_ROOTS.forEach(System.out::println);
            }
            case "added" -> {
                if (args.length != 2) {
                    usage();
                }
                try {
                    addedCode(Files.readAllLines(Path.of(args[1]))).forEach(System.out::println);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            case "build" -> {
                if (args.length != 2) {
                    usage();
                }
                try {
                    System.out.println(editsBuild(Files.readAllLines(Path.of(args[1]))) ? "yes" : "no");
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            case "verdict" -> {
                if (args.length != 3) {
                    usage();
                }
                String compiled = args[2];
                if (!Set.of("true", "partial", "false").contains(compiled)) {
                    usage();
                }
                Outcome outcome = verdict(Path.of(args[1]), !compiled.equals("false"), compiled.equals("partial"));
                System.exit(report(outcome, System.out));
            }
            default -> usage();
        }
    }

    private static void usage() {
        System.err.println("usage: FailBefore applies <title> <branch> <labels> | tests <name-status.txt> | roots"
                + " | added <name-status.txt> | build <name-status.txt>"
                + " | verdict <surefire-reports> <compiled>");
        System.exit(2);
    }
}
