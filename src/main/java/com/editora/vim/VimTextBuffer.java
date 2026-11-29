package com.editora.vim;

import java.util.Arrays;

/** A {@link VimBuffer} over a string: the engine's tests use it, and so does anything that edits text off-screen. */
public final class VimTextBuffer implements VimBuffer {

    private final StringBuilder text;
    /** A replacement as an editor's change event tells it: where, on which line and column, what went, what came. */
    public record Edit(int position, int line, int col, String removed, String inserted) {}

    private java.util.function.@org.jspecify.annotations.Nullable Consumer<Edit> onEdit;

    /** Hears each edit (the engine's tests: marks follow edits as they do in the editor). */
    public void onEdit(java.util.function.Consumer<Edit> listener) {
        this.onEdit = listener;
    }

    private int[] starts = new int[0];
    private int lines;

    public VimTextBuffer(String text) {
        this.text = new StringBuilder(text);
        index();
    }

    private void index() {
        int count = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                count++;
            }
        }
        if (starts.length < count) {
            starts = new int[count];
        }
        starts[0] = 0;
        int n = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                starts[n++] = i + 1;
            }
        }
        lines = count;
    }

    @Override
    public int length() {
        return text.length();
    }

    @Override
    public int lineCount() {
        return lines;
    }

    @Override
    public String line(int line) {
        int start = starts[line];
        int end = line + 1 < lines ? starts[line + 1] - 1 : text.length();
        return text.substring(start, end);
    }

    @Override
    public int lineStart(int line) {
        return starts[line];
    }

    @Override
    public int lineOf(int offset) {
        int i = Arrays.binarySearch(starts, 0, lines, offset);
        return i >= 0 ? i : -i - 2;
    }

    @Override
    public String text(int start, int end) {
        return text.substring(start, end);
    }

    @Override
    public void replace(int start, int end, String replacement) {
        var listener = onEdit;
        Edit edit = null;
        if (listener != null) {
            int line = lineOf(start);
            edit = new Edit(start, line, start - starts[line], text.substring(start, end), replacement);
        }
        text.replace(start, end, replacement);
        index();
        if (listener != null) {
            listener.accept(edit);
        }
    }

    @Override
    public String toString() {
        return text.toString();
    }
}
