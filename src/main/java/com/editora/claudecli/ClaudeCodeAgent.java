package com.editora.claudecli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.agent.AcpJson;
import com.editora.agent.AcpQuestions;
import com.editora.agent.InProcessAcpTransport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Claude Code CLI served to the AI Agent panel as an ACP agent that runs in the editor ({@link
 * InProcessAcpTransport}). Each chat is one long-lived {@code claude -p} process speaking stream-json; the CLI runs
 * its own tool loop with its own tools, signs in by itself and bills the user's Claude plan. This class translates:
 *
 * <ul>
 *   <li>{@code session/new} and {@code session/resume} start the process ({@code --session-id} or {@code --resume}),
 *       with Editora's tools as an MCP server ({@code --mcp-config}), a few lines asking it to prefer them
 *       ({@code --append-system-prompt-file}, {@link Config#preferEditoraTools}) and the before-write hook registered
 *       at {@code initialize}; the CLI's model list becomes the model selector, its slash commands the panel's.
 *   <li>{@code session/prompt} writes a user message; the CLI's events become {@code session/update}s
 *       ({@link ClaudeUpdates}) and its {@code result} ends the turn.
 *   <li>The CLI's {@code can_use_tool} becomes {@code session/request_permission} (the panel's permission card), and
 *       "Allow for this chat" keeps the CLI's suggested rules for the session only.
 *   <li>The CLI's {@code AskUserQuestion} (a {@code can_use_tool} too) becomes a {@code session/request_permission}
 *       carrying the questions ({@link com.editora.agent.AcpQuestions}): the transcript's question card. The answers go
 *       back as the tool's input ({@code updatedInput.answers}), as the Agent SDK's {@code canUseTool} returns them.
 *   <li>The effort selector ({@code thought_level}: the levels the model supports, from {@code initialize}) starts the
 *       CLI with {@code --effort} and switches a running one ({@code apply_flag_settings}); the level is kept with the
 *       chat's transcript, so a reopened chat starts in it again.
 *   <li>The mode selector (Ask, Edit, Plan, Auto) sets the CLI's permission mode, and follows the mode the CLI says
 *       it runs in ({@code init}, {@code status}, the answer to a switch), so a plan or model without Auto shows the
 *       mode the CLI fell back to.
 *   <li>Before the CLI changes a file (the PreToolUse hook, which runs even where no permission is asked), the host's
 *       {@link Config#beforeWrite} keeps a Local History copy of it, or refuses the change.
 *   <li>Before a Bash command of a chat the ADE watches (the same hook), an outward one (a push of another branch, a
 *       pull request, a publish, a deploy, a mail: {@link com.editora.agent.AgentOutward}) becomes a
 *       {@code session/request_permission} in every mode, and runs only once allowed.
 *   <li>{@code session/cancel} sends {@code interrupt}; a CLI that does not stop in time is killed, and the next prompt
 *       starts it again with {@code --resume}.
 *   <li>A message sent while a turn runs ({@value #STEER}, Editora's own method) is written to the CLI at once: the CLI
 *       takes it in at its next step, or runs it as a turn of its own right after, and the prompt's turn ends only
 *       once every message written for it is answered ({@code result}'s {@code user_message_uuids}). Each user
 *       message is given a uuid ({@code _meta.editora.messageId}), and each message of the CLI's session is named to
 *       the client as it comes ({@link ClaudeTranscript#MESSAGE_UPDATE}).
 *   <li>{@value #REWIND} rewinds the conversation: the CLI starts again at a message of its session
 *       ({@code --resume-session-at}), or in a new session when the rewind goes back to before the first prompt.
 *       {@code session/new} with {@code _meta.editora.forkFrom} starts the chat as a copy of another chat's
 *       conversation ({@code --resume <its session> --fork-session}), in its own folder; with
 *       {@code _meta.editora.forkAt} too, a copy that ends at that message (Fork from here).
 *   <li>When the client opts in to ACP's subagent sessions ({@code clientCapabilities.subagents}), each of the CLI's
 *       subagents (its {@code Agent} calls, background ones included) is a child session ({@link ClaudeUpdates}): its
 *       text (asked for with {@code forwardSubagentText}) and tool calls are the child's updates, a permission it asks
 *       for is asked on the child's id, and {@code session/cancel} on the child stops it ({@code stop_task}).
 * </ul>
 *
 * <p>Threading: {@link #serve} reads the panel's requests; process starts run on {@link #work}; each chat's CLI output
 * is read on a thread of its own; permission requests and hooks wait on {@link #waits}. Writes to the panel are
 * serialized on {@link #out}, writes to a CLI on its chat.
 */
public final class ClaudeCodeAgent {

    private static final Logger LOG = Logger.getLogger(ClaudeCodeAgent.class.getName());

    /** The id of the model selector in {@code configOptions}. */
    static final String MODEL_OPTION = "model";

    /** The id of the mode selector in {@code configOptions}. */
    static final String MODE_OPTION = "mode";

    /** The id of the effort selector in {@code configOptions} (category {@code thought_level}). */
    static final String EFFORT_OPTION = "effort";

    /** The effort selector's value for the CLI's own default level (no {@code --effort}). */
    static final String DEFAULT_EFFORT = "default";

    /**
     * Editora's method that writes a message to the CLI while a turn runs ({@code sessionId}, {@code prompt}: content
     * blocks as {@code session/prompt} takes them, {@code _meta.editora.messageId}). Answered once it is written; refused
     * when no turn runs (the client then sends it as a prompt of its own).
     */
    public static final String STEER = "_editora/session/steer";

    /**
     * Editora's method that rewinds the conversation ({@code sessionId}; {@code resumeAt}: the message of the CLI's
     * session to resume at, null for before the first prompt; {@code prompt}: the uuid of the first prompt left out).
     * Refused while a turn runs. Answered once the CLI is running again from there.
     */
    public static final String REWIND = "_editora/session/rewind";

    /** Claude Code's tool that asks the user multiple-choice questions. */
    static final String ASK_TOOL = "AskUserQuestion";

    /** How long the CLI may take to start and answer {@code initialize}. */
    static final long START_SECONDS = 90;

    /** How long a Stop waits for the CLI's own interrupt before the process is killed. */
    static final long INTERRUPT_GRACE_MILLIS = 5_000;

    /** How long {@code claude auth status} may take. */
    static final long AUTH_CHECK_SECONDS = 20;

    private static final ObjectMapper STATUS_JSON = new ObjectMapper();

    /** How much of a file is read for a diff or a history copy; larger files are copied without a diff. */
    static final long MAX_DIFF_FILE_BYTES = 1_000_000;

    /** Keeps a copy of a file before the CLI changes it; returns why the change is refused, or null to let it go on. */
    @FunctionalInterface
    public interface BeforeWrite {
        @Nullable
        String beforeWrite(Path file) throws InterruptedException;
    }

    /**
     * Told after one of the CLI's edit tools changed {@code file} (it reported success): the host reloads a buffer
     * of the file that has no unsaved text. The reading thread: hand the work off, do not block.
     */
    @FunctionalInterface
    public interface AfterWrite {
        void afterWrite(Path file);
    }

    /** Starts a process: the real one runs {@code argv} in {@code folder} with the scrubbed environment. */
    @FunctionalInterface
    public interface Starter {
        Process start(List<String> argv, Path folder) throws IOException;
    }

    /**
     * What the agent needs from the editor. {@code binary} finds {@code claude} (called off the FX thread, at each
     * start); {@code extraArgs} are the rest of the user's command setting; {@code model} the model a new chat starts
     * with (blank: the CLI's own default). With {@code preferEditoraTools}, a chat offered Editora's MCP server
     * ({@value #EDITORA_SERVER}) is asked to prefer its tools ({@link ClaudeCli#EDITORA_TOOLS_PROMPT}). {@code
     * sessionId} is the ADE session the chat runs for, put on the process's label for the session's Activity (null:
     * none). {@code editoraAsks} says whether Editora shows its own card for a call of its MCP tool (named without the
     * {@code mcp__editora__} prefix, e.g. {@code edit_buffer}) with its arguments: the CLI's permission request for that call is then
     * allowed without the panel's card, so the user is asked once, on the card with the diff (called on a wait
     * thread).
     */
    public record Config(
            Supplier<@Nullable Path> binary,
            List<String> extraArgs,
            String model,
            BeforeWrite beforeWrite,
            AfterWrite afterWrite,
            Starter starter,
            boolean windows,
            @Nullable ClaudeTranscript transcripts,
            boolean preferEditoraTools,
            @Nullable String sessionId,
            BiPredicate<String, JsonNode> editoraAsks) {

        /** A config whose CLI is asked about every Editora tool call, as about its other tools. */
        public Config(
                Supplier<@Nullable Path> binary,
                List<String> extraArgs,
                String model,
                BeforeWrite beforeWrite,
                AfterWrite afterWrite,
                Starter starter,
                boolean windows,
                @Nullable ClaudeTranscript transcripts,
                boolean preferEditoraTools,
                @Nullable String sessionId) {
            this(
                    binary,
                    extraArgs,
                    model,
                    beforeWrite,
                    afterWrite,
                    starter,
                    windows,
                    transcripts,
                    preferEditoraTools,
                    sessionId,
                    (tool, input) -> false);
        }

        /** A config for no ADE session. */
        public Config(
                Supplier<@Nullable Path> binary,
                List<String> extraArgs,
                String model,
                BeforeWrite beforeWrite,
                AfterWrite afterWrite,
                Starter starter,
                boolean windows,
                @Nullable ClaudeTranscript transcripts,
                boolean preferEditoraTools) {
            this(
                    binary,
                    extraArgs,
                    model,
                    beforeWrite,
                    afterWrite,
                    starter,
                    windows,
                    transcripts,
                    preferEditoraTools,
                    null);
        }

        /** A config that asks nothing of the CLI about Editora's tools. */
        public Config(
                Supplier<@Nullable Path> binary,
                List<String> extraArgs,
                String model,
                BeforeWrite beforeWrite,
                AfterWrite afterWrite,
                Starter starter,
                boolean windows,
                @Nullable ClaudeTranscript transcripts) {
            this(binary, extraArgs, model, beforeWrite, afterWrite, starter, windows, transcripts, false);
        }
    }

    /** The name the editor gives its own MCP server in {@code session/new}: the CLI lists its tools as mcp__editora__*. */
    public static final String EDITORA_SERVER = "editora";

    /** The {@link Starter} that runs the real program: the user's environment, less what {@link ClaudeCli#scrub}s. */
    public static Process startScrubbed(List<String> argv, Path folder) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(argv).directory(folder.toFile());
        com.editora.process.ProcessRunner.applyUserEnv(pb);
        ClaudeCli.scrub(pb.environment());
        ClaudeCli.taskTools(pb.environment());
        // An ADE worktree's EDITORA_PORT: the CLI's Bash tool passes it on to every command it runs.
        pb.environment().putAll(com.editora.agent.AgentProcessEnv.forFolder(folder));
        return pb.start();
    }

    /**
     * The {@link Starter} for an AI action's one-shot {@code claude -p}: as {@link #startScrubbed}, and without the
     * user's hooks, plugins, CLAUDE.md or memory ({@link ClaudeCli#isolate}).
     */
    public static Process startIsolated(List<String> argv, Path folder) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(argv).directory(folder.toFile());
        com.editora.process.ProcessRunner.applyUserEnv(pb);
        ClaudeCli.isolate(pb.environment());
        return pb.start();
    }

    /** The agent for an {@link InProcessAcpTransport}: a fresh agent per connection. */
    public static InProcessAcpTransport.Server server(Config config) {
        return server(config, ClaudePlanUsage.global());
    }

    /** As {@link #server(Config)}, sending the CLI's plan limits to {@code planUsage} (tests use their own). */
    static InProcessAcpTransport.Server server(Config config, ClaudePlanUsage planUsage) {
        return (in, output, cwd) -> new ClaudeCodeAgent(config, planUsage).serve(in, output, cwd);
    }

    private final Config config;
    private final ObjectMapper m = new ObjectMapper();
    private final Map<String, Chat> chats = new ConcurrentHashMap<>();
    private final ExecutorService work = Executors.newSingleThreadExecutor(r -> daemon(r, "claude-cli-start"));
    private final ExecutorService waits = Executors.newCachedThreadPool(r -> daemon(r, "claude-cli-wait"));
    private final AtomicLong nextRequestId = new AtomicLong(1);
    private final Map<Long, CompletableFuture<JsonNode>> pending = new ConcurrentHashMap<>();
    private volatile @Nullable Writer out;
    private Path connectionFolder = Path.of("").toAbsolutePath();
    /** Whether the client opted in to subagent sessions at {@code initialize}. */
    private volatile boolean subagents;
    /** Where the CLI's plan limits go ({@code rate_limit_event}): the process's store, or a test's own. */
    private final ClaudePlanUsage planUsage;

    ClaudeCodeAgent(Config config) {
        this(config, ClaudePlanUsage.global());
    }

    ClaudeCodeAgent(Config config, ClaudePlanUsage planUsage) {
        this.config = config;
        this.planUsage = planUsage;
    }

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    /** One chat: its CLI process (null while none runs), selectors and the turn in flight. */
    private final class Chat {
        final String id;
        final Path folder;
        /** Where what the panel is shown of this chat is kept, to be shown again when it is reopened; or null. */
        final ClaudeTranscript.@Nullable Recorder transcript;
        /** {@link #folder} with its links resolved, as the CLI names the files in it (/private/var for /var on macOS). */
        final Path realFolder;

        final @Nullable Path mcpConfig;
        /** The text appended to the CLI's system prompt ({@link ClaudeCli#EDITORA_TOOLS_PROMPT}), or null. */
        final @Nullable Path promptFile;

        final ClaudeUpdates updates;
        volatile ClaudeCli.Mode mode = ClaudeCli.Mode.ASK;
        volatile String model;
        /** The effort level picked ({@link ClaudeCli#EFFORTS}), or null for the CLI's own default. */
        volatile @Nullable String effort;
        /** Whether the CLI has kept this chat (a turn ended), so a new process takes {@code --resume}. */
        volatile boolean kept;

        /** The CLI session this chat runs in: its id, unless a rewind to before its first prompt started another. */
        volatile String cliSession;

        /** The message of the CLI's session to resume at while a rewind waits for a prompt; null for all of it. */
        volatile @Nullable String resumeAt;

        /** The CLI session this chat starts as a copy of, until the copy is made (its first prompt); or null. */
        volatile @Nullable String forkFrom;

        /** The copy this chat started as: a rewind to before its first prompt copies it again. Null: none. */
        volatile ClaudeTranscript.@Nullable Fork origin;

        /**
         * The user messages written for the turn in flight that the CLI has not answered yet: the prompt's, and each
         * written during the turn ({@value #STEER}). Changed under {@link #turnLock}.
         */
        final java.util.Set<String> awaiting = ConcurrentHashMap.newKeySet();

        volatile @Nullable Process process;
        volatile @Nullable Writer stdin;
        final StringBuilder stderrTail = new StringBuilder();
        final Map<String, CompletableFuture<JsonNode>> controls = new ConcurrentHashMap<>();
        final AtomicLong nextControl = new AtomicLong(1);
        volatile List<ModelChoice> models = List.of();
        volatile List<ObjectNode> commands = List.of();

        /** The {@code session/prompt} the turn in flight answers, or null. Set and cleared under {@link #turnLock}. */
        volatile @Nullable JsonNode turn;

        final Object turnLock = new Object();

        volatile boolean cancelRequested;
        /**
         * The CLI runs a turn of its own, started with no prompt written (a background subagent ended, and the CLI
         * tells the model): its {@code init} came while no prompt's turn ran, its {@code result} carries an
         * {@code origin}. Stop interrupts it too.
         */
        volatile boolean cliTurn;

        /**
         * How many background commands the CLI runs for the chat ({@code background_tasks_changed}, subagents left
         * out): with {@link #cliTurn}, what the client is told ({@link #background}).
         */
        volatile int shells;

        /** What the client was last told of {@link #shells} and {@link #cliTurn}. Under {@link #turnLock}. */
        AcpJson.Background told = AcpJson.Background.NONE;

        /** More folders than {@link #folder} the CLI works in, as {@code --add-dir} (G16); set before it starts. */
        volatile List<String> addDirs = List.of();

        Chat(String id, Path folder, @Nullable Path mcpConfig, @Nullable Path promptFile, String model, boolean kept) {
            this.id = id;
            this.updates = new ClaudeUpdates(m, id, subagents);
            ClaudeTranscript t = config.transcripts();
            this.transcript = t == null ? null : t.recorder(id);
            this.folder = folder;
            this.realFolder = realPath(folder);
            this.mcpConfig = mcpConfig;
            this.promptFile = promptFile;
            this.model = model;
            this.kept = kept;
            this.cliSession = id;
        }
    }

    private static Path realPath(Path folder) {
        try {
            return folder.toRealPath();
        } catch (IOException | RuntimeException e) {
            return folder;
        }
    }

    /**
     * A file the CLI names, as Editora names it: relative to the chat's folder, and a path under the folder's real
     * path (the CLI's working directory has its links resolved) put back under the folder, so it matches the buffers.
     */
    static Path local(Path folder, Path realFolder, String given) {
        Path file = folder.resolve(given).toAbsolutePath().normalize();
        if (!realFolder.equals(folder) && file.startsWith(realFolder)) {
            return folder.resolve(realFolder.relativize(file)).normalize();
        }
        return file;
    }

    /** One of the CLI's models, as {@code initialize} lists them, with the effort levels it supports (none: no levels). */
    record ModelChoice(String value, String name, String description, List<String> efforts) {
        ModelChoice {
            efforts = List.copyOf(efforts);
        }

        ModelChoice(String value, String name, String description) {
            this(value, name, description, List.of());
        }
    }

    /** Serves one connection until its input ends; then stops every chat's process. */
    void serve(InputStream in, OutputStream output, Path cwd) throws IOException {
        out = new OutputStreamWriter(output, StandardCharsets.UTF_8);
        connectionFolder = cwd.toAbsolutePath().normalize();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.isBlank()) {
                    handle(line);
                }
            }
        } finally {
            for (Chat c : chats.values()) {
                stop(c);
                deleteQuietly(c.mcpConfig);
                deleteQuietly(c.promptFile);
            }
            pending.values().forEach(f -> f.cancel(true));
            work.shutdownNow();
            waits.shutdownNow();
        }
    }

    // --- the panel's requests ------------------------------------------------------------------------------

    private void handle(String line) {
        JsonNode msg;
        try {
            msg = m.readTree(line);
        } catch (IOException e) {
            return;
        }
        if (msg == null || !msg.isObject()) {
            return;
        }
        if (!msg.hasNonNull("method")) {
            answerFromClient(msg);
            return;
        }
        String method = msg.get("method").asText();
        JsonNode params = msg.path("params");
        JsonNode id = msg.get("id");
        if (id == null) {
            if (method.equals("session/cancel")) {
                String sid = params.path("sessionId").asText();
                Chat c = chats.get(sid);
                if (c != null) {
                    cancel(c);
                } else {
                    stopSubagent(sid);
                }
            }
            return;
        }
        try {
            switch (method) {
                case "initialize" -> {
                    subagents =
                            params.path("clientCapabilities").path("subagents").isObject();
                    respond(id, initializeResult());
                }
                case "session/new" -> open(id, params, null);
                case "session/resume", "session/load" ->
                    open(id, params, params.path("sessionId").asText(""));
                case "session/prompt" -> prompt(id, params);
                case STEER -> steer(id, params);
                case REWIND -> rewindConversation(id, params);
                case "session/set_config_option" -> {
                    CompletableFuture<Void> answered = new CompletableFuture<>();
                    try {
                        String option = params.path("configId").asText();
                        String value = params.path("value").asText();
                        respond(
                                id,
                                MODE_OPTION.equals(option)
                                        ? setMode(chat(params), value, answered)
                                        : EFFORT_OPTION.equals(option)
                                                ? setEffort(chat(params), value)
                                                : setModel(chat(params), value));
                    } finally {
                        answered.complete(null);
                    }
                }
                case "session/set_mode" -> {
                    CompletableFuture<Void> answered = new CompletableFuture<>();
                    try {
                        setMode(chat(params), params.path("modeId").asText(), answered);
                        respond(id, m.createObjectNode());
                    } finally {
                        answered.complete(null);
                    }
                }
                case "session/set_model" -> {
                    setModel(chat(params), params.path("modelId").asText());
                    respond(id, m.createObjectNode());
                }
                case com.editora.agent.AcpJson.MCP_STATUS ->
                    mcp(id, chat(params), m.createObjectNode().put("subtype", "mcp_status"));
                case com.editora.agent.AcpJson.MCP_TOGGLE -> {
                    String name = params.path("serverName").asText("");
                    if (name.isBlank() || !params.path("enabled").isBoolean()) {
                        throw new IllegalArgumentException("A server name and enabled (true or false) are needed.");
                    }
                    mcp(
                            id,
                            chat(params),
                            m.createObjectNode()
                                    .put("subtype", "mcp_toggle")
                                    .put("serverName", name)
                                    .put("enabled", params.path("enabled").asBoolean()));
                }
                default -> error(id, -32601, "Method not supported: " + method);
            }
        } catch (IllegalArgumentException e) {
            error(id, -32602, String.valueOf(e.getMessage()));
        }
    }

    private ObjectNode initializeResult() {
        ObjectNode r = m.createObjectNode();
        r.put("protocolVersion", 1);
        // A resumed chat is replayed from what was kept of it (replay): that is what loadSession promises, and the
        // panel and the ADE take the replay as the chat instead of showing it below what they kept (ADE review
        // 2026-12-10, L2). Without a place to keep chats nothing is replayed, and nothing is promised.
        ObjectNode capabilities = r.putObject("agentCapabilities").put("loadSession", config.transcripts() != null);
        capabilities
                .putObject("promptCapabilities")
                .put("embeddedContext", true)
                .put("image", true);
        // Editora's own: a message written during a turn, a rewind of the conversation, a fork (docs/ade-sessions.md),
        // and standing instructions for the system prompt (docs/ade-harness-wants.md, H2).
        capabilities
                .putObject(ClaudeTranscript.META)
                .putObject(ClaudeTranscript.EDITORA)
                .put("steer", true)
                .put("rewind", true)
                .put("fork", true)
                .put("instructions", true);
        r.putObject("agentInfo").put("name", "claude-code-cli").put("title", "Claude Code");
        r.putArray("authMethods");
        return r;
    }

    /**
     * The session's {@code additionalDirectories} (G16): absolute folders, each passed as {@code --add-dir}; anything
     * else in the list is dropped.
     */
    static List<String> addDirs(JsonNode params) {
        List<String> out = new ArrayList<>();
        for (JsonNode n : params.path(com.editora.agent.AcpJson.ADDITIONAL_DIRECTORIES)) {
            String dir = n.isTextual() ? n.asText().strip() : "";
            try {
                if (!dir.isEmpty() && Path.of(dir).isAbsolute() && !out.contains(dir)) {
                    out.add(dir);
                }
            } catch (java.nio.file.InvalidPathException e) {
                LOG.log(Level.FINE, "Claude Code CLI: not a folder: " + dir, e);
            }
        }
        return List.copyOf(out);
    }

    /** Starts a chat's process off the reading thread: new ({@code resumeId} null) or resumed. */
    private void open(JsonNode id, JsonNode params, @Nullable String resumeId) {
        if (resumeId != null && resumeId.isBlank()) {
            throw new IllegalArgumentException("No session id given.");
        }
        if (resumeId != null) {
            Chat open = chats.get(resumeId);
            if (open != null) {
                respond(id, configResult(open));
                return;
            }
        }
        String cwd = params.path("cwd").asText("");
        Path folder =
                cwd.isBlank() ? connectionFolder : Path.of(cwd).toAbsolutePath().normalize();
        JsonNode servers = params.path("mcpServers");
        JsonNode editora = params.path(ClaudeTranscript.META).path(ClaudeTranscript.EDITORA);
        String forkParent = resumeId == null ? textOrNull(editora, "forkFrom") : null;
        if (forkParent != null && !ClaudeTranscript.validId(forkParent)) {
            throw new IllegalArgumentException("Not a session id: " + forkParent);
        }
        String forkAt = forkParent == null ? null : textOrNull(editora, "forkAt");
        if (forkAt != null && !uuid(forkAt)) {
            throw new IllegalArgumentException("Not a message id: " + forkAt);
        }
        JsonNode rewind = resumeId != null ? editora.path("rewind") : m.missingNode();
        String instructions = textOrNull(editora, "instructions");
        List<String> addDirs = addDirs(params);
        work.submit(() -> {
            String sid = resumeId != null ? resumeId : UUID.randomUUID().toString();
            Path mcp = null;
            Path prompt = null;
            try {
                mcp = writeMcpConfig(servers);
                String appended = appendedPrompt(config.preferEditoraTools() && offersEditora(servers), instructions);
                prompt = appended == null ? null : ownerOnlyTempFile("editora-claude-prompt-", ".txt", appended);
                Chat c = new Chat(sid, folder, mcp, prompt, config.model(), resumeId != null);
                ClaudeTranscript t = config.transcripts();
                List<ObjectNode> kept = new ArrayList<>(resumeId != null && t != null ? t.read(sid) : List.of());
                c.effort = ClaudeTranscript.effortOf(kept); // a reopened chat starts in the level it was left in
                c.addDirs = addDirs;
                if (resumeId != null) {
                    resumeAs(c, ClaudeTranscript.resumeOf(sid, kept));
                    c.updates.seedTasks(kept); // the CLI resumes with its task list: its updates name these ids
                    if (rewind.isObject()) {
                        // Rewound while its agent was let go: the rewind is the resume's (docs/ade-sessions.md).
                        kept.add(rewound(c, textOrNull(rewind, "resumeAt"), textOrNull(rewind, "prompt")));
                    }
                } else if (forkParent != null) {
                    forkOf(c, forkParent, forkAt);
                }
                start(c);
                chats.put(sid, c);
                if (resumeId != null) {
                    replay(c, ClaudeTranscript.shown(kept));
                }
                respond(id, configResult(c));
                advertiseCommands(c);
                askContext(c); // what the context holds before the first prompt: system prompt, tools, memory
            } catch (StartFailure e) {
                deleteQuietly(mcp);
                deleteQuietly(prompt);
                error(id, -32603, String.valueOf(e.getMessage()));
            } catch (IOException | RuntimeException e) {
                deleteQuietly(mcp);
                deleteQuietly(prompt);
                LOG.log(Level.WARNING, "Claude Code CLI: the chat could not start", e);
                error(id, -32603, tr("agent.claudeCli.startFailed", String.valueOf(e.getMessage())));
            }
        });
    }

    /** Puts a reopened chat {@code c} where what was kept of it leaves its CLI: the session, a rewind's, a fork's. */
    private static void resumeAs(Chat c, ClaudeTranscript.Resume state) {
        c.cliSession = state.cliSession();
        c.kept = state.kept();
        c.resumeAt = state.resumeAt();
        c.forkFrom = state.forkFrom();
        c.origin = state.origin();
    }

    /**
     * New chat {@code c} starts as a copy of chat {@code parent}'s conversation as the CLI has it now: its CLI session,
     * at the message a rewind of it waits to resume at. A parent with no conversation yet (rewound to before its first
     * prompt, nothing sent since) gives none: {@code c} starts fresh. The copy is made as {@code c}'s first prompt is
     * sent; until then a restart copies again (the {@link ClaudeTranscript#FORK_UPDATE} kept). With {@code at} (a
     * message of the parent's conversation: Fork from here), the copy ends at that message instead.
     */
    private void forkOf(Chat c, String parent, @Nullable String at) {
        ClaudeTranscript t = config.transcripts();
        ClaudeTranscript.Resume p = t == null
                ? new ClaudeTranscript.Resume(parent, true, null, null, null)
                : ClaudeTranscript.resumeOf(parent, t.read(parent));
        String from = p.forkFrom() != null ? p.forkFrom() : p.kept() ? p.cliSession() : null;
        if (from == null) {
            return;
        }
        String resumeAt = at != null ? at : p.resumeAt();
        c.forkFrom = from;
        c.resumeAt = resumeAt;
        c.origin = new ClaudeTranscript.Fork(from, resumeAt);
        c.kept = false;
        ObjectNode u = m.createObjectNode()
                .put("sessionUpdate", ClaudeTranscript.FORK_UPDATE)
                .put("from", from);
        if (resumeAt != null) {
            u.put("resumeAt", resumeAt);
        }
        keep(c, u);
    }

    /**
     * Rewinds {@code c}'s conversation: its CLI resumes at {@code resumeAt} from its next start; with none, it starts
     * in a new CLI session (a new copy of the fork it started as, if it did). {@code prompt} is the first prompt left
     * out, which a reopened chat no longer shows. Returns the {@link ClaudeTranscript#REWIND_UPDATE} it kept.
     */
    private ObjectNode rewound(Chat c, @Nullable String resumeAt, @Nullable String prompt) {
        ObjectNode u = m.createObjectNode().put("sessionUpdate", ClaudeTranscript.REWIND_UPDATE);
        if (prompt != null) {
            u.put("prompt", prompt);
        }
        if (resumeAt != null) {
            c.resumeAt = resumeAt;
            u.put("resumeAt", resumeAt);
        } else {
            ClaudeTranscript.Fork origin = c.origin;
            c.cliSession = UUID.randomUUID().toString();
            c.kept = false;
            c.forkFrom = origin == null ? null : origin.from();
            c.resumeAt = origin == null ? null : origin.at();
            u.put("cliSession", c.cliSession);
            if (c.forkFrom != null) {
                u.put("forkFrom", c.forkFrom);
            }
            if (c.resumeAt != null) {
                u.put("resumeAt", c.resumeAt);
            }
        }
        keep(c, u);
        return u;
    }

    /** Keeps {@code update}, one of the chat's own facts, with its transcript at once; nothing is sent. */
    private static void keep(Chat c, ObjectNode update) {
        if (c.transcript != null) {
            c.transcript.record(update);
            c.transcript.flush();
        }
    }

    /** A chat could not start, with the message the panel shows. */
    static final class StartFailure extends Exception {
        StartFailure(String message) {
            super(message);
        }
    }

    /**
     * Starts {@code c}'s CLI process and waits for its {@code initialize} answer (the model list, the commands).
     * Work thread.
     */
    private void start(Chat c) throws StartFailure, IOException {
        Path binary = config.binary().get();
        if (binary == null) {
            throw new StartFailure(tr("agent.claudeCli.notFound"));
        }
        if (Boolean.FALSE.equals(signedIn(binary, c.folder))) {
            throw new StartFailure(tr("agent.claudeCli.signedOut"));
        }
        boolean guarded = com.editora.agent.AgentGuards.guarded(c.id); // Auto-fix is on for the chat (D5)
        List<String> argv = ClaudeCli.command(
                binary,
                config.extraArgs(),
                new ClaudeCli.Launch(
                        c.cliSession,
                        c.kept,
                        c.mode,
                        c.model,
                        c.mcpConfig == null ? null : c.mcpConfig.toString(),
                        c.promptFile == null ? null : c.promptFile.toString(),
                        guarded,
                        c.effort,
                        c.addDirs,
                        c.resumeAt,
                        c.forkFrom),
                config.windows());
        com.editora.agent.AgentGuards.started(c.id, guarded);
        Process p = config.starter().start(argv, c.folder);
        // Tracked as every other agent process is: reaped after a crash, listed in the Activity view, and killed by
        // the shutdown hook rather than left racing the JVM's exit at quit (ADE review 2026-12-10, L5).
        com.editora.process.ProcessRegistry.track(
                p,
                com.editora.process.ProcessLabel.of(com.editora.process.ProcessKind.AGENT, "claude", c.folder)
                        .withSession(config.sessionId()));
        c.cancelRequested = false;
        synchronized (c.stderrTail) {
            c.stderrTail.setLength(0);
        }
        c.process = p;
        c.stdin = new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8);
        daemon(() -> readOutput(c, p), "claude-cli-out-" + c.id).start();
        daemon(() -> readErrors(c, p), "claude-cli-err-" + c.id).start();
        CompletableFuture<JsonNode> init = control(c, ClaudeStream.initialize(m, subagents));
        JsonNode answer;
        try {
            answer = init.get(START_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            stop(c);
            throw new StartFailure(tr("agent.claudeCli.startFailed", "interrupted"));
        } catch (ExecutionException | TimeoutException | java.util.concurrent.CancellationException e) {
            String why = stderrOf(c);
            stop(c);
            if (ClaudeStream.looksSignedOut(why)) {
                throw new StartFailure(tr("agent.claudeCli.signedOut"));
            }
            throw new StartFailure(tr(
                    "agent.claudeCli.startFailed",
                    why.isBlank()
                            ? String.valueOf(e.getCause() != null ? e.getCause().getMessage() : e)
                            : why));
        }
        List<ModelChoice> models = new ArrayList<>();
        for (JsonNode mo : answer.path("models")) {
            String value = mo.path("value").asText("");
            if (!value.isBlank()) {
                List<String> efforts = new ArrayList<>();
                if (mo.path("supportsEffort").asBoolean(true)) {
                    mo.path("supportedEffortLevels").forEach(l -> efforts.add(l.asText("")));
                }
                models.add(new ModelChoice(
                        value,
                        mo.path("displayName").asText(value),
                        mo.path("description").asText(""),
                        efforts));
            }
        }
        c.models = List.copyOf(models);
        List<ObjectNode> commands = new ArrayList<>();
        for (JsonNode cmd : answer.path("commands")) {
            String name = cmd.path("name").asText("");
            if (!name.isBlank()) {
                ObjectNode entry = m.createObjectNode()
                        .put("name", name)
                        .put("description", cmd.path("description").asText(""));
                String hint = cmd.path("argumentHint").asText("");
                if (!hint.isBlank()) {
                    entry.putObject("input").put("hint", hint);
                }
                commands.add(entry);
            }
        }
        c.commands = List.copyOf(commands);
    }

    /**
     * Whether the CLI is signed in ({@code claude auth status}); null when it cannot tell (an older CLI, a failure),
     * and the start goes on: the first turn then says so if it is not. Work thread.
     */
    private @Nullable Boolean signedIn(Path binary, Path folder) {
        return signedIn(config.starter(), binary, folder, config.windows(), waits);
    }

    /**
     * Whether {@code claude auth status} says the CLI is signed in; null when it cannot tell (it did not start, did
     * not answer within {@link #AUTH_CHECK_SECONDS}, or did not answer JSON). Blocks: call it off the FX thread.
     */
    public static @Nullable Boolean signedIn(
            Starter starter, Path binary, Path folder, boolean windows, java.util.concurrent.Executor readers) {
        Process p;
        try {
            p = starter.start(ClaudeCli.authStatusCommand(binary, windows), folder);
        } catch (IOException e) {
            return null;
        }
        try {
            p.getOutputStream().close();
            CompletableFuture<byte[]> text = CompletableFuture.supplyAsync(
                    () -> {
                        try (InputStream s = p.getInputStream()) {
                            return s.readAllBytes();
                        } catch (IOException e) {
                            return new byte[0];
                        }
                    },
                    readers);
            readers.execute(() -> {
                try (InputStream s = p.getErrorStream()) {
                    s.transferTo(OutputStream.nullOutputStream());
                } catch (IOException ignored) {
                    // gone
                }
            });
            if (!p.waitFor(AUTH_CHECK_SECONDS, TimeUnit.SECONDS)) {
                return null;
            }
            return parseSignedIn(new String(text.get(5, TimeUnit.SECONDS), StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException | ExecutionException | TimeoutException e) {
            return null;
        } finally {
            p.destroy();
        }
    }

    /** {@code loggedIn} from {@code claude auth status}'s JSON; null when it is not that JSON. */
    static @Nullable Boolean parseSignedIn(String json) {
        try {
            JsonNode n = STATUS_JSON.readTree(json.strip());
            JsonNode v = n == null ? null : n.get("loggedIn");
            return v != null && v.isBoolean() ? v.asBoolean() : null;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * The {@code --mcp-config} file that offers the panel's MCP servers (Editora's tools) to the CLI, owner-only, or
     * null for none. A file, not an argument: a JSON argument does not survive {@code cmd /c} quoting on Windows.
     */
    private @Nullable Path writeMcpConfig(JsonNode servers) throws IOException {
        ObjectNode root = m.createObjectNode();
        ObjectNode all = root.putObject("mcpServers");
        for (JsonNode s : servers) {
            String name = s.path("name").asText("");
            String command = s.path("command").asText("");
            if (name.isBlank() || command.isBlank()) {
                continue; // an http server: the panel offers none to this agent
            }
            ObjectNode server = all.putObject(name).put("type", "stdio").put("command", command);
            ArrayNode args = server.putArray("args");
            s.path("args").forEach(args::add);
            ObjectNode env = server.putObject("env");
            for (JsonNode e : s.path("env")) {
                env.put(e.path("name").asText(""), e.path("value").asText(""));
            }
        }
        if (all.isEmpty()) {
            return null;
        }
        return ownerOnlyTempFile("editora-claude-mcp-", ".json", root.toString());
    }

    /**
     * What is added to the CLI's system prompt ({@code --append-system-prompt-file}): the ask to prefer Editora's tools
     * when {@code preferTools}, then the standing instructions ({@code instructions}, null for none,
     * docs/ade-harness-wants.md, H2); null when neither. Pure.
     */
    static @Nullable String appendedPrompt(boolean preferTools, @Nullable String instructions) {
        String rules = instructions == null || instructions.isBlank() ? null : instructions.strip();
        if (!preferTools) {
            return rules;
        }
        return rules == null ? ClaudeCli.EDITORA_TOOLS_PROMPT : ClaudeCli.EDITORA_TOOLS_PROMPT.strip() + "\n\n" + rules;
    }

    /** Whether the panel offers Editora's own MCP server ({@value #EDITORA_SERVER}) among {@code servers}. Pure. */
    static boolean offersEditora(JsonNode servers) {
        for (JsonNode s : servers) {
            if (EDITORA_SERVER.equals(s.path("name").asText(""))
                    && !s.path("command").asText("").isBlank()) {
                return true;
            }
        }
        return false;
    }

    /** A new temporary file only its owner may read, holding {@code text}. */
    private static Path ownerOnlyTempFile(String prefix, String suffix, String text) throws IOException {
        Path file;
        try {
            file = Files.createTempFile(
                    prefix, suffix, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } catch (UnsupportedOperationException notPosix) {
            file = Files.createTempFile(prefix, suffix);
        }
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }

    private static void deleteQuietly(@Nullable Path file) {
        if (file != null) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
                // a temp file: the system cleans it
            }
        }
    }

    private Chat chat(JsonNode params) {
        Chat c = chats.get(params.path("sessionId").asText());
        if (c == null) {
            throw new IllegalArgumentException(
                    "Unknown session: " + params.path("sessionId").asText());
        }
        return c;
    }

    private void prompt(JsonNode id, JsonNode params) {
        Chat c = chat(params);
        synchronized (c.turnLock) {
            if (c.turn != null) {
                error(id, -32602, "A turn is already running in this chat.");
                return;
            }
            c.turn = id;
        }
        ArrayNode content = promptContent(m, params.path("prompt"));
        String uuid = messageId(params);
        synchronized (c.turnLock) {
            c.awaiting.clear();
            c.awaiting.add(uuid);
        }
        if (c.transcript != null) {
            c.transcript.record(shownMessage(c, params, uuid, false));
        }
        c.cancelRequested = false;
        work.submit(() -> {
            try {
                Process p = c.process;
                if (p == null || !p.isAlive()) {
                    start(c); // stopped, or ended: --resume when the CLI kept the chat
                    advertiseCommands(c);
                }
                writeCli(c, ClaudeStream.userMessage(m, content, uuid));
            } catch (StartFailure e) {
                endTurn(c, c.cancelRequested ? null : String.valueOf(e.getMessage()), turnEnd(c));
            } catch (IOException | RuntimeException e) {
                endTurn(
                        c,
                        c.cancelRequested ? null : tr("agent.claudeCli.startFailed", String.valueOf(e.getMessage())),
                        turnEnd(c));
            }
        });
    }

    /**
     * {@value #STEER}: {@code params.prompt} goes to the CLI now, into the turn that runs. Refused when no turn runs, or
     * Stop was asked: the client sends it as a prompt of its own then. Answered once written; the turn ends once the
     * CLI has answered it too ({@link #finish}). Written on the start thread, after the turn's own prompt.
     */
    private void steer(JsonNode id, JsonNode params) {
        Chat c = chat(params);
        ArrayNode content = promptContent(m, params.path("prompt"));
        String uuid = messageId(params);
        synchronized (c.turnLock) {
            if (c.turn == null || c.cancelRequested) {
                error(id, -32002, "No turn is running in this chat.");
                return;
            }
            c.awaiting.add(uuid); // before the write: a result that comes first still waits for it
        }
        if (c.transcript != null) {
            c.transcript.record(shownMessage(c, params, uuid, true));
        }
        work.submit(() -> {
            try {
                writeCli(c, ClaudeStream.userMessage(m, content, uuid));
                respond(id, m.createObjectNode());
            } catch (IOException | RuntimeException e) {
                synchronized (c.turnLock) {
                    c.awaiting.remove(uuid);
                }
                error(id, -32002, String.valueOf(e.getMessage()));
            }
        });
    }

    /**
     * {@value #REWIND}: the CLI is stopped, and started again at {@code resumeAt} (or in a new session, for a rewind
     * to before the first prompt), so the agent no longer has the turns from {@code prompt} on. Refused while a turn
     * runs. Answered once the CLI runs again; a CLI that does not start is the error.
     */
    private void rewindConversation(JsonNode id, JsonNode params) {
        Chat c = chat(params);
        String resumeAt = textOrNull(params, "resumeAt");
        if (resumeAt != null && !uuid(resumeAt)) {
            throw new IllegalArgumentException("Not a message id: " + resumeAt);
        }
        String prompt = textOrNull(params, "prompt");
        if (c.turn != null || c.cliTurn) {
            error(id, -32602, "A turn is running in this chat: stop it first.");
            return;
        }
        work.submit(() -> {
            stop(c); // what it runs with is the conversation it has: started again, it has the rewound one
            rewound(c, resumeAt, prompt);
            try {
                start(c);
                advertiseCommands(c);
                respond(id, m.createObjectNode());
                askContext(c); // the rewound conversation is shorter
            } catch (StartFailure e) {
                error(id, -32603, String.valueOf(e.getMessage()));
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.WARNING, "Claude Code CLI: the rewound chat could not start", e);
                error(id, -32603, tr("agent.claudeCli.startFailed", String.valueOf(e.getMessage())));
            }
        });
    }

    /** The uuid the client gave the message ({@code _meta.editora.messageId}), or a new one. */
    private static String messageId(JsonNode params) {
        String given = textOrNull(params.path(ClaudeTranscript.META).path(ClaudeTranscript.EDITORA), "messageId");
        return given != null && uuid(given) ? given : UUID.randomUUID().toString();
    }

    private static boolean uuid(String text) {
        try {
            return UUID.fromString(text).toString().equalsIgnoreCase(text);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** The prompt as its transcript keeps it: what was typed, its uuid, and whether it was sent during the turn. */
    private ObjectNode shownMessage(Chat c, JsonNode params, String uuid, boolean duringTurn) {
        ObjectNode u = c.updates.chunk("user_message_chunk", shownPrompt(params.path("prompt")));
        ObjectNode meta = u.putObject(ClaudeTranscript.META).putObject(ClaudeTranscript.EDITORA);
        meta.put("messageId", uuid);
        if (duringTurn) {
            meta.put("duringTurn", true);
        }
        return u;
    }

    /**
     * The prompt as the CLI's content blocks: its text blocks joined, an embedded file given with its text, a link by
     * its URI, and an image as an {@code image} block (one of a type the CLI does not take is named, like a link).
     * Pure.
     */
    static ArrayNode promptContent(ObjectMapper m, JsonNode blocks) {
        ArrayNode content = m.createArrayNode();
        StringBuilder sb = new StringBuilder();
        for (JsonNode b : blocks) {
            String type = b.path("type").asText();
            String mime = b.path("mimeType").asText("");
            if (type.equals("image")
                    && ClaudeStream.imageType(mime)
                    && b.path("data").isTextual()) {
                flushText(content, sb);
                content.add(ClaudeStream.image(m, mime, b.path("data").asText()));
                continue;
            }
            String piece = switch (type) {
                case "text" -> b.path("text").asText();
                case "resource_link", "image" -> "[attached: " + b.path("uri").asText() + "]";
                case "resource" -> {
                    JsonNode res = b.path("resource");
                    yield "<attached uri=\"" + res.path("uri").asText() + "\">\n"
                            + res.path("text").asText() + "\n</attached>";
                }
                default -> "";
            };
            if (!piece.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append("\n\n");
                }
                sb.append(piece);
            }
        }
        flushText(content, sb);
        if (content.isEmpty()) {
            content.addObject().put("type", "text").put("text", "");
        }
        return content;
    }

    /**
     * A reopened chat's transcript, as it was shown ({@code kept}, read from its file), before {@code session/resume}
     * is answered: the panel shows what comes then as the chat's past. A tool call that never ended is shown ended.
     * The work thread.
     */
    private void replay(Chat c, List<ObjectNode> kept) {
        // Open calls by session ("" for the chat's own), and the subagents still running when the file ended.
        Map<String, java.util.Set<String>> open = new java.util.LinkedHashMap<>();
        java.util.Set<String> running = new java.util.LinkedHashSet<>();
        for (ObjectNode u : kept) {
            String child = ClaudeTranscript.sessionOf(u);
            String sid = child == null ? c.id : child;
            String kind = u.path("sessionUpdate").asText();
            if (!subagents && (child != null || kind.equals("subagent_update"))) {
                continue; // a client that shows no subagents is not sent theirs
            }
            String call = u.path("toolCallId").asText("");
            java.util.Set<String> calls = open.computeIfAbsent(sid, k -> new java.util.LinkedHashSet<>());
            if (kind.equals("tool_call")) {
                calls.add(call);
            } else if (kind.equals("tool_call_update")
                    && !u.path("status").asText().equals("in_progress")
                    && !u.path("status").asText().equals("pending")) {
                calls.remove(call);
            } else if (kind.equals("subagent_update") && u.path("state").isObject()) {
                String state = u.path("state").path("state").asText();
                String sub = u.path("sessionId").asText();
                if (state.equals("idle")) {
                    running.remove(sub);
                } else {
                    running.add(sub);
                }
            }
            show(c, sid, u);
        }
        for (Map.Entry<String, java.util.Set<String>> e : open.entrySet()) {
            for (String call : e.getValue()) {
                show(
                        c,
                        e.getKey(),
                        m.createObjectNode()
                                .put("sessionUpdate", "tool_call_update")
                                .put("toolCallId", call)
                                .put("status", "failed"));
            }
        }
        for (String sub : running) {
            // The process that ran it is gone: a reopened chat's subagent will not report.
            ObjectNode u =
                    m.createObjectNode().put("sessionUpdate", "subagent_update").put("sessionId", sub);
            u.putObject("state").put("state", "idle").put("stopReason", "cancelled");
            u.putNull("capabilities");
            show(c, c.id, u);
        }
    }

    /**
     * The prompt as the transcript shows it again: what was typed, and each attachment by its name (an embedded file's
     * text is not kept). Pure.
     */
    static String shownPrompt(JsonNode blocks) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode b : blocks) {
            String piece = switch (b.path("type").asText()) {
                case "text" -> b.path("text").asText();
                case "image" -> "[image: " + attachmentName(b.path("uri").asText()) + "]";
                case "resource_link" ->
                    "[attached: " + attachmentName(b.path("uri").asText()) + "]";
                case "resource" ->
                    "[attached: "
                            + attachmentName(b.path("resource").path("uri").asText()) + "]";
                default -> "";
            };
            if (!piece.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append("\n\n");
                }
                sb.append(piece);
            }
        }
        return sb.toString();
    }

    private static String attachmentName(String uri) {
        int slash = uri.lastIndexOf('/');
        return slash >= 0 && slash < uri.length() - 1 ? uri.substring(slash + 1) : uri;
    }

    private static void flushText(ArrayNode content, StringBuilder sb) {
        if (sb.length() > 0) {
            content.addObject().put("type", "text").put("text", sb.toString());
            sb.setLength(0);
        }
    }

    /** How a turn that could not run ends: cancelled when Stop came first. */
    private static String turnEnd(Chat c) {
        return c.cancelRequested ? "cancelled" : "end_turn";
    }

    /** Stop: the CLI's {@code interrupt}, then, if the turn has not ended in a while, the process is killed. */
    private void cancel(Chat c) {
        if (c.turn == null) {
            if (c.cliTurn) {
                sendQuietly(c, m.createObjectNode().put("subtype", "interrupt")); // the CLI's own turn
            }
            return;
        }
        c.cancelRequested = true;
        try {
            control(c, m.createObjectNode().put("subtype", "interrupt"));
        } catch (IOException e) {
            stop(c);
            return;
        }
        Process p = c.process;
        CompletableFuture.runAsync(
                () -> {
                    if (c.turn != null && c.process == p) {
                        LOG.fine("Claude Code CLI: no end after interrupt; stopping the process");
                        stop(c); // the reader then ends the turn as cancelled
                    }
                },
                CompletableFuture.delayedExecutor(INTERRUPT_GRACE_MILLIS, TimeUnit.MILLISECONDS, waits));
    }

    /**
     * {@code session/cancel} on a subagent's child session: the CLI is asked to stop it ({@code stop_task}). Its end
     * comes as the CLI's {@code task_notification}. An unknown or ended child: nothing.
     */
    private void stopSubagent(String childSession) {
        for (Chat c : chats.values()) {
            String agent;
            synchronized (c.updates) {
                agent = c.updates.runningAgent(childSession);
            }
            if (agent != null) {
                sendQuietly(c, m.createObjectNode().put("subtype", "stop_task").put("task_id", agent));
                return;
            }
        }
    }

    private ObjectNode setModel(Chat c, String model) {
        if (model.isBlank()) {
            throw new IllegalArgumentException("No model given.");
        }
        c.model = model;
        sendQuietly(c, m.createObjectNode().put("subtype", "set_model").put("model", model));
        return configResult(c);
    }

    /**
     * Puts {@code c} in effort level {@code level} ({@value #DEFAULT_EFFORT}: the CLI's own): a running CLI switches
     * at once ({@code apply_flag_settings} with {@code effortLevel}, which takes effect from its next request), a
     * stopped one starts in it ({@code --effort}), and the level is kept with the chat's transcript for its next
     * reopening. The answer is the selectors with the new level.
     */
    private ObjectNode setEffort(Chat c, String level) {
        String chosen = DEFAULT_EFFORT.equals(level) ? null : level;
        if (chosen != null && !ClaudeCli.EFFORTS.contains(chosen)) {
            throw new IllegalArgumentException("Unknown effort level: " + level);
        }
        c.effort = chosen;
        ObjectNode request = m.createObjectNode().put("subtype", "apply_flag_settings");
        ObjectNode settings = request.putObject("settings");
        if (chosen == null) {
            settings.putNull("effortLevel"); // back to the CLI's own level for the model
        } else {
            settings.put("effortLevel", chosen);
        }
        sendQuietly(c, request);
        if (c.transcript != null) {
            c.transcript.record(m.createObjectNode()
                    .put("sessionUpdate", ClaudeTranscript.EFFORT_UPDATE)
                    .put("effort", chosen == null ? DEFAULT_EFFORT : chosen));
        }
        return configResult(c);
    }

    /**
     * The effort levels {@code c}'s model supports, lowest first: those {@code initialize} listed for it; for a model
     * it did not list, those of any model it listed. Empty when the CLI named none (an older CLI), and then no effort
     * selector is offered.
     */
    static List<String> effortsOf(List<ModelChoice> models, String model) {
        String current = model.isBlank() ? DEFAULT_EFFORT : model;
        java.util.Set<String> any = new java.util.HashSet<>();
        for (ModelChoice mo : models) {
            if (mo.value().equals(current)) {
                return ClaudeCli.EFFORTS.stream().filter(mo.efforts()::contains).toList();
            }
            any.addAll(mo.efforts());
        }
        return ClaudeCli.EFFORTS.stream().filter(any::contains).toList();
    }

    /**
     * Switches {@code c} to {@code modeId}: the answer is the selectors with the new mode, and the CLI is asked for
     * it. What the CLI then says (it took another mode, or refused) moves the selector with a
     * {@code config_option_update}, sent only once {@code answered} completes: the caller completes it after writing
     * the answer, so the update always follows it. Sent first, the answer (which says the asked-for mode) would come
     * after it and put the selector back on a mode the CLI refused.
     */
    private ObjectNode setMode(Chat c, String modeId, CompletableFuture<Void> answered) {
        ClaudeCli.Mode mode = ClaudeCli.Mode.from(modeId);
        if (mode == null) {
            throw new IllegalArgumentException("Unknown mode: " + modeId);
        }
        ClaudeCli.Mode before = c.mode;
        c.mode = mode;
        Process p = c.process;
        if (p != null && p.isAlive()) {
            try {
                CompletableFuture<JsonNode> cli = control(
                        c,
                        m.createObjectNode()
                                .put("subtype", "set_permission_mode")
                                .put("mode", mode.cliMode));
                answered.thenCompose(v -> cli).whenComplete((answer, refused) -> {
                    if (refused == null) {
                        follow(c, answer.path("mode").asText("")); // the mode the CLI took
                    } else if (c.mode == mode) {
                        // e.g. Auto, which the plan or the model may not have: the CLI keeps its mode
                        LOG.log(Level.FINE, "Claude Code CLI: mode " + mode.cliMode + " refused", refused);
                        c.mode = before;
                        update(c, "config_option_update", u -> addConfigOptions(u, c));
                    }
                });
            } catch (IOException e) {
                LOG.log(Level.FINE, "Claude Code CLI: a control request failed", e);
            }
        }
        return configResult(c);
    }

    /**
     * The CLI says it runs in {@code cliMode} (its {@code init}, a {@code status}, or its answer to a switch): when that
     * is not the chat's mode (no Auto for this plan or model, a setting that chose another), the chat takes the CLI's
     * mode and the panel's selector follows. A blank or unknown mode changes nothing.
     */
    private void follow(Chat c, String cliMode) {
        ClaudeCli.Mode mode = ClaudeCli.Mode.from(cliMode);
        if (mode != null && mode != c.mode) {
            c.mode = mode;
            update(c, "config_option_update", u -> addConfigOptions(u, c));
        }
    }

    /** Sends a control request to a running CLI; one that is not running takes the setting at its next start. */
    private void sendQuietly(Chat c, ObjectNode request) {
        Process p = c.process;
        if (p == null || !p.isAlive()) {
            return;
        }
        try {
            control(c, request);
        } catch (IOException e) {
            LOG.log(Level.FINE, "Claude Code CLI: a control request failed", e);
        }
    }

    // --- the selectors -------------------------------------------------------------------------------------

    private ObjectNode configResult(Chat c) {
        ObjectNode r = m.createObjectNode().put("sessionId", c.id);
        addConfigOptions(r, c);
        return r;
    }

    private void addConfigOptions(ObjectNode r, Chat c) {
        ArrayNode options = r.putArray("configOptions");
        List<ModelChoice> models = new ArrayList<>(c.models);
        String current = c.model.isBlank() ? "default" : c.model;
        if (models.stream().noneMatch(mo -> mo.value().equals(current))) {
            models.add(0, new ModelChoice(current, current, ""));
        }
        ObjectNode select = options.addObject()
                .put("type", "select")
                .put("category", "model")
                .put("id", MODEL_OPTION)
                .put("name", tr("agent.selector.model"))
                .put("currentValue", current);
        ArrayNode values = select.putArray("options");
        for (ModelChoice mo : models) {
            ObjectNode o = values.addObject().put("value", mo.value()).put("name", mo.name());
            if (!mo.description().isBlank()) {
                o.put("description", mo.description());
            }
        }
        ObjectNode modes = options.addObject()
                .put("type", "select")
                .put("category", "mode")
                .put("id", MODE_OPTION)
                .put("name", tr("agent.selector.mode"))
                .put("currentValue", c.mode.id);
        ArrayNode modeValues = modes.putArray("options");
        for (ClaudeCli.Mode mode : ClaudeCli.Mode.values()) {
            modeValues
                    .addObject()
                    .put("value", mode.id)
                    .put("name", mode.title())
                    .put("description", mode.description());
        }
        List<String> levels = effortsOf(c.models, c.model);
        if (levels.isEmpty()) {
            return; // no level the CLI says it takes: no selector, and the ADE shows no effort chip
        }
        String effort = c.effort;
        ObjectNode efforts = options.addObject()
                .put("type", "select")
                .put("category", com.editora.agent.AcpJson.EFFORT_CATEGORY)
                .put("id", EFFORT_OPTION)
                .put("name", tr("agent.selector.effort"))
                .put("currentValue", effort == null ? DEFAULT_EFFORT : effort);
        ArrayNode effortValues = efforts.putArray("options");
        effortValues
                .addObject()
                .put("value", DEFAULT_EFFORT)
                .put("name", tr("agent.claudeCli.effort.default"))
                .put("description", tr("agent.claudeCli.effort.default.description"));
        for (String level : levels) {
            effortValues.addObject().put("value", level).put("name", ClaudeCli.effortTitle(level));
        }
        if (effort != null && !levels.contains(effort)) {
            // kept from before a switch to a model that does not list it: shown, so the chip says what is asked for
            effortValues.addObject().put("value", effort).put("name", ClaudeCli.effortTitle(effort));
        }
    }

    private void advertiseCommands(Chat c) {
        if (c.commands.isEmpty()) {
            return;
        }
        update(c, "available_commands_update", u -> {
            ArrayNode list = u.putArray("availableCommands");
            c.commands.forEach(list::add);
        });
    }

    // --- the CLI's output ----------------------------------------------------------------------------------

    private void readOutput(Chat c, Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                ClaudeStream.Event e = ClaudeStream.parse(m, line);
                if (e != null) {
                    try {
                        onEvent(c, e);
                    } catch (RuntimeException failure) {
                        LOG.log(Level.WARNING, "Claude Code CLI: an event could not be shown", failure);
                    }
                }
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "Claude Code CLI: its output ended", e);
        } finally {
            ended(c, p);
        }
    }

    private void readErrors(Chat c, Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                synchronized (c.stderrTail) {
                    c.stderrTail.append(line).append('\n');
                    if (c.stderrTail.length() > 4_000) {
                        c.stderrTail.delete(0, c.stderrTail.length() - 4_000);
                    }
                }
            }
        } catch (IOException ignored) {
            // gone
        }
    }

    private static String stderrOf(Chat c) {
        synchronized (c.stderrTail) {
            return c.stderrTail.toString().strip();
        }
    }

    /** The process {@code p} ended: a turn still in flight ends with it (cancelled after a Stop). */
    private void ended(Chat c, Process p) {
        if (c.process != p) {
            return; // replaced by a new start (a rewind): the requests waiting now are the new process's
        }
        c.controls.values().forEach(f -> f.completeExceptionally(new IOException("The Claude Code CLI ended.")));
        c.controls.clear();
        c.process = null;
        c.stdin = null;
        c.cliTurn = false;
        c.shells = 0; // its background commands went with it
        background(c);
        List<ClaudeUpdates.Routed> gone;
        synchronized (c.updates) {
            gone = c.updates.endAll(); // its subagents went with it, background ones too
        }
        gone.forEach(r -> send(c, r));
        if (c.turn == null) {
            return;
        }
        if (c.cancelRequested) {
            endTurn(c, null, "cancelled");
            return;
        }
        try {
            p.waitFor(2, TimeUnit.SECONDS); // the exit status and the last of stderr
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        String why = stderrOf(c);
        endTurn(
                c,
                ClaudeStream.looksSignedOut(why)
                        ? tr("agent.claudeCli.signedOut")
                        : tr("agent.claudeCli.exited", p.isAlive() ? "?" : String.valueOf(p.exitValue()), why),
                "end_turn");
    }

    private void onEvent(Chat c, ClaudeStream.Event e) {
        switch (e) {
            case ClaudeStream.ControlResponse r -> {
                CompletableFuture<JsonNode> f = c.controls.remove(r.requestId());
                if (f != null) {
                    if (r.ok()) {
                        f.complete(r.response());
                    } else {
                        f.completeExceptionally(new IOException(r.error()));
                    }
                }
            }
            case ClaudeStream.ControlRequest r -> waits.submit(() -> answer(c, r));
            case ClaudeStream.Init i -> {
                if (c.turn == null) {
                    c.cliTurn = true; // no prompt of ours: the CLI started this turn itself
                    background(c);
                }
                follow(c, i.permissionMode());
            }
            case ClaudeStream.ModeChanged mc -> follow(c, mc.permissionMode());
            case ClaudeStream.Compacted k -> {
                // The transcript's Compacted divider (H9); kept, so a reopened chat shows it where it was. The meter
                // shows the emptied context now rather than at the turn's end.
                send(c, new com.editora.agent.AcpJson.Compacted(k.trigger(), k.preTokens()).toUpdate(m));
                askContext(c);
            }
            case ClaudeStream.UserEcho echo -> {
                if (echo.parentToolUseId() == null) {
                    // Taken in: the CLI keeps the session with it, past a rewind's resume point and a fork's copy.
                    c.kept = true;
                    c.resumeAt = null;
                    c.forkFrom = null;
                }
            }
            case ClaudeStream.RateLimit r -> planUsage.observe(r);
            case ClaudeStream.BackgroundTasks b -> {
                c.shells = b.shells();
                background(c);
            }
            case ClaudeStream.Result r -> finish(c, r);
            case ClaudeStream.Assistant a
            when a.model().equals("<synthetic>")
                    && a.blocks().stream()
                            .anyMatch(
                                    b -> b instanceof ClaudeStream.Text t && ClaudeStream.looksSignedOut(t.text())) -> {
                // the CLI's own "Not logged in" message: the result says it with what to do
            }
            case ClaudeStream.ToolResults r -> {
                List<ClaudeUpdates.Routed> first = new ArrayList<>();
                String session;
                synchronized (c.updates) {
                    if (c.updates.leftOut(r)) {
                        return; // a subagent's, and the client shows none
                    }
                    session = c.updates.sessionOf(r, first);
                }
                first.forEach(u -> send(c, u));
                for (ClaudeStream.ToolResult result : r.results()) {
                    ObjectNode u;
                    Path edited;
                    List<ClaudeUpdates.Routed> after;
                    synchronized (c.updates) {
                        String path = c.updates.editedPath(result.toolUseId());
                        edited = path == null ? null : local(c.folder, c.realFolder, path);
                        u = c.updates.toolResult(result, edited == null ? null : readText(edited));
                        after = session == null ? c.updates.afterResult(r, result) : List.of();
                    }
                    send(c, new ClaudeUpdates.Routed(session, u));
                    after.forEach(a -> send(c, a));
                    if (edited != null && !result.error()) {
                        afterWrite(edited); // a subagent's edits too: they changed the user's files
                    }
                }
                if (r.parentToolUseId() == null) {
                    named(c, r.uuid());
                }
            }
            case ClaudeStream.Assistant a
            when a.parentToolUseId() == null && !a.uuid().isBlank() -> {
                List<ClaudeUpdates.Routed> updates;
                synchronized (c.updates) {
                    updates = c.updates.route(e);
                }
                updates.forEach(u -> send(c, u));
                named(c, a.uuid());
            }
            default -> {
                List<ClaudeUpdates.Routed> updates;
                synchronized (c.updates) {
                    updates = c.updates.route(e);
                }
                updates.forEach(u -> send(c, u));
            }
        }
    }

    /**
     * Tells the client what the chat runs with no prompt's turn of its own ({@link AcpJson#BACKGROUND_UPDATE}): its
     * background commands and a turn the CLI started itself, when that changed since it was last told. A client that
     * knew of neither would show the chat idle while a background command runs, and let it go (an idle release
     * stops the CLI and its commands).
     */
    private void background(Chat c) {
        AcpJson.Background now = new AcpJson.Background(c.shells, c.cliTurn);
        synchronized (c.turnLock) {
            if (now.equals(c.told)) {
                return;
            }
            c.told = now;
        }
        send(c, now.toUpdate(m));
    }

    /**
     * Tells the client the uuid of the chat's message just shown ({@link ClaudeTranscript#MESSAGE_UPDATE}), kept with
     * the transcript: where a rewind of the conversation may resume. Nothing for a line with none.
     */
    private void named(Chat c, String uuid) {
        if (!uuid.isBlank()) {
            update(c, ClaudeTranscript.MESSAGE_UPDATE, u -> u.put("messageId", uuid));
        }
    }

    /**
     * Asks {@code c}'s CLI how full the context is and what fills it ({@code get_context_usage}, what {@code /context}
     * shows) and sends the answer as a {@code usage_update} with the window's size and its parts, without holding the
     * calling thread. A CLI that is not running, does not know the request or does not answer in
     * {@link #MCP_SECONDS} sends nothing: the meter keeps what it had.
     */
    private void askContext(Chat c) {
        Process p = c.process;
        if (p == null || !p.isAlive()) {
            return;
        }
        CompletableFuture<JsonNode> asked;
        try {
            asked = control(c, ClaudeStream.contextUsageRequest(m));
        } catch (IOException e) {
            LOG.log(Level.FINE, "Claude Code CLI: the context usage request failed", e);
            return;
        }
        asked.orTimeout(MCP_SECONDS, TimeUnit.SECONDS).whenComplete((answer, failed) -> {
            if (failed != null) {
                c.controls.values().removeIf(f -> f == asked); // an older CLI that never answers keeps no future here
                return;
            }
            ClaudeStream.ContextUsage usage = ClaudeStream.contextUsage(answer);
            if (usage != null && chats.get(c.id) == c) {
                ObjectNode u;
                synchronized (c.updates) {
                    u = c.updates.contextUpdate(usage);
                }
                send(c, u);
            }
        });
    }

    /** The turn's {@code result}: says why it failed, if it did, and answers the prompt. */
    private void finish(Chat c, ClaudeStream.Result r) {
        askContext(c); // the turn changed what the context holds (and a compaction emptied it)
        if (!r.sessionId().isBlank() && !r.signedOut()) {
            c.kept = true;
            c.resumeAt = null; // an answered prompt: the CLI keeps the session with it (an echo says so first)
            c.forkFrom = null;
        }
        if (r.ownTurn()) {
            // The end of a turn the CLI started itself, never a prompt's: a prompt written meanwhile has its own
            // result after it (Claude Code CLI 2.1.332, recorded in subagents-queued.jsonl).
            c.cliTurn = false;
            background(c);
            if (r.isError() && !r.interrupted()) {
                String detail = !r.text().isBlank() ? r.text() : String.join("\n", r.errors());
                send(
                        c,
                        c.updates.chunk(
                                "agent_message_chunk",
                                tr("agent.claudeCli.turnFailed", detail.isBlank() ? r.subtype() : detail)));
            }
            return;
        }
        if (c.cancelRequested || r.interrupted()) {
            endTurn(c, null, "cancelled");
            return;
        }
        String message = null;
        if (r.signedOut()) {
            message = tr("agent.claudeCli.signedOut");
        } else if (r.isError()) {
            String detail = !r.text().isBlank() ? r.text() : String.join("\n", r.errors());
            message = tr("agent.claudeCli.turnFailed", detail.isBlank() ? r.subtype() : detail);
        }
        String stop = r.subtype().equals("error_max_turns") ? "max_turn_requests" : "end_turn";
        boolean goesOn;
        synchronized (c.turnLock) {
            // A message written during the turn that it did not take in runs as a turn of its own next (CLI 2.1.332,
            // steer.jsonl): this turn ends with that one's result. A CLI that names no message ends it here.
            r.userMessageUuids().forEach(c.awaiting::remove);
            goesOn = c.turn != null && !r.userMessageUuids().isEmpty() && !c.awaiting.isEmpty();
            if (!goesOn) {
                c.awaiting.clear();
            }
        }
        if (goesOn) {
            if (message != null) {
                send(c, c.updates.chunk("agent_message_chunk", message));
            }
            return;
        }
        endTurn(c, message, stop);
    }

    private void endTurn(Chat c, @Nullable String message, String stopReason) {
        JsonNode id;
        synchronized (c.turnLock) { // the result, the process's end and a failed start may all try
            id = c.turn;
            c.turn = null;
            c.awaiting.clear();
        }
        if (id == null) {
            return;
        }
        if (message != null) {
            send(c, c.updates.chunk("agent_message_chunk", message));
        }
        if (c.transcript != null) {
            c.transcript.flush();
        }
        respond(id, m.createObjectNode().put("stopReason", stopReason));
    }

    // --- the CLI's requests --------------------------------------------------------------------------------

    /** Answers one of the CLI's control requests: a permission, the before-write hook. A wait thread. */
    private void answer(Chat c, ClaudeStream.ControlRequest r) {
        String reply;
        try {
            reply = switch (r.subtype()) {
                case "can_use_tool" -> ClaudeStream.controlSuccess(m, r.requestId(), permission(c, r.request()));
                case "hook_callback" ->
                    switch (r.request().path("callback_id").asText()) {
                        case ClaudeStream.BEFORE_WRITE_HOOK ->
                            ClaudeStream.controlSuccess(m, r.requestId(), beforeWrite(c, r.request()));
                        case ClaudeStream.OUTWARD_HOOK ->
                            ClaudeStream.controlSuccess(m, r.requestId(), outward(c, r.request()));
                        case ClaudeStream.LIMITS_HOOK ->
                            ClaudeStream.controlSuccess(
                                    m, r.requestId(), ClaudeStream.hookAnswer(m, limited(c, r.request())));
                        case ClaudeStream.READ_HOOK ->
                            ClaudeStream.controlSuccess(
                                    m, r.requestId(), ClaudeStream.hookAnswer(m, readLimited(c, r.request())));
                        default -> ClaudeStream.controlSuccess(m, r.requestId(), ClaudeStream.hookAnswer(m, null));
                    };
                default -> ClaudeStream.controlError(m, r.requestId(), "Not supported by Editora: " + r.subtype());
            };
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            reply = ClaudeStream.controlSuccess(m, r.requestId(), ClaudeStream.deny(m, "Stopped by the user.", true));
        }
        try {
            writeCli(c, reply);
        } catch (IOException e) {
            LOG.log(Level.FINE, "Claude Code CLI: an answer could not be sent", e);
        }
    }

    /**
     * The before-write hook: the file's text is kept for the tool card's diff and the host keeps its Local History
     * copy (and may refuse the change).
     */
    private ObjectNode beforeWrite(Chat c, JsonNode request) throws InterruptedException {
        JsonNode input = request.path("input");
        JsonNode toolInput = input.path("tool_input");
        String given = toolInput
                .path("file_path")
                .asText(toolInput.path("notebook_path").asText(""));
        if (given.isBlank()) {
            return ClaudeStream.hookAnswer(m, null);
        }
        Path file = local(c.folder, c.realFolder, given);
        String limited =
                com.editora.agent.AgentLimits.refusal(c.id, com.editora.agent.AgentLimits.Tool.EDIT, file); // C9
        if (limited != null) {
            return ClaudeStream.hookAnswer(m, limited);
        }
        String text = readText(file);
        String toolUseId =
                request.path("tool_use_id").asText(input.path("tool_use_id").asText(""));
        if (text != null && !toolUseId.isBlank()) {
            synchronized (c.updates) {
                c.updates.rememberBefore(toolUseId, text);
            }
        }
        String refusal;
        try {
            refusal = config.beforeWrite().beforeWrite(file);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Claude Code CLI: keeping a copy before a write failed", e);
            refusal = tr("agent.claudeCli.noHistoryCopy", file.toString());
        }
        return ClaudeStream.hookAnswer(m, refusal);
    }

    /**
     * The outward gate's hook, before every Bash call (H5 of docs/ade-harness-wants.md, D4): in a chat the ADE watches
     * ({@link com.editora.agent.AgentOutward#watch}), a command that pushes another branch, opens a pull request,
     * publishes, deploys or sends mail is asked about on the chat's card first, in every permission mode, bypass
     * included. Allowed, it runs without the CLI's own check (one card, not two); rejected, the model is told so. Any
     * other command goes on to the CLI's own permission check. A wait thread.
     */
    private ObjectNode outward(Chat c, JsonNode request) throws InterruptedException {
        JsonNode input = request.path("input");
        JsonNode toolInput = input.path("tool_input");
        String command = toolInput.path("command").asText("");
        String limited =
                com.editora.agent.AgentLimits.refusal(c.id, com.editora.agent.AgentLimits.Tool.RUN, null); // C9
        if (limited != null) {
            return ClaudeStream.hookAnswer(m, limited);
        }
        com.editora.agent.AgentOutward.Hit hit = com.editora.agent.AgentOutward.asks(c.id, command);
        if (hit == null) {
            return ClaudeStream.hookAnswer(m, null);
        }
        if (com.editora.agent.AgentGuards.guarded(c.id) && com.editora.agent.AgentGuards.refusal(command) != null) {
            return ClaudeStream.hookAnswer(m, null); // Auto-fix's deny rules refuse it without a card (D5)
        }
        String toolUseId =
                request.path("tool_use_id").asText(input.path("tool_use_id").asText("outward-" + nextRequestId.get()));
        String child = childOf(c, request.has("agent_id") ? request : input);
        ObjectNode params = m.createObjectNode().put("sessionId", child == null ? c.id : child);
        ObjectNode call = params.putObject("toolCall")
                .put("toolCallId", toolUseId)
                .put("title", ClaudeUpdates.describe("Bash", toolInput).title())
                .put("kind", "execute");
        call.putObject("rawInput").put("command", command);
        call.putArray("content");
        ArrayNode options = params.putArray("options");
        options.addObject()
                .put("optionId", "allow_once")
                .put("name", tr("agent.option.allow"))
                .put("kind", "allow_once");
        options.addObject()
                .put("optionId", "reject_once")
                .put("name", tr("agent.option.reject"))
                .put("kind", "reject_once");
        JsonNode result = ask(c, child, params);
        if (result == null) {
            return ClaudeStream.hookDecision(m, false, "Stopped by the user.");
        }
        if (result.isMissingNode()) {
            return ClaudeStream.hookDecision(m, false, "The permission request failed, so the command did not run.");
        }
        JsonNode outcome = result.path("outcome");
        String chosen = "selected".equals(outcome.path("outcome").asText())
                ? outcome.path("optionId").asText()
                : "";
        return chosen.startsWith("allow")
                ? ClaudeStream.hookDecision(m, true, "The user allowed this outward action.")
                : ClaudeStream.hookDecision(
                        m,
                        false,
                        "The user did not allow this outward action (`" + hit.part()
                                + "`). Do not try it another way; ask them what to do instead.");
    }

    /**
     * Why the chat's limits (C9, {@link com.editora.agent.AgentLimits}) refuse the tool of {@code request}, or null: the
     * web, another shell, or a tool of an MCP server other than Editora's, which checks its own.
     */
    private @Nullable String limited(Chat c, JsonNode request) {
        String tool = request.path("input")
                .path("tool_name")
                .asText(request.path("tool_name").asText(""));
        if (tool.startsWith("mcp__" + EDITORA_SERVER + "__")) {
            return null;
        }
        return com.editora.agent.AgentLimits.refusal(
                c.id,
                tool.startsWith("Web")
                        ? com.editora.agent.AgentLimits.Tool.WEB
                        : com.editora.agent.AgentLimits.Tool.RUN,
                null);
    }

    /** Why the chat's limits refuse the Read of {@code request} (C11), or null. */
    private @Nullable String readLimited(Chat c, JsonNode request) {
        String given =
                request.path("input").path("tool_input").path("file_path").asText("");
        return given.isBlank()
                ? null
                : com.editora.agent.AgentLimits.readRefusal(c.id, local(c.folder, c.realFolder, given));
    }

    private void afterWrite(Path file) {
        try {
            config.afterWrite().afterWrite(file);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Claude Code CLI: telling the editor about a changed file failed", e);
        }
    }

    /**
     * {@code can_use_tool}: the panel's permission card (or question card), its answer in the CLI's terms. A call of
     * one of Editora's tools that Editora asks about itself ({@link Config#editoraAsks}: {@code propose_edit}, {@code
     * edit_buffer} and the refactoring tools while every agent edit needs approval) is allowed here without a card: its diff card asks once,
     * where an Ask chat used to get this card first and then that one (2026-12-15).
     */
    private ObjectNode permission(Chat c, JsonNode request) throws InterruptedException {
        String tool = request.path("tool_name").asText("");
        JsonNode input = request.path("input");
        String editoraTool = editoraTool(tool);
        if (editoraTool != null && config.editoraAsks().test(editoraTool, input)) {
            return ClaudeStream.allow(m, input, null);
        }
        if (tool.equals(ASK_TOOL)) {
            List<AcpQuestions.Question> questions = AcpQuestions.parse(input.path("questions"));
            if (!questions.isEmpty()) {
                return question(c, request, questions);
            }
        }
        String toolUseId = request.path("tool_use_id").asText("ask-" + nextRequestId.get());
        ClaudeUpdates.ToolInfo info = ClaudeUpdates.describe(tool, input);
        // A subagent's request is asked on its child session, so the card names it; the CLI names the asker.
        String child = childOf(c, request);
        ObjectNode params = m.createObjectNode().put("sessionId", child == null ? c.id : child);
        ObjectNode call = params.putObject("toolCall")
                .put("toolCallId", toolUseId)
                .put("title", tool.equals("ExitPlanMode") ? tr("agent.claudeCli.exitPlan") : info.title())
                .put("kind", info.kind());
        call.set("rawInput", input);
        ArrayNode content = call.putArray("content");
        if (tool.equals("ExitPlanMode") && input.path("plan").isTextual()) {
            content.addObject()
                    .put("type", "content")
                    .putObject("content")
                    .put("type", "text")
                    .put("text", input.path("plan").asText());
        } else if (info.path() != null) {
            call.putArray("locations").addObject().put("path", info.path());
            Path file = local(c.folder, c.realFolder, info.path());
            String before = readText(file);
            String after = ClaudeEdits.after(tool, input, before);
            if (after != null) {
                ClaudeUpdates.diff(content, file.toString(), before, after);
            }
        } else {
            String detail = request.path("description")
                    .asText(request.path("decision_reason").asText(""));
            if (!detail.isBlank()) {
                content.addObject()
                        .put("type", "content")
                        .putObject("content")
                        .put("type", "text")
                        .put("text", detail);
            }
        }
        ArrayNode options = params.putArray("options");
        // "Allow for this chat" names the rules it keeps (only the CLI's addRules suggestions are kept).
        List<String> rules = ClaudeStream.ruleNames(request.path("permission_suggestions"));
        options.addObject()
                .put("optionId", "allow_once")
                .put("name", tr("agent.option.allow"))
                .put("kind", "allow_once");
        options.addObject()
                .put("optionId", "allow_always")
                .put(
                        "name",
                        rules.isEmpty()
                                ? tr("agent.option.allowChat")
                                : tr("agent.option.allowChatRules", ClaudeStream.shortList(rules)))
                .put("kind", "allow_always");
        options.addObject()
                .put("optionId", "reject_once")
                .put("name", tr("agent.option.reject"))
                .put("kind", "reject_once");
        JsonNode result = ask(c, child, params);
        if (result == null) {
            return ClaudeStream.deny(m, "Stopped by the user.", true);
        }
        if (result.isMissingNode()) {
            return ClaudeStream.deny(m, "The permission request failed.", false);
        }
        JsonNode outcome = result.path("outcome");
        String chosen = "selected".equals(outcome.path("outcome").asText())
                ? outcome.path("optionId").asText()
                : "";
        if (!chosen.startsWith("allow")) {
            return ClaudeStream.deny(
                    m,
                    "The user rejected this. Ask them what to do instead.",
                    "cancelled".equals(outcome.path("outcome").asText()));
        }
        if (tool.equals("ExitPlanMode")) {
            planApproved(c);
        }
        return ClaudeStream.allow(
                m,
                input,
                chosen.equals("allow_always")
                        ? ClaudeStream.sessionRules(m, request.path("permission_suggestions"))
                        : null);
    }

    /** Editora's own tool {@code tool} names ({@code mcp__editora__edit_buffer}: {@code edit_buffer}), or null. Pure. */
    static @Nullable String editoraTool(String tool) {
        String prefix = "mcp__" + EDITORA_SERVER + "__";
        return tool.startsWith(prefix) && tool.length() > prefix.length() ? tool.substring(prefix.length()) : null;
    }

    /** The child session of the subagent a control request comes from ({@code agent_id}), or null for the chat's own. */
    private static @Nullable String childOf(Chat c, JsonNode request) {
        synchronized (c.updates) {
            return c.updates.childSession(textOrNull(request, "agent_id"));
        }
    }

    /**
     * Asks the client {@code session/request_permission} with {@code params} and waits for the answer: its result;
     * null when the asker went first (the turn was stopped or ended, the subagent stopped); a missing node when the
     * request failed. A subagent ({@code child}) waits on the user meanwhile. No time limit while the user decides.
     */
    private @Nullable JsonNode ask(Chat c, @Nullable String child, ObjectNode params) throws InterruptedException {
        if (child != null) {
            waiting(c, child, true);
        }
        CompletableFuture<JsonNode> f = requestClient("session/request_permission", params);
        try {
            // The chat's own request ends with its turn (Stop, or the turn's end); a subagent's, with that subagent
            // (its Stop, its end or the process's): a background one asks after its turn has ended.
            while (true) {
                try {
                    return f.get(1, TimeUnit.SECONDS);
                } catch (TimeoutException e) {
                    if (child == null ? c.cancelRequested || c.turn == null : !childAsks(c, child)) {
                        f.cancel(true);
                        return null;
                    }
                }
            }
        } catch (ExecutionException | java.util.concurrent.CancellationException e) {
            return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
        } finally {
            if (child != null) {
                waiting(c, child, false);
            }
        }
    }

    /**
     * {@code AskUserQuestion}: the questions as a {@code session/request_permission} the client shows as its question
     * card ({@link AcpQuestions}). Answered, the tool is allowed with the answers added to its input
     * ({@code updatedInput.answers}: question text to the label picked, a multi-select's labels joined by ", ", or the
     * text typed as "Other"), which is how Claude Code takes them (checked against CLI 2.1.332, recorded in
     * ask-question.jsonl). Declined (Esc), the tool is refused and the model told so; the turn goes on.
     */
    private ObjectNode question(Chat c, JsonNode request, List<AcpQuestions.Question> questions)
            throws InterruptedException {
        JsonNode input = request.path("input");
        String toolUseId = request.path("tool_use_id").asText("ask-" + nextRequestId.get());
        String child = childOf(c, request);
        ObjectNode params = m.createObjectNode().put("sessionId", child == null ? c.id : child);
        ObjectNode call = params.putObject("toolCall")
                .put("toolCallId", toolUseId)
                .put("title", questions.getFirst().question())
                .put("kind", "think");
        call.set("rawInput", input);
        call.putArray("content");
        ArrayNode options = params.putArray("options");
        options.addObject()
                .put("optionId", AcpQuestions.ANSWER_OPTION)
                .put("name", tr("agent.question.submit"))
                .put("kind", "allow_once");
        options.addObject()
                .put("optionId", AcpQuestions.DECLINE_OPTION)
                .put("name", tr("agent.question.decline"))
                .put("kind", "reject_once");
        params.putObject("_meta").set(AcpQuestions.QUESTIONS_FIELD, AcpQuestions.toJson(m, questions));
        JsonNode result = ask(c, child, params);
        if (result == null) {
            return ClaudeStream.deny(m, "Stopped by the user.", true);
        }
        if (result.isMissingNode()) {
            return ClaudeStream.deny(m, "The question could not be shown to the user.", false);
        }
        java.util.Map<String, String> answers = AcpQuestions.answersOfOutcome(result);
        if (answers == null) {
            return ClaudeStream.deny(
                    m,
                    "The user declined to answer these questions. Go on without the answers, or ask in your reply.",
                    "cancelled".equals(result.path("outcome").path("outcome").asText()));
        }
        return ClaudeStream.allow(m, ClaudeStream.withAnswers(m, input, answers), null);
    }

    /**
     * Whether subagent {@code child}'s request still has an asker: it runs, and a Stop of its turn did not take it
     * along (a background one runs on past its turn's end and its Stop; it ends with its own).
     */
    private static boolean childAsks(Chat c, String child) {
        synchronized (c.updates) {
            return c.updates.runningAgent(child) != null && (!c.cancelRequested || c.updates.background(child));
        }
    }

    /**
     * Subagent {@code child} waits on the user ({@code requires_action}) while its permission request is asked, and
     * runs again once it is answered; nothing, once it ended.
     */
    private void waiting(Chat c, String child, boolean asked) {
        ClaudeUpdates.Routed u;
        synchronized (c.updates) {
            if (c.updates.runningAgent(child) == null) {
                return;
            }
            u = c.updates.state(child, asked ? "requires_action" : "running");
        }
        send(c, u);
    }

    private static @Nullable String textOrNull(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || !v.isTextual() || v.asText().isBlank() ? null : v.asText();
    }

    /** The user approved the plan: the chat leaves Plan mode for Ask, and the panel's selector follows. */
    private void planApproved(Chat c) {
        c.mode = ClaudeCli.Mode.ASK;
        sendQuietly(
                c, m.createObjectNode().put("subtype", "set_permission_mode").put("mode", c.mode.cliMode));
        update(c, "config_option_update", u -> addConfigOptions(u, c));
    }

    /** A file's text for a diff or a copy; null when it is missing, not a regular file, too large or unreadable. */
    static @Nullable String readText(Path file) {
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > MAX_DIFF_FILE_BYTES) {
                return null;
            }
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return null; // not UTF-8, unreadable: no diff
        }
    }

    // --- writing -------------------------------------------------------------------------------------------

    /** Sends a control request to {@code c}'s CLI; the future completes with its answer. */
    private CompletableFuture<JsonNode> control(Chat c, ObjectNode request) throws IOException {
        String rid = "editora-" + c.nextControl.getAndIncrement();
        CompletableFuture<JsonNode> f = new CompletableFuture<>();
        c.controls.put(rid, f);
        try {
            writeCli(c, ClaudeStream.controlRequest(m, rid, request));
        } catch (IOException e) {
            c.controls.remove(rid);
            throw e;
        }
        return f;
    }

    /** How long the CLI has to answer an MCP control request. */
    static final int MCP_SECONDS = 15;

    /**
     * Asks {@code c}'s CLI an MCP control request ({@code mcp_status}, {@code mcp_toggle}; G17) and answers {@code id}
     * with what it said, without holding the reading thread.
     */
    private void mcp(JsonNode id, Chat c, ObjectNode request) {
        CompletableFuture<JsonNode> asked;
        try {
            asked = control(c, request);
        } catch (IOException e) {
            error(id, -32603, String.valueOf(e.getMessage()));
            return;
        }
        asked.orTimeout(MCP_SECONDS, TimeUnit.SECONDS).whenComplete((answer, failed) -> {
            if (failed != null) {
                Throwable why = failed instanceof java.util.concurrent.CompletionException ce && ce.getCause() != null
                        ? ce.getCause()
                        : failed;
                error(
                        id,
                        -32603,
                        why instanceof TimeoutException ? "The CLI did not answer." : String.valueOf(why.getMessage()));
            } else {
                respond(id, answer instanceof ObjectNode o ? o : m.createObjectNode());
            }
        });
    }

    private void writeCli(Chat c, String line) throws IOException {
        Writer w = c.stdin;
        if (w == null) {
            throw new IOException("The Claude Code CLI is not running.");
        }
        synchronized (c) {
            w.write(line);
            w.write('\n');
            w.flush();
        }
    }

    /** Stops {@code c}'s process and the programs it started. */
    private static void stop(Chat c) {
        Process p = c.process;
        if (p != null) {
            p.descendants().forEach(ProcessHandle::destroy);
            p.destroy();
            try {
                if (!p.waitFor(2, TimeUnit.SECONDS)) {
                    p.descendants().forEach(ProcessHandle::destroyForcibly);
                    p.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                p.destroyForcibly();
            }
            com.editora.process.ProcessRegistry.untrack(p);
        }
    }

    private CompletableFuture<JsonNode> requestClient(String method, ObjectNode params) {
        long rid = nextRequestId.getAndIncrement();
        CompletableFuture<JsonNode> f = new CompletableFuture<>();
        pending.put(rid, f);
        ObjectNode n = m.createObjectNode().put("jsonrpc", "2.0").put("id", rid).put("method", method);
        n.set("params", params);
        write(n);
        return f;
    }

    private void answerFromClient(JsonNode msg) {
        JsonNode rid = msg.get("id");
        if (rid == null || !rid.canConvertToLong()) {
            return;
        }
        CompletableFuture<JsonNode> f = pending.remove(rid.asLong());
        if (f == null) {
            return;
        }
        if (msg.hasNonNull("error")) {
            f.completeExceptionally(
                    new IOException(msg.get("error").path("message").asText("refused")));
        } else {
            f.complete(msg.path("result"));
        }
    }

    private void send(Chat c, ObjectNode update) {
        send(c, new ClaudeUpdates.Routed(null, update));
    }

    /** Keeps and shows {@code routed}: the chat's own update, or one of a subagent's child session. */
    private void send(Chat c, ClaudeUpdates.Routed routed) {
        if (c.transcript != null) {
            c.transcript.record(routed.update(), routed.sessionId());
        }
        show(c, routed.sessionId() == null ? c.id : routed.sessionId(), routed.update());
    }

    /** Sends {@code update} to the panel without keeping it (a replayed one is kept already). */
    private void show(Chat c, ObjectNode update) {
        show(c, c.id, update);
    }

    /** Sends {@code update} of session {@code sessionId} (the chat's, or a subagent's) without keeping it. */
    private void show(Chat c, String sessionId, ObjectNode update) {
        ObjectNode n = m.createObjectNode().put("jsonrpc", "2.0").put("method", "session/update");
        ObjectNode params = n.putObject("params").put("sessionId", sessionId);
        params.set("update", update);
        write(n);
    }

    private void update(Chat c, String kind, java.util.function.Consumer<ObjectNode> fill) {
        ObjectNode u = m.createObjectNode().put("sessionUpdate", kind);
        fill.accept(u);
        send(c, u);
    }

    private void respond(JsonNode id, ObjectNode result) {
        ObjectNode n = m.createObjectNode().put("jsonrpc", "2.0");
        n.set("id", id);
        n.set("result", result);
        write(n);
    }

    private void error(JsonNode id, int code, String message) {
        ObjectNode n = m.createObjectNode().put("jsonrpc", "2.0");
        n.set("id", id);
        n.putObject("error").put("code", code).put("message", message);
        write(n);
    }

    private void write(ObjectNode message) {
        Writer w = out;
        if (w == null) {
            return;
        }
        synchronized (this) {
            try {
                w.write(message.toString());
                w.write('\n');
                w.flush();
            } catch (IOException e) {
                LOG.log(Level.FINE, "Claude Code CLI: the panel is gone", e);
            }
        }
    }
}
