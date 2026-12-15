package com.editora.ui;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import javafx.application.Platform;

import com.editora.agent.AcpJson;
import com.editora.git.GitOperation;
import com.editora.git.GitService;
import com.editora.git.GitStatus;
import com.editora.project.ProjectDiagnostics;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.project.TestRunTracker;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import com.editora.text.LspDiagnostic;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What the ADE rail's badges say about the session shown, with the side pane closed (P7 of
 * docs/ade-redesign-proposals-2026-12-12.md, decision D3: a badge on the rail, never a pane that opens by itself):
 *
 * <ul>
 *   <li><b>Diff</b>: the files the agent wrote since you last kept them ({@link AgentChangeSets#toReview}), a count in
 *       the accent;
 *   <li><b>Problems</b>: the errors and warnings in the files this session changed, from the folder's diagnostics when
 *       its services are live already, a count in red with an error, else amber;
 *   <li><b>Run</b>: a green dot while the agent runs a command or the folder's tests run; else, in amber, how many
 *       lines the session changed that its folder's coverage report says no test ran (T2 of docs/ade-ide-tools.md,
 *       {@link AdeUntestedWatch}, which the panes keep listening for it);
 *   <li><b>PR</b>: a dot coloured by the pull request's checks (green passing, amber pending, red failing, the accent
 *       with none);
 *   <li><b>Plan</b>: done/total of the current plan;
 *   <li><b>Git</b>: the repository's conflicts, a count in red; else a merge or rebase in progress, an amber dot; else
 *       the commits to push to the branch it tracks, ↑N in the accent (↑N↓M in amber when it also has commits to
 *       pull, ↓M muted when it only has those). Nothing when it is up to date or tracks no branch.
 * </ul>
 *
 * <p>Cheap by design: no pane is built to count, nothing is read from the disk but a touched file's diagnostics key
 * (once) and no timer runs. The one lease is the Git badge's, on the shown session's folder (its services are built
 * lazily: the lease alone starts nothing, and the session's own agent holds one too while it runs); through it, one
 * {@code git status} when the session is shown, when its turn or one of its agent's commands ends, and when its files
 * or branch changed: one at a time, a request during a reading making one more after it. One transcript view (and the touched-files reader) per shown session,
 * whose events cost a type check; the counts are drawn once per pulse however many changes come. FX thread, but
 * {@link #recountSoon} may be called from any thread (an agent's write).
 */
final class AdePaneBadges implements TranscriptView {

    /** A badge's colour, each a state token of ade.css. */
    enum Tone {
        ACCENT,
        AMBER,
        RED,
        GREEN,
        MUTED;

        /**
         * The style class that colours it, named for what the colour means (ICON-18, {@code StyleColourGuardTest}): a
         * warning or a wait, an error, a pass or a run.
         */
        String styleClass() {
            return switch (this) {
                case AMBER -> "ade-rail-warn";
                case RED -> "ade-rail-error";
                case GREEN -> "ade-rail-pass";
                default -> "ade-rail-" + name().toLowerCase(Locale.ROOT);
            };
        }
    }

    /**
     * One badge: {@code text} in a pill, or a dot when it is empty; {@code said}, its words for the button's tooltip and
     * a screen reader (never its colour alone, ACC-05).
     */
    record Badge(String text, Tone tone, String said) {
        boolean dot() {
            return text.isEmpty();
        }
    }

    private final AdePaneHost host;
    private final Runnable changed;
    private final Map<String, Badge> badges = new HashMap<>();

    private @Nullable TranscriptModel model;
    private @Nullable Path folder;
    private @Nullable AgentChangeSets changes;
    private @Nullable ProjectServices services;
    private @Nullable Runnable unwatchDiagnostics;
    private @Nullable Runnable unwatchTests;
    /** Hears the folder debuggers while a chat with a folder is followed: the Debug badge (§2e). */
    private @Nullable Runnable unwatchDebug;

    private final AdeTouchedFiles touched = new AdeTouchedFiles(file -> recountSoon());
    /** The agent's commands that run now, by tool call id. */
    private final Set<String> commands = new HashSet<>();
    /** Each touched file's diagnostics key, worked out once per session followed (the Problems pane's way). */
    private final Map<Path, Path> keys = new HashMap<>();

    private AdeRowMarks.@Nullable Pr pr;

    /** How many changed lines no test ran, as the panes' {@link AdeUntestedWatch} last read the session shown (T2). */
    private int untested;

    /** The Git badge's lease on the shown session's folder; null with none shown or a host without services. */
    private ProjectServicesRegistry.@Nullable Lease gitLease;

    /** The Git badge from the last {@code git status} of the session's folder; null for none. */
    private @Nullable Badge git;

    /** The status reading waited for; a result of an older one (another session's folder) is dropped. */
    private long gitGeneration;

    private boolean gitReading;
    /** A reading was asked for while one ran: it follows that one. */
    private boolean gitAgain;

    /** How many {@code git status} readings started (tests). */
    private int gitReads;

    private final AtomicBoolean queued = new AtomicBoolean();
    private boolean replaying;
    /** How many times the badges were counted (tests: one per pulse, not one per event). */
    private int counts;

    /** Badges read through {@code host}; {@code changed} runs when one of them changed. */
    AdePaneBadges(AdePaneHost host, Runnable changed) {
        this.host = host;
        this.changed = changed;
    }

    /** Pane {@code pane}'s badge now, or null for none. */
    @Nullable
    Badge badge(String pane) {
        return badges.get(pane);
    }

    /** Listens to the window's PR watch, which follows the session shown itself. */
    Runnable watch(AdePrWatch watch) {
        return watch.listen(s -> {
            AdeRowMarks.Pr next = AdeRowMarks.of(s);
            if (!Objects.equals(next, pr)) {
                pr = next;
                recountSoon();
            }
        });
    }

    /** What the followed chat's change sets tell: count again, once per pulse. */
    private final Runnable onChanges = this::recountSoon;

    /** Follows {@code chat} (null: none): lets go of the one before, then counts the new one's at once. */
    void follow(AdePane.@Nullable Context chat) {
        TranscriptModel old = model;
        if (old != null) {
            old.detach(this);
        }
        touched.follow(null, null);
        AgentChangeSets oldChanges = changes;
        if (oldChanges != null) {
            oldChanges.removeWatcher(onChanges);
        }
        unwatchServices();
        Runnable debug = unwatchDebug;
        unwatchDebug = null;
        if (debug != null) {
            debug.run();
        }
        commands.clear();
        keys.clear();
        git = null; // the old session's repository says nothing of the new one's
        gitGeneration++;
        gitReading = false;
        gitAgain = false;
        ProjectServicesRegistry.Lease oldLease = gitLease;
        gitLease = null;
        model = chat == null ? null : chat.transcript();
        folder = chat == null ? null : chat.folder();
        Path shownFolder = folder;
        if (shownFolder != null && model != null) {
            gitLease = host.lease(shownFolder); // before the old one closes: the same folder's set stays up
        }
        if (oldLease != null) {
            oldLease.close();
        }
        Path followed = folder;
        if (followed != null) {
            unwatchDebug = com.editora.project.FolderDebugger.watchEvery(d -> {
                if (d.root().equals(followed)) {
                    recountSoon();
                }
            });
        }
        AgentSession session = chat == null ? null : chat.session();
        changes = session == null ? null : session.changes();
        TranscriptModel now = model;
        if (now != null) {
            replaying = true;
            try {
                now.attach(this); // the replay rebuilds the running commands, quietly
            } finally {
                replaying = false;
            }
            touched.follow(now, folder);
        }
        AgentChangeSets c = changes;
        if (c != null) {
            // A watcher beside the chat's own listener (the header's, the Diff pane's), never in its place. It runs on
            // the agent's thread, under its lock: it only queues a count.
            c.addWatcher(onChanges);
        }
        watchServices();
        recount();
        readGit();
    }

    /**
     * Reads the Git badge again: the folder's files or branch changed with no transcript event (an agent write, a squash
     * from the header). FX thread.
     */
    void gitChanged() {
        readGit();
    }

    /** Starts a {@code git status} of the folder, or has one follow the one under way. FX thread. */
    private void readGit() {
        Path f = folder;
        ProjectServicesRegistry.Lease lease = gitLease;
        if (f == null || lease == null) {
            setGit(null); // a host without services: no reading, no badge
            return;
        }
        if (gitReading) {
            gitAgain = true;
            return;
        }
        GitService service;
        try {
            service = lease.services().git();
        } catch (IllegalStateException closed) {
            return;
        }
        long gen = ++gitGeneration;
        gitReading = true;
        gitReads++;
        service.status(f, state -> {
            if (gen != gitGeneration) {
                return;
            }
            gitReading = false;
            setGit(git(state.status(), state.operation()));
            if (gitAgain) {
                gitAgain = false;
                readGit();
            }
        });
    }

    private void setGit(@Nullable Badge next) {
        if (!Objects.equals(next, git)) {
            git = next;
            recountSoon();
        }
    }

    /**
     * The Git badge for {@code status} with {@code operation} in progress: conflicts, a count in red; an operation, an
     * amber dot; commits to push, ↑N in the accent, or ↑N↓M in amber with commits to pull too; only commits to pull, ↓M
     * muted; else null (up to date, no branch tracked, a detached HEAD, no repository). Its words are the Git pane's own.
     * Pure.
     */
    static @Nullable Badge git(GitStatus status, GitOperation operation) {
        AdeGitInfo info = AdeGitInfo.ofStatus(status, operation);
        if (info.kind() != AdeGitInfo.Kind.REPO) {
            return null;
        }
        int conflicts = info.counts().conflicts();
        if (conflicts > 0) {
            return new Badge(count(conflicts), Tone.RED, tr("ade.gitPane.count.conflicts", conflicts));
        }
        if (operation.kind() != GitOperation.Kind.NONE) {
            return new Badge("", Tone.AMBER, info.operationLine());
        }
        String upstream = status.upstream();
        if (info.detached() || upstream == null || upstream.isBlank()) {
            return null;
        }
        int ahead = status.ahead();
        int behind = status.behind();
        if (ahead > 0 && behind > 0) {
            return new Badge("↑" + count(ahead) + "↓" + count(behind), Tone.AMBER, info.upstreamLine());
        }
        if (ahead > 0) {
            return new Badge("↑" + count(ahead), Tone.ACCENT, info.upstreamLine());
        }
        if (behind > 0) {
            return new Badge("↓" + count(behind), Tone.MUTED, info.upstreamLine());
        }
        return null;
    }

    /** The folder's services, when something holds them already: its diagnostics and test runs are watched. */
    private void watchServices() {
        Path f = folder;
        ProjectServices live = f == null ? null : host.liveServices(f);
        if (live == null || live == services) {
            return;
        }
        unwatchServices();
        services = live;
        unwatchDiagnostics = live.diagnostics().watch(this::recountSoon);
        unwatchTests = live.watchTests(this::recountSoon);
    }

    private void unwatchServices() {
        Runnable d = unwatchDiagnostics;
        Runnable t = unwatchTests;
        unwatchDiagnostics = null;
        unwatchTests = null;
        services = null;
        if (d != null) {
            d.run();
        }
        if (t != null) {
            t.run();
        }
    }

    @Override
    public void apply(TranscriptEvent event) {
        if (event instanceof TranscriptEvent.ToolCall(AcpJson.ToolCall call)) {
            String status = call.status() == null ? "" : call.status();
            boolean ended = status.equals("completed") || status.equals("failed");
            boolean changedRun =
                    ended ? commands.remove(call.id()) : "execute".equals(call.kind()) && commands.add(call.id());
            if (changedRun && !replaying) {
                recountSoon();
            }
            if (ended && "execute".equals(call.kind()) && !replaying) {
                readGit(); // a command of the agent's may have committed, switched branch or pulled
            }
        } else if (event instanceof TranscriptEvent.Busy busy && !busy.busy()) {
            commands.clear(); // the turn ended: none of its commands runs on
            if (!replaying) {
                watchServices(); // the agent's tools may have started the folder's services in the turn
                recountSoon();
                readGit();
            }
        } else if (event instanceof TranscriptEvent.Cleared) {
            commands.clear();
            if (!replaying) {
                recountSoon();
            }
        } else if (event instanceof TranscriptEvent.Plan && !replaying) {
            recountSoon();
        }
    }

    /** The session shown's untested changes were read again (T2; null: none, or not read yet). FX thread. */
    void untested(AdeUntestedChanges.@Nullable Result result) {
        int n = result == null ? 0 : result.untested();
        if (n != untested) {
            untested = n;
            recountSoon();
        }
    }

    /** Counts once, on the FX thread, for every change heard until then. Any thread. */
    void recountSoon() {
        if (queued.compareAndSet(false, true)) {
            Platform.runLater(() -> {
                queued.set(false);
                recount();
            });
        }
    }

    /** Counts every badge now and tells the stripe when one changed. FX thread. */
    void recount() {
        counts++;
        Map<String, Badge> next = new HashMap<>();
        TranscriptModel m = model;
        put(next, "plan", m == null ? null : plan(m.lastPlan()));
        AgentChangeSets c = changes;
        int review = c == null ? 0 : c.toReview();
        if (review > 0) {
            next.put("diff", new Badge(count(review), Tone.ACCENT, tr("ade.rail.diff", review)));
        }
        put(next, "problems", problems());
        boolean tests = false;
        ProjectServices s = services;
        TestRunTracker runs = s == null ? null : s.testsIfBuilt();
        if (runs != null) {
            Boolean running = runs.read(r -> r.isRunning());
            tests = running != null && running;
        }
        if (m != null && (!commands.isEmpty() || tests)) {
            next.put("runTest", new Badge("", Tone.GREEN, tr(tests ? "ade.rail.testsRun" : "ade.rail.running")));
        } else if (m != null && untested > 0) {
            next.put("runTest", new Badge(count(untested), Tone.AMBER, tr("ade.rail.untested", untested)));
        }
        put(next, "pr", m == null ? null : pr(pr));
        put(next, "git", m == null ? null : git);
        put(next, "debug", debug());
        if (!next.equals(badges)) {
            badges.clear();
            badges.putAll(next);
            changed.run();
        }
    }

    /**
     * The Debug badge (docs/ade-debugger.md §2e): an amber dot while a session on the folder is paused, green while
     * one runs. It reads the debugger only if something built it, so it takes no lease and builds nothing (§3a).
     */
    private @Nullable Badge debug() {
        Path f = folder;
        ProjectServices live = f == null ? null : host.liveServices(f);
        com.editora.project.FolderDebugger d = live == null ? null : live.debuggerIfBuilt();
        if (d == null) {
            return null;
        }
        boolean running = false;
        for (com.editora.project.DebugModel session : d.sessions()) {
            if ("SUSPENDED".equals(session.state())) {
                return new Badge("", Tone.AMBER, tr("ade.rail.debugPaused", session.label()));
            }
            running |= !session.ended();
        }
        return running ? new Badge("", Tone.GREEN, tr("ade.rail.debugRunning")) : null;
    }

    private static void put(Map<String, Badge> into, String pane, @Nullable Badge badge) {
        if (badge != null) {
            into.put(pane, badge);
        }
    }

    /**
     * An open or draft pull request's dot, coloured by its checks: green passing, amber pending, red failing, the
     * accent with none; its words are the sidebar row's tooltip. Null with none, or one merged or closed. Pure.
     */
    static @Nullable Badge pr(AdeRowMarks.@Nullable Pr p) {
        if (p == null || (p.state() != AdeRowMarks.PrState.OPEN && p.state() != AdeRowMarks.PrState.DRAFT)) {
            return null;
        }
        Tone tone = switch (p.checks()) {
            case PASSING -> Tone.GREEN;
            case PENDING -> Tone.AMBER;
            case FAILING -> Tone.RED;
            case NONE -> Tone.ACCENT;
        };
        return new Badge("", tone, p.tooltip());
    }

    /** "2/5" for the plan's done and total tasks; null with no plan. */
    private static @Nullable Badge plan(TranscriptModel.@Nullable PlanRun run) {
        if (run == null || run.entries().isEmpty()) {
            return null;
        }
        int done = 0;
        for (AcpJson.PlanEntry e : run.entries()) {
            if ("completed".equals(e.status())) {
                done++;
            }
        }
        int total = run.entries().size();
        return new Badge(done + "/" + total, Tone.MUTED, tr("ade.rail.plan", done, total));
    }

    /** The errors and warnings in the touched files, red with an error; null with none or nothing that checks. */
    private @Nullable Badge problems() {
        ProjectServices s = services;
        if (s == null || touched.files().isEmpty()) {
            return null;
        }
        ProjectDiagnostics diagnostics = s.diagnostics();
        int errors = 0;
        int warnings = 0;
        for (Path file : touched.files()) {
            Path key = keys.get(file);
            if (key == null) {
                key = ProjectDiagnostics.keyOf(file);
                if (key != null) {
                    keys.put(file, key);
                }
            }
            for (LspDiagnostic d : key == null ? diagnostics.of(file) : diagnostics.ofKey(key)) {
                switch (d.severity()) {
                    case ERROR -> errors++;
                    case WARNING -> warnings++;
                    default -> {}
                }
            }
        }
        int n = errors + warnings;
        return n == 0 ? null : new Badge(count(n), errors > 0 ? Tone.RED : Tone.AMBER, tr("ade.rail.problems", n));
    }

    private static String count(int n) {
        return n > 99 ? "99+" : String.valueOf(n);
    }

    /** Whether the Git badge holds a lease on the shown session's folder (tests). */
    boolean gitLeased() {
        return gitLease != null;
    }

    /** How many {@code git status} readings the Git badge started (tests). */
    int gitReads() {
        return gitReads;
    }

    /** How many counts ran (tests). */
    int counts() {
        return counts;
    }
}
