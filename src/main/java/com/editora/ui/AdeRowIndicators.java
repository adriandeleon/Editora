package com.editora.ui;

import java.util.Locale;
import java.util.function.Consumer;

import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A chat row's trailing cluster in the ADE sidebar (docs/ade-sessions.md, "The row's indicators"), as Claude Code
 * Desktop draws it: the pull request's icon, coloured and shaped by its state, with a check badge when the chat is
 * ready to merge; then a dot for unread, working, waiting on you or failed. Under the pointer a "…" button takes the
 * dot's place and opens the row's menu. The cluster has a fixed width, so the titles before it line up and end in
 * "…" before it. It draws only what it is given: no timer, no animation, nothing read. FX thread.
 */
final class AdeRowIndicators extends HBox {

    /** The cluster's width at 100%: the icon's slot, a gap and the dot's slot. */
    static final double WIDTH = 40;

    private static final double ICON_SCALE = 0.875; // the 16-unit glyph at 14 px

    private final SVGPath icon = new SVGPath();
    private final Label badge = new Label("✓");
    /** Auto-fix's wrench, at the icon's top right; struck through when it paused or stopped. */
    private final SVGPath wrench = new SVGPath();

    private final javafx.scene.shape.Line slash = new javafx.scene.shape.Line(0, 8, 8, 0);
    private final StackPane fix = new StackPane(new Group(wrench), slash);
    private final StackPane glyph = new StackPane(new Group(icon), badge, fix);
    /** The pull request's icon: a flat button that shows the chat's PR pane. */
    final Button pr = new Button();
    /** The dot: unread, working, waiting on you or failed. */
    final Label dot = new Label();
    /** "…": the row's menu, shown in the dot's place under the pointer. */
    final Button more = new Button("…");

    private AdeRowMarks.@Nullable Pr shownPr;
    private boolean shownReady;
    private AdeRowMarks.Autofix shownFix = AdeRowMarks.Autofix.NONE;
    private AdeRowMarks.Dot shownDot = AdeRowMarks.Dot.NONE;
    /** Whether anything was drawn yet: the first {@link #show} draws whatever it is given. */
    private boolean drawn;

    /**
     * A cluster whose {@code more} button shows while {@code hover} is true; {@code onPr} runs on a click of the pull
     * request's icon, {@code onMore} on "…", given the button to open the menu at.
     */
    AdeRowIndicators(ObservableBooleanValue hover, Runnable onPr, Consumer<Node> onMore) {
        getStyleClass().add("ade-row-indicators");
        setAlignment(Pos.CENTER_RIGHT);
        UiZoom.spacing(this, 4);
        UiZoom.minWidth(this, WIDTH);
        UiZoom.prefWidth(this, WIDTH);
        UiZoom.maxWidth(this, WIDTH);

        icon.getStyleClass().add("ade-pr-icon");
        UiZoom.scale(icon, ICON_SCALE);
        badge.getStyleClass().add("ade-pr-ready-badge");
        badge.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(badge, Pos.BOTTOM_RIGHT);
        wrench.setContent(WRENCH);
        wrench.getStyleClass().add("ade-autofix-wrench");
        UiZoom.scale(wrench, 0.5);
        slash.getStyleClass().add("ade-autofix-slash");
        fix.getStyleClass().add("ade-autofix-badge");
        fix.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        fix.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        fix.setVisible(false);
        StackPane.setAlignment(fix, Pos.TOP_RIGHT);
        glyph.getStyleClass().add("ade-pr-glyph");
        pr.setGraphic(glyph);
        pr.getStyleClass().addAll("flat", "ade-row-pr");
        pr.setFocusTraversable(false); // the PR pane's command and the row's keys reach it (TBAR-02)
        pr.setMinWidth(Region.USE_PREF_SIZE);
        pr.managedProperty().bind(pr.visibleProperty());
        pr.setOnAction(e -> onPr.run());

        dot.getStyleClass().add("ade-dot");
        dot.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        more.getStyleClass().addAll("flat", "ade-row-more");
        more.setFocusTraversable(false); // the Menu key and Shift+F10 open the same menu (MENU-09)
        more.setMinWidth(Region.USE_PREF_SIZE);
        more.setOnAction(e -> onMore.accept(more));
        more.visibleProperty().bind(hover);
        dot.visibleProperty().bind(more.visibleProperty().not());
        StackPane end = new StackPane(dot, more);
        end.getStyleClass().add("ade-row-end");
        UiZoom.minWidth(end, 16);
        UiZoom.prefWidth(end, 16);
        getChildren().addAll(pr, end);
        show(null, false, AdeRowMarks.Autofix.NONE, AdeRowMarks.Dot.NONE, "");
    }

