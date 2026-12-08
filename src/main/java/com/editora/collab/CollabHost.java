package com.editora.collab;

import java.util.ArrayDeque;
import java.util.Iterator;

import org.jspecify.annotations.Nullable;

/**
 * The host's half of syncing one document: it puts every edit in order. A guest's edit, made on the host's
 * document at some earlier revision, is transformed past every edit integrated since, then becomes the next
 * revision; the host's own edits are integrated the same way at the current revision.
 *
 * <p>It keeps only the document's length and the last {@code logLimit} edits, not the text: the host's editor
 * holds the text. A guest further behind than the log reaches must take a fresh snapshot
 * ({@link StaleRevisionException}).
 *
 * <p>Not thread-safe: one owner integrates edits in the order they arrive.
 */
public final class CollabHost {

    /** An integrated edit: it made {@code revision}, and applies to the document at {@code revision - 1}. */
    public record Integrated(
            int revision, TextOp op, @Nullable Selection selection) {}

    /** One logged edit: the revision it made, the edit, and who made it ({@code seq} their numbering; host: 0). */
    public record Entry(int revision, TextOp op, String origin, long seq) {}

    private final int logLimit;
    private final ArrayDeque<Entry> log = new ArrayDeque<>();
    private int length;
    private int revision;

    /** A host for a document of {@code length} characters at {@code revision}, remembering {@code logLimit} edits. */
    public CollabHost(int length, int revision, int logLimit) {
        if (length < 0 || revision < 0 || logLimit < 1) {
            throw new IllegalArgumentException("length " + length + ", revision " + revision + ", log " + logLimit);
        }
        this.length = length;
        this.revision = revision;
        this.logLimit = logLimit;
    }

    public int revision() {
        return revision;
    }

    public int length() {
        return length;
    }

    /** The oldest revision a guest may still send an edit against. */
    public int oldestRevision() {
        return revision - log.size();
    }

    /**
     * Integrates a guest's edit made on the document at {@code base}, with the guest's selection after it.
     *
     * @throws StaleRevisionException if {@code base} is older than the log reaches
     * @throws IllegalArgumentException if {@code base} is in the future or the edit does not fit the document: the
     *     guest broke the protocol
     */
    public Integrated receive(int base, TextOp op, @Nullable Selection selection) throws StaleRevisionException {
        return receive(base, op, selection, "", 0);
    }

    /** As {@link #receive(int, TextOp, Selection)}, logging the edit as {@code origin}'s {@code seq}-th. */
    public Integrated receive(int base, TextOp op, @Nullable Selection selection, String origin, long seq)
            throws StaleRevisionException {
        Iterator<TextOp> since = ops(base);
        TextOp edit = op;
        // A selection outside the document is dropped, not trusted.
        Selection sel = selection != null && selection.fits(op.targetLength()) ? selection : null;
        while (since.hasNext()) {
            TextOp.Pair p = TextOp.transform(edit, since.next());
            edit = p.a();
            if (sel != null) {
                sel = sel.transform(p.b());
            }
        }
        if (edit.baseLength() != length) {
            throw new IllegalArgumentException("edit for " + edit.baseLength() + " chars, document has " + length);
        }
        length = edit.targetLength();
        revision++;
        log.addLast(new Entry(revision, edit, origin, seq));
        if (log.size() > logLimit) {
            log.removeFirst();
        }
        return new Integrated(revision, edit, sel);
    }

    /**
     * Starts again from a document of {@code length} characters, at a new revision with an empty log: the host's
     * editor no longer holds what this host counted (it changed text an edit put in), so every guest must take a
     * fresh snapshot. Any edit made on an older revision is then {@linkplain StaleRevisionException stale}.
     */
    public void restart(int length) {
        if (length < 0) {
            throw new IllegalArgumentException("length " + length);
        }
        this.length = length;
        revision++;
        log.clear();
    }

    /** Integrates an edit made in the host's own editor (always on the current revision). */
    public Integrated applyLocal(TextOp op, String self) {
        try {
            return receive(revision, op, null, self, 0);
        } catch (StaleRevisionException e) {
            throw new IllegalStateException("the current revision cannot be stale", e);
        }
    }

    /**
     * A guest's selection, taken on the document at {@code base}, in terms of the current document; null if it
     * does not fit.
     */
    public @Nullable Selection presence(int base, Selection selection) throws StaleRevisionException {
        Iterator<TextOp> since = ops(base);
        Selection sel = selection;
        while (since.hasNext()) {
            TextOp edit = since.next();
            if (!sel.fits(edit.baseLength())) {
                return null;
            }
            sel = sel.transform(edit);
        }
        return sel.fits(length) ? sel : null;
    }

    /**
     * Where position {@code pos} of the document at {@code base} is in the current document; -1 if it does not fit.
     *
     * @throws StaleRevisionException if the log does not reach back to {@code base}
     */
    public int position(int base, int pos, boolean stickAfter) throws StaleRevisionException {
        Iterator<TextOp> since = ops(base);
        int p = pos;
        while (since.hasNext()) {
            TextOp edit = since.next();
            if (p < 0 || p > edit.baseLength()) {
                return -1;
            }
            p = edit.transformPosition(p, stickAfter);
        }
        return p >= 0 && p <= length ? p : -1;
    }

    /**
     * The logged edits after {@code base}, oldest first: what a guest that has the document at {@code base} missed.
     *
     * @throws StaleRevisionException if the log does not reach back to {@code base}
     */
    public java.util.List<Entry> entriesSince(int base) throws StaleRevisionException {
        java.util.List<Entry> out = new java.util.ArrayList<>();
        Iterator<Entry> it = since(base);
        while (it.hasNext()) {
            out.add(it.next());
        }
        return out;
    }

    private Iterator<TextOp> ops(int base) throws StaleRevisionException {
        Iterator<Entry> entries = since(base);
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                return entries.hasNext();
            }

            @Override
            public TextOp next() {
                return entries.next().op();
            }
        };
    }

    private Iterator<Entry> since(int base) throws StaleRevisionException {
        if (base > revision || base < 0) {
            throw new IllegalArgumentException("revision " + base + " is not in 0.." + revision);
        }
        if (base < oldestRevision()) {
            throw new StaleRevisionException(base, oldestRevision());
        }
        Iterator<Entry> it = log.iterator();
        for (int skip = base - oldestRevision(); skip > 0; skip--) {
            it.next();
        }
        return it;
    }
}
