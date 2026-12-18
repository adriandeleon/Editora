package com.editora.objective;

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
     * The developer revises the outcome, the constraints, the criteria or the policy, as {@code spec} has them all. A
     * criterion whose text is unchanged keeps its id and status; a new text is a new, unchecked criterion.
     */
    record Revise(ObjectiveSpec spec) implements ObjectiveCommand {}

    /** The objective's brief went to run {@code runId}'s agent. Recorded only. */
    record BriefSent(String runId) implements ObjectiveCommand {}

    /**
     * A run's agent puts a decision to the developer (its {@code request_decision} tool, O3). The same question asked
     * again by the same run while the first is open changes nothing.
     */
    record RequestDecision(Decision.Ask ask) implements ObjectiveCommand {}

    /**
     * The developer answers decision {@code decisionId}: {@code status} says how (never {@link
     * Decision.Status#PENDING}), {@code text} is the option chosen or their own words.
     */
    record AnswerDecision(String decisionId, Decision.Status status, String text) implements ObjectiveCommand {}

    /**
     * The developer sets how criterion {@code criterionId} is checked (O4): by hand ({@link Criterion.Kind#MANUAL}) or
     * by tests ({@link Criterion.Kind#TEST}, {@code check} naming a test class, empty for every test of the folder).
     * It is unchecked again, and evidence already recorded decides it at once.
     */
    record SetCheck(String criterionId, Criterion.Kind kind, String check) implements ObjectiveCommand {}

    /**
     * A check ran for the objective (O4): a test run Editora observed in one of its runs' folders, or a check an agent
     * reported. Recording the same run again changes nothing; its id is given here.
     */
    record RecordEvidence(Evidence evidence) implements ObjectiveCommand {}

    /**
     * {@code folder}'s files were read afresh as {@code revision} (O4): observed evidence there at other files goes
     * stale.
     */
    record FilesRead(String folder, WorkspaceRevision revision) implements ObjectiveCommand {}

    /**
     * Its base is {@code revision}: the files before its first turn, kept (O5). Taken once: a base already known stays,
     * so a later turn never moves what "before" means.
     */
    record SetBase(WorkspaceRevision revision) implements ObjectiveCommand {}

    /**
     * Its agent sent its plan (O6): {@code steps} whole, in order, from its plan list ({@link Plan.Source#AGENT_LIST})
     * or its {@code objective_plan} tool ({@link Plan.Source#TOOL}). They are matched to the steps it had, so a step
     * reworded keeps its id ({@link PlanMatcher}). An agent list never replaces a plan the tool set, and is cut at
     * {@link Plan#MAX_LIVE} steps; the tool's plan is checked and refused whole when wrong.
     */
    record UpdatePlan(Plan.Source source, java.util.List<PlanMatcher.Input> steps) implements ObjectiveCommand {
        public UpdatePlan {
            steps = java.util.List.copyOf(steps);
        }
    }

    /**
     * A run's turn ended having changed {@code turn}'s files (O8): kept for review, in place of the same turn recorded
     * before. A turn that changed no file is not kept.
     */
    record RecordTurn(TurnRecord turn) implements ObjectiveCommand {}

    /**
     * The developer accepted review group {@code key}, or asked its agent to revise it with {@code note} (O8), its
     * files' fingerprints being {@code fingerprints}: review metadata, in place of what was said of the group before.
     * It changes no file.
     */
    record MarkGroup(String key, GroupReview.Status status, String note, java.util.Map<String, String> fingerprints)
            implements ObjectiveCommand {
        public MarkGroup {
            fingerprints = java.util.Map.copyOf(fingerprints);
        }
    }

    /** The developer added {@code role}: its run works on the objective beside the lead from now (O10). */
    record AddRole(Role role) implements ObjectiveCommand {}

    /** The developer set the budget's limits; 0 is no limit (O10). What was spent is kept. */
    record SetBudget(int maxTurns, int maxMinutes, double maxCost) implements ObjectiveCommand {}

    /**
     * Run {@code runId} spent {@code turns} more ended turns and {@code ms} more of its time, and its agent reports it
     * cost {@code reported} so far (null: no report) (O10).
     */
    record Spend(
            String runId,
            int turns,
            long ms,
            @org.jspecify.annotations.Nullable Double reported) implements ObjectiveCommand {}
}
