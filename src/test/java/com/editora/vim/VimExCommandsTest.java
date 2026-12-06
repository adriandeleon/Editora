package com.editora.vim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Ex commands, each against a buffer and what Vim 9 does with it ({@code -u NONE}): ranges, line commands,
 * {@code :global}, {@code :sort}, {@code :normal}, {@code :put}, marks, options and the ones that hand over to the
 * editor. The text after is compared; the caret where Vim's is part of the command's meaning.
 */
class VimExCommandsTest {

    private static String text(String marked, String keys) {
        return run(marked, keys).host().buffer.toString();
    }

    private static List<String> commands(String marked, String keys) {
        return run(marked, keys).host().commands;
    }

    // --- ranges ------------------------------------------------------------------------------------------------

    @Test
    void rangesNameLinesByNumberMarkPatternAndOffset() {
        assertEquals("1\n4", text("|1\n2\n3\n4", ":2,3d<CR>"));
        assertEquals("1\n2", text("|1\n2\n3\n4", ":3,$d<CR>"));
        assertEquals("", text("|1\n2\n3", ":%d<CR>"));
        assertEquals("1\n4", text("1\n|2\n3\n4", ":.,+1d<CR>"));
        assertEquals("1\n4", text("1\n2\n|3\n4", ":-1,.d<CR>"));
        assertEquals("a\nc", text("|a\nb\nc", ":/b/d<CR>"));
        assertEquals("b\nc", text("a\nb\n|c", ":?a?d<CR>"));
        assertEquals("1\n4", text("1\n|2\n3\n4", "majmb:'a,'bd<CR>"));
        assertEquals("1\n3", text("|1\n2\n3", ":2<CR>dd"), "a bare number goes to that line");
        assertEquals("1\n2", text("|1\n2\n3", ":$<CR>dd"));
        assertEquals("1\n4", text("1\n2\n3\n|4", ":3,2d<CR>"), "a backwards range is swapped, as people answer Vim");
    }

    @Test
    void aRangeOutsideTheBufferOrAnUnknownCommandSaysSo() {
        VimEngineTest.Run r = run("|1\n2", ":5,6d<CR>");
        assertEquals("error.invalidRange", r.host().lastMessage);
        assertEquals("1\n2", r.host().buffer.toString());
        assertEquals("error.notEditorCommand", run("|x", ":frobnicate<CR>").host().lastMessage);
        assertEquals("error.notEditorCommand", run("|x", ": hello<CR>").host().lastMessage);
        assertEquals("x", text("|x", ":\" a comment<CR>"), "a comment line does nothing");
    }

    // --- line commands -----------------------------------------------------------------------------------------

    @Test
    void deleteAndYankTakeARegisterAndACount() {
        VimEngineTest.Run r = run("|1\n2\n3\n4", ":d a 2<CR>\"ap");
        assertEquals("3\n1\n2\n4", r.host().buffer.toString(), ":d a 2 deletes two lines into a");
        assertEquals("1\n2\n2\n3", text("|1\n2\n3", ":2y<CR>2Gp"), ":2y yanks line 2, p puts it below");
        assertEquals("1\n2\n1\n2\n3", text("|1\n2\n3", ":1,2y b<CR>G\"bP"));
    }

    @Test
    void moveAndCopyPlaceLinesAfterTheAddress() {
        assertEquals("2\n3\n1", text("|1\n2\n3", ":m$<CR>"));
        assertEquals("3\n1\n2", text("1\n2\n|3", ":m0<CR>"));
        assertEquals("1\n2\n3\n1", text("|1\n2\n3", ":t$<CR>"));
        assertEquals("1\n1\n2\n3", text("|1\n2\n3", ":t.<CR>"));
        assertEquals("1\n2\n1\n2\n3", text("|1\n2\n3", ":1,2co2<CR>"));
        assertEquals("error.invalidRange", run("|1\n2", ":m/nowhere/<CR>").host().lastMessage);
    }

    @Test
    void joinJoinsTheRangeWithOrWithoutSpaces() {
        assertEquals("a b\nc", text("|a\nb\nc", ":j<CR>"));
        assertEquals("a b c", text("|a\nb\nc", ":1,3j<CR>"));
        assertEquals("a  b\nc", text("|a\n  b\nc", ":j!<CR>"), ":j! adds no space and keeps the line's own");
        assertEquals("a b c\nd", text("|a\nb\nc\nd", ":j 3<CR>"));
    }

