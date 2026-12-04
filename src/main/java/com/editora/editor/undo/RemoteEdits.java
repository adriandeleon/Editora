package com.editora.editor.undo;

import org.fxmisc.richtext.CodeArea;

/**
 * An undo manager that can say a change being applied came from someone else in a live-collaboration session
 * ({@code editor.collab.CollabUndoManager}). Such a change also reports {@code isPerformingAction()}, so whatever
 * stands aside for an undo stands aside for it; this is for the few that should tell the two apart — an open
 * completion list survives a remote edit on a later line, never an undo.
 */
public interface RemoteEdits {

    /** Whether a change made by someone else is being applied right now. */
    boolean isApplyingRemote();

    /** Whether {@code area}'s document is taking a remote edit right now. */
    static boolean applying(CodeArea area) {
        return area.getUndoManager() instanceof RemoteEdits r && r.isApplyingRemote();
    }

    /**
     * Whether a change at {@code position} lies wholly below the line ending at {@code caretLineEnd} (the offset of
     * that line's end): nothing on the caret's line or above it moved, so offsets and line/column positions up to
     * the caret still hold. A change at the line's end itself would join or extend the line, so it does not count.
     */
    static boolean belowCaretLine(int caretLineEnd, int position) {
        return position > caretLineEnd;
    }
}
