package com.editora.objective;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the objectives' views were left (C1): kept in {@code objectives/view.json}, read back by a new instance. */
class ObjectiveViewStateTest {

    @TempDir
    Path config;

    @Test
    void nothingKeptIsTheDefaults() {
        assertEquals(ObjectiveViewState.View.DEFAULT, new ObjectiveViewState(config).get());
    }

    @Test
    void whatIsKeptIsReadBackByANewInstanceAsAfterARestart() throws Exception {
        ObjectiveViewState state = new ObjectiveViewState(config);
        state.set(new ObjectiveViewState.View(Set.of("o-2", "o-1"), "NEEDS_YOU", true))
                .get(5, TimeUnit.SECONDS);
        Path file = config.resolve(ObjectiveStore.DIRECTORY_NAME).resolve(ObjectiveViewState.FILE);
        assertTrue(Files.isRegularFile(file));
        ObjectiveViewState.View read = new ObjectiveViewState(config).get();
        assertEquals(Set.of("o-1", "o-2"), read.open());
        assertEquals("NEEDS_YOU", read.filter());
        assertTrue(read.dense());
    }

    @Test
    void anUnreadableFileIsTheDefaultsAndABlankFilterIsAll() throws Exception {
        Path dir = Files.createDirectories(config.resolve(ObjectiveStore.DIRECTORY_NAME));
        Files.writeString(dir.resolve(ObjectiveViewState.FILE), "{ not json");
        assertEquals(ObjectiveViewState.View.DEFAULT, new ObjectiveViewState(config).get());
        Files.writeString(
                dir.resolve(ObjectiveViewState.FILE), "{\"open\":[\"o-1\", 3, \"\"],\"missionFilter\":\" \"}");
        ObjectiveViewState.View read = new ObjectiveViewState(config).get();
        assertEquals(Set.of("o-1"), read.open(), "only ids are kept");
        assertEquals(ObjectiveViewState.ALL, read.filter());
        assertFalse(read.dense());
    }
}
