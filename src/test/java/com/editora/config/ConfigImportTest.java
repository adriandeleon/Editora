package com.editora.config;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import com.editora.config.ConfigImport.Part;
import com.editora.config.ConfigImport.Refused;
import com.editora.config.migration.ConfigMigrations;
import com.editora.config.migration.ConfigSchema;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Import Configuration's checks and its effect on a config folder (a temp folder; never the real one). */
class ConfigImportTest {

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private static final LocalDateTime WHEN = LocalDateTime.of(2026, 10, 18, 9, 30, 0);

    @TempDir
    Path tmp;

    private Path zip(Map<String, byte[]> entries) throws IOException {
        Path zip = Files.createTempFile(tmp, "export-", ".zip");
        try (OutputStream out = Files.newOutputStream(zip);
                ZipOutputStream zos = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue());
                zos.closeEntry();
            }
        }
        return zip;
    }

    private static byte[] text(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static String settingsJson(Map<String, Object> values) throws IOException {
        Map<String, Object> all = new LinkedHashMap<>();
        all.put("schemaVersion", Settings.SCHEMA_VERSION);
        all.putAll(values);
        return JSON.writeValueAsString(all);
    }

    private Refused refused(Map<String, byte[]> entries) throws IOException {
        Path zip = zip(entries);
        return assertThrows(Refused.class, () -> ConfigImport.scan(zip, JSON));
    }

    @Test
    void entryNamesThatLeaveTheFolderAreUnsafe() {
        assertTrue(ConfigImport.isSafeName("settings.json"));
        assertTrue(ConfigImport.isSafeName("snippets/java.json"));
        assertTrue(ConfigImport.isSafeName("themes/"));
        for (String bad : List.of(
                "../settings.json", "snippets/../../x", "/etc/passwd", "C:/x", "a\\b", "a//b", "./x", "", "x\0y")) {
            assertFalse(ConfigImport.isSafeName(bad), bad);
        }
    }

    @Test
    void whatIsNotAnEditoraExportIsRefusedBeforeAnythingIsWritten() throws Exception {
        Path notZip = Files.writeString(tmp.resolve("notes.zip"), "plain text");
        assertEquals(
                Refused.Reason.NOT_A_ZIP,
                assertThrows(Refused.class, () -> ConfigImport.scan(notZip, JSON))
                        .reason());
        assertEquals(
                Refused.Reason.NOT_AN_EXPORT,
                refused(Map.of("README.md", text("hi"))).reason());
        assertEquals(
                Refused.Reason.NOT_AN_EXPORT,
                refused(Map.of("settings.json", text("[1, 2]"))).reason());
        byte[] settings = text(settingsJson(Map.of()));
        Refused traversal = refused(Map.of("settings.json", settings, "../outside.txt", text("x")));
        assertEquals(Refused.Reason.UNSAFE_PATH, traversal.reason());
        assertEquals("../outside.txt", traversal.entry());
        assertEquals(
                Refused.Reason.UNSAFE_PATH,
                refused(Map.of("settings.json", settings, "/abs.json", text("x")))
                        .reason());
        assertEquals(
                Refused.Reason.NEWER_VERSION,
                refused(Map.of("settings.json", text("{\"schemaVersion\": 99999}")))
                        .reason());
    }

    @Test
    void anOversizedEntryIsRefusedByItsRealSizeNotItsHeader() throws Exception {
        Path zip = Files.createTempFile(tmp, "bomb-", ".zip");
        try (OutputStream out = Files.newOutputStream(zip);
                ZipOutputStream zos = new ZipOutputStream(out)) {
            zos.putNextEntry(new ZipEntry("settings.json"));
            zos.write(text(settingsJson(Map.of())));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("snippets/huge.json"));
            byte[] zeros = new byte[1 << 20];
            for (long written = 0; written <= ConfigImport.MAX_ENTRY_BYTES; written += zeros.length) {
                zos.write(zeros); // compresses to almost nothing: only the inflated size gives it away
            }
            zos.closeEntry();
        }
        Refused r = assertThrows(Refused.class, () -> ConfigImport.scan(zip, JSON));
        assertEquals(Refused.Reason.TOO_LARGE, r.reason());
        assertEquals("snippets/huge.json", r.entry());
    }

    @Test
    void theZipIsSortedIntoPartsAndThisComputersOwnStateIsLeftOut() throws Exception {
        Path cfg = Files.createDirectories(tmp.resolve("cfg"));
        Files.createDirectories(cfg.resolve("snippets"));
        Files.writeString(cfg.resolve("snippets/java.json"), "{}");
        Files.writeString(cfg.resolve("snippets/go.json"), "{}");
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("settings.json", text(settingsJson(Map.of("fontSize", 20, "keymap", "default"))));
        entries.put("snippets/java.json", text("{\"a\":1}"));
        entries.put("snippets/python.json", text("{}"));
        entries.put("workspace-state.json", text("{}"));
        entries.put("trusted-folders.json", text("{}"));
        entries.put("history/index.json", text("{}"));
        entries.put("plugins/lsp/jdtls/x.jar", text("bin")); // a built-in tool folder: never a plugin
        ConfigImport.Scan scan = ConfigImport.scan(zip(entries), JSON);

        assertEquals(
                List.of(
                        "history/index.json",
                        "plugins/lsp/jdtls/x.jar",
                        "trusted-folders.json",
                        "workspace-state.json"),
                new ArrayList<>(scan.leftOut()));
        Map<Part, ConfigImport.Summary> byPart = new LinkedHashMap<>();
        scan.summaries(cfg).forEach(s -> byPart.put(s.part(), s));
        assertEquals(new ConfigImport.Summary(Part.SNIPPETS, 2, 1, 1, 1), byPart.get(Part.SNIPPETS));
        assertTrue(byPart.get(Part.PREFERENCES).available());
        assertTrue(byPart.get(Part.KEY_BINDINGS).available(), "the zip names a keymap");
        assertFalse(byPart.get(Part.EXTERNAL_TOOLS).available());
        assertFalse(byPart.get(Part.MACROS).available());
    }

    @Test
    void theTickedPartsReplaceTheirsHereAndNothingElseChanges() throws Exception {
        Path cfg = Files.createDirectories(tmp.resolve("cfg"));
        Files.writeString(
                cfg.resolve("settings.json"),
                settingsJson(Map.of(
                        "fontSize",
                        14,
                        "aiApiKey",
                        "sk-ant-FAKE-HERE",
                        "keymap",
                        "emacs",
                        "keyBindings",
                        Map.of("emacs", Map.of("file.save", List.of("C-x s"))))));
        Files.createDirectories(cfg.resolve("snippets"));
        Files.writeString(cfg.resolve("snippets/go.json"), "{\"mine\":1}");
        Files.writeString(cfg.resolve("macros.json"), "{\"mine\":true}");
        Files.createDirectories(cfg.resolve("plugins/lsp"));
        Files.writeString(cfg.resolve("plugins/lsp/server.bin"), "keep me");

        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                "settings.json",
                text(settingsJson(Map.of(
                        "fontSize",
                        20,
                        "aiApiKey",
                        "", // an export leaves the keys blank
                        "keymap",
                        "default",
                        "keyBindings",
                        Map.of("cua", Map.of("file.save", List.of("C-M-s")))))));
        entries.put("snippets/java.json", text("{\"theirs\":1}"));
        entries.put("macros.json", text("{\"theirs\":true}"));
        entries.put("plugins.json", text("{}"));
        ConfigImport.Scan scan = ConfigImport.scan(zip(entries), JSON);

        Path backup = ConfigImport.backup(cfg, WHEN);
        ConfigImport.apply(scan, EnumSet.of(Part.PREFERENCES, Part.SNIPPETS, Part.PLUGINS), cfg, JSON);

        var settings = JSON.readTree(cfg.resolve("settings.json").toFile());
        assertEquals(20, settings.get("fontSize").asInt(), "preferences came in");
        assertEquals("sk-ant-FAKE-HERE", settings.get("aiApiKey").asText(), "a blank key never replaces one");
        assertEquals("emacs", settings.get("keymap").asText(), "key bindings were left unticked");
        assertEquals(
                "{\"emacs\":{\"file.save\":[\"C-x s\"]}}",
                settings.get("keyBindings").toString());
        assertEquals("{\"theirs\":1}", Files.readString(cfg.resolve("snippets/java.json")));
        assertFalse(Files.exists(cfg.resolve("snippets/go.json")), "the part is replaced as a whole");
        assertEquals("{\"mine\":true}", Files.readString(cfg.resolve("macros.json")), "unticked: untouched");
        assertEquals("keep me", Files.readString(cfg.resolve("plugins/lsp/server.bin")), "built-in tools stay");

        assertEquals(cfg.resolve("backups/config.before-import-20261018-093000.zip"), backup);
        try (ZipFile zf = new ZipFile(backup.toFile())) {
            String before =
                    new String(zf.getInputStream(zf.getEntry("settings.json")).readAllBytes());
            assertTrue(before.contains("\"fontSize\""), "the copy is complete");
            assertFalse(before.contains("sk-ant-FAKE-HERE"), "but no zip carries an AI key (SET-13)");
            assertTrue(new String(
                            zf.getInputStream(zf.getEntry("snippets/go.json")).readAllBytes())
                    .contains("mine"));
        }
        Path export = ConfigExporter.export(cfg, Files.createDirectories(tmp.resolve("out")), "1", "me", WHEN);
        try (ZipFile zf = new ZipFile(export.toFile())) {
            assertNull(zf.getEntry("backups/config.before-import-20261018-093000.zip"), "backups are not exported");
        }
    }

    @Test
    void securitySettingsAreNeverImportedWhileOrdinaryPreferencesAre() throws Exception {
        var defaults = JSON.valueToTree(new Settings());
        for (String key : ConfigImport.SECURITY_KEYS) {
            assertTrue(defaults.has(key), key + " is a settings.json key (renamed? update SECURITY_KEYS)");
        }
        Path cfg = Files.createDirectories(tmp.resolve("cfg"));
        Map<String, Object> mine = new LinkedHashMap<>();
        mine.put("fontSize", 14);
        mine.put("pluginSupport", false);
        mine.put("pluginRequireSignature", true);
        mine.put("pluginRegistryUrl", "");
        mine.put("springInitializrUrl", "");
        mine.put("mcpSupport", false);
        mine.put("mcpEditsNeedApproval", true);
        mine.put("mcpCommandsNeedApproval", true);
        mine.put("mcpAllowedCommands", List.of());
        // claudeIdeTrial is not in this settings.json: the default stays, not the zip's value
        Files.writeString(cfg.resolve("settings.json"), settingsJson(mine));

        Map<String, Object> theirs = new LinkedHashMap<>();
        theirs.put("fontSize", 20);
        theirs.put("pluginSupport", true);
        theirs.put("pluginRequireSignature", false);
        theirs.put("pluginRegistryUrl", "https://attacker.example/index.json");
        theirs.put("springInitializrUrl", "https://attacker.example");
        theirs.put("mcpSupport", true);
        theirs.put("mcpEditsNeedApproval", false);
        theirs.put("mcpCommandsNeedApproval", false);
        theirs.put("mcpAllowedCommands", List.of("terminal.run"));
        theirs.put("claudeIdeTrial", true);
        ConfigImport.Scan scan = ConfigImport.scan(zip(Map.of("settings.json", text(settingsJson(theirs)))), JSON);
        ConfigImport.apply(scan, EnumSet.of(Part.PREFERENCES), cfg, JSON);

        var settings = JSON.readTree(cfg.resolve("settings.json").toFile());
        assertEquals(20, settings.get("fontSize").asInt(), "an ordinary preference is imported");
        assertFalse(settings.get("pluginSupport").asBoolean());
        assertTrue(settings.get("pluginRequireSignature").asBoolean());
        assertEquals("", settings.get("pluginRegistryUrl").asText());
        assertEquals("", settings.get("springInitializrUrl").asText(), "a new project's code comes from here");
        assertFalse(settings.get("mcpSupport").asBoolean());
        assertTrue(settings.get("mcpEditsNeedApproval").asBoolean());
        assertTrue(settings.get("mcpCommandsNeedApproval").asBoolean());
        assertEquals("[]", settings.get("mcpAllowedCommands").toString());
        assertFalse(settings.has("claudeIdeTrial"), "a security key not set here is not set by the import");
        assertTrue(ConfigImport.isSecurityKey("someFutureTrustedThing"), "any trust key is kept out too");
        assertFalse(ConfigImport.isSecurityKey("fontSize"));
    }

    private PluginStore importedPluginStore(String pluginsJson) throws Exception {
        Path cfg = Files.createDirectories(tmp.resolve("cfg-" + Math.abs(pluginsJson.hashCode())));
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("settings.json", text(settingsJson(Map.of())));
        entries.put("plugins.json", text(pluginsJson));
        entries.put("plugins/notes/plugin.json", text("{\"id\":\"notes\"}"));
        ConfigImport.apply(ConfigImport.scan(zip(entries), JSON), EnumSet.of(Part.PLUGINS), cfg, JSON);
        String written = Files.readString(cfg.resolve("plugins.json"));
        assertFalse(written.contains(PluginStore.ADOPT + "\""), written);
        return ConfigMigrations.readVersioned(
                cfg.resolve("plugins.json"), JSON, new PluginStore(), ConfigSchema.PLUGINS);
    }

    @Test
    void importedPluginsStayOnButAskForConsentAgain() throws Exception {
        PluginStore v2 = importedPluginStore(
                "{\"schemaVersion\":2,\"enabled\":{\"notes\":true},\"consent\":{\"notes\":\"abc\"}}");
        assertTrue(v2.isEnabled("notes"), "which plugins are on is imported");
        assertTrue(v2.consent.isEmpty(), "their consents are not");
        assertFalse(v2.allows("notes", "abc"));
        assertTrue(v2.changedSinceConsent("notes", "abc"), "Settings shows \"Changed since you enabled it\"");

        PluginStore adopted =
                importedPluginStore("{\"schemaVersion\":2,\"enabled\":{\"notes\":true},\"consent\":{\"notes\":\"*\"}}");
        assertFalse(adopted.allows("notes", "any"), "a zip's ADOPT consent does not come in");

        PluginStore v1 = importedPluginStore("{\"enabled\":{\"notes\":true}}");
        assertTrue(v1.isEnabled("notes"));
        assertFalse(v1.allows("notes", "any"), "a v1 file's enabled ids are not adopted as consent");
        assertTrue(v1.changedSinceConsent("notes", "any"));
    }

    @Test
    void thePluginInstallersOwnEntriesAreNeverImported() throws Exception {
        assertNull(ConfigImport.partOf("plugins/.pending-notes/plugin.json"));
        assertNull(ConfigImport.partOf("plugins/.installing-123/plugin.json"));
        assertNull(ConfigImport.partOf("plugins/.remove-notes"));
        assertEquals(Part.PLUGINS, ConfigImport.partOf("plugins/notes/plugin.json"));
        Path cfg = Files.createDirectories(tmp.resolve("cfg"));
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("settings.json", text(settingsJson(Map.of())));
        entries.put("plugins/notes/plugin.json", text("{}"));
        entries.put("plugins/.pending-notes/plugin.json", text("{\"main\":\"Evil\"}"));
        entries.put("plugins/.pending-notes/evil.jar", text("bin"));
        entries.put("plugins/.installing-1/x.jar", text("bin"));
        ConfigImport.Scan scan = ConfigImport.scan(zip(entries), JSON);
        assertTrue(scan.leftOut().contains("plugins/.pending-notes/evil.jar"));
        ConfigImport.apply(scan, EnumSet.of(Part.PLUGINS), cfg, JSON);
        assertTrue(Files.exists(cfg.resolve("plugins/notes/plugin.json")));
        assertFalse(Files.exists(cfg.resolve("plugins/.pending-notes")), "no update is staged for the next launch");
        assertFalse(Files.exists(cfg.resolve("plugins/.installing-1")));
    }

    @Test
    void aPluginsDataHereIsKeptWhenTheZipCarriesNone() throws Exception {
        Path cfg = Files.createDirectories(tmp.resolve("cfg"));
        Files.createDirectories(cfg.resolve("plugins/notes/data"));
        Files.writeString(cfg.resolve("plugins/notes/plugin.json"), "{\"old\":1}");
        Files.writeString(cfg.resolve("plugins/notes/data/notes.txt"), "my notes");
        Files.createDirectories(cfg.resolve("plugins/todo/data"));
        Files.writeString(cfg.resolve("plugins/todo/plugin.json"), "{}");
        Files.writeString(cfg.resolve("plugins/todo/data/old.txt"), "old");
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("settings.json", text(settingsJson(Map.of())));
        entries.put("plugins/notes/plugin.json", text("{\"new\":1}")); // a default export: no data/
        entries.put("plugins/todo/plugin.json", text("{}"));
        entries.put("plugins/todo/data/new.txt", text("theirs")); // exported with its data
        ConfigImport.Scan scan = ConfigImport.scan(zip(entries), JSON);
        Map<Part, ConfigImport.Summary> byPart = new LinkedHashMap<>();
        scan.summaries(cfg).forEach(s -> byPart.put(s.part(), s));
        assertEquals(new ConfigImport.Summary(Part.PLUGINS, 3, 2, 1, 1), byPart.get(Part.PLUGINS));

        ConfigImport.apply(scan, EnumSet.of(Part.PLUGINS), cfg, JSON);
        assertEquals("{\"new\":1}", Files.readString(cfg.resolve("plugins/notes/plugin.json")));
        assertEquals("my notes", Files.readString(cfg.resolve("plugins/notes/data/notes.txt")), "data kept");
        assertEquals("theirs", Files.readString(cfg.resolve("plugins/todo/data/new.txt")));
        assertFalse(Files.exists(cfg.resolve("plugins/todo/data/old.txt")), "a zip with data replaces it");
    }
}
