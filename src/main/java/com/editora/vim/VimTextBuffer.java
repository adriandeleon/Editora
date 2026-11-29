package com.editora.vim;

import java.util.Arrays;

/** A {@link VimBuffer} over a string: the engine's tests use it, and so does anything that edits text off-screen. */
public final class VimTextBuffer implements VimBuffer {

    private final StringBuilder text;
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
        text.replace(start, end, replacement);
        index();
    }

    @Override
    public String toString() {
        return text.toString();
    }
}
