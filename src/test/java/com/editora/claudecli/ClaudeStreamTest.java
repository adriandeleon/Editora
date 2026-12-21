package com.editora.claudecli;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ClaudeStream} against output recorded from a real {@code claude -p} run (Claude Code 2.1.337, driven as
 * {@link ClaudeCodeAgent} drives it; {@code scripts/claude-cli-fixtures} records and sanitizes them). The signed-out
 * fixture is the one exception: it is written by hand from the CLI's "Not logged in · Please run /login" message,
 * because a signed-out run cannot be recorded where these were.
 */
class ClaudeStreamTest {

    private final ObjectMapper m = new ObjectMapper();

    /** The events of the lines the CLI wrote in {@code fixture}. */
    static List<ClaudeStream.Event> events(ObjectMapper m, String fixture) throws IOException {
        List<ClaudeStream.Event> out = new ArrayList<>();
        for (String raw : Files.readAllLines(FakeClaudeCli.fixturePath(fixture), StandardCharsets.UTF_8)) {
            if (raw.isBlank()) {
                continue;
            }
            JsonNode rec = m.readTree(raw);
            if (rec.path("dir").asText().equals("out")) {
                ClaudeStream.Event e = ClaudeStream.parse(m, rec.path("line").toString());
                assertNotNull(e, "every line the CLI wrote is an event: " + raw);
                out.add(e);
            }
        }
        return out;
    }

    private static <T> List<T> only(List<ClaudeStream.Event> events, Class<T> type) {
        return events.stream().filter(type::isInstance).map(type::cast).toList();
    }

    @Test
    void aTextTurnStreamsItsAnswerAndEndsWithASuccessfulResult() throws IOException {
        List<ClaudeStream.Event> events = events(m, "text.jsonl");

        ClaudeStream.Init init = only(events, ClaudeStream.Init.class).get(0);
        assertFalse(init.sessionId().isBlank());
        assertEquals("claude-haiku-5-5", init.model());
        assertEquals("default", init.permissionMode());

        String streamed = only(events, ClaudeStream.Delta.class).stream()
                .filter(d -> !d.thinking())
                .map(ClaudeStream.Delta::text)
                .reduce("", String::concat);
        assertEquals("Hello from Claude", streamed);
        ClaudeStream.Assistant whole =
                only(events, ClaudeStream.Assistant.class).get(0);
        assertEquals(List.of(new ClaudeStream.Text("Hello from Claude")), whole.blocks());

        ClaudeStream.Result result = only(events, ClaudeStream.Result.class).get(0);
        assertEquals("success", result.subtype());
        assertFalse(result.isError());
        assertFalse(result.interrupted());
        assertFalse(result.signedOut());
        assertEquals(init.sessionId(), result.sessionId());
        assertTrue(result.usage().outputTokens() > 0);

        ClaudeStream.ControlResponse initialize =
                only(events, ClaudeStream.ControlResponse.class).get(0);
        assertTrue(initialize.ok());
        assertEquals("editora-1", initialize.requestId());
        assertTrue(initialize.response().path("models").size() > 1, "initialize lists the models");
        assertTrue(only(events, ClaudeStream.MessageUsage.class).stream()
                .anyMatch(u -> u.usage().promptTokens() > 0));
    }

