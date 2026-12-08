package com.editora.ui;

import java.nio.file.Path;
import java.util.function.Consumer;

import com.editora.editor.EditorBuffer;
import com.editora.github.Forge;
import org.jspecify.annotations.Nullable;

/**
 * What {@link AiCoordinator} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class AiOpsHost implements AiCoordinator.Ops {

    private final MainController mc;

    AiOpsHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public @Nullable Path repoRoot() {
        return mc.git.repoRoot();
    }

    @Override
    public void stagedDiff(Path root, Consumer<String> onResult) {
        mc.git.service().stagedDiff(root, onResult);
    }

    @Override
    public void setCommitMessage(String message) {
        mc.gitPanel().setCommitMessage(message);
    }

    @Override
    public void openCommitWindow() {
        mc.toolWindows.open(mc.commitToolWindow, true);
        mc.gitPanel().focusCommitMessage();
    }

    @Override
    public void openTab(EditorBuffer buffer) {
        mc.addBuffer(buffer, true);
    }

    @Override
    public void closeTab(EditorBuffer buffer) {
        var tab = mc.tabFor(buffer);
        if (tab != null) {
            mc.closeTab(tab);
        }
    }

    @Override
    public void setCommitAiAvailable(boolean available) {
        mc.gitAiAvailable = available; // a panel not built yet shows it when it is
        if (mc.gitPanel != null) {
            mc.gitPanel.setAiAvailable(available);
        }
    }

    @Override
    public void branchDiff(Path root, String base, Consumer<@Nullable String> onResult) {
        mc.git.service().branchDiff(root, base, onResult);
    }

    @Override
    public boolean canRenameSymbol() {
        return mc.lspCoordinator.canRename();
    }

    @Override
    public void renameSymbol(String suggested) {
        mc.lspCoordinator.rename(suggested);
    }

    @Override
    public void findWithRegex(String pattern) {
        if (mc.findBar != null) {
            mc.findBar.showWith(pattern, true);
        }
    }

    @Override
    public boolean typeInTerminal(String command) {
        return mc.terminalCoordinator.typeCommand(command);
    }

    @Override
    public void createPrWithAi() {
        mc.forge(AiCoordinator.prForge(
                        Forge.GITHUB.enabled(mc.config.getSettings()), Forge.GITLAB.enabled(mc.config.getSettings())))
                .createPr(true);
    }

    @Override
    public void setToolAiAvailable(boolean available) {
        if (mc.findBar != null) {
            mc.findBar.setAiRegexAction(() -> mc.registry.run("ai.regexFromDescription"));
            mc.findBar.setAiAvailable(available);
        }
        mc.terminalCoordinator.setAiCommandAction(
                available ? () -> mc.registry.run("ai.shellCommandFromDescription") : null);
        mc.lspCoordinator.setAiFixAction(available ? () -> mc.registry.run("ai.fixSelection") : null);
    }
}
