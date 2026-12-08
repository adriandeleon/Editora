package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Milestone 8 end to end over ACP: retries, a full context window, cut-off and empty replies, loops. */
class EditoraAgentEnduranceTest {

    @TempDir
    Path dir;

    private final EditoraAgentTest.Host host = new EditoraAgentTest.Host();

    private AcpClient start(FakeModelServer server) throws Exception {
        AgentConfig config =
                AgentConfig.of("deepseek", server.endpoint(), "", "sk-FAKE", 0, () -> EditorState.NONE, null);
        AcpClient client = new AcpClient(
                new InProcessAcpTransport("editora", (in, out, cwd) -> {
                    EditoraAgent agent = new EditoraAgent(config, new ModelClient(), () -> "TestOS");
                    agent.retryBaseMillis = 1; // the waits between tries, shortened
                    agent.serve(in, out, cwd);
                }),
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

    private static JsonNode last(JsonNode request) {
        List<JsonNode> m = messages(request);
        return m.get(m.size() - 1);
    }

    private static FakeModelServer.Reply ok(String text) {
        return FakeModelServer.Reply.sse(FakeModelServer.answer(text, 10, 5));
    }

    @Test
    void anOverloadedProviderIsTriedAgainAndTheAnswerComes() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.error(503, "{\"error\":{\"message\":\"Server overloaded\"}}"))
                    .reply(FakeModelServer.Reply.error(429, "{\"error\":{\"message\":\"Rate limit\"}}"))
                    .reply(ok("Done."));
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals("end_turn", client.prompt(sid, "Hi").get(30, TimeUnit.SECONDS));
                assertEquals("Done.", host.text(AcpJson.UpdateKind.AGENT_MESSAGE));
                assertEquals(3, server.requests.size());
                assertTrue(host.text(AcpJson.UpdateKind.AGENT_THOUGHT).contains("Server overloaded"));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aProviderThatKeepsFailingIsGivenUpOnAfterTheLastTry() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            for (int i = 0; i < Endurance.MAX_ATTEMPTS; i++) {
                server.reply(FakeModelServer.Reply.error(502, "{\"error\":{\"message\":\"Bad gateway\"}}"));
            }
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                ExecutionException e = assertThrows(
                        ExecutionException.class, () -> client.prompt(sid, "Hi").get(30, TimeUnit.SECONDS));
                assertTrue(String.valueOf(e.getCause().getMessage()).contains("Bad gateway"), e.getMessage());
                assertEquals(Endurance.MAX_ATTEMPTS, server.requests.size());
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aBadKeyIsNotTriedAgain() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.error(401, "{\"error\":{\"message\":\"Authentication failed\"}}"));
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertThrows(
                        ExecutionException.class, () -> client.prompt(sid, "Hi").get(30, TimeUnit.SECONDS));
                assertEquals(1, server.requests.size());
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aFullContextWindowIsCompactedAndTheStepSentAgain() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            for (String a : List.of("one", "two", "three")) {
                server.reply(ok(a));
            }
            server.reply(FakeModelServer.Reply.error(
                            400, "{\"error\":{\"message\":\"This model's maximum context length is 65536 tokens\"}}"))
                    .reply(ok("We talked about one."))
                    .reply(ok("four"));
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                for (String q : List.of("q1", "q2", "q3")) {
                    client.prompt(sid, q).get(30, TimeUnit.SECONDS);
                }
                assertEquals("end_turn", client.prompt(sid, "q4").get(30, TimeUnit.SECONDS));
                assertEquals(
                        Compaction.SUMMARY_REQUEST,
                        last(server.requests.get(4)).path("content").asText());
                List<JsonNode> resent = messages(server.requests.get(5));
                assertTrue(resent.get(1).path("content").asText().contains("We talked about one."), resent.toString());
                assertEquals("q4", last(server.requests.get(5)).path("content").asText());
                assertTrue(host.text(AcpJson.UpdateKind.AGENT_MESSAGE).endsWith("four"));
            } finally {
                client.dispose();
            }
        }
    }

    private static final FakeModelServer.Reply WINDOW_FULL = FakeModelServer.Reply.error(
            400, "{\"error\":{\"message\":\"This model's maximum context length is 65536 tokens\"}}");

    /** Six files of 2,000 characters each, and replies that read them one by one. */
    private void readSixFiles(FakeModelServer server) throws Exception {
        for (int i = 1; i <= 6; i++) {
            Files.writeString(dir.resolve("F" + i + ".txt"), ("file " + i + " line\n").repeat(150));
            server.reply(FakeModelServer.Reply.sse(
                    FakeModelServer.toolCall("c" + i, "read_file", "{\"path\":\"F" + i + ".txt\"}")));
        }
    }

    private static List<String> toolResults(JsonNode request) {
        List<String> out = new ArrayList<>();
        for (JsonNode msg : messages(request)) {
            if (msg.path("role").asText().equals("tool")) {
                out.add(msg.path("content").asText());
            }
        }
        return out;
    }

    @Test
    void aWindowFilledByOneLongTurnStubsTheTurnsOlderResultsAndGoesOn() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            readSixFiles(server);
            server.reply(WINDOW_FULL).reply(ok("Read them all."));
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals("end_turn", client.prompt(sid, "Read the files").get(30, TimeUnit.SECONDS));
                assertEquals(8, server.requests.size());
                List<String> resent = toolResults(server.requests.get(7));
                assertEquals(6, resent.size(), resent.toString());
                for (int i = 0; i < 2; i++) {
                    assertTrue(resent.get(i).startsWith(Compaction.STUB_PREFIX), "older result stubbed: " + resent);
                }
                for (int i = 2; i < 6; i++) {
                    assertTrue(resent.get(i).contains("file " + (i + 1) + " line"), "the last results stay whole");
                }
                assertTrue(host.text(AcpJson.UpdateKind.AGENT_MESSAGE).endsWith("Read them all."));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aTurnThatFailsAfterItsToolsRanIsKeptForTheNextPrompt() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            readSixFiles(server);
            server.reply(WINDOW_FULL).reply(WINDOW_FULL).reply(WINDOW_FULL).reply(ok("Fine."));
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertThrows(
                        ExecutionException.class,
                        () -> client.prompt(sid, "Read the files").get(30, TimeUnit.SECONDS));
                client.prompt(sid, "What did you read?").get(30, TimeUnit.SECONDS);
                JsonNode next = server.requests.get(server.requests.size() - 1);
                String all = messages(next).toString();
                assertTrue(all.contains("Read the files"), "the failed turn's prompt is kept: " + all);
                assertEquals(6, toolResults(next).size(), "and its tool calls: " + all);
                assertTrue(all.contains("This turn ended with an error"), all);
                assertEquals("What did you read?", last(next).path("content").asText());
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aReplyCutAtTheLengthLimitGoesOn() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(
                            FakeModelServer.chunk("{\"content\":\"The first half\"}", "length") + "data: [DONE]\n\n"))
                    .reply(ok(" and the rest."));
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals("end_turn", client.prompt(sid, "Explain").get(30, TimeUnit.SECONDS));
                assertEquals("The first half and the rest.", host.text(AcpJson.UpdateKind.AGENT_MESSAGE));
                assertEquals(
                        Endurance.CONTINUE,
                        last(server.requests.get(1)).path("content").asText());
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aReplyThatOnlyThoughtIsAskedOnceForTheAnswer() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.chunk("{\"reasoning_content\":\"hmm\"}", null)
                            + FakeModelServer.chunk("{\"content\":\"\"}", "stop")
                            + "data: [DONE]\n\n"))
                    .reply(ok("Here it is."));
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.prompt(sid, "Why?").get(30, TimeUnit.SECONDS);
                assertEquals("Here it is.", host.text(AcpJson.UpdateKind.AGENT_MESSAGE));
                assertEquals(
                        Endurance.ANSWER_NOW,
                        last(server.requests.get(1)).path("content").asText());
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void theSameCallOverAndOverIsNotedThenStopsTheTurn() throws Exception {
        Files.writeString(dir.resolve("A.txt"), "hello\n");
        try (FakeModelServer server = new FakeModelServer()) {
            for (int i = 1; i <= Endurance.LOOP_STOP; i++) {
                server.reply(FakeModelServer.Reply.sse(
                        FakeModelServer.toolCall("c" + i, "read_file", "{\"path\":\"A.txt\"}")));
            }
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals("end_turn", client.prompt(sid, "Read it").get(30, TimeUnit.SECONDS));
                assertEquals(Endurance.LOOP_STOP, server.requests.size(), "no request after the fifth call");
                String third = last(server.requests.get(3)).path("content").asText();
                assertTrue(third.startsWith("[You have made this same call 2 times"), third);
                String second = last(server.requests.get(2)).path("content").asText();
                assertTrue(second.contains("hello"), second);
                assertTrue(
                        host.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("read_file")
                                || host.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("Read A.txt"),
                        host.text(AcpJson.UpdateKind.AGENT_MESSAGE));
            } finally {
                client.dispose();
            }
        }
    }
}
