package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.Stage;

import com.editora.editor.EditorBuffer;
import com.editora.git.GitFormat;
import com.editora.git.GitLog;
import com.editora.git.GitLogQuery;
import com.editora.git.GitOperation;
import com.editora.git.GitRefNames;
import com.editora.git.GitRemotes;
import com.editora.git.GitSafety;
import com.editora.git.GitService;
import com.editora.git.RebasePlan;
import com.editora.github.Forge;
import com.editora.github.GitHubListQuery;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** Coordinates Git window actions and file navigation. */
final class GitWindowCoordinator {
    interface Host {
        FileWorkflowCoordinator fileWorkflows();

        Stage stage();

        OverlayHost overlayHost();

        StatusBar statusBar();

        ToolWindowManager toolWindows();

        GitPanel gitPanel();

        ToolWindow commitToolWindow();

        GitLogPanel gitLogPanel();

        GitLogPanel.Actions gitLogOps();

        ToolWindow gitLogToolWindow();

        GitHubPanel githubPanel();

        GitCoordinator git();

        DiffCoordinator diffCoordinator();

        GitHubCoordinator github();

        /** The GitLab integration (an alpha); {@code null} in a host that has none (a test's). */
        default @Nullable GitHubCoordinator gitlab() {
            return null;
        }

        /** The GitLab tool window's panel, built on first use; {@code null} in a host that has none. */
        default @Nullable GitHubPanel gitlabPanel() {
            return null;
        }

        @Nullable
        EditorBuffer openBufferFor(Path target);

        void reloadAllFromDiskSilently();

        void setStatus(String message);

        @Nullable
        EditorBuffer activeBuffer();

        void promptText(String title, String label, String initial, Consumer<String> onAccept);
    }

    private final Host host;

    /** Branch, remote and work-tree management — the dropdown's row actions and the {@code git.*} commands. */
    final GitBranchCoordinator branches;

    GitWindowCoordinator(Host host) {
        this.host = host;
        this.branches = new GitBranchCoordinator(host);
    }

    /** The path the Git Log is currently filtered to (file history), or null for the whole repo. */
    @Nullable
    Path gitLogFilter;

    /**
     * The repository (and its branch) whose commits the Git Log lists — or is about to list, the rows having
     * been cleared. Every action on a row runs here, never in whichever repository is active at click time:
     * commit hashes are shared between the worktrees and clones of a project, so a reset or checkout chosen
     * from one repository's history would otherwise succeed in another.
     */
    private @Nullable Path gitLogRoot;

    private String gitLogBranch = "";
    /** Bumped per load and per repository change; a log result for an earlier request is dropped. */
    private long gitLogGeneration;

    /**
     * Whether the log lists every branch, remote and tag rather than the checked-out branch. View state of
     * this window, kept for as long as it is open (not a setting).
     */
    boolean gitLogAllBranches;

    /** The history search the log shows the result of ({@link com.editora.git.GitLogQuery}); "" for none. */
    String gitLogSearch = "";

    /** A next-page request is in flight; a second one is not sent on top of it. */
    private boolean gitLogLoadingMore;

    /** A full (first-page) load is in flight; the next page waits for it. */
    private boolean gitLogLoading;

    /** What the rows on screen were listed for: a reload of the same listing keeps the depth loaded so far. */
    private @Nullable Object gitLogListing;

    /**
     * Asks which parent a merge is reverted against: given the merge and its parents, the 1-based mainline,
     * or null to cancel. A field so a test can answer without a dialog.
     */
    MainlineChooser mainlineChooser = this::chooseRevertMainline;

    /** Asks which parent of a merge commit is the mainline to keep: its 1-based number, or null when cancelled. */
    interface MainlineChooser {
        void choose(String hash, List<String> parents, Consumer<@Nullable Integer> onChosen);
    }

    /** Asks which parent a merge is cherry-picked against; a field for the same reason. */
    MainlineChooser cherryPickMainlineChooser = this::chooseCherryPickMainline;

    /** Confirms deleting a tag (tag, repository); a field for the same reason. */
    BiPredicate<String, String> tagDeleteConfirmer = this::confirmTagDelete;

    private boolean confirmTagDelete(String tag, String root) {
        return host.git().confirmDestructive(deleteTagQuestion(tag, root));
    }

    /** The words of the question before the tag {@code tag} of the repository {@code root} is deleted. */
    static Confirm.Question deleteTagQuestion(String tag, String root) {
        return new Confirm.Question(
                tr("dialog.deleteTag.title"),
                null,
                tr("dialog.deleteTag.content", tag, root),
                tr("dialog.deleteTag.action"));
    }

    /**
     * The words of the question before a reset in {@code mode} moves {@code branch} to {@code shortHash} and leaves
     * commits behind ({@code left}).
     */
    static Confirm.Question resetQuestion(
            String mode, String shortHash, String branch, Path root, GitService.LeftBehind left) {
        return new Confirm.Question(
                tr("dialog.gitReset.title"),
                null,
                GitHeadMoveWarning.resetPrompt(mode, shortHash, branch, root, left),
                tr("hard".equals(mode) ? "dialog.gitReset.hard" : "dialog.gitReset.title"));
    }

    /** The words of the question before checking out {@code shortHash} leaves commits behind ({@code left}). */
    static Confirm.Question checkoutCommitQuestion(String shortHash, GitService.LeftBehind left) {
        return new Confirm.Question(
                tr("dialog.gitCheckout.title"),
                null,
                GitHeadMoveWarning.checkoutPrompt(shortHash, left),
                tr("dialog.gitCheckout.action"));
    }

    /** IntelliJ-style branch dropdown (actions + Local/Remote branches), anchored to the status bar. */
    final BranchPopup branchPopup = new BranchPopup();

    /**
     * Stages (or unstages) the Commit window's selected rows — the palette twins of its context menu, so
     * the whole flow works without the mouse. Opens the window first, since acting on a selection the user
     * can't see would be a surprise, and echoes when the selection holds nothing to act on.
     */
    void stageSelectedInCommitWindow(boolean stage) {
        host.toolWindows().open(host.commitToolWindow(), true);
        boolean acted =
                stage ? host.gitPanel().stageSelected() : host.gitPanel().unstageSelected();
        if (!acted) {
            host.setStatus(tr(stage ? "status.git.nothingToStage" : "status.git.nothingToUnstage"));
        }
    }

    /** {@code git add -A} — the palette/menu twin of the Commit window's Stage All button. */
    void stageAll() {
        if (!host.git().reportIfNoRepo()) {
            host.git().gitOp(tr("status.git.stagedAll"), "add", "-A");
        }
    }

    /** The active buffer's file, or null (after reporting it) when the active tab has none. */
    private @Nullable Path activeFileOrReport() {
        EditorBuffer b = host.activeBuffer();
        Path file = b == null ? null : b.getPath();
        if (file == null) {
            host.setStatus(tr("status.noGitFile"));
        }
        return file;
    }

    /** Adds the active file to the repository's {@code .gitignore} (the tab/Project-tree menu action). */
    void addActiveFileToGitignore() {
        Path file = activeFileOrReport();
        if (file != null) {
            host.git().addToGitignore(file);
        }
    }

    /** Diffs the active file against a branch picked from the repository (the Project-tree menu action). */
    void compareActiveWithBranch() {
        Path file = activeFileOrReport();
        if (file != null) {
            host.diffCoordinator().diffPathVsBranch(file);
        }
    }

    /** Diffs the active file against a tag picked from the repository (the Project-tree menu action). */
    void compareActiveWithTag() {
        Path file = activeFileOrReport();
        if (file != null) {
            host.diffCoordinator().diffPathVsTag(file);
        }
    }

    /** How many commits one page of the Git Log holds; the next page is loaded on scroll or on request. */
    static final int LOG_PAGE = 200;

    /**
     * The most rows a reload brings back in one go. A reload asks again for as many commits as were loaded
     * (so the list does not shrink under the user after every Git command); past this it falls back to the
     * newest part — one {@code git log} of this size is a few megabytes and tens of milliseconds.
     */
    static final int LOG_RELOAD_LIMIT = 5_000;

    /** The refs fingerprint read just before the log on screen was read; empty until known, or when it failed. */
    private String gitLogRefs = "";

    /**
     * The refs fingerprint of the load in flight, read just before its page; null while it is not known yet (or
     * no load is in flight). A Git command that ends during a long read compares against it, so a stage or
     * unstage does not restart — and cancel — a search that already lists the refs as they are.
     */
    private @Nullable String gitLogPendingRefs;

    /** A Git command ended before the load in flight knew its fingerprint: compare once it lands. */
    private boolean gitLogRecheck;

    /** The page size in use; a field so a test can page through a handful of commits. */
    int logPageSize = LOG_PAGE;

    /** How many commits a reload of a listing with {@code loaded} rows asks for. Pure. */
    static int reloadSize(int loaded, boolean sameListing, int page) {
        return sameListing ? Math.clamp(loaded, page, Math.max(page, LOG_RELOAD_LIMIT)) : page;
    }

