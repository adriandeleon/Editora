package com.editora.objective;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An objective's metrics and the store's baseline (C14), read from its event log and budget. */
class ObjectiveMetricsTest {

    private static final String LEAD = "chat-1";

    private Objective o;
    private final List<ObjectiveEvent> log = new ArrayList<>();
    private long now = 10_000;

    private void start(boolean draft) {
        ObjectiveSpec spec = ObjectiveSpec.of("Fix it", List.of("It works", "It is tested"));
        ObjectiveTransitions.Changed made = draft
                ? ObjectiveTransitions.createDraft("o-1", "/p", spec, now)
                : ObjectiveTransitions.create("o-1", "/p", spec, LEAD, now);
        o = made.objective();
        log.addAll(made.events());
    }

    private void send(ObjectiveCommand c, long after) {
        now += after;
        if (ObjectiveTransitions.apply(o, c, now) instanceof ObjectiveTransitions.Changed ch) {
            o = ch.objective();
            log.addAll(ch.events());
        }
    }

    private ObjectiveMetrics metrics() {
        return ObjectiveMetrics.of(o, log, now);
    }

    @Test
    void anObjectiveJustMadeHasMeasuredNothing() {
        start(false);
        ObjectiveMetrics m = metrics();
        assertEquals(0, m.interruptions());
        assertFalse(m.reviewed());
        assertEquals(-1, m.reviewMs());
        assertEquals(0, m.judged());
    }

    @Test
    void promptsAndDecisionsAreCountedApartAndAddUpToInterruptions() {
        start(false);
        send(new ObjectiveCommand.RunWorking(), 1_000);
        send(new ObjectiveCommand.RunWaiting(), 1_000); // a permission or a question
        send(new ObjectiveCommand.RunWorking(), 1_000);
        send(new ObjectiveCommand.RunWaiting(), 1_000);
        send(new ObjectiveCommand.RunWorking(), 1_000);
        send(
                new ObjectiveCommand.RequestDecision(new Decision.Ask(LEAD, "Which store?", "", List.of(), -1, "")),
                1_000);
        ObjectiveMetrics m = metrics();
        assertEquals(2, m.prompts());
        assertEquals(1, m.decisions());
        assertEquals(3, m.interruptions());
    }

    @Test
    void timeToFirstReviewAndTimeInReviewAddEveryVisitUp() {
        start(false);
        send(new ObjectiveCommand.RunWorking(), 1_000);
        send(new ObjectiveCommand.RunDone(), 60_000); // ready for review 61 s after it was made
        send(new ObjectiveCommand.RunWorking(), 30_000); // revised: 30 s in review
        send(new ObjectiveCommand.RunDone(), 5_000);
        now += 20_000; // still in review: 20 s more, until now
        ObjectiveMetrics m = metrics();
        assertTrue(m.reviewed());
        assertEquals(61_000, m.firstReviewMs());
        assertEquals(50_000, m.reviewMs());
    }

    @Test
    void aDraftsTimeToReviewCountsFromItsStartNotItsMaking() {
        start(true);
        send(new ObjectiveCommand.Start(LEAD), 3_600_000); // left a draft for an hour
        send(new ObjectiveCommand.RunWorking(), 1_000);
        send(new ObjectiveCommand.RunDone(), 9_000);
        assertEquals(10_000, metrics().firstReviewMs());
    }

    @Test
    void revisionsAskedAndCriteriaMetTheFirstTime() {
        start(false);
        send(new ObjectiveCommand.RunWorking(), 1_000);
        send(new ObjectiveCommand.RunDone(), 1_000);
        send(new ObjectiveCommand.MarkGroup("step:s1", GroupReview.Status.REVISION, "smaller", Map.of()), 1_000);
        send(new ObjectiveCommand.MarkGroup("step:s2", GroupReview.Status.ACCEPTED, "", Map.of()), 1_000);
        String c1 = o.criteria().get(0).id();
        String c2 = o.criteria().get(1).id();
        send(new ObjectiveCommand.SetCriterion(c1, Criterion.Status.STALE), 1_000); // stale is no judgement
        send(new ObjectiveCommand.SetCriterion(c1, Criterion.Status.MET), 1_000);
        send(new ObjectiveCommand.SetCriterion(c2, Criterion.Status.NOT_MET), 1_000);
        send(new ObjectiveCommand.SetCriterion(c2, Criterion.Status.MET), 1_000); // met, but not the first time
        ObjectiveMetrics m = metrics();
        assertEquals(1, m.revisions());
        assertEquals(2, m.judged());
        assertEquals(1, m.metFirstTime());
    }

    @Test
    void whatItSpentIsItsBudgetsEvenWithNoLimit() {
        start(false);
        send(new ObjectiveCommand.RunWorking(), 1_000);
        send(new ObjectiveCommand.Spend(LEAD, 3, 120_000, 0.42), 1_000);
        ObjectiveMetrics m = metrics();
        assertEquals(3, m.turns());
        assertEquals(120_000, m.workedMs());
        assertEquals(0.42, m.cost(), 1e-9);
    }

    @Test
    void theBaselineIsEachMetricsMedianOverTheEndedOnes() {
        ObjectiveMetrics a = new ObjectiveMetrics(1, 0, 60_000, 10_000, 0, 2, 2, 4, 100_000, 0.10);
        ObjectiveMetrics b = new ObjectiveMetrics(2, 2, 120_000, 20_000, 1, 2, 1, 6, 200_000, 0.30);
        ObjectiveMetrics c = new ObjectiveMetrics(9, 9, -1, -1, 5, 0, 0, 50, 9_000_000, 9.00); // never reviewed
        ObjectiveMetrics.Baseline base = ObjectiveMetrics.Baseline.of(List.of(a, b, c));
        assertEquals(3, base.objectives());
        assertEquals(4, base.interruptions()); // 1, 4, 18: the middle one
        assertEquals(90_000, base.firstReviewMs()); // only the two reviewed: their mean
        assertEquals(15_000, base.reviewMs());
        assertEquals(1, base.revisions());
        assertEquals(4, base.judged()); // over all of them
        assertEquals(3, base.metFirstTime());
        assertEquals(6, base.turns());
        assertEquals(0.30, base.cost(), 1e-9);
    }

    @Test
    void noEndedObjectiveIsNoBaseline() {
        assertEquals(ObjectiveMetrics.Baseline.NONE, ObjectiveMetrics.Baseline.of(List.of()));
        ObjectiveMetrics never = new ObjectiveMetrics(0, 0, -1, -1, 0, 0, 0, 0, 0, 0);
        ObjectiveMetrics.Baseline one = ObjectiveMetrics.Baseline.of(List.of(never));
        assertEquals(-1, one.firstReviewMs());
        assertEquals(0, one.judged());
    }
}
