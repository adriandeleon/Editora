package com.editora.editor.collab;

import java.util.function.Consumer;
import java.util.function.LongSupplier;

import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.value.ObservableBooleanValue;

import com.editora.collab.LocalUndo;
import com.editora.collab.TextOp;
import com.editora.editor.undo.RemoteEdits;
import com.editora.editor.undo.UndoMerge;
import org.fxmisc.undo.UndoManager;
import org.reactfx.value.Val;
import org.reactfx.value.Var;

/**
 * A shared document's undo history while a live-collaboration session is open: Undo and Redo take back only this
 * person's own edits, wherever other people's edits have since moved them ({@link LocalUndo} does the work).
 *
 * <p>It is the area's {@link UndoManager}, so Undo, Redo, the menus and the toolbar reach it as they reach the
 * editor's own. It does not watch the document itself: {@link BufferCollab} hands it each local edit's inverse
 * ({@link #recordInverse}) and each remote edit ({@link #rebase}). An undo is applied through {@code apply} as an
 * ordinary local edit, so it reaches the other participants like typing does.
 *
 * <p>{@link #isPerformingAction()} is true while an undo or redo is applied and while a remote edit is
 * ({@link #applyingRemote}). The editor's typing helpers (tag mirroring, auto-close, snippet fields, completion)
 * already leave a change alone while it is true — the edit was not typed here — so a remote edit cannot set them
 * off into an edit of their own, which would come back to its author as a second copy.
 *
 * <p>Edits are grouped as the editor groups them: a pause longer than {@link UndoMerge#PAUSE}, or
 * {@link #preventMerge()} (called at word and line boundaries), starts a new group.
 */
public final class CollabUndoManager implements UndoManager<TextOp>, RemoteEdits {

    private final LocalUndo history;
    private final TextOp.TextSlice document;
    private final Consumer<TextOp> apply;
    private final LongSupplier clock;
    private final Var<Boolean> undoAvailable = Var.newSimpleVar(false);
    private final Var<Boolean> redoAvailable = Var.newSimpleVar(false);
    private final Var<TextOp> nextUndo = Var.newSimpleVar(null);
    private final Var<TextOp> nextRedo = Var.newSimpleVar(null);
    private final ReadOnlyBooleanWrapper performing = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyBooleanWrapper atMark = new ReadOnlyBooleanWrapper(true);
    private boolean mergeBlocked = true;
    private boolean remote;
    private long lastRecord;
    /** Bumped by every change to the history; a position is that count. */
    private long version;

    private long marked;

    /**
     * @param document reads the document as it is now
     * @param apply applies an undo or redo to the document as a local edit
     * @param clock milliseconds, for grouping by pause
     */
    public CollabUndoManager(int capacity, TextOp.TextSlice document, Consumer<TextOp> apply, LongSupplier clock) {
        this.history = new LocalUndo(capacity);
        this.document = document;
        this.apply = apply;
        this.clock = clock;
    }

    /** Records a local edit by its inverse; joins the newest group unless a pause or a boundary came between. */
    public void recordInverse(TextOp inverse) {
        long now = clock.getAsLong();
        boolean merge = !mergeBlocked && now - lastRecord <= UndoMerge.PAUSE.toMillis();
        history.recordInverse(inverse, merge);
        mergeBlocked = false;
        lastRecord = now;
        changed();
    }

    /** Carries the history past a remote edit just applied to the document. */
    public void rebase(TextOp remote) {
        history.transform(remote);
        changed();
    }

    /** Marks a remote edit being applied: not typed here (see the class comment). */
    public void applyingRemote(boolean on) {
        remote = on;
        performing.set(on);
    }

    @Override
    public boolean isApplyingRemote() {
        return remote;
    }

    @Override
    public boolean undo() {
        return perform(true);
    }

    @Override
    public boolean redo() {
        return perform(false);
    }

    private boolean perform(boolean back) {
        if (performing.get()) {
            return false;
        }
        TextOp op = back ? history.undo(document) : history.redo(document);
        if (op == null) {
            changed();
            return false;
        }
        performing.set(true);
        try {
            apply.accept(op);
        } finally {
            performing.set(false);
        }
        mergeBlocked = true; // typing after an undo starts its own group
        changed();
        return true;
    }

    private void changed() {
        version++;
        undoAvailable.setValue(history.canUndo());
        redoAvailable.setValue(history.canRedo());
        atMark.set(version == marked);
    }

    @Override
    public Val<Boolean> undoAvailableProperty() {
        return undoAvailable;
    }

    @Override
    public boolean isUndoAvailable() {
        return history.canUndo();
    }

    @Override
    public Val<TextOp> nextUndoProperty() {
        return nextUndo; // not kept: nothing in the editor reads it
    }

    @Override
    public Val<TextOp> nextRedoProperty() {
        return nextRedo;
    }

    @Override
    public Val<Boolean> redoAvailableProperty() {
        return redoAvailable;
    }

    @Override
    public boolean isRedoAvailable() {
        return history.canRedo();
    }

    @Override
    public ObservableBooleanValue performingActionProperty() {
        return performing.getReadOnlyProperty();
    }

    @Override
    public boolean isPerformingAction() {
        return performing.get();
    }

    @Override
    public void preventMerge() {
        mergeBlocked = true;
    }

    @Override
    public void forgetHistory() {
        history.clear();
        changed();
    }

    @Override
    public UndoPosition getCurrentPosition() {
        long at = version;
        return new UndoPosition() {
            @Override
            public void mark() {
                marked = at;
                atMark.set(version == marked);
            }

            @Override
            public boolean isValid() {
                return true;
            }
        };
    }

    @Override
    public ObservableBooleanValue atMarkedPositionProperty() {
        return atMark.getReadOnlyProperty();
    }

    @Override
    public boolean isAtMarkedPosition() {
        return atMark.get();
    }

    @Override
    public void close() {
        // Nothing to release: it subscribes to nothing.
    }
}
