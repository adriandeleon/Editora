package com.editora.mcp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import com.editora.config.ConfigManager;
import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link McpStdio}, the {@code editora mcp} relay: end to end against a real {@link McpServer} that is stopped and
 * started again (a new port and token) while the relay keeps running, and with a scripted transport for the
 * answers it gives by itself.
 */
class McpStdioTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @TempDir
    Path dir;

    /** The relay on its own thread, fed and read one line at a time, as an agent does. */
    private final class Relay implements AutoCloseable {
        final PipedOutputStream toRelay = new PipedOutputStream();
        final BlockingQueue<String> lines = new ArrayBlockingQueue<>(64);
        final ByteArrayOutputStream err = new ByteArrayOutputStream();
        final Thread thread;
        final McpStdio stdio;

        Relay(McpStdio.Transport transport) throws Exception {
            PipedInputStream in = new PipedInputStream(toRelay, 1 << 16);
            // Not a pipe: a PipedInputStream fails once the thread that wrote last has ended, and the relay
            // writes each answer from the short-lived thread that handled it.
            OutputStream out = new OutputStream() {
                private final ByteArrayOutputStream line = new ByteArrayOutputStream();

                @Override
                public synchronized void write(int b) {
                    if (b == '\n') {
                        lines.add(line.toString(StandardCharsets.UTF_8));
                        line.reset();
                    } else {
                        line.write(b);
                    }
                }
            };
            McpStdio relay = new McpStdio(dir, transport, new PrintStream(err, true, StandardCharsets.UTF_8));
            relay.reconnectMillis = 100;
            stdio = relay;
            thread = Thread.ofVirtual().start(() -> relay.run(in, out));
        }

        /** Sends {@code json} and returns its answer; what the relay tells the client on its own is passed over. */
        JsonNode call(String json) throws Exception {
            send(json);
            while (true) {
                String line = lines.poll(30, TimeUnit.SECONDS);
                assertNotNull(line, "no answer to " + json);
                JsonNode n = mapper.readTree(line);
                if (n.has("id") || !n.has("method")) {
                    return n;
                }
            }
        }

        /** The next line the relay writes, or null when none comes within {@code millis}. */
        JsonNode nextOrNull(long millis) throws Exception {
            String line = lines.poll(millis, TimeUnit.MILLISECONDS);
            return line == null ? null : mapper.readTree(line);
        }

        JsonNode next() throws Exception {
            JsonNode n = nextOrNull(30_000);
            assertNotNull(n, "nothing from the relay");
            return n;
        }

        void send(String json) throws Exception {
            toRelay.write((json + "\n").getBytes(StandardCharsets.UTF_8));
            toRelay.flush();
        }

        @Override
        public void close() throws Exception {
            toRelay.close();
            thread.join(30_000);
        }
    }

    private static String toolCall(int id, String tool) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"tools/call\",\"params\":{\"name\":\"" + tool
                + "\",\"arguments\":{}}}";
    }

    @Test
    void oneSetUpRelayKeepsWorkingWhenTheServerRestartsWithANewPortAndToken() throws Exception {
        McpServer server = new McpServer(new McpServerTest.FakeBridge(), dir);
        server.start();
        McpServer.awaitEndpointFileForTest();
        try (Relay relay = new Relay(McpStdio.httpTransport())) {
            JsonNode init = relay.call(
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2024-11-05\"}}");
            assertEquals("2024-11-05", init.at("/result/protocolVersion").asText());
            relay.send("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"); // answered with nothing
            JsonNode files = relay.call(toolCall(2, "list_open_files"));
            assertEquals(2, files.get("id").asInt(), "the answer to the notification would have come first");
            assertFalse(files.at("/result/isError").asBoolean());
            assertTrue(files.at("/result/content/0/text").asText().contains("/tmp/a.java"), files.toString());

            int oldPort = server.port();
            String oldToken = server.token();
            server.stop();
            McpServer.awaitEndpointFileForTest();
            JsonNode off = relay.call(toolCall(3, "list_open_files"));
            assertTrue(off.at("/result/isError").asBoolean(), off.toString());
            assertTrue(off.at("/result/content/0/text").asText().contains("Editora is not running"), off.toString());

            server = new McpServer(new McpServerTest.FakeBridge(), dir);
            server.start();
            McpServer.awaitEndpointFileForTest();
            assertFalse(server.token().equals(oldToken), "a new token");
            // The relay's notification stream finds the editor again by itself and says its lists changed: waited for,
            // as
            // on a slow machine it came before the next answer and was taken for it.
            Await.until(() -> !relay.lines.isEmpty(), "the relay says the editor is back");
            JsonNode again = relay.call(toolCall(4, "list_open_files"));
            assertFalse(again.at("/result/isError").asBoolean(), again.toString());
            assertTrue(again.at("/result/content/0/text").asText().contains("/tmp/a.java"));

            server.newToken();
            McpServer.awaitEndpointFileForTest();
            JsonNode rotated = relay.call(toolCall(5, "list_open_files"));
            assertFalse(rotated.at("/result/isError").asBoolean(), "a new token needs no new set-up: " + rotated);
            assertTrue(server.port() > 0 && oldPort > 0);
        } finally {
            server.stop();
        }
    }

    @Test
    void anAgentStartedBeforeEditoraStillStartsAndSeesTheTools() throws Exception {
        try (Relay relay = new Relay(McpStdio.httpTransport())) {
            JsonNode init = relay.call("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}");
            assertEquals("editora", init.at("/result/serverInfo/name").asText());
            JsonNode list = relay.call("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}");
            List<String> names = new ArrayList<>();
            list.at("/result/tools").forEach(t -> names.add(t.get("name").asText()));
            assertTrue(names.containsAll(List.of("read_buffer", "edit_buffer", "save_buffer")), names.toString());
            assertEquals(
                    new McpToolCatalog(mapper).listToolsResult().get("tools").size(),
                    names.size(),
                    "the catalog the server serves");
            JsonNode ping = relay.call("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"ping\"}");
            assertTrue(ping.get("result").isObject());
            JsonNode other = relay.call("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"completion/complete\"}");
            assertTrue(other.at("/error/message").asText().contains("Editora is not running"), other.toString());
            String err = relay.err.toString(StandardCharsets.UTF_8);
            assertEquals(1, err.lines().count(), "said once on standard error, not for every message: " + err);
        }
    }

    @Test
    void theTokenIsReadAgainOnceWhenRefusedAndARefusalThatStaysIsSaid() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "first");
        List<String> tokensSent = new ArrayList<>();
        McpStdio.Transport transport = (endpoint, body, headers) -> {
            tokensSent.add(endpoint.token());
            if (tokensSent.size() == 1) {
                writeEndpoint("http://127.0.0.1:4242/mcp", "second"); // New Token, between the read and the call
                return McpStdio.Reply.json(401, new byte[0]);
            }
            if (endpoint.token().equals("second") && tokensSent.size() == 2) {
                return McpStdio.Reply.json(200, "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{}}".getBytes());
            }
            return McpStdio.Reply.json(401, new byte[0]);
        };
        McpStdio relay = new McpStdio(dir, transport, new PrintStream(OutputStream.nullOutputStream()));
        List<Long> pauses = new ArrayList<>();
        relay.refusedPause = pauses::add;
        assertEquals(
                "{}",
                relay.handle("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}")
                        .get("result")
                        .toString());
        assertEquals(List.of("first", "second"), tokensSent);
        assertEquals(List.of(), pauses, "a new token in the file is tried at once");

        JsonNode refused = relay.handle(toolCall(2, "list_tabs"));
        assertTrue(refused.at("/result/isError").asBoolean());
        assertTrue(refused.at("/result/content/0/text").asText().contains("refused the token"), refused.toString());
        assertEquals(3, tokensSent.size(), "a refused token is not sent again");
        assertEquals(List.of(50L, 100L, 200L, 400L), pauses, "the file is read again a few times, under a second");
    }

    /**
     * MCP review 2026-11-29, finding 32: after New Token the relay read the endpoint file once more, so a file still
     * being rewritten (half written, or not yet holding the new token) made the call fail. It reads it again, a few
     * times, for a moment.
     */
    @Test
    void aRefusedTokenIsReadAgainWhileTheEndpointFileIsBeingRewritten() throws Exception {
        String url = "http://127.0.0.1:4242/mcp";
        Path file = dir.resolve(McpStdio.ENDPOINT_FILE);
        for (boolean halfWritten : List.of(true, false)) {
            writeEndpoint(url, "old");
            List<String> tokensSent = new ArrayList<>();
            McpStdio.Transport transport = (endpoint, body, headers) -> {
                tokensSent.add(endpoint.token());
                if (endpoint.token().equals("old")) {
                    if (halfWritten) {
                        Files.writeString(file, "{\"url\":\"" + url + "\",\"tok"); // New Token, mid-write
                    }
                    return McpStdio.Reply.json(401, new byte[0]);
                }
                return McpStdio.Reply.json(
                        200, "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"content\":[]}}".getBytes());
            };
            McpStdio relay = new McpStdio(dir, transport, new PrintStream(OutputStream.nullOutputStream()));
            List<Long> pauses = new ArrayList<>();
            relay.refusedPause = millis -> {
                pauses.add(millis);
                if (pauses.size() == 2) {
                    try {
                        writeEndpoint(url, "new"); // the rewrite is done
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                }
            };
            JsonNode answer = relay.handle(toolCall(1, "list_tabs"));
            assertFalse(answer.at("/result/isError").asBoolean(), halfWritten + ": " + answer);
            assertEquals(List.of("old", "new"), tokensSent, "half written: " + halfWritten);
            assertEquals(2, pauses.size());
        }
    }

    /**
     * MCP review 2026-11-29, finding 33: each line was handled on a thread of its own, so a cancel could reach the
     * editor before the call it cancels, and an unsubscribe before its subscribe. The notifications and the
     * (un)subscriptions now go one after another, and a cancel waits for its call to have been sent.
     */
    @Test
    void aCancelNeverOvertakesItsCallAndSubscriptionsKeepTheirOrder() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        List<String> heard = java.util.Collections.synchronizedList(new ArrayList<>());
        McpStdio.Transport transport = (endpoint, body, headers) -> {
            JsonNode m = mapper.readTree(body);
            String method = m.get("method").asText();
            JsonNode p = m.path("params");
            heard.add(
                    switch (method) {
                        case "tools/call" -> "call " + m.get("id");
                        case "notifications/cancelled" -> "cancel " + p.get("requestId");
                        default -> method + " " + p.path("uri").asText();
                    });
            return m.has("id")
                    ? McpStdio.Reply.json(
                            200, ("{\"jsonrpc\":\"2.0\",\"id\":" + m.get("id") + ",\"result\":{}}").getBytes())
                    : McpStdio.Reply.json(202, new byte[0]);
        };
        int n = 20;
        try (Relay relay = new Relay(transport)) {
            for (int i = 0; i < n; i++) {
                relay.send(toolCall(i, "propose_edit"));
                relay.send("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{\"requestId\":" + i
                        + "}}");
                relay.send("{\"jsonrpc\":\"2.0\",\"id\":\"s" + i
                        + "\",\"method\":\"resources/subscribe\",\"params\":{\"uri\":\"file:///u" + i + "\"}}");
                relay.send("{\"jsonrpc\":\"2.0\",\"id\":\"u" + i
                        + "\",\"method\":\"resources/unsubscribe\",\"params\":{\"uri\":\"file:///u" + i + "\"}}");
            }
            relay.send("{\"jsonrpc\":\"2.0\",\"id\":\"last\",\"method\":\"resources/subscribe\",\"params\":"
                    + "{\"uri\":\"file:///last\"}}");
            while (!relay.next().path("id").asText().equals("last")) {
                // the answers before it; it comes after every message handled in order
            }
            List<String> order = List.copyOf(heard);
            for (int i = 0; i < n; i++) {
                int cancel = order.indexOf("cancel " + i);
                if (cancel >= 0) {
                    int call = order.indexOf("call " + i);
                    assertTrue(call >= 0 && call < cancel, "the cancel of " + i + " overtook its call: " + order);
                }
                int subscribe = order.indexOf("resources/subscribe file:///u" + i);
                int unsubscribe = order.indexOf("resources/unsubscribe file:///u" + i);
                assertTrue(subscribe >= 0 && subscribe < unsubscribe, "subscribe " + i + " then unsubscribe: " + order);
            }
        }
    }

    /**
     * MCP review 2026-11-29, finding 31: a cancel read while the subscription's stream was still opening found no
     * stream to close, and the stream then stayed open until the editor stopped.
     */
    @Test
    void aCancelThatComesWhileTheSubscriptionsStreamOpensStillClosesIt() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        java.util.concurrent.CountDownLatch posting = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch opened = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch streamClosed = new java.util.concurrent.CountDownLatch(1);
        PipedOutputStream editor = new PipedOutputStream();
        PipedInputStream events = new PipedInputStream(editor, 1 << 16) {
            @Override
            public void close() throws IOException {
                streamClosed.countDown();
                super.close();
            }
        };
        McpStdio.Transport transport = (endpoint, body, headers) -> {
            posting.countDown();
            opened.await(); // the editor has not answered yet
            return new McpStdio.Reply(200, "text/event-stream", events);
        };
        try (Relay relay = new Relay(transport)) {
            relay.send(listen("sub-1", "file:///x"));
            assertTrue(posting.await(30, TimeUnit.SECONDS));
            relay.send(
                    "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{\"requestId\":\"sub-1\"}}");
            Await.until(() -> relay.stdio.listenCountForTest() == 0, "the relay has read the cancel");
            opened.countDown(); // now the stream opens
            assertTrue(streamClosed.await(10, TimeUnit.SECONDS), "the stream of a cancelled subscription is closed");
        } finally {
            editor.close();
        }
    }

    /**
     * MCP review 2026-11-29, finding 31: when standard input ended the relay waited up to five minutes for the calls
     * in flight. It cancels them in the editor and returns at once.
     */
    @Test
    void whenStandardInputEndsACallInFlightIsCancelledAndTheRelayReturnsAtOnce() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        java.util.concurrent.CountDownLatch callSent = new java.util.concurrent.CountDownLatch(1);
        List<String> cancels = java.util.Collections.synchronizedList(new ArrayList<>());
        McpStdio.Transport transport = new McpStdio.Transport() {
            @Override
            public McpStdio.Reply post(McpStdio.Endpoint endpoint, byte[] body, Map<String, String> headers)
                    throws IOException {
                cancels.add(mapper.readTree(body).at("/params/requestId").asText());
                return McpStdio.Reply.json(202, new byte[0]);
            }

            @Override
            public McpStdio.Reply post(
                    McpStdio.Endpoint endpoint,
                    byte[] body,
                    Map<String, String> headers,
                    java.time.Duration timeout,
                    Runnable sent)
                    throws IOException, InterruptedException {
                if (!mapper.readTree(body).path("method").asText().equals("tools/call")) {
                    return post(endpoint, body, headers);
                }
                sent.run();
                callSent.countDown();
                new java.util.concurrent.CountDownLatch(1).await(); // the user never answers the proposal
                throw new AssertionError("only an interrupt ends this");
            }
        };
        Relay relay = new Relay(transport);
        relay.send(toolCall(7, "propose_edit"));
        assertTrue(callSent.await(30, TimeUnit.SECONDS));
        relay.toRelay.close(); // the client goes
        relay.thread.join(java.time.Duration.ofSeconds(15));
        assertFalse(relay.thread.isAlive(), "the relay returns within seconds, not after the call's five minutes");
        assertEquals(List.of("7"), cancels, "the editor is told the call is cancelled");
    }

    /**
     * A cancel for a call the editor already has waits until the call is sent, then goes to the editor after it.
     * {@link #aCancelNeverOvertakesItsCallAndSubscriptionsKeepTheirOrder} reaches this path only when the race
     * falls that way, which left the package's line coverage under its floor on some runs (PR #2086's CI).
     */
    @Test
    void aCancelForACallTheEditorAlreadyHasFollowsIt() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        java.util.concurrent.CountDownLatch callSent = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch cancelHeard = new java.util.concurrent.CountDownLatch(1);
        List<String> heard = java.util.Collections.synchronizedList(new ArrayList<>());
        McpStdio.Transport transport = new McpStdio.Transport() {
            @Override
            public McpStdio.Reply post(McpStdio.Endpoint endpoint, byte[] body, Map<String, String> headers)
                    throws IOException {
                heard.add("cancel " + mapper.readTree(body).at("/params/requestId"));
                cancelHeard.countDown();
                return McpStdio.Reply.json(202, new byte[0]);
            }

            @Override
            public McpStdio.Reply post(
                    McpStdio.Endpoint endpoint,
                    byte[] body,
                    Map<String, String> headers,
                    java.time.Duration timeout,
                    Runnable sent)
                    throws IOException, InterruptedException {
                JsonNode m = mapper.readTree(body);
                if (!m.path("method").asText().equals("tools/call")) {
                    return post(endpoint, body, headers);
                }
                heard.add("call " + m.get("id"));
                sent.run();
                callSent.countDown();
                assertTrue(cancelHeard.await(30, TimeUnit.SECONDS), "the cancel reaches the editor");
                return McpStdio.Reply.json(
                        200, ("{\"jsonrpc\":\"2.0\",\"id\":" + m.get("id") + ",\"result\":{}}").getBytes());
            }
        };
        try (Relay relay = new Relay(transport)) {
            relay.send(toolCall(3, "propose_edit"));
            assertTrue(callSent.await(30, TimeUnit.SECONDS));
            relay.send("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{\"requestId\":3}}");
            assertEquals(3, relay.next().path("id").asInt(), "the call's own answer");
            assertEquals(List.of("call 3", "cancel 3"), List.copyOf(heard));
        }
    }

    /**
     * A legacy client's event stream when the editor has no GET stream to give: the relay keeps trying, and the
     * client is not told anything. Only reached by chance before, when a legacy test's relay had not closed yet.
     */
    @Test
    void aLegacyStreamTheEditorCannotGiveIsTriedAgain() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        java.util.concurrent.atomic.AtomicInteger gets = new java.util.concurrent.atomic.AtomicInteger();
        McpStdio.Transport transport = new McpStdio.Transport() {
            @Override
            public McpStdio.Reply post(McpStdio.Endpoint endpoint, byte[] body, Map<String, String> headers) {
                return McpStdio.Reply.json(
                        200,
                        "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"protocolVersion\":\"2025-06-18\"}}".getBytes());
            }

            @Override
            public McpStdio.Reply get(McpStdio.Endpoint endpoint, Map<String, String> headers)
                    throws IOException, InterruptedException {
                gets.incrementAndGet();
                return McpStdio.Transport.super.get(endpoint, headers); // the default: no event stream
            }
        };
        try (Relay relay = new Relay(transport)) {
            relay.call("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":"
                    + "{\"protocolVersion\":\"2025-06-18\"}}");
            Await.until(() -> gets.get() >= 2, "the stream is asked for again after it failed");
            assertNull(relay.nextOrNull(200), "the client hears nothing of it");
        }
    }

    /** MCP review 2026-11-29, finding 31: a legacy GET still waiting for the editor did not end with the relay. */
    @Test
    void aLegacyStreamStillWaitingForTheEditorEndsWithTheRelay() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        java.util.concurrent.CountDownLatch getting = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CompletableFuture<Map<String, String>> streamHeaders =
                new java.util.concurrent.CompletableFuture<>();
        java.util.concurrent.atomic.AtomicReference<@org.jspecify.annotations.Nullable Thread> knownWhenGetting =
                new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<@org.jspecify.annotations.Nullable McpStdio> stdio =
                new java.util.concurrent.atomic.AtomicReference<>();
        McpStdio.Transport transport = new McpStdio.Transport() {
            @Override
            public McpStdio.Reply post(McpStdio.Endpoint endpoint, byte[] body, Map<String, String> headers) {
                return McpStdio.Reply.json(
                        200,
                        "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"protocolVersion\":\"2025-06-18\"}}".getBytes());
            }

            @Override
            public McpStdio.Reply get(McpStdio.Endpoint endpoint, Map<String, String> headers)
                    throws InterruptedException {
                McpStdio s = stdio.get();
                knownWhenGetting.set(s == null ? null : s.legacyThreadForTest());
                streamHeaders.complete(headers);
                getting.countDown();
                new java.util.concurrent.CountDownLatch(1).await(); // the editor never answers
                throw new AssertionError("only an interrupt ends this");
            }
        };
        Relay relay = new Relay(transport);
        stdio.set(relay.stdio);
        relay.call(
                "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\"}}");
        assertTrue(getting.await(30, TimeUnit.SECONDS));
        // Flaked under load (2026-12-03): the thread was stored only once started, so a GET already under way could
        // be unknown to close(), which then interrupted nothing.
        assertSame(
                relay.stdio.legacyThreadForTest(),
                knownWhenGetting.get(),
                "the stream's thread is known to close() before its GET starts");
        assertEquals(
                relay.stdio.sessionId,
                streamHeaders.get(10, TimeUnit.SECONDS).get("Mcp-Session-Id"),
                "the stream carries the relay's session id, so its updates are its own");
        relay.close();
        Thread legacy = relay.stdio.legacyThreadForTest();
        assertNotNull(legacy);
        legacy.join(java.time.Duration.ofSeconds(15));
        assertFalse(legacy.isAlive(), "the GET is given up when the client goes");
    }

    /** MCP review 2026-11-29, finding 31: a legacy stream that opens just after the client went is closed. */
    @Test
    void aLegacyStreamThatOpensAfterTheClientWentIsClosed() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        java.util.concurrent.CountDownLatch getting = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch answer = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch streamClosed = new java.util.concurrent.CountDownLatch(1);
        PipedOutputStream editor = new PipedOutputStream();
        PipedInputStream events = new PipedInputStream(editor, 1 << 16) {
            @Override
            public void close() throws IOException {
                streamClosed.countDown();
                super.close();
            }
        };
        McpStdio.Transport transport = new McpStdio.Transport() {
            @Override
            public McpStdio.Reply post(McpStdio.Endpoint endpoint, byte[] body, Map<String, String> headers) {
                return McpStdio.Reply.json(
                        200,
                        "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"protocolVersion\":\"2025-06-18\"}}".getBytes());
            }

            @Override
            public McpStdio.Reply get(McpStdio.Endpoint endpoint, Map<String, String> headers) {
                getting.countDown();
                boolean waited = false;
                while (!waited) {
                    try {
                        answer.await(); // an answer on its way, which an interrupt does not stop
                        waited = true;
                    } catch (InterruptedException e) {
                        // keep waiting
                    }
                }
                return new McpStdio.Reply(200, "text/event-stream", events);
            }
        };
        try {
            Relay relay = new Relay(transport);
            relay.call("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":"
                    + "{\"protocolVersion\":\"2025-06-18\"}}");
            assertTrue(getting.await(30, TimeUnit.SECONDS));
            relay.close();
            answer.countDown(); // the editor's stream arrives after the client went
            assertTrue(streamClosed.await(10, TimeUnit.SECONDS), "closed, not read until the editor stops");
        } finally {
            editor.close();
        }
    }

    /**
     * MCP review 2026-11-29, finding 34: the integrations start {@code editora mcp} and {@code editora hook} without
     * arguments, so the environment names a development or custom-config instance, as the flags would.
     */
    @Test
    void theEnvironmentNamesADevelopmentOrCustomConfigEditoraAsTheFlagsDo() {
        McpStdio.Options none = new McpStdio.Options(null, false, false);
        Path devDir = ConfigManager.configDirFor(null, true);
        Path usual = ConfigManager.configDirFor(null, false);
        assertEquals(devDir, McpStdio.configDir(none, Map.of(McpStdio.DEV_ENV, "1")));
        assertEquals(devDir, McpStdio.configDir(none, Map.of(McpStdio.DEV_ENV, "TRUE")));
        for (String off : List.of("", "0", "false", "${user_config.editora_dev}")) {
            assertEquals(usual, McpStdio.configDir(none, Map.of(McpStdio.DEV_ENV, off)), off);
        }
        assertEquals(usual, McpStdio.configDir(none, Map.of(McpStdio.CONFIG_DIR_ENV, " ")), "empty is unset");
        Path custom = dir.resolve("custom");
        assertEquals(
                custom.toAbsolutePath().normalize(),
                McpStdio.configDir(none, Map.of(McpStdio.CONFIG_DIR_ENV, custom.toString())));
        Map<String, String> both = Map.of(McpStdio.CONFIG_DIR_ENV, custom.toString(), McpStdio.DEV_ENV, "1");
        assertEquals(devDir, McpStdio.configDir(none, both), "dev wins over the folder variable, as --dev does");
        Path flag = dir.resolve("flag");
        assertEquals(
                flag.toAbsolutePath().normalize(),
                McpStdio.configDir(new McpStdio.Options(flag.toString(), false, false), both),
                "--config-dir wins over both");
        assertEquals(devDir, McpStdio.configDir(new McpStdio.Options(null, true, false), Map.of()));
    }

    @Test
    void theTokenGoesOnlyToALoopbackHttpAddress() throws Exception {
        for (String url : List.of(
                "https://127.0.0.1:4242/mcp",
                "http://example.com:4242/mcp",
                "http://10.0.0.5:4242/mcp",
                "http://127.0.0.1/mcp",
                "http://user@127.0.0.1:4242/mcp",
                "not a url")) {
            writeEndpoint(url, "secret");
            assertNull(McpStdio.readEndpoint(dir, mapper), url);
        }
        writeEndpoint("http://127.0.0.1:4242/mcp", " ");
        assertNull(McpStdio.readEndpoint(dir, mapper), "a blank token");
        Files.writeString(dir.resolve(McpStdio.ENDPOINT_FILE), "{ half written");
        assertNull(McpStdio.readEndpoint(dir, mapper));
        writeEndpoint("http://127.0.0.1:4242/mcp", "secret");
        assertEquals(
                new McpStdio.Endpoint(URI.create("http://127.0.0.1:4242/mcp"), "secret"),
                McpStdio.readEndpoint(dir, mapper));
        assertTrue(McpStdio.isLoopbackHttp(URI.create("http://localhost:9/mcp")));
        assertTrue(McpStdio.isLoopbackHttp(URI.create("http://[::1]:9/mcp")));
    }

    @Test
    void whatIsNotAMessageIsAnsweredAsJsonRpcSays() throws Exception {
        McpStdio relay = new McpStdio(
                dir,
                (e, b, h) -> {
                    throw new AssertionError("nothing is sent");
                },
                new PrintStream(OutputStream.nullOutputStream()));
        assertEquals(
                JsonRpc.PARSE_ERROR, relay.handle("{nope").at("/error/code").asInt());
        JsonNode batch = relay.handle("[{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}]");
        assertEquals(JsonRpc.INVALID_REQUEST, batch.at("/error/code").asInt());
        assertTrue(batch.at("/id").isNull());
        assertNull(relay.handle("{\"jsonrpc\":\"2.0\",\"id\":7,\"result\":{}}"), "a response is not answered");
        assertNull(
                relay.handle("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"),
                "a notification is not answered, sent or not");
    }

    @Test
    void theCommandLineTakesTheConfigFolderAndDevAndNothingElse() {
        assertEquals(new McpStdio.Options(null, false, false), McpStdio.parse(List.of()));
        assertEquals(new McpStdio.Options("/x", false, false), McpStdio.parse(List.of("--config-dir", "/x")));
        assertEquals(new McpStdio.Options("/y", true, false), McpStdio.parse(List.of("--config-dir=/y", "--dev")));
        assertEquals(new McpStdio.Options(null, false, true), McpStdio.parse(List.of("-h")));
        assertThrows(IllegalArgumentException.class, () -> McpStdio.parse(List.of("--config-dir")));
        assertThrows(IllegalArgumentException.class, () -> McpStdio.parse(List.of("--config-dir=")));
        assertThrows(IllegalArgumentException.class, () -> McpStdio.parse(List.of("--port", "1")));
        assertTrue(McpStdio.usage().contains("claude mcp add --scope user editora -- editora mcp"));
        // The entry point: help and a usage error print to standard error and return at once (no relay starts).
        assertEquals(McpStdio.OK, McpStdio.main(List.of("--help")));
        assertEquals(McpStdio.USAGE, McpStdio.main(List.of("--bogus")));
    }

    private static final String META = "\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\","
            + "\"io.modelcontextprotocol/clientCapabilities\":{}}";

    private static String listen(String id, String uri) {
        return "{\"jsonrpc\":\"2.0\",\"id\":\"" + id + "\",\"method\":\"subscriptions/listen\",\"params\":{" + META
                + ",\"notifications\":{\"resourcesListChanged\":true,\"resourceSubscriptions\":[\"" + uri + "\"]}}}";
    }

    private static String subscriptionOf(JsonNode notification) {
        return notification
                .at("/params/_meta/io.modelcontextprotocol~1subscriptionId")
                .asText();
    }

    /**
     * An agent session's relay ({@code editora mcp --root}, docs/ade-sessions.md): the editor answers the calls that
     * name no file about that folder, through a real server; a relay without one is answered by the server's own
     * window, as before. The folder's name is not ASCII, so its header is encoded.
     */
    @Test
    void aRelayWithARootHasTheCallsThatNameNoFileAnsweredAboutItsFolder() throws Exception {
        McpServerTest.FakeBridge folder = new McpServerTest.FakeBridge();
        folder.text = "from the folder";
        McpServerTest.FakeBridge home = new McpServerTest.FakeBridge();
        home.scoped = folder;
        McpServer server = new McpServer(home, dir);
        server.start();
        McpServer.awaitEndpointFileForTest();
        Path root = dir.resolve("wörktree").toAbsolutePath();
        McpStdio scoped = new McpStdio(
                dir, McpStdio.httpTransport(), new PrintStream(OutputStream.nullOutputStream()), root.toString());
        McpStdio plain = new McpStdio(dir, McpStdio.httpTransport(), new PrintStream(OutputStream.nullOutputStream()));
        try {
            JsonNode answer = scoped.handle(toolCall(1, "read_buffer"));
            assertTrue(answer.at("/result/content/0/text").asText().contains("from the folder"), answer.toString());
            assertEquals(List.of(root.normalize()), home.scopes, "scoped to the relay's folder");
            JsonNode homes = plain.handle(toolCall(2, "read_buffer"));
            assertTrue(homes.at("/result/content/0/text").asText().contains("hello"), homes.toString());
            assertEquals(1, home.scopes.size(), "no root, no scope");
        } finally {
            scoped.close();
            plain.close();
            server.stop();
        }
        // An absolute folder on this system: on Windows "/w" has no drive, so is not one, and --root refuses it.
        String w = dir.resolve("w").toAbsolutePath().toString();
        assertEquals(new McpStdio.Options(null, false, false, w), McpStdio.parse(List.of("--root", w)));
        assertEquals(
                new McpStdio.Options("/c", false, false, w),
                McpStdio.parse(List.of("--root=" + w, "--config-dir", "/c")));
        assertThrows(IllegalArgumentException.class, () -> McpStdio.parse(List.of("--root", "relative")));
        assertThrows(IllegalArgumentException.class, () -> McpStdio.parse(List.of("--root")));
        assertThrows(IllegalArgumentException.class, () -> McpStdio.parse(List.of("--root=")));
        assertTrue(McpStdio.usage().contains("--root DIR"));
        assertNull(McpServer.rootOf("relative"));
        assertNull(McpServer.rootOf(" "));
        assertEquals(root.normalize(), McpServer.rootOf(root + "/x/.."));
    }

    @Test
    void theRelaySendsTheHeadersEachEraAsksFor() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        List<Map<String, String>> sent = new ArrayList<>();
        McpStdio.Transport transport = (endpoint, body, headers) -> {
            sent.add(headers);
            String method = mapper.readTree(body).get("method").asText();
            String result = method.equals("initialize") ? "{\"protocolVersion\":\"2025-06-18\"}" : "{}";
            return McpStdio.Reply.json(200, ("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":" + result + "}").getBytes());
        };
        McpStdio relay = new McpStdio(dir, transport, new PrintStream(OutputStream.nullOutputStream()));
        relay.handle("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{" + META
                + ",\"name\":\"read_buffer\",\"arguments\":{}}}");
        assertEquals(
                Map.of("MCP-Protocol-Version", "2026-07-28", "Mcp-Method", "tools/call", "Mcp-Name", "read_buffer"),
                sent.get(0));
        relay.handle(
                "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\"}}");
        // MCP review 2026-11-29, findings 14 and 33: a legacy client is told apart by its session id, so the relay
        // sends one of its own on every legacy request, the handshake included.
        assertEquals(
                Map.of("Mcp-Session-Id", relay.sessionId),
                sent.get(1),
                "the handshake comes before any revision is agreed");
        relay.handle("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/list\"}");
        assertEquals(
                Map.of("MCP-Protocol-Version", "2025-06-18", "Mcp-Session-Id", relay.sessionId),
                sent.get(2),
                "then the one agreed");
        relay.close();
    }

    @Test
    void aSubscriptionThroughTheRelayOutlivesAnEditorRestart() throws Exception {
        McpServerTest.FakeBridge bridge = new McpServerTest.FakeBridge();
        McpServer server = new McpServer(bridge, dir);
        server.start();
        McpServer.awaitEndpointFileForTest();
        String file = McpTools.fileUri("/tmp/a.java");
        try (Relay relay = new Relay(McpStdio.httpTransport())) {
            relay.send(listen("sub-1", file));
            JsonNode ack = relay.next();
            assertEquals(
                    "notifications/subscriptions/acknowledged",
                    ack.get("method").asText());
            assertEquals("sub-1", subscriptionOf(ack));
            awaitStreams(server, 1);
            server.watchForTest();
            bridge.stamp.incrementAndGet();
            server.watchForTest();
            JsonNode updated = relay.next();
            assertEquals(
                    "notifications/resources/updated", updated.get("method").asText());
            assertEquals("sub-1", subscriptionOf(updated));

            server.stop(); // its goodbye is not passed on: the relay keeps the subscription
            McpServer.awaitEndpointFileForTest();
            assertEquals(null, relay.nextOrNull(500), "the client is not told the subscription ended");

            McpServerTest.FakeBridge bridge2 = new McpServerTest.FakeBridge();
            server = new McpServer(bridge2, dir); // a new port and token
            server.start();
            McpServer.awaitEndpointFileForTest();
            List<String> after = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                JsonNode n = relay.next();
                assertEquals("sub-1", subscriptionOf(n), n.toString());
                after.add(n.get("method").asText());
            }
            assertEquals(
                    List.of("notifications/resources/list_changed", "notifications/resources/updated"),
                    after,
                    "back: the list and the watched file may have changed while it was away");
            awaitStreams(server, 1);
            server.watchForTest();
            bridge2.stamp.incrementAndGet();
            server.watchForTest();
            assertEquals(
                    "notifications/resources/updated",
                    relay.next().get("method").asText());

            relay.send(
                    "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{\"requestId\":\"sub-1\"}}");
            // The relay reads the cancel on a thread of its own: until it has, a write the server makes is passed
            // on, as it should be (it was sent before the cancel was read). So wait for the cancel to take effect.
            Await.until(() -> relay.stdio.listenCountForTest() == 0, "the relay has read the cancel");
            // The relay closes its stream; the server notices at a write that fails, so give it some.
            McpServer restarted = server;
            Await.until(
                    () -> {
                        restarted.rebind(bridge2); // a write, which fails once the stream is gone
                        return restarted.streamCountForTest() == 0;
                    },
                    "the server drops the closed stream");
            assertEquals(0, server.streamCountForTest(), "cancelled: the relay no longer listens");
            assertEquals(null, relay.nextOrNull(300), "and nothing more reaches the client");
        } finally {
            server.stop();
        }
    }

    /**
     * The race behind a rerun pass of {@link #aSubscriptionThroughTheRelayOutlivesAnEditorRestart} (CI run
     * 46288468313): the test wrote the cancel to the relay's input and at once made the server write, and when the
     * relay had not read the cancel yet that write reached the client. Here the cancel is held back, which is the
     * same as the relay not having read it, so the order is certain.
     */
    @Test
    void aWriteTheEditorMakesBeforeTheRelayReadsTheCancelStillReachesTheClient() throws Exception {
        McpServerTest.FakeBridge bridge = new McpServerTest.FakeBridge();
        McpServer server = new McpServer(bridge, dir);
        server.start();
        McpServer.awaitEndpointFileForTest();
        try (Relay relay = new Relay(McpStdio.httpTransport())) {
            relay.send(listen("sub-1", McpTools.fileUri("/tmp/a.java")));
            assertEquals(
                    "notifications/subscriptions/acknowledged",
                    relay.next().get("method").asText());
            awaitStreams(server, 1);

            server.rebind(bridge); // the cancel is still on its way: this write is passed on
            JsonNode early = relay.next();
            assertEquals(
                    "notifications/resources/list_changed", early.get("method").asText());
            assertEquals("sub-1", subscriptionOf(early));

            relay.send(
                    "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{\"requestId\":\"sub-1\"}}");
            Await.until(() -> relay.stdio.listenCountForTest() == 0, "the relay has read the cancel");
            server.rebind(bridge); // read: nothing of the subscription reaches the client any more
            assertEquals(null, relay.nextOrNull(300), "nothing after the cancel was read");
        } finally {
            server.stop();
        }
    }

    @Test
    void aSubscriptionOpenedBeforeEditoraIsAcknowledgedAndPicksUpWhenItStarts() throws Exception {
        String file = McpTools.fileUri("/tmp/a.java");
        McpServer server = null;
        try (Relay relay = new Relay(McpStdio.httpTransport())) {
            JsonNode discover = relay.call(
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"server/discover\",\"params\":{" + META + "}}");
            assertEquals("complete", discover.at("/result/resultType").asText(), "answered here, as Editora would");
            assertTrue(discover.at("/result/ttlMs").isNumber());
            relay.send(listen("early", file));
            JsonNode ack = relay.next();
            assertEquals(
                    "notifications/subscriptions/acknowledged",
                    ack.get("method").asText());
            assertEquals(
                    file,
                    ack.at("/params/notifications/resourceSubscriptions/0").asText());

            server = new McpServer(new McpServerTest.FakeBridge(), dir);
            server.start();
            McpServer.awaitEndpointFileForTest();
            assertEquals(
                    "notifications/resources/list_changed",
                    relay.next().get("method").asText());
            assertEquals(
                    "notifications/resources/updated",
                    relay.next().get("method").asText());
            awaitStreams(server, 1);
            assertEquals(null, relay.nextOrNull(300), "and only one acknowledgement");
        } finally {
            if (server != null) {
                server.stop();
            }
        }
    }

    @Test
    void aLegacyClientGetsItsNotificationsThroughTheRelay() throws Exception {
        McpServerTest.FakeBridge bridge = new McpServerTest.FakeBridge();
        McpServer server = new McpServer(bridge, dir);
        server.start();
        McpServer.awaitEndpointFileForTest();
        String file = McpTools.fileUri("/tmp/a.java");
        try (Relay relay = new Relay(McpStdio.httpTransport())) {
            JsonNode init = relay.call("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":"
                    + "{\"protocolVersion\":\"2025-11-25\"}}");
            assertEquals("2025-11-25", init.at("/result/protocolVersion").asText());
            assertTrue(relay.call("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"resources/subscribe\",\"params\":"
                            + "{\"uri\":\"" + file + "\"}}")
                    .get("result")
                    .isObject());
            awaitStreams(server, 1); // the relay's GET stream
            server.watchForTest();
            bridge.stamp.incrementAndGet();
            server.watchForTest();
            JsonNode updated = relay.next();
            assertEquals(
                    "notifications/resources/updated", updated.get("method").asText());
            assertEquals(file, updated.at("/params/uri").asText());
        } finally {
            server.stop();
        }
    }

    @Test
    void withNoEditorEachMethodGetsTheAnswerItsEraExpects() throws Exception {
        McpStdio relay = new McpStdio(
                dir,
                (e, b, h) -> {
                    throw new AssertionError("no endpoint file: nothing is sent");
                },
                new PrintStream(OutputStream.nullOutputStream()));
        assertEquals(
                0,
                relay.handle("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"resources/list\",\"params\":{" + META + "}}")
                        .at("/result/resources")
                        .size());
        JsonNode modern = relay.handle(
                "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"resources/templates/list\",\"params\":{" + META + "}}");
        assertEquals("complete", modern.at("/result/resultType").asText());
        assertTrue(modern.at("/result/resourceTemplates").isArray());
        for (String method : List.of("ping", "resources/subscribe", "resources/unsubscribe")) {
            JsonNode a = relay.handle(
                    "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"" + method + "\",\"params\":{\"uri\":\"file:///x\"}}");
            assertTrue(a.get("result").isObject(), method);
            assertFalse(a.get("result").has("resultType"), "a legacy answer stays legacy: " + method);
        }
        assertEquals(
                McpProtocol.LEGACY_RESOURCE_NOT_FOUND,
                relay.handle(
                                "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"resources/read\",\"params\":{\"uri\":\"file:///x\"}}")
                        .at("/error/code")
                        .asInt());
        assertEquals(
                JsonRpc.INVALID_PARAMS,
                relay.handle("{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"resources/read\",\"params\":{" + META
                                + ",\"uri\":\"file:///x\"}}")
                        .at("/error/code")
                        .asInt(),
                "the modern code for a missing resource");
        relay.close();
    }

    @Test
    void anEditorThatFailsOrAnswersGarbageIsSaidSo() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        String[] mode = {"io"};
        McpStdio.Transport transport = (endpoint, body, headers) -> switch (mode[0]) {
            case "io" -> throw new IOException("connection refused");
            case "500" -> McpStdio.Reply.json(500, new byte[0]);
            case "garbage" -> McpStdio.Reply.json(200, "<html>".getBytes());
            case "events" ->
                new McpStdio.Reply(
                        200,
                        "text/event-stream",
                        new ByteArrayInputStream(
                                ("data: {\"jsonrpc\":\"2.0\",\"method\":\"notifications/progress\"}\n\n"
                                                + ": keep-alive\n\ndata: {\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{}}\n\n")
                                        .getBytes()));
            default -> throw new AssertionError(mode[0]);
        };
        McpStdio relay = new McpStdio(dir, transport, new PrintStream(OutputStream.nullOutputStream()));
        for (String m : List.of("io", "500")) {
            mode[0] = m;
            JsonNode a = relay.handle(toolCall(1, "list_tabs"));
            assertTrue(a.at("/result/content/0/text").asText().contains("not running"), m + ": " + a);
        }
        mode[0] = "garbage";
        assertEquals(
                JsonRpc.INTERNAL_ERROR,
                relay.handle(toolCall(1, "list_tabs")).at("/error/code").asInt());
        mode[0] = "events";
        List<ObjectNode> answers = new ArrayList<>();
        relay.handle(toolCall(1, "list_tabs"), answers::add);
        assertEquals(2, answers.size(), "each event of a streamed answer, in order: " + answers);
        assertEquals("notifications/progress", answers.get(0).get("method").asText());
        assertEquals(1, answers.get(1).get("id").asInt());
        relay.close();
    }

    @Test
    void aSubscriptionTheEditorRefusesIsAnsweredWithItsError() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        McpStdio relay = new McpStdio(
                dir,
                (e, b, h) -> McpStdio.Reply.json(
                        400,
                        "{\"jsonrpc\":\"2.0\",\"id\":\"s\",\"error\":{\"code\":-32020,\"message\":\"no\"}}".getBytes()),
                new PrintStream(OutputStream.nullOutputStream()));
        JsonNode a = relay.handle(listen("s", "file:///x"));
        assertEquals(-32020, a.at("/error/code").asInt(), a.toString());
        relay.close();
    }

    @Test
    void aLegacyClientsSubscriptionsAreRepeatedWhenTheEditorComesBack() throws Exception {
        McpServerTest.FakeBridge bridge = new McpServerTest.FakeBridge();
        McpServer server = new McpServer(bridge, dir);
        server.start();
        McpServer.awaitEndpointFileForTest();
        String file = McpTools.fileUri("/tmp/a.java");
        try (Relay relay = new Relay(McpStdio.httpTransport())) {
            relay.call(
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\"}}");
            relay.call("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"resources/subscribe\",\"params\":{\"uri\":\"" + file
                    + "\"}}");
            relay.call(
                    "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"resources/subscribe\",\"params\":{\"uri\":\"file:///gone\"}}");
            relay.call(
                    "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"resources/unsubscribe\",\"params\":{\"uri\":\"file:///gone\"}}");
            awaitStreams(server, 1);
            server.stop();
            McpServer.awaitEndpointFileForTest();

            McpServerTest.FakeBridge bridge2 = new McpServerTest.FakeBridge();
            server = new McpServer(bridge2, dir);
            server.start();
            McpServer.awaitEndpointFileForTest();
            assertEquals(
                    "notifications/resources/list_changed",
                    relay.next().get("method").asText());
            JsonNode updated = relay.next();
            assertEquals(
                    "notifications/resources/updated", updated.get("method").asText());
            assertEquals(file, updated.at("/params/uri").asText(), "only what is still subscribed");
            awaitStreams(server, 1);
            server.watchForTest();
            bridge2.stamp.incrementAndGet();
            server.watchForTest();
            JsonNode fromNewServer = relay.next();
            assertEquals(file, fromNewServer.at("/params/uri").asText(), "the subscription was repeated to it");
        } finally {
            server.stop();
        }
    }

    private static void awaitStreams(McpServer server, int n) throws InterruptedException {
        Await.until(() -> server.streamCountForTest() == n, n + " event streams open");
        assertEquals(n, server.streamCountForTest());
    }

    @Test
    void nothingOfACancelledSubscriptionReachesTheClientEvenWhenTheStreamStillHasEvents() throws Exception {
        writeEndpoint("http://127.0.0.1:4242/mcp", "t");
        PipedOutputStream editor = new PipedOutputStream();
        java.util.concurrent.CountDownLatch cancelled = new java.util.concurrent.CountDownLatch(1);
        // A stream whose close does not stop it, as a Windows socket still hands over events it has buffered.
        PipedInputStream events = new PipedInputStream(editor, 1 << 16) {
            @Override
            public void close() {
                cancelled.countDown();
            }
        };
        McpStdio.Transport transport =
                (endpoint, body, headers) -> new McpStdio.Reply(200, "text/event-stream", events);
        try (Relay relay = new Relay(transport)) {
            relay.send(listen("sub-1", "file:///x"));
            editor.write(("data: {\"jsonrpc\":\"2.0\",\"method\":\"notifications/subscriptions/acknowledged\","
                            + "\"params\":{\"_meta\":{\"io.modelcontextprotocol/subscriptionId\":\"sub-1\"}}}\n\n")
                    .getBytes(StandardCharsets.UTF_8));
            editor.flush();
            assertEquals("sub-1", subscriptionOf(relay.next()));
            relay.send(
                    "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{\"requestId\":\"sub-1\"}}");
            assertTrue(cancelled.await(30, TimeUnit.SECONDS), "the relay closes the stream it cancels");
            editor.write(("data: {\"jsonrpc\":\"2.0\",\"method\":\"notifications/resources/list_changed\","
                            + "\"params\":{\"_meta\":{\"io.modelcontextprotocol/subscriptionId\":\"sub-1\"}}}\n\n")
                    .getBytes(StandardCharsets.UTF_8));
            editor.close();
            assertNull(relay.nextOrNull(500), "cancelled: the event still in the stream is not passed on");
        }
    }

    private void writeEndpoint(String url, String token) throws IOException {
        Files.writeString(
                dir.resolve(McpStdio.ENDPOINT_FILE),
                mapper.createObjectNode().put("url", url).put("token", token).toString());
    }
}
