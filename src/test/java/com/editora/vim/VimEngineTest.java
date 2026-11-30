package com.editora.vim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The engine against a string: text with {@code |} at the caret, keys in Vim notation, and the text and caret
 * after. The expectations are what Vim 9 / Neovim 0.10 do with {@code -u NONE}.
 */
class VimEngineTest {

    /** Runs {@code keys} on {@code marked} the way the editor delivers them, and returns the result marked. */
    static String vim(String marked, String keys) {
        return run(marked, keys).host.marked();
    }

    record Run(VimEngine engine, FakeVimHost host) {}

    static Run run(String marked, String keys) {
        FakeVimHost host = new FakeVimHost(marked);
        VimEngine engine = new VimEngine(new VimRegisters(), new VimOptions());
        engine.attach(host);
        host.buffer.onEdit(e -> engine.edited(e.position(), e.line(), e.col(), e.removed(), e.inserted()));
        type(engine, host, keys);
        return new Run(engine, host);
    }

    /** Delivers keys as the editor would: in insert mode, printable keys and editing keys are typed by the editor. */
    static void type(VimEngine engine, FakeVimHost host, String keys) {
        for (String key : VimKeys.parse(keys)) {
            boolean editorKey = VimKeys.printable(key)
                    || List.of(VimKeys.BS, VimKeys.CR, VimKeys.TAB, VimKeys.LEFT, VimKeys.RIGHT)
                            .contains(key);
            if (engine.mode() == VimMode.INSERT && !engine.wantsTyping() && editorKey) {
                if (VimKeys.printable(key)) {
                    if (!engine.insertTyped(host, key)) {
                        host.editorTypes(key); // the editor types it; a completed insert mapping took it instead
                    }
                } else {
                    host.editorTypes(key);
                    engine.typedKey(key);
                }
                continue;
            }
            if (!engine.key(host, key)) {
                host.editorTypes(key);
                engine.typedKey(key);
            }
        }
    }

    // --- motions -------------------------------------------------------------------------------------------------

    @Test
    void anExCommandThatFailsSaysSoAndNeverThrows() {
        Run r = run("|a\nb", ":d 99999999999<CR>");
        assertEquals("|", r.host().marked(), "a count past the end: to the last line, clamped, not an overflow");
        Run m = run("|only", ":m0<CR>");
        assertEquals("|only", m.host().marked(), ":m0 on a one-line buffer: nothing to move, no exception");
        Run s = run("|(foo)", ":s/(foo)/\\1/<CR>");
        assertEquals("|", s.host().marked(), "a group that is not there is empty, as in Vim");
    }

    @Test
    void substituteConfirmAsksAndCannotRunUnderGlobal() {
        Run r = run("|a a\nb", ":s/a/X/gc<CR>");
        assertEquals("X", r.engine().confirmPrompt(), "the question names the replacement");
        type(r.engine(), r.host(), "n");
        assertEquals("a |a\nb", r.host().marked(), "on to the next match");
        type(r.engine(), r.host(), "y");
        assertEquals(null, r.engine().confirmPrompt(), "the last match answered: done");
        assertEquals("|a X\nb", r.host().marked());
        Run g = run("|a\na", ":g/a/s//b/c<CR>");
        assertEquals("error.notSupported", g.host().lastMessage, "no question can be asked at each :g line");
        assertEquals("a\na", g.host().buffer.toString(), "nothing replaced");
    }

    /**
     * A {@code :s///c} question belongs to the document it was asked in: after a tab switch the next keys replaced text
     * in the other document at the first one's offsets, a read-only one too (core editor review 2026-11-29).
     */
    @Test
    void substituteConfirmEndsWhenAnotherDocumentTakesTheKeyboard() {
        Run r = run("|foo foo", ":s/foo/bar/gc<CR>");
        assertEquals("bar", r.engine().confirmPrompt());
        FakeVimHost other = new FakeVimHost("|xxxxxxxxx foo");
        other.editable = false;
        r.engine().attach(other);
        assertEquals(null, r.engine().confirmPrompt(), "the question went with its document");
        type(r.engine(), other, "y");
        assertEquals("xxxxxxxxx foo", other.buffer.toString());

        Run ro = run("|foo", ":s/foo/bar/c<CR>");
        ro.host().editable = false; // made read-only while the question was up
        type(ro.engine(), ro.host(), "y");
        assertEquals("foo", ro.host().buffer.toString(), "a read-only document is never changed");
    }

