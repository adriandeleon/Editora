package com.editora.ui;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** When a tab switch or the window coming back looks for coverage reports again. */
class CoverageLookTest {

    /**
     * Release review RUN-11: a remote project was looked in (about a thousand SFTP round trips, every report read
     * again) on each tab switch and refocus. There it is looked in once; then a run's end and Reload look.
     */
    @Test
    void aRemoteProjectIsLookedInOnceByATabSwitchOrARefocus() {
        Path root = Path.of("/work/shop");
        assertTrue(CoverageCoordinator.passiveLookWanted(false, root, root), "this computer: every time");
        assertTrue(CoverageCoordinator.passiveLookWanted(true, root, null), "remote, never looked in: once");
        assertTrue(CoverageCoordinator.passiveLookWanted(true, root, Path.of("/work/other")), "another project");
        assertFalse(CoverageCoordinator.passiveLookWanted(true, root, root), "remote, looked in already");
    }
}
