package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.editora.git.GitSafety;
import com.editora.git.GitService;
import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A session worktree's snapshot (docs/ade-worktrees.md, "Snapshots"): before Editora removes a session's worktree, its
 * whole state is kept in a ref, {@code refs/editora/snapshots/<session id>}, and reopening the session makes the
 * worktree again from it. Blocking git: call every method off the FX thread.
 *
 * <p>The ref points at a commit made the way {@code git stash} makes one, but never on the shared stash stack: its
 * tree is the working tree, uncommitted and new files included (ignored files are not), its first parent the commit
 * the worktree had checked out, and its second, when the index could be written, a commit of the index (what was
 * staged). The commit's message names the session, the branch, the base and the worktree's folder. It is Editora's
 * commit, under Editora's name, so it needs no user identity.
 */
final class AdeWorktreeSnapshots {

    /** Where the snapshot refs live. */
    static final String PREFIX = "refs/editora/snapshots/";

    /** Who the snapshot commits are by: Editora, not you (and a repository with no user configured works). */
    static final Map<String, String> IDENTITY = Map.of(
            "GIT_AUTHOR_NAME", "Editora",
            "GIT_AUTHOR_EMAIL", "editora@localhost",
            "GIT_COMMITTER_NAME", "Editora",
            "GIT_COMMITTER_EMAIL", "editora@localhost");

    private AdeWorktreeSnapshots() {}

    /** The most snapshots one session keeps side by side ({@code <id>}, {@code <id>-2}, …). */
    static final int MAX_PER_SESSION = 50;

    /** The ref of {@code sessionId}'s snapshot. Its dots become underscores, so no id makes an invalid ref name. */
    static String ref(String sessionId) {
        return PREFIX + sessionId.replace('.', '_');
    }

    /** Why a worktree could not be made again. */
    enum Problem {
        /** The session's project is in no Git repository any more. */
        NOT_A_REPO,
        /** The snapshot ref is not there (deleted, or the repository is another one). */
        NO_SNAPSHOT,
        /** Something is already in the worktree's folder. */
        FOLDER_TAKEN,
        /** The session's branch is gone: nothing to make its worktree from (no snapshot either). */
        NO_BRANCH,
        /** Git failed; {@link Restored#detail} has its words. */
        GIT_ERROR
    }

    /**
     * A worktree made again: {@code folder} is where the chat works (the same subfolder of the worktree as its
     * project is of its repository), {@code branch} and {@code base} as before; or why not ({@code problem}).
     * {@code detached}: it came back on a detached HEAD, where the worktree's HEAD was, because {@code branch} is
     * elsewhere now (it moved on, or the HEAD had left it); the window says so (W10).
     */
    record Restored(
            @Nullable Path folder,
            String branch,
            String base,
            @Nullable Problem problem,
            String detail,
            boolean detached) {
        Restored(@Nullable Path folder, String branch, String base, @Nullable Problem problem, String detail) {
            this(folder, branch, base, problem, detail, false);
        }

        static Restored failed(Problem problem, String detail) {
            return new Restored(null, "", "", problem, detail);
        }
    }

