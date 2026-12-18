package com.editora.claudecli;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link ClaudeCli} and {@link ClaudeEdits}: finding the program, its command line, its environment; diffs. */
class ClaudeCliTest {

    private static final String SEP = java.io.File.separator;

    private static Path p(String... parts) {
        return Path.of(String.join(SEP, parts));
    }

    @Test
    void theProgramIsFoundOnThePathFirst() {
        Path onPath = p("", "usr", "bin", "claude");
        Path local = p("", "home", "u", ".local", "bin", "claude");
        Set<Path> files = Set.of(onPath, local);
        assertEquals(
                onPath,
                ClaudeCli.locate(
                        List.of(),
                        p("", "usr", "bin") + java.io.File.pathSeparator + p("", "opt"),
                        Map.of(),
                        p("", "home", "u"),
                        false,
                        files::contains));
    }

    @Test
    void aGuiLaunchedEditorWithoutThePathFindsTheInstallersPlaces() {
        Path local = p("", "home", "u", ".local", "bin", "claude");
        Path legacy = p("", "home", "u", ".claude", "local", "claude");
        assertEquals(
                local,
                ClaudeCli.locate(List.of(), "", Map.of(), p("", "home", "u"), false, Set.of(local, legacy)::contains));
        assertEquals(
                legacy,
                ClaudeCli.locate(List.of(), null, Map.of(), p("", "home", "u"), false, Set.of(legacy)::contains));
        assertNull(ClaudeCli.locate(List.of(), null, Map.of(), p("", "home", "u"), false, f -> false));
    }

    @Test
    void onWindowsTheExeAndNpmsCmdAreFoundNeverTheShim() {
        Path exe = p("C:", "Users", "u", ".local", "bin", "claude.exe");
        Path cmd = p("C:", "Users", "u", "AppData", "Roaming", "npm", "claude.cmd");
        Path shim = p("C:", "Users", "u", "AppData", "Roaming", "npm", "claude");
        Map<String, String> env =
                Map.of("APPDATA", p("C:", "Users", "u", "AppData", "Roaming").toString());
        assertEquals(
                cmd, ClaudeCli.locate(List.of(), null, env, p("C:", "Users", "u"), true, Set.of(cmd, shim)::contains));
        assertEquals(
                exe, ClaudeCli.locate(List.of(), null, env, p("C:", "Users", "u"), true, Set.of(exe, cmd)::contains));
    }

    @Test
    void theSettingsCommandIsTakenAsAPathOrAName() {
        Path mine = p("", "opt", "tools", "claude");
        assertEquals(
                mine, ClaudeCli.locate(List.of(mine.toString()), null, Map.of(), null, false, Set.of(mine)::contains));
        assertNull(
                ClaudeCli.locate(List.of(mine.toString()), null, Map.of(), null, false, f -> false),
                "a path that is not there is not replaced by another claude");
        Path named = p("", "usr", "bin", "claude-beta");
        assertEquals(
                named,
                ClaudeCli.locate(
                        List.of("claude-beta"),
                        p("", "usr", "bin").toString(),
                        Map.of(),
                        null,
                        false,
                        Set.of(named)::contains));
    }

