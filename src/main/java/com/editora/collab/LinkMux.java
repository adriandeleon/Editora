package com.editora.collab;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * Many documents over one connection. Each document gets a {@link #channel} — a {@link CollabLink} of its own that
 * the document's {@link HostEndpoint} or {@link GuestEndpoint} runs on, unaware it shares the connection — and the
 * project's {@link SessionMessage}s go to {@link #onSession}.
 *
 * <ul>
 *   <li>A frame is routed by its type and document id ({@link CollabCodec#route}) without reading the rest.
 *   <li>Closing a channel tells the other side ({@link SessionMessage.Part}), whose channel for that document
 *       closes too; the connection stays up.
 *   <li>The connection closing closes every channel.
 *   <li>A frame for a document with no channel here goes to {@link #onUnknown}: the host takes it as a guest
 *       coming back to a document, the guest ignores it.
 *   <li>A frame that cannot be routed closes the connection: the other side is not speaking the protocol.
 * </ul>
 *
 * <p>Single-threaded: driven from the thread the connection delivers on. Nothing is read until {@link #start}.
 */
public final class LinkMux {

    private static final Logger LOG = Logger.getLogger(LinkMux.class.getName());

    private final CollabLink link;
    private final Map<String, Channel> channels = new LinkedHashMap<>();
    private Consumer<SessionMessage> session = m -> {};
    private BiConsumer<String, String> unknown = (doc, frame) -> {};
    private Consumer<String> parted = doc -> {};
    private final List<Runnable> onClose = new ArrayList<>();
    private boolean closed;

    /** Wraps {@code link}; nothing is read from it until {@link #start}. */
    public LinkMux(CollabLink link) {
        this.link = link;
        link.onClose(this::closed);
    }

    /**
     * Starts reading, once {@link #onSession}, {@link #onUnknown} and {@link #onPart} are set. A link hands over what
     * arrived before anyone listened as soon as a receiver is set — the host says who is here the moment a guest
     * joins, which can come before the guest's share is built — so reading from the constructor dropped those frames
     * on handlers not yet set.
     */
    public void start() {
        link.onReceive(this::receive);
    }

    /** The connection underneath. */
    public CollabLink link() {
        return link;
    }

    public boolean isOpen() {
        return !closed && link.isOpen();
    }

    /** Where session messages go. */
    public void onSession(Consumer<SessionMessage> receiver) {
        session = receiver;
    }

    /** Where a frame for a document without a channel goes: {@code (doc, frame)}. */
    public void onUnknown(BiConsumer<String, String> receiver) {
        unknown = receiver;
    }

    /** Runs after the other side closed {@code doc}'s channel (its endpoint has been told). */
    public void onPart(Consumer<String> r) {
        parted = r;
    }

    /** Runs once the connection has closed, after every channel has. */
    public void onClose(Runnable r) {
        onClose.add(r);
    }

    /** {@code doc}'s channel, opened now if it has none (on a closed connection: one already closed). */
    public CollabLink channel(String doc) {
        Channel c = channels.get(doc);
        if (c == null) {
            c = new Channel(doc);
            if (closed) {
                c.open = false;
            } else {
                channels.put(doc, c);
            }
        }
        return c;
    }

    /** Whether {@code doc} has an open channel. */
    public boolean has(String doc) {
        return channels.containsKey(doc);
    }

    /** The documents with an open channel, in the order they were opened. */
    public List<String> documents() {
        return List.copyOf(channels.keySet());
    }

    public void send(SessionMessage m) {
        if (!closed) {
            link.send(CollabCodec.encode(m));
        }
    }

    /** Hands {@code frame} to {@code doc}'s channel as if it had just arrived (the host, taking a guest back). */
    void deliver(String doc, String frame) {
        Channel c = channels.get(doc);
        if (c != null) {
            c.deliver(frame);
        }
    }

    /** Closes the connection, and so every channel. */
    public void close() {
        link.close();
    }

    private void receive(String frame) {
        if (closed) {
            return;
        }
        String doc;
        try {
            doc = CollabCodec.route(frame);
            if (doc == null) {
                SessionMessage m = CollabCodec.decodeSession(frame);
                if (m instanceof SessionMessage.Part p) {
                    Channel c = channels.remove(p.doc());
                    if (c != null) {
                        c.shut();
                        parted.accept(p.doc());
                    }
                    return;
                }
                session.accept(m);
                return;
            }
        } catch (CollabCodec.MalformedMessageException e) {
            LOG.log(Level.WARNING, "Closing a connection that sent a frame it cannot route: " + e.getMessage());
            link.close();
            return;
        }
        Channel c = channels.get(doc);
        if (c != null) {
            c.deliver(frame);
        } else {
            unknown.accept(doc, frame);
        }
    }

    private void closed() {
        if (closed) {
            return;
        }
        closed = true;
        List<Channel> all = List.copyOf(channels.values());
        channels.clear();
        for (Channel c : all) {
            c.shut();
        }
        for (Runnable r : List.copyOf(onClose)) {
            r.run();
        }
    }

    /** One document's share of the connection. */
    private final class Channel implements CollabLink {
        private final String doc;
        private @Nullable Consumer<String> receiver;
        private final List<String> held = new ArrayList<>();
        private final List<Runnable> closers = new ArrayList<>();
        private boolean open = true;

        Channel(String doc) {
            this.doc = doc;
        }

        @Override
        public void send(String frame) {
            if (open && !closed) {
                link.send(frame);
            }
        }

        @Override
        public void onReceive(Consumer<String> r) {
            receiver = r;
            if (!held.isEmpty()) {
                List<String> frames = List.copyOf(held);
                held.clear();
                frames.forEach(r);
            }
        }

        @Override
        public void onClose(Runnable closed) {
            if (open) {
                closers.add(closed);
            } else {
                closed.run();
            }
        }

        @Override
        public void close() {
            if (!open) {
                return;
            }
            if (channels.get(doc) == this) {
                channels.remove(doc);
                LinkMux.this.send(new SessionMessage.Part(doc));
            }
            shut();
        }

        @Override
        public boolean isOpen() {
            return open && !closed;
        }

        void deliver(String frame) {
            Consumer<String> r = receiver;
            if (r == null) {
                held.add(frame);
            } else {
                r.accept(frame);
            }
        }

        /** Closed by the other side or with the connection: tell the endpoint, send nothing. */
        void shut() {
            if (!open) {
                return;
            }
            open = false;
            for (Runnable r : List.copyOf(closers)) {
                r.run();
            }
            closers.clear();
        }
    }
}
