package com.editora.objective;

/**
 * A change asked of an objective. The {@code Run*} commands and {@link Interrupted} come from {@link
 * ObjectiveReconciler}, which watches the runs; the rest come from the developer. Commands are idempotent: one whose
 * effect already holds changes nothing ({@link ObjectiveTransitions.Unchanged}). Only the developer's commands end an
 * objective.
 */
public sealed interface ObjectiveCommand {

    /**
     * A run started a turn; {@code planning}: the lead's agent is in its plan mode, so a gated objective plans (C2).
     */
    record RunWorking(boolean planning) implements ObjectiveCommand {
        public RunWorking() {
            this(false);
        }
    }

    /**
     * A run waits on the developer: a permission, a question or a plan; {@code planning}: the lead's agent is in its
     * plan mode, so a gated objective's plan waits for approval (C2).
     */
    record RunWaiting(boolean planning) implements ObjectiveCommand {
        public RunWaiting() {
            this(false);
        }
    }

    /** A run's turn ended in an error. */
    record RunFailed() implements ObjectiveCommand {}

    /**
     * Every run finished its turn; {@code testsRunning}: a test run is going in one of its runs' folders, so it is
     * verified first (C2).
     */
    record RunDone(boolean testsRunning) implements ObjectiveCommand {
        public RunDone() {
            this(false);
        }
    }

    /** The runs went idle with no turn finished: the developer stopped them. */
    record RunStopped() implements ObjectiveCommand {}

    /** The app quit while a run worked or waited on a question; its agent and its question are gone. */
    record Interrupted() implements ObjectiveCommand {}

    /** The developer starts draft's lead run {@code runId} (C2): the draft is ready, its brief due to that run. */
    record Start(String runId) implements ObjectiveCommand {}

    /**
     * The developer pauses it (C2): its runs are stopped, and it is pausing until their turns end; paused at once when
     * no turn runs ({@code turnsRunning} false: a plan or a question waits with its turn ended).
     */
    record Pause(boolean turnsRunning) implements ObjectiveCommand {
        public Pause() {
            this(true);
        }
    }

    /** How an accepted objective is integrated (C2). */
    enum Integration {
        COMMIT,
        PR;

        /** Its state reason ({@link Objective.Reasons}). */
        public String reason() {
            return this == COMMIT ? Objective.Reasons.COMMIT : Objective.Reasons.PR;
        }
    }

    /**
     * The developer accepts the result to be committed or opened as a pull request (C2), {@code overrideUnmet} as for
     * {@link Accept}: it is integrating until that exists.
     */
    record Integrate(Integration how, boolean overrideUnmet) implements ObjectiveCommand {}

    /** The commit or pull request it was integrating into exists (C2): completed. */
    record Integrated() implements ObjectiveCommand {}

    /** The developer stops integrating it (C2): back to review, nothing undone. */
    record StopIntegrating() implements ObjectiveCommand {}

    /** The developer accepts the result; {@code overrideUnmet} accepts it with criteria not met, recorded so. */
    record Accept(boolean overrideUnmet) implements ObjectiveCommand {}

    /** The developer cancels the objective; {@code otherKept}: they kept another attempt at it (C13). */
    record Cancel(boolean otherKept) implements ObjectiveCommand {
        public Cancel() {
            this(false);
        }
    }

    /**
     * The developer hands the objective to another agent or model (C13): run {@code runId}, of agent {@code agent}, leads
     * it from now. The run that led it stays one of its runs.
     */
    record HandOff(String runId, String agent) implements ObjectiveCommand {}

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

    /** The time limits passed by now (C6): each pending decision past its own expires; none is approved by it. */
    record ExpireDecisions() implements ObjectiveCommand {}

    /**
     * Decision {@code decisionId} was written as an architecture decision record to {@code file}, under the folder its
     * run works in (C6). Taken after the objective has ended too: the record is written when it suits the developer.
     */
    record RecordAdr(String decisionId, String file) implements ObjectiveCommand {}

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
    record RecordEvidence(Evidence evidence, String output) implements ObjectiveCommand {
        /** Evidence with no output to keep. */
        public RecordEvidence(Evidence evidence) {
            this(evidence, "");
        }
    }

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
     * The developer puts it in the recipe's stage at {@code place}, from 0, or past them all for the number of stages
     * (C9): back to work on one again, or on although a gate is not open.
     */
    record SetStage(int place) implements ObjectiveCommand {}

    /**
     * Run {@code runId}'s turn {@code turn} changed {@code files} that its stage, policies or agent file did not let it
     * change, as its agent asked nobody first (C9): said and logged, nothing is undone.
     */
    record NoteBreach(String runId, int turn, java.util.List<String> files) implements ObjectiveCommand {
        public NoteBreach {
            files = java.util.List.copyOf(files);
        }
    }

    /**
     * The developer changes the plan (C5): {@code kind} on step {@code stepId}. {@code value}: for INSERT the new step's
     * text, {@code stepId} being the step it goes after, empty for first; for MOVE {@code up} or {@code down}; for
     * REASSIGN the run that does it, a role's, empty for the lead; else empty. Each is a revision, told to the lead.
     */
    record EditPlan(PlanEdit.Kind kind, String stepId, String value) implements ObjectiveCommand {}

