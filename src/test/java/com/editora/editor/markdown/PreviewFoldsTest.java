package com.editora.editor.markdown;

import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which blocks a folded heading hides, which headings fold and which sections hold a block. */
class PreviewFoldsTest {

    // # T, p, ## A, p, ### A1, p, ## B, p, #### B1 (deeper than the next), ## C (nothing under it)
    private static final int[] LEVELS = {1, 0, 2, 0, 3, 0, 2, 0, 4, 2};
    private static final String[] SLUGS = {"t", null, "a", null, "a1", null, "b", null, "b1", "c"};

    @Test
    void aFoldedHeadingHidesItsSectionUpToTheNextHeadingOfItsLevelOrHigher() {
        assertArrayEquals(
                new boolean[] {false, false, false, true, true, true, false, false, false, false},
                PreviewFolds.hidden(LEVELS, SLUGS, Set.of("a")));
        assertArrayEquals(
                new boolean[] {false, false, false, false, false, true, false, false, false, false},
                PreviewFolds.hidden(LEVELS, SLUGS, Set.of("a1")));
        // The title's section is the whole document after it.
        assertArrayEquals(
                new boolean[] {false, true, true, true, true, true, true, true, true, true},
                PreviewFolds.hidden(LEVELS, SLUGS, Set.of("t", "a")));
    }

    @Test
    void anInnerFoldInsideAnOuterOneIsKeptForWhenTheOuterOneOpens() {
        PreviewFolds folds = new PreviewFolds();
        assertTrue(folds.set("a1", true));
        assertTrue(folds.set("a", true));
        assertTrue(folds.hidden(LEVELS, SLUGS)[5]);
        assertTrue(folds.set("a", false));
        boolean[] now = folds.hidden(LEVELS, SLUGS);
        assertFalse(now[3], "A's own paragraph shows");
        assertTrue(now[5], "A1 is still folded");
        assertFalse(folds.set("a", false), "unfolding what is open changes nothing");
        assertTrue(folds.unfoldAll());
        assertFalse(folds.any());
    }

    @Test
    void onlyAHeadingWithSomethingUnderItFolds() {
        assertTrue(PreviewFolds.foldable(LEVELS, 0));
        assertFalse(PreviewFolds.foldable(LEVELS, 1), "a paragraph");
        assertTrue(PreviewFolds.foldable(LEVELS, 2));
        assertFalse(PreviewFolds.foldable(LEVELS, 8), "B1, followed by C: a higher heading");
        assertFalse(PreviewFolds.foldable(LEVELS, 9), "the last block");
        assertFalse(PreviewFolds.foldable(new int[] {2, 2}, 0), "a heading followed by one of its level");
        assertTrue(PreviewFolds.foldable(new int[] {2, 3}, 0), "a heading followed by a deeper one");
        assertFalse(PreviewFolds.foldable(LEVELS, -1));
    }

    @Test
    void aBlockIsInTheSectionOfTheNearestHeadingAndOfTheHigherOnesAroundIt() {
        assertEquals(4, PreviewFolds.sectionOf(LEVELS, 5));
        assertEquals(2, PreviewFolds.sectionOf(LEVELS, 2), "a heading is in its own section");
        assertEquals(-1, PreviewFolds.sectionOf(new int[] {0, 0, 2}, 1), "text before the first heading");
        assertEquals(-1, PreviewFolds.sectionOf(LEVELS, -1));
        assertArrayEquals(new int[] {4, 2, 0}, PreviewFolds.enclosing(LEVELS, 5));
        assertArrayEquals(new int[] {2, 0}, PreviewFolds.enclosing(LEVELS, 4), "a heading: the higher ones only");
        assertArrayEquals(new int[] {0}, PreviewFolds.enclosing(LEVELS, 6));
        assertArrayEquals(new int[] {}, PreviewFolds.enclosing(LEVELS, 0));
    }
}
