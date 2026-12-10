package com.editora.ui;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.stage.Stage;
import javafx.util.Duration;

import com.editora.ade.AdeController;
import com.editora.command.KeymapManager;
import com.editora.config.SharedConfig;
import com.editora.perf.AfterFirstPaint;
import org.jspecify.annotations.Nullable;

/**
 * {@link WindowManager}'s side of the ADE window (docs/ade-launch.md): opens it, keeps the one open, and answers what
 * it asks of the app. A class of its own, made with the first ADE window: every reference to a {@code com.editora.ade}
 * type is here, so a launch that opens only the IDE loads none of them (startup is unchanged; AdeClassesNotLoadedTest).
 */
final class AdeWindows {

    private final WindowManager windows;
    private final SharedConfig shared;
    private final KeymapManager keymap;

    /** The open ADE window, or {@code null}. One per app. */
    private @Nullable AdeController window;

    /** Run once the next ADE window is on screen (an ADE-only launch offers its recovered saves there). */
    private Consumer<Stage> shown = stage -> {};

    AdeWindows(WindowManager windows, SharedConfig shared, KeymapManager keymap) {
        this.windows = windows;
        this.shared = shared;
        this.keymap = keymap;
    }

    /** Opens the ADE window on {@code stage} (a new one when {@code null}), or brings the open one forward. */
    void open(@Nullable Stage stage, @Nullable Path project) {
        AdeController open = window;
        if (open != null && !open.isClosed()) {
            open.focus(project);
            return;
        }
        Stage onto = stage != null ? stage : new Stage();
        // The menu bar in the title bar on Windows and Linux, as the IDE window's (WIN-03); before the stage shows.
        if (!windows.decoratedForTest && AdeChrome.extendedWindow(shared.getSettings())) {
            AdeChrome.extend(onto);
        }
        window = AdeController.open(new Host(), shared, keymap, onto, project, WindowManager::loadAppIcons);
    }

    @Nullable
    AdeController window() {
        return window;
    }

    boolean isOpen() {
        AdeController open = window;
        return open != null && !open.isClosed();
    }

    /**
     * Brings the ADE window forward on the chat it runs live as agent session {@code acpSessionId} and returns true;
     * false when the window is not open or runs no such chat. FX thread.
     */
    boolean showLiveChat(String acpSessionId) {
        AdeController open = window;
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
        AdeController open = window;
        if (open != null && !open.isClosed() && open.content() instanceof AdeSessions sessions) {
            sessions.ideWindowClosed(ide);
        }
    }

    /**
     * An IDE window opened or closed: the sidebar's projects in use (those with an open IDE window) follow at once,
     * not at the ADE's next focus (#2255 review, P7).
     */
    void ideWindowsChanged() {
        AdeController open = window;
        if (open != null && !open.isClosed() && open.content() instanceof AdeSessions sessions) {
            sessions.projectsChanged();
        }
    }

    void onShown(Consumer<Stage> then) {
        shown = then;
    }

    /** Settings were applied (a keymap, locale or theme change): the open window reads them again. */
    void settingsApplied() {
        AdeController open = window;
        if (open != null) {
            open.settingsApplied();
        }
    }

    /** What the open window's side-pane terminals are running, for the quit question (ADE review round 2, K1). */
    java.util.List<String> busyTerminals() {
        AdeController open = window;
        return open != null && !open.isClosed() && open.content() instanceof AdeSessions sessions
                ? sessions.busyTerminals()
                : java.util.List.of();
    }

    /** How many of the open window's chats have a turn running, which a quit stops (ADE full review, L7). */
    int working() {
        AdeController open = window;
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
        AdeController open = window;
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
        AdeController open = window;
        if (open != null) {
            open.saveForQuit();
        }
    }

    /** What the ADE window asks of the app. */
    private final class Host implements AdeController.Host {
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
        public void shown(AdeController ade) {
            if (AfterFirstPaint.held()) {
                // An ADE-only launch has no IDE content to paint: let the held probes go once the ADE is up.
                PauseTransition settle = new PauseTransition(Duration.millis(200));
                settle.setOnFinished(e -> AfterFirstPaint.release());
                settle.play();
            }
            Consumer<Stage> then = shown;
            shown = stage -> {};
            then.accept(ade.stage());
        }

        @Override
        public AdeController.Content content(AdeController ade) {
            AdeSessions sessions = new AdeSessions(windows, shared, keymap, ade::project);
            sessions.setWindow(ade.stage());
            sessions.setOverlay(ade.overlay());
            return sessions;
        }

        @Override
        public void closed(AdeController ade) {
            if (window == ade) {
                window = null;
            }
            windows.adeClosed();
        }
    }
}
