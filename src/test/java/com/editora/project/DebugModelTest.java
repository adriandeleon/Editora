package com.editora.project;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.lsp.LspManager;
import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a folder's debug session keeps of what its manager reports (docs/ade-debugger.md §2a): the state a tool reads,
 * the stop, the console, the breakpoints' status and the end. {@link FolderDebuggerTest} drives a real session; this
 * plays the manager's events one by one, with a manager that has no adapter (it answers a scope request with none).
 */
class DebugModelTest {

    private final LspManager lsp = new LspManager((f, d) -> {}, (t, m) -> {});
    private final List<DebugModel> told = new ArrayList<>();
    private final DebugModel model =
            new DebugModel(Path.of("/r"), "agent-1", "FooTest.java:3", new DapManager(lsp), told::add);

    @AfterEach
    void tearDown() {
        lsp.shutdownAll();
    }

    private static DapModels.StackFrameInfo frame(int id, String name, Path file, int line) {
        return new DapModels.StackFrameInfo(id, name, file, line, 1, null, "", null);
    }

    @Test
    void untilTheManagerSaysOtherwiseItIsStartingAndNothingSteps() {
        assertEquals(Path.of("/r"), model.folder());
        assertEquals("agent-1", model.starter());
        assertEquals("FooTest.java:3", model.label());
        assertEquals(DebugModel.STARTING, model.state());
        assertFalse(model.resume());
        assertFalse(model.stepOver());
        assertFalse(model.stepInto());
        assertFalse(model.stepOut());
        List<String> refused = new ArrayList<>();
        model.evaluate("x", e -> refused.add("answered"), refused::add);
        assertEquals(List.of("The program is not paused: evaluate needs a paused frame."), refused);
        assertEquals(0, model.stopStamp());
        assertTrue(model.startStamp() > 0);

        model.onState(DapManager.State.INACTIVE); // not live yet: an inactive manager is still starting
        assertEquals(DebugModel.STARTING, model.state());
        assertFalse(model.ended());
    }

    @Test
    void aStopKeepsItsFramesWithOneBasedLinesAndARunClearsThem() {
        model.onState(DapManager.State.RUNNING);
        assertEquals("RUNNING", model.state());
        model.onStopped(
                7,
                "breakpoint",
                List.of(
                        frame(1, "adds", Path.of("/r/Foo.java"), 11),
                        new DapModels.StackFrameInfo(2, "<native>", null, -1, 0, null, "", null)));
        model.onState(DapManager.State.SUSPENDED);
        assertEquals("SUSPENDED", model.state());
        assertEquals("breakpoint", model.stopReason());
        assertTrue(model.stopStamp() > 0);
        McpBridge.DebugState state = model.snapshot(10);
        assertEquals(1, state.selectedFrame());
        assertEquals(12, state.frames().get(0).line(), "the bridge's lines are 1-based");
        assertEquals("/r/Foo.java", state.frames().get(0).path());
        assertEquals(0, state.frames().get(1).line(), "no line is 0");
        assertEquals("", state.frames().get(1).path());

        model.onExceptionInfo(9, new DapModels.ExceptionInfo("Boom", "other thread"));
        assertNull(model.exception(), "another thread's exception is not this stop's");
        DapModels.ExceptionInfo boom = new DapModels.ExceptionInfo("Boom", "here");
        model.onExceptionInfo(7, boom);
        assertSame(boom, model.exception());
        model.onStopped(7, "step", List.of());
        assertNull(model.exception(), "a stop that is no exception's clears it");
        assertEquals(-1, model.snapshot(10).selectedFrame());

        model.onStopped(7, "exception", List.of(frame(3, "boom", Path.of("/r/Foo.java"), 2)));
        model.onExceptionInfo(7, boom);
        model.onStopped(7, "exception", List.of(frame(3, "boom", Path.of("/r/Foo.java"), 2)));
        assertSame(boom, model.exception(), "an exception stop keeps it until its info comes again");

        model.onState(DapManager.State.RUNNING);
        assertTrue(model.frames().isEmpty());
        assertEquals("", model.stopReason());
        assertNull(model.exception());
    }

