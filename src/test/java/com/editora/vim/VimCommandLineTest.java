package com.editora.vim;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.run;
import static com.editora.vim.VimEngineTest.type;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The {@code :} and {@code /} command lines as Vim 9 edits them: the caret keys, deleting, {@code Ctrl-R} and its
 * word forms, history, completion, incremental search and what leaving does to the mode and the highlight.
 */
class VimCommandLineTest {

    private static String line(VimEngineTest.Run r) {
        return r.engine().commandLine();
    }

    @Test
    void caretKeysMoveWithinTheLineAndTypingGoesAtTheCaret() {
        VimEngineTest.Run r = run("|x", ":abc<Left><Left>X");
        assertEquals(":aXbc", line(r));
        assertEquals(3, r.engine().commandLineCaret());
        type(r.engine(), r.host(), "<Home>Y");
        assertEquals(":YaXbc", line(r));
        type(r.engine(), r.host(), "<End>Z");
        assertEquals(":YaXbcZ", line(r));
        type(r.engine(), r.host(), "<C-b>1<C-e>2");
        assertEquals(":1YaXbcZ2", line(r));
        type(r.engine(), r.host(), "<Left><Left><Right>3");
        assertEquals(":1YaXbcZ32", line(r));
        type(r.engine(), r.host(), "<Left><Left><Left><Left><Left><Left><Left><Left><Left><Left><Left>Q");
        assertEquals(":Q1YaXbcZ32", line(r), "<Left> stops at the start");
    }

    @Test
    void deleteRemovesUnderTheCaretOrBeforeItAtTheEnd() {
        VimEngineTest.Run r = run("|x", ":abc<Left><Del>");
        assertEquals(":ab", line(r), "under the caret");
        type(r.engine(), r.host(), "<Del>");
        assertEquals(":a", line(r), "at the end: the one before");
        type(r.engine(), r.host(), "<Del><Del>");
        assertEquals(":", line(r), "nothing left: nothing to delete");
        VimEngineTest.Run h = run("|x", ":ab<C-h>");
        assertEquals(":a", line(h));
        VimEngineTest.Run mid = run("|x", ":ab<Home><BS>");
        assertEquals(":ab", line(mid), "<BS> at the start deletes nothing");
    }

    @Test
    void ctrlUAndCtrlWDeleteBeforeTheCaret() {
        VimEngineTest.Run r = run("|x", ":abc def<Left><Left><C-u>");
        assertEquals(":ef", line(r), "<C-u> keeps what is after the caret");
        VimEngineTest.Run w = run("|x", ":ab cd  <C-w>");
        assertEquals(":ab ", line(w), "the blanks and the word before them");
        VimEngineTest.Run p = run("|x", ":s/a/<C-w>");
        assertEquals(":s/a", line(p), "no word before: one character");
        VimEngineTest.Run e = run("|x", ":<C-w>");
        assertEquals(":", line(e));
    }

    @Test
    void ctrlRInsertsARegisterTheWordOrTheWordUnderTheCaret() {
        VimEngineTest.Run r = run("foo.bar |baz", ":<C-r><C-w>");
        assertEquals(":baz", line(r));
        VimEngineTest.Run before = run("|  foo.bar baz", ":<C-r><C-a>");
        assertEquals(":foo.bar", line(before), "on blanks: the next WORD on the line");
        VimEngineTest.Run mid = run("fo|o bar", ":<C-r><C-w>");
        assertEquals(":foo", line(mid), "from inside a word: the whole word");
        VimEngineTest.Run none = run("|   ", ":<C-r><C-w>");
        assertEquals(":", line(none));
        VimEngineTest.Run empty = run("|x", ":<C-r>q");
        assertEquals(":", line(empty), "an empty register puts nothing");
        VimEngineTest.Run lines = run("|a\nb", "\"qyj:<C-r>q");
        assertEquals(":a\rb\r", line(lines), "line breaks come in as Ctrl-M, as Vim shows them");
        VimEngineTest.Run bad = run("|x", ":<C-r><Left>");
        assertEquals(":", line(bad));
    }

    @Test
    void ctrlJAndCtrlMRunTheLine() {
        assertEquals("b", run("|a\nb", ":1d<C-j>").host().buffer.toString());
        assertEquals("b", run("|a\nb", ":1d<C-m>").host().buffer.toString());
    }

    @Test
    void historyWalksBackAndForwardAndPastTheNewest() {
        VimEngineTest.Run r = run("|x", ":echo 1<CR>:echo 2<CR>:<Up>");
        assertEquals(":echo 2", line(r));
        type(r.engine(), r.host(), "<C-p>");
        assertEquals(":echo 1", line(r));
        type(r.engine(), r.host(), "<Up>");
        assertEquals(":echo 1", line(r), "the oldest stays");
        type(r.engine(), r.host(), "<C-n>");
        assertEquals(":echo 2", line(r));
        type(r.engine(), r.host(), "<Down>");
        assertEquals(":", line(r), "past the newest: an empty line");
        type(r.engine(), r.host(), "<Down>");
        assertEquals(":", line(r));
        VimEngineTest.Run none = run("|x", ":abc<Up>");
        assertEquals(":abc", line(none), "no history: the line is kept");
        VimEngineTest.Run search = run("|xa\nb", "/a<CR>:echo<CR>/<Up>");
        assertEquals("/a", line(search), "searches have their own history");
    }

