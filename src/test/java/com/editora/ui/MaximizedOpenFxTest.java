package com.editora.ui;

import java.util.List;

import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import javafx.stage.Stage;

import com.editora.config.WorkspaceState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A window saved maximized opens on macOS at the screen's visual bounds before {@code show()}, so glass finds it
 * already zoomed and AppKit's animated zoom (~0.5 s on the FX thread before the first frame) never runs; and the
 * first un-maximize still brings back the saved normal bounds. The zoom itself only happens on a real Mac
 * display, so the timing is checked by hand there ({@code scripts/measure-startup.sh}); this pins the decisions.
 */
@Tag("fx")
class MaximizedOpenFxTest {

    private static final double NX = 40;
    private static final double NY = 50;
    private static final double NW = 600;
    private static final double NH = 400;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static WorkspaceState savedMaximized() {
        WorkspaceState state = new WorkspaceState();
        state.setWindowX(NX);
        state.setWindowY(NY);
        state.setWindowWidth(NW);
        state.setWindowHeight(NH);
        state.setWindowMaximized(true);
        return state;
    }

    @Test
    void onMacAMaximizedWindowIsSizedToTheScreenBeforeItIsShown() throws Exception {
        Stage stage = FxTestSupport.callOnFx(Stage::new);
        Rectangle2D visual = FxTestSupport.callOnFx(() -> {
            WindowManager.restoreWindowBounds(stage, savedMaximized(), true, true);
            return Screen.getPrimary().getVisualBounds();
        });
        try {
            FxTestSupport.runOnFx(() -> {
                assertTrue(stage.isMaximized(), "still marked maximized");
                assertEquals(visual.getMinX(), stage.getX(), "x = the screen's visual bounds");
                assertEquals(visual.getMinY(), stage.getY(), "y = the screen's visual bounds");
                assertEquals(visual.getWidth(), stage.getWidth(), "width = the screen's visual bounds");
                assertEquals(visual.getHeight(), stage.getHeight(), "height = the screen's visual bounds");
            });

            // Un-maximize (AppKit's un-zoom would leave it at about the screen's size): the saved bounds return.
            FxTestSupport.runOnFx(() -> stage.setMaximized(false));
            FxTestSupport.awaitFxCondition(() -> stage.getWidth() == NW, "the saved width comes back");
            FxTestSupport.runOnFx(() -> {
                assertEquals(NX, stage.getX());
                assertEquals(NY, stage.getY());
                assertEquals(NH, stage.getHeight());
            });

            // Only the first time: a later maximize/restore round trip is the platform's own.
            FxTestSupport.runOnFx(() -> {
                stage.setMaximized(true);
                stage.setWidth(visual.getWidth());
                stage.setHeight(visual.getHeight());
                stage.setMaximized(false);
            });
            FxTestSupport.drainFx();
            assertEquals(visual.getWidth(), FxTestSupport.callOnFx(stage::getWidth));
        } finally {
            FxTestSupport.runOnFx(stage::close);
        }
    }

    @Test
    void elsewhereTheNormalBoundsStayAndTheStageIsMaximized() throws Exception {
        Stage stage = FxTestSupport.callOnFx(Stage::new);
        FxTestSupport.runOnFx(() -> {
            WindowManager.restoreWindowBounds(stage, savedMaximized(), true, false);
            assertTrue(stage.isMaximized());
            assertEquals(NW, stage.getWidth(), "the restore size, for the platform to remember");
            stage.close();
        });
    }

    @Test
    void aSecondaryWindowOpensAtItsNormalBounds() throws Exception {
        Stage stage = FxTestSupport.callOnFx(Stage::new);
        FxTestSupport.runOnFx(() -> {
            WindowManager.restoreWindowBounds(stage, savedMaximized(), false, true);
            assertFalse(stage.isMaximized());
            assertEquals(NW, stage.getWidth());
            assertEquals(NH, stage.getHeight());
            stage.close();
        });
    }

    @Test
    void theFrameIsTheVisualBoundsOfTheScreenTheWindowOverlapsMost() {
        Rectangle2D left = new Rectangle2D(0, 0, 1000, 800);
        Rectangle2D leftVisual = new Rectangle2D(0, 25, 1000, 775);
        Rectangle2D right = new Rectangle2D(1000, 0, 1600, 900);
        Rectangle2D rightVisual = new Rectangle2D(1000, 0, 1600, 860);
        List<MaximizedOpen.ScreenArea> screens = List.of(
                new MaximizedOpen.ScreenArea(left, leftVisual), new MaximizedOpen.ScreenArea(right, rightVisual));

        assertEquals(rightVisual, MaximizedOpen.screenFor(new Rectangle2D(900, 100, 800, 600), screens, leftVisual));
        assertEquals(leftVisual, MaximizedOpen.screenFor(new Rectangle2D(100, 100, 800, 600), screens, rightVisual));
        assertEquals(leftVisual, MaximizedOpen.screenFor(null, screens, leftVisual), "no saved bounds: primary");
        assertEquals(
                rightVisual,
                MaximizedOpen.screenFor(new Rectangle2D(5000, 5000, 10, 10), screens, rightVisual),
                "off every screen: primary");
    }

    @Test
    void aWindowAboutTheFramesSizeIsWhereAppKitsUnzoomLeftIt() {
        Rectangle2D frame = new Rectangle2D(0, 30, 2497, 1410);
        assertTrue(MaximizedOpen.nearFrame(2477, 1390, frame), "AppKit's un-zoom shrinks it by ~20 px");
        assertFalse(MaximizedOpen.nearFrame(1000, 700, frame), "a real restore size");
    }
}
