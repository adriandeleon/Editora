package com.editora.project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.dap.DapManager;
import com.editora.editops.LineEndings;
import com.editora.git.GitService;
import com.editora.lsp.LspManager;
import com.editora.process.BlockingTasks;
import com.editora.process.CommandLog;
import org.jspecify.annotations.Nullable;

/**
 * The services of one canonical project folder, shared by every holder of a lease on it
 * ({@link ProjectServicesRegistry}): an IDE window on the folder and the ADE's agent sessions working there. Each part
 * is built the first time it is asked for, so a lease costs nothing until a tool needs a part.
 *
 * <p><b>Git.</b> {@link #git()} is one {@code GitService} for the folder. Its command log is a
 * {@link CommandLogMulticast}: a holder that shows commands subscribes with {@link #subscribeGitLog}, and never calls
 * {@code GitService.setCommandLog} or {@code shutdown} on it — only {@link #close} stops it. Its "latest call wins"
 * methods ({@code refresh}, {@code refreshDiff}, the log and blame reads, auto-fetch) supersede each other per
 * service, so they belong to the folder's one IDE window ({@code WindowManager} keeps one window per project); a
 * windowless holder uses the calls that answer each caller ({@code status}, {@code diff}, …).
 *
 * <p>Thread-safe: parts are built under this object's lock.
 */
public final class ProjectServices {

    private final Path root;
    private final Supplier<GitService> gitFactory;
    private final @Nullable HeadlessLsp lspFactory;
    private final @Nullable WriterFactory writerFactory;
    private final @Nullable TestsFactory testsFactory;
    private final @Nullable DebuggerFactory debuggerFactory;
    private final ServedText served = new ServedText();
    private final CommandLogMulticast gitLog = new CommandLogMulticast();
    private final ProjectDiagnostics diagnostics = new ProjectDiagnostics();
    /** What hears the folder's test runs change ({@link #watchTests}), whether or not the runs are built yet. */
    private final List<Runnable> testWatchers = new CopyOnWriteArrayList<>();

    private @Nullable GitService git;
    private @Nullable LspManager lsp;
    private @Nullable ProjectFileWriter writer;
    private @Nullable TestRunTracker tests;
    private @Nullable FolderDebugger debugger;
    private boolean closed;

    /** Builds a folder's windowless writer from the app's parts: Local History, the write order, the windows. */
    @FunctionalInterface
    public interface WriterFactory {
        ProjectFileWriter build(ProjectServices services);
    }

    /** Builds a folder's windowless test runs ({@link TestRunTracker}). */
    @FunctionalInterface
    public interface TestsFactory {
        TestRunTracker build(Path root);
    }

    /** Builds a folder's debugger's parts ({@link FolderDebugger.Setup}): the app's settings, store and lease. */
    @FunctionalInterface
    public interface DebuggerFactory {
        FolderDebugger.Setup build(ProjectServices services);
    }

    /** The services of {@code root}, a canonical folder ({@link ProjectServicesRegistry#key}), without language servers. */
    ProjectServices(Path root, Supplier<GitService> gitFactory) {
        this(root, gitFactory, null);
    }

    /**
     * The services of {@code root}, a canonical folder ({@link ProjectServicesRegistry#key}); {@code lsp} builds its
     * headless language-server manager (null: {@link #lsp} refuses).
     */
    public ProjectServices(Path root, Supplier<GitService> gitFactory, @Nullable HeadlessLsp lsp) {
        this(root, gitFactory, lsp, null);
    }

    /**
     * The services of {@code root}, a canonical folder ({@link ProjectServicesRegistry#key}); {@code lsp} builds its
     * headless language-server manager and {@code writer} its windowless writer (null: that part refuses).
     */
    public ProjectServices(
            Path root, Supplier<GitService> gitFactory, @Nullable HeadlessLsp lsp, @Nullable WriterFactory writer) {
        this(root, gitFactory, lsp, writer, null);
    }

    /** As above, with {@code tests} building its windowless test runs (null: {@link #tests} refuses). */
    public ProjectServices(
            Path root,
            Supplier<GitService> gitFactory,
            @Nullable HeadlessLsp lsp,
            @Nullable WriterFactory writer,
            @Nullable TestsFactory tests) {
        this(root, gitFactory, lsp, writer, tests, null);
    }

    /** As above, with {@code debugger} building the parts of its debugger (null: {@link #debugger} refuses). */
    public ProjectServices(
            Path root,
            Supplier<GitService> gitFactory,
            @Nullable HeadlessLsp lsp,
            @Nullable WriterFactory writer,
            @Nullable TestsFactory tests,
            @Nullable DebuggerFactory debugger) {
        this.root = root;
        this.gitFactory = gitFactory;
        this.lspFactory = lsp;
        this.writerFactory = writer;
        this.testsFactory = tests;
        this.debuggerFactory = debugger;
    }

    /** The canonical folder these services are for: the registry's key. */
    public Path root() {
        return root;
    }