    /**
     * Subscribes to the Git engine: repository/branch changes re-target the log, and every completed
     * mutation (commit, pull, fetch, stash, checkout, …) reloads an open one.
     */
    void listenTo(GitCoordinator git) {
        git.onRepositoryChanged(this::repositoryChanged);
        git.onMutation(this::gitMutated);
        git.pushHandler = branches::push; // every push answers a non-fast-forward rejection with a choice
    }

    /**
     * A Git command finished. History may have moved (a commit, a pull) or only its decorations (a fetch
     * moves {@code origin/…}, a push too), so an open log is reloaded; the panel keeps its selection when the
     * same commits come back. A closed log loads on its next open.
     */
    void gitMutated() {
        Path root = gitLogRoot;
        if (root == null
                || host.gitLogToolWindow() == null
                || !host.toolWindows().isOpen(host.gitLogToolWindow())) {
            return;
        }
        switch (mutationCheck(root.equals(host.git().repoRoot()), gitLogLoading, gitLogPendingRefs, gitLogRefs)) {
            case RELOAD -> loadGitLog(gitLogFilter);
            case WAIT -> gitLogRecheck = true; // the in-flight load's fingerprint may predate this command
            case COMPARE -> {
                String before = gitLogLoading ? Objects.requireNonNull(gitLogPendingRefs) : gitLogRefs;
                long generation = gitLogGeneration;
                // A stage, unstage or discard moves no ref: re-reading (and re-searching) the history would be
                // wasted.
                host.git().service().refsFingerprint(root, now -> {
                    if (generation == gitLogGeneration // else a load began after this command: it is current
                            && logNeedsReload(before, now)
                            && root.equals(gitLogRoot)
                            && host.toolWindows().isOpen(host.gitLogToolWindow())) {
                        loadGitLog(gitLogFilter);
                    }
                });
            }
        }
    }

    /** What a finished Git command does to an open log; see {@link #mutationCheck}. */
    enum MutationCheck {
        /** Read the log again now. */
        RELOAD,
        /** Read the refs and reload only if they differ from the log's (on screen, or of the load in flight). */
        COMPARE,
        /** The load in flight has not read its refs yet: compare once it has. */
        WAIT
    }

    /**
     * Decides {@link MutationCheck}: another repository, or a log with no known fingerprint, reloads; a load in
     * flight is compared against the fingerprint read just before its page (it is waited for while unknown, as
     * it may have been read before the command ended), and a loaded log against the one its rows were read
     * with. Pure.
     */
    static MutationCheck mutationCheck(
            boolean sameRoot, boolean loading, @Nullable String pendingRefs, String shownRefs) {
        if (!sameRoot) {
            return MutationCheck.RELOAD;
        }
        if (loading) {
            if (pendingRefs == null) {
                return MutationCheck.WAIT;
            }
            return pendingRefs.isEmpty() ? MutationCheck.RELOAD : MutationCheck.COMPARE;
        }
        return shownRefs.isEmpty() ? MutationCheck.RELOAD : MutationCheck.COMPARE;
    }

    /** Whether the log listing must be read again: the refs moved, or either fingerprint is unknown. */
    static boolean logNeedsReload(String before, String now) {
        return before.isEmpty() || now.isEmpty() || !before.equals(now);
    }

    /** {@code git fetch --all --prune}: see {@link #FETCH_ARGS}. */
    void fetch() {
        host.git().gitSync(tr("gitlabel.fetch"), FETCH_ARGS);
    }

    /** {@code git pull} in the configured "Pull mode" (fast-forward only by default). */
    void pull() {
        host.git().gitPull();
    }

    /**
     * Editora's fetch prunes: without it a remote-tracking branch deleted on the server lives on locally
     * forever, and the "gone" marker the branch dropdown draws for a local branch whose upstream was deleted
     * never appears. {@code --prune} only removes stale {@code refs/remotes/…}; tags follow the user's own
     * {@code fetch.pruneTags}, and nothing is written to their configuration.
     */
    static final String[] FETCH_ARGS = {"fetch", "--all", "--prune"};

    /**
     * What choosing a remote-tracking branch in the dropdown does. {@code kind}: switch to local branch
     * {@code name} (it tracks this very remote branch, whatever its name); create a local branch that tracks it ({@code name} is
     * git's own choice, the remote branch's name); or ask for a name, {@code name} the suggestion — a local
     * branch of the remote branch's name exists but tracks something else, or nothing.
     */
    record RemoteCheckout(Kind kind, String name) {
        enum Kind {
            SWITCH,
            TRACK,
            ASK
        }
    }

    /**
     * Decides {@link RemoteCheckout} for {@code remoteBranch}: split at the longest known remote name (a remote
     * may itself hold a slash), then any local branch whose upstream is this remote branch is switched to — the
     * one of the same name first, so {@code origin/feature} reaches a {@code my-feature} that tracks it. A local
     * branch is never reused for its name alone: {@code upstream/feature} never switches to a {@code feature} that
     * tracks {@code origin/feature}; with no tracking branch and that name taken, the user is asked for a name,
     * {@code <remote>-<branch>} suggested. A branch checked out in another work tree is never switched to (git
     * refuses: "already used by worktree"); it still holds its name. Pure.
     */
    static RemoteCheckout remoteCheckout(
            String remoteBranch,
            List<GitService.BranchInfo> local,
            List<String> remoteNames,
            Set<String> heldElsewhere) {
        GitRemotes.RemoteBranch split = GitRemotes.split(remoteBranch, remoteNames);
        if (split == null) {
            return new RemoteCheckout(RemoteCheckout.Kind.TRACK, "");
        }
        GitService.BranchInfo tracking = null;
        boolean nameTaken = false;
        for (GitService.BranchInfo b : local) {
            boolean sameName = b.name().equals(split.branch());
            nameTaken |= sameName;
            if (remoteBranch.equals(b.upstream())
                    && !heldElsewhere.contains(b.name())
                    && (tracking == null || sameName)) {
                tracking = b; // the same-named one first, else the first local branch that tracks it
            }
        }
        if (tracking != null) {
            return new RemoteCheckout(RemoteCheckout.Kind.SWITCH, tracking.name());
        }
        return nameTaken
                ? new RemoteCheckout(RemoteCheckout.Kind.ASK, split.remote() + "-" + split.branch())
                : new RemoteCheckout(RemoteCheckout.Kind.TRACK, split.branch());
    }

    /** {@link #remoteCheckout} with no branch checked out in another work tree. Pure. */
    static RemoteCheckout remoteCheckout(
            String remoteBranch, List<GitService.BranchInfo> local, List<String> remoteNames) {
        return remoteCheckout(remoteBranch, local, remoteNames, Set.of());
    }

    /**
     * A remote-tracking row of the dropdown was chosen: see {@link #remoteCheckout}. The work trees are listed
     * now, not taken from the dropdown's own list, which may not have arrived yet.
     */
    private void checkoutRemoteRow(Path root, String remote, GitService.Branches branches) {
        host.git()
                .service()
                .worktrees(
                        root,
                        trees -> inRoot(
                                        root,
                                        () -> checkoutRemoteRow(
                                                root,
                                                remote,
                                                branches,
                                                GitBranchCoordinator.checkedOutElsewhere(root, trees)
                                                        .keySet()))
                                .run());
    }

    private void checkoutRemoteRow(Path root, String remote, GitService.Branches branches, Set<String> held) {
        RemoteCheckout choice = remoteCheckout(remote, branches.local(), branches.remoteNames(), held);
        switch (choice.kind()) {
            case SWITCH ->
                inRoot(root, () -> host.git().checkoutBranch(choice.name())).run();
            case TRACK ->
                GitLeaveDetachedHead.thenMove(
                        host.git(),
                        root,
                        remote,
                        () -> inRoot(root, () -> host.git().checkoutRemoteBranch(remote))
                                .run());
            case ASK -> {
                GitRemotes.RemoteBranch split = GitRemotes.split(remote, branches.remoteNames());
                this.branches.promptCheckoutRemoteAs(
                        root, remote, split == null ? remote : split.branch(), choice.name());
            }
        }
    }

    /**
     * Runs a branch-dropdown action only while the repository the dropdown was opened for is still the
     * active one. The dropdown lists the branches of one repository; every action it offers reaches the
     * engine's <em>active</em> repository, so after a switch (another window's tab, a worktree) the action
     * would run — a checkout, a pull — somewhere the list never described. It is refused instead.
     */
    private Runnable inRoot(Path root, Runnable action) {
        return () -> {
            if (!Objects.equals(root, host.git().repoRoot())) {
                host.setStatus(tr("status.git.repoChanged"));
                return;
            }
            action.run();
        };
    }

