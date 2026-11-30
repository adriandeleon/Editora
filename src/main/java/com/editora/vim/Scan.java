package com.editora.vim;

/**
 * A position that walks the document a character at a time, as Vim's {@code inc()} / {@code dec()} do: the end of a
 * line (its separator, or the document's end) is a position of its own, read as {@code '\n'}. Holds the current
 * line's text, so a walk reads each line once.
 */
final class Scan {

    private final VimBuffer buffer;
    int line;
    String text;
    int col;

    Scan(VimBuffer buffer, int offset) {
        this.buffer = buffer;
        this.line = buffer.lineOf(offset);
        this.text = buffer.line(line);
        this.col = Math.min(offset - buffer.lineStart(line), text.length());
    }

    Scan(VimBuffer buffer, int line, int col) {
        this.buffer = buffer;
        this.line = line;
        this.text = buffer.line(line);
        this.col = Math.min(col, text.length());
    }

    int offset() {
        return buffer.lineStart(line) + col;
    }

    /** The character here; {@code '\n'} at the end of a line. */
    char ch() {
        return col < text.length() ? text.charAt(col) : '\n';
    }

    boolean atLineEnd() {
        return col >= text.length();
    }

    boolean emptyLine() {
        return text.isEmpty();
    }

    /** Moves one forward: 0 onto a character, 2 onto the end of the line, 1 onto the next line, -1 at the end. */
    int inc() {
        if (col < text.length()) {
            col++;
            return col < text.length() ? 0 : 2;
        }
        if (line + 1 < buffer.lineCount()) {
            line++;
            text = buffer.line(line);
            col = 0;
            return 1;
        }
        return -1;
    }

    /** Moves one back: 0 within the line, 1 onto the end of the previous line, -1 at the start. */
    int dec() {
        if (col > 0) {
            col--;
            return 0;
        }
        if (line > 0) {
            line--;
            text = buffer.line(line);
            col = text.length();
            return 1;
        }
        return -1;
    }

    /** Vim's character class here: 0 blank (and line ends), 1 punctuation, 2 word characters; WORDs are 0 or 1. */
    int cls(boolean big) {
        return cls(ch(), big);
    }

    static int cls(char c, boolean big) {
        if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
            return 0;
        }
        if (big) {
            return 1;
        }
        return wordChar(c) ? 2 : 1;
    }

    /** The column {@code count} characters (code points, an emoji whole) after {@code col}; at most the length. */
    static int forward(String text, int col, int count) {
        int c = Math.min(col, text.length());
        for (int i = 0; i < count && c < text.length(); i++) {
            c += Character.charCount(text.codePointAt(c));
        }
        return c;
    }

    /** The column {@code count} characters (code points) before {@code col}; at least 0. */
    static int back(String text, int col, int count) {
        int c = Math.min(col, text.length());
        for (int i = 0; i < count && c > 0; i++) {
            c--;
            if (c > 0 && Character.isLowSurrogate(text.charAt(c)) && Character.isHighSurrogate(text.charAt(c - 1))) {
                c--;
            }
        }
        return c;
    }

    /** Vim's default {@code iskeyword}: letters, digits and underscore, in any script. */
    static boolean wordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