    @Test
    void theCommandLineSpeaksStreamJsonAndLetsEditoraAnswer() {
        Path bin = p("", "usr", "bin", "claude");
        List<String> argv = ClaudeCli.command(
                bin,
                List.of("--debug"),
                new ClaudeCli.Launch("sid-1", false, ClaudeCli.Mode.EDIT, "opus", "/tmp/mcp.json"),
                false);
        assertEquals(bin.toString(), argv.get(0));
        assertEquals("--debug", argv.get(1), "the setting's own arguments come first");
        String line = String.join(" ", argv);
        assertTrue(line.contains("-p --input-format stream-json --output-format stream-json --verbose"), line);
        assertTrue(line.contains("--include-partial-messages"), line);
        assertTrue(line.contains("--permission-prompt-tool stdio"), line);
        assertTrue(line.contains("--permission-mode acceptEdits"), line);
        // The question card answers AskUserQuestion (G2): the agent's chat path no longer bans it.
        assertFalse(line.contains("AskUserQuestion"), line);
        assertFalse(line.contains("--disallowed-tools"), line);
        assertFalse(line.contains("--effort"), "no level picked: the CLI's own");
        assertTrue(line.contains("--session-id sid-1"), line);
        assertTrue(line.contains("--model opus"), line);
        assertTrue(line.contains("--mcp-config /tmp/mcp.json"), line);

        List<String> resumed = ClaudeCli.command(
                bin, List.of(), new ClaudeCli.Launch("sid-1", true, ClaudeCli.Mode.PLAN, "", null), false);
        String again = String.join(" ", resumed);
        assertTrue(again.contains("--resume sid-1"), again);
        assertFalse(again.contains("--session-id"), again);
        assertFalse(again.contains("--model"), "a blank model leaves the CLI's default");
        assertFalse(again.contains("--mcp-config"), again);
        assertFalse(again.contains("--append-system-prompt"), "nothing asked of it");
        assertTrue(again.contains("--permission-mode plan"), again);
        assertFalse(again.contains("--add-dir"), "no extra folders");

        // G16: each extra folder is its own --add-dir, before the session's id.
        List<String> wide = ClaudeCli.command(
                bin,
                List.of(),
                new ClaudeCli.Launch(
                        "sid-2", false, ClaudeCli.Mode.ASK, "", null, null, false, List.of("/w/lib", "/w/docs")),
                false);
        String w = String.join(" ", wide);
        assertTrue(w.contains("--add-dir /w/lib --add-dir /w/docs --session-id sid-2"), w);

        List<String> asked = ClaudeCli.command(
                bin,
                List.of(),
                new ClaudeCli.Launch("s", false, ClaudeCli.Mode.ASK, "", "/tmp/mcp.json", "/tmp/prompt.txt"),
                false);
        assertTrue(
                String.join(" ", asked).contains("--append-system-prompt-file /tmp/prompt.txt"),
                "Editora's tools preferred, from a file");

        List<String> effort = ClaudeCli.command(
                bin,
                List.of(),
                new ClaudeCli.Launch("s", true, ClaudeCli.Mode.ASK, "", null, null, false, "xhigh"),
                false);
        assertEquals("xhigh", effort.get(effort.indexOf("--effort") + 1), "the level picked, at every start (G10)");
        assertFalse(
                ClaudeCli.command(
                                bin,
                                List.of(),
                                new ClaudeCli.Launch("s", true, ClaudeCli.Mode.ASK, "", null, null, false, "huge"),
                                false)
                        .contains("--effort"),
                "a level the CLI does not take is never passed: it would refuse to start");

        assertFalse(line.contains("git push --force"), "no Auto-fix rules while its switch is off");
        List<String> guarded = ClaudeCli.command(
                bin, List.of(), new ClaudeCli.Launch("s", false, ClaudeCli.Mode.AUTO, "", null, null, true), false);
        int at = guarded.indexOf("--disallowed-tools");
        assertFalse(guarded.contains("AskUserQuestion"), "Claude Code may ask its questions under Auto-fix too (G2)");
        assertEquals(
                com.editora.agent.AgentGuards.CLI_DENY,
                guarded.subList(at + 1, at + 1 + com.editora.agent.AgentGuards.CLI_DENY.size()),
                "Auto-fix on: the deny rules follow, values of the same option (D5)");
        assertTrue(guarded.contains("Bash(git push --force:*)"));
        assertTrue(guarded.contains("Bash(gh pr merge:*)"));
        assertEquals("--session-id", guarded.get(at + 1 + com.editora.agent.AgentGuards.CLI_DENY.size()));

        List<String> windows = ClaudeCli.command(
                Path.of("C:\\npm\\claude.cmd"),
                List.of(),
                new ClaudeCli.Launch("s", false, ClaudeCli.Mode.ASK, "", null),
                true);
        assertEquals(List.of("cmd.exe", "/c", "C:\\npm\\claude.cmd"), windows.subList(0, 3));
    }

    @Test
    void theEnvironmentLosesApiKeysAndNestingMarkersOnly() {
        Map<String, String> env = new HashMap<>(Map.of(
                "ANTHROPIC_API_KEY", "sk-ant",
                "ANTHROPIC_AUTH_TOKEN", "t",
                "ANTHROPIC_BASE_URL", "https://proxy",
                "CLAUDECODE", "1",
                "CLAUDE_CODE_USE_BEDROCK", "1",
                "CLAUDE_CONFIG_DIR", "/home/u/.claude-work",
                "PATH", "/usr/bin",
                "HOME", "/home/u"));
        ClaudeCli.scrub(env);
        assertEquals(Set.of("CLAUDE_CONFIG_DIR", "PATH", "HOME"), env.keySet());
    }

