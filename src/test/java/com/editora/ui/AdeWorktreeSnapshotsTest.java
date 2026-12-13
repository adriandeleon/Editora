package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * A session worktree's snapshot (docs/ade-worktrees.md, "Snapshots") against a real repository: saved before a
 * removal with changed, deleted, staged and new files, the worktree, its index and the stash left alone; made again
 * from it with everything as it was; and each way that can fail.
 */
class AdeWorktreeSnapshotsTest {

    @TempDir
    Path dir;

    private Path repo;

    /** A repository with three committed files and an ignore rule, and a session worktree of it. */
    private SessionRecord session(String name) throws Exception {
        repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "a\n");
        Files.writeString(repo.resolve("b.txt"), "b\n");
        Files.createDirectories(repo.resolve("d"));
        Files.writeString(repo.resolve("d/x.txt"), "x\n");
        Files.writeString(repo.resolve(".gitignore"), "*.log\n");
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "first");
        AdeWorktrees.Made made =
                AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, name, name, null).made();
        assertNotNull(made);
        return SessionRecord.create("claude", repo.toString(), name, 1L)
                .withWorktree(made.folder().toString(), made.branch(), made.base());
    }

    /** A second session worktree of the repository {@link #session} made. */
    private SessionRecord session2(String name) throws Exception {
        AdeWorktrees.Made made =
                AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, name, name, null).made();
        assertNotNull(made);
        return SessionRecord.create("claude", repo.toString(), name, 1L)
                .withWorktree(made.folder().toString(), made.branch(), made.base());
    }

    /** Work in every state git knows: changed, deleted, staged, new (in a new folder too), ignored. */
    private static void work(Path tree) throws Exception {
        Files.writeString(tree.resolve("a.txt"), "a changed\n");
        Files.delete(tree.resolve("b.txt"));
        Files.writeString(tree.resolve("d/x.txt"), "x staged\n");
        git(tree, "add", "d/x.txt");
        Files.writeString(tree.resolve("new.txt"), "new\n");
        Files.createDirectories(tree.resolve("nd"));
        Files.writeString(tree.resolve("nd/n.txt"), "n\n");
        Files.writeString(tree.resolve("junk.log"), "ignored\n");
    }

    /** Removes {@code record}'s worktree as the window does after a yes: snapshot first. */
    private static AdeWorktreeFlow.Gone remove(AdeWorktrees.Git git, SessionRecord record) throws Exception {
        Path tree = Path.of(record.worktreeFolder());
        AdeWorktrees.State state = AdeWorktrees.state(git, tree, record.branch(), record.baseBranch());
        return AdeWorktreeFlow.removeNow(git, record, tree, record.branch(), state, (r, s) -> {});
    }

    @Test
    void aRemovedWorktreeComesBackFromItsSnapshotWithEveryUncommittedAndNewFile() throws Exception {
        SessionRecord record = session("snap");
        Path tree = Path.of(record.worktreeFolder());
        work(tree);
        String status = git(tree, "status", "--porcelain");
        String index = git(tree, "diff", "--cached", "--name-status");

        AdeWorktreeFlow.Gone gone = remove(AdeWorktrees.SYSTEM, record);

        assertNull(gone.error(), gone.said());
        String ref = AdeWorktreeSnapshots.ref(record.id());
        assertEquals(ref, gone.record().worktreeSnapshot(), "recorded");
        assertNull(gone.record().worktreeFolder());
        assertFalse(Files.exists(tree), "removed");
        assertEquals("", git(repo, "branch", "--list", "agent/snap").strip(), "its branch went: no commit only on it");
        assertEquals("", git(repo, "stash", "list").strip(), "never the shared stash");
        assertEquals("Editora", git(repo, "log", "-1", "--format=%an", ref).strip(), "Editora's own commit");

        AdeWorktreeSnapshots.Restored back = AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, gone.record());

        assertNull(back.problem(), back.detail());
        assertEquals(tree, back.folder(), "in the folder it had");
        assertEquals("agent/snap", back.branch());
        assertEquals("main", back.base());
        assertEquals(status, git(tree, "status", "--porcelain"), "every file as it was");
        assertEquals(index, git(tree, "diff", "--cached", "--name-status"), "what was staged is staged");
        assertEquals("a changed\n", Files.readString(tree.resolve("a.txt")));
        assertFalse(Files.exists(tree.resolve("b.txt")), "deleted stays deleted");
        assertEquals("n\n", Files.readString(tree.resolve("nd/n.txt")), "new files in new folders");
        assertFalse(Files.exists(tree.resolve("junk.log")), "ignored files are not kept");
        assertEquals("agent/snap", git(tree, "branch", "--show-current").strip(), "on its branch, made again");
        assertFalse(exists(repo, ref), "the snapshot ref goes once the worktree is back");
    }

    @Test
    void aSubfolderProjectReachedThroughALinkComesBackInItsSubfolder() throws Exception {
        // macOS's temp folder is /var, a link to /private/var, and git names the top by its real path: the restored
        // chat must still work in the project's subfolder, not at the worktree's top.
        Path real = Files.createDirectories(dir.resolve("real"));
        Path link = dir.resolve("link");
        try {
            Files.createSymbolicLink(link, real);
        } catch (IOException | UnsupportedOperationException e) {
            assumeTrue(false, "symbolic links unavailable: " + e);
        }
        Path top = Files.createDirectories(real.resolve("lrepo"));
        git(top, "init", "-q", "-b", "main");
        git(top, "config", "core.autocrlf", "false");
        git(top, "config", "user.email", "editora-test@example.invalid");
        git(top, "config", "user.name", "Editora Test");
        git(top, "config", "commit.gpgsign", "false");
        Files.writeString(Files.createDirectories(top.resolve("app")).resolve("a.txt"), "a\n");
        git(top, "add", ".");
        git(top, "commit", "-q", "-m", "first");
        Path project = link.resolve("lrepo").resolve("app");
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, project, "sub", "sub", null)
                .made();
        assertNotNull(made);
        SessionRecord record = SessionRecord.create("claude", project.toString(), "sub", 1L)
                .withWorktree(made.folder().toString(), made.branch(), made.base());
        Files.writeString(made.folder().resolve("a.txt"), "a changed\n");

        AdeWorktreeFlow.Gone gone = remove(AdeWorktrees.SYSTEM, record);
        assertNull(gone.error(), gone.said());
        AdeWorktreeSnapshots.Restored back = AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, gone.record());

        assertNotNull(back.folder(), back.detail());
        assertEquals("app", back.folder().getFileName().toString(), "the chat works in the project's subfolder");
        assertEquals("a changed\n", Files.readString(back.folder().resolve("a.txt")));
    }

    @Test
    void savingChangesNothingInTheWorktreeAndABranchWithCommitsIsCheckedOutAgain() throws Exception {
        SessionRecord record = session("kept");
        Path tree = Path.of(record.worktreeFolder());
        Files.writeString(tree.resolve("c.txt"), "c\n");
        git(tree, "add", "c.txt");
        git(tree, "commit", "-q", "-m", "on the branch");
        String head = git(tree, "rev-parse", "HEAD").strip();
        work(tree);
        String status = git(tree, "status", "--porcelain");

        String ref = AdeWorktreeSnapshots.save(AdeWorktrees.SYSTEM, tree, record);

        assertEquals(status, git(tree, "status", "--porcelain"), "the working tree and the index as they were");
        assertEquals(head, git(repo, "rev-parse", ref + "^1").strip(), "the snapshot's first parent is HEAD");
        assertTrue(exists(repo, ref + "^2"), "its second keeps the index");
        AdeWorktreeSnapshots.drop(AdeWorktrees.SYSTEM, repo, ref);

        AdeWorktreeFlow.Gone gone = remove(AdeWorktrees.SYSTEM, record);
        assertNull(gone.error());
        assertEquals("agent/kept", gone.record().branch(), "a branch with a commit of its own is kept");
        AdeWorktreeSnapshots.Restored back = AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, gone.record());
        assertNull(back.problem(), back.detail());
        assertEquals(head, git(tree, "rev-parse", "HEAD").strip(), "the kept branch checked out again");
        assertEquals(status, git(tree, "status", "--porcelain"));
    }

    /**
     * Round-2 review W1: commits on a detached HEAD survive the removal (the snapshot's parent) and the restore (HEAD
     * comes back detached at them, beside the branch, which is kept as it was).
     */
    @Test
    void commitsOnADetachedHeadSurviveTheRemovalAndComeBackAsHead() throws Exception {
        SessionRecord record = session("loose");
        Path tree = Path.of(record.worktreeFolder());
        String tip = git(tree, "rev-parse", "HEAD").strip();
        git(tree, "checkout", "-q", "--detach");
        Files.writeString(tree.resolve("c.txt"), "c\n");
        git(tree, "add", "c.txt");
        git(tree, "commit", "-q", "-m", "on no branch");
        String head = git(tree, "rev-parse", "HEAD").strip();
        Files.writeString(tree.resolve("a.txt"), "a changed\n");

        AdeWorktreeFlow.Gone gone = remove(AdeWorktrees.SYSTEM, record);

        assertNull(gone.error(), gone.said());
        assertEquals("agent/loose", gone.record().branch(), "HEAD was off the branch: the branch is kept");
        assertEquals(tip, git(repo, "rev-parse", "agent/loose").strip(), "and left where it was");
        AdeWorktreeSnapshots.Restored back = AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, gone.record());
        assertNull(back.problem(), back.detail());
        assertEquals(head, git(tree, "rev-parse", "HEAD").strip(), "HEAD back at the loose commit");
        assertEquals("c\n", Files.readString(tree.resolve("c.txt")));
        assertEquals("a changed\n", Files.readString(tree.resolve("a.txt")), "and the uncommitted change on it");
        assertEquals(tip, git(repo, "rev-parse", "agent/loose").strip(), "the branch untouched");
        assertTrue(back.detached(), "said: it came back detached (W10)");
    }

    /** ADE full review 2026-12-10, W10: the branch moved on while the worktree was away: back detached, and said. */
    @Test
    void aBranchThatMovedOnMeanwhileComesBackDetachedAndSaysSo() throws Exception {
        SessionRecord record = session("moved");
        Path tree = Path.of(record.worktreeFolder());
        Files.writeString(tree.resolve("a.txt"), "a changed\n");
        AdeWorktreeFlow.Gone gone = remove(AdeWorktrees.SYSTEM, record);
        assertNull(gone.error(), gone.said());
        git(repo, "branch", "-f", "agent/moved", "main"); // still there
        git(repo, "commit", "-q", "--allow-empty", "-m", "main moves on");
        git(repo, "branch", "-f", "agent/moved", "main"); // the branch moves on elsewhere
        AdeWorktreeSnapshots.Restored back = AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, gone.record());
        assertNull(back.problem(), back.detail());
        assertTrue(back.detached());
        assertEquals("", git(tree, "branch", "--show-current").strip(), "detached");

        SessionRecord plain = session2("plain");
        AdeWorktreeFlow.Gone gonePlain = remove(AdeWorktrees.SYSTEM, plain);
        AdeWorktreeSnapshots.Restored backPlain = AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, gonePlain.record());
        assertFalse(backPlain.detached(), "on its branch: nothing to say");
    }

    /**
     * W5: a second snapshot of one session (its worktree removed again before the first was restored, as after a
     * hand off back) gets a name of its own; the first, maybe the only copy of its work, is not overwritten.
     */
    @Test
    void aSecondSnapshotOfOneSessionDoesNotOverwriteTheFirst() throws Exception {
        SessionRecord record = session("twice");
        Path tree = Path.of(record.worktreeFolder());
        Files.writeString(tree.resolve("a.txt"), "first\n");
        String first = AdeWorktreeSnapshots.save(AdeWorktrees.SYSTEM, tree, record);
        String firstCommit = git(repo, "rev-parse", first).strip();
        Files.writeString(tree.resolve("a.txt"), "second\n");
        String second = AdeWorktreeSnapshots.save(AdeWorktrees.SYSTEM, tree, record);
        assertEquals(AdeWorktreeSnapshots.ref(record.id()), first);
        assertEquals(AdeWorktreeSnapshots.ref(record.id()) + "-2", second);
        assertEquals(firstCommit, git(repo, "rev-parse", first).strip(), "the first kept as it was");
        assertEquals("second\n", git(repo, "show", second + ":a.txt"));
    }

    @Test
    void aSnapshotThatIsGoneOrNotOursIsNotRestored() throws Exception {
        SessionRecord record = session("gone");
        SessionRecord missing = record.withWorktree(null, "agent/gone", "main")
                .withWorktreeSnapshot(AdeWorktreeSnapshots.ref("nothing-here"));
        assertEquals(
                AdeWorktreeSnapshots.Problem.NO_SNAPSHOT,
                AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, missing).problem());
        assertEquals(
                AdeWorktreeSnapshots.Problem.NO_SNAPSHOT,
                AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, missing.withWorktreeSnapshot("refs/heads/main"))
                        .problem(),
                "only a snapshot ref is followed");
        Path plain = Files.createDirectories(dir.resolve("plain"));
        SessionRecord moved = SessionRecord.create("claude", plain.toString(), "x", 1L)
                .withWorktreeSnapshot(AdeWorktreeSnapshots.ref("x"));
        assertEquals(
                AdeWorktreeSnapshots.Problem.NOT_A_REPO,
                AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, moved).problem());
        assertEquals(AdeWorktreeSnapshots.PREFIX + "a_b", AdeWorktreeSnapshots.ref("a.b"), "always a valid ref");
    }

    @Test
    void aTakenFolderOrAFailedRestoreLeavesTheSnapshotForAnotherTry() throws Exception {
        SessionRecord record = session("retry");
        Path tree = Path.of(record.worktreeFolder());
        work(tree);
        AdeWorktreeFlow.Gone gone = remove(AdeWorktrees.SYSTEM, record);
        assertNull(gone.error());
        String ref = gone.record().worktreeSnapshot();
        assertNotNull(ref);

        Files.createDirectories(tree);
        AdeWorktreeSnapshots.Restored taken = AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, gone.record());
        assertEquals(AdeWorktreeSnapshots.Problem.FOLDER_TAKEN, taken.problem());
        Files.delete(tree);

        AdeWorktrees.Git failing = (at, slow, env, args) -> args.length > 0 && args[0].equals("restore")
                ? new ProcessRunner.Result(1, "", "restore broke", false, false)
                : AdeWorktrees.SYSTEM.run(at, slow, env, args);
        AdeWorktreeSnapshots.Restored broke = AdeWorktreeSnapshots.restore(failing, gone.record());
        assertEquals(AdeWorktreeSnapshots.Problem.GIT_ERROR, broke.problem());
        assertTrue(broke.detail().contains("restore broke"), broke.detail());
        assertFalse(Files.exists(tree), "the half-made worktree is taken back");
        assertEquals("", git(repo, "branch", "--list", "agent/retry").strip(), "with the branch made for it");
        assertTrue(exists(repo, ref), "the snapshot stays");

        AdeWorktreeSnapshots.Restored back = AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, gone.record());
        assertNull(back.problem(), back.detail());
        assertEquals("a changed\n", Files.readString(tree.resolve("a.txt")), "another try works");
    }

    @Test
    void aSnapshotThatCannotBeSavedStopsTheRemoval() throws Exception {
        SessionRecord record = session("unsaved");
        Path tree = Path.of(record.worktreeFolder());
        work(tree);
        AdeWorktrees.Git failing = (at, slow, env, args) ->
                env.containsKey("GIT_INDEX_FILE") && args.length > 0 && args[0].equals("write-tree")
                        ? new ProcessRunner.Result(1, "", "disk full", false, false)
                        : AdeWorktrees.SYSTEM.run(at, slow, env, args);

        IOException thrown = assertThrows(IOException.class, () -> remove(failing, record));

        assertTrue(thrown.getMessage().contains("disk full"), thrown.getMessage());
        assertTrue(Files.isDirectory(tree), "nothing removed");
        assertEquals("a changed\n", Files.readString(tree.resolve("a.txt")));
        assertFalse(exists(repo, AdeWorktreeSnapshots.ref(record.id())), "and no ref left");

        AdeWorktrees.Git noRemove =
                (at, slow, env, args) -> args.length > 1 && args[0].equals("worktree") && args[1].equals("remove")
                        ? new ProcessRunner.Result(1, "", "busy", false, false)
                        : AdeWorktrees.SYSTEM.run(at, slow, env, args);
        AdeWorktreeFlow.Gone kept = remove(noRemove, record);
        assertEquals("busy", kept.error());
        assertTrue(Files.isDirectory(tree));
        assertFalse(exists(repo, AdeWorktreeSnapshots.ref(record.id())), "a worktree still there needs no snapshot");
    }

    private static boolean exists(Path repo, String revision) throws Exception {
        Process p = new ProcessBuilder("git", "rev-parse", "--verify", "--quiet", revision)
                .directory(repo.toFile())
                .redirectErrorStream(true)
                .start();
        p.getInputStream().readAllBytes();
        return p.waitFor() == 0;
    }

    private static String git(Path dir, String... args) throws Exception {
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