    /** The line changed under the question: {@code y} replaces the match where it now is (review 2026-11-29). */
    @Test
    void substituteConfirmReplacesTheMatchWhereItIsNow() {
        Run r = run("|abc foo def", ":s/foo/bar/c<CR>");
        r.host().buffer.replace(0, 0, "ZZ"); // a paste, a format, the other view
        type(r.engine(), r.host(), "y");
        assertEquals("ZZabc bar def", r.host().buffer.toString());
    }

    /** Vim off within the mapping timeout: the wait is dropped, not run against the buffer (review 2026-11-29). */
    @Test
    void resetDropsAHalfTypedMappingAndItsTimeout() {
        FakeVimHost host = new FakeVimHost("|one two");
        VimEngine engine = new VimEngine(new VimRegisters(), new VimOptions());
        VimMappings maps = new VimMappings();
        maps.map(java.util.EnumSet.of(VimMappings.MapMode.NORMAL), ",d", "dw", true, "t");
        maps.map(java.util.EnumSet.of(VimMappings.MapMode.NORMAL), ",dd", "dd", true, "t");
        engine.setMappings(maps);
        engine.attach(host);
        type(engine, host, ",d");
        assertEquals(List.of(",", "d"), engine.mapPendingKeys(), "waiting for ,dd");
        engine.reset(host);
        assertTrue(engine.mapPendingKeys().isEmpty());
        host.fireTimers();
        assertEquals("one two", host.buffer.toString(), "the timeout ran nothing");
    }

    @Test
    void classifyTellsAWholeCommandFromAHalfTypedOneWithoutRunningIt() {
        VimEngine e = new VimEngine(new VimRegisters(), new VimOptions());
        assertEquals(VimEngine.Typed.MORE, e.classify(List.of("d")));
        assertEquals(VimEngine.Typed.MORE, e.classify(List.of("2", "\"", "a")));
        assertEquals(VimEngine.Typed.EACH_CARET, e.classify(List.of("d", "w")));
        assertEquals(VimEngine.Typed.EACH_CARET, e.classify(List.of("2", "\"", "a", "y", "y")));
        assertEquals(VimEngine.Typed.EACH_CARET, e.classify(List.of("y", "s", "i", "w", ")")), "surround");
        assertEquals(VimEngine.Typed.EACH_CARET, e.classify(List.of(".")));
        assertEquals(VimEngine.Typed.ONCE, e.classify(List.of("v")));
        assertEquals(VimEngine.Typed.ONCE, e.classify(List.of(":")));
        assertEquals(VimEngine.Typed.ONCE, e.classify(List.of("u")));
        assertEquals(VimEngine.Typed.INVALID, e.classify(List.of("d", VimKeys.ESC)));
        VimMappings maps = new VimMappings();
        maps.map(java.util.EnumSet.of(VimMappings.MapMode.NORMAL), ",dd", "dd", true, "t");
        e.setMappings(maps);
        assertEquals(VimEngine.Typed.MORE, e.classify(List.of(",")), "a mapping's start waits");
        assertEquals(VimEngine.Typed.EACH_CARET, e.classify(List.of(",", "d", "d")));
    }

    @Test
    void wordMotionsFollowVimsCharacterClasses() {
        assertEquals("foo.|bar baz", vim("|foo.bar baz", "ww"));
        assertEquals("foo.bar |baz", vim("|foo.bar baz", "W"));
        assertEquals("fo|o.bar", vim("|foo.bar", "e"));
        assertEquals("foo.ba|r", vim("|foo.bar", "E"));
        assertEquals("foo |bar", vim("foo ba|r", "b"));
        assertEquals("fo|o bar", vim("foo ba|r", "ge"));
        assertEquals("foo\n|bar", vim("fo|o\nbar", "w"));
        assertEquals("a\n|\nb", vim("|a\n\nb", "w"), "an empty line is a word");
        assertEquals("abc de|f", vim("abc de|f", "w"), "w on the last word of the file stays put");
    }

    @Test
    void lineMotions() {
        assertEquals("  |abc", vim("  ab|c", "^"));
        assertEquals("|  abc", vim("  ab|c", "0"));
        assertEquals("  ab|c", vim("|  abc", "$"));
        assertEquals("a\nb\n|c", vim("|a\nb\nc", "G"));
        assertEquals("a\n|b\nc", vim("a\nb\n|c", "2G"));
        assertEquals("|a\nb\nc", vim("a\nb\n|c", "gg"));
        assertEquals("a\n  |b", vim("|a\n  b", "+"));
    }

