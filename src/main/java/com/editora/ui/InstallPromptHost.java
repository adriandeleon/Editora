package com.editora.ui;

import javafx.stage.Stage;

import com.editora.config.ConfigManager;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.CustomServers;

/**
 * What {@link InstallPromptCoordinator} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class InstallPromptHost implements InstallPromptCoordinator.Host {

    private final MainController mc;

    InstallPromptHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public Stage stage() {
        return mc.stage;
    }

    @Override
    public ConfigManager config() {
        return mc.config;
    }

    @Override
    public OverlayHost overlayHost() {
        return mc.overlayHost;
    }

    @Override
    public InstallCoordinator installCoordinator() {
        return mc.installCoordinator;
    }

    @Override
    public WindowChromeCoordinator chrome() {
        return mc.chrome;
    }

    @Override
    public MermaidCoordinator mermaid() {
        return mc.mermaid;
    }

    @Override
    public LspCoordinator lspCoordinator() {
        return mc.lspCoordinator;
    }

    @Override
    public boolean isLocalBuffer(EditorBuffer b) {
        return mc.isLocalBuffer(b);
    }

    @Override
    public boolean lspEnabled() {
        return mc.lspEnabled();
    }

    @Override
    public void turnOnLsp() {
        if (!mc.config.getSettings().isLspSupport()) {
            mc.toggleLsp();
        }
    }

    @Override
    public void openLspSettings() {
        mc.settingsWindow.showDoctorTarget("lsp", mc.stage);
    }

    @Override
    public void openServerSettings(String serverId) {
        if (CustomServers.byId(serverId) != null) {
            mc.executeCommand("lsp.editCustomServers"); // a server of the user's is set in language-servers.json
            return;
        }
        mc.settingsWindow.showDoctorTarget("lsp:" + serverId, mc.stage);
    }
}
