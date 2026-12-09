package com.editora.lsp;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Whether a Python root is large enough for pyright to count against the heavy-server caps ({@link LspSlots}).
 *
 * <p>Measured on 2026-12-09 ({@code docs/ade-lsp-memory-2026-12.md}): with a file open pyright stays small (0.47 GB on
 * Home Assistant's 21,000 files), but the first workspace-wide request (Go to Symbol in Workspace, Find References, an
 * agent's MCP symbol search, or Problems → Whole project) makes it parse every file of its root, and it keeps that
 * memory: 1.5 GB on Django (2,900 files), 3.9 GB on Home Assistant. Below about {@link LspSlots#LARGE_PYTHON_FILES}
 * files it stays under a gigabyte.
 *
 * <p>The count follows pyright's default excludes: hidden folders, {@code node_modules}, {@code __pycache__},
 * {@code site-packages} and any virtual environment (a folder with a {@code pyvenv.cfg}). It stops at the threshold, and
 * after {@link #MAX_ENTRIES} entries without reaching it (a home folder opened as a project is not walked to the end).
 * Reads the disk: never on the FX thread.
 */
final class PythonProjectSize {

    private static final Logger LOG = Logger.getLogger(PythonProjectSize.class.getName());

    /** The most files and folders looked at before a root counts as not large. */
    static final int MAX_ENTRIES = 50_000;

    private static final Set<String> SKIPPED = Set.of("node_modules", "__pycache__", "site-packages");

    private PythonProjectSize() {}

    /** Whether {@code root} holds at least {@code threshold} Python sources outside pyright's default excludes. */
    static boolean large(Path root, int threshold) {
        return count(root, threshold, MAX_ENTRIES) >= threshold;
    }

    /**
     * The Python sources ({@code .py}, {@code .pyi}) under {@code root}, counted until {@code stopAt} or until
     * {@code maxEntries} files and folders have been looked at. 0 when {@code root} is not a folder.
     */
    static int count(Path root, int stopAt, int maxEntries) {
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
                    if (dir.equals(root)) {
                        return FileVisitResult.CONTINUE;
                    }
                    Path name = dir.getFileName();
                    String n = name == null ? "" : name.toString();
                    boolean skip =
                            n.startsWith(".") || SKIPPED.contains(n) || Files.isRegularFile(dir.resolve("pyvenv.cfg"));
                    return skip ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (++entries[0] > maxEntries) {
                        return FileVisitResult.TERMINATE;
                    }
                    Path name = file.getFileName();
                    String n = name == null ? "" : name.toString();
                    if (n.endsWith(".py") || n.endsWith(".pyi")) {
                        sources[0]++;
                        if (sources[0] >= stopAt) {
                            return FileVisitResult.TERMINATE;
                        }
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    return FileVisitResult.CONTINUE; // an unreadable folder counts as empty
                }
            });
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "could not count the Python files under " + root, e);
        }
        return sources[0];
    }
}
