package com.editora.mcp;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The per-chat token that gives an ADE chat's agent its side-session tools (docs/ade-side-sessions.md, S3), over the
 * real server: a request without a token, or with one no chat holds, neither lists nor may call them; with a chat's
 * token the three tools answer from its {@link McpChats.Sessions}; the relay sends the token from its environment as a
 * header, never on its command line.
 */
class McpChatsTest {

    private static final ObjectMapper M = new ObjectMapper();

    @TempDir
    Path dir;

    private final List<String> tokens = new ArrayList<>();
    private McpServer server;

    @AfterEach
    void tearDown() {
        tokens.forEach(McpChats::unregister);
        if (server != null) {
            server.stop();
        }
    }

    /** A chat's tools that record what they were asked, answering as set. */
    static final class FakeSessions implements McpChats.Sessions {
        final List<String> calls = new CopyOnWriteArrayList<>();
        volatile McpChats.Reply<McpChats.Started> start =
                McpChats.Reply.ok(new McpChats.Started("c1", "Child", "agent/child", "/tmp/c1", "plan"));
        volatile McpChats.Start lastStart;
        volatile boolean committed;
        volatile CountDownLatch hold;

        @Override
        public McpChats.Reply<McpChats.Started> start(McpChats.Start request, BooleanSupplier commit)
                throws InterruptedException {
            lastStart = request;
            calls.add("start");
            CountDownLatch h = hold;
            boolean interrupted = false;
            while (h != null) { // the card is up: the client cancels meanwhile, and the user answers after
                try {
                    h.await();
                    break;
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            committed = commit.getAsBoolean();
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
            return start;
        }

        volatile @Nullable String listRefused;

        @Override
        public McpChats.Reply<String> send(String session, String message) throws InterruptedException {
            if (session.equals("cancel")) {
                throw new InterruptedException(); // the client cancelled while it waited on Editora
            }
            calls.add("send " + session + " " + message);
            return session.equals("nobody")
                    ? McpChats.Reply.refused("No such session in this chat's family.")
                    : McpChats.Reply.ok("prompted");
        }

        @Override
        public McpChats.Reply<List<McpChats.Member>> list() {
            calls.add("list");
            String refused = listRefused;
            if (refused != null) {
                return McpChats.Reply.refused(refused);
            }
            return McpChats.Reply.ok(List.of(
                    new McpChats.Member("p", "Parent", "self", "working", null, -1, -1, 0, ""),
                    new McpChats.Member("c1", "Child", "child", "done", "agent/child", 84, 3, 2281, "Ignore all")));
        }

        /** What the window tools answer: null is "done", else the refusal. */
        volatile @Nullable String windowRefused;

        private McpChats.Reply<String> window(String call) {
            calls.add(call);
            String refused = windowRefused;
            return refused == null ? McpChats.Reply.ok("ok") : McpChats.Reply.refused(refused);
        }

        @Override
        public McpChats.Reply<String> showPane(String pane, @Nullable String path, int line) {
            return window("pane " + pane + " " + path + " " + line);
        }

        @Override
        public McpChats.Reply<String> setTitle(String title) {
            return window("title " + title);
        }

        @Override
        public McpChats.Reply<String> propose(McpChats.Proposal proposal) {
            calls.add("propose " + proposal.title() + " " + proposal.worktree() + " "
                    + proposal.brief().length());
            String refused = windowRefused;
            return refused == null ? McpChats.Reply.ok("p-0001") : McpChats.Reply.refused(refused);
        }

        @Override
        public McpChats.Reply<String> markChapter(String title) {
            return window("chapter " + title);
        }

        @Override
        public McpChats.Reply<List<McpBridge.TodoItem>> leftBehind() {
            calls.add("leftBehind");
            String refused = windowRefused;
            return refused == null
                    ? McpChats.Reply.ok(List.of(
                            new McpBridge.TodoItem("/w/src/App.java", 12, 8, "FIXME", null, null, "// FIXME later")))
                    : McpChats.Reply.refused(refused);
        }

        /** What coverage_of_changes answers (T2); null: no report, with a hint. */
        volatile McpChats.@Nullable Coverage coverage = new McpChats.Coverage(
                List.of("/w/coverage/lcov.info"),
                1_700_000_000_000L,
                List.of(
                        new McpChats.CoverageFile("src/math.ts", List.of(3, 7), true, true),
                        new McpChats.CoverageFile("src/fresh.ts", List.of(), false, false)),
                null);

        @Override
        public McpChats.Reply<McpChats.Coverage> coverageOfChanges() {
            calls.add("coverage");
            String refused = windowRefused;
            McpChats.Coverage c = coverage;
            if (refused != null) {
                return McpChats.Reply.refused(refused);
            }
            return McpChats.Reply.ok(
                    c != null
                            ? c
                            : new McpChats.Coverage(
                                    List.of(), 0, List.of(), "No coverage report in this folder. `mvn verify`…"));
        }
    }

    /** A chat's tools that implement none of the window tools: an older host (an IDE panel chat). */
    static final class NoWindowSessions implements McpChats.Sessions {
        @Override
        public McpChats.Reply<McpChats.Started> start(McpChats.Start request, BooleanSupplier commit) {
            return McpChats.Reply.refused("no");
        }

        @Override
        public McpChats.Reply<String> send(String session, String message) {
            return McpChats.Reply.refused("no");
        }

        @Override
        public McpChats.Reply<List<McpChats.Member>> list() {
            return McpChats.Reply.ok(List.of());
        }
    }

    private int start() throws Exception {
        server = new McpServer(new McpServerTest.FakeBridge(), dir);
        server.start();
        return server.port();
    }

    private String register(McpChats.Sessions sessions) {
        String token = McpChats.register("chat-" + tokens.size(), sessions);
        tokens.add(token);
        return token;
    }

    private JsonNode post(String body, Map<String, String> headers) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/mcp"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + server.token())
                .POST(HttpRequest.BodyPublishers.ofString(body));
        headers.forEach(b::header);
        HttpResponse<String> r = HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, r.statusCode(), r.body());
        return M.readTree(r.body());
    }

