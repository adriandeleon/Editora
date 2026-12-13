package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;

import com.editora.editor.EditorBuffer;
import com.editora.editor.crypto.EncryptionState;
import com.editora.history.HistoryRevision;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The read tools against a real window: the file rule, no server, and a file's Local History after a save. */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpReadToolsFxTest {

    @TempDir
    static Path work;

    private FxWindowFixture fx;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    private static <T> T onFx(Callable<T> c) {
        try {
            return FxTestSupport.callOnFx(c);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private EditorBuffer open(String name, String text) throws Exception {
        Path file = work.toRealPath().resolve(name);
        Files.writeString(file, text);
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(file, 0));
        Await.until(
                () -> {
                    EditorBuffer b = onFx(
                            () -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {}));
                    return b != null && file.equals(b.getPath()) && !b.isLoading();
                },
                "the file opened");
        return onFx(() -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {}));
    }

    @Test
    void aFileNoServerServesSaysSoAndAClosedFileIsRefused() throws Exception {
        EditorBuffer b = open("plain.txt", "hello\n");
        IllegalStateException none = assertThrows(
                IllegalStateException.class,
                () -> fx.controller.navigate(b.getPath().toString(), 1, 1, false));
        assertEquals("No language server serves this file.", none.getMessage());
        IllegalStateException closed = assertThrows(
                IllegalStateException.class,
                () -> fx.controller.hover(work.resolve("nope.txt").toString(), 1, 1));
        assertTrue(closed.getMessage().startsWith("No open buffer"), closed.getMessage());
    }

    /**
     * The first save of a file in a session keeps two revisions, each recorded off the FX thread: the text it
     * replaced (BASELINE) and the text it wrote (SAVE). The test used to wait for the first one only and then
     * asked for the revision past the end, which the second one could fill meanwhile, so nothing was thrown.
     * It now waits for both.
     */
    @Test
    void localHistoryListsTheSavesAndReadsARevision() throws Exception {
        EditorBuffer b = open("kept.txt", "one\n");
        String path = b.getPath().toString();
        FxTestSupport.runOnFx(() -> b.getArea().replaceText("two\n"));
        FxTestSupport.runOnFx(() -> fx.controller.registry.run("file.save"));
        Await.until(() -> fx.controller.localHistory(path).size() >= 2, "the baseline and the save were kept");
        var revisions = fx.controller.localHistory(path);
        assertEquals(2, revisions.size(), revisions::toString);
        assertEquals(0, revisions.get(0).index());
        assertEquals(1, revisions.get(1).index());
        assertEquals(
                Set.of(HistoryCoordinator.REASON_BASELINE, HistoryRevision.REASON_SAVE),
                Set.of(revisions.get(0).reason(), revisions.get(1).reason()));
        assertEquals(
                Set.of("one\n", "two\n"),
                Set.of(fx.controller.localHistoryText(path, 0), fx.controller.localHistoryText(path, 1)));
        assertThrows(IllegalStateException.class, () -> fx.controller.localHistoryText(path, 2));
    }
    /**
     * MCP review 2026-11-29, findings 7 and 8: {@code todo_scan} gave an encrypted buffer's decrypted lines, and the
     * selection tools (and Claude Code's {@code selection_changed}) its selected text. Neither leaves Editora now.
     */
    @Test
    void anEncryptedBuffersTodosAndSelectionStayInTheEditor() throws Exception {
        EditorBuffer b = open("secrets.txt", "TODO rotate key AKIA1234\n");
        FxTestSupport.runOnFx(() -> {
            fx.controller.config.getSettings().setTodoHighlight(true);
            b.getArea().selectRange(0, 15);
        });
        assertTrue(
                fx.controller.todoScan().stream().anyMatch(t -> t.text().contains("AKIA")),
                "a plain buffer's TODO is found");
        assertEquals("TODO rotate key", fx.controller.getSelection().selectedText());
        FxTestSupport.runOnFx(
                () -> b.encryption().setState(new EncryptionState(EncryptionState.Mode.PASSPHRASE, List.of(), true)));
        try {
            assertTrue(
                    fx.controller.todoScan().stream().noneMatch(t -> t.text().contains("AKIA")),
                    "no decrypted line in todo_scan");
            assertEquals("", fx.controller.getSelection().selectedText(), "no selected text of an encrypted buffer");
        } finally {
            FxTestSupport.runOnFx(() -> b.encryption().setState(null));
        }
    }
}
