package com.editora.activity;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;

/**
 * Editora's own JVM at one moment, from the platform MXBeans.
 *
 * @param heapMax the most the heap may grow to; -1 when the JVM sets no limit
 * @param gcMillisTotal time spent collecting garbage since start, all collectors
 * @param directBytes NIO direct buffers
 * @param mappedBytes memory-mapped files (the Lucene search index lives here)
 */
public record JvmStats(
        long heapUsed,
        long heapCommitted,
        long heapMax,
        long gcMillisTotal,
        long directBytes,
        long mappedBytes,
        int threads) {

    /** Reads the stats now. Cheap: a handful of MXBean getters. */
    public static JvmStats read() {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        long gc = 0;
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            gc += Math.max(0, bean.getCollectionTime());
        }
        long direct = 0;
        long mapped = 0;
        for (BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class)) {
            if ("direct".equals(pool.getName())) {
                direct = pool.getMemoryUsed();
            } else if ("mapped".equals(pool.getName())) {
                mapped = pool.getMemoryUsed();
            }
        }
        return new JvmStats(
                heap.getUsed(),
                heap.getCommitted(),
                heap.getMax(),
                gc,
                direct,
                mapped,
                ManagementFactory.getThreadMXBean().getThreadCount());
    }
}
