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
}
