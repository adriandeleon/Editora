package com.editora.objective;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * Where an objective is in its life (docs/design/ade/BLUEPRINT.md §15). The first slice (O1) drives {@link #READY},
 * {@link #RUNNING}, {@link #WAITING_FOR_DECISION}, {@link #PAUSED}, {@link #REVIEW_READY} and the three ends; the others
 * are named now so that a later build's index reads in this one.
 */
public enum ObjectiveState {
    /** Being written; not yet given to an agent. */
    DRAFT,
    /** The agent proposes criteria and a plan (O2). */
    PLANNING,
    /** Defined; no run is working on it. */
    READY,
    /** A run is working on it. */
    RUNNING,
    /** A run waits on the developer: a permission, a question, a plan, or a failed turn to retry or give up. */
    WAITING_FOR_DECISION,
    /** Asked to pause; waiting for the safe boundary (later). */
    PAUSING,
    /** No run is working: stopped by the developer, or cut off by a quit. */
    PAUSED,
    /** Checking the criteria's evidence (O4). */
    VERIFYING,
    /** The runs finished; the developer reviews and accepts, revises or gives up. */
    REVIEW_READY,
    /** Being merged, pushed or opened as a pull request (later). */
    INTEGRATING,
    /** Accepted by the developer. */
    COMPLETED,
    /** Given up by the developer. */
    FAILED,
    /** Cancelled by the developer. */
    CANCELLED;

    /** Whether nothing more happens to an objective in this state. Only the developer puts one here. */
    public boolean terminal() {
        return this == COMPLETED || this == FAILED || this == CANCELLED;
    }

    /** The state stored as {@code name}, case-insensitively; {@link #PAUSED} for a value a newer build added. */
    static ObjectiveState parse(@Nullable String name) {
        if (name != null) {
            try {
                return valueOf(name.strip().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException unknown) {
                // A newer build's state: paused is the one that starts nothing and loses nothing.
            }
        }
        return PAUSED;
    }
}
