package com.editora.ui;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.config.PathDisplay;
import com.editora.config.Settings;
import com.editora.lsp.TypeScriptServer;

import static com.editora.i18n.Messages.tr;

/**
 * What a window says when its TypeScript server ran out of memory, and the one-click larger heap it offers
 * (docs/ade-lsp-memory-2026-12.md). The server is not restarted into the same heap; the user is offered twice the heap
 * ({@link TypeScriptServer#raisedMemory}) once per root and window, and on yes the setting is raised, saved and applied
 * in every window, which restarts the TypeScript servers with it.
 */
final class TypeScriptMemoryOffer {

    private final Supplier<Settings> settings;
    private final Runnable apply;
    private final Consumer<String> status;
    private final Set<String> offered = new HashSet<>();

    /**
     * Asks whether to restart the TypeScript server with more memory: a question with one button, {@code raise}; true
     * when it was pressed. Not modal. A field so a test can answer.
     */
    BiFunction<String, String, CompletableFuture<Boolean>> asker;

    /**
     * @param apply saves the settings and applies them in every window
     * @param status says a line in the echo area
     */
    TypeScriptMemoryOffer(
            Supplier<Settings> settings,
            Runnable apply,
            Consumer<String> status,
            BiFunction<String, String, CompletableFuture<Boolean>> asker) {
        this.settings = settings;
        this.apply = apply;
        this.status = status;
        this.asker = asker;
    }

    /** The error for {@code label}'s server out of memory on {@code root}, with the heap it had. */
    String said(String label, Path root) {
        int setting = settings.get().getTypescriptMaxMemory();
        double had = TypeScriptServer.heapMib(setting) / 1024.0;
        String folder = PathDisplay.fileName(root);
        return TypeScriptServer.raisedMemory(setting) > 0
                ? tr("status.lsp.tsOutOfMemory", label, folder, had)
                : tr("status.lsp.tsOutOfMemoryAtMost", label, folder, had);
    }

    /**
     * Offers a larger heap for {@code root} (known as {@code key}) unless it was offered already or this machine has no
     * larger heap to give.
     */
    void offer(String key, Path root) {
        int setting = settings.get().getTypescriptMaxMemory();
        int next = TypeScriptServer.raisedMemory(setting);
        if (next <= 0 || !offered.add(key)) {
            return;
        }
        double had = TypeScriptServer.heapMib(setting) / 1024.0, to = next / 1024.0;
        String folder = PathDisplay.fileName(root);
        asker.apply(tr("dialog.lsp.tsOutOfMemory", folder, had, to), tr("dialog.lsp.tsOutOfMemory.raise", to))
                .thenAccept(yes -> {
                    if (Boolean.TRUE.equals(yes)) {
                        Platform.runLater(() -> raise(next));
                    }
                });
    }

    /** Sets tsserver's heap to {@code mib}, saves, and applies it in every window. */
    void raise(int mib) {
        settings.get().setTypescriptMaxMemory(mib);
        apply.run();
        status.accept(tr("status.lsp.tsMemoryRaised", settings.get().getTypescriptMaxMemory() / 1024.0));
    }
}
