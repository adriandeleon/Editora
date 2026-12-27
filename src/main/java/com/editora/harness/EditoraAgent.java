package com.editora.harness;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.editora.ai.AgentProviders;
import com.editora.mcp.McpBridge;
import com.editora.mcp.McpChats;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Editora Agent's ACP side: it answers {@code initialize}, {@code session/new}, {@code session/prompt},
 * {@code session/cancel} and the model selector, and streams each turn from the model as {@code session/update}
 * notifications. It runs inside the editor over an {@link InProcessAcpTransport}, so the AI Agent panel drives it
 * exactly like an external agent.
 *
 * <p>Threading: {@link #serve} reads requests on the transport's thread; turns run one at a time on the agent's own
 * thread, so a {@code session/cancel} is read while a turn streams. Writes are serialized on the output.
 *
 * <p>This is milestone 2 of {@code docs/agent-harness-plan.md}: conversation, editor state and cost, no tools.
 */
public final class EditoraAgent {

    private static final Logger LOG = Logger.getLogger(EditoraAgent.class.getName());

    /** The id of the model selector in {@code configOptions}. */
    static final String MODEL_OPTION = "model";

    /** The configuration directory's folder that keeps the agent's chats ({@link ChatStore}). */
    public static final String CHATS_FOLDER = ChatStore.FOLDER;

    /**
     * Deletes the Editora Agent chat {@code id} kept in {@code chatsDir} (the configuration directory's {@link
     * #CHATS_FOLDER}), when there is one: a chat deleted from the Chats list is gone, not only unlisted.
     */
    public static void deleteChat(Path chatsDir, String id) throws java.io.IOException {
        new ChatStore(chatsDir).delete(id);
    }

    /** The prompt that compacts the chat instead of asking the model. */
    static final String COMPACT_COMMAND = "/compact";

    private final AgentConfig config;
    private final ModelClient client;
    private final Supplier<String> os;
    private final ObjectMapper m = new ObjectMapper();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final ExecutorService turns = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "editora-agent-turn");
        t.setDaemon(true);
        return t;
    });
    private @Nullable Writer out;
    /** The folder the connection was opened in: a session that names none works here. */
    private Path connectionFolder = Path.of("").toAbsolutePath();

    /** The tools this agent offers: without the window-only ones when its bridge has no window (ADE M2 §4). */
    private final ToolRegistry registry;

    /** The first wait before a failed request is sent again, doubled each time (a test shortens it). */
    long retryBaseMillis = 1_000;

    private final @Nullable ChatStore store;

    /** Hides secrets from all the model is sent: tool results, the editor state, attached files. */
    private final SecretRedactor redactor;

    /** Whether this agent's tools look into an IDE window: false for a folder no window has. */
    private final boolean hasWindow;

    /** Whether it offers the structure tools (always, but in the refactoring benchmark's baseline). */
    private final boolean structureTools;

    /**
     * TEST SEAM: told each model request's tokens as the provider reported them, for the refactoring benchmark's
     * input and output counts ({@code usage_update} carries only their sum). Called on the turn's thread.
     */
    volatile java.util.function.Consumer<Usage> usageTap = u -> {};

    /** Every tool, or those that work with no window when {@code hasWindow} is false. */
    static List<Tool> tools(boolean hasWindow) {
        List<Tool> tools = new ArrayList<>(allTools());
        if (!hasWindow) {
            tools.removeIf(Tool::needsWindow);
        }
        return tools;
    }

    private static List<Tool> allTools() {
        List<Tool> tools = new ArrayList<>(ReadTools.all());
        tools.addAll(EditTools.all());
        tools.addAll(StructureTools.all());
        tools.addAll(IdeTools.all());
        tools.addAll(RunTools.all());
        tools.addAll(DebugTools.all());
        tools.addAll(AppTools.all());
        tools.addAll(SpringTools.all());
        tools.addAll(AnswerTools.all());
        return tools;
    }

    /** The id of the mode selector in {@code configOptions}. */
    static final String MODE_OPTION = "mode";

    /** What the agent may change: Edit (the default) changes files, Ask asks first, Plan only looks. */
    enum Mode {
        EDIT("edit"),
        ASK("ask"),
        PLAN("plan");

        final String id;

        Mode(String id) {
            this.id = id;
        }

        /** Its name on the panel's Mode selector, in the user's language. */
        String title() {
            return tr("agent.editora.mode." + id);
        }

        /** What it lets the agent do, in the user's language. */
        String description() {
            return tr("agent.editora.mode." + id + ".description");
        }

        static @Nullable Mode from(String id) {
            for (Mode mode : values()) {
                if (mode.id.equals(id)) {
                    return mode;
                }
            }
            return null;
        }
    }

    /** One chat: its history (without the system prompt), model and what it has spent. */
    private static final class Session {
        final String id;
        final Path folder;
        final String systemPrompt;
        final List<ChatRequests.Message> history = new ArrayList<>();
        volatile String model;
        volatile Mode mode = Mode.EDIT;
        /** Ask mode's "allow for this chat": no more questions. */
        volatile boolean changesAllowed;
        /** IDE actions the user allowed for this chat ("Allow for this chat"), by key. */
        final java.util.Set<String> allowedActions = ConcurrentHashMap.newKeySet();
        /** Files this chat wrote since they were last saved: saved before a command or test run. */
        final java.util.Set<Path> unsaved = ConcurrentHashMap.newKeySet();
        /** Written by the turn thread only (turns run one at a time); read by it too. */
        double spentUsd;

        boolean costKnown = true;
        /** The prompt tokens of the chat's last model request: how full the context window is. */
        long lastPromptTokens;
        /** Its first prompt, cut short: the name it is saved under. */
        volatile String title = "";

        volatile ModelClient.@Nullable Turn turn;

        Session(String id, Path folder, String systemPrompt, String model) {
            this.id = id;
            this.folder = folder;
            this.systemPrompt = systemPrompt;
            this.model = model;
        }
    }

    EditoraAgent(AgentConfig config, ModelClient client, Supplier<String> os) {
        this(config, client, os, true);
    }

    /**
     * An agent with or without the structure tools ({@link StructureTools}: implementations, hierarchies, code actions,
     * formatting) and the prompt's lines about them: without them it is the agent as it was before they came, which
     * the refactoring benchmark compares against ({@code docs/mcp-refactor-tools.md}, R8). The app always offers them.
     */
    EditoraAgent(AgentConfig config, ModelClient client, Supplier<String> os, boolean structureTools) {
        this.config = config;
        this.structureTools = structureTools;
        McpBridge bridge = config.bridge();
        this.hasWindow = bridge == null || bridge.hasWindow();
        List<Tool> tools = tools(hasWindow);
        if (!structureTools) {
            java.util.Set<String> structure = new java.util.HashSet<>();
            StructureTools.all().forEach(t -> structure.add(t.name()));
            tools.removeIf(t -> structure.contains(t.name()));
        }
        McpChats.Sessions side = config.sideSessions();
        if (side != null) {
            tools.addAll(SessionTools.all(side)); // an ADE chat's: its side sessions (docs/ade-side-sessions.md, S4)
        }
        this.registry = new ToolRegistry(tools);
        this.client = client;
        this.os = os;
        this.store = config.chatsDir() == null ? null : new ChatStore(config.chatsDir());
        java.util.Set<String> keys = new java.util.HashSet<>(config.secrets());
        keys.add(config.apiKey());
        this.redactor = SecretRedactor.of(keys, System.getenv());
    }

    /** The agent for an {@link InProcessAcpTransport}: a fresh agent and model client per connection. */
    public static InProcessAcpTransport.Server server(AgentConfig config) {
        return (in, output, cwd) ->
                new EditoraAgent(config, new ModelClient(), EditoraAgent::osName).serve(in, output, cwd);
    }

    static String osName() {
        return com.editora.base.Os.name() + " " + com.editora.base.Os.version();
    }

    /** Serves one connection until its input ends; then stops any turn in flight. */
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
            for (Session s : sessions.values()) {
                ModelClient.Turn t = s.turn;
                if (t != null) {
                    t.stop();
                }
            }
            pending.values().forEach(f -> f.cancel(true));
            turns.shutdownNow();
            client.close();
        }
    }

    private void handle(String line) {
        JsonNode msg;
        try {
            msg = m.readTree(line);
        } catch (IOException e) {
            return; // not JSON: nothing to answer
        }
        if (msg == null || !msg.isObject()) {
            return;
        }
        if (!msg.hasNonNull("method")) {
            answerFromClient(msg); // the answer to a request of ours (a file read)
            return;
        }
        String method = msg.get("method").asText();
        JsonNode params = msg.path("params");
        JsonNode id = msg.get("id");
        if (id == null) {
            if (method.equals("session/cancel")) {
                Session s = sessions.get(params.path("sessionId").asText());
                ModelClient.Turn t = s == null ? null : s.turn;
                if (t != null) {
                    t.stop();
                }
            }
            return;
        }
        try {
            switch (method) {
                case "initialize" -> respond(id, initializeResult());
                case "session/new" -> {
                    ObjectNode r = newSession(params);
                    respond(id, r);
                    advertiseCommands(sessions.get(r.get("sessionId").asText()));
                }
                case "session/prompt" -> prompt(id, params);
                case "session/set_config_option" ->
                    respond(
                            id,
                            MODE_OPTION.equals(params.path("configId").asText())
                                    ? setMode(params, params.path("value").asText())
                                    : setModel(params, params.path("value").asText()));
                case "session/set_mode" -> {
                    setMode(params, params.path("modeId").asText());
                    respond(id, m.createObjectNode());
                }
                case "session/set_model" -> {
                    setModel(params, params.path("modelId").asText());
                    respond(id, m.createObjectNode());
                }
                case "session/resume", "session/load" -> {
                    Session s = resume(params);
                    respond(id, configResult(s));
                    advertiseCommands(s);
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
        ObjectNode capabilities = r.putObject("agentCapabilities").put("loadSession", store != null);
        capabilities.putObject("promptCapabilities").put("embeddedContext", true);
        // Standing instructions sent with a session go in the system prompt (docs/ade-harness-wants.md, H2).
        capabilities.putObject("_meta").putObject("editora").put("instructions", true);
        r.putObject("agentInfo").put("name", "editora-agent").put("title", "Editora Agent");
        r.putArray("authMethods");
        return r;
    }

    /** The standing instructions a session was sent with ({@code _meta.editora.instructions}), or null. */
    private static @Nullable String standing(JsonNode params) {
        JsonNode t = params.path("_meta").path("editora").path("instructions");
        return t.isTextual() && !t.asText().isBlank() ? t.asText() : null;
    }

    private ObjectNode newSession(JsonNode params) {
        String cwd = params.path("cwd").asText("");
        Path folder =
                cwd.isBlank() ? connectionFolder : Path.of(cwd).toAbsolutePath().normalize();
        Session s = new Session(
                UUID.randomUUID().toString(),
                folder,
                SystemPrompt.withStanding(
                        SystemPrompt.build(folder, os.get(), hasWindow, structureTools), standing(params)),
                config.model());
        sessions.put(s.id, s);
        ObjectNode r = m.createObjectNode().put("sessionId", s.id);
        addConfigOptions(r, s);
        return r;
    }

    /**
     * Reopens a saved chat ({@code session/resume} or {@code session/load}): its history comes back for the model,
     * and its transcript is replayed to the panel as updates. Nothing it did is run again.
     */
    private Session resume(JsonNode params) {
        String sid = params.path("sessionId").asText("");
        Session open = sessions.get(sid);
        if (open != null) {
            return open;
        }
        ChatStore.Saved saved = store == null ? null : store.load(sid);
        if (saved == null) {
            throw new IllegalArgumentException("This chat was not kept (it is older than the last "
                    + ChatStore.MAX_CHATS + ", or ran before chats were saved). Start a new chat.");
        }
        String cwd = params.path("cwd").asText("");
        Path folder = !cwd.isBlank()
                ? Path.of(cwd).toAbsolutePath().normalize()
                : saved.folder().isBlank() ? connectionFolder : Path.of(saved.folder());
        Session s = new Session(
                saved.id(),
                folder,
                SystemPrompt.withStanding(
                        SystemPrompt.build(folder, os.get(), hasWindow, structureTools), standing(params)),
                saved.model().isBlank() ? config.model() : saved.model());
        Mode mode = Mode.from(saved.mode());
        if (mode != null) {
            s.mode = mode;
        }
        s.title = saved.title();
        s.spentUsd = saved.spentUsd();
        s.costKnown = saved.costKnown();
        synchronized (s.history) {
            s.history.addAll(saved.history());
        }
        sessions.put(s.id, s);
        replay(s, saved.history());
        if (s.costKnown && s.spentUsd > 0) {
            update(
                    s,
                    "usage_update",
                    u -> u.put("used", 0)
                            .put(
                                    "size",
                                    AgentProviders.model(config.provider(), s.model)
                                            .contextWindow())
                            .putObject("cost")
                            .put("amount", s.spentUsd)
                            .put("currency", "USD"));
        }
        return s;
    }

    /** Sends a saved history to the panel as it first appeared: prompts, answers and tool rows. */
    private void replay(Session s, List<ChatRequests.Message> history) {
        Map<String, ChatRequests.ToolCall> calls = new HashMap<>();
        for (ChatRequests.Message msg : history) {
            switch (msg.role()) {
                case "user" -> {
                    String text = shownPrompt(msg.content());
                    if (!text.isEmpty()) {
                        update(
                                s,
                                "user_message_chunk",
                                u -> u.putObject("content").put("type", "text").put("text", text));
                    }
                }
                case "assistant" -> {
                    if (!msg.content().isBlank()) {
                        chunk(s, msg.content());
                    }
                    for (ChatRequests.ToolCall call : msg.toolCalls()) {
                        calls.put(call.id(), call);
                        Tool tool = registry.tool(call.name());
                        update(
                                s,
                                "tool_call",
                                u -> u.put("toolCallId", call.id())
                                        .put("title", registry.title(call.name(), call.arguments()))
                                        .put("kind", tool == null ? "other" : tool.kind())
                                        .put("status", "in_progress"));
                    }
                }
                case "tool" -> {
                    String callId = msg.toolCallId();
                    if (callId != null && calls.remove(callId) != null) {
                        boolean interrupted = msg.content().equals(ChatStore.INTERRUPTED);
                        update(
                                s,
                                "tool_call_update",
                                u -> u.put("toolCallId", callId)
                                        .put("status", interrupted ? "failed" : "completed")
                                        .putArray("content")
                                        .addObject()
                                        .put("type", "content")
                                        .putObject("content")
                                        .put("type", "text")
                                        .put("text", preview(msg.content())));
                    }
                }
                default -> {}
            }
        }
    }

    /**
     * What the user typed, from a stored prompt: without the editor-state block the editor put in front, and a
     * compaction summary shown as such. Pure.
     */
    static String shownPrompt(String content) {
        String c = content;
        if (c.startsWith("<editor_state>")) {
            int end = c.indexOf("</editor_state>");
            c = end < 0 ? c : c.substring(end + "</editor_state>".length());
        }
        if (c.startsWith(Compaction.SUMMARY_OPEN) || Endurance.isNote(c)) {
            return ""; // a summary or a note the agent added: not something the user typed
        }
        return c.strip();
    }

    /** The session's id and selectors, as {@code session/new} and {@code session/resume} answer. */
    private ObjectNode configResult(Session s) {
        ObjectNode r = m.createObjectNode().put("sessionId", s.id);
        addConfigOptions(r, s);
        return r;
    }

    /** Tells the panel the commands this agent takes in a prompt ({@code available_commands_update}). */
    private void advertiseCommands(@Nullable Session s) {
        if (s == null) {
            return;
        }
        update(
                s,
                "available_commands_update",
                u -> u.putArray("availableCommands")
                        .addObject()
                        .put("name", COMPACT_COMMAND.substring(1))
                        .put("description", tr("agent.editora.compactCommand")));
    }

    private ObjectNode setModel(JsonNode params, String model) {
        Session s = session(params);
        if (model.isBlank()) {
            throw new IllegalArgumentException("No model given.");
        }
        s.model = model;
        ObjectNode r = m.createObjectNode().put("sessionId", s.id);
        addConfigOptions(r, s);
        return r;
    }

    private ObjectNode setMode(JsonNode params, String modeId) {
        Session s = session(params);
        Mode mode = Mode.from(modeId);
        if (mode == null) {
            throw new IllegalArgumentException("Unknown mode: " + modeId);
        }
        s.mode = mode;
        ObjectNode r = m.createObjectNode().put("sessionId", s.id);
        addConfigOptions(r, s);
        return r;
    }

    /** The model selector (the provider's list, plus the session's model when the list lacks it), then the modes. */
    private void addConfigOptions(ObjectNode r, Session s) {
        ArrayNode options = r.putArray("configOptions");
        addModelOption(options, s);
        ObjectNode modes = options.addObject()
                .put("type", "select")
                .put("category", "mode")
                .put("id", MODE_OPTION)
                .put("name", tr("agent.selector.mode"))
                .put("currentValue", s.mode.id);
        ArrayNode values = modes.putArray("options");
        for (Mode mode : Mode.values()) {
            values.addObject().put("value", mode.id).put("name", mode.title()).put("description", mode.description());
        }
    }

    private void addModelOption(ArrayNode options, Session s) {
        List<String> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (AgentProviders.Model model : config.provider().models()) {
            ids.add(model.id());
            names.add(model.name());
        }
        if (!s.model.isBlank() && !ids.contains(s.model)) {
            ids.add(0, s.model);
            names.add(0, s.model);
        }
        if (ids.isEmpty()) {
            return; // a local server's loaded model: nothing to pick from
        }

        ObjectNode select = options.addObject()
                .put("type", "select")
                .put("category", "model")
                .put("id", MODEL_OPTION)
                .put("name", tr("agent.selector.model"))
                .put("currentValue", s.model);
        ArrayNode values = select.putArray("options");
        for (int i = 0; i < ids.size(); i++) {
            values.addObject().put("value", ids.get(i)).put("name", names.get(i));
        }
    }

    private Session session(JsonNode params) {
        Session s = sessions.get(params.path("sessionId").asText());
        if (s == null) {
            throw new IllegalArgumentException(
                    "Unknown session: " + params.path("sessionId").asText());
        }
        return s;
    }

    private void prompt(JsonNode id, JsonNode params) {
        Session s = session(params);
        advertiseCommands(s); // again: the panel may have taken the session's id after the first one arrived
        String text = promptText(params.path("prompt"), redactor);
        ModelClient.Turn turn = new ModelClient.Turn();
        s.turn = turn;
        turns.submit(() -> {
            try {
                runTurn(id, s, text, turn);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Editora Agent turn failed", e);
                error(id, -32603, String.valueOf(e.getMessage()));
            } finally {
                if (s.turn == turn) {
                    s.turn = null;
                }
            }
        });
    }

    /** The prompt's text blocks, joined; resource links are named so the model knows they were attached. */
    static String promptText(JsonNode blocks) {
        return promptText(blocks, new SecretRedactor(java.util.List.of()));
    }

    /** As above, with the attached files' text passed through {@code redactor} (what the user typed is theirs). */
    static String promptText(JsonNode blocks, SecretRedactor redactor) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode b : blocks) {
            String type = b.path("type").asText();
            String piece = switch (type) {
                case "text" -> b.path("text").asText();
                case "resource_link" -> "[attached: " + b.path("uri").asText() + "]";
                case "resource" -> {
                    JsonNode res = b.path("resource");
                    SecretRedactor.Result r = redactor.redact(res.path("text").asText());
                    yield "<attached uri=\"" + res.path("uri").asText() + "\">\n" + r.text()
                            + (r.hidden() > 0 ? SecretRedactor.note(r.hidden()) : "") + "\n</attached>";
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
        return sb.toString();
    }

    private void runTurn(JsonNode id, Session s, String text, ModelClient.Turn turn) {
        if (config.provider().needsKey() && config.apiKey().isBlank()) {
            chunk(s, tr("agent.editora.noKey", config.provider().name()));
            endTurn(id, "end_turn");
            return;
        }
        if (s.title.isBlank() && !text.isBlank()) {
            s.title = title(text);
        }
        if (text.strip().equals(COMPACT_COMMAND)) {
            try {
                chunk(s, compact(s, turn, true, "manual"));
                save(s, List.of());
                endTurn(id, "end_turn");
            } catch (ModelClient.Stopped stopped) {
                endTurn(id, "cancelled");
            } catch (ModelClient.ModelException e) {
                error(id, -32000, String.valueOf(e.getMessage()));
            }
            return;
        }
        try {
            if (Compaction.due(s.lastPromptTokens, contextWindow(s))) {
                String note = compact(s, turn, false, "auto");
                if (!note.isEmpty()) {
                    update(
                            s,
                            "agent_thought_chunk",
                            u -> u.putObject("content").put("type", "text").put("text", note));
                }
            }
        } catch (ModelClient.Stopped stopped) {
            endTurn(id, "cancelled");
            return;
        } catch (ModelClient.ModelException e) {
            LOG.log(Level.FINE, "Editora Agent: compaction failed; the turn goes on without it", e);
        }
        EditorState state;
        try {
            state = config.editorState().get();
        } catch (RuntimeException e) {
            state = EditorState.NONE;
        }
        String block = redactor.redact(state.render()).text(); // a selection may hold a key
        List<ChatRequests.Message> messages = withHistory(s);
        // This turn's messages: the prompt, each reply and each tool result. They join the history at its end.
        List<ChatRequests.Message> turnMessages = new ArrayList<>();
        turnMessages.add(new ChatRequests.Message("user", block.isEmpty() ? text : block + "\n\n" + text));
        Tool.Context ctx = toolContext(s, turn);
        Map<String, Integer> failures = new java.util.HashMap<>();
        Map<String, Integer> calls = new java.util.HashMap<>();
        StringBuilder answer = new StringBuilder();
        String stopReason = "max_turn_requests";
        int continuations = 0;
        boolean nudged = false;
        int fitAttempts = 0;
        try {
            for (int step = 1; step <= config.maxSteps(); step++) {
                if (config.costCapUsd() > 0 && s.spentUsd >= config.costCapUsd()) {
                    chunk(s, tr("agent.editora.costCap", money(s.spentUsd), money(config.costCapUsd())));
                    stopReason = "end_turn";
                    break;
                }
                List<ChatRequests.Message> request = new ArrayList<>(messages);
                request.addAll(turnMessages);
                StringBuilder thinking = new StringBuilder();
                answer.setLength(0);
                boolean[] shown = {false};
                ModelClient.Result result;
                try {
                    result = requestWithRetry(
                            s,
                            turn,
                            ChatRequests.streaming(m, config.provider(), s.model, request, definitions(s)),
                            new ChatStream.Listener() {
                                @Override
                                public void onText(String delta) {
                                    shown[0] = true;
                                    answer.append(delta);
                                    chunk(s, delta);
                                }

                                @Override
                                public void onReasoning(String delta) {
                                    shown[0] = true;
                                    thinking.append(delta);
                                    update(
                                            s,
                                            "agent_thought_chunk",
                                            u -> u.putObject("content")
                                                    .put("type", "text")
                                                    .put("text", delta));
                                }
                            },
                            shown);
                } catch (ModelClient.ModelException e) {
                    if (e.kind() != Endurance.Kind.CONTEXT_FULL || fitAttempts >= 2) {
                        throw e;
                    }
                    // The window is full: compact the history (first time) and stub this turn's older tool
                    // results, the last few whole the first time and only the last the second, then send the
                    // step again. One long turn can fill the window by itself, with no history to compact.
                    fitAttempts++;
                    String note = fitAttempts == 1 ? compact(s, turn, true, "auto") : "";
                    Compaction.Stubbed inTurn = Compaction.stubTurnResults(
                            turnMessages, fitAttempts == 1 ? Compaction.KEEP_TURN_RESULTS : 1);
                    if (inTurn.droppedChars() > 0) {
                        turnMessages.clear();
                        turnMessages.addAll(inTurn.history());
                        String stubbed = tr("agent.editora.compactedResults", Compaction.tokens(inTurn.droppedChars()));
                        note = note.isEmpty() || note.equals(tr("agent.editora.compactNothing"))
                                ? stubbed
                                : note + "\n" + stubbed;
                    } else if (fitAttempts > 1) {
                        throw e; // nothing left to shrink
                    }
                    thought(s, note);
                    messages = withHistory(s);
                    step--;
                    continue;
                }
                account(s, result.usage());
                turnMessages.add(ChatRequests.Message.assistant(
                        result.text(), result.toolCalls(), thinking.isEmpty() ? null : thinking.toString()));
                if (result.toolCalls().isEmpty()) {
                    boolean cut = "length".equals(result.finishReason());
                    if (cut && continuations < Endurance.MAX_CONTINUATIONS) {
                        continuations++;
                        turnMessages.add(new ChatRequests.Message("user", Endurance.CONTINUE));
                        continue;
                    }
                    if (!cut && result.text().isBlank() && !nudged) {
                        nudged = true; // it thought, then said nothing: ask once for the answer
                        turnMessages.add(new ChatRequests.Message("user", Endurance.ANSWER_NOW));
                        continue;
                    }
                    stopReason = cut ? "max_tokens" : "end_turn";
                    break;
                }
                save(s, turnMessages); // before the calls run: a crash leaves them "interrupted", not lost
                String repeated = runTools(s, result.toolCalls(), ctx, turn, turnMessages, failures, calls);
                if (repeated != null) {
                    chunk(s, tr("agent.editora.repeating", repeated));
                    stopReason = "end_turn";
                    break;
                }
                if (step == config.maxSteps()) {
                    chunk(s, tr("agent.editora.stepCap", config.maxSteps()));
                }
            }
            remember(s, turnMessages);
            endTurn(id, stopReason);
        } catch (ModelClient.Stopped stopped) {
            if (answer.length() > 0) {
                turnMessages.add(ChatRequests.Message.assistant(answer + "\n\n[stopped by the user]", List.of(), null));
            }
            remember(s, turnMessages);
            endTurn(id, "cancelled");
        } catch (ModelClient.ModelException e) {
            // A turn that ran tool calls is kept, ended by a note of the error: its calls may have edited files
            // and run commands, and the next prompt must know (a turn whose window was full keeps its stubbed
            // results). One that ran none is dropped, so the next prompt starts from a history the provider
            // accepts; nothing happened in it.
            if (turnMessages.stream().anyMatch(msg -> msg.role().equals("tool"))) {
                turnMessages.add(ChatRequests.Message.assistant(
                        "[This turn ended with an error before I answered: "
                                + RunTools.shorten(String.valueOf(e.getMessage()), 300) + "]",
                        List.of(),
                        null));
                remember(s, turnMessages);
            }
            error(id, -32000, String.valueOf(e.getMessage()));
        } finally {
            McpBridge bridge = config.bridge();
            if (bridge != null) {
                try {
                    bridge.releaseLanguageServerFiles();
                } catch (RuntimeException e) {
                    LOG.log(Level.FINE, "Editora Agent: closing background tabs failed", e);
                }
            }
        }
    }

    /**
     * Runs one reply's tool calls in order, each shown in the panel as a tool row, and adds their results to the
     * turn. Returns the call that failed {@link #REPEAT_LIMIT} times with the same arguments (the model is stuck),
     * else null. A stop between calls answers the calls left with "stopped", so the history stays well formed.
     */
    private @Nullable String runTools(
            Session s,
            List<ChatRequests.ToolCall> calls,
            Tool.Context ctx,
            ModelClient.Turn turn,
            List<ChatRequests.Message> turnMessages,
            Map<String, Integer> failures,
            Map<String, Integer> seen)
            throws ModelClient.Stopped {
        for (int i = 0; i < calls.size(); i++) {
            ChatRequests.ToolCall call = calls.get(i);
            if (turn.stopped()) {
                for (ChatRequests.ToolCall left : calls.subList(i, calls.size())) {
                    turnMessages.add(ChatRequests.Message.toolResult(left.id(), "Stopped by the user."));
                }
                throw new ModelClient.Stopped();
            }
            String title = registry.title(call.name(), call.arguments());
            Tool tool = registry.tool(call.name());
            update(s, "tool_call", u -> {
                u.put("toolCallId", call.id())
                        .put("title", title)
                        .put("kind", tool == null ? "other" : tool.kind())
                        .put("status", "in_progress");
                JsonNode raw = registry.parseArguments(call.arguments());
                if (raw != null) {
                    u.set("rawInput", raw);
                    Location where = location(s.folder, raw);
                    if (where != null) {
                        ObjectNode loc = u.putArray("locations").addObject().put("path", where.path());
                        if (where.line() != null) {
                            loc.put("line", where.line());
                        }
                    }
                }
            });
            // Redacted before the 20k cap, so the cap never leaves half a secret for the redactor to miss.
            ToolRegistry.Outcome ran = registry.call(call.name(), call.arguments(), ctx, redactor);
            int times = seen.merge(Endurance.callKey(call.name(), call.arguments()), 1, Integer::sum);
            ToolRegistry.Outcome outcome = times >= Endurance.LOOP_WARN && ran.ok()
                    ? new ToolRegistry.Outcome(Endurance.loopNote(times - 1) + ran.text(), true, ran.title())
                    : ran;
            Tool.Report report = ctx.takeReport();
            update(s, "tool_call_update", u -> {
                u.put("toolCallId", call.id()).put("status", outcome.ok() ? "completed" : "failed");
                ArrayNode content = u.putArray("content");
                content.addObject()
                        .put("type", "content")
                        .putObject("content")
                        .put("type", "text")
                        .put("text", preview(outcome.text()));
                for (Tool.Change change : report.changes()) {
                    diffBlock(content, change);
                }
                if (report.errors() >= 0) {
                    u.putObject("_meta")
                            .putObject("editora")
                            .put("errors", report.errors())
                            .put("warnings", report.warnings());
                }
            });
            turnMessages.add(ChatRequests.Message.toolResult(call.id(), outcome.text()));
            if (times >= Endurance.LOOP_STOP) {
                for (ChatRequests.ToolCall left : calls.subList(i + 1, calls.size())) {
                    turnMessages.add(ChatRequests.Message.toolResult(left.id(), "Not run: the turn stopped."));
                }
                return title;
            }
            if (!outcome.ok()) {
                String key = call.name() + " " + call.arguments().strip();
                if (failures.merge(key, 1, Integer::sum) >= REPEAT_LIMIT) {
                    for (ChatRequests.ToolCall left : calls.subList(i + 1, calls.size())) {
                        turnMessages.add(ChatRequests.Message.toolResult(left.id(), "Not run: the turn stopped."));
                    }
                    return title;
                }
            }
        }
        return null;
    }

    /** The system prompt, then the chat's history so far: what each request of a turn starts with. */
    private static List<ChatRequests.Message> withHistory(Session s) {
        List<ChatRequests.Message> messages = new ArrayList<>();
        messages.add(new ChatRequests.Message("system", s.systemPrompt));
        synchronized (s.history) {
            messages.addAll(s.history);
        }
        return messages;
    }

    /**
     * Sends {@code request}, and sends it again after a wait when it failed for a reason that passes (a rate limit,
     * an overloaded server, a dropped connection) and nothing of the reply was shown yet ({@code shown}), at most
     * {@link Endurance#MAX_ATTEMPTS} times in all. The panel is told of each wait as a thought.
     */
    private ModelClient.Result requestWithRetry(
            Session s, ModelClient.Turn turn, JsonNode request, ChatStream.Listener listener, boolean[] shown)
            throws ModelClient.Stopped, ModelClient.ModelException {
        for (int attempt = 1; ; attempt++) {
            try {
                return client.stream(config.endpoint(), config.apiKey(), request, turn, listener);
            } catch (ModelClient.ModelException e) {
                if (e.kind() != Endurance.Kind.TRANSIENT || shown[0] || attempt >= Endurance.MAX_ATTEMPTS) {
                    throw e;
                }
                long wait = Endurance.waitMillis(attempt, e.retryAfterMillis(), retryBaseMillis);
                thought(s, tr("agent.editora.retrying", String.valueOf(e.getMessage()), (wait + 999) / 1000) + "\n");
                long until = System.nanoTime() + wait * 1_000_000;
                while (System.nanoTime() < until) {
                    if (turn.stopped()) {
                        throw new ModelClient.Stopped();
                    }
                    try {
                        Thread.sleep(Math.min(100, Math.max(1, (until - System.nanoTime()) / 1_000_000)));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new ModelClient.Stopped();
                    }
                }
            }
        }
    }

    private void thought(Session s, String text) {
        if (!text.isEmpty()) {
            update(
                    s,
                    "agent_thought_chunk",
                    u -> u.putObject("content").put("type", "text").put("text", text));
        }
    }

    /**
     * The tools offered to {@code s}: Plan mode leaves out the ones that change files, and its limits those they do not
     * permit now (C9).
     */
    private ArrayNode definitions(Session s) {
        ArrayNode offered = m.createArrayNode();
        java.util.Map<com.editora.agent.AgentLimits.Tool, Boolean> refused = new java.util.HashMap<>();
        for (JsonNode d : registry.definitions()) {
            Tool t = registry.tool(d.path("function").path("name").asText());
            if (t == null
                    || s.mode == Mode.PLAN
                            && (t.kind().equals("edit") || t.kind().equals("execute"))) {
                continue;
            }
            com.editora.agent.AgentLimits.Tool does = ToolRegistry.does(t);
            if (does == null
                    || !refused.computeIfAbsent(
                            does, k -> com.editora.agent.AgentLimits.refusal(s.id, k, null) != null)) {
                offered.add(d);
            }
        }
        return offered;
    }

    /** The same failing call this many times in one turn stops it: the ADE's Looks stuck rule (H7) for every agent. */
    static final int REPEAT_LIMIT = com.editora.agent.LoopWatch.SAME_FAILURES;

    /** The file a tool call names, absolute, and its 1-based line when it names one. */
    record Location(String path, @Nullable Integer line) {}

    /**
     * Where a call's arguments point: its {@code path} inside {@code folder}, at its {@code line} or
     * {@code start_line}. Null when it names no file, or one outside the folder (the tool refuses those).
     */
    static @Nullable Location location(Path folder, JsonNode args) {
        String raw = args.path("path").asText("").strip();
        if (raw.isEmpty()) {
            return null;
        }
        Path resolved;
        try {
            resolved = ProjectPaths.inside(folder, Path.of(raw));
        } catch (RuntimeException e) {
            return null;
        }
        if (resolved == null) {
            return null;
        }
        JsonNode line = args.hasNonNull("line") ? args.get("line") : args.get("start_line");
        Integer at = line != null && line.canConvertToInt() && line.asInt() > 0 ? line.asInt() : null;
        return new Location(resolved.toString(), at);
    }

    /** Past this many characters a side, a change is shown by its file alone: no diff block. */
    static final int MAX_DIFF_BLOCK_CHARS = 1_000_000;

    /** Adds an ACP {@code diff} block for {@code change} to {@code content}, unless a side is too long to send. */
    static void diffBlock(ArrayNode content, Tool.Change change) {
        if (change.after().length() > MAX_DIFF_BLOCK_CHARS
                || (change.before() != null && change.before().length() > MAX_DIFF_BLOCK_CHARS)) {
            return;
        }
        ObjectNode d = content.addObject()
                .put("type", "diff")
                .put("path", change.file().toString());
        if (change.before() != null) {
            d.put("oldText", change.before());
        }
        d.put("newText", change.after());
    }

    /** What a tool row shows of a result: its start. The model gets all of it. */
    static String preview(String text) {
        return text.length() <= 2_000 ? text : text.substring(0, 2_000) + "\n…";
    }

    /** What the tools reach in this chat: its folder, the window, and file reads through the client's guard. */
    private Tool.Context toolContext(Session s, ModelClient.Turn turn) {
        return new Tool.Context() {
            /** The text each file had when last read or written this turn: a write's "before". */
            private final Map<Path, String> seen = new HashMap<>();
            /** What the call running now changed and found ({@link #takeReport}). */
            private final List<Tool.Change> changes = new ArrayList<>();

            private int errors = -1;
            private int warnings = -1;

            @Override
            public Path root() {
                return s.folder;
            }

            @Override
            public String sessionId() {
                return s.id;
            }

            @Override
            public @Nullable McpBridge bridge() {
                return config.bridge();
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                if (turn.stopped()) {
                    throw new Tool.Failure("Stopped by the user.");
                }
                ObjectNode params = m.createObjectNode().put("sessionId", s.id).put("path", file.toString());
                JsonNode result;
                try {
                    result = requestClient("fs/read_text_file", params)
                            .get(CLIENT_REQUEST_SECONDS, java.util.concurrent.TimeUnit.SECONDS);
                } catch (java.util.concurrent.ExecutionException e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    throw new Tool.Failure("Could not read " + s.folder.relativize(file) + ": " + cause.getMessage());
                } catch (java.util.concurrent.TimeoutException e) {
                    throw new Tool.Failure("Reading " + file + " took too long.");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new Tool.Failure("Stopped by the user.");
                }
                String text = result.path("content").asText("");
                seen.put(file, text);
                return text;
            }

            @Override
            public void writeFile(Path file, String content) throws Tool.Failure {
                String before = seen.get(file);
                if (SecretRedactor.hasPlaceholder(content)
                        && (before == null || !SecretRedactor.hasPlaceholder(before))) {
                    // The model saw this file with secrets hidden: writing its copy back would put the placeholder
                    // where the real value is.
                    throw new Tool.Failure("Refused: the new text holds " + SecretRedactor.MARK + "…], a secret"
                            + " hidden from you. Do not rewrite those lines; change only the others, with edit_file.");
                }
                ObjectNode params = m.createObjectNode()
                        .put("sessionId", s.id)
                        .put("path", file.toString())
                        .put("content", content);
                try {
                    requestClient("fs/write_text_file", params)
                            .get(CLIENT_REQUEST_SECONDS, java.util.concurrent.TimeUnit.SECONDS);
                } catch (java.util.concurrent.ExecutionException e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    throw new Tool.Failure("The editor refused the change: " + cause.getMessage());
                } catch (java.util.concurrent.TimeoutException e) {
                    throw new Tool.Failure("Writing " + file + " took too long.");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new Tool.Failure("Stopped by the user.");
                }
                changes.add(new Tool.Change(file, seen.get(file), content));
                seen.put(file, content);
                s.unsaved.add(file);
            }

            @Override
            public String saveEdits() {
                McpBridge b = config.bridge();
                if (b == null || s.unsaved.isEmpty()) {
                    return "";
                }
                List<String> saved = new ArrayList<>();
                List<String> failed = new ArrayList<>();
                for (Path file : List.copyOf(s.unsaved)) {
                    s.unsaved.remove(file);
                    String why;
                    try {
                        why = b.saveBuffer(file.toString());
                    } catch (RuntimeException e) {
                        why = String.valueOf(e.getMessage());
                    }
                    String rel = file.startsWith(s.folder)
                            ? s.folder.relativize(file).toString()
                            : file.toString();
                    if (why == null) {
                        saved.add(rel);
                    } else if (!why.startsWith("No open buffer")) {
                        failed.add(rel + " (" + why + ")");
                    }
                }
                StringBuilder sb = new StringBuilder();
                if (!saved.isEmpty()) {
                    sb.append("Saved ").append(String.join(", ", saved)).append(" first, so it runs with your edits.");
                }
                if (!failed.isEmpty()) {
                    sb.append(sb.isEmpty() ? "" : " ")
                            .append("Could not save ")
                            .append(String.join(", ", failed))
                            .append(": it runs with the files on disk.");
                }
                return sb.toString();
            }

            @Override
            public boolean stopped() {
                return turn.stopped();
            }

            @Override
            public void allowChange(String title, Path file, @Nullable String before, String after)
                    throws Tool.Failure {
                check(title, new Tool.Change(file, before, after));
            }

            @Override
            public void problems(int errorCount, int warningCount) {
                errors = Math.max(errors, 0) + errorCount;
                warnings = Math.max(warnings, 0) + warningCount;
            }

            @Override
            public Tool.Report takeReport() {
                Tool.Report report = new Tool.Report(List.copyOf(changes), errors, warnings);
                changes.clear();
                errors = -1;
                warnings = -1;
                return report;
            }

            @Override
            public void allowChange(String title) throws Tool.Failure {
                check(title, null);
            }

            @Override
            public void allowAction(String title, String key, String kind) throws Tool.Failure {
                allowAction(title, key, kind, null);
            }

            @Override
            public void allowOutward(String title, String command) throws Tool.Failure {
                if (s.mode == Mode.PLAN) {
                    throw new Tool.Failure("Plan mode: acting on the editor is off. Say what you would do instead;"
                            + " the user can switch to Edit mode.");
                }
                // Never covered by "Allow for this chat": the card offers only this once (H5, D4).
                if (!askPermission(s, turn, title, "execute", null, command, null)) {
                    throw new Tool.Failure("The user did not allow this outward action: " + title
                            + ". Do not try it another way; ask what they want instead.");
                }
            }

            @Override
            public void allowAction(String title, String key, String kind, @Nullable String command)
                    throws Tool.Failure {
                if (s.mode == Mode.PLAN) {
                    throw new Tool.Failure("Plan mode: acting on the editor is off. Say what you would do instead;"
                            + " the user can switch to Edit mode.");
                }
                if (s.allowedActions.contains(key)) {
                    return;
                }
                if (!askPermission(s, turn, title, kind, null, command, () -> s.allowedActions.add(key))) {
                    throw new Tool.Failure(
                            "The user declined: " + title + ". Do not try it again; ask what they" + " want instead.");
                }
            }

            private void check(String title, Tool.@Nullable Change change) throws Tool.Failure {
                switch (s.mode) {
                    case PLAN ->
                        throw new Tool.Failure("Plan mode: changes are off. Describe the change instead; the user"
                                + " can switch to Edit mode.");
                    case ASK -> {
                        if (!s.changesAllowed
                                && !askPermission(
                                        s, turn, title, "edit", change, null, () -> s.changesAllowed = true)) {
                            throw new Tool.Failure("The user declined: " + title
                                    + ". Do not try it again; ask what they want instead.");
                        }
                    }
                    case EDIT -> {}
                }
            }
        };
    }

    /**
     * Asks the user (an ACP permission request) whether {@code title} may go ahead; {@code always} runs when they
     * allow it for the chat (null: "Allow for this chat" is not offered). {@code command}, a shell command, is named in
     * the request. True when allowed.
     */
    private boolean askPermission(
            Session s,
            ModelClient.Turn turn,
            String title,
            String kind,
            Tool.@Nullable Change change,
            @Nullable String command,
            @Nullable Runnable always)
            throws Tool.Failure {
        ObjectNode params = m.createObjectNode().put("sessionId", s.id);
        ObjectNode call = params.putObject("toolCall")
                .put("toolCallId", "ask-" + nextRequestId.get())
                .put("title", title)
                .put("kind", kind);
        if (command != null) {
            call.putObject("rawInput").put("command", command); // the card offers a rule for it
        }
        if (change != null) {
            call.putArray("locations").addObject().put("path", change.file().toString());
            diffBlock(call.putArray("content"), change);
        }
        ArrayNode options = params.putArray("options");
        options.addObject()
                .put("optionId", "allow_once")
                .put("name", tr("agent.option.allow"))
                .put("kind", "allow_once");
        if (always != null) {
            options.addObject()
                    .put("optionId", "allow_always")
                    .put("name", tr("agent.option.allowChat"))
                    .put("kind", "allow_always");
        }
        options.addObject()
                .put("optionId", "reject_once")
                .put("name", tr("agent.option.reject"))
                .put("kind", "reject_once");
        var f = requestClient("session/request_permission", params);
        JsonNode result;
        try {
            // No time limit while the user decides; Stop ends the wait.
            while (true) {
                try {
                    result = f.get(1, java.util.concurrent.TimeUnit.SECONDS);
                    break;
                } catch (java.util.concurrent.TimeoutException e) {
                    if (turn.stopped()) {
                        f.cancel(true);
                        throw new Tool.Failure("Stopped by the user.");
                    }
                }
            }
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.CancellationException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Tool.Failure("Stopped by the user.");
        }
        JsonNode outcome = result.path("outcome");
        String chosen = "selected".equals(outcome.path("outcome").asText())
                ? outcome.path("optionId").asText()
                : "";
        if (chosen.equals("allow_always") && always != null) {
            always.run();
        }
        return chosen.startsWith("allow");
    }

    /** How long a request to the client (a file read) may take. */
    static final int CLIENT_REQUEST_SECONDS = 60;

    private final java.util.concurrent.atomic.AtomicLong nextRequestId = new java.util.concurrent.atomic.AtomicLong(1);
    private final Map<Long, java.util.concurrent.CompletableFuture<JsonNode>> pending = new ConcurrentHashMap<>();

    /** Sends a request to the client; the future completes when its answer is read. */
    private java.util.concurrent.CompletableFuture<JsonNode> requestClient(String method, ObjectNode params) {
        long rid = nextRequestId.getAndIncrement();
        var f = new java.util.concurrent.CompletableFuture<JsonNode>();
        pending.put(rid, f);
        ObjectNode n = m.createObjectNode().put("jsonrpc", "2.0").put("id", rid).put("method", method);
        n.set("params", params);
        write(n);
        return f;
    }

    /** Completes the request an answer from the client is for. */
    private void answerFromClient(JsonNode msg) {
        JsonNode rid = msg.get("id");
        if (rid == null || !rid.canConvertToLong()) {
            return;
        }
        var f = pending.remove(rid.asLong());
        if (f == null) {
            return;
        }
        if (msg.hasNonNull("error")) {
            f.completeExceptionally(
                    new java.io.IOException(msg.get("error").path("message").asText("refused")));
        } else {
            f.complete(msg.path("result"));
        }
    }

    /** Keeps the turn for the next one, without its reasoning: providers want it back only within a turn. */
    private void remember(Session s, List<ChatRequests.Message> turnMessages) {
        synchronized (s.history) {
            for (ChatRequests.Message msg : turnMessages) {
                s.history.add(msg.withoutReasoning());
            }
        }
        save(s, List.of());
    }

    /** Saves the chat with {@code pending} (the turn so far) after its history; a failure is logged, not shown. */
    private void save(Session s, List<ChatRequests.Message> pending) {
        ChatStore st = store;
        if (st == null) {
            return;
        }
        List<ChatRequests.Message> all;
        synchronized (s.history) {
            all = new ArrayList<>(s.history);
        }
        for (ChatRequests.Message msg : pending) {
            all.add(msg.withoutReasoning());
        }
        try {
            st.save(new ChatStore.Saved(
                    s.id, s.folder.toString(), s.model, s.mode.id, s.title, s.spentUsd, s.costKnown, all));
        } catch (java.io.IOException | RuntimeException e) {
            LOG.log(Level.FINE, "Editora Agent: saving the chat failed", e);
        }
    }

    /** A chat's name from its first prompt: its first line, cut short. Pure. */
    static String title(String prompt) {
        String line = prompt.strip().lines().findFirst().orElse("").strip();
        return line.length() <= 80 ? line : line.substring(0, 79) + "…";
    }

    private long contextWindow(Session s) {
        return AgentProviders.model(config.provider(), s.model).contextWindow();
    }

    /**
     * Shrinks the chat's history ({@link Compaction}): stubs old tool results and, when that is not enough or
     * {@code force}, has the model summarize the oldest turns. Returns what it did, for the panel ("" for nothing). A
     * summary also sends the transcript's Compacted divider ({@link AcpJson#COMPACTED_UPDATE}, H9), as {@code trigger}
     * ({@code manual} for {@code /compact}, else {@code auto}).
     */
    private String compact(Session s, ModelClient.Turn turn, boolean force, String trigger)
            throws ModelClient.Stopped, ModelClient.ModelException {
        List<ChatRequests.Message> history;
        synchronized (s.history) {
            history = new ArrayList<>(s.history);
        }
        Compaction.Stubbed stubbed = Compaction.stubOldResults(history, Compaction.KEEP_TURNS);
        long window = contextWindow(s);
        long estimate = Math.max(0, s.lastPromptTokens - Compaction.tokens(stubbed.droppedChars()));
        List<ChatRequests.Message> next = stubbed.history();
        String did = stubbed.droppedChars() > 0
                ? tr("agent.editora.compactedResults", Compaction.tokens(stubbed.droppedChars()))
                : "";
        int keep = Compaction.keepFrom(next, Compaction.KEEP_TURNS);
        boolean summarize = keep > 0 && (force || window <= 0 || estimate >= Compaction.TARGET * window);
        boolean summarized = false;
        if (summarize) {
            List<ChatRequests.Message> request = new ArrayList<>();
            request.add(new ChatRequests.Message("system", s.systemPrompt));
            request.addAll(next.subList(0, keep));
            request.add(new ChatRequests.Message("user", Compaction.SUMMARY_REQUEST));
            ModelClient.Result result = client.stream(
                    config.endpoint(),
                    config.apiKey(),
                    ChatRequests.streaming(m, config.provider(), s.model, request, null),
                    turn,
                    new ChatStream.Listener() {
                        @Override
                        public void onText(String delta) {}

                        @Override
                        public void onReasoning(String delta) {}
                    });
            account(s, result.usage());
            if (!result.text().isBlank()) {
                int turns = (int) next.subList(0, keep).stream()
                        .filter(msg -> msg.role().equals("user"))
                        .count();
                next = Compaction.withSummary(result.text(), next.subList(keep, next.size()));
                did = tr("agent.editora.compactedTurns", turns);
                summarized = true;
            }
        }
        if (did.isEmpty()) {
            return force ? tr("agent.editora.compactNothing") : "";
        }
        synchronized (s.history) {
            if (s.history.size() == history.size()) { // no turn added meanwhile (turns run one at a time)
                s.history.clear();
                s.history.addAll(next);
            }
        }
        if (summarized) {
            // Old turns are a summary to the model now: the transcript's divider, and the Decisions note (H9).
            AcpJson.Compacted mark = new AcpJson.Compacted(trigger, s.lastPromptTokens);
            update(
                    s,
                    AcpJson.COMPACTED_UPDATE,
                    u -> u.put("trigger", mark.trigger()).put("preTokens", mark.preTokens()));
        }
        s.lastPromptTokens = 0; // measured again by the next request
        return did;
    }

    /** Adds the request's cost to the chat's and tells the panel ({@code usage_update}). */
    private void account(Session s, Usage usage) {
        usageTap.accept(usage);
        AgentProviders.Model model = AgentProviders.model(config.provider(), s.model);
        Double cost = usage.cost(model);
        if (usage.promptTokens() > 0) {
            s.lastPromptTokens = usage.promptTokens();
        }
        if (cost == null) {
            s.costKnown = false;
        } else {
            s.spentUsd += cost;
        }
        update(s, "usage_update", u -> {
            u.put("used", usage.totalTokens());
            if (model.contextWindow() > 0) {
                u.put("size", model.contextWindow());
            }
            if (s.costKnown) {
                u.putObject("cost").put("amount", s.spentUsd).put("currency", "USD");
            }
        });
    }

    static String money(double usd) {
        return String.format(Locale.ROOT, usd < 0.01 ? "$%.4f" : "$%.2f", usd);
    }

    // --- output -----------------------------------------------------------------------------------------

    private void chunk(Session s, String text) {
        update(
                s,
                "agent_message_chunk",
                u -> u.putObject("content").put("type", "text").put("text", text));
    }

    private void update(Session s, String kind, java.util.function.Consumer<ObjectNode> fill) {
        ObjectNode n = m.createObjectNode().put("jsonrpc", "2.0").put("method", "session/update");
        ObjectNode params = n.putObject("params").put("sessionId", s.id);
        ObjectNode update = params.putObject("update").put("sessionUpdate", kind);
        fill.accept(update);
        write(n);
    }

    private void endTurn(JsonNode id, String stopReason) {
        respond(id, m.createObjectNode().put("stopReason", stopReason));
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
                LOG.log(Level.FINE, "Editora Agent: the client is gone", e);
            }
        }
    }
}
