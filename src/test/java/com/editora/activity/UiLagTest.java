package com.editora.activity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UiLagTest {

    private static final long S = 1_000_000_000L;

    @Test
    void unknownBeforeTheFirstBeat() {
        UiLag lag = new UiLag();
        assertEquals(-1, lag.latestNanos());
        assertEquals(-1, lag.worstRecentNanos());
        assertEquals(-1, lag.longestNanos());
    }

    @Test
    void theWorstRecentForgetsOldStallsButTheLongestDoesNot() {
        UiLag lag = new UiLag();
        lag.report(900_000_000L, 0); // a 900 ms stall
        lag.report(2_000_000L, 5 * S);
        assertEquals(900_000_000L, lag.worstRecentNanos());
        lag.report(1_000_000L, 11 * S); // the stall is now more than ten seconds old
        assertEquals(2_000_000L, lag.worstRecentNanos());
        assertEquals(900_000_000L, lag.longestNanos());
        assertEquals(1_000_000L, lag.latestNanos());
    }
}