    /**
     * The folder's {@code GitService}, built on first use. Its calls take the repository root each time, so it also
     * answers for files outside the folder, as a window's own service did.
     *
     * @throws IllegalStateException once the set is closed
     */
    public synchronized GitService git() {
        if (closed) {
            throw new IllegalStateException("Project services closed: " + root);
        }
        GitService service = git;
        if (service == null) {
            service = gitFactory.get();
            service.setCommandLog(gitLog);
            git = service;
        }
        return service;
    }

    /**
     * The folder's headless language-server manager, built and configured on first use (ADE M2 §1a). It never
     * starts a server by itself: one starts when a tool opens or lends a document. Its servers are shared with any
     * window's manager on the same root ({@code LspManager.SHARED_SERVERS}), so a window that opens the folder joins
     * them, and they outlive a window that closes. Call it off the FX thread the first time (building it may stat
     * the disk); use the manager on the FX thread, as a window does.
     *
     * @throws IllegalStateException once the set is closed, or when this set has no language servers
     */
    public LspManager lsp() {
        synchronized (this) {
            if (closed) {
                throw new IllegalStateException("Project services closed: " + root);
            }
            LspManager built = lsp;
            if (built != null) {
                return built;
            }
            HeadlessLsp factory = lspFactory;
            if (factory == null) {
                throw new IllegalStateException("No language servers for " + root);
            }
            // Built under the lock: two tools asking at once get one manager. The build is fields and stats.
            LspManager manager = factory.build(root, diagnostics);
            lsp = manager;
            return manager;
        }
    }

    /** The language-server manager if one was built, without building it: null before the first LSP tool. */
    public synchronized @Nullable LspManager lspIfBuilt() {
        return lsp;
    }

    /**
     * What a windowless holder last showed an agent of each file, by {@code PathKeys.key}: the writer refuses a write
     * over text the agent has not seen (ADE M2 §5). One per folder, so two sessions on it share what was read.
     */
    public ServedText served() {
        return served;
    }

    /**
     * The folder's windowless writer, built on first use: a write with a Local History copy first, in the app-wide
     * write order, that leaves a window's dirty buffer alone (ADE M2 §5).
     *
     * @throws IllegalStateException once the set is closed, or when this set has no writer
     */
    public synchronized ProjectFileWriter writer() {
        if (closed) {
            throw new IllegalStateException("Project services closed: " + root);
        }
        ProjectFileWriter built = writer;
        if (built == null) {
            WriterFactory factory = writerFactory;
            if (factory == null) {
                throw new IllegalStateException("No file writer for " + root);
            }
            built = factory.build(this);
            writer = built;
        }
        return built;
    }

    /**
     * The folder's test runs with no window, built on first use: nothing runs until a run is asked for (ADE M2,
     * step 3).
     *
     * @throws IllegalStateException once the set is closed, or when this set runs no tests
     */
    public synchronized TestRunTracker tests() {
        if (closed) {
            throw new IllegalStateException("Project services closed: " + root);
        }
        TestRunTracker built = tests;
        if (built == null) {
            TestsFactory factory = testsFactory;
            if (factory == null) {
                throw new IllegalStateException("No test runs for " + root);
            }
            built = factory.build(root);
            built.onChange(this::testsChanged);
            tests = built;
            testsChanged(); // a watcher waiting for the runs to exist reads them now
        }
        return built;
    }

    /**
     * Has {@code onChange} hear every change to the folder's test runs: built, a run started, results came, a run
     * ended. It may hear it on any thread, sometimes under the runs' lock, so it only notes the change (an ADE pane
     * schedules a redraw). Works before the runs are built. Running the returned handle stops it.
     */
    public Runnable watchTests(Runnable onChange) {
        testWatchers.add(onChange);
        return () -> testWatchers.remove(onChange);
    }

    /** How many {@link #watchTests} watchers there are (tests: a hidden pane leaves none). */
    public int testWatcherCount() {
        return testWatchers.size();
    }

    private void testsChanged() {
        for (Runnable watcher : testWatchers) {
            watcher.run();
        }
    }

    /** The test runs if they were built, without building them. */
    public synchronized @Nullable TestRunTracker testsIfBuilt() {
        return tests;
    }

    /**
     * The folder's debugger, built on first use: no adapter and no program start until a session is asked for
     * (docs/ade-debugger.md §2a). Use it on the FX thread, as its sessions' managers call back there.
     *
     * @throws IllegalStateException once the set is closed, or when this set has no debugger
     */
    public synchronized FolderDebugger debugger() {
        if (closed) {
            throw new IllegalStateException("Project services closed: " + root);
        }
        FolderDebugger built = debugger;
        if (built == null) {
            DebuggerFactory factory = debuggerFactory;
            if (factory == null) {
                throw new IllegalStateException("No debugger for " + root);
            }
            built = new FolderDebugger(root, factory.build(this));
            debugger = built;
        }
        return built;
    }

