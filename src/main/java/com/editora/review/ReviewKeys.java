package com.editora.review;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;

import com.editora.config.PathKeys;
import com.editora.io.PathContainment;
import org.jspecify.annotations.Nullable;

/** How a repository and a file in it are named in {@code reviews.json}. Pure, but for {@link #resolveWithin}. */
public final class ReviewKeys {

    private ReviewKeys() {}

    /** The key of the repository whose root is {@code root}: its canonical path, links resolved. */
    public static String repoKey(Path root) {
        return PathKeys.canonicalKey(root);
    }

    /**
     * {@code file}'s path relative to the repository {@code root}, with forward slashes, or {@code null} when it is
     * not inside it. Both are made canonical first, so a link into the repository names the file it reaches.
     */
    public static @Nullable String relativePath(Path root, Path file) {
        Path r = PathKeys.canonical(root);
        Path f = PathKeys.canonical(file);
        if (!f.startsWith(r) || f.equals(r)) {
            return null;
        }
        return r.relativize(f).toString().replace('\\', '/');
    }

    /**
     * The repository-relative path (forward slashes) of {@code fileKey} under the repository {@code repoKey}, both
     * canonical keys ({@link #repoKey}) on a file system whose separator is {@code sep}; {@code null} when it is not
     * inside it. Pure: for a path that is gone (renamed away), whose canonical form can no longer be asked for.
     */
    public static @Nullable String relativeKey(String repoKey, String fileKey, String sep) {
        String prefix = repoKey.endsWith(sep) ? repoKey : repoKey + sep;
        if (!fileKey.startsWith(prefix) || fileKey.length() == prefix.length()) {
            return null;
        }
        return fileKey.substring(prefix.length()).replace(sep, "/");
    }

    /**
     * The file a repository-relative {@code path} names under {@code root}, or {@code null} when the path does not
     * stay in it: an absolute path, one with a root or drive of its own, or one whose {@code ..} climbs out. Paths
     * in {@code reviews.json} are data a clone or an agent can write (MCP review 2026-11-29, finding 21), so a thread
     * naming {@code /dev/zero} or {@code ../../x} is a thread with no file. Pure: links are not followed here; a
     * reader of the file asks {@link #resolveWithin}.
     */
    public static @Nullable Path resolve(Path root, @Nullable String path) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        Path rel;
        try {
            rel = root.getFileSystem()
                    .getPath(path.replace(
                            '/', root.getFileSystem().getSeparator().charAt(0)));
        } catch (InvalidPathException e) {
            return null;
        }
        if (rel.isAbsolute() || rel.getRoot() != null) {
            return null;
        }
        Path base = root.normalize();
        Path file = base.resolve(rel).normalize();
        return file.startsWith(base) && !file.equals(base) ? file : null;
    }

    /**
     * As {@link #resolve}, and the file is canonically inside {@code root} too ({@link PathContainment}: a link in
     * the repository that leads out of it is outside). Touches the disk: off the FX thread.
     */
    public static @Nullable Path resolveWithin(Path root, @Nullable String path) {
        Path file = resolve(root, path);
        return file != null && PathContainment.isWithin(root, file) ? file : null;
    }
}
