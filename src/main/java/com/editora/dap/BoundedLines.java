package com.editora.dap;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.Nullable;

/**
 * Reads lines as {@link java.io.BufferedReader#readLine} does ({@code \n}, {@code \r} or {@code \r\n} ends one), but
 * never holds more than {@link #maxChars} of a line: the rest of a longer one is read and dropped, and the line ends
 * with {@link #CUT}. An adapter that writes megabytes without a line break (a minified bundle, a binary dump) used to be
 * built into one string before anything cut it (LSP/DAP review 2026-12-06, D12). Not thread-safe: one reader thread.
 */
final class BoundedLines implements Closeable {

    /** What a cut line ends with. */
    static final String CUT = "…";

    /** The longest line kept by default: as much as one adapter output event ({@link DapOutputPump#MAX_EVENT_CHARS}). */
    static final int DEFAULT_MAX_CHARS = DapOutputPump.MAX_EVENT_CHARS;

    private final Reader in;
    private final int maxChars;
    private final char[] buffer = new char[8192];
    private int position;
    private int limit;

    /** A {@code \r} ended the last line: a {@code \n} right after it belongs to it. */
    private boolean skipLf;

    BoundedLines(Reader in, int maxChars) {
        if (maxChars < 1) {
            throw new IllegalArgumentException("maxChars " + maxChars);
        }
        this.in = in;
        this.maxChars = maxChars;
    }

    /** {@code in} read as UTF-8, lines kept to {@link #DEFAULT_MAX_CHARS}. */
    static BoundedLines utf8(InputStream in) {
        return utf8(in, DEFAULT_MAX_CHARS);
    }

    /** {@code in} read as UTF-8, lines kept to {@code maxChars}. */
    static BoundedLines utf8(InputStream in, int maxChars) {
        return new BoundedLines(new InputStreamReader(in, StandardCharsets.UTF_8), maxChars);
    }

    /** The next line without its end, cut to {@link #maxChars} plus {@link #CUT}; null at the end of the stream. */
    @Nullable
    String readLine() throws IOException {
        @Nullable StringBuilder line = null;
        boolean cut = false;
        while (true) {
            if (position >= limit) {
                limit = in.read(buffer, 0, buffer.length);
                position = 0;
                if (limit <= 0) {
                    limit = 0;
                    return line == null ? null : finish(line, cut);
                }
            }
            char c = buffer[position++];
            if (skipLf) {
                skipLf = false;
                if (c == '\n') {
                    continue;
                }
            }
            if (line == null) {
                line = new StringBuilder();
            }
            if (c == '\n') {
                return finish(line, cut);
            }
            if (c == '\r') {
                skipLf = true;
                return finish(line, cut);
            }
            if (line.length() < maxChars) {
                line.append(c);
            } else {
                cut = true;
            }
        }
    }

    private static String finish(StringBuilder line, boolean cut) {
        if (!cut) {
            return line.toString();
        }
        int end = line.length();
        if (end > 0 && Character.isHighSurrogate(line.charAt(end - 1))) {
            end--; // half a character is not kept
        }
        return line.substring(0, end) + CUT;
    }

    @Override
    public void close() throws IOException {
        in.close();
    }
}