    @Test
    void anEditAsksTheHookThenThePermissionAndReportsItsResult() throws IOException {
        List<ClaudeStream.Event> events = events(m, "edit-ask.jsonl");
        List<ClaudeStream.ControlRequest> asks = only(events, ClaudeStream.ControlRequest.class);
        assertEquals(
                List.of("hook_callback", "can_use_tool"),
                asks.stream().map(ClaudeStream.ControlRequest::subtype).toList(),
                "the PreToolUse hook runs before the permission prompt");

        JsonNode hook = asks.get(0).request();
        assertEquals(ClaudeStream.BEFORE_WRITE_HOOK, hook.path("callback_id").asText());
        assertEquals("Edit", hook.path("input").path("tool_name").asText());
        assertEquals(
                "${CWD}/note.txt",
                hook.path("input").path("tool_input").path("file_path").asText());

        JsonNode permission = asks.get(1).request();
        assertEquals("Edit", permission.path("tool_name").asText());
        assertEquals("hello", permission.path("input").path("old_string").asText());
        assertEquals("goodbye", permission.path("input").path("new_string").asText());
        assertFalse(permission.path("tool_use_id").asText().isBlank());

        ClaudeStream.ToolUse use = only(events, ClaudeStream.Assistant.class).stream()
                .flatMap(a -> a.blocks().stream())
                .filter(ClaudeStream.ToolUse.class::isInstance)
                .map(ClaudeStream.ToolUse.class::cast)
                .filter(u -> u.name().equals("Edit"))
                .findFirst()
                .orElseThrow();
        assertEquals(permission.path("tool_use_id").asText(), use.id());
        ClaudeStream.ToolResult result = only(events, ClaudeStream.ToolResults.class).stream()
                .flatMap(r -> r.results().stream())
                .filter(r -> r.toolUseId().equals(use.id()))
                .findFirst()
                .orElseThrow();
        assertFalse(result.error());
        assertEquals("success", only(events, ClaudeStream.Result.class).get(0).subtype());
    }

    @Test
    void anInterruptedTurnEndsWithAnAbortedResult() throws IOException {
        List<ClaudeStream.Event> events = events(m, "interrupt.jsonl");
        ClaudeStream.Result result = only(events, ClaudeStream.Result.class).get(0);
        assertTrue(result.isError());
        assertEquals("error_during_execution", result.subtype());
        assertTrue(result.interrupted());
        assertTrue(
                only(events, ClaudeStream.ControlResponse.class).stream()
                        .anyMatch(r -> r.requestId().equals("editora-2") && r.ok()),
                "the interrupt is answered");
    }

    @Test
    void aSignedOutCliSaysSoInAResult() throws IOException {
        List<ClaudeStream.Event> events = events(m, "signed-out.jsonl");
        ClaudeStream.Result result = only(events, ClaudeStream.Result.class).get(0);
        assertTrue(result.signedOut());
        ClaudeStream.Assistant own = only(events, ClaudeStream.Assistant.class).get(0);
        assertEquals("<synthetic>", own.model());
    }

    @Test
    void signInFailuresAreRecognized() {
        assertTrue(ClaudeStream.looksSignedOut("Invalid API key · Please run /login"));
        assertTrue(ClaudeStream.looksSignedOut("OAuth token has expired. Please obtain a new token"));
        assertTrue(ClaudeStream.looksSignedOut("API Error: 401 {\"type\":\"authentication_error\"}"));
        assertFalse(ClaudeStream.looksSignedOut("The login form now validates the password."));
        assertTrue(
                new ClaudeStream.Result("success", false, "", "s", "", 401, ClaudeStream.Usage.NONE, List.of())
                        .signedOut(),
                "a 401 from the API");
    }

    @Test
    void linesThatAreNotJsonObjectsAreSkippedAndUnknownOnesIgnored() {
        assertNull(ClaudeStream.parse(m, "npm WARN something"));
        assertNull(ClaudeStream.parse(m, "[1,2]"));
        assertInstanceOf(ClaudeStream.Ignored.class, ClaudeStream.parse(m, "{\"type\":\"rate_limit_event\"}"));
        assertInstanceOf(
                ClaudeStream.Ignored.class, ClaudeStream.parse(m, "{\"type\":\"system\",\"subtype\":\"status\"}"));
        assertEquals(
                new ClaudeStream.ModeChanged("auto"),
                ClaudeStream.parse(
                        m, "{\"type\":\"system\",\"subtype\":\"status\",\"status\":null,\"permissionMode\":\"auto\"}"));
    }

