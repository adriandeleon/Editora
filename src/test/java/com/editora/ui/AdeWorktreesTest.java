package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * An ADE session's worktree (docs/ade-worktrees.md) against a real repository: made on {@code agent/<name>} from the
 * current branch, each failure path (not a repository, no commit, the branch taken, a {@code git worktree} error), the
 * dirty base counted, and what removing it would lose.
 */
class AdeWorktreesTest {

    @Test
    void aWorktreeIsMadeOnAnAgentBranchFromTheCurrentBranch(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        AdeWorktrees.Outcome out = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "Fix the parser", null, null);
        AdeWorktrees.Made made = out.made();
        assertNotNull(made, out.detail());
        assertNull(out.problem());
        assertEquals("agent/fix-the-parser", made.branch());
        assertEquals("main", made.base());
        assertEquals(0, made.baseChanges());
        assertEquals(
                dir.resolve("repo-agent-fix-the-parser").toRealPath(),
                made.top().toRealPath());
        assertEquals(made.top(), made.folder());
        assertEquals("a\n", Files.readString(made.folder().resolve("a.txt")));
        assertEquals(
                "agent/fix-the-parser",
                git(made.folder(), "branch", "--show-current").strip());
        assertEquals("main", git(repo, "branch", "--show-current").strip(), "the project stays on its branch");

