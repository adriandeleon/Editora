package com.editora.claudecli;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * The Claude Code CLI's stream-json, both ways ({@code claude -p --input-format stream-json --output-format
 * stream-json --verbose}): {@link #parse} reads one line the CLI wrote into an {@link Event}; the builders write the
 * lines Editora sends it (a user message, a control request, the answer to one of the CLI's control requests).
 *
 * <p>Only what the agent uses is read; every other line (status, summaries, hook events) is {@link Ignored}. Pure:
 * no I/O, so the tests drive it with lines recorded from a real {@code claude -p} run.
 */
public final class ClaudeStream {

    private ClaudeStream() {}

    /** One line the CLI wrote. */
    public sealed interface Event {}

    /** {@code system/init}: the CLI is ready, with the session's id, model and permission mode. */
    public record Init(String sessionId, String model, String permissionMode) implements Event {}

    /** {@code system/status} with a {@code permissionMode}: the mode the CLI now runs in, after a switch. */
    public record ModeChanged(String permissionMode) implements Event {}

    /**
     * The CLI compacted the conversation ({@code system}/{@code compact_boundary}, H9 of docs/ade-harness-wants.md):
     * {@code trigger} is {@code auto} or {@code manual} ({@code /compact}), {@code preTokens} what the context held
     * before ({@code compact_metadata.pre_tokens}, 0 when not said).
     */
    public record Compacted(String trigger, long preTokens) implements Event {}

    /**
     * A piece of streamed text ({@code thinking} false) or thinking, of the API message {@code messageId}.
     * {@code parentToolUseId} is set for a subagent's message: the id of the {@code Agent} call that started it;
     * {@code agentId} is the subagent's own id (the CLI's {@code agent_id}), null when the line has none.
     */
    public record Delta(
            String messageId,
            String text,
            boolean thinking,
            @Nullable String parentToolUseId,
            @Nullable String agentId) implements Event {

        public Delta(String messageId, String text, boolean thinking, @Nullable String parentToolUseId) {
            this(messageId, text, thinking, parentToolUseId, null);
        }
    }

    /**
     * A whole assistant message: its blocks, in order. {@code model} is {@code <synthetic>} for the CLI's own. A
     * subagent's has {@code parentToolUseId} and {@code agentId}, as a {@link Delta}'s. {@code uuid} is the message's
     * entry in the CLI's session (what {@code --resume-session-at} names); "" when the line has none.
     */
    public record Assistant(
            String messageId,
            String model,
            List<Block> blocks,
            @Nullable String parentToolUseId,
            @Nullable String agentId,
            String uuid)
            implements Event {

        public Assistant(
                String messageId,
                String model,
                List<Block> blocks,
                @Nullable String parentToolUseId,
                @Nullable String agentId) {
            this(messageId, model, blocks, parentToolUseId, agentId, "");
        }

        public Assistant(String messageId, String model, List<Block> blocks, @Nullable String parentToolUseId) {
            this(messageId, model, blocks, parentToolUseId, null);
        }
    }

    /**
     * The CLI's echo of a user message it took ({@code --replay-user-messages}: a {@code user} line with
     * {@code isReplay}): the prompt of a turn, or one written while the turn ran, which the CLI folds into it at its
     * next step or runs as a turn of its own after it (checked with CLI 2.1.332, recorded in steer.jsonl). {@code uuid}
     * is the one Editora gave the message; a subagent's ({@code parentToolUseId}) is never Editora's.
     */
    public record UserEcho(String uuid, @Nullable String parentToolUseId) implements Event {}

    /** A block of an assistant message. */
    public sealed interface Block {}

    public record Text(String text) implements Block {}

    public record Thinking(String text) implements Block {}

    /** A tool call: its id, tool name and input. */
    public record ToolUse(String id, String name, JsonNode input) implements Block {}

    /**
     * The results of tool calls, which the CLI reports as a user message; a subagent's has {@code parentToolUseId}
     * and {@code agentId}. {@code launched} is set when the result is an {@code Agent} call's that only started its
     * subagent in the background ({@code status: "async_launched"}): the subagent reports later.
     */
    public record ToolResults(
            List<ToolResult> results,
            @Nullable String parentToolUseId,
            @Nullable String agentId,
            boolean launched,
            String uuid)
            implements Event {

        public ToolResults(
                List<ToolResult> results,
                @Nullable String parentToolUseId,
                @Nullable String agentId,
                boolean launched) {
            this(results, parentToolUseId, agentId, launched, "");
        }

        public ToolResults(List<ToolResult> results, @Nullable String parentToolUseId) {
            this(results, parentToolUseId, null, false);
        }
    }

    /**
     * One tool's result: its text, and the pictures it returned ({@code images}; a screenshot, as the Messages API's
     * {@code image} blocks or an MCP server's carry them), each still base64 as the CLI wrote it.
     */
    public record ToolResult(String toolUseId, String text, boolean error, List<Image> images) {
        public ToolResult {
            images = List.copyOf(images);
        }

        /** A result with no pictures. */
        public ToolResult(String toolUseId, String text, boolean error) {
            this(toolUseId, text, error, List.of());
        }
    }

    /** A picture in a tool's result: its MIME type and its bytes as base64. */
    public record Image(String mimeType, String data) {}

    /**
     * The end of a turn ({@code result}). {@code subtype} is {@code success} or an {@code error_*} kind;
     * {@code apiErrorStatus} is the HTTP status of a failed model request, else 0.
     */
    public record Result(
            String subtype,
            boolean isError,
            String text,
            String sessionId,
            String terminalReason,
            int apiErrorStatus,
            Usage usage,
            List<String> errors,
            String origin,
            List<String> userMessageUuids)
            implements Event {

        /**
         * A result with its {@code origin}, naming none of the user messages it answers ({@code user_message_uuids}:
         * the uuids Editora gave the prompt and every message written during the turn that the turn took in).
         */
        public Result(
                String subtype,
                boolean isError,
                String text,
                String sessionId,
                String terminalReason,
                int apiErrorStatus,
                Usage usage,
                List<String> errors,
                String origin) {
            this(subtype, isError, text, sessionId, terminalReason, apiErrorStatus, usage, errors, origin, List.of());
        }

        /** A prompt's result: no {@code origin}. */
        public Result(
                String subtype,
                boolean isError,
                String text,
                String sessionId,
                String terminalReason,
                int apiErrorStatus,
                Usage usage,
                List<String> errors) {
            this(subtype, isError, text, sessionId, terminalReason, apiErrorStatus, usage, errors, "");
        }

        /**
         * Whether it ends a turn the CLI started itself ({@code origin.kind}, such as {@code task-notification}: a
         * background subagent ended and the CLI tells the model), not one of the prompts written to it.
         */
        public boolean ownTurn() {
            return !origin.isEmpty();
        }

        /** Whether the turn ended because it was interrupted (Stop). */
        public boolean interrupted() {
            return terminalReason.startsWith("aborted");
        }

        /** Whether the CLI could not reach the model because it is not signed in (or its sign-in expired). */
        public boolean signedOut() {
            if (apiErrorStatus == 401) {
                return true;
            }
            if (!isError) {
                return false;
            }
            if (looksSignedOut(text)) {
                return true;
            }
            for (String e : errors) {
                if (looksSignedOut(e)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Token counts of a model request or a turn. */
    public record Usage(long inputTokens, long outputTokens, long cacheReadTokens, long cacheCreationTokens) {
        public static final Usage NONE = new Usage(0, 0, 0, 0);

        /** The prompt's whole size: what the context window holds. */
        public long promptTokens() {
            return inputTokens + cacheReadTokens + cacheCreationTokens;
        }
    }

    /**
     * The token counts of a finished API message ({@code message_delta}): how full the context is now.
     * {@code stopReason} is why the model stopped ({@code end_turn}, {@code max_tokens}, {@code tool_use}, …), or
     * empty when the line has none.
     */
    public record MessageUsage(Usage usage, String stopReason) implements Event {

        public MessageUsage(Usage usage) {
            this(usage, "");
        }
    }

    /**
     * {@code system/task_started} of a subagent ({@code task_type} {@code local_agent}): the CLI started subagent
     * {@code taskId} (its {@code agent_id}) for the {@code Agent} call {@code toolUseId}, described as
     * {@code description}, of type {@code agentType}, in the {@code background} or not.
     */
    public record TaskStarted(String taskId, String toolUseId, String description, String agentType, boolean background)
            implements Event {}

    /**
     * {@code system/task_notification} of a subagent: subagent {@code taskId} ended, {@code status}
     * {@code completed}, {@code failed}, {@code killed} or {@code stopped}, with its report's start
     * ({@code summary}).
     */
    public record TaskEnded(String taskId, String toolUseId, String status, String summary) implements Event {}

    /**
     * {@code system/background_tasks_changed}: every task the CLI runs in the background now (a {@code Bash} run in the
     * background is {@code local_bash}, a background subagent {@code local_agent}), sent whole each time one starts or
     * ends (Claude Code CLI 2.1.346).
     */
    public record BackgroundTasks(List<BackgroundTask> tasks) implements Event {
        public BackgroundTasks {
            tasks = List.copyOf(tasks);
        }

        /** How many are not subagents (a subagent is a child session of its own): commands, monitors. */
        public int shells() {
            return (int)
                    tasks.stream().filter(t -> !t.type().equals("local_agent")).count();
        }
    }

    /** One background task of {@link BackgroundTasks}: its id, its {@code task_type} and what it does. */
    public record BackgroundTask(String taskId, String type, String description) {}

    /** The CLI asks the host something: {@code can_use_tool}, {@code hook_callback}, … */
    public record ControlRequest(String requestId, String subtype, JsonNode request) implements Event {}

    /** The CLI's answer to a control request of ours. */
    public record ControlResponse(String requestId, boolean ok, JsonNode response, String error) implements Event {}

    /**
     * One part of the context window, as {@code /context} lists it: {@code id} ({@code system_prompt},
     * {@code system_tools}, {@code memory_files}, {@code messages}, {@code free_space}, …), the CLI's English
     * {@code name} for it, its {@code tokens}, and its {@code kind}: {@code used}, {@code deferred} (loaded only when
     * asked for: it takes no room), {@code buffer} (kept free for compaction) or {@code free}.
     */
    public record ContextPart(String id, String name, long tokens, String kind) {}

    /**
     * The CLI's answer to {@code get_context_usage}: {@code used} tokens of the model's window of {@code size}, and the
     * parts they come to, in the CLI's order.
     */
    public record ContextUsage(long used, long size, List<ContextPart> parts) {
        public ContextUsage {
            parts = List.copyOf(parts);
        }
    }

    /** The control request that asks how full the context window is and what fills it (what {@code /context} shows). */
    public static ObjectNode contextUsageRequest(ObjectMapper m) {
        return m.createObjectNode().put("subtype", "get_context_usage");
    }

    /**
     * Reads the answer to {@link #contextUsageRequest}; null when it names no window size (an answer of another shape).
     * A part with no id or no tokens is left out.
     */
    public static @Nullable ContextUsage contextUsage(JsonNode answer) {
        long size = answer.path("maxTokens").asLong(0);
        if (size <= 0) {
            return null;
        }
        List<ContextPart> parts = new ArrayList<>();
        for (JsonNode c : answer.path("categories")) {
            String id = c.path("id").asText("");
            long tokens = c.path("tokens").asLong(0);
            if (!id.isBlank() && tokens > 0) {
                parts.add(new ContextPart(
                        id, c.path("name").asText(id), tokens, c.path("kind").asText("used")));
            }
        }
        return new ContextUsage(Math.max(0, answer.path("totalTokens").asLong(0)), size, parts);
    }

    /**
     * {@code rate_limit_event}: the user's Claude plan limits, as the CLI read them from the API's answer headers. The
     * CLI writes one at its first answer and again whenever a window's rounded share, reset time, status or warning
     * threshold moves. {@code status} ({@code allowed}, {@code allowed_warning}, {@code rejected}) and {@code limiting}
     * (the window that binds, such as {@code five_hour}; empty when not said) describe the window that limits now;
     * {@code windows} are every window the account has ({@code unifiedWindows}, {@code complete}), or only the
     * limiting one when the CLI sent no per-window list ({@code complete} false). {@code overageStatus} is the
     * account's extra usage ({@code allowed}, {@code rejected}, or empty), {@code usingOverage} whether this answer was
     * paid from it.
     */
    public record RateLimit(
            String status,
            String limiting,
            List<LimitWindow> windows,
            boolean complete,
            String overageStatus,
            boolean usingOverage)
            implements Event {}

    /**
     * One window of the plan's limits: {@code id} ({@code five_hour}, {@code seven_day}, …), the share of it used
     * ({@code utilization}, 0–1 and past 1 when usage runs on over the cap), when it resets (epoch seconds, 0 when not
     * said), the server's {@code status} for it (empty when not said) and the highest warning threshold passed (a share,
     * NaN when none).
     */
    public record LimitWindow(String id, double utilization, long resetsAt, String status, double surpassedThreshold) {}

    /** A line the agent has no use for. */
    public record Ignored(String type) implements Event {}

    /** The id of the PreToolUse hook callback that runs before the CLI changes a file. */
    public static final String BEFORE_WRITE_HOOK = "editora_before_write";

    /** The tools that change files, which the {@link #BEFORE_WRITE_HOOK} matches. */
    public static final List<String> WRITE_TOOLS = List.of("Edit", "MultiEdit", "Write", "NotebookEdit");

    /**
     * The id of the PreToolUse hook callback that runs before the CLI's Bash tool: the outward gate (H5 of
     * docs/ade-harness-wants.md). It runs in every permission mode, bypass included, where a permission request does
     * not.
     */
    public static final String OUTWARD_HOOK = "editora_outward";

    /**
     * How long the CLI waits for the {@link #OUTWARD_HOOK}'s answer, in seconds: it waits on the user's card. A day,
     * so a card left open is not let through by a timeout; a failed or timed-out callback blocks the command
     * ({@code onFailure: block}).
     */
    static final int OUTWARD_HOOK_SECONDS = 86_400;

    /**
     * The id of the PreToolUse hook callback that runs before the CLI's other tools that a session's limits name
     * ({@link com.editora.agent.AgentLimits}, C9 of docs/design/ade/objectives.md), in every permission mode.
     */
    public static final String LIMITS_HOOK = "editora_limits";

    /** The id of the PreToolUse hook callback that runs before a Read, while a session may be held from one (C11). */
    public static final String READ_HOOK = "editora_read";

    /** What the {@link #LIMITS_HOOK} matches: the web, other ways to run a command, and any MCP server's tools. */
    static final String LIMITS_TOOLS = "WebFetch|WebSearch|Monitor|PowerShell|mcp__.*";

    /**
     * The event on {@code line}, or null when it is not a JSON object (a stray line on standard output). Never
     * throws for well-formed JSON of an unknown shape: that is {@link Ignored}.
     */
    public static @Nullable Event parse(ObjectMapper m, String line) {
        JsonNode n;
        try {
            n = m.readTree(line);
        } catch (IOException e) {
            return null;
        }
        if (n == null || !n.isObject()) {
            return null;
        }
        String type = n.path("type").asText("");
        @Nullable String parent = text(n, "parent_tool_use_id");
        @Nullable String agent = text(n, "agent_id");
        return switch (type) {
            case "system" -> system(n);
            case "stream_event" ->
                streamEvent(n.path("event"), n.path("api_message_id").asText(""), parent, agent);
            case "assistant" ->
                assistant(n.path("message"), parent, agent, n.path("uuid").asText(""));
            case "user" ->
                n.path("isReplay").asBoolean(false) && !hasToolResult(n.path("message"))
                        ? new UserEcho(n.path("uuid").asText(""), parent)
                        : toolResults(
                                n.path("message"),
                                parent,
                                agent,
                                "async_launched"
                                        .equals(n.path("tool_use_result")
                                                .path("status")
                                                .asText("")),
                                n.path("uuid").asText(""));
            case "result" -> result(n);
            case "rate_limit_event" -> rateLimit(n.path("rate_limit_info"));
            case "control_request" ->
                new ControlRequest(
                        n.path("request_id").asText(""),
                        n.path("request").path("subtype").asText(""),
                        n.path("request"));
            case "control_response" -> {
                JsonNode r = n.path("response");
                yield new ControlResponse(
                        r.path("request_id").asText(""),
                        "success".equals(r.path("subtype").asText()),
                        r.path("response"),
                        r.path("error").asText(""));
            }
            default -> new Ignored(type);
        };
    }

    /**
     * A {@code rate_limit_event}'s {@code rate_limit_info}; one with no {@code status}, or with no window at all, is
     * {@link Ignored}, as the CLI drops one it cannot read. Windows come in the order the CLI lists them.
     */
    private static Event rateLimit(JsonNode info) {
        String status = info.path("status").asText("");
        if (!info.isObject() || status.isEmpty()) {
            return new Ignored("rate_limit_event");
        }
        String limiting = info.path("rateLimitType").asText("");
        List<LimitWindow> windows = new ArrayList<>();
        JsonNode unified = info.path("unifiedWindows");
        boolean complete = unified.isObject();
        if (complete) {
            for (Map.Entry<String, JsonNode> w : unified.properties()) {
                JsonNode v = w.getValue();
                if (v.isObject() && v.path("utilization").isNumber()) {
                    windows.add(new LimitWindow(
                            w.getKey(),
                            v.path("utilization").asDouble(),
                            v.path("resetsAt").asLong(0),
                            v.path("status").asText(""),
                            v.path("surpassedThreshold").isNumber()
                                    ? v.path("surpassedThreshold").asDouble()
                                    : Double.NaN));
                }
            }
        } else if (!limiting.isEmpty() && info.path("utilization").isNumber()) {
            windows.add(new LimitWindow(
                    limiting,
                    info.path("utilization").asDouble(),
                    info.path("resetsAt").asLong(0),
                    status,
                    info.path("surpassedThreshold").isNumber()
                            ? info.path("surpassedThreshold").asDouble()
                            : Double.NaN));
        }
        if (windows.isEmpty() && !complete) {
            return new Ignored("rate_limit_event");
        }
        return new RateLimit(
                status,
                limiting,
                List.copyOf(windows),
                complete,
                info.path("overageStatus").asText(""),
                info.path("isUsingOverage").asBoolean(false));
    }

    private static Event system(JsonNode n) {
        String subtype = n.path("subtype").asText("");
        String mode = n.path("permissionMode").asText("");
        if (subtype.equals("init")) {
            return new Init(n.path("session_id").asText(""), n.path("model").asText(""), mode);
        }
        if (subtype.equals("compact_boundary")) {
            JsonNode meta = n.path("compact_metadata");
            return new Compacted(
                    meta.path("trigger").asText(""), meta.path("pre_tokens").asLong(0));
        }
        if (subtype.equals("background_tasks_changed")) {
            List<BackgroundTask> tasks = new ArrayList<>();
            for (JsonNode t : n.path("tasks")) {
                tasks.add(new BackgroundTask(
                        t.path("task_id").asText(""),
                        t.path("task_type").asText(""),
                        t.path("description").asText("")));
            }
            return new BackgroundTasks(tasks);
        }
        String task = n.path("task_id").asText("");
        String toolUse = n.path("tool_use_id").asText("");
        if (subtype.equals("task_started") && !task.isEmpty() && !toolUse.isEmpty()) {
            String kind = n.path("task_type").asText("");
            if (kind.isEmpty() || kind.equals("local_agent") || n.hasNonNull("subagent_type")) {
                return new TaskStarted(
                        task,
                        toolUse,
                        n.path("description").asText(""),
                        n.path("subagent_type").asText(""),
                        n.path("is_backgrounded").asBoolean(false));
            }
        }
        if (subtype.equals("task_notification") && !task.isEmpty()) {
            return new TaskEnded(
                    task,
                    toolUse,
                    n.path("status").asText(""),
                    n.path("summary").asText(""));
        }
        return subtype.equals("status") && !mode.isEmpty() ? new ModeChanged(mode) : new Ignored("system/" + subtype);
    }

    private static Event streamEvent(JsonNode e, String apiMessageId, @Nullable String parent, @Nullable String agent) {
        String kind = e.path("type").asText("");
        if (kind.equals("content_block_delta")) {
            JsonNode d = e.path("delta");
            return switch (d.path("type").asText("")) {
                case "text_delta" -> new Delta(apiMessageId, d.path("text").asText(""), false, parent, agent);
                case "thinking_delta" ->
                    new Delta(apiMessageId, d.path("thinking").asText(""), true, parent, agent);
                default -> new Ignored("stream_event/" + kind);
            };
        }
        if (kind.equals("message_delta") && parent == null) {
            return new MessageUsage(
                    usage(e.path("usage")), e.path("delta").path("stop_reason").asText(""));
        }
        return new Ignored("stream_event/" + kind);
    }

    private static Event assistant(JsonNode msg, @Nullable String parent, @Nullable String agent, String uuid) {
        List<Block> blocks = new ArrayList<>();
        for (JsonNode b : msg.path("content")) {
            switch (b.path("type").asText("")) {
                case "text" -> blocks.add(new Text(b.path("text").asText("")));
                case "thinking" -> blocks.add(new Thinking(b.path("thinking").asText("")));
                case "tool_use" ->
                    blocks.add(
                            new ToolUse(b.path("id").asText(""), b.path("name").asText(""), b.path("input")));
                default -> {} // redacted thinking, server tools: nothing to show
            }
        }
        return new Assistant(
                msg.path("id").asText(""), msg.path("model").asText(""), List.copyOf(blocks), parent, agent, uuid);
    }

    /** Whether a user message carries a tool's result: the CLI's own line, never an echoed prompt. */
    private static boolean hasToolResult(JsonNode msg) {
        for (JsonNode b : msg.path("content")) {
            if ("tool_result".equals(b.path("type").asText())) {
                return true;
            }
        }
        return false;
    }

    private static Event toolResults(
            JsonNode msg, @Nullable String parent, @Nullable String agent, boolean launched, String uuid) {
        JsonNode content = msg.path("content");
        if (!content.isArray()) {
            return new Ignored("user"); // a replayed prompt
        }
        List<ToolResult> results = new ArrayList<>();
        for (JsonNode b : content) {
            if ("tool_result".equals(b.path("type").asText())) {
                results.add(new ToolResult(
                        b.path("tool_use_id").asText(""),
                        contentText(b.path("content")),
                        b.path("is_error").asBoolean(false),
                        contentImages(b.path("content"))));
            }
        }
        return results.isEmpty()
                ? new Ignored("user")
                : new ToolResults(List.copyOf(results), parent, agent, launched, uuid);
    }

    /** A tool result's text: a string, or the text blocks of a block list joined (images are left out). */
    static String contentText(JsonNode content) {
        if (content.isTextual()) {
            return content.asText();
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode b : content) {
            if ("text".equals(b.path("type").asText())) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(b.path("text").asText(""));
            }
        }
        return sb.toString();
    }

    /**
     * A tool result's pictures: its {@code image} blocks, as the Messages API writes them ({@code {"type": "image",
     * "source": {"type": "base64", "media_type": …, "data": …}}}) or as an MCP server returned them ({@code {"type":
     * "image", "mimeType": …, "data": …}}, Editora's own {@code browser_screenshot}). A picture given by URL is left
     * out: nothing is fetched.
     */
    static List<Image> contentImages(JsonNode content) {
        if (!content.isArray()) {
            return List.of();
        }
        List<Image> out = new ArrayList<>();
        for (JsonNode b : content) {
            if (!"image".equals(b.path("type").asText())) {
                continue;
            }
            JsonNode source = b.path("source");
            String mime;
            String data;
            if (source.isObject()) {
                if (!"base64".equals(source.path("type").asText())) {
                    continue;
                }
                mime = source.path("media_type").asText("");
                data = source.path("data").asText("");
            } else {
                mime = b.path("mimeType").asText("");
                data = b.path("data").asText("");
            }
            if (!mime.isEmpty() && !data.isEmpty()) {
                out.add(new Image(mime, data));
            }
        }
        return out;
    }

    private static Event result(JsonNode n) {
        List<String> errors = new ArrayList<>();
        for (JsonNode e : n.path("errors")) {
            errors.add(e.isTextual() ? e.asText() : e.toString());
        }
        return new Result(
                n.path("subtype").asText(""),
                n.path("is_error").asBoolean(false),
                n.path("result").asText(""),
                n.path("session_id").asText(""),
                n.path("terminal_reason").asText(""),
                n.path("api_error_status").asInt(0),
                usage(n.path("usage")),
                List.copyOf(errors),
                n.path("origin").path("kind").asText(""),
                userMessageUuids(n));
    }

    /**
     * The user messages a {@code result} answers: its {@code user_message_uuids}, else its {@code user_message_uuid};
     * none when it names none (a CLI that was given no uuids, or an older one).
     */
    private static List<String> userMessageUuids(JsonNode n) {
        List<String> out = new ArrayList<>();
        for (JsonNode u : n.path("user_message_uuids")) {
            if (u.isTextual() && !u.asText().isBlank()) {
                out.add(u.asText());
            }
        }
        String one = n.path("user_message_uuid").asText("");
        if (out.isEmpty() && !one.isBlank()) {
            out.add(one);
        }
        return List.copyOf(out);
    }

    private static Usage usage(JsonNode u) {
        if (!u.isObject()) {
            return Usage.NONE;
        }
        return new Usage(
                u.path("input_tokens").asLong(0),
                u.path("output_tokens").asLong(0),
                u.path("cache_read_input_tokens").asLong(0),
                u.path("cache_creation_input_tokens").asLong(0));
    }

    private static @Nullable String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() || v.asText("").isEmpty() ? null : v.asText();
    }

    /**
     * Whether {@code text} is the CLI saying it has no valid sign-in ("Not logged in · Please run /login", "Invalid API
     * key", an expired OAuth token). Pure.
     */
    public static boolean looksSignedOut(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        return t.contains("please run /login")
                || t.contains("not logged in")
                || t.contains("invalid api key")
                || t.contains("oauth token has expired")
                || t.contains("authentication_error");
    }

    // --- what Editora writes ------------------------------------------------------------------------------

    /** A user message: the prompt of a turn. */
    public static String userMessage(ObjectMapper m, String text) {
        ArrayNode content = m.createArrayNode();
        content.addObject().put("type", "text").put("text", text);
        return userMessage(m, content);
    }

    /** A user message of content blocks ({@code text} and {@code image}, as the Messages API takes them). */
    public static String userMessage(ObjectMapper m, ArrayNode content) {
        return userMessage(m, content, null);
    }

    /**
     * A user message of content blocks, named {@code uuid} (null: the CLI names it): the CLI keeps the message under
     * that uuid in its session, echoes it with it, and lists it in the {@code result} of the turn that answers it.
     */
    public static String userMessage(ObjectMapper m, ArrayNode content, @Nullable String uuid) {
        ObjectNode n = m.createObjectNode().put("type", "user");
        if (uuid != null) {
            n.put("uuid", uuid);
        }
        n.putObject("message").put("role", "user").set("content", content);
        return n.toString();
    }

    /** The image types the CLI takes as {@code image} blocks. */
    public static boolean imageType(String mimeType) {
        return switch (mimeType) {
            case "image/png", "image/jpeg", "image/gif", "image/webp" -> true;
            default -> false;
        };
    }

    /** An {@code image} block of base64 {@code data}. */
    public static ObjectNode image(ObjectMapper m, String mimeType, String data) {
        ObjectNode n = m.createObjectNode().put("type", "image");
        n.putObject("source").put("type", "base64").put("media_type", mimeType).put("data", data);
        return n;
    }

    /** A control request of ours; {@code request} carries its {@code subtype} and fields. */
    public static String controlRequest(ObjectMapper m, String requestId, ObjectNode request) {
        ObjectNode n = m.createObjectNode().put("type", "control_request").put("request_id", requestId);
        n.set("request", request);
        return n.toString();
    }

    /**
     * {@code initialize}, registering {@link #BEFORE_WRITE_HOOK} before every {@link #WRITE_TOOLS} call,
     * {@link #OUTWARD_HOOK} before every Bash call, {@link #LIMITS_HOOK} before {@link #LIMITS_TOOLS} and, while objectives
     * are switched on, {@link #READ_HOOK} before every Read.
     */
    public static ObjectNode initialize(ObjectMapper m) {
        return initialize(m, false);
    }

    /**
     * {@code initialize}, and with {@code subagentText} {@code forwardSubagentText}: a subagent's text and thinking
     * are sent too, not only its tool calls (what {@code --forward-subagent-text} does). A field, not the flag: a CLI
     * too old to know it leaves an unknown field out, where it refuses an unknown flag and does not start.
     */
    public static ObjectNode initialize(ObjectMapper m, boolean subagentText) {
        ObjectNode r = m.createObjectNode().put("subtype", "initialize");
        ArrayNode pre = r.putObject("hooks").putArray("PreToolUse");
        ObjectNode hook = pre.addObject();
        hook.put("matcher", String.join("|", WRITE_TOOLS));
        hook.putArray("hookCallbackIds").add(BEFORE_WRITE_HOOK);
        ObjectNode outward = pre.addObject();
        outward.put("matcher", "Bash");
        outward.putArray("hookCallbackIds").add(OUTWARD_HOOK);
        outward.put("timeout", OUTWARD_HOOK_SECONDS);
        outward.put("onFailure", "block"); // a callback that fails or times out never lets the command through
        ObjectNode limits = pre.addObject();
        limits.put("matcher", LIMITS_TOOLS);
        limits.putArray("hookCallbackIds").add(LIMITS_HOOK);
        limits.put("onFailure", "block"); // as the outward hook: what could not be checked is not let through
        if (com.editora.agent.AgentLimits.readsHeld()) { // C11: a file left out of its objective
            ObjectNode read = pre.addObject();
            read.put("matcher", "Read");
            read.putArray("hookCallbackIds").add(READ_HOOK);
        }
        if (subagentText) {
            r.put("forwardSubagentText", true);
        }
        return r;
    }

    /** The answer to the CLI's control request {@code requestId}. */
    public static String controlSuccess(ObjectMapper m, String requestId, ObjectNode response) {
        ObjectNode n = m.createObjectNode().put("type", "control_response");
        ObjectNode r = n.putObject("response").put("subtype", "success").put("request_id", requestId);
        r.set("response", response);
        return n.toString();
    }

    /** A refusal of the CLI's control request {@code requestId}, saying why. */
    public static String controlError(ObjectMapper m, String requestId, String error) {
        ObjectNode n = m.createObjectNode().put("type", "control_response");
        n.putObject("response")
                .put("subtype", "error")
                .put("request_id", requestId)
                .put("error", error);
        return n.toString();
    }

    /** {@code can_use_tool} allowed, the input unchanged; {@code rules} (may be null) are kept for the session. */
    public static ObjectNode allow(ObjectMapper m, JsonNode input, @Nullable JsonNode rules) {
        ObjectNode r = m.createObjectNode().put("behavior", "allow");
        r.set("updatedInput", input);
        if (rules != null && rules.isArray() && !rules.isEmpty()) {
            r.set("updatedPermissions", rules);
        }
        return r;
    }

    /**
     * {@code AskUserQuestion}'s {@code input} with the user's {@code answers} added ({@code answers}: question text to
     * answer), as Claude Code takes them back in {@code updatedInput}.
     */
    public static ObjectNode withAnswers(ObjectMapper m, JsonNode input, Map<String, String> answers) {
        ObjectNode out = input.isObject() ? ((ObjectNode) input).deepCopy() : m.createObjectNode();
        ObjectNode a = out.putObject("answers");
        answers.forEach(a::put);
        return out;
    }

    /** {@code can_use_tool} refused, with what the model is told. {@code interrupt} also ends the turn. */
    public static ObjectNode deny(ObjectMapper m, String message, boolean interrupt) {
        return m.createObjectNode()
                .put("behavior", "deny")
                .put("message", message)
                .put("interrupt", interrupt);
    }

    /** The {@link #BEFORE_WRITE_HOOK}'s answer: go on ({@code refusal} null) or refuse the tool call, saying why. */
    public static ObjectNode hookAnswer(ObjectMapper m, @Nullable String refusal) {
        ObjectNode r = m.createObjectNode().put("continue", true);
        if (refusal != null) {
            r.putObject("hookSpecificOutput")
                    .put("hookEventName", "PreToolUse")
                    .put("permissionDecision", "deny")
                    .put("permissionDecisionReason", refusal);
        }
        return r;
    }

    /**
     * A PreToolUse hook's answer that decides the call: {@code allow} (runs it without the CLI's own permission
     * check, in every mode) or {@code deny}, with {@code reason} (what the model is told for a deny).
     */
    public static ObjectNode hookDecision(ObjectMapper m, boolean allow, String reason) {
        ObjectNode r = m.createObjectNode().put("continue", true);
        r.putObject("hookSpecificOutput")
                .put("hookEventName", "PreToolUse")
                .put("permissionDecision", allow ? "allow" : "deny")
                .put("permissionDecisionReason", reason);
        return r;
    }

    /**
     * The permission rules the CLI suggested for "always allow", kept for this session only: a suggestion would
     * otherwise be written into the project's or the user's Claude settings. Only {@code addRules} suggestions that
     * allow are kept: "Allow for this chat" names those rules ({@link #ruleNames}), and nothing else (a folder added
     * to the session, a mode change, a rule removed or replaced) is granted without being shown. Null when none.
     */
    public static @Nullable JsonNode sessionRules(ObjectMapper m, JsonNode suggestions) {
        if (!suggestions.isArray() || suggestions.isEmpty()) {
            return null;
        }
        var out = m.createArrayNode();
        for (JsonNode s : suggestions) {
            if (allowRules(s)) {
                ObjectNode copy = ((ObjectNode) s).deepCopy();
                copy.put("destination", "session");
                out.add(copy);
            }
        }
        return out.isEmpty() ? null : out;
    }

    /** True for a suggestion that adds allow rules: the only kind {@link #sessionRules} forwards. */
    private static boolean allowRules(JsonNode s) {
        return s.isObject()
                && "addRules".equals(s.path("type").asText())
                && "allow".equals(s.path("behavior").asText())
                && s.path("rules").isArray()
                && !s.path("rules").isEmpty();
    }

    /**
     * The rules {@link #sessionRules} keeps, as Claude Code writes them: {@code Bash(git log:*)}, or the bare tool
     * name for a rule with no content. Empty when there are none.
     */
    public static List<String> ruleNames(JsonNode suggestions) {
        List<String> names = new ArrayList<>();
        for (JsonNode s : suggestions) {
            if (!allowRules(s)) {
                continue;
            }
            for (JsonNode rule : s.path("rules")) {
                String tool = rule.path("toolName").asText("");
                String content = rule.path("ruleContent").asText("");
                if (!tool.isBlank()) {
                    names.add(content.isBlank() ? tool : tool + "(" + content + ")");
                }
            }
        }
        return names;
    }

    /** {@code names} joined for a button: the first two, each cut at 60 characters, then how many more. Pure. */
    public static String shortList(List<String> names) {
        String shown = String.join(
                ", ",
                names.subList(0, Math.min(2, names.size())).stream()
                        .map(n -> n.length() <= 60 ? n : n.substring(0, 59) + "…")
                        .toList());
        return names.size() <= 2 ? shown : shown + " +" + (names.size() - 2);
    }
}
