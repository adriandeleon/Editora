package com.editora.project;

import java.nio.file.Path;

import com.editora.lsp.LspManager;

/**
 * Builds and stops the language-server manager of a folder with no window ({@link ProjectServices#lsp}). The app's
 * implementation configures it from the settings a window would use, so a server it starts is the one a window
 * that joins it later would have started; tests hand in fake sessions.
 */
public interface HeadlessLsp {

    /**
     * A manager for {@code root}, configured and enabled, whose diagnostics go to {@code diagnostics}. Called once
     * per set, off the FX thread (it may stat the disk for the servers' own copies). Its servers start only when a
     * document is opened or lent.
     */
    LspManager build(Path root, ProjectDiagnostics diagnostics);

    /** Stops {@code manager}: the set's idle close or app exit, on any thread. */
    void close(LspManager manager);
}
