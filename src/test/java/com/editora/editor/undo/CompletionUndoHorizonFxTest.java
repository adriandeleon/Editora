package com.editora.editor.undo;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A grouped edit whose oldest steps fell off the history is not half undone: that left the document in a state it
 * never had (core editor review 2026-11-29, finding 17).
 */
@Tag("fx")
class CompletionUndoHorizonFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @Test
    void aGroupCutByTheHistoryLimitIsNotHalfUndone() throws Exception {
        runOnFx(() -> {
            CodeArea area = new CodeArea("abc");
            area.setUndoManager(CompletionUndoFactory.forDocument(area, () -> area, 2, Duration.ofMillis(500)));
            var undo = area.getUndoManager();
            Runnable end = CompletionUndoManager.begin(area, null);
            area.insertText(3, "1");
            undo.preventMerge();
            area.insertText(4, "2");
            undo.preventMerge();
            area.insertText(5, "3"); // three steps; the history keeps two
            end.run();
            assertEquals("abc123", area.getText());

            assertFalse(undo.undo(), "the group cannot be undone whole");
            assertEquals("abc123", area.getText(), "and is not undone in part");

            CodeArea whole = new CodeArea("abc");
            whole.setUndoManager(CompletionUndoFactory.forDocument(whole, () -> whole, 10, Duration.ofMillis(500)));
            Runnable done = CompletionUndoManager.begin(whole, null);
            whole.insertText(3, "1");
            whole.getUndoManager().preventMerge();
            whole.insertText(4, "2");
            done.run();
            assertTrue(whole.getUndoManager().undo());
            assertEquals("abc", whole.getText(), "a whole group still undoes in one step");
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
