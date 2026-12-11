package com.editora.claudecli;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Claude Code CLI's subagents as {@link ClaudeStream} reads them and {@link ClaudeUpdates} routes them, against
 * {@code subagents.jsonl}: a real {@code claude -p} (2.1.332) run, recorded with {@code scripts/claude-cli-fixtures}
 * against its scripted Messages API ({@code fakeapi.py}), in which the model starts two foreground subagents ("Alpha
 * check", which asks to run {@code touch alpha.txt}, and "Beta read") and a background one ("Gamma scan", which
 * reports after the turn ended, in a turn of its own). Docs: docs/ade-side-sessions.md, part A.
 */
class ClaudeSubagentsTest {

    private final ObjectMapper m = new ObjectMapper();

    private static <T> List<T> only(List<ClaudeStream.Event> events, Class<T> type) {
        return events.stream().filter(type::isInstance).map(type::cast).toList();
    }

    @Test
    void theStreamNamesEachSubagentItsStartAndItsEnd() throws Exception {
        List<ClaudeStream.Event> events = ClaudeStreamTest.events(m, "subagents.jsonl");
        List<ClaudeStream.TaskStarted> started = only(events, ClaudeStream.TaskStarted.class);
        assertEquals(
                List.of("Alpha check", "Beta read", "Gamma scan"),
                started.stream().map(ClaudeStream.TaskStarted::description).toList());
        assertEquals(
                List.of(false, false, true),
                started.stream().map(ClaudeStream.TaskStarted::background).toList());
        assertEquals("general-purpose", started.get(0).agentType());
        List<ClaudeStream.TaskEnded> ended = only(events, ClaudeStream.TaskEnded.class);
        assertEquals(3, ended.size());
        assertTrue(ended.stream().allMatch(e -> e.status().equals("completed")));
        assertEquals(started.get(2).taskId(), ended.get(2).taskId(), "the background one ends last");

        // A subagent's messages carry the Agent call that started it and its own id.
        ClaudeStream.Assistant first = only(events, ClaudeStream.Assistant.class).stream()
                .filter(a -> a.parentToolUseId() != null)
                .findFirst()
                .orElseThrow();
        assertEquals(started.get(0).toolUseId(), first.parentToolUseId());
        assertEquals(started.get(0).taskId(), first.agentId());

        // The background Agent call answers at once: launched, its subagent reports later.
        List<ClaudeStream.ToolResults> results = only(events, ClaudeStream.ToolResults.class).stream()
                .filter(r -> r.parentToolUseId() == null)
                .toList();
        assertTrue(results.get(0).launched());
        assertEquals(started.get(2).toolUseId(), results.get(0).results().get(0).toolUseId());
        assertFalse(results.get(1).launched(), "a foreground Agent call's result is its report");
        assertEquals(2, only(events, ClaudeStream.Result.class).size(), "the turn's, and the background report's");
    }

    @Test
    void aStartedTaskThatIsNoSubagentIsNotOne() {
        assertTrue(ClaudeStream.parse(m, """
                {"type":"system","subtype":"task_started","task_id":"b1","tool_use_id":"t","task_type":"local_bash"}""") instanceof ClaudeStream.Ignored);
        assertTrue(
                ClaudeStream.parse(m, "{\"type\":\"system\",\"subtype\":\"task_started\",\"task_id\":\"b1\"}")
                        instanceof ClaudeStream.Ignored);
    }

    /** Every update the fixture makes, routed, in order, the chat's own as session "". */
    private List<ClaudeUpdates.Routed> routed(boolean subagents) throws Exception {
        return routed(new ClaudeUpdates(m, "chat", subagents));
    }

