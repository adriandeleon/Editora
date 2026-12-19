package com.editora.objective;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The objective as its agent is told it (docs/design/ade/gap-analysis.md §8). */
class ObjectiveBriefTest {

    @Test
    void theBriefNamesTheOutcomeAndEachCriterionWithItsMark() {
        Objective o = ObjectiveTransitions.create(
                        "o-1", "/p", "Retry payments", List.of("At most three tries", "Tests pass"), "chat-1", 1)
                .objective();
        o = ((ObjectiveTransitions.Changed)
                        ObjectiveTransitions.apply(o, new ObjectiveCommand.SetCriterion("c2", Criterion.Status.MET), 2))
                .objective();
        String brief = ObjectiveBrief.of(o, s -> s);
        assertTrue(brief.startsWith("## Objective (revision 1)"), brief);
        assertTrue(brief.contains("Outcome: Retry payments"), brief);
        assertTrue(brief.contains("- [ ] c1: At most three tries"), brief);
        assertTrue(brief.contains("- [x] c2: Tests pass"), brief);
        assertTrue(brief.contains("the developer marks them"), brief);
        assertFalse(brief.contains("Constraints"), brief);
    }

    @Test
    void theBriefGoesThroughTheRedaction() {
        Objective o = ObjectiveTransitions.create("o-1", "/p", "Use key sk-SECRET", List.of("sk-SECRET"), "c", 1)
                .objective();
        String brief = ObjectiveBrief.of(o, s -> s.replace("sk-SECRET", "[redacted]"));
        assertFalse(brief.contains("sk-SECRET"), brief);
    }

    @Test
    void theBriefSaysHowMuchTheAgentMayDoAlone() {
        for (ObjectivePolicy.Autonomy a : ObjectivePolicy.Autonomy.values()) {
            Objective o = ObjectiveTransitions.create(
                            "o-1", "/p", new ObjectiveSpec("Fix it", "", List.of(), new ObjectivePolicy(a)), "c", 1)
                    .objective();
            String brief = ObjectiveBrief.of(o, t -> t);
            assertTrue(brief.contains(ObjectiveBrief.autonomy(a)), a + ": " + brief);
        }
        Objective planOnly = ObjectiveTransitions.create(
                        "o-1",
                        "/p",
                        new ObjectiveSpec(
                                "Fix it", "", List.of(), new ObjectivePolicy(ObjectivePolicy.Autonomy.PLAN_ONLY)),
                        "c",
                        1)
                .objective();
        assertTrue(ObjectiveBrief.of(planOnly, t -> t).contains("do not edit files"));
    }

    @Test
    void anAutonomyThatGatesDecisionsNamesTheDecisionTool() {
        for (ObjectivePolicy.Autonomy a : ObjectivePolicy.Autonomy.values()) {
            Objective o = ObjectiveTransitions.create(
                            "o-1", "/p", new ObjectiveSpec("Fix it", "", List.of(), new ObjectivePolicy(a)), "c", 1)
                    .objective();
            boolean said = ObjectiveBrief.of(o, t -> t).contains("request_decision");
            assertEquals(a != ObjectivePolicy.Autonomy.AUTONOMOUS, said, a.toString());
        }
    }

    @Test
    void theBriefSaysWhichCriteriaOnlyObservedTestsMeet() {
        Objective o = ObjectiveTransitions.create("o-1", "/p", "Retry", List.of("Docs updated", "Parser works"), "c", 1)
                .objective();
        String manual = ObjectiveBrief.of(o, t -> t);
        assertFalse(manual.contains(ObjectiveBrief.TESTS), "no test criterion, no word of it: " + manual);
        o = ((ObjectiveTransitions.Changed) ObjectiveTransitions.apply(
                        o, new ObjectiveCommand.SetCheck("c2", Criterion.Kind.TEST, "ParserTest"), 2))
                .objective();
        String brief = ObjectiveBrief.of(o, t -> t);
        assertTrue(brief.contains("- [ ] c2: Parser works (checked by tests: ParserTest must pass)"), brief);
        assertTrue(brief.contains("- [ ] c1: Docs updated\n"), brief);
        assertTrue(brief.contains(ObjectiveBrief.TESTS), brief);
        assertTrue(brief.contains("reported, not observed"), brief);
    }

    @Test
    void theBriefListsThePlanByItsIdsAndSaysAStepWaitsForItsCheck() {
        Objective o = ObjectiveTransitions.create("o-1", "/p", "Retry payments", List.of("tests pass"), "chat-1", 1)
                .objective();
        String none = ObjectiveBrief.of(o, s -> s);
        assertFalse(none.contains("Plan ("), "no plan, no list");
        assertTrue(none.contains("objective_plan"), "the tool is named, hedged: " + none);
        o = ((ObjectiveTransitions.Changed) ObjectiveTransitions.apply(
                        o,
                        new ObjectiveCommand.UpdatePlan(
                                Plan.Source.TOOL,
                                List.of(
                                        new PlanMatcher.Input(
                                                "", "Read the code", PlanStep.Status.DONE, "", List.of(), ""),
                                        new PlanMatcher.Input(
                                                "", "Use key sk-SECRET", PlanStep.Status.DONE, "", List.of(1), "c1"),
                                        new PlanMatcher.Input(
                                                "", "Ship it", PlanStep.Status.IN_PROGRESS, "", List.of(2), ""))),
                        2))
                .objective();
        String brief = ObjectiveBrief.of(o, s -> s.replace("sk-SECRET", "[redacted]"));
        assertTrue(brief.contains("Plan (revision 1):"), brief);
        assertTrue(brief.contains("- [x] s1: Read the code\n"), brief);
        assertTrue(brief.contains("- [ ] s2: Use key [redacted] (after s1; done when c1 is met; not yet)"), brief);
        assertTrue(brief.contains("- [ ] s3: Ship it (in progress; after s2)"), brief);
    }

    /** C4: the agent reads what each other kind of check asks, and that its own run of it is only a report. */
    @Test
    void theBriefSaysHowTheOtherKindsAreChecked() {
        Objective o = ObjectiveTransitions.create("o-1", "/p", "Retry", List.of("Builds", "Quiet", "Jar"), "c", 1)
                .objective();
        for (ObjectiveCommand c : List.of(
                new ObjectiveCommand.SetCheck("c1", Criterion.Kind.BUILD, "package"),
                new ObjectiveCommand.SetCheck("c2", Criterion.Kind.DIAGNOSTICS, Criterion.NEW_ISSUES),
                new ObjectiveCommand.SetCheck("c3", Criterion.Kind.ARTIFACT, "target/a.jar"))) {
            o = ((ObjectiveTransitions.Changed) ObjectiveTransitions.apply(o, c, 2)).objective();
        }
        String brief = ObjectiveBrief.of(o, t -> t);
        assertTrue(brief.contains("c1: Builds (checked by a build: package must succeed)"), brief);
        assertTrue(brief.contains("no new problems in the changed files)"), brief);
        assertTrue(brief.contains("target/a.jar must exist, written since the objective began)"), brief);
        assertTrue(brief.contains(ObjectiveBrief.CHECKS), brief);
        assertFalse(brief.contains(ObjectiveBrief.TESTS), "no test criterion: " + brief);
    }
}
