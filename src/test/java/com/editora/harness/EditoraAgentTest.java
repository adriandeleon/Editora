package com.editora.harness;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Editora Agent end to end, the way the AI Agent panel drives it: {@link AcpClient} over an
 * {@link InProcessAcpTransport} to an {@link EditoraAgent}, which talks to a {@link FakeModelServer}.
 */
class EditoraAgentTest {

    @TempDir
    Path dir;

    static final class Host implements AcpClient.Host {
        final List<AcpJson.Update> updates = new CopyOnWriteArrayList<>();
        final List<AcpJson.Usage> usages = new CopyOnWriteArrayList<>();

        @Override
        public void onUpdate(AcpJson.Update update) {
            updates.add(update);
        }

        @Override
        public void onUsage(String sessionId, AcpJson.Usage usage) {
            usages.add(usage);
        }

        @Override
        public void onExit(int code) {}

        @Override
        public String readTextFile(String path, Integer line, Integer limit) {
            return "";
        }

        @Override
        public void writeTextFile(String path, String content) {}

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            return CompletableFuture.completedFuture(null);
        }

        String text(AcpJson.UpdateKind kind) {
            StringBuilder sb = new StringBuilder();
            updates.stream().filter(u -> u.kind() == kind).forEach(u -> sb.append(u.text()));
            return sb.toString();
        }
    }

    private final Host host = new Host();

    private AcpClient start(AgentConfig config) throws Exception {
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

    private static AgentConfig config(FakeModelServer server, String key, double cap, Supplier<EditorState> state) {
        return AgentConfig.of("deepseek", server.endpoint(), "", key, cap, state);
    }

    private static List<JsonNode> messages(JsonNode request) {
        List<JsonNode> list = new java.util.ArrayList<>();
        request.path("messages").forEach(list::add);
        return list;
    }

    @Test
    void aChatStreamsTheAnswerCarriesTheHistoryAndReportsCost() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.chunk("{\"reasoning_content\":\"plan\"}", null)
                            + FakeModelServer.answer("First answer.", 1_000_000, 0)))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Second.", 10, 5)));
            AcpClient client = start(config(server, "sk-FAKE", 0, () -> EditorState.NONE));
            try {
                AcpJson.SessionInfo session = client.newSession(dir).get(30, TimeUnit.SECONDS);
                assertEquals("deepseek-chat", session.currentModelId(), "the provider's default model");
                assertTrue(session.models().size() >= 2, "the model picker lists the provider's models");

                assertEquals(
                        "end_turn", client.prompt(session.sessionId(), "Hi").get(30, TimeUnit.SECONDS));
                assertEquals("First answer.", host.text(AcpJson.UpdateKind.AGENT_MESSAGE));
                assertEquals("plan", host.text(AcpJson.UpdateKind.AGENT_THOUGHT));
                Await.until(() -> !host.usages.isEmpty(), "the usage update");
                AcpJson.Usage usage = host.usages.get(0);
                assertNotNull(usage.costAmount());
                assertEquals(0.28, usage.costAmount(), 1e-9, "1M uncached prompt tokens at DeepSeek's list price");
                assertEquals(128_000, usage.size());

                assertEquals(
                        "end_turn", client.prompt(session.sessionId(), "And?").get(30, TimeUnit.SECONDS));
                List<JsonNode> second = messages(server.requests.get(1));
                assertEquals("system", second.get(0).path("role").asText());
                assertEquals("Hi", second.get(1).path("content").asText());
                assertEquals("First answer.", second.get(2).path("content").asText());
                assertEquals("And?", second.get(3).path("content").asText());
                assertFalse(second.get(2).has("reasoning_content"), "reasoning is never sent back");
                assertEquals(
                        messages(server.requests.get(0)).get(0),
                        second.get(0),
                        "the system prompt is byte-identical turn to turn, so the provider caches it");
                assertEquals("Bearer sk-FAKE", server.authorizations.get(0));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void eachPromptCarriesTheEditorStateAheadOfTheUsersText() throws Exception {
        EditorState state =
                new EditorState("src/Foo.java", 12, 3, "method bar in class Foo", 0, 0, "", List.of(), null);
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("ok", 1, 1)));
            AcpClient client = start(config(server, "sk-FAKE", 0, () -> state));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.prompt(session, "What does this do?").get(30, TimeUnit.SECONDS);
                String user =
                        messages(server.requests.get(0)).get(1).path("content").asText();
                assertTrue(user.startsWith("<editor_state>\nActive file: src/Foo.java, caret at line 12"), user);
                assertTrue(user.endsWith("</editor_state>\n\nWhat does this do?"), user);
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void withoutAKeyTheAgentSaysWhereToAddOneAndCallsNoModel() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            AcpClient client = start(config(server, "", 0, () -> EditorState.NONE));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals("end_turn", client.prompt(session, "Hi").get(30, TimeUnit.SECONDS));
                assertTrue(host.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("DeepSeek"));
                assertTrue(server.requests.isEmpty(), "no request without a key");
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aChatThatReachedItsCostCapStopsBeforeTheNextRequest() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("pricey", 1_000_000, 1_000_000)));
            AcpClient client = start(config(server, "sk-FAKE", 0.50, () -> EditorState.NONE));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.prompt(session, "one").get(30, TimeUnit.SECONDS); // $0.70: over the cap after this turn
                host.updates.clear();
                assertEquals("end_turn", client.prompt(session, "two").get(30, TimeUnit.SECONDS));
                assertEquals(1, server.requests.size(), "the second turn sends nothing");
                assertTrue(host.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("$0.70"), host.updates.toString());
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void stopEndsTheTurnAsCancelledAndKeepsWhatWasSaid() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.stalling(
                            FakeModelServer.chunk("{\"content\":\"partial\"}", null),
                            FakeModelServer.answer("never", 1, 1),
                            release))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("next", 1, 1)));
            AcpClient client = start(config(server, "sk-FAKE", 0, () -> EditorState.NONE));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                CompletableFuture<String> turn = client.prompt(session, "long one");
                Await.until(() -> host.text(AcpJson.UpdateKind.AGENT_MESSAGE).equals("partial"), "the first chunk");
                client.cancel(session);
                assertEquals("cancelled", turn.get(30, TimeUnit.SECONDS));
                client.prompt(session, "again").get(30, TimeUnit.SECONDS);
                String kept =
                        messages(server.requests.get(1)).get(2).path("content").asText();
                assertTrue(kept.startsWith("partial"), "the stopped answer stays in the history: " + kept);
            } finally {
                release.countDown();
                client.dispose();
            }
        }
    }

    @Test
    void aProviderErrorFailsTheTurnWithItsMessageAndTheNextTurnStartsClean() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.error(402, "{\"error\":{\"message\":\"Insufficient Balance\"}}"))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("ok", 1, 1)));
            AcpClient client = start(config(server, "sk-FAKE", 0, () -> EditorState.NONE));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                ExecutionException e = assertThrows(
                        ExecutionException.class,
                        () -> client.prompt(session, "Hi").get(30, TimeUnit.SECONDS));
                assertTrue(
                        e.getCause().getMessage().contains("Insufficient Balance"),
                        e.getCause().getMessage());
                client.prompt(session, "Hi again").get(30, TimeUnit.SECONDS);
                assertEquals(2, messages(server.requests.get(1)).size(), "the failed exchange is not in the history");
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void theModelPickerSwitchesTheModelTheNextRequestUses() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("ok", 1, 1)));
            AcpClient client = start(config(server, "sk-FAKE", 0, () -> EditorState.NONE));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.setModel(session, "deepseek-reasoner").get(30, TimeUnit.SECONDS);
                client.prompt(session, "Hi").get(30, TimeUnit.SECONDS);
                assertEquals(
                        "deepseek-reasoner",
                        server.requests.get(0).path("model").asText());
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aChatCannotBeResumedAfterTheAgentStopped() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            AcpClient client = start(config(server, "sk-FAKE", 0, () -> EditorState.NONE));
            try {
                ExecutionException e = assertThrows(
                        ExecutionException.class,
                        () -> client.resumeSession("old", dir).get(30, TimeUnit.SECONDS));
                assertTrue(
                        e.getCause().getMessage().contains("new chat"),
                        e.getCause().getMessage());
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void promptBlocksAreJoinedAndAttachmentsNamed() {
        com.fasterxml.jackson.databind.ObjectMapper m = new com.fasterxml.jackson.databind.ObjectMapper();
        var blocks = m.createArrayNode();
        blocks.addObject().put("type", "text").put("text", "Look at");
        blocks.addObject().put("type", "resource_link").put("uri", "file:///a.txt");
        blocks.addObject().put("type", "image");
        assertEquals("Look at\n\n[attached: file:///a.txt]", EditoraAgent.promptText(blocks));
    }

    @Test
    void moneyShowsCentsOrFractionsOfACent() {
        assertEquals("$0.0031", EditoraAgent.money(0.0031));
        assertEquals("$1.25", EditoraAgent.money(1.25));
    }
}