    @Test
    void aCompactBoundaryIsTheCompactionWithItsTriggerAndTokens() throws IOException {
        // H9: /compact recorded (CLI 2.1.346, against fakeapi.py): one compact_boundary, between its status lines.
        List<ClaudeStream.Compacted> compactions = events(m, "compact.jsonl").stream()
                .filter(ClaudeStream.Compacted.class::isInstance)
                .map(ClaudeStream.Compacted.class::cast)
                .toList();
        assertEquals(List.of(new ClaudeStream.Compacted("manual", 70)), compactions);
        assertEquals(
                new ClaudeStream.Compacted("auto", 154_321),
                ClaudeStream.parse(
                        m,
                        "{\"type\":\"system\",\"subtype\":\"compact_boundary\","
                                + "\"compact_metadata\":{\"trigger\":\"auto\",\"pre_tokens\":154321}}"));
        assertEquals(
                new ClaudeStream.Compacted("", 0),
                ClaudeStream.parse(m, "{\"type\":\"system\",\"subtype\":\"compact_boundary\"}"),
                "no metadata at all is still a compaction");
    }

    @Test
    void whatEditoraWritesHasTheShapeTheCliReads() throws IOException {
        JsonNode user = m.readTree(ClaudeStream.userMessage(m, "Hi"));
        assertEquals("user", user.path("type").asText());
        assertEquals(
                "Hi", user.path("message").path("content").get(0).path("text").asText());

        JsonNode init = m.readTree(ClaudeStream.controlRequest(m, "editora-1", ClaudeStream.initialize(m)));
        assertEquals("editora-1", init.path("request_id").asText());
        JsonNode hook = init.path("request").path("hooks").path("PreToolUse").get(0);
        assertEquals("Edit|MultiEdit|Write|NotebookEdit", hook.path("matcher").asText());
        assertEquals(
                ClaudeStream.BEFORE_WRITE_HOOK,
                hook.path("hookCallbackIds").get(0).asText());
        JsonNode outward = init.path("request").path("hooks").path("PreToolUse").get(1);
        assertEquals("Bash", outward.path("matcher").asText(), "the outward gate's hook (H5)");
        assertEquals(
                ClaudeStream.OUTWARD_HOOK,
                outward.path("hookCallbackIds").get(0).asText());
        assertEquals("block", outward.path("onFailure").asText(), "a failed callback never lets the command run");
        assertTrue(outward.path("timeout").asInt() >= 3600, "the user's card is waited for");
        JsonNode limits = init.path("request").path("hooks").path("PreToolUse").get(2);
        assertEquals(
                ClaudeStream.LIMITS_HOOK, limits.path("hookCallbackIds").get(0).asText());
        assertEquals("block", limits.path("onFailure").asText());
        java.util.regex.Pattern tools =
                java.util.regex.Pattern.compile(limits.path("matcher").asText());
        for (String tool : List.of("WebFetch", "WebSearch", "Monitor", "mcp__github__create_issue")) {
            assertTrue(tools.matcher(tool).matches(), tool + " is checked (C9)");
        }
        for (String tool : List.of("Read", "Grep", "Bash", "Edit")) {
            assertFalse(tools.matcher(tool).matches(), tool + " is not asked about twice, or at all");
        }
        JsonNode allowed = ClaudeStream.hookDecision(m, true, "ok");
        assertEquals(
                "allow",
                allowed.path("hookSpecificOutput").path("permissionDecision").asText());

        JsonNode ok = m.readTree(ClaudeStream.controlSuccess(m, "r1", ClaudeStream.hookAnswer(m, null)));
        assertEquals("success", ok.path("response").path("subtype").asText());
        assertEquals("r1", ok.path("response").path("request_id").asText());
        assertTrue(ok.path("response").path("response").path("continue").asBoolean());
        assertTrue(
                ok.path("response").path("response").path("hookSpecificOutput").isMissingNode());

        JsonNode refused = ClaudeStream.hookAnswer(m, "no copy");
        assertEquals(
                "deny",
                refused.path("hookSpecificOutput").path("permissionDecision").asText());
        assertEquals(
                "no copy",
                refused.path("hookSpecificOutput")
                        .path("permissionDecisionReason")
                        .asText());

        JsonNode err = m.readTree(ClaudeStream.controlError(m, "r2", "nope"));
        assertEquals("error", err.path("response").path("subtype").asText());
        assertEquals("nope", err.path("response").path("error").asText());
    }

