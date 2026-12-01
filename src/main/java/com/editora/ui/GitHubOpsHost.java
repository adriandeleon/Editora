package com.editora.ui;

import javafx.scene.control.Tab;

import com.editora.build.OutputStyle;
import com.editora.command.KeymapManager;
import com.editora.editor.TabContent;
import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import org.jspecify.annotations.Nullable;

/**
 * What {@link GitHubCoordinator} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class GitHubOpsHost implements GitHubCoordinator.WindowOps {

    private final MainController mc;

    /** Which forge's coordinator this serves: its tool window, its status-bar checks, its CI log tab owner. */
    private final Forge forge;

    GitHubOpsHost(MainController mc) {
        this(mc, Forge.GITHUB);
    }

    GitHubOpsHost(MainController mc, Forge forge) {
        this.mc = mc;
        this.forge = forge;
    }

    private @Nullable ToolWindow window() {
        return mc.forgeToolWindow(forge);
    }

    @Override
    public com.editora.config.SharedConfig sharedConfig() {
        return mc.config.shared();
    }

    @Override
    public void reloadAllFromDiskSilently() {
        mc.reloadAllFromDiskSilently();
    }

    @Override
    public void checkExternalChanges() {
        mc.fileWorkflows.checkExternalChanges();
    }

    @Override
    public KeymapManager keymap() {
        return mc.keymap;
    }

    @Override
    public void setGitHubWindowAvailable(boolean available) {
        // Repo-scoped (not buffer-scoped): the GitHub window lists the repo's PRs/issues, so it stays
        // available across tab switches (incl. the Welcome tab) as long as the project is a GitHub
        // repo with open activity — unlike the Commit/Git Log windows, which act on the active file.
        ToolWindow w = window();
        if (w != null) {
            mc.toolWindows.setAvailable(w, available);
        }
    }

    @Override
    public void enableGitHubWindowByDefault() {
        ToolWindow w = window();
        if (w != null) {
            mc.toolWindows.setVisibleIfUnset(w, true);
        }
    }

    @Override
    public void toggleGitHubWindow() {
        ToolWindow w = window();
        if (w != null) {
            mc.toolWindows.toggle(w);
        }
    }

    @Override
    public void setStatusBarChecks(ChecksParser.@Nullable ChecksSummary summary) {
        mc.statusBar.setForgeChecks(forge, mc.forge(forge).checksPrNumber(), summary);
    }

    @Override
    public void addReviewTab(TabContent pane) {
        if (pane instanceof PrReviewPane p) {
            p.setFontScale(mc.config.getSettings().getFontZoom());
        }
        mc.addContentTab(pane, true);
    }

    @Override
    public boolean selectTabOf(TabContent pane) {
        for (Tab t : mc.editorArea.tabs()) {
            if (t.getUserData() == pane) {
                TabFocus.select(mc.editorArea, t);
                return true;
            }
        }
        return false;
    }

    @Override
    public void reloadGitHubPanel() {
        mc.gitWindows.reloadForgePanel(forge);
    }

    // The Output console is owner-routed, so passing the GitHub coordinator as the owner
    // gives CI logs their own persistent "CI" tab beside the Maven/npm build tabs.
    @Override
    public void ciLogStarted(String header, Runnable onStop) {
        mc.refreshBuildOutputAvailability(); // a repo with no build tool still gets the CI tab
        mc.toolWindows.open(mc.buildOutputToolWindow);
        mc.buildOutputPanel.started(mc.forge(forge), forge.tr("github.ci.tab"), header, OutputStyle.ci(), onStop);
    }

    @Override
    public void ciLogAppend(String line) {
        mc.buildOutputPanel.appendOutput(mc.forge(forge), line, false);
    }

    @Override
    public void ciLogFinished() {
        mc.buildOutputPanel.finished(mc.forge(forge), 0);
    }

    @Override
    public void ciLogFailed(String message) {
        mc.buildOutputPanel.failed(mc.forge(forge), message);
    }
}
