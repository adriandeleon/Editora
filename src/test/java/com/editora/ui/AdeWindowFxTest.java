package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import com.editora.ade.AdeController;
import com.editora.command.KeymapManager;
import com.editora.config.AdeWindowState;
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
                AdeController ade = fx.windowManager.ade();
                if (ade != null) {
                    ade.close();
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

    private AdeController awaitAde() throws Exception {
        Await.until(
                () -> onFx(() ->
                        fx.windowManager.ade() != null && fx.windowManager.ade().isBuilt()),
                "the ADE window built once its state was read");
        return FxTestSupport.callOnFx(() -> fx.windowManager.ade());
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
            assertSame(ade, fx.windowManager.ade());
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
            assertNull(fx.windowManager.ade());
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

    @Test
    void theAdeKeepsItsSizeInItsOwnStateFile() throws Exception {
        start();
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
        AdeController first = awaitAde();
        FxTestSupport.runOnFx(() -> {
            first.stage().setWidth(1111);
            first.stage().setHeight(777);
            first.close();
        });
        assertTrue(fx.shared.flushWrites());
        Path file = fx.configDir.resolve("ade-state.json");
        assertTrue(Files.isRegularFile(file), "closing the ADE writes ade-state.json");
        AdeWindowState saved = fx.shared.readAdeState();
        assertEquals(1111, saved.width, 1);
        assertEquals(777, saved.height, 1);

        // The next ADE window opens at the saved size.
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
        AdeController second = awaitAde();
        FxTestSupport.runOnFx(() -> {
            assertNotNull(second.stage().getScene());
            assertEquals(1111, second.stage().getWidth(), 1);
            assertEquals(777, second.stage().getHeight(), 1);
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

    @Test
    void theQuitRuleIsTheSameForBothKinds() {
        assertTrue(WindowManager.quitsWhenWindowCloses(0, false, false));
        assertFalse(WindowManager.quitsWhenWindowCloses(1, false, false), "an IDE window is left");
        assertFalse(WindowManager.quitsWhenWindowCloses(0, true, false), "the ADE is left");
        assertFalse(WindowManager.quitsWhenWindowCloses(0, false, true), "an IDE window is still being built");
    }
}
