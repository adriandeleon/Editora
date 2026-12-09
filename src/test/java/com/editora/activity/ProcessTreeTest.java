package com.editora.activity;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcessTreeTest {

    private static final long SELF = 100;

    private static ProcSample p(long pid, long parent, long rss) {
        return new ProcSample(pid, parent, "prog" + pid, 0, 1, rss);
    }

    private static final ProcessLabel JDTLS =
            new ProcessLabel(ProcessKind.LANGUAGE_SERVER, "jdtls", Path.of("/work/editora"), "jdtls");
    private static final ProcessLabel SHELL = ProcessLabel.of(ProcessKind.TERMINAL, "zsh", null);

    @Test
    void aTrackedWrapperCountsTheServerItStarted() {
        // jdtls is a wrapper script (python) that starts the real server (java): one row, two processes.
        List<ProcSample> samples = List.of(p(200, SELF, 10), p(201, 200, 500));
        ProcessTree tree = ProcessTree.build(SELF, samples, Map.of(200L, JDTLS), s -> s.pid() == 201 ? 30.0 : 1.0);

        assertEquals(1, tree.tracked().size());
        assertTrue(tree.untracked().isEmpty());
        ProcessNode jdtls = tree.tracked().get(0);
        assertEquals(JDTLS, jdtls.label());
        assertEquals(2, jdtls.processCount());
        assertEquals(510, jdtls.totalRssBytes());
        assertEquals(31.0, jdtls.totalCpuPercent(), 1e-9);
        assertNull(jdtls.children().get(0).label(), "the server under the wrapper is not tracked itself");
    }

    @Test
    void aChildOfEditoraNobodyTrackedIsListedApart() {
        // The regression this list exists for: a server started without ProcessRegistry.track is not stopped
        // when Editora quits, and Activity shows it under "Not tracked".
        List<ProcSample> samples = List.of(p(200, SELF, 10), p(300, SELF, 20), p(301, 300, 5));
        ProcessTree tree = ProcessTree.build(SELF, samples, Map.of(200L, SHELL), s -> -1);

        assertEquals(
                List.of(200L), tree.tracked().stream().map(ProcessNode::pid).toList());
        assertEquals(
                List.of(300L), tree.untracked().stream().map(ProcessNode::pid).toList());
        assertEquals(25, tree.untracked().get(0).totalRssBytes());
        assertEquals(-1, tree.untracked().get(0).totalCpuPercent(), "no CPU known anywhere reads unknown");
    }

    @Test
    void aTrackedProcessInsideAnotherStaysNestedSoNothingIsListedTwice() {
        List<ProcSample> samples = List.of(p(200, SELF, 10), p(201, 200, 10), p(202, 201, 10));
        ProcessTree tree = ProcessTree.build(SELF, samples, Map.of(200L, SHELL, 202L, JDTLS), s -> 0);

        assertEquals(1, tree.tracked().size());
        assertEquals(3, tree.tracked().get(0).processCount());
        assertEquals(
                JDTLS, tree.tracked().get(0).children().get(0).children().get(0).label());
    }

    @Test
    void theBusiestComesFirst() {
        List<ProcSample> samples = List.of(p(200, SELF, 10), p(201, SELF, 10), p(202, SELF, 10));
        Map<Long, ProcessLabel> labels = Map.of(200L, SHELL, 201L, SHELL, 202L, SHELL);
        ProcessTree tree = ProcessTree.build(SELF, samples, labels, s -> s.pid() == 202 ? 50 : s.pid() == 201 ? 5 : 0);

        assertEquals(
                List.of(202L, 201L, 200L),
                tree.tracked().stream().map(ProcessNode::pid).toList());
    }

    @Test
    void aParentLoopInARacySampleDoesNotHang() {
        List<ProcSample> samples = List.of(p(200, 201, 1), p(201, 200, 1));
        ProcessTree tree = ProcessTree.build(SELF, samples, Map.of(200L, SHELL), s -> 0);
        assertTrue(tree.untracked().isEmpty());

        // Editora's child whose child names it as its parent: the walk down must stop too.
        List<ProcSample> looped = List.of(p(200, SELF, 1), p(201, 200, 1), p(200, 201, 1));
        ProcessTree again = ProcessTree.build(SELF, looped, Map.of(), s -> 0);
        assertEquals(2, again.untracked().get(0).processCount());
    }
}
