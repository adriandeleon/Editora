package com.editora.agent;

import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.editora.base.Os;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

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
 * {@link #GATE} in the agent's working folder), {@code slowresume} ({@code session/resume} likewise), {@code load} (it offers {@code session/load}, which replays a prompt
 * and a reply), {@code resumereplay} (it offers no {@code session/load}, yet replays a prompt and a reply to a
 * {@code session/resume}, as the Claude Code CLI wrapper did: ADE review 2026-12-10, L2), {@code plan} (a plan mode among the modes, the session in it; every prompt is answered with
 * {@code MODE[<mode>] PROMPT[[<text>]]}, so a test sees both), {@code replay <file>} (each turn is played from a
 * fixture file: see {@link Replay}; the screenshot harness's ADE pictures use it), {@code effort} (as
 * {@code configopts}, with an effort level as a {@code thought_level} option: Low, Medium, High), {@code mixed} (models
 * and modes as catalogs, the effort level as the only config option, and a config answer that carries the options
 * alone, as Qwen Code does), {@code steer} (it
 * says Editora's {@code steer}, {@code rewind} and {@code fork} as the Claude Code CLI agent does: a message written
 * during a {@code #hang} turn is answered {@code STEERED[[<text>|<messageId>]]} and ends it, each ended turn names a
 * message, and a rewind or a fork is written to {@link #REWOUND} or {@link #FORKED} in its folder).
 *
 * <p>Editora's MCP server, as the session offered it: {@code #mcp} answers {@code MCP[[<mcpServers>]]} (the last
 * {@code session/new}, {@code session/resume} or {@code session/load}'s; each started with its {@code env}), {@code
 * #mcpcall tools/list} answers the names of the tools it offers, {@code #mcpcall <tool> <json>} runs the first
 * offered server, calls {@code tool} and answers {@code MCPCALL[[<its text>]]} (each such line of the prompt in turn,
 * one answer each), and {@code #mcpstart} starts it and
 * leaves it running ({@code MCPPID[[<pid>]]}, then the {@code #mcp} answer).
 *
 * <p>An AI review's prompt (one with an {@code ```editora-review} block) is answered with one finding on the first
 * added line of the first file its diff shows, naming the session's mode ({@link #review}); with {@code #hangreview} in
 * its diff the turn stays open until cancelled, and with {@code #noblock} it answers with no findings block.
 *
 * <p>Words of a prompt for the ADE composer's tests: {@code #attached} answers {@code ATTACHED[[name, …]]} with the
 * names of the resources the prompt carried, {@code #usage} reports {@code usage_update} (90k of 100k tokens, $0.42),
 * {@code #commands} offers the slash commands {@code /compact} and {@code /review}, {@code #compact} reports that the
 * context was compacted ({@code _editora_compacted}, 120k tokens before), {@code #gated} says
 * {@code working} and ends the turn once {@link #GATE} exists ({@code #gatedfail}: the turn fails then), {@code #loop}
 * makes the same tool call three times and keeps the turn open (the ADE's Looks stuck, H7).
 *
 * <p>Subagents (ACP child sessions, docs/ade-side-sessions.md part A): {@code #subagents}, to a client that opted in
 * ({@code clientCapabilities.subagents}), starts two, {@code <session>/a} ("Explore the code", from call
 * {@code task-a}) and {@code <session>/b} ("Check the tests", from {@code task-b}), each with its own text and tool
 * calls, and asks permission on {@code <session>/b}'s id to run its tests; once answered, both end and so does the
 * turn. A {@code session/cancel} on a child ends that child, cancelled, and not the turn. To a client that did not opt
 * in it answers {@code NO-SUBAGENTS}. {@code #bgsubagent} starts {@code <session>/g} ("Scan in the background") and
 * ends the turn with it still running. {@code #bgask} starts it too, and it asks permission on its own id; once
 * {@link #GATE} exists the turn ends while the request waits, and once answered it says {@code BG-ANSWER:<optionId>}
 * and ends.
 *
 * <p>Background commands, as the Claude Code CLI agent says them ({@code _editora_background}): {@code #bgshell}
 * says one runs and ends the turn with it still running. Once {@link #GATE} exists it ends, and the agent runs a turn
 * of its own to say so ({@code The command ended.}), which ends once {@link #OWN_TURN_END} exists too.
 *
 * <p>Plans (unstable {@code plan_update}, docs/ade-acp-v2.md): {@code #planwrite}, to a client that offers
 * {@code clientCapabilities.plan}, writes plan {@code p1} in Markdown twice, as codex-acp streams one ("# Fix\n\n1.
 * Read", then the whole "# Fix\n\n1. Read\n2. Fix the bug"), sends task list {@code t1} as an {@code items} plan,
 * and says {@code Planned.}; to one that does not, it says the plan as its reply ({@code PLAN-AS-REPLY}).
 * {@code #looks[<file>|…]} reads each file named, says what its context comes to, then echoes the prompt.
 * {@code #modeto <id>} switches the session to mode {@code id} by itself ({@code current_mode_update}), asking nothing.
 * {@code #planremove} takes both back ({@code plan_removed}). Plans whose approval is asked too, the same plan
 * twice: {@code #planthenask}, as Codex does, writes {@link #ASKED_PLAN} as plan {@code p1}, then asks "Implement this
 * plan?" with it as the request's {@code rawInput.plan}; {@code #askthenplan}, as Claude Code does, asks with it as the
 * request's text and, once answered, sends it as plan {@code plan-mode}. Either answer ends the turn.
 */
public final class FakeAcpAgent {

    private static final ObjectMapper M = new ObjectMapper();

    /** Where this agent writes its messages (stdout in a child JVM, a pipe in-process). */
    private final PrintStream out;

    /** The folder the agent runs in: {@link #GATE} is looked for here. */
    private final Path workDir;

    /** The session's mode. */
    private String mode = "ask";

    /** Whether the client opted in to subagent sessions at {@code initialize}. */
    private boolean subagentsOffered;
    /** Whether the client offered {@code clientCapabilities.plan}: {@code #planwrite} then sends plans as plans. */
    private boolean planOffered;

    /** The children of {@code #subagents} the client stopped: not ended again when the turn finishes. */
    private final Set<String> stoppedChildren = new HashSet<>();

    /** The request id of {@code #subagents}' permission request. */
    private static final long SUBAGENT_REQUEST = 706;

    /** The request id of {@code #bgask}'s permission request, asked after its turn ended. */
    private static final long BG_REQUEST = 707;

    /** The content blocks of the prompt being answered: its text, then what it attached. */
    private @Nullable JsonNode lastPrompt;

    /** The session's effort level, in the {@code effort} scenario. */
    private String effort = "medium";

    /** The plan {@code #planthenask} and {@code #askthenplan} write and ask approval for. */
    public static final String ASKED_PLAN = "# Plan\n\n1. Read the code\n2. Fix the bug\n";

    /** The request id of {@code #planthenask}'s and {@code #askthenplan}'s plan approval. */
    private static final long PLAN_ASKED_REQUEST = 719;

    /** Whether {@code #askthenplan}'s answer is to be followed by its plan, as Claude Code sends the plan approved. */
    private boolean planAfterAnswer;

    /** The request id of the plan approval {@code #planask} asks for. */
    private static final long PLAN_REQUEST = 702;

    /**
     * The id of {@code #diskedit}'s read of the file it then writes itself: the agent announced the edit (a pending
     * tool call) before the read, so the editor has seen the announcement by the time the read is answered.
     */
    private static final long DISK_READ_REQUEST = 712;

    /** The file {@code #diskedit} or {@code #diskreject} works on, until the editor answers its read; else null. */
    private @Nullable Path diskEdit;

    /** Whether the edit under way is {@code #diskreject}'s: the call fails and the file is left alone. */
    private boolean diskReject;

    /** The turns a {@code replay} agent plays; null for every other scenario. */
    private @Nullable Replay replay;

    /** The folder the session works in, as {@code session/new} named it: a replay's paths are relative to it. */
    private @Nullable Path sessionCwd;

    /** The MCP servers the last {@code session/new}, {@code session/resume} or {@code session/load} offered. */
    private JsonNode mcpServers = M.createArrayNode();

    /** The standing instructions the last session/new or resume carried ({@code _meta.editora.instructions}). */
    private String instructions = "";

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

    /** A {@code replay} agent for an {@link InProcessAcpTransport}, playing the turns in {@code fixture}. */
    public static InProcessAcpTransport.Server replayServer(Path fixture) {
        return (in, output, cwd) -> {
            FakeAcpAgent agent = new FakeAcpAgent(new PrintStream(output, true, StandardCharsets.UTF_8), cwd);
            agent.replay = Replay.read(fixture);
            agent.run("replay", in);
        };
    }

    /** The command line that runs this class in a child JVM with the test classpath. */
    public static List<String> command(String scenario) {
        return command(scenario, new String[0]);
    }

    /** {@link #command(String)} with more arguments after the scenario (a {@code replay}'s fixture file). */
    public static List<String> command(String scenario, String... more) {
        List<String> out = new java.util.ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", Os.isWindows() ? "java.exe" : "java")
                        .toString(),
                "-cp",
                System.getProperty("java.class.path"),
                FakeAcpAgent.class.getName(),
                scenario));
        out.addAll(List.of(more));
        return List.copyOf(out);
    }

    /** {@link #command} as one quoted string, for a setting that holds a command line. */
    public static String commandLine(String scenario, String... more) {
        StringBuilder sb = new StringBuilder();
        for (String token : command(scenario, more)) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append('"').append(token).append('"');
        }
        return sb.toString();
    }

    /** The file whose coming ends {@code #bgshell}'s turn of the agent's own. */
    public static final String OWN_TURN_END = "end-own-turn";

    /** The file a {@code slownew} agent waits for, in its working folder, before it answers {@code session/new}. */
    public static final String GATE = "release-session";

    /**
     * While this file is in the agent's working folder, {@code session/set_mode} waits to answer, in any scenario: a
     * test holds a resumed session as its mode is put back.
     */
    public static final String HOLD_MODE = "hold-set-mode";

    /**
     * While this file is in the agent's working folder as it starts, a polite stop (SIGTERM) does not end it: its
     * shutdown never finishes, and only a forced kill does. A test holds an agent that is still ending as its window
     * closes.
     */
    public static final String HOLD_EXIT = "hold-exit";

    /** Waits until {@link #GATE} exists in the working folder, watching the folder rather than sleeping. */
    private void awaitGate() throws Exception {
        awaitFile(GATE, true);
    }

    /** Waits until {@code name} in the working folder exists ({@code present}) or is gone, watching the folder. */
    private void awaitFile(String name, boolean present) throws Exception {
        Path gate = workDir.resolve(name);
        try (java.nio.file.WatchService watch = gate.getFileSystem().newWatchService()) {
            gate.getParent()
                    .register(
                            watch,
                            java.nio.file.StandardWatchEventKinds.ENTRY_CREATE,
                            java.nio.file.StandardWatchEventKinds.ENTRY_DELETE);
            while (java.nio.file.Files.exists(gate) != present) {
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
        if (java.nio.file.Files.exists(Path.of(HOLD_EXIT))) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    new java.util.concurrent.CountDownLatch(1).await(); // until a forced kill
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }
        System.err.println("fake agent ready"); // an agent's stderr is drained, never parsed
        try {
            FakeAcpAgent agent = new FakeAcpAgent(System.out, Path.of("").toAbsolutePath());
            if (scenario.equals("replay")) {
                agent.replay = Replay.read(Path.of(args[1]));
            }
            agent.run(scenario, System.in);
        } catch (Died d) {
            System.exit(d.code);
        }
    }

    private void run(String scenario, java.io.InputStream input) throws Exception {
        names = scenario.equals("steer");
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
                if (replay != null && promptId != null) {
                    // A replayed turn goes on after the editor's answer, until its next request or its end.
                    if (replay.answered(this, session, msg)) {
                        endTurn(promptId, "end_turn");
                        promptId = null;
                    }
                    continue;
                }
                if (msg.path("id").asLong() == DISK_READ_REQUEST && diskEdit != null) {
                    finishDiskEdit(session);
                    endTurn(promptId, "end_turn");
                    promptId = null;
                    continue;
                }
                if (msg.path("id").asLong() == BG_REQUEST) { // #bgask's: no turn waits on it
                    String g = session + "/g";
                    String chosen =
                            msg.path("result").path("outcome").path("optionId").asText("");
                    chunk(g, "BG-ANSWER:" + chosen);
                    subagent(session, g, null, null, "idle", "end_turn");
                    continue;
                }
                // The editor's answer to a request this agent made during a turn: report it and end the turn.
                if (msg.has("error")) {
                    chunk(
                            session,
                            "REFUSED[" + msg.path("error").path("code").asInt() + "]:"
                                    + msg.path("error").path("message").asText());
                } else if (msg.path("id").asLong() == SUBAGENT_REQUEST) {
                    finishSubagents(
                            session,
                            msg.path("result").path("outcome").path("optionId").asText(""));
                } else {
                    if (msg.path("id").asLong() == PLAN_ASKED_REQUEST && planAfterAnswer) {
                        planAfterAnswer = false;
                        update(
                                session,
                                "plan_update",
                                u -> u.putObject("plan")
                                        .put("type", "markdown")
                                        .put("planId", "plan-mode")
                                        .put("content", ASKED_PLAN.strip()));
                    }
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
                String cancelled = params.path("sessionId").asText("");
                if (method.equals("session/cancel") && cancelled.startsWith(session + "/")) {
                    subagent(session, cancelled, null, null, "idle", "cancelled"); // a child stops; the turn goes on
                    stoppedChildren.add(cancelled);
                    continue;
                }
                if (method.equals("session/cancel") && promptId != null) {
                    endTurn(promptId, "cancelled");
                    promptId = null;
                }
                continue;
            }
            JsonNode id = msg.get("id");
            switch (method) {
                case "initialize" -> {
                    subagentsOffered =
                            params.path("clientCapabilities").path("subagents").isObject();
                    planOffered = params.path("clientCapabilities").path("plan").isObject();
                    ObjectNode init = M.createObjectNode().put("protocolVersion", 1);
                    if (scenario.equals("load")) {
                        init.putObject("agentCapabilities").put("loadSession", true);
                    } else if (scenario.equals("rules")) {
                        // Takes standing instructions with a session, as the Claude Code CLI agent does (H2).
                        init.putObject("agentCapabilities")
                                .putObject("_meta")
                                .putObject("editora")
                                .put("instructions", true);
                    } else if (scenario.equals("steer")) {
                        // Editora's own, as the Claude Code CLI agent says them (G4, G6).
                        init.putObject("agentCapabilities")
                                .putObject("_meta")
                                .putObject("editora")
                                .put("steer", true)
                                .put("rewind", true)
                                .put("fork", true);
                    }
                    result(id, init);
                }
                case "session/load" -> {
                    // A load replays the chat as updates before it answers (scenario "load").
                    mcpServers = params.path("mcpServers");
                    session = params.path("sessionId").asText();
                    replayChat(session);
                    result(id, sessionInfo(scenario, session, model, mode));
                }
                case "session/new" -> {
                    mcpServers = params.path("mcpServers");
                    instructions = params.path("_meta")
                            .path("editora")
                            .path("instructions")
                            .asText("");
                    String fork = params.path("_meta")
                            .path("editora")
                            .path("forkFrom")
                            .asText("");
                    if (!fork.isEmpty()) {
                        note(FORKED, fork);
                    }
                    if (params.hasNonNull("cwd")) {
                        sessionCwd = Path.of(params.path("cwd").asText());
                    }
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
                    mcpServers = params.path("mcpServers");
                    instructions = params.path("_meta")
                            .path("editora")
                            .path("instructions")
                            .asText("");
                    JsonNode rewind = params.path("_meta").path("editora").path("rewind");
                    if (rewind.isObject()) {
                        note(
                                REWOUND,
                                "resume:" + rewind.path("resumeAt").asText("") + "|"
                                        + rewind.path("prompt").asText(""));
                    }
                    if (scenario.equals("resumefail")) {
                        error(id, "unknown session");
                    } else {
                        if (scenario.equals("slowresume")) {
                            awaitGate(); // a resume that takes its time: the user may Stop meanwhile
                        }
                        session = params.path("sessionId").asText();
                        if (scenario.equals("resumereplay")) {
                            replayChat(session); // unannounced: no loadSession was offered
                        }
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
                    if (java.nio.file.Files.exists(workDir.resolve(HOLD_MODE))) {
                        awaitFile(HOLD_MODE, false); // held by a test, until it removes the file
                    }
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
                    } else if (params.path("configId").asText().equals("effort-option")) {
                        effort = params.path("value").asText();
                    } else {
                        mode = params.path("value").asText();
                    }
                    if (scenario.equals("mixed")) {
                        // As Qwen Code answers: the options list alone, not the models and modes beside it.
                        ObjectNode answer = M.createObjectNode();
                        answer.set(
                                "configOptions",
                                sessionInfo(scenario, session, model, mode).get("configOptions"));
                        result(id, answer);
                    } else {
                        result(id, sessionInfo(scenario, session, model, mode));
                    }
                }
                case "session/prompt" -> {
                    String text = params.path("prompt").path(0).path("text").asText();
                    lastPrompt = params.path("prompt");
                    turnSession = session;
                    if (scenario.equals("plan")) {
                        chunk(session, "MODE[" + mode + "] PROMPT[[" + text.replace("\n", "⏎") + "]]");
                    }
                    boolean ended = replay != null ? replay.start(this, session, text) : prompt(session, id, text);
                    if (replay != null && ended) {
                        endTurn(id, "end_turn");
                    }
                    if (!ended) {
                        promptId = id; // answered later: by a cancel, or by the reply to a request of ours
                    }
                }
                case "_editora/session/steer" -> {
                    if (promptId == null) {
                        error(id, "No turn is running in this chat.");
                    } else {
                        String text = params.path("prompt").path(0).path("text").asText();
                        String messageId = params.path("_meta")
                                .path("editora")
                                .path("messageId")
                                .asText("");
                        result(id, M.createObjectNode());
                        chunk(session, "STEERED[[" + text + "|" + messageId + "]]");
                        endTurn(promptId, "end_turn"); // the turn that waited ends with the message it took
                        promptId = null;
                    }
                }
                case "_editora/session/rewind" -> {
                    note(
                            REWOUND,
                            "rewind:" + params.path("resumeAt").asText("") + "|"
                                    + params.path("prompt").asText(""));
                    result(id, M.createObjectNode());
                }
                default -> error(id, "unsupported: " + method);
            }
        }
    }

    /** {@code steer}: where {@code _editora/session/rewind} (or a resume with a rewind) is written, in the folder. */
    public static final String REWOUND = "fake-agent-rewound.txt";

    /** {@code steer}: where a {@code session/new} that forks another session writes that session's id. */
    public static final String FORKED = "fake-agent-forked.txt";

    /** Writes {@code text} to {@code file} in the agent's folder, for a test to read. */
    private void note(String file, String text) {
        try {
            java.nio.file.Files.writeString(workDir.resolve(file), text, StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The session of the last {@code session/prompt}: whose reply {@link #endTurn} names ({@code steer}). */
    private @Nullable String turnSession;

    /** Whether ended turns name their reply ({@code steer}). */
    private boolean names;

    /** Names the agent's last message, as the Claude Code CLI agent does ({@code _editora_message}). */
    private void mark(String session) {
        String messageId = java.util.UUID.randomUUID().toString();
        update(session, "_editora_message", u -> u.put("messageId", messageId));
    }

    /**
     * Answers an AI review's prompt (docs/ade-side-panes.md, "AI review"): it reads the first changed file the prompt's
     * diff shows, then ends its answer with a findings block of one finding on that file's first added line, whose body
     * names the mode the session is in ({@code REVIEWED in mode <mode>}). With {@code #hangreview} in the diff it reads
     * and then leaves the turn open, until it is cancelled (false).
     */
    private boolean review(String session, String text) {
        java.util.regex.Matcher heading =
                java.util.regex.Pattern.compile("(?m)^### (\\S+) \\(").matcher(text);
        boolean found = heading.find();
        String path = found ? heading.group(1) : "missing.txt";
        java.util.regex.Matcher added =
                java.util.regex.Pattern.compile("(?m)^\\s*(\\d+) \\+ ").matcher(text);
        int line = added.find(found ? heading.end() : 0) ? Integer.parseInt(added.group(1)) : 1;
        update(
                session,
                "tool_call",
                u -> u.put("toolCallId", "review-read")
                        .put("title", "Read " + path)
                        .put("kind", "read")
                        .put("status", "completed"));
        if (text.contains("#hangreview")) {
            return false;
        }
        if (text.contains("#noblock")) {
            chunk(session, "I looked and have nothing in the asked form.");
            return true;
        }
        chunk(
                session,
                "Looked at the change.\n\n```editora-review\n[{\"path\": \"" + path + "\", \"line\": " + line
                        + ", \"severity\": \"important\", \"category\": \"correctness\", \"body\": \"REVIEWED in mode "
                        + mode + "\"}]\n```\n");
        return true;
    }

    /** Replays a stored chat as updates: one prompt and its reply, which names the session. */
    private void replayChat(String session) {
        update(
                session,
                "user_message_chunk",
                u -> u.putObject("content").put("type", "text").put("text", "replayed prompt"));
        chunk(session, "REPLAYED[[" + session + "]]");
    }

    /**
     * Plays one turn, chosen by a word in the prompt. Returns false when the turn stays open (it waits for a
     * cancel, or for the editor's answer to a request made here).
     */
    private boolean prompt(String session, JsonNode id, String text) {
        if (text.contains("```editora-review")) {
            if (!review(session, text)) {
                return false;
            }
            endTurn(id, "end_turn");
            return true;
        }
        if (text.contains("#bgask") && subagentsOffered) {
            // A background subagent that asks permission, then its turn ends while the request waits.
            String g = session + "/g";
            subagent(session, g, "Scan in the background", "Explore", "running", null);
            chunk(session, "Started.");
            ObjectNode p = M.createObjectNode().put("sessionId", g);
            p.putObject("toolCall")
                    .put("toolCallId", "scan-1")
                    .put("title", "Run find .")
                    .put("kind", "execute");
            ArrayNode options = p.putArray("options");
            options.addObject().put("optionId", "once").put("name", "Allow").put("kind", "allow_once");
            options.addObject().put("optionId", "no").put("name", "Reject").put("kind", "reject_once");
            subagent(session, g, null, null, "requires_action", null);
            request(BG_REQUEST, "session/request_permission", p);
            try {
                awaitGate(); // the client shows the request before the turn ends
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            endTurn(id, "end_turn");
            return true;
        }
        if (text.contains("#bgshell")) {
            // A command run in the background: it outlives the turn; its end starts a turn of the agent's own.
            update(session, "_editora_background", u -> u.put("shells", 1).put("ownTurn", false));
            chunk(session, "Started in the background.");
            endTurn(id, "end_turn");
            Thread.ofPlatform().daemon().name("fake-bgshell").start(() -> {
                try {
                    awaitGate();
                    update(
                            session,
                            "_editora_background",
                            u -> u.put("shells", 0).put("ownTurn", true));
                    chunk(session, "The command ended.");
                    awaitFile(OWN_TURN_END, true);
                    update(
                            session,
                            "_editora_background",
                            u -> u.put("shells", 0).put("ownTurn", false));
                } catch (Exception e) {
                    // the agent is going: its command goes with it
                }
            });
            return true;
        }
        if (text.contains("#bgsubagent") && subagentsOffered) {
            // A background subagent: announced, then the turn ends while it still runs.
            String g = session + "/g";
            update(
                    session,
                    "tool_call",
                    u -> u.put("toolCallId", "task-g")
                            .put("title", "Agent: Scan in the background")
                            .put("kind", "think")
                            .put("status", "in_progress"));
            subagent(session, g, "Scan in the background", "Explore", "running", null);
            linkCall(session, "task-g", g);
            chunk(session, "Started.");
            endTurn(id, "end_turn");
            return true;
        }
        if (text.contains("#subagents")) {
            if (!subagentsOffered) {
                chunk(session, "NO-SUBAGENTS");
                endTurn(id, "end_turn");
                return true;
            }
            chunk(session, "Starting two subagents.");
            String a = session + "/a";
            String b = session + "/b";
            update(
                    session,
                    "tool_call",
                    u -> u.put("toolCallId", "task-a")
                            .put("title", "Agent: Explore the code")
                            .put("kind", "think")
                            .put("status", "in_progress"));
            subagent(session, a, "Explore the code", "Explore", "running", null);
            linkCall(session, "task-a", a);
            update(
                    session,
                    "tool_call",
                    u -> u.put("toolCallId", "task-b")
                            .put("title", "Agent: Check the tests")
                            .put("kind", "think")
                            .put("status", "in_progress"));
            linkCall(session, "task-b", b); // the link comes first here: the run takes it when announced
            subagent(session, b, "Check the tests", "general", "running", null);
            chunk(a, "Reading ");
            chunk(a, "the code.");
            update(
                    a,
                    "tool_call",
                    u -> u.put("toolCallId", "read-1")
                            .put("title", "Read Foo.java")
                            .put("kind", "read")
                            .put("status", "in_progress"));
            update(a, "tool_call_update", u -> u.put("toolCallId", "read-1").put("status", "completed"));
            update(
                    a,
                    "agent_thought_chunk",
                    u -> u.putObject("content").put("type", "text").put("text", "hmm"));
            update(
                    b,
                    "tool_call",
                    u -> u.put("toolCallId", "run-1")
                            .put("title", "Run mvn test")
                            .put("kind", "execute")
                            .put("status", "pending"));
            ObjectNode p = M.createObjectNode().put("sessionId", b);
            p.putObject("toolCall")
                    .put("toolCallId", "run-1")
                    .put("title", "Run mvn test")
                    .put("kind", "execute")
                    .putObject("rawInput")
                    .put("command", "mvn test");
            ArrayNode options = p.putArray("options");
            options.addObject().put("optionId", "once").put("name", "Allow").put("kind", "allow_once");
            options.addObject().put("optionId", "no").put("name", "Reject").put("kind", "reject_once");
            subagent(session, b, null, null, "requires_action", null); // as ACP asks: it waits on the client
            request(SUBAGENT_REQUEST, "session/request_permission", p);
            return false;
        }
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
        } else if (text.contains("#planwrite")) {
            if (planOffered) {
                for (String md : List.of("# Fix\n\n1. Read", "# Fix\n\n1. Read\n2. Fix the bug")) {
                    update(
                            session,
                            "plan_update",
                            u -> u.putObject("plan")
                                    .put("type", "markdown")
                                    .put("planId", "p1")
                                    .put("content", md));
                }
                update(session, "plan_update", u -> {
                    ObjectNode plan = u.putObject("plan").put("type", "items").put("planId", "t1");
                    ArrayNode entries = plan.putArray("entries");
                    entries.addObject()
                            .put("content", "Read")
                            .put("status", "completed")
                            .put("priority", "high");
                    entries.addObject()
                            .put("content", "Fix the bug")
                            .put("status", "pending")
                            .put("priority", "high");
                });
                chunk(session, "Planned.");
            } else {
                chunk(session, "PLAN-AS-REPLY");
            }
        } else if (text.contains("#planremove")) {
            for (String planId : List.of("p1", "t1")) {
                update(session, "plan_removed", u -> u.put("planId", planId));
            }
            chunk(session, "Removed.");
        } else if (text.contains("#planthenask") || text.contains("#askthenplan")) {
            boolean codex = text.contains("#planthenask");
            if (codex) {
                update(
                        session,
                        "plan_update",
                        u -> u.putObject("plan")
                                .put("type", "markdown")
                                .put("planId", "p1")
                                .put("content", ASKED_PLAN));
            }
            ObjectNode p = M.createObjectNode().put("sessionId", session);
            ObjectNode call = p.putObject("toolCall")
                    .put("toolCallId", codex ? "plan-review:p1" : "exit-plan")
                    .put("title", codex ? "Implement this plan?" : "Approve Plan")
                    .put("kind", "switch_mode");
            if (codex) {
                call.putObject("rawInput").put("plan", ASKED_PLAN);
            } else {
                call.putArray("content")
                        .addObject()
                        .put("type", "content")
                        .putObject("content")
                        .put("type", "text")
                        .put("text", ASKED_PLAN);
            }
            ArrayNode options = p.putArray("options");
            options.addObject().put("optionId", "implement").put("name", "Yes").put("kind", "allow_once");
            options.addObject().put("optionId", "revise").put("name", "No").put("kind", "reject_once");
            planAfterAnswer = !codex;
            request(PLAN_ASKED_REQUEST, "session/request_permission", p);
            return false;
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
        } else if (text.contains("#formwithdraw")) {
            // Asks for a form, then withdraws it at once ($/cancel_request): the editor's one answer ends the turn.
            ObjectNode p = M.createObjectNode()
                    .put("sessionId", session)
                    .put("mode", "form")
                    .put("message", "Codex needs your input to continue.");
            ObjectNode schema = p.putObject("requestedSchema").put("type", "object");
            schema.putObject("properties")
                    .putObject("note")
                    .put("type", "string")
                    .put("title", "Note");
            request(709, "elicitation/create", p);
            ObjectNode cancel = M.createObjectNode().put("jsonrpc", "2.0").put("method", "$/cancel_request");
            cancel.putObject("params").put("requestId", 709);
            out.println(cancel);
            return false;
        } else if (text.contains("#form")) {
            // A form to fill in (elicitation/create), as Codex asks its questions: the answer ends the turn.
            ObjectNode p = M.createObjectNode()
                    .put("sessionId", session)
                    .put("mode", "form")
                    .put("message", "Codex needs your input to continue.");
            ObjectNode schema = p.putObject("requestedSchema").put("type", "object");
            schema.putArray("required").add("db").add("port");
            ObjectNode props = schema.putObject("properties");
            ObjectNode db = props.putObject("db").put("type", "string").put("title", "Which database?");
            db.putArray("oneOf")
                    .add(M.createObjectNode().put("const", "pg").put("title", "PostgreSQL"))
                    .add(M.createObjectNode().put("const", "sqlite").put("title", "SQLite"));
            props.putObject("port").put("type", "integer").put("title", "Port").put("minimum", 1);
            props.putObject("note").put("type", "string").put("title", "Note");
            request(708, "elicitation/create", p);
            return false;
        } else if (text.contains("#withdraw")) {
            // Asks, then withdraws the question at once ($/cancel_request), as an agent does whose turn was stopped:
            // the editor's answer, whichever it is, ends the turn.
            ObjectNode p = M.createObjectNode().put("sessionId", session);
            p.putObject("toolCall")
                    .put("toolCallId", "gone")
                    .put("title", "rm -rf build")
                    .put("kind", "execute");
            p.putArray("options")
                    .addObject()
                    .put("optionId", "once")
                    .put("name", "Allow")
                    .put("kind", "allow_once");
            request(705, "session/request_permission", p);
            ObjectNode cancel = M.createObjectNode().put("jsonrpc", "2.0").put("method", "$/cancel_request");
            cancel.putObject("params").put("requestId", 705);
            out.println(cancel);
            return false;
        } else if (text.contains("#runask")) {
            // A command to run, asked mid-turn: its card offers "Always allow in this project" (git status).
            ObjectNode p = M.createObjectNode().put("sessionId", session);
            p.putObject("toolCall")
                    .put("toolCallId", "run")
                    .put("title", "git status")
                    .put("kind", "execute")
                    .putObject("rawInput")
                    .put("command", "git status");
            ArrayNode options = p.putArray("options");
            options.addObject().put("optionId", "once").put("name", "Allow").put("kind", "allow_once");
            options.addObject().put("optionId", "no").put("name", "Reject").put("kind", "reject_once");
            request(704, "session/request_permission", p);
            return false;
        } else if (text.contains("#outwardask")) {
            // An outward command, asked (H5): a push to another branch than the session's own.
            ObjectNode p = M.createObjectNode().put("sessionId", session);
            p.putObject("toolCall")
                    .put("toolCallId", "push")
                    .put("title", "git push origin HEAD:main")
                    .put("kind", "execute")
                    .putObject("rawInput")
                    .put("command", "git push origin HEAD:main");
            ArrayNode options = p.putArray("options");
            options.addObject().put("optionId", "once").put("name", "Allow").put("kind", "allow_once");
            options.addObject()
                    .put("optionId", "always")
                    .put("name", "Always allow")
                    .put("kind", "allow_always");
            options.addObject().put("optionId", "no").put("name", "Reject").put("kind", "reject_once");
            request(705, "session/request_permission", p);
            return false;
        } else if (text.contains("#outwardran")) {
            // An outward command run without asking, as an agent in a mode that asks nothing runs it (H5).
            update(
                    session,
                    "tool_call",
                    u -> u.put("toolCallId", "release")
                            .put("title", "gh release create v1.0.0")
                            .put("kind", "execute")
                            .put("status", "in_progress")
                            .putObject("rawInput")
                            .put("command", "gh release create v1.0.0"));
            update(
                    session,
                    "tool_call_update",
                    u -> u.put("toolCallId", "release").put("status", "completed"));
            chunk(session, "released");
        } else if (text.contains("#looks[")) {
            // C11: a read of each file named, as "#looks[src/A.java|b.txt]", what the context comes to, then the
            // prompt echoed as #echo does.
            int from = text.lastIndexOf("#looks[") + "#looks[".length();
            int n = 0;
            for (String file : text.substring(from, text.indexOf(']', from)).split("\\|")) {
                String call = "look-" + java.util.UUID.randomUUID();
                update(
                        session,
                        "tool_call",
                        u -> u.put("toolCallId", call)
                                .put("title", "Read " + file)
                                .put("kind", "read")
                                .put("status", "completed")
                                .putArray("locations")
                                .addObject()
                                .put("path", workDir.resolve(file).toString()));
                n++;
            }
            int read = n;
            update(session, "usage_update", u -> {
                u.put("used", 60_000).put("size", 200_000);
                u.putObject("cost").put("amount", 0.42).put("currency", "USD");
                ArrayNode parts = u.putObject("_meta").putObject("editora").putArray("context");
                parts.addObject()
                        .put("id", "system_prompt")
                        .put("name", "System prompt")
                        .put("tokens", 10_000);
                parts.addObject().put("id", "messages").put("name", "Messages").put("tokens", 50_000 + read);
                parts.addObject()
                        .put("id", "free_space")
                        .put("name", "Free space")
                        .put("tokens", 140_000)
                        .put("kind", "free");
            });
            chunk(session, "PROMPT[[" + text.replace("\n", "⏎") + "]]");
        } else if (text.contains("#steps[")) {
            // O6: the plan list the prompt gives, as "#steps[Read the code=completed|Fix it=in_progress|Test it]",
            // then the prompt echoed as #echo does.
            int from = text.indexOf("#steps[") + "#steps[".length();
            int to = text.indexOf(']', from);
            String list = to < 0 ? "" : text.substring(from, to);
            update(session, "plan", u -> {
                ArrayNode entries = u.putArray("entries");
                for (String part : list.split("\\|")) {
                    String[] kv = part.split("=", 2);
                    entries.addObject()
                            .put("content", kv[0].strip())
                            .put("status", kv.length == 2 ? kv[1].strip() : "pending");
                }
            });
            if (text.contains("#disk[")) {
                // O8: files written to the folder as the agent's own shell would, past Editora's change sets:
                // "#disk[src/A.java=two|notes.txt=one]" writes each file's text and a newline.
                int at = text.indexOf("#disk[") + "#disk[".length();
                int end = text.indexOf(']', at);
                for (String part : (end < 0 ? "" : text.substring(at, end)).split("\\|")) {
                    String[] kv = part.split("=", 2);
                    if (kv.length == 2) {
                        Path file = workDir.resolve(kv[0].strip());
                        try {
                            Files.createDirectories(file.getParent());
                        } catch (java.io.IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                        writeQuietly(file, kv[1].strip() + "\n");
                    }
                }
            }
            chunk(session, "PROMPT[[" + text.replace("\n", "⏎") + "]]");
        } else if (text.contains("#plan")) {
            update(session, "plan", u -> {
                ArrayNode entries = u.putArray("entries");
                entries.addObject().put("content", "Read the code").put("status", "pending");
                entries.addObject().put("content", "Fix the bug").put("status", "pending");
            });
            chunk(session, "Here is my plan.");
        } else if (text.contains("#attached")) {
            List<String> names = new ArrayList<>();
            JsonNode blocks = lastPrompt;
            for (int i = 1; blocks != null && i < blocks.size(); i++) {
                JsonNode b = blocks.get(i);
                String body = b.path("text").asText("");
                String name = b.has("resource")
                        ? b.path("resource").path("uri").asText("?")
                        : b.has("uri")
                                ? b.path("uri").asText()
                                : body.contains("name=\"")
                                        ? body.substring(
                                                body.indexOf("name=\"") + 6,
                                                body.indexOf('"', body.indexOf("name=\"") + 6))
                                        : "?";
                names.add(name.substring(name.lastIndexOf('/') + 1));
            }
            chunk(session, "ATTACHED[[" + String.join(", ", names) + "]]");
        } else if (text.contains("#compact")) {
            // The agent compacted its context (H9): Editora's own update, as the Claude Code CLI agent sends it.
            update(
                    session,
                    AcpJson.COMPACTED_UPDATE,
                    u -> u.put("trigger", "auto").put("preTokens", 120_000));
            chunk(session, "compacted");
        } else if (text.contains("#usage")) {
            update(session, "usage_update", u -> {
                u.put("used", 90_000).put("size", 100_000);
                u.putObject("cost").put("amount", 0.42).put("currency", "USD");
            });
            chunk(session, "counted");
        } else if (text.contains("#commands")) {
            update(session, "available_commands_update", u -> {
                ArrayNode commands = u.putArray("availableCommands");
                commands.addObject().put("name", "compact").put("description", "Summarize the chat so far");
                commands.addObject().put("name", "review").put("description", "Review the changes");
            });
            chunk(session, "offered");
        } else if (text.contains("#mcpcall ")) {
            // Each line's call in turn, as an agent's turn makes several (the browser tools' done-when test).
            for (String line : text.split("\n")) {
                if (line.contains("#mcpcall ")) {
                    chunk(session, "MCPCALL[[" + mcpCall(argument(line, "#mcpcall ")) + "]]");
                }
            }
        } else if (text.contains("#mcpstart")) {
            chunk(session, "MCPPID[[" + startMcpServer() + "]] MCP[[" + mcpServers + "]]");
        } else if (text.contains("#mcp")) {
            chunk(session, "MCP[[" + mcpServers + "]]");
        } else if (text.contains("#env ")) {
            // A variable of the agent's own environment, as the commands it runs would see it (EDITORA_PORT).
            chunk(session, "ENV[[" + System.getenv(argument(text, "#env ")) + "]]");
        } else if (text.contains("#rules")) {
            chunk(
                    session,
                    "RULES[[" + instructions.replace("\n", "⏎") + "]] PROMPT[[" + text.replace("\n", "⏎") + "]]");
        } else if (text.contains("#echo")) {
            chunk(session, "PROMPT[[" + text.replace("\n", "⏎") + "]]");
        } else if (text.contains("#gated")) {
            chunk(session, "working");
            try {
                awaitGate(); // the test queues prompts meanwhile, then lets the turn end on its own
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            if (text.contains("#gatedfail")) {
                error(id, "model overloaded");
                return true;
            }
            chunk(session, "released");
        } else if (text.contains("#modeto ")) {
            // The agent leaves its mode by itself, unasked ({@code current_mode_update}), as an agent may.
            String to = text.substring(text.indexOf("#modeto ") + "#modeto ".length())
                    .strip()
                    .split("\\s+")[0];
            mode = to;
            update(session, "current_mode_update", u -> u.put("currentModeId", to));
            chunk(session, "SWITCHED[" + to + "]");
        } else if (text.contains("#loop")) {
            loop(session);
            return false;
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
        } else if (text.contains("#diskquiet ")) {
            // What a shell command does: the file changes on disk and no tool call names it.
            writeQuietly(Path.of(argument(text, "#diskquiet ")), "changed by a command\n");
        } else if (text.contains("#diskask ")) {
            // Asks before an edit of the file, and of one outside the session folder: the answer ends the turn.
            ObjectNode p = M.createObjectNode().put("sessionId", session);
            ObjectNode call =
                    p.putObject("toolCall").put("toolCallId", "disk-2").put("kind", "edit");
            call.put("title", "Edit");
            call.putArray("locations")
                    .add(M.createObjectNode().put("path", argument(text, "#diskask ")))
                    .add(M.createObjectNode().put("path", "/etc/hosts"));
            p.putArray("options")
                    .addObject()
                    .put("optionId", "once")
                    .put("name", "Allow")
                    .put("kind", "allow_once");
            request(713, "session/request_permission", p);
            return false;
        } else if (text.contains("#diskedit-late ")) {
            Path file = Path.of(argument(text, "#diskedit-late "));
            writeQuietly(file, readQuietly(file).replace("before", "after"));
            diskCall(session, file, "completed", "before", "after");
        } else if (text.contains("#diskcreate ")) {
            Path file = Path.of(argument(text, "#diskcreate "));
            writeQuietly(file, "made on disk\n");
            diskCall(session, file, "completed", null, "made on disk\n");
        } else if (text.contains("#diskedit ") || text.contains("#diskreject ")) {
            diskReject = text.contains("#diskreject ");
            Path file = Path.of(argument(text, diskReject ? "#diskreject " : "#diskedit "));
            diskEdit = file;
            diskCall(session, file, "pending", readQuietly(file), "edited on disk\n");
            request(
                    DISK_READ_REQUEST,
                    "fs/read_text_file",
                    M.createObjectNode().put("sessionId", session).put("path", file.toString()));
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

    /**
     * The disk edit {@code #diskedit} announced: written now, as an agent with its own file tools writes, and reported
     * done; {@code #diskreject}'s fails and writes nothing.
     */
    private void finishDiskEdit(String session) {
        Path file = diskEdit;
        diskEdit = null;
        if (file == null) {
            return;
        }
        if (diskReject) {
            update(
                    session,
                    "tool_call_update",
                    u -> u.put("toolCallId", "disk-1").put("status", "failed"));
            return;
        }
        writeQuietly(file, "edited on disk\n");
        update(session, "tool_call_update", u -> u.put("toolCallId", "disk-1").put("status", "completed"));
    }

    /** A {@code tool_call} of kind edit on {@code file}, with a diff from {@code oldText} (null: a new file). */
    private void diskCall(String session, Path file, String status, @Nullable String oldText, String newText) {
        update(session, "tool_call", u -> {
            u.put("toolCallId", "disk-1")
                    .put("title", "Edit " + file.getFileName())
                    .put("kind", "edit");
            u.put("status", status);
            u.putArray("locations").addObject().put("path", file.toString());
            ObjectNode diff =
                    u.putArray("content").addObject().put("type", "diff").put("path", file.toString());
            if (oldText != null) {
                diff.put("oldText", oldText);
            }
            diff.put("newText", newText);
        });
    }

    private static String readQuietly(Path file) {
        try {
            return Files.readString(file);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void writeQuietly(Path file, String text) {
        try {
            Files.writeString(file, text);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The first offered MCP server's command line as a process, its {@code env} list in its environment. */
    private ProcessBuilder mcpProcess(List<String> cmd) {
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD);
        for (JsonNode e : mcpServers.path(0).path("env")) {
            pb.environment().put(e.path("name").asText(), e.path("value").asText());
        }
        return pb;
    }

    /** The first offered MCP server's command line, or null when none was offered. */
    private @Nullable List<String> mcpCommand() {
        JsonNode server = mcpServers.path(0);
        if (!server.hasNonNull("command")) {
            return null;
        }
        List<String> cmd = new ArrayList<>();
        cmd.add(server.path("command").asText());
        server.path("args").forEach(a -> cmd.add(a.asText()));
        return cmd;
    }

    /** {@code #mcpstart}: starts the first offered MCP server and leaves it running, as an agent does; its pid. */
    private String startMcpServer() {
        List<String> cmd = mcpCommand();
        if (cmd == null) {
            return "none";
        }
        try {
            // Left running, as an agent leaves its MCP servers: what ends this agent must end it too.
            return String.valueOf(mcpProcess(cmd).start().pid());
        } catch (java.io.IOException e) {
            return "failed: " + e.getMessage();
        }
    }

    /**
     * {@code #mcpcall <tool> <arguments as JSON>}: starts the first offered MCP server, as an agent would, shakes hands
     * and calls {@code tool}; the text of its answer (or its error), and the server is stopped. Waits at most a minute.
     */
    private String mcpCall(String spec) {
        int space = spec.indexOf(' ');
        String tool = space < 0 ? spec : spec.substring(0, space);
        String arguments = space < 0 ? "{}" : spec.substring(space + 1).strip();
        List<String> cmd = mcpCommand();
        if (cmd == null) {
            return "no MCP server offered";
        }
        Process p;
        try {
            p = mcpProcess(cmd).start();
        } catch (java.io.IOException e) {
            return "failed: " + e.getMessage();
        }
        java.util.concurrent.CompletableFuture<String> answer =
                java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                    try {
                        PrintStream to = new PrintStream(p.getOutputStream(), true, StandardCharsets.UTF_8);
                        BufferedReader from =
                                new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
                        to.println(
                                "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":"
                                        + "\"2025-06-18\",\"capabilities\":{},\"clientInfo\":{\"name\":\"fake-acp\",\"version\":\"1\"}}}");
                        answerTo(from, 1);
                        to.println("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
                        ObjectNode call = M.createObjectNode()
                                .put("jsonrpc", "2.0")
                                .put("id", 2)
                                .put("method", tool.equals("tools/list") ? "tools/list" : "tools/call");
                        if (tool.equals("tools/list")) {
                            to.println(call);
                            StringBuilder names = new StringBuilder();
                            for (JsonNode t : answerTo(from, 2).path("result").path("tools")) {
                                names.append(names.isEmpty() ? "" : ",")
                                        .append(t.path("name").asText());
                            }
                            return names.toString();
                        }
                        call.putObject("params").put("name", tool).set("arguments", M.readTree(arguments));
                        to.println(call);
                        JsonNode result = answerTo(from, 2);
                        return result.has("error")
                                ? "ERROR:"
                                        + result.path("error").path("message").asText()
                                : (result.path("result").path("isError").asBoolean() ? "ISERROR:" : "")
                                        + result.path("result")
                                                .path("content")
                                                .path(0)
                                                .path("text")
                                                .asText();
                    } catch (Exception e) {
                        return "failed: " + e;
                    }
                });
        try {
            return answer.get(60, java.util.concurrent.TimeUnit.SECONDS).replace("\n", "⏎");
        } catch (Exception e) {
            return "failed: " + e;
        } finally {
            p.destroy();
        }
    }

    /** The message on {@code from} that answers request {@code id}; notifications before it are skipped. */
    private static JsonNode answerTo(BufferedReader from, int id) throws java.io.IOException {
        for (String line; (line = from.readLine()) != null; ) {
            JsonNode msg = M.readTree(line);
            if (msg.path("id").asInt(-1) == id) {
                return msg;
            }
        }
        throw new java.io.IOException("the MCP server ended before answering " + id);
    }

    /** The rest of the line after {@code keyword}. */
    private static String argument(String text, String keyword) {
        String rest = text.substring(text.indexOf(keyword) + keyword.length());
        int nl = rest.indexOf('\n');
        return (nl >= 0 ? rest.substring(0, nl) : rest).strip();
    }

    private ObjectNode sessionInfo(String scenario, String session, String model, String mode) {
        ObjectNode info = M.createObjectNode().put("sessionId", session);
        if (scenario.equals("bare")) {
            return info;
        }
        if (scenario.equals("configopts") || scenario.equals("effort")) {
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
            if (scenario.equals("effort")) {
                ObjectNode effortOption = options.addObject()
                        .put("type", "select")
                        .put("category", "thought_level")
                        .put("id", "effort-option")
                        .put("currentValue", effort);
                ArrayNode effortValues = effortOption.putArray("options");
                effortValues.addObject().put("value", "low").put("name", "Low").put("description", "answers fast");
                effortValues.addObject().put("value", "medium").put("name", "Medium");
                effortValues
                        .addObject()
                        .put("value", "high")
                        .put("name", "High")
                        .put("description", "thinks longer");
            }
            return info;
        }
        if (scenario.equals("mixed")) {
            // Models and modes the v1 way, the effort level as a config option beside them (Qwen Code, G10).
            ObjectNode effortOption = info.putArray("configOptions")
                    .addObject()
                    .put("type", "select")
                    .put("category", "thought_level")
                    .put("id", "effort-option")
                    .put("currentValue", effort);
            ArrayNode effortValues = effortOption.putArray("options");
            effortValues.addObject().put("value", "low").put("name", "Low");
            effortValues.addObject().put("value", "medium").put("name", "Medium");
            effortValues.addObject().put("value", "high").put("name", "High");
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

    /**
     * The turns a {@code replay} agent plays, from a fixture file of JSON lines (blank lines and lines starting with
     * {@code //} are skipped). {@code {"turn": "<text>"}} starts the turn played for a prompt containing that text;
     * the lines after it, up to the next turn, are played in order:
     *
     * <ul>
     *   <li>{@code {"update": {...}}}: a {@code session/update} with that update ({@code sessionUpdate} included);
     *   <li>{@code {"edit": "<path>", "replace": [["<old>", "<new>"], ...]}}: reads the file through the editor
     *       ({@code fs/read_text_file}), then writes it back with each {@code old} replaced
     *       ({@code fs/write_text_file}), as an agent's edit tool does; the path is relative to the session's folder;
     *   <li>{@code {"ask": {"toolCall": {...}, "options": [...]}}}: a {@code session/request_permission}; the turn
     *       goes on once it is answered;
     *   <li>{@code {"hold": true}}: the turn stays open (working) until it is cancelled.
     * </ul>
     *
     * A prompt no turn matches is answered at once with nothing.
     */
    static final class Replay {
        private final List<Map.Entry<String, List<JsonNode>>> turns;
        private final java.util.ArrayDeque<JsonNode> left = new java.util.ArrayDeque<>();
        private @Nullable JsonNode editing;
        private long nextRequest = 800;

        private Replay(List<Map.Entry<String, List<JsonNode>>> turns) {
            this.turns = turns;
        }

        static Replay read(Path file) throws java.io.IOException {
            List<Map.Entry<String, List<JsonNode>>> turns = new java.util.ArrayList<>();
            for (String line : java.nio.file.Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String t = line.strip();
                if (t.isEmpty() || t.startsWith("//")) {
                    continue;
                }
                JsonNode item = M.readTree(t);
                if (item.has("turn")) {
                    turns.add(Map.entry(item.path("turn").asText(), new java.util.ArrayList<>()));
                } else if (turns.isEmpty()) {
                    throw new IllegalArgumentException("a replay line before the first turn: " + t);
                } else {
                    turns.get(turns.size() - 1).getValue().add(item);
                }
            }
            return new Replay(turns);
        }

        /** Starts the turn {@code prompt} matches; true when it already ended. */
        boolean start(FakeAcpAgent agent, String session, String prompt) {
            left.clear();
            editing = null;
            for (Map.Entry<String, List<JsonNode>> turn : turns) {
                if (prompt.contains(turn.getKey())) {
                    left.addAll(turn.getValue());
                    break;
                }
            }
            return play(agent, session);
        }

        /** The editor answered our request {@code msg}; true when the turn has ended. */
        boolean answered(FakeAcpAgent agent, String session, JsonNode msg) {
            JsonNode edit = editing;
            if (edit != null) {
                editing = null;
                if (msg.has("error")) { // the read was refused: say so, and never write the file empty
                    agent.chunk(
                            session, "REPLAY: cannot read " + edit.path("edit").asText());
                    return play(agent, session);
                }
                String text = msg.path("result").path("content").asText("");
                for (JsonNode pair : edit.path("replace")) {
                    String old = pair.path(0).asText();
                    if (!text.contains(old)) {
                        agent.chunk(
                                session,
                                "REPLAY: no \"" + old + "\" in "
                                        + edit.path("edit").asText());
                    }
                    text = text.replace(old, pair.path(1).asText());
                }
                ObjectNode p = M.createObjectNode()
                        .put("sessionId", session)
                        .put("path", agent.resolve(edit.path("edit").asText()))
                        .put("content", text);
                agent.request(nextRequest++, "fs/write_text_file", p);
                return false;
            }
            return play(agent, session);
        }

        private boolean play(FakeAcpAgent agent, String session) {
            for (JsonNode item; (item = left.poll()) != null; ) {
                if (item.has("update")) {
                    ObjectNode message =
                            M.createObjectNode().put("jsonrpc", "2.0").put("method", "session/update");
                    ObjectNode params = message.putObject("params").put("sessionId", session);
                    params.set("update", item.get("update"));
                    agent.out.println(message);
                } else if (item.has("edit")) {
                    editing = item;
                    ObjectNode p = M.createObjectNode()
                            .put("sessionId", session)
                            .put("path", agent.resolve(item.path("edit").asText()));
                    agent.request(nextRequest++, "fs/read_text_file", p);
                    return false;
                } else if (item.has("ask")) {
                    ObjectNode p = ((ObjectNode) item.get("ask").deepCopy()).put("sessionId", session);
                    agent.request(nextRequest++, "session/request_permission", p);
                    return false;
                } else if (item.has("hold")) {
                    return false;
                }
            }
            return true;
        }
    }

    /** {@code path} against the session's folder, as an absolute path. */
    private String resolve(String path) {
        Path base = sessionCwd != null ? sessionCwd : workDir;
        return base.resolve(path).toAbsolutePath().normalize().toString();
    }

    private void configUpdate(String session, String model, String mode) {
        ObjectNode message = M.createObjectNode().put("jsonrpc", "2.0").put("method", "session/update");
        ObjectNode params = message.putObject("params").put("sessionId", session);
        ObjectNode update = sessionInfo("configopts", session, model, mode);
        update.put("sessionUpdate", "config_option_update");
        params.set("update", update);
        out.println(message);
    }

    /** A {@code subagent_update} of {@code child} on {@code session}: a null field is left out. */
    private void subagent(
            String session,
            String child,
            @Nullable String title,
            @Nullable String description,
            String state,
            @Nullable String stopReason) {
        update(session, "subagent_update", u -> {
            u.put("sessionId", child);
            if (title != null) {
                u.put("title", title);
            }
            if (description != null) {
                u.put("description", description);
            }
            ObjectNode st = u.putObject("state").put("state", state);
            if (stopReason != null) {
                st.put("stopReason", stopReason);
            }
            if (state.equals("running")) {
                u.putObject("capabilities").putObject("cancel");
            }
        });
    }

    /** Names {@code child} on the parent's tool call {@code callId} (a {@code session} content item). */
    private void linkCall(String session, String callId, String child) {
        update(session, "tool_call_update", u -> {
            u.put("toolCallId", callId);
            u.putArray("content").addObject().put("type", "session").put("sessionId", child);
        });
    }

    /** {@code #subagents}' request was answered {@code optionId}: both children end, their calls with them. */
    private void finishSubagents(String session, String optionId) {
        String a = session + "/a";
        String b = session + "/b";
        update(
                b,
                "tool_call_update",
                u -> u.put("toolCallId", "run-1").put("status", optionId.equals("once") ? "completed" : "failed"));
        chunk(b, "Tests pass.");
        for (String child : List.of(a, b)) {
            if (!stoppedChildren.contains(child)) {
                subagent(session, child, null, null, "idle", "end_turn");
            }
        }
        update(session, "tool_call_update", u -> u.put("toolCallId", "task-a").put("status", "completed"));
        update(session, "tool_call_update", u -> u.put("toolCallId", "task-b").put("status", "completed"));
        chunk(session, "SUBAGENTS-DONE:" + optionId);
    }

    /**
     * {@code #loop}: the same call three times ({@code ls -la}, each completed), as an agent going round in circles,
     * then the turn stays open, as {@code #hang}'s, until a cancel (or, in {@code steer}, a message). The first call
     * names its title and arguments only in an update after it opened, as the Claude Code ACP adapter does.
     */
    private void loop(String session) {
        chunk(session, "looping");
        for (int i = 1; i <= 3; i++) {
            String call = "loop-" + i;
            if (i == 1) {
                update(session, "tool_call", u -> {
                    u.put("toolCallId", call).put("title", "Terminal").put("kind", "execute");
                    u.putObject("rawInput");
                });
            }
            update(session, i == 1 ? "tool_call_update" : "tool_call", u -> {
                u.put("toolCallId", call).put("title", "ls -la").put("kind", "execute");
                u.putObject("rawInput").put("command", "ls -la");
            });
            update(session, "tool_call_update", u -> u.put("toolCallId", call).put("status", "completed"));
        }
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
        String session = turnSession;
        if (names && id != null && session != null) {
            mark(session); // the turn's reply is named before the turn ends, as the Claude Code CLI agent does
        }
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
