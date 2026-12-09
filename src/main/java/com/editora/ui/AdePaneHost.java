package com.editora.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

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

    /**
     * A lease on {@code folder}'s services ({@code ProjectServicesRegistry}), which the pane closes when it stops
     * showing the folder; null when there are none (a host without them).
     */
    ProjectServicesRegistry.@Nullable Lease lease(Path folder);

    /** Opens {@code file} at {@code line} (1-based; 0 for none) in the IDE window on {@code folder}. */
    void openInIde(Path folder, Path file, int line);

    /** Shows tool window {@code toolWindow} ({@link #TERMINAL}, …) in the IDE window on {@code folder}. */
    void showInIde(Path folder, String toolWindow);

    /** Whether an IDE window is open on {@code folder}: the agent's tools then go to it, not to the folder's services. */
    boolean ideWindowOn(Path folder);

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
