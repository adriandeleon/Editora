package com.editora.collab;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * The host's side of one shared document: the guests' links, the {@link CollabHost} that orders every edit, and
 * where everyone's carets are. The host's editor reports its own edits and caret moves here; guests' edits come
 * in over their links, are put in order, applied to the host's editor through the {@link DocumentPort}, and sent
 * on to every other guest.
 *
 * <p>A guest joins fresh ({@link #join}: it is sent the document) or comes back after a dropped connection
 * ({@link #rejoin}: it says which revision it has, and is sent what it missed — an ack for each of its own edits
 * the host has, the others' edits — then {@link CollabMessage.Resumed}). Each guest's edits are numbered
 * ({@link CollabMessage.Submit#seq()}); one the host has already applied, sent again because its ack was lost, is
 * dropped, so a reconnect never applies an edit twice.
 *
 * <p>A guest that breaks the protocol (a malformed frame, an edit that does not fit the document, an edit from a
 * viewer, an edit out of sequence) is disconnected; one that has fallen behind the log is sent a fresh snapshot.
 *
 * <p>Single-threaded: driven from the thread the links deliver on.
 */
public final class HostEndpoint {

    private static final Logger LOG = Logger.getLogger(HostEndpoint.class.getName());

    /** A connected guest. {@code rejoining}: back after a drop, sent nothing live until its replay has run. */
    private static final class Guest {
        final CollabLink link;
        final boolean viewer;
        boolean rejoining;

        Guest(CollabLink link, boolean viewer, boolean rejoining) {
            this.link = link;
            this.viewer = viewer;
            this.rejoining = rejoining;
        }

        CollabLink link() {
            return link;
        }

        boolean viewer() {
            return viewer;
        }
    }

    private final String doc;
    private final String self;
    private final DocumentPort port;
    private final CollabHost host;
    private final Map<String, Guest> guests = new LinkedHashMap<>();
    /** The last edit number applied from each guest, kept after it leaves so a rejoin is recognised. */
    private final Map<String, Long> lastSeq = new HashMap<>();

    private final PeerSelections peers = new PeerSelections();
    private @Nullable Selection own;
    private boolean closed;
    /** What happens to a guest that breaks the protocol; by default its link is closed. */
    private java.util.function.@Nullable Consumer<String> misbehaving;

    /**
     * Shares {@code port}'s document as {@code doc}, the host known to guests as {@code self}, remembering
     * {@code logLimit} edits for guests that are behind.
     */
    public HostEndpoint(String doc, String self, DocumentPort port, int logLimit) {
        this.doc = doc;
        this.self = self;
        this.port = port;
        this.host = new CollabHost(port.text().length(), 0, logLimit);
    }

    public String self() {
        return self;
    }

    /** The id guests know this document by. */
    public String doc() {
        return doc;
    }

    public int revision() {
        return host.revision();
    }

    /** The guests connected now, in the order they joined. */
    public List<String> guests() {
        return List.copyOf(guests.keySet());
    }

    public boolean isClosed() {
        return closed;
    }

    /**
     * What to do with a guest that breaks the protocol here, instead of closing its link: a shared project closes
     * the guest's whole connection, since its link here is only this document's channel.
     */
    public void onMisbehaving(java.util.function.Consumer<String> r) {
        misbehaving = r;
    }

    /** Lets {@code peer} in as an editor over {@code link}: it gets the document, then everyone's carets. */
    public void join(String peer, CollabLink link) {
        join(peer, link, false);
    }

    /** Lets {@code peer} in over {@code link}; a {@code viewer} only watches (an edit from it disconnects it). */
    public void join(String peer, CollabLink link, boolean viewer) {
        admit(peer, link, viewer, false);
        resync(peer, link);
    }

    /**
     * Takes {@code peer} back over a new {@code link} after its connection dropped: it says which revision it has
     * ({@link CollabMessage.Rejoin}) and is replayed what it missed.
     */
    public void rejoin(String peer, CollabLink link, boolean viewer) {
        Guest old = guests.remove(peer);
        if (old != null) {
            old.link().close(); // a half-open connection the guest has given up on; its close is ignored now
        }
        // Nothing live until its Rejoin has been replayed: an edit sent now would come again in the replay.
        admit(peer, link, viewer, true);
    }

    private void admit(String peer, CollabLink link, boolean viewer, boolean rejoining) {
        if (closed || guests.containsKey(peer) || peer.equals(self)) {
            throw new IllegalArgumentException("cannot join " + peer);
        }
        guests.put(peer, new Guest(link, viewer, rejoining));
        link.onReceive(frame -> receive(peer, link, frame));
        link.onClose(() -> left(peer, link));
    }

    private void sendCarets(CollabLink link) {
        if (own != null) {
            send(link, new CollabMessage.Presence(doc, host.revision(), self, own));
        }
        peers.view().forEach((p, sel) -> send(link, new CollabMessage.Presence(doc, host.revision(), p, sel)));
    }

    /** An edit made in the host's editor, with the host's selection after it. */
    public void localEdit(TextOp op, @Nullable Selection after) {
        if (closed) {
            return;
        }
        CollabHost.Integrated in = host.applyLocal(op, self);
        peers.transform(op);
        own = after;
        for (Guest g : guests.values()) {
            if (!g.rejoining) {
                send(g.link(), new CollabMessage.Edit(doc, in.revision(), self, op, after));
            }
        }
        port.peers(peers.view());
    }

    /** The host's caret or selection moved. */
    public void localPresence(Selection selection) {
        if (closed) {
            return;
        }
        own = selection;
        for (Guest g : guests.values()) {
            if (!g.rejoining) {
                send(g.link(), new CollabMessage.Presence(doc, host.revision(), self, selection));
            }
        }
    }

    /** Stops sharing: every guest is told the session is over, then disconnected. */
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        for (Guest g : List.copyOf(guests.values())) {
            send(g.link(), new CollabMessage.Ended(doc));
            g.link().close();
        }
        guests.clear();
        peers.clear();
        port.peers(peers.view());
    }

    /** Disconnects {@code peer} (the host removed them, or the session layer found them misbehaving). */
    public void disconnect(String peer) {
        Guest g = guests.get(peer);
        if (g != null) {
            g.link().close();
        }
    }

    private void receive(String peer, CollabLink link, String frame) {
        Guest g = guests.get(peer);
        if (closed || g == null || g.link() != link) {
            return;
        }
        try {
            CollabMessage m = CollabCodec.decode(frame);
            if (!m.doc().equals(doc)) {
                throw new IllegalArgumentException("message for another document");
            }
            switch (m) {
                case CollabMessage.Submit s -> {
                    if (g.viewer()) {
                        throw new IllegalArgumentException("a viewer sent an edit");
                    }
                    submitted(peer, link, s);
                }
                case CollabMessage.Presence p -> {
                    Selection now = host.presence(p.revision(), p.selection());
                    if (now != null) {
                        peers.put(peer, now);
                        forward(peer, new CollabMessage.Presence(doc, host.revision(), peer, now));
                        port.peers(peers.view());
                    }
                }
                case CollabMessage.Rejoin r -> {
                    g.rejoining = false;
                    replay(peer, link, r.revision());
                }
                case CollabMessage.Resync ignored -> {
                    g.rejoining = false;
                    resync(peer, link);
                }
                default ->
                    throw new IllegalArgumentException(
                            "a guest does not send " + m.getClass().getSimpleName());
            }
        } catch (StaleRevisionException e) {
            resync(peer, link);
        } catch (CollabCodec.MalformedMessageException | RuntimeException e) {
            LOG.log(Level.WARNING, "Disconnecting " + peer + ": " + e.getMessage());
            var m = misbehaving;
            if (m != null) {
                m.accept(peer);
            } else {
                link.close();
            }
        }
    }

    private void submitted(String peer, CollabLink link, CollabMessage.Submit s) throws StaleRevisionException {
        long last = lastSeq.getOrDefault(peer, 0L);
        if (s.seq() <= last) {
            return; // already applied: sent again after a reconnect whose replay acked it
        }
        if (s.seq() != last + 1) {
            throw new IllegalArgumentException("edit " + s.seq() + " after " + last);
        }
        CollabHost.Integrated in = host.receive(s.revision(), s.op(), s.selection(), peer, s.seq());
        lastSeq.put(peer, s.seq());
        port.applyRemote(in.op(), peer);
        peers.transform(in.op());
        if (in.selection() != null) {
            peers.put(peer, in.selection());
        }
        send(link, new CollabMessage.Ack(doc, in.revision()));
        forward(peer, new CollabMessage.Edit(doc, in.revision(), peer, in.op(), in.selection()));
        port.peers(peers.view());
    }

    /** What {@code peer} missed since {@code revision}, then {@link CollabMessage.Resumed}; or the whole document. */
    private void replay(String peer, CollabLink link, int revision) throws StaleRevisionException {
        if (revision > host.revision()) {
            throw new IllegalArgumentException("rejoin at a revision the host never had");
        }
        for (CollabHost.Entry e : host.entriesSince(revision)) { // stale → caught: a snapshot instead
            send(
                    link,
                    e.origin().equals(peer)
                            ? new CollabMessage.Ack(doc, e.revision())
                            : new CollabMessage.Edit(doc, e.revision(), e.origin(), e.op(), null));
        }
        sendCarets(link);
        send(link, new CollabMessage.Resumed(doc, host.revision()));
    }

    /** Sends {@code peer} the whole document; its edits start again from 1 (a fresh client numbers them). */
    private void resync(String peer, CollabLink link) {
        lastSeq.remove(peer);
        send(link, new CollabMessage.Snapshot(doc, host.revision(), port.text()));
        sendCarets(link);
    }

    private void left(String peer, CollabLink link) {
        Guest g = guests.get(peer);
        if (closed || g == null || g.link() != link) {
            return;
        }
        guests.remove(peer);
        peers.remove(peer);
        for (Guest other : guests.values()) {
            if (!other.rejoining) {
                send(other.link(), new CollabMessage.Gone(doc, peer));
            }
        }
        port.peers(peers.view());
    }

    private void forward(String from, CollabMessage m) {
        guests.forEach((peer, g) -> {
            if (!peer.equals(from) && !g.rejoining) {
                send(g.link(), m);
            }
        });
    }

    private static void send(CollabLink link, CollabMessage m) {
        link.send(CollabCodec.encode(m));
    }
}
