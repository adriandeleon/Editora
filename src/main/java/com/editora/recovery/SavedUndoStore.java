package com.editora.recovery;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.editora.editops.TextFingerprint;
import com.editora.editops.UndoSteps;
import com.editora.io.AtomicFileWrite;
import com.editora.io.PathKeys;
import org.jspecify.annotations.Nullable;

/**
 * The undo steps of saved files, kept from one opening to the next: {@code <config>/undo/<hash of the path>.undo}.
 *
 * <p>A record belongs to one exact text. It is written when the file is saved and given back only when the file, as
 * read, has the same {@link TextFingerprint}: a file changed by anything else opens without undo, as it would with no
 * record. Steps applied to another text would corrupt the document.
 *
 * <p>The records hold text the user deleted, unencrypted, so the folder is readable by its owner only, and the
 * callers leave out encrypted and remote files. Old records, and the oldest beyond a count and a size, are removed
 * once per run.
 *
 * <p>All methods do blocking file I/O: never on the FX thread. None throws for a file that cannot be read or written;
 * undo then is what it would be without this class.
 */
public final class SavedUndoStore {

    /** The directory under the config directory. */
    public static final String DIR_NAME = "undo";

    static final String SUFFIX = ".undo";
    static final int MAX_FILES = 1000;
    static final long MAX_BYTES = 256L * 1024 * 1024;
    static final long MAX_AGE_MILLIS = TimeUnit.DAYS.toMillis(90);

    private static final Logger LOG = Logger.getLogger(SavedUndoStore.class.getName());
    private static final int FORMAT = 1;

    private final Path dir;
    private boolean pruned;
    /** False once the folder is known to hold nothing, so {@link #clear} costs nothing while the setting is off. */
    private boolean mayHoldFiles = true;

    public SavedUndoStore(Path configDir) {
        this.dir = configDir.resolve(DIR_NAME);
    }

    /**
     * Keeps {@code steps} for {@code file}, just saved with {@code saved} while the document held {@code text} (both
     * with {@code \n} line ends). No steps: an earlier record is removed.
     */
    public synchronized void write(Path file, UndoSteps steps, String text, String saved) {
        UndoSteps kept = steps.isEmpty() ? steps : steps.saved(text, saved).within(UndoSteps.MAX_CHARS);
        if (kept.isEmpty()) {
            remove(file);
            return;
        }
        try {
            RecoveryStore.createPrivateDirectory(dir);
            mayHoldFiles = true;
            AtomicFileWrite.write(record(file), encode(kept, TextFingerprint.of(saved)));
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Could not keep the undo history of " + file, e);
        }
        pruneOnce();
    }

    /** The steps kept for {@code file}, or null when there are none for exactly {@code text}. */
    public synchronized @Nullable UndoSteps read(Path file, String text, @Nullable String fingerprint) {
        pruneOnce();
        Path record = record(file);
        if (!Files.isRegularFile(record)) {
            return null;
        }
        try {
            UndoSteps steps =
                    decode(Files.readAllBytes(record), fingerprint == null ? TextFingerprint.of(text) : fingerprint);
            return steps != null && steps.fits(text.length()) ? steps : null;
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Unreadable undo history of " + file, e);
            return null;
        }
    }

    /** Removes the record of {@code file}, if it has one. */
    public synchronized void remove(Path file) {
        delete(record(file));
    }

    /** Removes every record. */
    public synchronized void clear() {
        if (!mayHoldFiles) {
            return;
        }
        boolean gone = true;
        for (Path record : records()) {
            gone &= delete(record);
        }
        try {
            Files.deleteIfExists(dir);
        } catch (IOException notEmpty) {
            // something else is in it: not ours to delete
        }
        mayHoldFiles = !gone;
    }

    private void pruneOnce() {
        if (!pruned) {
            pruned = true;
            prune(System.currentTimeMillis());
        }
    }

