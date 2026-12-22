package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.editora.git.GitService;
import com.editora.io.PathContainment;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An ADE session's own Git worktree (docs/ade-worktrees.md, decision 3 of docs/ade-plan.md): a branch
 * {@code agent/<name>} cut from the project's current branch, checked out in a folder beside the repository, named as
 * the IDE's worktree chats are ({@link AgentWorktrees}). Made, measured and removed here with git, blocking: call
 * every method off the FX thread. {@link AdeWorktreeFlow} runs them for the window.
 */
final class AdeWorktrees {

    /**
     * Runs git in a folder on the calling thread; {@code slow} for a command that writes a working tree, {@code env}
     * added to its environment (a snapshot's own index).
     */
    @FunctionalInterface
    interface Git {
        ProcessRunner.Result run(Path dir, boolean slow, Map<String, String> env, String... args);

        /** {@link #run(Path, boolean, Map, String...)} with no environment of its own. */
        default ProcessRunner.Result run(Path dir, boolean slow, String... args) {
            return run(dir, slow, Map.of(), args);
        }
    }

    /** The system's git, as a hardened background command ({@link GitService#runBackground}). */
    static final Git SYSTEM = (dir, slow, env, args) -> GitService.runBackground(dir, slow, env, args);

    /** Why no worktree was made. */
    enum Problem {
        /** The folder is in no Git repository (the dialog offers no switch then; a folder can stop being one). */
        NOT_A_REPO,
        /** The repository has no commit to branch from. */
        NO_COMMIT,
        /** The branch name asked for is taken (a branch, or a folder where its worktree would go). */
        BRANCH_EXISTS,
        /** The base asked for is no branch or commit of the repository. */
        NO_BASE,
        /** {@code git worktree add} failed for another reason; {@link Outcome#detail} has git's words. */
        GIT_ERROR
    }

    /**
     * A worktree made: {@code folder} is where the chat works (the worktree, or the same subfolder of it when the
     * project is a subfolder of its repository), {@code top} the worktree's own top, {@code branch} its new branch,
     * {@code base} the branch (or, on a detached HEAD, the commit) it was cut from, and {@code baseChanges} how many
     * uncommitted changes the project has that the worktree does not (it starts from the last commit).
     */
    record Made(Path folder, Path top, String branch, String base, int baseChanges) {}

    /** What {@link #create} did: {@code made}, or why not ({@code problem}, with {@code detail} to show). */
    record Outcome(@Nullable Made made, @Nullable Problem problem, String detail) {
        static Outcome failed(Problem problem, String detail) {
            return new Outcome(null, problem, detail);
        }
    }

    /**
     * What a worktree holds that removing it would put at stake: {@code uncommitted} changed or new files, and
     * {@code unpushed} commits of its branch that neither its base nor any remote branch has. {@code loose}: commits
     * its HEAD has that no branch and no remote has (the agent detached HEAD and committed); {@code offBranch}: its HEAD
     * is not the session's branch (round-2 review W1). {@code gone}: the folder is no longer there. {@code known} false
     * when git could not be asked: then it is treated as not clean. {@code ignored}: the ignored files and folders in
     * it (git collapses a wholly ignored folder to {@code name/}), which go with it and no snapshot keeps (W6); they
     * do not make it unclean, but the question names them.
     */
    record State(
            boolean known,
            boolean gone,
            int uncommitted,
            int unpushed,
            int loose,
            boolean offBranch,
            List<String> ignored) {
        static final State UNKNOWN = new State(false, false, 0, 0);

        State {
            ignored = List.copyOf(ignored);
        }

        /** A worktree with no ignored file. */
        State(boolean known, boolean gone, int uncommitted, int unpushed, int loose, boolean offBranch) {
            this(known, gone, uncommitted, unpushed, loose, offBranch, List.of());
        }

        /** A worktree on its own branch with no loose commit. */
        State(boolean known, boolean gone, int uncommitted, int unpushed) {
            this(known, gone, uncommitted, unpushed, 0, false);
        }

        /** Whether removing it loses nothing: no uncommitted file, no commit only it has, HEAD on its branch. */
        boolean clean() {
            return known && uncommitted == 0 && unpushed == 0 && loose == 0 && !offBranch;
        }
    }

