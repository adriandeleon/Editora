package com.editora.ui;

import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A chat row's state glyph in the ADE sidebar (docs/ade-sessions.md, "The sidebar's rows"; P6 of
 * docs/ade-redesign-proposals-2026-12-12.md): one glyph, first in the row, for the most important state
 * ({@link AdeRowMarks#leadOf}). Waiting on you is "!" in an amber dot, failed "×" in a red dot, working an open ring;
 * then the pull request's icon, coloured and shaped by its state, with a red "×" badge when its checks fail and a violet
 * check badge when the chat is ready to merge; then unread (a filled dot), done (a muted check) and idle (a hollow
 * dot). The slot has a fixed width, so the titles after it line up. It draws only what it is given: no timer and
 * nothing read; the working dot's pulse is written by its list, from the window's one clock (P11). FX thread.
 */
final class AdeRowIndicators extends StackPane {

    /** The slot's width at 100%. */
    static final double WIDTH = 18;

    private static final double ICON_SCALE = 0.875; // the 16-unit glyph at 14 px

    private final SVGPath icon = new SVGPath();
    /** Ready to merge ("✓", violet) or failing checks ("×", red), at the icon's bottom right. */
    private final Label badge = new Label("✓");
    /** Auto-fix's wrench, at the icon's top right; struck through when it paused or stopped. */
    private final SVGPath wrench = new SVGPath();

    private final javafx.scene.shape.Line slash = new javafx.scene.shape.Line(0, 8, 8, 0);
    private final StackPane fix = new StackPane(new Group(wrench), slash);
    private final StackPane glyph = new StackPane(new Group(icon), badge, fix);
    /** The pull request's icon: a flat button that shows the chat's PR pane. */
    final Button pr = new Button();
    /** The dot: waiting on you, failed, working, unread, done or idle. */
    final Label dot = new Label();

    private AdeRowMarks.@Nullable Pr shownPr;
    private boolean shownReady;
    private AdeRowMarks.Autofix shownFix = AdeRowMarks.Autofix.NONE;
    private AdeRowMarks.Dot shownDot = AdeRowMarks.Dot.NONE;
    private AdeRowMarks.Lead shownLead = AdeRowMarks.Lead.NONE;
    /** Whether anything was drawn yet: the first {@link #show} draws whatever it is given. */
    private boolean drawn;

    /** A glyph slot; {@code onPr} runs on a click of the pull request's icon. */
    AdeRowIndicators(Runnable onPr) {
        getStyleClass().add("ade-row-indicators");
        setAlignment(Pos.CENTER);
        UiZoom.minWidth(this, WIDTH);
        UiZoom.prefWidth(this, WIDTH);
        UiZoom.maxWidth(this, WIDTH);
        setMaxHeight(Region.USE_PREF_SIZE);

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
        dot.managedProperty().bind(dot.visibleProperty());
        pause.getStyleClass().add("ade-debug-pause-mark");
        pause.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        pause.setMouseTransparent(true);
        pause.setVisible(false);
        StackPane.setAlignment(pause, Pos.TOP_LEFT);
        getChildren().addAll(pr, dot, pause);
        show(null, false, AdeRowMarks.Autofix.NONE, AdeRowMarks.Dot.NONE);
    }

    /** A debug session in the chat's folder is paused (docs/ade-debugger.md §2e): a small pause mark at the top left. */
    private final Label pause = new Label("⏸");

    /** Shows the pause mark while the chat's folder has a paused debug session. */
    void showPaused(boolean paused) {
        if (pause.isVisible() != paused) {
            pause.setVisible(paused);
            com.editora.editor.ControlNames.tip(pause, paused ? tr("ade.sessions.debugPaused") : null);
        }
    }

    /** Whether the pause mark shows (tests). */
    boolean pausedShown() {
        return pause.isVisible();
    }

    /** A 16-unit wrench, drawn at half size on the pull request's icon. */
    private static final String WRENCH =
            "M10.5 1a4.5 4.5 0 0 0-4.3 5.8L1.3 11.7a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l4.9-4.9A4.5 4.5 0 0 0 "
                    + "15 5.5l-2.6 2.6-2.5-.5-.5-2.5L12 2.5A4.5 4.5 0 0 0 10.5 1z";

    /**
     * Shows the glyph for {@code state}, {@code pull} (null: no pull request) and whether the chat is {@code ready} to
     * merge ({@link AdeRowMarks#leadOf}): the pull request's icon, with Auto-fix's mark ({@code autofix}), or the dot.
     * Nothing changes for a state already shown.
     */
    void show(AdeRowMarks.@Nullable Pr pull, boolean ready, AdeRowMarks.Autofix autofix, AdeRowMarks.Dot state) {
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
        AdeRowMarks.Lead lead = AdeRowMarks.leadOf(state, pull, ready);
        shownLead = lead;
        boolean showsPr = lead.pullRequest();
        pr.setVisible(showsPr);
        dot.setVisible(!showsPr);

        fix.setVisible(showsPr && pull != null && autofix != AdeRowMarks.Autofix.NONE);
        styleClassOf(
                fix.getStyleClass(),
                c -> c.startsWith("ade-autofix-") && !c.equals("ade-autofix-badge"),
                autofix.styleClass());
        slash.setVisible(autofix == AdeRowMarks.Autofix.PAUSED || autofix == AdeRowMarks.Autofix.STOPPED);
        badge.setVisible(lead == AdeRowMarks.Lead.READY || lead == AdeRowMarks.Lead.CHECKS_FAILING);
        badge.setText(lead == AdeRowMarks.Lead.CHECKS_FAILING ? "×" : "✓");
        styleClass(badge.getStyleClass(), "ade-pr-failing-badge", lead == AdeRowMarks.Lead.CHECKS_FAILING);
        String iconClass = null;
        if (pull != null) {
            icon.setContent(path(pull.state()));
            iconClass = pull.state().styleClass();
        } else if (ready) {
            icon.setContent(BRANCH);
            iconClass = "ade-pr-none";
        }
        styleClassOf(icon.getStyleClass(), c -> c.startsWith("ade-pr-") && !c.equals("ade-pr-icon"), iconClass);
        ControlNames.name(pr, showsPr ? tip(pull, ready, autofix) : "");

        styleClassOf(dot.getStyleClass(), c -> c.startsWith("ade-dot-"), state.styleClass());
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

    /** The dot given (shown unless the pull request's icon leads), for tests. */
    AdeRowMarks.Dot shownDot() {
        return shownDot;
    }

    /** The glyph the row leads with, for tests. */
    AdeRowMarks.Lead shownLead() {
        return shownLead;
    }

    /** Whether the ready-to-merge badge shows, for tests. */
    boolean readyBadge() {
        return badge.isVisible() && shownLead == AdeRowMarks.Lead.READY;
    }

    /** Whether the failing-checks badge shows, for tests. */
    boolean failingBadge() {
        return badge.isVisible() && shownLead == AdeRowMarks.Lead.CHECKS_FAILING;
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

    /**
     * Puts style class {@code name} on or takes it off, only when that changes it: each change makes the node and all
     * below it look their styles up again, which a list redrawing its rows on every scroll paid for nothing (P6).
     */
    static void styleClass(javafx.collections.ObservableList<String> classes, String name, boolean on) {
        if (classes.contains(name) != on) {
            if (on) {
                classes.add(name);
            } else {
                classes.remove(name);
            }
        }
    }

    /**
     * Leaves {@code wanted} the one class of the {@code family} on the node (none when null), changing the list only
     * when it differs.
     */
    static void styleClassOf(
            javafx.collections.ObservableList<String> classes,
            java.util.function.Predicate<String> family,
            @Nullable String wanted) {
        boolean stray = false;
        for (String c : classes) {
            if (family.test(c) && !c.equals(wanted)) {
                stray = true;
                break;
            }
        }
        if (stray) {
            classes.removeIf(c -> family.test(c) && !c.equals(wanted));
        }
        if (wanted != null && !classes.contains(wanted)) {
            classes.add(wanted);
        }
    }
}
