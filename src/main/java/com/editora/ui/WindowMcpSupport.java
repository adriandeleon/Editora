package com.editora.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import com.editora.base.AppInfo;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.mcp.McpChats;
import com.editora.mcp.McpConnectCommand;
import com.editora.mcp.McpServer;
import com.editora.mcp.ide.ClaudeIdeServer;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A window's side of the app-wide MCP server (started by the first window with the feature on, handed to a
 * surviving window when its owner closes) and of the Claude Code IDE trial (this window's lock file and server),
 * with their commands: turn MCP on or off, copy its connect commands, send the selection to Claude Code. The
 * server and its owner stay static fields of {@link MainController}. It lived inside {@code MainController}; it is
 * a file of its own only because of that file's size (see {@link WindowCommandHost}).
 */
final class WindowMcpSupport {

    private final MainController mc;

    WindowMcpSupport(MainController mc) {
        this.mc = mc;
    }

    // --- MCP server (loopback HTTP, exposes editor state + commands to an LLM agent) --------------

    boolean mcpEnabled() {
        // Simple UI mode disables the MCP server too (without changing the saved setting).
        return mc.config.getSettings().isMcpSupport() && !mc.chrome.simpleModeActive();
    }

    /**
     * Reconciles the MCP server with its setting (mirrors {@link HttpClientCoordinator#applySupport}). Starts the
     * single app-wide loopback server when first enabled (this window becomes its bridge), or stops it
     * when disabled. Runs at startup and on every settings apply.
     */
    void applyMcpSupport() {
        boolean on = mcpEnabled();
        if (on && MainController.mcpServer != null && MainController.mcpOwner == null) {
            // The ADE started it with no IDE window open (ensureForAde): this window takes it over, with the same
            // port, token and endpoint file, so the ADE's agents stay connected; calls that name no file come here.
            MainController.mcpServer.rebind(router(mc));
            MainController.mcpOwner = mc;
        } else if (on && MainController.mcpServer == null) {
            // The loopback socket is bound and the server started off the FX thread (PERF-01, Pauta 6.2.0); the
            // status bar says it runs once it does.
            McpServer s = new McpServer(router(mc), mc.config.getConfigDir());
            s.browserProgram(() -> mc.config.getSettings().getAdeBrowserProgram()); // the ADE chats' browser tools
            s.chatsOnly(chatsOnly(mc.config::getSettings)); // handed to the ADE when MCP goes off (below)
            MainController.mcpServer = s;
            MainController.mcpOwner = mc;
            Thread.ofVirtual().name("mcp-start").start(() -> {
                Exception failed = null;
                try {
                    s.start();
                } catch (Exception e) {
                    failed = e;
                }
                Exception why = failed;
                Platform.runLater(() -> {
                    if (why != null) {
                        MainController.LOG.log(Level.WARNING, "MCP server failed to start", why);
                        if (MainController.mcpServer == s) {
                            MainController.mcpServer = null;
                            MainController.mcpOwner = null;
                        }
                        mc.setStatus(tr("status.mcp.failed"));
                    } else if (MainController.mcpServer != s) {
                        Thread.ofVirtual().name("mcp-stop").start(s::stop); // turned off while it started
                    }
                    // The owner may have changed while it started (this window closed): tell the owner's bar.
                    MainController owner = MainController.mcpOwner != null ? MainController.mcpOwner : mc;
                    owner.statusBar.setMcpRunning(
                            MainController.mcpServer != null && MainController.mcpServer.isRunning());
                    // Settings read the status when the switch was flipped, before the server was up: read it again.
                    owner.settingsWindow.syncMcpCheck();
                    if (owner != mc) {
                        mc.settingsWindow.syncMcpCheck();
                    }
                });
            });
        } else if (!on
                && MainController.mcpServer != null
                && MainController.mcpOwner == mc
                && mc.windowManager != null
                && keepForAde(mc.config.getSettings(), McpChats.anyHeld())) {
            // ADE chats are connected and keep Editora's tools (docs/ade-harness-wants.md, H1): the server stays, owned
            // by no window and open to the chats alone (chatsOnly), as if the ADE had started it.
            MainController.mcpServer.rebind(appRouter(mc.windowManager));
            MainController.mcpOwner = null;
        } else if (!on && MainController.mcpServer != null && MainController.mcpOwner == mc) {
            McpServer s = MainController.mcpServer;
            Thread.ofVirtual().name("mcp-stop").start(s::stop); // waits for a start under way, off the FX thread
            MainController.mcpServer = null;
            MainController.mcpOwner = null;
        }
        // Off, a server kept for the ADE's chats alone is not this window's to show (H1).
        mc.statusBar.setMcpRunning(on && MainController.mcpServer != null && MainController.mcpServer.isRunning());
        applyClaudeIde();
    }

    /**
     * What the MCP server talks to: every window, each call sent to the one it is about ({@link McpWindowRouter}),
     * with {@code home} taking the calls that name no file.
     */
    static McpWindowRouter router(MainController home) {
        return new McpWindowRouter(new McpWindowRouter.LiveWindows(home));
    }

    /** What the server talks to while no IDE window owns it: the live windows and agent sessions' folders. */
    static McpWindowRouter appRouter(WindowManager wm) {
        return new McpWindowRouter(new McpWindowRouter.AppWindows(wm, wm.sharedConfigDir()));
    }

    // --- the server for the ADE, with no IDE window (docs/ade-sessions.md, "Editora's tools") ---------------------

    /**
     * Makes sure the app's MCP server runs for an ADE chat's agent, which reaches it through {@code editora mcp}:
     * started here, with no owner window, when the MCP setting is on and no IDE window runs it (a launch that opened
     * only the ADE). An IDE window that opens later takes it over ({@link #applyMcpSupport}). Returns whether it runs
     * or is starting. FX thread.
     */
    static boolean ensureForAde(WindowManager wm, Supplier<Settings> settings) {
        if (!forAde(settings.get())) {
            return false;
        }
        if (MainController.mcpServer != null) {
            return true;
        }
        Path configDir = wm.sharedConfigDir();
        McpServer s = new McpServer(appRouter(wm), configDir);
        s.browserProgram(() -> settings.get().getAdeBrowserProgram());
        s.chatsOnly(chatsOnly(settings));
        MainController.mcpServer = s;
        MainController.mcpOwner = null;
        Thread.ofVirtual().name("mcp-start").start(() -> {
            Exception failed = null;
            try {
                s.start();
            } catch (Exception e) {
                failed = e;
            }
            Exception why = failed;
            Platform.runLater(() -> startedForAde(s, why));
        });
        return true;
    }

    /**
     * Whether the ADE's chats get Editora's tools, so the server runs for them: with the MCP setting on, or, with it
     * off, through Give the agent Editora's tools alone, open to the chats only (docs/ade-harness-wants.md, H1). Pure.
     */
    static boolean forAde(Settings settings) {
        return settings.isMcpSupport() || settings.isAgentEditoraTools();
    }

    /** Whether only the ADE's chats may call the server: while the MCP setting is off. Read on every request. */
    static BooleanSupplier chatsOnly(Supplier<Settings> settings) {
        return () -> !settings.get().isMcpSupport();
    }

    /**
     * Whether a window's server is kept as MCP goes off, for the ADE: its chats hold tokens ({@code chatsLive}) and
     * still get Editora's tools. Pure.
     */
    static boolean keepForAde(Settings settings, boolean chatsLive) {
        return chatsLive && settings.isAgentEditoraTools();
    }

    /**
     * {@link #ensureForAde}'s server {@code s} started, or failed to ({@code why}): a failed one is forgotten, so the
     * next chat tries again; one stopped while it started is stopped now. FX thread.
     */
    static void startedForAde(McpServer s, @Nullable Exception why) {
        if (why != null) {
            MainController.LOG.log(Level.WARNING, "MCP server failed to start for the ADE", why);
            if (MainController.mcpServer == s) {
                MainController.mcpServer = null;
            }
        } else if (MainController.mcpServer != s) {
            Thread.ofVirtual().name("mcp-stop").start(s::stop); // stopped while it started
        }
        MainController owner = MainController.mcpOwner; // a window that took it over meanwhile shows it
        if (owner != null) {
            owner.statusBar.setMcpRunning(MainController.mcpServer != null && MainController.mcpServer.isRunning());
        }
    }

    /**
     * Stops the server no IDE window owns (one {@link #ensureForAde} started, or the ADE kept): when the MCP setting
     * was turned off, or ({@code always}) as the app ends. A window's server is its own to stop. FX thread.
     */
    static void stopUnowned(Settings settings, boolean always) {
        McpServer s = MainController.mcpServer;
        if (s == null || MainController.mcpOwner != null || (!always && forAde(settings))) {
            return; // still the ADE chats' server while they get Editora's tools (H1)
        }
        MainController.mcpServer = null;
        Thread.ofVirtual().name("mcp-stop").start(s::stop); // off the FX thread (a file left is reaped)
    }

    /** This window's Claude Code IDE trial server, while its setting and MCP are on. */
    private com.editora.mcp.ide.@Nullable ClaudeIdeServer claudeIde;

    /**
     * Set once this window closes (FX thread): a trial server that finishes starting after that is stopped and its lock
     * file removed, never attached to the closed window (where it and its lock file lived until the JVM exited).
     */
    private boolean windowClosed;

    /** TEST SEAM: the last {@code claude-ide-start} thread, so a test can wait for a start to finish. */
    volatile @Nullable Thread claudeIdeStartForTest;

    /**
     * Reconciles this window's Claude Code IDE trial with its setting (experimental, off by default; it needs the MCP
     * server's switch too): writes the lock file Claude Code finds and serves the IDE tools, or stops and removes it.
     * Started off the FX thread. Runs with {@link #applyMcpSupport}.
     */
    void applyClaudeIde() {
        boolean on = !windowClosed && mcpEnabled() && mc.config.getSettings().isClaudeIdeTrial();
        if (on && claudeIde == null) {
            Path dir = ClaudeIdeServer.ideDir(
                    System.getenv("CLAUDE_CONFIG_DIR"), Path.of(System.getProperty("user.home")));
            claudeIdeStartForTest = Thread.ofVirtual().name("claude-ide-start").start(() -> {
                try {
                    var server = new ClaudeIdeServer(mc, this::claudeIdeFolders, dir, AppInfo.VERSION);
                    Platform.runLater(() -> {
                        if (windowClosed
                                || claudeIde != null
                                || !(mcpEnabled() && mc.config.getSettings().isClaudeIdeTrial())) {
                            // The window closed, the trial was turned off, or another start won, meanwhile: stop
                            // this one and remove its lock file (off the FX thread).
                            Thread.ofVirtual().name("claude-ide-stop").start(server::close);
                            return;
                        }
                        claudeIde = server;
                        refreshClaudeIde(); // the project may have been set while the server was starting
                        mc.setStatus(tr("status.claudeIde.started", server.port()));
                    });
                } catch (IOException | RuntimeException e) {
                    MainController.LOG.log(Level.WARNING, "Claude Code IDE trial failed to start", e);
                    Platform.runLater(
                            () -> mc.setStatus(tr("status.claudeIde.failed", String.valueOf(e.getMessage()))));
                }
            });
        } else if (!on && claudeIde != null) {
            stopClaudeIde();
        }
    }

    /**
     * What this window's terminals add to their environment: Claude Code's IDE port while this window's connection
     * runs, so a {@code claude} started in one connects to this window (each window to its own). FX thread.
     */
    Map<String, String> terminalEnvironment() {
        var server = claudeIde;
        return server == null
                ? Map.of()
                : Map.of("CLAUDE_CODE_SSE_PORT", String.valueOf(server.port()), "ENABLE_IDE_INTEGRATION", "true");
    }

    // --- what you select, told to a connected Claude Code -----------------------------------------------

    private @Nullable EditorBuffer selectionBuffer;
    private org.fxmisc.richtext.@Nullable CodeArea selectionArea;
    private @Nullable String lastSelection;

    /** Sends the selection once the caret has rested a moment: typing or dragging sends one message, not hundreds. */
    private final javafx.animation.PauseTransition selectionPause =
            new javafx.animation.PauseTransition(javafx.util.Duration.millis(250));

    {
        selectionPause.setOnFinished(e -> sendSelection());
    }

    private final javafx.beans.InvalidationListener selectionMoved = o -> {
        if (claudeIde != null) {
            selectionPause.playFromStart();
        }
    };

    /** The active buffer changed: follow its caret and selection (FX thread; {@code b} may be null). */
    void followSelection(@Nullable EditorBuffer b) {
        if (selectionArea != null) {
            selectionArea.caretPositionProperty().removeListener(selectionMoved);
            selectionArea.selectionProperty().removeListener(selectionMoved);
        }
        selectionBuffer = b;
        selectionArea = b == null ? null : b.getArea();
        if (selectionArea != null) {
            selectionArea.caretPositionProperty().addListener(selectionMoved);
            selectionArea.selectionProperty().addListener(selectionMoved);
        }
        selectionMoved.invalidated(null); // a new tab is a new place
    }

    /** {@code selection_changed} to a connected Claude Code, when the selection differs from the last one sent. */
    private void sendSelection() {
        var server = claudeIde;
        EditorBuffer b = selectionBuffer;
        if (server == null || !server.connected() || b == null || b.getPath() == null || b.isDisposed()) {
            return;
        }
        com.editora.mcp.McpBridge.Selection s = WindowMcpBridge.selectionOf(b);
        String key =
                s.path() + ":" + s.selStartLine() + ":" + s.selStartCol() + ":" + s.selEndLine() + ":" + s.selEndCol();
        if (key.equals(lastSelection)) {
            return;
        }
        lastSelection = key;
        Thread.ofVirtual().name("claude-ide-selection").start(() -> server.selectionChanged(s));
    }

    /** The window's folders as Claude Code's lock file names them: its project's root, or none. */
    private List<Path> claudeIdeFolders() {
        Path root = mc.windowProjectRoot();
        return root == null ? List.of() : List.of(root);
    }

    /** The window's project changed: the lock file names the new folder (off the FX thread). */
    void refreshClaudeIde() {
        var server = claudeIde;
        if (server != null) {
            Thread.ofVirtual().name("claude-ide-lock").start(() -> {
                try {
                    server.refreshLockFile();
                } catch (IOException e) {
                    MainController.LOG.log(Level.FINE, "Could not rewrite the Claude Code lock file", e);
                }
            });
        }
    }

    private void stopClaudeIde() {
        var server = claudeIde;
        claudeIde = null;
        if (server == null) {
            return;
        }
        Thread.ofVirtual().name("claude-ide-stop").start(server::close);
    }

    /**
     * {@code claudeIde.sendSelection}: the active file's selected lines (the caret's line when none) sent to a
     * connected Claude Code as an @-mention, as the editor plugins send one.
     */
    void sendSelectionToClaude() {
        var server = claudeIde;
        EditorBuffer b = mc.activeBuffer();
        if (server == null) {
            mc.setStatus(tr("status.claudeIde.off"));
            return;
        }
        if (b == null || b.getPath() == null) {
            mc.setStatus(tr("status.claudeIde.noFile"));
            return;
        }
        var area = b.getArea();
        var sel = area.getSelection();
        int first = area.offsetToPosition(sel.getStart(), TwoDimensional.Bias.Forward)
                .getMajor();
        int last = sel.getLength() == 0
                ? first
                : area.offsetToPosition(sel.getEnd() - 1, TwoDimensional.Bias.Backward)
                        .getMajor();
        int offset = mc.navigation.documentLine(b, 0); // a narrowed buffer's lines are counted in the whole file
        Path file = b.getPath();
        int from = first + 1 + offset;
        int to = last + 1 + offset;
        Thread.ofVirtual().name("claude-ide-mention").start(() -> {
            boolean sent = server.atMention(file, from, to);
            Platform.runLater(
                    () -> mc.setStatus(tr(sent ? "status.claudeIde.mentioned" : "status.claudeIde.notConnected")));
        });
    }

    /**
     * A security-notice confirmation shown before the MCP server is enabled (from the palette toggle and
     * the Settings checkbox). Returns true to proceed. Mirrors {@link #confirmEnablePlugin}.
     */
    boolean confirmEnableMcp() {
        return confirmEnableMcp(mc.stage);
    }

    /**
     * {@link #confirmEnableMcp()} asked over {@code owner}: the ADE's switches ask it over the ADE window, with no IDE
     * window open (adl's answer to observation 3 of the 2026-12-11 re-check). Returns true to proceed. FX thread.
     */
    static boolean confirmEnableMcp(javafx.stage.@Nullable Window owner) {
        ButtonType enable = Dialogs.action(tr("confirm.action.enable"));
        ButtonType cancel = Dialogs.cancel();
        Alert confirm = Dialogs.styled(new Alert(Alert.AlertType.WARNING, tr("dialog.mcp.enableBody"), enable, cancel));
        if (owner != null) {
            confirm.initOwner(owner);
        }
        confirm.setTitle(tr("dialog.mcp.enableTitle"));
        confirm.setHeaderText(tr("dialog.mcp.enableHeader"));
        UiZoom.minWidth(confirm.getDialogPane(), 480);
        return Dialogs.showAndWait(confirm).orElse(cancel) == enable;
    }

    /**
     * Handles the MCP server when this window (its owner) closes (called from {@link MainController#disposeWindow}). If
     * another window is still open, ownership <b>moves</b> to it — the server is re-bound to that window's
     * bridge (same port/token/endpoint), so a connected agent isn't dropped and the survivor's indicator is
     * refreshed. Only when this is the last window is the server actually stopped (#463).
     */
    void stopMcpIfOwner() {
        windowClosed = true; // a trial server still starting is stopped when it is up, not attached
        stopClaudeIde(); // this window's lock file goes with it, whoever owns the MCP server
        if (MainController.mcpServer == null || MainController.mcpOwner != mc) {
            return;
        }
        MainController survivor = mc.windowManager != null ? mc.windowManager.otherLiveController(mc) : null;
        if (survivor != null) {
            MainController.mcpServer.rebind(
                    router(survivor)); // move ownership; keep the server running for the surviving window
            MainController.mcpOwner = survivor;
            survivor.statusBar.setMcpRunning(MainController.mcpServer.isRunning());
        } else if (mc.windowManager != null && mc.windowManager.adeIsOpen()) {
            // The last IDE window, with the ADE open: its chats' agents keep their tools (docs/ade-sessions.md).
            MainController.mcpServer.rebind(appRouter(mc.windowManager));
            MainController.mcpOwner = null;
        } else {
            McpServer last = MainController.mcpServer; // last window — really stop + remove the endpoint file,
            Thread.ofVirtual().name("mcp-stop").start(last::stop); // off the FX thread (a file left is reaped)
            MainController.mcpServer = null;
            MainController.mcpOwner = null;
        }
    }

    /** Runs {@code action} only when the MCP server is enabled; otherwise reports it (no-op). */
    void ifMcp(Runnable action) {
        if (mcpEnabled()) {
            action.run();
        } else {
            mc.setStatus(tr("statusbar.tip.mcpDisabled"));
        }
    }

    /** {@code view.toggleMcp}: flip the feature (with a security notice before enabling), re-apply, re-sync. */
    void toggleMcpSupport() {
        Settings s = mc.config.getSettings();
        boolean turningOn = !s.isMcpSupport();
        if (turningOn && !confirmEnableMcp()) {
            return; // user declined the security notice; leave the server off
        }
        s.setMcpSupport(turningOn);
        mc.config.save();
        applyMcpSupport();
        if (mc.settingsWindow != null) {
            mc.settingsWindow.syncMcpCheck();
        }
        mc.setStatus(tr("status.toggle.mcp", tr(s.isMcpSupport() ? "common.on" : "common.off")));
    }

    /**
     * {@code mcp.copyEndpoint}: copies a {@code claude mcp add} command that starts {@code editora mcp}, which finds
     * the running server by itself — set up once, it outlives restarts and new tokens, and it holds no token. Works
     * while the server is off too (the status line says to turn it on).
     */
    void copyMcpEndpoint() {
        String cmd = McpConnectCommand.stdio(mc.config.getConfigDir());
        ClipboardContent cc = new ClipboardContent();
        cc.putString(cmd);
        Clipboard.getSystemClipboard().setContent(cc);
        boolean running = MainController.mcpServer != null && MainController.mcpServer.isRunning();
        mc.setStatus(tr(running ? "status.mcp.endpointCopied" : "status.mcp.connectCopiedOff"));
    }

    /** {@code mcp.copyHttpEndpoint}: the direct HTTP endpoint command (URL + bearer token), valid for this run only. */
    void copyMcpHttpEndpoint() {
        if (MainController.mcpServer == null || !MainController.mcpServer.isRunning()) {
            mc.setStatus(tr("status.mcp.notRunning"));
            return;
        }
        String cmd = McpConnectCommand.http(MainController.mcpServer.url(), MainController.mcpServer.token());
        ClipboardContent cc = new ClipboardContent();
        cc.putString(cmd);
        Clipboard.getSystemClipboard().setContent(cc);
        mc.setStatus(tr("status.mcp.endpointCopied"));
    }
}
