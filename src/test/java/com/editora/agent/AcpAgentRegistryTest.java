package com.editora.agent;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AcpAgentRegistryTest {

    @Test
    void allReturnsNineAgentsInOrder() {
        List<AcpAgentRegistry.AgentDef> all = AcpAgentRegistry.all();
        assertEquals(9, all.size());
        assertEquals(
                List.of(
                        "claude",
                        "claude-cli",
                        "gemini",
                        "copilot",
                        "codex",
                        "qwen",
                        "opencode",
                        "lmstudio",
                        "editora"),
                all.stream().map(AcpAgentRegistry.AgentDef::id).toList());
    }

    @Test
    void defaultCommandForEachAgent() {
        assertEquals("claude-agent-acp", AcpAgentRegistry.defaultCommandFor("claude"), "the adapter's new name");
        assertEquals("claude", AcpAgentRegistry.defaultCommandFor("claude-cli"));
        assertEquals("gemini --acp", AcpAgentRegistry.defaultCommandFor("gemini"));
        assertEquals("copilot --acp", AcpAgentRegistry.defaultCommandFor("copilot"));
        assertEquals("codex-acp", AcpAgentRegistry.defaultCommandFor("codex"));
        assertEquals("qwen --acp", AcpAgentRegistry.defaultCommandFor("qwen"));
        assertEquals("opencode acp", AcpAgentRegistry.defaultCommandFor("opencode"));
        assertEquals("opencode acp", AcpAgentRegistry.defaultCommandFor("lmstudio"));
        assertEquals("", AcpAgentRegistry.defaultCommandFor("unknown"));
    }

    /** Which programs are installed, by name, for {@link AcpAgentRegistry#launchCommand}. */
    private static java.util.function.Predicate<List<String>> installed(String... programs) {
        java.util.Set<String> there = java.util.Set.of(programs);
        return argv -> !argv.isEmpty() && there.contains(argv.get(0));
    }

    @Test
    void claudeCodeRunsItsOldAdapterOnlyWhenThatIsAllThereIs() {
        Map<String, String> none = Map.of();
        assertEquals(
                List.of("claude-agent-acp"),
                AcpAgentRegistry.launchCommand("claude", none, installed("claude-agent-acp", "claude-code-acp")),
                "both installed: the new one");
        assertEquals(
                List.of("claude-agent-acp"),
                AcpAgentRegistry.launchCommand("claude", none, installed()),
                "neither: the new one, so the error names what to install");
        assertEquals(
                List.of("claude-code-acp"),
                AcpAgentRegistry.launchCommand("claude", none, installed("claude-code-acp")),
                "only the old one: it still runs");
        assertTrue(AcpAgentRegistry.legacyOnly("claude", none, installed("claude-code-acp")));
        assertFalse(AcpAgentRegistry.legacyOnly("claude", none, installed("claude-agent-acp", "claude-code-acp")));

        Map<String, String> own = Map.of("claude", "/opt/bin/claude-code-acp --verbose");
        assertEquals(
                List.of("/opt/bin/claude-code-acp", "--verbose"),
                AcpAgentRegistry.launchCommand("claude", own, installed("claude-code-acp")),
                "your own command is kept as it is");
        assertFalse(AcpAgentRegistry.legacyOnly("claude", own, installed("claude-code-acp")));
    }

    @Test
    void otherAgentsHaveNoOldCommand() {
        java.util.function.Predicate<List<String>> never = argv -> {
            throw new AssertionError("no lookup for an agent with no old command: " + argv);
        };
        assertEquals(List.of("codex-acp"), AcpAgentRegistry.launchCommand("codex", Map.of(), never));
        assertEquals(List.of("gemini", "--acp"), AcpAgentRegistry.launchCommand("gemini", Map.of(), never));
        assertFalse(AcpAgentRegistry.legacyOnly("unknown", Map.of(), never), "an unknown id is not Claude Code");
    }

    @Test
    void commandForUsesOverrideElseDefault() {
        assertEquals(List.of("gemini", "--acp"), AcpAgentRegistry.commandFor("gemini", Map.of()));
        assertEquals(
                List.of("my-gemini", "--foo"),
                AcpAgentRegistry.commandFor("gemini", Map.of("gemini", "my-gemini --foo")));
        assertEquals(
                List.of("gemini", "--acp"), AcpAgentRegistry.commandFor("gemini", Map.of("gemini", "  "))); // blank
        assertTrue(AcpAgentRegistry.commandFor("unknown", Map.of()).isEmpty());
    }

    @Test
    void fromParsesBlankUnknownAndKnown() {
        assertEquals(AcpAgentRegistry.AgentDef.CLAUDE, AcpAgentRegistry.from(null));
        assertEquals(AcpAgentRegistry.AgentDef.CLAUDE, AcpAgentRegistry.from(""));
        assertEquals(AcpAgentRegistry.AgentDef.CLAUDE, AcpAgentRegistry.from("nope"));
        assertEquals(AcpAgentRegistry.AgentDef.GEMINI, AcpAgentRegistry.from("gemini"));
        assertEquals(AcpAgentRegistry.AgentDef.GEMINI, AcpAgentRegistry.from("GEMINI")); // case-insensitive
    }

    @Test
    void displayNameForFallsBackToId() {
        assertEquals("Codex CLI", AcpAgentRegistry.displayNameFor("codex"));
        assertEquals("mystery", AcpAgentRegistry.displayNameFor("mystery"));
        assertEquals("", AcpAgentRegistry.displayNameFor(null));
    }

    /** The Editora Agent runs inside the editor: no command, and the only agent that is in-process. */
    @Test
    void onlyTheEditoraAgentRunsInProcessAndItHasNoCommand() {
        assertEquals("", AcpAgentRegistry.defaultCommandFor("editora"));
        assertEquals(
                List.of("editora"),
                AcpAgentRegistry.all().stream()
                        .filter(AcpAgentRegistry.AgentDef::inProcess)
                        .map(AcpAgentRegistry.AgentDef::id)
                        .toList());
    }
}
