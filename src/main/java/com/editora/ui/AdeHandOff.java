package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.editora.git.GitSafety;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Hand off (docs/ade-worktrees.md, "Hand off"; item 10 of docs/ade-ux-comparison-2026-12.md): the git half of moving a
 * live ADE session between its project folder and a worktree of its own, both ways. Blocking git: call every method
 * off the FX thread. {@code AdeSessions} moves the chat itself; {@link AdeWaysBackFlow} asks first.
 *
 * <ul>
 *   <li><b>To a worktree</b> is Move Chat to Worktree's move (#2110, {@code GitBranchCoordinator.moveChangesToNewWorktree}):
 *       a worktree on a new {@code agent/<name>} branch from the commit the project has checked out
 *       ({@link AdeWorktrees#create}), then the project's uncommitted changes, new files too, stashed there, applied in
 *       the worktree, and the stash entry dropped, found by its own message, never by its place in the stack.
 *   <li><b>Back to the project folder</b> brings the worktree's work (its branch's commits and its uncommitted files) to
 *       the project folder as uncommitted changes on the branch the project has checked out, and only when the project
 *       folder is clean. The result is made in the object store first, so a conflict refuses before a file changes.
 *       The worktree and its branch are left as they are, to remove when you choose.
 * </ul>
 */
final class AdeHandOff {

    private AdeHandOff() {}

    /**
     * What a hand off to a worktree would do: the free place for it (named from the chat's title), the branch it is
     * cut from, and the project's uncommitted files that move with it; or why it cannot ({@code refusal}).
     */
    record ToWorktree(
            AgentWorktrees.@Nullable Place place,
            String base,
            List<String> moving,
            @Nullable String refusal) {
        static ToWorktree refused(String why) {
            return new ToWorktree(null, "", List.of(), why);
        }
    }

    /** Works out {@link #toWorktree} for a chat titled {@code title} in {@code project}. Blocking. */
    static ToWorktree planToWorktree(AdeWorktrees.Git git, Path project, String title) {
        return planToWorktree(git, project, title, AgentWorktrees.BRANCH_PREFIX, b -> false);
    }

    /**
     * {@link #planToWorktree(AdeWorktrees.Git, Path, String)} on a branch after {@code prefix} (the ADE's setting), and
     * refused when the project has checked out a session's own branch, as {@code sessionBranch} knows them from the
     * catalog's records, whatever prefix they were made with (G14), or an IDE worktree chat's ({@code agent/…}).
     * Blocking.
     */
    static ToWorktree planToWorktree(
            AdeWorktrees.Git git,
            Path project,
            String title,
            String prefix,
            java.util.function.Predicate<String> sessionBranch) {
        Path top = AdeWaysBack.top(git, project);
        if (top == null) {
            return ToWorktree.refused(tr("ade.worktree.notRepo", project.toString()));
        }
        if (AdeWaysBack.commit(git, top, "HEAD") == null) {
            return ToWorktree.refused(tr("ade.worktree.noCommit"));
        }
        ProcessRunner.Result head = git.run(top, false, "symbolic-ref", "--short", "-q", "HEAD");
        String base = head.ok() ? head.out().strip() : "";
        if (AgentWorktrees.isAgentBranch(base) || (!base.isEmpty() && sessionBranch.test(base))) {
            return ToWorktree.refused(tr("status.agent.moveAlready", base));
        }
        if (base.isEmpty()) {
            base = java.util.Objects.requireNonNull(AdeWaysBack.commit(git, top, "HEAD"));
        }
        List<String> moving = AdeWaysBack.changedPaths(git, top);
        if (moving == null) {
            return ToWorktree.refused(tr("ade.back.gitFailed", "status"));
        }
        Set<String> branches = AdeWorktrees.takenBranches(git, top); // a remote's agent/<name> too (W2)
        AgentWorktrees.Place place = AgentWorktrees.place(
                top, title, prefix, p -> branches.contains(p.branch()) || Files.exists(p.folder()));
        return new ToWorktree(place, base, moving, null);
    }

    /**
     * What a hand off did: the folder the chat works in now, the worktree made (to a worktree) or null (back), how
     * many files moved; or why not ({@code detail}), with the project folder and the worktree as they were.
     */
    record Moved(@Nullable Path folder, AdeWorktrees.@Nullable Made made, int files, boolean ok, String detail) {
        static Moved failed(String detail) {
            return new Moved(null, null, 0, false, detail);
        }
    }

    /**
     * Moves a chat in {@code project} to a new worktree named {@code name} ({@link #planToWorktree}'s place), with the
     * project's uncommitted changes, which leave the project folder. When the changes cannot be moved, the worktree
     * just made is removed again and the changes stay in the project. Blocking.
     */
    static Moved toWorktree(AdeWorktrees.Git git, Path project, String title, String name) {
        return toWorktree(git, project, title, name, AgentWorktrees.BRANCH_PREFIX);
    }

    /** {@link #toWorktree(AdeWorktrees.Git, Path, String, String)} on the branch {@code prefix + name}. Blocking. */
    static Moved toWorktree(AdeWorktrees.Git git, Path project, String title, String name, String prefix) {
        AdeWorktrees.Outcome outcome = AdeWorktrees.create(git, project, title, name, null, prefix);
        AdeWorktrees.Made made = outcome.made();
        if (made == null) {
            return Moved.failed(outcome.detail());
        }
        Path top = AdeWaysBack.top(git, project);
        List<String> moving = top == null ? null : AdeWaysBack.changedPaths(git, top);
        if (top == null || moving == null) {
            // What to move is unknown: the changes stay in the project, and the worktree goes again.
            undoWorktree(git, made);
            return Moved.failed(tr("ade.handoff.moveFailed", made.branch(), tr("ade.back.gitFailed", "status")));
        }
        if (moving.isEmpty()) {
            return new Moved(made.folder(), made, 0, true, "");
        }
        String tag = "Editora: handed off to " + made.branch() + " " + UUID.randomUUID();
        ProcessRunner.Result stashed = git.run(top, true, "stash", "push", "--include-untracked", "-m", tag);
        String sha = stashed.ok() ? stashOf(git, top, tag) : null;
        if (sha == null) {
            undoWorktree(git, made);
            return Moved.failed(tr("ade.handoff.moveFailed", made.branch(), AdeWaysBack.why(stashed)));
        }
        ProcessRunner.Result applied = git.run(made.top(), true, "stash", "apply", sha);
        if (!applied.ok()) {
            // Back where they were: the project gets its changes again, and the worktree goes.
            ProcessRunner.Result back = git.run(top, true, "stash", "apply", sha);
            if (back.ok()) {
                drop(git, top, sha);
                undoWorktree(git, made);
                return Moved.failed(tr("ade.handoff.moveFailed", made.branch(), AdeWaysBack.why(applied)));
            }
            return Moved.failed(tr("status.git.agentMoveKeptInStash", made.branch()));
        }
        drop(git, top, sha);
        return new Moved(made.folder(), made, moving.size(), true, "");
    }

    /** What a hand off back to the project folder would do: the files that change there, or why it cannot. */
    record ToProject(List<String> files, @Nullable String refusal) {}

    /**
     * Works out bringing the worktree that holds {@code worktree}, on {@code branch}, back to {@code project}: refused
     * when the project folder has uncommitted files, or when the worktree's work conflicts with what the project has
     * checked out now. Blocking.
     */
    static ToProject planToProject(AdeWorktrees.Git git, Path worktree, String branch, Path project) {
        Result r = backResult(git, worktree, branch, project);
        return new ToProject(r.files(), r.refusal());
    }

    /**
     * Brings the worktree's work back to {@code project} as uncommitted changes, after working it out again
     * ({@link #planToProject}): {@code git read-tree -m -u}, which changes nothing unless it can change it all, then the
     * index put back as it was, so the changes are unstaged. Blocking.
     */
    static Moved toProject(AdeWorktrees.Git git, Path worktree, String branch, Path project) {
        Result r = backResult(git, worktree, branch, project);
        if (r.refusal() != null) {
            return Moved.failed(r.refusal());
        }
        if (!r.files().isEmpty()) {
            ProcessRunner.Result read = git.run(r.projectTop(), true, "read-tree", "-m", "-u", r.head(), r.tree());
            if (!read.ok()) {
                return Moved.failed(tr("ade.handoff.backFailed", AdeWaysBack.why(read)));
            }
            ProcessRunner.Result unstaged = git.run(r.projectTop(), true, "reset", "-q");
            if (!unstaged.ok()) {
                // The files came but stay staged: put the project back as it was (the worktree still has it all).
                git.run(r.projectTop(), true, "read-tree", "-m", "-u", r.tree(), r.head());
                return Moved.failed(tr("ade.handoff.backFailed", AdeWaysBack.why(unstaged)));
            }
        }
        return new Moved(project, null, r.files().size(), true, "");
    }

    /** The project's top and commit, the tree it would have, the files that change, or why not. */
    private record Result(
            Path projectTop,
            String head,
            String tree,
            List<String> files,
            @Nullable String refusal) {
        static Result refused(Path at, String why) {
            return new Result(at, "", "", List.of(), why);
        }
    }

    private static Result backResult(AdeWorktrees.Git git, Path worktree, String branch, Path project) {
        Path projectTop = AdeWaysBack.top(git, project);
        if (projectTop == null) {
            return Result.refused(project, tr("ade.worktree.notRepo", project.toString()));
        }
        Path top = AdeWaysBack.top(git, worktree);
        if (top == null) {
            return Result.refused(project, tr("ade.handoff.noWorktree", worktree.toString()));
        }
        List<String> dirty = AdeWaysBack.changedPaths(git, projectTop);
        if (dirty == null) {
            return Result.refused(project, tr("ade.back.gitFailed", "status"));
        }
        if (!dirty.isEmpty()) {
            return Result.refused(
                    project,
                    tr("ade.handoff.projectDirty", projectTop.toString(), dirty.size(), AdeWaysBack.named(dirty)));
        }
        String head = AdeWaysBack.commit(git, projectTop, "HEAD");
        String tip = GitSafety.isSafeRevision(branch) ? AdeWaysBack.commit(git, top, "HEAD") : null;
        if (head == null || tip == null) {
            return Result.refused(project, tr("ade.worktree.noCommit"));
        }
        String state;
        try {
            state = AdeWaysBack.stateCommit(git, top, tip, "hand off");
        } catch (IOException e) {
            return Result.refused(project, tr("ade.back.gitFailed", e.getMessage()));
        }
        ProcessRunner.Result fork = git.run(projectTop, false, "merge-base", head, state);
        if (!fork.ok() || fork.out().isBlank()) {
            return Result.refused(project, tr("ade.handoff.unrelated", branch));
        }
        ProcessRunner.Result merged = git.run(
                projectTop,
                false,
                "merge-tree",
                "--write-tree",
                "--name-only",
                "--no-messages",
                "--merge-base=" + fork.out().strip(),
                head,
                state);
        List<String> lines = merged.out().lines().toList();
        if (lines.isEmpty() || lines.get(0).isBlank() || (!merged.ok() && merged.exit() != 1)) {
            return Result.refused(project, tr("ade.back.gitFailed", AdeWaysBack.why(merged)));
        }
        String tree = lines.get(0).strip();
        if (!merged.ok()) {
            List<String> conflicts = lines.subList(1, lines.size()).stream()
                    .map(String::strip)
                    .filter(l -> !l.isEmpty())
                    .toList();
            return Result.refused(project, tr("ade.handoff.conflicts", AdeWaysBack.named(conflicts)));
        }
        ProcessRunner.Result changed = git.run(projectTop, false, "diff", "--name-only", "--no-renames", head, tree);
        if (!changed.ok()) {
            return Result.refused(project, tr("ade.back.gitFailed", AdeWaysBack.why(changed)));
        }
        List<String> files = changed.out()
                .lines()
                .map(String::strip)
                .filter(l -> !l.isEmpty())
                .toList();
        return new Result(projectTop, head, tree, files, null);
    }

    /** The stash entry whose message ends with {@code tag}: its commit, or null. */
    private static @Nullable String stashOf(AdeWorktrees.Git git, Path top, String tag) {
        ProcessRunner.Result listed = git.run(top, false, "stash", "list", "--format=%H%x09%gs");
        if (!listed.ok()) {
            return null;
        }
        for (String line : listed.out().split("\n")) {
            int tab = line.indexOf('\t');
            if (tab > 0 && line.substring(tab + 1).endsWith(tag)) {
                String sha = line.substring(0, tab).strip();
                return GitSafety.isSafeRevision(sha) ? sha : null;
            }
        }
        return null;
    }

    /** Drops the stash entry whose commit is {@code sha}, wherever the stack has it now (another may have moved it). */
    private static void drop(AdeWorktrees.Git git, Path top, String sha) {
        ProcessRunner.Result listed = git.run(top, false, "stash", "list", "--format=%H");
        if (!listed.ok()) {
            return;
        }
        int at = listed.out().strip().lines().toList().indexOf(sha);
        if (at >= 0) {
            git.run(top, false, "stash", "drop", "-q", "stash@{" + at + "}");
        }
    }

    /** Removes a worktree just made, with its branch (it has no commit of its own yet). */
    private static void undoWorktree(AdeWorktrees.Git git, AdeWorktrees.Made made) {
        AdeWorktrees.remove(git, made.top(), made.branch(), true, new AdeWorktrees.State(true, false, 0, 0));
    }
}
