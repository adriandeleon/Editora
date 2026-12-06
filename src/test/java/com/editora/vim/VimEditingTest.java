package com.editora.vim;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.run;
import static com.editora.vim.VimEngineTest.vim;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Normal, visual, insert, replace and command-line mode against what Vim 9 does ({@code -u NONE}): search offsets,
 * scrolling, the visual operators, block inserts, increments, insert-mode editing keys, command-line editing and
 * history, registers, marks, macros and repeats, text objects and surround. Text with {@code |} at the caret before
 * and after.
 */
class VimEditingTest {

    private static String text(String marked, String keys) {
        return run(marked, keys).host().buffer.toString();
    }

    private static void type(VimEngineTest.Run r, String keys) {
        VimEngineTest.type(r.engine(), r.host(), keys);
    }

    private static int line(VimEngineTest.Run r) {
        return r.host().buffer.lineOf(r.host().caret());
    }

    // --- search ------------------------------------------------------------------------------------------------

    @Test
    void searchOffsetsLandBeforeAfterOrBelowTheMatch() {
        assertEquals("x fo|obar", vim("|x foobar", "/foo/e<CR>"), "e: on the last character of the match");
        assertEquals("x foo|bar", vim("|x foobar", "/foo/e+1<CR>"));
        assertEquals("x f|oobar", vim("|x foobar", "/foo/e-1<CR>"));
        assertEquals("x f|oobar", vim("|x foobar", "/foo/s+1<CR>"));
        assertEquals("x| foobar", vim("|x foobar", "/foo/b-1<CR>"));
        assertEquals("a\nfoo\n|b", vim("|a\nfoo\nb", "/foo/+1<CR>"));
        assertEquals("|a\nfoo\nb", vim("a\nfoo\n|b", "?foo?-1<CR>"));
        assertEquals("x fo|obar foobar", vim("|x foobar foobar", "/foo/e<CR>gg0n"), "n keeps the offset");
    }

    @Test
    void starAndHashSearchTheWordUnderTheCaret() {
        assertEquals("ab a |ab", vim("|ab a ab", "*"));
        assertEquals("|ab a ab", vim("ab a |ab", "#"));
        assertEquals("ab |abc ab", vim("|ab abc ab", "g*"), "g* matches inside words");
        assertEquals("ab abc |ab", vim("|ab abc ab", "*"), "* only whole words");
        assertEquals("ab |abc ab", vim("ab abc |ab", "g#"));
        assertEquals("(a) (|a)", vim("|(a) (a)", "*"), "no word under the caret: the next one after it");
    }

    @Test
    void searchHighlightWrapscanAndBadPatternsSaySo() {
        VimEngineTest.Run r = run("|a\nb", ":set hls<CR>/b<CR>");
        assertNotNull(r.host().highlight, "hlsearch highlights the match");
        r = run("a\n|b", ":set nows<CR>/a<CR>");
        assertEquals("error.searchHitBottom", r.host().lastMessage);
        r = run("|a\nb", ":set nows<CR>?b<CR>");
        assertEquals("error.searchHitTop", r.host().lastMessage);
        assertEquals("error.badPattern", run("|a", "/\\(<CR>").host().lastMessage);
        assertEquals("error.noPreviousPattern", run("|a", "n").host().lastMessage);
        assertEquals("info.wrappedBottom", run("x foo |foo", "/foo<CR>").host().lastMessage);
    }

    // --- scrolling ---------------------------------------------------------------------------------------------

    @Test
    void scrollKeysMoveTheCaretWithTheView() {
        StringBuilder many = new StringBuilder("|0");
        for (int i = 1; i < 60; i++) {
            many.append('\n').append(i);
        }
        VimEngineTest.Run r = run(many.toString(), "<C-d>");
        assertTrue(line(r) > 0, "<C-d> moves down half a page");
        type(r, "<C-u>");
        assertEquals(0, line(r));
        type(r, "<C-f>");
        assertTrue(line(r) > 0, "<C-f> a page");
        type(r, "<C-b>gg5<C-d>");
        assertEquals(5, line(r), "a count sets how many lines");
        type(r, "<C-e><C-y>zzztzbz<CR>z.z-");
        assertEquals(5, line(r), "scrolling the view leaves the caret's line");
        type(r, "G<C-d>");
        assertEquals(59, line(r), "at the end it stays");
        type(r, "gg<C-u>");
        assertEquals(0, line(r));
        type(r, "10zt");
        assertEquals(9, line(r), "a count picks the line");
    }

