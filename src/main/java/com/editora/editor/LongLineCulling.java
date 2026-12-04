package com.editora.editor;

import javafx.beans.value.ChangeListener;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * Hides the pieces of a very long line that are off screen, so a frame draws only what can be seen of it.
 *
 * <p>A line wider than {@link InitialDocument#LONG_LINE_SEGMENT_CHARS} is laid out as many text nodes (see
 * {@link InitialDocument#segmented}), and JavaFX skips a node outside the window only through its dirty-region
 * culling, which a full repaint does not have: the first frame, a resize, a window closing. Such a frame drew all of
 * a 5 MiB line's glyphs, one by one in software rendering, and held the render lock for more than 20 s on a macOS CI
 * runner (InitialFileLoadFxTest's long-line test timed out closing its window). A node of opacity 0 is skipped at once
 * when a frame is drawn. Opacity, not visibility: hiding a node changes its parent's geometry, which made the cell
 * measure the whole line again, while opacity changes only what is drawn. The pieces stay managed, so the line's
 * layout, the caret, selection and hit testing are unchanged.
 *
 * <p>After each layout pass of its scene, a piece is drawn when it overlaps the area's width (with a viewport's
 * width to spare on each side), hidden otherwise. Lines no longer than one piece are never looked at. FX thread.
 */
final class LongLineCulling {

    private final CodeArea area;
    private final Runnable pass = this::cull;
    private @Nullable Scene scene;

    private LongLineCulling(CodeArea area) {
        this.area = area;
    }

    /** Keeps {@code area}'s long lines culled while it is in a scene. */
    static void install(CodeArea area) {
        LongLineCulling culling = new LongLineCulling(area);
        ChangeListener<Scene> onScene = (o, was, now) -> culling.attach(now);
        area.sceneProperty().addListener(onScene);
        culling.attach(area.getScene());
    }

    private void attach(@Nullable Scene now) {
        if (scene != null) {
            scene.removePostLayoutPulseListener(pass);
        }
        scene = now;
        if (now != null) {
            now.addPostLayoutPulseListener(pass);
        }
    }

    /** Whether a paragraph on screen is long enough to be in pieces: the cheap test every pass makes first. */
    private boolean longLineVisible() {
        int count = area.getParagraphs().size();
        int first;
        int last;
        try {
            first = area.firstVisibleParToAllParIndex();
            last = area.lastVisibleParToAllParIndex();
        } catch (RuntimeException notLaidOut) {
            return false; // no cell on screen yet
        }
        for (int i = Math.max(0, first); i <= last && i < count; i++) {
            if (area.getParagraphLength(i) > InitialDocument.LONG_LINE_SEGMENT_CHARS) {
                return true;
            }
        }
        return false;
    }

    void cull() {
        if (!area.isVisible() || !longLineVisible()) {
            return;
        }
        Bounds view = area.localToScene(area.getLayoutBounds());
        if (view == null) {
            return;
        }
        double margin = view.getWidth();
        double from = view.getMinX() - margin;
        double to = view.getMaxX() + margin;
        for (Node node : area.lookupAll(".paragraph-text")) {
            if (node instanceof TextFlow flow && flow.getChildren().size() > 1) {
                cull(flow, from, to);
            }
        }
    }

    private static void cull(TextFlow flow, double from, double to) {
        Bounds flowOnScene = flow.localToScene(flow.getLayoutBounds());
        if (flowOnScene == null) {
            return;
        }
        // The flow's pieces are laid out left to right in its own coordinates; one transform for all of them.
        double offset = flowOnScene.getMinX() - flow.getLayoutBounds().getMinX();
        for (Node child : flow.getChildren()) {
            if (child instanceof Text text && InitialDocument.isLongLineSegment(text)) {
                Bounds b = text.getBoundsInParent();
                boolean onScreen = offset + b.getMaxX() >= from && offset + b.getMinX() <= to;
                double opacity = onScreen ? 1 : 0;
                if (text.getOpacity() != opacity) {
                    text.setOpacity(opacity);
                }
            }
        }
    }
}
