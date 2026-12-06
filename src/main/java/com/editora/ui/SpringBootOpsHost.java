package com.editora.ui;

import java.nio.file.Path;

import javafx.application.Platform;

import com.editora.lsp.LspManager;
import com.editora.lsp.SpringBootServer;
import org.jspecify.annotations.Nullable;

/** What {@link SpringBootCoordinator} needs from a window, resolved from {@link MainController} when called. */
final class SpringBootOpsHost implements SpringBootCoordinator.Ops {

    private final MainController mc;

    SpringBootOpsHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public LspManager lspManager() {
        return mc.lspManager;
    }

    @Override
    public boolean serverEnabled() {
        return mc.lspCoordinator.serverEnabled(SpringBootServer.SERVER_ID);
    }

    @Override
    public boolean serverMissing() {
        return mc.lspCoordinator.isServerMissing(SpringBootServer.SERVER_ID);
    }

    @Override
    public void installServer() {
        mc.installCoordinator.installServer(SpringBootServer.SERVER_ID, ok -> {
            if (ok) {
                mc.springBoot.refresh();
            }
        });
    }

    @Override
    public @Nullable Path projectRoot() {
        return mc.windowProject != null ? mc.windowProject.rootPath() : null;
    }

    @Override
    public boolean trusted(Path folder) {
        return mc.config != null && mc.config.getTrustStore().isTrusted(folder);
    }

    @Override
    public void openAt(Path file, int line, int column) {
        mc.fileWorkflows.openPath(file);
        Platform.runLater(() -> mc.sessions.gotoInFile(file, line, column));
    }

    @Override
    public boolean addHttpRequest(String request) {
        return mc.httpClient.addRequest(request);
    }

    @Override
    public void setToolWindowAvailable(boolean available) {
        if (mc.springBootToolWindow != null) {
            mc.toolWindows.setAvailable(mc.springBootToolWindow, available);
        }
    }

    @Override
    public boolean isToolWindowOpen() {
        return mc.springBootToolWindow != null && mc.toolWindows.isOpen(mc.springBootToolWindow);
    }

    @Override
    public void toggleToolWindow() {
        if (mc.springBootToolWindow != null) {
            mc.toolWindows.toggle(mc.springBootToolWindow);
        }
    }
}
