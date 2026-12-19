package com.editora.objective;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How a plan sent afresh keeps its steps' ids (O6): by text, by likeness and place, by the id it says. */
class PlanMatcherTest {

    private static PlanMatcher.Input step(String text) {
        return PlanMatcher.Input.listed(text, "pending", "");
    }

    private static PlanMatcher.Input step(String text, String status) {
        return PlanMatcher.Input.listed(text, status, "");
    }

    /** {@code current} with {@code inputs} sent at {@code now}, as a plan of its own. */
    private static Plan send(Plan current, long now, PlanMatcher.Input... inputs) {
        PlanMatcher.Matched m = PlanMatcher.match(current, List.of(inputs), now);
        return new Plan(current.revision() + 1, Plan.Source.AGENT_LIST, m.steps(), m.next(), null);
    }

    private static List<String> ids(Plan plan) {
        return plan.live().stream().map(PlanStep::id).toList();
    }

    /** C7: what a step is for and why, as given; left out, as they were, through the agent's list and a rewording. */
    @Test
    void aStepKeepsItsIntentAndItsReasonUntilOthersAreGiven() {
        Plan p = send(
                Plan.NONE,
                1,
                new PlanMatcher.Input(
                        "", "Fix it", PlanStep.Status.PENDING, "", List.of(), "", "", "Retry  policy", "It\nfails"));
        PlanStep first = p.live().getFirst();
        assertEquals("Retry policy", first.intent(), "on one line");
        assertEquals("It fails", first.why());
        p = send(p, 2, step("Fix it", "completed"));
        assertEquals("Retry policy", p.live().getFirst().intent());
        assertEquals("It fails", p.live().getFirst().why());
        p = send(
                p,
                3,
                new PlanMatcher.Input("s1", "Fix it", PlanStep.Status.DONE, "", List.of(), "", null, "Parser", null));
        assertEquals("Parser", p.live().getFirst().intent());
        assertEquals("It fails", p.live().getFirst().why());
    }

    @Test
    void theFirstPlansStepsAreNumberedInOrder() {
        Plan p = send(Plan.NONE, 1, step("Read the code"), step("Fix the parser"), step("Add a test"));
        assertEquals(List.of("s1", "s2", "s3"), ids(p));
        assertEquals(3, p.next());
    }

    @Test
    void aStepKeepsItsIdWhenSentAgainReorderedOrWithItsCaseAndFullStopChanged() {
        Plan p = send(Plan.NONE, 1, step("Read the code"), step("Fix the parser"), step("Add a test"));
        Plan again = send(p, 2, step("add a test."), step("Read the code"), step("FIX THE PARSER"));
        assertEquals(List.of("s3", "s1", "s2"), ids(again));
        assertEquals("add a test.", again.step("s3").orElseThrow().text(), "the words as sent now");
    }

    @Test
    void theSameTextWinsOverALikeStepAtTheSamePlace() {
        Plan p = send(Plan.NONE, 1, step("Run it"), step("Run its"));
        Plan swapped = send(p, 2, step("Run its"), step("Run it"));
        assertEquals(List.of("s2", "s1"), ids(swapped), "each by its own text, not by its place");
    }

    @Test
    void aRewordedStepKeepsItsIdAndAnotherAtItsPlaceDoesNot() {
        Plan p = send(Plan.NONE, 1, step("Add a retry to the payment client"), step("Write the docs"));
        Plan reworded = send(p, 2, step("Add retries to the payment client"), step("Write the docs"));
        assertEquals(List.of("s1", "s2"), ids(reworded));
        PlanMatcher.Matched other =
                PlanMatcher.match(reworded, List.of(step("Fix the flaky build on Windows"), step("Write the docs")), 3);
        assertEquals("s3", other.steps().getFirst().id(), "the same place, nothing alike: a new step");
        assertEquals(1, other.added());
        assertEquals(1, other.dropped());
        assertEquals(0, other.reworded());
    }

    @Test
    void theSamePlaceTipsALikenessJustShortOfTheLine() {
        // Alike enough only with the place's weight: kept at the same place, new at another.
        String was = "Fix the parser";
        String now = "Fix the lexer";
        double alike = PlanMatcher.dice(PlanMatcher.pairs(was), PlanMatcher.pairs(now));
        assertTrue(
                alike < PlanMatcher.SAME_STEP && alike + PlanMatcher.SAME_PLACE >= PlanMatcher.SAME_STEP,
                "the example sits where the place decides: " + alike);
        Plan p = send(Plan.NONE, 1, step(was), step("Ship it"));
        assertEquals(
                "s1",
                PlanMatcher.match(p, List.of(step(now), step("Ship it")), 2)
                        .steps()
                        .getFirst()
                        .id());
        assertEquals(
                "s3",
                PlanMatcher.match(p, List.of(step("Ship it"), step(now)), 2)
                        .steps()
                        .get(1)
                        .id());
    }

