package com.editora.agent;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.lsp.AsyncPipeWriter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AcpClientConfigTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void modernSelectorsUseAdvertisedIdsAndRefreshStateWhileLegacyAgentsStillWork() throws Exception {
        var updates = new AtomicReference<AcpJson.SessionInfo>();
        var process = new CapturingProcess();
        var client = new AcpClient(List.of("unused"), Path.of("."), new AcpClient.Host() {
            public void onUpdate(AcpJson.Update update) {}

            public void onSessionConfig(String sessionId, AcpJson.SessionInfo info) {
                assertEquals("s1", sessionId);
                updates.set(info);
            }

            public void onExit(int code) {}

            public String readTextFile(String path, Integer line, Integer limit) {
                return "";
            }

            public void writeTextFile(String path, String content) {}

            public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
                return CompletableFuture.completedFuture(null);
            }
        });
        Field connectionField = AcpClient.class.getDeclaredField("connection");
        connectionField.setAccessible(true);
        connectionField.set(client, AcpTestConnections.alive(process.getOutputStream()));
        // start() is what normally opens the connection and pairs it with its ordered writer; this test attaches fakes.
        Field writerField = AcpClient.class.getDeclaredField("writer");
        writerField.setAccessible(true);
        writerField.set(client, process.writer);
        try {
            var modern = mapper.readTree("""
                    {"sessionId":"s1","configOptions":[
                      {"id":"local-model","category":"model","type":"select","currentValue":"model-a",
                       "options":[{"value":"model-a","name":"A"},{"value":"model-b","name":"B"}]},
                      {"id":"permission-mode","category":"mode","type":"select","currentValue":"plan",
                       "options":[{"value":"plan","name":"Plan"}]}]}
                    """);
            var started = client.newSession(Path.of("."));
            respond(client, process.take(), modern);
            assertEquals("model-a", started.join().currentModelId());
            assertTrue(
                    client.setEffort("s1", "high").isCompletedExceptionally(),
                    "an agent with no thought_level option has no effort to set: refused, nothing sent");
            var changed = client.setModel("s1", "model-b");
            var request = process.take();
            assertEquals("session/set_config_option", request.path("method").asText());
            assertEquals("local-model", request.path("params").path("configId").asText());
            assertEquals("model-b", request.path("params").path("value").asText());
            ((ObjectNode) modern.path("configOptions").get(0)).put("currentValue", "model-b");
            respond(client, request, modern);
            changed.join();
            assertEquals("model-b", updates.get().currentModelId());
            var mode = client.setMode("s1", "plan");
            request = process.take();
            assertEquals("session/set_config_option", request.path("method").asText());
            assertEquals(
                    "permission-mode", request.path("params").path("configId").asText());
            respond(client, request, modern);
            mode.join();
            ((ObjectNode) modern.path("configOptions").get(0)).put("currentValue", "model-a");
            var params = mapper.createObjectNode().put("sessionId", "s1");
            params.putObject("update")
                    .put("sessionUpdate", "config_option_update")
                    .set("configOptions", modern.path("configOptions"));
            deliver(client, AcpJson.notification(mapper, "session/update", params));
            assertEquals("model-a", updates.get().currentModelId());
            var resumed = client.resumeSession("s1", Path.of("."));
            respond(client, process.take(), modern);
            assertEquals("model-a", resumed.join().currentModelId());
            // A legacy session clears any modern selector ids from the prior session.
            var legacy = client.newSession(Path.of("."));
            respond(client, process.take(), mapper.createObjectNode().put("sessionId", "s2"));
            legacy.join();
            var legacyModel = client.setModel("s2", "opus");
            request = process.take();
            assertEquals("session/set_model", request.path("method").asText());
            assertEquals("opus", request.path("params").path("modelId").asText());
            respond(client, request, mapper.createObjectNode());
            legacyModel.join();
            var legacyMode = client.setMode("s2", "code");
            request = process.take();
            assertEquals("session/set_mode", request.path("method").asText());
            respond(client, request, mapper.createObjectNode());
            legacyMode.join();
        } finally {
            connectionField.set(client, null); // the fake connection has nothing to stop
            client.dispose();
        }
    }

    @Test
    void aConfigAnswerKeepsTheCatalogsOfferedBesideItAndWhatTheV1RequestsMoved() throws Exception {
        // G10 (docs/ade-acp-v2.md §6): an agent may offer models the v1 way beside config options for its mode and
        // effort (Qwen Code does). Before, each config answer was parsed alone: switching the effort emptied the
        // model chip, and a model switched by session/set_model came back as the one the session started with.
        var updates = new AtomicReference<AcpJson.SessionInfo>();
        var process = new CapturingProcess();
        var client = new AcpClient(List.of("unused"), Path.of("."), new AcpClient.Host() {
            public void onUpdate(AcpJson.Update update) {}

            public void onSessionConfig(String sessionId, AcpJson.SessionInfo info) {
                if (sessionId.equals("s1")) {
                    updates.set(info);
                }
            }

            public void onExit(int code) {}

            public String readTextFile(String path, Integer line, Integer limit) {
                return "";
            }

            public void writeTextFile(String path, String content) {}

            public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
                return CompletableFuture.completedFuture(null);
            }
        });
        Field connectionField = AcpClient.class.getDeclaredField("connection");
        connectionField.setAccessible(true);
        connectionField.set(client, AcpTestConnections.alive(process.getOutputStream()));
        Field writerField = AcpClient.class.getDeclaredField("writer");
        writerField.setAccessible(true);
        writerField.set(client, process.writer);
        try {
            var mixed = mapper.readTree("""
                    {"sessionId":"s1",
                     "models":{"currentModelId":"qwen-a","availableModels":[
                        {"modelId":"qwen-a","name":"A"},{"modelId":"qwen-b","name":"B"}]},
                     "configOptions":[
                      {"id":"approval","category":"mode","type":"select","currentValue":"default",
                       "options":[{"value":"default","name":"Default"},{"value":"plan","name":"Plan"}]},
                      {"id":"reasoning","category":"thought_level","type":"select","currentValue":"low",
                       "options":[{"value":"low","name":"Low"},{"value":"high","name":"High"}]}]}
                    """);
            var started = client.newSession(Path.of("."));
            respond(client, process.take(), mixed);
            assertEquals(2, started.join().models().size());

            // The model has no config option: session/set_model, and the client keeps that it moved.
            var model = client.setModel("s1", "qwen-b");
            var request = process.take();
            assertEquals("session/set_model", request.path("method").asText());
            respond(client, request, mapper.createObjectNode());
            model.join();

            // The effort is a config option; its answer carries only the options.
            var effort = client.setEffort("s1", "high");
            request = process.take();
            assertEquals("session/set_config_option", request.path("method").asText());
            assertEquals("reasoning", request.path("params").path("configId").asText());
            var answer = mapper.readTree("""
                    {"configOptions":[
                      {"id":"approval","category":"mode","type":"select","currentValue":"default",
                       "options":[{"value":"default","name":"Default"},{"value":"plan","name":"Plan"}]},
                      {"id":"reasoning","category":"thought_level","type":"select","currentValue":"high",
                       "options":[{"value":"low","name":"Low"},{"value":"high","name":"High"}]}]}
                    """);
            respond(client, request, answer);
            effort.join();
            AcpJson.SessionInfo info = updates.get();
            assertEquals("high", info.currentEffortId());
            assertEquals(
                    List.of("qwen-a", "qwen-b"),
                    info.models().stream().map(AcpJson.ModelInfo::modelId).toList(),
                    "the model chip keeps its models");
            assertEquals("qwen-b", info.currentModelId(), "and the model session/set_model moved to");
            assertEquals("default", info.currentModeId());

            // The agent moves its own mode (current_mode_update); a later answer with no options list changes
            // nothing, where before it emptied every chip.
            var params = mapper.createObjectNode().put("sessionId", "s1");
            params.putObject("update")
                    .put("sessionUpdate", "current_mode_update")
                    .put("currentModeId", "plan");
            deliver(client, AcpJson.notification(mapper, "session/update", params));
            var bare = client.setEffort("s1", "low");
            request = process.take();
            respond(client, request, mapper.createObjectNode());
            bare.join();
            info = updates.get();
            assertEquals("plan", info.currentModeId(), "an answer with no options keeps the mode the agent moved to");
            assertEquals("high", info.currentEffortId(), "and does not empty the effort chip");
            assertEquals("qwen-b", info.currentModelId());

            // A child session's config answer leaves this session's state alone.
            var child = mapper.createObjectNode().put("sessionId", "child");
            child.putObject("update")
                    .put("sessionUpdate", "config_option_update")
                    .putArray("configOptions");
            deliver(client, AcpJson.notification(mapper, "session/update", child));
            var again = client.setEffort("s1", "high");
            request = process.take();
            assertEquals("reasoning", request.path("params").path("configId").asText(), "still offered");
            respond(client, request, answer);
            again.join();
            assertEquals(2, updates.get().models().size());
        } finally {
            connectionField.set(client, null);
            client.dispose();
        }
    }

    @Test
    void theStateMovesAsTheAgentSaysAndPureHelpersCopy() throws Exception {
        JsonNode state = mapper.readTree("""
                {"modes":{"currentModeId":"a","availableModes":[{"id":"a"},{"id":"b"}]},
                 "configOptions":[{"id":"m","category":"mode","type":"select","currentValue":"a"}]}""");
        ObjectNode moved = AcpJson.withCurrent(state, "mode", "b");
        assertEquals("b", moved.path("modes").path("currentModeId").asText());
        assertEquals(
                "b", moved.path("configOptions").get(0).path("currentValue").asText());
        assertEquals("a", state.path("modes").path("currentModeId").asText(), "the kept state is not changed");
        ObjectNode answered = AcpJson.withConfigAnswer(state, mapper.readTree("{\"configOptions\":[]}"));
        assertEquals(0, answered.path("configOptions").size());
        assertEquals("a", answered.path("modes").path("currentModeId").asText());
        assertEquals(state, AcpJson.withConfigAnswer(state, mapper.createObjectNode()));
    }

    @Test
    void aResumeLoadsTheSessionWhenTheAgentCanSoItsChatIsReplayed() throws Exception {
        // Smoke F3: a resumed chat came back empty. session/resume reopens a chat without replaying it; an agent
        // that offers session/load (Codex's adapter, the Editora Agent) replays the chat to a load.
        assertEquals("session/load", resumeMethodFor(mapper.readTree("""
                {"protocolVersion":1,"agentCapabilities":{"loadSession":true,"sessionCapabilities":{"resume":{}}}}
                """)));
        assertEquals("session/resume", resumeMethodFor(mapper.readTree("""
                {"protocolVersion":1,"agentCapabilities":{"loadSession":false}}
                """)));
        assertEquals("session/resume", resumeMethodFor(mapper.readTree("{\"protocolVersion\":1}")));
    }

    /** The method {@code resumeSession} sends to an agent that answered {@code initialize} with {@code init}. */
    private String resumeMethodFor(JsonNode init) throws Exception {
        var process = new CapturingProcess();
        var client = new AcpClient(List.of("unused"), Path.of("."), new AcpClient.Host() {
            public void onUpdate(AcpJson.Update update) {}

            public void onExit(int code) {}

            public String readTextFile(String path, Integer line, Integer limit) {
                return "";
            }

            public void writeTextFile(String path, String content) {}

            public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
                return CompletableFuture.completedFuture(null);
            }
        });
        Field connectionField = AcpClient.class.getDeclaredField("connection");
        connectionField.setAccessible(true);
        connectionField.set(client, AcpTestConnections.alive(process.getOutputStream()));
        Field writerField = AcpClient.class.getDeclaredField("writer");
        writerField.setAccessible(true);
        writerField.set(client, process.writer);
        try {
            var initialized = client.initialize();
            respond(client, process.take(), init);
            initialized.join();
            var resumed = client.resumeSession("s1", Path.of("."));
            JsonNode request = process.take();
            assertEquals("s1", request.path("params").path("sessionId").asText());
            respond(client, request, mapper.createObjectNode());
            resumed.join();
            return request.path("method").asText();
        } finally {
            connectionField.set(client, null);
            client.dispose();
        }
    }

    private void respond(AcpClient client, JsonNode request, JsonNode result) throws Exception {
        deliver(client, AcpJson.response(mapper, request.path("id"), result));
    }

    private void deliver(AcpClient client, JsonNode message) throws Exception {
        var method = AcpClient.class.getDeclaredMethod("handleLine", String.class);
        method.setAccessible(true);
        method.invoke(client, message.toString());
    }

    private final class CapturingProcess extends Process {
        private final ByteArrayOutputStream sent = new ByteArrayOutputStream();
        final AsyncPipeWriter writer = new AsyncPipeWriter(sent, "acp-test-writer", () -> {});

        JsonNode take() throws Exception {
            // Messages are written by the client's writer thread, not by the call that sent them.
            assertTrue(writer.awaitDrained(10, TimeUnit.SECONDS));
            JsonNode request = mapper.readTree(sent.toString(StandardCharsets.UTF_8));
            sent.reset();
            return request;
        }

        public OutputStream getOutputStream() {
            return sent;
        }

        public InputStream getInputStream() {
            return InputStream.nullInputStream();
        }

        public InputStream getErrorStream() {
            return InputStream.nullInputStream();
        }

        public int waitFor() {
            return 0;
        }

        public int exitValue() {
            return 0;
        }

        public void destroy() {}

        public boolean isAlive() {
            return true;
        }
    }
}
