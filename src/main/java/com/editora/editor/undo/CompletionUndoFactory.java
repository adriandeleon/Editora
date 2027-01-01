package com.editora.editor.undo;

import java.time.Duration;
import java.util.*;
import java.util.function.*;

import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.PlainTextChange;
import org.fxmisc.richtext.model.RichTextChange;
import org.fxmisc.richtext.model.TextChange;
import org.fxmisc.richtext.util.UndoUtils;
import org.fxmisc.undo.UndoManager;
import org.fxmisc.undo.UndoManagerFactory;
import org.fxmisc.undo.impl.ChangeQueue;
import org.fxmisc.undo.impl.UndoManagerImpl;
import org.jspecify.annotations.Nullable;
import org.reactfx.EventStream;

/** Keeps UndoFX's replay/merge/mark machinery, with a bounded queue able to rebase delayed imports. */
public final class CompletionUndoFactory implements UndoManagerFactory {
    /**
     * Most text (removed plus inserted characters) the undo queue of one document retains — and, through
     * {@link UndoQueueBudget#APP}, the queues of all documents together. The entry count alone bounds nothing:
     * one entry can hold a rewrite of a multi-megabyte document. 64 M characters is at most 128 MB of UTF-16
     * text, and far beyond any history made of ordinary edits.
     */
    public static final long RETAINED_CHARS = 64L << 20;

    private final int capacity;

    /** The text one undo entry retains: for every change in the batch, what it removed and what it inserted. */
    static long retainedChars(Object batch) {
        if (!(batch instanceof List<?> changes)) {
            return 0;
        }
        long chars = 0;
        for (Object change : changes) {
            if (change instanceof TextChange<?, ?> text) {
                chars += (long) text.getRemovalEnd() + text.getInsertionEnd() - 2L * text.getPosition();
            }
        }
        return chars;
    }

    CompletionUndoFactory(int capacity) {
        this.capacity = capacity;
    }

    /**
     * The one undo history of {@code view}'s document. A split's second view shares the document, and its
     * change stream is the document's, so a manager per view would each record the other's undo as a fresh
     * edit and "undo" it back in. Both views are given this one instead; it replays a change through
     * {@code target} — the view the user is in — so that view's caret is the one taken to the change.
     *
     * <p>{@code pause} is UndoFX's preventMergeDelay: edits further apart than that start a new undo group
     * (the idle break of {@link UndoMerge}).
     */
    public static UndoManager<?> forDocument(CodeArea view, Supplier<CodeArea> target, int capacity, Duration pause) {
        return forDocument(view, target, capacity, pause, () -> false);
    }

    /**
     * As above, leaving out of the history every change made while {@code untracked} holds: text the editor
     * put there itself and the user never typed (a followed log's new lines). Recorded, one Undo would take
     * the newest lines of the log back out and mark the file modified. The owner of such a change keeps the
     * history consistent — a change that moves earlier text must forget it.
     */
    public static UndoManager<?> forDocument(
            CodeArea view,
            Supplier<CodeArea> target,
            int capacity,
            Duration pause,
            java.util.function.BooleanSupplier untracked) {
        var factory = new CompletionUndoFactory(capacity);
        return view.isPreserveStyle()
                ? factory.createMultiChangeUM(
                        view.multiRichChanges().filter(changes -> !untracked.getAsBoolean()),
                        TextChange::invert,
                        changes ->
                                UndoUtils.applyMultiRichTextChange(target.get()).accept(changes),
                        TextChange::mergeWith,
                        TextChange::isIdentity,
                        pause)
                : factory.createMultiChangeUM(
                        view.multiPlainChanges().filter(changes -> !untracked.getAsBoolean()),
                        TextChange::invert,
                        changes -> UndoUtils.applyMultiPlainTextChange(target.get())
                                .accept(changes),
                        TextChange::mergeWith,
                        TextChange::isIdentity,
                        pause);
    }