    @Test
    void verticalMotionsKeepTheWantedColumn() {
        assertEquals("abcdef\nab\nabc|def", vim("abc|def\nab\nabcdef", "jj"));
        assertEquals("abcdef\na|b\nabcdef", vim("abc|def\nab\nabcdef", "j"));
        assertEquals("abcdef\nab\nabcde|f", vim("abc|def\nab\nabcdef", "$jj"), "$ wants the end of every line");
    }

    @Test
    void findAndRepeat() {
        assertEquals("a,b|,c", vim("|a,b,c", "f,;"));
        assertEquals("a|,b,c", vim("|a,b,c", "f,;,"));
        assertEquals("a,|b,c", vim("|a,b,c", "t,;"), "; after t jumps past the adjacent character");
        assertEquals("|,d", vim("|abc,d", "dt,"));
        assertEquals("|d", vim("|abc,d", "df,"));
    }

    @Test
    void matchingBracketAndParagraphs() {
        assertEquals("(a(b)|)", vim("|(a(b))", "%"));
        assertEquals("|(a(b))", vim("(a(b)|)", "%"));
        assertEquals("a\nb\n|\nc", vim("|a\nb\n\nc", "}"));
        assertEquals("|\nc", vim("|a\nb\n\nc", "d}"), "d} from a line's start is linewise");
    }

    // --- operators -----------------------------------------------------------------------------------------------

    @Test
    void deleteWord() {
        assertEquals("one t|three", vim("one t|wo three", "dw"));
        assertEquals("foo| \nbaz", vim("foo |bar\nbaz", "dw"), "dw on a line's last word keeps the line break");
        assertEquals("|three", vim("|one two three", "2dw"));
        assertEquals("|three", vim("|one two three", "d2w"));
        assertEquals("| bar", vim("|foo bar", "de"));
    }

    @Test
    void changeWordIsChangeToEndOfWord() {
        assertEquals("|x bar", vim("|foo bar", "cwx<Esc>"));
        assertEquals("a z|z b", vim("a f|oo b", "ciwzz<Esc>"));
        assertEquals("  |x", vim("  a|b", "ccx<Esc>"), "cc keeps the indentation");
    }

    @Test
    void linewiseOperators() {
        assertEquals("a\n|d", vim("a\n|b\nc\nd", "2dd"));
        assertEquals("a\n|b", vim("a\nb\n|c", "dd"), "dd on the last line takes the line break before it");
        assertEquals("a\n|a\nb", vim("|a\nb", "yyp"));
        assertEquals("|a\na\nb", vim("|a\nb", "yyP"));
        assertEquals("    |a\nb", vim("|a\nb", ">>"));
        assertEquals("    |a\n    b", vim("|a\nb", ">j"));
        assertEquals("|a", vim("    |a", "<<"));
        assertEquals("|ABC\nd", vim("a|bc\nd", "gUU"));
        assertEquals("|ABC\nd", vim("a|bc\nd", "gUgU"));
    }

    @Test
    void textObjects() {
        assertEquals("f(|)", vim("f(a, |b)", "di("));
        assertEquals("|f", vim("f(a, |b)", "da("));
        assertEquals("x = \"by|e\"", vim("x = \"he|llo\"", "ci\"bye<Esc>"));
        assertEquals("x = |y", vim("x = \"he|llo\" y", "da\""));
        assertEquals("<a><b>|</b></a>", vim("<a><b>t|ext</b></a>", "dit"));
        assertEquals("<a>|</a>", vim("<a><b>t|ext</b></a>", "dat"));
        assertEquals("<a>|</a>", vim("<a><b>t|ext</b></a>", "d2it"));
        assertEquals("one |three", vim("one tw|o three", "daw"));
        assertEquals(
                "if (x) {\n|}",
                vim("if (x) {\n    a|;\n    b;\n}", "di{"),
                "an inner block on lines of its own is linewise");
        assertEquals("a\n\n|c", vim("a\n\n|b\nb\n\nc", "dap"), "ap takes the blank line after the paragraph");
    }

    /**
     * A line of blanks put back with {@code p} / {@code P} or shifted with {@code >>} leaves the cursor on its last
     * blank, as Vim does: it was left past the end of the line, where normal mode never rests (found by
     * {@code VimEditsPropertyTest}).
     */
    @Test
    void aLineOfBlanksPutOrShiftedLeavesTheCursorOnItsLastCharacter() {
        assertEquals("  \n | \na", vim("|  \na", "yyp"));
        assertEquals(" | \n  ", vim("|  ", "yyP"));
        assertEquals("b\n | ", vim("|  \nb", "ddp"));
        assertEquals(" | ", vim("|  ", ">>"), "a blank line is not indented, and the cursor stays on it");
    }

