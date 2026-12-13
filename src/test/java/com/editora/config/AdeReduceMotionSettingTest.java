package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's "Reduce motion in the ADE" switch (redesign P11; docs/ade-ui-design.md, "Motion"): off by default, so the
 * ADE follows the system's reduced-motion setting; on is kept across a restart; a file from before it (v220) reads as
 * off, keeping the user's other choices.
 */
class AdeReduceMotionSettingTest {

    @TempDir
    Path dir;

    @Test
    void onIsSavedAndReadBack() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        Settings s = first.load();
        assertFalse(s.isAdeReduceMotion(), "off by default");
        s.setAdeReduceMotion(true);
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();

        ConfigManager second = new ConfigManager(dir);
        try {
            assertTrue(second.load().isAdeReduceMotion());
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aSettingsFileFromBeforeItFollowsTheSystem() throws Exception {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 220, \"keymap\": \"emacs\", \"adeKeepAwake\": false}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertFalse(read.isAdeReduceMotion());
            assertFalse(read.isAdeKeepAwake(), "the user's other choices are kept");
            assertEquals("emacs", read.getKeymap());
            assertTrue(Settings.SCHEMA_VERSION >= 221, "a later schema reads it too");
        } finally {
            manager.shared().shutdown();
        }
    }
}
