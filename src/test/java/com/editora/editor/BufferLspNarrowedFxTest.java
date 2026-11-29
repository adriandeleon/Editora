package com.editora.editor;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import com.editora.text.LspTextEdit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A language server's edits address the whole document, so a narrowed buffer, whose area holds only the region,
 * refuses them. A format reply that landed after Narrow wrote its whole-document positions into the region (core
 * editor review 2026-11-29, finding 4).
 */
@Tag("fx")
class BufferLspNarrowedFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @Test
    void aNarrowedBufferRefusesWholeDocumentEdits() throws Exception {
        runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            try {
                String text = "line0\nline1\nline2\nline3\n";
                b.setInitialContent(text);
                assertTrue(b.narrowTo(12, 24), "narrowed to lines 2 and 3");
                String region = b.getArea().getText();
                // "line0" → "LINE0" in document coordinates: line 0 of the area is the document's line 2
                List<LspTextEdit> edits = List.of(new LspTextEdit(0, 0, 0, 5, "LINE0"));
                b.applyLspEdits(edits);
                assertEquals(region, b.getArea().getText(), "the region is untouched");
                assertEquals(text, b.getContent(), "and so is the document");
                assertFalse(b.applyLspEditsAtomically(edits), "the strict path says it refused");
                assertFalse(b.canPlaceLspEdits(edits));

                b.widen();
                b.applyLspEdits(edits);
                assertEquals("LINE0\nline1\nline2\nline3\n", b.getContent(), "widened: applied as before");
            } finally {
                b.dispose();
            }
        });
    }

    private static void runOnFx(Runnable task) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS), "FX task timed out");
        if (failure.get() instanceof Error e) {
            throw e;
        }
        if (failure.get() instanceof Exception e) {
            throw e;
        }
    }
}
