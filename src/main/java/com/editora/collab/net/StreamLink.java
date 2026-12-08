package com.editora.collab.net;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.collab.CollabLink;
import com.editora.collab.Frames;
import org.jspecify.annotations.Nullable;

/**
 * A {@link CollabLink} over a socket (TLS, or the SSH relay's stream): {@link Frames}, read by one virtual thread
 * and written by another, each frame handed to the owner (the FX thread) through {@code delivery}, in order.
 *
 * <ul>
 *   <li>Sending never blocks the owner: frames queue for the writer. A peer that stops reading while more than
 *       {@link #MAX_QUEUED} bytes wait is disconnected rather than allowed to grow the queue without end.
 *   <li>An empty frame is a heartbeat, sent every {@link #HEARTBEAT_MILLIS} and never delivered. A connection that
 *       has sent nothing for {@link #SILENCE_MILLIS} is taken for dead (a laptop shut, a network gone) and closed,
 *       so a guest notices and reconnects instead of waiting on a socket nobody will answer.
 * </ul>
 */
public final class StreamLink implements CollabLink {

    private static final Logger LOG = Logger.getLogger(StreamLink.class.getName());

    /** The most bytes waiting to be written before the peer is taken for stuck. */
    static final long MAX_QUEUED = 64L * 1024 * 1024;

    static final long HEARTBEAT_MILLIS = 10_000;
    static final long SILENCE_MILLIS = 35_000;
    /** How long a closing link waits for its last frames to go out. */
    static final long DRAIN_MILLIS = 2_000;

    private static final String HEARTBEAT = "";
    /** Tells the writer to stop: compared by identity, so no frame can be mistaken for it. */
    private static final Object STOP = new Object();

    private final Socket socket;
    private final InputStream in;
    private final OutputStream out;
    private final Executor delivery;
    private final int maxFrame;
    private final LinkedBlockingQueue<Object> outbox = new LinkedBlockingQueue<>();
    private final AtomicLong queued = new AtomicLong();
    private final AtomicLong lastHeard = new AtomicLong(System.currentTimeMillis());
    private final AtomicBoolean open = new AtomicBoolean(true);
    // Owner-thread state:
    private final ArrayDeque<String> held = new ArrayDeque<>();
    private final List<Runnable> onClose = new ArrayList<>();
    private @Nullable Consumer<String> receiver;
    private boolean closedDelivered;

    /** A link over {@code socket}, whose streams are already past any handshake. Call {@link #start()}. */
    public StreamLink(Socket socket, Executor delivery, int maxFrame) throws IOException {
        this.socket = socket;
        this.in = new BufferedInputStream(socket.getInputStream());
        this.out = new BufferedOutputStream(socket.getOutputStream());
        this.delivery = delivery;
        this.maxFrame = maxFrame;
    }

    /** Starts the reader, the writer and the heartbeat. */
    public StreamLink start() throws IOException {
        socket.setSoTimeout(0);
        Thread.ofVirtual().name("collab-read").start(this::readLoop);
        Thread.ofVirtual().name("collab-write").start(this::writeLoop);
        Thread.ofVirtual().name("collab-heartbeat").start(this::heartbeatLoop);
        return this;
    }

    @Override
    public void send(String frame) {
        if (!open.get()) {
            return;
        }
        long now = queued.addAndGet(cost(frame));
        if (now > MAX_QUEUED) {
            LOG.warning("The other side is not reading: closing the connection");
            close();
            return;
        }
        outbox.offer(frame);
    }

    /**
     * What {@code frame} counts against {@link #MAX_QUEUED}: its UTF-8 size, measured for a large frame (two snapshots
     * of 11 million ASCII characters are 22 MB, not the 66 MB that three bytes a character made them) and taken as
     * the most it can be, three bytes a character, for a small one.
     */
    static long cost(String frame) {
        return frame.length() < 4096 ? frame.length() * 3L : Frames.utf8Length(frame);
    }

    @Override
    public void onReceive(Consumer<String> receiver) {
        this.receiver = receiver;
        while (!held.isEmpty() && !closedDelivered) {
            receiver.accept(held.removeFirst());
        }
    }

    @Override
    public void onClose(Runnable closed) {
        onClose.add(closed);
    }

    /**
     * Closes the link: frames already sent still go out first (the host's "session ended" must reach the guest), then
     * the socket closes — at once if the writer is gone, or after {@link #DRAIN_MILLIS} if the other side has stopped
     * reading.
     */
    @Override
    public void close() {
        if (!open.compareAndSet(true, false)) {
            return;
        }
        outbox.offer(STOP);
        Thread.ofVirtual().name("collab-close").start(() -> {
            try {
                TimeUnit.MILLISECONDS.sleep(DRAIN_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            closeSocket();
        });
        deliver(this::closedOnOwner);
    }

    private void closeSocket() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // closing anyway
        }
    }

    @Override
    public boolean isOpen() {
        return open.get();
    }

    private void closedOnOwner() {
        if (closedDelivered) {
            return;
        }
        closedDelivered = true;
        held.clear();
        for (Runnable r : List.copyOf(onClose)) {
            r.run();
        }
    }

    private void readLoop() {
        try {
            while (open.get()) {
                String frame = Frames.read(in, maxFrame);
                if (frame == null) {
                    break; // the other side closed
                }
                lastHeard.set(System.currentTimeMillis());
                if (frame.isEmpty()) {
                    continue; // heartbeat
                }
                deliver(() -> arrive(frame));
            }
        } catch (IOException e) {
            if (open.get()) {
                LOG.log(Level.FINE, "Connection lost: " + e.getMessage());
            }
        } finally {
            close();
        }
    }

    private void arrive(String frame) {
        if (closedDelivered) {
            return;
        }
        if (receiver == null) {
            held.addLast(frame);
        } else {
            receiver.accept(frame);
        }
    }

    private void writeLoop() {
        try {
            while (true) {
                Object item = outbox.take();
                if (item == STOP || !(item instanceof String frame)) {
                    out.flush();
                    closeSocket(); // what was sent before the close has gone out
                    return;
                }
                Frames.write(out, frame);
                queued.addAndGet(-cost(frame));
                if (outbox.isEmpty()) {
                    out.flush();
                }
            }
        } catch (IOException e) {
            close();
            closeSocket();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            close();
            closeSocket();
        }
    }

    private void heartbeatLoop() {
        try {
            while (open.get()) {
                TimeUnit.MILLISECONDS.sleep(HEARTBEAT_MILLIS);
                if (System.currentTimeMillis() - lastHeard.get() > SILENCE_MILLIS) {
                    LOG.info("Nothing heard from the other side for " + SILENCE_MILLIS / 1000 + " s: closing");
                    close();
                    return;
                }
                outbox.offer(HEARTBEAT);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** UTF-8 bytes of {@code s} (tests). */
    static int bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8).length;
    }

    /** Hands {@code r} to the owner thread; an owner already shut down (the window closed) has nothing to hear. */
    private void deliver(Runnable r) {
        try {
            delivery.execute(r);
        } catch (java.util.concurrent.RejectedExecutionException ownerGone) {
            // nobody is left to tell
        }
    }
}
