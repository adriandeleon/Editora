package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.editora.config.AgentSessionHistory;
import com.editora.git.GitWorktrees;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Worktree chats' pure parts: names, places, which worktrees are agent chats, and how a row reads. */
class AgentWorktreesTest {

    private final Path root = Path.of("/work/shop").toAbsolutePath();

    @Test
    void aTasksNameIsItsFirstWordsAsABranchName() {
        assertEquals("fix-the-parser-s-npe", AgentWorktrees.name("Fix the parser's NPE!"));
        assertEquals("add-a-cache-for-lookups", AgentWorktrees.name("Add a cache for lookups in the index, please"));
        assertEquals("migrer-l-ecran", AgentWorktrees.name("Migrer l’écran"), "accents dropped");
        assertEquals("chat", AgentWorktrees.name("¿¡ !?"));
        assertTrue(AgentWorktrees.name("x".repeat(100)).length() <= AgentWorktrees.NAME_CHARS + 60);
    }

    @Test
    void thePlaceIsBesideTheRepositoryOnAnAgentBranchAndNeverTaken() {
        AgentWorktrees.Place first = AgentWorktrees.place(root, "Fix the parser", p -> false);
        assertEquals("agent/fix-the-parser", first.branch());
        assertEquals(root.getParent().resolve("shop-agent-fix-the-parser"), first.folder());
        AgentWorktrees.Place next =
                AgentWorktrees.place(root, "Fix the parser", p -> p.name().equals("fix-the-parser"));
        assertEquals("agent/fix-the-parser-2", next.branch());
        assertEquals(root.getParent().resolve("shop-agent-fix-the-parser-2"), next.folder());
    }

    @Test
    void onlyLinkedWorktreesOnAgentBranchesAreChats() {
        assertTrue(AgentWorktrees.isAgentBranch("agent/x"));
        assertFalse(AgentWorktrees.isAgentBranch("agent/"));
        assertFalse(AgentWorktrees.isAgentBranch("feature/agent"));
        String wt = root.getParent().resolve("shop-agent-x").toString();
        Map<Path, GitWorktrees.Worktree> trees = AgentCoordinator.agentWorktrees(List.of(
                new GitWorktrees.Worktree(root.toString(), "h", "main", true, false, false, false, false),
                new GitWorktrees.Worktree(wt, "h", "agent/x", false, false, false, false, false),
                new GitWorktrees.Worktree("/work/other", "h", "topic", false, false, false, false, false)));
        assertEquals(Set.of(Path.of(wt)), trees.keySet());

        List<AgentSessionHistory.Entry> history = List.of(
                new AgentSessionHistory.Entry("a", root.toString(), "Here", 1, "editora"),
                new AgentSessionHistory.Entry("b", wt, "In its worktree", 2, "editora"),
                new AgentSessionHistory.Entry("c", "/work/other", "Elsewhere", 3, "claude"));
        assertEquals(
                List.of("a", "b"),
                AgentCoordinator.chatsFor(history, root, trees.keySet()).stream()
                        .map(AgentSessionHistory.Entry::sessionId)
                        .toList());
    }

    @Test
    void aWorktreeChatsRowSaysItsBranchAndWhatItIsDoing() {
        assertEquals("⎇ agent/x · 2 min", AgentCoordinator.worktreeDetail("agent/x", null, "2 min"));
        assertEquals(
                "⎇ agent/x · " + tr("agent.chats.working"),
                AgentCoordinator.worktreeDetail("agent/x", AgentActivity.State.WORKING, "2 min"));
        assertEquals(
                "⎇ agent/x · " + tr("agent.chats.waiting"),
                AgentCoordinator.worktreeDetail("agent/x", AgentActivity.State.NEEDS_YOU, "2 min"));
    }
}
