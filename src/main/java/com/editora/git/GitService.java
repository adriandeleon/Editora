package com.editora.git;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Platform;

import com.editora.base.Os;
import com.editora.io.AtomicFileWrite;
import com.editora.perf.Looked;
import com.editora.process.CommandLog;
import com.editora.process.ConfiguredCommand;
import com.editora.process.ExecTarget;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRunner;
import com.editora.process.TargetCache;
import org.jspecify.annotations.Nullable;

/**
 * The native-{@code git} facade. Every Git command shells out via {@link ProcessRunner} on a daemon
 * executor thread (the {@code highlightExecutor} idiom) and posts results back on the JavaFX thread, so the
 * UI thread is never blocked. Git's presence is detected once and cached (its absence only for a while); repo
 * roots are cached per directory and revalidated against the {@code .git} entries on the way up. When Git is absent or a path isn't in a work tree, callers get {@link RepoState#NONE} /
 * {@link GitStatus#NOT_A_REPO} and keep the Git UI hidden.
 *
 * <p>Two kinds of command are kept apart on purpose:
 *
 * <ul>
 *   <li><b>Background reads</b> — everything Editora runs on its own initiative (status and the gutter
 *       diff on each tab activation, log, blame, blob and ref lookups). They go through {@link #git} with
 *       the {@link GitSafety} overrides, so a repository's own configuration cannot make merely opening a
 *       file execute a program, and they keep a short kill timer.
 *   <li><b>User commands</b> — commit, checkout, reset, stash, fetch/pull/push and the like, through
 *       {@link #gitLogged}. They are the user's git exactly as configured (hooks included), are reported
 *       to the {@link CommandLog}, get long ceilings because killing one mid-update corrupts the working
 *       tree, and are left to finish if the window closes while one is running.
 * </ul>
 *
 * <p>Reads and local mutations share one serial lane; network commands have their own, so a slow remote
 * does not hold up status, and so do the Git Log's reads, so a slow history search does not either. Working-tree mutations are additionally serialised across both, and user commands
 * keep the order they were requested in: a fetch, pull or push is handed to the network lane only once the
 * local lane has reached it (so a push never overtakes the commit clicked just before it), and a local
 * mutation that finds a pull in the working tree waits behind it on the network lane instead of blocking
 * the reads.
 *
 * <p>Scope: status, gutter diff, staging, commit, branch switch/create, fetch/pull/push, the diff
 * viewer (blob {@link #showBlob}/{@link #log}), commit history ({@link #commitFiles}), inline blame
 * ({@link #blame}), and stash ({@link #stashList} + the mutation runners).
 */
public final class GitService {

    /** Combined refresh payload: the repo root, its status, the active file's gutter change map, a
     *  per-line hunk-text map (for the change-bar hover tooltip), git's reason when it refuses to work in the
     *  folder, and the multi-step operation (merge, rebase, …) the repository is in the middle of. */
    public record RepoState(
            @Nullable Path root,
            @Nullable Path diffFile,
            GitStatus status,
            Map<Integer, ChangeType> changes,
            Map<Integer, String> hunks,
            String refusal,
            GitOperation operation,
            List<DiffParser.Hunk> hunkList) {
        public static final RepoState NONE = new RepoState(null, null, GitStatus.NOT_A_REPO, Map.of(), Map.of());

        public RepoState {
            refusal = refusal == null ? "" : refusal;
            operation = operation == null ? GitOperation.NONE : operation;
            hunkList = hunkList == null ? List.of() : List.copyOf(hunkList);
        }

        public RepoState(
                @Nullable Path root,
                @Nullable Path diffFile,
                GitStatus status,
                Map<Integer, ChangeType> changes,
                Map<Integer, String> hunks,
                String refusal) {
            this(root, diffFile, status, changes, hunks, refusal, GitOperation.NONE, List.of());
        }

        public RepoState(
                @Nullable Path root,
                @Nullable Path diffFile,
                GitStatus status,
                Map<Integer, ChangeType> changes,
                Map<Integer, String> hunks,
                String refusal,
                GitOperation operation) {
            this(root, diffFile, status, changes, hunks, refusal, operation, List.of());
        }

        public RepoState(
                @Nullable Path root,
                @Nullable Path diffFile,
                GitStatus status,
                Map<Integer, ChangeType> changes,
                Map<Integer, String> hunks,
                String refusal,
                List<DiffParser.Hunk> hunkList) {
            this(root, diffFile, status, changes, hunks, refusal, GitOperation.NONE, hunkList);
        }

        public RepoState(
                @Nullable Path root,
                @Nullable Path diffFile,
                GitStatus status,
                Map<Integer, ChangeType> changes,
                Map<Integer, String> hunks) {
            this(root, diffFile, status, changes, hunks, "");
        }

        public RepoState(Path root, GitStatus status, Map<Integer, ChangeType> changes, Map<Integer, String> hunks) {
            this(root, null, status, changes, hunks, "");
        }

        /**
         * "There is a repository here, but git will not work in it": {@link #isRepo()} is false, as for
         * {@link #NONE}, and {@link #refusal()} carries git's own reason for the UI to show.
         */
        public static RepoState refused(String reason) {
            String text = reason == null || reason.isBlank() ? "git failed" : reason.strip();
            return new RepoState(null, null, GitStatus.NOT_A_REPO, Map.of(), Map.of(), text);
        }

        public boolean isRepo() {
            return root != null && status.isRepo();
        }

        /**
         * Whether git answered with an error other than "not a repository": dubious ownership (a WSL or
         * network mount, a docker volume, a checkout made with sudo), a bare repository, a path inside
         * {@code .git}, a corrupt index, a status too large to read. Never true together with {@link #isRepo()}.
         */
        public boolean refused() {
            return !refusal.isEmpty();
        }
    }

    /** A file's gutter diff vs HEAD: per-line {@link ChangeType} (bar color) + per-line hunk text (tooltip). */
    public record GitDiff(
            Map<Integer, ChangeType> changes, Map<Integer, String> hunks, List<DiffParser.Hunk> hunkList) {
        public static final GitDiff EMPTY = new GitDiff(Map.of(), Map.of(), List.of());

        public GitDiff(Map<Integer, ChangeType> changes, Map<Integer, String> hunks) {
            this(changes, hunks, List.of());
        }
    }

    /** Background reads (status, gutter diff, log, blame, blob lookups): a stuck probe must not wedge the lane. */
    static final Duration QUICK = Duration.ofSeconds(10);
    /**
     * Ceiling for a user-initiated commit / checkout / reset / stash / discard. These rewrite the working tree
     * or run the user's hooks (and possibly a GPG pinentry), so killing one after a few seconds leaves a
     * half-updated tree; the limit only exists so a truly hung child cannot hold the lane forever.
     */
    static final Duration MUTATION = Duration.ofMinutes(15);
    /** Clone / fetch / pull / push: a large repository over a slow link legitimately takes many minutes. */
    static final Duration NETWORK = Duration.ofMinutes(30);
    /** A history search through file contents ({@code git log -S}): slow by nature, on its own lane. */
    static final Duration HISTORY_SEARCH = Duration.ofMinutes(2);

    /** Reads and local mutations, strictly serial (a stale-diff check and its mutation share this lane). */
    private final ExecutorService exec = lane("git-service");
    /** Clone / fetch / pull / push, so a slow remote never queues status and gutter work behind it. */
    private final ExecutorService networkExec = lane("git-network");
    /**
     * The Git Log's reads (pages, searches, commit details). A history search that reads file contents runs
     * for seconds on a small repository and far longer on a large one; on the shared lane every status and
     * gutter refresh would wait behind it. Read-only, so it needs no ordering against the other lanes.
     */
    private final ExecutorService historyExec = lane("git-history");
    /**
     * The Project Map's recent-changes reads ({@link #recentChanges}): a capped log that can take seconds on a large
     * history, kept off the other lanes so it delays neither status nor the Git Log. Read-only.
     */
    private final ExecutorService activityExec = lane("git-activity");
    /** Serialises working-tree mutations across the two lanes ({@code pull} runs on the network lane). */
    private final ReentrantLock worktreeLock = new ReentrantLock();
    /** User commands currently running per lane; {@link #shutdown()} lets these finish instead of killing them. */
    private final AtomicInteger localCommands = new AtomicInteger();

    private final AtomicInteger networkCommands = new AtomicInteger();
    /** Set by {@link #shutdown()}: queued work is dropped, a running user command is left to complete. */
    private volatile boolean closing;