    // --- visual mode -------------------------------------------------------------------------------------------

    @Test
    void visualOperatorsActOnTheSelection() {
        assertEquals("|c", vim("|abc", "vld"));
        assertEquals("|", vim("|abc\n", "VD"));
        assertEquals("|b", vim("|a\nb", "vX"));
        assertEquals("abc\n|abc", vim("|abc", "vYp"));
        assertEquals("|ABc", vim("|abc", "vlU"));
        assertEquals("|abC", vim("|ABC", "vlu"));
        assertEquals("|aBC", vim("|Abc", "vll~"));
        assertEquals("|xxc", vim("|abc", "vlrx"));
        assertEquals("a| b", vim("|a\nb", "VjJ"), "J leaves the caret at the join");
        assertEquals("a|b", vim("|a\nb", "VjgJ"));
        assertEquals("|x\nb", vim("|abc\nb", "vllcx<Esc>"));
        assertEquals("|\nb", vim("|abc\nb", "VC<Esc>"));
        assertEquals("|c", vim("|abc", "vl<Esc>gvd"), "gv selects the last selection again");
        assertEquals("bc|a", vim("|abc", "vlyx$p"), "x overwrites the unnamed register before p");
        assertEquals("|abc", vim("|abc", "vlo<Esc>"), "o goes to the other end");
        assertEquals("|ab\ncd", vim("|ab\ncd", "<C-v>jlo<Esc>"));
        assertEquals("|ab\ncd\nef", vim("|ab\ncd\nef", "Vjo<Esc>"));
        assertEquals("one |wo", vim("|one two", "wv<C-c>x"), "<C-c> leaves visual mode like <Esc>");
    }

    @Test
    void aVisualPutReplacesTheSelectionWithTheRegister() {
        assertEquals("xx x|x", vim("|xx ab", "yiwwviwp"));
        assertEquals("1\n|1", vim("|1\n2", "yyjVp"));
        assertEquals("ab\n|ab", vim("|ab\nc", "yyjVP"));
    }

    @Test
    void blockModeInsertsAppendsChangesAndDeletesColumns() {
        assertEquals("xab\nxcd", text("|ab\ncd", "<C-v>jIx<Esc>"));
        assertEquals("abx\ncdx", text("|ab\ncd", "<C-v>j$Ax<Esc>"));
        assertEquals("axb\ncxd", text("|ab\ncd", "<C-v>jAx<Esc>"));
        assertEquals("b\nd", text("|ab\ncd", "<C-v>jd"));
        assertEquals("a\nc", text("|ab\ncd", "l<C-v>jD"));
        assertEquals("ax\ncx", text("|ab\ncd", "l<C-v>jCx<Esc>"));
        assertEquals("xb\nxd", text("|ab\ncd", "<C-v>jcx<Esc>"));
        assertEquals("ab\ncd", text("|ab\ncd", "<C-v>jy"), "a yank changes nothing");
        assertEquals("aab\nccd", text("|ab\ncd", "<C-v>jyP"));
        assertEquals("Ab\nCd", text("|ab\ncd", "<C-v>jU"));
        assertEquals("xb\nxd", text("|ab\ncd", "<C-v>jrx"));
        assertEquals("ab  x\ncd  x", text("|ab\ncd", "<C-v>j$A  x<Esc>"));
    }

    @Test
    void incrementsCountUpOnEveryLineOfTheSelection() {
        assertEquals("2\n2", text("|1\n1", "Vj<C-a>"));
        assertEquals("2\n3", text("|1\n1", "Vjg<C-a>"));
        assertEquals("0\n0", text("|1\n1", "Vj<C-x>"));
        assertEquals("a2\na2", text("|a1\na1", "<C-v>j$<C-a>"));
        assertEquals("x 6", text("|x 1", "5<C-a>"));
        assertEquals("x -1", text("|x 1", "2<C-x>"));
        assertEquals("0x1|0", vim("|0x0f", "<C-a>"));
        assertEquals("|no number", vim("|no number", "<C-a>"));
    }

    // --- insert and replace mode -------------------------------------------------------------------------------

    @Test
    void insertModeEditingKeysDeleteWordsLinesAndIndent() {
        assertEquals("one| ", vim("|", "ione two<C-w><Esc>"));
        assertEquals("", text("|", "ione two<C-u><Esc>"));
        VimEngineTest.Run r = run("|a", "i<C-t><Esc>");
        assertEquals(r.host().indentUnit() + "a", r.host().buffer.toString());
        type(r, "i<C-d><Esc>");
        assertEquals("a", r.host().buffer.toString());
        assertEquals("abab", text("|ab", "yiwA<C-r>\"<Esc>"));
        assertEquals("ab\n|ab", vim("|ab", "A<C-o>yy<C-o>p<Esc>"));
        assertEquals("ab", text("|ab", "A<BS><BS>ab<Esc>"));
    }

