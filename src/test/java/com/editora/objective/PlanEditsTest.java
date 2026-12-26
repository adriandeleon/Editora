package com.editora.objective;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The developer's control of a plan (C5): each change a revision of theirs, held against the lead's list until the lead
 * is told; owners; what a turn completed kept as a checkpoint; a failure that is expected told from one that is not.
 */
class PlanEditsTest {

    private static final long T0 = 1_000;

    private static Objective made() {
        return ObjectiveTransitions.create("o-1", "/p", "Retry payments", List.of("tests pass"), "lead", T0)
                .objective();
    }

    private static ObjectiveTransitions.Result apply(Objective o, ObjectiveCommand c) {
        return ObjectiveTransitions.apply(o, c, T0 + 1);
    }

    private static Objective changed(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, apply(o, c)).objective();
    }

    private static Objective edit(Objective o, PlanEdit.Kind kind, String step, String value) {
        return changed(o, new ObjectiveCommand.EditPlan(kind, step, value));
    }

    private static String refusal(Objective o, PlanEdit.Kind kind, String step, String value) {
        return assertInstanceOf(
                        ObjectiveTransitions.Refused.class, apply(o, new ObjectiveCommand.EditPlan(kind, step, value)))
                .reason();
    }

    /** The lead's list: {@code text=status}, pending for none. */
    private static Objective listed(Objective o, String... entries) {
        List<PlanMatcher.Input> steps = Arrays.stream(entries)
                .map(e -> e.split("=", 2))
                .map(kv -> PlanMatcher.Input.listed(kv[0], kv.length == 2 ? kv[1] : "pending", ""))
                .toList();
        return switch (apply(o, new ObjectiveCommand.UpdatePlan(Plan.Source.AGENT_LIST, steps))) {
            case ObjectiveTransitions.Changed c -> c.objective();
            default -> o;
        };
    }

    private static PlanMatcher.Input tool(String id, String text, String status, Integer... after) {
        return new PlanMatcher.Input(id, text, PlanStep.Status.parse(status), "", List.of(after), "");
    }

    private static Objective set(Objective o, PlanMatcher.Input... steps) {
        return changed(o, new ObjectiveCommand.UpdatePlan(Plan.Source.TOOL, List.of(steps)));
    }

    private static Objective told(Objective o) {
        return changed(o, new ObjectiveCommand.PlanTold(o.plan().revision()));
    }

    private static List<String> live(Objective o) {
        return o.plan().live().stream().map(PlanStep::id).toList();
    }

    private static PlanStep step(Objective o, String id) {
        return o.plan().step(id).orElseThrow();
    }

    private static final String[] LIST = {"Read the code=completed", "Write the test", "Fix the parser", "Ship it"};

    @Test
    void eachChangeIsARevisionOfTheirsKeptToBeToldAndLoggedByIds() {
        Objective o = listed(made(), LIST);
        ObjectiveTransitions.Changed added = assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                apply(o, new ObjectiveCommand.EditPlan(PlanEdit.Kind.INSERT, "s2", "  Test the\nminus sign ")));
        Plan plan = added.objective().plan();
        assertEquals(2, plan.revision());
        assertTrue(plan.change().byYou());
        assertFalse(plan.change().material(), "they know what they changed: nothing to surface to them");
        assertEquals(List.of("s1", "s2", "s5", "s3", "s4"), live(added.objective()));
        assertEquals("Test the minus sign", step(added.objective(), "s5").text());
        assertEquals(List.of(), step(added.objective(), "s5").dependsOn(), "no step waits in this plan: nor does it");
        assertEquals(List.of(new PlanEdit(2, PlanEdit.Kind.INSERT, "s5", "s2")), plan.untold());
        assertEquals(
                List.of("PLAN_EDIT r2 INSERT s5"),
                added.events().stream().map(e -> e.kind() + " " + e.detail()).toList());

        Objective moved = edit(added.objective(), PlanEdit.Kind.MOVE, "s4", "up");
        assertEquals(List.of("s1", "s2", "s5", "s4", "s3"), live(moved));
        moved = edit(moved, PlanEdit.Kind.MOVE, "s4", "up");
        assertEquals(List.of("s1", "s2", "s4", "s5", "s3"), live(moved));
        assertEquals(
                List.of(
                        new PlanEdit(2, PlanEdit.Kind.INSERT, "s5", "s2"),
                        new PlanEdit(4, PlanEdit.Kind.MOVE, "s4", "s2")),
                moved.plan().untold(),
                "two moves of a step are told once, where it ended up");
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                apply(moved, new ObjectiveCommand.EditPlan(PlanEdit.Kind.MOVE, "s1", "up")),
                "already first");

        Objective told = told(moved);
        assertEquals(List.of(), told.plan().untold());
        assertEquals(4, told.plan().revision(), "telling revises nothing");
        assertInstanceOf(ObjectiveTransitions.Unchanged.class, apply(told, new ObjectiveCommand.PlanTold(9)));
    }

    @Test
    void aChangeMadeAfterWhatWasToldIsStillToBeTold() {
        Objective o = edit(listed(made(), LIST), PlanEdit.Kind.CANCEL, "s4", "");
        int heard = o.plan().revision();
        o = edit(o, PlanEdit.Kind.MOVE, "s3", "up");
        Objective told = changed(o, new ObjectiveCommand.PlanTold(heard));
        assertEquals(
                List.of(new PlanEdit(3, PlanEdit.Kind.MOVE, "s3", "s1")),
                told.plan().untold());
    }

    @Test
    void aStepNeverGoesAheadOfOneItWaitsForAndACancelledOnesWaitersWaitForWhatItWaitedFor() {
        Objective o = set(
                made(),
                tool("", "Analyze", "completed"),
                tool("", "Fix", "pending", 1),
                tool("", "Review", "pending", 2),
                tool("", "Docs", "pending", 1));
        assertEquals("stepWaits", refusal(o, PlanEdit.Kind.MOVE, "s3", "up"));
        assertEquals("stepWaits", refusal(o, PlanEdit.Kind.MOVE, "s2", "down"));
        assertFalse(o.plan().canMove(step(o, "s3"), true));
        assertTrue(o.plan().canMove(step(o, "s4"), true));
        assertFalse(o.plan().canMove(step(o, "s1"), true), "no place above the first");
        assertFalse(o.plan().canMove(step(o, "s4"), false), "nor under the last");
        assertEquals(List.of("s1", "s2", "s4", "s3"), live(edit(o, PlanEdit.Kind.MOVE, "s4", "up")));

        Objective cut = edit(o, PlanEdit.Kind.CANCEL, "s2", "");
        assertEquals(List.of("s1", "s3", "s4"), live(cut));
        assertEquals(List.of("s1"), step(cut, "s3").dependsOn(), "Review still comes after Analyze");

        Objective grown = edit(o, PlanEdit.Kind.INSERT, "s3", "Security review");
        assertEquals(
                List.of("s3"), step(grown, "s5").dependsOn(), "in a plan whose steps wait, it waits for that step");
    }

    @Test
    void whatCannotBeDoneIsRefusedWithItsReason() {
        Objective o = listed(made(), LIST);
        assertEquals("stepNotDone", refusal(o, PlanEdit.Kind.RETRY, "s2", ""));
        assertEquals("stepDone", refusal(o, PlanEdit.Kind.CANCEL, "s1", ""));
        assertEquals("stepDone", refusal(o, PlanEdit.Kind.REASSIGN, "s1", ""));
        assertEquals("unknownRole", refusal(o, PlanEdit.Kind.REASSIGN, "s2", "someone"));
        assertEquals("unknownStep", refusal(o, PlanEdit.Kind.CANCEL, "s9", ""));
        assertEquals("unknownStep", refusal(o, PlanEdit.Kind.INSERT, "s9", "x"));
        assertEquals("blankStep", refusal(o, PlanEdit.Kind.INSERT, "s1", "  "));
        Objective full = o;
        while (full.plan().live().size() < Plan.MAX_LIVE) {
            full = edit(full, PlanEdit.Kind.INSERT, "s1", "more " + full.plan().next());
        }
        assertEquals("tooManySteps", refusal(full, PlanEdit.Kind.INSERT, "s1", "one more"));
        Objective over = changed(o, new ObjectiveCommand.Cancel());
        assertEquals("ended", refusal(over, PlanEdit.Kind.CANCEL, "s2", ""));
    }

    @Test
    void aListSentWithoutKnowingUndoesNoneOfThem() {
        Objective o = listed(made(), LIST);
        o = edit(o, PlanEdit.Kind.RETRY, "s1", "");
        assertEquals(PlanStep.Status.PENDING, step(o, "s1").status());
        o = edit(o, PlanEdit.Kind.CANCEL, "s4", "");
        o = edit(o, PlanEdit.Kind.INSERT, "s2", "Test the minus sign");
        o = edit(o, PlanEdit.Kind.MOVE, "s3", "up");
        assertEquals(List.of("s1", "s2", "s3", "s5"), live(o));

        // The lead, mid-turn, sends its own list again, one step further, with a step of its own.
        Objective after = listed(
                o,
                "Read the code=completed",
                "Write the test=in_progress",
                "Update the parser docs page",
                "Fix the parser",
                "Ship it");
        assertEquals(List.of("s1", "s2", "s6", "s3", "s5"), live(after), "theirs kept; its new one where it put it");
        assertEquals(PlanStep.Status.PENDING, step(after, "s1").status(), "to be done again, whatever it says");
        assertEquals(PlanStep.Status.IN_PROGRESS, step(after, "s2").status(), "its own news is taken");
        assertTrue(step(after, "s4").dropped());
        assertEquals(o.plan().untold(), after.plan().untold(), "still to be told");

        // Told, it says what it did: the step is done again, the order is its own; what it was told stands.
        Objective then = listed(
                told(after),
                "Read the code=completed",
                "Fix the parser",
                "Write the test=completed",
                "Update the parser docs page",
                "Ship it");
        assertEquals(PlanStep.Status.DONE, step(then, "s1").status());
        assertEquals(
                List.of("s1", "s3", "s5", "s2", "s6"), live(then), "the added step stays, after the one it followed");
        assertTrue(step(then, "s4").dropped(), "a cancelled step never comes back by its list");

        Objective taken = listed(then, "Read the code=completed", "Fix the parser", "Test the minus sign=in_progress");
        assertEquals(PlanStep.Mark.NONE, step(taken, "s5").mark(), "listed by the lead: the plan's as any other");
        assertEquals(PlanStep.Status.IN_PROGRESS, step(taken, "s5").status());
    }

    @Test
    void theToolIsRefusedUntilItsLeadIsToldAndNeverBringsBackACancelledStep() {
        Objective o = set(made(), tool("", "Read", "completed"), tool("", "Fix", "pending", 1), tool("", "Ship", ""));
        Objective cut = edit(o, PlanEdit.Kind.CANCEL, "s3", "");
        ObjectiveCommand again = new ObjectiveCommand.UpdatePlan(
                Plan.Source.TOOL, List.of(tool("s1", "Read", "completed"), tool("s2", "Fix", "completed", 1)));
        assertEquals(
                "planChanged",
                assertInstanceOf(ObjectiveTransitions.Refused.class, apply(cut, again))
                        .reason());
        Objective told = told(cut);
        assertEquals(PlanStep.Status.DONE, step(changed(told, again), "s2").status());
        for (PlanMatcher.Input back : List.of(tool("s3", "Ship", ""), tool("", "ship.", ""))) {
            assertEquals(
                    "cancelledStep",
                    assertInstanceOf(
                                    ObjectiveTransitions.Refused.class,
                                    apply(
                                            told,
                                            new ObjectiveCommand.UpdatePlan(
                                                    Plan.Source.TOOL, List.of(tool("s2", "Fix", ""), back))))
                            .reason());
        }
    }

    @Test
    void aStepAddedAndCancelledBeforeTheLeadHeardOfItIsNotTold() {
        Objective o = edit(listed(made(), LIST), PlanEdit.Kind.INSERT, "s2", "A slip");
        o = edit(o, PlanEdit.Kind.CANCEL, "s5", "");
        assertEquals(List.of(), o.plan().untold());
        assertNull(ObjectiveBrief.planChanged(o, s -> s));
    }

    @Test
    void aPlanMayStartWithTheDevelopersOwnStepAndTheLeadsListJoinsIt() {
        Objective o = edit(made(), PlanEdit.Kind.INSERT, "", "Check the changelog");
        assertEquals(1, o.plan().revision());
        assertTrue(o.plan().exists());
        Objective joined = listed(told(o), "Read the code", "Fix it");
        assertEquals(List.of("s1", "s2", "s3"), live(joined));
        assertEquals("Check the changelog", step(joined, "s1").text());
    }

    @Test
    void ownersAreNamedByRoleKeptByTheListAndSetByTheTool() {
        Objective o = changed(made(), new ObjectiveCommand.AddRole(new Role("t1", Role.Kind.TESTER, "", T0)));
        o = changed(o, new ObjectiveCommand.AddRole(new Role("t2", Role.Kind.TESTER, "", T0)));
        assertEquals("lead", o.ownerName(""));
        assertEquals("tester", o.ownerName("t1"));
        assertEquals("tester2", o.ownerName("t2"));
        assertEquals("t2", o.ownerNamed("Tester2").orElseThrow());
        assertEquals("", o.ownerNamed("lead").orElseThrow());
        assertTrue(o.ownerNamed("reviewer").isEmpty());

        o = edit(listed(o, LIST), PlanEdit.Kind.REASSIGN, "s2", "t1");
        assertEquals("t1", step(o, "s2").owner());
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                apply(o, new ObjectiveCommand.EditPlan(PlanEdit.Kind.REASSIGN, "s2", "t1")));
        String note = ObjectiveBrief.planChanged(o, s -> s);
        assertNotNull(note);
        assertTrue(note.contains("- Step s2 \"Write the test\" is now for the tester (session t1)"), note);
        assertTrue(note.contains("- [ ] s2: Write the test (for the tester)"), note);
        o = listed(told(o), "Read the code=completed", "Write the test=in_progress", "Fix the parser=in_progress");
        assertEquals("t1", step(o, "s2").owner(), "a list says nothing of owners");
        assertTrue(ObjectiveBrief.of(o, s -> s).contains("s2: Write the test (in progress; for the tester)"));

        Plan before = o.plan();
        assertEquals(List.of("s2"), ReviewGroup.stepsWorked(before, before, "t1", true), "its own step");
        assertEquals(List.of("s3"), ReviewGroup.stepsWorked(before, before, "lead", false), "not the tester's");
        assertEquals(
                List.of("s2", "s3"),
                ReviewGroup.stepsWorked(before, before, "t2", true),
                "a role with no step of its own: those in progress, as before owners");

        Objective byTool = changed(
                o,
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(
                                new PlanMatcher.Input(
                                        "s2", "Write the test", PlanStep.Status.PENDING, "", List.of(), "", ""),
                                new PlanMatcher.Input(
                                        "s3", "Fix the parser", PlanStep.Status.PENDING, "", List.of(), "", "t2"))));
        assertEquals("", step(byTool, "s2").owner());
        assertEquals("t2", step(byTool, "s3").owner());
    }

    @Test
    void theLeadIsToldEachChangeAndThePlanAsItIsWithSecretsOut() {
        Objective o = listed(made(), LIST);
        o = edit(o, PlanEdit.Kind.RETRY, "s1", "");
        o = edit(o, PlanEdit.Kind.CANCEL, "s4", "");
        o = edit(o, PlanEdit.Kind.INSERT, "", "Use key sk-SECRET");
        o = edit(o, PlanEdit.Kind.MOVE, "s3", "up");
        String note = ObjectiveBrief.planChanged(o, s -> s.replace("sk-SECRET", "[redacted]"));
        assertNotNull(note);
        assertTrue(note.startsWith("## The developer changed this objective's plan (now revision 5)\n"), note);
        assertTrue(note.contains("- Step s1 \"Read the code\" is to be done again.\n"), note);
        assertTrue(note.contains("- Cancelled step s4 \"Ship it\": do not do it.\n"), note);
        assertTrue(note.contains("- Added step s5 \"Use key [redacted]\", first.\n"), note);
        assertTrue(note.contains("- Moved step s3 \"Fix the parser\": after s1.\n"), note);
        assertTrue(
                note.contains("- [ ] s5: Use key [redacted]\n- [ ] s1: Read the code\n- [ ] s3: Fix the parser\n"
                        + "- [ ] s2: Write the test\n"),
                note);
        assertTrue(ObjectiveBrief.onlyPlanChanged(note));
        assertFalse(ObjectiveBrief.onlyPlanChanged(ObjectiveBrief.of(o, s -> s) + "\n\n" + note));
    }

    @Test
    void whatATurnCompletedKeepsItsFilesUntilItIsToBeDoneAgain() {
        Objective began = listed(made(), LIST);
        Objective ended = listed(
                began, "Read the code=completed", "Write the test=completed", "Fix the parser=in_progress", "Ship it");
        assertEquals(List.of("s2"), Plan.completed(began.plan(), ended.plan()), "s1 was done before the turn");
        assertEquals(List.of("s1", "s2"), Plan.completed(Plan.NONE, ended.plan()));
        PlanStep.Checkpoint tree = new PlanStep.Checkpoint("lead", 3, "abc");
        ObjectiveTransitions.Changed kept = assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                apply(ended, new ObjectiveCommand.KeepCheckpoint(tree, List.of("s2", "s3"))));
        assertEquals(tree, step(kept.objective(), "s2").checkpoint());
        assertNull(step(kept.objective(), "s3").checkpoint(), "not done: nothing to keep");
        assertEquals("s2=3", kept.events().getFirst().detail());
        assertEquals(2, kept.objective().plan().revision() + 1, "no revision");

        Objective later = listed(
                kept.objective(), "Read the code=completed", "Write a test=completed", "Fix the parser=completed");
        assertEquals(tree, step(later, "s2").checkpoint(), "kept as the plan goes on");
        assertNull(step(edit(later, PlanEdit.Kind.RETRY, "s2", ""), "s2").checkpoint(), "to be done again: no more");
    }

    private static Evidence onBase(FailBefore.Result result) {
        return new Evidence(
                "",
                Evidence.Source.OBSERVED,
                "",
                "Maven test",
                "/w",
                false,
                1,
                1,
                1,
                0,
                List.of(new Evidence.ClassResult("demo.ParserTest", 1, 1)),
                new WorkspaceRevision("head", "t1"),
                false,
                T0,
                T0 + 5,
                false,
                0,
                new FailBefore(result, "", "b0", "ParserTest"));
    }

    @Test
    void aRegressionTestThatFailsOnTheOldCodeIsExpectedToFailWhileTheChangeIsStillToBeMade() {
        Objective o = changed(made(), new ObjectiveCommand.SetCheck("c1", Criterion.Kind.TEST, "ParserTest"));
        o = changed(
                o,
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(
                                new PlanMatcher.Input("", "Write the test", PlanStep.Status.DONE, "", List.of(), "c1"),
                                tool("", "Fix the parser", "in_progress", 1))));
        assertEquals(Plan.StepState.CLAIMED, Plan.state(step(o, "s1"), o), "never seen to fail: only its word");
        Objective threw = changed(o, new ObjectiveCommand.RecordEvidence(onBase(FailBefore.Result.FAILS_ERROR)));
        assertEquals(Plan.StepState.CLAIMED, Plan.state(step(threw, "s1"), threw), "it threw: not shown to be the bug");

        Objective failed = changed(o, new ObjectiveCommand.RecordEvidence(onBase(FailBefore.Result.FAILS_ASSERTION)));
        assertEquals(Plan.StepState.EXPECTED_FAILURE, Plan.state(step(failed, "s1"), failed));
        assertEquals(0, Plan.doneCount(failed), "expected, yet not done");
        assertTrue(ObjectiveBrief.of(failed, s -> s).contains("its test fails as expected until the change is made"));

        Objective all =
                set(failed, tool("s1", "Write the test", "completed"), tool("s2", "Fix the parser", "completed"));
        all = changed(
                all,
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(
                                new PlanMatcher.Input(
                                        "s1", "Write the test", PlanStep.Status.DONE, "", List.of(), "c1"),
                                tool("s2", "Fix the parser", "completed", 1))));
        assertEquals(
                Plan.StepState.CLAIMED,
                Plan.state(step(all, "s1"), all),
                "the change is said to be made: a test that still fails is not expected to");
    }
}
