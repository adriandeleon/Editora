package com.editora.ui;

import java.util.List;
import java.util.Map;

import com.editora.dap.DapModels;
import com.editora.editor.debug.InlineValuesOverlay.Piece;
import com.editora.lsp.LspInlineValues;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The pure parts of {@link ServerInlineValues}: the lines asked about, variable lookups, and the pieces per line. */
class ServerInlineValuesTest {

    private static DapModels.VariableInfo var(String name, String value) {
        return new DapModels.VariableInfo(name, value, "", 0, 0, 0, false, null);
    }

    @Test
    void aLookupHonoursCaseSensitivityAndScopeOrder() {
        List<DapModels.VariableInfo> vars = List.of(var("Count", "1"), var("count", "2"), var("Name", "'a'"));
        assertEquals("2", ServerInlineValues.lookup(vars, "count", true).value());
        assertEquals("1", ServerInlineValues.lookup(vars, "count", false).value(), "the first in scope order");
        assertEquals("Name", ServerInlineValues.lookup(vars, "NAME", false).name());
        assertNull(ServerInlineValues.lookup(vars, "NAME", true));
        assertNull(ServerInlineValues.lookup(vars, "other", false));
    }

    @Test
    void theWindowIsTheViewportAndAsMuchAgainWhenTheStopIsInIt() {
        assertArrayEquals(new int[] {60, 179}, ServerInlineValues.window(100, 139, 120, 1000));
        assertArrayEquals(new int[] {0, 79}, ServerInlineValues.window(0, 39, 10, 1000), "clamped at the top");
        assertArrayEquals(new int[] {0, 49}, ServerInlineValues.window(0, 39, 10, 50), "and the bottom");
    }

    @Test
    void theWindowFollowsTheStopWhenTheViewportHasNotGotThereYet() {
        assertArrayEquals(new int[] {300, 600}, ServerInlineValues.window(0, 39, 500, 1000));
        assertArrayEquals(new int[] {0, 100}, ServerInlineValues.window(-1, -1, 0, 1000), "not laid out yet");
    }

    @Test
    void theWindowIsBounded() {
        int[] w = ServerInlineValues.window(0, 999, 500, 5000);
        assertEquals(ServerInlineValues.MAX_WINDOW_LINES, w[1] - w[0] + 1);
        assertEquals(300, w[0], "it keeps the stop line");
    }

    @Test
    void piecesAreByLineInColumnOrderEachOnce() {
        var later = new LspInlineValues.Span(LspInlineValues.Kind.LOOKUP, 2, 10, 2, 11, "y", true);
        var earlier = new LspInlineValues.Span(LspInlineValues.Kind.LOOKUP, 2, 4, 2, 5, "x", true);
        var again = new LspInlineValues.Span(LspInlineValues.Kind.LOOKUP, 2, 14, 2, 15, "x", true);
        var other = new LspInlineValues.Span(LspInlineValues.Kind.TEXT, 5, 0, 5, 1, "t", true);
        Map<Integer, List<Piece>> byLine = ServerInlineValues.byLineForTest(
                List.of(later, earlier, again, other),
                List.of(new Piece("y", "2"), new Piece("x", "1"), new Piece("x", "1"), new Piece(null, "t")));
        assertEquals(
                Map.of(2, List.of(new Piece("x", "1"), new Piece("y", "2")), 5, List.of(new Piece(null, "t"))), byLine);
    }
}