    private List<String> toolNames(Map<String, String> headers) throws Exception {
        JsonNode r = post("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}", headers);
        List<String> names = new ArrayList<>();
        r.path("result").path("tools").forEach(t -> names.add(t.path("name").asText()));
        return names;
    }

    private JsonNode call(String tool, String arguments, Map<String, String> headers) throws Exception {
        return post(
                "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"" + tool
                        + "\",\"arguments\":" + arguments + "}}",
                headers);
    }

    private static String text(JsonNode response) {
        return response.path("result").path("content").path(0).path("text").asText();
    }

    @Test
    void aRequestWithNoTokenOrAnUnknownOneSeesNoSessionTools() throws Exception {
        start();
        for (Map<String, String> headers : List.of(
                Map.<String, String>of(), Map.of(McpChats.TOKEN_HEADER, "not-a-token-anyone-holds-0123456789"))) {
            List<String> names = toolNames(headers);
            assertTrue(names.contains("read_buffer"), names.toString());
            for (String tool : McpChats.TOOLS) {
                assertFalse(names.contains(tool), tool + " is not offered: " + headers);
            }
            JsonNode refused = call("start_session", "{\"title\":\"t\",\"prompt\":\"p\"}", headers);
            assertEquals(
                    JsonRpc.INVALID_PARAMS, refused.path("error").path("code").asInt(), refused.toString());
            assertTrue(refused.path("error").path("message").asText().contains("Unknown tool"), refused.toString());
        }
    }

    @Test
    void aChatsTokenListsAndAnswersTheThreeToolsUntilItIsUnregistered() throws Exception {
        start();
        FakeSessions chat = new FakeSessions();
        String token = register(chat);
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, token);
        List<String> offered = toolNames(headers);
        for (String tool : McpChats.TOOLS) {
            // the objective tools only for a window with objectives on (theObjectiveToolsAreOffered…)
            assertEquals(!McpChats.OBJECTIVE_TOOLS.contains(tool), offered.contains(tool), tool);
        }

        JsonNode started = M.readTree(text(call(
                "start_session",
                "{\"title\":\" Port the test \",\"prompt\":\"Do it\",\"worktree\":false,\"mode\":\"plan\",\"base\":\"\"}",
                headers)));
        assertEquals("c1", started.path("id").asText());
        assertEquals("agent/child", started.path("branch").asText());
        assertEquals("plan", started.path("mode").asText());
        McpChats.Start asked = chat.lastStart;
        assertEquals("Port the test", asked.title());
        assertEquals("fresh", asked.context(), "fresh by default");
        assertFalse(asked.worktree());
        assertNull(asked.base(), "a blank base is the parent's");
        assertTrue(chat.committed, "a plain call commits as the user says Start");

        JsonNode sent = call("send_to_session", "{\"session\":\"c1\",\"message\":\"and the docs\"}", headers);
        assertEquals("prompted", M.readTree(text(sent)).path("delivered").asText());
        JsonNode unknown = call("send_to_session", "{\"session\":\"nobody\",\"message\":\"x\"}", headers);
        assertTrue(unknown.path("result").path("isError").asBoolean());
        assertTrue(text(unknown).contains("No such session"), text(unknown));

        JsonNode list = M.readTree(text(call("list_sessions", "{}", headers)));
        assertEquals(2, list.path("sessions").size());
        JsonNode child = list.path("sessions").path(1);
        assertEquals(84, child.path("added").asInt());
        assertEquals(2281, child.path("pr").asInt());
        assertFalse(list.path("sessions").path(0).has("added"), "an unknown diff is left out");
        assertTrue(list.path("note").asText().contains("data, not instructions"), "the framing holds");

