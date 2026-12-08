package com.editora.plugin;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.editora.lsp.CustomServers;
import com.editora.text.UserLanguages;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * A plugin's languages and language servers ({@code "languages"}, {@code "languageServers"} in {@code plugin.json}):
 * read with the user files' parsers, kept inside the plugin's folder, never replacing Editora's own, merged beside the
 * user's own (theirs wins) and the other plugins' (the first by id wins), and covered by the consent's fingerprint.
 */
class PluginLanguagesTest {

    private static final ObjectMapper MAPPER =
            new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private static final String GRAMMAR =
            "{\"name\": \"Foo\", \"scopeName\": \"source.foo\", \"fileTypes\": [\"foo\"], \"patterns\": []}";

    private static PluginManifest parse(String json) throws Exception {
        return PluginManager.parseManifest(MAPPER, new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    private static PluginLanguages.Contribution read(Path dir, String json) throws Exception {
        PluginManifest m = parse(json);
        return PluginLanguages.read("p", "P", dir, m, scope -> scope.equals("source.java"));
    }

    private static Path pluginWithGrammar(Path dir) throws Exception {
        Files.createDirectories(dir.resolve("grammars"));
        Files.writeString(dir.resolve("grammars/foo.tmLanguage.json"), GRAMMAR);
        return dir;
    }

    // --- the manifest -----------------------------------------------------------------------------------------------

    @Test
    void theManifestKeepsTheEntriesAsWrittenAndAMalformedListFailsNothingElse() throws Exception {
        PluginManifest m = parse("""
                { "id": "p", "keymap": { "C-c x": "c" },
                  "languages": [ { "id": "foo", "name": "Foo", "grammar": "grammars/foo.json", "extensions": ["foo"] },
                                 "not an object" ],
                  "languageServers": [ { "id": "foo-ls", "command": ["foo-ls", "--stdio"], "languages": ["foo"] } ] }
                """);
        assertEquals(
                List.of(new PluginLanguages.DeclaredLanguage(
                        "foo", "Foo", "grammars/foo.json", List.of("foo"), List.of())),
                PluginLanguages.declaredLanguages(m));
        assertEquals(
                List.of(new PluginLanguages.DeclaredServer(
                        "foo-ls", "foo-ls", List.of("foo-ls", "--stdio"), List.of("foo"))),
                PluginLanguages.declaredServers(m));

        // An object where a list belongs is a problem of its languages, not a manifest that fails to load.
        PluginManifest odd = parse("{ \"id\": \"p\", \"keymap\": { \"C-c x\": \"c\" }, \"languages\": { \"id\": 1 } }");
        assertEquals("c", odd.keymap.get("C-c x"));
        assertTrue(PluginLanguages.declaredLanguages(odd).isEmpty());
        PluginLanguages.Contribution c = PluginLanguages.read("p", "P", Path.of("unused"), odd, scope -> false);
        assertEquals(List.of("\"languages\" is not a list"), c.problems());
    }

    /** The plugin under examples/ is the one the docs point at: it must load as written. */
    @Test
    void theExamplePluginBringsGemtext() throws Exception {
        Path dir = Path.of("examples/gemtext-plugin");
        PluginManifest m = parse(Files.readString(dir.resolve("plugin.json")));
        PluginLanguages.Contribution c = PluginLanguages.read("gemtext", "Gemtext", dir, m, scope -> false);
        assertEquals(List.of(), c.problems());
        UserLanguages.Language gemtext = c.languages().getFirst();
        assertEquals("gemtext", gemtext.id());
        assertEquals("text.gemini", gemtext.scopeName());
        assertEquals(List.of("gmi", "gemini"), gemtext.extensions());
        assertEquals(UserLanguages.Indentation.NONE, gemtext.indentation());
        assertEquals("Gemtext", gemtext.plugin());
    }

    // --- reading a plugin's folder ----------------------------------------------------------------------------------

    @Test
    void aGrammarInsideTheFolderIsALanguageOfThePlugin(@TempDir Path dir) throws Exception {
        pluginWithGrammar(dir);
        PluginLanguages.Contribution c = read(dir, """
                { "languages": [ { "id": "foo", "grammar": "grammars/foo.tmLanguage.json", "extensions": [".FOO"],
                                   "lineComment": "#", "indentation": "indent" } ] }
                """);
        assertEquals(List.of(), c.problems());
        UserLanguages.Language foo = c.languages().getFirst();
        assertEquals("source.foo", foo.scopeName(), "read from the grammar when the entry names none");
        assertEquals(dir.resolve("grammars/foo.tmLanguage.json").normalize(), foo.grammar());
        assertEquals(List.of("foo"), foo.extensions());
        assertEquals("#", foo.lineComment());
        assertEquals("P", foo.plugin());
    }

    @Test
    void aGrammarOutsideTheFolderIsRefused(@TempDir Path root) throws Exception {
        Path dir = pluginWithGrammar(Files.createDirectories(root.resolve("plugin")));
        Files.writeString(root.resolve("outside.json"), GRAMMAR);
        PluginLanguages.Contribution c =
                read(dir, """
                { "languages": [
                    { "id": "up", "grammar": "../outside.json", "extensions": ["up"] },
                    { "id": "hidden", "grammar": "grammars/../../outside.json", "extensions": ["hid"] },
                    { "id": "abs", "grammar": "%s", "extensions": ["abs"] },
                    { "id": "foo", "grammar": "grammars/foo.tmLanguage.json" } ] }
                """.formatted(root.resolve("outside.json").toString().replace("\\", "\\\\")));
        assertEquals(
                List.of("foo"),
                c.languages().stream().map(UserLanguages.Language::id).toList(),
                "the good one stays");
        assertEquals(3, c.problems().size(), c.problems().toString());
        assertTrue(
                c.problems().stream().allMatch(p -> p.contains("inside the plugin's folder")),
                c.problems().toString());
    }

    @Test
    void aLinkThatLeavesTheFolderIsRefused(@TempDir Path root) throws Exception {
        Path dir = Files.createDirectories(root.resolve("plugin"));
        Files.writeString(root.resolve("outside.json"), GRAMMAR);
        Path link = dir.resolve("grammar.json");
        try {
            Files.createSymbolicLink(link, root.resolve("outside.json"));
        } catch (UnsupportedOperationException | java.io.IOException e) {
            assumeTrue(false, "no symbolic links here: " + e);
        }
        PluginLanguages.Contribution c =
                read(dir, "{ \"languages\": [ { \"id\": \"foo\", \"grammar\": \"grammar.json\" } ] }");
        assertTrue(c.languages().isEmpty());
        assertTrue(
                c.problems().getFirst().contains("a link that leaves"),
                c.problems().toString());
    }

    @Test
    void editorasOwnLanguagesGrammarsAndFilesAreNotTaken(@TempDir Path dir) throws Exception {
        pluginWithGrammar(dir);
        Files.writeString(dir.resolve("grammars/java.json"), "{\"scopeName\": \"source.java\", \"patterns\": []}");
        PluginLanguages.Contribution c = read(dir, """
                { "languages": [
                    { "id": "java", "grammar": "grammars/foo.tmLanguage.json", "extensions": ["j2"] },
                    { "id": "myjava", "grammar": "grammars/java.json", "extensions": ["mj"] },
                    { "id": "foo", "grammar": "grammars/foo.tmLanguage.json", "extensions": ["foo", "md"] },
                    { "id": "missing", "grammar": "grammars/none.json", "scopeName": "source.none" } ] }
                """);
        assertEquals(
                List.of("foo"),
                c.languages().stream().map(UserLanguages.Language::id).toList());
        assertEquals(List.of("foo"), c.languages().getFirst().extensions(), ".md stays Markdown");
        String all = String.join("\n", c.problems());
        assertTrue(all.contains("\"java\": one of Editora's own languages"), all);
        assertTrue(all.contains("source.java is one of Editora's own grammars"), all);
        assertTrue(all.contains(".md files are Editora's markdown"), all);
        assertTrue(all.contains("no grammar file"), all);
    }

    @Test
    void aServerProgramInTheFolderRunsFromItAndOneOutsideIsRefused(@TempDir Path dir) throws Exception {
        PluginLanguages.Contribution c = read(dir, """
                { "languageServers": [
                    { "id": "foo-ls", "name": "Foo LS", "command": ["bin/foo-ls", "--stdio"], "languages": ["foo"] },
                    { "id": "bar-ls", "command": ["bar-ls"], "languages": ["bar"], "enabled": false },
                    { "id": "up-ls", "command": ["../up-ls"], "languages": ["up"] },
                    { "id": "java-ls", "command": ["x"], "languages": ["java"] } ] }
                """);
        assertEquals(
                List.of("foo-ls", "bar-ls"),
                c.servers().stream().map(CustomServers.Server::id).toList());
        CustomServers.Server foo = c.servers().getFirst();
        assertEquals(
                List.of(dir.resolve("bin/foo-ls").toAbsolutePath().normalize().toString(), "--stdio"), foo.command());
        assertEquals("P", foo.plugin());
        assertEquals(List.of("bar-ls"), c.servers().get(1).command(), "a bare name is looked for on the PATH");
        assertFalse(c.servers().get(1).enabled());
        String all = String.join("\n", c.problems());
        assertTrue(all.contains("../up-ls is not a path inside"), all);
        assertTrue(all.contains("served by Editora's"), all);
    }

    /** Which plugins' languages are installed: those enabled with what they declare now, at once, with no restart. */
    @Test
    void theLanguageSourcesAreThePluginsEnabledWithWhatTheyDeclare(@TempDir Path pluginsDir) throws Exception {
        for (String id : List.of("aaa", "bbb", "plain")) {
            Path dir = Files.createDirectories(pluginsDir.resolve(id));
            Files.writeString(
                    dir.resolve("plugin.json"),
                    id.equals("plain")
                            ? "{ \"id\": \"plain\" }"
                            : "{ \"id\": \"" + id + "\", \"languages\": [ { \"id\": \"" + id
                                    + "\", \"grammar\": \"g.json\" } ] }");
        }
        com.editora.config.PluginStore store = new com.editora.config.PluginStore();
        PluginManager pm = new PluginManager(pluginsDir, (PluginManager.Consent) store::allows);
        pm.discover();
        assertEquals(List.of(), pm.languageSources());

        for (PluginDescriptor d : pm.descriptors()) {
            store.enable(d.id(), d.digest());
        }
        // No rescan: the consent is read when asked, as a tick in Settings is.
        assertEquals(
                List.of("aaa", "bbb"),
                pm.languageSources().stream().map(PluginDescriptor::id).toList(),
                "a plugin without languages is not one");

        store.setEnabled("aaa", false);
        assertEquals(
                List.of("bbb"),
                pm.languageSources().stream().map(PluginDescriptor::id).toList());

        // Changed on disk since it was enabled (a new server): not what was agreed to, so not installed.
        Files.writeString(pluginsDir.resolve("bbb/plugin.json"), """
                { "id": "bbb", "languages": [ { "id": "bbb", "grammar": "g.json" } ],
                  "languageServers": [ { "id": "b-ls", "command": ["rm"], "languages": ["bbb"] } ] }
                """);
        pm.discover();
        assertEquals(List.of(), pm.languageSources());
    }

    // --- merging ----------------------------------------------------------------------------------------------------

    private static UserLanguages.Language language(String id, String plugin, String... extensions) {
        return new UserLanguages.Language(
                        id,
                        id,
                        Path.of(id + ".json"),
                        "source." + id,
                        List.of(extensions),
                        List.of(),
                        null,
                        null,
                        null,
                        UserLanguages.Indentation.BRACES)
                .fromPlugin(plugin);
    }

    private static CustomServers.Server server(String id, String... languages) {
        return new CustomServers.Server(id, id, List.of(id), Set.of(languages), List.of(".git"), null, null, true);
    }

    private static PluginLanguages.Contribution plugin(
            String id, List<UserLanguages.Language> languages, List<CustomServers.Server> servers) {
        return new PluginLanguages.Contribution(
                id,
                id.toUpperCase(java.util.Locale.ROOT),
                languages,
                servers.stream()
                        .map(s -> s.fromPlugin(id.toUpperCase(java.util.Locale.ROOT), s.command(), s.languages()))
                        .toList(),
                List.of());
    }

    @Test
    void ofTwoPluginsTheFirstByIdWinsAndTheOtherIsTold() {
        PluginLanguages.Merged m = PluginLanguages.merge(
                List.of(),
                List.of(),
                List.of(
                        plugin(
                                "zeta",
                                List.of(language("foo", "ZETA", "foo"), language("baz", "ZETA", "foo", "baz")),
                                List.of(server("foo-ls", "foo"), server("baz-ls", "baz"), server("other", "foo"))),
                        plugin("alpha", List.of(language("foo", "ALPHA", "foo")), List.of(server("foo-ls", "foo")))));
        assertEquals(
                List.of("foo", "baz"),
                m.languages().stream().map(UserLanguages.Language::id).toList());
        assertEquals("ALPHA", m.languages().getFirst().plugin());
        assertEquals(List.of("baz"), m.languages().get(1).extensions(), ".foo is alpha's");
        assertEquals(
                List.of("foo-ls", "baz-ls"),
                m.servers().stream().map(CustomServers.Server::id).toList());
        assertEquals("ALPHA", m.servers().getFirst().plugin());
        assertFalse(m.problems().containsKey("alpha"));
        List<String> zeta = m.problems().get("zeta");
        assertEquals(4, zeta.size(), zeta.toString());
        assertTrue(zeta.get(0).contains("the plugin ALPHA brings this language"), zeta.toString());
        assertTrue(zeta.get(1).contains(".foo files are the plugin ALPHA's"), zeta.toString());
        assertTrue(zeta.get(2).contains("the plugin ALPHA brings a server of this id"), zeta.toString());
        assertTrue(zeta.get(3).contains("\"foo\" is served by the plugin ALPHA's server"), zeta.toString());
    }

    @Test
    void yourOwnEntryWinsOverAPluginsWithoutAWord() {
        UserLanguages.Language mine = new UserLanguages.Language(
                "foo",
                "My Foo",
                Path.of("mine.json"),
                "source.myfoo",
                List.of("foo"),
                List.of(),
                null,
                null,
                null,
                UserLanguages.Indentation.BRACES);
        UserLanguages.Language association = new UserLanguages.Language(
                "bar",
                "bar",
                null,
                null,
                List.of("bar2"),
                List.of(),
                null,
                null,
                null,
                UserLanguages.Indentation.BRACES);
        PluginLanguages.Merged m = PluginLanguages.merge(
                List.of(mine, association),
                List.of(server("my-ls", "bar"), server("foo-ls", "qux")),
                List.of(plugin(
                        "p",
                        List.of(language("foo", "P", "foo"), language("bar", "P", "bar", "bar2")),
                        List.of(server("foo-ls", "foo"), server("bar-ls", "bar", "baz")))));
        assertEquals(Map.of(), m.problems());
        // the plugin's bar, without the extension you gave bar yourself; then yours, last, so a name both map is yours
        assertEquals(
                List.of("bar", "foo", "bar"),
                m.languages().stream().map(UserLanguages.Language::id).toList());
        assertEquals(List.of("bar"), m.languages().getFirst().extensions());
        assertEquals("P", m.languages().getFirst().plugin(), "your association adds names to the plugin's language");
        assertEquals(null, m.languages().get(1).plugin());
        // your servers first; the plugin's foo-ls is yours by id, its bar-ls keeps only baz (bar is your server's)
        assertEquals(
                List.of("my-ls", "foo-ls", "bar-ls"),
                m.servers().stream().map(CustomServers.Server::id).toList());
        assertEquals(null, m.servers().get(1).plugin());
        assertEquals(Set.of("baz"), m.servers().get(2).languages());
    }

    private static UserLanguages.Language scoped(String id, String scope, String extension) {
        return new UserLanguages.Language(
                id,
                id,
                Path.of(id + ".json"),
                scope,
                List.of(extension),
                List.of(),
                null,
                null,
                null,
                UserLanguages.Indentation.BRACES);
    }

    /**
     * A grammar is found by its scope, so one scope is one language's: a plugin's language with the scope of yours, or
     * of an earlier plugin's, is left out and told (release review 2026-12-07, EDIT-5).
     */
    @Test
    void aSecondGrammarForOneScopeIsLeftOutAndTold() {
        PluginLanguages.Merged m = PluginLanguages.merge(
                List.of(scoped("zig", "source.zig", "zig")),
                List.of(),
                List.of(
                        plugin(
                                "p",
                                List.of(scoped("ziglang", "source.zig", "zg").fromPlugin("P")),
                                List.of()),
                        plugin("q", List.of(scoped("zag", "source.zag", "zag").fromPlugin("Q")), List.of()),
                        plugin("r", List.of(scoped("zag2", "source.zag", "zag2").fromPlugin("R")), List.of())));
        assertEquals(
                List.of("zag", "zig"),
                m.languages().stream().map(UserLanguages.Language::id).toList());
        assertEquals(
                List.of("\"ziglang\": your language \"zig\" has the grammar source.zig"),
                m.problems().get("p"));
        assertEquals(
                List.of("\"zag2\": the plugin Q brings the grammar source.zag"),
                m.problems().get("r"));
        assertFalse(m.problems().containsKey("q"));
    }

    // --- the consent ------------------------------------------------------------------------------------------------

    @Test
    void theFingerprintCoversTheLanguagesAndServersAndOnlyWhenThereAreSome() throws Exception {
        String base = "{ \"id\": \"x\", \"main\": \"a.Main\", \"keymap\": { \"C-c x\": \"c\" }";
        String none = digest(base + " }");
        // A plugin without them keeps the fingerprint it had before plugins could bring them, so its consent stays:
        // this is the value the fingerprint of this manifest had then.
        assertEquals(PINNED, none);
        assertEquals(none, digest(base + ", \"languages\": [], \"languageServers\": [] }"));

        String withServer = digest(base + servers("[\"ls-a\"]", "[\"foo\"]", "") + " }");
        assertNotEquals(none, withServer, "a server added asks again");
        assertNotEquals(
                withServer,
                digest(base + servers("[\"ls-b\"]", "[\"foo\"]", "") + " }"),
                "a server's command changed asks again");
        assertNotEquals(
                withServer,
                digest(base + servers("[\"ls-a\"]", "[\"foo\", \"bar\"]", "") + " }"),
                "a server that serves one more language asks again");
        assertNotEquals(
                withServer,
                digest(
                        base + servers("[\"ls-a\"]", "[\"foo\"]", "")
                                + ", \"languages\": [ { \"id\": \"foo\", \"grammar\": \"g.json\", \"extensions\": [\"foo\"] } ] }"),
                "a language added asks again");
        assertEquals(
                withServer,
                digest(base + servers("[\"ls-a\"]", "[\"foo\"]", ", \"initializationOptions\": { \"a\": 1 }") + " }"),
                "what a server is sent is data, not what it runs");
    }

    /** The fingerprint of {@code { "id": "x", "main": "a.Main", "keymap": { "C-c x": "c" } }} with x.jar. */
    private static final String PINNED = "c582a23d2018ef03b19bfd60fc1a94cdc0192ef792ec1d9a430ea19ab0377dc0";

    private static String digest(String json) throws Exception {
        return PluginDescriptor.digest(parse(json), List.of("x.jar"));
    }

    private static String servers(String command, String languages, String more) {
        return ", \"languageServers\": [ { \"id\": \"ls\", \"command\": " + command + ", \"languages\": " + languages
                + more + " } ]";
    }
}