    /**
     * Saves the worktree that holds {@code folder} as {@code record}'s snapshot and answers its ref. Changes nothing
     * in the worktree, its index or the stash. Throws, with git's words, when it cannot: then nothing may be removed.
     */
    static String save(AdeWorktrees.Git git, Path folder, SessionRecord record) throws IOException {
        ProcessRunner.Result found = git.run(folder, false, "rev-parse", "--show-toplevel");
        if (!found.ok() || found.out().isBlank()) {
            throw new IOException(tr("ade.worktree.snapshot.failed", why(found)));
        }
        Path top = Path.of(found.out().strip());
        String head = commit(git, top, "HEAD");
        if (head == null) {
            throw new IOException(tr("ade.worktree.snapshot.failed", "HEAD"));
        }
        List<String> parents = new ArrayList<>(List.of("-p", head));
        // What was staged, as git stash keeps it: a commit of the index's tree. An index git cannot write as a tree
        // (a merge left half done) is not kept; the working tree still is.
        ProcessRunner.Result index = git.run(top, false, "write-tree");
        if (index.ok() && !index.out().isBlank()) {
            ProcessRunner.Result staged = git.run(
                    top, false, IDENTITY, "commit-tree", index.out().strip(), "-p", head, "-m", "index of " + head);
            if (staged.ok() && !staged.out().isBlank()) {
                parents.addAll(List.of("-p", staged.out().strip()));
            }
        }
        // The working tree, new files included, through an index of its own: the worktree's index is not touched.
        Path scratch = Files.createTempDirectory("editora-snapshot");
        try {
            Map<String, String> own = Map.of(
                    "GIT_INDEX_FILE", scratch.resolve("index").toAbsolutePath().toString());
            ProcessRunner.Result read = git.run(top, false, own, "read-tree", head);
            ProcessRunner.Result added =
                    read.ok() ? git.run(top, true, own, GitService.guarded(List.of("add", "-A"), ".")) : read;
            ProcessRunner.Result tree = added.ok() ? git.run(top, false, own, "write-tree") : added;
            if (!tree.ok() || tree.out().isBlank()) {
                throw new IOException(tr("ade.worktree.snapshot.failed", why(tree)));
            }
            List<String> args =
                    new ArrayList<>(List.of("commit-tree", tree.out().strip()));
            args.addAll(parents);
            args.addAll(List.of("-m", message(record, top)));
            ProcessRunner.Result made = git.run(top, false, IDENTITY, args.toArray(String[]::new));
            if (!made.ok() || made.out().isBlank()) {
                throw new IOException(tr("ade.worktree.snapshot.failed", why(made)));
            }
            // Create-only: a second snapshot of the same session (its worktree removed again, after a hand off back,
            // say) gets a name of its own instead of overwriting the first, which may be the only copy of its work
            // (W5).
            ProcessRunner.Result kept = null;
            for (int n = 1; n <= MAX_PER_SESSION; n++) {
                String ref = n == 1 ? ref(record.id()) : ref(record.id()) + "-" + n;
                kept = git.run(top, false, "update-ref", ref, made.out().strip(), "");
                if (kept.ok()) {
                    return ref;
                }
                if (commit(git, top, ref) == null) {
                    break; // not taken: git failed for another reason
                }
            }
            throw new IOException(tr("ade.worktree.snapshot.failed", kept == null ? "update-ref" : why(kept)));
        } finally {
            deleteQuietly(scratch);
        }
    }

    /** Deletes the scratch folder and what git left in it (the index, maybe its lock). */
    private static void deleteQuietly(Path dir) {
        try (var files = Files.list(dir)) {
            for (Path f : files.toList()) {
                Files.deleteIfExists(f);
            }
            Files.deleteIfExists(dir);
        } catch (IOException | RuntimeException e) {
            dir.toFile().deleteOnExit(); // a temp folder: the system cleans it up anyway
        }
    }

    /** The snapshot commit's message: what reopening the session needs to make the worktree again. Pure. */
    static String message(SessionRecord record, Path top) {
        return "Editora: snapshot of a session's worktree\n\n"
                + "session: " + record.id() + "\n"
                + "branch: " + (record.branch() == null ? "" : record.branch()) + "\n"
                + "base: " + (record.baseBranch() == null ? "" : record.baseBranch()) + "\n"
                + "folder: " + top.toAbsolutePath().normalize() + "\n";
    }

    /** The value of {@code field} in a snapshot's message ({@code field: value}), or "" when it has none. Pure. */
    static String field(String message, String field) {
        for (String line : message.split("\n")) {
            if (line.startsWith(field + ": ")) {
                return line.substring(field.length() + 2).strip();
            }
        }
        return "";
    }

    /**
     * Makes {@code record}'s worktree again from its snapshot: in the folder it had, on its branch (made again from the
     * snapshot's commit when it was deleted), with the files as they were (changed, deleted and new ones) and what was
     * staged staged again. The ref is deleted once the worktree is back. A failure half-way takes back what it made.
     */
    static Restored restore(AdeWorktrees.Git git, SessionRecord record) {
        return restore(git, record, AgentWorktrees.BRANCH_PREFIX);
    }

