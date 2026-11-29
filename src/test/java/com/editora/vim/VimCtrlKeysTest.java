package com.editora.vim;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VimCtrlKeysTest {

    @Test
    void defaultsGiveVimItsOwnChordsAndLeaveEditorasAlone() {
        VimCtrlKeys keys = new VimCtrlKeys(Map.of());
        assertTrue(keys.vimOwns(VimCtrlKeys.Group.NORMAL, "C-d"), "half-page scroll");
        assertTrue(keys.vimOwns(VimCtrlKeys.Group.NORMAL, "C-r"), "redo");
        assertTrue(keys.vimOwns(VimCtrlKeys.Group.INSERT, "C-w"), "delete the word before the caret");
        assertFalse(keys.vimOwns(VimCtrlKeys.Group.NORMAL, "C-p"), "the palette stays Editora's");
        assertFalse(keys.vimOwns(VimCtrlKeys.Group.NORMAL, "C-c"), "copy stays Editora's");
        assertFalse(keys.vimOwns(VimCtrlKeys.Group.INSERT, "C-a"), "a chord Vim does not know in insert mode");
        assertFalse(keys.vimOwns(VimCtrlKeys.Group.NORMAL, "C-S-p"), "a chord Vim does not know at all");
    }

    @Test
    void overridesWinPerModeGroup() {
        VimCtrlKeys keys = new VimCtrlKeys(Map.of("n:C-d", "editora", "n:C-p", "vim", "i:C-w", "editora"));
        assertFalse(keys.vimOwns(VimCtrlKeys.Group.NORMAL, "C-d"));
        assertTrue(keys.vimOwns(VimCtrlKeys.Group.INSERT, "C-d"), "insert mode's C-d is its own entry");
        assertTrue(keys.vimOwns(VimCtrlKeys.Group.NORMAL, "C-p"));
        assertFalse(keys.vimOwns(VimCtrlKeys.Group.INSERT, "C-w"));
    }

    @Test
    void everyChordTheTableListsIsOneTheEngineReads() {
        // A chord offered in Settings that the engine ignored would be a switch that does nothing.
        for (VimCtrlKeys.Chord c : VimCtrlKeys.CHORDS) {
            String token = c.token();
            assertTrue(token.matches("C-[a-z\\[]"), token);
        }
    }
}
