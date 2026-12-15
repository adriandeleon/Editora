package com.editora.project;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.editora.build.BuildService;
import com.editora.config.Settings;
import com.editora.test.TestCounts;
import com.editora.test.TestRun;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A folder's windowless test runs (ADE M2, step 3): the task a run derives from a file and line with no caret, the
 * results it reads from the reports this run wrote (never an earlier run's) or from the output, and what it refuses.
 */
class TestRunTrackerTest {

    @TempDir
    Path root;

    private static final String SOURCE = """
            package com.example;

            import org.junit.jupiter.api.Test;

            class SampleTest {
                @Test
                void passes() {
                    int x = 1;
                }

                @Test
                void failsAssertion() {
                    int y = 2;
                }
            }
            """;

    /** Records each run; the test plays the build's part through the listener. */
    static final class FakeBuilds implements TestRunTracker.Builds {
        final List<List<String>> runs = new ArrayList<>();

        BuildService.@Nullable Listener listener;

        boolean stopped;
        boolean shutDown;

        @Override
        public void run(Path dir, List<String> argv, BuildService.Listener l) {
            runs.add(argv);
            listener = l;
            l.onStart(String.join(" ", argv));
        }

        @Override
        public void stop() {
            stopped = true;
        }

        @Override
        public void shutdown() {
            shutDown = true;
        }

        BuildService.Listener listener() {
            return Objects.requireNonNull(listener, "no run started");
        }
    }

    private final FakeBuilds builds = new FakeBuilds();
    private final Settings settings = new Settings();

    private TestRunTracker tracker() {
        return new TestRunTracker(root, builds, () -> settings, false);
    }

    private Path mavenProject() throws IOException {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Path test = root.resolve("src/test/java/com/example/SampleTest.java");
        Files.createDirectories(test.getParent());
        Files.writeString(test, SOURCE);
        return test;
    }

    private Path reports() throws IOException {
        return Files.createDirectories(root.resolve("target/surefire-reports"));
    }

    private static String fixture() throws IOException {
        try (InputStream in = TestRunTrackerTest.class.getResourceAsStream("/test/TEST-com.example.SampleTest.xml")) {
            return new String(
                    Objects.requireNonNull(in, "fixture").readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    @Test
    void aMavenTestAtALineRunsThatTestAndReadsOnlyTheReportThisRunWrote() throws Exception {
        Path test = mavenProject();
        // A report an earlier run left: it must not stand for this run.
        Files.writeString(
                reports().resolve("TEST-com.example.OldTest.xml"),
                "<testsuite name=\"com.example.OldTest\" tests=\"1\"><testcase name=\"old\""
                        + " classname=\"com.example.OldTest\" time=\"0\"/></testsuite>");
        TestRunTracker tracker = tracker();
        assertEquals(-1, tracker.lastStart());

        assertNull(tracker.run(test, 14, false), "line 14 is inside failsAssertion's body");
        List<String> argv = builds.runs.get(0);
        assertEquals("mvn", argv.get(0));
        assertTrue(
                argv.stream().anyMatch(a -> a.startsWith("-Dtest=") && a.endsWith("SampleTest#failsAssertion")),
                argv::toString);
        TestRun run = Objects.requireNonNull(tracker.last());
        assertTrue(run.isRunning());
        assertTrue(tracker.lastStart() > 0);
        assertNotNull(tracker.run(test, 14, false), "a second run while the first goes on is refused");

        Files.writeString(reports().resolve("TEST-com.example.SampleTest.xml"), fixture());
        builds.listener().onExit(1);
        Await.until(() -> !run.isRunning(), "the run finishes after its reports are read");

        TestCounts c = run.counts();
        assertEquals(4, c.total(), "only SampleTest's four tests: OldTest's leftover report is not this run's");
        assertEquals(1, c.passed());
        assertEquals(1, c.failed());
        assertEquals(1, c.errored());
        assertEquals(1, c.skipped());
        assertEquals(1, run.exitCode());
    }

    @Test
    void aDebugRunForksTheTestJvmSuspendedOnThePortAndHandsOnEveryLine() throws Exception {
        Path test = mavenProject();
        TestRunTracker tracker = tracker();
        List<String> heard = new ArrayList<>();
        TestRunTracker.DebugRun run = tracker.runDebug(test, 14, false, 41_234, heard::add);
        assertNull(run.refusal());
        assertEquals(com.editora.build.BuildTool.MAVEN, run.tool());
        List<String> argv = builds.runs.get(0);
        assertTrue(argv.stream().anyMatch(a -> a.endsWith("SampleTest#failsAssertion")), argv::toString);
        assertTrue(
                argv.stream()
                        .anyMatch(a -> a.startsWith("-Dmaven.surefire.debug=")
                                && a.contains("suspend=y")
                                && a.endsWith("127.0.0.1:41234")),
                argv::toString);
        builds.listener().onOutput("[INFO]  T E S T S", false);
        assertEquals(List.of("[INFO]  T E S T S"), heard, "the debugger hears the build to know when to attach");
        assertTrue(Objects.requireNonNull(tracker.last()).isRunning(), "it is the folder's test run, as any run is");

        TestRunTracker.DebugRun again = tracker.runDebug(test, 14, false, 41_235, heard::add);
        assertNull(again.tool());
        assertNotNull(again.refusal(), "a second run while the first goes on is refused");
    }

    /** Debug Tests (docs/ade-debugger.md §2f): the whole suite, as Run Tests runs it, its test JVM suspended. */
    @Test
    void aDebugRunOfTheWholeSuiteRunsEveryTestWithTheJvmWaitingAndGoIsRefused() throws Exception {
        mavenProject();
        TestRunTracker tracker = tracker();
        TestRunTracker.DebugRun run = tracker.runDebugSuite(41_236, line -> {});
        assertNull(run.refusal());
        assertEquals(com.editora.build.BuildTool.MAVEN, run.tool());
        List<String> argv = builds.runs.get(0);
        assertEquals("test", argv.get(1), argv::toString);
        assertTrue(argv.stream().noneMatch(a -> a.startsWith("-Dtest=")), "every test: " + argv);
        assertTrue(argv.stream().anyMatch(a -> a.endsWith("127.0.0.1:41236")), argv::toString);
        builds.listener().onExit(0);
        Await.until(() -> !Objects.requireNonNull(tracker.last()).isRunning(), "the run finishes");

        Files.delete(root.resolve("pom.xml"));
        Files.writeString(root.resolve("go.mod"), "module ex\n");
        TestRunTracker.DebugRun go = tracker().runDebugSuite(41_237, line -> {});
        assertNull(go.tool());
        assertTrue(Objects.requireNonNull(go.refusal()).contains("Maven and Gradle"), go.refusal());
    }

    @Test
    void theWholeClassAndEveryTestRunWithoutAMethodFilter() throws Exception {
        Path test = mavenProject();
        TestRunTracker tracker = tracker();
        assertNull(tracker.run(test, 14, true));
        assertTrue(builds.runs.get(0).stream().anyMatch(a -> a.startsWith("-Dtest=") && a.endsWith("SampleTest")));
        builds.listener().onExit(0);
        Await.until(() -> !Objects.requireNonNull(tracker.last()).isRunning(), "the run finishes");

        assertNull(tracker.run(null, 0, false));
        assertEquals(List.of("mvn", "test"), builds.runs.get(1));
    }

    @Test
    void aLineOutsideEveryTestIsRefused() throws Exception {
        Path test = mavenProject();
        String refused = tracker().run(test, 1, false);
        assertNotNull(refused);
        assertTrue(refused.contains("No JUnit test at line 1"), refused);
        assertTrue(builds.runs.isEmpty());
    }

    @Test
    void goResultsComeFromTheOutput() throws Exception {
        Files.writeString(root.resolve("go.mod"), "module ex\n");
        TestRunTracker tracker = tracker();
        assertNull(tracker.run(null, 0, false));
        assertEquals(List.of("go", "test", "-json", "./..."), builds.runs.get(0));
        BuildService.Listener l = builds.listener();
        l.onOutput("{\"Action\":\"run\",\"Package\":\"ex/pkg\",\"Test\":\"TestA\"}", false);
        l.onOutput("{\"Action\":\"pass\",\"Package\":\"ex/pkg\",\"Test\":\"TestA\",\"Elapsed\":0.02}", false);
        l.onOutput("{\"Action\":\"run\",\"Package\":\"ex/pkg\",\"Test\":\"TestB\"}", false);
        l.onOutput("{\"Action\":\"fail\",\"Package\":\"ex/pkg\",\"Test\":\"TestB\",\"Elapsed\":0.01}", false);
        l.onExit(1);

        TestRun run = Objects.requireNonNull(tracker.last());
        assertFalse(run.isRunning());
        assertEquals(1, run.counts().passed());
        assertEquals(1, run.counts().failed());

        String refused = tracker.run(root.resolve("a_test.go"), 3, false);
        assertNotNull(refused, "Go runs every test, not one at a line");
        assertTrue(refused.contains("Only Maven and Gradle"), refused);
    }

    @Test
    void refusesWithNoBuildWithTheRunnerOffAndOnceClosed() throws Exception {
        TestRunTracker tracker = tracker();
        String none = tracker.run(null, 0, false);
        assertNotNull(none);
        assertTrue(none.contains("No Maven, Gradle, Go or Cargo build"), none);

        mavenProject();
        settings.setTestRunner(false);
        String off = tracker.run(null, 0, false);
        assertNotNull(off);
        assertTrue(off.contains("test runner is off"), off);

        settings.setTestRunner(true);
        tracker.close();
        assertTrue(builds.shutDown);
        assertNotNull(tracker.run(null, 0, false), "closed");
        assertTrue(builds.runs.isEmpty());
    }

    @Test
    void aBuildThatDoesNotStartEndsTheRun() throws Exception {
        mavenProject();
        TestRunTracker tracker = tracker();
        assertNull(tracker.run(null, 0, false));
        builds.listener().onError("mvn: not found");
        TestRun run = Objects.requireNonNull(tracker.last());
        assertFalse(run.isRunning(), "test_results must not wait for a run that never started");
        assertEquals(-1, run.exitCode());
        tracker.stop();
        assertTrue(builds.stopped);
    }
}
