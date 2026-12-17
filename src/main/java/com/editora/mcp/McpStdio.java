package com.editora.mcp;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

import com.editora.config.ConfigManager;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * {@code editora mcp}: Editora's MCP server over standard input and output, for an agent that starts its MCP
 * servers as programs ({@code claude mcp add editora -- editora mcp}). It relays each JSON-RPC message, one per
 * line, to the running editor's loopback endpoint, reading the URL and token from {@code mcp-endpoint.json} in the
 * config folder for every message. The editor's port and token change whenever its server starts or gets a new
 * token; this command doesn't, so an agent set up once keeps working across restarts.
 *
 * <p>Both protocol eras pass through ({@link McpProtocol}); the relay adds the HTTP headers each one asks for and
 * writes an event-stream answer back as one line per message. Notifications outlive the editor: a modern
 * {@code subscriptions/listen} stays open here while Editora restarts (when it is back, the client hears that
 * things may have changed), and after a legacy {@code initialize} the relay holds the editor's GET stream, opening
 * it again and repeating the client's {@code resources/subscribe} calls when the editor comes back.
 *
 * <p>When no editor answers (not running, MCP off, or the token refused), {@code initialize},
 * {@code server/discover} and the lists are answered here from {@link McpToolCatalog}, so the agent still starts
 * and sees the tools, and each {@code tools/call} returns a tool error that says what the user has to do. No
 * window, no JavaFX, no single-instance hand-off; nothing but JSON-RPC is written to standard output.
 */
public final class McpStdio {

    /** The subcommand's name: {@code editora mcp …}. */
    public static final String COMMAND = "mcp";

    static final int OK = 0;
    static final int USAGE = 2;

    static final String ENDPOINT_FILE = "mcp-endpoint.json";

    /** A tool call may wait on the editor (a save, a search across the project); the editor bounds its own work. */
    private static final Duration REQUEST_TIMEOUT = Duration.ofMinutes(5);

    /**
     * How long a legacy {@code tasks/result} may take: it waits for the task's end, and a proposal made as a task waits
     * up to {@link McpBridge#TASK_PROPOSAL_WAIT_MILLIS} for the user.
     */
    static final Duration TASK_RESULT_TIMEOUT =
            Duration.ofMillis(McpBridge.TASK_PROPOSAL_WAIT_MILLIS).plusMinutes(5);

    /** How long the relay waits for the editor's answer to {@code method}. Pure. */
    static Duration timeout(String method) {
        return method.equals("tasks/result") ? TASK_RESULT_TIMEOUT : REQUEST_TIMEOUT;
    }

    /**
     * {@link #timeout(String)} for a request with {@code params}: {@code start_session} waits for the user's answer on
     * its start card, as long as a task's proposal may (docs/ade-side-sessions.md, S3). Pure.
     */
    static Duration timeout(String method, @Nullable JsonNode params) {
        return timeout(method, params, false);
    }

