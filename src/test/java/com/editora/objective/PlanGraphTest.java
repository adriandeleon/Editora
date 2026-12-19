package com.editora.objective;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A plan's steps as rows of a graph (C5): each under the last it waits for, every arrow down. */
class PlanGraphTest {

    /** {@code s2:s1,s3} is step s2 waiting for s1 and s3. */
    private static Plan plan(String... steps) {
        List<PlanStep> out = new ArrayList<>();
        for (String s : steps) {
            String[] parts = s.split(":", 2);
            out.add(new PlanStep(
                    parts[0],
                    "does " + parts[0],
                    PlanStep.Status.PENDING,
                    "",
                    parts.length == 1 ? List.of() : List.of(parts[1].split(",")),
                    "",
                    false,
                    0));
        }
        return new Plan(1, Plan.Source.TOOL, out, out.size(), null);
    }

    @Test
    void theBlueprintsPlanForksAndJoins() {
        PlanGraph g = PlanGraph.of(plan("s1", "s2:s1", "s3:s2", "s4:s3", "s5:s3", "s6:s4,s5"));
        assertEquals(
                List.of(List.of("s1"), List.of("s2"), List.of("s3"), List.of("s4", "s5"), List.of("s6")), g.rows());
        assertEquals(6, g.edges().size());
        assertTrue(g.edges().contains(new PlanGraph.Edge("s5", "s6")));
    }

    @Test
    void aStepGoesUnderTheLastItWaitsForAndNearThoseAboveIt() {
        PlanGraph g = PlanGraph.of(plan("s1", "s2", "s3:s2", "s4:s1", "s5:s1,s3"));
        assertEquals(
                List.of(List.of("s1", "s2"), List.of("s4", "s3"), List.of("s5")),
                g.rows(),
                "s4 under s1 and s3 under s2: no arrows cross");
    }

    @Test
    void aListIsNoGraphAndACircleReadFromDiskIsCutNotFollowedForEver() {
        assertFalse(PlanGraph.worthwhile(plan("s1", "s2")));
        assertTrue(PlanGraph.worthwhile(plan("s1", "s2:s1")));
        PlanGraph g = PlanGraph.of(plan("s1:s3", "s2:s1", "s3:s2"));
        assertEquals(
                List.of("s1", "s2", "s3"),
                g.rows().stream().flatMap(List::stream).sorted().toList());
        for (PlanGraph.Edge e : g.edges()) {
            assertTrue(row(g, e.from()) < row(g, e.to()), "down: " + e);
        }
    }

    private static int row(PlanGraph g, String id) {
        for (int i = 0; i < g.rows().size(); i++) {
            if (g.rows().get(i).contains(id)) {
                return i;
            }
        }
        return -1;
    }
}
