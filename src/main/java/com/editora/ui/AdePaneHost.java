package com.editora.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

import com.editora.process.ListeningScan;
import com.editora.project.ProjectServicesRegistry;
import com.editora.terminal.TerminalPalette;
import com.editora.terminal.TerminalPalettes;
import org.jspecify.annotations.Nullable;

/**
 * What the ADE's folder panes (Terminal, Files, Run / Test, Problems) need from the app (docs/ade-side-panes.md): the
 * folder's services, the IDE window on the folder, and shells. {@link AdePaneServices} is the app's; tests hand in
 * their own. FX thread unless a method says otherwise.
 */
interface AdePaneHost {

    /** The IDE tool window ids {@link #showInIde} shows. */
    String TERMINAL = "terminal";

    String TEST_RESULTS = "testResults";
    String PROBLEMS = "problems";
    String PROJECT = "project";
    /** The IDE's Git Log tool window: the Git pane's Open in IDE. */
    String GIT_LOG = "gitLog";

    /**
     * A lease on {@code folder}'s services ({@code ProjectServicesRegistry}), which the pane closes when it stops
     * showing the folder; null when there are none (a host without them).
     */
    ProjectServicesRegistry.@Nullable Lease lease(Path folder);

    /**
     * {@code folder}'s services when something holds them already (an agent's tools, a pane on screen), without
     * taking a lease or starting any: what the rail's badges read (P7). Null when none are live, the default.
     */
    default com.editora.project.@Nullable ProjectServices liveServices(Path folder) {
        return null;
    }

    /** Opens {@code file} at {@code line} (1-based; 0 for none) in the IDE window on {@code folder}. */
    void openInIde(Path folder, Path file, int line);

    /** Shows tool window {@code toolWindow} ({@link #TERMINAL}, …) in the IDE window on {@code folder}. */
    void showInIde(Path folder, String toolWindow);

    /** Whether an IDE window is open on {@code folder}: the agent's tools then go to it, not to the folder's services. */
    boolean ideWindowOn(Path folder);

    /** The IDE tool window id {@link #showInIde} shows the Debug window with. */
    String DEBUG = "debug";

    /**
     * The debug session of the IDE window on {@code folder}, which the Debug pane mirrors when that window owns the
     * folder's debugging (docs/ade-debugger.md §2d); null with no window, the default.
     */
    default com.editora.mcp.McpBridge.@Nullable DebugState windowDebugState(Path folder) {
        return null;
    }

    /**
     * Runs {@code action} (continue, over, into, out, stop) on the IDE window's session on {@code folder}, as its
     * Debug window's buttons do; false when it was refused or there is no window, the default.
     */
    default boolean windowDebugControl(Path folder, String action) {
        return false;
    }

    /**
     * Whether debugging is on in Settings (Debugging): the Files viewer's breakpoint column shows only then, as an IDE
     * window's gutter does. False by default.
     */
    default boolean debugSupport() {
        return false;
    }

    /** Opens a link clicked in a terminal. */
    void openUrl(String url);

    /** Opens the shells of a pane's terminals. */
    TerminalPanel.Shells shells();

    /** What a pane's terminals read from Settings. */
    TerminalPanel.Config terminalConfig();

    /** The colours a pane's terminals use. */
    TerminalPalette terminalPalette();

    /** Asks before a terminal running {@code programs} is closed; true closes it. */
    boolean confirmClose(String title, List<String> programs);

    /** The folders the window's live chats work in (normalized absolute paths). */
    Set<Path> liveFolders();

    /** Where a pane reads the disk (a folder's entries, a file to view): never the FX thread in the app. */
    Executor io();

    // --- the Run pane's Running section (docs/ade-side-panes.md)
    // -------------------------------------------------------

    /** The IDE tool window {@link #showInIde} shows a run's output in. */
    String RUN = "run";

    /**
     * Serves {@code file} of {@code folder} on this computer with the HTML preview's live-reload server and returns its
     * address, for the Preview pane (docs/ade-browser.md, "Links to the rest of Editora"); null where it cannot (the
     * folder is one the server refuses, or a host with none). Blocking: never on the FX thread.
     */
    default @Nullable String serveHtml(Path folder, Path file) {
        return null;
    }

    /** {@code file} changed on disk: a page of it, or of its site, served by {@link #serveHtml} reloads. */
    default void htmlChanged(Path file) {}

    /** What finds the processes listening on a port in a folder: none by default (tests of other panes). */
    default ListeningScan listening() {
        return ListeningScan.NONE;
    }

    /** The programs the IDE windows' Run consoles run in {@code folder}, or in a window on it. FX thread. */
    default List<AdeRunningApps.IdeRun> ideRuns(Path folder) {
        return List.of();
    }

    /** The process ids of the agents that work in {@code folder}: what they start is the agent's. Any thread. */
    default Set<Long> agentPids(Path folder) {
        return Set.of();
    }

    /** The process ids of Editora's own helpers (language servers, debug adapters, agents), never listed. Any thread. */
    default Set<Long> internalPids() {
        return Set.of();
    }

    /** The ancestors of {@code pid}, nearest first, with their command lines. Any thread; blocking. */
    default List<AdeRunningApps.Parent> parents(long pid) {
        return AdeRunningApps.parentsOf(pid);
    }

