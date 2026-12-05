package com.editora.collab;

import org.jspecify.annotations.Nullable;

/**
 * The messages that keep one shared document in step, as {@link CollabCodec} writes them. Every message names its
 * document ({@code doc}, the host's id for it). Joining, admitting and the list of shared files are the session's
 * messages, not these.
 */
public sealed interface CollabMessage {

    /** The longest document id or participant id accepted. */
    int MAX_ID = 1024;

    String doc();

    /**
     * Guest → host: an edit made on the host's document at {@code revision}, with the guest's selection after it.
     * {@code seq} numbers the guest's edits from 1: an edit sent again after a dropped connection (its ack lost) is
     * recognised by it and not applied twice. {@code as} names the AI agent that made it through the guest's Editora,
     * if one did: the host shows it as {@link AgentNames#of} that name and the guest's, and the selection is the
     * agent's.
     */
    record Submit(
            String doc,
            int revision,
            long seq,
            TextOp op,
            @Nullable Selection selection,
            @Nullable String as) implements CollabMessage {

        /** An edit the guest made itself. */
        public Submit(String doc, int revision, long seq, TextOp op, @Nullable Selection selection) {
            this(doc, revision, seq, op, selection, null);
        }
    }

    /** Host → the guest that sent it: its edit became {@code revision}. */
    record Ack(String doc, int revision) implements CollabMessage {}

    /** Host → every other guest: {@code peer}'s edit, which made {@code revision}, and their selection after it. */
    record Edit(
            String doc,
            int revision,
            String peer,
            TextOp op,
            @Nullable Selection selection) implements CollabMessage {}

    /**
     * Where {@code peer}'s carets are, on the document at {@code revision}. From a guest the host fills in
     * {@code peer} itself and ignores what the guest wrote there.
     */
    record Presence(String doc, int revision, String peer, Selection selection) implements CollabMessage {}

    /** Host → guest: the whole document at {@code revision}, to start from or to catch up after falling behind. */
    record Snapshot(String doc, int revision, String text) implements CollabMessage {}

    /** Guest → host: send me a {@link Snapshot}; I am too far behind (or out of step). */
    record Resync(String doc) implements CollabMessage {}

    /** Host → guests: {@code peer} left; take their carets away. */
    record Gone(String doc, String peer) implements CollabMessage {}

    /**
     * Guest → host, first after a reconnect's welcome: I have the document at {@code revision}. The host replays
     * what came after (an ack for each of the guest's own edits it has, the others' edits), then {@link Resumed} —
     * or sends a {@link Snapshot} if its log does not reach back that far.
     */
    record Rejoin(String doc, int revision) implements CollabMessage {}

    /** Host → guest: the replay after a {@link Rejoin} is done; send again what is still unacknowledged. */
    record Resumed(String doc, int revision) implements CollabMessage {}

    /** Host → guests: the host stopped sharing; the session is over (a dropped connection is not). */
    record Ended(String doc) implements CollabMessage {}

    /** The most positions one {@link Ask} carries. */
    int MAX_AT = 16;

    /** The longest {@link Ask#what()} accepted. */
    int MAX_WHAT = 32;

    /**
     * Guest → host: a question for the host's language server about this document ({@code what}: hover, completion,
     * …), asked on the host's document at {@code revision} — a guest asks only while it has no edit in flight, so
     * {@code at}, its positions, are exactly where it means. {@code args} is the rest, as JSON; {@code id} pairs it
     * with the {@link Answer}.
     */
    record Ask(String doc, int id, int revision, String what, int[] at, String args) implements CollabMessage {}

    /**
     * Host → the guest that asked: the answer to {@link Ask} {@code id}, as JSON whose positions are on the host's
     * document at {@code revision}; null when there is none (no server, refused, or the question came too late).
     */
    record Answer(
            String doc, int id, int revision, @Nullable String result) implements CollabMessage {}

    /**
     * Host → guests: what its language server says about the document now — the features it answers and the
     * problems it found, as JSON whose positions are on the host's document at {@code revision}.
     */
    record Language(String doc, int revision, String state) implements CollabMessage {}
}
