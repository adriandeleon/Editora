package com.editora.ui;

import java.nio.file.Path;

import javafx.application.Application;

import com.editora.editor.UiZoom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * The app theme is app-wide (the user-agent stylesheet): a window a test makes starts in its own settings' theme, not
 * one an earlier test in the JVM left, and closing it puts the default back. SettingsModifiedFxTest picking Editora Dark
 * turned AdeVisualSystemFxTest's light transcript dark on the CI shard that ran the two together.
 */
@Tag("fx")
class FxWindowFixtureThemeFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void restore() throws Exception {
        FxTestSupport.runOnFx(() -> Themes.applyAppTheme(Themes.DEFAULT));
    }

    @Test
    void aWindowStartsInItsOwnThemeNotTheOneAnEarlierTestLeft() throws Exception {
        FxTestSupport.runOnFx(() -> Themes.applyAppTheme("Editora Dark")); // what an earlier test left
        try (FxWindowFixture fx = FxWindowFixture.create(dir.resolve("light"), shared -> {})) {
            String own = fx.shared.getSettings().getTheme();
            assertNotEquals("Editora Dark", own, "a fresh configuration's theme is not the one left behind");
            assertEquals(sheetOf(own), inForce(), "the window's own theme");
        }
        assertEquals(sheetOf(Themes.DEFAULT), inForce(), "closing it puts the default back");

        try (FxWindowFixture fx = FxWindowFixture.create(
                dir.resolve("dark"), shared -> shared.getSettings().setTheme("Dracula"))) {
            assertEquals(sheetOf("Dracula"), inForce(), "a theme its settings name");
        }
        assertEquals(sheetOf(Themes.DEFAULT), inForce(), "and closing that one puts the default back too");
    }

    /** The user-agent sheet theme {@code name} sets at the current UI zoom. */
    private static String sheetOf(String name) {
        return UiZoom.sheet(java.util.Objects.requireNonNull(Themes.stylesheetFor(name)));
    }

    private static String inForce() throws Exception {
        return FxTestSupport.callOnFx(Application::getUserAgentStylesheet);
    }
}
