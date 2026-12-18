package com.editora.claudecli;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * A chat's task list, as the CLI's task tools keep it, sent as the ACP {@code plan} update the Plan pane and the
 * transcript's plan card show. Claude Code keeps its list with {@code TaskCreate} (a subject; the CLI gives it an id,
 * "Task #3 created successfully: …") and {@code TaskUpdate} (a task's id and its new status, or {@code deleted});
 * an older CLI sends the whole list each time with {@code TodoWrite}. A call changes the list once it succeeded: the
 * plan is sent after its result. Only the chat's own calls count: a subagent's tasks are its own.
 *
 * <p>The task ids go with the plan update ({@code _meta.editora.taskIds}, one per entry), so a reopened chat, whose
 * CLI still has its list, knows the ids its later updates name ({@link #seed}). One per chat; not thread-safe (the
 * CLI's reader thread owns it, as it owns {@link ClaudeUpdates}).
 */
final class ClaudeTasks {

    /** The field of a plan update's {@code _meta.editora} with each entry's CLI task id. */
    static final String TASK_IDS = "taskIds";

    /** The id in {@code TaskCreate}'s result text, as the CLI writes it. */
    private static final Pattern CREATED = Pattern.compile("Task #(\\S+) created");

    private final ObjectMapper m;

    /** The tasks by id, in the order they were created: their subject and status. */
    private final Map<String, Task> tasks = new LinkedHashMap<>();

    /** The task calls waiting for their result, by tool use id. */
    private final Map<String, ClaudeStream.ToolUse> calls = new HashMap<>();

    private static final class Task {
        String subject;
        String status;

        Task(String subject, String status) {
            this.subject = subject;
            this.status = status;
        }
    }

    ClaudeTasks(ObjectMapper m) {
        this.m = m;
    }

    /** Whether {@code tool} is one of the CLI's task tools. Pure. */
    static boolean isTaskTool(String tool) {
        return switch (tool) {
            case "TaskCreate", "TaskUpdate", "TodoWrite" -> true;
            default -> false;
        };
    }

    /** Notes the chat's own call {@code u}: a task call changes the list when its result says it succeeded. */
    void call(ClaudeStream.ToolUse u) {
        if (isTaskTool(u.name())) {
            calls.put(u.id(), u);
        }
    }

    /** The {@code plan} update {@code result} makes, or null when it is not a task call's or changed nothing. */
    @Nullable
    ObjectNode result(ClaudeStream.ToolResult result) {
        ClaudeStream.ToolUse u = calls.remove(result.toolUseId());
        if (u == null || result.error()) {
            return null;
        }
        JsonNode in = u.input();
        boolean changed = switch (u.name()) {
            case "TaskCreate" -> created(in, result.text());
            case "TaskUpdate" -> updated(in);
            case "TodoWrite" -> wrote(in);
            default -> false;
        };
        return changed ? plan() : null;
    }

    private boolean created(JsonNode in, String text) {
        Matcher id = CREATED.matcher(text);
        String subject = in.path("subject").asText("").strip();
        if (!id.find() || subject.isEmpty()) {
            return false;
        }
        tasks.put(id.group(1), new Task(subject, "pending"));
        return true;
    }

    private boolean updated(JsonNode in) {
        String id = in.path("taskId").asText("");
        Task t = tasks.get(id);
        if (t == null) {
            return false; // one this chat never saw created: nothing to name it by
        }
        String status = in.path("status").asText("");
        if (status.equals("deleted")) {
            tasks.remove(id);
            return true;
        }
        boolean changed = false;
        if (!status.isEmpty() && !status.equals(t.status)) {
            t.status = status;
            changed = true;
        }
        String subject = in.path("subject").asText("").strip();
        if (!subject.isEmpty() && !subject.equals(t.subject)) {
            t.subject = subject;
            changed = true;
        }
        return changed;
    }

    /** {@code TodoWrite}: the whole list, ids by position (it has none of its own). */
    private boolean wrote(JsonNode in) {
        JsonNode todos = in.path("todos");
        if (!todos.isArray()) {
            return false;
        }
        tasks.clear();
        int n = 0;
        for (JsonNode t : todos) {
            String content = t.path("content").asText("").strip();
            if (!content.isEmpty()) {
                tasks.put("todo-" + ++n, new Task(content, t.path("status").asText("pending")));
            }
        }
        return true;
    }

    /** The list now, as a {@code plan} update. */
    ObjectNode plan() {
        ObjectNode n = m.createObjectNode().put("sessionUpdate", "plan");
        ArrayNode entries = n.putArray("entries");
        ArrayNode ids = m.createArrayNode();
        for (Map.Entry<String, Task> e : tasks.entrySet()) {
            entries.addObject().put("content", e.getValue().subject).put("status", e.getValue().status);
            ids.add(e.getKey());
        }
        n.putObject(ClaudeTranscript.META).putObject(ClaudeTranscript.EDITORA).set(TASK_IDS, ids);
        return n;
    }

    /**
     * Takes up the list the last of a reopened chat's {@code kept} plans left (oldest first): the CLI resumes with
     * it, and its later updates name these ids. A plan without ids (kept before they were) leaves none.
     */
    void seed(List<ObjectNode> kept) {
        ObjectNode last = null;
        for (ObjectNode u : kept) {
            if ("plan".equals(u.path("sessionUpdate").asText()) && ClaudeTranscript.sessionOf(u) == null) {
                last = u;
            }
        }
        tasks.clear();
        if (last == null) {
            return;
        }
        JsonNode entries = last.path("entries");
        JsonNode ids =
                last.path(ClaudeTranscript.META).path(ClaudeTranscript.EDITORA).path(TASK_IDS);
        if (!entries.isArray() || !ids.isArray() || ids.size() != entries.size()) {
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            JsonNode e = entries.get(i);
            tasks.put(
                    ids.get(i).asText(),
                    new Task(e.path("content").asText(""), e.path("status").asText("pending")));
        }
    }
}
