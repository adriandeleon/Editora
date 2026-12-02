package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import com.editora.config.migration.ConfigSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Workspace schema v41: the Project Map's "Show Callers as Cards". On for a v40 workspace; turning it off is kept. */
class WorkspaceStateV41Test {

    @Test
    void aV40WorkspaceShowsCallersAsCardsAndTurningItOffSurvivesARestart(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("workspace-state.json"), "{\"schemaVersion\":40,\"projectMapNoPushAside\":true}");
        ConfigManager config = new ConfigManager(dir);
        config.load();
        assertEquals(WorkspaceState.SCHEMA_VERSION, ConfigSchema.WORKSPACE.currentVersion());
        assertTrue(config.getWorkspaceState().isProjectMapNoPushAside(), "the v40 choices are kept");
        assertFalse(config.getWorkspaceState().isProjectMapNoCallerCards(), "absent: callers show as cards");

        config.getWorkspaceState().setProjectMapNoCallerCards(true);
        config.save();
        ConfigManager reopened = new ConfigManager(dir);
        reopened.load();
        assertTrue(reopened.getWorkspaceState().isProjectMapNoCallerCards());
    }
}
