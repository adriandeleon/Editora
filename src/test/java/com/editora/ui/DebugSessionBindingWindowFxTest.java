package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import com.editora.command.CommandRegistry;
import com.editora.dap.DapManager;
import com.editora.dap.FakeDebugAdapter;
import com.editora.editor.EditorBuffer;
import com.editora.testkit.Await;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Two sessions at once, and what is done later for one of them: it is done in that session, whichever is focused by
 * then, and not at all once it was stopped. The answer to "Stop and debug this file?" is about the session asked
 * about even when another one stopped (and took the focus) while the question was open; the toolbar's Pause and
 * Restart are the focused session's while another session's event is handled. Against a {@link FakeDebugAdapter}
 * reached as Ruby's rdbg is, as {@code SeveralDebugSessionsWindowFxTest}.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Tag("fx")
class DebugSessionBindingWindowFxTest {

    private FxWindowFixture fx;
    private DebugCoordinator debug;
    private FakeDebugAdapter adapter;
    private Path first;
    private Path second;
    private Path third;

    @BeforeAll
    void setUp() throws Exception {
        assumeFalse(File.pathSeparatorChar == ';', "the stand-in is a shell script");
        FxTestSupport.bootToolkit();
        adapter = new FakeDebugAdapter(false);
        fx = FxWindowFixture.create();
        debug = FxTestSupport.field(fx.controller, "debugCoordinator");
        Path root = Files.createDirectories(fx.configDir.resolve("pair")).toRealPath();
        first = Files.writeString(root.resolve("server.rb"), "x = 1\nx += 1\nputs x\n");
        second = Files.writeString(root.resolve("client.rb"), "y = 1\ny += 1\nputs y\n");
        third = Files.writeString(root.resolve("worker.rb"), "z = 1\nz += 1\nputs z\n");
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

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
        if (adapter != null) {
            adapter.close();
        }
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

    private void run(String command) throws Exception {
        FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(fx.controller, "registry")).run(command));
    }

    private EditorBuffer open(Path file) throws Exception {
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(file));
        await(
                file.getFileName() + " in front",
                () -> call(() -> fx.controller.activeBuffer() != null
                        && file.equals(fx.controller.activeBuffer().getPath())));
        return FxTestSupport.callOnFx(fx.controller::activeBuffer);
    }

    private static String console(DebugPanel panel) {
        return call(() -> FxTestSupport.<CodeArea>field(panel, "console").getText());
    }

    private static boolean execLine(EditorBuffer b, int line) {
        return call(
                () -> b.getFocusedArea().getParagraph(line).getParagraphStyle().contains("exec-line"));
    }

    private static long setBreakpoints(FakeDebugAdapter.Session session) {
        return session.requests.stream().filter("setBreakpoints"::equals).count();
    }

    @Test
    void whatIsDoneLaterForASessionIsDoneInItAndAStopCancelsIt() throws Exception {
        open(first);
        run("debug.start");
        FakeDebugAdapter.Session one = adapter.awaitSession();
        one.awaitRequest("launch");
        one.framePath = first.toString();
        DebugSession a = call(() -> debug.sessions().focused());
        await("the server running", () -> call(a.dap::state) == DapManager.State.RUNNING);

        open(second);
        debug.fileLaunch.retargetChoice = (question, both) -> DebugFileLaunch.Retarget.BOTH;
        run("debug.start");
        FakeDebugAdapter.Session two = adapter.awaitSession();
        two.awaitRequest("launch");
        two.framePath = second.toString();
        DebugSession b = call(() -> debug.sessions().focused());
        assertNotSame(a, b);
        await("the client running", () -> call(b.dap::state) == DapManager.State.RUNNING);

        // A step made for A runs in A, though B is focused when it runs; one made before A's Stop never runs.
        List<DebugSession> ranIn = new ArrayList<>();
        Runnable forA = call(() -> debug.inSession(a, () -> debug.untilStopped(() -> ranIn.add(debug.s()))));
        Runnable cancelled = call(() -> debug.inSession(a, () -> debug.untilStopped(() -> ranIn.add(null))));
        FxTestSupport.runOnFx(forA);
        assertEquals(List.of(a), ranIn, "in the session it was made for, not the focused one");
        FxTestSupport.runOnFx(() ->
                debug.inSession(b, () -> debug.untilStopped(() -> ranIn.add(b))).run());
        assertEquals(List.of(a, b), ranIn);

        // The server stops: the toolbar's Pause is its (it is paused), even while the client's event is handled.
        one.frameLine = 2;
        one.stop(1, "breakpoint");
        await("the server shown", () -> call(() -> debug.sessions().focused()) == a);
        await("suspended", () -> call(a.dap::state) == DapManager.State.SUSPENDED);
        assertTrue(call(() -> debug.inSession(b, debug::programRunning)), "the client runs");
        assertFalse(
                call(() -> debug.inSession(b, debug::focusedProgramRunning)),
                "what the toolbar offers is the focused (paused) session's");
        run("debug.continue");
        await("the server running again", () -> call(a.dap::state) == DapManager.State.RUNNING);

        // F5 on a third file asks about A; B takes the focus while the question is open (it stopped). Stop is
        // about A: A's launch ends and the third file is debugged in A; B runs on.
        open(third);
        debug.fileLaunch.retargetChoice = (question, both) -> {
            debug.focusSession(b);
            return DebugFileLaunch.Retarget.STOP;
        };
        run("debug.start");
        FakeDebugAdapter.Session three = adapter.awaitSession();
        three.awaitRequest("launch");
        await("the server stopped", () -> one.disconnected.getCount() == 0);
        assertEquals(1, two.disconnected.getCount(), "the client, focused meanwhile, was not stopped");
        assertSame(a, call(() -> debug.sessions().focused()), "the third file is debugged in the session asked about");
        assertEquals(DapManager.State.RUNNING, call(b.dap::state));

        // A's Stop: a step it made before does nothing afterwards.
        FxTestSupport.runOnFx(() -> debug.inSession(a, debug::stop));
        FxTestSupport.runOnFx(cancelled);
        assertEquals(List.of(a, b), ranIn, "stopped since: nothing done");

        debug.fileLaunch.retargetChoice = null;
        run("debug.stopAll");
        await("all ended", () -> two.disconnected.getCount() == 0 && three.disconnected.getCount() == 0);
    }
}
