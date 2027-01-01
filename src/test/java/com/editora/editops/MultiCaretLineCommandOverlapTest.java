package com.editora.editops;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Line commands at several carets whose lines meet, found by {@code LineEditsPropertyTest}. {@link MultiTab#plan}
 * keeps the first of two overlapping edits and lets the other caret ride along, so the lines only the second caret
 * touched were left alone; {@link LineBlocks} acts on carets whose lines meet as one.
 */
class MultiCaretLineCommandOverlapTest {

    private static String apply(String text, MultiTab.Plan plan) {
        StringBuilder sb = new StringBuilder(text);
        for (int i = plan.changes().size() - 1; i >= 0; i--) {
            MultiTab.Change c = plan.changes().get(i);
            sb.replace(c.from(), c.to(), c.replacement());
        }
        return sb.toString();
    }

    private static String deleteLines(String text, List<int[]> carets) {
        return apply(text, LineBlocks.delete(text, carets));
    }

    private static String indentLines(String text, List<int[]> carets) {
        return apply(
                text,
                LineBlocks.rewrite(
                        text,
                        carets,
                        (a, b) -> LineCommands.indentLines(
                                text,
                                a,
                                b,
                                false,
                                (from, to, back) -> PlainTab.edit(text, from, to, 4, back, "    "))));
    }

    @Test
    void deleteLineAtACaretOnEachOfTheLastTwoLinesDeletesBoth() {
        assertEquals("", deleteLines("x y\nbc", List.of(new int[] {0, 0}, new int[] {4, 4})));
        assertEquals("a", deleteLines("a\nb\nc", List.of(new int[] {2, 2}, new int[] {4, 4})));
    }

    @Test
    void deleteLineWithTwoSelectionsSharingALineDeletesAllTheirLines() {
        // "a1" + half of "b2" selected, and the other half of "b2" + "c3": all three lines go.
        assertEquals("d4", deleteLines("a1\nb2\nc3\nd4", List.of(new int[] {0, 4}, new int[] {4, 7})));
    }

    @Test
    void indentLinesWithTwoSelectionsSharingALineIndentsAllTheirLinesOnce() {
        assertEquals("    a1\n    b2\n    c3\nd4", indentLines("a1\nb2\nc3\nd4", List.of(new int[] {0, 4}, new int[] {
            4, 7
        })));
    }

    @Test
    void separateCaretsEachDeleteOrIndentTheirOwnLines() {
        assertEquals("b\nd", deleteLines("a\nb\nc\nd", List.of(new int[] {0, 0}, new int[] {4, 4})));
        assertEquals("    a\nb\n    c", indentLines("a\nb\nc", List.of(new int[] {0, 0}, new int[] {4, 4})));
    }
}
