package com.editora.objective;

import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * One change the developer, or the objective's coordinator (C8), made to its plan (C5, docs/design/ade/objectives.md),
 * kept on the plan until
 * its lead is told of it ({@link Plan#untold}): meanwhile the lead's own list does not undo it.
 *
 * @param revision the plan revision it made
 * @param kind what it did
 * @param stepId the step it was made to
 * @param value where it was put, the id of the step before it and empty for first ({@link Kind#INSERT}, {@link
 *     Kind#MOVE}); the run it was given to, empty for the lead ({@link Kind#REASSIGN}); else empty
 * @param by the run that made it, the objective's coordinator (C8); empty for the developer
 */
public record PlanEdit(int revision, Kind kind, String stepId, String value, String by) {

    /** The developer's. */
    public PlanEdit(int revision, Kind kind, String stepId, String value) {
        this(revision, kind, stepId, value, "");
    }

    /** What a change of the developer's does. */
    public enum Kind {
        /** A new step. */
        INSERT,
        /** A step moved up or down the list. */
        MOVE,
        /** A done step to be done again. */
        RETRY,
        /** A step not to be done. */
        CANCEL,
        /** A step given to another of the objective's runs. */
        REASSIGN;

        static @Nullable Kind parse(@Nullable String name) {
            if (name != null) {
                try {
                    return valueOf(name.strip().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException unknown) {
                    // a newer build's kind: not told by this one
                }
            }
            return null;
        }
    }

    public PlanEdit {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(stepId, "stepId");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(by, "by");
    }
}
