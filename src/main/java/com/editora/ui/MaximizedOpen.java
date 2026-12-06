package com.editora.ui;

import java.util.List;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Rectangle2D;
import javafx.stage.Stage;

import org.jspecify.annotations.Nullable;

/**
 * Opens a window that was saved maximized on macOS without AppKit's animated zoom before the first frame.
 *
 * <p>A {@code Stage} marked maximized before {@code show()} is shown at its normal frame and only then zoomed:
 * JavaFX's mac glass calls {@code -[NSWindow zoom:]} on the now-visible window, and AppKit animates that
 * resize synchronously on the FX thread. Measured on an M5 MacBook Pro (JavaFX 27.0.1.1): {@code show()} took
 * ~490 ms that way against ~90 ms for the same window opened at its full size, and Editora's first window
 * spent ~0.5 s between {@code window-built} and {@code window-shown}.
 *
 * <p>So the window is given the screen's visual bounds up front. A titled window whose frame already is
 * AppKit's standard (zoomed) frame reports {@code isZoomed}, glass marks it maximized, and the later
 * {@code setMaximized(true)} has nothing to do. The price is the restore size: AppKit never saw the normal
 * frame, so its own un-zoom only shrinks the window a little. The first un-maximize therefore puts back the
 * saved normal bounds itself (as an un-animated resize, cheaper than the zoom it replaces).
 */
final class MaximizedOpen {

    /** A window within this share of the zoom frame on both axes is still where AppKit's un-zoom leaves it. */
    private static final double NEAR_FRAME = 0.9;

    private MaximizedOpen() {}

    /**
     * Sizes {@code stage} (not yet shown) to {@code frame}, marks it maximized, and arranges for the first
     * un-maximize to restore {@code normal} (or to keep whatever the platform chose when {@code normal} is null).
     * {@code normalOnScreen} says whether {@code normal}'s position is on a screen; when not, only its size comes
     * back and the window is centred.
     */
    static void open(Stage stage, Rectangle2D frame, @Nullable Rectangle2D normal, boolean normalOnScreen) {
        stage.setX(frame.getMinX());
        stage.setY(frame.getMinY());
        stage.setWidth(frame.getWidth());
        stage.setHeight(frame.getHeight());
        stage.setMaximized(true);
        if (normal == null) {
            return;
        }
        ChangeListener<Boolean> restore = new ChangeListener<>() {
            @Override
            public void changed(ObservableValue<? extends Boolean> o, Boolean was, Boolean maximized) {
                if (maximized) {
                    return;
                }
                stage.maximizedProperty().removeListener(this); // once: later toggles are the platform's own
                // Later, not here: this fires from glass's move event in the middle of the un-zoom, and the
                // resize event it sends next would overwrite bounds set now.
                Platform.runLater(() -> {
                    if (stage.isMaximized() || !nearFrame(stage.getWidth(), stage.getHeight(), frame)) {
                        return; // re-maximized already, or the user's own resize: leave it
                    }
                    stage.setWidth(normal.getWidth());
                    stage.setHeight(normal.getHeight());
                    if (normalOnScreen) {
                        stage.setX(normal.getMinX());
                        stage.setY(normal.getMinY());
                    } else {
                        stage.centerOnScreen();
                    }
                });
            }
        };
        stage.maximizedProperty().addListener(restore);
    }

    /**
     * The visual bounds of the screen a window with normal bounds {@code normal} opens on: the one it overlaps
     * most, else {@code primary} (no saved bounds, or bounds on a screen that is gone).
     */
    static Rectangle2D screenFor(@Nullable Rectangle2D normal, List<ScreenArea> screens, Rectangle2D primary) {
        if (normal == null) {
            return primary;
        }
        Rectangle2D best = primary;
        double bestArea = 0;
        for (ScreenArea s : screens) {
            double area = overlap(normal, s.bounds());
            if (area > bestArea) {
                bestArea = area;
                best = s.visualBounds();
            }
        }
        return best;
    }

    /** True while a window of {@code w × h} is still about the size of {@code frame} (AppKit's un-zoom result). */
    static boolean nearFrame(double w, double h, Rectangle2D frame) {
        return w >= frame.getWidth() * NEAR_FRAME && h >= frame.getHeight() * NEAR_FRAME;
    }

    private static double overlap(Rectangle2D a, Rectangle2D b) {
        double w = Math.min(a.getMaxX(), b.getMaxX()) - Math.max(a.getMinX(), b.getMinX());
        double h = Math.min(a.getMaxY(), b.getMaxY()) - Math.max(a.getMinY(), b.getMinY());
        return w > 0 && h > 0 ? w * h : 0;
    }

    /** One screen: its full bounds (what a window overlaps) and visual bounds (what a zoom fills). */
    record ScreenArea(Rectangle2D bounds, Rectangle2D visualBounds) {}
}
