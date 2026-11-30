package com.editora.editor.undo;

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

/** The minimal cases of the undo bugs {@code UndoRedoPropertyFxTest} found, one test each. */
@Tag("fx")
class UndoPropertyFindingsFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    /**
     * A completion's group of edits in which one edit equals the one before it (the same text inserted at the same
     * place) is still undone as one step. The group listened for changes of the next undo entry, which compares
     * entries with {@code equals}: the second edit went unrecorded, so undo took back only part of the group, and
     * with a third edit after it undo refused for good.
     */
    @Test
    void aGroupWithTwoEqualEditsUndoesAndRedoesAsOneStep() throws Exception {
        runOnFx(() -> {
            CodeArea area = new CodeArea("ab");
            area.setUndoManager(CompletionUndoFactory.forDocument(area, () -> area, 300, UndoMerge.PAUSE));
            var undo = area.getUndoManager();
            Runnable end = CompletionUndoManager.begin(area, null);
            area.insertText(2, "x\ny");
            area.insertText(2, "x\ny"); // equal to the edit before it
            area.replaceText(3, 4, "\t");
            end.run();
            assertEquals("abx\tyx\ny", area.getText());

            assertTrue(undo.undo(), "the group can be undone");
            assertEquals("ab", area.getText(), "all of it, in one step");
            assertFalse(undo.undo(), "nothing before it");
            assertTrue(undo.redo());
            assertEquals("abx\tyx\ny", area.getText(), "and redone in one step");
        });
    }

    /**
     * Two multi-range edits in a row (a multi-caret command, an LSP edit) undo one at a time. UndoFX merged two
     * batches of the same size pair by pair; for these two that made a batch whose inverse is not what the document
     * received, and the undo threw "Unexpected change received".
     */
    @Test
    void twoMultiRangeEditsInARowUndoWithoutThrowing() throws Exception {
        runOnFx(() -> {
            CodeArea area = new CodeArea("x\ny");
            area.setUndoManager(CompletionUndoFactory.forDocument(area, () -> area, 300, UndoMerge.PAUSE));
            var first = area.createMultiChange(2);
            first.replaceText(0, 0, "é");
            first.replaceText(0, 1, "bc");
            first.commit();
            assertEquals("ébc\ny", area.getText());
            var second = area.createMultiChange(2);
            second.replaceText(1, 4, "\n");
            second.replaceText(5, 5, "x\ny");
            second.commit();
            assertEquals("é\nyx\ny", area.getText());

            var undo = area.getUndoManager();
            assertTrue(undo.undo());
            assertEquals("ébc\ny", area.getText(), "the second edit undone on its own");
            assertTrue(undo.undo());
            assertEquals("x\ny", area.getText());
            assertTrue(undo.redo());
            assertTrue(undo.redo());
            assertEquals("é\nyx\ny", area.getText());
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
