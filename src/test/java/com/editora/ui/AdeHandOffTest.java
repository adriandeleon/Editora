package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static com.editora.ui.AdeWaysBackTest.git;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand off's git half (docs/ade-worktrees.md, "Hand off") against real repositories: to a worktree with the project's
 * uncommitted changes, which leave the project and leave no stash entry behind; back to the project folder with the
 * worktree's commits and uncommitted files as unstaged changes; and the refusals — a project folder with uncommitted
 * files, a conflict with what the project has now, a project already on an agent branch — with nothing changed.
 */
class AdeHandOffTest {

    private static final AdeWorktrees.Git GIT = AdeWorktrees.SYSTEM;

    private static Path repo(Path dir) throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "one\ntwo\n", StandardCharsets.UTF_8);
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "first");
        return repo;
    }

    @Test
    void toAWorktreeTakesTheUncommittedChangesAndLeavesNoStash(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        git(repo, "stash", "list"); // the stack starts empty
        Files.writeString(repo.resolve("a.txt"), "one\nTWO\n");
        Files.writeString(repo.resolve("new.txt"), "new\n");

        AdeHandOff.ToWorktree plan = AdeHandOff.planToWorktree(GIT, repo, "Fix the parser");
        assertNull(plan.refusal(), plan.refusal());
        assertEquals("agent/fix-the-parser", plan.place().branch());
        assertEquals("main", plan.base());
        assertEquals(List.of("a.txt", "new.txt"), plan.moving());

        AdeHandOff.Moved moved =
                AdeHandOff.toWorktree(GIT, repo, "Fix the parser", plan.place().name());
        assertTrue(moved.ok(), moved.detail());
        assertEquals(2, moved.files());
        Path tree = moved.folder();
        assertNotNull(tree);
        assertEquals("one\nTWO\n", Files.readString(tree.resolve("a.txt")));
        assertEquals("new\n", Files.readString(tree.resolve("new.txt")));
        assertEquals(
                "agent/fix-the-parser", git(tree, "branch", "--show-current").strip());
        assertEquals("", git(repo, "status", "--porcelain").strip(), "the changes left the project");
        assertEquals("", git(repo, "stash", "list").strip(), "no stash entry is left behind");
        assertEquals("main", git(repo, "branch", "--show-current").strip());
    }

    @Test
    void aProjectOnAnAgentBranchIsAlreadyHandedOff(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        git(repo, "switch", "-q", "-c", "agent/x");
        assertEquals(
                tr("status.agent.moveAlready", "agent/x"),
                AdeHandOff.planToWorktree(GIT, repo, "t").refusal());
        Path plain = Files.createDirectories(dir.resolve("plain"));
        assertEquals(
                tr("ade.worktree.notRepo", plain.toString()),
                AdeHandOff.planToWorktree(GIT, plain, "t").refusal());
    }

    @Test
    void backToTheProjectBringsCommitsAndUncommittedFilesAsUnstagedChanges(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        AdeWorktrees.Made made = AdeWorktrees.create(GIT, repo, "t", "t", null).made();
        assertNotNull(made);
        Path tree = made.folder();
        Files.writeString(tree.resolve("b.txt"), "b\n");
        git(tree, "add", ".");
        git(tree, "commit", "-q", "-m", "add b");
        Files.writeString(tree.resolve("a.txt"), "one\ntwo\nthree\n"); // uncommitted
        Files.writeString(tree.resolve("c.txt"), "c\n"); // new

        AdeHandOff.ToProject plan = AdeHandOff.planToProject(GIT, tree, "agent/t", repo);
        assertNull(plan.refusal(), plan.refusal());
        assertEquals(List.of("a.txt", "b.txt", "c.txt"), plan.files());

        AdeHandOff.Moved moved = AdeHandOff.toProject(GIT, tree, "agent/t", repo);
        assertTrue(moved.ok(), moved.detail());
        assertEquals(3, moved.files());
        assertEquals(repo, moved.folder());
        assertEquals("one\ntwo\nthree\n", Files.readString(repo.resolve("a.txt")));
        assertEquals("b\n", Files.readString(repo.resolve("b.txt")));
        assertEquals("c\n", Files.readString(repo.resolve("c.txt")));
        assertEquals("main", git(repo, "branch", "--show-current").strip(), "the project stays on its branch");
        assertEquals("", git(repo, "diff", "--cached", "--name-only").strip(), "nothing is staged");
        assertEquals(
                " M a.txt\n?? b.txt\n?? c.txt",
                git(repo, "status", "--porcelain").stripTrailing());
        // The worktree keeps everything: a hand off moves the chat, it does not empty the worktree.
        assertEquals("c\n", Files.readString(tree.resolve("c.txt")));
        assertEquals(" M a.txt\n?? c.txt", git(tree, "status", "--porcelain").stripTrailing());
    }

    @Test
    void aDirtyProjectFolderRefusesAndChangesNothing(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        AdeWorktrees.Made made = AdeWorktrees.create(GIT, repo, "t", "t", null).made();
        assertNotNull(made);
        Files.writeString(made.folder().resolve("b.txt"), "b\n");
        Files.writeString(repo.resolve("mine.txt"), "mine\n");

        String expected = tr("ade.handoff.projectDirty", repo.toRealPath().toString(), 1, "mine.txt");
        assertEquals(
                expected,
                AdeHandOff.planToProject(GIT, made.folder(), "agent/t", repo).refusal());
        AdeHandOff.Moved moved = AdeHandOff.toProject(GIT, made.folder(), "agent/t", repo);
        assertFalse(moved.ok());
        assertEquals(expected, moved.detail());
        assertFalse(Files.exists(repo.resolve("b.txt")));
        assertEquals("?? mine.txt", git(repo, "status", "--porcelain").stripTrailing());
    }

    @Test
    void aConflictWithWhatTheProjectHasNowRefuses(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        AdeWorktrees.Made made = AdeWorktrees.create(GIT, repo, "t", "t", null).made();
        assertNotNull(made);
        Files.writeString(made.folder().resolve("a.txt"), "one\nagent\n");
        Files.writeString(repo.resolve("a.txt"), "one\nbase\n");
        git(repo, "commit", "-q", "-am", "base edits a");

        AdeHandOff.ToProject plan = AdeHandOff.planToProject(GIT, made.folder(), "agent/t", repo);
        assertEquals(tr("ade.handoff.conflicts", "a.txt"), plan.refusal());
        assertFalse(AdeHandOff.toProject(GIT, made.folder(), "agent/t", repo).ok());
        assertEquals("one\nbase\n", Files.readString(repo.resolve("a.txt")));
        assertEquals("", git(repo, "status", "--porcelain").stripTrailing());
    }
}
