package com.editora.ui;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.vim.VimKeys;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Which key presses Vim reads as keys (the rest it reads as the characters they type). */
class VimSupportKeysTest {

    private static KeyEvent press(KeyCode code, boolean shift, boolean ctrl, boolean alt, boolean meta) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, ctrl, alt, meta);
    }

    @Test
    void specialKeysAndControlChordsAreKeys() {
        assertEquals(VimKeys.ESC, VimSupport.keyOf(press(KeyCode.ESCAPE, false, false, false, false)));
        assertEquals(VimKeys.CR, VimSupport.keyOf(press(KeyCode.ENTER, false, false, false, false)));
        assertEquals("<C-r>", VimSupport.keyOf(press(KeyCode.R, false, true, false, false)));
        assertEquals("<C-r>", VimSupport.keyOf(press(KeyCode.R, true, true, false, false)), "Shift does not matter");
        assertEquals(VimKeys.ESC, VimSupport.keyOf(press(KeyCode.OPEN_BRACKET, false, true, false, false)), "Ctrl-[");
        assertEquals("<C-f>", VimSupport.keyOf(press(KeyCode.PAGE_DOWN, false, false, false, false)));
    }

    @Test
    void printableKeysAltAndCommandChordsAreNot() {
        assertNull(VimSupport.keyOf(press(KeyCode.D, false, false, false, false)), "d arrives as its character");
        assertNull(VimSupport.keyOf(press(KeyCode.DIGIT4, true, false, false, false)), "$ too, on any layout");
        assertNull(VimSupport.keyOf(press(KeyCode.X, false, false, true, false)), "Alt chords stay Editora's");
        assertNull(VimSupport.keyOf(press(KeyCode.S, false, false, false, true)), "Cmd chords stay Editora's");
        assertNull(VimSupport.keyOf(press(KeyCode.DIGIT7, false, true, true, false)), "AltGr types a character");
        assertNull(VimSupport.keyOf(press(KeyCode.SHIFT, true, false, false, false)), "a modifier alone");
    }

    @Test
    void caretsAlreadyPlacedMoveWithAnEditBeforeThem() {
        java.util.List<int[]> carets = java.util.List.of(new int[] {10}, new int[] {3}, new int[] {5});
        VimSupport.shiftCarets(carets, new org.fxmisc.richtext.model.PlainTextChange(2, "ab", "xyz"));
        assertEquals(11, carets.get(0)[0], "after the edit: by its length change");
        assertEquals(2, carets.get(1)[0], "inside what was removed: to where it was");
        assertEquals(6, carets.get(2)[0]);
    }
}