    @Override
    public <C> UndoManager<C> createSingleChangeUM(
            EventStream<C> changes,
            Function<? super C, ? extends C> invert,
            Consumer<C> apply,
            BiFunction<C, C, Optional<C>> merge,
            Predicate<C> identity,
            Duration delay) {
        return UndoManagerFactory.fixedSizeHistoryFactory(capacity)
                .createSingleChangeUM(changes, invert, apply, merge, identity, delay);
    }

    @Override
    public <C> UndoManager<List<C>> createMultiChangeUM(
            EventStream<List<C>> changes,
            Function<? super C, ? extends C> invert,
            Consumer<List<C>> apply,
            BiFunction<C, C, Optional<C>> merge,
            Predicate<C> identity,
            Duration delay) {
        var queue = new RebasableQueue<List<C>>(capacity);
        // UndoFX's own multi-change manager, with a merge of two batches that keeps every caret's offsets (merged).
        var delegate = new UndoManagerImpl<List<C>>(
                queue,
                batch -> inverted(batch, invert),
                apply,
                (older, newer) -> merged(older, newer, merge),
                batch -> batch.stream().allMatch(identity),
                changes,
                delay);
        var manager = new CompletionUndoManager<>(delegate, queue);
        queue.replaced = manager::replaceEntries;
        return manager;
    }

    /** A batch's inverse: each change inverted, last first, as UndoFX's multi-change manager makes it. */
    private static <C> List<C> inverted(List<C> batch, Function<? super C, ? extends C> invert) {
        List<C> out = new ArrayList<>(batch.size());
        for (int i = batch.size() - 1; i >= 0; i--) {
            out.add(invert.apply(batch.get(i)));
        }
        return out;
    }

    /**
     * Two consecutive batches as one, when they can be. UndoFX's multi-change manager merged two batches of the
     * same size pair by pair, but the changes of a batch are each placed after the ones before them in it, so a
     * pair that merges on its own can make a batch whose inverse is not what the document received: the next
     * undo then failed with "Unexpected change received" (found by {@code UndoRedoPropertyFxTest}).
     *
     * <p>A batch of one change (typing at one caret) merges with the next one as UndoFX merges it. Two batches
     * of several changes (typing at several carets) merge when, caret by caret, the newer change continues the
     * older one and stays clear of every other caret's text; {@link #mergedPerCaret} works the positions out.
     * Otherwise the newer batch is its own step.
     */
    static <C> Optional<List<C>> merged(List<C> older, List<C> newer, BiFunction<C, C, Optional<C>> merge) {
        if (older.isEmpty()) {
            return Optional.of(newer);
        }
        if (newer.isEmpty()) {
            return Optional.of(older);
        }
        if (older.size() != newer.size()) {
            return Optional.empty();
        }
        if (older.size() == 1) {
            return merge.apply(older.getFirst(), newer.getFirst()).map(one -> new ArrayList<>(List.of(one)));
        }
        return mergedPerCaret(older, newer, merge);
    }

    /** A change of a batch, placed in the document as it was before the batch: start, end, and the length change. */
    private record Edit(int from, int to, int delta) {}