    @Test
    void puttingAndRegisters() {
        assertEquals("a|ab", vim("|ab", "ylp"));
        assertEquals("a\nb\n|a", vim("|a\nb", "\"ayyj\"ap"));
        assertEquals("a\nb\n|a\na", vim("|a\nb", "\"ayy\"Ayyj\"ap"), "an upper-case register appends");
        assertEquals("|b", vim("|a\nb", "\"_dd"));
        assertEquals("b\n|a", vim("|a\nb", "ddp"));
    }

    @Test
    void smallEdits() {
        assertEquals("|cd", vim("|abcd", "2x"));
        assertEquals("|", vim("|abcd", "2x."));
        assertEquals("a| b", vim("|a\n  b", "J"));
        assertEquals("x|xc", vim("|abc", "2rx"));
        assertEquals("A|B", vim("|ab", "~~"));
        assertEquals("x 1|0", vim("x |9", "<C-a>"));
        assertEquals("x -|1", vim("x |1", "2<C-x>"));
        assertEquals("a|b", vim("ab|c", "D"));
        assertEquals("a|b", vim("a|bc", "Cb<Esc>"));
    }

    // --- insert, repeat, undo --------------------------------------------------------------------------------------

    @Test
    void insertModeAndCounts() {
        assertEquals("hell|o", vim("|", "ihello<Esc>"));
        assertEquals("xx|x", vim("|", "3ix<Esc>"));
        assertEquals("a\n|b", vim("|a", "ob<Esc>"));
        assertEquals("|b\na", vim("|a", "Ob<Esc>"), "O opens above");
        assertEquals("a\nx\nx\n|x", vim("|a", "3ox<Esc>"));
        assertEquals("ab|c", vim("|b", "ia<Esc>lac<Esc>"));
    }

    @Test
    void dotRepeatsTheLastChangeIncludingTypedText() {
        assertEquals("a;\nb|;", vim("|a\nb", "A;<Esc>j."));
        assertEquals("|c", vim("|a b c", "dw."));
        assertEquals("x |x", vim("|a b", "cwx<Esc>w."), ". repeats a change with its insert");
        assertEquals("|d e", vim("|a b c d e", "dw2."), "a count given to . replaces the original");
    }

    @Test
    void undoAndRedoUseOneHistory() {
        Run r = run("|abc", "x");
        assertEquals("|bc", r.host().marked());
        type(r.engine(), r.host(), "u");
        assertEquals("|abc", r.host().marked());
        type(r.engine(), r.host(), "<C-r>");
        assertEquals("|bc", r.host().marked());
        Run insert = run("|", "ione two<Esc>");
        assertEquals(1, insert.host().undoDepth(), "one insert session is one undo step");
        Run dot = run("|a b c d", "dw..");
        assertEquals(3, dot.host().undoDepth(), "each . is one undo step");
    }

    @Test
    void macrosRecordAndReplayKeys() {
        assertEquals("a!\nb!\n|c", vim("|a\nb\nc", "qaA!<Esc>jq@a"));
        assertEquals("a!\nb!\nc!\n|d", vim("|a\nb\nc\nd", "qaA!<Esc>jq2@a"));
        assertEquals("a!\nb!\nc!\n|d", vim("|a\nb\nc\nd", "qaA!<Esc>jq@a@@"));
    }

    // --- visual mode -----------------------------------------------------------------------------------------------

    @Test
    void visualModes() {
        assertEquals("a|f\n", vim("a|bc\ndef\n", "vjd"));
        assertEquals("a\n|c", vim("a\n|b\nc", "Vd"));
        assertEquals("|c\nc", vim("|abc\nabc", "<C-v>jld"));
        assertEquals("|ABC def", vim("|abc def", "veU"));
        assertEquals("    |a\n    b", vim("|a\nb", "Vj>"));
        assertEquals("ba|r bar", vim("foo |bar", "yiw0viwp"), "the caret ends on the put text's last character");
        assertEquals("f|oo", vim("f|oo", "v<Esc>"));
    }

    @Test
    void visualBlockInsertTypesOnEveryLine() {
        assertEquals("|xab\nxab", vim("|ab\nab", "<C-v>jIx<Esc>"));
    }

    // --- search ----------------------------------------------------------------------------------------------------

