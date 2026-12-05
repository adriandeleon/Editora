package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

import com.editora.editor.EditorBuffer;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Save All on a turn's summary: the open files the turn changed that are still unsaved are saved, each as the
 * window's own save does it (conflicts, read-only files and protected folders included), and the status line says how
 * it went once every save has finished. A file the turn wrote while it was closed is on disk already. FX thread.
 */
final class AgentTurnSaves {

    private AgentTurnSaves() {}

    /**
     * @param files what the turn changed
     * @param openBuffer the open buffer of a file, or null
     * @param save the window's save of a buffer, answering whether it was written
     */
    static void save(
            Collection<Path> files,
            Function<Path, @Nullable EditorBuffer> openBuffer,
            Function<EditorBuffer, CompletableFuture<Boolean>> save,
            Consumer<String> status) {
        List<CompletableFuture<Boolean>> saves = new ArrayList<>();
        for (Path file : files) {
            EditorBuffer b = openBuffer.apply(file);
            if (b != null && b.isDirty()) {
                saves.add(save.apply(b));
            }
        }
        if (saves.isEmpty()) {
            status.accept(tr("status.agent.nothingToSave"));
            return;
        }
        CompletableFuture.allOf(saves.toArray(CompletableFuture[]::new)).whenComplete((done, failure) -> {
            int saved = 0;
            for (CompletableFuture<Boolean> f : saves) {
                // A save that failed with an exception was not written either.
                saved += !f.isCompletedExceptionally() && Boolean.TRUE.equals(f.getNow(false)) ? 1 : 0;
            }
            int failed = saves.size() - saved;
            String message =
                    failed == 0 ? tr("status.agent.savedFiles", saved) : tr("status.agent.saveFailed", saved, failed);
            javafx.application.Platform.runLater(() -> status.accept(message));
        });
    }
}
