package com.editora.dap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * launch.json as VS Code reads it, where Editora read less: an attach configuration's own fields, a task's folder
 * and variables, a background task, the platform part merged into the rest, an {@code envFile}, and which stops of a
 * remote attach are the debug server's hold.
 */
class LaunchJsonFixesTest {

    @Test
    void aPythonAttachKeepsTheConfigurationsPathMappingsAndOptions() {
        Map<String, Object> configured = new LinkedHashMap<>();
        configured.put("type", "python");
        configured.put("request", "attach");
        configured.put("connect", Map.of("host", "db", "port", 5678));
        configured.put("pathMappings", List.of(Map.of("localRoot", "/work/app", "remoteRoot", "/app")));
        configured.put("justMyCode", false);
        Map<String, Object> body = LaunchConfig.pythonAttach("db", 5678, configured);
        assertEquals(configured.get("pathMappings"), body.get("pathMappings"), "without them no breakpoint binds");
        assertEquals(false, body.get("justMyCode"));
        assertEquals("attach", body.get("request"));
        assertEquals(true, body.get("showReturnValue"), "Editora's own default stays under it");
        assertEquals(LaunchConfig.pythonAttach("db", 5678), LaunchConfig.pythonAttach("db", 5678, null));
    }

    @Test
    void aNodeAttachKeepsTheConfigurationsRootsAndItsOwnSkipFiles() {
        Map<String, Object> configured = new LinkedHashMap<>();
        configured.put("type", "node");
        configured.put("localRoot", "/work/app");
        configured.put("remoteRoot", "/usr/src/app");
        configured.put("skipFiles", List.of("**/node_modules/**"));
        configured.put("continueOnAttach", false);
        Map<String, Object> body = LaunchConfig.nodeAttach(
                "pwa-node", "Docker", "127.0.0.1", 9229, List.of(JsLaunch.NODE_INTERNALS), true, configured);
        assertEquals("pwa-node", body.get("type"), "the adapter's own type, not launch.json's");
        assertEquals("/usr/src/app", body.get("remoteRoot"));
        assertEquals("/work/app", body.get("localRoot"));
        assertEquals(List.of("**/node_modules/**"), body.get("skipFiles"));
        assertEquals(false, body.get("continueOnAttach"));
        assertEquals(9229, body.get("port"));
    }

    @Test
    void onlyTheDebugServersHoldsBeforeTheFirstInstructionArePassedOver() {
        List<DapModels.StackFrameInfo> loader = List.of(new DapModels.StackFrameInfo(1, "_start", null, 0, 0));
        List<DapModels.StackFrameInfo> code =
                List.of(new DapModels.StackFrameInfo(1, "main", Path.of("/src/main.c"), 3, 1));
        assertTrue(SessionEvents.remoteEntryHold("attach", loader, 3), "GDB's hold");
        assertTrue(SessionEvents.remoteEntryHold("exception", loader, 3), "CodeLLDB's SIGTRAP");
        assertFalse(SessionEvents.remoteEntryHold("pause", loader, 3), "the user's Pause is shown");
        assertFalse(SessionEvents.remoteEntryHold("exception", loader, 0), "a crash after the holds is shown");
        assertFalse(SessionEvents.remoteEntryHold("attach", null, 3), "a stack that failed is shown");
        assertFalse(SessionEvents.remoteEntryHold("breakpoint", loader, 3));
        assertFalse(SessionEvents.remoteEntryHold("step", loader, 3));
        assertFalse(SessionEvents.remoteEntryHold("attach", code, 3), "the program's own code");
    }

    @Test
    void aTaskRunsInItsOptionsFolderWithItsVariables() {
        Map<String, Object> task = Map.of(
                "label",
                "build",
                "type",
                "process",
                "command",
                "make",
                "args",
                List.of("all"),
                "options",
                Map.of("cwd", "server", "env", Map.of("MODE", "debug")));
        LaunchJson.TaskCommand command = LaunchJson.taskCommand(task, false);
        assertEquals(List.of("make", "all"), command.argv());
        assertEquals(Map.of("MODE", "debug"), command.env());
        Path ws = Path.of("/work");
        assertEquals(Path.of("/work/server"), command.cwdIn(ws), "relative to the workspace");
        assertEquals(
                ws, LaunchJson.taskCommand(Map.of("command", "make"), false).cwdIn(ws), "none: the workspace");
        assertNull(LaunchJson.taskCommand(Map.of("type", "npm", "script", "build"), false));
        assertTrue(LaunchJson.isBackgroundTask(Map.of("command", "tsc", "isBackground", true)));
        assertFalse(LaunchJson.isBackgroundTask(Map.of("command", "tsc")));
    }

    @Test
    void thePlatformPartIsMergedIntoTheRestKeyByKey() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("program", "app");
        body.put("env", Map.of("A", "1", "B", "1"));
        body.put("windows", Map.of("program", "app.exe", "env", Map.of("B", "2")));
        Map<String, Object> windows = LaunchJson.forPlatform(body, "windows");
        assertEquals("app.exe", windows.get("program"));
        assertEquals(Map.of("A", "1", "B", "2"), windows.get("env"), "both variables, the platform's winning");
        assertFalse(windows.containsKey("windows"));
        assertEquals(
                Map.of("A", "1", "B", "1"),
                LaunchJson.forPlatform(body, "linux").get("env"));
    }

    @Test
    void anEnvFilesVariablesGoInEnvWhichWins(@TempDir Path ws) throws Exception {
        Files.writeString(ws.resolve(".env"), "# the database\nDB=local\nMODE=file\nHOME_DIR=$HOME\n");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "go");
        body.put("envFile", ".env");
        body.put("env", Map.of("MODE", "env"));
        Map<String, Object> out = LaunchJson.withEnvFile(body, ws, name -> "HOME".equals(name) ? "/home/u" : null);
        assertFalse(out.containsKey("envFile"), "read here: Delve has no envFile");
        @SuppressWarnings("unchecked")
        Map<String, Object> env = (Map<String, Object>) out.get("env");
        assertEquals("local", env.get("DB"));
        assertEquals("env", env.get("MODE"), "env wins over the file");
        assertEquals("/home/u", env.get("HOME_DIR"));

        Map<String, Object> none = Map.of("type", "go");
        assertEquals(none, LaunchJson.withEnvFile(none, ws, n -> null));
        Map<String, Object> missing = Map.of("envFile", "nope.env");
        LaunchJson.LaunchJsonException e = assertThrows(
                LaunchJson.LaunchJsonException.class, () -> LaunchJson.withEnvFile(missing, ws, n -> null));
        assertTrue(e.getMessage().contains("nope.env"), e.getMessage());
    }
}
