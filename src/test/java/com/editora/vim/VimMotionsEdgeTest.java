package com.editora.vim;

import java.util.function.ToIntBiFunction;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.vim;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link Motions} called directly at the document's edges, on empty lines and with the flags the engine passes for
 * operators ({@code eol} for {@code dw}, {@code stop} for {@code cw}); {@code |} marks the offset before and after,
 * {@code FAIL} a motion Vim beeps at.
 */
class VimMotionsEdgeTest {

    private static String move(String marked, ToIntBiFunction<VimBuffer, Integer> motion) {
        int at = marked.indexOf('|');
        VimTextBuffer b = new VimTextBuffer(marked.substring(0, at) + marked.substring(at + 1));
        int r = motion.applyAsInt(b, at);
        if (r == Motions.FAIL) {
            return "FAIL";
        }
        String t = b.toString();
        return t.substring(0, r) + "|" + t.substring(r);
    }

    // --- words ---------------------------------------------------------------------------------------------------

    @Test
    void wordForwardStopsAtTheDocumentEndOrTheLineEndForAnOperator() {
        assertEquals("ab|", move("ab|", (b, o) -> Motions.wordForward(b, o, 1, false, false)));
        assertEquals("ab|", move("a|b", (b, o) -> Motions.wordForward(b, o, 1, false, false)), "the last word");
        assertEquals("ab|\ncd", move("a|b\ncd", (b, o) -> Motions.wordForward(b, o, 1, false, true)), "dw: line end");
        assertEquals("ab\n|cd", move("a|b\ncd", (b, o) -> Motions.wordForward(b, o, 1, false, false)));
        assertEquals("a|\nb", move("|a\nb", (b, o) -> Motions.wordForward(b, o, 1, false, true)));
        assertEquals("a  |\nb", move("a|  \nb", (b, o) -> Motions.wordForward(b, o, 1, false, true)));
        assertEquals("a.b |c", move("|a.b c", (b, o) -> Motions.wordForward(b, o, 1, true, false)), "W: a WORD");
        assertEquals("a|.b c", move("|a.b c", (b, o) -> Motions.wordForward(b, o, 1, false, false)), "w: a word");
        assertEquals("ab cd|\nef", move("|ab cd\nef", (b, o) -> Motions.wordForward(b, o, 2, false, true)));
    }

    @Test
    void wordEndFailsAtTheEndAndCwStaysOnALastCharacter() {
        assertEquals("FAIL", move("ab|", (b, o) -> Motions.wordEnd(b, o, 1, false, false)));
        assertEquals("a|b c", move("a|b c", (b, o) -> Motions.wordEnd(b, o, 1, false, true)), "cw on a word's end");
        assertEquals("ab |c", move("a|b c", (b, o) -> Motions.wordEnd(b, o, 1, false, false)));
        assertEquals("ab c|d", move("a|b cd", (b, o) -> Motions.wordEnd(b, o, 2, false, true)));
        assertEquals("ab  |", move("a|b  ", (b, o) -> Motions.wordEnd(b, o, 1, false, false)), "only blanks left");
        assertEquals("a|.b", move("|a.b", (b, o) -> Motions.wordEnd(b, o, 1, false, false)), "e: the punctuation");
        assertEquals("a.|b", move("|a.b", (b, o) -> Motions.wordEnd(b, o, 1, true, false)), "E: the WORD's end");
    }

    @Test
    void wordBackwardFailsAtTheStartAndStopsOnEmptyLines() {
        assertEquals("FAIL", move("|ab", (b, o) -> Motions.wordBackward(b, o, 1, false)));
        assertEquals("|\na", move("\n|a", (b, o) -> Motions.wordBackward(b, o, 1, false)), "an empty line is a word");
        assertEquals("|\na", move("\n|a", (b, o) -> Motions.wordBackward(b, o, 2, false)), "then the start");
        assertEquals("|  a", move("  |a", (b, o) -> Motions.wordBackward(b, o, 1, false)), "only blanks before");
        assertEquals("|a.b", move("a.b|", (b, o) -> Motions.wordBackward(b, o, 1, true)));
    }

    @Test
    void wordEndBackwardFailsAtTheStartAndStopsOnEmptyLines() {
        assertEquals("FAIL", move("|ab", (b, o) -> Motions.wordEndBackward(b, o, 1, false)));
        assertEquals("|\na", move("\n|a", (b, o) -> Motions.wordEndBackward(b, o, 2, false)));
        assertEquals("| a", move(" |a", (b, o) -> Motions.wordEndBackward(b, o, 1, false)));
        assertEquals("|ab", move("a|b", (b, o) -> Motions.wordEndBackward(b, o, 1, false)), "within the first word");
    }

    // --- within a line -------------------------------------------------------------------------------------------

    @Test
    void lastNonBlankSkipsTrailingSpacesAndTabs() {
        VimTextBuffer b = new VimTextBuffer("ab \t \n   \n");
        assertEquals(1, Motions.lastNonBlank(b, 0));
        assertEquals(b.lineStart(1), Motions.lastNonBlank(b, 1), "a blank line: its start");
        assertEquals(b.lineStart(2), Motions.lastNonBlank(b, 2), "an empty line: its start");
        assertEquals(b.lineStart(1) + 2, Motions.lastChar(b, 1));
        assertEquals(b.lineStart(2), Motions.lastChar(b, 2));
        assertEquals("a|b  ", vim("|ab  ", "g_"));
    }

