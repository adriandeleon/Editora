package com.editora.session;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import com.editora.agent.AcpJson;
import com.editora.agent.TranscriptImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A session's pictures beside its log (ADE vs Claude Code Desktop gap G5, docs/ade-transcript.md "Images"): kept once
 * each by content hash, the user's alone, within a cap that drops the oldest; named in the log's lines and read back
 * from there; deleted with the session.
 */
class TranscriptImageStoreTest {

    @TempDir
    Path dir;

    private static byte[] bytes(int n, int seed) {
        byte[] b = new byte[n];
        b[0] = (byte) 0x89;
        b[1] = 'P';
        b[2] = 'N';
        b[3] = 'G';
        for (int i = 4; i < n; i++) {
            b[i] = (byte) (i * 31 + seed);
        }
        return b;
    }

    private static boolean posix(Path p) {
        return p.getFileSystem().supportedFileAttributeViews().contains("posix");
    }

    @Test
    void aPictureIsKeptOnceByItsHashForTheUserAloneAndLetGoFromMemory() throws Exception {
        Path folder = TranscriptImageStore.folderOf(dir.resolve("sessions/abc.jsonl"));
        assertEquals(dir.resolve("sessions/abc.images"), folder);
        byte[] png = bytes(2000, 1);
        TranscriptImage image = TranscriptImage.ofBytes("", "image/png", png);
        TranscriptImageStore.store(folder, image);
        Path kept = folder.resolve(image.fileName());
        assertArrayEquals(png, Files.readAllBytes(kept));
        assertEquals(kept, image.file());
        assertFalse(image.inMemory());
        if (posix(folder)) {
            assertEquals("rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(folder)));
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(kept)));
        }
        TranscriptImage again = TranscriptImage.ofBytes("", "image/png", png.clone());
        TranscriptImageStore.store(folder, again);
        assertEquals(kept, again.file());
        try (var files = Files.list(folder)) {
            assertEquals(1, files.count(), "the same picture twice is one file");
        }
        TranscriptImageStore.store(folder, again); // kept here already: nothing
        assertEquals(png.length, TranscriptImageStore.size(folder));
    }

    @Test
    void aPictureThatCannotBeWrittenIsNotKeptAndHalfWrittenFilesAreNotCounted() throws Exception {
        Path folder = dir.resolve("sessions/abc.images");
        Files.createDirectories(folder.getParent());
        Files.writeString(folder, "a file where the folder would be");
        TranscriptImage image = TranscriptImage.ofBytes("", "image/png", bytes(500, 3));
        TranscriptImageStore.store(folder, image);
        assertFalse(image.kept(), "it could not be written: shown as not kept, not lost silently");
        assertNull(image.file());

        Path missing = dir.resolve("sessions/none.images");
        assertEquals(0, TranscriptImageStore.size(missing), "no folder yet: nothing kept");
        TranscriptImageStore.deleteFolder(missing); // nothing to delete: no error

        Path other = dir.resolve("sessions/def.images");
        TranscriptImage kept = TranscriptImage.ofBytes("", "image/png", bytes(700, 4));
        TranscriptImageStore.store(other, kept);
        Files.write(other.resolve("cafe.png.tmp"), new byte[5000]); // a write cut short by a crash
        assertEquals(700, TranscriptImageStore.size(other), "a half-written file is not one of the pictures");
    }

    @Test
    void pastTheCapTheOldestPicturesGoAndShowAsNotKept() throws Exception {
        Path folder = dir.resolve("s.images");
        TranscriptImage a = TranscriptImage.ofBytes("a", "image/png", bytes(400, 1));
        TranscriptImage b = TranscriptImage.ofBytes("b", "image/png", bytes(400, 2));
        TranscriptImageStore.store(folder, a, 1000);
        TranscriptImageStore.store(folder, b, 1000);
        Files.setLastModifiedTime(a.file(), FileTime.fromMillis(1_000));
        Files.setLastModifiedTime(b.file(), FileTime.fromMillis(2_000));
        TranscriptImage c = TranscriptImage.ofBytes("c", "image/png", bytes(400, 3));
        TranscriptImageStore.store(folder, c, 1000);
        assertNull(a.read(), "the oldest went to make room");
        assertFalse(a.kept());
        assertTrue(b.kept());
        assertTrue(c.kept());
        assertTrue(TranscriptImageStore.size(folder) <= 1000);

        TranscriptImage huge = TranscriptImage.ofBytes("huge", "image/png", bytes(1500, 4));
        TranscriptImageStore.store(folder, huge, 1000);
        assertFalse(huge.kept(), "larger than the cap alone: not kept, and nothing else dropped for it");
        assertTrue(b.kept() && b.read() != null);
    }

    @Test
    void aLogLineNamesItsPicturesAndAReaderFindsThemOrSaysTheyWereNotKept() throws Exception {
        Path log = dir.resolve("sessions/s1.jsonl");
        Path folder = TranscriptImageStore.folderOf(log);
        byte[] shot = bytes(800, 5);
        TranscriptImage image = TranscriptImage.ofBytes("", "image/png", shot);
        TranscriptImage gone = TranscriptImage.notKept("big.png", "image/png");
        AcpJson.ToolCall call = new AcpJson.ToolCall(
                "t1", "Screenshot", "other", "completed", List.of(), "", null, List.of(), null, List.of(image, gone));
        Path attached = dir.resolve("mock.png");
        Files.write(attached, bytes(300, 6));
        TranscriptImage picture = TranscriptImage.ofFile(attached, "mock.png", "image/png");
        TranscriptEvent.UserPrompt prompt =
                new TranscriptEvent.UserPrompt("look", null, false).withImages(List.of(picture));
        for (TranscriptImage i : List.of(image, gone, picture)) {
            TranscriptImageStore.store(folder, i);
        }
        String promptLine = TranscriptLog.line(prompt, s -> s);
        String toolLine = TranscriptLog.line(new TranscriptEvent.ToolCall(call), s -> s);
        assertFalse(toolLine.contains("\"data\""), "never the bytes");
        assertTrue(toolLine.contains(image.fileName()));
        TranscriptLog.append(log, List.of(promptLine, toolLine));
        Files.delete(attached); // the user's own file gone: the log's copy still shows

        List<Object> read = TranscriptLog.read(log);
        TranscriptEvent.UserPrompt p = assertInstanceOf(TranscriptEvent.UserPrompt.class, read.get(0));
        assertEquals("mock.png", p.images().getFirst().name());
        assertArrayEquals(bytes(300, 6), p.images().getFirst().read());
        TranscriptEvent.ToolCall t = assertInstanceOf(TranscriptEvent.ToolCall.class, read.get(1));
        assertEquals(2, t.call().images().size());
        assertArrayEquals(shot, t.call().images().getFirst().read());
        assertFalse(t.call().images().get(1).kept());
        assertEquals("big.png", t.call().images().get(1).name());

        // A name that is not a content hash's is never resolved: a line cannot point outside the folder.
        Object evil = TranscriptLog.parse(
                "{\"v\":1,\"type\":\"prompt\",\"text\":\"x\",\"images\":[{\"type\":\"image/png\","
                        + "\"file\":\"../../secret.png\"}]}",
                folder);
        assertFalse(assertInstanceOf(TranscriptEvent.UserPrompt.class, evil)
                .images()
                .getFirst()
                .kept());
        assertFalse(
                assertInstanceOf(TranscriptEvent.UserPrompt.class, TranscriptLog.parse(promptLine))
                        .images()
                        .getFirst()
                        .kept(),
                "no folder given: not kept");
    }

    @Test
    void deletingTheSessionDeletesItsPictures() throws Exception {
        SessionCatalog catalog = SessionCatalog.open(dir);
        SessionRecord r = SessionRecord.create("claude", dir.toString(), "chat", 1);
        catalog.add(r);
        Path folder = catalog.imagesFolder(r.id());
        assertEquals(TranscriptImageStore.folderOf(catalog.transcriptFile(r.id())), folder);
        TranscriptImageStore.store(folder, TranscriptImage.ofBytes("", "image/png", bytes(100, 7)));
        TranscriptLog.append(catalog.transcriptFile(r.id()), List.of("{}"));
        assertTrue(Files.isDirectory(folder));
        assertTrue(catalog.delete(r.id()));
        assertFalse(Files.exists(folder));
        assertFalse(Files.exists(catalog.transcriptFile(r.id())));
    }

    @Test
    void aToolCallsMergeKeepsItsPicturesUntilAnUpdateGivesOthers() {
        TranscriptImage one = TranscriptImage.notKept("one", "image/png");
        AcpJson.ToolCall first = new AcpJson.ToolCall(
                "t", "Shot", null, "in_progress", List.of(), "", null, List.of(), null, List.of(one));
        AcpJson.ToolCall later = new AcpJson.ToolCall("t", null, null, "completed", List.of(), "done", null);
        AcpJson.ToolCall merged = TranscriptEvent.ToolCall.merged(first, later);
        assertEquals(List.of(one), merged.images());
        assertEquals(
                TranscriptEvent.ToolCall.chars(later) + TranscriptEvent.IMAGE_CHARS,
                TranscriptEvent.ToolCall.chars(merged) - "Shot".length());

        TranscriptModel model = new TranscriptModel();
        assertNull(model.lastImage());
        model.add(new TranscriptEvent.ToolCall(first));
        model.add(new TranscriptEvent.ToolCall(later));
        TranscriptModel.Picture p = model.lastImage();
        assertEquals(one, p.image());
        assertEquals("Shot", p.toolTitle());
        TranscriptImage two = TranscriptImage.notKept("two.png", "image/png");
        model.add(new TranscriptEvent.UserPrompt("see", null, false).withImages(List.of(two)));
        assertEquals(two, model.lastImage().image());
        assertNull(model.lastImage().toolTitle());
        model.clear();
        assertNull(model.lastImage());
    }
}
