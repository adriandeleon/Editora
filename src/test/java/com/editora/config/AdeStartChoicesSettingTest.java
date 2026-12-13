package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's mode and model per agent (docs/ade-sessions.md, "Mode and model"): what a new session starts in, and what
 * each agent last offered, kept in settings.json across a restart in the agent's order; a file from before them (v212)
 * reads as none, every other choice kept.
 */
class AdeStartChoicesSettingTest {

    @TempDir
    Path dir;

    @Test
    void theStartChoicesAndTheKnownListsAreSavedAndReadBackInOrder() throws Exception {
        ConfigManager first = new ConfigManager(dir);
        Settings s = first.load();
        s.getAdeStartModes().put("claude-cli", "auto");
        s.getAdeStartModels().put("claude-cli", "opus");
        Map<String, String> modes = new LinkedHashMap<>();
        modes.put("ask", "Ask");
        modes.put("edit", "Edit");
        modes.put("plan", "Plan");
        modes.put("auto", "Auto");
        s.getAdeKnownModes().put("claude-cli", modes);
        s.getAdeKnownModels().put("claude-cli", Map.of("opus", "Opus"));
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();

        ConfigManager second = new ConfigManager(dir);
        try {
            Settings read = second.load();
            assertEquals("auto", read.getAdeStartModes().get("claude-cli"));
            assertEquals("opus", read.getAdeStartModels().get("claude-cli"));
            assertEquals(
                    List.of("ask", "edit", "plan", "auto"),
                    List.copyOf(read.getAdeKnownModes().get("claude-cli").keySet()),
                    "the agent's order");
            assertEquals("Opus", read.getAdeKnownModels().get("claude-cli").get("opus"));
        } finally {
            second.shared().shutdown();
        }
    }

    @Test
    void aSettingsFileFromBeforeThemStartsEveryAgentInItsOwnDefault() throws Exception {
        // A v212 file: no adeStartModes. The v212→213 step is additive: sessions start as they did.
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 212, \"keymap\": \"emacs\", \"adeSidebarSort\": \"status\"}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertEquals(Map.of(), read.getAdeStartModes());
            assertEquals(Map.of(), read.getAdeStartModels());
            assertEquals(Map.of(), read.getAdeKnownModes());
            assertEquals(Map.of(), read.getAdeKnownModels());
            assertEquals("emacs", read.getKeymap(), "the user's other choices are kept");
            assertEquals(
                    Settings.ADE_SORT_PROJECT,
                    read.getAdeSidebarSort(),
                    "By status is gone: an old status reads as the project tree (docs/ade-projects.md)");
            assertEquals(
                    Settings.SCHEMA_VERSION,
                    new ObjectMapper().valueToTree(read).get("schemaVersion").asInt());
            assertTrue(Settings.SCHEMA_VERSION >= 213, "the version that added them, or a later one");
        } finally {
            manager.shared().shutdown();
        }
    }
}
