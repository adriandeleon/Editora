package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's "Density" and "Reading width" (redesign P12; docs/ade-ui-design.md, "Density and reading width"):
 * Comfortable and Normal by default, how the window looked before; a choice is kept across a restart; a file from
 * before them (v220, or v221 with P11's reduced motion) reads as the defaults and keeps its other choices; an unknown value reads as the default.
 */
class AdeDensitySettingTest {

    @TempDir
    Path dir;

    @Test
    void choicesAreSavedAndReadBack() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        Settings s = first.load();
        assertEquals(Settings.ADE_DENSITY_COMFORTABLE, s.getAdeDensity(), "Comfortable by default");
        assertEquals(Settings.ADE_READING_NORMAL, s.getAdeReadingWidth(), "Normal (720 px) by default");
        s.setAdeDensity(Settings.ADE_DENSITY_COMPACT);
        s.setAdeReadingWidth(Settings.ADE_READING_WIDE);
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();

        ConfigManager second = new ConfigManager(dir);
        try {
            Settings read = second.load();
            assertEquals(Settings.ADE_DENSITY_COMPACT, read.getAdeDensity());
            assertEquals(Settings.ADE_READING_WIDE, read.getAdeReadingWidth());
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aSettingsFileFromBeforeThemReadsTheDefaults() throws Exception {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 220, \"keymap\": \"emacs\", \"adeAlwaysExpandWork\": true}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertEquals(Settings.ADE_DENSITY_COMFORTABLE, read.getAdeDensity());
            assertEquals(Settings.ADE_READING_NORMAL, read.getAdeReadingWidth());
            assertTrue(read.isAdeAlwaysExpandWork(), "the user's other choices are kept");
            assertEquals("emacs", read.getKeymap());
            assertTrue(Settings.SCHEMA_VERSION >= 222, "a later schema reads it too");
        } finally {
            manager.shared().shutdown();
        }
    }

    @Test
    void aSettingsFileFromP11sSchemaReadsTheDefaultsAndKeepsReduceMotion() throws Exception {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 221, \"adeReduceMotion\": true, \"keymap\": \"emacs\"}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertEquals(Settings.ADE_DENSITY_COMFORTABLE, read.getAdeDensity());
            assertEquals(Settings.ADE_READING_NORMAL, read.getAdeReadingWidth());
            assertTrue(read.isAdeReduceMotion(), "P11's choice is kept");
            assertEquals("emacs", read.getKeymap());
            assertTrue(Settings.SCHEMA_VERSION >= 222, "P12's fields came after P11's");
        } finally {
            manager.shared().shutdown();
        }
    }

    @Test
    void anUnknownValueReadsAsTheDefault() throws Exception {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 222, \"adeDensity\": \"cosy\", \"adeReadingWidth\": \"huge\"}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertEquals(Settings.ADE_DENSITY_COMFORTABLE, read.getAdeDensity());
            assertEquals(Settings.ADE_READING_NORMAL, read.getAdeReadingWidth());
            read.setAdeDensity(null);
            assertFalse(Settings.ADE_DENSITY_COMPACT.equals(read.getAdeDensity()));
        } finally {
            manager.shared().shutdown();
        }
    }
}
