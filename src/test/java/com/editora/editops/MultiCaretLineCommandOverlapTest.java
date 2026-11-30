package com.editora.editops;

import java.util.List;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Line commands at several carets whose lines meet, found by {@code LineEditsPropertyTest}. {@link MultiTab#plan}
 * keeps the first of two overlapping edits and lets the other caret ride along, which is right when both want the
 * same text rewritten; when the second caret's edit reaches further, the lines only it touched are left alone.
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
        return apply(text, MultiTab.plan(text, carets, false, (t, a, b, shift) -> LineCommands.deleteLines(t, a, b)));
    }

    private static String indentLines(String text, List<int[]> carets) {
        return apply(
                text,
                MultiTab.plan(
                        text,
                        carets,
                        false,
                        (t, a, b, shift) -> LineCommands.indentLines(
                                t, a, b, false, (from, to, back) -> PlainTab.edit(t, from, to, 4, back, "    "))));
    }

    @Test
    @Disabled("bug: Delete Line with a caret on each of the last two lines leaves the last line: the last line's edit"
            + " takes the break before it, which the line above's edit already deletes, so it is dropped")
    void deleteLineAtACaretOnEachOfTheLastTwoLinesDeletesBoth() {
        assertEquals("", deleteLines("x y\nbc", List.of(new int[] {0, 0}, new int[] {4, 4})));
        assertEquals("a", deleteLines("a\nb\nc", List.of(new int[] {2, 2}, new int[] {4, 4})));
    }

    @Test
    @Disabled("bug: Delete Line with two selections that share a line leaves the lines only the second one touches")
    void deleteLineWithTwoSelectionsSharingALineDeletesAllTheirLines() {
        // "a1" + half of "b2" selected, and the other half of "b2" + "c3": all three lines go.
        assertEquals("d4", deleteLines("a1\nb2\nc3\nd4", List.of(new int[] {0, 4}, new int[] {4, 7})));
    }

    @Test
    @Disabled("bug: Indent Lines with two selections that share a line leaves the lines only the second one touches")
    void indentLinesWithTwoSelectionsSharingALineIndentsAllTheirLinesOnce() {
        assertEquals("    a1\n    b2\n    c3\nd4", indentLines("a1\nb2\nc3\nd4", List.of(new int[] {0, 4}, new int[] {
            4, 7
        })));
    }

    /** What already works, so the disabled cases above are the only difference. */
    @Test
    void separateCaretsEachDeleteOrIndentTheirOwnLines() {
        assertEquals("b\nd", deleteLines("a\nb\nc\nd", List.of(new int[] {0, 0}, new int[] {4, 4})));
        assertEquals("    a\nb\n    c", indentLines("a\nb\nc", List.of(new int[] {0, 0}, new int[] {4, 4})));
    }
}
