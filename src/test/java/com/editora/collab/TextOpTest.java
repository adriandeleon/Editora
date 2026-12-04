package com.editora.collab;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The operation: canonical form, apply, compose, transform, invert, positions, and the editor's batches. */
class TextOpTest {

    private static TextOp op(Object... parts) {
        TextOp.Builder b = TextOp.builder();
        for (Object p : parts) {
            if (p instanceof String s) {
                b.insert(s);
            } else if ((Integer) p > 0) {
                b.retain((Integer) p);
            } else {
                b.delete(-(Integer) p);
            }
        }
        return b.build();
    }

    @Test
    void theBuilderKeepsOneCanonicalForm() {
        assertEquals(op(3, "ab", -2), op(1, 2, "a", "b", -1, -1));
        assertEquals(op("x", -2), op(-2, "x"), "an insert goes before a delete at the same place");
        assertEquals(op("xy", -2), op("x", -2, "y"));
        assertEquals(List.of(), op(0).parts().stream().toList());
        assertEquals(5, op(3, "ab", -2).targetLength());
        assertEquals(5, op(3, "ab", -2).baseLength());
    }

    @Test
    void applyWalksTheWholeDocument() {
        assertEquals("heLLo world", op(2, "LL", -2, 7).apply("hello world"));
        assertThrows(IllegalArgumentException.class, () -> op(3).apply("four"));
    }

    @Test
    void composeIsOneThenTheOther() {
        TextOp a = op(5, " there", 6); // "hello world" -> "hello there world"
        TextOp b = op(-5, "bye", 12); // -> "bye there world"
        assertEquals("bye there world", a.compose(b).apply("hello world"));
        assertEquals(b.apply(a.apply("hello world")), a.compose(b).apply("hello world"));
        assertThrows(IllegalArgumentException.class, () -> a.compose(op(3)));
    }

    @Test
    void anInsertTheNextEditDeletesLeavesNothing() {
        TextOp typed = op(3, "abc", 2);
        TextOp erased = op(3, -3, 2);
        assertTrue(typed.compose(erased).isNoop());
    }

    @Test
    void concurrentInsertsAtOnePlacePutTheFirstArgumentFirst() {
        String doc = "ab";
        TextOp a = op(1, "X", 1);
        TextOp b = op(1, "Y", 1);
        TextOp.Pair p = TextOp.transform(a, b);
        assertEquals("aXYb", p.a().apply(b.apply(doc)));
        assertEquals("aXYb", p.b().apply(a.apply(doc)));
    }

    @Test
    void twoDeletesOfTheSameTextDeleteItOnce() {
        String doc = "abcdef";
        TextOp a = op(1, -3, 2); // delete bcd
        TextOp b = op(2, -3, 1); // delete cde
        TextOp.Pair p = TextOp.transform(a, b);
        assertEquals("af", p.a().apply(b.apply(doc)));
        assertEquals("af", p.b().apply(a.apply(doc)));
    }

    @Test
    void anInsertInsideARangeAnotherDeletesSurvives() {
        String doc = "abcdef";
        TextOp del = op(1, -4, 1); // delete bcde
        TextOp ins = op(3, "XY", 3); // insert in the middle of it
        TextOp.Pair p = TextOp.transform(del, ins);
        assertEquals("aXYf", p.a().apply(ins.apply(doc)));
        assertEquals("aXYf", p.b().apply(del.apply(doc)));
    }

    @Test
    void invertUndoesAndReadsOnlyTheDeletedRanges() {
        String doc = "hello world";
        TextOp a = op(2, "LL", -2, 1, -5, "there", 1);
        String after = a.apply(doc);
        StringBuilder read = new StringBuilder();
        TextOp inv = a.invert((s, e) -> {
            read.append('[').append(s).append(',').append(e).append(')');
            return doc.substring(s, e);
        });
        assertEquals(doc, inv.apply(after));
        assertEquals("[2,4)[5,10)", read.toString());
    }

    @Test
    void positionsMoveWithTheText() {
        TextOp a = op(2, "XYZ", 3, -2, 1); // a document of 8
        assertEquals(0, a.transformPosition(0, true));
        assertEquals(5, a.transformPosition(2, true), "an insert at the position pushes it when sticking after");
        assertEquals(2, a.transformPosition(2, false), "and leaves it in front otherwise");
        assertEquals(7, a.transformPosition(4, true));
        assertEquals(8, a.transformPosition(5, true), "the end of the kept run");
        assertEquals(8, a.transformPosition(6, true), "inside a deletion: pulled to where it was");
        assertEquals(8, a.transformPosition(7, true), "the first character after the deletion");
        assertEquals(9, a.transformPosition(8, true), "the end of the document");
        assertThrows(IllegalArgumentException.class, () -> a.transformPosition(9, true));
    }

    @Test
    void anEditorsBatchBecomesOneOperation() {
        // Two carets typing: each replacement at the position it had when it ran (after the first one).
        String doc = "one\ntwo\n";
        List<TextOp.Replacement> batch =
                List.of(new TextOp.Replacement(3, "", "!"), new TextOp.Replacement(8, "", "!"));
        TextOp op = TextOp.fromReplacements(doc.length(), batch);
        assertEquals("one!\ntwo!\n", op.apply(doc));
        assertThrows(
                IllegalArgumentException.class,
                () -> TextOp.fromReplacements(3, List.of(new TextOp.Replacement(2, "ab", ""))));
    }