    /**
     * {@link #merged} for two batches of {@code n > 1} changes each. Both must be in caret order — each change
     * after the one before it (positions grow by the earlier changes' length changes) or each before it (the
     * bottom-up order, where positions need no adjusting) — with no two of a batch's changes overlapping.
     * Change {@code i} of the newer batch is moved back into the older batch's own frame for change {@code i}
     * (before the older batch's later changes, which lie after it), merged with the older change {@code i},
     * and the merged changes are placed in the older batch's order again. Every newer change has to touch only
     * its own caret's text: one that reached a neighbour's would merge into the wrong change.
     */
    @SuppressWarnings("unchecked")
    private static <C> Optional<List<C>> mergedPerCaret(
            List<C> older, List<C> newer, BiFunction<C, C, Optional<C>> merge) {
        if (!(older.getFirst() instanceof TextChange<?, ?>)) {
            return Optional.empty();
        }
        int n = older.size();
        Boolean olderAscending = ascending(older);
        Boolean newerAscending = ascending(newer);
        if (olderAscending == null || newerAscending == null) {
            return Optional.empty();
        }
        List<Edit> a = edits(older, olderAscending);
        List<Edit> b = edits(newer, newerAscending);
        if (a == null || b == null) {
            return Optional.empty();
        }
        // a and b are in ascending caret order, b's positions in the document the older batch left.
        List<C> olderSorted = olderAscending ? older : older.reversed();
        List<C> newerSorted = newerAscending ? newer : newer.reversed();
        var merged = new ArrayList<C>(n);
        int shift = 0; // what the older batch's changes before caret i moved the text by
        int prevEnd = Integer.MIN_VALUE; // where caret i-1's merged change ends, before either batch
        for (int i = 0; i < n; i++) {
            Edit ai = a.get(i);
            Edit bi = b.get(i);
            // Caret i's own stretch of the document the older batch left: from the end of caret i-1's text to
            // the start of caret i+1's.
            int low = i == 0 ? 0 : a.get(i - 1).to() + shift;
            int high = i == n - 1 ? Integer.MAX_VALUE : a.get(i + 1).from() + shift + ai.delta();
            if (bi.from() < low || bi.to() > high) {
                return Optional.empty();
            }
            C newerHere = (C) moved((TextChange<?, ?>) newerSorted.get(i), bi.from() - shift);
            C olderHere = (C) moved((TextChange<?, ?>) olderSorted.get(i), ai.from());
            Optional<C> one = merge.apply(olderHere, newerHere);
            if (one.isEmpty()) {
                return Optional.empty();
            }
            TextChange<?, ?> m = (TextChange<?, ?>) one.get();
            if (m.getPosition() < prevEnd) {
                return Optional.empty();
            }
            prevEnd = m.getRemovalEnd();
            merged.add(one.get());
            shift += ai.delta();
        }
        // Back into the older batch's order and frame.
        var out = new ArrayList<C>(n);
        if (olderAscending) {
            int moved = 0;
            for (C c : merged) {
                TextChange<?, ?> t = (TextChange<?, ?>) c;
                out.add((C) moved(t, t.getPosition() + moved));
                moved += t.getInsertionEnd() - t.getRemovalEnd();
            }
        } else {
            out.addAll(merged.reversed());
        }
        return Optional.of(out);
    }

    /**
     * True when each change of {@code batch} lies after the one before it, false when before it, null when
     * neither (or a change is not a {@link TextChange}). A tie (a pure insertion at the same place) is neither.
     */
    private static <C> @Nullable Boolean ascending(List<C> batch) {
        if (!(batch.get(0) instanceof TextChange<?, ?> first) || !(batch.get(1) instanceof TextChange<?, ?> second)) {
            return null;
        }
        if (second.getPosition() >= first.getInsertionEnd() && second.getPosition() > first.getPosition()) {
            return true;
        }
        if (second.getRemovalEnd() <= first.getPosition() && second.getPosition() < first.getPosition()) {
            return false;
        }
        return null;
    }

    /**
     * The changes of {@code batch} in ascending caret order, each placed in the document as it was before the
     * batch, or null when they are not in that order or two overlap.
     */
    private static <C> @Nullable List<Edit> edits(List<C> batch, boolean ascending) {
        var out = new ArrayList<Edit>(batch.size());
        int moved = 0;
        for (C c : batch) {
            if (!(c instanceof TextChange<?, ?> t)) {
                return null;
            }
            int delta = t.getInsertionEnd() - t.getRemovalEnd();
            // Ascending: the earlier changes moved this one by their length changes. Descending: they lie after it.
            int from = ascending ? t.getPosition() - moved : t.getPosition();
            out.add(new Edit(from, from + t.getRemovalEnd() - t.getPosition(), delta));
            moved += delta;
        }
        if (!ascending) {
            Collections.reverse(out);
        }
        for (int i = 1; i < out.size(); i++) {
            Edit prev = out.get(i - 1);
            Edit next = out.get(i);
            // Strictly after: two insertions at one place have no order a merge could keep.
            if (next.from() < prev.to() || next.from() == prev.from()) {
                return null;
            }
        }
        return out;
    }

    private static <PS, SEG, S> RichTextChange<PS, SEG, S> movedRich(RichTextChange<PS, SEG, S> change, int position) {
        return new RichTextChange<>(position, change.getRemoved(), change.getInserted());
    }