    private List<ClaudeUpdates.Routed> routed(ClaudeUpdates u) throws Exception {
        List<ClaudeUpdates.Routed> out = new ArrayList<>();
        for (ClaudeStream.Event e : ClaudeStreamTest.events(m, "subagents.jsonl")) {
            if (e instanceof ClaudeStream.ToolResults r) {
                if (u.leftOut(r)) {
                    continue;
                }
                String session = u.sessionOf(r, out);
                for (ClaudeStream.ToolResult result : r.results()) {
                    out.add(new ClaudeUpdates.Routed(session, u.toolResult(result, null)));
                    if (session == null) {
                        out.addAll(u.afterResult(r, result));
                    }
                }
            } else {
                out.addAll(u.route(e));
            }
        }
        return out;
    }

    private static List<ObjectNode> announcements(List<ClaudeUpdates.Routed> routed) {
        return routed.stream()
                .filter(r -> r.sessionId() == null)
                .map(ClaudeUpdates.Routed::update)
                .filter(u -> u.path("sessionUpdate").asText().equals("subagent_update"))
                .toList();
    }

    @Test
    void eachSubagentIsAChildSessionWithItsOwnTextAndCalls() throws Exception {
        List<ClaudeUpdates.Routed> routed = routed(true);
        List<ObjectNode> subs = announcements(routed);
        List<ObjectNode> announced = subs.stream().filter(u -> u.has("title")).toList();
        assertEquals(
                List.of("Alpha check", "Beta read", "Gamma scan"),
                announced.stream().map(u -> u.path("title").asText()).toList());
        for (ObjectNode a : announced) {
            assertTrue(a.path("sessionId").asText().startsWith("chat/"), a.toString());
            assertEquals("running", a.path("state").path("state").asText());
            assertTrue(a.path("capabilities").path("cancel").isObject());
            assertEquals("general-purpose", a.path("description").asText());
        }
        assertTrue(announced
                .get(2)
                .path("_meta")
                .path("editora")
                .path("background")
                .asBoolean());

        // Each child's updates: its text and its tool calls, apart from the chat's and each other's.
        Map<String, List<ObjectNode>> bySession = new LinkedHashMap<>();
        for (ClaudeUpdates.Routed r : routed) {
            if (r.sessionId() != null) {
                bySession.computeIfAbsent(r.sessionId(), k -> new ArrayList<>()).add(r.update());
            }
        }
        String alpha = announced.get(0).path("sessionId").asText();
        String gamma = announced.get(2).path("sessionId").asText();
        assertEquals(3, bySession.size());
        assertEquals("Checking alpha.Alpha report: the shell said alpha.", text(bySession.get(alpha)));
        assertEquals(List.of("tool_call", "tool_call_update"), kinds(bySession.get(alpha), "tool_call"));
        assertEquals(
                "Run touch alpha.txt",
                bySession.get(alpha).stream()
                        .filter(u -> u.path("sessionUpdate").asText().equals("tool_call"))
                        .findFirst()
                        .orElseThrow()
                        .path("title")
                        .asText());
        List<ObjectNode> gammaCalls = bySession.get(gamma).stream()
                .filter(u -> u.path("sessionUpdate").asText().startsWith("tool_call"))
                .toList();
        assertEquals("failed", gammaCalls.get(1).path("status").asText(), "Glob is not there for it");

        // The chat's own reply has none of theirs.
        String own = routed.stream()
                .filter(r -> r.sessionId() == null)
                .map(ClaudeUpdates.Routed::update)
                .filter(u -> u.path("sessionUpdate").asText().equals("agent_message_chunk"))
                .map(u -> u.path("content").path("text").asText())
                .reduce("", String::concat);
        assertFalse(own.contains("report:"), own);
        assertTrue(own.contains("Alpha and Beta reported"), own);

        // Each Agent call names its child (a session item), and its last update still does.
        for (ObjectNode a : announced) {
            String child = a.path("sessionId").asText();
            long naming = routed.stream()
                    .filter(r -> r.sessionId() == null)
                    .map(ClaudeUpdates.Routed::update)
                    .filter(u -> u.path("sessionUpdate").asText().equals("tool_call_update"))
                    .filter(u -> u.path("content").toString().contains("\"sessionId\":\"" + child + "\""))
                    .count();
            assertEquals(2, naming, "named when announced and on its result: " + child);
        }
    }

