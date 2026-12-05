package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Editora Agent's tools that act on the editor: show a file, find and run a command, open a project. */
class IdeToolsTest {

    @TempDir
    Path root;

    private final FakeBridge bridge = new FakeBridge();
    private final ToolRegistry tools = new ToolRegistry(IdeTools.all());
    private final List<String> asked = new ArrayList<>();
    private volatile String refuse;
    private Tool.Context ctx;

    @BeforeEach
    void setUp() throws Exception {
        root = root.toRealPath();
        bridge.commands.add(new McpBridge.CommandInfo("maven.build", "Maven: Build", "Run mvn package."));
        bridge.commands.add(new McpBridge.CommandInfo("format.document", "Format Document", "Format the file."));
        bridge.commands.add(new McpBridge.CommandInfo("app.quit", "Quit", "Quit Editora."));
        bridge.commands.add(new McpBridge.CommandInfo("agent.newSession", "Agent: New Session", ""));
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
            public String readFile(Path file) {
                return "";
            }

            @Override
            public void allowAction(String title, String key, String kind) throws Tool.Failure {
                asked.add(kind + " " + key + " " + title);
                if (refuse != null) {
                    throw new Tool.Failure(refuse);
                }
            }
        };
    }

    private ToolRegistry.Outcome call(String name, String json) {
        return tools.call(name, json, ctx);
    }

    @Test
    void showFileBringsAFileOfTheProjectToFrontAtItsLine() throws Exception {
        Files.writeString(root.resolve("A.java"), "class A {}\n");
        ToolRegistry.Outcome out = call("show_file", "{\"path\":\"A.java\",\"line\":3}");
        assertTrue(out.ok(), out.text());
        assertEquals(List.of(root.resolve("A.java") + ":3"), bridge.shown);
        assertTrue(asked.isEmpty(), "showing a file asks nothing");
        assertFalse(call("show_file", "{\"path\":\"../outside.txt\"}").ok(), "only the project's files");
    }

    @Test
    void listCommandsMatchesEveryWordAndLeavesOutWhatTheAgentMayNotRun() {
        String maven = call("list_commands", "{\"query\":\"maven build\"}").text();
        assertEquals("maven.build: Maven: Build — Run mvn package.", maven);
        String all = call("list_commands", "{\"query\":\"\"}").text();
        assertTrue(all.contains("format.document"), all);
        assertFalse(all.contains("app.quit"), "quitting would end the chat: not offered");
        assertFalse(all.contains("agent.newSession"), "the agent's own commands: not offered");
        assertTrue(call("list_commands", "{\"query\":\"nothing like this\"}")
                .text()
                .startsWith("No command"));
    }

    @Test
    void runCommandAsksThenRuns() {
        ToolRegistry.Outcome out = call("run_command", "{\"id\":\"maven.build\"}");
        assertTrue(out.ok(), out.text());
        assertEquals(List.of("maven.build"), bridge.ran);
        assertEquals(List.of("execute command:maven.build Run command: Maven: Build"), asked);
    }

    @Test
    void aDeclinedCommandDoesNotRun() {
        refuse = "The user declined.";
        ToolRegistry.Outcome out = call("run_command", "{\"id\":\"format.document\"}");
        assertFalse(out.ok());
        assertEquals("The user declined.", out.text());
        assertTrue(bridge.ran.isEmpty());
    }

    @Test
    void commandsThatEndTheChatOrDriveTheAgentAreRefusedUnasked() {
        for (String id :
                List.of("app.quit", "app.restart", "project.switch", "agent.newSession", "view.toggleAiEnabled")) {
            ToolRegistry.Outcome out = call("run_command", "{\"id\":\"" + id + "\"}");
            assertFalse(out.ok(), id);
            assertTrue(out.text().startsWith("Refused"), out.text());
        }
        assertTrue(asked.isEmpty(), "nothing to ask about");
        assertTrue(bridge.ran.isEmpty());
        assertFalse(call("run_command", "{\"id\":\"no.such\"}").ok(), "an unknown command");
    }

    @Test
    void agentRefusalIsPure() {
        assertNull(IdeTools.agentRefusal("maven.build"));
        assertTrue(IdeTools.agentRefusal("project.close").contains("end this chat"));
        assertTrue(IdeTools.agentRefusal("view.toggleAgent").contains("AI Agent"));
    }

    @Test
    void openProjectAsksThenOpensTheFolderInItsOwnWindow() throws Exception {
        Path demo = Files.createDirectories(root.resolve("vaadin-crud-demo"));
        ToolRegistry.Outcome out = call("open_project", "{\"folder\":\"vaadin-crud-demo\"}");
        assertTrue(out.ok(), out.text());
        assertEquals(List.of(demo.toString()), bridge.projects);
        assertEquals(1, asked.size());
        assertTrue(asked.get(0).startsWith("execute project:" + demo), asked.get(0));
        assertFalse(call("open_project", "{\"folder\":\"\"}").ok());
    }
}
