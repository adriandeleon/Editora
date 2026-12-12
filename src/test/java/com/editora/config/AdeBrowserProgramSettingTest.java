package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The program of the ADE's browser (docs/ade-browser.md): kept in settings.json across a restart; a file from before
 * it (v214) reads as blank, the first Chromium-family browser found, every other choice kept.
 */
class AdeBrowserProgramSettingTest {

    @TempDir
    Path dir;

    @Test
    void theProgramIsSavedAndReadBack() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        Settings s = first.load();
        assertEquals("", s.getAdeBrowserProgram(), "blank by default: the first one found");
        s.setAdeBrowserProgram("  /opt/chromium/chrome  ");
        assertEquals("/opt/chromium/chrome", s.getAdeBrowserProgram());
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();

        ConfigManager second = new ConfigManager(dir);
        try {
            assertEquals("/opt/chromium/chrome", second.load().getAdeBrowserProgram());
        } finally {
            second.shared().shutdown();
        }
        s.setAdeBrowserProgram(null);
        assertEquals("", s.getAdeBrowserProgram());
    }

    @Test
    void aSettingsFileFromBeforeItFindsTheBrowserAndKeepsEverythingElse() throws Exception {
        // A v214 file: no adeBrowserProgram. The v214→215 step is additive.
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 214, \"keymap\": \"emacs\", \"adeStartModes\": {\"claude-cli\": \"auto\"}}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertEquals("", read.getAdeBrowserProgram());
            assertEquals("emacs", read.getKeymap(), "the user's other choices are kept");
            assertEquals("auto", read.getAdeStartModes().get("claude-cli"));
            assertEquals(
                    Settings.SCHEMA_VERSION,
                    new ObjectMapper().valueToTree(read).get("schemaVersion").asInt());
            assertTrue(Settings.SCHEMA_VERSION >= 215, "a later schema reads it too");
        } finally {
            manager.shared().shutdown();
        }
    }
}
