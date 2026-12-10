package com.editora.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigManagerTest {

    @Test
    void missingFileYieldsDefaults(@TempDir Path dir) {
        ConfigManager config = new ConfigManager(dir);
        Settings settings = config.load();
        assertEquals("emacs", settings.getKeymap());
        assertEquals(4, settings.getTabSize());
    }

    @Test
    void savesAndReloadsSettingsAsJson(@TempDir Path dir) {
        ConfigManager config = new ConfigManager(dir);
        config.load();
        config.getSettings().setTabSize(8);
        config.getSettings().setTheme("light");
        config.save();

        Settings reloaded = new ConfigManager(dir).load();
        assertEquals(8, reloaded.getTabSize());
        assertEquals("light", reloaded.getTheme());
        assertTrue(Files.exists(dir.resolve("settings.json")));
    }

    @Test
    void partialJsonMergesOntoDefaults(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("settings.json"), "{\"fontSize\": 20}");
        Settings settings = new ConfigManager(dir).load();
        assertEquals(20, settings.getFontSize());
        assertEquals("emacs", settings.getKeymap()); // untouched default
    }

    /**
     * Decision 3 of docs/ade-projects.md dropped the ADE sidebar's By status grouping with no schema change: a file
     * that chose it reads cleanly, as the project tree, and keeps the rest of what it says.
     */
    @Test
    void anAdeSidebarSortedByStatusReadsAsTheProjectTree(@TempDir Path dir) throws IOException {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\": 212, \"adeSidebarSort\": \"status\", \"adeAutoAdvance\": false}");
        Settings settings = new ConfigManager(dir).load();
        assertEquals(Settings.ADE_SORT_PROJECT, settings.getAdeSidebarSort());
        assertFalse(settings.isAdeAutoAdvance(), "the file's other ADE settings are kept");
    }

    @Test
    void malformedJsonFallsBackToDefaults(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("settings.json"), "{ this is not JSON");
        Settings settings = new ConfigManager(dir).load();
        assertEquals(14, settings.getFontSize());
    }

    @Test
    void keyBindingsRoundTripInJson(@TempDir Path dir) {
        ConfigManager config = new ConfigManager(dir);
        config.load();
        config.getSettings().getKeyBindings().put("emacs", Map.of("file.save", List.of("C-x s", "f5")));
        config.getSettings().getKeyBindingsMacOnly().put("emacs", Map.of("edit.copy", List.of("Cmd-c")));
        config.save();

        Settings reloaded = new ConfigManager(dir).load();
        assertEquals(
                List.of("C-x s", "f5"), reloaded.getKeyBindings().get("emacs").get("file.save"));
        assertEquals(
                List.of("Cmd-c"), reloaded.getKeyBindingsMacOnly().get("emacs").get("edit.copy"));
    }

    @Test
    void legacyTomlIsMigratedAtomicallyToJson(@TempDir Path dir) throws IOException {
        Path legacy = dir.resolve("settings.toml");
        Settings old = new Settings();
        old.setFontSize(20);
        old.setTheme("light");
        old.setKeyBindings(Map.of("emacs", Map.of("file.save", List.of("C-x s"))));
        new TomlMapper().writeValue(legacy.toFile(), old);

        Settings settings = new ConfigManager(dir).load();

        assertEquals(20, settings.getFontSize());
        assertEquals("light", settings.getTheme());
        assertEquals(List.of("C-x s"), settings.getKeyBindings().get("emacs").get("file.save"));
        assertTrue(Files.exists(dir.resolve("settings.json")), "JSON replacement written");
        assertFalse(Files.exists(legacy), "the legacy name is retired only after the replacement is written");
        assertTrue(
                Files.exists(dir.resolve("settings.toml.migrated")),
                "but the file itself is kept: its comments and unmodelled keys exist nowhere else");
        var json = new ObjectMapper().readTree(dir.resolve("settings.json").toFile());
        assertEquals(20, json.get("fontSize").asInt());
        assertEquals("light", json.get("theme").asText());
        assertEquals(
                "C-x s",
                json.get("keyBindings").get("emacs").get("file.save").get(0).asText());
    }

    @Test
    void existingJsonWinsOverStaleLegacyToml(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("settings.json"), "{\"fontSize\": 18}");
        Files.writeString(dir.resolve("settings.toml"), "fontSize = 30\n");

        Settings settings = new ConfigManager(dir).load();

        assertEquals(18, settings.getFontSize());
        assertTrue(Files.exists(dir.resolve("settings.toml")), "unused legacy file is not touched");
    }

    @Test
    void workspaceStateRoundTripsAsJson(@TempDir Path dir) {
        ConfigManager config = new ConfigManager(dir);
        config.load();
        config.getWorkspaceState().getFoldedRegions().put("/tmp/a/Main.java", List.of(3, 9));
        config.getWorkspaceState().setOpenLeftToolWindow("project");
        config.save();

        assertTrue(Files.exists(dir.resolve("workspace-state.json")));
        ConfigManager reloaded = new ConfigManager(dir);
        reloaded.load();
        assertEquals(
                List.of(3, 9), reloaded.getWorkspaceState().getFoldedRegions().get("/tmp/a/Main.java"));
        assertEquals("project", reloaded.getWorkspaceState().getOpenLeftToolWindow());
    }

    @Test
    void sessionRoundTripsAsJson(@TempDir Path dir) {
        ConfigManager config = new ConfigManager(dir);
        config.load();
        WorkspaceState ws = config.getWorkspaceState();
        ws.getOpenFiles().add(new WorkspaceState.OpenFile("/tmp/a/Main.java", 150, true));
        ws.getOpenFiles().add(new WorkspaceState.OpenFile("/tmp/b/Util.java", 0, false));
        ws.setActiveFile("/tmp/b/Util.java");
        config.save();

        ConfigManager rc = new ConfigManager(dir);
        rc.load();
        assertEquals(2, rc.getWorkspaceState().getOpenFiles().size());
        assertEquals(
                "/tmp/a/Main.java", rc.getWorkspaceState().getOpenFiles().get(0).getPath());
        assertEquals(150, rc.getWorkspaceState().getOpenFiles().get(0).getCaret());
        assertTrue(rc.getWorkspaceState().getOpenFiles().get(0).isPinned());
        assertFalse(rc.getWorkspaceState().getOpenFiles().get(1).isPinned());
        assertEquals("/tmp/b/Util.java", rc.getWorkspaceState().getActiveFile());
    }
}
