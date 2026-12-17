package com.editora.objective;

/**
 * What one of an objective's chats is doing, as {@code com.editora.ui} maps it from the chat's record: this package
 * names chats by id only and does not depend on {@code session}.
 */
public enum RunStatus {
    /** Nothing running: new, stopped, released, or cut off by a quit. */
    IDLE,
    /** A turn is running. */
    WORKING,
    /** The chat waits on the developer. */
    NEEDS_YOU,
    /** The last turn finished. */
    DONE,
    /** The last turn ended in an error. */
    FAILED
}
