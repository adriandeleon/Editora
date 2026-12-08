package com.editora.ui;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.FormattingIndent;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.text.LspTextEdit;
import com.editora.text.LspTextEdits;
import org.jspecify.annotations.Nullable;

/**
 * Format on save with the language server ({@code Settings.lspFormatOnSave}): after an explicit save of a file whose
 * server formats ({@code textDocument/formatting}), the server's edits go in as one undo step with the save, and the
 * file is saved again. Every language but those with actions on save of their own — Java (jdtls), JavaScript and
 * TypeScript (Prettier, Biome or tsserver) and Python (Ruff or Black) — and but the languages the user turned it off
 * for ({@code lspFormatOnSaveOff}). Never on autosave (the caller is the explicit-save path); typing while the server
 * answers drops the format, as edits for the old text would land in the wrong places. FX thread.
 */
final class LspFormatOnSave {

    /** The servers whose languages have format on save of their own, in Settings → LSP. */
    static final Set<String> OWN_SETTING = Set.of(LspServerRegistry.JAVA_SERVER_ID, "typescript", "python");

    /** What the step needs from the window. */
    interface Host {
        /** The path {@code buffer}'s server knows it by, or null when it has none. */
        @Nullable
        Path lspPath(EditorBuffer buffer);

        /** The indentation and save rules a format of {@code buffer} is asked with. */
        FormattingIndent indent(EditorBuffer buffer);

        /** Saves {@code buffer} (off the FX thread); {@code then} hears whether it was written. */
        void saveThen(EditorBuffer buffer, Consumer<Boolean> then);
    }

    private final LspManager lsp;
    private final Supplier<Settings> settings;
    private final Host host;
    private final BiConsumer<EditorBuffer, Path> syncText;

    /** Buffers being saved again by this step: that save does not format again. */
    private final Set<EditorBuffer> savingAgain = Collections.newSetFromMap(new WeakHashMap<>());

    LspFormatOnSave(LspManager lsp, Supplier<Settings> settings, Host host, BiConsumer<EditorBuffer, Path> syncText) {
        this.lsp = lsp;
        this.settings = settings;
        this.host = host;
        this.syncText = syncText;
    }

    /**
     * Whether a save of a file of {@code language} on server {@code serverId} is formatted, by these settings. Pure.
     */
    static boolean applies(Settings s, @Nullable String serverId, @Nullable String language) {
        return s.isLspFormatOnSave()
                && serverId != null
                && !OWN_SETTING.contains(serverId)
                && language != null
                && !s.getLspFormatOnSaveOff().contains(language);
    }

    /** After an explicit save of {@code buffer}: format it with its server when it applies, then save again. */
    void afterUserSave(@Nullable EditorBuffer buffer) {
        if (buffer == null || savingAgain.remove(buffer)) {
            return;
        }
        Path path = host.lspPath(buffer);
        if (path == null
                || buffer.isDisposed()
                || !buffer.isEditable()
                || buffer.isLargeFile()
                || buffer.isNarrowed()
                || !applies(settings.get(), lsp.managedServerId(path), buffer.getLanguage())
                || !lsp.supportsFormatting(path)) {
            return;
        }
        String saved = buffer.getContent();
        SaveActionRun run = new SaveActionRun(buffer); // typing meanwhile is the user's: never folded or saved
        syncText.accept(buffer, path); // the server formats the text as saved, not its copy from before the debounce
        lsp.formatDocument(path, host.indent(buffer), edits -> formatted(buffer, saved, run, edits));
    }

    private void formatted(EditorBuffer buffer, String saved, SaveActionRun run, List<LspTextEdit> edits) {
        boolean applied = !buffer.isDisposed()
                && buffer.getContent().equals(saved)
                && !edits.isEmpty()
                && !LspTextEdits.changesNothing(saved, edits);
        if (applied) {
            buffer.applyLspEdits(edits);
        }
        run.stepDone(applied);
        if (buffer.isDisposed()
                || !run.onlyActionsEdited()
                || buffer.getContent().equals(saved)
                || !buffer.isDirty()) {
            return;
        }
        SaveActionUndo.foldIntoOneUndo(buffer, saved);
        savingAgain.add(buffer);
        host.saveThen(
                buffer,
                written -> { // written off the FX thread (PERF-01)
                    // after the re-save's own step, which may not have run: a newer save can supersede it (EDIT-6)
                    savingAgain.remove(buffer);
                });
    }

    /**
     * {@code lsp.toggleFormatOnSaveForLanguage}: {@code language} added to the languages format on save leaves alone,
     * or taken out again. Answers whether format on save is now on for it. Pure on {@code s}.
     */
    static boolean toggleLanguage(Settings s, String language) {
        List<String> off = new java.util.ArrayList<>(s.getLspFormatOnSaveOff());
        boolean nowOn = off.remove(language);
        if (!nowOn) {
            off.add(language);
            Collections.sort(off);
        }
        s.setLspFormatOnSaveOff(off);
        return nowOn;
    }

    /** {@code LspCoordinator.syncText} on {@code lsp}: the text a format is asked about. */
    static BiConsumer<EditorBuffer, Path> syncing(LspManager lsp) {
        return (buffer, path) -> LspCoordinator.syncText(lsp, buffer, path);
    }
}
