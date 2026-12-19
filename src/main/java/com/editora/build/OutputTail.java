package com.editora.build;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The end of a run's output, bounded by lines and characters: where a failed build says why. Each line costs a store
 * and no more, a long one is cut. Thread-safe.
 */
public final class OutputTail {

    /** Most lines and characters kept. */
    static final int MAX_LINES = 120;

    static final int MAX_CHARS = 8_000;

    /** Most characters kept of one line. */
    static final int MAX_LINE = 500;

    private final Deque<String> lines = new ArrayDeque<>();
    private int chars;

    /** Takes the output's next line. */
    public synchronized void add(String line) {
        String l = line.length() > MAX_LINE ? line.substring(0, MAX_LINE) + "…" : line;
        lines.addLast(l);
        chars += l.length() + 1;
        while (lines.size() > MAX_LINES || chars > MAX_CHARS) {
            chars -= lines.removeFirst().length() + 1;
        }
    }

    /** What is kept, its lines joined; empty for none. */
    public synchronized String text() {
        return String.join("\n", lines);
    }
}
