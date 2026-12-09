package com.editora.activity;

import java.util.ArrayDeque;

/**
 * How late the JavaFX thread answers: a heartbeat posts a task every so often and reports how long after its
 * post it ran. JavaFX's own pulse logger is not public API, so this is the honest measure of "is the UI
 * thread free". Keeps the last {@link #WINDOW_NANOS} of reports. Any thread may report or read.
 */
public final class UiLag {

    /** The "worst recently" window. */
    static final long WINDOW_NANOS = 10_000_000_000L;

    private record Beat(long atNanos, long lagNanos) {}

    private final ArrayDeque<Beat> recent = new ArrayDeque<>();
    private long latest = -1;
    private long longest = -1;

    /** A heartbeat ran {@code lagNanos} after it was posted, at {@code nowNanos}. */
    public synchronized void report(long lagNanos, long nowNanos) {
        long lag = Math.max(0, lagNanos);
        latest = lag;
        longest = Math.max(longest, lag);
        recent.addLast(new Beat(nowNanos, lag));
        while (!recent.isEmpty() && nowNanos - recent.getFirst().atNanos() > WINDOW_NANOS) {
            recent.removeFirst();
        }
    }

    /** The last heartbeat's lag; -1 before the first. */
    public synchronized long latestNanos() {
        return latest;
    }

    /** The worst lag in the last ten seconds; -1 before the first heartbeat. */
    public synchronized long worstRecentNanos() {
        long worst = -1;
        for (Beat b : recent) {
            worst = Math.max(worst, b.lagNanos());
        }
        return worst;
    }

    /** The longest stall since measuring began; -1 before the first heartbeat. */
    public synchronized long longestNanos() {
        return longest;
    }
}
