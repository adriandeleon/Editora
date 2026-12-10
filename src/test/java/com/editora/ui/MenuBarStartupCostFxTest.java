package com.editora.ui;

import java.util.Map;

import com.editora.base.Os;
import com.editora.command.CommandRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the menu bar costs the first window's build. On macOS it is the system menu bar, built whole for AppKit, and
 * its rows carry their chords in their text: nothing to measure. Measuring them anyway made a font for every menu,
 * about 45 ms of the build there; refreshing the enablement of all ~300 rows once per build tool was another 26.
 */
@Tag("fx")
class MenuBarStartupCostFxTest {

    @AfterEach
    void restoreOs() {
        Os.override(null);
    }

    @Test
    void theSystemMenuBarMakesNoMeasuringFont() throws Exception {
        FxTestSupport.bootToolkit();
        Os.override(Os.Kind.MAC);
        int before = FxTestSupport.callOnFx(() -> MainMenuBar.measureFontLookups);
        MainMenuBar bar = FxTestSupport.callOnFx(() -> new MainMenuBar(
                new CommandRegistry(),
                Map::of,
                MenuBarStartupCostFxTest::allFeaturesOn,
                Chrome.PaletteContext::all,
                id -> {}));
        FxTestSupport.runOnFx(bar::refresh); // a keymap switch or a locale change
        assertTrue(FxTestSupport.callOnFx(bar::onSystemMenuBar), "built as the macOS system menu bar");
        assertEquals(before, (int) FxTestSupport.callOnFx(() -> MainMenuBar.measureFontLookups));
    }

    @Test
    void theInWindowBarStillMeasuresWhatItShows() throws Exception {
        FxTestSupport.bootToolkit();
        Os.override(Os.Kind.LINUX);
        MainMenuBar bar = FxTestSupport.callOnFx(() -> new MainMenuBar(
                new CommandRegistry(),
                Map::of,
                MenuBarStartupCostFxTest::allFeaturesOn,
                Chrome.PaletteContext::all,
                id -> {}));
        int before = FxTestSupport.callOnFx(() -> MainMenuBar.measureFontLookups);
        FxTestSupport.runOnFx(bar::buildAllRows); // every menu opened
        assertTrue(
                FxTestSupport.callOnFx(() -> MainMenuBar.measureFontLookups) > before,
                "its rows' titles and chords are lined up by measuring them");
    }

    @Test
    void simpleModeRefreshesTheMenuOnceForAllBuildTools() throws Exception {
        FxTestSupport.bootToolkit();
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            MainMenuBar bar = FxTestSupport.field(fx.controller, "menuBar");
            java.util.List<?> tools = FxTestSupport.field(fx.controller, "buildCoordinators");
            assertTrue(tools.size() > 1, "several build tools, each re-applied");
            int refreshes = FxTestSupport.callOnFx(() -> {
                int before = bar.enablementRefreshes;
                FxTestSupport.invoke(FxTestSupport.field(fx.controller, "chrome"), "applySimpleMode");
                return bar.enablementRefreshes - before;
            });
            assertEquals(1, refreshes);
        } finally {
            fx.dispose();
        }
    }

    private static Chrome.PaletteGates allFeaturesOn() {
        return new Chrome.PaletteGates(
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                java.util.Set.of(),
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                false);
    }
}