    @Test
    void splicesComeLastFirstInBaseTerms() {
        TextOp a = op(2, "LL", -2, 1, -5, "there", 1);
        assertEquals(List.of(new TextOp.Splice(5, 10, "there"), new TextOp.Splice(2, 4, "LL")), a.toSplices());
        StringBuilder doc = new StringBuilder("hello world");
        for (TextOp.Splice s : a.toSplices()) {
            doc.replace(s.start(), s.end(), s.text());
        }
        assertEquals(a.apply("hello world"), doc.toString());
        assertTrue(TextOp.identity(4).toSplices().isEmpty());
    }

    @Test
    void anEditorsBatchIsTakenBackWithoutReadingTheDocument() {
        String doc = "one\ntwo\n";
        List<TextOp.Replacement> batch =
                List.of(new TextOp.Replacement(0, "one", "ONE!"), new TextOp.Replacement(5, "two", ""));
        String after = TextOp.fromReplacements(doc.length(), batch).apply(doc);
        assertEquals("ONE!\n\n", after);
        assertEquals(doc, TextOp.inverseOf(doc.length(), batch).apply(after));
    }

    @Test
    void insertedRangesAndTheFirstChangeAreInTheResultingDocument() {
        TextOp a = op(2, "XY", -1, 3, "Z", 1); // "abcdefg" -> "abXYdefZg"
        assertEquals("abXYdefZg", a.apply("abcdefg"));
        List<int[]> ranges = a.insertedRanges();
        assertEquals(2, ranges.size());
        assertEquals(List.of(2, 4), List.of(ranges.get(0)[0], ranges.get(0)[1]));
        assertEquals(List.of(7, 8), List.of(ranges.get(1)[0], ranges.get(1)[1]));
        assertEquals(2, a.firstChange());
        assertEquals(-1, TextOp.identity(3).firstChange());
    }

    @Test
    void lengthsThatOverflowAreRefused() {
        assertThrows(
                ArithmeticException.class,
                () -> TextOp.builder().retain(Integer.MAX_VALUE).retain(1));
    }

    // ---- properties, over seeded random documents and edits ----------------------------------------------

    private static final int SEEDS = 3_000;

    @Test
    void transformedEditsConvergeWhicheverAppliesFirst() {
        for (int seed = 0; seed < SEEDS; seed++) {
            Random r = new Random(seed);
            String doc = OpFuzz.randomDoc(r);
            TextOp a = OpFuzz.randomOp(r, doc);
            TextOp b = OpFuzz.randomOp(r, doc);
            TextOp.Pair p = TextOp.transform(a, b);
            String viaA = p.b().apply(a.apply(doc));
            String viaB = p.a().apply(b.apply(doc));
            assertEquals(viaA, viaB, "seed " + seed + ": " + a + " / " + b);
            assertFalse(OpFuzz.hasLoneSurrogate(viaA), "seed " + seed + " split a surrogate pair");
        }
    }

    @Test
    void composeInvertAndSplicesAgreeWithApply() {
        for (int seed = 0; seed < SEEDS; seed++) {
            Random r = new Random(seed);
            String doc = OpFuzz.randomDoc(r);
            TextOp a = OpFuzz.randomOp(r, doc);
            String mid = a.apply(doc);
            TextOp b = OpFuzz.randomOp(r, mid);
            assertEquals(b.apply(mid), a.compose(b).apply(doc), "compose, seed " + seed);
            assertEquals(doc, a.invert(doc).apply(mid), "invert, seed " + seed);
            StringBuilder spliced = new StringBuilder(doc);
            for (TextOp.Splice s : a.toSplices()) {
                spliced.replace(s.start(), s.end(), s.text());
            }
            assertEquals(mid, spliced.toString(), "splices, seed " + seed);
            // The splices, as an editor's batch run first to last, give the operation back.
            int shift = 0;
            List<TextOp.Splice> forward = a.toSplices().reversed();
            List<TextOp.Replacement> batch = new java.util.ArrayList<>();
            StringBuilder running = new StringBuilder(doc);
            for (TextOp.Splice s : forward) {
                int at = s.start() + shift;
                String removed = running.substring(at, s.end() + shift);
                batch.add(new TextOp.Replacement(at, removed, s.text()));
                running.replace(at, at + removed.length(), s.text());
                shift += s.text().length() - removed.length();
            }
            assertEquals(
                    a.apply(doc), TextOp.fromReplacements(doc.length(), batch).apply(doc), "batch, seed " + seed);
        }
    }

    /**
     * Through inserts, a position lands in the same place whichever edit applies first. (Not through deletes: a
     * position inside a range one edit deletes and the other inserts into can end on either side of the insert.
     * Presence is cosmetic and every new presence message puts it right.)
     */
    @Test
    void throughInsertsAPositionLandsInTheSamePlaceInBothOrders() {
        for (int seed = 0; seed < SEEDS; seed++) {
            Random r = new Random(seed);
            String doc = OpFuzz.randomDoc(r);
            TextOp a = OpFuzz.randomOp(r, doc, OpFuzz.TOKENS, false);
            TextOp b = OpFuzz.randomOp(r, doc, OpFuzz.TOKENS, false);
            TextOp.Pair p = TextOp.transform(a, b);
            int pos = r.nextInt(doc.length() + 1);
            int viaA = p.b().transformPosition(a.transformPosition(pos, true), true);
            int viaB = p.a().transformPosition(b.transformPosition(pos, true), true);
            assertEquals(viaA, viaB, "seed " + seed + " pos " + pos + ": " + a + " / " + b);
        }
    }
}
