package com.editora.vim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.run;
import static com.editora.vim.VimEngineTest.vim;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Normal-mode actions one by one: the edits ({@code x}, {@code s}, {@code C}, {@code r}, {@code ~}, {@code J}), the
 * ones that hand over to the editor (folds, scrolling, LSP, buffers, windows) and what each does in a read-only
 * document. The text after is what Vim 9 leaves; the editor commands are the ids the host was asked to run.
 */
class VimNormalActionsTest {

    private static List<String> commands(String marked, String keys) {
        return run(marked, keys).host().commands;
    }

    /** Runs {@code keys} in a read-only document and returns the run. */
    private static VimEngineTest.Run readOnly(String marked, String keys) {
        FakeVimHost host = new FakeVimHost(marked);
        host.editable = false;
        VimEngine engine = new VimEngine(new VimRegisters(), new VimOptions());
        engine.attach(host);
        host.buffer.onEdit(e -> engine.edited(e.position(), e.line(), e.col(), e.removed(), e.inserted()));
        VimEngineTest.type(engine, host, keys);
        return new VimEngineTest.Run(engine, host);
    }

    // --- edits -------------------------------------------------------------------------------------------------

    @Test
    void deleteCharactersUnderAndBeforeTheCaret() {
        assertEquals("a|d", vim("a|bcd", "2x"));
        assertEquals("|", vim("|", "x"), "an empty line: nothing to delete");
        assertEquals("|abc", vim("|abc", "X"), "column 0: nothing before the caret");
        assertEquals("|cd", vim("ab|cd", "5X"), "a count past the line start stops there");
        assertEquals("a|c", vim("a|bc", "<Del>"));
    }

    @Test
    void substituteAndChangeToEndEnterInsertMode() {
        VimEngineTest.Run s = run("a|bcd", "2sX<Esc>");
        assertEquals("a|Xd", s.host().marked());
        assertEquals("a\n|X\nc", vim("a\n|b\nc", "SX<Esc>"));
        assertEquals("a\n|X\nd", vim("a\n|b\nc\nd", "2SX<Esc>"));
        assertEquals("a|X\nd", vim("a|bc\nd", "CX<Esc>"));
        assertEquals("|a\nd", vim("a|bc\nd", "D"));
        assertEquals("|a\ne", vim("a|bc\nd\ne", "2D"), "2D also deletes the whole next line");
    }

    @Test
    void yankLinesThenPutAfterOrBeforeMovingTheCaretPastIt() {
        assertEquals("1\n2\n1\n2\n|3", vim("|1\n2\n3", "2Yjgp"), "gp leaves the caret on the line after the put");
        assertEquals("1\n1\n|2", vim("|1\n2", "YjgP"), "gP leaves it on the line it put before");
    }

    @Test
    void joinNeedsALineBelow() {
        assertEquals("a\n|b", vim("a\n|b", "J"), "the last line: nothing to join");
        assertEquals("a|b", vim("|a\nb", "gJ"), "gJ joins without a space");
        assertEquals("a b| c", vim("|a\nb\nc", "3J"));
    }

    @Test
    void replaceCharactersNeedsThatManyOnTheLine() {
        assertEquals("|ab", vim("|ab", "3rx"), "fewer than three characters: nothing replaced");
        assertEquals("x|xc", vim("|abc", "2rx"));
        assertEquals("|", vim("|", "rx"), "an empty line: nothing to replace");
        assertEquals("a\n|c", vim("a|bc", "r<CR>"), "r Enter breaks the line");
    }

    @Test
    void replaceModeOverwritesThenEscapes() {
        VimEngineTest.Run r = run("|abc", "R");
        assertEquals(VimMode.REPLACE, r.engine().mode());
        VimEngineTest.type(r.engine(), r.host(), "xy<Esc>");
        assertEquals("x|yc", r.host().marked());
    }

    @Test
    void tildeTogglesCaseAndMovesOn() {
        assertEquals("AbC|d", vim("|aBcd", "3~"));
        assertEquals("|", vim("|", "~"), "an empty line: nothing to toggle");
    }

    @Test
    void undoAndRedoTakeACount() {
        VimEngineTest.Run r = run("|abc", "xxx2u");
        assertEquals("bc", r.host().buffer.toString(), "two of the three deletions undone");
        VimEngineTest.type(r.engine(), r.host(), "<C-r>");
        assertEquals("c", r.host().buffer.toString());
        VimEngineTest.type(r.engine(), r.host(), "2u2<C-r>");
        assertEquals("c", r.host().buffer.toString());
    }

    @Test
    void insertCommandsStartWhereTheirLetterSays() {
        assertEquals("  |Xab", vim("  a|b", "IX<Esc>"));
        assertEquals("|X  ab", vim("  a|b", "gIX<Esc>"));
        assertEquals("ab|X", vim("|ab", "AX<Esc>"));
        assertEquals("|X", vim("|", "aX<Esc>"), "a on an empty line inserts where the caret is");
    }

