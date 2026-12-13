package com.editora.ui;

import java.util.function.Supplier;

import javafx.event.EventHandler;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

/**
 * Dragging a session row of the ADE sidebar onto a side of the split view, to show it there (G11 of
 * docs/ade-ccd-gaps-2026-12-11.md; docs/ade-sessions.md, "Split view"). A press on a row and a move past {@link
 * #THRESHOLD} starts it; the {@link Zone} highlights the side under the pointer; a release over one shows the session
 * there, anywhere else drops nothing; Esc cancels. The rows never move: a drag neither reorders the list nor moves a
 * session to another project.
 *
 * <p>Not the platform's drag and drop: a drag within the window, from the row's own mouse events, so Esc is the
 * window's to read on every OS and a test can drive it with plain mouse events. FX thread.
 */
final class AdeSessionDrag {

    /** How far, in unzoomed px, the pointer moves with the button down before a press becomes a drag. */
    static final double THRESHOLD = 6;

    /** Where a dragged session may land: the window's middle column. FX thread. */
    interface Zone {
        /**
         * A row was pressed, before the list selects it (which shows it on the focused side): the zone may note what
         * the window shows now.
         */
        default void pressed(String id) {}

        /** Shows where session {@code id} would land at the scene point; true when it would land somewhere. */
        boolean over(String id, double sceneX, double sceneY);

        /** Shows session {@code id} where the scene point is; true when it landed. */
        boolean drop(String id, double sceneX, double sceneY);

        /** The drag ended without a drop (Esc, or released elsewhere): the highlight goes. */
        void cancel();
    }

    private @Nullable Zone zone;
    /** The row pressed, by session id, while the button is down; null otherwise. */
    private @Nullable String pressed;

    private double startX;
    private double startY;
    /** Whether the press became a drag. */
    private boolean dragging;
    /** Whether Esc cancelled the drag under way: the release drops nothing. */
    private boolean cancelled;
    /** The scene the drag runs in, with its Esc filter and the cursor it had. */
    private @Nullable Scene scene;

    private @Nullable Cursor cursorBefore;
    private final EventHandler<KeyEvent> esc = e -> {
        if (e.getCode() == KeyCode.ESCAPE && dragging && !cancelled) {
            cancel();
            e.consume();
        }
    };

    /** Where rows may be dropped; null (the default) makes every press a plain press. */
    void setZone(@Nullable Zone zone) {
        this.zone = zone;
    }

    /** Whether a drag is under way and not cancelled. */
    boolean dragging() {
        return dragging && !cancelled;
    }

    /**
     * Lets {@code row}'s presses drag the session {@code idOf} names (null for a heading or an empty row). The press
     * itself goes on to the list, which selects the row as a click does; the drag's moves and its release stop here.
     */
    void install(Node row, Supplier<@Nullable String> idOf) {
        row.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            end();
            if (e.getButton() == MouseButton.PRIMARY && !e.isPopupTrigger()) {
                pressed = idOf.get();
                startX = e.getSceneX();
                startY = e.getSceneY();
                String id = pressed;
                Zone z = zone;
                if (id != null && z != null) {
                    z.pressed(id);
                }
            }
        });
        row.addEventFilter(MouseEvent.MOUSE_DRAGGED, e -> {
            String id = pressed;
            Zone z = zone;
            if (id == null || z == null) {
                return;
            }
            if (!dragging) {
                double dx = e.getSceneX() - startX;
                double dy = e.getSceneY() - startY;
                double t = UiZoom.px(THRESHOLD);
                if (dx * dx + dy * dy < t * t) {
                    return;
                }
                begin(row.getScene());
            }
            if (!cancelled) {
                z.over(id, e.getSceneX(), e.getSceneY());
            }
            e.consume(); // the list neither scrolls nor selects along the drag
        });
        row.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> {
            String id = pressed;
            Zone z = zone;
            boolean was = dragging;
            boolean drop = dragging && !cancelled;
            end();
            if (drop && id != null && z != null && !z.drop(id, e.getSceneX(), e.getSceneY())) {
                z.cancel();
            }
            if (was) {
                e.consume(); // the list does not select again on the release of a drag
            }
        });
    }

    private void begin(@Nullable Scene s) {
        dragging = true;
        cancelled = false;
        scene = s;
        if (s != null) {
            cursorBefore = s.getCursor();
            s.setCursor(Cursor.CLOSED_HAND);
            s.addEventFilter(KeyEvent.KEY_PRESSED, esc);
        }
    }

    /** Esc: the highlight goes, and the release drops nothing. */
    private void cancel() {
        cancelled = true;
        restore();
        Zone z = zone;
        if (z != null) {
            z.cancel();
        }
    }

    private void end() {
        restore();
        pressed = null;
        dragging = false;
        cancelled = false;
    }

    private void restore() {
        Scene s = scene;
        scene = null;
        if (s != null) {
            s.removeEventFilter(KeyEvent.KEY_PRESSED, esc);
            s.setCursor(cursorBefore);
        }
        cursorBefore = null;
    }
}
