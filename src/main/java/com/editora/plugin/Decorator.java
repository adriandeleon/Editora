package com.editora.plugin;

/**
 * Decorates files from a plugin's own code (plugin API level 2): colours text, washes ranges, reports problems,
 * and adds inline notes and gutter marks. Registered with {@link PluginContext#registerDecorator}; Editora asks it
 * about each file of its window that it {@linkplain #appliesTo applies to} when the file is shown and after edits
 * settle, and draws the answer until the next one. The plugin never tracks edits: an answer for text that has
 * changed since is dropped, and the decorations already drawn follow the text until a fresh answer lands.
 *
 * <p>Plugins implement this type, so it only ever gains {@code default} methods.
 */
public interface Decorator {

    /**
     * Whether to decorate this file at all. Called on the JavaFX application thread, so it must be cheap (look at
     * the language id or the file name). Default: every file.
     */
    default boolean appliesTo(DocumentInfo doc) {
        return true;
    }

    /**
     * The decorations of {@code doc}, worked out from scratch. Called off the JavaFX application thread, at most
     * once at a time per file; a pass for a newer text cancels this one ({@link DocumentSnapshot#cancelled}), and
     * its answer is then dropped, so a long pass should look at {@code cancelled()} now and then. Return {@link
     * Decorations#none()} to draw nothing. An exception is reported with the plugin's name.
     */
    Decorations decorate(DocumentSnapshot doc);

    /**
     * A gutter mark or inline note that has a {@code key} was clicked, on {@code line} (0-based) as the file is
     * now. Called on the JavaFX application thread. Default: nothing.
     */
    default void clicked(DocumentInfo doc, String key, int line) {}
}
