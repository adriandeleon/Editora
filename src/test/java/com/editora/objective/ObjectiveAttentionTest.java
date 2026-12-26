package com.editora.objective;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mission Control's order and the notifications (O7): what needs the developer first, the latest change first within
 * it, a search over what an objective says, counts in every group, and each notification once, never one for what an
 * objective already waited on before this window saw it.
 */
class ObjectiveAttentionTest {

    private static Objective made(String id, String outcome, long at) {
        return ObjectiveTransitions.create(id, "/p", outcome, List.of("tests pass"), "chat-" + id, at)
                .objective();
    }

    private static Objective apply(Objective o, ObjectiveCommand c, long at) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, at))
                .objective();
    }

    private static Objective working(Objective o, long at) {
        return ObjectiveTransitions.apply(o, new ObjectiveCommand.RunWorking(), at)
                        instanceof ObjectiveTransitions.Changed c
                ? c.objective()
                : o; // working already
    }

    private static Objective asked(Objective o, String question, long at) {
        Decision.Ask ask = new Decision.Ask(o.runIds().getFirst(), question, "", List.of(), -1, "");
        return apply(working(o, at), new ObjectiveCommand.RequestDecision(ask), at);
    }

    private static Objective done(Objective o, long at) {
        return apply(working(o, at), new ObjectiveCommand.RunDone(), at);
    }

    private static List<String> ids(List<Objective> list) {
        return list.stream().map(Objective::id).toList();
    }

    @Test
    void aDecisionThenReviewThenWorkThenEndedEachTheLatestChangedFirst() {
        Objective running = working(made("o-run", "Run", 1), 50);
        Objective olderRunning = working(made("o-old", "Old", 1), 10);
        Objective review = done(made("o-rev", "Review", 1), 20);
        Objective decision = asked(made("o-dec", "Decide", 1), "Keep the cache?", 5);
        Objective ended = apply(made("o-end", "End", 1), new ObjectiveCommand.Cancel(), 90);
        Objective paused = apply(working(made("o-pau", "Pause", 1), 3), new ObjectiveCommand.Interrupted(), 3);

        List<Objective> sorted =
                ObjectiveAttention.sorted(List.of(ended, running, review, olderRunning, decision, paused));
        assertEquals(List.of("o-dec", "o-pau", "o-rev", "o-run", "o-old", "o-end"), ids(sorted));
        assertEquals(ObjectiveAttention.Group.NEEDS_YOU, ObjectiveAttention.group(paused), "a pause needs you too");

        Map<ObjectiveAttention.Group, Integer> counts = ObjectiveAttention.counts(List.of(running, review));
        assertEquals(
                Map.of(
                        ObjectiveAttention.Group.NEEDS_YOU, 0,
                        ObjectiveAttention.Group.REVIEW, 1,
                        ObjectiveAttention.Group.RUNNING, 1,
                        ObjectiveAttention.Group.ENDED, 0),
                counts,
                "every group counted, none left out");
    }

    @Test
    void aSearchMatchesEachWordInTheOutcomeCriteriaIdOrWhatTheWindowAdds() {
        Objective o = made("o-7", "Retry payments", 1);
        assertTrue(ObjectiveAttention.matches(o, ""));
        assertTrue(ObjectiveAttention.matches(o, "  PAYMENTS retry "), "case and order aside");
        assertTrue(ObjectiveAttention.matches(o, "tests"), "a criterion's words");
        assertTrue(ObjectiveAttention.matches(o, "o-7"));
        assertTrue(ObjectiveAttention.matches(o, "editora payments", "editora", "agent/retry"), "its project");
        assertTrue(ObjectiveAttention.matches(o, "agent/retry", "editora", "agent/retry"), "its branch");
        assertFalse(ObjectiveAttention.matches(o, "payments refunds"), "every word, not any");
    }

    @Test
    void aDecisionThatWaitedWhenTheWindowFirstReadTheStoreIsNotToldOnALaterChange() {
        Objective decided = asked(working(made("o-1", "Retry payments", 1), 2), "Keep the cache?", 3);
        Objective checked = apply(decided, new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET), 4);
        assertEquals(
                List.of(),
                ObjectiveAttention.notices(List.of(decided), List.of(checked), new HashSet<>()),
                "a window opened after it was asked: what waited then is not news");
    }

    @Test
    void aNewDecisionAndReadyForReviewAreToldOnceAndNothingAnObjectiveWaitedOnBefore() {
        Objective before = working(made("o-1", "Retry payments", 1), 2);
        Objective decided = asked(before, "Keep the cache?", 3);
        Set<String> told = new HashSet<>();

        assertEquals(List.of(), ObjectiveAttention.notices(List.of(), List.of(decided), told), "new to this window");
        List<ObjectiveAttention.Notice> first = ObjectiveAttention.notices(List.of(before), List.of(decided), told);
        assertEquals(1, first.size());
        ObjectiveAttention.Notice n = first.getFirst();
        assertEquals(ObjectiveAttention.NoticeKind.DECISION, n.kind());
        assertEquals("d1", n.decisionId());
        assertEquals("chat-o-1", n.runId(), "the run that asked");
        assertEquals(
                List.of(),
                ObjectiveAttention.notices(List.of(before), List.of(decided), told),
                "the same change heard again tells nothing");
        assertEquals(
                List.of(),
                ObjectiveAttention.notices(List.of(decided), List.of(decided), told),
                "still waiting: nothing new");

        Objective answered =
                apply(decided, new ObjectiveCommand.AnswerDecision("d1", Decision.Status.ANSWERED, "Keep it"), 4);
        Objective review = apply(working(answered, 5), new ObjectiveCommand.RunDone(), 6);
        List<ObjectiveAttention.Notice> ready = ObjectiveAttention.notices(List.of(answered), List.of(review), told);
        assertEquals(
                List.of(ObjectiveAttention.NoticeKind.REVIEW),
                ready.stream().map(ObjectiveAttention.Notice::kind).toList());
        assertEquals("chat-o-1", ready.getFirst().runId());
        assertEquals(List.of(), ObjectiveAttention.notices(List.of(review), List.of(review), told));
        Objective checked = apply(review, new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET), 6);
        assertEquals(
                List.of(),
                ObjectiveAttention.notices(List.of(review), List.of(checked), told),
                "still ready for review after another change: told once");

        Objective again = apply(working(review, 7), new ObjectiveCommand.RunDone(), 8);
        assertEquals(
                1,
                ObjectiveAttention.notices(List.of(working(review, 7)), List.of(again), told)
                        .size(),
                "ready again after more work: told again");
        Objective cancelled = apply(again, new ObjectiveCommand.Cancel(), 10);
        assertEquals(List.of(), ObjectiveAttention.notices(List.of(again), List.of(cancelled), told), "ended: nothing");
    }

    /**
     * Regression (blueprint comparison 2026-12-18): a role's run is the newest once one is added (O10), and Mission
     * Control, the Done notification and Request Revision went to the role. They go to the lead.
     */
    @Test
    void theLeadIsTheNewestRunThatIsNoRoleNeverATesterOrReviewerAddedAfterIt() {
        Objective o = made("o-r", "Fix the parser", 1);
        assertEquals("chat-o-r", ObjectiveAttention.leadRun(o));
        Objective roles = apply(
                apply(o, new ObjectiveCommand.AddRole(new Role("tester-1", Role.Kind.TESTER, "", 2)), 2),
                new ObjectiveCommand.AddRole(new Role("reviewer-1", Role.Kind.REVIEWER, "m2", 3)),
                3);
        assertEquals(List.of("chat-o-r", "tester-1", "reviewer-1"), roles.runIds());
        assertEquals("chat-o-r", ObjectiveAttention.leadRun(roles), "the lead, not the reviewer added last");

        List<ObjectiveAttention.Notice> ready =
                ObjectiveAttention.notices(List.of(roles), List.of(done(roles, 4)), new HashSet<>());
        assertEquals(1, ready.size());
        assertEquals(ObjectiveAttention.NoticeKind.REVIEW, ready.getFirst().kind());
        assertEquals("chat-o-r", ready.getFirst().runId(), "Done opens the lead's session");
    }
}
