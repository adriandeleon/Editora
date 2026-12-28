package com.editora.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.agent.AcpFsGuard;
import com.editora.config.ProjectReviewFile;
import com.editora.config.ReviewAuthor;
import com.editora.config.ReviewComment;
import com.editora.config.ReviewThread;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.config.TextAnchor;
import com.editora.dap.ConsoleEvaluation;
import com.editora.editops.LineEndings;
import com.editora.git.GitService;
import com.editora.git.GitStatus;
import com.editora.history.HistoryQueries;
import com.editora.history.HistoryRevision;
import com.editora.io.PathContainment;
import com.editora.io.PathKeys;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.lsp.SpringBootUpgrade;
import com.editora.lsp.SymbolNode;
import com.editora.lsp.WorkspaceEditMapper;
import com.editora.mcp.McpBridge;
import com.editora.project.DebugLaunch;
import com.editora.project.DebugModel;
import com.editora.project.FolderBreakpoints;
import com.editora.project.FolderDebugger;
import com.editora.project.ProjectFileWriter;
import com.editora.project.ProjectServices;
import com.editora.project.TestRunTracker;
import com.editora.review.ReviewAnchors;
import com.editora.review.ReviewKeys;
import com.editora.review.ReviewThreads;
import com.editora.search.FileResult;
import com.editora.search.LineMatch;
import com.editora.search.SearchQuery;
import com.editora.search.SearchService;
import com.editora.text.EncryptedNames;
import com.editora.text.LanguageRegistry;
import com.editora.text.LspDiagnostic;
import com.editora.todo.TodoComment;
import com.editora.todo.TodoMatch;
import com.editora.todo.TodoPatterns;
import com.editora.todo.TodoService;
import org.jspecify.annotations.Nullable;

/**
 * The {@link McpBridge} of a folder no IDE window has open (ADE M2 §2): every answer comes from the folder's
 * {@link ProjectServices} and the disk, never from a tab. Reads go to the disk (and are remembered in the folder's
 * {@link ProjectServices#served}); edits go through the folder's windowless writer, a Local History copy first; the
 * language tools open the file on the folder's headless language-server manager, which starts a server only then,
 * and {@link #releaseLanguageServerFiles} closes those documents at the end of a turn. What only a window can do
 * (tabs, the caret, commands, proposals, the Project Map, Spring Boot) answers "nothing" or refuses, and {@link
 * #hasWindow} is false so the harness hides those tools. The debugger is the folder's own ({@link FolderDebugger}):
 * a test debugged here runs with no window (docs/ade-debugger.md).
 *
 * <p>Thread use: called on MCP and agent workers, never on the FX thread; it hops to the FX thread for the
 * language-server manager and the review store, as a window's bridge does.
 */
public final class WindowlessMcpBridge implements McpBridge {

    /** Why something that needs the window's state is refused. */
    static final String NO_WINDOW = "No IDE window has this folder open.";

    /** How long an LSP answer is waited for, as a window's bridge waits. */
    static final long LSP_WAIT_SECONDS = 10;

    /** How long a file opened on a server is waited for to be served (its server may be starting). */
    static final long OPEN_WAIT_MILLIS = 10_000;

    private final ProjectServices services;
    private final SharedConfig shared;
    private final Supplier<Settings> settings;
    private final SearchService search = new SearchService();
    private final TodoService todos = new TodoService();

    /** The files this bridge opened on the folder's servers, closed at the end of a turn. */
    private final Set<Path> opened = ConcurrentHashMap.newKeySet();

    /** The review threads, as a window's {@link ReviewCoordinator} keeps them; built on first use. FX thread. */
    private @Nullable ReviewStorage reviews;

    private final ReviewThreads threads = ReviewThreads.now();

    /**
     * @param services the folder's services (the caller holds a lease on them)
     * @param shared the app's shared configuration: review threads and Local History
     * @param settings the app's settings, read at each call
     */
    public WindowlessMcpBridge(ProjectServices services, SharedConfig shared, Supplier<Settings> settings) {
        this(services, shared, settings, () -> null);
    }

    /**
     * A bridge whose debug calls go to {@code owningWindow}'s bridge while an IDE window is open on the folder and this
     * bridge has no live session of its own ({@code docs/ade-debugger.md} §2d). {@code owningWindow} is asked off the
     * FX thread.
     */
    public WindowlessMcpBridge(
            ProjectServices services,
            SharedConfig shared,
            Supplier<Settings> settings,
            Supplier<@Nullable McpBridge> owningWindow) {
        this.services = services;
        this.shared = shared;
        this.settings = settings;
        this.owningWindow = owningWindow;
    }

    /** Plans a test's debug launch: {@link WindowlessDebugLaunches#test}, or a test's own. */
    @FunctionalInterface
    interface TestLaunches {
        DebugLaunch plan(ProjectServices services, Settings settings, Path file, int line, boolean wholeClass);
    }

    private volatile TestLaunches testLaunches = WindowlessDebugLaunches::test;

    /** Plans test launches with {@code launches} instead (tests: a launch that attaches to a fake adapter). */
    void useTestLaunches(TestLaunches launches) {
        this.testLaunches = launches;
    }

    /** The bridge of the IDE window open on the folder, if any. */
    private final Supplier<@Nullable McpBridge> owningWindow;

    /**
     * The IDE window that owns the folder's debugging now, or null when the folder's own debugger does: a window owns
     * every new start, but a session the ADE started there stays with it until it ends (§2d, decision 2), and while
     * one lives the window starts none of its own there, so the ADE keeps the folder.
     */
    private @Nullable McpBridge debugOwner() {
        McpBridge window;
        try {
            window = owningWindow.get();
        } catch (RuntimeException e) {
            return null; // the windows could not be asked: the folder's own debugger answers
        }
        if (window == null) {
            return null;
        }
        boolean adeLives = onFx(() -> {
            FolderDebugger debugger = services.debuggerIfBuilt();
            return debugger != null && debugger.focused() != null;
        });
        return adeLives ? null : window;
    }

    /** The folder this bridge answers for. */
    public Path root() {
        return services.root();
    }

    @Override
    public boolean hasWindow() {
        return false;
    }

    /** Stops the bridge's own search and scan threads and closes what it opened on the servers. */
    public void close() {
        releaseLanguageServerFiles();
        search.shutdown();
        todos.shutdown();
    }

    // --- the folder and its files -------------------------------------------------------------------

