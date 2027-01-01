package com.editora.editor.undo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.Consumer;

import javafx.beans.value.ObservableBooleanValue;

import com.editora.recovery.UndoSteps;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.PlainTextChange;
import org.fxmisc.undo.UndoManager;
import org.jspecify.annotations.Nullable;
import org.reactfx.Subscription;
import org.reactfx.value.Val;

/** Groups a completion and safely rebased imports without folding intervening typing into undo. */
public final class CompletionUndoManager<C> implements UndoManager<C> {
    private static final int MAX_GROUPS = 32;
    private static final int MAX_STEPS = 32;
    private final UndoManager<C> delegate;
    private final CompletionUndoFactory.RebasableQueue<?> queue;
    private final ArrayDeque<Group<C>> groups = new ArrayDeque<>();
    /** Follow-up edits joined onto a user edit (see {@link #joinLast}); kept apart so they never evict a completion. */
    private final ArrayDeque<Group<C>> joins = new ArrayDeque<>();

    private @Nullable Group<C> recording;
    private @Nullable Subscription capture;
    private boolean closed;

    /**
     * Makes every edit applied until the returned action runs one undo step (and one redo step) — see
     * {@link CompletionUndoFactory.RebasableQueue#beginSpan}. Edits may span several event-loop turns. A call
     * made while a span is open joins that span.
     */
    private Runnable beginSpan() {
        if (closed || queue.spanOpen() || delegate.isPerformingAction()) return () -> {};
        delegate.preventMerge(); // the span's first edit must not merge into the entry before it
        queue.beginSpan();
        return () -> {
            queue.endSpan();
            delegate.preventMerge(); // nor the next edit into the span
        };
    }

    public static Runnable beginSpan(CodeArea first, @Nullable CodeArea second) {
        var ends = new ArrayList<Runnable>();
        for (CodeArea area : views(first, second)) {
            if (area.getUndoManager() instanceof CompletionUndoManager<?> manager) ends.add(manager.beginSpan());
        }
        return () -> ends.forEach(Runnable::run);
    }

    private static final class Group<C> {
        final List<C> changes = new ArrayList<>();
        boolean valid = true;
    }

    CompletionUndoManager(UndoManager<C> delegate, CompletionUndoFactory.RebasableQueue<?> queue) {
        this.delegate = delegate;
        this.queue = queue;
    }

    /**
     * The undo and redo steps of {@code area}'s document as plain data, or null when its history is not one of plain
     * text edits (undo is off, a live-collaboration session). What undoes together is one step. Copies the changes'
     * references only: cheap enough for the FX thread at a save.
     */
    public static @Nullable UndoSteps stepsOf(CodeArea area) {
        return area.getUndoManager() instanceof CompletionUndoManager<?> manager ? manager.steps() : null;
    }

    private @Nullable UndoSteps steps() {
        var groupOf = new IdentityHashMap<Object, Group<C>>();
        for (var group : newestFirst()) {
            if (group.valid) group.changes.forEach(change -> groupOf.putIfAbsent(change, group));
        }
        List<?> entries = queue.changes();
        int position = queue.position();
        var steps = new ArrayList<List<UndoSteps.Change>>();
        int undoCount = 0;
        Group<C> last = null;
        for (int i = 0; i < entries.size(); i++) {
            if (!(entries.get(i) instanceof List<?> batch)) return null;
            var step = new ArrayList<UndoSteps.Change>(batch.size());
            for (Object change : batch) {
                if (!(change instanceof PlainTextChange plain)) return null;
                step.add(new UndoSteps.Change(plain.getPosition(), plain.getRemoved(), plain.getInserted()));
            }
            Group<C> group = groupOf.get(entries.get(i));
            if (group != null && group == last && i != position) {
                steps.getLast().addAll(step); // changes of a step are applied in order, so joining is appending
            } else {
                steps.add(step);
            }
            last = group;
            if (i < position) undoCount = steps.size();
        }
        return new UndoSteps(List.copyOf(steps), undoCount);
    }

    /** Replaces the history of {@code area}'s document with {@code steps}, which belong to exactly its text. */
    public static void restore(CodeArea area, UndoSteps steps) {
        if (!(area.getUndoManager() instanceof CompletionUndoManager<?> manager)) return;
        var entries = new ArrayList<List<PlainTextChange>>();
        for (List<UndoSteps.Change> step : steps.steps()) {
            var batch = new ArrayList<PlainTextChange>(step.size());
            for (UndoSteps.Change c : step) batch.add(new PlainTextChange(c.position(), c.removed(), c.inserted()));
            entries.add(batch);
        }
        manager.queue.seed(entries, steps.steps().size() - steps.undoCount());
        manager.forgetHistory();
        manager.preventMerge(); // the first edit is a step of its own
    }

