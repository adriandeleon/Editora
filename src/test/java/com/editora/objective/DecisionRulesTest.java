package com.editora.objective;

import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C6: what a decision blocks, its time limit (which approves nothing), the two ways to set it aside, and the order of
 * the decision inbox.
 */
class DecisionRulesTest {

    private static Objective made(String id) {
        Objective o = ObjectiveTransitions.create(id, "/p", "Ship " + id, List.of("tests pass"), "chat-1", 0)
                .objective();
        return changed(
                o,
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.AGENT_LIST,
                        List.of(
                                PlanMatcher.Input.listed("Read the code", "pending", ""),
                                PlanMatcher.Input.listed("Write the store", "pending", ""))),
                0);
    }

    private static Objective changed(Objective o, ObjectiveCommand c, long at) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, at))
                .objective();
    }

    private static String refused(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Refused.class, ObjectiveTransitions.apply(o, c, 99))
                .reason();
    }

    private static ObjectiveCommand ask(String question, List<String> blocks, long limit) {
        return new ObjectiveCommand.RequestDecision(new Decision.Ask(
                "chat-1", question, "", List.of(new Decision.Option("Keep", "")), 0, "", List.of(), blocks, limit));
    }

    private static Objective waiting(Objective o) {
        return changed(changed(o, new ObjectiveCommand.RunWorking(), 20), new ObjectiveCommand.RunDone(), 21);
    }

    @Test
    void aTimeLimitPausesTheObjectiveAndApprovesNothing() {
        Objective o = waiting(changed(made("a"), ask("Keep?", List.of(), 100), 10));
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, o.state());
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(o, new ObjectiveCommand.ExpireDecisions(), 109),
                "not a moment early");

        ObjectiveTransitions.Changed ch = assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                ObjectiveTransitions.apply(o, new ObjectiveCommand.ExpireDecisions(), 110));
        Objective expired = ch.objective();
        assertEquals(ObjectiveState.PAUSED, expired.state());
        assertEquals(Objective.Reasons.DECISION_EXPIRED, expired.stateReason());
        Decision d = expired.decision("d1").orElseThrow();
        assertEquals(Decision.Status.EXPIRED, d.status());
        assertEquals("", d.answer(), "nobody answered");
        assertFalse(d.decided());
        assertEquals(
                List.of(ObjectiveEvent.Kind.DECISION_EXPIRED, ObjectiveEvent.Kind.STATE),
                ch.events().stream().map(ObjectiveEvent::kind).toList());
        assertEquals("d1", ch.events().getFirst().detail());
        assertEquals("decisionWaits", refused(expired, new ObjectiveCommand.Accept(true)), "nor accepted past it");

        // The runs' records are read again (a restart, another change): it stays paused for that reason.
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(expired, new ObjectiveCommand.RunDone(), 120));

        Objective answered =
                changed(expired, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.CHOSEN, "Keep"), 130);
        assertEquals(ObjectiveState.REVIEW_READY, answered.state(), "answered late: it goes on");
    }

    @Test
    void oneStillInTimeKeepsItWaitingAndTheLastToExpirePausesIt() {
        Objective o = changed(made("a"), ask("First?", List.of(), 100), 10);
        o = waiting(changed(o, ask("Second?", List.of(), 500), 10));
        o = changed(o, new ObjectiveCommand.ExpireDecisions(), 200);
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, o.state());
        o = changed(o, new ObjectiveCommand.ExpireDecisions(), 600);
        assertEquals(ObjectiveState.PAUSED, o.state());
        o = changed(o, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.CHOSEN, "Keep"), 700);
        assertEquals(ObjectiveState.PAUSED, o.state(), "the second still has no answer");
    }

    @Test
    void aLimitThatPassesWhileATurnRunsPausesItAtItsEnd() {
        Objective o = changed(made("a"), new ObjectiveCommand.RunWorking(), 5);
        o = changed(changed(o, ask("Keep?", List.of(), 10), 10), new ObjectiveCommand.ExpireDecisions(), 50);
        assertEquals(ObjectiveState.RUNNING, o.state(), "the turn goes on");
        o = changed(o, new ObjectiveCommand.RunDone(), 60);
        assertEquals(ObjectiveState.PAUSED, o.state());
        assertEquals(Objective.Reasons.DECISION_EXPIRED, o.stateReason());
    }

    @Test
    void askedAgainOnceExpiredItWaitsAgainUnderItsId() {
        Objective o = waiting(changed(made("a"), ask("Keep?", List.of(), 10), 10));
        o = changed(o, new ObjectiveCommand.ExpireDecisions(), 50);
        o = changed(o, ask("Keep?", List.of(), 10), 60);
        assertEquals(1, o.decisions().size());
        Decision d = o.decision("d1").orElseThrow();
        assertTrue(d.pending());
        assertEquals(70, d.expiresAt(), "its new limit");
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, o.state());
    }

    @Test
    void keptBlockedItHoldsAndGoOnLetsGo() {
        Objective o = waiting(changed(made("a"), ask("Keep?", List.of(), 100), 10));
        Objective held = changed(o, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.HELD, ""), 30);
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, held.state());
        assertTrue(held.pendingDecisions().isEmpty());
        assertEquals(1, held.holdingDecisions().size());
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(held, new ObjectiveCommand.ExpireDecisions(), 500),
                "set aside by the developer: its limit is over");
        assertEquals("decisionWaits", refused(held, new ObjectiveCommand.Accept(true)));

        Objective on = changed(held, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.DEFERRED, ""), 40);
        assertEquals(ObjectiveState.REVIEW_READY, on.state());
        assertTrue(on.decision("d1").orElseThrow().open());
        assertEquals(
                "answered",
                refused(on, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.HELD, "")),
                "the agent went on without it: it is not blocked again");
    }

    @Test
    void theDeveloperNeverSetsADecisionExpired() {
        Objective o = changed(made("a"), ask("Keep?", List.of(), 100), 10);
        assertEquals(
                "unknownDecision", refused(o, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.EXPIRED, "")));
    }

    @Test
    void onlyTheStepsItNamesAreBlockedAndOnlyUntilItIsAnswered() {
        assertEquals("unknownBlocked", refused(made("a"), ask("Keep?", List.of("s9"), 0)));
        Objective o = changed(made("a"), ask("Keep?", List.of("s2"), 10), 10);
        PlanStep s1 = o.plan().step("s1").orElseThrow();
        PlanStep s2 = o.plan().step("s2").orElseThrow();
        assertEquals(Plan.StepState.PENDING, Plan.state(s1, o));
        assertEquals(Plan.StepState.BLOCKED, Plan.state(s2, o));
        assertTrue(
                ObjectiveBrief.of(o, s -> s).contains("blocked: decision d1 is not answered"),
                "a new run's brief says so");
        Objective expired = changed(o, new ObjectiveCommand.ExpireDecisions(), 50);
        assertEquals(Plan.StepState.BLOCKED, Plan.state(s2, expired), "a limit frees nothing");
        Objective answered =
                changed(expired, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.CHOSEN, "Keep"), 60);
        assertEquals(Plan.StepState.PENDING, Plan.state(s2, answered));

        Objective whole = changed(made("b"), ask("Keep?", List.of(), 0), 10);
        assertEquals(Plan.StepState.PENDING, Plan.state(s2, whole), "one that holds the objective names no step");
    }

    @Test
    void onlyADecisionMadeIsWrittenAndAlsoAfterTheEnd() {
        Objective o = changed(made("a"), ask("Keep?", List.of(), 0), 10);
        ObjectiveCommand record = new ObjectiveCommand.RecordAdr("d1", "docs/adr/0001-keep.md");
        assertEquals("unknownDecision", refused(o, record));
        o = changed(o, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.CHOSEN, "Keep"), 20);
        o = changed(o, new ObjectiveCommand.Cancel(), 30);
        o = changed(o, record, 40);
        assertEquals(ObjectiveState.CANCELLED, o.state());
        assertEquals("docs/adr/0001-keep.md", o.decision("d1").orElseThrow().adr());
        assertInstanceOf(ObjectiveTransitions.Unchanged.class, ObjectiveTransitions.apply(o, record, 50), "once");
    }

    @Test
    void theInboxHasTheSoonestLimitFirstThenTheLongestAskedThenExpiredThenKeptBlocked() {
        Objective a = changed(made("a"), ask("No limit, later", List.of(), 0), 20);
        a = changed(a, ask("Long limit", List.of(), 900), 20);
        Objective b = changed(made("b"), ask("No limit, earlier", List.of(), 0), 10);
        b = changed(b, ask("Short limit", List.of(), 100), 30);
        b = changed(b, ask("Passed", List.of(), 5), 30);
        b = changed(b, new ObjectiveCommand.ExpireDecisions(), 40);
        Objective c = changed(made("c"), ask("Set aside", List.of(), 0), 1);
        c = changed(c, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.HELD, ""), 2);
        c = changed(c, ask("Gone on without", List.of(), 0), 3);
        c = changed(c, new ObjectiveCommand.AnswerDecision("d2", Decision.Status.DEFERRED, ""), 4);
        Objective ended =
                changed(changed(made("e"), ask("Of one ended", List.of(), 0), 1), new ObjectiveCommand.Cancel(), 2);
        assertEquals(
                List.of("Short limit", "Long limit", "No limit, earlier", "No limit, later", "Passed", "Set aside"),
                ObjectiveAttention.inbox(List.of(a, b, c, ended)).stream()
                        .map(w -> w.decision().question())
                        .toList());
        assertEquals(ObjectiveAttention.Group.NEEDS_YOU, ObjectiveAttention.group(c));
        assertTrue(ObjectiveAttention.matches(b, "short"), "found by its question");
    }

    @Test
    void askedAgainOnceExpiredItIsToldAgain() {
        Objective asked = waiting(changed(made("a"), ask("Keep?", List.of(), 10), 10));
        Objective expired = changed(asked, new ObjectiveCommand.ExpireDecisions(), 50);
        Objective again = changed(expired, ask("Keep?", List.of(), 10), 60);
        var told = new HashSet<String>();
        assertEquals(
                1,
                ObjectiveAttention.notices(List.of(made("a")), List.of(asked), told)
                        .size());
        assertEquals(
                0,
                ObjectiveAttention.notices(List.of(asked), List.of(expired), told)
                        .size());
        assertEquals(
                1,
                ObjectiveAttention.notices(List.of(expired), List.of(again), told)
                        .size());
    }
}
