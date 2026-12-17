package com.editora.github;

import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;

import com.editora.diff.PatchParser;
import com.editora.git.SshHosts;
import com.editora.process.CommandLog;
import com.editora.process.ConfiguredCommand;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * The native-{@code gh} facade — a structural clone of {@code GitService}. Every GitHub command shells out via
 * {@link ProcessRunner} on a daemon executor thread and posts results back on the JavaFX thread, so the UI
 * thread is never blocked. There are several lanes, so one slow call cannot hold up the rest: working-tree and
 * remote <em>mutations</em> (checkout, create, review, rerun, cancel) in order on one; <em>reads</em> (lists,
 * a PR's detail, Open on GitHub) on another; the big <em>downloads</em> (a PR's whole diff, its files from the
 * API) on a third and a CI <em>log</em> (up to five minutes) on a fourth, so neither holds up a list; small
 * <em>lookups</em> (the status bar's checks poll, the resolved repository, what the create-PR form needs) on a
 * fifth; and the silent <em>probes</em> (is gh there and signed in, does the repository have anything to show)
 * on a sixth, with a short timeout. Every
 * read and lookup returns a {@link ProcessRunner.Cancellation}: cancelling it kills {@code gh} and its
 * consumer is never called — a newer request for the same list does that to the older one. Availability is
 * probed and cached ({@link #detect}); {@link #activeCallsProperty()} says how many of the user's calls are
 * queued or running (background polls and probes are not counted).
 *
 * <p>Every editor read (owner/repo resolution) is delegated to {@code gh} itself: commands run with a
 * working directory inside the repo, so {@code gh} resolves the host + owner/repo from the git remote — no
 * host config lives in Editora. Security: {@code gh} holds the user's GitHub credentials; Editora never sees,
 * stores, or transmits a token — it only shells out, exactly like {@code GitService} does for {@code git}.
 */
public final class GitHubService {

    static final Duration QUICK = Duration.ofSeconds(10);
    static final Duration NETWORK = Duration.ofSeconds(120);
    /** Ceiling for one background probe call: nobody is waiting for it, and two more may queue behind it. */
    static final Duration PROBE = Duration.ofSeconds(20);
    /** Ceiling for one call on the lookup lane: a single small JSON answer. */
    static final Duration LOOKUP = Duration.ofSeconds(30);
    /** Ceiling for downloading a failed run's log — long, because the fetch can be stopped ({@link #runFailedLog}). */
    static final Duration LOG = Duration.ofMinutes(5);
    /**
     * Ceiling for {@code gh pr checkout}: a fetch plus a branch switch. It rewrites the working tree, so —
     * like {@code GitService}'s mutations — killing it after two minutes on a large repository or a slow link
     * leaves a half-switched tree; the limit only exists so a hung child cannot hold the lane forever.
     */
    static final Duration CHECKOUT = Duration.ofMinutes(30);

    /** The forge this service talks to, and the client strategy that builds its calls and reads its answers. */
    private final Forge forge;

    private final ForgeCli cli;

    /** The service for GitHub ({@code gh}). */
    public GitHubService() {
        this(Forge.GITHUB);
    }

    /** The service for {@code forge}'s client ({@code gh} or {@code glab}). */
    public GitHubService(Forge forge) {
        this.forge = forge;
        this.cli = forge.cli();
        this.command = List.of(forge.command());
        String lane = forge.id();
        this.exec = lane(lane + "-service");
        this.reads = lane(lane + "-read");
        this.downloads = lane(lane + "-download");
        this.logs = lane(lane + "-log");
        this.ssh = lane(lane + "-ssh");
        this.probes = lane(lane + "-probe");
        this.lookups = lane(lane + "-lookup");
    }

    /** Which forge this service talks to. */
    public Forge forge() {
        return forge;
    }

    /** The mutation lane: {@code gh pr checkout / create / review}, {@code gh run rerun / cancel}, in order. */
    private final ThreadPoolExecutor exec;

    /** The read lane, so a list never waits behind a long checkout. */
    private final ThreadPoolExecutor reads;

    /** The download lane: a PR's whole diff or its files from the API, which can take a while on a big PR. */
    private final ThreadPoolExecutor downloads;

    /** The CI-log lane: a failed run's log can take minutes to download; nothing else waits behind it. */
    private final ThreadPoolExecutor logs;

    /** Resolves SSH host aliases of remotes ({@code ssh -G}), off the FX thread and off the other lanes. */
    private final ThreadPoolExecutor ssh;

    /** The probe lane ({@link #detect}, {@link #openActivity}): background checks never delay a user's call. */
    private final ThreadPoolExecutor probes;

    /**
     * The lookup lane: small metadata queries that something is waiting on but that must neither wait behind
     * a big read (a diff, a CI log) nor delay one — the status bar's checks poll ({@link #branchChecks}), the
     * tool window's repository name ({@link #repoInfo}), what the create-PR form needs
     * ({@link #prCreateContext}). They queue only behind each other, and each is short ({@link #LOOKUP}).
     * (Not the probe lane: a checks poll there would hold up the "is gh usable" answer commands wait for.)
     */
    private final ThreadPoolExecutor lookups;

    private static ThreadPoolExecutor lane(String name) {
        return new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            return t;
        });
    }

    /** Working-tree mutations ({@code gh pr checkout}) currently running; {@link #shutdown()} lets them finish. */
    private final AtomicInteger runningMutations = new AtomicInteger();

    /** The configured {@code gh} command tokens (default {@code ["gh"]}); a blank override resets to gh. */
    private volatile List<String> command;

    /**
     * null = not yet probed (for the current {@link #command}, on the host of {@link #location}); cached by
     * every conclusive {@link #detect}.
     */
    private volatile @Nullable Availability availability;

    /**
     * Where {@code gh} is asked: the window's repository (or folder). A repository on a remote host is served
     * by that host's own {@code gh}, signed in there or not, so availability is per host: {@link #byHost}
     * keeps each host's last answer, and {@link #availability} is the one for {@link #location}'s.
     */
    private volatile @Nullable Path location;

    private volatile String locationHost = LOCAL;

    private static final String LOCAL = "local";

    private final Map<String, Availability> byHost = new ConcurrentHashMap<>();

    /** Guards {@link #probeWaiters}, and pairs {@link #command} with the {@link #availability} it was probed for. */
    private final Object probeLock = new Object();

    /** The consumers of the probe that is queued or running ({@code null} when none is): detects coalesce. */
    private @Nullable List<Consumer<Availability>> probeWaiters;

    /**
     * The probe of {@link #probeWaiters} has started: {@code gh} may already have answered about the world as it
     * was. A {@link #redetect} from then on asks about the world as it is now (the user ran {@code gh auth logout},
     * then Refresh), so it waits in {@link #nextProbeWaiters} for a probe of its own.
     */
    private boolean probeStarted;

    /** The {@link #redetect}s made while a probe was running: one more probe answers them all once it ends. */
    private @Nullable List<Consumer<Availability>> nextProbeWaiters;

    /**
     * Set by {@link #shutdown()}: the window is closed, so no probe answer is posted to it any more. A probe
     * running then (a {@code gh auth status} that takes seconds) used to hold its waiters, and through them the
     * closed window, until {@code gh} answered — and then still enabled the closed window's GitHub tool window and
     * saved its settings.
     */
    private volatile boolean shutDown;

    /** {@link System#nanoTime} when the last probe finished ({@link #redetectIfOlderThan}). */
    private volatile long lastProbeNanos = System.nanoTime() - TimeUnit.HOURS.toNanos(1);

    /** User-facing calls queued or running; mirrored into {@link #activeCalls} on the FX thread. */
    private final AtomicInteger pendingCalls = new AtomicInteger();

    private final ReadOnlyIntegerWrapper activeCalls = new ReadOnlyIntegerWrapper(this, "activeCalls", 0);

    /**
     * Where completed {@code gh} commands are reported (the Output "GitHub" tab). Volatile: installed
     * from the FX thread, read on {@link #exec}.
     */
    private volatile CommandLog commandLog = CommandLog.none();

    /**
     * The request in flight for each refreshing list: a newer request for the <em>same</em> list supersedes
     * the older one (its {@code gh} is killed and its consumer never called). One slot per list kind — asking
     * for issues must not drop a pull-request answer still in flight.
     */
    private final AtomicReference<ProcessRunner.Cancellation> prListCall = new AtomicReference<>();

    private final AtomicReference<ProcessRunner.Cancellation> issueListCall = new AtomicReference<>();
    private final AtomicReference<ProcessRunner.Cancellation> runListCall = new AtomicReference<>();
    private final AtomicReference<ProcessRunner.Cancellation> notificationListCall = new AtomicReference<>();
    private final AtomicReference<ProcessRunner.Cancellation> branchChecksCall = new AtomicReference<>();

    /** What is known about {@code gh}'s sign-in; see {@link GhAuthStatus.State}. */
    public enum AuthState {
        /** A host accepted gh's token. */
        SIGNED_IN,
        /** gh has an account, but GitHub could not be reached to check it (offline) — commands may still work. */
        UNVERIFIED,
        /** gh has no account: {@code gh auth login} is needed. */
        SIGNED_OUT,
        /** GitHub refused gh's saved token: {@code gh auth refresh} / {@code gh auth login} is needed. */
        REJECTED
    }

    /**
     * Whether {@code gh} is on PATH, its version line, and its sign-in: {@code authenticated} is true only
     * when a host confirmed the token, {@code auth} tells "signed out" from "could not check", {@code hosts}
     * are the hosts gh has an account on (empty = not known, e.g. gh older than 2.81), {@code detail} is
     * gh's own reason for a failed check, {@code accounts} is the login gh uses on each host (empty when
     * gh did not say), and {@code rejectedHosts} are the hosts whose saved token GitHub refused — with another
     * host signed in, {@link #auth} still reads {@link AuthState#SIGNED_IN}, and a repository on one of these
     * is told to run {@code gh auth refresh -h <host>} rather than left without its GitHub window.
     */
    public record Availability(
            boolean found,
            boolean authenticated,
            String version,
            AuthState auth,
            List<String> hosts,
            String detail,
            Map<String, String> accounts,
            List<String> rejectedHosts) {
        public static final Availability UNKNOWN = new Availability(false, false, "");

        public Availability(
                boolean found,
                boolean authenticated,
                String version,
                AuthState auth,
                List<String> hosts,
                String detail,
                Map<String, String> accounts) {
            this(found, authenticated, version, auth, hosts, detail, accounts, List.of());
        }

        public Availability(
                boolean found,
                boolean authenticated,
                String version,
                AuthState auth,
                List<String> hosts,
                String detail) {
            this(found, authenticated, version, auth, hosts, detail, Map.of());
        }

        public Availability(boolean found, boolean authenticated, String version) {
            this(
                    found,
                    authenticated,
                    version,
                    authenticated ? AuthState.SIGNED_IN : AuthState.SIGNED_OUT,
                    List.of(),
                    "");
        }

        static Availability found(String version, AuthState auth, List<String> hosts, String detail) {
            return found(version, auth, hosts, detail, Map.of());
        }

        static Availability found(
                String version, AuthState auth, List<String> hosts, String detail, Map<String, String> accounts) {
            return found(version, auth, hosts, detail, accounts, List.of());
        }

        static Availability found(
                String version,
                AuthState auth,
                List<String> hosts,
                String detail,
                Map<String, String> accounts,
                List<String> rejectedHosts) {
            return new Availability(
                    true,
                    auth == AuthState.SIGNED_IN,
                    version,
                    auth,
                    List.copyOf(hosts),
                    detail,
                    Collections.unmodifiableMap(new LinkedHashMap<>(accounts)),
                    List.copyOf(rejectedHosts));
        }

        /**
         * The login gh uses on {@code host} ({@code ""} when not known). With the host unknown — the
         * repository not resolved yet — a single account is still the answer; several are not guessed among.
         */
        public String account(String host) {
            String h = host == null ? "" : host.strip().toLowerCase(Locale.ROOT);
            if (h.isEmpty()) {
                return accounts.size() == 1 ? accounts.values().iterator().next() : "";
            }
            return accounts.getOrDefault(h, "");
        }

        /**
         * GitHub commands can be attempted: gh is there and has an account. That includes
         * {@link AuthState#UNVERIFIED} — being offline when the probe ran must not disable the integration
         * for the session; a command that still cannot reach GitHub reports gh's own network error.
         */
        public boolean ready() {
            return found && (auth == AuthState.SIGNED_IN || auth == AuthState.UNVERIFIED);
        }

        /** gh has an account but GitHub could not be reached to check it. */
        public boolean unverified() {
            return found && auth == AuthState.UNVERIFIED;
        }

        /** Whether this gh has {@code pr checks --json} (gh {@value GhVersion#MINIMUM}+) — the CI-checks roll-up. */
        public boolean supportsChecks() {
            return GlabCli.isGlab(version) || GhVersion.supportsChecksJson(version);
        }
    }

    /**
     * Sets the {@code gh} command/path ({@link #commandTokens}); blank ⇒ resolve {@code gh} on PATH. Returns
     * whether the command actually changed — only then is the cached availability dropped (it was probed for
     * another program). Re-applying the same setting, which happens on every settings save, changes nothing.
     */
    public boolean setCommand(String configured) {
        lastConfigured = configured == null ? "" : configured.strip();
        ConfiguredCommand.onLearned(commandLearned);
        List<String> next = ConfiguredCommand.tokens(configured, forge.command());
        synchronized (probeLock) {
            if (next.equals(command)) {
                return false;
            }
            command = next;
            byHost.remove(LOCAL);
            if (LOCAL.equals(locationHost)) {
                availability = null; // re-probe with the new command
            }
            return true;
        }
    }

    /**
     * The argv prefix for a configured gh command: an existing file is one executable, whatever spaces its
     * path has; anything else is tokenized quote-aware. Public so the Doctor screen checks exactly the
     * command this service runs.
     */
    public static List<String> commandTokens(String configured) {
        return ConfiguredCommand.tokens(configured, "gh");
    }

    /** The value last given to {@link #setCommand}, set again when whether it names a file is learned. */
    private volatile String lastConfigured = "";

    /** Kept in a field: {@link ConfiguredCommand#onLearned} holds it weakly. */
    private final Consumer<String> commandLearned = raw -> {
        if (raw.equals(lastConfigured)) {
            setCommand(raw);
        }
    };

    /** The last probed availability (may be {@code null} before the first {@link #detect}). */
    public @Nullable Availability availability() {
        return availability;
    }

    /**
     * Points the service at {@code dir} (the window's repository or folder; null for none). When that is on
     * another machine than before, {@link #availability()} becomes that machine's last answer, or null until
     * it is probed. Cheap and without I/O: called on every gating pass.
     */
    public void setLocation(@Nullable Path dir) {
        String host = hostOf(dir);
        synchronized (probeLock) {
            location = dir;
            if (!host.equals(locationHost)) {
                if (availability != null) {
                    byHost.put(locationHost, availability);
                }
                locationHost = host;
                availability = byHost.get(host);
            }
        }
    }

    private static String hostOf(@Nullable Path dir) {
        return ExecTargets.runsHere(dir) ? LOCAL : ExecTargets.forPath(dir).id();
    }

    /** The gh for {@code dir}'s machine: the configured one here, the host's own (or its configured tool) there. */
    private List<String> commandFor(@Nullable Path dir) {
        if (ExecTargets.runsHere(dir)) {
            return command;
        }
        String configured = ExecTargets.remoteTool(dir, forge.command());
        return configured == null ? List.of(forge.command()) : ConfiguredCommand.tokens(configured, forge.command());
    }

    /**
     * How many user-facing {@code gh} calls are queued or running (the background probes are not counted) —
     * bind a busy indicator to {@code activeCallsProperty().greaterThan(0)}. Changes on the FX thread.
     */
    public ReadOnlyIntegerProperty activeCallsProperty() {
        return activeCalls.getReadOnlyProperty();
    }

    // --- detection -------------------------------------------------------------------------------

    /**
     * Probes {@code gh} off the FX thread ({@link #probe}) and posts an {@link Availability} on the FX thread,
     * caching it. The previous answer stays in place while the probe runs, and an inconclusive probe (gh did
     * not answer in time) never replaces it — it posts the previous answer, or {@link Availability#UNKNOWN}
     * with nothing cached, so the next command probes again. Concurrent requests share one probe, even one
     * already running: this is "what does gh say", for a caller with no answer yet. One that asks because
     * something may have changed uses {@link #redetect}.
     */
    public void detect(Consumer<Availability> onResult) {
        detect(onResult, false);
    }

    /**
     * {@link #detect}, answered by a probe that starts after this call: GitHub: Refresh, or a command that met a
     * cached "not installed / not signed in". A probe already running may have read the sign-in before the user
     * changed it — a Refresh just after {@code gh auth logout} joined one and still said "ready" — so this
     * shares only a probe that has not started, and otherwise gets the next one, which starts as soon as the
     * running one ends (and answers every request made meanwhile).
     */
    public void redetect(Consumer<Availability> onResult) {
        detect(onResult, true);
    }

    private void detect(Consumer<Availability> onResult, boolean afresh) {
        synchronized (probeLock) {
            if (shutDown) {
                return; // the window is closed: nothing is waiting for the answer
            }
            if (probeWaiters != null) {
                if (!afresh || !probeStarted) {
                    probeWaiters.add(onResult);
                } else {
                    if (nextProbeWaiters == null) {
                        nextProbeWaiters = new ArrayList<>();
                    }
                    nextProbeWaiters.add(onResult); // runDetect queues their probe when the running one ends
                }
                return;
            }
            probeWaiters = new ArrayList<>(List.of(onResult));
            probeStarted = false;
        }
        submitDetect();
    }

    /** Queues {@link #runDetect} for {@link #probeWaiters}. */
    private void submitDetect() {
        if (!submit(probes, this::runDetect)) {
            synchronized (probeLock) {
                probeWaiters = null; // shut down meanwhile: no probe will run to answer them
                nextProbeWaiters = null;
            }
        }
    }

    /**
     * {@link #redetect} unless a probe finished less than {@code age} ago — how a command that meets a cached
     * "not installed / not signed in" asks again without starting {@code gh} on every keystroke. Returns
     * whether a probe was requested ({@code onResult} is called only then).
     */
    public boolean redetectIfOlderThan(Duration age, Consumer<Availability> onResult) {
        synchronized (probeLock) {
            if (probeWaiters == null && System.nanoTime() - lastProbeNanos < age.toNanos()) {
                return false;
            }
        }
        redetect(onResult);
        return true;
    }

    private void runDetect() {
        Availability posted = Availability.UNKNOWN;
        List<Consumer<Availability>> waiters = List.of();
        synchronized (probeLock) {
            probeStarted = true; // a redetect from now on is answered by a probe of its own
        }
        try {
            while (true) {
                List<String> configured = command;
                Path at = location;
                String host = hostOf(at);
                List<String> probed = commandFor(at);
                // Another machine is asked from a directory it certainly has: a remote filesystem's root, or the
                // folder itself when it is this machine's but its tools run elsewhere. This machine from anywhere.
                Path anchor = at == null || LOCAL.equals(host) // no location is this machine
                        ? null
                        : at.getFileSystem() == FileSystems.getDefault()
                                ? at.toAbsolutePath()
                                : at.toAbsolutePath().getRoot();
                Availability fresh = probe(forge, probed, anchor, QUICK);
                synchronized (probeLock) {
                    if (configured != command) {
                        continue; // the command changed while gh ran: that answer is about another program
                    }
                    if (fresh != null) {
                        byHost.put(host, fresh);
                    }
                    if (!host.equals(locationHost)) {
                        // The window moved to another machine meanwhile: this answer is that host's, kept for
                        // when the window comes back, and the waiters get the current host's.
                        posted = availability != null ? availability : Availability.UNKNOWN;
                        break;
                    }
                    if (fresh != null) {
                        availability = fresh;
                    }
                    posted = fresh != null ? fresh : availability != null ? availability : Availability.UNKNOWN;
                    break;
                }
            }
        } finally {
            lastProbeNanos = System.nanoTime();
            boolean again;
            synchronized (probeLock) {
                if (probeWaiters != null) {
                    waiters = probeWaiters;
                }
                // Those who asked while gh ran get a probe that starts after their question.
                probeWaiters = nextProbeWaiters;
                nextProbeWaiters = null;
                probeStarted = false;
                again = probeWaiters != null;
            }
            if (again) {
                submitDetect();
            }
        }
        if (shutDown || waiters.isEmpty()) {
            return; // the window closed while gh ran: shutdown() dropped the waiters
        }
        Availability a = posted;
        List<Consumer<Availability>> notify = waiters;
        Platform.runLater(() -> {
            if (!shutDown) {
                notify.forEach(w -> w.accept(a));
            }
        });
    }

    /**
     * Runs the availability probe for {@code command} on the calling thread: {@code gh --version}, then
     * {@code gh auth status --json hosts} ({@link GhAuthStatus}), which — unlike the exit code of plain
     * {@code gh auth status} — tells "signed out" from "offline". A gh without {@code --json} there (before
     * 2.81) falls back to that exit code, where a failure can only be read as {@link AuthState#UNVERIFIED}
     * unless gh says outright that there is no login. Returns {@code null} when gh did not answer in time
     * (inconclusive: not evidence that it is missing). Never logged to the {@link CommandLog}. Public so the
     * Doctor screen reports the same answer.
     */
    public static @Nullable Availability probe(List<String> command, Duration timeout) {
        return probe(command, null, timeout);
    }

    /** {@link #probe(List, Duration)} run in {@code dir}: on the machine {@code dir} is on. */
    static @Nullable Availability probe(List<String> command, @Nullable Path dir, Duration timeout) {
        return probe(Forge.GITHUB, command, dir, timeout);
    }

    /** {@code forge}'s availability probe ({@link ForgeCli#probe}) for {@code command}, run in {@code dir}. */
    public static @Nullable Availability probe(
            Forge forge, List<String> command, @Nullable Path dir, Duration timeout) {
        return forge.cli().probe(probeCalls(forge, command, dir), timeout);
    }

    /** {@link ForgeCli.Calls} for a probe: {@code command} run silently in {@code dir}, never cancelled. */
    private static ForgeCli.Calls probeCalls(Forge forge, List<String> command, @Nullable Path dir) {
        return new ForgeCli.Calls() {
            @Override
            public @Nullable Path dir() {
                return dir;
            }

            @Override
            public ProcessRunner.Result logged(Duration timeout, String... args) {
                return silent(timeout, args);
            }

            @Override
            public ProcessRunner.Result silent(Duration timeout, String... args) {
                return ProcessRunner.run(
                        dir, timeout, argv(command, args), forge.env(), (ProcessRunner.Cancellation) null);
            }

            @Override
            public ProcessRunner.Result tail(Duration timeout, TailLines tail, String... args) {
                return silent(timeout, args);
            }

            @Override
            public ProcessRunner.Result invoke(Duration timeout, GhInvocation invocation) {
                String[] args = invocation.args().toArray(new String[0]);
                return invocation.stdin() == null
                        ? silent(timeout, args)
                        : ProcessRunner.run(dir, timeout, argv(command, args), forge.env(), invocation.stdin());
            }

            @Override
            public boolean cancelled() {
                return false;
            }
        };
    }

    /**
     * The logins {@code gh} has on {@code host}, the active one first ({@link GhAuthStatus#logins}), asked on
     * the calling thread. Empty when gh is missing, too old to say, or has no account there.
     */
    public static List<String> logins(List<String> command, String host, Duration timeout) {
        try {
            ProcessRunner.Result json =
                    run(Forge.GITHUB, command, null, timeout, null, "auth", "status", "--json", "hosts");
            return json.timedOut() ? List.of() : GhAuthStatus.logins(json.out(), host);
        } catch (RuntimeException notLaunchable) {
            return List.of();
        }
    }

    static AuthState authState(GhAuthStatus.State state) {
        return switch (state) {
            case SIGNED_IN -> AuthState.SIGNED_IN;
            case UNVERIFIED -> AuthState.UNVERIFIED;
            case SIGNED_OUT -> AuthState.SIGNED_OUT;
            case REJECTED -> AuthState.REJECTED;
        };
    }

    // --- pull requests ---------------------------------------------------------------------------

    /** Result of a PR list: {@code ok} distinguishes a failed {@code gh} call from a genuinely empty list. */
    public record PrListResult(boolean ok, List<PrListParser.PullRequest> prs, String error) {}

    /**
     * Lists pull requests for a {@link GitHubListQuery} (state, "mine", limit) with {@code gh pr list --json …};
     * a newer request supersedes (and kills) an older one. The answer holds up to
     * {@link GitHubListQuery#fetchLimit()} rows — one more than is shown — for {@link GitHubListQuery#page}.
     */
    public ProcessRunner.Cancellation listPrs(Path dir, GitHubListQuery query, Consumer<PrListResult> onResult) {
        return listPrs(dir, query, prListCall, onResult);
    }

    /**
     * {@link #listPrs} for a one-shot consumer (a picker) that must get its answer whatever the tool window
     * asks for meanwhile — and must not take the tool window's answer away either.
     */
    public ProcessRunner.Cancellation listPrsOnce(Path dir, GitHubListQuery query, Consumer<PrListResult> onResult) {
        return listPrs(dir, query, null, onResult);
    }

    private ProcessRunner.Cancellation listPrs(
            Path dir,
            GitHubListQuery query,
            @Nullable AtomicReference<ProcessRunner.Cancellation> slot,
            Consumer<PrListResult> onResult) {
        return read(slot, cancel -> cli.listPrs(calls(dir, cancel), query), onResult);
    }

    /** The fields asked of {@code gh pr view} ({@link PrViewParser}). */
    static final String PR_VIEW_FIELDS = GhCli.PR_VIEW_FIELDS;

    /** A PR's detail, or why it could not be read ({@code detail == null}). */
    public record PrViewResult(PrViewParser.@Nullable PrDetail detail, String error) {}

    /** A PR's detail ({@code gh pr view <n> --json …}); a failure posts gh's reason with no detail. */
    public ProcessRunner.Cancellation prView(Path dir, int number, Consumer<PrViewResult> onResult) {
        return prView(dir, number, false, onResult);
    }

    /** {@link #prView(Path, int, Consumer)}, the detail with {@link PrFacts} when {@code facts} (the ADE's PR pane). */
    public ProcessRunner.Cancellation prView(Path dir, int number, boolean facts, Consumer<PrViewResult> onResult) {
        return read(null, cancel -> cli.prView(calls(dir, cancel), number, facts), onResult);
    }

    /**
     * A PR's head commit as it is now ({@code gh pr view <n> --json headRefOid}), or {@code null} when it could not
     * be read. Asked again after a review's detail and diff have both arrived, to tell whether a push landed
     * between them (the diff would then not be the one of the head the detail names).
     */
    public ProcessRunner.Cancellation prHead(Path dir, int number, Consumer<@Nullable String> onResult) {
        return read(null, cancel -> cli.prHead(calls(dir, cancel), number), onResult);
    }

    /**
     * Result of a PR diff: the parsed per-file patches, or an error message. {@code truncated} means the diff
     * was larger than {@link ProcessRunner} captures (10 MB): {@code files} then holds only the files whose
     * patch arrived whole, and the review must say that it is incomplete.
     */
    public record DiffResult(boolean ok, List<PatchParser.FilePatch> files, String error, boolean truncated) {
        public DiffResult(boolean ok, List<PatchParser.FilePatch> files, String error) {
            this(ok, files, error, false);
        }
    }

    /** Fetches a PR's whole unified diff ({@code gh pr diff <n>}) and parses it off-thread into file patches. */
    public ProcessRunner.Cancellation prDiff(Path dir, int number, Consumer<DiffResult> onResult) {
        return call(downloads, true, null, cancel -> cli.prDiff(calls(dir, cancel), number), onResult);
    }

    /**
     * A diff cut off mid-stream, reduced to the files that arrived whole: everything before the last
     * {@code diff --git} header (the file after it stops wherever the capture did, and would be shown as if
     * its patch ended there).
     */
    static String wholeFileSections(String cutDiff) {
        int last = cutDiff.lastIndexOf("\ndiff --git ");
        return last < 0 ? "" : cutDiff.substring(0, last + 1);
    }

    /**
     * Result of {@link #prFiles}: the per-file patches, how many files came without one, or an error.
     * {@code truncated} means the API's answer was larger than {@link ProcessRunner} captures (10 MB):
     * {@code files} then holds only the files read before the cut, and the review must say so.
     */
    public record PrFilesResult(boolean ok, PrFilesParser.Result files, String error, boolean truncated) {
        public PrFilesResult(boolean ok, PrFilesParser.Result files, String error) {
            this(ok, files, error, false);
        }
    }

    /**
     * A PR's files from the REST API ({@code gh api repos/{owner}/{repo}/pulls/<n>/files --paginate}) — what
     * {@link #prDiff} falls back to when GitHub refuses the whole diff for its size (HTTP 406). {@code gh}
     * fills {@code {owner}/{repo}} and the host in from the working directory's repository, as it does for
     * {@code gh pr diff}, so a fork or a GitHub Enterprise host needs nothing extra and no ref is fetched
     * into the user's repository.
     */
    public ProcessRunner.Cancellation prFiles(Path dir, int number, Consumer<PrFilesResult> onResult) {
        return call(downloads, true, null, cancel -> cli.prFiles(calls(dir, cancel), number), onResult);
    }

    /** Checks out a PR branch ({@code gh pr checkout <n>}); posts the raw result for status/error reporting. */
    public void prCheckout(Path dir, int number, Consumer<ProcessRunner.Result> onResult) {
        submitCall(exec, () -> {
            runningMutations.incrementAndGet();
            ProcessRunner.Result r;
            try {
                r = cli.prCheckout(calls(dir, null), number);
            } finally {
                runningMutations.decrementAndGet();
            }
            Platform.runLater(() -> onResult.accept(r));
        });
    }

    /**
     * A repository {@link #createPrivateRepo} made.
     *
     * @param url what to hand git as the remote, or blank when it failed
     * @param error gh's message when it failed
     */
    public record CreatedRepo(boolean ok, String url, String error) {}

    /**
     * Creates a private repository called {@code name} under the signed-in account
     * ({@code gh repo create <name> --private}) and posts the URL git should use for it: the SSH form when
     * the user's {@code gh} is set to the ssh protocol, the HTTPS one otherwise.
     */
    public void createPrivateRepo(String name, String description, Consumer<CreatedRepo> onResult) {
        submitCall(exec, () -> {
            ProcessRunner.Result created = gh(null, NETWORK, null, createRepoArgs(name, description));
            CreatedRepo repo;
            if (created.ok()) {
                ProcessRunner.Result protocol = ghSilent(null, QUICK, null, "config", "get", "git_protocol");
                String url = remoteUrl(created.out(), protocol.ok() ? protocol.out() : "");
                repo = url.isEmpty() ? new CreatedRepo(false, "", created.message()) : new CreatedRepo(true, url, "");
            } else {
                repo = new CreatedRepo(false, "", created.message());
            }
            Platform.runLater(() -> onResult.accept(repo));
        });
    }

    /**
     * Whether {@code name} may be given to {@code gh repo create} as a repository name: letters, digits,
     * {@code .}, {@code _} and {@code -}, not starting with {@code -} (it would read as an option) or {@code .},
     * and not {@code .} or {@code ..}. Pure.
     */
    public static boolean validRepositoryName(String name) {
        return name != null && name.matches("[A-Za-z0-9._-]{1,100}") && !name.startsWith("-") && !name.startsWith(".");
    }

    /**
     * The {@code gh repo create} arguments: the flags, then {@code --}, then the name — a name that starts with
     * {@code -} is a name, never an option. Pure.
     */
    static String[] createRepoArgs(String name, String description) {
        return new String[] {"repo", "create", "--private", "--description", description, "--", name};
    }

    private static final Pattern REPO_WEB_URL =
            Pattern.compile("https://([A-Za-z0-9.-]+)/([A-Za-z0-9._-]+)/([A-Za-z0-9._-]+?)(?:\\.git)?/?\\s*$");

    /**
     * The git remote for the repository whose web address {@code gh repo create} printed (the last line of
     * {@code output}): {@code git@host:owner/name.git} for the {@code ssh} protocol, else
     * {@code https://host/owner/name.git}. Blank when no address is found. Pure.
     */
    static String remoteUrl(String output, String protocol) {
        if (output == null) {
            return "";
        }
        for (String line : output.strip().split("\\R")) {
            Matcher m = REPO_WEB_URL.matcher(line.strip());
            if (m.find()) {
                String path = m.group(2) + "/" + m.group(3) + ".git";
                return protocol != null && protocol.strip().equalsIgnoreCase("ssh")
                        ? "git@" + m.group(1) + ":" + path
                        : "https://" + m.group(1) + "/" + path;
            }
        }
        return "";
    }

    /**
     * Creates a pull request (merge request) from the create form ({@link ForgeCli#prCreate}); posts the raw result
     * (the created request's URL is on stdout). The body goes to the client's standard input.
     */
    public void prCreate(Path dir, PrCreateArgs.Request request, Consumer<ProcessRunner.Result> onResult) {
        mutation(dir, onResult, c -> cli.prCreate(c, request));
    }

    /**
     * Submits a top-level review with its line comments ({@link ForgeCli#prReview}); posts the raw result. The body
     * goes on standard input.
     */
    public void prReview(Path dir, PrReviewArgs.Request request, Consumer<ProcessRunner.Result> onResult) {
        mutation(dir, onResult, c -> cli.prReview(c, request));
    }

    /**
     * A pull request's review threads: read, replied to, resolved ({@link ForgeReview}); posts the raw result. A
     * reply's body goes on standard input.
     */
    public void prThreads(Path dir, GhInvocation invocation, Consumer<ProcessRunner.Result> onResult) {
        mutation(dir, onResult, c -> cli.threads(c, invocation));
    }

    /**
     * The current branch's pull request and its checks.
     *
     * @param ok whether the branch has a pull request ({@code false}: none, or {@code gh} failed)
     * @param pr the pull request ({@code null} when {@code !ok})
     * @param runs its check runs, with names and links; empty when it has none
     * @param error why {@code gh} could not tell ({@code ""} when it could): a failed lookup is not "no pull
     *     request", and is neither cached nor shown as one
     */
    public record BranchChecks(
            boolean ok, PrViewParser.@Nullable PrDetail pr, List<ChecksParser.CheckRun> runs, String error) {
        public static final BranchChecks NONE = new BranchChecks(false, null, List.of(), "");

        public BranchChecks(boolean ok, PrViewParser.@Nullable PrDetail pr, List<ChecksParser.CheckRun> runs) {
            this(ok, pr, runs, "");
        }

        /** {@code gh} failed (offline, rate limit, a refused token, single sign-on): {@code reason} says why. */
        public static BranchChecks failed(String reason) {
            String r = reason == null || reason.isBlank() ? "gh failed" : reason.strip();
            return new BranchChecks(false, null, List.of(), r);
        }

        /** Whether the lookup itself failed (rather than the branch having no pull request). */
        public boolean failed() {
            return !error.isEmpty();
        }
    }

    /** Whether {@code gh pr view}'s error says the branch has no pull request (rather than that gh failed). Pure. */
    static boolean noPullRequest(String error) {
        String e = error == null ? "" : error.toLowerCase(Locale.ROOT);
        return e.contains("no pull requests found") || e.contains("no open pull requests");
    }

    /** Whether {@code gh pr checks}' error says the pull request has no checks (rather than that gh failed). Pure. */
    static boolean noChecks(String error) {
        String e = error == null ? "" : error.toLowerCase(Locale.ROOT);
        return e.contains("no checks reported");
    }

    /**
     * Which pull request the checked-out branch belongs to ({@code gh pr view}, no number) and that pull
     * request's checks ({@code gh pr checks <n> --json …}, gh 2.50+ — the caller asks
     * {@link Availability#supportsChecks()} first). A branch without a pull request costs the one
     * {@code gh pr view} call. The JSON is parsed whatever the exit code: {@code gh pr checks} exits 1
     * (failing) / 8 (pending) with it still on stdout.
     *
     * <p>This is what the status bar polls, so it is a background call in every respect: it runs on the
     * lookup lane (never ahead of, or behind, a list the user asked for), is not counted in
     * {@link #activeCallsProperty()}, is not written to the {@link CommandLog} (a poll every few minutes
     * would bury the commands the user ran), and a newer request kills an older one still running.
     */
    public ProcessRunner.Cancellation branchChecks(Path dir, Consumer<BranchChecks> onResult) {
        return branchChecks(dir, false, onResult);
    }

    /**
     * {@link #branchChecks(Path, Consumer)}, the detail with {@link PrFacts} when {@code facts}: the ADE's PR pane
     * shows them; the status bar's poll does not ask, as the merge state makes the read slower.
     */
    public ProcessRunner.Cancellation branchChecks(Path dir, boolean facts, Consumer<BranchChecks> onResult) {
        return call(lookups, false, branchChecksCall, cancel -> cli.branchChecks(calls(dir, cancel), facts), onResult);
    }

    /**
     * One Auto-fix poll of pull request {@code number} in {@code dir} ({@link ForgeCli#prWatch}), answered on the FX
     * thread. A background call like {@link #branchChecks}: on the lookup lane, not counted, not written to the
     * transcript. Unlike it, a newer poll does not cancel an older one, since each watched pull request polls on its
     * own. On GitHub's primary rate limit the answer carries the reset time ({@link ForgeCli#rateLimitReset}), read
     * in the same task.
     */
    public ProcessRunner.Cancellation prWatch(
            Path dir, @Nullable String prUrl, int number, PrWatchMemo memo, Consumer<PrWatchAnswer> onResult) {
        return call(
                lookups,
                false,
                null,
                cancel -> {
                    ForgeCli.Calls c = calls(dir, cancel);
                    PrWatchAnswer a = cli.prWatch(c, prUrl, number, memo);
                    return a.outcome() == PrWatchAnswer.Outcome.PRIMARY_LIMIT
                            ? a.withReset(cli.rateLimitReset(c, prUrl))
                            : a;
                },
                onResult);
    }

    // --- issues ----------------------------------------------------------------------------------

    /** Result of an issue list. */
    public record IssueListResult(boolean ok, List<IssueListParser.Issue> issues, String error) {}

    /**
     * Lists issues for a {@link GitHubListQuery} ({@code gh issue list --json …}); a newer request supersedes
     * an older one. See {@link #listPrs(Path, GitHubListQuery, Consumer)}.
     */
    public ProcessRunner.Cancellation listIssues(Path dir, GitHubListQuery query, Consumer<IssueListResult> onResult) {
        return read(issueListCall, cancel -> cli.listIssues(calls(dir, cancel), query), onResult);
    }

    /**
     * Result of reading one issue: {@code issue} null when it could not be read ({@code error} says why, as the client
     * did).
     */
    public record IssueViewResult(IssueViewParser.@Nullable IssueDetail issue, String error) {
        public boolean ok() {
            return issue != null;
        }
    }

    /** Reads issue {@code number} with its text ({@code gh issue view}); a one-shot read no other call supersedes. */
    public ProcessRunner.Cancellation viewIssue(Path dir, int number, Consumer<IssueViewResult> onResult) {
        return read(null, cancel -> cli.issueView(calls(dir, cancel), number), onResult);
    }

    // --- workflow runs (GitHub Actions) ----------------------------------------------------------

    /** Result of a run list: {@code ok} distinguishes a failed {@code gh} call from a genuinely empty list. */
    public record RunListResult(boolean ok, List<RunListParser.WorkflowRun> runs, String error) {}

    /**
     * Lists recent workflow runs for a {@link GitHubListQuery} (only its limit applies to runs) with
     * {@code gh run list --json …}; superseding like {@link #listPrs(Path, GitHubListQuery, Consumer)}.
     */
    public ProcessRunner.Cancellation listRuns(Path dir, GitHubListQuery query, Consumer<RunListResult> onResult) {
        return listRuns(dir, query, runListCall, onResult);
    }

    /** {@link #listRuns(Path, GitHubListQuery, Consumer)} for a one-shot consumer (a picker); see {@link #listPrsOnce}. */
    public ProcessRunner.Cancellation listRunsOnce(Path dir, GitHubListQuery query, Consumer<RunListResult> onResult) {
        return listRuns(dir, query, null, onResult);
    }

    private ProcessRunner.Cancellation listRuns(
            Path dir,
            GitHubListQuery query,
            @Nullable AtomicReference<ProcessRunner.Cancellation> slot,
            Consumer<RunListResult> onResult) {
        return read(slot, cancel -> cli.listRuns(calls(dir, cancel), query), onResult);
    }

    /** How many trailing log lines are kept — the failure tail is what matters, and this keeps the FX thread
     *  from ever receiving megabytes of text (the console trims to its own char cap anyway). */
    static final int MAX_LOG_LINES = 3000;

    /** A run's failure log: the (tail-capped) lines, and whether earlier output was dropped. */
    public record RunLogResult(boolean ok, List<String> lines, boolean truncated, String error) {}

    /**
     * Fetches a failed run's log ({@code gh run view <id> --log-failed}): gh downloads the completed run's
     * log archive and prints it. The <em>last</em> {@link #MAX_LOG_LINES} lines are kept as they stream past
     * ({@link TailLines}), whatever the log's size — the failure is at the end, beyond what a capture of the
     * first megabytes holds. Cancelling the returned handle kills {@code gh} (the console's Stop).
     */
    public ProcessRunner.Cancellation runFailedLog(Path dir, long id, Consumer<RunLogResult> onResult) {
        return call(
                logs,
                true,
                null,
                cancel -> cli.runFailedLog(calls(dir, cancel), id, new TailLines(MAX_LOG_LINES)),
                onResult);
    }

    /** A run's jobs, or why they could not be listed. */
    public record JobsResult(boolean ok, List<RunJobsParser.Job> jobs, String error) {}

    /** A run's artifacts, or why they could not be listed. */
    public record ArtifactsResult(boolean ok, List<RunJobsParser.Artifact> artifacts, String error) {}

    /** Whether this forge's runs can be drilled into: jobs, a job's log, artifacts. */
    public boolean supportsRunJobs() {
        return cli.supportsRunJobs();
    }

    /** Whether a job's log is there only once its whole run has completed ({@link ForgeCli#jobLogOnlyOnceRunEnds}). */
    public boolean jobLogOnlyOnceRunEnds() {
        return cli.jobLogOnlyOnceRunEnds();
    }

    /** Whether an artifact is saved where the client runs ({@link ForgeCli#artifactSavedWhereClientRuns}). */
    public boolean artifactSavedWhereClientRuns() {
        return cli.artifactSavedWhereClientRuns();
    }

    /** Lists run {@code id}'s jobs ({@code gh run view <id> --json jobs}). */
    public ProcessRunner.Cancellation runJobs(Path dir, long id, Consumer<JobsResult> onResult) {
        return read(null, cancel -> cli.runJobs(calls(dir, cancel), id), onResult);
    }

    /**
     * Fetches one job's whole log ({@code gh run view --job <id> --log}), its last {@link #MAX_LOG_LINES} lines kept
     * as in {@link #runFailedLog}; cancelling the handle kills {@code gh}.
     */
    public ProcessRunner.Cancellation jobLog(Path dir, long jobId, Consumer<RunLogResult> onResult) {
        return call(
                logs,
                true,
                null,
                cancel -> cli.jobLog(calls(dir, cancel), jobId, new TailLines(MAX_LOG_LINES)),
                onResult);
    }

    /** Lists the artifacts run {@code id} uploaded. */
    public ProcessRunner.Cancellation runArtifacts(Path dir, long id, Consumer<ArtifactsResult> onResult) {
        return read(null, cancel -> cli.runArtifacts(calls(dir, cancel), id), onResult);
    }

    /**
     * Downloads run {@code id}'s {@code artifact} into {@code into}, unpacked ({@code gh run download}; a GitLab job's
     * archive through {@code glab api}); posts the result.
     */
    public void downloadArtifact(
            Path dir, long id, RunJobsParser.Artifact artifact, Path into, Consumer<ProcessRunner.Result> onResult) {
        run(dir, onResult, c -> cli.downloadArtifact(c, id, artifact, into));
    }

    /** Re-runs a workflow run ({@code gh run rerun <id> [--failed]}); posts the raw result. */
    public void runRerun(Path dir, long id, boolean failedOnly, Consumer<ProcessRunner.Result> onResult) {
        run(dir, onResult, c -> cli.runRerun(c, id, failedOnly));
    }

    /** Cancels an in-flight workflow run ({@code gh run cancel <id>}); posts the raw result. */
    public void runCancel(Path dir, long id, Consumer<ProcessRunner.Result> onResult) {
        run(dir, onResult, c -> cli.runCancel(c, id));
    }

    // --- notifications (GitHub's) ------------------------------------------------------------------

    /**
     * A repository's notifications, or why they could not be listed.
     *
     * @param more whether the last page read was full, so that there may be more of them
     */
    public record NotificationListResult(
            boolean ok, List<NotificationListParser.Notification> notifications, boolean more, String error) {}

    /** Whether this forge's notifications can be listed here: GitHub's. */
    public boolean supportsNotifications() {
        return cli.supportsNotifications();
    }

    /**
     * Lists the repository's notifications, the unread ones or {@code all}, {@code limit} of them at least when there
     * are that many; a newer request supersedes an older one, as a list of pull requests does.
     */
    public ProcessRunner.Cancellation listNotifications(
            Path dir, boolean all, int limit, Consumer<NotificationListResult> onResult) {
        return read(notificationListCall, cancel -> cli.listNotifications(calls(dir, cancel), all, limit), onResult);
    }

    /** Marks notification thread {@code threadId} read; posts the raw result. */
    public void markNotificationRead(Path dir, String threadId, Consumer<ProcessRunner.Result> onResult) {
        run(dir, onResult, c -> cli.markNotificationRead(c, threadId));
    }

    /** Marks the repository's notifications up to {@code lastReadAt} read; posts the raw result. */
    public void markAllNotificationsRead(Path dir, String lastReadAt, Consumer<ProcessRunner.Result> onResult) {
        run(dir, onResult, c -> cli.markAllNotificationsRead(c, lastReadAt));
    }

    // --- availability probe (does the repo have anything to review?) -----------------------------

    /** Whether a repository has anything for the tool window to show — or that it could not be found out. */
    public enum Activity {
        YES,
        NONE,
        /** {@code gh} could not answer (offline, rate-limited, not a repository it knows): not a "no". */
        UNKNOWN,
        /**
         * GitHub refused the token for this repository's organization (SAML single sign-on not authorized):
         * asking again changes nothing until the user authorizes it, so this is not retried.
         */
        DENIED
    }

    /**
     * Whether {@code gh}'s error says GitHub refused access for single sign-on (the token is not authorized for
     * the organization) — retrying cannot help. Pure.
     */
    static boolean ssoRefused(String error) {
        String e = error == null ? "" : error.toLowerCase(Locale.ROOT);
        return e.contains("saml") || e.contains("single sign-on");
    }

    /**
     * Whether the repo has at least one open PR, open issue, <em>or</em> workflow run — a cheap one-item probe
     * of each, used to decide whether to show the GitHub tool-window stripe. Runs are included (checked last,
     * so most repos never pay for it) because a trunk-based repo with no open PRs/issues but a red CI run is
     * exactly the case the Runs tab exists for — hiding the stripe there would bury it.
     *
     * <p>A failed pull-request probe is {@link Activity#UNKNOWN} — every GitHub repository can list its pull
     * requests, so that failing means gh could not reach or resolve the repository, and the caller must not
     * cache it as "nothing here". (Issues or Actions can be switched off per repository, so <em>their</em>
     * probes failing only means there are none.) Runs on the probe lane with a short timeout.
     */
    public void openActivity(Path dir, Consumer<Activity> onResult) {
        submit(probes, () -> {
            Activity activity = probeActivity(dir);
            Platform.runLater(() -> onResult.accept(activity));
        });
    }

    /** {@link #openActivity} as a yes/no, for a caller that has no use for "could not check" (it reads as no). */
    public void hasOpenActivity(Path dir, Consumer<Boolean> onResult) {
        openActivity(dir, activity -> onResult.accept(activity == Activity.YES));
    }

    private Activity probeActivity(Path dir) {
        return cli.activity(silentCalls(dir));
    }

    // --- the resolved repository, and what the create-PR form needs to know ----------------------

    /**
     * The repository {@code gh} resolves for {@code dir} ({@code gh repo view --json nameWithOwner,…}), or
     * {@code null} when it cannot tell. With a fork's {@code origin} and an {@code upstream} remote this is
     * the upstream repository — the one every list and run action of the tool window then addresses.
     */
    public ProcessRunner.Cancellation repoInfo(Path dir, Consumer<RepoViewParser.@Nullable RepoInfo> onResult) {
        // Asked for by the tool window itself, once per repository: a background lookup (see branchChecks).
        return this.<RepoViewParser.@Nullable RepoInfo>call(
                lookups, false, null, cancel -> repoInfoNow(dir, cancel, false), onResult);
    }

    private RepoViewParser.@Nullable RepoInfo repoInfoNow(Path dir, ProcessRunner.Cancellation cancel, boolean logged) {
        return cli.repoInfo(calls(dir, cancel), logged);
    }

    /**
     * What is looked up before the create-PR form opens.
     *
     * @param repo the resolved repository with its default branch, or {@code null} when unknown
     * @param existing the checked-out branch's pull request, or {@code null} when it has none
     * @param template the repository's pull-request template, {@code ""} when it has none
     */
    public record CreateContext(
            RepoViewParser.@Nullable RepoInfo repo, PrViewParser.@Nullable PrDetail existing, String template) {}

    /**
     * Gathers the {@link CreateContext} for the repository at {@code root} ({@code gh} runs in {@code dir}).
     * The user is waiting for a form, so this is a counted, logged call — but on the lookup lane: two small
     * metadata queries must not wait behind a diff or a CI log still downloading on the read lane.
     */
    public ProcessRunner.Cancellation prCreateContext(Path dir, Path root, Consumer<CreateContext> onResult) {
        return call(
                lookups,
                true,
                null,
                cancel -> new CreateContext(
                        repoInfoNow(dir, cancel, true),
                        cli.currentBranchPr(calls(dir, cancel), true),
                        forge == Forge.GITLAB ? PrDraft.gitlabTemplate(root) : PrDraft.template(root)),
                onResult);
    }

    // --- open on github --------------------------------------------------------------------------

    /**
     * Resolves the canonical GitHub URL for {@code repoRel} at {@code line} on {@code branch} via
     * {@code gh browse --no-browser --branch <branch> -- <rel>:<line>} (which prints the URL to stdout).
     * Routing through gh gets GHES hosts, renamed default branches, and permalink escaping right for free.
     */
    public void browse(Path dir, String repoRelWithLine, String branch, Consumer<ProcessRunner.Result> onResult) {
        read(null, cancel -> cli.browse(calls(dir, cancel), repoRelWithLine, branch), onResult);
    }

    /**
     * The {@code gh browse} sub-args: every flag first, then {@code --}, then the path — a file whose name
     * starts with {@code -} is a path, not an option. Pure.
     */
    static List<String> browseArgs(String repoRelWithLine, String branch) {
        List<String> args = new ArrayList<>(List.of("browse", "--no-browser"));
        if (branch != null && !branch.isBlank()) {
            args.add("--branch");
            args.add(branch);
        }
        args.add("--");
        args.add(repoRelWithLine);
        return args;
    }

    // --- internals -------------------------------------------------------------------------------

    /**
     * Queues {@code task} on {@code lane}; {@code false} when it was dropped. After {@link #shutdown()} it is
     * dropped: a Git refresh that lands while the window closes may still ask for a probe, and that must not
     * throw on the FX thread.
     */
    private static boolean submit(ThreadPoolExecutor lane, Runnable task) {
        try {
            lane.execute(task);
            return true;
        } catch (RejectedExecutionException closed) {
            return false; // the window is closing — nothing is waiting for the answer
        }
    }

    /** {@link #submit} for a user-facing call: counted in {@link #activeCallsProperty()} until it has run. */
    private void submitCall(ThreadPoolExecutor lane, Runnable task) {
        pendingCalls.incrementAndGet();
        boolean queued = submit(lane, () -> {
            try {
                task.run();
            } finally {
                pendingCalls.decrementAndGet();
                publishActiveCalls();
            }
        });
        if (!queued) {
            pendingCalls.decrementAndGet();
        }
        publishActiveCalls();
    }

    private void publishActiveCalls() {
        try {
            Platform.runLater(() -> activeCalls.set(pendingCalls.get()));
        } catch (IllegalStateException noToolkit) {
            // no FX runtime (a plain unit test): nothing is bound to the property
        }
    }

    /**
     * Queues a read on the read lane and returns its handle. {@code work} gets the handle to pass to
     * {@link #gh}; its result is posted to {@code onResult} on the FX thread <em>unless the handle was
     * cancelled</em> — by the caller, or because a newer request took {@code slot} (a refreshing list's
     * "request in flight"; {@code null} for a one-shot read).
     */
    private <T extends @Nullable Object> ProcessRunner.Cancellation read(
            @Nullable AtomicReference<ProcessRunner.Cancellation> slot,
            Function<ProcessRunner.Cancellation, T> work,
            Consumer<T> onResult) {
        return call(reads, true, slot, work, onResult);
    }

    /**
     * {@link #read} on a given {@code lane}; {@code counted} says whether the call shows in
     * {@link #activeCallsProperty()} (a user's call does, a background poll does not).
     */
    private <T extends @Nullable Object> ProcessRunner.Cancellation call(
            ThreadPoolExecutor lane,
            boolean counted,
            @Nullable AtomicReference<ProcessRunner.Cancellation> slot,
            Function<ProcessRunner.Cancellation, T> work,
            Consumer<T> onResult) {
        ProcessRunner.Cancellation cancel = new ProcessRunner.Cancellation();
        if (slot != null) {
            ProcessRunner.Cancellation superseded = slot.getAndSet(cancel);
            if (superseded != null) {
                superseded.cancel();
            }
        }
        Runnable task = () -> {
            T result = work.apply(cancel);
            Platform.runLater(() -> {
                if (!cancel.cancelled()) {
                    onResult.accept(result);
                }
            });
        };
        if (counted) {
            submitCall(lane, task);
        } else {
            submit(lane, task);
        }
        return cancel;
    }

    /** Runs {@code work} on the mutation lane and posts its result. */
    private void run(
            Path dir, Consumer<ProcessRunner.Result> onResult, Function<ForgeCli.Calls, ProcessRunner.Result> work) {
        submitCall(exec, () -> {
            ProcessRunner.Result r = work.apply(calls(dir, null));
            Platform.runLater(() -> onResult.accept(r));
        });
    }

    /**
     * {@link #run(Path, Consumer, Function)} for a review, a reply, a resolve or a viewed mark: closing the window
     * lets it finish rather than kill the client halfway ({@link #shutdown}), as a checkout is.
     */
    private void mutation(
            Path dir, Consumer<ProcessRunner.Result> onResult, Function<ForgeCli.Calls, ProcessRunner.Result> work) {
        submitCall(exec, () -> {
            runningMutations.incrementAndGet();
            ProcessRunner.Result r;
            try {
                r = work.apply(calls(dir, null));
            } finally {
                runningMutations.decrementAndGet();
            }
            Platform.runLater(() -> onResult.accept(r));
        });
    }

    /** The {@link ForgeCli.Calls} of one call in {@code dir}: logged to the transcript unless asked otherwise. */
    private ForgeCli.Calls calls(@Nullable Path dir, ProcessRunner.@Nullable Cancellation cancel) {
        return new ForgeCli.Calls() {
            @Override
            public @Nullable Path dir() {
                return dir;
            }

            @Override
            public ProcessRunner.Result logged(Duration timeout, String... args) {
                return gh(dir, timeout, cancel, args);
            }

            @Override
            public ProcessRunner.Result silent(Duration timeout, String... args) {
                return ghSilent(dir, timeout, cancel, args);
            }

            @Override
            public ProcessRunner.Result tail(Duration timeout, TailLines tail, String... args) {
                return ghTail(dir, timeout, cancel == null ? new ProcessRunner.Cancellation() : cancel, tail, args);
            }

            @Override
            public ProcessRunner.Result invoke(Duration timeout, GhInvocation invocation) {
                String[] args = invocation.args().toArray(new String[0]);
                if (cancel != null && cancel.cancelled()) {
                    return new ProcessRunner.Result(-1, "", ProcessRunner.CANCELLED);
                }
                long startNanos = System.nanoTime();
                ProcessRunner.Result r = invocation.stdin() == null
                        ? ghSilent(dir, timeout, cancel, args)
                        : ProcessRunner.run(dir, timeout, argv(commandFor(dir), args), forge.env(), invocation.stdin());
                record(r, r.out(), startNanos, dir, args);
                return r;
            }

            @Override
            public ProcessRunner.Result toFile(Duration timeout, Path to, String... args) {
                if (cancel != null && cancel.cancelled()) {
                    return new ProcessRunner.Result(-1, "", ProcessRunner.CANCELLED);
                }
                long startNanos = System.nanoTime();
                ProcessRunner.Result r;
                try (java.io.OutputStream out = java.nio.file.Files.newOutputStream(to)) {
                    r = ProcessRunner.runToStream(dir, timeout, argv(commandFor(dir), args), forge.env(), out, cancel);
                } catch (java.io.IOException e) {
                    r = new ProcessRunner.Result(-1, "", "could not write " + to + ": " + e.getMessage());
                }
                record(r, "", startNanos, dir, args); // the log gets the command, not the bytes
                return r;
            }

            @Override
            public boolean cancelled() {
                return cancel != null && cancel.cancelled();
            }
        };
    }

    /** {@link #calls} that write nothing to the transcript (the activity probe). */
    private ForgeCli.Calls silentCalls(Path dir) {
        ForgeCli.Calls inner = calls(dir, null);
        return new ForgeCli.Calls() {
            @Override
            public @Nullable Path dir() {
                return dir;
            }

            @Override
            public ProcessRunner.Result logged(Duration timeout, String... args) {
                return inner.silent(timeout, args);
            }

            @Override
            public ProcessRunner.Result silent(Duration timeout, String... args) {
                return inner.silent(timeout, args);
            }

            @Override
            public ProcessRunner.Result tail(Duration timeout, TailLines tail, String... args) {
                return inner.silent(timeout, args);
            }

            @Override
            public ProcessRunner.Result invoke(Duration timeout, GhInvocation invocation) {
                return inner.invoke(timeout, invocation);
            }

            @Override
            public boolean cancelled() {
                return false;
            }
        };
    }

    /**
     * Resolves the SSH host aliases of {@code remoteUrls} ({@code git@github-work:o/r.git} → {@code
     * git@github.com:o/r.git}, {@code ssh.github.com} → {@code github.com}) off the FX thread and posts the
     * resolved URLs on it, in the same order. HTTPS URLs come back as they are. {@code ssh -G} runs on the
     * machine {@code dir} (the repository) is on — a remote project's own ssh config is the one its git uses.
     */
    public void resolveRemoteHosts(@Nullable Path dir, List<String> remoteUrls, Consumer<List<String>> onResult) {
        List<String> urls = List.copyOf(remoteUrls);
        submit(ssh, () -> {
            List<String> resolved =
                    urls.stream().map(url -> SshHosts.resolveUrl(dir, url)).toList();
            Platform.runLater(() -> onResult.accept(resolved));
        });
    }

    /**
     * Installs the sink that receives every {@code gh} command the user's actions cause. Unlike git there is
     * no polling here, so everything is logged except the two availability probes ({@link #detect} and the
     * tool-window {@link #openActivity} gate), which run with no user intent behind them.
     */
    public void setCommandLog(CommandLog log) {
        this.commandLog = log == null ? CommandLog.none() : log;
    }

    /** Runs {@code gh} and reports it to the {@link CommandLog}; {@code cancel} (may be null) kills it. */
    private ProcessRunner.Result gh(
            @Nullable Path dir, Duration timeout, ProcessRunner.@Nullable Cancellation cancel, String... args) {
        long startNanos = System.nanoTime();
        ProcessRunner.Result r = ghSilent(dir, timeout, cancel, args);
        record(r, r.out(), startNanos, dir, args);
        return r;
    }

    /**
     * {@link #gh} for output of any size: each line goes to {@code tail} as it is written, so what is kept
     * is the end of the output rather than the first megabytes of it. (Run through the live runner, which
     * leaves the locale alone — this output is shown, not parsed.)
     */
    private ProcessRunner.Result ghTail(
            @Nullable Path dir, Duration timeout, ProcessRunner.Cancellation cancel, TailLines tail, String... args) {
        long startNanos = System.nanoTime();
        ProcessRunner.Result r;
        if (cancel.cancelled()) {
            r = new ProcessRunner.Result(-1, "", ProcessRunner.CANCELLED);
        } else {
            r = ProcessRunner.runLiveInUserLocale(
                    dir,
                    timeout,
                    argv(commandFor(dir), args),
                    forge.env(),
                    (line, transientLine) -> {
                        if (!transientLine) {
                            tail.add(line);
                        }
                    },
                    cancel);
        }
        // The console shows the log itself; the command log gets the command and its outcome, not megabytes.
        record(r, "", startNanos, dir, args);
        return r;
    }

    /** Logs what ran: the {@code gh} of the machine {@code dir} is on — a remote host's own, not this one's. */
    private void record(ProcessRunner.Result r, String out, long startNanos, @Nullable Path dir, String... args) {
        commandLog.record(new CommandLog.Entry(
                loggedArgv(
                        commandFor(dir),
                        ExecTargets.runsHere(dir)
                                ? ""
                                : ExecTargets.forPath(dir).id(),
                        args),
                r.exit(),
                out,
                r.err(),
                (System.nanoTime() - startNanos) / 1_000_000L));
    }

    /**
     * The command line the log shows: {@code command} and {@code args}, and for a call that ran on another
     * machine ({@code host} non-blank) a first word naming it, so the log does not pass a remote run off as a
     * local one. Pure.
     */
    static List<String> loggedArgv(List<String> command, String host, String... args) {
        List<String> cmd = argv(command, args);
        if (host != null && !host.isBlank()) {
            cmd.add(0, "[" + host + "]");
        }
        return cmd;
    }

    /**
     * The raw invocation, used directly by the availability probes so they never reach the console. A call
     * whose handle was cancelled while it waited in the queue is not started at all.
     */
    private ProcessRunner.Result ghSilent(
            @Nullable Path dir, Duration timeout, ProcessRunner.@Nullable Cancellation cancel, String... args) {
        if (cancel != null && cancel.cancelled()) {
            return new ProcessRunner.Result(-1, "", ProcessRunner.CANCELLED);
        }
        return run(forge, commandFor(dir), dir, timeout, cancel, args);
    }

    private static ProcessRunner.Result run(
            Forge forge,
            List<String> command,
            @Nullable Path dir,
            Duration timeout,
            ProcessRunner.@Nullable Cancellation cancel,
            String... args) {
        return ProcessRunner.run(dir, timeout, argv(command, args), forge.env(), cancel);
    }

    private static List<String> argv(List<String> command, String... args) {
        List<String> cmd = new ArrayList<>(command);
        cmd.addAll(List.of(args));
        return cmd;
    }

    static String firstLine(String s) {
        if (s == null) {
            return "";
        }
        int nl = s.indexOf('\n');
        return (nl >= 0 ? s.substring(0, nl) : s).strip();
    }

    /**
     * Stops the service on window close. Queued work is dropped and a running read is interrupted, but a
     * {@code gh pr checkout} already running is left to finish — interrupting it kills {@code gh} and its
     * {@code git} child halfway through the branch switch (the same rule as {@code GitService.shutdown()}).
     */
    public void shutdown() {
        shutDown = true;
        synchronized (probeLock) {
            probeWaiters = null; // a probe still running holds the service, not the window
            nextProbeWaiters = null;
        }
        // ...nor through the console it logged to: the window's sink held the window for as long as a probe or a
        // read still ran after it closed (up to the probe's 10 s timeout, longer on a slow runner).
        commandLog = CommandLog.none();
        reads.shutdownNow();
        downloads.shutdownNow();
        logs.shutdownNow();
        ssh.shutdownNow();
        probes.shutdownNow();
        lookups.shutdownNow();
        if (runningMutations.get() > 0) {
            exec.shutdown();
            exec.getQueue().clear();
        } else {
            exec.shutdownNow();
        }
    }
}
