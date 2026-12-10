package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import javafx.scene.Node;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.StackPane;
import javafx.stage.StageStyle;

import com.editora.ade.AdeController;
import com.editora.base.Os;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * WIN-03 (Pauta 6.2.0) for the ADE window, as {@link ExtendedWindowDefaultFxTest} holds it for the IDE window: with
 * the settings a new install starts with, the ADE window on Windows and Linux is {@code StageStyle.EXTENDED} with a
 * {@link HeaderBar} that holds the menu bar; on macOS it is decorated and its menus are the system menu bar.
 */
@Tag("fx")
class AdeExtendedWindowFxTest {

    @AfterEach
    void reset() {
        Os.override(null);
    }

    /** What the ADE window built with the default setting looks like on {@code os}. */
    private record Shell(StageStyle style, Node top, MenuBar menuBar) {}

    private static Shell adeOn(Os.Kind os) throws Exception {
        FxTestSupport.bootToolkit();
        Os.override(os);
        Path dir = Files.createTempDirectory("editora-ade-win03");
        try (FxWindowFixture fx = FxWindowFixture.createWithDefaultWindowStyle(dir, shared -> {})) {
            FxTestSupport.runOnFx(() -> fx.windowManager.openAde(null));
            Await.until(
                    () -> {
                        try {
                            return FxTestSupport.callOnFx(() -> fx.windowManager.ade() != null
                                    && fx.windowManager.ade().isBuilt());
                        } catch (Exception e) {
                            return false;
                        }
                    },
                    "the ADE window built");
            return FxTestSupport.callOnFx(() -> {
                AdeController ade = fx.windowManager.ade();
                StackPane sceneRoot = (StackPane) ade.stage().getScene().getRoot();
                BorderPane root = (BorderPane) sceneRoot.getChildren().getFirst();
                MenuBar bar = (MenuBar) ade.stage().getScene().lookup(".ade-menu-bar");
                Shell shell = new Shell(ade.stage().getStyle(), root.getTop(), bar);
                ade.close();
                return shell;
            });
        }
    }

    @Test
    void theMenuBarIsInTheTitleBarOnLinux() throws Exception {
        assertInTheTitleBar(adeOn(Os.Kind.LINUX));
    }

    @Test
    void theMenuBarIsInTheTitleBarOnWindows() throws Exception {
        assertInTheTitleBar(adeOn(Os.Kind.WINDOWS));
    }

    @Test
    void onMacOsTheMenusAreTheSystemMenuBarAndTheHeaderHoldsNone() throws Exception {
        Shell mac = adeOn(Os.Kind.MAC);
        assertEquals(StageStyle.DECORATED, mac.style());
        assertFalse(mac.top() instanceof HeaderBar, "no header bar, so no header holds menus");
        assertTrue(mac.menuBar().isUseSystemMenuBar(), "the menus are on the system menu bar");
    }

    private static void assertInTheTitleBar(Shell shell) {
        assertEquals(StageStyle.EXTENDED, shell.style());
        assertTrue(shell.top() instanceof HeaderBar, "the window's top is the title bar: " + shell.top());
        assertSame(shell.menuBar(), ((HeaderBar) shell.top()).getLeft(), "the title bar holds the menu bar");
        assertFalse(shell.menuBar().isUseSystemMenuBar());
    }
}
