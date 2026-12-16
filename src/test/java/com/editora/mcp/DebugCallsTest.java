package com.editora.mcp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.harness.FakeBridge;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The agent's debug answers as {@link DebugCalls} writes them (docs/ade-debugger.md §2g): the state, the breakpoint
 * list and the hot code replace note, each pure over what the bridge gives.
 */
class DebugCallsTest {

    private static final DebugCalls.Caller CALLER = new DebugCalls.Caller() {
        @Override
        public boolean stopped() {
            return false;
        }

        /** Strips the workspace "/w/", which a {@link Path} writes as "\w\" on Windows. */
        @Override
        public String relative(String path) {
            String slashed = path.replace('\\', '/');
            return slashed.startsWith("/w/") ? slashed.substring(3) : path;
        }

        @Override
        public String testRun(McpBridge.TestSummary run) {
            return "";
        }
    };

    /** The harness bridge, with the breakpoints a test sets. */
    private static final class Bridge extends FakeBridge {
        List<BreakpointInfo> listed = List.of();

        @Override
        public List<BreakpointInfo> breakpoints(@Nullable Path file) {
            return listed;
        }
    }

    @Test
    void aSessionThatIsNotPausedSaysSoAndNoneSaysNone() {
        assertEquals(
                "No debug session is running.",
                DebugCalls.describe(new McpBridge.DebugState("INACTIVE", List.of(), -1, List.of()), CALLER));
        assertEquals(
                "The program is running, not paused.",
                DebugCalls.describe(new McpBridge.DebugState("RUNNING", List.of(), -1, List.of()), CALLER));
    }

    @Test
    void aPauseNamesTheSelectedFrameAndClipsLongStacksVariablesAndValues() {
        List<McpBridge.Frame> frames = new ArrayList<>();
        frames.add(new McpBridge.Frame(1, "main", "/w/App.java", 12, 0));
        frames.add(new McpBridge.Frame(2, "native", "", 0, 0)); // no source: no place
        frames.add(new McpBridge.Frame(3, "load", "/w/Lib.java", 0, 0)); // a file without a line
        for (int i = 0; i < DebugCalls.MAX_FRAMES; i++) {
            frames.add(new McpBridge.Frame(10 + i, "f" + i, "/w/F.java", i + 1, 0));
        }
        List<McpBridge.Variable> vars = new ArrayList<>();
        vars.add(new McpBridge.Variable(0, "Locals", "", ""));
        vars.add(new McpBridge.Variable(1, "text", "String", "a\nb" + "x".repeat(DebugCalls.MAX_VALUE_CHARS)));
        for (int i = 0; i < DebugCalls.MAX_VARIABLES; i++) {
            vars.add(new McpBridge.Variable(1, "v" + i, "int", Integer.toString(i)));
        }
        String out = DebugCalls.describe(new McpBridge.DebugState("SUSPENDED", frames, 3, vars), CALLER);
        assertTrue(out.startsWith("Paused in load at Lib.java."), out);
        assertTrue(out.contains("  main (App.java:12)\n"), out);
        assertTrue(out.contains("  native\n"), "no place, no brackets: " + out);
        assertTrue(out.contains("> load (Lib.java)\n"), out);
        assertTrue(out.contains("…(3 more frames)"), out);
        assertTrue(out.contains("  Locals = "), out);
        assertTrue(out.contains("    text: String = a b"), "a newline in a value reads as a space: " + out);
        assertTrue(out.contains("x…\n"), "a long value is clipped");
        assertTrue(out.contains("…(more; evaluate an expression for one)"), out);

        String first = DebugCalls.describe(
                new McpBridge.DebugState("SUSPENDED", List.of(frames.get(0)), 99, List.of()), CALLER);
        assertTrue(first.startsWith("Paused in main at App.java:12."), "no frame selected: the top one: " + first);
        assertTrue(first.contains("(none shown)"), first);
        String bare = DebugCalls.describe(new McpBridge.DebugState("SUSPENDED", List.of(), -1, List.of()), CALLER);
        assertTrue(bare.startsWith("Paused.\n"), "no stack: just paused: " + bare);
        assertEquals("abc", DebugCalls.clip("abc", 3));
        assertEquals("ab…", DebugCalls.clip("abc", 2));
    }

    @Test
    void breakpointsAreListedWithTheirStateAndClippedAndNoneIsSaid() {
        Bridge b = new Bridge();
        assertEquals("No breakpoints.", DebugCalls.listBreakpoints(b, null, CALLER));
        assertEquals("No breakpoints in A.java.", DebugCalls.listBreakpoints(b, Path.of("/w/A.java"), CALLER));
        List<McpBridge.BreakpointInfo> many = new ArrayList<>();
        many.add(new McpBridge.BreakpointInfo("/w/A.java", 3, false, ""));
        many.add(new McpBridge.BreakpointInfo("/w/A.java", 9, true, "i > 2"));
        for (int i = 0; i < DebugCalls.MAX_LISTED; i++) {
            many.add(new McpBridge.BreakpointInfo("/w/B.java", i + 1, true, " "));
        }
        b.listed = many;
        String out = DebugCalls.listBreakpoints(b, null, CALLER);
        assertTrue(out.startsWith("A.java:3 (disabled)\nA.java:9 when i > 2\nB.java:1\n"), out);
        assertTrue(out.endsWith("…(2 more)"), out);
    }

    @Test
    void theCodeReplaceNoteFollowsAnAnswerOnce() {
        Bridge b = new Bridge();
        assertEquals("No debug session is running.", DebugCalls.state(b, CALLER));
        b.codeReplaceNote = "  ";
        assertEquals("done", DebugCalls.withNote(b, "done"), "a blank note says nothing");
        b.codeReplaceNote = "Hot code replace loaded A.java.";
        assertEquals("done\nHot code replace loaded A.java.", DebugCalls.withNote(b, "done"));
        assertEquals("done", DebugCalls.withNote(b, "done"), "said once");
    }

    @Test
    void anUnknownNoteIsNotInvented() {
        assertFalse(DebugCalls.withNote(new Bridge(), "x").contains("\n"));
    }
}
