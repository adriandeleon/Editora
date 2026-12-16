package com.editora.vim;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.run;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Insert and replace mode as the engine replays them ({@code .}, a count, a macro) and its own editing keys at the
 * edges: {@code Ctrl-W} and {@code Ctrl-U} at a line start and where typing began, {@code Ctrl-T} on a blank line,
 * {@code Ctrl-R} with an empty register, backspace in replace mode before anything was replaced.
 */
class VimInsertModeTest {

    private static String text(String marked, String keys) {
        return run(marked, keys).host().buffer.toString();
    }

    @Test
    void dotReplaysEnterBackspaceTabAndArrows() {
        VimEngineTest.Run r = run("|\n", "Iab<BS>c<CR><Tab>d<Left>e<Right>f<Esc>");
        String typed = "ac\n    edf";
        assertEquals(typed + "\n", r.host().buffer.toString());
        VimEngineTest.type(r.engine(), r.host(), "G.");
        assertEquals(typed + "\n" + typed, r.host().buffer.toString(), ". types the same keys");
    }

    @Test
    void aCountRepeatsTheInsertWithItsEditingKeys() {
        assertEquals("ac\nac\nac\n", text("|", "3iab<BS>c<CR><Esc>"));
        assertEquals("xx", text("|", "2ix<Left><Right><Esc>"));
    }

    @Test
    void aCountRepeatsReplaceMode() {
        assertEquals("xyxy", text("|ab", "2Rxy<Esc>"));
        assertEquals("xyxy", text("|abcd", "Rxy<Esc>l."), ". replays the overwrite");
    }

    @Test
    void ctrlOIsIgnoredInReplaceMode() {
        VimEngineTest.Run r = run("|abc", "R<C-o>x<Esc>");
        assertEquals("xbc", r.host().buffer.toString(), "the x replaced: Ctrl-O did not run it as a command");
    }

    @Test
    void backspaceInReplaceModeBeforeReplacingMovesLeft() {
        assertEquals("abc", text("ab|c", "R<BS><Esc>"), "nothing replaced: nothing to put back");
        assertEquals("ab", text("a|b", "Rbxyz<BS><BS><BS><Esc>"), "appended characters go again");
    }

    @Test
    void ctrlRInsertsARegisterAndAnEmptyOneNothing() {
        assertEquals("abab", text("|ab", "yiwA<C-r>0<Esc>"));
        assertEquals("ab", text("|ab", "A<C-r>q<Esc>"), "an empty register");
        assertEquals("ab", text("|ab", "A<C-r><Left><Esc>"), "not a register name");
        assertEquals("ab", text("|ab", "A<C-r><Esc>"), "Escape is read as the register name");
    }

    @Test
    void ctrlWAndCtrlUAtTheStartOfALine() {
        assertEquals("ab", text("|ab", "i<C-w><Esc>"), "the first line's start: nothing");
        assertEquals("ab", text("a\n|b", "i<C-w><Esc>"), "another line's start: joins it to the line above");
        assertEquals("ab", text("a\n|b", "i<C-u><Esc>"));
    }

    @Test
    void ctrlUDeletesToTheIndentFirstAndCtrlWStopsWhereTypingBegan() {
        assertEquals("  ", text("  a|b", "A<C-u><Esc>"), "to the indent");
        assertEquals("  b", text("  |ab", "a<C-u><Esc>"));
        assertEquals("ab", text("a|b", "Acd<C-w><Esc>"), "stops where typing began");
        assertEquals("", text("a|b", "Acd<C-w><C-w><Esc>"), "then goes on");
        assertEquals("", text("ab  |", "A<C-w><Esc>"), "the blanks and the word before");
        assertEquals("a.", text("a.b|c", "A<C-w><Esc>"));
    }

    @Test
    void ctrlTAndCtrlDOnABlankLine() {
        VimEngineTest.Run r = run("|", "i<C-t><Esc>");
        assertEquals(r.host().indentUnit(), r.host().buffer.toString());
        assertEquals("", text("|", "i<C-d><Esc>"));
        assertEquals("    a", text("    |a", "i<C-t><C-d><Esc>"));
    }

    @Test
    void aMacroReplaysTypingInInsertMode() {
        assertEquals("xy\nxy", text("|\n", "qaixy<Esc>qj@a"));
    }
}