    /** Toggles the IntelliJ-style branch dropdown, fetching local + remote branches off-thread first. */
    void chooseBranch() {
        // Toggle: a second click on the git status segment closes the open dropdown. (autoHide fires on
        // the same click, hiding it, so also treat a just-now hide as "was open" and leave it closed.)
        if (branchPopup.isShown()) {
            branchPopup.hide();
            return;
        }
        if (branchPopup.justHidden()) {
            return;
        }
        // The repository this request is for. The branch list arrives asynchronously and the dropdown then
        // stays up for as long as the user reads it; everything below is tied to this root.
        Path root = host.git().repoRoot();
        if (root == null) {
            // Not under version control: the dropdown offers to clone a repository or to create one.
            branchPopup.showNoVcs(
                    host.stage(),
                    host.statusBar().gitSegmentNode(),
                    host.git()::cloneRepo,
                    () -> host.git().ifEnabled(host.git()::initRepo));
            return;
        }
        host.git().service().branches(root, branches -> {
            if (!Objects.equals(root, host.git().repoRoot())) {
                return; // another repository became active while the branches were being listed
            }
            List<BranchPopup.MenuAction> actions = List.of(
                    // Each row names its command so the popup takes the Git menu's own glyph (and chord) for it.
                    new BranchPopup.MenuAction(
                            tr("branch.newBranch"), "git.newBranch", inRoot(root, host.git()::newBranch)),
                    new BranchPopup.MenuAction(tr("branch.pull"), "git.pull", inRoot(root, this::pull)),
                    new BranchPopup.MenuAction(tr("branch.fetch"), "git.fetch", inRoot(root, this::fetch)),
                    new BranchPopup.MenuAction(tr("branch.push"), "git.push", inRoot(root, host.git()::gitPush)),
                    new BranchPopup.MenuAction(tr("branch.stash"), "git.stash", inRoot(root, host.git()::gitStash)),
                    new BranchPopup.MenuAction(
                            tr("branch.unstash"), "git.unstash", inRoot(root, host.git()::gitUnstash)),
                    new BranchPopup.MenuAction(
                            tr("branch.commit"), "git.commit", inRoot(root, host.git()::gitCommitFocus)));
            String current = host.git().branchName();
            // The branches checked out in other work trees, for the rows' Delete: listed after the dropdown is up
            // (a row menu opened before they arrive offers Delete, which then says where the branch is).
            Map<String, String> elsewhere = new HashMap<>();
            host.git()
                    .service()
                    .worktrees(root, trees -> elsewhere.putAll(GitBranchCoordinator.checkedOutElsewhere(root, trees)));
            branchPopup.show(
                    host.stage(),
                    host.statusBar().gitSegmentNode(),
                    current,
                    branches.local(),
                    branches.remote(),
                    branches.remoteNames(),
                    branches.remoteUrl(),
                    actions,
                    name -> inRoot(root, () -> host.git().checkoutBranch(name)).run(),
                    remote -> inRoot(root, () -> checkoutRemoteRow(root, remote, branches))
                            .run(),
                    // Each row's secondary menu (rename, merge, delete…), under the same root guard.
                    row -> this.branches.rowActions(root, current, branches, elsewhere, row, run -> inRoot(root, run)));
        });
    }

    /** The {@link GitHubPanel.Actions} the GitHub tool window routes user actions through. */
    GitHubPanel.Actions githubActions() {
        return forgeActions(Forge.GITHUB);
    }

    /** The coordinator of {@code forge}'s integration. */
    private GitHubCoordinator coordinator(Forge forge) {
        GitHubCoordinator c = forge == Forge.GITLAB ? host.gitlab() : host.github();
        return c != null ? c : host.github();
    }

    /** The panel of {@code forge}'s tool window. */
    private GitHubPanel panel(Forge forge) {
        GitHubPanel p = forge == Forge.GITLAB ? host.gitlabPanel() : null;
        return p != null ? p : host.githubPanel();
    }

    /** The {@link GitHubPanel.Actions} {@code forge}'s tool window routes user actions through. */
    GitHubPanel.Actions forgeActions(Forge forge) {
        return new GitHubPanel.Actions() {
            @Override
            public void refresh() {
                reloadForgePanel(forge);
            }

            @Override
            public void createPr() {
                coordinator(forge).createPr();
            }

            @Override
            public void showPrs() {
                fetchForge(forge, GitHubPanel.Mode.PRS);
            }

            @Override
            public void showIssues() {
                fetchForge(forge, GitHubPanel.Mode.ISSUES);
            }

            @Override
            public void showRuns() {
                fetchForge(forge, GitHubPanel.Mode.RUNS);
            }

            @Override
            public void viewRunLog(long runId, String workflowName) {
                coordinator(forge).viewRunLog(runId, workflowName);
            }

            @Override
            public void rerunRun(long runId, boolean failedOnly) {
                coordinator(forge).rerunRun(runId, failedOnly);
            }

            @Override
            public void cancelRun(long runId) {
                coordinator(forge).cancelRun(runId);
            }

            @Override
            public void showNotifications() {
                fetchForge(forge, GitHubPanel.Mode.NOTIFICATIONS);
            }

            @Override
            public void markNotificationRead(String threadId) {
                coordinator(forge)
                        .markNotificationRead(threadId, true, () -> panel(forge).notificationRead(threadId));
            }

            @Override
            public void notificationOpened(String threadId) {
                coordinator(forge)
                        .markNotificationRead(
                                threadId, false, () -> panel(forge).notificationRead(threadId));
            }

            @Override
            public boolean supportsRunJobs() {
                return coordinator(forge).supportsRunJobs();
            }

            @Override
            public void showRunJobs(long runId, String workflowName) {
                coordinator(forge).showRunJobs(runId, workflowName);
            }

            @Override
            public void downloadRunArtifacts(long runId, String workflowName) {
                coordinator(forge).downloadRunArtifacts(runId, workflowName);
            }

            @Override
            public void checkoutPr(int number) {
                coordinator(forge).checkoutNumber(number);
            }

            @Override
            public void reviewPr(int number) {
                coordinator(forge).reviewPrNumber(number);
            }

            @Override
            public void openUrl(String url) {
                coordinator(forge).openUrl(url);
            }

            @Override
            public void copyUrl(String url) {
                coordinator(forge).copyUrl(url);
            }
        };
    }

    /** The forges whose panel's busy indicator follows {@code GitHubCoordinator.callsInFlightProperty()} yet. */
    private final java.util.EnumSet<Forge> busyBound = java.util.EnumSet.noneOf(Forge.class);

    /** Re-fetches the GitHub tool window's current segment (PRs, Issues, Runs or Notifications). */
    void reloadGithubPanel() {
        reloadForgePanel(Forge.GITHUB);
    }

    /** Re-fetches {@code forge}'s tool window's current segment. */
    void reloadForgePanel(Forge forge) {
        GitHubPanel panel = panel(forge);
        panel.showLoading();
        fetchForge(forge, panel.mode());
    }

    /** Fetches one segment of the GitHub tool window; a failure is shown in the list, not as an empty one. */
    void fetchGithub(GitHubPanel.Mode mode) {
        fetchForge(Forge.GITHUB, mode);
    }

    /** Fetches one segment of {@code forge}'s tool window; a failure is shown in the list, not as an empty one. */
    void fetchForge(Forge forge, GitHubPanel.Mode mode) {
        GitHubPanel panel = panel(forge);
        if (busyBound.add(forge)) {
            // The toolbar spinner follows the user's gh calls queued or running (not the background polls).
            ReadOnlyIntegerProperty calls = coordinator(forge).callsInFlightProperty();
            calls.addListener((o, was, now) -> panel.setBusy(now.intValue() > 0));
            panel.setBusy(calls.get() > 0);
        }
        Consumer<String> failed = message -> panel.showError(mode, message);
        GitHubListQuery query = panel.query(mode); // state / mine / how many rows
        switch (mode) {
            case PRS -> coordinator(forge).fetchPrs(query, page -> panel.setPrs(page.items(), page.more()), failed);
            case ISSUES ->
                coordinator(forge).fetchIssues(query, page -> panel.setIssues(page.items(), page.more()), failed);
            case RUNS -> coordinator(forge).fetchRuns(query, page -> panel.setRuns(page.items(), page.more()), failed);
            case NOTIFICATIONS ->
                coordinator(forge)
                        .fetchNotifications(query, page -> panel.setNotifications(page.items(), page.more()), failed);
        }
        coordinator(forge).panelContext(panel::setContext); // whose rows these are (the repository is cached)
    }

    /**
     * The working-tree file a commit's {@code repoRel} blob is compared with. A file history lists <em>every</em>
     * file of the selected commit, so the history file is the working side only for its own row; any other row
     * is compared with its own working copy — never written into the history file.
     */
    static Path historyWorkingFile(Path root, Path historyFile, String repoRel) {
        return historyWorkingFile(root, historyFile, repoRel, null);
    }

