package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.ui.AdeWaysBackTest.git;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every git command the ways back and Hand off run can fail (a lock, a full disk, a killed process). Each operation is
 * run once to count its git commands, then again on a fresh repository once per command with that one command
 * failing. Whatever fails, nothing throws and nothing is half done: a way back that did not land leaves the base,
 * its checkout and the repository with no merge or cherry-pick in progress; a Hand off that did not finish loses no
 * change.
 */
class AdeWaysBackGitFailureTest {

    /** The system's git, except that call {@code failAt} (counted from 0) fails without running. */
    private static final class Failing implements AdeWorktrees.Git {
        private final int failAt;
        private int calls;
        private final List<String> seen = new ArrayList<>();
        /** Where each call came from: the class and line of the code under test that ran it. */
        private final List<String> sites = new ArrayList<>();

        Failing(int failAt) {
            this.failAt = failAt;
        }

        @Override
        public ProcessRunner.Result run(Path dir, boolean slow, Map<String, String> env, String... args) {
            int n = calls++;
            seen.add(String.join(" ", args));
            sites.add(StackWalker.getInstance()
                    .walk(frames -> frames.filter(f -> !f.getClassName().startsWith(Failing.class.getName())
                                    && !f.getClassName().contains("$Git"))
                            .findFirst()
                            .map(f -> f.getClassName() + ":" + f.getLineNumber())
                            .orElse("?")));
            if (n == failAt) {
                return new ProcessRunner.Result(128, "", "fatal: injected failure");
            }
            return AdeWorktrees.SYSTEM.run(dir, slow, env, args);
        }
    }

    /** A repository on {@code main} and a session worktree on {@code agent/task} with work of its own. */
    record Setup(Path repo, Path tree) {}

