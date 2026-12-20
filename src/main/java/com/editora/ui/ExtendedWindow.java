package com.editora.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import com.editora.base.Os;
import com.editora.editor.UiZoom;

/**
 * The window drawn without a system title bar, with the menu bar in its place
 * ({@link StageStyle#EXTENDED}, JavaFX 27+).
 *
 * <p>{@code EXTENDED} is the reason this is worth doing at all: it drops the title bar while <b>keeping
 * the system window buttons</b>, so none of minimise/maximise/close, drag-to-move, double-click-to-
 * maximise, edge resize or Aero Snap has to be reimplemented — which is what {@code UNDECORATED} would
 * have meant. {@link HeaderBar} reports where those buttons are ({@code leftSystemInset} on macOS,
 * {@code rightSystemInset} on Windows/Linux) and reserves the space itself.
 *
 * <p><b>The default on Windows and Linux</b> (Pauta WIN-03: the family starts with the menu in the title
 * bar; the setting falls back to a decorated window). Never on macOS, where a menu bar drawn inside the
 * window is <em>wrong</em>: the menu belongs to the system bar at the top of the screen.
 */
final class ExtendedWindow {

    private ExtendedWindow() {}

    /**
     * Whether the extended window may be used on this OS: <b>Linux and Windows</b>.
     *
     * <p>macOS is excluded, and not because the API is missing there — it is the one platform where this
     * is the wrong idea. The menu belongs to the system menu bar at the top of the screen, so drawing it
     * inside the window would be a worse window, not a taller-value one.
     *
     * <p>Pure, and takes the OS, so the gate is testable off the platform it gates.
     */
    static boolean supportedOn(Os.Kind os) {
        // Windows, plus Linux and the BSDs, where the desktop draws client-side decorations anyway.
        return os != Os.Kind.MAC;
    }

    /**
     * Whether a window built now should be extended: the user asked for it and the OS allows it.
     * {@code StageStyle.EXTENDED} is a stable API in JavaFX 27, so no preview-feature gate is required.
     */
    static boolean enabled(boolean setting, Os.Kind os) {
        return setting && supportedOn(os);
    }

    /** Puts {@code node} at the right of {@code header} ({@link #header}), where a press is its own, not a drag. */
    static void addRight(Node header, Node node) {
        if (header instanceof HeaderBar bar) {
            HeaderBar.setDragType(node, HeaderDragType.NONE);
            HeaderBar.setAlignment(node, javafx.geometry.Pos.CENTER);
            HeaderBar.setMargin(node, new javafx.geometry.Insets(0, UiZoom.px(8), 0, UiZoom.px(8)));
            bar.setRight(node);
        }
    }

    /**
     * The header that replaces the title bar: the menu bar on the left, the window title in the middle.
     *
     * <p>The title is drawn here because nothing else will — the OS is no longer painting one, and it is
     * the only place the active file's full path appears besides the breadcrumb.
     *
     * <p>The menu bar is marked {@link HeaderDragType#NONE}: a header is draggable by default, and a menu
     * bar that begins a window drag instead of opening its menu is unusable.
     *
     * <p>The title is {@link HeaderDragType#DRAGGABLE_SUBTREE}, not {@code DRAGGABLE}: the latter covers only
     * the label itself, and a press on the words lands on the skin's text node inside it, which then blocks
     * the drag — the window moved from the gaps around the title but not from the title.
     */
    static HeaderBar header(Node menuBar, Stage stage) {
        Label title = new Label();
        title.getStyleClass().add("window-header-title");
        title.textProperty().bind(stage.titleProperty());
        HeaderBar.setDragType(title, HeaderDragType.DRAGGABLE_SUBTREE);
        HeaderBar.setDragType(menuBar, HeaderDragType.NONE);

        HeaderBar header = new HeaderBar();
        header.getStyleClass().add("window-header");
        header.setLeft(menuBar);
        header.setCenter(title);
        // Reserve for the system buttons on whichever side this platform puts them; the unused side
        // reports a zero inset, so asking for both is right rather than merely harmless.
        header.setLeftSystemPadding(true);
        header.setRightSystemPadding(true);
        return header;
    }
}
