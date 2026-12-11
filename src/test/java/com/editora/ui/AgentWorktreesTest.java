package com.editora.ui;

import java.nio.file.Path;
import java.time.LocalDate;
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
        assertEquals("chat", AgentWorktrees.name("   "));
        assertEquals("x".repeat(AgentWorktrees.AUTO_CHARS), AgentWorktrees.name("x".repeat(100)), "one long word: cut");
    }

    @Test
    void aNameIsCutAtALengthAndEndsOnNoStopWordOrMarker() {
        // Regression (ADE UI/UX review 2026-12-11, V11): a word count cut mid-phrase and kept the prompt's markers.
        assertEquals("trim-the-spaces", AgentWorktrees.name("Trim the spaces in the"));
        assertEquals(
                "trim-the-spaces-in-the-lines",
                AgentWorktrees.name("Trim the spaces in the lines of the file, then test it"),
                "a length, not five words; the trailing \"of\" goes");
        assertEquals("plan-the-cart-work", AgentWorktrees.name("Plan the cart work #planask"));
        assertEquals("fix-the-parser", AgentWorktrees.name("Fix the parser #echo"));
        assertEquals("chat", AgentWorktrees.name("#planask"), "only markers: as a blank prompt");
        assertEquals("corrige-el-error", AgentWorktrees.name("Corrige el error de la"));
        for (String task : List.of(
                "Trim the spaces in the lines of the file, then test it",
                "Add a cache for lookups in the index, please",
                "a b c d e f g h i j k l m n o p q r s t u v w x y z")) {
            String name = AgentWorktrees.name(task);
            assertTrue(name.length() <= AgentWorktrees.AUTO_CHARS, name);
            assertFalse(name.endsWith("-"), name);
        }
        assertEquals("a", AgentWorktrees.name("a the of"), "all stop words: the first stays");
    }

    @Test
    void aNonLatinTaskIsNamedByTheDateAndAShortIdNotChat() {
        // Regression (ADE UI/UX review 2026-12-11, W11): Russian, Chinese and Hindi prompts all named agent/chat.
        LocalDate day = LocalDate.of(2026, 12, 11);
        String ru = AgentWorktrees.name("Исправь ошибку в парсере", day);
        String zh = AgentWorktrees.name("修复解析器中的错误", day);
        String hi = AgentWorktrees.name("पार्सर की त्रुटि ठीक करें", day);
        for (String name : List.of(ru, zh, hi)) {
            assertTrue(name.matches("2026-12-11-[0-9a-f]{4}"), name);
        }
        assertEquals(3, Set.of(ru, zh, hi).size(), "three prompts, three names");
        assertEquals(ru, AgentWorktrees.name("Исправь ошибку в парсере", day), "the same prompt, the same name");
        assertEquals(
                "npe", AgentWorktrees.name("Исправь NPE в парсере", day), "ASCII words are kept when there are some");
        assertEquals(ru, AgentWorktrees.typed(ru, day), "a date name read back is the same name");
    }

    @Test
    void aTypedNameKeepsItsWordsAndANameReadBackIsUnchanged() {
        LocalDate day = LocalDate.of(2026, 12, 11);
        assertEquals("my-fix-for-the", AgentWorktrees.typed(" My fix for the ", day), "the user's words stay");
        assertTrue(AgentWorktrees.typed("ветка", day).startsWith("2026-12-11-"));
        assertEquals("chat", AgentWorktrees.typed("", day));
        for (String old : List.of("trim-the-spaces-in-the", "plan-the-cart-work-planask", "fix-the-parser-s-npe")) {
            assertEquals(old, AgentWorktrees.typed(old, day), "an existing branch's folder is found again");
        }
        assertEquals(
                Path.of("/work/shop-agent-trim-the-spaces-in-the").toAbsolutePath(),
                AgentWorktrees.placeNamed(root, "trim-the-spaces-in-the", p -> false)
                        .folder());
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
