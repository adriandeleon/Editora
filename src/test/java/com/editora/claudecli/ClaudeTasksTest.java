package com.editora.claudecli;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The CLI's task calls as the chat's plan ({@link ClaudeTasks}), and as {@link ClaudeUpdates} sends them. */
class ClaudeTasksTest {

    private final ObjectMapper m = new ObjectMapper();

    private ClaudeStream.ToolUse use(String id, String tool, ObjectNode input) {
        return new ClaudeStream.ToolUse(id, tool, input);
    }

    private ObjectNode create(String subject) {
        return m.createObjectNode().put("subject", subject).put("description", "d");
    }

    private ObjectNode update(String id, String status) {
        return m.createObjectNode().put("taskId", id).put("status", status);
    }

    /** "content:status" per entry. */
    private static String entries(JsonNode plan) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode e : plan.path("entries")) {
            sb.append(e.path("content").asText())
                    .append(':')
                    .append(e.path("status").asText())
                    .append(' ');
        }
        return sb.toString().strip();
    }

    /** Creates task {@code id} with {@code subject} on {@code t}; the plan it sends. */
    private ObjectNode created(ClaudeTasks t, String id, String subject) {
        t.call(use("c" + id, "TaskCreate", create(subject)));
        return t.result(
                new ClaudeStream.ToolResult("c" + id, "Task #" + id + " created successfully: " + subject, false));
    }

    @Test
    void createdTasksAndTheirUpdatesAreThePlanWithTheirIds() {
        ClaudeTasks t = new ClaudeTasks(m);
        assertEquals("A:pending", entries(created(t, "1", "A")));
        created(t, "2", "B");
        t.call(use("u1", "TaskUpdate", update("1", "in_progress")));
        ObjectNode plan = t.result(new ClaudeStream.ToolResult("u1", "Updated task #1 status", false));
        assertEquals("plan", plan.path("sessionUpdate").asText());
        assertEquals("A:in_progress B:pending", entries(plan));
        assertEquals(
                "[\"1\",\"2\"]",
                plan.path("_meta").path("editora").path(ClaudeTasks.TASK_IDS).toString());

        t.call(use("u2", "TaskUpdate", update("2", "deleted")));
        assertEquals("A:in_progress", entries(t.result(new ClaudeStream.ToolResult("u2", "ok", false))));
    }

    @Test
    void aFailedCallAnUnknownTaskAndOtherToolsChangeNothing() {
        ClaudeTasks t = new ClaudeTasks(m);
        t.call(use("c1", "TaskCreate", create("A")));
        assertNull(t.result(new ClaudeStream.ToolResult("c1", "Task #1 created successfully: A", true)), "failed");
        t.call(use("u1", "TaskUpdate", update("9", "completed")));
        assertNull(t.result(new ClaudeStream.ToolResult("u1", "Task not found", false)), "never created here");
        t.call(use("r1", "Read", m.createObjectNode().put("file_path", "/a")));
        assertNull(t.result(new ClaudeStream.ToolResult("r1", "text", false)), "not a task call");
        created(t, "1", "A");
        t.call(use("u2", "TaskUpdate", update("1", "pending")));
        assertNull(t.result(new ClaudeStream.ToolResult("u2", "ok", false)), "no change: no new plan");
    }

    @Test
    void anOlderClisTodoWriteIsTheWholeList() {
        ClaudeTasks t = new ClaudeTasks(m);
        ObjectNode in = m.createObjectNode();
        in.putArray("todos")
                .add(m.createObjectNode().put("content", "A").put("status", "completed"))
                .add(m.createObjectNode().put("content", "B").put("status", "in_progress"));
        t.call(use("w1", "TodoWrite", in));
        assertEquals("A:completed B:in_progress", entries(t.result(new ClaudeStream.ToolResult("w1", "ok", false))));
    }

    /** A reopened chat's CLI resumes with its list: its next update names an id the last kept plan had. */
    @Test
    void aReopenedChatTakesUpTheIdsOfItsLastKeptPlan() {
        ClaudeTasks before = new ClaudeTasks(m);
        created(before, "1", "A");
        ObjectNode kept = created(before, "2", "B");

        ClaudeTasks after = new ClaudeTasks(m);
        after.seed(List.of(m.createObjectNode().put("sessionUpdate", "user_message_chunk"), kept));
        after.call(use("u1", "TaskUpdate", update("2", "completed")));
        assertEquals("A:pending B:completed", entries(after.result(new ClaudeStream.ToolResult("u1", "ok", false))));
    }

    @Test
    void onlyTheChatsOwnTaskCallsAreItsPlan() {
        ClaudeUpdates u = new ClaudeUpdates(m, "chat", true);
        u.route(new ClaudeStream.Assistant("m1", "claude", List.of(use("c1", "TaskCreate", create("Mine"))), null));
        // A subagent's TaskCreate, inside the Agent call a1.
        u.route(new ClaudeStream.Assistant("m2", "claude", List.of(use("c2", "TaskCreate", create("Its"))), "a1"));
        ClaudeStream.ToolResults own = new ClaudeStream.ToolResults(
                List.of(new ClaudeStream.ToolResult("c1", "Task #1 created successfully: Mine", false)),
                null,
                null,
                false);
        List<ClaudeUpdates.Routed> after = u.afterResult(own, own.results().getFirst());
        assertEquals(1, after.size());
        assertNull(after.getFirst().sessionId(), "the chat's own plan");
        assertEquals("Mine:pending", entries(after.getFirst().update()));
        ClaudeStream.ToolResults its = new ClaudeStream.ToolResults(
                List.of(new ClaudeStream.ToolResult("c2", "Task #1 created successfully: Its", false)),
                "a1",
                null,
                false);
        assertTrue(u.afterResult(its, its.results().getFirst()).isEmpty(), "a subagent's tasks are its own");
    }
}
