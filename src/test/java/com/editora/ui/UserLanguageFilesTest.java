package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.CustomServers;
import com.editora.plugin.PluginLanguages;
import com.editora.text.UserLanguages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reading, installing and recognising the user's language files, and the switches a server of theirs leaves alone. */
class UserLanguageFilesTest {

    @AfterEach
    void nothingInstalled() {
        UserLanguageFiles.installPlugins(List.of());
        UserLanguageFiles.install(new UserLanguageFiles.Loaded(List.of(), List.of(), List.of()));
    }

    /**
     * The plugins' languages are installed beside yours, which win; a clash between two plugins is the later one's
     * problem; and installing the same again changes nothing (no window re-reads its files' languages for it).
     */
    @Test
    void thePluginsLanguagesAreInstalledBesideYoursAndTheirProblemsKept() {
        UserLanguages.Language mine = new UserLanguages.Language(
                "foo",
                "My Foo",
                Path.of("mine.json"),
                "source.myfoo",
                List.of("myfoo"),
                List.of(),
                null,
                null,
                null,
                UserLanguages.Indentation.BRACES);
        UserLanguageFiles.install(new UserLanguageFiles.Loaded(List.of(mine), List.of(), List.of()));
        List<PluginLanguages.Contribution> plugins = List.of(
                new PluginLanguages.Contribution("b", "B", List.of(lang("bar", "B", "bar")), List.of(), List.of()),
                new PluginLanguages.Contribution(
                        "a", "A", List.of(lang("foo", "A", "foo"), lang("baz", "A", "bar")), List.of(), List.of()));

        assertTrue(UserLanguageFiles.installPlugins(plugins));
        assertEquals("My Foo", UserLanguages.byId("foo").name(), "yours wins over the plugin's");
        assertEquals("baz", com.editora.text.LanguageRegistry.forFileName("x.bar"), "a is first by id");
        assertEquals("bar", UserLanguages.byId("bar").id());
        assertEquals(List.of(), UserLanguageFiles.pluginProblems("a"));
        assertEquals(
                1,
                UserLanguageFiles.pluginProblems("b").size(),
                UserLanguageFiles.pluginProblems("b").toString());
        assertFalse(UserLanguageFiles.installPlugins(plugins), "the same again changes nothing");

        assertTrue(UserLanguageFiles.installPlugins(List.of()));
        assertEquals(null, UserLanguages.byId("baz"));
        assertEquals("plaintext", com.editora.text.LanguageRegistry.forFileName("x.bar"));
        assertEquals(List.of(), UserLanguageFiles.pluginProblems("b"));
    }

    private static UserLanguages.Language lang(String id, String plugin, String extension) {
        return new UserLanguages.Language(
                        id,
                        id,
                        Path.of(id + ".json"),
                        "source." + id,
                        List.of(extension),
                        List.of(),
                        null,
                        null,
                        null,
                        UserLanguages.Indentation.BRACES)
                .fromPlugin(plugin);
    }

    @Test
    void theFilesAreReadInstalledAndTheirProblemsNamed(@TempDir Path config) throws Exception {
        Path grammars = Files.createDirectories(config.resolve(UserLanguages.GRAMMAR_DIR));
        Files.writeString(grammars.resolve("zig.json"), "{\"scopeName\": \"source.zig\", \"fileTypes\": [\"zig\"]}");
        Files.writeString(
                grammars.resolve("j.json"),
                "{\"scopeName\": \"source.java\", \"fileTypes\": [\"jjj\"], \"patterns\": []}");
        Files.writeString(config.resolve(UserLanguages.FILE_NAME), """
                [{"id": "jjj", "grammar": "grammars/j.json", "extensions": ["jjj"]}]
                """);
        Files.writeString(config.resolve(CustomServers.FILE_NAME), """
                {"servers": [{"id": "zls", "command": ["zls"], "languages": ["zig"]},
                             {"id": "bad", "command": ["x"], "languages": ["java"]}]}
                """);
        UserLanguageFiles.Loaded loaded = UserLanguageFiles.read(config);
        assertEquals(
                List.of("zig"),
                loaded.languages().stream().map(UserLanguages.Language::id).toList());
        assertEquals(
                List.of("zls"),
                loaded.servers().stream().map(CustomServers.Server::id).toList());
        assertEquals(2, loaded.problems().size(), loaded.problems().toString());
        assertTrue(
                loaded.problems().getFirst().contains("source.java"),
                loaded.problems().toString());

        UserLanguageFiles.install(loaded);
        assertTrue(UserLanguages.byId("zig") != null);
        assertEquals("zls", CustomServers.forLanguage("zig").id());
        EditorBuffer.setUserServerLanguages(CustomServers.languages());
        assertEquals(
                List.of("zls"),
                LspServerCommands.allServerIds()
                        .subList(
                                LspServerCommands.allServerIds().size() - 1,
                                LspServerCommands.allServerIds().size()));
    }

    @Test
    void theFilesAreRecognisedWhenSaved(@TempDir Path config) {
        assertTrue(UserLanguageFiles.isUserLanguageFile(config, config.resolve("languages.json")));
        assertTrue(UserLanguageFiles.isUserLanguageFile(config, config.resolve("language-servers.json")));
        assertTrue(UserLanguageFiles.isUserLanguageFile(config, config.resolve("grammars/zig.tmLanguage.json")));
        assertFalse(UserLanguageFiles.isUserLanguageFile(config, config.resolve("grammars/sub/zig.json")));
        assertFalse(UserLanguageFiles.isUserLanguageFile(config, config.resolve("settings.json")));
        assertFalse(UserLanguageFiles.isUserLanguageFile(config, config.resolve("other/languages.json")));
    }

    @Test
    void anExampleIsWrittenOnlyWhenThereIsNoFile(@TempDir Path config) throws Exception {
        Path file = config.resolve("sub").resolve(CustomServers.FILE_NAME);
        UserLanguageFiles.ensure(file, CustomServers.EXAMPLE);
        assertEquals(CustomServers.EXAMPLE, Files.readString(file));
        assertTrue(CustomServers.parse(CustomServers.EXAMPLE, java.util.Set.of(), l -> null)
                .problems()
                .isEmpty());
        assertTrue(UserLanguages.parse(UserLanguages.EXAMPLE, config, java.util.Set.of(), p -> null)
                .problems()
                .isEmpty());
        Files.writeString(file, "mine");
        UserLanguageFiles.ensure(file, CustomServers.EXAMPLE);
        assertEquals("mine", Files.readString(file));
    }

    /**
     * The id→Settings switches end in Java's: a server of the user's must not read Java's command, nor flip Java's
     * switch when the palette toggles it.
     */
    @Test
    void aServerOfTheUsersNeverReadsOrSetsJavasSettings() {
        CustomServers.install(List.of(new CustomServers.Server(
                "zls", "ZLS", List.of("zls"), java.util.Set.of("zig"), List.of(".git"), null, null, true)));
        Settings s = new Settings();
        s.setJavaLspCommand("my-jdtls");
        assertEquals("", LspServerCommands.serverCommand(s, "zls"));
        boolean javaOn = s.isJavaLspEnabled();
        LspServerCommands.setServerEnabled(s, "zls", !javaOn);
        assertEquals(javaOn, s.isJavaLspEnabled());
        CustomServers.install(List.of());
        assertEquals(List.of(LspServerCommands.SERVER_IDS), LspServerCommands.allServerIds());
    }
}
