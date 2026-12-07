package com.editora.dap;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link BoundedLines}, and the adapter readers that use it (LSP/DAP review 2026-12-06, D12): a line is never held past
 * its cap, however long the adapter writes without a line break.
 */
class BoundedLinesTest {

    private static List<String> lines(String text, int max) throws IOException {
        List<String> out = new ArrayList<>();
        try (BoundedLines in = new BoundedLines(new StringReader(text), max)) {
            for (String line; (line = in.readLine()) != null; ) {
                out.add(line);
            }
        }
        return out;
    }

    @Test
    void linesEndAsReadLineEndsThem() throws IOException {
        assertEquals(List.of("a", "b", "", "c", "d"), lines("a\nb\r\n\rc\rd", 10));
        assertEquals(List.of("a"), lines("a\r\n", 10));
        assertEquals(List.of(), lines("", 10));
        assertEquals(List.of(""), lines("\n", 10));
    }

    @Test
    void aLongLineIsCutAndTheRestDropped() throws IOException {
        assertEquals(List.of("abc" + BoundedLines.CUT, "nxt"), lines("abcdefgh\nnxt\n", 3));
        assertEquals(List.of("abc"), lines("abc\n", 3), "a line of exactly the cap is whole");
    }

    @Test
    void aCutNeverKeepsHalfACharacter() throws IOException {
        assertEquals(List.of("ab" + BoundedLines.CUT), lines("ab😀cd", 3));
    }

    /** {@code count} chars of {@code x}, then {@code tail}, made as they are read: nothing that size is ever built. */
    private static InputStream huge(long count, String tail) {
        byte[] end = tail.getBytes(StandardCharsets.UTF_8);
        return new InputStream() {
            long served;

            @Override
            public int read() {
                if (served < count) {
                    served++;
                    return 'x';
                }
                long i = served++ - count;
                return i < end.length ? end[(int) i] : -1;
            }

            @Override
            public int read(byte[] b, int off, int len) {
                if (len == 0) {
                    return 0;
                }
                int n = 0;
                while (n < len) {
                    int c = read();
                    if (c < 0) {
                        break;
                    }
                    b[off + n++] = (byte) c;
                }
                return n == 0 ? -1 : n;
            }
        };
    }

    @Test
    void anAdaptersStderrLineIsBoundedAsItIsRead() throws Exception {
        long length = 4L * AdapterStderr.MAX_READ_CHARS;
        Process process = new Process() {
            @Override
            public OutputStream getOutputStream() {
                return OutputStream.nullOutputStream();
            }

            @Override
            public InputStream getInputStream() {
                return InputStream.nullInputStream();
            }

            @Override
            public InputStream getErrorStream() {
                return huge(length, "\nlast words\n");
            }

            @Override
            public int waitFor() {
                return 0;
            }

            @Override
            public int exitValue() {
                return 0;
            }

            @Override
            public void destroy() {}
        };
        List<String> handed = new CopyOnWriteArrayList<>();
        AdapterStderr tail = AdapterStderr.drain(process, handed::add);
        assertTrue(tail.awaitEnd(Duration.ofSeconds(20).toMillis()), "the stream was drained");

        assertEquals(2, handed.size(), handed.toString().length() > 200 ? "two lines" : handed.toString());
        assertEquals(
                AdapterStderr.MAX_READ_CHARS + BoundedLines.CUT.length(),
                handed.get(0).length(),
                "cut as read");
        assertEquals("last words", handed.get(1));
        assertTrue(tail.text().contains("last words"));
    }

    @Test
    void jsDebugsAnnouncementIsFoundAfterAnEndlessLine() {
        int port = JsSessions.listeningPort(
                huge(4L * BoundedLines.DEFAULT_MAX_CHARS, "\nDebug server listening at 127.0.0.1:4711\n"),
                Duration.ofSeconds(20));
        assertEquals(4711, port);
    }

    @Test
    void aStreamThatEndsReadsNull() throws IOException {
        try (BoundedLines in = BoundedLines.utf8(new ByteArrayInputStream(new byte[0]))) {
            assertNull(in.readLine());
        }
    }
}
