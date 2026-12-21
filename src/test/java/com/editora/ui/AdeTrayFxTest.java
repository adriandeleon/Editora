package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import com.editora.ade.AdeController;
import com.editora.testkit.Await;
import com.editora.tray.Tray;
import com.editora.tray.TrayView;
import com.editora.tray.Trays;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE window's tray icon (docs/ade-tray.md) with a fake tray in place of the desktop's: the icon comes with the
 * window and shows its sessions; with "keeps it in the tray" on, the close button and the Close command hide the window
 * and the app does not quit; Show ADE, and the icon going away, bring it back, and the window then says why there is no
 * icon; turning the icon off removes it, and the window then closes as before.
 */
@Tag("fx")
class AdeTrayFxTest {

    @TempDir
    Path dir;

    private @Nullable FxWindowFixture fx;
    private final AtomicInteger quits = new AtomicInteger();
    private final FakeTray tray = new FakeTray();
    private boolean implicitExit;

    /** Stands in for the desktop's tray: keeps what it is shown and told, and says it is on screen at once. */
    static final class FakeTray implements Tray {
        final List<TrayView> views = new CopyOnWriteArrayList<>();
        volatile Tray.@Nullable Events events;
        volatile boolean disposed;
        final AtomicInteger made = new AtomicInteger();
        /** What the desktop answers: the icon is up, or, with a reason, none comes. */
        volatile @Nullable String noIconBecause;

        @Nullable
        Tray make(Tray.Events e) {
            events = e;
            disposed = false;
            made.incrementAndGet();
            String reason = noIconBecause;
            e.availability(reason == null, reason == null ? "" : reason);
            return this;
        }

        @Override
        public void show(TrayView view) {
            views.add(view);
            Await.changed();
        }

        @Override
        public void dispose() {
            disposed = true;
        }

        @Override
        public String backend() {
            return "fake";
        }