    /**
     * claude -p offers no task tools unless CLAUDE_CODE_ENABLE_TODO_TOOLS is set (Claude Code 2.1.346), so a chat's
     * agent had no task list to send and the Plan pane stayed empty. A chat turns them on; a value the user set stays.
     */
    @Test
    void aChatHasTheClisTaskToolsUnlessTheUserTurnedThemOff() {
        Map<String, String> env = new HashMap<>(Map.of("PATH", "/usr/bin"));
        ClaudeCli.taskTools(env);
        assertEquals("1", env.get("CLAUDE_CODE_ENABLE_TODO_TOOLS"));
        Map<String, String> off = new HashMap<>(Map.of("CLAUDE_CODE_ENABLE_TODO_TOOLS", "0"));
        ClaudeCli.taskTools(off);
        assertEquals("0", off.get("CLAUDE_CODE_ENABLE_TODO_TOOLS"));
    }

    @Test
    void modesMapToTheClisPermissionModes() {
        assertEquals("default", ClaudeCli.Mode.ASK.cliMode);
        assertEquals("acceptEdits", ClaudeCli.Mode.EDIT.cliMode);
        assertEquals("plan", ClaudeCli.Mode.PLAN.cliMode);
        assertEquals(ClaudeCli.Mode.EDIT, ClaudeCli.Mode.from("acceptEdits"));
        assertEquals(ClaudeCli.Mode.ASK, ClaudeCli.Mode.from("ask"));
        assertNull(ClaudeCli.Mode.from("bypassPermissions"));
    }

    @Test
    void theModesAreNamedInTheUsersLanguage() { // AGENT-8
        com.editora.i18n.Messages.init("de");
        try {
            assertEquals("Fragen", ClaudeCli.Mode.ASK.title());
            assertEquals("Schaut nur und plant; ändert nichts.", ClaudeCli.Mode.PLAN.description());
        } finally {
            com.editora.i18n.Messages.init("en");
        }
        assertEquals("Edit", ClaudeCli.Mode.EDIT.title());
    }

    @Test
    void autoIsClaudeCodesAutoMode() {
        assertEquals("auto", ClaudeCli.Mode.AUTO.cliMode);
        assertEquals("Auto", ClaudeCli.Mode.AUTO.title());
        assertEquals(ClaudeCli.Mode.AUTO, ClaudeCli.Mode.from("auto"));
        assertEquals(ClaudeCli.Mode.ASK, ClaudeCli.Mode.from("manual"), "the CLI's newer name for default");
        List<String> argv = ClaudeCli.command(
                Path.of("claude"), List.of(), new ClaudeCli.Launch("s", false, ClaudeCli.Mode.AUTO, "", null), false);
        assertTrue(String.join(" ", argv).contains("--permission-mode auto"), argv.toString());
    }

    @Test
    void anEditsResultIsWorkedOutForThePermissionDiff() throws Exception {
        ObjectMapper m = new ObjectMapper();
        assertEquals(
                "goodbye world\n",
                ClaudeEdits.after(
                        "Edit", m.readTree("{\"old_string\":\"hello\",\"new_string\":\"goodbye\"}"), "hello world\n"));
        assertEquals(
                "b b",
                ClaudeEdits.after(
                        "Edit", m.readTree("{\"old_string\":\"a\",\"new_string\":\"b\",\"replace_all\":true}"), "a a"));
        assertNull(ClaudeEdits.after("Edit", m.readTree("{\"old_string\":\"zz\",\"new_string\":\"b\"}"), "a"));
        assertEquals(
                "x2 y2",
                ClaudeEdits.after(
                        "MultiEdit",
                        m.readTree("{\"edits\":[{\"old_string\":\"x\",\"new_string\":\"x2\"},"
                                + "{\"old_string\":\"y\",\"new_string\":\"y2\"}]}"),
                        "x y"));
        assertEquals("new", ClaudeEdits.after("Write", m.readTree("{\"content\":\"new\"}"), null));
        assertNull(ClaudeEdits.after("NotebookEdit", m.readTree("{}"), "{}"));
    }

    @Test
    void theEffortLevelsAreNamedInTheUsersLanguage() {
        assertEquals(List.of("low", "medium", "high", "xhigh", "max"), ClaudeCli.EFFORTS);
        for (String level : ClaudeCli.EFFORTS) {
            assertFalse(ClaudeCli.effortTitle(level).startsWith("agent."), level);
        }
        assertEquals("ultra", ClaudeCli.effortTitle("ultra"), "a level a later CLI adds is shown as it is");
    }

