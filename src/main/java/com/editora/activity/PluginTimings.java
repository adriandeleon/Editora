package com.editora.activity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

import org.jspecify.annotations.Nullable;

/**
 * How long each plugin's code takes, measured where Editora calls into it (commands, menu items, start, the
 * decorators). Plugins share Editora's heap, so time is what can be told apart per plugin; memory cannot.
 *
 * <p>Costs nothing while no Activity tab is open: {@link #start()} is one volatile read and returns 0, and
 * {@link #end} returns at once for a 0. A failure is counted whether or not anyone watches: it is rare, and
 * the count is useful from the start.
 */
public final class PluginTimings {

    /** One plugin's totals. */
    public record Stats(String pluginId, String name, long calls, long totalNanos, long slowestNanos, long failures) {}

    private static final class Counter {
        volatile String name;
        final LongAdder calls = new LongAdder();
        final LongAdder total = new LongAdder();
        final AtomicLong slowest = new AtomicLong();
        final LongAdder failures = new LongAdder();

        Counter(String name) {
            this.name = name;
        }
    }

    private static final Map<String, Counter> COUNTERS = new ConcurrentHashMap<>();
    private static final AtomicInteger WATCHERS = new AtomicInteger();
    private static volatile boolean watching;
    private static volatile @Nullable Instant since;

    private PluginTimings() {}

    /** Starts measuring until the returned handle is closed; measuring goes on while any handle is open. */
    public static AutoCloseable watch() {
        if (WATCHERS.getAndIncrement() == 0) {
            if (since == null) {
                since = Instant.now();
            }
            watching = true;
        }
        AtomicInteger closed = new AtomicInteger();
        return () -> {
            if (closed.getAndIncrement() == 0 && WATCHERS.decrementAndGet() == 0) {
                watching = false;
            }
        };
    }

    /** When measuring first began, or null before then. */
    public static @Nullable Instant since() {
        return since;
    }

    /** The start of a call: a timestamp while someone watches, else 0. */
    public static long start() {
        return watching ? System.nanoTime() : 0;
    }

    /** The end of a call that {@link #start()} timed; {@code failed} counts a failure even when not timed. */
    public static void end(String pluginId, String name, long started, boolean failed) {
        if (started == 0 && !failed) {
            return;
        }
        Counter c = COUNTERS.computeIfAbsent(pluginId, id -> new Counter(name));
        c.name = name;
        if (failed) {
            c.failures.increment();
        }
        if (started != 0) {
            long took = Math.max(0, System.nanoTime() - started);
            c.calls.increment();
            c.total.add(took);
            c.slowest.accumulateAndGet(took, Math::max);
        }
    }

    /** Every plugin seen so far, the one that took longest in total first. */
    public static List<Stats> snapshot() {
        List<Stats> out = new ArrayList<>();
        COUNTERS.forEach((id, c) ->
                out.add(new Stats(id, c.name, c.calls.sum(), c.total.sum(), c.slowest.get(), c.failures.sum())));
        out.sort(Comparator.comparingLong(Stats::totalNanos).reversed().thenComparing(Stats::name));
        return out;
    }

    /** TEST SEAM — forgets every count and watcher. */
    static void resetForTest() {
        COUNTERS.clear();
        WATCHERS.set(0);
        watching = false;
        since = null;
    }
}
