package com.editora.agent;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import com.editora.perf.BlockingSites;
import org.jspecify.annotations.Nullable;

/**
 * A picture in a transcript (docs/ade-transcript.md, "Images"): what a tool returned (a screenshot), or what the user
 * attached to a prompt. It holds where its bytes are, never a decoded picture: a view decodes a small thumbnail off
 * the FX thread when it shows one, and the viewer decodes it whole only while it is open.
 *
 * <p>Its bytes are in one of three places:
 *
 * <ul>
 *   <li><b>in memory</b>, as an agent sent them ({@link #ofBytes}, {@link #ofBase64}), until a session's log keeps
 *       them on disk ({@link #storedAt}); then they are let go. At most {@link #MEMORY_BUDGET} bytes of pictures no
 *       log kept are held at once, across every transcript: past that the oldest are let go and show as not kept.
 *   <li><b>a file</b>: the user's own (a prompt's attachment, {@link #ofFile}), or the log's copy ({@link #stored}).
 *   <li><b>nowhere</b>: not kept ({@link #notKept}), past a cap, too large, or its file gone.
 * </ul>
 *
 * <p>Its name, type and {@link #origin} never change, and are what {@link #equals} compares. Its hash, size and
 * dimensions are known once its bytes were read. Reading touches the disk: never on the FX thread
 * ({@link #READ_SITE}).
 */
public final class TranscriptImage {

    /** The name its reads are heard by ({@link BlockingSites}): never on the FX thread. */
    public static final String READ_SITE = "TranscriptImage.read";

    /** Largest picture taken from an agent or a prompt: a bigger one is shown as not kept. */
    public static final int MAX_BYTES = 20 * 1024 * 1024;

    /** Most bytes of pictures held in memory at once, across every transcript, before a log keeps them. */
    public static final long MEMORY_BUDGET = 64L * 1024 * 1024;

    /** The types a transcript shows. Anything else is left out of a tool's result. */
    public static boolean shownType(@Nullable String mimeType) {
        if (mimeType == null) {
            return false;
        }
        return switch (mimeType.strip().toLowerCase(Locale.ROOT)) {
            case "image/png", "image/jpeg", "image/jpg", "image/gif", "image/bmp", "image/webp" -> true;
            default -> false;
        };
    }

    private final String name;
    private final String mimeType;
    private final String origin;

    private volatile @Nullable String hash;
    private volatile long size;
    private volatile int width;
    private volatile int height;
    private volatile byte @Nullable [] bytes;
    private volatile @Nullable Path file;
    /** Whether {@link #file} is the user's own (a prompt's attachment) rather than a log's copy. */
    private volatile boolean usersFile;

    private volatile boolean dropped;

    private TranscriptImage(String name, String mimeType, String origin) {
        this.name = name;
        this.mimeType = normalType(mimeType);
        this.origin = origin;
    }

    /**
     * A picture an agent sent, as {@code bytes}: its hash, size and dimensions worked out now. Off the FX thread (a
     * hash of up to {@link #MAX_BYTES}). One past {@link #MAX_BYTES} is not kept.
     */
    public static TranscriptImage ofBytes(String name, String mimeType, byte[] bytes) {
        if (bytes.length > MAX_BYTES) {
            TranscriptImage big = notKept(name, mimeType);
            big.size = bytes.length;
            return big;
        }
        String hash = sha256(bytes);
        TranscriptImage image = new TranscriptImage(name, mimeType, "sha256:" + hash);
        image.hash = hash;
        image.size = bytes.length;
        int[] dims = ImageHeader.size(bytes);
        image.width = dims[0];
        image.height = dims[1];
        image.bytes = bytes;
        hold(image, bytes.length);
        return image;
    }

    /**
     * A picture an agent sent as base64 {@code data}; null when it is not base64 or is empty. One whose text is past
     * what {@link #MAX_BYTES} would make is not decoded at all: it is not kept. Off the FX thread.
     */
    public static @Nullable TranscriptImage ofBase64(String name, String mimeType, @Nullable String data) {
        if (data == null || data.isBlank()) {
            return null;
        }
        if ((long) data.length() * 3 / 4 > MAX_BYTES + 4L) {
            TranscriptImage big = notKept(name, mimeType);
            big.size = (long) data.length() * 3 / 4;
            return big;
        }
        byte[] decoded;
        try {
            decoded = Base64.getMimeDecoder().decode(data);
        } catch (IllegalArgumentException e) {
            return null;
        }
        return decoded.length == 0 ? null : ofBytes(name, mimeType, decoded);
    }

    /**
     * A picture the user attached, still in its own {@code file}: nothing is read now (the FX thread makes it). Its
     * hash and size are known once {@link #read} or {@link #hash()} read it.
     */
    public static TranscriptImage ofFile(Path file, String name, String mimeType) {
        TranscriptImage image = new TranscriptImage(name, mimeType, "file:" + file.toAbsolutePath());
        image.file = file;
        image.usersFile = true;
        image.size = -1;
        return image;
    }

    /**
     * A picture a session's log keeps, in {@code file} (which may be gone: then it reads as not kept): as the log line
     * says it, its name its content hash ({@code hash}).
     */
    public static TranscriptImage stored(
            @Nullable Path file, String name, String mimeType, String hash, long size, int width, int height) {
        TranscriptImage image = new TranscriptImage(name, mimeType, "sha256:" + hash);
        image.hash = hash;
        image.size = size;
        image.width = width;
        image.height = height;
        image.file = file;
        image.dropped = file == null;
        return image;
    }

