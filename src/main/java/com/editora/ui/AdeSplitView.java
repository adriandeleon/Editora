package com.editora.ui;

import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Orientation;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import com.editora.config.AdeWindowState;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's middle column (docs/ade-sessions.md, "Split view"): one side, or two sides by side, each a chat's
 * transcript, end box and composer. One side is focused: what the sidebar opens fills it, and the side panes follow
 * its chat. With two sides, a strip over each names the session it shows and says which is focused by a glyph and a
 * heavier edge, and to a screen reader by a word, never by colour alone (ACC-05, Pauta 6.2.0). The focus moves to a side when anything in it takes the keyboard focus or is
 * clicked. FX thread.
 */
final class AdeSplitView extends StackPane {

    /** Room kept for the divider between the two sides, unzoomed px. */
    private static final double DIVIDER_ROOM = 8;

    private final BorderPane left;
    private final BorderPane right;
    private final VBox leftSide;
    private final VBox rightSide;
    private final Label leftMark = mark();
    private final Label rightMark = mark();
    private final SplitPane split = new SplitPane();
    private final Consumer<BorderPane> focusTo;

    private boolean open;
    private BorderPane focused;
    /** The titles of the sessions the sides show, for their strips; null for an empty side. */
    private @Nullable String leftTitle;

    private @Nullable String rightTitle;
    /** The divider's place, 0–1, kept while the split is closed. */
    private double divider = AdeWindowState.DEFAULT_SPLIT_DIVIDER;

    /** A middle column over {@code left} and {@code right}; {@code focusTo} hears the side the user moves to. */
    AdeSplitView(BorderPane left, BorderPane right, Consumer<BorderPane> focusTo) {
        this.left = left;
        this.right = right;
        this.focusTo = focusTo;
        this.focused = left;
        this.leftSide = side(left, leftMark);
        this.rightSide = side(right, rightMark);
        getStyleClass().add("ade-split");
        split.setOrientation(Orientation.HORIZONTAL);
        split.getStyleClass().add("ade-split-pane");
        getChildren().setAll(leftSide);
        marks();
    }

    private static Label mark() {
        Label l = new Label();
        l.getStyleClass().add("ade-side-mark");
        l.setMaxWidth(Double.MAX_VALUE);
        l.setManaged(false);
        l.setVisible(false);
        return l;
    }

