package com.editora.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import javafx.stage.Window;

import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.project.ProjectServicesRegistry;
import com.editora.terminal.ShellIntegration;
import com.editora.terminal.TerminalPalette;
import com.editora.terminal.TerminalPalettes;
import com.editora.terminal.TerminalThemes;
import org.jspecify.annotations.Nullable;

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

    AdePaneServices(
            WindowManager windows,
            SharedConfig shared,
            Supplier<Set<Path>> liveFolders,
            Supplier<@Nullable Window> window) {
        this.windows = windows;
        this.shared = shared;
        this.liveFolders = liveFolders;
        this.window = window;
    }

    @Override
    public ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
        return windows.projectServices().acquire(folder, "ade-pane:" + folder);
    }

    @Override
    public void openInIde(Path folder, Path file, int line) {
        windows.inIdeOn(folder, c -> c.openAndNavigate(file, Math.max(1, line)));
    }

    @Override
    public void showInIde(Path folder, String toolWindow) {
        windows.inIdeOn(folder, c -> {
            ToolWindow tw = switch (toolWindow) {
                case TERMINAL -> c.terminalToolWindow;
                case TEST_RESULTS -> c.testResultsToolWindow;
                case PROBLEMS -> c.problemsToolWindow;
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

    /** The window closed: the reader thread ends. */
    synchronized void dispose() {
        ExecutorService pool = io;
        io = null;
        if (pool != null) {
            pool.shutdownNow();
        }
    }
}
