package com.editora.agent;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * Pure JSON payload builders + parsers for the <a href="https://agentclientprotocol.com">Agent Client
 * Protocol</a> (ACP) — JSON-RPC 2.0 over the agent process's stdio, newline-delimited. {@link AcpClient}
 * does the process/thread work; everything here is side-effect-free and unit-tested. JSON is mapped by
 * hand (Jackson tree API, never reflection on {@code agent} types), so the package needs no
 * {@code module-info opens}.
 */
public final class AcpJson {

    /** The ACP protocol major version this client speaks. */
    public static final int PROTOCOL_VERSION = 1;

    /** JSON-RPC error code: method not found. */
    public static final int METHOD_NOT_FOUND = -32601;
    /** JSON-RPC error code: internal error (a client-side handler threw). */
    public static final int INTERNAL_ERROR = -32603;

    /** The answer to a request its sender withdrew with {@code $/cancel_request} (as LSP's). */
    public static final int REQUEST_CANCELLED = -32800;

    /** The notification that withdraws a request not answered yet, either way ({@code params.requestId}). */
    public static final String CANCEL_REQUEST = "$/cancel_request";

    private AcpJson() {}

    // --- envelopes ----------------------------------------------------------------------------------

    public static ObjectNode request(ObjectMapper m, long id, String method, JsonNode params) {
        ObjectNode n = envelope(m, method, params);
        n.put("id", id);
        return n;
    }

    public static ObjectNode notification(ObjectMapper m, String method, JsonNode params) {
        return envelope(m, method, params);
    }

    public static ObjectNode response(ObjectMapper m, JsonNode id, @Nullable JsonNode result) {
        ObjectNode n = m.createObjectNode();
        n.put("jsonrpc", "2.0");
        n.set("id", id);
        n.set("result", result == null ? m.nullNode() : result);
        return n;
    }

    public static ObjectNode errorResponse(ObjectMapper m, JsonNode id, int code, String message) {
        ObjectNode n = m.createObjectNode();
        n.put("jsonrpc", "2.0");
        n.set("id", id);
        ObjectNode err = m.createObjectNode();
        err.put("code", code);
        err.put("message", message == null ? "" : message);
        n.set("error", err);
        return n;
    }

    private static ObjectNode envelope(ObjectMapper m, String method, JsonNode params) {
        ObjectNode n = m.createObjectNode();
        n.put("jsonrpc", "2.0");
        n.put("method", method);
        if (params != null) {
            n.set("params", params);
        }
        return n;
    }

    // --- request params -----------------------------------------------------------------------------

    /** {@code initialize}: our protocol version + the client capabilities we serve (fs read/write). */
    public static ObjectNode initializeParams(ObjectMapper m) {
        return initializeParams(m, false);
    }

    /**
     * {@code initialize}, and with {@code subagents} the opt-in to ACP's subagent (child) sessions
     * ({@code clientCapabilities.subagents: {}}): the agent may then announce children with {@code subagent_update}
     * and send their updates and permission requests under their own ids (docs/ade-side-sessions.md, part A).
     * {@code clientCapabilities.plan: {}} says Editora shows {@code plan_update} and {@code plan_removed}
     * (unstable in v1, docs/ade-acp-v2.md): an agent such as codex-acp then sends a plan it writes as a plan, not
     * as its reply.
     */
    public static ObjectNode initializeParams(ObjectMapper m, boolean subagents) {
        ObjectNode fs = m.createObjectNode();
        fs.put("readTextFile", true);
        fs.put("writeTextFile", true);
        ObjectNode caps = m.createObjectNode();
        caps.set("fs", fs);
        // Forms the agent asks the user to fill in: shown as a question card (AcpElicitation). Not URL mode yet: an
        // agent that would open a page asks with a permission request instead.
        caps.putObject("elicitation").putObject("form");
        if (subagents) {
            caps.putObject("subagents");
        }
        caps.putObject("plan");
        ObjectNode p = m.createObjectNode();
        p.put("protocolVersion", PROTOCOL_VERSION);
        p.set("clientCapabilities", caps);
        return p;
    }

    /** {@code session/new}: the working directory (absolute) + no client-provided MCP servers. */
    public static ObjectNode newSessionParams(ObjectMapper m, String cwd) {
        return newSessionParams(m, cwd, List.of());
    }

    /**
     * An MCP server the client gives the agent: started by the agent as {@code command args} over stdio, with
     * {@code env} added to its environment (ACP's {@code env} list; an ADE chat's token goes there, never in
     * {@code args}, which any local user can read).
     */
    public record McpServer(String name, String command, List<String> args, java.util.Map<String, String> env) {

        public McpServer {
            args = List.copyOf(args);
            env = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(env));
        }

        /** A server started with no variables of its own. */
        public McpServer(String name, String command, List<String> args) {
            this(name, command, args, java.util.Map.of());
        }

