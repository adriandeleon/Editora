package com.editora.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * A frame's changed-values key: counted from the bottom when the adapter said how deep the stack is, else from the
 * top. Counted from the bottom of only the fifty frames fetched, it moved when more were listed.
 */
class DebugPanelFrameKeyTest {

    @Test
    void theKeyCountsFromTheBottomOnlyWhenTheDepthIsKnown() {
        assertEquals(98, DebugPanel.frameDepthKey(2, true, 100));
        int before = DebugPanel.frameDepthKey(2, false, 50);
        int afterMore = DebugPanel.frameDepthKey(2, false, 100);
        assertEquals(before, afterMore, "the same frame keeps its key when more frames are listed");
        assertNotEquals(DebugPanel.frameDepthKey(3, false, 50), before);
        assertEquals(-1, DebugPanel.frameDepthKey(-1, true, 10));
    }
}