    /** {@code change} at {@code position}: the same text removed and inserted. */
    private static TextChange<?, ?> moved(TextChange<?, ?> change, int position) {
        if (change.getPosition() == position) {
            return change;
        }
        if (change instanceof PlainTextChange plain) {
            return new PlainTextChange(position, plain.getRemoved(), plain.getInserted());
        }
        if (change instanceof RichTextChange<?, ?, ?> rich) {
            return movedRich(rich, position);
        }
        throw new IllegalArgumentException("not a plain or rich text change: " + change.getClass());
    }

    /** Delegates normal history unchanged. Rewriting happens inside push, before UndoFX invalidates its values. */
    static final class RebasableQueue<C> implements ChangeQueue<C> {
        private final BudgetedChangeQueue<C> delegate;
        private @Nullable C target;
        private Consumer<IdentityHashMap<C, C>> replaced = ignored -> {};

        RebasableQueue(int capacity) {
            delegate = new BudgetedChangeQueue<>(
                    capacity, RETAINED_CHARS, CompletionUndoFactory::retainedChars, UndoQueueBudget.APP);
        }

        /** Entries held, for tests of the bounds. */
        int size() {
            return delegate.size();
        }

        /** Characters the held entries retain, for tests of the bounds. */
        long retained() {
            return delegate.retained();
        }

        void target(@Nullable Object batch) {
            @SuppressWarnings("unchecked")
            var value = (C) batch;
            target = value;
        }

        @Override
        public boolean hasNext() {
            return delegate.hasNext();
        }

        @Override
        public boolean hasPrev() {
            return delegate.hasPrev();
        }

        @Override
        public C peekNext() {
            return delegate.peekNext();
        }

        @Override
        public C peekPrev() {
            return delegate.peekPrev();
        }

        @Override
        public C next() {
            return delegate.next();
        }

        @Override
        public C prev() {
            return delegate.prev();
        }

        @Override
        public QueuePosition getCurrentPosition() {
            return delegate.getCurrentPosition();
        }

        @Override
        public void forgetHistory() {
            target = null;
            spanEntry = null;
            spanOwned = false;
            delegate.forgetHistory();
            List<C> seed = seeded;
            seeded = null;
            if (seed != null) {
                seed.forEach(delegate::push);
                for (int i = Math.min(seedRedo, delegate.size()); i > 0; i--) {
                    delegate.prev();
                }
            }
        }

        /** What the next {@link #forgetHistory} puts in the emptied queue; then UndoFX re-reads it as after any. */
        private @Nullable List<C> seeded;

        private int seedRedo;

        @SuppressWarnings("unchecked")
        void seed(List<?> entries, int redo) {
            seeded = (List<C>) entries;
            seedRedo = redo;
        }

        List<C> changes() {
            return delegate.changes();
        }

        int position() {
            return delegate.position();
        }

        // --- spans: a run of edits kept as ONE entry (a macro replay) -----------------------------

        private boolean span;
        /** The entry holding everything the open span has changed so far; null before its first change. */
        private @Nullable C spanEntry;
        /** Whether {@link #spanEntry} is a list this queue built, which it may therefore grow in place. */
        private boolean spanOwned;
        /** Size of {@link #spanEntry} when its cost was last accounted for. */
        private int spanAccounted;

        /**
         * Until {@link #endSpan}, every change pushed is folded into a single entry instead of becoming its
         * own. One entry is the only shape that undoes as one step <em>and</em> survives the history bound:
         * a replay of a few hundred passes makes more entries than the queue holds, so grouping them from
         * the outside could only ever undo the newest few hundred.
         *
         * <p>An entry of this queue is a list of text changes applied in order, so folding is appending —
         * with a change that continues the previous one (the next typed character) merged into it, which
         * keeps a long run of typing a single change.
         */
        void beginSpan() {
            span = true;
            spanEntry = null;
            spanOwned = false;
        }