    @Test
    void anAiActionRunsOnceWithNothingToActWith() {
        List<String> argv = ClaudeCli.actionCommand(
                p("", "bin", "claude"), List.of("--settings", "s.json"), "opus", "sys.txt", false);

        assertEquals(List.of(p("", "bin", "claude").toString(), "--settings", "s.json", "-p"), argv.subList(0, 4));
        assertTrue(argv.contains("--tools="), "no built-in tool, as one non-empty argument");
        // No AskUserQuestion either: an action has no transcript to show a question card in (G2).
        assertFalse(argv.stream().anyMatch(a -> a.startsWith("--tools=") && a.length() > "--tools=".length()));
        assertFalse(argv.contains(""), "no empty argument (AI-2)");
        assertTrue(argv.contains("--strict-mcp-config"));
        assertTrue(argv.contains("--no-session-persistence"));
        assertEquals("plan", argv.get(argv.indexOf("--permission-mode") + 1));
        assertEquals("sys.txt", argv.get(argv.indexOf("--system-prompt-file") + 1));
        assertEquals("opus", argv.get(argv.indexOf("--model") + 1));
        assertFalse(
                ClaudeCli.actionCommand(p("claude"), List.of(), " ", "f", false).contains("--model"));
    }

    /**
     * The command line Windows gets for {@code argv}, quoted as the JDK does: an argument with a space or a tab, or an
     * empty one, goes in quotes.
     */
    private static String windowsCommandLine(List<String> argv) {
        StringBuilder line = new StringBuilder();
        for (String a : argv) {
            if (!line.isEmpty()) {
                line.append(' ');
            }
            line.append(a.isEmpty() || a.contains(" ") || a.contains("\t") ? "\"" + a + "\"" : a);
        }
        return line.toString();
    }

    @Test
    void aSpacedWindowsBatchShimKeepsItsQuotesThroughCmd() {
        // AI-2: `cmd /c` keeps the quotes only when the line has exactly two (around the program); with more it
        // strips the first and the last, and runs C:\Users\John
        String exe = "C:\\Users\\John Smith\\AppData\\Roaming\\npm\\claude.cmd";
        List<String> argv = ClaudeCli.actionCommand(Path.of(exe), List.of(), "sonnet", "system-prompt.txt", true);

        String line = windowsCommandLine(argv);
        assertEquals(List.of("cmd.exe", "/c", exe), argv.subList(0, 3));
        assertEquals(2, line.chars().filter(c -> c == '"').count(), line);
        assertTrue(line.startsWith("cmd.exe /c \"" + exe + "\" -p "), line);
    }

    @Test
    void anActionRunsWithoutTheUsersCustomizations() {
        Map<String, String> env = new HashMap<>(Map.of("PATH", "/bin", "ANTHROPIC_API_KEY", "k"));
        ClaudeCli.isolate(env);
        assertEquals("1", env.get("CLAUDE_CODE_SAFE_MODE"), "AI-4: no hooks, plugins, CLAUDE.md or memory");
        assertFalse(env.containsKey("ANTHROPIC_API_KEY"), "still scrubbed: the user's own sign-in");
        assertEquals("/bin", env.get("PATH"));
    }

    @Test
    void aWindowsBatchShimRunsThroughCmd() {
        List<String> argv = ClaudeCli.actionCommand(Path.of("claude.cmd"), List.of(), "", "f", true);

        assertEquals(List.of("cmd.exe", "/c", "claude.cmd", "-p"), argv.subList(0, 4));
    }

    @Test
    void aRewindResumesAtAMessageAndAForkCopiesAnotherSession() {
        Path bin = Path.of("claude");
        String fresh = String.join(
                " ",
                ClaudeCli.command(
                        bin,
                        List.of(),
                        new ClaudeCli.Launch("s", false, ClaudeCli.Mode.ASK, "", null, null, false, null, null, null),
                        false));
        assertTrue(fresh.contains("--replay-user-messages"), "each prompt comes back with its uuid: " + fresh);
        assertFalse(fresh.contains("--resume"), fresh);

        String rewound = String.join(
                " ",
                ClaudeCli.command(
                        bin,
                        List.of(),
                        new ClaudeCli.Launch("s", true, ClaudeCli.Mode.ASK, "", null, null, false, null, "m-1", null),
                        false));
        assertTrue(rewound.contains("--resume s --resume-session-at m-1"), rewound);
        assertFalse(rewound.contains("--resume-drops-turn"), "a rewind may drop several turns: " + rewound);

        String fork = String.join(
                " ",
                ClaudeCli.command(
                        bin,
                        List.of(),
                        new ClaudeCli.Launch("c", false, ClaudeCli.Mode.ASK, "", null, null, false, null, null, "p"),
                        false));
        assertTrue(fork.contains("--resume p --fork-session --session-id c"), fork);

        String forkAt = String.join(
                " ",
                ClaudeCli.command(
                        bin,
                        List.of(),
                        new ClaudeCli.Launch("c", false, ClaudeCli.Mode.ASK, "", null, null, false, null, "m-2", "p"),
                        false));
        assertTrue(forkAt.contains("--resume p --resume-session-at m-2 --fork-session --session-id c"), forkAt);
    }
}
