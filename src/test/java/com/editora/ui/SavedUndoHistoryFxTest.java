package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.stream.Stream;

import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import com.editora.recovery.SavedUndoStore;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Undo and redo of a saved file after its tab was closed and the file opened again. */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SavedUndoHistoryFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private CommandRegistry registry;
    private Path kept;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        registry = FxTestSupport.field(fx.controller, "registry");
        kept = fx.configDir.resolve(SavedUndoStore.DIR_NAME);
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    @BeforeEach
    void turnOn() throws Exception {
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setSavedUndoHistory(true));
    }

    private EditorBuffer open(Path file) throws Exception {
        String content = Files.readString(file);
        EditorBuffer buffer = FxTestSupport.callOnFx(() -> {
            SaveDecisionsFxTest.workflows(fx).openPath(file);
            return (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {});
        });
        Await.until(() -> onFx(() -> !buffer.isLoading() && content.equals(buffer.getContent())), "the file is read");
        return buffer;
    }

    private void run(String command) throws Exception {
        FxTestSupport.runOnFx(() -> registry.run(command));
    }

    private void saveAndClose(EditorBuffer buffer) throws Exception {
        run("file.save");
        Await.until(() -> onFx(() -> !buffer.isDirty()), "the file is saved");
        FxTestSupport.drainFx();
        fx.shared.awaitWrites();
        run("buffer.close");
        Await.until(() -> onFx(buffer::isDisposed), "the tab is closed");
    }

    /** Types two steps into a new file and saves it. */
    private Path edited(String name) throws Exception {
        Path file = Files.writeString(dir.resolve(name), "one\n");
        EditorBuffer buffer = open(file);
        FxTestSupport.runOnFx(() -> {
            buffer.getArea().insertText(4, "two\n");
            buffer.getArea().getUndoManager().preventMerge();
            buffer.getArea().deleteText(0, 4);
        });
        saveAndClose(buffer);
        assertEquals("two\n", Files.readString(file));
        return file;
    }

    private String text(EditorBuffer buffer) throws Exception {
        return FxTestSupport.callOnFx(buffer::getContent);
    }

    @Test
    void undoAndRedoGoOnAfterReopening() throws Exception {
        EditorBuffer buffer = open(edited("a.txt"));
        assertFalse(FxTestSupport.callOnFx(buffer::isDirty));
        run("edit.undo");
        assertEquals("one\ntwo\n", text(buffer));
        Await.until(() -> onFx(buffer::isDirty), "what was saved is no longer what is shown");
        run("edit.undo");
        assertEquals("one\n", text(buffer));
        run("edit.undo");
        assertEquals("one\n", text(buffer), "the history ends where the file was first opened");
        run("edit.redo");
        run("edit.redo");
        assertEquals("two\n", text(buffer));
        Await.until(() -> onFx(() -> !buffer.isDirty()), "back at the saved text");

        // Saved in the middle of its history: what was undone is redone after the next opening.
        run("edit.undo");
        saveAndClose(buffer);
        EditorBuffer again = open(buffer.getPath());
        assertEquals("one\ntwo\n", text(again));
        run("edit.redo");
        assertEquals("two\n", text(again));
        FxTestSupport.runOnFx(() -> again.getArea().appendText("x"));
        run("edit.undo");
        assertEquals("two\n", text(again), "a new edit is a step of its own");
    }

    @Test
    void aFileChangedOutsideOpensWithoutUndo() throws Exception {
        Path file = edited("b.txt");
        Files.writeString(file, "six\n"); // as long as what was saved
        EditorBuffer buffer = open(file);
        run("edit.undo");
        assertEquals("six\n", text(buffer));
        assertFalse(FxTestSupport.callOnFx(() -> buffer.getArea().isRedoAvailable()));
    }

    @Test
    void turningItOffDeletesWhatWasKeptAndKeepsNothing() throws Exception {
        edited("c.txt");
        assertTrue(Files.isDirectory(kept));
        run("view.toggleSavedUndoHistory");
        fx.shared.awaitWrites();
        assertFalse(Files.exists(kept));
        EditorBuffer buffer = open(edited("d.txt"));
        assertFalse(Files.exists(kept), "off: nothing is written");
        run("edit.undo");
        assertEquals("two\n", text(buffer));
    }

    @Test
    void aNarrowedFileKeepsNone() throws Exception {
        Path file = edited("e.txt");
        long before = count();
        EditorBuffer buffer = open(file);
        FxTestSupport.runOnFx(() -> {
            buffer.getArea().insertText(0, "zero\n");
            buffer.narrowTo(0, 4);
            buffer.getArea().insertText(0, "!");
        });
        saveAndClose(buffer);
        assertEquals(before - 1, count(), "the steps of a part are not the file's");
    }

    private long count() throws Exception {
        try (Stream<Path> files = Files.list(kept)) {
            return files.count();
        }
    }

    private static <T> T onFx(Callable<T> probe) {
        try {
            return FxTestSupport.callOnFx(probe);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
