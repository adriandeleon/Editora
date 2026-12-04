package com.editora.collab;

import java.io.Serial;

/** A guest sent an edit or selection against a revision the host no longer remembers: it needs a fresh snapshot. */
public final class StaleRevisionException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    private final int revision;
    private final int oldest;

    public StaleRevisionException(int revision, int oldest) {
        super("revision " + revision + " is older than the host's oldest, " + oldest);
        this.revision = revision;
        this.oldest = oldest;
    }

    /** The revision the guest sent against. */
    public int revision() {
        return revision;
    }

    /** The oldest revision the host still had. */
    public int oldest() {
        return oldest;
    }
}