    /**
     * {@link #restore(AdeWorktrees.Git, SessionRecord)}, with the branch prefix in force ({@code prefix}): with no
     * folder in the snapshot, the worktree's folder is named for its branch after that prefix
     * ({@link AgentWorktrees#nameOf}).
     */
    static Restored restore(AdeWorktrees.Git git, SessionRecord record, String prefix) {
        String ref = record.worktreeSnapshot();
        if (ref == null || !ref.startsWith(PREFIX) || !GitSafety.isSafeRevision(ref)) {
            return Restored.failed(Problem.NO_SNAPSHOT, tr("ade.worktree.restore.noSnapshot"));
        }
        Path project = Path.of(record.projectFolder());
        ProcessRunner.Result top = git.run(project, false, "rev-parse", "--show-toplevel");
        if (!top.ok() || top.out().isBlank()) {
            return Restored.failed(Problem.NOT_A_REPO, tr("ade.worktree.notRepo", project.toString()));
        }
        Path repo = Path.of(top.out().strip()).toAbsolutePath().normalize();
        String snapshot = commit(git, repo, ref);
        if (snapshot == null) {
            return Restored.failed(Problem.NO_SNAPSHOT, tr("ade.worktree.restore.noSnapshot"));
        }
        ProcessRunner.Result log = git.run(repo, false, "log", "-1", "--format=%B", snapshot);
        String message = log.ok() ? log.out() : "";
        String branch = field(message, "branch");
        if (branch.isEmpty() && record.branch() != null) {
            branch = record.branch();
        }
        String base = field(message, "base");
        if (base.isEmpty() && record.baseBranch() != null) {
            base = record.baseBranch();
        }
        String folderText = field(message, "folder");
        if (!sessionBranch(branch, record) || !GitSafety.isSafeRevision(branch)) {
            return Restored.failed(Problem.NO_SNAPSHOT, tr("ade.worktree.restore.noSnapshot"));
        }
        Path folder = folderText.isEmpty()
                ? AgentWorktrees.placeNamed(
                                repo, AgentWorktrees.typed(AgentWorktrees.nameOf(branch, prefix)), p -> false)
                        .folder()
                : Path.of(folderText);
        if (Files.exists(folder)) {
            return Restored.failed(Problem.FOLDER_TAKEN, tr("ade.worktree.restore.folderTaken", folder.toString()));
        }
        String parent = commit(git, repo, snapshot + "^1");
        if (parent == null) {
            return Restored.failed(Problem.NO_SNAPSHOT, tr("ade.worktree.restore.noSnapshot"));
        }
        String tip = commit(git, repo, "refs/heads/" + branch);
        boolean branchThere = tip != null;
        // The worktree's HEAD had left the branch (detached, or another branch): HEAD comes back where it was, so its
        // commits stay reachable; the branch is left as it is (round-2 review W1).
        boolean detached = branchThere && !parent.equals(tip);
        String[] add;
        if (detached) {
            add = GitService.guarded(List.of("worktree", "add", "--detach"), folder.toString(), parent);
        } else if (branchThere) {
            add = GitService.guarded(List.of("worktree", "add"), folder.toString(), branch);
        } else {
            add = GitService.guarded(List.of("worktree", "add", "-b", branch), folder.toString(), parent);
        }
        ProcessRunner.Result added = git.run(repo, true, add);
        if (!added.ok()) {
            return Restored.failed(Problem.GIT_ERROR, tr("ade.worktree.failed", why(added)));
        }
        ProcessRunner.Result files = git.run(
                folder, true, GitService.guarded(List.of("restore", "--source=" + snapshot, "--worktree"), "."));
        String staged = files.ok() ? commit(git, repo, snapshot + "^2") : null;
        ProcessRunner.Result index = staged == null
                ? files
                : git.run(folder, true, GitService.guarded(List.of("restore", "--source=" + staged, "--staged"), "."));
        if (!files.ok() || !index.ok()) {
            // Take back the half-made worktree (and a branch made for it): the snapshot stays for another try.
            git.run(repo, true, GitService.guarded(List.of("worktree", "remove", "--force"), folder.toString()));
            if (!branchThere) {
                git.run(repo, false, GitService.guarded(List.of("branch", "-D"), branch));
            }
            return Restored.failed(Problem.GIT_ERROR, tr("ade.worktree.failed", why(files.ok() ? index : files)));
        }
        git.run(repo, false, "update-ref", "-d", ref, snapshot);
        return new Restored(chatFolder(repo, project, folder), branch, base, null, "", detached);
    }

