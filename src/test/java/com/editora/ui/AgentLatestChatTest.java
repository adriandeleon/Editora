package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import com.editora.config.AgentSessionHistory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** {@code --resume}: the project's most recent chat, whichever agent ran it. */
class AgentLatestChatTest {

    private static AgentSessionHistory.Entry entry(String id, String cwd, long at) {
        return new AgentSessionHistory.Entry(id, cwd, "t", at, "editora");
    }

    @Test
    void theNewestChatInTheProjectIsPicked() {
        Path root = Path.of("/work/p").toAbsolutePath();
        List<AgentSessionHistory.Entry> history = List.of(
                entry("other", Path.of("/work/q").toAbsolutePath().toString(), 300),
                entry("old", root.toString(), 100),
                entry("new", root.resolve(".").toString(), 200));
        assertEquals("new", AgentCoordinator.latestFor(history, root).sessionId());
        assertNull(AgentCoordinator.latestFor(history, Path.of("/nowhere").toAbsolutePath()));
        assertNull(AgentCoordinator.latestFor(history, null));
    }
}
