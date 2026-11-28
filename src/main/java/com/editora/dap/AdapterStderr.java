package com.editora.dap;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * The last lines a stdio debug adapter wrote to its standard error. The stream has to be drained (an undrained
 * pipe blocks the adapter), and what it says is the only explanation there is when the adapter fails to start
 * the program — so it is kept, bounded, logged, and added to the failure message instead of being thrown away.
 */
final class AdapterStderr {

    private static final Logger LOG = Logger.getLogger(AdapterStderr.class.getName());

    static final int MAX_LINES = 20;
    static final int MAX_LINE_CHARS = 500;

    private final ArrayDeque<String> lines = new ArrayDeque<>();

    /** Starts draining {@code process}'s standard error on a virtual thread. */
    static AdapterStderr drain(Process process) {
        return drain(process, line -> {});
    }

    /** As {@link #drain(Process)}, each line handed to {@code each} too (the program's output, for PowerShell). */
    static AdapterStderr drain(Process process, java.util.function.Consumer<String> each) {
        AdapterStderr tail = new AdapterStderr();
        Thread.ofVirtual().name("dap-adapter-stderr").start(() -> {
            try (BufferedReader r =
                    new BufferedReader(new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    tail.add(line);
                    each.accept(line);
                }
            } catch (IOException e) {
                // the adapter is gone; what was read is kept
            }
        });
        return tail;
    }

    void add(String line) {
        if (line == null || line.isBlank()) {
            return;
        }
        String text = line.contains("<<") ? erlangText(line) : line;
        String kept = text.length() > MAX_LINE_CHARS ? text.substring(0, MAX_LINE_CHARS) + "…" : text;
        LOG.log(Level.FINE, "debug adapter: {0}", kept);
        synchronized (lines) {
            lines.addLast(kept);
            while (lines.size() > MAX_LINES) {
                lines.removeFirst();
            }
        }
    }

    /** An Erlang binary written as its bytes: {@code <<104,105>>}. */
    private static final java.util.regex.Pattern ERLANG_BYTES =
            java.util.regex.Pattern.compile("<<(\\d{1,3}(?:,\\d{1,3})+)>>");

    /**
     * {@code line} with each Erlang binary written as its bytes ({@code <<42,42,32,…>>}) shown as its text
     * ({@code <<"** ">>}) when that is UTF-8 text. An Erlang VM that dies while it boots (ElixirLS's debug adapter)
     * writes its reason that way, five characters a letter: cut at {@link #MAX_LINE_CHARS}, the reason was lost
     * after its first words. Pure.
     */
    static String erlangText(String line) {
        java.util.regex.Matcher m = ERLANG_BYTES.matcher(line);
        StringBuilder out = new StringBuilder(line.length());
        while (m.find()) {
            String text = utf8Text(m.group(1).split(","));
            m.appendReplacement(
                    out, java.util.regex.Matcher.quoteReplacement(text == null ? m.group() : "<<\"" + text + "\">>"));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** The bytes {@code values} as UTF-8 text, newlines and quotes escaped; null when they are not text. */
    private static @Nullable String utf8Text(String[] values) {
        byte[] bytes = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            int b = Integer.parseInt(values[i]);
            if (b > 255) {
                return null;
            }
            bytes[i] = (byte) b;
        }
        String text;
        try {
            text = StandardCharsets.UTF_8
                    .newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(bytes))
                    .toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            return null;
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\n' -> out.append("\\n");
                case '\t' -> out.append("\\t");
                case '"', '\\' -> out.append('\\').append(c);
                default -> {
                    if (Character.isISOControl(c)) {
                        return null;
                    }
                    out.append(c);
                }
            }
        }
        return out.toString();
    }

    /** The kept lines, oldest first, joined by newlines ("" when the adapter said nothing). */
    String text() {
        synchronized (lines) {
            return String.join("\n", lines);
        }
    }

    /** {@code "\n<what the adapter said>"} for a failure message, or "" when there is nothing (or no tail). */
    static String suffix(@Nullable AdapterStderr tail) {
        String text = tail == null ? "" : tail.text();
        return text.isEmpty() ? "" : "\n" + text;
    }
}