    private AdeWorktrees() {}

    /**
     * Whether {@code folder} is inside a Git working tree, by looking for {@code .git} up the tree (a folder, or the
     * file a worktree or submodule has) — no process. Decides whether the New session dialog shows its worktree
     * switch. A few {@code stat}s.
     */
    static boolean inGitRepo(@Nullable Path folder) {
        if (folder == null) {
            return false;
        }
        for (Path at = folder.toAbsolutePath().normalize(); at != null; at = at.getParent()) {
            if (Files.exists(at.resolve(".git"))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Makes the worktree for a chat in {@code folder} that will work on {@code task}: on {@code agent/<name>}, the name
     * from {@code name} when it is given (taken: {@link Problem#BRANCH_EXISTS}), else from the task's first words, the
     * first of {@code name}, {@code name-2}, … that no branch and no folder has. Cut from the branch checked out in
     * the project, or its commit when HEAD is detached, unless {@code base} names another branch or commit (not one:
     * {@link Problem#NO_BASE}). Blocking.
     */
    static Outcome create(Git git, Path folder, String task, @Nullable String name, @Nullable String base) {
        return create(git, folder, task, name, base, AgentWorktrees.BRANCH_PREFIX);
    }

    /**
     * {@link #create(Git, Path, String, String, String)} on a branch {@code prefix + name} (the ADE's branch prefix
     * setting, checked already: {@link AgentWorktrees#prefixOf}; may be empty). Blocking.
     */
    static Outcome create(
            Git git, Path folder, String task, @Nullable String name, @Nullable String base, String prefix) {
        ProcessRunner.Result top = git.run(folder, false, "rev-parse", "--show-toplevel");
        if (!top.ok() || top.out().isBlank()) {
            return Outcome.failed(Problem.NOT_A_REPO, tr("ade.worktree.notRepo", folder.toString()));
        }
        Path repo = Path.of(top.out().strip()).toAbsolutePath().normalize();
        // Git names the top by its real path (macOS: /private/var for /var; on Windows the spelling can differ too), so
        // the folder is compared by its real path as well, or a subfolder project would work at the top.
        Path realRepo = real(repo);
        Path inRepo = real(folder);
        Path relative = inRepo.startsWith(realRepo) ? realRepo.relativize(inRepo) : Path.of("");
        ProcessRunner.Result hasCommit = git.run(repo, false, "rev-parse", "--verify", "--quiet", "HEAD^{commit}");
        if (!hasCommit.ok()) {
            return Outcome.failed(Problem.NO_COMMIT, tr("ade.worktree.noCommit"));
        }
        String from;
        if (base != null && !base.isBlank()) {
            from = base.strip();
            if (!com.editora.git.GitSafety.isSafeRevision(from)
                    || !git.run(repo, false, "rev-parse", "--verify", "--quiet", from + "^{commit}")
                            .ok()) {
                return Outcome.failed(Problem.NO_BASE, tr("ade.worktree.noBase", from));
            }
        } else {
            ProcessRunner.Result head = git.run(repo, false, "symbolic-ref", "--short", "-q", "HEAD");
            from = head.ok() ? head.out().strip() : "";
            if (from.isEmpty()) {
                ProcessRunner.Result commit = git.run(repo, false, "rev-parse", "--verify", "--quiet", "HEAD");
                from = commit.ok() ? commit.out().strip() : "";
            }
            if (from.isEmpty()) {
                return Outcome.failed(Problem.NO_COMMIT, tr("ade.worktree.noCommit"));
            }
        }
        String asked = name == null || name.isBlank() ? null : name;
        boolean named = asked != null;
        AgentWorktrees.Place place;
        ProcessRunner.Result added;
        int changes = changedFiles(git, repo);
        // A name taken between the look and the add (a second New session with the same words, at once) is looked for
        // once more, as name-2 (W14). A name you gave is yours: taken, it is refused.
        for (int attempt = 0; ; attempt++) {
            Set<String> branches = takenBranches(git, repo);
            if (asked != null) {
                String clean = AgentWorktrees.typed(asked);
                AgentWorktrees.Place wanted = AgentWorktrees.placeNamed(repo, clean, prefix, p -> false);
                if (branches.contains(wanted.branch()) || Files.exists(wanted.folder())) {
                    return Outcome.failed(Problem.BRANCH_EXISTS, tr("ade.worktree.branchExists", wanted.branch()));
                }
                place = wanted;
            } else {
                place = AgentWorktrees.place(
                        repo, task, prefix, p -> branches.contains(p.branch()) || Files.exists(p.folder()));
            }
            added = git.run(
                    repo,
                    true,
                    GitService.guarded(
                            List.of("worktree", "add", "-b", place.branch()),
                            place.folder().toString(),
                            from));
            if (added.ok() || named || attempt > 0 || !alreadyExists(added)) {
                break;
            }
        }
        if (!added.ok()) {
            String why = added.message().strip();
            if (alreadyExists(added)) {
                return Outcome.failed(Problem.BRANCH_EXISTS, tr("ade.worktree.branchExists", place.branch()));
            }
            dropHalfMade(git, repo, place.branch(), from);
            return Outcome.failed(Problem.GIT_ERROR, tr("ade.worktree.failed", why.isEmpty() ? "git" : why));
        }
        Path made = place.folder().toAbsolutePath().normalize();
        Path chat = relative.toString().isEmpty() ? made : made.resolve(relative);
        return new Outcome(new Made(chat, made, place.branch(), from, Math.max(0, changes)), null, "");
    }

    /**
     * The repository's top folder {@code top}, as {@code git rev-parse --show-toplevel} names it (its real path), in
     * {@code folder}'s own spelling: the ancestor of {@code folder} that is {@code top}. Git resolves links, so under a
     * linked folder (macOS: {@code /var} is {@code /private/var}) its top shares no prefix with the folder as the
     * window holds it, and a file Git names under it was never under the folder. {@code top} itself when no ancestor
     * of {@code folder} is it (the link is below the top). Blocking: resolves links.
     */
    static Path topAsFolderSpells(Path folder, Path top) {
        Path given = folder.toAbsolutePath().normalize();
        Path t = top.toAbsolutePath().normalize();
        if (given.startsWith(t)) {
            return t;
        }
        Path realTop = real(t);
        Path realFolder = real(given);
        if (!realFolder.startsWith(realTop)) {
            return t;
        }
        int below = realFolder.getNameCount() - realTop.getNameCount();
        Path up = given;
        for (int i = 0; i < below && up != null; i++) {
            up = up.getParent();
        }
        return up != null && real(up).equals(realTop) ? up : t;
    }

    /** {@code p}'s real path, its missing tail kept; its absolute normal form when even that cannot be resolved. */
    static Path real(Path p) {
        try {
            return PathContainment.realOrNearest(p);
        } catch (IOException | RuntimeException e) {
            return p.toAbsolutePath().normalize();
        }
    }

    /**
     * Deletes {@code branch} after a {@code worktree add -b} that failed: git makes the branch before it checks the
     * files out, so a checkout that failed (disk full, a path too long) leaves it, and a retry under the same name is
     * refused (ADE review round 2, W6). Only while the branch is still at {@code from} and no worktree has it out —
     * that is, the one this create made; a branch someone made meanwhile elsewhere stays. Blocking.
     */
    private static void dropHalfMade(Git git, Path repo, String branch, String from) {
        ProcessRunner.Result at = git.run(repo, false, "rev-parse", "--verify", "--quiet", "refs/heads/" + branch);
        ProcessRunner.Result base = git.run(repo, false, "rev-parse", "--verify", "--quiet", from + "^{commit}");
        if (!at.ok() || !base.ok() || !at.out().strip().equals(base.out().strip())) {
            return;
        }
        ProcessRunner.Result trees = git.run(repo, false, "worktree", "list", "--porcelain");
        if (!trees.ok() || trees.out().lines().anyMatch(l -> l.strip().equals("branch refs/heads/" + branch))) {
            return;
        }
        git.run(repo, false, "branch", "-D", branch);
    }

    /** What removing the worktree at {@code folder} (on {@code branch}, cut from {@code base}) would lose. Blocking. */
    static State state(Git git, Path folder, String branch, @Nullable String base) {
        if (!Files.isDirectory(folder)) {
            return new State(true, true, 0, 0);
        }
        int changed = changedFiles(git, folder);
        if (changed < 0) {
            return State.UNKNOWN;
        }
        List<String> args = new java.util.ArrayList<>(List.of("rev-list", "--count", branch, "--not", "--remotes"));
        if (base != null && !base.isBlank() && com.editora.git.GitSafety.isSafeRevision(base)) {
            args.add(base);
        }
        if (!com.editora.git.GitSafety.isSafeRevision(branch)) {
            return State.UNKNOWN;
        }
        ProcessRunner.Result count = git.run(folder, false, args.toArray(String[]::new));
        if (!count.ok()) {
            return State.UNKNOWN;
        }
        // What HEAD holds that no branch does: the agent may have detached HEAD (or moved to another branch) and
        // committed there; removing the worktree drops its HEAD and reflog, the only refs to those commits (W1).
        ProcessRunner.Result looseCount =
                git.run(folder, false, "rev-list", "--count", "HEAD", "--not", "--branches", "--remotes");
        ProcessRunner.Result head = git.run(folder, false, "symbolic-ref", "-q", "HEAD");
        if (!looseCount.ok()) {
            return State.UNKNOWN;
        }
        boolean offBranch = !head.ok() || !head.out().strip().equals("refs/heads/" + branch);
        try {
            return new State(
                    true,
                    false,
                    changed,
                    Integer.parseInt(count.out().strip()),
                    Integer.parseInt(looseCount.out().strip()),
                    offBranch,
                    ignoredFiles(git, folder));
        } catch (NumberFormatException e) {
            return State.UNKNOWN;
        }
    }

    /**
     * The ignored files and folders of the working tree at {@code dir} ({@code .env}, local data, build output), a
     * wholly ignored folder once as {@code name/}; empty when git cannot say. What removing it deletes that no
     * snapshot keeps (W6). Blocking.
     */
    static List<String> ignoredFiles(Git git, Path dir) {
        ProcessRunner.Result r =
                git.run(dir, false, "ls-files", "-z", "--others", "--ignored", "--exclude-standard", "--directory");
        if (!r.ok()) {
            return List.of();
        }
        List<String> out = new java.util.ArrayList<>();
        for (String entry : r.out().split("\u0000")) {
            if (!entry.isBlank()) {
                out.add(entry.strip());
            }
        }
        return out;
    }

    /**
     * How many commits {@code branch} has that {@code base} does not, asked in {@code folder}: what makes a done chat
     * ready to merge (decision 8, docs/ade-plan.md). -1 when git could not say (no folder, an unsafe name, a branch
     * gone). Blocking.
     */
    static int unmerged(Git git, Path folder, String branch, String base) {
        return unmerged(git, folder, branch, base, null);
    }

    /**
     * As {@link #unmerged(Git, Path, String, String)}, not counting the commits reachable from {@code wentBack} either
     * (null: none): a branch squashed or cherry-picked into its base has commits the base lacks as such, though their
     * changes are there.
     */
    static int unmerged(Git git, Path folder, String branch, String base, @Nullable String wentBack) {
        if (!Files.isDirectory(folder)
                || !com.editora.git.GitSafety.isSafeRevision(branch)
                || !com.editora.git.GitSafety.isSafeRevision(base)
                || wentBack != null && !com.editora.git.GitSafety.isSafeRevision(wentBack)) {
            return -1;
        }
        ProcessRunner.Result count = wentBack == null
                ? git.run(folder, false, "rev-list", "--count", branch, "--not", base)
                : git.run(folder, false, "rev-list", "--count", branch, "--not", base, wentBack);
        if (!count.ok()) {
            return -1;
        }
        try {
            return Integer.parseInt(count.out().strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** What {@link #remove} did: removed or not, with git's words when not, and whether its branch went too. */
    record Removed(boolean ok, boolean branchDeleted, String detail) {}

    /**
     * Removes the worktree whose folder (or a folder in it) is {@code folder}: {@code git worktree remove}, with
     * {@code --force} when {@code force} (its uncommitted files go). {@code branch} is the session's own, as its record
     * names it: the caller never passes another. Its branch goes too when no commit is only on it
     * ({@code state.unpushed} 0) and the worktree's HEAD was on it: nothing is lost then. A branch with commits of its
     * own, or of a worktree whose HEAD had moved off it, is kept. Blocking.
     */
    static Removed remove(Git git, Path folder, String branch, boolean force, State state) {
        Path top = folder;
        ProcessRunner.Result found = git.run(folder, false, "rev-parse", "--show-toplevel");
        if (found.ok() && !found.out().isBlank()) {
            top = Path.of(found.out().strip());
        }
        // Run in the repository's own git folder, never in the worktree: git refuses to remove the worktree it runs in
        // (and Windows holds it). Not in that folder's parent, which is no repository when the repository is bare
        // and its worktrees sit beside it (W8).
        ProcessRunner.Result common = git.run(top, false, "rev-parse", "--git-common-dir");
        Path from = null;
        if (common.ok() && !common.out().isBlank()) {
            from = top.resolve(common.out().strip()).toAbsolutePath().normalize();
        }
        if (from == null) {
            return new Removed(false, false, common.message().strip());
        }
        ProcessRunner.Result removed = git.run(
                from,
                true,
                GitService.guarded(
                        force ? List.of("worktree", "remove", "--force") : List.of("worktree", "remove"),
                        top.toString()));
        if (!removed.ok()) {
            return new Removed(false, false, removed.message().strip());
        }
        boolean deleted = false;
        // A HEAD off the branch keeps the branch: a snapshot made from that HEAD is restored beside it (W1).
        // The branch is the session's own, as its record names it (whatever prefix it was made with: G14); never by
        // its prefix, which the user may change. Git refuses to delete one a worktree still has checked out.
        if (state.known()
                && state.unpushed() == 0
                && !state.offBranch()
                && !branch.isBlank()
                && com.editora.git.GitSafety.isSafeRevision(branch)) {
            deleted = git.run(from, false, GitService.guarded(List.of("branch", "-D"), branch))
                    .ok();
        }
        return new Removed(true, deleted, "");
    }

    /** Whether {@code git worktree add} failed because its branch or folder is taken. */
    private static boolean alreadyExists(ProcessRunner.Result r) {
        return r.message().toLowerCase(Locale.ROOT).contains("already exists");
    }

    /**
     * The branch names a new agent worktree must not take: the local branches, and each remote branch's name without
     * its remote ({@code origin/agent/fix} → {@code agent/fix}). An old chat's branch deleted here after its pull
     * request merged is still on the remote, and a new chat that took its name would be shown that pull request (ADE
     * full review 2026-12-10, W2). Blocking.
     */
    static Set<String> takenBranches(Git git, Path repo) {
        Set<String> out = localBranches(git, repo);
        ProcessRunner.Result r = git.run(repo, false, "for-each-ref", "--format=%(refname)", "refs/remotes/");
        if (r.ok()) {
            for (String line : r.out().split("\n")) {
                String ref = line.strip();
                if (!ref.startsWith("refs/remotes/")) {
                    continue;
                }
                String rest = ref.substring("refs/remotes/".length());
                int slash = rest.indexOf('/');
                if (slash > 0 && slash < rest.length() - 1) {
                    String branch = rest.substring(slash + 1);
                    if (!branch.equals("HEAD")) {
                        out.add(branch);
                    }
                }
            }
        }
        return out;
    }

    /** The repository's local branch names. */
    static Set<String> localBranches(Git git, Path repo) {
        ProcessRunner.Result r = git.run(repo, false, "for-each-ref", "--format=%(refname:short)", "refs/heads/");
        Set<String> out = new HashSet<>();
        if (r.ok()) {
            for (String line : r.out().split("\n")) {
                if (!line.isBlank()) {
                    out.add(line.strip());
                }
            }
        }
        return out;
    }

    /** How many files are changed, staged or new (not ignored) in the working tree at {@code dir}; -1 unknown. */
    static int changedFiles(Git git, Path dir) {
        ProcessRunner.Result r = git.run(dir, false, "status", "--porcelain", "--untracked-files=normal");
        if (!r.ok()) {
            return -1;
        }
        int n = 0;
        for (String line : r.out().split("\n")) {
            if (!line.isBlank()) {
                n++;
            }
        }
        return n;
    }
}
