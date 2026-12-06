package com.editora.process;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;

/**
 * The last lines a child process said — a language server's or a debug adapter's stderr and the messages it sent —
 * kept so the user can read them ("LSP: Show Server Log…"). Bounded by line count and line length; each line is
 * stamped with the time and where it came from. Thread-safe.
 */
public final class LineRing {

    /** Lines kept at most; older ones go first. */
    public static final int MAX_LINES = 3_000;

    /** Characters kept of one line. */
    public static final int MAX_LINE_CHARS = 1_000;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private final ArrayDeque<String> lines = new ArrayDeque<>();
    private final int maxLines;
    private long dropped;

    public LineRing() {
        this(MAX_LINES);
    }

    public LineRing(int maxLines) {
        this.maxLines = Math.max(1, maxLines);
    }

    /** Adds {@code text} (one line or several), from {@code source} ("stderr", "log", "error"…). */
    public void add(String source, String text) {
        if (text == null) {
            return;
        }
        String stamp = LocalTime.now().format(TIME) + " [" + source + "] ";
        String body = text.endsWith("\r\n")
                ? text.substring(0, text.length() - 2)
                : text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
        synchronized (lines) {
            for (String line : body.split("\\R", -1)) {
                String kept = line.length() > MAX_LINE_CHARS ? line.substring(0, MAX_LINE_CHARS) + "…" : line;
                lines.addLast(stamp + kept);
                while (lines.size() > maxLines) {
                    lines.removeFirst();
                    dropped++;
                }
            }
        }
    }

    /** Everything kept, oldest first, one line each; a first line says how many were dropped, if any. */
    public String text() {
        synchronized (lines) {
            StringBuilder out = new StringBuilder();
            if (dropped > 0) {
                out.append("… ").append(dropped).append(" earlier lines not kept\n");
            }
            for (String line : lines) {
                out.append(line).append('\n');
            }
            return out.toString();
        }
    }

    /** Whether nothing was kept yet. */
    public boolean isEmpty() {
        synchronized (lines) {
            return lines.isEmpty() && dropped == 0;
        }
    }
}
