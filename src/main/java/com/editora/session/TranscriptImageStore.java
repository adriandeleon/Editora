package com.editora.session;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.editora.agent.TranscriptImage;
import com.editora.perf.BlockingSites;

/**
 * The pictures of one session's transcript log, kept once each in a folder beside the log, {@code sessions/<id>.images}
 * (docs/ade-transcript.md, "Images"): each file is named by its content hash, so a picture shown twice is kept once,
 * and readable by the user alone, as the log is. The log's lines hold the file's name, never the bytes.
 *
 * <p>A session keeps at most {@link #CAP} bytes of pictures: past that the oldest files go (the one written or shown
 * longest ago), and their entries show "not kept". Deleting the session deletes the folder
 * ({@link SessionCatalog#deleteAll}). Touches the disk: off the FX thread, on the catalog's write chain.
 */
public final class TranscriptImageStore {

    private TranscriptImageStore() {}

    /** The name its disk work is heard by ({@link BlockingSites}). */
    public static final String SITE = "TranscriptImageStore.store";

    /** What the folder's name adds to the session's id. */
    public static final String FOLDER_SUFFIX = ".images";

    /** Most bytes of pictures one session keeps. */
    public static final long CAP = 200L * 1024 * 1024;

    /** The picture folder of the log {@code logFile} ({@code sessions/<id>.jsonl} → {@code sessions/<id>.images}). */
    public static Path folderOf(Path logFile) {
        String name = logFile.getFileName().toString();
        String id = name.endsWith(SessionCatalog.TRANSCRIPT_SUFFIX)
                ? name.substring(0, name.length() - SessionCatalog.TRANSCRIPT_SUFFIX.length())
                : name;
        return logFile.resolveSibling(id + FOLDER_SUFFIX);
    }

    /** As {@link #store(Path, TranscriptImage, long)} with the session's {@link #CAP}. */
    public static void store(Path folder, TranscriptImage image) {
        store(folder, image, CAP);
    }

    /**
     * Keeps {@code image} in {@code folder}, named by its content hash, unless a file of that name is there already
     * (then that file counts as the newest); then the picture is read from there and let go from memory
     * ({@link TranscriptImage#storedAt}). Oldest files go first to keep the folder within {@code cap}. A picture that
     * cannot be read, cannot be written, or is larger than {@code cap} alone is marked not kept. Off the FX thread.
     */
    public static void store(Path folder, TranscriptImage image, long cap) {
        if (!image.kept()) {
            return;
        }
        BlockingSites.enter(SITE);
        Path f = image.file();
        if (f != null && f.getParent() != null && f.getParent().equals(folder)) {
            return; // kept here already (a closed session's picture, shown again)
        }
        byte[] bytes = image.read();
        String name = image.fileName();
        if (bytes == null || name == null || bytes.length > cap) {
            image.drop();
            return;
        }
        Path target = folder.resolve(name);
        try {
            makeFolder(folder);
            if (Files.exists(target)) {
                Files.setLastModifiedTime(target, FileTime.fromMillis(System.currentTimeMillis()));
                image.storedAt(target);
                return;
            }
            makeRoom(folder, cap - bytes.length);
            Path tmp = folder.resolve(name + ".tmp");
            Files.deleteIfExists(tmp);
            if (posix(folder)) {
                Files.createFile(
                        tmp, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            }
            Files.write(tmp, bytes);
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            image.storedAt(target);
        } catch (IOException | RuntimeException e) {
            image.drop();
        }
    }

    /** Bytes the pictures in {@code folder} take now (0 for none). Off the FX thread. */
    public static long size(Path folder) {
        long total = 0;
        for (Kept k : list(folder)) {
            total += k.size();
        }
        return total;
    }

    /** Deletes {@code folder} and every picture in it; nothing when there is none. Off the FX thread. */
    public static void deleteFolder(Path folder) throws IOException {
        if (!Files.isDirectory(folder, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path p : files) {
                Files.deleteIfExists(p);
            }
        }
        try {
            Files.deleteIfExists(folder);
        } catch (java.nio.file.DirectoryNotEmptyException e) {
            // a write landed meanwhile: deleted with the next delete of this session (there is none: its id is gone)
        }
    }

    private record Kept(Path file, long size, long modified) {}

    private static List<Kept> list(Path folder) {
        List<Kept> out = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path p : files) {
                if (p.getFileName().toString().endsWith(".tmp")) {
                    continue;
                }
                try {
                    out.add(new Kept(
                            p, Files.size(p), Files.getLastModifiedTime(p).toMillis()));
                } catch (IOException e) {
                    // gone meanwhile
                }
            }
        } catch (NoSuchFileException e) {
            return out;
        } catch (IOException e) {
            return out;
        }
        return out;
    }

    /** Deletes the oldest pictures in {@code folder} until at most {@code room} bytes are left in it. */
    private static void makeRoom(Path folder, long room) throws IOException {
        List<Kept> kept = list(folder);
        long total = 0;
        for (Kept k : kept) {
            total += k.size();
        }
        if (total <= room) {
            return;
        }
        kept.sort(Comparator.comparingLong(Kept::modified)
                .thenComparing(k -> k.file().getFileName().toString()));
        for (Kept k : kept) {
            if (total <= room) {
                break;
            }
            Files.deleteIfExists(k.file());
            total -= k.size();
        }
    }

    private static void makeFolder(Path folder) throws IOException {
        if (Files.isDirectory(folder)) {
            return;
        }
        Path parent = folder.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try {
            if (posix(folder)) {
                Files.createDirectory(
                        folder, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            } else {
                Files.createDirectory(folder);
            }
        } catch (FileAlreadyExistsException e) {
            // made meanwhile
        }
    }

    private static boolean posix(Path p) {
        return p.getFileSystem().supportedFileAttributeViews().contains("posix");
    }
}