    @Test
    void aDroppedStepKeepsItsIdWhichIsNeverGivenAgainAndComesBackWithIt() {
        Plan p = send(Plan.NONE, 1, step("Read the code"), step("Fix the parser"));
        PlanMatcher.Matched cut = PlanMatcher.match(p, List.of(step("Fix the parser"), step("Ship it")), 2);
        assertEquals(1, cut.dropped());
        Plan without = new Plan(2, Plan.Source.AGENT_LIST, cut.steps(), cut.next(), null);
        assertEquals(List.of("s2", "s3"), ids(without));
        assertTrue(without.step("s1").orElseThrow().dropped(), "kept, dropped");
        Plan back = send(without, 3, step("Read the code"), step("Fix the parser"), step("Ship it"));
        assertEquals(List.of("s1", "s2", "s3"), ids(back), "back with the id it had");
        Plan more = send(back, 4, step("Read the code"), step("Fix the parser"), step("Ship it"), step("Tag it"));
        assertEquals("s4", ids(more).getLast(), "never s1 or s2 again");
    }

    @Test
    void theIdAStepSaysItHasWinsOverItsTextAndAnUnknownOneIsIgnored() {
        Plan p = send(Plan.NONE, 1, step("Read the code"), step("Fix the parser"));
        PlanMatcher.Matched m = PlanMatcher.match(
                p,
                List.of(
                        new PlanMatcher.Input("s2", "Something else entirely", PlanStep.Status.DONE, "", null, null),
                        new PlanMatcher.Input("s9", "Read the code", PlanStep.Status.PENDING, "", null, null)),
                2);
        assertEquals("s2", m.steps().get(0).id());
        assertEquals("s1", m.steps().get(1).id(), "s9 is not a step: matched by its text");
        assertEquals(1, m.reworded());
    }

    @Test
    void dependenciesByPlaceBecomeIdsAndAListWithNoneKeepsThoseItHad() {
        PlanMatcher.Matched set = PlanMatcher.match(
                Plan.NONE,
                List.of(
                        new PlanMatcher.Input("", "Read the code", PlanStep.Status.PENDING, "", List.of(), ""),
                        new PlanMatcher.Input("", "Fix the parser", PlanStep.Status.PENDING, "", List.of(1), ""),
                        new PlanMatcher.Input("", "Ship it", PlanStep.Status.PENDING, "", List.of(1, 2, 3, 9), "")),
                1);
        assertEquals(List.of("s1"), set.steps().get(1).dependsOn());
        assertEquals(List.of("s1", "s2"), set.steps().get(2).dependsOn(), "itself and no step are not kept");
        Plan p = new Plan(1, Plan.Source.TOOL, set.steps(), set.next(), null);
        Plan listed = send(p, 2, step("Fix the parser", "in_progress"), step("Ship it"));
        assertEquals(List.of(), listed.step("s2").orElseThrow().dependsOn(), "s1 is dropped: nothing to wait for");
        assertEquals(List.of("s2"), listed.step("s3").orElseThrow().dependsOn(), "kept, less the dropped one");
    }

    @Test
    void theDroppedOnesGoOldestFirstPastTheCap() {
        Plan p = Plan.NONE;
        java.util.Random random = new java.util.Random(6);
        for (int round = 0; round < 8; round++) {
            List<PlanMatcher.Input> list = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                StringBuilder text = new StringBuilder(); // texts nothing alike: every round's steps are new
                for (int c = 0; c < 16; c++) {
                    text.append((char) ('a' + random.nextInt(26)));
                }
                list.add(step(text.toString()));
            }
            p = send(p, round, list.toArray(PlanMatcher.Input[]::new));
        }
        assertEquals(Plan.MAX_KEPT, p.steps().size());
        assertEquals(10, p.live().size());
        assertEquals(80, p.next(), "every id given once");
        assertFalse(p.step("s1").isPresent(), "the oldest dropped went first");
        assertTrue(p.step("s80").isPresent());
    }

    @Test
    void aCircleOfDependenciesIsSeen() {
        PlanMatcher.Input a = new PlanMatcher.Input("", "a", PlanStep.Status.PENDING, "", List.of(3), "");
        PlanMatcher.Input b = new PlanMatcher.Input("", "b", PlanStep.Status.PENDING, "", List.of(1), "");
        PlanMatcher.Input c = new PlanMatcher.Input("", "c", PlanStep.Status.PENDING, "", List.of(2), "");
        PlanMatcher.Input free = new PlanMatcher.Input("", "c", PlanStep.Status.PENDING, "", List.of(1, 2), "");
        assertTrue(PlanMatcher.circular(List.of(a, b, c)));
        assertFalse(PlanMatcher.circular(
                List.of(new PlanMatcher.Input("", "a", PlanStep.Status.PENDING, "", List.of(), ""), b, free)));
    }
}
