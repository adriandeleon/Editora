package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import javafx.application.Platform;

import com.editora.config.ConfigManager;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.editor.SnippetLoading;
import com.editora.snippet.SnippetManager;
import com.editora.snippet.SnippetManager.Problem;
import com.editora.snippet.SurroundSnippets;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * This window's snippets: the {@link SnippetManager}, what each buffer is wired to for Tab expansion, the
 * snippet commands, the status-bar hint for a running session, and keeping every window's cache in step
 * with the user snippet files.
 *
 * <p>Each window has its own manager (plugins add per-window sources), so a change to a user file — saved
 * from Settings, or saved in the editor as an ordinary file — is announced through {@link Ops#broadcast}
 * and the other windows drop their caches ({@link #changedElsewhere}), the way saved macros do.
 *
 * <p>A user file that cannot be used is reported once per load, as an error with the file name, the
 * reason and the line — at startup, on reload, and when the file is saved — rather than staying silent
 * until someone opens Settings.
 */
final class SnippetCoordinator {

    /** What the coordinator needs from the window beyond {@link CoordinatorHost}. */
    interface Ops {
        void openPath(Path file);

        /** Shows the snippet picker titled {@code title}; {@code onCancelled} runs if it closes with no choice. */
        void showPicker(String title, Runnable onCancelled);

        /** The active project's root, or null. */
        @Nullable
        Path projectRoot();

        /** Tells the other windows a user snippet file changed. */
        void broadcast();

        StatusBar statusBar();

        SettingsWindow settingsWindow();
    }

    private static final String USER_SNIPPET_TEMPLATE = """
            {
              "schemaVersion": 1,
              // Each entry is a snippet: "prefix" is what you type before Tab, "body" what it expands to.
              // $1, $2 are tab stops, ${1:default} a placeholder, $0 where the caret ends up.
              // Saving this file reloads your snippets.
              "Example": {
                "prefix": "ex",
                "body": ["// ${1:summary}", "$0"],
                "description": "Example snippet — edit or add your own"
              }
            }
            """;

    private final CoordinatorHost host;
    private final Ops ops;
    private final SnippetManager manager;
    /** The buffer whose session the status bar is showing, or null. */
    private @Nullable EditorBuffer shown;

    SnippetCoordinator(ConfigManager config, CoordinatorHost host, Ops ops) {
        this.host = host;
        this.ops = ops;
        this.manager = new SnippetManager(config);
        manager.setProblemListener(p -> onFx(() -> host.setError(describe(p))));
        manager.setOnUserFilesChanged(() -> onFx(ops::broadcast)); // a save from Settings
    }

    SnippetManager manager() {
        return manager;
    }

    private static void onFx(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    /** Gives a new buffer its snippet lookup, the Tab-expansion setting and the session hint. */
    void wireBuffer(EditorBuffer buffer) {
        // A pom.xml gets the Maven snippets (dep, plugin, profile…) on top of XML's.
        buffer.setSnippetProvider((lang, prefix) -> manager.byTabTrigger(buffer.snippetLanguage(lang), prefix));
        buffer.setSnippetOfferProvider((lang, prefix) -> manager.byPrefix(buffer.snippetLanguage(lang), prefix));
        buffer.setSnippetTabExpansion(host.settings().isSnippetTabExpansion());
        buffer.setEmmet(host.settings().isEmmet());
        buffer.setSnippetHooks(file -> ops.projectRoot(), progress -> sessionMoved(buffer, progress));
        // A Tab before a language's snippets are in memory waits for them rather than missing them.
        buffer.setSnippetLoading(new SnippetLoading() {
            @Override
            public boolean loaded(String language) {
                return manager.isLoaded(buffer.snippetLanguage(language));
            }

            @Override
            public void whenLoaded(String language, Runnable then) {
                manager.whenLoaded(buffer.snippetLanguage(language), then);
            }
        });
        // Its language's snippet files are read now, off the FX thread, so its first Tab finds them in memory.
        manager.warm(buffer.snippetLanguage(buffer.getLanguage()));
    }

    /** Re-applies {@code Settings.snippetTabExpansion} to every open buffer. */
    void applySettings() {
        boolean on = host.settings().isSnippetTabExpansion();
        host.forEachBuffer(b -> b.setSnippetTabExpansion(on));
    }

    /** {@code emmet.expandAbbreviation}: the Emmet abbreviation before the caret, expanded; says when there is none. */
    void expandEmmet() {
        EditorBuffer b = host.activeBuffer();
        if (b != null && !b.expandEmmetAtCaret()) {
            host.setStatus(tr("status.emmet.none"));
        }
    }

    void toggleTabExpansion() {
        Settings s = host.settings();
        s.setSnippetTabExpansion(!s.isSnippetTabExpansion());
        host.requestSave();
        applySettings();
        host.syncSettingsWindow();
        host.setStatus(
                tr("status.toggle.snippetTabExpansion", tr(s.isSnippetTabExpansion() ? "common.on" : "common.off")));
    }

    /** A session in {@code buffer} started, moved to another field, or (null) ended. */
    private void sessionMoved(EditorBuffer buffer, int[] progress) {
        if (progress == null) {
            if (shown == buffer) {
                shown = null;
                ops.statusBar().setSnippetSession(0, 0);
            }
            return;
        }
        if (buffer == host.activeBuffer()) {
            shown = buffer;
            ops.statusBar().setSnippetSession(progress[0], progress[1]);
        }
    }

    /** Leaves the active buffer's snippet session (what Escape does; the status-bar hint runs it on click). */
    void endSession() {
        EditorBuffer b = host.activeBuffer();
        if (b != null) {
            b.endSnippetSession();
        }
    }

    /** Opens the snippet picker for the active buffer's language (plus global snippets). */
    void showPicker() {
        showPicker(tr("nav.snippets.title"), () -> {});
    }

    private void showPicker(String title, Runnable onCancelled) {
        EditorBuffer b = host.activeBuffer();
        if (b == null) {
            return;
        }
        String language = b.snippetLanguage(b.getLanguage());
        // The picker waits for the language's files when they are not loaded yet (read off the FX thread).
        manager.whenLoaded(language, () -> showPicker(b, language, title, onCancelled));
    }

    private void showPicker(EditorBuffer b, String language, String title, Runnable onCancelled) {
        if (b != host.activeBuffer()) {
            return; // the user moved on while the snippets loaded
        }
        var all = manager.forLanguage(language);
        if (all.isEmpty()) {
            host.setStatus(tr("status.noSnippets"));
            return;
        }
        var area = b.getFocusedArea();
        var sel = area.getSelection();
        if (SurroundSnippets.forSelection(all, area.getText(), sel.getStart(), sel.getEnd())
                .isEmpty()) {
            host.setStatus(tr("status.noSurroundSnippets")); // none would keep the selection
            onCancelled.run();
            return;
        }
        ops.showPicker(title, onCancelled);
    }

    /**
     * Surround With (IntelliJ's Ctrl+Alt+T): the snippets that wrap the selection, or with none, the caret's
     * line — not the whole list, where Enter on the first row replaced the line with {@code main} (AN4).
     */
    void surround() {
        EditorBuffer b = host.activeBuffer();
        if (b == null || !b.isEditable()) {
            return;
        }
        var area = b.getFocusedArea();
        int anchor = area.getAnchor();
        int caret = area.getCaretPosition();
        String text = area.getText();
        var sel = area.getSelection();
        boolean multiLine = sel.getLength() > 0
                && text.substring(sel.getStart(), sel.getEnd()).contains("\n");
        if (sel.getLength() == 0 || multiLine) {
            // the caret's line; a selection over several lines takes the whole lines it touches (AT5)
            int from = sel.getLength() == 0 ? caret : sel.getStart();
            int to = sel.getLength() == 0 ? caret : Math.max(sel.getStart(), sel.getEnd() - 1);
            int ls = text.lastIndexOf('\n', from - 1) + 1;
            int le = text.indexOf('\n', to);
            area.selectRange(ls, le < 0 ? text.length() : le + 1);
        }
        // titled for what it does, and Esc gives back the caret and selection it had
        showPicker(tr("nav.snippets.surroundTitle"), () -> area.selectRange(anchor, caret));
    }

    /** Opens (creating from a template if needed) the user snippet file for the active language. */
    void editUserSnippets() {
        EditorBuffer b = host.activeBuffer();
        String lang = b == null ? "global" : b.getLanguage();
        Path file = manager.userFile(lang);
        // Seeded on the snippet thread (PERF-01, Pauta 6.2.0); opened when that is done.
        manager.later(
                m -> {
                    if (!Files.exists(file)) {
                        Files.createDirectories(file.getParent());
                        Files.writeString(file, USER_SNIPPET_TEMPLATE);
                    }
                },
                failure -> {
                    if (failure != null) {
                        host.setStatus(tr("status.snippetOpenFailed", failure.getMessage()));
                        return;
                    }
                    ops.openPath(file);
                    host.setStatus(tr("status.editingSnippets", lang));
                });
    }

    /** The Reload Snippets command: re-reads everything here and in the other windows, and says what is wrong. */
    void reload() {
        manager.reload();
        // Re-read on the snippet thread; each problem is reported by the listener.
        manager.checkUserFilesLater(problems -> {
            ops.settingsWindow().reloadSnippetsPage();
            ops.broadcast();
            if (problems.isEmpty()) {
                host.setStatus(tr("status.snippetsReloaded"));
            }
        });
    }

    /** Another window changed a user snippet file: this window's cache and Settings page follow, quietly. */
    void changedElsewhere() {
        manager.reload();
        ops.settingsWindow().reloadSnippetsPage();
    }

    /** A file was saved in the editor; when it is a user snippet file its snippets are live at once. */
    void fileSaved(Path file) {
        String language = manager.userFileLanguage(file);
        if (language == null) {
            return;
        }
        manager.reload();
        // Loads the file on the snippet thread; problems are reported by the listener.
        manager.checkUserFilesLater(problems -> {
            ops.settingsWindow().reloadSnippetsPage();
            ops.broadcast();
            if (problems.stream().noneMatch(p -> p.file().equals(manager.userFile(language)))) {
                host.setStatus(tr("status.snippetFileReloaded", file.getFileName()));
            }
        });
    }

    /** Reads the user snippet files off the FX thread once the window is up, so a broken one is known now. */
    void checkUserFilesAtStartup() {
        manager.checkUserFilesLater(problems -> {}); // each problem is reported by the listener
    }

    /** One line for the error channel: the file, what is wrong, and where. No parser internals. */
    static String describe(Problem p) {
        return switch (p.kind()) {
            case BAD_ENTRY -> tr("status.snippetEntryError", p.fileName(), p.entry(), p.line());
            case NOT_AN_OBJECT -> tr("status.snippetFileShapeError", p.fileName());
            case UNREADABLE -> tr("status.snippetFileReadError", p.fileName(), p.detail());
            case NEWER_VERSION ->
                p.detail().isEmpty()
                        ? tr("status.snippetFileNewerErrorNoCopy", p.fileName())
                        : tr("status.snippetFileNewerError", p.fileName(), p.detail());
            case SYNTAX ->
                p.line() > 0
                        ? tr("status.snippetFileSyntaxError", p.fileName(), p.detail(), p.line())
                        : tr("status.snippetFileReadError", p.fileName(), p.detail());
        };
    }
}
