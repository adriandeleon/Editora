package com.editora.editops;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Tab / Shift-Tab with several carets: the buffer's own Tab at every caret, as one edit.
 *
 * <p>Each caret gets exactly the edit a lone caret would get there ({@link Edits} — the smart Tab of a code
 * buffer, the plain one of prose): indent the selected lines, indent or dedent the caret's line, or insert
 * one indent unit. The multi-caret add-on typed a literal tab character at every caret instead, whatever
 * the indent style and whatever was selected.
 *
 * <p>Two carets can ask for the same text to be rewritten (both on one line, both wanting it indented). The
 * first in document order wins and the other caret simply rides along, so a line is never indented twice.
 *
 * <p>Pure: no toolkit dependency.
 */
public final class MultiTab {

    private MultiTab() {}

    /** The single-caret Tab edit for a selection of {@code text}; null when Tab does not apply at all. */
    @FunctionalInterface
    public interface Edits {
        Indenter.TabEdit edit(String text, int selStart, int selEnd, boolean shift);
    }

    /** {@link Edits} for a caller whose document is not a String: it reads what it needs itself. */
    @FunctionalInterface
    public interface CaretEdits {
        Indenter.@Nullable TabEdit edit(int selStart, int selEnd, boolean shift);
    }

    /** One replacement, in the coordinates of the text before any of them. */
    public record Change(int from, int to, String replacement) {}

    /** One caret's selection afterwards, in the coordinates of the text after all of them. */
    public record Range(int anchor, int caret) {}

    /**
     * @param changes disjoint, ascending — ready for a relative multi-change
     * @param ranges one per caret, in the order the carets were given
     */
    public record Plan(List<Change> changes, List<Range> ranges) {}

    /**
     * Plans Tab ({@code shift == false}) or Shift-Tab for {@code carets} (each {@code {anchor, caret}}).
     * Returns null when {@code edits} declines any caret (a read-only or huge buffer), so the caller leaves
     * the key alone.
     */
    public static @Nullable Plan plan(String text, List<int[]> carets, boolean shift, Edits edits) {
        return plan(carets, shift, (selStart, selEnd, back) -> edits.edit(text, selStart, selEnd, back));
    }

    /** As {@link #plan(String, List, boolean, Edits)}, without handing the document's text through. */
    public static @Nullable Plan plan(List<int[]> carets, boolean shift, CaretEdits edits) {
        int n = carets.size();
        Indenter.TabEdit[] wanted = new Indenter.TabEdit[n];
        for (int i = 0; i < n; i++) {
            int anchor = carets.get(i)[0];
            int caret = carets.get(i)[1];
            Indenter.TabEdit edit = edits.edit(Math.min(anchor, caret), Math.max(anchor, caret), shift);
            if (edit == null) {
                return null;
            }
            wanted[i] = edit;
        }
        return plan(carets, wanted);
    }

    /**
     * As {@link #plan(List, boolean, CaretEdits)} for edits already worked out, one per caret. Two deletions that
     * reach into each other (Kill Word backwards from two places in one word) become one that covers both; any
     * other edit that reaches into an earlier one is dropped and its caret rides along.
     */
    public static Plan plan(List<int[]> carets, Indenter.TabEdit[] wanted) {
        int n = carets.size();
        List<Integer> order = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            order.add(i);
        }
        order.sort(Comparator.comparingInt((Integer i) -> wanted[i].from()).thenComparingInt(i -> wanted[i].to()));

        int[] changeIndex = new int[n];
        Arrays.fill(changeIndex, -1);
        List<Change> changes = new ArrayList<>(n);
        int lastTo = Integer.MIN_VALUE;
        int lastFrom = Integer.MIN_VALUE;
        for (int i : order) {
            Indenter.TabEdit e = wanted[i];
            boolean real = e.from() != e.to() || !e.replacement().isEmpty();
            boolean sameSpot = e.from() == lastFrom && e.to() == e.from(); // two insertions at one offset
            if (real && e.from() >= lastTo && !sameSpot) {
                changeIndex[i] = changes.size();
                changes.add(new Change(e.from(), e.to(), e.replacement()));
                lastFrom = e.from();
                lastTo = e.to();
            } else if (real && e.to() > lastTo && e.replacement().isEmpty()) {
                Change last = changes.getLast();
                if (last.replacement().isEmpty()) {
                    changes.set(changes.size() - 1, new Change(last.from(), e.to(), ""));
                    lastTo = e.to();
                }
            }
        }
        return new Plan(changes, ranges(carets, wanted, changes, changeIndex));
    }

    /**
     * Where every caret lands once {@code changes} (disjoint, ascending) are made: a caret whose own edit is change
     * {@code changeIndex[i]} gets that edit's selection, one whose edit changes nothing the place it asked for, and
     * one with no edit of its own ({@code wanted[i]} null, or dropped) stays with its text.
     */
    static List<Range> ranges(
            List<int[]> carets, Indenter.@Nullable TabEdit[] wanted, List<Change> changes, int[] changeIndex) {
        int n = carets.size();
        int[] grown = new int[changes.size() + 1]; // what the changes before each one added
        for (int k = 0; k < changes.size(); k++) {
            grown[k + 1] = grown[k] + growth(changes.get(k));
        }
        List<Range> ranges = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int anchor = carets.get(i)[0];
            int caret = carets.get(i)[1];
            Indenter.TabEdit e = wanted[i];
            int start;
            int end;
            if (e != null && changeIndex[i] >= 0) { // its own edit's selection, moved by the edits above it
                int moved = grown[changeIndex[i]];
                start = own(changes, e, moved, e.selStart());
                end = own(changes, e, moved, e.selEnd());
            } else if (e != null && e.from() == e.to() && e.replacement().isEmpty()) {
                start = carry(changes, e.selStart()); // nothing to change, a caret to place
                end = carry(changes, e.selEnd());
            } else { // another caret's edit covers this one's: ride along
                start = carry(changes, Math.min(anchor, caret));
                end = carry(changes, Math.max(anchor, caret));
            }
            ranges.add(caret < anchor ? new Range(end, start) : new Range(start, end));
        }
        return ranges;
    }

    /**
     * Where a position of an edit's own selection (in the text after that one edit) lands once every change is
     * made. Inside its own replacement it only moves by the changes above it ({@code moved}); outside it, it is a
     * place in the old text another caret's change may have rewritten too — Delete Line at two adjacent carets
     * puts the first caret on the next line, which the second deletes — so it is carried through all of them.
     */
    private static int own(List<Change> changes, Indenter.TabEdit e, int moved, int position) {
        int ownEnd = e.from() + e.replacement().length();
        if (position >= e.from() && position <= ownEnd) {
            return position + moved;
        }
        int old = position < e.from() ? position : position - (e.replacement().length() - (e.to() - e.from()));
        return carry(changes, old);
    }

    private static int growth(Change c) {
        return c.replacement().length() - (c.to() - c.from());
    }

    /**
     * Where an offset of the old text lands: moved by the changes before it; inside a rewritten stretch it
     * keeps its distance from that stretch's end (an indent grows at the front, the text after it does not).
     */
    private static int carry(List<Change> changes, int position) {
        int shift = 0;
        for (Change c : changes) {
            if (c.to() <= position) {
                shift += growth(c);
            } else if (c.from() < position) {
                int newStart = c.from() + shift;
                return Math.max(newStart, newStart + c.replacement().length() - (c.to() - position));
            }
        }
        return position + shift;
    }
}
