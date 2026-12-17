package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

import com.editora.ade.AdeController;
import com.editora.command.KeymapManager;
import com.editora.config.AdeWindowState;
import com.editora.editor.UiZoom;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE window beside the IDE (docs/ade-launch.md): opened from an IDE window by command and by its chord, the
 * IDE shown again from it, its state kept in {@code ade-state.json}, and the quit rule — the app quits when the last
 * window of either kind closes, and not before.
 */
@Tag("fx")
class AdeWindowFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private final AtomicInteger quits = new AtomicInteger();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.close();
                    // A quit (saveForQuit) leaves the stage to Platform.exit, and then close() does nothing more.
                    ade.stage().hide();
                }
            });
            fx.dispose();
        }
    }

    private void start() throws Exception {
        // CUA: the chord is Ctrl+Alt+A (⌘⌥A on macOS) rather than Emacs's C-x 5 a.
        fx = FxWindowFixture.create(
                dir.resolve("config"), shared -> shared.getSettings().setKeymap("cua"));
        FxTestSupport.runOnFx(() -> fx.windowManager.lastWindowClosed = quits::incrementAndGet);
    }

    /**
     * Saves an {@code ade-state.json} with the side pane open, as a window used before leaves it: a first launch starts
     * with it closed until a session shows (ADE UI/UX review 2026-12-11, V5), and these tests measure its column.
     */
    private void paneLeftOpen() throws Exception {
        AdeWindowState state = new AdeWindowState();
        state.paneVisible = true;
        fx.shared.saveAdeState(state);
        assertTrue(fx.shared.flushWrites());
    }

    /**
     * Opens the window and its side pane: a window opens with the pane closed and no session shown, so the pane is
     * opened by its command (P7 of docs/ade-redesign-proposals-2026-12-12.md: it never opens by itself).
     */
    private AdeController openWithPane() throws Exception {
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
        AdeController ade = awaitAde();
        FxTestSupport.runOnFx(() -> ade.registry().run(AdeWindow.paneCommand(AdeWindowState.PANES.getFirst())));
        return ade;
    }

    private AdeController awaitAde() throws Exception {
        Await.until(
                () -> onFx(() -> fx.ade() != null && fx.ade().isBuilt()),
                "the ADE window built once its state was read");
        return FxTestSupport.callOnFx(() -> fx.ade());
    }

    private int ideWindows() throws Exception {
        return FxTestSupport.callOnFx(
                () -> FxTestSupport.<List<?>>field(fx.windowManager, "windows").size());
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Presses the shared Open ADE / Show IDE chord in {@code scene}: Ctrl+Alt+A, or ⌘⌥A on macOS. */
    private static void pressFlipChord(Scene scene) throws Exception {
        boolean mac = KeymapManager.isMac();
        FxTestSupport.runOnFx(() -> Event.fireEvent(
                scene.getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "a", "a", KeyCode.A, false, !mac, true, mac)));
    }

    @Test
    void theIdeOpensTheAdeAndTheAppQuitsOnlyWhenTheLastWindowOfEitherKindCloses() throws Exception {
        start();
        // Window ▸ Open ADE in the IDE window.
        FxTestSupport.runOnFx(() -> fx.controller.registry.run("window.openAde"));
        AdeController ade = awaitAde();
        FxTestSupport.runOnFx(() -> {
            assertTrue(ade.stage().isShowing());
            assertTrue(ade.stage().getTitle().contains("ADE"), ade.stage().getTitle());
            // A second Open ADE brings the same window forward rather than opening another.
            fx.controller.registry.run("window.openAde");
            assertSame(ade, fx.ade());
        });

        // Closing the last IDE window is not a quit while the ADE is open.
        FxTestSupport.runOnFx(() -> assertTrue(fx.windowManager.requestClose(fx.controller)));
        assertEquals(0, ideWindows());
        FxTestSupport.runOnFx(() -> {
            assertTrue(ade.stage().isShowing(), "the ADE stays open");
            assertEquals(0, quits.get(), "no quit while the ADE is open");
        });

        // Show IDE window from the ADE, by its chord: with no IDE window open, it opens one.
        pressFlipChord(ade.stage().getScene());
        Await.until(
                () -> onFx(() -> !FxTestSupport.<List<?>>field(fx.windowManager, "windows")
                        .isEmpty()),
                "an IDE window opened from the ADE");

        // Closing the ADE with an IDE window open is not a quit either.
        FxTestSupport.runOnFx(() -> {
            ade.close();
            assertNull(fx.ade());
            assertFalse(ade.stage().isShowing());
            assertEquals(0, quits.get(), "no quit while an IDE window is open");
        });
    }

    @Test
    void closingTheAdeWhenItIsTheOnlyWindowQuits() throws Exception {
        start();
        FxTestSupport.runOnFx(() -> assertTrue(fx.windowManager.requestClose(fx.controller)));
        assertEquals(0, ideWindows());
        // What a launch with "Start with" ADE (or --ade) does: the ADE on the primary stage, no IDE window.
        Stage primary = FxTestSupport.callOnFx(Stage::new);
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(primary, dir));
        AdeController ade = awaitAde();
        FxTestSupport.runOnFx(() -> {
            assertSame(primary, ade.stage(), "an ADE-only launch builds the ADE on the primary stage");
            assertEquals(dir, ade.project());
            assertTrue(
                    ade.stage().getTitle().contains(dir.getFileName().toString()),
                    ade.stage().getTitle());
            ade.close();
            assertEquals(1, quits.get(), "the last window closed: the app quits");
        });
    }

    @Test
    void theIdesChordOpensTheAde() throws Exception {
        start();
        pressFlipChord(fx.controller.stage.getScene());
        AdeController ade = awaitAde();
        FxTestSupport.runOnFx(() -> assertTrue(ade.stage().isShowing()));
    }

    /**
     * The ADE scene draws with app.css and then the ADE's own ade.css (docs/ade-ui-design.md, "Visual system"), so its
     * rules win a tie with app.css's and its dialogs, built through Dialogs.styled, draw the same.
     */
    @Test
    void theAdeSceneLoadsAdeCssAfterAppCss() throws Exception {
        start();
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
        AdeController ade = awaitAde();
        FxTestSupport.runOnFx(() -> {
            List<String> sheets = UiZoom.bases(ade.stage().getScene().getStylesheets());
            int app = indexEndingWith(sheets, "/styles/app.css");
            int own = indexEndingWith(sheets, "/styles/ade.css");
            assertTrue(app >= 0, "app.css on the ADE scene: " + sheets);
            assertTrue(own > app, "ade.css after app.css on the ADE scene: " + sheets);
            javafx.scene.control.Dialog<?> dialog = Dialogs.styled(new javafx.scene.control.Dialog<>());
            assertTrue(
                    indexEndingWith(UiZoom.bases(dialog.getDialogPane().getStylesheets()), "/styles/ade.css") >= 0,
                    "a dialog takes ade.css too");
        });
    }

    private static int indexEndingWith(List<String> sheets, String tail) {
        for (int i = 0; i < sheets.size(); i++) {
            if (sheets.get(i).endsWith(tail)) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void theAdeKeepsItsSizeInItsOwnStateFile() throws Exception {
        start();
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
        AdeController first = awaitAde();
        FxTestSupport.runOnFx(() -> {
            first.stage().setWidth(911);
            first.stage().setHeight(577);
            first.close();
        });
        assertTrue(fx.shared.flushWrites());
        Path file = fx.configDir.resolve("ade-state.json");
        assertTrue(Files.isRegularFile(file), "closing the ADE writes ade-state.json");
        AdeWindowState saved = fx.shared.readAdeState();
        assertEquals(911, saved.width, 1);
        assertEquals(577, saved.height, 1);

        // The next ADE window opens at the saved size.
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
        AdeController second = awaitAde();
        FxTestSupport.runOnFx(() -> {
            assertNotNull(second.stage().getScene());
            assertEquals(911, second.stage().getWidth(), 1);
            assertEquals(577, second.stage().getHeight(), 1);
        });
    }

    @Test
    void anIdeQuitSavesTheAdesStateToo() throws Exception {
        start();
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
        AdeController ade = awaitAde();
        FxTestSupport.runOnFx(() -> {
            ade.stage().setWidth(1234);
            // app.quit ends in Platform.exit, which fires no close request: the quit itself saves the ADE.
            assertTrue(fx.windowManager.confirmCloseAllWindows());
            assertTrue(ade.isClosed());
        });
        assertTrue(fx.shared.flushWrites());
        assertEquals(1234, fx.shared.readAdeState().width, 1);
    }

    /** The ADE's sidebar and side pane widths now, as laid out. FX thread. */
    private static double[] columnWidths(AdeController ade) {
        AdeWindow.Content content = ade.content();
        assertNotNull(content);
        Region pane = (Region) ade.stage().getScene().lookup(".ade-side-pane");
        return new double[] {content.sidebar().getWidth(), pane == null ? 0 : pane.getWidth()};
    }

    /** Waits until the ADE's sidebar and side pane are laid out {@code sidebar} and {@code pane} wide. */
    private static void awaitColumns(AdeController ade, double sidebar, double pane, String what) throws Exception {
        try {
            FxTestSupport.awaitFxCondition(
                    () -> {
                        double[] w = columnWidths(ade);
                        return Math.abs(w[0] - sidebar) < 1 && Math.abs(w[1] - pane) < 1;
                    },
                    what);
        } catch (AssertionError e) {
            double[] w = FxTestSupport.callOnFx(() -> columnWidths(ade));
            throw new AssertionError(what + ": sidebar " + w[0] + ", pane " + w[1], e);
        }
    }

    @Test
    void theColumnsKeepTheirSavedWidthsAcrossReopens() throws Exception {
        start();
        paneLeftOpen();
        for (int round = 0; round < 3; round++) {
            AdeController ade = openWithPane();
            // Each open used to lose half a divider (2 px) from each side column: 260 → 258 → 256.
            awaitColumns(ade, 260, 480, "the sidebar 260 and the pane 480 wide, round " + round);
            FxTestSupport.runOnFx(ade::close);
            assertTrue(fx.shared.flushWrites());
            AdeWindowState saved = fx.shared.readAdeState();
            assertEquals(260, saved.sidebarWidth, 0.5, "saved sidebar width, round " + round);
            assertEquals(480, saved.paneWidth, 0.5, "saved pane width, round " + round);
        }
    }

    @Test
    void theSideColumnsKeepTheirWidthsWhenTheSplitIsFirstLaidOutNarrower() throws Exception {
        start();
        paneLeftOpen();
        AdeController ade = openWithPane();
        awaitColumns(ade, 260, 480, "the saved widths at the start");
        // Windows at 200 % lays the split out narrower than the window first, then grows it: the columns used to
        // keep the fractions of the narrow width (a 45 % sidebar beside a transcript a few words wide).
        FxTestSupport.runOnFx(() -> ade.stage().setWidth(700));
        // Wait for the narrow layout itself, not just the window's width: the test used to widen the window again
        // before the split had laid its columns out narrow, and then passed whatever the widening did. Once the
        // columns were laid out narrow, the skin's resize pass gave all the growth to the transcript and the pane
        // stayed 316 wide.
        // Below 1,100 px the pane lies over the transcript (P7): the split lays out its sidebar alone, narrow.
        FxTestSupport.awaitFxCondition(
                () -> ade.paneOverlaid() && columnWidths(ade)[0] > 0, "the columns laid out narrow");
        FxTestSupport.runOnFx(() -> ade.stage().setWidth(1280));
        awaitColumns(ade, 260, 480, "the saved widths once the window is wide again");
    }

    @Test
    void theSideColumnsKeepTheirWidthsWhenTheWindowWasNarrowerThanTheirMinimums() throws Exception {
        start();
        paneLeftOpen();
        AdeController ade = openWithPane();
        awaitColumns(ade, 260, 480, "the saved widths at the start");
        // Narrower than the columns' minimums together: SplitPaneSkin then sets every column from its minimum, a
        // path of its own. Before the dividers were set after the skin's resize pass, the columns kept those
        // minimums (sidebar 160, pane 280) once the window was wide again.
        FxTestSupport.runOnFx(() -> ade.stage().setWidth(400));
        FxTestSupport.awaitFxCondition(() -> columnWidths(ade)[0] < 200, "the columns laid out at their minimums");
        FxTestSupport.runOnFx(() -> ade.stage().setWidth(1280));
        awaitColumns(ade, 260, 480, "the saved widths once the window is wide again");
    }

    @Test
    void aHiddenSidebarGivesItsRoomToTheTranscript() throws Exception {
        start();
        paneLeftOpen();
        AdeController ade = openWithPane();
        FxTestSupport.awaitFxCondition(() -> columnWidths(ade)[0] > 0, "the columns laid out");
        FxTestSupport.runOnFx(() -> ade.registry().run(AdeController.TOGGLE_SIDEBAR));
        // The transcript starts at the window's left edge: no empty column where the sidebar was.
        FxTestSupport.awaitFxCondition(
                () -> !ade.sidebarShown() && transcriptLeft(ade) < 10, "the transcript at the left edge");

        FxTestSupport.runOnFx(ade::close);
        assertTrue(fx.shared.flushWrites());
        assertFalse(fx.shared.readAdeState().sidebarVisible);
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
        AdeController again = awaitAde();
        FxTestSupport.awaitFxCondition(
                () -> !again.sidebarShown() && transcriptLeft(again) < 10, "reopened with the sidebar hidden");

        FxTestSupport.runOnFx(() -> {
            again.registry().run(AdeWindow.paneCommand(AdeWindowState.PANES.getFirst())); // opens closed (P7)
            again.registry().run(AdeController.TOGGLE_SIDEBAR);
        });
        awaitColumns(again, 260, 480, "the sidebar back at its width");
    }

    @Test
    void theToggleChatsChordHidesTheSidebar() throws Exception {
        start();
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
        AdeController ade = awaitAde();
        FxTestSupport.awaitFxCondition(ade::sidebarShown, "the sidebar shown");
        // Ctrl+Shift+Period (⌘⇧. on macOS): the keymaps said "C-S-period", a key the dispatcher never names.
        boolean mac = KeymapManager.isMac();
        Scene scene = FxTestSupport.callOnFx(() -> ade.stage().getScene());
        FxTestSupport.runOnFx(() -> Event.fireEvent(
                scene.getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, ">", ".", KeyCode.PERIOD, true, !mac, false, mac)));
        FxTestSupport.awaitFxCondition(() -> !ade.sidebarShown(), "the chord hid the sidebar");
    }

    @Test
    void aHiddenSidePaneGivesItsRoomToTheTranscript() throws Exception {
        start();
        paneLeftOpen();
        AdeController ade = openWithPane();
        FxTestSupport.awaitFxCondition(() -> columnWidths(ade)[0] > 0, "the columns laid out");
        String pane = FxTestSupport.callOnFx(ade::paneShown);
        assertNotNull(pane);
        // The pane shows but the focus is elsewhere: its key moves into it, then hides it (ADE UI/UX review, W21).
        FxTestSupport.runOnFx(() -> ade.registry().run(AdeController.NEXT_REGION)); // out of the pane it opened in
        FxTestSupport.runOnFx(() -> ade.registry().run(AdeWindow.paneCommand(pane)));
        FxTestSupport.runOnFx(() -> assertEquals(pane, ade.paneShown(), "the first press focuses the pane"));
        FxTestSupport.runOnFx(() -> ade.registry().run(AdeWindow.paneCommand(pane)));
        // The transcript reaches the split's right edge: no empty column where the pane was.
        FxTestSupport.awaitFxCondition(
                () -> ade.paneShown() == null && transcriptRightGap(ade) < 10, "the transcript at the right edge");
        FxTestSupport.runOnFx(() -> ade.registry().run(AdeWindow.paneCommand(pane)));
        awaitColumns(ade, 260, 480, "the pane back at its width");
    }

    /** How far the ADE's middle column ends from the right edge of the columns, in pixels. FX thread. */
    private static double transcriptRightGap(AdeController ade) {
        AdeWindow.Content content = ade.content();
        assertNotNull(content);
        Region center = content.center();
        Region split = (Region) ade.stage().getScene().lookup(".ade-columns");
        double right = center.localToScene(center.getWidth(), 0).getX();
        return split.localToScene(split.getWidth(), 0).getX() - right;
    }

    /** Where the ADE's middle column starts, in scene coordinates. FX thread. */
    private static double transcriptLeft(AdeController ade) {
        AdeWindow.Content content = ade.content();
        assertNotNull(content);
        return content.center().localToScene(0, 0).getX();
    }

    @Test
    void theQuitRuleIsTheSameForBothKinds() {
        assertTrue(WindowManager.quitsWhenWindowCloses(0, false, false));
        assertFalse(WindowManager.quitsWhenWindowCloses(1, false, false), "an IDE window is left");
        assertFalse(WindowManager.quitsWhenWindowCloses(0, true, false), "the ADE is left");
        assertFalse(WindowManager.quitsWhenWindowCloses(0, false, true), "an IDE window is still being built");
    }
}