    @Test
    void findCharRepeatsAndStopsAtTheLineEdges() {
        VimTextBuffer b = new VimTextBuffer("a,b,c");
        assertEquals(2, Motions.findChar(b, 0, 1, ',', true, true, true), "; after t skips an adjacent target");
        VimTextBuffer twice = new VimTextBuffer("a,,b");
        assertEquals(1, Motions.findChar(twice, 0, 1, ',', true, true, true));
        assertEquals(0, Motions.findChar(twice, 0, 1, ',', true, true, false), "t, itself stays");
        assertEquals(1, Motions.findChar(twice, 0, 2, ',', true, true, true), "with a count nothing is skipped");
        assertEquals(Motions.FAIL, Motions.findChar(b, 4, 1, ',', true, true, true), "at the end: none after");
        assertEquals(Motions.FAIL, Motions.findChar(b, 0, 1, ',', false, true, true), "at the start: none before");
        assertEquals(2, Motions.findChar(b, 3, 1, ',', false, true, true), "T, then ; from just after a comma");
        assertEquals(Motions.FAIL, Motions.findChar(b, 0, 3, ',', true, false, false), "only two commas");
    }

    @Test
    void displayColumnsCountTabsToTheNextStop() {
        assertEquals(2, Motions.displayCol("ab", 5, 4), "past the end: the line's width");
        assertEquals(4, Motions.displayCol("\tx", 1, 4));
        assertEquals(5, Motions.displayCol("a\tb", 3, 4));
        assertEquals(1, Motions.colForDisplay("\tx", 4, 4));
        assertEquals(0, Motions.colForDisplay("\tx", 2, 4), "inside the tab: the tab");
        assertEquals(2, Motions.colForDisplay("ab", 9, 4), "past the end: the length");
    }

    // --- paragraphs and sentences --------------------------------------------------------------------------------

    @Test
    void paragraphsLeaveEmptyLinesAndStopAtTheEdges() {
        assertEquals("\n|\na", move("\n\n|a", (b, o) -> Motions.paragraph(b, o, 1, false)));
        assertEquals("|\n\na", move("\n\n|a", (b, o) -> Motions.paragraph(b, o, 2, false)), "leaves the empty lines");
        assertEquals("a\n\n|", move("|a\n\n", (b, o) -> Motions.paragraph(b, o, 2, true)), "the last line is empty");
        assertEquals("a\nb|", move("|a\nb", (b, o) -> Motions.paragraph(b, o, 1, true)), "no empty line: the end");
        assertEquals("|a\nb", move("a\n|b", (b, o) -> Motions.paragraph(b, o, 1, false)));
        assertEquals(
                "a\n\n\n|", move("a\n|\n\n", (b, o) -> Motions.paragraph(b, o, 1, true)), "empty lines: to the end");
    }

    @Test
    void sentenceForwardAtTheEndAndAfterEmptyLines() {
        assertEquals("FAIL", move("One.|", (b, o) -> Motions.sentence(b, o, 1, true)));
        assertEquals("One.|", move("|One.", (b, o) -> Motions.sentence(b, o, 1, true)), "no next: the end");
        assertEquals("One.|", move("|One.", (b, o) -> Motions.sentence(b, o, 3, true)));
        assertEquals("\n\n|One.", move("|\n\nOne.", (b, o) -> Motions.sentence(b, o, 1, true)), "after empty lines");
        assertEquals("\n  |One.", move("|\n  One.", (b, o) -> Motions.sentence(b, o, 1, true)), "its first non-blank");
        assertEquals("a\n|\nb", move("|a\n\nb", (b, o) -> Motions.sentence(b, o, 1, true)), "an empty line ends one");
        assertEquals("(a.) |B", move("|(a.) B", (b, o) -> Motions.sentence(b, o, 1, true)), "closing marks");
        assertEquals("\"a.\"\t|B", move("|\"a.\"\tB", (b, o) -> Motions.sentence(b, o, 1, true)), "a tab after");
        assertEquals("a.b C|", move("|a.b C", (b, o) -> Motions.sentence(b, o, 1, true)), "no blank after: no end");
        assertEquals("a.\n|\nb", move("|a.\n\nb", (b, o) -> Motions.sentence(b, o, 1, true)), "then an empty line");
        assertEquals("a.  |", move("|a.  ", (b, o) -> Motions.sentence(b, o, 1, true)), "then only blanks");
    }

    @Test
    void sentenceBackwardAtTheStartAndAcrossParagraphs() {
        assertEquals("FAIL", move("|One.", (b, o) -> Motions.sentence(b, o, 1, false)));
        assertEquals("|One. Two.", move("One. |Two.", (b, o) -> Motions.sentence(b, o, 5, false)));
        assertEquals("One.\n|\nTwo.", move("One.\n\n|Two.", (b, o) -> Motions.sentence(b, o, 1, false)));
        assertEquals("|One.\n\nTwo.", move("One.\n\n|Two.", (b, o) -> Motions.sentence(b, o, 2, false)));
        assertEquals("|  a", move("  |a", (b, o) -> Motions.sentence(b, o, 1, false)), "on the first non-blank");
        assertEquals("FAIL", move("|  a", (b, o) -> Motions.sentence(b, o, 1, false)));
    }

    // --- brackets ------------------------------------------------------------------------------------------------

    @Test
    void anUnbalancedBracketHasNoMatch() {
        assertEquals("FAIL", move("|(a", (b, o) -> Motions.matchPair(b, o)));
        assertEquals("FAIL", move("a|)", (b, o) -> Motions.matchPair(b, o)));
        assertEquals("(a\n|)", move("|(a\n)", (b, o) -> Motions.matchPair(b, o)), "across lines");
        assertEquals("|{a\n}", move("{a\n|}", (b, o) -> Motions.matchPair(b, o)));
        assertEquals("[[a]|]", move("|[[a]]", (b, o) -> Motions.matchPair(b, o)), "nested");
    }
}