    /** Its lead was told of the developer's changes to the plan, those up to plan revision {@code revision} (C5). */
    record PlanTold(int revision) implements ObjectiveCommand {}

    /** The turn that completed plan steps {@code steps} ended, its files kept as {@code checkpoint} (C5). */
    record KeepCheckpoint(PlanStep.Checkpoint checkpoint, java.util.List<String> steps) implements ObjectiveCommand {
        public KeepCheckpoint {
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

    /**
     * Its coordinator, run {@code by}, gives plan steps to its runs (C8): each is a change to the plan the lead is told
     * of, as the developer's are. All of them, or none when one is wrong.
     */
    record AssignSteps(String by, java.util.List<Assignment> steps) implements ObjectiveCommand {
        public AssignSteps {
            steps = java.util.List.copyOf(steps);
        }

        /**
         * One step given.
         *
         * @param stepId the step
         * @param run the run that does it from now, empty for the lead
         * @param files the files it is to change; null to keep those it has
         */
        public record Assignment(
                String stepId, String run, java.util.@org.jspecify.annotations.Nullable List<String> files) {}
    }

    /**
     * Role {@code runId}'s own worktree and the lead's folder were brought together (C8): {@code base} is the commit of
     * the files both have of each other. {@code merged}: the role's changes are in the lead's folder; else only the
     * lead's are in the role's.
     */
    record RoleBrought(String runId, String base, boolean merged) implements ObjectiveCommand {}

    /** The developer lets role {@code runId} change {@code files}, outside its steps (C8). */
    record AllowFiles(String runId, java.util.List<String> files) implements ObjectiveCommand {
        public AllowFiles {
            files = java.util.List.copyOf(files);
        }
    }

    /** Role {@code runId} ended turn {@code turn} saying {@code text}, redacted: kept as its report (C8). */
    record KeepReport(String runId, int turn, String text) implements ObjectiveCommand {}

    /** The developer set the budget's limits; 0 is no limit (O10). What was spent is kept. */
    record SetBudget(int maxTurns, int maxMinutes, double maxCost) implements ObjectiveCommand {}

    /**
     * Its lead's agent suggests acceptance criteria (C3, {@code suggest_criteria}): each waits for the developer to add
     * or drop it. Texts already among its criteria or its suggestions are skipped.
     */
    record Suggest(java.util.List<String> texts) implements ObjectiveCommand {
        public Suggest {
            texts = java.util.List.copyOf(texts);
        }
    }

    /** The developer adds suggested criterion {@code text}: a new manual criterion, a revision (C3). */
    record AddSuggestion(String text) implements ObjectiveCommand {}

    /** The developer drops suggested criterion {@code text} (C3). */
    record DropSuggestion(String text) implements ObjectiveCommand {}

    /**
     * Run {@code runId} spent {@code turns} more ended turns and {@code ms} more of its time, and its agent reports it
     * cost {@code reported} so far (null: no report) (O10).
     */
    record Spend(
            String runId,
            int turns,
            long ms,
            @org.jspecify.annotations.Nullable Double reported) implements ObjectiveCommand {}

    /** The developer approved its lead's plan (C10): logged, its state follows the run. */
    record PlanApproved() implements ObjectiveCommand {}

    /**
     * The developer put the files of the lead's folder back to point {@code target} of its timeline (C10), {@code
     * files} of them changed; those there before are kept as {@code tree}. {@code runs} work in that folder, and are
     * told with their next prompt.
     */
    record Restored(String target, String tree, int files, java.util.List<String> runs) implements ObjectiveCommand {
        public Restored {
            runs = java.util.List.copyOf(runs);
        }
    }

    /** Run {@code runId} was told that its files were put back (C10). */
    record RestoreTold(String runId) implements ObjectiveCommand {}

    /** Objective {@code objectiveId} was forked from it at point {@code point} (C10). */
    record Forked(String point, String objectiveId) implements ObjectiveCommand {}

    /** The developer pins {@code path} for its runs, leaves it out, or takes its mark away (C11). */
    record MarkContext(String path, ObjectiveContext.Mark mark) implements ObjectiveCommand {}

    /** Run {@code runId} was told which files are pinned and left out (C11). */
    record ContextTold(String runId) implements ObjectiveCommand {}

    /**
     * The developer takes the files over (C12): it is paused, or pausing while {@code turnsRunning}, until they give
     * them back.
     */
    record TakeOver(boolean turnsRunning) implements ObjectiveCommand {}

    /** Every turn ended after a Take Over; the repository's files then are {@code tree}, empty when not kept (C12). */
    record TakenOver(String tree) implements ObjectiveCommand {}

    /**
     * The developer gives the files back (C12), {@code files} changed, relative to the lead's folder; null when that is
     * not known. {@code runs} work in that folder, and are told with their next prompt.
     */
    record GiveBack(java.util.@org.jspecify.annotations.Nullable List<String> files, java.util.List<String> runs)
            implements ObjectiveCommand {
        public GiveBack {
            files = files == null ? null : java.util.List.copyOf(files);
            runs = java.util.List.copyOf(runs);
        }
    }

    /** Run {@code runId} was told what the developer changed (C12). */
    record GiveBackTold(String runId) implements ObjectiveCommand {}
}
