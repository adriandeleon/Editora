package com.editora.ui;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import com.editora.ipc.HeldLaunch;
import org.jspecify.annotations.Nullable;

/**
 * What {@code command | editora -} sent: the whole text when the command ended soon ({@link #text}), else a log still
 * being written ({@link #rest}, which starts with what has already arrived).
 */
public record PipedInput(@Nullable String text, @Nullable InputStream rest) {

    /** How long a command may take and still be opened as text to edit. */
    static final int SETTLE_MILLIS = 1000;

    /** More than this is shown as a log, which keeps only its end, rather than as text to edit. */
    static final int MAX_TEXT_BYTES = 16 * 1024 * 1024;

    /** Reads {@code launch}'s input until it ends or {@link #SETTLE_MILLIS} have passed. Blocking: not on FX. */
    public static PipedInput read(HeldLaunch launch) throws IOException {
        return read(launch::input, SETTLE_MILLIS, MAX_TEXT_BYTES);
    }

    /** The connection's input, whose reads time out after the given milliseconds (0: never). */
    interface Source {
        InputStream input(int millis) throws IOException;
    }

    static PipedInput read(Source source, int settleMillis, int maxBytes) throws IOException {
        ByteArrayOutputStream arrived = new ByteArrayOutputStream();
        byte[] chunk = new byte[64 * 1024];
        long end = System.nanoTime() + settleMillis * 1_000_000L;
        while (arrived.size() <= maxBytes) {
            long left = (end - System.nanoTime()) / 1_000_000;
            if (left <= 0) {
                break;
            }
            int n;
            try {
                n = source.input((int) left).read(chunk);
            } catch (SocketTimeoutException stillRunning) {
                break;
            }
            if (n < 0) {
                return new PipedInput(arrived.toString(StandardCharsets.UTF_8), null);
            }
            arrived.write(chunk, 0, n);
        }
        // Joined as bytes, so a character split between the two halves is decoded whole.
        return new PipedInput(
                null, new SequenceInputStream(new ByteArrayInputStream(arrived.toByteArray()), source.input(0)));
    }
}
