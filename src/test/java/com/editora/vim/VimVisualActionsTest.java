package com.editora.vim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.run;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Visual-mode commands on each kind of selection (characters, lines, a block): switching kinds, the operators and
 * their line forms ({@code D}, {@code X}, {@code Y}, {@code C}, {@code S}, {@code R}), {@code r}, {@code J},
 * {@code p}, increments and the ones handed to the editor. The text after is what Vim 9 leaves.
 */
class VimVisualActionsTest {

    private static String text(String marked, String keys) {
        return run(marked, keys).host().buffer.toString();
    }

    @Test
    void typingTheSameKindAgainLeavesAndAnotherKindSwitches() {
        VimEngineTest.Run r = run("|ab\ncd", "vV");
        assertEquals(VimMode.VISUAL_LINE, r.engine().mode());
        VimEngineTest.type(r.engine(), r.host(), "<C-v>");
        assertEquals(VimMode.VISUAL_BLOCK, r.engine().mode());
        VimEngineTest.type(r.engine(), r.host(), "v");
        assertEquals(VimMode.VISUAL, r.engine().mode());
        VimEngineTest.type(r.engine(), r.host(), "v");
        assertEquals(VimMode.NORMAL, r.engine().mode());
        assertEquals(VimMode.NORMAL, run("|ab", "VV").engine().mode());
        assertEquals(VimMode.NORMAL, run("|ab", "<C-v><C-v>").engine().mode());
        assertEquals(VimMode.NORMAL, run("|ab", "v<C-c>").engine().mode());
    }

    @Test
    void oSwapsTheEndsOfTheSelection() {
        assertEquals("a", text("ab|cd", "vlohd"), "o goes to the other end, h grows the selection there");
        assertEquals("a", text("ab|cd", "vlOhd"));
    }

    @Test
    void gvInVisualModeSwapsWithThePreviousSelection() {
        VimEngineTest.Run r = run("|abcd", "vl<Esc>$vgv");
        assertEquals(VimMode.VISUAL, r.engine().mode());
        VimEngineTest.type(r.engine(), r.host(), "d");
        assertEquals("cd", r.host().buffer.toString(), "gv brought back the first selection");
        assertEquals(VimMode.NORMAL, run("|ab", "gv").engine().mode(), "no selection yet: gv does nothing");
    }

    @Test
    void lineFormsOfTheOperatorsTakeWholeLines() {
        assertEquals("c", text("a|b\nc", "vD"));
        assertEquals("c", text("a|b\nc", "vX"));
        assertEquals("ab\nc\nab\nc", text("a|b\nc", "vjYGp"));
        VimEngineTest.Run change = run("a|b\nc", "vCx<Esc>");
        assertEquals("x\nc", change.host().buffer.toString());
        assertEquals("x\nc", text("a|b\nc", "vRx<Esc>"));
        assertEquals("(ab)\nc", text("|ab\nc", "lvhS)"), "S in visual mode surrounds the selection");
    }

    @Test
    void blockFormsOfDAndCGoToTheEndOfEveryLine() {
        assertEquals("a\nd", text("a|bc\ndef", "<C-v>jD"));
        assertEquals("ax\ndx", text("a|bc\ndef", "<C-v>jCx<Esc>"));
        assertEquals("ac\ndf", text("a|bc\ndef", "<C-v>jd"));
        assertEquals("ac\ndf", text("a|bc\ndef", "<C-v>jX"), "X on a block deletes the block, as Vim's");
        assertEquals("abc\ndef\nb\ne", text("a|bc\ndef", "<C-v>jYGo<Esc>p"), "Y on a block yanks the block");
    }

    @Test
    void insertAndAppendOnCharacterAndLineSelections() {
        assertEquals("aXbc", text("a|bc", "vlIX<Esc>"));
        assertEquals("abcX", text("a|bc", "vlAX<Esc>"));
        assertEquals("  Xab\ncd", text("  a|b\ncd", "VIX<Esc>"));
        assertEquals("ab\ncdX", text("a|b\ncd", "VjAX<Esc>"));
    }

    @Test
    void blockInsertPutsTheTextOnEveryLine() {
        assertEquals("Xab\nXcd", text("|ab\ncd", "<C-v>jIX<Esc>"));
        assertEquals("aXb\ncXd", text("|ab\ncd", "<C-v>jAX<Esc>"));
    }

