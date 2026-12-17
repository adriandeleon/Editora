package com.editora.vim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * More Ex commands, at their edges: addresses that fail, the file and window commands the editor runs, {@code :s}
 * flags and delimiters, {@code :g} without a command, {@code :set} in each of its forms and {@code :source}. As in
 * {@link VimExCommandsTest}, the text after is what Vim 9 leaves; the messages are the keys the host was given.
 */
class VimExCommandsMoreTest {

    private static String text(String marked, String keys) {
        return run(marked, keys).host().buffer.toString();
    }

    private static List<String> commands(String marked, String keys) {
        return run(marked, keys).host().commands;
    }

    private static String message(String marked, String keys) {
        return run(marked, keys).host().lastMessage;
    }

    // --- the line itself ---------------------------------------------------------------------------------------

    @Test
    void leadingColonsAndBlanksAreSkipped() {
        assertEquals("1\n3", text("|1\n2\n3", ":: :2d<CR>"));
        assertEquals("1", text("|1", ":   <CR>"), "nothing but blanks: nothing");
    }

    @Test
    void anEditoraCommandIdRunsThatCommand() {
        assertEquals(List.of("edit.toggleComment"), commands("|a", ":edit.toggleComment<CR>"));
        assertEquals(List.of("view.zoom-in"), commands("|a", ":view.zoom-in<CR>"), "not only letters and digits");
        VimEngineTest.Run spaced = run("|a", ":view.zoom in<CR>");
        assertEquals("error.notEditorCommand", spaced.host().lastMessage);
        assertTrue(spaced.host().commands.isEmpty());
    }

    @Test
    void aBangWithoutANameIsNoCommand() {
        assertEquals("error.notEditorCommand", message("|a", ":!ls<CR>"));
    }

    // --- ranges ------------------------------------------------------------------------------------------------

    @Test
    void addressesThatNameNoLineAreRefused() {
        assertEquals("error.invalidRange", message("|1\n2", ":2,0d<CR>"));
        assertEquals("error.invalidRange", message("|1\n2", ":'<CR>"), "a quote without a mark");
        assertEquals("error.invalidRange", message("|1\n2", ":'zd<CR>"), "a mark not set");
        assertEquals("error.invalidRange", message("|1\n2", ":/\\(/d<CR>"), "a pattern that does not compile");
        assertEquals("error.invalidRange", message("|1\n2", ":/zz/d<CR>"), "a pattern no line matches");
        assertEquals("1\n2", text("|1\n2", ":/zz/d<CR>"));
    }

    @Test
    void semicolonCountsTheSecondAddressFromTheFirst() {
        assertEquals("1\n4", text("|1\n2\n3\n4", ":2;+1d<CR>"));
        assertEquals("1\n4", text("1\n|2\n3\n4", ":,+1d<CR>"), "no first address: the caret's line");
        assertEquals("1\n3\n4", text("1\n|2\n3\n4", ":.,d<CR>"), "no second address: the caret's line");
    }

    @Test
    void offsetsWithoutANumberCountOne() {
        assertEquals("1\n3", text("|1\n2\n3", ":+d<CR>"));
        assertEquals("1\n2", text("1\n|2\n3", ":.+d<CR>"));
        assertEquals("2\n3", text("1\n|2\n3", ":-d<CR>"));
        assertEquals("1\n2", text("|1\n2\n3", ":/2/+1d<CR>"));
    }

    @Test
    void anUnclosedPatternAddressRunsToTheEndOfTheLine() {
        VimEngineTest.Run r = run("|a\nb\nc", ":/c<CR>");
        assertEquals(4, r.host().caret, "goes to the line that matches");
        VimEngineTest.Run back = run("a\nb\n|c", ":?a<CR>");
        assertEquals(0, back.host().caret);
    }

    // --- files, buffers, windows -------------------------------------------------------------------------------

