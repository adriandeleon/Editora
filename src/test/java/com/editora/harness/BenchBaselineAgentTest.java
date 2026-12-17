package com.editora.harness;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpClient;
import com.editora.agent.InProcessAcpTransport;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The refactoring benchmark's baseline Editora Agent ({@code docs/mcp-refactor-tools.md}, R8): without the structure
 * tools it offers none of them and its prompt names none, so it is the agent as it was before they came; with them
 * (the app's agent) it is unchanged. Its usage tap hears each request's tokens. Over the fake model server.
 */
class BenchBaselineAgentTest {

    @TempDir
    Path dir;

    private static final List<String> STRUCTURE =
            StructureTools.all().stream().map(Tool::name).toList();

    private record Asked(List<String> tools, String system, List<Usage> usages) {}

    private Asked ask(boolean structureTools) throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Hi.", 120, 7)));
            AgentConfig config =
                    AgentConfig.of("deepseek", server.endpoint(), "", "sk-FAKE", 0, () -> EditorState.NONE, null);
            EditoraAgent agent = new EditoraAgent(config, new ModelClient(), () -> "TestOS", structureTools);
            List<Usage> usages = new CopyOnWriteArrayList<>();
            agent.usageTap = usages::add;
            AcpClient client = new AcpClient(
                    new InProcessAcpTransport("editora", (in, out, cwd) -> agent.serve(in, out, cwd)),
                    dir,
                    new EditoraAgentTest.Host());
            try {
                assertTrue(client.start());
                client.initialize().get(30, TimeUnit.SECONDS);
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals("end_turn", client.prompt(sid, "Hello").get(30, TimeUnit.SECONDS));
            } finally {
                client.dispose();
            }
            JsonNode request = server.requests.get(0);
            List<String> tools = new ArrayList<>();
            request.path("tools")
                    .forEach(t -> tools.add(t.path("function").path("name").asText()));
            String system = request.path("messages").get(0).path("content").asText();
            return new Asked(tools, system, usages);
        }
    }

    @Test
    void theBaselineOffersAndNamesNoStructureTool() throws Exception {
        Asked before = ask(false);
        for (String name : STRUCTURE) {
            assertFalse(before.tools().contains(name), name + " is offered");
            assertFalse(before.system().contains(name), name + " is in the prompt");
        }
        assertTrue(before.tools().contains("rename_symbol"), "the rename it had before stays");
        assertTrue(before.system().contains("rename_symbol to rename across files, write_file for a new file."));
    }

    @Test
    void theAppsAgentOffersThemAndItsPromptIsUnchanged() throws Exception {
        Asked all = ask(true);
        assertTrue(all.tools().containsAll(STRUCTURE), all.tools().toString());
        for (boolean window : new boolean[] {true, false}) {
            assertEquals(
                    SystemPrompt.build(dir, "TestOS", window),
                    SystemPrompt.build(dir, "TestOS", window, true),
                    "the app's prompt");
        }
        for (String name : STRUCTURE) {
            assertTrue(all.system().contains(name), name + " is in the prompt");
        }
    }

    @Test
    void theUsageTapHearsEachRequestsTokens() throws Exception {
        Asked asked = ask(true);
        assertEquals(1, asked.usages().size());
        assertEquals(120, asked.usages().get(0).promptTokens());
        assertEquals(7, asked.usages().get(0).completionTokens());
    }
}
