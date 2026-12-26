package com.editora.ipc;

import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The editor's side of a launch whose process stays connected until it is answered: {@code editora --wait FILE}, which
 * ends when the file's tab is closed, and {@code command | editora -}, which sends its standard input meanwhile
 * ({@link SingleInstance#hold}).
 *
 * <p>The connection is the whole contract: an editor that crashes or is killed drops it, and the waiting process then
 * reports a failure instead of waiting for an answer that cannot come.
 */
public final class HeldLaunch {

    private static final Logger LOG = Logger.getLogger(HeldLaunch.class.getName());

    private static final int DRAIN_MILLIS = 5000;

    private final Socket socket;
    private final Consumer<HeldLaunch> ended;
    private boolean answered;

    HeldLaunch(Socket socket, Consumer<HeldLaunch> ended) {
        this.socket = socket;
        this.ended = ended;
    }

    /** The launching process's standard input; empty when it sent none. A read waits at most {@code millis}, 0 = ever. */
    public InputStream input(int millis) throws IOException {
        socket.setSoTimeout(millis);
        return socket.getInputStream();
    }

    /**
     * Ends the wait: the launching process exits with status 0, or 1 when not {@code ok}. Only the first call counts.
     * A few bytes into a loopback socket nothing else was written to: it never blocks, so any thread may call it.
     */
    public void done(boolean ok) {
        synchronized (this) {
            if (answered) {
                return;
            }
            answered = true;
        }
        try {
            socket.getOutputStream()
                    .write(((ok ? SingleInstance.DONE : SingleInstance.FAILED) + "\n")
                            .getBytes(StandardCharsets.UTF_8));
            socket.shutdownOutput();
        } catch (IOException e) {
            LOG.log(Level.FINE, "The waiting launch is gone", e); // interrupted with Ctrl+C: nobody is waiting
            drop();
            return;
        }
        Thread.ofVirtual().name("held-launch-end").start(this::drain);
    }

    /**
     * Reads what the launch still sends until it has seen the answer and gone. Closed with input unread, the
     * connection would be reset, and the answer lost with it.
     */
    private void drain() {
        try {
            socket.setSoTimeout(DRAIN_MILLIS);
            byte[] discarded = new byte[8192];
            long end = System.nanoTime() + DRAIN_MILLIS * 1_000_000L;
            while (System.nanoTime() - end < 0 && socket.getInputStream().read(discarded) >= 0) {
                // until it ends
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "The waiting launch went away", e);
        }
        drop();
    }

    /** Closes the connection; unanswered, the launching process reports that the editor went away. */
    void drop() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // best effort
        }
        ended.accept(this);
    }
}