    /**
     * As above, for a history that follows renames: {@code pathInCommit} is what the history file was called
     * in the selected commit. That row is the history file under its old name — it is compared with the file
     * as it is called now, not with a path that no longer exists.
     */
    static Path historyWorkingFile(
            Path root, @Nullable Path historyFile, String repoRel, @Nullable String pathInCommit) {
        if (historyFile != null
                && !Files.isDirectory(historyFile)
                && (repoRel.equals(pathInCommit) || repoRel.equals(GitService.repoRelative(root, historyFile)))) {
            return historyFile;
        }
        return root.resolve(repoRel);
    }

    /** The working side of a history row and whether it is on disk, as looked at off the FX thread. */
    private record WorkingSide(Path file, boolean there) {}

    /** The {@link GitLogPanel.Actions} the Git Log tool window routes user actions through. */
    GitLogPanel.Actions gitLogActions() {
        return new GitLogPanel.Actions() {
            @Override
            public void refresh() {
                loadGitLog(gitLogFilter);
            }

            @Override
            public void showAll() {
                loadGitLog(null);
            }

            @Override
            public void selected(String hash) {
                Path root = gitLogRoot;
                long generation = gitLogGeneration;
                if (root != null) {
                    host.git().service().commitFiles(root, hash, files -> {
                        if (generation == gitLogGeneration) {
                            host.gitLogPanel().setCommitFiles(hash, files);
                        }
                    });
                    host.git().service().commitDetails(root, hash, details -> {
                        if (generation == gitLogGeneration) {
                            host.gitLogPanel().setCommitDetails(details);
                        }
                    });
                }
            }

            @Override
            public void openFileDiff(String hash, String repoRel, @Nullable String origRepoRel) {
                host.diffCoordinator().diffCommitFile(gitLogRoot, hash, repoRel, origRepoRel);
            }

            @Override
            public void compareFileWithWorking(String hash, String repoRel) {
                Path root = gitLogRoot;
                if (root == null) {
                    return;
                }
                Path filter = gitLogFilter;
                String followed = host.gitLogPanel().followedPath(hash);
                // Which file is the working side, and whether it is there: looked at off the FX thread (PERF-01,
                // Pauta 6.2.0).
                OffFx.then(
                        "GitWindowCoordinator.compareFileWithWorking",
                        () -> {
                            Path working = historyWorkingFile(root, filter, repoRel, followed);
                            return new WorkingSide(working, Files.isRegularFile(working));
                        },
                        side -> {
                            WorkingSide known = side.value();
                            if (known == null) {
                                host.setStatus(tr("status.git.history.noWorkingCopy", repoRel));
                                return;
                            }
                            Path working = known.file();
                            if (!known.there() && host.openBufferFor(working) == null) {
                                // A deleted file has nothing to compare with: show what the commit did to it
                                // instead of answering only that the file is gone.
                                host.diffCoordinator()
                                        .diffCommitFile(
                                                root,
                                                hash,
                                                repoRel,
                                                host.gitLogPanel().followedOrigPath(hash, repoRel));
                                host.setStatus(tr("status.git.history.noWorkingCopy", repoRel));
                                return;
                            }
                            host.diffCoordinator().diffCommitFileVsWorking(root, hash, repoRel, working);
                        });
            }

            @Override
            public void openFile(String repoRel) {
                Path root = gitLogRoot;
                if (root == null) {
                    return;
                }
                Path file = root.resolve(repoRel);
                OffFx.then("GitWindowCoordinator.openFile", () -> Files.exists(file), there -> {
                    if (Boolean.TRUE.equals(there.value())) {
                        host.fileWorkflows().openPath(file);
                    } else {
                        host.setStatus(tr("status.git.fileGone", repoRel));
                    }
                });
            }

            @Override
            public void showFileHistory(String repoRel) {
                Path root = gitLogRoot;
                if (root != null) {
                    openGitLog(root.resolve(repoRel));
                }
            }

            @Override
            public void copyPath(String repoRel) {
                ClipboardContent content = new ClipboardContent();
                content.putString(repoRel);
                Clipboard.getSystemClipboard().setContent(content);
                host.setStatus(tr("status.copiedPath"));
            }

            @Override
            public void copyHash(String hash) {
                ClipboardContent content = new ClipboardContent();
                content.putString(hash);
                Clipboard.getSystemClipboard().setContent(content);
                host.setStatus(tr("status.git.copiedHash", GitFormat.shortHash(hash)));
            }

            @Override
            public void checkout(String hash) {
                checkoutCommitIn(gitLogRoot, hash);
            }

            @Override
            public void reset(String hash, String mode) {
                resetIn(gitLogRoot, gitLogBranch, hash, mode);
            }

            @Override
            public void revert(String hash) {
                revertIn(gitLogRoot, hash);
            }

            @Override
            public void loadMore() {
                loadMoreGitLog();
            }

            @Override
            public void toggleAllBranches() {
                GitWindowCoordinator.this.toggleAllBranches();
            }

            @Override
            public void searchHistory(String query) {
                searchGitLog(query);
            }

            @Override
            public void reviewCommit(String hash) {
                reviewCommitIn(gitLogRoot, hash);
            }

            @Override
            public void compareCommits(String olderHash, String newerHash) {
                compareCommitsIn(gitLogRoot, olderHash, newerHash);
            }

            @Override
            public void newTag(String hash) {
                createTagIn(gitLogRoot, hash);
            }

            @Override
            public void checkoutTag(String tag) {
                checkoutTagIn(gitLogRoot, tag);
            }

            @Override
            public void pushTag(String tag) {
                pushTagIn(gitLogRoot, tag);
            }

            @Override
            public void deleteTag(String tag) {
                deleteTagIn(gitLogRoot, tag);
            }

            @Override
            public void commitNotLoaded(String hash) {
                host.setStatus(tr("status.git.log.notLoaded", GitFormat.shortHash(hash)));
            }

            @Override
            public void createPatch(String hash) {
                host.git().patches().createCommitPatch(gitLogRoot, hash);
            }

            @Override
            public void cherryPick(String hash) {
                cherryPickIn(gitLogRoot, hash);
            }

            @Override
            public void interactiveRebase(String hash) {
                interactiveRebaseIn(gitLogRoot, hash);
            }

            @Override
            public void newBranch(String hash) {
                Path root = gitLogRoot; // before the prompt: the active repository can change while it is up
                host.promptText(tr("dialog.newBranch.title"), tr("dialog.newBranch.content"), "", input -> {
                    String name = input.strip();
                    if (!name.isEmpty() && root != null) {
                        GitLeaveDetachedHead.thenMove(
                                host.git(),
                                root,
                                hash,
                                () -> gitMutateIn(
                                        root, tr("status.createdBranch", name), "checkout", "-b", name, hash, "--"));
                    }
                });
            }
        };
    }

    /** What a {@code git.log.*} palette command does, given whether the log is on screen and what it selects. */
    enum LogCommand {
        /** The log is hidden: show and focus it, and ask for a commit. Nothing runs. */
        OPEN_AND_ASK,
        /** The log is on screen but selects nothing: focus it and ask. */
        ASK,
        /** The log is on screen with a commit selected: run on that commit. */
        RUN
    }

    /**
     * A {@code git.log.*} command (revert, cherry-pick, checkout, reset…) acts on "the selected commit". A
     * closed Git Log still remembers its last selection, so running then would revert or reset to a commit
     * the user cannot see — it never runs on a hidden selection.
     */
    static LogCommand logCommand(boolean logOpen, @Nullable String selectedHash) {
        if (!logOpen) {
            return LogCommand.OPEN_AND_ASK;
        }
        return selectedHash == null || selectedHash.isBlank() ? LogCommand.ASK : LogCommand.RUN;
    }

    /**
     * Runs {@code op} on the commit selected in the <em>visible</em> Git Log; otherwise opens and focuses the
     * log and asks for a commit to be chosen there first (see {@link #logCommand}). Git-gated.
     */
    void withSelectedCommit(Consumer<String> op) {
        host.git().ifEnabled(() -> {
            if (host.git().reportIfNoRepo()) {
                return;
            }
            String hash = host.gitLogPanel().selectedHash();
            switch (logCommand(host.toolWindows().isOpen(host.gitLogToolWindow()), hash)) {
                case OPEN_AND_ASK -> {
                    openGitLog(gitLogFilter);
                    host.setStatus(tr("status.git.log.chooseCommit"));
                }
                case ASK -> {
                    host.toolWindows().open(host.gitLogToolWindow(), true);
                    host.setStatus(tr("status.git.noCommitSelected"));
                }
                case RUN -> op.accept(hash);
            }
        });
    }

