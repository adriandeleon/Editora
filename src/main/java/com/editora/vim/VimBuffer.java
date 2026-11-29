package com.editora.vim;

/**
 * The document as the engine reads and edits it: lines separated by {@code \n}, addressed by absolute offsets. The
 * engine reads a line at a time, so an implementation over a large document never builds the whole text for a
 * motion. Offsets and line numbers are zero-based.
 */
public interface VimBuffer {

    /** Number of characters, counting each line separator as one. */
    int length();

    /** Number of lines; an empty document has one. */
    int lineCount();

    /** The text of line {@code line}, without its separator. */
    String line(int line);

    /** The offset of the first character of {@code line}. */
    int lineStart(int line);

    /** The line holding {@code offset}; {@link #length()} is on the last line. */
    int lineOf(int offset);

    /** The text in {@code [start, end)}. */
    String text(int start, int end);

    /** Replaces {@code [start, end)} with {@code text}. */
    void replace(int start, int end, String text);

    /** The offset of the end of {@code line} (where its separator is, or the document's end). */
    default int lineEnd(int line) {
        return lineStart(line) + line(line).length();
    }

    /** The character at {@code offset}, with {@code '\n'} at a line's end and at the document's end. */
    default char charAt(int offset) {
        int line = lineOf(offset);
        String text = line(line);
        int col = offset - lineStart(line);
        return col < text.length() ? text.charAt(col) : '\n';
    }
}
