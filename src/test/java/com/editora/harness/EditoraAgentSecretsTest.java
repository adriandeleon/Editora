package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpClient;
import com.editora.agent.InProcessAcpTransport;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Secrets never reach the model, end to end over ACP: a read file's, the editor's own keys, and no write-back. */
class EditoraAgentSecretsTest {

    @TempDir
    Path dir;

    private final EditoraAgentTest.Host host = new EditoraAgentTest.Host();

    private AcpClient start(FakeModelServer server) throws Exception {
        AgentConfig config = AgentConfig.of(
                        "deepseek", server.endpoint(), "", "sk-FAKE", 0, () -> EditorState.NONE, null)
                .withSecrets(java.util.Set.of("anthropic-key-0123456789"));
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

    private static String allSent(FakeModelServer server) {
        List<String> all = new ArrayList<>();
        server.requests.forEach(r -> all.add(r.toString()));
        return String.join("\n", all);
    }

    private static JsonNode lastMessage(JsonNode request) {
        JsonNode messages = request.path("messages");
        return messages.get(messages.size() - 1);
    }

    @Test
    void aSecretInAReadFileNeverReachesTheModel() throws Exception {
        Files.writeString(
                dir.resolve(".env"),
                "STRIPE_SECRET=whsec_9f8e7d6c5b4a\nOTHER_KEY=anthropic-key-0123456789\nPORT=8080\n");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall("c1", "read_file", "{\"path\":\".env\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("It sets a port and two keys.", 10, 5)));
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.prompt(sid, "What is in .env?").get(30, TimeUnit.SECONDS);
                String sent = allSent(server);
                assertFalse(sent.contains("whsec_9f8e7d6c5b4a"), "the file's secret");
                assertFalse(sent.contains("anthropic-key-0123456789"), "the editor's own key");
                String result =
                        lastMessage(server.requests.get(1)).path("content").asText();
                assertTrue(result.contains("STRIPE_SECRET=[REDACTED:secret]"), result);
                assertTrue(result.contains("PORT=8080"), result);
                assertTrue(result.contains("2 secret values were hidden"), result);
                assertFalse(
                        host.updates.stream()
                                .filter(u -> u.toolCall() != null)
                                .anyMatch(u ->
                                        String.valueOf(u.toolCall().output()).contains("whsec_")),
                        "the panel's row shows what the model saw");
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void writingAPlaceholderBackIsRefused() throws Exception {
        Files.writeString(dir.resolve(".env"), "STRIPE_SECRET=whsec_9f8e7d6c5b4a\nPORT=8080\n");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "c1",
                            "write_file",
                            "{\"path\":\".env\",\"content\":\"STRIPE_SECRET=[REDACTED:secret]\\nPORT=9090\\n\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("I left it.", 10, 5)));
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.prompt(sid, "Change the port to 9090").get(30, TimeUnit.SECONDS);
                String result =
                        lastMessage(server.requests.get(1)).path("content").asText();
                assertTrue(result.startsWith("Refused: the new text holds [REDACTED:"), result);
                assertTrue(host.writes.isEmpty(), "nothing was written");
                assertEquals("STRIPE_SECRET=whsec_9f8e7d6c5b4a\nPORT=8080\n", Files.readString(dir.resolve(".env")));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void anAttachedFilesSecretsAreHiddenButWhatTheUserTypedIsNot() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("ok", 10, 5)));
            AcpClient client = start(server);
            try {
                String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                var blocks = new com.fasterxml.jackson.databind.ObjectMapper().createArrayNode();
                blocks.addObject().put("type", "text").put("text", "Use token abc123def456ghi789 for the test");
                blocks.addObject()
                        .put("type", "resource")
                        .putObject("resource")
                        .put("uri", "file:///app/.env")
                        .put("text", "API_KEY=Zm9vYmFyYmF6cXV4MTIz\n");
                String text = EditoraAgent.promptText(blocks, new SecretRedactor(List.of()));
                assertTrue(text.contains("Use token abc123def456ghi789"), "typed: theirs to send");
                assertTrue(text.contains("API_KEY=[REDACTED:secret]"), text);
                assertFalse(text.contains("Zm9vYmFy"), text);
            } finally {
                client.dispose();
            }
        }
    }
}
