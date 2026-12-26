package com.editora.objective;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The objective's state machine (docs/design/ade/gap-analysis.md §7, §8), as a table of states and commands. */
class ObjectiveTransitionsTest {

    private static final long T0 = 1_000;

    private static Objective made(String... criteria) {
        return ObjectiveTransitions.create("o-1", "/p", "Retry payments", List.of(criteria), "chat-1", T0)
                .objective();
    }

    private static Objective in(ObjectiveState state, String reason, String... criteria) {
        return made(criteria).withState(state, reason, T0);
    }

    private static Objective changed(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, T0 + 1))
                .objective();
    }

    private static String refused(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Refused.class, ObjectiveTransitions.apply(o, c, T0 + 1))
                .reason();
    }

    private static void unchanged(Objective o, ObjectiveCommand c) {
        assertInstanceOf(ObjectiveTransitions.Unchanged.class, ObjectiveTransitions.apply(o, c, T0 + 1));
    }

    @Test
    void aNewObjectiveIsReadyWithItsFirstEvent() {
        ObjectiveTransitions.Changed made =
                ObjectiveTransitions.create("o-1", "/p", "  Retry payments ", List.of("a", " ", "b"), "chat-1", T0);
        Objective o = made.objective();
        assertEquals(ObjectiveState.READY, o.state());
        assertEquals("Retry payments", o.outcome());
        assertEquals(
                List.of("c1", "c2"), o.criteria().stream().map(Criterion::id).toList());
        assertEquals(List.of("chat-1"), o.runIds());
        assertEquals(1, o.revision());
        assertEquals(1, o.seq());
        assertEquals(1, made.events().size());
        assertEquals(ObjectiveEvent.Kind.CREATED, made.events().getFirst().kind());
        assertEquals(1, made.events().getFirst().seq());
        assertEquals("chat-1", made.events().getFirst().detail());
    }

    @Test
    void anObjectiveNeedsAnOutcome() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ObjectiveTransitions.create("o-1", "/p", "  ", List.of(), "chat-1", T0));
    }

    static Stream<Arguments> runActivity() {
        return Stream.of(
                Arguments.of(ObjectiveState.READY, null, new ObjectiveCommand.RunWorking(), ObjectiveState.RUNNING),
                Arguments.of(
                        ObjectiveState.RUNNING,
                        null,
                        new ObjectiveCommand.RunWaiting(),
                        ObjectiveState.WAITING_FOR_DECISION),
                Arguments.of(
                        ObjectiveState.WAITING_FOR_DECISION,
                        Objective.Reasons.ASKED,
                        new ObjectiveCommand.RunWorking(),
                        ObjectiveState.RUNNING),
                Arguments.of(ObjectiveState.RUNNING, null, new ObjectiveCommand.RunDone(), ObjectiveState.REVIEW_READY),
                Arguments.of(
                        ObjectiveState.RUNNING,
                        null,
                        new ObjectiveCommand.RunFailed(),
                        ObjectiveState.WAITING_FOR_DECISION),
                Arguments.of(ObjectiveState.RUNNING, null, new ObjectiveCommand.RunStopped(), ObjectiveState.PAUSED),
                Arguments.of(
                        ObjectiveState.WAITING_FOR_DECISION,
                        Objective.Reasons.ASKED,
                        new ObjectiveCommand.Interrupted(),
                        ObjectiveState.PAUSED),
                Arguments.of(
                        ObjectiveState.PAUSED, "stopped", new ObjectiveCommand.RunWorking(), ObjectiveState.RUNNING),
                // a review that sends the agent back to work is a revision
                Arguments.of(
                        ObjectiveState.REVIEW_READY, null, new ObjectiveCommand.RunWorking(), ObjectiveState.RUNNING));
    }

    @ParameterizedTest
    @MethodSource("runActivity")
    void aRunMovesTheObjective(ObjectiveState from, String reason, ObjectiveCommand c, ObjectiveState to) {
        assertEquals(to, changed(in(from, reason), c).state());
    }

    @Test
    void reasonsSayWhy() {
        assertEquals(
                Objective.Reasons.ASKED,
                changed(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.RunWaiting())
                        .stateReason());
        assertEquals(
                Objective.Reasons.RUN_FAILED,
                changed(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.RunFailed())
                        .stateReason());
        assertEquals(
                Objective.Reasons.STOPPED,
                changed(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.RunStopped())
                        .stateReason());
        assertEquals(
                Objective.Reasons.INTERRUPTED,
                changed(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.Interrupted())
                        .stateReason());
        assertNull(changed(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.RunDone())
                .stateReason());
    }

    static Stream<Arguments> runActivityThatDoesNotMove() {
        return Stream.of(
                // already there: idempotent
                Arguments.of(ObjectiveState.RUNNING, null, new ObjectiveCommand.RunWorking()),
                Arguments.of(ObjectiveState.REVIEW_READY, null, new ObjectiveCommand.RunDone()),
                // Made from a session whose last turn had ended: that turn did not work on the objective.
                Arguments.of(ObjectiveState.READY, null, new ObjectiveCommand.RunDone()),
                Arguments.of(ObjectiveState.READY, null, new ObjectiveCommand.RunFailed()),
                Arguments.of(
                        ObjectiveState.WAITING_FOR_DECISION,
                        Objective.Reasons.RUN_FAILED,
                        new ObjectiveCommand.RunFailed()),
                // a stop or a quit with nothing running changes nothing
                Arguments.of(ObjectiveState.READY, null, new ObjectiveCommand.RunStopped()),
                Arguments.of(ObjectiveState.REVIEW_READY, null, new ObjectiveCommand.RunStopped()),
                Arguments.of(ObjectiveState.PAUSED, "stopped", new ObjectiveCommand.Interrupted()),
                // a failed turn's wait is the developer's: a quit does not lose it
                Arguments.of(
                        ObjectiveState.WAITING_FOR_DECISION,
                        Objective.Reasons.RUN_FAILED,
                        new ObjectiveCommand.Interrupted()),
                // a draft is not given to agents
                Arguments.of(ObjectiveState.DRAFT, null, new ObjectiveCommand.RunWorking()),
                // a finished turn after a pause needs a turn first
                Arguments.of(ObjectiveState.PAUSED, "stopped", new ObjectiveCommand.RunDone()));
    }

    @ParameterizedTest
    @MethodSource("runActivityThatDoesNotMove")
    void someRunActivityChangesNothing(ObjectiveState from, String reason, ObjectiveCommand c) {
        unchanged(in(from, reason), c);
    }

    @ParameterizedTest
    @EnumSource(
            value = ObjectiveState.class,
            names = {"COMPLETED", "FAILED", "CANCELLED"})
    void nothingChangesAnEndedObjective(ObjectiveState end) {
        Objective o = in(end, null, "a");
        for (ObjectiveCommand c : List.of(
                new ObjectiveCommand.RunWorking(),
                new ObjectiveCommand.RunWaiting(),
                new ObjectiveCommand.RunDone(),
                new ObjectiveCommand.Accept(true),
                new ObjectiveCommand.Cancel(),
                new ObjectiveCommand.GiveUp(),
                new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET),
                new ObjectiveCommand.Revise(ObjectiveSpec.of("x", List.of())),
                new ObjectiveCommand.RequestDecision(ask("Keep it?")),
                new ObjectiveCommand.AnswerDecision("d1", Decision.Status.CHOSEN, "Keep"),
                new ObjectiveCommand.SetCheck("c1", Criterion.Kind.TEST, ""),
                new ObjectiveCommand.RecordEvidence(ObjectiveEvidenceTest.observed("/w", "t1", 0, true)),
                new ObjectiveCommand.FilesRead("/w", new WorkspaceRevision("h", "t2")),
                new ObjectiveCommand.SetBase(new WorkspaceRevision("h", "t0")),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.AGENT_LIST, List.of(PlanMatcher.Input.listed("Read it", "pending", ""))))) {
            assertEquals("ended", refused(o, c), c.toString());
        }
        unchanged(o, new ObjectiveCommand.BriefSent("chat-1"));
    }

    @Test
    void onlyTheDeveloperEndsAnObjective() {
        for (ObjectiveState s : ObjectiveState.values()) {
            for (RunStatus r : RunStatus.values()) {
                for (boolean first : new boolean[] {true, false}) {
                    Objective o = in(s, null);
                    ObjectiveReconciler.commandFor(o, List.of(r), first).ifPresent(c -> {
                        if (ObjectiveTransitions.apply(o, c, T0 + 1) instanceof ObjectiveTransitions.Changed ch) {
                            assertFalse(ch.objective().state().terminal(), s + " " + r + " → " + ch.objective());
                        }
                    });
                }
            }
        }
    }

    @Test
    void acceptIsRefusedWhileARunWorksOrAsks() {
        assertEquals("busy", refused(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.Accept(true)));
        assertEquals(
                "busy",
                refused(
                        in(ObjectiveState.WAITING_FOR_DECISION, Objective.Reasons.ASKED),
                        new ObjectiveCommand.Accept(true)));
        assertEquals("busy", refused(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.Cancel()));
        assertEquals("busy", refused(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.GiveUp()));
    }

    @Test
    void acceptIsRefusedWithUnmetCriteriaUnlessOverridden() {
        Objective o = in(ObjectiveState.REVIEW_READY, null, "a", "b");
        assertEquals("unmet", refused(o, new ObjectiveCommand.Accept(false)));
        Objective accepted = changed(o, new ObjectiveCommand.Accept(true));
        assertEquals(ObjectiveState.COMPLETED, accepted.state());
        assertEquals(Objective.Reasons.ACCEPTED_UNMET, accepted.stateReason());
    }

    @Test
    void acceptWithEveryCriterionMetNeedsNoOverride() {
        Objective o = in(ObjectiveState.REVIEW_READY, null, "a");
        o = changed(o, new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET));
        Objective accepted = changed(o, new ObjectiveCommand.Accept(false));
        assertEquals(ObjectiveState.COMPLETED, accepted.state());
        assertEquals(Objective.Reasons.ACCEPTED, accepted.stateReason(), "how it ended, said (C3)");
    }

    @Test
    void aFailedTurnCanBeGivenUpOrCancelled() {
        Objective waiting = in(ObjectiveState.WAITING_FOR_DECISION, Objective.Reasons.RUN_FAILED);
        assertEquals(
                ObjectiveState.FAILED,
                changed(waiting, new ObjectiveCommand.GiveUp()).state());
        assertEquals(
                ObjectiveState.CANCELLED,
                changed(waiting, new ObjectiveCommand.Cancel()).state());
        assertEquals("notNow", refused(waiting, new ObjectiveCommand.Accept(true)));
    }

    @Test
    void criteriaAreSetByTheDeveloper() {
        Objective o = in(ObjectiveState.RUNNING, null, "a", "b");
        ObjectiveTransitions.Changed set = assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                ObjectiveTransitions.apply(o, new ObjectiveCommand.SetCriterion("c2", Criterion.Status.MET), 7));
        Criterion c2 = set.objective().criterion("c2").orElseThrow();
        assertTrue(c2.met());
        assertEquals(7, c2.checkedAt());
        assertEquals("c2=MET", set.events().getFirst().detail());
        unchanged(set.objective(), new ObjectiveCommand.SetCriterion("c2", Criterion.Status.MET));
        assertEquals("unknownCriterion", refused(o, new ObjectiveCommand.SetCriterion("c9", Criterion.Status.MET)));
    }

    @Test
    void aRevisionKeepsUnchangedCriteriaAndNumbersNewOnes() {
        Objective o = in(ObjectiveState.REVIEW_READY, null, "a", "b");
        o = changed(o, new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET));
        Objective revised = changed(
                o, new ObjectiveCommand.Revise(ObjectiveSpec.of("Retry payments safely", List.of("a", "c", ""))));
        assertEquals(2, revised.revision());
        assertEquals(
                List.of("c1", "c3"),
                revised.criteria().stream().map(Criterion::id).toList());
        assertTrue(revised.criterion("c1").orElseThrow().met());
        assertFalse(revised.criterion("c3").orElseThrow().met());
        unchanged(revised, new ObjectiveCommand.Revise(ObjectiveSpec.of("Retry payments safely", List.of("a", "c"))));
        assertEquals("blankOutcome", refused(revised, new ObjectiveCommand.Revise(ObjectiveSpec.of(" ", List.of()))));
    }

    @Test
    void aComposedObjectiveKeepsItsConstraintsAndAutonomy() {
        ObjectiveSpec spec = new ObjectiveSpec(
                " Retry payments ",
                " No schema change ",
                List.of("a", ""),
                new ObjectivePolicy(ObjectivePolicy.Autonomy.PLAN_ONLY));
        Objective o =
                ObjectiveTransitions.create("o-1", "/p", spec, "chat-1", T0).objective();
        assertEquals("Retry payments", o.outcome());
        assertEquals("No schema change", o.constraints());
        assertEquals(List.of("c1"), o.criteria().stream().map(Criterion::id).toList());
        assertEquals(ObjectivePolicy.Autonomy.PLAN_ONLY, o.policy().autonomy());
        assertEquals(ObjectiveState.READY, o.state());
    }

    @Test
    void aRevisionOfTheConstraintsOrTheAutonomyAloneIsARevision() {
        Objective o = made("a");
        Objective constrained = changed(
                o,
                new ObjectiveCommand.Revise(
                        new ObjectiveSpec(o.outcome(), "No new dependency", List.of("a"), o.policy())));
        assertEquals(2, constrained.revision());
        assertEquals("No new dependency", constrained.constraints());
        ObjectivePolicy autonomous = new ObjectivePolicy(ObjectivePolicy.Autonomy.AUTONOMOUS);
        Objective freed = changed(
                constrained,
                new ObjectiveCommand.Revise(
                        new ObjectiveSpec(o.outcome(), "No new dependency", List.of("a"), autonomous)));
        assertEquals(3, freed.revision());
        assertEquals(autonomous, freed.policy());
        unchanged(
                freed,
                new ObjectiveCommand.Revise(
                        new ObjectiveSpec(o.outcome(), " No new dependency ", List.of("a", " "), autonomous)));
    }

    @Test
    void eventsAreNumberedInOrderAndNeverReused() {
        Objective o = made("a");
        long last = o.seq();
        for (ObjectiveCommand c : List.of(
                new ObjectiveCommand.RunWorking(),
                new ObjectiveCommand.RunWaiting(),
                new ObjectiveCommand.RunWorking(),
                new ObjectiveCommand.BriefSent("chat-1"),
                new ObjectiveCommand.RunDone(),
                new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET),
                new ObjectiveCommand.Accept(false))) {
            ObjectiveTransitions.Changed ch =
                    assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, T0 + 1));
            for (ObjectiveEvent e : ch.events()) {
                assertEquals(++last, e.seq());
            }
            assertEquals(last, ch.objective().seq());
            o = ch.objective();
        }
        assertEquals(ObjectiveState.COMPLETED, o.state());
    }

    @Test
    void aStateEventSaysFromAndTo() {
        ObjectiveTransitions.Changed ch = assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                ObjectiveTransitions.apply(made(), new ObjectiveCommand.RunWorking(), 5));
        ObjectiveEvent e = ch.events().getFirst();
        assertEquals(ObjectiveEvent.Kind.STATE, e.kind());
        assertEquals(ObjectiveState.READY, e.from());
        assertEquals(ObjectiveState.RUNNING, e.to());
        assertEquals(5, e.at());
        assertEquals(5, ch.objective().updatedAt());
    }

    // --- decisions (O3) -------------------------------------------------------------------------------------

    private static Decision.Ask ask(String question) {
        return new Decision.Ask(
                "chat-1",
                question,
                "what I found",
                List.of(new Decision.Option("Keep", "fast"), new Decision.Option("Drop", "small")),
                0,
                "cold starts");
    }

    private static ObjectiveTransitions.Changed apply(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, T0 + 1));
    }

    @Test
    void aDecisionAskedInATurnHoldsTheObjectiveOnceTheTurnEnds() {
        Objective running = in(ObjectiveState.RUNNING, null, "a");
        ObjectiveTransitions.Changed asked = apply(running, new ObjectiveCommand.RequestDecision(ask("Keep it?")));
        Objective o = asked.objective();
        assertEquals(ObjectiveState.RUNNING, o.state(), "the turn still runs: its end says it waits");
        Decision d = o.decision("d1").orElseThrow();
        assertTrue(d.pending());
        assertEquals("chat-1", d.runId());
        assertEquals("Keep", d.recommendation().label());
        assertEquals(
                List.of(ObjectiveEvent.Kind.DECISION_ASKED),
                asked.events().stream().map(ObjectiveEvent::kind).toList());
        assertEquals("d1", asked.events().getFirst().detail(), "the log holds the id, not the question");

        Objective done = changed(o, new ObjectiveCommand.RunDone());
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, done.state(), "not Ready for review: a decision waits");
        assertEquals(Objective.Reasons.DECISION, done.stateReason());
        assertFalse(ObjectiveTransitions.busy(done), "the developer's wait: no live agent holds it");
        assertEquals(
                "decisionWaits", refused(done, new ObjectiveCommand.Accept(true)), "never accepted past a decision");
    }

    @Test
    void silenceNeverAnswersADecision() {
        Objective o = changed(
                changed(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.RequestDecision(ask("Keep it?"))),
                new ObjectiveCommand.RunDone());
        // A restart, a stop, another finished turn, much later: none of them answers it or lets the objective go.
        for (ObjectiveCommand c : List.of(
                new ObjectiveCommand.Interrupted(),
                new ObjectiveCommand.RunStopped(),
                new ObjectiveCommand.RunDone(),
                new ObjectiveCommand.BriefSent("chat-1"))) {
            ObjectiveTransitions.Result r = ObjectiveTransitions.apply(o, c, T0 + 30L * 24 * 3600 * 1000);
            Objective after = r instanceof ObjectiveTransitions.Changed ch ? ch.objective() : o;
            assertTrue(after.decision("d1").orElseThrow().pending(), c.toString());
            assertEquals(ObjectiveState.WAITING_FOR_DECISION, after.state(), c.toString());
        }
    }

    @Test
    void aDecisionAskedOutsideATurnHoldsAtOnce() {
        Objective ready = in(ObjectiveState.REVIEW_READY, null);
        ObjectiveTransitions.Changed asked = apply(ready, new ObjectiveCommand.RequestDecision(ask("Keep it?")));
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, asked.objective().state());
        assertEquals(Objective.Reasons.DECISION, asked.objective().stateReason());
        assertEquals(2, asked.events().size(), "asked, then the state");
    }

    @Test
    void theSameQuestionAgainChangesNothingAndAtMostThreeWait() {
        Objective o = changed(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.RequestDecision(ask("Keep it?")));
        unchanged(o, new ObjectiveCommand.RequestDecision(ask("Keep it?")));
        assertEquals(
                "d1",
                ObjectiveTransitions.sameDecision(o, ask("Keep it?"))
                        .orElseThrow()
                        .id());
        o = changed(o, new ObjectiveCommand.RequestDecision(ask("Which store?")));
        o = changed(o, new ObjectiveCommand.RequestDecision(ask("Which port?")));
        assertEquals("tooManyDecisions", refused(o, new ObjectiveCommand.RequestDecision(ask("A fourth?"))));
        assertEquals("blankQuestion", refused(o, new ObjectiveCommand.RequestDecision(ask("  "))));
        assertEquals(
                List.of("d1", "d2", "d3"),
                o.decisions().stream().map(Decision::id).toList());
    }

    @Test
    void anAnswerIsRecordedOnceAndReleasesTheObjective() {
        Objective o = changed(
                changed(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.RequestDecision(ask("Keep it?"))),
                new ObjectiveCommand.RunDone());
        ObjectiveTransitions.Changed answered =
                apply(o, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.CHOSEN, " Keep "));
        Objective after = answered.objective();
        Decision d = after.decision("d1").orElseThrow();
        assertEquals(Decision.Status.CHOSEN, d.status());
        assertEquals("Keep", d.answer());
        assertEquals(T0 + 1, d.answeredAt());
        assertEquals(ObjectiveState.REVIEW_READY, after.state(), "nothing holds it; the answer's prompt runs it");
        assertEquals("d1=CHOSEN", answered.events().getFirst().detail());

        unchanged(after, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.CHOSEN, "Keep"));
        assertEquals(
                "answered", refused(after, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.REJECTED, "")));
        assertEquals(
                "unknownDecision",
                refused(after, new ObjectiveCommand.AnswerDecision("d9", Decision.Status.CHOSEN, "Keep")));
        assertEquals(
                "unknownDecision", refused(o, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.PENDING, "")));
    }

    @Test
    void aDeferredDecisionNoLongerHoldsButCanBeAnsweredLater() {
        Objective o = changed(
                changed(in(ObjectiveState.RUNNING, null), new ObjectiveCommand.RequestDecision(ask("Keep it?"))),
                new ObjectiveCommand.RunDone());
        Objective deferred = changed(o, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.DEFERRED, ""));
        assertEquals(ObjectiveState.REVIEW_READY, deferred.state());
        assertTrue(deferred.decision("d1").orElseThrow().open());
        assertTrue(deferred.pendingDecisions().isEmpty());
        Objective ran = changed(changed(deferred, new ObjectiveCommand.RunWorking()), new ObjectiveCommand.RunDone());
        assertEquals(ObjectiveState.REVIEW_READY, ran.state(), "a deferred decision does not hold a turn's end");
        Objective later =
                changed(ran, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.ANSWERED, "Use SQLite"));
        assertEquals("Use SQLite", later.decision("d1").orElseThrow().answer());
    }

    @Test
    void aDecisionKeepsOnlyARecommendationAmongItsOptions() {
        assertEquals(-1, new Decision.Ask("c", "q", "", List.of(), 0, "").recommended());
        assertEquals(-1, new Decision.Ask("c", "q", "", List.of(new Decision.Option("a", "")), 3, "").recommended());
        assertNull(Decision.asked("d1", new Decision.Ask("c", "q", "", List.of(), -1, ""), T0)
                .recommendation());
    }

    @Test
    void idsAreSafeFileNames() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ObjectiveTransitions.create("../x", "/p", "o", List.of(), "c", T0));
        assertTrue(Objective.newId(T0).matches("o-[0-9a-z]+-[0-9a-z]+"));
    }
}
