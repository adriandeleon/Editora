package com.editora.ui;

import java.util.Map;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;
import javafx.stage.Window;

import com.editora.command.KeyDispatcher;
import com.editora.editor.PopupSheets;
import com.editora.editor.UiZoom;
import com.editora.editor.markdown.CodeFences;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * The LSP hover card's size and keys ({@link LspCoordinator}'s Show Documentation): as wide as its code needs, no
 * taller than part of the window, and scrolled from the keyboard. bash-language-server answers a command's hover
 * with its whole man page (8 KB for {@code ls}), which could be read only with the mouse wheel, its lines cut at
 * the card's right edge.
 */
final class HoverCard {

    /** How far the settled scroll may sit from where the card was shown, in pixels, and still count as still. */
    private static final double SCROLLED = 0.5;

    private HoverCard() {}

    /** Average advance of the hover's code font, per character (a slight over-estimate is harmless). */
    static final double CODE_CHAR_WIDTH = 8.4;

    /** Code-block chrome inside the hover: block padding, the scroll pane's inner padding, the scroll bar. */
    static final double CODE_CHROME = 72;

    /** Widest a hover popup's text column gets. */
    static final double MAX_WIDTH = 560;

    /** How far below the mouse pointer a popup shown for it starts. */
    static final double MOUSE_GAP = 16;

    /** A man page's width: man lays its text out for 80 columns. */
    static final int MAN_COLUMNS = 80;

    /** Widest a card holding a man page gets: its 80 columns, so no line is cut at the right. */
    static final double MAN_MAX_WIDTH = MAN_COLUMNS * CODE_CHAR_WIDTH + CODE_CHROME;

    /**
     * Pure: the text-column width a hover needs to show its fenced code without a sideways scroll — the longest code
     * line in characters — clamped to {@link #maxWidth}; 0 without a code block.
     */
    static double codeWidth(String markdown) {
        int longest = CodeFences.longestLine(markdown);
        return longest == 0 ? 0 : Math.min(maxWidth(markdown), longest * CODE_CHAR_WIDTH + CODE_CHROME);
    }

    /**
     * Pure: the widest the card for {@code markdown} gets: {@link #MAX_WIDTH}, or a man page's 80 columns when it holds
     * one (a {@code ```man} fence, as bash-language-server sends a command's documentation).
     */
    static double maxWidth(String markdown) {
        return markdown != null && markdown.matches("(?s).*(^|\\R)\\s*```\\s*man\\s*(\\R.*|$)")
                ? MAN_MAX_WIDTH
                : MAX_WIDTH;
    }

    /** The tallest a hover popup gets in a window {@code windowHeight} tall: part of it, within fixed bounds. */
    static double maxHeight(double windowHeight) {
        double share = windowHeight > 0 ? windowHeight * 0.45 : 400;
        return Math.max(160, Math.min(480, share));
    }

    static double maxHeight(CodeArea area) {
        Window w = area.getScene() == null ? null : area.getScene().getWindow();
        return maxHeight(w == null ? 0 : w.getHeight());
    }

    /**
     * The chords the card takes from the keymap while it is up ({@code KeyDispatcher.OWNED_CHORDS}): Emacs's page
     * keys scroll the card instead of the editor. Only while the keymap binds them to paging, so IntelliJ's
     * {@code C-v} stays Paste (and, moving the caret, closes the card).
     */
    static final Map<String, String> SCROLL_CHORDS = Map.of("C-v", "nav.pageDown", "M-v", "nav.pageUp");

    /** What one press does to the card: close it, scroll it a page, or nothing (the key is the editor's). */
    enum Key {
        CLOSE,
        PAGE_DOWN,
        PAGE_UP,
        NONE
    }

    /** Pure: what {@code code} with these modifiers does while the card is up. */
    static Key keyFor(KeyCode code, boolean control, boolean alt, boolean meta, boolean shift) {
        boolean plain = !control && !alt && !meta && !shift;
        if (code == KeyCode.ESCAPE && plain) {
            return Key.CLOSE;
        }
        if (code == KeyCode.PAGE_DOWN && plain || code == KeyCode.V && control && !alt && !meta && !shift) {
            return Key.PAGE_DOWN;
        }
        if (code == KeyCode.PAGE_UP && plain || code == KeyCode.V && alt && !control && !meta && !shift) {
            return Key.PAGE_UP;
        }
        return Key.NONE;
    }

