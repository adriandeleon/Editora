package com.editora.plugin;

import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.scene.Node;
import javafx.scene.layout.Region;

import org.jspecify.annotations.Nullable;

/**
 * The capability surface handed to a {@link Plugin#start(PluginContext)}. A fresh context is created
 * <em>per window</em> (Editora is multi-window), so commands and tool-window content nodes a plugin
 * registers belong to that window — a plugin's {@code start} runs once for each open window.
 *
 * <p>Everything registered here lives only for the session; toggling a plugin (or the master "Enable
 * plugins" setting) takes effect on the next app launch.
 *
 * <p><b>Threads.</b> Call these methods on the JavaFX application thread. From another thread, the methods that
 * change something ({@code register…}, {@code bindKey}, {@code add…}, {@link #setStatus}, {@link #openUrl}) are
 * handed to the FX thread and run later; {@link #activeEditor()} throws {@link IllegalStateException}.
 *
 * <p><b>Ids.</b> Command and tool-window ids are always namespaced {@code plugin.<pluginId>.<id>}, dotted or
 * not, so a plugin cannot replace a built-in or another plugin's command. A chord or a status segment may
 * target a built-in: a bare id there is the plugin's own command, a dotted one is used as written.
 */
public interface PluginContext {

    /**
     * Registers a palette command, namespaced {@code plugin.<pluginId>.<id>}. A blank {@code title} shows as
     * "&lt;plugin name&gt;: &lt;id&gt;". An action that throws is reported to the user with the plugin's name.
     */
    void registerCommand(String id, String title, Runnable action);

    /**
     * Binds a chord (e.g. {@code "C-c x"}) to a command id: a bare id is this plugin's own command, a dotted one
     * a built-in's. Kept when the keymap is rebuilt (a keymap switch, a key-binding edit); the user's own
     * bindings still win. Taking a chord another command had is named in the Message Log.
     */
    void bindKey(String chord, String commandId);

    /**
     * Registers a dockable tool window with the given content node + a toggle command id, using the default
     * plugin (jigsaw) stripe icon. Equivalent to {@link #registerToolWindow(String, String, ToolWindowSide,
     * Region, String, Supplier)} with a {@code null} icon. The stripe is gated on an open editor buffer
     * ({@code needsBuffer = true}); use {@link #registerToolWindow(String, String, ToolWindowSide, Region,
     * String, Supplier, boolean)} to opt out.
     */
    default void registerToolWindow(
            String id, String title, ToolWindowSide side, Region content, @Nullable String commandId) {
        registerToolWindow(id, title, side, content, commandId, null);
    }

    /**
     * Registers a dockable tool window with a custom stripe icon. {@code icon} is a supplier of a fresh JavaFX
     * node for the tool-window stripe button — typically a {@link javafx.scene.shape.SVGPath} carrying the
     * {@code toolbar-icon} style class (which the app theme colors for light/dark). It is invoked per window
     * and per repaint, so it <em>must</em> return a new node each call (a node can have only one parent). A
     * {@code null} supplier, or one that returns {@code null}, falls back to the default plugin (jigsaw) icon.
     * The stripe is gated on an open editor buffer ({@code needsBuffer = true}); use
     * {@link #registerToolWindow(String, String, ToolWindowSide, Region, String, Supplier, boolean)} to opt out.
     */
    default void registerToolWindow(
            String id,
            String title,
            ToolWindowSide side,
            Region content,
            @Nullable String commandId,
            @Nullable Supplier<Node> icon) {
        registerToolWindow(id, title, side, content, commandId, icon, true);
    }

    /**
     * Full form. The tool window registers its own toggle command, {@code commandId} in this plugin's namespace;
     * {@code null} or blank uses {@code id}. Do not register a command of your own under that id: the toggle
     * replaces it.
     *
     * <p>{@code needsBuffer} controls whether the tool window's stripe button is gated on an open
     * editor buffer:
     *
     * <ul>
     *   <li>{@code true} (the default of the other overloads) — the tool window acts on the active editor, so
     *       its stripe is hidden on a non-buffer tab (e.g. the Welcome page), matching the built-in
     *       Structure / File-Info / TODO windows.
     *   <li>{@code false} — a self-contained tool window (a scratchpad, a calculator, a color picker, …) that
     *       should stay available regardless of the active tab.
     * </ul>
     */
    void registerToolWindow(
            String id,
            String title,
            ToolWindowSide side,
            Region content,
            @Nullable String commandId,
            @Nullable Supplier<Node> icon,
            boolean needsBuffer);

    /** Adds an item to the editor's right-click menu; the action receives the {@link ActiveEditor}. */
    void addEditorMenuItem(String label, Consumer<ActiveEditor> action);

    /**
     * Adds a clickable status-bar segment that runs {@code commandId} when clicked (a bare id is this plugin's
     * own command, a dotted one a built-in's); {@code null} or blank: a label that runs nothing.
     */
    void addStatusBarSegment(String label, @Nullable String commandId);

    /**
     * A facade over the buffer that is active in this window <em>now</em>. It stays bound to that buffer: keep
     * it across a worker thread and the result lands in the file the work started on, never in whatever tab is
     * in front by then; once that buffer is closed it reads as empty and ignores writes. Call it again for the
     * current tab. On the FX thread only.
     */
    ActiveEditor activeEditor();

    /** This plugin's install directory ({@code <configDir>/plugins/<id>/}). */
    Path pluginDir();

    /** A writable per-plugin data directory ({@code <configDir>/plugins/<id>/data/}), created on demand. */
    Path dataDir();

    /** Editora's config directory ({@code ~/.editora} or {@code ~/.editora-dev}). */
    Path configDir();

    /** Writes a message to the app's application log (visible via View: Application Log). */
    void log(String message);

    /** Shows a transient message in the status-bar echo area. */
    void setStatus(String message);

    /** Opens a web URL in the user's default browser (e.g. for an "open on GitHub" action). */
    void openUrl(String url);

    /**
     * Registers a {@link Decorator} for this window's files (plugin API level 2): it colours text, washes ranges,
     * reports problems, and adds inline notes and gutter marks, from the plugin's own code. Editora asks it about
     * each file it {@linkplain Decorator#appliesTo applies to} when the file is shown and after edits settle, off the
     * FX thread, and draws the answer. {@code id} is namespaced {@code plugin.<pluginId>.<id>}; registering the same
     * id again replaces the decorator. The handle asks for a fresh pass, or removes it. Any thread.
     *
     * <p>The default does nothing: it is there for a stand-in context a plugin's own tests may build.
     */
    default DecoratorHandle registerDecorator(String id, Decorator decorator) {
        return new DecoratorHandle() {
            @Override
            public void refresh() {}

            @Override
            public void refresh(java.nio.file.Path file) {}

            @Override
            public void remove() {}
        };
    }
}