    /** Removes the records older than {@link #MAX_AGE_MILLIS} and the oldest beyond the count and the size. */
    void prune(long now) {
        record Aged(Path file, long modified, long size) {}
        List<Aged> newestFirst = new ArrayList<>();
        for (Path file : records()) {
            try {
                newestFirst.add(new Aged(file, Files.getLastModifiedTime(file).toMillis(), Files.size(file)));
            } catch (IOException gone) {
                // removed by another Editora meanwhile
            }
        }
        newestFirst.sort(Comparator.comparingLong(Aged::modified).reversed());
        long bytes = 0;
        int count = 0;
        for (Aged aged : newestFirst) {
            bytes += aged.size();
            count++;
            if (count > MAX_FILES || bytes > MAX_BYTES || now - aged.modified() > MAX_AGE_MILLIS) {
                delete(aged.file());
            }
        }
    }

    private List<Path> records() {
        List<Path> out = new ArrayList<>();
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*" + SUFFIX)) {
                files.forEach(out::add);
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.FINE, "Could not list " + dir, e);
            }
        }
        return out;
    }

    private static boolean delete(Path file) {
        try {
            Files.deleteIfExists(file);
            return true;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not delete the undo history " + file, e);
            return false;
        }
    }

    Path record(Path file) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(PathKeys.normalizedKey(file).getBytes(StandardCharsets.UTF_8));
            return dir.resolve(HexFormat.of().formatHex(hash) + SUFFIX);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    // --- the format: gzip (whose checksum tells a damaged record) of the format number, the text's fingerprint, and
    // the steps; a string is its length and its UTF-16 units, since a document may hold an unpaired surrogate

    static byte[] encode(UndoSteps steps, String fingerprint) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeInt(FORMAT);
            out.writeUTF(fingerprint);
            out.writeInt(steps.undoCount());
            out.writeInt(steps.steps().size());
            for (List<UndoSteps.Change> step : steps.steps()) {
                out.writeInt(step.size());
                for (UndoSteps.Change change : step) {
                    out.writeInt(change.position());
                    writeText(out, change.removed());
                    writeText(out, change.inserted());
                }
            }
        }
        return bytes.toByteArray();
    }

    private static void writeText(DataOutputStream out, String text) throws IOException {
        out.writeInt(text.length());
        byte[] units = new byte[2 * text.length()];
        for (int i = 0; i < text.length(); i++) {
            units[2 * i] = (byte) (text.charAt(i) >>> 8);
            units[2 * i + 1] = (byte) text.charAt(i);
        }
        out.write(units);
    }

    /** Null for another text or a newer format; fails on a record that is not whole. */
    static @Nullable UndoSteps decode(byte[] bytes, String fingerprint) throws IOException {
        try (DataInputStream in =
                new DataInputStream(new BufferedInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes))))) {
            if (in.readInt() != FORMAT || !in.readUTF().equals(fingerprint)) {
                return null;
            }
            int undoCount = in.readInt();
            int count = in.readInt();
            int[] left = {UndoSteps.MAX_CHARS};
            List<List<UndoSteps.Change>> steps = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int changes = in.readInt();
                List<UndoSteps.Change> step = new ArrayList<>();
                for (int j = 0; j < changes; j++) {
                    step.add(new UndoSteps.Change(in.readInt(), readText(in, left), readText(in, left)));
                }
                steps.add(step);
            }
            if (in.read() != -1) { // reads to the end, where gzip compares its checksum
                throw new IOException("undo history has more than its steps");
            }
            return new UndoSteps(steps, undoCount);
        }
    }

    private static String readText(DataInputStream in, int[] left) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > left[0]) {
            throw new IOException("undo history text of " + length + " characters");
        }
        left[0] -= length;
        byte[] units = in.readNBytes(2 * length);
        if (units.length != 2 * length) {
            throw new IOException("undo history is cut short");
        }
        char[] chars = new char[length];
        for (int i = 0; i < length; i++) {
            chars[i] = (char) ((units[2 * i] << 8) | (units[2 * i + 1] & 0xff));
        }
        return new String(chars);
    }
}
