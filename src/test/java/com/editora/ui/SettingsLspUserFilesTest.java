package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import com.editora.lsp.CustomServers;
import com.editora.text.UserLanguages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** What Settings → LSP shows for the user's own language servers and languages. */
class SettingsLspUserFilesTest {

    @AfterEach
    void nothingInstalled() {
        CustomServers.install(List.of());
        UserLanguages.install(List.of());
    }

    @Test
    void theRowsNameWhatTheFilesHoldOrThatThereIsNothing() {
        assertEquals(tr("settings.lsp.none"), SettingsLspPage.customServersText());
        assertEquals(tr("settings.lsp.none"), SettingsLspPage.userLanguagesText());

        CustomServers.install(List.of(
                new CustomServers.Server(
                        "zls", "ZLS", List.of("zls"), Set.of("zig", "zon"), List.of(".git"), null, null, true),
                new CustomServers.Server(
                        "marksman",
                        "Marksman",
                        List.of("marksman"),
                        Set.of("markdown"),
                        List.of(".git"),
                        null,
                        null,
                        true)));
        assertEquals("ZLS (zig, zon), Marksman (markdown)", SettingsLspPage.customServersText());

        UserLanguages.install(List.of(
                language("zig", "Zig", Path.of("z.json")),
                language("odin", "Odin", Path.of("o.json")),
                language("groovy", "groovy", null))); // only names for Editora's Groovy: not a language of theirs
        assertEquals("Odin, Zig", SettingsLspPage.userLanguagesText());
    }

    /** A plugin's server and language are listed with yours, each with the plugin's name. */
    @Test
    void aPluginsServerAndLanguageNameThePlugin() {
        CustomServers.install(List.of(new CustomServers.Server(
                        "foo-ls", "Foo LS", List.of("foo-ls"), Set.of("foo"), List.of(".git"), null, null, true)
                .fromPlugin("Foo Tools", List.of("foo-ls"), Set.of("foo"))));
        assertEquals(
                tr("settings.lsp.pluginServer", "Foo LS", "foo", "Foo Tools"), SettingsLspPage.customServersText());

        UserLanguages.install(List.of(language("foo", "Foo", Path.of("f.json")).fromPlugin("Foo Tools")));
        assertEquals(tr("settings.lsp.pluginLanguage", "Foo", "Foo Tools"), SettingsLspPage.userLanguagesText());
    }

    private static UserLanguages.Language language(String id, String name, Path grammar) {
        return new UserLanguages.Language(
                id,
                name,
                grammar,
                grammar == null ? null : "source." + id,
                List.of(id),
                List.of(),
                null,
                null,
                null,
                UserLanguages.Indentation.BRACES);
    }
}