    /** A 16-unit wrench, drawn at half size on the pull request's icon. */
    private static final String WRENCH =
            "M10.5 1a4.5 4.5 0 0 0-4.3 5.8L1.3 11.7a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l4.9-4.9A4.5 4.5 0 0 0 "
                    + "15 5.5l-2.6 2.6-2.5-.5-.5-2.5L12 2.5A4.5 4.5 0 0 0 10.5 1z";

    /**
     * Shows {@code pull} (null: no pull request, and no icon unless {@code ready}), the check badge when the chat is
     * {@code ready} to merge, and {@code state}'s dot; {@code title} names the row for "…". Nothing changes for a
     * state already shown.
     */
    void show(AdeRowMarks.@Nullable Pr pull, boolean ready, AdeRowMarks.Dot state, String title) {
        show(pull, ready, AdeRowMarks.Autofix.NONE, state, title);
    }

    /** As above, with Auto-fix's mark on the pull request's icon ({@code autofix}). */
    void show(
            AdeRowMarks.@Nullable Pr pull,
            boolean ready,
            AdeRowMarks.Autofix autofix,
            AdeRowMarks.Dot state,
            String title) {
        String more = tr("ade.sessions.more", title);
        if (!more.equals(this.more.getAccessibleText())) {
            ControlNames.name(this.more, more);
        }
        if (drawn
                && java.util.Objects.equals(pull, shownPr)
                && ready == shownReady
                && autofix == shownFix
                && state == shownDot) {
            return;
        }
        drawn = true;
        shownPr = pull;
        shownReady = ready;
        shownFix = autofix;
        shownDot = state;
        fix.setVisible(pull != null && autofix != AdeRowMarks.Autofix.NONE);
        fix.getStyleClass().removeIf(c -> c.startsWith("ade-autofix-") && !c.equals("ade-autofix-badge"));
        fix.getStyleClass().add(autofix.styleClass());
        slash.setVisible(autofix == AdeRowMarks.Autofix.PAUSED || autofix == AdeRowMarks.Autofix.STOPPED);

        pr.setVisible(pull != null || ready);
        icon.getStyleClass().removeIf(c -> c.startsWith("ade-pr-") && !c.equals("ade-pr-icon"));
        badge.setVisible(ready);
        if (pull != null) {
            icon.setContent(path(pull.state()));
            icon.getStyleClass().add(pull.state().styleClass());
        } else if (ready) {
            icon.setContent(BRANCH);
            icon.getStyleClass().add("ade-pr-none");
        }
        String tip = tip(pull, ready, autofix);
        ControlNames.name(pr, tip);

        dot.getStyleClass().removeIf(c -> c.startsWith("ade-dot-"));
        dot.getStyleClass().add(state.styleClass());
        dot.setText(state.glyph());
        dot.setAccessibleText(state.tooltip());
        ControlNames.tip(dot, state.tooltip().isEmpty() ? null : state.tooltip());
    }

    /** What the pull request's icon says: its tooltip and its accessible name. Pure. */
    static String tip(AdeRowMarks.@Nullable Pr pull, boolean ready) {
        return tip(pull, ready, AdeRowMarks.Autofix.NONE);
    }

