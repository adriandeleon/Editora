package com.editora.ui;

import java.nio.file.Path;

import javafx.beans.InvalidationListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableMap;

import org.jspecify.annotations.Nullable;

/**
 * What the AI Agent is doing in each open window, by the window's project folder: working on a turn, or waiting for
 * the user (a permission question). Every window's Chats column reads it, so a chat running in a worktree's window
 * shows as working in the main window's list. FX thread only; one per process, as the windows are.
 */
final class AgentActivity {

    private AgentActivity() {}

    /** What a window's agent is doing; a window that is idle has no entry. */
    enum State {
        WORKING,
        NEEDS_YOU
    }

    private static final ObservableMap<Path, State> STATES = FXCollections.observableHashMap();

    /** Records what the agent of the window on {@code root} is doing; null: idle (or the window closed). */
    static void set(@Nullable Path root, @Nullable State state) {
        if (root == null) {
            return;
        }
        Path key = root.toAbsolutePath().normalize();
        if (state == null) {
            STATES.remove(key);
        } else if (STATES.get(key) != state) {
            STATES.put(key, state);
        }
    }

    /** What the agent of the window on {@code root} is doing; null when none is (or no window is on it). */
    static @Nullable State of(@Nullable Path root) {
        return root == null ? null : STATES.get(root.toAbsolutePath().normalize());
    }

    /** Called on every change; hold the listener strongly where it is added, or use a weak wrapper. */
    static void addListener(InvalidationListener listener) {
        STATES.addListener(listener);
    }

    static void removeListener(InvalidationListener listener) {
        STATES.removeListener(listener);
    }
}
