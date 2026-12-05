package com.editora.github;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Unpacks a downloaded artifacts archive (a GitLab job's {@code artifacts.zip}) into a folder, refusing any archive
 * that would write outside it. Every entry is checked before anything is written: one whose path is absolute, names a
 * drive, or climbs out of the folder ({@code ../x}, {@code a/../../x}, a backslash path on Windows) fails the whole
 * archive ("zip slip"), as does one that would be written through a symbolic link. Entries are written as plain files
 * and folders: a link stored in the archive is never made one.
 */
public final class ArtifactZip {

    private ArtifactZip() {}

    /** The archive's first bytes: a zip (an empty one starts with the end-of-directory record). */
    private static final byte[][] MAGIC = {{'P', 'K', 3, 4}, {'P', 'K', 5, 6}};

    /**
     * Unpacks {@code zip} into {@code into} (made when missing); files already there of the same name are replaced.
     * Returns how many files were written.
     *
     * @throws IOException when the file is no zip, an entry would leave {@code into}, or writing fails; nothing is
     *     written for an archive refused for its paths
     */
    public static int extract(Path zip, Path into) throws IOException {
        if (!isZip(zip)) {
            throw new ZipException("the download is not a zip archive");
        }
        Path root = into.toAbsolutePath().normalize();
        try (ZipFile file = new ZipFile(zip.toFile())) {
            List<ZipEntry> entries = new ArrayList<>();
            List<Path> targets = new ArrayList<>();
            Enumeration<? extends ZipEntry> all = file.entries();
            while (all.hasMoreElements()) {
                ZipEntry e = all.nextElement();
                entries.add(e);
                targets.add(target(root, e.getName()));
            }
            Files.createDirectories(root);
            int written = 0;
            for (int i = 0; i < entries.size(); i++) {
                ZipEntry e = entries.get(i);
                Path to = targets.get(i);
                refuseLinks(root, to);
                if (e.isDirectory()) {
                    Files.createDirectories(to);
                    continue;
                }
                Path parent = to.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                    refuseLinks(root, to);
                }
                try (InputStream in = file.getInputStream(e)) {
                    Files.copy(in, to, StandardCopyOption.REPLACE_EXISTING);
                }
                written++;
            }
            return written;
        }
    }

    /**
     * Where entry {@code name} is written under {@code root}, or an exception when that is not inside it. Pure (the
     * file system is not looked at).
     */
    static Path target(Path root, String name) throws IOException {
        if (name.isEmpty() || name.indexOf('\0') >= 0) {
            throw new ZipException("the archive has an entry without a usable name");
        }
        String rel = name.replace('\\', '/');
        if (rel.startsWith("/") || rel.matches("^[A-Za-z]:.*")) {
            throw new ZipException("the archive's entry " + name + " is an absolute path: refused");
        }
        Path to;
        try {
            to = root.resolve(rel).normalize();
        } catch (InvalidPathException bad) {
            throw new ZipException("the archive's entry " + name + " is not a valid path here");
        }
        if (!to.startsWith(root) || to.equals(root)) {
            throw new ZipException("the archive's entry " + name + " would be written outside the folder: refused");
        }
        return to;
    }

    /** Fails when {@code to}, or a folder between {@code root} and it, is a symbolic link (it could lead elsewhere). */
    private static void refuseLinks(Path root, Path to) throws IOException {
        for (Path p = to; p != null && !p.equals(root) && p.startsWith(root); p = p.getParent()) {
            if (Files.isSymbolicLink(p)) {
                throw new ZipException("refused to write through the symbolic link " + p);
            }
        }
    }

    /** Whether {@code file} starts as a zip does. */
    static boolean isZip(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        byte[] head = new byte[4];
        try (InputStream in = Files.newInputStream(file)) {
            if (in.readNBytes(head, 0, 4) < 4) {
                return false;
            }
        }
        for (byte[] m : MAGIC) {
            if (java.util.Arrays.equals(head, m)) {
                return true;
            }
        }
        return false;
    }
}
