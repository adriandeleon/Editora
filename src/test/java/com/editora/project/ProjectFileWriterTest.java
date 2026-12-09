package com.editora.project;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.editora.config.PathKeys;
import com.editora.editor.EditorBuffer;
import com.editora.io.AtomicFileWrite;
import com.editora.io.DocumentWriteSequencer;
import com.editora.recovery.RecoveryRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADE M2 step 4: the writer an agent's whole-file write goes through when no buffer takes it, in a window's chat and
 * in a folder with no window alike.
 */
class ProjectFileWriterTest {

    @TempDir
    Path dir;

    /** Plays the FX thread. */
    private final ExecutorService fx = Executors.newSingleThreadExecutor();

    private final ServedText served = new ServedText();
    private final DocumentWriteSequencer sequencer = new DocumentWriteSequencer();
    private final List<String> kept = new ArrayList<>();
    private final List<Path> reloaded = new ArrayList<>();
    private ProjectFileWriter.Held held = ProjectFileWriter.Held.NONE;
    private boolean historyFails;

    /** Keeps what the history was given, and checks the file was not changed yet. */
    private final ProjectFileWriter.History history = (file, previous) -> {
        if (historyFails) {
            throw new IOException("Refused: could not keep a Local History copy of " + file);
        }
        assertEquals(
                previous,
                Files.readString(file).replace("\uFEFF", "").replace("\r\n", "\n"),
                "kept before the bytes change");
        kept.add(previous);
    };

    private final ProjectFileWriter writer = new ProjectFileWriter(
            served,
            history,
            sequencer::begin,
            AtomicFileWrite.systemFileOperations(),
            new ProjectFileWriter.Buffers() {
                @Override
                public ProjectFileWriter.Held held(Path file) {
                    return held;
                }

                @Override
                public void reloadClean(Path file) {
                    reloaded.add(file);
                }
            },
            fx);

    @AfterEach
    void stopFx() throws Exception {
        fx.shutdown();
        assertTrue(fx.awaitTermination(10, TimeUnit.SECONDS));
    }

    private String read(Path file) throws IOException {
        String text = Files.readString(file);
        served.served(PathKeys.key(file), text);
        return text;
    }

    private ProjectFileWriter.Written write(Path file, String body, ProjectFileWriter.OpenBuffers open)
            throws IOException {
        return writer.write(file, PathKeys.key(file), body, null, open);
    }

    @Test
    void aWriteAfterARead() throws Exception {
        Path file = Files.writeString(dir.resolve("a.txt"), "one\n");
        read(file);
        ProjectFileWriter.Written w = write(file, "two\n", ProjectFileWriter.OpenBuffers.RELOAD_CLEAN);
        assertEquals("two\n", Files.readString(file));
        assertEquals(List.of("one\n"), kept, "a Local History copy of what it replaced");
        assertFalse(w.created());
        assertTrue(served.knows(PathKeys.key(file), "two\n"), "its own write is text it knows");
    }

    @Test
    void aStaleReadIsRefused() throws Exception {
        Path file = Files.writeString(dir.resolve("a.txt"), "one\n");
        read(file);
        Files.writeString(file, "changed by someone else\n");
        IOException e =
                assertThrows(IOException.class, () -> write(file, "two\n", ProjectFileWriter.OpenBuffers.RELOAD_CLEAN));
        assertTrue(e.getMessage().contains("fs/read_text_file"), e.getMessage());
        assertEquals("changed by someone else\n", Files.readString(file));
        assertTrue(kept.isEmpty());
    }

    @Test
    void aNewFileIsAllowedAndItsFoldersMade() throws Exception {
        Path file = dir.resolve("new/dir/b.txt");
        ProjectFileWriter.Written w = write(file, "hello\n", ProjectFileWriter.OpenBuffers.RELOAD_CLEAN);
        assertTrue(w.created());
        assertEquals("hello\n", Files.readString(file));
        assertTrue(kept.isEmpty(), "nothing to keep for a new file");
    }

    @Test
    void noHistoryCopyNoWrite() throws Exception {
        Path file = Files.writeString(dir.resolve("a.txt"), "one\n");
        read(file);
        historyFails = true;
        IOException e =
                assertThrows(IOException.class, () -> write(file, "two\n", ProjectFileWriter.OpenBuffers.RELOAD_CLEAN));
        assertTrue(e.getMessage().contains("Local History"), e.getMessage());
        assertEquals("one\n", Files.readString(file), "the old bytes are untouched");
    }

