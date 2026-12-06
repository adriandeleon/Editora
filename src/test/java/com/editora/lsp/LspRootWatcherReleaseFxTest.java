package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import org.eclipse.lsp4j.ServerCapabilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A root's file watcher goes with the last server on it. Watchers were only closed with the window: a day of files
 * opened in nine repositories left the ninth unwatched (the cap is {@value LspFileWatching#MAX_ROOT_WATCHERS})
 * while the first eight, their servers long evicted, held their inotify watches (LSP/DAP review 2026-12-06, M5).
 */
@Tag("fx")
class LspRootWatcherReleaseFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    private LspManager manager;

    @BeforeEach
    void setUp() {
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        manager.setSessionStarterForTest(
                session -> session.attachForTest(new FakeLanguageServer(), new ServerCapabilities()));
        manager.configure(true, Map.of("bash", "bash-language-server"));
    }

    @AfterEach
    void tearDown() {
        manager.close();
    }

    private Path repo(String name) throws Exception {
        Path root = Files.createDirectories(dir.resolve(name)).toAbsolutePath().normalize();
        Files.createDirectories(root.resolve(".git"));
        Path script = Files.writeString(root.resolve("main.sh"), "echo hi\n");
        manager.openDocument(script, root, "shell", "echo hi\n");
        return root;
    }

    @Test
    void aStoppedServersRootIsNoLongerWatched() throws Exception {
        Path a = repo("a");
        Path b = repo("b");
        assertEquals(Set.of(a, b), manager.watchedRoots());

        manager.shutdownServerAt("bash", a);

        assertEquals(Set.of(b), manager.watchedRoots(), "a's watcher went with its server; b's stays");
    }

    @Test
    void aNinthRootIsWatchedOnceEarlierServersHaveGone() throws Exception {
        for (int i = 0; i < LspFileWatching.MAX_ROOT_WATCHERS; i++) {
            Path root = repo("r" + i);
            manager.shutdownServerAt("bash", root); // evicted, as an idle server is
        }
        Path ninth = repo("ninth");
        assertTrue(manager.watchedRoots().contains(ninth), "watched: " + manager.watchedRoots());
    }
}
