package com.editora;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code --agent}, {@code --prompt} and {@code --resume}: parsed, kept out of the file targets, and forwarded. */
class AppAgentArgsTest {

    private final Path cwd = Path.of("/work").toAbsolutePath();

    @Test
    void theAgentFlagsAreRead() {
        List<String> args = List.of("--agent", "--resume", "--prompt", "Fix failing tests", ".");
        assertTrue(App.agentFlag(args));
        assertTrue(App.resumeFlag(args));
        assertEquals("Fix failing tests", App.promptArg(args));
        assertEquals("Fix it", App.promptArg(List.of("--prompt=Fix it")));
        assertTrue(App.agentRequested(List.of("--prompt=x")), "a prompt alone asks for the agent");
        assertFalse(App.agentRequested(List.of("README.md")));
    }

    @Test
    void thePromptIsNotAFileToOpen() {
        List<String> args = List.of("--prompt", "notes.txt", "a.txt");
        assertEquals(1, App.fileTargets(args).size());
        assertTrue(App.fileTargets(args).get(0).file().toString().endsWith("a.txt"));
    }

    @Test
    void theProjectIsTheProjectOptionElseTheFirstFolderTarget() {
        assertEquals(
                cwd.resolve("p").normalize(), App.agentProject(List.of("--agent", "--project", "p"), cwd, p -> false));
        assertEquals(
                cwd.resolve("dir").normalize(),
                App.agentProject(List.of("--agent", "a.txt", "dir"), cwd, p -> p.endsWith("dir")));
        assertNull(App.agentProject(List.of("--agent"), cwd, p -> true));
    }

    @Test
    void aForwardedLaunchCarriesTheAgentFlags() {
        List<String> out = App.forwardArgs(List.of("--agent", "--resume", "--prompt", "go"), cwd, p -> false);
        assertTrue(out.contains("--agent"));
        assertTrue(out.contains("--resume"));
        assertTrue(out.contains("--prompt=go"));
    }
}