    @Test
    void fileAndWindowCommandsRunTheEditorsCommands() {
        assertEquals(List.of("file.save"), commands("|a", ":w<CR>"));
        assertEquals(List.of("file.save"), commands("|a", ":up<CR>"));
        assertEquals(List.of("file.saveAll"), commands("|a", ":wa<CR>"));
        assertEquals(List.of("file.save", "buffer.close"), commands("|a", ":wq<CR>"));
        assertEquals(List.of("file.saveAll", "app.quit"), commands("|a", ":xa<CR>"));
        assertEquals(List.of("file.saveAll", "app.quit"), commands("|a", ":wqa<CR>"));
        assertEquals(List.of("buffer.close"), commands("|a", ":q<CR>"));
        assertEquals(List.of("app.quit"), commands("|a", ":qa<CR>"));
        assertEquals(List.of("buffer.closeOthers"), commands("|a", ":only<CR>"));
        assertEquals(List.of("file.new"), commands("|a", ":enew<CR>"));
        assertEquals(List.of("view.splitHorizontal"), commands("|a", ":sp<CR>"));
        assertEquals(List.of("view.splitHorizontal", "file.new"), commands("|a", ":new<CR>"));
        assertEquals(List.of("view.splitVertical"), commands("|a", ":vs<CR>"));
        assertEquals(List.of("view.splitVertical", "file.new"), commands("|a", ":vnew<CR>"));
        assertEquals(List.of("buffer.next"), commands("|a", ":bn<CR>"));
        assertEquals(List.of("buffer.previous"), commands("|a", ":bp<CR>"));
        assertEquals(List.of("edit.undo"), commands("|a", ":u<CR>"));
        assertEquals(List.of("edit.redo"), commands("|a", ":red<CR>"));
        assertEquals(List.of("help.documentation"), commands("|a", ":help<CR>"));
    }

    @Test
    void writeToAnotherFileIsNotSupported() {
        VimEngineTest.Run r = run("|a", ":w other.txt<CR>");
        assertEquals("error.notSupported", r.host().lastMessage);
        assertTrue(r.host().commands.isEmpty());
    }

    @Test
    void editReloadsOpensOrSaysItCannot() {
        assertTrue(commands("|a", ":e<CR>").isEmpty(), ":e alone: nothing to do");
        assertEquals(List.of("file.revert"), commands("|a", ":e!<CR>"));
        assertEquals("b.txt", run("|a", ":e b.txt<CR>").host().opened);
        VimEngineTest.Run r = run("|a", "");
        r.host().opens = false;
        VimEngineTest.type(r.engine(), r.host(), ":e nowhere.txt<CR>");
        assertEquals("error.cannotOpen", r.host().lastMessage);
    }

    @Test
    void cmdRunsACommandIdOrSaysThereIsNone() {
        assertEquals(List.of("edit.format"), commands("|a", ":cmd edit.format<CR>"));
        assertEquals("error.noSuchCommand", message("|a", ":cmd<CR>"));
    }

    @Test
    void retabTabifiesOrUntabifiesByTheIndentUnit() {
        assertEquals(List.of("edit.untabify"), commands("|a", ":retab<CR>"));
        VimEngineTest.Run r = run("|a", "");
        r.host().indentUnit = "\t";
        VimEngineTest.type(r.engine(), r.host(), ":retab<CR>");
        assertEquals(List.of("edit.tabify"), r.host().commands);
    }

    @Test
    void nohClearsTheHighlightUntilTheNextSearch() {
        VimEngineTest.Run r = run("|ab ab", ":set hls<CR>/a<CR>");
        assertNotNull(r.host().highlight);
        VimEngineTest.type(r.engine(), r.host(), ":noh<CR>");
        assertNull(r.host().highlight);
    }

    // --- registers, marks, lists --------------------------------------------------------------------------------

    @Test
    void theRegisterListShortensLongTextAndShowsLineBreaks() {
        String longLine = "x".repeat(100);
        VimEngineTest.Run r = run("|" + longLine + "\nb", "yy");
        VimEngineTest.type(r.engine(), r.host(), ":reg<CR>");
        String[] row = r.host().picks.getFirst().stream()
                .filter(cols -> cols[0].equals("\"\""))
                .findFirst()
                .orElseThrow();
        assertEquals(80, row[1].length());
        assertTrue(row[1].endsWith("…"));
        assertEquals("a⏎b", ExCommands.preview("a\nb"));
        assertEquals("→a", ExCommands.preview("\ta"));
    }

