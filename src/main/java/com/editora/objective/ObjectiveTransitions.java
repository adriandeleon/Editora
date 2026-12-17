package com.editora.objective;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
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
 *   <li>A stop or a quit while working or asking makes it {@link ObjectiveState#PAUSED}, with the reason.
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
     *     tooManyDecisions}, {@code unknownDecision} or {@code answered}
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
        return numbered(made, List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.CREATED, runId)));
    }

    /** {@code command} applied to {@code objective} at {@code now} (epoch ms). */
    public static Result apply(Objective objective, ObjectiveCommand command, long now) {
        Objects.requireNonNull(command, "command");
        ObjectiveState state = objective.state();
        if (state.terminal()) {
            return command instanceof ObjectiveCommand.BriefSent ? UNCHANGED : new Refused("ended");
        }
        return switch (command) {
            case ObjectiveCommand.RunWorking w -> byRun(objective, ObjectiveState.RUNNING, null, now, RUN_MAY_MOVE);
            case ObjectiveCommand.RunWaiting w ->
                byRun(objective, ObjectiveState.WAITING_FOR_DECISION, Objective.Reasons.ASKED, now, RUN_MAY_MOVE);
            case ObjectiveCommand.RunFailed f ->
                byRun(
                        objective,
                        ObjectiveState.WAITING_FOR_DECISION,
                        Objective.Reasons.RUN_FAILED,
                        now,
                        EnumSet.of( // not READY: a run done before the objective was made has not worked on it
                                ObjectiveState.RUNNING, ObjectiveState.WAITING_FOR_DECISION, ObjectiveState.VERIFYING));
            case ObjectiveCommand.RunDone d ->
                byRun(
                        objective,
                        objective.pendingDecisions().isEmpty()
                                ? ObjectiveState.REVIEW_READY
                                : ObjectiveState.WAITING_FOR_DECISION,
                        objective.pendingDecisions().isEmpty() ? null : Objective.Reasons.DECISION,
                        now,
                        EnumSet.of( // not READY: a run done before the objective was made has not worked on it
                                ObjectiveState.RUNNING, ObjectiveState.WAITING_FOR_DECISION, ObjectiveState.VERIFYING));
            case ObjectiveCommand.RunStopped s ->
                busy(objective) ? move(objective, ObjectiveState.PAUSED, Objective.Reasons.STOPPED, now) : UNCHANGED;
            case ObjectiveCommand.Interrupted i ->
                busy(objective)
                        ? move(objective, ObjectiveState.PAUSED, Objective.Reasons.INTERRUPTED, now)
                        : UNCHANGED;
            case ObjectiveCommand.Accept a -> accept(objective, a.overrideUnmet(), now);
            case ObjectiveCommand.Cancel c ->
                busy(objective) ? new Refused("busy") : move(objective, ObjectiveState.CANCELLED, null, now);
            case ObjectiveCommand.GiveUp g ->
                busy(objective) ? new Refused("busy") : move(objective, ObjectiveState.FAILED, null, now);
            case ObjectiveCommand.SetCriterion s -> setCriterion(objective, s, now);
            case ObjectiveCommand.Revise r -> revise(objective, r, now);
            case ObjectiveCommand.BriefSent b ->
                numbered(objective, List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.BRIEF_SENT, b.runId())));
            case ObjectiveCommand.RequestDecision r -> requestDecision(objective, r.ask(), now);
            case ObjectiveCommand.AnswerDecision a -> answerDecision(objective, a, now);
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
        if (sameDecision(objective, ask).isPresent()) {
            return UNCHANGED;
        }
        if (objective.pendingDecisions().size() >= MAX_PENDING_DECISIONS) {
            return new Refused("tooManyDecisions");
        }
        Decision asked = Decision.asked("d" + (objective.decisions().size() + 1), ask, now);
        List<Decision> decisions = new ArrayList<>(objective.decisions());
        decisions.add(asked);
        Objective after = objective.withDecisions(decisions, now);
        List<ObjectiveEvent> events = new ArrayList<>();
        events.add(ObjectiveEvent.of(now, ObjectiveEvent.Kind.DECISION_ASKED, asked.id()));
        ObjectiveState state = objective.state();
        if (state != ObjectiveState.RUNNING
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
        if (d == null || answer.status() == Decision.Status.PENDING) {
            return new Refused("unknownDecision");
        }
        if (d.status() == answer.status() && d.answer().equals(answer.text().strip())) {
            return UNCHANGED;
        }
        if (!d.open()) {
            return new Refused("answered");
        }
        List<Decision> decisions = new ArrayList<>(objective.decisions());
        decisions.replaceAll(x -> x.id().equals(d.id()) ? x.answered(answer.status(), answer.text(), now) : x);
        Objective after = objective.withDecisions(decisions, now);
        List<ObjectiveEvent> events = new ArrayList<>();
        events.add(ObjectiveEvent.of(
                now,
                ObjectiveEvent.Kind.DECISION_ANSWERED,
                d.id() + "=" + answer.status().name()));
        if (after.pendingDecisions().isEmpty()
                && objective.state() == ObjectiveState.WAITING_FOR_DECISION
                && Objective.Reasons.DECISION.equals(objective.stateReason())) {
            // Nothing holds it now; the answer's prompt makes it run again.
            after = after.withState(ObjectiveState.REVIEW_READY, null, now);
            events.add(ObjectiveEvent.state(now, objective.state(), ObjectiveState.REVIEW_READY, null));
        }
        return numbered(after, events);
    }

    /**
     * Whether a run works on the objective or asks something that only its live agent can take: then it cannot be
     * ended, and a stop or a quit pauses it. A failed turn's wait is the developer's, so it is not busy.
     */
    public static boolean busy(Objective objective) {
        return objective.state() == ObjectiveState.RUNNING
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
        return numbered(
                objective.withState(to, reason, now),
                List.of(ObjectiveEvent.state(now, objective.state(), to, reason)));
    }

    private static Result accept(Objective objective, boolean overrideUnmet, long now) {
        if (busy(objective)) {
            return new Refused("busy");
        }
        ObjectiveState state = objective.state();
        if (state == ObjectiveState.DRAFT
                || state == ObjectiveState.PLANNING
                || state == ObjectiveState.INTEGRATING
                || state == ObjectiveState.WAITING_FOR_DECISION) {
            return new Refused("notNow");
        }
        boolean met = objective.allMet();
        if (!met && !overrideUnmet) {
            return new Refused("unmet");
        }
        return move(objective, ObjectiveState.COMPLETED, met ? null : Objective.Reasons.ACCEPTED_UNMET, now);
    }

    private static Result setCriterion(Objective objective, ObjectiveCommand.SetCriterion set, long now) {
        Criterion current = objective.criterion(set.criterionId()).orElse(null);
        if (current == null) {
            return new Refused("unknownCriterion");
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
        return numbered(
                revised,
                List.of(ObjectiveEvent.of(now, ObjectiveEvent.Kind.REVISED, Integer.toString(revised.revision()))));
    }

    /** The number in a criterion id {@code c<n>}; 0 for any other id. */
    private static int number(String criterionId) {
        if (criterionId.length() > 1 && criterionId.charAt(0) == 'c') {
            try {
                return Integer.parseInt(criterionId.substring(1));
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }

    /** {@code events} numbered after {@code objective}'s last, and the objective at the last of them. */
    private static Changed numbered(Objective objective, List<ObjectiveEvent> events) {
        long seq = objective.seq();
        List<ObjectiveEvent> out = new ArrayList<>(events.size());
        for (ObjectiveEvent e : events) {
            out.add(e.withSeq(++seq));
        }
        return new Changed(objective.withSeq(seq), out);
    }
}
