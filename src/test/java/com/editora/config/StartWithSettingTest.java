package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "Start with" (docs/ade-launch.md): the IDE unless the user picks the ADE or both, kept in settings.json across a
 * restart, and the IDE for a settings file from before the setting existed or with a value it does not know.
 */
class StartWithSettingTest {

    @TempDir
    Path dir;

    @Test
    void theIdeUnlessTheAdeOrBothIsPicked() {
        Settings s = new Settings();
        assertEquals(Settings.START_WITH_IDE, s.getStartWith(), "the default is the IDE (decision 4)");
        s.setStartWith("ade");
        assertEquals(Settings.START_WITH_ADE, s.getStartWith());
        s.setStartWith(" BOTH ");
        assertEquals(Settings.START_WITH_BOTH, s.getStartWith(), "a hand edit's case and spaces are forgiven");
        s.setStartWith("editor");
        assertEquals(Settings.START_WITH_IDE, s.getStartWith(), "an unknown value is the IDE");
        s.setStartWith(null);
        assertEquals(Settings.START_WITH_IDE, s.getStartWith());
    }

    @Test
    void itIsSavedAndReadBackAcrossARestart() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        first.load().setStartWith(Settings.START_WITH_BOTH);
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();
        assertTrue(Files.readString(dir.resolve("settings.json")).contains("\"startWith\" : \"both\"")
                || Files.readString(dir.resolve("settings.json")).contains("\"startWith\":\"both\""));

        ConfigManager second = new ConfigManager(dir);
        try {
            assertEquals(Settings.START_WITH_BOTH, second.load().getStartWith());
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aSettingsFileFromBeforeTheSettingStartsWithTheIde() throws Exception {
        // A v208 file: no startWith key. The v208→209 step is additive, so the launch is what it was: the IDE.
        Files.writeString(dir.resolve("settings.json"), "{\"schemaVersion\": 208, \"keymap\": \"cua\"}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertEquals(Settings.START_WITH_IDE, read.getStartWith());
            assertEquals("cua", read.getKeymap(), "the user's other choices are kept");
            assertEquals(
                    Settings.SCHEMA_VERSION,
                    new ObjectMapper().valueToTree(read).get("schemaVersion").asInt());
        } finally {
            manager.shared().shutdown();
        }
    }

    @Test
    void anUnknownValueInTheFileIsTheIde() throws Exception {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": " + Settings.SCHEMA_VERSION + ", \"startWith\": \"tabs\"}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            assertEquals(Settings.START_WITH_IDE, manager.load().getStartWith());
        } finally {
            manager.shared().shutdown();
        }
    }
}