    @Test
    void replaceModeOverwritesAndBackspaceRestores() {
        assertEquals("xyc", text("|abc", "Rxy<Esc>"));
        assertEquals("abcxy", text("ab|c", "Rcxy<Esc>"), "past the end it appends");
        assertEquals("xbc", text("|abc", "Rxy<BS><Esc>"), "backspace puts back what was overwritten");
        assertEquals("xyx|y", vim("|abc", "2Rxy<Esc>"));
        assertEquals("x\n|\nb", vim("|a\nb", "Rx<CR><Esc>"), "<CR> splits the line, it replaces nothing");
        assertEquals("|abc", vim("|abc", "5rx"), "a count past the end of the line does nothing");
        assertEquals("\n|bc", vim("|abc", "r<CR>"));
    }

    @Test
    void caseOperatorsChangeTheTextTheyCover() {
        assertEquals("AB|C", vim("|abc", "~~~"));
        assertEquals("|ABC def", vim("|abc def", "g~w"));
        assertEquals("|ABC def", vim("|abc def", "gUiw"));
        assertEquals("|abc def", vim("|ABC def", "guu"));
    }

    // --- the command line --------------------------------------------------------------------------------------

    @Test
    void theCommandLineEditsWordsLinesAndRegisters() {
        assertEquals("1\n3", text("|1\n2\n3", ":2 junk<C-w>d<CR>"), "<C-w> deletes the word before");
        assertEquals("1\n3", text("|1\n2\n3", ":junk<C-u>2d<CR>"), "<C-u> deletes the line");
        assertEquals("1\n3", text("|1\n2\n3", ":2dd<BS><CR>"));
        assertEquals("abcbc", text("|abc", "yiw:s/a/<C-r>\"/<CR>"), "<C-r> puts a register in");
        assertEquals("3\n4", text("|1\n2\n3\n4", ":1d<CR>:<Up><CR>"), "<Up> brings back the last command");
        assertEquals("2\n3\n4", text("|1\n2\n3\n4", ":1d<CR>:<Up><Down><Esc>"), "<Esc> leaves without running");
        VimEngineTest.Run r = run("|1", ":<C-c>");
        assertEquals("1", r.host().buffer.toString());
        assertEquals(VimMode.NORMAL, r.engine().mode());
        r = run("|1", ":<BS>");
        assertEquals(VimMode.NORMAL, r.engine().mode(), "<BS> on an empty line leaves the command line");
    }

    @Test
    void atColonRepeatsTheLastCommandLine() {
        assertEquals("3\n4", text("|1\n2\n3\n4", ":1d<CR>@:"));
        assertEquals("4", text("|1\n2\n3\n4", ":1d<CR>2@:"));
        assertEquals("1", text("|1", "@:"), "none yet: nothing");
    }

    // --- registers and marks -------------------------------------------------------------------------------------

    @Test
    void numberedYankBlackHoleAndAppendRegisters() {
        assertEquals("3\n2\n|1", vim("|1\n2\n3", "dddd\"1p\"2p"), "deletes shift through 1 to 9");
        VimEngineTest.Run r = run("|a b", "\"_dwP");
        assertEquals("b", r.host().buffer.toString(), "the black hole keeps nothing");
        assertEquals("error.registerEmpty", r.host().lastMessage);
        assertEquals("a|a ", vim("|a b", "yiwwdiw\"0P"), "0 keeps the last yank through a delete");
        assertEquals("aa|abc", vim("|abc", "\"ayl\"Ayl\"ap"), "an upper-case name appends");
    }

    @Test
    void marksAndJumpsGoBack() {
        assertEquals("\nb\n|", vim("|a\nb\nc", "majjmb'aD`bx"));
        assertEquals("\nb\n|", vim("|a\nb\nc", "Gggx``x"), "`` goes back to before the jump");
    }

    // --- macros and repeats --------------------------------------------------------------------------------------

