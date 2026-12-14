package com.editora.agent;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The standing instructions every ADE session's agent gets (docs/ade-harness-wants.md, H2). */
class StandingInstructionsTest {

    @TempDir
    Path dir;

    @Test
    void nothingWrittenIsNothingSent() throws Exception {
        Path config = Files.createDirectories(dir.resolve("config"));
        Path project = Files.createDirectories(dir.resolve("project"));
        assertNull(StandingInstructions.read(config, project, true));
        assertNull(StandingInstructions.read(null, null, true));
        Files.writeString(config.resolve(StandingInstructions.FILE), "<!--\nonly the template's comment\n-->\n");
        assertNull(StandingInstructions.read(config, project, false), "the template's comment alone is nothing");
    }

    @Test
    void theUsersThenTheProjectsThenThePointer() throws Exception {
        Path config = Files.createDirectories(dir.resolve("config"));
        Path project = Files.createDirectories(dir.resolve("project"));
        Files.writeString(config.resolve(StandingInstructions.FILE), "<!-- how to -->\nRun the tests first.\n");
        Files.createDirectories(project.resolve(".editora"));
        Files.writeString(project.resolve(StandingInstructions.PROJECT_FILE), "Use the worktree script.");
        Files.writeString(project.resolve("AGENTS.md"), "# rules");
        String text = StandingInstructions.read(config, project, true);
        int user = text.indexOf("Run the tests first.");
        int own = text.indexOf("Use the worktree script.");
        int pointer = text.indexOf("AGENTS.md at its root");
        assertTrue(user >= 0 && own > user && pointer > own, text);
        assertFalse(text.contains("how to"), "HTML comments are left out");

        assertFalse(
                StandingInstructions.read(config, project, false).contains("AGENTS.md at its root"),
                "no pointer for an agent that reads AGENTS.md itself");
        Files.writeString(project.resolve("CLAUDE.md"), "# claude");
        assertFalse(
                StandingInstructions.read(config, project, true).contains("AGENTS.md at its root"),
                "no pointer when CLAUDE.md is there: the CLI reads it");
        assertFalse(
                StandingInstructions.read(config, null, true).contains("Use the worktree script."),
                "a private folder has no project file");
    }

    @Test
    void eachFileIsCut() {
        String big = "x".repeat(StandingInstructions.MAX_CHARS + 50);
        String cut = StandingInstructions.clean(big);
        assertTrue(cut.length() < big.length());
        assertTrue(cut.endsWith("characters]"), cut.substring(cut.length() - 40));
        assertEquals("keep", StandingInstructions.clean("  <!-- a -->keep<!-- b\nc -->  "));
        assertNull(StandingInstructions.compose(" ", "", false));
        assertTrue(StandingInstructions.compose("", "", true).contains("AGENTS.md"));
    }
}
