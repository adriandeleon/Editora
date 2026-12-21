package com.editora.claudecli;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Turns the CLI's {@link ClaudeStream} events into the ACP {@code session/update} payloads the AI Agent panel shows:
 * text and thinking as message and thought chunks, tool calls as tool cards (their file as a location, an edit as a
 * diff) and the context size as a usage update. One per chat; not thread-safe (the CLI's reader thread owns it).
 *
 * <p>Text arrives twice: streamed ({@code --include-partial-messages}) and again in the whole assistant message. The
 * stream is shown; a whole message's text is shown only when nothing of that message was streamed (the CLI's own
 * messages, which are never streamed).
 *
 * <p>Subagents. Without {@code subagents} (the client did not opt in to ACP's child sessions) a subagent's messages
 * are left out: its {@code Agent} call shows it. With it, each subagent is an ACP child session
 * ({@link #route}): its id is the chat's plus the CLI's {@code agent_id}, it is announced on the chat with
 * {@code subagent_update} (titled with the {@code Agent} call's description, running) and named on that call's card
 * by a {@code session} content item, its text and tool calls are updates of its own, and its end (the CLI's
 * {@code task_notification}, or the {@code Agent} call's result) sets it idle. A background subagent ends after the
 * turn that started it (docs/ade-side-sessions.md, part A).
 */
public final class ClaudeUpdates {

    /** How much of a tool's result a card shows; the model has all of it. */
    static final int RESULT_PREVIEW_CHARS = 2_000;

    /** A diff block is left out above this size, as the Editora Agent does. */
    static final int MAX_DIFF_CHARS = 200_000;

    private final ObjectMapper m;
    private final Set<String> streamed = new HashSet<>();
    private final Map<String, ToolInfo> tools = new HashMap<>();

    /** The field of a {@code usage_update}'s {@code _meta.editora} that lists the context's parts. */
    public static final String CONTEXT_META = "context";

    /** The model's context window in tokens, from the CLI's last {@link #contextUpdate}; 0 before it. */
    private long contextSize;

    /** The chat's task list, sent as its plan. */
    private final ClaudeTasks tasks;

    /** The chat's session id: a child's is this plus {@code /} and the CLI's {@code agent_id}. */
    private final String sessionId;

    /** Whether subagents are child sessions ({@link #route}); else they are left out. */
    private final boolean subagents;

    /** The {@code Agent} (or {@code Task}) calls seen, by tool use id: their description. */
    private final Map<String, String> agentCalls = new HashMap<>();

    /** The subagents announced, by the CLI's {@code agent_id}. */
    private final Map<String, Child> children = new LinkedHashMap<>();

    /** The subagent each {@code Agent} call started, by its tool use id: that subagent's {@code agent_id}. */
    private final Map<String, String> agentOfCall = new HashMap<>();

    /** How many ended subagents' ids are kept ({@link #gone}): a chat has far fewer subagents than this. */
    static final int GONE_KEPT = 1_000;

    /**
     * The {@code agent_id}s and {@code Agent} call ids of subagents that ended and were let go ({@link #prune}), the
     * newest {@link #GONE_KEPT}: what such a subagent still sends is let go, and it is never announced again.
     */
    private final java.util.SequencedSet<String> gone = new java.util.LinkedHashSet<>();

    /** One subagent: its child session, the call that started it, and whether it ended. */
    private static final class Child {
        final String sessionId;
        final String agentId;
        final String toolUseId;
        boolean ended;
        /** Runs in the background: on past its parent's turn. */
        boolean background;
        /** Its {@code Agent} call has its result: with {@link #ended}, nothing more names it. */
        boolean resulted;
        /** The ids of its messages streamed and not yet seen whole. */
        final Set<String> streamed = new HashSet<>();

        Child(String sessionId, String agentId, String toolUseId) {
            this.sessionId = sessionId;
            this.agentId = agentId;
            this.toolUseId = toolUseId;
        }
    }

    /** An update and the session it is for: null for the chat's own, else a subagent's child session. */
    public record Routed(@Nullable String sessionId, ObjectNode update) {}

    /** Updates for a chat whose subagents are left out. */
    public ClaudeUpdates(ObjectMapper m) {
        this(m, "", false);
    }

    /** Updates for chat {@code sessionId}; with {@code subagents}, its subagents are ACP child sessions. */
    public ClaudeUpdates(ObjectMapper m, String sessionId, boolean subagents) {
        this.m = m;
        this.sessionId = sessionId;
        this.subagents = subagents;
        this.tasks = new ClaudeTasks(m);
    }

    /** Takes up the task list a reopened chat's {@code kept} updates left ({@link ClaudeTasks#seed}). */
    public void seedTasks(List<ObjectNode> kept) {
        tasks.seed(kept);
    }

    /** What a tool card shows of a call. */
    public record ToolInfo(
            String title, String kind, @Nullable String path) {}

    /** The text of a file before a tool call changed it, by tool call id ({@link #rememberBefore}). */
    private final Map<String, String> before = new HashMap<>();

    /** Keeps {@code text}, the file's text before the call {@code toolUseId} changes it, for the card's diff. */
    public void rememberBefore(String toolUseId, String text) {
        before.put(toolUseId, text);
    }

    /** The chat's own updates {@code event} makes, in order (none for most events); see {@link #route}. */
    public List<ObjectNode> translate(ClaudeStream.Event event) {
        if (!subagents) {
            return own(event); // nothing to filter: without the opt-in every update is the chat's
        }
        List<ObjectNode> out = new ArrayList<>();
        for (Routed r : route(event)) {
            if (r.sessionId() == null) {
                out.add(r.update());
            }
        }
        return out;
    }

    /**
     * The updates {@code event} makes, in order, each with its session: the chat's, or one of its subagents' child
     * sessions (when this chat's subagents are, else a subagent's events make none).
     */
    public List<Routed> route(ClaudeStream.Event event) {
        if (subagents) {
            List<Routed> routed = new ArrayList<>();
            if (routeSubagent(event, routed)) {
                return routed;
            }
        }
        List<ObjectNode> own = own(event);
        if (own.isEmpty()) {
            return List.of();
        }
        List<Routed> routed = new ArrayList<>(own.size());
        for (ObjectNode u : own) {
            routed.add(new Routed(null, u));
        }
        return routed;
    }

    /** The chat's own updates of {@code event}: a subagent's events make none. */
    private List<ObjectNode> own(ClaudeStream.Event event) {
        List<ObjectNode> out = new ArrayList<>();
        switch (event) {
            case ClaudeStream.Delta d
            when d.parentToolUseId() == null && !d.text().isEmpty() -> {
                streamed.add(d.messageId());
                out.add(chunk(d.thinking() ? "agent_thought_chunk" : "agent_message_chunk", d.text()));
            }
            case ClaudeStream.Assistant a
            when a.parentToolUseId() == null -> {
                boolean wasStreamed = streamed.remove(a.messageId());
                for (ClaudeStream.Block b : a.blocks()) {
                    switch (b) {
                        case ClaudeStream.Text t
                        when !wasStreamed && !t.text().isEmpty() -> out.add(chunk("agent_message_chunk", t.text()));
                        case ClaudeStream.Thinking t
                        when !wasStreamed && !t.text().isEmpty() -> out.add(chunk("agent_thought_chunk", t.text()));
                        case ClaudeStream.ToolUse u -> {
                            tasks.call(u); // the chat's own task calls are its plan; a subagent's are not
                            out.add(toolCall(u));
                        }
                        default -> {}
                    }
                }
            }
            case ClaudeStream.ToolResults r
            when r.parentToolUseId() == null -> {
                for (ClaudeStream.ToolResult result : r.results()) {
                    out.add(toolResult(result, null));
                }
            }
            case ClaudeStream.MessageUsage u
            when u.usage().promptTokens() > 0 -> {
                ObjectNode n = update("usage_update");
                n.put("used", u.usage().promptTokens() + u.usage().outputTokens());
                if (contextSize > 0) {
                    n.put("size", contextSize); // the window last asked about: the ring fills during the turn
                }
                out.add(n);
            }
            default -> {}
        }
        return out;
    }

    /**
     * A subagent's event as updates of its child session (and, the first time, the announcement on the chat), into
     * {@code out}; false when {@code event} is not a subagent's.
     */
    private boolean routeSubagent(ClaudeStream.Event event, List<Routed> out) {
        switch (event) {
            case ClaudeStream.TaskStarted t -> {
                if (agentCalls.containsKey(t.toolUseId()) || !t.agentType().isEmpty()) {
                    child(t.taskId(), t.toolUseId(), t.description(), t.agentType(), t.background(), out);
                }
                return true;
            }
            case ClaudeStream.TaskEnded t -> {
                Child c = children.get(t.taskId());
                if (c != null) {
                    end(c, t.status(), t.summary(), out);
                }
                return true;
            }
            case ClaudeStream.Delta d
            when d.parentToolUseId() != null -> {
                Child c = childOf(d.parentToolUseId(), d.agentId(), out);
                if (c != null && !d.text().isEmpty()) {
                    streamed.add(d.messageId());
                    c.streamed.add(d.messageId());
                    out.add(new Routed(
                            c.sessionId,
                            chunk(d.thinking() ? "agent_thought_chunk" : "agent_message_chunk", d.text())));
                }
                return true;
            }
            case ClaudeStream.Assistant a
            when a.parentToolUseId() != null -> {
                Child c = childOf(a.parentToolUseId(), a.agentId(), out);
                if (c == null) {
                    return true;
                }
                boolean wasStreamed = streamed.remove(a.messageId());
                c.streamed.remove(a.messageId());
                for (ClaudeStream.Block b : a.blocks()) {
                    switch (b) {
                        case ClaudeStream.Text t
                        when !wasStreamed && !t.text().isEmpty() ->
                            out.add(new Routed(c.sessionId, chunk("agent_message_chunk", t.text())));
                        case ClaudeStream.Thinking t
                        when !wasStreamed && !t.text().isEmpty() ->
                            out.add(new Routed(c.sessionId, chunk("agent_thought_chunk", t.text())));
                        case ClaudeStream.ToolUse u -> out.add(new Routed(c.sessionId, toolCall(u)));
                        default -> {}
                    }
                }
                return true;
            }
            default -> {
                return false; // tool results are routed by the agent, which reads the changed files (resultsOf)
            }
        }
    }

    /**
     * The session the results of {@code r} are for: a subagent's child session, or null for the chat's own (and for
     * a subagent's when this chat's subagents are left out; see {@link #leftOut}).
     */
    public @Nullable String sessionOf(ClaudeStream.ToolResults r, List<Routed> out) {
        if (r.parentToolUseId() == null || !subagents) {
            return null;
        }
        Child c = childOf(r.parentToolUseId(), r.agentId(), out);
        return c == null ? null : c.sessionId;
    }

    /** Whether results {@code r} are a subagent's that this chat leaves out (its subagents are not child sessions). */
    public boolean leftOut(ClaudeStream.ToolResults r) {
        String parent = r.parentToolUseId();
        return parent != null
                && (!subagents || gone.contains(parent) || (r.agentId() != null && gone.contains(r.agentId())));
    }

    /**
     * The updates that follow the chat's own tool result {@code result} (of {@code r}): an {@code Agent} call's
     * result ends the subagent it started, unless it only launched it in the background, and a task call's result
     * sends the task list as the chat's plan ({@link ClaudeTasks}). Call after the result's own update.
     */
    public List<Routed> afterResult(ClaudeStream.ToolResults r, ClaudeStream.ToolResult result) {
        List<Routed> out = new ArrayList<>();
        ObjectNode plan = tasks.result(result);
        if (plan != null) {
            out.add(new Routed(null, plan));
        }
        String agent = agentOfCall.get(result.toolUseId());
        Child c = agent == null ? null : children.get(agent);
        if (c != null && r.launched()) {
            c.background = true;
        } else if (c != null) {
            end(c, result.error() ? "failed" : "completed", result.text(), out);
        }
        return out;
    }

    /**
     * The child session of the subagent the CLI calls {@code agentId}, or null when there is none (it was never
     * announced, or subagents are left out). A permission request names its asker by it.
     */
    public @Nullable String childSession(@Nullable String agentId) {
        Child c = agentId == null || !subagents ? null : children.get(agentId);
        return c == null ? null : c.sessionId;
    }

    /** The CLI's {@code agent_id} of child session {@code childSession}, while it runs; null otherwise. */
    public @Nullable String runningAgent(String childSession) {
        for (Child c : children.values()) {
            if (c.sessionId.equals(childSession) && !c.ended) {
                return c.agentId;
            }
        }
        return null;
    }

    /** Whether child session {@code childSession} runs in the background (on past its parent's turn), as known now. */
    public boolean background(String childSession) {
        for (Child c : children.values()) {
            if (c.sessionId.equals(childSession)) {
                return c.background;
            }
        }
        return false;
    }

    /** A subagent's new state, announced on the chat: {@code requires_action} while one of its requests waits. */
    public Routed state(String childSession, String state) {
        ObjectNode u = update("subagent_update").put("sessionId", childSession);
        u.putObject("state").put("state", state);
        return new Routed(null, u);
    }

    /**
     * The subagents still running end with the CLI's process, {@code stopReason} {@code cancelled}: nothing will
     * report them. A process started again starts none of them.
     */
    public List<Routed> endAll() {
        List<Routed> out = new ArrayList<>();
        for (Child c : List.copyOf(children.values())) {
            if (!c.ended) {
                end(c, "killed", "", out);
            }
            prune(c); // its call's result never comes either
        }
        streamed.clear(); // nothing streamed comes whole any more
        return out;
    }

    /** Lets subagent {@code c} go: it ended, and nothing more names it. Its ids are kept, to let go what it sends. */
    private void prune(Child c) {
        children.remove(c.agentId);
        agentOfCall.remove(c.toolUseId);
        agentCalls.remove(c.toolUseId);
        streamed.removeAll(c.streamed);
        gone.add(c.agentId);
        gone.add(c.toolUseId);
        while (gone.size() > 2 * GONE_KEPT) {
            gone.removeFirst();
        }
    }

    /** The subagent started by the {@code Agent} call {@code toolUseId}: the one the CLI named, announced if new. */
    private @Nullable Child childOf(String toolUseId, @Nullable String agentId, List<Routed> out) {
        String agent = agentId != null ? agentId : agentOfCall.get(toolUseId);
        if (agent == null) {
            agent = toolUseId; // an older CLI names no agent_id: the call names its subagent
        }
        if (gone.contains(agent) || gone.contains(toolUseId)) {
            return null; // ended and let go: never announced again
        }
        Child c = children.get(agent);
        if (c != null) {
            return c;
        }
        String title = agentCalls.get(toolUseId);
        return child(agent, toolUseId, title == null ? "" : title, "", false, out);
    }

    /** Announces subagent {@code agentId} on the chat and names it on the call that started it; once. */
    private @Nullable Child child(
            String agentId, String toolUseId, String title, String agentType, boolean background, List<Routed> out) {
        if (gone.contains(agentId)) {
            return null;
        }
        Child known = children.get(agentId);
        if (known != null) {
            return known;
        }
        Child c = new Child(sessionId + "/" + agentId, agentId, toolUseId);
        c.background = background;
        children.put(agentId, c);
        agentOfCall.put(toolUseId, agentId);
        String shown = !title.isBlank() ? title : String.valueOf(agentCalls.getOrDefault(toolUseId, ""));
        ObjectNode u = update("subagent_update").put("sessionId", c.sessionId).put("title", shown);
        u.put("description", agentType);
        u.putObject("state").put("state", "running");
        u.putObject("capabilities").putObject("cancel");
        u.putObject("_meta").putObject("editora").put("background", background);
        out.add(new Routed(null, u));
        ObjectNode link = update("tool_call_update").put("toolCallId", toolUseId);
        link.putArray("content").addObject().put("type", "session").put("sessionId", c.sessionId);
        out.add(new Routed(null, link));
        return c;
    }

    /**
     * Ends subagent {@code c}, as the CLI reported it ({@code completed}, {@code failed}, {@code killed},
     * {@code stopped}): idle, {@code end_turn}, {@code error} (with {@code summary} as its message) or
     * {@code cancelled}. Once.
     */
    private void end(Child c, String status, String summary, List<Routed> out) {
        if (c.ended) {
            return;
        }
        c.ended = true;
        ObjectNode u = update("subagent_update").put("sessionId", c.sessionId);
        ObjectNode state = u.putObject("state").put("state", "idle");
        switch (status) {
            case "completed" -> state.put("stopReason", "end_turn");
            case "failed" -> {
                state.put("stopReason", "error");
                state.putObject("error")
                        .put("code", -32000)
                        .put("message", summary.isBlank() ? tr("agent.claudeCli.subagentFailed") : preview(summary));
            }
            default -> state.put("stopReason", "cancelled");
        }
        u.putNull("capabilities"); // an idle subagent cannot be stopped
        out.add(new Routed(null, u));
        if (c.resulted) {
            prune(c);
        }
    }

    /** The {@code tool_call} that opens a call's card. */
    ObjectNode toolCall(ClaudeStream.ToolUse u) {
        ToolInfo info = describe(u.name(), u.input());
        tools.put(u.id(), info);
        if (u.name().equals("Agent") || u.name().equals("Task")) {
            String description = firstText(u.input(), "description");
            agentCalls.put(u.id(), description == null ? "" : description);
        }
        ObjectNode n = update("tool_call")
                .put("toolCallId", u.id())
                .put("title", info.title())
                .put("kind", info.kind())
                .put("status", "in_progress");
        n.set("rawInput", u.input());
        if (info.path() != null) {
            n.putArray("locations").addObject().put("path", info.path());
        }
        return n;
    }

    /**
     * The {@code tool_call_update} that closes a call's card: its result's start and, for a file the call changed
     * ({@code after} its text now, null when unknown), the diff from the text it had before.
     */
    public ObjectNode toolResult(ClaudeStream.ToolResult r, @Nullable String after) {
        ObjectNode n = update("tool_call_update")
                .put("toolCallId", r.toolUseId())
                .put("status", r.error() ? "failed" : "completed");
        ArrayNode content = n.putArray("content");
        content.addObject()
                .put("type", "content")
                .putObject("content")
                .put("type", "text")
                .put("text", preview(r.text()));
        for (ClaudeStream.Image image : r.images()) {
            // ACP's image content: the transcript shows it as a thumbnail in the call's card (docs/ade-transcript.md).
            content.addObject()
                    .put("type", "content")
                    .putObject("content")
                    .put("type", "image")
                    .put("mimeType", image.mimeType())
                    .put("data", image.data());
        }
        ToolInfo info = tools.remove(r.toolUseId());
        String old = before.remove(r.toolUseId());
        if (!r.error() && info != null && info.kind().equals("edit") && info.path() != null && after != null) {
            diff(content, info.path(), old, after);
        }
        String agent = agentOfCall.get(r.toolUseId());
        Child c = agent == null ? null : children.get(agent);
        if (c != null) {
            // An update's content replaces the card's: the call still names the subagent it started.
            content.addObject().put("type", "session").put("sessionId", c.sessionId);
            c.resulted = true;
            if (c.ended) {
                prune(c);
            }
        }
        return n;
    }

    /** How many subagent entries and streamed message ids are still kept (tests: what an ended run leaves). */
    int tracked() {
        return children.size() + agentCalls.size() + agentOfCall.size() + streamed.size();
    }

    /** The path the call {@code toolUseId} names, when it is a file tool's ({@link #describe}). */
    public @Nullable String pathOf(String toolUseId) {
        ToolInfo info = tools.get(toolUseId);
        return info == null ? null : info.path();
    }

    /** The file the call {@code toolUseId} changes, when it is one of the edit tools; null for any other call. */
    public @Nullable String editedPath(String toolUseId) {
        ToolInfo info = tools.get(toolUseId);
        return info == null || !info.kind().equals("edit") ? null : info.path();
    }

    /** Adds a diff block of {@code path} (no {@code oldText}: a new file), unless either side is too large. */
    public static void diff(ArrayNode content, String path, @Nullable String oldText, String newText) {
        if (newText.length() > MAX_DIFF_CHARS || (oldText != null && oldText.length() > MAX_DIFF_CHARS)) {
            return;
        }
        ObjectNode d = content.addObject().put("type", "diff").put("path", path);
        if (oldText != null) {
            d.put("oldText", oldText);
        }
        d.put("newText", newText);
    }

    /**
     * A tool card's title, ACP kind and file for the CLI's tool {@code name} called with {@code input}: the built-in
     * tools by name, an MCP tool ({@code mcp__server__tool}) by its own name. Pure.
     */
    public static ToolInfo describe(String name, JsonNode input) {
        String file = firstText(input, "file_path", "notebook_path");
        String path = file != null ? file : firstText(input, "path");
        return switch (name) {
            case "Read" -> new ToolInfo(titled("Read", file), "read", file);
            case "Edit", "MultiEdit" -> new ToolInfo(titled("Edit", file), "edit", file);
            case "Write" -> new ToolInfo(titled("Write", file), "edit", file);
            case "NotebookEdit" -> new ToolInfo(titled("Edit notebook", file), "edit", file);
            case "Glob" -> new ToolInfo(titled("Find files", firstText(input, "pattern")), "search", path);
            case "Grep" -> new ToolInfo(titled("Search", firstText(input, "pattern")), "search", path);
            case "LS" -> new ToolInfo(titled("List", path), "read", path);
            case "Bash", "PowerShell" ->
                new ToolInfo(titled("Run", firstLine(firstText(input, "command"))), "execute", null);
            case "BashOutput", "KillShell", "Monitor" -> new ToolInfo(name, "execute", null);
            case "WebFetch" -> new ToolInfo(titled("Fetch", firstText(input, "url")), "fetch", null);
            case "WebSearch" -> new ToolInfo(titled("Web search", firstText(input, "query")), "fetch", null);
            case "Task", "Agent" -> new ToolInfo(titled("Agent", firstText(input, "description")), "think", null);
            case "TodoWrite", "ExitPlanMode" -> new ToolInfo(name, "think", null);
            case "AskUserQuestion" -> new ToolInfo(titled("Ask", firstQuestion(input)), "think", null);
            default -> {
                if (name.startsWith("mcp__")) {
                    int cut = name.indexOf("__", 5);
                    String tool = cut < 0 ? name.substring(5) : name.substring(cut + 2);
                    String server = cut < 0 ? "" : name.substring(5, cut);
                    yield new ToolInfo(server.isEmpty() ? tool : server + ": " + tool, "other", path);
                }
                yield new ToolInfo(name, "other", path);
            }
        };
    }

    /** The text of the first question an {@code AskUserQuestion} call asks, or null. */
    private static @Nullable String firstQuestion(JsonNode input) {
        JsonNode first = input.path("questions").path(0);
        return firstLine(firstText(first, "question"));
    }

    private static String titled(String verb, @Nullable String what) {
        return what == null || what.isBlank() ? verb : verb + " " + what;
    }

    private static @Nullable String firstLine(@Nullable String text) {
        if (text == null) {
            return null;
        }
        String line = text.strip().lines().findFirst().orElse("");
        return line.length() <= 120 ? line : line.substring(0, 119) + "…";
    }

    private static @Nullable String firstText(JsonNode input, String... fields) {
        for (String f : fields) {
            JsonNode v = input.get(f);
            if (v != null && v.isTextual() && !v.asText().isBlank()) {
                return v.asText();
            }
        }
        return null;
    }

    static String preview(String text) {
        return text.length() <= RESULT_PREVIEW_CHARS ? text : text.substring(0, RESULT_PREVIEW_CHARS) + "\n…";
    }

    /** A text chunk update of {@code kind}. */
    public ObjectNode chunk(String kind, String text) {
        ObjectNode n = update(kind);
        n.putObject("content").put("type", "text").put("text", text);
        return n;
    }

    private ObjectNode update(String kind) {
        return m.createObjectNode().put("sessionUpdate", kind);
    }

    /**
     * The {@code usage_update} for the CLI's answer to {@code get_context_usage}: what the context holds of the
     * model's window ({@code used}, {@code size}) and, in {@code _meta.editora.context}, the parts it comes to (each
     * {@code id}, {@code name}, {@code tokens}, {@code kind}), what the composer's context popover lists. The window's
     * size is kept for the usage updates of the turns that follow.
     */
    public ObjectNode contextUpdate(ClaudeStream.ContextUsage usage) {
        contextSize = usage.size();
        ObjectNode n = update("usage_update");
        n.put("used", usage.used());
        n.put("size", usage.size());
        ArrayNode parts = n.putObject("_meta").putObject("editora").putArray(CONTEXT_META);
        for (ClaudeStream.ContextPart p : usage.parts()) {
            parts.addObject()
                    .put("id", p.id())
                    .put("name", p.name())
                    .put("tokens", p.tokens())
                    .put("kind", p.kind());
        }
        return n;
    }

    /** The model's context window in tokens, as the CLI last said; 0 before it said (tests). */
    long contextSize() {
        return contextSize;
    }
}
