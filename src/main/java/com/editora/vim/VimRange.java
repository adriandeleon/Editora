package com.editora.vim;

/**
 * What an operator acts on. {@link Kind#CHAR}: the characters {@code [start, end)}. {@link Kind#LINE}: whole lines
 * {@code firstLine} to {@code lastLine}. {@link Kind#BLOCK}: on each of those lines, the screen columns
 * {@code [startCol, endCol)}, or to the line's end when {@code toEol} ({@code $} in visual block).
 */
record VimRange(Kind kind, int start, int end, int firstLine, int lastLine, int startCol, int endCol, boolean toEol) {

    enum Kind {
        CHAR,
        LINE,
        BLOCK
    }

    static VimRange chars(int start, int end) {
        return new VimRange(Kind.CHAR, Math.min(start, end), Math.max(start, end), -1, -1, 0, 0, false);
    }

    static VimRange lines(int first, int last) {
        return new VimRange(Kind.LINE, -1, -1, Math.min(first, last), Math.max(first, last), 0, 0, false);
    }

    static VimRange block(int first, int last, int startCol, int endCol, boolean toEol) {
        return new VimRange(Kind.BLOCK, -1, -1, Math.min(first, last), Math.max(first, last), startCol, endCol, toEol);
    }

    boolean linewise() {
        return kind == Kind.LINE;
    }
}
