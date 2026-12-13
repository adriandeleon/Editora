package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "Ask the agent to prefer Editora's tools" (agentPreferEditoraTools, schema 214): on by default, a v213 file without
 * it reads it on with every other choice kept, and a choice to turn it off survives a restart.
 */
class AgentPreferEditoraToolsSettingTest {

    @TempDir
    Path dir;

    @Test
    void aSettingsFileFromBeforeItAsksTheAgentAndKeepsTheUsersOtherChoices() throws Exception {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 213, \"keymap\": \"emacs\", \"agentEditoraTools\": false}");
        ConfigManager manager = new ConfigManager(dir);
        try {
            Settings read = manager.load();
            assertTrue(read.isAgentPreferEditoraTools(), "absent is the default, on");
            assertFalse(read.isAgentEditoraTools(), "the user's choice of tools is kept");
            assertEquals("emacs", read.getKeymap());
            assertEquals(
                    Settings.SCHEMA_VERSION,
                    new ObjectMapper().valueToTree(read).get("schemaVersion").asInt());
            assertTrue(Settings.SCHEMA_VERSION >= 214);
        } finally {
            manager.shared().shutdown();
        }
    }

    @Test
    void turnedOffItStaysOffAcrossARestart() throws Exception {
        assertTrue(new Settings().isAgentPreferEditoraTools(), "on for a new install");
        ConfigManager first = new ConfigManager(dir);
        Settings s = first.load();
        s.setAgentPreferEditoraTools(false);
        assertTrue(first.shared().saveSettings());
        first.shared().shutdown();

        ConfigManager second = new ConfigManager(dir);
        try {
            assertFalse(second.load().isAgentPreferEditoraTools());
        } finally {
            second.shared().shutdown();
        }
    }
}
