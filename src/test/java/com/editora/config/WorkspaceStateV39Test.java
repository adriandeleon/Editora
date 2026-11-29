package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import com.editora.config.migration.ConfigSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Workspace schema v39: exception filter conditions per debug-adapter language. None for a v38 workspace. */
class WorkspaceStateV39Test {

    @Test
    void aV38WorkspaceHasNoConditionsAndAConditionSurvivesARestart(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("workspace-state.json"), "{\"schemaVersion\":38}");
        ConfigManager config = new ConfigManager(dir);
        config.load();
        assertEquals(WorkspaceState.SCHEMA_VERSION, ConfigSchema.WORKSPACE.currentVersion());
        assertTrue(config.getWorkspaceState().getDebugExceptionConditions().isEmpty(), "absent: no conditions");

        config.getWorkspaceState()
                .setDebugExceptionConditions(Map.of("javascript", Map.of("all", "error.name === 'TypeError'")));
        config.save();
        ConfigManager reopened = new ConfigManager(dir);
        reopened.load();
        assertEquals(
                "error.name === 'TypeError'",
                reopened.getWorkspaceState()
                        .getDebugExceptionConditions()
                        .get("javascript")
                        .get("all"));
    }
}