    /** {@code path} as an absolute file of this folder, or why not. */
    private Path inFolder(@Nullable String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalStateException(NO_WINDOW + " Name a file: there is no active buffer.");
        }
        Path file = Path.of(path).toAbsolutePath().normalize();
        if (!PathContainment.isWithin(services.root(), file)) {
            throw new IllegalStateException(
                    "Refused: " + file + " is outside the session folder " + services.root() + ".");
        }
        if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
            throw new IllegalStateException(WindowMcpBridge.ENCRYPTED); // ADR 0017: its text stays in Editora
        }
        return file;
    }

    /** {@code file}'s text with {@code \n} line ends, as a window's bridge serves a file that is not open. */
    private static String readLf(Path file) {
        try {
            return LineEndings.toLf(Files.readString(file));
        } catch (IOException | UncheckedIOException e) {
            throw new IllegalStateException("Could not read " + file + ": " + e.getMessage());
        }
    }

    @Override
    public List<OpenFile> listOpenFiles() {
        return List.of(); // "nothing open" is the true answer, not an error
    }

    @Override
    public List<TabInfo> listTabs() {
        return List.of();
    }

    @Override
    public Map<String, Long> bufferStamps() {
        return Map.of();
    }

    @Override
    public @Nullable Selection getSelection() {
        return null;
    }

    @Override
    public @Nullable BufferContent readBuffer(@Nullable String path) {
        Path file = inFolder(path);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        String text = readLf(file);
        services.served().served(PathKeys.key(file), text);
        String name = String.valueOf(file.getFileName());
        return new BufferContent(file.toString(), name, LanguageRegistry.forFileName(name), false, text);
    }

    @Override
    public @Nullable String editBuffer(@Nullable String path, String oldText, String newText, boolean replaceAll) {
        if (oldText == null || oldText.isEmpty()) {
            return "old_text is required for a targeted edit.";
        }
        Path file;
        try {
            file = inFolder(path);
        } catch (IllegalStateException e) {
            return e.getMessage();
        }
        if (!Files.isRegularFile(file)) {
            return "No such file: " + file;
        }
        String text = readLf(file);
        int first = text.indexOf(oldText);
        if (first < 0) {
            return "old_text not found in the file.";
        }
        if (!replaceAll && text.indexOf(oldText, first + 1) >= 0) {
            return "old_text occurs more than once; pass replace_all or a longer, unique old_text.";
        }
        String replacement = LineEndings.toLf(newText == null ? "" : newText);
        String next = replaceAll
                ? text.replace(oldText, replacement)
                : text.substring(0, first) + replacement + text.substring(first + oldText.length());
        // The edit is made against the text just read, so it is that text the write may replace: a change in between
        // is still caught (the writer compares the bytes), and the agent knows its own edit afterwards.
        String key = PathKeys.key(file);
        boolean knew = services.served().knows(key, text);
        services.served().served(key, text);
        String refusal = write(file, next);
        if (refusal != null && !knew) {
            services.served().forget(key);
        }
        return refusal;
    }

    @Override
    public @Nullable String replaceBuffer(@Nullable String path, String newText) {
        Path file;
        try {
            file = inFolder(path);
        } catch (IllegalStateException e) {
            return e.getMessage();
        }
        return write(file, LineEndings.toLf(newText == null ? "" : newText));
    }

    /** Writes {@code text} through the folder's writer; null when written, else why not. */
    private @Nullable String write(Path file, String text) {
        String refusal = McpAccess.writeRefusal(shared.getConfigDir(), file);
        if (refusal != null) {
            return refusal;
        }
        try {
            services.writer()
                    .write(
                            file,
                            PathKeys.key(file),
                            text,
                            editorConfigCharset(file),
                            ProjectFileWriter.OpenBuffers.RELOAD_CLEAN);
            return null;
        } catch (IOException e) {
            return e.getMessage();
        }
    }

    /** The {@code .editorconfig} charset the editor would read {@code file} with, or null. */
    private @Nullable String editorConfigCharset(Path file) {
        return settings.get().isEditorConfigSupport()
                ? com.editora.editorconfig.EditorConfig.resolveFor(file).charset()
                : null;
    }

    @Override
    public @Nullable String saveBuffer(@Nullable String path) {
        return null; // windowless edits are on disk already
    }

    // --- what only a window has -----------------------------------------------------------------------

    @Override
    public List<CommandInfo> listCommands() {
        return List.of();
    }

    @Override
    public boolean executeCommand(String id) {
        return false;
    }

    @Override
    public @Nullable String commandRefusal(String id) {
        return "Commands need an IDE window.";
    }

    @Override
    public @Nullable String openFile(String path, int line, int col) {
        return NO_WINDOW + " open_file shows a file in a window, and never opens one.";
    }

    /** Decision 3: with no window there is nowhere to show a proposal until the ADE's transcript review (M3). */
    static final String NO_REVIEW = "No window to review in: " + NO_WINDOW;

    @Override
    public ProposalOutcome proposeEdit(
            @Nullable String path,
            @Nullable String oldText,
            String newText,
            boolean replaceAll,
            boolean wholeBuffer,
            @Nullable String why,
            String agent) {
        return new ProposalOutcome("refused", NO_REVIEW);
    }

    @Override
    public ProposalOutcome reviewProposal(@Nullable String path, String newText, @Nullable String why, String agent) {
        return new ProposalOutcome("refused", NO_REVIEW);
    }

    @Override
    public ProposalOutcome reviewProposal(
            @Nullable String path, String newText, @Nullable String why, String agent, @Nullable String tag) {
        return new ProposalOutcome("refused", NO_REVIEW);
    }

    /** Decision 4: no debugging without a window until after M3; the harness hides the debug tools. */
    @Override
    public @Nullable String startTests(@Nullable Path file, int line, boolean wholeClass) {
        Path target = null;
        if (file != null) {
            try {
                target = inFolder(file.toString());
            } catch (IllegalStateException e) {
                return e.getMessage();
            }
        }
        return services.tests().run(target, line, wholeClass);
    }

    @Override
    public void stopTests() {
        TestRunTracker runs = services.testsIfBuilt();
        if (runs != null) {
            runs.stop();
        }
    }

    @Override
    public TestSummary testResults(boolean includePassed) {
        TestRunTracker runs = services.testsIfBuilt();
        if (runs == null) {
            return WindowMcpBridge.summary(null, includePassed);
        }
        synchronized (runs) { // the tracker merges into the run's tree under its own lock
            return WindowMcpBridge.summary(runs.last(), includePassed);
        }
    }

    @Override
    public long lastTestRunStart() {
        TestRunTracker runs = services.testsIfBuilt();
        return runs == null ? -1 : runs.lastStart();
    }

    // --- the folder's debugger (docs/ade-debugger.md §2g) ------------------------------------------

    /** The most variable rows a debug answer carries, as a window's bridge reads its panel. */
    static final int DEBUG_ROWS = 200;

    /** How long an evaluation may take before the agent is told it did not answer. */
    static final long EVALUATE_MILLIS = 10_000;

    private static final AtomicLong BRIDGES = new AtomicLong();

    /** Who this bridge's sessions were started by: each chat's bridge is its own starter. */
    private final String starter = "bridge:" + BRIDGES.incrementAndGet();

    /** The session this bridge started last, kept after it ended so its stamps still tell it apart. FX thread. */
    private @Nullable DebugModel lastSession;

    /** The session this bridge acts on: its own live one, else the folder's newest, else its last. FX thread. */
    private @Nullable DebugModel session() {
        FolderDebugger debugger = services.debuggerIfBuilt();
        DebugModel live = debugger == null ? null : debugger.startedBy(starter);
        if (live == null && debugger != null) {
            live = debugger.focused();
        }
        return live != null ? live : lastSession;
    }

    @Override
    public DebugState debugState() {
        McpBridge window = debugOwner();
        if (window != null) {
            return window.debugState();
        }
        return onFx(() -> {
            DebugModel m = session();
            return m == null ? new DebugState("INACTIVE", List.of(), -1, List.of()) : m.snapshot(DEBUG_ROWS);
        });
    }

    @Override
    public long debugStops() {
        McpBridge window = debugOwner();
        if (window != null) {
            return window.debugStops();
        }
        return onFx(() -> {
            DebugModel m = session();
            return m == null ? 0L : m.stopStamp();
        });
    }

    @Override
    public long debugStarts() {
        McpBridge window = debugOwner();
        if (window != null) {
            return window.debugStarts();
        }
        return onFx(() -> {
            DebugModel m = session();
            return m == null ? 0L : m.startStamp();
        });
    }

    @Override
    public @Nullable String startDebugTest(Path file, int line, boolean wholeClass) {
        McpBridge window = debugOwner();
        if (window != null) {
            return window.startDebugTest(file, line, wholeClass); // the window on the folder debugs it (§2d)
        }
        Path test;
        DebugLaunch launch;
        try {
            test = inFolder(file.toString());
            if (!Files.isRegularFile(test)) {
                return "No such file: " + test;
            }
            if (line < 1) {
                return "Give the line of the test method or class.";
            }
            launch = testLaunches.plan(services, settings.get(), test, line, wholeClass);
        } catch (IllegalStateException e) {
            return e.getMessage();
        }
        try {
            services.lsp(); // the sessions' manager is built on it: its first use belongs off the FX thread
        } catch (IllegalStateException noServers) {
            // a set with no language servers: the start below says why it cannot debug
        }
        try {
            return onFx(() -> {
                FolderDebugger debugger = services.debugger();
                DebugModel mine = debugger.startedBy(starter);
                if (mine != null) {
                    return "A debug session this chat started is still running (" + mine.label()
                            + "). Read it with debug_state, or end it with debug_stop first.";
                }
                lastSession = debugger.start(launch, starter);
                return null;
            });
        } catch (IllegalStateException e) {
            return e.getMessage();
        }
    }

    @Override
    public @Nullable String takeCodeReplaceNote() {
        if (debugOwner() != null) {
            return null; // the window's own replaces are said in its Debug window
        }
        return onFx(() -> {
            DebugModel m = session();
            return m == null ? null : m.takeCodeReplaceNote();
        });
    }

    // --- running apps (docs/ade-apply-changes.md) ----------------------------------------------------------

    private volatile @Nullable AdeAppCalls apps;

    /** What knows the folder's running apps. */
    void setApps(AdeAppCalls apps) {
        this.apps = apps;
    }

    private AdeAppCalls apps() {
        AdeAppCalls a = apps;
        if (a == null) {
            throw new IllegalStateException("Running apps are not known here.");
        }
        return a;
    }

    @Override
    public List<RunningApp> runningApps() {
        return apps().running(root());
    }

    @Override
    public RestartedApp restartApp(long pid) {
        return apps().restart(root(), pid);
    }

    /** How often {@link #applyToDebugged} looks whether the edits have landed. */
    private static final long LANDING_POLL_MILLIS = 100;

    @Override
    public @Nullable String applyToDebugged(int timeoutSeconds, java.util.function.BooleanSupplier stopped) {
        McpBridge window = debugOwner();
        if (window != null) {
            return window.applyToDebugged(timeoutSeconds, stopped);
        }
        record Now(DebugModel model, boolean takes, java.time.Instant asOf) {}
        Now now = onFx(() -> {
            DebugModel m = session();
            return m == null || m.ended() ? null : new Now(m, m.takesJavaEdits(), m.codeAsOf());
        });
        if (now == null) {
            return null;
        }
        String label = now.model().label();
        if (!now.takes()) {
            return "The debugged program (" + label + ") cannot take edits while it runs: end it with debug_stop and"
                    + " debug it again to run them.";
        }
        com.editora.dap.DapManager.CodeReplaceMode mode =
                com.editora.dap.DapManager.CodeReplaceMode.of(settings.get().getDebugHotCodeReplace());
        switch (mode) {
            case OFF -> {
                return "The debugged program (" + label + ") keeps the code it started with: the user turned hot code"
                        + " replace off (Settings → Debugging).";
            }
            case MANUAL -> {
                return "The debugged program (" + label + ") takes edits only when the user applies them (Settings →"
                        + " Debugging → Hot code replace: manual). Ask them to press Apply Code Changes.";
            }
            case AUTO -> {
                // below
            }
        }
        java.time.Instant looked = java.time.Instant.now();
        List<Path> changed = AdeSourceChanges.javaChangedSince(root(), now.asOf());
        onFx(() -> {
            changed.forEach(f -> services.javaSourceWritten(f, mode, this::editorConfigCharset));
            return true;
        });
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        while (onFx(services::javaEditsUnderWay)) {
            if (stopped.getAsBoolean() || System.nanoTime() > deadline) {
                return "The edits are still being loaded into the debugged program (" + label
                        + "); debug_state says later what came of it.";
            }
            sleep(LANDING_POLL_MILLIS);
        }
        return onFx(() -> {
            now.model().offeredUpTo(looked);
            String note = now.model().takeCodeReplaceNote();
            return note != null
                    ? note
                    : now.model().ended()
                            ? "The debugged program (" + label + ") ended."
                            : "The debugged program (" + label + ") already runs every Java edit.";
        });
    }

    /** Who this bridge's debug sessions were started by ({@link FolderDebugger#startedBy}): its chat's id there. */
    public String debugStarter() {
        return starter;
    }

    @Override
    public @Nullable String debugControl(String action) {
        McpBridge window = debugOwner();
        if (window != null) {
            return window.debugControl(action);
        }
        return onFx(() -> {
            DebugModel m = session();
            if (m == null || m.ended()) {
                return "No debug session is running.";
            }
            boolean took = switch (action) {
                case "continue" -> m.resume();
                case "over" -> m.stepOver();
                case "into" -> m.stepInto();
                case "out" -> m.stepOut();
                case "stop" -> {
                    m.stop();
                    yield true;
                }
                default -> throw new IllegalStateException("The action is continue, over, into, out or stop.");
            };
            return took ? null : "The program is not paused. debug_state says where it is.";
        });
    }

    @Override
    public String evaluate(String expression) {
        McpBridge window = debugOwner();
        if (window != null) {
            return window.evaluate(expression);
        }
        CompletableFuture<ConsoleEvaluation> answer = new CompletableFuture<>();
        String refused = onFx(() -> {
            DebugModel m = session();
            if (m == null || m.ended()) {
                return "No debug session is running.";
            }
            String[] why = new String[1];
            m.evaluate(expression, answer::complete, r -> why[0] = r);
            return why[0];
        });
        if (refused != null) {
            throw new IllegalStateException(refused);
        }
        ConsoleEvaluation e;
        try {
            e = answer.get(EVALUATE_MILLIS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException t) {
            throw new IllegalStateException("The debugger did not answer within " + EVALUATE_MILLIS / 1000 + " s.");
        } catch (InterruptedException t) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted.");
        } catch (ExecutionException t) {
            Throwable cause = t.getCause() == null ? t : t.getCause();
            throw new IllegalStateException(String.valueOf(cause.getMessage()));
        }
        if (e.failed()) {
            throw new IllegalStateException(e.text().isBlank() ? "The evaluation failed." : e.text());
        }
        return e.text();
    }

    @Override
    public @Nullable String setBreakpoint(String path, int line) {
        try {
            return services.debugger().breakpoints().set(inFolder(path), line);
        } catch (IllegalStateException e) {
            return e.getMessage();
        }
    }

    @Override
    public void removeBreakpoint(String path, int line) {
        services.debugger().breakpoints().remove(inFolder(path), line);
    }

    @Override
    public boolean hasBreakpoint(String path, int line) {
        Path file = inFolder(path);
        return services.debugger().breakpoints().list(file).stream().anyMatch(l -> l.line() == line);
    }

    @Override
    public List<BreakpointInfo> breakpoints(@Nullable Path file) {
        Path only = file == null ? null : inFolder(file.toString());
        List<BreakpointInfo> out = new ArrayList<>();
        for (FolderBreakpoints.Line l : services.debugger().breakpoints().list(only)) {
            out.add(new BreakpointInfo(l.file().toString(), l.line(), l.enabled(), l.condition()));
        }
        return out;
    }

    @Override
    public @Nullable String showOnMap(String title, List<MapStop> stops) {
        return "The Project Map needs an IDE window.";
    }

    @Override
    public List<SpringBean> springBeans(@Nullable String query) {
        throw new IllegalStateException("Spring Boot tools need an IDE window.");
    }

    @Override
    public List<SpringMapping> springMappings(@Nullable String query) {
        throw new IllegalStateException("Spring Boot tools need an IDE window.");
    }

    // --- search, TODOs, Git ---------------------------------------------------------------------------

    /** {@code root} as a folder of this one to search or scan; null when not given. */
    private @Nullable Path subFolder(@Nullable String root) {
        if (root == null) {
            return null;
        }
        Path folder = Path.of(root).toAbsolutePath().normalize();
        if (!Files.isDirectory(folder) && folder.getParent() != null) {
            folder = folder.getParent();
        }
        if (!PathContainment.isWithin(services.root(), folder)) {
            throw new IllegalStateException(
                    "Refused: " + root + " is not in the session folder " + services.root() + ".");
        }
        return folder;
    }

    @Override
    public List<SearchMatch> findInFiles(String query, boolean caseSensitive, boolean regex, boolean wholeWord) {
        return findInFiles(query, caseSensitive, regex, wholeWord, null);
    }

    @Override
    public List<SearchMatch> findInFiles(
            String query, boolean caseSensitive, boolean regex, boolean wholeWord, @Nullable String root) {
        Path folder = subFolder(root);
        Path scope = folder != null ? folder : services.root();
        CompletableFuture<SearchService.Outcome> fut = new CompletableFuture<>();
        // The built-in walker: ripgrep is found and offered by a window's Find in Files.
        search.setBackend(false, List.of(), settings.get().isSearchRespectGitignore());
        search.searchDetached(
                new SearchQuery(query, caseSensitive, regex, wholeWord),
                scope,
                Map.of(),
                fut::complete,
                () -> fut.cancel(false));
        SearchService.Outcome outcome = get(fut, 20, "the search");
        List<SearchMatch> out = new ArrayList<>();
        for (FileResult fr : outcome.files()) {
            for (LineMatch lm : fr.matches()) {
                out.add(new SearchMatch(fr.file().toString(), lm.line(), lm.col(), lm.lineText()));
            }
        }
        return out;
    }

    @Override
    public List<TodoItem> todoScan() {
        return todoScan(null);
    }

    @Override
    public List<TodoItem> todoScan(@Nullable String root) {
        Path folder = subFolder(root);
        Settings s = settings.get();
        if (!s.isTodoHighlight()) {
            return List.of();
        }
        CompletableFuture<TodoService.Outcome> fut = new CompletableFuture<>();
        todos.setRespectGitignore(s.isSearchRespectGitignore());
        todos.scan(
                TodoPatterns.compile(s.getTodoPatterns()),
                folder != null ? folder : services.root(),
                Map.of(),
                fut::complete);
        TodoService.Outcome outcome = get(fut, 30, "the TODO scan");
        List<TodoItem> out = new ArrayList<>();
        for (TodoService.FileTodos ft : outcome.files()) {
            for (TodoMatch m : ft.matches()) {
                TodoComment c = m.parsed();
                out.add(new TodoItem(
                        ft.file().toString(),
                        m.line(),
                        m.col(),
                        c == null ? m.patternName() : c.keyword(),
                        c == null ? null : c.tag(),
                        c == null ? null : c.priority(),
                        m.lineText()));
            }
        }
        return out;
    }

    @Override
    public GitState gitStatus() {
        return gitStatus(null);
    }

    @Override
    public GitState gitStatus(@Nullable String root) {
        Path context = root != null ? Path.of(root) : services.root();
        CompletableFuture<GitService.RepoState> fut = new CompletableFuture<>();
        services.git().status(context, fut::complete);
        GitService.RepoState state = get(fut, 15, "Git");
        Path repo = state.root();
        if (!state.isRepo() || repo == null) {
            return new GitState(false, null, null, null, 0, 0, List.of());
        }
        GitStatus st = state.status();
        List<GitFileState> files = new ArrayList<>();
        for (GitStatus.FileEntry f : st.files()) {
            files.add(
                    new GitFileState(f.path(), String.valueOf(f.index()), String.valueOf(f.worktree()), f.origPath()));
        }
        return new GitState(true, repo.toString(), st.branch(), st.upstream(), st.ahead(), st.behind(), files);
    }

    // --- Local History --------------------------------------------------------------------------------

    /** {@code path}'s revisions in every bucket, newest first. */
    private List<HistoryRevision> revisions(String path) {
        Path file = inFolder(path);
        String key = PathKeys.normalizedKey(file);
        return onFx(() -> HistoryQueries.mergedRevisions(
                new ArrayList<>(shared.historyByProject().values()), key));
    }

    @Override
    public List<HistoryEntry> localHistory(String path) {
        List<HistoryRevision> revs = revisions(path);
        List<HistoryEntry> out = new ArrayList<>();
        for (int i = 0; i < revs.size(); i++) {
            HistoryRevision rev = revs.get(i);
            out.add(new HistoryEntry(i, rev.timestamp(), rev.reason(), rev.label(), rev.sizeBytes()));
        }
        return out;
    }

    @Override
    public String localHistoryText(String path, int index) {
        List<HistoryRevision> revs = revisions(path);
        if (index < 0 || index >= revs.size()) {
            throw new IllegalStateException("No revision " + index + ": the file has " + revs.size() + ".");
        }
        CompletableFuture<String> f = new CompletableFuture<>();
        HistoryRevision rev = revs.get(index);
        onFx(() -> {
            shared.historyService().content(rev, text -> f.complete(text == null ? "" : text));
            return null;
        });
        return get(f, LSP_WAIT_SECONDS, "the revision");
    }

    // --- language servers -----------------------------------------------------------------------------

    /**
     * Opens {@code file} on the folder's language server (starting it when none runs), unless the folder's
     * manager has it open already; null when it is served, else why not. Off the FX thread.
     */
    private @Nullable String serve(Path file) {
        if (!Files.isRegularFile(file)) {
            return "No such file: " + file;
        }
        String name = String.valueOf(file.getFileName());
        String language = LanguageRegistry.forFileName(name);
        String serverId = LspServerRegistry.serverIdFor(language);
        if (serverId == null || !settings.get().isLspSupport()) {
            return "No language server serves this file.";
        }
        LspManager lsp = services.lsp();
        if (onFx(() -> lsp.isManaged(file))) {
            return null;
        }
        String text = readLf(file);
        String head = LspServerRegistry.JAVA_SERVER_ID.equals(serverId) ? text : "";
        Path root =
                LspCoordinator.diskRoot(new LspRootMemo.Key(services.root(), file, serverId, lsp.looseRoot()), head);
        Path serverRoot = root != null ? root : services.root();
        onFx(() -> {
            if (!lsp.isManaged(file)) {
                lsp.openDocument(file, serverRoot, language, text);
            }
            return null;
        });
        opened.add(file);
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(OPEN_WAIT_MILLIS);
        while (!onFx(() -> lsp.isManaged(file))) {
            if (System.nanoTime() > deadline) {
                return "No language server serves this file.";
            }
            sleep(50);
        }
        return null;
    }

    /** {@link #serve}, or the refusal thrown. */
    private Path served(@Nullable String path) {
        Path file = inFolder(path);
        String refusal = serve(file);
        if (refusal != null) {
            throw new IllegalStateException(refusal);
        }
        return file;
    }

    /**
     * Has {@code file}'s server look at it as it is on disk (C4), opening it as {@link #serve} does; null when no server
     * checks it. Unlike an edit tool's wait, it says when the server's report is of this text and its work is done.
     */
    AdeDiagnosticsCheck.@Nullable Asked askAsOnDisk(Path file) {
        LspManager lsp = services.lsp();
        long before = services.diagnostics().version(file);
        java.util.concurrent.atomic.AtomicBoolean same = new java.util.concurrent.atomic.AtomicBoolean();
        if (onFx(() -> lsp.isManaged(file))) {
            String text = readLf(file); // open already, maybe with the text it had before an edit made elsewhere
            if (!onFx(() -> lsp.changeDocument(file, text, () -> same.set(true)))) {
                same.set(true);
            }
        } else if (serve(file) != null) {
            return null;
        }
        return new AdeDiagnosticsCheck.Asked(
                () -> {
                    long now = services.diagnostics().version(file);
                    return now > before || (same.get() && now > 0);
                },
                () -> onFx(() -> lsp.settled(file)));
    }

    @Override
    public @Nullable String openForLanguageServer(String path) {
        try {
            return serve(inFolder(path));
        } catch (IllegalStateException e) {
            return e.getMessage();
        }
    }

    @Override
    public void releaseLanguageServerFiles() {
        if (opened.isEmpty()) {
            return;
        }
        LspManager lsp = services.lspIfBuilt();
        List<Path> files = List.copyOf(opened);
        opened.clear();
        if (lsp == null) {
            return;
        }
        // Each closed document lets its server's idle eviction run: a server nothing has open stops after a while.
        Platform.runLater(() -> files.forEach(lsp::closeDocument));
    }

    @Override
    public long diagnosticsVersion(String path) {
        // 0 until a server reports, as a window answers: an edit_file before the folder's first server started
        // must still wait for that server's first report, not say "no errors" at once (-1 means "don't wait").
        return services.diagnostics().version(Path.of(path).toAbsolutePath().normalize());
    }

    @Override
    public List<Diagnostic> getDiagnostics(@Nullable String path) {
        Path file = inFolder(path);
        List<Diagnostic> out = new ArrayList<>();
        for (LspDiagnostic d : services.diagnostics().of(file)) {
            out.add(new Diagnostic(
                    d.startLine() + 1,
                    d.startCol() + 1,
                    d.endLine() + 1,
                    d.endCol() + 1,
                    d.severity().name(),
                    d.message(),
                    d.origin()));
        }
        return out;
    }

    @Override
    public List<Location> navigate(@Nullable String path, int line, int column, boolean references) {
        Path file = served(path);
        LspManager lsp = services.lsp();
        CompletableFuture<List<LspManager.Target>> f = new CompletableFuture<>();
        onFx(() -> {
            Consumer<String> failed = why -> f.completeExceptionally(new IllegalStateException(why));
            if (references) {
                lsp.references(file, line - 1, Math.max(0, column - 1), f::complete, failed);
            } else {
                lsp.definition(file, line - 1, Math.max(0, column - 1), f::complete, failed);
            }
            return null;
        });
        List<Location> out = new ArrayList<>();
        for (LspManager.Target t : get(f, LSP_WAIT_SECONDS, references ? "references" : "the definition")) {
            if (t.file() != null) {
                out.add(new Location(t.file().toString(), t.line() + 1, t.character() + 1));
            } else if (t.classFileUri() != null) {
                out.add(new Location(t.classFileUri(), t.line() + 1, t.character() + 1));
            }
        }
        return out;
    }

    @Override
    public String hover(@Nullable String path, int line, int column) {
        Path file = served(path);
        LspManager lsp = services.lsp();
        CompletableFuture<String> f = new CompletableFuture<>();
        onFx(() -> {
            lsp.hoverAt(
                    file,
                    null,
                    line - 1,
                    Math.max(0, column - 1),
                    text -> f.complete(text == null ? "" : text),
                    why -> f.completeExceptionally(new IllegalStateException(why)));
            return null;
        });
        return get(f, LSP_WAIT_SECONDS, "the hover");
    }

    @Override
    public List<WorkspaceSymbol> workspaceSymbols(String query) {
        LspManager lsp = services.lspIfBuilt();
        Path anchor = null;
        if (lsp != null) {
            for (Path p : opened) {
                if (onFx(() -> lsp.isManaged(p))) {
                    anchor = p;
                    break;
                }
            }
        }
        if (lsp == null || anchor == null) {
            // Decision 5: a server starts only when a tool asks about a file, never for a symbol search.
            throw new IllegalStateException("No language server runs on this folder yet: read a file first.");
        }
        Path at = anchor;
        CompletableFuture<List<LspManager.WorkspaceSymbolMatch>> f = new CompletableFuture<>();
        onFx(() -> {
            lsp.workspaceSymbols(at, query, ms -> {
                int head = Math.min(ms.size(), WindowMcpBridge.MCP_RESOLVE_LIMIT);
                lsp.resolveWorkspaceSymbols(ms.subList(0, head), resolved -> {
                    List<LspManager.WorkspaceSymbolMatch> all = new ArrayList<>(resolved);
                    all.addAll(ms.subList(head, ms.size()));
                    f.complete(all);
                });
            });
            return null;
        });
        List<WorkspaceSymbol> out = new ArrayList<>();
        for (LspManager.WorkspaceSymbolMatch s : get(f, LSP_WAIT_SECONDS, "the symbols")) {
            out.add(new WorkspaceSymbol(
                    s.name(),
                    s.container(),
                    s.kind(),
                    s.file() == null ? "" : s.file().toString(),
                    s.needsResolve() ? 0 : s.line() + 1));
        }
        return out;
    }

    @Override
    public List<Symbol> documentSymbols(@Nullable String path) {
        Path file = served(path);
        LspManager lsp = services.lsp();
        CompletableFuture<List<SymbolNode>> f = new CompletableFuture<>();
        onFx(() -> {
            if (lsp.supportsDocumentSymbols(file)) {
                lsp.documentSymbols(file, f::complete);
            } else {
                f.complete(List.of());
            }
            return null;
        });
        return WindowMcpBridge.mapMcpSymbols(get(f, LSP_WAIT_SECONDS, "the outline"));
    }

    @Override
    public String renameSymbol(String path, int line, int column, String newName) {
        // The native agent's rename_symbol: the MCP tool's plan, applied at once (its approval is the harness's own).
        return applyChange(planRename(path, line, column, newName), null, "");
    }

    // --- structure and refactoring (docs/mcp-refactor-tools.md) ------------------------------------------------------

    @Override
    public List<Location> implementations(@Nullable String path, int line, int column, boolean typeDefinition) {
        return McpCodeCalls.implementations(services.lsp(), served(path), line, column, typeDefinition);
    }

    @Override
    public List<HierarchyItem> hierarchy(
            @Nullable String path, int line, int column, boolean calls, @Nullable Boolean up, int depth, int cap) {
        return McpCodeCalls.hierarchy(services.lsp(), served(path), line, column, calls, up, depth, cap);
    }

    @Override
    public List<CodeActionInfo> codeActions(
            @Nullable String path,
            int startLine,
            int startColumn,
            int endLine,
            int endColumn,
            @Nullable List<String> kinds) {
        return McpCodeCalls.codeActions(
                services.lsp(), served(path), startLine, startColumn, endLine, endColumn, kinds);
    }

    /**
     * This folder's handle of a planned change: a workspace edit to write file by file, or a formatting of one file
     * from the text it was asked for.
     */
    private record FolderPlan(
            WorkspaceEditMapper.@Nullable Mapped mapped,
            @Nullable Path formatted,
            @Nullable String snapshot,
            List<com.editora.text.LspTextEdit> formatEdits) {}

    @Override
    public PlannedChange planRename(@Nullable String path, int line, int column, String newName) {
        Path file = served(path);
        LspManager lsp = services.lsp();
        CompletableFuture<WorkspaceEditMapper.Mapped> preview = new CompletableFuture<>();
        onFx(() -> {
            lsp.previewRename(file, line - 1, Math.max(0, column - 1), newName, (mapped, why) -> {
                if (mapped == null) {
                    preview.completeExceptionally(new IllegalStateException(
                            why == null || why.isBlank() ? "The language server cannot rename there." : why));
                } else {
                    preview.complete(mapped);
                }
            });
            return null;
        });
        WorkspaceEditMapper.Mapped mapped = get(preview, LSP_WAIT_SECONDS, "the rename");
        if (mapped.edits().isEmpty() && mapped.renames().isEmpty()) {
            throw new IllegalStateException("The language server found nothing to rename there.");
        }
        return new PlannedChange(
                "Rename to " + newName,
                file.toString(),
                McpCodeCalls.files(mapped, McpCodeCalls::diskText),
                McpCodeCalls.movesFiles(mapped),
                null,
                new FolderPlan(mapped, null, null, List.of()));
    }

    @Override
    public PlannedChange planFormat(@Nullable String path, int startLine, int endLine) {
        Path file = served(path);
        String text = readLf(file);
        com.editora.lsp.FormattingIndent indent = McpCodeCalls.folderIndent(
                text,
                settings.get().isEditorConfigSupport()
                        ? com.editora.editorconfig.EditorConfig.resolveFor(file)
                        : com.editora.editorconfig.EditorConfigProperties.EMPTY);
        List<com.editora.text.LspTextEdit> edits =
                McpCodeCalls.formatEdits(services.lsp(), file, indent, text, startLine, endLine);
        return new PlannedChange(
                "Format " + file.getFileName(),
                file.toString(),
                McpCodeCalls.formatted(file, text, edits),
                false,
                null,
                new FolderPlan(null, file, text, edits));
    }

    @Override
    public PlannedChange planCodeAction(@Nullable String path, Object handle) {
        if (!(handle instanceof LspManager.CodeActionItem item)) {
            throw new IllegalStateException("That code action was not listed for this folder.");
        }
        Path file = served(path);
        McpCodeCalls.Resolved r = McpCodeCalls.resolve(services.lsp(), file, item);
        WorkspaceEditMapper.Mapped mapped = r.mapped();
        if (r.command() != null) {
            throw new IllegalStateException("\"" + item.title() + "\" runs a command on the language server, and that"
                    + " needs an IDE window on this folder. Open it with open_file first, or make the change with your"
                    + " own file tools.");
        }
        if (mapped == null) {
            throw new IllegalStateException("\"" + item.title() + "\" changes nothing.");
        }
        return new PlannedChange(
                item.title(),
                file.toString(),
                McpCodeCalls.files(mapped, McpCodeCalls::diskText),
                McpCodeCalls.movesFiles(mapped),
                null,
                new FolderPlan(mapped, null, null, List.of()));
    }

    @Override
    public String applyChange(PlannedChange change, @Nullable List<String> kept, String agent) {
        if (!(change.handle() instanceof FolderPlan plan)) {
            throw new IllegalStateException("That change was not planned for this folder.");
        }
        Path formatted = plan.formatted();
        if (formatted != null) {
            String now = readLf(formatted);
            if (!now.equals(plan.snapshot())) {
                throw new IllegalStateException(
                        "The file changed since it was formatted; nothing was applied. Format it again.");
            }
            String refusal = write(formatted, SpringBootUpgrade.apply(now, plan.formatEdits()));
            if (refusal != null) {
                throw new IllegalStateException(refusal);
            }
            return change.what() + ": " + plan.formatEdits().size()
                    + " edits. The file's previous text is in Local History.";
        }
        WorkspaceEditMapper.Mapped mapped = McpCodeCalls.keep(Objects.requireNonNull(plan.mapped()), kept);
        if (McpCodeCalls.movesFiles(mapped)) {
            throw new IllegalStateException(
                    "This change moves, creates or deletes files: it needs an IDE window on this folder.");
        }
        List<String> failed = writeEdits(mapped);
        String done = McpCodeCalls.summary(change, kept);
        if (!failed.isEmpty()) {
            return done + " Not applied in " + failed.size() + ": " + String.join("; ", failed);
        }
        return done + " Each file's previous text is in Local History.";
    }

    /**
     * Writes each file of {@code mapped} through the windowless writer (one Local History copy per file, a dirty
     * window buffer refused), the edits applied to the file as the server saw it; the files it could not write, with
     * the reason.
     */
    private List<String> writeEdits(WorkspaceEditMapper.Mapped mapped) {
        List<String> failed = new ArrayList<>();
        for (WorkspaceEditMapper.FileEdit fe : mapped.edits()) {
            Path target = fe.file().toAbsolutePath().normalize();
            if (!PathContainment.isWithin(services.root(), target)) {
                failed.add(target + " (outside the session folder)");
                continue;
            }
            String text = readLf(target);
            if (fe.expectedText() != null && !fe.expectedText().equals(text)) {
                failed.add(target + ": it changed since the change was planned");
                continue;
            }
            String key = PathKeys.key(target);
            boolean knew = services.served().knows(key, text);
            services.served().served(key, text); // the server computed the edit from this text
            String refusal = write(target, SpringBootUpgrade.apply(text, fe.edits()));
            if (refusal != null) {
                if (!knew) {
                    services.served().forget(key);
                }
                failed.add(target + ": " + refusal);
            }
        }
        return failed;
    }

    // --- reviews --------------------------------------------------------------------------------------

    /** The review store as windows keep it. FX thread. */
    private ReviewStorage reviews() {
        ReviewStorage r = reviews;
        if (r == null) {
            r = new ReviewStorage(shared, () -> settings.get().isReviewsInProject(), new ReviewStorage.Changes() {
                @Override
                public void changed(String repoKey) {}

                @Override
                public void unsaved(Path file, String problem) {}
            });
            reviews = r;
        }
        return r;
    }

    /** The repository that holds {@code fileOrFolder} and its threads, loaded if need be. */
    private ReviewCoordinator.Place reviewPlace(Path fileOrFolder, boolean isFile) {
        Path root = null;
        try {
            root = McpAccess.nearestRepository(
                    PathContainment.realOrNearest(fileOrFolder.toAbsolutePath().normalize()));
        } catch (IOException | RuntimeException e) {
            root = null;
        }
        if (root == null) {
            throw new IllegalStateException(
                    "Not in a Git repository: review comments are kept per repository: " + fileOrFolder);
        }
        String rel = "";
        if (isFile) {
            String r = ReviewKeys.relativePath(root, fileOrFolder);
            if (r == null) {
                throw new IllegalStateException("Not a file of the repository " + root + ": " + fileOrFolder);
            }
            rel = r;
        }
        ReviewCoordinator.Place place = new ReviewCoordinator.Place(root, ReviewKeys.repoKey(root), rel);
        if (!onFx(() -> reviews().isLoaded(place.repoKey()))) {
            List<ReviewThread> read = ProjectReviewFile.read(root);
            Path at = root;
            onFx(() -> {
                if (!reviews().isLoaded(place.repoKey())) {
                    reviews().loaded(place.repoKey(), at, new ProjectReviewFile.Read(read, null, null), -1L);
                }
                return null;
            });
        }
        return place;
    }

    /** {@code file}'s text on disk, when it is of a size an agent is served; else null. */
    private static @Nullable String reviewText(Path file) {
        try {
            return Files.isRegularFile(file) && Files.size(file) <= AcpFsGuard.MAX_READ_BYTES
                    ? Files.readString(file)
                    : null;
        } catch (IOException | UncheckedIOException e) {
            return null;
        }
    }

    @Override
    public List<ReviewThreadInfo> listReviews(@Nullable String path, boolean all) {
        return listReviews(path, all, null);
    }

    @Override
    public List<ReviewThreadInfo> listReviews(@Nullable String path, boolean all, @Nullable String root) {
        Path file = path == null ? null : inFolder(path);
        ReviewCoordinator.Place place = file != null
                ? reviewPlace(file, true)
                : reviewPlace(root != null ? Path.of(root) : services.root(), false);
        String only = file == null ? null : place.path();
        List<ReviewThread> list = onFx(() -> reviews().threads(place.repoKey()));
        Map<String, String> texts = new HashMap<>();
        Map<String, Optional<Path>> files = new HashMap<>();
        List<ReviewThreadInfo> out = new ArrayList<>();
        for (ReviewThread t : list) {
            if ((only != null && !only.equals(t.path())) || (!all && !t.open())) {
                continue;
            }
            Path abs = files.computeIfAbsent(
                            t.path(), k -> Optional.ofNullable(ReviewKeys.resolveWithin(place.root(), k)))
                    .orElse(null);
            if (abs == null) {
                continue;
            }
            String text = texts.computeIfAbsent(t.path(), k -> {
                String read = reviewText(abs);
                return read == null ? "" : read;
            });
            var at = ReviewAnchors.locate(t, text);
            List<ReviewCommentInfo> comments = new ArrayList<>();
            for (ReviewComment c : t.comments()) {
                comments.add(new ReviewCommentInfo(
                        c.id(),
                        c.author().kind().name().toLowerCase(Locale.ROOT),
                        c.author().name(),
                        c.body(),
                        c.suggestion(),
                        c.createdAt()));
            }
            out.add(new ReviewThreadInfo(
                    t.id(),
                    abs.toString(),
                    at.startLine() + 1,
                    at.endLine() + 1,
                    at.outdated(),
                    t.state().name().toLowerCase(Locale.ROOT),
                    t.stateNote(),
                    t.severity() == null ? null : t.severity().name().toLowerCase(Locale.ROOT),
                    t.category(),
                    comments));
        }
        return out;
    }

    @Override
    public ReviewAdded addReview(
            String path,
            int startLine,
            int endLine,
            String body,
            @Nullable String suggestion,
            @Nullable String severity,
            @Nullable String category,
            String agent) {
        Path file;
        try {
            file = inFolder(path);
        } catch (IllegalStateException e) {
            return new ReviewAdded(null, e.getMessage(), 0, 0);
        }
        ReviewThread.Severity level = null;
        if (severity != null) {
            try {
                level = ReviewThread.Severity.valueOf(severity.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return new ReviewAdded(null, "severity must be one of blocker, important, minor, nit.", 0, 0);
            }
        }
        ReviewCoordinator.Place place = reviewPlace(file, true);
        String text = reviewText(file);
        if (text == null) {
            return new ReviewAdded(null, "Cannot read " + path, 0, 0);
        }
        int lines = text.split("\n", -1).length;
        int last = endLine <= 0 ? startLine : endLine;
        if (startLine < 1 || last < startLine || last > lines) {
            return new ReviewAdded(
                    null, "Lines " + startLine + "-" + last + " are not in the file (it has " + lines + ").", 0, 0);
        }
        TextAnchor anchor = ReviewAnchors.capture(text, startLine - 1, last - 1);
        ReviewThread.Severity sev = level;
        String id = onFx(() -> {
            List<ReviewThread> now = reviews().threads(place.repoKey());
            if (sev != null) {
                for (ReviewThread t : now) {
                    if (t.state() == ReviewThread.State.DISMISSED
                            && t.severity() != null
                            && t.path().equals(place.path())
                            && t.anchor().selectedText().equals(anchor.selectedText())) {
                        return null; // the user dismissed this finding
                    }
                }
            }
            ReviewThreads.Start what =
                    new ReviewThreads.Start(place.path(), ReviewThread.Side.NEW, null, anchor, sev, category);
            List<ReviewThread> next = threads.start(now, what, ReviewAuthor.agent(agent), body, suggestion);
            reviews().set(place.repoKey(), place.root(), next);
            return next.get(next.size() - 1).id();
        });
        if (id == null) {
            return new ReviewAdded(null, "The user dismissed a finding on these lines; do not raise it again.", 0, 0);
        }
        return new ReviewAdded(id, null, startLine, last);
    }

    @Override
    public @Nullable String replyReview(String threadId, String body, @Nullable String suggestion, String agent) {
        ReviewCoordinator.Place place = reviewPlace(services.root(), false);
        return onFx(() -> {
            List<ReviewThread> now = reviews().threads(place.repoKey());
            if (now.stream().noneMatch(t -> t.id().equals(threadId))) {
                return "No review thread " + threadId + " in this repository.";
            }
            reviews()
                    .set(
                            place.repoKey(),
                            place.root(),
                            threads.reply(now, threadId, ReviewAuthor.agent(agent), body, suggestion));
            return null;
        });
    }

    @Override
    public @Nullable String resolveReview(String threadId, String note, String agent) {
        ReviewCoordinator.Place place = reviewPlace(services.root(), false);
        return onFx(() -> {
            List<ReviewThread> now = reviews().threads(place.repoKey());
            ReviewThread t = now.stream()
                    .filter(x -> x.id().equals(threadId))
                    .findFirst()
                    .orElse(null);
            if (t == null) {
                return "No review thread " + threadId + " in this repository.";
            }
            if (!t.open()) {
                return "Review thread " + threadId + " is not open.";
            }
            String stateNote = com.editora.i18n.Messages.tr("review.note.resolvedBy", agent, note.strip());
            reviews().set(place.repoKey(), place.root(), threads.resolve(now, threadId, stateNote));
            return null;
        });
    }

    // --- helpers --------------------------------------------------------------------------------------

    /** Runs {@code task} on the FX thread and waits for it, as a window's bridge does. */
    private static <T> T onFx(Supplier<T> task) {
        return WindowMcpBridge.mcpOnFx(task);
    }

    private static <T> T get(CompletableFuture<T> f, long seconds, String what) {
        try {
            return f.get(seconds, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw new IllegalStateException("No answer for " + what + " in time.");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new IllegalStateException(String.valueOf(cause.getMessage()));
        } catch (java.util.concurrent.CancellationException e) {
            throw new IllegalStateException("No answer for " + what + ": it was abandoned.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted.");
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted.");
        }
    }
}
