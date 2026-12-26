package com.editora.objective;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review groups (O8): made of whole files by plan step or by criterion, the rest kept apart; what was said of a group
 * recorded as metadata and seen again when its files change; the turns and marks kept and capped.
 */
class ReviewGroupTest {

    private static final long T0 = 1_000;

    private static Objective made() {
        return ObjectiveTransitions.create(
                        "o-1", "/p", "Retry payments", List.of("tests pass", "docs updated"), "chat-1", T0)
                .objective();
    }

    private static Objective apply(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, T0 + 1))
                .objective();
    }

    /** s1 "Add a retry" checked by c1, s2 "Write the docs" checked by c2, s3 "Tidy up" by none. */
    private static Objective planned() {
        return apply(
                made(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(
                                new PlanMatcher.Input("", "Add a retry", PlanStep.Status.PENDING, "", List.of(), "c1"),
                                new PlanMatcher.Input(
                                        "", "Write the docs", PlanStep.Status.PENDING, "", List.of(), "c2"),
                                new PlanMatcher.Input("", "Tidy up", PlanStep.Status.PENDING, "", List.of(), ""))));
    }

    private static Objective turn(Objective o, int n, List<String> files, String... steps) {
        return apply(o, new ObjectiveCommand.RecordTurn(new TurnRecord("chat-1", n, T0 + n, files, List.of(steps))));
    }

    private static List<String> shape(List<ReviewGroup> groups) {
        return groups.stream()
                .map(g -> g.key() + " " + g.files() + " " + g.turns())
                .toList();
    }

    @Test
    void groupsByStepAreWholeFilesOfTheTurnsThatWorkedOnEachAndTheRestApart() {
        Objective o = planned();
        o = turn(o, 1, List.of("src/Retry.java", "src/RetryTest.java"), "s1");
        o = turn(o, 2, List.of("src/Retry.java", "README.md"), "s1", "s2");
        o = turn(o, 3, List.of("build.log"));
        assertEquals(
                List.of(
                        "step:s1 [README.md, src/Retry.java, src/RetryTest.java] 2",
                        "step:s2 [README.md, src/Retry.java] 1",
                        "step:- [build.log] 1"),
                shape(ReviewGroup.of(o, ReviewGroup.By.STEP)),
                "a turn on two steps is in both, every file of it: none split; s3 changed nothing, so no group");
    }

    private static PlanMatcher.Input step(String text, String criterion, String intent) {
        return new PlanMatcher.Input("", text, PlanStep.Status.PENDING, "", List.of(), criterion, "", intent, "");
    }

    @Test
    void groupsByIntentGatherTheStepsThatShareOneCaseAsideAndTheRestIsWhatHasNone() {
        Objective o = apply(
                made(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(
                                step("Add a policy", "c1", "Retry policy"),
                                step("Write the docs", "c2", "Docs"),
                                step("Use the policy", "", "retry Policy"),
                                step("Tidy up", "", ""),
                                step("Say nothing", "", "-"))));
        assertTrue(ReviewGroup.hasIntents(o));
        assertFalse(ReviewGroup.hasIntents(planned()));
        o = turn(o, 1, List.of("Policy.java"), "s1");
        o = turn(o, 2, List.of("Client.java", "README.md"), "s3", "s2");
        o = turn(o, 3, List.of("build.log"), "s4");
        o = turn(o, 4, List.of("more.log"), "s5");
        o = turn(o, 5, List.of("loose.txt"));
        List<ReviewGroup> groups = ReviewGroup.of(o, ReviewGroup.By.INTENT);
        assertEquals(
                List.of(
                        "intent:retry policy [Client.java, Policy.java, README.md] 2",
                        "intent:docs [Client.java, README.md] 1",
                        "intent:- [build.log, loose.txt, more.log] 3"),
                shape(groups),
                "in the plan's order; a turn on two intents is in both");
        assertEquals("Retry policy", groups.getFirst().ref(), "as its first step has it");
        assertEquals(
                List.of("s1", "s3"),
                ReviewGroup.steps(o, groups.getFirst()).stream()
                        .map(PlanStep::id)
                        .toList());
        assertEquals(
                List.of("s4"),
                ReviewGroup.steps(o, groups.getLast()).stream()
                        .map(PlanStep::id)
                        .toList());
        for (ReviewGroup g : groups) {
            assertTrue(ReviewGroup.validKey(g.key()), g.key());
        }
        assertFalse(ReviewGroup.validKey("intent:"));
        assertFalse(ReviewGroup.validKey("intent:a\nb"));
    }

    @Test
    void groupsByAgentAreTheLeadsThenEachRolesInTheirOrder() {
        Objective o = planned();
        o = apply(o, new ObjectiveCommand.AddRole(new Role("chat-9", Role.Kind.TESTER, "", T0)));
        o = apply(
                o,
                new ObjectiveCommand.RecordTurn(
                        new TurnRecord("chat-9", 1, T0, List.of("RetryTest.java"), List.of("s1"))));
        o = turn(o, 1, List.of("Retry.java"), "s1");
        List<ReviewGroup> groups = ReviewGroup.of(o, ReviewGroup.By.AGENT);
        assertEquals(List.of("agent:chat-1 [Retry.java] 1", "agent:chat-9 [RetryTest.java] 1"), shape(groups));
        assertEquals(List.of("chat-1#1"), groups.getFirst().made());
        assertTrue(ReviewGroup.validKey("agent:" + java.util.UUID.randomUUID()));
    }

    @Test
    void groupsByCriterionGoThroughTheStepsThatCheckItAndTheRestIsWhatNoneChecks() {
        Objective o = planned();
        o = turn(o, 1, List.of("src/Retry.java"), "s1");
        o = turn(o, 2, List.of("README.md"), "s2");
        o = turn(o, 3, List.of("src/Util.java", "src/Retry.java"), "s3");
        assertEquals(
                List.of(
                        "criterion:c1 [src/Retry.java] 1",
                        "criterion:c2 [README.md] 1",
                        "criterion:- [src/Util.java] 1"),
                shape(ReviewGroup.of(o, ReviewGroup.By.CRITERION)),
                "s3 is checked by none: its file c1 already holds is not repeated in the rest");
        assertEquals(List.of(), ReviewGroup.of(made(), ReviewGroup.By.CRITERION), "no turn: no group");
    }

    @Test
    void acceptingIsMetadataAndAChangedOrNewFileMakesTheGroupToBeReviewedAgain() {
        Objective o = turn(planned(), 1, List.of("a.txt", "b.txt"), "s1");
        ReviewGroup g = ReviewGroup.of(o, ReviewGroup.By.STEP).getFirst();
        Map<String, String> prints = Map.of("a.txt", "aaa", "b.txt", "bbb");
        assertEquals(ReviewGroup.Status.TO_REVIEW, ReviewGroup.status(o, g, prints));

        ObjectiveTransitions.Changed accepted = assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                ObjectiveTransitions.apply(
                        o, new ObjectiveCommand.MarkGroup("step:s1", GroupReview.Status.ACCEPTED, "", prints), T0 + 5));
        o = accepted.objective();
        assertEquals(
                "REVIEW step:s1=accepted",
                accepted.events().getFirst().kind() + " "
                        + accepted.events().getFirst().detail());
        assertEquals(ObjectiveState.READY, o.state(), "review metadata moves nothing");
        assertEquals(o.plan(), planned().plan());
        assertEquals(ReviewGroup.Status.ACCEPTED, ReviewGroup.status(o, g, prints));
        assertEquals(ReviewGroup.Status.ACCEPTED, ReviewGroup.status(o, g, Map.of()), "not read yet: as it was");
        assertEquals(
                ReviewGroup.Status.CHANGED,
                ReviewGroup.status(o, g, Map.of("a.txt", "aaa", "b.txt", "b2")),
                "a file changed since");

        Objective grown = turn(o, 2, List.of("c.txt"), "s1");
        ReviewGroup bigger = ReviewGroup.of(grown, ReviewGroup.By.STEP).getFirst();
        assertEquals(
                ReviewGroup.Status.CHANGED,
                ReviewGroup.status(grown, bigger, Map.of("a.txt", "aaa", "b.txt", "bbb", "c.txt", "ccc")),
                "a file joined the group since");
    }

    @Test
    void aRevisionAskedIsKeptWithItsNoteAndSeenRevisedOnceTheFilesChange() {
        Objective o = turn(planned(), 1, List.of("a.txt"), "s1");
        ReviewGroup g = ReviewGroup.of(o, ReviewGroup.By.STEP).getFirst();
        o = apply(
                o,
                new ObjectiveCommand.MarkGroup(
                        "step:s1", GroupReview.Status.REVISION, "  Use a backoff  ", Map.of("a.txt", "aaa")));
        assertEquals("Use a backoff", o.review().mark("step:s1").orElseThrow().note());
        assertEquals(ReviewGroup.Status.REVISION_ASKED, ReviewGroup.status(o, g, Map.of("a.txt", "aaa")));
        assertEquals(ReviewGroup.Status.REVISED, ReviewGroup.status(o, g, Map.of("a.txt", "a2")));

        o = apply(o, new ObjectiveCommand.MarkGroup("step:s1", GroupReview.Status.ACCEPTED, "", Map.of("a.txt", "a2")));
        assertEquals(1, o.review().marks().size(), "what was said before is replaced");
        assertEquals(ReviewGroup.Status.ACCEPTED, ReviewGroup.status(o, g, Map.of("a.txt", "a2")));
        assertInstanceOf(
                ObjectiveTransitions.Refused.class,
                ObjectiveTransitions.apply(
                        o, new ObjectiveCommand.MarkGroup("files:x", GroupReview.Status.ACCEPTED, "", Map.of()), T0),
                "not a group's key");
    }

    @Test
    void aTurnIsKeptOnceOnlyWhenItChangedFilesAndTheOldestGoPastTheCap() {
        Objective o = planned();
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(
                        o,
                        new ObjectiveCommand.RecordTurn(new TurnRecord("chat-1", 1, T0, List.of(), List.of("s1"))),
                        T0),
                "no file changed: nothing to review");
        o = turn(o, 1, List.of("b.txt", "a.txt", "a.txt", "dir\\c.txt"), "s1");
        assertEquals(
                List.of("a.txt", "b.txt", "dir/c.txt"),
                o.review().turns().getFirst().files());
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(
                        o,
                        new ObjectiveCommand.RecordTurn(new TurnRecord(
                                "chat-1", 1, T0 + 1, List.of("a.txt", "b.txt", "dir/c.txt"), List.of("s1"))),
                        T0),
                "the same turn again: unchanged but for its time");
        for (int n = 2; n <= ObjectiveReview.MAX_TURNS + 5; n++) {
            o = turn(o, n, List.of("f" + n + ".txt"));
        }
        assertEquals(ObjectiveReview.MAX_TURNS, o.review().turns().size());
        assertEquals("chat-1#6", o.review().turns().getFirst().key(), "the oldest went first");
        assertTrue(ReviewGroup.validKey("step:-"));
        assertFalse(ReviewGroup.validKey("step:s1/x"));
    }

    @Test
    void theStepsATurnWorkedOnAreThoseInProgressOrMoved() {
        Objective o = apply(
                made(),
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.AGENT_LIST,
                        List.of(
                                PlanMatcher.Input.listed("Read", "completed", ""),
                                PlanMatcher.Input.listed("Fix", "in_progress", ""),
                                PlanMatcher.Input.listed("Test", "pending", ""),
                                PlanMatcher.Input.listed("Ship", "pending", ""))));
        Plan before = o.plan();
        Objective after = apply(
                o,
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.AGENT_LIST,
                        List.of(
                                PlanMatcher.Input.listed("Read", "completed", ""),
                                PlanMatcher.Input.listed("Fix", "completed", ""),
                                PlanMatcher.Input.listed("Test", "in_progress", ""),
                                PlanMatcher.Input.listed("Ship", "pending", ""),
                                PlanMatcher.Input.listed("Tell them", "completed", ""))));
        assertEquals(
                List.of("s2", "s3", "s5"),
                ReviewGroup.stepsWorked(before, after.plan()),
                "s1 done before, s4 untouched: not worked on");
        assertEquals(List.of("s2"), ReviewGroup.stepsWorked(before, before), "in progress through the turn");
        assertEquals(List.of(), ReviewGroup.stepsWorked(Plan.NONE, Plan.NONE));
    }
}