    @Test
    void deleteAndYankIntoANamedRegisterOrAppendToIt() {
        VimEngineTest.Run r = run("|1\n2\n3", ":d a<CR>:d A<CR>");
        assertEquals("1\n2\n", r.engine().registers().get('a').text());
        assertEquals("3", r.host().buffer.toString());
        VimEngineTest.Run blackHole = run("|1\n2", "yy:d _<CR>p");
        assertEquals("2\n1", blackHole.host().buffer.toString(), "the black hole keeps the unnamed register");
    }

    @Test
    void moveIntoItselfIsRefused() {
        VimEngineTest.Run r = run("|1\n2\n3\n4", ":1,3m2<CR>");
        assertEquals("error.moveIntoItself", r.host().lastMessage);
        assertEquals("1\n2\n3\n4", r.host().buffer.toString());
        assertEquals("1\n2\n3\n4", text("|1\n2\n3\n4", ":2m1<CR>"), "below the line above: where it is");
        assertEquals("1\n3\n4\n2", text("1\n|2\n3\n4", ":m$<CR>"));
    }

    @Test
    void joinWithARangeAndACount() {
        assertEquals("a b c d", text("|a\nb\nc\nd", ":1,2j 3<CR>"), "the count counts from the range's last line");
        assertEquals("a\nb", text("a\n|b", ":j<CR>"), "the last line: nothing to join");
    }

    // --- :s ----------------------------------------------------------------------------------------------------

    @Test
    void repeatingASubstituteNeedsOne() {
        assertEquals("error.noPreviousSubstitute", message("|a", ":&<CR>"));
        assertEquals("error.noPreviousSubstitute", message("|a", ":s<CR>"));
        assertEquals("b b\nb b", text("|a a\na a", ":s/a/b/g<CR>j:&&<CR>"), ":&& keeps the flags");
        assertEquals("b b\nb a", text("|a a\na a", ":s/a/b/g<CR>j:&<CR>"), ":& drops them");
        assertEquals("b b\nb b", text("|a a\na a", ":s/a/b/g<CR>j:s &<CR>"));
        assertEquals("b a\nb b", text("|a a\na a", ":s/a/b/<CR>j:s/a/b/&g<CR>"));
    }

    @Test
    void anEmptyPatternUsesTheLastSearchOrSaysThereIsNone() {
        assertEquals("error.noPreviousPattern", message("|a", ":s//b/<CR>"));
        assertEquals("b", text("|a", "/a<CR>:s//b/<CR>"));
    }

    @Test
    void aCountAfterTheFlagsSubstitutesThatManyLines() {
        assertEquals("a\nb\nb\na", text("a\n|a\na\na", ":s/a/b/ 2<CR>"));
    }

    @Test
    void caseFlagsOverrideTheOptions() {
        assertEquals("x", text("|A", ":s/a/x/i<CR>"));
        assertEquals("A", text("|A", ":set ic<CR>:s/a/x/I<CR>"));
        assertEquals("x", text("|A", ":set ic<CR>:s/a/x/<CR>"));
        assertEquals("x", text("|A", ":set ic scs<CR>:s/a/x/<CR>"), "smartcase: a lowercase pattern ignores case");
        assertEquals("a", text("|a", ":set ic scs<CR>:s/A/x/e<CR>"), "an uppercase one does not");
    }

    @Test
    void aBadPatternOrNoMatchSaysSoUnlessE() {
        assertEquals("error.badPattern", message("|a", ":s/\\(/x/<CR>"));
        assertEquals("error.patternNotFound", message("|a", ":s/z/x/<CR>"));
        assertNull(message("|a", ":s/z/x/e<CR>"));
        assertEquals("error.patternNotFound", message("|a", ":s/z/x/c<CR>"));
        assertNull(message("|a", ":s/z/x/ce<CR>"));
    }

    @Test
    void theNFlagCountsWithoutReplacing() {
        VimEngineTest.Run r = run("|a a\na", ":%s/a/x/gn<CR>");
        assertEquals("info.matches", r.host().lastMessage);
        assertEquals("a a\na", r.host().buffer.toString());
    }

