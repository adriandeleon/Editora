package com.editora.lsp;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Counts a project's source files for the heavy-server caps ({@link PythonProjectSize}, {@link TypeScriptProjectSize}):
 * the walk stops at a threshold, and after a number of entries without reaching it (a home folder opened as a project
 * is not walked to the end). Reads the disk: never on the FX thread.
 */
final class SourceCount {

    private static final Logger LOG = Logger.getLogger(SourceCount.class.getName());

    private SourceCount() {}

    /**
     * The files under {@code root} whose names {@code isSource} accepts, outside the folders {@code skip} accepts (never
     * asked about {@code root} itself), counted until {@code stopAt} or until {@code maxEntries} files and folders have
     * been looked at. 0 when {@code root} is not a folder.
     */
    static int count(Path root, int stopAt, int maxEntries, Predicate<Path> skip, Predicate<String> isSource) {
        if (!Files.isDirectory(root)) {
            return 0;
        }
        int[] sources = {0};
        int[] entries = {0};
        try {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (++entries[0] > maxEntries) {
                        return FileVisitResult.TERMINATE;
                    }
                    return !dir.equals(root) && skip.test(dir)
                            ? FileVisitResult.SKIP_SUBTREE
                            : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (++entries[0] > maxEntries) {
                        return FileVisitResult.TERMINATE;
                    }
                    Path name = file.getFileName();
                    if (name != null && isSource.test(name.toString()) && ++sources[0] >= stopAt) {
                        return FileVisitResult.TERMINATE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    return FileVisitResult.CONTINUE; // an unreadable folder counts as empty
                }
            });
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "could not count the source files under " + root, e);
        }
        return sources[0];
    }

    /** The folder's own name, or "" for a root. */
    static String name(Path dir) {
        Path name = dir.getFileName();
        return name == null ? "" : name.toString();
    }
}