    /** Asks for the reset mode (soft/mixed/hard) then resets the selected commit (the {@code git.log.reset} command). */
    void promptGitReset(String hash) {
        // The active repository can change while the picker is up and during the confirmation after it; the
        // commit was selected in the log's repository, so that is captured first.
        Path root = gitLogRoot;
        String branch = gitLogBranch;
        QuickOpen<String> modes = new QuickOpen<>(
                tr("dialog.gitReset.title"),
                tr("dialog.gitReset.prompt"),
                () -> List.of("soft", "mixed", "hard"),
                mode -> mode,
                mode -> tr("dialog.gitReset.mode." + mode),
                mode -> resetIn(root, branch, hash, mode));
        modes.setCurrentItem(() -> "mixed"); // git's own default, and the one that loses nothing
        modes.setOverlayHost(host.overlayHost());
        modes.show(host.stage());
    }

    /**
     * {@code git reset --<mode> <hash>} in {@code root} — the repository the commit was listed from, captured
     * by the caller before any dialog. Git is first asked what the reset takes off the branch
     * ({@link GitHeadMoveWarning}): Hard is always confirmed, with the dialog a file discard uses, naming the
     * uncommitted work and the commits that will be lost and the repository and branch they are lost from;
     * Soft and Mixed are confirmed when commits would be left on no other branch or tag.
     */
    private void resetIn(@Nullable Path root, String branch, String hash, String mode) {
        if (root == null) {
            host.git().reportIfNoRepo();
            return;
        }
        String shortHash = GitFormat.shortHash(hash);
        host.git().service().commitsLeftBehind(root, hash, true, left -> {
            if (GitHeadMoveWarning.resetNeedsConfirmation(mode, left)
                    && !host.git().confirmDestructive(resetQuestion(mode, shortHash, branch, root, left))) {
                return;
            }
            gitMutateIn(root, tr("status.git.reset", mode, shortHash), "reset", "--" + mode, hash);
        });
    }

    /**
     * {@code git checkout <hash>} in {@code root}: HEAD becomes detached, which the result says. Leaving a
     * detached HEAD that has commits no branch or tag reaches abandons them, so that is confirmed first.
     */
    private void checkoutCommitIn(@Nullable Path root, String hash) {
        if (root == null) {
            host.git().reportIfNoRepo();
            return;
        }
        String shortHash = GitFormat.shortHash(hash);
        host.git().service().commitsLeftBehind(root, hash, false, left -> {
            if (GitHeadMoveWarning.checkoutNeedsConfirmation(left)
                    && !host.git().confirmDestructive(checkoutCommitQuestion(shortHash, left))) {
                return;
            }
            gitMutateIn(root, tr("status.git.checkedOutDetached", shortHash), "checkout", hash, "--");
        });
    }

    /**
     * Opens the Git Log tool window with the given filter (null = whole repo). A fresh open triggers the
     * load via the tool-window state listener; if the window is already open (no state change, so no
     * listener), the log is refreshed explicitly — so opening always shows current history.
     */
    void openGitLog(@Nullable Path filter) {
        gitLogFilter = filter;
        boolean wasOpen = host.toolWindows().isOpen(host.gitLogToolWindow());
        host.toolWindows().open(host.gitLogToolWindow());
        if (wasOpen) {
            loadGitLog(filter);
        }
    }

    /** Opens the Git Log tool window showing the whole-repo history. */
    void showGitLog() {
        openGitLog(null);
    }

    /** {@code tool.gitLog}: shows the log when it is hidden, hides it when it shows, as every tool command does. */
    void toggleGitLog() {
        if (host.toolWindows().isOpen(host.gitLogToolWindow())) {
            host.toolWindows().close(host.gitLogToolWindow());
        } else {
            showGitLog();
        }
    }

    /** Opens the Git Log filtered to the active file's history. */
    void showFileHistory() {
        EditorBuffer b = host.activeBuffer();
        if (b == null || b.getPath() == null) {
            host.setStatus(tr("status.git.history.noFile"));
            return;
        }
        openGitLog(b.getPath());
    }

    /**
     * Loads the first page of the log — the checked-out branch's history (or every branch's) when
     * {@code file} is null, else that file's, narrowed by the active history search. A reload of the listing
     * already on screen (after a Git command) asks again for as many commits as were loaded, so the list
     * keeps its depth, selection and scroll position.
     */
    void loadGitLog(@Nullable Path file) {
        gitLogFilter = file;
        Path root = host.git().repoRoot();
        long generation = ++gitLogGeneration;
        gitLogLoading = false; // the requests in flight are now stale: their callbacks do nothing
        gitLogLoadingMore = false;
        if (!Objects.equals(root, gitLogRoot)) {
            // Rows of another repository must not stay on screen while this one's history is fetched.
            host.gitLogPanel().setLog(List.of(), null);
            gitLogListing = null;
        }
        gitLogRoot = root;
        String branch = host.git().branchName();
        gitLogBranch = branch;
        if (root == null) {
            host.git().service().cancelHistoryRead(); // a search still running is for a repository that is gone
            host.gitLogPanel().setLog(List.of(), null);
            gitLogListing = null;
            host.git().reportIfNoRepo(); // echoes "not a repo" / "git not installed"
            return;
        }
        if (file != null) {
            // A file history has one path: a path: term cannot narrow it, so it is not kept as "searched".
            String search = GitLogQuery.withoutPathTerms(gitLogSearch);
            if (!search.equals(gitLogSearch)) {
                gitLogSearch = search;
                host.setStatus(tr("status.git.log.pathIgnored"));
            }
        }
        GitLogQuery query = GitLogQuery.parse(gitLogSearch);
        boolean all = gitLogAllBranches;
        Object listing = List.of(root, file == null ? "" : file, all, gitLogSearch);
        boolean searchedFile = file != null && !query.isEmpty();
        // A searched file history is read whole (see searchFileHistory); everything else a page at a time.
        int size = searchedFile
                ? LOG_RELOAD_LIMIT
                : reloadSize(host.gitLogPanel().loadedCount(), listing.equals(gitLogListing), logPageSize);
        GitLog.Request request = new GitLog.Request(all, file, searchedFile ? GitLogQuery.NONE : query, 0, size);
        GitLogPanel.View view = new GitLogPanel.View(
                file != null ? file.getFileName().toString() : null, branch, all, gitLogSearch, request.graphable());
        // Two or three stats in .git: off the FX thread (PERF-01, Pauta 6.2.0), landing for this load only.
        Thread.ofVirtual().name("git-log-shallow").start(() -> {
            boolean cut = shallow(root);
            Platform.runLater(() -> {
                if (generation == gitLogGeneration) {
                    host.gitLogPanel().setShallow(cut);
                }
            });
        });
        gitLogLoading = true;
        gitLogRefs = "";
        gitLogPendingRefs = null;
        gitLogRecheck = false; // this load reads the refs after the command that asked for a re-check
        // The refs are read BEFORE the page, on the same serial history lane: a fingerprint read after a commit
        // that the page missed would tell gitMutated the rows are current. Read first, it describes the rows'
        // state or an older one, and an older one only costs a reload. Both are queued at once, so the page
        // waits for no other Git work (a commit's hooks, a status read) on the way.
        host.git().service().cancelHistoryRead(); // the listing this one replaces is of no use any more
        historyRefsFingerprint(root, refs -> {
            if (generation != gitLogGeneration) {
                return;
            }
            gitLogPendingRefs = refs;
            if (gitLogRecheck) {
                gitLogRecheck = false;
                gitMutated(); // a command ended before these refs were known: compare against them now
            }
        });
        host.git().service().logPage(root, request, page -> {
            if (generation != gitLogGeneration) {
                return;
            }
            // Posted after the fingerprint (same lane, FX queue in order); "" only if that read was lost.
            String refs = Objects.requireNonNullElse(gitLogPendingRefs, "");
            if (searchedFile && page.error().isEmpty() && !page.entries().isEmpty()) {
                searchFileHistory(root, page, query, all, generation, listing, view, refs);
                return;
            }
            finishLoad(listing, page, view, refs);
        });
    }

    /**
     * Shows the page a load read, which is no longer loading. A re-check still waiting means its fingerprint
     * never came (the read was lost): the log then has none, and the command that waited reloads it.
     */
    private void finishLoad(Object listing, GitLog.Page page, GitLogPanel.View view, String refs) {
        boolean recheck = gitLogRecheck;
        gitLogLoading = false;
        gitLogListing = listing;
        gitLogRefs = refsAfterLoad(refs, page);
        gitLogPendingRefs = null;
        gitLogRecheck = false;
        host.gitLogPanel().setLog(page, view);
        if (recheck) {
            gitMutated();
        }
    }

    /**
     * The refs fingerprint read on the Git history lane, so it is read just before a page queued after it. The
     * one place the log reads it, so the engine's method can be swapped in without touching the load.
     */
    private void historyRefsFingerprint(Path root, Consumer<String> onResult) {
        host.git().service().refsFingerprintForHistory(root, onResult);
    }

    /**
     * The refs fingerprint kept for a log that has just loaded: the one read before its page, or none when the
     * page failed — the rows on screen are then an error, and the next Git command must read the log again
     * whether or not it moved a ref. Pure.
     */
    static String refsAfterLoad(String fingerprintBefore, GitLog.Page page) {
        return page.error().isEmpty() ? fingerprintBefore : "";
    }

