package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoryIndexGuardTest {

    private static Path blob(Path blobs) throws Exception {
        Path shard = Files.createDirectories(blobs.resolve("ab"));
        return Files.writeString(shard.resolve("abcdef.txt.gz"), "x");
    }

    @Test
    void aFreshConfigDirHasNotLostItsIndex(@TempDir Path dir) throws Exception {
        Path index = dir.resolve("index.json");
        assertFalse(HistoryIndexGuard.lostIndex(index, dir.resolve("blobs")), "no index, no bodies: no history yet");
        Files.createDirectories(dir.resolve("blobs").resolve("ab"));
        Files.writeString(index, "");
        assertFalse(HistoryIndexGuard.lostIndex(index, dir.resolve("blobs")), "empty shard directories are not bodies");
    }

    @Test
    void anEmptyOrMissingIndexBesideStoredBodiesIsLost(@TempDir Path dir) throws Exception {
        Path index = dir.resolve("index.json");
        blob(dir.resolve("blobs"));
        assertTrue(HistoryIndexGuard.lostIndex(index, dir.resolve("blobs")), "missing");
        Files.writeString(index, "");
        assertTrue(HistoryIndexGuard.lostIndex(index, dir.resolve("blobs")), "zero-length");
        Files.writeString(index, "{}");
        assertFalse(HistoryIndexGuard.lostIndex(index, dir.resolve("blobs")), "content is the reader's to judge");
    }

    /** A14: a staging file a killed write left among the bodies is not a stored body. */
    @Test
    void aLeftoverStagingFileIsNotABody(@TempDir Path dir) throws Exception {
        Path shard = Files.createDirectories(dir.resolve("blobs").resolve("ab"));
        Files.writeString(shard.resolve(".abcdef.txt.gz-123.tmp"), "half");
        assertFalse(HistoryIndexGuard.hasBlobs(dir.resolve("blobs")));
        assertFalse(HistoryIndexGuard.lostIndex(dir.resolve("index.json"), dir.resolve("blobs")));
        blob(dir.resolve("blobs"));
        assertTrue(HistoryIndexGuard.hasBlobs(dir.resolve("blobs")));
    }

    @Test
    void onlyBackupsOfTheIndexCount(@TempDir Path dir) throws Exception {
        Path index = dir.resolve("index.json");
        Files.writeString(index, "{}");
        Files.writeString(dir.resolve(".index.json-123.tmp"), "");
        Files.writeString(dir.resolve("index.json.tmp"), "");
        Files.createDirectories(dir.resolve("blobs"));
        assertTrue(HistoryIndexGuard.backupNames(index).isEmpty());
        for (String name : new String[] {
            "index.json.v3.bak", "index.json.corrupt.bak", "index.json.corrupt.bak.2", "index.json.lost.bak"
        }) {
            Path backup = Files.writeString(dir.resolve(name), "");
            assertEquals(Set.of(name), HistoryIndexGuard.backupNames(index), name);
            Files.delete(backup);
        }
        assertTrue(HistoryIndexGuard.backupNames(dir.resolve("nowhere").resolve("index.json"))
                .isEmpty());
    }
}
