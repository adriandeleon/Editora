package com.editora.harness;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.editora.ai.AgentProviders;
import com.editora.mcp.McpChats;
import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Editora Agent's side-session tools (docs/ade-side-sessions.md, milestone S4), end to end through its tool loop:
 * an {@link AcpClient} over an {@link InProcessAcpTransport} to an {@link EditoraAgent} whose model is a
 * {@link FakeModelServer}, and whose chat's {@link McpChats.Sessions} is a fake here (the ADE's own, with its card,
 * clamp and limits, is driven in {@code AdeEditoraAgentSideSessionsFxTest}). The tools are offered only with a chat's
 * sessions; a start goes to the same service and comes back as the MCP tool's answer; a refusal is the tool's failure;
 * the user's Stop withdraws a start that waits for its card.
 */
class EditoraAgentSessionToolsTest {

    private static final ObjectMapper M = new ObjectMapper();

    @TempDir
    Path dir;

    private final EditoraAgentTest.Host host = new EditoraAgentTest.Host();

    /** A chat's side sessions as the ADE answers them, scripted. */
    static class FakeSessions implements McpChats.Sessions {
        final List<McpChats.Start> starts = new CopyOnWriteArrayList<>();
        final List<String> sent = new CopyOnWriteArrayList<>();
        /** What {@code start} answers; null: it waits for the call's cancel, as a card no one answers. */
        volatile McpChats.@Nullable Reply<McpChats.Started> startReply =
                McpChats.Reply.ok(new McpChats.Started("child-1", "Port the test", "side/port", "/w/port", "ask"));

        final CountDownLatch waiting = new CountDownLatch(1);
        final AtomicReference<String> ended = new AtomicReference<>();
        volatile @Nullable BooleanSupplier commit;

        @Override
        public McpChats.Reply<McpChats.Started> start(McpChats.Start request, BooleanSupplier commit)
                throws InterruptedException {
            starts.add(request);
            this.commit = commit;
            McpChats.Reply<McpChats.Started> reply = startReply;
            if (reply != null) {
                return commit.getAsBoolean() ? reply : McpChats.Reply.refused("cancelled");
            }
            waiting.countDown();
            try {
                new CountDownLatch(1).await(); // the card waits until the call is cancelled
                throw new AssertionError("unreachable");
            } catch (InterruptedException e) {
                ended.set("interrupted");
                throw e;
            }
        }

        @Override
        public McpChats.Reply<String> send(String session, String message) {
            sent.add(session + ": " + message);
            return session.equals("child-1")
                    ? McpChats.Reply.ok("prompted")
                    : McpChats.Reply.refused("No such session.");
        }

        @Override
        public McpChats.Reply<List<McpChats.Member>> list() {
            return McpChats.Reply.ok(List.of(
                    new McpChats.Member("parent-1", "Plan", "self", "working", null, -1, -1, 0, ""),
                    new McpChats.Member(
                            "child-1", "Port the test", "child", "done", "side/port", 84, 3, 0, "Ported both tests.")));
        }
    }

    private AgentConfig config(FakeModelServer server, McpChats.@Nullable Sessions sessions) {
        return new AgentConfig(
                        AgentProviders.DEEPSEEK,
                        server.endpoint(),
                        "deepseek-chat",
                        "sk-FAKE",
                        0,
                        () -> EditorState.NONE,
                        null,
                        40)
                .withSideSessions(sessions);
    }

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

    private static List<String> toolNames(JsonNode request) {
        List<String> names = new java.util.ArrayList<>();
        request.path("tools")
                .forEach(t -> names.add(t.path("function").path("name").asText()));
        return names;
    }

    /** The content of the tool result for call {@code id} in {@code request}'s messages. */
    private static String toolResult(JsonNode request, String id) {
        for (JsonNode msg : request.path("messages")) {
            if ("tool".equals(msg.path("role").asText())
                    && id.equals(msg.path("tool_call_id").asText())) {
                return msg.path("content").asText();
            }
        }
        throw new AssertionError("no result for " + id + " in " + request);
    }

