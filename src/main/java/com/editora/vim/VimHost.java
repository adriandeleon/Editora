package com.editora.vim;

import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * The editor as the engine drives it. Offsets are absolute and zero-based. The engine owns the mode, the half-typed
 * command, registers, marks and the last search; the host owns the text, the caret, undo, scrolling and every
 * Editora command.
 */
public interface VimHost {

    /** Where {@link #scrollTo} puts a line. */
    enum Scroll {
        TOP,
        CENTER,
        BOTTOM
    }

    VimBuffer buffer();

    /** The (primary) caret. */
    int caret();

    /** Moves the caret to {@code offset} and clears any selection and extra carets. */
    void setCaret(int offset);

    /**
     * Shows a visual selection: characters {@code [start, end)}, with the caret at {@code caret} (which is either end,
     * or one before {@code end} when the selection runs forward).
     */
    void setSelection(int start, int end, int caret);

    /** Shows a visual block: one {@code [start, end)} range per line, top line first; the caret is on {@code caret}. */
    void setBlockSelection(List<int[]> ranges, int caret);

    /** Places one caret at each offset, the first one primary, for typing on several lines at once. */
    void setCarets(int[] offsets);

    /** Whether the document may be edited now (not read-only, View mode, loading, a locked encrypted file…). */
    boolean editable();

    /** Runs an Editora command by id; false when there is no such command. */
    boolean run(String commandId);

    /** Opens an undo span: every edit until the returned runnable is called is one undo step. */
    Runnable beginChange();

    String clipboard();

    void setClipboard(String text);

    int firstVisibleLine();

    int lastVisibleLine();

    void scrollTo(int line, Scroll where);

    /** Scrolls the view by {@code lines} (positive is down) without moving the caret, unless it would leave the view. */
    void scrollBy(int lines);

    int tabWidth();

    /** One level of indentation: a tab, or so many spaces. */
    String indentUnit();

    /** Opens a new line below (or above) the caret's line, indented as the language indents it, caret on it. */
    void openLine(boolean below);

    /**
     * Tells the user something: {@code key} is a message key under {@code vim.} (for example {@code "error.noPattern"}),
     * with {@code {0}}-style arguments.
     */
    void message(String key, boolean error, Object... args);

    /** Highlights every match of {@code pattern}, or clears the highlight when null. */
    void highlight(@Nullable Pattern pattern);

    /** Remembers {@code offset} as a place the user jumped from, for {@code Ctrl-O} and the back command. */
    void recordJump(int offset);

    /** The engine's mode, pending keys or command line changed; the host refreshes what shows them. */
    void stateChanged();

    /**
     * Sets one of the editor's own options that {@code :set} reaches ({@code number}, {@code wrap}); false when the
     * host has no such option.
     */
    default boolean setOption(String name, boolean value) {
        return false;
    }

    /** The value of an editor option {@link #setOption} knows, or null. */
    default @Nullable Boolean option(String name) {
        return null;
    }

    /**
     * A {@code Ctrl-W} window command: {@code s} / {@code v} split, {@code w W p h j k l} move to the other view,
     * {@code q c} close, {@code o} keep only this one, {@code n} a new file in a split. False when the host has none.
     */
    default boolean window(String key) {
        return false;
    }

    /**
     * Shows {@code rows} ({@code label, detail}) under {@code titleKey} (a message key under {@code vim.}) to pick one
     * from; {@code chosen} hears the index picked. Hosts without a picker show nothing.
     */
    default void pick(String titleKey, List<String[]> rows, java.util.function.IntConsumer chosen) {}

    /** Runs {@code action} on this thread after {@code millis} (a mapping's {@code timeoutlen}); hosts without a clock ignore it. */
    default void later(int millis, Runnable action) {}

    /** The text of a file ({@code :source}), or null when it cannot be read. */
    default @Nullable String readFile(String path) {
        return null;
    }

    /** Opens a file ({@code :e path}); false when it cannot. */
    default boolean open(String path) {
        return false;
    }

    /**
     * The offset {@code rows} screen rows below (negative: above) {@code offset} when lines wrap, keeping the
     * column on screen; -1 when the host does not wrap lines (then {@code gj} is {@code j}).
     */
    default @Nullable String fileName() {
        return null; // {@code expand('%')}: the document's path, or null when it has none
    }

    default int displayRowMove(int offset, int rows) {
        return -1;
    }
}
