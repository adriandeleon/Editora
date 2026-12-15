package com.editora.ui;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;

import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.agent.FakeAcpAgent;
import com.editora.claudecli.ClaudePlanUsage;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("fx")
class FxWindowFixtureLifecycleFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void disposalStopsOwnedWorkersDeletesConfigurationAndIsIdempotent() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            FileWorkflowCoordinator workflows = FxTestSupport.field(fx.controller, "fileWorkflows");
            ExecutorService saveWorker = FxTestSupport.field(workflows, "autoSaveExecutor");
            ExecutorService loadWorkers = FxTestSupport.field(workflows, "fileLoadExecutor");
            Object configWriter = FxTestSupport.field(fx.shared, "writer");
            ExecutorService configWorker = FxTestSupport.field(configWriter, "io");
            Object historyService = FxTestSupport.field(fx.shared, "historyService");
            ExecutorService historyWorker = FxTestSupport.field(historyService, "exec");
            Path configDir = fx.configDir;

            async.awaitWorker(saveWorker);
            async.awaitWorker(loadWorkers);
            async.awaitWorker(configWorker);
            async.awaitWorker(historyWorker);
            async.awaitFx();

            fx.dispose();

            assertTrue(saveWorker.isShutdown());
            assertTrue(loadWorkers.isShutdown());
            assertTrue(configWorker.isShutdown());
            assertTrue(historyWorker.isShutdown());
            assertFalse(Files.exists(configDir));
            fx.dispose();
        }
    }

    /**
     * Regression (2026-12-11): closing an ADE window stops its agents without waiting for them, and the fixture
     * returned with them still ending, each in the test's {@code @TempDir} (a session's worktree) as JUnit deleted it.
     * Disposal now stops every agent started since the fixture was built and returns once each has ended: here one
     * that a polite stop does not end ({@link FakeAcpAgent#HOLD_EXIT}).
     */
    @Test
    void disposalReturnsOnceTheAgentsItsWindowsStartedHaveEnded(@TempDir Path work) throws Exception {
        FxWindowFixture fx = FxWindowFixture.create();
        Files.createFile(work.resolve(FakeAcpAgent.HOLD_EXIT));
        Process agent = new ProcessBuilder(FakeAcpAgent.command("ok"))
                .directory(work.toFile())
                .start();
        try {
            ProcessRegistry.track(agent, ProcessLabel.of(ProcessKind.AGENT, "fake", work));
            try (BufferedReader err =
                    new BufferedReader(new InputStreamReader(agent.getErrorStream(), StandardCharsets.UTF_8))) {
                assertEquals("fake agent ready", err.readLine(), "its shutdown is held from here");
            }

            fx.dispose();

            assertFalse(agent.isAlive(), "the agent ended before the fixture returned");
        } finally {
            agent.destroyForcibly();
        }
    }

    /**
     * A window the test's window owns goes with it, as on a desktop, where closing a window closes the windows it
     * owns. A Settings window left showing over a disposed window used to be hidden later by whichever test hid
     * other windows (PerfBudgetFxTest): its close committed the field being typed in, which re-applied settings to
     * every window of the disposed fixture and failed that later test on an executor the disposal had shut down.
     */
    @Test
    void disposalClosesTheWindowsItsWindowOwnsWhileItsServicesStillRun() throws Exception {
        FxWindowFixture fx = FxWindowFixture.create();
        Stage settings;
        try {
            settings = FxTestSupport.callOnFx(() -> {
                Stage main = FxTestSupport.field(fx.controller, "stage");
                SettingsWindow window = fx.controller.settingsWindow;
                window.show(main);
                // Typed but not committed: the Settings window commits it when it closes.
                TextField gitPath = FxTestSupport.field(FxTestSupport.field(window, "gitPages"), "gitPathField");
                gitPath.setText("git-typed-before-close");
                return FxTestSupport.<Stage>field(window, "stage");
            });
            assertTrue(FxTestSupport.callOnFx(settings::isShowing), "the Settings window is open");
        } finally {
            fx.dispose();
        }
        assertFalse(FxTestSupport.callOnFx(settings::isShowing), "closing the window closes its Settings window");
        assertEquals(
                0L,
                (long) FxTestSupport.callOnFx(() -> Window.getWindows().stream()
                        .filter(w -> w.isShowing() && w instanceof Stage s && s.getOwner() == settings.getOwner())
                        .count()),
                "no window the disposed window owns is left showing");
        assertEquals(
                "git-typed-before-close",
                fx.shared.getSettings().getGitPath(),
                "the typed field was committed while the window's services still ran");
    }

    /**
     * A test that opened the ADE window and left it to the disposal (CommandSweepFxTest's window.openAde, in each of
     * its six states) must not leave its windows behind. The ADE's sessions listen to app-wide state ({@link
     * ClaudePlanUsage#global()}), and an ADE window the disposal did not close kept that listener, and through it
     * the window manager and every window of the fixture, for the rest of the JVM: some 170 MB a time, about 1 GB
     * after CommandSweepFxTest alone, carried by every FX test class that ran after it on the same CI shard.
     */
    @Test
    void disposalReleasesTheWindowsOfAFixtureThatOpenedTheAde() throws Exception {
        int listening = planUsageListeners();

        // Only ever referenced inside the call: a local here would itself keep the window manager reachable.
        WeakReference<WindowManager> manager = openTheAdeAndDispose();

        assertEquals(listening, planUsageListeners(), "the disposed ADE window still listens to the plan usage");
        assertTrue(collected(manager), "the disposed fixture's window manager is still reachable");
    }

    private WeakReference<WindowManager> openTheAdeAndDispose() throws Exception {
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
            Await.until(
                    () -> {
                        try {
                            return FxTestSupport.callOnFx(
                                    () -> fx.ade() != null && fx.ade().isBuilt());
                        } catch (Exception e) {
                            return false;
                        }
                    },
                    "the ADE window built");
        } finally {
            fx.dispose();
        }
        return new WeakReference<>(fx.windowManager, released);
    }

    private final ReferenceQueue<Object> released = new ReferenceQueue<>();

    private static int planUsageListeners() {
        return FxTestSupport.<List<?>>field(ClaudePlanUsage.global(), "listeners")
                .size();
    }

    /** Whether {@code ref} is cleared after a few collections, the FX queue drained before each. */
    private boolean collected(WeakReference<?> ref) throws Exception {
        for (int attempt = 0; attempt < 40 && ref.get() != null; attempt++) {
            FxTestSupport.drainFx(); // a pending event can hold the last edge
            System.gc();
            released.remove(150);
        }
        return ref.get() == null;
    }
}
