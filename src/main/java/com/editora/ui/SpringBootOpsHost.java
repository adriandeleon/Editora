package com.editora.ui;

import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.config.Deployment;
import com.editora.config.RunConfiguration;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspManager;
import com.editora.lsp.SpringBootServer;
import com.editora.process.ExecTargets;
import com.editora.run.HostEnvironment;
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
    public void editInEditor(
            Path file, java.util.function.Function<String, @Nullable String> edit, Consumer<Boolean> done) {
        mc.fileWorkflows.openThen(file, () -> {
            EditorBuffer buffer = mc.openBufferFor(file);
            String text = buffer == null ? null : buffer.getArea().getText();
            String out = text == null ? null : edit.apply(text);
            if (buffer == null || text == null || out == null) {
                done.accept(false);
                return;
            }
            // Only the changed span is replaced: one undo step, and the rest of the file keeps its marks.
            Span s = changedSpan(text, out);
            var area = buffer.getArea();
            area.replaceText(s.start(), s.oldEnd(), s.replacement());
            area.moveTo(s.start());
            area.requestFollowCaret();
            done.accept(true);
        });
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

    @Override
    public @Nullable RunConfiguration springBootRunConfig() {
        return mc.runConfigurations.springBootConfig();
    }

    @Override
    public Supplier<Map<String, String>> springBootEnvironment() {
        return environmentFor(mc.runConfigurations.springBootConfig(), mc.windowProjectRoot(), name -> {
            Deployment d = mc.config.getWorkspaceState().deployment(name);
            return d == null || !d.complete() ? null : mc.remoteCoordinator.liveHostRoot(d.connection());
        });
    }

    /**
     * Where the environment of {@code cfg}'s app comes from: a deployed configuration's host, read on the
     * connection {@code liveHost} has open for its deployment (none while there is none: never this machine's); else
     * the host a remote project at {@code root} runs on; else this machine. Chooses only; reading is the supplier's.
     */
    static Supplier<Map<String, String>> environmentFor(
            @Nullable RunConfiguration cfg, @Nullable Path root, Function<String, @Nullable Path> liveHost) {
        if (cfg != null && cfg.isDeployed()) {
            Path host = liveHost.apply(cfg.deployment());
            return host == null ? Map::of : () -> HostEnvironment.read(host);
        }
        if (root != null && !ExecTargets.runsHere(root)) {
            return () -> HostEnvironment.read(root);
        }
        return System::getenv;
    }

    @Override
    public void runSpringBootApp() {
        mc.runConfigurations.runSpringBootApp(mc.runCoordinator::runConfig);
    }

    /** The part of a text that changed: {@code [start, oldEnd)} of the old text becomes {@code replacement}. */
    record Span(int start, int oldEnd, String replacement) {}

    /** The smallest span that turns {@code text} into {@code out}: their common start and end are kept. Pure. */
    static Span changedSpan(String text, String out) {
        int start = 0;
        int max = Math.min(text.length(), out.length());
        while (start < max && text.charAt(start) == out.charAt(start)) {
            start++;
        }
        int oldEnd = text.length();
        int newEnd = out.length();
        while (oldEnd > start && newEnd > start && text.charAt(oldEnd - 1) == out.charAt(newEnd - 1)) {
            oldEnd--;
            newEnd--;
        }
        return new Span(start, oldEnd, out.substring(start, newEnd));
    }
}