        void endSpan() {
            C entry = spanEntry;
            if (span && spanOwned && entry != null && onTop(entry)) {
                delegate.prev();
                delegate.push(entry); // the same entry again: its cost grew while it was grown in place
            }
            span = false;
            spanEntry = null;
            spanOwned = false;
        }

        boolean spanOpen() {
            return span;
        }

        private boolean onTop(@Nullable C entry) {
            return entry != null && !delegate.hasNext() && delegate.hasPrev() && delegate.peekPrev() == entry;
        }

        /** Folds {@code change} into the span's entry. UndoFX pushes one change at a time (or none). */
        @SuppressWarnings("unchecked")
        private void pushIntoSpan(C change) {
            if (spanEntry != null && delegate.hasNext() && delegate.peekNext() == spanEntry) {
                // UndoFX stepped back over the span's entry and merged the new change into it itself.
                delegate.push(change);
                spanEntry = change;
                spanOwned = false;
                return;
            }
            if (onTop(spanEntry) && spanEntry instanceof List<?> && change instanceof List<?> incoming) {
                List<Object> batch = spanOwned ? (List<Object>) spanEntry : new ArrayList<>((List<Object>) spanEntry);
                append(batch, incoming);
                // Re-pushed (which re-measures it) when first built and each time it doubles; in between it
                // grows in place, or a replay typing n characters would measure n entries n times over.
                if (!spanOwned || batch.size() >= 2 * spanAccounted) {
                    delegate.prev();
                    delegate.push((C) batch);
                    spanEntry = (C) batch;
                    spanOwned = true;
                    spanAccounted = Math.max(1, batch.size());
                }
                return;
            }
            delegate.push(change);
            spanEntry = change;
            spanOwned = false;
        }

        /** Appends {@code incoming} to {@code batch}; a single change that continues the last one merges into it. */
        @SuppressWarnings({"unchecked", "rawtypes"})
        private static void append(List<Object> batch, List<?> incoming) {
            if (incoming.size() == 1
                    && !batch.isEmpty()
                    && batch.getLast() instanceof TextChange last
                    && incoming.getFirst() instanceof TextChange next) {
                Optional<?> merged = last.mergeWith(next);
                if (merged.isPresent()) {
                    if (((TextChange) merged.get()).isIdentity()) {
                        batch.removeLast();
                    } else {
                        batch.set(batch.size() - 1, merged.get());
                    }
                    return;
                }
            }
            batch.addAll(incoming);
        }

        @Override
        @SafeVarargs
        public final void push(C... changes) {
            C accepted = target;
            target = null;
            if (span && changes.length == 1) {
                pushIntoSpan(changes[0]);
                return;
            }
            if (accepted != null && changes.length == 1 && !delegate.hasNext() && rebase(accepted, changes[0])) return;
            delegate.push(changes);
        }

        @SuppressWarnings("unchecked")
        private boolean rebase(C accepted, C imports) {
            var later = new ArrayList<C>();
            int traversed = 0;
            boolean found = false;
            try {
                while (delegate.hasPrev() && traversed < 128) {
                    C entry = delegate.prev();
                    traversed++;
                    if (entry == accepted) {
                        found = true;
                        break;
                    }
                    later.add(entry);
                }
            } finally {
                for (int i = 0; i < traversed; i++) delegate.next();
            }
            if (!found) return false;
            Collections.reverse(later);
            if (!(accepted instanceof List<?>) || !(imports instanceof List<?>)) return false;
            var plan = ImportUndoRebase.plan(
                    (List<Object>) accepted, (List<List<Object>>) (List<?>) later, (List<Object>) imports);
            if (plan == null) return false;
            for (int i = 0; i < traversed; i++) delegate.prev();
            C[] rewritten = (C[]) new Object[later.size() + 1];
            rewritten[0] = (C) plan.accepted();
            var replacements = new IdentityHashMap<C, C>();
            replacements.put(accepted, rewritten[0]);
            for (int i = 0; i < later.size(); i++) {
                rewritten[i + 1] = (C) plan.later().get(i);
                replacements.put(later.get(i), rewritten[i + 1]);
            }
            delegate.push(rewritten);
            replaced.accept(replacements);
            return true;
        }
    }
}