    @Test
    void searchAndStar() {
        assertEquals("foo bar |foo", vim("|foo bar foo", "/foo<CR>"));
        assertEquals("|foo bar foo", vim("|foo bar foo", "/foo<CR>n"), "n wraps around the end");
        assertEquals("foo bar |foo", vim("|foo bar foo", "*"));
        assertEquals("|foo bar foo", vim("foo bar |foo", "#"));
        assertEquals("|bar", vim("|foo bar", "d/bar<CR>"));
        assertEquals("foo |Bar", vim("|foo Bar", "/\\cbar<CR>"));
        assertEquals("a(b) |(b)", vim("|a(b) (b)", "/ (b<CR>l"), "( is literal in Vim's magic syntax");
    }

    // --- command line ----------------------------------------------------------------------------------------------

    @Test
    void substitute() {
        assertEquals("b b\n|b", vim("|a a\na", ":%s/a/b/g<CR>"), "the caret goes to the last line changed");
        assertEquals("|b a\na", vim("a a\n|a", ":1s/a/b/<CR>"));
        assertEquals(
                "x(1)\n", run("f(1)\n|", ":%s/\\(f\\)(/x(/<CR>").host().buffer.toString());
        assertEquals("[a] [b]", run("|a b", ":s/\\w/[&]/g<CR>").host().buffer.toString());
        assertEquals(
                "b-a",
                run("|a-b", ":s/\\v(\\w)-(\\w)/\\2-\\1/<CR>").host().buffer.toString());
    }

    @Test
    void globalAndLineCommands() {
        assertEquals("y", run("x1\n|y\nx2", ":g/x/d<CR>").host().buffer.toString());
        assertEquals("x1\nx2", run("x1\n|y\nx2", ":v/x/d<CR>").host().buffer.toString());
        assertEquals("a\nd", run("|a\nb\nc\nd", ":2,3d<CR>").host().buffer.toString());
        assertEquals("c\na\nb", run("a\nb\n|c", ":m0<CR>").host().buffer.toString());
        assertEquals("a\nb\na", run("|a\nb", ":t$<CR>").host().buffer.toString());
        assertEquals("a\nb\nc", run("|c\na\nb", ":sort<CR>").host().buffer.toString());
        assertEquals("a;\nb;", run("|a\nb", ":%norm A;<CR>").host().buffer.toString());
        assertEquals("c\nb\na", run("|a\nb\nc", ":g/^/m0<CR>").host().buffer.toString());
        assertEquals("a\nb\n|c", vim("|a\nb\nc", ":3<CR>"));
    }

    @Test
    void fileCommandsRunEditorasCommands() {
        Run r = run("|a", ":w<CR>:q<CR>:wq<CR>:e notes.md<CR>:cmd edit.toggleComment<CR>");
        assertEquals(
                List.of("file.save", "buffer.close", "file.save", "buffer.close", "edit.toggleComment"),
                r.host().commands);
        assertEquals("notes.md", r.host().opened);
    }

    @Test
    void setOptions() {
        Run r = run("|Foo foo", ":set ic<CR>/foo<CR>");
        assertEquals("Foo |foo", r.host().marked());
        assertTrue(r.engine().options().ignoreCase);
        type(r.engine(), r.host(), ":set noic<CR>");
        assertFalse(r.engine().options().ignoreCase);
    }

    // --- modes and safety ------------------------------------------------------------------------------------------

    @Test
    void readOnlyBuffersMoveButDoNotChange() {
        FakeVimHost host = new FakeVimHost("|abc");
        host.editable = false;
        VimEngine engine = new VimEngine(new VimRegisters(), new VimOptions());
        engine.attach(host);
        type(engine, host, "lxdd");
        assertEquals("a|bc", host.marked());
        assertEquals("error.readOnly", host.lastMessage);
    }

    @Test
    void escapeCancelsAHalfTypedCommand() {
        Run r = run("|abc", "d<Esc>x");
        assertEquals("|bc", r.host().marked());
        assertEquals(VimMode.NORMAL, r.engine().mode());
        assertEquals("", r.engine().pendingKeys());
        Run c = run("|abc", "2\"");
        assertEquals("2\"", c.engine().pendingKeys());
    }

    @Test
    void ctrlOInInsertModeRunsOneNormalCommand() {
        Run r = run("|ab", "ix<C-o>$y<Esc>");
        assertEquals("xab|y", r.host().marked(), "Ctrl-O $ goes past the line's end, as in insert mode");
    }

    @Test
    void hugeCountsAreClamped() {
        assertEquals("|", vim("|abc", "99999999999x"));
    }
}