    /** The command line of {@code pid}, the program first. Any thread; blocking. */
    default List<String> argv(long pid) {
        return AdeRunningApps.argvOf(pid);
    }

    /** Asks before a process Editora did not start is stopped; true stops it. No by default. FX thread. */
    default boolean confirmStop(String title, String question) {
        return false;
    }

    /** When process {@code pid} started, or null when it is gone or the system does not say. Blocking. */
    default java.time.@Nullable Instant startOf(long pid) {
        return null;
    }

    /**
     * Ends process {@code pid} and what it started: politely, then forcibly after a grace period. Refuses a process
     * that is not the user's, one that started at another time than {@code started} (its id was given to a new process
     * since the scan), and Editora itself, what launched it and what it started. Does nothing by default. FX thread;
     * does not block.
     */
    default void stopProcess(long pid, java.time.@Nullable Instant started) {}

    /**
     * The app's browser for the Preview pane (docs/ade-browser.md): one per app, its process started on first use;
     * null where there is none (tests of other panes). Calling it starts nothing.
     */
    default com.editora.browser.@Nullable ChatBrowsers browsers() {
        return null;
    }

    /**
     * The run configurations the IDE saved for the project at {@code project} (its windows' store, read from disk); empty
     * when the folder is no IDE project: run configurations belong to projects (G13). Blocking: never on the FX thread.
     */
    default List<com.editora.config.RunConfiguration> runConfigurations(Path project) {
        return List.of();
    }

    /**
     * The app run {@code folder}'s build file names ({@link AdeConfigRuns#detect}): what the Run pane offers when the
     * project saved no run configuration. Null when it names none. Blocking: called off the FX thread. None by default.
     */
    default AdeConfigRuns.@Nullable Found projectRun(Path folder) {
        return null;
    }

    /**
     * Starts {@code config} of the project at {@code project} in {@code folder}: with no IDE window ({@link
     * AdeConfigRuns}), or, for a kind that needs one ({@link AdeConfigRuns#ideOnly}), in the Run console of the IDE
     * window on the folder (one opens there when none is). {@code done} hears null once it started, else why not, on
     * the FX thread; the chats in the folder tell their agents with their next prompt ({@link AdeRunNotes}). Refuses by
     * default.
     */
    default void startConfiguration(
            com.editora.config.RunConfiguration config,
            Path project,
            Path folder,
            java.util.function.Consumer<@Nullable String> done) {
        done.accept(com.editora.i18n.Messages.tr("ade.configs.cannotStart"));
    }

    /**
     * Debugs the test at {@code line} (1-based) of {@code file} in {@code folder} (docs/ade-debugger.md §2f): in the
     * IDE window that owns the folder's debugging (§2d), else on the folder's own debugger, as the user's session.
     * {@code done} hears null once it is starting, else why not, on the FX thread. Refuses by default.
     */
    default void debugTest(Path folder, Path file, int line, java.util.function.Consumer<@Nullable String> done) {
        done.accept(com.editora.i18n.Messages.tr("ade.debugStart.cannot"));
    }

    /** Debug Tests (§2f): every test of {@code folder}, as Run Tests runs them, under the debugger; as {@link #debugTest}. */
    default void debugTests(Path folder, java.util.function.Consumer<@Nullable String> done) {
        done.accept(com.editora.i18n.Messages.tr("ade.debugStart.cannot"));
    }

    /**
     * Debugs {@code config} of the project at {@code project} in {@code folder} (§2f): a kind the folder's debugger
     * launches ({@link AdeConfigRuns#debugsHere}) there, the rest in the IDE window on the folder (one opens when none
     * is), as the window's own Debug does; as {@link #debugTest}.
     */
    default void debugConfiguration(
            com.editora.config.RunConfiguration config,
            Path project,
            Path folder,
            java.util.function.Consumer<@Nullable String> done) {
        done.accept(com.editora.i18n.Messages.tr("ade.debugStart.cannot"));
    }

    /** Where the Running section scans: never the FX thread in the app. {@link #io} by default. */
    default Executor scans() {
        return io();
    }

    /** A host with no services, no IDE and no shells: the panes show their empty states (tests of other panes). */
    AdePaneHost NONE = new AdePaneHost() {
        @Override
        public ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
            return null;
        }

        @Override
        public void openInIde(Path folder, Path file, int line) {}

        @Override
        public void showInIde(Path folder, String toolWindow) {}

        @Override
        public boolean ideWindowOn(Path folder) {
            return false;
        }

        @Override
        public void openUrl(String url) {}

        @Override
        public TerminalPanel.Shells shells() {
            return (dir, shell) -> (columns, rows) -> {
                throw new IOException("no shells here");
            };
        }

        @Override
        public TerminalPanel.Config terminalConfig() {
            return TerminalPanel.Config.defaults();
        }

        @Override
        public TerminalPalette terminalPalette() {
            return TerminalPalettes.EDITORA_DARK;
        }

        @Override
        public boolean confirmClose(String title, List<String> programs) {
            return true;
        }

        @Override
        public Set<Path> liveFolders() {
            return Set.of();
        }

        @Override
        public Executor io() {
            return Runnable::run;
        }
    };
}
