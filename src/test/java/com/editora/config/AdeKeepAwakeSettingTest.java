package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's keep-awake switch (ADE UI/UX review 2026-12-11, W4; docs/ade-sessions.md): on by default, as the ADE always
 * held the computer awake; off is kept across a restart; a file from before it (v215) reads as on.
 */
class AdeKeepAwakeSettingTest {

    @TempDir
    Path dir;

    @Test
    void offIsSavedAndReadBack() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        Settings s = first.load();
        assertTrue(s.isAdeKeepAwake(), "on by default");
        s.setAdeKeepAwake(false);
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();

        ConfigManager second = new ConfigManager(dir);
        try {
            assertFalse(second.load().isAdeKeepAwake());
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aSettingsFileFromBeforeItKeepsTheComputerAwake() throws Exception {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 215, \"keymap\": \"emacs\", \"adeAutoAdvance\": false}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertTrue(read.isAdeKeepAwake());
            assertFalse(read.isAdeAutoAdvance(), "the user's other choices are kept");
            assertEquals("emacs", read.getKeymap());
            assertTrue(Settings.SCHEMA_VERSION >= 216, "a later schema reads it too");
        } finally {
            manager.shared().shutdown();
        }
    }
}
