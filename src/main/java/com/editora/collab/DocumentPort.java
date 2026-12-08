package com.editora.collab;

import java.util.Map;

/**
 * What a sync endpoint needs from the editor holding the document. The editor implements it on the FX thread;
 * tests implement it over a plain string.
 */
public interface DocumentPort {

    /** The whole document now: the snapshot a joining guest starts from. */
    String text();

    /**
     * The document's length now, in UTF-16 units. The endpoints compare it with what each edit should leave, after
     * every edit: an editor that changed what it was given (a text area that turns {@code \r\n} into {@code \n})
     * is out of step and is resynced. Override it when {@link #text()} is costly.
     */
    default int length() {
        return text().length();
    }

    /** Applies an edit someone else made, already in this document's terms. Must not be reported back as local. */
    void applyRemote(TextOp op, String peer);

    /** Replaces the whole document (the first snapshot, or a resync). Must not be reported back as local. */
    void reset(String text);

    /** The other participants' selections, in this document's terms, after any change to any of them. */
    void peers(Map<String, Selection> selections);

    /** The session is over for this document: the link closed or the host left. */
    void ended();

    /**
     * A guest fell out of step and asked the host for the document again: hold edits (make the document read-only)
     * until the next {@link #reset}.
     */
    default void outOfStep() {}

    /**
     * The host's copy replaced this guest's ({@link #reset}) while edits made here had not reached it: they are not
     * in the document. {@code yours} is this document as it was just before, so they can be shown and taken back.
     */
    default void unsentEditsLost(String yours) {}

    /** A guest's connection dropped; it waits to be taken back. Hold edits until {@link #reconnected}. */
    default void disconnected() {}

    /** A guest is back in step after a dropped connection. */
    default void reconnected() {}

    /**
     * What the host's language server says about this document now ({@link CollabMessage.Language}): JSON whose
     * positions {@code positions} carries into this document while this runs.
     */
    default void language(String state, GuestEndpoint.Positions positions) {}
}
