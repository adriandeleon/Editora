package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two windows on one Java project share one jdtls, and a file open in both is one document on it, holding the text
 * of the window it last heard from. A window that asks about the document must send its own text first, even when
 * its own buffer has not changed since it last sent: otherwise a format computed on the other window's text was
 * applied to this one's, shifting every line (LSP/DAP review 2026-12-06, H1).
 */
@Tag("fx")
class LspSharedDocumentSyncFxTest {

    private static final String DISK = "class A {}\n";
    private static final String EDITED = "class A {\n    int edited;\n}\n";

    @TempDir
    Path root;

    private LspManager a;
    private LspManager b;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        a = window();
        b = window();
        LspTestHooks.shareServers(a, b);
    }

    private static LspManager window() {
        LspManager m = new LspManager((f, d) -> {}, (t, msg) -> {});
        LspTestHooks.useFakeSessions(m);
        m.configure(true, Map.of("java", "jdtls"));
        return m;
    }

    @AfterEach
    void tearDown() {
        a.shutdownAll();
        b.shutdownAll();
    }

    private void awaitServerText(Path file, String expected, String what) throws InterruptedException {
        Await.until(() -> expected.equals(a.sentText(file, file)), what, Duration.ofSeconds(10));
    }

    @Test
    void aRequestSendsThisWindowsTextAfterAnotherWindowReplacedIt() throws Exception {
        Path file = root.resolve("A.java");
        Files.writeString(file, DISK);
        a.openDocument(file, root, "java", DISK);
        assertFalse(a.openedMoreThanOnce(file), "one opener: a request sends only what changed");

        EditorBuffer buffer = FxTestSupport.callOnFx(EditorBuffer::new);
        FxTestSupport.runOnFx(() -> {
            buffer.setContent(EDITED); // window A's unsaved edit
            buffer.setLspChangeListener(text -> a.changeDocument(file, text));
            buffer.sendLspChange();
        });
        awaitServerText(file, EDITED, "window A's edit reached the server");

        b.openDocument(file, root, "java", DISK); // window B opens the file from disk
        awaitServerText(file, DISK, "the server holds window B's text");
        assertTrue(a.openedMoreThanOnce(file));

        FxTestSupport.runOnFx(() -> LspCoordinator.syncText(a, buffer, file)); // A formats, no typing first
        awaitServerText(file, EDITED, "window A sent its own text before asking");
        assertEquals(EDITED, b.sentText(file, file), "one document on the shared server");
    }
}