    @Test
    void theFilesCharsetByteOrderMarkAndLineEndingsAreKept() throws Exception {
        Path file = dir.resolve("w.txt");
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] body = "café\r\nline\r\n".getBytes(StandardCharsets.UTF_8);
        byte[] bytes = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, bytes, 0, bom.length);
        System.arraycopy(body, 0, bytes, bom.length, body.length);
        Files.write(file, bytes);
        served.served(PathKeys.key(file), "café\r\nline\r\n");
        write(file, "café\nchanged\n", ProjectFileWriter.OpenBuffers.RELOAD_CLEAN);
        byte[] after = Files.readAllBytes(file);
        byte[] expectedBody = "café\r\nchanged\r\n".getBytes(StandardCharsets.UTF_8);
        byte[] expected = new byte[bom.length + expectedBody.length];
        System.arraycopy(bom, 0, expected, 0, bom.length);
        System.arraycopy(expectedBody, 0, expected, bom.length, expectedBody.length);
        assertArrayEquals(expected, after, "UTF-8 with its BOM and CRLF, as the file was");
    }

    @Test
    void aFileOpenAndDirtyInAWindowIsRefused() throws Exception {
        Path file = Files.writeString(dir.resolve("a.txt"), "one\n");
        read(file);
        held = ProjectFileWriter.Held.DIRTY;
        IOException e =
                assertThrows(IOException.class, () -> write(file, "two\n", ProjectFileWriter.OpenBuffers.RELOAD_CLEAN));
        assertTrue(e.getMessage().contains("unsaved"), e.getMessage());
        assertEquals("one\n", Files.readString(file));
        assertTrue(reloaded.isEmpty());
    }

    @Test
    void aFileOpenAndCleanInAWindowIsWrittenThenReloaded() throws Exception {
        Path file = Files.writeString(dir.resolve("a.txt"), "one\n");
        read(file);
        held = ProjectFileWriter.Held.CLEAN;
        write(file, "two\n", ProjectFileWriter.OpenBuffers.RELOAD_CLEAN);
        assertEquals("two\n", Files.readString(file));
        fx.submit(() -> {}).get(10, TimeUnit.SECONDS); // the reload is posted to the FX thread
        assertEquals(List.of(file), reloaded, "the clean tab shows what is now on disk");
    }

    @Test
    void aWindowChatRefusesABufferOpenedMeanwhile() throws Exception {
        Path file = Files.writeString(dir.resolve("a.txt"), "one\n");
        read(file);
        held = ProjectFileWriter.Held.CLEAN;
        IOException e =
                assertThrows(IOException.class, () -> write(file, "two\n", ProjectFileWriter.OpenBuffers.REFUSE));
        assertTrue(e.getMessage().contains("opened in the editor"), e.getMessage());
        assertEquals("one\n", Files.readString(file));
    }

    @Test
    void historyThroughTheRecorderRefusesWhenItCannotKeepACopy() {
        Path file = dir.resolve("a.txt");
        HistoryRecorder never = new HistoryRecorder(
                null,
                new HistoryRecorder.Index() {
                    @Override
                    public boolean enabled() {
                        return true;
                    }

                    @Override
                    public java.util.Map<String, List<com.editora.config.HistoryRevision>> bucket() {
                        throw new IllegalStateException("the index is unreadable");
                    }

                    @Override
                    public com.editora.history.HistoryRetention.RetentionPolicy policy() {
                        return new com.editora.history.HistoryRetention.RetentionPolicy(10, 0, 0);
                    }

                    @Override
                    public void save(java.util.function.Consumer<Boolean> completion) {
                        completion.accept(true);
                    }
                },
                fx);
        ProjectFileWriter.History h = ProjectFileWriter.history(never, 2_000);
        IOException e = assertThrows(IOException.class, () -> h.keep(file, "one\n"));
        assertTrue(e.getMessage().contains("Local History"), e.getMessage());
    }

    @Test
    void recoveredTextOverAWindowlessWriteIsAConflict() throws Exception {
        Path file = Files.writeString(dir.resolve("r.txt"), "base\n");
        long mtime = Files.getLastModifiedTime(file).toMillis();
        // A window's unsaved text, kept for crash recovery against the file as it was loaded.
        RecoveryRecord record = new RecoveryRecord(
                "buffer-1",
                file.toString(),
                "r.txt",
                null,
                "UTF-8",
                false,
                "LF",
                mtime,
                Files.size(file),
                sha256(Files.readAllBytes(file)),
                mtime,
                0,
                "",
                "unsaved edit\n");
        read(file);
        write(file, "agen\n", ProjectFileWriter.OpenBuffers.RELOAD_CLEAN); // same size as "base\n"
        Files.setLastModifiedTime(file, FileTime.fromMillis(mtime)); // and the same mtime: only the bytes differ
        // A restore sets the buffer's disk snapshot from the record, so the save-time check compares against it.
        EditorBuffer.DiskSnapshot restored =
                new EditorBuffer.DiskSnapshot(record.baseModifiedMillis(), record.baseSize(), record.baseFingerprint());
        byte[] now = Files.readAllBytes(file);
        assertTrue(
                restored.differsFrom(Files.getLastModifiedTime(file).toMillis(), now.length, sha256(now)),
                "the restored buffer sees the windowless write as a change on disk");
    }

    private static String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
