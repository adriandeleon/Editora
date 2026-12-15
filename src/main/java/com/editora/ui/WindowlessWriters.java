package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.config.Project;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.editops.LineEndings;
import com.editora.editor.EditorBuffer;
import com.editora.history.HistoryRetention;
import com.editora.history.HistoryRevision;
import com.editora.io.AtomicFileWrite;
import com.editora.io.PathKeys;
import com.editora.lsp.LspManager;
import com.editora.project.HistoryRecorder;
import com.editora.project.ProjectFileWriter;
import com.editora.project.ProjectServices;
import org.jspecify.annotations.Nullable;

/**
 * Builds a folder's windowless writer ({@link ProjectServices#writer}) from the app's parts (ADE M2 §5): Local
 * History in the bucket of the folder's project (the no-project bucket when the folder is none), the app-wide write
 * order, and the buffers of every window, asked and reloaded on the FX thread.
 */
final class WindowlessWriters implements ProjectServices.WriterFactory {

    /** How long a windowless write waits for its Local History copy to reach the disk, as a window's does. */
    static final long HISTORY_TIMEOUT_MILLIS = 30_000;

    private final SharedConfig shared;
    private final @Nullable WindowManager windows;

    /** {@code windows}: the app's windows, whose buffers are asked; null where there are none (tests). */
    WindowlessWriters(SharedConfig shared, @Nullable WindowManager windows) {
        this.shared = shared;
        this.windows = windows;
    }

    @Override
    public ProjectFileWriter build(ProjectServices services) {
        HistoryRecorder recorder =
                new HistoryRecorder(shared.historyService(), new FolderIndex(services.root()), Platform::runLater);
        return new ProjectFileWriter(
                services.served(),
                ProjectFileWriter.history(recorder, HISTORY_TIMEOUT_MILLIS),
                shared.documentWrites()::begin,
                AtomicFileWrite.systemFileOperations(),
                new Buffers(services),
                Platform::runLater);
    }

    /** The open buffer of {@code file} in any window, or null. FX thread. */
    private @Nullable EditorBuffer openBuffer(Path file) {
        WindowManager windows = this.windows;
        if (windows == null) {
            return null;
        }
        Path key = MainController.canonicalPath(file);
        for (EditorBuffer b : windows.buffersAtOrUnder(file)) {
            if (b.getPath() != null
                    && !b.isDisposed()
                    && PathKeys.samePath(MainController.canonicalPath(b.getPath()), key)) {
                return b;
            }
        }
        return null;
    }

    /** Every window's buffers, as the writer asks about them. */
    private final class Buffers implements ProjectFileWriter.Buffers {
        private final ProjectServices services;

        Buffers(ProjectServices services) {
            this.services = services;
        }

        @Override
        public ProjectFileWriter.Held held(Path file) {
            EditorBuffer b = openBuffer(file);
            return b == null
                    ? ProjectFileWriter.Held.NONE
                    : b.isDirty() ? ProjectFileWriter.Held.DIRTY : ProjectFileWriter.Held.CLEAN;
        }

        @Override
        public void reloadClean(Path file) {
            EditorBuffer b = openBuffer(file);
            if (b == null || b.isDirty()) {
                return; // closed meanwhile, or typed into: the external-change check asks, as for any change
            }
            WindowManager wm = windows;
            MainController owner = wm == null ? null : wm.ownerOf(b);
            if (owner != null) {
                owner.fileWorkflows.reloadFromDisk(owner.tabFor(b), b, HistoryRevision.REASON_AGENT, applied -> {});
            }
        }

        @Override
        public void written(Path file, String text) {
            LspManager lsp = services.lspIfBuilt();
            if (lsp != null && lsp.isManaged(file)) {
                lsp.changeDocument(file, LineEndings.toLf(text)); // the folder's server answers for the new text
            }
            com.editora.project.FolderDebugger debugger = services.debuggerIfBuilt();
            if (debugger != null) { // a running Java program takes the edit as Settings say (docs/ade-debugger.md §2h)
                debugger.sourceWritten(
                        file,
                        com.editora.dap.DapManager.CodeReplaceMode.of(
                                shared.getSettings().getDebugHotCodeReplace()));
            }
        }
    }

    /** The bucket of the folder's project, the app's retention limits, and the shared index save. FX thread. */
    private final class FolderIndex implements HistoryRecorder.Index {
        private final Path root;

        FolderIndex(Path root) {
            this.root = root;
        }

        private Settings settings() {
            return shared.getSettings();
        }

        @Override
        public boolean enabled() {
            return settings().isLocalHistory();
        }

        @Override
        public Map<String, List<HistoryRevision>> bucket() {
            Project project = shared.projects().find(root);
            return shared.historyBucket(project == null ? "" : project.id());
        }

        @Override
        public HistoryRetention.RetentionPolicy policy() {
            Settings s = settings();
            HistoryRetention.RetentionPolicy configured = HistoryCoordinator.policyOf(
                    s.getHistoryMaxPerFile(), s.getHistoryMaxAgeDays(), s.getHistoryMaxTotalMb());
            HistoryRetention.RetentionPolicy effective = shared.historyService().effectivePolicy(configured);
            return effective != null ? effective : configured;
        }

        @Override
        public void save(Consumer<Boolean> completion) {
            shared.saveHistory(completion);
            WindowManager wm = windows;
            if (wm != null) {
                wm.localHistoryChanged(null); // every window's Local History panel lists it
            }
        }
    }
}
