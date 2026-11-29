package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import javafx.scene.control.Tab;

import com.editora.editor.EditorBuffer;
import com.editora.perf.OffFx;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * What {@link TerminalCoordinator} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class TerminalOpsHost implements TerminalCoordinator.Ops {

    @Override
    public java.util.Map<String, String> terminalEnvironment() {
        return mc.mcpSupport.terminalEnvironment();
    }

    private final MainController mc;

    TerminalOpsHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public java.nio.file.@Nullable Path workingDirectory() {
        Path root = mc.windowProjectRoot();
        if (root != null) {
            return root; // a remote project's root: its terminals run on the host
        }
        EditorBuffer b = mc.activeBuffer();
        Path file = b == null ? null : b.getPath();
        return file != null && Vfs.isLocal(file) ? file.toAbsolutePath().getParent() : null;
    }

    @Override
    public boolean isToolWindowOpen() {
        return mc.terminalToolWindow != null && mc.toolWindows.isOpen(mc.terminalToolWindow);
    }

    @Override
    public void showToolWindow() {
        mc.toolWindows.open(mc.terminalToolWindow);
    }

    @Override
    public void hideToolWindow() {
        mc.toolWindows.close(mc.terminalToolWindow);
    }

    @Override
    public void focusEditor() {
        mc.toolWindows.focusEditor();
    }

    @Override
    public Path configDir() {
        return mc.config.getConfigDir();
    }

    @Override
    public void openLink(Path file, int line, int column) {
        // Folder or file: looked at off the FX thread (PERF-01, Pauta 6.2.0).
        OffFx.then("TerminalOpsHost.openLink", () -> Files.isDirectory(file), folder -> {
            if (Boolean.TRUE.equals(folder.value())) {
                mc.openAndNavigate(file, -1); // reveals it in the Project tree
            } else {
                mc.openAndGoto(file, Math.max(0, line - 1), Math.max(0, column - 1));
            }
        });
    }

    @Override
    public void openEditorTab(TerminalEditorTab terminal) {
        mc.openTerminalEditorTab(terminal);
    }

    @Override
    public void closeEditorTab(Tab tab) {
        mc.editorArea.remove(tab);
    }

    @Override
    public @Nullable TerminalEditorTab selectedEditorTerminal() {
        Tab tab = mc.editorArea.selectedTab();
        return tab != null && tab.getUserData() instanceof TerminalEditorTab terminal ? terminal : null;
    }
}