    /** As above, with Auto-fix's words after the pull request's: "PR #12 · open · Auto-fix on". Pure. */
    static String tip(AdeRowMarks.@Nullable Pr pull, boolean ready, AdeRowMarks.Autofix autofix) {
        String plain = tipWithoutAutofix(pull, ready);
        return pull == null || autofix == AdeRowMarks.Autofix.NONE
                ? plain
                : tr("ade.pr.banner.checks", plain, autofix.words());
    }

    private static String tipWithoutAutofix(AdeRowMarks.@Nullable Pr pull, boolean ready) {
        String readyWords = tr("ade.sessions.readyToMerge");
        if (pull == null) {
            return ready ? readyWords : "";
        }
        return ready ? tr("ade.pr.banner.checks", pull.tooltip(), readyWords) : pull.tooltip();
    }

    /** The pull request shown, for tests. */
    AdeRowMarks.@Nullable Pr shownPr() {
        return shownPr;
    }

    /** Auto-fix's mark shown, for tests. */
    AdeRowMarks.Autofix shownAutofix() {
        return fix.isVisible() ? shownFix : AdeRowMarks.Autofix.NONE;
    }

    /** Whether Auto-fix's wrench is struck through, for tests. */
    boolean autofixStruck() {
        return fix.isVisible() && slash.isVisible();
    }

    /** The dot shown, for tests. */
    AdeRowMarks.Dot shownDot() {
        return shownDot;
    }

    /** Whether the ready-to-merge badge shows, for tests. */
    boolean readyBadge() {
        return badge.isVisible();
    }

    /** The icon's path, for tests. */
    String iconPath() {
        return icon.getContent();
    }

    // --- the glyphs: 16-unit line drawings in the kit's style (stroked, round ends), after GitHub's octicons -----

    private static String circle(double cx, double cy, double r) {
        return String.format(
                Locale.ROOT,
                "M%s %sa%s %s 0 1 0 %s 0a%s %s 0 1 0 %s 0Z",
                n(cx - r),
                n(cy),
                n(r),
                n(r),
                n(2 * r),
                n(r),
                n(r),
                n(-2 * r));
    }

    private static String n(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    /** The left rail every pull-request glyph shares: the base's two ends and the line between. */
    private static final String RAIL = circle(4, 3.5, 1.5) + "M4 5v6" + circle(4, 12.5, 1.5);

    /** Open: the head's end, a line up and an arrow back into the base (git-pull-request). */
    static final String OPEN = RAIL + circle(12, 12.5, 1.5) + "M12 11V6.5a2 2 0 0 0-2-2H7.5M9 3L7.5 4.5L9 6";

    /** Merged: the head's line curves into the base (git-merge). */
    static final String MERGED = RAIL + "M4 5c0 3 2.5 4.5 6.5 4.5" + circle(12, 9.5, 1.5);

    /** Closed: the head's end and a cross over it (git-pull-request-closed). */
    static final String CLOSED = RAIL + circle(12, 12.5, 1.5) + "M12 11V8M10.25 2.25L13.75 5.75M13.75 2.25L10.25 5.75";

    /** Draft: the head's end and dots where its line will be (git-pull-request-draft). */
    static final String DRAFT = RAIL + circle(12, 12.5, 1.5) + "M12 8.5v.5M12 4.5v.5";

    /** A branch, for a chat ready to merge with no pull request (git-branch). */
    static final String BRANCH =
            circle(4, 12.5, 1.5) + "M4 2v9" + circle(12, 3.5, 1.5) + "M12 5v1a3 3 0 0 1-3 3H6a2 2 0 0 0-2 2";

    /** The glyph of {@code state}: a shape of its own for each (ACC-05). Not known yet: Open's, dashed (app.css). */
    static String path(AdeRowMarks.PrState state) {
        return switch (state) {
            case OPEN, UNKNOWN -> OPEN;
            case MERGED -> MERGED;
            case CLOSED -> CLOSED;
            case DRAFT -> DRAFT;
        };
    }
}
