package com.editora.vim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The command-line editing keys a one-line field gets in Vim mode, as Vim's command line has them. */
class VimLineEditsTest {

    @Test
    void ctrlWDeletesTheWordBeforeTheCaretAndTheBlanksAfterIt() {
        assertArrayEquals(new int[] {4, 9}, VimLineEdits.deleteWord("foo bar  ", 9));
        assertArrayEquals(new int[] {7, 10}, VimLineEdits.deleteWord("foo.bar.--", 10), "punctuation is its own word");
        assertArrayEquals(new int[] {7, 8}, VimLineEdits.deleteWord("foo.bar.", 8));
        assertArrayEquals(new int[] {0, 0}, VimLineEdits.deleteWord("abc", 0));
        assertArrayEquals(new int[] {0, 3}, VimLineEdits.deleteWord("   ", 3), "only blanks: they go");
    }

    @Test
    void ctrlUAndCtrlH() {
        assertArrayEquals(new int[] {0, 2}, VimLineEdits.deleteToStart("abcd", 2));
        assertArrayEquals(new int[] {1, 2}, VimLineEdits.deleteChar("abc", 2));
        assertArrayEquals(new int[] {0, 0}, VimLineEdits.deleteChar("abc", 0));
        assertArrayEquals(new int[] {1, 3}, VimLineEdits.deleteChar("a😀", 3), "a whole emoji");
    }

    @Test
    void aRegisterGoesInOnOneLine() {
        assertEquals("one", VimLineEdits.oneLine("one\n"));
        assertEquals("a b", VimLineEdits.oneLine("a\nb\n"));
    }
}
