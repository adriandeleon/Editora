package com.editora.objective;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An objective's plan (O6): revisions logged by ids, a change of scope told apart, a list never over a plan the tool
 * set, the tool's plan checked whole, and a step that names a check done only when that check is met.
 */
class ObjectivePlanTest {

    private static final long T0 = 1_000;

    private static Objective made() {
        return ObjectiveTransitions.create(
                        "o-1", "/p", "Retry payments", List.of("tests pass", "docs updated"), "chat-1", T0)
                .objective();
    }

    private static ObjectiveTransitions.Result apply(Objective o, ObjectiveCommand c) {
        return ObjectiveTransitions.apply(o, c, T0 + 1);
    }

    private static ObjectiveTransitions.Changed changed(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, apply(o, c));
    }

    private static ObjectiveCommand.UpdatePlan listed(String... entries) {
        List<PlanMatcher.Input> steps = java.util.Arrays.stream(entries)
                .map(e -> {
                    String[] kv = e.split("=", 2);
                    return PlanMatcher.Input.listed(kv[0], kv.length == 2 ? kv[1] : "pending", "");
                })
                .toList();
        return new ObjectiveCommand.UpdatePlan(Plan.Source.AGENT_LIST, steps);
    }

    private static PlanMatcher.Input tool(String text, String status, List<Integer> after, String criterion) {
        return new PlanMatcher.Input("", text, PlanStep.Status.parse(status), "", after, criterion);
    }

    private static List<String> details(ObjectiveTransitions.Changed c) {
        return c.events().stream().map(e -> e.kind() + " " + e.detail()).toList();
    }

    @Test
    void theFirstListIsRevisionOneAndAStatusAloneRevisesNothing() {
        ObjectiveTransitions.Changed first = changed(made(), listed("Read the code=completed", "Fix it", "Test it"));
        Plan plan = first.objective().plan();
        assertEquals(1, plan.revision());
        assertEquals(Plan.Source.AGENT_LIST, plan.source());
        assertEquals(List.of("PLAN r1 +3 -0 ~0", "STEP s1=DONE"), details(first), "a pending new step is no news");

        ObjectiveTransitions.Changed moved =
                changed(first.objective(), listed("Read the code=completed", "Fix it=in_progress", "Test it"));
        assertEquals(1, moved.objective().plan().revision(), "the same steps: no revision");
        assertEquals(List.of("STEP s2=IN_PROGRESS"), details(moved));
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                apply(moved.objective(), listed("Read the code=completed", "Fix it=in_progress", "Test it")));
        assertInstanceOf(ObjectiveTransitions.Unchanged.class, apply(moved.objective(), listed()), "emptied: nothing");
    }

    @Test
    void aRewordingIsARevisionButNotAChangeOfScopeAndTheLogHoldsNoStepText() {
        Objective o = changed(made(), listed("Add a retry to the payment client", "Write the docs"))
                .objective();
        ObjectiveTransitions.Changed reworded =
                changed(o, listed("Add retries to the payment client", "Write the docs"));
        assertEquals(2, reworded.objective().plan().revision());
        assertEquals(List.of("PLAN r2 +0 -0 ~1"), details(reworded));
        assertFalse(reworded.objective().plan().change().material());
        for (ObjectiveEvent e : reworded.events()) {
            assertFalse(e.detail().contains("payment"), "ids in the log, words in the index: " + e);
        }
    }

    @Test
    void droppingAStepNotDoneOrGrowingByMoreThanHalfChangesTheScope() {
        Objective o = changed(made(), listed("Read the code=completed", "Fix the parser", "Fix the lexer"))
                .objective();
        ObjectiveTransitions.Changed cut = changed(o, listed("Read the code=completed", "Fix the parser"));
        assertEquals(List.of("PLAN r2 +0 -1 ~0 scope"), details(cut), "an unfinished step dropped");

        Objective done = changed(o, listed("Read the code=completed", "Fix the parser=completed", "Fix the lexer"))
                .objective();
        ObjectiveTransitions.Changed doneDropped = changed(done, listed("Fix the parser=completed", "Fix the lexer"));
        assertFalse(doneDropped.objective().plan().change().material(), "a finished step dropped is no change");

        ObjectiveTransitions.Changed grew = changed(
                o,
                listed("Read the code=completed", "Fix the parser", "Fix the lexer", "Port the CLI", "Port the GUI"));
        assertTrue(grew.objective().plan().change().material(), "two open steps became four");
        ObjectiveTransitions.Changed one =
                changed(o, listed("Read the code=completed", "Fix the parser", "Fix the lexer", "Port the CLI"));
        assertFalse(one.objective().plan().change().material(), "one more is not a change of scope");

        Objective allDone = changed(
                        o, listed("Read the code=completed", "Fix the parser=completed", "Fix the lexer=completed"))
                .objective();
        ObjectiveTransitions.Changed nextPart = changed(
                allDone,
                listed(
                        "Read the code=completed",
                        "Fix the parser=completed",
                        "Fix the lexer=completed",
                        "Port the CLI",
                        "Port the GUI",
                        "Port the docs"));
        assertFalse(nextPart.objective().plan().change().material(), "the next part, once all is done");
    }

    @Test
    void aPlanTheToolSetIsNeverReplacedByTheAgentsListAndKeepsItsDependencies() {
        Objective o = changed(made(), listed("Read the code")).objective();
        ObjectiveTransitions.Changed set = changed(
                o,
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(
                                tool("Read the code", "completed", List.of(), ""),
                                tool("Fix the parser", "pending", List.of(1), "c1"))));
        Plan plan = set.objective().plan();
        assertEquals(2, plan.revision(), "set by the tool: a revision, though s1 is the same");
        assertEquals(Plan.Source.TOOL, plan.source());
        assertEquals(List.of("s1"), plan.step("s2").orElseThrow().dependsOn());
        assertEquals("c1", plan.step("s2").orElseThrow().criterion());
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                apply(set.objective(), listed("Something else entirely")),
                "the agent keeps it through the tool");
    }

    @Test
    void theToolsPlanIsCheckedWholeAndRefusedWithItsReason() {
        Objective o = made();
        record Case(String reason, List<PlanMatcher.Input> steps) {}
        List<PlanMatcher.Input> many = java.util.stream.IntStream.rangeClosed(1, Plan.MAX_LIVE + 1)
                .mapToObj(i -> tool("Step " + i, "pending", List.of(), ""))
                .toList();
        for (Case c : List.of(
                new Case("emptyPlan", List.of()),
                new Case("tooManySteps", many),
                new Case("blankStep", List.of(tool(" ", "pending", List.of(), ""))),
                new Case("unknownCriterion", List.of(tool("Fix it", "pending", List.of(), "c9"))),
                new Case("badDependency", List.of(tool("Fix it", "pending", List.of(1), ""))),
                new Case("badDependency", List.of(tool("Fix it", "pending", List.of(2), ""))),
                new Case(
                        "planCycle",
                        List.of(tool("a", "pending", List.of(2), ""), tool("b", "pending", List.of(1), ""))))) {
            assertEquals(
                    c.reason(),
                    assertInstanceOf(
                                    ObjectiveTransitions.Refused.class,
                                    apply(o, new ObjectiveCommand.UpdatePlan(Plan.Source.TOOL, c.steps())))
                            .reason());
        }
        Objective cut = changed(o, new ObjectiveCommand.UpdatePlan(Plan.Source.AGENT_LIST, many))
                .objective();
        assertEquals(Plan.MAX_LIVE, cut.plan().live().size(), "an agent's list longer is cut, not refused");
    }

    @Test
    void aStepThatNamesACriterionIsDoneOnlyWhenTheCriterionIsMet() {
        Objective o = changed(made(), new ObjectiveCommand.SetCheck("c1", Criterion.Kind.TEST, ""))
                .objective();
        o = changed(
                        o,
                        new ObjectiveCommand.UpdatePlan(
                                Plan.Source.TOOL,
                                List.of(
                                        tool("Read the code", "completed", List.of(), ""),
                                        tool("Fix the parser", "completed", List.of(1), "c1"))))
                .objective();
        PlanStep fix = o.plan().step("s2").orElseThrow();
        assertFalse(Plan.verified(fix, o), "its agent says done; c1 is not met");
        assertTrue(Plan.claimed(fix, o));
        assertEquals(1, Plan.doneCount(o));
        assertTrue(Plan.verified(o.plan().step("s1").orElseThrow(), o), "no check named: its word is enough");

        o = changed(o, new ObjectiveCommand.RecordEvidence(ObjectiveEvidenceTest.observed("/w", "t1", 0, true)))
                .objective();
        assertEquals(Criterion.Status.MET, o.criterion("c1").orElseThrow().status());
        assertTrue(Plan.verified(o.plan().step("s2").orElseThrow(), o), "met by a run Editora observed");
        assertEquals(2, Plan.doneCount(o));
    }

    @Test
    void aStepCheckedByACriterionRevisedAwayChecksNothingNow() {
        Objective o = changed(
                        made(),
                        new ObjectiveCommand.UpdatePlan(
                                Plan.Source.TOOL, List.of(tool("Write the docs", "completed", List.of(), "c2"))))
                .objective();
        assertTrue(Plan.claimed(o.plan().step("s1").orElseThrow(), o));
        Objective revised = changed(
                        o,
                        new ObjectiveCommand.Revise(
                                new ObjectiveSpec("Retry payments", "", List.of("tests pass"), o.policy())))
                .objective();
        assertEquals("", revised.plan().step("s1").orElseThrow().criterion());
        assertTrue(Plan.verified(revised.plan().step("s1").orElseThrow(), revised));
    }
}
