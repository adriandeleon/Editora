package com.editora.io;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The polling fallback reports what a native watcher would, and a refused native watcher falls back to it. */
class PollingWatchServiceTest {

    private static final WatchEvent.Kind<?>[] ALL = {
        StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_DELETE, StandardWatchEventKinds.ENTRY_MODIFY
    };

    /** The events of the next signalled key, as "KIND name" (waits up to 5 s). */
    private static List<String> next(WatchService ws, Path dir) throws InterruptedException {
        WatchKey key = ws.poll(5, TimeUnit.SECONDS);
        assertNotNull(key, "an event was reported");
        assertEquals(dir, key.watchable());
        List<String> out = new ArrayList<>();
        for (WatchEvent<?> e : key.pollEvents()) {
            out.add(e.kind().name() + " " + e.context());
        }
        assertTrue(key.reset());
        return out;
    }

    @Test
    void createModifyAndDeleteAreReported(@TempDir Path dir, @TempDir Path elsewhere) throws Exception {
        try (PollingWatchService ws = new PollingWatchService(30)) {
            WatchKey key = WatchServices.register(dir, ws, ALL);
            assertSame(key, ws.register(dir, ALL), "one key per folder");
            Path file = dir.resolve("a.txt");
            // Written whole elsewhere and moved in: a writeString creates the file before it writes, and a scan in
            // between reports the empty file's create and then its first byte as a modify, in the same round.
            Files.move(Files.writeString(elsewhere.resolve("a.txt"), "1"), file, StandardCopyOption.ATOMIC_MOVE);
            assertEquals(List.of("ENTRY_CREATE a.txt"), next(ws, dir));
            Files.writeString(file, "12345");
            assertEquals(List.of("ENTRY_MODIFY a.txt"), next(ws, dir));
            Files.delete(file);
            assertEquals(List.of("ENTRY_DELETE a.txt"), next(ws, dir));
            key.cancel();
            Files.writeString(dir.resolve("b.txt"), "x");
            assertNull(ws.poll(200, TimeUnit.MILLISECONDS), "a cancelled folder reports nothing");
        }
    }

    /**
     * A save renames a new file over the old one; same size, maybe the same millisecond — still a change. The file
     * key tells on Linux and macOS; Windows has none, but a replacing rename (ATOMIC_MOVE) leaves the new file's own
     * creation time. Windows "tunnels" the old creation time only onto a file renamed in after a delete.
     */
    @Test
    void aFileReplacedByARenameIsReported(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("open.txt"), "v1");
        try (PollingWatchService ws = new PollingWatchService(30)) {
            ws.register(dir, ALL);
            Path tmp = Files.writeString(dir.resolve("open.txt.tmp"), "v2");
            Files.setLastModifiedTime(tmp, Files.getLastModifiedTime(file)); // the same time, to the millisecond
            // A save's temporary file is newer than the file it replaces. Written microseconds apart here, the two can
            // fall in one tick of Windows' coarse clock and share a creation time, which no save does: say it outright
            // (ignored where creation time cannot be set; the file key tells there).
            Instant created = Files.readAttributes(file, BasicFileAttributes.class)
                    .creationTime()
                    .toInstant();
            Files.getFileAttributeView(tmp, BasicFileAttributeView.class)
                    .setTimes(null, null, FileTime.from(created.plusSeconds(1)));
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            List<String> events = new ArrayList<>();
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!events.contains("ENTRY_MODIFY open.txt") && System.nanoTime() < end) {
                events.addAll(next(ws, dir)); // the temporary file may show up in a round of its own
            }
            assertTrue(events.contains("ENTRY_MODIFY open.txt"), String.valueOf(events));
        }
    }

    @Test
    void onlyTheRegisteredKindsAreReported(@TempDir Path dir) throws Exception {
        try (PollingWatchService ws = new PollingWatchService(30)) {
            ws.register(dir, StandardWatchEventKinds.ENTRY_DELETE);
            Path file = dir.resolve("a.txt");
            Files.writeString(file, "1");
            assertNull(ws.poll(200, TimeUnit.MILLISECONDS), "a create was not asked for");
            Files.delete(file);
            assertEquals(List.of("ENTRY_DELETE a.txt"), next(ws, dir));
        }
    }

    @Test
    void closingUnblocksATake(@TempDir Path dir) throws Exception {
        PollingWatchService ws = new PollingWatchService(30);
        ws.register(dir, ALL);
        ws.close();
        assertThrows(ClosedWatchServiceException.class, ws::take);
        assertThrows(ClosedWatchServiceException.class, () -> ws.register(dir, ALL));
    }

    /** "User limit of inotify instances reached": the folder is still watched, by polling, and the reason kept. */
    @Test
    void aRefusedNativeWatcherFallsBackToPolling() throws Exception {
        String limit = "User limit of inotify instances reached or too many open files";
        WatchServices.Opener previous = WatchServices.setOpenerForTest(() -> {
            throw new IOException(limit);
        });
        try (WatchService ws = WatchServices.open()) {
            assertInstanceOf(PollingWatchService.class, ws);
            assertTrue(WatchServices.isPolling(ws));
            assertEquals(limit, WatchServices.fallbackReason());
            assertEquals(limit, WatchServices.probe());
        } finally {
            WatchServices.setOpenerForTest(previous);
        }
        assertNull(WatchServices.fallbackReason());
    }
}
