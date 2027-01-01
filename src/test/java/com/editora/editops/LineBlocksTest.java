package com.editora.editops;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Whole-line commands at several carets ({@link LineBlocks}): the text, and where each caret lands. */
class LineBlocksTest {

    private static String apply(String text, MultiTab.Plan plan) {
        StringBuilder sb = new StringBuilder(text);
        for (MultiTab.Change c : plan.changes().reversed()) {
            sb.replace(c.from(), c.to(), c.replacement());
        }
        return sb.toString();
    }

    /** The result with {@code |} at each caret and {@code [ ]} around each selection. */
    private static String shown(String text, MultiTab.Plan plan) {
        StringBuilder sb = new StringBuilder(apply(text, plan));
        plan.ranges().stream()
                .distinct()
                .sorted((a, b) -> Integer.compare(b.caret(), a.caret()))
                .forEach(r -> {
                    if (r.anchor() == r.caret()) {
                        sb.insert(r.caret(), '|');
                    } else {
                        sb.insert(Math.max(r.anchor(), r.caret()), ']');
                        sb.insert(Math.min(r.anchor(), r.caret()), '[');
                    }
                });
        return sb.toString();
    }

    private static List<int[]> at(int... carets) {
        return java.util.Arrays.stream(carets).mapToObj(c -> new int[] {c, c}).toList();
    }

    @Test
    void duplicateCopiesEachCaretsLineAndTheCaretsFollow() {
        assertEquals("ab\na|b\ncd\nef\ne|f", shown("ab\ncd\nef", LineBlocks.duplicate("ab\ncd\nef", at(1, 7))));
    }

    @Test
    void duplicateCopiesALineWithTwoCaretsOnce() {
        assertEquals("abc\na|b|c", shown("abc", LineBlocks.duplicate("abc", at(1, 2))));
    }

    @Test
    void duplicateKeepsEachSelectionOnItsCopy() {
        String text = "a\nb\nc";
        List<int[]> sels = List.of(new int[] {0, 2}, new int[] {5, 4}); // "a\n" forwards, "c" backwards
        MultiTab.Plan plan = LineBlocks.duplicate(text, sels);
        assertEquals("a\na\nb\nc\nc", apply(text, plan));
        assertEquals(List.of(new MultiTab.Range(2, 4), new MultiTab.Range(9, 8)), plan.ranges());
    }

    @Test
    void moveTakesSeparateLinesAndNeighboursTogether() {
        String text = "1\n2\n3\n4\n5";
        assertEquals("|2\n1\n|4\n3\n5", shown(text, LineBlocks.move(text, at(2, 6), false)));
        assertEquals("1\n4\n|2\n|3\n5", shown(text, LineBlocks.move(text, at(2, 4), true)), "neighbours as one");
    }

    @Test
    void aBlockAtTheEdgeStaysAndTheOthersMove() {
        String text = "1\n2\n3\n4";
        assertEquals("|1\n|3\n2\n4", shown(text, LineBlocks.move(text, at(0, 4), false)));
        assertEquals("1\n3\n|2\n|4", shown(text, LineBlocks.move(text, at(2, 6), true)));
    }

    @Test
    void deletePutsTheCaretsOfOneBlockOnOneSpot() {
        String text = "one\ntwo\nthree\nfour";
        assertEquals("one\nf|our", shown(text, LineBlocks.delete(text, at(5, 10))));
    }

    @Test
    void rewriteKeepsEveryCaretOfASharedLineOnItsText() {
        String text = "ab\ncd";
        MultiTab.Plan plan = LineBlocks.rewrite(
                text,
                List.of(new int[] {1, 4}, new int[] {5, 5}),
                (a, b) -> PlainTab.edit(text, a, b, 4, false, "    "));
        assertEquals("    ab\n    cd", apply(text, plan));
        assertEquals(List.of(new MultiTab.Range(5, 12), new MultiTab.Range(13, 13)), plan.ranges());
    }

    @Test
    void deletionsThatReachIntoEachOtherBecomeOne() {
        // Backward Kill Word at "hel|lo| ": the second reaches further than the first.
        MultiTab.Plan plan = MultiTab.plan(
                at(3, 5),
                new Indenter.TabEdit[] {new Indenter.TabEdit(0, 3, "", 0, 0), new Indenter.TabEdit(0, 5, "", 0, 0)});
        assertEquals("| x", shown("hello x", plan));
    }
}