    /** Undo and redo entries the queue holds (tests of its bounds). */
    public int historyEntries() {
        return queue.size();
    }

    /** Removed plus inserted characters those entries retain (tests of its bounds). */
    public long historyChars() {
        return queue.retained();
    }

    @SuppressWarnings("unchecked")
    void replaceEntries(IdentityHashMap<?, ?> replacements) {
        for (var all : List.of(groups, joins)) {
            for (var group : all) {
                for (int i = 0; i < group.changes.size(); i++) {
                    Object replacement = replacements.get(group.changes.get(i));
                    if (replacement != null) group.changes.set(i, (C) replacement);
                }
            }
        }
    }

    /** Every group, newest first, the joined ones ahead of the completions. */
    private List<Group<C>> newestFirst() {
        var out = new ArrayList<Group<C>>(joins.size() + groups.size());
        joins.descendingIterator().forEachRemaining(out::add);
        groups.descendingIterator().forEachRemaining(out::add);
        return out;
    }

    private Runnable beginJoined() {
        C last = delegate.getNextUndo();
        if (closed || recording != null || last == null || delegate.isPerformingAction()) return () -> {};
        Group<C> group = null;
        for (var candidate : newestFirst()) {
            if (candidate.valid && !candidate.changes.isEmpty() && candidate.changes.getLast() == last) {
                group = candidate; // already the tail of a step: extend that one
                break;
            }
        }
        if (group == null) {
            group = new Group<>();
            group.changes.add(last);
            if (joins.size() == MAX_GROUPS) joins.removeFirst();
            joins.addLast(group);
        }
        begin(group);
        return this::end;
    }

    /**
     * Makes the edits applied until the returned action runs part of the undo step of the change recorded
     * last — for an edit that follows from the user's own and cannot merge with it because it is elsewhere
     * in the document (a snippet field's mirrors). A no-op inside a completion, which is grouped already.
     */
    public static Runnable joinLast(CodeArea area) {
        return area.getUndoManager() instanceof CompletionUndoManager<?> manager ? manager.beginJoined() : () -> {};
    }

    private void begin(Group<C> group) {
        delegate.preventMerge();
        recording = group;
        // Invalidations, compared by identity: a change listener compares the entries with equals, so a second edit
        // equal to the one before it (the same text typed at the same place) went unrecorded, and the group no
        // longer matched the history it was undone against.
        capture = delegate.nextUndoProperty().observeInvalidations(old -> {
            C change = delegate.getNextUndo();
            if (change != null && change != old && !delegate.isPerformingAction()) {
                if (group.changes.size() >= MAX_STEPS) group.valid = false;
                else group.changes.add(change);
                delegate.preventMerge();
            }
        });
    }

    private void end() {
        if (capture != null) capture.unsubscribe();
        capture = null;
        recording = null;
        delegate.preventMerge();
    }

    private Runnable beginCompletion() {
        if (closed || recording != null) return () -> {};
        var group = new Group<C>();
        if (groups.size() == MAX_GROUPS) groups.removeFirst();
        groups.addLast(group);
        begin(group);
        return this::end;
    }

    private Consumer<Runnable> captureAppend() {
        Group<C> group = recording != null ? recording : groups.peekLast();
        return action -> {
            boolean append = !closed
                    && recording == null
                    && group != null
                    && group.valid
                    && !group.changes.isEmpty()
                    && delegate.getNextUndo() == group.changes.getLast();
            boolean rebase =
                    !closed && recording == null && !append && group != null && group.valid && !group.changes.isEmpty();
            if (append) begin(group);
            else if (rebase) {
                delegate.preventMerge();
                queue.target(group.changes.getLast());
            }
            try {
                action.run();
            } finally {
                if (append) end();
                if (rebase) {
                    queue.target(null);
                    delegate.preventMerge();
                }
            }
        };
    }

    /** Runs {@code action} with its edits grouped, for undo and redo, with the edit now on top of the history. */
    private void joinLast(Runnable action) {
        C last = delegate.getNextUndo();
        if (closed || recording != null || last == null || delegate.isPerformingAction()) {
            action.run();
            return;
        }
        var group = new Group<C>();
        group.changes.add(last);
        if (groups.size() == MAX_GROUPS) groups.removeFirst();
        groups.addLast(group);
        begin(group);
        try {
            action.run();
        } finally {
            end();
        }
    }