    /**
     * Narrows a file history to the commits {@code query} finds. {@code --follow} cannot be searched — the
     * message, author and date limits drop the commit that renamed the file before git diffs it, and with
     * it every commit under the old name — so the search runs over every name the file has had
     * ({@link com.editora.git.GitLog#followedPaths}) and the unsearched {@code history} keeps the commits
     * it found: the rows, their order and the file's path in each stay those of the followed history.
     */
    private void searchFileHistory(
            Path root,
            GitLog.Page history,
            GitLogQuery query,
            boolean all,
            long generation,
            Object listing,
            GitLogPanel.View view,
            String refs) {
        GitLog.Request search =
                new GitLog.Request(all, null, query.withoutPaths(), GitLog.followedPaths(history), 0, LOG_RELOAD_LIMIT);
        host.git().service().logPage(root, search, found -> {
            if (generation != gitLogGeneration) {
                return;
            }
            GitLog.Page shown = searchedHistory(history, found);
            finishLoad(listing, shown, view, refs);
        });
    }

    /** The commits of {@code history} that the search {@code found}, or the search's failure. Pure. */
    static GitLog.Page searchedHistory(GitLog.Page history, GitLog.Page found) {
        if (!found.error().isEmpty()) {
            return found;
        }
        Set<String> hashes = new HashSet<>();
        for (GitLog.Entry entry : found.entries()) {
            hashes.add(entry.hash());
        }
        return history.keep(hashes, found.truncated());
    }