    @Test
    void shiftMovesTheRangeByOneOrMoreLevels() {
        VimEngineTest.Run r = run("|a\nb", ":%><CR>");
        String unit = r.host().indentUnit();
        assertEquals(unit + "a\n" + unit + "b", r.host().buffer.toString());
        assertEquals(unit + unit + "a", text("|a", ":>><CR>"));
        assertEquals("a", text(unit + "|a", ":<<CR>"));
    }

    @Test
    void sortSortsByTextNumberCaseAndKeepsOneOfEach() {
        assertEquals("a\nb\nc", text("|c\na\nb", ":sort<CR>"));
        assertEquals("c\nb\na", text("|c\na\nb", ":sort!<CR>"));
        assertEquals("x2\nx10\nx30", text("|x10\nx2\nx30", ":sort n<CR>"));
        assertEquals("a\nB\nc", text("|c\nB\na", ":sort i<CR>"));
        assertEquals("a\nb", text("|b\na\nb\na", ":sort u<CR>"));
        assertEquals("A\nb", text("|b\nA\na", ":sort iu<CR>"), "unique ignoring case keeps the first in order");
        assertEquals("z\na\nb", text("|z\nb\na", ":2,3sort<CR>"));
        assertEquals("none\n-5\n7", text("|7\n-5\nnone", ":sort n<CR>"), "a line with no number sorts first");
    }

    @Test
    void normalRunsKeysOnEachLineOfTheRange() {
        assertEquals("a;\nb;\nc;", text("|a\nb\nc", ":%norm A;<CR>"));
        assertEquals("xa\nb", text("|a\nb", ":norm Ix<CR>"), "no range: the caret's line");
        assertEquals("b\nd", text("|a\nb\nc\nd", ":1,3g/[ac]/norm dd<CR>"));
        assertEquals("b", text("|a\nb\nc", ":%norm dd<CR>"), "line by number, as Vim's: a deleted line is not visited");
    }

    @Test
    void putPutsARegisterAsLinesBelowOrAbove() {
        assertEquals("1\n1", text("|1\n2", "\"ayiw:2d<CR>:put a<CR>"), "a characterwise register goes in as a line");
        assertEquals("1\n1\n2", text("|1\n2", "yy:put<CR>"));
        assertEquals("1\n1\n2", text("|1\n2", "yy:put!<CR>"));
        assertEquals("1\n2\n1", text("|1\n2", "yy:$put<CR>"));
        assertEquals("error.registerEmpty", run("|1", ":put q<CR>").host().lastMessage);
    }

    @Test
    void markSetsAMarkOnTheLastLineOfTheRange() {
        assertEquals("1\n2", text("|1\n2\n3", ":3mark a<CR>gg:'ad<CR>"));
        assertEquals("1\n3", text("|1\n2\n3", ":2k b<CR>:'bd<CR>"));
        assertEquals("error.badArgument", run("|1", ":mark 12<CR>").host().lastMessage);
    }

    @Test
    void registersAndMarksListWhatThereIsOrSayThereIsNone() {
        FakeVimHost fresh = new FakeVimHost("|x");
        VimEngine engine = new VimEngine(new VimRegisters(), new VimOptions());
        engine.attach(fresh);
        ExCommands.execute(engine, fresh, "registers"); // not typed: the : register is empty too
        assertEquals("info.noRegisters", fresh.lastMessage);
        assertEquals("info.noMarks", run("|x", ":marks<CR>").host().lastMessage);
        VimEngineTest.Run r = run("|abc\nd", "yiwj");
        r.host().pickRow = 0;
        type(r, ":reg<CR>");
        assertEquals(1, r.host().picks.size(), "a list to choose from");
        assertEquals("abc\ndabc", r.host().buffer.toString(), "choosing a register puts it");
        VimEngineTest.Run m = run("|abc\nd", "majmb");
        m.host().pickRow = 0;
        type(m, ":marks<CR>");
        assertEquals(2, m.host().picks.get(0).size());
        assertEquals(0, m.host().buffer.lineOf(m.host().caret()), "choosing mark a goes to it");
    }

