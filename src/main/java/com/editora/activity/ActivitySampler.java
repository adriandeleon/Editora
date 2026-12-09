package com.editora.activity;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.process.RemoteProcess;

/**
 * Takes one {@link ActivitySnapshot}: Editora's JVM, its own process, and every process descended from it,
 * named from the registry's labels. Runs off the FX thread; one sampler belongs to one sampling thread, since
 * CPU percentages compare each sample with the one before.
 */
public final class ActivitySampler {

    private static final long MINUTE_NANOS = 60_000_000_000L;

    private record GcAt(long atNanos, long totalMillis) {}

    private final MemoryReader memory;
    private final Supplier<List<ProcessRegistry.Tracked>> tracked;
    private final ProcessHandle self;
    private final LongSupplier clock;
    private final CpuMeter cpu = new CpuMeter();
    private final ArrayDeque<GcAt> gcHistory = new ArrayDeque<>();

    /** The sampler the app uses: this OS's memory reader, the live registry, this process. */
    public static ActivitySampler forThisProcess() {
        return new ActivitySampler(
                MemoryReaders.forThisOs(), ProcessRegistry::tracked, ProcessHandle.current(), System::nanoTime);
    }

    ActivitySampler(
            MemoryReader memory,
            Supplier<List<ProcessRegistry.Tracked>> tracked,
            ProcessHandle self,
            LongSupplier clock) {
        this.memory = memory;
        this.tracked = tracked;
        this.self = self;
        this.clock = clock;
    }

    /** Samples now. A few milliseconds: one walk of the process table and one memory read per process. */
    public ActivitySnapshot sample() {
        long now = clock.getAsLong();
        JvmStats jvm = JvmStats.read();

        Map<Long, ProcessLabel> labels = new HashMap<>();
        List<ProcessLabel> remote = new ArrayList<>();
        for (ProcessRegistry.Tracked t : tracked.get()) {
            if (t.process() instanceof RemoteProcess) {
                remote.add(t.label());
                continue;
            }
            try {
                labels.put(t.process().pid(), t.label());
            } catch (UnsupportedOperationException e) {
                // a Process with no local pid: nothing to measure
            }
        }

        List<ProcSample> samples =
                self.descendants().map(ActivitySampler::sampleOf).collect(Collectors.toList());
        ProcSample me = sampleOf(self);
        List<Long> pids = new ArrayList<>(samples.size() + 1);
        pids.add(me.pid());
        for (ProcSample s : samples) {
            pids.add(s.pid());
        }
        Map<Long, Long> rss = memory.residentBytes(pids);
        me = me.withRss(rss.getOrDefault(me.pid(), -1L));
        List<ProcSample> withMemory = new ArrayList<>(samples.size());
        for (ProcSample s : samples) {
            withMemory.add(s.withRss(rss.getOrDefault(s.pid(), -1L)));
        }

        ProcessNode selfNode = ProcessNode.of(me, null, cpu.percent(me, now), List.of());
        ProcessTree tree = ProcessTree.build(me.pid(), withMemory, labels, s -> cpu.percent(s, now));
        cpu.endSample();

        return new ActivitySnapshot(
                Instant.now(), jvm, selfNode, gcLastMinute(jvm.gcMillisTotal(), now), tree, List.copyOf(remote));
    }

    private long gcLastMinute(long totalMillis, long now) {
        gcHistory.addLast(new GcAt(now, totalMillis));
        while (gcHistory.size() > 1 && now - gcHistory.getFirst().atNanos() > MINUTE_NANOS) {
            gcHistory.removeFirst();
        }
        return Math.max(0, totalMillis - gcHistory.getFirst().totalMillis());
    }

    static ProcSample sampleOf(ProcessHandle h) {
        ProcessHandle.Info info = h.info();
        String command = info.commandLine().orElseGet(() -> info.command().orElse(""));
        long cpuNanos = info.totalCpuDuration().map(Duration::toNanos).orElse(-1L);
        long start = info.startInstant().map(Instant::toEpochMilli).orElse(-1L);
        long parent = h.parent().map(ProcessHandle::pid).orElse(-1L);
        return new ProcSample(h.pid(), parent, command, cpuNanos, start, -1);
    }
}
