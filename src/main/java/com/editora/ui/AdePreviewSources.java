package com.editora.ui;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * The file in a chat's folder that a console line of its page points at (docs/ade-browser.md, "Links to the rest of
 * Editora", B5): {@code http://localhost:5173/src/app.ts:42:7} is {@code src/app.ts}, line 42, as a dev server (Vite,
 * webpack's dev server, a static server) serves the folder's files under their own paths. A {@code file:} address is
 * the file itself. Where the path is not the folder's, a file of the folder whose path ends the same way is taken when
 * there is exactly one. Source maps are not read: a bundle's line stays the bundle's. Only files inside the folder are
 * ever answered.
 */
final class AdePreviewSources {

    private AdePreviewSources() {}

    /** A file and its line (1-based; 0 for none). */
    record Source(Path file, int line) {}

    /** The most files the search by the path's end looks at. */
    static final int MAX_FILES = 20_000;

    /** Folders the search never goes into: dependencies, builds, the VCS. */
    private static final Set<String> SKIPPED =
            Set.of("node_modules", ".git", ".hg", ".svn", "target", "build", ".gradle", ".next", ".cache", ".venv");

    private static final Pattern PLACE = Pattern.compile("^(.*?):(\\d+)(?::\\d+)?$");

    /**
     * The file of {@code folder} that console place {@code where} ({@code url:line:column}, as {@code PageLog} keeps
     * it) points at, or null: no folder, no address, or no file of the folder. Blocking: may walk the folder.
     */
    static @Nullable Source of(String where, @Nullable Path folder) {
        if (folder == null || where.isBlank()) {
            return null;
        }
        String url = where.strip();
        int line = 0;
        Matcher m = PLACE.matcher(url);
        if (m.matches()) {
            url = m.group(1);
            line = Integer.parseInt(m.group(2));
        }
        Path root;
        try {
            root = folder.toRealPath();
        } catch (IOException e) {
            return null;
        }
        URI u;
        try {
            u = new URI(url);
        } catch (URISyntaxException e) {
            return null;
        }
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
        if (scheme.equals("file")) {
            Path file = inside(root, pathOf(u));
            return file == null ? null : new Source(file, line);
        }
        if (!(scheme.equals("http") || scheme.equals("https"))) {
            return null;
        }
        String path = u.getPath() == null ? "" : u.getPath();
        if (path.startsWith("/@fs/")) { // Vite's way to serve a file by its absolute path
            URI fs = viteFile(path);
            Path file = fs == null ? null : inside(root, pathOf(fs));
            return file == null ? null : new Source(file, line);
        }
        String rel = path.replaceFirst("^/+", "");
        if (rel.isEmpty() || rel.endsWith("/")) {
            return null;
        }
        try {
            Path direct = inside(root, root.resolve(rel));
            if (direct != null) {
                return new Source(direct, line);
            }
            Path found = byEnd(root, rel);
            return found == null ? null : new Source(found, line);
        } catch (java.nio.file.InvalidPathException e) {
            return null; // a name this computer's files cannot have (Windows: a '<', a ':' inside it)
        }
    }

    /**
     * The {@code file:} address of Vite's {@code /@fs/<absolute path>} ({@code /@fs/home/me/x.js}; on Windows {@code
     * /@fs/C:/Users/me/x.js}), or null when it is none. Read as an address, not by {@code Path.of} on its text: on
     * Windows {@code /C:/Users/...} is no path. Pure.
     */
    static @Nullable URI viteFile(String path) {
        if (!path.startsWith("/@fs/")) {
            return null;
        }
        try {
            return new URI("file", null, path.substring("/@fs".length()), null, null);
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private static @Nullable Path pathOf(URI u) {
        try {
            return Path.of(u);
        } catch (IllegalArgumentException | java.nio.file.FileSystemNotFoundException | SecurityException e) {
            return null;
        }
    }

    /** {@code file}'s real path when it is a regular file inside {@code root}; else null. */
    private static @Nullable Path inside(Path root, @Nullable Path file) {
        if (file == null) {
            return null;
        }
        try {
            if (!Files.isRegularFile(file)) {
                return null;
            }
            Path real = file.toRealPath();
            return real.startsWith(root) ? real : null;
        } catch (IOException | SecurityException | java.nio.file.InvalidPathException e) {
            return null;
        }
    }

    /**
     * The one file under {@code root} whose path ends with {@code rel}'s last segments (at most two, so {@code
     * assets/app.js} finds {@code public/assets/app.js}); null when none or several do, or past {@link #MAX_FILES}.
     */
    static @Nullable Path byEnd(Path root, String rel) {
        String[] parts = rel.split("/");
        int from = Math.max(0, parts.length - 2);
        Path end = Path.of(parts[from], java.util.Arrays.copyOfRange(parts, from + 1, parts.length));
        List<Path> found = new ArrayList<>();
        int[] seen = {0};
        try {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    return !dir.equals(root) && SKIPPED.contains(String.valueOf(dir.getFileName()))
                            ? FileVisitResult.SKIP_SUBTREE
                            : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (++seen[0] > MAX_FILES) {
                        found.clear();
                        return FileVisitResult.TERMINATE;
                    }
                    if (attrs.isRegularFile() && file.endsWith(end)) {
                        found.add(file);
                    }
                    return found.size() > 1 ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            return null;
        }
        return found.size() == 1 ? found.getFirst() : null;
    }
}