    // --- options -----------------------------------------------------------------------------------------------

    @Test
    void setTurnsOptionsOnOffAndBackAndAsksThem() {
        VimEngineTest.Run r = run("|Abc abc", ":set ic<CR>/abc<CR>");
        assertEquals("Abc |abc", r.host().marked());
        r = run("|Abc abc", ":set ic noic<CR>/abc<CR>");
        assertEquals("Abc |abc", r.host().marked());
        r = run("|aBc abc ABC", ":set ic scs<CR>/aBc<CR>");
        assertEquals("aBc abc ABC", r.host().buffer.toString());
        r = run("|x", ":set invic<CR>:set ic?<CR>");
        assertEquals("info.optionOn", r.host().lastMessage);
        r = run("|x", ":set hls is nows wrap nu cb=unnamedplus<CR>");
        assertTrue(r.engine().options().hlsearch);
        r = run("|x", ":set bogus<CR>");
        assertEquals("error.unknownOption", r.host().lastMessage);
        r = run("|x", ":set<CR>");
        assertEquals(null, r.host().lastMessage, "a bare :set lists nothing here, and changes nothing");
        r = run("|x", ":set tm=250<CR>:set tm?<CR>");
        assertEquals(250, r.engine().options().timeoutLen);
        assertEquals("info.optionValue", r.host().lastMessage);
        assertEquals("error.badArgument", run("|x", ":set tm=soon<CR>").host().lastMessage);
        assertEquals("error.badArgument", run("|x", ":set ic=1<CR>").host().lastMessage);
        r = run("|x", ":set cb?<CR>");
        assertEquals("info.optionValue", r.host().lastMessage);
        r = run("|x", ":set sneak surround easymotion ws! invscs<CR>");
        assertTrue(r.engine().options().sneak
                && r.engine().options().surround
                && r.engine().options().smartCase);
    }

    @Test
    void wrapscanOffStopsASearchAtTheEnd() {
        VimEngineTest.Run r = run("a\n|b\na", ":set nows<CR>/a<CR>n");
        assertEquals("a\nb\n|a", r.host().marked(), "no match below: the caret stays");
    }

    // --- the editor's own commands -------------------------------------------------------------------------------

    @Test
    void fileWindowAndBufferCommandsRunTheEditorsCommands() {
        assertEquals(List.of("file.save"), commands("|x", ":w<CR>"));
        assertEquals(List.of("file.saveAll"), commands("|x", ":wa<CR>"));
        assertEquals(List.of("file.save", "buffer.close"), commands("|x", ":wq<CR>"));
        assertEquals(List.of("file.save", "buffer.close"), commands("|x", ":x<CR>"));
        assertEquals(List.of("file.saveAll", "app.quit"), commands("|x", ":wqa<CR>"));
        assertEquals(List.of("buffer.close"), commands("|x", ":q<CR>"));
        assertEquals(List.of("app.quit"), commands("|x", ":qa<CR>"));
        assertEquals(List.of("buffer.closeOthers"), commands("|x", ":only<CR>"));
        assertEquals(List.of("file.revert"), commands("|x", ":e!<CR>"));
        assertEquals(List.of("file.new"), commands("|x", ":enew<CR>"));
        assertEquals(List.of("view.splitHorizontal"), commands("|x", ":sp<CR>"));
        assertEquals(List.of("view.splitHorizontal", "file.new"), commands("|x", ":new<CR>"));
        assertEquals(List.of("view.splitVertical"), commands("|x", ":vs<CR>"));
        assertEquals(List.of("view.splitVertical", "file.new"), commands("|x", ":vnew<CR>"));
        assertEquals(List.of("buffer.next"), commands("|x", ":bn<CR>"));
        assertEquals(List.of("buffer.previous"), commands("|x", ":bp<CR>"));
        assertEquals(List.of("help.documentation"), commands("|x", ":help<CR>"));
        assertEquals(List.of("edit.untabify"), commands("|x", ":retab<CR>"));
        assertEquals(List.of("edit.toggleComment"), commands("|x", ":edit.toggleComment<CR>"));
        assertEquals(List.of("edit.format"), commands("|x", ":cmd edit.format<CR>"));
        assertEquals("error.noSuchCommand", run("|x", ":cmd<CR>").host().lastMessage);
        assertEquals("error.notSupported", run("|x", ":w other.txt<CR>").host().lastMessage);
        VimEngineTest.Run e = run("|x", ":e other.txt<CR>");
        assertEquals("other.txt", e.host().opened);
    }

