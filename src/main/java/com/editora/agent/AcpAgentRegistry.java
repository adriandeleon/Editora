package com.editora.agent;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.editora.process.ProgramArgs;

/**
 * The known ACP agent clients Editora can drive over stdio — id, human display name, and default launch
 * command — plus the pure resolution helpers the coordinator and Settings use. The agent-side analog of
 * {@code lsp.LspServerRegistry} (which is language-server-centric): here there are no root markers or
 * language ids, because exactly ONE ACP agent is active at a time (unlike LSP, where every configured
 * server can run concurrently for its own languages). Every agent launches the same way — a tokenized
 * argv spawned via {@code ProcessRunner}, speaking ACP over stdio — so adding one is a single enum row.
 *
 * <p>All methods are static + pure (no process launch, no I/O), so they're directly unit-tested. The
 * command overrides map ({@code id -> user command}) comes from {@code Settings} (per-agent fields).
 */
public final class AcpAgentRegistry {

    /** A known ACP agent: its stable id, display name, and default stdio launch command. */
    public enum AgentDef {
        /**
         * Claude Code's ACP adapter, {@code claude-agent-acp} (npm {@value #CLAUDE_PACKAGE}). Its old name,
         * {@code claude-code-acp}, gets no updates; it still runs when it is the only one installed
         * ({@link #launchCommand}).
         */
        CLAUDE("claude", "Claude Code", "claude-agent-acp"),
        /**
         * The official {@code claude} program driven over stream-json ({@code com.editora.claudecli}): it runs inside the
         * editor like the Editora Agent, and its command is the program's, which the CLI's own sign-in bills.
         */
        CLAUDE_CLI("claude-cli", "Claude Code CLI (your Claude plan)", "claude"),
        GEMINI("gemini", "Gemini CLI", "gemini --acp"),
        COPILOT("copilot", "GitHub Copilot CLI", "copilot --acp"),
        CODEX("codex", "Codex CLI", "codex-acp"),
        QWEN("qwen", "Qwen Code", "qwen --acp"),
        OPENCODE("opencode", "OpenCode", "opencode acp"),
        LMSTUDIO("lmstudio", "LM Studio / Bionic (OpenCode)", "opencode acp"),
        /** Editora's own agent: it runs inside the editor ({@link InProcessAcpTransport}), so it has no command. */
        EDITORA("editora", "Editora Agent", "");

        private final String id;
        private final String displayName;
        private final String defaultCommand;

        AgentDef(String id, String displayName, String defaultCommand) {
            this.id = id;
            this.displayName = displayName;
            this.defaultCommand = defaultCommand;
        }

        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }

        public String defaultCommand() {
            return defaultCommand;
        }

        /** The command the agent's default had before a rename, still run when only it is installed; blank: none. */
        public String legacyCommand() {
            return this == CLAUDE ? "claude-code-acp" : "";
        }

        /** Whether the agent is Editora's own, which runs inside the editor rather than as a command. */
        public boolean inProcess() {
            return this == EDITORA;
        }

        /**
         * Whether the agent is the Claude Code CLI behind Editora's own ACP adapter: its command is the {@code claude}
         * program, not an ACP server.
         */
        public boolean claudeCli() {
            return this == CLAUDE_CLI;
        }
    }

    /** The npm package of Claude Code's ACP adapter (the {@code @zed-industries} ones are deprecated). */
    public static final String CLAUDE_PACKAGE = "@agentclientprotocol/claude-agent-acp";

    private AcpAgentRegistry() {}

    /** The known agents in display order (Settings combo + per-client override rows). Pure. */
    public static List<AgentDef> all() {
        return List.of(AgentDef.values());
    }

    /** The agent for {@code id} — blank/unknown falls back to {@link AgentDef#CLAUDE} (the pre-feature
     *  default, mirroring {@code AiProvider.from}). Never null. */
    public static AgentDef from(String id) {
        if (id != null && !id.isBlank()) {
            String key = id.strip();
            for (AgentDef d : AgentDef.values()) {
                if (d.id.equalsIgnoreCase(key)) {
                    return d;
                }
            }
        }
        return AgentDef.CLAUDE;
    }

    /** The default command for an agent id (blank if unknown). Mirrors {@code LspServerRegistry.defaultCommandFor}. */
    public static String defaultCommandFor(String id) {
        for (AgentDef d : AgentDef.values()) {
            if (d.id.equals(id)) {
                return d.defaultCommand;
            }
        }
        return "";
    }

    /** The display name for an agent id (falls back to the bare id if unknown, mirroring
     *  {@code AgentCoordinator.modelDisplayName}). Pure. */
    public static String displayNameFor(String id) {
        for (AgentDef d : AgentDef.values()) {
            if (d.id.equals(id)) {
                return d.displayName;
            }
        }
        return id == null ? "" : id;
    }

    /**
     * The tokenized argv for {@code id}: its override from {@code overrides} (id -> command) when set,
     * else its registry default. Empty list only for a fully-unknown id with no override. Mirrors
     * {@code LspServerRegistry.commandFor}; tokenized with {@code ProgramArgs.tokenize} (quote-aware).
     */
    public static List<String> commandFor(String id, Map<String, String> overrides) {
        String configured = overrides == null ? null : overrides.get(id);
        String def = defaultCommandFor(id);
        String cmd = configured == null || configured.isBlank() ? def : configured;
        return cmd.isBlank() ? List.of() : ProgramArgs.commandLine(cmd);
    }

    /**
     * The argv to run for {@code id}: {@link #commandFor}, except that with no override, when the default's program
     * is not installed and the agent's {@linkplain AgentDef#legacyCommand old one} is, the old one (Claude Code's
     * adapter before its rename: nobody's setup stops working on an update). {@code installed} says whether an argv's
     * program is there; it is asked only for an agent with an old command. Off the FX thread.
     */
    public static List<String> launchCommand(
            String id, Map<String, String> overrides, Predicate<List<String>> installed) {
        return legacyOnly(id, overrides, installed)
                ? ProgramArgs.commandLine(from(id).legacyCommand())
                : commandFor(id, overrides);
    }

    /**
     * Whether {@code id} runs its old command ({@link #launchCommand}): no override, the default not installed, the
     * old one installed. Then a hint names the new one. Off the FX thread.
     */
    public static boolean legacyOnly(String id, Map<String, String> overrides, Predicate<List<String>> installed) {
        AgentDef def = from(id);
        String configured = overrides == null ? null : overrides.get(id);
        if (!def.id.equals(id) || def.legacyCommand().isBlank() || (configured != null && !configured.isBlank())) {
            return false;
        }
        return !installed.test(ProgramArgs.commandLine(def.defaultCommand))
                && installed.test(ProgramArgs.commandLine(def.legacyCommand()));
    }
}
