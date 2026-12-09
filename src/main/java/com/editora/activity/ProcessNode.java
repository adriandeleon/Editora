package com.editora.activity;

import java.util.List;

import com.editora.process.ProcessLabel;
import org.jspecify.annotations.Nullable;

/**
 * One process in the Activity view's tree, with its children and the totals of its whole subtree (a wrapper
 * script's row counts the server it started).
 *
 * @param label what Editora started it as, or null for a process Editora did not track (a child of a tracked
 *     one, or an untracked child of Editora itself)
 * @param cpuPercent this process alone, percent of one core; -1 unknown
 * @param totalCpuPercent the subtree's sum of known values; -1 when none is known
 * @param totalRssBytes the subtree's sum of known values; -1 when none is known
 */
public record ProcessNode(
        ProcSample sample,
        @Nullable ProcessLabel label,
        double cpuPercent,
        List<ProcessNode> children,
        double totalCpuPercent,
        long totalRssBytes) {

    /** A node over {@code children}, with the subtree totals worked out. */
    static ProcessNode of(ProcSample sample, @Nullable ProcessLabel label, double cpu, List<ProcessNode> children) {
        double cpuTotal = cpu;
        long rssTotal = sample.rssBytes();
        for (ProcessNode child : children) {
            cpuTotal = add(cpuTotal, child.totalCpuPercent());
            rssTotal = add(rssTotal, child.totalRssBytes());
        }
        return new ProcessNode(sample, label, cpu, List.copyOf(children), cpuTotal, rssTotal);
    }

    public long pid() {
        return sample.pid();
    }

    /** How many processes the subtree holds, itself included. */
    public int processCount() {
        int count = 1;
        for (ProcessNode child : children) {
            count += child.processCount();
        }
        return count;
    }

    private static double add(double a, double b) {
        return a < 0 ? b : b < 0 ? a : a + b;
    }

    private static long add(long a, long b) {
        return a < 0 ? b : b < 0 ? a : a + b;
    }
}
