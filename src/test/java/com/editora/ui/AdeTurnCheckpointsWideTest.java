package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which repositories turn checkpoints keep out of ({@link AdeTurnCheckpoints#tooWide}); {@link
 * AdeTurnCheckpointsHomeRepoTest} shows it on real repositories.
 */
class AdeTurnCheckpointsWideTest {

    @TempDir
    Path dir;

    @Test
    void theRootTheHomeFolderAndFoldersAboveItAreTooWide() throws Exception {
        Path home = Files.createDirectories(dir.resolve("users/me")).toRealPath();
        List<Path> data = AdeTurnCheckpoints.dataDirs(home, null);

        assertTrue(AdeTurnCheckpoints.tooWide(home.getRoot(), home, data), "the root");
        assertTrue(AdeTurnCheckpoints.tooWide(home, home, data), "the home folder");
        assertTrue(AdeTurnCheckpoints.tooWide(home.getParent(), home, data), "a folder above it");
        assertFalse(AdeTurnCheckpoints.tooWide(home.resolve("src/app"), home, data), "a project in it");
        assertFalse(AdeTurnCheckpoints.tooWide(home.getParent().resolve("you"), home, data), "a sibling of it");
    }

    @Test
    void aRepositoryHoldingEditorasDataIsTooWide() throws Exception {
        Path home = Files.createDirectories(dir.resolve("home")).toRealPath();
        Path work = Files.createDirectories(dir.resolve("work")).toRealPath();
        List<Path> data =
                AdeTurnCheckpoints.dataDirs(home, work.resolve("editora-data").toString());

        assertTrue(AdeTurnCheckpoints.tooWide(work, home, data), "EDITORA_HOME is in it");
        assertFalse(AdeTurnCheckpoints.tooWide(work.resolve("app"), home, data), "a project beside the data");
        assertEquals(
                List.of(home.resolve(".editora"), home.resolve(".editora-dev")),
                AdeTurnCheckpoints.dataDirs(home, "  "),
                "a blank EDITORA_HOME names nothing");
    }
}
