package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE tray icon's settings (docs/ade-tray.md): the icon on, closing to the tray off and a login start behind the
 * icon on by default, all kept across a restart, and a settings file from before them (v222) read with those defaults and the user's other choices kept.
 */
class AdeTraySettingTest {

    @TempDir
    Path dir;

    @Test
    void theChoicesAreSavedAndReadBack() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        Settings s = first.load();
        assertTrue(s.isAdeTrayIcon(), "the icon is on by default");
        assertFalse(s.isAdeCloseToTray(), "closing the window closes it by default");
        assertTrue(s.isAdeStartInTray(), "a start at login comes up behind the icon by default");
        s.setAdeTrayIcon(false);
        s.setAdeCloseToTray(true);
        s.setAdeStartInTray(false);
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();

        ConfigManager second = new ConfigManager(dir);
        try {
            Settings read = second.load();
            assertFalse(read.isAdeTrayIcon());
            assertTrue(read.isAdeCloseToTray());
            assertFalse(read.isAdeStartInTray());
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aSettingsFileFromBeforeThemGetsTheDefaults() throws Exception {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 222, \"keymap\": \"emacs\", \"adeReduceMotion\": true}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertTrue(read.isAdeTrayIcon());
            assertFalse(read.isAdeCloseToTray());
            assertTrue(read.isAdeStartInTray());
            assertTrue(read.isAdeReduceMotion(), "the user's other choices are kept");
            assertEquals("emacs", read.getKeymap());
            assertTrue(Settings.SCHEMA_VERSION >= 223);
        } finally {
            manager.shared().shutdown();
        }
    }
}