    @Test
    void macrosRecordReplayAppendAndRepeat() {
        assertEquals("xa\nxb\nxc", text("|a\nb\nc", "qaIx<Esc>jq2@a"));
        assertEquals("xa\nxb\nxc", text("|a\nb\nc", "qaIx<Esc>jq@a@@"));
        assertEquals("xa\n|xby", vim("|a\nb", "qaIx<Esc>jqqAAy<Esc>q@a"), "qA appends; a failing j ends the replay");
        assertEquals("a", text("|a", "@z"), "an empty register: nothing");
        assertEquals("|a\nb", vim("|a\nb", "qaq@a"), "an empty recording replays nothing");
        VimEngineTest.Run r = run("|a", "qa");
        assertEquals('a', r.engine().recordingRegister());
        type(r, "q");
        assertEquals(0, r.engine().recordingRegister());
    }

    @Test
    void dotRepeatsTheLastChangeWithItsCountOrANewOne() {
        assertEquals("d", text("|a\nb\nc\nd", "dd2."));
        assertEquals("", text("|abcdef", "2x2.2."));
        assertEquals("|xxa", vim("|a", "ix<Esc>."));
        assertEquals("a", text("|a", "."), "nothing to repeat");
        assertEquals("a\n|\nc", vim("|a\nb\nc", ":2<CR>:norm 2x<CR>"));
    }

    // --- text objects ------------------------------------------------------------------------------------------

    @Test
    void tagPairQuoteAndParagraphObjects() {
        assertEquals("<a></a>", text("<a>x|y</a>", "dit"));
        assertEquals("", text("<a>x|y</a>", "dat"));
        assertEquals("<a><b></b></a>", text("<a><b>x|y</b></a>", "dit"));
        assertEquals("<a></a>", text("<a><b>x|y</b></a>", "d2it"));
        assertEquals("f()", text("f(a, |b)", "di("));
        assertEquals("f", text("f(a, |b)", "da("));
        assertEquals("[]", text("[a|b]", "di["));
        assertEquals("{}", text("{a|b}", "diB"));
        assertEquals("<>", text("<a|b>", "di<"));
        assertEquals("x |y", vim("x |abc y", "daw"));
        assertEquals("x | y", vim("x |abc y", "diw"));
        assertEquals("x |y", vim("x |a.b y", "daW"));
        assertEquals("\"\"", text("\"a|b\"", "di\""));
        assertEquals("|x", vim("x '|a'", "da'"));
        assertEquals("``", text("`a|b`", "di`"));
        assertEquals("a\n\n|\nc", vim("a\n\n|b\n\nc", "dip"));
        assertEquals("a\n\n|c", vim("a\n\n|b\n\nc", "dap"));
    }

    // --- surround ------------------------------------------------------------------------------------------------

    @Test
    void surroundAddsChangesAndDeletesTagsAndPairs() {
        assertEquals("|[ a ]", vim("(|a)", ":set surround<CR>cs(["), "an opening bracket adds spaces");
        assertEquals("|[a]", vim("(|a)", ":set surround<CR>cs(]"));
        assertEquals("a", text("(|a)", ":set surround<CR>ds("));
        assertEquals("a", text("<b>|a</b>", ":set surround<CR>dst"));
        assertEquals("<i>a</i>", text("<b>|a</b>", ":set surround<CR>cst<i>"));
        assertEquals("'a'", text("\"|a\"", ":set surround<CR>cs\"'"));
        assertEquals("(a)", text("|a", ":set surround<CR>ysiw)"));
        assertEquals("|( a )", vim("|a", ":set surround<CR>ysiw("));
        assertEquals("<em>a</em>", text("|a", ":set surround<CR>ysiw<em>"));
        assertEquals("|[a b]", vim("|a b", ":set surround<CR>yss]"));
        assertEquals("|*a*", vim("|a", ":set surround<CR>viwS*"));
    }

    // --- files, folds and windows --------------------------------------------------------------------------------

    @Test
    void gfOpensThePathUnderTheCaret() {
        assertEquals("src/a.txt", run("see |src/a.txt: here", "gf").host().opened);
        assertEquals("error.noFileName", run("|   ", "gf").host().lastMessage);
    }

    @Test
    void foldAndWindowKeysRunTheEditorsCommands() {
        assertTrue(run("|a", "zo").host().commands.contains("view.unfold"));
        assertTrue(run("|a", "zc").host().commands.contains("view.fold"));
        assertTrue(run("|a", "za").host().commands.contains("view.toggleFold"));
        assertFalse(run("|a\nb", "<C-w>s").host().windows.isEmpty(), "<C-w> keys go to the window");
        assertFalse(run("|a", "<C-w>v").host().windows.isEmpty());
    }
}
