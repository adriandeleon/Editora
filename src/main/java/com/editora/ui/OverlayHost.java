package com.editora.ui;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

/**
 * A single, shared in-scene overlay host that shows one "card" node at a time, centered near the top of
 * the main window over a dim, click-to-dismiss backdrop. This replaces the per-component
 * {@link javafx.stage.Popup}s used by the command palette, file finder, switcher, branch popup, quick-open
 * pickers, etc. — a {@code Popup} is a separate native window that on Windows doesn't reliably take OS
 * keyboard focus ({@code requestFocus()} orphans focus and the keyboard goes dead). Living in the one main
 * scene, focus works on every platform (the find bar does the same).
 *
 * <p>One instance is owned by {@code MainController} and installed into the scene-root {@code StackPane}.
 * Each component supplies its content node + an {@code onShown} hook (to focus its input) and an
 * {@code onHidden} hook (to flip its own "showing" flag); the host owns the backdrop, focus capture and
 * restore, {@code Esc}/{@code C-g} dismissal, and a {@link #justHidden()} guard for click-to-toggle.
 */
public final class OverlayHost {

    private final Region backdrop = new Region();
    private final StackPane overlayRoot = new StackPane(backdrop);
    private final BooleanProperty showing = new SimpleBooleanProperty(false);

    /** Whether the last Tab pressed in the overlay was Shift+Tab — which end a wrap-around lands on. */
    private boolean tabBackward;

    /**
     * Keeps keyboard focus inside the card while the overlay is up. The scrim only blocks the mouse: Tab past
     * the card's last control (or Shift+Tab before its first) used to hand focus to the editor or a tool
     * window behind it, where typing then edited a document the user could not see was focused. A focus
     * listener rather than a Tab key handler, so cards that use Tab themselves (the file finder completes a
     * path with it, a multi-line field inserts one) are unaffected, and arrow-key traversal is covered too.
     */
    private final ChangeListener<Node> focusTrap = (obs, was, now) -> {
        if (showing.get() && now != null && !isInOverlay(now)) {
            Platform.runLater(this::reclaimFocus); // not re-entrantly, inside the focus change itself
        }
    };

    private @Nullable Node previousFocus;
    private @Nullable Runnable onHidden;
    private long lastHiddenAt;

