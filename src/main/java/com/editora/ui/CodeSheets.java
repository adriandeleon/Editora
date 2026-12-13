package com.editora.ui;

import java.util.Objects;

import javafx.collections.ObservableList;
import javafx.scene.Scene;

import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

/**
 * The style sheets that colour code in a window that is not an IDE window (the ADE): {@code syntax.css} and the
 * editor theme's own sheet, as the IDE window's scene has them ({@link WindowViewModes#applyEditorTheme}). Without
 * them a token run carried its classes and no colour. FX thread.
 */
public final class CodeSheets {

    /** The scene property holding the editor theme sheet {@link #apply} added, to swap it for the next one. */
    private static final String THEME_KEY = "editora.codeSheets.theme";

    private CodeSheets() {}

    /**
     * Gives {@code scene} {@code syntax.css} (once, after its other sheets) and the sheet of editor theme
     * {@code editorTheme}, in place of the one it had. A theme that did not change touches nothing: a sheet removed
     * and added again makes the whole scene's CSS apply again.
     */
    public static void apply(Scene scene, String editorTheme) {
        ObservableList<String> sheets = scene.getStylesheets();
        String syntax = UiZoom.sheet(
                CodeSheets.class.getResource("/com/editora/styles/syntax.css").toExternalForm());
        if (!sheets.contains(syntax)) {
            sheets.add(syntax);
        }
        String wanted = EditorThemes.stylesheetFor(editorTheme);
        String had = scene.getProperties().get(THEME_KEY) instanceof String s ? s : null;
        if (Objects.equals(wanted, had) && (wanted == null || sheets.contains(wanted))) {
            return;
        }
        if (had != null) {
            sheets.remove(had);
        }
        put(scene, wanted);
        if (wanted != null && !sheets.contains(wanted)) {
            sheets.add(wanted);
        }
    }

    private static void put(Scene scene, @Nullable String sheet) {
        if (sheet == null) {
            scene.getProperties().remove(THEME_KEY);
        } else {
            scene.getProperties().put(THEME_KEY, sheet);
        }
    }
}
