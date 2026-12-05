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

import com.editora.agent.InProcessAcpTransport;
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

    /** One chat: its history (without the system prompt), model and what it has spent. */
    private static final class Session {
        final String id;
        final String systemPrompt;
        final List<ChatRequests.Message> history = new ArrayList<>();
        volatile String model;
        /** Written by the turn thread only (turns run one at a time); read by it too. */
        double spentUsd;

        boolean costKnown = true;
        volatile ModelClient.@Nullable Turn turn;

        Session(String id, String systemPrompt, String model) {
            this.id = id;
            this.systemPrompt = systemPrompt;
            this.model = model;
        }
    }

    EditoraAgent(AgentConfig config, ModelClient client, Supplier<String> os) {
        this.config = config;
        this.client = client;
        this.os = os;
    }

    /** The agent for an {@link InProcessAcpTransport}: a fresh agent and model client per connection. */
    public static InProcessAcpTransport.Server server(AgentConfig config) {
        return (in, output, cwd) ->
                new EditoraAgent(config, new ModelClient(), EditoraAgent::osName).serve(in, output, cwd);
    }

    static String osName() {
        return System.getProperty("os.name", "unknown") + " " + System.getProperty("os.version", "");
    }

    /** Serves one connection until its input ends; then stops any turn in flight. */
    void serve(InputStream in, OutputStream output, Path cwd) throws IOException {
        out = new OutputStreamWriter(output, StandardCharsets.UTF_8);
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
        if (msg == null || !msg.isObject() || !msg.hasNonNull("method")) {
            return; // a response to a request of ours: this agent makes none yet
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
                case "session/new" -> respond(id, newSession(params));
                case "session/prompt" -> prompt(id, params);
                case "session/set_config_option" ->
                    respond(id, setModel(params, params.path("value").asText()));
                case "session/set_model" -> {
                    setModel(params, params.path("modelId").asText());
                    respond(id, m.createObjectNode());
                }
                case "session/resume", "session/load" ->
                    error(id, -32002, "The Editora Agent does not keep chats between runs. Start a new chat.");
                default -> error(id, -32601, "Method not supported: " + method);
            }
        } catch (IllegalArgumentException e) {
            error(id, -32602, String.valueOf(e.getMessage()));
        }
    }

    private ObjectNode initializeResult() {
        ObjectNode r = m.createObjectNode();
        r.put("protocolVersion", 1);
        r.putObject("agentCapabilities").put("loadSession", false);
        r.putObject("agentInfo").put("name", "editora-agent").put("title", "Editora Agent");
        r.putArray("authMethods");
        return r;
    }

    private ObjectNode newSession(JsonNode params) {
        String cwd = params.path("cwd").asText("");
        Path folder = cwd.isBlank() ? null : Path.of(cwd);
        Session s = new Session(UUID.randomUUID().toString(), SystemPrompt.build(folder, os.get()), config.model());
        sessions.put(s.id, s);
        ObjectNode r = m.createObjectNode().put("sessionId", s.id);
        addConfigOptions(r, s);
        return r;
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

    /** The model selector: the provider's list, plus the session's model when the list lacks it. */
    private void addConfigOptions(ObjectNode r, Session s) {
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
        ArrayNode options = r.putArray("configOptions");
        ObjectNode select = options.addObject()
                .put("type", "select")
                .put("category", "model")
                .put("id", MODEL_OPTION)
                .put("name", "Model")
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
        String text = promptText(params.path("prompt"));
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
        StringBuilder sb = new StringBuilder();
        for (JsonNode b : blocks) {
            String type = b.path("type").asText();
            String piece = switch (type) {
                case "text" -> b.path("text").asText();
                case "resource_link" -> "[attached: " + b.path("uri").asText() + "]";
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
        return sb.toString();
    }

    private void runTurn(JsonNode id, Session s, String text, ModelClient.Turn turn) {
        if (config.provider().needsKey() && config.apiKey().isBlank()) {
            chunk(s, tr("agent.editora.noKey", config.provider().name()));
            endTurn(id, "end_turn");
            return;
        }
        if (config.costCapUsd() > 0 && s.spentUsd >= config.costCapUsd()) {
            chunk(s, tr("agent.editora.costCap", money(s.spentUsd), money(config.costCapUsd())));
            endTurn(id, "end_turn");
            return;
        }
        EditorState state;
        try {
            state = config.editorState().get();
        } catch (RuntimeException e) {
            state = EditorState.NONE;
        }
        String block = state.render();
        ChatRequests.Message user = new ChatRequests.Message("user", block.isEmpty() ? text : block + "\n\n" + text);
        List<ChatRequests.Message> messages = new ArrayList<>();
        messages.add(new ChatRequests.Message("system", s.systemPrompt));
        synchronized (s.history) {
            messages.addAll(s.history);
        }
        messages.add(user);
        StringBuilder answer = new StringBuilder();
        try {
            ModelClient.Result result = client.stream(
                    config.endpoint(),
                    config.apiKey(),
                    ChatRequests.streaming(m, config.provider(), s.model, messages),
                    turn,
                    new ChatStream.Listener() {
                        @Override
                        public void onText(String delta) {
                            answer.append(delta);
                            chunk(s, delta);
                        }

                        @Override
                        public void onReasoning(String delta) {
                            update(
                                    s,
                                    "agent_thought_chunk",
                                    u -> u.putObject("content")
                                            .put("type", "text")
                                            .put("text", delta));
                        }
                    });
            remember(s, user, result.text());
            account(s, result.usage());
            endTurn(id, "length".equals(result.finishReason()) ? "max_tokens" : "end_turn");
        } catch (ModelClient.Stopped stopped) {
            if (answer.length() > 0) {
                remember(s, user, answer + "\n\n[stopped by the user]");
            }
            endTurn(id, "cancelled");
        } catch (ModelClient.ModelException e) {
            error(id, -32000, String.valueOf(e.getMessage()));
        }
    }

    /** Keeps the exchange for the next turn. The reasoning is never sent back: providers refuse or ignore it. */
    private static void remember(Session s, ChatRequests.Message user, String answer) {
        synchronized (s.history) {
            s.history.add(user);
            s.history.add(new ChatRequests.Message("assistant", answer));
        }
    }

    /** Adds the request's cost to the chat's and tells the panel ({@code usage_update}). */
    private void account(Session s, Usage usage) {
        AgentProviders.Model model = AgentProviders.model(config.provider(), s.model);
        Double cost = usage.cost(model);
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
