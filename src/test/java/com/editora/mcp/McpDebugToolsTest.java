package com.editora.mcp;

import java.nio.file.Path;
import java.util.List;

import com.editora.harness.FakeBridge;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The MCP catalog's debug tools ({@code docs/ade-debugger.md} §2g, decision 6): offered to every client, annotated so a
 * client asks before the ones that run code, and answering as the Editora Agent's tools do, through an IDE window's
 * commands or a folder's own debugger.
 */
class McpDebugToolsTest {

    private static final List<String> DEBUG_TOOLS =
            List.of("debug_test", "debug_step", "evaluate", "debug_stop", "apply_changes", "breakpoints");

    @TempDir
    Path root;

    private final ObjectMapper m = new ObjectMapper();
    private final FakeBridge bridge = new FakeBridge();
    private McpTools tools;

    @BeforeEach
    void setUp() {
        for (String id : List.of("test.debugAtCaret", "test.debugClassAtCaret", "debug.stepOver", "debug.stop")) {
            bridge.commands.add(new McpBridge.CommandInfo(id, id, ""));
        }
        tools = new McpTools(bridge, m);
    }

    private ObjectNode call(String name, String args) throws Exception {
        ObjectNode params = m.createObjectNode();
        params.put("name", name);
        params.set("arguments", m.readTree(args));
        return tools.callTool(params);
    }

    private static String text(JsonNode result) {
        return result.at("/content/0/text").asText();
    }

    private String foo() {
        return root.resolve("Foo.java").toString();
    }

    private String fooTest() {
        return root.resolve("FooTest.java").toString().replace("\\", "\\\\");
    }

    @Test
    void everyClientIsOfferedThemAndTheOnesThatRunCodeSaySo() {
        JsonNode listed = new McpToolCatalog(m).listToolsResult().get("tools");
        for (String name : DEBUG_TOOLS) {
            JsonNode tool = null;
            for (JsonNode t : listed) {
                if (t.get("name").asText().equals(name)) {
                    tool = t;
                }
            }
            assertTrue(tool != null, name + " is listed for a client that is no ADE chat");
            JsonNode a = tool.get("annotations");
            assertFalse(a.get("readOnlyHint").asBoolean(), name);
            boolean runs = !name.equals("breakpoints");
            assertEquals(runs, a.get("destructiveHint").asBoolean(), name + ": a client asks before it runs");
            assertEquals(runs, a.get("openWorldHint").asBoolean(), name);
        }
    }

    @Test
    void withNoWindowTheFoldersDebuggerRunsTheTestAndTheAnswersMatchTheAgents() throws Exception {
        bridge.windowless = true;
        ObjectNode stopped = call(
                "debug_test",
                "{\"path\":\"" + fooTest() + "\",\"line\":5,\"breakpoints\":\"" + foo().replace("\\", "\\\\")
                        + ":12\"}");
        assertFalse(stopped.get("isError").asBoolean(), text(stopped));
        assertTrue(text(stopped).contains("Breakpoints: " + foo() + ":12"), text(stopped));
        assertTrue(text(stopped).contains("Paused in addsUp at " + foo() + ":12"), "absolute paths: " + text(stopped));
        assertTrue(text(stopped).contains("total: int = 5"), text(stopped));
        assertEquals("total * 2 = 42", text(call("evaluate", "{\"expression\":\"total * 2\"}")));
        assertTrue(text(call("debug_step", "{\"action\":\"over\"}")).contains(foo() + ":13"));
        assertEquals(foo() + ":12", text(call("breakpoints", "{\"action\":\"list\"}")));
        assertEquals("Stopped the debug session.", text(call("debug_stop", "{}")));
        assertEquals(List.of("start " + root.resolve("FooTest.java") + ":5", "over", "stop"), bridge.folderDebugger);
        assertTrue(bridge.ran.isEmpty(), "no window command");
    }

    /** Decision 10: the agent hears, once, whether the running program took its edit. */
    @Test
    void aHotCodeReplaceOfTheAgentsEditIsToldOnceInTheNextDebugResult() throws Exception {
        bridge.windowless = true;
        call(
                "debug_test",
                "{\"path\":\"" + fooTest() + "\",\"line\":5,\"breakpoints\":\"" + foo().replace("\\", "\\\\")
                        + ":12\"}");
        bridge.codeReplaceNote = "Hot code replace: the running program now has the edits to Foo.java.";
        String stepped = text(call("debug_step", "{\"action\":\"over\"}"));
        assertTrue(stepped.endsWith("the running program now has the edits to Foo.java."), stepped);
        assertFalse(text(call("debug_step", "{\"action\":\"over\"}")).contains("Hot code replace"), "once");
    }

