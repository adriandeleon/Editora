package com.editora.mcp;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.LongFunction;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.perf.BlockingSites;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.jspecify.annotations.Nullable;

/**
 * A tiny embedded <a href="https://modelcontextprotocol.io">Model Context Protocol</a> server,
 * bound to <strong>loopback only</strong> (never the LAN), modeled on {@code web.LivePreviewServer}.
 * It speaks JSON-RPC 2.0 over MCP's Streamable HTTP transport, in both eras ({@link McpProtocol}): a legacy client
 * ({@code initialize}, 2024-11-05 to 2025-11-25) gets one JSON answer per POST and may hold a GET event stream for
 * notifications; a modern one (2026-07-28: every request names its revision in {@code _meta}) also gets
 * {@code server/discover} and holds a {@code subscriptions/listen} response stream. Every request must carry
 * {@code Authorization: Bearer <token>} — the token is the gate against other local processes driving
 * the editor — and a request from a web page (an {@code Origin} that is not this computer) is refused. On start it
 * writes {@code <configDir>/mcp-endpoint.json} (url + token) for discovery.
 *
 * <p>All editor reads go through {@link McpBridge} (implemented by the controller), which marshals
 * onto the JavaFX thread; this class touches no JavaFX and runs entirely on its HTTP worker threads.
 */
public final class McpServer {

    private static final Logger LOG = Logger.getLogger(McpServer.class.getName());
    private static final String ENDPOINT_FILE = "mcp-endpoint.json";

    private final Path configDir;
    private final ObjectMapper mapper = new ObjectMapper();
    /** Volatile + reassignable so ownership can move to a surviving window on close ({@link #rebind}) without
     *  restarting the server (keeping the same port/token/endpoint file, so a connected agent stays connected). */
    private volatile McpTools tools;

    /** The tool calls running as MCP tasks (a proposal waiting for the user). */
    private final McpTasks tasks = new McpTasks(mapper, System::currentTimeMillis);

    /** The event streams agents hold open, and the watch behind them. */
    private final McpNotifier notifier;

    /**
     * A bearer token. Compared by identity to tell which one let an event stream in: a New Token closes the streams
     * the old one opened (MCP review 2026-11-29, finding 42).
     */
    private static final class Token {
        final String value;

        Token(String value) {
            this.value = value;
        }
    }

    /** The token requests are let in with; replaced by {@link #newToken()} once the endpoint file names the new one. */
    private volatile Token token;

    /**
     * A New Token's token until the endpoint file holds it: it already lets requests in (the user may have copied it),
     * and the old one does too until then, so a relay that is refused and reads the file again finds the new token
     * (MCP review 2026-11-29, finding 32). Written under {@link #tokenLock}.
     */
    private volatile @Nullable Token pending;

    private final Object tokenLock = new Object();

    /** TEST SEAM — queue the endpoint file's writes as on the FX thread, instead of waiting for them. */
    volatile boolean queueEndpointFileForTest;

    private volatile @Nullable HttpServer server;
    private @Nullable ExecutorService pool;

    /** The way to the ADE's browser tools, kept across {@link #rebind}; loads nothing of the browser until used. */
    private final McpBrowsers browsers = new McpBrowsers();

    /**
     * Whether only ADE chats may call: true while the MCP setting is off and the server runs for the ADE's chats alone
     * (docs/ade-harness-wants.md, H1). Then a request must also carry a live chat's token ({@link McpChats}), which
     * only a chat's relay holds, so the user's own clients and other local programs are refused even with the bearer
     * token from the endpoint file. Read on every request, so turning the setting on or off needs no restart.
     */
    private volatile java.util.function.BooleanSupplier chatsOnly = () -> false;

    public McpServer(McpBridge bridge, Path configDir) {
        this.configDir = configDir;
        browsers.configDir(configDir);
        this.tools = new McpTools(bridge, mapper, browsers);
        this.token = new Token(randomToken());
        this.notifier = new McpNotifier(mapper, () -> this.tools);
    }

    /**
     * Re-points the server at a new bridge (a different window's {@code MainController}). Used when the window
     * that started MCP is closed while others remain: ownership moves to a survivor instead of stopping the
     * server, so a connected agent isn't dropped (#463). Keeps the same port/token/endpoint file.
     */
    public void rebind(McpBridge bridge) {
        this.tools = new McpTools(bridge, mapper, browsers);
        notifier.resourcesChanged(); // another window: other open files
    }