    public OverlayHost() {
        backdrop.getStyleClass().add("overlay-backdrop");
        // Pick across the full bounds even when the fill is (near-)transparent. A Region with a transparent
        // background is otherwise not pickable, so an outside click would pass straight through instead of
        // being caught here to dismiss the overlay. (Only pickable while the overlay is visible — it's
        // setVisible(false) when hidden, so the editor stays fully interactive.)
        backdrop.setPickOnBounds(true);
        // Dismiss on PRESS (not CLICK) and consume it: a click is press+release, so consuming the press
        // means the gesture that closes the overlay can't also reach the node behind it. In particular,
        // re-pressing the same status-bar segment that opened an anchored popup closes it cleanly — the
        // press is swallowed here, so the segment's own toggle handler never fires to reopen it.
        backdrop.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            hide();
            e.consume();
        });
        overlayRoot.setVisible(false); // hidden ⇒ not painted and not pickable, so the editor stays usable
        // Esc / the keymap's cancel chord (C-g in the Emacs keymap) dismiss the overlay (the card's own
        // handlers run after this capturing filter for their action keys: Enter, arrows, C-n/C-p). The
        // cancel chord reaches us because the card sets editora.ownsKeys, so the global KeyDispatcher
        // leaves edit.cancel to the focused overlay.
        overlayRoot.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (PickerKeys.isCancel(e)) {
                hide();
                e.consume();
            } else if (e.getCode() == KeyCode.TAB) {
                tabBackward = e.isShiftDown(); // not consumed: the card may use Tab itself (see focusTrap)
            }
        });
        overlayRoot.sceneProperty().addListener((obs, was, now) -> {
            if (was != null) {
                was.focusOwnerProperty().removeListener(focusTrap);
            }
            if (now != null) {
                now.focusOwnerProperty().addListener(focusTrap);
            }
        });
    }

    /** Whether {@code node} is part of the card this host is showing (or of its backdrop). */
    public boolean contains(Node node) {
        return isInOverlay(node);
    }

    private boolean isInOverlay(Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == overlayRoot) {
                return true;
            }
        }
        return false;
    }

    private void reclaimFocus() {
        Scene scene = overlayRoot.getScene();
        if (!showing.get() || scene == null || overlayRoot.getChildren().size() < 2) {
            return;
        }
        Node owner = scene.getFocusOwner();
        if (owner != null && isInOverlay(owner)) {
            return; // something already brought it back
        }
        Node target = edgeFocusable(overlayRoot.getChildren().get(1), tabBackward);
        if (target != null) {
            target.requestFocus();
        }
    }

    /** The first (or, with {@code last}, the last) control in {@code node}'s subtree that Tab would stop on. */
    static @Nullable Node edgeFocusable(Node node, boolean last) {
        if (!node.isVisible() || node.isDisabled()) {
            return null;
        }
        if (node.isFocusTraversable()) {
            return node;
        }
        if (node instanceof Parent parent) {
            var children = parent.getChildrenUnmodifiable();
            for (int i = 0; i < children.size(); i++) {
                Node found = edgeFocusable(children.get(last ? children.size() - 1 - i : i), last);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** Adds the overlay to the scene-root StackPane (hidden). Call once, after the scene exists. */
    public void install(StackPane sceneRoot) {
        sceneRoot.getChildren().add(overlayRoot);
    }

    /**
     * Shows {@code content} centered near the top over the backdrop (no anchor).
     *
     * @param content  the card node (should set the {@code editora.ownsKeys} property so its nav chords
     *                 aren't hijacked by the global dispatcher)
     * @param onShown  run after the overlay is laid out — typically {@code input.requestFocus()}
     * @param onHidden run when the overlay is dismissed — typically the component clearing its own flag
     */
    public void show(Node content, Runnable onShown, Runnable onHidden) {
        show(content, null, false, false, onShown, onHidden);
    }

    /** Shows {@code content} with no anchor, either centered near the top (default) or in the middle of
     *  the overlay ({@code centered}). */
    public void show(Node content, boolean centered, Runnable onShown, Runnable onHidden) {
        show(content, null, centered, false, onShown, onHidden);
    }

    /** Anchored variant, positioned <em>above</em> {@code anchor} (e.g. a status-bar segment, so the
     *  dropdown "drops" from it); never centered. */
    public void show(Node content, Node anchor, Runnable onShown, Runnable onHidden) {
        show(content, anchor, false, false, onShown, onHidden);
    }

    /** Anchored variant, positioned <em>below</em> {@code anchor} instead — for a top-of-window anchor
     *  (e.g. a toolbar button), where growing "above" would push the card off the top of the window. */
    public void showBelow(Node content, Node anchor, Runnable onShown, Runnable onHidden) {
        show(content, anchor, false, true, onShown, onHidden);
    }

    /**
     * Shows {@code content} as an overlay. When {@code anchor} is non-null the card is positioned just
     * above (default) or, when {@code below} is set, just below that node; otherwise it is centered near
     * the top like the command palette, or in the vertical middle when {@code centered}.
     */
    private void show(
            Node content, @Nullable Node anchor, boolean centered, boolean below, Runnable onShown, Runnable onHidden) {
        Runnable position = anchor == null
                ? null
                : below ? () -> positionBelow(content, anchor) : () -> positionAbove(content, anchor);
        show(content, position, centered, onShown, onHidden);
    }

    /**
     * Shows {@code content} at a point of the scene rather than at a node — for a card that belongs to a
     * line of text. Its top-left goes to ({@code sceneX}, {@code belowY}); when it would not fit between
     * there and the bottom of the window its bottom edge goes to {@code aboveY} instead, so it never covers
     * the line it is about.
     */
    public void showAt(Node content, double sceneX, double belowY, double aboveY, Runnable onShown, Runnable onHidden) {
        show(content, () -> positionAt(content, sceneX, belowY, aboveY), false, onShown, onHidden);
    }

    private void positionAt(Node content, double sceneX, double belowY, double aboveY) {
        Point2D below = overlayRoot.sceneToLocal(sceneX, belowY);
        Point2D above = overlayRoot.sceneToLocal(sceneX, aboveY);
        double height = content.prefHeight(-1);
        double left = clampLeft(below.getX(), contentWidth(content), overlayRoot.getWidth());
        double gap = UiZoom.px(2);
        if (goesBelow(below.getY(), above.getY(), height, overlayRoot.getHeight())) {
            StackPane.setAlignment(content, Pos.TOP_LEFT);
            StackPane.setMargin(content, new Insets(Math.max(UiZoom.px(4), below.getY() + gap), 0, 0, left));
        } else {
            StackPane.setAlignment(content, Pos.BOTTOM_LEFT);
            StackPane.setMargin(
                    content,
                    new Insets(0, 0, Math.max(UiZoom.px(4), overlayRoot.getHeight() - above.getY() + gap), left));
        }
    }

    /**
     * Whether a card {@code height} tall goes below {@code belowY} rather than above {@code aboveY}: below
     * when it fits there, and also when it fits on neither side (its top stays on screen that way). Pure.
     */
    static boolean goesBelow(double belowY, double aboveY, double height, double overlayHeight) {
        double edge = UiZoom.px(6);
        return belowY + height <= overlayHeight - edge || aboveY - height < edge;
    }

    private void show(
            Node content, @Nullable Runnable position, boolean centered, Runnable onShown, Runnable onHidden) {
        // Replacing one overlay with another (e.g. palette → file finder): clear the previous component's
        // flag, but keep the original focus owner so dismissal returns to the editor, not the prior card.
        if (showing.get()) {
            runHidden();
        } else {
            previousFocus = overlayRoot.getScene() == null
                    ? null
                    : overlayRoot.getScene().getFocusOwner();
        }
        this.onHidden = onHidden;
        if (overlayRoot.getChildren().size() > 1) {
            overlayRoot.getChildren().remove(1, overlayRoot.getChildren().size());
        }
        content.setTranslateX(0);
        content.setTranslateY(0);
        if (position == null) {
            StackPane.setAlignment(content, centered ? Pos.CENTER : Pos.TOP_CENTER);
            StackPane.setMargin(content, centered ? Insets.EMPTY : UiZoom.insets(90, 0, 0, 0));
        }
        overlayRoot.getChildren().add(content);
        overlayRoot.setVisible(true);
        overlayRoot.toFront();
        showing.set(true);
        if (position != null) {
            // Force a CSS + layout pass so overlayRoot has its real height now (the card may be added this
            // pulse), then anchor the card. Above-anchoring pins the card's *bottom* via bottom-alignment +
            // a bottom margin rather than computing its top from a measured height: the message-log
            // ListView sizes its cells across several pulses, so a height-based position would land short
            // on the first show and clip the footer. With the bottom pinned, the layout engine grows the
            // card upward from a fixed bottom edge at its natural height — correct on the first show, no
            // measuring. Below-anchoring is the mirror image, pinned from the top instead.
            overlayRoot.applyCss();
            overlayRoot.layout();
            position.run();
            Platform.runLater(position); // re-pin after anchor bounds settle
        }
        if (onShown != null) {
            Platform.runLater(onShown); // after layout, so getCharacterBoundsOnScreen / focus work
        }
    }

    /** Pins {@code content}'s bottom-left just above {@code anchor} (scene coordinates) using StackPane
     *  bottom-alignment + margins, so the card's measured height is irrelevant. */
    private void positionAbove(Node content, Node anchor) {
        if (anchor.getScene() == null) {
            return;
        }
        Bounds a = anchor.localToScene(anchor.getBoundsInLocal());
        double gap = UiZoom.px(4);
        double left = clampLeft(a.getMinX(), contentWidth(content), overlayRoot.getWidth());
        // BOTTOM_LEFT: a bottom margin of M places the card's bottom edge M above the overlay's bottom.
        // We want the card's bottom at the anchor's top minus a small gap, so M = overlayH - anchorTop + gap.
        double bottomMargin = Math.max(UiZoom.px(4), overlayRoot.getHeight() - a.getMinY() + gap);
        StackPane.setAlignment(content, Pos.BOTTOM_LEFT);
        StackPane.setMargin(content, new Insets(0, 0, bottomMargin, left));
    }

    /** Pins {@code content}'s top-left just below {@code anchor} (scene coordinates) using StackPane
     *  top-alignment + margins — the mirror image of {@link #positionAbove}, for a top-of-window anchor
     *  like a toolbar button, so the card "drops" from it like a menu instead of growing upward off-screen. */
    private void positionBelow(Node content, Node anchor) {
        if (anchor.getScene() == null) {
            return;
        }
        Bounds a = anchor.localToScene(anchor.getBoundsInLocal());
        double gap = UiZoom.px(4);
        double left = clampLeft(a.getMinX(), contentWidth(content), overlayRoot.getWidth());
        double topMargin = Math.max(UiZoom.px(4), a.getMaxY() + gap);
        StackPane.setAlignment(content, Pos.TOP_LEFT);
        StackPane.setMargin(content, new Insets(topMargin, 0, 0, left));
    }

    private static double contentWidth(Node content) {
        double width = content.getLayoutBounds().getWidth();
        if (width <= 0 && content instanceof Region region) {
            width = region.prefWidth(-1);
        }
        return width;
    }

    /** Keep anchored cards inside the overlay when their anchor is near either horizontal edge. */
    static double clampLeft(double requestedLeft, double cardWidth, double overlayWidth) {
        double inset = UiZoom.px(4);
        double rightmostLeft = overlayWidth - cardWidth - inset;
        return Math.max(inset, Math.min(requestedLeft, rightmostLeft));
    }

    public void hide() {
        if (!showing.get()) {
            return;
        }
        overlayRoot.setVisible(false);
        if (overlayRoot.getChildren().size() > 1) {
            overlayRoot.getChildren().remove(1, overlayRoot.getChildren().size());
        }
        showing.set(false);
        lastHiddenAt = System.currentTimeMillis();
        runHidden();
        if (previousFocus != null) {
            previousFocus.requestFocus(); // return typing to the editor
            previousFocus = null;
        }
    }

    private void runHidden() {
        Runnable h = onHidden;
        onHidden = null;
        if (h != null) {
            h.run();
        }
    }

    public boolean isShowing() {
        return showing.get();
    }

    /** True if the overlay hid within the last 250 ms — lets a status-bar click that auto-... er, that
     *  closed it act as a clean toggle (the click that dismisses via backdrop also re-fires the opener). */
    public boolean justHidden() {
        return System.currentTimeMillis() - lastHiddenAt < 250;
    }

    public BooleanProperty showingProperty() {
        return showing;
    }
}
