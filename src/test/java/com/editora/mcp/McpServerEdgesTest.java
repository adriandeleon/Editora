package com.editora.mcp;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link McpServer} over loopback HTTP at its edges (MCP review 2026-11-29, Low findings 14, 15, 19, 20, 32 and 42):
 * sessions and subscriptions, a stream whose client is gone before it starts, bodies that are not requests, the
 * protocol error codes, and what a New Token does to the endpoint file and the open streams.
 */
class McpServerEdgesTest {

    private static final String META = "\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\","
            + "\"io.modelcontextprotocol/clientCapabilities\":{}}";

    private final ObjectMapper m = new ObjectMapper();
    private final HttpClient client =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @TempDir
    Path dir;

    private McpServerTest.FakeBridge bridge;
    private McpServer server;

    @BeforeEach
    void start() throws Exception {
        bridge = new McpServerTest.FakeBridge();
        server = new McpServer(bridge, dir);
        server.start();
    }

    @AfterEach
    void stop() {
        server.queueEndpointFileForTest = false;
        server.stop();
    }

    private record Answer(int status, JsonNode body, HttpResponse<String> response) {}

    private Answer post(String token, String json, Map<String, String> headers) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(server.url()))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        headers.forEach(b::header);
        HttpResponse<String> r = client.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Answer(r.statusCode(), r.body().isEmpty() ? m.nullNode() : m.readTree(r.body()), r);
    }

    private Answer post(String json) throws Exception {
        return post(server.token(), json, Map.of());
    }

    private HttpRequest get(String token, Map<String, String> headers) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(server.url()))
                .header("Authorization", "Bearer " + token)
                .header("Accept", "text/event-stream")
                .GET();
        headers.forEach(b::header);
        return b.build();
    }

    /** An event stream read on its own thread, one JSON message per event. */
    private final class Events implements AutoCloseable {
        final BlockingQueue<JsonNode> events = new LinkedBlockingQueue<>();
        final InputStream body;
        final HttpResponse<InputStream> response;
        final Thread reader;

        Events(HttpRequest request) throws Exception {
            response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            body = response.body();
            reader = Thread.ofVirtual().start(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (line.startsWith("data: ")) {
                            events.add(m.readTree(line.substring(6)));
                        }
                    }
                } catch (Exception ignored) {
                    // closed by the test or the server
                }
            });
        }

        JsonNode next() throws Exception {
            JsonNode e = events.poll(10, TimeUnit.SECONDS);
            assertNotNull(e, "no event");
            return e;
        }

        @Override
        public void close() throws Exception {
            body.close();
            reader.join(5_000);
        }
    }

    private void awaitStreams(int n) throws InterruptedException {
        Await.until(() -> server.streamCountForTest() == n, n + " event streams open");
        assertEquals(n, server.streamCountForTest());
    }

    // --- finding 14 ------------------------------------------------------------------------------

    /** Finding 14 over HTTP: initialize names a session, and a session's subscriptions reach its own stream only. */
    @Test
    void aSessionsSubscriptionsReachItsOwnStreamOnly() throws Exception {
        Answer init = post("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\","
                + "\"params\":{\"protocolVersion\":\"2025-06-18\"}}");
        String session = init.response().headers().firstValue("Mcp-Session-Id").orElse("");
        assertFalse(session.isEmpty(), "a legacy initialize names a session");
        String file = McpTools.fileUri("/tmp/a.java");
        try (Events mine = new Events(get(server.token(), Map.of("Mcp-Session-Id", session)));
                Events other = new Events(get(server.token(), Map.of()))) {
            awaitStreams(2);
            post(
                    server.token(),
                    "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"resources/subscribe\",\"params\":{\"uri\":\"" + file
                            + "\"}}",
                    Map.of("Mcp-Session-Id", session));
            server.watchForTest(); // the first look only records what is there
            bridge.stamp.incrementAndGet();
            server.watchForTest();
            JsonNode updated = mine.next();
            assertEquals(
                    "notifications/resources/updated", updated.get("method").asText());
            server.rebind(bridge); // a list change, which every stream hears
            assertEquals(
                    "notifications/resources/list_changed",
                    other.next().get("method").asText(),
                    "the other client never heard of the file it did not subscribe to");
        }
    }

    // --- finding 15 ------------------------------------------------------------------------------

    /**
     * MCP review 2026-11-29, finding 15: the stream was opened before its headers were sent, so a client gone by then
     * (the first write fails) left a stream that nothing ended, and the watch ran until {@code stop()}.
     */
    @Test
    void aStreamWhoseClientIsGoneBeforeItStartsIsNotLeftOpen() {
        FakeExchange gone = new FakeExchange("GET", server.token());
        gone.getRequestHeaders().add("Accept", "text/event-stream");
        assertThrows(IOException.class, () -> server.handleForTest(gone));
        assertEquals(0, server.streamCountForTest(), "no stream is left behind");
    }

    // --- finding 19 ------------------------------------------------------------------------------

    /**
     * MCP review 2026-11-29, finding 19: a body that is not a JSON-RPC object (a string, {@code null}, nothing) has no
     * id, so it was answered 202 like a notification; an id with no method got -32601; {@code jsonrpc} was not
     * checked.
     */
    @Test
    void whatIsNotAJsonRpcRequestIsAnInvalidRequest() throws Exception {
        for (String body : List.of(
                "\"tools/list\"",
                "null",
                "",
                "42",
                "{}",
                "{\"jsonrpc\":\"2.0\"}",
                "{\"jsonrpc\":\"2.0\",\"id\":{\"a\":1},\"method\":\"ping\"}",
                "{\"jsonrpc\":\"2.0\",\"method\":7}")) {
            Answer a = post(body);
            assertEquals(200, a.status(), body);
            assertEquals(JsonRpc.INVALID_REQUEST, a.body().at("/error/code").asInt(), body);
            assertTrue(a.body().get("id").isNull(), body);
        }
        for (String body : List.of(
                "{\"id\":3,\"method\":\"ping\"}",
                "{\"jsonrpc\":\"1.0\",\"id\":3,\"method\":\"ping\"}",
                "{\"jsonrpc\":\"2.0\",\"id\":3}")) {
            Answer a = post(body);
            assertEquals(JsonRpc.INVALID_REQUEST, a.body().at("/error/code").asInt(), body);
            assertEquals(3, a.body().get("id").asInt(), body);
        }
        assertEquals(202, post("{\"jsonrpc\":\"2.0\",\"id\":4,\"result\":{}}").status(), "a response the client posts");
        assertEquals(
                202,
                post("{\"jsonrpc\":\"2.0\",\"id\":5,\"error\":{\"code\":1,\"message\":\"x\"}}")
                        .status());
        assertEquals(
                202,
                post("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}")
                        .status());
        assertEquals(
                200, post("{\"jsonrpc\":\"2.0\",\"id\":6,\"method\":\"ping\"}").status());
    }

    /** Finding 19: a GET checks {@code MCP-Protocol-Version} as a POST does. */
    @Test
    void aGetStreamChecksTheProtocolVersionHeaderAsAPostDoes() throws Exception {
        // Read as a stream: a GET let through would never end, so only its status is looked at first.
        HttpResponse<InputStream> future = client.send(
                get(server.token(), Map.of("MCP-Protocol-Version", "2031-01-01")),
                HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = future.body()) {
            assertEquals(400, future.statusCode());
            assertEquals(
                    McpProtocol.UNSUPPORTED_VERSION,
                    m.readTree(body.readAllBytes()).at("/error/code").asInt());
        }
        HttpResponse<InputStream> modern = client.send(
                get(server.token(), Map.of("MCP-Protocol-Version", McpProtocol.MODERN)),
                HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = modern.body()) {
            assertEquals(400, modern.statusCode(), "a GET stream is the legacy transport's");
        }
        assertEquals(0, server.streamCountForTest());
        try (Events ok = new Events(get(server.token(), Map.of("MCP-Protocol-Version", "2025-06-18")))) {
            assertEquals(200, ok.response.statusCode());
            awaitStreams(1);
        }
    }

    // --- finding 20 ------------------------------------------------------------------------------

    /**
     * MCP review 2026-11-29, finding 20: every revision from 2024-11-05 to 2026-07-28 answers an unknown tool with a
     * JSON-RPC error, -32602, not an {@code isError} result; and a {@code resources/read} with no uri is invalid
     * params in both eras (-32002 is the legacy code for a uri that is not there).
     */
    @Test
    void anUnknownToolAndAReadWithNoUriAreInvalidParamsInBothEras() throws Exception {
        JsonNode legacy = post("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\","
                        + "\"params\":{\"name\":\"rm_rf\",\"arguments\":{}}}")
                .body();
        assertEquals(JsonRpc.INVALID_PARAMS, legacy.at("/error/code").asInt(), legacy.toString());
        assertEquals("Unknown tool: rm_rf", legacy.at("/error/message").asText());
        JsonNode modern = post(
                        server.token(),
                        "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{" + META
                                + ",\"name\":\"rm_rf\",\"arguments\":{}}}",
                        Map.of(
                                "MCP-Protocol-Version",
                                McpProtocol.MODERN,
                                "Mcp-Method",
                                "tools/call",
                                "Mcp-Name",
                                "rm_rf"))
                .body();
        assertEquals(JsonRpc.INVALID_PARAMS, modern.at("/error/code").asInt(), modern.toString());

        JsonNode noUri = post("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"resources/read\",\"params\":{}}")
                .body();
        assertEquals(JsonRpc.INVALID_PARAMS, noUri.at("/error/code").asInt(), noUri.toString());
        JsonNode notThere = post("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"resources/read\","
                        + "\"params\":{\"uri\":\"https://example.com/x\"}}")
                .body();
        assertEquals(
                McpProtocol.LEGACY_RESOURCE_NOT_FOUND,
                notThere.at("/error/code").asInt());
    }

    // --- finding 32 ------------------------------------------------------------------------------

    /**
     * MCP review 2026-11-29, finding 32: the endpoint file was rewritten in place, so a reader could see half of it.
     * It is now written beside and moved over the old one: a new file (another inode), owner-only, nothing left over.
     */
    @Test
    @DisabledOnOs(OS.WINDOWS) // no file key there
    void theEndpointFileIsReplacedInOneStepNotRewrittenInPlace() throws Exception {
        Path endpoint = dir.resolve("mcp-endpoint.json");
        Object before =
                Files.readAttributes(endpoint, BasicFileAttributes.class).fileKey();
        assertNotNull(before);
        server.newToken(); // off the FX thread: done when it returns
        assertTrue(Files.readString(endpoint).contains(server.token()));
        assertNotEquals(
                before,
                Files.readAttributes(endpoint, BasicFileAttributes.class).fileKey(),
                "a new file moved into place, not the old one rewritten");
        assertEquals(
                Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
                Files.getPosixFilePermissions(endpoint));
        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(List.of(endpoint), files.toList(), "no temporary file is left behind");
        }
    }

    /**
     * Finding 32: on the FX thread the endpoint file's write is queued, and the old token was refused at once, while
     * the file still named it: a relay refused and reading the file again found the old token again. The old token
     * now holds until the file names the new one; the new one is let in from the start.
     */
    @Test
    void theOldTokenIsRefusedOnlyOnceTheEndpointFileNamesTheNewOne() throws Exception {
        Path endpoint = dir.resolve("mcp-endpoint.json");
        String ping = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}";
        String old = server.token();
        server.queueEndpointFileForTest = true; // as on the FX thread
        CountDownLatch release = new CountDownLatch(1);
        try {
            McpServer.holdEndpointFileForTest(release); // the write has not happened yet
            server.newToken();
            String fresh = server.token();
            assertNotEquals(old, fresh, "the new token is the one to give out at once");
            assertTrue(Files.readString(endpoint).contains(old), "the file still names the old token");
            assertEquals(200, post(old, ping, Map.of()).status(), "so the old token still gets in");
            assertEquals(200, post(fresh, ping, Map.of()).status(), "and so does the new one");
        } finally {
            release.countDown();
        }
        McpServer.awaitEndpointFileForTest();
        assertTrue(Files.readString(endpoint).contains(server.token()));
        assertEquals(401, post(old, ping, Map.of()).status(), "the file names the new token: the old one is out");
        assertEquals(200, post(server.token(), ping, Map.of()).status());
    }

    // --- finding 42 ------------------------------------------------------------------------------

    /**
     * MCP review 2026-11-29, finding 42: a New Token left the event streams the old token opened running. They are
     * closed once the old token is refused; a stream the new token opens is not.
     */
    @Test
    void aNewTokenClosesTheStreamsTheOldOneOpened() throws Exception {
        try (Events old = new Events(get(server.token(), Map.of()))) {
            awaitStreams(1);
            server.newToken();
            old.reader.join(10_000);
            assertFalse(old.reader.isAlive(), "the old token's stream was closed by the server");
            awaitStreams(0);
            try (Events fresh = new Events(get(server.token(), Map.of()))) {
                assertEquals(200, fresh.response.statusCode());
                awaitStreams(1);
            }
        }
    }

    // --- a fake exchange -------------------------------------------------------------------------

    /** An exchange whose client is gone: the response's first write fails. */
    private static final class FakeExchange extends HttpExchange {
        private final Headers request = new Headers();
        private final Headers response = new Headers();
        private final String method;

        FakeExchange(String method, String token) {
            this.method = method;
            request.add("Authorization", "Bearer " + token);
        }

        @Override
        public Headers getRequestHeaders() {
            return request;
        }

        @Override
        public Headers getResponseHeaders() {
            return response;
        }

        @Override
        public URI getRequestURI() {
            return URI.create("/mcp");
        }

        @Override
        public String getRequestMethod() {
            return method;
        }

        @Override
        public HttpContext getHttpContext() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void close() {}

        @Override
        public InputStream getRequestBody() {
            return new ByteArrayInputStream(new byte[0]);
        }

        @Override
        public OutputStream getResponseBody() {
            return new OutputStream() {
                @Override
                public void write(int b) throws IOException {
                    throw new IOException("the client is gone");
                }
            };
        }

        @Override
        public void sendResponseHeaders(int rCode, long responseLength) {}

        @Override
        public InetSocketAddress getRemoteAddress() {
            return new InetSocketAddress("127.0.0.1", 1);
        }

        @Override
        public int getResponseCode() {
            return 200;
        }

        @Override
        public InetSocketAddress getLocalAddress() {
            return new InetSocketAddress("127.0.0.1", 2);
        }

        @Override
        public String getProtocol() {
            return "HTTP/1.1";
        }

        @Override
        public Object getAttribute(String name) {
            return null;
        }

        @Override
        public void setAttribute(String name, Object value) {}

        @Override
        public void setStreams(InputStream i, OutputStream o) {}

        @Override
        public HttpPrincipal getPrincipal() {
            return null;
        }
    }
}