    private static ExecutorService lane(String name) {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * The outcome of {@code git --version} for one configured command: when it was learned, and how many
     * probes in a row have failed (0 once one succeeds).
     */
    record Availability(List<String> command, boolean available, long probedNanos, int failures) {}

    /** How long the first "git is unavailable" is believed; doubled per further failure. */
    public static final Duration UNAVAILABLE_RETRY = Duration.ofSeconds(5);
    /** The longest "git is unavailable" is believed before the command is tried again. */
    static final Duration UNAVAILABLE_RETRY_MAX = Duration.ofMinutes(1);

    /**
     * Whether {@code cached} still answers "is {@code command} available?" at {@code nowNanos}. A success is
     * good until the command changes. A failure is not: git may be installed while Editora runs, and one
     * {@code git --version} that was slow on a cold disk says nothing about the next. It is believed for
     * {@link #UNAVAILABLE_RETRY}, doubling with each consecutive failure up to {@link #UNAVAILABLE_RETRY_MAX},
     * so a machine without git pays for one failed process start now and then, not one per refresh. Pure.
     */
    static boolean availabilityCurrent(@Nullable Availability cached, List<String> command, long nowNanos) {
        if (cached == null || !cached.command().equals(command)) {
            return false;
        }
        if (cached.available()) {
            return true;
        }
        long wait = UNAVAILABLE_RETRY.toNanos();
        for (int i = 1; i < cached.failures() && wait < UNAVAILABLE_RETRY_MAX.toNanos(); i++) {
            wait *= 2;
        }
        return nowNanos - cached.probedNanos() < Math.min(wait, UNAVAILABLE_RETRY_MAX.toNanos());
    }

    /**
     * null = not yet probed; cached after a {@code git --version}. It remembers the command it was probed
     * with: {@link #GIT_CMD} is shared by every window's service, so an answer for another command (the path
     * was changed in Settings, through a different window) is stale and is probed again. A negative answer
     * also expires ({@link #availabilityCurrent}).
     */
    private volatile @Nullable Availability gitAvailable;

    /** {@link System#nanoTime()} outside tests; the expiry of every negative answer is measured on it. */
    private volatile LongSupplier nanoClock = System::nanoTime;

    /** Test seam: lets a test move past a retry or negative-cache interval without sleeping. */
    public void setNanoClockForTest(LongSupplier clock) {
        this.nanoClock = clock == null ? System::nanoTime : clock;
    }

    /** Local mutations waiting on the network lane behind a pull; see {@link #runWorktreeMutation}. */
    private final AtomicInteger parkedMutations = new AtomicInteger();

    /**
     * The configured git command tokens (default {@code ["git"]}; blank override resets). Static —
     * unlike {@code GitHubService} the low-level {@link #git} runner is static — which is also correct:
     * the setting is app-wide {@code SharedConfig} state, so every window's service must agree.
     */
    private static volatile List<String> GIT_CMD = List.of("git");

    /** The value last given to {@link #setCommand}, built again when whether it names a file is learned. */
    private static volatile String lastCommand = "";

    private static final Consumer<String> COMMAND_LEARNED = raw -> {
        if (raw.equals(lastCommand)) {
            GIT_CMD = commandTokens(raw);
        }
    };

    static {
        ConfiguredCommand.onLearned(COMMAND_LEARNED);
    }

    /** The git command every service runs, for the package's other runners ({@link QuietGit}). */
    static List<String> command() {
        return GIT_CMD;
    }

    /** Sets the git command/path (see {@link #commandTokens}); blank ⇒ resolve {@code git} on PATH. */
    public void setCommand(String command) {
        lastCommand = command == null ? "" : command.strip();
        List<String> next = commandTokens(command);
        if (!next.equals(GIT_CMD)) {
            GIT_CMD = next; // each service re-probes: its cached availability names the command it was for
        }
    }

    /**
     * The argv prefix for a configured git command. A value that <em>is</em> an existing file is taken whole —
     * Settings has a Browse… button that writes the raw absolute path, and
     * {@code C:\Program Files\Git\cmd\git.exe} split at the space could never start. Anything else is
     * tokenized quote-aware, so a wrapper command with arguments (or a hand-quoted path) still works.
     * Public so the Doctor screen checks exactly the command this service runs.
     */
    public static List<String> commandTokens(String command) {
        return ConfiguredCommand.tokens(command, "git");
    }

    /**
     * argv for a command the <em>user</em> asked for (commit, checkout, push, …): the configured git command
     * plus {@code args}, with the user's hooks and configuration fully in effect.
     */
    private static List<String> gitArgv(@Nullable Path dir, String... args) {
        List<String> command = commandFor(dir);
        List<String> cmd = new ArrayList<>(command.size() + args.length);
        cmd.addAll(command);
        cmd.addAll(List.of(args));
        return cmd;
    }

    /**
     * argv for a command Editora runs <em>on its own initiative</em> (status and gutter diff on every tab
     * activation, log, blame, blob lookups, ref listings). Merely opening a file must not execute a program
     * named by the folder's {@code .git/config}, so these carry {@link GitSafety#BACKGROUND_CONFIG} overrides
     * — see {@link GitSafety} for what is neutralised and what is deliberately left alone.
     */
    static List<String> backgroundArgv(String... args) {
        return GitSafety.backgroundArgv(GIT_CMD, args);
    }

    /** {@link #backgroundArgv(String...)} with the git of the machine {@code dir} is on. */
    static List<String> backgroundArgv(Path dir, String... args) {
        return GitSafety.backgroundArgv(commandFor(dir), RepoFilters.overrides(dir), args);
    }

    /**
     * On a remote host git is the {@code git} on its login-shell {@code PATH}: the configured command is a
     * path on this machine and means nothing there.
     */
    private static final List<String> REMOTE_GIT = List.of("git");

    /**
     * Whether git for {@code dir} runs on this machine: its execution target's answer, not its filesystem's. A
     * folder of this machine can still have its tools run elsewhere (bind-mounted into a container, in WSL).
     */
    private static boolean isLocal(@Nullable Path dir) {
        return ExecTargets.runsHere(dir);
    }

    /**
     * Whether a local {@code dir} is in a git working tree, by looking for {@code .git} (a folder, or the file a
     * worktree or submodule has) up the tree — no process. A folder that is in none needs no {@code git} at all: on
     * Windows a process started in it keeps the folder from being deleted while it runs. Remote folders say true
     * (their git answers for itself).
     */
    static boolean mayBeRepository(Path dir) {
        if (!isLocal(dir)) {
            return true;
        }
        for (Path at = dir.toAbsolutePath(); at != null; at = at.getParent()) {
            if (Files.exists(at.resolve(".git"))) {
                return true;
            }
        }
        return false;
    }

    /** Whether {@code p} is on this machine's own filesystem (so reading it is no network round trip). */
    private static boolean onThisFileSystem(Path p) {
        return p == null || p.getFileSystem() == FileSystems.getDefault();
    }

    /** The git command for the machine {@code dir} is on. */
    static List<String> commandFor(@Nullable Path dir) {
        if (isLocal(dir)) {
            return GIT_CMD;
        }
        String configured = ExecTargets.remoteTool(dir, "git"); // the user's own path for it on that host
        return configured == null ? REMOTE_GIT : commandTokens(configured);
    }

    /** What one remote host's git answered to {@code --version}, kept like the local answer is. */
    private record RemoteGit(Availability availability, boolean endOfOptions, String version) {}

    /** By {@link ExecTarget#id()}; shared by every window's service, as the local answer is. */
    private static final Map<String, RemoteGit> REMOTE = new ConcurrentHashMap<>();

    /**
     * Whether git can be run for {@code context}: the local git for a local path, and for a path on a remote
     * host that host's own, once it can run commands at all. Never probes a remote host from the JavaFX
     * thread: until a lane has asked, the answer there is no.
     */
    public boolean gitAvailable(@Nullable Path context) {
        if (context == null || isLocal(context)) { // a null path is this machine's
            return gitAvailable();
        }
        ExecTarget target = ExecTargets.forPath(context);
        if (!target.isAvailable()) {
            return false;
        }
        RemoteGit known = REMOTE.get(target.id());
        List<String> command = commandFor(context);
        if (known != null && availabilityCurrent(known.availability(), command, nanoClock.getAsLong())) {
            return known.availability().available();
        }
        if (onFxThread()) {
            // Expired, or asked of another command: answered from the last probe, never by a new one here.
            return known != null
                    && known.availability().command().equals(command)
                    && known.availability().available();
        }
        return probeRemote(target, context).availability().available();
    }

    private RemoteGit probeRemote(ExecTarget target, Path context) {
        boolean ok = false;
        String out = "";
        try {
            // A directory that is certainly there and on the same target: a remote filesystem's root, or, for a
            // folder of this machine whose tools run elsewhere, the folder itself (this machine's "/" is local).
            Path anywhere = onThisFileSystem(context)
                    ? (Files.isDirectory(context)
                            ? context
                            : context.toAbsolutePath().getParent())
                    : context.toAbsolutePath().getRoot();
            List<String> argv = new ArrayList<>(commandFor(context));
            argv.add("--version");
            ProcessRunner.Result r = ProcessRunner.run(anywhere, QUICK, argv, READ_ENV);
            ok = r.ok();
            out = ok ? r.out() : "";
        } catch (RuntimeException e) {
            ok = false;
        }
        RemoteGit previous = REMOTE.get(target.id());
        int failures = ok ? 0 : (previous == null ? 0 : previous.availability().failures()) + 1;
        RemoteGit probed = new RemoteGit(
                new Availability(commandFor(context), ok, nanoClock.getAsLong(), failures),
                ok && GitSafety.supportsEndOfOptions(out),
                out.strip());
        REMOTE.put(target.id(), probed);
        return probed;
    }

    /** Whether the git that serves {@code dir} understands {@code --end-of-options}. */
    private static boolean endOfOptions(Path dir) {
        if (isLocal(dir)) {
            return endOfOptions;
        }
        RemoteGit known = REMOTE.get(ExecTargets.forPath(dir).id());
        return known != null && known.endOfOptions();
    }

    /** {@code path} as the git that serves it names it: this machine's absolute path, or the host's. */
    static String gitPath(Path path) {
        Path absolute = path.toAbsolutePath();
        return isLocal(absolute)
                ? absolute.toString()
                : ExecTargets.forPath(absolute).toTargetPath(absolute);
    }

    /**
     * Environment of every background read: lock-free, never prompting, never paging, and never fetching a
     * missing object on demand ({@link GitSafety#BACKGROUND_ENV}).
     */
    private static final Map<String, String> READ_ENV = GitSafety.BACKGROUND_ENV;

    /**
     * Environment of a user-initiated command. {@code GIT_TERMINAL_PROMPT=0} makes a missing credential fail
     * at once rather than wait on a terminal nobody can see (GUI askpass / credential helpers still work).
     * Git's diffstat output abbreviates the beginning of long paths to fit its assumed 80-column terminal, but
     * the output is captured for the Output tab where users can scroll sideways, so stat rows get enough room
     * to keep the paths intact and linkable. The command also runs in the user's own locale with only the
     * message language pinned — see {@link GitSafety#userEnv}.
     */
    private static final Map<String, String> USER_ENV = GitSafety.userEnv(System.getenv());

    /**
     * {@link #USER_ENV} for a command on a remote host: the same pins, but nothing taken from this machine's
     * environment (its {@code LC_ALL} names a locale the host may not have). The host's own locale comes with
     * the command, from its login shell.
     */
    private static final Map<String, String> REMOTE_USER_ENV = GitSafety.userEnv(Map.of());

    /** The environment of a user command run in {@code dir}. */
    private static Map<String, String> userEnv(@Nullable Path dir) {
        return isLocal(dir) ? USER_ENV : REMOTE_USER_ENV;
    }

    /** Whether the probed git understands {@code --end-of-options} (2.24+); see {@link GitSafety}. */
    private static volatile boolean endOfOptions;

    /** The probed git's {@code --version} output ("" until probed); decides version-gated options. */
    private static volatile String gitVersion = "";

    /**
     * Where completed, <em>user-initiated</em> git commands are reported (the Output "Git" tab).
     * Volatile: installed from the FX thread, read on {@link #exec}.
     */
    private volatile CommandLog commandLog = CommandLog.none();
    /**
     * A resolved repository root and the {@code .git} entries seen on the way up to it
     * ({@link #gitMarkers}) when git answered. The same entries a moment later mean the answer still holds.
     */
    private record CachedRoot(Path root, List<Boolean> markers) {}

    /** Directory (absolute string) → repo root. Only successes live here; see {@link #negativeRoots}. */
    private final Map<String, CachedRoot> rootCache = new ConcurrentHashMap<>();

    /**
     * Most directories either root cache remembers. A long session that opens files all over the disk asks
     * about a different directory each time; past this the cache starts over, which costs one {@code rev-parse}
     * per directory asked about again rather than an entry per directory ever asked about.
     */
    static final int MAX_CACHED_DIRECTORIES = 1024;

    /**
     * How long "not a repository" is believed for a directory. Long enough that a burst of refreshes in a
     * plain folder costs one {@code rev-parse}, short enough that a {@code git init} or clone made in a
     * terminal is seen by the refresh that runs when the window regains focus.
     */
    static final Duration NOT_A_REPO_TTL = Duration.ofSeconds(2);

    /**
     * How long "git refuses to work here" is believed. The reasons (dubious ownership, a bare repository, a
     * path inside {@code .git}) do not go away by themselves, and re-running the failing probe on every tab
     * switch bought nothing; the fix is typed in a terminal, so the limit stays within a focus change or two.
     */
    public static final Duration REFUSED_TTL = Duration.ofSeconds(5);

    /** A negative answer for a directory: when, and git's reason if it was a refusal ("" = not a repository). */
    private record NegativeRoot(long sinceNanos, String refusal) {}

    /** Directory (absolute string) → git's last "not a repository" or refusal, each believed only briefly. */
    private final Map<String, NegativeRoot> negativeRoots = new ConcurrentHashMap<>();
    /** Bumped per {@link #refresh}; a stale background result is dropped instead of posted to the UI. */
    private final AtomicLong refreshGen = new AtomicLong();

    // --- detection -------------------------------------------------------------------------------

    /**
     * Whether {@code git} can be run. Probed on first use and cached; "unavailable" is re-probed after a
     * while ({@link #availabilityCurrent}), though never from the JavaFX thread, which is answered from the
     * last probe.
     */
    public boolean gitAvailable() {
        List<String> command = GIT_CMD;
        Availability cached = gitAvailable;
        if (cached != null && availabilityCurrent(cached, command, nanoClock.getAsLong())) {
            return cached.available();
        }
        if (cached != null && cached.command().equals(command) && onFxThread()) {
            return cached.available(); // expired, but a probe is a process: the next lane task renews it
        }
        if (onFxThread()) {
            // Never probed (a command given before the first refresh's lane task): a probe is a process, never
            // started or waited for here (PERF-01, Pauta 6.2.0). Taken as there until the probe, started now, says.
            // One probe at a time: every call before the first answer would otherwise start another process.
            if (probeInFlight.compareAndSet(false, true)) {
                Thread.ofVirtual().name("git-version-probe").start(() -> {
                    try {
                        probeVersion(command);
                    } finally {
                        probeInFlight.set(false);
                    }
                });
            }
            return true;
        }
        probeVersion(command);
        Availability probed = gitAvailable;
        return probed != null && probed.available();
    }

    /** Whether a {@code git --version} probe started from the JavaFX thread is still running. */
    private final AtomicBoolean probeInFlight = new AtomicBoolean();

    private static boolean onFxThread() {
        try {
            return Platform.isFxApplicationThread();
        } catch (RuntimeException noToolkit) {
            return false;
        }
    }

    /** Runs {@code <command> --version}, records the availability for that command, returns the output. */
    private String probeVersion(List<String> command) {
        String version = "";
        boolean ok = false;
        try {
            List<String> argv = new ArrayList<>(command);
            argv.add("--version");
            ProcessRunner.Result r = ProcessRunner.run(null, QUICK, argv, READ_ENV);
            ok = r.ok();
            if (ok) {
                version = r.out().strip();
                endOfOptions = GitSafety.supportsEndOfOptions(r.out());
                gitVersion = version;
            }
        } catch (RuntimeException e) {
            ok = false;
        }
        Availability previous = gitAvailable;
        int failures = ok ? 0 : (previous != null && previous.command().equals(command) ? previous.failures() : 0) + 1;
        gitAvailable = new Availability(command, ok, nanoClock.getAsLong(), failures);
        return version;
    }

    /**
     * Probes {@code git --version} off the FX thread and posts the version string (e.g.
     * {@code "git version 2.54.0"}) on the FX thread, or {@code ""} when git isn't on PATH. Also
     * primes the {@link #gitAvailable()} cache.
     */
    public void version(Consumer<String> onResult) {
        submit(exec, () -> {
            String posted = probeVersion(GIT_CMD);
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    // --- the main refresh ------------------------------------------------------------------------

    /**
     * Resolves the repo root for {@code contextPath}, then (if in a repo) gathers status and the
     * gutter change map for {@code diffFile}. Runs entirely off the FX thread; {@code onResult} is
     * invoked on the FX thread with the latest result only (older in-flight refreshes are dropped).
     *
     * @param contextPath a file or directory used to locate the repo (may be {@code null})
     * @param diffFile    the file whose HEAD diff feeds the gutter (may be {@code null} to skip)
     */
    public void refresh(Path contextPath, @Nullable Path diffFile, Consumer<RepoState> onResult) {
        long gen = refreshGen.incrementAndGet();
        submit(exec, () -> {
            if (gen != refreshGen.get()) {
                return; // superseded while queued: do not run status + diff only to throw the result away
            }
            RepoState state = computeRefresh(contextPath, diffFile, true);
            if (state == UNANSWERED) {
                return; // status timed out: the window keeps showing the last state it was given
            }
            if (gen == refreshGen.get()) {
                Platform.runLater(() -> {
                    if (gen == refreshGen.get()) {
                        onResult.accept(state);
                    }
                });
            }
        });
    }

    /** Invalidates a computed/queued UI refresh when the owning window context is cleared. */
    public void invalidateRefreshes() {
        refreshGen.incrementAndGet();
        diffRefreshGen.incrementAndGet();
    }

    /** The generation of {@link #refreshDiff}: its own, so a diff-only refresh never supersedes a full one. */
    private final AtomicLong diffRefreshGen = new AtomicLong();

    /**
     * {@link #refresh} without the {@code git status}: the gutter diff of {@code diffFile} against HEAD and the
     * operation in progress, for a caller that keeps the status it was last given (a tab switch or a save a moment
     * after a full refresh, F2 of perf review 2026-11-23). {@code onResult} gets, on the FX thread, the root and
     * that diff, or {@code null} when {@code contextPath} is not in {@code expectedRoot} — then a full refresh is
     * what is wanted. A newer call supersedes it, as with {@link #refresh}.
     */
    public void refreshDiff(
            Path contextPath, Path expectedRoot, @Nullable Path diffFile, Consumer<@Nullable RepoState> onResult) {
        long gen = diffRefreshGen.incrementAndGet();
        submit(exec, () -> {
            if (gen != diffRefreshGen.get()) {
                return;
            }
            RepoState state = null;
            if (gitAvailable(contextPath)) {
                Path root = lookupRoot(contextPath).root();
                if (root != null && root.equals(expectedRoot)) {
                    GitDiff diff = diffFile != null ? diffHead(root, diffFile) : GitDiff.EMPTY;
                    state = new RepoState(
                            root,
                            diffFile,
                            GitStatus.NOT_A_REPO, // the caller's own status is put in its place
                            diff.changes(),
                            diff.hunks(),
                            "",
                            operationIn(root),
                            diff.hunkList());
                }
            }
            RepoState answer = state;
            if (gen == diffRefreshGen.get()) {
                Platform.runLater(() -> {
                    if (gen == diffRefreshGen.get()) {
                        onResult.accept(answer);
                    }
                });
            }
        });
    }

    /**
     * Like {@link #refresh} but with no gutter diff and <em>no generation guard</em> — the callback always
     * fires, so a caller blocking on the result (the MCP bridge) can't be starved by a concurrent UI
     * refresh. Posted on the FX thread like every other callback.
     */
    public void status(Path contextPath, Consumer<RepoState> onResult) {
        submit(exec, () -> {
            RepoState computed = computeRefresh(contextPath, null, false);
            RepoState state = computed == UNANSWERED ? RepoState.NONE : computed;
            Platform.runLater(() -> onResult.accept(state));
        });
    }

    /**
     * "{@code git status} did not answer" — as opposed to {@link RepoState#NONE}, "this is not a repository".
     * Reporting a timeout as NONE made the window drop its branch, change bars and tree colouring and
     * declare the folder not a repository, until the next trigger started another status that timed out too.
     */
    private static final RepoState UNANSWERED = new RepoState(null, null, GitStatus.NOT_A_REPO, Map.of(), Map.of());

    private final GitStatusBackoff statusBackoff = new GitStatusBackoff();

    /** The limit for one background {@code git status}; {@link #QUICK} outside tests. */
    private volatile Duration statusTimeout = QUICK;

    /** Test seam: a status that "takes too long" without the test waiting {@link #QUICK}. */
    public void setStatusTimeoutForTest(Duration timeout) {
        this.statusTimeout = timeout;
    }

    /**
     * @param backOff skip the status (answering {@link #UNANSWERED}) while the repository is in the wait that
     *     follows a timeout; false for a caller that needs an answer whatever it costs
     */
    private RepoState computeRefresh(Path contextPath, @Nullable Path diffFile, boolean backOff) {
        if (!gitAvailable(contextPath) || contextPath == null) {
            return RepoState.NONE;
        }
        RootLookup lookup = lookupRoot(contextPath);
        Path root = lookup.root();
        if (root == null) {
            return lookup.refusal().isEmpty() ? RepoState.NONE : RepoState.refused(lookup.refusal());
        }
        if (backOff && statusBackoff.waiting(root, System.nanoTime())) {
            return UNANSWERED;
        }
        ProcessRunner.Result st = git(root, statusTimeout, "status", "--porcelain=v2", "--branch");
        if (st.timedOut()) {
            statusBackoff.timedOut(root, System.nanoTime());
            return UNANSWERED;
        }
        if (!st.ok()) {
            // The root resolved, so this is a repository git cannot report on (a corrupt index, a status too
            // large to capture): say why instead of presenting the folder as not a repository — or, for a
            // cut-off capture, presenting the files that happened to fit as the whole change list.
            String reason = refusalReason(st);
            return reason.isEmpty() ? RepoState.NONE : RepoState.refused(reason);
        }
        statusBackoff.succeeded(root);
        GitStatus status = StatusParser.parse(st.out());
        GitDiff diff = diffFile != null ? diffHead(root, diffFile) : GitDiff.EMPTY;
        return new RepoState(
                root, diffFile, status, diff.changes(), diff.hunks(), "", operationIn(root), diff.hunkList());
    }

    // --- the operation in progress (merge / rebase / cherry-pick / revert) -------------------------

    /**
     * Repository root → the git directory of <em>that work tree</em>, where git keeps the state of a merge,
     * rebase, cherry-pick or revert. Learned from the same {@code rev-parse} that resolves the root
     * ({@link #lookupRoot}) — a linked work tree's is {@code <main>/.git/worktrees/<name>}, a submodule's is
     * under the superproject — and then kept: every status refresh reads the operation with a few
     * {@code stat} calls and no process.
     */
    private final Map<Path, Path> gitDirs = new ConcurrentHashMap<>();

    /**
     * Records {@code root}'s git directory from a {@code rev-parse --git-dir} answer given in {@code cwd}:
     * git prints it relative to the directory it ran in ({@code .git}) or absolute.
     */
    private void rememberGitDir(Path root, Path cwd, String answer) {
        if (answer.isEmpty()) {
            return;
        }
        try {
            gitDirs.put(root, cwd.resolve(answer).normalize());
        } catch (RuntimeException notAPath) {
            gitDirs.remove(root);
        }
    }

    /**
     * The operation {@code root} is in the middle of, read from its git directory's state files
     * ({@link GitOperation#detect}). {@link GitOperation#NONE} when the directory cannot be resolved.
     */
    private GitOperation operationIn(Path root) {
        Path gitDir = gitDirs.get(root);
        if (gitDir == null || !Files.isDirectory(gitDir)) {
            // Not learned with the root (it was cached before, or the directory has moved): ask once.
            gitDirs.remove(root);
            ProcessRunner.Result r = git(root, QUICK, "rev-parse", "--git-dir");
            rememberGitDir(root, root, r.ok() ? r.out().strip() : "");
            gitDir = gitDirs.get(root);
        }
        return GitOperation.detect(gitDir);
    }

    private GitDiff diffHead(Path root, Path file) {
        // -U0: no context lines, so hunk headers map cleanly to changed line ranges + tooltip bodies.
        ProcessRunner.Result r =
                git(root, QUICK, GitSafety.LITERAL_PATHSPECS, "diff", "--no-color", "-U0", "HEAD", "--", gitPath(file));
        if (!r.ok()) {
            return GitDiff.EMPTY; // untracked / unmerged / new repo with no HEAD: no bars
        }
        return new GitDiff(
                DiffParser.parseToLineMap(r.out()),
                DiffParser.parseToHunkText(r.out()),
                DiffParser.parseHunks(r.out()));
    }

    /** Diffs a single file against {@code HEAD} for the gutter; posts the change + hunk maps on the FX thread. */
    public void diff(Path root, Path file, Consumer<GitDiff> onResult) {
        submit(exec, () -> {
            GitDiff diff = gitAvailable(root) && root != null && file != null ? diffHead(root, file) : GitDiff.EMPTY;
            Platform.runLater(() -> onResult.accept(diff));
        });
    }

    /**
     * The hunks of {@code file}'s <em>unstaged</em> changes (working tree vs index), for staging one hunk
     * from the editor; posts on the FX thread. {@code null} when git could not answer (an unmerged path
     * included), an empty list when nothing is unstaged.
     */
    public void unstagedHunks(Path root, Path file, Consumer<List<DiffParser.Hunk>> onResult) {
        submit(exec, () -> {
            List<DiffParser.Hunk> hunks = null;
            if (gitAvailable(root) && root != null && file != null) {
                ProcessRunner.Result r =
                        git(root, QUICK, GitSafety.LITERAL_PATHSPECS, "diff", "--no-color", "-U0", "--", gitPath(file));
                // An unmerged path answers with a combined diff ("@@@"), which is not a hunk to stage.
                hunks = r.ok() && !r.out().contains("\n@@@ ") ? DiffParser.parseHunks(r.out()) : null;
            }
            List<DiffParser.Hunk> result = hunks;
            Platform.runLater(() -> onResult.accept(result));
        });
    }

    // --- diff viewer: blob content + history -----------------------------------------------------

    /** Raw blob lookup result. {@code found} distinguishes a valid empty blob from a missing stage/spec. */
    public record BlobResult(boolean found, byte[] bytes, boolean truncated) {
        public BlobResult(boolean found, byte[] bytes) {
            this(found, bytes, false);
        }

        public BlobResult {
            bytes = bytes == null ? new byte[0] : bytes.clone();
        }

        @Override
        public byte[] bytes() {
            return bytes.clone();
        }
    }

    /**
     * Fetches a blob's raw bytes while preserving whether the spec existed. This matters for merge-index
     * stages: an empty file is a valid ancestor/side, whereas a missing {@code :1/:2/:3} stage means the
     * file is not available for an ancestor-aware merge.
     */
    public void showBlob(Path root, String spec, Consumer<BlobResult> onResult) {
        submit(exec, () -> {
            BlobResult result =
                    gitAvailable(root) && root != null ? blobNow(root, spec) : new BlobResult(false, new byte[0]);
            BlobResult posted = result;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * Fetches a blob's <em>raw bytes</em> via {@code git show <spec>} (e.g. {@code HEAD:rel/path} for the
     * committed version, {@code :rel/path} for the staged/index version, {@code <ref>:rel/path} for any
     * commit), so a caller can decode it with the file's real charset rather than force-decoding as UTF-8
     * (which mojibakes a Latin-1/UTF-16 tracked file). Posts on the FX thread; empty bytes when the spec
     * doesn't exist (a new/untracked file has no such blob) or on failure — callers treat empty as "empty side".
     */
    public void showBytes(Path root, String spec, Consumer<byte[]> onResult) {
        showBlob(root, spec, result -> onResult.accept(result.found() ? result.bytes() : new byte[0]));
    }

    /** The empty tree: what a repository with no commit yet is compared with. */
    private static final String EMPTY_TREE = "4b825dc642cb6eb9a060e54bf8d69288fbee4904";
    /** An untracked file larger than this is listed, not read. */
    private static final long MAX_UNTRACKED_BYTES = 1024 * 1024;

    /**
     * The working tree's changes against {@code HEAD} as a unified diff, at most {@code maxChars} (then cut with a
     * note); "" when {@code folder} is not in a repository or git fails. Blocking: call it off the FX thread.
     */
    public static String workingDiffText(Path folder, int maxChars) {
        ProcessRunner.Result diff = git(
                folder,
                QUICK,
                GitSafety.LITERAL_PATHSPECS,
                "-c",
                "core.quotePath=false",
                "diff",
                "--no-color",
                "--no-ext-diff",
                "HEAD",
                "--",
                ".");
        if (!diff.ok()) {
            return "";
        }
        String out = diff.out();
        return out.length() <= maxChars
                ? out
                : out.substring(0, maxChars) + "\n… (" + (out.length() - maxChars) + " more characters)";
    }

    /**
     * The working tree's changes against HEAD below {@code folder}, file by file with their hunks, paths relative to
     * {@code folder}; untracked files (not ignored ones) added whole. For the Project Map's Changes card (Map code
     * browser round 2). Posts on the FX thread; {@link GitChanges.Result#UNAVAILABLE} outside a repository.
     */
    public void workingChanges(Path folder, Consumer<GitChanges.Result> onResult) {
        boolean queued = submit(exec, () -> {
            GitChanges.Result result = workingChangesNow(folder);
            Platform.runLater(() -> onResult.accept(result));
        });
        if (!queued) {
            Platform.runLater(() -> onResult.accept(GitChanges.Result.UNAVAILABLE));
        }
    }

    /**
     * What the Changes card compares the working tree with: {@code ref} itself, or — {@code
     * sinceFork} — the commit where the current branch left it ({@code git merge-base HEAD ref}), which shows what the
     * branch changes, as a pull request does. With {@code sinceFork}, {@code skipLanded} leaves out a tracked file
     * whose text {@code ref}'s tip already has: a squash or a cherry-pick took it back, but the fork does not move.
     */
    public record ChangesBase(String ref, boolean sinceFork, boolean skipLanded) {
        /** The uncommitted changes: the working tree against HEAD. */
        public static final ChangesBase HEAD = new ChangesBase("HEAD", false);

        public ChangesBase(String ref, boolean sinceFork) {
            this(ref, sinceFork, false);
        }

        public boolean head() {
            return equals(HEAD);
        }
    }

    /** As {@link #workingChanges(Path, Consumer)}, against {@code base}. */
    public void workingChanges(Path folder, ChangesBase base, Consumer<GitChanges.Result> onResult) {
        boolean queued = submit(exec, () -> {
            GitChanges.Result result = workingChangesNow(folder, base);
            Platform.runLater(() -> onResult.accept(result));
        });
        if (!queued) {
            Platform.runLater(() -> onResult.accept(GitChanges.Result.UNAVAILABLE));
        }
    }

    /**
     * What commit {@code hash} changed against its first parent (the empty tree for a root commit), as {@link
     * #workingChanges} lists a working tree's changes, under {@code folder}: the ADE's review mode on one commit of the
     * branch (T10 of docs/ade-ide-tools.md). Posts on the FX thread.
     */
    public void commitChanges(Path folder, String hash, Consumer<GitChanges.Result> onResult) {
        boolean queued = submit(exec, () -> {
            GitChanges.Result result = commitChangesNow(folder, hash);
            Platform.runLater(() -> onResult.accept(result));
        });
        if (!queued) {
            Platform.runLater(() -> onResult.accept(GitChanges.Result.UNAVAILABLE));
        }
    }

    /** {@link #commitChanges} on the calling thread (a lane). */
    GitChanges.Result commitChangesNow(@Nullable Path folder, String hash) {
        if (folder == null || !mayBeRepository(folder) || !gitAvailable(folder)) {
            return GitChanges.Result.UNAVAILABLE;
        }
        if (!hash.matches("[0-9a-f]{4,64}")) {
            return new GitChanges.Result(List.of(), false, "not a commit: " + hash);
        }
        ProcessRunner.Result parent = git(folder, QUICK, "rev-parse", "--verify", "--quiet", hash + "^1^{commit}");
        String base = parent.ok() && !parent.out().isBlank() ? parent.out().strip() : EMPTY_TREE;
        return between(folder, base, hash);
    }

    /**
     * What differs under {@code folder} between trees {@code from} and {@code to}, both kept in its repository, as
     * {@link #commitChanges} lists a commit's: two points of an objective's timeline. {@code gone} is the error for a
     * tree Git no longer has. Posts on the FX thread.
     */
    public void treeChanges(Path folder, String from, String to, String gone, Consumer<GitChanges.Result> onResult) {
        boolean queued = submit(exec, () -> {
            GitChanges.Result result = treeChangesNow(folder, from, to, gone);
            Platform.runLater(() -> onResult.accept(result));
        });
        if (!queued) {
            Platform.runLater(() -> onResult.accept(GitChanges.Result.UNAVAILABLE));
        }
    }

    /** {@link #treeChanges} on the calling thread (a lane). */
    GitChanges.Result treeChangesNow(@Nullable Path folder, String from, String to, String gone) {
        if (folder == null || !mayBeRepository(folder) || !gitAvailable(folder)) {
            return GitChanges.Result.UNAVAILABLE;
        }
        for (String tree : List.of(from, to)) {
            if (!tree.matches("[0-9a-f]{40,64}")
                    || !git(folder, QUICK, "cat-file", "-e", tree + "^{tree}").ok()) {
                return new GitChanges.Result(List.of(), false, gone);
            }
        }
        return between(folder, from, to);
    }

    /** The diff under {@code folder} of two commits or trees named by their hashes. */
    private GitChanges.Result between(Path folder, String base, String hash) {
        ProcessRunner.Result diff = git(
                folder,
                QUICK,
                GitSafety.LITERAL_PATHSPECS,
                "-c",
                "core.quotePath=false",
                "diff",
                "--no-color",
                "--no-ext-diff",
                "--no-renames",
                "--relative",
                "-U3",
                base,
                hash,
                "--",
                ".");
        if (!diff.ok()) {
            return new GitChanges.Result(List.of(), false, diff.message());
        }
        return GitChanges.merge(GitChanges.parse(diff.out()), List.of(), diff.outTruncated())
                .withBase(base);
    }

    /** {@link #workingChanges} on the calling thread (a lane). */
    GitChanges.Result workingChangesNow(@Nullable Path folder) {
        return workingChangesNow(folder, ChangesBase.HEAD);
    }

    /** {@link #workingChanges(Path, ChangesBase, Consumer)} on the calling thread (a lane). */
    GitChanges.Result workingChangesNow(@Nullable Path folder, ChangesBase against) {
        if (folder == null || !mayBeRepository(folder) || !gitAvailable(folder)) {
            return GitChanges.Result.UNAVAILABLE;
        }
        String base;
        if (against.head()) {
            ProcessRunner.Result head = git(folder, QUICK, "rev-parse", "--verify", "--quiet", "HEAD");
            base = head.ok() ? "HEAD" : EMPTY_TREE;
        } else if (!GitSafety.isSafeRevision(against.ref())) {
            // A ref name is repository data: one beginning with "-" would be read as an option.
            return new GitChanges.Result(List.of(), false, "unsafe revision: " + against.ref());
        } else {
            List<String> args = new ArrayList<>(
                    against.sinceFork() ? List.of("merge-base") : List.of("rev-parse", "--verify", "--quiet"));
            args.addAll(GitSafety.revisionArgs(
                    endOfOptions(folder),
                    against.sinceFork()
                            ? new String[] {"HEAD", against.ref()}
                            : new String[] {against.ref() + "^{commit}"}));
            ProcessRunner.Result found = git(folder, QUICK, args.toArray(String[]::new));
            String commit = found.ok() ? found.out().strip() : "";
            if (commit.isEmpty() || commit.contains("\n")) {
                return new GitChanges.Result(List.of(), false, "no base: " + against.ref());
            }
            base = commit;
        }
        ProcessRunner.Result diff = git(
                folder,
                QUICK,
                GitSafety.LITERAL_PATHSPECS,
                "-c",
                "core.quotePath=false",
                "diff",
                "--no-color",
                "--no-ext-diff",
                "--no-renames",
                "--relative",
                "-U3",
                base,
                "--",
                ".");
        if (!diff.ok()) {
            return new GitChanges.Result(List.of(), false, diff.message());
        }
        List<GitChanges.FileDiff> tracked = GitChanges.parse(diff.out());
        if (against.sinceFork() && against.skipLanded() && !tracked.isEmpty()) {
            tracked = notLanded(folder, against.ref(), tracked);
        }
        ProcessRunner.Result others = git(
                folder,
                QUICK,
                GitSafety.LITERAL_PATHSPECS,
                "ls-files",
                "--others",
                "--exclude-standard",
                "-z",
                "--",
                ".");
        List<GitChanges.FileDiff> untracked = new ArrayList<>();
        if (others.ok()) {
            for (String rel : nulTokens(others.out())) {
                if (untracked.size() > GitChanges.MAX_FILES) {
                    break;
                }
                untracked.add(readUntracked(folder, rel));
            }
        }
        return GitChanges.merge(tracked, untracked, diff.outTruncated()).withBase(base);
    }

    /**
     * {@code files} less those whose text is {@code ref}'s tip's ({@code git diff --name-only <tip>}): what went back
     * whole. All of them when {@code ref} or the diff cannot be read.
     */
    private List<GitChanges.FileDiff> notLanded(Path folder, String ref, List<GitChanges.FileDiff> files) {
        List<String> args = new ArrayList<>(List.of("rev-parse", "--verify", "--quiet"));
        args.addAll(GitSafety.revisionArgs(endOfOptions(folder), new String[] {ref + "^{commit}"}));
        ProcessRunner.Result tip = git(folder, QUICK, args.toArray(String[]::new));
        String commit = tip.ok() ? tip.out().strip() : "";
        if (commit.isEmpty() || commit.contains("\n")) {
            return files;
        }
        ProcessRunner.Result differ = git(
                folder,
                QUICK,
                GitSafety.LITERAL_PATHSPECS,
                "-c",
                "core.quotePath=false",
                "diff",
                "--name-only",
                "-z",
                "--no-renames",
                "--relative",
                commit,
                "--",
                ".");
        if (!differ.ok() || differ.outTruncated()) {
            return files;
        }
        Set<String> still = new HashSet<>(nulTokens(differ.out()));
        return files.stream().filter(f -> still.contains(f.path())).toList();
    }

    /**
     * The refs the Changes card offers to compare with: the current branch ("" when HEAD is
     * detached), the repository's default branch (origin's HEAD, else the first of main, master, trunk and develop
     * there is; null when none is known), and the branches, local then remote, most recently committed to first.
     */
    public record ReviewRefs(String branch, @Nullable String defaultBranch, List<String> refs) {
        public static final ReviewRefs NONE = new ReviewRefs("", null, List.of());

        public ReviewRefs {
            refs = List.copyOf(refs);
        }
    }

    /** The most refs {@link ReviewRefs} lists. */
    static final int MAX_REVIEW_REFS = 40;

    /** {@link ReviewRefs} of the repository holding {@code folder}, on the FX thread. */
    public void reviewRefs(Path folder, Consumer<ReviewRefs> onResult) {
        boolean queued = submit(exec, () -> {
            ReviewRefs result = reviewRefsNow(folder);
            Platform.runLater(() -> onResult.accept(result));
        });
        if (!queued) {
            Platform.runLater(() -> onResult.accept(ReviewRefs.NONE));
        }
    }

    /**
     * The short names of {@code for-each-ref --format=%(refname)} output, at most {@link #MAX_REVIEW_REFS}: a local
     * branch by its name, a remote one as {@code remote/name}, the remotes' {@code HEAD} left out. Pure.
     */
    static List<String> reviewRefNames(String out) {
        List<String> refs = new ArrayList<>();
        for (String line : out.split("\n")) {
            String ref = line.strip();
            String name = ref.startsWith("refs/heads/")
                    ? ref.substring("refs/heads/".length())
                    : ref.startsWith("refs/remotes/") && !ref.endsWith("/HEAD")
                            ? ref.substring("refs/remotes/".length())
                            : "";
            if (!name.isEmpty() && !refs.contains(name) && refs.size() < MAX_REVIEW_REFS) {
                refs.add(name);
            }
        }
        return refs;
    }

    /** {@link #reviewRefs} on the calling thread (a lane). */
    ReviewRefs reviewRefsNow(@Nullable Path folder) {
        if (folder == null || !mayBeRepository(folder) || !gitAvailable(folder)) {
            return ReviewRefs.NONE;
        }
        ProcessRunner.Result head = git(folder, QUICK, "symbolic-ref", "--short", "-q", "HEAD");
        String branch = head.ok() ? head.out().strip() : "";
        String defaultBranch = null;
        ProcessRunner.Result origin =
                git(folder, QUICK, "symbolic-ref", "--quiet", "--short", "refs/remotes/origin/HEAD");
        if (origin.ok() && !origin.out().isBlank()) {
            defaultBranch = origin.out().strip();
        } else {
            for (String name : List.of("main", "master", "trunk", "develop")) {
                if (git(folder, QUICK, "show-ref", "--verify", "--quiet", "refs/heads/" + name)
                        .ok()) {
                    defaultBranch = name;
                    break;
                }
            }
        }
        ProcessRunner.Result listed = git(
                folder,
                QUICK,
                "for-each-ref",
                "--sort=-committerdate",
                "--format=%(refname)",
                "refs/heads",
                "refs/remotes");
        List<String> refs = listed.ok() ? reviewRefNames(listed.out()) : List.of();
        return new ReviewRefs(branch, defaultBranch, refs);
    }

    /**
     * Where the current branch left the repository's default branch ({@link ReviewRefs#defaultBranch}): that
     * branch's name and the commit {@code git merge-base HEAD <it>} names, which is what a pull request of this
     * branch would be compared with.
     */
    public record ForkPoint(String base, String commit) {}

    /** {@link ForkPoint} of the repository holding {@code folder}, on the FX thread; null when there is none. */
    public void forkPoint(Path folder, Consumer<@Nullable ForkPoint> onResult) {
        boolean queued = submit(exec, () -> {
            ForkPoint result = forkPointNow(folder);
            Platform.runLater(() -> onResult.accept(result));
        });
        if (!queued) {
            Platform.runLater(() -> onResult.accept(null));
        }
    }

    /**
     * {@link #forkPoint} on the calling thread (a lane): null outside a repository, with no default branch, on the
     * default branch itself, or when the two have no commit in common.
     */
    @Nullable
    ForkPoint forkPointNow(@Nullable Path folder) {
        ReviewRefs refs = reviewRefsNow(folder);
        String base = refs.defaultBranch();
        if (folder == null || base == null || base.equals(refs.branch()) || !GitSafety.isSafeRevision(base)) {
            return null;
        }
        List<String> args = new ArrayList<>(List.of("merge-base"));
        args.addAll(GitSafety.revisionArgs(endOfOptions(folder), new String[] {"HEAD", base}));
        ProcessRunner.Result found = git(folder, QUICK, args.toArray(String[]::new));
        String commit = found.ok() ? found.out().strip() : "";
        return commit.isEmpty() || commit.contains("\n") ? null : new ForkPoint(base, commit);
    }

    private static GitChanges.FileDiff readUntracked(Path folder, String rel) {
        Path file = folder.resolve(rel);
        try {
            long size = Files.size(file);
            if (size > MAX_UNTRACKED_BYTES) {
                return new GitChanges.FileDiff(rel, 'U', List.of(), List.of(), 0, 0, false, true);
            }
            return GitChanges.untracked(rel, new String(Files.readAllBytes(file), StandardCharsets.UTF_8), false);
        } catch (IOException | RuntimeException unreadable) {
            return new GitChanges.FileDiff(rel, 'U', List.of(), List.of(), 0, 0, false, true);
        }
    }

    /** Changed files below a folder when a Git tree is compared with the current working tree. */
    public record WorkingTreeDiff(List<CommitFile> files, boolean truncated, String error) {
        public WorkingTreeDiff {
            files = List.copyOf(files);
            error = error == null ? "" : error;
        }

        public boolean ok() {
            return error.isEmpty();
        }
    }

    /** Maximum changed paths admitted to one folder review. */
    public static final int MAX_WORKING_TREE_DIFF_FILES = 20_000;

    /**
     * Lists tracked and untracked changes below {@code folder} between {@code ref} and the current working
     * tree. Ignored files stay excluded. Rename detection is deliberately disabled so both old and new
     * locations remain independently reviewable in a folder-scoped result.
     */
    public void workingTreeDiff(Path root, Path folder, String ref, Consumer<WorkingTreeDiff> onResult) {
        submit(exec, () -> {
            WorkingTreeDiff result = new WorkingTreeDiff(List.of(), false, "Git is not available");
            String relative = repoRelative(root, folder);
            if (gitAvailable(root) && root != null && relative != null && !GitSafety.isSafeRevision(ref)) {
                // A ref name is repository data: one beginning with "-" would be read as an option.
                result = new WorkingTreeDiff(List.of(), false, "Unsafe revision name: " + ref);
            } else if (gitAvailable(root) && root != null && relative != null) {
                List<String> diffArgs = new ArrayList<>(
                        List.of(GitSafety.LITERAL_PATHSPECS, "diff", "--name-status", "-z", "--no-renames"));
                diffArgs.addAll(GitSafety.revisionArgs(endOfOptions(root), ref));
                diffArgs.add("--");
                List<String> untrackedArgs = new ArrayList<>(
                        List.of(GitSafety.LITERAL_PATHSPECS, "ls-files", "--others", "--exclude-standard", "-z", "--"));
                if (!relative.isEmpty()) {
                    diffArgs.add(relative);
                    untrackedArgs.add(relative);
                }
                ProcessRunner.Result changed = git(root, QUICK, diffArgs.toArray(String[]::new));
                if (!changed.ok()) {
                    result = new WorkingTreeDiff(List.of(), false, changed.message());
                } else {
                    ProcessRunner.Result untracked = git(root, QUICK, untrackedArgs.toArray(String[]::new));
                    if (!untracked.ok()) {
                        result = new WorkingTreeDiff(List.of(), false, untracked.message());
                    } else {
                        result = mergeWorkingTreeDiff(changed.out(), untracked.out(), MAX_WORKING_TREE_DIFF_FILES);
                    }
                }
            }
            WorkingTreeDiff posted = result;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /** Pure merge of NUL-delimited {@code diff --name-status} and untracked-file output. */
    static WorkingTreeDiff mergeWorkingTreeDiff(String changed, String untracked, int maxFiles) {
        Map<String, CommitFile> byPath = new LinkedHashMap<>();
        for (CommitFile file : parseNameStatusZ(changed)) {
            byPath.put(file.path(), file);
        }
        for (String path : nulTokens(untracked)) {
            CommitFile existing = byPath.get(path);
            // A path deleted relative to the selected ref can simultaneously exist as an untracked working
            // file. It is a modification between the two snapshots, not two one-sided entries.
            byPath.put(path, new CommitFile(existing != null && existing.status() == 'D' ? 'M' : 'A', path, null));
        }
        List<CommitFile> sorted = byPath.values().stream()
                .sorted(Comparator.comparing(CommitFile::path))
                .toList();
        int limit = Math.max(1, maxFiles);
        boolean truncated = sorted.size() > limit;
        return new WorkingTreeDiff(truncated ? sorted.subList(0, limit) : sorted, truncated, "");
    }

    /** Parses the NUL-safe form emitted by {@code git diff --name-status -z}. */
    static List<CommitFile> parseNameStatusZ(String out) {
        List<String> fields = nulTokens(out);
        List<CommitFile> files = new ArrayList<>();
        for (int i = 0; i < fields.size(); ) {
            String statusText = fields.get(i++);
            if (statusText.isEmpty() || i >= fields.size()) {
                break;
            }
            char status = statusText.charAt(0);
            String firstPath = fields.get(i++);
            if ((status == 'R' || status == 'C') && i < fields.size()) {
                files.add(new CommitFile(status, fields.get(i++), firstPath));
            } else {
                files.add(new CommitFile(status, firstPath, null));
            }
        }
        return files;
    }

    private static List<String> nulTokens(String out) {
        if (out == null || out.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(out.split("\u0000", -1))
                .filter(token -> !token.isEmpty())
                .toList();
    }

    /** One commit from the log, for the "diff against commit" picker. */
    public record Commit(String hash, String shortHash, String subject, String author, String date) {}

    /**
     * Lists up to {@code max} commits touching {@code file} (most recent first) via one {@code git log},
     * unit-separated fields parsed by the pure {@link #parseLog}. Posts on the FX thread.
     */
    public void log(Path root, @Nullable Path file, int max, Consumer<List<Commit>> onResult) {
        submit(exec, () -> {
            List<Commit> commits = List.of();
            if (gitAvailable(root) && root != null) {
                List<String> args = new ArrayList<>(List.of(
                        GitSafety.LITERAL_PATHSPECS,
                        "log",
                        "--no-color",
                        "--pretty=format:%H%x1f%h%x1f%an%x1f%ad%x1f%s",
                        "--date=short",
                        "-n",
                        String.valueOf(max)));
                if (file != null) {
                    args.add("--");
                    args.add(gitPath(file));
                }
                ProcessRunner.Result r = git(root, QUICK, args.toArray(new String[0]));
                if (r.ok()) {
                    commits = parseLog(r.out());
                }
            }
            List<Commit> posted = commits;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * The commits an interactive rebase can start from: up to {@code max} of the branch's, newest first, following
     * first parents only and stopping at the newest merge (which, with every commit behind it, interactive rebase here
     * does not rewrite: {@link #rebaseRange} refuses a range holding one). Parsed by the pure {@link #linearTip}. Posts
     * on the FX thread.
     */
    public void rebaseCandidates(Path root, int max, Consumer<List<Commit>> onResult) {
        submit(exec, () -> {
            List<Commit> commits = List.of();
            if (gitAvailable(root) && root != null) {
                ProcessRunner.Result r = git(
                        root,
                        QUICK,
                        "log",
                        "--first-parent",
                        "--no-color",
                        "--pretty=format:%H%x1f%h%x1f%an%x1f%ad%x1f%P%x1f%s",
                        "--date=short",
                        "-n",
                        String.valueOf(max));
                if (r.ok()) {
                    commits = linearTip(r.out());
                }
            }
            List<Commit> posted = commits;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * The commits of {@code git log --first-parent --pretty=format:%H%x1f%h%x1f%an%x1f%ad%x1f%P%x1f%s}, newest first,
     * up to the first merge (more than one parent), which is left out. Pure.
     */
    static List<Commit> linearTip(String out) {
        List<Commit> commits = new ArrayList<>();
        for (String line : out.split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            String[] f = line.split(String.valueOf(GitLog.SEPARATOR), 6);
            if (f.length < 6) {
                continue;
            }
            if (f[4].strip().contains(" ")) {
                break; // a merge: neither it nor anything behind it can be rewritten here
            }
            commits.add(new Commit(f[0].strip(), f[1].strip(), f[5], f[2], f[3].strip()));
        }
        return commits;
    }

    /**
     * How often each file and folder below {@code root} changed in the last {@link GitRecentChanges#DAYS} days (the
     * Project Map's "Show recent changes"): one streamed {@code git log -M --name-status}, capped as
     * {@link GitRecentChanges} says, on a lane of its own so a long read never delays status or the Git Log. Kept per
     * HEAD and day (the window moves at midnight): asking again before a commit, checkout or pull costs one
     * {@code rev-parse}. A read cut by the time budget is not kept, so the next ask tries again. Posts
     * {@link GitRecentChanges.Result#NONE} when {@code root} is not in a repository with commits, or git is missing.
     * Posts on the FX thread.
     */
    public void recentChanges(Path root, Consumer<GitRecentChanges.Result> onResult) {
        submit(activityExec, () -> {
            GitRecentChanges.Result result = recentChangesNow(root);
            Platform.runLater(() -> onResult.accept(result));
        });
    }

    /** {@link #recentChanges} on the calling thread (a lane). */
    GitRecentChanges.Result recentChangesNow(Path root) {
        if (root == null || !mayBeRepository(root) || !gitAvailable(root)) {
            return GitRecentChanges.Result.NONE;
        }
        ProcessRunner.Result rev = git(root, QUICK, "rev-parse", "HEAD", "--is-shallow-repository");
        if (!rev.ok()) {
            return GitRecentChanges.Result.NONE; // not a repository, or no commit yet
        }
        String[] lines = rev.out().strip().split("\\R");
        String head = lines[0].strip();
        boolean shallow = lines.length > 1 && lines[lines.length - 1].strip().equals("true");
        String key = gitPath(root) + "\n" + head + "\n" + activityDay.getAsLong();
        synchronized (recentChanges) {
            GitRecentChanges.Result known = recentChanges.get(key);
            if (known != null) {
                return known;
            }
        }
        GitRecentChanges.Parser parser = new GitRecentChanges.Parser(shallow);
        List<String> args = new ArrayList<>();
        args.add(GitSafety.LITERAL_PATHSPECS);
        args.addAll(GitRecentChanges.logArgs(GitRecentChanges.DAYS));
        ProcessRunner.Result r = ProcessRunner.runLines(
                root, recentChangesBudget, backgroundArgv(root, args.toArray(String[]::new)), READ_ENV, parser::accept);
        GitRecentChanges.Result result = parser.finish(head);
        if (r.timedOut() || r.outTruncated()) {
            parser.cutShort();
            result = parser.finish(head);
        } else if (!r.ok() && !result.truncated()) {
            return noCommitsYet(r) ? GitRecentChanges.Result.NONE : GitRecentChanges.Result.failed(head, r.message());
        }
        if (r.timedOut()) {
            return result; // a busy machine, not this history: the next ask reads it again
        }
        synchronized (recentChanges) {
            recentChanges.put(key, result);
        }
        return result;
    }

    /** Today, as the {@link #recentChanges} cache keys it. */
    private volatile LongSupplier activityDay = () -> LocalDate.now().toEpochDay();

    private volatile Duration recentChangesBudget = GitRecentChanges.BUDGET;

    /** For tests: the day {@link #recentChanges} answers are kept for; null for today. */
    public void setActivityDayForTest(java.util.function.@Nullable LongSupplier day) {
        activityDay = day == null ? () -> LocalDate.now().toEpochDay() : day;
    }

    /** For tests: how long a {@link #recentChanges} read may run; null for {@link GitRecentChanges#BUDGET}. */
    public void setRecentChangesBudgetForTest(@Nullable Duration budget) {
        recentChangesBudget = budget == null ? GitRecentChanges.BUDGET : budget;
    }

    /** The last few {@link #recentChanges} answers, by repository folder and HEAD. */
    private final Map<String, GitRecentChanges.Result> recentChanges = new LinkedHashMap<>(4, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, GitRecentChanges.Result> eldest) {
            return size() > 3;
        }
    };

    /**
     * The commit that last changed a file, or some of its lines: what a Project Map card's status line ends with
     * (Map explore round, position 9).
     *
     * @param lines whether this is the last change of the lines asked for ({@code git log -L}) rather than the
     *     file's, which is given when the line history did not answer in time
     * @param shallow whether the answer is a shallow clone's boundary commit: git names it for anything older than
     *     the clone's history, so the real last change is not known
     */
    public record LastChange(
            String hash, String author, long epochSeconds, String subject, boolean lines, boolean shallow) {

        public LastChange(String hash, String author, long epochSeconds, String subject, boolean lines) {
            this(hash, author, epochSeconds, subject, lines, false);
        }

        LastChange asShallow() {
            return new LastChange(hash, author, epochSeconds, subject, lines, true);
        }
    }

    /** How long {@code git log -L} may take for a card's lines before the file's last change is given instead. */
    public static final Duration LINE_HISTORY_BUDGET = Duration.ofSeconds(2);

    /** How long a folder's HEAD, as read for {@link #lastChange}, is trusted before it is read again. */
    public static final long HEAD_TTL_NANOS = 3_000_000_000L;

    /** {@link #lastChange} answers by HEAD, file and lines: a commit or checkout moves HEAD and asks again. */
    private final Map<String, Optional<LastChange>> lastChanges = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Optional<LastChange>> eldest) {
            return size() > 512;
        }
    };

    /**
     * The HEAD last read in a folder, and when ({@link #nanoClock}); in a shallow clone, its boundary commits (from
     * {@code .git/shallow}), which stand for all the history the clone does not have.
     */
    private record HeadRead(String head, long nanos, Set<String> boundaries) {}

    private final Map<Path, HeadRead> heads = new ConcurrentHashMap<>();

    /** How many {@code git log} runs {@link #lastChange} made. For tests. */
    private final AtomicInteger lastChangeRuns = new AtomicInteger();

    /**
     * The last commit that changed {@code file} — with {@code startLine >= 0}, that changed its 0-based lines
     * {@code startLine..endLine} ({@code git log -L}, given {@link #LINE_HISTORY_BUDGET}, else the file's) — or null
     * when git is off, the file is not in a repository or has no commit yet. The lines are the file's on disk: when it
     * has uncommitted edits they are mapped through {@code git diff HEAD} to HEAD's lines first, and lines that are
     * all new give the file's last change. In a shallow clone, a boundary commit is flagged
     * {@link LastChange#shallow()}. Read off the FX thread on the history lane and cached per HEAD; posted on the FX
     * thread.
     */
    public void lastChange(Path file, int startLine, int endLine, Consumer<@Nullable LastChange> onResult) {
        Path dir = file.toAbsolutePath().getParent();
        if (dir == null) {
            Platform.runLater(() -> onResult.accept(null));
            return;
        }
        boolean queued = submit(historyExec, () -> {
            LastChange found =
                    mayBeRepository(dir) && gitAvailable(dir) ? readLastChange(dir, file, startLine, endLine) : null;
            Platform.runLater(() -> onResult.accept(found));
        });
        if (!queued) {
            Platform.runLater(() -> onResult.accept(null));
        }
    }

    /**
     * {@code file}'s gutter diff against HEAD, read in the repository its own folder is in, for a Project Map card's
     * change bars; null, on the FX thread, when Git cannot say (no repository, no Git).
     */
    public void fileChanges(Path file, Consumer<@Nullable GitDiff> onResult) {
        Path dir = file.toAbsolutePath().getParent();
        if (dir == null) {
            Platform.runLater(() -> onResult.accept(null));
            return;
        }
        boolean queued = submit(historyExec, () -> {
            GitDiff found = fileChangesNow(file);
            Platform.runLater(() -> onResult.accept(found));
        });
        if (!queued) {
            Platform.runLater(() -> onResult.accept(null));
        }
    }

    /** {@link #fileChanges} on the calling thread. */
    @Nullable
    GitDiff fileChangesNow(Path file) {
        Path dir = file.toAbsolutePath().getParent();
        return dir != null && mayBeRepository(dir) && gitAvailable(dir) ? diffHead(dir, file) : null;
    }

    /** {@link #lastChange} on the calling thread. For tests. */
    @Nullable
    LastChange lastChangeNow(Path file, int startLine, int endLine) {
        Path dir = file.toAbsolutePath().getParent();
        return dir != null && mayBeRepository(dir) && gitAvailable(dir)
                ? readLastChange(dir, file, startLine, endLine)
                : null;
    }

    /** How long {@link #lineHistory}'s {@code git log -L} may take before it is given up. */
    public static final Duration LINE_LOG_BUDGET = Duration.ofSeconds(15);

    /**
     * Every commit that changed {@code file}'s 0-based lines {@code startLine..endLine}, newest first, at most {@code
     * max} of them, each with the part of its diff that touched them ({@code git log -L}, which follows the lines
     * through edits and moves of the file). The lines are the file's on disk, mapped to HEAD's as {@link #lastChange}
     * maps them; lines that are all uncommitted additions have no history ({@link LineHistory.Status#NEW_LINES}). Read
     * off the FX thread on the history lane; posted on the FX thread.
     */
    public void lineHistory(Path file, int startLine, int endLine, int max, Consumer<LineHistory.Result> onResult) {
        Path dir = file.toAbsolutePath().getParent();
        if (dir == null || startLine < 0 || endLine < startLine || max <= 0) {
            Platform.runLater(() -> onResult.accept(LineHistory.Result.unavailable()));
            return;
        }
        boolean queued = submit(historyExec, () -> {
            LineHistory.Result found = readLineHistory(dir, file, startLine, endLine, max);
            Platform.runLater(() -> onResult.accept(found));
        });
        if (!queued) {
            Platform.runLater(() -> onResult.accept(LineHistory.Result.unavailable()));
        }
    }

    /**
     * A permalink: the web address of a file, its lines or a folder at the HEAD commit, on the remote the branch
     * tracks (else {@code origin}, else the first). {@code pushed}: whether that commit is on the upstream yet (the link
     * works once it is). {@code status} says why there is none, or that the lines asked were all uncommitted and the
     * link is to the whole file.
     */
    public record Permalink(Status status, String url, boolean pushed) {
        /** Whether there is a link, and why not. */
        public enum Status {
            OK,
            /** The lines asked for are not in HEAD: the link is to the whole file. */
            NEW_LINES,
            NO_REPOSITORY,
            NO_COMMIT,
            /** No remote, or none on a web host. */
            NO_REMOTE,
            /** The file is not in HEAD. */
            UNTRACKED
        }

        static Permalink none(Status status) {
            return new Permalink(status, "", false);
        }
    }

    /**
     * The permalink of {@code target} — a file, with its 0-based lines {@code startLine..endLine} on disk (mapped to
     * HEAD's when it has uncommitted edits; a negative {@code startLine} for the whole file), or a folder — posted on
     * the FX thread.
     */
    public void permalink(Path target, int startLine, int endLine, Consumer<Permalink> onResult) {
        boolean queued = submit(exec, () -> {
            Permalink link = readPermalink(target, startLine, endLine);
            Platform.runLater(() -> onResult.accept(link));
        });
        if (!queued) {
            Platform.runLater(() -> onResult.accept(Permalink.none(Permalink.Status.NO_REPOSITORY)));
        }
    }

    /** {@link #permalink}'s read, on the calling thread. */
    Permalink readPermalink(Path target, int startLine, int endLine) {
        boolean folder = Files.isDirectory(target);
        Path dir = folder ? target : target.toAbsolutePath().getParent();
        if (dir == null || !mayBeRepository(dir) || !gitAvailable(dir)) {
            return Permalink.none(Permalink.Status.NO_REPOSITORY);
        }
        Path root = resolveRoot(target);
        if (root == null) {
            return Permalink.none(Permalink.Status.NO_REPOSITORY);
        }
        HeadCommit head = headCommitNow(root);
        if (head == null) {
            return Permalink.none(Permalink.Status.NO_COMMIT);
        }
        ProcessRunner.Result listed = git(root, QUICK, "remote", "-v");
        List<GitRemotes.Remote> remotes = listed.ok() ? GitRemotes.parse(listed.out()) : List.of();
        String url = permalinkRemote(remotes, head.upstream());
        GitWebLinks.Repo repo =
                url == null ? null : GitWebLinks.repo(url, SshHosts.resolver(root)); // an ssh alias, where git runs
        if (repo == null) {
            return Permalink.none(Permalink.Status.NO_REMOTE);
        }
        Path absolute = target.toAbsolutePath().normalize();
        if (!absolute.startsWith(root)) {
            try {
                absolute = absolute.toRealPath(); // the repository's top level is a real path (a /tmp link on macOS)
            } catch (IOException | RuntimeException gone) {
                return Permalink.none(Permalink.Status.NO_REPOSITORY);
            }
        }
        if (!absolute.startsWith(root)) {
            return Permalink.none(Permalink.Status.NO_REPOSITORY);
        }
        String rel = root.relativize(absolute).toString().replace('\\', '/');
        if (folder) {
            return new Permalink(Permalink.Status.OK, GitWebLinks.folderUrl(repo, head.hash(), rel), head.pushed());
        }
        if (!git(root, QUICK, GitSafety.LITERAL_PATHSPECS, "cat-file", "-e", "HEAD:" + rel)
                .ok()) {
            return Permalink.none(Permalink.Status.UNTRACKED);
        }
        if (startLine < 0) {
            return new Permalink(
                    Permalink.Status.OK, GitWebLinks.fileUrl(repo, head.hash(), rel, -1, -1), head.pushed());
        }
        int[] atHead = linesAtHead(dir, target, startLine, Math.max(startLine, endLine));
        if (atHead == null) {
            return new Permalink(
                    Permalink.Status.NEW_LINES, GitWebLinks.fileUrl(repo, head.hash(), rel, -1, -1), head.pushed());
        }
        return new Permalink(
                Permalink.Status.OK, GitWebLinks.fileUrl(repo, head.hash(), rel, atHead[0], atHead[1]), head.pushed());
    }

    /**
     * The URL of the remote a permalink names: the one the branch's upstream ({@code origin/main}) is on, else {@code
     * origin}, else the first; null with none. Pure.
     */
    static @Nullable String permalinkRemote(List<GitRemotes.Remote> remotes, String upstream) {
        if (remotes.isEmpty()) {
            return null;
        }
        String wanted = upstream.contains("/") ? upstream.substring(0, upstream.indexOf('/')) : "origin";
        for (String name : List.of(wanted, "origin")) {
            for (GitRemotes.Remote remote : remotes) {
                if (remote.name().equals(name) && !remote.fetchUrl().isEmpty()) {
                    return remote.fetchUrl();
                }
            }
        }
        GitRemotes.Remote first = remotes.get(0);
        return first.fetchUrl().isEmpty() ? first.pushUrl() : first.fetchUrl();
    }

    /** {@link #lineHistory}'s read, on the calling thread. */
    LineHistory.Result readLineHistory(Path dir, Path file, int startLine, int endLine, int max) {
        if (!mayBeRepository(dir) || !gitAvailable(dir)) {
            return LineHistory.Result.unavailable();
        }
        Path root = resolveRoot(file);
        Path fileName = file.getFileName();
        if (root == null || fileName == null || headOf(dir) == null) {
            return LineHistory.Result.unavailable();
        }
        int[] atHead = linesAtHead(dir, file, startLine, endLine);
        if (atHead == null) {
            return new LineHistory.Result(LineHistory.Status.NEW_LINES, List.of(), false, root, "");
        }
        ProcessRunner.Result r = git(
                dir,
                LINE_LOG_BUDGET,
                "log",
                "-n",
                Integer.toString(max + 1), // one more: whether there were more
                "--no-color",
                "--no-ext-diff",
                "--format=" + LineHistory.FORMAT,
                "-L" + (atHead[0] + 1) + "," + (atHead[1] + 1) + ":" + fileName);
        if (r.timedOut()) {
            return new LineHistory.Result(LineHistory.Status.TOO_SLOW, List.of(), false, root, "");
        }
        if (!r.ok()) {
            String problem = r.err().isBlank() ? r.out() : r.err();
            String first = problem.strip().lines().findFirst().orElse("");
            // An untracked file, or lines past HEAD's end: no history to read, not a failure.
            return first.contains("no path") || first.contains("has only")
                    ? new LineHistory.Result(LineHistory.Status.UNAVAILABLE, List.of(), false, root, "")
                    : LineHistory.Result.failed(root, first);
        }
        return LineHistory.parse(r.out(), max, root);
    }

    /** {@link #lastChange}'s read, on the history lane. */
    private @Nullable LastChange readLastChange(Path dir, Path file, int startLine, int endLine) {
        HeadRead read = headOf(dir);
        if (read == null) {
            return null; // not a repository, or no commit yet
        }
        String head = read.head();
        Path fileName = file.getFileName();
        String name = fileName == null ? "" : fileName.toString();
        if (startLine >= 0 && endLine >= startLine && !name.isEmpty()) {
            int[] atHead = linesAtHead(dir, file, startLine, endLine);
            startLine = atHead == null ? -1 : atHead[0];
            endLine = atHead == null ? -1 : atHead[1];
        }
        String key = head + "\0" + file.toAbsolutePath() + "\0" + startLine + "\0" + endLine;
        synchronized (lastChanges) {
            Optional<LastChange> known = lastChanges.get(key);
            if (known != null) {
                return known.orElse(null);
            }
        }
        LastChange found = null;
        if (startLine >= 0 && endLine >= startLine && !name.isEmpty()) {
            lastChangeRuns.incrementAndGet();
            ProcessRunner.Result r = git(
                    dir,
                    LINE_HISTORY_BUDGET,
                    "log",
                    "-1",
                    "--no-patch",
                    "--no-color",
                    "--format=" + LAST_CHANGE_FORMAT,
                    "-L" + (startLine + 1) + "," + (endLine + 1) + ":" + name);
            found = r.ok() ? parseLastChange(r.out(), true) : null;
        }
        if (found == null) {
            lastChangeRuns.incrementAndGet();
            ProcessRunner.Result r = git(
                    dir,
                    QUICK,
                    GitSafety.LITERAL_PATHSPECS,
                    "log",
                    "-1",
                    "--no-color",
                    "--format=" + LAST_CHANGE_FORMAT,
                    "--",
                    gitPath(file));
            found = r.ok() ? parseLastChange(r.out(), false) : null;
        }
        if (found != null && read.boundaries().contains(found.hash())) {
            found = found.asShallow();
        }
        synchronized (lastChanges) {
            lastChanges.put(key, Optional.ofNullable(found));
        }
        return found;
    }

    /**
     * {@code dir}'s HEAD commit (and, in a shallow clone, its boundary commits), read at most once per
     * {@link #HEAD_TTL_NANOS}; null when it has none.
     */
    private @Nullable HeadRead headOf(Path dir) {
        long now = nanoClock.getAsLong();
        HeadRead known = heads.get(dir);
        if (known == null || now - known.nanos() >= HEAD_TTL_NANOS) {
            ProcessRunner.Result r = git(
                    dir,
                    QUICK,
                    "rev-parse",
                    "--is-shallow-repository",
                    "--git-path",
                    "shallow",
                    "--verify",
                    "--quiet",
                    "HEAD");
            String[] lines = r.ok() ? r.out().strip().split("\\R") : new String[0];
            String head = lines.length == 3 ? lines[2].strip() : "";
            Set<String> boundaries = Set.of();
            if (lines.length == 3 && lines[0].strip().equals("true")) {
                boundaries = shallowBoundaries(dir.resolve(lines[1].strip()));
            }
            if (heads.size() > 256) {
                heads.clear();
            }
            known = new HeadRead(head, now, boundaries);
            heads.put(dir, known);
        }
        return known.head().isEmpty() ? null : known;
    }

    /** The commits listed in a shallow clone's {@code shallow} file; none when it cannot be read. */
    private static Set<String> shallowBoundaries(Path shallowFile) {
        try {
            Set<String> hashes = new HashSet<>();
            for (String line : Files.readAllLines(shallowFile)) {
                if (!line.isBlank()) {
                    hashes.add(line.strip());
                }
            }
            return Set.copyOf(hashes);
        } catch (IOException | RuntimeException unreadable) {
            return Set.of();
        }
    }

    /**
     * The 0-based lines {@code startLine..endLine} of {@code file} on disk as lines of HEAD's version: unchanged when
     * the file has no uncommitted edits, mapped through {@code git diff -U0 HEAD} when it has, null when they are all
     * new (no line history to ask for).
     */
    private int @Nullable [] linesAtHead(Path dir, Path file, int startLine, int endLine) {
        ProcessRunner.Result diff = git(
                dir,
                QUICK,
                GitSafety.LITERAL_PATHSPECS,
                "diff",
                "-U0",
                "--no-color",
                "--no-ext-diff",
                "--no-renames",
                "HEAD",
                "--",
                gitPath(file));
        if (!diff.ok() || diff.out().isBlank()) {
            return new int[] {startLine, endLine}; // clean (or unknown: asked as it is)
        }
        List<int[]> hunks = diffHunks(diff.out());
        int first = headLine(hunks, startLine + 1, true);
        int last = headLine(hunks, endLine + 1, false);
        return first > last || first < 1 ? null : new int[] {first - 1, last - 1};
    }

    /** A {@code git diff -U0}'s hunks as {@code {oldStart, oldCount, newStart, newCount}}, in order. Pure. */
    static List<int[]> diffHunks(String diff) {
        return DiffParser.parseHunks(diff).stream()
                .map(h -> new int[] {h.oldStart(), h.oldCount(), h.newStart(), h.newCount()})
                .toList();
    }

    /**
     * The 1-based working-tree {@code line} as a line of HEAD's version, through {@code hunks} ({@link #diffHunks}). A
     * line inside a change maps to the change's first old line when it starts a range ({@code start}), else to its
     * last. Pure.
     */
    static int headLine(List<int[]> hunks, int line, boolean start) {
        int delta = 0;
        for (int[] hunk : hunks) {
            int oldStart = hunk[0];
            int oldCount = hunk[1];
            int newStart = hunk[2];
            int newCount = hunk[3];
            if (line < (newCount > 0 ? newStart : newStart + 1)) {
                break;
            }
            if (newCount > 0 && line < newStart + newCount) {
                if (start) {
                    return oldCount > 0 ? oldStart : oldStart + 1;
                }
                return oldCount > 0 ? oldStart + oldCount - 1 : oldStart;
            }
            delta += oldCount - newCount;
        }
        return line + delta;
    }

    /** How many {@code git log} runs {@link #lastChange} made so far. For tests. */
    public int lastChangeRunsForTest() {
        return lastChangeRuns.get();
    }

    /** Hash, author, author time (seconds) and subject, NUL-separated. */
    static final String LAST_CHANGE_FORMAT = "%H%x00%an%x00%at%x00%s";

    /** The first commit of a {@link #LAST_CHANGE_FORMAT} log, or null for none. Pure. */
    static @Nullable LastChange parseLastChange(@Nullable String out, boolean lines) {
        if (out == null) {
            return null;
        }
        for (String line : out.split("\n")) {
            String[] fields = line.split("\0", 4);
            if (fields.length == 4 && fields[0].strip().length() >= 7) {
                long when;
                try {
                    when = Long.parseLong(fields[2].strip());
                } catch (NumberFormatException unreadable) {
                    when = 0;
                }
                return new LastChange(fields[0].strip(), fields[1].strip(), when, fields[3].strip(), lines);
            }
        }
        return null;
    }

    /**
     * One page of the Git Log ({@link GitLog.Request}): rows with parents, author time and ref decorations,
     * parsed by the pure {@link GitLog#parse} / {@link GitLog#parseFollow}. One extra commit is requested so
     * the page can say whether more history follows. Posts on the FX thread.
     *
     * <p>Only the newest request is answered: one still queued when another arrives is dropped without
     * running and <em>its callback is never invoked</em> (as {@link #blameLatest}). The log shows one listing
     * at a time, so an older request's rows would be discarded anyway — after a slow search had been run for
     * them.
     */
    public void logPage(Path root, GitLog.Request request, Consumer<GitLog.Page> onResult) {
        // The listing this one replaces is of no use any more: a content search still running for it is
        // killed rather than left to hold the lane (and a CPU) until it finishes or times out.
        cancelHistoryRead();
        long gen = logGen.incrementAndGet();
        submit(historyExec, () -> {
            if (gen != logGen.get()) {
                return;
            }
            GitLog.Page page = GitLog.Page.EMPTY;
            if (gitAvailable(root) && root != null) {
                ProcessRunner.Cancellation cancel = new ProcessRunner.Cancellation();
                historyRead = cancel;
                ProcessRunner.Result r;
                try {
                    // Raised again after the handle is published: a request that arrived in between has
                    // already looked for a handle to cancel and found the previous one.
                    if (gen != logGen.get()) {
                        return;
                    }
                    r = completeOrFailed(ProcessRunner.run(
                            root,
                            request.query().readsContent() ? HISTORY_SEARCH : QUICK,
                            backgroundArgv(root, GitLog.logArgs(request).toArray(new String[0])),
                            READ_ENV,
                            cancel));
                } finally {
                    historyRead = null;
                }
                if (r.cancelled() || gen != logGen.get()) {
                    return; // superseded or cleared: nobody is waiting for these rows
                }
                if (!r.ok()) {
                    page = noCommitsYet(r) ? GitLog.Page.EMPTY : GitLog.Page.failed(r.message());
                } else if (request.follows()) {
                    page = GitLog.parseFollow(r.out(), request.max());
                } else {
                    page = GitLog.parse(r.out(), request.max());
                }
            }
            GitLog.Page posted = page;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    private final AtomicLong logGen = new AtomicLong();

    /** The Git Log listing now being read, or null; see {@link #cancelHistoryRead}. */
    private volatile ProcessRunner.@Nullable Cancellation historyRead;

    /**
     * Stops the Git Log listing that is being read — a {@code content:} search can run for seconds, or
     * minutes on a large repository — and drops the ones still queued; none of their callbacks is invoked.
     * Called when the search is cleared or replaced. False when nothing was running.
     */
    public boolean cancelHistoryRead() {
        logGen.incrementAndGet();
        ProcessRunner.Cancellation cancel = historyRead;
        if (cancel == null) {
            return false;
        }
        cancel.cancel();
        return true;
    }

    /**
     * Whether a failed {@code git log} only says that the branch is unborn (a repository straight after
     * {@code git init}) — an empty history, not an error to show. Read in the C locale.
     */
    static boolean noCommitsYet(ProcessRunner.Result r) {
        return r.err() != null && r.err().contains("does not have any commits yet");
    }

    /**
     * The full message, author, committer, parents and refs of one commit ({@code git show -s}), parsed by
     * the pure {@link GitLog#parseDetails}; null when the commit cannot be read. Posts on the FX thread.
     */
    public void commitDetails(Path root, String hash, Consumer<GitLog.Details> onResult) {
        submit(historyExec, () -> {
            GitLog.Details details = null;
            if (gitAvailable(root) && root != null && GitSafety.isSafeRevision(hash)) {
                List<String> args =
                        new ArrayList<>(List.of("show", "-s", "--no-color", "--decorate=full", GitLog.DETAILS_FORMAT));
                args.addAll(GitSafety.revisionArgs(endOfOptions(root), hash));
                ProcessRunner.Result r = git(root, QUICK, args.toArray(String[]::new));
                if (r.ok()) {
                    details = GitLog.parseDetails(r.out());
                }
            }
            GitLog.Details posted = details;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * What an interactive rebase from {@code fromHash} (it included) would rewrite: the commits from it to {@code
     * HEAD}, oldest first, and the base to rebase onto ({@code fromHash}'s parent; null when it is the root commit).
     * {@code problem} is a {@code status.git.rebasePlan.*} key when it cannot run: not a commit of the current
     * branch, a merge in the range, nothing to rebase. {@code pushed} is how many of the commits, oldest first, the
     * branch's upstream already has: rewriting them rewrites history others may have. Posts on the FX thread.
     */
    public record RebaseRange(
            @Nullable String base,
            List<RebasePlan.Commit> commits,
            @Nullable String problem,
            int pushed) {

        public RebaseRange(@Nullable String base, List<RebasePlan.Commit> commits, @Nullable String problem) {
            this(base, commits, problem, 0);
        }
    }

    public void rebaseRange(Path root, String fromHash, Consumer<RebaseRange> onResult) {
        submit(historyExec, () -> {
            RebaseRange range = readRebaseRange(root, fromHash);
            Platform.runLater(() -> onResult.accept(range));
        });
    }

    private RebaseRange readRebaseRange(Path root, String fromHash) {
        if (!gitAvailable(root) || root == null || !GitSafety.isSafeRevision(fromHash)) {
            return new RebaseRange(null, List.of(), "unavailable");
        }
        if (!git(root, QUICK, "merge-base", "--is-ancestor", "--end-of-options", fromHash, "HEAD")
                .ok()) {
            return new RebaseRange(null, List.of(), "notOnBranch");
        }
        ProcessRunner.Result parent =
                git(root, QUICK, "rev-parse", "--verify", "--quiet", "--end-of-options", fromHash + "^");
        String base = parent.ok() ? parent.out().strip() : null;
        String range = base == null ? "HEAD" : base + "..HEAD";
        ProcessRunner.Result merges = git(root, QUICK, "rev-list", "--merges", "--count", range);
        if (!merges.ok()) {
            return new RebaseRange(base, List.of(), "unavailable");
        }
        if (!merges.out().strip().equals("0")) {
            return new RebaseRange(base, List.of(), "merges");
        }
        ProcessRunner.Result log =
                git(root, HISTORY_SEARCH, RebasePlan.logArgs(base).toArray(String[]::new));
        List<RebasePlan.Commit> commits = log.ok() ? RebasePlan.parseLog(log.out()) : List.of();
        if (commits.isEmpty()) {
            return new RebaseRange(base, commits, "nothingToRebase");
        }
        // The commits not on the upstream; none (no upstream) or a failure: say nothing of pushed commits.
        List<String> notPushed = new ArrayList<>(List.of("rev-list", "--count", "--end-of-options", "HEAD"));
        if (base != null) {
            notPushed.add("^" + base);
        }
        notPushed.add("^@{upstream}");
        ProcessRunner.Result unpushed = git(root, QUICK, notPushed.toArray(String[]::new));
        int pushed = 0;
        if (unpushed.ok()) {
            try {
                pushed = Math.max(
                        0, commits.size() - Integer.parseInt(unpushed.out().strip()));
            } catch (NumberFormatException e) {
                pushed = 0;
            }
        }
        return new RebaseRange(base, commits, null, pushed);
    }

    /**
     * The files that differ between two commits ({@code git diff --name-status -M from to}), renames
     * detected so a moved file is one row whose left side is read at its old path. A failure — an unsafe or
     * unknown revision — is reported in the result, not as an empty list. Posts on the FX thread.
     */
    public void diffFiles(Path root, String from, String to, Consumer<WorkingTreeDiff> onResult) {
        submit(historyExec, () -> {
            WorkingTreeDiff result = new WorkingTreeDiff(List.of(), false, "Git is not available");
            if (gitAvailable(root) && root != null) {
                if (!GitSafety.isSafeRevision(from) || !GitSafety.isSafeRevision(to)) {
                    result = new WorkingTreeDiff(List.of(), false, "Unsafe revision name: " + from + " " + to);
                } else {
                    List<String> args = new ArrayList<>(List.of("diff", "--name-status", "-z", "-M"));
                    args.addAll(GitSafety.revisionArgs(endOfOptions(root), from, to));
                    args.add("--");
                    ProcessRunner.Result r = git(root, QUICK, args.toArray(String[]::new));
                    if (r.ok()) {
                        List<CommitFile> files = parseNameStatusZ(r.out());
                        boolean truncated = files.size() > MAX_WORKING_TREE_DIFF_FILES;
                        result = new WorkingTreeDiff(
                                truncated ? files.subList(0, MAX_WORKING_TREE_DIFF_FILES) : files, truncated, "");
                    } else {
                        result = new WorkingTreeDiff(List.of(), false, r.message());
                    }
                }
            }
            WorkingTreeDiff posted = result;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * Parses {@code %H %h %an %ad %s} log lines, separated by the unit separator ({@code %x1f},
     * {@link GitLog#SEPARATOR}) into {@link Commit}s: a tab in an author's name stays in the name. Pure —
     * unit-tested.
     */
    static List<Commit> parseLog(String out) {
        List<Commit> commits = new ArrayList<>();
        for (String line : out.split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            String[] f = line.split(String.valueOf(GitLog.SEPARATOR), 5);
            if (f.length >= 5) {
                commits.add(new Commit(f[0].strip(), f[1].strip(), f[4], f[2], f[3].strip()));
            }
        }
        return commits;
    }

    // --- blame / commit files / stash (history & annotate) ---------------------------------------

    /**
     * Annotates every line of {@code file} via {@code git blame --porcelain}, parsed by the pure
     * {@link BlameParser}. ({@code --line-porcelain} repeats the whole commit description for every line —
     * some 300 bytes each — and overran the capture limit on a file of a few tens of thousands of lines.) Posts the per-line list (file order) on the FX thread, or an empty list when
     * git is absent / the file isn't tracked.
     */
    public void blame(Path root, Path file, Consumer<List<BlameParser.BlameLine>> onResult) {
        submit(exec, () -> {
            List<BlameParser.BlameLine> posted = computeBlame(root, file);
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * {@link #blame} for the inline annotations, which are re-requested after every status refresh: a request
     * still queued when a newer one arrives is dropped without running (its callback is never invoked), and
     * an unchanged file at an unchanged {@code HEAD} is answered from the cache.
     */
    public void blameLatest(Path root, Path file, Consumer<List<BlameParser.BlameLine>> onResult) {
        long gen = blameGen.incrementAndGet();
        submit(exec, () -> {
            if (gen != blameGen.get()) {
                return; // superseded while queued behind status/diff work
            }
            List<BlameParser.BlameLine> posted = computeBlame(root, file);
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * Blame of {@code path} (repo-relative) <em>as of</em> {@code revision} — the annotations of a read-only
     * "file at this commit" tab. Same supersession rule as {@link #blameLatest} (one annotated buffer is on
     * screen at a time); a commit never changes, so the result is cached for as long as the options hold.
     */
    public void blameRevisionLatest(
            Path root, String revision, String path, Consumer<List<BlameParser.BlameLine>> onResult) {
        long gen = blameGen.incrementAndGet();
        submit(exec, () -> {
            if (gen != blameGen.get()) {
                return;
            }
            List<BlameParser.BlameLine> posted = computeRevisionBlame(root, revision, path);
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    private final AtomicLong blameGen = new AtomicLong();

    /** How this window's blame attributes lines; read on the git lane, set from the FX thread. */
    private volatile BlameOptions blameOptions = BlameOptions.NONE;

    /** Sets {@code -w} / {@code -M -C} for every later blame of this service (a per-window toggle). */
    public void setBlameOptions(BlameOptions options) {
        blameOptions = options == null ? BlameOptions.NONE : options;
    }

    public BlameOptions blameOptions() {
        return blameOptions;
    }

    /**
     * What one blame run was computed from: its result is good for as long as none of these change.
     * {@code source} is the working file's path, or {@code <revision>:<path>} for a blame at a commit (then
     * {@code head}, {@code modifiedMillis} and {@code size} do not apply). {@code ignoreRevs} describes the
     * ignore-revs files in play — their paths, sizes and modification times.
     */
    record BlameKey(
            String head, String source, long modifiedMillis, long size, BlameOptions options, String ignoreRevs) {}

    private record CachedBlame(BlameKey key, List<BlameParser.BlameLine> lines) {}

    /** The last few files annotated, by {@link BlameKey#source}. Touched only on the git lane. */
    private final Map<String, CachedBlame> blameCache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CachedBlame> eldest) {
            return size() > BLAME_CACHE_FILES;
        }
    };

    static final int BLAME_CACHE_FILES = 8;

    private final AtomicInteger blameRuns = new AtomicInteger();

    /** How many {@code git blame} processes were actually started; read by tests. */
    public int blameRunsForTest() {
        return blameRuns.get();
    }

    /**
     * Why the last blame produced nothing because of an ignore-revs file (git's own message), or {@code ""}.
     * A configured {@code blame.ignoreRevsFile} that is missing or malformed makes {@code git blame} fail
     * outright, in a terminal too; the annotations would otherwise just not appear, with nothing to say why.
     */
    public String blameIgnoreRevsProblem() {
        return blameIgnoreRevsProblem;
    }

    private volatile String blameIgnoreRevsProblem = "";

    private List<BlameParser.BlameLine> computeBlame(Path root, Path file) {
        if (!gitAvailable(root) || root == null || file == null) {
            return List.of();
        }
        BlameOptions options = blameOptions;
        BlameIgnoreRevs.Plan plan = ignoreRevsPlanFor(root);
        // Blame of the working file depends on the commit graph (HEAD) and on the file's bytes. Asking for
        // HEAD is one short process; the blame it saves walks the file's whole history.
        BlameKey key = blameKey(root, file, options, plan);
        Path abs = file.toAbsolutePath();
        List<BlameParser.BlameLine> cached = cachedBlame(abs.toString(), key);
        if (cached != null) {
            return cached;
        }
        ProcessRunner.Result r = runBlame(root, options, plan, List.of("--", gitPath(abs)));
        if (!r.ok()) {
            return List.of(); // includes a capture that was cut off: never parsed, never cached
        }
        List<BlameParser.BlameLine> lines = BlameParser.parse(r.out());
        // Cache only when the file is the same after the run as before it: a save in between would store
        // the old bytes' blame under a key that no longer describes them.
        if (key != null && key.equals(blameKey(root, file, options, plan))) {
            synchronized (blameCache) {
                blameCache.put(abs.toString(), new CachedBlame(key, lines));
            }
        }
        return lines;
    }

    private List<BlameParser.BlameLine> computeRevisionBlame(Path root, String revision, String path) {
        if (!gitAvailable(root) || root == null || path == null || !GitSafety.isSafeRevision(revision)) {
            return List.of();
        }
        BlameOptions options = blameOptions;
        BlameIgnoreRevs.Plan plan = ignoreRevsPlanFor(root);
        String source = revision + ":" + path;
        BlameKey key = new BlameKey("", root + "\u0000" + source, 0L, 0L, options, ignoreRevsSignature(root, plan));
        List<BlameParser.BlameLine> cached = cachedBlame(key.source(), key);
        if (cached != null) {
            return cached;
        }
        // The revision goes before "--": after it git would read it as a second path.
        ProcessRunner.Result r = runBlame(root, options, plan, List.of(revision, "--", path));
        if (!r.ok()) {
            return List.of();
        }
        List<BlameParser.BlameLine> lines = BlameParser.parse(r.out());
        synchronized (blameCache) {
            blameCache.put(key.source(), new CachedBlame(key, lines));
        }
        return lines;
    }

    /**
     * Drops the cached blame of {@code file}: its last tab closed, and per-line records of a file nobody is
     * looking at are not worth keeping until seven other files push them out.
     */
    public void forgetBlame(Path file) {
        if (file == null) {
            return;
        }
        synchronized (blameCache) {
            blameCache.remove(file.toAbsolutePath().toString());
        }
    }

    /** Files whose blame is cached (tests). */
    public int cachedBlameCountForTest() {
        synchronized (blameCache) {
            return blameCache.size();
        }
    }

    private @Nullable List<BlameParser.BlameLine> cachedBlame(String source, @Nullable BlameKey key) {
        CachedBlame cached;
        synchronized (blameCache) {
            cached = blameCache.get(source);
        }
        return key != null && cached != null && cached.key().equals(key) ? cached.lines() : null;
    }

    /**
     * One {@code git blame --porcelain} with the options and the ignore-revs {@code plan}. A run that fails
     * <em>because of</em> an ignore-revs file — one we passed whose contents are not object names, or the
     * global one git opened by itself — is repeated without any that can be left out, so a broken list costs
     * the user the "ignore" and not the whole annotation column.
     */
    private ProcessRunner.Result runBlame(
            Path root, BlameOptions options, BlameIgnoreRevs.Plan plan, List<String> target) {
        ProcessRunner.Result r = blameOnce(root, options, plan, target);
        if (!r.ok() && BlameIgnoreRevs.isIgnoreRevsFailure(r.err())) {
            blameIgnoreRevsProblem = r.err().strip();
            BlameIgnoreRevs.Plan bare = new BlameIgnoreRevs.Plan(List.of(), true, null);
            // A file the repository's own config names cannot be left out: the retry would fail the same way.
            return plan.unreadable() != null || plan.equals(bare) ? r : blameOnce(root, options, bare, target);
        }
        blameIgnoreRevsProblem = "";
        return r;
    }

    private ProcessRunner.Result blameOnce(
            Path root, BlameOptions options, BlameIgnoreRevs.Plan plan, List<String> target) {
        List<String> args = new ArrayList<>(List.of(GitSafety.LITERAL_PATHSPECS, "blame", "--porcelain"));
        args.addAll(options.args());
        args.addAll(plan.args(file -> gitPath(root.getFileSystem().getPath(file))));
        args.addAll(target);
        blameRuns.incrementAndGet();
        Map<String, String> env = plan.withoutGlobalConfig() ? envWithoutGlobalIgnoreRevs(root) : READ_ENV;
        return completeOrFailed(ProcessRunner.run(root, QUICK, backgroundArgv(root, args.toArray(String[]::new)), env));
    }

    /** How long a repository's {@code blame.ignoreRevsFile} configuration is believed before it is re-read. */
    static final Duration IGNORE_REVS_CONFIG_TTL = Duration.ofSeconds(30);

    private record CachedIgnoreRevs(List<BlameIgnoreRevs.Configured> configured, long readNanos) {}

    /** Repository root → its configured ignore-revs files. Blame is re-requested after every status refresh. */
    private final Map<Path, CachedIgnoreRevs> ignoreRevsConfig = new ConcurrentHashMap<>();

    /**
     * The ignore-revs plan for {@code root}: the configuration (briefly cached) against the files as they are
     * now. For a repository on a remote host the configuration is the host's (its {@code ~}, its global
     * config), and the files are looked at over SFTP, on the blame's own thread.
     */
    private BlameIgnoreRevs.Plan ignoreRevsPlanFor(Path root) {
        long now = System.nanoTime();
        CachedIgnoreRevs cached = ignoreRevsConfig.get(root);
        if (cached == null || now - cached.readNanos() > IGNORE_REVS_CONFIG_TTL.toNanos()) {
            // Exit code 1 is "not set". --show-scope needs Git 2.26; an older git fails, which reads as unset.
            ProcessRunner.Result r =
                    git(root, QUICK, "config", "--show-scope", "--get-all", "--path", "-z", "blame.ignoreRevsFile");
            cached = new CachedIgnoreRevs(r.ok() ? BlameIgnoreRevs.parseScoped(r.out()) : List.of(), now);
            ignoreRevsConfig.put(root, cached);
        }
        return BlameIgnoreRevs.plan(cached.configured(), root, p -> Files.isRegularFile(p) && Files.isReadable(p));
    }

    /** The part of a blame cache key that changes when an ignore-revs file in play is edited. */
    private static String ignoreRevsSignature(Path root, BlameIgnoreRevs.Plan plan) {
        StringBuilder sb = new StringBuilder(plan.withoutGlobalConfig() ? "g" : "");
        for (String file : plan.files()) {
            try {
                // On the repository's own file system: a host path, for a repository on a remote host.
                BasicFileAttributes attrs =
                        Files.readAttributes(root.getFileSystem().getPath(file), BasicFileAttributes.class);
                sb.append('|').append(file).append(':').append(attrs.size()).append(':');
                sb.append(attrs.lastModifiedTime().toMillis());
            } catch (IOException | RuntimeException gone) {
                sb.append('|').append(file).append(":?");
            }
        }
        return sb.toString();
    }

    /**
     * {@link #READ_ENV} for one blame that must not see the user's global {@code blame.ignoreRevsFile}:
     * {@code GIT_CONFIG_GLOBAL} points at a copy of the global configuration without that key
     * ({@link BlameIgnoreRevs#globalConfigWithoutIgnoreRevs}). Git older than 2.32 ignores the variable;
     * blame then fails as it does in a terminal.
     */
    private Map<String, String> envWithoutGlobalIgnoreRevs(Path root) {
        try {
            ProcessRunner.Result global = git(root, QUICK, "config", "--global", "--includes", "-z", "--list");
            String text = BlameIgnoreRevs.globalConfigWithoutIgnoreRevs(
                    global.ok() ? global.out() : "", gitPath(root).replace('\\', '/'));
            String path;
            if (isLocal(root)) {
                path = localGlobalConfigCopy(text).toString();
            } else {
                path = hostGlobalConfigCopy(root, text);
            }
            Map<String, String> env = new LinkedHashMap<>(READ_ENV);
            env.put("GIT_CONFIG_GLOBAL", path);
            return env;
        } catch (IOException | RuntimeException e) {
            return READ_ENV; // blame then fails the way it does in a terminal
        }
    }

    /** Local copies of the global configuration by content digest; read and written only under the lock of {@link #localGlobalConfigCopy}. */
    private static final Map<String, Path> LOCAL_GLOBAL_COPIES = new HashMap<>();

    /**
     * A file holding {@code text}, this machine's global config without {@code blame.ignoreRevsFile}: one per
     * distinct content, written the first time a blame needs it and reused after that. The global
     * configuration can hold tokens ({@code http.extraHeader}, credentials in a URL), so the file is readable
     * by its owner only, and deleted when Editora exits.
     */
    static synchronized Path localGlobalConfigCopy(String text) throws IOException {
        String digest = digest(text);
        Path known = LOCAL_GLOBAL_COPIES.get(digest);
        if (known != null && Files.isRegularFile(known)) {
            return known;
        }
        Path config;
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            config = Files.createTempFile(
                    "editora-git-global-",
                    ".config",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } else {
            config = Files.createTempFile("editora-git-global-", ".config"); // the user's own temp folder
        }
        config.toFile().deleteOnExit();
        Files.writeString(config, text);
        LOCAL_GLOBAL_COPIES.put(digest, config);
        return config;
    }

    /** The first 16 hex digits of {@code text}'s SHA-256. */
    private static String digest(String text) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /**
     * Where {@code text}, the host's global config without {@code blame.ignoreRevsFile}, is on the host: in
     * Editora's cache folder there, named by its contents, so it is written once and not again for every
     * blame. Named as the host names it, for {@code GIT_CONFIG_GLOBAL}.
     */
    private static String hostGlobalConfigCopy(Path root, String text) throws IOException {
        ExecTarget target = ExecTargets.forPath(root);
        TargetCache cache = target.cache();
        if (cache == null) {
            throw new IOException("no cache folder on " + target.id());
        }
        return cache.putText("git-global-" + digest(text) + ".config", text);
    }

    private @Nullable BlameKey blameKey(Path root, Path file, BlameOptions options, BlameIgnoreRevs.Plan plan) {
        try {
            ProcessRunner.Result head = git(root, QUICK, "rev-parse", "--verify", "HEAD");
            if (!head.ok()) {
                return null; // no commits yet, or git did not answer: do not cache
            }
            BasicFileAttributes attrs = Files.readAttributes(file, BasicFileAttributes.class);
            return new BlameKey(
                    head.out().strip(),
                    file.toAbsolutePath().toString(),
                    attrs.lastModifiedTime().toMillis(),
                    attrs.size(),
                    options,
                    ignoreRevsSignature(root, plan));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** One file changed by a commit: its name-status letter, path, and (for rename/copy) the original path. */
    public record CommitFile(
            char status, String path, @Nullable String origPath) {}

    /**
     * Lists the files a commit changed relative to its <em>first parent</em> — the same pair the commit-file
     * diff then shows — parsed by the pure {@link #parseNameStatusZ}. {@code -z} keeps non-ASCII and unusual
     * names verbatim (the default output C-quotes them, and the quoted string is not a path); {@code --root}
     * lists a root commit's files as additions. A merge has no single-parent diff of its own, so when the
     * plain form lists nothing the commit is compared with {@code <hash>^1} explicitly, which works on every
     * Git version. Posts on the FX thread.
     */
    public void commitFiles(Path root, String hash, Consumer<List<CommitFile>> onResult) {
        submit(exec, () -> {
            List<CommitFile> files = List.of();
            if (gitAvailable(root) && root != null && GitSafety.isSafeRevision(hash)) {
                files = commitFilesNow(root, hash);
            }
            List<CommitFile> posted = files;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    private static List<CommitFile> commitFilesNow(Path root, String hash) {
        List<String> single =
                new ArrayList<>(List.of("diff-tree", "--no-commit-id", "--name-status", "-z", "-r", "-M", "--root"));
        single.addAll(GitSafety.revisionArgs(endOfOptions(root), hash));
        ProcessRunner.Result r = git(root, QUICK, single.toArray(String[]::new));
        if (!r.ok()) {
            return List.of();
        }
        if (!r.out().isEmpty()) {
            return parseNameStatusZ(r.out());
        }
        List<String> firstParent = new ArrayList<>(List.of("diff-tree", "--name-status", "-z", "-r", "-M"));
        firstParent.addAll(GitSafety.revisionArgs(endOfOptions(root), hash + "^1", hash));
        ProcessRunner.Result merge = git(root, QUICK, firstParent.toArray(String[]::new));
        return merge.ok() ? parseNameStatusZ(merge.out()) : List.of();
    }

    /**
     * Lists the stashes via {@code git stash list}, parsed by the pure {@link StashParser}: each with its
     * commit and time, so a stash can be read by a name that does not move ({@link StashParser.StashEntry}).
     */
    public void stashList(Path root, Consumer<List<StashParser.StashEntry>> onResult) {
        submit(exec, () -> {
            List<StashParser.StashEntry> list = List.of();
            if (gitAvailable(root) && root != null) {
                ProcessRunner.Result r = git(root, QUICK, "stash", "list", StashParser.DETAILED_FORMAT);
                if (r.ok()) {
                    list = StashParser.parseDetailed(r.out());
                }
            }
            List<StashParser.StashEntry> posted = list;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * The files a stash holds: its tracked changes against the commit it was made on (the stash commit's
     * first parent), then — status {@code '?'} — the untracked files of a stash made with
     * {@code --include-untracked}, which live in a third parent whose tree is nothing but those files. Built
     * from plumbing rather than {@code stash show --include-untracked}, which needs Git 2.32. {@code stash}
     * is the stash commit (or a {@code stash@{N}} ref). Posts on the FX thread; empty when it cannot be read.
     */
    public void stashFiles(Path root, String stash, Consumer<List<CommitFile>> onResult) {
        submit(exec, () -> {
            List<CommitFile> files = new ArrayList<>();
            if (gitAvailable(root) && root != null && GitSafety.isSafeRevision(stash)) {
                List<String> diff = new ArrayList<>(List.of("diff-tree", "--name-status", "-z", "-r", "-M"));
                diff.addAll(GitSafety.revisionArgs(endOfOptions(root), stash + "^1", stash));
                ProcessRunner.Result tracked = git(root, QUICK, diff.toArray(String[]::new));
                if (tracked.ok()) {
                    files.addAll(parseNameStatusZ(tracked.out()));
                }
                List<String> tree = new ArrayList<>(List.of("ls-tree", "-r", "-z", "--name-only"));
                tree.addAll(GitSafety.revisionArgs(endOfOptions(root), stash + "^3"));
                ProcessRunner.Result untracked = git(root, QUICK, tree.toArray(String[]::new));
                if (untracked.ok()) { // fails when there is no third parent: a stash without untracked files
                    for (String path : nulTokens(untracked.out())) {
                        files.add(new CommitFile('?', path, null));
                    }
                }
            }
            List<CommitFile> posted = List.copyOf(files);
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /** The {@code err} of a stash command refused because {@code stash@{N}} no longer names the listed stash. */
    public static final String STASH_MOVED = "the stash list changed";

    /** The {@code err} of a staged-only stash refused because the installed Git is older than 2.35. */
    public static final String STASH_STAGED_UNSUPPORTED = "stash --staged needs Git 2.35 or later";

    /**
     * Runs a stash command ({@code apply}/{@code pop}/{@code drop}/{@code branch} …) that names {@code entry}
     * by its {@code stash@{N}} ref — the only name {@code pop} and {@code drop} accept. The ref is a position
     * in a list any other window or terminal can change, so the job first checks, holding the working tree,
     * that it still resolves to the commit that was listed; otherwise nothing runs and the result's
     * {@code err} is {@link #STASH_MOVED}. An entry without a hash (an older listing) is not checked.
     */
    public void runStashMutation(
            Path root, StashParser.StashEntry entry, Consumer<ProcessRunner.Result> onResult, String... args) {
        Supplier<String> refusal = () -> {
            if (entry == null || entry.hash().isBlank()) {
                return null;
            }
            ProcessRunner.Result now = git(root, QUICK, "rev-parse", "--verify", "--quiet", entry.ref());
            return now.ok() && now.out().strip().equals(entry.hash()) ? null : STASH_MOVED;
        };
        runWorktreeMutation(exec, localCommands, root, MUTATION, Collections.singletonList(args), refusal, onResult);
    }

    /**
     * {@code git stash push} with {@code options}. A staged-only stash on a Git without {@code --staged}
     * (before 2.35) is refused here with {@link #STASH_STAGED_UNSUPPORTED} rather than left to git's
     * "unknown option" usage text.
     */
    public void stashPush(Path root, StashOptions options, Consumer<ProcessRunner.Result> onResult) {
        Supplier<String> refusal = () ->
                options.stagedOnly() && !StashOptions.stagedSupported(gitVersion) ? STASH_STAGED_UNSUPPORTED : null;
        runWorktreeMutation(
                exec, localCommands, root, MUTATION, Collections.singletonList(options.args()), refusal, onResult);
    }

    /**
     * The repo-relative, forward-slash path of {@code file} under {@code root} (for {@code git show} specs);
     * {@code null} if {@code file} isn't under {@code root}.
     *
     * <p>Both sides are <b>symlink-resolved</b> before comparing. {@code root} comes from
     * {@code git rev-parse --show-toplevel}, which returns the <em>real</em> path, while the buffer's
     * {@code file} keeps its as-opened path — so when the repo is reached through a symlink
     * ({@code ~/work/app → /Volumes/data/app}, or macOS {@code /tmp → /private/tmp}), the two share no prefix
     * and every path-based Git op (diff, stage, blame, history) wrongly reports "not in repo". Resolving both
     * to their real paths fixes that. A path that doesn't exist on disk (a fake test path, a deleted file)
     * falls back to {@code toAbsolutePath().normalize()}, preserving the old behaviour where there's nothing
     * to resolve.
     */
    public static @Nullable String repoRelative(Path root, Path file) {
        if (root == null || file == null || root.getFileSystem() != file.getFileSystem()) {
            return null; // a path on another file system (a remote tab) is never inside this repository
        }
        Path rGiven = root.toAbsolutePath().normalize();
        Path fGiven = file.toAbsolutePath().normalize();
        // Null: not looked at yet when it was asked for. Whether both are known is read from these answers, never asked
        // afterwards: a look behind landing in between made a root answered as given count as looked at.
        boolean local = onThisFileSystem(root);
        Path rReal = local ? REAL_PATHS.get(root) : rGiven;
        Path fReal = local ? REAL_PATHS.get(file) : fGiven;
        Path r = rReal != null ? rReal : rGiven;
        Path f = fReal != null ? fReal : fGiven;
        if (f.startsWith(r)) {
            return r.relativize(f).toString().replace('\\', '/');
        }
        // On the FX thread one side may not be looked at yet (answered as given) while the other was (its real path):
        // a new file, or a root just learned, under a temp folder on macOS reads /var/… against /private/var/….
        // Then both are compared as given. When both were looked at, the real paths' answer stands (a symbolic link
        // out of the repository).
        boolean bothKnown = rReal != null && fReal != null;
        if (!bothKnown && fGiven.startsWith(rGiven)) {
            return rGiven.relativize(fGiven).toString().replace('\\', '/');
        }
        return null;
    }

    /**
     * {@code p}'s real, symlink-resolved path. When {@code p} doesn't exist on disk (a not-yet-saved or
     * deleted file, or a fake path in a test), resolves the nearest existing ancestor and re-appends the
     * missing tail — so a file under a symlinked directory still canonicalizes even before it hits disk —
     * and if nothing resolves, falls back to a plain absolute-normalized path.
     */
    static Path realPath(Path p) {
        if (!onThisFileSystem(p)) {
            // Not asked of the server: this is called on the JavaFX thread, and a remote folder is reached
            // by the one spelling its connection opened it under.
            return p.toAbsolutePath().normalize();
        }
        Path real = REAL_PATHS.get(p);
        return real != null ? real : p.toAbsolutePath().normalize();
    }

    /**
     * {@link #realPath} of a local path: looked at off the FX thread (as a file is read, {@link #lookAt}), answered
     * from memory on it — a context menu and every Git command on a path ask, and each open buffer after a Git change
     * (PERF-01, Pauta 6.2.0).
     */
    private static final Looked<Path, Path> REAL_PATHS =
            new Looked<>("GitService.realPath", GitService::realPathNow, null);

    /** Looks at {@code file}'s and {@code root}'s real paths now, on this thread (off the FX thread), and keeps them. */
    public static void lookAt(Path file, @Nullable Path root) {
        if (onThisFileSystem(file)) {
            REAL_PATHS.get(file);
            if (root != null) {
                REAL_PATHS.get(root);
            }
        }
    }

    private static Path realPathNow(Path p) {
        try {
            return p.toRealPath();
        } catch (IOException notThere) {
            Path abs = p.toAbsolutePath();
            Path existing = abs.getParent();
            while (existing != null && !Files.exists(existing)) {
                existing = existing.getParent();
            }
            if (existing == null) {
                return abs.normalize();
            }
            try {
                return existing.toRealPath().resolve(existing.relativize(abs)).normalize();
            } catch (IOException stillNot) {
                return abs.normalize();
            }
        }
    }

    /**
     * Stands for "the remote this branch pushes to" in an argv handed to {@link #runNetwork}, which replaces
     * it with the remote the repository's configuration names ({@link #pushRemote}) when the command's turn
     * comes. {@link #pushArgs(String, String)} is called on the JavaFX thread, where the configuration cannot
     * be read; the lookup is a process and belongs on the lane.
     */
    public static final String PUSH_REMOTE = "<push-remote>";

    /**
     * The {@code git push} argv for the current branch, the remote left to be resolved by
     * {@link #runNetwork} ({@link #PUSH_REMOTE}). See {@link #pushArgs(String, String, String)}.
     */
    public static String[] pushArgs(String branch, String upstream) {
        return pushArgs(branch, upstream, PUSH_REMOTE);
    }

    /**
     * Stands for "where this branch's push goes" in an argv handed to {@link #runNetwork}; it is always followed
     * by {@code refs/heads/<branch>}. When the command's turn comes the two are replaced, from the repository's
     * configuration, by the push remote and an explicit {@code refs/heads/<branch>:refs/heads/<branch>} — or,
     * for an ordinary push that git's own configuration already sends to the same-named branch, by nothing at
     * all ({@link #resolvePush}).
     */
    public static final String PUSH_UPSTREAM = "<push-upstream>";

    /**
     * The {@code git push} argv for the current branch. A brand-new branch has no upstream, so a bare
     * {@code git push} fails; in that case we push with {@code --set-upstream <remote> refs/heads/<branch>}
     * so the first push "just works" (matching {@code push.autoSetupRemote}). A tracked branch gets
     * {@link #PUSH_UPSTREAM}: a plain {@code push} when its upstream has its own name, but never a push onto a
     * branch of another name ({@code feat} tracking {@code origin/main}) — see {@link #resolvePush}. A
     * blank/unknown branch name falls back to a plain {@code push} — we never emit {@code --set-upstream} with
     * an empty branch.
     *
     * <p>The branch is named by its full ref: a branch name is repository data, and a bare one that starts
     * with {@code -} would be read as an option (and one that is also a tag name would be ambiguous). A ref
     * that still fails {@link GitSafety#isSafeRevision} (a control character), or a remote that does, gets
     * the plain {@code push} too.
     * Pure — unit-tested.
     */
    public static String[] pushArgs(String branch, String upstream, String remote) {
        boolean noUpstream = upstream == null || upstream.isBlank();
        // A detached HEAD is reported as "(detached)" (non-blank), and no real branch name can start with
        // "(" — so guard against it, else we'd emit `push --set-upstream origin (detached)`, which git
        // rejects as a bad refname. A plain `push` lets git give its own clearer "detached HEAD" message.
        boolean haveBranch = branch != null && !branch.isBlank() && !branch.startsWith("(");
        String ref = "refs/heads/" + branch;
        if (!haveBranch || !GitSafety.isSafeRevision(ref)) {
            return new String[] {"push"};
        }
        if (!noUpstream) {
            return new String[] {"push", PUSH_UPSTREAM, ref};
        }
        if (GitSafety.isSafeRevision(remote)) {
            return new String[] {"push", "--set-upstream", remote, ref};
        }
        return new String[] {"push"};
    }

    /** Whether {@code branch} is no branch at all: blank, or the {@code (detached)} marker of a detached HEAD. */
    public static boolean isDetached(String branch) {
        return branch == null || branch.isBlank() || branch.startsWith("(");
    }

    /** Git's option that refuses a forced push replacing remote commits never integrated locally (2.30+). */
    static final String FORCE_IF_INCLUDES = "--force-if-includes";

    /**
     * The argv of a forced push of the current branch — always {@code --force-with-lease}, never a bare
     * {@code --force}: the remote branch is replaced only if it is still where this repository last saw it,
     * so commits someone else pushed in the meantime are not silently destroyed. The lease alone trusts the
     * remote-tracking branch, which a fetch (the automatic one included) moves to the remote's tip without
     * anyone looking at it; {@code --force-if-includes} also requires that tip to have been part of this branch
     * at some point, and is dropped for a git older than 2.30 ({@link #resolvePush}).
     *
     * <p>The destination is explicit ({@link #PUSH_UPSTREAM} for a tracked branch): with no refspec,
     * {@code push.default=matching} would force other branches too. A remote whose push refspecs all push
     * {@code HEAD} (Gerrit's {@code HEAD:refs/for/main}) is the exception: there the configured
     * refspec decides, as for an ordinary push, and {@code --force-with-lease} guards every ref it updates
     * ({@link #resolvePush}). An untracked branch is pushed, and tracked, like a first {@link #pushArgs push}. Empty for a detached
     * HEAD or an unusable name: there is no branch to force. Pure — unit-tested.
     */
    public static String[] forcePushArgs(String branch, String upstream, String remote) {
        String ref = "refs/heads/" + branch;
        if (isDetached(branch) || !GitSafety.isSafeRevision(ref)) {
            return new String[0];
        }
        if (upstream != null && !upstream.isBlank()) {
            return new String[] {"push", "--force-with-lease", FORCE_IF_INCLUDES, PUSH_UPSTREAM, ref};
        }
        if (!GitSafety.isSafeRevision(remote)) {
            return new String[0];
        }
        return new String[] {"push", "--force-with-lease", FORCE_IF_INCLUDES, "--set-upstream", remote, ref};
    }

    /** {@link #forcePushArgs(String, String, String)} with the remote left to {@link #runNetwork}. */
    public static String[] forcePushArgs(String branch, String upstream) {
        return forcePushArgs(branch, upstream, PUSH_REMOTE);
    }

    /**
     * {@code args} with {@link #PUSH_REMOTE} and {@link #PUSH_UPSTREAM} resolved against the repository's
     * configuration ({@code git config --list -z}) and remote names, and {@link #FORCE_IF_INCLUDES} dropped
     * unless the git that runs it has it. Pure — unit-tested.
     *
     * <p>{@link #PUSH_UPSTREAM} {@code refs/heads/<b>} goes to the push remote ({@link #pushRemote}) and to the
     * branch of the same name there, never to another one:
     * <ul>
     *   <li>an ordinary push whose upstream has the branch's name, or whose remote's own push refspecs all push
     *       {@code HEAD} (a Gerrit {@code HEAD:refs/for/main}, {@link #headBasedPushRefspecs}), or that goes to another remote
     *       than the upstream's (a triangular workflow) stays a plain {@code push}: git's own configuration
     *       decides, as in a terminal;</li>
     *   <li>an ordinary push of {@code feat} tracking {@code origin/main} — which fails under
     *       {@code push.default=simple} and lands on {@code main} under {@code upstream} — pushes {@code feat}
     *       to {@code origin/feat} and tracks it ({@code --set-upstream});</li>
     *   <li>a forced push names the remote and {@code refs/heads/<b>:refs/heads/<b>}, also tracking it when the
     *       upstream had another name — unless the remote's push refspecs all push {@code HEAD}: then, as for
     *       an ordinary push, git's configuration decides where it goes (Gerrit's {@code HEAD:refs/for/main}),
     *       and nothing is tracked. Refspecs that name other refs ({@code refs/notes/*:refs/notes/*}, a
     *       wildcard that would force every branch) do not count: the branch is named.</li>
     * </ul>
     *
     * <p>{@link #PUSH_REMOTE} (a first push, forced or not) is resolved to the push remote; when that remote's
     * push refspecs all push {@code HEAD} the branch's ref and {@code --set-upstream} are dropped too, so
     * {@code push <remote>} goes where its configuration says rather than to a new branch of the same name.
     * Any other refspec keeps the explicit {@code --set-upstream <remote> refs/heads/<b>}: a bare
     * {@code push <remote>} would push only what that refspec names (notes, another branch) and report success.
     */
    static String[] resolvePush(
            String[] args, String configListZ, List<String> remotes, boolean forceIfIncludesSupported) {
        List<String> out = new ArrayList<>(Arrays.asList(args));
        if (!forceIfIncludesSupported) {
            out.remove(FORCE_IF_INCLUDES);
        }
        int at = out.indexOf(PUSH_REMOTE);
        if (at >= 0) {
            String branch = at + 1 < out.size() && out.get(at + 1).startsWith("refs/heads/")
                    ? out.get(at + 1).substring("refs/heads/".length())
                    : "";
            String remote = pushRemote(configListZ, branch, remotes);
            out.set(at, remote);
            if (!branch.isEmpty() && headBasedPushRefspecs(configListZ, remote)) {
                out.remove(at + 1);
                out.remove("--set-upstream");
            }
        }
        at = out.indexOf(PUSH_UPSTREAM);
        if (at >= 0) {
            String ref = at + 1 < out.size() ? out.get(at + 1) : "";
            String branch = ref.startsWith("refs/heads/") ? ref.substring("refs/heads/".length()) : "";
            String remote = pushRemote(configListZ, branch, remotes);
            Map<String, String> config = lastValues(configListZ, "branch." + branch + ".", "remote." + remote + ".");
            String merge = config.getOrDefault("branch." + branch + ".merge", "");
            String branchRemote = config.getOrDefault("branch." + branch + ".remote", "");
            boolean sameRemote = remote.equals(branchRemote);
            boolean sameName = merge.equals(ref);
            boolean force = out.contains("--force-with-lease");
            // The remote's own refspecs decide only when they push HEAD (Gerrit's HEAD:refs/for/main): any other
            // ("refs/notes/*:refs/notes/*", "+refs/heads/*:refs/heads/*") would push something else than the branch
            // asked for, or force every matching branch.
            boolean headBased = headBasedPushRefspecs(configListZ, remote);
            // Other refspecs of its own: even an ordinary push of a same-named branch names the branch, or git
            // would push what those refspecs say instead (only notes, or every branch, forced by a "+").
            boolean otherRefspecs = !headBased && config.containsKey("remote." + remote + ".push");
            if (headBased || (!force && !otherRefspecs && (sameName || !sameRemote))) {
                out.remove(at + 1);
                out.remove(at);
            } else {
                List<String> target = new ArrayList<>();
                if (sameRemote && !sameName && !out.contains("--set-upstream")) {
                    target.add("--set-upstream");
                }
                target.add(remote);
                target.add(ref + ":" + ref);
                out.remove(at + 1);
                out.remove(at);
                out.addAll(at, target);
            }
        }
        return out.toArray(String[]::new);
    }

    /**
     * Whether {@code remote} has {@code remote.<name>.push} refspecs and every one of them pushes {@code HEAD}
     * ({@code HEAD}, {@code HEAD:refs/for/main}, {@code +HEAD:refs/heads/x}) — a Gerrit-style remote whose
     * configuration says where the current branch goes. The key is multi-valued, so every value counts: one
     * that names other refs ({@code refs/notes/*:refs/notes/*}, {@code refs/heads/main:refs/heads/main}, a
     * wildcard) means a push left to the configuration would push something else than the branch asked for.
     * Section and variable are lower-cased by {@code git config --list}; the remote's name is not. Pure.
     */
    static boolean headBasedPushRefspecs(String configListZ, String remote) {
        String key = "remote." + remote + ".push";
        boolean any = false;
        for (String record : configListZ == null ? new String[0] : configListZ.split("\u0000", -1)) {
            int newline = record.indexOf('\n');
            if (newline < 0 || !record.substring(0, newline).equals(key)) {
                continue;
            }
            String spec = record.substring(newline + 1).strip();
            if (spec.startsWith("+")) {
                spec = spec.substring(1);
            }
            int colon = spec.indexOf(':');
            if (!(colon < 0 ? spec : spec.substring(0, colon)).equals("HEAD")) {
                return false;
            }
            any = true;
        }
        return any;
    }

    /** The last value of each key in {@code configListZ} that starts with one of {@code prefixes}. Pure. */
    private static Map<String, String> lastValues(String configListZ, String... prefixes) {
        Map<String, String> values = new HashMap<>();
        for (String record : configListZ == null ? new String[0] : configListZ.split("\u0000", -1)) {
            int newline = record.indexOf('\n');
            if (newline < 0) {
                continue;
            }
            String key = record.substring(0, newline);
            for (String prefix : prefixes) {
                // Section and variable names are lower-cased by git; the subsection (branch, remote) is not.
                if (key.length() > prefix.length() && key.startsWith(prefix)) {
                    values.put(key, record.substring(newline + 1).strip());
                }
            }
        }
        return values;
    }

    /**
     * The argv that pushes local {@code branch} to {@code remoteBranch} on {@code remote} — a remote other
     * than the tracked one, or another name there. {@code setUpstream} also makes it the branch's upstream.
     * Both sides are full refs, so neither can be read as an option or mistaken for a tag. Empty when a name
     * is unusable ({@link GitRefNames}). Pure — unit-tested.
     */
    static String[] pushToArgs(
            boolean endOfOptions, String remote, String branch, String remoteBranch, boolean setUpstream) {
        if (isDetached(branch)
                || !GitRefNames.isValidBranch(branch)
                || !GitRefNames.isValidBranch(remoteBranch)
                || !GitSafety.isSafeRevision(remote)) {
            return new String[0];
        }
        List<String> argv = new ArrayList<>(List.of("push"));
        if (setUpstream) {
            argv.add("--set-upstream");
        }
        argv.addAll(
                GitSafety.revisionArgs(endOfOptions, remote, "refs/heads/" + branch + ":refs/heads/" + remoteBranch));
        return argv.toArray(String[]::new);
    }

    public static String[] pushToArgs(String remote, String branch, String remoteBranch, boolean setUpstream) {
        return pushToArgs(endOfOptions, remote, branch, remoteBranch, setUpstream);
    }

    /** {@code push --tags <remote>}: every local tag the remote lacks. Empty for an unusable remote. Pure. */
    static String[] pushTagsArgs(boolean endOfOptions, String remote) {
        if (!GitSafety.isSafeRevision(remote)) {
            return new String[0];
        }
        List<String> argv = new ArrayList<>(List.of("push", "--tags"));
        argv.addAll(GitSafety.revisionArgs(endOfOptions, remote));
        return argv.toArray(String[]::new);
    }

    public static String[] pushTagsArgs(String remote) {
        return pushTagsArgs(endOfOptions, remote);
    }

    /**
     * {@code push --delete <remote> refs/heads/<branch>}: removes the branch on the remote. The full ref keeps
     * a tag of the same name out of it. Empty when a name is unusable. Pure — unit-tested.
     */
    static String[] deleteRemoteBranchArgs(boolean endOfOptions, String remote, String branch) {
        String ref = "refs/heads/" + branch;
        if (branch == null || branch.isBlank() || !GitSafety.isSafeRevision(ref) || !GitSafety.isSafeRevision(remote)) {
            return new String[0];
        }
        List<String> argv = new ArrayList<>(List.of("push", "--delete"));
        argv.addAll(GitSafety.revisionArgs(endOfOptions, remote, ref));
        return argv.toArray(String[]::new);
    }

    public static String[] deleteRemoteBranchArgs(String remote, String branch) {
        return deleteRemoteBranchArgs(endOfOptions, remote, branch);
    }

    /**
     * An argv for a command built outside this class: {@code options}, then {@code --end-of-options} when the
     * installed git has it, then {@code positional} — the refs, remotes and paths, which are repository data
     * or typed text and must never be read as options.
     */
    public static String[] guarded(List<String> options, String... positional) {
        List<String> argv = new ArrayList<>(options);
        argv.addAll(GitSafety.revisionArgs(endOfOptions, positional));
        return argv.toArray(String[]::new);
    }

    /**
     * The remote a first push of {@code branch} goes to, from the repository's configuration
     * ({@code git config --list -z}: {@code key\nvalue} records separated by NUL) and its remote names. Git's
     * own order — {@code branch.<name>.pushRemote}, {@code remote.pushDefault}, {@code branch.<name>.remote} —
     * then {@code origin} if there is such a remote, then the only remote if there is exactly one. With
     * nothing to go on the answer is {@code origin}, so git reports the missing remote in its own words.
     * A configured name that is not a usable argument is skipped. Pure — unit-tested.
     */
    static String pushRemote(String configListZ, String branch, List<String> remotes) {
        String pushRemote = null;
        String pushDefault = null;
        String branchRemote = null;
        String section = "branch." + (branch == null ? "" : branch) + ".";
        for (String record : configListZ == null ? new String[0] : configListZ.split("\u0000", -1)) {
            int newline = record.indexOf('\n');
            if (newline < 0) {
                continue; // a key with no value
            }
            String key = record.substring(0, newline);
            String value = record.substring(newline + 1).strip();
            // Section and variable names are lower-cased by git; the subsection (the branch name) is not.
            // Later records override earlier ones, as they do for git.
            if (key.equals("remote.pushdefault")) {
                pushDefault = value;
            } else if (key.startsWith(section) && key.length() > section.length()) {
                String variable = key.substring(section.length());
                if (variable.equals("pushremote")) {
                    pushRemote = value;
                } else if (variable.equals("remote")) {
                    branchRemote = value;
                }
            }
        }
        for (String configured : Arrays.asList(pushRemote, pushDefault, branchRemote)) {
            // "." is git's name for "this repository" (a branch tracking a local one): not a push target.
            if (configured != null && !configured.equals(".") && GitSafety.isSafeRevision(configured)) {
                return configured;
            }
        }
        List<String> usable = remotes == null
                ? List.of()
                : remotes.stream().filter(GitSafety::isSafeRevision).toList();
        if (usable.contains("origin") || usable.size() != 1) {
            return "origin";
        }
        return usable.get(0);
    }

    /**
     * {@code args} with {@link #PUSH_REMOTE} and {@link #PUSH_UPSTREAM} resolved from the repository's
     * configuration ({@link #resolvePush}). Runs on the network lane.
     */
    private String[] withPushRemote(Path root, String... args) {
        List<String> list = Arrays.asList(args);
        if (!list.contains(PUSH_REMOTE) && !list.contains(PUSH_UPSTREAM) && !list.contains(FORCE_IF_INCLUDES)) {
            return args;
        }
        ProcessRunner.Result config = git(root, QUICK, "config", "--list", "-z");
        ProcessRunner.Result remotes = git(root, QUICK, "remote");
        List<String> names = remotes.ok()
                ? remotes.out()
                        .lines()
                        .map(String::strip)
                        .filter(n -> !n.isEmpty())
                        .toList()
                : List.of();
        return resolvePush(
                args, config.ok() ? config.out() : "", names, GitSafety.versionAtLeast(versionOf(root), 2, 30));
    }

    /** The {@code git --version} output of the git that serves {@code dir} ("" when not yet probed). */
    private static String versionOf(Path dir) {
        if (isLocal(dir)) {
            return gitVersion;
        }
        RemoteGit known = REMOTE.get(ExecTargets.forPath(dir).id());
        return known == null ? "" : known.version();
    }

    // --- branches --------------------------------------------------------------------------------

    /**
     * One local branch with its tracking info: {@code upstream} (e.g. {@code origin/main}, empty if
     * none), {@code ahead}/{@code behind} commit counts vs the upstream, and {@code gone} when the
     * upstream ref no longer exists.
     */
    public record BranchInfo(String name, String upstream, int ahead, int behind, boolean gone) {}

    /** Local branches (with tracking info), remote branch short-names, and the remote URL (origin's, or
     *  the first remote's; empty when there's no remote) — for the branch popup. */
    public record Branches(List<BranchInfo> local, List<String> remote, String remoteUrl, List<String> remoteNames) {
        public static final Branches EMPTY = new Branches(List.of(), List.of(), "");

        /** Without the remotes' names — {@link GitRemotes#split} then splits at the first slash. */
        public Branches(List<BranchInfo> local, List<String> remote, String remoteUrl) {
            this(local, remote, remoteUrl, List.of());
        }
    }

    /** Lists local ({@code refs/heads}) + remote ({@code refs/remotes}) branches, posted on the FX thread. */
    public void branches(Path root, Consumer<Branches> onResult) {
        submit(exec, () -> {
            Branches result = Branches.EMPTY;
            if (gitAvailable(root) && root != null) {
                result = new Branches(
                        localBranches(root), remoteBranchNames(root), remoteUrl(root), remoteNamesNow(root));
            }
            Branches posted = result;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * The untracked, not ignored files at or below {@code pathspecs} (repo-relative, {@code /}-separated) —
     * what {@code git clean -f -- <pathspecs>} deletes. Git reports a wholly untracked folder as one status
     * row, so this is how a caller learns what deleting that row removes. Posts {@code null} on the FX thread
     * when Git could not say (not installed, the command failed, more names than a read captures).
     */
    public void untrackedFiles(Path root, List<String> pathspecs, Consumer<List<String>> onResult) {
        submit(exec, () -> {
            List<String> files = null;
            if (gitAvailable(root) && root != null) {
                List<String> args = new ArrayList<>(
                        List.of(GitSafety.LITERAL_PATHSPECS, "ls-files", "--others", "--exclude-standard", "-z", "--"));
                args.addAll(pathspecs);
                ProcessRunner.Result r = git(root, QUICK, args.toArray(String[]::new));
                if (r.ok()) {
                    // A nested repository is listed as "dir/": git clean leaves it alone, and it is not a file.
                    files = nulTokens(r.out()).stream()
                            .filter(path -> !path.endsWith("/"))
                            .toList();
                }
            }
            List<String> posted = files;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * What moving HEAD to another commit would take off the current branch.
     *
     * @param known false when Git could not be asked; the counts are then meaningless
     * @param leaving commits reachable from HEAD and not from the target
     * @param hasUpstream whether the current branch has an upstream to compare with
     * @param notOnUpstream how many of {@code leaving} the upstream does not have (all of them without one)
     * @param unreferenced how many of {@code leaving} no other branch, remote-tracking branch or tag reaches:
     *     after the move only the reflog leads to them
     */
    public record LeftBehind(boolean known, int leaving, boolean hasUpstream, int notOnUpstream, int unreferenced) {
        public static final LeftBehind UNKNOWN = new LeftBehind(false, 0, false, 0, 0);
    }

    /**
     * Counts what moving HEAD to {@code target} would leave behind and posts it on the FX thread. Read-only.
     * {@code movesBranch} is true for a {@code reset}, which moves the checked-out branch with HEAD — that
     * branch then no longer keeps the commits alive — and false for a checkout of a commit, which leaves
     * every branch where it is. On a detached HEAD there is no branch either way, so every commit made
     * there that no ref reaches is {@link LeftBehind#unreferenced}.
     */
    public void commitsLeftBehind(Path root, String target, boolean movesBranch, Consumer<LeftBehind> onResult) {
        submit(exec, () -> {
            LeftBehind result = LeftBehind.UNKNOWN;
            boolean pullRequest = target != null && target.matches("#[0-9]+");
            if (gitAvailable(root) && root != null && (pullRequest || GitSafety.isSafeRevision(target))) {
                if (!movesBranch && onBranchNow(root)) {
                    // A checkout from a branch leaves nothing: the branch keeps its commits.
                    result = new LeftBehind(true, 0, false, 0, 0);
                } else if (pullRequest) {
                    // "#5" passes isSafeRevision but git cannot name it (not fetched): a checkout of it puts at
                    // stake what no ref keeps; a reset to it cannot be counted.
                    if (!movesBranch) {
                        result = unreferencedNow(root);
                    }
                } else {
                    result = leftBehindNow(root, target, movesBranch);
                }
            }
            LeftBehind posted = result;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /** Whether HEAD of {@code root} is on a branch right now ({@code symbolic-ref} answers). */
    private static boolean onBranchNow(Path root) {
        ProcessRunner.Result head = git(root, QUICK, "symbolic-ref", "-q", "HEAD");
        return head.ok() && !head.out().isBlank();
    }

    /** The commits of a detached HEAD that no branch, tag or remote branch keeps, as a left-behind count. */
    private static LeftBehind unreferencedNow(Path root) {
        Integer unreferenced = revCount(root, "HEAD", "--not", "--branches", "--tags", "--remotes");
        if (unreferenced == null) {
            return LeftBehind.UNKNOWN;
        }
        return new LeftBehind(true, unreferenced, false, unreferenced, unreferenced);
    }

    static LeftBehind leftBehindNow(Path root, String target, boolean movesBranch) {
        String notTarget = "^" + target;
        Integer leaving = revCount(root, "HEAD", notTarget);
        if (leaving == null) {
            return LeftBehind.UNKNOWN;
        }
        if (leaving == 0) {
            return new LeftBehind(true, 0, false, 0, 0);
        }
        Integer notOnUpstream = revCount(root, "HEAD", notTarget, "--not", "@{upstream}");
        List<String> elsewhere = new ArrayList<>(List.of("HEAD", notTarget, "--not"));
        if (movesBranch) {
            ProcessRunner.Result head = git(root, QUICK, "symbolic-ref", "--short", "-q", "HEAD");
            if (head.ok() && !head.out().isBlank()) {
                elsewhere.add("--exclude=" + head.out().strip()); // the branch that is about to move
            }
        }
        elsewhere.addAll(List.of("--branches", "--tags", "--remotes"));
        Integer unreferenced = revCount(root, elsewhere.toArray(String[]::new));
        if (unreferenced == null) {
            return LeftBehind.UNKNOWN;
        }
        return new LeftBehind(
                true, leaving, notOnUpstream != null, notOnUpstream == null ? leaving : notOnUpstream, unreferenced);
    }

    /** {@code git rev-list --count <revisions>}, or {@code null} when it fails (an unknown revision, no upstream). */
    private static @Nullable Integer revCount(Path root, String... revisions) {
        // "--" ends the revisions: a target that is also a file name is otherwise "ambiguous argument".
        String[] args = new String[revisions.length + 3];
        args[0] = "rev-list";
        args[1] = "--count";
        System.arraycopy(revisions, 0, args, 2, revisions.length);
        args[args.length - 1] = "--";
        ProcessRunner.Result r = git(root, QUICK, args);
        if (!r.ok()) {
            return null;
        }
        try {
            return Integer.valueOf(r.out().strip());
        } catch (NumberFormatException notACount) {
            return null;
        }
    }

    /**
     * A cheap fingerprint of what a history listing shows — HEAD (symbolic and resolved), every ref with its
     * commit, and the shallow boundary — posted on the FX thread; {@code ""} when it cannot be read. Two equal
     * fingerprints mean the Git Log would list the same commits with the same decorations, so a stage or
     * unstage need not reload it ({@link #refsFingerprint(ProcessRunner.Result, ProcessRunner.Result, String)}).
     */
    public void refsFingerprint(Path root, Consumer<String> onResult) {
        refsFingerprintOn(exec, root, onResult);
    }

    /**
     * {@link #refsFingerprint(Path, Consumer)} on the history lane, behind the Git Log's own reads, so the
     * fingerprint a listing is compared with is read in order with that listing and never waits on (or
     * delays) the status lane.
     */
    public void refsFingerprintForHistory(Path root, Consumer<String> onResult) {
        refsFingerprintOn(historyExec, root, onResult);
    }

    private void refsFingerprintOn(ExecutorService lane, Path root, Consumer<String> onResult) {
        submit(lane, () -> {
            String fingerprint = "";
            if (gitAvailable(root) && root != null) {
                ProcessRunner.Result head = git(root, QUICK, "symbolic-ref", "-q", "HEAD");
                ProcessRunner.Result refs = git(root, QUICK, "show-ref", "--head");
                fingerprint = refsFingerprint(head, refs, shallowState(root));
            }
            String posted = fingerprint;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * The fingerprint of {@code symbolic-ref -q HEAD}, {@code show-ref --head} and the shallow state, or
     * {@code ""} (unknown: the log reloads) when a read did not give a real answer. {@code show-ref} exits 1
     * with no output at all when there are no refs (an unborn repository), which is an answer; a failure
     * that only looks like one — output too large for the capture, a timeout, an error on stderr — is not,
     * or the fingerprint would never change again and the Git Log never reload. The refs are hashed, so a
     * repository with tens of thousands of them keeps a short string. Pure.
     */
    static String refsFingerprint(ProcessRunner.Result head, ProcessRunner.Result refs, String shallow) {
        boolean headKnown = head.ok() || (head.exit() == 1 && head.err().isBlank() && !head.outTruncated());
        boolean refsKnown = refs.ok()
                ? !refs.outTruncated()
                : refs.exit() == 1
                        && refs.out().isEmpty()
                        && refs.err().isBlank()
                        && !refs.outTruncated()
                        && !refs.errTruncated();
        if (!headKnown || !refsKnown) {
            return "";
        }
        return "HEAD=" + head.out().strip() + "\nshallow=" + shallow + "\nrefs=" + sha256(refs.out());
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            return text; // every JDK has SHA-256
        }
    }

    /**
     * The shallow boundary of {@code root}'s repository: a hash of its {@code shallow} file (which
     * {@code fetch --deepen} and {@code --unshallow} rewrite without moving a ref), {@code "-"} when it has
     * none. For a repository on a remote host, whose file is not at hand, only whether it is shallow.
     */
    private static String shallowState(Path root) {
        ProcessRunner.Result r = git(root, QUICK, "rev-parse", "--is-shallow-repository", "--git-path", "shallow");
        if (!r.ok()) {
            return "?";
        }
        List<String> lines = r.out().lines().map(String::strip).toList();
        if (lines.isEmpty() || !"true".equals(lines.get(0))) {
            return "-";
        }
        if (!isLocal(root) || lines.size() < 2) {
            return "shallow";
        }
        try {
            return sha256(Files.readString(root.resolve(lines.get(1))));
        } catch (IOException | RuntimeException unreadable) {
            return "shallow";
        }
    }

    /** Lists tag short-names, sorted as returned by Git, and posts them on the FX thread. */
    public void tags(Path root, Consumer<List<String>> onResult) {
        submit(exec, () -> {
            List<String> tags = List.of();
            if (gitAvailable(root) && root != null) {
                ProcessRunner.Result r = git(
                        root, QUICK, "for-each-ref", "--format=%(refname:short)", "--sort=-creatordate", "refs/tags");
                if (r.ok()) {
                    tags = r.out()
                            .lines()
                            .map(String::strip)
                            .filter(s -> !s.isEmpty())
                            .toList();
                }
            }
            List<String> posted = tags;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /** The remote URL to show in the branch popup: {@code origin}'s if present, else the first remote's. */
    private String remoteUrl(Path root) {
        ProcessRunner.Result origin = git(root, QUICK, "remote", "get-url", "origin");
        if (origin.ok() && !origin.out().strip().isEmpty()) {
            return origin.out().strip();
        }
        ProcessRunner.Result remotes = git(root, QUICK, "remote");
        if (remotes.ok()) {
            for (String line : remotes.out().split("\n")) {
                String name = line.strip();
                if (!name.isEmpty()) {
                    ProcessRunner.Result url = git(root, QUICK, "remote", "get-url", name);
                    if (url.ok() && !url.out().strip().isEmpty()) {
                        return url.out().strip();
                    }
                }
            }
        }
        return "";
    }

    /** Local branches with upstream + ahead/behind, from one {@code for-each-ref} (tab-separated fields). */
    private List<BranchInfo> localBranches(Path root) {
        List<BranchInfo> out = new ArrayList<>();
        ProcessRunner.Result r = git(
                root,
                QUICK,
                "for-each-ref",
                "--format=%(refname:short)\t%(upstream:short)\t%(upstream:track)",
                "refs/heads");
        if (r.ok()) {
            for (String line : r.out().split("\n")) {
                if (line.isBlank()) {
                    continue;
                }
                String[] f = line.split("\t", -1);
                String name = f[0].strip();
                if (name.isEmpty()) {
                    continue;
                }
                String upstream = f.length > 1 ? f[1].strip() : "";
                String track = f.length > 2 ? f[2] : "";
                int[] ab = parseTrack(track);
                out.add(new BranchInfo(name, upstream, ab[0], ab[1], track.contains("gone")));
            }
        }
        return out;
    }

    /** Remote branch short-names (e.g. {@code origin/feature/x}); the {@code <remote>/HEAD} pointer is
     *  dropped (its {@code %(refname:short)} collapses to just {@code origin}, a bogus branch). */
    private List<String> remoteBranchNames(Path root) {
        List<String> names = new ArrayList<>();
        ProcessRunner.Result r = git(root, QUICK, "for-each-ref", "--format=%(refname)", "refs/remotes");
        if (r.ok()) {
            for (String line : r.out().split("\n")) {
                String ref = line.strip();
                if (ref.isEmpty() || ref.endsWith("/HEAD") || !ref.startsWith("refs/remotes/")) {
                    continue;
                }
                names.add(ref.substring("refs/remotes/".length()));
            }
        }
        return names;
    }

    private static final Pattern TRACK_AHEAD = Pattern.compile("ahead (\\d+)");
    private static final Pattern TRACK_BEHIND = Pattern.compile("behind (\\d+)");

    /** Parses git's {@code %(upstream:track)} (e.g. {@code "[ahead 2, behind 153]"}) → {@code {ahead, behind}}. */
    static int[] parseTrack(String track) {
        int ahead = 0;
        int behind = 0;
        if (track != null) {
            Matcher a = TRACK_AHEAD.matcher(track);
            if (a.find()) {
                ahead = Integer.parseInt(a.group(1));
            }
            Matcher b = TRACK_BEHIND.matcher(track);
            if (b.find()) {
                behind = Integer.parseInt(b.group(1));
            }
        }
        return new int[] {ahead, behind};
    }

    // --- remotes, work trees, ref comparison -----------------------------------------------------

    /** The names of the repository's remotes, in git's order. Runs on the calling (service) thread. */
    private static List<String> remoteNamesNow(Path root) {
        ProcessRunner.Result r = git(root, QUICK, "remote");
        return r.ok()
                ? r.out().lines().map(String::strip).filter(n -> !n.isEmpty()).toList()
                : List.of();
    }

    /** Lists the remotes with their URLs ({@code git remote -v}), posted on the FX thread. */
    public void remotes(Path root, Consumer<List<GitRemotes.Remote>> onResult) {
        submit(exec, () -> {
            List<GitRemotes.Remote> remotes = List.of();
            if (gitAvailable(root) && root != null) {
                ProcessRunner.Result r = git(root, QUICK, "remote", "-v");
                if (r.ok()) {
                    remotes = GitRemotes.parse(r.out());
                }
            }
            List<GitRemotes.Remote> posted = remotes;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /** The remote a push of {@code branch} goes to ({@link #pushRemote}), posted on the FX thread. */
    public void pushRemoteOf(Path root, String branch, Consumer<String> onResult) {
        submit(exec, () -> {
            String remote = "origin";
            if (gitAvailable(root) && root != null) {
                ProcessRunner.Result config = git(root, QUICK, "config", "--list", "-z");
                remote = pushRemote(config.ok() ? config.out() : "", branch, remoteNamesNow(root));
            }
            String posted = remote;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /** Lists the repository's work trees ({@code git worktree list --porcelain}), posted on the FX thread. */
    public void worktrees(Path root, Consumer<List<GitWorktrees.Worktree>> onResult) {
        submit(exec, () -> {
            List<GitWorktrees.Worktree> trees = List.of();
            if (gitAvailable(root) && root != null) {
                ProcessRunner.Result r = git(root, QUICK, "worktree", "list", "--porcelain");
                if (r.ok()) {
                    trees = GitWorktrees.parse(r.out());
                }
            }
            List<GitWorktrees.Worktree> posted = trees;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * How many commits of local {@code branch} are not reachable from {@code HEAD} — what deleting it would
     * leave without a branch, as far as the checked-out one is concerned. {@code -1} when it cannot be told.
     */
    public void unmergedCount(Path root, String branch, Consumer<Integer> onResult) {
        submit(exec, () -> {
            int count = -1;
            String range = "HEAD..refs/heads/" + branch;
            if (gitAvailable(root) && root != null && GitSafety.isSafeRevision(range)) {
                List<String> args = new ArrayList<>(List.of("rev-list", "--count"));
                args.addAll(GitSafety.revisionArgs(endOfOptions(root), range));
                ProcessRunner.Result r = git(root, QUICK, args.toArray(String[]::new));
                if (r.ok()) {
                    try {
                        count = Integer.parseInt(r.out().strip());
                    } catch (NumberFormatException notACount) {
                        count = -1;
                    }
                }
            }
            int posted = count;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * The messages of the commits on {@code HEAD} that {@code base} does not have ({@code git log
     * base..HEAD}), newest first, at most {@code max} — what a pull request from this branch would contain.
     * Each is {@code {subject, body}}. Empty when {@code base} is not a safe revision or git fails.
     */
    public void commitMessagesSince(Path root, String base, int max, Consumer<List<String[]>> onResult) {
        submit(exec, () -> {
            List<String[]> commits = new ArrayList<>();
            String range = base + "..HEAD";
            if (gitAvailable(root)
                    && root != null
                    && base != null
                    && !base.isBlank()
                    && GitSafety.isSafeRevision(range)) {
                List<String> args = new ArrayList<>(
                        List.of("log", "--no-color", "--max-count=" + Math.max(1, max), "--format=%s%x00%b%x1e"));
                args.addAll(GitSafety.revisionArgs(endOfOptions(root), range));
                ProcessRunner.Result r = git(root, QUICK, args.toArray(String[]::new));
                if (r.ok()) {
                    for (String record : r.out().split("\036")) {
                        String[] parts = record.strip().split("\0", 2);
                        if (!parts[0].isBlank()) {
                            commits.add(new String[] {parts[0].strip(), parts.length > 1 ? parts[1].strip() : ""});
                        }
                    }
                }
            }
            Platform.runLater(() -> onResult.accept(commits));
        });
    }

    /**
     * Lists the files that differ between two revisions ({@code git diff --name-status <left> <right>}) — the
     * ref↔ref form of {@link #workingTreeDiff}, with the same result type, limit and disabled rename
     * detection, so one review surface serves both.
     */
    public void refDiff(Path root, String left, String right, Consumer<WorkingTreeDiff> onResult) {
        submit(exec, () -> {
            WorkingTreeDiff result = new WorkingTreeDiff(List.of(), false, "Git is not available");
            if (gitAvailable(root) && root != null) {
                if (!GitSafety.isSafeRevision(left) || !GitSafety.isSafeRevision(right)) {
                    result = new WorkingTreeDiff(
                            List.of(),
                            false,
                            "Unsafe revision name: " + (GitSafety.isSafeRevision(left) ? right : left));
                } else {
                    List<String> args = new ArrayList<>(
                            List.of(GitSafety.LITERAL_PATHSPECS, "diff", "--name-status", "-z", "--no-renames"));
                    args.addAll(GitSafety.revisionArgs(endOfOptions(root), left, right));
                    args.add("--");
                    ProcessRunner.Result changed = git(root, QUICK, args.toArray(String[]::new));
                    result = changed.ok()
                            ? mergeWorkingTreeDiff(changed.out(), "", MAX_WORKING_TREE_DIFF_FILES)
                            : new WorkingTreeDiff(List.of(), false, changed.message());
                }
            }
            WorkingTreeDiff posted = result;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    // --- clone -----------------------------------------------------------------------------------

    /**
     * {@code clone --progress -- <url> <destination>}. The URL is pasted text: without the {@code --} a value
     * beginning with {@code -} is an option, and {@code --upload-pack=<program>} runs that program.
     * {@code --progress} because git only reports progress to a terminal unless told to, and the clone is
     * streamed into the Git console ({@link #gitStreamed}) — as are fetch, pull and push
     * ({@link #withProgress}).
     */
    static String[] cloneArgs(String url, String destination) {
        return cloneArgs(url, destination, CloneOptions.NONE);
    }

    /**
     * What the clone form can ask for beyond a URL and a folder.
     *
     * @param depth {@code --depth}: how many commits of history to fetch; 0 or less for all of it
     * @param branch {@code --branch}: the branch (or tag) to check out; blank for the remote's default
     * @param recurseSubmodules {@code --recurse-submodules}: also clone the submodules
     */
    public record CloneOptions(int depth, String branch, boolean recurseSubmodules) {
        public static final CloneOptions NONE = new CloneOptions(0, "", false);

        public CloneOptions {
            branch = branch == null ? "" : branch.strip();
        }
    }

    /**
     * {@link #cloneArgs(String, String)} with {@code options}. The branch is typed text like the URL: it is
     * given as {@code --branch=<name>}, one argument, so a name beginning with {@code -} stays a value.
     */
    static String[] cloneArgs(String url, String destination, CloneOptions options) {
        List<String> args = new ArrayList<>(List.of("clone", "--progress"));
        if (options.depth() > 0) {
            args.add("--depth=" + options.depth());
        }
        if (!options.branch().isEmpty()) {
            args.add("--branch=" + options.branch());
        }
        if (options.recurseSubmodules()) {
            args.add("--recurse-submodules");
        }
        args.addAll(List.of("--", url == null ? "" : url, destination));
        return args.toArray(String[]::new);
    }

    /**
     * Clones {@code url} into {@code destination} (an absolute target path that must not yet exist; its
     * parent must). Runs off the FX thread with the network timeout — the user's git handles
     * credentials/SSH. Posts the {@link ProcessRunner.Result} on the FX thread.
     *
     * <p>A destination on a remote host is cloned by that host's git, from the host: its network, its SSH
     * keys and credential helpers. Nothing passes through this machine.
     */
    public void clone(String url, Path destination, Consumer<ProcessRunner.Result> onResult) {
        clone(url, destination, CloneOptions.NONE, onResult);
    }

    /** {@link #clone(String, Path, Consumer)} with a depth, a branch and/or submodules ({@link CloneOptions}). */
    public void clone(String url, Path destination, CloneOptions options, Consumer<ProcessRunner.Result> onResult) {
        submit(networkExec, () -> {
            ProcessRunner.Result r;
            Path parent = destination.toAbsolutePath().getParent();
            if (!gitAvailable(parent)) {
                r = NOT_INSTALLED;
            } else {
                r = userCommand(
                        networkCommands,
                        () -> gitStreamed(parent, NETWORK, cloneArgs(url, gitPath(destination), options)));
            }
            Platform.runLater(() -> onResult.accept(r));
        });
    }

    /**
     * Creates a repository in {@code dir} ({@code git init}).
     *
     * <p>Runs <em>in</em> {@code dir} rather than a repo root, like {@link #clone}: this is one of the two
     * commands whose whole point is that there is no repository yet.
     *
     * <p>The already-a-repo check happens here, on the service thread, precisely because answering it means
     * running {@code git rev-parse} — doing that from the caller would block the FX thread. {@code existing}
     * is non-null when {@code dir} already sits inside a repository, in which case nothing was run: nesting
     * a repo inside another is nearly always a mistake and awkward to undo.
     *
     * @param onResult receives the {@code git init} result and, when refused, the enclosing repo's root
     */
    public void init(Path dir, BiConsumer<ProcessRunner.Result, Path> onResult) {
        submit(exec, () -> {
            Path abs = dir.toAbsolutePath();
            if (!gitAvailable(abs)) {
                Platform.runLater(() -> onResult.accept(NOT_INSTALLED, null));
                return;
            }
            Path existing = resolveRoot(abs);
            if (existing != null) {
                Platform.runLater(() -> onResult.accept(new ProcessRunner.Result(-1, "", ""), existing));
                return;
            }
            ProcessRunner.Result r = userCommand(localCommands, () -> gitLogged(abs, MUTATION, "init"));
            if (r.ok()) {
                invalidateCaches(); // the cached "not a repo" for this folder is now wrong
            }
            Platform.runLater(() -> onResult.accept(r, null));
        });
    }

    // --- mutations (run a command, post the raw result for status/error reporting) ---------------

    /**
     * Installs the sink that receives every command run through this section — the ones the user actually
     * asked for. The read paths ({@code status}/{@code diff}/{@code log}/{@code blame}/…) deliberately stay
     * off it: they re-run on every tab switch, focus-regain and save, and would bury the commit or push the
     * user opened the console to read.
     */
    public void setCommandLog(CommandLog log) {
        this.commandLog = log == null ? CommandLog.none() : log;
    }

    /**
     * Network operations that leave the working tree alone (fetch/push). They run on their own lane, so a
     * slow or unreachable remote never holds up status and gutter refreshes — but they start only after the
     * local commands requested before them ({@link #submitNetworkInRequestOrder}). A {@link #PUSH_REMOTE}
     * among {@code args} is resolved here, when the command starts.
     */
    public void runNetwork(Path root, Consumer<ProcessRunner.Result> onResult, String... args) {
        userNetworkCommandIn(root);
        submitNetworkInRequestOrder(() -> {
            ProcessRunner.Result r = gitAvailable(root) && root != null
                    ? userCommand(
                            networkCommands, () -> gitStreamed(root, NETWORK, withProgress(withPushRemote(root, args))))
                    : NOT_INSTALLED;
            Platform.runLater(() -> onResult.accept(r));
        });
    }

    /** Runs a working-tree mutation on the service's serial command executor. */
    public void runWorktreeMutation(Path root, Consumer<ProcessRunner.Result> onResult, String... args) {
        runWorktreeMutation(exec, localCommands, root, MUTATION, Collections.singletonList(args), null, onResult);
    }

    /** Runs several related working-tree commands as one serial executor job. */
    public void runWorktreeMutation(Path root, List<String[]> commands, Consumer<ProcessRunner.Result> onResult) {
        runWorktreeMutation(exec, localCommands, root, MUTATION, commands, null, onResult);
    }

    /** Network form used by pull; fetch and push do not need the working-tree boundary. */
    public void runNetworkWorktreeMutation(Path root, Consumer<ProcessRunner.Result> onResult, String... args) {
        userNetworkCommandIn(root);
        runWorktreeMutation(
                networkExec, networkCommands, root, NETWORK, Collections.singletonList(args), null, onResult);
    }

    // --- auto-fetch (a background network command) ---------------------------------------------------

    /** Repositories the user ran a fetch, pull or push in during this session (every window's). */
    private static final Set<Path> USER_NETWORK_ROOTS = ConcurrentHashMap.newKeySet();

    private void userNetworkCommandIn(Path root) {
        if (root != null) {
            USER_NETWORK_ROOTS.add(root.toAbsolutePath().normalize());
        }
        // The user's command goes first: a background fetch in its way is stopped, not waited for.
        ProcessRunner.Cancellation background = autoFetchCommand;
        if (background != null) {
            background.cancel();
        }
    }

    /**
     * Whether the user has run a fetch, pull or push in {@code root} since Editora started — i.e. has already
     * chosen to let this repository's transport configuration run. One of the two things that allow an
     * automatic fetch there (the other is a trusted folder); see {@link GitSafety#autoFetchEnv}.
     */
    public boolean userRanNetworkCommandIn(Path root) {
        return root != null && USER_NETWORK_ROOTS.contains(root.toAbsolutePath().normalize());
    }

    /** A background fetch gives up long before a user's would: nobody is waiting for it. */
    static final Duration AUTO_FETCH = Duration.ofMinutes(2);

    /** The background fetch now running, or null. */
    private volatile ProcessRunner.@Nullable Cancellation autoFetchCommand;

    /** Whether a user command is running or waiting on the network lane. */
    public boolean networkBusy() {
        return networkCommands.get() > 0
                || pendingNetwork.get() > 0
                || parkedMutations.get() > 0
                || autoFetchCommand != null;
    }

    /**
     * {@code git fetch --prune} of {@code root} on Editora's own initiative ("Fetch automatically"). A
     * background command in every respect: the hardened argv of a background read, never logged to the Git
     * console, never prompting — no terminal, no askpass program, no credential-manager window, ssh in batch
     * mode ({@link GitSafety#autoFetchEnv}) — and stopped the moment the user starts a network command of
     * their own. It does not run at all while one is running or queued.
     *
     * <p>A repository on a remote host is fetched by the host's git, from the host, as the user's own fetch
     * is: the same batch-mode environment, and an ssh command the host's login profile exports is left alone
     * as a local one is ({@link #hostExportsSsh}).
     *
     * <p>{@code onResult} gets the result on the FX thread, or {@code null} when nothing was run (git missing,
     * the lane busy, the window closing).
     */
    public void autoFetch(Path root, Consumer<ProcessRunner.Result> onResult) {
        if (root == null || networkBusy()) {
            Platform.runLater(() -> onResult.accept(null));
            return;
        }
        ProcessRunner.Cancellation cancel = new ProcessRunner.Cancellation();
        autoFetchCommand = cancel;
        boolean queued = submit(networkExec, () -> {
            ProcessRunner.Result result = null;
            try {
                if (gitAvailable(root) && pendingNetwork.get() == 0 && !cancel.cancelled()) {
                    // The user's own ssh command — configured or exported — is left alone; only when there is
                    // none does Editora name one, to put ssh in batch mode.
                    boolean ownSsh = git(root, QUICK, "config", "--get", "core.sshCommand")
                            .ok();
                    Map<String, String> inherited = isLocal(root)
                            ? System.getenv()
                            : (hostExportsSsh(root) ? Map.of("GIT_SSH_COMMAND", "(the host's)") : Map.of());
                    List<String> argv = new ArrayList<>(commandFor(root));
                    argv.addAll(GitSafety.BACKGROUND_CONFIG);
                    argv.addAll(GitSafety.AUTO_FETCH_CONFIG);
                    argv.addAll(List.of("fetch", "--prune", "--quiet"));
                    result = ProcessRunner.run(
                            root, AUTO_FETCH, argv, GitSafety.autoFetchEnv(inherited, ownSsh, batchSsh(root)), cancel);
                }
            } finally {
                autoFetchCommand = null;
            }
            ProcessRunner.Result posted = result;
            Platform.runLater(() -> onResult.accept(posted));
        });
        if (!queued) {
            autoFetchCommand = null;
        }
    }

    /**
     * Whether a command on {@code root}'s host sees an exported {@code GIT_SSH_COMMAND} or {@code GIT_SSH}:
     * what the host's login profile sets reaches every command there, and must not be replaced by Editora's
     * batch-mode one. Asked of the host, off the FX thread.
     */
    private static boolean hostExportsSsh(Path root) {
        return ProcessRunner.run(
                        root, QUICK, List.of("sh", "-c", "[ -n \"${GIT_SSH_COMMAND:-}${GIT_SSH:-}\" ]"), READ_ENV)
                .ok();
    }

    // --- the Commit window's reads ---------------------------------------------------------------------

    /**
     * The commit {@code HEAD} names, for amending or undoing it.
     *
     * @param parents its parents' hashes: none for a root commit, two or more for a merge
     * @param message the whole message ({@code %B})
     * @param upstream the branch's upstream ({@code origin/main}), or {@code ""} when it has none
     * @param pushed whether the upstream already contains this commit — rewriting it then needs a force push
     */
    public record HeadCommit(
            String hash,
            String shortHash,
            String subject,
            List<String> parents,
            String message,
            String upstream,
            boolean pushed) {}

    /** The {@link HeadCommit}, or {@code null} on a branch with no commits yet. Posts on the FX thread. */
    public void headCommit(Path root, Consumer<HeadCommit> onResult) {
        submit(exec, () -> {
            HeadCommit head = gitAvailable(root) && root != null ? headCommitNow(root) : null;
            Platform.runLater(() -> onResult.accept(head));
        });
    }

    private static @Nullable HeadCommit headCommitNow(Path root) {
        ProcessRunner.Result r = git(root, QUICK, "log", "-1", "--no-color", "--format=%H%x00%h%x00%P%x00%s%x00%B");
        String[] parts = r.ok() ? r.out().split("\0", 5) : new String[0];
        if (parts.length < 5 || parts[0].isBlank()) {
            return null;
        }
        List<String> parents =
                parts[2].isBlank() ? List.of() : List.of(parts[2].strip().split(" "));
        ProcessRunner.Result tracking =
                git(root, QUICK, "rev-parse", "--abbrev-ref", "--symbolic-full-name", "@{upstream}");
        String upstream = tracking.ok() ? tracking.out().strip() : "";
        boolean pushed = !upstream.isEmpty()
                && git(root, QUICK, "merge-base", "--is-ancestor", "HEAD", "@{upstream}")
                        .ok();
        return new HeadCommit(
                parts[0].strip(), parts[1], parts[3], parents, parts[4].stripTrailing(), upstream, pushed);
    }

    /** The largest commit template read into the message box. */
    static final long TEMPLATE_MAX_BYTES = 64 * 1024;

    /**
     * The repository's commit template and comment character.
     *
     * @param text the content of the {@code commit.template} file, or {@code ""} when none is configured (or
     *     it cannot be read)
     * @param commentChar {@code core.commentChar}; {@code #} unless configured
     */
    public record CommitTemplate(String text, char commentChar) {
        public static final CommitTemplate NONE = new CommitTemplate("", '#');

        public boolean configured() {
            return !text.isEmpty();
        }
    }

    /** Reads {@link CommitTemplate} for {@code root}. Posts on the FX thread. */
    public void commitTemplate(Path root, Consumer<CommitTemplate> onResult) {
        submit(exec, () -> {
            CommitTemplate template =
                    gitAvailable(root) && root != null ? commitTemplateNow(root) : CommitTemplate.NONE;
            Platform.runLater(() -> onResult.accept(template));
        });
    }

    private static CommitTemplate commitTemplateNow(Path root) {
        ProcessRunner.Result comment = git(root, QUICK, "config", "--get", "core.commentChar");
        String configured = comment.ok() ? comment.out().strip() : "";
        char commentChar = configured.length() == 1 ? configured.charAt(0) : '#';
        // --type=path expands "~/"; a relative path is relative to the top of the work tree, as for git.
        ProcessRunner.Result path = git(root, QUICK, "config", "--type=path", "--get", "commit.template");
        String name = path.ok() ? path.out().strip() : "";
        if (name.isEmpty()) {
            return new CommitTemplate("", commentChar);
        }
        try {
            Path file = root.resolve(name);
            // A regular file of a sane size: the name comes from configuration, and a device or a pipe would
            // never finish reading.
            if (Files.isRegularFile(file) && Files.size(file) <= TEMPLATE_MAX_BYTES) {
                return new CommitTemplate(Files.readString(file).replace("\r\n", "\n"), commentChar);
            }
        } catch (IOException | RuntimeException unreadable) {
            // Not UTF-8, not readable, not a valid path: no template, exactly as if none were configured.
        }
        return new CommitTemplate("", commentChar);
    }

    /**
     * Lines added and deleted per file, for the staged and for the unstaged changes: one
     * {@code diff --numstat} each. A background read (no external diff driver, no textconv). An unreadable
     * side is simply empty. Posts on the FX thread.
     */
    public void lineCounts(Path root, Consumer<GitNumstat.Changes> onResult) {
        submit(exec, () -> {
            GitNumstat.Changes changes = GitNumstat.Changes.NONE;
            if (gitAvailable(root) && root != null) {
                ProcessRunner.Result staged = git(root, QUICK, "diff", "--cached", "--numstat", "-z");
                ProcessRunner.Result unstaged = git(root, QUICK, "diff", "--numstat", "-z");
                changes = new GitNumstat.Changes(
                        staged.ok() ? GitNumstat.parse(staged.out()) : Map.of(),
                        unstaged.ok() ? GitNumstat.parse(unstaged.out()) : Map.of());
            }
            GitNumstat.Changes posted = changes;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * The staged changes as one unified diff ({@code git diff --cached}), or {@code null} when it cannot be
     * read. A read made on the user's behalf but with no need for the repository's diff drivers, so it takes
     * the hardened background path.
     */
    public void stagedDiff(Path root, Consumer<String> onResult) {
        submit(exec, () -> {
            ProcessRunner.Result r = gitAvailable(root) && root != null ? git(root, QUICK, "diff", "--cached") : null;
            String posted = r != null && r.ok() ? r.out() : null;
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * What a pull request from {@code HEAD} into {@code base} changes, as one unified diff ({@code git diff
     * base...HEAD}: from where the branch forked, committed changes only), or {@code null} when {@code base} is not
     * a safe revision or the diff cannot be read. The hardened background path, like {@link #stagedDiff}.
     */
    public void branchDiff(Path root, String base, Consumer<@Nullable String> onResult) {
        submit(exec, () -> {
            String range = base + "...HEAD";
            String posted = null;
            if (gitAvailable(root)
                    && root != null
                    && base != null
                    && !base.isBlank()
                    && GitSafety.isSafeRevision(range)) {
                List<String> args = new ArrayList<>(List.of("diff", "--no-color"));
                args.addAll(GitSafety.revisionArgs(endOfOptions(root), range));
                args.add("--");
                ProcessRunner.Result r = git(root, QUICK, args.toArray(String[]::new));
                posted = r.ok() ? r.out() : null;
            }
            String result = posted;
            Platform.runLater(() -> onResult.accept(result));
        });
    }

    /**
     * Applies a generated patch after first checking it against the current worktree/index. The check and
     * mutation share the service's serial executor, so a stale diff fails cleanly instead of applying to a
     * different file state. {@code cached} targets the index; otherwise the working tree is targeted.
     */
    public void applyPatch(Path root, String patch, boolean cached, Consumer<ProcessRunner.Result> onResult) {
        byte[] bytes = (patch == null ? "" : patch).getBytes(StandardCharsets.UTF_8);
        applyPatch(root, bytes, cached, false, onResult);
    }

    /**
     * Applies {@code patch} — the patch file's own bytes, so a patch of Latin-1 or CRLF text reaches git as
     * it was written — to the working tree, or to the index only ({@code cached}).
     *
     * <p>Plain: {@code git apply --check} first, then the apply, as one job; a patch that does not fit
     * applies nothing and the result carries git's reason. {@code threeWay} ({@code --3way}) is the fallback
     * for such a patch: git merges it against the blobs it names, which can leave conflict markers and then
     * exits 1 having written the files ({@link PatchOutcome#CONFLICTS}). There is no pre-flight for it —
     * {@code --check --3way} succeeds for a patch that will conflict. Without {@code cached} a three-way
     * apply also updates the index, as git defines it.
     */
    public void applyPatch(
            Path root, byte[] patch, boolean cached, boolean threeWay, Consumer<ProcessRunner.Result> onResult) {
        List<String> base = new ArrayList<>();
        base.add("apply");
        if (threeWay) {
            base.add("--3way");
        }
        if (cached) {
            base.add("--cached");
        }
        List<String> check = new ArrayList<>(base);
        check.add("--check");
        byte[] input = patch == null ? new byte[0] : patch.clone();
        // A mutation like any other: it waits for the working tree and keeps its place behind a pull.
        runWorktreeJob(
                exec,
                localCommands,
                root,
                lane -> {
                    if (threeWay) {
                        return gitWithInput(root, input, base, userEnv(root));
                    }
                    ProcessRunner.Result checked = gitWithInput(root, input, check, userEnv(root));
                    return checked.ok() ? gitWithInput(root, input, base, userEnv(root)) : checked;
                },
                onResult);
    }

    /** A patch read from git: its bytes, or why there are none. */
    public record PatchText(byte[] bytes, @Nullable String error) {
        public boolean ok() {
            return error == null;
        }

        /** The patch as text (patches are UTF-8 unless the files in them are not). */
        public String text() {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    /**
     * The staged ({@code git diff --cached}) or unstaged ({@code git diff}) changes as a patch that
     * {@code git apply} takes back: {@code --binary} so a changed image is carried rather than replaced by
     * "Binary files differ". A background read — no external diff driver, no textconv.
     */
    public void diffPatch(Path root, boolean staged, Consumer<PatchText> onResult) {
        List<String> args = new ArrayList<>(List.of("diff", "--binary"));
        if (staged) {
            args.add("--cached");
        }
        readPatch(root, args, onResult);
    }

    /** One commit as a mailbox patch with its message and author ({@code git format-patch -1 --stdout}). */
    public void commitPatch(Path root, String hash, Consumer<PatchText> onResult) {
        if (!GitSafety.isSafeRevision(hash)) {
            Platform.runLater(() -> onResult.accept(new PatchText(new byte[0], "invalid revision")));
            return;
        }
        List<String> args = new ArrayList<>(List.of("format-patch", "-1", "--stdout"));
        args.addAll(GitSafety.revisionArgs(endOfOptions(root), hash));
        readPatch(root, args, onResult);
    }

    private void readPatch(Path root, List<String> args, Consumer<PatchText> onResult) {
        submit(exec, () -> {
            PatchText posted;
            if (!gitAvailable(root) || root == null) {
                posted = new PatchText(new byte[0], NOT_INSTALLED.err());
            } else {
                ProcessRunner.BytesResult r = ProcessRunner.runBytes(
                        root, QUICK, backgroundArgv(root, args.toArray(String[]::new)), READ_ENV);
                posted = !r.ok()
                        ? new PatchText(
                                new byte[0], r.err() == null ? "" : r.err().strip())
                        : r.outTruncated()
                                ? new PatchText(new byte[0], OUTPUT_TOO_LARGE)
                                : new PatchText(r.out(), null);
            }
            Platform.runLater(() -> onResult.accept(posted));
        });
    }

    /**
     * Replaces {@code path}'s index entry with exactly {@code newBlob} and publishes the result only if the
     * real index bytes and the path's blob still match the displayed snapshot. Hunk staging uses this instead
     * of a text patch: the caller builds the desired blob <em>bytes</em> with the original line terminators
     * and charset intact, so a CRLF blob stages cleanly (an LF-only patch never applied to it) and a Latin-1
     * blob cannot have UTF-8 bytes spliced into it. {@code hash-object --no-filters} stores the bytes verbatim
     * and {@code update-index --cacheinfo} points the entry at them in a private index, keeping the entry's
     * existing file mode; a path new to the index gets the mode of the working file ({@link #newEntryMode}). The standard index.lock makes publication a compare-and-swap with external Git
     * processes rather than a check followed by a race window.
     */
    public void stageBlob(
            Path root, String path, BlobResult expectedBlob, byte[] newBlob, Consumer<ProcessRunner.Result> onResult) {
        byte[] body = newBlob == null ? new byte[0] : newBlob.clone();
        runWorktreeJob(exec, localCommands, root, lane -> stageBlobNow(root, path, expectedBlob, body), onResult);
    }

    /**
     * Removes {@code path}'s index entry under the same compare-and-swap as {@link #stageBlob}. A hunk action
     * whose result is "the path is not in the index" — unstaging a newly added file, staging the deletion of
     * a file that is gone from the working tree — cannot be expressed as a blob: writing an empty one left
     * the path staged as an empty (or one-newline) file.
     */
    public void removeIndexEntry(
            Path root, String path, BlobResult expectedBlob, Consumer<ProcessRunner.Result> onResult) {
        runWorktreeJob(exec, localCommands, root, lane -> stageBlobNow(root, path, expectedBlob, null), onResult);
    }

    private static final Pattern OBJECT_ID = Pattern.compile("[0-9a-f]{40,64}");

    /** A path's index entry: {@code id} is a blob id, {@link #MISSING} or {@link #CONFLICT}. */
    private record IndexEntry(String mode, String id) {
        static final String MISSING = "MISSING";
        static final String CONFLICT = "CONFLICT";

        boolean found() {
            return !MISSING.equals(id) && !CONFLICT.equals(id);
        }
    }

    /** Writes {@code body} as a blob and points {@code path} at it in the index named by {@code env}. */
    private ProcessRunner.Result writeIndexEntry(
            Path root, String path, IndexEntry entry, byte[] body, Map<String, String> env) {
        // An existing entry's bytes were rebuilt from its own blob and are stored verbatim. A path that is new
        // to the index gets the working file's bytes, which Git must clean exactly as `git add` would
        // (core.autocrlf, a clean filter): stored verbatim, a new CRLF file would be committed with CRLF in a
        // repository that normalises line endings.
        //
        // A new symbolic link is not text to pick hunks from: its blob is the link's target, verbatim, which
        // is what `git add` records. Staging the bytes read through it would commit a copy of the target.
        byte[] linkTarget = entry.found() ? null : symlinkTarget(root, path);
        ProcessRunner.Result hashed = gitWithInput(
                root,
                linkTarget != null ? linkTarget : body,
                entry.found() || linkTarget != null
                        ? List.of("hash-object", "-w", "--no-filters", "--stdin")
                        : List.of("hash-object", "-w", "--stdin", "--path=" + path),
                userEnv(root));
        String id = hashed.out().strip();
        if (!hashed.ok() || !OBJECT_ID.matcher(id).matches()) {
            return hashed.ok() ? new ProcessRunner.Result(1, "", "Git returned no blob id") : hashed;
        }
        String mode = entry.found() ? entry.mode() : newEntryMode(root, path);
        return gitWithInput(
                root, new byte[0], List.of("update-index", "--add", "--cacheinfo", mode + "," + id + "," + path), env);
    }

    /** Git's three modes for a blob entry. */
    static final String MODE_FILE = "100644";

    static final String MODE_EXECUTABLE = "100755";
    static final String MODE_SYMLINK = "120000";

    /**
     * The mode {@code git add} would give a path that is new to the index. Hunk staging used to record every
     * new file as {@link #MODE_FILE}, so a new script staged through the diff viewer was committed without its
     * executable bit. {@code ownerExecutable} is the owner's execute permission where the file system has one
     * (never on Windows, where every file "is executable"); {@code fileModeTrusted} is {@code core.fileMode}.
     * Pure — unit-tested.
     */
    static String newEntryMode(boolean symlink, boolean ownerExecutable, boolean fileModeTrusted) {
        if (symlink) {
            return MODE_SYMLINK;
        }
        return ownerExecutable && fileModeTrusted ? MODE_EXECUTABLE : MODE_FILE;
    }

    private static String newEntryMode(Path root, String path) {
        Path file;
        try {
            file = root.resolve(path);
        } catch (RuntimeException notAPath) {
            return MODE_FILE;
        }
        if (symlinkTarget(root, path) != null) {
            return MODE_SYMLINK;
        }
        boolean executable = false;
        try {
            PosixFileAttributeView posix = Files.getFileAttributeView(file, PosixFileAttributeView.class);
            executable =
                    posix != null && posix.readAttributes().permissions().contains(PosixFilePermission.OWNER_EXECUTE);
        } catch (IOException | RuntimeException unreadable) {
            // gone since the diff was shown, or no permissions to read: an ordinary file
        }
        if (!executable) {
            return MODE_FILE;
        }
        // Only now is core.fileMode worth a process: false on file systems whose execute bits mean nothing.
        ProcessRunner.Result trusted = git(root, QUICK, "config", "--type=bool", "--get", "core.fileMode");
        boolean fileModeTrusted = !(trusted.ok() && trusted.out().strip().equals("false"));
        return newEntryMode(false, true, fileModeTrusted);
    }

    /**
     * The target of {@code path} as git stores it (forward slashes, UTF-8) when it is a symbolic link in the
     * working tree, else {@code null}. Where links are checked out as plain files ({@code core.symlinks=false},
     * the Windows default) the path is not a link to Java either, and is staged as the file it is.
     */
    private static byte @Nullable [] symlinkTarget(Path root, String path) {
        try {
            Path file = root.resolve(path);
            if (!Files.isSymbolicLink(file)) {
                return null;
            }
            return Files.readSymbolicLink(file).toString().replace('\\', '/').getBytes(StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    /**
     * Copies Git's index {@code from} to {@code to}, replacing it, with the index's time. Git reads a file again when it
     * is as new as the index, for it may have changed in that second to a text as long; a copy newer than its original
     * would take such a file's old text for its own ("racy git").
     */
    public static void copyIndex(Path from, Path to) throws IOException {
        Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
    }

    private ProcessRunner.Result stageBlobNow(Path root, String path, BlobResult expectedBlob, byte @Nullable [] body) {
        if (root == null || path == null || expectedBlob == null) {
            return new ProcessRunner.Result(1, "", "The index changed after this diff was created");
        }
        ProcessRunner.Result indexPathResult = git(root, QUICK, "rev-parse", "--git-path", "index");
        if (!indexPathResult.ok() || indexPathResult.out().isBlank()) {
            return indexPathResult;
        }
        Path index = ExecTargets.forPath(root).toPath(indexPathResult.out().strip());
        if (!index.isAbsolute()) {
            index = root.resolve(index).normalize();
        }
        Path parent = index.getParent();
        if (parent == null) {
            return new ProcessRunner.Result(1, "", "Git index has no parent directory");
        }
        Path temporary = null;
        Path lock = index.resolveSibling(index.getFileName() + ".lock");
        // Only a lock this call created may be removed: an index.lock that already exists belongs to another
        // Git process (a commit in its hooks, say), and deleting it lets that process and the next writer
        // both believe they own the index.
        boolean lockOwned = false;
        try {
            // Hold Git's conventional lock before reading either the preimage or the path identity. Git
            // writers cannot change the index between our comparison and publication while this exists.
            Files.write(lock, new byte[0], StandardOpenOption.CREATE_NEW);
            lockOwned = true;
            boolean originalExists = Files.exists(index);
            byte[] original = originalExists ? Files.readAllBytes(index) : new byte[0];
            BlobResult currentBlob = indexBlobNow(root, path);
            IndexEntry entry = indexEntryNow(root, path);
            if (expectedBlob.found() != currentBlob.found()
                    || !Arrays.equals(expectedBlob.bytes(), currentBlob.bytes())
                    || !expectedBlob.found() && !IndexEntry.MISSING.equals(entry.id())) {
                return new ProcessRunner.Result(1, "", "The index changed after this diff was created");
            }
            temporary = parent.resolve(".editora-index-" + UUID.randomUUID() + ".tmp");
            Map<String, String> env = new HashMap<>(userEnv(root));
            // As the machine running git names it: the index is on that machine.
            env.put("GIT_INDEX_FILE", ExecTargets.forPath(root).toTargetPath(temporary.toAbsolutePath()));
            if (originalExists) {
                Files.write(temporary, original, StandardOpenOption.CREATE_NEW);
                // With the index's time, as for copyIndex: else git takes a file changed in the index's second for
                // unchanged, and the index published below keeps it so.
                Files.setLastModifiedTime(temporary, Files.getLastModifiedTime(index));
            } else {
                ProcessRunner.Result emptyIndex =
                        ProcessRunner.run(root, MUTATION, gitArgv(root, "read-tree", "--empty"), env);
                if (!emptyIndex.ok()) {
                    return emptyIndex;
                }
            }
            ProcessRunner.Result result = body != null
                    ? writeIndexEntry(root, path, entry, body, env)
                    : gitWithInput(root, new byte[0], List.of("update-index", "--force-remove", "--", path), env);
            if (!result.ok()) {
                return result;
            }
            byte[] updated = Files.readAllBytes(temporary);
            Files.write(lock, updated, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            if (originalExists != Files.exists(index)
                    || originalExists && !Arrays.equals(original, Files.readAllBytes(index))) {
                return new ProcessRunner.Result(1, "", "The index changed while applying this hunk");
            }
            // Over SFTP a replacing move can delete the index before renaming: the server-side replacement never does.
            AtomicFileWrite.replaceAtomically(lock, index);
            return result;
        } catch (FileAlreadyExistsException busy) {
            return new ProcessRunner.Result(1, "", "The Git index is busy");
        } catch (IOException failure) {
            return new ProcessRunner.Result(
                    1, "", failure.getMessage() == null ? failure.toString() : failure.getMessage());

        } finally {
            try {
                if (lockOwned) {
                    Files.deleteIfExists(lock);
                }
                if (temporary != null) {
                    Files.deleteIfExists(temporary);
                    Files.deleteIfExists(temporary.resolveSibling(temporary.getFileName() + ".lock"));
                }
            } catch (IOException ignored) {
                // Best-effort cleanup; a retained lock causes Git to refuse rather than corrupt the index.
            }
        }
    }

    static BlobResult indexBlobNow(Path root, String path) {
        // ":0:" names the stage-0 entry outright: ":" + a path that starts with "1:" read as stage 1.
        return blobNow(root, ":0:" + (path == null ? "" : path));
    }

    /** {@code git show <spec>} as raw bytes; a spec that could be read as an option is "not found". */
    private static BlobResult blobNow(Path root, String spec) {
        if (!GitSafety.isSafeBlobSpec(spec)) {
            return new BlobResult(false, new byte[0]);
        }
        List<String> args = new ArrayList<>(List.of("show"));
        args.addAll(GitSafety.revisionArgs(endOfOptions(root), spec));
        ProcessRunner.BytesResult result =
                ProcessRunner.runBytes(root, QUICK, backgroundArgv(root, args.toArray(String[]::new)), READ_ENV);
        return result.ok() && !result.outTruncated()
                ? new BlobResult(true, result.out())
                : new BlobResult(false, new byte[0], result.ok() && result.outTruncated());
    }

    /** The stage-0 index entry of {@code path} (its mode and blob id), or why there is none. */
    private static IndexEntry indexEntryNow(Path root, String path) {
        ProcessRunner.Result result =
                git(root, QUICK, GitSafety.LITERAL_PATHSPECS, "ls-files", "-s", "--", path == null ? "" : path);
        if (!result.ok() || result.out().isBlank()) {
            return new IndexEntry("", IndexEntry.MISSING);
        }
        for (String line : result.out().split("\\R")) {
            int first = line.indexOf(' ');
            int second = first < 0 ? -1 : line.indexOf(' ', first + 1);
            int tab = second < 0 ? -1 : line.indexOf('\t', second + 1);
            if (first > 0
                    && second > first
                    && tab > second
                    && line.substring(second + 1, tab).equals("0")) {
                return new IndexEntry(line.substring(0, first), line.substring(first + 1, second));
            }
        }
        return new IndexEntry("", IndexEntry.CONFLICT);
    }

    /**
     * Queues a working-tree mutation. One runs at a time, whichever lane it arrived on, and in the order the
     * user asked for them.
     *
     * <p>A pull ({@code lane == networkExec}) waits for the working tree on its own lane. A local mutation
     * must not: the local lane also carries every read, so blocking there while a pull sits on a dead
     * connection froze status, gutters, blame and every diff until the pull's ceiling. When the working tree
     * is taken (or an earlier mutation is already parked) the mutation is handed to the network lane, behind
     * the pull, and the local lane moves on.
     */
    private void runWorktreeMutation(
            ExecutorService lane,
            AtomicInteger running,
            Path root,
            Duration timeout,
            List<String[]> commands,
            @Nullable Supplier<String> refusal,
            Consumer<ProcessRunner.Result> onResult) {
        runWorktreeJob(lane, running, root, onLane -> runCommands(onLane, root, timeout, commands, refusal), onResult);
    }

    /**
     * {@link #runWorktreeMutation} for a job that is not a list of commands (a checked patch, a hunk written
     * into the index): it waits for the working tree and keeps its place among the other mutations the same
     * way. {@code job} is given the lane counter it runs under.
     */
    private void runWorktreeJob(
            ExecutorService lane,
            AtomicInteger running,
            Path root,
            Function<AtomicInteger, ProcessRunner.Result> job,
            Consumer<ProcessRunner.Result> onResult) {
        if (lane == networkExec) {
            submitNetworkInRequestOrder(() -> mutateWorktree(running, root, job, onResult, false));
            return;
        }
        submit(lane, () -> {
            if (parkedMutations.get() == 0 && worktreeLock.tryLock()) {
                mutateWorktree(running, root, job, onResult, true);
                return;
            }
            parkedMutations.incrementAndGet();
            boolean queued = submit(networkExec, () -> {
                try {
                    mutateWorktree(networkCommands, root, job, onResult, false);
                } finally {
                    parkedMutations.decrementAndGet();
                }
            });
            if (!queued) {
                parkedMutations.decrementAndGet();
            }
        });
    }

    /**
     * Runs {@code job} holding {@link #worktreeLock} ({@code locked}: the caller already took it) and posts its
     * result on the FX thread.
     */
    private void mutateWorktree(
            AtomicInteger running,
            Path root,
            Function<AtomicInteger, ProcessRunner.Result> job,
            Consumer<ProcessRunner.Result> onResult,
            boolean locked) {
        ProcessRunner.Result result;
        boolean held = locked;
        try {
            if (!held) {
                try {
                    worktreeLock.lockInterruptibly();
                    held = true;
                } catch (InterruptedException closed) {
                    Thread.currentThread().interrupt();
                }
            }
            if (!held) {
                result = new ProcessRunner.Result(-1, "", "interrupted");
            } else if (!gitAvailable(root) || root == null) {
                result = NOT_INSTALLED;
            } else {
                result = userCommand(running, () -> job.apply(running));
            }
        } finally {
            if (held) {
                worktreeLock.unlock();
            }
        }
        ProcessRunner.Result posted = result;
        Platform.runLater(() -> onResult.accept(posted));
    }

    /**
     * {@code commands} one after another; {@code refusal} (may be null) is asked first, with the working tree
     * held: a non-null answer is the reason nothing is run, and becomes the failed result's {@code err}.
     */
    private ProcessRunner.Result runCommands(
            AtomicInteger running,
            Path root,
            Duration timeout,
            List<String[]> commands,
            @Nullable Supplier<String> refusal) {
        String refused = refusal == null ? null : refusal.get();
        if (refused != null) {
            return new ProcessRunner.Result(1, "", refused);
        }
        ProcessRunner.Result combined = new ProcessRunner.Result(0, "", "");
        for (String[] command : commands) {
            // The network lane's commands (pull) are the slow ones: watched as they run.
            ProcessRunner.Result current = running == networkCommands
                    ? gitStreamed(root, timeout, withProgress(command))
                    : gitLogged(root, timeout, command);
            if (combined.ok()) {
                combined = current;
            }
            if (current.cancelled()) {
                return current; // the user stopped the job: its remaining commands do not run
            }
        }
        return combined;
    }

    // --- internals -------------------------------------------------------------------------------

    private static final ProcessRunner.Result NOT_INSTALLED = new ProcessRunner.Result(-1, "", "Git is not installed");

    /** Queues {@code task} on {@code lane}; a task still queued when the window closes is dropped. */
    private boolean submit(ExecutorService lane, Runnable task) {
        try {
            lane.submit(() -> {
                if (!closing) {
                    task.run();
                }
            });
            return true;
        } catch (RejectedExecutionException closed) {
            // The window is closing: there is no longer anyone to report the result to.
            return false;
        }
    }

    /**
     * Queues a fetch / pull / push so that it starts after the local commands requested before it. The two
     * lanes are independent, so handed straight to the network lane a push clicked right after Commit ran
     * while the commit was still in its hooks, pushed the old HEAD and reported success. A marker on the
     * local lane passes the task on when its turn comes; the local lane itself never waits for the network.
     */
    private void submitNetworkInRequestOrder(Runnable task) {
        pendingNetwork.incrementAndGet();
        boolean queued = submit(exec, () -> {
            boolean passedOn = submit(networkExec, () -> {
                pendingNetwork.decrementAndGet();
                task.run();
            });
            if (!passedOn) {
                pendingNetwork.decrementAndGet();
            }
        });
        if (!queued) {
            pendingNetwork.decrementAndGet();
        }
    }

    /** User network commands requested but not yet started; a background fetch stays out of their way. */
    private final AtomicInteger pendingNetwork = new AtomicInteger();

    /**
     * Runs a user-initiated command and counts it as in flight for its lane, so {@link #shutdown()} can tell
     * "nothing important is running" (interrupt the lane) from "a commit or checkout is mid-update" (let it
     * finish). The counter is raised before {@link #closing} is read and {@code shutdown} sets the flag before
     * reading the counter, so a command either sees the close and never starts or is seen and left alone.
     */
    private ProcessRunner.Result userCommand(AtomicInteger running, Supplier<ProcessRunner.Result> command) {
        running.incrementAndGet();
        try {
            return closing ? new ProcessRunner.Result(-1, "", "interrupted") : command.get();
        } finally {
            running.decrementAndGet();
        }
    }

    /** The answer to "which repository is this path in": a root, or nothing with git's reason if it refused. */
    private record RootLookup(@Nullable Path root, String refusal) {
        static final RootLookup NOT_A_REPO = new RootLookup(null, "");
    }

    private @Nullable Path resolveRoot(Path contextPath) {
        return lookupRoot(contextPath).root();
    }

    /**
     * {@code path} as an instance of this thread's own when it is on a remote filesystem. An SFTP path keeps an
     * unsynchronised attribute-cache counter per instance (MINA's {@code SftpPathImpl.cacheAttributes}): the
     * buffer's path, stat-ed here on the lane while the file loader stat-ed the very same instance, broke that
     * counter, and the open failed with "cacheAttributes(boolean) not properly nested" — the tab closed and
     * the window had no repository. A local path has no such state and is returned as it is.
     */
    static Path ownInstance(Path path) {
        return onThisFileSystem(path) ? path : path.getFileSystem().getPath(path.toString());
    }

    private RootLookup lookupRoot(Path given) {
        Path contextPath = ownInstance(given);
        Path dir = Files.isDirectory(contextPath) ? contextPath : contextPath.getParent();
        if (dir == null) {
            return RootLookup.NOT_A_REPO;
        }
        dir = dir.toAbsolutePath();
        String key = dir.toString();
        CachedRoot cached = rootCache.get(key);
        if (cached != null) {
            // A few stat calls instead of a process: a `git init` or clone below the cached root, or the
            // repository going away, changes which .git entries exist between this folder and that root.
            if (cached.markers().equals(gitMarkers(dir, cached.root()))) {
                return new RootLookup(cached.root(), "");
            }
            rootCache.remove(key);
        }
        long now = nanoClock.getAsLong();
        NegativeRoot negative = negativeRoots.get(key);
        if (negative != null
                && now - negative.sinceNanos()
                        < (negative.refusal().isEmpty() ? NOT_A_REPO_TTL : REFUSED_TTL).toNanos()) {
            return new RootLookup(null, negative.refusal());
        }
        // One process answers both questions: the work tree's root, and (second line) its git directory,
        // where the state of a merge or rebase in progress is read from on every later refresh.
        ProcessRunner.Result r = git(dir, QUICK, "rev-parse", "--show-toplevel", "--git-dir");
        Path root = null;
        if (r.ok()) {
            String[] lines = r.out().strip().split("\\R");
            String top = lines[0].strip();
            if (!top.isEmpty()) {
                root = ExecTargets.forPath(dir).toPath(top);
                rememberGitDir(root, dir, lines.length > 1 ? lines[1].strip() : "");
                if (onThisFileSystem(root)) {
                    REAL_PATHS.lookAgain(root); // the root every path-based Git command compares with, on FX
                }
            }
        }
        if (root != null) {
            if (rootCache.size() >= MAX_CACHED_DIRECTORIES) {
                rootCache.clear();
            }
            rootCache.put(key, new CachedRoot(root, gitMarkers(dir, root)));
            negativeRoots.remove(key);
            return new RootLookup(root, "");
        }
        if (negativeRoots.size() >= MAX_CACHED_DIRECTORIES) {
            negativeRoots.clear();
        }
        if (isNotARepository(r)) {
            // Only git's own "not a repository", and only briefly: the folder can become one at any time
            // (git init / clone in a terminal). A timeout or a directory that does not exist yet says
            // nothing about the folder and is asked again next time.
            negativeRoots.put(key, new NegativeRoot(now, ""));
            return RootLookup.NOT_A_REPO;
        }
        String refusal = refusalReason(r);
        if (refusal.isEmpty()) {
            negativeRoots.remove(key);
            return RootLookup.NOT_A_REPO;
        }
        negativeRoots.put(key, new NegativeRoot(now, refusal));
        return new RootLookup(null, refusal);
    }

    /** No repository nests deeper than this below its root in practice; bounds the walk in {@link #gitMarkers}. */
    private static final int MAX_MARKER_DEPTH = 64;

    /**
     * Whether a {@code .git} entry exists in {@code dir} and in each directory above it, up to and including
     * {@code root} — the cheap fingerprint a cached root is revalidated with. {@code root} is git's real
     * path while {@code dir} is as opened, so the walk ends at the directory that <em>is</em> {@code root}
     * (symlinks resolved); a folder that is not below it at all (a separate work tree) is fingerprinted by
     * its own entry and the root's.
     */
    static List<Boolean> gitMarkers(Path dir, Path root) {
        List<Boolean> markers = new ArrayList<>();
        int depth = -1;
        try {
            Path real = dir.toRealPath();
            if (real.startsWith(root)) {
                depth = real.getNameCount() - root.getNameCount();
            }
        } catch (IOException | RuntimeException gone) {
            // the folder itself is gone or unreadable: fall through to the two-entry fingerprint
        }
        if (depth < 0 || depth > MAX_MARKER_DEPTH) {
            markers.add(Files.exists(dir.resolve(".git"), LinkOption.NOFOLLOW_LINKS));
            markers.add(Files.exists(root.resolve(".git"), LinkOption.NOFOLLOW_LINKS));
            return markers;
        }
        Path at = dir;
        for (int i = 0; i <= depth && at != null; i++) {
            markers.add(Files.exists(at.resolve(".git"), LinkOption.NOFOLLOW_LINKS));
            at = at.getParent();
        }
        return markers;
    }

    /** Whether a failed {@code rev-parse} is git's definite "not a repository" (read in the C locale). */
    static boolean isNotARepository(ProcessRunner.Result r) {
        return r.exit() == 128 && r.err() != null && r.err().contains("not a git repository");
    }

    /**
     * Git's own reason for a command that ran and failed — the first line of its stderr, without the
     * {@code fatal:} prefix — or {@code ""} when git gave none: it was killed at the timeout, could not be
     * started, or was interrupted, none of which says anything about the folder. Pure.
     */
    static String refusalReason(ProcessRunner.Result r) {
        if (r == null || r.exit() <= 0 || r.err() == null) {
            return "";
        }
        for (String line : r.err().split("\\R")) {
            String text = line.strip();
            if (text.isEmpty()) {
                continue;
            }
            for (String prefix : List.of("fatal: ", "error: ")) {
                if (text.startsWith(prefix)) {
                    text = text.substring(prefix.length()).strip();
                    break;
                }
            }
            return text.length() > 300 ? text.substring(0, 300) + "…" : text;
        }
        return "";
    }

    /**
     * A user-initiated command: the user's own git — hooks and repository configuration included — plus a
     * {@link CommandLog} report. Background reads go through {@link #git} instead.
     */
    private ProcessRunner.Result gitLogged(Path dir, Duration timeout, String... args) {
        long startNanos = System.nanoTime();
        List<String> argv = gitArgv(dir, args);
        // The user's locale, not LC_ALL=C: the hooks this runs are the user's programs (see GitSafety.userEnv).
        // Run with a cancellation handle (and no live listener): a commit stuck in a hook, or a checkout of a
        // huge tree, otherwise holds this lane — and every status and gutter read queued on it — for up to
        // the mutation ceiling with no way to stop it.
        ProcessRunner.Cancellation cancel = new ProcessRunner.Cancellation();
        localCommand = new Running(cancel, System.nanoTime());
        ProcessRunner.Result r;
        try {
            r = ProcessRunner.runLiveInUserLocale(dir, timeout, withoutTerminal(dir, argv), userEnv(dir), null, cancel);
        } finally {
            localCommand = null;
        }
        commandLog.record(
                new CommandLog.Entry(argv, r.exit(), r.out(), r.err(), (System.nanoTime() - startNanos) / 1_000_000L));
        return r;
    }

    /**
     * {@code args} with {@code --progress} after a {@code fetch}/{@code pull}/{@code push} subcommand: like
     * clone, they only report progress to a terminal unless told to, and they are streamed
     * ({@link #gitStreamed}). Anything else is returned as it came.
     */
    static String[] withProgress(String... args) {
        if (args.length == 0
                || !Set.of("fetch", "pull", "push").contains(args[0])
                || List.of(args).contains("--progress")) {
            return args;
        }
        String[] out = new String[args.length + 1];
        out[0] = args[0];
        out[1] = "--progress";
        System.arraycopy(args, 1, out, 2, args.length - 1);
        return out;
    }

    /**
     * {@link #gitLogged} for a command long enough to watch: the {@link CommandLog} hears that it started and
     * each line as git writes it, not only the finished transcript.
     */
    private ProcessRunner.Result gitStreamed(@Nullable Path dir, Duration timeout, String... args) {
        long startNanos = System.nanoTime();
        List<String> argv = gitArgv(dir, args);
        CommandLog log = commandLog;
        Map<String, String> env = networkEnv(dir);
        ProcessRunner.Cancellation cancel = new ProcessRunner.Cancellation();
        streamedCommand = new Running(cancel, System.nanoTime());
        ProcessRunner.Result r;
        try {
            log.started(argv);
            r = ProcessRunner.runLiveInUserLocale(dir, timeout, withoutTerminal(dir, argv), env, log::progress, cancel);
        } finally {
            streamedCommand = null;
        }
        log.record(new CommandLog.Entry(
                argv, r.exit(), r.out(), r.err(), (System.nanoTime() - startNanos) / 1_000_000L, true));
        return r;
    }

    /** A running user command: its cancellation handle and when it started ({@link System#nanoTime}). */
    private record Running(ProcessRunner.Cancellation cancel, long startedNanos) {}

    /** The streamed network command now running — the lane runs one at a time — or null. */
    private volatile @Nullable Running streamedCommand;

    /**
     * Stops the clone, fetch, pull or push that is running; its caller gets a
     * {@link ProcessRunner.Result#cancelled() cancelled} result. False when none is. Git is sent SIGTERM
     * first, on which it removes its lock files and a partial clone. Commands still queued behind it run.
     */
    public boolean cancelNetworkCommand() {
        Running running = streamedCommand;
        if (running == null) {
            return false;
        }
        running.cancel().cancel();
        return true;
    }

    /**
     * The environment of a clone, fetch, pull or push: the user's, with ssh in batch mode unless the user has
     * an ssh command of their own ({@link GitSafety#userNetworkEnv}). Asked on the network lane.
     */
    private static Map<String, String> networkEnv(@Nullable Path dir) {
        if (dir == null) {
            return userEnv(null);
        }
        boolean ownSsh = git(dir, QUICK, "config", "--get", "core.sshCommand").ok();
        Map<String, String> inherited = isLocal(dir)
                ? System.getenv()
                : (hostExportsSsh(dir) ? Map.of("GIT_SSH_COMMAND", "(the host's)") : Map.of());
        return GitSafety.userNetworkEnv(
                userEnv(dir), inherited, ownSsh, batchSsh(dir), isLocal(dir) ? Os.isLinux() : true);
    }

    /** A resolved batch-mode ssh of the local Git for Windows ({@link GitSafety#batchSshCommand}), null: none. */
    private record WindowsBatchSsh(
            List<String> gitCommand, @Nullable String ssh) {}

    /** The last lookup that got an answer from git, for the git command it asked; null: none yet. */
    private static volatile @Nullable WindowsBatchSsh windowsBatchSsh;

    /**
     * The {@code GIT_SSH_COMMAND} that puts ssh in batch mode for a command on {@code dir}'s host, or null when
     * none should be named ({@link GitSafety#batchSshCommand}: on Windows, only Git for Windows' own ssh by
     * its path). A remote host is a Unix one. Asked off the FX thread; the Windows lookup runs once per git
     * command ({@link #setCommand} may name another git, with another ssh), and again after a failed one.
     */
    static @Nullable String batchSsh(@Nullable Path dir) {
        if (!isLocal(dir) || !Os.isWindows()) {
            return GitSafety.BATCH_SSH;
        }
        List<String> gitCommand = command();
        WindowsBatchSsh cached = windowsBatchSsh;
        if (cached != null && cached.gitCommand().equals(gitCommand)) {
            return cached.ssh();
        }
        List<String> argv = new ArrayList<>(gitCommand);
        argv.add("--exec-path");
        ProcessRunner.Result r = ProcessRunner.run(null, QUICK, argv, READ_ENV);
        if (!r.ok()) {
            return null; // not cached: a git that failed to answer (a timeout, a bad path) is asked again
        }
        String ssh = GitSafety.batchSshCommand(true, r.out(), path -> Files.isRegularFile(Path.of(path)));
        windowsBatchSsh = new WindowsBatchSsh(List.copyOf(gitCommand), ssh);
        return ssh;
    }

    /** {@code setsid} on this machine, or null (Windows, macOS, or a Linux without util-linux). */
    private static final @Nullable String SETSID = findSetsid();

    private static @Nullable String findSetsid() {
        if (Os.isWindows()) {
            return null;
        }
        for (String candidate : List.of("/usr/bin/setsid", "/bin/setsid")) {
            Path p = Path.of(candidate);
            if (Files.isRegularFile(p) && Files.isExecutable(p)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * {@code argv} started in a session of its own, with no controlling terminal, where this machine can do
     * that ({@code setsid}). Launched from a shell, Editora's children otherwise shared that shell's terminal,
     * and anything they ran that opens {@code /dev/tty} — ssh asking about a host key or a passphrase,
     * pinentry-curses — asked there, where nobody was looking, while the command hung. Without a terminal
     * those programs fail (or use their GUI askpass) and git reports why. The child is never a process-group
     * leader, so {@code setsid} does not fork: the pid, the exit code and cancellation are git's own. Without
     * {@code setsid} (macOS, Windows) ssh's batch mode ({@link #networkEnv}) and the missing {@code GPG_TTY}
     * ({@link GitSafety#userEnv}) cover the common prompts. A remote host's command is left as it is.
     */
    static List<String> withoutTerminal(@Nullable Path dir, List<String> argv) {
        return inNewSession(isLocal(dir) ? SETSID : null, argv);
    }

    /** {@link #withoutTerminal(Path, List)} with the {@code setsid} to use (null: none). Pure. */
    static List<String> inNewSession(@Nullable String setsid, List<String> argv) {
        if (setsid == null) {
            return argv;
        }
        List<String> out = new ArrayList<>(argv.size() + 1);
        out.add(setsid);
        out.addAll(argv);
        return out;
    }

    /**
     * Runs git in {@code dir} on the calling thread as a background command: hardened (no hooks, no pager, no
     * fsmonitor), never logged, never prompting. {@code slow} gives it a working-tree mutation's time ({@code worktree
     * add} checks out every file), else a read's. For the ADE's session worktrees (docs/ade-worktrees.md), which run
     * with no window and so without a window's Git console. Never on the FX thread.
     */
    public static ProcessRunner.Result runBackground(Path dir, boolean slow, String... args) {
        return git(dir, slow ? MUTATION : QUICK, args);
    }

    /**
     * {@link #runBackground(Path, boolean, String...)} with {@code env} added to the background environment: for a
     * command that must work on an index of its own ({@code GIT_INDEX_FILE}) or name its own author, as the ADE's
     * worktree snapshots do (docs/ade-worktrees.md). Never on the FX thread.
     */
    public static ProcessRunner.Result runBackground(Path dir, boolean slow, Map<String, String> env, String... args) {
        if (env.isEmpty()) {
            return runBackground(dir, slow, args);
        }
        Map<String, String> all = new LinkedHashMap<>(READ_ENV);
        all.putAll(env);
        return completeOrFailed(ProcessRunner.run(dir, slow ? MUTATION : QUICK, backgroundArgv(dir, args), all));
    }

    /**
     * A background read: hardened argv ({@link #backgroundArgv}), never logged, never prompting. Output that
     * did not fit the capture is a failure ({@link #completeOrFailed}).
     */
    private static ProcessRunner.Result git(Path dir, Duration timeout, String... args) {
        // GIT_OPTIONAL_LOCKS=0 so status never blocks on the index lock (git-specific).
        return completeOrFailed(ProcessRunner.run(dir, timeout, backgroundArgv(dir, args), READ_ENV));
    }

    /** The local user command (commit, checkout, reset, stash, …) now running, or null. */
    private volatile @Nullable Running localCommand;

    /**
     * Stops the user command that is running. When a network command (clone, fetch, pull, push) and a local
     * one (a commit waiting in a hook, a long checkout, reset or stash) both run, the one started <em>last</em>
     * is stopped: it is the one the user just asked for and is waiting on — a commit stuck in its hook while
     * an earlier push is still uploading, say. Pressing Stop again stops the other. Its caller gets a
     * {@link ProcessRunner.Result#cancelled() cancelled} result, and the rest of a multi-command job is not
     * started. False when nothing is running. Git is sent SIGTERM first, on which it removes its lock files; a
     * checkout stopped half-way leaves the files it had already written, exactly as Ctrl-C in a terminal does.
     * Background reads are not user commands and are never the target.
     */
    public boolean cancelRunningCommand() {
        Running target = newerOf(streamedCommand, localCommand);
        if (target == null) {
            return false;
        }
        target.cancel().cancel();
        return true;
    }

    /** The more recently started of two running commands, either of which may be null. Pure. */
    private static @Nullable Running newerOf(@Nullable Running a, @Nullable Running b) {
        if (a == null || b == null) {
            return a == null ? b : a;
        }
        return b.startedNanos() - a.startedNanos() > 0 ? b : a;
    }

    /** The {@code err} of a read whose output was larger than the process runner captures. */
    static final String OUTPUT_TOO_LARGE = "git output is too large to read";

    /**
     * {@code r}, unless it succeeded with its stdout cut off at the capture limit: every read here is parsed
     * as a whole (a status, a diff, a blame, a file list), so the part that fit is not a smaller answer but a
     * wrong one — blame for the first three quarters of a file, a change list missing its tail. That becomes
     * a failed result, which every caller already handles and none of them caches. Pure.
     */
    static ProcessRunner.Result completeOrFailed(ProcessRunner.Result r) {
        if (!r.ok() || !r.outTruncated()) {
            return r;
        }
        return new ProcessRunner.Result(1, "", OUTPUT_TOO_LARGE, true, r.errTruncated());
    }

    /** Runs a logged user command with raw {@code stdin} bytes (a blob body must reach Git unre-encoded). */
    private ProcessRunner.Result gitWithInput(
            Path dir, byte[] stdin, List<String> args, Map<String, String> environment) {
        long startNanos = System.nanoTime();
        List<String> argv = new ArrayList<>(commandFor(dir));
        argv.addAll(args);
        ProcessRunner.Result result =
                ProcessRunner.runWithInputInUserLocale(dir, MUTATION, withoutTerminal(dir, argv), environment, stdin);
        commandLog.record(new CommandLog.Entry(
                argv, result.exit(), result.out(), result.err(), (System.nanoTime() - startNanos) / 1_000_000L));
        return result;
    }

    /** Clears the cached repo roots (e.g. after switching projects or an external repo change). */
    public void invalidateCaches() {
        rootCache.clear();
        negativeRoots.clear();
        gitDirs.clear();
        statusBackoff.clear();
        Availability availability = gitAvailable;
        if (availability != null && !availability.available()) {
            gitAvailable = null; // a manual refresh asks again at once instead of waiting out the retry
        }
        synchronized (blameCache) {
            blameCache.clear();
        }
        ignoreRevsConfig.clear();
    }

    /**
     * Stops the service on window close. Queued work is dropped and a background read is interrupted, but a
     * user command already running — a commit inside its hooks, a checkout or {@code reset --hard} halfway
     * through the tree, a pull — is left to finish: interrupting it kills the process tree mid-update.
     */
    public void shutdown() {
        closing = true;
        stop(exec, localCommands);
        stop(networkExec, networkCommands);
        historyExec.shutdownNow(); // reads only: nothing to leave half-done
        activityExec.shutdownNow();
    }

    private static void stop(ExecutorService lane, AtomicInteger running) {
        if (running.get() > 0) {
            lane.shutdown();
        } else {
            lane.shutdownNow();
        }
    }
}