    /**
     * Whether {@code root} is a shallow clone: git keeps the cut-off commits in a {@code shallow} file of
     * the repository's (common) git directory. Two or three {@code stat}s and at most two tiny reads.
     */
    static boolean shallow(Path root) {
        if (root == null) {
            return false;
        }
        BlockingSites.enter("GitWindowCoordinator.shallow");
        try {
            Path git = root.resolve(".git");
            if (Files.isRegularFile(git)) { // a worktree or submodule: "gitdir: <path>"
                String pointer = Files.readString(git).strip();
                if (!pointer.startsWith("gitdir:")) {
                    return false;
                }
                git = root.resolve(pointer.substring("gitdir:".length()).strip())
                        .normalize();
                Path common = git.resolve("commondir");
                if (Files.isRegularFile(common)) { // a worktree shares the main repository's objects
                    git = git.resolve(Files.readString(common).strip()).normalize();
                }
            }
            return Files.isRegularFile(git.resolve("shallow"));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * Loads the page after the rows on screen (scrolling near the end, or "Load more").
     *
     * <p>A page is addressed by how many commits to skip, which is only right while the history above it
     * has not moved — and a commit made in a terminal moves it without Editora hearing of it. So the request
     * overlaps the loaded rows by one: the page must begin with the last loaded commit. When it does not, the
     * listing is reloaded to the new depth instead of appending rows that would repeat or skip a commit.
     */
    void loadMoreGitLog() {
        GitLogPanel panel = host.gitLogPanel();
        Path root = gitLogRoot;
        String anchor = panel.lastLoadedHash();
        if (root == null || anchor == null || gitLogLoading || gitLogLoadingMore || !panel.hasMore()) {
            return;
        }
        long generation = gitLogGeneration;
        int loaded = panel.loadedCount();
        Path file = gitLogFilter;
        gitLogLoadingMore = true;
        if (file != null) {
            // A file history is asked for again from the top, one page deeper: --skip counts every commit
            // git walks under --follow, not the ones it lists, so it cannot address the next page.
            GitLog.Request deeper =
                    new GitLog.Request(gitLogAllBranches, file, GitLogQuery.NONE, 0, loaded + logPageSize);
            host.git().service().logPage(root, deeper, page -> {
                if (generation != gitLogGeneration) {
                    return;
                }
                gitLogLoadingMore = false;
                if (!page.error().isEmpty()) {
                    host.setStatus(loadMoreFailed(page.error()));
                } else if (GitLog.continuesFromTop(page, loaded, anchor)) {
                    panel.appendLog(page.drop(loaded));
                } else {
                    loadGitLog(file); // history moved: reload to the depth already on screen
                }
            });
            return;
        }
        GitLog.Request request = new GitLog.Request(
                gitLogAllBranches, file, GitLogQuery.parse(gitLogSearch), loaded - 1, logPageSize + 1);
        host.git().service().logPage(root, request, page -> {
            if (generation != gitLogGeneration) {
                return; // a full load took over (it reset the flag)
            }
            gitLogLoadingMore = false;
            if (!page.error().isEmpty()) {
                // A failed read is not a moved history: reloading would hide the error behind the same rows.
                host.setStatus(loadMoreFailed(page.error()));
            } else if (continues(page, anchor)) {
                panel.appendLog(page.drop(1));
            } else {
                loadGitLog(file); // history moved: reload to the depth already on screen
            }
        });
    }

    /**
     * What the status line says when the next page of the log could not be read: git's first line of complaint.
     * The rows already loaded stay. Pure.
     */
    static String loadMoreFailed(String error) {
        String first = error == null ? "" : error.strip().lines().findFirst().orElse("");
        return tr("status.git.log.loadMoreFailed", first);
    }

    /** Whether {@code page}, requested with a one-commit overlap, begins with the last loaded commit. Pure. */
    static boolean continues(GitLog.Page page, String lastLoadedHash) {
        return page.error().isEmpty()
                && !page.entries().isEmpty()
                && page.entries().get(0).hash().equals(lastLoadedHash);
    }

    /** Switches the log between the checked-out branch and every branch, remote and tag, and reloads it. */
    void toggleAllBranches() {
        gitLogAllBranches = !gitLogAllBranches;
        host.setStatus(tr(gitLogAllBranches ? "status.git.log.allBranches" : "status.git.log.currentBranch"));
        showOrReloadGitLog();
    }

    /** Runs {@code query} over the whole history and lists the result; a blank query ends the search. */
    void searchGitLog(String query) {
        gitLogSearch = query == null ? "" : query.strip();
        showOrReloadGitLog();
    }

    /** Opens the log when it is hidden (which loads it); reloads it when it is on screen. */
    private void showOrReloadGitLog() {
        if (host.toolWindows().isOpen(host.gitLogToolWindow())) {
            loadGitLog(gitLogFilter);
        } else {
            host.toolWindows().open(host.gitLogToolWindow());
        }
    }

    /** {@code git.log.search}: shows the log with the caret in its filter box, where Enter searches history. */
    void focusGitLogSearch() {
        if (host.git().reportIfNoRepo()) {
            return;
        }
        host.toolWindows().open(host.gitLogToolWindow(), true);
        host.gitLogPanel().focusSearch();
        host.setStatus(tr("status.git.log.searchHint"));
    }

    /** {@code git.log.loadMore}: the next page of an open log. */
    void loadMoreCommand() {
        if (!host.toolWindows().isOpen(host.gitLogToolWindow())) {
            openGitLog(gitLogFilter);
        } else if (!host.gitLogPanel().hasMore()) {
            host.setStatus(tr("status.git.log.noMore"));
        } else {
            loadMoreGitLog();
        }
    }

    // --- whole-commit review and two-commit compare ------------------------------------------------

    /** Opens every file {@code hash} changed against its first parent as one multi-file review tab. */
    void reviewCommitIn(@Nullable Path root, String hash) {
        if (root == null) {
            host.git().reportIfNoRepo();
            return;
        }
        String shortHash = GitFormat.shortHash(hash);
        // Against the first parent — the pair the changed-files list and the single-file diff show. A root
        // commit has no parent; all of its files are additions, whose left side is empty without a lookup.
        host.git().service().commitFiles(root, hash, files -> {
            if (files.isEmpty()) {
                host.setStatus(tr("status.git.log.noFiles", shortHash));
                return;
            }
            host.diffCoordinator()
                    .reviewRevisions(
                            root,
                            tr("diff.title.commitReview", shortHash),
                            hash + "^1",
                            tr("diff.side.parent"),
                            hash,
                            tr("diff.title.vsCommitShort", shortHash),
                            files,
                            false);
        });
    }

    /** Opens the files that differ between two commits (older on the left) as one review tab. */
    void compareCommitsIn(@Nullable Path root, String olderHash, String newerHash) {
        if (root == null) {
            host.git().reportIfNoRepo();
            return;
        }
        String older = GitFormat.shortHash(olderHash);
        String newer = GitFormat.shortHash(newerHash);
        host.git().service().diffFiles(root, olderHash, newerHash, result -> {
            if (!result.ok()) {
                host.setStatus(tr("status.git.log.compareFailed", result.error()));
                return;
            }
            if (result.files().isEmpty()) {
                host.setStatus(tr("status.git.log.identical", older, newer));
                return;
            }
            host.diffCoordinator()
                    .reviewRevisions(
                            root,
                            tr("diff.title.commitCompare", older, newer),
                            olderHash,
                            tr("diff.title.vsCommitShort", older),
                            newerHash,
                            tr("diff.title.vsCommitShort", newer),
                            result.files(),
                            result.truncated());
        });
    }

    /** {@code git.log.compareSelected}: needs exactly two commits selected in the visible log. */
    void compareSelectedCommits() {
        withSelectedCommit(hash -> {
            List<String> selected = host.gitLogPanel().selectedHashes();
            if (selected.size() != 2) {
                host.setStatus(tr("status.git.log.selectTwo"));
                return;
            }
            compareCommitsIn(gitLogRoot, selected.get(1), selected.get(0));
        });
    }

    // --- revert (a merge needs a mainline) ---------------------------------------------------------

    /**
     * {@code git revert --no-edit} arguments. A merge has no single change to undo: git must be told which
     * parent is the mainline ({@code -m}), and without it fails with "is a merge but no -m option was given".
     */
    static String[] revertArgs(String hash, int mainline) {
        return mainline > 0
                ? new String[] {"revert", "--no-edit", "-m", String.valueOf(mainline), hash}
                : new String[] {"revert", "--no-edit", hash};
    }

    /**
     * {@code git cherry-pick} arguments. A merge, as for a revert, needs the parent it is replayed against
     * ({@code -m}); without it git fails with "is a merge but no -m option was given".
     */
    static String[] cherryPickArgs(String hash, int mainline) {
        return mainline > 0
                ? new String[] {"cherry-pick", "-m", String.valueOf(mainline), hash}
                : new String[] {"cherry-pick", hash};
    }

    /** Reverts {@code hash} in {@code root}; for a merge commit the mainline parent is asked for first. */
    void revertIn(@Nullable Path root, String hash) {
        withParents(
                root,
                hash,
                (r, parents) -> withMainline(
                        parents,
                        mainlineChooser,
                        hash,
                        "status.git.revertMergeCancelled",
                        mainline -> gitMutateIn(
                                r, tr("status.git.reverted", GitFormat.shortHash(hash)), revertArgs(hash, mainline))));
    }

    /** Cherry-picks {@code hash} into {@code root}'s branch; for a merge commit the mainline is asked for first. */
    void cherryPickIn(@Nullable Path root, String hash) {
        withParents(
                root,
                hash,
                (r, parents) -> withMainline(
                        parents,
                        cherryPickMainlineChooser,
                        hash,
                        "status.git.cherryPickMergeCancelled",
                        mainline -> gitMutateIn(
                                r,
                                tr("status.git.cherryPicked", GitFormat.shortHash(hash)),
                                cherryPickArgs(hash, mainline))));
    }

    // --- interactive rebase ----------------------------------------------------------------------------

    /**
     * {@code git.interactiveRebase}: picks the oldest commit to rewrite from the branch's last 100 back to its newest
     * merge ({@link GitService#rebaseCandidates}: a merge, or a commit behind one, would be refused once picked), then
     * shows the Interactive Rebase form for it and the commits after it.
     */
    void chooseInteractiveRebase() {
        Path root = host.git().reportIfNoRepo() ? null : host.git().repoRoot();
        if (root == null) {
            return;
        }
        host.git().service().rebaseCandidates(root, 100, commits -> {
            rebaseChoices = commits;
            if (commits.isEmpty()) {
                host.setStatus(tr("status.git.rebasePlan.nothingToRebase"));
                return;
            }
            QuickOpen<GitService.Commit> picker = new QuickOpen<>(
                    tr("command.git.interactiveRebase"),
                    tr("dialog.rebase.pickFrom"),
                    () -> commits,
                    c -> c.shortHash() + "  " + c.subject(),
                    c -> c.author() + " · " + c.date(),
                    c -> interactiveRebaseIn(root, c.hash()));
            picker.setOverlayHost(host.overlayHost());
            picker.show(host.stage());
        });
    }

    /**
     * Interactively Rebase from Here: the commits from {@code fromHash} (it included) to the tip of {@code root}'s
     * branch in the Interactive Rebase form; Start Rebasing runs the plan ({@link RebasePlan}). A conflict on the way
     * stops the rebase as any rebase stops, for the Commit window to resolve.
     */
    void interactiveRebaseIn(@Nullable Path root, String fromHash) {
        if (root == null) {
            host.git().reportIfNoRepo();
            return;
        }
        host.git().service().rebaseRange(root, fromHash, range -> {
            if (range.problem() != null) {
                host.setStatus(tr("status.git.rebasePlan." + range.problem()));
                return;
            }
            InteractiveRebaseDialog form = new InteractiveRebaseDialog(range.commits(), range.pushed());
            rebaseForm = form;
            OverlayInput.show(
                    host.overlayHost(),
                    tr("dialog.rebase.title", range.commits().size()),
                    form.body(),
                    form.list,
                    tr("dialog.rebase.start"),
                    form.runnable(),
                    () -> runRebase(root, range.base(), form),
                    null,
                    true);
        });
    }

    /** The commits the Interactive Rebase picker offered last (what a test reads). */
    List<GitService.Commit> rebaseChoices = List.of();

    /** The Interactive Rebase form shown last (what a test drives). */
    @Nullable
    InteractiveRebaseDialog rebaseForm;

    private void runRebase(Path root, @Nullable String base, InteractiveRebaseDialog form) {
        if (form.changesNothing()) {
            host.setStatus(tr("status.git.rebasePlan.unchanged"));
            return;
        }
        List<RebasePlan.Step> steps = form.steps();
        if (RebasePlan.tooLong(steps, base, com.editora.base.Os.isWindows())) {
            host.setStatus(tr("status.git.rebasePlan.tooLong"));
            return;
        }
        host.git()
                .mutateWorkingTreeCarrying(
                        root,
                        GitCoordinator.operationName(GitOperation.Kind.REBASE),
                        tr("status.git.rebasedInteractively"),
                        null,
                        RebasePlan.args(steps, base));
    }

    /** Hands {@code hash}'s parents to {@code then}: from its loaded row, else asked of git (any commit can be named). */
    private void withParents(@Nullable Path root, String hash, BiConsumer<Path, List<String>> then) {
        if (root == null) {
            host.git().reportIfNoRepo();
            return;
        }
        GitLog.Entry row = host.gitLogPanel().entry(hash);
        if (row != null) {
            then.accept(root, row.parents());
            return;
        }
        host.git()
                .service()
                .commitDetails(
                        root, hash, details -> then.accept(root, details == null ? List.of() : details.parents()));
    }

    /** Runs {@code run} with mainline 0 for an ordinary commit, else with the parent {@code chooser} answers. */
    private void withMainline(
            List<String> parents, MainlineChooser chooser, String hash, String cancelledKey, IntConsumer run) {
        if (parents.size() <= 1) {
            run.accept(0);
            return;
        }
        chooser.choose(hash, parents, chosen -> {
            if (chosen == null) {
                host.setStatus(tr(cancelledKey));
            } else {
                run.accept(chosen);
            }
        });
    }

    private void chooseRevertMainline(String hash, List<String> parents, Consumer<@Nullable Integer> onChosen) {
        chooseMainline(hash, parents, onChosen, false);
    }

    private void chooseCherryPickMainline(String hash, List<String> parents, Consumer<@Nullable Integer> onChosen) {
        chooseMainline(hash, parents, onChosen, true);
    }

    /**
     * The mainline picker: one row per parent, named by its short hash and, when loaded, its subject; worded for a
     * cherry-pick or a revert.
     */
    private void chooseMainline(
            String hash, List<String> parents, Consumer<@Nullable Integer> onChosen, boolean cherryPick) {
        List<Integer> numbers = IntStream.rangeClosed(1, parents.size()).boxed().toList();
        String keys = cherryPick ? "dialog.cherryPickMerge." : "dialog.revertMerge.";
        QuickOpen<Integer> picker = new QuickOpen<>(
                tr(keys + "title"),
                tr(keys + "prompt", GitFormat.shortHash(hash)),
                () -> numbers,
                number -> mainlineLabel(number, parents.get(number - 1)),
                number -> tr(keys + (number == 1 ? "first" : "other")),
                onChosen::accept);
        picker.setOnCancelled(() -> onChosen.accept(null));
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.stage());
    }

    private String mainlineLabel(int number, String parentHash) {
        GitLog.Entry parent = host.gitLogPanel().entry(parentHash);
        return tr(
                "dialog.revertMerge.parent",
                number,
                GitFormat.shortHash(parentHash),
                parent == null ? "" : parent.subject());
    }

    // --- tags --------------------------------------------------------------------------------------

    /**
     * {@code git tag} arguments for a new tag at {@code revision} (null: {@code HEAD}): lightweight, or
     * annotated when a message is given. The name has passed {@link com.editora.git.GitRefNames#isValidTag}, so
     * it cannot be an option; the message follows {@code -m} as its value whatever it begins with.
     */
    static String[] tagArgs(String name, String message, @Nullable String revision) {
        List<String> args = new ArrayList<>(List.of("tag"));
        if (message != null && !message.isBlank()) {
            args.addAll(List.of("-a", "-m", message.strip()));
        }
        args.add(name);
        if (revision != null) {
            args.add(revision);
        }
        return args.toArray(String[]::new);
    }

    /** {@code git.tag.create}: at the commit selected in the visible log, else at {@code HEAD}. */
    void createTagCommand() {
        if (host.git().reportIfNoRepo()) {
            return;
        }
        boolean logOpen = host.toolWindows().isOpen(host.gitLogToolWindow());
        String selected = logOpen ? host.gitLogPanel().selectedHash() : null;
        createTagIn(selected != null ? gitLogRoot : host.git().repoRoot(), selected);
    }

    /** Asks for a tag name, then a message (blank: a lightweight tag), and creates the tag at {@code hash}. */
    void createTagIn(@Nullable Path root, @Nullable String hash) {
        if (root == null) {
            host.git().reportIfNoRepo();
            return;
        }
        String at = hash == null ? "HEAD" : GitFormat.shortHash(hash);
        host.promptText(tr("dialog.newTag.title"), tr("dialog.newTag.content", at), "", input -> {
            String name = input.strip();
            if (name.isEmpty()) {
                return;
            }
            if (!GitRefNames.isValidTag(name)) {
                host.setStatus(tr("status.git.tag.invalidName", name));
                return;
            }
            // The first prompt is still closing: open the second one after it.
            Platform.runLater(() -> host.promptText(
                    tr("dialog.newTag.title"),
                    tr("dialog.newTag.message", name),
                    "",
                    message -> createTag(root, name, message, hash)));
        });
    }

    /** Creates the tag (validated here too: this is the one place the name reaches a command line). */
    void createTag(Path root, String name, String message, @Nullable String hash) {
        if (!GitRefNames.isValidTag(name) || (hash != null && !GitSafety.isSafeRevision(hash))) {
            host.setStatus(tr("status.git.tag.invalidName", name));
            return;
        }
        gitMutateIn(root, tr("status.git.tag.created", name), tagArgs(name, message, hash));
    }

    /** Checks out a tag (detached HEAD). {@code refs/tags/…} so a branch of the same name is not meant. */
    void checkoutTagIn(@Nullable Path root, String tag) {
        if (!validTag(tag)) {
            return;
        }
        if (root == null) {
            host.git().reportIfNoRepo();
            return;
        }
        GitLeaveDetachedHead.thenMove(
                host.git(),
                root,
                "refs/tags/" + tag,
                () -> gitMutateIn(root, tr("status.git.checkedOut", tag), "checkout", "refs/tags/" + tag, "--"));
    }

    /** Deletes a local tag after confirmation; the tag on a remote is not touched. */
    void deleteTagIn(@Nullable Path root, String tag) {
        if (root != null && validTag(tag) && tagDeleteConfirmer.test(tag, root.toString())) {
            gitMutateIn(root, tr("status.git.tag.deleted", tag), "tag", "-d", tag);
        }
    }

    /**
     * Pushes one tag to the branch's push remote. A push runs in the active repository, so it is refused
     * when that is no longer the one the tag was listed in.
     */
    void pushTagIn(@Nullable Path root, String tag) {
        if (root == null || !validTag(tag)) {
            return;
        }
        inRoot(
                        root,
                        () -> host.git()
                                .gitSync(
                                        tr("gitlabel.pushTag", tag),
                                        "push",
                                        GitService.PUSH_REMOTE,
                                        "refs/tags/" + tag))
                .run();
    }

    /** A tag name comes from repository data; one git itself would refuse to create is not passed on. */
    private boolean validTag(String tag) {
        if (GitRefNames.isValidTag(tag)) {
            return true;
        }
        host.setStatus(tr("status.git.unsafeRef", String.valueOf(tag)));
        return false;
    }

    /** {@code git.tag.delete} / {@code git.tag.push} / {@code git.tag.checkout}: pick a tag, then act on it. */
    void pickTagThen(String titleKey, BiConsumer<Path, String> action) {
        Path root = host.git().repoRootOrReport(); // the repository the picker lists, not whichever is active on choose
        if (root == null) {
            return;
        }
        host.diffCoordinator().pickTag(root, tr(titleKey), tag -> action.accept(root, tag));
    }

    /**
     * The active repository or its branch changed (a tab of another repository or worktree was activated, a
     * branch was switched, the folder is no longer a repository). The log must not keep offering the commits
     * of a repository its actions no longer run in: its rows are dropped at once, and the new repository's
     * history is loaded when the window is open (a closed window loads on its next open).
     */
    void repositoryChanged(Path root, String branch) {
        if (host.github() != null) {
            host.github().repositoryChanged(root, branch); // re-gate the GitHub window, drop stale CI checks
        }
        if (host.gitlab() != null) {
            host.gitlab().repositoryChanged(root, branch); // and the GitLab one
        }
        boolean sameRoot = Objects.equals(root, gitLogRoot);
        if (sameRoot && Objects.equals(branch, gitLogBranch)) {
            return;
        }
        if (!sameRoot && branchPopup.isShown()) {
            branchPopup.hide(); // it lists the branches of the repository that just stopped being active
        }
        gitLogBranch = branch;
        if (!sameRoot) {
            gitLogRoot = root;
            gitLogGeneration++;
            gitLogLoading = false;
            gitLogLoadingMore = false;
            gitLogPendingRefs = null;
            gitLogRecheck = false;
            // A file history belongs to the repository it was opened in. A path prefix cannot tell: the
            // file of a nested repository or a submodule lies under the outer root too, and listing it
            // there answered "No commits".
            gitLogFilter = null;
            gitLogSearch = ""; // a search of the previous repository's history
            gitLogListing = null;
            if (host.gitLogToolWindow() != null && host.gitLogToolWindow().contentIfBuilt() != null) {
                host.gitLogPanel().setLog(List.of(), null); // a panel not built yet has nothing to clear
            }
        }
        if (root != null
                && host.gitLogToolWindow() != null
                && host.toolWindows().isOpen(host.gitLogToolWindow())) {
            loadGitLog(gitLogFilter);
        }
    }

    /** A history mutation (checkout/reset/revert/cherry-pick/branch) in the repository the log lists. */
    void gitMutate(String successMessage, String... args) {
        gitMutateIn(gitLogRoot, successMessage, args);
    }

    /**
     * Runs the mutation in {@code root}, reports and refreshes. The log reloads through {@link #gitMutated},
     * as it does after every other Git command.
     */
    private void gitMutateIn(@Nullable Path root, String successMessage, String... args) {
        if (root == null) {
            host.git().reportIfNoRepo();
            return;
        }
        host.git().mutateWorkingTree(root, successMessage, null, args);
    }

    /** Project-tree Git ▸ Show File History for {@code file}: loads that file's Git log + opens the window. */
    void gitFileHistoryForPath(@Nullable Path file) {
        if (file == null) {
            host.setStatus(tr("status.git.history.noFile"));
            return;
        }
        // A folder has no file history: looked at off the FX thread (PERF-01, Pauta 6.2.0).
        OffFx.then("GitWindowCoordinator.gitFileHistoryForPath", () -> Files.isDirectory(file), dir -> {
            if (!Boolean.FALSE.equals(dir.value())) {
                host.setStatus(tr("status.git.history.noFile"));
            } else {
                openGitLog(file);
            }
        });
    }

    /**
     * Project tree / Map folder Git ▸ Show Git History: the repository's log searched for
     * the commits that touch {@code folder} — a {@code path:} term, which the log's search box then shows and can
     * clear. The repository's root is its whole log.
     */
    void gitFolderHistoryForPath(@Nullable Path folder) {
        Path root = host.git().repoRoot();
        if (folder == null || root == null) {
            host.git().reportIfNoRepo();
            return;
        }
        Path dir = folder.toAbsolutePath().normalize();
        if (!dir.startsWith(root)) {
            host.setStatus(tr("status.git.history.noFile"));
            return;
        }
        String relative = root.relativize(dir).toString().replace('\\', '/');
        gitLogFilter = null;
        searchGitLog(folderHistoryQuery(relative));
    }

    /** The log search for a folder's history: {@code path:<folder>}, quoted when the path has a blank. Pure. */
    static String folderHistoryQuery(String relative) {
        if (relative.isEmpty()) {
            return "";
        }
        return relative.chars().anyMatch(c -> c <= ' ')
                ? "path:\"" + relative.replace("\"", "") + "\""
                : "path:" + relative;
    }

    /** The current text of {@code file}: the open buffer's live text when open, else the on-disk content. */
    String currentTextOf(Path file) {
        EditorBuffer open = host.openBufferFor(file);
        if (open != null) {
            return open.getContent();
        }
        try {
            return Files.readString(file);
        } catch (IOException e) {
            return "";
        }
    }
}
