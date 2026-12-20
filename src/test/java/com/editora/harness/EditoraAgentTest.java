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
import com.editora.ai.AgentProviders;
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

        final List<String> reads = new CopyOnWriteArrayList<>();

        @Override
        public String readTextFile(String path, Integer line, Integer limit) throws Exception {
            reads.add(path);
            return java.nio.file.Files.readString(Path.of(path));
        }

        final java.util.Map<String, String> writes = new java.util.concurrent.ConcurrentHashMap<>();
        final List<String> asked = new CopyOnWriteArrayList<>();
        /** The option the user picks when asked; null = the dialog was dismissed. */
        volatile String answer;

        @Override
        public void writeTextFile(String path, String content) {
            writes.put(path, content);
        }

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            asked.add(title + " "
                    + options.stream().map(AcpJson.PermissionOption::optionId).toList());
            return CompletableFuture.completedFuture(answer);
        }

        final List<AcpJson.PermissionRequest> requests = new CopyOnWriteArrayList<>();

        @Override
        public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
            requests.add(request);
            return requestPermission(request.title(), request.options());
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
        return AgentConfig.of("deepseek", server.endpoint(), "", key, cap, state, null);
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

    /** Standing instructions sent with a session end its system prompt (docs/ade-harness-wants.md, H2). */
    @Test
    void standingInstructionsEndTheSystemPrompt() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Done.", 10, 5)));
            AcpClient client = start(config(server, "sk-FAKE", 0, () -> EditorState.NONE));
            try {
                assertTrue(client.takesInstructions(), "the Editora Agent says it takes them");
                client.instructions("Never push without asking.");
                AcpJson.SessionInfo session = client.newSession(dir).get(30, TimeUnit.SECONDS);
                client.prompt(session.sessionId(), "Hi").get(30, TimeUnit.SECONDS);
                JsonNode system = messages(server.requests.get(0)).get(0);
                assertEquals("system", system.path("role").asText());
                assertTrue(
                        system.path("content").asText().strip().endsWith("Never push without asking."),
                        system.toString());
                assertEquals(
                        "Hi",
                        messages(server.requests.get(0)).get(1).path("content").asText(),
                        "not in the user's prompt");
            } finally {
                client.dispose();
            }
        }
        assertEquals("p", com.editora.harness.SystemPrompt.withStanding("p", null));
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

    // --- the tool loop (milestone 3) ---------------------------------------------------------------------------

    private AgentConfig toolConfig(FakeModelServer server, FakeBridge bridge, int maxSteps) {
        return new AgentConfig(
                AgentProviders.DEEPSEEK,
                server.endpoint(),
                "deepseek-chat",
                "sk-FAKE",
                0,
                () -> EditorState.NONE,
                bridge,
                maxSteps);
    }

    @Test
    void aCallsLocationIsItsPathInsideTheFolderAtItsLine() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper m = new com.fasterxml.jackson.databind.ObjectMapper();
        Path root = dir.toAbsolutePath().normalize();
        assertEquals(
                new EditoraAgent.Location(root.resolve("src/A.java").toString(), 7),
                EditoraAgent.location(dir, m.readTree("{\"path\":\"src/A.java\",\"line\":7}")));
        assertEquals(
                new EditoraAgent.Location(root.resolve("B.java").toString(), 30),
                EditoraAgent.location(dir, m.readTree("{\"path\":\"B.java\",\"start_line\":30}")));
        assertEquals(
                new EditoraAgent.Location(root.resolve("C.java").toString(), null),
                EditoraAgent.location(dir, m.readTree("{\"path\":\"C.java\",\"line\":0}")),
                "line 0 is no line");
        assertEquals(null, EditoraAgent.location(dir, m.readTree("{\"path\":\"../outside.txt\"}")), "outside");
        assertEquals(null, EditoraAgent.location(dir, m.readTree("{\"query\":\"Foo\"}")), "no file named");
    }

    @Test
    void aToolCallReadsThroughTheClientShowsARowAndGoesBackToTheModel() throws Exception {
        java.nio.file.Files.writeString(dir.resolve("a.txt"), "one\ntwo\n");
        FakeBridge bridge = new FakeBridge();
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall("c1", "read_file", "{\"path\":\"a.txt\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("It says one, two.", 20, 5)));
            AcpClient client = start(toolConfig(server, bridge, 40));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals(
                        "end_turn", client.prompt(session, "What is in a.txt?").get(30, TimeUnit.SECONDS));

                // One read, of that file, compared as files: the path reaches the host spelled from the session
                // folder, which macOS (/var for /private/var) and Windows (RUNNER~1) spell otherwise than toRealPath.
                assertEquals(1, host.reads.size(), "read via the guard: " + host.reads);
                assertEquals(
                        dir.resolve("a.txt").toRealPath(),
                        java.nio.file.Path.of(host.reads.get(0)).toRealPath(),
                        "read via the guard");
                assertEquals("Read a.txt", host.text(AcpJson.UpdateKind.TOOL_CALL));
                assertEquals("completed", host.text(AcpJson.UpdateKind.TOOL_CALL_UPDATE));
                assertEquals("It says one, two.", host.text(AcpJson.UpdateKind.AGENT_MESSAGE));
                AcpJson.ToolCall row = host.updates.stream()
                        .filter(u -> u.kind() == AcpJson.UpdateKind.TOOL_CALL)
                        .findFirst()
                        .orElseThrow()
                        .toolCall();
                assertNotNull(row);
                assertEquals("c1", row.id());
                assertEquals("read", row.kind());
                assertEquals(
                        List.of(new AcpJson.Location(
                                dir.toAbsolutePath()
                                        .normalize()
                                        .resolve("a.txt")
                                        .toString(),
                                null)),
                        row.locations(),
                        "the row links the file it read");

                assertTrue(server.requests.get(0).has("tools"), "the model is offered the tools");
                List<JsonNode> second = messages(server.requests.get(1));
                assertEquals(
                        "c1", second.get(2).path("tool_calls").get(0).path("id").asText());
                assertEquals("tool", second.get(3).path("role").asText());
                assertEquals("1| one\n2| two", second.get(3).path("content").asText());
                // The tabs close in the turn's finally, after the "end_turn" reply has gone out.
                Await.until(() -> bridge.released == 1, "background tabs are closed when the turn ends");
                assertEquals(1, bridge.released, "background tabs are closed once");
                assertEquals(2, host.usages.size(), "each request is accounted");
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void theHistoryOfATurnWithToolsIsKeptWellFormedForTheNextTurn() throws Exception {
        java.nio.file.Files.writeString(dir.resolve("a.txt"), "x\n");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall("c1", "read_file", "{\"path\":\"a.txt\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("done", 1, 1)))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("again", 1, 1)));
            AcpClient client = start(toolConfig(server, new FakeBridge(), 40));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.prompt(session, "one").get(30, TimeUnit.SECONDS);
                client.prompt(session, "two").get(30, TimeUnit.SECONDS);
                List<String> roles = messages(server.requests.get(2)).stream()
                        .map(n -> n.path("role").asText())
                        .toList();
                assertEquals(List.of("system", "user", "assistant", "tool", "assistant", "user"), roles);
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void theSameFailingCallThreeTimesStopsTheTurn() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            for (int i = 0; i < 3; i++) {
                server.reply(FakeModelServer.Reply.sse(
                        FakeModelServer.toolCall("c" + i, "read_file", "{\"path\":\"missing.txt\"}")));
            }
            AcpClient client = start(toolConfig(server, new FakeBridge(), 40));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals("end_turn", client.prompt(session, "go").get(30, TimeUnit.SECONDS));
                assertEquals(3, server.requests.size());
                assertTrue(host.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("failed three times"));
                assertEquals("failedfailedfailed", host.text(AcpJson.UpdateKind.TOOL_CALL_UPDATE));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aTurnStopsAtItsStepCapAndSaysSo() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall("c1", "git_status", "{}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall("c2", "list_files", "{}")));
            AcpClient client = start(toolConfig(server, new FakeBridge(), 2));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals("max_turn_requests", client.prompt(session, "go").get(30, TimeUnit.SECONDS));
                assertEquals(2, server.requests.size());
                assertTrue(host.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("after 2 steps"));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void anUnknownToolIsAnsweredAndTheModelCarriesOn() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall("c1", "readFile", "{}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("ok", 1, 1)));
            AcpClient client = start(toolConfig(server, new FakeBridge(), 40));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals("end_turn", client.prompt(session, "go").get(30, TimeUnit.SECONDS));
                String answer =
                        messages(server.requests.get(1)).get(3).path("content").asText();
                assertTrue(answer.contains("Did you mean read_file?"), answer);
            } finally {
                client.dispose();
            }
        }
    }

    // --- edits and modes (milestone 4) -------------------------------------------------------------------------

    private static List<String> toolNames(JsonNode request) {
        List<String> names = new java.util.ArrayList<>();
        request.path("tools")
                .forEach(t -> names.add(t.path("function").path("name").asText()));
        return names;
    }

    @Test
    void inEditModeAnEditIsWrittenThroughTheClientWithoutAsking() throws Exception {
        java.nio.file.Files.writeString(dir.resolve("a.txt"), "old\n");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "c1", "edit_file", "{\"path\":\"a.txt\",\"old_text\":\"old\",\"new_text\":\"new\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Done.", 1, 1)));
            AcpClient client = start(toolConfig(server, new FakeBridge(), 40));
            try {
                AcpJson.SessionInfo info = client.newSession(dir).get(30, TimeUnit.SECONDS);
                assertEquals("edit", info.currentModeId(), "Edit is the default mode");
                assertEquals(3, info.modes().size());
                client.prompt(info.sessionId(), "change it").get(30, TimeUnit.SECONDS);
                assertEquals("new\n", writtenTo(dir.resolve("a.txt")), "written through the client: " + host.writes);
                assertTrue(host.asked.isEmpty());
                AcpJson.ToolCall done = host.updates.stream()
                        .filter(u -> u.kind() == AcpJson.UpdateKind.TOOL_CALL_UPDATE)
                        .findFirst()
                        .orElseThrow()
                        .toolCall();
                assertEquals(1, done.diffs().size(), "the row shows the change");
                assertEquals(1, done.diffs().get(0).added());
                assertEquals(1, done.diffs().get(0).removed());
                assertTrue(toolNames(server.requests.get(0)).contains("edit_file"));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aCommandIsAskedForEvenInEditModeAndAnAllowForTheChatCoversItAfter() throws Exception {
        FakeBridge bridge = new FakeBridge();
        bridge.commands.add(new com.editora.mcp.McpBridge.CommandInfo("maven.build", "Maven: Build", ""));
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("c1", "run_command", "{\"id\":\"maven.build\"}")))
                    .reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("c2", "run_command", "{\"id\":\"maven.build\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Built twice.", 1, 1)));
            AcpClient client = start(toolConfig(server, bridge, 40));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                host.answer = "allow_always";
                client.prompt(session, "build it twice").get(30, TimeUnit.SECONDS);
                assertEquals(List.of("maven.build", "maven.build"), bridge.ran);
                assertEquals(1, host.requests.size(), "asked once: 'for this chat' covers the second run");
                assertEquals("execute", host.requests.get(0).toolCall().kind());
                assertTrue(toolNames(server.requests.get(0)).contains("run_command"));
                assertTrue(toolNames(server.requests.get(0)).contains("show_file"));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void thePermissionButtonsAndModesAreInTheUsersLanguage() throws Exception { // AGENT-8
        FakeBridge bridge = new FakeBridge();
        bridge.commands.add(new com.editora.mcp.McpBridge.CommandInfo("maven.build", "Maven: Build", ""));
        com.editora.i18n.Messages.init("de");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("c1", "run_command", "{\"id\":\"maven.build\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Built.", 1, 1)));
            AcpClient client = start(toolConfig(server, bridge, 40));
            try {
                AcpJson.SessionInfo info = client.newSession(dir).get(30, TimeUnit.SECONDS);
                assertEquals(
                        List.of("Bearbeiten", "Fragen", "Plan"),
                        info.modes().stream().map(AcpJson.ModeInfo::name).toList());
                assertEquals("Fragt vor jeder Änderung.", info.modes().get(1).description());
                host.answer = "allow_once";
                client.prompt(info.sessionId(), "build it").get(30, TimeUnit.SECONDS);
                assertEquals(
                        List.of("Erlauben", "Für diesen Chat erlauben", "Ablehnen"),
                        host.requests.get(0).options().stream()
                                .map(AcpJson.PermissionOption::name)
                                .toList());
            } finally {
                client.dispose();
            }
        } finally {
            com.editora.i18n.Messages.init("en");
        }
    }

    @Test
    void planModeOffersNoToolThatActsOnTheEditor() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("A plan.", 1, 1)));
            AcpClient client = start(toolConfig(server, new FakeBridge(), 40));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.setMode(session, "plan").get(30, TimeUnit.SECONDS);
                client.prompt(session, "plan it").get(30, TimeUnit.SECONDS);
                List<String> offered = toolNames(server.requests.get(0));
                assertFalse(offered.contains("run_command"), offered.toString());
                assertFalse(offered.contains("open_project"), offered.toString());
                assertTrue(offered.contains("show_file"), "showing a file changes nothing: " + offered);
            } finally {
                client.dispose();
            }
        }
    }

    /** C11: a file left out of the session's objective is not read; another is. */
    @Test
    void aFileLeftOutIsNotRead() throws Exception {
        java.nio.file.Files.writeString(dir.resolve("a.txt"), "one two\n");
        java.nio.file.Files.writeString(dir.resolve("keys.txt"), "three four\n");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("c1", "read_file", "{\"path\":\"keys.txt\"}")))
                    .reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("c2", "read_file", "{\"path\":\"a.txt\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Done.", 1, 1)));
            AcpClient client = start(toolConfig(server, new FakeBridge(), 40));
            String session = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            try {
                com.editora.agent.AgentLimits.hold(session, new com.editora.agent.AgentLimits.Rule() {
                    @Override
                    public String refusal(com.editora.agent.AgentLimits.Tool tool, java.nio.file.Path file) {
                        return null;
                    }

                    @Override
                    public String readRefusal(java.nio.file.Path file) {
                        return file.endsWith("keys.txt") ? "Refused: left out." : null;
                    }
                });
                client.prompt(session, "read them").get(30, TimeUnit.SECONDS);
                String told = server.requests.get(2).toString();
                assertTrue(told.contains("Refused: left out."), told);
                assertFalse(told.contains("three four"), told);
                assertTrue(told.contains("one two"), "another file is read: " + told);
            } finally {
                com.editora.agent.AgentLimits.hold(session, null);
                client.dispose();
            }
        }
    }

    /** C9: a tool the session's limits refuse is not offered, and called anyway it changes nothing and asks nothing. */
    @Test
    void aToolTheSessionsLimitsRefuseIsNeitherOfferedNorRun() throws Exception {
        java.nio.file.Files.writeString(dir.resolve("a.txt"), "one two\n");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "c1", "edit_file", "{\"path\":\"a.txt\",\"old_text\":\"one\",\"new_text\":\"1\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Done.", 1, 1)));
            AcpClient client = start(toolConfig(server, new FakeBridge(), 40));
            String session = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            try {
                com.editora.agent.AgentLimits.hold(
                        session,
                        (tool, file) -> tool == com.editora.agent.AgentLimits.Tool.EDIT ? "Refused: not yet." : null);
                client.setMode(session, "ask").get(30, TimeUnit.SECONDS);
                host.answer = "allow_always";
                client.prompt(session, "change it").get(30, TimeUnit.SECONDS);
                List<String> offered = toolNames(server.requests.get(0));
                assertFalse(offered.contains("edit_file"), offered.toString());
                assertTrue(offered.contains("run_command"), offered.toString());
                assertTrue(offered.contains("breakpoints"), "marks lines, changes no file: " + offered);
                assertTrue(host.asked.isEmpty(), "nothing asked: " + host.asked);
                assertTrue(
                        server.requests.get(1).toString().contains("Refused: not yet."),
                        "the model is told: " + server.requests.get(1));
                assertEquals("one two\n", java.nio.file.Files.readString(dir.resolve("a.txt")));
            } finally {
                com.editora.agent.AgentLimits.hold(session, null);
                client.dispose();
            }
        }
    }

    @Test
    void inAskModeTheUserIsAskedAndAnAllowForTheChatIsRemembered() throws Exception {
        java.nio.file.Files.writeString(dir.resolve("a.txt"), "one two\n");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "c1", "edit_file", "{\"path\":\"a.txt\",\"old_text\":\"one\",\"new_text\":\"1\"}")))
                    .reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("c2", "write_file", "{\"path\":\"b.txt\",\"content\":\"b\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Done.", 1, 1)));
            AcpClient client = start(toolConfig(server, new FakeBridge(), 40));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.setMode(session, "ask").get(30, TimeUnit.SECONDS);
                host.answer = "allow_always";
                client.prompt(session, "change it").get(30, TimeUnit.SECONDS);
                assertEquals(
                        List.of("Edit a.txt [allow_once, allow_always, reject_once]"),
                        host.asked,
                        "asked once; 'for this chat' covers the second change");
                AcpJson.ToolCall asked = host.requests.get(0).toolCall();
                assertNotNull(asked);
                assertEquals(1, asked.diffs().size(), "the request shows the change it asks for");
                assertEquals(
                        List.of(
                                new com.editora.agent.DiffPreview.Line('@', "", 1),
                                new com.editora.agent.DiffPreview.Line('-', "one two", 1),
                                new com.editora.agent.DiffPreview.Line('+', "1 two", 1)),
                        asked.diffs().get(0).lines());
                assertEquals(2, host.writes.size());
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aDeclinedChangeIsNotWrittenAndTheModelIsTold() throws Exception {
        java.nio.file.Files.writeString(dir.resolve("a.txt"), "x\n");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "c1", "edit_file", "{\"path\":\"a.txt\",\"old_text\":\"x\",\"new_text\":\"y\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("OK, I won't.", 1, 1)));
            AcpClient client = start(toolConfig(server, new FakeBridge(), 40));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.setMode(session, "ask").get(30, TimeUnit.SECONDS);
                host.answer = "reject_once";
                client.prompt(session, "change it").get(30, TimeUnit.SECONDS);
                assertTrue(host.writes.isEmpty());
                String told =
                        messages(server.requests.get(1)).get(3).path("content").asText();
                assertTrue(told.startsWith("The user declined: Edit a.txt."), told);
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void planModeOffersNoEditToolsAndRefusesOne() throws Exception {
        java.nio.file.Files.writeString(dir.resolve("a.txt"), "x\n");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "c1", "edit_file", "{\"path\":\"a.txt\",\"old_text\":\"x\",\"new_text\":\"y\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Here is the plan.", 1, 1)));
            AcpClient client = start(toolConfig(server, new FakeBridge(), 40));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.setMode(session, "plan").get(30, TimeUnit.SECONDS);
                client.prompt(session, "plan it").get(30, TimeUnit.SECONDS);
                List<String> offered = toolNames(server.requests.get(0));
                assertFalse(offered.contains("edit_file"), offered.toString());
                assertTrue(offered.contains("outline"), offered.toString());
                assertTrue(host.writes.isEmpty(), "a call the model made anyway is refused");
            } finally {
                client.dispose();
            }
        }
    }

    /**
     * What the client wrote to {@code file}, found by file rather than by spelling: the path reaches the host spelled
     * from the session folder, which macOS (/var for /private/var) and Windows (RUNNER~1) spell otherwise than
     * toRealPath (Pure tests on both failed every attempt).
     */
    private @org.jspecify.annotations.Nullable String writtenTo(java.nio.file.Path file) throws java.io.IOException {
        java.nio.file.Path wanted = file.toRealPath();
        for (var e : host.writes.entrySet()) {
            java.nio.file.Path written = java.nio.file.Path.of(e.getKey());
            if (java.nio.file.Files.exists(written) && written.toRealPath().equals(wanted)) {
                return e.getValue();
            }
        }
        return null;
    }
}
