package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import com.editora.config.Settings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * The launch commands a folder's headless language-server manager starts its servers with (ADE M2 §1a) are a
 * window's: the user's, with a folder's own {@code .editora/settings.json} override honoured only when the folder is
 * trusted, as {@code LspCoordinator.launchCommand} does.
 */
class HeadlessLspSetupTest {

    @TempDir
    Path work;

    @Test
    void aFoldersOwnServerCommandRunsOnlyWhenItIsTrusted() throws Exception {
        Path root = Files.createDirectories(work.resolve("p"));
        Files.createDirectories(root.resolve(".editora"));
        Files.writeString(root.resolve(".editora/settings.json"), "{\"lspCommands\": {\"go\": \"/opt/team/gopls\"}}");
        Path configDir = Files.createDirectories(work.resolve("cfg"));
        Settings s = new Settings();

        Map<String, String> trusted = HeadlessLspSetup.launchCommands(s, configDir, root, true);
        Map<String, String> untrusted = HeadlessLspSetup.launchCommands(s, configDir, root, false);

        assertEquals("/opt/team/gopls", trusted.get("go"));
        assertNotEquals("/opt/team/gopls", untrusted.get("go"), "an untrusted checkout's program never runs");
        assertEquals(
                LspServerCommands.commandsForAllServers(s).keySet(),
                trusted.keySet(),
                "a command for every server a window configures");
    }
}