        // The same task again takes the next free name.
        AdeWorktrees.Made second = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "Fix the parser", null, null)
                .made();
        assertNotNull(second);
        assertEquals("agent/fix-the-parser-2", second.branch());
    }

    @Test
    void aProjectInASubfolderWorksInTheSameSubfolderOfItsWorktree(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        Path sub = Files.createDirectories(repo.resolve("app"));
        Files.writeString(sub.resolve("b.txt"), "b\n");
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "sub");
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, sub, "x", "sub-chat", null)
                .made();
        assertNotNull(made);
        assertEquals(made.top().resolve("app"), made.folder());
        assertTrue(Files.isRegularFile(made.folder().resolve("b.txt")));
    }

    @Test
    void aSubfolderProjectReachedThroughALinkStillWorksInItsSubfolder(@TempDir Path dir) throws Exception {
        // macOS's temp folder is /var, a link to /private/var, and git names the top by its real path; Windows' is
        // RUNNER~1, which git names by its long name. The project's path and git's top differ by more than a prefix.
        Path repo = repo(Files.createDirectories(dir.resolve("real")));
        Path link = dir.resolve("link");
        try {
            Files.createSymbolicLink(link, dir.resolve("real"));
        } catch (IOException | UnsupportedOperationException e) {
            assumeTrue(false, "symbolic links unavailable: " + e);
        }
        Files.writeString(Files.createDirectories(repo.resolve("app")).resolve("b.txt"), "b\n");
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "sub");
        AdeWorktrees.Made made = AdeWorktrees.create(
                        AdeWorktrees.SYSTEM, link.resolve("repo").resolve("app"), "x", "linked", null)
                .made();
        assertNotNull(made);
        assertEquals(made.top().resolve("app"), made.folder());
        assertTrue(Files.isRegularFile(made.folder().resolve("b.txt")));
    }

    @Test
    void uncommittedChangesInTheProjectAreCountedNotCarried(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        Files.writeString(repo.resolve("a.txt"), "changed\n");
        Files.writeString(repo.resolve("new.txt"), "new\n");
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "dirty", null, null)
                .made();
        assertNotNull(made);
        assertEquals(2, made.baseChanges());
        assertEquals("a\n", Files.readString(made.folder().resolve("a.txt")), "the worktree starts from the commit");
        assertFalse(Files.exists(made.folder().resolve("new.txt")));
    }

    @Test
    void aBaseTypedIsWhereTheBranchIsCutFrom(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        git(repo, "checkout", "-q", "-b", "release");
        Files.writeString(repo.resolve("r.txt"), "r\n");
        git(repo, "add", "r.txt");
        git(repo, "commit", "-q", "-m", "release only");
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "from main", null, "main")
                .made();
        assertNotNull(made);
        assertEquals("main", made.base());
        assertFalse(Files.exists(made.folder().resolve("r.txt")), "cut from main, not the branch checked out");
        assertEquals("release", git(repo, "branch", "--show-current").strip());
    }

    @Test
    void aBaseThatIsNoBranchIsRefused(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        AdeWorktrees.Outcome out = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "task", null, "nope");
        assertEquals(AdeWorktrees.Problem.NO_BASE, out.problem());
        assertEquals(tr("ade.worktree.noBase", "nope"), out.detail());
        assertEquals(
                AdeWorktrees.Problem.NO_BASE,
                AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "task", null, "--output=x")
                        .problem(),
                "an option is never passed as a base");
    }

    @Test
    void aFolderOutsideAnyRepositoryIsRefused(@TempDir Path dir) throws Exception {
        Path plain = Files.createDirectories(dir.resolve("plain"));
        assertFalse(AdeWorktrees.inGitRepo(plain));
        AdeWorktrees.Outcome out = AdeWorktrees.create(AdeWorktrees.SYSTEM, plain, "task", null, null);
        assertNull(out.made());
        assertEquals(AdeWorktrees.Problem.NOT_A_REPO, out.problem());
        assertEquals(tr("ade.worktree.notRepo", plain.toString()), out.detail());
    }

    @Test
    void aRepositoryWithNoCommitIsRefused(@TempDir Path dir) throws Exception {
        Path empty = Files.createDirectories(dir.resolve("empty"));
        git(empty, "init", "-q", "-b", "main");
        git(empty, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        assertTrue(AdeWorktrees.inGitRepo(empty));
        AdeWorktrees.Outcome out = AdeWorktrees.create(AdeWorktrees.SYSTEM, empty, "task", null, null);
        assertEquals(AdeWorktrees.Problem.NO_COMMIT, out.problem());
        assertEquals(tr("ade.worktree.noCommit"), out.detail());
    }

    @Test
    void aBranchNameAskedForThatIsTakenIsRefused(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        git(repo, "branch", "agent/mine");
        AdeWorktrees.Outcome out = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "task", "mine", null);
        assertEquals(AdeWorktrees.Problem.BRANCH_EXISTS, out.problem());
        assertEquals(tr("ade.worktree.branchExists", "agent/mine"), out.detail());
        assertFalse(Files.exists(dir.resolve("repo-agent-mine")), "nothing made");

        // A folder where the worktree would go is taken too.
        Files.createDirectories(dir.resolve("repo-agent-other"));
        assertEquals(
                AdeWorktrees.Problem.BRANCH_EXISTS,
                AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "task", "other", null)
                        .problem());
    }

    @Test
    void aGitWorktreeErrorIsReportedWithGitsWords(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        List<String> asked = new ArrayList<>();
        AdeWorktrees.Git failing = (at, slow, env, args) -> {
            asked.add(String.join(" ", args));
            if (args.length > 0 && args[0].equals("worktree")) {
                return new ProcessRunner.Result(128, "", "fatal: could not create work tree dir", false, false);
            }
            return AdeWorktrees.SYSTEM.run(at, slow, args);
        };
        AdeWorktrees.Outcome out = AdeWorktrees.create(failing, repo, "task", null, null);
        assertEquals(AdeWorktrees.Problem.GIT_ERROR, out.problem());
        assertEquals(tr("ade.worktree.failed", "fatal: could not create work tree dir"), out.detail());
        assertTrue(asked.stream().anyMatch(a -> a.startsWith("worktree add -b agent/task ")), asked.toString());

        // git saying the branch exists (a race with another chat) is the branch-taken path.
        AdeWorktrees.Git raced = (at, slow, env, args) -> args.length > 0 && args[0].equals("worktree")
                ? new ProcessRunner.Result(128, "", "fatal: a branch named 'agent/task' already exists", false, false)
                : AdeWorktrees.SYSTEM.run(at, slow, args);
        assertEquals(
                AdeWorktrees.Problem.BRANCH_EXISTS,
                AdeWorktrees.create(raced, repo, "task", null, null).problem());
    }

    @Test
    void aFailedCheckoutLeavesNoBranchBehind(@TempDir Path dir) throws Exception {
        // Regression (ADE review round 2, W6): "worktree add -b" makes the branch before it checks the files out; a
        // checkout that failed then (disk full, a path too long) left agent/<name>, so a retry under the same name
        // was refused and an auto-named one took name-2.
        Path repo = repo(dir);
        AdeWorktrees.Git halfway = (at, slow, env, args) -> {
            if (args.length > 3 && args[0].equals("worktree") && args[2].equals("-b")) {
                AdeWorktrees.SYSTEM.run(at, slow, "branch", args[3], args[args.length - 1]);
                return new ProcessRunner.Result(128, "", "fatal: could not write index", false, false);
            }
            return AdeWorktrees.SYSTEM.run(at, slow, env, args);
        };
        AdeWorktrees.Outcome out = AdeWorktrees.create(halfway, repo, "task", "mine", null);
        assertEquals(AdeWorktrees.Problem.GIT_ERROR, out.problem());
        assertEquals("", git(repo, "branch", "--list", "agent/mine").strip(), "the half-made branch is gone");
        AdeWorktrees.Made retried = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "task", "mine", null)
                .made();
        assertNotNull(retried, "the same name works the next time");
        assertEquals("agent/mine", retried.branch());

        // A branch someone else made under that name meanwhile (at another commit) is never deleted.
        String elsewhere =
                git(repo, "commit-tree", "HEAD^{tree}", "-m", "another chat").strip();
        AdeWorktrees.Git raced = (at, slow, env, args) -> {
            if (args.length > 3 && args[0].equals("worktree") && args[2].equals("-b")) {
                AdeWorktrees.SYSTEM.run(at, slow, "branch", args[3], elsewhere);
                return new ProcessRunner.Result(128, "", "fatal: could not write index", false, false);
            }
            return AdeWorktrees.SYSTEM.run(at, slow, env, args);
        };
        assertEquals(
                AdeWorktrees.Problem.GIT_ERROR,
                AdeWorktrees.create(raced, repo, "task", "theirs", null).problem());
        assertEquals(
                elsewhere, git(repo, "rev-parse", "agent/theirs").strip(), "not the branch this create made: kept");
    }

    @Test
    void aCleanWorktreeIsRemovedWithItsBranch(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "clean", null, null)
                .made();
        assertNotNull(made);
        AdeWorktrees.State state = AdeWorktrees.state(AdeWorktrees.SYSTEM, made.folder(), made.branch(), "main");
        assertTrue(state.clean(), state.toString());
        AdeWorktrees.Removed removed =
                AdeWorktrees.remove(AdeWorktrees.SYSTEM, made.folder(), made.branch(), false, state);
        assertTrue(removed.ok(), removed.detail());
        assertTrue(removed.branchDeleted());
        assertFalse(Files.exists(made.top()));
        assertEquals("", git(repo, "branch", "--list", made.branch()).strip());
        AdeWorktrees.State gone = AdeWorktrees.state(AdeWorktrees.SYSTEM, made.folder(), made.branch(), "main");
        assertTrue(gone.gone());
    }

    @Test
    void uncommittedAndUnpushedWorkIsCountedAndTheBranchKept(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "work", null, null)
                .made();
        assertNotNull(made);
        Files.writeString(made.folder().resolve("c.txt"), "c\n");
        identity(made.folder());
        git(made.folder(), "add", "c.txt");
        git(made.folder(), "commit", "-q", "-m", "agent work");
        Files.writeString(made.folder().resolve("a.txt"), "edited\n");

        AdeWorktrees.State state = AdeWorktrees.state(AdeWorktrees.SYSTEM, made.folder(), made.branch(), "main");
        assertEquals(new AdeWorktrees.State(true, false, 1, 1), state);
        assertFalse(state.clean());

        // Removed with force (the caller asked first): the branch with its own commit stays.
        AdeWorktrees.Removed removed =
                AdeWorktrees.remove(AdeWorktrees.SYSTEM, made.folder(), made.branch(), true, state);
        assertTrue(removed.ok(), removed.detail());
        assertFalse(removed.branchDeleted());
        assertFalse(Files.exists(made.top()));
        assertEquals(
                made.branch(),
                git(repo, "branch", "--list", "--format=%(refname:short)", made.branch())
                        .strip());
    }

    /**
     * Round-2 review W1: the agent detached HEAD in its worktree and committed there. Its branch has nothing of its
     * own, so the state was "clean", and the plain question removed the worktree with the only ref to those commits.
     */
    @Test
    void commitsOnADetachedHeadAreCountedAndTheBranchKept(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "loose", null, null)
                .made();
        assertNotNull(made);
        identity(made.folder());
        git(made.folder(), "checkout", "-q", "--detach");
        Files.writeString(made.folder().resolve("d.txt"), "d\n");
        git(made.folder(), "add", "d.txt");
        git(made.folder(), "commit", "-q", "-m", "on no branch");

        AdeWorktrees.State state = AdeWorktrees.state(AdeWorktrees.SYSTEM, made.folder(), made.branch(), "main");
        assertEquals(new AdeWorktrees.State(true, false, 0, 0, 1, true), state);
        assertFalse(state.clean(), "a commit only the worktree's HEAD has is work at stake");

        AdeWorktrees.Removed removed =
                AdeWorktrees.remove(AdeWorktrees.SYSTEM, made.folder(), made.branch(), false, state);
        assertTrue(removed.ok(), removed.detail());
        assertFalse(removed.branchDeleted(), "HEAD was off the branch: the branch is kept");

        // On another branch, with nothing loose: still not clean, as HEAD is not the session's branch.
        AdeWorktrees.Made other = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "moved", null, null)
                .made();
        assertNotNull(other);
        git(other.folder(), "checkout", "-q", "-b", "elsewhere");
        AdeWorktrees.State moved = AdeWorktrees.state(AdeWorktrees.SYSTEM, other.folder(), other.branch(), "main");
        assertEquals(new AdeWorktrees.State(true, false, 0, 0, 0, true), moved);
        assertFalse(moved.clean());
    }

    @Test
    void withoutForceGitRefusesToDropUncommittedFiles(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "keep", null, null)
                .made();
        assertNotNull(made);
        Files.writeString(made.folder().resolve("a.txt"), "edited\n");
        AdeWorktrees.Removed removed = AdeWorktrees.remove(
                AdeWorktrees.SYSTEM, made.folder(), made.branch(), false, AdeWorktrees.State.UNKNOWN);
        assertFalse(removed.ok());
        assertTrue(Files.exists(made.folder().resolve("a.txt")), "nothing lost");
    }

    @Test
    void aStateGitCannotGiveIsUnknownAndNotClean(@TempDir Path dir) throws Exception {
        Path folder = Files.createDirectories(dir.resolve("x"));
        AdeWorktrees.Git broken = (at, slow, env, args) -> new ProcessRunner.Result(1, "", "boom", false, false);
        AdeWorktrees.State state = AdeWorktrees.state(broken, folder, "agent/x", "main");
        assertEquals(AdeWorktrees.State.UNKNOWN, state);
        assertFalse(state.clean());
    }

    @Test
    void unmergedCountsTheBranchsCommitsItsBaseHasNot(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        git(repo, "checkout", "-q", "-b", "agent/x");
        assertEquals(0, AdeWorktrees.unmerged(AdeWorktrees.SYSTEM, repo, "agent/x", "main"), "nothing of its own");
        Files.writeString(repo.resolve("b.txt"), "b\n");
        git(repo, "add", "b.txt");
        git(repo, "commit", "-q", "-m", "second");
        assertEquals(1, AdeWorktrees.unmerged(AdeWorktrees.SYSTEM, repo, "agent/x", "main"));
        git(repo, "checkout", "-q", "main");
        git(repo, "merge", "-q", "--ff-only", "agent/x");
        assertEquals(0, AdeWorktrees.unmerged(AdeWorktrees.SYSTEM, repo, "agent/x", "main"), "merged");
        assertEquals(-1, AdeWorktrees.unmerged(AdeWorktrees.SYSTEM, repo, "agent/gone", "main"));
        assertEquals(-1, AdeWorktrees.unmerged(AdeWorktrees.SYSTEM, repo, "--all", "main"), "never an option");
        assertEquals(-1, AdeWorktrees.unmerged(AdeWorktrees.SYSTEM, dir.resolve("none"), "agent/x", "main"));
    }

    /**
     * Linux re-check 2026-12-10 (N1): a branch squashed into its base keeps commits the base lacks as such; past the
     * head that went back, only later commits count.
     */
    @Test
    void unmergedLeavesOutWhatWentBackBySquash(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        git(repo, "checkout", "-q", "-b", "agent/x");
        Files.writeString(repo.resolve("b.txt"), "b\n");
        git(repo, "add", "b.txt");
        git(repo, "commit", "-q", "-m", "second");
        String head = git(repo, "rev-parse", "HEAD").strip();
        git(repo, "checkout", "-q", "main");
        git(repo, "merge", "-q", "--squash", "agent/x");
        git(repo, "commit", "-q", "-m", "squashed");
        assertEquals(1, AdeWorktrees.unmerged(AdeWorktrees.SYSTEM, repo, "agent/x", "main"), "as such, not merged");
        assertEquals(0, AdeWorktrees.unmerged(AdeWorktrees.SYSTEM, repo, "agent/x", "main", head), "squashed");
        git(repo, "checkout", "-q", "agent/x");
        Files.writeString(repo.resolve("c.txt"), "c\n");
        git(repo, "add", "c.txt");
        git(repo, "commit", "-q", "-m", "after");
        assertEquals(1, AdeWorktrees.unmerged(AdeWorktrees.SYSTEM, repo, "agent/x", "main", head), "after the squash");
        assertEquals(-1, AdeWorktrees.unmerged(AdeWorktrees.SYSTEM, repo, "agent/x", "main", "--all"), "an option");
    }

    /**
     * ADE full review 2026-12-10, W2: an old chat's branch, deleted here after its pull request merged, is still on
     * the remote; a new chat with the same first words takes the next name, not the one with that pull request.
     */
    @Test
    void aBranchNameARemoteHasIsTaken(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        Path remote = Files.createDirectories(dir.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");
        git(repo, "remote", "add", "origin", remote.toString());
        git(repo, "push", "-q", "origin", "main:agent/fix-the-parser");
        git(repo, "fetch", "-q", "origin");
        assertTrue(AdeWorktrees.takenBranches(AdeWorktrees.SYSTEM, repo).contains("agent/fix-the-parser"));
        assertFalse(AdeWorktrees.takenBranches(AdeWorktrees.SYSTEM, repo).contains("HEAD"));
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "Fix the parser", null, null)
                .made();
        assertNotNull(made);
        assertEquals("agent/fix-the-parser-2", made.branch());
        // A name you give that a remote has is refused, as a local one is.
        AdeWorktrees.Outcome named = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "x", "fix-the-parser", null);
        assertEquals(AdeWorktrees.Problem.BRANCH_EXISTS, named.problem());
    }

    /**
     * W14: two New sessions with the same words at once. The second's name is taken between its look and its {@code
     * worktree add}: it takes the next name instead of failing as "branch exists".
     */
    @Test
    void aNameTakenBetweenTheLookAndTheAddTakesTheNextOne(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        boolean[] raced = {false};
        AdeWorktrees.Git racing = (at, slow, env, args) -> {
            if (!raced[0] && List.of(args).contains("worktree") && List.of(args).contains("add")) {
                raced[0] = true; // the other session's create lands first
                AdeWorktrees.SYSTEM.run(repo, true, "branch", "agent/race", "main");
            }
            return AdeWorktrees.SYSTEM.run(at, slow, env, args);
        };
        AdeWorktrees.Outcome out = AdeWorktrees.create(racing, repo, "Race", null, null);
        assertNotNull(out.made(), out.detail());
        assertEquals("agent/race-2", out.made().branch());
    }

    /** W8: a bare repository with its worktrees beside it: removal runs in the repository, not in its parent. */
    @Test
    void aWorktreeOfABareRepositoryIsRemoved(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        Path bare = dir.resolve("bare.git");
        git(dir, "clone", "-q", "--bare", repo.toString(), bare.toString());
        Path tree = dir.resolve("bare-agent-x");
        git(bare, "worktree", "add", "-q", "-b", "agent/x", tree.toString(), "main");
        AdeWorktrees.State state = AdeWorktrees.state(AdeWorktrees.SYSTEM, tree, "agent/x", "main");
        AdeWorktrees.Removed removed = AdeWorktrees.remove(AdeWorktrees.SYSTEM, tree, "agent/x", false, state);
        assertTrue(removed.ok(), removed.detail());
        assertFalse(Files.exists(tree));
        assertTrue(removed.branchDeleted());
    }

    /** W6: the ignored files a removal deletes (no snapshot keeps them) are listed, a wholly ignored folder once. */
    @Test
    void ignoredFilesAreListedNotCountedAsWork(@TempDir Path dir) throws Exception {
        Path repo = repo(dir);
        Files.writeString(repo.resolve(".gitignore"), ".env\nbuild/\n");
        git(repo, "add", ".gitignore");
        git(repo, "commit", "-q", "-m", "ignore");
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "env", null, null)
                .made();
        assertNotNull(made);
        Files.writeString(made.folder().resolve(".env"), "TOKEN=x\n");
        Files.createDirectories(made.folder().resolve("build/classes"));
        Files.writeString(made.folder().resolve("build/classes/A.class"), "x");
        AdeWorktrees.State state = AdeWorktrees.state(AdeWorktrees.SYSTEM, made.folder(), made.branch(), "main");
        assertTrue(state.clean(), "ignored files are not uncommitted work: " + state);
        assertEquals(
                List.of(".env", "build/"), state.ignored().stream().sorted().toList());
        String question = AdeWorktreeFlow.removalQuestion(made.folder().toString(), made.branch(), state)
                .message();
        assertTrue(
                question.contains(tr("ade.worktree.remove.ignored", 2, ".env, build/"))
                        || question.contains(tr("ade.worktree.remove.ignored", 2, "build/, .env")),
                question);
    }

    /** A repository at {@code dir/repo} on {@code main} with one commit of {@code a.txt}. */
    private static Path repo(Path dir) throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        identity(repo);
        Files.writeString(repo.resolve("a.txt"), "a\n");
        git(repo, "add", "a.txt");
        git(repo, "commit", "-q", "-m", "first");
        return repo;
    }

    private static void identity(Path repo) throws Exception {
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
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
