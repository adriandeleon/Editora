package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.config.migration.ConfigSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Workspace schema v43: card groups on the Project Map's canvas — a saved card's group, the groups' colours, a working
 * set's colour. None for a v42 workspace; what is set survives a restart.
 */
class WorkspaceStateV43Test {

    @Test
    void aV42WorkspaceHasNoGroupsAndGroupsSurviveARestart(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("workspace-state.json"), "{\"schemaVersion\":42,\"projectMapCardLimit\":16}");
        ConfigManager config = new ConfigManager(dir);
        config.load();
        assertEquals(WorkspaceState.SCHEMA_VERSION, ConfigSchema.WORKSPACE.currentVersion());
        assertEquals(16, config.getWorkspaceState().getProjectMapCardLimit(), "the v42 choices are kept");
        assertEquals("", new ProjectMapState.Card().getGroup(), "absent: no group");
        assertEquals(-1, new ProjectMapWorkingSet().getColour(), "absent: the Map picks a colour");

        ProjectMapState state = new ProjectMapState();
        state.setRoot(dir.toString());
        ProjectMapState.Card card = new ProjectMapState.Card("A.java", 10, 20, 400, 300, 1.0, false);
        card.setGroup("Parsing");
        state.setCards(List.of(card));
        state.setGroupColours(Map.of("Parsing", 3));
        ProjectMapWorkingSet set = new ProjectMapWorkingSet("Parsing", state);
        set.setColour(3);
        config.getWorkspaceState().setProjectMapWorkingSets(List.of(set));
        config.save();

        ConfigManager reopened = new ConfigManager(dir);
        reopened.load();
        ProjectMapWorkingSet back =
                reopened.getWorkspaceState().getProjectMapWorkingSets().getFirst();
        assertEquals(3, back.getColour());
        assertEquals("Parsing", back.getState().getCards().getFirst().getGroup());
        assertEquals(Map.of("Parsing", 3), back.getState().getGroupColours());
        assertEquals("Parsing", back.getState().getCards().getFirst().copy().getGroup(), "a copy keeps it");
    }
}
