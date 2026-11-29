package com.editora.plugin;

import java.nio.file.Path;

import org.jspecify.annotations.Nullable;

/**
 * A narrow facade over one editor buffer handed to plugins — the one active when it was obtained
 * ({@link PluginContext#activeEditor()}) or the one a right-click menu was opened on — so a plugin can
 * read/modify that file without touching the app's internals ({@code MainController}/{@code EditorBuffer}
 * stay private). All methods are no-ops / empty when there is no editable buffer (e.g. the Welcome tab) or
 * once the buffer was closed. Reads must happen on the JavaFX thread (they throw {@link IllegalStateException}
 * elsewhere); writes from another thread are handed to it.
 */
public interface ActiveEditor {

    /**
     * The active file's path, or {@code null} when there is no file-backed buffer (untitled/none). A file opened
     * over SSH has a path of a remote file system: {@code path.toFile()} throws there, and a process cannot run
     * in its folder. Check {@code path.getFileSystem() == FileSystems.getDefault()} before treating it as local.
     */
    @Nullable
    Path filePath();

    /** The active buffer's full text, or {@code ""} when there is none. */
    String text();

    /** The active buffer's selected text, or {@code ""} when nothing is selected. */
    String selectedText();

    /** The caret's 1-based line number in the whole file (also when narrowed), or {@code -1} when there is no buffer. */
    int caretLine();

    /** Replaces the current selection (or inserts at the caret when empty) with {@code replacement}. */
    void replaceSelection(String replacement);

    /** Inserts {@code text} at the caret. */
    void insertAtCaret(String text);

    /**
     * Replaces the <em>entire</em> buffer content (undoable; marks the buffer dirty) — for whole-file
     * transforms like formatting. A no-op when there is no editable buffer.
     *
     * <p>Called on the FX thread for a file of up to about half a million characters, it is applied before it
     * returns, so {@link #text()} and a following edit see it. For a bigger (or narrowed) file the change is
     * worked out on another thread and applied a moment later; if the user edits the file in between, their edit
     * wins, this replacement is dropped and the user is told. From another thread it is handed to the FX thread.
     */
    void setText(String text);

    /** Opens {@code path} in a tab (a no-op for a directory / unreadable file). */
    void openPath(Path path);

    /**
     * Whether the active buffer is an encrypted file's decrypted text (Editora saves it encrypted again). A plugin
     * that sends text anywhere — a web service, a log, a file of its own — should leave such a buffer alone.
     */
    default boolean isEncrypted() {
        return false;
    }
}
