package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.editora.config.WorkspaceState;
import com.editora.test.TestCounts;
import com.editora.test.TestRun;
import com.editora.text.LspDiagnostic;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * View: Agent Layout, for one window: the AI Agent's chat holds the window, and files and tool windows open beside
 * it when they are asked for. It is a per-window mode saved with the project, like Zen: it hides the toolbar and the
 * tool stripes (the menu bar, the tab bar and the status bar stay), and the chat's tool window shows without its
 * header, the chat having its own. Inside the mode the chat is either alone ({@link #chatOnly()}, the AI Agent tool
 * window maximized and nothing else open) or has a file or a tool window beside it; {@link #backToChat()} returns to
 * the chat alone.
 *
 * <p>It lived in {@code MainController} as "the AI Agent tool window is maximized", which a file shown for the user
 * undid: the window fell back to the normal layout with no way back (docs/harness-view-review-2026-12-06.md, G1).
 */
final class AgentLayout {

    private final MainController mc;

    /** Set while this class itself closes tool windows, so the chat closing then is not read as the user's. */
    private boolean changing;

    AgentLayout(MainController mc) {
        this.mc = mc;
    }

    private WorkspaceState ws() {
        return mc.config.getWorkspaceState();
    }

    /** Whether the agent layout is on in this window. */
    boolean on() {
        return mc.agentToolWindow != null && mc.chrome.agentLayoutActive();
    }

    /** Whether the chat is alone in the window: the agent layout is on and nothing is open beside the chat. */
    boolean chatOnly() {
        ToolWindow chat = mc.agentToolWindow;
        return on()
                && mc.toolWindows.isMaximized(chat)
                && mc.toolWindows.getOpenToolWindows().stream().allMatch(tw -> tw == chat);
    }

    /** {@code view.agentLayout}: turns the agent layout on, or off. */
    void toggle() {
        set(!on());
    }

    /** Turns the agent layout on or off; says why when the AI Agent cannot have it. FX thread. */
    void set(boolean on) {
        ToolWindow chat = mc.agentToolWindow;
        if (on) {
            if (chat == null || !mc.agentCoordinator.isEnabled()) {
                mc.setStatus(tr("status.agentLayout.agentOff"));
                return;
            }
            if (mc.agentCoordinator.isDetached()) {
                mc.setStatus(tr("status.agentLayout.detached"));
                return;
            }
            // The focus modes and the agent layout each shape the whole window: one at a time.
            if (mc.chrome.zenActive()) {
                mc.viewModes.setZenMode(false);
            }
            if (mc.chrome.expertActive()) {
                mc.viewModes.setExpertMode(false);
            }
            ws().setAgentLayout(true);
            watchTabs();
            // The chrome first: hiding the toolbar and the stripes relays the window out, and a chat maximized before
            // that relayout could be left narrow.
            apply();
            mc.toolWindows.open(chat, true);
            showChatAlone();
            refreshPanel();
            mc.setStatus(tr("status.agentLayout.on"));
        } else {
            boolean was = ws().isAgentLayout();
            ws().setAgentLayout(false);
            if (chat != null) {
                mc.toolWindows.setMaximized(chat, false);
            }
            apply();
            if (chat != null && was) {
                // The chrome coming back relays the window out in the same pulse, which can leave the split where the
                // maximized chat had it: once laid out, the docked chat gets its own width back.
                afterLayout(() -> {
                    if (!on() && mc.toolWindows.isOpen(chat)) {
                        mc.toolWindows.reassertDocked(chat);
                    }
                });
            }
            if (was) {
                mc.setStatus(tr("status.agentLayout.off"));
            }
        }
        mc.requestSave();
    }

    /**
     * Brings the chat back alone: what was open beside it closes (a tool window reopens where it was from its link)
     * and the chat takes the window again. Turns the layout on when it is off. FX thread.
     */
    void backToChat() {
        if (!on()) {
            set(true);
            return;
        }
        showChatAlone();
        apply();
        mc.agentCoordinator.panel().focusFirstItem();
    }

    /** {@code agent.focusChat}: the chat's prompt has the keyboard; in the agent layout the chat is alone again. */
    void focusChat() {
        ToolWindow chat = mc.agentToolWindow;
        if (chat == null || !mc.agentCoordinator.isEnabled()) {
            mc.setStatus(tr("status.agentLayout.agentOff"));
            return;
        }
        if (on()) {
            backToChat();
            return;
        }
        if (mc.agentCoordinator.isDetached()) {
            mc.agentCoordinator.toggleToolWindow(); // brings its own window to the front
            return;
        }
        mc.toolWindows.open(chat, true);
        mc.agentCoordinator.panel().focusFirstItem();
    }

    private void showChatAlone() {
        ToolWindow chat = mc.agentToolWindow;
        if (chat == null) {
            return;
        }
        changing = true;
        try {
            for (ToolWindow tw : List.copyOf(mc.toolWindows.getOpenToolWindows())) {
                if (tw != chat && !mc.toolWindows.isFloating(tw)) {
                    mc.toolWindows.close(tw);
                }
            }
        } finally {
            changing = false;
        }
        mc.toolWindows.setMaximized(chat, true);
        watchSize();
        // A relayout in the same pulse (the chrome hiding, the window resizing) can leave the chat narrow: once the
        // pulse has laid the window out, the split is pushed to its ends again.
        afterLayout(() -> {
            if (on()) {
                mc.toolWindows.reassertMaximized(chat);
            }
        });
    }

    private boolean watchingSize;

    /**
     * From the first time the chat is alone: a window resized while it is (a window manager maximizing a window
     * opened with {@code --agent}, the user dragging its edge) pushes the chat's split to its ends again once laid
     * out, or the chat stays at the width it had and the editor shows beside it.
     */
    private void watchSize() {
        if (watchingSize || mc.stage == null) {
            return;
        }
        watchingSize = true;
        javafx.beans.value.ChangeListener<Number> resized = (obs, was, now) -> {
            if (mc.toolWindows.isMaximized(mc.agentToolWindow) && on()) {
                afterLayout(() -> mc.toolWindows.reassertMaximized(mc.agentToolWindow));
            }
        };
        mc.stage.widthProperty().addListener(resized);
        mc.stage.heightProperty().addListener(resized);
    }

    /** Runs {@code r} once, after the next layout pass of this window's scene (at once when it has none). */
    private void afterLayout(Runnable r) {
        javafx.scene.Scene scene = mc.stage == null ? null : mc.stage.getScene();
        if (scene == null) {
            r.run();
            return;
        }
        Runnable[] once = new Runnable[1];
        once[0] = () -> {
            scene.removePostLayoutPulseListener(once[0]);
            r.run();
        };
        scene.addPostLayoutPulseListener(once[0]);
        javafx.application.Platform.requestNextPulse();
    }

    /**
     * A file is being shown for the user (the agent showed one, a tool card or Review opened one): in the agent layout
     * the editor comes beside the chat, without the Welcome tab. A no-op otherwise. FX thread.
     */
    void revealEditor() {
        if (!on()) {
            return;
        }
        if (mc.toolWindows.isMaximized(mc.agentToolWindow)) {
            mc.toolWindows.setMaximized(mc.agentToolWindow, false);
        }
        closeWelcome();
        refreshPanel();
    }

    private boolean watchingTabs;

    /**
     * From the first time the layout is on: a file selected in the agent layout sends the Welcome tab away (a file the
     * agent shows is often opened after {@link #revealEditor}, its text read off the FX thread).
     */
    private void watchTabs() {
        if (watchingTabs) {
            return;
        }
        watchingTabs = true;
        // The Workspace counts follow the problems as the language servers report them (paced like the Problems
        // window's own rebuilds), and the turn's end (what it changed, the tests it ran).
        mc.lspCoordinator.setAfterProblemsShown(() -> {
            if (on()) {
                refreshPanel();
            }
        });
        mc.editorArea.addSelectionListener((obs, was, now) -> {
            if (now != null && now != mc.welcomeTab && mc.welcomeTab != null && on()) {
                javafx.application.Platform.runLater(this::closeWelcome); // not while the tabs are changing
            }
        });
    }

    /** The Welcome page is not what the agent showed: in the agent layout it makes way for the file. */
    private void closeWelcome() {
        if (mc.welcomeTab != null && mc.editorArea.contains(mc.welcomeTab) && mc.editorArea.size() > 1) {
            mc.editorArea.remove(mc.welcomeTab);
            mc.welcomeTab = null;
        }
    }

    /**
     * Opens {@code tw} beside the chat (a Workspace link): a window on the chat's side shares it, any other opens on
     * its own side. Outside the agent layout it simply opens. FX thread.
     */
    void openBeside(@Nullable ToolWindow tw) {
        ToolWindow chat = mc.agentToolWindow;
        if (tw == null) {
            return;
        }
        if (!on() || chat == null) {
            mc.toolWindows.open(tw, true);
            refreshPanel();
            return;
        }
        if (mc.toolWindows.isOpen(tw)) {
            mc.toolWindows.open(tw, true); // already beside the chat: it gets the keyboard
            return;
        }
        if (mc.toolWindows.isMaximized(chat)) {
            mc.toolWindows.setMaximized(chat, false);
        }
        if (mc.toolWindows.sideOf(tw) == mc.toolWindows.sideOf(chat)) {
            mc.toolWindows.openInSplit(tw); // the chat stays; the window shares its side
        } else {
            mc.toolWindows.open(tw, true);
        }
        refreshPanel();
    }

    /**
     * A tool window opened or closed. The chat closing (its window replaced, closed or popped out) leaves the agent
     * layout; anything else only changes whether the chat is alone.
     */
    void toolWindowChanged(ToolWindow tw, boolean opened) {
        if (tw == mc.agentToolWindow && !opened && !changing && ws().isAgentLayout()) {
            ws().setAgentLayout(false);
            apply();
            mc.requestSave();
            return;
        }
        if (on()) {
            refreshPanel();
        }
    }

    /**
     * Brings the layout in line with the AI Agent: off when the agent is off or popped out, and the chat open when the
     * saved layout is on (a window restored with it). FX thread.
     */
    void reconcile() {
        ToolWindow chat = mc.agentToolWindow;
        if (ws().isAgentLayout()) {
            boolean usable = chat != null && mc.agentCoordinator.isEnabled() && !mc.agentCoordinator.isDetached();
            if (!usable) {
                ws().setAgentLayout(false);
                mc.requestSave();
            } else {
                watchTabs();
                if (!mc.toolWindows.isOpen(chat)) {
                    mc.toolWindows.open(chat, false);
                    showChatAlone();
                }
            }
        }
        apply();
    }

    /** Applies the layout's chrome, the chat's header and the panel's state. */
    void apply() {
        mc.chrome.applyChromeVisibility();
        ToolWindow chat = mc.agentToolWindow;
        if (chat != null) {
            mc.toolWindows.setHeaderShown(chat, !on());
        }
        refreshPanel();
    }

    /** Tells the chat panel how the window holds it, and what the Workspace links count now. */
    void refreshPanel() {
        if (mc.agentToolWindow == null || !mc.agentCoordinator.isEnabled()) {
            if (mc.statusBar != null) {
                mc.statusBar.setAgentLayoutLine(null);
            }
            return;
        }
        AgentPanel panel = mc.agentCoordinator.panelIfBuilt();
        if (panel == null) {
            mc.statusBar.setAgentLayoutLine(null);
            return; // built when its window first opens, which comes back here
        }
        panel.setOnLayoutSummary(mc.statusBar::setAgentLayoutLine);
        panel.setOnBackToChat(this::backToChat);
        panel.setOnTurnEnded(() -> {
            if (on()) {
                refreshPanel();
            }
        });
        panel.setLayoutState(on(), chatOnly());
        panel.setWorkspaceLinks(workspaceLinks());
    }

    /**
     * The Workspace links of the chat's left column: the tool windows an agent's work leads to, each with what it
     * holds now (counted from the state the windows already keep; nothing new is watched). A window this project
     * does not have is left out.
     */
    List<AgentPanel.WorkspaceLink> workspaceLinks() {
        List<AgentPanel.WorkspaceLink> links = new ArrayList<>();
        add(links, mc.projectToolWindow, "");
        add(links, mc.commitToolWindow, changesCount());
        add(links, mc.terminalToolWindow, "");
        add(links, mc.testResultsToolWindow, testsText());
        add(links, mc.problemsToolWindow, problemsCount());
        add(links, mc.debugToolWindow, "");
        return links;
    }

    /** Adds {@code tw}'s link, named as its stripe button and header name it, when this window has it. */
    private void add(List<AgentPanel.WorkspaceLink> links, @Nullable ToolWindow tw, String count) {
        if (tw != null && mc.toolWindows.isAvailable(tw)) {
            links.add(new AgentPanel.WorkspaceLink(tw.getId(), tw.getTitle(), count, () -> openBeside(tw)));
        }
    }

    private String changesCount() {
        var status = mc.git.status();
        return status.isRepo() ? Integer.toString(status.files().size()) : "";
    }

    private String problemsCount() {
        if (!mc.lspEnabled()) {
            return "";
        }
        return Integer.toString(problems(mc.lspCoordinator.problems()));
    }

    /** Pure: how many diagnostics {@code byFile} holds. */
    static int problems(Map<Path, List<LspDiagnostic>> byFile) {
        int n = 0;
        for (List<LspDiagnostic> l : byFile.values()) {
            n += l.size();
        }
        return n;
    }

    private String testsText() {
        TestRun run = mc.testRunCoordinator.lastRun();
        return run == null ? "" : testsText(run.counts());
    }

    /** Pure: the Tests link's count, "6 ✓" when all passed, "2 ✗" when some failed, "…" while running. */
    static String testsText(TestCounts c) {
        if (c.running() > 0) {
            return "…";
        }
        int bad = c.failed() + c.errored();
        if (bad > 0) {
            return bad + " ✗";
        }
        return c.passed() > 0 ? c.passed() + " ✓" : "";
    }
}
