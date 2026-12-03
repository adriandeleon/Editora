package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import com.editora.config.migration.ConfigSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Workspace schema v42: the Project Map's "Most Open Cards". The default for a v41 workspace; a pick is kept. */
class WorkspaceStateV42Test {

    @Test
    void aV41WorkspaceKeepsTheDefaultBoundAndAPickedOneSurvivesARestart(@TempDir Path dir) throws Exception {
        Files.writeString(
                dir.resolve("workspace-state.json"), "{\"schemaVersion\":41,\"projectMapNoCallerCards\":true}");
        ConfigManager config = new ConfigManager(dir);
        config.load();
        assertEquals(WorkspaceState.SCHEMA_VERSION, ConfigSchema.WORKSPACE.currentVersion());
        assertTrue(config.getWorkspaceState().isProjectMapNoCallerCards(), "the v41 choices are kept");
        assertEquals(0, config.getWorkspaceState().getProjectMapCardLimit(), "absent: the default bound");

        config.getWorkspaceState().setProjectMapCardLimit(16);
        config.save();
        ConfigManager reopened = new ConfigManager(dir);
        reopened.load();
        assertEquals(16, reopened.getWorkspaceState().getProjectMapCardLimit());
    }
}
