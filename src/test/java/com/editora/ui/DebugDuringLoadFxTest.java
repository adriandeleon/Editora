package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import com.editora.command.CommandRegistry;
import com.editora.config.Breakpoint;
import com.editora.dap.DapManager;
import com.editora.dap.FakeDebugAdapter;
import com.editora.editor.EditorBuffer;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.debug.SetBreakpointsArguments;
import org.eclipse.lsp4j.debug.SourceBreakpoint;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * A session started while its file is still being read is given that file's breakpoints. The test runs against a
 * {@link FakeDebugAdapter} reached as Ruby's rdbg is (an external adapter, as Delve is). It opens the file and starts
 * Debug in one turn of the FX thread, and holds the read until the session has begun. Before the fix, three things
 * went wrong:
 * <ul>
 *   <li>The session took the tab's empty text for the text its program runs. Every breakpoint of the file then
 *       looked added since the launch, and none was sent.
 *   <li>The breakpoints the read brought from the store were never sent.
 *   <li>A change made before the session's client was there was dropped.
 * </ul>
 * A Go probe in a busy test JVM hit the first about once in a few hundred runs, and its program ran to its end.
 * {@code DebugDuringLoadProbeFxTest} runs the same flow on Delve and debugpy.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Tag("fx")
class DebugDuringLoadFxTest {

    private FxWindowFixture fx;
    private DapManager manager;
    private DebugCoordinator debug;
    private FakeDebugAdapter adapter;
    private Path root;

    @BeforeAll
    void setUp() throws Exception {
        assumeFalse(File.pathSeparatorChar == ';', "the stand-in is a shell script");
        FxTestSupport.bootToolkit();
        adapter = new FakeDebugAdapter(false);
        fx = FxWindowFixture.create();
        manager = FxTestSupport.field(fx.controller, "dapManager");
        debug = FxTestSupport.field(fx.controller, "debugCoordinator");
        root = Files.createDirectories(fx.configDir.resolve("during-load")).toRealPath();
        String jvm = ProcessHandle.current().info().command().orElse("java");
        Path rdbg = fx.configDir.resolve("rdbg");
        Files.writeString(
                rdbg,
                "#!/bin/sh\nexec '" + jvm + "' -cp '" + System.getProperty("java.class.path")
                        + "' com.editora.dap.RelayAdapterMain announce-rdbg " + adapter.port() + "\n");
        assertTrue(rdbg.toFile().setExecutable(true));
        FxTestSupport.runOnFx(() -> {
            fx.shared.getSettings().setDebugSupport(true);
            fx.shared.getSettings().setRubyDebugPath(rdbg.toString());
            debug.applySupport();
        });
        await("Ruby debugging available", () -> call(() -> debug.debugEffectiveFor("ruby")));
    }

    @AfterEach
    void endSession() throws Exception {
        fx.controller.fileWorkflows.beforeOpenReadForTest = null;
        FxTestSupport.runOnFx(() -> {
            manager.stop();
            fx.controller.closeAllTabs();
        });
        await("stopped", () -> !call(manager::isActive));
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
        if (adapter != null) {
            adapter.close();
        }
    }

    @Test
    void aBreakpointSetOnTheTabAsItIsReadIsSent() throws Exception {
        Path script = Files.writeString(root.resolve("set.rb"), "a = 1\nb = a + 1\nputs b\n");
        startWhileRead(script, 1, false);
    }

    @Test
    void aStoredBreakpointOfAFileStillBeingReadIsSentOnceItsTextLands() throws Exception {
        Path script = Files.writeString(root.resolve("stored.rb"), "a = 1\nb = a + 1\nputs b\n");
        startWhileRead(script, 1, true);
    }

    /**
     * Opens {@code script} and starts Debug in one FX turn, its read held until the session has begun; the adapter is
     * given the breakpoint on 0-based {@code line}, which is set on the tab as it is read or ({@code stored}) was stored
     * before the open.
     */
    private void startWhileRead(Path script, int line, boolean stored) throws Exception {
        CountDownLatch read = new CountDownLatch(1);
        fx.controller.fileWorkflows.beforeOpenReadForTest = () -> {
            try {
                read.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        boolean loading = FxTestSupport.callOnFx(() -> {
            if (stored) {
                DebugCoordinator.Ops ops = FxTestSupport.field(debug, "ops");
                String text = Files.readAllLines(script).get(line).strip();
                ops.breakpointMap().put(DebugCoordinator.key(script), List.of(Breakpoint.plain(line, text)));
            }
            fx.controller.fileWorkflows.openPath(script);
            EditorBuffer b = fx.controller.activeBuffer();
            boolean shell = b != null && script.equals(b.getPath()) && b.isLoading();
            if (shell) {
                if (!stored) {
                    b.toggleBreakpoint(line);
                }
                ((CommandRegistry) FxTestSupport.field(fx.controller, "registry")).run("debug.start");
            }
            return shell;
        });
        assertTrue(loading, "the file is still being read as Debug starts");
        await("the session started", () -> call(manager::state) != DapManager.State.INACTIVE);
        fx.controller.fileWorkflows.beforeOpenReadForTest = null;
        read.countDown();
        FakeDebugAdapter.Session session = adapter.awaitSession();
        assertTrue(session.configured.await(20, TimeUnit.SECONDS), "configured");
        await(
                "the adapter given " + script.getFileName() + ":" + (line + 1),
                () -> sent(session, script).equals(List.of(line + 1)));
        EditorBuffer b = FxTestSupport.callOnFx(() -> fx.controller.openBufferFor(script));
        await("its lines worked out", () -> call(() -> debug.linesKnown(b, () -> {})));
        assertFalse(
                call(() -> debug.lineMap(b).changed()),
                "the program runs the file as it was read, not the tab's empty text before");
    }

    /** The lines (1-based) of the last {@code setBreakpoints} {@code session} was sent for {@code script}. */
    private static List<Integer> sent(FakeDebugAdapter.Session session, Path script) {
        List<Integer> lines = List.of();
        for (SetBreakpointsArguments a : session.breakpoints) {
            if (a.getSource() != null && script.toString().equals(a.getSource().getPath())) {
                lines = a.getBreakpoints() == null
                        ? List.of()
                        : Arrays.stream(a.getBreakpoints())
                                .map(SourceBreakpoint::getLine)
                                .toList();
            }
        }
        return lines;
    }

    private interface Check<T> {
        T get() throws Exception;
    }

    private static <T> T call(Check<T> check) {
        try {
            return FxTestSupport.callOnFx(check::get);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void await(String what, BooleanSupplier condition) throws InterruptedException {
        Await.until(condition, what, Duration.ofSeconds(20));
    }
}
