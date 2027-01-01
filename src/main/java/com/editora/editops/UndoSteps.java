package com.editora.editops;

import java.util.ArrayList;
import java.util.List;

/**
 * A document's undo and redo steps as plain data, for keeping them from one opening of the file to the next. Pure.
 *
 * @param steps oldest first; each is the changes of one step, in the order they were made
 * @param undoCount how many of {@code steps} lie before the document's present text, so are undone; the rest are
 *     redone
 */
public record UndoSteps(List<List<Change>> steps, int undoCount) {

    /** {@code removed} replaced by {@code inserted} at {@code position}. */
    public record Change(int position, String removed, String inserted) {}

    /** Most removed and inserted characters kept for one file. */
    public static final int MAX_CHARS = 4 * 1024 * 1024;

    public UndoSteps {
        steps = List.copyOf(steps);
        if (undoCount < 0 || undoCount > steps.size()) {
            throw new IllegalArgumentException("undoCount " + undoCount + " of " + steps.size());
        }
    }

    public boolean isEmpty() {
        return steps.isEmpty();
    }

    /**
     * These steps for a file whose saved text is {@code saved} where the document held {@code text}: saving may trim
     * lines or end the last one. That change becomes the newest step, and nothing is left to redo.
     */
    public UndoSteps saved(String text, String saved) {
        if (text.equals(saved)) {
            return this;
        }
        int shorter = Math.min(text.length(), saved.length());
        int start = 0;
        while (start < shorter && text.charAt(start) == saved.charAt(start)) {
            start++;
        }
        int end = 0;
        while (end < shorter - start
                && text.charAt(text.length() - 1 - end) == saved.charAt(saved.length() - 1 - end)) {
            end++;
        }
        List<List<Change>> out = new ArrayList<>(steps.subList(0, undoCount));
        out.add(List.of(new Change(
                start, text.substring(start, text.length() - end), saved.substring(start, saved.length() - end))));
        return new UndoSteps(out, out.size());
    }

    /** The steps nearest the present text that hold at most {@code maxChars}: undo steps first, then redo steps. */
    public UndoSteps within(int maxChars) {
        long left = maxChars;
        int first = undoCount;
        while (first > 0 && chars(steps.get(first - 1)) <= left) {
            left -= chars(steps.get(--first));
        }
        int last = undoCount;
        while (last < steps.size() && chars(steps.get(last)) <= left) {
            left -= chars(steps.get(last++));
        }
        return new UndoSteps(steps.subList(first, last), undoCount - first);
    }

    private static long chars(List<Change> step) {
        long chars = 0;
        for (Change c : step) {
            chars += (long) c.removed().length() + c.inserted().length();
        }
        return chars;
    }

    /** Whether every step lies inside the document when undone and redone from a text of {@code length}. */
    public boolean fits(int length) {
        long now = length;
        for (int i = undoCount - 1; i >= 0; i--) {
            for (Change c : steps.get(i).reversed()) {
                if (c.position() < 0 || (long) c.position() + c.inserted().length() > now) {
                    return false;
                }
                now += c.removed().length() - c.inserted().length();
            }
        }
        now = length;
        for (List<Change> step : steps.subList(undoCount, steps.size())) {
            for (Change c : step) {
                if (c.position() < 0 || (long) c.position() + c.removed().length() > now) {
                    return false;
                }
                now += c.inserted().length() - c.removed().length();
            }
        }
        return true;
    }
}