    /** Starts the server on an ephemeral loopback port (idempotent); returns the bound port. */
    public synchronized int start() throws IOException {
        if (server != null) {
            return server.getAddress().getPort();
        }
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        pool = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "mcp-http");
            t.setDaemon(true);
            return t;
        });
        server.setExecutor(pool);
        server.createContext("/mcp", this::handle);
        server.createContext("/hook", this::hook);
        server.start();
        writeEndpointFile(token, null);
        LOG.info("MCP server listening on " + url());
        return server.getAddress().getPort();
    }

    public boolean isRunning() {
        return server != null;
    }

    public int port() {
        HttpServer s = server;
        return s == null ? -1 : s.getAddress().getPort();
    }

    /** The token to give an agent: a New Token's from the moment it is asked for. */
    public String token() {
        Token p = pending;
        return p != null ? p.value : token.value;
    }

    /**
     * Replaces the bearer token (Settings → MCP "New Token"), keeping the port: an agent set up with the old
     * token is refused from now on and must be given the new endpoint command. Rewrites the endpoint file.
     *
     * <p>The old token is refused only once the endpoint file names the new one, and then the event streams it opened
     * are closed. The file's write is queued when asked on the FX thread (PERF-01, Pauta 6.2.0), so before this the
     * old token was refused while the file still held it, and a relay that read the file again after its 401 found
     * the old token again (MCP review 2026-11-29, findings 32 and 42).
     */
    public synchronized void newToken() {
        Token fresh = new Token(randomToken());
        if (server == null) {
            synchronized (tokenLock) {
                token = fresh;
                pending = null;
            }
            return;
        }
        synchronized (tokenLock) {
            pending = fresh;
        }
        writeEndpointFile(fresh, () -> tokenPublished(fresh));
    }

    /** The endpoint file names {@code fresh}: the tokens before it are refused, and their streams closed. */
    private void tokenPublished(Token fresh) {
        Token next;
        synchronized (tokenLock) {
            token = fresh;
            if (pending == fresh) {
                pending = null;
            }
            next = pending;
        }
        notifier.closeWhere(c -> c != fresh && c != next);
    }

    /** The loopback endpoint URL, or {@code ""} when not running. */
    public String url() {
        int port = port();
        return port < 0 ? "" : "http://127.0.0.1:" + port + "/mcp";
    }

    /** Stops the server + its thread pool and removes the endpoint file (idempotent). */
    public synchronized void stop() {
        tasks.close(); // a proposal still waiting closes its tab
        notifier.closeAll(); // each stream says goodbye (a modern one with its final response) before the socket goes
        try {
            notifier.awaitNoStreams(STOP_WAIT_MILLIS); // the pumps write their last event; a wait, not a spin
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (pool != null) {
            pool.shutdownNow();
            pool = null;
        }
        Path file = configDir.resolve(ENDPOINT_FILE);
        endpointFile(queueEndpointFileForTest, () -> {
            BlockingSites.enter("McpServer.stop");
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
                // best-effort cleanup; a file left behind is reaped at the next launch (its pid is gone)
            }
        });
    }

    /**
     * The endpoint file's writes and its delete, in the order asked, on a thread of their own (PERF-01, Pauta 6.2.0:
     * Start, New Token and Stop are asked on the FX thread). One daemon thread, made at the first use.
     */
    private static final ExecutorService ENDPOINT_IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mcp-endpoint");
        t.setDaemon(true);
        return t;
    });

    /** How long {@link #stop()} waits for the event streams to write their last event. */
    static final long STOP_WAIT_MILLIS = 1_000;

    /**
     * Runs {@code work} on {@code mcp-endpoint}: queued when asked on the FX thread (or {@code queue}), waited for on
     * any other (so a caller there finds the file as it left it, as before).
     */
    private static void endpointFile(boolean queue, Runnable work) {
        Future<?> done;
        try {
            done = ENDPOINT_IO.submit(work);
        } catch (RejectedExecutionException e) {
            work.run();
            return;
        }
        if (queue || Platform.isFxApplicationThread()) {
            return;
        }
        try {
            done.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            LOG.log(Level.WARNING, "Could not update " + ENDPOINT_FILE, e.getCause());
        }
    }

    /** TEST SEAM — waits until the endpoint file's queued writes and deletes are done. */
    static void awaitEndpointFileForTest() throws Exception {
        ENDPOINT_IO.submit(() -> {}).get(30, TimeUnit.SECONDS);
    }

    /** TEST SEAM — holds the endpoint file's thread until {@code release} counts down. */
    static void holdEndpointFileForTest(CountDownLatch release) {
        ENDPOINT_IO.submit(() -> {
            try {
                release.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    // --- request handling -------------------------------------------------------------------------

    private void handle(HttpExchange ex) throws IOException {
        boolean streaming = false;
        try {
            if (!originAllowed(ex.getRequestHeaders().getFirst("Origin"))) {
                sendStatus(ex, 403); // a web page in a browser on this computer: DNS rebinding, not an agent
                return;
            }
            Token credential = authorized(ex);
            if (credential == null
                    || !letIn(chatsOnly.getAsBoolean(), ex.getRequestHeaders().getFirst(McpChats.TOKEN_HEADER))) {
                sendStatus(ex, 401);
                return;
            }
            if ("GET".equalsIgnoreCase(ex.getRequestMethod())) {
                streaming = legacyStream(ex, credential);
                return;
            }
            if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                sendStatus(ex, 405);
                return;
            }
            byte[] in = readCapped(ex.getRequestBody());
            JsonNode req;
            try {
                req = mapper.readTree(in);
            } catch (IOException parse) {
                writeJson(ex, 200, JsonRpc.error(mapper, mapper.nullNode(), JsonRpc.PARSE_ERROR, "Parse error"));
                return;
            }
            // A batch (legal JSON-RPC, unsupported here) has no "id", so it was taken for a notification and answered
            // 202 with no body, leaving the client waiting forever; so did a string, null or empty body (finding 19).
            String invalid = invalidRequest(req);
            if (invalid != null || req == null) {
                JsonNode rid = req != null && req.isObject() ? validId(req.get("id")) : null;
                writeJson(
                        ex,
                        200,
                        JsonRpc.error(
                                mapper,
                                rid == null ? mapper.nullNode() : rid,
                                JsonRpc.INVALID_REQUEST,
                                invalid == null ? "Invalid Request" : invalid));
                return;
            }
            if (!req.has("method")) {
                sendStatus(ex, 202); // a response the client posts (this server asks nothing of it): no body
                return;
            }
            JsonNode id = req.get("id");
            String method = req.get("method").asText();
            JsonNode params = req.get("params");
            String modern = McpProtocol.modernVersion(params);
            ObjectNode refused = refusal(ex, id, method, params, modern);
            if (refused != null) {
                writeJson(ex, 400, refused);
                return;
            }
            if (id == null) {
                // A notification (notifications/initialized, notifications/cancelled, …): acknowledged, no body. A
                // cancelled plain call is stopped (a task has tasks/cancel).
                if (method.equals("notifications/cancelled")) {
                    cancelPlainCall(
                            params, McpNotifier.client(ex.getRequestHeaders().getFirst(SESSION_HEADER)));
                }
                sendStatus(ex, 202);
                return;
            }
            if (modern != null && method.equals("subscriptions/listen")) {
                streaming = listen(ex, id, params, credential);
                return;
            }
            String client = McpNotifier.client(ex.getRequestHeaders().getFirst(SESSION_HEADER));
            ObjectNode response = dispatch(id, method, params, modern != null, client, toolsFor(ex));
            if (modern == null && method.equals("initialize") && response.has("result")) {
                // A session id, which a client sends back on its requests and its GET stream: its subscriptions go
                // to its own streams only (finding 14). Nothing is refused without one.
                ex.getResponseHeaders().set(SESSION_HEADER, randomToken());
            }
            boolean unknown = response.path("error").path("code").asInt() == JsonRpc.METHOD_NOT_FOUND;
            writeJson(ex, modern != null && unknown ? 404 : 200, response);
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "MCP request failed", e);
            if (!streaming) {
                sendStatus(ex, 500);
            }
        } finally {
            ex.close();
        }
    }

    /** The legacy transport's session header: what tells one client's subscriptions from another's. */
    static final String SESSION_HEADER = "Mcp-Session-Id";

    /**
     * Why {@code req} is not a JSON-RPC 2.0 request, notification or response, or null when it is one (MCP review
     * 2026-11-29, finding 19): a body that is not an object, a {@code jsonrpc} that is not {@code "2.0"}, no method
     * (and not a response), or an id that is not a string, a number or null. Pure.
     */
    static @Nullable String invalidRequest(@Nullable JsonNode req) {
        if (req == null || req.isMissingNode() || !req.isObject()) {
            return req != null && req.isArray() ? "Batch requests are not supported" : "Invalid Request";
        }
        if (!req.has("method") && (req.has("result") || req.has("error"))) {
            return null; // a response the client posts
        }
        if (!"2.0".equals(req.path("jsonrpc").textValue())) {
            return "Invalid Request: jsonrpc must be \"2.0\"";
        }
        JsonNode method = req.get("method");
        if (method == null || !method.isTextual()) {
            return "Invalid Request: no method";
        }
        if (req.has("id") && validId(req.get("id")) == null) {
            return "Invalid Request: an id is a string, a number or null";
        }
        return null;
    }

    /** {@code id} when it is one JSON-RPC allows (a string, a number, null), else null. Pure. */
    private static @Nullable JsonNode validId(@Nullable JsonNode id) {
        return id != null && (id.isTextual() || id.isNumber() || id.isNull()) ? id : null;
    }

    /**
     * Why a request is answered 400 before it runs, or null: a modern request naming a revision this server does not
     * speak, headers that disagree with the body, or a legacy request whose {@code MCP-Protocol-Version} header names
     * a revision that is not ours.
     */
    private @Nullable ObjectNode refusal(
            HttpExchange ex, @Nullable JsonNode id, String method, @Nullable JsonNode params, @Nullable String modern) {
        JsonNode rid = id == null ? mapper.nullNode() : id;
        String versionHeader = ex.getRequestHeaders().getFirst("MCP-Protocol-Version");
        if (modern != null) {
            if (!modern.equals(McpProtocol.MODERN)) {
                return McpProtocol.unsupportedVersion(mapper, rid, modern);
            }
            String mismatch = McpProtocol.headerMismatch(
                    versionHeader,
                    ex.getRequestHeaders().getFirst("Mcp-Method"),
                    ex.getRequestHeaders().getFirst("Mcp-Name"),
                    modern,
                    method,
                    McpProtocol.nameOf(method, params));
            return mismatch == null ? null : JsonRpc.error(mapper, rid, McpProtocol.HEADER_MISMATCH, mismatch);
        }
        if (versionHeader == null || McpProtocol.LEGACY.contains(versionHeader)) {
            return null;
        }
        if (versionHeader.equals(McpProtocol.MODERN)) {
            return JsonRpc.error(
                    mapper,
                    rid,
                    McpProtocol.HEADER_MISMATCH,
                    "Header mismatch: MCP-Protocol-Version is " + McpProtocol.MODERN
                            + " but the request names no revision in _meta");
        }
        return McpProtocol.unsupportedVersion(mapper, rid, versionHeader);
    }

    /**
     * The header a relay started with {@code --root} sends on each request: the absolute folder its client works in,
     * as {@link McpProtocol#decode} reads a header ({@code =?base64?…?=} when it is not plain ASCII). The calls that
     * name no file then answer about that folder ({@link McpBridge#scopedTo}); it opens nothing and lets in nothing
     * the token did not already.
     */
    public static final String ROOT_HEADER = "Editora-Root";

    /** Whether only ADE chats may call ({@link #chatsOnly}): asked on every request. */
    public void chatsOnly(java.util.function.BooleanSupplier only) {
        this.chatsOnly = only;
    }

    /**
     * Whether a request with chat token {@code chatToken} (null: none) may call: always while anyone may, else only
     * with a live chat's token. Pure but for the token table.
     */
    static boolean letIn(boolean chatsOnly, @Nullable String chatToken) {
        return !chatsOnly || McpChats.chatFor(chatToken) != null;
    }

    /**
     * The folder a request is answered about: the chat's own when its token names a chat with one, whatever the
     * request's {@link #ROOT_HEADER} says, so a chat's agent cannot reach another folder by naming it; else the one
     * named ({@code named}, null: none). Pure.
     */
    static @Nullable Path rootFor(@Nullable Path named, McpChats.@Nullable Chat chat) {
        Path own = chat == null ? null : chat.folder();
        return own != null ? own : named;
    }

    /**
     * The browser named in Settings ({@code adeBrowserProgram}), blank to find one: for the browser tools.
     */
    public void browserProgram(java.util.function.Supplier<String> setting) {
        browsers.program(setting);
    }

    /**
     * The tools for this request: scoped to its {@link #ROOT_HEADER} folder when it names an absolute one, and, for the
     * ADE chat whose token ({@link McpChats#TOKEN_HEADER}) it carries, to that chat's own folder instead
     * ({@link #rootFor}), with the chat's browser tools on its own tab (docs/ade-browser.md, B3; the files they may
     * open are those under the root) and its side-session tools.
     */
    private McpTools toolsFor(HttpExchange ex) {
        McpTools t = tools;
        String header = ex.getRequestHeaders().getFirst(ROOT_HEADER);
        McpChats.Chat chat = McpChats.chatFor(ex.getRequestHeaders().getFirst(McpChats.TOKEN_HEADER));
        Path root = rootFor(header == null ? null : rootOf(McpProtocol.decode(header)), chat);
        if (chat != null) {
            t = t.forChat(chat, root);
        }
        return root == null ? t : t.scopedTo(root);
    }

    /** {@code value} as an absolute, normalized folder, or null when it is not one. Pure. */
    static @Nullable Path rootOf(String value) {
        if (value.isBlank()) {
            return null;
        }
        try {
            Path p = Path.of(value.strip());
            return p.isAbsolute() ? p.normalize() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private ObjectNode dispatch(
            JsonNode id, String method, @Nullable JsonNode params, boolean modern, String client, McpTools t) {
        try {
            if (method.equals("tools/call")) {
                ObjectNode asTask = taskCall(id, params, modern, t);
                if (asTask != null) {
                    return asTask;
                }
            } else if (method.startsWith("tasks/")) {
                return taskMethod(id, method, params, modern);
            }
            ObjectNode result = switch (method) {
                case "initialize" -> t.initializeResult(text(params, "protocolVersion"));
                case "server/discover" -> t.discoverResult();
                case "tools/list" -> t.listToolsResult();
                case "tools/call" -> callPlain(id, params, t, client);
                case "resources/list" -> t.listResourcesResult();
                case "resources/read" -> {
                    String uri = text(params, "uri");
                    // No uri is invalid params in every era; -32002 is for a uri that is not there (finding 20).
                    yield uri == null || uri.isEmpty() ? null : t.readResourceResult(uri);
                }
                case "resources/templates/list" -> {
                    ObjectNode r = mapper.createObjectNode();
                    r.putArray("resourceTemplates");
                    yield r;
                }
                case "resources/subscribe", "resources/unsubscribe" -> {
                    String uri = text(params, "uri");
                    if (uri == null) {
                        yield null;
                    }
                    if (method.endsWith("/subscribe")) {
                        notifier.subscribeLegacy(client, uri);
                    } else {
                        notifier.unsubscribeLegacy(client, uri);
                    }
                    yield mapper.createObjectNode();
                }
                case "prompts/list" -> t.promptsListResult();
                case "prompts/get" -> t.getPromptResult(params);
                case "ping" -> mapper.createObjectNode();
                default -> null;
            };
            if (result == null) {
                return method.startsWith("resources/")
                        ? JsonRpc.error(mapper, id, JsonRpc.INVALID_PARAMS, "Missing resource uri")
                        : JsonRpc.error(mapper, id, JsonRpc.METHOD_NOT_FOUND, "Method not found: " + method);
            }
            return JsonRpc.success(mapper, id, modern ? McpProtocol.modernResult(mapper, method, result) : result);
        } catch (McpTools.PromptUnavailable | McpTools.UnknownTool e) {
            return JsonRpc.error(mapper, id, JsonRpc.INVALID_PARAMS, String.valueOf(e.getMessage()));
        } catch (McpTools.ResourceNotFound e) {
            int code = modern ? JsonRpc.INVALID_PARAMS : McpProtocol.LEGACY_RESOURCE_NOT_FOUND;
            return JsonRpc.error(mapper, id, code, String.valueOf(e.getMessage()));
        } catch (RuntimeException e) {
            return JsonRpc.error(mapper, id, JsonRpc.INTERNAL_ERROR, String.valueOf(e.getMessage()));
        }
    }

    /**
     * {@code tools/call} as a task, or null to run it as a plain call. Legacy: when the client asks
     * ({@code params.task}) for a tool that may run as one. Modern: when the client declared the tasks extension and
     * the call waits for the user ({@link McpTools#waitsForUser}).
     */
    private @Nullable ObjectNode taskCall(JsonNode id, @Nullable JsonNode params, boolean modern, McpTools t) {
        if (modern) {
            if (!McpTasks.declared(params) || !t.waitsForUser(params)) {
                return null;
            }
            McpTasks.Task task = tasks.start(() -> t.callTool(params), null);
            ObjectNode r = McpProtocol.modernResult(mapper, "tools/call", tasks.modernCreated(task));
            r.put("resultType", "task");
            return JsonRpc.success(mapper, id, r);
        }
        JsonNode ask = params == null ? null : params.get("task");
        if (params == null || ask == null || !ask.isObject()) {
            return null;
        }
        String name = params.path("name").asText("");
        if (!McpTasks.TOOLS.contains(name)) {
            return JsonRpc.error(mapper, id, JsonRpc.METHOD_NOT_FOUND, "Tool " + name + " does not run as a task.");
        }
        Long ttl = ask.hasNonNull("ttl") && ask.get("ttl").canConvertToLong()
                ? ask.get("ttl").asLong()
                : null;
        return JsonRpc.success(mapper, id, tasks.legacyCreated(tasks.start(() -> t.callTool(params), ttl)));
    }

    /**
     * The task methods. Legacy: {@code tasks/get}, {@code tasks/result} (waits until the task ends),
     * {@code tasks/list}, {@code tasks/cancel}. Modern, from a client that declared the extension: {@code tasks/get}
     * (the outcome inlined once done), {@code tasks/update} and {@code tasks/cancel} (acknowledged).
     */
    private ObjectNode taskMethod(JsonNode id, String method, @Nullable JsonNode params, boolean modern) {
        if (modern && !McpTasks.declared(params)) {
            ObjectNode err =
                    JsonRpc.error(mapper, id, McpTasks.MISSING_CLIENT_CAPABILITY, "Missing required client capability");
            ((ObjectNode) err.get("error"))
                    .putObject("data")
                    .putObject("requiredCapabilities")
                    .putObject("extensions")
                    .putObject(McpTasks.EXTENSION);
            return err;
        }
        Set<String> known = modern
                ? Set.of("tasks/get", "tasks/update", "tasks/cancel")
                : Set.of("tasks/get", "tasks/result", "tasks/list", "tasks/cancel");
        if (!known.contains(method)) {
            return JsonRpc.error(mapper, id, JsonRpc.METHOD_NOT_FOUND, "Method not found: " + method);
        }
        if (method.equals("tasks/list")) {
            ObjectNode r = mapper.createObjectNode();
            var list = r.putArray("tasks");
            tasks.list().forEach(task -> list.add(tasks.legacyJson(task)));
            return JsonRpc.success(mapper, id, r);
        }
        String taskId = text(params, "taskId");
        McpTasks.Task task = tasks.get(taskId);
        if (task == null) {
            return JsonRpc.error(mapper, id, JsonRpc.INVALID_PARAMS, "No such task: " + taskId);
        }
        ObjectNode result;
        switch (method) {
            case "tasks/get" -> result = modern ? tasks.modernJson(task) : tasks.legacyJson(task);
            case "tasks/update" -> result = mapper.createObjectNode(); // nothing is ever asked of the client
            case "tasks/cancel" -> {
                boolean cancelled = tasks.cancel(task);
                if (!modern && !cancelled) {
                    return JsonRpc.error(
                            mapper,
                            id,
                            JsonRpc.INVALID_PARAMS,
                            "The task has already ended, or the user's answer is being applied: it can no longer be"
                                    + " cancelled.");
                }
                result = modern ? mapper.createObjectNode() : tasks.legacyJson(task);
            }
            default -> { // tasks/result
                try {
                    tasks.await(task);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return JsonRpc.error(mapper, id, JsonRpc.INTERNAL_ERROR, "The server is stopping.");
                }
                ObjectNode r = tasks.legacyResult(task);
                if (r == null) {
                    return JsonRpc.error(mapper, id, JsonRpc.INTERNAL_ERROR, tasks.failure(task));
                }
                result = r;
            }
        }
        return JsonRpc.success(mapper, id, modern ? McpProtocol.modernResult(mapper, method, result) : result);
    }

    /**
     * The plain (not task) tool calls under way, by their JSON-RPC id: what {@code notifications/cancelled} names.
     * The server has no sessions, so two clients can use the same id at once; such a cancel stops neither.
     */
    private final Map<String, List<McpCall>> plainCalls = new ConcurrentHashMap<>();

    /**
     * A plain {@code tools/call}, cancellable by {@code notifications/cancelled} until it commits ({@link McpCall}).
     * The spec asks a receiver to stop a cancelled request; this one kept a proposal's tab, or a command's question,
     * open for minutes after the client gave up, and an Accept then applied an edit nobody waited for (MCP review
     * 2026-11-29, finding 5).
     */
    private ObjectNode callPlain(JsonNode id, @Nullable JsonNode params, McpTools t, String client) {
        String key = id.toString();
        McpCall call = new McpCall(Thread.currentThread());
        plainCalls.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(call);
        if (earlyCancel(client, key)) {
            call.cancel(); // its cancel came first, on another connection
        }
        try {
            return ScopedValue.where(McpBridge.CALL, call).call(() -> t.callTool(params));
        } finally {
            plainCalls.computeIfPresent(key, (k, calls) -> {
                calls.remove(call);
                return calls.isEmpty() ? null : calls;
            });
            if (call.finish()) {
                Thread.interrupted(); // the cancel's interrupt is not left for the reply's write or the next request
            }
        }
    }

    /**
     * {@code notifications/cancelled}: stops the plain call it names, when exactly one has that id. A cancel that
     * names no call under way, from a client with a session id, is kept for {@link #EARLY_CANCEL_MILLIS}: the call
     * and its cancel come on different connections, so the cancel can be read first (MCP review 2026-11-29,
     * finding 33). A client without a session id could be any client, so its cancel is never kept.
     */
    private void cancelPlainCall(@Nullable JsonNode params, String client) {
        JsonNode requestId = params == null ? null : params.get("requestId");
        if (requestId == null || requestId.isNull()) {
            return;
        }
        String key = requestId.toString();
        List<McpCall> calls = plainCalls.get(key);
        if (calls != null && calls.size() == 1) {
            calls.get(0).cancel();
        } else if (calls == null && !client.equals(McpNotifier.ANONYMOUS)) {
            synchronized (earlyCancels) {
                long now = System.nanoTime();
                earlyCancels.values().removeIf(at -> now - at > EARLY_CANCEL_NANOS);
                if (earlyCancels.size() < MAX_EARLY_CANCELS) {
                    earlyCancels.put(client + "\n" + key, now);
                }
            }
            // The call may have registered between the look above and the put: look again.
            List<McpCall> late = plainCalls.get(key);
            if (late != null && late.size() == 1 && earlyCancel(client, key)) {
                late.get(0).cancel();
            }
        }
    }

    /** Whether {@code client} cancelled request {@code key} before it came; the cancel is used up. */
    private boolean earlyCancel(String client, String key) {
        if (client.equals(McpNotifier.ANONYMOUS)) {
            return false;
        }
        synchronized (earlyCancels) {
            Long at = earlyCancels.remove(client + "\n" + key);
            return at != null && System.nanoTime() - at <= EARLY_CANCEL_NANOS;
        }
    }

    /** How long a cancel that came before its call is kept. */
    static final long EARLY_CANCEL_MILLIS = 2_000;

    private static final long EARLY_CANCEL_NANOS = EARLY_CANCEL_MILLIS * 1_000_000;
    private static final int MAX_EARLY_CANCELS = 64;

    /** Cancels that came before their call, by client and request id, with when they came ({@code nanoTime}). */
    private final Map<String, Long> earlyCancels = new HashMap<>();

    /** TEST SEAM — how many plain tool calls are under way. */
    int plainCallCountForTest() {
        return plainCalls.values().stream().mapToInt(List::size).sum();
    }

    private static @Nullable String text(@Nullable JsonNode params, String field) {
        return params != null && params.hasNonNull(field) ? params.get(field).asText() : null;
    }

    /**
     * A legacy client's GET event stream: list changes, and updates of what it subscribed to with
     * {@code resources/subscribe} (its own: by its {@code Mcp-Session-Id}, or shared by the clients that send none).
     * 405 for a GET that does not ask for an event stream, 400 for one whose {@code MCP-Protocol-Version} is not a
     * legacy revision of ours, as for a POST. Blocks until the client goes or the server stops; true once the stream's
     * headers are sent.
     */
    private boolean legacyStream(HttpExchange ex, Token credential) throws IOException {
        String accept = ex.getRequestHeaders().getFirst("Accept");
        if (accept == null || !accept.contains("text/event-stream")) {
            sendStatus(ex, 405);
            return false;
        }
        ObjectNode refused = refusal(ex, null, "", null, null);
        if (refused != null) {
            writeJson(ex, 400, refused);
            return false;
        }
        // Opened only once the client has the headers: a client gone before them left a stream that nothing ended
        // (MCP review 2026-11-29, finding 15).
        startEventStream(ex);
        String client = McpNotifier.client(ex.getRequestHeaders().getFirst(SESSION_HEADER));
        McpNotifier.Stream stream = notifier.openLegacy(client, credential);
        stream.pump(ex.getResponseBody(), null, () -> null);
        return true;
    }

    /**
     * A modern {@code subscriptions/listen}: the response is an event stream that starts with the acknowledgement
     * (the filters this server honours), carries the notifications tagged with the request's id, and ends with the
     * final response when the server stops. A client closing the stream ends the subscription.
     */
    private boolean listen(HttpExchange ex, JsonNode id, @Nullable JsonNode params, Token credential)
            throws IOException {
        McpProtocol.Filters filters = McpProtocol.Filters.of(params);
        Set<String> uris = ConcurrentHashMap.newKeySet();
        uris.addAll(filters.resourceSubscriptions());
        ObjectNode agreed = filters.agreed(mapper);
        startEventStream(ex); // before the stream is opened, as for a GET (finding 15)
        McpNotifier.Stream stream = notifier.open(id, filters.resourcesListChanged(), uris, credential);
        ObjectNode ackParams = mapper.createObjectNode();
        ackParams.set("notifications", agreed);
        ObjectNode ack = notifier.notification(stream, "notifications/subscriptions/acknowledged", ackParams);
        stream.pump(ex.getResponseBody(), ack, () -> {
            ObjectNode result = mapper.createObjectNode();
            result.putObject("_meta").set(McpProtocol.META_SUBSCRIPTION, id);
            return JsonRpc.success(mapper, id, McpProtocol.modernResult(mapper, "subscriptions/listen", result));
        });
        return true;
    }

    private static void startEventStream(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().set("Content-Type", "text/event-stream");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.getResponseHeaders().set("X-Accel-Buffering", "no");
        ex.sendResponseHeaders(200, 0); // chunked: open until one side closes it
        // The JDK server holds the headers back until the body is written: without this a client would wait for
        // the first notification (or the keep-alive) just to learn that the stream is open.
        OutputStream body = ex.getResponseBody();
        body.write(": open\n\n".getBytes(StandardCharsets.UTF_8));
        body.flush();
    }

    /** TEST SEAM — how many event streams are open. */
    int streamCountForTest() {
        return notifier.streamCount();
    }

    /** TEST SEAM — runs the resource watch once, now. */
    void watchForTest() {
        notifier.tick();
    }

    /** TEST SEAM — the notifier behind the event streams. */
    McpNotifier notifierForTest() {
        return notifier;
    }

    /** TEST SEAM — handles one exchange as the HTTP server would. */
    void handleForTest(HttpExchange ex) throws IOException {
        handle(ex);
    }

    /**
     * Whether a request may come from {@code origin}: none (an agent, not a browser), or a page on this computer's
     * loopback address. Anything else is a web page trying to reach the editor through the user's browser.
     */
    static boolean originAllowed(@Nullable String origin) {
        if (origin == null || origin.isEmpty()) {
            return true;
        }
        try {
            URI u = URI.create(origin);
            String host = u.getHost();
            return ("http".equals(u.getScheme()) || "https".equals(u.getScheme()))
                    && host != null
                    && (host.equals("127.0.0.1") || host.equals("localhost") || host.equals("[::1]"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * {@code /hook}: a Claude Code hook's event, sent by {@code editora hook} with the same token. Not MCP and not a
     * tool, so no agent sees it: it only tells the window what a terminal Claude Code is about to change. 204.
     */
    private void hook(HttpExchange ex) throws IOException {
        try (ex) {
            if (!originAllowed(ex.getRequestHeaders().getFirst("Origin"))) {
                sendStatus(ex, 403);
                return;
            }
            if (authorized(ex) == null
                    || !letIn(chatsOnly.getAsBoolean(), ex.getRequestHeaders().getFirst(McpChats.TOKEN_HEADER))) {
                sendStatus(ex, 401);
                return;
            }
            if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                sendStatus(ex, 405);
                return;
            }
            JsonNode body;
            try {
                body = mapper.readTree(readCapped(ex.getRequestBody()));
            } catch (IOException e) {
                sendStatus(ex, 400);
                return;
            }
            if (body != null && body.isObject()) {
                tools.hookEvent(body);
            }
            sendStatus(ex, 204);
        }
    }

    /** The token the request's {@code Authorization} header names (the current one, or a New Token's), or null. */
    private @Nullable Token authorized(HttpExchange ex) {
        String header = ex.getRequestHeaders().getFirst("Authorization");
        if (header == null) {
            return null;
        }
        // Constant-time: String.equals short-circuits on the first differing char, which leaks a prefix
        // oracle to anything that can time the loopback response. Both tokens are compared, always.
        byte[] got = header.getBytes(StandardCharsets.UTF_8);
        Token active = token;
        Token next = pending;
        boolean isActive = MessageDigest.isEqual(got, ("Bearer " + active.value).getBytes(StandardCharsets.UTF_8));
        boolean isNext =
                next != null && MessageDigest.isEqual(got, ("Bearer " + next.value).getBytes(StandardCharsets.UTF_8));
        return isActive ? active : isNext ? next : null;
    }

    /** Cap on a request body — the app runs with a bounded heap; an unbounded readAllBytes need not oblige. */
    private static final int MAX_BODY_BYTES = 8 * 1024 * 1024;

    private static byte[] readCapped(InputStream in) throws IOException {
        return in.readNBytes(MAX_BODY_BYTES);
    }

    /**
     * Writes the endpoint + bearer token for a local MCP client to read.
     *
     * <p>The token is the <b>only</b> thing standing between a local process and full control of the editor
     * (the tool surface can run any registered command and read and write the open and project files), so the
     * file must be
     * owner-only. Jackson's default write left it at the umask — 0644 in practice — inside a 0755 config dir,
     * i.e. readable by every other local account (on macOS every standard user's primary group is `staff`,
     * so `~` being 0750 doesn't stop it; on Linux `/home/user` is commonly 0755). The rest of the auth design
     * is sound; this file undid it. Elsewhere the codebase already writes secrets 0600 (InstallService, the
     * elevated-save temp).
     */
    private void writeEndpointFile(Token named, @Nullable Runnable written) {
        ObjectNode node = mapper.createObjectNode();
        node.put("url", url());
        node.put("token", named.value);
        // Stamp this process so a stale file left by a crash can be reaped at the next launch (#464): the
        // recorded pid + start instant let reapStaleEndpoint tell a live server from a dead one, safely
        // against a reused PID (mirrors ProcessRegistry.reapOrphans).
        node.put("pid", ProcessHandle.current().pid());
        Path dir = configDir;
        endpointFile(queueEndpointFileForTest, () -> {
            BlockingSites.enter("McpServer.writeEndpointFile");
            currentProcessStartMillis().ifPresent(ms -> node.put("startMillis", ms));
            try {
                Files.createDirectories(dir);
                restrictToOwner(dir, "rwx------");
                replaceAtomically(
                        dir,
                        ENDPOINT_FILE,
                        mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(node));
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Could not write " + ENDPOINT_FILE, e);
            } finally {
                if (written != null) {
                    written.run(); // even unwritten: a New Token still locks the old one out
                }
            }
        });
    }

    /**
     * Writes {@code bytes} to an owner-only temporary file in {@code dir} and moves it over {@code dir/name} in one
     * step, so a reader (the relay, the hook) sees the old file or the new one, never half of it (MCP review
     * 2026-11-29, finding 32). The temporary file is 0600 from its creation: the token is never readable by others.
     */
    static void replaceAtomically(Path dir, String name, byte[] bytes) throws IOException {
        Path file = dir.resolve(name);
        boolean posix = dir.getFileSystem().supportedFileAttributeViews().contains("posix");
        Path tmp = posix
                ? Files.createTempFile(
                        dir,
                        "." + name,
                        ".tmp",
                        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
                : Files.createTempFile(dir, "." + name, ".tmp");
        try {
            Files.write(tmp, bytes);
            restrictToOwner(tmp, "rw-------");
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** This JVM process's start instant as epoch millis, if the OS exposes it. */
    private static Optional<Long> currentProcessStartMillis() {
        return ProcessHandle.current().info().startInstant().map(Instant::toEpochMilli);
    }

    /**
     * Reaps a {@code mcp-endpoint.json} left behind by a crash/SIGKILL — the file is deleted only in
     * {@link #stop()}, so a hard exit leaves it advertising a dead port with a live-looking token (a client
     * then fails, or worse hands the token to whatever later binds that port). Run once at launch, before any
     * server starts. The stamped pid + start instant let {@link #isStaleEndpoint} distinguish a genuinely
     * live server (a concurrent instance) from a stale file, safely against a reused PID (#464).
     */
    public static void reapStaleEndpoint(Path configDir) {
        BlockingSites.enter("McpServer.reapStaleEndpoint");
        Path file = configDir.resolve(ENDPOINT_FILE);
        if (!Files.isRegularFile(file)) {
            return;
        }
        Long pid = null;
        Long startMillis = null;
        try {
            JsonNode node = new ObjectMapper().readTree(file.toFile());
            if (node != null && node.hasNonNull("pid")) {
                pid = node.get("pid").asLong();
            }
            if (node != null && node.hasNonNull("startMillis")) {
                startMillis = node.get("startMillis").asLong();
            }
        } catch (IOException e) {
            // Unreadable/corrupt endpoint file — it can't identify a live server, so treat it as stale.
        }
        if (isStaleEndpoint(pid, startMillis, McpServer::processStartMillis)) {
            try {
                Files.deleteIfExists(file);
                LOG.info("Reaped stale " + ENDPOINT_FILE);
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Could not delete stale " + ENDPOINT_FILE, e);
            }
        }
    }

    /** The start instant (epoch millis) of the live process {@code pid}, or empty when it isn't running. */
    private static Optional<Long> processStartMillis(long pid) {
        return ProcessHandle.of(pid).flatMap(h -> h.info().startInstant()).map(Instant::toEpochMilli);
    }

    /**
     * Whether an endpoint file's recorded {@code pid}/{@code startMillis} identify a dead (or non-matching)
     * server, so the file should be reaped. {@code liveStart} returns the live start-millis of a pid (empty if
     * not running). Pure; unit-tested. Reap when: no pid (an old/unstamped file at launch is from a previous
     * run), the pid isn't a live process, or it is live but its start time differs (the PID was reused). When
     * the pid is live but we have no recorded start time to compare, keep it (conservative — never delete a
     * possibly-live endpoint).
     */
    static boolean isStaleEndpoint(
            @Nullable Long pid, @Nullable Long startMillis, LongFunction<Optional<Long>> liveStart) {

        if (pid == null) {
            return true;
        }
        Optional<Long> live = liveStart.apply(pid);
        if (live.isEmpty()) {
            return true;
        }
        if (startMillis == null) {
            return false;
        }
        return !live.get().equals(startMillis);
    }

    /** Best-effort owner-only permissions; a no-op where POSIX views aren't supported (Windows). */
    private static void restrictToOwner(Path path, String perms) {
        try {
            if (path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
                Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(perms));
            }
        } catch (IOException | UnsupportedOperationException e) {
            LOG.log(Level.WARNING, "Could not restrict permissions on " + path, e);
        }
    }

    private void writeJson(HttpExchange ex, int status, ObjectNode body) throws IOException {
        byte[] bytes = mapper.writeValueAsBytes(body);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static void sendStatus(HttpExchange ex, int status) {
        try {
            ex.sendResponseHeaders(status, -1);
        } catch (IOException ignored) {
            // client already gone
        }
    }

    private static String randomToken() {
        byte[] b = new byte[24];
        new SecureRandom().nextBytes(b);
        return HexFormat.of().formatHex(b);
    }
}
