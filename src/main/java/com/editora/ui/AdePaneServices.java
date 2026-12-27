package com.editora.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import javafx.stage.Window;

import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.io.PathKeys;
import com.editora.process.BlockingTasks;
import com.editora.process.ListeningScan;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.process.RemoteProcess;
import com.editora.project.ProjectServicesRegistry;
import com.editora.terminal.ShellIntegration;
import com.editora.terminal.TerminalPalette;
import com.editora.terminal.TerminalPalettes;
import com.editora.terminal.TerminalThemes;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The app's {@link AdePaneHost} for the ADE window's side panes: a folder's services from the app's registry, the IDE
 * window on a folder through {@link WindowManager#inIdeOn}, and shells as the IDE's Terminal opens them. FX thread,
 * but {@link #io} and the shells' start.
 */
final class AdePaneServices implements AdePaneHost {

    /** What the region cycle needs from a focused terminal, beside the IDE's own pass-through commands. */
    static final List<String> ADE_TERMINAL_COMMANDS = List.of("window.other", "window.otherReverse");

    private final WindowManager windows;
    private final SharedConfig shared;
    private final Supplier<Set<Path>> liveFolders;
    private final Supplier<@Nullable Window> window;
    private @Nullable ExecutorService io;
    private @Nullable Path integration;
    private boolean integrationTried;

    /** The runs the Run pane's Start began (G13): ended with the window. */
    private final AdeConfigRuns configRuns;

    /** What the chats' agents are told of the configurations the Run pane started. FX thread. */
    final AdeRunNotes runNotes = new AdeRunNotes();

    /** How long after an IDE window's Run is asked for its console may still be idle: the save before it runs first. */
    static final long IDE_START_GRACE_NANOS = 3_000_000_000L;

    AdePaneServices(
            WindowManager windows,
            SharedConfig shared,
            Supplier<Set<Path>> liveFolders,
            Supplier<@Nullable Window> window) {
        this.windows = windows;
        this.shared = shared;
        this.liveFolders = liveFolders;
        this.window = window;
        this.configRuns = new AdeConfigRuns(
                shared.getConfigDir().resolve("ade-runs"), (folder, log) -> openInIde(folder, log, 0), this::restart);
    }

    /** The runs the Run pane's Start began, and a worktree's setup and teardown. */
    AdeConfigRuns configRuns() {
        return configRuns;
    }

    @Override
    public com.editora.browser.ChatBrowsers browsers() {
        return com.editora.browser.ChatBrowsers.app(
                shared.getConfigDir(), () -> shared.getSettings().getAdeBrowserProgram());
    }

    @Override
    public ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
        return windows.projectServices().acquire(folder, "ade-pane:" + folder);
    }

    @Override
    public com.editora.project.@Nullable ProjectServices liveServices(Path folder) {
        return windows.projectServices().live(folder);
    }

    @Override
    public void openInIde(Path folder, Path file, int line) {
        windows.openInIdeOn(folder, file, line);
    }

    @Override
    public void showInIde(Path folder, String toolWindow) {
        windows.inIdeOn(folder, c -> {
            ToolWindow tw = switch (toolWindow) {
                case TERMINAL -> c.terminalToolWindow;
                case TEST_RESULTS -> c.testResultsToolWindow;
                case PROBLEMS -> c.problemsToolWindow;
                case RUN -> c.runToolWindow;
                case GIT_LOG -> c.gitLogToolWindow;
                case DEBUG -> c.debugToolWindow;
                default -> c.projectToolWindow;
            };
            if (tw != null) {
                c.toolWindows.open(tw, true);
            }
        });
    }

    @Override
    public boolean ideWindowOn(Path folder) {
        return windows.ideWindowOn(folder);
    }

    @Override
    public com.editora.mcp.McpBridge.@Nullable DebugState windowDebugState(Path folder) {
        com.editora.mcp.McpBridge window = windows.windowBridgeOn(folder);
        return window == null ? null : window.debugState();
    }

    @Override
    public boolean debugSupport() {
        return shared.getSettings().isDebugSupport();
    }

    @Override
    public boolean windowDebugControl(Path folder, String action) {
        com.editora.mcp.McpBridge window = windows.windowBridgeOn(folder);
        return window != null && window.debugControl(action) == null;
    }

    @Override
    public void openUrl(String url) {
        windows.openUrlFromAde(url);
    }

    @Override
    public TerminalPanel.Shells shells() {
        return (dir, shell) -> TerminalCoordinator.shellIn(dir, shell, this::integration, message -> {});
    }

    /** The shell-integration scripts on this machine, installed once; null when off or not possible. Any thread. */
    private synchronized @Nullable Path integration() {
        if (!shared.getSettings().isTerminalShellIntegration()) {
            return null;
        }
        if (!integrationTried) {
            integrationTried = true;
            try {
                integration = ShellIntegration.installLocal(shared.getConfigDir());
            } catch (IOException | RuntimeException e) {
                integration = null;
            }
        }
        return integration;
    }

    @Override
    public TerminalPanel.Config terminalConfig() {
        TerminalPanel.Config ide = TerminalCoordinator.config(shared.getSettings());
        List<String> commands = new ArrayList<>(ide.ideCommands());
        for (String id : ADE_TERMINAL_COMMANDS) {
            if (!commands.contains(id)) {
                commands.add(id);
            }
        }
        return new TerminalPanel.Config(
                ide.fontFamily(),
                ide.fontSize(),
                ide.scrollback(),
                ide.cursor(),
                ide.bell(),
                ide.shell(),
                List.copyOf(commands),
                ide.confirmClose(),
                ide.typeAhead(),
                ide.macOptionIsMeta(),
                ide.confirmMultilinePaste(),
                ide.copyOnSelect(),
                ide.clipboardWrites(),
                ide.notifications());
    }

    @Override
    public TerminalPalette terminalPalette() {
        Settings s = shared.getSettings();
        TerminalPalette own = TerminalThemes.palette(s.getTerminalTheme());
        if (own != null) {
            return own;
        }
        return Themes.isDark(s.getTheme()) ? TerminalPalettes.EDITORA_DARK : TerminalPalettes.EDITORA_LIGHT;
    }

    @Override
    public boolean confirmClose(String title, List<String> programs) {
        return Confirm.ask(window.get(), TerminalCoordinator.closeQuestion(title, programs));
    }

    @Override
    public Set<Path> liveFolders() {
        return liveFolders.get();
    }

    @Override
    public synchronized java.util.concurrent.Executor io() {
        ExecutorService pool = io;
        if (pool == null) {
            pool = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "ade-panes-io");
                t.setDaemon(true);
                return t;
            });
            io = pool;
        }
        return pool;
    }

    // --- the Run pane's Running section ------------------------------------------------------------------------------

    /** How long a stopped app has to end by itself before it is forced: a Spring Boot app's shutdown hooks. */
    static final long STOP_GRACE_MS = 5000;

    private @Nullable ListeningScan listening;

    @Override
    public synchronized ListeningScan listening() {
        ListeningScan scan = listening;
        if (scan == null) {
            scan = ListeningScan.forThisOs();
            listening = scan;
        }
        return scan;
    }

    @Override
    public List<AdeRunningApps.IdeRun> ideRuns(Path folder) {
        Path key = folder.toAbsolutePath().normalize();
        List<AdeRunningApps.IdeRun> out = new ArrayList<>();
        for (MainController c : windows.liveControllers()) {
            Process p = c.runCoordinator.runningProcess();
            if (p == null) {
                continue;
            }
            ProcessLabel label = ProcessRegistry.labelOf(p);
            Path dir = label == null ? null : label.root();
            Path root = c.windowProjectRoot();
            boolean here = (dir != null && dir.toAbsolutePath().normalize().startsWith(key))
                    || (root != null && PathKeys.samePath(root.toAbsolutePath().normalize(), key));
            if (here) {
                out.add(new AdeRunningApps.IdeRun(
                        p.pid(),
                        dir,
                        c.runCoordinator::stopRun,
                        () -> showRun(c),
                        null,
                        (java.util.function.Consumer<@Nullable String> done) -> restartInIde(c, p, done),
                        null));
            }
        }
        out.addAll(configRuns.runs(key)); // started from the ADE (G13)
        return out;
    }

    /**
     * Restarts {@code run}, one the ADE started: ends it and what it started, then starts its configuration again, as
     * Start does, so the chats hear of it too. FX thread.
     */
    private void restart(
            AdeConfigRuns.Run run, AdeConfigRuns.Again again, java.util.function.Consumer<@Nullable String> done) {
        if (!restarting.add(run)) {
            done.accept(tr("ade.running.restarting", run.name())); // the user's and an agent's at once: one start
            return;
        }
        BlockingTasks.named("ade-run-restart").execute(() -> {
            boolean ended = AdeConfigRuns.end(run);
            javafx.application.Platform.runLater(() -> {
                restarting.remove(run);
                if (ended) {
                    startConfiguration(again.config(), again.project(), run.folder(), done);
                } else {
                    done.accept(tr("ade.running.stillRuns", run.name()));
                }
            });
        });
    }

    /** The runs a Restart is ending. FX thread. */
    private final Set<AdeConfigRuns.Run> restarting = new HashSet<>();

    /** The IDE window whose Run console runs process {@code pid}; null when none does. FX thread. */
    @Nullable
    MainController windowRunning(long pid) {
        for (MainController c : windows.liveControllers()) {
            Process p = c.runCoordinator.runningProcess();
            if (p != null && p.pid() == pid) {
                return c;
            }
        }
        return null;
    }

    /** A configuration the Run pane started here: its folder and name. */
    private record StartedAs(Path folder, @Nullable String name) {}

    /** The last run of each, kept after it ended: a Restart asks how it went. FX thread. */
    private final java.util.Map<StartedAs, AdeConfigRuns.Run> lastStarted = new java.util.HashMap<>();

    /** The last run of configuration {@code name} started here in {@code folder}, ended or not. FX thread. */
    AdeConfigRuns.@Nullable Run lastStarted(Path folder, @Nullable String name) {
        return lastStarted.get(new StartedAs(folder.toAbsolutePath().normalize(), name));
    }

    /** The folders, as they were opened, that a run started here or an IDE window's run can be in. FX thread. */
    Set<Path> runFolders() {
        Set<Path> out = new HashSet<>();
        for (AdeConfigRuns.Run run : configRuns.all()) {
            out.add(run.folder());
        }
        for (MainController c : windows.liveControllers()) {
            Path root = c.windowProjectRoot();
            if (root != null) {
                out.add(root.toAbsolutePath().normalize());
            }
        }
        return out;
    }

    /** Whether {@code c}'s window is still open. FX thread. */
    boolean open(MainController c) {
        return windows.liveControllers().contains(c);
    }

    /** What {@link #startInIde} started last in each IDE window: Restart starts the same configuration again. */
    private final java.util.Map<MainController, IdeStart> ideStarts = new java.util.WeakHashMap<>();

    /** A configuration started in an IDE window: how it was asked for, and how its run is doing. */
    private record IdeStart(
            com.editora.config.RunConfiguration config, Path project, Path folder, Supplier<AdeRunNotes.State> state) {}

    /**
     * Restarts {@code program}, which {@code c}'s Run console runs: the configuration again when the Run pane started
     * it there, else as the window's own Rerun does. FX thread.
     */
    private void restartInIde(MainController c, Process program, java.util.function.Consumer<@Nullable String> done) {
        IdeStart start = ideStarts.get(c);
        AdeRunNotes.State now = start == null ? null : start.state().get();
        if (start != null && now != null && now.phase() == AdeRunNotes.Phase.RUNNING && now.pid() == program.pid()) {
            c.runCoordinator.restartRun(() -> startInIde(start.config(), start.project(), start.folder(), done));
            return;
        }
        c.runCoordinator.restartRun(() -> {
            c.runCoordinator.rerunLast();
            done.accept(null);
        });
    }

    @Override
    public List<com.editora.config.RunConfiguration> runConfigurations(Path project) {
        com.editora.config.Project p = shared.projects().find(project);
        if (p == null) {
            return List.of(); // run configurations belong to projects (adl, 2026-10-16)
        }
        com.editora.config.WorkspaceState state = com.editora.config.migration.ConfigMigrations.readVersioned(
                shared.projects().stateFile(p),
                new com.fasterxml.jackson.databind.ObjectMapper(),
                new com.editora.config.WorkspaceState(),
                com.editora.config.migration.ConfigSchema.WORKSPACE);
        return List.copyOf(state.getRunConfigurations());
    }

    @Override
    public AdeConfigRuns.@Nullable Found projectRun(Path folder) {
        Settings settings = shared.getSettings();
        return AdeConfigRuns.detect(
                folder.toAbsolutePath().normalize(),
                java.nio.file.Files::isRegularFile,
                AdeConfigRuns::readBuildFile,
                settings.getMavenCommand(),
                settings.getGradleCommand());
    }

    @Override
    public void startConfiguration(
            com.editora.config.RunConfiguration config,
            Path project,
            Path folder,
            java.util.function.Consumer<@Nullable String> done) {
        if (AdeConfigRuns.ideOnly(config) != null) {
            startInIde(config, project, folder, done);
            return;
        }
        String kind = AdeConfigRuns.kindName(config.type());
        io().execute(() -> {
            String failed;
            AdeConfigRuns.Run run = null;
            try {
                run = configRuns.start(config, project, folder);
                failed = null;
            } catch (IOException | RuntimeException e) {
                failed = tr("ade.configs.startFailed", config.name(), String.valueOf(e.getMessage()));
            }
            String why = failed;
            AdeConfigRuns.Run started = run;
            javafx.application.Platform.runLater(() -> {
                if (started != null) {
                    lastStarted.put(new StartedAs(started.folder(), started.name()), started);
                    runNotes.started(new AdeRunNotes.Entry(
                            config.name(),
                            kind,
                            started.folder(),
                            tr(
                                    "ade.runNotes.whereAde",
                                    started.folder().toString(),
                                    started.log().toString()),
                            AdeRunNotes.ofProcess(started.process())));
                }
                done.accept(why);
            });
        });
    }

    /**
     * Starts {@code config}, a kind that needs an IDE window ({@link AdeConfigRuns#ideOnly}), in the Run console of the
     * IDE window on {@code folder} as its own Run does, without bringing that window to the front; with none open on
     * it, one opens there first. Refused while that console already runs something. FX thread.
     */
    private void startInIde(
            com.editora.config.RunConfiguration config,
            Path project,
            Path folder,
            java.util.function.Consumer<@Nullable String> done) {
        Path where = folder.toAbsolutePath().normalize();
        com.editora.config.RunConfiguration cfg =
                AdeConfigRuns.rebased(config, project.toAbsolutePath().normalize(), where);
        java.util.function.Consumer<MainController> run = c -> {
            if (c.runCoordinator.isRunning()) {
                done.accept(tr("ade.configs.ideBusy", config.name()));
                return;
            }
            c.runCoordinator.runConfig(cfg);
            Supplier<AdeRunNotes.State> state = AdeRunNotes.ofIdeRun(
                    c.runCoordinator::runningProcess,
                    c.runCoordinator::runsInTerminal,
                    c.runCoordinator::isRunning,
                    () -> !windows.liveControllers().contains(c),
                    System::nanoTime,
                    IDE_START_GRACE_NANOS);
            ideStarts.put(c, new IdeStart(config, project, folder, state));
            runNotes.started(new AdeRunNotes.Entry(
                    config.name(),
                    AdeConfigRuns.kindName(config.type()),
                    where,
                    tr(cfg.runInTerminal() ? "ade.runNotes.whereTerminal" : "ade.runNotes.whereIde", where.toString()),
                    state));
            done.accept(null);
        };
        MainController open = windows.ideControllerOn(where);
        if (open != null) {
            run.accept(open);
        } else {
            windows.inIdeOn(where, run);
        }
    }

    /**
     * The bridge of the IDE window that owns {@code folder}'s debugging (docs/ade-debugger.md §2d): the window on the
     * folder, unless an ADE session lives there (the window starts none of its own then). Null when the folder's own
     * debugger starts it. FX thread.
     */
    private com.editora.mcp.@Nullable McpBridge debugWindow(Path folder) {
        com.editora.mcp.McpBridge window = windows.windowBridgeOn(folder);
        return window == null || adeDebugs(folder) ? null : window;
    }

    /** Whether a debug session of the ADE lives on {@code folder}. Builds nothing. FX thread. */
    private boolean adeDebugs(Path folder) {
        com.editora.project.ProjectServices live = windows.projectServices().live(folder);
        com.editora.project.FolderDebugger d = live == null ? null : live.debuggerIfBuilt();
        return d != null && d.focused() != null;
    }

    @Override
    public void debugTest(Path folder, Path file, int line, java.util.function.Consumer<@Nullable String> done) {
        Path where = folder.toAbsolutePath().normalize();
        com.editora.mcp.McpBridge window = debugWindow(where);
        if (window != null) {
            inWindow(() -> window.startDebugTest(file, line, false), done); // its test.debugAtCaret, its Debug window
            return;
        }
        startHere(where, set -> WindowlessDebugLaunches.test(set, shared.getSettings(), file, line, false), done);
    }

    @Override
    public void debugTests(Path folder, java.util.function.Consumer<@Nullable String> done) {
        Path where = folder.toAbsolutePath().normalize();
        if (debugWindow(where) != null) {
            showInIde(where, TEST_RESULTS); // the window's Tests window debugs a suite with its own Debug
            done.accept(tr("ade.debugStart.testsInIde"));
            return;
        }
        startHere(where, set -> WindowlessDebugLaunches.suite(set, shared.getSettings()), done);
    }

    @Override
    public void debugConfiguration(
            com.editora.config.RunConfiguration config,
            Path project,
            Path folder,
            java.util.function.Consumer<@Nullable String> done) {
        Path where = folder.toAbsolutePath().normalize();
        com.editora.config.RunConfiguration cfg =
                AdeConfigRuns.rebased(config, project.toAbsolutePath().normalize(), where);
        if (AdeConfigRuns.debugsBuildRun(config)) {
            // A Maven goal or Gradle task: no IDE window debugs one, so the folder's own debugger does, open window or
            // not.
            Path from = project.toAbsolutePath().normalize();
            startHere(
                    where,
                    set -> WindowlessDebugLaunches.buildRun(
                            set, shared.getSettings(), cfg, port -> configRuns.startDebug(cfg, from, where, port)),
                    done);
            return;
        }
        boolean windowOpen = windows.windowBridgeOn(where) != null;
        if (AdeConfigRuns.debugsHere(config) && (!windowOpen || adeDebugs(where))) {
            startHere(where, set -> WindowlessDebugLaunches.configuration(set, shared.getSettings(), cfg), done);
            return;
        }
        if (adeDebugs(where)) {
            done.accept(tr("ade.debugStart.adeDebugs", AdeConfigRuns.kindName(config.type())));
            return; // the window starts none while the ADE debugs the folder (§2d)
        }
        java.util.function.Consumer<MainController> debug = c -> {
            DebugCoordinator d = c.debugCoordinator;
            if (d == null) {
                done.accept(tr("ade.debugStart.cannot"));
                return;
            }
            d.debugConfig(cfg); // what it could not start it says in the window's status line
            done.accept(null);
        };
        MainController open = windows.ideControllerOn(where);
        if (open != null) {
            debug.accept(open);
        } else {
            windows.inIdeOn(where, debug);
        }
    }

    /** Runs {@code start}, a call on an IDE window's bridge, off the FX thread; {@code done} hears it on the FX thread. */
    private void inWindow(
            java.util.function.Supplier<@Nullable String> start, java.util.function.Consumer<@Nullable String> done) {
        io().execute(() -> {
            String why;
            try {
                why = start.get();
            } catch (RuntimeException e) {
                why = String.valueOf(e.getMessage());
            }
            String said = why;
            javafx.application.Platform.runLater(() -> done.accept(said));
        });
    }

    /**
     * Plans a launch with {@code plan} off the FX thread (it reads the disk and may build the folder's language
     * servers), then starts it on {@code folder}'s own debugger as the user's session. The folder's services are held
     * until it started; the session then holds them itself.
     */
    private void startHere(
            Path folder,
            java.util.function.Function<com.editora.project.ProjectServices, com.editora.project.DebugLaunch> plan,
            java.util.function.Consumer<@Nullable String> done) {
        ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(folder, "ade-debug-start:" + folder);
        com.editora.project.ProjectServices set = lease.services();
        try {
            io().execute(() -> {
                com.editora.project.DebugLaunch launch = null;
                String why = null;
                try {
                    launch = plan.apply(set);
                    try {
                        set.lsp(); // the sessions' manager is built on it: its first use belongs off the FX thread
                    } catch (IllegalStateException noServers) {
                        // the start says why it cannot debug
                    }
                } catch (IllegalStateException e) {
                    why = String.valueOf(e.getMessage());
                }
                com.editora.project.DebugLaunch planned = launch;
                String refused = why;
                javafx.application.Platform.runLater(() -> {
                    String said = refused;
                    try {
                        if (planned != null) {
                            set.debugger().start(planned, com.editora.project.FolderDebugger.USER);
                        }
                    } catch (IllegalStateException e) {
                        said = String.valueOf(e.getMessage());
                    } finally {
                        lease.close();
                    }
                    done.accept(said);
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException closing) {
            lease.close();
        }
    }

    /** The window's Run tool window, its run's live output, in front. */
    private void showRun(MainController c) {
        windows.focusWindowOf(c);
        if (c.runToolWindow != null) {
            c.toolWindows.open(c.runToolWindow, true);
        }
    }

    @Override
    public Set<Long> agentPids(Path folder) {
        Path key = folder.toAbsolutePath().normalize();
        Set<Long> out = new HashSet<>();
        for (ProcessRegistry.Tracked t : ProcessRegistry.tracked()) {
            Path root = t.label().root();
            if (t.label().kind() == ProcessKind.AGENT && root != null && !(t.process() instanceof RemoteProcess)) {
                Path r = root.toAbsolutePath().normalize();
                if (r.startsWith(key) || key.startsWith(r)) {
                    out.add(t.process().pid());
                }
            }
        }
        return out;
    }

    @Override
    public Set<Long> internalPids() {
        Set<Long> out = new HashSet<>(ProcessRegistry.editoraAndAncestors()); // what launched Editora is not an app
        for (ProcessRegistry.Tracked t : ProcessRegistry.tracked()) {
            ProcessKind kind = t.label().kind();
            boolean helper = kind == ProcessKind.LANGUAGE_SERVER
                    || kind == ProcessKind.DEBUG_ADAPTER
                    || kind == ProcessKind.WATCHER
                    || kind == ProcessKind.AGENT;
            if (helper && !(t.process() instanceof RemoteProcess)) {
                out.add(t.process().pid());
            }
        }
        return out;
    }

    @Override
    public boolean confirmStop(String title, String question) {
        return Confirm.ask(window.get(), title, question, tr("ade.running.stop"));
    }

    @Override
    public java.time.@Nullable Instant startOf(long pid) {
        return ProcessHandle.of(pid).flatMap(h -> h.info().startInstant()).orElse(null);
    }

    @Override
    public void stopProcess(long pid, java.time.@Nullable Instant started) {
        scans().execute(() -> ProcessHandle.of(pid).ifPresent(h -> {
            // Never another user's process, nor a new one given the id since the scan (master readiness review, R1).
            if (ListeningScan.ownedByMe(h)
                    && ProcessRegistry.sameProcess(h.info().startInstant(), started)) {
                ProcessRegistry.stopHandleTree(h, STOP_GRACE_MS);
            }
        }));
    }

    private final java.util.concurrent.Executor scans = BlockingTasks.named("ade-running-scan");

    @Override
    public java.util.concurrent.Executor scans() {
        return scans;
    }

    /** The HTML preview's live-reload server, made on the first page served ({@link #serveHtml}). */
    private com.editora.web.@Nullable LivePreviewServer html; // guarded by this

    @Override
    public @Nullable String serveHtml(Path folder, Path file) {
        com.editora.web.LivePreviewServer server;
        synchronized (this) {
            server = html;
            if (server == null) {
                server = new com.editora.web.LivePreviewServer();
                server.setGoneMessage(tr("htmlPreview.serverGone"));
                html = server;
            }
            server.start();
        }
        try {
            return server.serve(folder, file);
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public void htmlChanged(Path file) {
        com.editora.web.LivePreviewServer server;
        synchronized (this) {
            server = html;
        }
        if (server != null) {
            server.changed(file);
        }
    }

    /** The window closed: the reader thread and the HTML preview's server end. */
    synchronized void dispose() {
        configRuns.stopAll(); // as the window's terminals end with it
        ExecutorService pool = io;
        io = null;
        if (pool != null) {
            pool.shutdownNow();
        }
        com.editora.web.LivePreviewServer server = html;
        html = null;
        if (server != null) {
            server.stop();
        }
    }
}
