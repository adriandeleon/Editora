package com.editora.collab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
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

    /**
     * Carries a position of the host's document, as one of its messages has it, into this document: past the edits
     * made here that the host has not seen. -1 when it does not fit. Good only while that message is handled.
     */
    @FunctionalInterface
    public interface Positions {
        int local(int hostPosition, boolean stickAfter);
    }

    /** An answer from the host's language server, and how to carry its positions into this document. */
    public record Answered(String result, Positions positions) {}

    /** A question waiting for this guest's edits to be acknowledged; {@code at} moves with the edits made meanwhile. */
    private record Waiting(String what, int[] at, String args, Consumer<@Nullable Answered> answer) {}

    private final List<Waiting> waiting = new ArrayList<>();
    private final Map<Integer, Consumer<@Nullable Answered>> asked = new HashMap<>();
    private int nextAsk;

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
        localEdit(op, after, null);
    }

    /**
     * An edit AI agent {@code agent} made through this guest's Editora (null: the guest itself), with the agent's
     * caret after it: the others see it as the agent's ({@link AgentNames}), and so does this guest.
     */
    public void localEdit(TextOp op, @Nullable Selection after, @Nullable String agent) {
        CollabClient c = client;
        if (c == null || ended) {
            return;
        }
        String as = AgentNames.clean(agent);
        CollabClient.Submit s = c.applyLocal(op, after, as); // kept while disconnected; sent on resume
        peers.transform(op);
        carryQuestions(op);
        if (as != null && after != null) {
            peers.put(AgentNames.of(as, self), after); // the agent's caret, here too
        }
        if (s != null && !disconnected) {
            submit(s);
        }
        port.peers(peers.view());
    }

    /**
     * Sends {@code s} to the host. One too large for a frame (a huge paste) is not sent: it would close the connection,
     * and be sent again on each reconnect, for ever. This guest takes the host's document again instead, and the edits
     * made here are handed back ({@link DocumentPort#unsentEditsLost}).
     */
    private void submit(CollabClient.Submit s) {
        String frame =
                CollabCodec.encode(new CollabMessage.Submit(doc, s.revision(), s.seq(), s.op(), s.selection(), s.as()));
        if (Frames.fits(frame)) {
            link.send(frame);
        } else {
            startAgain("an edit made here is too large to send");
        }
    }

    /** Asks the host for the document again, holding edits until it comes; those it has not seen are kept to offer. */
    private void startAgain(String why) {
        LOG.log(Level.WARNING, "Out of step with the host, asking for the document again: " + why);
        if (unsent == null) {
            unsent = unacknowledged();
        }
        client = null;
        dropQuestions();
        port.outOfStep();
        send(new CollabMessage.Resync(doc));
    }

    /** This guest's caret or selection moved. */
    public void localPresence(Selection selection) {
        CollabClient c = client;
        if (c != null && !ended && !disconnected && c.presence(selection)) {
            send(new CollabMessage.Presence(doc, c.revision(), self, selection));
        }
    }

    /**
     * Asks the host's language server {@code what} at positions {@code at} of this document, with {@code args}. The
     * question goes once the host has every edit made here (so the positions mean the same there); until then it
     * waits, its positions moving with the edits. {@code answer} gets the reply, or null when there is none — the
     * document was replaced, the connection dropped, or the session ended.
     */
    public void ask(String what, int[] at, String args, Consumer<@Nullable Answered> answer) {
        if (ended || disconnected || client == null || at.length > CollabMessage.MAX_AT) {
            answer.accept(null);
            return;
        }
        waiting.add(new Waiting(what, at.clone(), args, answer));
        flushQuestions();
    }

    /** Sends the waiting questions once nothing is in flight. */
    private void flushQuestions() {
        CollabClient c = client;
        if (c == null || !c.isSynchronized() || disconnected || ended || waiting.isEmpty()) {
            return;
        }
        for (Waiting w : List.copyOf(waiting)) {
            int id = nextAsk++;
            asked.put(id, w.answer());
            send(new CollabMessage.Ask(doc, id, c.revision(), w.what(), w.at(), w.args()));
        }
        waiting.clear();
    }

    /** Moves the waiting questions' positions past an edit to this document. */
    private void carryQuestions(TextOp op) {
        for (Waiting w : waiting) {
            int[] at = w.at();
            for (int k = 0; k < at.length; k++) {
                at[k] = op.transformPosition(Math.min(at[k], op.baseLength()), true);
            }
        }
    }

    /** No answer will come to what was asked or waits to be: the document was replaced or the link is gone. */
    private void dropQuestions() {
        List<Consumer<@Nullable Answered>> all = new ArrayList<>(asked.values());
        waiting.forEach(w -> all.add(w.answer()));
        asked.clear();
        waiting.clear();
        all.forEach(a -> a.accept(null));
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
        dropQuestions();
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
                dropQuestions(); // their positions were on the document this replaces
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
                        submit(next);
                    } else {
                        Selection pending = c.takePendingPresence();
                        if (pending != null) {
                            send(new CollabMessage.Presence(doc, c.revision(), self, pending));
                        }
                        flushQuestions();
                    }
                }
                case CollabMessage.Edit e -> {
                    TextOp local = c.applyRemote(e.op());
                    port.applyRemote(local, e.peer());
                    if (port.length() != local.targetLength()) { // the editor changed the text: start again
                        throw new IllegalStateException(
                                "the document has " + port.length() + " chars, the edit left " + local.targetLength());
                    }
                    peers.transform(local);
                    carryQuestions(local);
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
                        submit(again);
                    }
                    if (wasDown) {
                        port.reconnected();
                    }
                    flushQuestions();
                }
                case CollabMessage.Answer a -> {
                    Consumer<@Nullable Answered> answer = asked.remove(a.id());
                    if (answer != null) {
                        String result = a.result();
                        int at = a.revision();
                        heard(() -> answer.accept(
                                result == null ? null : new Answered(result, (p, after) -> c.toLocal(at, p, after))));
                    }
                }
                case CollabMessage.Language l -> {
                    int at = l.revision();
                    heard(() -> port.language(l.state(), (p, after) -> c.toLocal(at, p, after)));
                }
                default ->
                    throw new IllegalArgumentException(
                            "a host does not send " + m.getClass().getSimpleName());
            }
        } catch (CollabCodec.MalformedMessageException | RuntimeException e) {
            startAgain(String.valueOf(e.getMessage()));
        }
    }

    /**
     * Hands the editor what the language server said. A fault there (a malformed answer, a bug) is the editor's
     * and is logged: it says nothing about this document being out of step.
     */
    private static void heard(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "An answer from the host's language server could not be used", e);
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
        dropQuestions();
        peers.clear();
        port.peers(peers.view());
        port.ended();
    }

    private void send(CollabMessage m) {
        link.send(CollabCodec.encode(m));
    }
}