    /**
     * Runs {@code action} so that whatever it edits is undone and redone together with the edit that was
     * just committed — a follow-up that belongs to the user's keystroke (the paired-tag rename) must not
     * be a separate undo step, or one undo leaves the document in a state the user never made.
     */
    public static void joinLastEdit(@Nullable CodeArea first, @Nullable CodeArea second, Runnable action) {
        Runnable run = action;
        for (CodeArea area : views(first, second)) {
            if (area.getUndoManager() instanceof CompletionUndoManager<?> manager) {
                Runnable inner = run;
                run = () -> manager.joinLast(inner);
            }
        }
        run.run();
    }

    /** The views whose managers to drive: a split's second view shares the first one's, which counts once. */
    private static List<CodeArea> views(@Nullable CodeArea first, @Nullable CodeArea second) {
        if (first == null) {
            return second == null ? List.of() : List.of(second);
        }
        return second == null || second.getUndoManager() == first.getUndoManager()
                ? List.of(first)
                : List.of(first, second);
    }

    public static Runnable begin(CodeArea first, @Nullable CodeArea second) {
        var ends = new ArrayList<Runnable>();
        for (CodeArea area : views(first, second)) {
            if (area.getUndoManager() instanceof CompletionUndoManager<?> manager) ends.add(manager.beginCompletion());
        }
        return () -> ends.forEach(Runnable::run);
    }

    public static Consumer<Runnable> captureAdditionalEdits(CodeArea first, @Nullable CodeArea second) {
        Consumer<Runnable> apply = Runnable::run;
        for (CodeArea area : views(first, second)) {
            if (area.getUndoManager() instanceof CompletionUndoManager<?> manager) {
                Consumer<Runnable> previous = apply;
                Consumer<Runnable> append = manager.captureAppend();
                apply = action -> append.accept(() -> previous.accept(action));
            }
        }
        return apply;
    }

    @Override
    public boolean undo() {
        return perform(false);
    }

    @Override
    public boolean redo() {
        return perform(true);
    }

    private boolean perform(boolean redo) {
        C next = redo ? delegate.getNextRedo() : delegate.getNextUndo();
        if (next == null) return false;
        for (var group : newestFirst()) {
            if (!group.valid || group.changes.isEmpty()) continue;
            int first = redo ? 0 : group.changes.size() - 1;
            if (group.changes.get(first) != next) continue;
            int performed = 0;
            boolean whole = true;
            for (int i = first; i >= 0 && i < group.changes.size(); i += redo ? 1 : -1) {
                // Identity checks keep a trimmed/branched history from crossing an unrelated edit.
                if ((redo ? delegate.getNextRedo() : delegate.getNextUndo()) != group.changes.get(i)
                        || !(redo ? delegate.redo() : delegate.undo())) {
                    whole = false;
                    break;
                }
                performed++;
            }
            if (!whole && performed > 0) {
                // The group's oldest steps were trimmed from the history: half of it undone is a state the
                // document never had. Put back what was done; the history ends here.
                for (int k = 0; k < performed; k++) {
                    if (!(redo ? delegate.undo() : delegate.redo())) break;
                }
                return false;
            }
            return performed > 0;
        }
        return redo ? delegate.redo() : delegate.undo();
    }

    @Override
    public Val<Boolean> undoAvailableProperty() {
        return delegate.undoAvailableProperty();
    }

    @Override
    public boolean isUndoAvailable() {
        return delegate.isUndoAvailable();
    }

    @Override
    public Val<C> nextUndoProperty() {
        return delegate.nextUndoProperty();
    }

    @Override
    public Val<C> nextRedoProperty() {
        return delegate.nextRedoProperty();
    }

    @Override
    public Val<Boolean> redoAvailableProperty() {
        return delegate.redoAvailableProperty();
    }

    @Override
    public boolean isRedoAvailable() {
        return delegate.isRedoAvailable();
    }

    @Override
    public ObservableBooleanValue performingActionProperty() {
        return delegate.performingActionProperty();
    }

    @Override
    public boolean isPerformingAction() {
        return delegate.isPerformingAction();
    }

    @Override
    public void preventMerge() {
        delegate.preventMerge();
    }

    @Override
    public void forgetHistory() {
        groups.clear();
        joins.clear();
        delegate.forgetHistory();
    }

    @Override
    public UndoPosition getCurrentPosition() {
        return delegate.getCurrentPosition();
    }

    @Override
    public ObservableBooleanValue atMarkedPositionProperty() {
        return delegate.atMarkedPositionProperty();
    }

    @Override
    public boolean isAtMarkedPosition() {
        return delegate.isAtMarkedPosition();
    }

    @Override
    public void close() {
        if (closed) return; // shared by a split's two views, each of which closes it
        closed = true;
        end();
        queue.endSpan();
        groups.clear();
        joins.clear();
        delegate.close();
    }
}
