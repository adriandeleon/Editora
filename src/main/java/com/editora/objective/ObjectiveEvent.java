package com.editora.objective;

import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * One line of an objective's event log ({@code objectives/<id>.events.jsonl}): what happened, in order. Holds ids,
 * states, short keys and the developer's own short texts, never a tool's output.
 *
 * @param seq 1 for the first event of an objective, one more for each after; never reused
 * @param at when (epoch ms)
 * @param kind what happened
 * @param from the state before, for {@link Kind#STATE}; else null
 * @param to the state after, for {@link Kind#STATE}; else null
 * @param detail a reason key, a criterion id and its status, a run id, or the outcome; empty for none
 */
public record ObjectiveEvent(
        long seq,
        long at,
        Kind kind,
        @Nullable ObjectiveState from,
        @Nullable ObjectiveState to,
        String detail) {

    /** What an event records. */
    public enum Kind {
        /** Made; {@code detail} is the first run's id. */
        CREATED,
        /** The state changed; {@code detail} is the reason key, or empty. */
        STATE,
        /** A criterion's status changed, by the developer or by evidence; {@code detail} is {@code <id>=<status>}. */
        CRITERION,
        /** The outcome or criteria were revised; {@code detail} is the new revision. */
        REVISED,
        /** The brief went to a run's agent; {@code detail} is the run id. */
        BRIEF_SENT,
        /** A run's agent put a decision to the developer; {@code detail} is its id (O3). */
        DECISION_ASKED,
        /** The developer answered a decision; {@code detail} is {@code <id>=<status>}. */
        DECISION_ANSWERED,
        /** A decision's time limit passed with no answer; {@code detail} is its id (C6). */
        DECISION_EXPIRED,
        /** A decision was written as an architecture decision record; {@code detail} is its id (C6). */
        DECISION_RECORDED,
        /** How a criterion is checked changed; {@code detail} is {@code <id>=<kind>} (O4). */
        CHECK,
        /** Evidence was recorded; {@code detail} is its id and source, {@code <id>=<source>} (O4). */
        EVIDENCE,
        /** Evidence went stale (its files changed); {@code detail} is the ids, comma-separated (O4). */
        EVIDENCE_STALE,
        /** Its base was kept; {@code detail} is the base's tree, abbreviated (O5). */
        BASE,
        /**
         * A test ran on the base and its result was recorded; {@code detail} is the evidence's id and what it showed,
         * {@code <id>=<result>} (O5).
         */
        FAIL_BEFORE,
        /**
         * The plan was revised: a step added, dropped or reworded, or the plan set first (O6); {@code detail} is {@code
         * r<revision> +<added> -<dropped> ~<reworded>}, and {@code scope} after when it changed the scope.
         */
        PLAN,
        /** The developer changed the plan; {@code detail} is {@code r<revision> <kind> <step id>} (C5). */
        PLAN_EDIT,
        /** A turn's files were kept for the steps it completed; {@code detail} is {@code <ids, commas>=<turn>} (C5). */
        CHECKPOINT,
        /** A plan step's status changed; {@code detail} is {@code <step id>=<status>} (O6). */
        STEP,
        /** A turn that changed files was recorded for review; {@code detail} is {@code <run>#<turn>=<files>} (O8). */
        TURN,
        /**
         * The developer accepted a review group or asked for its revision; {@code detail} is {@code <key>=<status>}, the
         * note kept out of the log (O8).
         */
        REVIEW,
        /** A role was added; {@code detail} is {@code <run id>=<role>} (O10). */
        ROLE,
        /** The budget's limits were set; {@code detail} is {@code <turns>/<minutes>/<cost>}, 0 for none (O10). */
        BUDGET_SET,
        /** The budget was spent; {@code detail} is the limit: {@code turns}, {@code minutes} or {@code cost} (O10). */
        BUDGET,
        /** A draft was started; {@code detail} is its lead run's id (C2). */
        STARTED,
        /** Its lead's agent suggested criteria; {@code detail} is how many were new (C3). */
        SUGGESTED,
        /** The developer added a suggested criterion; {@code detail} is its new id (C3). */
        SUGGESTION_ADDED,
        /** The developer dropped a suggested criterion; {@code detail} is how many still wait (C3). */
        SUGGESTION_DROPPED,
        /** Its coordinator gave a step to a run; {@code detail} is {@code <step id>=<owner's name>} (C8). */
        ASSIGNED,
        /** A role's changes were merged into the lead's folder; {@code detail} is {@code <run id>=<files>} (C8). */
        ROLE_MERGED,
        /** The lead's files were brought into a role's worktree; {@code detail} is the run's id (C8). */
        ROLE_UPDATED,
        /** The developer let a role change files outside its steps; {@code detail} is {@code <run id>=<files>} (C8). */
        ROLE_ALLOWED,
        /** A role's report was kept; {@code detail} is {@code <artifact id>=<run id>} (C8). */
        REPORT,
        /**
         * It went on to another stage of its recipe; {@code detail} is the new stage's number, from 1, one past the last
         * once all are passed; with {@code  you} after when the developer put it there (C9).
         */
        STAGE,
        /** A turn changed files its limits did not permit; {@code detail} is {@code <run>#<turn>=<files>} (C9). */
        BREACH,
        /** The developer approved its lead's plan (C10). */
        PLAN_APPROVED,
        /**
         * The developer put its files back to a point of its timeline; {@code detail} is {@code <point>=<restore id>}
         * (C10).
         */
        RESTORED,
        /** A fork of it was started; {@code detail} is {@code <point>=<objective id>} (C10). */
        FORKED,
        /** It is a fork; {@code detail} is {@code <point>=<objective id>}, of the objective it was forked from (C10). */
        FORK_OF,
        /** The developer pinned a file, left one out or took its mark away; {@code detail} is {@code <mark>=<path>} (C11). */
        CONTEXT,
        /** The developer took the files over (C12). */
        TAKEN_OVER,
        /**
         * The developer gave the files back; {@code detail} is how many they changed, empty when not known (C12).
         */
        GIVEN_BACK,
        /** Another run leads it; {@code detail} is {@code <run id>=<agent id>} (C13). */
        HANDED_OFF,
        /** A newer build's event. */
        OTHER;

        static Kind parse(@Nullable String name) {
            if (name != null) {
                try {
                    return valueOf(name.strip().toUpperCase(Locale.ROOT).replace('-', '_'));
                } catch (IllegalArgumentException unknown) {
                    // a newer build's kind
                }
            }
            return OTHER;
        }
    }

    public ObjectiveEvent {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(detail, "detail");
    }

    /** An event with no state change. */
    static ObjectiveEvent of(long at, Kind kind, String detail) {
        return new ObjectiveEvent(0, at, kind, null, null, detail);
    }

    /** A state change. */
    static ObjectiveEvent state(long at, ObjectiveState from, ObjectiveState to, @Nullable String reason) {
        return new ObjectiveEvent(0, at, Kind.STATE, from, to, reason == null ? "" : reason);
    }

    ObjectiveEvent withSeq(long value) {
        return new ObjectiveEvent(value, at, kind, from, to, detail);
    }
}