    static Setup setup(Path dir, boolean baseCheckedOut) throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        write(repo, "a.txt", "one\ntwo\nthree\n");
        write(repo, "keep.txt", "keep\n");
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "first");
        git(
                repo,
                "worktree",
                "add",
                "-q",
                "-b",
                "agent/task",
                dir.resolve("tree").toString(),
                "main");
        Path tree = dir.resolve("tree");
        write(tree, "b.txt", "b\n");
        git(tree, "add", ".");
        git(tree, "commit", "-q", "-m", "add b");
        write(tree, "c.txt", "c\n");
        git(tree, "add", ".");
        git(tree, "commit", "-q", "-m", "add c");
        write(tree, "a.txt", "one\nTWO\nthree\n"); // uncommitted: committed first by a way back
        if (baseCheckedOut) {
            write(repo, "keep.txt", "keep, edited\n"); // dirty, but in a file the result does not change
        } else {
            git(repo, "switch", "-q", "-c", "other");
        }
        return new Setup(repo, tree);
    }

    private static void write(Path dir, String file, String text) throws Exception {
        Files.writeString(dir.resolve(file), text, StandardCharsets.UTF_8);
    }

    /** One run of an operation with the given git; true when it finished. */
    private interface Operation {
        boolean run(Setup s, AdeWorktrees.Git git) throws Exception;
    }

    /** What must hold after a run that did not finish. */
    private interface Check {
        void after(Setup s, String before, String why) throws Exception;
    }

    /**
     * Runs {@code op} once to see its git commands, then once per place in the code that runs one (the first command
     * from each), on a fresh copy of {@code setup} with that command failing, and checks each run that did not finish.
     * Answers how many runs did not.
     */
    private static int eachFailure(Path dir, boolean baseCheckedOut, Operation op, Check check) throws Exception {
        Path template = dir.resolve("template");
        setup(template, baseCheckedOut);
        Failing counting = new Failing(-1);
        Setup first = copy(template, dir.resolve("count"));
        assertTrue(op.run(first, counting), "it works with no failure");
        int refused = 0;
        java.util.Set<String> tried = new java.util.HashSet<>();
        for (int i = 0; i < counting.calls; i++) {
            if (!tried.add(counting.sites.get(i))) {
                continue; // that line failed already: a later call from it takes the same way out
            }
            Setup s = copy(template, dir.resolve("fail" + i));
            String before = state(s);
            Failing failing = new Failing(i);
            boolean finished = op.run(s, failing);
            if (!finished) {
                refused++;
                check.after(s, before, "with git " + failing.seen.get(i) + " failing");
            }
        }
        assertTrue(refused > 0, "some failure stops it");
        return refused;
    }

    /**
     * A copy of the {@link #setup} made in {@code template}, at {@code to}: copying files is much cheaper than the git
     * commands that made them. The worktree's two links to its repository hold absolute paths, so they are rewritten.
     */
    private static Setup copy(Path template, Path to) throws Exception {
        try (var files = Files.walk(template)) {
            for (Path from : (Iterable<Path>) files::iterator) {
                Path target = to.resolve(template.relativize(from).toString());
                if (Files.isDirectory(from)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(from, target);
                }
            }
        }
        String was = template.toString();
        String now = to.toString();
        for (Path link : List.of(to.resolve("tree/.git"), to.resolve("repo/.git/worktrees/tree/gitdir"))) {
            // Git for Windows writes these links with forward slashes (C:/…/template), which C:\…\template misses:
            // the copy then stayed linked to the template's repository.
            Files.writeString(
                    link,
                    Files.readString(link).replace(was, now).replace(was.replace('\\', '/'), now.replace('\\', '/')));
        }
        return new Setup(to.resolve("repo"), to.resolve("tree"));
    }

    /** The base's commit, its checkout's status, and whether a merge or pick is in progress, in one string. */
    private static String state(Setup s) throws Exception {
        Path gitDir = s.repo().resolve(git(s.repo(), "rev-parse", "--git-dir").strip());
        return git(s.repo(), "rev-parse", "main").strip()
                + "|" + git(s.repo(), "status", "--porcelain").stripTrailing()
                + "|" + Files.exists(gitDir.resolve("MERGE_HEAD"))
                + "|" + Files.exists(gitDir.resolve("CHERRY_PICK_HEAD"));
    }

    private static final Check BASE_AS_IT_WAS = (s, before, why) -> assertEquals(before, state(s), why);

    private static Operation wayBack(AdeWaysBack.Kind kind, SessionRecord.WayBack style, boolean failInLand) {
        return (s, git) -> {
            AdeWorktrees.Git planGit = failInLand ? AdeWorktrees.SYSTEM : git;
            AdeWaysBack.Plan plan = AdeWaysBack.plan(planGit, kind, s.tree(), "agent/task", "main");
            if (plan.refused()) {
                return false;
            }
            return AdeWaysBack.land(failInLand ? git : AdeWorktrees.SYSTEM, plan, style, "Task")
                    .ok();
        };
    }

    @Test
    void anyGitFailureWhilePlanningAMergeChangesNothing(@TempDir Path dir) throws Exception {
        eachFailure(dir, true, wayBack(AdeWaysBack.Kind.MERGE, SessionRecord.WayBack.MERGE, false), BASE_AS_IT_WAS);
    }

    @Test
    void anyGitFailureWhileLandingASquashIntoACheckedOutBaseLeavesTheBaseAsItWas(@TempDir Path dir) throws Exception {
        eachFailure(dir, true, wayBack(AdeWaysBack.Kind.MERGE, SessionRecord.WayBack.SQUASH, true), BASE_AS_IT_WAS);
    }

    @Test
    void anyGitFailureWhileLandingAMergeIntoABaseCheckedOutNowhereLeavesTheBaseAsItWas(@TempDir Path dir)
            throws Exception {
        eachFailure(dir, false, wayBack(AdeWaysBack.Kind.MERGE, SessionRecord.WayBack.MERGE, true), BASE_AS_IT_WAS);
    }

    @Test
    void anyGitFailureWhilePlanningACherryPickChangesNothing(@TempDir Path dir) throws Exception {
        eachFailure(
                dir,
                true,
                wayBack(AdeWaysBack.Kind.CHERRY_PICK, SessionRecord.WayBack.CHERRY_PICK, false),
                BASE_AS_IT_WAS);
    }

    @Test
    void anyGitFailureWhileLandingACherryPickLeavesTheBaseAsItWas(@TempDir Path dir) throws Exception {
        eachFailure(
                dir,
                false,
                wayBack(AdeWaysBack.Kind.CHERRY_PICK, SessionRecord.WayBack.CHERRY_PICK, true),
                BASE_AS_IT_WAS);
    }

    @Test
    void anyGitFailureWhilePlanningAPushRefusesIt(@TempDir Path dir) throws Exception {
        eachFailure(
                dir,
                true,
                (s, git) -> {
                    Path remote = Files.createDirectories(s.repo().resolveSibling("remote.git"));
                    if (!Files.exists(remote.resolve("HEAD"))) {
                        git(remote, "init", "-q", "--bare");
                        git(s.repo(), "remote", "add", "origin", remote.toString());
                    }
                    return !AdeWaysBack.plan(git, AdeWaysBack.Kind.PUSH, s.tree(), "agent/task", "main")
                            .refused();
                },
                BASE_AS_IT_WAS);
    }

    @Test
    void anyGitFailureHandingOffToAWorktreeLosesNoChange(@TempDir Path dir) throws Exception {
        eachFailure(
                dir,
                true,
                (s, git) -> AdeHandOff.planToWorktree(git, s.repo(), "Move me").refusal() == null
                        && AdeHandOff.toWorktree(git, s.repo(), "Move me", "move-me")
                                .ok(),
                (s, before, why) -> {
                    boolean inProject =
                            "keep, edited\n".equals(Files.readString(s.repo().resolve("keep.txt")));
                    boolean stashed = !git(s.repo(), "stash", "list").isBlank();
                    Path moved = s.repo().resolveSibling("repo-agent-move-me");
                    boolean inWorktree = Files.exists(moved.resolve("keep.txt"))
                            && "keep, edited\n".equals(Files.readString(moved.resolve("keep.txt")));
                    assertTrue(inProject || stashed || inWorktree, "the change is somewhere " + why);
                });
    }

    @Test
    void anyGitFailureHandingOffBackToTheProjectLeavesItAsItWas(@TempDir Path dir) throws Exception {
        eachFailure(
                dir,
                false,
                (s, git) -> {
                    git(s.repo(), "switch", "-q", "main"); // a clean project folder on the base
                    return AdeHandOff.planToProject(git, s.tree(), "agent/task", s.repo())
                                            .refusal()
                                    == null
                            && AdeHandOff.toProject(git, s.tree(), "agent/task", s.repo())
                                    .ok();
                },
                (s, before, why) -> {
                    assertEquals("", git(s.repo(), "status", "--porcelain").strip(), "the project is clean " + why);
                    assertFalse(git(s.tree(), "status", "--porcelain").isBlank(), "the worktree keeps its work " + why);
                });
    }
}
