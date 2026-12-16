package com.editora.markdown;

import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The table edits of {@link MarkdownTable} on the shapes the main test leaves out: ragged rows, rows without outer
 * pipes, indented tables, escaped pipes at a row's end, the delimiter row as the caret's line, and CSV edges.
 */
class MarkdownTableMoreTest {

    /** A {@link MarkdownTable.Nav} as text with {@code ‸} at its caret. */
    private static String at(MarkdownTable.Nav n) {
        return n == null
                ? null
                : n.block().substring(0, n.caret()) + "‸" + n.block().substring(n.caret());
    }

    private static final String T = "| a | b |\n|---|---|\n| 1 | 2 |";

    /** A header of two cells over a delimiter row and a body row of one each. */
    private static final String RAGGED = "| a | b |\n|---|\n| 1 |";

    // --- input that is no table ---------------------------------------------------------------------------

    @Test
    void rowsAndBoundsOfWhatIsNoTable() {
        assertFalse(MarkdownTable.isRow(null));
        assertFalse(MarkdownTable.isRow("   "));
        assertTrue(MarkdownTable.isRow("a|b"));
        assertNull(MarkdownTable.blockBounds(null, 0));
        assertNull(MarkdownTable.blockBounds(T, -1));
        assertNull(MarkdownTable.blockBounds(T, T.length() + 1));
        assertNull(MarkdownTable.reflow(null));
        assertEquals("| a |\n| b |", MarkdownTable.reflow("| a |\n| b |"), "no delimiter row: left alone");
    }

    @Test
    void everyEditRefusesRowsWithoutADelimiterRow() {
        String rows = "| a | b |\n| 1 | 2 |";
        int caret = rows.indexOf('1');
        List<Function<String, MarkdownTable.Nav>> edits = List.of(
                b -> MarkdownTable.enter(b, caret),
                b -> MarkdownTable.addRow(b, caret),
                b -> MarkdownTable.deleteRow(b, caret),
                b -> MarkdownTable.addColumn(b, caret),
                b -> MarkdownTable.deleteColumn(b, caret),
                b -> MarkdownTable.setAlignment(b, caret, MarkdownTable.Align.LEFT),
                b -> MarkdownTable.addRowAbove(b, caret),
                b -> MarkdownTable.addColumnLeft(b, caret),
                b -> MarkdownTable.sort(b, caret, true),
                b -> MarkdownTable.moveRow(b, caret, true),
                b -> MarkdownTable.reflowAt(b, caret),
                b -> MarkdownTable.tab(b, caret, false));
        for (Function<String, MarkdownTable.Nav> edit : edits) {
            assertNull(edit.apply(rows));
        }
        assertNull(MarkdownTable.tab("> | a |\n> | b |", 3, true), "in a blockquote too");
    }

    @Test
    void sizesBelowOneAreRefused() {
        assertNull(MarkdownTable.parseSize("0x3"));
        assertNull(MarkdownTable.parseSize("3x0"));
    }

    // --- container prefixes -------------------------------------------------------------------------------

    @Test
    void anIndentOnlyFromTheSecondRowIsKeptOnTheRowsThatHaveIt() {
        assertEquals("| a   |\n  | --- |\n  | 1   |", MarkdownTable.reflow("| a |\n  |---|\n  | 1 |"));
    }

    @Test
    void leavingAnIndentedTableLeavesNoIndentBehind() {
        String block = "  | a |\n  |---|\n  | 1 |\n  |   |";
        assertEquals("  | a   |\n  | --- |\n  | 1   |\n‸", at(MarkdownTable.enter(block, block.length())));
    }

    // --- the caret on the delimiter row, Shift-Tab back over it -------------------------------------------

    @Test
    void reflowWithTheCaretOnTheDelimiterRowPutsItAtTheDashes() {
        assertEquals("| a   | b   |\n| ‸--- | --- |\n| 1   | 2   |", at(MarkdownTable.reflowAt(T, T.indexOf('-') + 1)));
    }

    @Test
    void enterOnTheDelimiterRowGoesToTheFirstBodyCell() {
        assertEquals("| a   | b   |\n| --- | --- |\n| ‸1   | 2   |", at(MarkdownTable.enter(T, T.indexOf('-') + 1)));
    }

    @Test
    void shiftTabFromABodyRowsFirstCellSkipsTheDelimiterRow() {
        assertEquals("| a   | ‸b   |\n| --- | --- |\n| 1   | 2   |", at(MarkdownTable.tab(T, T.indexOf('1'), false)));
        assertEquals(
                "| ‸a   | b   |\n| --- | --- |\n| 1   | 2   |",
                at(MarkdownTable.tab(T, 2, false)),
                "the first cell has nothing before it");
    }

    @Test
    void aRowAddedFromTheHeaderBecomesTheFirstBodyRow() {
        assertEquals("| a   | b   |\n| --- | --- |\n| ‸    |     |\n| 1   | 2   |", at(MarkdownTable.addRow(T, 2)));
    }

    // --- ragged rows ----------------------------------------------------------------------------------------

