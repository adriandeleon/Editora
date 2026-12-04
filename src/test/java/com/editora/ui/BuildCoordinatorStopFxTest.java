package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Label;
import javafx.scene.control.TreeView;

import com.editora.build.BuildAction;
import com.editora.build.BuildTool;
import com.editora.build.BuildTrust;
import com.editora.config.Settings;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Maven review B5 and B13 on {@link BuildCoordinator}: a build the user stops ends as "Stopped" in the console
 * header, the status bar and the Test Results hook (not as SIGTERM's 143), and a run asked for while another is
 * in progress offers "Stop and run" — accepted, the running build is stopped and the new one starts from its
 * exit; declined, the old busy status stands. The build is a real {@code sh} script that sleeps, so a Stop is a
 * genuine kill whose exit lands asynchronously.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BuildCoordinatorStopFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        Assumptions.assumeFalse(System.getProperty("os.name", "").toLowerCase().contains("win"), "needs a POSIX sh");
    }

    private static final class FakeHost extends CoordinatorHostStub {
        final Settings settings = new Settings();
        final List<String> statuses = new ArrayList<>();

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public void setStatus(String message) {
            statuses.add(message);
        }

        String lastStatus() {
            return statuses.isEmpty() ? null : statuses.get(statuses.size() - 1);
        }
    }

    private static final class FakeOps implements BuildCoordinator.Ops {
        Path projectRoot;

        @Override
        public Path projectRoot() {
            return projectRoot;
        }

        @Override
        public void openTasks() {}

        @Override
        public void openConsole() {}

        @Override
        public void setToolWindowsAvailable(boolean available) {}

        @Override
        public boolean isTrusted(Path root) {
            return true;
        }

        @Override
        public boolean confirmTrust(Path root, BuildTrust.Summary summary) {
            return true;
        }

        @Override
        public void trust(Path root) {}
    }

    /** Records what the Test Results seam was told. */
    private static final class RecordingHook implements TestRunHook {
        final List<String> events = new ArrayList<>();

        @Override
        public boolean onTestRunStart(
                BuildTool tool, Path workingDir, List<String> taskArgs, List<String> toggleArgs, List<String> argv) {
            events.add("start");
            return true;
        }

        @Override
        public void onTestOutput(String line, boolean stderr) {
            events.add("output " + line); // on the FX thread, through the default prepareTestOutput
        }

        @Override
        public void onTestExit(int code) {
            events.add("exit " + code);
        }

        @Override
        public void onTestStopped(int code) {
            events.add("stopped " + code);
        }

        @Override
        public void onTestError(String message) {
            events.add("error");
        }
    }

    /** A Maven coordinator whose "mvn" is a script that sleeps until killed, in a detected pom.xml folder. */
    private static BuildCoordinator sleepingMaven(FakeHost host, BuildOutput console, Path dir) throws Exception {
        Path script = dir.resolve("fake-mvn.sh");
        Files.writeString(script, "#!/bin/sh\necho started\nsleep 30\n");
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
        Files.writeString(dir.resolve("pom.xml"), "<project><artifactId>demo</artifactId></project>");
        host.settings.setMavenSupport(true);
        host.settings.setMavenCommand(script.toString());
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        BuildCoordinator c = new BuildCoordinator(BuildTool.MAVEN, host, ops, console);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(c::isDetected, "pom.xml detection");
        return c;
    }

    private static String consoleHeader(BuildOutputPanel console) {
        BuildToolPanel panel = (BuildToolPanel) console.getTabs().get(0).getContent();
        Label status = FxTestSupport.field(panel, "status");
        return status.getText();
    }

    @Test
    void stopEndsAsStoppedNotAsTheKilledProcessesExitCode(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        BuildOutput console = new BuildOutput();
        BuildCoordinator c = sleepingMaven(host, console, dir);

        FxTestSupport.runOnFx(() -> c.runTask(List.of("clean", "verify"), List.of()));
        waitUntil(c::isRunning, "the build started");
        FxTestSupport.runOnFx(c::stop);
        waitUntil(() -> !c.isRunning(), "the build's exit was delivered");
        FxTestSupport.runOnFx(() -> {});

        String stopped = tr("status.build.stopped", BuildTool.MAVEN.displayName());
        assertEquals(stopped, host.lastStatus(), "the status bar keeps 'stopped' after the exit: " + host.statuses);
        assertFalse(
                host.statuses.contains(tr("status.build.exit", BuildTool.MAVEN.displayName(), 143)),
                "no 'exited with code 143' anywhere: " + host.statuses);
        assertEquals(tr("run.stopped"), FxTestSupport.callOnFx(() -> consoleHeader(console.panel())));
    }

    @Test
    void aStoppedTestRunTellsTheTestResultsHookItWasStopped(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        BuildCoordinator c = sleepingMaven(host, new BuildOutput(), dir);
        RecordingHook hook = new RecordingHook();
        c.setTestRunHook(hook);

        FxTestSupport.runOnFx(() -> c.runTask(List.of("test"), List.of()));
        waitUntil(c::isRunning, "the test run started");
        // The claimed run's output goes to the hook. Stopped before the script's first line was read, the line
        // never came, and whether the run's output path was exercised at all was a matter of timing.
        waitUntil(() -> hook.events.contains("output started"), "the hook to be handed the run's output");
        FxTestSupport.runOnFx(c::stop);
        waitUntil(() -> !c.isRunning(), "the test run's exit was delivered");

        assertEquals(List.of("start", "output started"), hook.events.subList(0, 2));
        assertTrue(hook.events.get(2).startsWith("stopped "), "the hook hears 'stopped', not 'exit': " + hook.events);
        assertEquals(3, hook.events.size(), hook.events.toString());
    }

    @Test
    void aSecondRunWhileBusyOffersStopAndRunAndStartsFromTheStoppedBuildsExit(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        BuildCoordinator c = sleepingMaven(host, new BuildOutput(), dir);
        List<String> asked = new ArrayList<>();
        c.setStopAndRunPrompt((toolName, task) -> {
            asked.add(toolName + ": " + task);
            return true;
        });

        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));
        waitUntil(c::isRunning, "the first build started");
        FxTestSupport.runOnFx(() -> c.runTask(List.of("verify", "-DskipTests"), List.of()));
        assertEquals(List.of(BuildTool.MAVEN.displayName() + ": verify -DskipTests"), asked);

        waitUntil(
                () -> c.isRunning() && List.of("verify", "-DskipTests").equals(lastTaskArgs(c)),
                "the second build started once the first one's exit was delivered");
        assertTrue(
                host.lastStatus()
                        .startsWith(tr("status.build.started", BuildTool.MAVEN.displayName(), "verify -DskipTests")),
                host.statuses.toString()); // "… in <folder>": the status names the root
        assertTrue(
                host.statuses.contains(tr("status.build.stopped", BuildTool.MAVEN.displayName())),
                "the first build was stopped on the way: " + host.statuses);

        FxTestSupport.runOnFx(c::stop);
        waitUntil(() -> !c.isRunning(), "cleanup");
    }

    /** The question itself, answered through the hook with no window: only its action stops the running build. */
    @Test
    void theStopAndRunQuestionIsAnsweredWithNoDialog(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        BuildCoordinator c = sleepingMaven(host, new BuildOutput(), dir);
        try (DialogAnswers answers = DialogAnswers.pressing(ButtonBar.ButtonData.CANCEL_CLOSE)) {
            FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));
            waitUntil(c::isRunning, "the first build started");

            FxTestSupport.runOnFx(() -> c.runTask(List.of("verify", "-DskipTests"), List.of()));
            Dialogs.Asked asked = answers.only();
            Confirm.Question words =
                    BuildCoordinator.stopAndRunQuestion(BuildTool.MAVEN.displayName(), "verify -DskipTests");
            assertEquals(words.title(), asked.title());
            assertEquals(words.header(), asked.header());
            assertEquals(words.message(), asked.content());
            assertEquals(
                    List.of(
                            new Dialogs.Answer(words.action(), ButtonBar.ButtonData.OK_DONE, false, true),
                            new Dialogs.Answer(tr("dialog.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE, true, false)),
                    asked.answers());
            assertEquals(tr("status.build.busy", BuildTool.MAVEN.displayName()), host.lastStatus());
            assertTrue(c.isRunning() && List.of("compile").equals(lastTaskArgs(c)), "Cancel: still the first build");

            answers.nowClosing();
            FxTestSupport.runOnFx(() -> c.runTask(List.of("verify", "-DskipTests"), List.of()));
            assertTrue(c.isRunning() && List.of("compile").equals(lastTaskArgs(c)), "closed: still the first build");

            answers.nowPressing(words.action());
            FxTestSupport.runOnFx(() -> c.runTask(List.of("verify", "-DskipTests"), List.of()));
            waitUntil(
                    () -> c.isRunning() && List.of("verify", "-DskipTests").equals(lastTaskArgs(c)),
                    "the second build started once the first one's exit was delivered");
            assertTrue(
                    host.statuses.contains(tr("status.build.stopped", BuildTool.MAVEN.displayName())),
                    "the first build was stopped on the way: " + host.statuses);
            assertEquals(3, answers.asked().size());
        } finally {
            FxTestSupport.runOnFx(c::stop);
            waitUntil(() -> !c.isRunning(), "cleanup");
        }
    }

    @Test
    void decliningStopAndRunLeavesTheRunningBuildAlone(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        BuildCoordinator c = sleepingMaven(host, new BuildOutput(), dir);
        c.setStopAndRunPrompt((toolName, task) -> false);

        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));
        waitUntil(c::isRunning, "the first build started");
        FxTestSupport.runOnFx(() -> c.rerunLast());
        FxTestSupport.runOnFx(() -> {});

        assertEquals(tr("status.build.busy", BuildTool.MAVEN.displayName()), host.lastStatus());
        assertTrue(c.isRunning(), "still the first build");
        FxTestSupport.runOnFx(c::stop);
        waitUntil(() -> !c.isRunning(), "cleanup");
        assertEquals(tr("status.build.stopped", BuildTool.MAVEN.displayName()), host.lastStatus());
    }

    @Test
    void theTasksTreeGreysRunWhileABuildRuns() throws Exception {
        FxTestSupport.runOnFx(() -> {
            BuildActionsTree tree = new BuildActionsTree();
            // Run is also greyed until a task row is selected: give it one task and select it.
            tree.setProvider(active -> List.of(new BuildAction.Section(
                    "Lifecycle", List.of(new BuildAction.Task("compile", List.of("compile"))))));
            FxTestSupport.<TreeView<?>>field(tree, "tree").getSelectionModel().select(1);
            Button run = FxTestSupport.field(tree, "runButton");
            Button stop = FxTestSupport.field(tree, "stopButton");
            assertFalse(run.isDisable());
            assertTrue(stop.isDisable());
            tree.setRunning(true);
            assertTrue(run.isDisable(), "Run is greyed while a build runs");
            assertFalse(stop.isDisable());
            tree.setRunning(false);
            assertFalse(run.isDisable());
        });
    }

    private static List<String> lastTaskArgs(BuildCoordinator c) {
        return FxTestSupport.field(c, "lastTaskArgs");
    }

    private static void waitUntil(FxCheck condition, String what) throws Exception {
        if (!Await.holdsWithin(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(condition::check);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                Duration.ofSeconds(10))) {
            fail("Timed out waiting for: " + what);
        }
    }

    @FunctionalInterface
    private interface FxCheck {
        boolean check();
    }
}
