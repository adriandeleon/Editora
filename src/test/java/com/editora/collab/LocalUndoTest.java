package com.editora.collab;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Undo takes back only one's own edits while someone else edits too — the case the spike showed broken both
 * ways in today's editor (Undo removed the other person's line; or, kept out of the history, deleted the wrong
 * characters).
 */
class LocalUndoTest {

    private static TextOp insert(String doc, int at, String text) {
        return TextOp.builder()
                .retain(at)
                .insert(text)
                .retain(doc.length() - at)
                .build();
    }

    private static TextOp delete(String doc, int from, int to) {
        return TextOp.builder()
                .retain(from)
                .delete(to - from)
                .retain(doc.length() - to)
                .build();
    }

    /** The spike's case: local "abc", then a remote line above, then Undo. */
    @Test
    void undoTakesBackMyTypingNotTheLineSomeoneAddedAbove() {
        String doc = "line one\nline two\n";
        LocalUndo undo = new LocalUndo(10);

        TextOp mine = insert(doc, 14, "abc");
        undo.record(mine, TextOp.TextSlice.of(doc), false);
        doc = mine.apply(doc);
        TextOp theirs = insert(doc, 0, "REMOTE\n");
        doc = theirs.apply(doc);
        undo.transform(theirs);

        TextOp back = undo.undo(TextOp.TextSlice.of(doc));
        assertNotNull(back);
        doc = back.apply(doc);
        assertEquals("REMOTE\nline one\nline two\n", doc);

        TextOp again = undo.redo(TextOp.TextSlice.of(doc));
        assertNotNull(again);
        assertEquals("REMOTE\nline one\nline abctwo\n", again.apply(doc));
    }

    @Test
    void undoingTypingSomeoneTypedIntoKeepsTheirText() {
        String doc = "ab";
        LocalUndo undo = new LocalUndo(10);
        TextOp mine = insert(doc, 1, "xyz");
        undo.record(mine, TextOp.TextSlice.of(doc), false);
        doc = mine.apply(doc); // axyzb
        TextOp theirs = insert(doc, 3, "Q"); // axyQzb
        doc = theirs.apply(doc);
        undo.transform(theirs);
        doc = undo.undo(TextOp.TextSlice.of(doc)).apply(doc);
        assertEquals("aQb", doc);
    }

    @Test
    void anEntryOthersAlreadyRemovedIsSkipped() {
        String doc = "ab";
        LocalUndo undo = new LocalUndo(10);
        TextOp mine = insert(doc, 1, "xyz");
        undo.record(mine, TextOp.TextSlice.of(doc), false);
        doc = mine.apply(doc);
        TextOp theirs = delete(doc, 0, doc.length());
        doc = theirs.apply(doc);
        undo.transform(theirs);
        assertNull(undo.undo(TextOp.TextSlice.of(doc)), "nothing of mine is left to take back");
        assertFalse(undo.canUndo());
    }

    @Test
    void mergedEditsUndoInOneStepAndTheOldestFallsOff() {
        String doc = "";
        LocalUndo undo = new LocalUndo(2);
        for (String s : List.of("a", "b", "c", "d")) {
            TextOp op = insert(doc, doc.length(), s);
            undo.record(op, TextOp.TextSlice.of(doc), s.equals("b"));
            doc = op.apply(doc);
        }
        assertEquals(2, undo.undoDepth(), "capacity 2: ab, c, d → c, d");
        doc = undo.undo(TextOp.TextSlice.of(doc)).apply(doc);
        doc = undo.undo(TextOp.TextSlice.of(doc)).apply(doc);
        assertEquals("ab", doc);
        assertFalse(undo.canUndo());
    }

    @Test
    void aNewEditClearsRedo() {
        String doc = "";
        LocalUndo undo = new LocalUndo(5);
        TextOp a = insert(doc, 0, "a");
        undo.record(a, TextOp.TextSlice.of(doc), false);
        doc = a.apply(doc);
        doc = undo.undo(TextOp.TextSlice.of(doc)).apply(doc);
        assertTrue(undo.canRedo());
        TextOp b = insert(doc, 0, "b");
        undo.record(b, TextOp.TextSlice.of(doc), false);
        assertFalse(undo.canRedo());
    }

    /**
     * Random: I type lowercase and delete anything; someone else types uppercase and deletes anything, interleaved.
     * Then they stop and I undo everything. None of their uppercase text may disappear (undoing my deletes may
     * bring back some I had deleted), and none of my lowercase may be left.
     */
    @Test
    void undoingEverythingRemovesAllMyTypingAndNoneOfTheirs() {
        List<String> lower = List.of("a", "b", "c", "\n");
        List<String> upper = List.of("X", "Y", "Z", "\n");
        for (int seed = 0; seed < 2_000; seed++) {
            Random r = new Random(seed);
            String doc = "0123456789\n0123456789";
            LocalUndo undo = new LocalUndo(1_000);
            for (int i = 0; i < 20; i++) {
                if (r.nextBoolean()) {
                    TextOp mine = OpFuzz.randomOp(r, doc, lower, true);
                    undo.record(mine, TextOp.TextSlice.of(doc), r.nextInt(3) == 0);
                    doc = mine.apply(doc);
                } else {
                    TextOp theirs = OpFuzz.randomOp(r, doc, upper, true);
                    doc = theirs.apply(doc);
                    undo.transform(theirs);
                }
            }
            String theirsBefore = doc.replaceAll("[^XYZ]", "");
            while (undo.canUndo()) {
                TextOp back = undo.undo(TextOp.TextSlice.of(doc));
                if (back != null) {
                    doc = back.apply(doc);
                }
            }
            assertFalse(doc.matches("(?s).*[abc].*"), "seed " + seed + ": my typing is gone: " + doc);
            assertTrue(
                    isSubsequence(theirsBefore, doc.replaceAll("[^XYZ]", "")),
                    "seed " + seed + ": none of their text was removed");
        }
    }

    /** With nobody else editing, undoing everything gives the start back and redoing everything the end. */
    @Test
    void aloneUndoAndRedoRoundTrip() {
        for (int seed = 0; seed < 2_000; seed++) {
            Random r = new Random(seed);
            String start = OpFuzz.randomDoc(r);
            String doc = start;
            LocalUndo undo = new LocalUndo(1_000);
            for (int i = 0; i < 15; i++) {
                TextOp op = OpFuzz.randomOp(r, doc);
                undo.record(op, TextOp.TextSlice.of(doc), r.nextInt(3) == 0);
                doc = op.apply(doc);
            }
            String end = doc;
            while (undo.canUndo()) {
                TextOp back = undo.undo(TextOp.TextSlice.of(doc));
                assertNotNull(back, "seed " + seed + ": canUndo means an entry that changes something");
                doc = back.apply(doc);
            }
            assertEquals(start, doc, "seed " + seed);
            while (undo.canRedo()) {
                TextOp again = undo.redo(TextOp.TextSlice.of(doc));
                assertNotNull(again, "seed " + seed);
                doc = again.apply(doc);
            }
            assertEquals(end, doc, "seed " + seed);
        }
    }

    private static boolean isSubsequence(String part, String whole) {
        int j = 0;
        for (int i = 0; i < whole.length() && j < part.length(); i++) {
            if (whole.charAt(i) == part.charAt(j)) {
                j++;
            }
        }
        return j == part.length();
    }
}
