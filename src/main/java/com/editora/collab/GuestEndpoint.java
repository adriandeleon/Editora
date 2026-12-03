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
 * not yet acknowledged are handed back through {@link DocumentPort#unsentEditsLost}. A message that cannot be
 * applied asks the host for a fresh snapshot.
 *
 * <p>A <em>resumable</em> guest (one on the network) outlives a dropped connection: the document stays, and so do
 * its unacknowledged edits, until {@link #resume} gives it a new link — it then says which revision it has, takes
 * the replay of what it missed, and sends again what is still unacknowledged — or {@link #abandon} gives up. The
 * session is over only when the host says so ({@link CollabMessage.Ended}) or this guest leaves. An in-process
 * guest is not resumable: its link closing ends it.
 *
 * <p>Single-threaded: driven from the thread the link delivers on.
 */
public final class GuestEndpoint implements Resumable {

    private static final Logger LOG = Logger.getLogger(GuestEndpoint.class.getName());

    private final String doc;
    private final String self;
    private final DocumentPort port;
    private final boolean resumable;
    private final PeerSelections peers = new PeerSelections();
    private CollabLink link;
    private @Nullable CollabClient client;
    private boolean ended;
    private boolean leaving;
    private boolean hostEnded;
    private boolean disconnected;
    /** This document as it was when it fell out of step with edits not yet acknowledged; offered back after. */
    private @Nullable String unsent;

    /** Joins {@code doc} as {@code self} over {@code link}; the document arrives with the host's first snapshot. */
    public GuestEndpoint(String doc, String self, DocumentPort port, CollabLink link) {
        this(doc, self, port, link, false);
    }

    /** As above; a {@code resumable} guest waits for {@link #resume} when its connection drops. */
    public GuestEndpoint(String doc, String self, DocumentPort port, CollabLink link, boolean resumable) {
        this.doc = doc;
        this.self = self;
        this.port = port;
        this.resumable = resumable;
        this.link = link;
        attach(link);
    }

    public String self() {
        return self;
    }

    /** Whether the document has arrived and may be edited (and the connection is up). */
    public boolean started() {
        return client != null && !ended && !disconnected;
    }

    /** Whether the session is over for this guest. */
    @Override
    public boolean isEnded() {
        return ended;
    }

    /** Whether the connection dropped and a {@link #resume} is awaited. */
    public boolean isDisconnected() {
        return disconnected;
    }

    /** Whether the host's text has arrived (edits made now are kept, even while the connection is down). */
    public boolean hasDocument() {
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
        CollabClient.Submit s = c.applyLocal(op, after); // kept while disconnected; sent on resume
        peers.transform(op);
        if (s != null && !disconnected) {
            send(new CollabMessage.Submit(doc, s.revision(), s.seq(), s.op(), s.selection()));
        }
        port.peers(peers.view());
    }

    /** This guest's caret or selection moved. */
    public void localPresence(Selection selection) {
        CollabClient c = client;
        if (c != null && !ended && !disconnected && c.presence(selection)) {
            send(new CollabMessage.Presence(doc, c.revision(), self, selection));
        }
    }

    /** Takes up the session again over {@code newLink} after the connection dropped (the host welcomed us back). */
    @Override
    public void resume(CollabLink newLink) {
        if (ended || !disconnected) {
            throw new IllegalStateException("not waiting to resume");
        }
        link = newLink;
        attach(newLink);
        CollabClient c = client;
        // Without a document yet (it dropped before the first snapshot, or while out of step), ask for one.
        send(c != null ? new CollabMessage.Rejoin(doc, c.revision()) : new CollabMessage.Resync(doc));
    }

    /** Gives up on a dropped connection: the session is over for this guest. */
    @Override
    public void abandon() {
        if (disconnected) {
            end();
        }
    }

    /** Leaves the session. */
    public void close() {
        leaving = true;
        if (disconnected) {
            end();
        } else {
            link.close();
        }
    }

    private void attach(CollabLink l) {
        l.onReceive(frame -> {
            if (l == link) {
                receive(frame);
            }
        });
        l.onClose(() -> {
            if (l == link) {
                dropped();
            }
        });
    }

    private void dropped() {
        if (ended) {
            return;
        }
        if (!resumable || leaving || hostEnded) {
            end();
            return;
        }
        disconnected = true;
        peers.clear();
        port.peers(peers.view());
        port.disconnected();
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
                boolean wasDown = disconnected;
                disconnected = false;
                port.reset(s.text());
                client = new CollabClient(s.revision());
                peers.clear();
                port.peers(peers.view());
                if (yours != null && !yours.equals(s.text())) {
                    port.unsentEditsLost(yours);
                }
                if (wasDown) {
                    port.reconnected();
                }
                return;
            }
            if (m instanceof CollabMessage.Ended) {
                hostEnded = true;
                link.close(); // → end()
                return;
            }
            CollabClient c = client;
            if (c == null) {
                return; // nothing before the first snapshot means anything
            }
            switch (m) {
                case CollabMessage.Ack ignored -> {
                    CollabClient.Submit next = c.ack();
                    if (disconnected) {
                        return; // a replayed ack: the rest goes out once resumed
                    }
                    if (next != null) {
                        send(new CollabMessage.Submit(doc, next.revision(), next.seq(), next.op(), next.selection()));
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
                case CollabMessage.Resumed r -> {
                    boolean wasDown = disconnected;
                    disconnected = false;
                    CollabClient.Submit again = c.unacknowledged();
                    if (again != null) {
                        send(new CollabMessage.Submit(doc, again.revision(), again.seq(), again.op(), null));
                    }
                    if (wasDown) {
                        port.reconnected();
                    }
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
        disconnected = false;
        peers.clear();
        port.peers(peers.view());
        port.ended();
    }

    private void send(CollabMessage m) {
        link.send(CollabCodec.encode(m));
    }
}
