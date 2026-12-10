package com.editora.ui;

import java.util.Arrays;

/**
 * The last {@link #SIZE} known values of one Activity figure, oldest first: what a card's sparkline draws. An unknown
 * value (below zero: the first CPU sample, a reader that failed) is left out rather than drawn as a dip to zero.
 * Pure, FX thread only.
 */
final class ActivityHistory {

    /** Two minutes at one sample every {@link ActivityCoordinator#SAMPLE_MILLIS}. */
    static final int SIZE = 60;

    private final double[] ring = new double[SIZE];
    private int count;
    private int next;

    /** Adds {@code value}, dropping the oldest once full; a value below zero is unknown and is not added. */
    void add(double value) {
        if (value < 0 || Double.isNaN(value)) {
            return;
        }
        ring[next] = value;
        next = (next + 1) % SIZE;
        count = Math.min(SIZE, count + 1);
    }

    /** The kept values, oldest first. */
    double[] values() {
        double[] out = new double[count];
        int start = (next - count + SIZE) % SIZE;
        for (int i = 0; i < count; i++) {
            out[i] = ring[(start + i) % SIZE];
        }
        return out;
    }

    /** The largest kept value; 0 when there is none. */
    double max() {
        return Arrays.stream(values()).max().orElse(0);
    }
}