    @Test
    void theConsoleKeepsTheProgramsLinesAndTheNewestFiveHundred() {
        model.onOutput("", "stdout");
        model.onOutput("ignored", "telemetry");
        assertTrue(model.console().isEmpty());
        int before = told.size();
        model.onOutput("one\r\n\ntwo\n", "stdout");
        assertEquals(List.of("one", "two"), model.console());
        assertTrue(told.size() > before);

        model.onStatus("  ");
        model.onStatus("  Building  ");
        model.onNotice("Attached", false);
        assertEquals(List.of("one", "two", "[status] Building", "[status] Attached"), model.console());

        StringBuilder many = new StringBuilder();
        for (int i = 0; i < DebugModel.CONSOLE_LINES + 3; i++) {
            many.append("line ").append(i).append('\n');
        }
        model.onOutput(many.toString(), "stdout");
        List<String> console = model.console();
        assertEquals(DebugModel.CONSOLE_LINES, console.size());
        assertEquals("line " + (DebugModel.CONSOLE_LINES + 2), console.get(console.size() - 1));
    }

    @Test
    void aFilesBreakpointStatusIsReplacedWholeOrLineByLine() {
        Path foo = Path.of("/r/Foo.java");
        model.onBreakpointStatus(
                foo,
                List.of(
                        new DapModels.BreakpointStatus(3, false, false, "", 3),
                        new DapModels.BreakpointStatus(8, true, false, "", 8)),
                true);
        model.onBreakpointStatus(foo, List.of(new DapModels.BreakpointStatus(3, true, false, "", 4)), false);
        Map<Path, List<DapModels.BreakpointStatus>> now = model.breakpointStatuses();
        assertEquals(2, now.get(foo).size());
        assertTrue(now.get(foo).stream().allMatch(DapModels.BreakpointStatus::verified));
        model.onBreakpointStatus(foo, List.of(), true);
        assertTrue(model.breakpointStatuses().get(foo).isEmpty());
    }

    @Test
    void anErrorBeforeItRanEndsItButOneWhileItRunsOnlyShows() {
        List<String> owner = new ArrayList<>();
        model.setStopOwner(() -> owner.add("ended"));
        model.onError(" ");
        assertTrue(model.ended());
        assertEquals("The debugger reported an error.", model.endReason());
        assertEquals("TERMINATED", model.state());
        assertEquals(List.of("ended"), owner, "what the launch started ends with it");
        model.onState(DapManager.State.RUNNING);
        assertEquals("TERMINATED", model.state(), "an ended session stays ended");
        model.onStopped(1, "breakpoint", List.of(frame(1, "x", Path.of("/r/Foo.java"), 1)));
        assertTrue(model.frames().isEmpty());
        model.launchFailed("again");
        assertEquals("The debugger reported an error.", model.endReason(), "the first reason stays");
        model.stop();
        assertEquals(List.of("ended"), owner, "nothing ends twice");

        DebugModel running = new DebugModel(Path.of("/r"), "user", "x", new DapManager(lsp), m -> {});
        running.onState(DapManager.State.STARTING);
        running.onError("Bad expression");
        assertFalse(running.ended(), "a live session goes on after an error");
        assertEquals("[error] Bad expression", running.console().get(0));
    }

    @Test
    void aLostAdapterOrALiveManagersEndEndsTheSession() {
        model.onState(DapManager.State.RUNNING);
        model.onAdapterLost(null, " ");
        assertEquals("The debug adapter stopped while the program ran.", model.endReason());
        assertEquals(List.of("[error] The debug adapter stopped while the program ran."), model.console());

        DebugModel python = new DebugModel(Path.of("/r"), "user", "x", new DapManager(lsp), m -> {});
        python.onState(DapManager.State.RUNNING);
        python.onAdapterLost("Python", "Traceback\n");
        assertEquals("Python's debug adapter stopped while the program ran.", python.endReason());
        assertEquals(
                "[error] Python's debug adapter stopped while the program ran.\nTraceback",
                python.console().get(0));
        python.onState(DapManager.State.TERMINATED);
        assertTrue(python.ended());

        DebugModel done = new DebugModel(Path.of("/r"), "user", "x", new DapManager(lsp), m -> {});
        List<String> owner = new ArrayList<>();
        done.setStopOwner(() -> owner.add("ended"));
        done.onState(DapManager.State.RUNNING);
        done.onProgramExit(0);
        done.onState(DapManager.State.INACTIVE);
        assertTrue(done.ended());
        assertNull(done.endReason(), "the program's own end has no reason");
        assertEquals(
                "[exit] The program ended with exit code 0.", done.console().get(0));
        assertEquals(List.of("ended"), owner);
    }

    @Test
    void theUserTakesItOverOnce() {
        assertFalse(model.takenOver());
        model.takeOver();
        int after = told.size();
        model.takeOver();
        assertTrue(model.takenOver());
        assertEquals(after, told.size(), "a second take-over changes nothing");
    }
}