    @Test
    void hlsearchHighlightsWhatASubstituteMatched() {
        VimEngineTest.Run r = run("|a a\na", ":set hls<CR>:s/a/x/<CR>");
        assertEquals("a", r.host().highlight.pattern());
        VimEngineTest.Run c = run("|a a\na", ":set hls<CR>:s/a/x/c<CR>");
        assertEquals("a", c.host().highlight.pattern());
        assertEquals("x", c.engine().confirmPrompt());
    }

    @Test
    void manySubstitutionsAreReported() {
        assertEquals("info.substitutions", message("|a a a", ":s/a/x/g<CR>"));
        assertEquals("info.substitutions", message("|a\na", ":%s/a/x/<CR>"));
        assertNull(message("|a a", ":s/a/x/g<CR>"), "two on one line: no report");
    }

    @Test
    void anotherDelimiterAndItsEscape() {
        assertEquals("X", text("|a/b", ":s#a/b#X#<CR>"));
        assertEquals("X", text("|a#b", ":s#a\\#b#X#<CR>"));
        assertEquals("axb X", text("|axb a.b", ":s.a\\.b.X.g<CR>"), "an escaped special delimiter stays literal");
        assertEquals("a\\b", text("|ab", ":s/a/a\\\\/<CR>"));
    }

    // --- :g ----------------------------------------------------------------------------------------------------

    @Test
    void globalNeedsAPatternAndSaysWhatItFound() {
        assertEquals("error.badArgument", message("|a", ":g<CR>"));
        assertEquals("error.noPreviousPattern", message("|a", ":g//d<CR>"));
        assertEquals("error.badPattern", message("|a", ":g/\\(/d<CR>"));
        assertEquals("error.patternNotFound", message("|a", ":g/z/d<CR>"));
        for (String print : List.of("", "p", "print", "#", "nu")) {
            VimEngineTest.Run r = run("|a\nb\na", ":g/a/" + print + "<CR>");
            assertEquals("info.matches", r.host().lastMessage, ":g/a/" + print);
            assertEquals("a\nb\na", r.host().buffer.toString());
        }
        assertEquals("b", text("|a\nb\na", "/a<CR>:g//d<CR>"), "an empty pattern: the last search");
        assertEquals("b", text("|a\nb\na", ":g!/b/d<CR>"));
        assertEquals("b", text("|a\nb\na", ":v/b/d<CR>"));
        assertEquals("a\nb", text("|a\nb\na", ":2,3g/a/d<CR>"), "a range limits the lines");
    }

    // --- :sort -------------------------------------------------------------------------------------------------

    @Test
    void numbersTooLargeForALongSortAtTheEnds() {
        assertEquals(
                "-99999999999999999999\n5\n99999999999999999999",
                text("|99999999999999999999\n5\n-99999999999999999999", ":sort n<CR>"));
    }

    // --- :set --------------------------------------------------------------------------------------------------

    @Test
    void setTimeoutlenQueriesAssignsAndRefusesNonNumbers() {
        VimEngineTest.Run r = run("|a", ":set tm=500<CR>");
        assertEquals(500, r.engine().options().timeoutLen);
        VimEngineTest.type(r.engine(), r.host(), ":set tm?<CR>");
        assertEquals("info.optionValue", r.host().lastMessage);
        VimEngineTest.type(r.engine(), r.host(), ":set timeoutlen<CR>");
        assertEquals("info.optionValue", r.host().lastMessage);
        VimEngineTest.type(r.engine(), r.host(), ":set tm=soon<CR>");
        assertEquals("error.badArgument", r.host().lastMessage);
        assertEquals(500, r.engine().options().timeoutLen);
        VimEngineTest.type(r.engine(), r.host(), ":set tm=99999<CR>");
        assertEquals(10_000, r.engine().options().timeoutLen, "clamped");
    }