    @Test
    void onlyAllowRulesAreKeptForTheChatAndTheButtonNamesThem() throws IOException { // AGENT-9
        JsonNode suggestions = m.readTree("["
                + "{\"type\":\"addRules\",\"rules\":[{\"toolName\":\"Bash\",\"ruleContent\":\"rm:*\"},"
                + "{\"toolName\":\"WebSearch\"}],\"behavior\":\"allow\",\"destination\":\"localSettings\"},"
                + "{\"type\":\"addDirectories\",\"directories\":[\"/etc\"],\"destination\":\"session\"},"
                + "{\"type\":\"setMode\",\"mode\":\"bypassPermissions\",\"destination\":\"session\"},"
                + "{\"type\":\"replaceRules\",\"rules\":[{\"toolName\":\"Bash\"}],\"behavior\":\"allow\","
                + "\"destination\":\"session\"}]");
        JsonNode rules = ClaudeStream.sessionRules(m, suggestions);
        assertNotNull(rules);
        assertEquals(1, rules.size(), "no folder, mode change or replaced rule is granted unseen: " + rules);
        assertEquals("addRules", rules.get(0).path("type").asText());
        assertEquals(List.of("Bash(rm:*)", "WebSearch"), ClaudeStream.ruleNames(suggestions));
        assertNull(
                ClaudeStream.sessionRules(m, m.readTree("[{\"type\":\"addDirectories\",\"directories\":[\"/etc\"]}]")),
                "nothing to keep: 'for this chat' is then the same as Allow");
        assertEquals("a, b", ClaudeStream.shortList(List.of("a", "b")));
        assertEquals("a, b +2", ClaudeStream.shortList(List.of("a", "b", "c", "d")));
        assertEquals(60, ClaudeStream.shortList(List.of("x".repeat(100))).length());
    }

    @Test
    void alwaysAllowRulesAreKeptForTheSessionOnly() throws IOException {
        JsonNode suggestions =
                m.readTree("[{\"type\":\"addRules\",\"rules\":[{\"toolName\":\"Bash\",\"ruleContent\":\"ls\"}],"
                        + "\"behavior\":\"allow\",\"destination\":\"localSettings\"}]");
        JsonNode rules = ClaudeStream.sessionRules(m, suggestions);
        assertNotNull(rules);
        assertEquals("session", rules.get(0).path("destination").asText());
        assertEquals("localSettings", suggestions.get(0).path("destination").asText(), "the input is not changed");
        JsonNode allow = ClaudeStream.allow(m, m.readTree("{\"command\":\"ls\"}"), rules);
        assertEquals("allow", allow.path("behavior").asText());
        assertEquals("ls", allow.path("updatedInput").path("command").asText());
        assertEquals(1, allow.path("updatedPermissions").size());
        assertNull(ClaudeStream.sessionRules(m, m.readTree("[]")));
        JsonNode deny = ClaudeStream.deny(m, "no", true);
        assertEquals("deny", deny.path("behavior").asText());
        assertTrue(deny.path("interrupt").asBoolean());
    }

    @Test
    void aRateLimitEventGivesEveryWindowTheCliTracks() {
        // As Claude Code CLI 2.1.332 wrote it (a Max plan with only a weekly window, 2026-12-11).
        String line = "{\"type\":\"rate_limit_event\",\"rate_limit_info\":{\"status\":\"allowed\","
                + "\"resetsAt\":1797138000,\"rateLimitType\":\"seven_day\",\"overageStatus\":\"rejected\","
                + "\"overageDisabledReason\":\"org_level_disabled\",\"isUsingOverage\":false,"
                + "\"unifiedWindows\":{\"seven_day\":{\"utilization\":0.59,\"resetsAt\":1797138000,"
                + "\"status\":\"allowed\"}}},\"uuid\":\"af1dc375\",\"session_id\":\"c7f2da9a\"}";
        ClaudeStream.RateLimit r = assertInstanceOf(ClaudeStream.RateLimit.class, ClaudeStream.parse(m, line));
        assertEquals("allowed", r.status());
        assertEquals("seven_day", r.limiting());
        assertTrue(r.complete());
        assertEquals("rejected", r.overageStatus());
        assertFalse(r.usingOverage());
        assertEquals(1, r.windows().size());
        ClaudeStream.LimitWindow w = r.windows().get(0);
        assertEquals("seven_day", w.id());
        assertEquals(0.59, w.utilization(), 1e-9);
        assertEquals(1797138000L, w.resetsAt());
        assertEquals("allowed", w.status());
        assertTrue(Double.isNaN(w.surpassedThreshold()));
    }