    @Test
    void historyKeepsOneOfEachAndAHundredAtMost() {
        StringBuilder keys = new StringBuilder();
        for (int i = 0; i < 105; i++) {
            keys.append(":echo ").append(i).append("<CR>");
        }
        keys.append(":echo 3<CR>:");
        VimEngineTest.Run r = run("|x", keys.toString());
        type(r.engine(), r.host(), "<Up>");
        assertEquals(":echo 3", line(r), "run again: the newest");
        type(r.engine(), r.host(), "<Up>");
        assertEquals(":echo 104", line(r));
        for (int i = 0; i < 120; i++) {
            type(r.engine(), r.host(), "<Up>");
        }
        assertEquals(":echo 6", line(r), "the oldest kept: 0 to 5 dropped (and 3 moved up)");
    }

    @Test
    void tabCompletesExCommandNames() {
        VimEngineTest.Run r = run("|x", ":noh<Tab>");
        assertEquals(":nohlsearch", line(r));
        VimEngineTest.Run none = run("|x", ":zzz<Tab>");
        assertEquals(":zzz", line(none), "nothing to complete: unchanged");
        VimEngineTest.Run search = run("|x", "/noh<Tab>");
        assertEquals("/noh", line(search), "a search is not completed");
    }

    @Test
    void incrementalSearchHighlightsAsYouTypeAndEscapeRestores() {
        VimEngineTest.Run r = run("|ab ab", "/a");
        assertNotNull(r.host().highlight);
        assertEquals("a", r.host().highlight.pattern());
        type(r.engine(), r.host(), "<BS>");
        assertEquals("/", line(r));
        assertNull(r.host().highlight, "an empty pattern highlights nothing");
        type(r.engine(), r.host(), "b<Esc>");
        assertNull(r.host().highlight, "no search done yet: nothing stays highlighted");
        VimEngineTest.Run hl = run("|ab ab", ":set hls<CR>/a<CR>/b<Esc>");
        assertEquals("a", hl.host().highlight.pattern(), "escape goes back to the last search's highlight");
        VimEngineTest.Run off = run("|ab ab", ":set nois<CR>/b");
        assertNull(off.host().highlight, "no incsearch: nothing while typing");
        VimEngineTest.Run del = run("|ab ab", "/ab<Del>");
        assertEquals("a", del.host().highlight.pattern());
    }

    @Test
    void searchingFromVisualModeMovesTheSelectionEnd() {
        VimEngineTest.Run r = run("|ab cd ef", "v/e<CR>");
        assertEquals(VimMode.VISUAL, r.engine().mode());
        type(r.engine(), r.host(), "d");
        assertEquals("f", r.host().buffer.toString());
        VimEngineTest.Run miss = run("|ab cd", "vl/zz<CR>");
        assertEquals(VimMode.VISUAL, miss.engine().mode(), "not found: the selection stays");
        type(miss.engine(), miss.host(), "d");
        assertEquals(" cd", miss.host().buffer.toString());
        VimEngineTest.Run esc = run("|ab cd", "vl/c<Esc>");
        assertEquals(VimMode.VISUAL, esc.engine().mode(), "escape goes back to the selection");
        VimEngineTest.Run colon = run("|ab cd", "vl:<Esc>");
        assertEquals(VimMode.NORMAL, colon.engine().mode(), ":'<,'> left visual mode, as Vim's");
    }

    @Test
    void anEmptySearchRepeatsTheLastAndNoneSaysSo() {
        VimEngineTest.Run r = run("|a a a", "/a<CR>/<CR>");
        assertEquals(4, r.host().caret);
        VimEngineTest.Run none = run("|a", "/<CR>");
        assertEquals("error.noPreviousPattern", none.host().lastMessage);
        VimEngineTest.Run offset = run("|a\nb\nc a", "/a//e<CR>");
        assertEquals(6, offset.host().caret, "an empty pattern with an offset: the last pattern, the new offset");
        VimEngineTest.Run back = run("|a\nb a", "G$?a?-1<CR>");
        assertEquals(0, back.host().caret, "an offset after ?: the line above the match");
    }

    @Test
    void anOperatorTakesASearchAsItsMotion() {
        assertEquals("cd", run("|ab cd", "d/c<CR>").host().buffer.toString());
        assertEquals("ad ab", run("ab |cd ab", "d?b?e<CR>").host().buffer.toString(), "e: inclusive, backwards");
        VimEngineTest.Run back = run("|xx ab cd", "$d?a<CR>");
        assertEquals("xx d", back.host().buffer.toString());
        assertTrue(back.engine().mode() == VimMode.NORMAL);
    }
}