    @Test
    void eachEndsOnceTheBackgroundOneAfterTheTurnsResult() throws Exception {
        List<ClaudeUpdates.Routed> routed = routed(true);
        List<ObjectNode> ends = announcements(routed).stream()
                .filter(u -> u.path("state").path("state").asText().equals("idle"))
                .toList();
        assertEquals(3, ends.size(), "one end each, though both the notification and the result say so");
        assertTrue(ends.stream()
                .allMatch(u -> u.path("state").path("stopReason").asText().equals("end_turn")));
        assertTrue(ends.stream().allMatch(u -> u.path("capabilities").isNull()), "an idle one cannot be stopped");
        assertTrue(ends.get(2)
                .path("sessionId")
                .asText()
                .endsWith(ClaudeStreamTest.events(m, "subagents.jsonl").stream()
                        .filter(ClaudeStream.TaskStarted.class::isInstance)
                        .map(ClaudeStream.TaskStarted.class::cast)
                        .filter(ClaudeStream.TaskStarted::background)
                        .findFirst()
                        .orElseThrow()
                        .taskId()));
    }

    @Test
    void withoutTheOptInASubagentIsLeftOutAsBefore() throws Exception {
        List<ClaudeUpdates.Routed> routed = routed(false);
        assertTrue(routed.stream().allMatch(r -> r.sessionId() == null));
        assertTrue(announcements(routed).isEmpty());
        assertFalse(routed.toString().contains("\"type\":\"session\""));
        assertFalse(routed.toString().contains("Checking alpha."), "a subagent's own words");
        assertFalse(routed.toString().contains("touch alpha.txt"), "a subagent's own calls");
        assertTrue(routed.toString().contains("Alpha report"), "its report, as its Agent call's result");
    }

    @Test
    void aSubagentTheCliEndsWithItsProcessIsCancelledAndAFailedOneSaysWhy() {
        ClaudeUpdates u = new ClaudeUpdates(m, "chat", true);
        List<ClaudeUpdates.Routed> out =
                new ArrayList<>(u.route(new ClaudeStream.TaskStarted("a1", "toolu_1", "One", "Explore", false)));
        out.addAll(u.route(new ClaudeStream.TaskStarted("a2", "toolu_2", "Two", "Explore", true)));
        assertEquals("chat/a1", u.childSession("a1"));
        assertNull(u.childSession("nope"));
        assertNull(u.childSession(null));
        assertEquals("a2", u.runningAgent("chat/a2"));
        assertTrue(u.background("chat/a2"));
        assertFalse(u.background("chat/a1"));
        assertFalse(u.background("chat/nope"));
        assertEquals(
                "requires_action",
                u.state("chat/a1", "requires_action")
                        .update()
                        .path("state")
                        .path("state")
                        .asText());

        List<ClaudeUpdates.Routed> failed = u.route(new ClaudeStream.TaskEnded("a1", "toolu_1", "failed", "boom"));
        ObjectNode f = failed.get(0).update();
        assertEquals("error", f.path("state").path("stopReason").asText());
        assertEquals("boom", f.path("state").path("error").path("message").asText());
        assertNull(u.runningAgent("chat/a1"), "ended");
        out.addAll(u.route(new ClaudeStream.TaskStarted("a3", "toolu_3", "Three", "Explore", false)));
        ObjectNode silent = u.route(new ClaudeStream.TaskEnded("a3", "toolu_3", "failed", " "))
                .get(0)
                .update();
        assertEquals(
                tr("agent.claudeCli.subagentFailed"),
                silent.path("state").path("error").path("message").asText(),
                "a failure with no summary still says it failed");

        List<ClaudeUpdates.Routed> gone = u.endAll();
        assertEquals(1, gone.size(), "only the one still running");
        assertEquals(
                "cancelled",
                gone.get(0).update().path("state").path("stopReason").asText());
        assertTrue(u.endAll().isEmpty());
        assertTrue(
                u.route(new ClaudeStream.TaskEnded("zz", "t", "completed", "")).isEmpty());
    }

