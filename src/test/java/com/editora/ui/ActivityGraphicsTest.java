package com.editora.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The Activity cards' levels and the arithmetic behind the sparklines and bars; pure, no toolkit. */
class ActivityGraphicsTest {

    private static final long MS = 1_000_000L;

    @Test
    void theUiThreadWarnsAtAStutterAndIsAProblemAtAFreeze() {
        assertEquals(ActivityGraphics.Level.OK, ActivityGraphics.uiDelayLevel(-1)); // not measured yet
        assertEquals(ActivityGraphics.Level.OK, ActivityGraphics.uiDelayLevel(99 * MS));
        assertEquals(ActivityGraphics.Level.WARN, ActivityGraphics.uiDelayLevel(100 * MS));
        assertEquals(ActivityGraphics.Level.WARN, ActivityGraphics.uiDelayLevel(499 * MS));
        assertEquals(ActivityGraphics.Level.PROBLEM, ActivityGraphics.uiDelayLevel(500 * MS));
    }

    @Test
    void theHeapWarnsNearItsLimitAndNeverWithoutOne() {
        assertEquals(ActivityGraphics.Level.OK, ActivityGraphics.heapLevel(84, 100));
        assertEquals(ActivityGraphics.Level.WARN, ActivityGraphics.heapLevel(85, 100));
        assertEquals(ActivityGraphics.Level.PROBLEM, ActivityGraphics.heapLevel(95, 100));
        assertEquals(ActivityGraphics.Level.OK, ActivityGraphics.heapLevel(95, -1), "no limit known");
        assertEquals(ActivityGraphics.Level.OK, ActivityGraphics.heapLevel(-1, 100), "no use known");
    }

    @Test
    void garbageCollectionWarnsAtASecondAMinute() {
        assertEquals(ActivityGraphics.Level.OK, ActivityGraphics.gcLevel(999));
        assertEquals(ActivityGraphics.Level.WARN, ActivityGraphics.gcLevel(1000));
        assertEquals(ActivityGraphics.Level.PROBLEM, ActivityGraphics.gcLevel(5000));
    }

    @Test
    void aShareStaysBetweenZeroAndOneAndAnUnknownIsEmpty() {
        assertEquals(0.5, ActivityGraphics.share(50, 100));
        assertEquals(1, ActivityGraphics.share(250, 100), "two cores' worth fills the bar, no more");
        assertEquals(0, ActivityGraphics.share(-1, 100), "unknown");
        assertEquals(0, ActivityGraphics.share(5, 0));
        assertEquals(0, ActivityGraphics.share(Double.NaN, 100));
    }

    @Test
    void aRateIsDrawnFromZeroAndAQuietOneStaysLow() {
        // CPU at 2 % with a 10 % floor: the top of the box is 10 %, so the line sits at a fifth of it.
        assertArrayEquals(new double[] {0, 10}, ActivityGraphics.range(new double[] {1, 2}, 10, false));
        assertArrayEquals(new double[] {0, 80}, ActivityGraphics.range(new double[] {20, 80}, 10, false));
        assertArrayEquals(new double[] {0, 10}, ActivityGraphics.range(new double[0], 10, false));
    }

    @Test
    void aLevelIsDrawnOverItsOwnRangeSoAClimbShows() {
        // 600 MB → 700 MB is drawn across most of the box, not as a flat line near the top of 0..700.
        double[] range = ActivityGraphics.range(new double[] {600, 650, 700}, 64, true);
        assertEquals(575, range[0]);
        assertEquals(725, range[1]);
        // A flat level is at least the floor tall, never zero (no division by zero), and never below zero.
        double[] flat = ActivityGraphics.range(new double[] {10, 10}, 64, true);
        assertEquals(0, flat[0]);
        assertEquals(96, flat[1]);
    }

    @Test
    void barScalesGrowInStepsSoSmallChangesDoNotShrinkEveryBar() {
        assertEquals(100, ActivityPane.stepScale(0, 100));
        assertEquals(100, ActivityPane.stepScale(100, 100));
        assertEquals(200, ActivityPane.stepScale(101, 100));
        assertEquals(400, ActivityPane.stepScale(250, 100));
        assertEquals(800, ActivityPane.stepScale(-1, 800), "nothing known: the smallest scale");
    }
}
