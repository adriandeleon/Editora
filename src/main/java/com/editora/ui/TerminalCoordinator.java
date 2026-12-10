package com.editora.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.base.Os;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import com.editora.editor.MenuChords;
import com.editora.process.ExecTarget;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.process.ProcessRunner;
import com.editora.process.TerminalChannel;
import com.editora.process.TerminalSpec;
import com.editora.terminal.ChannelConnector;
import com.editora.terminal.LinkActions;
import com.editora.terminal.LocalPtyConnector;
import com.editora.terminal.LocalShell;
import com.editora.terminal.ProgramRun;
import com.editora.terminal.RunningProgram;
import com.editora.terminal.ShellIntegration;
import com.editora.terminal.TerminalConnector;
import com.editora.terminal.TerminalCursor;
import com.editora.terminal.TerminalPalette;
import com.editora.terminal.TerminalPalettes;
import com.editora.terminal.TerminalThemes;
import com.editora.terminal.TerminalView;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The integrated terminal in a window: the Terminal tool window's panel, the {@code tool.terminal},
 * {@code terminal.new}, {@code terminal.close}, {@code terminal.find}, {@code terminal.next} and
 * {@code terminal.previous} commands, and the settings and theme it follows.
 * {@code MainController} keeps the {@code ToolWindow} (built with {@link #panel()}) and calls the apply hooks.
 *
 * <p>A shell runs where the project is: on its SSH host for a remote project (a PTY channel of the window's own
 * connection, through {@code ExecTarget.startTerminal}), else on this machine — in the project's folder, beside
 * the active file, or in the home folder. A folder a dev container mounts or a WSL distribution shares gets its
 * shell there, through the same {@code ExecTarget.startTerminal} (ADR 0014).
 */
final class TerminalCoordinator {

    /** Window hooks beyond {@link CoordinatorHost}. */
    interface Ops {
        /** What this window adds to its terminals' environment (Claude Code's IDE port, while that runs). */
        default Map<String, String> terminalEnvironment() {
            return Map.of();
        }

        /** Where a new shell starts: the project's folder (on its host for a remote project), or null for home. */
        @Nullable
        Path workingDirectory();

        boolean isToolWindowOpen();

        /** Opens (or focuses) the Terminal tool window. */
        void showToolWindow();

        /** Closes the Terminal tool window. */
        void hideToolWindow();

        /** Gives the keyboard to the editor, leaving the tool windows as they are. */
        default void focusEditor() {}

        /** Editora's config folder, where the shell-integration scripts for this machine go. */
        Path configDir();

        /**
         * Opens a link clicked in a terminal: a file at its 1-based {@code line}/{@code column} (0 = none), or a
         * folder, revealed in the Project tree.
         */
        void openLink(Path file, int line, int column);

        /** Shows a terminal moved out of the tool window as an editor tab, selected and focused. */
        void openEditorTab(TerminalEditorTab terminal);

        /** Removes an editor tab that shows a terminal. */
        void closeEditorTab(Tab tab);

        /** The selected editor tab when it shows a terminal, else null. */
        @Nullable
        TerminalEditorTab selectedEditorTerminal();
    }

    /** The terminals shown in the editor, by their panel tab. */
    private final Map<Tab, TerminalEditorTab> inEditor = new LinkedHashMap<>();

    private final CoordinatorHost host;
    private final Ops ops;
    private @Nullable TerminalPanel panel;

    TerminalCoordinator(CoordinatorHost host, Ops ops) {
        this.host = host;
        this.ops = ops;
    }

    /** The tool window's content, built on first use. */
    TerminalPanel panel() {
        if (panel == null) {
            TerminalPanel p = new TerminalPanel(this::shellFor, this::confirmClose, ops::workingDirectory);
            panel = p;
            p.setTargetLabel(TerminalCoordinator::targetLabel);
            p.setShellPaths(TerminalCoordinator::shellPathsFor);
            p.setRemotePrograms(TerminalCoordinator::remotePrograms);
            p.setMenuExtras(() -> {
                MenuItem here = new MenuItem(tr("terminal.newHere"));
                here.setOnAction(e -> p.newTerminalHere());
                MenuChords.tag(here, "terminal.newHere");
                MenuItem find = new MenuItem(tr("terminal.menu.find"));
                find.setOnAction(e -> p.find());
                find.setAccelerator(TerminalView.chord(Os.isMac() ? "Meta+F" : "Ctrl+Shift+F"));
                // That is the terminal's own fixed key. A chord the user gives the Find command replaces it.
                MenuChords.tag(find, "terminal.find");
                Runnable ai = aiCommandAction;
                if (ai == null) {
                    return List.of(here, find);
                }
                MenuItem command = new MenuItem(tr("command.ai.shellCommandFromDescription"), Icons.aiGenerate());
                command.setOnAction(e -> ai.run());
                MenuChords.tag(command, "ai.shellCommandFromDescription");
                return List.of(here, find, command);
            });
            p.setAiCommandAction(aiCommandAction);
            p.setEditorHost(new TerminalPanel.EditorHost() {
                @Override
                public void open(Tab tab) {
                    TerminalEditorTab shown = new TerminalEditorTab(tab, () -> p.focus(tab));
                    inEditor.put(tab, shown);
                    ops.openEditorTab(shown);
                }

                @Override
                public void close(Tab tab) {
                    TerminalEditorTab shown = inEditor.remove(tab);
                    if (shown != null && shown.editorTab() != null) {
                        ops.closeEditorTab(shown.editorTab());
                    }
                }

                @Override
                public boolean isShowing(Tab tab) {
                    TerminalEditorTab shown = inEditor.get(tab);
                    Tab editorTab = shown == null ? null : shown.editorTab();
                    if (editorTab == null || !editorTab.isSelected() || editorTab.getTabPane() == null) {
                        return false;
                    }
                    var scene = editorTab.getTabPane().getScene();
                    return scene != null
                            && scene.getWindow() != null
                            && scene.getWindow().isShowing();
                }
            });
            p.setOnError(host::setError);
            p.setPasteGuard(this::confirmMultilinePaste);
            p.setRenamer((current, onName) ->
                    host.promptText(tr("terminal.tab.rename.title"), tr("terminal.tab.rename.label"), current, onName));
            // The last shell gone, the window goes too (as in IntelliJ and VS Code), and the editor has the keys.
            p.setOnLastClosed(() -> {
                if (ops.isToolWindowOpen()) {
                    ops.hideToolWindow();
                }
            });
            p.setLinkActions(new LinkActions() {
                @Override
                public void openUrl(String url) {
                    host.openExternalUrl(url);
                }

                @Override
                public void openFile(Path file, int line, int column) {
                    ops.openLink(file, line, column);
                }
            });
            p.apply(config(host.settings()));
            // Each time the panel reaches a scene the theme can be read, and with no shell one is started: opening
            // the window from its stripe should give a prompt, not a "New Terminal" button.
            p.sceneProperty().addListener((o, was, scene) -> {
                if (scene != null) {
                    applyTheme();
                    if (!p.hasTerminals()) {
                        // Without the keyboard: this is also how a terminal left open comes back at startup, and
                        // the editor keeps it then. Every path that shows the window on purpose focuses it itself.
                        // A pulse later, so a window being restored has its files back and the shell starts where
                        // the active one is rather than in the home folder.
                        Platform.runLater(() -> {
                            if (!p.hasTerminals()) {
                                p.newTerminalQuietly();
                            }
                        });
                    }
                }
            });
        }
        return panel;
    }

    /** Whether a terminal is open: the commands that act on one are grayed in the palette without. */
    boolean hasTerminals() {
        return panel != null && panel.hasAnyTerminals();
    }

    void registerCommands(CommandRegistry registry) {
        registry.register(Command.of("tool.terminal", this::toggle));
        registry.register(Command.of("terminal.new", this::newTerminal));
        registry.register(Command.of("terminal.close", this::closeTerminal));
        registry.register(Command.of("terminal.find", this::find));
        registry.register(Command.of("terminal.next", () -> {
            if (panel != null) panel.selectNext(true);
        }));
        registry.register(Command.of("terminal.previous", () -> {
            if (panel != null) panel.selectNext(false);
        }));
        // Back to the editor with the terminal left open (IntelliJ's Escape, VS Code's Ctrl+1): Escape itself is the
        // shell's, so it is Shift+Escape, which a terminal program cannot tell from Escape anyway.
        registry.register(Command.of("terminal.focusEditor", ops::focusEditor));
        registry.register(Command.of("terminal.rename", () -> {
            if (panel != null) panel.renameActive();
        }));
        registry.register(Command.of("terminal.moveTabLeft", () -> {
            if (panel != null) panel.moveActive(-1);
        }));
        registry.register(Command.of("terminal.moveTabRight", () -> {
            if (panel != null) panel.moveActive(1);
        }));
        registry.register(Command.of("terminal.moveToEditor", this::moveToEditor));
        registry.register(Command.of("terminal.moveToToolWindow", this::moveToToolWindow));
    }

    /**
     * {@code tool.terminal}: shows the terminal with a shell ready and focused; hides it when it already has the
     * keyboard. An open terminal the keyboard is elsewhere gets the keyboard, as IntelliJ's Alt+F12 does: a
     * keyboard user who can see it has no other way in.
     */
    void toggle() {
        if (ops.isToolWindowOpen() && panel != null && panel.hasFocusWithin()) {
            ops.hideToolWindow();
            return;
        }
        ops.showToolWindow();
        TerminalPanel p = panel();
        if (!p.hasTerminals()) {
            p.newTerminal();
        } else {
            p.focusActive();
        }
    }

    /** {@code terminal.new}: another shell, in a new tab. */
    void newTerminal() {
        boolean fresh = panel == null || !panel.hasTerminals();
        ops.showToolWindow();
        TerminalPanel p = panel();
        // Showing the window may already have started the first shell; a second one would be a surprise.
        if (!fresh || !p.hasTerminals()) {
            p.newTerminal();
        }
    }

    /**
     * "Open in Terminal": a new tab with a shell in {@code dir}. The first shell the tool window would start on
     * its own is skipped, so the window does not open with a second tab in the project folder.
     */
    void openAt(@Nullable Path dir) {
        ops.showToolWindow();
        panel().newTerminal(dir);
    }

    /** AI: Shell Command from Description while AI actions are available, else null (no button, no menu row). */
    private @Nullable Runnable aiCommandAction;

    /** Offers {@code action} (AI: Shell Command from Description) in the panel and its menu, or takes it away. */
    void setAiCommandAction(@Nullable Runnable action) {
        aiCommandAction = action;
        if (panel != null) {
            panel.setAiCommandAction(action);
        }
    }

    /**
     * Types {@code command} at the current terminal's prompt without running it (AI: Shell Command from
     * Description). With no terminal ready, it opens one and returns false: the caller puts the command on the
     * clipboard instead, since a new shell takes a moment to start.
     */
    boolean typeCommand(String command) {
        TerminalPanel shown = panel;
        if (shown != null && shown.hasAnyTerminals()) {
            Tab current = shown.currentTab();
            if (current != null && !shown.isInEditor(current)) {
                ops.showToolWindow();
            }
            if (shown.typeIntoCurrent(command)) {
                return true;
            }
        }
        ops.showToolWindow();
        TerminalPanel p = panel();
        if (!p.hasTerminals()) {
            p.newTerminal();
        }
        return false;
    }

    /** {@code terminal.find}: the find bar over the selected terminal (opening the window, and a shell, if needed). */
    void find() {
        TerminalPanel shown = panel;
        Tab current = shown == null ? null : shown.currentTab();
        if (shown != null && current != null && shown.isInEditor(current)) {
            shown.find(current); // a terminal in the editor has the keyboard: its own find bar
            return;
        }
        ops.showToolWindow();
        TerminalPanel p = panel();
        if (!p.hasTerminals()) {
            p.newTerminal();
        }
        p.find();
    }

    /**
     * {@code terminal.moveToEditor}: the terminal tab selected in the tool window becomes an editor tab, its shell
     * running on (IntelliJ's Move to Editor). With no terminal in the tool window, a new one opens in the editor.
     */
    void moveToEditor() {
        TerminalPanel p = panel();
        Tab tab = p.activeTab();
        if (tab == null) {
            p.newTerminal();
            tab = p.activeTab();
            if (tab == null) {
                return; // it could not start; the panel said why
            }
        }
        p.moveToEditor(tab);
    }

    /**
     * {@code terminal.moveToToolWindow}: the terminal in the editor (the one with the keyboard, else the selected
     * editor tab) goes back to the Terminal tool window, which opens with it selected.
     */
    void moveToToolWindow() {
        if (panel == null) {
            return;
        }
        Tab tab = panel.currentTab();
        if (tab == null || !panel.isInEditor(tab)) {
            TerminalEditorTab selected = ops.selectedEditorTerminal();
            tab = selected == null ? null : selected.terminal();
        }
        if (tab == null) {
            host.setStatus(tr("terminal.noEditorTerminal"));
            return;
        }
        moveToToolWindow(tab);
    }

    /** Moves {@code terminal}, shown in the editor, back to the tool window. */
    void moveToToolWindow(TerminalEditorTab terminal) {
        moveToToolWindow(terminal.terminal());
    }

    // A terminal in the editor was moved there by the panel, so the panel exists: panel() builds nothing below.

    private void moveToToolWindow(Tab tab) {
        TerminalPanel p = panel();
        if (!p.isInEditor(tab)) {
            return;
        }
        p.moveToPanel(tab); // first: a tool window shown with no terminal would start one of its own
        ops.showToolWindow();
        p.focusActive();
    }

    /** Asks for a new name for a terminal shown in the editor. */
    void rename(TerminalEditorTab terminal) {
        panel().askRename(terminal.terminal());
    }

    /** Closes a terminal shown in the editor, asking first when its shell is running something. */
    void requestClose(TerminalEditorTab terminal) {
        panel().requestClose(terminal.terminal());
    }

    /** An editor tab showing a terminal went (Close All, the window closing): its shell ends with it. */
    void editorTabClosed(TerminalEditorTab terminal) {
        inEditor.remove(terminal.terminal());
        panel().editorTabClosed(terminal.terminal());
    }

    /** {@code terminal.close}: closes the selected terminal, asking if its shell is running a program. */
    void closeTerminal() {
        if (panel != null) {
            panel.closeActive();
        }
    }

    /** Settings changed: font, cursor and bell now; scrollback and shell from the next tab. */
    void applySettings() {
        if (panel != null) {
            panel.apply(config(host.settings()));
        }
    }

    /**
     * The editor theme, the app theme or the terminal theme changed: a terminal colour scheme of its own when one is
     * chosen, else the editor theme's colours read again.
     */
    void applyTheme() {
        if (panel == null) {
            return;
        }
        TerminalPalette own = TerminalThemes.palette(host.settings().getTerminalTheme());
        if (own != null) {
            panel.usePalette(own);
        } else {
            panel.refreshPalette(host.appThemeDark() ? TerminalPalettes.EDITORA_DARK : TerminalPalettes.EDITORA_LIGHT);
        }
    }

    /** How long a window close waits for terminals on other machines to say whether they are busy. */
    private static final Duration BUSY_REMOTE_WAIT = Duration.ofSeconds(2);

    /** This window's terminals that are running something (see {@link TerminalPanel#busyTabs}); empty when off. */
    List<String> busyTerminals() {
        if (panel == null || !host.settings().isTerminalConfirmClose()) {
            return List.of();
        }
        return panel.busyTabs(BUSY_REMOTE_WAIT);
    }

    /**
     * Asks before the window closes when its terminals are running programs — vim with unsaved text, a build, an
     * ssh session — which the close ends. True closes. Closing one such tab already asked; closing the window did
     * not.
     */
    boolean confirmCloseWithBusyTerminals() {
        List<String> busy = busyTerminals();
        return busy.isEmpty() || confirmEndingTerminals(host.window(), busy, tr("terminal.closeWindow.confirm"));
    }

    /** One question listing every busy terminal; {@code action} names the button that ends them. */
    static boolean confirmEndingTerminals(Window owner, List<String> busy, String action) {
        return Confirm.ask(owner, endTerminalsQuestion(busy, action));
    }

    /**
     * The words of the one question that lists every busy terminal ({@code busy}, "title (program)") before they
     * are ended; {@code action} is its button's label.
     */
    static Confirm.Question endTerminalsQuestion(List<String> busy, String action) {
        return new Confirm.Question(
                tr("terminal.close.title"),
                tr("terminal.closeWindow.header"),
                "• " + String.join("\n• ", busy),
                action);
    }

    /**
     * The words of the question before the terminal titled {@code title} is closed while {@code programs} run in
     * it: the first few are named.
     */
    static Confirm.Question closeQuestion(String title, List<String> programs) {
        String running = programs.size() <= RunningProgram.MAX_NAMED
                ? String.join(", ", programs)
                : String.join(", ", programs.subList(0, RunningProgram.MAX_NAMED)) + ", …";
        return new Confirm.Question(
                tr("terminal.close.title"),
                null,
                tr("terminal.close.running", title, running),
                tr("terminal.close.confirm"));
    }

    /** Ends every shell (window closing). */
    void shutdown() {
        if (panel != null) {
            panel.shutdown();
        }
    }

    /** The settings snapshot a panel works from. */
    static TerminalPanel.Config config(Settings s) {
        TerminalCursor cursor = switch (s.getTerminalCursor()) {
            case "underline" -> TerminalCursor.UNDERLINE;
            case "bar" -> TerminalCursor.BAR;
            default -> TerminalCursor.BLOCK;
        };
        // The text zoom applies to terminals as to editors: zooming in for a demo used to leave them behind, and
        // Ctrl+wheel over a terminal zoomed only the editors.
        double size = (s.getTerminalFontSize() > 0 ? s.getTerminalFontSize() : s.getFontSize()) * s.getFontZoom();
        return new TerminalPanel.Config(
                s.getFontFamily(),
                size,
                s.getTerminalScrollback(),
                cursor,
                s.isTerminalBell(),
                s.getTerminalShell(),
                s.getTerminalIdeCommands(),
                s.isTerminalConfirmClose(),
                s.isTerminalTypeAhead(),
                s.isTerminalMacOptionIsMeta(),
                s.isTerminalConfirmMultilinePaste(),
                s.isTerminalCopyOnSelect(),
                s.isTerminalClipboardWrites(),
                s.isTerminalNotifications());
    }

    /**
     * A shell for a tab in {@code directory}: on the host of a remote folder (its target's login shell; the local
     * shell setting names a program on this machine, so it is never sent there), else on this machine.
     */
    private TerminalConnector.Factory shellFor(@Nullable Path directory, String shell) {
        if (directory != null && !Vfs.isLocal(directory)) {
            return remoteShell(directory, this::integrationOn);
        }
        // A folder of this machine can still run elsewhere: a dev container's mount, a WSL distribution's share.
        if (directory != null && !ExecTargets.forPath(directory).isLocal()) {
            return remoteShell(directory, this::integrationOn);
        }
        return localShell(directory, shell);
    }

    /** The login shell where a folder's commands run (its SSH host, container or WSL distribution). */
    static TerminalConnector.Factory remoteShell(Path directory) {
        return remoteShell(directory, target -> null);
    }

    /** As above, with the shell-integration folder {@code integration} finds on the target (null for none). */
    static TerminalConnector.Factory remoteShell(Path directory, Function<ExecTarget, @Nullable String> integration) {
        // Opened off the FX thread by the panel: a channel open on the host, and the first time the integration
        // scripts written there.
        return TerminalConnector.Factory.slow((columns, rows) -> {
            ExecTarget target = ExecTargets.forPath(directory);
            TerminalChannel channel =
                    target.startTerminal(new TerminalSpec(directory, columns, rows, integration.apply(target)));
            return new ChannelConnector(channel, target.id());
        });
    }

    /** Integration folders already installed, by target id: installing asks the target, so it is asked once. */
    private final Map<String, String> installed = new ConcurrentHashMap<>();

    private @Nullable Path localIntegration;

    /** The shell-integration folder on {@code target}, installed there on first use; null when off or not possible. */
    private @Nullable String integrationOn(ExecTarget target) {
        if (!host.settings().isTerminalShellIntegration()) {
            return null;
        }
        String known = installed.get(target.id());
        if (known != null) {
            return known.isEmpty() ? null : known;
        }
        String folder;
        try {
            var cache = target.cache();
            folder = cache == null ? "" : ShellIntegration.installOn(cache);
        } catch (IOException | RuntimeException e) {
            folder = ""; // a read-only home, a container without a writable one: plain login shells there
        }
        installed.put(target.id(), folder);
        return folder.isEmpty() ? null : folder;
    }

    /** The shell-integration folder on this machine, installed on first use; null when off or not possible. */
    private @Nullable Path localIntegration() {
        if (!host.settings().isTerminalShellIntegration()) {
            return null;
        }
        if (localIntegration == null) {
            try {
                localIntegration = ShellIntegration.installLocal(ops.configDir());
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }
        return localIntegration;
    }

    /**
     * How the paths a shell in {@code directory} prints map to paths here: null for a shell on this machine, else
     * its target's own mapping (the host's file over SFTP, the folder a container mounts, the WSL share).
     */
    static java.util.function.@Nullable Function<String, Path> shellPathsFor(@Nullable Path directory) {
        if (directory == null) {
            return null;
        }
        ExecTarget target = ExecTargets.forPath(directory);
        return target.isLocal() ? null : target::toPath;
    }

    /** How long the "still running?" question may take on another machine before the tab closes without asking. */
    private static final Duration REMOTE_PROGRAMS_TIMEOUT = Duration.ofSeconds(3);

    /**
     * What a shell elsewhere is running: its child processes' names, asked of its machine with one {@code ps} —
     * empty when that machine has no {@code ps} or does not answer in time.
     */
    static List<String> remotePrograms(Path directory, Long pid) {
        if (directory == null || pid == null || pid <= 0) {
            return List.of();
        }
        var result = ProcessRunner.run(directory, REMOTE_PROGRAMS_TIMEOUT, List.of("/bin/sh", "-c", PROGRAMS_SCRIPT));
        return result.ok() ? childrenOf(result.out(), pid) : List.of();
    }

    /**
     * Every process's parent and name, as {@code ps -A -o ppid=,comm=} prints them; read from {@code /proc} where
     * there is no {@code ps} (debian-slim and python-slim images ship none), with shell builtins only.
     */
    static final String PROGRAMS_SCRIPT = "ps -A -o ppid=,comm= 2>/dev/null || "
            + "for f in /proc/[0-9]*/stat; do { read -r l < \"$f\"; } 2>/dev/null || continue; "
            + "c=${l#*\\(}; c=${c%\\)*}; set -- ${l##*\\) }; echo \"$2 $c\"; done";

    /** {@code ps -A -o ppid=,comm=} output → the names of {@code pid}'s children, innermost-first order kept. Pure. */
    static List<String> childrenOf(String psOutput, long pid) {
        List<String> names = new ArrayList<>();
        for (String line : psOutput.split("\\R")) {
            String[] f = line.strip().split("\\s+", 2);
            if (f.length == 2 && f[0].equals(Long.toString(pid))) {
                String name = RunningProgram.displayName(f[1]);
                if (!name.isBlank() && !names.contains(name)) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    /** What a tab's chip says: "Local", the host of a remote folder, or the container or WSL distribution. */
    static String targetLabel(@Nullable Path directory) {
        String authority = directory == null ? null : Vfs.authorityOf(directory);
        if (authority != null) {
            return hostOf(authority);
        }
        ExecTarget target = directory == null ? null : ExecTargets.forPath(directory);
        return target == null || target.isLocal() ? tr("terminal.target.local") : labelOf(target.id());
    }

    /** {@code container:web} → {@code web}, {@code wsl:Ubuntu} → {@code Ubuntu}: the chip says the place. */
    static String labelOf(String targetId) {
        int colon = targetId.indexOf(':');
        return colon > 0 && colon < targetId.length() - 1 ? targetId.substring(colon + 1) : targetId;
    }

    /** {@code user@host:port} → {@code host}: the chip is narrow, and the port is almost always 22. */
    static String hostOf(String authority) {
        String host = authority.substring(authority.lastIndexOf('@') + 1);
        if (host.startsWith("[")) {
            int close = host.indexOf(']');
            return close > 0 ? host.substring(1, close) : host;
        }
        int colon = host.lastIndexOf(':');
        return colon > 0 && host.indexOf(':') == colon ? host.substring(0, colon) : host;
    }

    /**
     * A shell on this machine, tracked so it ends with Editora even when Editora does not end cleanly. Started off
     * the FX thread: the fork, and the first time loading pty4j's native library, held it for up to half a second.
     */
    private TerminalConnector.Factory localShell(@Nullable Path directory, String shell) {
        Map<String, String> windowEnv = ops.terminalEnvironment(); // taken here, on the FX thread
        return localShell(directory, shell, windowEnv, this::localIntegration, host::setStatus);
    }

    /**
     * A shell for {@code directory} with no window around it (an ADE side pane's terminal): on its host, container or
     * WSL distribution when its commands run there, else on this machine with {@code integration}'s scripts.
     * {@code status} hears, on the FX thread, why an overriding shell was not found.
     */
    static TerminalConnector.Factory shellIn(
            @Nullable Path directory,
            String shell,
            Supplier<@Nullable Path> integration,
            Consumer<@Nullable String> status) {
        if (directory != null
                && (!Vfs.isLocal(directory) || !ExecTargets.forPath(directory).isLocal())) {
            return remoteShell(directory);
        }
        return localShell(directory, shell, Map.of(), integration, status);
    }

    /** {@link #localShell(Path, String)} with its window's parts handed in. */
    private static TerminalConnector.Factory localShell(
            @Nullable Path directory,
            String shell,
            Map<String, String> windowEnv,
            Supplier<@Nullable Path> integration,
            Consumer<@Nullable String> status) {
        return TerminalConnector.Factory.background((columns, rows) -> {
            List<String> command = shell == null || shell.isBlank() ? List.of() : LocalShell.shellCommand(shell);
            String problem = LocalShell.overrideProblem(shell);
            if (problem != null) {
                Platform.runLater(() -> status.accept(tr("terminal.shellNotFound", problem)));
            }
            LocalPtyConnector connector = LocalShell.start(
                    command,
                    directory == null ? "" : directory.toString(),
                    columns,
                    rows,
                    integration.get(),
                    windowEnv);
            try {
                ProcessRegistry.track(
                        connector.trackableProcess(),
                        ProcessLabel.of(ProcessKind.TERMINAL, ProcessLabel.commandName(command), directory));
            } catch (RuntimeException e) {
                // The shell is already running: losing the crash-time reap is better than losing the shell.
                Logger.getLogger(TerminalCoordinator.class.getName())
                        .warning("terminal shell " + connector.pid() + " is not tracked: " + e);
            }
            return connector;
        });
    }

    /**
     * Runs {@code argv} in a new Terminal tab titled {@code title}, where {@code directory}'s commands run: on this
     * machine, or on its host, container or WSL distribution (then {@code argv} names that machine's paths, as Run
     * builds them). {@code env} goes over the user's (here) or the login (there) environment; a null value unsets.
     * Opens the tool window. {@code onExit} gets the exit code on the FX thread, -1 when there was none.
     */
    ProgramRun runProgram(
            String title, @Nullable Path directory, List<String> argv, Map<String, String> env, IntConsumer onExit)
            throws IOException {
        ops.showToolWindow();
        String program = argv.isEmpty() ? title : RunningProgram.displayName(argv.getFirst());
        return panel().runProgram(title, program, directory, programConnector(directory, argv, env), onExit);
    }

    /**
     * Opens {@code argv} on a pseudo-terminal where {@code directory}'s commands run, always off the FX thread
     * (PERF-01, Pauta 6.2.0): elsewhere an SSH channel waits on the host (and on a free long-lived slot), which froze
     * the editor; here the PATH lookup, the fork and the ledger write are no work for it either. A program that
     * cannot start ends its tab with the error, as one elsewhere does.
     */
    static TerminalConnector.Factory programConnector(
            @Nullable Path directory, List<String> argv, Map<String, String> env) {
        ExecTarget remote = directory == null ? null : ExecTargets.forPath(directory);
        if (directory != null && remote != null && !remote.isLocal()) {
            return TerminalConnector.Factory.slow((columns, rows) -> {
                TerminalChannel channel =
                        remote.startTerminal(TerminalSpec.program(directory, columns, rows, argv, env));
                return new ChannelConnector(channel, remote.id());
            });
        }
        return TerminalConnector.Factory.background((columns, rows) -> {
            LocalPtyConnector connector =
                    LocalShell.startProgram(argv, directory == null ? "" : directory.toString(), columns, rows, env);
            try {
                ProcessRegistry.track(
                        connector.trackableProcess(),
                        ProcessLabel.of(ProcessKind.TERMINAL, ProcessLabel.commandName(argv), directory));
            } catch (RuntimeException e) {
                Logger.getLogger(TerminalCoordinator.class.getName())
                        .warning("terminal program " + connector.pid() + " is not tracked: " + e);
            }
            return connector;
        });
    }

    /**
     * Asks before pasting several lines into a program without bracketed paste, where each line runs as it arrives.
     * "Don't ask again" turns the question off in Settings.
     */
    private boolean confirmMultilinePaste(String text) {
        long lines = text.strip().lines().count();
        ButtonType paste = new ButtonType(tr("terminal.paste.confirm"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = Dialogs.cancel();
        Alert confirm = Dialogs.styled(
                new Alert(Alert.AlertType.CONFIRMATION, tr("terminal.paste.lines", lines), paste, cancel));
        confirm.initOwner(host.window());
        confirm.setTitle(tr("terminal.paste.title"));
        confirm.setHeaderText(null);
        CheckBox dontAsk = new CheckBox(tr("terminal.paste.dontAsk"));
        confirm.getDialogPane().setExpandableContent(null);
        confirm.getDialogPane().setContent(new VBox(10, new Label(tr("terminal.paste.lines", lines)), dontAsk));
        Dialogs.defaultTo(confirm, cancel); // it destroys nothing, so Paste is not red; Enter still keeps the text out
        boolean ok = Dialogs.showAndWait(confirm).orElse(cancel) == paste;
        if (ok && dontAsk.isSelected()) {
            host.settings().setTerminalConfirmMultilinePaste(false);
            host.requestSave();
            host.syncSettingsWindow();
            applySettings();
        }
        return ok;
    }

    /** Asks before ending a shell that is running something; Cancel is the default, so Enter keeps it. */
    private boolean confirmClose(String title, List<String> programs) {
        return Confirm.ask(host.window(), closeQuestion(title, programs));
    }
}
