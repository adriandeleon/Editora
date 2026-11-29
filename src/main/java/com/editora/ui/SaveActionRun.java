package com.editora.ui;

import com.editora.editor.EditorBuffer;

/**
 * One round of the actions on save (clean-up, organize imports, ESLint's fixes, format), told apart from anything
 * else that edits the buffer while the round waits for its servers and tools. Each action drops its own result when
 * the text changed under it, but the round then saw "content differs from what was saved" and folded the user's
 * own undo steps into one and saved their half-typed text unasked. This counts the document version instead: an
 * action that applied its edits moves the expected version on; any other change marks the round as touched, and
 * a touched round neither folds the history nor saves. FX thread.
 */
final class SaveActionRun {
    private final EditorBuffer buffer;
    private long expected;
    private boolean touched;

    SaveActionRun(EditorBuffer buffer) {
        this.buffer = buffer;
        this.expected = buffer.docVersion();
    }

    /**
     * Marks the end of one action. {@code applied}: it changed the text itself, which it does only when nothing
     * changed under it since it asked (its own stale check), so whatever moved the version since the last step is
     * its edit. Otherwise any change since the last step was someone else's.
     */
    void stepDone(boolean applied) {
        long now = buffer.docVersion();
        if (!applied && now != expected) {
            touched = true;
        }
        expected = now;
    }

    /** True when only the actions edited the buffer since the round began. */
    boolean onlyActionsEdited() {
        return !touched && buffer.docVersion() == expected;
    }
}
