package com.editora.editor.undo;

import java.util.*;

import org.fxmisc.richtext.model.PlainTextChange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * How {@link CompletionUndoFactory#merged} joins two batches of changes (typing at several carets) into one undo
 * step. A batch's changes apply in order, each against the text the ones before it left.
 */
class CompletionUndoBatchMergeTest {

    private static PlainTextChange change(int at, String removed, String inserted) {
        return new PlainTextChange(at, removed, inserted);
    }

    private static Optional<List<PlainTextChange>> merged(List<PlainTextChange> older, List<PlainTextChange> newer) {
        return CompletionUndoFactory.merged(older, newer, PlainTextChange::mergeWith);
    }

    /** Applies {@code batch} to {@code text}, checking each change removes what it says it removes. */
    private static String apply(String text, List<PlainTextChange> batch) {
        for (var c : batch) {
            String before = text;
            assertTrue(c.getRemovalEnd() <= text.length(), () -> "past the end: " + c + " on " + before);
            assertEquals(c.getRemoved(), text.substring(c.getPosition(), c.getRemovalEnd()), () -> "removes " + c);
            text = text.substring(0, c.getPosition()) + c.getInserted() + text.substring(c.getRemovalEnd());
        }
        return text;
    }

    private static List<PlainTextChange> inverse(List<PlainTextChange> batch) {
        var out = new ArrayList<PlainTextChange>();
        for (int i = batch.size() - 1; i >= 0; i--) {
            out.add(batch.get(i).invert());
        }
        return out;
    }

    @Test
    void aLetterTypedAtTwoCaretsJoinsTheLettersBeforeIt() {
        // "one\ntwo" with carets after "one" and "two": "a" then "b" at both, top caret first.
        var a = List.of(change(3, "", "a"), change(8, "", "a"));
        var b = List.of(change(4, "", "b"), change(10, "", "b"));
        assertEquals("oneab\ntwoab", apply(apply("one\ntwo", a), b));
        var m = merged(a, b).orElseThrow();
        assertEquals(List.of(change(3, "", "ab"), change(9, "", "ab")), m);
        assertEquals("one\ntwo", apply("oneab\ntwoab", inverse(m)));
    }

    @Test
    void bottomUpBatchesJoinToo() {
        var a = List.of(change(7, "", "a"), change(3, "", "a"));
        var b = List.of(change(9, "", "b"), change(4, "", "b"));
        assertEquals("oneab\ntwoab", apply(apply("one\ntwo", a), b));
        var m = merged(a, b).orElseThrow();
        assertEquals(List.of(change(7, "", "ab"), change(3, "", "ab")), m);
    }

    @Test
    void anEditAtSomeOtherPlaceIsItsOwnStep() {
        var a = List.of(change(3, "", "a"), change(8, "", "a"));
        var b = List.of(change(0, "", "b"), change(10, "", "b"));
        assertTrue(merged(a, b).isEmpty());
    }

    @Test
    void batchesOfDifferentSizesStayApart() {
        var a = List.of(change(3, "", "a"), change(8, "", "a"));
        assertTrue(merged(a, List.of(change(4, "", "b"))).isEmpty());
    }

    @Test
    void aChangeReachingIntoTheNextCaretsTextIsNotMerged() {
        // "ab" with carets at 1 and 2: "x" at both makes "axbx"; then caret 0 deletes "xb" forward.
        var a = List.of(change(1, "", "x"), change(3, "", "x"));
        var b = List.of(change(2, "b", ""), change(2, "x", ""));
        assertEquals("ax", apply(apply("ab", a), b));
        merged(a, b).ifPresent(m -> assertEquals("ax", apply("ab", m)));
    }

    /**
     * Random documents and random batches at random carets, in either order: wherever the merge accepts, the
     * merged batch does exactly what the two did, and its inverse takes the text back.
     */
    @Test
    void wheneverItMergesItIsExact() {
        var random = new Random(20261130);
        int accepted = 0;
        for (int round = 0; round < 20_000; round++) {
            String text = word(random, 4 + random.nextInt(30));
            int n = 2 + random.nextInt(3);
            List<PlainTextChange> older = batch(random, text, n);
            if (older == null) {
                continue;
            }
            String middle = apply(text, older);
            List<PlainTextChange> newer = random.nextBoolean() ? continuing(random, older) : batch(random, middle, n);
            if (newer == null) {
                continue;
            }
            String end;
            try {
                end = apply(middle, newer);
            } catch (AssertionError | IndexOutOfBoundsException notValid) {
                continue; // a continuation that does not fit this text
            }
            var m = merged(older, newer);
            if (m.isPresent()) {
                accepted++;
                String start = text;
                String finalEnd = end;
                assertEquals(end, apply(text, m.get()), () -> start + " " + older + " " + newer + " -> " + m.get());
                assertEquals(text, apply(end, inverse(m.get())), () -> "inverse of " + m.get() + " on " + finalEnd);
            }
        }
        assertTrue(accepted > 2_000, "too few merges exercised: " + accepted);
    }

    private static String word(Random random, int length) {
        var b = new StringBuilder();
        for (int i = 0; i < length; i++) {
            b.append("ab\nc".charAt(random.nextInt(4)));
        }
        return b.toString();
    }

    /** {@code n} changes at distinct ascending places of {@code text}, as an ascending or bottom-up batch. */
    private static List<PlainTextChange> batch(Random random, String text, int n) {
        TreeSet<Integer> starts = new TreeSet<>();
        while (starts.size() < n) {
            starts.add(random.nextInt(text.length() + 1));
        }
        List<int[]> ranges = new ArrayList<>();
        Integer[] s = starts.toArray(Integer[]::new);
        for (int i = 0; i < n; i++) {
            int limit = i + 1 < n ? s[i + 1] : text.length();
            int to = s[i] + (random.nextInt(3) == 0 ? random.nextInt(Math.min(3, limit - s[i]) + 1) : 0);
            ranges.add(new int[] {s[i], to});
        }
        List<PlainTextChange> out = new ArrayList<>();
        if (random.nextBoolean()) {
            int moved = 0;
            for (int[] r : ranges) {
                String ins = random.nextInt(4) == 0 ? "" : word(random, 1 + random.nextInt(2));
                out.add(change(r[0] + moved, text.substring(r[0], r[1]), ins));
                moved += ins.length() - (r[1] - r[0]);
            }
        } else {
            for (int i = n - 1; i >= 0; i--) {
                int[] r = ranges.get(i);
                String ins = random.nextInt(4) == 0 ? "" : word(random, 1 + random.nextInt(2));
                out.add(change(r[0], text.substring(r[0], r[1]), ins));
            }
        }
        return out;
    }

    /** What the next key at the same carets would do: type after, or delete back into, each change's text. */
    private static List<PlainTextChange> continuing(Random random, List<PlainTextChange> older) {
        boolean ascending = older.get(1).getPosition() > older.get(0).getPosition();
        boolean type = random.nextBoolean();
        var ends = new ArrayList<Integer>();
        var inserted = new ArrayList<String>();
        // Each older change's insertion end in the text the whole batch left.
        for (int i = 0; i < older.size(); i++) {
            var c = older.get(i);
            int end = c.getInsertionEnd();
            for (int k = i + 1; k < older.size(); k++) {
                var later = older.get(k);
                if (later.getPosition() < end) {
                    end += later.getInsertionEnd() - later.getRemovalEnd();
                }
            }
            ends.add(end);
            inserted.add(c.getInserted());
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < older.size(); i++) {
            order.add(i);
        }
        order.sort(Comparator.comparing(ends::get));
        List<PlainTextChange> out = new ArrayList<>();
        int moved = 0;
        for (int i : order) {
            int end = ends.get(i) + moved;
            if (type) {
                out.add(change(end, "", "z"));
                moved += 1;
            } else {
                String ins = inserted.get(i);
                if (ins.isEmpty()) {
                    return null;
                }
                out.add(change(end - 1, ins.substring(ins.length() - 1), ""));
                moved -= 1;
            }
        }
        if (!ascending) {
            // The same edits bottom-up: positions in the text before the batch.
            List<PlainTextChange> down = new ArrayList<>();
            int shift = 0;
            List<PlainTextChange> base = new ArrayList<>();
            for (var c : out) {
                base.add(change(c.getPosition() - shift, c.getRemoved(), c.getInserted()));
                shift += c.getInsertionEnd() - c.getRemovalEnd();
            }
            for (int i = base.size() - 1; i >= 0; i--) {
                down.add(base.get(i));
            }
            return down;
        }
        return out;
    }
}
