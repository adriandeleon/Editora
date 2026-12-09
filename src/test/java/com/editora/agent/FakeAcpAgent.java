package com.editora.agent;

import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import com.editora.Os;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * A stand-in ACP agent for tests: a child JVM that speaks the newline-delimited JSON-RPC of the Agent Client
 * Protocol on stdin/stdout and never contacts a model. {@link #server} runs the same agent in-process, over an
 * {@link InProcessAcpTransport}, so one scenario exercises both transports. The first argument picks how the session behaves; the
 * text of each prompt picks what the turn does (see {@link #prompt}). Start it with {@link #command}.
 *
 * <p>Scenarios: {@code ok} (models and modes as catalogs), {@code bare} (a session with neither),
 * {@code configopts} (models and modes as {@code configOptions}), {@code nosession} ({@code session/new}
 * answers without an id), {@code newfail} / {@code resumefail} (the request is refused), {@code exit}
 * (the process ends at once), {@code slownew} ({@code session/new} answers once the test creates
 * {@link #GATE} in the agent's working folder), {@code load} (it offers {@code session/load}, which replays a prompt
 * and a reply), {@code plan} (a plan mode among the modes, the session in it; every
 * prompt is answered with {@code MODE[<mode>] PROMPT[[<text>]]}, so a test sees both).
 */
public final class FakeAcpAgent {

    private static final ObjectMapper M = new ObjectMapper();

    /** Where this agent writes its messages (stdout in a child JVM, a pipe in-process). */
    private final PrintStream out;

    /** The folder the agent runs in: {@link #GATE} is looked for here. */
    private final Path workDir;

    /** The session's mode. */
    private String mode = "ask";

    /** The request id of the plan approval {@code #planask} asks for. */
    private static final long PLAN_REQUEST = 702;

    private FakeAcpAgent(PrintStream out, Path workDir) {
        this.out = out;
        this.workDir = workDir;
    }

    /** The agent stopped as a process would by exiting with {@code code} ({@code #die}). */
    private static final class Died extends RuntimeException {
        final int code;

        Died(int code) {
            super("agent exited with " + code);
            this.code = code;
        }
    }

    /**
     * The same agent for an {@link InProcessAcpTransport}. {@code exit} ends the agent at once (status 0); {@code #die}
     * ends it by throwing (status 1), since an in-process agent has no exit code of its own to choose.
     */
    public static InProcessAcpTransport.Server server(String scenario) {
        return (in, output, cwd) -> {
            if (scenario.equals("exit")) {
                return;
            }
            new FakeAcpAgent(new PrintStream(output, true, StandardCharsets.UTF_8), cwd).run(scenario, in);
        };
    }

    /** The command line that runs this class in a child JVM with the test classpath. */
    public static List<String> command(String scenario) {
        return List.of(
                Path.of(System.getProperty("java.home"), "bin", Os.isWindows() ? "java.exe" : "java")
                        .toString(),
                "-cp",
                System.getProperty("java.class.path"),
                FakeAcpAgent.class.getName(),
                scenario);
    }

    /** {@link #command} as one quoted string, for a setting that holds a command line. */
    public static String commandLine(String scenario) {
        StringBuilder sb = new StringBuilder();
        for (String token : command(scenario)) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append('"').append(token).append('"');
        }
        return sb.toString();
    }

    /** The file a {@code slownew} agent waits for, in its working folder, before it answers {@code session/new}. */
    public static final String GATE = "release-session";

    /** Waits until {@link #GATE} exists in the working folder, watching the folder rather than sleeping. */
    private void awaitGate() throws Exception {
        Path gate = workDir.resolve(GATE);
        try (java.nio.file.WatchService watch = gate.getFileSystem().newWatchService()) {
            gate.getParent().register(watch, java.nio.file.StandardWatchEventKinds.ENTRY_CREATE);
            while (!java.nio.file.Files.exists(gate)) {
                java.nio.file.WatchKey key = watch.poll(1, java.util.concurrent.TimeUnit.SECONDS);
                if (key != null) {
                    key.pollEvents();
                    key.reset();
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        String scenario = args.length > 0 ? args[0] : "ok";
        // An agent speaks UTF-8 JSON; the JVM's own stdout charset is the console's (windows-1252 on Windows).
        System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
        if (scenario.equals("exit")) {
            System.exit(3);
        }
        System.err.println("fake agent ready"); // an agent's stderr is drained, never parsed
        try {
            new FakeAcpAgent(System.out, Path.of("").toAbsolutePath()).run(scenario, System.in);
        } catch (Died d) {
            System.exit(d.code);
        }
    }

    private void run(String scenario, java.io.InputStream input) throws Exception {
        BufferedReader in = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        String session = "sess-1";
        String model = "m1";
        mode = scenario.equals("plan") ? "plan" : "ask";
        JsonNode promptId = null; // the turn that is waiting for something
        for (String line; (line = in.readLine()) != null; ) {
            JsonNode msg = M.readTree(line);
            String method = msg.path("method").asText("");
            JsonNode params = msg.path("params");
            if (method.isEmpty()) {
                // The editor's answer to a request this agent made during a turn: report it and end the turn.
                if (msg.has("error")) {
                    chunk(
                            session,
                            "REFUSED[" + msg.path("error").path("code").asInt() + "]:"
                                    + msg.path("error").path("message").asText());
                } else {
                    chunk(session, "ANSWER:" + msg.path("result"));
                    String chosen =
                            msg.path("result").path("outcome").path("optionId").asText("");
                    if (msg.path("id").asLong() == PLAN_REQUEST && !chosen.isEmpty() && !chosen.equals("plan")) {
                        mode = chosen; // as Claude Code does: an approved plan leaves plan mode for the mode picked
                        String now = chosen;
                        update(session, "current_mode_update", u -> u.put("currentModeId", now));
                    }
                }
                endTurn(promptId, "end_turn");
                promptId = null;
                continue;
            }
            if (!msg.has("id")) {
                if (method.equals("session/cancel") && promptId != null) {
                    endTurn(promptId, "cancelled");
                    promptId = null;
                }
                continue;
            }
            JsonNode id = msg.get("id");
            switch (method) {
                case "initialize" -> {
                    ObjectNode init = M.createObjectNode().put("protocolVersion", 1);
                    if (scenario.equals("load")) {
                        init.putObject("agentCapabilities").put("loadSession", true);
                    }
                    result(id, init);
                }
                case "session/load" -> {
                    // A load replays the chat as updates before it answers (scenario "load").
                    session = params.path("sessionId").asText();
                    update(
                            session,
                            "user_message_chunk",
                            u -> u.putObject("content").put("type", "text").put("text", "replayed prompt"));
                    chunk(session, "REPLAYED[[" + session + "]]");
                    result(id, sessionInfo(scenario, session, model, mode));
                }
                case "session/new" -> {
                    if (scenario.equals("slownew")) {
                        awaitGate(); // an npx adapter that takes its time: the editor may move on meanwhile
                    }
                    if (scenario.equals("newfail")) {
                        error(id, "not logged in");
                    } else if (scenario.equals("nosession")) {
                        result(id, M.createObjectNode());
                    } else {
                        result(id, sessionInfo(scenario, session, model, mode));
                    }
                }
                case "session/resume" -> {
                    if (scenario.equals("resumefail")) {
                        error(id, "unknown session");
                    } else {
                        session = params.path("sessionId").asText();
                        result(id, sessionInfo(scenario, session, model, mode));
                    }
                }
                case "session/set_model" -> {
                    String wanted = params.path("modelId").asText();
                    if (wanted.equals("m-broken")) {
                        error(id, "no such model");
                    } else {
                        model = wanted;
                        result(id, M.createObjectNode());
                    }
                }
                case "session/set_mode" -> {
                    String wanted = params.path("modeId").asText();
                    if (wanted.equals("locked")) {
                        error(id, "mode is locked");
                    } else {
                        mode = wanted;
                        result(id, M.createObjectNode());
                    }
                }
                case "session/set_config_option" -> {
                    if (params.path("configId").asText().equals("model-option")) {
                        model = params.path("value").asText();
                    } else {
                        mode = params.path("value").asText();
                    }
                    result(id, sessionInfo(scenario, session, model, mode));
                }
                case "session/prompt" -> {
                    String text = params.path("prompt").path(0).path("text").asText();
                    if (scenario.equals("plan")) {
                        chunk(session, "MODE[" + mode + "] PROMPT[[" + text.replace("\n", "⏎") + "]]");
                    }
                    if (!prompt(session, id, text)) {
                        promptId = id; // answered later: by a cancel, or by the reply to a request of ours
                    }
                }
                default -> error(id, "unsupported: " + method);
            }
        }
    }

    /**
     * Plays one turn, chosen by a word in the prompt. Returns false when the turn stays open (it waits for a
     * cancel, or for the editor's answer to a request made here).
     */
    private boolean prompt(String session, JsonNode id, String text) {
        if (text.contains("#stream")) {
            chunk(session, "Hello, ");
            chunk(session, "world.");
            update(
                    session,
                    "agent_thought_chunk",
                    u -> u.putObject("content").put("type", "text").put("text", "hmm"));
            update(session, "tool_call", u -> u.put("title", "ls -la"));
            update(session, "tool_call_update", u -> u.put("status", "completed"));
            update(session, "tool_call_update", u -> u.put("status", "failed"));
            update(session, "plan", u -> {
                ArrayNode entries = u.putArray("entries");
                entries.addObject().put("content", "Read the file").put("status", "completed");
                entries.addObject().put("content", "Change it").put("status", "in_progress");
                entries.addObject().put("content", "Run the tests").put("status", "pending");
            });
            update(session, "current_mode_update", u -> u.put("currentModeId", "code"));
            update(session, "something_new", u -> u.put("x", 1));
            // Things a client must shrug off: blank and unparseable lines, a value that is not an object, an
            // answer nobody asked for, and a notification it does not know.
            out.println();
            out.println("this is not json");
            out.println("[1,2,3]");
            out.println("{\"jsonrpc\":\"2.0\",\"id\":424242,\"result\":{}}");
            out.println("{\"jsonrpc\":\"2.0\",\"id\":\"abc\",\"result\":{}}");
            out.println("{\"jsonrpc\":\"2.0\",\"method\":\"telemetry/event\",\"params\":{}}");
            chunk(session, " Done.");
        } else if (text.contains("#planask")) {
            // Claude Code's ExitPlanMode: a switch_mode call with the plan as its text, asked mid-turn.
            ObjectNode p = M.createObjectNode().put("sessionId", session);
            ObjectNode call = p.putObject("toolCall")
                    .put("toolCallId", "exit-plan")
                    .put("title", "Ready to code?")
                    .put("kind", "switch_mode");
            call.putArray("content")
                    .addObject()
                    .put("type", "content")
                    .putObject("content")
                    .put("type", "text")
                    .put("text", "1. Read the code\n2. Fix the bug");
            ArrayNode options = p.putArray("options");
            options.addObject()
                    .put("optionId", "acceptEdits")
                    .put("name", "Yes, and auto-accept edits")
                    .put("kind", "allow_always");
            options.addObject()
                    .put("optionId", "default")
                    .put("name", "Yes, and manually approve edits")
                    .put("kind", "allow_once");
            options.addObject()
                    .put("optionId", "plan")
                    .put("name", "No, keep planning")
                    .put("kind", "reject_once");
            request(PLAN_REQUEST, "session/request_permission", p);
            return false;
        } else if (text.contains("#plan")) {
            update(session, "plan", u -> {
                ArrayNode entries = u.putArray("entries");
                entries.addObject().put("content", "Read the code").put("status", "pending");
                entries.addObject().put("content", "Fix the bug").put("status", "pending");
            });
            chunk(session, "Here is my plan.");
        } else if (text.contains("#echo")) {
            chunk(session, "PROMPT[[" + text.replace("\n", "⏎") + "]]");
        } else if (text.contains("#hang")) {
            chunk(session, "working");
            return false;
        } else if (text.contains("#die")) {
            throw new Died(7);
        } else if (text.contains("#fail-bare")) {
            ObjectNode n = M.createObjectNode().put("jsonrpc", "2.0");
            n.set("id", id);
            n.putObject("error").put("code", -32000);
            out.println(n);
            return true;
        } else if (text.contains("#fail")) {
            error(id, "model overloaded");
            return true;
        } else if (text.contains("#nostop")) {
            result(id, M.createObjectNode());
            return true;
        } else if (text.contains("#config-other")) {
            configUpdate("some-other-session", "m2", "code");
        } else if (text.contains("#config")) {
            configUpdate(session, "m2", "code");
        } else if (text.contains("#read ")) {
            ObjectNode p = M.createObjectNode().put("sessionId", session).put("path", argument(text, "#read "));
            request(700, "fs/read_text_file", p);
            return false;
        } else if (text.contains("#write ")) {
            ObjectNode p = M.createObjectNode()
                    .put("sessionId", session)
                    .put("path", argument(text, "#write "))
                    .put("content", "written by the agent\n");
            request(701, "fs/write_text_file", p);
            return false;
        } else if (text.contains("#terminal")) {
            request(703, "terminal/create", M.createObjectNode().put("sessionId", session));
            return false;
        }
        endTurn(id, "end_turn");
        return true;
    }

    /** The rest of the line after {@code keyword}. */
    private static String argument(String text, String keyword) {
        String rest = text.substring(text.indexOf(keyword) + keyword.length());
        int nl = rest.indexOf('\n');
        return (nl >= 0 ? rest.substring(0, nl) : rest).strip();
    }

    private static ObjectNode sessionInfo(String scenario, String session, String model, String mode) {
        ObjectNode info = M.createObjectNode().put("sessionId", session);
        if (scenario.equals("bare")) {
            return info;
        }
        if (scenario.equals("configopts")) {
            ArrayNode options = info.putArray("configOptions");
            ObjectNode modelOption = options.addObject()
                    .put("type", "select")
                    .put("category", "model")
                    .put("id", "model-option")
                    .put("currentValue", model);
            ArrayNode modelValues = modelOption.putArray("options");
            modelValues.addObject().put("value", "m1").put("name", "Model One");
            modelValues.addObject().put("value", "m2").put("name", "Model Two");
            ObjectNode modeOption = options.addObject()
                    .put("type", "select")
                    .put("category", "mode")
                    .put("id", "mode-option")
                    .put("currentValue", mode);
            ArrayNode modeValues = modeOption.putArray("options");
            modeValues.addObject().put("value", "ask").put("name", "Ask");
            modeValues.addObject().put("value", "code").put("name", "Code");
            return info;
        }
        ObjectNode models = info.putObject("models").put("currentModelId", model);
        ArrayNode availableModels = models.putArray("availableModels");
        availableModels
                .addObject()
                .put("modelId", "m1")
                .put("name", "Model One")
                .put("description", "fast");
        availableModels
                .addObject()
                .put("modelId", "m2")
                .put("name", "Model Two")
                .put("description", "careful");
        availableModels
                .addObject()
                .put("modelId", "m-broken")
                .put("name", "Broken")
                .put("description", "refused");
        ObjectNode modes = info.putObject("modes").put("currentModeId", mode);
        ArrayNode availableModes = modes.putArray("availableModes");
        availableModes.addObject().put("id", "ask").put("name", "Ask").put("description", "asks first");
        availableModes.addObject().put("id", "code").put("name", "Code").put("description", "edits");
        availableModes.addObject().put("id", "locked").put("name", "Locked").put("description", "refused");
        if (scenario.equals("plan")) {
            availableModes.addObject().put("id", "plan").put("name", "Plan").put("description", "plans first");
        }
        return info;
    }

    private void configUpdate(String session, String model, String mode) {
        ObjectNode message = M.createObjectNode().put("jsonrpc", "2.0").put("method", "session/update");
        ObjectNode params = message.putObject("params").put("sessionId", session);
        ObjectNode update = sessionInfo("configopts", session, model, mode);
        update.put("sessionUpdate", "config_option_update");
        params.set("update", update);
        out.println(message);
    }

    private void chunk(String session, String text) {
        update(
                session,
                "agent_message_chunk",
                u -> u.putObject("content").put("type", "text").put("text", text));
    }

    private void update(String session, String kind, Consumer<ObjectNode> fill) {
        ObjectNode message = M.createObjectNode().put("jsonrpc", "2.0").put("method", "session/update");
        ObjectNode params = message.putObject("params").put("sessionId", session);
        ObjectNode update = params.putObject("update").put("sessionUpdate", kind);
        fill.accept(update);
        out.println(message);
    }

    private void request(long id, String method, ObjectNode params) {
        ObjectNode message =
                M.createObjectNode().put("jsonrpc", "2.0").put("id", id).put("method", method);
        message.set("params", params);
        out.println(message);
    }

    private void endTurn(JsonNode id, String stopReason) {
        if (id != null) {
            result(id, M.createObjectNode().put("stopReason", stopReason));
        }
    }

    private void result(JsonNode id, ObjectNode result) {
        ObjectNode message = M.createObjectNode().put("jsonrpc", "2.0");
        message.set("id", id);
        message.set("result", result);
        out.println(message);
    }

    private void error(JsonNode id, String text) {
        ObjectNode message = M.createObjectNode().put("jsonrpc", "2.0");
        message.set("id", id);
        message.putObject("error").put("code", -32000).put("message", text);
        out.println(message);
    }
}