    /** A picture that was not kept (past a cap, too large): a view shows a placeholder with its name. */
    public static TranscriptImage notKept(String name, String mimeType) {
        TranscriptImage image = new TranscriptImage(name, mimeType, "dropped:" + name);
        image.dropped = true;
        return image;
    }

    /** The name it is shown and saved by: the file's for an attachment, else what the agent called it ("" for none). */
    public String name() {
        return name;
    }

    /** Its MIME type, such as {@code image/png}. */
    public String mimeType() {
        return mimeType;
    }

    /** What it is, for {@link #equals}: its content hash, or the file it came from. */
    public String origin() {
        return origin;
    }

    /** Its SHA-256 as hex, or null while its bytes were not read yet (an attachment). */
    public @Nullable String knownHash() {
        return hash;
    }

    /** Its size in bytes, or -1 while not known. */
    public long size() {
        return size;
    }

    /** Its width in pixels, 0 when not known (read from its header, not decoded). */
    public int width() {
        return width;
    }

    /** Its height in pixels, 0 when not known. */
    public int height() {
        return height;
    }

    /** Whether its bytes can still be read: false once it was not kept. */
    public boolean kept() {
        return !dropped;
    }

    /** Whether its bytes are in memory now (tests: let go once a log kept them). */
    public boolean inMemory() {
        return bytes != null;
    }

    /** The file its bytes are in now, or null while they are only in memory (or nowhere). */
    public @Nullable Path file() {
        return file;
    }

    /** The extension its file gets, from its type: {@code png}, {@code jpg}, {@code gif}, {@code bmp}, {@code webp}. */
    public String extension() {
        return switch (mimeType) {
            case "image/jpeg" -> "jpg";
            case "image/gif" -> "gif";
            case "image/bmp" -> "bmp";
            case "image/webp" -> "webp";
            default -> "png";
        };
    }

    /**
     * Its bytes: from memory, else from its file; null when it was not kept or its file cannot be read (then it reads
     * as not kept from here on). Off the FX thread.
     */
    public byte @Nullable [] read() {
        byte[] held = bytes;
        if (held != null) {
            return held;
        }
        Path f = file;
        if (f == null || dropped) {
            return null;
        }
        BlockingSites.enter(READ_SITE);
        try {
            long n = Files.size(f);
            if (n > MAX_BYTES) {
                return null;
            }
            byte[] read = Files.readAllBytes(f);
            if (hash == null) {
                hash = sha256(read);
                size = read.length;
                int[] dims = ImageHeader.size(read);
                width = dims[0];
                height = dims[1];
            }
            return read;
        } catch (IOException | RuntimeException e) {
            if (!usersFile) {
                dropped = true; // the log's copy is gone: past the cap, or the session's folder deleted
            }
            return null;
        }
    }

    /** Its content hash, reading its file first when it is not known yet; null when it cannot be read. Off FX. */
    public @Nullable String hash() {
        String h = hash;
        if (h == null) {
            read();
            h = hash;
        }
        return h;
    }

    /** The name its log copy has: its content hash and its extension; null when its bytes cannot be read. Off FX. */
    public @Nullable String fileName() {
        String h = hash();
        return h == null ? null : h + "." + extension();
    }

    /** A log kept its bytes in {@code stored}: they are read from there from now on, and let go from memory. */
    public void storedAt(Path stored) {
        file = stored;
        usersFile = false;
        dropped = false;
        if (bytes != null) {
            bytes = null;
            release(this);
        }
    }

    /** It is not kept (past a cap): its bytes are let go and a view shows a placeholder. */
    public void drop() {
        dropped = true;
        if (bytes != null) {
            bytes = null;
            release(this);
        }
    }

    @Override
    public boolean equals(@Nullable Object o) {
        return o instanceof TranscriptImage i
                && name.equals(i.name)
                && mimeType.equals(i.mimeType)
                && origin.equals(i.origin);
    }

    @Override
    public int hashCode() {
        return (name.hashCode() * 31 + mimeType.hashCode()) * 31 + origin.hashCode();
    }

    @Override
    public String toString() {
        return "TranscriptImage[" + name + ", " + mimeType + ", " + origin + "]";
    }

    private static String normalType(String mimeType) {
        String t = mimeType.strip().toLowerCase(Locale.ROOT);
        return t.equals("image/jpg") ? "image/jpeg" : t;
    }

    /** The SHA-256 of {@code bytes} as lower-case hex. Pure. */
    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // --- the memory budget ---------------------------------------------------------------------------

    private record Held(WeakReference<TranscriptImage> image, long size) {}

    private static final ArrayDeque<Held> HELD = new ArrayDeque<>();
    private static long heldBytes;

    /** Bytes of pictures held in memory now, across every transcript (tests). */
    public static synchronized long heldBytes() {
        return heldBytes;
    }

    private static synchronized void hold(TranscriptImage image, long n) {
        HELD.addLast(new Held(new WeakReference<>(image), n));
        heldBytes += n;
        while (heldBytes > MEMORY_BUDGET && HELD.size() > 1) {
            Held oldest = HELD.pollFirst();
            heldBytes -= oldest.size();
            TranscriptImage gone = oldest.image().get();
            if (gone != null && gone.bytes != null) {
                gone.bytes = null;
                if (gone.file == null) {
                    gone.dropped = true;
                }
            }
        }
    }

    private static synchronized void release(TranscriptImage image) {
        for (var it = HELD.iterator(); it.hasNext(); ) {
            Held h = it.next();
            TranscriptImage held = h.image().get();
            if (held == image || held == null) {
                it.remove();
                heldBytes -= h.size();
            }
        }
    }
}