        /** This server with {@code name}={@code value} added to its environment. */
        public McpServer withEnv(String name, String value) {
            java.util.Map<String, String> more = new java.util.LinkedHashMap<>(env);
            more.put(name, value);
            return new McpServer(this.name, command, args, more);
        }
    }

    /** {@code session/new} with {@code servers} for the agent to start (ACP's stdio {@code McpServer}s). */
    public static ObjectNode newSessionParams(ObjectMapper m, String cwd, List<McpServer> servers) {
        ObjectNode p = m.createObjectNode();
        p.put("cwd", cwd);
        p.set("mcpServers", mcpServers(m, servers));
        return p;
    }

    /**
     * {@code params} with {@code folders} (absolute) as {@code additionalDirectories}: more folders the session works
     * in beside its {@code cwd} (G16). Editora's Claude Code adapter passes each as {@code --add-dir}; an agent that does
     * not know the field ignores it. Nothing is added for none. Returns {@code params}.
     */
    public static ObjectNode withAdditionalDirectories(ObjectNode params, List<String> folders) {
        if (!folders.isEmpty()) {
            ArrayNode dirs = params.putArray(ADDITIONAL_DIRECTORIES);
            folders.forEach(dirs::add);
        }
        return params;
    }

    /**
     * Editora's ACP extension method (an underscore name, as ACP keeps those for extensions) that asks a session's
     * agent for its MCP servers and their state (G17): {@code {sessionId}} → {@code {mcpServers: [{name, status,
     * error?, scope?}]}}, the Claude Code CLI's own {@code mcp_status} answer. An agent that does not know it answers
     * "method not found".
     */
    public static final String MCP_STATUS = "_editora/mcp_status";

    /**
     * Editora's ACP extension method that turns one of the session's MCP servers off or on (G17): {@code {sessionId,
     * serverName, enabled}}. The Claude Code CLI's {@code mcp_toggle}, which it keeps per folder, for every later
     * session there too.
     */
    public static final String MCP_TOGGLE = "_editora/mcp_toggle";

    /** The session parameter that names more folders than {@code cwd} ({@link #withAdditionalDirectories}). */
    public static final String ADDITIONAL_DIRECTORIES = "additionalDirectories";

    private static ArrayNode mcpServers(ObjectMapper m, List<McpServer> servers) {
        ArrayNode arr = m.createArrayNode();
        for (McpServer s : servers) {
            ObjectNode o = arr.addObject();
            o.put("name", s.name());
            o.put("command", s.command());
            ArrayNode args = o.putArray("args");
            s.args().forEach(args::add);
            ArrayNode env = o.putArray("env");
            s.env().forEach((k, v) -> env.addObject().put("name", k).put("value", v));
        }
        return arr;
    }

    /** {@code session/resume}: the session id to reopen, its working directory (absolute), + no
     *  client-provided MCP servers. The adapter finds the on-disk transcript by id, so a fresh process
     *  can resume a session created by an already-exited one. */
    public static ObjectNode resumeSessionParams(ObjectMapper m, String sessionId, String cwd) {
        return resumeSessionParams(m, sessionId, cwd, List.of());
    }

    /** {@code session/resume} with {@code servers} for the agent to start. */
    public static ObjectNode resumeSessionParams(
            ObjectMapper m, String sessionId, String cwd, List<McpServer> servers) {
        ObjectNode p = m.createObjectNode();
        p.put("sessionId", sessionId);
        p.put("cwd", cwd);
        p.set("mcpServers", mcpServers(m, servers));
        return p;
    }

    /** The key of Editora's own facts in an ACP {@code _meta} (a message's uuid, a fork, a rewind). */
    public static final String EDITORA = "editora";

    /** The {@code sessionUpdate} of Editora's message mark ({@link UpdateKind#MESSAGE_MARK}). */
    public static final String MESSAGE_UPDATE = "_editora_message";

    /**
     * The {@code sessionUpdate} of Editora's compaction mark ({@link UpdateKind#COMPACTED}): the agent compacted its
     * context. {@code trigger} is {@code auto} or {@code manual} ({@code /compact}), {@code preTokens} what the context
     * held before, 0 when not known (docs/ade-transcript.md, "Compacted").
     */
    public static final String COMPACTED_UPDATE = "_editora_compacted";

    /**
     * The {@code sessionUpdate} of Editora's background mark ({@link UpdateKind#BACKGROUND}): what the agent runs with
     * no prompt's turn of the client's. {@code shells} is how many background commands (a {@code Bash} run in the
     * background, a monitor) still run, {@code ownTurn} whether the agent runs a turn it started itself (a background
     * command or subagent ended, and the agent tells the model). Sent when either changes; never kept with the
     * transcript, so a reopened chat starts with none.
     */
    public static final String BACKGROUND_UPDATE = "_editora_background";

    /** Editora's method that writes a message to a running turn (the Claude Code CLI agent's). */
    public static final String STEER = "_editora/session/steer";

    /** Editora's method that rewinds a session's conversation (the Claude Code CLI agent's). */
    public static final String REWIND = "_editora/session/rewind";

    /** {@code params} with {@code _meta.editora.<key>} set to {@code value}: {@code params} itself. */
    public static ObjectNode withEditora(ObjectNode params, String key, JsonNode value) {
        ObjectNode meta = params.has("_meta") && params.get("_meta").isObject()
                ? (ObjectNode) params.get("_meta")
                : params.putObject("_meta");
        ObjectNode editora = meta.has(EDITORA) && meta.get(EDITORA).isObject()
                ? (ObjectNode) meta.get(EDITORA)
                : meta.putObject(EDITORA);
        editora.set(key, value);
        return params;
    }

    /** {@code session/prompt}: one text content block. */
    public static ObjectNode promptParams(ObjectMapper m, String sessionId, String text) {
        return promptParams(m, sessionId, text, List.of(), false);
    }

    /**
     * Something sent with a prompt: a file the agent can read ({@code text} null: a {@code resource_link}), or text the
     * editor has that the agent cannot read itself (problems, a diff, a selection).
     *
     * @param uri what it is, a {@code file:} URI for a file (with {@code #L12} for a line)
     * @param name how it is named to the agent
     */
    public record Attachment(
            String uri,
            String name,
            @Nullable String text,
            @Nullable String mimeType,
            @Nullable String data) {

        public Attachment(String uri, String name, @Nullable String text) {
            this(uri, name, text, null, null);
        }

        /** An image the user attached: its bytes, base64, sent as an {@code image} block. */
        public static Attachment image(String uri, String name, String mimeType, String base64) {
            return new Attachment(uri, name, null, mimeType, base64);
        }

        public boolean isImage() {
            return data != null;
        }
    }

    /**
     * {@code session/prompt}: the text, then each attachment. Text an agent cannot take as an embedded
     * {@code resource} ({@code embedded} false: its {@code promptCapabilities.embeddedContext} is not set) is sent as
     * a text block, which every agent takes.
     */
    public static ObjectNode promptParams(
            ObjectMapper m, String sessionId, String text, List<Attachment> attachments, boolean embedded) {
        ArrayNode prompt = m.createArrayNode();
        prompt.addObject().put("type", "text").put("text", text);
        for (Attachment a : attachments) {
            if (a.isImage()) {
                prompt.addObject()
                        .put("type", "image")
                        .put("mimeType", a.mimeType())
                        .put("data", a.data())
                        .put("uri", a.uri());
            } else if (a.text() == null) {
                prompt.addObject()
                        .put("type", "resource_link")
                        .put("uri", a.uri())
                        .put("name", a.name());
            } else if (embedded) {
                prompt.addObject()
                        .put("type", "resource")
                        .putObject("resource")
                        .put("uri", a.uri())
                        .put("mimeType", "text/plain")
                        .put("text", a.text());
            } else {
                prompt.addObject()
                        .put("type", "text")
                        .put(
                                "text",
                                "<attached name=\"" + a.name() + "\" uri=\"" + a.uri() + "\">\n" + a.text()
                                        + "\n</attached>");
            }
        }
        ObjectNode p = m.createObjectNode();
        p.put("sessionId", sessionId);
        p.set("prompt", prompt);
        return p;
    }

    /** {@code session/cancel} (a notification). */
    public static ObjectNode cancelParams(ObjectMapper m, String sessionId) {
        ObjectNode p = m.createObjectNode();
        p.put("sessionId", sessionId);
        return p;
    }

    /** {@code session/set_model}. */
    public static ObjectNode setModelParams(ObjectMapper m, String sessionId, String modelId) {
        ObjectNode p = m.createObjectNode();
        p.put("sessionId", sessionId);
        p.put("modelId", modelId);
        return p;
    }

    /** {@code session/set_mode}. */
    public static ObjectNode setModeParams(ObjectMapper m, String sessionId, String modeId) {
        ObjectNode p = m.createObjectNode();
        p.put("sessionId", sessionId);
        p.put("modeId", modeId);
        return p;
    }

    /**
     * {@code session/request_permission} response: the user picked {@code optionId}, or cancelled (null). An answered
     * question ({@link AcpQuestions#answered}) is its option with the answers in {@code _meta}.
     */
    public static ObjectNode permissionOutcome(ObjectMapper m, @Nullable String optionId) {
        ObjectNode outcome = m.createObjectNode();
        if (optionId == null) {
            outcome.put("outcome", "cancelled");
        } else {
            outcome.put("outcome", "selected");
            AcpQuestions.putOption(m, outcome, optionId);
        }
        ObjectNode r = m.createObjectNode();
        r.set("outcome", outcome);
        return r;
    }

    // --- incoming parsing ---------------------------------------------------------------------------

    /** The kinds of {@code session/update} notification this client surfaces. */
    public enum UpdateKind {
        /** Streaming assistant text ({@code agent_message_chunk}). */
        AGENT_MESSAGE,
        /** Streaming reasoning text ({@code agent_thought_chunk}). */
        AGENT_THOUGHT,
        /** A user prompt replayed while a chat is loaded ({@code user_message_chunk}). */
        USER_MESSAGE,
        /** A tool call started ({@code tool_call}) — {@code text} is its title. */
        TOOL_CALL,
        /** A tool call changed state ({@code tool_call_update}) — {@code text} is the new status. */
        TOOL_CALL_UPDATE,
        /** The agent published/updated its plan — {@code text} is the flattened entries, {@code planEntries}
         *  the structured form (status per entry). */
        PLAN,
        /**
         * The agent wrote or rewrote plan {@code planId} as Markdown ({@code plan_update} with a {@code markdown} or
         * {@code file} plan, unstable in v1): {@code text} is the whole plan, which replaces the one before.
         */
        PLAN_TEXT,
        /** The agent took plan {@code planId} back ({@code plan_removed}, unstable in v1). */
        PLAN_REMOVED,
        /** The session's mode changed ({@code current_mode_update}) — {@code text} is the new mode id. */
        MODE_CHANGED,
        /**
         * A subagent (child session) was announced or changed ({@code subagent_update}) — {@code subagent} is the
         * patch, {@code text} the child's id.
         */
        SUBAGENT,
        /**
         * Editora's own ({@code _editora_message}): the uuid ({@code text}) of a message of the agent's conversation
         * just shown, where a rewind of the conversation may resume (docs/ade-sessions.md, "Rewinding the conversation").
         */
        MESSAGE_MARK,
        /**
         * Editora's own ({@code _editora_compacted}): the agent compacted its context. {@code text} is
         * {@link Compacted#text}: how and from how many tokens ({@link Compacted#of} reads it back).
         */
        COMPACTED,
        /**
         * Editora's own ({@code _editora_background}): what the agent runs with no prompt's turn of the client's.
         * {@code text} is {@link Background#text} ({@link Background#of} reads it back).
         */
        BACKGROUND,
        /** Anything unrecognized (forward-compatible: ignored by the UI). */
        OTHER
    }

    /**
     * A {@code usage_update}: the tokens the session's context holds ({@code used}) out of its window ({@code size},
     * 0 when unknown), what the session has cost so far ({@code costAmount}, null when the agent does not know), and
     * the parts the context comes to ({@code parts}, empty when the agent does not say; Editora's own extension,
     * {@code _meta.editora.context}).
     */
    public record Usage(long used, long size, @Nullable Double costAmount, String currency, List<ContextPart> parts) {
        public Usage {
            parts = List.copyOf(parts);
        }

        /** A usage update that does not break the context down. */
        public Usage(long used, long size, @Nullable Double costAmount, String currency) {
            this(used, size, costAmount, currency, List.of());
        }
    }

    /**
     * One part of a session's context: its {@code id} ({@code system_prompt}, {@code system_tools}, {@code messages},
     * {@code free_space}, …), the agent's own {@code name} for it, its {@code tokens}, and its {@code kind}:
     * {@link #USED}, {@link #DEFERRED} (loaded only when asked for: it takes no room), {@link #BUFFER} (kept free for
     * compaction) or {@link #FREE}.
     */
    public record ContextPart(String id, String name, long tokens, String kind) {
        public static final String USED = "used";
        public static final String DEFERRED = "deferred";
        public static final String BUFFER = "buffer";
        public static final String FREE = "free";
    }

    /** Reads a {@code usage_update} update object. */
    public static Usage parseUsage(JsonNode update) {
        JsonNode cost = update.path("cost");
        Double amount = cost.path("amount").isNumber() ? cost.path("amount").asDouble() : null;
        List<ContextPart> parts = new ArrayList<>();
        for (JsonNode p : update.path("_meta").path("editora").path("context")) {
            String id = p.path("id").asText("");
            long tokens = p.path("tokens").asLong(0);
            if (!id.isBlank() && tokens > 0) {
                parts.add(new ContextPart(
                        id, p.path("name").asText(id), tokens, p.path("kind").asText(ContextPart.USED)));
            }
        }
        return new Usage(
                update.path("used").asLong(0),
                update.path("size").asLong(0),
                amount,
                cost.path("currency").asText("USD"),
                parts);
    }

    /**
     * A compaction an agent reported ({@link UpdateKind#COMPACTED}): {@code trigger} is {@code auto}, {@code manual} or
     * "" when not said; {@code preTokens} what the context held before, 0 when not known.
     */
    public record Compacted(String trigger, long preTokens) {
        public Compacted {
            trigger = trigger == null ? "" : trigger.strip();
            preTokens = Math.max(0, preTokens);
        }

        /** How it travels as an update's {@code text}: {@code trigger:preTokens}. */
        public String text() {
            return trigger + ":" + preTokens;
        }

        /** Reads {@link #text} back; anything else is a compaction of no known kind or size. Pure. */
        public static Compacted of(String text) {
            int colon = text.lastIndexOf(':');
            if (colon < 0) {
                return new Compacted(text, 0);
            }
            long tokens;
            try {
                tokens = Long.parseLong(text.substring(colon + 1).strip());
            } catch (NumberFormatException e) {
                tokens = 0;
            }
            return new Compacted(text.substring(0, colon), tokens);
        }

        /** The {@code _editora_compacted} update for this compaction. */
        public ObjectNode toUpdate(ObjectMapper m) {
            return m.createObjectNode()
                    .put("sessionUpdate", COMPACTED_UPDATE)
                    .put("trigger", trigger)
                    .put("preTokens", preTokens);
        }
    }

    /**
     * What an agent runs with no prompt's turn of the client's ({@link #BACKGROUND_UPDATE}): {@code shells} background
     * commands, and a turn of its own when {@code ownTurn}.
     */
    public record Background(int shells, boolean ownTurn) {
        public Background {
            shells = Math.max(0, shells);
        }

        /** Nothing running in the background. */
        public static final Background NONE = new Background(0, false);

        /** Whether anything runs: a background command, or a turn of the agent's own. */
        public boolean active() {
            return shells > 0 || ownTurn;
        }

        /** How it travels as an update's {@code text}: {@code shells:ownTurn}. */
        public String text() {
            return shells + ":" + ownTurn;
        }

        /** Reads {@link #text} back; anything else is {@link #NONE}. Pure. */
        public static Background of(String text) {
            int colon = text.indexOf(':');
            if (colon < 0) {
                return NONE;
            }
            try {
                return new Background(
                        Integer.parseInt(text.substring(0, colon).strip()),
                        Boolean.parseBoolean(text.substring(colon + 1).strip()));
            } catch (NumberFormatException e) {
                return NONE;
            }
        }

        /** The {@code _editora_background} update that says it. */
        public ObjectNode toUpdate(ObjectMapper m) {
            return m.createObjectNode()
                    .put("sessionUpdate", BACKGROUND_UPDATE)
                    .put("shells", shells)
                    .put("ownTurn", ownTurn);
        }
    }

    /** One parsed {@code session/update} notification. {@code planEntries} is non-empty only for
     *  {@link UpdateKind#PLAN}; {@code sessionId} is null when the agent's notification named none. {@code input} is
     *  a tool call's arguments ({@code rawInput}) as a short fingerprint, the same for the same arguments: what tells
     *  the ADE's {@link LoopWatch} one call from another (null when the update carried none); {@code planId} names the
     *  plan of a {@code plan_update} or {@code plan_removed}, null for any other. */
    public record Update(
            @Nullable String sessionId,
            UpdateKind kind,
            String text,
            List<PlanEntry> planEntries,
            @Nullable ToolCall toolCall,
            @Nullable SubagentPatch subagent,
            @Nullable String childSession,
            @Nullable String messageId,
            boolean duringTurn,
            @Nullable String input,
            @Nullable String planId) {

        /** An update that carries no tool call arguments and no plan. */
        public Update(
                @Nullable String sessionId,
                UpdateKind kind,
                String text,
                List<PlanEntry> planEntries,
                @Nullable ToolCall toolCall,
                @Nullable SubagentPatch subagent,
                @Nullable String childSession,
                @Nullable String messageId,
                boolean duringTurn) {
            this(
                    sessionId,
                    kind,
                    text,
                    planEntries,
                    toolCall,
                    subagent,
                    childSession,
                    messageId,
                    duringTurn,
                    null,
                    null);
        }

        /**
         * An update with no message id: {@code messageId} is the uuid Editora gave a replayed prompt
         * ({@code _meta.editora.messageId}), and {@code duringTurn} says it was sent while a turn ran.
         */
        public Update(
                @Nullable String sessionId,
                UpdateKind kind,
                String text,
                List<PlanEntry> planEntries,
                @Nullable ToolCall toolCall,
                @Nullable SubagentPatch subagent,
                @Nullable String childSession) {
            this(sessionId, kind, text, planEntries, toolCall, subagent, childSession, null, false);
        }

        public Update(@Nullable String sessionId, UpdateKind kind, String text, List<PlanEntry> planEntries) {
            this(sessionId, kind, text, planEntries, null);
        }

        public Update(
                @Nullable String sessionId,
                UpdateKind kind,
                String text,
                List<PlanEntry> planEntries,
                @Nullable ToolCall toolCall) {
            this(sessionId, kind, text, planEntries, toolCall, null, null);
        }
    }

    /**
     * A {@code subagent_update}: the child session {@code sessionId} announced, or patched. A null field is one the
     * update left out (unchanged); {@code stateGiven} says whether it carried {@code state} at all (null: cleared,
     * so the child's activity is unknown). {@code cancellable} is null when {@code capabilities} was left out.
     *
     * @param state {@code running}, {@code requires_action}, {@code idle}, {@code unknown}, or another the agent
     *     names (kept as given)
     * @param stopReason why an idle child stopped ({@code end_turn}, {@code cancelled}, {@code error}, …), or null
     * @param error the message of an {@code error} stop, or null
     */
    public record SubagentPatch(
            String sessionId,
            @Nullable String title,
            @Nullable String description,
            boolean stateGiven,
            @Nullable String state,
            @Nullable String stopReason,
            @Nullable String error,
            @Nullable Boolean cancellable,
            @Nullable String cwd) {}

    /** Reads a {@code subagent_update} update object; null when it names no child. */
    public static @Nullable SubagentPatch parseSubagent(@Nullable JsonNode update) {
        String child = textOf(update, "sessionId");
        if (update == null || child == null || child.isBlank()) {
            return null;
        }
        boolean stateGiven = update.has("state");
        JsonNode st = update.path("state");
        String state = null;
        String stop = null;
        String error = null;
        if (st.isObject()) {
            state = textOf(st, "state");
            stop = textOf(st, "stopReason");
            JsonNode e = st.get("error");
            if (e != null && e.isObject()) {
                error = textOf(e, "message");
            }
        } else if (st.isTextual()) {
            state = st.asText(); // lenient: a bare state
        }
        Boolean cancellable = null;
        if (update.has("capabilities")) {
            JsonNode cancel = update.path("capabilities").path("cancel");
            cancellable = cancel.isObject() || (cancel.isBoolean() && cancel.asBoolean());
        }
        return new SubagentPatch(
                child,
                update.has("title") ? textOrEmpty(update, "title") : null,
                update.has("description") ? textOrEmpty(update, "description") : null,
                stateGiven,
                state,
                stop,
                error,
                cancellable,
                textOf(update, "cwd"));
    }

    /** The child session a tool call's {@code session} content item points at, or null for none. */
    static @Nullable String childSessionOf(@Nullable JsonNode update) {
        JsonNode content = update == null ? null : update.get("content");
        if (content != null && content.isArray()) {
            for (JsonNode block : content) {
                if ("session".equals(textOf(block, "type"))) {
                    String id = textOf(block, "sessionId");
                    if (id != null && !id.isBlank()) {
                        return id;
                    }
                }
            }
        }
        return null;
    }

    /**
     * A {@code tool_call} or {@code tool_call_update} as the panel shows it, keyed by {@code id}. In an update a
     * null field (and an empty list or output) means "unchanged": an agent sends only what changed.
     *
     * @param kind {@code read}, {@code edit}, {@code delete}, {@code move}, {@code search}, {@code execute},
     *     {@code think}, {@code fetch}, {@code switch_mode} or {@code other}
     * @param status {@code pending}, {@code in_progress}, {@code completed} or {@code failed}
     * @param locations the files it reads or changes
     * @param output the text of its {@code content} blocks, joined; a diff block is named by its path
     * @param command the command it runs, for an {@code execute} call that says so in {@code rawInput}
     * @param diffs the changes its {@code diff} blocks carry, worked out for the panel
     * @param problems the errors and warnings in the files it changed, once it changed them (the Editora Agent says,
     *     in {@code _meta.editora}); null when not known
     * @param images the pictures its {@code content} blocks carry (a screenshot), in order; empty for none
     *     (docs/ade-transcript.md, "Images")
     */
    public record ToolCall(
            String id,
            @Nullable String title,
            @Nullable String kind,
            @Nullable String status,
            List<Location> locations,
            String output,
            @Nullable String command,
            List<DiffPreview> diffs,
            @Nullable Problems problems,
            List<TranscriptImage> images) {

        public ToolCall {
            images = List.copyOf(images);
        }

        /** A call with no pictures. */
        public ToolCall(
                String id,
                @Nullable String title,
                @Nullable String kind,
                @Nullable String status,
                List<Location> locations,
                String output,
                @Nullable String command,
                List<DiffPreview> diffs,
                @Nullable Problems problems) {
            this(id, title, kind, status, locations, output, command, diffs, problems, List.of());
        }

        public ToolCall(
                String id,
                @Nullable String title,
                @Nullable String kind,
                @Nullable String status,
                List<Location> locations,
                String output,
                @Nullable String command) {
            this(id, title, kind, status, locations, output, command, List.of(), null);
        }
    }

    /** The errors and warnings a language server reports in the files a call changed. */
    public record Problems(int errors, int warnings) {}

    /**
     * A {@code session/request_permission}: what it is about ({@code title}), the answers offered, and the tool call
     * it asks for, when the agent sent one with an id (its diffs show what would change).
     */
    public record PermissionRequest(
            String title,
            List<PermissionOption> options,
            @Nullable ToolCall toolCall,
            @Nullable String sessionId,
            List<AcpQuestions.Question> questions) {

        public PermissionRequest {
            questions = List.copyOf(questions);
        }

        public PermissionRequest(
                String title, List<PermissionOption> options, @Nullable ToolCall toolCall, @Nullable String sessionId) {
            this(title, options, toolCall, sessionId, List.of());
        }

        public PermissionRequest(String title, List<PermissionOption> options, @Nullable ToolCall toolCall) {
            this(title, options, toolCall, null);
        }

        /** This request with another {@code title}, shown on its card. */
        public PermissionRequest titled(String shown) {
            return new PermissionRequest(shown, options, toolCall, sessionId, questions);
        }

        /**
         * Whether it asks the user questions ({@link AcpQuestions}) rather than for a permission: its card is the
         * question card, and no permission rule ever answers it.
         */
        public boolean isQuestion() {
            // A form with no field (only its message) still is: it offers the question's own answer.
            return !questions.isEmpty()
                    || options.stream().anyMatch(o -> AcpQuestions.ANSWER_OPTION.equals(o.optionId()));
        }
    }

    /**
     * Reads a {@code session/request_permission}'s params; {@code sessionId} is the session that asks (a subagent's
     * child session, for one of its tool calls).
     */
    public static PermissionRequest parsePermissionRequest(JsonNode params) {
        JsonNode call = params == null ? null : params.get("toolCall");
        return new PermissionRequest(
                permissionTitle(params),
                parsePermissionOptions(params),
                call == null ? null : toolCall(call),
                textOf(params, "sessionId"),
                AcpQuestions.ofRequest(params));
    }

    /** A command the agent offers ({@code available_commands_update}): typed as {@code /name}. */
    public record AvailableCommand(
            String name, String description, @Nullable String hint) {}

    /** Reads an {@code available_commands_update}'s commands; never throws. */
    public static List<AvailableCommand> parseAvailableCommands(JsonNode update) {
        List<AvailableCommand> out = new ArrayList<>();
        JsonNode list = update == null ? null : update.get("availableCommands");
        if (list != null && list.isArray()) {
            for (JsonNode c : list) {
                String name = textOf(c, "name");
                if (name != null && !name.isBlank()) {
                    out.add(new AvailableCommand(
                            name.startsWith("/") ? name.substring(1) : name,
                            textOrEmpty(c, "description"),
                            textOf(c.path("input"), "hint")));
                }
            }
        }
        return out;
    }

    /** A file a tool call touches, with its 1-based line when known. */
    public record Location(String path, @Nullable Integer line) {}

    /** A permission option offered by {@code session/request_permission}. */
    public record PermissionOption(String optionId, String name, String kind) {}

    /** One selectable model, as offered by {@code session/new}'s {@code models.availableModels}. */
    public record ModelInfo(String modelId, String name, String description) {}

    /** One selectable mode, as offered by {@code session/new}'s {@code modes.availableModes}. */
    public record ModeInfo(String id, String name, String description) {}

    /**
     * One plan task: {@code status} is {@code pending}/{@code in_progress}/{@code completed}; {@code priority} is
     * {@code high}/{@code medium}/{@code low}, or empty when the agent sent none.
     */
    public record PlanEntry(String content, String status, String priority) {
        /** A task with no priority. */
        public PlanEntry(String content, String status) {
            this(content, status, "");
        }
    }

    /** The parsed {@code session/new} result: the new session id plus its model/mode catalogs. {@code sessionId}
     *  is null when the agent's answer named none. */
    public record SessionInfo(
            @Nullable String sessionId,
            List<ModelInfo> models,
            @Nullable String currentModelId,
            List<ModeInfo> modes,
            @Nullable String currentModeId,
            List<ModeInfo> efforts,
            @Nullable String currentEffortId) {}

    /**
     * The ACP config option category of a reasoning or effort level ({@code thought_level}): the levels an agent
     * offers there are a session's efforts ({@link SessionInfo#efforts}).
     */
    public static final String EFFORT_CATEGORY = "thought_level";

    /** Parses a {@code session/update} notification's params; never throws (unknown → OTHER). */
    public static Update parseUpdate(JsonNode params) {
        String sessionId = textOf(params, "sessionId");
        JsonNode update = params == null ? null : params.get("update");
        String type = textOf(update, "sessionUpdate");
        if (update == null || type == null) {
            return new Update(sessionId, UpdateKind.OTHER, "", List.of());
        }
        return switch (type) {
            case "agent_message_chunk" ->
                new Update(sessionId, UpdateKind.AGENT_MESSAGE, contentText(update), List.of());
            case "agent_thought_chunk" ->
                new Update(sessionId, UpdateKind.AGENT_THOUGHT, contentText(update), List.of());
            case "user_message_chunk" -> {
                JsonNode editora = update.path("_meta").path(EDITORA);
                yield new Update(
                        sessionId,
                        UpdateKind.USER_MESSAGE,
                        contentText(update),
                        List.of(),
                        null,
                        null,
                        null,
                        textOf(editora, "messageId"),
                        editora.path("duringTurn").asBoolean(false));
            }
            case MESSAGE_UPDATE -> {
                String id = textOf(update, "messageId");
                yield id == null || id.isBlank()
                        ? new Update(sessionId, UpdateKind.OTHER, "", List.of())
                        : new Update(sessionId, UpdateKind.MESSAGE_MARK, id, List.of());
            }
            case BACKGROUND_UPDATE ->
                new Update(
                        sessionId,
                        UpdateKind.BACKGROUND,
                        new Background(
                                        update.path("shells").asInt(0),
                                        update.path("ownTurn").asBoolean(false))
                                .text(),
                        List.of());
            case COMPACTED_UPDATE ->
                new Update(
                        sessionId,
                        UpdateKind.COMPACTED,
                        new Compacted(
                                        textOrEmpty(update, "trigger"),
                                        update.path("preTokens").asLong(0))
                                .text(),
                        List.of());
            case "tool_call" ->
                new Update(
                        sessionId,
                        UpdateKind.TOOL_CALL,
                        toolCallLabel(update),
                        List.of(),
                        toolCall(update),
                        null,
                        childSessionOf(update),
                        null,
                        false,
                        inputOf(update),
                        null);
            case "tool_call_update" ->
                new Update(
                        sessionId,
                        UpdateKind.TOOL_CALL_UPDATE,
                        textOrEmpty(update, "status"),
                        List.of(),
                        toolCall(update),
                        null,
                        childSessionOf(update),
                        null,
                        false,
                        inputOf(update),
                        null);
            case "subagent_update" -> {
                SubagentPatch patch = parseSubagent(update);
                yield patch == null
                        ? new Update(sessionId, UpdateKind.OTHER, "", List.of())
                        : new Update(sessionId, UpdateKind.SUBAGENT, patch.sessionId(), List.of(), null, patch, null);
            }
            case "plan" -> new Update(sessionId, UpdateKind.PLAN, planText(update), parsePlanEntries(update));
            case "plan_update" -> planUpdate(sessionId, update.path("plan"));
            case "plan_removed" -> {
                String planId = textOf(update, "planId");
                yield planId == null
                        ? new Update(sessionId, UpdateKind.OTHER, "", List.of())
                        : new Update(
                                sessionId,
                                UpdateKind.PLAN_REMOVED,
                                "",
                                List.of(),
                                null,
                                null,
                                null,
                                null,
                                false,
                                null,
                                planId);
            }
            case "current_mode_update" ->
                new Update(sessionId, UpdateKind.MODE_CHANGED, textOrEmpty(update, "currentModeId"), List.of());
            default -> new Update(sessionId, UpdateKind.OTHER, "", List.of());
        };
    }

    /**
     * A tool call's arguments ({@code rawInput}) as a fingerprint: equal arguments give equal text, without writing the
     * arguments out (a Write's whole file). Null when the update carried none, or an empty object (an agent that
     * sends the arguments in a later update).
     */
    static @Nullable String inputOf(JsonNode update) {
        JsonNode raw = update.get("rawInput");
        if (raw == null || raw.isNull() || raw.isMissingNode() || (raw.isContainerNode() && raw.isEmpty())) {
            return null;
        }
        return Integer.toHexString(raw.hashCode()) + ":" + raw.size();
    }

    /** The text of a {@code {type:"text", text:…}} content block carried in {@code update.content}. */
    public static String contentText(JsonNode update) {
        JsonNode content = update == null ? null : update.get("content");
        if (content == null) {
            return "";
        }
        String direct = textOf(content, "text");
        return direct == null ? "" : direct;
    }

    /** The permission options offered by a {@code session/request_permission} request. */
    public static List<PermissionOption> parsePermissionOptions(JsonNode params) {
        List<PermissionOption> out = new ArrayList<>();
        JsonNode options = params == null ? null : params.get("options");
        if (options != null && options.isArray()) {
            for (JsonNode o : options) {
                String id = textOf(o, "optionId");
                if (id != null) {
                    out.add(new PermissionOption(id, textOrEmpty(o, "name"), textOrEmpty(o, "kind")));
                }
            }
        }
        return out;
    }

    /** The human title of the tool call a permission request is about (best-effort, may be empty). */
    public static String permissionTitle(JsonNode params) {
        JsonNode toolCall = params == null ? null : params.get("toolCall");
        String title = textOf(toolCall, "title");
        return title != null ? title : "";
    }

    /** Parses {@code session/new}'s result: the session id plus its model/mode catalogs. Null-safe
     *  throughout. Modern {@code configOptions} selectors take precedence over legacy catalogs. */
    public static SessionInfo parseSessionInfo(JsonNode result) {
        String sessionId = textOf(result, "sessionId");
        List<ModelInfo> models = new ArrayList<>();
        String currentModelId = null;
        JsonNode modelsNode = result == null ? null : result.get("models");
        if (modelsNode != null) {
            currentModelId = textOf(modelsNode, "currentModelId");
            JsonNode avail = modelsNode.get("availableModels");
            if (avail != null && avail.isArray()) {
                for (JsonNode mo : avail) {
                    models.add(new ModelInfo(
                            textOrEmpty(mo, "modelId"), textOrEmpty(mo, "name"), textOrEmpty(mo, "description")));
                }
            }
        }
        List<ModeInfo> modes = new ArrayList<>();
        String currentModeId = null;
        JsonNode modesNode = result == null ? null : result.get("modes");
        if (modesNode != null) {
            currentModeId = textOf(modesNode, "currentModeId");
            JsonNode avail = modesNode.get("availableModes");
            if (avail != null && avail.isArray()) {
                for (JsonNode md : avail) {
                    modes.add(new ModeInfo(
                            textOrEmpty(md, "id"), textOrEmpty(md, "name"), textOrEmpty(md, "description")));
                }
            }
        }
        JsonNode modelOption = configOption(result, "model");
        if (modelOption != null) {
            models.clear();
            currentModelId = textOf(modelOption, "currentValue");
            for (JsonNode value : configValues(modelOption)) {
                models.add(new ModelInfo(
                        textOrEmpty(value, "value"), textOrEmpty(value, "name"), textOrEmpty(value, "description")));
            }
        }
        JsonNode modeOption = configOption(result, "mode");
        if (modeOption != null) {
            modes.clear();
            currentModeId = textOf(modeOption, "currentValue");
            for (JsonNode value : configValues(modeOption)) {
                modes.add(new ModeInfo(
                        textOrEmpty(value, "value"), textOrEmpty(value, "name"), textOrEmpty(value, "description")));
            }
        }
        List<ModeInfo> efforts = new ArrayList<>();
        String currentEffortId = null;
        JsonNode effortOption = configOption(result, EFFORT_CATEGORY);
        if (effortOption != null) {
            currentEffortId = textOf(effortOption, "currentValue");
            for (JsonNode value : configValues(effortOption)) {
                efforts.add(new ModeInfo(
                        textOrEmpty(value, "value"), textOrEmpty(value, "name"), textOrEmpty(value, "description")));
            }
        }
        return new SessionInfo(sessionId, models, currentModelId, modes, currentModeId, efforts, currentEffortId);
    }

    /**
     * The session's state ({@code state}: what {@code session/new} or a reopen answered, as kept) after a config answer
     * ({@code answer}: a {@code session/set_config_option} result or a {@code config_option_update}): its
     * {@code configOptions} replaced by the answer's, as each answer carries the whole list, and the rest kept (the
     * {@code models} and {@code modes} catalogs an agent may offer beside its options). An answer with no list leaves
     * the state as it was. Pure: {@code state} is not changed.
     */
    public static ObjectNode withConfigAnswer(@Nullable JsonNode state, JsonNode answer) {
        ObjectNode out = state instanceof ObjectNode o ? o.deepCopy() : new ObjectMapper().createObjectNode();
        JsonNode options = answer.get("configOptions");
        if (options != null && options.isArray()) {
            out.set("configOptions", options.deepCopy());
        }
        return out;
    }

    /**
     * The session's state with {@code value} in force for {@code category} ({@code "mode"} or {@code "model"}): the
     * agent took it by its v1 request ({@code session/set_mode}, {@code session/set_model}) or said so
     * ({@code current_mode_update}). Its catalog's current id moves, and so does the current value of a config option
     * of that category, so a later config answer does not put back the old one. Pure.
     */
    public static ObjectNode withCurrent(@Nullable JsonNode state, String category, String value) {
        ObjectNode out = state instanceof ObjectNode o ? o.deepCopy() : new ObjectMapper().createObjectNode();
        String catalog = "mode".equals(category) ? "modes" : "models";
        String current = "mode".equals(category) ? "currentModeId" : "currentModelId";
        if (out.get(catalog) instanceof ObjectNode c) {
            c.put(current, value);
        }
        JsonNode options = out.get("configOptions");
        if (options != null && options.isArray()) {
            for (JsonNode option : options) {
                if (option instanceof ObjectNode o
                        && "select".equals(textOf(o, "type"))
                        && category.equals(textOf(o, "category"))) {
                    o.put("currentValue", value);
                    break;
                }
            }
        }
        return out;
    }

    /** First supported selector in an ACP semantic category (ids need not equal the category). */
    public static @Nullable JsonNode configOption(@Nullable JsonNode result, String category) {

        JsonNode options = result == null ? null : result.get("configOptions");
        if (options != null && options.isArray()) {
            for (JsonNode option : options) {
                if ("select".equals(textOf(option, "type"))
                        && category.equals(textOf(option, "category"))
                        && option.path("id").isTextual()
                        && !option.path("id").asText().isBlank()) {
                    return option;
                }
            }
        }
        return null;
    }

    /** Flat or grouped select values, in the server's display order. */
    private static List<JsonNode> configValues(JsonNode option) {
        List<JsonNode> values = new ArrayList<>();
        JsonNode options = option == null ? null : option.get("options");
        if (options != null && options.isArray()) {
            for (JsonNode value : options) {
                if (value.path("value").isTextual()) {
                    values.add(value);
                } else if (value.has("group")) {
                    values.addAll(configValues(value));
                }
            }
        }
        return values;
    }

    public static ObjectNode setConfigOptionParams(
            ObjectMapper mapper, String sessionId, String configId, String value) {
        ObjectNode params = mapper.createObjectNode();
        params.put("sessionId", sessionId);
        params.put("configId", configId);
        params.put("value", value);
        return params;
    }

    private static String toolCallLabel(JsonNode update) {
        String title = textOf(update, "title");
        if (title != null && !title.isEmpty()) {
            return title;
        }
        return textOrEmpty(update, "kind");
    }

    /** Most characters of a tool call's output kept for the panel: it shows a preview, not the whole result. */
    static final int MAX_TOOL_OUTPUT_CHARS = 20_000;

    /** Most diff previews one tool call gets; a rename across hundreds of files lists the rest as locations. */
    static final int MAX_DIFFS = 20;

    /** The structured form of a {@code tool_call} or {@code tool_call_update}; null when it names no call. */
    static @Nullable ToolCall toolCall(JsonNode update) {
        String id = textOf(update, "toolCallId");
        if (id == null) {
            return null;
        }
        List<Location> locations = new ArrayList<>();
        JsonNode locs = update.get("locations");
        if (locs != null && locs.isArray()) {
            for (JsonNode l : locs) {
                String path = textOf(l, "path");
                if (path != null && !path.isEmpty()) {
                    JsonNode line = l.get("line");
                    locations.add(new Location(path, line != null && line.canConvertToInt() ? line.asInt() : null));
                }
            }
        }
        StringBuilder output = new StringBuilder();
        List<DiffPreview> diffs = new ArrayList<>();
        List<TranscriptImage> images = new ArrayList<>();
        JsonNode content = update.get("content");
        if (content != null && content.isArray()) {
            for (JsonNode block : content) {
                if ("diff".equals(textOf(block, "type"))) {
                    String path = textOf(block, "path");
                    if (path == null || path.isEmpty()) {
                        continue;
                    }
                    boolean known = false;
                    for (Location l : locations) {
                        known |= l.path().equals(path);
                    }
                    if (!known) {
                        locations.add(new Location(path, null));
                    }
                    if (diffs.size() < MAX_DIFFS && block.hasNonNull("newText")) {
                        diffs.add(DiffPreview.of(
                                path,
                                textOf(block, "oldText"),
                                block.get("newText").asText()));
                    }
                    continue;
                }
                if (images.size() < MAX_IMAGES && image(block) instanceof TranscriptImage picture) {
                    images.add(picture);
                    continue;
                }
                String piece = "content".equals(textOf(block, "type")) ? textOf(block.get("content"), "text") : null;
                if (piece == null || piece.isEmpty() || output.length() > MAX_TOOL_OUTPUT_CHARS) {
                    continue;
                }
                if (output.length() > 0) {
                    output.append('\n');
                }
                output.append(piece);
                if (output.length() > MAX_TOOL_OUTPUT_CHARS) {
                    output.setLength(MAX_TOOL_OUTPUT_CHARS);
                    output.append('…');
                }
            }
        }
        JsonNode editora = update.path("_meta").path("editora");
        Problems problems = editora.path("errors").canConvertToInt()
                        && editora.path("warnings").canConvertToInt()
                ? new Problems(
                        editora.get("errors").asInt(), editora.get("warnings").asInt())
                : null;
        // A plan request that carries its plan only as input (Codex's "Implement this plan?": rawInput.plan, no
        // content) shows that plan, as Claude Code's carries it in content.
        JsonNode plan = update.path("rawInput").path("plan");
        if (output.isEmpty() && "switch_mode".equals(textOf(update, "kind")) && plan.isTextual()) {
            output.append(plan.asText(), 0, Math.min(plan.asText().length(), MAX_TOOL_OUTPUT_CHARS));
        }
        JsonNode cmd = update.path("rawInput").path("command");
        String command = null;
        if (cmd.isTextual()) {
            command = cmd.asText();
        } else if (cmd.isArray()) {
            StringBuilder joined = new StringBuilder();
            for (JsonNode part : cmd) {
                joined.append(joined.length() == 0 ? "" : " ").append(part.asText());
            }
            command = joined.toString();
        }
        return new ToolCall(
                id,
                textOf(update, "title"),
                textOf(update, "kind"),
                textOf(update, "status"),
                List.copyOf(locations),
                output.toString(),
                command,
                List.copyOf(diffs),
                problems,
                images);
    }

    /** Most pictures one tool call keeps; a result of more lists the rest as nothing. */
    static final int MAX_IMAGES = 8;

    /**
     * The picture a tool call's {@code content} item carries: ACP's {@code {"type": "content", "content": {"type":
     * "image", "data": …, "mimeType": …}}}, or an MCP image block as it is ({@code {"type": "image", …}}). Null for
     * any other item, a type a transcript does not show, or data that is not base64. Decoded here, on the agent's
     * reader thread, never on the FX thread.
     */
    static @Nullable TranscriptImage image(JsonNode block) {
        JsonNode image = "content".equals(textOf(block, "type")) ? block.get("content") : block;
        if (image == null || !"image".equals(textOf(image, "type"))) {
            return null;
        }
        String mime = textOf(image, "mimeType");
        if (!TranscriptImage.shownType(mime)) {
            return null;
        }
        String uri = textOf(image, "uri");
        String name = "";
        if (uri != null && !uri.isBlank()) {
            int slash = uri.lastIndexOf('/');
            name = slash >= 0 ? uri.substring(slash + 1) : uri;
        }
        return TranscriptImage.ofBase64(name, java.util.Objects.requireNonNull(mime), textOf(image, "data"));
    }

    /** Most characters of a Markdown plan kept: past them, the rest is cut and the plan says so. */
    public static final int MAX_PLAN_TEXT = 100_000;

    /**
     * A {@code plan_update}'s {@code plan} (unstable in v1): {@code items} is a task list, as a {@code plan} update's;
     * {@code markdown} is the plan as Markdown; {@code file} names the file that holds it, which shows as a link to it.
     * One with no {@code planId}, or of a type not known, is {@link UpdateKind#OTHER}. Pure.
     */
    static Update planUpdate(@Nullable String sessionId, JsonNode plan) {
        String planId = textOf(plan, "planId");
        if (planId == null) {
            return new Update(sessionId, UpdateKind.OTHER, "", List.of());
        }
        return switch (plan.path("type").asText("")) {
            case "items" ->
                new Update(
                        sessionId,
                        UpdateKind.PLAN,
                        planText(plan),
                        parsePlanEntries(plan),
                        null,
                        null,
                        null,
                        null,
                        false,
                        null,
                        planId);
            case "markdown" -> planText(sessionId, planId, textOrEmpty(plan, "content"));
            case "file" -> {
                String uri = textOf(plan, "uri");
                yield uri == null || uri.isBlank()
                        ? new Update(sessionId, UpdateKind.OTHER, "", List.of())
                        : planText(sessionId, planId, "[" + fileName(uri) + "](" + uri + ")");
            }
            default -> new Update(sessionId, UpdateKind.OTHER, "", List.of());
        };
    }

    private static Update planText(@Nullable String sessionId, String planId, String markdown) {
        String kept = markdown.length() <= MAX_PLAN_TEXT ? markdown : markdown.substring(0, MAX_PLAN_TEXT) + "\n\n…";
        return new Update(
                sessionId, UpdateKind.PLAN_TEXT, kept, List.of(), null, null, null, null, false, null, planId);
    }

    /** The last part of {@code uri}'s path, or the whole of it when it has none. Pure. */
    private static String fileName(String uri) {
        String path = uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri;
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        return name.isEmpty() ? uri : name.replace("]", "\\]");
    }

    private static String planText(JsonNode update) {
        JsonNode entries = update.get("entries");
        if (entries == null || !entries.isArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode e : entries) {
            String content = textOf(e, "content");
            if (content != null && !content.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(content);
            }
        }
        return sb.toString();
    }

    /** The structured plan entries (content, status, priority) — a {@code plan} update always replaces the whole list. */
    private static List<PlanEntry> parsePlanEntries(JsonNode update) {
        List<PlanEntry> out = new ArrayList<>();
        JsonNode entries = update.get("entries");
        if (entries != null && entries.isArray()) {
            for (JsonNode e : entries) {
                out.add(new PlanEntry(textOrEmpty(e, "content"), textOrEmpty(e, "status"), textOrEmpty(e, "priority")));
            }
        }
        return out;
    }

    private static @Nullable String textOf(@Nullable JsonNode node, String field) {

        return node != null && node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private static String textOrEmpty(JsonNode node, String field) {
        String v = textOf(node, field);
        return v == null ? "" : v;
    }
}
