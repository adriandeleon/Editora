package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;

import com.editora.config.migration.ConfigSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Workspace schema v40: the Project Map's "Push cards aside". On for a v39 workspace; turning it off is kept. */
class WorkspaceStateV40Test {

    @Test
    void aV39WorkspacePushesCardsAsideAndTurningItOffSurvivesARestart(@TempDir Path dir) throws Exception {
        Files.writeString(
                dir.resolve("workspace-state.json"), "{\"schemaVersion\":39,\"projectMapIgnoreDebugger\":true}");
        ConfigManager config = new ConfigManager(dir);
        config.load();
        assertEquals(WorkspaceState.SCHEMA_VERSION, ConfigSchema.WORKSPACE.currentVersion());
        assertTrue(config.getWorkspaceState().isProjectMapIgnoreDebugger(), "the v39 choices are kept");
        assertFalse(config.getWorkspaceState().isProjectMapNoPushAside(), "absent: cards push aside");

        config.getWorkspaceState().setProjectMapNoPushAside(true);
        config.save();
        ConfigManager reopened = new ConfigManager(dir);
        reopened.load();
        assertTrue(reopened.getWorkspaceState().isProjectMapNoPushAside());
    }
}