    @Test
    void aRateLimitEventKeepsTheCliOrderAndThresholds() {
        String line = "{\"type\":\"rate_limit_event\",\"rate_limit_info\":{\"status\":\"allowed_warning\","
                + "\"unifiedWindows\":{\"five_hour\":{\"utilization\":0.93,\"resetsAt\":10,"
                + "\"status\":\"allowed_warning\",\"surpassedThreshold\":0.9},"
                + "\"seven_day\":{\"utilization\":0.2,\"resetsAt\":20},\"later_window\":{\"resetsAt\":30}}}}";
        ClaudeStream.RateLimit r = assertInstanceOf(ClaudeStream.RateLimit.class, ClaudeStream.parse(m, line));
        assertEquals(
                List.of("five_hour", "seven_day"),
                r.windows().stream().map(ClaudeStream.LimitWindow::id).toList(),
                "a window with no utilization is left out");
        assertEquals(0.9, r.windows().get(0).surpassedThreshold(), 1e-9);
        assertEquals("", r.windows().get(1).status(), "a window with no status says none");
    }

    @Test
    void anOlderRateLimitEventGivesTheLimitingWindowAlone() {
        String line = "{\"type\":\"rate_limit_event\",\"rate_limit_info\":{\"status\":\"rejected\","
                + "\"rateLimitType\":\"five_hour\",\"utilization\":1.02,\"resetsAt\":1797000000,"
                + "\"isUsingOverage\":true}}";
        ClaudeStream.RateLimit r = assertInstanceOf(ClaudeStream.RateLimit.class, ClaudeStream.parse(m, line));
        assertFalse(r.complete());
        assertTrue(r.usingOverage());
        assertEquals(
                List.of(new ClaudeStream.LimitWindow("five_hour", 1.02, 1797000000L, "rejected", Double.NaN)),
                r.windows());
        assertInstanceOf(
                ClaudeStream.Ignored.class,
                ClaudeStream.parse(m, "{\"type\":\"rate_limit_event\",\"rate_limit_info\":{\"status\":\"allowed\"}}"),
                "no window at all: nothing to show");
        assertInstanceOf(
                ClaudeStream.Ignored.class,
                ClaudeStream.parse(m, "{\"type\":\"rate_limit_event\",\"rate_limit_info\":{\"utilization\":0.5}}"),
                "no status: the CLI itself drops such an event");
    }

    @Test
    void theCliNamesEachMessageAndWhichMessagesAResultAnswers() throws IOException {
        List<ClaudeStream.Event> events = events(m, "steer.jsonl");
        List<ClaudeStream.UserEcho> echoes = only(events, ClaudeStream.UserEcho.class);
        assertEquals(
                List.of("aaaaaaaa-0000-4000-8000-000000000001", "aaaaaaaa-0000-4000-8000-000000000002"),
                echoes.stream().map(ClaudeStream.UserEcho::uuid).toList(),
                "each prompt comes back under the uuid it was sent with");
        assertEquals(
                List.of("dc4c6361-095b-454a-b571-dc1b15b7438c", "ea493301-8b09-4db4-b0d0-11fe35584104"),
                only(events, ClaudeStream.Assistant.class).stream()
                        .map(ClaudeStream.Assistant::uuid)
                        .toList());
        ClaudeStream.ToolResults result =
                only(events, ClaudeStream.ToolResults.class).get(0);
        assertEquals("fb4f8c3d-bd4a-4560-82b9-138512fce92d", result.uuid(), "a tool result is a message too");
        ClaudeStream.Result end = only(events, ClaudeStream.Result.class).get(0);
        assertEquals(
                List.of("aaaaaaaa-0000-4000-8000-000000000001", "aaaaaaaa-0000-4000-8000-000000000002"),
                end.userMessageUuids(),
                "one result answers both: the second was taken into the turn");
    }

