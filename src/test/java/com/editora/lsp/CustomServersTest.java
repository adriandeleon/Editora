package com.editora.lsp;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The user's own language servers ({@code language-servers.json}) and how the registry serves them. */
class CustomServersTest {

    @AfterEach
    void nothingInstalled() {
        CustomServers.install(List.of());
    }

    private static CustomServers.Parsed parse(String json) {
        return CustomServers.parse(json, LspServerRegistry.builtInServerIds(), LspServerRegistry::builtInServerIdFor);
    }

    private static final String ZLS = """
            {
              // comments and trailing commas, as VS Code allows
              "servers": [{
                "id": "zls", "name": "ZLS", "command": ["zls", "--enable-debug-log"], "languages": ["zig"],
                "rootMarkers": ["build.zig"],
                "initializationOptions": {"semantic_tokens": "full"},
                "settings": {"zls": {"enable_snippets": false}, "flat.key": 1},
              }]
            }
            """;

    @Test
    void aServerIsReadWithItsCommandLanguagesAndWhatToSendIt() {
        CustomServers.Parsed parsed = parse(ZLS);
        assertEquals(List.of(), parsed.problems());
        CustomServers.Server zls = parsed.servers().getFirst();
        assertEquals("zls", zls.id());
        assertEquals(List.of("zls", "--enable-debug-log"), zls.command());
        assertEquals(List.of("build.zig"), zls.rootMarkers());
        assertTrue(zls.enabled(), "on unless the file says false");
        assertEquals(Map.of("semantic_tokens", "full"), zls.initializationOptions());
    }

    @Test
    void serversThatCannotBeUsedAreRefusedWithTheReason() {
        CustomServers.Parsed parsed = parse("""
                [
                  {"id": "python", "command": ["x"], "languages": ["nim"]},
                  {"id": "basedpyright", "command": ["basedpyright-langserver", "--stdio"], "languages": ["python"]},
                  {"id": "nolang", "command": ["x"]},
                  {"id": "nocmd", "command": "zls", "languages": ["zig"]},
                  {"id": "marksman", "command": ["marksman", "server"], "languages": ["markdown"]},
                  {"id": "other", "command": ["y"], "languages": ["markdown"]}
                ]
                """);
        assertEquals(
                List.of("marksman"),
                parsed.servers().stream().map(CustomServers.Server::id).toList());
        assertEquals(5, parsed.problems().size(), parsed.problems().toString());
        assertTrue(
                parsed.problems().get(1).contains("Settings → LSP"),
                parsed.problems().get(1));
        assertTrue(parse("{").problems().size() == 1, "a broken file says why");
    }

    /** {@link CustomServers#ids} is the file's order, which Doctor and Settings → LSP list them in. */
    @Test
    void theServersKeepTheFilesOrder() {
        List<String> ids = List.of("zls", "marksman", "gleam", "nimlangserver", "ols", "taplo2", "vls");
        CustomServers.install(ids.stream()
                .map(id -> new CustomServers.Server(
                        id, id, List.of(id), java.util.Set.of("lang-" + id), List.of(".git"), null, null, true))
                .toList());
        assertEquals(ids, CustomServers.ids());
    }

    @Test
    void theRegistryServesTheirLanguagesWithTheirCommand() {
        CustomServers.install(parse(ZLS).servers());
        assertTrue(LspServerRegistry.isSupported("zig"));
        assertEquals("zls", LspServerRegistry.serverIdFor("zig"));
        assertNull(LspServerRegistry.builtInServerIdFor("zig"));
        assertEquals(List.of("build.zig"), LspServerRegistry.rootMarkersFor("zig"));
        assertEquals(List.of("build.zig"), LspServerRegistry.rootMarkersForServer("zls"));
        LspServerRegistry.ServerSpec spec = LspServerRegistry.specFor("zig", Map.of());
        assertNotNull(spec);
        assertEquals(List.of("zls", "--enable-debug-log"), spec.command());
        // A command the window passes for it (blank, or the shown default) never replaces the file's argv.
        assertEquals(List.of("zls", "--enable-debug-log"), LspServerRegistry.commandFor("zls", Map.of("zls", "")));
        assertEquals(
                List.of("zls", "--enable-debug-log"), LspServerRegistry.remoteCommandFor("zls", "/local/zls", null));
        assertEquals(List.of("ssh-zls"), LspServerRegistry.remoteCommandFor("zls", null, "ssh-zls"));
        // Editora's own servers are untouched.
        assertEquals("python", LspServerRegistry.serverIdFor("python"));
        CustomServers.install(List.of());
        assertFalse(LspServerRegistry.isSupported("zig"));
    }

    @Test
    void itsInitializationOptionsAndSettingsAreWhatItIsSent() {
        CustomServers.install(parse(ZLS).servers());
        assertEquals(Map.of("semantic_tokens", "full"), ServerInitOptions.initOptionsFor("zls", List.of()));
        assertEquals(Map.of("enable_snippets", false), LspServerSettings.answer("zls", "zls"));
        assertEquals(false, LspServerSettings.answer("zls", "zls.enable_snippets"));
        assertEquals(1, LspServerSettings.answer("zls", "flat.key"), "a flat key with a dot in it");
        assertNull(LspServerSettings.answer("zls", "nothing.here"));
        assertNotNull(LspServerSettings.answer("zls", null), "no section: the whole object");
        assertEquals(
                Map.of("zls", Map.of("enable_snippets", false), "flat.key", 1), LspServerSettings.push("zls", false));
        assertNull(ServerInitOptions.initOptionsFor("unknown", List.of()));
    }
}
