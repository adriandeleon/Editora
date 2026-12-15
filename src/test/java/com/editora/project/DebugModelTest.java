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
        assertEquals(Path.of("/r/Foo.java").toString(), state.frames().get(0).path(), "the platform's own form");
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

    /**
     * Decision 8 and §2h on a session with no adapter: a session a pane shows is viewed (a count, never below none);
     * one that cannot take changed code leaves a written Java file alone and has nothing to apply; a forgotten session
     * ends once, saying why; a paused-only read asks the manager nothing.
     */
    @Test
    void viewersForgettingAndCodeChangesOnASessionWithNoAdapter() {
        long[] now = {100};
        model.useClock(() -> now[0]);
        now[0] += 50;
        assertEquals(50, model.idleNanos());
        model.view(false);
        assertFalse(model.viewed(), "never fewer than none");
        model.view(true);
        assertTrue(model.viewed());
        assertEquals(0, model.idleNanos(), "shown: looked at now");
        model.view(false);
        assertFalse(model.viewed());

        model.sourceWritten(Path.of("/r/Foo.java"), DapManager.CodeReplaceMode.AUTO);
        model.sourceWritten(Path.of("/r/notes.md"), DapManager.CodeReplaceMode.MANUAL);
        assertFalse(model.codeChangesWaiting(), "no Java session: nothing to take");
        assertFalse(model.applyCodeChanges());
        assertNull(model.takeCodeReplaceNote());
        assertFalse(model.selectFrame(1), "not paused");
        List<Object> heard = new ArrayList<>();
        model.scopes(heard::add);
        model.children(3, heard::add);
        model.children(0, heard::add);
        assertTrue(heard.isEmpty(), "not paused: nothing asked, nothing heard");

        model.forget("Ended: paused 30 minutes with nobody looking.");
        assertTrue(model.ended());
        assertTrue(model.forgotten());
        assertEquals("Ended: paused 30 minutes with nobody looking.", model.endReason());
        assertTrue(model.console().contains("Ended: paused 30 minutes with nobody looking."));
        model.forget("again");
        assertFalse(model.console().contains("again"), "an ended session is not forgotten twice");
        model.sourceWritten(Path.of("/r/Foo.java"), DapManager.CodeReplaceMode.MANUAL);
        assertFalse(model.codeChangesWaiting(), "ended: nothing waits");
    }

    /** Each replace outcome in a line the agent can act on. */
    @Test
    void eachReplaceOutcomeIsALine() {
        List<Path> two = List.of(Path.of("A.java"), Path.of("B.java"));
        String applied = DebugModel.codeReplaceLine(
                new DapManager.CodeReplaceOutcome(DapManager.CodeReplaceResult.APPLIED, List.of("A"), "2 classes"),
                two);
        assertTrue(applied.contains("A.java, B.java (2 classes)"), applied);
        assertTrue(DebugModel.codeReplaceLine(
                        new DapManager.CodeReplaceOutcome(DapManager.CodeReplaceResult.NOTHING_CHANGED, List.of(), ""),
                        two)
                .contains("nothing the running program runs changed"));
        assertTrue(DebugModel.codeReplaceLine(
                        new DapManager.CodeReplaceOutcome(DapManager.CodeReplaceResult.JAVAC_CLASSES, List.of(), null),
                        two)
                .contains("cannot build this folder"));
        assertTrue(DebugModel.codeReplaceLine(
                        new DapManager.CodeReplaceOutcome(DapManager.CodeReplaceResult.BUILD_FAILED, List.of(), "x"),
                        two)
                .contains("Restart the debug session"));
    }

    /**
     * What a session reports outside a stop: blank and telemetry output is dropped, CRLF lines lose their CR, a blank
     * error and an unnamed adapter are said in words, and a blank status says nothing. Frames, scopes and children are
     * not asked for while it is not paused.
     */
    @Test
    void reportsOutsideAStopAreSaidInWordsAndNothingIsAskedUnlessPaused() {
        model.onState(DapManager.State.RUNNING);
        int before = model.console().size();
        model.onOutput("", "stdout");
        model.onOutput("{\"tick\":1}", "telemetry");
        model.onStatus("  ");
        assertEquals(before, model.console().size(), "nothing worth a line");
        model.onOutput("one\r\n\ntwo", "stdout");
        model.onStatus(" building ");
        model.onError(" ");
        model.onAdapterLost(null, "");
        model.onAdapterLost("Python", " trace ");
        List<String> lines = model.console().subList(before, model.console().size());
        assertEquals("one", lines.get(0), "the CR of a CRLF line is not kept");
        assertEquals("two", lines.get(1));
        assertEquals("[status] building", lines.get(2));
        assertEquals("[error] The debugger reported an error.", lines.get(3));
        assertEquals("[error] The debug adapter stopped while the program ran.", lines.get(4));
        assertTrue(lines.get(5).startsWith("[error] Python's debug adapter stopped")
                && lines.get(5).endsWith("trace"));
        assertFalse(model.ended(), "an error while it runs does not end it");

        assertFalse(model.selectFrame(1), "not paused: no frame to pick");
        List<Object> heard = new ArrayList<>();
        model.scopes(heard::add);
        model.children(4, heard::add);
        assertTrue(heard.isEmpty(), "nothing asked while it runs");
        model.onStopped(7, null, List.of(frame(1, "a", Path.of("/r/A.java"), 2), frame(2, "b", null, -1)));
        model.onState(DapManager.State.SUSPENDED);
        assertEquals("", model.stopReason(), "no reason given: none said");
        assertFalse(model.selectFrame(99), "no such frame");
        assertTrue(model.selectFrame(1), "the frame already picked");
        assertTrue(model.selectFrame(2));
        assertEquals(2, model.selectedFrame());
        model.children(0, heard::add);
        assertTrue(heard.isEmpty(), "no reference: nothing to ask");
        model.scopes(heard::add); // paused: asked of the manager, which has no adapter to answer
        model.children(5, heard::add);
        assertTrue(heard.stream().allMatch(h -> h instanceof List<?> l && l.isEmpty()), heard::toString);
    }

    /** An error before the session went live is its end: it never ran. */
    @Test
    void anErrorBeforeItRanEndsIt() {
        model.onError("No debugpy here");
        assertTrue(model.ended());
        assertEquals("No debugpy here", model.endReason());
        int lines = model.console().size();
        model.onError("again");
        assertEquals(lines + 1, model.console().size(), "said, but it ends once");
    }
}
