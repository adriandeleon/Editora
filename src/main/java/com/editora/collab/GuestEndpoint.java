package com.editora.collab;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * A guest's side of one shared document: its link to the host and the {@link CollabClient} that keeps its edits
 * in step. The guest's editor reports its own edits and caret moves here; the host's messages come in over the
 * link and are applied to the editor through the {@link DocumentPort}.
 *
 * <p>Nothing can be edited until the host's first {@link CollabMessage.Snapshot} has arrived
 * ({@link #started()}). A later snapshot (the host found this guest too far behind) replaces the document; edits
 * not yet acknowledged are lost then. A message that cannot be applied asks the host for a fresh snapshot.
 *
 * <p>Single-threaded: driven from the thread the link delivers on.
 */
public final class GuestEndpoint {

    private static final Logger LOG = Logger.getLogger(GuestEndpoint.class.getName());

    private final String doc;
    private final String self;
    private final DocumentPort port;
    private final CollabLink link;
    private final PeerSelections peers = new PeerSelections();
    private @Nullable CollabClient client;
    private boolean ended;
    /** This document as it was when it fell out of step with edits not yet acknowledged; offered back after. */
    private @Nullable String unsent;

    /** Joins {@code doc} as {@code self} over {@code link}; the document arrives with the host's first snapshot. */
    public GuestEndpoint(String doc, String self, DocumentPort port, CollabLink link) {
        this.doc = doc;
        this.self = self;
        this.port = port;
        this.link = link;
        link.onReceive(this::receive);
        link.onClose(this::end);
    }

    public String self() {
        return self;
    }

    /** Whether the document has arrived and may be edited. */
    public boolean started() {
        return client != null && !ended;
    }

    /** Whether nothing is in flight to the host. */
    public boolean isSynchronized() {
        return client == null || client.isSynchronized();
    }

    /** An edit made in this guest's editor, with its selection after it. Ignored before {@link #started()}. */
    public void localEdit(TextOp op, @Nullable Selection after) {
        CollabClient c = client;
        if (c == null || ended) {
            return;
        }
        CollabClient.Submit s = c.applyLocal(op, after);
        peers.transform(op);
        if (s != null) {
            send(new CollabMessage.Submit(doc, s.revision(), s.op(), s.selection()));
        }
        port.peers(peers.view());
    }

    /** This guest's caret or selection moved. */
    public void localPresence(Selection selection) {
        CollabClient c = client;
        if (c != null && !ended && c.presence(selection)) {
            send(new CollabMessage.Presence(doc, c.revision(), self, selection));
        }
    }

    /** Leaves the session. */
    public void close() {
        link.close();
    }

    private void receive(String frame) {
        if (ended) {
            return;
        }
        try {
            CollabMessage m = CollabCodec.decode(frame);
            if (!m.doc().equals(doc)) {
                throw new IllegalArgumentException("message for another document");
            }
            if (m instanceof CollabMessage.Snapshot s) {
                String yours = unsent != null ? unsent : unacknowledged();
                unsent = null;
                port.reset(s.text());
                client = new CollabClient(s.revision());
                peers.clear();
                port.peers(peers.view());
                if (yours != null && !yours.equals(s.text())) {
                    port.unsentEditsLost(yours);
                }
                return;
            }
            CollabClient c = client;
            if (c == null) {
                return; // nothing before the first snapshot means anything
            }
            switch (m) {
                case CollabMessage.Ack ignored -> {
                    CollabClient.Submit next = c.ack();
                    if (next != null) {
                        send(new CollabMessage.Submit(doc, next.revision(), next.op(), next.selection()));
                    } else {
                        Selection pending = c.takePendingPresence();
                        if (pending != null) {
                            send(new CollabMessage.Presence(doc, c.revision(), self, pending));
                        }
                    }
                }
                case CollabMessage.Edit e -> {
                    TextOp local = c.applyRemote(e.op());
                    port.applyRemote(local, e.peer());
                    peers.transform(local);
                    if (e.selection() != null) {
                        peers.put(e.peer(), c.toLocal(e.selection()));
                    }
                    port.peers(peers.view());
                }
                case CollabMessage.Presence p -> {
                    peers.put(p.peer(), c.toLocal(p.selection()));
                    port.peers(peers.view());
                }
                case CollabMessage.Gone g -> {
                    peers.remove(g.peer());
                    port.peers(peers.view());
                }
                default ->
                    throw new IllegalArgumentException(
                            "a host does not send " + m.getClass().getSimpleName());
            }
        } catch (CollabCodec.MalformedMessageException | RuntimeException e) {
            LOG.log(Level.WARNING, "Out of step with the host, asking for the document again: " + e.getMessage());
            if (unsent == null) {
                unsent = unacknowledged();
            }
            client = null;
            port.outOfStep();
            send(new CollabMessage.Resync(doc));
        }
    }

    /** This document now, if it holds edits the host has not acknowledged; null otherwise. */
    private @Nullable String unacknowledged() {
        CollabClient c = client;
        return c != null && !c.isSynchronized() ? port.text() : null;
    }

    private void end() {
        if (ended) {
            return;
        }
        ended = true;
        peers.clear();
        port.peers(peers.view());
        port.ended();
    }

    private void send(CollabMessage m) {
        link.send(CollabCodec.encode(m));
    }
}