    @Test
    void shiftCommentAndCaseOperatorsActOnTheSelection() {
        VimEngineTest.Run shift = run("|a\nb", "Vj>");
        String unit = shift.host().indentUnit();
        assertEquals(unit + "a\n" + unit + "b", shift.host().buffer.toString());
        assertEquals("a\nb", text(unit + "|a\n" + unit + "b", "Vj<"));
        assertEquals("ABc", text("|abc", "vlgU"));
        assertEquals("aBC", text("a|bc", "vlU"));
        assertEquals("Abc", text("A|BC", "vlu"));
        assertEquals("abC", text("a|Bc", "vl~"));
        assertEquals("ABc", text("A|bC", "vlg~"));
        assertEquals("AbC", text("A|BC", "vgu"));
        assertEquals(List.of("edit.toggleComment"), run("|a", "Vgc").host().commands);
    }

    @Test
    void joinJoinsTheSelectedLinesOrAtLeastTwo() {
        assertEquals("a b c", text("|a\nb\nc", "VjjJ"));
        assertEquals("ab\nc", text("|a\nb\nc", "vgJ"), "one line selected: still joins two");
        assertEquals("a b\nc", text("|a\nb\nc", "vjJ"));
    }

    @Test
    void replaceFillsTheSelectionKeepingLineBreaks() {
        assertEquals("xx\nxc", text("|ab\nbc", "vjrx"));
        assertEquals("xx\nxx\nc", text("|ab\nbc\nc", "Vjrx"));
        assertEquals("xb\nxd", text("|ab\ncd", "<C-v>jrx"));
    }

    @Test
    void putReplacesLinesCharactersAndBlocks() {
        assertEquals("z\nz\nc", text("|z\na\nc", "yyjVp"));
        assertEquals("z\na\nz", text("|z\na\nc", "yyjjVp"), "the last line replaced");
        assertEquals("z", text("|z", "yyVp"), "the only line replaced");
        assertEquals("z\n\nz\nb", text("|z\nab", "yyjvp"), "a line put over characters splits the line");
        assertEquals("xy\nxyb\nd", text("|xy\nab\ncd", "yiwjj<C-v>kp"), "at the block's top-left corner");
        assertEquals("ab ab", text("|ab cd", "yiwwviwp"));
        assertEquals("error.registerEmpty", run("|a", "v\"qp").host().lastMessage);
    }

    @Test
    void pPutsTheReplacedTextInTheUnnamedRegisterAndPDoesNot() {
        assertEquals("cdab ab", text("|ab cd", "yiwwviwp0P"), "p: the replaced word is in the unnamed register");
        assertEquals("abab ab", text("|ab cd", "yiwwviwP0P"), "P: the register is kept");
    }

    @Test
    void colonOnASelectionPrefillsItsRange() {
        VimEngineTest.Run r = run("|a\nb\nc", "Vj:");
        assertEquals(":'<,'>", r.engine().commandLine());
        VimEngineTest.type(r.engine(), r.host(), "d<CR>");
        assertEquals("c", r.host().buffer.toString());
    }

    @Test
    void incrementsOnLinesAndProgressively() {
        assertEquals("2\n2\n2", text("|1\n1\n1", "Vjj<C-a>"));
        assertEquals("0\n0", text("|1\n1", "vj<C-x>"));
        assertEquals("2\n3\nx\n4", text("|1\n1\nx\n1", "Vjjjg<C-a>"));
        assertEquals("0\n-1", text("|1\n1", "Vjg<C-x>"));
    }

    @Test
    void foldsAndLanguageKeysInVisualMode() {
        VimEngineTest.Run zf = run("|a\nb\nc", "Vjzf");
        assertEquals(List.of("view.createFoldFromSelection"), zf.host().commands);
        assertEquals(VimMode.NORMAL, zf.engine().mode());
        assertEquals(
                List.of("view.unfold", "view.fold", "view.toggleFold"),
                run("|a", "vzozcza").host().commands);
        VimEngineTest.Run gd = run("|a", "vgd");
        assertEquals(List.of("lsp.gotoDefinition"), gd.host().commands);
        assertEquals(VimMode.NORMAL, gd.engine().mode());
        VimEngineTest.Run k = run("|a", "vK");
        assertEquals(List.of("lsp.hover"), k.host().commands);
        assertEquals(VimMode.VISUAL, k.engine().mode(), "hover keeps the selection");
    }

    @Test
    void textObjectsGrowTheSelection() {
        assertEquals("a  b", text("a (x|y) b", "va(d"));
        assertEquals("a\n\n\nc", text("a\n\n|b\n\nc", "vipd"));
        assertEquals("a\n\n\nc", text("a\n\n|b\nb\n\nc", "vipd"), "the paragraph's two lines");
        assertEquals("a\n\nc", text("a\n\n|b\n\nc", "vapd"), "with the blank line after it");
    }
}
