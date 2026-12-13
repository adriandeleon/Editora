package com.editora.ui;

import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Shape;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

/**
 * The ADE's one ring (docs/ade-ui-design.md, "The session header" and "Composer"): a thin track and an arc filled
 * clockwise from the top by a share, in the accent, amber or red by the tone its owner gives; its words are its tooltip
 * and its accessible text, so it never rests on colour (ACC-05). Two places draw it: the session header, the Claude
 * plan's usage (P9 of docs/ade-redesign-proposals-2026-12-12.md; {@link AdePlanUsage} fills it, one per header with
 * {@link AdePlanUsage#ring}, tones {@code plan-warn} and {@code plan-danger}); and the composer's bar, the share of the
 * context in use (P4; {@link #context()}, tones {@code context-warn} and {@code context-danger}). P12 made it one class
 * where there were two.
 *
 * <p>A fixed size: the shapes are not managed by their face, so a new share redraws the arc and lays nothing out. It
 * shows only when it has words and its owner wants it (and a narrow header leaves it room). It takes no focus: the
 * sidebar's foot and the composer's field are the keyboard's way to the figures. FX thread.
 */
final class AdeUsageRing extends Label {

    /** The ring's radius to the middle of its stroke, in unzoomed pixels. */
    static final double RADIUS = 7;

    /** The ring's face, track and stroke whole, in unzoomed pixels: the radius and 2 px each side. */
    static final double SIZE = 2 * (RADIUS + 2);

    private final Circle track = new Circle();
    private final Arc used = new Arc();
    private final Pane face = new Pane(track, used);
    private boolean known;
    private boolean wanted;
    /** Whether the header has room for it (a narrow header gives it way). */
    private boolean room = true;

    private double share;
    private @Nullable String tone;

    AdeUsageRing() {
        getStyleClass().add("ade-usage-ring");
        setAccessibleRole(AccessibleRole.TEXT);
        setFocusTraversable(false);
        track.getStyleClass().add("ade-usage-ring-track");
        used.setStartAngle(90);
        used.setType(ArcType.OPEN);
        used.getStyleClass().add("ade-usage-ring-used");
        for (Shape s : new Shape[] {track, used}) {
            s.setManaged(false); // a new share redraws the arc; the face keeps its size and lays nothing out
        }
        face.getStyleClass().add("ade-usage-ring-face");
        UiZoom.follow(face, "ring", this::size);
        setGraphic(face);
        setMinWidth(USE_PREF_SIZE);
        apply();
    }

    /**
     * The composer's ring (P4): the share of the context in use, wanted whenever it has words; its tones are {@code
     * context-warn} and {@code context-danger}.
     */
    static AdeUsageRing context() {
        AdeUsageRing ring = new AdeUsageRing();
        ring.getStyleClass().add("ade-context-ring");
        ring.setWanted(true);
        return ring;
    }

    /** Sizes the face and centres the shapes in it, at the UI zoom now. */
    private void size() {
        double box = UiZoom.px(SIZE);
        double r = UiZoom.px(RADIUS);
        face.setMinSize(box, box);
        face.setPrefSize(box, box);
        face.setMaxSize(box, box);
        track.setCenterX(box / 2);
        track.setCenterY(box / 2);
        track.setRadius(r);
        used.setCenterX(box / 2);
        used.setCenterY(box / 2);
        used.setRadiusX(r);
        used.setRadiusY(r);
    }

    /**
     * The figures: {@code usedShare} of the whole (0–1; past 1 drawn full), {@code tone} a style class that colours the
     * arc ({@code plan-warn}, {@code context-danger}, …) or null for the accent, and {@code words} for the tooltip and
     * the accessible text; null words: no figures, hidden.
     */
    void set(double usedShare, @Nullable String tone, @Nullable String words) {
        known = words != null;
        share = Math.max(0, Math.min(1, usedShare));
        used.setLength(-360 * share); // clockwise from the top, as a clock's hand goes
        String was = this.tone;
        if (was != null && !was.equals(tone)) {
            getStyleClass().remove(was);
        }
        if (tone != null && !tone.equals(was)) {
            getStyleClass().add(tone);
        }
        this.tone = tone;
        setAccessibleText(words);
        ControlNames.tip(this, words);
        apply();
    }

    /** Whether its owner wants the ring: the header's session bills the Claude plan; the composer always. */
    void setWanted(boolean on) {
        wanted = on;
        apply();
    }

    /** Whether the header leaves it room; a narrow header gives it way. */
    void setRoom(boolean on) {
        room = on;
        apply();
    }

    /** Whether it would show with room: there are figures and its owner wants it. */
    boolean wantsRoom() {
        return known && wanted;
    }

    /** The share drawn, 0–1 (tests). */
    double share() {
        return share;
    }

    /** The arc's length in degrees, negative as it runs clockwise (tests). */
    double arcLength() {
        return used.getLength();
    }

    private void apply() {
        boolean on = known && wanted && room;
        setVisible(on);
        setManaged(on);
    }
}
