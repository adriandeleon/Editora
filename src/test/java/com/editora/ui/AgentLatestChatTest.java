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

    /**
     * Regression: the session catalog keeps a chat that ran in a private folder with no folder (""), and
     * {@code Path.of("")} is the current directory. A project opened there must not take such a chat for its own:
     * not as the one {@code --resume} reopens, nor in its Chats list.
     */
    @Test
    void aChatWithNoFolderIsNoProjectsChat() {
        Path here = Path.of("").toAbsolutePath();
        List<AgentSessionHistory.Entry> history =
                List.of(entry("private", "", 300), entry("mine", here.toString(), 100));
        assertEquals("mine", AgentCoordinator.latestFor(history, here).sessionId());
        assertEquals(
                List.of("mine"),
                AgentCoordinator.chatsFor(history, here).stream()
                        .map(AgentSessionHistory.Entry::sessionId)
                        .toList());
        assertNull(AgentCoordinator.folderOf(entry("private", "", 300)));
        assertEquals(
                2,
                AgentCoordinator.chatsFor(history, null).size(),
                "a window with no project lists every chat, as before");
    }
}
