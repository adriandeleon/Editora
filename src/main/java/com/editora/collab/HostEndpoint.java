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
        /** Its questions the language server has not answered yet. */
        int asking;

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
    private @Nullable Language language;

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

    /**
     * The host's language server, as the guests reach it: what it says about the document, and its answers to their
     * questions. Owner thread.
     */
    public interface Language {

        /**
         * The features the server answers here and the problems it found, as JSON whose positions are on the document
         * as it is now; null while there is nothing to say.
         */
        @Nullable
        String state();

        /**
         * Answers {@code peer}'s question {@code what} at {@code at} (positions on the document as it is now) with
         * {@code args}. {@code reply} takes the answer, on the owner thread, with its positions on the document as it
         * is then — or null for none. Called once.
         */
        void ask(String peer, String what, int[] at, String args, java.util.function.Consumer<@Nullable String> reply);
    }

    /** The most questions one guest may have waiting; more are answered with nothing. */
    static final int MAX_ASKING = 32;

    /** Lets the guests ask the host's language server about this document; null takes that away. */
    public void setLanguage(@Nullable Language l) {
        language = l;
        languageChanged();
    }

    /** What the language server says about the document changed (its features, its problems): tells the guests. */
    public void languageChanged() {
        if (closed) {
            return;
        }
        for (Guest g : guests.values()) {
            if (!g.rejoining) {
                sendLanguage(g.link());
            }
        }
    }

    private void sendLanguage(CollabLink link) {
        Language l = language;
        String state = null;
        try {
            state = l == null ? null : l.state();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "What the language server says about " + doc + " could not be read", e);
        }
        if (state != null) {
            send(link, new CollabMessage.Language(doc, host.revision(), state));
        }
    }

    private void asked(String peer, Guest g, CollabMessage.Ask a) throws StaleRevisionException {
        Language l = language;
        int[] at = new int[a.at().length];
        boolean fits = l != null && g.asking < MAX_ASKING;
        for (int k = 0; fits && k < at.length; k++) {
            at[k] = host.position(a.revision(), a.at()[k], true);
            fits = at[k] >= 0;
        }
        if (!fits || l == null) {
            send(g.link(), new CollabMessage.Answer(doc, a.id(), host.revision(), null));
            return;
        }
        g.asking++;
        boolean[] once = new boolean[1];
        java.util.function.Consumer<@Nullable String> reply = result -> {
            if (once[0]) {
                return;
            }
            once[0] = true;
            g.asking--;
            if (!closed && guests.get(peer) == g) {
                send(g.link(), new CollabMessage.Answer(doc, a.id(), host.revision(), result));
            }
        };
        try {
            l.ask(peer, a.what(), at, a.args(), reply);
        } catch (RuntimeException e) {
            // The host's own fault, not the guest's: it gets no answer, and keeps its connection.
            LOG.log(Level.WARNING, "A question from " + peer + " about " + doc + " failed", e);
            reply.accept(null);
        }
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
        localEdit(op, after, null);
    }

    /**
     * An edit AI agent {@code agent} made through the host's Editora (null: the host itself), with the agent's caret
     * after it: everyone sees it as the agent's, a participant of its own ({@link AgentNames}).
     */
    public void localEdit(TextOp op, @Nullable Selection after, @Nullable String agent) {
        if (closed) {
            return;
        }
        if (op.baseLength() != host.length()) {
            // The editor's document is not the one the guests have (it changed text an edit put in): throwing here,
            // on the editor's thread, would refuse every later keystroke. Send everyone the document as it is.
            restart("a local edit for " + op.baseLength() + " chars, the session has " + host.length());
            return;
        }
        String as = AgentNames.clean(agent);
        String author = as == null ? self : AgentNames.of(as, self);
        CollabHost.Integrated in = host.applyLocal(op, author);
        peers.transform(op);
        if (as == null) {
            own = after;
        } else if (after != null) {
            peers.put(author, after);
        }
        for (Guest g : guests.values()) {
            if (!g.rejoining) {
                send(g.link(), new CollabMessage.Edit(doc, in.revision(), author, op, after));
            }
        }
        port.peers(peers.view());
        if (as != null) {
            agentSeen(self, author);
        }
    }

    /** Told (owner, agent's participant name) when an AI agent edits this document. */
    private java.util.function.@Nullable BiConsumer<String, String> onAgent;

    /** Runs {@code r} with the owner's and the agent's names whenever an AI agent edits this document. */
    public void onAgent(java.util.function.BiConsumer<String, String> r) {
        onAgent = r;
    }

    private void agentSeen(String owner, String agent) {
        var r = onAgent;
        if (r != null) {
            r.accept(owner, agent);
        }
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
                case CollabMessage.Ask a -> {
                    if (g.rejoining) {
                        throw new IllegalArgumentException("a question before the rejoin");
                    }
                    try {
                        asked(peer, g, a);
                    } catch (StaleRevisionException tooOld) {
                        send(link, new CollabMessage.Answer(doc, a.id(), host.revision(), null)); // no resync for it
                    }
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
        // An edit the guest's AI agent made is the agent's: named here from the guest's own name, never as given.
        String as = AgentNames.clean(s.as());
        String author = as == null ? peer : AgentNames.of(as, peer);
        port.applyRemote(in.op(), author);
        if (port.length() != host.length()) {
            // The editor did not keep what the edit put in (a text area turns "\r\n" into "\n"): its document and
            // the guests' now differ. Nobody is sent the edit; everyone gets the host's document instead.
            restart("the document has " + port.length() + " chars after an edit from " + peer + ", not "
                    + host.length());
            return;
        }
        peers.transform(in.op());
        if (in.selection() != null) {
            peers.put(author, in.selection());
        }
        send(link, new CollabMessage.Ack(doc, in.revision()));
        forward(peer, new CollabMessage.Edit(doc, in.revision(), author, in.op(), in.selection()));
        port.peers(peers.view());
        if (as != null) {
            agentSeen(peer, author);
        }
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
        sendLanguage(link);
    }

    /** Sends {@code peer} the whole document; its edits start again from 1 (a fresh client numbers them). */
    private void resync(String peer, CollabLink link) {
        lastSeq.remove(peer);
        send(link, new CollabMessage.Snapshot(doc, host.revision(), port.text()));
        sendCarets(link);
        sendLanguage(link);
    }

    /**
     * The host's document is not what the session counted: starts the session again from the document as it is, and
     * sends every guest a fresh snapshot (a rejoining guest gets one when its replay finds it stale).
     */
    private void restart(String why) {
        LOG.log(Level.WARNING, "Out of step with the editor, sending everyone the document again: " + why);
        host.restart(port.length());
        lastSeq.clear();
        peers.clear();
        guests.forEach((peer, g) -> {
            if (!g.rejoining) {
                resync(peer, g.link());
            }
        });
        port.peers(peers.view());
    }

    private void left(String peer, CollabLink link) {
        Guest g = guests.get(peer);
        if (closed || g == null || g.link() != link) {
            return;
        }
        guests.remove(peer);
        List<String> gone = new java.util.ArrayList<>();
        gone.add(peer);
        for (String name : peers.view().keySet()) {
            if (AgentNames.isAgentOf(name, peer)) {
                gone.add(name); // the guest's agents leave with it
            }
        }
        for (String name : gone) {
            peers.remove(name);
            for (Guest other : guests.values()) {
                if (!other.rejoining) {
                    send(other.link(), new CollabMessage.Gone(doc, name));
                }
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

    private void send(CollabLink link, CollabMessage m) {
        String frame = CollabCodec.encode(m);
        if (!Frames.fits(frame)) {
            // Too large for a frame (a document grown past what can be sent, or one huge paste): sending it would close
            // the connection, and the guest, reconnecting, would be sent it again, for ever. Its copy ends instead (it
            // closes its channel when told; closing it here would change the guests while they are being walked).
            LOG.log(Level.WARNING, doc + " is too large to send: a guest's copy of it ends");
            link.send(CollabCodec.encode(new CollabMessage.Ended(doc)));
            return;
        }
        link.send(frame);
    }
}