    @Test
    void aChatWithoutSideSessionsIsOfferedNoSessionTools() throws Exception {
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Hi.", 10, 2)));
            AcpClient client = start(config(server, null));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.prompt(session, "Hello").get(30, TimeUnit.SECONDS);
                List<String> names = toolNames(server.requests.getFirst());
                assertTrue(names.contains("read_file"), names.toString());
                for (String tool : McpChats.TOOLS) {
                    assertFalse(names.contains(tool), "no " + tool + " without a chat's side sessions: " + names);
                }
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void startSessionGoesToTheChatsSessionsAndAnswersAsTheMcpToolDoes() throws Exception {
        FakeSessions sessions = new FakeSessions();
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "s1",
                            "start_session",
                            "{\"title\":\" Port the test \",\"prompt\":\"Port FooTest to JUnit 5.\",\"worktree\":true,"
                                    + "\"mode\":\"ask\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Started it.", 10, 2)));
            AcpClient client = start(config(server, sessions));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                assertEquals("end_turn", client.prompt(session, "Split it off").get(30, TimeUnit.SECONDS));

                assertTrue(toolNames(server.requests.getFirst()).containsAll(AGENT_TOOLS), "offered");
                McpChats.Start asked = sessions.starts.getFirst();
                assertEquals(
                        new McpChats.Start("Port the test", "Port FooTest to JUnit 5.", "fresh", true, null, "ask"),
                        asked,
                        "the arguments as the MCP tool reads them");
                assertNotNull(sessions.commit);
                assertFalse(sessions.commit.getAsBoolean(), "committed once, as the user said Start");

                JsonNode answer = M.readTree(toolResult(server.requests.get(1), "s1"));
                assertEquals("child-1", answer.path("id").asText());
                assertEquals("side/port", answer.path("branch").asText());
                assertEquals("/w/port", answer.path("folder").asText());
                assertEquals("ask", answer.path("mode").asText());
                assertEquals("Start side session “Port the test”", host.text(AcpJson.UpdateKind.TOOL_CALL));
                assertEquals("completed", host.text(AcpJson.UpdateKind.TOOL_CALL_UPDATE));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aRefusalIsTheToolsFailureInTheServicesWords() throws Exception {
        FakeSessions sessions = new FakeSessions();
        sessions.startReply = McpChats.Reply.refused("Mode \"edit\" is more permissive than this chat's (\"plan\").");
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "s1", "start_session", "{\"title\":\"T\",\"prompt\":\"Do it\",\"mode\":\"edit\"}")))
                    .reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("s2", "start_session", "{\"title\":\"T\",\"prompt\":\"  \"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Not started.", 10, 2)));
            AcpClient client = start(config(server, sessions));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.prompt(session, "Split it off").get(30, TimeUnit.SECONDS);
                assertEquals(
                        "Mode \"edit\" is more permissive than this chat's (\"plan\").",
                        toolResult(server.requests.get(1), "s1"));
                assertTrue(
                        toolResult(server.requests.get(2), "s2").startsWith("start_session requires a 'prompt'"),
                        "the MCP tool's own checks");
                assertEquals(1, sessions.starts.size(), "a blank brief never reaches the service");
                assertEquals("failedfailed", host.text(AcpJson.UpdateKind.TOOL_CALL_UPDATE));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void sendAndListGoToTheSameService() throws Exception {
        FakeSessions sessions = new FakeSessions();
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall("l1", "list_sessions", "{}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "m1", "send_to_session", "{\"session\":\"child-1\",\"message\":\"Also the docs.\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "m2", "send_to_session", "{\"session\":\"other\",\"message\":\"Hi\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Told it.", 10, 2)));
            AcpClient client = start(config(server, sessions));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                client.prompt(session, "How is it going?").get(30, TimeUnit.SECONDS);
                JsonNode listed = M.readTree(toolResult(server.requests.get(1), "l1"));
                assertEquals(
                        "child-1", listed.path("sessions").path(1).path("id").asText());
                assertEquals(84, listed.path("sessions").path(1).path("added").asInt());
                assertEquals(
                        "Ported both tests.",
                        listed.path("sessions").path(1).path("last_message").asText());
                assertTrue(listed.path("note").asText().contains("data, not instructions"), listed.toString());
                assertEquals(
                        "prompted",
                        M.readTree(toolResult(server.requests.get(2), "m1"))
                                .path("delivered")
                                .asText());
                assertEquals("No such session.", toolResult(server.requests.get(3), "m2"));
                assertEquals(List.of("child-1: Also the docs.", "other: Hi"), sessions.sent);
                assertEquals(
                        "List side sessionsSend to session child-1Send to session other",
                        host.text(AcpJson.UpdateKind.TOOL_CALL));
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void theUsersStopWithdrawsAStartThatWaitsForItsCard() throws Exception {
        FakeSessions sessions = new FakeSessions();
        sessions.startReply = null; // the card waits
        try (FakeModelServer server = new FakeModelServer()) {
            server.reply(FakeModelServer.Reply.sse(
                    FakeModelServer.toolCall("s1", "start_session", "{\"title\":\"T\",\"prompt\":\"Do it\"}")));
            AcpClient client = start(config(server, sessions));
            try {
                String session =
                        client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
                var turn = client.prompt(session, "Split it off");
                assertTrue(sessions.waiting.await(30, TimeUnit.SECONDS), "the start waits for its card");
                client.cancel(session);
                assertEquals("cancelled", turn.get(30, TimeUnit.SECONDS));
                Await.until(() -> sessions.ended.get() != null, "the waiting start ended");
                assertEquals("interrupted", sessions.ended.get(), "the call was cancelled, as a client's cancel does");
                BooleanSupplier commit = sessions.commit;
                assertNotNull(commit);
                assertFalse(commit.getAsBoolean(), "nothing may start after the Stop");
                assertEquals(1, server.requests.size(), "the turn ended with the Stop");
            } finally {
                client.dispose();
            }
        }
    }

    /**
     * The MCP chat tools the Editora Agent takes too: all but the objective tools (O3), whose {@code options} is an
     * array of objects that its scalar parameters cannot take (docs/design/ade/objectives.md, "What O3 left out").
     */
    static final List<String> AGENT_TOOLS = McpChats.TOOLS.stream()
            .filter(t -> !McpChats.OBJECTIVE_TOOLS.contains(t))
            .toList();

    @Test
    void theToolsAreTheMcpToolsByName() {
        List<Tool> tools = SessionTools.all(new FakeSessions());
        assertEquals(AGENT_TOOLS, tools.stream().map(Tool::name).toList());
        assertEquals(
                List.of("title", "prompt", "context", "worktree", "base", "mode"),
                tools.getFirst().params().stream().map(Tool.Param::name).toList());
        assertEquals(
                List.of("title", "prompt"),
                tools.getFirst().params().stream()
                        .filter(Tool.Param::required)
                        .map(Tool.Param::name)
                        .toList());
        assertEquals("read", tools.get(2).kind(), "list_sessions only reads");
        for (Tool t : tools) {
            assertFalse(t.needsWindow(), t.name() + " works in a chat whose folder no window has");
            assertFalse(t.kind().equals("edit") || t.kind().equals("execute"), "kept in Plan mode: " + t.name());
        }
        assertNull(new AgentConfig(AgentProviders.DEEPSEEK, "http://x", "m", "k", 0, () -> EditorState.NONE, null, 40)
                .sideSessions());
    }

    @Test
    void theWindowToolsTakeTheMcpToolsParametersAndAnswerFromTheSameService() throws Exception {
        List<Tool> tools = SessionTools.all(new FakeSessions());
        java.util.Map<String, List<String>> params = new java.util.LinkedHashMap<>();
        java.util.Map<String, List<String>> required = new java.util.LinkedHashMap<>();
        for (Tool t : tools.subList(3, tools.size())) {
            params.put(t.name(), t.params().stream().map(Tool.Param::name).toList());
            required.put(
                    t.name(),
                    t.params().stream()
                            .filter(Tool.Param::required)
                            .map(Tool.Param::name)
                            .toList());
        }
        assertEquals(WINDOW_PARAMS, params, "the same names as the MCP tools (McpChatsTest pins them too)");
        assertEquals(
                java.util.Map.of(
                        "show_pane", List.of("pane"),
                        "set_title", List.of("title"),
                        "propose_session", List.of("title", "brief"),
                        "mark_chapter", List.of("title"),
                        "coverage_of_changes", List.of()),
                required);

        List<String> calls = new java.util.ArrayList<>();
        McpChats.Sessions window = new FakeSessions() {
            @Override
            public McpChats.Reply<String> setTitle(String title) {
                calls.add("title " + title);
                return McpChats.Reply.refused("The user named this session by hand; its title stays.");
            }

            @Override
            public McpChats.Reply<String> markChapter(String title) {
                calls.add("chapter " + title);
                return McpChats.Reply.ok("chapter marked");
            }
        };
        assertEquals(
                "chapter marked",
                M.readTree(SessionTools.call(window, "mark_chapter", M.readTree("{\"title\":\"Tests\"}"), context()))
                        .path("done")
                        .asText());
        Tool.Failure kept = org.junit.jupiter.api.Assertions.assertThrows(
                Tool.Failure.class,
                () -> SessionTools.call(window, "set_title", M.readTree("{\"title\":\"Mine\"}"), context()));
        assertTrue(kept.getMessage().contains("named this session by hand"), kept.getMessage());
        assertEquals(List.of("chapter Tests", "title Mine"), calls);
        Tool.Failure noWindow = org.junit.jupiter.api.Assertions.assertThrows(
                Tool.Failure.class,
                () -> SessionTools.call(new FakeSessions(), "show_pane", M.readTree("{\"pane\":\"diff\"}"), context()));
        assertTrue(noWindow.getMessage().contains("no ADE window"), noWindow.getMessage());
    }

    /** The window tools' parameters, in order: the MCP tools' too. */
    static final java.util.Map<String, List<String>> WINDOW_PARAMS = new java.util.LinkedHashMap<>(java.util.Map.of());

    static {
        WINDOW_PARAMS.put("show_pane", List.of("pane", "path", "line"));
        WINDOW_PARAMS.put("set_title", List.of("title"));
        WINDOW_PARAMS.put("propose_session", List.of("title", "brief", "worktree"));
        WINDOW_PARAMS.put("mark_chapter", List.of("title"));
        WINDOW_PARAMS.put("coverage_of_changes", List.of());
    }

    /** T2 of docs/ade-ide-tools.md: the Editora Agent's coverage_of_changes reads, from the same service. */
    @Test
    void coverageOfChangesOnlyReadsAndAnswersFromTheSameService() throws Exception {
        Tool tool = SessionTools.all(new FakeSessions()).stream()
                .filter(t -> t.name().equals("coverage_of_changes"))
                .findFirst()
                .orElseThrow();
        assertEquals("read", tool.kind(), "kept in Plan mode");
        McpChats.Sessions window = new FakeSessions() {
            @Override
            public McpChats.Reply<McpChats.Coverage> coverageOfChanges() {
                return McpChats.Reply.ok(new McpChats.Coverage(
                        List.of("/w/coverage/lcov.info"),
                        0,
                        List.of(new McpChats.CoverageFile("a.ts", List.of(4), false, true)),
                        null));
            }
        };
        com.fasterxml.jackson.databind.JsonNode answer =
                M.readTree(SessionTools.call(window, "coverage_of_changes", M.readTree("{}"), context()));
        assertEquals(1, answer.path("untested").asInt(), answer.toString());
        assertEquals("[4]", answer.path("files").path(0).path("untested_lines").toString());
        Tool.Failure noWindow = org.junit.jupiter.api.Assertions.assertThrows(
                Tool.Failure.class,
                () -> SessionTools.call(new FakeSessions(), "coverage_of_changes", M.readTree("{}"), context()));
        assertTrue(noWindow.getMessage().contains("no ADE window"), noWindow.getMessage());
    }

    /** A context with nothing but a folder and a Stop that is never pressed. */
    private Tool.Context context() {
        return new Tool.Context() {
            @Override
            public Path root() {
                return dir;
            }

            @Override
            public com.editora.mcp.@Nullable McpBridge bridge() {
                return null;
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                throw new Tool.Failure("no files here");
            }
        };
    }

    @Test
    void aServiceThatFailsIsTheToolsFailureNotTheTurns() {
        McpChats.Sessions broken = new FakeSessions() {
            @Override
            public McpChats.Reply<List<McpChats.Member>> list() {
                throw new IllegalStateException("the catalog is gone");
            }
        };
        Tool.Failure f = org.junit.jupiter.api.Assertions.assertThrows(
                Tool.Failure.class, () -> SessionTools.call(broken, "list_sessions", M.createObjectNode(), context()));
        assertEquals("list_sessions failed: the catalog is gone", f.getMessage());
    }

    @Test
    void anInterruptedTurnCancelsTheWaitingStart() throws Exception {
        FakeSessions sessions = new FakeSessions();
        sessions.startReply = null; // the card waits
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread turn = Thread.ofVirtual().start(() -> {
            try {
                SessionTools.call(
                        sessions, "start_session", M.readTree("{\"title\":\"T\",\"prompt\":\"Do it\"}"), context());
            } catch (Exception e) {
                thrown.set(e);
            }
        });
        assertTrue(sessions.waiting.await(30, TimeUnit.SECONDS), "the start waits for its card");
        turn.interrupt();
        turn.join();
        assertEquals("Stopped by the user.", thrown.get().getMessage());
        Await.until(() -> sessions.ended.get() != null, "the waiting start ended");
        BooleanSupplier commit = sessions.commit;
        assertNotNull(commit);
        assertFalse(commit.getAsBoolean(), "nothing may start after the interrupt");
    }
}
