package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DebugToolsTest {

    @TempDir
    Path root;

    private final FakeBridge bridge = new FakeBridge();
    private final ToolRegistry tools = new ToolRegistry(DebugTools.all());
    private final List<String> asked = new CopyOnWriteArrayList<>();
    private final AtomicBoolean stop = new AtomicBoolean();
    private volatile String refuse;
    private Tool.Context ctx;

    @BeforeEach
    void setUp() throws Exception {
        root = root.toRealPath();
        Files.writeString(root.resolve("FooTest.java"), "class FooTest {}\n");
        Files.writeString(root.resolve("Foo.java"), "class Foo {}\n");
        ctx = new Tool.Context() {
            @Override
            public Path root() {
                return root;
            }

            @Override
            public McpBridge bridge() {
                return bridge;
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                throw new Tool.Failure("not here");
            }

            @Override
            public void allowAction(String title, String key, String kind) throws Tool.Failure {
                asked.add(key + " | " + title);
                if (refuse != null) {
                    throw new Tool.Failure(refuse);
                }
            }

            @Override
            public boolean stopped() {
                return stop.get();
            }
        };
        for (String id : List.of(
                "test.debugAtCaret", "test.debugClassAtCaret", "debug.stepOver", "debug.continue", "debug.stop")) {
            bridge.commands.add(new McpBridge.CommandInfo(id, id, ""));
        }
    }

    private ToolRegistry.Outcome call(String name, String json) {
        return tools.call(name, json, ctx);
    }

    private String foo() {
        return root.resolve("Foo.java").toString();
    }

    @Test
    void debugTestSetsTheBreakpointsRunsTheTestAndSaysWhereItStopped() {
        ToolRegistry.Outcome out =
                call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"Foo.java:12\"}");
        assertTrue(out.ok(), out.text());
        assertTrue(bridge.breakpoints.contains(foo() + ":12"));
        assertEquals(List.of(root.resolve("FooTest.java") + ":5"), bridge.shown, "the caret goes to the test");
        assertTrue(bridge.ran.contains("test.debugAtCaret"));
        assertTrue(out.text().contains("Breakpoints: Foo.java:12"), out.text());
        assertTrue(out.text().contains("Paused in addsUp at Foo.java:12"), out.text());
        assertTrue(out.text().contains("total: int = 5"), out.text());
        assertTrue(asked.get(0).startsWith("debug | Debug the test at FooTest.java:5"), asked.get(0));
    }

    @Test
    void aStepMovesOnAndContinueRunsToTheEnd() {
        call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"Foo.java:12\"}");
        String over = call("debug_step", "{\"action\":\"over\"}").text();
        assertTrue(over.contains("at Foo.java:13"), over);
        String end = call("debug_step", "{\"action\":\"continue\"}").text();
        assertTrue(end.startsWith("The program ran to the end"), end);
        assertFalse(call("debug_step", "{\"action\":\"over\"}").ok(), "nothing is paused now");
    }

    @Test
    void aTestWithoutBreakpointsThatRunsThroughSaysSo() {
        String out =
                call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5}").text();
        assertTrue(out.startsWith("The program ran to the end without stopping."), out);
    }

    @Test
    void aBreakpointThatCannotBeSetIsSaidAndTheRunGoesOn() throws Exception {
        Files.writeString(root.resolve("notes.txt"), "x\n");
        String out = call(
                        "debug_test",
                        "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"notes.txt:1, Foo.java:3\"}")
                .text();
        assertTrue(out.contains("Breakpoint notes.txt:1 not set"), out);
        assertTrue(out.contains("Paused in addsUp at Foo.java:3"), out);
    }

    @Test
    void aBadBreakpointOrALiveSessionIsRefusedBeforeAnythingRuns() {
        assertFalse(call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"Foo.java\"}")
                .ok());
        assertFalse(call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"../x.java:1\"}")
                .ok());
        assertTrue(bridge.ran.isEmpty());
        call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"Foo.java:12\"}");
        ToolRegistry.Outcome again = call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5}");
        assertFalse(again.ok());
        assertTrue(again.text().contains("already running"), again.text());
    }

    @Test
    void aDeclinedDebugRunStartsNothing() {
        refuse = "The user declined.";
        assertFalse(call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"Foo.java:12\"}")
                .ok());
        assertTrue(bridge.ran.isEmpty());
        assertTrue(bridge.breakpoints.isEmpty(), "no breakpoint is left behind either");
    }

    @Test
    void noSessionStartingIsToldAfterTheTimeout() {
        bridge.debugStarts = false;
        ToolRegistry.Outcome out = call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"timeout\":1}");
        assertFalse(out.ok());
        assertTrue(out.text().contains("No debug session started"), out.text());
    }

    @Test
    void stopWhileWaitingEndsTheSession() {
        bridge.debugStarts = false;
        stop.set(true);
        ToolRegistry.Outcome out = call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5}");
        assertTrue(out.text().contains("Stopped by the user"), out.text());
        assertTrue(bridge.ran.contains("debug.stop"));
    }

    @Test
    void evaluateAsksThenAnswersInThePausedFrame() {
        assertFalse(call("evaluate", "{\"expression\":\"total\"}").ok(), "not paused yet");
        call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"Foo.java:12\"}");
        ToolRegistry.Outcome out = call("evaluate", "{\"expression\":\"total * 2\"}");
        assertEquals("total * 2 = 42", out.text());
        assertTrue(
                asked.stream().anyMatch(a -> a.startsWith("evaluate=total * 2 | Evaluate in the debugger: total * 2")));
    }

    @Test
    void allowingOneExpressionForTheChatDoesNotAllowAnother() {
        call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"Foo.java:12\"}");
        call("evaluate", "{\"expression\":\"total\"}");
        call("evaluate", "{\"expression\":\"System.exit(0)\"}");
        assertTrue(asked.contains("evaluate=total | Evaluate in the debugger: total"), asked.toString());
        assertTrue(
                asked.contains("evaluate=System.exit(0) | Evaluate in the debugger: System.exit(0)"), asked.toString());
    }

    @Test
    void debugStateAndStop() {
        assertEquals("No debug session is running.", call("debug_state", "{}").text());
        call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"Foo.java:12\"}");
        assertTrue(call("debug_state", "{}").text().startsWith("Paused in addsUp"));
        assertEquals("Stopped the debug session.", call("debug_stop", "{}").text());
        assertEquals("No debug session is running.", call("debug_stop", "{}").text());
    }

    // --- with no window: the folder's own debugger (docs/ade-debugger.md §2g) ------------------------------

    @Test
    void withNoWindowTheFoldersDebuggerRunsTheTestAndStepsWithNoCommand() {
        bridge.windowless = true;
        ToolRegistry.Outcome out =
                call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"Foo.java:12\"}");
        assertTrue(out.ok(), out.text());
        assertTrue(out.text().contains("Paused in addsUp at Foo.java:12"), out.text());
        assertTrue(asked.get(0).startsWith("debug | Debug the test at FooTest.java:5"), "still asked first");
        String over = call("debug_step", "{\"action\":\"over\"}").text();
        assertTrue(over.contains("at Foo.java:13"), over);
        assertEquals("Stopped the debug session.", call("debug_stop", "{}").text());
        assertEquals(
                List.of("start " + root.resolve("FooTest.java") + ":5", "over", "stop"),
                bridge.folderDebugger,
                "through the folder's debugger");
        assertTrue(bridge.ran.isEmpty(), "no window command ran");
        assertTrue(bridge.shown.isEmpty(), "no file was shown");
    }

    @Test
    void withNoWindowASessionOfThisChatIsRefusedByTheFoldersDebuggerAndStopEndsIt() {
        bridge.windowless = true;
        call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5,\"breakpoints\":\"Foo.java:12\"}");
        ToolRegistry.Outcome again = call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5}");
        assertFalse(again.ok());
        assertTrue(again.text().contains("still running"), again.text());

        bridge.debug = new McpBridge.DebugState("INACTIVE", List.of(), -1, List.of());
        bridge.debugStarts = false;
        stop.set(true);
        ToolRegistry.Outcome stopped = call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5}");
        assertTrue(stopped.text().contains("Stopped by the user"), stopped.text());
        assertEquals("stop", bridge.folderDebugger.get(bridge.folderDebugger.size() - 1), "ended with no command");
    }

    @Test
    void theBreakpointsToolListsSetsAndRemovesWithNoQuestion() {
        assertEquals(
                "No breakpoints.", call("breakpoints", "{\"action\":\"list\"}").text());
        assertEquals(
                "Breakpoint set at Foo.java:12.",
                call("breakpoints", "{\"action\":\"set\",\"at\":\"Foo.java:12\"}")
                        .text());
        call("breakpoints", "{\"action\":\"set\",\"at\":\"FooTest.java:3\"}");
        assertEquals(
                "Foo.java:12\nFooTest.java:3",
                call("breakpoints", "{\"action\":\"list\"}").text());
        assertEquals(
                "Foo.java:12",
                call("breakpoints", "{\"action\":\"list\",\"at\":\"Foo.java\"}").text());
        assertEquals(
                "Breakpoint removed at Foo.java:12.",
                call("breakpoints", "{\"action\":\"remove\",\"at\":\"Foo.java:12\"}")
                        .text());
        assertEquals(
                "No breakpoint at Foo.java:12.",
                call("breakpoints", "{\"action\":\"remove\",\"at\":\"Foo.java:12\"}")
                        .text());
        ToolRegistry.Outcome bad = call("breakpoints", "{\"action\":\"set\",\"at\":\"notes.txt:1\"}");
        assertFalse(bad.ok());
        assertTrue(bad.text().contains("cannot be set"), bad.text());
        assertFalse(
                call("breakpoints", "{\"action\":\"set\",\"at\":\"Foo.java\"}").ok(), "no line");
        assertFalse(call("breakpoints", "{\"action\":\"toggle\"}").ok());
        assertTrue(asked.isEmpty(), "breakpoints asks nothing: it only marks lines");
    }

    @Test
    void theStateListsTheStackWithTheCurrentFrameMarked() {
        McpBridge.DebugState s = new McpBridge.DebugState(
                "SUSPENDED",
                List.of(
                        new McpBridge.Frame(1, "inner", root.resolve("A.java").toString(), 3, 1),
                        new McpBridge.Frame(2, "outer", "/elsewhere/B.java", 9, 1)),
                2,
                List.of(new McpBridge.Variable(0, "x", "", "a\nb")));
        String text = DebugTools.describe(s, root);
        assertTrue(text.startsWith("Paused in outer at /elsewhere/B.java:9."), text);
        assertTrue(text.contains("  inner (A.java:3)\n> outer"), text);
        assertTrue(text.contains("  x = a b"), "a value stays on one line: " + text);
    }
}
