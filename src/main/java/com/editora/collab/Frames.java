package com.editora.collab;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.Nullable;

/**
 * How messages travel over a byte stream (a TLS socket, the SSH relay): each one a frame of a four-byte big-endian
 * length, then that many bytes of UTF-8 JSON. A frame longer than the reader's limit is refused before any of it is
 * read, so a peer cannot make the reader allocate without bound.
 */
public final class Frames {

    /** The largest frame accepted: the largest document a session shares, with room for its JSON. */
    public static final int MAX_FRAME = 32 * 1024 * 1024;

    private Frames() {}

    /** Writes {@code message} as one frame; does not flush. */
    public static void write(OutputStream out, String message) throws IOException {
        byte[] payload = message.getBytes(StandardCharsets.UTF_8);
        if (payload.length > MAX_FRAME) {
            throw new IOException("a message of " + payload.length + " bytes is longer than a frame may be");
        }
        int n = payload.length;
        out.write(new byte[] {(byte) (n >>> 24), (byte) (n >>> 16), (byte) (n >>> 8), (byte) n});
        out.write(payload);
    }

    /**
     * Reads one frame of at most {@code max} bytes; null when the stream ends cleanly before a frame starts.
     *
     * @throws IOException if the stream ends inside a frame, or the frame is longer than {@code max}
     */
    public static @Nullable String read(InputStream in, int max) throws IOException {
        int b0 = in.read();
        if (b0 < 0) {
            return null;
        }
        byte[] rest = in.readNBytes(3);
        if (rest.length < 3) {
            throw new EOFException("the stream ended inside a frame's length");
        }
        long n = ((long) b0 << 24) | ((rest[0] & 0xffL) << 16) | ((rest[1] & 0xffL) << 8) | (rest[2] & 0xffL);
        if (n > max) {
            throw new IOException("a frame of " + n + " bytes is longer than " + max);
        }
        byte[] payload = in.readNBytes((int) n);
        if (payload.length < n) {
            throw new EOFException("the stream ended inside a frame");
        }
        return new String(payload, StandardCharsets.UTF_8);
    }
}
