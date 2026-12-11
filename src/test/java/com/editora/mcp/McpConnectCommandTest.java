package com.editora.mcp;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link McpConnectCommand}: the commands Settings → MCP Server copies. Pure. */
class McpConnectCommandTest {

    /** An absolute folder on whatever system runs the test (a Windows path has a drive and backslashes). */
    private static final Path BASE =
            Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath();

    @Test
    void theConnectCommandStartsThisLauncherOnceForEveryProject() {
        assertEquals(
                "claude mcp add --scope user editora -- /opt/editora/bin/Editora mcp",
                McpConnectCommand.stdio(List.of("/opt/editora/bin/Editora"), null, false));
        Path dev = BASE.resolve(".editora-dev");
        assertEquals(
                "claude mcp add --scope user editora -- '/Applications/My Editora.app/Contents/MacOS/Editora' mcp"
                        + " --config-dir " + McpConnectCommand.quote(dev.toString(), false),
                McpConnectCommand.stdio(List.of("/Applications/My Editora.app/Contents/MacOS/Editora"), dev, false));
    }

    @Test
    void theCommandForThisEditorNamesItsLauncherAndLeavesTheDefaultFolderOut() {
        Path home = Path.of(System.getProperty("user.home", "."));
        String command = McpConnectCommand.stdio(home.resolve(".editora"));
        assertTrue(command.startsWith("claude mcp add --scope user editora -- "), command);
        assertTrue(command.endsWith(" mcp"), "the default config folder is found without --config-dir: " + command);
        assertTrue(McpConnectCommand.stdio(BASE.resolve("other")).contains(" mcp --config-dir "));
    }

    @Test
    void theLauncherIsOneThatOutlivesThisRunAndCanWriteToStandardOutput() {
        // An AppImage runs from a mount that changes every launch: the file itself.
        assertEquals(
                List.of("/home/me/Editora.AppImage"),
                McpConnectCommand.launcher(
                        Optional.of("/tmp/.mount_EdXyz/bin/Editora"), "/home/me/Editora.AppImage", false, p -> true));
        assertEquals(
                List.of("/opt/editora/bin/Editora"),
                McpConnectCommand.launcher(Optional.of("/opt/editora/bin/Editora"), null, false, p -> true));
        // From java (mvn javafx:run, a fat jar) the launcher can't be told.
        assertEquals(
                List.of("editora"),
                McpConnectCommand.launcher(Optional.of("/usr/lib/jvm/jdk/bin/java"), "", false, p -> true));
        assertEquals(List.of("editora"), McpConnectCommand.launcher(Optional.empty(), null, false, p -> true));
        // Windows: Editora.exe is a window program, so its console twin beside it.
        String exe = "C:\\Program Files\\Editora\\Editora.exe";
        String cli = "C:\\Program Files\\Editora\\editora-cli.exe";
        assertEquals(List.of(cli), McpConnectCommand.launcher(Optional.of(exe), null, true, p -> true));
        assertEquals(List.of("editora-cli"), McpConnectCommand.launcher(Optional.of(exe), null, true, p -> false));
        assertEquals(
                List.of("editora-cli"),
                McpConnectCommand.launcher(Optional.of("C:\\jdk\\bin\\javaw.exe"), null, true, p -> true));
    }

    @Test
    void theDefaultConfigFolderIsLeftOut() {
        Path home = BASE.resolve(".editora");
        assertNull(McpConnectCommand.configDirArg(BASE.resolve(".").resolve(".editora"), home));
        assertEquals(BASE.resolve("cfg"), McpConnectCommand.configDirArg(BASE.resolve("cfg"), home));
    }

    @Test
    void wordsAreQuotedForTheShellTheyArePastedInto() {
        assertEquals("plain-word_1.0", McpConnectCommand.quote("plain-word_1.0", false));
        assertEquals("'it'\\''s here'", McpConnectCommand.quote("it's here", false));
        assertEquals("'a\\b'", McpConnectCommand.quote("a\\b", false), "a backslash means something to sh");
        assertEquals("C:\\Editora\\editora-cli.exe", McpConnectCommand.quote("C:\\Editora\\editora-cli.exe", true));
        assertEquals("\"C:\\Program Files\\x.exe\"", McpConnectCommand.quote("C:\\Program Files\\x.exe", true));
        assertEquals("''", McpConnectCommand.quote("", false));
    }

    @Test
    void theHttpCommandIsTheOneThatWasCopiedBefore() {
        assertEquals(
                "claude mcp add --transport http editora http://127.0.0.1:1/mcp --header \"Authorization: Bearer t\"",
                McpConnectCommand.http("http://127.0.0.1:1/mcp", "t"));
    }

    @org.junit.jupiter.api.Test
    void theAgentsRelayIsThisEditorasOwnLauncherOrJava() {
        org.junit.jupiter.api.Assertions.assertTrue(McpConnectCommand.isJava("/usr/lib/jvm/bin/java", false));
        org.junit.jupiter.api.Assertions.assertTrue(McpConnectCommand.isJava("C:\\jdk\\bin\\javaw.exe", true));
        org.junit.jupiter.api.Assertions.assertFalse(McpConnectCommand.isJava("/opt/editora/bin/Editora", false));
        // This test runs on java, as a development build does: the relay is the same java with this run's path.
        java.nio.file.Path dir = java.nio.file.Path.of("/tmp/not-default");
        java.util.List<String> cmd = McpConnectCommand.relayCommand(dir);
        org.junit.jupiter.api.Assertions.assertTrue(
                McpConnectCommand.isJava(cmd.get(0), com.editora.base.Os.isWindows()), cmd.toString());
        org.junit.jupiter.api.Assertions.assertTrue(
                cmd.contains("com.editora.Launcher") || cmd.contains("com.editora/com.editora.Launcher"),
                cmd.toString());
        int mcp = cmd.indexOf("mcp");
        org.junit.jupiter.api.Assertions.assertTrue(mcp > 0, cmd.toString());
        org.junit.jupiter.api.Assertions.assertEquals(
                // the directory as an absolute path: on Windows "/tmp/not-default" is D:\tmp\not-default
                java.util.List.of("--config-dir", dir.toAbsolutePath().toString()), cmd.subList(mcp + 1, cmd.size()));
    }

    /** An agent session's relay names the folder it works in, so the calls that name no file are about it. */
    @org.junit.jupiter.api.Test
    void anAgentSessionsRelayNamesItsFolder() {
        java.nio.file.Path dir = java.nio.file.Path.of("/tmp/not-default");
        java.nio.file.Path root = java.nio.file.Path.of("/work/repo/../repo");
        java.util.List<String> cmd = McpConnectCommand.relayCommand(dir, root);
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of("--root", root.toAbsolutePath().normalize().toString()),
                cmd.subList(cmd.size() - 2, cmd.size()));
        org.junit.jupiter.api.Assertions.assertEquals(
                McpConnectCommand.relayCommand(dir), McpConnectCommand.relayCommand(dir, null), "no folder, no --root");
    }
}