    /**
     * The key filter for {@code area} while the card shows: Escape closes it ({@code close}), Page Down/Up (and
     * Emacs's {@code C-v}/{@code M-v}, handed over through {@link #SCROLL_CHORDS}) scroll {@code scroll} by a page.
     */
    static EventHandler<KeyEvent> keys(ScrollPane scroll, Runnable close) {
        return ev -> {
            switch (keyFor(ev.getCode(), ev.isControlDown(), ev.isAltDown(), ev.isMetaDown(), ev.isShiftDown())) {
                case CLOSE -> close.run();
                case PAGE_DOWN -> page(scroll, 1);
                case PAGE_UP -> page(scroll, -1);
                case NONE -> {
                    return;
                }
            }
            ev.consume();
        };
    }

    /** Scrolls {@code scroll} by most of its visible height, {@code direction} 1 down, -1 up. */
    static void page(ScrollPane scroll, int direction) {
        double content = scroll.getContent() == null
                ? 0
                : scroll.getContent().getLayoutBounds().getHeight();
        double view = scroll.getViewportBounds().getHeight();
        double range = content - view;
        if (range <= 0) {
            return;
        }
        double step = (view * 0.9) / range * (scroll.getVmax() - scroll.getVmin());
        scroll.setVvalue(Math.max(scroll.getVmin(), Math.min(scroll.getVmax(), scroll.getVvalue() + direction * step)));
    }

    /**
     * Shows {@code content} — the hover's rendered {@code markdown} — in a dismissable popup at {@code area}'s caret:
     * in a scroll pane no taller than part of the window, as wide as its code needs, closed on Escape, a click
     * elsewhere, caret movement or scrolling, paged with Page Down/Up. {@code onHidden} runs once it closes. The
     * editor's Show Documentation and a Project Map card's Quick Documentation both show it.
     */
    static Popup show(CodeArea area, Node content, String markdown, Runnable onHidden) {
        return show(area, content, markdown, onHidden, null);
    }

    /**
     * As {@link #show(CodeArea, javafx.scene.Node, String, Runnable)}, under the screen point {@code mouse} rather
     * than at the caret when it is given (the mouse resting on a Project Map card's text).
     */
    static Popup show(
            CodeArea area, Node content, String markdown, Runnable onHidden, javafx.geometry.@Nullable Point2D mouse) {
        return show(area, content, markdown, onHidden, mouse, null);
    }

