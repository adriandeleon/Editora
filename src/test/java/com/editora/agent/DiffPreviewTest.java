package com.editora.agent;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A change as the Agent panel previews it: its counts and its first changed lines. */
class DiffPreviewTest {

    @Test
    void aChangedLineIsOneRemovedAndOneAddedUnderItsHunk() {
        DiffPreview d = DiffPreview.of("/p/A.java", "one\ntwo\nthree\n", "one\nTWO\nthree\nfour\n");
        assertFalse(d.created());
        assertEquals(2, d.added());
        assertEquals(1, d.removed());
        assertEquals(
                List.of(
                        new DiffPreview.Line('@', "", 2),
                        new DiffPreview.Line('-', "two", 2),
                        new DiffPreview.Line('+', "TWO", 2),
                        new DiffPreview.Line('@', "", 4),
                        new DiffPreview.Line('+', "four", 4)),
                d.lines());
        assertEquals(0, d.more());
    }

    @Test
    void aNewFileIsAllAddedWithNoHunkHeads() {
        DiffPreview d = DiffPreview.of("/p/New.java", null, "a\r\nb\r\n");
        assertTrue(d.created());
        assertEquals(2, d.added());
        assertEquals(0, d.removed());
        assertEquals(List.of(new DiffPreview.Line('+', "a", 1), new DiffPreview.Line('+', "b", 2)), d.lines());
    }

    @Test
    void aLongChangeShowsItsStartAndCountsTheRest() {
        String after = "x\n".repeat(100);
        DiffPreview d = DiffPreview.of("/p/B.txt", "", after);
        assertEquals(100, d.added());
        assertEquals(DiffPreview.MAX_LINES, d.lines().size());
        assertEquals(100 + 1 - DiffPreview.MAX_LINES, d.more(), "one of the shown lines is the hunk head");
    }

    @Test
    void aHugeSideIsCountedButNotShown() {
        String big = "y\n".repeat(DiffPreview.MAX_DIFF_CHARS);
        DiffPreview d = DiffPreview.of("/p/C.min.js", "z\n", big);
        assertEquals(List.of(), d.lines());
        assertEquals(1, d.removed());
        assertEquals(DiffPreview.MAX_DIFF_CHARS, d.added());
    }

    @Test
    void aLongLineIsCut() {
        DiffPreview d = DiffPreview.of("/p/D.txt", null, "q".repeat(1_000));
        assertEquals(DiffPreview.MAX_LINE_CHARS + 1, d.lines().get(0).text().length());
    }

    @Test
    void linesIgnoreTheNewlineThatEndsTheText() {
        assertEquals(List.of(), DiffPreview.lines(""));
        assertEquals(List.of("a"), DiffPreview.lines("a\n"));
        assertEquals(List.of("a", ""), DiffPreview.lines("a\n\n"));
        assertEquals(List.of("a", "b"), DiffPreview.lines("a\r\nb"));
    }
}