    @Test
    void undoAndRedoRunTheEditors() {
        VimEngineTest.Run r = run("|abc", "x:u<CR>");
        assertEquals("abc", r.host().buffer.toString());
        type(r, ":red<CR>");
        assertEquals("bc", r.host().buffer.toString());
    }

    @Test
    void sourceLoadsAFileOfCommandsOrSaysItCannot() {
        VimEngineTest.Run r = run("|x", ":so missing.vim<CR>");
        assertEquals("error.cannotOpen", r.host().lastMessage);
        FakeVimHost host = new FakeVimHost("|abc");
        host.files.put("my.vim", "nnoremap Q dd\nbogus line\n");
        VimEngine engine = new VimEngine(new VimRegisters(), new VimOptions());
        engine.attach(host);
        VimEngineTest.type(engine, host, ":source my.vim<CR>Q");
        assertEquals("", host.buffer.toString(), "the mapping it made works");
        assertEquals("info.sourced", host.lastMessage);
    }

    // --- :global -----------------------------------------------------------------------------------------------

    @Test
    void globalRunsACommandOnEveryMatchingOrNonMatchingLine() {
        assertEquals("b\nd", text("|a1\nb\na2\nd", ":g/a/d<CR>"));
        assertEquals("a1\na2", text("|a1\nb\na2\nd", ":v/a/d<CR>"));
        assertEquals("a1\na2", text("|a1\nb\na2\nd", ":g!/a/d<CR>"));
        assertEquals("X1\nb\nX2", text("|a1\nb\na2", ":g/a/s/a/X/<CR>"));
        assertEquals("a1\nb\na2\na1\na2", text("|a1\nb\na2", ":g/a/t$<CR>"));
        assertEquals("a\nb\na", text("|a\nb\na", ":g/a<CR>"), "no command: prints, changes nothing");
        assertEquals("a\nb", text("|a\nb", ":g/zzz/d<CR>"));
        assertEquals("a\nb", text("|a\nb\na\nc", ":2,4g/a\\|c/d<CR>"), "only within the range");
    }

    // --- substitute ----------------------------------------------------------------------------------------------

    @Test
    void substituteFlagsAndRepeats() {
        assertEquals("X a\nb", text("|a a\nb", ":s/a/X/<CR>"));
        assertEquals("X X\nb", text("|a a\nb", ":s/a/X/g<CR>"));
        assertEquals("X X", text("|A a", ":s/a/X/gi<CR>"));
        assertEquals("A X", text("|A a", ":set ic<CR>:s/a/X/gI<CR>"));
        assertEquals("X a\nX a", text("|a a\na a", ":s/a/X/<CR>j:&<CR>"));
        assertEquals("X X\nX X", text("|a a\na a", ":s/a/X/g<CR>j:&&<CR>"));
        assertEquals("X a\nX a", text("|a a\na a", ":s/a/X/<CR>j&"));
        assertEquals("X X\nX X", text("|a a\na a", ":%s/a/X/g<CR>"));
        assertEquals("b-a", text("|a-b", ":s/\\(a\\)-\\(b\\)/\\2-\\1/<CR>"));
        assertEquals("[a]", text("|a", ":s/a/[&]/<CR>"));
        assertEquals("A", text("|a", ":s/a/\\u&/<CR>"));
        assertEquals("AB", text("|ab", ":s/ab/\\U&/<CR>"));
        assertEquals("a\nb", text("|a b", ":s/ /\\r/<CR>"));
        assertEquals("x;y", text("|x,y", ":s#,#;#<CR>"), "any delimiter");
        assertEquals("X\nX", text("|a\na", ":s/a/X/<CR>j:s//X/<CR>"), "an empty pattern is the last one used");
        assertEquals("error.patternNotFound", run("|abc", ":s/zz/X/<CR>").host().lastMessage);
    }

    private static void type(VimEngineTest.Run r, String keys) {
        VimEngineTest.type(r.engine(), r.host(), keys);
    }
}
