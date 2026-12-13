package com.editora.process;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import com.editora.process.ProcessRegistryStaleParentTest.FakeHandle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stopping a process Editora did not start (the ADE's Running section) ends that process only: never a new one given
 * its id since the scan, and never Editora or what launched it (master readiness review 2026-12-11, R1 and R2).
 */
class ProcessRegistryStopOutsideEditoraTest {

    private static final Instant SEEN = Instant.parse("2026-12-11T10:00:00Z");

    @Test
    void aProcessThatStartedAtAnotherTimeIsNotTheOneTheScanSaw() {
        assertTrue(ProcessRegistry.sameProcess(Optional.of(SEEN), SEEN));
        assertFalse(
                ProcessRegistry.sameProcess(Optional.of(SEEN.plusSeconds(2)), SEEN),
                "its id was given to a new process between the scan and the Stop");
        assertTrue(ProcessRegistry.sameProcess(Optional.empty(), SEEN), "the system does not say: cannot tell");
        assertTrue(ProcessRegistry.sameProcess(Optional.of(SEEN), null), "the scan did not know: as before");
    }

    @Test
    void editorasLineHoldsThisProcessAndWhatLaunchedIt() {
        Set<Long> line = ProcessRegistry.editoraAndAncestors();
        ProcessHandle self = ProcessHandle.current();
        assertTrue(line.contains(self.pid()));
        self.parent().ifPresent(p -> assertTrue(line.contains(p.pid()), "the process that launched this one"));
    }

    @Test
    void stoppingWhatLaunchedEditoraIsRefused() {
        Set<Long> line = ProcessRegistry.editoraAndAncestors();
        ProcessHandle self = ProcessHandle.current();
        assertFalse(ProcessRegistry.stoppable(self, line));
        self.parent().ifPresent(p -> assertFalse(ProcessRegistry.stoppable(p, line), "its launcher"));
        assertTrue(ProcessRegistry.stoppable(new FakeHandle(987_654_321L, SEEN), line));
    }
}
