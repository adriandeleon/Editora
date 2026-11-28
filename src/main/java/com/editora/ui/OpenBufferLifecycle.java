package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.ProviderMismatchException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import javafx.application.Platform;
import javafx.scene.control.Tab;

import com.editora.config.PathKeys;
import com.editora.editor.EditorBuffer;
import com.editora.git.GitService;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/** Cross-cutting path lookup and off-thread disk reconciliation for a window's open buffers. */
final class OpenBufferLifecycle {

    private OpenBufferLifecycle() {}

    /**
     * The tab whose file is {@code target} (canonical-path match), or null. The key — a stat per path
     * component for a local file — is computed on first use, so a window without a file-backed tab (the
     * start of a {@code --no-session} launch) never touches the filesystem.
     */
    static @Nullable Tab tabForPath(EditorArea editorArea, Function<Tab, @Nullable Path> pathOf, Path target) {
        String key = null;
        for (Tab tab : editorArea.tabs()) {
            Path path = pathOf.apply(tab);
            if (path != null) {
                if (key == null) {
                    key = PathKeys.key(target);
                }
                if (PathKeys.key(path).equals(key)) {
                    return tab;
                }
            }
        }
        return null;
    }

    /** As {@link #tabForPath}, for the buffers only: the open buffer for {@code target}, or null. */
    static @Nullable EditorBuffer bufferForPath(
            EditorArea editorArea, Function<Tab, @Nullable EditorBuffer> bufferOf, Path target) {
        Tab tab = tabForPath(
                editorArea,
                t -> {
                    EditorBuffer b = bufferOf.apply(t);
                    return b == null ? null : b.getPath();
                },
                target);
        return tab == null ? null : bufferOf.apply(tab);
    }

    static List<EditorBuffer> atOrUnder(
            EditorArea editorArea, Function<Tab, @Nullable EditorBuffer> bufferOf, Path target) {
        if (target == null) {
            return List.of();
        }
        Path root = target.toAbsolutePath().normalize();
        List<EditorBuffer> out = new ArrayList<>();
        for (Tab tab : editorArea.tabs()) {
            EditorBuffer buffer = bufferOf.apply(tab);
            Path path = buffer == null ? null : buffer.getPath();
            if (path == null || !PathKeys.sameFileSystem(path, target)) {
                continue; // a buffer on another file system (a remote tab) is never at or under a local target
            }
            try {
                Path normalized = path.toAbsolutePath().normalize();
                if (PathKeys.sameNormalized(path, target) || normalized.startsWith(root)) {
                    out.add(buffer);
                }
            } catch (ProviderMismatchException ignored) {
                // Unreachable after the file-system check above; kept so a provider quirk cannot abort the walk.
            }
        }
        return List.copyOf(out);
    }

    static void reloadChanged(
            EditorArea editorArea,
            Function<Tab, @Nullable EditorBuffer> bufferOf,
            FileWorkflowCoordinator files,
            LspCoordinator lsp) {
        List<ReloadCandidate> candidates = new ArrayList<>();
        for (Tab tab : editorArea.tabs()) {
            EditorBuffer buffer = bufferOf.apply(tab);
            if (buffer != null && buffer.getPath() != null && holdsNoEdits(files, buffer)) {
                candidates.add(new ReloadCandidate(tab, buffer, buffer.getPath(), buffer.diskSnapshot()));
            }
        }
        files.fileLoadExecutor.execute(() -> {
            List<ReloadCandidate> gone = new ArrayList<>();
            List<ReloadCandidate> changed = new ArrayList<>();
            for (ReloadCandidate candidate : candidates) {
                if (!Files.exists(candidate.file())) {
                    // Remote files are not polled for external changes either; a dropped connection is not
                    // a deleted file.
                    if (Vfs.isLocal(candidate.file())) {
                        gone.add(candidate);
                    }
                } else if (candidate
                        .disk()
                        .differsFrom(files.lastModifiedMillis(candidate.file()), files.fileSize(candidate.file()))) {
                    changed.add(candidate);
                }
            }
            Platform.runLater(() -> {
                // The operation removed the file (a branch without it, a stash, a clean): the open buffer is
                // now the only copy in the working tree, and must not close as if it were saved.
                for (ReloadCandidate candidate : gone) {
                    if (current(editorArea, candidate)) {
                        files.noteMissingOnDisk(candidate.tab(), candidate.buffer());
                    }
                }
                applyReloads(editorArea, files, lsp, changed);
            });
        });
    }

    /** Clean, or unsaved only because its file had gone missing: replacing it loses nothing the user typed. */
    private static boolean holdsNoEdits(FileWorkflowCoordinator files, EditorBuffer buffer) {
        return !buffer.isDirty() || files.unsavedOnlyBecauseMissing(buffer);
    }

    private static boolean current(EditorArea editorArea, ReloadCandidate candidate) {
        EditorBuffer buffer = candidate.buffer();
        return !buffer.isDisposed()
                && Objects.equals(candidate.file(), buffer.getPath())
                && editorArea.tabs().contains(candidate.tab());
    }

    static void invalidateGitWrites(
            EditorArea editorArea,
            Function<Tab, @Nullable EditorBuffer> bufferOf,
            FileWorkflowCoordinator files,
            Path root,
            List<String> pathspecs) {
        if (root == null) {
            return;
        }
        for (EditorBuffer buffer : atOrUnder(editorArea, bufferOf, root)) {
            Path file = buffer.getPath();
            if (file == null) {
                continue; // atOrUnder only returns buffers with a path
            }
            String relative = GitService.repoRelative(root, file);
            if (relative != null
                    && (pathspecs.isEmpty()
                            || pathspecs.stream().anyMatch(pathspec -> GitCoordinator.selects(pathspec, relative)))) {
                files.invalidatePendingWrite(file);
            }
        }
    }

    private static void applyReloads(
            EditorArea editorArea, FileWorkflowCoordinator files, LspCoordinator lsp, List<ReloadCandidate> changed) {
        if (changed.isEmpty()) {
            return;
        }
        List<Path> reloaded = new ArrayList<>();
        AtomicInteger remaining = new AtomicInteger(changed.size());
        for (ReloadCandidate candidate : changed) {
            EditorBuffer buffer = candidate.buffer();
            if (current(editorArea, candidate) && holdsNoEdits(files, buffer)) {
                files.reloadFromDisk(candidate.tab(), buffer, applied -> {
                    if (applied) {
                        reloaded.add(candidate.file());
                    }
                    if (remaining.decrementAndGet() == 0) {
                        lsp.watchedFilesReloaded(reloaded);
                    }
                });
            } else if (remaining.decrementAndGet() == 0) {
                lsp.watchedFilesReloaded(reloaded);
            }
        }
    }

    private record ReloadCandidate(Tab tab, EditorBuffer buffer, Path file, EditorBuffer.DiskSnapshot disk) {}
}
