package com.editora.objective;

import java.util.List;

/**
 * A change asked of an objective. The {@code Run*} commands and {@link Interrupted} come from {@link
 * ObjectiveReconciler}, which watches the runs; the rest come from the developer. Commands are idempotent: one whose
 * effect already holds changes nothing ({@link ObjectiveTransitions.Unchanged}). Only the developer's commands end an
 * objective.
 */
public sealed interface ObjectiveCommand {

    /** A run started a turn. */
    record RunWorking() implements ObjectiveCommand {}

    /** A run waits on the developer: a permission, a question or a plan. */
    record RunWaiting() implements ObjectiveCommand {}

    /** A run's turn ended in an error. */
    record RunFailed() implements ObjectiveCommand {}

    /** Every run finished its turn. */
    record RunDone() implements ObjectiveCommand {}

    /** The runs went idle with no turn finished: the developer stopped them. */
    record RunStopped() implements ObjectiveCommand {}

    /** The app quit while a run worked or waited on a question; its agent and its question are gone. */
    record Interrupted() implements ObjectiveCommand {}

    /** The developer accepts the result; {@code overrideUnmet} accepts it with criteria not met, recorded so. */
    record Accept(boolean overrideUnmet) implements ObjectiveCommand {}

    /** The developer cancels the objective. */
    record Cancel() implements ObjectiveCommand {}

    /** The developer gives the objective up. */
    record GiveUp() implements ObjectiveCommand {}

    /** The developer marks criterion {@code criterionId}. */
    record SetCriterion(String criterionId, Criterion.Status status) implements ObjectiveCommand {}

    /**
     * The developer revises the outcome and the criteria. A criterion whose text is unchanged keeps its id and status;
     * a new text is a new, unchecked criterion.
     */
    record Revise(String outcome, List<String> criteria) implements ObjectiveCommand {
        public Revise {
            criteria = List.copyOf(criteria);
        }
    }

    /** The objective's brief went to run {@code runId}'s agent. Recorded only. */
    record BriefSent(String runId) implements ObjectiveCommand {}
}
