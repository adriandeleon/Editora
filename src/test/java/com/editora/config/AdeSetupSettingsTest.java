package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's setup settings (ADE vs Claude Code Desktop, G14; docs/ade-worktrees.md, "The branch prefix"): the branch
 * prefix of a new session's worktree, {@code agent/} by default and possibly empty, and archive on merge, on by default
 * as the ADE always archived. Both are kept across a restart; a file from before them (v216) reads as the defaults; a
 * v217 file an older build set aside is restored with both when this build runs again.
 */
class AdeSetupSettingsTest {

    @TempDir
    Path dir;

    @Test
    void theDefaultsAreTheOldBehaviour() {
        Settings s = new Settings();
        assertEquals("agent/", s.getAdeBranchPrefix());
        assertEquals(Settings.ADE_BRANCH_PREFIX_DEFAULT, s.getAdeBranchPrefix());
        assertTrue(s.isAdeArchiveOnMerge());
    }

    @Test
    void thePrefixIsTrimmedMayBeEmptyAndNullIsTheDefault() {
        Settings s = new Settings();
        s.setAdeBranchPrefix("  me/  ");
        assertEquals("me/", s.getAdeBranchPrefix());
        s.setAdeBranchPrefix("");
        assertEquals("", s.getAdeBranchPrefix(), "no prefix at all");
        s.setAdeBranchPrefix(null);
        assertEquals("agent/", s.getAdeBranchPrefix());
    }

    @Test
    void bothAreSavedAndReadBack() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        Settings s = first.load();
        s.setAdeBranchPrefix("");
        s.setAdeArchiveOnMerge(false);
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();

        ConfigManager second = new ConfigManager(dir);
        try {
            Settings read = second.load();
            assertEquals("", read.getAdeBranchPrefix(), "an empty prefix stays empty, not the default");
            assertFalse(read.isAdeArchiveOnMerge());
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aSettingsFileFromBeforeThemReadsAsTheDefaults() throws Exception {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 216, \"keymap\": \"emacs\", \"adeKeepAwake\": false}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertEquals("agent/", read.getAdeBranchPrefix());
            assertTrue(read.isAdeArchiveOnMerge());
            assertFalse(read.isAdeKeepAwake(), "the user's other choices are kept");
            assertEquals("emacs", read.getKeymap());
            assertTrue(Settings.SCHEMA_VERSION >= 217, "v216 → v217 added them");
        } finally {
            manager.shared().shutdown();
        }
    }

    @Test
    void aCopyAnOlderBuildSetAsideIsRestoredWithBoth() throws Exception {
        // An older build (v216) ran once: it moved this build's file aside and started from defaults.
        Files.writeString(
                dir.resolve("settings.json.v217.bak"),
                "{\"schemaVersion\": 217, \"adeBranchPrefix\": \"me/\", \"adeArchiveOnMerge\": false}");
        Files.writeString(dir.resolve("settings.json"), "{\"schemaVersion\": 216}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertEquals("me/", read.getAdeBranchPrefix());
            assertFalse(read.isAdeArchiveOnMerge());
            assertFalse(Files.exists(dir.resolve("settings.json.v217.bak")), "moved back in place");
        } finally {
            manager.shared().shutdown();
        }
    }
}
