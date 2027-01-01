package com.editora.recovery;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import com.editora.editops.UndoSteps;
import com.editora.editops.UndoSteps.Change;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SavedUndoStoreTest {

    @TempDir
    Path config;

    private final Path file = Path.of("/work/notes.txt").toAbsolutePath();

    /** "" → "ab" → "aXb" (undone side), then "aXb" → "b" still to redo. */
    private static final UndoSteps STEPS = new UndoSteps(
            List.of(
                    List.of(new Change(0, "", "ab")),
                    List.of(new Change(1, "", "X")),
                    List.of(new Change(0, "aX", ""))),
            2);

    private SavedUndoStore store() {
        return new SavedUndoStore(config);
    }

    @Test
    void stepsComeBackForExactlyTheSavedText() throws Exception {
        store().write(file, STEPS, "aXb", "aXb");
        assertEquals(STEPS, store().read(file, "aXb", null));
        assertNull(store().read(file, "aYb", null), "another program changed the file");
        assertNull(store().read(Path.of("/work/other.txt").toAbsolutePath(), "aXb", null));
        if (Files.getFileStore(config).supportsFileAttributeView("posix")) {
            assertEquals(
                    "rwx------",
                    PosixFilePermissions.toString(
                            Files.getPosixFilePermissions(config.resolve(SavedUndoStore.DIR_NAME))));
        }
    }

    @Test
    void anUnpairedSurrogateSurvives() {
        UndoSteps odd = new UndoSteps(List.of(List.of(new Change(0, "\ud83d", "é漢"))), 1);
        store().write(file, odd, "é漢", "é漢");
        assertEquals(odd, store().read(file, "é漢", null));
    }

    @Test
    void whatSavingChangedIsTheNewestStep() {
        store().write(file, STEPS, "aXb", "aXb\n");
        UndoSteps kept = store().read(file, "aXb\n", null);
        assertEquals(3, kept.undoCount());
        assertEquals(3, kept.steps().size(), "nothing is left to redo");
        assertEquals(List.of(new Change(3, "", "\n")), kept.steps().get(2));
        assertEquals(
                List.of(new Change(1, "  ", "")),
                STEPS.saved("a  \nb", "a\nb").steps().get(2));
    }

    @Test
    void theStepsNearestTheTextAreKeptWithinTheLimit() {
        assertEquals(STEPS, STEPS.within(5));
        UndoSteps less = STEPS.within(3);
        assertEquals(2, less.undoCount());
        assertEquals(2, less.steps().size(), "the redo step no longer fits");
        UndoSteps one = STEPS.within(1);
        assertEquals(List.of(List.of(new Change(1, "", "X"))), one.steps());
    }

    @Test
    void aDamagedRecordOrStepsOutsideTheTextGiveNoUndo() throws Exception {
        store().write(file, STEPS, "aXb", "aXb");
        Path record = store().record(file);
        byte[] bytes = Files.readAllBytes(record);
        byte[] bad = bytes.clone();
        bad[bytes.length - 6] ^= 0x55; // gzip's checksum
        Files.write(record, bad);
        assertNull(store().read(file, "aXb", null));
        Files.write(record, java.util.Arrays.copyOf(bytes, bytes.length / 2));
        assertNull(store().read(file, "aXb", null));
        assertFalse(new UndoSteps(List.of(List.of(new Change(9, "", "x"))), 1).fits(3));
        assertFalse(new UndoSteps(List.of(List.of(new Change(2, "abc", ""))), 0).fits(3));
        assertTrue(STEPS.fits(3));
    }

    @Test
    void savingWithoutStepsRemovesTheRecordAndClearRemovesAll() {
        SavedUndoStore store = store();
        store.write(file, STEPS, "aXb", "aXb");
        store.write(file, new UndoSteps(List.of(), 0), "aXb", "aXb");
        assertFalse(Files.exists(store.record(file)));
        store.write(file, STEPS, "aXb", "aXb");
        store.clear();
        assertFalse(Files.exists(config.resolve(SavedUndoStore.DIR_NAME)));
        store.write(file, STEPS, "aXb", "aXb");
        store.clear();
        assertFalse(Files.exists(store.record(file)), "also what was written after a clear");
    }

    @Test
    void oldRecordsArePruned() throws Exception {
        SavedUndoStore store = store();
        Path old = Path.of("/work/old.txt").toAbsolutePath();
        store.write(old, STEPS, "aXb", "aXb");
        store.write(file, STEPS, "aXb", "aXb");
        assertNotEquals(store.record(old), store.record(file));
        long now = System.currentTimeMillis();
        Files.setLastModifiedTime(store.record(old), FileTime.fromMillis(now - SavedUndoStore.MAX_AGE_MILLIS - 60_000));
        store().read(file, "aXb", null); // the first use of a run prunes
        assertFalse(Files.exists(store.record(old)));
        assertTrue(Files.exists(store.record(file)));
    }
}
