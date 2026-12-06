package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.MessageType;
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
 * What a language server said is kept for "LSP: Show Server Log…": Info and Log messages the Debug Log never showed,
 * and the last words of a session that ended (LSP/DAP review 2026-12-06, U2).
 */
@Tag("fx")
class LspServerLogFxTest {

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
        manager.setSessionStarterForTest(s -> s.attachForTest(new FakeLanguageServer(), new ServerCapabilities()));
        manager.configure(true, Map.of("bash", "bash-language-server"));
    }

    @AfterEach
    void tearDown() {
        manager.close();
    }

    @Test
    void aServersMessagesAreKeptAndOutliveItsSession() throws Exception {
        Path root =
                Files.createDirectories(dir.resolve("repo")).toAbsolutePath().normalize();
        Files.createDirectories(root.resolve(".git"));
        Path script = Files.writeString(root.resolve("main.sh"), "echo hi\n");
        manager.openDocument(script, root, "shell", "echo hi\n");
        LanguageServerSession s = manager.sessionForTest(script);
        s.logMessage(new MessageParams(MessageType.Info, "Workspace loaded: 0 packages"));
        s.showMessage(new MessageParams(MessageType.Error, "Failed to load workspace"));

        assertEquals(List.of("bash"), manager.loggedServerIds());
        String log = manager.serverLog("bash");
        assertTrue(log.contains("[info] Workspace loaded: 0 packages"), log);
        assertTrue(log.contains("[message] Failed to load workspace"), log);

        manager.shutdownServerAt("bash", root); // it stops (or crashes): what it said stays readable
        assertEquals(List.of("bash"), manager.loggedServerIds());
        assertTrue(manager.serverLog("bash").contains("(ended)"), manager.serverLog("bash"));
        assertTrue(manager.serverLog("bash").contains("Failed to load workspace"));
    }
}
