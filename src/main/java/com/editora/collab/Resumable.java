package com.editora.collab;

/**
 * A guest's side of a session that outlives a dropped connection: one document ({@link GuestEndpoint}) or a whole
 * shared project ({@link GuestShare}). The network layer reconnects and hands it the new connection, or gives up.
 */
public interface Resumable {

    /** Whether the session is over (nothing to resume). */
    boolean isEnded();

    /** Takes up the session again over {@code link}, a new connection the host welcomed back. */
    void resume(CollabLink link);

    /** Gives up on the dropped connection: the session is over. */
    void abandon();
}
