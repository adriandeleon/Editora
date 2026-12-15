package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The local ways back from a session's worktree (docs/ade-worktrees.md, "Ways back") against real repositories: a
 * merge commit and a squash into the base, a cherry-pick, a push to a temporary bare remote; uncommitted files
 * committed first; and each refusal — a conflict, an uncommitted file in the base's checkout that the result changes,
 * nothing to bring back — leaving the base, its checkout and the worktree as they were, with no merge half made.
 */
class AdeWaysBackTest {

    private static final AdeWorktrees.Git GIT = AdeWorktrees.SYSTEM;

    /** A repository on {@code main} with one commit, and a session worktree on {@code agent/task} from it. */
    private record Setup(Path repo, Path tree) {}

    private static Setup setup(Path dir) throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        identity(repo);
        Files.writeString(repo.resolve("a.txt"), "one\ntwo\nthree\n", StandardCharsets.UTF_8);
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "first");
        AdeWorktrees.Made made =
                AdeWorktrees.create(GIT, repo, "task", "task", null).made();
        assertNotNull(made);
        return new Setup(repo, made.folder());
    }

    private static void identity(Path repo) throws Exception {
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
    }

    private static void commitIn(Path at, String file, String text, String message) throws Exception {
        Files.writeString(at.resolve(file), text, StandardCharsets.UTF_8);
        git(at, "add", ".");
        git(at, "commit", "-q", "-m", message);
    }

    @Test
    void aMergeIntoAnUncheckedOutBaseMakesAMergeCommitAndMovesOnlyTheRef(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        git(s.repo(), "switch", "-q", "-c", "other"); // the base is checked out nowhere
        commitIn(s.tree(), "b.txt", "b\n", "add b");
        commitIn(s.tree(), "c.txt", "c\n", "add c");

        AdeWaysBack.Plan plan = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.tree(), "agent/task", "main");
        assertNull(plan.refusal(), plan.refusal());
        assertEquals(
                List.of("add b", "add c"),
                plan.commits().stream().map(AdeWaysBack.Commit::subject).toList());
        assertEquals(List.of("b.txt", "c.txt"), plan.files());
        assertNull(plan.baseCheckout(), "main is checked out nowhere");

        AdeWaysBack.Done done = AdeWaysBack.land(GIT, plan, SessionRecord.WayBack.MERGE, "Add b and c");
        assertTrue(done.ok(), done.detail());
        assertEquals(git(s.repo(), "rev-parse", "main").strip(), done.baseHead());
        assertEquals(git(s.tree(), "rev-parse", "HEAD").strip(), done.branchHead());
        assertEquals(
                "Merge branch 'agent/task' into main",
                git(s.repo(), "log", "-1", "--format=%s", "main").strip());
        assertEquals(
                2, git(s.repo(), "log", "-1", "--format=%P", "main").strip().split(" ").length, "two parents");
        assertEquals("b\n", git(s.repo(), "show", "main:b.txt"));
        assertEquals("other", git(s.repo(), "branch", "--show-current").strip(), "the project's checkout is untouched");
        assertFalse(Files.exists(s.repo().resolve("b.txt")));
    }

    @Test
    void aSquashIntoTheCheckedOutBaseMovesItsFolderToo(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        commitIn(s.tree(), "b.txt", "b\n", "add b");
        commitIn(s.tree(), "c.txt", "c\n", "add c");
        Files.writeString(s.repo().resolve("notes.txt"), "mine\n"); // an untracked file the squash does not touch

        AdeWaysBack.Plan plan = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.tree(), "agent/task", "main");
        assertNull(plan.refusal(), plan.refusal());
        assertEquals(s.repo().toRealPath(), plan.baseCheckout().toRealPath());
        assertEquals(List.of("notes.txt"), plan.baseDirty());

        AdeWaysBack.Done done = AdeWaysBack.land(GIT, plan, SessionRecord.WayBack.SQUASH, "Add b and c");
        assertTrue(done.ok(), done.detail());
        assertEquals(1, done.landed());
        assertEquals(
                1, git(s.repo(), "log", "-1", "--format=%P", "main").strip().split(" ").length, "one parent");
        assertEquals(
                "Add b and c\n\n* add b\n* add c",
                git(s.repo(), "log", "-1", "--format=%B", "main").strip());
        assertEquals("b\n", Files.readString(s.repo().resolve("b.txt")), "the checkout moved with its branch");
        assertEquals("mine\n", Files.readString(s.repo().resolve("notes.txt")));
        assertEquals("?? notes.txt", git(s.repo(), "status", "--porcelain").strip());
    }

    @Test
    void uncommittedFilesInTheWorktreeAreCommittedFirstAsTheTitle(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        Files.writeString(s.tree().resolve("new.txt"), "new\n");

        AdeWaysBack.Plan plan = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.tree(), "agent/task", "main");
        assertNull(plan.refusal(), plan.refusal());
        assertEquals(List.of("new.txt"), plan.uncommitted());
        assertTrue(plan.commits().isEmpty());

        AdeWaysBack.Done done = AdeWaysBack.land(GIT, plan, SessionRecord.WayBack.MERGE, "Add a new file");
        assertTrue(done.ok(), done.detail());
        assertTrue(done.committedFirst());
        assertEquals(
                "Add a new file",
                git(s.tree(), "log", "-1", "--format=%s", "agent/task").strip());
        assertEquals("", git(s.tree(), "status", "--porcelain").strip());
        assertEquals("new\n", Files.readString(s.repo().resolve("new.txt")));
    }

    @Test
    void aCherryPickCopiesEachCommitWithItsAuthor(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        commitIn(s.repo(), "base.txt", "base\n", "the base moved on");
        git(
                s.tree(),
                "-c",
                "user.name=Agent",
                "-c",
                "user.email=agent@example.invalid",
                "commit",
                "-q",
                "--allow-empty",
                "-m",
                "nothing");
        Files.writeString(s.tree().resolve("b.txt"), "b\n");
        git(s.tree(), "add", ".");
        git(s.tree(), "-c", "user.name=Agent", "-c", "user.email=agent@example.invalid", "commit", "-q", "-m", "add b");

        AdeWaysBack.Plan plan = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.CHERRY_PICK, s.tree(), "agent/task", "main");
        assertNull(plan.refusal(), plan.refusal());
        AdeWaysBack.Done done = AdeWaysBack.land(GIT, plan, SessionRecord.WayBack.MERGE, "title");
        assertTrue(done.ok(), done.detail());
        assertEquals(1, done.landed(), "the empty commit is skipped, as git cherry-pick skips it");
        assertEquals("add b", git(s.repo(), "log", "-1", "--format=%s", "main").strip());
        assertEquals("Agent", git(s.repo(), "log", "-1", "--format=%an", "main").strip());
        assertEquals(
                "Editora Test",
                git(s.repo(), "log", "-1", "--format=%cn", "main").strip());
        assertEquals(
                "the base moved on",
                git(s.repo(), "log", "-1", "--format=%s", "main~1").strip());
        assertEquals("b\n", Files.readString(s.repo().resolve("b.txt")));
    }

    @Test
    void aConflictRefusesAndLeavesTheBaseItsCheckoutAndTheWorktreeAlone(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        commitIn(s.repo(), "a.txt", "one\nTWO (base)\nthree\n", "base edits a");
        commitIn(s.tree(), "a.txt", "one\nTWO (agent)\nthree\n", "agent edits a");
        String mainBefore = git(s.repo(), "rev-parse", "main").strip();
        String treeBefore = git(s.tree(), "rev-parse", "HEAD").strip();

        for (AdeWaysBack.Kind kind : List.of(AdeWaysBack.Kind.MERGE, AdeWaysBack.Kind.CHERRY_PICK)) {
            AdeWaysBack.Plan plan = AdeWaysBack.plan(GIT, kind, s.tree(), "agent/task", "main");
            assertNotNull(plan.refusal(), kind + " refused");
            assertTrue(plan.refusal().contains("a.txt"), plan.refusal());
            // Landing works it out again and refuses again: nothing moved, and no merge is left half made.
            AdeWaysBack.Done done = AdeWaysBack.land(GIT, plan, SessionRecord.WayBack.MERGE, "t");
            assertFalse(done.ok());
        }
        assertEquals(mainBefore, git(s.repo(), "rev-parse", "main").strip());
        assertEquals(treeBefore, git(s.tree(), "rev-parse", "HEAD").strip());
        assertEquals("", git(s.repo(), "status", "--porcelain").strip());
        assertFalse(Files.exists(gitDir(s.repo()).resolve("MERGE_HEAD")));
        assertFalse(Files.exists(gitDir(s.repo()).resolve("CHERRY_PICK_HEAD")));
        assertEquals("one\nTWO (base)\nthree\n", Files.readString(s.repo().resolve("a.txt")));
    }

    @Test
    void aDirtyBaseCheckoutThatTheMergeWouldTouchRefuses(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        commitIn(s.tree(), "a.txt", "one\ntwo\nthree\nfour\n", "agent edits a");
        Files.writeString(s.repo().resolve("a.txt"), "mine\n"); // uncommitted, where main is checked out
        String mainBefore = git(s.repo(), "rev-parse", "main").strip();

        AdeWaysBack.Plan plan = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.tree(), "agent/task", "main");
        assertEquals(tr("ade.back.baseDirty", "main", plan.baseCheckout().toString(), "a.txt"), plan.refusal());
        assertEquals(List.of("a.txt"), plan.baseDirty());
        // Even past the plan, git's own --ff-only check keeps the file: the base does not move.
        assertFalse(
                AdeWaysBack.land(GIT, plan, SessionRecord.WayBack.MERGE, "t").ok());
        assertEquals(mainBefore, git(s.repo(), "rev-parse", "main").strip());
        assertEquals("mine\n", Files.readString(s.repo().resolve("a.txt")));
    }

    @Test
    void nothingToBringBackAndAnAlreadyMergedBranchRefuse(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        AdeWaysBack.Plan none = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.tree(), "agent/task", "main");
        assertEquals(tr("ade.back.nothing", "agent/task", "main"), none.refusal());

        commitIn(s.tree(), "b.txt", "b\n", "add b");
        assertTrue(AdeWaysBack.land(
                        GIT,
                        AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.tree(), "agent/task", "main"),
                        SessionRecord.WayBack.MERGE,
                        "t")
                .ok());
        AdeWaysBack.Plan again = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.tree(), "agent/task", "main");
        assertEquals(tr("ade.back.nothing", "agent/task", "main"), again.refusal(), "merged: nothing left");

        AdeWaysBack.Plan noBase = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.tree(), "agent/task", "gone");
        assertEquals(tr("ade.back.noBase", "gone"), noBase.refusal());
    }

    @Test
    void aBaseThatMovedBetweenThePlanAndTheLandingIsWorkedOutAgain(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        git(s.repo(), "switch", "-q", "-c", "other");
        commitIn(s.tree(), "b.txt", "b\n", "add b");
        AdeWaysBack.Plan plan = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.tree(), "agent/task", "main");
        assertNull(plan.refusal());
        // Someone moves main meanwhile: the landing merges onto where it is now, and loses nothing.
        git(s.repo(), "switch", "-q", "main");
        commitIn(s.repo(), "c.txt", "c\n", "add c on main");
        git(s.repo(), "switch", "-q", "other");
        AdeWaysBack.Done done = AdeWaysBack.land(GIT, plan, SessionRecord.WayBack.MERGE, "t");
        assertTrue(done.ok(), done.detail());
        assertEquals("c\n", git(s.repo(), "show", "main:c.txt"));
        assertEquals("b\n", git(s.repo(), "show", "main:b.txt"));
    }

    @Test
    void aPushGoesToTheRemoteAndNothingLeftToPushRefuses(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        Path remote = Files.createDirectories(dir.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");

        AdeWaysBack.Plan noRemote = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.PUSH, s.tree(), "agent/task", "main");
        assertEquals(tr("ade.back.noRemote", "agent/task"), noRemote.refusal());

        git(s.repo(), "remote", "add", "origin", remote.toString());
        commitIn(s.tree(), "b.txt", "b\n", "add b");
        AdeWaysBack.Plan plan = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.PUSH, s.tree(), "agent/task", "main");
        assertNull(plan.refusal(), plan.refusal());
        assertEquals("origin", plan.remote());
        assertEquals("", plan.upstream());
        assertEquals(2, plan.unpushed(), "neither commit is on a remote");
        git(s.tree(), "push", "-q", "-u", "origin", "agent/task");
        AdeWaysBack.Plan pushed = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.PUSH, s.tree(), "agent/task", "main");
        assertEquals(tr("ade.back.nothingToPush", "agent/task", "origin/agent/task"), pushed.refusal());
    }

    /**
     * A session in its project folder has no branch of its own: Push pushes the branch the folder has checked out, and
     * a detached HEAD refuses, saying so (a project-folder session's Push grayed with "no worktree branch to merge,
     * cherry-pick or push", 2026-12-14).
     */
    @Test
    void aPushWithNoBranchNamedPushesTheBranchTheFolderHasCheckedOut(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        Path remote = Files.createDirectories(dir.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");
        git(s.repo(), "remote", "add", "origin", remote.toString());
        git(s.repo(), "switch", "-q", "-c", "feature/places");
        Files.writeString(s.repo().resolve("p.txt"), "p\n", StandardCharsets.UTF_8);

        AdeWaysBack.Plan plan = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.PUSH, s.repo(), "", "");
        assertNull(plan.refusal(), plan.refusal());
        assertEquals("feature/places", plan.branch());
        assertEquals("origin", plan.remote());
        assertEquals(List.of("p.txt"), plan.uncommitted(), "committed first, as a worktree's push does");

        git(s.repo(), "switch", "-q", "--detach");
        AdeWaysBack.Plan detached = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.PUSH, s.repo(), "", "");
        assertEquals(tr("ade.back.detached", detached.top().toString()), detached.refusal());
        AdeWaysBack.Plan merge = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.repo(), "", "main");
        assertEquals(tr("ade.back.noBranch"), merge.refusal(), "only a push reads the checked-out branch");
    }

    @Test
    void aWorktreeNoLongerOnItsBranchRefuses(@TempDir Path dir) throws Exception {
        Setup s = setup(dir);
        git(s.tree(), "switch", "-q", "--detach");
        AdeWaysBack.Plan plan = AdeWaysBack.plan(GIT, AdeWaysBack.Kind.MERGE, s.tree(), "agent/task", "main");
        assertEquals(tr("ade.back.notOnBranch", plan.top().toString(), "agent/task"), plan.refusal());
    }

    @Test
    void namedListsFiveFilesThenCountsTheRest() {
        assertEquals("a, b", AdeWaysBack.named(List.of("a", "b")));
        assertEquals(
                tr("ade.back.andMore", "1, 2, 3, 4, 5", 2),
                AdeWaysBack.named(List.of("1", "2", "3", "4", "5", "6", "7")));
    }

    private static Path gitDir(Path repo) throws Exception {
        return repo.resolve(git(repo, "rev-parse", "--git-dir").strip());
    }

    static String git(Path dir, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
