package com.editora.browser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * The browser's DevTools pipe ({@code --remote-debugging-pipe}): the same messages as {@link CdpSocket}'s, each ended by
 * a NUL byte, written to the browser's fd 3 and read from its fd 4. No port is opened, so no other program can reach
 * the browser, and the browser ends when this end closes, Editora's exit included. A {@link CdpConnection.Transport}:
 * one reading thread hands each whole message to {@link CdpConnection#received}, and its end to {@link
 * CdpConnection#closed}.
 */
final class CdpPipe implements CdpConnection.Transport {

    /** The size of one read; a message longer than it (a screencast frame) is put back together. */
    private static final int CHUNK = 64 * 1024;

    private final OutputStream toBrowser;
    private final InputStream fromBrowser;
    private final Object sendLock = new Object();
    private final AtomicBoolean closed = new AtomicBoolean();

    private CdpPipe(OutputStream toBrowser, InputStream fromBrowser) {
        this.toBrowser = toBrowser;
        this.fromBrowser = fromBrowser;
    }

    /**
     * The connection over {@code toBrowser} (the browser's fd 3) and {@code fromBrowser} (its fd 4), whose calls time
     * out after {@code timeout}. Starts the reading thread.
     */
    static CdpConnection connect(OutputStream toBrowser, InputStream fromBrowser, Duration timeout) {
        CdpPipe pipe = new CdpPipe(toBrowser, fromBrowser);
        CdpConnection c = new CdpConnection(pipe, timeout);
        Thread.ofPlatform().daemon().name("ade-browser-pipe").start(() -> pipe.read(c));
        return c;
    }

    @Override
    public void send(String text) {
        if (closed.get()) {
            throw new IllegalStateException("the DevTools pipe is closed");
        }
        byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
        byte[] message = Arrays.copyOf(utf8, utf8.length + 1); // and its NUL: one write
        synchronized (sendLock) {
            try {
                toBrowser.write(message);
                toBrowser.flush();
            } catch (IOException e) {
                throw new IllegalStateException("the DevTools pipe is closed: " + e.getMessage(), e);
            }
        }
    }

    /**
     * Closes Editora's sending end: the browser reads the end of its input and ends, which ends the reading side too
     * (closed by the reading thread, as a read in progress may not be interrupted on every system). Non-blocking: a
     * send stuck on a browser that stopped reading must not hold the close, so it runs on a thread of its own, after
     * that send.
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        Thread.ofVirtual().name("ade-browser-pipe-close").start(() -> {
            synchronized (sendLock) {
                try {
                    toBrowser.close();
                } catch (IOException ignored) {
                    // already gone
                }
            }
        });
    }

    /** Reads until the pipe ends, handing over each message at its NUL. */
    private void read(CdpConnection c) {
        Messages messages = new Messages();
        byte[] chunk = new byte[CHUNK];
        String why = "the DevTools pipe closed";
        try (InputStream in = fromBrowser) {
            int n;
            while ((n = in.read(chunk)) >= 0) {
                messages.add(chunk, n, c::received);
            }
        } catch (IOException e) {
            if (!closed.get()) {
                why = "the DevTools pipe failed: " + e;
            }
        }
        c.closed(why);
    }

    /** Bytes put back together into NUL-ended messages. Pure; for the reading thread alone. */
    static final class Messages {
        private final ByteArrayOutputStream partial = new ByteArrayOutputStream();

        /** Adds {@code n} bytes of {@code chunk}; {@code each} gets every message they end. */
        void add(byte[] chunk, int n, Consumer<String> each) {
            int from = 0;
            for (int i = 0; i < n; i++) {
                if (chunk[i] != 0) {
                    continue;
                }
                String whole;
                if (partial.size() == 0) {
                    whole = new String(chunk, from, i - from, StandardCharsets.UTF_8);
                } else {
                    partial.write(chunk, from, i - from);
                    whole = partial.toString(StandardCharsets.UTF_8);
                    partial.reset();
                }
                each.accept(whole);
                from = i + 1;
            }
            partial.write(chunk, from, n - from);
        }
    }
}