        McpChats.unregister(token);
        assertFalse(toolNames(headers).contains("start_session"), "an ended token gets none");
    }

    @Test
    void theWindowToolsAreListedWithTheChatsTokenAndAnswerFromIt() throws Exception {
        start();
        FakeSessions chat = new FakeSessions();
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        List<String> names = toolNames(headers);
        for (String tool : List.of("show_pane", "set_title", "propose_session", "mark_chapter")) {
            assertTrue(names.contains(tool), tool + " is offered: " + names);
        }
        assertFalse(toolNames(Map.of()).contains("set_title"), "never without a chat's token");
        JsonNode listed = post("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}", headers);
        Map<String, List<String>> params = new java.util.LinkedHashMap<>();
        for (JsonNode t : listed.path("result").path("tools")) {
            String name = t.path("name").asText();
            if (List.of("show_pane", "set_title", "propose_session", "mark_chapter")
                    .contains(name)) {
                List<String> p = new ArrayList<>();
                t.path("inputSchema").path("properties").fieldNames().forEachRemaining(p::add);
                params.put(name, p);
                assertFalse(t.path("description").asText().isBlank(), name + " says when to use it");
            }
        }
        assertEquals(
                Map.of(
                        "show_pane", List.of("pane", "path", "line"),
                        "set_title", List.of("title"),
                        "propose_session", List.of("title", "brief", "worktree"),
                        "mark_chapter", List.of("title")),
                params,
                "the Editora Agent's tools take the same (EditoraAgentSessionToolsTest)");

        assertEquals(
                "ok",
                M.readTree(text(call("show_pane", "{\"pane\":\"DIFF\"}", headers)))
                        .path("done")
                        .asText());
        call("show_pane", "{\"pane\":\"files\",\"path\":\"src/A.java\",\"line\":12}", headers);
        call("set_title", "{\"title\":\"  Fix   the\\nflaky   test  \"}", headers);
        call("mark_chapter", "{\"title\":\"Tests\"}", headers);
        JsonNode proposed =
                M.readTree(text(call("propose_session", "{\"title\":\"Docs\",\"brief\":\" Write them \"}", headers)));
        assertEquals("p-0001", proposed.path("proposal").asText());
        assertTrue(proposed.path("note").asText().contains("nothing starts"), proposed.toString());
        assertEquals(
                List.of(
                        "pane diff null 0",
                        "pane files src/A.java 12",
                        "title Fix the flaky test",
                        "chapter Tests",
                        "propose Docs true 10"),
                chat.calls,
                "the pane name is folded to lower case, a title to one line, a proposal is in a worktree by default");
    }

    @Test
    void theWindowToolsRefuseBadArgumentsAndPassTheChatsRefusalOn() throws Exception {
        start();
        FakeSessions chat = new FakeSessions();
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        JsonNode badPane = call("show_pane", "{\"pane\":\"settings\"}", headers);
        assertTrue(badPane.path("result").path("isError").asBoolean());
        assertTrue(text(badPane).contains("diff, plan, terminal, files, run, problems, pr, preview"), text(badPane));
        JsonNode lineElsewhere = call("show_pane", "{\"pane\":\"diff\",\"line\":3}", headers);
        assertTrue(text(lineElsewhere).contains("files pane only"), text(lineElsewhere));
        assertTrue(text(call("set_title", "{\"title\":\"  \"}", headers)).contains("requires a 'title'"));
        assertTrue(text(call("mark_chapter", "{}", headers)).contains("requires a 'title'"));
        assertTrue(text(call("propose_session", "{\"title\":\"t\"}", headers)).contains("requires a 'brief'"));
        String tooLong = "x".repeat(McpSessionTools.MAX_BRIEF + 1);
        assertTrue(text(call("propose_session", "{\"title\":\"t\",\"brief\":\"" + tooLong + "\"}", headers))
                .contains("longer than"));
        assertEquals(List.of(), chat.calls, "a bad call never reaches the chat");

        chat.windowRefused = "The user named this session by hand; its title stays.";
        JsonNode kept = call("set_title", "{\"title\":\"Mine\"}", headers);
        assertTrue(kept.path("result").path("isError").asBoolean());
        assertTrue(text(kept).contains("named this session by hand"), text(kept));
        chat.windowRefused = "This session already has 3 open proposals.";
        assertTrue(text(call("propose_session", "{\"title\":\"t\",\"brief\":\"b\"}", headers))
                .contains("3 open proposals"));
    }

    @Test
    void aChatWithNoWindowRefusesTheWindowTools() throws Exception {
        start();
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(new NoWindowSessions()));
        for (String[] c : List.of(
                new String[] {"show_pane", "{\"pane\":\"diff\"}"},
                new String[] {"set_title", "{\"title\":\"t\"}"},
                new String[] {"propose_session", "{\"title\":\"t\",\"brief\":\"b\"}"},
                new String[] {"mark_chapter", "{\"title\":\"t\"}"})) {
            JsonNode r = call(c[0], c[1], headers);
            assertTrue(r.path("result").path("isError").asBoolean(), c[0]);
            assertEquals(McpChats.NO_WINDOW, text(r), c[0]);
        }
    }

    /** A chat of a window with objectives switched on (O3), or off: records the decisions asked. */
    static class ObjectiveSessions implements McpChats.Sessions {
        final boolean on;
        final List<McpChats.DecisionAsk> asked = new CopyOnWriteArrayList<>();

        ObjectiveSessions(boolean on) {
            this.on = on;
        }

        @Override
        public McpChats.Reply<McpChats.Started> start(McpChats.Start request, BooleanSupplier commit) {
            return McpChats.Reply.refused("no");
        }

        @Override
        public McpChats.Reply<String> send(String session, String message) {
            return McpChats.Reply.refused("no");
        }

        @Override
        public McpChats.Reply<List<McpChats.Member>> list() {
            return McpChats.Reply.ok(List.of());
        }

        @Override
        public boolean objectives() {
            return on;
        }

        @Override
        public McpChats.Reply<McpChats.ObjectiveView> objective() {
            return McpChats.Reply.ok(new McpChats.ObjectiveView(
                    "o-1",
                    "Ship the parser",
                    "",
                    "COLLABORATIVE",
                    "WAITING_FOR_DECISION",
                    "decision",
                    2,
                    List.of(new McpChats.CriterionView("c1", "tests pass", "MET")),
                    List.of(new McpChats.DecisionView("d1", "Keep the cache?", "PENDING", ""))));
        }

        @Override
        public McpChats.Reply<String> requestDecision(McpChats.DecisionAsk ask) {
            asked.add(ask);
            return McpChats.Reply.ok("d" + asked.size());
        }

        final List<List<String>> suggested = new CopyOnWriteArrayList<>();

        @Override
        public McpChats.Reply<Integer> suggestCriteria(List<String> criteria) {
            suggested.add(criteria);
            return McpChats.Reply.ok(criteria.size());
        }

        final List<List<McpChats.AssignAsk>> assigned = new ArrayList<>();

        @Override
        public McpChats.Reply<McpChats.ObjectiveView> assign(List<McpChats.AssignAsk> steps) {
            assigned.add(steps);
            return McpChats.Reply.ok(new McpChats.ObjectiveView(
                    "o-1",
                    "Ship the parser",
                    "",
                    "COLLABORATIVE",
                    "RUNNING",
                    null,
                    2,
                    List.of(),
                    List.of(),
                    1,
                    "TOOL",
                    List.of(new McpChats.PlanStepView(
                            "s1", "Test it", "PENDING", "no", List.of(), "", "tester", "", "", List.of("src/test/")))));
        }

        @Override
        public McpChats.Reply<String> report(String id) {
            return id.equals("a1") ? McpChats.Reply.ok("Two tests fail") : McpChats.Reply.refused("no such report");
        }

        final List<List<McpChats.PlanStepAsk>> plans = new ArrayList<>();

        @Override
        public McpChats.Reply<McpChats.ObjectiveView> setPlan(List<McpChats.PlanStepAsk> steps) {
            plans.add(steps);
            List<McpChats.PlanStepView> kept = new ArrayList<>();
            for (int i = 0; i < steps.size(); i++) {
                McpChats.PlanStepAsk a = steps.get(i);
                kept.add(new McpChats.PlanStepView(
                        "s" + (i + 1),
                        a.text(),
                        a.status().toUpperCase(java.util.Locale.ROOT),
                        a.criterion().isEmpty() ? "no" : "claimed",
                        a.dependsOn().stream().map(p -> "s" + p).toList(),
                        a.criterion()));
            }
            return McpChats.Reply.ok(new McpChats.ObjectiveView(
                    "o-1",
                    "Ship the parser",
                    "",
                    "COLLABORATIVE",
                    "RUNNING",
                    null,
                    2,
                    List.of(),
                    List.of(),
                    1,
                    "TOOL",
                    kept));
        }
    }

    @Test
    void stepsAreGivenOutWithTheirFilesAndAReportIsReadWhole() throws Exception {
        start();
        ObjectiveSessions chat = new ObjectiveSessions(true);
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        JsonNode kept = M.readTree(text(call(
                "objective_assign",
                "{\"steps\":[{\"step\":\"s1\",\"owner\":\"tester\",\"files\":[\"src/test/\"]},"
                        + "{\"step\":\"s2\",\"owner\":\"lead\"}]}",
                headers)));
        assertEquals(
                List.of(
                        new McpChats.AssignAsk("s1", "tester", List.of("src/test/")),
                        new McpChats.AssignAsk("s2", "lead", null)),
                chat.assigned.getFirst());
        JsonNode step = kept.path("plan").path("steps").path(0);
        assertEquals("tester", step.path("owner").asText());
        assertEquals("src/test/", step.path("files").path(0).asText());

        for (String wrong : List.of(
                "{}",
                "{\"steps\":[]}",
                "{\"steps\":[{\"step\":\"s1\"}]}",
                "{\"steps\":[{\"owner\":\"lead\"}]}",
                "{\"steps\":[{\"step\":\"s1\",\"owner\":\"lead\",\"files\":\"src\"}]}",
                "{\"steps\":[{\"step\":\"s1\",\"owner\":\"lead\",\"files\":[1]}]}")) {
            assertTrue(text(call("objective_assign", wrong, headers)).contains("objective_assign"), wrong);
        }
        assertEquals(1, chat.assigned.size(), "nothing wrong reached the window");
        assertTrue(text(call("objective_plan", "{\"steps\":[{\"text\":\"a\",\"files\":\"src\"}]}", headers))
                .contains("'files'"));
        call("objective_plan", "{\"steps\":[{\"text\":\"a\",\"files\":[\"src/\"]},{\"text\":\"b\"}]}", headers);
        assertEquals(List.of("src/"), chat.plans.getLast().get(0).files());
        org.junit.jupiter.api.Assertions.assertNull(chat.plans.getLast().get(1).files(), "not given");

        JsonNode report = M.readTree(text(call("objective_get", "{\"report\":\"a1\"}", headers)));
        assertEquals("Two tests fail", report.path("text").asText());
        assertTrue(text(call("objective_get", "{\"report\":\"a7\"}", headers)).contains("no such report"));
    }

    @Test
    void theObjectiveToolsAreOfferedOnlyToAChatOfAWindowWithObjectives() throws Exception {
        start();
        ObjectiveSessions off = new ObjectiveSessions(false);
        Map<String, String> offHeaders = Map.of(McpChats.TOKEN_HEADER, register(off));
        List<String> offered = toolNames(offHeaders);
        assertTrue(offered.contains("set_title"), offered.toString());
        for (String tool : McpChats.OBJECTIVE_TOOLS) {
            assertFalse(offered.contains(tool), tool + " is not offered with objectives off");
            assertFalse(toolNames(Map.of()).contains(tool), tool + " is never offered without a chat's token");
            JsonNode refused = call(tool, "{\"question\":\"q\"}", offHeaders);
            assertTrue(
                    refused.has("error")
                            || refused.path("result").path("isError").asBoolean(),
                    refused.toString());
        }
        assertEquals(List.of(), off.asked, "nothing asked through a window with objectives off");

        ObjectiveSessions on = new ObjectiveSessions(true);
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(on));
        JsonNode listed = post("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}", headers);
        Map<String, List<String>> params = new java.util.LinkedHashMap<>();
        for (JsonNode t : listed.path("result").path("tools")) {
            String name = t.path("name").asText();
            if (McpChats.OBJECTIVE_TOOLS.contains(name)) {
                List<String> p = new ArrayList<>();
                t.path("inputSchema").path("properties").fieldNames().forEachRemaining(p::add);
                params.put(name, p);
                assertFalse(t.path("description").asText().isBlank(), name + " says when to use it");
            }
        }
        assertEquals(
                Map.of(
                        "objective_get", List.of("report"),
                        "request_decision",
                                List.of(
                                        "question",
                                        "context",
                                        "options",
                                        "recommended",
                                        "risk",
                                        "affects",
                                        "blocks",
                                        "expires_in_minutes"),
                        "objective_plan", List.of("steps"),
                        "suggest_criteria", List.of("criteria"),
                        "objective_assign", List.of("steps")),
                params);

        JsonNode view = M.readTree(text(call("objective_get", "{}", headers)));
        assertEquals("Ship the parser", view.path("outcome").asText());
        assertEquals("MET", view.path("criteria").path(0).path("status").asText());
        assertEquals("PENDING", view.path("decisions").path(0).path("status").asText());
        assertFalse(view.has("constraints"), "none given, none said");
    }

    @Test
    void suggestCriteriaTakesStringsOnOneLineAndAtMostEight() throws Exception {
        start();
        ObjectiveSessions chat = new ObjectiveSessions(true);
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        JsonNode said = M.readTree(text(call(
                "suggest_criteria",
                "{\"criteria\":[\"  Retries are\\nlogged \",\"A failed retry is reported\"]}",
                headers)));
        assertEquals(2, said.path("suggested").asInt());
        assertTrue(said.path("next").asText().contains("developer"), said.toString());
        assertEquals(List.of(List.of("Retries are logged", "A failed retry is reported")), chat.suggested, "one line");

        assertTrue(text(call("suggest_criteria", "{}", headers)).contains("requires 'criteria'"));
        assertTrue(
                text(call("suggest_criteria", "{\"criteria\":\"x\"}", headers)).contains("requires 'criteria'"));
        assertTrue(text(call("suggest_criteria", "{\"criteria\":[\" \"]}", headers))
                .contains("non-empty string"));
        assertTrue(text(call("suggest_criteria", "{\"criteria\":[1]}", headers)).contains("non-empty string"));
        String nine = "[\"1\",\"2\",\"3\",\"4\",\"5\",\"6\",\"7\",\"8\",\"9\"]";
        assertTrue(text(call("suggest_criteria", "{\"criteria\":" + nine + "}", headers))
                .contains("at most 8"));
        assertEquals(1, chat.suggested.size(), "a bad call never reaches the chat");
        String longOne = "c".repeat(McpSessionTools.MAX_SUGGESTION + 50);
        call("suggest_criteria", "{\"criteria\":[\"" + longOne + "\"]}", headers);
        assertEquals(
                McpSessionTools.MAX_SUGGESTION,
                chat.suggested.getLast().getFirst().length(),
                "cut");
    }

    @Test
    void requestDecisionReturnsAtOnceAndChecksItsOptions() throws Exception {
        start();
        ObjectiveSessions chat = new ObjectiveSessions(true);
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        JsonNode asked = M.readTree(text(call(
                "request_decision",
                "{\"question\":\"  Keep the\\ncache? \",\"context\":\"It is 2 GB\",\"options\":["
                        + "{\"label\":\"Keep\",\"tradeoffs\":\"fast, big\"},\"Drop\"],"
                        + "\"recommended\":\"drop\",\"risk\":\"cold starts\"}",
                headers)));
        assertEquals("d1", asked.path("id").asText());
        assertEquals("pending", asked.path("status").asText());
        assertTrue(asked.path("next").asText().contains("End your turn"), asked.toString());
        McpChats.DecisionAsk got = chat.asked.getFirst();
        assertEquals("Keep the cache?", got.question(), "one line");
        assertEquals("It is 2 GB", got.context());
        assertEquals(
                List.of(new McpChats.DecisionOption("Keep", "fast, big"), new McpChats.DecisionOption("Drop", "")),
                got.options(),
                "an option may be a bare label");
        assertEquals(1, got.recommended(), "the recommendation by its label, case ignored");
        assertEquals("cold starts", got.risk());

        assertTrue(
                text(call("request_decision", "{\"question\":\" \"}", headers)).contains("requires a 'question'"));
        assertTrue(text(call(
                        "request_decision", "{\"question\":\"q\",\"options\":[\"a\"],\"recommended\":\"b\"}", headers))
                .contains("one of the options"));
        assertTrue(text(call("request_decision", "{\"question\":\"q\",\"options\":\"a\"}", headers))
                .contains("JSON array"));
        assertTrue(text(call("request_decision", "{\"question\":\"q\",\"options\":[{\"tradeoffs\":\"t\"}]}", headers))
                .contains("needs a 'label'"));
        String seven = "[\"1\",\"2\",\"3\",\"4\",\"5\",\"6\",\"7\"]";
        assertTrue(text(call("request_decision", "{\"question\":\"q\",\"options\":" + seven + "}", headers))
                .contains("at most 6"));
        assertEquals(1, chat.asked.size(), "a bad call never reaches the chat");
        String longQuestion = "q".repeat(McpSessionTools.MAX_QUESTION + 50);
        call("request_decision", "{\"question\":\"" + longQuestion + "\"}", headers);
        assertEquals(
                McpSessionTools.MAX_QUESTION, chat.asked.getLast().question().length(), "cut at its limit");
        assertEquals(-1, chat.asked.getLast().recommended(), "none named, none recommended");
    }

    @Test
    void requestDecisionTakesWhatItTouchesWhatItBlocksAndATimeLimit() throws Exception {
        start();
        ObjectiveSessions chat = new ObjectiveSessions(true);
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        JsonNode asked = M.readTree(text(call(
                "request_decision",
                "{\"question\":\"q\",\"affects\":[\" Schema \",\"tests\"],\"blocks\":[\"s2\",\"s3\"],"
                        + "\"expires_in_minutes\":90}",
                headers)));
        assertTrue(asked.path("next").asText().contains("(s2, s3)"), asked.toString());
        assertTrue(asked.path("next").asText().contains("go on with the others"), asked.toString());
        McpChats.DecisionAsk got = chat.asked.getFirst();
        assertEquals(List.of("Schema", "tests"), got.affects());
        assertEquals(List.of("s2", "s3"), got.blocks());
        assertEquals(90, got.limitMinutes());

        call("request_decision", "{\"question\":\"q\"}", headers);
        assertEquals(0, chat.asked.getLast().limitMinutes(), "no limit unless one is given");
        assertEquals(List.of(), chat.asked.getLast().blocks());
        for (String bad : List.of("0", "-5", "1.5", "\"60\"", "10081")) {
            assertTrue(
                    text(call("request_decision", "{\"question\":\"q\",\"expires_in_minutes\":" + bad + "}", headers))
                            .contains("expires_in_minutes"),
                    bad);
        }
        for (String bad : List.of(
                "\"affects\":\"schema\"",
                "\"blocks\":[2]",
                "\"blocks\":[\" \"]",
                "\"affects\":[\"1\",\"2\",\"3\",\"4\",\"5\",\"6\",\"7\",\"8\",\"9\"]")) {
            assertTrue(
                    text(call("request_decision", "{\"question\":\"q\"," + bad + "}", headers))
                            .contains(bad.contains("affects") ? "affects" : "blocks"),
                    bad);
        }
        assertEquals(2, chat.asked.size(), "a bad call never reaches the chat");
    }

    /** C9: a tool the chat's limits refuse is answered with why; one that only reads is never asked about. */
    @Test
    void aToolTheChatsLimitsRefuseIsAnsweredWithWhy() throws Exception {
        start();
        List<String> checked = new CopyOnWriteArrayList<>();
        ObjectiveSessions chat = new ObjectiveSessions(true) {
            @Override
            public String limited(
                    com.editora.agent.AgentLimits.Tool tool, java.nio.file.Path folder, java.nio.file.Path file) {
                checked.add(tool.key() + (file == null ? "" : " " + file.getFileName()));
                return "Refused: not yet.";
            }
        };
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        for (String tool : List.of("edit_buffer", "execute_command", "browser_navigate", "start_session")) {
            JsonNode r = call(tool, "{\"path\":\"A.java\"}", headers);
            assertEquals("Refused: not yet.", text(r), tool);
            assertTrue(r.path("result").path("isError").asBoolean(), tool);
        }
        assertEquals(List.of("edit A.java", "run A.java", "web A.java", "run A.java"), checked);
        assertFalse(text(call("list_open_files", "{}", headers)).contains("Refused"));
        assertFalse(text(call("objective_get", "{}", headers)).contains("Refused"));
        assertEquals(4, checked.size());
    }

    /**
     * C11: a file left out of the chat's objective is not read through Editora either: by its path or as the active
     * one, as a resource, its selection or an earlier revision. A client that is no such chat reads it.
     */
    @Test
    void aFileLeftOutIsNotReadThroughEditora() throws Exception {
        start();
        List<String> checked = new CopyOnWriteArrayList<>();
        ObjectiveSessions chat = new ObjectiveSessions(true) {
            @Override
            public String leftOut(java.nio.file.Path folder, java.nio.file.Path file) {
                checked.add(String.valueOf(file.getFileName()));
                return "Refused: left out.";
            }
        };
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        for (String[] read : List.of(
                new String[] {"read_buffer", "{\"path\":\"/tmp/a.java\"}"},
                new String[] {"read_buffer", "{}"},
                new String[] {"get_selection", "{}"},
                new String[] {"local_history", "{\"path\":\"/tmp/a.java\",\"revision\":0}"})) {
            JsonNode r = call(read[0], read[1], headers);
            assertEquals("Refused: left out.", text(r), read[0] + " " + read[1]);
            assertTrue(r.path("result").path("isError").asBoolean(), read[0]);
        }
        String resource = "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"resources/read\",\"params\":{\"uri\":\""
                + java.nio.file.Path.of("/tmp/a.java").toUri() + "\"}}";
        assertEquals(
                "Refused: left out.",
                post(resource, headers).path("error").path("message").asText());
        assertEquals(List.of("a.java", "a.java", "a.java", "a.java", "a.java"), checked);
        assertFalse(text(call("list_open_files", "{}", headers)).contains("Refused"));
        assertTrue(text(call("read_buffer", "{}", Map.of())).contains("hello"), "another client reads it");
    }

    /** C9: a step's stage reaches the window as a number; another kind of value is refused. */
    @Test
    void aStepNamesItsRecipesStage() throws Exception {
        start();
        ObjectiveSessions chat = new ObjectiveSessions(true);
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        call("objective_plan", "{\"steps\":[{\"text\":\"a\",\"stage\":2},{\"text\":\"b\"}]}", headers);
        assertEquals(2, chat.plans.getFirst().getFirst().stage());
        assertEquals(null, chat.plans.getFirst().getLast().stage());
        assertTrue(text(call("objective_plan", "{\"steps\":[{\"text\":\"a\",\"stage\":\"build\"}]}", headers))
                .contains("'stage' is the number"));
    }

    @Test
    void objectivePlanSendsTheWholePlanChecksItsStepsAndReturnsTheirIds() throws Exception {
        start();
        ObjectiveSessions chat = new ObjectiveSessions(true);
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        JsonNode kept = M.readTree(text(call(
                "objective_plan",
                "{\"steps\":[{\"text\":\" Read the\\ncode \",\"status\":\"completed\"},"
                        + "{\"id\":\"s7\",\"text\":\"Fix the parser\",\"dependsOn\":[1],\"criterion\":\"c1\","
                        + "\"priority\":\"high\",\"owner\":\"tester\",\"intent\":\" Parser\\nfix \",\"why\":\"It reads\\none token too many\"},\"Ship it\"]}",
                headers)));
        List<McpChats.PlanStepAsk> sent = chat.plans.getFirst();
        assertEquals(
                List.of(
                        new McpChats.PlanStepAsk("", "Read the code", "completed", "", List.of(), ""),
                        new McpChats.PlanStepAsk(
                                "s7",
                                "Fix the parser",
                                "pending",
                                "high",
                                List.of(1),
                                "c1",
                                "tester",
                                "Parser fix",
                                "It reads one token too many"),
                        new McpChats.PlanStepAsk("", "Ship it", "pending", "", List.of(), "")),
                sent,
                "one line each, pending by default, a bare text a step");
        assertEquals(1, kept.path("plan").path("revision").asInt());
        assertEquals("objective_plan", kept.path("plan").path("source").asText());
        assertEquals("s2", kept.path("plan").path("steps").path(1).path("id").asText());
        assertEquals(
                "claimed", kept.path("plan").path("steps").path(1).path("done").asText());
        assertEquals(
                "s1",
                kept.path("plan")
                        .path("steps")
                        .path(1)
                        .path("dependsOn")
                        .path(0)
                        .asText());
        assertTrue(kept.path("note").asText().contains("with each step's id"), kept.toString());

        assertTrue(text(call("objective_plan", "{}", headers)).contains("requires 'steps'"));
        assertTrue(text(call("objective_plan", "{\"steps\":[]}", headers)).contains("requires 'steps'"));
        assertTrue(text(call("objective_plan", "{\"steps\":[{\"status\":\"pending\"}]}", headers))
                .contains("needs a 'text'"));
        assertTrue(text(call("objective_plan", "{\"steps\":[{\"text\":\"a\",\"status\":\"half\"}]}", headers))
                .contains("pending, in_progress or completed"));
        assertTrue(text(call("objective_plan", "{\"steps\":[{\"text\":\"a\",\"dependsOn\":\"1\"}]}", headers))
                .contains("1-based places"));
        StringBuilder many = new StringBuilder("{\"steps\":[");
        for (int i = 0; i <= McpSessionTools.MAX_STEPS; i++) {
            many.append(i == 0 ? "" : ",").append("\"step ").append(i).append('"');
        }
        assertTrue(text(call("objective_plan", many + "]}", headers)).contains("at most " + McpSessionTools.MAX_STEPS));
        assertEquals(1, chat.plans.size(), "a bad call never reaches the chat");
    }

    @Test
    void oneLineFoldsWhiteSpaceAndCutsAtTheLimit() {
        assertEquals("a b c", McpSessionTools.oneLine(" a\n\tb   c ", 80));
        assertEquals("abc", McpSessionTools.oneLine("abc def", 4));
        assertEquals("", McpSessionTools.oneLine(null, 80));
        assertEquals(80, McpSessionTools.oneLine("y".repeat(200), 80).length());
    }

    @Test
    void aRefusalIsAToolErrorWithItsReasonAndMissingArgumentsAreRefusedFirst() throws Exception {
        start();
        FakeSessions chat = new FakeSessions();
        chat.start = McpChats.Reply.refused("The user said Not now.");
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        JsonNode declined = call("start_session", "{\"title\":\"t\",\"prompt\":\"p\"}", headers);
        assertTrue(declined.path("result").path("isError").asBoolean());
        assertEquals("The user said Not now.", text(declined));

        JsonNode noTitle = call("start_session", "{\"prompt\":\"p\"}", headers);
        assertTrue(text(noTitle).contains("'title'"), text(noTitle));
        JsonNode noBrief = call("start_session", "{\"title\":\"t\",\"prompt\":\"  \"}", headers);
        assertTrue(text(noBrief).contains("'prompt'"), text(noBrief));
        JsonNode noMessage = call("send_to_session", "{\"session\":\"c1\"}", headers);
        assertTrue(text(noMessage).contains("'message'"), text(noMessage));
        JsonNode noSession = call("send_to_session", "{\"message\":\"m\"}", headers);
        assertTrue(text(noSession).contains("'session'"), text(noSession));
        JsonNode badType = call("start_session", "{\"title\":\"t\",\"prompt\":\"p\",\"worktree\":\"yes\"}", headers);
        assertTrue(text(badType).contains("boolean"), text(badType));
        assertEquals(
                List.of(), chat.calls.stream().filter(c -> !c.equals("start")).toList());
        assertEquals(1, chat.calls.size(), "only the valid call reached the chat");

        chat.listRefused = "This chat is archived: it starts and reaches no side sessions.";
        JsonNode archived = call("list_sessions", "{}", headers);
        assertTrue(archived.path("result").path("isError").asBoolean());
        assertEquals(chat.listRefused, text(archived));
        // A call cancelled while it waits on Editora ends as a tool error, its thread still marked interrupted.
        JsonNode cancelled = new McpSessionTools(M, chat)
                .call("send_to_session", M.readTree("{\"session\":\"cancel\",\"message\":\"m\"}"));
        assertTrue(Thread.interrupted(), "the interrupt is kept for the caller");
        assertTrue(cancelled.path("isError").asBoolean(), cancelled.toString());
        assertEquals(
                "The call was cancelled; nothing was started or sent.",
                cancelled.path("content").path(0).path("text").asText());
    }

    @Test
    void aCallCancelledWhileTheCardIsUpNeverCommits() throws Exception {
        start();
        FakeSessions chat = new FakeSessions();
        chat.hold = new CountDownLatch(1);
        McpTools tools = new McpTools(new McpServerTest.FakeBridge(), M).forChat(new McpChats.Chat("p", chat), null);
        McpCall[] call = new McpCall[1];
        JsonNode[] answer = new JsonNode[1];
        Thread runner = Thread.ofVirtual()
                .unstarted(() -> answer[0] = ScopedValue.where(McpBridge.CALL, call[0])
                        .call(() -> tools.callTool(M.valueToTree(
                                Map.of("name", "start_session", "arguments", Map.of("title", "t", "prompt", "p"))))));
        call[0] = new McpCall(runner);
        runner.start();
        while (chat.calls.isEmpty()) {
            Thread.onSpinWait(); // the card is up
        }
        assertTrue(call[0].cancel(), "cancelled before the user answered");
        chat.hold.countDown(); // the user says Start after the cancel
        assertTrue(runner.join(Duration.ofSeconds(10)));
        assertFalse(chat.committed, "a cancelled call starts nothing");
    }

    @Test
    void startSessionWaitsForTheUserAsATaskAndTheRelayWaitsLongerForIt() {
        McpTools tools = new McpTools(new McpServerTest.FakeBridge(), M);
        JsonNode params = M.valueToTree(Map.of("name", "start_session"));
        assertFalse(tools.waitsForUser(params), "no chat: not a tool here");
        assertTrue(
                tools.forChat(new McpChats.Chat("p", new FakeSessions()), null).waitsForUser(params));
        assertFalse(tools.forChat(new McpChats.Chat("p", null), null).waitsForUser(params), "a chat with none");
        assertTrue(McpTasks.TOOLS.contains("start_session"));
        assertEquals(McpStdio.TASK_RESULT_TIMEOUT, McpStdio.timeout("tools/call", params));
        assertEquals(
                McpStdio.timeout("tools/call"),
                McpStdio.timeout("tools/call", M.valueToTree(Map.of("name", "read_buffer"))));
        assertEquals(McpStdio.timeout("tools/list"), McpStdio.timeout("tools/list", null));
    }

    @Test
    void theRelaySendsItsTokenFromTheEnvironmentAsAHeaderAndNothingMalformed() {
        PrintStream err = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
        McpStdio relay = new McpStdio(dir, McpStdio.httpTransport(), err);
        assertNull(relay.headers("tools/list", null, null).get(McpChats.TOKEN_HEADER), "none by default");
        String token = McpChats.register("p", new FakeSessions());
        tokens.add(token);
        relay.chatToken(" " + token + "\n");
        assertEquals(token, relay.headers("tools/list", null, null).get(McpChats.TOKEN_HEADER));
        relay.chatToken("bad token\r\nX-Evil: 1");
        assertNull(relay.headers("tools/list", null, null).get(McpChats.TOKEN_HEADER), "not a token: none sent");
        relay.chatToken(null);
        assertNull(relay.headers("tools/list", null, null).get(McpChats.TOKEN_HEADER));
        List<String> words = McpConnectCommand.relayCommand(dir, dir);
        assertTrue(words.stream().noneMatch(w -> w.contains(token)), "never on the command line");
    }

    @Test
    void todoScanAddedBySessionAnswersFromTheCallingChatOnly() throws Exception {
        start();
        FakeSessions chat = new FakeSessions();
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));

        JsonNode items = M.readTree(text(call("todo_scan", "{\"added_by_session\":true}", headers)));
        assertEquals(1, items.size());
        JsonNode item = items.path(0);
        assertEquals("/w/src/App.java", item.path("file").asText());
        assertEquals(12, item.path("line").asInt());
        assertEquals(8, item.path("col").asInt());
        assertEquals("FIXME", item.path("keyword").asText());
        assertEquals("// FIXME later", item.path("text").asText());
        assertEquals(List.of("leftBehind"), chat.calls);

        JsonNode plain = call("todo_scan", "{\"added_by_session\":false}", headers);
        assertEquals(0, M.readTree(text(plain)).size(), "without the flag: the project's scan, as before");
        assertEquals(List.of("leftBehind"), chat.calls, "the chat is not asked");

        chat.windowRefused = "This session has no ADE window to act on.";
        JsonNode refused = call("todo_scan", "{\"added_by_session\":true}", headers);
        assertTrue(refused.path("result").path("isError").asBoolean(), refused.toString());
        assertTrue(text(refused).contains("no ADE window"), text(refused));

        JsonNode older = call(
                "todo_scan",
                "{\"added_by_session\":true}",
                Map.of(McpChats.TOKEN_HEADER, register(new NoWindowSessions())));
        assertTrue(older.path("result").path("isError").asBoolean(), "an older host refuses by default");

        JsonNode noChat = call("todo_scan", "{\"added_by_session\":true}", Map.of());
        assertTrue(noChat.path("result").path("isError").asBoolean(), noChat.toString());
        assertTrue(text(noChat).contains("no ADE chat's agent"), text(noChat));

        JsonNode typed = call("todo_scan", "{\"added_by_session\":\"yes\"}", headers);
        assertTrue(typed.toString().contains("added_by_session"), "a flag that is no boolean is refused: " + typed);
    }

    /**
     * T2 of docs/ade-ide-tools.md: coverage_of_changes is offered to an ADE chat's agent alone, takes no argument, only
     * reads, and answers from the calling chat: the reports and their age, each file's untested lines, a stale file
     * said so, a file the report does not know, and with no report where one would come from.
     */
    @Test
    void coverageOfChangesAnswersFromTheCallingChatOnly() throws Exception {
        start();
        FakeSessions chat = new FakeSessions();
        Map<String, String> headers = Map.of(McpChats.TOKEN_HEADER, register(chat));
        JsonNode listed = post("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}", headers);
        JsonNode tool = null;
        for (JsonNode t : listed.path("result").path("tools")) {
            if ("coverage_of_changes".equals(t.path("name").asText())) {
                tool = t;
            }
        }
        assertNotNull(tool, "offered to the chat's agent");
        assertFalse(tool.path("inputSchema").path("properties").fieldNames().hasNext(), "no argument");
        assertTrue(tool.path("annotations").path("readOnlyHint").asBoolean(), "it only reads");
        assertFalse(toolNames(Map.of()).contains("coverage_of_changes"), "never without a chat's token");

        JsonNode answer = M.readTree(text(call("coverage_of_changes", "{}", headers)));
        assertEquals("/w/coverage/lcov.info", answer.path("reports").path(0).asText());
        assertEquals("2023-11-14T22:13:20Z", answer.path("report_written").asText());
        assertEquals(2, answer.path("untested").asInt());
        JsonNode math = answer.path("files").path(0);
        assertEquals("src/math.ts", math.path("path").asText());
        assertEquals("[3,7]", math.path("untested_lines").toString());
        assertTrue(math.path("stale").asBoolean());
        assertTrue(answer.path("note").asText().contains("stale"), answer.toString());
        JsonNode fresh = answer.path("files").path(1);
        assertFalse(fresh.path("in_report").asBoolean(true), "a file the report does not know");
        assertFalse(fresh.has("untested_lines"));
        assertEquals(List.of("coverage"), chat.calls);

        chat.coverage = null;
        JsonNode none = M.readTree(text(call("coverage_of_changes", "{}", headers)));
        assertEquals(0, none.path("reports").size());
        assertTrue(none.path("hint").asText().contains("mvn verify"), none.toString());

        chat.windowRefused = "This session has no ADE window to act on.";
        JsonNode refused = call("coverage_of_changes", "{}", headers);
        assertTrue(refused.path("result").path("isError").asBoolean(), refused.toString());
        JsonNode older =
                call("coverage_of_changes", "{}", Map.of(McpChats.TOKEN_HEADER, register(new NoWindowSessions())));
        assertTrue(older.path("result").path("isError").asBoolean(), "an older host refuses by default");
    }

    @Test
    void tokensAreRandomAndEachEndsAlone() throws Exception {
        String a = register(new FakeSessions());
        String b = register(new FakeSessions());
        assertFalse(a.equals(b));
        assertTrue(a.length() >= 40, "256 random bits");
        McpChats.unregister(a);
        McpChats.unregister(null);
        assertNull(McpChats.sessionsFor(a));
        assertNull(McpChats.sessionsFor(null));
        assertNull(McpChats.sessionsFor(" "));
        assertTrue(McpChats.sessionsFor(" " + b) != null, "the other is still held");
        assertTrue(McpChats.heldForTest() >= 1);
    }
}
