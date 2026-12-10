package com.editora.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ActivityHistoryTest {

    @Test
    void keepsTheValuesOldestFirstAndLeavesUnknownOnesOut() {
        ActivityHistory h = new ActivityHistory();
        assertArrayEquals(new double[0], h.values());
        assertEquals(0, h.max());

        h.add(-1); // the first CPU sample has nothing to compare with
        h.add(3);
        h.add(Double.NaN);
        h.add(5);
        h.add(4);

        assertArrayEquals(new double[] {3, 5, 4}, h.values());
        assertEquals(5, h.max());
    }

    @Test
    void keepsOnlyTheLastTwoMinutes() {
        ActivityHistory h = new ActivityHistory();
        for (int i = 0; i < ActivityHistory.SIZE + 7; i++) {
            h.add(i);
        }
        double[] values = h.values();
        assertEquals(ActivityHistory.SIZE, values.length);
        assertEquals(7, values[0], "the oldest seven were dropped");
        assertEquals(ActivityHistory.SIZE + 6, values[values.length - 1], "the newest is last");
    }
}
