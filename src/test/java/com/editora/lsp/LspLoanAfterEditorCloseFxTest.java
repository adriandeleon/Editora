package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import com.editora.testkit.Await;
import org.eclipse.lsp4j.ServerCapabilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * A file the Project Map has on loan, opened and edited in a tab, then closed with "Don't save": the server keeps
 * the document open for the loan, and must hold the file as it is on disk again, not the edits just thrown away
 * (LSP/DAP review 2026-12-06, S8).
 */
@Tag("fx")
class LspLoanAfterEditorCloseFxTest {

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

    @Test
    void closingAnEditorOverALentDocumentGivesTheServerTheDiskTextBack() throws Exception {
        Path root =
                Files.createDirectories(dir.resolve("repo")).toAbsolutePath().normalize();
        Files.createDirectories(root.resolve(".git"));
        Path main = Files.writeString(root.resolve("main.sh"), "echo main\n");
        Path lib = Files.writeString(root.resolve("lib.sh"), "echo disk\n");
        manager.openDocument(main, root, "shell", "echo main\n"); // the server runs for the folder

        Runnable loan = manager.lendDocument(lib, "echo disk\n"); // a linked card on the Project Map
        assertNotNull(loan);
        manager.openDocument(lib, root, "shell", "echo unsaved edit\n"); // opened in a tab and edited
        Await.until(
                () -> "echo unsaved edit\n".equals(manager.sentText(main, lib)),
                "the editor's text reached the server",
                Duration.ofSeconds(10));

        manager.closeDocument(lib); // closed with "Don't save"

        Await.until(
                () -> "echo disk\n".equals(manager.sentText(main, lib)),
                "the loan's document is the file on disk again",
                Duration.ofSeconds(10));
        loan.run();
        assertEquals(null, manager.sentText(main, lib), "the last loan ended: closed on the server");
    }
}
