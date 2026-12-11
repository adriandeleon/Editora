package com.editora.browser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The DevTools pipe's framing, with no browser: each message ends with a NUL byte, a message may come in several reads
 * (a screencast frame) and several in one, a character's bytes may be split between reads, and the pipe's end closes
 * the connection.
 */
class CdpPipeTest {

    private static final Duration WAIT = Duration.ofSeconds(10);

    @Test
    void messagesAreCutAtEachNulWhateverTheReads() {
        List<String> got = new ArrayList<>();
        CdpPipe.Messages m = new CdpPipe.Messages();
        byte[] all = "{\"a\":1}\0{\"b\":\"é€\"}\0{\"c\":3".getBytes(StandardCharsets.UTF_8);
        // one byte at a time: every split, the euro sign's three bytes included
        for (byte b : all) {
            m.add(new byte[] {b}, 1, got::add);
        }
        assertEquals(List.of("{\"a\":1}", "{\"b\":\"é€\"}"), got, "the third is not whole yet");
        m.add(new byte[] {'}', 0, '{', 0}, 4, got::add);
        assertEquals(List.of("{\"a\":1}", "{\"b\":\"é€\"}", "{\"c\":3}", "{"), got);

        List<String> many = new ArrayList<>();
        byte[] two = "x\0y\0".getBytes(StandardCharsets.UTF_8);
        new CdpPipe.Messages().add(two, two.length, many::add);
        assertEquals(List.of("x", "y"), many, "two in one read");
    }

    @Test
    void aCallGoesOutWithItsNulAndItsAnswerComesBack() throws Exception {
        PipedInputStream browserReads = new PipedInputStream(1 << 16);
        PipedOutputStream toBrowser = new PipedOutputStream(browserReads);
        PipedOutputStream browserWrites = new PipedOutputStream();
        PipedInputStream fromBrowser = new PipedInputStream(browserWrites, 1 << 16);
        CdpConnection cdp = CdpPipe.connect(toBrowser, fromBrowser, WAIT);

        CompletableFuture<JsonNode> version = cdp.call(null, "Browser.getVersion", null);
        String sent = readMessage(browserReads);
        assertEquals("{\"id\":1,\"method\":\"Browser.getVersion\",\"params\":{}}", sent);

        String frame = "x".repeat(200_000); // longer than one read
        browserWrites.write(
                ("{\"id\":1,\"result\":{\"product\":\"" + frame + "\"}}\0").getBytes(StandardCharsets.UTF_8));
        browserWrites.flush();
        assertEquals(frame, version.get(10, TimeUnit.SECONDS).path("product").asText());

        browserWrites.close(); // the browser ended
        Await.closed(cdp);
        CompletableFuture<JsonNode> after = cdp.call(null, "Browser.close", null);
        ExecutionException failed = assertThrows(ExecutionException.class, () -> after.get(10, TimeUnit.SECONDS));
        assertInstanceOf(CdpConnection.Closed.class, failed.getCause(), "a call after the end fails at once");
    }

    @Test
    void closingTheConnectionClosesEditorasEndSoTheBrowserReadsItsEnd() throws Exception {
        PipedInputStream browserReads = new PipedInputStream(1 << 16);
        PipedOutputStream toBrowser = new PipedOutputStream(browserReads);
        PipedOutputStream browserWrites = new PipedOutputStream();
        PipedInputStream fromBrowser = new PipedInputStream(browserWrites, 1 << 16);
        CdpConnection cdp = CdpPipe.connect(toBrowser, fromBrowser, WAIT);

        cdp.close();
        ByteArrayOutputStream rest = new ByteArrayOutputStream();
        browserReads.transferTo(rest); // ends: the writing end closed
        assertEquals(0, rest.size());
        browserWrites.close();
        Await.closed(cdp);
        assertTrue(cdp.isClosed());
    }

    @Test
    void aPipeThatFailsClosesTheConnectionWithWhy() throws Exception {
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("Broken pipe");
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                throw new IOException("Broken pipe");
            }
        };
        CdpConnection cdp = CdpPipe.connect(OutputStream.nullOutputStream(), broken, WAIT);
        CompletableFuture<String> why = new CompletableFuture<>();
        cdp.onClose(why::complete);
        assertTrue(why.get(10, TimeUnit.SECONDS).contains("Broken pipe"), "the reason is kept for the log");
        cdp.close(); // twice is harmless
        cdp.close();
    }

    private static String readMessage(PipedInputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) > 0) {
            out.write(b);
        }
        assertEquals(0, b, "ended by a NUL");
        return out.toString(StandardCharsets.UTF_8);
    }

    /** Waits for a connection to close. */
    private static final class Await {
        static void closed(CdpConnection cdp) throws InterruptedException {
            com.editora.testkit.Await.until(cdp::isClosed, "the connection closed", Duration.ofSeconds(10));
        }
    }
}
