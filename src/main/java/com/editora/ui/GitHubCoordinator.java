package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.diff.PatchParser;
import com.editora.editor.EditorBuffer;
import com.editora.editor.TabContent;
import com.editora.editor.UiZoom;
import com.editora.git.GitRemotes;
import com.editora.git.GitService;
import com.editora.git.SshHosts;
import com.editora.github.ChecksParser;
import com.editora.github.ChecksPoll;
import com.editora.github.Forge;
import com.editora.github.ForgeReview;
import com.editora.github.GhInvocation;
import com.editora.github.GhVersion;
import com.editora.github.GitHubListQuery;
import com.editora.github.GitHubRemote;
import com.editora.github.GitHubService;
import com.editora.github.IssueListParser;
import com.editora.github.NotificationListParser;
import com.editora.github.PrCreateArgs;
import com.editora.github.PrDraft;
import com.editora.github.PrFilesParser;
import com.editora.github.PrLineDraft;
import com.editora.github.PrListParser;
import com.editora.github.PrReviewArgs;
import com.editora.github.PrReviewSummary;
import com.editora.github.PrThreads;
import com.editora.github.PrViewParser;
import com.editora.github.PrViewed;
import com.editora.github.RepoViewParser;
import com.editora.github.RunJobsParser;
import com.editora.github.RunListParser;
import com.editora.perf.AfterFirstPaint;
import com.editora.process.ProcessRunner;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * The stateful core of the GitHub integration (native {@code gh} CLI), the {@code GitCoordinator} analogue.
 * It owns the {@link GitHubService} (off-thread {@code gh} facade) + the cached availability, and the
 * user-facing flows: checking out a PR, reviewing a PR's diff in the existing diff viewer, opening the active
 * file on GitHub, creating a PR, and (slices 2/3) the PR/issue tool window + status-bar CI checks.
 *
 * <p>It rides on the Git integration: {@code gh} commands run with a working directory inside the repo (from
 * {@link GitCoordinator#repoRoot()}, else the active file's folder), so {@code gh} resolves owner/repo from
 * the git remote itself. PR diffs reuse the diff stack — {@code gh pr diff} → the pure {@link PatchParser} →
 * read-only text/text tabs via {@link DiffCoordinator#openDiff} — so no new diff code is needed.
 *
 * <p>Security: Editora never handles a token; {@code gh} holds the user's GitHub credentials and Editora only
 * shells out, consistent with the native-CLI Git design.
 */
final class GitHubCoordinator {

    /** Window surfaces the GitHub flows drive, beyond the shared {@link CoordinatorHost}. */
    interface WindowOps {
        /** After {@code gh pr checkout}, silently reload any open buffer whose file changed on disk. */
        void reloadAllFromDiskSilently();

        /** Re-checks the active file's on-disk stamp + reloads it if a gh command changed it under us. */
        void checkExternalChanges();

        /** This window's active keymap (for installing caret navigation on the create-PR form fields). */
        KeymapManager keymap();

        /** The app's shared config (where a pull request's unsent drafts are kept); null for a test's host. */
        default @Nullable SharedConfig sharedConfig() {
            return null;
        }

        /** (Slice 2) Sets whether the GitHub tool-window stripe button is available (repo is a GitHub repo). */
        void setGitHubWindowAvailable(boolean available);

        /** Makes the GitHub stripe visible for a first-time user, preserving any explicit show/hide choice. */
        void enableGitHubWindowByDefault();

        /** (Slice 2) Opens/toggles the GitHub tool window. */
        void toggleGitHubWindow();

        /** (Slice 3) Pushes the active PR's CI-check roll-up to the status bar (null = hide). */
        void setStatusBarChecks(ChecksParser.@Nullable ChecksSummary summary);

        /** Opens the PR review overview as a selected editor tab. */
        void addReviewTab(TabContent pane);

        /** Selects the already-open tab whose content is {@code pane}; {@code false} when it isn't open. */
        boolean selectTabOf(TabContent pane);

        /** Re-fetches the GitHub panel's current segment (after a rerun/cancel changes run state). */
        void reloadGitHubPanel();

        // --- the shared Output console, on its own owner-routed "CI" tab -----------------------

        /** Opens the Output console on the CI tab and puts it in the running state. */
        void ciLogStarted(String header, Runnable onStop);

        void ciLogAppend(String line);

        void ciLogFinished();

        void ciLogFailed(String message);
    }

    /** Above this many changed files, "Open all files" confirms first so a big PR can't spam tabs. */
    private static final int MAX_OPEN_ALL_WITHOUT_CONFIRM = 12;

    private final CoordinatorHost host;
    private final GitCoordinator git;
    private final DiffCoordinator diff;
    private final WindowOps ops;
    /** The forge this coordinator serves: GitHub ({@code gh}) or GitLab ({@code glab}, an alpha). */
    private final Forge forge;

    private final GitHubService service;

    /** Line comments on pull requests: their threads on GitHub and the drafts of a review not yet sent. */
    private final PrInlineReview inline = newInlineReview();

    private PrInlineReview newInlineReview() {
        return new PrInlineReview(new PrInlineReview.Host() {
            @Override
            public OverlayHost overlayHost() {
                return host.overlayHost();
            }

            @Override
            public void setStatus(String message) {
                host.setStatus(message);
            }

            @Override
            public void gh(Path dir, GhInvocation call, Consumer<ProcessRunner.Result> done) {
                service.prThreads(dir, call, done);
            }

            @Override
            public ForgeReview review() {
                return forge.review();
            }

            @Override
            public String text(String key, Object... args) {
                return forge.tr(key, args);
            }

            @Override
            public void installKeys(TextInputControl control) {
                TextInputKeymap.install(control, ops.keymap());
            }

            @Override
            public void openUrl(String url) {
                GitHubCoordinator.this.openUrl(url);
            }

            @Override
            public boolean confirm(Confirm.Question question) {
                return Confirm.ask(host.window(), question);
            }

            @Override
            public @Nullable SharedConfig shared() {
                return ops.sharedConfig();
            }
        });
    }

    /** The repo root whose remotes have been read (so the async check runs once per root). */
    private @Nullable Path remoteCheckedRoot;
    /**
     * The URLs of <em>all</em> of {@link #remoteCheckedRoot}'s remotes. Whether one of them is a GitHub host
     * (which drives the always-on surfaces) is decided against the hosts {@code gh} is signed in to, so it is
     * derived on demand ({@link #repoIsGitHub}) rather than cached as a boolean.
     */
    private List<String> remoteUrls = List.of();

    /** The name of the remote each of {@link #remoteUrls} belongs to, in the same order. */
    private List<String> remoteNames = List.of();

    /** The repo root whose open-PR/issue activity has been probed (so the async check runs once per root). */
    private @Nullable Path activityCheckedRoot;
    /** Whether {@link #activityCheckedRoot} has at least one open PR or issue (gates the tool-window stripe). */
    private boolean hasActivity;
    /** An activity probe is running: do not start another for the same root. */
    private boolean activityProbing;
    /**
     * The last activity probe could not find out (offline, rate limit): that is not "no activity", so it is
     * asked again — at the earliest at {@link #activityRetryAtNanos}, by {@link #activityRetry} or the next
     * gating, and automatically at most {@link #MAX_ACTIVITY_RETRIES} times.
     */
    private boolean activityUnknown;

    private long activityRetryAtNanos;
    private int activityRetries;
    private final PauseTransition activityRetry = new PauseTransition();

    private static final int MAX_ACTIVITY_RETRIES = 4;
    /** The first automatic retry's delay; each later one doubles it. (A field so a test need not wait.) */
    java.time.Duration activityRetryAfter = java.time.Duration.ofSeconds(15);

    /**
     * A command that meets a cached "gh missing / not signed in" re-probes — but not more often than this.
     * (A field so a test need not wait.)
     */
    java.time.Duration negativeReprobeAfter = java.time.Duration.ofSeconds(5);

    /** A pull request is a number <em>in a repository</em>: #7 of two repositories are two pull requests. */
    record ReviewKey(Path dir, int number) {}

    /** Open PR review tabs, keyed by repository + PR number (one tab per PR; re-review refreshes it). */
    private final Map<ReviewKey, PrReviewPane> reviewPanes = new HashMap<>();
    /** The viewed marks sent and not answered yet, per review: the state is read again after the last of them. */
    private final Map<ReviewKey, Integer> marksInFlight = new HashMap<>();

    /**
     * The repository the tool window's rows were listed from. A row carries only a PR number / run id, so its
     * actions must run there — not in whichever repository happens to be active when the row is clicked.
     */
    private @Nullable Path panelDir;

    /** Bumped per picker request, so only the latest picker opens (pickers are not generation-guarded by the service). */
    private long pickGen;

    /** The repository + branch the Git state was last seen with (see {@link #repositoryChanged}). */
    private @Nullable Path seenRoot;

    private String seenBranch = "";
    /** Whether the user has asked for the CI-checks roll-up (so a branch switch re-derives it). */
    private boolean checksWanted;
    /** Bumped per checks request and on every repository/branch change: a stale answer is dropped. */
    private long checksGen;
    /** Set by {@code github.refresh}: re-run the per-root probes, but keep their last answer meanwhile. */
    private boolean remoteStale;

    private boolean activityStale;

    GitHubCoordinator(CoordinatorHost host, GitCoordinator git, DiffCoordinator diff, WindowOps ops) {
        this(host, git, diff, ops, Forge.GITHUB);
    }

    GitHubCoordinator(CoordinatorHost host, GitCoordinator git, DiffCoordinator diff, WindowOps ops, Forge forge) {
        this.host = host;
        this.git = git;
        this.diff = diff;
        this.ops = ops;
        this.forge = forge;
        this.service = new GitHubService(forge);
    }

    /** The forge this coordinator serves. */
    Forge forge() {
        return forge;
    }

    /** {@code key}'s text in this forge's words ({@link Forge#tr}): the GitLab catalog keys for GitLab. */
    private String tr(String key, Object... args) {
        return forge.tr(key, args);
    }

    /** The off-thread {@code gh} facade (the slice-2 panel + slice-3 checks read through it). */
    GitHubService service() {
        return service;
    }

    /** Whether the GitHub integration is enabled in Settings. Off in Simple UI mode (like Git). */
    boolean isEnabled() {
        return forge.enabled(host.settings()) && !host.simpleModeActive();
    }

    /**
     * Runs {@code action} only when GitHub is enabled <em>and Git support is on</em>; otherwise reports which
     * of the two is off (disables the command).
     */
    void ifEnabled(Runnable action) {
        String off = disabledReason();
        if (off == null) {
            action.run();
        } else {
            host.setStatus(off);
        }
    }

    /**
     * Why no GitHub command can run at all, or {@code null}: the integration is switched off, or Git support
     * is — GitHub rides on the Git integration (the repository, its branch, its remotes), so with Git off
     * the tool window never appears and no command has a repository. Said in so many words, with the command
     * that turns Git on, instead of "open a file inside a GitHub repository".
     */
    private @Nullable String disabledReason() {
        if (!isEnabled()) {
            return tr("statusbar.tip.githubDisabled");
        }
        if (!git.isEnabled()) {
            return tr("status.github.gitDisabled", tr("command.view.toggleGit"));
        }
        return null;
    }

    /** How many {@code gh} calls are queued or running — for a busy indicator ({@code greaterThan(0)}). */
    ReadOnlyIntegerProperty callsInFlightProperty() {
        return service.activeCallsProperty();
    }

    /**
     * Reconciles the GitHub UI with the setting. When on: configures the {@code gh} command + probes
     * availability, then re-gates. When off: clears the tool-window/status surfaces. Runs at startup and on
     * every settings apply (the {@code GitCoordinator.applySupport} lifecycle slot).
     */
    void applySupport() {
        boolean on = isEnabled();
        if (!on) {
            ops.setGitHubWindowAvailable(false);
            ops.setStatusBarChecks(null);
            return;
        }
        // This runs on every settings save. The cached answer is dropped only when the gh command actually
        // changed; a good answer for the same command is simply re-applied (no gh process per save), and
        // anything else is re-probed with the last answer left standing meanwhile — so an open tool window
        // is not closed, nor a command answered "Checking for the gh CLI…", by an unrelated setting.
        boolean commandChanged = service.setCommand(forge.configuredPath(host.settings()));
        GitHubService.Availability cached = service.availability();
        Consumer<GitHubService.Availability> apply = a -> {
            // Installation, not authentication, determines the first-run visibility default. Availability
            // still requires authentication + a GitHub repo with activity, so this never exposes a dead stripe.
            if (a.found()) {
                ops.enableGitHubWindowByDefault();
            }
            applyGating();
        };
        if (!commandChanged && cached != null && cached.authenticated()) {
            apply.accept(cached);
        } else {
            // The gh probe is a process; at startup it waits for the first painted frame so it does not
            // compete with the file load. Until then the surfaces stay gated as "not found".
            AfterFirstPaint.run(() -> service.detect(apply));
        }
    }

    /** Re-derives the tool-window availability from cached state (called on tab switch, cheap/sync). */
    void refreshAvailability() {
        applyGating();
    }

    /**
     * Re-derives the always-on surfaces: the tool-window stripe shows when GitHub is enabled + {@code gh} is
     * usable + the repo is a GitHub repo <em>and has at least one open PR or issue</em> (nothing to review ⇒
     * no icon). Repo-scoped, not buffer-scoped — so it stays visible across tab switches within the same
     * project window (both the remote-host and the open-activity checks are cached per repo root).
     */
    private void applyGating() {
        Path context = contextDir();
        service.setLocation(context); // gh is asked on the machine the window's repository is on
        if (isEnabled() && service.availability() == null && context != null && Vfs.isRemote(context)) {
            // A host whose gh has not been asked yet: ask, then gate again. This machine's gh is asked by
            // applySupport, after the first painted frame, and never from here.
            service.detect(a -> applyGating());
        }
        boolean available = isEnabled() && ready() && repoIsGitHub() && hasOpenActivity();
        ops.setGitHubWindowAvailable(available);
        if (!available) {
            ops.setStatusBarChecks(null);
            Path root = git.repoRoot();
            String refused = isEnabled() && ready() ? rejectedRepoHost() : "";
            if (!refused.isEmpty() && root != null && !root.equals(rejectedNoticeRoot)) {
                rejectedNoticeRoot = root; // said once per repository, not on every tab switch
                host.setStatus(tr("status.github.hostRejected", refused));
            }
        }
        autoFetchChecks(available); // G12 hook (flows region): the roll-up needs no manual refresh
    }

    /**
     * Whether the repo has open PRs/issues, probed off-thread once per root (cached; re-gates on completion).
     * Only a real answer is cached: a probe that could not find out keeps the previous answer and is retried.
     */
    private boolean hasOpenActivity() {
        Path root = git.repoRoot();
        if (root == null) {
            return false;
        }
        boolean sameRoot = root.equals(activityCheckedRoot);
        boolean retryDue = activityUnknown && System.nanoTime() - activityRetryAtNanos >= 0;
        if (!sameRoot || activityStale || (retryDue && !activityProbing)) {
            // A re-probe of the SAME root keeps its last answer while it runs: forcing "no activity" would
            // close the open tool window on every github.refresh. A new root is unknown until probed.
            boolean previous = sameRoot && hasActivity;
            if (!sameRoot || activityStale) {
                activityRetries = 0;
            }
            activityCheckedRoot = root;
            activityStale = false;
            activityUnknown = false;
            activityProbing = true;
            activityRetry.stop();
            hasActivity = previous;
            service.openActivity(root, activity -> {
                if (!root.equals(activityCheckedRoot)) {
                    return; // no longer the current root (its own probe is running)
                }
                activityProbing = false;
                if (activity == GitHubService.Activity.DENIED) {
                    // Single sign-on: asking again changes nothing until the token is authorized. Not retried.
                    hasActivity = false;
                    if (!root.equals(ssoNoticeRoot)) {
                        ssoNoticeRoot = root;
                        GitHubService.Availability known = service.availability();
                        String h = GitHubRemote.hostAmong(remoteUrls, known == null ? List.of() : known.hosts());
                        host.setStatus(tr(
                                "status.github.ssoRequired",
                                h.isEmpty() ? forge == Forge.GITLAB ? "gitlab.com" : "github.com" : h,
                                tr("command.github.refresh")));
                    }
                    applyGating();
                    return;
                }
                if (activity == GitHubService.Activity.UNKNOWN) {
                    activityUnknown = true;
                    activityRetryAtNanos = System.nanoTime() + activityRetryAfter.toNanos();
                    if (activityRetries++ < MAX_ACTIVITY_RETRIES) {
                        activityRetry.setDuration(javafx.util.Duration.millis(
                                activityRetryAfter.toMillis() * (double) (1L << (activityRetries - 1)) + 50));
                        activityRetry.setOnFinished(e -> applyGating());
                        activityRetry.playFromStart();
                    }
                    return;
                }
                hasActivity = activity == GitHubService.Activity.YES;
                applyGating();
            });
        }
        return hasActivity;
    }

    /** Whether {@code gh} is present + has a sign-in (from the cached probe; false until probed). */
    private boolean ready() {
        GitHubService.Availability a = service.availability();
        return a != null && a.ready();
    }

    /**
     * Whether one of the current repo's remotes is a GitHub host — gates the always-on surfaces (the tool
     * window + checks) so they stay hidden on a GitLab/Gitea repo. Every remote counts, not only
     * {@code origin} (gh works from a fork whose GitHub remote is {@code upstream}), and "a GitHub host" is
     * one {@code gh} is signed in to when that is known ({@link GitHubRemote#anyGitHub}). The remotes are
     * read off-thread once per repo root (via the shared {@code GitService}) then re-gated; the palette
     * commands still run regardless and surface gh's own error. Returns false until the remotes of a new
     * root have been read.
     */
    private boolean repoIsGitHub() {
        Path root = git.repoRoot();
        if (root == null) {
            return false;
        }
        if (!root.equals(remoteCheckedRoot) || remoteStale) {
            boolean same = root.equals(remoteCheckedRoot); // see hasOpenActivity()
            List<String> previous = same ? remoteUrls : List.of();
            remoteNames = same ? remoteNames : List.of();
            remoteCheckedRoot = root;
            remoteStale = false;
            remoteUrls = previous;
            git.service().remotes(root, remotes -> {
                if (root.equals(remoteCheckedRoot)) { // still the current root
                    List<String> urls = new ArrayList<>();
                    List<String> names = new ArrayList<>();
                    for (GitRemotes.Remote remote : remotes) {
                        urls.add(remote.fetchUrl());
                        urls.add(remote.pushUrl());
                        names.add(remote.name());
                        names.add(remote.name());
                    }
                    remoteUrls = urls;
                    remoteNames = List.copyOf(names);
                    applyGating();
                    // An SSH remote may name an ~/.ssh/config alias (git@github-work:o/r.git): ssh -G says which
                    // host it stands for — off the FX thread, on the repository's machine — and the surfaces are
                    // gated again.
                    service.resolveRemoteHosts(root, urls, resolved -> {
                        if (root.equals(remoteCheckedRoot) && remoteUrls == urls && !resolved.equals(urls)) {
                            remoteUrls = resolved;
                            applyGating();
                        }
                    });
                }
            });
        }
        GitHubService.Availability a = service.availability();
        return GitHubRemote.anyOn(forge, remoteUrls, a == null ? List.of() : a.hosts());
    }

    /**
     * The host whose refused {@code gh} token stops gh in the current repository, or {@code ""}: with another host
     * signed in gh still reads as signed in, so without this the window just stayed hidden. A fork whose other
     * remote is on a signed-in host is not refused unless gh would use the remote on the refused one
     * ({@link GitHubRemote#refusedHost}).
     */
    private String rejectedRepoHost() {
        GitHubService.Availability a = service.availability();
        if (a == null || a.rejectedHosts().isEmpty() || git.repoRoot() == null) {
            return "";
        }
        return GitHubRemote.refusedHost(remoteNames, remoteUrls, a.hosts(), a.rejectedHosts());
    }

    /** The repository root the refused-token notice was last given for, so it is said once per repository. */
    private @Nullable Path rejectedNoticeRoot;

    /** The repository root the single sign-on notice was last given for. */
    private @Nullable Path ssoNoticeRoot;

    // --- readiness guard shared by every gh flow -------------------------------------------------

    /** Runs {@code then} with the repo working directory once GitHub is enabled + {@code gh} is usable + in a
     *  repo; otherwise echoes the precise reason (disabled / Git off / gh missing / not signed in / no repo). */
    private void ready(Consumer<Path> then) {
        readyIn(null, then);
    }

    /**
     * {@link #ready(Consumer)} for an action that already belongs to a repository — a tool-window row, a PR
     * review tab: {@code captured} (when non-null) is used instead of the active tab's repository, which is a
     * different one, or none at all, by the time the row or the tab's own link is clicked. Returns the reason
     * the action could not run (already echoed), or {@code null} when {@code then} ran.
     *
     * <p>A cached "gh missing / not signed in" is not final: meeting it starts a fresh probe (bounded by
     * {@link #negativeReprobeAfter}), so installing gh or running {@code gh auth login} takes effect
     * without {@code github.refresh}. An unverified sign-in (GitHub was unreachable when probed) lets the
     * command run — if GitHub still cannot be reached, gh says exactly that.
     */
    private @Nullable String readyIn(@Nullable Path captured, Consumer<Path> then) {
        String reason = disabledReason();
        Path dir = null;
        service.setLocation(captured != null ? captured : contextDir());
        GitHubService.Availability a = service.availability();
        if (reason != null) {
            // disabled, or Git support is off
        } else if (a == null) {
            service.detect(av -> applyGating()); // not probed yet — kick one off; the user can retry
            reason = tr("status.github.checking");
        } else if (!a.ready()) {
            reason = notReadyReason(a);
            reprobe(a);
        } else {
            if (a.unverified()) {
                reprobe(a);
            }
            dir = captured != null ? captured : contextDir();
            String refused = captured == null ? rejectedRepoHost() : "";
            if (dir == null) {
                reason = tr("status.github.noRepo");
            } else if (!refused.isEmpty()) {
                reason = tr("status.github.hostRejected", refused); // gh would only answer "401"
            }
        }
        if (reason != null) {
            host.setStatus(reason);
            return reason;
        }
        then.accept(dir);
        return null;
    }

    /** Why {@code gh} cannot be used, for an availability that is not {@link GitHubService.Availability#ready()}. */
    private String notReadyReason(GitHubService.Availability a) {
        if (!a.found()) {
            return tr("status.github.ghNotFound");
        }
        return tr(
                a.auth() == GitHubService.AuthState.REJECTED
                        ? "status.github.tokenRejected"
                        : "status.github.notAuthenticated");
    }

    /**
     * Asks {@code gh} again after a command met the cached answer {@code was} (see {@link #readyIn}). When
     * that turns "not usable" into "usable", the surfaces are re-gated, the tool window reloads, and the
     * status bar says so — the command the user just ran can simply be run again.
     */
    private void reprobe(GitHubService.Availability was) {
        service.redetectIfOlderThan(negativeReprobeAfter, now -> {
            applyGating();
            if (now.ready() && !was.ready() && isEnabled()) {
                host.setStatus(tr("status.github.ready"));
                ops.reloadGitHubPanel();
            }
        });
    }

    /** The working directory for {@code gh}: the git repo root, else the active file's folder, else null. */
    private @Nullable Path contextDir() {
        Path root = git.repoRoot();
        if (root != null) {
            return root;
        }
        EditorBuffer b = host.activeBuffer();
        Path file = b == null ? null : b.getPath();
        if (file == null || !RemoteExec.runsFor(file)) {
            return null;
        }
        // A buffer's path is a file: no need to ask the disk on the FX thread (PERF-01, Pauta 6.2.0), nor the
        // server, a round trip.
        return file.getParent();
    }

    // --- refresh / toggle ------------------------------------------------------------------------

    /** Re-detects {@code gh}, re-gates the surfaces, and refreshes the CI-checks segment (the {@code github.refresh}
     *  command). The checks are also fetched on their own per branch and polled while pending (see
     *  {@link #autoFetchChecks}); this is the manual "ask again now". */
    void refresh() {
        // Invalidate the per-root caches so the stripe re-evaluates (e.g. after the repo's first PR is opened).
        // Their last answers stand until the new ones arrive, so an open tool window is not closed meanwhile.
        remoteStale = true;
        activityStale = true;
        SshHosts.invalidate(); // an edited ~/.ssh/config, or a slow ssh answered for: ask again
        // A probe that starts now: one already running may have read gh before the change this refresh is for.
        ifEnabled(() -> service.redetect(a -> {
            applyGating();
            host.setStatus(
                    !a.ready()
                            ? notReadyReason(a)
                            : tr(a.unverified() ? "status.github.unverified" : "status.github.ready"));
            if (a.ready()) {
                refreshChecks(contextDir());
            }
        }));
    }

    /**
     * The active repository or its branch changed (told by {@code GitCoordinator.applyState} through the
     * window). The tool-window gating is re-derived at once — a tab switch evaluates it before the
     * asynchronous Git refresh has landed, so the stripe used to appear only on the <em>next</em> switch —
     * and the CI roll-up, which describes one branch's pull request, is dropped rather than left showing the
     * previous branch's result. After a branch change inside the same repository it is fetched again when the
     * user has asked for it before; switching repositories only clears it (no {@code gh} call per tab switch).
     */
    void repositoryChanged(Path root, String branch) {
        String now = branch == null ? "" : branch;
        boolean sameRoot = Objects.equals(root, seenRoot);
        if (sameRoot && now.equals(seenBranch)) {
            return;
        }
        boolean branchSwitch = sameRoot && root != null && !seenBranch.isEmpty();
        seenRoot = root;
        seenBranch = now;
        pushPanelContext(); // the tool window names the branch
        if (!isEnabled()) {
            return;
        }
        checksGen++;
        forgetChecks(branchSwitch ? root : null);
        ops.setStatusBarChecks(null);
        if (root != null) {
            applyGating(); // losing the repository (a non-file tab) is still left to the tab-switch path
        }
        if (branchSwitch && checksWanted && ready() && !checksAskedFor(root, now)) {
            refreshChecks(root);
        }
    }

    /** Flips the {@code githubSupport} setting (the {@code view.toggleGithub} palette command). */
    void toggleSupport() {
        Settings s = host.settings();
        forge.setEnabled(s, !forge.enabled(s));
        host.requestSave();
        applySupport();
        host.syncSettingsWindow();
        host.setStatus(tr("status.toggle.github", tr(forge.enabled(s) ? "common.on" : "common.off")));
    }

    // --- PR checkout -----------------------------------------------------------------------------

    /** Picks an open PR and checks it out ({@code gh pr checkout}); refreshes Git + reloads changed buffers. */
    void checkoutPr() {
        ready(dir -> pickPr(dir, tr("github.picker.checkoutTitle"), pr -> doCheckout(dir, pr.number())));
    }

    /** Checks out a specific PR by number (the panel's row action). */
    void checkoutNumber(int number) {
        readyIn(panelDir, dir -> doCheckout(dir, number));
    }

    private void doCheckout(Path dir, int number) {
        // `gh pr checkout` switches branches just as `git checkout` does, so it goes through the same
        // boundary: saves queued for files in the repository are superseded before and after it (a pending
        // save must not write the old branch's text over the checked-out file), then the Git UI refreshes
        // and clean buffers reload — on failure too, since a refused checkout can still have moved files.
        // In `dir`'s repository, not the active tab's: a row of the tool window (or a review tab's link)
        // checks out in the repository it was listed from, and it is that repository's pending saves that
        // must not land on the switched files.
        // From a detached HEAD the commits made there that no branch keeps would be left to the reflog: asked
        // first, as every other command that moves HEAD does. The pull request's head is usually not fetched
        // yet, so git may not be able to count them — then the question says it could not tell.
        Path root = mutationRoot(dir, git.repoRoot());
        GitLeaveDetachedHead.thenMove(
                git,
                root,
                forge.numberMark() + number,
                () -> git.aroundWorkingTreeMutation(
                        root,
                        done -> {
                            host.setStatus(tr("status.github.checkingOut", number));
                            service.prCheckout(dir, number, done);
                        },
                        r -> {
                            if (r.ok()) {
                                host.setStatus(tr("status.github.checkedOut", number));
                                Platform.runLater(ops::checkExternalChanges);
                                refreshChecks(dir); // the checked-out branch's PR may have CI checks
                            } else {
                                ghError(tr("status.github.checkoutFailed"), r.message());
                            }
                        },
                        null));
    }

    /**
     * The repository a {@code gh} working-tree mutation run in {@code dir} rewrites: {@code dir} itself when
     * it was captured from a listing (a repository root), and the active repository only when {@code dir} lies
     * inside it (the palette flow, where {@code dir} may be the active file's folder). Pure.
     */
    static Path mutationRoot(Path dir, @Nullable Path activeRoot) {
        return activeRoot != null && dir != null && dir.startsWith(activeRoot) ? activeRoot : dir;
    }

    // --- PR diff review --------------------------------------------------------------------------

    /** Picks an open PR and opens its changed files in a review tab (GitHub "Files changed" style). */
    void viewPrDiff() {
        ready(dir -> pickPr(dir, tr("github.picker.diffTitle"), pr -> doPrDiff(dir, pr.number())));
    }

    /** Opens a specific PR's review tab by number (the panel's row action / double-click). */
    void reviewPrNumber(int number) {
        readyIn(panelDir, dir -> doPrDiff(dir, number));
    }

    /** Opens pull request {@code number} of the repository at {@code dir} in its review tab: the ADE's PR pane. */
    void reviewPrIn(Path dir, int number) {
        readyIn(dir, d -> doPrDiff(d, number));
    }

    /**
     * The {@code gh} calls of the load of each pull request's review that is in flight: a newer load of the same
     * pull request (Refresh pressed again) kills them, so repeated presses do not pile up downloads.
     */
    private final Map<ReviewKey, List<ProcessRunner.Cancellation>> reviewLoads = new HashMap<>();

    /**
     * Fetches the PR's metadata, then its diff, then opens the review tab. The order matters: a review from the tab
     * is pinned to the head commit the detail names, so the detail is read first, the diff after it, and the head
     * asked for once more when the diff has arrived ({@link #headMovedWhileLoading}). A push in between would pair
     * the diff of one head with another: the tab then says so and its review is not pinned. The metadata
     * ({@code gh pr view}) is optional — if it fails, the tab still opens with a number-only header, and a tab
     * already open keeps the details it shows and says the refresh of them failed; only a failed diff aborts. A
     * newer load of the same pull request cancels this one. Every step delivers on the FX thread.
     */
    private void doPrDiff(Path dir, int number) {
        ReviewKey key = new ReviewKey(dir, number);
        List<ProcessRunner.Cancellation> previous = reviewLoads.remove(key);
        if (previous != null) {
            previous.forEach(ProcessRunner.Cancellation::cancel);
        }
        List<ProcessRunner.Cancellation> calls = new ArrayList<>();
        reviewLoads.put(key, calls);
        // A step that lands after a newer load (or the tab's closing) took over starts nothing more.
        BooleanSupplier current = () -> reviewLoads.get(key) == calls;
        calls.add(service.prView(dir, number, view -> {
            if (current.getAsBoolean()) {
                calls.add(service.prDiff(dir, number, res -> {
                    if (current.getAsBoolean()) {
                        reviewDiffArrived(dir, number, key, calls, view, res);
                    }
                }));
            }
        }));
    }

    /** The second step of {@link #doPrDiff}: the diff (or the files API's answer) arrived after the detail. */
    private void reviewDiffArrived(
            Path dir,
            int number,
            ReviewKey key,
            List<ProcessRunner.Cancellation> calls,
            GitHubService.PrViewResult view,
            GitHubService.DiffResult res) {
        String detailError = view.detail() == null ? failureLine(tr("github.review.detailFailed"), view.error()) : "";
        if (res.ok()) {
            // A diff cut off at the capture limit lost its last files: the tab and the status bar say so.
            String cut = res.truncated() ? tr("status.github.diffCannotShowAll") : "";
            confirmHeadThenOpen(dir, number, key, calls, view.detail(), res.files(), cut, detailError, res.truncated());
        } else if (PrFilesParser.diffTooLarge(res.error())) {
            // GitHub refuses the whole diff above 300 files / 20,000 lines; the files API still lists
            // every file with its own hunks, so the review opens from that and says so.
            host.setStatus(tr("status.github.prDiffFallback", number));
            calls.add(service.prFiles(dir, number, files -> {
                if (reviewLoads.get(key) != calls) {
                    return;
                }
                if (!files.ok()) {
                    reviewLoads.remove(key, calls);
                    ghError(tr("status.github.diffFailed"), files.error());
                    return;
                }
                String notice = fallbackNotice(forge, files.files());
                if (files.truncated()) { // the API's answer itself passed the capture limit
                    notice += " " + tr("status.github.diffCannotShowAll");
                }
                confirmHeadThenOpen(
                        dir, number, key, calls, view.detail(), files.files().files(), notice, detailError, false);
            }));
        } else {
            reviewLoads.remove(key, calls);
            ghError(tr("status.github.diffFailed"), res.error());
        }
    }

    /**
     * The last step of {@link #doPrDiff}: when the detail names a head commit, asks for the head once more and
     * opens the tab — unpinned, saying new commits were pushed meanwhile, when it moved. {@code cut}: the diff
     * stopped at the capture limit, which the status bar says too.
     */
    private void confirmHeadThenOpen(
            Path dir,
            int number,
            ReviewKey key,
            List<ProcessRunner.Cancellation> calls,
            PrViewParser.@Nullable PrDetail detail,
            List<PatchParser.FilePatch> files,
            String diffNotice,
            String detailError,
            boolean cut) {
        if (detail == null || detail.headRefOid().isBlank()) {
            reviewLoads.remove(key, calls);
            openReview(dir, number, detail, files, diffNotice, detailError);
            announceCut(cut);
            return;
        }
        calls.add(service.prHead(dir, number, head -> {
            if (!reviewLoads.remove(key, calls)) {
                return; // a newer load (or the tab's closing) took over
            }
            if (headMovedWhileLoading(detail, head)) {
                String moved = tr("github.review.headMoved");
                openReview(dir, number, detail.unpinned(), files, joinNotice(moved, diffNotice), detailError);
                host.setStatus(moved);
                return;
            }
            openReview(dir, number, detail, files, diffNotice, detailError);
            announceCut(cut);
        }));
    }

    private void announceCut(boolean truncated) {
        if (truncated) {
            host.setStatus(tr("status.github.diffCannotShowAll"));
        }
    }

    /**
     * Whether the pull request's head moved while its review loaded: the head asked for after the diff arrived
     * ({@code headNow}, {@code null} when it could not be read) is not the one the detail was read at. A head that
     * could not be read again counts as not moved — the review stays pinned to the head the detail names, as it
     * was before this check. Pure.
     */
    static boolean headMovedWhileLoading(PrViewParser.@Nullable PrDetail detail, @Nullable String headNow) {
        return detail != null
                && !detail.headRefOid().isBlank()
                && headNow != null
                && !headNow.isBlank()
                && !headNow.strip().equalsIgnoreCase(detail.headRefOid().strip());
    }

    /** Two notices for the review tab, either of which may be blank. Pure. */
    static String joinNotice(String first, String second) {
        String a = first == null ? "" : first.strip();
        String b = second == null ? "" : second.strip();
        return a.isEmpty() ? b : b.isEmpty() ? a : a + " " + b;
    }

    /** What the review tab says when its files came from the files API instead of {@code gh pr diff}. */
    static String fallbackNotice(PrFilesParser.Result files) {
        return fallbackNotice(Forge.GITHUB, files);
    }

    /** {@link #fallbackNotice(PrFilesParser.Result)} in {@code forge}'s words. */
    static String fallbackNotice(Forge forge, PrFilesParser.Result files) {
        String notice = forge.tr("github.review.fallback");
        if (files.withoutPatch() > 0) {
            notice += " " + forge.tr("github.review.fallbackNoPatch", files.withoutPatch());
        }
        if (files.capped()) {
            notice += " " + forge.tr("github.review.fallbackCapped", PrFilesParser.API_FILE_LIMIT);
        }
        return notice;
    }

    /**
     * Opens (or refreshes-in-place) the PR review tab. A tab already open for this PR is re-selected + updated;
     * an empty diff reports a status; anything else opens the {@link PrReviewPane} — a single-file pull
     * request too (it used to open the bare file diff, from which the description, Open on GitHub, Submit
     * review and Refresh could not be reached). {@code notice}
     * (may be blank) is shown in the tab — the files-API fallback explains itself there.
     */
    private void openReview(
            Path dir,
            int number,
            PrViewParser.@Nullable PrDetail detail,
            List<PatchParser.FilePatch> files,
            String diffNotice,
            String detailError) {
        String notice = joinNotice(diffNotice, detailError);
        ReviewKey key = new ReviewKey(dir, number);
        PrReviewPane existing = reviewPanes.get(key);
        if (existing != null && ops.selectTabOf(existing)) {
            // Refresh of an already-open tab. All or nothing: a review is pinned to the head commit of the detail
            // on screen, so a new diff shown under the old detail would let the reviewer approve the old head
            // having read the new one. A detail that could not be read again keeps the diff too, and says so.
            PrInlineReview.State drafting = inline.existing(key);
            int drafts = drafting == null ? 0 : drafting.drafts.size();
            if (keepsForDrafts(detail, existing.detail(), drafts)) {
                // The drafts' lines are the shown head's: pinned to a new head they would land elsewhere, or have
                // GitHub refuse the whole review. They are sent (or deleted) before the new head is shown.
                host.setStatus(tr("github.review.draftsOnOldHead", drafts));
                return;
            }
            if (keepsShownReview(detail, existing.detail())) {
                existing.update(
                        existing.detail(), existing.files(), joinNotice(tr("github.review.notRefreshed"), detailError));
                host.setStatus(tr("github.review.notRefreshed"));
                return;
            }
            existing.update(detail != null ? detail : existing.detail(), files, notice);
            PrInlineReview.State st = inline.state(key);
            PrViewParser.PrDetail shown = existing.detail();
            if (shown != null) {
                inline.pinned(st, shown.headRefOid(), shown.url());
            }
            inline.loadThreads(st);
            loadViewed(key, existing);
            return;
        }
        reviewPanes.remove(key); // a stale entry whose tab was closed — rebuild
        if (files.isEmpty()) {
            host.setStatus(tr("status.github.prDiffEmpty", number));
            return;
        }
        PrReviewPane pane = new PrReviewPane(
                forge,
                number,
                fp -> openFileDiff(key, fp),
                () -> {
                    PrReviewPane p = reviewPanes.get(key);
                    openAllFiles(key, p != null ? p.files() : files);
                },
                this::openUrl,
                // The tab's own links act on the repository the pull request was opened from: with this tab
                // active the Git context is the project's repository, or none at all in a No-Project window.
                () -> readyIn(dir, d -> doPrDiff(d, number)),
                () -> readyIn(dir, d -> {
                    PrReviewPane p = reviewPanes.get(key);
                    PrViewParser.PrDetail seen = p == null ? null : p.detail();
                    submitReviewForm(
                            d, number, seen == null ? "" : seen.headRefOid(), seen == null ? "" : seen.url(), key);
                }));
        pane.update(detail, files, notice);
        reviewPanes.put(key, pane);
        PrInlineReview.State st = inline.state(key);
        inline.attachTab(st, pane);
        if (detail != null) {
            inline.pinned(st, detail.headRefOid(), detail.url());
        }
        inline.loadThreads(st);
        if (forge.supportsViewedFiles()) {
            pane.setViewedActions((path, now) -> markViewed(key, pane, path, now), () -> openSinceReview(key, pane));
            loadViewed(key, pane);
        }
        ops.addReviewTab(pane);
    }

    // --- viewed files and changes since your last review (GitHub's own per-user state) --------------

    /** Reads which files you viewed and your last reviewed commit, and shows them in {@code pane}. */
    private void loadViewed(ReviewKey key, PrReviewPane pane) {
        if (!forge.supportsViewedFiles()) {
            return; // GitLab keeps no per-user viewed marks it would tell an API client
        }
        PrViewParser.PrDetail d = pane.detail();
        GhInvocation call = d == null ? null : PrViewed.read(d.url(), key.number());
        if (call == null) {
            return;
        }
        service.prThreads(key.dir(), call, r -> {
            if (r.exit() == 0) {
                pane.setViewed(PrViewed.parse(r.out()));
            } else {
                host.setStatus(PrInlineReview.withReason(tr("status.github.viewedReadFailed"), r));
            }
        });
    }

    /** Marks {@code path} viewed or not on GitHub, then reads the state again (GitHub's answer is what shows). */
    private void markViewed(ReviewKey key, PrReviewPane pane, String path, boolean viewed) {
        PrViewParser.PrDetail d = pane.detail();
        GhInvocation call = d == null
                ? null
                : PrViewed.mark(d.url(), key.number(), pane.viewed().prId(), path, viewed);
        if (call == null) {
            return;
        }
        // Shown at once; GitHub's answer is read once the last of a run of marks is answered, not after each one
        // (ten ticks on a 1,500-file pull request were ten 15-page reads queued ahead of a Submit).
        pane.setViewed(pane.viewed().withMark(path, viewed));
        marksInFlight.merge(key, 1, Integer::sum);
        service.prThreads(key.dir(), call, r -> {
            if (r.exit() != 0 || PrThreads.failed(r.out())) {
                host.setStatus(PrInlineReview.withReason(tr("status.github.viewedFailed", path), r));
            }
            if (marksInFlight.merge(key, -1, Integer::sum) <= 0) {
                marksInFlight.remove(key);
                loadViewed(key, pane);
            }
        });
    }

    /** Opens what changed between your last reviewed commit and the head, as one review tab. */
    private void openSinceReview(ReviewKey key, PrReviewPane pane) {
        PrViewParser.PrDetail d = pane.detail();
        String from = pane.viewed().lastReviewedOid();
        GhInvocation call = d == null ? null : PrViewed.compare(d.url(), key.number(), from, d.headRefOid());
        if (call == null) {
            return;
        }
        host.setStatus(tr("status.github.sinceReviewLoading"));
        service.prThreads(key.dir(), call, r -> {
            if (r.exit() != 0) {
                // A force-push can drop the reviewed commit from GitHub altogether: say so rather than show nothing.
                ghError(tr("status.github.sinceReviewFailed"), r.message());
                return;
            }
            String status = PrViewed.compareStatus(r.out());
            List<PatchParser.FilePatch> files =
                    PrFilesParser.parse(PrViewed.compareFiles(r.out())).files();
            String shortFrom = from.length() > 7 ? from.substring(0, 7) : from;
            diff.openFilePatchReview(
                    tr("github.review.sinceReviewTab", key.number(), files.size()),
                    tr("github.review.sinceReviewLeft", shortFrom),
                    tr("diff.side.prHead"),
                    files,
                    shown -> host.setStatus(
                            shown == 0
                                    ? tr("status.github.sinceReviewNone")
                                    : "diverged".equals(status)
                                            ? tr("status.github.sinceReviewRewritten", shown)
                                            : tr("status.github.sinceReviewOpened", shown)));
        });
    }

    /**
     * Whether a refresh keeps the shown review because {@code drafts} line comments were written on its head and the
     * fresh detail has another one. Pure.
     */
    static boolean keepsForDrafts(
            PrViewParser.@Nullable PrDetail fresh, PrViewParser.@Nullable PrDetail shown, int drafts) {
        return drafts > 0
                && fresh != null
                && shown != null
                && !shown.headRefOid().isBlank()
                && !fresh.headRefOid().equals(shown.headRefOid());
    }

    /**
     * Whether a refresh of an open review tab keeps what it shows, diff included: its details ({@code fresh}) could
     * not be read again while the ones on screen ({@code shown}) carry the head commit a review would be pinned to.
     * Pure.
     */
    static boolean keepsShownReview(PrViewParser.@Nullable PrDetail fresh, PrViewParser.@Nullable PrDetail shown) {
        return fresh == null && shown != null && !shown.headRefOid().isBlank();
    }

    /** Drops a closed review tab from the map (called by {@code MainController} on tab disposal). */
    void onReviewPaneClosed(PrReviewPane pane) {
        reviewPanes.entrySet().removeIf(e -> {
            if (e.getValue() != pane) {
                return false;
            }
            inline.closed(e.getKey()); // its drafts were asked about before the tab closed
            List<ProcessRunner.Cancellation> loading = reviewLoads.remove(e.getKey());
            if (loading != null) {
                loading.forEach(ProcessRunner.Cancellation::cancel);
            }
            return true;
        });
    }

    // --- tool-window feeds (slice 2) -------------------------------------------------------------

    /**
     * Fetches pull requests for the tool window — the state, "mine" and row limit {@code query} asks for.
     * Exactly one of the two callbacks always runs: {@code onError} gets the reason when {@code gh} isn't
     * usable or the call failed (with gh's own message), so the window neither keeps its spinner nor passes
     * a failure off as "no open pull requests". The page says whether {@code gh} had more rows than shown.
     */
    void fetchPrs(
            GitHubListQuery query,
            Consumer<GitHubListQuery.Page<PrListParser.PullRequest>> onResult,
            Consumer<String> onError) {
        String refused = readyIn(null, dir -> {
            panelDir = dir;
            service.listPrs(dir, query, res -> {
                if (!res.ok()) {
                    listFailed(tr("status.github.prListFailed"), res.error(), onError);
                } else {
                    onResult.accept(query.page(res.prs()));
                }
            });
        });
        if (refused != null) {
            onError.accept(refused);
        }
    }

    /** Fetches issues for the tool window; see {@link #fetchPrs}. */
    void fetchIssues(
            GitHubListQuery query,
            Consumer<GitHubListQuery.Page<IssueListParser.Issue>> onResult,
            Consumer<String> onError) {
        String refused = readyIn(null, dir -> {
            panelDir = dir;
            service.listIssues(dir, query, res -> {
                if (!res.ok()) {
                    listFailed(tr("status.github.issueListFailed"), res.error(), onError);
                } else {
                    onResult.accept(query.page(res.issues()));
                }
            });
        });
        if (refused != null) {
            onError.accept(refused);
        }
    }

    /** Fetches recent workflow runs for the tool window; see {@link #fetchPrs}. */
    void fetchRuns(
            GitHubListQuery query,
            Consumer<GitHubListQuery.Page<RunListParser.WorkflowRun>> onResult,
            Consumer<String> onError) {
        String refused = readyIn(null, dir -> {
            panelDir = dir;
            service.listRuns(dir, query, res -> {
                if (!res.ok()) {
                    // A repo with Actions disabled / no permission errors here — report, don't modal.
                    listFailed(tr("status.github.runListFailed"), res.error(), onError);
                } else {
                    onResult.accept(query.page(res.runs()));
                }
            });
        });
        if (refused != null) {
            onError.accept(refused);
        }
    }

    // --- notifications (GitHub's; GitLab's To-Dos) -----------------------------------------------

    /** What a notification message names as the way to give gh's token the scope notifications need. */
    static final String SCOPE_COMMAND = "gh auth refresh -s notifications";

    /** The command this forge's scope message names: {@link #SCOPE_COMMAND} for gh, a new sign-in for glab. */
    String scopeCommand() {
        return forge.cli().notificationScopeCommand();
    }

    /** Whether this forge's notifications can be shown here: GitHub's notifications, GitLab's To-Dos. */
    boolean supportsNotifications() {
        return service.supportsNotifications();
    }

    /**
     * Fetches the repository's notifications for the tool window: the unread ones, or all of them when {@code query}'s
     * state is {@link GitHubListQuery.State#ALL}, at least its limit of them. As {@link #fetchPrs}, exactly one of the
     * callbacks runs; a token without the scope to read notifications gets a message that says which scope and how
     * to add it, not gh's bare "HTTP 403".
     */
    void fetchNotifications(
            GitHubListQuery query,
            Consumer<GitHubListQuery.Page<NotificationListParser.Notification>> onResult,
            Consumer<String> onError) {
        if (!service.supportsNotifications()) {
            onError.accept(tr("status.notifications.unsupported"));
            return;
        }
        String refused = readyIn(null, dir -> {
            panelDir = dir;
            service.listNotifications(dir, query.state() == GitHubListQuery.State.ALL, query.limit(), res -> {
                if (res.ok()) {
                    onResult.accept(new GitHubListQuery.Page<>(res.notifications(), res.more()));
                } else if (forge.cli().notificationScopeMissing(res.error())) {
                    String message = tr("notifications.scopeNeeded", scopeCommand());
                    host.setStatus(message);
                    onError.accept(message);
                } else {
                    listFailed(tr("status.notifications.listFailed"), res.error(), onError);
                }
            });
        });
        if (refused != null) {
            onError.accept(refused);
        }
    }

    /**
     * Marks notification thread {@code threadId} read on GitHub, then runs {@code onRead} (the window shows the row
     * read). {@code say} reports it on the status line: the Mark as Read command does; opening a notification, which
     * marks it read too, leaves the status line to what it opened. A refusal is said either way.
     */
    void markNotificationRead(String threadId, boolean say, Runnable onRead) {
        if (!service.supportsNotifications()) {
            host.setStatus(tr("status.notifications.unsupported"));
            return;
        }
        readyIn(
                panelDir,
                dir -> service.markNotificationRead(dir, threadId, r -> {
                    if (r.ok()) {
                        onRead.run();
                        if (say) {
                            host.setStatus(tr("status.notifications.markedRead"));
                        }
                    } else {
                        host.setStatus(
                                forge.cli().notificationScopeMissing(r.message())
                                        ? tr("notifications.scopeNeeded", scopeCommand())
                                        : failureLine(tr("status.notifications.markReadFailed"), r.message()));
                    }
                }));
    }

    /**
     * Marks every notification of the repository read, up to now ({@code github.markAllNotificationsRead}), then
     * fetches the tool window's list again.
     */
    void markAllNotificationsRead() {
        if (!service.supportsNotifications()) {
            host.setStatus(tr("status.notifications.unsupported"));
            return;
        }
        readyIn(panelDir, dir -> {
            host.setStatus(tr("status.notifications.markingAll"));
            String now = java.time.Instant.now()
                    .truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
                    .toString();
            service.markAllNotificationsRead(dir, now, r -> {
                if (r.ok()) {
                    host.setStatus(tr("status.notifications.allRead"));
                    ops.reloadGitHubPanel();
                } else if (forge.cli().notificationScopeMissing(r.message())) {
                    ghError(tr("status.notifications.markAllFailed"), tr("notifications.scopeNeeded", scopeCommand()));
                } else {
                    ghError(tr("status.notifications.markAllFailed"), r.message());
                }
            });
        });
    }

    /** Most working directories whose repository is remembered; the least recently shown goes first. */
    static final int MAX_REPO_INFOS = 32;

    /** The repository {@code gh} resolved, per working directory — one {@code gh repo view} each. */
    private final Map<Path, RepoViewParser.RepoInfo> repoInfos = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Path, RepoViewParser.RepoInfo> eldest) {
            return size() > MAX_REPO_INFOS;
        }
    };

    /** Where the tool window's context row is told what to show (see {@link #panelContext}). */
    private @Nullable Consumer<GitHubPanel.Context> contextSink;

    /** The branch last seen checked out in {@link #panelBranchDir} — kept while another repository is active. */
    private String panelBranch = "";

    private @Nullable Path panelBranchDir;

    /**
     * Tells {@code sink} what the tool window's rows belong to: the repository {@code gh} resolved (its
     * {@code owner/name} and URL), the branch checked out there, and the account {@code gh} is signed in
     * with on that host — each {@code ""} while unknown. With a fork's {@code origin} and an {@code upstream}
     * remote {@code gh} lists — and reruns and cancels in — the upstream repository, so the window names it
     * rather than leave it implied. The sink is kept: a branch switch tells it again.
     */
    void panelContext(Consumer<GitHubPanel.Context> sink) {
        contextSink = sink;
        Path dir = panelDir;
        pushPanelContext();
        if (dir == null || repoInfos.containsKey(dir) || !isEnabled() || !ready()) {
            return;
        }
        service.repoInfo(dir, info -> {
            if (info != null) {
                repoInfos.put(dir, info);
                if (dir.equals(panelDir)) {
                    pushPanelContext();
                }
            }
        });
    }

    private void pushPanelContext() {
        if (contextSink == null) {
            return;
        }
        Path dir = panelDir;
        RepoViewParser.RepoInfo repo = dir == null ? null : repoInfos.get(dir);
        if (dir != null && dir.equals(seenRoot)) {
            panelBranchDir = dir;
            panelBranch = seenBranch;
        }
        String branch = dir != null && dir.equals(panelBranchDir) ? panelBranch : "";
        GitHubService.Availability a = service.availability();
        String url = repo == null ? "" : repo.url();
        String host = GitHubRemote.hostOf(url);
        String account = a == null || !a.ready() ? "" : a.account(host);
        contextSink.accept(new GitHubPanel.Context(repo == null ? "" : repo.nameWithOwner(), url, branch, account));
    }

    private void listFailed(String summary, String detail, Consumer<String> onError) {
        String message = failureLine(summary, detail);
        host.setStatus(message);
        onError.accept(message);
    }

    /** {@code summary}, followed by the first non-blank line of {@code gh}'s own error text when there is one. */
    static String failureLine(String summary, String detail) {
        String first = detail == null
                ? ""
                : detail.lines()
                        .map(String::strip)
                        .filter(l -> !l.isEmpty())
                        .findFirst()
                        .orElse("");
        return first.isEmpty() ? summary : summary + ": " + first;
    }

    // --- CI failure log → the shared Output console -----------------------------------------

    /** Bumped per log request so a superseded (or Stopped) fetch is dropped instead of painting the console. */
    private long ciLogGen;

    /** The log fetch in flight: Stop, or asking for another log, kills its {@code gh} rather than abandon it. */
    private ProcessRunner.@Nullable Cancellation ciLogCall;

    private void cancelCiLogFetch() {
        ciLogGen++;
        if (ciLogCall != null) {
            ciLogCall.cancel();
            ciLogCall = null;
        }
    }

    /**
     * Dumps a failed run's log ({@code gh run view <id> --log-failed}) into the shared Output console's
     * CI tab, where {@code RunPanel.installLinkClicks} + {@code MainController.openRunLink} make its stack
     * frames clickable — the runner's paths resolve to local files via the pure {@code run/RunnerPaths}.
     */
    void viewRunLog(long runId, String workflowName) {
        viewRunLog(panelDir, runId, workflowName);
    }

    private void viewRunLog(@Nullable Path listedIn, long runId, String workflowName) {
        readyIn(
                listedIn,
                dir -> showLog(
                        tr("github.ci.header", workflowName, forge.cli().displayId(runId)),
                        done -> service.runFailedLog(dir, runId, done)));
    }

    /**
     * Shows a log {@code fetch} brings in the CI tab of the Output console under {@code header}: a run's failure log, or
     * one job's whole log. A log still downloading is superseded (its gh stopped); the console's Stop stops this one.
     */
    private void showLog(
            String header,
            java.util.function.Function<Consumer<GitHubService.RunLogResult>, ProcessRunner.Cancellation> fetch) {
        {
            cancelCiLogFetch(); // a log still downloading is superseded: stop its gh
            long gen = ciLogGen;
            // Stop kills gh (a large log takes a while to download) and drops the pending delivery.
            ops.ciLogStarted(header, this::cancelCiLogFetch);
            ciLogCall = fetch.apply(res -> {
                if (gen != ciLogGen) {
                    return; // superseded by another request, or stopped
                }
                if (!res.ok()) {
                    ops.ciLogFailed(res.error());
                    ghError(tr("status.github.runLogFailed"), res.error());
                    return;
                }
                if (res.truncated()) {
                    ops.ciLogAppend(tr("github.ci.truncated"));
                }
                for (String line : res.lines()) {
                    ops.ciLogAppend(line);
                }
                ops.ciLogFinished();
            });
        }
    }

    /**
     * Show Jobs…: run {@code runId}'s jobs in a picker, each with its state and how long it ran; the one picked has its
     * whole log shown in the CI tab, as a failed run's failure log is.
     */
    void showRunJobs(long runId, String workflowName) {
        if (!service.supportsRunJobs()) {
            host.setStatus(tr("status.runJobs.unsupported"));
            return;
        }
        long pick = ++pickGen;
        readyIn(
                panelDir,
                dir -> service.runJobs(dir, runId, res -> {
                    if (pick != pickGen) {
                        return; // a newer picker was asked for
                    }
                    if (!res.ok()) {
                        ghError(tr("status.runJobs.jobsFailed"), res.error());
                        return;
                    }
                    if (res.jobs().isEmpty()) {
                        host.setStatus(tr("status.runJobs.noJobs"));
                        return;
                    }
                    List<RunJobsParser.Job> jobs = res.jobs();
                    QuickOpen<RunJobsParser.Job> picker = new QuickOpen<>(
                            tr("runJobs.picker.jobTitle", workflowName),
                            tr("runJobs.picker.jobPrompt"),
                            () -> jobs,
                            j -> j.state().glyph() + "  " + j.name(),
                            this::jobDetail,
                            RunJobsParser.Job::name,
                            j -> {
                                String notYet = jobLogNotReady(jobs, j, service.jobLogOnlyOnceRunEnds());
                                if (notYet != null) {
                                    host.setStatus(tr(notYet, j.name()));
                                    return;
                                }
                                showLog(
                                        tr("runJobs.ci.jobHeader", workflowName, j.name()),
                                        done -> service.jobLog(dir, j.id(), done));
                            });
                    picker.setOverlayHost(host.overlayHost());
                    picker.show(host.window());
                }));
    }

    /** Whether this forge's runs can be drilled into (jobs, artifacts): GitHub's runs, GitLab's pipelines. */
    boolean supportsRunJobs() {
        return service.supportsRunJobs();
    }

    /**
     * Why {@code job}'s log cannot be shown yet (a message key taking the job's name), or null when it can. Where the
     * forge gives a log only once the whole run has completed ({@code onlyOnceRunEnds}: GitHub, whose
     * {@code gh run view --job --log} refuses before that), a job still running, or a job of a run with another still
     * going, is said so instead of fetching gh's refusal. Pure.
     */
    static @Nullable String jobLogNotReady(
            List<RunJobsParser.Job> jobs, RunJobsParser.Job job, boolean onlyOnceRunEnds) {
        if (!onlyOnceRunEnds) {
            return null;
        }
        if (!"completed".equalsIgnoreCase(job.status())) {
            return "status.runJobs.jobStillRunning";
        }
        for (RunJobsParser.Job other : jobs) {
            if (!"completed".equalsIgnoreCase(other.status())) {
                return "status.runJobs.runStillRunning";
            }
        }
        return null;
    }

    /** A job's second line in the picker: how long it ran, or that it has not run yet. */
    String jobDetail(RunJobsParser.Job job) {
        java.time.Duration d = job.duration();
        if (d != null) {
            return RunJobsParser.shortDuration(d);
        }
        return job.startedAt().isBlank() ? tr("runJobs.job.notStarted") : tr("runJobs.job.running");
    }

    /**
     * Download Artifacts…: run {@code runId}'s artifacts in a picker, each with its size; the one picked is downloaded
     * ({@code gh run download}; a GitLab job's archive, unpacked by Editora) into a folder of its own name, in a folder
     * chosen. An expired artifact (its files gone from the forge) is listed, and says so, but is not downloaded.
     */
    void downloadRunArtifacts(long runId, String workflowName) {
        if (!service.supportsRunJobs()) {
            host.setStatus(tr("status.runJobs.unsupported"));
            return;
        }
        long pick = ++pickGen;
        readyIn(
                panelDir,
                dir -> service.runArtifacts(dir, runId, res -> {
                    if (pick != pickGen) {
                        return;
                    }
                    if (!res.ok()) {
                        ghError(tr("status.runJobs.artifactsFailed"), res.error());
                        return;
                    }
                    if (res.artifacts().isEmpty()) {
                        host.setStatus(tr("status.runJobs.noArtifacts"));
                        return;
                    }
                    List<RunJobsParser.Artifact> artifacts = res.artifacts();
                    QuickOpen<RunJobsParser.Artifact> picker = new QuickOpen<>(
                            tr("runJobs.picker.artifactTitle", workflowName),
                            tr("runJobs.picker.artifactPrompt"),
                            () -> artifacts,
                            RunJobsParser.Artifact::name,
                            a -> a.expired() ? tr("runJobs.artifact.expired") : StatusBar.formatSize(a.sizeBytes()),
                            RunJobsParser.Artifact::name,
                            a -> downloadArtifact(dir, runId, a));
                    picker.setOverlayHost(host.overlayHost());
                    picker.show(host.window());
                }));
    }

    private void downloadArtifact(Path dir, long runId, RunJobsParser.Artifact artifact) {
        if (artifact.expired()) {
            host.setStatus(tr("status.runJobs.artifactExpired", artifact.name()));
            return;
        }
        if (service.artifactSavedWhereClientRuns() && isRemote.test(dir)) {
            // gh would write the files on the remote host, at a path chosen on this machine (GIT-6)
            host.setStatus(tr("status.runJobs.artifactRemote", artifact.name()));
            return;
        }
        javafx.stage.DirectoryChooser chooser = new javafx.stage.DirectoryChooser();
        chooser.setTitle(tr("runJobs.artifact.chooseFolder", artifact.name()));
        ChooserStart.set(chooser, dir);
        var ask = chooseArtifactFolder;
        java.io.File chosen = ChooserStart.show(chooser, ask != null ? ask : c -> c.showDialog(host.window()));
        if (chosen == null) {
            return;
        }
        Path into = chosen.toPath().resolve(artifactFolder(artifact.name()));
        host.setStatus(tr("status.runJobs.artifactDownloading", artifact.name()));
        service.downloadArtifact(dir, runId, artifact, into, r -> {
            if (r.ok()) {
                host.setStatus(tr("status.runJobs.artifactDownloaded", artifact.name(), into.toString()));
            } else {
                ghError(tr("status.runJobs.artifactDownloadFailed", artifact.name()), r.message());
            }
        });
    }

    /**
     * Where Download Artifacts… asks for the folder: the native dialog when null. TEST SEAM: a test answers without
     * the dialog.
     */
    java.util.function.@Nullable Function<javafx.stage.DirectoryChooser, java.io.@Nullable File> chooseArtifactFolder;

    /** Whether a folder is on a remote host (SSH, WSL, a container). TEST SEAM: a test makes a local one remote. */
    java.util.function.Predicate<Path> isRemote = Vfs::isRemote;

    /** The folder an artifact is unpacked into: its name, with what no file system takes in a name replaced. Pure. */
    static String artifactFolder(String name) {
        String safe = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").strip();
        return safe.isEmpty() || safe.equals(".") || safe.equals("..") ? "artifact" : safe;
    }

    /** Palette flow: pick a run (failed ones only, or all when none failed) and show its failure log. */
    void viewRunLogPicked() {
        long pick = ++pickGen;
        GitHubListQuery query = GitHubListQuery.open(GitHubListQuery.PICKER_LIMIT);
        ready(dir -> service.listRunsOnce(dir, query, res -> {
            if (pick != pickGen) {
                return; // a newer picker was asked for
            }
            if (!res.ok()) {
                ghError(tr("status.github.runListFailed"), res.error());
                return;
            }
            if (res.runs().isEmpty()) {
                host.setStatus(tr("status.github.noRuns"));
                return;
            }
            GitHubListQuery.Page<RunListParser.WorkflowRun> page = query.page(res.runs());
            if (page.more()) {
                host.setStatus(tr("status.github.pickerTruncated", query.limit()));
            }
            List<RunListParser.WorkflowRun> failed =
                    page.items().stream().filter(r -> r.state().failed()).toList();
            List<RunListParser.WorkflowRun> choices = failed.isEmpty() ? page.items() : failed;
            QuickOpen<RunListParser.WorkflowRun> picker = new QuickOpen<>(
                    tr("github.picker.runTitle"),
                    tr("github.picker.runPrompt"),
                    () -> choices,
                    r -> r.state().glyph() + "  " + r.workflowName() + "  " + r.displayTitle(),
                    r -> r.headBranch() + " · " + r.event(),
                    r -> r.workflowName() + " " + r.displayTitle() + " " + r.headBranch(),
                    r -> viewRunLog(dir, r.databaseId(), r.workflowName()));
            picker.setOverlayHost(host.overlayHost());
            picker.show(host.window());
        }));
    }

    /** Re-runs a workflow run (optionally only its failed jobs), then refreshes the panel. */
    void rerunRun(long runId, boolean failedOnly) {
        readyIn(panelDir, dir -> {
            host.setStatus(tr("status.github.rerunning", runId));
            service.runRerun(dir, runId, failedOnly, r -> {
                if (r.ok()) {
                    host.setStatus(tr("status.github.rerunStarted", runId));
                    ops.reloadGitHubPanel();
                } else {
                    ghError(tr("status.github.rerunFailed"), r.message());
                }
            });
        });
    }

    /**
     * Cancels an in-flight workflow run, then refreshes the panel — after asking: a cancelled run cannot be
     * resumed, only started again from the beginning (CONF-01, Pauta 6.2.0).
     */
    void cancelRun(long runId) {
        readyIn(panelDir, dir -> {
            if (!Confirm.ask(host.window(), cancelRunQuestion(forge, runId))) {
                return;
            }
            host.setStatus(tr("status.github.cancelling", runId));
            service.runCancel(dir, runId, r -> {
                if (r.ok()) {
                    host.setStatus(tr("status.github.runCancelled", runId));
                    ops.reloadGitHubPanel();
                } else {
                    ghError(tr("status.github.cancelFailed"), r.message());
                }
            });
        });
    }

    /** What is asked before a workflow run is cancelled. Pure but for the language. */
    static Confirm.Question cancelRunQuestion(long runId) {
        return cancelRunQuestion(Forge.GITHUB, runId);
    }

    /** {@link #cancelRunQuestion(long)} in {@code forge}'s words. */
    static Confirm.Question cancelRunQuestion(Forge forge, long runId) {
        return new Confirm.Question(
                forge.tr("dialog.github.title"),
                null,
                forge.tr("dialog.github.cancelRun", runId),
                forge.tr("dialog.github.cancelRunAction"));
    }

    /** Opens a GitHub URL in the browser (a panel row's "Open on GitHub"). */
    void openUrl(String url) {
        if (url == null || url.isBlank()) {
            host.setStatus(tr("status.github.noUrl"));
            return;
        }
        host.openExternalUrl(url);
    }

    /** Copies a GitHub URL to the clipboard (a panel row's "Copy URL"). */
    void copyUrl(String url) {
        if (url == null || url.isBlank()) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(url);
        Clipboard.getSystemClipboard().setContent(content);
        host.setStatus(tr("status.github.copiedUrl"));
    }

    // --- CI checks status-bar roll-up (slice 3) --------------------------------------------------

    /** The repository + branch a roll-up was last asked for — each is fetched once, then only polled. */
    private record ChecksKey(Path root, String branch) {}

    /** The key of the fetch in flight, or of the last one made. */
    private @Nullable ChecksKey checksAsked;

    private boolean checksInFlight;
    /**
     * The last answer per repository + branch ({@link GitHubService.BranchChecks#NONE} for a branch without a
     * pull request), so coming back to a repository's tab shows its roll-up again without another {@code gh}
     * call. A branch switch inside a repository drops that repository's entries: that is fetched anew.
     */
    private final Map<ChecksKey, GitHubService.BranchChecks> checksCache = new HashMap<>();
    /** The roll-up on screen and the directory {@code gh} answered in ({@code null}: none shown). */
    private GitHubService.@Nullable BranchChecks shownChecks;

    private @Nullable Path shownChecksDir;
    /** Polls made since the last manual / automatic fetch (drives the back-off and the cap). */
    private int pollAttempt;

    private javafx.animation.@Nullable PauseTransition pollTimer;
    /** A poll came due while the window was not focused; it runs when the focus returns. */
    private boolean pollDeferred;

    /** The directory of a failed lookup's retry that came due while the window was unfocused ({@code null}: none). */
    private @Nullable Path deferredRetryDir;

    private boolean focusWatched;
    /** Test seam: the wait before a poll, in milliseconds, instead of {@link ChecksPoll#delaySeconds}. */
    long pollDelayMillisForTest = -1;
    /** Test seam: whether the window counts as focused, instead of asking the window (a headless stage never is). */
    java.util.function.@Nullable BooleanSupplier windowFocusedForTest;

    private boolean windowFocused() {
        if (windowFocusedForTest != null) {
            return windowFocusedForTest.getAsBoolean();
        }
        Window w = host.window();
        return w == null || w.isFocused();
    }

    /** The pull request the status-bar roll-up describes; 0 when none is shown (read by the status bar). */
    int checksPrNumber() {
        return shownChecks == null || shownChecks.pr() == null
                ? 0
                : shownChecks.pr().number();
    }

    private boolean checksAskedFor(Path root, String branch) {
        return new ChecksKey(root, branch).equals(checksAsked);
    }

    /**
     * Shows the roll-up of the repository + branch on screen whenever the always-on surfaces are available
     * for it — at startup, on opening a repository, on switching to a branch — so it no longer waits for a
     * manual {@code github.refresh}. Called from {@link #applyGating}, which runs on every tab switch: the
     * cache makes that one {@code gh} call per (repository, branch), and a pending roll-up whose polling was
     * stopped by leaving its tab is picked up again.
     */
    private void autoFetchChecks(boolean available) {
        if (!available || seenRoot == null || seenBranch.isEmpty() || GitService.isDetached(seenBranch)) {
            return;
        }
        ChecksKey key = new ChecksKey(seenRoot, seenBranch);
        GitHubService.BranchChecks cached = checksCache.get(key);
        if (cached == null) {
            if (!key.equals(checksAsked)) {
                refreshChecks(seenRoot);
            }
            return;
        }
        ChecksParser.Overall overall = showChecksResult(seenRoot, cached);
        boolean underWay = key.equals(checksAsked)
                && (checksInFlight
                        || pollDeferred
                        || (pollTimer != null && pollTimer.getStatus() == Animation.Status.RUNNING));
        if (!underWay && ChecksPoll.after(overall, pollAttempt) == ChecksPoll.Next.WAIT) {
            fetchChecks(seenRoot);
        }
    }

    /**
     * Drops the roll-up on screen when its repository or branch is left (the caller clears the status bar).
     * {@code switchedIn} is the repository whose branch changed, or {@code null} for a change of repository.
     */
    private void forgetChecks(@Nullable Path switchedIn) {
        stopPolling();
        checksInFlight = false;
        shownChecks = null;
        shownChecksDir = null;
        checksAsked = null;
        checksFailure = "";
        checksFailures = 0;
        if (switchedIn != null) {
            checksCache.keySet().removeIf(k -> k.root().equals(switchedIn));
        }
    }

    private void stopPolling() {
        if (pollTimer != null) {
            pollTimer.stop();
        }
        pollDeferred = false;
        deferredRetryDir = null;
    }

    /** Fetches the current branch's PR checks and pushes the roll-up to the status bar (null hides it). */
    private void refreshChecks(@Nullable Path dir) {
        if (dir != null && elsewhere(dir)) {
            return; // nothing on screen belongs to it; github.showChecks asks checksElsewhere itself
        }
        pollAttempt = 0;
        checksFailures = 0;
        fetchChecks(dir);
    }

    private void fetchChecks(@Nullable Path dir) {
        if (dir != null && elsewhere(dir)) {
            return; // only the active repository's roll-up is fetched, cached and polled
        }
        long gen = ++checksGen;
        stopPolling();
        checksInFlight = false;
        if (dir == null) {
            shownChecks = null;
            ops.setStatusBarChecks(null);
            return;
        }
        GitHubService.Availability gh = service.availability();
        if (gh != null && !gh.supportsChecks()) {
            // `gh pr checks --json` arrived in gh 2.50: an older gh is neither asked nor polled, and the
            // command that wanted the checks is told which gh it needs instead of "no checks".
            shownChecks = null;
            ops.setStatusBarChecks(null);
            if (checksAnnounce) {
                checksAnnounce = false;
                host.setStatus(
                        tr("status.github.checksCannotUseGh", GhVersion.number(gh.version()), GhVersion.MINIMUM));
            }
            return;
        }
        checksWanted = true;
        // Another repository's lookup went to checksElsewhere: this one is the active repository's.
        ChecksKey key = new ChecksKey(dir, seenBranch);
        checksAsked = key;
        checksInFlight = true;
        service.branchChecks(dir, res -> {
            if (gen != checksGen) {
                return; // superseded, or the repository / branch changed while gh ran
            }
            checksInFlight = false;
            if (res.failed()) {
                checksFailed(dir, res.error());
                return;
            }
            checksFailure = "";
            checksFailures = 0;
            GitHubService.BranchChecks kept = res.ok() && !res.runs().isEmpty() ? res : GitHubService.BranchChecks.NONE;
            checksCache.put(key, kept);
            schedulePoll(dir, showChecksResult(dir, kept));
            if (checksAnnounce) {
                checksAnnounce = false;
                if (shownChecks == null) {
                    host.setStatus(tr("github.checks.none"));
                } else {
                    host.setStatus("");
                    showChecks();
                }
            }
        });
    }

    /**
     * Whether {@code dir} is another repository than the active one, whose roll-up is on screen: the branch an
     * answer there belongs to is not known, so it is neither cached, shown, nor polled.
     */
    private boolean elsewhere(@Nullable Path dir) {
        return dir != null && seenRoot != null && !dir.equals(seenRoot);
    }

    /**
     * The checks of another repository than the active one (a tool-window row's checkout there, or the context of
     * a command): asked for only by a command that waits to be told ({@code github.showChecks}), which is then
     * told what came back — the active repository's roll-up, its poll, its generation and its pending
     * announcement ({@link #checksAnnounce}) are left alone.
     */
    private void checksElsewhere(Path dir) {
        GitHubService.Availability gh = service.availability();
        if (gh != null && !gh.supportsChecks()) {
            host.setStatus(tr("status.github.checksCannotUseGh", GhVersion.number(gh.version()), GhVersion.MINIMUM));
            return;
        }
        service.branchChecks(dir, res -> host.setStatus(checksElsewhereLine(forge, res)));
    }

    /** What a lookup of another repository's checks says in the status line. Pure but for the catalogs. */
    static String checksElsewhereLine(GitHubService.BranchChecks res) {
        return checksElsewhereLine(Forge.GITHUB, res);
    }

    /** {@link #checksElsewhereLine(GitHubService.BranchChecks)} in {@code forge}'s words. */
    static String checksElsewhereLine(Forge forge, GitHubService.BranchChecks res) {
        if (res.failed()) {
            return failureLine(forge.tr("status.github.checksFailed"), res.error());
        }
        if (!res.ok() || res.runs().isEmpty()) {
            return forge.tr("github.checks.none");
        }
        ChecksParser.ChecksSummary sum = ChecksParser.ChecksSummary.of(res.runs());
        int number = res.pr() == null ? 0 : res.pr().number();
        return forge.tr(
                "status.github.checksElsewhere",
                number,
                forge.tr("github.checks.summary", sum.pass(), sum.fail(), sum.pending(), sum.skipped()));
    }

    /** Why the last checks lookup failed ({@code ""} when it did not); the open card says it. */
    private String checksFailure = "";

    /** Failed lookups in a row since the last answer: each waits longer before it is tried again. */
    private int checksFailures;

    /** Most automatic retries of a failed checks lookup before only a manual refresh asks again. */
    static final int MAX_CHECKS_RETRIES = 3;

    /**
     * A checks lookup failed (offline, rate limit, a refused token, single sign-on). That is not "no pull
     * request": nothing is cached, the roll-up on screen (if any) is left as it was, the open card and a
     * command that asked say why, and it is tried again after a while — a few times, then on request only.
     */
    private void checksFailed(Path dir, String error) {
        checksFailure = failureLine(tr("status.github.checksFailed"), error);
        // checksAsked stays: a tab switch must not ask gh again while it is failing — the retry below does.
        if (checksCard != null) {
            checksCard.showFailure(checksFailure);
        }
        if (checksAnnounce) {
            checksAnnounce = false;
            host.setStatus(checksFailure);
        }
        if (checksFailures++ < MAX_CHECKS_RETRIES) {
            long millis = pollDelayMillisForTest >= 0
                    ? pollDelayMillisForTest
                    : ChecksPoll.delaySeconds(checksFailures + 1) * 1000L;
            long gen = checksGen;
            pollTimer = new PauseTransition(javafx.util.Duration.millis((double) Math.max(1, millis)));
            watchFocus();
            pollTimer.setOnFinished(e -> {
                if (gen != checksGen || !isEnabled()) {
                    return;
                }
                if (windowFocused()) {
                    fetchChecks(dir);
                } else {
                    // Like a poll: nobody is looking, so the retry waits for the focus — it is not dropped.
                    pollDeferred = true;
                    deferredRetryDir = dir;
                }
            });
            pollTimer.play();
        }
    }

    /** Puts {@code res} (or nothing, for a branch without a pull request / checks) in the status bar. */
    private ChecksParser.Overall showChecksResult(Path dir, GitHubService.BranchChecks res) {
        ChecksParser.ChecksSummary summary = res.ok() ? ChecksParser.ChecksSummary.of(res.runs()) : null;
        shownChecks = summary == null ? null : res;
        shownChecksDir = summary == null ? null : dir;
        ops.setStatusBarChecks(summary);
        if (checksCard != null) {
            checksCard.update(shownChecks);
        }
        return summary == null ? ChecksParser.Overall.NONE : summary.overall();
    }

    /**
     * A roll-up with a check still pending is asked for again — after 15 s, 30 s, 1 min, 2 min, then every
     * 5 min, {@link ChecksPoll#MAX_ATTEMPTS} times at most — so "○ Checks" turns into ✓ or ✗ on its own. A
     * poll that comes due while the window is not focused waits for the focus to return: nobody is looking,
     * and an editor left open overnight must not keep calling GitHub.
     */
    private void schedulePoll(Path dir, ChecksParser.Overall overall) {
        if (ChecksPoll.after(overall, pollAttempt) == ChecksPoll.Next.STOP) {
            return;
        }
        long millis =
                pollDelayMillisForTest >= 0 ? pollDelayMillisForTest : ChecksPoll.delaySeconds(pollAttempt) * 1000;
        long gen = checksGen;
        watchFocus();
        pollTimer = new PauseTransition(javafx.util.Duration.millis((double) Math.max(1, millis)));
        pollTimer.setOnFinished(e -> {
            if (gen != checksGen || !isEnabled()) {
                return;
            }
            if (windowFocused()) {
                pollAttempt++;
                fetchChecks(dir);
            } else {
                pollDeferred = true;
            }
        });
        pollTimer.play();
    }

    private void watchFocus() {
        Window w = host.window();
        if (focusWatched || w == null) {
            return;
        }
        focusWatched = true;
        w.focusedProperty().addListener((o, was, focused) -> {
            if (focused) {
                resumeDeferredPoll();
            }
        });
    }

    /**
     * Runs the poll — or the retry of a failed lookup — that came due while the window was unfocused (also the
     * test's "focus returned").
     */
    void resumeDeferredPoll() {
        Path retry = deferredRetryDir;
        if (pollDeferred && retry != null && isEnabled()) {
            pollDeferred = false;
            deferredRetryDir = null;
            fetchChecks(retry); // a failed lookup's retry: not a poll, so the poll count stays
            return;
        }
        if (pollDeferred && shownChecksDir != null && isEnabled()) {
            pollDeferred = false;
            pollAttempt++;
            fetchChecks(shownChecksDir);
        }
    }

    /** The open checks list ({@code null} when closed), kept so a poll updates it in place. */
    private @Nullable ChecksListCard checksCard;

    /**
     * {@code github.showChecks} was run with no roll-up on screen: report the answer of the fetch it started. The
     * active repository's only; a lookup in another repository announces its own answer and never reads this.
     */
    private boolean checksAnnounce;

    /**
     * Lists the checks behind the status-bar roll-up — name, state, a link to each on GitHub, and the failure
     * log for a failed Actions job — in a card above the segment (the {@code github.showChecks} command, and
     * the segment's click). With no roll-up on screen it asks for one instead.
     */
    void showChecks() {
        ifEnabled(() -> {
            if (shownChecks == null) {
                readyIn(null, dir -> {
                    host.setStatus(tr("status.github.checksLoading"));
                    if (elsewhere(dir)) {
                        checksElsewhere(dir); // says what came back itself: the active repository's flag stays
                        return;
                    }
                    checksAnnounce = true; // say what came back: the list, or that there is none
                    refreshChecks(dir);
                });
                return;
            }
            OverlayHost overlay = host.overlayHost();
            if (overlay == null) {
                return;
            }
            Path dir = shownChecksDir;
            ChecksListCard card = new ChecksListCard(forge, new ChecksListCard.Actions() {
                @Override
                public void open(String url) {
                    openUrl(url);
                }

                @Override
                public void viewFailedLog(long runId, String name) {
                    overlay.hide();
                    viewRunLog(dir, runId, name);
                }

                @Override
                public void refresh() {
                    readyIn(dir, GitHubCoordinator.this::refreshChecks);
                }

                @Override
                public void close() {
                    overlay.hide();
                }
            });
            card.update(shownChecks);
            if (!checksFailure.isEmpty()) {
                card.showFailure(checksFailure); // the last lookup failed: these rows are the one before
            }
            checksCard = card;
            Scene scene = host.window() == null ? null : host.window().getScene();
            Node anchor = scene == null ? null : scene.lookup("#" + StatusBar.GITHUB_CHECKS_ID);
            Runnable hidden = () -> {
                if (checksCard == card) {
                    checksCard = null;
                }
            };
            if (anchor != null && anchor.isVisible()) {
                overlay.show(card, anchor, card::focusFirst, hidden);
            } else {
                overlay.show(card, true, card::focusFirst, hidden);
            }
        });
    }

    /** Opens every changed file of a PR as its own diff tab — confirming first past {@link #MAX_OPEN_ALL_WITHOUT_CONFIRM}. */
    private void openAllFiles(ReviewKey key, List<PatchParser.FilePatch> files) {
        if (files.size() > MAX_OPEN_ALL_WITHOUT_CONFIRM && !confirmOpenAll(files.size())) {
            return;
        }
        for (PatchParser.FilePatch fp : files) {
            openFileDiff(key, fp);
        }
    }

    private boolean confirmOpenAll(int count) {
        Alert confirm = Dialogs.styled(new Alert(
                Alert.AlertType.CONFIRMATION,
                tr("dialog.github.openAllConfirm", count),
                ButtonType.OK,
                ButtonType.CANCEL));
        confirm.initOwner(host.window());
        confirm.setTitle(tr("dialog.github.title"));
        confirm.setHeaderText(null);
        return Dialogs.showAndWait(confirm).orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    /** Opens one PR file as a read-only side-by-side diff tab (base ↔ head), reusing {@link DiffCoordinator}. */
    private void openFileDiff(ReviewKey key, PatchParser.FilePatch fp) {
        int prNumber = key.number();
        String oldName = cleanLabel(fp.oldPath());
        String newName = cleanLabel(fp.newPath());
        String name = !newName.isEmpty() ? newName : (!oldName.isEmpty() ? oldName : tr("github.pr.file"));
        if (fp.oldLines().isEmpty() && fp.newLines().isEmpty()) {
            // A pure rename, a mode-only change or a binary file: listed, but there is no text to compare.
            host.setStatus(tr("status.github.prFileNoText", PrReviewSummary.displayPath(fp)));
            return;
        }
        // The patch-file path: every hunk keeps the line numbers its header states (the lines of separate
        // hunks are held back to back, so numbering them 1, 2, 3… made them read as one block at the top of
        // the file) and a side without a final newline is shown as such.
        // The file's path in the pull request, as its review comments name it (the head's, else the base's).
        String path = !newName.isEmpty() ? newName : oldName;
        diff.openPatchFileDiff(
                tr("diff.title.prFile", name, prNumber),
                tr("diff.side.prBase"),
                tr("diff.side.prHead"),
                name,
                fp,
                pane -> {
                    PrInlineReview.State open = inline.existing(key); // the review tab may have closed meanwhile
                    if (open != null) {
                        inline.attachDiff(open, pane, path);
                    }
                });
    }

    // --- open on GitHub --------------------------------------------------------------------------

    /** Opens the active file (at the caret line, on the current branch) on GitHub in the browser. */
    void openOnGitHub() {
        ready(dir -> {
            EditorBuffer b = host.activeBuffer();
            Path file = b == null ? null : b.getPath();
            if (b == null || file == null || !RemoteExec.runsFor(file)) {
                host.setStatus(tr("status.github.noFile"));
                return;
            }
            Path root = git.repoRoot();
            String rel = root == null ? null : GitService.repoRelative(root, file);
            if (rel == null) {
                host.setStatus(tr("status.github.noRepo"));
                return;
            }
            int line = b.getArea().getCurrentParagraph() + 1; // 1-based
            String branch = git.branchName();
            service.browse(dir, rel + ":" + line, branch, r -> {
                String url = r.out() == null ? "" : r.out().strip();
                if (r.ok() && !url.isEmpty()) {
                    host.openExternalUrl(url);
                    host.setStatus(tr("status.github.opened"));
                } else {
                    ghError(tr("status.github.browseFailed"), r.message());
                }
            });
        });
    }

    // --- create PR (slice 3) ---------------------------------------------------------------------

    /** Bumped per create-PR request, so only the latest one's lookups open a form. */
    private long createGen;

    /** How many of the branch's commits the form's description lists. */
    private static final int MAX_DRAFT_COMMITS = 50;

    /**
     * Opens the create-PR form and runs {@code gh pr create}. Before the form: the branch must be one a pull
     * request can come from (not detached, not the repository's default branch), and a branch that already
     * has an open pull request is offered that pull request instead of a form {@code gh} would reject after
     * the user filled it in. The form then starts from the branch's commits and the repository's template.
     */
    void createPr() {
        createPr(false);
    }

    /**
     * Writes a pull request's description with AI: the create-PR form's "Write with AI" button, and the
     * {@code ai.generatePrDescription} command. {@link #available} is read when the form opens.
     */
    interface PrDescriber {
        /** Whether AI can write one now (on and reachable). */
        boolean available();

        /**
         * Writes the description of the branch at {@code root} against {@code baseRef}, given its commit subjects
         * ({@code log}); {@code onBody} gets the whole description on the FX thread, or null when there is none (the
         * status says why).
         */
        void describe(Path root, String baseRef, String log, Consumer<@Nullable String> onBody);
    }

    private @Nullable PrDescriber prDescriber;

    void setPrDescriber(PrDescriber describer) {
        this.prDescriber = describer;
    }

    /** {@link #createPr()}; with {@code describe}, the form opens already writing its description with AI. */
    void createPr(boolean describe) {
        ready(dir -> {
            Path root = git.repoRoot();
            String branch = git.branchName();
            if (root == null || branch.isBlank() || GitService.isDetached(branch)) {
                host.setStatus(tr("status.github.prNoBranch"));
                return;
            }
            long asked = ++createGen;
            host.setStatus(tr("status.github.preparingPr"));
            service.prCreateContext(dir, root, ctx -> {
                if (asked != createGen || !root.equals(git.repoRoot()) || !branch.equals(git.branchName())) {
                    return; // asked again, or the repository / branch changed while gh ran
                }
                String defaultBranch = ctx.repo() == null ? "" : ctx.repo().defaultBranch();
                if (PrDraft.onDefaultBranch(branch, defaultBranch)) {
                    host.setStatus(tr("status.github.prOnDefaultBranch", branch));
                    return;
                }
                PrViewParser.PrDetail existing = ctx.existing();
                if (existing != null && existing.number() > 0 && "OPEN".equalsIgnoreCase(existing.state())) {
                    offerExistingPr(dir, existing);
                    return;
                }
                git.service().branches(root, branches -> {
                    GitService.BranchInfo current = branches.local().stream()
                            .filter(b -> b.name().equals(branch))
                            .findFirst()
                            .orElse(new GitService.BranchInfo(branch, "", 0, 0, false));
                    List<String> locals = branches.local().stream()
                            .map(GitService.BranchInfo::name)
                            .toList();
                    String baseRef = PrDraft.baseRef(defaultBranch, branches.remote(), locals, current.upstream());
                    git.service().commitMessagesSince(root, baseRef, MAX_DRAFT_COMMITS, commits -> {
                        if (asked != createGen) {
                            return;
                        }
                        host.setStatus("");
                        List<PrDraft.CommitMessage> messages = commits.stream()
                                .map(c -> new PrDraft.CommitMessage(c[0], c[1]))
                                .toList();
                        String log = messages.stream()
                                .map(PrDraft.CommitMessage::subject)
                                .collect(java.util.stream.Collectors.joining("\n"));
                        showCreateForm(
                                dir,
                                current,
                                defaultBranch,
                                PrDraft.baseChoices(branches.remote(), defaultBranch),
                                PrDraft.of(branch, messages, ctx.template()),
                                new AiDescription(root, baseRef, log, describe));
                    });
                });
            });
        });
    }

    /** A branch that already has an open pull request: say so and offer to open it (its review tab). */
    private void offerExistingPr(Path dir, PrViewParser.PrDetail pr) {
        host.setStatus(tr("status.github.prExists", pr.number()));
        Label message = new Label(tr("dialog.createPr.exists", pr.number(), pr.title()));
        message.setWrapText(true);
        UiZoom.maxWidth(message, 420);
        OverlayInput.show(
                host.overlayHost(),
                tr("dialog.createPr.title"),
                message,
                null,
                tr("dialog.createPr.openExisting"),
                null,
                () -> doPrDiff(dir, pr.number()),
                null,
                false);
    }

    /** What the form's "Write with AI" needs: the branch's repository, its base and commit subjects; {@code now}
     *  starts it as the form opens. */
    private record AiDescription(Path root, String baseRef, String log, boolean now) {}

    private void showCreateForm(
            Path dir,
            GitService.BranchInfo head,
            String defaultBranch,
            List<String> bases,
            PrDraft.Draft draft,
            AiDescription ai) {
        KeymapManager keymap = ops.keymap();
        TextField titleField = new TextField(draft.title());
        titleField.setPromptText(tr("dialog.createPr.titlePrompt"));
        titleField.setPrefColumnCount(34);
        TextInputKeymap.install(titleField, keymap);
        TextArea bodyField = new TextArea(draft.body());
        bodyField.setPromptText(tr("dialog.createPr.bodyPrompt"));
        bodyField.setPrefRowCount(7);
        bodyField.setWrapText(true);
        TextInputKeymap.install(bodyField, keymap);
        // The remote's branches, the default one first and selected; editable, so a base that is not
        // fetched yet can still be typed. Blank ⇒ gh uses the repository's default branch.
        ComboBox<String> baseBox = new ComboBox<>();
        baseBox.getItems().setAll(bases);
        baseBox.setEditable(true);
        baseBox.setMaxWidth(Double.MAX_VALUE);
        baseBox.getEditor().setPromptText(tr("dialog.createPr.basePrompt"));
        baseBox.getEditor().setText(defaultBranch);
        TextInputKeymap.install(baseBox.getEditor(), keymap);
        Label headLabel = new Label(head.name());
        headLabel.getStyleClass().add("git-log-hash");
        // Comma-separated; parsed + normalized by the pure PrCreateArgs.
        TextField reviewersField = new TextField();
        reviewersField.setPromptText(tr("dialog.createPr.reviewersPrompt"));
        TextInputKeymap.install(reviewersField, keymap);
        TextField assigneesField = new TextField();
        assigneesField.setPromptText(tr("dialog.createPr.assigneesPrompt"));
        TextInputKeymap.install(assigneesField, keymap);
        TextField labelsField = new TextField();
        labelsField.setPromptText(tr("dialog.createPr.labelsPrompt"));
        TextInputKeymap.install(labelsField, keymap);

        CheckBox draftBox = new CheckBox(tr("dialog.createPr.draft"));
        // A branch with no upstream isn't on the remote yet, and one that is ahead of its upstream would
        // open a pull request without the newest commits; `gh pr create` cannot ask where to push (it runs
        // with prompting disabled and stdin closed). Offer the push here.
        boolean unpushed = PrDraft.needsPush(head.upstream(), head.ahead());
        CheckBox push = new CheckBox(tr("dialog.createPr.push", head.name()));
        push.setSelected(true);

        GridPane grid = new GridPane();
        UiZoom.gaps(grid, 8, 8);
        grid.add(new Label(tr("dialog.createPr.titleLabel")), 0, 0);
        grid.add(titleField, 1, 0);
        PrDescriber describer = prDescriber;
        if (describer != null && describer.available()) {
            Button write = new Button(tr("dialog.createPr.writeWithAi"), Icons.aiGenerate());
            write.getStyleClass().add("flat");
            Runnable describe = () -> {
                write.setDisable(true);
                describer.describe(ai.root(), ai.baseRef(), ai.log(), body -> {
                    write.setDisable(false);
                    if (body != null && !body.isBlank()) {
                        bodyField.setText(body);
                    }
                });
            };
            write.setOnAction(e -> describe.run());
            VBox bodyLabel = new VBox(4, new Label(tr("dialog.createPr.bodyLabel")), write);
            grid.add(bodyLabel, 0, 1);
            if (ai.now()) {
                describe.run();
            }
        } else {
            grid.add(new Label(tr("dialog.createPr.bodyLabel")), 0, 1);
        }
        grid.add(bodyField, 1, 1);
        grid.add(new Label(tr("dialog.createPr.headLabel")), 0, 2);
        grid.add(headLabel, 1, 2);
        grid.add(new Label(tr("dialog.createPr.baseLabel")), 0, 3);
        grid.add(baseBox, 1, 3);
        grid.add(new Label(tr("dialog.createPr.reviewersLabel")), 0, 4);
        grid.add(reviewersField, 1, 4);
        grid.add(new Label(tr("dialog.createPr.assigneesLabel")), 0, 5);
        grid.add(assigneesField, 1, 5);
        grid.add(new Label(tr("dialog.createPr.labelsLabel")), 0, 6);
        grid.add(labelsField, 1, 6);
        grid.add(draftBox, 1, 7);
        if (unpushed) {
            grid.add(push, 1, 8);
        }
        GridPane.setHgrow(titleField, Priority.ALWAYS);
        GridPane.setHgrow(bodyField, Priority.ALWAYS);
        GridPane.setHgrow(baseBox, Priority.ALWAYS);
        GridPane.setHgrow(reviewersField, Priority.ALWAYS);
        GridPane.setHgrow(assigneesField, Priority.ALWAYS);
        GridPane.setHgrow(labelsField, Priority.ALWAYS);

        BooleanProperty valid = new SimpleBooleanProperty(!titleField.getText().isBlank());
        titleField.textProperty().addListener((o, a, b) -> valid.set(!b.isBlank()));

        // The form stays open while the push and gh run: a failure leaves the title and description in
        // place with the reason, instead of discarding them with the card.
        OverlayInput.showSubmitting(
                host.overlayHost(),
                tr("dialog.createPr.title"),
                grid,
                titleField,
                tr("dialog.createPr.button"),
                valid,
                submission -> {
                    PrCreateArgs.Request args = new PrCreateArgs.Request(
                            titleField.getText(),
                            bodyField.getText(),
                            baseBox.getEditor().getText(),
                            draftBox.isSelected(),
                            reviewersField.getText(),
                            assigneesField.getText(),
                            labelsField.getText());
                    if (unpushed && push.isSelected()) {
                        host.setStatus(tr("status.github.pushingBranch", head.name()));
                        git.pushCurrentBranch(r -> {
                            if (r.ok()) {
                                runPrCreate(dir, args, submission);
                            } else if (r.cancelled()) {
                                submission.failed("");
                            } else {
                                formFailed(submission, tr("status.github.pushFailed"), r.message());
                            }
                        });
                    } else {
                        runPrCreate(dir, args, submission);
                    }
                },
                true);
    }

    /** Runs {@code gh pr create} with the form's argv and opens the created PR; the form waits for the result. */
    private void runPrCreate(Path dir, PrCreateArgs.Request args, OverlayInput.Submission submission) {
        host.setStatus(tr("status.github.creatingPr"));
        service.prCreate(dir, args, r -> {
            String url = r.out() == null ? "" : r.out().strip();
            if (r.ok()) {
                submission.done();
                host.setStatus(tr("status.github.createdPr"));
                // The new PR belongs in the tool window's list — it's the surface the button was clicked from.
                ops.reloadGitHubPanel();
                if (!url.isEmpty()) {
                    host.openExternalUrl(lastUrl(url));
                }
            } else {
                formFailed(submission, tr("status.github.createFailed"), r.message());
            }
        });
    }

    /**
     * A form's action failed: the reason goes into the still-open form (and the status bar) rather than into
     * a modal dialog on top of it. The whole of {@code gh}'s output is in the Output console's GitHub tab.
     */
    private void formFailed(OverlayInput.Submission submission, String summary, String detail) {
        host.setStatus(summary);
        String text = detail == null
                ? ""
                : String.join("\n", detail.strip().lines().limit(6).toList());
        submission.failed(text.isEmpty() ? summary : summary + "\n" + text);
    }

    // --- submit review (approve / request changes / comment) -------------------------------------

    /** Picks a PR then opens the submit-review form (the {@code github.submitReview} palette command). */
    void submitReviewPicked() {
        // Picked from a list, the pull request's head was never shown: the review is not pinned to a commit.
        ready(dir ->
                pickPr(dir, tr("github.picker.reviewTitle"), pr -> submitReviewForm(dir, pr.number(), "", "", null)));
    }

    /**
     * The submit-review form. It starts on Comment, which needs a body, so a stray submit cannot approve a pull
     * request in public: Approve is chosen in so many words, and only then may the body be empty. From a review
     * tab ({@code commitId}, the head commit the tab loaded) the review is pinned to that commit, so commits
     * pushed while the reviewer read are not approved with them; {@code prUrl}, the pull request's address, says
     * which host and repository the pinned call goes to.
     */
    private void submitReviewForm(Path dir, int number, String commitId, String prUrl, @Nullable ReviewKey key) {
        // A review from its tab carries the line comments drafted there.
        PrInlineReview.State state = key == null ? null : inline.state(key);
        List<PrLineDraft> drafts = state == null ? List.of() : inline.drafts(state);
        if (!drafts.isEmpty() && !forge.review().canCarryDrafts(commitId, prUrl, number)) {
            host.setStatus(tr("status.github.draftsNeedPin"));
            return;
        }
        KeymapManager keymap = ops.keymap();
        ComboBox<PrReviewArgs.ReviewAction> actionBox = new ComboBox<>();
        actionBox.getItems().setAll(reviewActions(forge));
        actionBox.getSelectionModel().select(PrReviewArgs.ReviewAction.COMMENT);
        actionBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(PrReviewArgs.ReviewAction a) {
                return a == null
                        ? ""
                        : tr(
                                switch (a) {
                                    case APPROVE -> "dialog.review.approve";
                                    case REQUEST_CHANGES -> "dialog.review.requestChanges";
                                    case COMMENT -> "dialog.review.comment";
                                });
            }

            @Override
            public PrReviewArgs.@Nullable ReviewAction fromString(String s) {
                return null;
            }
        });

        TextArea body = new TextArea();
        body.setPromptText(tr("dialog.review.bodyPrompt"));
        body.setPrefRowCount(5);
        body.setWrapText(true);
        TextInputKeymap.install(body, keymap);

        GridPane grid = new GridPane();
        UiZoom.gaps(grid, 8, 8);
        grid.add(new Label(tr("dialog.review.action")), 0, 0);
        grid.add(actionBox, 1, 0);
        grid.add(new Label(tr("dialog.review.body")), 0, 1);
        grid.add(body, 1, 1);
        if (!drafts.isEmpty()) {
            Label carried = new Label(tr("dialog.review.withDrafts", drafts.size()));
            carried.setWrapText(true);
            grid.add(carried, 1, 2);
        }
        GridPane.setHgrow(body, Priority.ALWAYS);

        // Approve may be submitted with no comment — once chosen (the form starts on Comment); request-changes /
        // comment require a body (GitHub rejects an empty one).
        BooleanProperty valid = new SimpleBooleanProperty(false);
        Runnable revalidate = () -> {
            PrReviewArgs.ReviewAction a = actionBox.getValue();
            valid.set(PrReviewArgs.canSubmit(a, body.getText(), a == PrReviewArgs.ReviewAction.APPROVE));
        };
        actionBox.valueProperty().addListener((o, x, y) -> revalidate.run());
        body.textProperty().addListener((o, x, y) -> revalidate.run());
        revalidate.run();

        OverlayInput.showSubmitting(
                host.overlayHost(),
                tr("dialog.review.title", number),
                grid,
                body,
                tr("dialog.review.button"),
                valid,
                submission -> {
                    PrReviewArgs.Request call = new PrReviewArgs.Request(
                            number, actionBox.getValue(), body.getText(), commitId, prUrl, drafts);
                    host.setStatus(tr("status.github.reviewing", number));
                    service.prReview(dir, call, r -> {
                        if (r.ok()) {
                            submission.done();
                            if (state != null && !drafts.isEmpty()) {
                                inline.submitted(state, drafts); // the drafts sent are threads on GitHub now
                            }
                            host.setStatus(tr("status.github.reviewed", number));
                        } else if (r.timedOut()) {
                            // Killed at its timeout, the review may be on GitHub: a resend could post it twice.
                            formFailed(submission, tr("status.github.reviewMaybeSent"), r.message());
                            if (state != null) {
                                inline.loadThreads(state); // its line comments show if it landed
                            }
                        } else {
                            formFailed(submission, tr("status.github.reviewFailed"), r.message());
                        }
                    });
                },
                true);
    }

    /**
     * The review actions the form offers: GitHub's three; GitLab's comment and approve — a GitLab review has no
     * "request changes" that an API client can send. Pure.
     */
    static List<PrReviewArgs.ReviewAction> reviewActions(Forge forge) {
        return forge == Forge.GITLAB
                ? List.of(PrReviewArgs.ReviewAction.APPROVE, PrReviewArgs.ReviewAction.COMMENT)
                : List.of(PrReviewArgs.ReviewAction.values());
    }

    // --- shared helpers --------------------------------------------------------------------------

    /** Fetches open PRs and shows a picker; reports the failure / empty cases distinctly. */
    private void pickPr(Path dir, String title, Consumer<PrListParser.PullRequest> onPick) {
        host.setStatus(tr("status.github.loadingPrs"));
        long pick = ++pickGen;
        GitHubListQuery query = GitHubListQuery.open(GitHubListQuery.PICKER_LIMIT);
        service.listPrsOnce(dir, query, res -> {
            if (pick != pickGen) {
                return; // a newer picker was asked for
            }
            if (!res.ok()) {
                ghError(tr("status.github.prListFailed"), res.error());
                return;
            }
            if (res.prs().isEmpty()) {
                host.setStatus(tr("status.github.noPrs"));
                return;
            }
            GitHubListQuery.Page<PrListParser.PullRequest> page = query.page(res.prs());
            // The picker has no "load more" row: say so when gh had more than it lists.
            host.setStatus(page.more() ? tr("status.github.pickerTruncated", query.limit()) : "");
            QuickOpen<PrListParser.PullRequest> picker = new QuickOpen<>(
                    title,
                    tr("github.picker.prPrompt"),
                    page::items,
                    pr -> forge.numberMark() + pr.number() + "  " + pr.title()
                            + (pr.draft() ? "  " + tr("github.draft") : ""),
                    pr -> pr.authorLogin() + " · " + pr.headRefName(),
                    pr -> forge.numberMark() + pr.number() + " " + pr.title() + " " + pr.authorLogin() + " "
                            + pr.headRefName(),
                    onPick);
            picker.setOverlayHost(host.overlayHost());
            picker.show(host.window());
        });
    }

    /** {@code ""} for a missing / {@code /dev/null} patch label, else the label unchanged. */
    private static String cleanLabel(String path) {
        return path == null || path.isBlank() || "/dev/null".equals(path) ? "" : path;
    }

    /** The last whitespace-separated token of {@code gh}'s stdout — the created PR URL is the last line. */
    private static String lastUrl(String out) {
        String[] lines = out.strip().split("\\s+");
        return lines.length == 0 ? out.strip() : lines[lines.length - 1];
    }

    /** A scrollable error dialog for a {@code gh} command's (often multi-line) output — mirrors gitError. */
    private void ghError(String summary, String detail) {
        host.setStatus(summary);
        String body = detail == null || detail.isBlank() ? summary : detail.strip();
        Alert alert = Dialogs.styled(new Alert(Alert.AlertType.ERROR));
        alert.initOwner(host.window());
        alert.setTitle(tr("dialog.github.title"));
        alert.setHeaderText(summary);
        TextArea area = new TextArea(body);
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefColumnCount(52);
        area.setPrefRowCount(Math.min(14, (int) body.lines().count() + 1));
        area.getStyleClass().add("git-error-text");
        area.setAccessibleText(alert.getHeaderText()); // the details of what the header says failed
        alert.getDialogPane().setContent(area);
        Dialogs.showAndWait(alert);
    }

    void shutdown() {
        activityRetry.stop();
        stopPolling(); // G12: no checks poll may fire for a closed window
        service.shutdown();
    }
}