    /**
     * Makes {@code record}'s removed worktree again from its branch, with no snapshot (round-2 review W3): {@code git
     * worktree add} of the branch in the folder its name gives. The branch must still be there. Blocking.
     */
    static Restored remake(AdeWorktrees.Git git, SessionRecord record) {
        return remake(git, record, AgentWorktrees.BRANCH_PREFIX);
    }

    /**
     * {@link #remake(AdeWorktrees.Git, SessionRecord)}, the folder named for the branch after {@code prefix}, the one
     * in force ({@link AgentWorktrees#nameOf}).
     */
    static Restored remake(AdeWorktrees.Git git, SessionRecord record, String prefix) {
        String branch = record.branch() == null ? "" : record.branch();
        if (!sessionBranch(branch, record) || !GitSafety.isSafeRevision(branch)) {
            return Restored.failed(Problem.NO_BRANCH, tr("ade.worktree.remake.noBranch"));
        }
        Path project = Path.of(record.projectFolder());
        ProcessRunner.Result top = git.run(project, false, "rev-parse", "--show-toplevel");
        if (!top.ok() || top.out().isBlank()) {
            return Restored.failed(Problem.NOT_A_REPO, tr("ade.worktree.notRepo", project.toString()));
        }
        Path repo = Path.of(top.out().strip()).toAbsolutePath().normalize();
        if (commit(git, repo, "refs/heads/" + branch) == null) {
            return Restored.failed(Problem.NO_BRANCH, tr("ade.worktree.remake.branchGone", branch));
        }
        Path folder = AgentWorktrees.placeNamed(
                        repo, AgentWorktrees.typed(AgentWorktrees.nameOf(branch, prefix)), p -> false)
                .folder();
        if (Files.exists(folder)) {
            return Restored.failed(Problem.FOLDER_TAKEN, tr("ade.worktree.restore.folderTaken", folder.toString()));
        }
        ProcessRunner.Result added =
                git.run(repo, true, GitService.guarded(List.of("worktree", "add"), folder.toString(), branch));
        if (!added.ok()) {
            return Restored.failed(Problem.GIT_ERROR, tr("ade.worktree.failed", why(added)));
        }
        String base = record.baseBranch() == null ? "" : record.baseBranch();
        return new Restored(chatFolder(repo, project, folder), branch, base, null, "");
    }

    /**
     * Whether {@code branch} is session {@code record}'s own: the branch its record names (made with whatever prefix
     * was in force then, G14), and never its base. Found by the record, not by a prefix the user may have changed
     * since. Pure.
     */
    static boolean sessionBranch(String branch, SessionRecord record) {
        if (branch.isBlank()) {
            return false;
        }
        String recorded = record.branch();
        if (recorded != null && !recorded.isBlank() && !recorded.equals(branch)) {
            return false;
        }
        return !branch.equals(record.baseBranch());
    }

    /** The chat's folder in the worktree at {@code folder}: the project's own subfolder of {@code repo}, if any. */
    private static Path chatFolder(Path repo, Path project, Path folder) {
        // By real path on both sides, as AdeWorktrees.create does: git names the top by its real one.
        Path realRepo = AdeWorktrees.real(repo);
        Path inRepo = AdeWorktrees.real(project);
        Path relative = inRepo.startsWith(realRepo) ? realRepo.relativize(inRepo) : Path.of("");
        return relative.toString().isEmpty() ? folder : folder.resolve(relative);
    }

    /** Deletes {@code ref} in the repository at {@code dir}, if it is a snapshot's. Blocking. */
    static boolean drop(AdeWorktrees.Git git, Path dir, String ref) {
        return ref.startsWith(PREFIX)
                && GitSafety.isSafeRevision(ref)
                && git.run(dir, false, "update-ref", "-d", ref).ok();
    }

    /** The commit {@code revision} names in {@code dir}, or null. */
    private static @Nullable String commit(AdeWorktrees.Git git, Path dir, String revision) {
        ProcessRunner.Result r = git.run(dir, false, "rev-parse", "--verify", "--quiet", revision + "^{commit}");
        return r.ok() && !r.out().isBlank() ? r.out().strip() : null;
    }

    private static String why(ProcessRunner.Result r) {
        String m = r.message().strip();
        return m.isEmpty() ? "git" : m;
    }
}
