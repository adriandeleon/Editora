package com.editora.editor.collab;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import javafx.geometry.Bounds;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

import com.editora.collab.Selection;
import com.editora.editor.EditorBuffer;
import com.editora.editor.EditorFx;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the presence overlay paints, looked at pixel by pixel in a shown editor: a caret on an empty line and one at
 * a line's end are drawn where they are, a selection that ends at the start of a line tints none of that line, and
 * a wash fades out and takes the overlay with it.
 *
 * <p>The collaboration FX tests paint the overlay only when a frame happens to fall while someone's caret is on such
 * a line, so these branches were covered in some runs and not in others, and the package's coverage floor failed by
 * chance. Painted here on purpose, they are covered every run.
 */
@Tag("fx")
class PresenceOverlayFxTest {

    /** Line 0 "alpha", line 1 empty, line 2 "beta gamma", line 3 empty. */
    private static final String TEXT = "alpha\n\nbeta gamma\n";

    private final AtomicLong clock = new AtomicLong(1_000_000);
    private EditorBuffer buffer;
    private Stage stage;
    private PresenceOverlay overlay;

    @BeforeAll
    static void boot() throws Exception {
        EditorFx.boot();
    }

    @BeforeEach
    void show() throws Exception {
        EditorFx.onFx(() -> {
            buffer = new EditorBuffer();
            buffer.setInitialContent(TEXT);
            buffer.setFont("Monospaced", 14);
            stage = EditorFx.show(buffer, 600, 300);
            buffer.getArea().showParagraphAtTop(0);
            overlay = buffer.attachPresenceOverlay(new PresenceOverlay(buffer.getArea(), clock::get));
        });
    }

    @AfterEach
    void close() throws Exception {
        EditorFx.onFx(() -> {
            overlay.dispose();
            stage.close();
            buffer.dispose();
        });
    }

    /** Someone whose name flag is long down, so only their caret and selection are drawn. */
    private PresenceOverlay.Peer peer(String name, Selection selection) {
        return new PresenceOverlay.Peer(name, PresenceOverlay.laneOf(name), selection, clock.get() - 60_000);
    }

    @Test
    void aCaretOnAnEmptyLineAndOneAtALinesEndAreDrawnWhereTheyAre() throws Exception {
        EditorFx.onFx(() -> overlay.show(
                List.of(peer("Ana", Selection.caret(6)), peer("Bo", Selection.caret(5))), List.of(), List.of()));
        awaitPainted(() -> {
            Bounds emptyLine =
                    local(buffer.getArea().getParagraphBoundsOnScreen(1).orElse(null));
            Bounds lastOfAlpha = charBox(0, 4);
            return emptyLine != null
                    && lastOfAlpha != null
                    && painted(1, emptyLine.getMinX() - 1, emptyLine.getMinX() + 3)
                    && painted(0, lastOfAlpha.getMaxX() - 1, lastOfAlpha.getMaxX() + 3);
        });
    }

    @Test
    void aSelectionEndingAtTheStartOfALineTintsNoneOfThatLine() throws Exception {
        int startOfBeta = 7; // "alpha\n\n": the selection runs over the empty line too
        EditorFx.onFx(() -> overlay.show(List.of(peer("Ana", Selection.of(0, startOfBeta))), List.of(), List.of()));
        awaitPainted(() -> {
            Bounds l = charBox(0, 1);
            Bounds p = charBox(0, 3);
            return l != null && p != null && painted(0, l.getMinX() + 1, p.getMaxX() - 1);
        });
        EditorFx.onFx(() -> {
            Bounds e = charBox(2, 1);
            Bounds a = charBox(2, 3);
            assertTrue(e != null && a != null);
            assertFalse(
                    painted(2, e.getMinX() + 1, a.getMaxX() - 1),
                    "\"beta\" is not tinted: the selection ends before it");
        });
    }

    @Test
    void aWashFadesOutAndTheOverlayHidesWithIt() throws Exception {
        EditorFx.onFx(() -> overlay.show(List.of(), List.of(new PresenceOverlay.Wash(0, 5, 0, clock.get()))));
        assertTrue(EditorFx.callFx(overlay::isFading), "the wash is fading");
        assertTrue(EditorFx.callFx(overlay::isVisible));
        clock.addAndGet(PresenceOverlay.washMillis() + 1);
        Await.until(
                EditorFx.checkOnFx(() -> overlay.washes().isEmpty() && !overlay.isVisible() && !overlay.isFading()),
                "the faded wash is dropped, the overlay hidden and its timer stopped");
    }

    private void awaitPainted(java.util.concurrent.Callable<Boolean> painted) throws Exception {
        Await.until(
                EditorFx.check(() -> {
                    EditorFx.awaitPulses(1);
                    return EditorFx.callFx(painted);
                }),
                "the overlay paints them");
    }

    /** Character {@code column} of paragraph {@code line}, in the overlay's coordinates. */
    private Bounds charBox(int line, int column) {
        int at = buffer.getArea().getAbsolutePosition(line, column);
        return local(buffer.getArea().getCharacterBoundsOnScreen(at, at + 1).orElse(null));
    }

    private Bounds local(Bounds screen) {
        return screen == null ? null : overlay.screenToLocal(screen);
    }

    /** Whether the overlay has a pixel painted between {@code x0} and {@code x1} across the middle of {@code line}. */
    private boolean painted(int line, double x0, double x1) {
        Bounds box = local(buffer.getArea().getParagraphBoundsOnScreen(line).orElse(null));
        if (box == null || !overlay.isVisible()) {
            return false;
        }
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        WritableImage img = overlay.snapshot(params, null);
        PixelReader px = img.getPixelReader();
        int y = (int) Math.round(box.getCenterY());
        if (y < 0 || y >= img.getHeight()) {
            return false;
        }
        for (int x = Math.max(0, (int) Math.floor(x0)); x <= Math.min(img.getWidth() - 1, Math.ceil(x1)); x++) {
            if ((px.getArgb(x, y) >>> 24) > 8) {
                return true;
            }
        }
        return false;
    }
}
