package com.editora.ui;

import java.io.IOError;
import java.nio.file.FileSystems;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

import com.editora.command.TextInputKeymap;
import com.editora.editor.UiZoom;
import com.editora.git.GitFormat;
import com.editora.git.GitOutcome;
import com.editora.git.GitPullMode;
import com.editora.git.GitRefNames;
import com.editora.git.GitRemotes;
import com.editora.git.GitSafety;
import com.editora.git.GitService;
import com.editora.git.GitWorktrees;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Branch, remote and work-tree management for a window: delete / rename / merge / rebase / new-branch-from /
 * upstream / compare / checkout-by-name, the push variants (force-with-lease, push to another remote or
 * name, tags, and the answer to a rejected push), the remotes manager and the work-trees manager.
 *
 * <p>Rules it owns:
 * <ul>
 *   <li>Every command runs in the repository root captured when the user asked — before any picker, prompt
 *       or confirmation, during which another repository can become the active one.
 *   <li>Every name that reaches git is checked first ({@link GitSafety#isSafeRevision}, and
 *       {@link GitRefNames} for a name the user typed) and is placed after {@code --end-of-options}
 *       ({@link GitService#guarded}); {@code checkout} takes its revision before a closing {@code --} instead,
 *       which every supported git reads the same way.
 *   <li>A command that may rewrite working-tree files (merge, rebase, checkout, pull, removing a work tree)
 *       goes through {@link GitCoordinator#aroundWorkingTreeMutation}, so pending saves are superseded and
 *       clean buffers reload, exactly as a branch switch does. The rest only move refs or configuration.
 *   <li>A merge, rebase or pull that stops on conflicts is not a failure ({@link GitOutcome#CONFLICT}): git's
 *       own message is shown with "resolve them and continue", never the "command failed" dialog.
 *   <li>Nothing is destroyed without the danger-styled confirmation naming what is lost
 *       ({@link GitCoordinator#confirmDestructive}); a force push is always {@code --force-with-lease}, and is
 *       offered only as the answer to a rejected push, beside Pull, Then Push (Pauta CONF-11).
 * </ul>
 *
 * <p>Built from {@link GitWindowCoordinator}'s host; everything else it needs comes from the Git engine
 * ({@link GitCoordinator}) and its {@link CoordinatorHost}, resolved when a command runs.
 */
final class GitBranchCoordinator {

    /** What a ref offered in a picker is. */
    enum RefKind {
        LOCAL,
        REMOTE,
        TAG
    }

    /** A ref offered in a picker. */
    record Ref(String name, RefKind kind) {}

    private final GitWindowCoordinator.Host windowHost;

    /** Opens a folder as a project in its own window; installed by the command registrar. */
    private Consumer<Path> windowOpener = folder -> {};

    /** Told the folder of each work tree Editora removed or pruned; installed by the command registrar. */
    private Consumer<Path> worktreeGone = folder -> {};

    GitBranchCoordinator(GitWindowCoordinator.Host windowHost) {
        this.windowHost = windowHost;
    }

    void setWindowOpener(Consumer<Path> opener) {
        windowOpener = opener == null ? folder -> {} : opener;
    }

    /** Installs what to do once a work tree is removed or pruned (its folder is handed on). */
    void setWorktreeGone(Consumer<Path> listener) {
        worktreeGone = listener == null ? folder -> {} : listener;
    }

    private GitCoordinator git() {
        return windowHost.git();
    }

    private CoordinatorHost ui() {
        return git().host();
    }

    private GitService service() {
        return git().service();
    }

    /** The active repository root, or null after reporting that there is none. */
    private @Nullable Path rootOrReport() {
        return git().reportIfNoRepo() ? null : git().repoRoot();
    }

    private static String nz(String text) {
        return text == null ? "" : text;
    }

    // --- running -----------------------------------------------------------------------------------

    /** Shows {@code git <subcommand>…} in the background-task segment until the command reports back. */
    private Consumer<ProcessRunner.Result> tracked(String[] args, Consumer<ProcessRunner.Result> onResult) {
        AutoCloseable task =
                ui().startBackgroundTask(tr("status.gitRunning", "git " + GitCoordinator.subcommand(args)));
        return result -> {
            try {
                task.close();
            } catch (Exception ignored) {
                // the indicator handle has nothing to fail with; never let it swallow the result
            }
            onResult.accept(result);
        };
    }

    /** A command that moves refs or configuration only (branch -d/-m, remote add, worktree add…). */
    private void runLocal(Path root, String[] args, Consumer<ProcessRunner.Result> report) {
        service()
                .runWorktreeMutation(
                        root,
                        tracked(args, result -> {
                            report.accept(result);
                            git().afterMutation(root);
                        }),
                        args);
    }

    /** A command that may rewrite working-tree files: the same boundary a branch switch goes through. */
    private void runTree(Path root, String[] args, Consumer<ProcessRunner.Result> report) {
        git().aroundWorkingTreeMutation(
                        root, done -> service().runWorktreeMutation(root, tracked(args, done), args), report, null);
    }

    /** A command that talks to a remote and leaves the working tree alone (push, fetch, remote prune). */
    private void runRemote(Path root, String[] args, Consumer<ProcessRunner.Result> report) {
        service()
                .runNetwork(
                        root,
                        tracked(args, result -> {
                            report.accept(result);
                            git().afterMutation(root);
                        }),
                        args);
    }

    /** Refuses (after reporting) a name git would read as an option or that holds a control character. */
    private boolean unsafe(String name) {
        if (GitSafety.isSafeRevision(name)) {
            return false;
        }
        ui().setError(tr("status.git.unsafeRef", nz(name)));
        return true;
    }

    /** Refuses (after reporting) a typed name that is not a valid branch name. */
    private boolean invalidBranchName(String name) {
        if (GitRefNames.isValidBranch(name)) {
            return false;
        }
        ui().setError(tr("status.git.invalidBranchName", nz(name)));
        return true;
    }

    /**
     * The error dialog, after the refresh that follows the command: shown from inside the report it would
     * hold the status bar and the Commit window on the state from before the command until it is dismissed.
     */
    private void fail(String summary, ProcessRunner.Result result) {
        Platform.runLater(() -> git().gitError(summary, result.message()));
    }

    /**
     * A merge, rebase or pull stopped for the user to resolve conflicts. That is the operation working as
     * designed, with the repository left mid-operation: say so, with git's own account of which files.
     */
    private void conflictStop(String operation, ProcessRunner.Result result) {
        // No dialog: the Commit window's operation banner and Conflicts group say what happened and offer
        // Continue / Abort, so it is opened and the status bar names the command that stopped.
        git().conflictsNeedAttention(tr("status.git.opStoppedOnConflicts", operation));
    }

    /** The usual three-way report of a working-tree command: done, stopped on conflicts, or failed. */
    private void report(ProcessRunner.Result result, String operation, String success, String failure) {
        switch (GitOutcome.of(result)) {
            case OK -> ui().setStatus(success);
            case CONFLICT -> conflictStop(operation, result);
            default -> fail(failure, result);
        }
    }

    // --- pickers -----------------------------------------------------------------------------------

    /**
     * Lists the refs of {@code kinds} in {@code root} and hands the picked one to {@code onPick}. The branch
     * named {@code exclude} (the current one, for commands that cannot act on it) is left out.
     */
    private void pickRef(Path root, String title, Set<RefKind> kinds, @Nullable String exclude, Consumer<Ref> onPick) {
        pickRef(root, title, kinds, exclude, ref -> true, onPick);
    }

    /** As above, offering only the local branches {@code offered} accepts. */
    private void pickRef(
            Path root,
            String title,
            Set<RefKind> kinds,
            @Nullable String exclude,
            Predicate<Ref> offered,
            Consumer<Ref> onPick) {
        service().branches(root, branches -> {
            List<Ref> refs = new ArrayList<>();
            if (kinds.contains(RefKind.LOCAL)) {
                for (GitService.BranchInfo branch : branches.local()) {
                    if (!branch.name().equals(exclude) && offered.test(new Ref(branch.name(), RefKind.LOCAL))) {
                        refs.add(new Ref(branch.name(), RefKind.LOCAL));
                    }
                }
            }
            if (kinds.contains(RefKind.REMOTE)) {
                branches.remote().forEach(name -> refs.add(new Ref(name, RefKind.REMOTE)));
            }
            if (!kinds.contains(RefKind.TAG)) {
                showRefPicker(title, refs, onPick);
                return;
            }
            service().tags(root, tags -> {
                tags.forEach(tag -> refs.add(new Ref(tag, RefKind.TAG)));
                showRefPicker(title, refs, onPick);
            });
        });
    }

    private void showRefPicker(String title, List<Ref> refs, Consumer<Ref> onPick) {
        if (refs.isEmpty()) {
            ui().setStatus(tr("status.git.noRefsToPick"));
            return;
        }
        QuickOpen<Ref> picker = new QuickOpen<>(
                title,
                tr("diff.branchPickerPrompt"),
                () -> refs,
                Ref::name,
                ref -> switch (ref.kind()) {
                    case LOCAL -> tr("diff.branch.local");
                    case REMOTE -> tr("diff.branch.remote");
                    case TAG -> tr("diff.tag");
                },
                onPick);
        picker.setOverlayHost(ui().overlayHost());
        picker.show(ui().window());
    }

    /**
     * Hands a remote of {@code root} to {@code onPick}: the only one directly, one of several through a
     * picker. With none there is nothing to push to or fetch from, and that is reported.
     */
    private void withRemote(Path root, String title, Consumer<String> onPick) {
        withRemoteEntry(root, title, remote -> onPick.accept(remote.name()));
    }

    /** As {@link #withRemote}, handing on the remote itself. */
    private void withRemoteEntry(Path root, String title, Consumer<GitRemotes.Remote> onPick) {
        service().remotes(root, remotes -> {
            if (remotes.isEmpty()) {
                ui().setStatus(tr("status.git.noRemotes"));
            } else if (remotes.size() == 1) {
                onPick.accept(remotes.get(0));
            } else {
                QuickOpen<GitRemotes.Remote> picker = new QuickOpen<>(
                        title,
                        tr("remotes.pickPrompt"),
                        () -> remotes,
                        GitRemotes.Remote::name,
                        GitBranchCoordinator::remoteDetail,
                        onPick);
                picker.setOverlayHost(ui().overlayHost());
                picker.show(ui().window());
            }
        });
    }

    // --- delete ------------------------------------------------------------------------------------

    /**
     * {@code git.deleteBranch}: picks a local branch other than the current one, and other than one checked out in
     * another work tree (git refuses to delete that), and deletes it.
     */
    void deleteBranch() {
        Path root = rootOrReport();
        if (root != null) {
            String current = git().branchName();
            service().worktrees(root, trees -> {
                Map<String, String> elsewhere = checkedOutElsewhere(root, trees);
                pickRef(
                        root,
                        tr("branch.pick.delete"),
                        EnumSet.of(RefKind.LOCAL),
                        current,
                        ref -> !elsewhere.containsKey(ref.name()),
                        ref -> deleteBranch(root, current, ref.name()));
            });
        }
    }

    /**
     * The branches checked out in a work tree of {@code root}'s repository other than {@code root}'s own, each
     * with that work tree's folder. Git refuses to delete them ("used by worktree"), so the delete commands leave
     * them out and say where they are checked out. Pure.
     */
    static Map<String, String> checkedOutElsewhere(Path root, List<GitWorktrees.Worktree> trees) {
        Map<String, String> out = new LinkedHashMap<>();
        for (GitWorktrees.Worktree tree : trees) {
            if (tree.branch().isEmpty() || tree.bare() || sameFolder(root, tree.path())) {
                continue;
            }
            out.putIfAbsent(tree.branch(), tree.path());
        }
        return out;
    }

    /** Whether the folder git printed as {@code path} is {@code root}, on {@code root}'s own file system. */
    private static boolean sameFolder(Path root, String path) {
        Path other = onFileSystemOf(root, path);
        return other != null
                && other.toAbsolutePath()
                        .normalize()
                        .equals(root.toAbsolutePath().normalize());
    }

    /**
     * {@code path} — as git printed it — on {@code root}'s file system: a work tree of a repository on a remote
     * host is a folder on that host, never one on this machine. {@code null} for text that is no path there.
     */
    static @Nullable Path onFileSystemOf(Path root, String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        try {
            return root.getFileSystem().getPath(path);
        } catch (InvalidPathException | UnsupportedOperationException bad) {
            return null;
        }
    }

    /**
     * Deletes local branch {@code name}, after one question. How many of its commits the checked-out branch
     * lacks is counted first: none, and a plain question comes before the safe {@code branch -d}; some, or a
     * count git could not give, and the danger question names how many would be left without a branch before
     * {@code -D} runs. The checked-out branch is never deleted.
     */
    void deleteBranch(Path root, String current, String name) {
        if (root == null || name == null || unsafe(name)) {
            return;
        }
        if (name.equals(current)) {
            ui().setStatus(tr("status.git.deleteCurrentBranch", name));
            return;
        }
        service().worktrees(root, trees -> {
            String folder = checkedOutElsewhere(root, trees).get(name);
            if (folder != null) {
                ui().setStatus(tr("status.git.branchInWorktree", name, folder));
                return;
            }
            deleteUnlessUnmergedRefused(root, name);
        });
    }

    /** The questions and the delete itself, once the branch is known to be checked out nowhere. */
    private void deleteUnlessUnmergedRefused(Path root, String name) {
        service().unmergedCount(root, name, count -> {
            if (count != 0) {
                confirmForceDelete(root, name, count);
                return;
            }
            if (!confirmDelete(name, 0)) {
                return;
            }
            runLocal(root, GitService.guarded(List.of("branch", "-d"), name), result -> {
                switch (GitOutcome.of(result)) {
                    case OK -> ui().setStatus(tr("status.git.deletedBranch", name));
                    // Merged into this branch but not into its upstream: git still refuses. The question was
                    // answered and every commit is on the checked-out branch, so it is deleted without a second one.
                    case NOT_FULLY_MERGED -> forceDelete(root, name);
                    default -> fail(tr("status.git.deleteBranchFailed", name), result);
                }
            });
        });
    }

    /**
     * The question before local branch {@code name} is deleted, from how many of its commits the checked-out
     * branch lacks: none (a plain Delete), some (Delete Anyway, naming how many are left on no branch), or
     * unknown when negative. Pure.
     */
    static Confirm.Question deleteBranchQuestion(String name, int unmerged) {
        if (unmerged == 0) {
            return new Confirm.Question(
                    tr("dialog.deleteBranch.title"),
                    null,
                    tr("dialog.deleteBranch.merged", name),
                    tr("confirm.action.delete"));
        }
        String message = unmerged > 0
                ? tr(
                        unmerged == 1 ? "dialog.deleteBranch.unmerged.one" : "dialog.deleteBranch.unmerged.many",
                        name,
                        unmerged)
                : tr("dialog.deleteBranch.unmerged.unknown", name);
        return new Confirm.Question(tr("dialog.deleteBranch.title"), null, message, tr("dialog.deleteBranch.force"));
    }

    /** Asks {@link #deleteBranchQuestion}; on Cancel the status line says the branch was kept. */
    private boolean confirmDelete(String name, int unmerged) {
        Confirm.Question question = deleteBranchQuestion(name, unmerged);
        if (git().confirmDestructive(question)) {
            return true;
        }
        ui().setStatus(tr("status.git.branchKept", name));
        return false;
    }

    private void confirmForceDelete(Path root, String name, int unmerged) {
        if (confirmDelete(name, unmerged)) {
            forceDelete(root, name);
        }
    }

    /** {@code branch -D}, once the question was answered. */
    private void forceDelete(Path root, String name) {
        runLocal(root, GitService.guarded(List.of("branch", "-D"), name), result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.git.deletedBranch", name));
            } else {
                fail(tr("status.git.deleteBranchFailed", name), result);
            }
        });
    }

    /** {@code git.deleteRemoteBranch}: picks a remote branch and, after confirmation, deletes it there. */
    void deleteRemoteBranch() {
        Path root = rootOrReport();
        if (root == null) {
            return;
        }
        service().branches(root, branches -> {
            List<Ref> refs = branches.remote().stream()
                    .map(name -> new Ref(name, RefKind.REMOTE))
                    .toList();
            showRefPicker(
                    tr("branch.pick.deleteRemote"),
                    refs,
                    ref -> deleteRemoteBranch(root, ref.name(), branches.remoteNames()));
        });
    }

    /**
     * {@code git push <remote> --delete <branch>} for a remote-tracking branch such as {@code origin/topic}.
     * It removes the branch for everyone who uses that remote, so it is always confirmed.
     */
    void deleteRemoteBranch(Path root, String remoteBranch, List<String> remoteNames) {
        GitRemotes.RemoteBranch target = GitRemotes.split(remoteBranch, remoteNames);
        String[] args =
                target == null ? new String[0] : GitService.deleteRemoteBranchArgs(target.remote(), target.branch());
        if (root == null || target == null || args.length == 0) {
            ui().setError(tr("status.git.unsafeRef", nz(remoteBranch)));
            return;
        }
        if (!git().confirmDestructive(deleteRemoteBranchQuestion(target.branch(), target.remote()))) {
            return;
        }
        ui().setStatus(tr("status.gitRunning", tr("gitlabel.push")));
        runRemote(root, args, result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.git.deletedRemoteBranch", target.branch(), target.remote()));
            } else {
                fail(tr("status.git.deleteBranchFailed", remoteBranch), result);
            }
        });
    }

    // --- rename ------------------------------------------------------------------------------------

    /** {@code git.renameBranch}: picks a local branch (the current one is listed first) and asks its new name. */
    void renameBranch() {
        Path root = rootOrReport();
        if (root != null) {
            pickRef(
                    root,
                    tr("branch.pick.rename"),
                    EnumSet.of(RefKind.LOCAL),
                    null,
                    ref -> promptRename(root, ref.name()));
        }
    }

    void promptRename(Path root, String old) {
        ui().promptText(
                        tr("dialog.renameBranch.title"),
                        tr("dialog.renameBranch.content", old),
                        old,
                        input -> renameBranch(root, old, input.strip()));
    }

    /** {@code git branch -m <old> <name>}; the upstream configuration moves with the branch. */
    void renameBranch(Path root, String old, String name) {
        if (root == null || name.isEmpty() || name.equals(old) || invalidBranchName(name) || unsafe(old)) {
            return;
        }
        runLocal(root, GitService.guarded(List.of("branch", "-m"), old, name), result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.git.renamedBranch", old, name));
            } else {
                fail(tr("status.git.renameBranchFailed", old), result);
            }
        });
    }

    // --- merge / rebase ----------------------------------------------------------------------------

    /** {@code git.mergeBranch}: picks a branch and merges it into the current one. */
    void mergeBranch() {
        Path root = rootOrReport();
        if (root != null) {
            String current = git().branchName();
            pickRef(
                    root,
                    tr("branch.pick.merge", current),
                    EnumSet.of(RefKind.LOCAL, RefKind.REMOTE),
                    current,
                    ref -> merge(root, current, ref.name()));
        }
    }

    /**
     * {@code git merge --no-edit --autostash <name>} into the checked-out branch ({@code --no-edit}: there is no
     * terminal for git to open an editor in; {@code --autostash}: uncommitted changes are carried across, as a
     * pull carries them). A stop on conflicts leaves the merge in progress and is reported as such.
     */
    void merge(Path root, String current, String name) {
        if (root == null || unsafe(name)) {
            return;
        }
        runTree(
                root,
                GitService.guarded(List.of("merge", "--no-edit", "--autostash"), name),
                result -> reportCarried(
                        result,
                        tr("gitlabel.merge"),
                        nz(result.out()).contains("Already up to date")
                                ? tr("status.git.alreadyUpToDate", name)
                                : tr("status.git.merged", name, nz(current)),
                        tr("status.git.mergeFailed", name)));
    }

    /** The branch checked out in this window's repository ("" when detached or unknown). */
    String currentBranch() {
        return nz(git().branchName());
    }

    /**
     * Finishes an AI Agent chat that ran in the worktree {@code tree} on {@code branch}: commits everything changed
     * there as {@code message} (nothing to commit is fine), then merges {@code branch} into {@code into}, the branch
     * checked out at {@code root}, as Merge Branch does ({@link #merge}). A failed commit stops it, said like any Git
     * failure.
     */
    void commitThenMerge(Path root, String into, Path tree, String branch, String message) {
        if (root == null || tree == null || unsafe(branch)) {
            return;
        }
        runTree(tree, new String[] {"add", "-A"}, added -> {
            if (!added.ok()) {
                fail(tr("status.git.agentCommitFailed", branch), added);
                return;
            }
            runTree(tree, new String[] {"commit", "-m", message}, committed -> {
                if (!committed.ok() && !nz(committed.out()).contains("nothing to commit")) {
                    fail(tr("status.git.agentCommitFailed", branch), committed);
                    return;
                }
                Platform.runLater(() -> merge(root, into, branch));
            });
        });
    }

    /**
     * Adds a worktree at {@code folder} on a new {@code branch} from the checked-out commit, then moves the
     * uncommitted changes of {@code root} (untracked files too) into it: stashed at {@code root}, applied in the new
     * worktree, and the stash dropped once applied. Then runs {@code after}. With nothing to move, the worktree is
     * just added. A failure stops it, said like any Git failure; changes that could not be applied stay in the
     * stash, and the status says so.
     */
    void moveChangesToNewWorktree(Path root, Path folder, String branch, Runnable after) {
        if (root == null || folder == null) {
            return;
        }
        addWorktree(root, folder.toString(), branch, true, () -> {
            String[] stash = new com.editora.git.StashOptions("Editora: moved to " + branch, true, false, false).args();
            runTree(root, stash, stashed -> {
                if (!stashed.ok()) {
                    fail(tr("status.git.agentMoveFailed", branch), stashed);
                    return;
                }
                if (nz(stashed.out()).contains("No local changes to save")) {
                    Platform.runLater(after);
                    return;
                }
                runLocal(root, new String[] {"rev-parse", "-q", "--verify", "refs/stash"}, top -> {
                    String sha = nz(top.out()).strip();
                    if (!top.ok() || !GitSafety.isSafeRevision(sha) || sha.isEmpty()) {
                        fail(tr("status.git.agentMoveFailed", branch), top);
                        return;
                    }
                    runTree(folder, new String[] {"stash", "apply", sha}, applied -> {
                        if (!applied.ok()) {
                            fail(tr("status.git.agentMoveKeptInStash", branch), applied);
                            return;
                        }
                        dropStash(root, sha);
                        Platform.runLater(after);
                    });
                });
            });
        });
    }

    /** Drops the stash entry whose commit is {@code sha}, wherever the list has it now (other stashes may move it). */
    private void dropStash(Path root, String sha) {
        runLocal(root, new String[] {"stash", "list", "--format=%H"}, listed -> {
            if (!listed.ok()) {
                return;
            }
            int at = nz(listed.out()).strip().lines().toList().indexOf(sha);
            if (at >= 0) {
                runLocal(root, new String[] {"stash", "drop", "stash@{" + at + "}"}, dropped -> {});
            }
        });
    }

    /**
     * {@link #report} for a merge or rebase run with {@code --autostash}: when applying the stashed changes back
     * conflicted, git keeps them as a stash entry, and that is what the user must hear about — the Commit window
     * shows the conflicts, the status line says the changes are in the stash.
     */
    private void reportCarried(ProcessRunner.Result result, String operation, String success, String failure) {
        if (GitPullMode.autostash(result) == GitPullMode.Autostash.KEPT_IN_STASH) {
            git().conflictsNeedAttention(tr("status.git.opAutostashKept", operation));
            return;
        }
        report(result, operation, success, failure);
    }

    /** {@code git.rebaseOnto}: picks a branch and rebases the current one onto it. */
    void rebaseOnto() {
        Path root = rootOrReport();
        if (root != null) {
            String current = git().branchName();
            pickRef(
                    root,
                    tr("branch.pick.rebase", current),
                    EnumSet.of(RefKind.LOCAL, RefKind.REMOTE),
                    current,
                    ref -> rebase(root, current, ref.name()));
        }
    }

    /**
     * {@code git rebase --autostash <name>}: replays the current branch's own commits on top of {@code name},
     * carrying uncommitted changes across as a pull does (without it git refuses a dirty working tree).
     */
    void rebase(Path root, String current, String name) {
        if (root == null || unsafe(name)) {
            return;
        }
        runTree(
                root,
                GitService.guarded(List.of("rebase", "--autostash"), name),
                result -> reportCarried(
                        result,
                        tr("gitlabel.rebase"),
                        nz(result.out()).contains("is up to date")
                                ? tr("status.git.alreadyUpToDate", name)
                                : tr("status.git.rebased", nz(current), name),
                        tr("status.git.rebaseFailed", name)));
    }

    // --- new branch from / checkout by name --------------------------------------------------------

    /** {@code git.newBranchFrom}: picks any branch or tag, then asks the new branch's name. */
    void newBranchFrom() {
        Path root = rootOrReport();
        if (root != null) {
            pickRef(
                    root,
                    tr("branch.pick.newFrom"),
                    EnumSet.allOf(RefKind.class),
                    null,
                    ref -> promptNewBranchFrom(root, ref.name()));
        }
    }

    /** The name form of a new branch: its name, and whether to switch to it (on by default). */
    void promptNewBranchFrom(Path root, String start) {
        TextField name = new TextField();
        name.setPrefColumnCount(32);
        TextInputKeymap.installShared(name);
        CheckBox switchTo = new CheckBox(tr("dialog.newBranchFrom.switch"));
        switchTo.setSelected(true);
        VBox body = UiZoom.spacing(new VBox(new Label(tr("dialog.newBranchFrom.content", start)), name, switchTo), 6);
        OverlayInput.show(
                ui().overlayHost(),
                tr("dialog.newBranchFrom.title"),
                body,
                name,
                tr("dialog.ok"),
                null,
                () -> newBranchFrom(root, start, name.getText().strip(), switchTo.isSelected()),
                null,
                false);
    }

    /**
     * Creates branch {@code name} at {@code start}: {@code checkout -b} when switching (a working-tree
     * command, which asks first when it would abandon a detached HEAD's commits), else {@code branch} — the
     * working tree and the current branch stay as they are. Never with {@code --track}: started from
     * {@code origin/main}, the new branch would otherwise take {@code origin/main} as its upstream (git's
     * {@code branch.autoSetupMerge}), and its first plain push would go there.
     */
    void newBranchFrom(Path root, String start, String name, boolean switchTo) {
        if (root == null || name.isEmpty() || invalidBranchName(name) || unsafe(start)) {
            return;
        }
        Consumer<ProcessRunner.Result> report = result -> {
            if (result.ok()) {
                ui().setStatus(tr(switchTo ? "status.createdBranch" : "status.git.createdBranchFrom", name, start));
            } else {
                fail(tr("status.git.createBranchFailed", name), result);
            }
        };
        if (switchTo) {
            GitLeaveDetachedHead.thenMove(
                    git(), root, start, () -> runTree(root, newBranchArgs(name, start, true), report));
        } else {
            runLocal(root, newBranchArgs(name, start, false), report);
        }
    }

    /** The argv of New Branch From: {@code checkout -b} when switching, else {@code branch}; never tracking. Pure. */
    static String[] newBranchArgs(String name, String start, boolean switchTo) {
        return switchTo
                ? new String[] {"checkout", "--no-track", "-b", name, start, "--"}
                : GitService.guarded(List.of("branch", "--no-track"), name, start);
    }

    /** {@code git.checkoutRevision}: asks for a tag, branch or commit by name and checks it out. */
    void checkoutRevision() {
        Path root = rootOrReport();
        if (root != null) {
            ui().promptText(
                            tr("dialog.checkoutRevision.title"),
                            tr("dialog.checkoutRevision.content"),
                            "",
                            input -> checkoutRevision(root, input.strip()));
        }
    }

    /**
     * {@code git checkout <revision> --}. The closing {@code --} makes the argument a revision even when a
     * file of the same name exists; a tag or a commit leaves HEAD detached, which the status bar then shows.
     */
    void checkoutRevision(Path root, String revision) {
        if (root == null || revision.isEmpty() || unsafe(revision)) {
            return;
        }
        GitLeaveDetachedHead.thenMove(
                git(),
                root,
                revision,
                () -> runTree(root, new String[] {"checkout", revision, "--"}, result -> {
                    if (result.ok()) {
                        ui().setStatus(tr("status.checkedOut", revision));
                    } else {
                        fail(tr("status.git.checkoutFailed", revision), result);
                    }
                }));
    }

    /**
     * Checks out remote branch {@code remoteBranch} as a new local branch {@code name} that tracks it — the answer
     * when a local branch of the remote branch's own name exists but tracks something else.
     */
    void checkoutRemoteAs(Path root, String remoteBranch, String name) {
        if (root == null || name.isEmpty() || invalidBranchName(name) || unsafe(remoteBranch)) {
            return;
        }
        GitLeaveDetachedHead.thenMove(
                git(),
                root,
                remoteBranch,
                () -> runTree(root, new String[] {"checkout", "--track", "-b", name, remoteBranch, "--"}, result -> {
                    if (result.ok()) {
                        ui().setStatus(tr("status.checkedOut", remoteBranch));
                    } else {
                        fail(tr("status.git.checkoutFailed", remoteBranch), result);
                    }
                }));
    }

    /** Asks the local name to check {@code remoteBranch} out as, starting from {@code suggested}. */
    void promptCheckoutRemoteAs(Path root, String remoteBranch, String taken, String suggested) {
        ui().promptText(
                        tr("dialog.checkoutRemoteAs.title"),
                        tr("dialog.checkoutRemoteAs.content", remoteBranch, taken),
                        suggested,
                        input -> checkoutRemoteAs(root, remoteBranch, input.strip()));
    }

    // --- upstream ----------------------------------------------------------------------------------

    /** {@code git.setUpstream}: picks the remote branch the current branch should track. */
    void setUpstream() {
        Path root = rootOrReport();
        if (root == null) {
            return;
        }
        String current = git().branchName();
        if (GitService.isDetached(current)) {
            ui().setStatus(tr("status.git.detachedNoBranch"));
            return;
        }
        promptUpstream(root, current);
    }

    void promptUpstream(Path root, String branch) {
        pickRef(
                root,
                tr("branch.pick.upstream", branch),
                EnumSet.of(RefKind.REMOTE),
                null,
                ref -> setUpstream(root, branch, ref.name()));
    }

    /** {@code git branch --set-upstream-to=<upstream> <branch>}. */
    void setUpstream(Path root, String branch, String upstream) {
        if (root == null || unsafe(branch) || unsafe(upstream)) {
            return;
        }
        runLocal(root, GitService.guarded(List.of("branch", "--set-upstream-to=" + upstream), branch), result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.git.upstreamSet", branch, upstream));
            } else {
                fail(tr("status.git.upstreamFailed", branch), result);
            }
        });
    }

    /** {@code git.unsetUpstream}: the current branch stops tracking its upstream. */
    void unsetUpstream() {
        Path root = rootOrReport();
        if (root == null) {
            return;
        }
        String current = git().branchName();
        if (GitService.isDetached(current)) {
            ui().setStatus(tr("status.git.detachedNoBranch"));
            return;
        }
        unsetUpstream(root, current);
    }

    /** {@code git branch --unset-upstream <branch>}. */
    void unsetUpstream(Path root, String branch) {
        if (root == null || unsafe(branch)) {
            return;
        }
        runLocal(root, GitService.guarded(List.of("branch", "--unset-upstream"), branch), result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.git.upstreamUnset", branch));
            } else {
                fail(tr("status.git.upstreamFailed", branch), result);
            }
        });
    }

    // --- compare -----------------------------------------------------------------------------------

    /** {@code git.compareBranch}: picks a branch or tag and reviews the files that differ from the current one. */
    void compareWithCurrent() {
        Path root = rootOrReport();
        if (root != null) {
            String current = git().branchName();
            pickRef(
                    root,
                    tr("branch.pick.compare", current),
                    EnumSet.allOf(RefKind.class),
                    current,
                    ref -> compare(root, current, ref.name()));
        }
    }

    /** The changed-files review between {@code other} (left) and the checked-out commit (right). */
    void compare(Path root, String current, String other) {
        if (root == null || unsafe(other)) {
            return;
        }
        windowHost.diffCoordinator().compareRefs(root, other, GitService.isDetached(current) ? "HEAD" : current);
    }

    // --- push --------------------------------------------------------------------------------------

    /**
     * {@code git.push}: the ordinary push ({@link GitService#pushArgs}). A rejection because the remote has
     * commits this branch lacks is answered with a choice — pull then push, force with lease, or leave it —
     * instead of git's error alone.
     */
    void push() {
        Path root = rootOrReport();
        if (root != null) {
            String branch = git().branchName();
            String upstream = nz(git().upstream());
            push(root, branch, upstream, GitService.pushArgs(branch, upstream), true);
        }
    }

    private void push(Path root, String branch, String upstream, String[] args, boolean offerOnRejection) {
        String label = tr("gitlabel.push");
        ui().setStatus(tr("status.gitRunning", label));
        runRemote(root, args, result -> {
            GitOutcome outcome = GitOutcome.of(result);
            if (outcome == GitOutcome.OK) {
                ui().setStatus(tr("status.gitDone", label));
            } else if (outcome == GitOutcome.NON_FAST_FORWARD && offerOnRejection && !GitService.isDetached(branch)) {
                ui().setStatus(tr("status.git.pushRejected"));
                Platform.runLater(() -> offerAfterRejection(root, branch, upstream));
            } else {
                fail(tr("status.git.syncFailed", label), result);
            }
        });
    }

    /** The answers to a rejected push. */
    enum RejectedPushChoice {
        PULL_THEN_PUSH,
        FORCE_WITH_LEASE,
        CANCEL
    }

    /** The words of the question before {@code branch} is deleted on {@code remote}. */
    static Confirm.Question deleteRemoteBranchQuestion(String branch, String remote) {
        return new Confirm.Question(
                tr("dialog.deleteRemoteBranch.title"),
                null,
                tr("dialog.deleteRemoteBranch.confirm", branch, remote),
                tr("dialog.deleteRemoteBranch"));
    }

    /** The words of the question before the remote {@code name} is removed. */
    static Confirm.Question removeRemoteQuestion(String name) {
        return new Confirm.Question(
                tr("remotes.remove"), null, tr("dialog.remoteRemove.confirm", name), tr("dialog.remoteRemove"));
    }

    /**
     * The words of the question before the worktree at {@code path} is removed; {@code dirty} when git refused
     * because it has changes, and the answer forces it.
     */
    static Confirm.Question removeWorktreeQuestion(String path, boolean dirty) {
        return new Confirm.Question(
                tr("worktrees.remove"),
                null,
                tr(dirty ? "dialog.worktreeRemove.dirty" : "dialog.worktreeRemove.confirm", path),
                tr(dirty ? "dialog.worktreeRemove.force" : "dialog.worktreeRemove"));
    }

    /**
     * The words of the question after the push of {@code branch} to {@code upstream} (blank: "the remote") was
     * rejected. Its answers: Pull, Then Push (0) and Force Push (1).
     */
    static Confirm.Choice rejectedPushQuestion(String branch, String upstream) {
        return Confirm.choice(
                tr("dialog.pushRejected.title"),
                null,
                tr(
                        "dialog.pushRejected.content",
                        branch,
                        upstream.isBlank() ? tr("dialog.pushRejected.remote") : upstream),
                tr("dialog.pushRejected.pull"),
                tr("dialog.pushRejected.force"));
    }

    private void offerAfterRejection(Path root, String branch, String upstream) {
        Confirm.Choice words = rejectedPushQuestion(branch, upstream);
        ButtonType pull = new ButtonType(words.answer(0), ButtonBar.ButtonData.YES);
        ButtonType force = new ButtonType(words.answer(1), ButtonBar.ButtonData.OTHER);
        ButtonType cancel = Dialogs.cancel();
        Alert alert = Dialogs.styled(new Alert(Alert.AlertType.WARNING, words.message(), pull, force, cancel));
        alert.initOwner(ui().window());
        alert.setTitle(words.title());
        alert.setHeaderText(words.header());
        // The force push is red and never the default; the safe answer beside it (pull, then push) stays the
        // default button, as Save does in the unsaved-changes question.
        Dialogs.destructive(alert, force);
        Dialogs.defaultTo(alert, pull);
        ButtonType answer = Dialogs.showAndWait(alert).orElse(cancel);
        answerRejectedPush(
                root,
                branch,
                upstream,
                answer == pull
                        ? RejectedPushChoice.PULL_THEN_PUSH
                        : answer == force ? RejectedPushChoice.FORCE_WITH_LEASE : RejectedPushChoice.CANCEL);
    }

    void answerRejectedPush(Path root, String branch, String upstream, RejectedPushChoice choice) {
        switch (choice) {
            case PULL_THEN_PUSH -> pullThenPush(root, branch, upstream);
            case FORCE_WITH_LEASE -> forcePush(root, branch, upstream);
            case CANCEL -> ui().setStatus(tr("status.git.pushRejected"));
        }
    }

    /**
     * The pull a rejected push needs (a rebase when that is the configured pull mode, else a merge) — a fast-forward-only pull cannot succeed here, the branch having
     * commits of its own — then the push again. A pull that stops on conflicts ends there: the push waits
     * for the user to resolve them.
     */
    private void pullThenPush(Path root, String branch, String upstream) {
        // The configured pull mode, except fast-forward only, which cannot succeed on a diverged branch.
        String[] pull = (git().pullMode() == GitPullMode.REBASE ? GitPullMode.REBASE : GitPullMode.MERGE).args();
        String label = tr("gitlabel.pull");
        ui().setStatus(tr("status.gitRunning", label));
        git().aroundWorkingTreeMutation(
                        root,
                        done -> service().runNetworkWorktreeMutation(root, tracked(pull, done), pull),
                        result -> {
                            switch (GitOutcome.of(result)) {
                                // No second offer: a push rejected again right after the pull is reported.
                                case OK -> push(root, branch, upstream, GitService.pushArgs(branch, upstream), false);
                                case CONFLICT -> conflictStop(label, result);
                                default -> fail(tr("status.git.syncFailed", label), result);
                            }
                        },
                        null);
    }

    /**
     * The forced push itself ({@link GitService#forcePushArgs}), always with a lease. It is reached only as the
     * answer to a rejected push ({@link #answerRejectedPush}): there is no command that forces a push directly.
     */
    void forcePush(Path root, String branch, String upstream) {
        String[] args = GitService.forcePushArgs(branch, upstream);
        if (root == null || args.length == 0) {
            ui().setStatus(tr("status.git.detachedNoBranch"));
            return;
        }
        String label = tr("gitlabel.pushForce");
        ui().setStatus(tr("status.gitRunning", label));
        runRemote(root, args, result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.gitDone", label));
            } else {
                fail(tr("status.git.syncFailed", label), result);
            }
        });
    }

    /** {@code git.pushTo}: picks a remote, asks the branch's name there, and pushes the current branch to it. */
    void pushTo() {
        Path root = rootOrReport();
        if (root == null) {
            return;
        }
        String branch = git().branchName();
        boolean untracked = nz(git().upstream()).isBlank();
        if (GitService.isDetached(branch)) {
            ui().setStatus(tr("status.git.detachedNoBranch"));
            return;
        }
        withRemote(
                root,
                tr("remotes.pick.push"),
                remote -> ui().promptText(
                                tr("dialog.pushTo.title", remote),
                                tr("dialog.pushTo.content"),
                                branch,
                                input -> pushTo(root, branch, remote, input.strip(), untracked)));
    }

    /**
     * Pushes {@code branch} to {@code remoteBranch} on {@code remote} (the same name when left blank).
     * {@code setUpstream} — the branch tracked nothing yet — makes that its upstream.
     */
    void pushTo(Path root, String branch, String remote, String remoteBranch, boolean setUpstream) {
        String target = remoteBranch.isEmpty() ? branch : remoteBranch;
        String[] args = GitService.pushToArgs(remote, branch, target, setUpstream);
        if (root == null || args.length == 0) {
            ui().setError(tr("status.git.invalidBranchName", target));
            return;
        }
        String label = tr("gitlabel.push");
        ui().setStatus(tr("status.gitRunning", label));
        runRemote(root, args, result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.git.pushedTo", branch, remote + "/" + target));
            } else {
                fail(tr("status.git.syncFailed", label), result);
            }
        });
    }

    /** {@code git.pushTags}: pushes every local tag the (picked) remote lacks. */
    void pushTags() {
        Path root = rootOrReport();
        if (root != null) {
            withRemote(root, tr("remotes.pick.push"), remote -> pushTags(root, remote));
        }
    }

    void pushTags(Path root, String remote) {
        String[] args = GitService.pushTagsArgs(remote);
        if (root == null || args.length == 0) {
            ui().setError(tr("status.git.unsafeRef", nz(remote)));
            return;
        }
        String label = tr("gitlabel.pushTags");
        ui().setStatus(tr("status.gitRunning", label));
        runRemote(root, args, result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.git.pushedTags", remote));
            } else {
                fail(tr("status.git.syncFailed", label), result);
            }
        });
    }

    // --- remotes -----------------------------------------------------------------------------------

    /** A remote's URL fit for the screen; the push URL too when it differs. Never the stored credentials. */
    static String remoteDetail(GitRemotes.Remote remote) {
        String fetch = GitFormat.displayRemoteUrl(remote.fetchUrl());
        String push = GitFormat.displayRemoteUrl(remote.pushUrl());
        return push.isEmpty() || push.equals(fetch) ? fetch : tr("remotes.fetchPush", fetch, push);
    }

    /** {@code git.fetchRemote}: fetches (and prunes) one remote — the only one, or a picked one. */
    void fetchRemote() {
        onRemote(tr("remotes.pick.fetch"), (root, remote, after) -> fetchRemote(root, remote.name(), () -> {}));
    }

    /** {@code git fetch --prune <remote>}; {@code after} runs once it has finished, whatever the outcome. */
    void fetchRemote(Path root, String remote, Runnable after) {
        if (root == null || unsafe(remote)) {
            return;
        }
        String label = tr("gitlabel.fetchRemote", remote);
        ui().setStatus(tr("status.gitRunning", label));
        runRemote(root, GitService.guarded(List.of("fetch", "--prune"), remote), result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.gitDone", label));
            } else {
                fail(tr("status.git.syncFailed", label), result);
            }
            after.run();
        });
    }

    /** The manager that is up, for the tests that drive it. */
    @Nullable
    GitManagerOverlay<GitRemotes.Remote> remotesManager;

    @Nullable
    GitManagerOverlay<GitWorktrees.Worktree> worktreesManager;

    /** {@code git.remotes}: the remotes manager — list with URL, add, rename, set URL, fetch, prune, remove. */
    void manageRemotes() {
        Path root = rootOrReport();
        if (root != null) {
            showRemotes(root);
        }
    }

    private void showRemotes(Path root) {
        Runnable reopen = () -> showRemotes(root);
        service().remotes(root, remotes -> {
            remotesRoot = root;
            remotesManager = new GitManagerOverlay<>(
                    tr("remotes.title"),
                    tr("remotes.empty"),
                    GitRemotes.Remote::name,
                    GitBranchCoordinator::remoteDetail,
                    List.of(
                            new GitManagerOverlay.Action<>(
                                    tr("remotes.add"),
                                    false,
                                    false,
                                    "git.addRemote",
                                    none -> promptAddRemote(root, reopen)),
                            new GitManagerOverlay.Action<>(
                                    tr("remotes.rename"),
                                    true,
                                    false,
                                    "git.renameRemote",
                                    remote -> promptRenameRemote(root, remote.name(), reopen)),
                            new GitManagerOverlay.Action<>(
                                    tr("remotes.setUrl"),
                                    true,
                                    false,
                                    "git.setRemoteUrl",
                                    remote -> promptRemoteUrl(root, remote, reopen)),
                            new GitManagerOverlay.Action<>(
                                    tr("remotes.fetch"),
                                    true,
                                    false,
                                    "git.fetchRemote",
                                    // Not shown again after: a fetch or prune changes no remote of the list, and
                                    // may take long enough for the user to be doing something else by then.
                                    remote -> fetchRemote(root, remote.name(), () -> {})),
                            new GitManagerOverlay.Action<>(
                                    tr("remotes.prune"),
                                    true,
                                    false,
                                    "git.pruneRemote",
                                    remote -> pruneRemote(root, remote.name(), () -> {})),
                            new GitManagerOverlay.Action<>(
                                    tr("remotes.remove"),
                                    true,
                                    true,
                                    "git.removeRemote",
                                    remote -> removeRemote(root, remote.name(), reopen))));
            remotesManager.show(ui().overlayHost(), remotes);
        });
    }

    /** The repository the remotes manager shows, while it shows one. */
    private @Nullable Path remotesRoot;

    /** The repository the work-trees manager shows, while it shows one. */
    private @Nullable Path worktreesRoot;

    /** A remotes-manager action: on {@code remote} of {@code root}; {@code after} shows the manager again, if it was up. */
    @FunctionalInterface
    private interface RemoteAction {
        void run(Path root, GitRemotes.Remote remote, Runnable after);
    }

    /**
     * The commands behind the remotes manager's buttons and menu rows ({@code git.renameRemote}…): on the remote the
     * manager has selected while it is up, which is then shown again afterwards, as its button does; else on a remote
     * picked from the active repository's (the only one, when there is one).
     */
    private void onRemote(String pickTitle, RemoteAction action) {
        GitManagerOverlay<GitRemotes.Remote> manager = remotesManager;
        GitRemotes.Remote chosen = manager == null ? null : manager.selectedWhileShowing();
        Path shownRoot = remotesRoot;
        if (manager != null && chosen != null && shownRoot != null) {
            manager.hide();
            action.run(shownRoot, chosen, () -> showRemotes(shownRoot));
            return;
        }
        Path root = rootOrReport();
        if (root != null) {
            withRemoteEntry(root, pickTitle, remote -> action.run(root, remote, () -> {}));
        }
    }

    /** {@code git.addRemote}: Add Remote…, from the manager (shown again after) or anywhere. */
    void addRemoteCommand() {
        GitManagerOverlay<GitRemotes.Remote> manager = remotesManager;
        Path shownRoot = remotesRoot;
        if (manager != null && manager.isShowing() && shownRoot != null) {
            manager.hide();
            promptAddRemote(shownRoot, () -> showRemotes(shownRoot));
            return;
        }
        Path root = rootOrReport();
        if (root != null) {
            promptAddRemote(root, () -> {});
        }
    }

    /** {@code git.renameRemote}: Rename… on the manager's selected remote, or on one picked. */
    void renameRemoteCommand() {
        onRemote(tr("remotes.pick.rename"), (root, remote, after) -> promptRenameRemote(root, remote.name(), after));
    }

    /** {@code git.setRemoteUrl}: Set URL… on the manager's selected remote, or on one picked. */
    void setRemoteUrlCommand() {
        onRemote(tr("remotes.pick.setUrl"), this::promptRemoteUrl);
    }

    /** {@code git.pruneRemote}: Prune on the manager's selected remote, or on one picked. */
    void pruneRemoteCommand() {
        onRemote(tr("remotes.pick.prune"), (root, remote, after) -> pruneRemote(root, remote.name(), () -> {}));
    }

    /** {@code git.removeRemote}: Remove Remote… on the manager's selected remote, or on one picked. */
    void removeRemoteCommand() {
        onRemote(tr("remotes.pick.remove"), (root, remote, after) -> removeRemote(root, remote.name(), after));
    }

    /** Runs a {@code git remote …} configuration command and reports it; {@code after} runs on success. */
    private void remoteCommand(Path root, String[] args, String success, Runnable after) {
        runLocal(root, args, result -> {
            if (result.ok()) {
                ui().setStatus(success);
                after.run();
            } else {
                fail(tr("status.git.remoteFailed"), result);
            }
        });
    }

    private void promptAddRemote(Path root, Runnable after) {
        TextField name = new TextField("origin");
        TextField url = new TextField();
        url.setPrefColumnCount(40);
        TextInputKeymap.installShared(name);
        TextInputKeymap.installShared(url);
        VBox body = UiZoom.spacing(
                new VBox(new Label(tr("remotes.form.name")), name, new Label(tr("remotes.form.url")), url), 6);
        OverlayInput.show(
                ui().overlayHost(),
                tr("remotes.add"),
                body,
                name,
                tr("dialog.ok"),
                null,
                () -> addRemote(root, name.getText().strip(), url.getText().strip(), after),
                null,
                false);
    }

    /** {@code git remote add <name> <url>}. */
    void addRemote(Path root, String name, String url, Runnable after) {
        if (root == null || invalidRemote(name) || invalidUrl(url)) {
            return;
        }
        remoteCommand(
                root,
                GitService.guarded(List.of("remote", "add"), name, url),
                tr("status.git.remoteAdded", name),
                after);
    }

    private void promptRenameRemote(Path root, String old, Runnable after) {
        ui().promptText(
                        tr("remotes.rename"),
                        tr("remotes.form.newName", old),
                        old,
                        input -> renameRemote(root, old, input.strip(), after));
    }

    /** {@code git remote rename <old> <name>}: the remote-tracking branches and upstreams follow. */
    void renameRemote(Path root, String old, String name, Runnable after) {
        if (root == null || name.equals(old) || invalidRemote(name) || unsafe(old)) {
            return;
        }
        remoteCommand(
                root,
                GitService.guarded(List.of("remote", "rename"), old, name),
                tr("status.git.remoteRenamed", old, name),
                after);
    }

    private void promptRemoteUrl(Path root, GitRemotes.Remote remote, Runnable after) {
        // The field starts from the displayable URL: the stored one may carry a token. Accepting it
        // unchanged therefore changes nothing — it must not strip the credentials from the configuration.
        String shown = GitFormat.displayRemoteUrl(remote.fetchUrl());
        ui().promptText(tr("remotes.setUrl"), tr("remotes.form.urlOf", remote.name()), shown, input -> {
            String url = input.strip();
            if (url.equals(shown)) {
                ui().setStatus(tr("status.git.remoteUnchanged", remote.name()));
                after.run();
            } else {
                setRemoteUrl(root, remote.name(), url, after);
            }
        });
    }

    /** {@code git remote set-url <name> <url>}. */
    void setRemoteUrl(Path root, String name, String url, Runnable after) {
        if (root == null || unsafe(name) || invalidUrl(url)) {
            return;
        }
        remoteCommand(
                root,
                GitService.guarded(List.of("remote", "set-url"), name, url),
                tr("status.git.remoteUrlSet", name),
                after);
    }

    /**
     * {@code git remote remove <name>}, confirmed: its remote-tracking branches go with it, and every local
     * branch that tracked one of them is left without an upstream.
     */
    void removeRemote(Path root, String name, Runnable after) {
        if (root == null || unsafe(name)) {
            return;
        }
        if (!git().confirmDestructive(removeRemoteQuestion(name))) {
            after.run();
            return;
        }
        remoteCommand(
                root,
                GitService.guarded(List.of("remote", "remove"), name),
                tr("status.git.remoteRemoved", name),
                after);
    }

    /** {@code git remote prune <name>}: drops the remote-tracking branches deleted on the remote. */
    void pruneRemote(Path root, String name, Runnable after) {
        if (root == null || unsafe(name)) {
            return;
        }
        String label = tr("gitlabel.pruneRemote", name);
        ui().setStatus(tr("status.gitRunning", label));
        runRemote(root, GitService.guarded(List.of("remote", "prune"), name), result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.gitDone", label));
            } else {
                fail(tr("status.git.syncFailed", label), result);
            }
            after.run();
        });
    }

    private boolean invalidRemote(String name) {
        if (GitRefNames.isValidRemote(name)) {
            return false;
        }
        ui().setError(tr("status.git.invalidRemoteName", nz(name)));
        return true;
    }

    private boolean invalidUrl(String url) {
        if (GitRefNames.isUsableUrl(url)) {
            return false;
        }
        ui().setError(tr("status.git.invalidRemoteUrl"));
        return true;
    }

    // --- work trees --------------------------------------------------------------------------------

    /** What a work tree is on, for its row: the branch, or the detached commit, plus its flags. */
    static String worktreeDetail(GitWorktrees.Worktree tree) {
        List<String> parts = new ArrayList<>();
        if (tree.bare()) {
            parts.add(tr("worktrees.bare"));
        } else if (tree.branch().isEmpty()) {
            parts.add(tr("worktrees.detached", GitFormat.shortHash(tree.head())));
        } else {
            parts.add(tree.branch());
        }
        if (tree.main()) {
            parts.add(tr("worktrees.main"));
        }
        if (tree.locked()) {
            parts.add(tr("worktrees.locked"));
        }
        if (tree.prunable()) {
            parts.add(tr("worktrees.prunable"));
        }
        return String.join(" · ", parts);
    }

    /** {@code git.worktrees}: the work-trees manager — list, add, open in a new window, remove, prune. */
    void manageWorktrees() {
        Path root = rootOrReport();
        if (root != null) {
            showWorktrees(root);
        }
    }

    private void showWorktrees(Path root) {
        Runnable reopen = () -> showWorktrees(root);
        service().worktrees(root, trees -> {
            worktreesRoot = root;
            worktreesManager = new GitManagerOverlay<>(
                    tr("worktrees.title"),
                    tr("worktrees.empty"),
                    GitWorktrees.Worktree::path,
                    GitBranchCoordinator::worktreeDetail,
                    List.of(
                            new GitManagerOverlay.Action<>(
                                    tr("worktrees.add"),
                                    false,
                                    false,
                                    "git.addWorktree",
                                    none -> promptAddWorktree(root, reopen)),
                            new GitManagerOverlay.Action<>(
                                    tr("worktrees.open"),
                                    true,
                                    false,
                                    "git.openWorktree",
                                    tree -> openWorktree(root, tree.path())),
                            new GitManagerOverlay.Action<>(
                                    tr("worktrees.prune"),
                                    false,
                                    false,
                                    "git.pruneWorktrees",
                                    none -> pruneWorktrees(root, reopen)),
                            new GitManagerOverlay.Action<>(
                                    tr("worktrees.remove"),
                                    true,
                                    true,
                                    "git.removeWorktree",
                                    tree -> removeWorktree(root, tree, reopen))));
            worktreesManager.show(ui().overlayHost(), trees);
        });
    }

    /**
     * {@code git.addWorktree} / {@code git.pruneWorktrees}: {@code action} on the manager's repository while it is up
     * (shown again after, as its button does), else on the active repository.
     */
    private void onWorktrees(BiConsumer<Path, Runnable> action) {
        GitManagerOverlay<GitWorktrees.Worktree> manager = worktreesManager;
        Path shownRoot = worktreesRoot;
        if (manager != null && manager.isShowing() && shownRoot != null) {
            manager.hide();
            action.accept(shownRoot, () -> showWorktrees(shownRoot));
            return;
        }
        Path root = rootOrReport();
        if (root != null) {
            action.accept(root, () -> {});
        }
    }

    /**
     * {@code git.openWorktree} / {@code git.removeWorktree}: {@code action} on the work tree the manager has selected
     * while it is up, else on one picked from the active repository's.
     */
    private void onWorktree(String pickTitle, WorktreeAction action) {
        GitManagerOverlay<GitWorktrees.Worktree> manager = worktreesManager;
        GitWorktrees.Worktree chosen = manager == null ? null : manager.selectedWhileShowing();
        Path shownRoot = worktreesRoot;
        if (manager != null && chosen != null && shownRoot != null) {
            manager.hide();
            action.run(shownRoot, chosen, () -> showWorktrees(shownRoot));
            return;
        }
        Path root = rootOrReport();
        if (root == null) {
            return;
        }
        service().worktrees(root, trees -> {
            if (trees.isEmpty()) {
                ui().setStatus(tr("worktrees.empty"));
                return;
            }
            QuickOpen<GitWorktrees.Worktree> picker = new QuickOpen<>(
                    pickTitle,
                    tr("worktrees.pickPrompt"),
                    () -> trees,
                    GitWorktrees.Worktree::path,
                    GitBranchCoordinator::worktreeDetail,
                    tree -> action.run(root, tree, () -> {}));
            picker.setOverlayHost(ui().overlayHost());
            picker.show(ui().window());
        });
    }

    /** A work-trees-manager action on {@code tree} of {@code root}; {@code after} shows the manager again, if it was up. */
    @FunctionalInterface
    private interface WorktreeAction {
        void run(Path root, GitWorktrees.Worktree tree, Runnable after);
    }

    /** {@code git.addWorktree}: Add Worktree…, from the manager (shown again after) or anywhere. */
    void addWorktreeCommand() {
        onWorktrees(this::promptAddWorktree);
    }

    /** {@code git.pruneWorktrees}: Prune, from the manager (shown again after) or anywhere. */
    void pruneWorktreesCommand() {
        onWorktrees(this::pruneWorktrees);
    }

    /** {@code git.openWorktree}: Open in New Window on the manager's selected work tree, or on one picked. */
    void openWorktreeCommand() {
        onWorktree(tr("worktrees.pick.open"), (root, tree, after) -> openWorktree(root, tree.path()));
    }

    /** {@code git.removeWorktree}: Remove Worktree… on the manager's selected work tree, or on one picked. */
    void removeWorktreeCommand() {
        onWorktree(tr("worktrees.pick.remove"), this::removeWorktree);
    }

    /** Opens the work tree's folder (a local one) as a project in its own window. */
    void openWorktree(String path) {
        try {
            windowOpener.accept(Path.of(path));
        } catch (InvalidPathException bad) {
            ui().setError(tr("status.git.worktreeBadPath", path));
        }
    }

    /**
     * Opens the work tree at {@code path} of {@code root}'s repository in its own window. A repository on a remote
     * host has its work trees on that host: {@code path} names no folder here, so that is said instead of opening
     * a local folder of the same name.
     */
    void openWorktree(Path root, String path) {
        if (root != null && root.getFileSystem() != FileSystems.getDefault()) {
            ui().setStatus(tr("status.git.worktreeOpenRemote", path));
            return;
        }
        openWorktree(path);
    }

    /**
     * Where a typed work-tree path lands: as typed when absolute, else beside the repository — never inside
     * it, where git would resolve a relative path and the new tree would show up as untracked files of the
     * old one. On the repository's own file system: a repository on a remote host gets a work tree on that
     * host. {@code null} for text that is no path there. Pure.
     */
    static @Nullable Path worktreeTarget(Path root, String typed) {
        if (typed == null || typed.isBlank()) {
            return null;
        }
        try {
            Path path = root.getFileSystem().getPath(typed.strip());
            Path base = root.toAbsolutePath().getParent();
            return (path.isAbsolute() || base == null ? path.toAbsolutePath() : base.resolve(path)).normalize();
        } catch (InvalidPathException | UnsupportedOperationException | IOError bad) {
            return null;
        }
    }

    private void promptAddWorktree(Path root, Runnable after) {
        TextField path = new TextField(root.toAbsolutePath().normalize() + "-");
        path.setPrefColumnCount(44);
        TextField branch = new TextField();
        CheckBox create = new CheckBox(tr("worktrees.form.create"));
        create.setSelected(true);
        TextInputKeymap.installShared(path);
        TextInputKeymap.installShared(branch);
        VBox body = UiZoom.spacing(
                new VBox(
                        new Label(tr("worktrees.form.path")),
                        path,
                        new Label(tr("worktrees.form.branch")),
                        branch,
                        create),
                6);
        OverlayInput.show(
                ui().overlayHost(),
                tr("worktrees.add"),
                body,
                path,
                tr("dialog.ok"),
                null,
                () -> addWorktree(root, path.getText(), branch.getText().strip(), create.isSelected(), after),
                null,
                false);
    }

    /**
     * {@code git worktree add [-b <branch>] <path> [<branch>]}: a new work tree at {@code typedPath} on a new
     * branch ({@code createBranch}) or on an existing branch or commit.
     */
    void addWorktree(Path root, String typedPath, String branch, boolean createBranch, Runnable after) {
        Path target = root == null ? null : worktreeTarget(root, typedPath);
        if (target == null) {
            ui().setError(tr("status.git.worktreeBadPath", nz(typedPath)));
            return;
        }
        if (branch == null || branch.isBlank()) {
            ui().setError(tr(createBranch ? "status.git.worktreeNeedsNewBranch" : "status.git.worktreeNeedsBranch"));
            return;
        }
        String[] args;
        if (createBranch) {
            if (invalidBranchName(branch)) {
                return;
            }
            args = GitService.guarded(List.of("worktree", "add", "-b", branch), target.toString());
        } else {
            if (unsafe(branch)) {
                return;
            }
            args = GitService.guarded(List.of("worktree", "add"), target.toString(), branch);
        }
        runLocal(root, args, result -> {
            if (result.ok()) {
                ui().setStatus(tr("status.git.worktreeAdded", target));
                after.run();
            } else {
                fail(tr("status.git.worktreeFailed"), result);
            }
        });
    }

    /**
     * Removes a linked work tree after confirmation. Git refuses one with modified or untracked files; that
     * is answered with a second confirmation, naming that those files are deleted, before {@code --force}.
     * The main work tree and the one this window is in are never removed.
     */
    void removeWorktree(Path root, GitWorktrees.Worktree tree, Runnable after) {
        if (root == null || tree == null) {
            return;
        }
        if (tree.main()) {
            ui().setStatus(tr("status.git.worktreeMain"));
            return;
        }
        Path folder = onFileSystemOf(root, tree.path());
        if (folder == null) {
            ui().setError(tr("status.git.worktreeBadPath", tree.path()));
            return;
        }
        if (GitService.repoRelative(folder, root) != null) {
            ui().setStatus(tr("status.git.worktreeCurrent"));
            return;
        }
        if (git().confirmDestructive(removeWorktreeQuestion(tree.path(), false))) {
            removeWorktree(root, tree.path(), false, after);
        } else {
            after.run();
        }
    }

    private void removeWorktree(Path root, String path, boolean force, Runnable after) {
        String[] args = GitService.guarded(
                force ? List.of("worktree", "remove", "--force") : List.of("worktree", "remove"), path);
        // The boundary is the work tree being removed: its open buffers must not write into it afterwards. On the
        // repository's file system — a remote repository's work tree is on that host.
        Path folder = onFileSystemOf(root, path);
        git().aroundWorkingTreeMutation(
                        folder,
                        done -> service().runWorktreeMutation(root, tracked(args, done), args),
                        result -> {
                            switch (GitOutcome.of(result)) {
                                case OK -> {
                                    ui().setStatus(tr("status.git.worktreeRemoved", path));
                                    if (folder != null) {
                                        worktreeGone.accept(folder);
                                    }
                                    after.run();
                                }
                                case DIRTY_WORKTREE ->
                                    Platform.runLater(() -> {
                                        if (!force && git().confirmDestructive(removeWorktreeQuestion(path, true))) {
                                            removeWorktree(root, path, true, after);
                                        } else {
                                            ui().setStatus(tr("status.git.worktreeKept", path));
                                            after.run();
                                        }
                                    });
                                default -> fail(tr("status.git.worktreeFailed"), result);
                            }
                        },
                        null);
    }

    /**
     * {@code git worktree prune}: forgets work trees whose folders were deleted by hand. Those git listed as
     * prunable just before are handed to {@link #setWorktreeGone} once it has.
     */
    void pruneWorktrees(Path root, Runnable after) {
        if (root == null) {
            return;
        }
        service().worktrees(root, trees -> {
            List<Path> prunable = new ArrayList<>();
            for (GitWorktrees.Worktree tree : trees) {
                Path folder = tree.prunable() ? onFileSystemOf(root, tree.path()) : null;
                if (folder != null) {
                    prunable.add(folder);
                }
            }
            runLocal(root, new String[] {"worktree", "prune"}, result -> {
                if (result.ok()) {
                    ui().setStatus(tr("status.git.worktreesPruned"));
                    prunable.forEach(worktreeGone);
                    after.run();
                } else {
                    fail(tr("status.git.worktreeFailed"), result);
                }
            });
        });
    }

    // --- branch dropdown rows ----------------------------------------------------------------------

    /** The separator in {@link #rowActionIds}. */
    static final String ROW_SEPARATOR = "-";

    /**
     * Which secondary actions a branch row of the dropdown offers, in menu order. The current branch cannot
     * be merged into itself, compared with itself or deleted; a remote branch has no upstream of its own and
     * is deleted on its remote; "unset upstream" appears only where there is one. Pure.
     */
    static List<String> rowActionIds(BranchPopup.BranchRef branch) {
        List<String> ids = new ArrayList<>();
        ids.add("newFrom");
        if (!branch.current()) {
            ids.addAll(List.of("compare", ROW_SEPARATOR, "merge", "rebase"));
        }
        ids.add(ROW_SEPARATOR);
        if (branch.remote()) {
            ids.add("deleteRemote");
            return ids;
        }
        ids.addAll(List.of("rename", "setUpstream"));
        if (!nz(branch.upstream()).isEmpty()) {
            ids.add("unsetUpstream");
        }
        if (!branch.current()) {
            ids.addAll(List.of(ROW_SEPARATOR, "delete"));
        }
        return ids;
    }

    /**
     * The secondary menu of one branch row. {@code guard} wraps each action so it runs only while the
     * repository the dropdown listed is still the active one (see {@code GitWindowCoordinator.inRoot}).
     */
    List<BranchPopup.RowAction> rowActions(
            Path root,
            String current,
            GitService.Branches branches,
            BranchPopup.BranchRef branch,
            UnaryOperator<Runnable> guard) {
        return rowActions(root, current, branches, Map.of(), branch, guard);
    }

    /**
     * As above; {@code elsewhere} names the branches checked out in another work tree ({@link #checkedOutElsewhere}),
     * whose Delete row is grayed out and says where.
     */
    List<BranchPopup.RowAction> rowActions(
            Path root,
            String current,
            GitService.Branches branches,
            Map<String, String> elsewhere,
            BranchPopup.BranchRef branch,
            UnaryOperator<Runnable> guard) {
        String name = branch.name();
        List<BranchPopup.RowAction> actions = new ArrayList<>();
        for (String id : rowActionIds(branch)) {
            if (id.equals(ROW_SEPARATOR)) {
                actions.add(BranchPopup.RowAction.SEPARATOR);
                continue;
            }
            Runnable run = switch (id) {
                case "newFrom" -> () -> promptNewBranchFrom(root, name);
                case "compare" -> () -> compare(root, current, name);
                case "merge" -> () -> merge(root, current, name);
                case "rebase" -> () -> rebase(root, current, name);
                case "rename" -> () -> promptRename(root, name);
                case "setUpstream" -> () -> promptUpstream(root, name);
                case "unsetUpstream" -> () -> unsetUpstream(root, name);
                case "delete" -> () -> deleteBranch(root, current, name);
                default -> () -> deleteRemoteBranch(root, name, branches.remoteNames());
            };
            boolean danger = id.equals("delete") || id.equals("deleteRemote");
            // Set Upstream and Unset Upstream are commands for the current branch: on its row they are these rows.
            String command = name.equals(current) && (id.equals("setUpstream") || id.equals("unsetUpstream"))
                    ? "git." + id
                    : null;
            String inWorktree = id.equals("delete") ? elsewhere.get(name) : null;
            actions.add(new BranchPopup.RowAction(
                    tr("branch.row." + id, name, nz(current)),
                    danger,
                    guard.apply(run),
                    command,
                    inWorktree == null ? null : tr("status.git.branchInWorktree", name, inWorktree)));
        }
        return actions;
    }
}
