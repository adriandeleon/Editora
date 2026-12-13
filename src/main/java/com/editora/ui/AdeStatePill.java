package com.editora.ui;

import java.util.Locale;
import java.util.function.LongSupplier;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.InvalidationListener;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.stage.Window;
import javafx.util.Duration;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The session header's state pill (P9 of docs/ade-redesign-proposals-2026-12-12.md): what the session shown is doing,
 * as a glyph and a word — Working with the turn's live time ("Working 0:07"), Needs you, Done, Failed or Idle — read
 * from the session's record ({@link SessionRecord.Status}). Each state has its own shape as well as its colour
 * (ACC-05): the working ring in the accent, "!" in amber, ✓ muted, × red, ■ muted (docs/ade-ui-design.md, "Status of
 * a session").
 *
 * <p>The clock ticks once a second, only while the session works and the pill is in a scene. A tick changes the text
 * of one label, held in a {@link SteadyLabelBox}: a time with as many digits lays out that label alone, never the
 * header (no re-layout per tick); only "9:59" to "10:00" asks the header for room.
 *
 * <p>P8's ship track (Working · Review · Committed · PR open · Merged) is meant to grow out of this component: {@link
 * #show(SessionRecord.Status, long)} is its one input today, and the style classes name the state. FX thread.
 */
final class AdeStatePill extends HBox {

    /** How often the working clock is written again. */
    static final Duration TICK = Duration.seconds(1);

    private final Label glyph = new Label();
    private final Label text = new Label();
    private final LongSupplier clock;
    /**
     * Runs once a second while {@link #ticking}; each run asks again, so a pill whose window closed without
     * {@link #dispose} stops within a second rather than being held by the animation timer with its whole window.
     */
    private final Timeline tick = new Timeline(new KeyFrame(TICK, e -> {
        if (ticking()) {
            tick();
        }
    }));
    /** Asks {@link #ticking} again when the scene's window comes or goes, or shows or hides. */
    private final InvalidationListener recheck = o -> ticking();

    private @Nullable Scene watchedScene;
    private @Nullable Window watchedWindow;
    private SessionRecord.@Nullable Status status;
    /** When the working turn began, in epoch milliseconds; 0 when not known. */
    private long since;
    /** Ticks written (tests). */
    private int ticks;

    /** A pill reading the time from the system clock. */
    AdeStatePill() {
        this(System::currentTimeMillis);
    }

    /** A pill reading the time, in epoch milliseconds, from {@code clock} (tests pass their own). */
    AdeStatePill(LongSupplier clock) {
        this.clock = clock;
        getStyleClass().add("ade-state-pill");
        setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(this, 4);
        setAccessibleRole(AccessibleRole.TEXT);
        glyph.getStyleClass().add("ade-state-glyph");
        glyph.setMinWidth(Label.USE_PREF_SIZE);
        text.getStyleClass().add("ade-state-text");
        // The words change every second while working: a steady box keeps those changes inside the pill.
        getChildren().addAll(glyph, new SteadyLabelBox(text));
        setMinWidth(USE_PREF_SIZE);
        tick.setCycleCount(Animation.INDEFINITE);
        // Ticks only while it can be seen: a pill out of the scene (the other side closed) or in a window not showing
        // (closed, hidden) is quiet.
        sceneProperty().addListener((o, was, now) -> ticking());
        visibleProperty().addListener((o, was, now) -> ticking());
        show(null, 0);
    }

    /**
     * Shows {@code shown} (null: no session, the pill empty); {@code workingSince} is when the working turn began, in
     * epoch milliseconds (0 when not known: the pill says Working with no time). The same working status again keeps
     * the time it had unless {@code workingSince} names another turn.
     */
    void show(SessionRecord.@Nullable Status shown, long workingSince) {
        status = shown;
        since = shown == SessionRecord.Status.WORKING ? workingSince : 0;
        getStyleClass()
                .removeAll(
                        "ade-state-working",
                        "ade-state-needs-you",
                        "ade-state-done",
                        "ade-state-failed",
                        "ade-state-idle");
        if (shown != null) {
            getStyleClass()
                    .add("ade-state-" + shown.name().toLowerCase(Locale.ROOT).replace('_', '-'));
        }
        glyph.setText(shown == null ? "" : AdeSideNoteCard.glyph(shown));
        write();
        ticking();
    }

    /** The status shown, or null for none. */
    SessionRecord.@Nullable Status status() {
        return status;
    }

    /** When the working turn began (epoch ms), or 0. */
    long since() {
        return since;
    }

    /** The state's glyph: the working ring pulses on the window's motion clock (P11, {@link AdeSessionHeader}). */
    Label glyph() {
        return glyph;
    }

    /** The pill's words as shown: "Working 0:07", "Needs you", … ("" for none). */
    String text() {
        String t = text.getText();
        return t == null ? "" : t;
    }

    /** Whether the clock ticks (tests). */
    boolean ticking() {
        Window window = watch();
        boolean on = status == SessionRecord.Status.WORKING
                && since > 0
                && isVisible()
                && window != null
                && window.isShowing();
        if (on && tick.getStatus() != Animation.Status.RUNNING) {
            tick.play();
        } else if (!on) {
            tick.stop();
        }
        return on;
    }

    /** Follows the pill's scene and its window, so {@link #ticking} is asked again as they change; the window. */
    private @Nullable Window watch() {
        Scene scene = getScene();
        if (scene != watchedScene) {
            if (watchedScene != null) {
                watchedScene.windowProperty().removeListener(recheck);
            }
            watchedScene = scene;
            if (scene != null) {
                scene.windowProperty().addListener(recheck);
            }
        }
        Window window = scene == null ? null : scene.getWindow();
        if (window != watchedWindow) {
            if (watchedWindow != null) {
                watchedWindow.showingProperty().removeListener(recheck);
            }
            watchedWindow = window;
            if (window != null) {
                window.showingProperty().addListener(recheck);
            }
        }
        return window;
    }

    /** Writes the clock again: what the timeline runs once a second (tests run it by hand with their own clock). */
    void tick() {
        ticks++;
        write();
    }

    /** Whether the timeline runs, without asking {@link #ticking} again (tests). */
    boolean timelineRunning() {
        return tick.getStatus() == Animation.Status.RUNNING;
    }

    /** Ticks written (tests). */
    int ticks() {
        return ticks;
    }

    /** Stops the clock: the window closed. */
    void dispose() {
        tick.stop();
    }

    private void write() {
        String words = words(status, since <= 0 ? -1 : clock.getAsLong() - since);
        text.setText(words);
        boolean empty = status == null;
        setVisible(!empty);
        setManaged(!empty);
        setAccessibleText(words);
        ControlNames.tip(text, tooltip(status));
    }

    /**
     * The pill's words for {@code status}, working for {@code millis} (below 0: not known): "Working 0:07", "Working",
     * "Needs you", "Done", "Failed", "Idle"; "" for none. Pure.
     */
    static String words(SessionRecord.@Nullable Status status, long millis) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case WORKING -> millis < 0 ? tr("ade.state.working") : tr("ade.state.workingFor", clock(millis));
            case NEEDS_YOU -> tr("ade.state.needsYou");
            case DONE -> tr("ade.state.done");
            case FAILED -> tr("ade.state.failed");
            case IDLE -> tr("ade.state.idle");
        };
    }

    /** What the pill's tooltip says about {@code status}, a sentence; null for none. Pure. */
    static @Nullable String tooltip(SessionRecord.@Nullable Status status) {
        return status == null ? null : tr("ade.state.tip." + status.name().toLowerCase(Locale.ROOT));
    }

    /** "0:07", "12:30", "1:02:03": a turn's time as a clock, to the second. Pure. */
    static String clock(long millis) {
        long s = Math.max(0, millis) / 1000;
        long h = s / 3600;
        long m = (s / 60) % 60;
        long sec = s % 60;
        return h > 0
                ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
                : String.format(Locale.ROOT, "%d:%02d", m, sec);
    }
}
