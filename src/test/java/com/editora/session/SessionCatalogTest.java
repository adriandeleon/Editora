package com.editora.session;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import com.editora.io.DelegatingFileOperations;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The session catalog on disk: what is written comes back, and a failed write keeps the previous index. */
class SessionCatalogTest {

    @TempDir
    Path config;

    private static SessionRecord full(String id) {
        return new SessionRecord(
                id,
                "claude",
                "acp-" + id,
                "/home/u/project",
                "/home/u/project/.worktrees/" + id,
                "feat/" + id,
                "master",
                "Fix the parser",
                SessionRecord.Status.DONE, // a status a reload keeps (WORKING and NEEDS_YOU come back IDLE)
                "opus",
                "plan",
                true,
                false,
                true,
                1_000L,
                2_000L,
                "Fixed it; tests pass.",
                42,
                "github",
                java.util.Map.of("src/A.java", "f00d", "B.md", "beef"),
                "refs/editora/snapshots/" + id,
                true,
                "squash",
                "0123456789abcdef0123456789abcdef01234567",
                null,
                SessionRecord.StartedBy.USER,
                0L);
    }

    /**
     * ADE review 2026-12 round 2, L5: {@code list()} took the lock a write holds through its fsync, so the ADE's FX
     * thread could wait on the disk. It gives the list as it now is, write or not.
     */
    @Test
    void listNeverWaitsForAWriteUnderWay() throws Exception {
        java.util.concurrent.CountDownLatch writing = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        DelegatingFileOperations slowDisk = new DelegatingFileOperations() {
            private void slow() {
                writing.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }

            @Override
            public void write(Path path, byte[] content) throws IOException {
                slow();
                super.write(path, content);
            }

            @Override
            public void writeNew(Path path, byte[] content) throws IOException {
                slow();
                super.writeNew(path, content);
            }
        };
        SessionCatalog catalog = new SessionCatalog(config, slowDisk, e -> {});
        Thread writer = new Thread(() -> catalog.add(full("a")), "slow-catalog-write");
        writer.start();
        try {
            assertTrue(writing.await(10, java.util.concurrent.TimeUnit.SECONDS), "the write reached the disk");
            List<SessionRecord> listed = java.util.concurrent.CompletableFuture.supplyAsync(catalog::list)
                    .get(2, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(List.of("a"), listed.stream().map(SessionRecord::id).toList(), "the change shows at once");
        } finally {
            release.countDown();
            writer.join(10_000);
        }
        assertEquals(1, new SessionCatalog(config).list().size(), "and it is on disk once the write ends");
    }

    @Test
    void everyFieldSurvivesAReload() {
        SessionCatalog catalog = new SessionCatalog(config);
        SessionRecord record = full("a1");
        SessionRecord bare = SessionRecord.create("editora", "/p", "", 5_000L);
        catalog.add(record);
        catalog.add(bare);

        SessionCatalog reread = new SessionCatalog(config);

        assertEquals(List.of(bare, record), reread.list(), "same records, most recently updated first");
        assertTrue(Files.isRegularFile(config.resolve("sessions/index.json")));
    }

    @Test
    void aChatStoredAsWorkingComesBackIdle() {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(full("w").withStatus(SessionRecord.Status.WORKING));

        assertEquals(
                SessionRecord.Status.IDLE,
                new SessionCatalog(config).find("w").orElseThrow().status(),
                "no agent runs before the catalog is read");
    }

    /** ADE review round 2, S2: after a crash, a chat kept its "!" for a request that died with its agent. */
    @Test
    void aChatStoredAsNeedingYouComesBackIdle() {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(full("n").withStatus(SessionRecord.Status.NEEDS_YOU));
        catalog.add(full("d").withStatus(SessionRecord.Status.DONE));

        SessionCatalog reread = new SessionCatalog(config);
        assertEquals(SessionRecord.Status.IDLE, reread.find("n").orElseThrow().status(), "its request died");
        assertEquals(SessionRecord.Status.DONE, reread.find("d").orElseThrow().status(), "a finished chat stays done");
    }

    @Test
    void renameArchiveUpdateAndDeleteAreWrittenAndObserved() throws IOException {
        SessionCatalog catalog = new SessionCatalog(config);
        List<List<SessionRecord>> seen = new ArrayList<>();
        Runnable stop = catalog.observe(seen::add);
        catalog.add(full("x"));

        assertTrue(catalog.rename("x", "  New title  "));
        assertFalse(catalog.rename("x", "   "), "a blank title is ignored");
        assertFalse(catalog.rename("x", "New title"), "no change, no write");
        assertTrue(catalog.archive("x", true));
        assertFalse(catalog.archive("missing", true));
        catalog.update("x", r -> r.withStatus(SessionRecord.Status.DONE).withUpdatedAt(9_000L));

        SessionRecord reread = new SessionCatalog(config).find("x").orElseThrow();
        assertEquals("New title", reread.title());
        assertTrue(reread.archived());
        assertEquals(SessionRecord.Status.DONE, reread.status());
        assertEquals(9_000L, reread.updatedAt());
        assertEquals(4, seen.size(), "add, rename, archive, update");
        assertEquals(List.of(reread), seen.getLast());

        Path transcript = Files.writeString(catalog.transcriptFile("x"), "{}\n");
        assertTrue(catalog.delete("x"));
        assertFalse(catalog.delete("x"));
        assertFalse(Files.exists(transcript), "the chat's transcript goes with it");
        assertTrue(new SessionCatalog(config).list().isEmpty());

        stop.run();
        catalog.add(full("y"));
        assertEquals(5, seen.size(), "a stopped listener is not called");
    }

    @Test
    void idsAreUniqueAndFixed() {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(full("x"));

        assertThrows(IllegalArgumentException.class, () -> catalog.add(full("x")));
        assertThrows(IllegalArgumentException.class, () -> catalog.update("x", r -> full("other")));
        assertThrows(IllegalArgumentException.class, () -> catalog.transcriptFile("../escape"));
        assertThrows(IllegalArgumentException.class, () -> full("index.json"));
        assertEquals(config.resolve("sessions/x.jsonl"), catalog.transcriptFile("x"));
    }

    @Test
    void aFailedWriteLeavesThePreviousIndexIntact() throws IOException {
        new SessionCatalog(config).add(full("kept"));
        Path index = config.resolve("sessions/index.json");
        byte[] before = Files.readAllBytes(index);
        List<IOException> failures = new ArrayList<>();
        DelegatingFileOperations shortWrite = new DelegatingFileOperations() {
            @Override
            public void write(Path path, byte[] content) throws IOException {
                Files.write(path, Arrays.copyOf(content, 3));
                throw new IOException("disk full");
            }
        };
        SessionCatalog catalog = new SessionCatalog(config, shortWrite, failures::add);

        catalog.add(full("lost"));
        catalog.rename("kept", "Changed");
        Path transcript = Files.writeString(catalog.transcriptFile("kept"), "{}\n");
        catalog.delete("kept");

        assertEquals(3, failures.size());
        assertTrue(Arrays.equals(before, Files.readAllBytes(index)), "the old index is untouched");
        assertTrue(Files.exists(transcript), "a chat the index still lists keeps its transcript");
        assertEquals(List.of(full("kept")), new SessionCatalog(config).list());
        try (Stream<Path> left = Files.list(config.resolve("sessions"))) {
            assertEquals(
                    List.of("index.json", "kept.jsonl"),
                    left.map(p -> p.getFileName().toString()).sorted().toList(),
                    "no staging files left behind");
        }
    }

    /** ADE full review 2026-12-10, L8: a failed write reached only the log; a watcher hears it too, until unwatched. */
    @Test
    void aWatcherHearsEachFailedWriteUntilItStops() {
        List<IOException> logged = new ArrayList<>();
        DelegatingFileOperations full = new DelegatingFileOperations() {
            @Override
            public void write(Path path, byte[] content) throws IOException {
                throw new IOException("disk full");
            }
        };
        SessionCatalog catalog = new SessionCatalog(config, full, logged::add);
        List<String> heard = new ArrayList<>();
        Runnable stop = catalog.watchSaveFailures(e -> heard.add(e.getMessage()));

        catalog.add(full("a"));
        assertEquals(List.of("disk full"), heard);
        stop.run();
        catalog.add(full("b"));
        assertEquals(1, heard.size(), "not after it stopped");
        assertEquals(2, logged.size(), "the log has every one");
    }

    @Test
    void anUnreadableIndexIsSetAsideNotOverwritten() throws IOException {
        Path dir = Files.createDirectories(config.resolve("sessions"));
        Files.writeString(dir.resolve("index.json"), "{ \"sessions\": [ trunc");

        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(full("new"));

        try (Stream<Path> files = Files.list(dir)) {
            List<Path> aside = files.filter(p -> p.getFileName().toString().startsWith("index.json.corrupt-"))
                    .toList();
            assertEquals(1, aside.size());
            assertEquals("{ \"sessions\": [ trunc", Files.readString(aside.getFirst()));
        }
        assertEquals(List.of(full("new")), new SessionCatalog(config).list());
    }

    @Test
    void badEntriesAreSkippedAndTheRestRead() throws IOException {
        Path dir = Files.createDirectories(config.resolve("sessions"));
        Files.writeString(dir.resolve("index.json"), """
                { "schemaVersion": 1, "sessions": [
                  42,
                  { "id": "../x", "agentId": "claude" },
                  { "id": "noagent" },
                  { "id": "ok", "agentId": "claude", "status": "SOMETHING_NEW", "future": [1] },
                  { "id": "ok", "agentId": "dupe" }
                ] }
                """);

        List<SessionRecord> list = new SessionCatalog(config).list();

        assertEquals(1, list.size());
        assertEquals("ok", list.getFirst().id());
        assertEquals("claude", list.getFirst().agentId());
        assertEquals(SessionRecord.Status.IDLE, list.getFirst().status());
    }

    @Test
    void reviewedFilesAndTheSnapshotAreOptionalAndOddValuesAreSkipped() throws IOException {
        Path dir = Files.createDirectories(config.resolve("sessions"));
        Files.writeString(dir.resolve("index.json"), """
                { "schemaVersion": 1, "sessions": [
                  { "id": "old", "agentId": "claude" },
                  { "id": "odd", "agentId": "claude", "reviewedFiles": { "a.txt": "f1", "b.txt": 3, "": "x" },
                    "worktreeSnapshot": "  " },
                  { "id": "list", "agentId": "claude", "reviewedFiles": ["a.txt"] }
                ] }
                """);

        SessionCatalog catalog = new SessionCatalog(config);

        SessionRecord old = catalog.find("old").orElseThrow();
        assertEquals(java.util.Map.of(), old.reviewedFiles(), "an index from before has none");
        assertEquals(null, old.worktreeSnapshot());
        SessionRecord odd = catalog.find("odd").orElseThrow();
        assertEquals(java.util.Map.of("a.txt", "f1"), odd.reviewedFiles(), "only text values with a path");
        assertEquals(null, odd.worktreeSnapshot(), "a blank snapshot is none");
        assertEquals(java.util.Map.of(), catalog.find("list").orElseThrow().reviewedFiles());
        catalog.update("old", r -> r.withReviewedFiles(java.util.Map.of("z.txt", "f9")));
        String written = Files.readString(dir.resolve("index.json"));
        assertTrue(written.contains("\"z.txt\""), written);
        assertTrue(!written.contains("\"worktreeSnapshot\""), "absent fields are left out: " + written);
    }

    @Test
    void anIndexFromANewerBuildIsBackedUpBeforeItIsRewritten() throws IOException {
        Path dir = Files.createDirectories(config.resolve("sessions"));
        String newer = """
                { "schemaVersion": 7, "sessions": [ { "id": "a", "agentId": "claude", "colour": "red" } ] }
                """;
        Files.writeString(dir.resolve("index.json"), newer);

        SessionCatalog catalog = new SessionCatalog(config);
        assertEquals(1, catalog.list().size(), "read as far as this build understands it");
        catalog.rename("a", "Renamed");

        assertEquals(newer, Files.readString(dir.resolve("index.json.v7.bak")));
    }
}
