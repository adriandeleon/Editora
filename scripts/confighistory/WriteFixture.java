// Writes one release's config folder with the user's choices changed, through that release's own code.
//
// Run by scripts/ConfigHistoryFixtures.java against a release's target/classes and dependency classpath; it is
// not meant to be run against the current source (that would test nothing). Usage:
//   java -cp <release>/target/classes:<deps> scripts/confighistory/WriteFixture.java <out-dir> <version>
//
// <out-dir>/config/ is the config folder (settings.json, workspace-state.json, bookmarks.json, ...) as that release
// saved it, and <out-dir>/choices.json records what was changed — the generator's inputs, which
// ConfigHistoryMigrationTest expects today's code to keep. A choice is applied only when the release has the setting
// (its default settings carry the key) and only with a value that differs from that release's default, so a
// migration that resets it to a default is caught. After saving, the folder is read back with the same release's
// code and every choice must still be there: a value the release itself would not keep is an error here, not a
// migration bug later.
//
// Only ConfigManager's constructor, load(), save(), getSettings() and getWorkspaceState() are named directly; they
// exist in every release from 0.20.0 on. Everything else is reached by reflection, so this one file compiles against
// each release.

package confighistory;

import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.editora.config.ConfigManager;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class WriteFixture {

    static final ObjectMapper JSON = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    static final String PROJECT = "/home/user/project";
    static final String MAIN = PROJECT + "/src/Main.java";
    static final String README = PROJECT + "/README.md";

    /** A setting and the values to try, in order: the first that is not the release's default is used. */
    record Choice(String key, Object... candidates) {}

    /**
     * The preferences a user changed. Keep the list stable: the test reads what was applied from choices.json, so
     * adding a choice here only reaches the fixtures generated after it. A setting a migration renames or reshapes
     * needs its documented equivalent in ConfigHistoryMigrationTest.
     */
    static final List<Choice> SETTINGS = List.of(
            new Choice("fontFamily", "Iosevka Term"),
            new Choice("fontSize", 17),
            new Choice("theme", "Editora Dark"),
            new Choice("editorTheme", "Editora Dark"),
            new Choice("tabSize", 2),
            new Choice("indentStyle", "spaces"),
            new Choice("fillColumn", 100),
            new Choice("keymap", "cua"),
            new Choice("uiLanguage", "es"),
            new Choice("uiZoom", 125),
            new Choice("largeFileThreshold", 25_000),
            new Choice("showColumnRuler", false),
            new Choice("rulers", List.of(100, 120)),
            new Choice("showIndentGuides", false),
            new Choice("highlightCurrentLine", false),
            new Choice("showLineNumbers", false),
            new Choice("showMinimap", false),
            new Choice("showWhitespace", true),
            new Choice("wordWrap", true),
            new Choice("wordWrapProse", false),
            new Choice("markdownFormatBar", false),
            // Before 0.22 an on/off switch; v120 -> v121 turns it into markdownRemoteImagePolicy.
            new Choice("markdownRemoteImages", false),
            new Choice("markdownRemoteImagePolicy", "never"),
            new Choice("multiCaret", false),
            new Choice("copyLineWhenNoSelection", false),
            new Choice("updateCheck", false),
            new Choice("spellCheck", false),
            new Choice("spellLanguage", "en_GB"),
            // v159 -> v160 adds "jsonl" beside "json".
            new Choice("spellDisabledLanguages", List.of("json", "yaml")),
            new Choice("autocomplete", false),
            new Choice("inlayHints", true),
            new Choice("projectSupport", false),
            new Choice("extendedWindow", true, false),
            new Choice("mcpEditsNeedApproval", true, false),
            new Choice("gitPullMode", "rebase"),
            new Choice("gitAutoFetch", true),
            new Choice("codeLens", true),
            new Choice("pdfPageSize", "a4", "letter"),
            new Choice("terminalScrollback", 20_000),
            // An OpenAI-compatible setup: v126 -> v127 moves the endpoint and models to their *Openai fields.
            new Choice("aiProvider", "openai"),
            new Choice("aiEndpoint", "https://llm.example.test/v1/chat/completions"),
            new Choice("aiModel", "example-model-large"),
            new Choice("aiCompletionModel", "example-model-small"));

    /** The session: window, project view and open files. */
    static final List<Choice> WORKSPACE = List.of(
            new Choice("projectMapFlow", "TOP_TO_BOTTOM"),
            new Choice("projectViewMode", "MAP"),
            new Choice("projectMapKeepZoom", false),
            new Choice("leftDividerPosition", 0.3),
            new Choice("windowX", 40.0),
            new Choice("windowY", 30.0),
            new Choice("windowWidth", 1280.0),
            new Choice("windowHeight", 800.0),
            new Choice("windowMaximized", true),
            new Choice("activeFile", MAIN),
            new Choice("readOnlyFiles", List.of(README)),
            new Choice("fileEncodings", Map.of(README, "ISO-8859-1")),
            new Choice(
                    "openFiles",
                    List.of(
                            Map.of("path", MAIN, "caret", 120, "pinned", true),
                            Map.of("path", README, "caret", 7, "pinned", false))));

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("usage: WriteFixture <out-dir> <version>");
        }
        Path out = Path.of(args[0]);
        Path dir = out.resolve("config");
        if (Files.exists(dir)) {
            throw new IllegalStateException(dir + " already exists");
        }
        Files.createDirectories(dir);
        ObjectNode manifest = JSON.createObjectNode();
        manifest.put("version", args[1]);

        ConfigManager cfg = new ConfigManager(dir);
        cfg.load();

        Object settings = cfg.getSettings();
        ObjectNode settingsChoices = choose(settings, SETTINGS);
        ObjectNode defaults = JSON.valueToTree(settings);
        if (defaults.has("keyBindings")) { // by command, per keymap (v171 on)
            settingsChoices.set("keyBindings", JSON.valueToTree(Map.of("cua", Map.of("find.show", List.of("F8")))));
        } else if (defaults.has("keybindings")) { // by chord, for the active keymap
            settingsChoices.set("keybindings", JSON.valueToTree(Map.of("F8", "find.show")));
        }
        apply(settings, settingsChoices);
        manifest.put("settingsSchemaVersion", defaults.path("schemaVersion").asInt());
        manifest.set("settings", settingsChoices);

        Object workspace = cfg.getWorkspaceState();
        ObjectNode workspaceChoices = choose(workspace, WORKSPACE);
        apply(workspace, workspaceChoices);
        manifest.put(
                "workspaceSchemaVersion",
                JSON.valueToTree(workspace).path("schemaVersion").asInt());
        manifest.set("workspace", workspaceChoices);

        manifest.set(
                "bookmarks",
                putAll(
                        cfg,
                        "getBookmarks",
                        Map.of(
                                MAIN,
                                List.of(
                                        Map.of("line", 41, "note", "entry point", "lineText", "void main() {",
                                                "mnemonic", "3"),
                                        Map.of("line", 88, "note", "", "lineText", "return result;")))));
        manifest.set(
                "breakpoints",
                putAll(
                        cfg,
                        "getBreakpoints",
                        Map.of(
                                MAIN,
                                List.of(Map.of(
                                        "line", 52,
                                        "condition", "count > 3",
                                        "logMessage", "",
                                        "enabled", false,
                                        "lineText", "count++;")))));
        manifest.set(
                "notes",
                putAll(
                        cfg,
                        "getNotes",
                        Map.of(
                                MAIN,
                                List.of(Map.of(
                                        "id", "6f1c2a3b-4d5e-4f60-8a7b-9c0d1e2f3a4b",
                                        "body", "Check the empty-input case before release.",
                                        "tags", List.of("review"),
                                        "createdAt", 1_760_000_000_000L,
                                        "updatedAt", 1_760_000_100_000L)))));
        manifest.set(
                "abbreviations",
                setList(
                        cfg,
                        "getAbbreviations",
                        "setAbbreviations",
                        List.of(Map.of("abbreviation", "sig", "expansion", "Best regards,\nA. User"))));

        Object trust = call(cfg, "getTrustStore");
        ObjectNode trustChoices = JSON.valueToTree(Map.of("roots", Map.of(PROJECT, true)));
        JSON.readerForUpdating(trust).readValue(trustChoices);
        manifest.set("trust", restrictTo(trustChoices, JSON.valueToTree(trust), "trust"));

        Object shared = call(cfg, "shared");
        Object recent = call(shared, "recentFiles");
        List<String> recentFiles = List.of(MAIN, README);
        for (String f : recentFiles.reversed()) { // add() puts a file first
            call(recent, "add", Path.of(f));
        }
        manifest.set("recentFiles", JSON.valueToTree(recentFiles));
        Object searches = call(shared, "searchHistory");
        List<String> queries = List.of("TODO\\(\\w+\\)", "deprecated");
        for (String q : queries.reversed()) {
            call(searches, "add", q);
        }
        manifest.set("searchHistory", JSON.valueToTree(queries));

        cfg.save();
        call(cfg, "saveBookmarks");
        call(cfg, "saveBreakpoints");
        call(cfg, "saveNotes");
        call(cfg, "saveAbbreviations");
        call(cfg, "saveTrust");
        call(shared, "shutdown"); // drains the writer, so every file is on disk

        verify(dir, manifest);
        Files.writeString(out.resolve("choices.json"), JSON.writeValueAsString(manifest) + "\n");
        try (Stream<Path> files = Files.walk(dir)) {
            files.filter(Files::isRegularFile).sorted().forEach(f -> System.out.println("  " + dir.relativize(f)));
        }
        System.exit(0); // the release's writer and watcher threads are not daemons in every version
    }

    /** The choices that apply to {@code target}: a key it has, with the first candidate that is not its default. */
    static ObjectNode choose(Object target, List<Choice> choices) {
        ObjectNode defaults = JSON.valueToTree(target);
        ObjectNode chosen = JSON.createObjectNode();
        for (Choice choice : choices) {
            JsonNode current = defaults.get(choice.key());
            if (current == null) {
                continue; // not a setting this release has
            }
            for (Object candidate : choice.candidates()) {
                JsonNode value = JSON.valueToTree(candidate);
                if (!sameValue(value, current)) {
                    chosen.set(choice.key(), value);
                    break;
                }
            }
        }
        return chosen;
    }

    /** Sets {@code choices} on {@code target} through its own setters, and checks each one took. */
    static void apply(Object target, ObjectNode choices) throws Exception {
        JSON.readerForUpdating(target).readValue(choices);
        ObjectNode now = JSON.valueToTree(target);
        for (var e : choices.properties()) {
            if (!contains(e.getValue(), now.get(e.getKey()))) {
                throw new IllegalStateException(target.getClass().getSimpleName() + "." + e.getKey() + ": set "
                        + e.getValue() + " but it holds " + now.get(e.getKey()));
            }
        }
    }

    /**
     * Puts {@code byFile} into the map the getter returns (a store's current bucket), converted to the release's
     * own types; returns what was put, limited to the fields those types have.
     */
    static JsonNode putAll(Object owner, String getter, Map<String, ?> byFile) throws Exception {
        Method m = owner.getClass().getMethod(getter);
        @SuppressWarnings("unchecked")
        Map<Object, Object> live = (Map<Object, Object>) m.invoke(owner);
        Map<?, ?> converted = JSON.convertValue(byFile, typeOf(m.getGenericReturnType()));
        live.putAll(converted);
        return restrictTo(JSON.valueToTree(byFile), JSON.valueToTree(converted), getter);
    }

    static JsonNode setList(Object owner, String getter, String setter, List<?> items) throws Exception {
        Method get = owner.getClass().getMethod(getter);
        List<?> converted = JSON.convertValue(items, typeOf(get.getGenericReturnType()));
        Method set = owner.getClass().getMethod(setter, get.getReturnType());
        set.invoke(owner, new ArrayList<>(converted));
        return restrictTo(JSON.valueToTree(items), JSON.valueToTree(converted), getter);
    }

    static JavaType typeOf(Type type) {
        return JSON.getTypeFactory().constructType(type);
    }

    /**
     * {@code wanted} without the object fields {@code actual} does not have (a field this release does not know).
     * Fails when a field it does have holds something else.
     */
    static JsonNode restrictTo(JsonNode wanted, JsonNode actual, String where) {
        if (wanted.isObject() && actual != null && actual.isObject()) {
            ObjectNode kept = JSON.createObjectNode();
            for (var e : wanted.properties()) {
                if (actual.has(e.getKey())) {
                    kept.set(e.getKey(), restrictTo(e.getValue(), actual.get(e.getKey()), where + "." + e.getKey()));
                }
            }
            return kept;
        }
        if (wanted.isArray() && actual != null && actual.isArray() && wanted.size() == actual.size()) {
            ArrayNode kept = JSON.createArrayNode();
            for (int i = 0; i < wanted.size(); i++) {
                kept.add(restrictTo(wanted.get(i), actual.get(i), where + "[" + i + "]"));
            }
            return kept;
        }
        if (!sameValue(wanted, actual)) {
            throw new IllegalStateException(where + ": set " + wanted + " but it holds " + actual);
        }
        return wanted;
    }

    /** Reads the folder back with this release's code: every recorded choice must be there. */
    static void verify(Path dir, ObjectNode manifest) throws Exception {
        ConfigManager again = new ConfigManager(dir);
        again.load();
        check(manifest.get("settings"), JSON.valueToTree(again.getSettings()), "settings");
        check(manifest.get("workspace"), JSON.valueToTree(again.getWorkspaceState()), "workspace");
        check(manifest.get("bookmarks"), JSON.valueToTree(call(again, "getBookmarks")), "bookmarks");
        check(manifest.get("breakpoints"), JSON.valueToTree(call(again, "getBreakpoints")), "breakpoints");
        check(manifest.get("notes"), JSON.valueToTree(call(again, "getNotes")), "notes");
        check(manifest.get("abbreviations"), JSON.valueToTree(call(again, "getAbbreviations")), "abbreviations");
        check(manifest.get("trust"), JSON.valueToTree(call(again, "getTrustStore")), "trust");
        Object shared = call(again, "shared");
        check(manifest.get("recentFiles"), strings(call(call(shared, "recentFiles"), "getList")), "recent");
        check(manifest.get("searchHistory"), JSON.valueToTree(call(call(shared, "searchHistory"), "getList")),
                "searches");
        call(shared, "shutdown");
    }

    /** A list of paths as the strings the stores keep (Jackson would write a Path as a URI). */
    static JsonNode strings(Object list) {
        ArrayNode out = JSON.createArrayNode();
        ((List<?>) list).forEach(item -> out.add(item.toString()));
        return out;
    }

    static void check(JsonNode wanted, JsonNode actual, String where) {
        if (!contains(wanted, actual)) {
            throw new IllegalStateException(where + " did not survive this release's own save and load:\n  wanted "
                    + wanted + "\n  got    " + actual);
        }
    }

    /** Whether {@code actual} holds {@code wanted}: every object field of it, arrays element by element. */
    static boolean contains(JsonNode wanted, JsonNode actual) {
        if (actual == null) {
            return false;
        }
        if (wanted.isObject()) {
            if (!actual.isObject()) {
                return false;
            }
            for (var e : wanted.properties()) {
                if (!contains(e.getValue(), actual.get(e.getKey()))) {
                    return false;
                }
            }
            return true;
        }
        if (wanted.isArray()) {
            if (!actual.isArray() || actual.size() != wanted.size()) {
                return false;
            }
            for (int i = 0; i < wanted.size(); i++) {
                if (!contains(wanted.get(i), actual.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return sameValue(wanted, actual);
    }

    /** Equal, counting 2 and 2.0 as the same number. */
    static boolean sameValue(JsonNode a, JsonNode b) {
        if (b == null) {
            return false;
        }
        if (a.isNumber() && b.isNumber()) {
            return a.decimalValue().compareTo(b.decimalValue()) == 0;
        }
        return a.equals(b);
    }

    /** {@code target.name(args)}, the method found by name and argument count. */
    static Object call(Object target, String name, Object... args) throws Exception {
        for (Method m : target.getClass().getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                return m.invoke(target, args);
            }
        }
        throw new NoSuchMethodException(target.getClass().getName() + "." + name + "/" + args.length);
    }
}
