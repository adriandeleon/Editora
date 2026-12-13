package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's "Always expand the agent's work" switch (redesign P2, D1; docs/ade-transcript.md, "Turns"): off by
 * default, so a finished turn's work folds to its line; on is kept across a restart; a file from before it (v219)
 * reads as off.
 */
class AdeAlwaysExpandWorkSettingTest {

    @TempDir
    Path dir;

    @Test
    void onIsSavedAndReadBack() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        Settings s = first.load();
        assertFalse(s.isAdeAlwaysExpandWork(), "off by default");
        s.setAdeAlwaysExpandWork(true);
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();

        ConfigManager second = new ConfigManager(dir);
        try {
            assertTrue(second.load().isAdeAlwaysExpandWork());
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aSettingsFileFromBeforeItFoldsTheWork() throws Exception {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 219, \"keymap\": \"emacs\", \"adeKeepAwake\": false}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertFalse(read.isAdeAlwaysExpandWork());
            assertFalse(read.isAdeKeepAwake(), "the user's other choices are kept");
            assertEquals("emacs", read.getKeymap());
            assertTrue(Settings.SCHEMA_VERSION >= 220, "a later schema reads it too");
        } finally {
            manager.shared().shutdown();
        }
    }
}
