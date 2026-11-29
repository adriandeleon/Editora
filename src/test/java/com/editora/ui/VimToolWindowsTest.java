package com.editora.ui;

import javafx.scene.input.KeyCode;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The keys Vim mode turns into in a tool window's list, tree or table. */
class VimToolWindowsTest {

    @Test
    void eachVimKeyIsAKeyTheControlKnows() {
        assertEquals(KeyCode.DOWN, VimToolWindows.codeFor("j", false));
        assertEquals(KeyCode.UP, VimToolWindows.codeFor("k", false));
        assertEquals(KeyCode.ENTER, VimToolWindows.codeFor("o", false));
        assertEquals(KeyCode.PAGE_DOWN, VimToolWindows.codeFor("<C-d>", false));
        assertEquals(KeyCode.PAGE_UP, VimToolWindows.codeFor("<C-u>", false));
        assertEquals(KeyCode.RIGHT, VimToolWindows.codeFor("l", true), "a tree: in");
        assertEquals(KeyCode.LEFT, VimToolWindows.codeFor("h", true), "a tree: out");
        assertNull(VimToolWindows.codeFor("h", false), "a list has nothing to the side: h is the tool window's");
        assertNull(VimToolWindows.codeFor("x", true), "every other key is the tool window's");
    }
}