    /**
     * As {@link #show(CodeArea, Node, String, Runnable, javafx.geometry.Point2D)}, with {@code footer} — when given —
     * under the scrolled content, always in sight (a Project Map card's Keep as Card).
     */
    static Popup show(
            CodeArea area,
            Node content,
            String markdown,
            Runnable onHidden,
            javafx.geometry.@Nullable Point2D mouse,
            @Nullable Node footer) {
        settle(area);
        // In a scroll pane no taller than part of the window: a command's hover from bash-language-server is
        // its whole man page (8 KB for `ls`), which made a popup thousands of pixels tall with most of it
        // off screen and out of reach.
        ScrollPane scroll = new ScrollPane(content);
        scroll.getStyleClass().add("lsp-hover-scroll");
        scroll.setFitToWidth(true); // prose wraps at the popup's width; code blocks scroll sideways themselves
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setFocusTraversable(false);
        scroll.setMaxWidth(maxWidth(markdown)); // a man page's 80 columns uncut
        scroll.setMaxHeight(maxHeight(area));
        // Wide enough for the signature: the popup sized itself to the docstring's prose, so Pyright's
        // `def helper(` block scrolled sideways under its own language tag.
        scroll.setMinWidth(codeWidth(markdown));
        VBox box = new VBox(scroll);
        if (footer != null) {
            box.getChildren().add(footer);
        }
        box.getStyleClass().add("lsp-hover-popup");
        box.setMaxWidth(maxWidth(markdown));
        box.getStylesheets()
                .addAll(
                        UiZoom.sheet(HoverCard.class
                                .getResource("/com/editora/styles/app.css")
                                .toExternalForm()),
                        UiZoom.sheet(HoverCard.class
                                .getResource("/com/editora/styles/syntax.css")
                                .toExternalForm()));
        PopupSheets.followOwnerTheme(
                box, area.getScene() == null ? null : area.getScene().getWindow());

        Popup popup = new Popup();
        popup.setAutoHide(true); // click outside / focus loss dismisses it
        popup.setConsumeAutoHidingEvents(false);
        // Escape is the key filter's below, which closes the card and consumes the key: the popup's own hide on
        // Escape let the key go on, so a Map card under it closed with it.
        popup.setHideOnEscape(false);
        popup.getContent().add(box);

        // Dismiss on Escape, caret movement, or scroll, page with Page Down/Up (and Emacs's C-v/M-v, which the
        // keymap hands over while it shows: C7) — all detached again when the popup hides.
        EventHandler<KeyEvent> esc = keys(scroll, popup::hide);
        ChangeListener<Object> dismiss = (o, a, b) -> popup.hide();
        ChangeListener<Double> scrolled = closeOnceScrolled(area, popup);
        boolean ownChords = area.getProperties().putIfAbsent(KeyDispatcher.OWNED_CHORDS, SCROLL_CHORDS) == null;
        area.addEventFilter(KeyEvent.KEY_PRESSED, esc);
        area.caretPositionProperty().addListener(dismiss);
        area.estimatedScrollYProperty().addListener(scrolled);
        popup.setOnHidden(ev -> {
            area.removeEventFilter(KeyEvent.KEY_PRESSED, esc);
            if (ownChords) {
                area.getProperties().remove(KeyDispatcher.OWNED_CHORDS, SCROLL_CHORDS);
            }
            area.caretPositionProperty().removeListener(dismiss);
            area.estimatedScrollYProperty().removeListener(scrolled);
            onHidden.run();
        });

        if (mouse == null) {
            LspPopups.showAtCaret(popup, area);
        } else {
            popup.show(area, mouse.getX(), mouse.getY() + MOUSE_GAP); // below the pointer, not under it
        }
        scroll.setVvalue(0); // from its first line, whatever layout scrolled to
        return popup;
    }

    /**
     * Lays out {@code area}'s whole scene as the next pulse would, so the card is placed at, and measures scrolling
     * from, where the text really is. A file shown and scrolled to a line a moment ago may have had no pulse yet: the
     * area then has no height, its caret no bounds (the card went to the screen's corner) and its scroll is the one
     * for that empty view, which the first pulse corrected and the card took for a scroll and closed. Laying out the
     * area alone is not enough, as its size comes from its parents.
     */
    private static void settle(CodeArea area) {
        if (area.getScene() != null) {
            Parent root = area.getScene().getRoot();
            root.applyCss();
            root.layout();
        }
    }

    /**
     * A listener on {@code area}'s scroll estimate that closes {@code popup} once the view has scrolled: where the
     * estimate settles, a turn later, not each value on the way. Restyling the text (every highlighting pass)
     * rebuilds the restyled cells, and the virtual flow's estimate swings a line away and back
     * inside that update and again in the next layout pass while nothing on screen moves (measured 0 → 18 → 0 →
     * -18 → 0 on a five-line file). Closing on any change closed the card under the first highlighting pass: Show
     * Problem at Caret just after a file opened flashed the whole message and took it away.
     */
    static ChangeListener<Double> closeOnceScrolled(CodeArea area, PopupWindow popup) {
        double shownAt = scrollY(area);
        boolean[] pending = {false};
        return (o, was, now) -> {
            if (pending[0]) {
                return;
            }
            pending[0] = true;
            Platform.runLater(() -> {
                pending[0] = false;
                if (popup.isShowing() && Math.abs(scrollY(area) - shownAt) > SCROLLED) {
                    popup.hide();
                }
            });
        };
    }

    private static double scrollY(CodeArea area) {
        Double y = area.estimatedScrollYProperty().getValue();
        return y == null ? 0 : y;
    }
}
