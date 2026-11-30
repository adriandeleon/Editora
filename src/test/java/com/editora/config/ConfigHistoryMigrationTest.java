package com.editora.config;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.editora.config.migration.ConfigSchema;
import com.editora.ui.UserKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * A user's choices survive the upgrade from every release: AGENTS.md's "migrations must preserve existing users'
 * choices", checked.
 *
 * <p>Each folder under {@code src/test/resources/com/editora/config/history/<version>/} holds {@code config/}, the
 * config folder that release wrote through its own code with the preferences, session and stores changed from its
 * defaults, and {@code choices.json}, what was changed — the generator's inputs ({@code
 * scripts/ConfigHistoryFixtures.java}; the README beside the fixtures says how each was made). This test copies a
 * fixture to a temporary folder, loads it with today's code and checks that it loads without a problem, ends at the
 * current schema versions, still holds every choice — or its documented equivalent where a migration renamed or
 * reshaped the setting ({@link #migratedSettings}) — gives the same result when loaded again, and keeps it all
 * through a save and another load.
 *
 * <p><b>When this test fails</b> a migration (or a change of a setter, a default or a type) loses what an existing
 * user chose. Fix the migration. Change an expectation only when a migration deliberately reshapes a setting, and
 * then write the new shape in {@link #migratedSettings} with the step that does it — never to match what the code
 * happens to produce.
 */
class ConfigHistoryMigrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** A path the round trip adds to every store, so that each one is written again by today's code. */
    private static final String TOUCHED = "/home/user/project/touched.txt";

    /** The abbreviation the round trip adds. */
    private static final String TOUCHED_ABBREVIATION = "brb";

    /** Each file of a fixture and the schema of the store it is. */
    private static final Map<String, ConfigSchema> FILES = Map.of(
            "settings.json", ConfigSchema.SETTINGS,
            "workspace-state.json", ConfigSchema.WORKSPACE,
            "bookmarks.json", ConfigSchema.BOOKMARKS,
            "breakpoints.json", ConfigSchema.BREAKPOINTS,
            "notes.json", ConfigSchema.NOTES,
            "abbreviations.json", ConfigSchema.ABBREVIATIONS,
            "trusted-folders.json", ConfigSchema.TRUST,
            "recent-files.json", ConfigSchema.RECENT,
            "search-history.json", ConfigSchema.SEARCH_HISTORY);

    /** The releases there is a fixture for, oldest first. */
    static List<String> versions() {
        return versionsIn(historyDir());
    }

    /** The releases with a fixture in {@code history}, oldest first. */
    static List<String> versionsIn(Path history) {
        try (Stream<Path> dirs = Files.list(history)) {
            return dirs.filter(Files::isDirectory)
                    .map(d -> d.getFileName().toString())
                    .sorted(ConfigHistoryMigrationTest::compareVersions)
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The fixtures' folder on the test class path. */
    static Path historyDir() {
        URL url = ConfigHistoryMigrationTest.class.getResource("history");
        assertNotNull(url, "no config-history fixtures on the test class path");
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Compares {@code 0.9.0} and {@code 0.10.0} as versions, not as text. */
    static int compareVersions(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int c = Integer.compare(
                    i < x.length ? Integer.parseInt(x[i]) : 0, i < y.length ? Integer.parseInt(y[i]) : 0);
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    @Test
    void theLastTenMinorReleasesHaveAFixture() {
        List<String> versions = versions();
        assertTrue(versions.size() >= 10, "fixtures: " + versions);
        assertTrue(compareVersions(versions.getFirst(), "0.20.0") <= 0, "the oldest is 0.20.0 or older: " + versions);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    void loadsWithoutAProblemAtTheCurrentSchema(String version, @TempDir Path dir) throws IOException {
        copyFixture(version, dir);
        ConfigManager cfg = load(dir);
        try {
            assertEquals(List.of(), cfg.shared().takeLoadProblems(), version + ": nothing may fail to load");
            assertEquals(List.of(), cfg.shared().settingsFileIssues(), version + ": settings.json has no issues");
            assertEquals(Settings.SCHEMA_VERSION, cfg.getSettings().getSchemaVersion(), version + " settings");
            assertEquals(
                    WorkspaceState.SCHEMA_VERSION, cfg.getWorkspaceState().getSchemaVersion(), version + " session");
        } finally {
            cfg.shared().shutdown();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    void everyChoiceIsKept(String version, @TempDir Path dir) throws IOException {
        ObjectNode choices = copyFixture(version, dir);
        ConfigManager cfg = load(dir);
        try {
            assertChoicesKept(version, choices, cfg);
        } finally {
            cfg.shared().shutdown();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    void loadingTwiceGivesTheSameResult(String version, @TempDir Path dir) throws IOException {
        copyFixture(version, dir);
        Map<String, JsonNode> first = loadAndSnapshot(dir);
        Map<String, JsonNode> second = loadAndSnapshot(dir);
        assertEquals(first, second, version + ": a second load of the same files must not differ from the first");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("versions")
    void aSaveAndAnotherLoadKeepEverything(String version, @TempDir Path dir) throws IOException {
        ObjectNode choices = copyFixture(version, dir);
        Map<String, JsonNode> loaded = loadAndSnapshot(dir);

        ConfigManager cfg = load(dir);
        try {
            touchEveryStore(cfg);
            cfg.save();
            cfg.saveBookmarks();
            cfg.saveBreakpoints();
            cfg.saveNotes();
            cfg.saveAbbreviations();
            cfg.saveTrust();
            assertTrue(cfg.shared().flushWrites(), version + ": every store is written");
        } finally {
            cfg.shared().shutdown();
        }

        for (Map.Entry<String, ConfigSchema> file : FILES.entrySet()) {
            JsonNode onDisk = JSON.readTree(dir.resolve(file.getKey()).toFile());
            assertEquals(
                    file.getValue().currentVersion(),
                    onDisk.path("schemaVersion").asInt(),
                    version + ": " + file.getKey() + " is written at the current schema version");
        }

        ConfigManager again = load(dir);
        try {
            assertEquals(List.of(), again.shared().takeLoadProblems(), version + ": the saved files load cleanly");
            assertChoicesKept(version, choices, again);
            Map<String, JsonNode> reloaded = snapshot(again);
            for (String untouched : List.of("settings", "workspace")) {
                ObjectNode before = ((ObjectNode) loaded.get(untouched)).deepCopy();
                ObjectNode after = ((ObjectNode) reloaded.get(untouched)).deepCopy();
                before.remove(List.of("lastUpdateCheckEpoch", "httpEnvironment"));
                after.remove(List.of("lastUpdateCheckEpoch", "httpEnvironment"));
                assertEquals(before, after, version + ": " + untouched + " round-trips");
            }
            assertEquals(1_700_000_000_000L, again.getSettings().getLastUpdateCheckEpoch());
            assertEquals("staging", again.getWorkspaceState().getHttpEnvironment());
            assertTrue(again.getBookmarks().containsKey(TOUCHED), "the added bookmark was saved");
        } finally {
            again.shared().shutdown();
        }
    }

    // ---- expectations ----

    /**
     * {@code chosen} — the settings a fixture's release wrote — as today's code must hold them: the documented
     * equivalent of each one a migration step renamed or reshaped since {@code writtenAt}, that release's settings
     * schema version. A step listed here is one that moves a user's value; a step that resets one is not, and a
     * choice it loses fails this test.
     */
    static ObjectNode migratedSettings(ObjectNode chosen, int writtenAt) {
        ObjectNode expected = chosen.deepCopy();
        // v120 -> v121 (remoteImagesToPolicy): the on/off switch became a policy, off = "never", on = "always".
        if (writtenAt <= 120 && expected.has("markdownRemoteImages")) {
            boolean on = expected.remove("markdownRemoteImages").asBoolean();
            expected.put("markdownRemoteImagePolicy", on ? "always" : "never");
        }
        // v126 -> v127 (splitOpenaiEndpoint): with the OpenAI-compatible provider chosen, its endpoint and models
        // move out of the fields it shared with Anthropic into their own.
        if (writtenAt <= 126 && "openai".equals(expected.path("aiProvider").asText())) {
            moveTo(expected, "aiEndpoint", "aiEndpointOpenai");
            moveTo(expected, "aiModel", "aiModelOpenai");
            moveTo(expected, "aiCompletionModel", "aiCompletionModelOpenai");
        }
        // v159 -> v160 (spellSkipJsonLinesLikeJson): JSON Lines is skipped wherever JSON was.
        if (writtenAt <= 159 && expected.get("spellDisabledLanguages") instanceof ArrayNode langs) {
            boolean json = false;
            boolean jsonl = false;
            for (JsonNode lang : langs) {
                json |= "json".equals(lang.asText());
                jsonl |= "jsonl".equals(lang.asText());
            }
            if (json && !jsonl) {
                langs.add("jsonl");
            }
        }
        // v170 -> v171 (keyBindingsByCommand): bindings by chord became bindings by command, per keymap. What they
        // bind is checked through the keymap (assertKeyBindingKept), not by their stored shape.
        expected.remove("keybindings");
        expected.remove("keyBindings");
        return expected;
    }

    private static void moveTo(ObjectNode o, String from, String to) {
        JsonNode value = o.remove(from);
        if (value != null && !value.asText().isBlank()) {
            o.set(to, value);
            o.put(from, "");
        }
    }

    private static void assertChoicesKept(String version, ObjectNode choices, ConfigManager cfg) {
        ObjectNode chosen = (ObjectNode) choices.get("settings");
        assertTrue(chosen.size() >= 30, version + ": the fixture changes too few settings to prove much: " + chosen);
        assertContains(
                version + " settings",
                migratedSettings(chosen, choices.path("settingsSchemaVersion").asInt()),
                JSON.valueToTree(cfg.getSettings()));
        assertKeyBindingKept(version, chosen, cfg.getSettings());
        assertContains(version + " session", choices.get("workspace"), JSON.valueToTree(cfg.getWorkspaceState()));
        assertContains(version + " bookmarks", choices.get("bookmarks"), JSON.valueToTree(cfg.getBookmarks()));
        assertContains(version + " breakpoints", choices.get("breakpoints"), JSON.valueToTree(cfg.getBreakpoints()));
        assertContains(version + " notes", choices.get("notes"), JSON.valueToTree(cfg.getNotes()));
        assertContains(
                version + " abbreviations",
                choices.get("abbreviations"),
                JSON.valueToTree(cfg.getAbbreviations().stream()
                        .filter(a -> !TOUCHED_ABBREVIATION.equals(a.getAbbreviation()))
                        .toList()));
        assertContains(version + " trusted folders", choices.get("trust"), JSON.valueToTree(cfg.getTrustStore()));
        assertEndsWith(
                version + " recent files",
                choices.get("recentFiles"),
                cfg.shared().recentFiles().getList().stream()
                        .map(Path::toString)
                        .toList());
        assertEndsWith(
                version + " search history",
                choices.get("searchHistory"),
                cfg.shared().searchHistory().getList());
    }

    /** The chord the fixture bound still runs the command it was bound to, in the keymap it was made in. */
    private static void assertKeyBindingKept(String version, ObjectNode chosen, Settings settings) {
        String chord;
        String command;
        if (chosen.get("keybindings") instanceof ObjectNode byChord && byChord.size() == 1) {
            var binding = byChord.properties().iterator().next();
            chord = binding.getKey();
            command = binding.getValue().asText();
        } else if (chosen.get("keyBindings") instanceof ObjectNode byKeymap
                && byKeymap.path(chosen.path("keymap").asText()) instanceof ObjectNode byCommand
                && byCommand.size() == 1) {
            var binding = byCommand.properties().iterator().next();
            command = binding.getKey();
            chord = binding.getValue().get(0).asText();
        } else {
            fail(version + ": the fixture binds no key: " + chosen);
            return;
        }
        assertEquals(chosen.path("keymap").asText(), settings.getKeymap(), version + " keymap");
        assertEquals(
                command, UserKeys.overrides(settings).get(chord), version + ": " + chord + " still runs " + command);
    }

    /** {@code actual} holds {@code expected}: every object member of it, and arrays element by element. */
    static void assertContains(String where, JsonNode expected, JsonNode actual) {
        List<String> differences = new ArrayList<>();
        collectDifferences("", expected, actual, differences);
        assertEquals(List.of(), differences, where + ": a choice was lost or changed");
    }

    private static void collectDifferences(String path, JsonNode expected, JsonNode actual, List<String> out) {
        if (actual == null || actual.isMissingNode()) {
            out.add(path + ": missing, expected " + expected);
        } else if (expected.isObject()) {
            if (!actual.isObject()) {
                out.add(path + ": expected an object " + expected + ", got " + actual);
                return;
            }
            expected.properties()
                    .forEach(e ->
                            collectDifferences(path + "." + e.getKey(), e.getValue(), actual.get(e.getKey()), out));
        } else if (expected.isArray()) {
            if (!actual.isArray() || actual.size() != expected.size()) {
                out.add(path + ": expected " + expected + ", got " + actual);
                return;
            }
            for (int i = 0; i < expected.size(); i++) {
                collectDifferences(path + "[" + i + "]", expected.get(i), actual.get(i), out);
            }
        } else if (expected.isNumber() && actual.isNumber()
                ? expected.decimalValue().compareTo(actual.decimalValue()) != 0
                : !expected.equals(actual)) {
            out.add(path + ": expected " + expected + ", got " + actual);
        }
    }

    /** {@code actual} ends with {@code expected}'s entries, in order (the round trip adds one in front). */
    private static void assertEndsWith(String where, JsonNode expected, List<String> actual) {
        List<String> wanted = new ArrayList<>();
        expected.forEach(n -> wanted.add(n.asText()));
        assertTrue(actual.size() >= wanted.size(), where + ": expected " + wanted + ", got " + actual);
        List<String> tail = actual.subList(actual.size() - wanted.size(), actual.size());
        if (where.contains("recent")) { // paths: compared as paths, so a separator does not matter
            assertEquals(
                    wanted.stream().map(Path::of).toList(),
                    tail.stream().map(Path::of).toList(),
                    where);
        } else {
            assertEquals(wanted, tail, where);
        }
    }

    // ---- loading ----

    /** Copies the fixture's config folder into {@code dir}; returns its choices. */
    private static ObjectNode copyFixture(String version, Path dir) throws IOException {
        Path fixture = historyDir().resolve(version);
        Path config = fixture.resolve("config");
        try (Stream<Path> files = Files.list(config)) {
            for (Path f : files.toList()) {
                String name = f.getFileName().toString();
                assertTrue(FILES.containsKey(name), version + ": " + name + " has no schema in FILES: add it");
                Files.copy(f, dir.resolve(name));
            }
        }
        for (String name : FILES.keySet()) {
            assertTrue(Files.isRegularFile(dir.resolve(name)), version + ": the fixture has no " + name);
        }
        JsonNode choices = JSON.readTree(fixture.resolve("choices.json").toFile());
        assertEquals(new TextNode(version), choices.get("version"), "choices.json belongs to " + version);
        return (ObjectNode) choices;
    }

    private static ConfigManager load(Path dir) {
        ConfigManager cfg = new ConfigManager(dir);
        cfg.load();
        return cfg;
    }

    private static Map<String, JsonNode> loadAndSnapshot(Path dir) {
        ConfigManager cfg = load(dir);
        try {
            return snapshot(cfg);
        } finally {
            cfg.shared().shutdown();
        }
    }

    /** Everything a fixture's files load as, by store. */
    private static Map<String, JsonNode> snapshot(ConfigManager cfg) {
        Map<String, JsonNode> out = new LinkedHashMap<>();
        out.put("settings", JSON.valueToTree(cfg.getSettings()));
        out.put("workspace", JSON.valueToTree(cfg.getWorkspaceState()));
        out.put("bookmarks", JSON.valueToTree(cfg.getBookmarks()));
        out.put("breakpoints", JSON.valueToTree(cfg.getBreakpoints()));
        out.put("notes", JSON.valueToTree(cfg.getNotes()));
        out.put("abbreviations", JSON.valueToTree(cfg.getAbbreviations()));
        out.put("trust", JSON.valueToTree(cfg.getTrustStore()));
        out.put(
                "recent",
                JSON.valueToTree(cfg.shared().recentFiles().getList().stream()
                        .map(Path::toString)
                        .toList()));
        out.put(
                "searches",
                JSON.valueToTree(List.copyOf(cfg.shared().searchHistory().getList())));
        return out;
    }

    /** Changes one thing in every store that is not one of the fixture's choices, so that the save writes each. */
    private static void touchEveryStore(ConfigManager cfg) {
        cfg.getSettings().setLastUpdateCheckEpoch(1_700_000_000_000L);
        cfg.getWorkspaceState().setHttpEnvironment("staging");
        cfg.getBookmarks().put(TOUCHED, new ArrayList<>(List.of(new Bookmark(3, "touched", "# Project"))));
        List<Breakpoint> breakpoints = cfg.getBreakpoints().values().iterator().next();
        cfg.getBreakpoints().put(TOUCHED, new ArrayList<>(breakpoints));
        List<PersonalNote> notes = cfg.getNotes().values().iterator().next();
        cfg.getNotes().put(TOUCHED, new ArrayList<>(notes));
        List<Abbreviation> abbreviations = new ArrayList<>(cfg.getAbbreviations());
        abbreviations.add(0, new Abbreviation(TOUCHED_ABBREVIATION, "be right back"));
        cfg.setAbbreviations(abbreviations);
        cfg.getTrustStore().roots.put("/home/user/other", true);
        cfg.shared().recentFiles().add(Path.of(TOUCHED));
        cfg.shared().searchHistory().add("touched");
    }
}
