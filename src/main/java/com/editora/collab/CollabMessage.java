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

    /** Guest → host: an edit made on the host's document at {@code revision}, with the guest's selection after it. */
    record Submit(
            String doc, int revision, TextOp op, @Nullable Selection selection) implements CollabMessage {}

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
}
