package com.editora.ui;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ServiceLoader;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.stage.Stage;
import javafx.util.Duration;

import com.editora.command.KeymapManager;
import com.editora.config.SharedConfig;
import com.editora.io.PathKeys;
import com.editora.perf.AfterFirstPaint;
import com.editora.process.BlockingTasks;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

/**
 * {@link WindowManager}'s side of the ADE window (docs/ade-launch.md): opens it, keeps the one open, and answers what
 * it asks of the app. A class of its own, made with the first ADE window: every reference to an {@link AdeWindow} type
 * is here or in the {@code ui.Ade*} classes it makes, so a launch that opens only the IDE loads none of them (startup
 * is unchanged; AdeClassesNotLoadedTest). The window itself comes from {@code com.editora.ade} through the {@link
 * AdeWindowOpener} service, so no {@code ui} class names that package (ArchitectureTest).
 */
final class AdeWindows {

    private final WindowManager windows;
    private final SharedConfig shared;
    private final KeymapManager keymap;

    /** The open ADE window, or {@code null}. One per app. */
    private @Nullable AdeWindow window;

    /** The provider of {@link AdeWindowOpener}, found on first use; FX thread. */
    private static @Nullable AdeWindowOpener opener;

    /**
     * The ADE window's opener: {@code com.editora.ade}'s, found with {@link ServiceLoader} the first time a window is
     * opened. The class loader is this class's own, not the thread's context loader (null on macOS's FX thread before
     * App pins one), so the module's {@code provides} and a class path's {@code META-INF/services} both resolve.
     */
    static AdeWindowOpener opener() {
        AdeWindowOpener found = opener;
        if (found == null) {
            found = ServiceLoader.load(AdeWindowOpener.class, AdeWindows.class.getClassLoader())
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException(
                            "No ADE window opener: com.editora.ade.AdeOpener is missing from module-info.java's"
                                    + " provides or from META-INF/services"));
            opener = found;
        }
        return found;
    }

    /** Run once the next ADE window is on screen (an ADE-only launch offers its recovered saves there). */
    private Consumer<Stage> shown = stage -> {};

    AdeWindows(WindowManager windows, SharedConfig shared, KeymapManager keymap) {
        this.windows = windows;
        this.shared = shared;
        this.keymap = keymap;
    }

    /** Opens the ADE window on {@code stage} (a new one when {@code null}), or brings the open one forward. */
    void open(@Nullable Stage stage, @Nullable Path project) {
        open(stage, project, false);
    }

    /**
     * As {@link #open(Stage, Path)}; {@code minimized} starts a new window minimized, and hidden behind the tray icon
     * once the icon is up (Pauta TRAY-05, docs/ade-tray.md), and leaves an open one where it is.
     */
    void open(@Nullable Stage stage, @Nullable Path project, boolean minimized) {
        AdeWindow open = window;
        if (open != null && !open.isClosed()) {
            if (!minimized) {
                open.focus(project);
            }
            return;
        }
        Stage onto = stage != null ? stage : new Stage();
        if (minimized) {
            onto.setIconified(true); // on the taskbar or in the Dock until the tray icon answers: never unreachable
            AdeTray.get().startBehindIcon();
        }
        // The menu bar in the title bar on Windows and Linux, as the IDE window's (WIN-03); before the stage shows.
        if (!windows.decoratedForTest && AdeChrome.extendedWindow(shared.getSettings())) {
            AdeChrome.extend(onto);
        }
        window = opener().open(new Host(), shared, keymap, onto, project, WindowManager::loadAppIcons);
    }

    @Nullable
    AdeWindow window() {
        return window;
    }

    boolean isOpen() {
        AdeWindow open = window;
        return open != null && !open.isClosed();
    }

    /**
     * Brings the ADE window forward on the chat it runs live as agent session {@code acpSessionId} and returns true;
     * false when the window is not open or runs no such chat. FX thread.
     */
    boolean showLiveChat(String acpSessionId) {
        AdeWindow open = window;
        if (open == null || open.isClosed() || !(open.content() instanceof AdeSessions sessions)) {
            return false;
        }
        if (!sessions.showLive(acpSessionId)) {
            return false;
        }
        open.focus(null);
        return true;
    }

    /** An IDE window closed: the ADE lets go of the chats it showed from {@code ide} (its AI Agent panel). */
    void ideWindowClosed(AgentCoordinator ide) {
        AdeWindow open = window;
        if (open != null && !open.isClosed() && open.content() instanceof AdeSessions sessions) {
            sessions.ideWindowClosed(ide);
        }
    }

    /** {@code ide}'s window asks for Hybrid (C12): the ADE window is opened behind it when it is not open. */
    void askHybrid(MainController ide) {
        AdeWindow open = window;
        if (open != null && !open.isClosed() && open.content() instanceof AdeSessions sessions) {
            sessions.askHybrid(ide);
            return;
        }
        hybridAsked = ide; // the window is filled once its state is read
        if (!isOpen()) {
            open(null, ide.windowProjectRoot());
        }
    }

    /** The IDE window that asked for Hybrid before the ADE window was filled; null for none. */
    private @Nullable MainController hybridAsked;

    /**
     * An IDE window opened or closed: the sidebar's projects in use (those with an open IDE window) follow at once,
     * not at the ADE's next focus (#2255 review, P7).
     */
    void ideWindowsChanged() {
        AdeWindow open = window;
        if (open != null && !open.isClosed() && open.content() instanceof AdeSessions sessions) {
            sessions.projectsChanged();
        }
    }

    /**
     * Whether {@code folder} is, or is in, an ADE session's worktree as the session catalog records it: an IDE window
     * opened on one gets a temporary project, not an entry in your Projects list (ADE review round 2, K5). False while
     * the catalog is not open. FX thread; reads no disk.
     */
    boolean inSessionWorktree(Path folder) {
        SessionCatalog catalog = SessionCatalogs.of(shared).ifOpen();
        if (catalog == null) {
            return false;
        }
        Path key = folder.toAbsolutePath().normalize();
        for (SessionRecord r : catalog.list()) {
            String tree = r.worktreeFolder();
            if (tree == null || tree.isBlank()) {
                continue;
            }
            try {
                if (PathKeys.isAtOrUnder(key, Path.of(tree).toAbsolutePath().normalize())) {
                    return true;
                }
            } catch (InvalidPathException ignored) {
                // a record written on another OS names no folder here
            }
        }
        return false;
    }

    void onShown(Consumer<Stage> then) {
        shown = then;
    }

    /** Settings were applied (a keymap, locale or theme change): the open window reads them again. */
    void settingsApplied() {
        AdeWindow open = window;
        if (open != null) {
            open.settingsApplied();
        }
    }

    /** What the open window's side-pane terminals are running, for the quit question (ADE review round 2, K1). */
    java.util.List<String> busyTerminals() {
        AdeWindow open = window;
        return open != null && !open.isClosed() && open.content() instanceof AdeSessions sessions
                ? sessions.busyTerminals()
                : java.util.List.of();
    }

    /** The open window's folder services, its Run pane's runs among them; null when none is open. FX thread. */
    @Nullable
    AdePaneServices paneServices() {
        AdeWindow open = window;
        return open != null && !open.isClosed() && open.content() instanceof AdeSessions sessions
                ? sessions.paneServices()
                : null;
    }

    /** How many of the open window's chats have a turn running, which a quit stops (ADE full review, L7). */
    int working() {
        AdeWindow open = window;
        return open != null && !open.isClosed() && open.content() instanceof AdeSessions sessions
                ? sessions.working()
                : 0;
    }

    /**
     * Whether a quit with no IDE window may go ahead: the quit's one question, naming the agents and terminals it stops
     * (as the IDE's quit does since the ADE full review 2026-12-10, L7), asked only when something runs. True when no
     * ADE window is open.
     */
    boolean mayQuit() {
        AdeWindow open = window;
        if (open == null || open.isClosed()) {
            return true;
        }
        int agents = windows.workingAgents();
        java.util.List<String> busy = windows.busyTerminals();
        if (agents == 0 && busy.isEmpty()) {
            return true;
        }
        Confirm.Choice words = CloseCoordinator.quitQuestion(busy, agents);
        return Confirm.ask(
                open.stage(),
                new Confirm.Question(
                        words.title() == null ? "" : words.title(),
                        words.header(),
                        words.message() == null ? "" : words.message(),
                        words.answer(0)));
    }

    /** At a quit: the open window's state is queued for the config writer, which the exit waits for. */
    void saveForQuit() {
        AdeWindow open = window;
        if (open != null) {
            open.saveForQuit();
        }
        AdeTray.get().detach(); // the icon goes before the app does (Windows would leave it until hovered)
    }

    /** What the ADE window asks of the app. */
    private final class Host implements AdeWindow.Host {
        @Override
        public void showIde(@Nullable Path project) {
            windows.showIde(project);
        }

        @Override
        public String uiZoom(int direction) {
            return windows.uiZoomFromAde(direction);
        }

        @Override
        public void quit() {
            windows.quitFromAde();
        }

        @Override
        public void settingChanged() {
            windows.settingChangedFromAde();
        }

        @Override
        public void shown(AdeWindow ade) {
            if (AfterFirstPaint.held()) {
                // An ADE-only launch has no IDE content to paint: let the held probes go once the ADE is up.
                PauseTransition settle = new PauseTransition(Duration.millis(200));
                settle.setOnFinished(e -> AfterFirstPaint.release());
                settle.play();
            }
            Consumer<Stage> then = shown;
            shown = stage -> {};
            then.accept(ade.stage());
            AdeTray.get().attach(trayOwner(ade), shared.getSettings()); // the tray icon, as Settings say
            refreshLoginEntry(shared.getSettings().isAdeStartInTray());
        }

        @Override
        public boolean hideToTray(AdeWindow ade) {
            return AdeTray.get().hideToTray(ade.stage(), shared.getSettings());
        }

        @Override
        public AdeWindow.Content content(AdeWindow ade) {
            AdeSessions sessions = new AdeSessions(windows, shared, keymap, ade::project);
            sessions.setWindow(ade.stage());
            sessions.setOverlay(ade.overlay());
            MainController asked = hybridAsked;
            hybridAsked = null;
            if (asked != null) {
                sessions.askHybrid(asked);
            }
            return sessions;
        }

        @Override
        public void openUrl(String url) {
            windows.openUrlFromAde(url);
        }

        @Override
        public void reportProblem(javafx.stage.Window owner) {
            windows.reportProblemFromAde(owner);
        }

        @Override
        public boolean showAdeSettings(javafx.stage.Window owner) {
            return windows.showAdeSettingsFromAde();
        }

        @Override
        public void showAdeSettingsInIde() {
            windows.showAdeSettingsInIde();
        }

        @Override
        public void closed(AdeWindow ade) {
            if (window == ade) {
                window = null;
            }
            AdeTray.get().detach();
            windows.adeClosed();
        }
    }

    /**
     * An installed Editora's start-at-login entry that runs but names another launcher (Editora moved, or a new
     * version sits elsewhere) is written again, off the FX thread; one turned off stays off (docs/ade-tray.md).
     */
    private static void refreshLoginEntry(boolean minimized) {
        if (System.getProperty("jpackage.app-path") == null) {
            return; // a run from source starts nothing at login
        }
        BlockingTasks.named("autostart-refresh")
                .execute(() -> com.editora.tray.Autostart.here().refresh(minimized));
    }

    /** What the tray icon asks of window {@code ade}: its stage, a session brought forward, the quit. */
    private AdeTray.Owner trayOwner(AdeWindow ade) {
        return new AdeTray.Owner() {
            @Override
            public Stage stage() {
                return ade.stage();
            }

            @Override
            public void open(String id) {
                if (!ade.isClosed() && ade.content() instanceof AdeSessions sessions) {
                    sessions.openFromTray(id);
                }
            }

            @Override
            public void quit() {
                windows.quitFromAde();
            }

            @Override
            public void say(String text) {
                if (!ade.isClosed() && ade.content() instanceof AdeSessions sessions) {
                    sessions.say(text);
                }
            }
        };
    }
}
