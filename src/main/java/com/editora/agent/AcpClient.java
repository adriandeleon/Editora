package com.editora.agent;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.lsp.AsyncPipeWriter;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * One <a href="https://agentclientprotocol.com">ACP</a> agent (e.g. Claude Code via its ACP
 * adapter) driven over newline-delimited JSON-RPC — the agent-side analog of {@code lsp.LanguageServerSession}, but with a
 * hand-rolled newline-delimited JSON-RPC loop (ACP is not LSP; no Content-Length framing, no lsp4j).
 *
 * <p>The agent is reached through an {@link AcpTransport}: a child process's stdio for every external agent
 * ({@link ProcessAcpTransport}), or in-memory pipes for the agent that runs inside the editor
 * ({@link InProcessAcpTransport}). Nothing below the transport knows which.
 *
 * <p>Threading: {@link #start} opens the transport and a daemon reader thread; requests return
 * {@link CompletableFuture}s completed on the reader thread; agent→client requests (fs reads/writes,
 * permission asks) are dispatched to a small executor so a blocked handler (a permission dialog) never
 * stalls the read loop. The host marshals to the FX thread itself. The two {@code fs/*} methods are confined
 * to the session folder by {@link AcpFsGuard} before the host is asked at all. {@link #dispose} stops the agent
 * (for a process, its whole tree: an npx wrapper must not orphan the real agent).
 */
public final class AcpClient {

    private static final Logger LOG = Logger.getLogger(AcpClient.class.getName());

    /** The editor-side services the agent calls back into; see the threading note on {@link AcpClient}. */
    public interface Host {
        /** A parsed {@code session/update} notification (reader thread — marshal to FX yourself). */
        void onUpdate(AcpJson.Update update);

        /** The complete model/mode selector state changed (reader thread). */
        default void onSessionConfig(String sessionId, AcpJson.SessionInfo info) {}

        /** The agent reported what the session has used and cost ({@code usage_update}, reader thread). */
        default void onUsage(String sessionId, AcpJson.Usage usage) {}

        /** The commands the agent offers changed ({@code available_commands_update}, reader thread). */
        default void onAvailableCommands(String sessionId, List<AcpJson.AvailableCommand> commands) {}

        /**
         * The agent process exited by itself — it quit or crashed (reader thread). Not called for a process
         * this client stopped through {@link AcpClient#dispose()}.
         */
        void onExit(int code);

        /**
         * Serve {@code fs/read_text_file}: the file's live text (open-buffer text wins). May block.
         * {@code path} is always the absolute path {@link AcpFsGuard} resolved inside the session folder.
         */
        String readTextFile(String path, @Nullable Integer line, @Nullable Integer limit) throws Exception;

        /**
         * Serve {@code fs/write_text_file}: apply {@code content} to the buffer/file. May block.
         * {@code path} is always the absolute path {@link AcpFsGuard} resolved inside the session folder.
         */
        void writeTextFile(String path, @Nullable String content) throws Exception;

        /** Serve {@code session/request_permission}: resolve to the chosen optionId, or null = cancelled. */
        CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options);

        /**
         * As {@link #requestPermission(String, List)}, with the tool call the request is about (its diffs show what
         * would change). The default asks with the title and options only.
         */
        default CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
            return requestPermission(request.title(), request.options());
        }

        /** A directory the agent must never write into even when it lies inside the session folder — the
         *  editor's own configuration directory. {@code null} = none. */
        default @Nullable Path writeProtectedDirectory() {
            return null;
        }

        /**
         * A tool call of session {@code sessionId} is about to change files, or has changed them: told before the
         * update itself ({@link #onUpdate}) and before a permission request about the call, so the host can keep a
         * copy of each file before an agent that writes the disk itself gets to it (docs/ade-acp-v2.md §2). Reader
         * or request thread; may block briefly. The default keeps nothing.
         */
        default void beforeEdits(@Nullable String sessionId, AcpEdits.Hint hint) {}
    }

    private final AcpTransport transport;
    private final Path cwd;
    private final Host host;
    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicLong nextId = new AtomicLong(1);
    private final Map<Long, CompletableFuture<JsonNode>> pending = new ConcurrentHashMap<>();

    /**
     * The agent's requests not answered yet, by their id as JSON text. Whoever removes one answers it, once: the
     * handler with its answer, or a {@code $/cancel_request} from the agent with a cancelled one (docs/ade-acp-v2.md
     * §4). {@link Inbound#waiting} is what the answer waits on (a permission card), cancelled with the request.
     */
    private final Map<String, Inbound> inbound = new ConcurrentHashMap<>();

    /** One of the agent's requests not answered yet. */
    private static final class Inbound {
        final String method;
        volatile @Nullable CompletableFuture<?> waiting;

        Inbound(String method) {
            this.method = method;
        }
    }
    /**
     * Set by the reader once the agent's output has ended, before it fails what is pending: a request made after that
     * failure would wait for an answer that cannot come. The connection may still say it is alive for a moment (an
     * in-process agent closes its output before it marks itself ended), so this, not {@code isAlive}, decides.
     */
    private volatile boolean readerEnded;
    /** Agent→client requests run here so a slow handler can't stall the read loop. */
    private final ExecutorService requestExec = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "acp-agent-request");
        t.setDaemon(true);
        return t;
    });

    /**
     * The session's state as the agent last said it: the answer to {@code session/new} or a reopen, with each config
     * answer's {@code configOptions} put in ({@link AcpJson#withConfigAnswer}) and each mode or model taken by a v1
     * request put in ({@link AcpJson#withCurrent}). The chips are parsed from it whole, so a config answer does not
     * drop a catalog the agent offers beside its options. Replaced, never changed in place; written under
     * {@link #configLock}.
     */
    private volatile @Nullable JsonNode sessionConfig;

    /** The session {@link #sessionConfig} is of: the one opened last. */
    private volatile @Nullable String configSession;

    private final Object configLock = new Object();
    /** The folder {@code fs/*} requests are confined to: the latest session's cwd, else the process cwd. */
    private volatile Path fsRoot;

    private volatile AcpTransport.@Nullable Connection connection;
    /**
     * Set by {@link #dispose()}. The process the editor stopped still ends its output stream, some time
     * later and on another thread; reported as an exit then, it reached a host that had already moved on —
     * a new chat showed "(agent exited)", lost its "working" state mid-turn, and could have the session it
     * had just started taken for the one that ended.
     */
    private volatile boolean disposed;
    /**
     * The ordered writer to the agent's stdin. Requests are issued from the FX thread (a prompt, Stop, a
     * model switch), and a direct pipe write blocks for as long as the agent is not reading — an agent busy
     * with a turn, with a prompt larger than the pipe buffer on its way, froze the editor and Stop with it.
     */
    private volatile com.editora.lsp.@Nullable AsyncPipeWriter writer;

    public AcpClient(List<String> command, Path cwd, Host host) {
        this(command, cwd, host, Map.of());
    }

    public AcpClient(List<String> command, Path cwd, Host host, Map<String, String> environment) {
        this(new ProcessAcpTransport(command, environment), cwd, host);
    }

    /**
     * As {@link #AcpClient(List, Path, Host, Map)}, for ADE session {@code sessionId}: its process's label names the
     * session, so the session's Activity finds it (T6 of docs/ade-ide-tools.md).
     */
    public AcpClient(
            List<String> command, Path cwd, Host host, Map<String, String> environment, @Nullable String sessionId) {
        this(new ProcessAcpTransport(command, environment, sessionId), cwd, host);
    }

    /** A client for the agent {@code transport} reaches (an in-process agent, or a process). */
    public AcpClient(AcpTransport transport, Path cwd, Host host) {
        this.transport = transport;
        this.cwd = cwd;
        this.fsRoot = cwd;
        this.host = host;
    }

    /** Opens the agent + the reader thread. Returns false when the agent can't be started. */
    public synchronized boolean start() {
        AcpTransport.Connection current = connection;
        if (current != null && current.isAlive()) {
            return true;
        }
        try {
            AcpTransport.Connection opened = transport.open(cwd);
            connection = opened;
            launched = true;
            opened.ended().whenComplete((v, error) -> ended.complete(null));
            // An agent that has stopped reading altogether is killed once the backlog limit is reached; the
            // reader thread then sees the stream end and reports the exit like any other.
            writer = new AsyncPipeWriter(opened.output(), "acp-agent-writer", opened::kill);
            startReader(opened);
            return true;
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Failed to start ACP agent " + transport.describe(), e);
            connection = null;
            return false;
        }
    }

    public boolean isAlive() {
        AcpTransport.Connection c = connection;
        return c != null && c.isAlive();
    }

    /** Completes once the agent has ended, or at {@link #dispose} when it never started. */
    private final CompletableFuture<Void> ended = new CompletableFuture<>();

    /** Whether an agent was started ({@link #ended} then completes when it ends). */
    private volatile boolean launched;

    /** Completes once the agent process has ended (its working folder is free then), or never started. */
    public CompletableFuture<Void> ended() {
        return ended;
    }

    // --- outgoing -----------------------------------------------------------------------------------

    /** {@code initialize} — must be the first request on a fresh process. */
    public CompletableFuture<JsonNode> initialize() {
        return initialize(false);
    }

    /**
     * {@code initialize}, opting in to the agent's subagent (child) sessions when {@code subagents}: only a host that
     * routes a child's updates and permission requests to it ({@code AgentSession}) opts in, since a child's updates
     * carry the child's id, not the session's.
     */
    public CompletableFuture<JsonNode> initialize(boolean subagents) {
        return request("initialize", AcpJson.initializeParams(mapper, subagents))
                .thenApply(result -> {
                    images = result != null
                            && result.path("agentCapabilities")
                                    .path("promptCapabilities")
                                    .path("image")
                                    .asBoolean(false);
                    embeddedContext = result != null
                            && result.path("agentCapabilities")
                                    .path("promptCapabilities")
                                    .path("embeddedContext")
                                    .asBoolean(false);
                    loadsSessions = result != null
                            && result.path("agentCapabilities")
                                    .path("loadSession")
                                    .asBoolean(false);
                    JsonNode editora = result == null
                            ? mapper.missingNode()
                            : result.path("agentCapabilities").path("_meta").path(AcpJson.EDITORA);
                    steers = editora.path("steer").asBoolean(false);
                    rewindsConversation = editora.path("rewind").asBoolean(false);
                    forks = editora.path("fork").asBoolean(false);
                    takesInstructions = editora.path("instructions").asBoolean(false);
                    return result;
                });
    }

    /** Whether the agent takes a message during a turn ({@link AcpJson#STEER}; it said so at {@code initialize}). */
    private volatile boolean steers;

    /** Whether the agent can rewind its conversation ({@link AcpJson#REWIND}). */
    private volatile boolean rewindsConversation;

    /** Whether the agent can start a session as a copy of another's conversation ({@code _meta.editora.forkFrom}). */
    private volatile boolean forks;

    /**
     * Whether the agent puts standing instructions sent with a session ({@code _meta.editora.instructions}) in its
     * system prompt: the Claude Code CLI agent and the Editora Agent say so at {@code initialize}.
     */
    private volatile boolean takesInstructions;

    /** The standing instructions sent with the next {@code session/new} and resume; null for none. */
    private volatile @Nullable String instructions;

    /**
     * Whether the agent takes a message while a turn runs, folded into the turn ({@link #steer}): the Claude Code CLI
     * agent says so at {@code initialize} (Editora's {@code _meta}); ACP has no such message.
     */
    public boolean steers() {
        return steers;
    }

    /** Whether the agent can rewind its conversation to a message ({@link #rewindConversation}). */
    public boolean rewindsConversation() {
        return rewindsConversation;
    }

    /** Whether a new session can start as a copy of another session's conversation ({@link #newSession} forkFrom). */
    public boolean forks() {
        return forks;
    }

    /**
     * Whether the agent takes standing instructions with a session, for its system prompt ({@link #instructions}); an
     * agent that does not is given them before its first prompt instead (docs/ade-harness-wants.md, H2).
     */
    public boolean takesInstructions() {
        return takesInstructions;
    }

    /**
     * The standing instructions to send with the sessions this client opens or resumes from now on, to an agent that
     * {@link #takesInstructions} ({@code _meta.editora.instructions}); null or blank for none.
     */
    public void instructions(@Nullable String text) {
        this.instructions = text == null || text.isBlank() ? null : text;
    }

    /** {@code params} with the standing instructions, for an agent that takes them. */
    private ObjectNode withInstructions(ObjectNode params) {
        String text = instructions;
        if (text != null && takesInstructions) {
            AcpJson.withEditora(params, "instructions", mapper.getNodeFactory().textNode(text));
        }
        return params;
    }

    /** Whether the agent takes embedded {@code resource} blocks in a prompt (it said so at {@code initialize}). */
    private volatile boolean embeddedContext;

    /** Whether the agent takes {@code image} blocks in a prompt (it said so at {@code initialize}). */
    private volatile boolean images;

    /**
     * Whether the agent can {@code session/load} (it said {@code loadSession} at {@code initialize}): a load replays
     * the chat as updates, where {@code session/resume} only reopens it. Codex's adapter, asked both for one chat,
     * replayed its prompts and replies to a load and nothing to a resume (smoke F3, 2026-12).
     */
    private volatile boolean loadsSessions;

    /** Whether the agent can {@code session/load}, which replays a chat (known once {@link #initialize} answered). */
    public boolean loadsSessions() {
        return loadsSessions;
    }

    public boolean acceptsImages() {
        return images;
    }

    boolean embeddedContext() {
        return embeddedContext;
    }

    /** {@code session/new} → the new session's id plus its model/mode catalogs. */
    public CompletableFuture<AcpJson.SessionInfo> newSession(Path sessionCwd) {
        return newSession(sessionCwd, List.of());
    }

    /** As {@link #newSession(Path)}, giving the agent {@code servers} to start (Editora's own tools). */
    public CompletableFuture<AcpJson.SessionInfo> newSession(Path sessionCwd, List<AcpJson.McpServer> servers) {
        return newSession(sessionCwd, servers, List.of(), null);
    }

    /** As {@link #newSession(Path, List)}, with more folders the session works in ({@code additionalDirectories}). */
    public CompletableFuture<AcpJson.SessionInfo> newSession(
            Path sessionCwd, List<AcpJson.McpServer> servers, List<String> extraFolders) {
        return newSession(sessionCwd, servers, extraFolders, null);
    }

    /**
     * As {@link #newSession(Path, List, List)}; with {@code forkFrom}, the session starts as a copy of session
     * {@code forkFrom}'s conversation ({@code _meta.editora.forkFrom}), for an agent that {@link #forks}.
     */
    public CompletableFuture<AcpJson.SessionInfo> newSession(
            Path sessionCwd, List<AcpJson.McpServer> servers, List<String> extraFolders, @Nullable String forkFrom) {
        return newSession(sessionCwd, servers, extraFolders, forkFrom, null);
    }

    /**
     * As {@link #newSession(Path, List, List, String)}; with {@code forkAt} as well, the copy ends at that message of
     * {@code forkFrom}'s conversation ({@code _meta.editora.forkAt}: Fork from here, docs/ade-transcript.md), not where
     * it is now.
     */
    public CompletableFuture<AcpJson.SessionInfo> newSession(
            Path sessionCwd,
            List<AcpJson.McpServer> servers,
            List<String> extraFolders,
            @Nullable String forkFrom,
            @Nullable String forkAt) {
        fsRoot = sessionCwd;
        ObjectNode params = AcpJson.withAdditionalDirectories(
                AcpJson.newSessionParams(mapper, sessionCwd.toString(), servers), extraFolders);
        if (forkFrom != null) {
            AcpJson.withEditora(params, "forkFrom", mapper.getNodeFactory().textNode(forkFrom));
            if (forkAt != null) {
                AcpJson.withEditora(params, "forkAt", mapper.getNodeFactory().textNode(forkAt));
            }
        }
        withInstructions(params);
        return request("session/new", params)
                .thenApply(result -> rememberSessionConfig(textOf(result, "sessionId"), result));
    }

    /** Reopens a saved session → its model/mode catalogs: {@code session/load} when the agent offers it, so the chat
     *  is replayed as updates before the answer, else {@code session/resume}. The response omits the
     *  session id (the caller already knows it), so {@code sessionId} is spliced back into the parsed
     *  {@link AcpJson.SessionInfo}. */
    public CompletableFuture<AcpJson.SessionInfo> resumeSession(String sessionId, Path sessionCwd) {
        return resumeSession(sessionId, sessionCwd, List.of());
    }

    /** As {@link #resumeSession(String, Path)}, giving the agent {@code servers} to start. */
    public CompletableFuture<AcpJson.SessionInfo> resumeSession(
            String sessionId, Path sessionCwd, List<AcpJson.McpServer> servers) {
        return resumeSession(sessionId, sessionCwd, servers, List.of(), null);
    }

    /** As {@link #resumeSession(String, Path, List)}, with more folders the session works in. */
    public CompletableFuture<AcpJson.SessionInfo> resumeSession(
            String sessionId, Path sessionCwd, List<AcpJson.McpServer> servers, List<String> extraFolders) {
        return resumeSession(sessionId, sessionCwd, servers, extraFolders, null);
    }

    /**
     * As {@link #resumeSession(String, Path, List, List)}; with {@code rewind}, the conversation is rewound as it is
     * reopened ({@code _meta.editora.rewind}: {@code resumeAt}, {@code prompt}, as {@link #rewindConversation} takes
     * them), for an agent that {@link #rewindsConversation}.
     */
    public CompletableFuture<AcpJson.SessionInfo> resumeSession(
            String sessionId,
            Path sessionCwd,
            List<AcpJson.McpServer> servers,
            List<String> extraFolders,
            @Nullable ConversationRewind rewind) {
        fsRoot = sessionCwd;
        String method = loadsSessions ? "session/load" : "session/resume"; // the same parameters
        ObjectNode params = AcpJson.withAdditionalDirectories(
                AcpJson.resumeSessionParams(mapper, sessionId, sessionCwd.toString(), servers), extraFolders);
        if (rewind != null) {
            AcpJson.withEditora(params, "rewind", rewind.toJson(mapper));
        }
        withInstructions(params);
        return request(method, params).thenApply(result -> {
            AcpJson.SessionInfo parsed = rememberSessionConfig(sessionId, result);
            return new AcpJson.SessionInfo(
                    sessionId,
                    parsed.models(),
                    parsed.currentModelId(),
                    parsed.modes(),
                    parsed.currentModeId(),
                    parsed.efforts(),
                    parsed.currentEffortId());
        });
    }

    /**
     * The session's MCP servers as the agent reports them ({@link AcpJson#MCP_STATUS}); fails for an agent that does
     * not report them.
     */
    public CompletableFuture<JsonNode> mcpStatus(String sessionId) {
        return request(AcpJson.MCP_STATUS, mapper.createObjectNode().put("sessionId", sessionId));
    }

    /** Turns the session's MCP server {@code name} off or on ({@link AcpJson#MCP_TOGGLE}). */
    public CompletableFuture<JsonNode> mcpToggle(String sessionId, String name, boolean enabled) {
        return request(
                AcpJson.MCP_TOGGLE,
                mapper.createObjectNode()
                        .put("sessionId", sessionId)
                        .put("serverName", name)
                        .put("enabled", enabled));
    }

    /** {@code session/prompt} → the turn's stop reason (e.g. {@code end_turn}/{@code cancelled}). */
    public CompletableFuture<String> prompt(String sessionId, String text) {
        return prompt(sessionId, text, List.of());
    }

    /** As {@link #prompt(String, String)}, with what the user attached (embedded when the agent takes that). */
    public CompletableFuture<String> prompt(String sessionId, String text, List<AcpJson.Attachment> attachments) {
        return prompt(sessionId, text, attachments, null);
    }

    /**
     * As {@link #prompt(String, String, List)}, naming the message {@code messageId} ({@code _meta.editora.messageId},
     * sent only to an agent that {@link #steers}, which keeps the message under it; null: unnamed).
     */
    public CompletableFuture<String> prompt(
            String sessionId, String text, List<AcpJson.Attachment> attachments, @Nullable String messageId) {
        ObjectNode params = AcpJson.promptParams(mapper, sessionId, text, attachments, embeddedContext);
        if (messageId != null && steers) {
            AcpJson.withEditora(params, "messageId", mapper.getNodeFactory().textNode(messageId));
        }
        return request("session/prompt", params)
                .thenApply(result -> result != null && result.hasNonNull("stopReason")
                        ? result.get("stopReason").asText()
                        : "end_turn");
    }

    /**
     * Writes a message to the turn that runs ({@link AcpJson#STEER}): the agent takes it in at its next step, and the
     * turn's {@link #prompt} answers once it is answered too. Completes once written; fails when no turn runs or the
     * agent does not {@link #steers} (the caller then sends it as a prompt of its own).
     */
    public CompletableFuture<Void> steer(
            String sessionId, String text, List<AcpJson.Attachment> attachments, String messageId) {
        if (!steers) {
            return CompletableFuture.failedFuture(new IOException("the agent takes no message during a turn"));
        }
        ObjectNode params = AcpJson.promptParams(mapper, sessionId, text, attachments, embeddedContext);
        AcpJson.withEditora(params, "messageId", mapper.getNodeFactory().textNode(messageId));
        return request(AcpJson.STEER, params).thenApply(result -> null);
    }

    /**
     * What a rewind of the conversation asks: the message of the agent's conversation to resume at ({@code resumeAt},
     * null: before its first prompt) and the first prompt left out ({@code prompt}, null when not known).
     */
    public record ConversationRewind(
            @Nullable String resumeAt, @Nullable String prompt) {
        ObjectNode toJson(com.fasterxml.jackson.databind.ObjectMapper m) {
            ObjectNode n = m.createObjectNode();
            if (resumeAt != null) {
                n.put("resumeAt", resumeAt);
            }
            if (prompt != null) {
                n.put("prompt", prompt);
            }
            return n;
        }
    }

    /**
     * Rewinds session {@code sessionId}'s conversation ({@link AcpJson#REWIND}): the agent no longer has the turns from
     * {@code rewind.prompt()} on. Completes once the agent runs again from there; fails while a turn runs or when the
     * agent does not {@link #rewindsConversation}.
     */
    public CompletableFuture<Void> rewindConversation(String sessionId, ConversationRewind rewind) {
        if (!rewindsConversation) {
            return CompletableFuture.failedFuture(new IOException("the agent cannot rewind its conversation"));
        }
        ObjectNode params = rewind.toJson(mapper).put("sessionId", sessionId);
        return request(AcpJson.REWIND, params).thenApply(result -> null);
    }

    /** {@code session/cancel} (fire-and-forget; the in-flight prompt resolves with {@code cancelled}). */
    public void cancel(String sessionId) {
        send(AcpJson.notification(mapper, "session/cancel", AcpJson.cancelParams(mapper, sessionId)));
    }

    /** {@code session/set_model} — switches the running session's active model. Result body is ignored. */
    public CompletableFuture<Void> setModel(String sessionId, String modelId) {
        JsonNode option = AcpJson.configOption(sessionConfig, "model");
        if (option != null) {
            return setConfigOption(sessionId, option.path("id").asText(), modelId);
        }
        return request("session/set_model", AcpJson.setModelParams(mapper, sessionId, modelId))
                .thenApply(result -> {
                    tookCurrent(sessionId, "model", modelId);
                    return null;
                });
    }

    /** {@code session/set_mode} — switches the running session's active mode. Result body is ignored. */
    public CompletableFuture<Void> setMode(String sessionId, String modeId) {
        JsonNode option = AcpJson.configOption(sessionConfig, "mode");
        if (option != null) {
            return setConfigOption(sessionId, option.path("id").asText(), modeId);
        }
        return request("session/set_mode", AcpJson.setModeParams(mapper, sessionId, modeId))
                .thenApply(result -> {
                    tookCurrent(sessionId, "mode", modeId);
                    return null;
                });
    }

    /**
     * Switches the running session's effort or reasoning level: its {@code thought_level} config option. Fails when
     * the agent offers none.
     */
    public CompletableFuture<Void> setEffort(String sessionId, String effortId) {
        JsonNode option = AcpJson.configOption(sessionConfig, AcpJson.EFFORT_CATEGORY);
        if (option == null) {
            return CompletableFuture.failedFuture(new IOException("the agent offers no effort level"));
        }
        return setConfigOption(sessionId, option.path("id").asText(), effortId);
    }

    /** Keeps {@code result}, the answer that opened session {@code sessionId}, as its whole state. */
    private AcpJson.SessionInfo rememberSessionConfig(@Nullable String sessionId, JsonNode result) {
        synchronized (configLock) {
            sessionConfig = result;
            configSession = sessionId;
        }
        return AcpJson.parseSessionInfo(result);
    }

    /**
     * Puts config answer {@code answer} for session {@code sessionId} into its state ({@link AcpJson#withConfigAnswer})
     * and returns the whole state parsed. Another session's answer (a child's) leaves the state alone and is parsed by
     * itself.
     */
    private AcpJson.SessionInfo configAnswer(String sessionId, JsonNode answer) {
        synchronized (configLock) {
            if (!sessionId.equals(configSession)) {
                return AcpJson.parseSessionInfo(answer);
            }
            ObjectNode state = AcpJson.withConfigAnswer(sessionConfig, answer);
            sessionConfig = state;
            return AcpJson.parseSessionInfo(state);
        }
    }

    /** Session {@code sessionId} is in {@code value} for {@code category} now ({@link AcpJson#withCurrent}). */
    private void tookCurrent(String sessionId, String category, String value) {
        synchronized (configLock) {
            if (sessionId.equals(configSession)) {
                sessionConfig = AcpJson.withCurrent(sessionConfig, category, value);
            }
        }
    }

    private CompletableFuture<Void> setConfigOption(String sessionId, String configId, String value) {
        return request("session/set_config_option", AcpJson.setConfigOptionParams(mapper, sessionId, configId, value))
                .thenAccept(result -> host.onSessionConfig(sessionId, configAnswer(sessionId, result)));
    }

    private CompletableFuture<JsonNode> request(String method, JsonNode params) {
        long id = nextId.getAndIncrement();
        CompletableFuture<JsonNode> f = new CompletableFuture<>();
        pending.put(id, f);
        if (!send(AcpJson.request(mapper, id, method, params))) {
            pending.remove(id);
            f.completeExceptionally(new IOException("Agent process is not running"));
        } else if (readerEnded && pending.remove(id) != null) {
            // The reader already failed what was pending, and nothing will answer this one.
            f.completeExceptionally(new IOException("Agent process exited"));
        }
        return f;
    }

    private boolean send(ObjectNode message) {
        AcpTransport.Connection c = connection;
        OutputStream out = writer;
        if (c == null || out == null || !c.isAlive()) {
            return false;
        }
        try {
            // One write is one queue entry, so a message is never interleaved with another and the wire
            // order is the order of these calls; the encoding and the pipe write both happen on the writer's
            // thread, never the FX thread a prompt is sent from (PERF-01, Pauta 6.2.0).
            if (out instanceof AsyncPipeWriter queued) {
                queued.writeDeferred(4096, () -> encode(message));
            } else {
                out.write(encode(message));
            }
            return true;
        } catch (IOException e) {
            LOG.log(Level.FINE, "ACP write failed", e);
            return false;
        }
    }

    private byte[] encode(ObjectNode message) {
        try {
            return (mapper.writeValueAsString(message) + "\n").getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e); // a tree of plain values always serializes
        }
    }

    // --- incoming -----------------------------------------------------------------------------------

    private void startReader(AcpTransport.Connection c) {
        readerEnded = false;
        Thread t = new Thread(
                () -> {
                    try (BufferedReader r =
                            new BufferedReader(new InputStreamReader(c.input(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = r.readLine()) != null) {
                            if (!line.isBlank()) {
                                handleLine(line);
                            }
                        }
                    } catch (IOException ignored) {
                        // stream closed — the process exited (or we disposed it).
                    }
                    readerEnded = true; // before failPending: a request made after it fails itself
                    failPending(new IOException("Agent process exited"));
                    if (!disposed) {
                        host.onExit(c.exitCode());
                    }
                },
                "acp-agent-reader");
        t.setDaemon(true);
        t.start();
    }

    private void handleLine(String line) {
        JsonNode msg;
        try {
            msg = mapper.readTree(line);
        } catch (IOException e) {
            LOG.fine("ACP: unparseable line from agent: " + line);
            return;
        }
        if (msg == null || !msg.isObject()) {
            return;
        }
        if (msg.hasNonNull("method")) {
            if (msg.has("id")) {
                JsonNode id = msg.get("id");
                String method = msg.get("method").asText();
                JsonNode params = msg.get("params");
                track(id, method); // here, on the reader, so a cancel read next finds it
                requestExec.submit(() -> handleAgentRequest(id, method, params));
            } else {
                handleNotification(msg.get("method").asText(), msg.get("params"));
            }
            return;
        }
        // A response to one of our requests.
        JsonNode id = msg.get("id");
        if (id == null || !id.canConvertToLong()) {
            return;
        }
        CompletableFuture<JsonNode> f = pending.remove(id.asLong());
        if (f == null) {
            return;
        }
        if (msg.hasNonNull("error")) {
            String message = msg.get("error").hasNonNull("message")
                    ? msg.get("error").get("message").asText()
                    : "agent error";
            f.completeExceptionally(new IOException(message));
        } else {
            f.complete(msg.get("result"));
        }
    }

    private void handleNotification(String method, JsonNode params) {
        if (AcpJson.CANCEL_REQUEST.equals(method)) {
            cancelInbound(params == null ? null : params.get("requestId"));
            return;
        }
        if ("session/update".equals(method)) {
            try {
                String kind = params == null
                        ? ""
                        : params.path("update").path("sessionUpdate").asText();
                if ("config_option_update".equals(kind)) {
                    String sid = params.path("sessionId").asText();
                    host.onSessionConfig(sid, configAnswer(sid, params.path("update")));
                } else if ("current_mode_update".equals(kind)) {
                    // The agent moved its mode itself: kept, so a later config answer does not put the old one back.
                    String mode = params.path("update").path("currentModeId").asText("");
                    if (!mode.isEmpty()) {
                        tookCurrent(params.path("sessionId").asText(), "mode", mode);
                    }
                    host.onUpdate(AcpJson.parseUpdate(params));
                } else if ("usage_update".equals(kind)) {
                    host.onUsage(params.path("sessionId").asText(), AcpJson.parseUsage(params.path("update")));
                } else if ("available_commands_update".equals(kind)) {
                    host.onAvailableCommands(
                            params.path("sessionId").asText(), AcpJson.parseAvailableCommands(params.path("update")));
                } else {
                    if ("tool_call".equals(kind) || "tool_call_update".equals(kind)) {
                        tellEdits(params, params.path("update"));
                    }
                    host.onUpdate(AcpJson.parseUpdate(params));
                }
            } catch (RuntimeException e) {
                LOG.log(Level.FINE, "ACP update handler failed", e);
            }
        }
        // other notifications are ignored (forward-compatible)
    }

    /**
     * The agent withdrew request {@code requestId} ({@code $/cancel_request}): it is answered now, a permission
     * request with the {@code cancelled} outcome every agent knows from {@code session/cancel}, any other with
     * {@link AcpJson#REQUEST_CANCELLED}; what its answer waited on is cancelled (its card closes). A request already
     * answered, or one never asked, is let be. The reader thread.
     */
    private void cancelInbound(@Nullable JsonNode requestId) {
        if (requestId == null || !(requestId.isIntegralNumber() || requestId.isTextual())) {
            return;
        }
        Inbound withdrawn = inbound.remove(requestId.toString());
        if (withdrawn == null) {
            return;
        }
        if ("session/request_permission".equals(withdrawn.method)) {
            send(AcpJson.response(mapper, requestId, AcpJson.permissionOutcome(mapper, null)));
        } else if (AcpElicitation.METHOD.equals(withdrawn.method)) {
            send(AcpJson.response(mapper, requestId, AcpElicitation.result(mapper, emptyForm(), null, false)));
        } else {
            send(AcpJson.errorResponse(mapper, requestId, AcpJson.REQUEST_CANCELLED, "Request cancelled"));
        }
        CompletableFuture<?> waiting = withdrawn.waiting;
        if (waiting != null) {
            waiting.cancel(false);
        }
    }

    /** Keeps the agent's request {@code id} as not answered yet, so {@link #answer} sends its answer once. */
    private void track(JsonNode id, String method) {
        inbound.put(id.toString(), new Inbound(method));
    }

    /** Sends {@code message}, the answer to request {@code id}, unless the agent withdrew it meanwhile. */
    private void answer(JsonNode id, ObjectNode message) {
        if (inbound.remove(id.toString()) != null) {
            send(message);
        }
    }

    private void handleAgentRequest(JsonNode id, String method, JsonNode params) {
        try {
            switch (method) {
                case "fs/read_text_file" -> {
                    // Confined to the session folder; throws → error reply. The host gets the path the guard
                    // resolved, never the agent's string: a relative one would be resolved a second time,
                    // against the editor's own working directory.
                    String path =
                            AcpFsGuard.checkRead(fsRoot, textOf(params, "path")).toString();
                    Integer line = intOf(params, "line");
                    Integer limit = intOf(params, "limit");
                    String content = host.readTextFile(path, line, limit);
                    ObjectNode result = mapper.createObjectNode();
                    result.put("content", content == null ? "" : content);
                    answer(id, AcpJson.response(mapper, id, result));
                }
                case "fs/write_text_file" -> {
                    String path = AcpFsGuard.checkWrite(fsRoot, host.writeProtectedDirectory(), textOf(params, "path"))
                            .toString();
                    host.writeTextFile(path, textOf(params, "content"));
                    answer(id, AcpJson.response(mapper, id, null));
                }
                case "session/request_permission" -> {
                    tellEdits(params, params == null ? null : params.get("toolCall"));
                    Inbound asked = inbound.get(id.toString());
                    if (asked == null) {
                        return; // withdrawn before it was asked: no card
                    }
                    CompletableFuture<String> answered = host.requestPermission(AcpJson.parsePermissionRequest(params));
                    asked.waiting = answered;
                    if (!inbound.containsKey(id.toString())) {
                        answered.cancel(false); // withdrawn while it was being asked
                    }
                    answered.whenComplete((optionId, error) -> answer(
                            id,
                            AcpJson.response(
                                    mapper, id, AcpJson.permissionOutcome(mapper, error == null ? optionId : null))));
                }
                case AcpElicitation.METHOD -> askForm(id, params);
                default ->
                    answer(
                            id,
                            AcpJson.errorResponse(
                                    mapper, id, AcpJson.METHOD_NOT_FOUND, "Method not supported: " + method));
            }
        } catch (Exception e) {
            LOG.log(Level.FINE, "ACP client-side handler failed: " + method, e);
            answer(id, AcpJson.errorResponse(mapper, id, AcpJson.INTERNAL_ERROR, String.valueOf(e.getMessage())));
        }
    }

    /**
     * A form the agent asks the user to fill in ({@code elicitation/create}): asked as a question request, its fields
     * the questions ({@link AcpElicitation}), and answered with the content, a decline, or a cancel when the card ended
     * unanswered. One this client cannot show (a URL, an unknown required type) is declined at once.
     */
    private void askForm(JsonNode id, JsonNode params) {
        AcpElicitation.Form form = AcpElicitation.parse(params);
        if (form == null) {
            answer(id, AcpJson.response(mapper, id, AcpElicitation.result(mapper, emptyForm(), null, true)));
            return;
        }
        Inbound asked = inbound.get(id.toString());
        if (asked == null) {
            return; // withdrawn before it was asked: no card
        }
        AcpJson.PermissionRequest request = new AcpJson.PermissionRequest(
                form.message(),
                List.of(
                        new AcpJson.PermissionOption(AcpQuestions.ANSWER_OPTION, "Answer", "allow_once"),
                        new AcpJson.PermissionOption(AcpQuestions.DECLINE_OPTION, "Decline", "reject_once")),
                null,
                textOf(params, "sessionId"),
                form.questions());
        CompletableFuture<String> answered = host.requestPermission(request);
        asked.waiting = answered;
        if (!inbound.containsKey(id.toString())) {
            answered.cancel(false); // withdrawn while it was being asked
        }
        answered.whenComplete((optionId, error) -> {
            String chosen = error == null ? optionId : null;
            answer(
                    id,
                    AcpJson.response(
                            mapper,
                            id,
                            AcpElicitation.result(
                                    mapper,
                                    form,
                                    AcpQuestions.answersOf(chosen),
                                    AcpQuestions.DECLINE_OPTION.equals(chosen) || "reject_once".equals(chosen))));
        });
    }

    private static AcpElicitation.Form emptyForm() {
        return new AcpElicitation.Form("", List.of());
    }

    /**
     * Tells the host which files tool call {@code call} changes ({@link Host#beforeEdits}), each resolved inside the
     * session folder as an {@code fs/write_text_file} would be; a path that write would refuse is left out. Never
     * throws: a hint that fails must not cost the update.
     */
    private void tellEdits(@Nullable JsonNode params, @Nullable JsonNode call) {
        try {
            Path root = fsRoot;
            Path protectedDir = host.writeProtectedDirectory();
            AcpEdits.Hint hint = AcpEdits.of(call, path -> {
                try {
                    return AcpFsGuard.checkWrite(root, protectedDir, path).normalize();
                } catch (IOException | RuntimeException refused) {
                    return null;
                }
            });
            if (hint != null) {
                host.beforeEdits(textOf(params, "sessionId"), hint);
            }
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "ACP edit hint failed", e);
        }
    }

    private void failPending(Exception cause) {
        // A snapshot: a request sent meanwhile is not this failure's; remove() still decides who completes each one.
        for (Long id : List.copyOf(pending.keySet())) {
            CompletableFuture<JsonNode> f = pending.remove(id);
            if (f != null) {
                f.completeExceptionally(cause);
            }
        }
    }

    /** Stops the agent (for a process, its whole tree: an npx wrapper must not orphan the real agent). */
    public synchronized void dispose() {
        disposed = true;
        AcpTransport.Connection c = connection;
        connection = null;
        if (c != null) {
            c.kill();
        } else if (!launched) {
            ended.complete(null); // never started: there is nothing to wait for
        }
        AsyncPipeWriter out = writer;
        writer = null;
        if (out != null) {
            out.close();
        }
        failPending(new IOException("Agent disposed"));
        inbound.clear(); // nobody to answer any more
        requestExec.shutdownNow();
    }

    private static @Nullable String textOf(@Nullable JsonNode node, String field) {
        return node != null && node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private static @Nullable Integer intOf(@Nullable JsonNode node, String field) {

        return node != null && node.hasNonNull(field) ? node.get(field).asInt() : null;
    }
}