    /**
     * {@link #timeout(String, JsonNode)} for a relay that holds an ADE chat's token ({@code chat}): its {@code
     * propose_edit}, and its {@code edit_buffer} while every agent edit needs approval, wait for the user's answer on a
     * card in the chat's transcript as long as the start card may (2026-12-13); so do its planned changes ({@code
     * rename_symbol}, {@code apply_code_action}, {@code format_buffer}: {@link McpTasks#TOOLS}). Pure.
     */
    static Duration timeout(String method, @Nullable JsonNode params, boolean chat) {
        if (method.equals("tools/call") && params != null) {
            String tool = params.path("name").asText("");
            if (tool.equals("start_session") || (chat && McpTasks.TOOLS.contains(tool))) {
                return TASK_RESULT_TIMEOUT;
            }
        }
        return timeout(method);
    }

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);

    /** How long the relay waits before looking for the editor again, to reopen a notification stream. */
    static final long RECONNECT_MILLIS = 2_000;

    /**
     * After the editor refused the token: how many times the relay reads {@code mcp-endpoint.json} again when it
     * still names that token or cannot be read (New Token rewriting it), waiting {@link #REFUSED_RETRY_MILLIS},
     * then twice as long each time: under a second in all (MCP review 2026-11-29, finding 32).
     */
    static final int REFUSED_RETRIES = 4;

    static final long REFUSED_RETRY_MILLIS = 50;

    /** The most posts one message makes when each token the file names is refused in turn. */
    private static final int MAX_POSTS = 3;

    /** When standard input ends: how long queued messages and the cancels of calls in flight may take. */
    private static final Duration EXIT_WAIT = Duration.ofSeconds(2);

    /** The requests kept in the order they came, with the notifications: what one does, the next may undo. */
    private static final Set<String> ORDERED = Set.of("resources/subscribe", "resources/unsubscribe");

    /** The environment variable that, set to {@code 1} or {@code true}, does what {@code --dev} does. */
    static final String DEV_ENV = "EDITORA_DEV";

    /** The environment variable naming the config folder, as Editora reads it. */
    static final String CONFIG_DIR_ENV = "EDITORA_CONFIG_DIR";

    /** Where the editor listens, as {@code mcp-endpoint.json} says. */
    record Endpoint(URI url, String token) {}

    /** One HTTP answer: its status, its content type and its body, read as it arrives (an event stream may last). */
    record Reply(int status, String contentType, InputStream body) {

        /** A whole JSON answer (or none, for an empty {@code body}). */
        static Reply json(int status, byte[] body) {
            return new Reply(status, "application/json", new ByteArrayInputStream(body));
        }

        boolean eventStream() {
            return contentType.startsWith("text/event-stream");
        }
    }

    /** Talks to the editor. A seam for tests; {@link #httpTransport} in use. */
    interface Transport {
        /** One JSON-RPC message, with the protocol headers it needs. */
        Reply post(Endpoint endpoint, byte[] body, Map<String, String> headers)
                throws IOException, InterruptedException;

        /** As {@link #post(Endpoint, byte[], Map)}, waiting up to {@code timeout} for the answer. */
        default Reply post(Endpoint endpoint, byte[] body, Map<String, String> headers, Duration timeout)
                throws IOException, InterruptedException {
            return post(endpoint, body, headers);
        }

        /**
         * As {@link #post(Endpoint, byte[], Map, Duration)}, running {@code sent} once the request has left for the
         * editor (here, once it is answered), so a cancel the client sends next can follow it there, not overtake it.
         */
        default Reply post(Endpoint endpoint, byte[] body, Map<String, String> headers, Duration timeout, Runnable sent)
                throws IOException, InterruptedException {
            try {
                return post(endpoint, body, headers, timeout);
            } finally {
                sent.run();
            }
        }

        /** A legacy client's GET event stream. */
        default Reply get(Endpoint endpoint, Map<String, String> headers) throws IOException, InterruptedException {
            throw new IOException("no event stream");
        }
    }

    /** Why the editor could not answer. */
    enum Unavailable {
        /** No endpoint file, an unusable one, or nothing listening at its address. */
        NOT_RUNNING,
        /** Something listens, but refused the token in the endpoint file. */
        REFUSED
    }

    /** One modern subscription the relay keeps open across editor restarts. */
    private static final class Listen {
        final JsonNode id;
        final McpProtocol.Filters filters;
        /** The thread that holds the subscription, once it has started. */
        volatile @Nullable Thread thread;

        volatile boolean cancelled;
        volatile @Nullable InputStream stream;

        Listen(JsonNode id, McpProtocol.Filters filters) {
            this.id = id;
            this.filters = filters;
        }

        void cancel() {
            cancelled = true;
            closeQuietly(stream); // the holder checks cancelled after setting stream, so one of the two closes it
            Thread t = thread;
            if (t != null) {
                LockSupport.unpark(t);
            }
        }
    }

    /**
     * A request relayed on a thread of its own (a tool call may take minutes), which a {@code notifications/cancelled}
     * from the client must not overtake: one that arrives before the call has gone to the editor stops it here, and
     * one that arrives after waits until it has been sent, so the editor knows the call it names (MCP review
     * 2026-11-29, finding 33).
     */
    private static final class Call {
        final JsonNode id;
        private final CountDownLatch sent = new CountDownLatch(1);
        private boolean posting;
        private boolean cancelled;

        Call(JsonNode id) {
            this.id = id;
        }

        /** Before each post: false once the client has cancelled the call. */
        synchronized boolean beginPost() {
            if (!cancelled) {
                posting = true;
            }
            return !cancelled;
        }

        /** The client cancels it: true when it has gone (or is going) to the editor, so the cancel must follow. */
        synchronized boolean cancel() {
            cancelled = true;
            return posting;
        }

        synchronized boolean cancelled() {
            return cancelled;
        }

        void sent() {
            sent.countDown();
        }

        /** Waits until the call has been sent, or has ended. */
        void awaitSent() throws InterruptedException {
            sent.await();
        }
    }

    private final Path configDir;
    private final Transport transport;
    private final ObjectMapper mapper = new ObjectMapper();
    private final PrintStream err;
    private final Object outLock = new Object();
    private @Nullable Unavailable lastState;
    private boolean everReported;
    /** {@link #RECONNECT_MILLIS}; shorter in tests. */
    volatile long reconnectMillis = RECONNECT_MILLIS;
    /** Standard input has ended: the streams close and nothing reconnects. */
    private volatile boolean closed;
    /** The revision a legacy {@code initialize} agreed on, sent as {@code MCP-Protocol-Version} from then on. */
    private volatile @Nullable String legacyVersion;
    /**
     * This relay's {@code Mcp-Session-Id}, sent on every legacy request and on the legacy stream: one relay is one
     * client, so its subscriptions and its early cancels are its own, not shared with every client that sends none
     * (MCP review 2026-11-29, findings 14 and 33). The editor accepts any id, so the same one survives its restart.
     */
    final String sessionId = "editora-mcp-" + UUID.randomUUID();
    /** The open modern subscriptions, by request id (as JSON text). */
    private final Map<String, Listen> listens = new ConcurrentHashMap<>();
    /** What a legacy client subscribed to, repeated to an editor that comes back. */
    private final Set<String> legacySubscriptions = ConcurrentHashMap.newKeySet();
    /** The requests relayed on threads of their own, by request id (as JSON text), until they end. */
    private final Map<String, Call> calls = new ConcurrentHashMap<>();
    /** The legacy GET stream's thread, once started, and the stream it reads. */
    private volatile @Nullable Thread legacyThread;

    private volatile @Nullable InputStream legacyStream;
    private final AtomicLong relayIds = new AtomicLong();
    /** How long the relay waits first before reading a refused token's endpoint file again; doubled each time. */
    volatile long refusedRetryMillis = REFUSED_RETRY_MILLIS;
    /** How the relay waits between those reads; a seam for tests, which do not sleep. */
    volatile LongConsumer refusedPause = millis -> LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(millis));

    /**
     * The folder this relay's client works in ({@code --root}), sent as {@link McpServer#ROOT_HEADER} on each request,
     * so the calls that name no file answer about it; null sends none (the server's own window answers).
     */
    private final @Nullable String root;

    /**
     * The ADE chat token this relay was started with ({@link McpChats#TOKEN_ENV}), sent as {@link
     * McpChats#TOKEN_HEADER} on each request: the server then offers the chat's side-session tools. Null sends none.
     * From the environment, never the command line, where any local user could read it.
     */
    private volatile @Nullable String chatToken;

    McpStdio(Path configDir, Transport transport, PrintStream err) {
        this(configDir, transport, err, null);
    }

    McpStdio(Path configDir, Transport transport, PrintStream err, @Nullable String root) {
        this.configDir = configDir;
        this.transport = transport;
        this.err = err;
        this.root = root;
    }

    /** Runs the command for {@code args} (the arguments after {@code mcp}) and returns the exit status. */
    public static int main(List<String> args) {
        Options o;
        try {
            o = parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("editora mcp: " + e.getMessage());
            System.err.println(usage());
            return USAGE;
        }
        if (o.help()) {
            System.err.println(usage());
            return OK;
        }
        McpStdio relay = new McpStdio(configDir(o, System.getenv()), httpTransport(), System.err, o.root());
        relay.chatToken(System.getenv(McpChats.TOKEN_ENV));
        relay.run(System.in, System.out);
        return OK;
    }

    /**
     * The config folder {@code editora mcp} and {@code editora hook} reach: {@code --config-dir}, else {@code --dev}
     * or {@value #DEV_ENV} set to {@code 1} or {@code true} ({@code ~/.editora-dev}), else {@value #CONFIG_DIR_ENV},
     * else {@code ~/.editora}: the editor's own precedence, with the variable standing in for the flag. The variables
     * let an integration that cannot add arguments (Claude Code's {@code .mcp.json} and hooks, which pass the
     * agent's environment on) reach a development or custom-config instance (MCP review 2026-11-29, finding 34).
     */
    static Path configDir(Options o, Map<String, String> env) {
        boolean dev = o.dev() || isTrue(env.get(DEV_ENV));
        String dir = o.configDir();
        if (dir == null && !dev) {
            String named = env.get(CONFIG_DIR_ENV);
            dir = named == null || named.isBlank() ? null : named;
        }
        return ConfigManager.configDirFor(dir, dev);
    }

    private static boolean isTrue(@Nullable String v) {
        return v != null && (v.trim().equals("1") || v.trim().equalsIgnoreCase("true"));
    }

    /** The parsed command line; {@code root} is {@code --root}'s absolute folder, or null. */
    record Options(
            @Nullable String configDir,
            boolean dev,
            boolean help,
            @Nullable String root) {
        Options(@Nullable String configDir, boolean dev, boolean help) {
            this(configDir, dev, help, null);
        }
    }

    static Options parse(List<String> args) {
        String configDir = null;
        String root = null;
        boolean dev = false;
        boolean help = false;
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if ("--help".equals(a) || "-h".equals(a)) {
                help = true;
            } else if ("--dev".equals(a)) {
                dev = true;
            } else if (a.startsWith("--config-dir=")) {
                configDir = nonBlank(a.substring("--config-dir=".length()));
            } else if ("--config-dir".equals(a)) {
                if (i + 1 >= args.size()) {
                    throw new IllegalArgumentException("--config-dir needs a folder");
                }
                configDir = nonBlank(args.get(++i));
            } else if (a.startsWith("--root=")) {
                root = absolute(a.substring("--root=".length()));
            } else if ("--root".equals(a)) {
                if (i + 1 >= args.size()) {
                    throw new IllegalArgumentException("--root needs a folder");
                }
                root = absolute(args.get(++i));
            } else {
                throw new IllegalArgumentException("unknown argument: " + a);
            }
        }
        return new Options(configDir, dev, help, root);
    }

    /** {@code --root}'s folder, which must be absolute: the editor resolves no path against its own directory. */
    private static String absolute(String v) {
        if (v.isBlank()) {
            throw new IllegalArgumentException("--root needs a folder");
        }
        String dir = v.strip();
        boolean absolute;
        try {
            absolute = Path.of(dir).isAbsolute();
        } catch (RuntimeException e) {
            absolute = false;
        }
        if (!absolute) {
            throw new IllegalArgumentException("--root needs an absolute folder: " + dir);
        }
        return dir;
    }

    private static String nonBlank(String v) {
        if (v.isBlank()) {
            throw new IllegalArgumentException("--config-dir needs a folder");
        }
        return v.trim();
    }

    static String usage() {
        return """
                Usage: editora mcp [--config-dir DIR] [--dev] [--root DIR]

                Serves Editora's MCP tools over standard input and output, relaying to the running
                editor. Turn the server on in Editora (Settings > MCP Server), then add it to an agent
                once, for example:

                  claude mcp add --scope user editora -- editora mcp

                  --config-dir DIR  the config folder of the Editora to reach (as given to Editora)
                  --dev             the development instance's config folder
                  --root DIR        the folder the agent works in (absolute): the tools that
                                    name no file answer about it
                  -h, --help        show this help

                Without them, EDITORA_DEV=1 does what --dev does, and EDITORA_CONFIG_DIR names the
                config folder, as it does for Editora.""";
    }

    // --- the relay --------------------------------------------------------------------------------

    /**
     * Reads messages from {@code in} until it ends, answering on {@code out}. The notifications and the
     * (un)subscriptions are handled one after another in the order they came; every other request on a thread of its
     * own, so a slow tool call does not hold up a ping or a second call. When {@code in} ends the client is gone: the
     * messages already queued get a moment, the calls in flight are cancelled in the editor and stopped here, and the
     * relay returns within seconds (MCP review 2026-11-29, findings 31 and 33).
     */
    void run(InputStream in, OutputStream out) {
        Consumer<ObjectNode> emit = answer -> {
            if (!closed) {
                write(out, answer);
            }
        };
        ExecutorService ordered = Executors.newSingleThreadExecutor(
                Thread.ofVirtual().name("editora-mcp-ordered").factory());
        ExecutorService concurrent = Executors.newVirtualThreadPerTaskExecutor();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    dispatch(line, emit, ordered, concurrent);
                }
            }
        } catch (IOException e) {
            err.println("editora mcp: standard input failed: " + e.getMessage());
        } finally {
            close();
            try {
                ordered.shutdown();
                if (!ordered.awaitTermination(EXIT_WAIT.toMillis(), TimeUnit.MILLISECONDS)) {
                    ordered.shutdownNow();
                }
                cancelCallsInFlight();
                concurrent.shutdownNow(); // interrupted, a call's HTTP request is given up
                concurrent.awaitTermination(EXIT_WAIT.toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Sends one line from the client where it is handled: in order, or on a thread of its own. */
    private void dispatch(String line, Consumer<ObjectNode> emit, Executor ordered, Executor concurrent) {
        JsonNode parsed;
        try {
            parsed = mapper.readTree(line);
        } catch (IOException e) {
            parsed = null;
        }
        if (parsed == null || !parsed.isObject()) {
            ordered.execute(() -> handle(line, emit)); // answered with its error, in turn
            return;
        }
        JsonNode msg = parsed;
        JsonNode id = msg.get("id");
        String method = msg.hasNonNull("method") ? msg.get("method").asText() : "";
        JsonNode params = msg.get("params");
        if (id == null && method.equals("notifications/cancelled")) {
            ordered.execute(() -> cancel(msg, line, emit));
        } else if (id == null || method.isEmpty() || ORDERED.contains(method)) {
            ordered.execute(() -> handle(msg, line, emit, null));
        } else if (McpProtocol.modernVersion(params) != null && method.equals("subscriptions/listen")) {
            Listen l = register(id, McpProtocol.Filters.of(params)); // here, so a cancel read next finds it
            concurrent.execute(() -> listen(l, msg, emit));
        } else {
            Call call = new Call(id);
            calls.put(id.toString(), call); // here, so a cancel read next finds it
            concurrent.execute(() -> {
                try {
                    handle(msg, line, emit, call);
                } finally {
                    call.sent();
                    calls.remove(id.toString(), call);
                }
            });
        }
    }

    /** The client's {@code notifications/cancelled}, in turn: it never reaches the editor before the call it names. */
    private void cancel(JsonNode msg, String line, Consumer<ObjectNode> emit) {
        JsonNode params = msg.get("params");
        Call call = params == null ? null : calls.get(params.path("requestId").toString());
        if (call != null) {
            if (!call.cancel()) {
                return; // not sent yet: it stops here, and the editor never hears of it
            }
            try {
                call.awaitSent();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        handle(msg, line, emit, null);
    }

    /** Standard input has ended: each call the editor has is cancelled there, so it stops waiting on the user. */
    private void cancelCallsInFlight() throws InterruptedException {
        List<Call> sentCalls = new ArrayList<>();
        for (Call c : calls.values()) {
            if (c.cancel()) {
                sentCalls.add(c);
            }
        }
        Endpoint endpoint = sentCalls.isEmpty() ? null : readEndpoint(configDir, mapper);
        if (endpoint == null) {
            return;
        }
        for (Call c : sentCalls) {
            ObjectNode n = mapper.createObjectNode();
            n.put("jsonrpc", "2.0");
            n.put("method", "notifications/cancelled");
            ObjectNode p = n.putObject("params");
            p.set("requestId", c.id);
            p.put("reason", "The client closed standard input.");
            try {
                closeQuietly(transport
                        .post(
                                endpoint,
                                n.toString().getBytes(StandardCharsets.UTF_8),
                                headers("notifications/cancelled", p, null),
                                EXIT_WAIT)
                        .body());
            } catch (IOException e) {
                return; // the editor is gone too
            }
        }
    }

    /**
     * How many modern subscriptions are still open here. For tests: a cancel the client sent is read on the relay's
     * own thread, so it has taken effect once its subscription is gone from this count, and not before.
     */
    int listenCountForTest() {
        return listens.size();
    }

    /** TEST SEAM — the legacy GET stream's thread, once started. */
    @Nullable
    Thread legacyThreadForTest() {
        return legacyThread;
    }

    /** Ends the subscriptions and the legacy stream: the client is gone. */
    void close() {
        closed = true;
        listens.values().forEach(Listen::cancel);
        closeQuietly(legacyStream); // its thread checks closed after setting it, so one of the two closes it
        Thread t = legacyThread;
        if (t != null) {
            t.interrupt(); // a GET still waiting for the editor's answer is given up, not left parked (finding 31)
        }
    }

    /** The answer to one line, or {@code null} when it needs none (a notification). For tests. */
    @Nullable
    ObjectNode handle(String line) {
        List<ObjectNode> answers = new ArrayList<>();
        handle(line, answers::add);
        return answers.isEmpty() ? null : answers.get(answers.size() - 1);
    }

    /** Handles one line, sending what it answers to {@code emit} (several messages for an event stream). */
    void handle(String line, Consumer<ObjectNode> emit) {
        JsonNode msg;
        try {
            msg = mapper.readTree(line);
        } catch (IOException e) {
            emit.accept(JsonRpc.error(mapper, mapper.nullNode(), JsonRpc.PARSE_ERROR, "Parse error"));
            return;
        }
        if (msg == null || !msg.isObject()) {
            String why = msg != null && msg.isArray() ? "Batch requests are not supported" : "Invalid request";
            emit.accept(JsonRpc.error(mapper, mapper.nullNode(), JsonRpc.INVALID_REQUEST, why));
            return;
        }
        handle(msg, line, emit, null);
    }

    /**
     * Handles one message (an object), relayed as {@code line}. {@code call}, for a request on a thread of its own,
     * is what a cancel from the client stops: then nothing more is sent, and nothing answered.
     */
    private void handle(JsonNode msg, String line, Consumer<ObjectNode> emit, @Nullable Call call) {
        JsonNode id = msg.get("id");
        String method = msg.hasNonNull("method") ? msg.get("method").asText() : "";
        if (method.isEmpty()) {
            return; // a response to a request of ours; this server never asks the client anything
        }
        JsonNode params = msg.get("params");
        String modern = McpProtocol.modernVersion(params);
        if (method.equals("notifications/cancelled") && params != null) {
            Listen l = listens.remove(params.path("requestId").toString());
            if (l != null) {
                l.cancel(); // on stdio this ends a subscription; over HTTP, closing its stream does
                return;
            }
        }
        if (modern != null && id != null && method.equals("subscriptions/listen")) {
            listen(register(id, McpProtocol.Filters.of(params)), msg, emit);
            return;
        }
        if (modern == null && method.equals("resources/subscribe") && params != null && params.hasNonNull("uri")) {
            legacySubscriptions.add(params.get("uri").asText());
        } else if (modern == null && method.equals("resources/unsubscribe") && params != null) {
            legacySubscriptions.remove(params.path("uri").asText());
        }
        byte[] body = line.getBytes(StandardCharsets.UTF_8);
        Map<String, String> headers = headers(method, params, modern);
        Unavailable why = Unavailable.NOT_RUNNING;
        String refused = null; // the token the editor refused last
        int waits = 0;
        int posts = 0;
        while (true) {
            Endpoint endpoint = readEndpoint(configDir, mapper);
            if (endpoint == null || endpoint.token().equals(refused)) {
                // After a refusal the editor may still be writing its new token to the file: read it again soon.
                if (refused != null
                        && waits < REFUSED_RETRIES
                        && !Thread.currentThread().isInterrupted()) {
                    refusedPause.accept(refusedRetryMillis << waits);
                    waits++;
                    continue;
                }
                why = endpoint == null ? Unavailable.NOT_RUNNING : Unavailable.REFUSED;
                break;
            }
            if (call != null && !call.beginPost()) {
                return; // cancelled by the client before it was sent: not sent, not answered
            }
            Reply reply;
            try {
                posts++;
                reply = transport.post(
                        endpoint,
                        body,
                        headers,
                        timeout(method, params, chatToken != null),
                        call == null ? () -> {} : call::sent);
            } catch (IOException e) {
                why = Unavailable.NOT_RUNNING;
                break;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                why = Unavailable.NOT_RUNNING;
                break;
            }
            if (reply.status() == 401) {
                // The token may have been replaced between reading the file and the call: read the file again.
                closeQuietly(reply.body());
                why = Unavailable.REFUSED;
                refused = endpoint.token();
                if (posts >= MAX_POSTS) {
                    break;
                }
                continue;
            }
            if (reply.status() / 100 != 2 && reply.status() != 400 && reply.status() != 404) {
                // 400 and 404 carry the editor's JSON-RPC error (a revision or header refused, an unknown method)
                closeQuietly(reply.body());
                why = Unavailable.NOT_RUNNING;
                break;
            }
            report(null);
            relayAnswer(reply, id, emit);
            if (method.equals("initialize") && modern == null) {
                startLegacyStream(emit);
            }
            return;
        }
        if (call != null && call.cancelled()) {
            return; // the client gave up on it: no answer
        }
        report(why);
        if (method.equals("initialize") && modern == null) {
            legacyVersion = McpProtocol.negotiateLegacy(
                    params == null ? null : params.path("protocolVersion").asText(null));
            startLegacyStream(emit); // so notifications flow once the editor is there
        }
        if (id != null) {
            emit.accept(unavailableAnswer(id, method, params, modern != null, why));
        }
    }

    /** The protocol headers a message needs: the modern revision's, or the legacy one agreed on. */
    Map<String, String> headers(String method, @Nullable JsonNode params, @Nullable String modern) {
        Map<String, String> h = new LinkedHashMap<>();
        if (modern != null) {
            h.put("MCP-Protocol-Version", modern);
            h.put("Mcp-Method", headerValue(method));
            String name = McpProtocol.nameOf(method, params);
            if (name != null) {
                h.put("Mcp-Name", headerValue(name));
            }
        } else {
            if (legacyVersion != null && !method.equals("initialize")) {
                h.put("MCP-Protocol-Version", legacyVersion);
            }
            h.put("Mcp-Session-Id", sessionId);
        }
        String folder = root;
        if (folder != null) {
            h.put(McpServer.ROOT_HEADER, headerValue(folder));
        }
        String token = chatToken;
        if (token != null) {
            h.put(McpChats.TOKEN_HEADER, token);
        }
        return h;
    }

    /**
     * The ADE chat token to send ({@link McpChats#TOKEN_ENV}'s value); a blank or malformed one is none, so nothing
     * that is not a token reaches a header.
     */
    void chatToken(@Nullable String token) {
        String t = token == null ? "" : token.strip();
        chatToken = t.matches("[A-Za-z0-9_-]{16,128}") ? t : null;
    }

    /** {@code value} as a header: as it is when plain visible ASCII, else {@code =?base64?…?=}. */
    static String headerValue(String value) {
        boolean plain = !value.isEmpty()
                && value.chars().allMatch(c -> c >= 0x20 && c <= 0x7e)
                && value.charAt(0) != ' '
                && value.charAt(value.length() - 1) != ' ';
        return plain
                ? value
                : "=?base64?" + Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8)) + "?=";
    }

    /** Writes the editor's answer: one JSON message, or each message of an event stream as it comes. */
    private void relayAnswer(Reply reply, @Nullable JsonNode id, Consumer<ObjectNode> emit) {
        if (reply.eventStream()) {
            pumpEvents(reply.body(), emit::accept);
            return;
        }
        byte[] bytes;
        try (InputStream in = reply.body()) {
            bytes = in.readAllBytes();
        } catch (IOException e) {
            bytes = new byte[0];
        }
        if (id == null || bytes.length == 0) {
            return;
        }
        try {
            JsonNode answer = mapper.readTree(bytes);
            if (answer instanceof ObjectNode o) {
                if (o.path("result").has("protocolVersion")) {
                    legacyVersion = o.get("result").get("protocolVersion").asText(); // initialize agreed on it
                }
                emit.accept(o);
                return;
            }
        } catch (IOException e) {
            // fall through: an answer we cannot read
        }
        emit.accept(JsonRpc.error(mapper, id, JsonRpc.INTERNAL_ERROR, "Editora sent an answer that is not JSON-RPC"));
    }

    /** Reads an event stream until it ends, handing each event's JSON message to {@code each}. */
    private void pumpEvents(InputStream in, Consumer<ObjectNode> each) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder data = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty()) {
                    if (!data.isEmpty()) {
                        try {
                            if (mapper.readTree(data.toString()) instanceof ObjectNode o) {
                                each.accept(o);
                            }
                        } catch (IOException e) {
                            // not JSON: not a message
                        }
                        data.setLength(0);
                    }
                } else if (line.startsWith("data:")) {
                    if (!data.isEmpty()) {
                        data.append('\n');
                    }
                    data.append(line.startsWith("data: ") ? line.substring(6) : line.substring(5));
                }
                // ':' comments (keep-alives), event:, id: and retry: lines carry no message
            }
        } catch (IOException e) {
            // the stream broke: the editor stopped, or the subscription was cancelled
        }
    }

    /**
     * A modern subscription, kept open here until the client cancels it or goes: the editor's stream while it runs,
     * this relay's own acknowledgement while it doesn't, and when the editor comes back (a new stream, perhaps a
     * new port), notice that what was watched may have changed. Blocks the calling (virtual) thread.
     */
    private void listen(Listen l, JsonNode msg, Consumer<ObjectNode> client) {
        l.thread = Thread.currentThread();
        JsonNode id = l.id;
        McpProtocol.Filters filters = l.filters;
        // Once cancelled, nothing more of this subscription reaches the client. Closing the stream does not stop a
        // read that already has events in hand (on Windows a closed socket's buffered events still come through).
        Consumer<ObjectNode> emit = event -> {
            if (!l.cancelled) {
                client.accept(event);
            }
        };
        byte[] body = msg.toString().getBytes(StandardCharsets.UTF_8);
        Map<String, String> headers = headers("subscriptions/listen", msg.get("params"), McpProtocol.MODERN);
        boolean[] acked = {false};
        try {
            while (!l.cancelled && !closed) {
                Endpoint endpoint = readEndpoint(configDir, mapper);
                Reply reply = null;
                if (endpoint != null) {
                    try {
                        reply = transport.post(endpoint, body, headers);
                    } catch (IOException e) {
                        reply = null;
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                if (reply != null && reply.status() == 200 && reply.eventStream()) {
                    report(null);
                    l.stream = reply.body();
                    if (l.cancelled || closed) {
                        // Cancelled while the stream was opening: the cancel found none to close (finding 31).
                        closeQuietly(reply.body());
                        break;
                    }
                    boolean again = acked[0];
                    pumpEvents(reply.body(), event -> {
                        if (event.path("method").asText().equals("notifications/subscriptions/acknowledged")) {
                            if (!acked[0]) {
                                acked[0] = true;
                                emit.accept(event);
                            }
                            if (again) {
                                changedSince(l, emit); // the editor was away: what was watched may differ
                            }
                        } else if (!event.has("id")) {
                            emit.accept(event); // the final response means the editor stopped: wait for the next
                        }
                    });
                    l.stream = null;
                } else {
                    if (reply != null) {
                        if (reply.status() == 400) {
                            relayAnswer(reply, id, emit); // the editor refused this subscription itself
                            return;
                        }
                        closeQuietly(reply.body());
                    }
                    report(reply == null ? Unavailable.NOT_RUNNING : Unavailable.REFUSED);
                    if (!acked[0]) {
                        acked[0] = true;
                        ObjectNode p = mapper.createObjectNode();
                        p.set("notifications", filters.agreed(mapper));
                        emit.accept(
                                McpProtocol.notification(mapper, "notifications/subscriptions/acknowledged", p, id));
                    }
                }
                if (!l.cancelled && !closed) {
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(reconnectMillis));
                }
            }
        } finally {
            listens.remove(id.toString(), l);
        }
    }

    /** A modern subscription, registered before its thread starts so that a cancel read next finds it. */
    private Listen register(JsonNode id, McpProtocol.Filters filters) {
        Listen l = new Listen(id, filters);
        listens.put(id.toString(), l);
        return l;
    }

    /** After the editor was away: the lists and every watched resource may have changed. */
    private void changedSince(Listen l, Consumer<ObjectNode> emit) {
        if (l.filters.toolsListChanged()) {
            emit.accept(McpProtocol.notification(mapper, "notifications/tools/list_changed", null, l.id));
        }
        if (l.filters.resourcesListChanged()) {
            emit.accept(McpProtocol.notification(mapper, "notifications/resources/list_changed", null, l.id));
        }
        for (String uri : l.filters.resourceSubscriptions()) {
            ObjectNode p = mapper.createObjectNode().put("uri", uri);
            emit.accept(McpProtocol.notification(mapper, "notifications/resources/updated", p, l.id));
        }
    }

    /**
     * A legacy client's notifications: the editor's GET stream, held from the first {@code initialize} until the
     * client goes, and opened again when the editor comes back — with the client's subscriptions repeated, since the
     * new server has none of them, and notice that the list and the subscribed resources may have changed.
     */
    private synchronized void startLegacyStream(Consumer<ObjectNode> emit) {
        if (legacyThread != null || closed) {
            return;
        }
        // Set before it starts: started first, its GET could be under way before the field was, and a close() in
        // between would find no thread to interrupt, leaving the GET parked for good.
        Thread stream = Thread.ofVirtual().name("editora-mcp-legacy-stream").unstarted(() -> {
            boolean away = false;
            while (!closed) {
                Endpoint endpoint = readEndpoint(configDir, mapper);
                Reply reply = null;
                if (endpoint != null) {
                    Map<String, String> h = new LinkedHashMap<>();
                    String v = legacyVersion;
                    if (v != null) {
                        h.put("MCP-Protocol-Version", v);
                    }
                    h.put("Mcp-Session-Id", sessionId);
                    try {
                        reply = transport.get(endpoint, h);
                    } catch (IOException e) {
                        reply = null;
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                if (reply != null && reply.status() == 200 && reply.eventStream()) {
                    if (away && endpoint != null) {
                        resubscribe(endpoint);
                        emit.accept(
                                McpProtocol.notification(mapper, "notifications/resources/list_changed", null, null));
                        for (String uri : legacySubscriptions) {
                            emit.accept(McpProtocol.notification(
                                    mapper,
                                    "notifications/resources/updated",
                                    mapper.createObjectNode().put("uri", uri),
                                    null));
                        }
                    }
                    legacyStream = reply.body();
                    if (closed) {
                        closeQuietly(reply.body()); // the client went while the stream was opening (finding 31)
                        break;
                    }
                    pumpEvents(reply.body(), emit::accept);
                    legacyStream = null;
                } else if (reply != null) {
                    closeQuietly(reply.body());
                }
                away = true;
                if (!closed) {
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(reconnectMillis));
                }
            }
        });
        legacyThread = stream;
        stream.start();
    }

    /** Repeats the legacy client's {@code resources/subscribe} calls to an editor that just came back. */
    private void resubscribe(Endpoint endpoint) {
        for (String uri : legacySubscriptions) {
            ObjectNode req = mapper.createObjectNode();
            req.put("jsonrpc", "2.0");
            req.put("id", "editora-mcp-" + relayIds.incrementAndGet());
            req.put("method", "resources/subscribe");
            req.putObject("params").put("uri", uri);
            try {
                closeQuietly(transport
                        .post(
                                endpoint,
                                req.toString().getBytes(StandardCharsets.UTF_8),
                                headers("resources/subscribe", req.get("params"), null))
                        .body());
            } catch (IOException e) {
                return;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** What is answered here when the editor can't answer {@code method}. */
    ObjectNode unavailableAnswer(
            JsonNode id, String method, @Nullable JsonNode params, boolean modern, Unavailable why) {
        McpToolCatalog catalog = new McpToolCatalog(mapper, chatToken != null); // a chat's agent: its browser tools
        ObjectNode result = switch (method) {
            case "initialize" ->
                catalog.initializeResult(
                        params == null ? null : params.path("protocolVersion").asText(null));
            case "server/discover" -> catalog.discoverResult();
            case "tools/list" -> catalog.listToolsResult();
            case "prompts/list" -> catalog.promptsListResult();
            case "tools/call" -> toolError(message(why));
            case "resources/list" -> {
                ObjectNode r = mapper.createObjectNode();
                r.putArray("resources"); // the open files are the editor's to tell
                yield r;
            }
            case "resources/templates/list" -> {
                ObjectNode r = mapper.createObjectNode();
                r.putArray("resourceTemplates");
                yield r;
            }
            case "ping", "resources/subscribe", "resources/unsubscribe" -> mapper.createObjectNode();
            default -> null;
        };
        if (result == null) {
            int code = method.equals("resources/read")
                    ? (modern ? JsonRpc.INVALID_PARAMS : McpProtocol.LEGACY_RESOURCE_NOT_FOUND)
                    : JsonRpc.INTERNAL_ERROR;
            return JsonRpc.error(mapper, id, code, message(why));
        }
        return JsonRpc.success(
                mapper,
                id,
                modern || method.equals("server/discover") ? McpProtocol.modernResult(mapper, method, result) : result);
    }

    private static void closeQuietly(@Nullable InputStream in) {
        if (in != null) {
            try {
                in.close();
            } catch (IOException ignored) {
                // closing to stop reading: nothing to do about a failure
            }
        }
    }

    String message(Unavailable why) {
        return switch (why) {
            case NOT_RUNNING ->
                "Editora is not running, or its MCP server is off. Ask the user to start Editora and turn on"
                        + " Settings > MCP Server (or run View: Toggle MCP Server), then try again.";
            case REFUSED ->
                "Editora refused the token in " + configDir.resolve(ENDPOINT_FILE)
                        + ". Ask the user to turn the MCP server off and on again in Editora (Settings > MCP Server),"
                        + " then try again.";
        };
    }

    private ObjectNode toolError(String text) {
        ObjectNode block = mapper.createObjectNode();
        block.put("type", "text");
        block.put("text", text);
        ObjectNode r = mapper.createObjectNode();
        r.set("content", mapper.createArrayNode().add(block));
        r.put("isError", true);
        return r;
    }

    /** One line on standard error when the editor stops or starts answering; nothing while it stays the same. */
    private synchronized void report(@Nullable Unavailable state) {
        if (everReported && state == lastState) {
            return;
        }
        everReported = true;
        lastState = state;
        err.println(state == null ? "editora mcp: connected to Editora" : "editora mcp: " + message(state));
    }

    private void write(OutputStream out, @Nullable ObjectNode answer) {
        if (answer == null) {
            return;
        }
        byte[] bytes;
        try {
            // Compact, so the message is one line: the stdio transport separates messages by newlines.
            bytes = mapper.writeValueAsBytes(answer);
        } catch (IOException e) {
            return;
        }
        synchronized (outLock) {
            try {
                out.write(bytes);
                out.write('\n');
                out.flush();
            } catch (IOException e) {
                err.println("editora mcp: standard output failed: " + e.getMessage());
            }
        }
    }

    // --- the endpoint file ------------------------------------------------------------------------

    /**
     * The endpoint {@code mcp-endpoint.json} names, or {@code null} when there is none, it can't be read, or its
     * URL is not plain HTTP on this computer's loopback address. The token is sent only there.
     */
    static @Nullable Endpoint readEndpoint(Path configDir, ObjectMapper mapper) {
        Path file = configDir.resolve(ENDPOINT_FILE);
        JsonNode node;
        try {
            if (!Files.isRegularFile(file)) {
                return null;
            }
            node = mapper.readTree(file.toFile());
        } catch (IOException e) {
            return null; // being rewritten, or corrupt: the same as no editor this time
        }
        if (node == null || !node.hasNonNull("url") || !node.hasNonNull("token")) {
            return null;
        }
        String token = node.get("token").asText();
        URI url;
        try {
            url = URI.create(node.get("url").asText());
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (token.isBlank() || !isLoopbackHttp(url)) {
            return null;
        }
        return new Endpoint(url, token);
    }

    static boolean isLoopbackHttp(URI url) {
        String host = url.getHost();
        return "http".equals(url.getScheme())
                && url.getPort() > 0
                && url.getUserInfo() == null
                && host != null
                && (host.equals("127.0.0.1") || host.equals("localhost") || host.equals("[::1]"));
    }

    /** The real transport: no proxy, short connect and long request timeouts, bodies read as they arrive. */
    static Transport httpTransport() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .proxy(HttpClient.Builder.NO_PROXY)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        return new Transport() {
            @Override
            public Reply post(Endpoint endpoint, byte[] body, Map<String, String> headers)
                    throws IOException, InterruptedException {
                return post(endpoint, body, headers, REQUEST_TIMEOUT);
            }

            @Override
            public Reply post(Endpoint endpoint, byte[] body, Map<String, String> headers, Duration timeout)
                    throws IOException, InterruptedException {
                return post(endpoint, body, headers, timeout, () -> {});
            }

            @Override
            public Reply post(
                    Endpoint endpoint, byte[] body, Map<String, String> headers, Duration timeout, Runnable sent)
                    throws IOException, InterruptedException {
                HttpRequest.Builder b = HttpRequest.newBuilder(endpoint.url())
                        .timeout(timeout)
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json, text/event-stream")
                        .header("Authorization", "Bearer " + endpoint.token())
                        .POST(signalling(body, sent));
                headers.forEach(b::header);
                try {
                    return send(client, b.build());
                } finally {
                    sent.run(); // failed before the body went: the cancel waits no longer
                }
            }

            @Override
            public Reply get(Endpoint endpoint, Map<String, String> headers) throws IOException, InterruptedException {
                HttpRequest.Builder b = HttpRequest.newBuilder(endpoint.url())
                        .header("Accept", "text/event-stream")
                        .header("Authorization", "Bearer " + endpoint.token())
                        .GET();
                headers.forEach(b::header);
                return send(client, b.build());
            }
        };
    }

    /** {@code body}, running {@code sent} once the client has taken all of it to write to the editor. */
    private static HttpRequest.BodyPublisher signalling(byte[] body, Runnable sent) {
        HttpRequest.BodyPublisher bytes = HttpRequest.BodyPublishers.ofByteArray(body);
        return new HttpRequest.BodyPublisher() {
            @Override
            public long contentLength() {
                return bytes.contentLength();
            }

            @Override
            public void subscribe(Flow.Subscriber<? super ByteBuffer> s) {
                bytes.subscribe(new Flow.Subscriber<ByteBuffer>() {
                    @Override
                    public void onSubscribe(Flow.Subscription subscription) {
                        s.onSubscribe(subscription);
                    }

                    @Override
                    public void onNext(ByteBuffer item) {
                        s.onNext(item);
                    }

                    @Override
                    public void onError(Throwable t) {
                        s.onError(t);
                    }

                    @Override
                    public void onComplete() {
                        s.onComplete();
                        sent.run();
                    }
                });
            }
        };
    }

    private static Reply send(HttpClient client, HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        String type = response.headers().firstValue("Content-Type").orElse("application/json");
        return new Reply(response.statusCode(), type, response.body());
    }
}