    @Test
    void raggedRowsAreFilledOut() {
        assertEquals("| a   | b   |\n| --- | --- |\n| 1   |     |", MarkdownTable.reflow(RAGGED));
        int one = RAGGED.indexOf('1');
        assertEquals(
                "| a   |     | b   |\n| --- | --- | --- |\n| 1   | ‸    |     |",
                at(MarkdownTable.addColumn(RAGGED, one)));
        assertEquals("| b   |\n| --- |\n| ‸    |", at(MarkdownTable.deleteColumn(RAGGED, one)));
        assertEquals(
                "| a   |   ‸b |\n| --- | --: |\n| 1   |     |",
                at(MarkdownTable.setAlignment(RAGGED, RAGGED.indexOf('b'), MarkdownTable.Align.RIGHT)));
        assertEquals(
                "| b   | ‸a   |\n| --- | --- |\n|     | 1   |",
                at(MarkdownTable.moveColumn(RAGGED, RAGGED.indexOf('a'), false)));
    }

    @Test
    void everyAlignmentWritesItsDelimiterCell() {
        String t = "| a |\n|:-:|\n| 1 |";
        assertEquals(
                "| a   |\n| --- |\n| 1   |",
                MarkdownTable.setAlignment(t, 2, MarkdownTable.Align.NONE).block());
        assertEquals(
                "| a   |\n| :-- |\n| 1   |",
                MarkdownTable.setAlignment(t, 2, MarkdownTable.Align.LEFT).block());
        assertEquals(
                "|   a |\n| --: |\n|   1 |",
                MarkdownTable.setAlignment(t, 2, MarkdownTable.Align.RIGHT).block());
        assertEquals(
                "|  a  |\n| :-: |\n|  1  |",
                MarkdownTable.setAlignment(t, 2, MarkdownTable.Align.CENTER).block());
    }

    // --- rows without outer pipes, escaped pipes ------------------------------------------------------------

    @Test
    void tabInATableWithoutOuterPipes() {
        String t = "a | b\n---|---\n1 | 2";
        assertEquals("| a   | ‸b   |\n| --- | --- |\n| 1   | 2   |", at(MarkdownTable.tab(t, 0, true)));
    }

    @Test
    void tabOutOfACellHoldingAnEscapedPipe() {
        String t = "| a\\|b | c |\n|---|---|\n| 1 | 2 |";
        assertEquals(
                "| a\\|b | ‸c   |\n| ---- | --- |\n| 1    | 2   |", at(MarkdownTable.tab(t, t.indexOf("b |"), true)));
    }

    @Test
    void anEscapedPipeAtTheEndOfARowIsContent() {
        assertEquals("| a   | b \\| |\n| --- | ---- |", MarkdownTable.reflow("| a | b \\|\n|---|---|"));
    }

    @Test
    void aBackslashBeforeAnythingButAPipeStaysABackslash() {
        assertEquals("| a\\b | c\\  |\n| --- | --- |", MarkdownTable.reflow("| a\\b | c\\\n|---|---|"));
    }

    // --- sorting order --------------------------------------------------------------------------------------

    @Test
    void emptyCellsAreLastAndTextFollowsNumbersInEitherDirection() {
        assertEquals(0, MarkdownTable.compareCells("", " ", true));
        assertTrue(MarkdownTable.compareCells("", "x", true) > 0);
        assertTrue(MarkdownTable.compareCells("x", "", false) < 0, "empty last even when descending");
        assertTrue(MarkdownTable.compareCells("seven", "7", true) > 0);
        assertTrue(MarkdownTable.compareCells("seven", "7", false) < 0, "descending reverses numbers and text");
        assertTrue(MarkdownTable.compareCells("b", "A", true) > 0);
    }

    // --- CSV ------------------------------------------------------------------------------------------------

    @Test
    void csvOfOnlyBlankRecordsIsNoTable() {
        assertNull(MarkdownTable.fromCsv(" ,\n"));
        assertEquals("| a   | b   |\n| --- | --- |\n| 1   | 2   |", MarkdownTable.fromCsv("a,b\n1,2\n,\n"));
    }

    @Test
    void csvDelimiterIsTheMostFrequentOne() {
        assertEquals(
                "| a\tb | c   | d   |\n| --- | --- | --- |\n| 1\t2 | 3   | 4   |",
                MarkdownTable.fromCsv("a\tb,c,d\n1\t2,3,4"),
                "more commas than tabs");
        assertEquals(
                "| a\tb | c   | d   |\n| --- | --- | --- |\n| 1\t2 | 3   | 4   |",
                MarkdownTable.fromCsv("a\tb;c;d\n1\t2;3;4"),
                "more semicolons than tabs");
    }

    @Test
    void csvQuotesLineEndingsAndStrayQuotes() {
        assertEquals("| h   |\n| --- |", MarkdownTable.fromCsv("\"h\""), "a quote closed at the very end");
        assertEquals(
                "| a\"b | c   |\n| --- | --- |\n| 1   | 2   |",
                MarkdownTable.fromCsv("a\"b,c\n1,2"),
                "a quote inside a field is text");
        assertEquals("| a   | b   |\n| --- | --- |\n| 1   | 2   |", MarkdownTable.fromCsv("a,b\r\n1,2\r\n"));
    }

    @Test
    void toCsvSkipsBlankLinesAndQuotesQuotesAndCarriageReturns() {
        assertNull(MarkdownTable.toCsv(null));
        assertEquals("a", MarkdownTable.toCsv("| a |\n|---|\n"));
        assertEquals("\"say \"\"hi\"\"\",\"a\rb\"", MarkdownTable.toCsv("| say \"hi\" | a\rb |\n|---|---|"));
    }

    // --- display width --------------------------------------------------------------------------------------

    @Test
    void combiningMarksAndFormatCharactersTakeNoColumn() {
        assertEquals(1, MarkdownTable.displayWidth("e\u0301"));
        assertEquals(2, MarkdownTable.displayWidth("a\u200Bb"));
    }
}
