package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import com.editora.dap.DapModels;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which frames of a call stack the Project Map shows as cards (Map gaps round 4, item 1). */
class MapFrameChainTest {

    private static final Path PROJECT = Path.of("/project");

    private static DapModels.StackFrameInfo frame(int id, @Nullable String file) {
        return new DapModels.StackFrameInfo(
                id, "f" + id, file == null ? null : Path.of(file), 1, 0, null, "", null, null);
    }

    private static List<Integer> chain(List<DapModels.StackFrameInfo> stack, int shown, int max) {
        return MapFrameChain.frames(stack, shown, file -> file.startsWith(PROJECT), max);
    }

    @Test
    void theProjectsFramesTopFirstSkippingLibraryLabelsAndFoldedRuns() {
        List<DapModels.StackFrameInfo> stack = List.of(
                frame(1, "/project/A.java"),
                frame(2, null), // library code with no source
                new DapModels.StackFrameInfo(3, "await", null, 0, 0, null, DapModels.HINT_LABEL, null, null),
                frame(4, "/jdk/Thread.java"), // a file outside the project
                frame(5, "/project/B.java"),
                new DapModels.StackFrameInfo(
                        6, "2 frames", Path.of("/project/C.java"), 1, 0, null, DapModels.HINT_FOLD, null, null),
                frame(7, "/project/C.java"));
        assertEquals(List.of(0, 4, 6), chain(stack, 1, 4));
        assertEquals(List.of(0, 4), chain(stack, 1, 2), "at most max");
        assertEquals(List.of(), chain(stack, 1, 0));
        assertEquals(List.of(), chain(List.of(frame(1, null)), 1, 4), "no frame of the project");
    }

    @Test
    void aShownFrameDeeperThanMaxEndsTheRun() {
        List<DapModels.StackFrameInfo> stack = List.of(
                frame(1, "/project/A.java"),
                frame(2, "/project/B.java"),
                frame(3, "/project/C.java"),
                frame(4, "/project/D.java"),
                frame(5, "/project/E.java"));
        assertEquals(List.of(0, 1, 2), chain(stack, 3, 3), "within the first three: from the top");
        assertEquals(List.of(2, 3, 4), chain(stack, 5, 3), "deeper: the three that end at it");
        assertEquals(List.of(0, 1, 2), chain(stack, 99, 3), "not on the stack: from the top");
    }

    @Test
    void aCallIsDirectOnlyBetweenNeighbouringFrames() {
        assertTrue(MapFrameChain.direct(0, 1));
        assertFalse(MapFrameChain.direct(0, 2));
    }
}
