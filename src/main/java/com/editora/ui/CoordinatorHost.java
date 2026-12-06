package com.editora.ui;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.stage.Window;

import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import org.jspecify.annotations.Nullable;

/**
 * The window services a {@link LogViewerCoordinator}-style feature coordinator may need, in one shared
 * interface. {@code MainController} provides a single implementation ({@link WindowServicesHost},
 * delegating to the controller's helpers) and hands the same instance to every coordinator, instead of a
 * bespoke anonymous adapter per feature. Each coordinator uses only the subset of methods it needs.
 *
 * <p>For tests, {@code CoordinatorHostStub} (test sources) is a no-op implementation a fake can extend,
 * overriding just the methods a given coordinator exercises.
 */
interface CoordinatorHost {

    Settings settings();

    /** This window's project scope: the effective value of each project-scopable setting (see ProjectScope). */
    default ProjectScope projectScope() {
        return ProjectScope.NONE;
    }

    /** Editora's configuration folder, where its caches live; null for a host that has none (a test's). */
    default java.nio.file.@Nullable Path configDir() {
        return null;
    }

    /** This window's session state (per-file view choices live here); null for a host that keeps none. */
    default com.editora.config.@Nullable WorkspaceState workspaceState() {
        return null;
    }

    /** Opens {@code buffer} in a new tab of this window and makes it the active one. */
    default void openTab(EditorBuffer buffer) {
        throw new UnsupportedOperationException("this host opens no tabs");
    }

    /** This window's project folder, or null when it has none. */
    default java.nio.file.@Nullable Path projectRoot() {
        return null;
    }

    boolean simpleModeActive();

    /**
     * Re-grays the menu bar's rows for the state as it stands now: told when something a row depends on moved
     * without a tab switch (an AI Action or an agent turn started or ended). The macOS system menu bar does not ask
     * on opening, so without this its Stop would stay grayed through a turn.
     */
    default void refreshMenuEnablement() {}

    /** Whether the app/editor theme is dark (e.g. Mermaid renders a dark diagram to match). */
    boolean appThemeDark();

    /** Applies {@code action} to every open editor buffer (skipping non-buffer/Welcome tabs). */
    void forEachBuffer(Consumer<EditorBuffer> action);

    /** The active editor buffer, or {@code null} for a non-buffer tab. */
    @Nullable
    EditorBuffer activeBuffer();

    /** Whether {@code buffer} is a local-filesystem file (some features can't serve a remote file). */
    boolean isLocalBuffer(EditorBuffer buffer);

    void setStatus(@Nullable String message);

    /** The window's small removals, which Edit: Undo Last Removal takes back (see {@link RemovalUndo}). */
    RemovalUndo removalUndo();

    /** Reports a failure: coloured in the echo line and flagged unread until the message log is opened. */
    void setError(@Nullable String message);

    /**
     * Registers long-running work so the status bar can show it; close the handle when the work ends.
     *
     * <p>Close it on <em>every</em> exit including failure — an operation that errors without closing leaves
     * the indicator claiming work that stopped long ago, which is worse than showing nothing at all.
     */
    AutoCloseable startBackgroundTask(String label);

    long fileSize(Path file);

    String bufferBaseName(EditorBuffer buffer);

    /** Coalesced, off-thread config save (the frequent path). */
    void requestSave();

    /** Durable config save — blocks until written (persists a one-off choice like the last-used browser). */
    void save();

    /** Re-syncs the open Settings window's controls after a setting flips via a palette command. */
    void syncSettingsWindow();

    /** Re-pushes the autocomplete settings to every buffer (a feature gate may have changed). */
    void applyAutocomplete();

    /** (Un)wires the floating preview toggle on a markdown/diagram buffer (preview machinery). */
    void ensurePreviewControls(EditorBuffer buffer);

    /** Restores a buffer's saved preview mode (EDITOR/SPLIT/PREVIEW). */
    void restoreMarkdownMode(EditorBuffer buffer);

    /** Opens {@code url} via the platform's default handler. */
    void openExternalUrl(String url);

    /** Shows the in-scene single-line input prompt (Emacs caret keys installed). */
    void promptText(String title, String label, String initial, Consumer<String> onAccept);

    /**
     * Whether {@code file} is currently open on a language server — which is <b>not</b> the same as being
     * open in a tab. A background tab's server start is deferred, so a file can be visibly open and still
     * unknown to jdtls. Default false: only the real window answers this.
     */
    default boolean isLspManaged(Path file) {
        return false;
    }

    OverlayHost overlayHost();

    Window window();
}