        Tray.Events events() {
            Tray.Events e = events;
            if (e == null) {
                throw new AssertionError("no tray was made");
            }
            return e;
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeTray.get().detach();
            AdeTray.factory = Trays::create;
            Platform.setImplicitExit(implicitExit);
        });
        FxWindowFixture f = fx;
        if (f != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = f.ade();
                if (ade != null) {
                    f.shared.getSettings().setAdeCloseToTray(false);
                    ade.close();
                    ade.stage().hide();
                }
            });
            f.dispose();
        }
    }

    private AdeController open() throws Exception {
        return open(false, true);
    }

    /** Opens the ADE window, as {@code --minimized} does when {@code minimized}, with the tray icon on or off. */
    private AdeController open(boolean minimized, boolean icon) throws Exception {
        FxWindowFixture f = FxWindowFixture.create(dir.resolve("config"), shared -> {
            shared.getSettings().setKeymap("cua");
            shared.getSettings().setAdeCloseToTray(true);
            shared.getSettings().setAdeTrayIcon(icon);
        });
        fx = f;
        FxTestSupport.runOnFx(() -> {
            implicitExit = Platform.isImplicitExit();
            f.windowManager.lastWindowClosed = quits::incrementAndGet;
            AdeTray.factory = tray::make;
            f.windowManager.openAde(null, null, minimized);
        });
        Await.until(() -> onFx(() -> f.ade() != null && f.ade().isBuilt()), "the ADE window is built");
        return FxTestSupport.callOnFx(f::ade);
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void closingHidesTheWindowInTheTrayAndShowAdeBringsItBack() throws Exception {
        AdeController ade = open();
        Stage stage = FxTestSupport.callOnFx(ade::stage);
        Await.until(() -> !tray.views.isEmpty(), "the icon shows the window's sessions");
        assertEquals(TrayView.State.IDLE, tray.views.getLast().state(), "no session: an idle icon");
        Await.until(() -> onFx(() -> AdeTray.get().available()), "the tray said the icon is on screen");

        // The close button: hidden, not closed, and the app does not quit.
        FxTestSupport.runOnFx(() -> stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST)));
        FxTestSupport.runOnFx(() -> {
            assertFalse(stage.isShowing(), "the window hid in the tray");
            assertFalse(ade.isClosed(), "its sessions go on");
            assertTrue(AdeTray.get().hidden());
            assertFalse(Platform.isImplicitExit(), "the last window hiding does not end the app");
            assertFalse(tray.disposed);
        });
        assertEquals(0, quits.get());

        // Show ADE from the icon's menu.
        tray.events().chosen(AdeTray.SHOW);
        Await.until(() -> onFx(stage::isShowing), "Show ADE brings the window back");
        FxTestSupport.runOnFx(() -> {
            assertFalse(AdeTray.get().hidden());
            assertEquals(implicitExit, Platform.isImplicitExit(), "the app's exit rule is given back");
        });

        // The Close command hides it too; the icon going away brings it back, or it could not be reached.
        FxTestSupport.runOnFx(ade::close);
        FxTestSupport.runOnFx(() -> assertFalse(stage.isShowing()));
        tray.events().availability(false, "the panel went away");
        Await.until(() -> onFx(stage::isShowing), "a window hidden in an icon that went comes back");
        FxTestSupport.runOnFx(() -> {
            assertFalse(ade.isClosed());
            assertEquals(
                    tr("ade.tray.none", "the panel went away"),
                    ade.echoText(),
                    "the window says why there is no icon, and that closing it closes it (TRAY-02)");
        });
    }

    @Test
    void turningTheIconOffClosesTheWindowAsBefore() throws Exception {
        AdeController ade = open();
        Await.until(() -> onFx(() -> AdeTray.get().available()), "the icon is on screen");

        // "Show an icon in the system tray" off: the icon goes, and closing the window closes it.
        FxTestSupport.runOnFx(() -> {
            fx.shared.getSettings().setAdeTrayIcon(false);
            AdeTray.get().settingsApplied(fx.shared.getSettings());
        });
        assertTrue(tray.disposed, "the icon went with the setting");
        FxTestSupport.runOnFx(ade::close);
        FxTestSupport.runOnFx(() -> {
            assertTrue(ade.isClosed(), "with no icon the window closes");
            assertFalse(AdeTray.get().hidden());
        });
        assertEquals(1, tray.made.get(), "no icon is made again for a closed window");
    }

    @Test
    void aMinimizedStartWaitsBehindTheIconUntilShowAde() throws Exception {
        // --minimized, what the start-at-login entry runs (Pauta TRAY-05).
        AdeController ade = open(true, true);
        Stage stage = FxTestSupport.callOnFx(ade::stage);
        Await.until(() -> onFx(() -> AdeTray.get().hidden()), "the window hid behind the icon once it was up");
        FxTestSupport.runOnFx(() -> {
            assertFalse(stage.isShowing());
            assertFalse(Platform.isImplicitExit(), "the hidden window does not end the app");
        });
        assertEquals(0, quits.get());

        tray.events().chosen(AdeTray.SHOW);
        Await.until(() -> onFx(stage::isShowing), "Show ADE brings it forward");
        FxTestSupport.runOnFx(() -> assertFalse(stage.isIconified(), "and no longer minimized"));
    }

    @Test
    void aMinimizedStartWhereNoIconComesShowsTheWindowAndSaysWhy() throws Exception {
        tray.noIconBecause = "no StatusNotifierWatcher on the session bus";
        AdeController ade = open(true, true);
        Stage stage = FxTestSupport.callOnFx(ade::stage);
        Await.until(
                () -> onFx(() -> stage.isShowing() && !stage.isIconified()),
                "with no icon the window is shown after all");
        FxTestSupport.runOnFx(() -> {
            assertFalse(AdeTray.get().hidden());
            assertEquals(tr("ade.tray.none", "no StatusNotifierWatcher on the session bus"), ade.echoText());
        });
    }

    @Test
    void aMinimizedStartWithTheIconOffStaysMinimized() throws Exception {
        AdeController ade = open(true, false);
        Stage stage = FxTestSupport.callOnFx(ade::stage);
        FxTestSupport.runOnFx(() -> {
            assertTrue(stage.isShowing(), "on the taskbar or in the Dock");
            assertTrue(stage.isIconified(), "minimized: no icon was asked for");
            assertFalse(AdeTray.get().hidden());
        });
        assertEquals(0, tray.made.get(), "no icon is made");
    }
}
