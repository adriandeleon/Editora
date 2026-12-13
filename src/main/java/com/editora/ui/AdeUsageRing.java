package com.editora.ui;

import javafx.scene.AccessibleRole;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

/**
 * The Claude plan's usage as a small ring in the session header (P9 of docs/ade-redesign-proposals-2026-12-12.md):
 * the share used of the window nearest its limit, as {@link AdePlanUsage} reads it, amber past a warning threshold and
 * red at the limit; its tooltip and accessible text say every window's figure. {@link AdePlanUsage} fills it (it makes
 * one per header with {@link AdePlanUsage#ring}); the sidebar's foot keeps the full display.
 *
 * <p>It shows only when there are figures and the header wants it: a session whose agent bills the Claude plan (C16).
 * It takes no focus: the sidebar's foot is the keyboard's way to the figures. FX thread.
 */
final class AdeUsageRing extends Label {

    /** The ring's outer radius, in unzoomed pixels. */
    static final double RADIUS = 7;

    private final Arc used = new Arc();
    private boolean known;
    private boolean wanted;
    /** Whether the header has room for it (a narrow header gives it way). */
    private boolean room = true;

    private double share;

    AdeUsageRing() {
        getStyleClass().add("ade-usage-ring");
        setAccessibleRole(AccessibleRole.TEXT);
        setFocusTraversable(false);
        double r = UiZoom.px(RADIUS);
        Circle track = new Circle(r);
        track.getStyleClass().add("ade-usage-ring-track");
        used.setRadiusX(r);
        used.setRadiusY(r);
        used.setStartAngle(90);
        used.setType(ArcType.OPEN);
        used.getStyleClass().add("ade-usage-ring-used");
        // A group, not a pane: both shapes share their centre, and a short arc is not re-centred on its own bounds.
        setGraphic(new Group(track, used));
        setMinWidth(USE_PREF_SIZE);
        apply();
    }

    /**
     * The plan's figures: {@code used} of the nearest limit (0–1; past 1 drawn full), {@code tone} "plan-warn",
     * "plan-danger" or null, and {@code words}, every window's figure for the tooltip; null words: no figures, hidden.
     */
    void set(double usedShare, @Nullable String tone, @Nullable String words) {
        known = words != null;
        share = Math.max(0, Math.min(1, usedShare));
        used.setLength(-360 * share); // clockwise from the top, as a clock's hand goes
        getStyleClass().removeAll("plan-warn", "plan-danger");
        if (tone != null) {
            getStyleClass().add(tone);
        }
        setAccessibleText(words);
        ControlNames.tip(this, words);
        apply();
    }

    /** Whether the header wants the ring: the session shown bills the Claude plan. */
    void setWanted(boolean on) {
        wanted = on;
        apply();
    }

    /** Whether the header leaves it room; a narrow header gives it way. */
    void setRoom(boolean on) {
        room = on;
        apply();
    }

    /** Whether it would show with room: there are figures and the header wants it. */
    boolean wantsRoom() {
        return known && wanted;
    }

    /** The share drawn, 0–1 (tests). */
    double share() {
        return share;
    }

    private void apply() {
        boolean on = known && wanted && room;
        setVisible(on);
        setManaged(on);
    }
}
