package com.editora.objective;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * The objective's state machine (docs/design/ade/gap-analysis.md §7): every change to an {@link Objective} is a {@link
 * ObjectiveCommand} applied here, and gives the objective after it and the events to log, or says why it was refused.
 * Pure.
 *
 * <p>The rules:
 *
 * <ul>
 *   <li>A run that works makes the objective {@link ObjectiveState#RUNNING}, from any state but a draft or an end; a
 *       review that sends the agent back to work is a revision.
 *   <li>A run that asks makes it {@link ObjectiveState#WAITING_FOR_DECISION}; so does a failed turn (retry or give
 *       up).
 *   <li>Runs that finish make it {@link ObjectiveState#REVIEW_READY}, or {@link ObjectiveState#WAITING_FOR_DECISION}
 *       while a decision its agent asked waits for an answer. A finished turn never completes it.
 *   <li>A decision an agent asks waits until the developer answers it: no time, restart or later turn answers it.
 *       When every one it waits for has passed its time limit it is paused, and says so (C6).
 *   <li>A stop or a quit while working or asking makes it {@link ObjectiveState#PAUSED}, with the reason. A Pause or a
 *       Stop pressed makes it {@link ObjectiveState#PAUSING} first, until its runs' turns end (C2).
 *   <li>A draft ({@link ObjectiveState#DRAFT}) has no run until Start gives it its lead (C2). A gated objective whose
 *       lead's agent is in its plan mode is {@link ObjectiveState#PLANNING}. Runs done while a test runs, or while a
 *       criterion checked by tests rests on stale evidence, make it {@link ObjectiveState#VERIFYING}. Accepted to be
 *       committed or opened as a pull request, it is {@link ObjectiveState#INTEGRATING} until that exists (C2).
 *   <li>A criterion checked by tests is met only by a test run Editora observed at the current files, never by
 *       anyone's word: its status follows the evidence ({@link EvidenceRules}), and the developer cannot set it.
 *       Evidence goes stale when its folder's files are read again and differ.
 *   <li>Its agent's plan is kept as steps whose ids last through rewordings ({@link PlanMatcher}); a step added,
 *       dropped or reworded is a revision, a status alone is not. A plan the agent set with its tool is not replaced by
 *       its plan list, and a step that names a criterion is done only when that criterion is met ({@link Plan}).
 *   <li>A recipe worked in order (C9) has one stage at a time: the next opens once the gate of the one before does, and
 *       a step of a later stage cannot be begun before ({@link RecipeUse}). Only the developer puts it in another.
 *   <li>Only the developer ends it: Accept (refused while a run works or asks, and while a criterion is unmet unless
 *       they override), Cancel or Give up (refused while a run works or asks).
 *   <li>Nothing changes an ended objective.
 * </ul>
 */
public final class ObjectiveTransitions {

    /** What a command did. */
    public sealed interface Result {}

    /**
     * The command changed the objective.
     *
     * @param objective the objective after it, {@link Objective#seq} at its last event
     * @param events what to log, numbered from the objective's previous {@code seq + 1}
     */
    public record Changed(Objective objective, List<ObjectiveEvent> events) implements Result {
        public Changed {
            events = List.copyOf(events);
        }
    }

    /** The command's effect already held. */
    public record Unchanged() implements Result {}

    /**
     * The command is not allowed now.
     *
     * @param reason a short key ({@code ade.objective.refused.<key>}): {@code ended}, {@code busy}, {@code unmet},
     *     {@code notNow}, {@code unknownCriterion}, {@code blankOutcome}, {@code blankQuestion}, {@code
     *     tooManyDecisions}, {@code unknownBlocked}, {@code unknownDecision}, {@code answered}, {@code decisionWaits}, {@code byEvidence}, {@code kindNotYet}, {@code checkMissing}, or for a plan set by
     *     {@code objective_plan} {@code emptyPlan}, {@code tooManySteps}, {@code blankStep}, {@code badDependency},
     *     {@code planCycle}, {@code unknownCriterion}, {@code unknownStage}, {@code noStage} or {@code laterStage} (C9), or for a role (O10, C8) {@code knownRun}, {@code tooManyRoles},
     *     {@code oneCoordinator}, {@code notCoordinator}, {@code noSteps}, {@code unknownStep}, {@code unknownRole} or {@code stepDone},
     *     or for files put back (C10) {@code unknownPoint}, or for a file pinned or left out (C11) what
     *     {@link ObjectiveContext#refusal} gives
     */
    public record Refused(String reason) implements Result {}

    private static final Unchanged UNCHANGED = new Unchanged();

    /** Where a run's activity can move the objective from; any other state ignores it. */
    private static final Set<ObjectiveState> RUN_MAY_MOVE = EnumSet.of(
            ObjectiveState.PLANNING,
            ObjectiveState.READY,
            ObjectiveState.RUNNING,
            ObjectiveState.WAITING_FOR_DECISION,
            ObjectiveState.PAUSING,
            ObjectiveState.PAUSED,
            ObjectiveState.VERIFYING,
            ObjectiveState.REVIEW_READY);

    /** As {@link #RUN_MAY_MOVE}, but not while pausing: its runs still work until their turns end (C2). */
    private static final Set<ObjectiveState> RUN_MAY_MOVE_UNLESS_PAUSING = EnumSet.of(
            ObjectiveState.PLANNING,
            ObjectiveState.READY,
            ObjectiveState.RUNNING,
            ObjectiveState.WAITING_FOR_DECISION,
            ObjectiveState.PAUSED,
            ObjectiveState.VERIFYING,
            ObjectiveState.REVIEW_READY);

    /** At most this many decisions of one objective wait on the developer at once. */
    public static final int MAX_PENDING_DECISIONS = 3;

    private ObjectiveTransitions() {}

    /** A new objective, as {@link Objective#create} makes it, with its first event. */
    public static Changed create(
            String id, String projectFolder, String outcome, List<String> criteria, String runId, long now) {
        return create(id, projectFolder, ObjectiveSpec.of(outcome, criteria), runId, now);
    }

    /** A new objective as {@code spec} asks, with its first event. */
    public static Changed create(String id, String projectFolder, ObjectiveSpec spec, String runId, long now) {
        Objective made = Objective.create(id, projectFolder, spec, runId, now);
        if (made.outcome().isEmpty()) {
            throw new IllegalArgumentException("An objective needs an outcome");
        }
        return numbered(made, madeEvents(made, runId, now));
    }

    /** A new draft as {@code spec} asks, with its first event (C2): no run until it is started. */
    public static Changed createDraft(String id, String projectFolder, ObjectiveSpec spec, long now) {
        Objective made = Objective.draft(id, projectFolder, spec, now);
        if (made.outcome().isEmpty()) {
            throw new IllegalArgumentException("An objective needs an outcome");
        }
        return numbered(made, madeEvents(made, "", now));
    }

    /** A new objective's events: made, and its budget's limits when it starts with some (C3). */
    private static List<ObjectiveEvent> madeEvents(Objective made, String runId, long now) {
        List<ObjectiveEvent> events = new ArrayList<>();
        events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.CREATED, runId));
        Budget b = made.budget();
        if (b.maxTurns() > 0 || b.maxMinutes() > 0 || b.maxCost() > 0) {
            events.add(ObjectiveEvent.of(
                    now, ObjectiveEvent.Kind.BUDGET_SET, b.maxTurns() + "/" + b.maxMinutes() + "/" + b.maxCost()));
        }
        return events;
    }

    /**
     * {@code command} applied to {@code objective} at {@code now} (epoch ms); then, when what it changed opened its
     * stage's gate, the objective goes on to the next stage of its recipe (C9).
     */
    public static Result apply(Objective objective, ObjectiveCommand command, long now) {
        Result result = applied(objective, command, now);
        if (!(result instanceof Changed c)
                || command instanceof ObjectiveCommand.SetStage
                || c.objective().state().terminal()) {
            return result;
        }
        Objective after = c.objective();
        RecipeUse next = after.recipe().advanced(after);
        if (next.equals(after.recipe())) {
            return c;
        }
        Changed on = numbered(
                after.withRecipe(next, now),
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.STAGE, String.valueOf(next.at() + 1))));
        List<ObjectiveEvent> events = new ArrayList<>(c.events());
        events.addAll(on.events());
        return new Changed(on.objective(), events);
    }

    private static Result applied(Objective objective, ObjectiveCommand command, long now) {
        Objects.requireNonNull(command, "command");
        ObjectiveState state = objective.state();
        if (state.terminal()) {
            if (command instanceof ObjectiveCommand.RecordAdr r) {
                return recordAdr(objective, r, now);
            }
            if (command instanceof ObjectiveCommand.Forked f) {
                return forked(objective, f, now); // C10: one that ended can still be tried another way
            }
            return command instanceof ObjectiveCommand.BriefSent ? UNCHANGED : new Refused("ended");
        }
        return switch (command) {
            case ObjectiveCommand.RunWorking w ->
                pausedBySpentBudget(objective) // a run still listed as working is being stopped (O10)
                                || pausedByTakeOver(objective) // C12
                        ? UNCHANGED
                        : byRun(
                                objective,
                                w.planning() && objective.policy().autonomy() != ObjectivePolicy.Autonomy.AUTONOMOUS
                                        ? ObjectiveState.PLANNING // C2: a gated objective's agent in its plan mode
                                        : ObjectiveState.RUNNING,
                                null,
                                now,
                                RUN_MAY_MOVE_UNLESS_PAUSING);
            case ObjectiveCommand.RunWaiting w ->
                pausedByTakeOver(objective) // C12
                        ? UNCHANGED
                        : byRun(
                                objective,
                                w.planning() && objective.policy().autonomy() != ObjectivePolicy.Autonomy.AUTONOMOUS
                                        ? ObjectiveState.PLANNING // C2: its plan waits for approval
                                        : ObjectiveState.WAITING_FOR_DECISION,
                                Objective.Reasons.ASKED,
                                now,
                                RUN_MAY_MOVE_UNLESS_PAUSING);
            case ObjectiveCommand.RunFailed f ->
                objective.state() == ObjectiveState.PAUSING
                        ? move(objective, ObjectiveState.PAUSED, pausedReason(objective), now) // C2: its turn ended
                        : byRun(
                                objective,
                                ObjectiveState.WAITING_FOR_DECISION,
                                Objective.Reasons.RUN_FAILED,
                                now,
                                EnumSet.of( // not READY: a run done before the objective was made has not worked on it
                                        ObjectiveState.PLANNING,
                                        ObjectiveState.RUNNING,
                                        ObjectiveState.WAITING_FOR_DECISION,
                                        ObjectiveState.VERIFYING));
            case ObjectiveCommand.RunDone d -> runDone(objective, d.testsRunning(), now);
            case ObjectiveCommand.RunStopped s ->
                busy(objective) ? move(objective, ObjectiveState.PAUSED, pausedReason(objective), now) : UNCHANGED;
            case ObjectiveCommand.Interrupted i ->
                busy(objective)
                        ? move(
                                objective,
                                ObjectiveState.PAUSED,
                                objective.handover().on()
                                        ? Objective.Reasons.TAKEN_OVER
                                        : Objective.Reasons.INTERRUPTED,
                                now)
                        : UNCHANGED;
            case ObjectiveCommand.Accept a -> accept(objective, a.overrideUnmet(), now);
            case ObjectiveCommand.Start st -> start(objective, st.runId(), now);
            case ObjectiveCommand.Pause p -> pause(objective, p.turnsRunning(), now);
            case ObjectiveCommand.Integrate in -> integrate(objective, in, now);
            case ObjectiveCommand.Integrated in ->
                objective.state() == ObjectiveState.INTEGRATING
                        ? move(objective, ObjectiveState.COMPLETED, ending(objective), now)
                        : UNCHANGED;
            case ObjectiveCommand.StopIntegrating st ->
                objective.state() == ObjectiveState.INTEGRATING
                        ? move(objective, ObjectiveState.REVIEW_READY, null, now)
                        : UNCHANGED;
            case ObjectiveCommand.Cancel c ->
                busy(objective)
                        ? new Refused("busy")
                        : move(
                                objective,
                                ObjectiveState.CANCELLED,
                                c.otherKept() ? Objective.Reasons.OTHER_KEPT : null,
                                now);
            case ObjectiveCommand.HandOff h -> handOff(objective, h, now);
            case ObjectiveCommand.GiveUp g ->
                busy(objective) ? new Refused("busy") : move(objective, ObjectiveState.FAILED, null, now);
            case ObjectiveCommand.SetCriterion s -> setCriterion(objective, s, now);
            case ObjectiveCommand.Revise r -> revise(objective, r, now);
            case ObjectiveCommand.BriefSent b ->
                numbered(objective, List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.BRIEF_SENT, b.runId())));
            case ObjectiveCommand.RequestDecision r -> requestDecision(objective, r.ask(), now);
            case ObjectiveCommand.AnswerDecision a -> answerDecision(objective, a, now);
            case ObjectiveCommand.ExpireDecisions e -> expireDecisions(objective, now);
            case ObjectiveCommand.RecordAdr r -> recordAdr(objective, r, now);
            case ObjectiveCommand.SetCheck c -> setCheck(objective, c, now);
            case ObjectiveCommand.RecordEvidence r ->
                recordEvidence(objective, r.evidence().withOutput(!r.output().isBlank()), now);
            case ObjectiveCommand.FilesRead f -> filesRead(objective, f, now);
            case ObjectiveCommand.SetBase b -> setBase(objective, b.revision(), now);
            case ObjectiveCommand.UpdatePlan u -> updatePlan(objective, u, now);
            case ObjectiveCommand.EditPlan e -> editPlan(objective, e, now);
            case ObjectiveCommand.SetStage g -> setStage(objective, g.place(), now);
            case ObjectiveCommand.NoteBreach b ->
                b.files().isEmpty()
                        ? UNCHANGED
                        : numbered(
                                objective,
                                List.of(ObjectiveEvent.of(
                                        now,
                                        ObjectiveEvent.Kind.BREACH,
                                        b.runId() + "#" + b.turn() + "="
                                                + b.files().size())));
            case ObjectiveCommand.PlanTold t -> planTold(objective, t.revision(), now);
            case ObjectiveCommand.KeepCheckpoint k -> keepCheckpoint(objective, k, now);
            case ObjectiveCommand.RecordTurn t -> recordTurn(objective, t.turn(), now);
            case ObjectiveCommand.MarkGroup m -> markGroup(objective, m, now);
            case ObjectiveCommand.AddRole a -> addRole(objective, a.role(), now);
            case ObjectiveCommand.AssignSteps a -> assignSteps(objective, a, now);
            case ObjectiveCommand.RoleBrought b -> roleBrought(objective, b, now);
            case ObjectiveCommand.AllowFiles a -> allowFiles(objective, a, now);
            case ObjectiveCommand.KeepReport r -> keepReport(objective, r, now);
            case ObjectiveCommand.SetBudget b -> setBudget(objective, b, now);
            case ObjectiveCommand.Suggest sg -> suggest(objective, sg.texts(), now);
            case ObjectiveCommand.AddSuggestion add -> addSuggestion(objective, add.text(), now);
            case ObjectiveCommand.DropSuggestion drop -> dropSuggestion(objective, drop.text(), now);
            case ObjectiveCommand.Spend s -> spend(objective, s, now);
            case ObjectiveCommand.PlanApproved p ->
                numbered(objective, List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.PLAN_APPROVED, "")));
            case ObjectiveCommand.Restored r -> restored(objective, r, now);
            case ObjectiveCommand.RestoreTold t -> {
                ObjectiveHistory told = objective.history().told(t.runId());
                yield told.equals(objective.history())
                        ? UNCHANGED
                        : numbered(objective.withHistory(told, now), List.of());
            }
            case ObjectiveCommand.Forked f -> forked(objective, f, now);
            case ObjectiveCommand.MarkContext m -> markContext(objective, m, now);
            case ObjectiveCommand.ContextTold t -> {
                ObjectiveContext told = objective.context().told(t.runId());
                yield told.equals(objective.context())
                        ? UNCHANGED
                        : numbered(objective.withContext(told, now), List.of());
            }
            case ObjectiveCommand.TakeOver t -> takeOver(objective, t.turnsRunning(), now);
            case ObjectiveCommand.TakenOver t -> {
                Handover settled = objective.handover().settled(t.tree());
                yield settled.equals(objective.handover()) || objective.state() != ObjectiveState.PAUSED
                        ? UNCHANGED
                        : numbered(objective.withHandover(settled, now), List.of());
            }
            case ObjectiveCommand.GiveBack g -> giveBack(objective, g, now);
            case ObjectiveCommand.GiveBackTold t -> {
                Handover told = objective.handover().told(t.runId());
                yield told.equals(objective.handover())
                        ? UNCHANGED
                        : numbered(objective.withHandover(told, now), List.of());
            }
        };
    }

    /**
     * The open decision of {@code objective} that {@code ask} asks again, if any: what {@link
     * ObjectiveCommand.RequestDecision} left unchanged.
     */
    public static java.util.Optional<Decision> sameDecision(Objective objective, Decision.Ask ask) {
        return objective.decisions().stream().filter(d -> d.sameAs(ask)).findFirst();
    }

    private static Result requestDecision(Objective objective, Decision.Ask ask, long now) {
        if (ask.question().isEmpty()) {
            return new Refused("blankQuestion");
        }
        for (String step : ask.blocks()) {
            if (objective.plan().step(step).filter(s -> !s.dropped()).isEmpty()) {
                return new Refused("unknownBlocked");
            }
        }
        Decision same = sameDecision(objective, ask).orElse(null);
        if (same != null && same.status() != Decision.Status.EXPIRED) {
            return UNCHANGED;
        }
        if (objective.pendingDecisions().size() >= MAX_PENDING_DECISIONS) {
            return new Refused("tooManyDecisions");
        }
        List<Decision> decisions = new ArrayList<>(objective.decisions());
        Decision asked;
        if (same != null) { // asked again once expired: the same decision, waiting again with its new limit (C6)
            asked = Decision.asked(same.id(), ask, now);
            decisions.replaceAll(d -> d.id().equals(asked.id()) ? asked : d);
        } else {
            asked = Decision.asked("d" + (objective.decisions().size() + 1), ask, now);
            decisions.add(asked);
        }
        Objective after = objective.withDecisions(decisions, now);
        List<ObjectiveEvent> events = new ArrayList<>();
        events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.DECISION_ASKED, asked.id()));
        ObjectiveState state = objective.state();
        if (!objective.handover().on() // C12: it waits with the rest until the files are given back
                && state != ObjectiveState.RUNNING
                && state != ObjectiveState.PAUSING
                && state != ObjectiveState.WAITING_FOR_DECISION) {
            // Asked outside a turn the window saw: it waits on the developer now. In a turn, its end says so.
            after = after.withState(ObjectiveState.WAITING_FOR_DECISION, Objective.Reasons.DECISION, now);
            events.add(
                    ObjectiveEvent.state(now, state, ObjectiveState.WAITING_FOR_DECISION, Objective.Reasons.DECISION));
        }
        return numbered(after, events);
    }

    private static Result answerDecision(Objective objective, ObjectiveCommand.AnswerDecision answer, long now) {
        Decision d = objective.decision(answer.decisionId()).orElse(null);
        if (d == null || answer.status() == Decision.Status.PENDING || answer.status() == Decision.Status.EXPIRED) {
            return new Refused("unknownDecision");
        }
        if (d.status() == answer.status() && d.answer().equals(answer.text().strip())) {
            return UNCHANGED;
        }
        if (!d.open() || (answer.status() == Decision.Status.HELD && !d.holds())) {
            return new Refused("answered"); // one the agent went on without is not blocked again
        }
        List<Decision> decisions = new ArrayList<>(objective.decisions());
        decisions.replaceAll(x -> x.id().equals(d.id()) ? x.answered(answer.status(), answer.text(), now) : x);
        Objective after = objective.withDecisions(decisions, now);
        List<ObjectiveEvent> events = new ArrayList<>();
        events.add(ObjectiveEvent.of(
                now,
                ObjectiveEvent.Kind.DECISION_ANSWERED,
                d.id() + "=" + answer.status().name()));
        return numbered(settled(after, events, now), events);
    }

    /**
     * {@code after}, its decisions just changed, in the state they leave it (C6): while it waits for decisions, or is
     * paused because they expired, it waits as long as one can still be answered in time, is paused once every one it
     * waits for has expired, and is ready for review when none holds it (the answer's prompt makes it run again). Any
     * other state stays: a turn's end looks at them.
     */
    private static Objective settled(Objective after, List<ObjectiveEvent> events, long now) {
        ObjectiveState state = after.state();
        boolean waits =
                state == ObjectiveState.WAITING_FOR_DECISION && Objective.Reasons.DECISION.equals(after.stateReason());
        boolean expired =
                state == ObjectiveState.PAUSED && Objective.Reasons.DECISION_EXPIRED.equals(after.stateReason());
        if (!waits && !expired) {
            return after;
        }
        ObjectiveState to = ObjectiveState.REVIEW_READY;
        String reason = null;
        if (!after.holdingDecisions().isEmpty()) {
            to = allExpired(after) ? ObjectiveState.PAUSED : ObjectiveState.WAITING_FOR_DECISION;
            reason = allExpired(after) ? Objective.Reasons.DECISION_EXPIRED : Objective.Reasons.DECISION;
        }
        if (to == state) {
            return after;
        }
        events.add(ObjectiveEvent.state(now, state, to, reason));
        return after.withState(to, reason, now);
    }

    /** Whether every decision {@code objective} waits for passed its time limit (C6). */
    private static boolean allExpired(Objective objective) {
        return objective.holdingDecisions().stream().allMatch(d -> d.status() == Decision.Status.EXPIRED);
    }

    /** Each pending decision past its time limit expires (C6): said, its blocks kept, nothing approved. */
    private static Result expireDecisions(Objective objective, long now) {
        List<ObjectiveEvent> events = new ArrayList<>();
        List<Decision> decisions = new ArrayList<>(objective.decisions());
        decisions.replaceAll(d -> {
            if (!d.overdue(now)) {
                return d;
            }
            events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.DECISION_EXPIRED, d.id()));
            return d.answered(Decision.Status.EXPIRED, "", 0);
        });
        if (events.isEmpty()) {
            return UNCHANGED;
        }
        return numbered(settled(objective.withDecisions(decisions, now), events, now), events);
    }

    /** A decision made was written to a file as a record of it (C6). */
    private static Result recordAdr(Objective objective, ObjectiveCommand.RecordAdr record, long now) {
        Decision d = objective.decision(record.decisionId()).orElse(null);
        if (d == null || !d.decided()) {
            return new Refused("unknownDecision");
        }
        if (d.adr().equals(record.file().strip())) {
            return UNCHANGED;
        }
        List<Decision> decisions = new ArrayList<>(objective.decisions());
        decisions.replaceAll(x -> x.id().equals(d.id()) ? x.withAdr(record.file()) : x);
        return numbered(
                objective.withDecisions(decisions, now),
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.DECISION_RECORDED, d.id())));
    }

    /**
     * Whether a run works on the objective or asks something that only its live agent can take: then it cannot be
     * ended, and a stop or a quit pauses it. A failed turn's wait is the developer's, so it is not busy.
     */
    public static boolean busy(Objective objective) {
        return objective.state() == ObjectiveState.RUNNING
                || objective.state() == ObjectiveState.PLANNING
                || objective.state() == ObjectiveState.PAUSING
                || (objective.state() == ObjectiveState.WAITING_FOR_DECISION
                        && Objective.Reasons.ASKED.equals(objective.stateReason()));
    }

    private static Result byRun(
            Objective objective, ObjectiveState to, @Nullable String reason, long now, Set<ObjectiveState> from) {
        if (!from.contains(objective.state())) {
            return UNCHANGED; // a run's activity that does not move the objective from here
        }
        return move(objective, to, reason, now);
    }

    private static Result move(Objective objective, ObjectiveState to, @Nullable String reason, long now) {
        if (objective.state() == to && Objects.equals(objective.stateReason(), reason)) {
            return UNCHANGED;
        }
        Objective after = objective.withState(to, reason, now);
        if (to.terminal() || to == ObjectiveState.INTEGRATING) {
            after = after.withHandover(Handover.ended(objective, now), now); // C12: taken as the files are
        }
        return numbered(after, List.of(ObjectiveEvent.state(now, objective.state(), to, reason)));
    }

    /**
     * Every run finished its turn: waiting while a decision waits (paused when all it waits for expired, C6); else verifying while a test runs or a test
     * criterion's evidence is stale; else ready for review. Pausing, it is paused now (C2).
     */
    private static Result runDone(Objective objective, boolean testsRunning, long now) {
        ObjectiveState state = objective.state();
        if (state == ObjectiveState.PAUSING) {
            return move(objective, ObjectiveState.PAUSED, pausedReason(objective), now);
        }
        if (state != ObjectiveState.PLANNING
                && state != ObjectiveState.RUNNING
                && state != ObjectiveState.WAITING_FOR_DECISION
                && state != ObjectiveState.VERIFYING
                && state != ObjectiveState.REVIEW_READY) {
            // Not READY: a run done before the objective was made has not worked on it. REVIEW_READY: a test run
            // started
            // or evidence gone stale since sends it back to verifying (C2).
            return UNCHANGED;
        }
        if (!objective.holdingDecisions().isEmpty()) {
            return allExpired(objective)
                    ? move(objective, ObjectiveState.PAUSED, Objective.Reasons.DECISION_EXPIRED, now)
                    : move(objective, ObjectiveState.WAITING_FOR_DECISION, Objective.Reasons.DECISION, now);
        }
        String verifying = verifying(objective, testsRunning);
        return verifying == null
                ? move(objective, ObjectiveState.REVIEW_READY, null, now)
                : move(objective, ObjectiveState.VERIFYING, verifying, now);
    }

    /**
     * Why its runs being done does not make it ready for review yet (C2): a test run going ({@link
     * Objective.Reasons#TESTS_RUNNING}), or a criterion whose evidence is older than the files
     * ({@link Objective.Reasons#STALE}); null for neither.
     */
    public static @Nullable String verifying(Objective objective, boolean testsRunning) {
        if (testsRunning) {
            return Objective.Reasons.TESTS_RUNNING;
        }
        for (Criterion c : objective.criteria()) {
            if (c.byEvidence() && c.status() == Criterion.Status.STALE) {
                return Objective.Reasons.STALE;
            }
        }
        return null;
    }

    /** A draft started on run {@code runId} (C2): ready, with that run its lead. */
    private static Result start(Objective objective, String runId, long now) {
        if (objective.state() != ObjectiveState.DRAFT) {
            return objective.runIds().contains(runId) ? UNCHANGED : new Refused("notNow");
        }
        if (runId.isBlank()) {
            return new Refused("notNow");
        }
        Objective after = objective.withLead(runId, now).withState(ObjectiveState.READY, null, now);
        return numbered(
                after,
                List.of(
                        ObjectiveEvent.of(now, ObjectiveEvent.Kind.STARTED, runId),
                        ObjectiveEvent.state(now, ObjectiveState.DRAFT, ObjectiveState.READY, null)));
    }

    /**
     * Pausing while a run works or asks (C2): its runs are stopped, and it is paused once their turns end; paused at
     * once when no turn runs, since none will end.
     */
    private static Result pause(Objective objective, boolean turnsRunning, long now) {
        ObjectiveState state = objective.state();
        if (state == ObjectiveState.PAUSING || state == ObjectiveState.PAUSED) {
            return UNCHANGED;
        }
        if (!busy(objective)) {
            return new Refused("notNow");
        }
        return turnsRunning
                ? move(objective, ObjectiveState.PAUSING, null, now)
                : move(objective, ObjectiveState.PAUSED, Objective.Reasons.STOPPED, now);
    }

    /**
     * The developer takes the files over (C12). Its runs' turns are stopped, so it pauses as Pause does; with none
     * running it is paused now, whatever it waited for. Refused for a draft and while it is integrated.
     */
    private static Result takeOver(Objective objective, boolean turnsRunning, long now) {
        if (objective.handover().on()) {
            return UNCHANGED;
        }
        ObjectiveState state = objective.state();
        if (state == ObjectiveState.DRAFT || state == ObjectiveState.INTEGRATING) {
            return new Refused("notNow");
        }
        boolean goOn = busy(objective) || state == ObjectiveState.PAUSED;
        Objective after = objective.withHandover(objective.handover().take(now, goOn), now);
        List<ObjectiveEvent> events = new ArrayList<>();
        events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.TAKEN_OVER, ""));
        ObjectiveState to = turnsRunning ? ObjectiveState.PAUSING : ObjectiveState.PAUSED;
        String reason = turnsRunning ? null : Objective.Reasons.TAKEN_OVER;
        if (state != to || !Objects.equals(objective.stateReason(), reason)) {
            events.add(ObjectiveEvent.state(now, state, to, reason));
            after = after.withState(to, reason, now);
        }
        return numbered(after, events);
    }

    /**
     * The files are given back (C12): the runs in that folder hear what changed with their next prompt, and it is where
     * it would be had they not been taken over: waiting for a decision or a spent budget, paused until its lead goes
     * on, or to be verified or reviewed again.
     */
    private static Result giveBack(Objective objective, ObjectiveCommand.GiveBack given, long now) {
        Handover.Taken taken = objective.handover().taken();
        if (taken == null) {
            return UNCHANGED;
        }
        if (!taken.ready() || objective.state() != ObjectiveState.PAUSED) {
            return new Refused("takingOver");
        }
        List<String> files = given.files();
        Objective after = objective.withHandover(objective.handover().giveBack(now, files, given.runs()), now);
        ObjectiveState to = ObjectiveState.PAUSED;
        String reason = null;
        if (!after.holdingDecisions().isEmpty()) {
            boolean expired = allExpired(after);
            to = expired ? ObjectiveState.PAUSED : ObjectiveState.WAITING_FOR_DECISION;
            reason = expired ? Objective.Reasons.DECISION_EXPIRED : Objective.Reasons.DECISION;
        } else if (after.budget().overrun() != null) {
            reason = Objective.Reasons.BUDGET;
        } else if (taken.goOn()) {
            reason = Objective.Reasons.STOPPED;
        } else if (after.review().turns().isEmpty() && after.evidence().isEmpty()) {
            to = ObjectiveState.READY; // nothing was done on it yet
        } else {
            reason = verifying(after, false);
            to = reason == null ? ObjectiveState.REVIEW_READY : ObjectiveState.VERIFYING;
        }
        return numbered(
                after.withState(to, reason, now),
                List.of(
                        ObjectiveEvent.of(
                                now,
                                ObjectiveEvent.Kind.GIVEN_BACK,
                                files == null ? "" : Integer.toString(files.size())),
                        ObjectiveEvent.state(now, objective.state(), to, reason)));
    }

    /** Accepted to be committed or opened as a pull request (C2): integrating, as {@link #accept} allows. */
    private static Result integrate(Objective objective, ObjectiveCommand.Integrate integrate, long now) {
        Result allowed = acceptable(objective, integrate.overrideUnmet());
        if (allowed != null) {
            return allowed;
        }
        return move(objective, ObjectiveState.INTEGRATING, integrate.how().reason(), now);
    }

    /** Why it cannot be accepted now, or null when it can (C2: Accept and Integrate alike). */
    private static @Nullable Result acceptable(Objective objective, boolean overrideUnmet) {
        if (busy(objective)) {
            return new Refused("busy");
        }
        if (!objective.holdingDecisions().isEmpty()) {
            return new Refused("decisionWaits"); // C6: stopped or not, what waits for an answer is not accepted over it
        }
        ObjectiveState state = objective.state();
        if (state == ObjectiveState.DRAFT
                || state == ObjectiveState.INTEGRATING
                || state == ObjectiveState.WAITING_FOR_DECISION) {
            return new Refused("notNow");
        }
        if (!objective.allMet() && !overrideUnmet) {
            return new Refused("unmet");
        }
        return null;
    }

    private static Result accept(Objective objective, boolean overrideUnmet, long now) {
        Result refused = acceptable(objective, overrideUnmet);
        if (refused != null) {
            return refused;
        }
        boolean met = objective.allMet();
        return move(
                objective,
                ObjectiveState.COMPLETED,
                met ? Objective.Reasons.ACCEPTED : Objective.Reasons.ACCEPTED_UNMET,
                now);
    }

    /**
     * How an integrating objective ended (C3): committed or its pull request opened, as it was integrating, and whether
     * every criterion was met then.
     */
    private static String ending(Objective objective) {
        boolean met = objective.allMet();
        if (Objective.Reasons.PR.equals(objective.stateReason())) {
            return met ? Objective.Reasons.PR_OPENED : Objective.Reasons.PR_OPENED_UNMET;
        }
        return met ? Objective.Reasons.COMMITTED : Objective.Reasons.COMMITTED_UNMET;
    }

    /**
     * Its lead's agent suggests {@code texts} as criteria (C3): those not already a criterion or a suggestion wait for
     * the developer, up to {@link Objective#MAX_SUGGESTED}. Refused when it has no room left for any.
     */
    private static Result suggest(Objective objective, List<String> texts, long now) {
        Set<String> known = new HashSet<>(objective.suggested());
        objective.criteria().forEach(c -> known.add(c.text()));
        List<String> next = new ArrayList<>(objective.suggested());
        int added = 0;
        boolean full = false;
        for (String text : Objective.suggestions(texts)) {
            if (known.contains(text)) {
                continue;
            }
            if (next.size() >= Objective.MAX_SUGGESTED) {
                full = true;
                break;
            }
            known.add(text);
            next.add(text);
            added++;
        }
        if (added == 0) {
            return full ? new Refused("tooManySuggestions") : UNCHANGED;
        }
        return numbered(
                objective.withSuggested(next, now),
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.SUGGESTED, Integer.toString(added))));
    }

    /**
     * The developer adds suggested criterion {@code text} (C3): a new manual criterion after the others, a revision as
     * an edit is, so the brief goes to its agent again. Refused while it is integrating, or for a text not suggested.
     */
    private static Result addSuggestion(Objective objective, String text, long now) {
        String t = text.strip();
        if (!objective.suggested().contains(t)) {
            return new Refused("unknownSuggestion");
        }
        if (objective.state() == ObjectiveState.INTEGRATING) {
            return new Refused("notNow");
        }
        int next = 0;
        for (Criterion c : objective.criteria()) {
            next = Math.max(next, number(c.id()));
        }
        String id = "c" + (next + 1);
        List<Criterion> criteria = new ArrayList<>(objective.criteria());
        criteria.add(Criterion.manual(id, t));
        List<String> left = new ArrayList<>(objective.suggested());
        left.remove(t);
        Objective revised = objective
                .revised(objective.outcome(), objective.constraints(), criteria, objective.policy(), now)
                .withSuggested(left, now);
        return numbered(
                revised,
                List.of(
                        ObjectiveEvent.of(now, ObjectiveEvent.Kind.SUGGESTION_ADDED, id),
                        ObjectiveEvent.of(now, ObjectiveEvent.Kind.REVISED, Integer.toString(revised.revision()))));
    }

    /** The developer drops suggested criterion {@code text} (C3); unchanged when it was not suggested. */
    private static Result dropSuggestion(Objective objective, String text, long now) {
        List<String> left = new ArrayList<>(objective.suggested());
        if (!left.remove(text.strip())) {
            return UNCHANGED;
        }
        return numbered(
                objective.withSuggested(left, now),
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.SUGGESTION_DROPPED, Integer.toString(left.size()))));
    }

    private static Result setCriterion(Objective objective, ObjectiveCommand.SetCriterion set, long now) {
        Criterion current = objective.criterion(set.criterionId()).orElse(null);
        if (current == null) {
            return new Refused("unknownCriterion");
        }
        if (current.byEvidence()) {
            return new Refused("byEvidence"); // only observed evidence marks it
        }
        if (current.status() == set.status()) {
            return UNCHANGED;
        }
        List<Criterion> criteria = new ArrayList<>(objective.criteria());
        criteria.replaceAll(c -> c.id().equals(set.criterionId()) ? c.withStatus(set.status(), now) : c);
        return numbered(
                objective.withCriteria(criteria, now),
                List.of(ObjectiveEvent.of(
                        now,
                        ObjectiveEvent.Kind.CRITERION,
                        set.criterionId() + "=" + set.status().name())));
    }

    private static Result revise(Objective objective, ObjectiveCommand.Revise revise, long now) {
        ObjectiveSpec spec = revise.spec();
        String outcome = spec.outcome();
        if (outcome.isEmpty()) {
            return new Refused("blankOutcome");
        }
        Map<String, Criterion> byText = new HashMap<>();
        int next = 0;
        for (Criterion c : objective.criteria()) {
            byText.putIfAbsent(c.text(), c);
            next = Math.max(next, number(c.id()));
        }
        List<Criterion> criteria = new ArrayList<>();
        for (String text : spec.criteria()) {
            String t = text.strip();
            if (t.isEmpty()) {
                continue;
            }
            Criterion kept = byText.remove(t);
            criteria.add(kept != null ? kept : Criterion.manual("c" + (++next), t));
        }
        if (outcome.equals(objective.outcome())
                && spec.constraints().equals(objective.constraints())
                && criteria.equals(objective.criteria())
                && spec.policy().equals(objective.policy())) {
            return UNCHANGED;
        }
        Objective revised = objective.revised(outcome, spec.constraints(), criteria, spec.policy(), now);
        Set<String> texts = new HashSet<>();
        criteria.forEach(c -> texts.add(c.text()));
        if (revised.suggested().stream().anyMatch(texts::contains)) { // a suggestion typed in by hand (C3)
            revised = revised.withSuggested(
                    revised.suggested().stream().filter(t -> !texts.contains(t)).toList(), now);
        }
        return numbered(
                revised,
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.REVISED, Integer.toString(revised.revision()))));
    }

    private static Result setCheck(Objective objective, ObjectiveCommand.SetCheck set, long now) {
        Criterion current = objective.criterion(set.criterionId()).orElse(null);
        if (current == null) {
            return new Refused("unknownCriterion");
        }
        if (set.kind() != Criterion.Kind.MANUAL && !Criterion.observable(set.kind())) {
            return new Refused("kindNotYet");
        }
        Criterion changed = current.withCheck(set.kind(), set.check(), now);
        if (changed.check().isEmpty()
                && (changed.kind() == Criterion.Kind.ANALYSIS || changed.kind() == Criterion.Kind.ARTIFACT)) {
            return new Refused("checkMissing"); // C4: which analyser, which file
        }
        if (current.kind() == changed.kind() && current.check().equals(changed.check())) {
            return UNCHANGED;
        }
        List<Criterion> criteria = new ArrayList<>(objective.criteria());
        criteria.replaceAll(c -> c.id().equals(changed.id()) ? changed : c);
        List<ObjectiveEvent> events = new ArrayList<>();
        events.add(ObjectiveEvent.of(
                now,
                ObjectiveEvent.Kind.CHECK,
                changed.id() + "=" + changed.kind().name()));
        return derived(objective.withCriteria(criteria, now), events, now);
    }

    private static Result recordEvidence(Objective objective, Evidence observed, long now) {
        // C8: a run in a role's own worktree ran files the objective does not have yet.
        Evidence evidence =
                objective.roleIn(observed.folder()).isPresent() ? observed.in(observed.folder(), true) : observed;
        int next = 0;
        for (Evidence e : objective.evidence()) {
            if (e.sameRun(evidence)) {
                return UNCHANGED;
            }
            next = Math.max(next, number(e.id(), 'e'));
        }
        List<Evidence> list = new ArrayList<>(objective.evidence());
        List<String> staled = evidence.source() == Evidence.Source.OBSERVED
                ? EvidenceRules.staleAt(list, evidence.folder(), evidence.revision())
                : List.of(); // the run read the folder's files at its start: older runs at other files say nothing now
        list.replaceAll(e -> staled.contains(e.id()) ? e.staled(now) : e);
        Evidence recorded = evidence.keeping(objective.criteria().stream()
                        .map(Criterion::check)
                        .filter(Criterion::namesMethod)
                        .toList())
                .withId("e" + (next + 1));
        list.add(recorded);
        while (list.size() > Objective.MAX_EVIDENCE) {
            list.remove(oldestUnneeded(objective.criteria(), list));
        }
        List<ObjectiveEvent> events = new ArrayList<>();
        FailBefore before = recorded.failBefore();
        events.add(
                before == null
                        ? ObjectiveEvent.of(
                                now,
                                ObjectiveEvent.Kind.EVIDENCE,
                                recorded.id() + "=" + recorded.source().name())
                        : ObjectiveEvent.of(
                                now,
                                ObjectiveEvent.Kind.FAIL_BEFORE,
                                recorded.id() + "=" + before.result().name()));
        if (!staled.isEmpty()) {
            events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.EVIDENCE_STALE, String.join(",", staled)));
        }
        return derived(objective.withEvidence(list, now), events, now);
    }

    /**
     * The index of the oldest of {@code evidence} that no criterion rests on (C4): many builds must not push out the
     * one test run that meets a criterion. The oldest, when each is rested on. Never the newest.
     */
    private static int oldestUnneeded(List<Criterion> criteria, List<Evidence> evidence) {
        Set<String> needed = new HashSet<>();
        for (Criterion c : criteria) {
            EvidenceRules.basis(c, evidence).ifPresent(e -> needed.add(e.id()));
        }
        for (int i = 0; i < evidence.size() - 1; i++) {
            if (!needed.contains(evidence.get(i).id())) {
                return i;
            }
        }
        return 0;
    }

    private static Result recordTurn(Objective objective, TurnRecord turn, long now) {
        if (turn.files().isEmpty()) {
            return UNCHANGED; // a turn that changed nothing has nothing to review
        }
        boolean known = objective.review().turns().stream()
                .anyMatch(t -> t.key().equals(turn.key())
                        && t.files().equals(turn.files())
                        && t.steps().equals(turn.steps()));
        if (known) {
            return UNCHANGED; // the same turn told again
        }
        ObjectiveReview next = objective.review().withTurn(turn);
        return numbered(
                objective.withReview(next, now),
                List.of(ObjectiveEvent.of(
                        now,
                        ObjectiveEvent.Kind.TURN,
                        turn.key() + "=" + turn.files().size())));
    }

    /** Why a stopped objective is paused: its budget spent, the runs stopped for it (O10), or the developer's stop. */
    private static String pausedReason(Objective objective) {
        return objective.handover().on()
                ? Objective.Reasons.TAKEN_OVER
                : objective.budget().overrun() != null ? Objective.Reasons.BUDGET : Objective.Reasons.STOPPED;
    }

    /** Whether the developer has {@code objective}'s files (C12): a run still listed as working is being stopped. */
    private static boolean pausedByTakeOver(Objective objective) {
        return objective.state() == ObjectiveState.PAUSED
                && objective.handover().on();
    }

    /** Whether {@code objective} waits on a budget that is still spent: only a raise and a prompt move it (O10). */
    private static boolean pausedBySpentBudget(Objective objective) {
        return objective.state() == ObjectiveState.PAUSED
                && Objective.Reasons.BUDGET.equals(objective.stateReason())
                && objective.budget().overrun() != null;
    }

    /** Another run leads it from now (C13): its state, its plan and what was checked stay as they are. */
    private static Result handOff(Objective objective, ObjectiveCommand.HandOff h, long now) {
        if (h.runId().isBlank() || objective.runIds().contains(h.runId())) {
            return new Refused("knownRun");
        }
        if (busy(objective)) {
            return new Refused("busy");
        }
        if (objective.state() == ObjectiveState.DRAFT
                || objective.state() == ObjectiveState.INTEGRATING
                || objective.handover().on()) {
            return new Refused("notNow");
        }
        return numbered(
                objective.handedTo(h.runId(), now),
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.HANDED_OFF, h.runId() + "=" + h.agent())));
    }

    private static Result addRole(Objective objective, Role role, long now) {
        if (objective.runIds().contains(role.runId())) {
            return new Refused("knownRun");
        }
        if (objective.roles().size() >= Role.MAX) {
            return new Refused("tooManyRoles");
        }
        if (role.kind() == Role.Kind.COORDINATOR
                && objective.roles().stream().anyMatch(r -> r.kind() == Role.Kind.COORDINATOR)) {
            return new Refused("oneCoordinator"); // two would give the same steps away (C8)
        }
        return numbered(
                objective.withRole(role, now),
                List.of(ObjectiveEvent.of(
                        now,
                        ObjectiveEvent.Kind.ROLE,
                        role.runId() + "=" + role.kind().key())));
    }

    /** The coordinator's steps given (C8): every one, each a change told to the lead, or none when one is wrong. */
    private static Result assignSteps(Objective objective, ObjectiveCommand.AssignSteps assign, long now) {
        if (objective.role(assign.by()).map(Role::kind).orElse(null) != Role.Kind.COORDINATOR) {
            return new Refused("notCoordinator");
        }
        if (assign.steps().isEmpty()) {
            return new Refused("noSteps");
        }
        Plan plan = objective.plan();
        List<ObjectiveEvent> events = new ArrayList<>();
        for (ObjectiveCommand.AssignSteps.Assignment a : assign.steps()) {
            PlanStep step = plan.step(a.stepId()).filter(s -> !s.dropped()).orElse(null);
            if (step == null) {
                return new Refused("unknownStep");
            }
            List<String> files = a.files();
            if (files != null && !FilePatterns.normal(files).equals(step.files())) {
                step = step.withFiles(files);
                plan = new Plan(
                        plan.revision(),
                        plan.source(),
                        PlanEdits.replaced(plan.steps(), step),
                        plan.next(),
                        plan.change(),
                        plan.untold());
            }
            PlanEdits.Outcome out = PlanEdits.reassign(objective, plan, step, a.run(), assign.by(), now);
            if (!out.refusal().isEmpty()) {
                return new Refused(out.refusal());
            }
            Plan after = out.plan();
            if (after != null) {
                plan = after;
                events.add(ObjectiveEvent.of(
                        now, ObjectiveEvent.Kind.ASSIGNED, step.id() + "=" + objective.ownerName(a.run())));
            }
        }
        return plan.equals(objective.plan()) ? UNCHANGED : numbered(objective.withPlan(plan, now), events);
    }

    private static Result roleBrought(Objective objective, ObjectiveCommand.RoleBrought brought, long now) {
        Role role = objective.role(brought.runId()).filter(Role::apart).orElse(null);
        if (role == null || brought.base().isBlank()) {
            return new Refused("unknownRole");
        }
        int files = objective.unmerged(role.runId()).size();
        return numbered(
                objective.withRoles(
                        objective.roles().stream()
                                .map(r -> r.equals(role) ? r.brought(brought.base(), brought.merged(), now) : r)
                                .toList(),
                        now),
                List.of(
                        brought.merged()
                                ? ObjectiveEvent.of(now, ObjectiveEvent.Kind.ROLE_MERGED, role.runId() + "=" + files)
                                : ObjectiveEvent.of(now, ObjectiveEvent.Kind.ROLE_UPDATED, role.runId())));
    }

    private static Result allowFiles(Objective objective, ObjectiveCommand.AllowFiles allow, long now) {
        Role role = objective.role(allow.runId()).orElse(null);
        if (role == null) {
            return new Refused("unknownRole");
        }
        Role after = role.allowing(allow.files());
        if (after.equals(role)) {
            return UNCHANGED;
        }
        return numbered(
                objective.withRoles(
                        objective.roles().stream()
                                .map(r -> r.equals(role) ? after : r)
                                .toList(),
                        now),
                List.of(ObjectiveEvent.of(
                        now,
                        ObjectiveEvent.Kind.ROLE_ALLOWED,
                        role.runId() + "="
                                + (after.allowed().size() - role.allowed().size()))));
    }

    /** A role's report kept (C8), once per turn; the oldest goes past {@link Artifact#MAX}. Its text is the store's. */
    private static Result keepReport(Objective objective, ObjectiveCommand.KeepReport report, long now) {
        if (objective.role(report.runId()).isEmpty()) {
            return new Refused("unknownRole");
        }
        boolean known = objective.artifacts().stream()
                .anyMatch(a -> a.runId().equals(report.runId()) && a.turn() == report.turn());
        if (known || report.text().isBlank()) {
            return UNCHANGED;
        }
        int next = objective.artifacts().stream()
                .mapToInt(a -> number(a.id(), 'a'))
                .max()
                .orElse(0);
        Artifact made = new Artifact(
                "a" + (next + 1),
                Artifact.Kind.REPORT,
                report.runId(),
                report.turn(),
                Artifact.titleOf(report.text()),
                now);
        List<Artifact> list = new ArrayList<>(objective.artifacts());
        list.add(made);
        while (list.size() > Artifact.MAX) {
            list.removeFirst();
        }
        return numbered(
                objective.withArtifacts(list, now),
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.REPORT, made.id() + "=" + made.runId())));
    }

    private static Result setBudget(Objective objective, ObjectiveCommand.SetBudget limits, long now) {
        Budget was = objective.budget();
        Budget next = was.limits(limits.maxTurns(), limits.maxMinutes(), limits.maxCost());
        if (next.equals(was)) {
            return UNCHANGED;
        }
        String detail = next.maxTurns() + "/" + next.maxMinutes() + "/" + next.maxCost();
        // Still paused once raised: the developer's next prompt makes it run again.
        List<ObjectiveEvent> events = new ArrayList<>();
        events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.BUDGET_SET, detail));
        // A limit already spent as it is set: said and stopped as one a turn spends.
        return numbered(spentNow(objective, objective.withBudget(next, now), was, events, now), events);
    }

    /**
     * {@code after}, its budget newly spent ({@code was} not): the limit said in {@code events}, and a working
     * objective paused for it, its runs stopped by the window (O10). As it is otherwise.
     */
    private static Objective spentNow(
            Objective objective, Objective after, Budget was, List<ObjectiveEvent> events, long now) {
        String over = after.budget().overrun();
        if (over == null || was.overrun() != null) {
            return after; // within it, or spent before: said once, when it was spent
        }
        events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.BUDGET, over));
        if (!busy(objective) || objective.handover().on()) { // C12: taken over, it is being paused already
            return after;
        }
        events.add(ObjectiveEvent.state(now, objective.state(), ObjectiveState.PAUSED, Objective.Reasons.BUDGET));
        return after.withState(ObjectiveState.PAUSED, Objective.Reasons.BUDGET, now);
    }

    private static Result spend(Objective objective, ObjectiveCommand.Spend spent, long now) {
        Budget was = objective.budget();
        Budget next = was.spent(spent.runId(), spent.turns(), spent.ms(), spent.reported());
        if (next.equals(was)) {
            return UNCHANGED;
        }
        List<ObjectiveEvent> events = new ArrayList<>();
        return numbered(spentNow(objective, objective.withBudget(next, now), was, events, now), events);
    }

    private static Result markGroup(Objective objective, ObjectiveCommand.MarkGroup mark, long now) {
        if (!ReviewGroup.validKey(mark.key())) {
            return new Refused("noGroup");
        }
        GroupReview said = new GroupReview(mark.key(), mark.status(), mark.note(), mark.fingerprints(), now);
        return numbered(
                objective.withReview(objective.review().withMark(said), now),
                List.of(ObjectiveEvent.of(
                        now,
                        ObjectiveEvent.Kind.REVIEW,
                        mark.key() + "=" + mark.status().name().toLowerCase(java.util.Locale.ROOT))));
    }

    private static Result setBase(Objective objective, WorkspaceRevision base, long now) {
        if (objective.base().known() || !base.known()) {
            return UNCHANGED; // taken once: "before" is the files before the first turn, whatever came after
        }
        return numbered(
                objective.withBase(base, now),
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.BASE, base.shortTree())));
    }

    private static Result filesRead(Objective objective, ObjectiveCommand.FilesRead read, long now) {
        List<String> staled = EvidenceRules.staleAt(objective.evidence(), read.folder(), read.revision());
        // C8: the lead's folder has the very files a role's run in its own worktree ran at: that run counts from now.
        List<String> landed = objective.roleIn(read.folder()).isPresent()
                ? List.of()
                : objective.evidence().stream()
                        .filter(e -> e.apart()
                                && !e.stale()
                                && e.atKnownFiles()
                                && e.revision().sameFiles(read.revision()))
                        .map(Evidence::id)
                        .toList();
        if (staled.isEmpty() && landed.isEmpty()) {
            return UNCHANGED;
        }
        List<Evidence> list = new ArrayList<>(objective.evidence());
        list.replaceAll(e ->
                staled.contains(e.id()) ? e.staled(now) : landed.contains(e.id()) ? e.in(read.folder(), false) : e);
        List<ObjectiveEvent> events = new ArrayList<>();
        if (!staled.isEmpty()) {
            events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.EVIDENCE_STALE, String.join(",", staled)));
        }
        return derived(objective.withEvidence(list, now), events, now);
    }

    /**
     * {@code objective} with each criterion that evidence decides at the status its evidence gives, numbered with
     * {@code events} and an event for each status that changed.
     */
    private static Changed derived(Objective objective, List<ObjectiveEvent> events, long now) {
        List<ObjectiveEvent> all = new ArrayList<>(events);
        List<Criterion> criteria = new ArrayList<>();
        boolean changed = false;
        for (Criterion c : objective.criteria()) {
            Criterion.Status status = EvidenceRules.status(c, objective.evidence());
            if (status != c.status()) {
                criteria.add(c.withStatus(status, now));
                all.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.CRITERION, c.id() + "=" + status.name()));
                changed = true;
            } else {
                criteria.add(c);
            }
        }
        return numbered(changed ? objective.withCriteria(criteria, now) : objective, all);
    }

    /** The number in a criterion id {@code c<n>}; 0 for any other id. */
    private static int number(String criterionId) {
        return number(criterionId, 'c');
    }

    /** The number in an id {@code <prefix><n>}; 0 for any other id. */
    private static int number(String id, char prefix) {
        if (id.length() > 1 && id.charAt(0) == prefix) {
            try {
                return Integer.parseInt(id.substring(1));
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }

    /** {@code events} numbered after {@code objective}'s last, and the objective at the last of them. */
    private static Result updatePlan(Objective objective, ObjectiveCommand.UpdatePlan update, long now) {
        Plan current = objective.plan();
        List<PlanMatcher.Input> steps = new ArrayList<>();
        switch (update.source()) {
            case AGENT_LIST -> {
                if (current.source() == Plan.Source.TOOL) {
                    return UNCHANGED; // the agent keeps the plan it set with the tool through the tool
                }
                for (PlanMatcher.Input in : update.steps()) {
                    if (!in.text().isBlank() && steps.size() < Plan.MAX_LIVE && !cancelled(current, in)) {
                        steps.add(new PlanMatcher.Input("", in.text(), in.status(), in.priority(), null, null));
                    }
                }
                if (steps.isEmpty()) {
                    return UNCHANGED; // an emptied list says nothing of the plan
                }
            }
            case TOOL -> {
                if (!current.untold().isEmpty()) {
                    return new Refused("planChanged"); // the developer changed it: its lead hears first (C5)
                }
                steps.addAll(update.steps());
                String wrong = wrongPlan(objective, steps);
                if (wrong != null) {
                    return new Refused(wrong);
                }
            }
            case NONE -> {
                return new Refused("notNow");
            }
        }
        PlanMatcher.Matched m = PlanMatcher.match(current, steps, now);
        List<PlanStep> held = PlanEdits.held(current, m.steps());
        boolean revised =
                !current.exists() || current.source() != update.source() || m.added() + m.dropped() + m.reworded() > 0;
        int revision = revised ? current.revision() + 1 : current.revision();
        Plan.Change change = revised
                ? new Plan.Change(
                        revision,
                        m.added(),
                        m.dropped(),
                        m.reworded(),
                        current.exists() && scopeChanged(current, held),
                        now)
                : current.change();
        Plan after = new Plan(revision, update.source(), held, m.next(), change, current.untold());
        if (after.equals(current)) {
            return UNCHANGED;
        }
        String early = update.source() == Plan.Source.TOOL ? outOfOrder(objective, after, now) : null;
        if (early != null) {
            return new Refused(early);
        }
        List<ObjectiveEvent> events = new ArrayList<>();
        if (revised && change != null) {
            events.add(ObjectiveEvent.of(
                    now,
                    ObjectiveEvent.Kind.PLAN,
                    "r" + revision + " +" + change.added() + " -" + change.dropped() + " ~" + change.reworded()
                            + (change.material() ? " scope" : "")));
        }
        for (PlanStep s : after.live()) {
            PlanStep was = current.step(s.id()).filter(w -> !w.dropped()).orElse(null);
            if (was == null ? s.status() != PlanStep.Status.PENDING : was.status() != s.status()) {
                events.add(ObjectiveEvent.of(
                        now, ObjectiveEvent.Kind.STEP, s.id() + "=" + s.status().name()));
            }
        }
        return numbered(objective.withPlan(after, now), events);
    }

    /** Whether {@code in} names a step the developer cancelled, and reads as no step the plan has (C5). */
    private static boolean cancelled(Plan plan, PlanMatcher.Input in) {
        String key = PlanMatcher.normal(in.text());
        boolean gone = false;
        for (PlanStep s : plan.steps()) {
            boolean names = s.id().equals(in.id().strip())
                    || PlanMatcher.normal(s.text()).equals(key);
            if (names && !s.dropped()) {
                return false;
            }
            gone |= names && s.mark() == PlanStep.Mark.CANCELLED;
        }
        return gone;
    }

    /**
     * Why {@code after}, the plan its lead sends, does not fit its recipe's stages (C9), or null when it does: a step
     * names a stage there is not, or none in a recipe held to its order, or is begun or done in a stage whose gates
     * before it are not open. A step as it was, begun before the developer sent the work back, is left alone.
     */
    private static @Nullable String outOfOrder(Objective objective, Plan after, long now) {
        RecipeUse recipe = objective.recipe();
        int reach = recipe.advanced(objective.withPlan(after, now)).at();
        for (PlanStep s : after.live()) {
            if (s.stage() < 0 || s.stage() > recipe.stages().size()) {
                return "unknownStage";
            }
            if (!recipe.ordered() || s.mark() == PlanStep.Mark.ADDED) {
                continue; // a step the developer added may have none
            }
            if (s.stage() == 0) {
                return "noStage";
            }
            PlanStep was =
                    objective.plan().step(s.id()).filter(w -> !w.dropped()).orElse(null);
            boolean moved = s.status() != PlanStep.Status.PENDING
                    && (was == null || was.status() != s.status() || was.stage() != s.stage());
            if (moved && s.stage() - 1 > reach) {
                return "laterStage";
            }
        }
        return null;
    }

    private static Result setStage(Objective objective, int place, long now) {
        RecipeUse recipe = objective.recipe();
        if (!recipe.ordered() || place < 0 || place > recipe.stages().size()) {
            return new Refused("unknownStage");
        }
        if (place == recipe.at()) {
            return UNCHANGED;
        }
        return numbered(
                objective.withRecipe(recipe.movedTo(place, now), now),
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.STAGE, (place + 1) + " you")));
    }

    private static Result markContext(Objective objective, ObjectiveCommand.MarkContext m, long now) {
        String path = ObjectiveContext.normal(m.path());
        String refusal = objective.context().refusal(path, m.mark());
        if (refusal != null || path == null) {
            return new Refused(refusal == null ? "contextPath" : refusal);
        }
        ObjectiveContext next = objective.context().with(path, m.mark(), objective.runIds());
        return next.equals(objective.context())
                ? UNCHANGED
                : numbered(
                        objective.withContext(next, now),
                        List.of(ObjectiveEvent.of(
                                now, ObjectiveEvent.Kind.CONTEXT, m.mark().name() + "=" + path)));
    }

    private static Result forked(Objective objective, ObjectiveCommand.Forked fork, long now) {
        return numbered(
                objective,
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.FORKED, fork.point() + "=" + fork.objectiveId())));
    }

    /**
     * The files were put back (C10): those before are kept as a point of their own, the steps whose work was taken back
     * are to be done again, told to the lead as the developer's changes are, and the runs there hear of it. Going to
     * files that have the work an earlier restore took out makes its steps done as they were.
     */
    private static Result restored(Objective objective, ObjectiveCommand.Restored r, long now) {
        Timeline.Point point = Timeline.point(objective, r.target()).orElse(null);
        if (point == null) {
            return new Refused("unknownPoint");
        }
        List<String> undone = Timeline.undone(objective, point);
        ObjectiveHistory history = objective.history();
        String id = history.nextId();
        List<ObjectiveEvent> events = new ArrayList<>();
        events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.RESTORED, r.target() + "=" + id));
        Plan plan = objective.plan();
        Plan back = PlanEdits.doneAgain(plan, Timeline.doneThere(objective, point), now);
        back.live().stream()
                .filter(s -> s.status() == PlanStep.Status.DONE
                        && plan.step(s.id())
                                .filter(w -> w.status() != s.status())
                                .isPresent())
                .forEach(s -> events.add(
                        ObjectiveEvent.of(now, ObjectiveEvent.Kind.STEP, s.id() + "=" + PlanStep.Status.DONE.name())));
        Objective after = objective.withPlan(back, now);
        List<ObjectiveHistory.Reopened> reopened = new ArrayList<>();
        for (String step : undone) {
            plan.step(step)
                    .map(PlanStep::checkpoint)
                    .ifPresent(by -> reopened.add(new ObjectiveHistory.Reopened(step, by)));
            PlanEdits.Outcome out =
                    PlanEdits.apply(after, new ObjectiveCommand.EditPlan(PlanEdit.Kind.RETRY, step, ""), now);
            Plan next = out.plan();
            if (next != null) {
                after = after.withPlan(next, now);
                events.add(
                        ObjectiveEvent.of(now, ObjectiveEvent.Kind.STEP, step + "=" + PlanStep.Status.PENDING.name()));
            }
        }
        ObjectiveHistory kept = history.with(
                new ObjectiveHistory.Restore(id, now, r.target(), r.tree(), r.files(), reopened, r.runs()));
        return numbered(after.withHistory(kept, now), events);
    }

    /** {@code source} forked on chat {@code runId} at {@code point} (C10), with its first events. */
    public static Changed fork(Objective source, String id, String runId, Timeline.Point point, long now) {
        Objective made = source.fork(id, runId, point, now);
        List<ObjectiveEvent> events = madeEvents(made, runId, now);
        events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.FORK_OF, point.id() + "=" + source.id()));
        if (made.base().known()) {
            events.add(
                    ObjectiveEvent.of(now, ObjectiveEvent.Kind.BASE, made.base().shortTree()));
        }
        return numbered(made, events);
    }

    /** The developer's change to the plan (C5): a revision of theirs, kept to be told to the lead. */
    private static Result editPlan(Objective objective, ObjectiveCommand.EditPlan command, long now) {
        PlanEdits.Outcome out = PlanEdits.apply(objective, command, now);
        Plan after = out.plan();
        PlanEdit edit = out.edit();
        if (after == null || edit == null) {
            return out.refusal().isEmpty() ? UNCHANGED : new Refused(out.refusal());
        }
        return numbered(
                objective.withPlan(after, now),
                List.of(ObjectiveEvent.of(
                        now,
                        ObjectiveEvent.Kind.PLAN_EDIT,
                        "r" + after.revision() + " " + edit.kind().name() + " " + edit.stepId())));
    }

    private static Result planTold(Objective objective, int revision, long now) {
        Plan plan = objective.plan();
        List<PlanEdit> left =
                plan.untold().stream().filter(e -> e.revision() > revision).toList();
        if (left.size() == plan.untold().size()) {
            return UNCHANGED;
        }
        return numbered(
                objective.withPlan(
                        new Plan(plan.revision(), plan.source(), plan.steps(), plan.next(), plan.change(), left), now),
                List.of());
    }

    private static Result keepCheckpoint(Objective objective, ObjectiveCommand.KeepCheckpoint keep, long now) {
        Plan plan = objective.plan();
        List<String> kept = new ArrayList<>();
        List<PlanStep> steps = new ArrayList<>();
        for (PlanStep s : plan.steps()) {
            boolean its = !s.dropped()
                    && s.status() == PlanStep.Status.DONE
                    && keep.steps().contains(s.id());
            if (its && !keep.checkpoint().equals(s.checkpoint())) {
                kept.add(s.id());
                steps.add(s.withCheckpoint(keep.checkpoint()));
            } else {
                steps.add(s);
            }
        }
        if (kept.isEmpty()) {
            return UNCHANGED;
        }
        return numbered(
                objective.withPlan(
                        new Plan(plan.revision(), plan.source(), steps, plan.next(), plan.change(), plan.untold()),
                        now),
                List.of(ObjectiveEvent.of(
                        now,
                        ObjectiveEvent.Kind.CHECKPOINT,
                        String.join(",", kept) + "=" + keep.checkpoint().turn())));
    }

    /** Why a plan {@code objective_plan} sent cannot be taken; null when it can. */
    private static @Nullable String wrongPlan(Objective objective, List<PlanMatcher.Input> steps) {
        if (steps.isEmpty()) {
            return "emptyPlan";
        }
        if (steps.size() > Plan.MAX_LIVE) {
            return "tooManySteps";
        }
        for (int i = 0; i < steps.size(); i++) {
            PlanMatcher.Input in = steps.get(i);
            if (in.text().isBlank()) {
                return "blankStep";
            }
            if (cancelled(objective.plan(), in)) {
                return "cancelledStep";
            }
            String criterion = in.criterion();
            if (criterion != null
                    && !criterion.isBlank()
                    && objective.criterion(criterion.strip()).isEmpty()) {
                return "unknownCriterion";
            }
            List<Integer> deps = in.dependsOn();
            if (deps != null) {
                for (int d : deps) {
                    if (d < 1 || d > steps.size() || d == i + 1) {
                        return "badDependency";
                    }
                }
            }
        }
        return PlanMatcher.circular(steps) ? "planCycle" : null;
    }

    /**
     * Whether going from {@code before} to {@code after} changes the plan's scope: a step not done is dropped, or the
     * steps not done grow by more than half (and by at least {@link Plan#MATERIAL_GROWTH}). A new list once every step
     * is done is the next part of the work, not a change of scope.
     */
    static boolean scopeChanged(Plan before, List<PlanStep> after) {
        List<PlanStep> open = before.live().stream()
                .filter(s -> s.status() != PlanStep.Status.DONE)
                .toList();
        for (PlanStep s : open) {
            if (after.stream().anyMatch(a -> a.id().equals(s.id()) && a.dropped())) {
                return true;
            }
        }
        long openAfter = after.stream()
                .filter(s -> !s.dropped() && s.status() != PlanStep.Status.DONE)
                .count();
        long grew = openAfter - open.size();
        return !open.isEmpty() && grew >= Plan.MATERIAL_GROWTH && grew * 2 > open.size();
    }

    private static Changed numbered(Objective objective, List<ObjectiveEvent> events) {
        long seq = objective.seq();
        List<ObjectiveEvent> out = new ArrayList<>(events.size());
        for (ObjectiveEvent e : events) {
            out.add(e.withSeq(++seq));
        }
        return new Changed(objective.withSeq(seq), out);
    }
}
