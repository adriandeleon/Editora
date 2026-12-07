package com.editora.dap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.function.Consumer;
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

    /** The longest stderr line read whole (D12): the rest of a longer one is never held. */
    static final int MAX_READ_CHARS = BoundedLines.DEFAULT_MAX_CHARS;

    private final ArrayDeque<String> lines = new ArrayDeque<>();

    /** Everything the adapter wrote, bounded more loosely than {@link #lines}, for the adapter log (U2). */
    private final com.editora.process.LineRing full = new com.editora.process.LineRing(2_000);

    /** Everything kept of what the adapter wrote ({@link #full}). */
    String fullText() {
        return full.text();
    }

    /** Counted down when the stream has ended: everything the adapter wrote is in {@link #lines}. */
    private final java.util.concurrent.CountDownLatch ended = new java.util.concurrent.CountDownLatch(1);

    /** Starts draining {@code process}'s standard error on a virtual thread. */
    static AdapterStderr drain(Process process) {
        return drain(process, line -> {});
    }

    /** As {@link #drain(Process)}, each line handed to {@code each} too (the program's output, for PowerShell). */
    static AdapterStderr drain(Process process, Consumer<String> each) {
        AdapterStderr tail = new AdapterStderr();
        Thread.ofVirtual().name("dap-adapter-stderr").start(() -> {
            // Bounded as it is read (D12). The tail cuts each line again to MAX_LINE_CHARS, after an Erlang binary in
            // it is shown as text: that needs all of the thousand or so characters the VM writes.
            try (BoundedLines r = BoundedLines.utf8(process.getErrorStream(), MAX_READ_CHARS)) {
                String line;
                while ((line = r.readLine()) != null) {
                    tail.add(line);
                    each.accept(line);
                }
            } catch (IOException e) {
                // the adapter is gone; what was read is kept
            } finally {
                tail.ended.countDown();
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
        full.add("stderr", text); // all of it, for Show Debug Adapter Log (U2)
        synchronized (lines) {
            lines.addLast(kept);
            while (lines.size() > MAX_LINES) {
                lines.removeFirst();
            }
        }
    }

    /**
     * An Erlang binary written as its bytes: {@code <<104,105>>}, or cut off at the end of the line ({@code <<104,10}):
     * the VM cuts the reason it dies of at about a thousand characters.
     */
    private static final java.util.regex.Pattern ERLANG_BYTES =
            java.util.regex.Pattern.compile("<<(\\d{1,3}(?:,\\d{1,3})+)(>>|,?$)");

    /**
     * {@code line} with each Erlang binary written as its bytes ({@code <<42,42,32,…>>}) shown as its text
     * ({@code <<"** ">>}; {@code <<"** …} when the line ends inside it) when that is UTF-8 text. An Erlang VM that dies
     * while it boots (ElixirLS's debug adapter) writes its reason that way, five characters a letter: cut at {@link
     * #MAX_LINE_CHARS}, the reason was lost after its first words. Pure.
     */
    static String erlangText(String line) {
        java.util.regex.Matcher m = ERLANG_BYTES.matcher(line);
        StringBuilder out = new StringBuilder(line.length());
        while (m.find()) {
            boolean cut = !">>".equals(m.group(2));
            String[] values = m.group(1).split(",");
            if (cut && m.group(2).isEmpty()) {
                values = java.util.Arrays.copyOf(values, values.length - 1); // its last value may be cut too
            }
            String text = utf8Text(values, cut);
            m.appendReplacement(
                    out,
                    java.util.regex.Matcher.quoteReplacement(
                            text == null ? m.group() : "<<\"" + text + (cut ? "…" : "\">>")));
        }
        m.appendTail(out);
        return out.toString();
    }

    /**
     * The bytes {@code values} as UTF-8 text, newlines and quotes escaped; null when they are not text. A character
     * the end of {@code cut} bytes splits is left out.
     */
    private static @Nullable String utf8Text(String[] values, boolean cut) {
        byte[] bytes = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            int b = Integer.parseInt(values[i]);
            if (b > 255) {
                return null;
            }
            bytes[i] = (byte) b;
        }
        String text = null;
        for (int drop = 0; text == null && drop <= (cut ? Math.min(3, bytes.length) : 0); drop++) {
            try {
                text = StandardCharsets.UTF_8
                        .newDecoder()
                        .decode(java.nio.ByteBuffer.wrap(bytes, 0, bytes.length - drop))
                        .toString();
            } catch (java.nio.charset.CharacterCodingException e) {
                // a split character at the end of a cut binary: one byte fewer
            }
        }
        if (text == null) {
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

    /** Waits up to {@code millis} for the stream to end; true when it has. */
    boolean awaitEnd(long millis) throws InterruptedException {
        return ended.await(millis, java.util.concurrent.TimeUnit.MILLISECONDS);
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