    @Test
    void setClipboardQueriesAndAssigns() {
        VimEngineTest.Run r = run("|a", ":set cb?<CR>");
        assertEquals("info.optionValue", r.host().lastMessage);
        VimEngineTest.type(r.engine(), r.host(), ":set clipboard=unnamedplus<CR>");
        assertTrue(r.engine().registers().unnamedPlus());
        VimEngineTest.type(r.engine(), r.host(), ":set cb<CR>");
        assertEquals("info.optionValue", r.host().lastMessage);
        VimEngineTest.type(r.engine(), r.host(), ":set cb=<CR>");
        assertFalse(r.engine().registers().unnamedPlus());
    }

    @Test
    void setBooleansToggleQueryAndRefuseValues() {
        VimEngineTest.Run r = run("|a", ":set invic<CR>");
        assertTrue(r.engine().options().ignoreCase);
        VimEngineTest.type(r.engine(), r.host(), ":set ic!<CR>");
        assertFalse(r.engine().options().ignoreCase);
        VimEngineTest.type(r.engine(), r.host(), ":set ic?<CR>");
        assertEquals("info.optionOff", r.host().lastMessage);
        VimEngineTest.type(r.engine(), r.host(), ":set ws?<CR>");
        assertEquals("info.optionOn", r.host().lastMessage);
        VimEngineTest.type(r.engine(), r.host(), ":set ic=1<CR>");
        assertEquals("error.badArgument", r.host().lastMessage);
        VimEngineTest.type(r.engine(), r.host(), ":set nows nois surround nosneak easymotion<CR>");
        VimOptions o = r.engine().options();
        assertFalse(o.wrapscan);
        assertFalse(o.incsearch);
        assertTrue(o.surround);
        assertFalse(o.sneak);
        assertTrue(o.easymotion);
        VimEngineTest.type(r.engine(), r.host(), ":set scs? surround? sneak? easymotion? hls? is?<CR>");
        assertEquals("info.optionOff", r.host().lastMessage);
        VimEngineTest.type(r.engine(), r.host(), ":set frob<CR>");
        assertEquals("error.unknownOption", r.host().lastMessage);
        VimEngineTest.type(r.engine(), r.host(), ":set \" only a comment<CR>");
        assertEquals("error.unknownOption", r.host().lastMessage, "a comment alone sets nothing");
    }

    @Test
    void nohlsearchClearsTheHighlightAtOnce() {
        VimEngineTest.Run r = run("|a", ":set hls<CR>/a<CR>");
        assertNotNull(r.host().highlight);
        VimEngineTest.type(r.engine(), r.host(), ":set nohls<CR>");
        assertNull(r.host().highlight);
    }

    @Test
    void editorOptionsGoToTheHostWhichMayNotHaveThem() {
        assertEquals("error.unknownOption", message("|a", ":set nu<CR>"), "the fake host has no options");
        assertEquals("error.unknownOption", message("|a", ":set nonu<CR>"));
        assertEquals("info.optionOff", message("|a", ":set wrap?<CR>"));
        assertEquals("info.optionOff", message("|a", ":set number?<CR>"));
    }

    // --- :source, :let, :map -----------------------------------------------------------------------------------

    @Test
    void sourceReadsAFileTheHostHas() {
        VimEngineTest.Run r = run("|a", "");
        r.host().files.put("my.vim", "set ic\nnnoremap Q dd\n");
        VimEngineTest.type(r.engine(), r.host(), ":so my.vim<CR>");
        assertEquals("info.sourced", r.host().lastMessage);
        assertTrue(r.engine().options().ignoreCase);
        assertEquals("error.cannotOpen", message("|a", ":so other.vim<CR>"));
        assertEquals("error.cannotOpen", message("|a", ":source<CR>"), "% is the buffer's own file: none here");
    }

    @Test
    void badLetAndMapArgumentsSaySo() {
        assertEquals("error.badArgument", message("|a", ":let x<CR>"));
        assertEquals("error.badArgument", message("|a", ":unmap<CR>"));
    }

    // --- Tab completion ----------------------------------------------------------------------------------------

    @Test
    void completionNeedsLettersAndSomethingLonger() {
        assertNull(ExCommands.complete(""));
        assertNull(ExCommands.complete("s x"));
        assertNull(ExCommands.complete("s1"));
        assertNull(ExCommands.complete("nohlsearch"), "already a full name");
        assertEquals("substitute", ExCommands.complete("subs"));
    }
}
