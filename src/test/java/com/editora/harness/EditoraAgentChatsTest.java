package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Editora Agent's chats between runs (saved, resumed, replayed) and compaction, end to end over ACP. */
class EditoraAgentChatsTest {

    @TempDir
    Path dir;

    @TempDir
    Path chats;

    private AcpClient start(FakeModelServer server, EditoraAgentTest.Host host) throws Exception {
        AgentConfig config = AgentConfig.of(
                        "deepseek", server.endpoint(), "", "sk-FAKE", 0, () -> EditorState.NONE, null)
                .withChats(chats);
        AcpClient client = new AcpClient(
                new InProcessAcpTransport(
                        "editora",
                        (in, out, cwd) ->
                                new EditoraAgent(config, new ModelClient(), () -> "TestOS").serve(in, out, cwd)),
                dir,
                host);
        assertTrue(client.start());
        client.initialize().get(30, TimeUnit.SECONDS);
        return client;
    }

    private static List<JsonNode> messages(JsonNode request) {
        List<JsonNode> list = new ArrayList<>();
        request.path("messages").forEach(list::add);
        return list;
    }

    @Test
    void aChatResumesAfterARestartWithItsHistoryAndTranscript() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("First answer.", 10, 5)))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Second.", 10, 5)));
            String sid;
            AcpClient first = start(server, new EditoraAgentTest.Host());
            try {
                sid = first.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                first.prompt(sid, "Hi").get(30, TimeUnit.SECONDS);
            } finally {
                first.dispose();
            }
            assertTrue(Files.isRegularFile(chats.resolve(sid + ".json")));

            EditoraAgentTest.Host host = new EditoraAgentTest.Host();
            AcpClient second = start(server, host);
            try {
                assertEquals(
                        sid,
                        second.resumeSession(sid, dir).get(30, TimeUnit.SECONDS).sessionId());
                assertEquals("Hi", host.text(AcpJson.UpdateKind.USER_MESSAGE), "the prompt is replayed");
                assertEquals("First answer.", host.text(AcpJson.UpdateKind.AGENT_MESSAGE));

                second.prompt(sid, "And?").get(30, TimeUnit.SECONDS);
                List<JsonNode> request = messages(server.requests.get(1));
                assertEquals("Hi", request.get(1).path("content").asText());
                assertEquals("First answer.", request.get(2).path("content").asText());
                assertEquals("And?", request.get(3).path("content").asText());
            } finally {
                second.dispose();
            }
        }
    }

    @Test
    void aChatThatWasNotKeptSaysSo() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            AcpClient client = start(server, new EditoraAgentTest.Host());
            try {
                Exception e = assertThrows(
                        Exception.class,
                        () -> client.resumeSession("0f8fad5b-d9cb-469f-a165-70867728950e", dir)
                                .get(30, TimeUnit.SECONDS));
                assertTrue(String.valueOf(e.getMessage()).contains("not kept"), e.getMessage());
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aCallCutOffByACrashIsToldToTheModelAsInterrupted() throws Exception {
        String sid = "0f8fad5b-d9cb-469f-a165-70867728950e";
        new ChatStore(chats)
                .save(new ChatStore.Saved(
                        sid,
                        dir.toString(),
                        "deepseek-chat",
                        "edit",
                        "Run it",
                        0,
                        true,
                        List.of(
                                new ChatRequests.Message("user", "Run it"),
                                ChatRequests.Message.assistant(
                                        "",
                                        List.of(new ChatRequests.ToolCall("c1", "run_shell", "{\"command\":\"x\"}")),
                                        null))));
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("I will check first.", 10, 5)));
            EditoraAgentTest.Host host = new EditoraAgentTest.Host();
            AcpClient client = start(server, host);
            try {
                client.resumeSession(sid, dir).get(30, TimeUnit.SECONDS);
                assertTrue(
                        host.updates.stream()
                                .anyMatch(u ->
                                        u.kind() == AcpJson.UpdateKind.TOOL_CALL_UPDATE && "failed".equals(u.text())),
                        "the row shows the call did not finish");
                client.prompt(sid, "Go on").get(30, TimeUnit.SECONDS);
                List<JsonNode> request = messages(server.requests.get(0));
                assertEquals("tool", request.get(3).path("role").asText());
                assertEquals(
                        ChatStore.INTERRUPTED, request.get(3).path("content").asText());
                assertEquals(1, server.requests.size(), "nothing was run again");
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void compactSummarizesTheOldestTurnsAndTheNextRequestStartsFromTheSummary() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            for (String a : List.of("one", "two", "three")) {
                server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer(a, 10, 5)));
            }
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("We talked about one.", 10, 5)))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("four", 10, 5)));
            EditoraAgentTest.Host host = new EditoraAgentTest.Host();
            AcpClient client = start(server, host);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                for (String q : List.of("q1", "q2", "q3")) {
                    client.prompt(sid, q).get(30, TimeUnit.SECONDS);
                }
                assertEquals("end_turn", client.prompt(sid, "/compact").get(30, TimeUnit.SECONDS));
                JsonNode summaryRequest = server.requests.get(3);
                assertFalse(summaryRequest.has("tools"), "the summary request offers no tools");
                List<JsonNode> asked = messages(summaryRequest);
                assertEquals("q1", asked.get(1).path("content").asText(), "the oldest turn is summarized");
                assertEquals(
                        Compaction.SUMMARY_REQUEST,
                        asked.get(asked.size() - 1).path("content").asText());
                assertTrue(host.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("(1)"), "the panel is told");
                List<AcpJson.Update> marks = host.updates.stream()
                        .filter(u -> u.kind() == AcpJson.UpdateKind.COMPACTED)
                        .toList();
                assertEquals(1, marks.size(), "the transcript's Compacted divider (H9)");
                assertEquals(
                        "manual", AcpJson.Compacted.of(marks.getFirst().text()).trigger());

                client.prompt(sid, "q4").get(30, TimeUnit.SECONDS);
                List<JsonNode> next = messages(server.requests.get(4));
                assertTrue(next.get(1).path("content").asText().contains("We talked about one."));
                assertEquals("q2", next.get(3).path("content").asText(), "the last two turns are whole");
                assertEquals("q4", next.get(next.size() - 1).path("content").asText());
            } finally {
                client.dispose();
            }
        }
    }
}