    private VBox side(BorderPane pane, Label mark) {
        VBox box = new VBox(mark, pane);
        VBox.setVgrow(pane, Priority.ALWAYS);
        box.getStyleClass().add("ade-side");
        box.setAccessibleRole(AccessibleRole.PARENT);
        box.setMinWidth(0);
        box.focusWithinProperty().addListener((obs, was, now) -> {
            if (now) {
                focusTo.accept(pane);
            }
        });
        // A click on the transcript's text takes no focus: it still makes its side the focused one.
        box.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> focusTo.accept(pane));
        return box;
    }

    /** Whether two sides show. */
    boolean isOpen() {
        return open;
    }

    /** Shows both sides, the divider where it was. */
    void open() {
        if (open) {
            return;
        }
        open = true;
        // Room for two sides: the window narrows its side pane, then its sidebar, to give it (M6 smoke S2).
        double side = UiZoom.px(AdeWindowState.MIN_SPLIT_SIDE_WIDTH);
        leftSide.setMinWidth(side);
        rightSide.setMinWidth(side);
        setMinWidth(2 * side + UiZoom.px(DIVIDER_ROOM));
        split.getItems().setAll(leftSide, rightSide);
        split.setDividerPositions(divider);
        getChildren().setAll(split);
        marks();
    }

    /** Shows {@code kept}'s side alone. */
    void close(BorderPane kept) {
        if (!open) {
            return;
        }
        divider = divider();
        open = false;
        split.getItems().clear();
        leftSide.setMinWidth(0);
        rightSide.setMinWidth(0);
        setMinWidth(USE_COMPUTED_SIZE);
        focused = kept;
        getChildren().setAll(kept == left ? leftSide : rightSide);
        marks();
    }

    /** The side the sidebar fills now changed to {@code side}. */
    void setFocused(BorderPane side) {
        focused = side;
        marks();
    }

    /**
     * The sides show the sessions titled {@code left} and {@code right} (null: none): their strips name them, not only
     * "Left side" and "Right side" (ADE UI/UX review 2026-12-11, W8). Nothing is drawn again when neither changed.
     */
    void setTitles(@Nullable String left, @Nullable String right) {
        if (java.util.Objects.equals(left, leftTitle) && java.util.Objects.equals(right, rightTitle)) {
            return;
        }
        leftTitle = left;
        rightTitle = right;
        marks();
    }

    /** The divider's place, 0–1 (the last one when closed). */
    double divider() {
        if (open && !split.getDividers().isEmpty()) {
            return split.getDividers().getFirst().getPosition();
        }
        return divider;
    }

    /** Puts the divider at {@code position}, 0–1. */
    void setDivider(double position) {
        divider = position;
        if (open) {
            split.setDividerPositions(position);
        }
    }

    /** Whether the left side is the focused one. */
    boolean leftFocused() {
        return focused == left;
    }

    /** The left side's chat pane. */
    BorderPane left() {
        return left;
    }

    /** The right side's chat pane. */
    BorderPane right() {
        return right;
    }

    /** The sides as regions of the window's region cycle, left first (ACC-06): one while the split is closed. */
    List<Region> sides() {
        if (open) {
            return List.of(leftSide, rightSide);
        }
        return List.of(focused == left ? leftSide : rightSide);
    }

    /** The side box holding {@code pane} (tests and the region cycle). */
    Region sideOf(BorderPane pane) {
        return pane == left ? leftSide : rightSide;
    }

    private void marks() {
        mark(leftSide, leftMark, left, "ade.split.left", leftTitle);
        mark(rightSide, rightMark, right, "ade.split.right", rightTitle);
    }

    private void mark(VBox side, Label label, BorderPane pane, String name, @Nullable String title) {
        boolean on = open && focused == pane;
        label.setManaged(open);
        label.setVisible(open);
        // The session the side shows, after a filled dot on the focused side and a hollow one on the other: not colour
        // alone. A screen reader hears which side it is, and that it is focused, before the title (W8).
        String shows = title == null ? tr("ade.empty.title") : title;
        label.setText(open ? (on ? "● " : "○ ") + shows : "");
        side.getStyleClass().remove("ade-side-focused");
        if (on) {
            side.getStyleClass().add("ade-side-focused");
        }
        String which = on ? tr("ade.split.focused", tr(name)) : tr(name);
        side.setAccessibleText(open ? tr("ade.split.sideShows", which, shows) : tr("ade.transcript.title"));
    }

    /**
     * A session dragged from the sidebar (G11) lands on the side under the scene point: with the split open, the side
     * whose strip or transcript is there; with it closed, the left or the right half of the column, the split opening
     * onto that side. Null outside the column, or on the divider.
     */
    @Nullable
    BorderPane dropSideAt(double sceneX, double sceneY) {
        javafx.geometry.Point2D p = sceneToLocal(sceneX, sceneY);
        if (p == null || !getLayoutBounds().contains(p)) {
            return null;
        }
        if (!open) {
            return p.getX() < getWidth() / 2 ? left : right;
        }
        for (VBox side : List.of(leftSide, rightSide)) {
            javafx.geometry.Bounds b = side.localToScene(side.getLayoutBounds());
            if (b.contains(sceneX, sceneY)) {
                return side == leftSide ? left : right;
            }
        }
        return null;
    }

    /** The highlight over the side a dragged session would land on (G11); off the layout, under the pointer's events. */
    private final Region dropMark = new Region();

    /** Which side {@link #dropMark} covers now; null while none. */
    private @Nullable BorderPane dropShown;

    /**
     * Highlights {@code side} as where a dragged session lands, or clears the highlight ({@code null}): with the split
     * closed, the half of the column it would open onto.
     */
    void showDrop(@Nullable BorderPane side) {
        dropShown = side;
        if (side == null) {
            getChildren().remove(dropMark);
            return;
        }
        if (!dropMark.getStyleClass().contains("ade-drop-target")) {
            dropMark.getStyleClass().add("ade-drop-target");
            dropMark.setManaged(false);
            dropMark.setMouseTransparent(true);
        }
        double x;
        double y;
        double w;
        double h;
        if (open) {
            javafx.geometry.Bounds b =
                    sceneToLocal(sideOf(side).localToScene(sideOf(side).getLayoutBounds()));
            x = b.getMinX();
            y = b.getMinY();
            w = b.getWidth();
            h = b.getHeight();
        } else {
            w = getWidth() / 2;
            x = side == left ? 0 : w;
            y = 0;
            h = getHeight();
        }
        if (!getChildren().contains(dropMark)) {
            getChildren().add(dropMark);
        }
        dropMark.resizeRelocate(x, y, w, h);
    }

    /** The side the drop highlight covers, or null (tests). */
    @Nullable
    BorderPane dropShown() {
        return dropShown;
    }

    /** What the mark over {@code pane} says (tests). */
    String markText(BorderPane pane) {
        return (pane == left ? leftMark : rightMark).getText();
    }
}
