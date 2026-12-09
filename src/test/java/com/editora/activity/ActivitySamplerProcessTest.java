package com.editora.activity;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A real sample of this JVM's children: one tracked with a label, one started without tracking. */
@DisabledOnOs(OS.WINDOWS)
class ActivitySamplerProcessTest {

    @Test
    void namesTrackedChildrenAndListsUntrackedOnesApart() throws Exception {
        Process tracked = new ProcessBuilder("sleep", "30").start();
        Process untracked = new ProcessBuilder("sleep", "31").start();
        ProcessLabel label = new ProcessLabel(ProcessKind.LANGUAGE_SERVER, "fake-server", Path.of("/p"), "fake");
        try {
            ProcessRegistry.track(tracked, label);
            ActivitySampler sampler = new ActivitySampler(
                    pids -> Map.of(tracked.pid(), 4096L),
                    ProcessRegistry::tracked,
                    ProcessHandle.current(),
                    System::nanoTime);

            sampler.sample();
            ActivitySnapshot snapshot = sampler.sample(); // the second has CPU to compare with

            ProcessNode mine = snapshot.processes().tracked().stream()
                    .filter(n -> n.pid() == tracked.pid())
                    .findFirst()
                    .orElseThrow();
            assertEquals(label, mine.label());
            assertEquals(4096L, mine.totalRssBytes());
            assertTrue(mine.cpuPercent() >= 0, "a second sample knows the CPU used in between");
            assertTrue(
                    snapshot.processes().untracked().stream().anyMatch(n -> n.pid() == untracked.pid()),
                    "a child Editora did not track is listed under Not tracked");
            assertEquals(ProcessHandle.current().pid(), snapshot.self().pid());
            assertTrue(snapshot.jvm().heapUsed() > 0);
        } finally {
            ProcessRegistry.untrack(tracked);
            tracked.destroyForcibly();
            untracked.destroyForcibly();
        }
    }

    @Test
    void untrackingDropsTheLabel() throws Exception {
        Process p = new ProcessBuilder("sleep", "30").start();
        try {
            ProcessRegistry.track(p, ProcessLabel.of(ProcessKind.RUN, "app", null));
            assertTrue(ProcessRegistry.tracked().stream()
                    .anyMatch(t -> t.process() == p && t.label().name().equals("app")));
            ProcessRegistry.untrack(p);
            assertTrue(ProcessRegistry.tracked().stream().noneMatch(t -> t.process() == p));
            List<ProcessRegistry.Tracked> after = ProcessRegistry.tracked();
            assertTrue(after.stream().noneMatch(t -> t.label().name().equals("app")));
        } finally {
            p.destroyForcibly();
        }
    }
}
