package com.editora.agent;

import java.nio.file.Path;

import com.editora.claudecli.ClaudeStream;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a session's limits say of a read (C11), and that Claude Code is asked of each only where they can. */
class AgentLimitsTest {

    private static final Path FILE = Path.of("keys.env");

    @BeforeEach
    @AfterEach
    void clear() {
        AgentLimits.clear();
    }

    @Test
    void aLimitOnToolsRefusesNoRead() {
        AgentLimits.hold("s", (tool, file) -> "Refused.");
        assertNull(AgentLimits.readRefusal("s", FILE));
        AgentLimits.hold("s", new AgentLimits.Rule() {
            @Override
            public String refusal(AgentLimits.Tool tool, Path file) {
                return null;
            }

            @Override
            public String readRefusal(Path file) {
                return "Left out.";
            }
        });
        assertEquals("Left out.", AgentLimits.readRefusal("s", FILE));
        assertNull(AgentLimits.readRefusal("another", FILE));
        assertNull(AgentLimits.readRefusal(null, FILE));
    }

    @Test
    void claudeCodesReadsAreAskedAboutOnlyWhereOneCanBeRefused() {
        ObjectMapper m = new ObjectMapper();
        assertFalse(AgentLimits.readsHeld());
        assertFalse(ClaudeStream.initialize(m).toString().contains(ClaudeStream.READ_HOOK), "objectives are off");
        AgentLimits.holdReads();
        assertTrue(ClaudeStream.initialize(m).toString().contains(ClaudeStream.READ_HOOK));
    }
}