    @Test
    void inAWindowTheWindowsCommandsRunIt() throws Exception {
        ObjectNode stopped = call(
                "debug_test",
                "{\"path\":\"" + fooTest() + "\",\"line\":5,\"breakpoints\":\"" + foo().replace("\\", "\\\\")
                        + ":12\"}");
        assertTrue(text(stopped).contains("Paused in addsUp"), text(stopped));
        assertTrue(bridge.ran.contains("test.debugAtCaret"));
        ObjectNode again = call("debug_test", "{\"path\":\"" + fooTest() + "\",\"line\":5}");
        assertTrue(again.get("isError").asBoolean());
        assertTrue(text(again).contains("already running"), text(again));
    }

    @Test
    void relativePathsAndBadArgumentsAreRefusedBeforeAnythingRuns() throws Exception {
        ObjectNode relative = call("debug_test", "{\"path\":\"FooTest.java\",\"line\":5}");
        assertTrue(relative.get("isError").asBoolean());
        assertTrue(text(relative).contains("absolute"), text(relative));
        ObjectNode badBreakpoint =
                call("debug_test", "{\"path\":\"" + fooTest() + "\",\"line\":5,\"breakpoints\":\"Foo.java:12\"}");
        assertTrue(badBreakpoint.get("isError").asBoolean(), "a relative breakpoint path");
        assertTrue(call("breakpoints", "{\"action\":\"toggle\"}").get("isError").asBoolean());
        assertTrue(
                call("debug_step", "{\"action\":\"sideways\"}").get("isError").asBoolean());
        assertTrue(bridge.ran.isEmpty());
        assertTrue(bridge.breakpoints.isEmpty());
    }

    /** The breakpoints tool: set, list by file, remove, and each malformed 'at' refused with how to write it. */
    @Test
    void theBreakpointsToolSetsListsAndRemovesAndRefusesAMalformedPlace() throws Exception {
        String at = foo().replace("\\", "\\\\") + ":12";
        assertFalse(call("breakpoints", "{\"action\":\"set\",\"at\":\"" + at + "\"}")
                .get("isError")
                .asBoolean());
        assertEquals(
                foo() + ":12",
                text(call("breakpoints", "{\"action\":\" LIST \",\"at\":\"" + foo().replace("\\", "\\\\") + "\"}")),
                "one file's, the action in any case");
        assertTrue(
                call("breakpoints", "{\"action\":\"list\",\"at\":\"Foo.java\"}")
                        .get("isError")
                        .asBoolean(),
                "a relative file");
        for (String bad : List.of(
                "",
                " , ",
                at + "," + at,
                "Foo.java:3",
                foo().replace("\\", "\\\\") + ":x",
                foo().replace("\\", "\\\\"),
                foo().replace("\\", "\\\\") + ":0")) {
            assertTrue(
                    call("breakpoints", "{\"action\":\"set\",\"at\":\"" + bad + "\"}")
                            .get("isError")
                            .asBoolean(),
                    "refused: '" + bad + "'");
        }
        assertFalse(call("breakpoints", "{\"action\":\"remove\",\"at\":\"" + at + "\"}")
                .get("isError")
                .asBoolean());
        assertEquals("No breakpoints.", text(call("breakpoints", "{\"action\":\"list\"}")));
    }

    @Test
    void aFinishedRunIsToldByItsCountsAndWhatFailed() {
        String text = McpTools.testRunText(new McpBridge.TestSummary(
                true,
                false,
                1,
                2,
                1,
                1,
                0,
                0,
                List.of(
                        new McpBridge.TestCase("FooTest", "adds", "PASSED", 1, "", "", "", 0),
                        new McpBridge.TestCase("FooTest", "subtracts", "FAILED", 1, "expected 1\nbut 2", "", "", 0))));
        assertEquals(
                "Tests: 2 run, 1 passed, 1 failed, 0 errors, 0 skipped (exit code 1).\n"
                        + "FAILED FooTest.subtracts: expected 1 but 2",
                text);
    }
}
