package com.editora.activity;

import java.util.HashMap;
import java.util.Map;

/**
 * CPU use between two samples, as a percentage of one core (a process busy on two cores reads 200 %, as
 * {@code top} shows it). The first sample of a process has nothing to compare with and reads {@code -1}.
 * One thread: the sampler's.
 */
final class CpuMeter {

    private record Seen(long startMillis, long cpuNanos, long wallNanos) {}

    private Map<Long, Seen> last = new HashMap<>();
    private Map<Long, Seen> next = new HashMap<>();

    /**
     * The percentage {@code sample} used since it was last seen, at wall time {@code nowNanos}; -1 the first
     * time, when its CPU time is unknown, or when its pid now belongs to a different process.
     */
    double percent(ProcSample sample, long nowNanos) {
        if (sample.cpuNanos() < 0) {
            return -1;
        }
        next.put(sample.pid(), new Seen(sample.startMillis(), sample.cpuNanos(), nowNanos));
        Seen before = last.get(sample.pid());
        if (before == null || before.startMillis() != sample.startMillis()) {
            return -1;
        }
        long wall = nowNanos - before.wallNanos();
        if (wall <= 0) {
            return -1;
        }
        return Math.max(0, sample.cpuNanos() - before.cpuNanos()) * 100.0 / wall;
    }

    /** Ends a sample: what it saw becomes what the next one compares with; processes not seen are dropped. */
    void endSample() {
        last = next;
        next = new HashMap<>();
    }
}
