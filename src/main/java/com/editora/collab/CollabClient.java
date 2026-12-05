package com.editora.collab;

import org.jspecify.annotations.Nullable;

/**
 * A guest's half of syncing one document with the host: the {@code ot.js} client. At most one local edit is in
 * flight to the host at a time; edits made while it is unacknowledged are composed into one buffered edit, sent
 * when the ack arrives. An edit from the host is transformed past both before it is applied here.
 *
 * <p>The guest's own selection travels with its edits ({@link Submit#selection()}). Between edits, a selection
 * can be sent on its own only while nothing is in flight (the host would otherwise read it against a document
 * that lacks the edit); otherwise it waits for the ack ({@link #takePendingPresence()}).
 *
 * <p>Not thread-safe: one owner drives it, in the order messages arrive.
 */
public final class CollabClient {

    /** An edit to send to the host: made on the host's document at {@code revision}; the guest's {@code seq}-th. */
    public record Submit(
            int revision,
            long seq,
            TextOp op,
            @Nullable Selection selection,
            @Nullable String as) {}

    private int revision;
    private long nextSeq = 1;
    private long outstandingSeq;
    private @Nullable TextOp outstanding;
    private @Nullable TextOp buffer;
    private @Nullable Selection bufferSelection;
    private @Nullable Selection pendingPresence;
    /** The AI agent that made the edit in flight, or null for the person. */
    private @Nullable String outstandingAs;
    /** The agent that made every buffered edit, or null when the person made one of them. */
    private @Nullable String bufferAs;

    /** A client whose document is the host's at {@code revision}. */
    public CollabClient(int revision) {
        if (revision < 0) {
            throw new IllegalArgumentException("revision " + revision);
        }
        this.revision = revision;
    }

    /** The last host revision this client has seen (its own acknowledged edits included). */
    public int revision() {
        return revision;
    }

    /** Whether nothing is in flight or buffered: the local document is the host's at {@link #revision()}. */
    public boolean isSynchronized() {
        return outstanding == null;
    }

    /**
     * Records an edit made here, with the selection after it. Returns what to send now, or null when the edit
     * waits in the buffer for the in-flight one's ack.
     */
    public @Nullable Submit applyLocal(TextOp op, @Nullable Selection after) {
        return applyLocal(op, after, null);
    }

    /**
     * As above, for an edit AI agent {@code as} made through this guest's Editora (null: the person). Edits buffered
     * together go as one: as the agent's only when the agent made each of them.
     */
    public @Nullable Submit applyLocal(TextOp op, @Nullable Selection after, @Nullable String as) {
        pendingPresence = null; // the edit carries the newer selection
        if (outstanding == null) {
            outstanding = op;
            outstandingSeq = nextSeq++;
            outstandingAs = as;
            return new Submit(revision, outstandingSeq, op, after, as);
        }
        bufferAs = buffer == null || java.util.Objects.equals(bufferAs, as) ? as : null;
        buffer = buffer == null ? op : buffer.compose(op);
        bufferSelection = after;
        return null;
    }

    /**
     * Takes an edit from the host (made on its document at this client's {@link #revision()}) and returns it as it
     * applies to the local document, past every local edit the host has not yet seen.
     */
    public TextOp applyRemote(TextOp op) {
        revision++;
        if (outstanding == null) {
            return op;
        }
        TextOp.Pair first = TextOp.transform(outstanding, op);
        outstanding = first.a();
        TextOp local = first.b();
        if (buffer != null) {
            TextOp.Pair second = TextOp.transform(buffer, local);
            buffer = second.a();
            local = second.b();
            if (bufferSelection != null) {
                bufferSelection = bufferSelection.transform(local);
            }
        }
        if (pendingPresence != null) {
            pendingPresence = pendingPresence.transform(local);
        }
        return local;
    }

    /**
     * The host acknowledged the in-flight edit. Returns the buffered edit to send next, or null when the client is
     * now synchronized (then see {@link #takePendingPresence()}).
     *
     * @throws IllegalStateException if nothing was in flight: the host broke the protocol
     */
    public @Nullable Submit ack() {
        if (outstanding == null) {
            throw new IllegalStateException("ack with nothing in flight");
        }
        revision++;
        if (buffer == null) {
            outstanding = null;
            return null;
        }
        outstanding = buffer;
        outstandingSeq = nextSeq++;
        outstandingAs = bufferAs;
        Submit next = new Submit(revision, outstandingSeq, buffer, bufferSelection, bufferAs);
        buffer = null;
        bufferSelection = null;
        bufferAs = null;
        return next;
    }

    /**
     * The local selection moved without an edit. Returns true when it may be sent now (at {@link #revision()});
     * otherwise it is kept, carried through edits, and handed out by {@link #takePendingPresence()} once
     * synchronized — or replaced by the next edit's own selection.
     */
    public boolean presence(Selection selection) {
        if (outstanding == null) {
            pendingPresence = null;
            return true;
        }
        if (buffer != null) {
            bufferSelection = selection; // rides with the buffered edit
        } else {
            pendingPresence = selection;
        }
        return false;
    }

    /** A selection that waited for the ack, to send now; null if none waits or the client is not synchronized. */
    public @Nullable Selection takePendingPresence() {
        if (outstanding != null) {
            return null;
        }
        Selection s = pendingPresence;
        pendingPresence = null;
        return s;
    }

    /**
     * The edit in flight, to send again after a reconnect's replay (its ack never came): the same sequence number,
     * so the host recognises it if it did arrive; made on the host's document as this client has it now. Null when
     * nothing is in flight.
     */
    public @Nullable Submit unacknowledged() {
        return outstanding == null ? null : new Submit(revision, outstandingSeq, outstanding, null, outstandingAs);
    }

    /**
     * A remote participant's selection, received from the host at this client's {@link #revision()}, in terms of
     * the local document (past the local edits the host has not seen).
     */
    public Selection toLocal(Selection remote) {
        Selection s = remote;
        if (outstanding != null) {
            s = s.transform(outstanding);
        }
        if (buffer != null) {
            s = s.transform(buffer);
        }
        return s;
    }

    /**
     * Where position {@code pos} of the host's document at revision {@code at} is in the local document, past every
     * local edit the host has not seen; -1 when {@code at} is not the revision this client is at, or {@code pos} does
     * not fit it. A host message arrives after every edit up to its revision, so one about the document (an answer
     * from its language server, the problems it found) is always at this client's revision when it arrives.
     */
    public int toLocal(int at, int pos, boolean stickAfter) {
        if (at != revision || pos < 0) {
            return -1;
        }
        return past(buffer, past(outstanding, pos, stickAfter), stickAfter);
    }

    private static int past(@Nullable TextOp op, int pos, boolean stickAfter) {
        if (op == null || pos < 0) {
            return pos;
        }
        return pos > op.baseLength() ? -1 : op.transformPosition(pos, stickAfter);
    }
}
