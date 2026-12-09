package com.editora.activity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

import com.editora.process.ProcessLabel;

/**
 * Arranges one sample of Editora's descendant processes into the Activity view's two lists: the processes
 * Editora tracked ({@link com.editora.process.ProcessRegistry}), each with the subtree it started, and the
 * children of Editora nobody tracked. A long-lived process in the second list is a bug: something started a
 * server and did not track it, so it is not stopped when Editora quits.
 *
 * @param tracked tracked processes, each a root of its own subtree, busiest first
 * @param untracked children of Editora that were not tracked, with their subtrees, busiest first
 */
public record ProcessTree(List<ProcessNode> tracked, List<ProcessNode> untracked) {

    /** An empty tree. */
    public static final ProcessTree EMPTY = new ProcessTree(List.of(), List.of());

    /**
     * Builds the tree.
     *
     * @param selfPid Editora's own pid: its direct children that are not tracked are the untracked list
     * @param samples every descendant of Editora
     * @param labels what each tracked pid is
     * @param cpu the CPU percentage of a sample (from {@link CpuMeter}), -1 when unknown
     */
    static ProcessTree build(
            long selfPid, List<ProcSample> samples, Map<Long, ProcessLabel> labels, ToDoubleFunction<ProcSample> cpu) {
        Map<Long, List<ProcSample>> childrenOf = new HashMap<>();
        for (ProcSample s : samples) {
            childrenOf.computeIfAbsent(s.parentPid(), k -> new ArrayList<>()).add(s);
        }
        Map<Long, Double> cpuOf = new HashMap<>();
        Map<Long, Long> parentOf = new HashMap<>();
        for (ProcSample s : samples) {
            cpuOf.put(s.pid(), cpu.applyAsDouble(s));
            parentOf.put(s.pid(), s.parentPid());
        }
        List<ProcessNode> tracked = new ArrayList<>();
        List<ProcessNode> untracked = new ArrayList<>();
        // A tracked process inside another tracked one's subtree stays nested there, so no process is listed
        // twice: only the outermost tracked process of a branch is a root.
        for (ProcSample s : samples) {
            ProcessLabel label = labels.get(s.pid());
            if (label != null && !hasTrackedAncestor(s, parentOf, labels)) {
                tracked.add(node(s, childrenOf, cpuOf, labels, new HashSet<>()));
            } else if (label == null && s.parentPid() == selfPid) {
                untracked.add(node(s, childrenOf, cpuOf, labels, new HashSet<>()));
            }
        }
        Comparator<ProcessNode> busiest = Comparator.comparingDouble(ProcessNode::totalCpuPercent)
                .reversed()
                .thenComparing(
                        Comparator.comparingLong(ProcessNode::totalRssBytes).reversed())
                .thenComparingLong(ProcessNode::pid);
        tracked.sort(busiest);
        untracked.sort(busiest);
        return new ProcessTree(List.copyOf(tracked), List.copyOf(untracked));
    }

    private static boolean hasTrackedAncestor(ProcSample s, Map<Long, Long> parentOf, Map<Long, ProcessLabel> labels) {
        long at = s.parentPid();
        // Bounded by the number of processes, so a parent loop in a racy sample cannot spin.
        for (int depth = 0; depth < parentOf.size() && parentOf.containsKey(at); depth++) {
            if (labels.containsKey(at)) {
                return true;
            }
            at = parentOf.getOrDefault(at, -1L);
        }
        return false;
    }

    private static ProcessNode node(
            ProcSample s,
            Map<Long, List<ProcSample>> childrenOf,
            Map<Long, Double> cpuOf,
            Map<Long, ProcessLabel> labels,
            Set<Long> onPath) {
        onPath.add(s.pid());
        List<ProcessNode> children = new ArrayList<>();
        for (ProcSample child : childrenOf.getOrDefault(s.pid(), List.of())) {
            if (!onPath.contains(child.pid())) { // a parent loop in a racy sample must not recurse for ever
                children.add(node(child, childrenOf, cpuOf, labels, onPath));
            }
        }
        children.sort(Comparator.comparingLong(ProcessNode::pid));
        return ProcessNode.of(s, labels.get(s.pid()), cpuOf.getOrDefault(s.pid(), -1.0), children);
    }
}
