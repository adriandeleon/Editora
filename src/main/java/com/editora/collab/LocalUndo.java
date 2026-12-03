package com.editora.collab;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

import org.jspecify.annotations.Nullable;

/**
 * One participant's undo and redo while others edit the same document: Undo takes back only this participant's
 * own edits, wherever other people's edits have since moved them.
 *
 * <p>Each entry is the inverse of a local edit (or of a group of them). When a remote edit arrives, every entry is
 * transformed past it, newest first — the newest entry applies to the current document, and the remote edit,
 * transformed past that entry, applies to the document the next entry applies to, and so on down. So an entry
 * always applies to the document as it is when its turn comes, and it never deletes text someone else inserted:
 * the inverse of an insert deletes only the inserted characters, and a transformed delete steps around text
 * inserted inside its range.
 *
 * <p>The spike (phase 0) showed why this is needed: with remote edits in the editor's own history, Undo took out
 * the other person's text; kept out of it without this, Undo deleted the wrong characters.
 *
 * <p>Not thread-safe. Grouping (which edits undo together) is the caller's choice ({@code merge}).
 */
public final class LocalUndo {

    private final int capacity;
    private final Deque<TextOp> undo = new ArrayDeque<>();
    private final Deque<TextOp> redo = new ArrayDeque<>();

    /** A history of at most {@code capacity} undo entries; the oldest falls off. */
    public LocalUndo(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity " + capacity);
        }
        this.capacity = capacity;
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    /** Undo entries held (tests of the bound). */
    public int undoDepth() {
        return undo.size();
    }

    /**
     * Records a local edit, given the document it applied to (only its deleted ranges are read). With
     * {@code merge}, it joins the newest entry and one Undo takes both back. A new edit clears the redo history.
     */
    public void record(TextOp edit, TextOp.TextSlice before, boolean merge) {
        recordInverse(edit.invert(before), merge);
    }

    /**
     * As {@link #record}, given the edit's inverse already (an editor that knows what each replacement removed
     * builds it without reading the document: {@link TextOp#inverseOf}).
     */
    public void recordInverse(TextOp inverse, boolean merge) {
        redo.clear();
        if (merge && !undo.isEmpty()) {
            TextOp both = inverse.compose(undo.pop()); // undo the newer edit first, then the older
            if (!both.isNoop()) {
                undo.push(both);
            }
            return;
        }
        if (inverse.isNoop()) {
            return;
        }
        undo.push(inverse);
        if (undo.size() > capacity) {
            undo.removeLast();
        }
    }

    /** Forgets both histories (a resync replaced the document). */
    public void clear() {
        undo.clear();
        redo.clear();
    }

    /** Carries both histories past a remote edit that has just been applied to the current document. */
    public void transform(TextOp remote) {
        rebase(undo, remote);
        rebase(redo, remote);
    }

    /**
     * Takes the newest undo entry: the edit to apply to the document now ({@code current}), which is also the
     * edit to send. Null if there is nothing to undo or the entry has become a no-op (others removed all of it).
     */
    public @Nullable TextOp undo(TextOp.TextSlice current) {
        return step(undo, redo, current);
    }

    /** As {@link #undo}, for the newest redo entry. */
    public @Nullable TextOp redo(TextOp.TextSlice current) {
        return step(redo, undo, current);
    }

    private static @Nullable TextOp step(Deque<TextOp> from, Deque<TextOp> to, TextOp.TextSlice current) {
        while (!from.isEmpty()) {
            TextOp edit = from.pop();
            if (edit.isNoop()) {
                continue; // everything it would take back is gone already
            }
            to.push(edit.invert(current));
            return edit;
        }
        return null;
    }

    private static void rebase(Deque<TextOp> entries, TextOp remote) {
        TextOp r = remote;
        Deque<TextOp> moved = new ArrayDeque<>(entries.size());
        for (Iterator<TextOp> it = entries.iterator(); it.hasNext(); ) { // newest first
            TextOp.Pair p = TextOp.transform(it.next(), r);
            if (!p.a().isNoop()) { // others removed all of it: nothing left to take back
                moved.addLast(p.a());
            }
            r = p.b();
        }
        entries.clear();
        entries.addAll(moved);
    }
}