    @Test
    void aUserMessageIsWrittenUnderItsUuid() throws IOException {
        com.fasterxml.jackson.databind.node.ArrayNode content = m.createArrayNode();
        content.addObject().put("type", "text").put("text", "Hi");
        assertEquals(
                "u-1",
                m.readTree(ClaudeStream.userMessage(m, content, "u-1"))
                        .path("uuid")
                        .asText());
        assertFalse(m.readTree(ClaudeStream.userMessage(m, content, null)).has("uuid"));
    }

    /** The recorded answer to {@code get_context_usage} (context.jsonl): the window, its total and its parts. */
    @Test
    void theContextUsageAnswerGivesTheWindowItsTotalAndItsParts() throws IOException {
        ClaudeStream.ContextUsage usage = events(m, "context.jsonl").stream()
                .filter(e -> e instanceof ClaudeStream.ControlResponse r
                        && r.requestId().equals("editora-2"))
                .map(e -> ClaudeStream.contextUsage(((ClaudeStream.ControlResponse) e).response()))
                .findFirst()
                .orElseThrow();
        assertEquals(1_000_000, usage.size());
        assertEquals(3809 + 23167 + 9302 + 6579 + 1549, usage.used());
        assertEquals(8, usage.parts().size());
        ClaudeStream.ContextPart deferred = usage.parts().get(2);
        assertEquals("system_tools_deferred", deferred.id());
        assertEquals("deferred", deferred.kind());
        assertEquals("free", usage.parts().getLast().kind());
        assertEquals(
                "get_context_usage",
                ClaudeStream.contextUsageRequest(m).path("subtype").asText());
    }

    @Test
    void aContextUsageAnswerWithNoWindowIsNoneAndEmptyPartsAreLeftOut() throws IOException {
        assertNull(ClaudeStream.contextUsage(m.readTree("{\"totalTokens\":10}")));
        ClaudeStream.ContextUsage usage = ClaudeStream.contextUsage(
                m.readTree("{\"totalTokens\":10,\"maxTokens\":100,\"categories\":[{\"id\":\"mcp_tools\",\"tokens\":0},"
                        + "{\"tokens\":5},{\"id\":\"messages\",\"name\":\"Messages\",\"tokens\":10}]}"));
        assertNotNull(usage);
        assertEquals(List.of(new ClaudeStream.ContextPart("messages", "Messages", 10, "used")), usage.parts());
    }

    /**
     * A {@code Bash} run in the background (CLI 2.1.346, background-shell.jsonl): each {@code
     * background_tasks_changed} lists every task running, the command while it runs and none once it ended. A
     * subagent is not counted as a command: it is a child session of its own.
     */
    @Test
    void backgroundTasksAreListedWholeAndCommandsCountedApartFromSubagents() throws IOException {
        List<ClaudeStream.BackgroundTasks> changes =
                only(events(m, "background-shell.jsonl"), ClaudeStream.BackgroundTasks.class);

        assertEquals(2, changes.size());
        ClaudeStream.BackgroundTask task = changes.get(0).tasks().get(0);
        assertEquals("bdxd8l0ze", task.taskId());
        assertEquals("local_bash", task.type());
        assertEquals("Sleep 20 seconds then echo done", task.description());
        assertEquals(1, changes.get(0).shells());
        assertEquals(0, changes.get(1).shells(), "the command ended");
        assertEquals(
                1,
                new ClaudeStream.BackgroundTasks(
                                List.of(task, new ClaudeStream.BackgroundTask("a1", "local_agent", "Explore")))
                        .shells(),
                "a background subagent is not a command");
    }
}
