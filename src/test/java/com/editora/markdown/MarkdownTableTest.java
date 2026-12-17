package com.editora.markdown;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkdownTableTest {

    @Test
    void reflowPadsColumnsToEqualWidth() {
        String in = "| a | b |\n|---|---|\n| 1 | 22 |";
        String out = "| a   | b   |\n| --- | --- |\n| 1   | 22  |";
        assertEquals(out, MarkdownTable.reflow(in));
    }

    @Test
    void reflowHonorsAlignment() {
        String in = "| h |\n|:-:|\n| x |";
        String out = "|  h  |\n| :-: |\n|  x  |";
        assertEquals(out, MarkdownTable.reflow(in));
    }

    @Test
    void reflowLeftAndRightAlignment() {
        String in = "| a | b |\n| :-- | --: |\n| x | y |";
        // col0 left-aligned, col1 right-aligned (applies to every row including the header)
        assertEquals("| a   |   b |\n| :-- | --: |\n| x   |   y |", MarkdownTable.reflow(in));
    }

    @Test
    void nonTableLeftUnchanged() {
        assertEquals("just text", MarkdownTable.reflow("just text"));
        // pipes but no delimiter row → not a GFM table
        assertEquals("| a | b |", MarkdownTable.reflow("| a | b |"));
    }

    @Test
    void blockBoundsFindsContiguousRows() {
        String text = "pre\n| a | b |\n|---|---|\nafter";
        int[] b = MarkdownTable.blockBounds(text, 5);
        assertArrayEquals(new int[] {4, 23}, b);
        assertEquals("| a | b |\n|---|---|", text.substring(b[0], b[1]));
    }

    @Test
    void blockBoundsNullOffTable() {
        String text = "pre\n| a | b |\nafter";
        assertNull(MarkdownTable.blockBounds(text, 1)); // caret in "pre"
    }

    @Test
    void tabMovesToNextCellAndReflows() {
        String block = "| a | b |\n|---|---|\n| 1 | 22 |";
        MarkdownTable.Nav nav = MarkdownTable.tab(block, 2, true); // caret in header cell "a"
        assertEquals("| a   | b   |\n| --- | --- |\n| 1   | 22  |", nav.block());
        assertEquals('b', nav.block().charAt(nav.caret()));
    }

    @Test
    void shiftTabMovesToPreviousCell() {
        String block = "| a   | b   |\n| --- | --- |\n| 1   | 22  |";
        MarkdownTable.Nav nav = MarkdownTable.tab(block, 8, false); // caret in header cell "b"
        assertEquals('a', nav.block().charAt(nav.caret()));
    }

    @Test
    void tabWrapsToNextRowSkippingDelimiter() {
        String block = "| a | b |\n|---|---|\n| 1 | 2 |";
        MarkdownTable.Nav nav = MarkdownTable.tab(block, 6, true); // last header cell → first data cell
        assertEquals('1', nav.block().charAt(nav.caret()));
    }

    @Test
    void tabPastLastCellAppendsRow() {
        String block = "| a | b |\n|---|---|\n| 1 | 2 |";
        MarkdownTable.Nav nav = MarkdownTable.tab(block, block.length() - 2, true);
        assertEquals(4, nav.block().split("\n", -1).length);
    }

    @Test
    void enterOnLastRowAddsRow() {
        String block = "| a | b |\n|---|---|\n| 1 | 2 |";
        MarkdownTable.Nav nav = MarkdownTable.enter(block, block.length() - 1);
        assertEquals(4, nav.block().split("\n", -1).length);
    }

    @Test
    void enterMidTableMovesToTheRowBelowInsteadOfSplittingTheRow() {
        String block = "| a | b |\n|---|---|\n| 1 | 2 |\n| 3 | 4 |";
        assertEquals("| a   | b   |\n| --- | --- |\n| ‸1   | 2   |\n| 3   | 4   |", at(MarkdownTable.enter(block, 2)));
        assertEquals(
                "| a   | b   |\n| --- | --- |\n| 1   | 2   |\n| 3   | ‸4   |",
                at(MarkdownTable.enter(block, block.indexOf("2"))));
    }

    /** A {@link MarkdownTable.Nav} as text with {@code ‸} at its caret. */
    private static String at(MarkdownTable.Nav n) {
        return n == null
                ? null
                : n.block().substring(0, n.caret()) + "‸" + n.block().substring(n.caret());
    }

    @Test
    void enterOnAnEmptyLastRowLeavesTheTable() {
        // It used to add another empty row every time; at the end of a file there was no way out.
        String block = "| a | b |\n|---|---|\n| 1 | 2 |\n|   |   |";
        assertEquals(
                "| a   | b   |\n| --- | --- |\n| 1   | 2   |\n‸", at(MarkdownTable.enter(block, block.length() - 3)));
        String headerOnly = "| a | b |\n|---|---|";
        assertEquals(
                "| a   | b   |\n| --- | --- |\n| ‸    |     |",
                at(MarkdownTable.enter(headerOnly, headerOnly.length())));
    }

    @Test
    void theTableStartsOneLineAboveItsDelimiterRow() {
        String doc = "see a | b\n| a | b |\n|---|---|\n| 1 | 2 |\nnext a|b\n";
        int[] b = MarkdownTable.blockBounds(doc, doc.indexOf("| 1"));
        assertEquals("| a | b |\n|---|---|\n| 1 | 2 |\nnext a|b", doc.substring(b[0], b[1]));
        assertNull(MarkdownTable.blockBounds(doc, 2), "a prose line above the header is not a row");
        assertNull(MarkdownTable.blockBounds("| a | b |\n| c | d |", 2), "no delimiter row: not a table");
    }

    @Test
    void aHeaderOfDashesIsNotTheDelimiterRow() {
        assertEquals(
                "| -   | -   |\n| --- | --- |\n| x   | y   |", MarkdownTable.reflow("| - | - |\n|---|---|\n| x | y |"));
    }

    @Test
    void aTableInABlockquoteKeepsItsPrefix() {
        String block = "> | a | b |\n> |---|---|\n> | 1 | 2 |";
        assertEquals("> | a   | b   |\n> | --- | --- |\n> | 1   | 2   |", MarkdownTable.reflow(block));
        assertEquals("> | a   | ‸b   |\n> | --- | --- |\n> | 1   | 2   |", at(MarkdownTable.tab(block, 4, true)));
        assertEquals(
                "> | a   | b   |\n> | --- | --- |\n> | 1   | 2   |\n> | ‸    |     |",
                at(MarkdownTable.addRow(block, block.length() - 2)));
        assertEquals("a,b\n1,2", MarkdownTable.toCsv(block));
        String doc = "text\n\n" + block + "\n";
        int[] b = MarkdownTable.blockBounds(doc, doc.indexOf("| 1"));
        assertEquals(block, doc.substring(b[0], b[1]));
        String leaving = block + "\n> |   |   |";
        assertEquals(
                "> | a   | b   |\n> | --- | --- |\n> | 1   | 2   |\n> ‸",
                at(MarkdownTable.enter(leaving, leaving.length())));
    }

    @Test
    void aTableStartedOnAListMarkerLineKeepsTheMarker() {
        String block = "- | a | b |\n  |---|---|\n  | 1 | 2 |";
        assertEquals("- | a   | b   |\n  | --- | --- |\n  | 1   | 2   |", MarkdownTable.reflow(block));
        assertEquals(
                "- | a   | b   |\n  | --- | --- |\n  | 1   | ‸2   |",
                at(MarkdownTable.tab(block, block.indexOf("1"), true)));
        String indented = "  | a | b |\n  |---|---|\n  | 1 | 2 |";
        assertEquals(
                "  | a   |     | b   |\n  | --- | --- | --- |\n  | 1   | ‸    | 2   |",
                at(MarkdownTable.addColumn(indented, indented.indexOf("1"))));
    }

    @Test
    void tabOnTheDelimiterRowLeavesIt() {
        String block = "| a | b |\n|---|---|\n| 1 | 2 |";
        assertEquals("| a   | b   |\n| --- | --- |\n| ‸1   | 2   |", at(MarkdownTable.tab(block, 12, true)));
        assertEquals("| a   | ‸b   |\n| --- | --- |\n| 1   | 2   |", at(MarkdownTable.tab(block, 12, false)));
        String noBody = "| a | b |\n|---|---|";
        assertEquals("| a   | b   |\n| --- | --- |\n| ‸    |     |", at(MarkdownTable.tab(noBody, 12, true)));
    }

    @Test
    void tabInFrontOfTheOpeningPipeGoesToTheFirstCell() {
        String block = "| a | b |\n|---|---|\n| 1 | 2 |";
        assertEquals(
                "| a   | b   |\n| --- | --- |\n| ‸1   | 2   |",
                at(MarkdownTable.tab(block, block.indexOf("| 1"), true)));
    }

    @Test
    void columnsAreAlignedByDisplayWidth() {
        assertEquals(14, MarkdownTable.displayWidth("日本語テキスト"));
        assertEquals(1, MarkdownTable.displayWidth("e\u0301"), "a combining accent takes no column");
        assertEquals(2, MarkdownTable.displayWidth("😀"));
        assertEquals(3, MarkdownTable.displayWidth("abc"));
        assertEquals(
                "| 名前           | n   |\n| -------------- | --- |\n| 日本語テキスト | 1   |\n| ab             | 2   |",
                MarkdownTable.reflow("| 名前 | n |\n|---|---|\n| 日本語テキスト | 1 |\n| ab | 2 |"));
    }

    @Test
    void reflowKeepsTheCaretInItsCell() {
        String block = "| a | b |\n|---|---|\n| long cell | 2 |";
        assertEquals(
                "| a         | b   |\n| --------- | --- |\n| long ‸cell | 2   |",
                at(MarkdownTable.reflowAt(block, block.indexOf("cell"))));
        assertEquals(
                "| a         | ‸b   |\n| --------- | --- |\n| long cell | 2   |", at(MarkdownTable.reflowAt(block, 6)));
        assertNull(MarkdownTable.reflowAt("| a | b |", 2));
    }

    @Test
    void generatedHeadersCanBeLocalised() {
        assertEquals(
                "| Spalte 1 |\n| -------- |",
                MarkdownTable.generate(1, 1, i -> "Spalte " + i).block());
    }

    @Test
    void csvImportDropsTheByteOrderMarkAndReadsAQuoteAfterABlank() {
        assertEquals("| a   | b   |\n| --- | --- |\n| 1   | 2   |", MarkdownTable.fromCsv("\uFEFFa,b\n1,2"));
        assertEquals("| a   | b,c |\n| --- | --- |\n| 1   | 2   |", MarkdownTable.fromCsv("a, \"b,c\"\n1,2"));
    }

    @Test
    void tabReturnsNullOutsideTable() {
        assertNull(MarkdownTable.tab("not a table", 3, true));
    }

    private static int columns(String headerLine) {
        return (int) headerLine.chars().filter(c -> c == '|').count() - 1;
    }

    @Test
    void generateBuildsAlignedSkeleton() {
        MarkdownTable.Nav g = MarkdownTable.generate(3, 2); // 3 rows incl. header, 2 cols
        String[] lines = g.block().split("\n", -1);
        assertEquals(4, lines.length); // header + delimiter + 2 body rows
        assertTrue(lines[0].contains("Column 1") && lines[0].contains("Column 2"));
        assertEquals('C', g.block().charAt(g.caret())); // caret in the first header cell
    }

    @Test
    void addRowInsertsAndDeleteRemoves() {
        String block = "| a | b |\n|---|---|\n| 1 | 2 |";
        MarkdownTable.Nav add = MarkdownTable.addRow(block, block.length() - 2); // caret in the data row
        assertEquals(4, add.block().split("\n", -1).length);
        MarkdownTable.Nav del = MarkdownTable.deleteRow(add.block(), add.caret());
        assertEquals(3, del.block().split("\n", -1).length);
    }

    @Test
    void deleteRowRefusesHeaderAndDelimiter() {
        String block = "| a | b |\n|---|---|\n| 1 | 2 |";
        assertNull(MarkdownTable.deleteRow(block, 2)); // header row
        assertNull(MarkdownTable.deleteRow(block, 12)); // delimiter row
    }

    @Test
    void addColumnAndDeleteColumn() {
        String block = "| a | b |\n|---|---|\n| 1 | 2 |";
        MarkdownTable.Nav add = MarkdownTable.addColumn(block, 2); // caret in col 0
        assertEquals(3, columns(add.block().split("\n", -1)[0]));
        MarkdownTable.Nav del = MarkdownTable.deleteColumn(add.block(), 2);
        assertEquals(2, columns(del.block().split("\n", -1)[0]));
    }

    @Test
    void deleteColumnRefusesLastColumn() {
        assertNull(MarkdownTable.deleteColumn("| a |\n|---|\n| 1 |", 2));
    }

    @Test
    void setAlignmentRewritesDelimiterCell() {
        String block = "| a | b |\n|---|---|\n| 1 | 2 |";
        MarkdownTable.Nav nav = MarkdownTable.setAlignment(block, 2, MarkdownTable.Align.CENTER); // col 0
        assertTrue(nav.block().split("\n", -1)[1].startsWith("| :-")); // col 0 now centered
    }

    @Test
    void parseSizeAcceptsNxNAndRejectsGarbage() {
        assertArrayEquals(new int[] {4, 4}, MarkdownTable.parseSize("4x4"));
        assertArrayEquals(new int[] {3, 2}, MarkdownTable.parseSize(" 3 X 2 "));
        assertArrayEquals(new int[] {2, 5}, MarkdownTable.parseSize("2×5"));
        assertArrayEquals(
                new int[] {MarkdownTable.MAX_SIZE, MarkdownTable.MAX_SIZE}, MarkdownTable.parseSize("999x999"));
        assertNull(MarkdownTable.parseSize("4"));
        assertNull(MarkdownTable.parseSize("4x"));
        assertNull(MarkdownTable.parseSize("0x3"));
        assertNull(MarkdownTable.parseSize("axb"));
        assertNull(MarkdownTable.parseSize(null));
    }

    @Test
    void fromCsvProducesValidGfmTableWithHeaderRow() {
        String t = MarkdownTable.fromCsv("Name,Age\nAlice,30");
        String[] lines = t.split("\n");
        assertEquals(3, lines.length);
        assertTrue(lines[0].contains("Name") && lines[0].contains("Age"), lines[0]);
        assertTrue(lines[1].replace(" ", "").matches("\\|-+\\|-+\\|"), lines[1]); // delimiter row
        assertTrue(lines[2].contains("Alice") && lines[2].contains("30"), lines[2]);
    }

    @Test
    void csvRoundTripsThroughTable() {
        // toCsv(fromCsv(csv)) is padding-agnostic, so it exercises both directions
        String csv = "Name,Age\nAlice,30\nBob,7";
        assertEquals(csv, MarkdownTable.toCsv(MarkdownTable.fromCsv(csv)));
    }

    @Test
    void fromCsvDetectsTabAndSemicolonDelimiters() {
        assertEquals("a,b,c\n1,2,3", MarkdownTable.toCsv(MarkdownTable.fromCsv("a\tb\tc\n1\t2\t3")));
        assertEquals("a,b\n1,2", MarkdownTable.toCsv(MarkdownTable.fromCsv("a;b\n1;2")));
    }

    @Test
    void csvHonorsQuotingAndEscapesPipes() {
        // a quoted comma, a doubled quote, and a literal pipe — round-trips exactly
        String csv = "h1,h2\n\"x, y\",\"say \"\"hi\"\"\"\na|b,c";
        assertEquals(csv, MarkdownTable.toCsv(MarkdownTable.fromCsv(csv)));
    }

    @Test
    void fromCsvPadsShortRowsAndReturnsNullWhenEmpty() {
        assertEquals("a,b,c\n1,,", MarkdownTable.toCsv(MarkdownTable.fromCsv("a,b,c\n1")));
        assertNull(MarkdownTable.fromCsv("   "));
        assertNull(MarkdownTable.fromCsv(null));
    }

    @Test
    void toCsvUnescapesPipesAndReturnsNullWhenNotATable() {
        assertEquals("a|b,c", MarkdownTable.toCsv("| a\\|b | c |\n| --- | --- |"));
        assertNull(MarkdownTable.toCsv("just some text\nno table here"));
    }

    /**
     * {@code lastIndexOf} searches backward from *and including* {@code fromIndex}, so the old
     * {@code Math.max(0, caret - 1)} clamp made a caret at offset 0 find a leading newline — yielding
     * {@code substring(1, 0)}. It threw for any document starting with a blank line, table or not, and
     * {@code BufferTyping.applyEnter} calls this on every Enter in a Markdown buffer: Ctrl+Home then Enter
     * lost the keystroke and dumped an exception.
     */
    @Test
    void blockBoundsAtOffsetZeroOfADocStartingWithABlankLine() {
        assertNull(MarkdownTable.blockBounds("\n| a | b |\n|---|---|", 0));
        assertNull(MarkdownTable.blockBounds("\nplain text", 0));
        assertNull(MarkdownTable.blockBounds("\n", 0));
        assertArrayEquals(
                new int[] {1, 20},
                MarkdownTable.blockBounds("\n| a | b |\n|---|---|", 2),
                "the row itself still resolves");
    }

    /**
     * A cell may contain an escaped pipe ({@code \|}) — {@link MarkdownTable#fromCsv} emits them by design.
     * Splitting the row on every {@code |} cut such a cell in two and invented a column, so pressing Tab in a
     * table pasted from CSV silently corrupted it.
     */
    @Test
    void escapedPipesSurviveReflowAndNavigation() {
        String table = MarkdownTable.fromCsv("h1,h2\na|b,c");
        assertEquals("h1,h2\na|b,c", MarkdownTable.toCsv(table), "fromCsv → toCsv round-trips");
        String reflowed = MarkdownTable.reflow(table);
        assertEquals(
                2, MarkdownTable.reflow(reflowed).split("\n")[0].split("(?<!\\\\)\\|").length - 1, "still 2 columns");
        assertEquals("h1,h2\na|b,c", MarkdownTable.toCsv(reflowed), "reflow preserves the escaped pipe");
        assertEquals(reflowed, MarkdownTable.reflow(reflowed), "reflow is idempotent");
        MarkdownTable.Nav nav = MarkdownTable.tab(table, 2, true);
        assertEquals("h1,h2\na|b,c", MarkdownTable.toCsv(nav.block()), "Tab preserves it too");
    }

    /** An escaped pipe is two chars wide on emit, so the column must be padded to fit it. */
    @Test
    void escapedPipeCellFillsItsColumn() {
        String[] lines =
                MarkdownTable.reflow("| a\\|b | c |\n| --- | --- |\n| x | y |").split("\n");
        assertEquals(lines[0].length(), lines[1].length(), "header and delimiter rows line up");
        assertEquals(lines[0].length(), lines[2].length(), "body row lines up");
    }

    /** Deleting the only data row used to clamp the caret onto the delimiter row, where typing breaks it. */
    @Test
    void deleteRowNeverLeavesTheCaretOnTheDelimiterRow() {
        String block = "| a | b |\n| --- | --- |\n| 1 | 2 |";
        MarkdownTable.Nav nav = MarkdownTable.deleteRow(block, block.indexOf('1'));
        int line = 0;
        for (int i = 0; i < nav.caret() && i < nav.block().length(); i++) {
            if (nav.block().charAt(i) == '\n') {
                line++;
            }
        }
        assertEquals(0, line, "caret falls back to the header, not the '---' row");
    }

    @Test
    void pipesInACodeBlockAreNotATable() {
        // Tab and Enter used to reflow, and add rows to, a table shown as an example in a fenced block.
        String fenced = "```\n| a | b |\n|---|---|\n| 1 | 2 |\n```\n";
        assertNull(MarkdownTable.blockBounds(fenced, fenced.indexOf("| 1")));
        String tilde = "- item\n\n      ~~~~\n      | a | b |\n      |---|---|\n      ~~~~\n";
        assertNull(MarkdownTable.blockBounds(tilde, tilde.indexOf("| a")));
        String indented = "text\n\n    | a | b |\n    |---|---|\n";
        assertNull(MarkdownTable.blockBounds(indented, indented.indexOf("| a")));
        String after = fenced + "\n| a | b |\n|---|---|\n";
        assertNotNull(MarkdownTable.blockBounds(after, after.lastIndexOf("| a")), "a table after the block is one");
    }

    // ---- feature-gap pass: table tools ----

    private static final String T = "| name | n |\n|:--|--:|\n| b | 10 |\n| a | 9 |\n| C |  |";

    @Test
    void rowsMoveUpAndDownButNotThroughTheHeader() {
        assertEquals(
                "| name |   n |\n| :--- | --: |\n| ‸a    |   9 |\n| b    |  10 |\n| C    |     |",
                at(MarkdownTable.moveRow(T, T.indexOf("a |"), true)));
        assertEquals(
                "| name |   n |\n| :--- | --: |\n| a    |   9 |\n| ‸b    |  10 |\n| C    |     |",
                at(MarkdownTable.moveRow(T, T.indexOf("b |"), false)));
        assertNull(MarkdownTable.moveRow(T, T.indexOf("b |"), true), "the first body row stays under the header");
        assertNull(MarkdownTable.moveRow(T, 2, false), "the header row does not move");
        assertNull(MarkdownTable.moveRow(T, T.indexOf("C"), false));
    }

    @Test
    void columnsMoveWithTheirAlignment() {
        assertEquals(
                "|   n | ‸name |\n| --: | :--- |\n|  10 | b    |\n|   9 | a    |\n|     | C    |",
                at(MarkdownTable.moveColumn(T, 2, false)));
        assertNull(MarkdownTable.moveColumn(T, 2, true), "nothing to the left of the first column");
        assertNull(MarkdownTable.moveColumn("no table", 2, true));
    }

    @Test
    void sortingIsNumericAwareStableAndKeepsEmptyCellsLast() {
        assertEquals(
                "| name |   ‸n |\n| :--- | --: |\n| a    |   9 |\n| b    |  10 |\n| C    |     |",
                at(MarkdownTable.sort(T, T.indexOf("10"), true)),
                "9 before 10");
        assertEquals(
                "| name |   ‸n |\n| :--- | --: |\n| b    |  10 |\n| a    |   9 |\n| C    |     |",
                at(MarkdownTable.sort(T, T.indexOf("10"), false)),
                "descending, the empty cell still last");
        assertEquals(
                "| ‸name |   n |\n| :--- | --: |\n| a    |   9 |\n| b    |  10 |\n| C    |     |",
                at(MarkdownTable.sort(T, T.indexOf("b |"), true)),
                "text without regard to case");
        assertTrue(MarkdownTable.compareCells("1,200", "45 %", true) > 0);
        assertTrue(MarkdownTable.compareCells("-3.5", "2", true) < 0);
        assertTrue(MarkdownTable.compareCells("7", "seven", true) < 0, "numbers before text");
    }

    @Test
    void aRowGoesInAboveAndAColumnToTheLeft() {
        String t = "| a | b |\n|---|---|\n| 1 | 2 |";
        assertEquals(
                "| a   | b   |\n| --- | --- |\n| ‸    |     |\n| 1   | 2   |",
                at(MarkdownTable.addRowAbove(t, t.indexOf("1"))));
        assertEquals(
                "| a   | b   |\n| --- | --- |\n| ‸    |     |\n| 1   | 2   |",
                at(MarkdownTable.addRowAbove(t, 2)),
                "on the header: the new row is the first body row");
        assertEquals(
                "| a   |     | b   |\n| --- | --- | --- |\n| 1   | ‸    | 2   |",
                at(MarkdownTable.addColumnLeft(t, t.indexOf("2"))));
        assertEquals(
                "> |     | a   |\n> | --- | --- |\n> | ‸    | 1   |",
                at(MarkdownTable.addColumnLeft("> | a |\n> |---|\n> | 1 |", 16)));
    }

    @Test
    void pipesWithoutADelimiterRowAreNoTableToEdit() {
        String rows = "| a | b |\n| 1 | 2 |";
        int caret = rows.indexOf('1');
        assertNull(MarkdownTable.reflowAt(rows, caret));
        assertNull(MarkdownTable.tab(rows, caret, true));
        assertNull(MarkdownTable.enter(rows, caret));
        assertNull(MarkdownTable.addRow(rows, caret));
        assertNull(MarkdownTable.deleteRow(rows, caret));
        assertNull(MarkdownTable.addColumn(rows, caret));
        assertNull(MarkdownTable.deleteColumn(rows, caret));
        assertNull(MarkdownTable.setAlignment(rows, caret, MarkdownTable.Align.CENTER));
        assertNull(MarkdownTable.addRowAbove(rows, caret));
        assertNull(MarkdownTable.addColumnLeft(rows, caret));
        assertNull(MarkdownTable.moveRow(rows, caret, true));
        assertNull(MarkdownTable.moveColumn(rows, caret, false));
        assertNull(MarkdownTable.sort(rows, caret, true));
        assertNull(MarkdownTable.toCsv(rows));
        assertNull(MarkdownTable.toCsv(null));
        assertNull(MarkdownTable.reflow(null));
    }

    @Test
    void blockBoundsOutsideTheText() {
        String t = "| a |\n|---|\n";
        assertNull(MarkdownTable.blockBounds(null, 0));
        assertNull(MarkdownTable.blockBounds(t, -1));
        assertNull(MarkdownTable.blockBounds(t, t.length() + 1));
        assertArrayEquals(new int[] {0, 11}, MarkdownTable.blockBounds(t, 2));
        assertTrue(!MarkdownTable.isRow(null) && !MarkdownTable.isRow("   ") && !MarkdownTable.isRow("text"));
    }

    @Test
    void aSizeOfZeroIsNoSize() {
        assertNull(MarkdownTable.parseSize("0x3"));
        assertNull(MarkdownTable.parseSize("3x0"));
        assertNull(MarkdownTable.parseSize(null));
        assertArrayEquals(new int[] {50, 2}, MarkdownTable.parseSize("99 X 2"));
    }

    @Test
    void theLastBodyRowDoesNotMoveDownNorTheLastColumnRight() {
        assertNull(MarkdownTable.moveRow(T, T.indexOf("C"), false), "nothing below the last row");
        assertNull(MarkdownTable.moveRow(T, T.indexOf(":--"), true), "the delimiter row does not move");
        assertNull(MarkdownTable.moveColumn(T, T.indexOf("10"), false), "nothing right of the last column");
    }

    @Test
    void aRaggedTableIsSquaredBeforeColumnsMove() {
        String ragged = "| a | b | c |\n|---|\n| 1 |";
        assertEquals(
                "| b   | ‸a   | c   |\n| --- | --- | --- |\n|     | 1   |     |",
                at(MarkdownTable.moveColumn(ragged, 2, false)));
        assertEquals(
                "| a   | b   |\n| --- | --- |\n| 1   | 2   |", MarkdownTable.reflow("| a | b |\n|---|\n| 1 | 2 |"));
    }

    @Test
    void sortingComparesBlanksNumbersAndText() {
        assertEquals(0, MarkdownTable.compareCells(" ", "", true), "two blanks are equal");
        assertTrue(MarkdownTable.compareCells("", "x", false) > 0, "a blank is last either way");
        assertTrue(MarkdownTable.compareCells("x", "", true) < 0);
        assertTrue(MarkdownTable.compareCells("seven", "7", true) > 0, "text after numbers");
        assertTrue(MarkdownTable.compareCells("seven", "7", false) < 0, "and before them descending");
        assertTrue(MarkdownTable.compareCells("apple", "Banana", true) < 0);
        assertTrue(MarkdownTable.compareCells("2", "10", false) > 0);
    }

    @Test
    void csvQuotingDelimitersAndLineEndings() {
        assertEquals("\"say \"\"hi\"\"\",b", MarkdownTable.toCsv("| say \"hi\" | b |\n|---|---|"));
        assertEquals(
                "a,b\n1,2",
                MarkdownTable.toCsv(MarkdownTable.fromCsv("a,b\r\n1,2\r\n")),
                "CRLF records, a final line ending");
        assertEquals(
                "a,b;c\n1,2",
                MarkdownTable.toCsv(MarkdownTable.fromCsv("a\t\"b;c\"\n1\t2")),
                "a tab-delimited header with a quoted semicolon, which CSV need not quote");
        assertEquals(
                "a,b\n\"1,5\",2",
                MarkdownTable.toCsv(MarkdownTable.fromCsv("a;b\n1,5;2")),
                "more semicolons than commas");
        assertEquals("x,y,\n1,2,", MarkdownTable.toCsv(MarkdownTable.fromCsv("x,y,\t\n1,2")), "commas outnumber a tab");
        assertEquals("a,b\n1,", MarkdownTable.toCsv(MarkdownTable.fromCsv("a,b\n1,")), "an empty last field");
        assertEquals(
                "a,\"b\"\"c\"\nq,2",
                MarkdownTable.toCsv(MarkdownTable.fromCsv("a,b\"c\n\"q\",2")),
                "a quote inside a field is text");
        assertEquals("q", MarkdownTable.toCsv(MarkdownTable.fromCsv("\"q\"")), "a quoted field may end the text");
    }

    @Test
    void rowsWithoutOuterPipes() {
        String bare = "a | b\n--|--\nc | d";
        assertEquals(
                "| a   | b   |\n| --- | --- |\n| c   | ‸d   |", at(MarkdownTable.tab(bare, bare.indexOf('c'), true)));
        assertEquals(
                "| a   | b   |\n| --- | --- |\n| c   | d   |\n| ‸    |     |",
                at(MarkdownTable.tab(bare, bare.indexOf('d'), true)),
                "past the last cell: a new row");
    }

    @Test
    void backslashesThatEscapeNoPipeStayInTheCell() {
        assertEquals("a\\b,c|", MarkdownTable.toCsv("| a\\b | c\\| \n|---|---|"));
    }

    @Test
    void everyWideBlockTakesTwoColumnsAndMarksTakeNone() {
        int[] wide = {
            0x1100, 0x115F, 0x2E80, 0xA4CF, 0xAC00, 0xD7A3, 0xF900, 0xFAFF, 0xFE30, 0xFE4F, 0xFF00, 0xFF60, 0xFFE0,
            0xFFE6, 0x1F300, 0x1FAFF, 0x20000, 0x3FFFD
        };
        for (int cp : wide) {
            assertEquals(2, MarkdownTable.displayWidth(new String(Character.toChars(cp))), Integer.toHexString(cp));
        }
        int[] narrow = {
            0x41, 0x10FF, 0x1160, 0x2E7F, 0xA4D0, 0xABFF, 0xD7A4, 0xF8FF, 0xFB00, 0xFE19, 0xFE50, 0xFEFE, 0xFF61,
            0xFFDF, 0xFFE7, 0x1F2FF, 0x1FB00, 0x1FFFF, 0x3FFFE
        };
        for (int cp : narrow) {
            assertEquals(1, MarkdownTable.displayWidth(new String(Character.toChars(cp))), Integer.toHexString(cp));
        }
        assertEquals(1, MarkdownTable.displayWidth("a⃝"), "an enclosing mark");
        assertEquals(2, MarkdownTable.displayWidth("a‍b"), "a joiner");
        assertEquals(1, MarkdownTable.displayWidth("a️"), "a variation selector");
    }
}
