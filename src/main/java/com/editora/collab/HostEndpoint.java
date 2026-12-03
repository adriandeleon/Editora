package com.editora.collab;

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
 * <p>A guest that breaks the protocol (a malformed frame, an edit that does not fit the document, an ack it
 * should not get) is disconnected; one that has fallen behind the log is sent a fresh snapshot.
 *
 * <p>Single-threaded: driven from the thread the links deliver on.
 */
public final class HostEndpoint {

    private static final Logger LOG = Logger.getLogger(HostEndpoint.class.getName());

    private final String doc;
    private final String self;
    private final DocumentPort port;
    private final CollabHost host;
    private final Map<String, CollabLink> guests = new LinkedHashMap<>();
    private final PeerSelections peers = new PeerSelections();
    private @Nullable Selection own;
    private boolean closed;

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

    /** Lets {@code peer} in over {@code link}: it gets the document, then everyone's carets. */
    public void join(String peer, CollabLink link) {
        if (closed || guests.containsKey(peer) || peer.equals(self)) {
            throw new IllegalArgumentException("cannot join " + peer);
        }
        guests.put(peer, link);
        link.onReceive(frame -> receive(peer, frame));
        link.onClose(() -> left(peer));
        send(link, new CollabMessage.Snapshot(doc, host.revision(), port.text()));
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
        CollabHost.Integrated in = host.applyLocal(op);
        peers.transform(op);
        own = after;
        for (CollabLink link : guests.values()) {
            send(link, new CollabMessage.Edit(doc, in.revision(), self, op, after));
        }
        port.peers(peers.view());
    }

    /** The host's caret or selection moved. */
    public void localPresence(Selection selection) {
        if (closed) {
            return;
        }
        own = selection;
        for (CollabLink link : guests.values()) {
            send(link, new CollabMessage.Presence(doc, host.revision(), self, selection));
        }
    }

    /** Stops sharing: every guest is told, then disconnected. */
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        for (CollabLink link : List.copyOf(guests.values())) {
            send(link, new CollabMessage.Gone(doc, self));
            link.close();
        }
        guests.clear();
        peers.clear();
        port.peers(peers.view());
    }

    private void receive(String peer, String frame) {
        CollabLink link = guests.get(peer);
        if (closed || link == null) {
            return;
        }
        try {
            CollabMessage m = CollabCodec.decode(frame);
            if (!m.doc().equals(doc)) {
                throw new IllegalArgumentException("message for another document");
            }
            switch (m) {
                case CollabMessage.Submit s -> submitted(peer, link, s);
                case CollabMessage.Presence p -> {
                    Selection now = host.presence(p.revision(), p.selection());
                    if (now != null) {
                        peers.put(peer, now);
                        forward(peer, new CollabMessage.Presence(doc, host.revision(), peer, now));
                        port.peers(peers.view());
                    }
                }
                case CollabMessage.Resync ignored -> resync(link);
                default ->
                    throw new IllegalArgumentException(
                            "a guest does not send " + m.getClass().getSimpleName());
            }
        } catch (StaleRevisionException e) {
            resync(link);
        } catch (CollabCodec.MalformedMessageException | RuntimeException e) {
            LOG.log(Level.WARNING, "Disconnecting " + peer + ": " + e.getMessage());
            link.close();
        }
    }

    private void submitted(String peer, CollabLink link, CollabMessage.Submit s) throws StaleRevisionException {
        CollabHost.Integrated in = host.receive(s.revision(), s.op(), s.selection());
        port.applyRemote(in.op(), peer);
        peers.transform(in.op());
        if (in.selection() != null) {
            peers.put(peer, in.selection());
        }
        send(link, new CollabMessage.Ack(doc, in.revision()));
        forward(peer, new CollabMessage.Edit(doc, in.revision(), peer, in.op(), in.selection()));
        port.peers(peers.view());
    }

    private void resync(CollabLink link) {
        send(link, new CollabMessage.Snapshot(doc, host.revision(), port.text()));
    }

    private void left(String peer) {
        if (closed || guests.remove(peer) == null) {
            return;
        }
        peers.remove(peer);
        for (CollabLink link : guests.values()) {
            send(link, new CollabMessage.Gone(doc, peer));
        }
        port.peers(peers.view());
    }

    private void forward(String from, CollabMessage m) {
        guests.forEach((peer, link) -> {
            if (!peer.equals(from)) {
                send(link, m);
            }
        });
    }

    private static void send(CollabLink link, CollabMessage m) {
        link.send(CollabCodec.encode(m));
    }
}
