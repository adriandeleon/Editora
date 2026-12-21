package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

import com.editora.config.RunConfiguration;
import com.editora.config.Settings;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.dap.DebugAdapterLocator;
import com.editora.i18n.Messages;
import com.editora.process.ProcessRunner;
import com.editora.project.DebugLaunch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The ADE's Debug on an npm script, end to end with the real vscode-js-debug, Node.js and npm (skipped without them):
 * the folder's own debugger runs {@code npm run dev} under js-debug, as an IDE window's Debug does, and a breakpoint in
 * the file the script runs with {@code node} stops there.
 */
@Tag("fx")
class WindowlessNpmDebugIntegrationTest {

    private DapManager manager;

    @BeforeAll
    static void bootFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyRunning) {
            // another test booted it
        }
        Platform.setImplicitExit(false);
        Messages.init("en");
    }

    @AfterEach
    void stop() throws Exception {
        if (manager != null) {
            DapManager m = manager;
            CountDownLatch done = new CountDownLatch(1);
            Platform.runLater(() -> {
                m.shutdown();
                done.countDown();
            });
            done.await(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void anNpmScriptStopsAtABreakpointInTheFileItRuns(@TempDir Path tmp) throws Exception {
        Path home = Path.of(System.getProperty("user.home"));
        assumeTrue(DebugAdapterLocator.locateJsDebugServer("", home).isPresent(), "needs vscode-js-debug");
        assumeTrue(onPath("npm") && onPath("node"), "needs npm and node on the PATH");
        Path dir = Files.createDirectories(tmp.resolve("web")).toRealPath();
        Files.writeString(dir.resolve("package.json"), "{\"name\":\"web\",\"scripts\":{\"dev\":\"node app.js\"}}\n");
        Path app = dir.resolve("app.js");
        Files.writeString(app, "const a = 20;\nconst b = a + 1;\nconsole.log(a + b);\n"); // breakpoint: line 1

        DebugLaunch launch = WindowlessDebugLaunches.npmConfig(
                dir,
                new Settings(),
                new RunConfiguration("npm run dev", "npm", "dev", "", "", "", "", "", "", "", "", "", "", false, ""),
                List.of());
        assertEquals("npm run dev", launch.label());

        manager = new DapManager(null);
        BlockingQueue<List<DapModels.StackFrameInfo>> stops = new LinkedBlockingQueue<>();
        List<String> errors = new CopyOnWriteArrayList<>();
        manager.setListener(new DapManager.Listener() {
            @Override
            public void onState(DapManager.State state) {}

            @Override
            public void onStopped(int threadId, String reason, List<DapModels.StackFrameInfo> frames) {
                stops.add(frames);
            }

            @Override
            public void onOutput(String text, String category) {}

            @Override
            public void onError(String message) {
                errors.add(message);
            }
        });
        manager.setBreakpointsSupplier(() ->
                List.of(new DapModels.FileBreakpoints(app, List.of(new DapModels.LineBreakpoint(1, null, null)))));
        CompletableFuture<Boolean> configured = new CompletableFuture<>();
        Platform.runLater(() -> {
            manager.configure(true, "", false, "", true, "");
            launch.start(manager, errors::add);
            configured.complete(true);
        });
        configured.get(10, TimeUnit.SECONDS);

        List<DapModels.StackFrameInfo> frames = stops.poll(90, TimeUnit.SECONDS);
        if (frames == null || frames.isEmpty()) {
            fail("the breakpoint in app.js never hit; errors: " + errors);
        }
        DapModels.StackFrameInfo top = frames.get(0);
        assertNotNull(top.file(), "the stop has a file; errors: " + errors);
        assertEquals(app, top.file().toRealPath(), "stopped in the file the script runs");
        assertEquals(1, top.line(), "at the breakpoint");
        Platform.runLater(manager::resume);
    }

    private static boolean onPath(String program) {
        try {
            return !ProcessRunner.resolveExecutable(List.of(program)).isEmpty()
                    && Files.isRegularFile(Path.of(
                            ProcessRunner.resolveExecutable(List.of(program)).get(0)));
        } catch (RuntimeException e) {
            return false;
        }
    }
}