    /**
     * Review of #2288: what was kept of each subagent (its child, its call's description and link, the ids of what it
     * streamed) stayed for the chat's whole life. It goes once the subagent ended and its call has its result, or
     * when the process ends; an ended subagent is still never announced again.
     */
    @Test
    void anEndedSubagentLeavesNothingKeptAndIsNotAnnouncedAgain() throws Exception {
        ClaudeUpdates u = new ClaudeUpdates(m, "chat", true);
        List<ClaudeUpdates.Routed> all = routed(u);
        assertEquals(
                3,
                announcements(all).stream()
                        .filter(a -> a.path("state").path("state").asText().equals("running"))
                        .count());
        assertEquals(0, u.tracked(), "the three subagents ended and their calls have their results");
        String gamma = "a6d3cb28c9adbd4e4";
        assertTrue(
                u.route(new ClaudeStream.Delta("late", "after its end", false, "toolu_x", gamma))
                        .isEmpty(),
                "an ended subagent's late text is let go, not announced again");
        assertTrue(u.leftOut(new ClaudeStream.ToolResults(List.of(), "toolu_x", gamma, false)));
        assertTrue(
                u.route(new ClaudeStream.TaskStarted(gamma, "toolu_y", "Gamma", "Explore", true))
                        .isEmpty(),
                "a start the CLI repeats announces nothing");
        assertEquals(0, u.tracked());

        // Killed with the process: its call never has a result, what it streamed never comes whole.
        ClaudeUpdates k = new ClaudeUpdates(m, "chat", true);
        k.route(new ClaudeStream.Assistant(
                "m0",
                "claude",
                List.of(new ClaudeStream.ToolUse(
                        "toolu_k", "Agent", m.createObjectNode().put("description", "K"))),
                null));
        k.route(new ClaudeStream.TaskStarted("ak", "toolu_k", "K", "Explore", false));
        k.route(new ClaudeStream.Delta("mk", "half", false, "toolu_k", "ak"));
        assertEquals(1, k.endAll().size());
        assertEquals(0, k.tracked(), "nothing kept of a killed subagent");
    }

    @Test
    void anOlderCliThatNamesNoAgentIdHasItsSubagentNamedByTheCall() {
        ClaudeUpdates u = new ClaudeUpdates(m, "chat", true);
        u.route(new ClaudeStream.Assistant(
                "m1",
                "claude",
                List.of(new ClaudeStream.ToolUse(
                        "toolu_9", "Task", m.createObjectNode().put("description", "Old style"))),
                null));
        List<ClaudeUpdates.Routed> out =
                u.route(new ClaudeStream.Assistant("m2", "claude", List.of(new ClaudeStream.Text("hello")), "toolu_9"));
        assertEquals("Old style", out.get(0).update().path("title").asText(), "announced by its first message");
        assertEquals("chat/toolu_9", out.get(2).sessionId());
        assertEquals("hello", out.get(2).update().path("content").path("text").asText());
        List<ClaudeUpdates.Routed> streamed = u.route(new ClaudeStream.Delta("m3", "piece", false, "toolu_9", null));
        assertEquals("chat/toolu_9", streamed.get(0).sessionId());
        assertTrue(
                u.route(new ClaudeStream.Assistant("m3", "claude", List.of(new ClaudeStream.Text("piece")), "toolu_9"))
                        .isEmpty(),
                "streamed already");
    }

    private static String text(List<ObjectNode> updates) {
        return updates.stream()
                .filter(u -> u.path("sessionUpdate").asText().equals("agent_message_chunk"))
                .map(u -> u.path("content").path("text").asText())
                .reduce("", String::concat);
    }

    private static List<String> kinds(List<ObjectNode> updates, String prefix) {
        return updates.stream()
                .map(u -> u.path("sessionUpdate").asText())
                .filter(k -> k.startsWith(prefix))
                .toList();
    }
}
