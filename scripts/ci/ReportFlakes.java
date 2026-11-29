package ci;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.w3c.dom.Element;

/**
 * List the tests that failed and then passed when Surefire ran them again.
 *
 * <p>CI reruns a failing test ({@code -Dsurefire.rerunFailingTestsCount}), so a test that only fails now and
 * then no longer turns the build red. That must not hide it: a flaky test is a race in the test or in the
 * application. This reads the Surefire XML reports and prints every test that needed a rerun, as a GitHub
 * warning annotation and as Markdown for the job summary.
 *
 * <pre>
 *   java scripts/ci/ReportFlakes.java target/surefire-reports &gt;&gt; "$GITHUB_STEP_SUMMARY"
 * </pre>
 *
 * Exits 0, as the tests passed in the end, unless {@code --budget N} is given and more than N tests needed a
 * rerun: then it exits 1, so a surge of flakiness (a change that made tests racy) turns the build red instead of
 * only adding warnings. Green runs on master had 0 to 3 flaky tests in November 2026; CI's budget sits above that.
 *
 * <pre>
 *   java scripts/ci/ReportFlakes.java --budget 5 target/surefire-reports &gt;&gt; "$GITHUB_STEP_SUMMARY"
 * </pre>
 */
public final class ReportFlakes {

    /** One test that needed a rerun: how many attempts failed, and the first failure's message. */
    record Flake(String className, String name, int attempts, String message) {}

    private ReportFlakes() {}

    static String firstLine(String text) {
        String stripped = text == null ? "" : text.strip();
        return stripped.isEmpty() ? "" : stripped.lines().findFirst().orElse("").strip();
    }

    /** Every flaky test in the reports, sorted. */
    static List<Flake> flakyTests(Path reportDir) {
        var found = new ArrayList<Flake>();
        for (Path report : SurefireReports.files(reportDir)) {
            for (Element testCase : SurefireReports.testCases(report)) {
                var attempts = new ArrayList<Element>();
                for (var node = testCase.getFirstChild(); node != null; node = node.getNextSibling()) {
                    if (node instanceof Element child
                            && (child.getTagName().equals("flakyFailure") || child.getTagName().equals("flakyError"))) {
                        attempts.add(child);
                    }
                }
                if (!attempts.isEmpty()) {
                    String message = attempts.getFirst().getAttribute("message");
                    if (message.isEmpty()) {
                        message = firstLine(attempts.getFirst().getTextContent());
                    }
                    found.add(new Flake(testCase.getAttribute("classname"), testCase.getAttribute("name"),
                            attempts.size(), firstLine(message)));
                }
            }
        }
        found.sort(Comparator.comparing(Flake::className)
                .thenComparing(Flake::name)
                .thenComparingInt(Flake::attempts)
                .thenComparing(Flake::message));
        return found;
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        int budget = Integer.MAX_VALUE;
        if (args.length == 3 && args[0].equals("--budget")) {
            try {
                budget = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                budget = -1;
            }
            args = new String[] {args[2]};
        }
        if (args.length != 1 || budget < 0) {
            err.println("usage: java scripts/ci/ReportFlakes.java [--budget N] <surefire-reports-dir>");
            return 2;
        }
        Path dir = Path.of(args[0]);
        if (SurefireReports.files(dir).isEmpty()) {
            return 0; // the build stopped before any test ran: nothing to say
        }
        var flakes = flakyTests(dir);
        out.println("### Flaky tests");
        if (flakes.isEmpty()) {
            out.println("None: no test needed a rerun.");
            return 0;
        }
        out.println(flakes.size() + " test(s) failed and then passed on a rerun. Each one is a race worth fixing.");
        out.println();
        out.println("| Test | Failed attempts | First failure |");
        out.println("|---|---|---|");
        for (Flake flake : flakes) {
            String test = flake.className() + "." + flake.name();
            out.println("| `" + test + "` | " + flake.attempts() + " | "
                    + truncate(flake.message().replace('|', '/'), 200) + " |");
            // Annotations go to the log, not the summary file.
            err.println("::warning title=Flaky test::" + test + " passed only on a rerun: "
                    + truncate(flake.message(), 200));
        }
        if (flakes.size() > budget) {
            out.println();
            out.println("**Over the budget of " + budget + " flaky tests: the build fails.**");
            err.println("::error title=Too many flaky tests::" + flakes.size() + " tests passed only on a rerun, "
                    + "more than the budget of " + budget + ". A rerun pass is not a pass: fix the races.");
            return 1;
        }
        return 0;
    }

    private static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }
}