    @Test
    void giWithoutAnInsertYetInsertsAtTheCaret() {
        assertEquals("a|Xb", vim("a|b", "giX<Esc>"));
    }

    @Test
    void giInsertsWhereInsertModeWasLeft() {
        assertEquals("abQ|X\ncd", vim("a|b\ncd", "AQ<Esc>jgiX<Esc>"));
    }

    @Test
    void openLineAboveAndBelow() {
        assertEquals("a\n|X\nb", vim("|a\nb", "oX<Esc>"));
        assertEquals("|X\na\nb", vim("|a\nb", "OX<Esc>"));
    }

    @Test
    void aReadOnlyDocumentRefusesEveryEdit() {
        for (String keys : List.of(
                "x", "dd", "p", "J", "rx", "R", "~", "i", "a", "o", "O", "<C-a>", "ds(", "cs([", ".", "s", "S", "C")) {
            VimEngineTest.Run r = readOnly("(|a1)\nb", keys);
            assertEquals("(a1)\nb", r.host().buffer.toString(), keys + " edits nothing");
            assertEquals(VimMode.NORMAL, r.engine().mode(), keys + " stays in normal mode");
        }
        VimEngineTest.Run r = readOnly("(|a1)\nb", "J");
        assertEquals("error.readOnly", r.host().lastMessage);
        VimEngineTest.Run y = readOnly("|ab\nc", "yyjp");
        assertEquals("ab\nc", y.host().buffer.toString(), "yank works; put does not");
        assertEquals("ab\n", y.engine().registers().get('"').text());
    }

    @Test
    void incrementAndDecrementTheNumberAtOrAfterTheCaret() {
        assertEquals("x 1|3", vim("|x 10", "3<C-a>"));
        assertEquals("x |8", vim("|x 10", "2<C-x>"));
        assertEquals("|x y", vim("|x y", "<C-a>"), "no number: nothing changes");
    }

    // --- marks, macros, the command line ------------------------------------------------------------------------

    @Test
    void marksAcceptLettersAndTheSpecialMarksOnly() {
        assertEquals("a\n|b\nc", vim("a\n|b\nc", "m[G`["));
        assertEquals("a\n|b\nc", vim("a\n|b\nc", "m'G''"), "m' sets the previous-context mark");
        assertEquals("a\nb\n|c", vim("a\n|b\nc", "m1G`1"), "a digit is no mark: ` goes nowhere");
    }

    @Test
    void recordingTakesALetterADigitOrQuote() {
        VimEngineTest.Run r = run("|a", "q1");
        assertEquals('1', r.engine().recordingRegister());
        VimEngineTest.type(r.engine(), r.host(), "xq");
        assertEquals(0, r.engine().recordingRegister());
        assertEquals("x", r.engine().registers().get('1').text());
        assertEquals(0, run("|a", "q-").engine().recordingRegister(), "- is no register to record into");
        assertEquals('"', run("|a", "q\"").engine().recordingRegister());
    }

    @Test
    void colonWithACountPrefillsTheRange() {
        VimEngineTest.Run one = run("|a\nb\nc", "1:");
        assertEquals(":.", one.engine().commandLine());
        assertEquals(2, one.engine().commandLineCaret());
        VimEngineTest.Run three = run("|a\nb\nc", "3:");
        assertEquals(":.,.+2", three.engine().commandLine());
        VimEngineTest.type(three.engine(), three.host(), "d<CR>");
        assertEquals("", three.host().buffer.toString());
        assertEquals("", three.engine().commandLine(), "no command line in normal mode");
        assertEquals(0, three.engine().commandLineCaret());
    }

    // --- handed to the editor ------------------------------------------------------------------------------------

    @Test
    void foldKeysRunTheEditorsFoldCommands() {
        assertEquals(
                List.of(
                        "view.unfold",
                        "view.unfold",
                        "view.fold",
                        "view.fold",
                        "view.toggleFold",
                        "view.toggleFold",
                        "view.unfoldAll",
                        "view.foldAll"),
                commands("|a", "zozOzczCzazAzRzM"));
    }

    @Test
    void scrollKeysMoveTheCaretToTheTargetLine() {
        String lines = "l0\nl1\nl2\nl3\nl4\nl5\nl6\nl7\nl8\nl9";
        VimEngineTest.Run zt = run("|" + lines, "5zt");
        assertEquals(zt.host().buffer.lineStart(4), zt.host().caret, "a count goes to that line");
        assertEquals(0, run("|" + lines, "zz").host().caret, "zz alone leaves the caret");
        VimEngineTest.Run dot = run("  x\n|y", "kz.");
        assertEquals(2, dot.host().caret, "z. puts the caret on the first non-blank");
        VimEngineTest.Run minus = run("  x\n|y", "kz-");
        assertEquals(2, minus.host().caret);
        VimEngineTest.Run zb = run("  x\n|y", "kzb");
        assertEquals(0, zb.host().caret, "zb keeps the column");
    }

