package com.editora.ui;

import java.util.List;

import com.editora.agent.AcpAgentRegistry.AgentDef;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A chat whose agent does not start says what to do: Claude Code on its default command names the npm package of its
 * adapter, so someone with only the deprecated {@code claude-code-acp} learns what to install now that Editora no longer
 * runs it in its place; a command of your own is named as it is.
 */
class AgentSessionStartFailureTest {

    @Test
    void claudeCodeOnItsDefaultCommandSaysWhichPackageToInstall() {
        assertEquals(
                tr("status.ai.claudeSetup"), AgentSession.startFailure(AgentDef.CLAUDE, List.of("claude-agent-acp")));
    }

    @Test
    void aCommandOfYourOwnIsNamed() {
        assertEquals(
                tr("status.agent.startFailed", "/opt/bin/claude-code-acp"),
                AgentSession.startFailure(AgentDef.CLAUDE, List.of("/opt/bin/claude-code-acp", "--verbose")));
        assertEquals(
                tr("status.agent.startFailed", "gemini"),
                AgentSession.startFailure(AgentDef.GEMINI, List.of("gemini", "--acp")));
    }

    @Test
    void codexAlwaysExplainsItsSetup() {
        assertEquals(tr("status.ai.codexSetup"), AgentSession.startFailure(AgentDef.CODEX, List.of("codex-acp")));
    }
}
