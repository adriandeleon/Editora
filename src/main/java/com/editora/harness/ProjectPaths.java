package com.editora.harness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jspecify.annotations.Nullable;

/**
 * Whether a path is inside the project folder, whatever its spelling.
 *
 * <p>One folder has several absolute spellings: macOS's {@code /var} is {@code /private/var}, Windows' {@code
 * C:\Users\RUNNER~1} is {@code C:\Users\runneradmin}, and a project opened through a symlink has the link's path and
 * the target's. The session folder keeps the spelling the client gave it, while paths from the editor's language
 * servers, the debugger and search often come back in the real one. A lexical {@code startsWith} calls those outside
 * the project, so the model is refused files it was just shown. Here a path is inside when it is lexically, or when
 * its real path is inside the folder's real path; an inside path is then given back in the folder's own spelling, so
 * everything the agent sends the client is spelled one way.
 */
final class ProjectPaths {

    private ProjectPaths() {}

    /**
     * {@code path} (absolute, or relative to {@code root}) spelled under {@code root} when it is inside it, else
     * {@code null}.
     */
    static @Nullable Path inside(Path root, Path path) {
        Path r = root.toAbsolutePath().normalize();
        Path p = (path.isAbsolute() ? path : r.resolve(path)).normalize();
        if (p.startsWith(r)) {
            return p;
        }
        Path realRoot = real(r);
        Path realPath = real(p);
        if (realPath.startsWith(realRoot)) {
            return r.resolve(realRoot.relativize(realPath)).normalize();
        }
        return null;
    }

    /** {@code path} relative to {@code root}, with forward slashes, when inside it; else {@code null}. */
    static @Nullable String relative(Path root, Path path) {
        Path in = inside(root, path);
        if (in == null) {
            return null;
        }
        return root.toAbsolutePath().normalize().relativize(in).toString().replace('\\', '/');
    }

    /** {@link #relative(Path, Path)} of a path string, or the string itself when it is outside or not a path. */
    static String relativeOr(Path root, String path) {
        try {
            String rel = relative(root, Path.of(path));
            return rel != null ? rel : path;
        } catch (RuntimeException e) {
            return path;
        }
    }

    /**
     * {@code p}'s real path: the real path of its nearest existing ancestor with the rest appended, so a file not yet
     * created still resolves. {@code p} itself when nothing of it can be resolved.
     */
    static Path real(Path p) {
        @Nullable Path existing = p;
        while (existing != null && !Files.exists(existing)) {
            existing = existing.getParent();
        }
        if (existing == null) {
            return p;
        }
        try {
            return existing.toRealPath().resolve(existing.relativize(p)).normalize();
        } catch (IOException | RuntimeException e) {
            return p;
        }
    }
}
