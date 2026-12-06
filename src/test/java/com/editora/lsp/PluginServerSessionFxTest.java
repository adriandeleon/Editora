package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.testkit.Await;
import org.eclipse.lsp4j.ServerCapabilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A plugin's language server, installed beside the user's ({@code CustomServers}), is started as theirs is: through
 * the LSP switch, with the program the plugin ships resolved inside its folder, and not at all while LSP is off.
 */
@Tag("fx")
class PluginServerSessionFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private final List<LanguageServerSession> sessions = new CopyOnWriteArrayList<>();
    private final List<FakeLanguageServer> servers = new CopyOnWriteArrayList<>();

    private void startManager(boolean lspOn, Path pluginDir) {
        // What PluginLanguages.read makes of {"command": ["bin/foo-ls", "--stdio"]} in a plugin's folder.
        CustomServers.install(List.of(new CustomServers.Server(
                        "foo-ls",
                        "Foo LS",
                        List.of("unused"),
                        java.util.Set.of("foo"),
                        List.of(".git"),
                        null,
                        null,
                        true)
                .fromPlugin(
                        "Foo Tools",
                        List.of(pluginDir.resolve("bin/foo-ls").toString(), "--stdio"),
                        java.util.Set.of("foo"))));
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        manager.setSessionStarterForTest(session -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            sessions.add(session);
            servers.add(fake);
            session.attachForTest(fake, new ServerCapabilities());
        });
        manager.configure(lspOn, Map.of());
    }

    @AfterEach
    void tearDown() {
        if (manager != null) {
            manager.shutdownAll();
        }
        CustomServers.install(List.of());
    }

    @Test
    void aFileOfThePluginsLanguageOpensOnItsServer() throws Exception {
        Path plugin = Files.createDirectories(root.resolve("plugins/foo"));
        Path project = Files.createDirectories(root.resolve("project"));
        Files.createDirectories(project.resolve(".git"));
        Path file = project.resolve("main.foo");
        Files.writeString(file, "foo\n");
        startManager(true, plugin);

        manager.openDocument(file, project, "foo", "foo\n");

        Await.until(
                () -> !servers.isEmpty() && !servers.getFirst().opened.isEmpty(), "didOpen", Duration.ofSeconds(10));
        assertTrue(manager.hasSessionForTest("foo-ls", project));
        assertEquals(
                List.of(plugin.resolve("bin/foo-ls").toString(), "--stdio"),
                sessions.getFirst().specCommand());
    }

    @Test
    void withLspOffItIsNotStarted() throws Exception {
        Path plugin = Files.createDirectories(root.resolve("plugins/foo"));
        Path file = root.resolve("main.foo");
        Files.writeString(file, "foo\n");
        startManager(false, plugin);

        manager.openDocument(file, root, "foo", "foo\n");

        // openDocument decides on the calling thread: with LSP off no session is made, so none can start later
        assertTrue(sessions.isEmpty());
        assertFalse(manager.hasSessionForTest("foo-ls", root));
    }
}