    /** The debugger if it was built, without building it: what a badge reads (§3a). */
    public synchronized @Nullable FolderDebugger debuggerIfBuilt() {
        return debugger;
    }

    /** The reads of files an agent wrote itself, one after another: an older text never lands after a newer one. */
    private CompletableFuture<Void> writtenReads = CompletableFuture.completedFuture(null);

    /**
     * An agent changed {@code file} on disk by itself, as Claude Code, Codex and OpenCode do: read here, then as {@link
     * #javaSourceWritten(Path, String, DapManager.CodeReplaceMode)}. Nothing is read unless a Java program runs under
     * the folder's debugger. FX thread.
     *
     * @param editorConfigCharset the {@code .editorconfig} charset the editor would read the file with, or null
     */
    public void javaSourceWritten(
            Path file, DapManager.CodeReplaceMode mode, Function<Path, @Nullable String> editorConfigCharset) {
        if (!javaProgramTakes(file, mode)) {
            return;
        }
        landing++;
        writtenReads = writtenReads.thenRunAsync(
                () -> {
                    Path at = file;
                    String text;
                    try {
                        if (!at.startsWith(root)) {
                            at = at.toRealPath(); // the chat's folder was reached through a link
                        }
                        text = LineEndings.toLf(
                                AgentFileWrites.decode(Files.readAllBytes(at), editorConfigCharset.apply(at)));
                    } catch (IOException | RuntimeException gone) {
                        Platform.runLater(() -> landing--);
                        return; // deleted or unreadable: the running program has nothing to load
                    }
                    Path where = at;
                    Platform.runLater(() -> {
                        landing--;
                        javaSourceWritten(where, text, mode);
                    });
                },
                BlockingTasks.named("agent-edit-read"));
    }

    /**
     * {@code file} now holds {@code text} on disk, an agent's edit: with a Java program running under the folder's
     * debugger, jdtls is told of the text, then each session takes it as {@code mode} says (docs/ade-debugger.md §2h).
     * Any other file, or with no such program, nothing. FX thread.
     */
    public void javaSourceWritten(Path file, String text, DapManager.CodeReplaceMode mode) {
        LspManager servers = lspIfBuilt();
        FolderDebugger live = debuggerIfBuilt();
        if (servers == null || live == null || !javaProgramTakes(file, mode)) {
            return;
        }
        landing++;
        servers.javaSourceWritten(file, text, () -> {
            landing--;
            live.sourceWritten(file, mode);
        });
    }

    /** The written Java sources on their way to the debugged program: read, or told to jdtls. FX thread. */
    private int landing;

    /** Whether a written Java source is still on its way into a program debugged here. FX thread. */
    public boolean javaEditsUnderWay() {
        FolderDebugger live = debuggerIfBuilt();
        return live != null && (landing > 0 || live.replacing());
    }

    /** Whether {@code file} is a Java source, a Java program runs under the folder's debugger, and {@code mode} is on. */
    private boolean javaProgramTakes(Path file, DapManager.CodeReplaceMode mode) {
        FolderDebugger live = debuggerIfBuilt();
        return mode != DapManager.CodeReplaceMode.OFF
                && file.toString().endsWith(".java")
                && live != null
                && live.takesJavaEdits();
    }

    /** What the headless manager's servers last said about each file. */
    public ProjectDiagnostics diagnostics() {
        return diagnostics;
    }

    /** The Git service if one was built, without building it. */
    synchronized @Nullable GitService gitIfBuilt() {
        return git;
    }

    /**
     * Adds {@code log} to the Git command-log multicast: it gets every user command the folder's Git service runs,
     * whoever started it. Running the returned handle removes it.
     */
    public Runnable subscribeGitLog(CommandLog log) {
        return gitLog.subscribe(log);
    }

    /** The multicast the folder's Git service logs to (tests). */
    CommandLogMulticast gitLogForTest() {
        return gitLog;
    }

    /** Whether {@link #close} ran. */
    public synchronized boolean isClosed() {
        return closed;
    }

    /**
     * Stops every part that was built. Called by the registry once the last lease has been gone for
     * {@link ProjectServicesRegistry#IDLE_CLOSE}; a holder never calls it.
     */
    synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        GitService service = git;
        git = null;
        if (service != null) {
            service.shutdown();
        }
        LspManager manager = lsp;
        lsp = null;
        HeadlessLsp factory = lspFactory;
        if (manager != null && factory != null) {
            factory.close(manager); // a server a window still uses stays for it
        }
        diagnostics.clear();
        served.clear();
        writer = null;
        TestRunTracker runs = tests;
        tests = null;
        if (runs != null) {
            runs.close(); // a run still going is stopped
        }
        FolderDebugger sessions = debugger;
        debugger = null;
        if (sessions != null) {
            sessions.close(); // only at app exit can one still live: its own lease kept the set open
        }
    }
}
