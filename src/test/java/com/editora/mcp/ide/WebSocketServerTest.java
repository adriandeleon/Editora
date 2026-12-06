package com.editora.mcp.ide;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link WebSocketServer}'s hygiene, with a raw socket for a client: an upgrade from a web page is refused, a client
 * that never upgrades is dropped, the number of clients is capped, a frame length with its top bit set is refused, and
 * {@link WebSocketServer#close} really closes the clients' sockets.
 */
class WebSocketServerTest {

    /** How long a client in these tests waits for an answer before the test fails. */
    private static final int CLIENT_TIMEOUT_MILLIS = 10_000;

    private final LinkedBlockingQueue<String> received = new LinkedBlockingQueue<>();

    private WebSocketServer server(int maxConnections, int handshakeTimeoutMillis) throws IOException {
        return new WebSocketServer(
                0,
                h -> true,
                WebSocketServer.onMessage((c, text) -> received.add(text)),
                maxConnections,
                handshakeTimeoutMillis);
    }

    private static Socket socket(int port) throws IOException {
        Socket s = new Socket(InetAddress.getLoopbackAddress(), port);
        s.setSoTimeout(CLIENT_TIMEOUT_MILLIS); // a read the server never answers fails the test, not hangs it
        return s;
    }

    /** Sends an upgrade request with {@code extraHeaders} and returns the answer's status line. */
    private static String upgrade(Socket s, String extraHeaders) throws IOException {
        OutputStream out = s.getOutputStream();
        out.write(("GET / HTTP/1.1\r\nHost: 127.0.0.1\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                        + "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\nSec-WebSocket-Version: 13\r\n"
                        + extraHeaders + "\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        out.flush();
        InputStream in = s.getInputStream();
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        while (!head.toString(StandardCharsets.US_ASCII).endsWith("\r\n\r\n")) {
            int b = in.read();
            if (b < 0) {
                break;
            }
            head.write(b);
        }
        String text = head.toString(StandardCharsets.US_ASCII);
        return text.contains("\r\n") ? text.substring(0, text.indexOf("\r\n")) : text;
    }

    /** Reads one close frame the server sent and returns its status code. */
    private static int readClose(InputStream in) throws IOException {
        byte[] head = in.readNBytes(2);
        assertEquals(2, head.length, "a frame arrived");
        assertEquals(0x88, head[0] & 0xFF, "a close frame, final");
        assertEquals(2, head[1] & 0xFF, "unmasked, a status code only");
        byte[] code = in.readNBytes(2);
        return ((code[0] & 0xFF) << 8) | (code[1] & 0xFF);
    }

    /**
     * Regression: the upgrade had no Origin check. Not exploitable (a browser cannot send Claude Code's token header),
     * but a web page's upgrade is refused anyway; one from a loopback page, or with no Origin, is not.
     */
    @Test
    void anUpgradeFromAWebPageIsRefused() throws Exception {
        try (WebSocketServer ws = server(4, 10_000)) {
            try (Socket s = socket(ws.port())) {
                assertEquals("HTTP/1.1 403 Forbidden", upgrade(s, "Origin: https://evil.example\r\n"));
            }
            try (Socket s = socket(ws.port())) {
                assertEquals("HTTP/1.1 101 Switching Protocols", upgrade(s, "Origin: http://localhost:5173\r\n"));
            }
            try (Socket s = socket(ws.port())) {
                assertEquals("HTTP/1.1 101 Switching Protocols", upgrade(s, ""));
            }
        }
        assertTrue(WebSocketServer.originAllowed(null), "Claude Code sends none");
        assertTrue(WebSocketServer.originAllowed("http://127.0.0.1:8080"));
        assertTrue(WebSocketServer.originAllowed("http://[::1]:8080"));
        assertTrue(WebSocketServer.originAllowed("http://app.localhost"));
        assertFalse(WebSocketServer.originAllowed("null"), "a sandboxed page or a file");
        assertFalse(WebSocketServer.originAllowed("http://127.0.0.1.evil.example"));
        assertFalse(WebSocketServer.originAllowed("http://localhost.evil.example"));
        assertFalse(WebSocketServer.originAllowed("not a url at all"));
    }

    /** Regression: {@code close()} sent 1001 but left the sockets open, so the clients and their threads lived on. */
    @Test
    void closeClosesTheClientsSockets() throws Exception {
        WebSocketServer ws = server(4, 10_000);
        try (Socket s = socket(ws.port())) {
            assertEquals("HTTP/1.1 101 Switching Protocols", upgrade(s, ""));
            Await.until(() -> ws.connections().size() == 1, "the connection is served");
            ws.close();
            InputStream in = s.getInputStream();
            assertEquals(1001, readClose(in), "going away");
            assertEquals(-1, in.read(), "and the socket is closed");
            Await.until(() -> ws.connections().isEmpty(), "the connection is gone");
        } finally {
            ws.close();
        }
    }

    /**
     * Regression ({@link #closeClosesTheClientsSockets} flaked about 1 run in 1,500): a connection's thread stopped
     * reading as soon as {@code close()} had cleared {@code running}, and closed its socket while {@code close()} was
     * still to send that client its 1001, so the client got no close frame, or half of one. Here {@code close()} is
     * held just before its 1001 (the test holds the connection's frame lock) while the connection's thread goes on
     * from its upgrade: it must keep reading, so the 1001 still arrives whole.
     */
    @Test
    void aConnectionKeepsReadingUntilCloseHasSaidGoodbye() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<@org.jspecify.annotations.Nullable Thread> served =
                new java.util.concurrent.atomic.AtomicReference<>();
        WebSocketServer ws = server(4, 10_000);
        ws.upgradedForTest = () -> {
            served.set(Thread.currentThread());
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        try (Socket s = socket(ws.port())) {
            assertEquals("HTTP/1.1 101 Switching Protocols", upgrade(s, ""));
            WebSocketServer.Connection c = ws.connections().get(0);
            Thread closer;
            synchronized (c) { // close() stops in c.close(1001), with running already cleared
                closer = Thread.ofPlatform().start(ws::close);
                Await.until(() -> closer.getState() == Thread.State.BLOCKED, "close() is about to say goodbye");
                release.countDown(); // the connection's thread goes on from its upgrade, with the server stopping
                Thread t = served.get();
                assertNotNull(t);
                Await.until(
                        () -> !t.isAlive() || reading(t),
                        "the connection's thread has either ended or is reading its next frame");
                assertTrue(t.isAlive(), "the connection's thread did not end before its 1001 went out");
            }
            closer.join(10_000);
            InputStream in = s.getInputStream();
            assertEquals(1001, readClose(in), "going away, whole");
            assertEquals(-1, in.read(), "and then the socket is closed");
            Await.until(() -> ws.connections().isEmpty(), "the connection is gone");
        } finally {
            release.countDown();
            ws.close();
        }
    }

    /** Whether {@code t} is in {@code readMessages}, waiting on its socket. */
    private static boolean reading(Thread t) {
        StackTraceElement[] stack = t.getStackTrace();
        boolean inLoop = false;
        boolean onSocket = false;
        for (StackTraceElement f : stack) {
            inLoop |= f.getMethodName().equals("readMessages");
            onSocket |= f.getClassName().contains("Socket");
        }
        return inLoop && onSocket;
    }

    /** Regression: the upgrade request had no read timeout, so a client that never sent one held a thread forever. */
    @Test
    void aClientThatNeverUpgradesIsDropped() throws Exception {
        try (WebSocketServer ws = server(4, 200);
                Socket s = socket(ws.port())) {
            assertEquals(-1, s.getInputStream().read(), "closed once the handshake time is up");
        }
    }

    /** Regression: each connection got a thread of its own without limit. One past the cap is closed at once. */
    @Test
    void clientsPastTheCapAreClosedAtOnce() throws Exception {
        try (WebSocketServer ws = server(2, 10_000)) {
            List<Socket> held = new ArrayList<>();
            try {
                for (int i = 0; i < 2; i++) {
                    Socket s = socket(ws.port());
                    held.add(s);
                    assertEquals("HTTP/1.1 101 Switching Protocols", upgrade(s, ""));
                }
                try (Socket third = socket(ws.port())) {
                    assertEquals(-1, third.getInputStream().read(), "no thread, no answer: closed");
                }
                held.remove(0).close(); // a slot comes free once a client goes
                Await.until(
                        () -> {
                            try (Socket again = socket(ws.port())) {
                                return upgrade(again, "").equals("HTTP/1.1 101 Switching Protocols");
                            } catch (IOException e) {
                                return false;
                            }
                        },
                        "a new client is served once one has gone");
            } finally {
                for (Socket s : held) {
                    s.close();
                }
            }
        }
    }

    /**
     * Regression: a 64-bit frame length with its top bit set is negative as a long, so it passed the size cap. It is a
     * protocol error (RFC 6455 5.2): the connection is closed with 1002.
     */
    @Test
    void aFrameLengthWithItsTopBitSetIsRefused() throws Exception {
        try (WebSocketServer ws = server(4, 10_000);
                Socket s = socket(ws.port())) {
            assertEquals("HTTP/1.1 101 Switching Protocols", upgrade(s, ""));
            OutputStream out = s.getOutputStream();
            out.write(new byte[] {(byte) 0x81, (byte) (0x80 | 127), (byte) 0x80, 0, 0, 0, 0, 0, 0, 0, 1, 2, 3, 4});
            out.flush();
            InputStream in = s.getInputStream();
            assertEquals(1002, readClose(in), "a protocol error");
            assertEquals(-1, in.read(), "and the connection ends");
            assertArrayEquals(new Object[0], received.toArray(), "no message was let through");
        }
    }

    /**
     * A client that goes in the middle of a frame's extended length: the connection ends, is no longer listed, and no
     * message is passed on. No other test sets out to reach {@code readByte}'s end-of-stream failure.
     */
    @Test
    void aClientThatGoesInsideAFrameHeaderIsDropped() throws Exception {
        try (WebSocketServer ws = server(4, 10_000);
                Socket s = socket(ws.port())) {
            assertEquals("HTTP/1.1 101 Switching Protocols", upgrade(s, ""));
            OutputStream out = s.getOutputStream();
            out.write(new byte[] {(byte) 0x81, (byte) (0x80 | 126), 0}); // one of the two length bytes
            out.flush();
            s.shutdownOutput();
            assertEquals(-1, s.getInputStream().read(), "the server ends the connection");
            Await.until(() -> ws.connections().isEmpty(), "the connection is no longer listed");
            assertArrayEquals(new Object[0], received.toArray(), "no message was let through");
        }
    }

    /**
     * A handler that closes its connection while handling a message: the server reads no further frame from it and
     * ends it. Before, only {@link #closeClosesTheClientsSockets} could reach this, and only when the server closed
     * between two of a client's frames, so the package's line coverage went up and down between runs (PR #2086's CI).
     */
    @Test
    void aConnectionItsHandlerClosedReadsNoFurther() throws Exception {
        try (WebSocketServer ws = new WebSocketServer(
                        0,
                        h -> true,
                        WebSocketServer.onMessage((c, text) -> {
                            received.add(text);
                            c.close(1000);
                        }),
                        4,
                        10_000);
                Socket s = socket(ws.port())) {
            assertEquals("HTTP/1.1 101 Switching Protocols", upgrade(s, ""));
            OutputStream out = s.getOutputStream();
            byte[] bye = {(byte) 0x81, (byte) 0x83, 0, 0, 0, 0, 'b', 'y', 'e'}; // masked with zeros: as is
            out.write(bye);
            out.write(bye); // sent before the server could close: never read
            out.flush();
            InputStream in = s.getInputStream();
            assertEquals(1000, readClose(in), "the handler's close");
            assertEquals(-1, in.read(), "and the connection ends");
            Await.until(() -> ws.connections().isEmpty(), "the connection is no longer listed");
            assertArrayEquals(new Object[] {"bye"}, received.toArray(), "the second frame was not read");
        }
    }

    /**
     * Regression: the connection was added to {@link WebSocketServer#connections} only after the {@code 101} had gone
     * out, so a client that acted the moment its upgrade completed (Claude Code's first selection) found the server
     * with no connection, and what it caused was never sent ({@code ClaudeIdeWindowFxTest} flaked on this). Here the
     * connection's thread is held right after the {@code 101}: the connection must already be listed, and a message
     * sent to it then must reach the client.
     */
    @Test
    void aConnectionIsListedBeforeTheClientSeesItsUpgrade() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        try (WebSocketServer ws = server(4, 10_000);
                Socket s = socket(ws.port())) {
            ws.upgradedForTest = () -> {
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            };
            try {
                assertEquals("HTTP/1.1 101 Switching Protocols", upgrade(s, ""));
                List<WebSocketServer.Connection> listed = ws.connections();
                assertEquals(1, listed.size(), "listed by the time the client has its 101");
                assertTrue(listed.get(0).send("hello"), "and a message can be sent to it");
                InputStream in = s.getInputStream();
                byte[] head = in.readNBytes(2);
                assertEquals(0x81, head[0] & 0xFF, "a final text frame");
                assertEquals("hello", new String(in.readNBytes(head[1] & 0x7F), StandardCharsets.UTF_8));
            } finally {
                release.countDown();
            }
        }
    }
}
