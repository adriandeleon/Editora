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

    /**
     * The largest document shared, in bytes of its JSON-escaped UTF-8 text: half a frame, so a shared document has room
     * to grow before its snapshot no longer fits.
     */
    public static final long MAX_SHARED_BYTES = MAX_FRAME / 2;

    private Frames() {}

    /** How many bytes {@code s} takes in UTF-8, without encoding it. */
    public static long utf8Length(CharSequence s) {
        long n = 0;
        int len = s.length();
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            if (c < 0x80) {
                n++;
            } else if (c < 0x800) {
                n += 2;
            } else if (Character.isHighSurrogate(c) && i + 1 < len && Character.isLowSurrogate(s.charAt(i + 1))) {
                n += 4;
                i++;
            } else {
                n += 3;
            }
        }
        return n;
    }

    /**
     * How many bytes {@code text} takes as the body of a JSON string in UTF-8: quotes, backslashes and control
     * characters escaped, the rest as it is.
     */
    public static long jsonLength(CharSequence text) {
        long n = utf8Length(text);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"' || c == '\\' || c == '\n' || c == '\t' || c == '\r' || c == '\b' || c == '\f') {
                n++; // a backslash before it
            } else if (c < 0x20) {
                n += 5; // six bytes (backslash, u, four hex digits) for one
            }
        }
        return n;
    }

    /** Whether {@code message} fits in one frame. Cheap for a short message: it is only measured when it might not. */
    public static boolean fits(String message) {
        return (long) message.length() * 3 <= MAX_FRAME || utf8Length(message) <= MAX_FRAME;
    }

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