    @Test
    void halfPageAndPageKeysStopAtTheEnds() {
        String lines = "l0\nl1\nl2\nl3\nl4\nl5\nl6\nl7\nl8\nl9";
        VimEngineTest.Run down = run("|" + lines, "<C-d>");
        assertEquals(4, down.host().buffer.lineOf(down.host().caret), "half of the nine visible lines");
        VimEngineTest.Run counted = run("|" + lines, "2<C-d>");
        assertEquals(2, counted.host().buffer.lineOf(counted.host().caret));
        VimEngineTest.Run top = run("|" + lines, "<C-u>");
        assertEquals(0, top.host().caret, "the first line: <C-u> does nothing");
        VimEngineTest.Run bottom = run(lines.replace("l9", "|l9"), "<C-d>");
        assertEquals(9, bottom.host().buffer.lineOf(bottom.host().caret), "the last line: <C-d> does nothing");
        VimEngineTest.Run up = run(lines.replace("l9", "|l9"), "<C-u>");
        assertEquals(5, up.host().buffer.lineOf(up.host().caret));
        VimEngineTest.Run page = run("|" + lines, "<C-f>");
        assertEquals(8, page.host().buffer.lineOf(page.host().caret));
        VimEngineTest.Run back = run(lines.replace("l9", "|l9"), "<C-b>");
        assertEquals(1, back.host().buffer.lineOf(back.host().caret));
        VimEngineTest.Run e = run("|" + lines, "<C-e><C-y>");
        assertEquals(0, e.host().caret, "scrolling the view a line leaves the caret");
    }

    @Test
    void jumpAndLanguageKeysRunTheEditorsCommands() {
        assertEquals(List.of("nav.back", "nav.back"), commands("|a", "2<C-o>"));
        assertEquals(List.of("nav.forward", "nav.forward"), commands("|a", "<Tab><C-i>"));
        assertEquals(
                List.of(
                        "lsp.gotoDefinition",
                        "lsp.gotoDefinition",
                        "lsp.hover",
                        "lsp.hover",
                        "lsp.findReferences",
                        "lsp.rename",
                        "lsp.previousProblem",
                        "lsp.nextProblem",
                        "buffer.next",
                        "buffer.previous"),
                commands("|a", "gdgDKghgrgR[d]dgtgT"));
    }

    @Test
    void windowKeysGoToTheHostAndControlFormsAreTheLetter() {
        VimEngineTest.Run r = run("|a", "<C-w>v<C-w><C-s><C-w>w");
        assertEquals(List.of("v", "s", "w"), r.host().windows);
    }

    @Test
    void windowKeysTheHostCannotDoSaySo() {
        FakeVimHost host = new FakeVimHost("|a");
        host.windowsWork = false;
        VimEngine engine = new VimEngine(new VimRegisters(), new VimOptions());
        engine.attach(host);
        VimEngineTest.type(engine, host, "<C-w>v");
        assertEquals("error.notSupported", host.lastMessage);
    }

    @Test
    void gfOpensThePathUnderTheCaret() {
        VimEngineTest.Run r = run("see |src/Main.java:.", "gf");
        assertEquals("src/Main.java", r.host().opened, "a trailing colon and full stop are not the path");
        VimEngineTest.Run missing = run("|nowhere.txt", "");
        missing.host().opens = false;
        VimEngineTest.type(missing.engine(), missing.host(), "gf");
        assertEquals("nowhere.txt", missing.host().opened);
        assertEquals("error.noFileName", missing.host().lastMessage, "the editor could not open it");
        VimEngineTest.Run none = run("|   ", "gf");
        assertNull(none.host().opened);
        assertEquals("error.noFileName", none.host().lastMessage);
        VimEngineTest.Run before = run("open |(a/b.txt)", "gf");
        assertEquals("open (a/b.txt)", before.host().buffer.toString());
    }

    @Test
    void zzAndZqAndAmpersandRunTheirExCommands() {
        assertEquals(List.of("file.save", "buffer.close"), commands("|a", "ZZ"));
        assertEquals(List.of("buffer.close"), commands("|a", "ZQ"));
        assertEquals("b a\nb a", run("|a a\na a", ":s/a/b/<CR>j&").host().buffer.toString());
        assertEquals(
                "b b\nb a", run("|a a\na a", ":s/a/b/<CR>g&").host().buffer.toString(), "g& is :%s//~/& on every line");
    }

    @Test
    void ctrlGSaysWhereTheCaretIs() {
        VimEngineTest.Run r = run("a\n|b", "<C-g>");
        assertEquals("info.position", r.host().lastMessage);
        assertFalse(r.host().lastMessageError);
    }
}
