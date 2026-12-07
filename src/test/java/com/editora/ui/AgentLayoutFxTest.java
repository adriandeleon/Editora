package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import com.editora.config.ConfigManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * View: Agent Layout — a per-window mode: the chat takes the window, the toolbar and the tool stripes go, and a file
 * or a tool window shown from the chat comes beside it without leaving the mode.
 */
@Tag("fx")
class AgentLayoutFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static void agentOn(FxWindowFixture fx) throws Exception {
        FxTestSupport.runOnFx(() -> {
            ConfigManager config = FxTestSupport.field(fx.controller, "config");
            config.getSettings().setAiEnabled(true);
            config.getSettings().setAgentSupport(true);
            fx.controller.applyAgentSupport();
        });
    }

    @Test
    void theLayoutGivesTheChatTheWindowWithoutTheToolbar() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            agentOn(fx);
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                assertFalse(mc.agentLayoutOn());
                assertTrue(mc.toolBar.isVisible());
                mc.toggleAgentLayout();
                assertTrue(mc.agentLayoutOn());
                assertTrue(mc.agentLayout.chatOnly(), "the chat is alone in the window");
                assertTrue(mc.config.getWorkspaceState().isAgentLayout(), "saved with the project");
                assertFalse(mc.toolBar.isVisible(), "no toolbar in the agent layout");
                assertTrue(mc.agentCoordinator.panel().layoutOn());

                mc.toggleAgentLayout();
                assertFalse(mc.agentLayoutOn(), "run again, it hands the room back");
                assertTrue(mc.toolBar.isVisible());
                assertFalse(mc.config.getWorkspaceState().isAgentLayout());
                assertFalse(mc.agentCoordinator.panel().layoutOn());
            });
        }
    }

    /**
     * Regression (docs/harness-view-review-2026-12-06.md, G1): a file shown from the chat used to un-maximize the
     * chat and with it end the layout, with no way back. It comes beside the chat now, and the layout stays.
     */
    @Test
    void aShownFileComesBesideTheChatAndTheLayoutStays() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            agentOn(fx);
            Path file = Files.writeString(dir.resolve("A.txt"), "a\n");
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                mc.toggleAgentLayout();
                new AgentOpsHost(mc).openPath(file); // a tool card's file link
            });
            async.awaitFx();
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                assertTrue(mc.agentLayoutOn(), "the layout stays on");
                assertFalse(mc.agentLayout.chatOnly(), "the editor is beside the chat");
                assertTrue(mc.toolWindows.isOpen(mc.agentToolWindow), "the chat stays open");
                assertFalse(mc.toolBar.isVisible());
                assertTrue(mc.agentCoordinator.panel().backToChatShown(), "the way back shows");

                mc.agentLayout.backToChat();
                assertTrue(mc.agentLayout.chatOnly(), "back to the chat alone");
                assertFalse(mc.agentCoordinator.panel().backToChatShown());
            });
        }
    }

    @Test
    void aWorkspaceLinkOpensItsWindowBesideTheChat() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            agentOn(fx);
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                mc.toggleAgentLayout();
                assertTrue(
                        mc.agentLayout.workspaceLinks().stream().anyMatch(l -> l.id().equals("terminal")),
                        "the Terminal is a link: " + mc.agentLayout.workspaceLinks());
                mc.agentLayout.openBeside(mc.terminalToolWindow);
                assertTrue(mc.toolWindows.isOpen(mc.terminalToolWindow));
                assertTrue(mc.toolWindows.isOpen(mc.agentToolWindow), "the chat stays");
                assertTrue(mc.agentLayoutOn());
                assertFalse(mc.agentLayout.chatOnly());

                mc.agentLayout.focusChat(); // agent.focusChat: the chat alone, its prompt has the keyboard
                assertTrue(mc.agentLayout.chatOnly());
                assertFalse(mc.toolWindows.isOpen(mc.terminalToolWindow));
            });
        }
    }

    /**
     * Regression (found running the real app): a window resized after the chat took it (a window manager maximizing a
     * window opened with --agent) left the chat at its old width; leaving the layout in the same pulse as the chrome
     * came back left the chat as wide as the window.
     */
    @Test
    void theChatFillsAResizedWindowAndGivesTheRoomBackWhenTheLayoutEnds() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            agentOn(fx);
            MainController mc = fx.controller;
            FxTestSupport.runOnFx(() -> {
                mc.stage.setWidth(900);
                mc.stage.setHeight(700);
            });
            PulseChecks.pulses(3);
            FxTestSupport.runOnFx(mc::toggleAgentLayout);
            PulseChecks.pulses(3);
            FxTestSupport.runOnFx(() -> mc.stage.setWidth(1500));
            PulseChecks.pulses(4);
            double chat =
                    FxTestSupport.callOnFx(() -> mc.agentCoordinator.panel().getWidth());
            double window = FxTestSupport.callOnFx(() -> mc.stage.getScene().getWidth());
            assertTrue(chat > window * 0.9, "the chat fills the resized window: " + chat + " of " + window);

            FxTestSupport.runOnFx(mc::toggleAgentLayout);
            PulseChecks.pulses(4);
            double docked =
                    FxTestSupport.callOnFx(() -> mc.agentCoordinator.panel().getWidth());
            assertTrue(docked < window * 0.75, "the editor has its room back: " + docked + " of " + window);
        }
    }

    /**
     * Item 2 of docs/harness-ui-comparison-2026-12-06.md: a window's agent that asks you something, or ends its turn,
     * while you are in another window posts a desktop notification named after the window's folder; the setting
     * turns it off, and a focused window posts none.
     */
    @Test
    void anAgentThatNeedsYouInAWindowYouAreNotUsingPostsANotification() throws Exception {
        var posted = new java.util.ArrayList<String>();
        var before = AgentOpsHost.poster;
        AgentOpsHost.poster = (title, body) -> posted.add(title + " | " + body);
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            FxTestSupport.runOnFx(() -> {
                AgentOpsHost host = new AgentOpsHost(fx.controller);
                host.notifyIfAway(AgentActivity.State.WORKING, false);
                host.notifyIfAway(AgentActivity.State.NEEDS_YOU, false);
                host.notifyIfAway(AgentActivity.State.WORKING, false);
                host.notifyIfAway(null, false);
                assertEquals(
                        java.util.List.of(
                                tr("agent.notify.titleNoProject") + " | " + tr("agent.notify.needsYou"),
                                tr("agent.notify.titleNoProject") + " | " + tr("agent.notify.done")),
                        posted);

                host.notifyIfAway(AgentActivity.State.NEEDS_YOU, true);
                host.notifyIfAway(null, true);
                assertEquals(2, posted.size(), "the window has the focus: nothing posted");

                fx.controller.config.getSettings().setAgentNotify(false);
                host.notifyIfAway(AgentActivity.State.NEEDS_YOU, false);
                assertEquals(2, posted.size(), "the setting is off");
            });
        } finally {
            AgentOpsHost.poster = before;
        }
    }

    @Test
    void closingTheChatLeavesTheLayout() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            agentOn(fx);
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                mc.toggleAgentLayout();
                mc.toolWindows.close(mc.agentToolWindow);
                assertFalse(mc.agentLayoutOn());
                assertFalse(mc.config.getWorkspaceState().isAgentLayout());
                assertTrue(mc.toolBar.isVisible(), "the toolbar is back");
            });
        }
    }

    @Test
    void zenAndTheAgentLayoutTakeTurns() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            agentOn(fx);
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                mc.toggleAgentLayout();
                mc.viewModes.setZenMode(true);
                assertFalse(mc.agentLayoutOn(), "Zen ends the agent layout");
                mc.toggleAgentLayout();
                assertTrue(mc.agentLayoutOn());
                assertFalse(mc.chrome.zenActive(), "and the agent layout ends Zen");
            });
        }
    }

    @Test
    void aWindowSavedInTheLayoutOpensWithTheChatAlone() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            FxTestSupport.runOnFx(() -> fx.controller.config.getWorkspaceState().setAgentLayout(true));
            agentOn(fx); // applyAgentSupport reconciles the saved layout
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                assertTrue(mc.agentLayoutOn());
                assertTrue(mc.agentLayout.chatOnly());
                assertFalse(mc.toolBar.isVisible());
            });
        }
    }

    @Test
    void withTheAgentOffTheLayoutSaysSoAndASavedOneIsDropped() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            FxTestSupport.runOnFx(() -> {
                fx.controller.toggleAgentLayout();
                assertFalse(fx.controller.agentLayoutOn());
            });
            assertEquals(tr("status.agentLayout.agentOff"), SaveDecisionsFxTest.echo(fx));
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                mc.config.getWorkspaceState().setAgentLayout(true);
                mc.applyAgentSupport(); // the agent is off: the saved layout cannot hold
                assertFalse(mc.config.getWorkspaceState().isAgentLayout());
                assertTrue(mc.toolBar.isVisible());
            });
        }
    }

    /**
     * Opened and maximized in one step, the chat really takes the window: the deferred divider settings of the open
     * (its remembered size, the fit to its content) used to land after the maximize and undo it, leaving the chat a
     * narrow panel while the status bar said it had the window.
     */
    @Test
    void theChatReallyTakesTheWindowOnceTheLayoutSettles() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            agentOn(fx);
            FxTestSupport.runOnFx(() -> fx.controller.toggleAgentLayout());
            // The open's deferred divider settings run on the pulses after it: wait for pulses, not for the queue
            // (four empty runLater round trips can all finish before a pulse on a loaded machine, as in a full run).
            PulseChecks.pulses(4);
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                mc.stage.getScene().getRoot().applyCss();
                mc.stage.getScene().getRoot().layout();
                double chat = mc.agentCoordinator.panel().getWidth();
                double window = mc.stage.getScene().getWidth();
                org.junit.jupiter.api.Assertions.assertTrue(
                        chat > window * 0.85, "the chat is " + chat + " px of a " + window + " px window");
            });
            // The window made bigger while the chat has it (the OS window maximized): it still has it.
            FxTestSupport.runOnFx(() -> {
                fx.controller.stage.setWidth(fx.controller.stage.getWidth() + 440);
            });
            PulseChecks.pulses(4);
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                mc.stage.getScene().getRoot().applyCss();
                mc.stage.getScene().getRoot().layout();
                double window = mc.stage.getScene().getWidth();
                double chat = mc.agentCoordinator.panel().getWidth();
                org.junit.jupiter.api.Assertions.assertTrue(
                        chat > window * 0.85,
                        "after a resize the chat is " + chat + " px of a " + window + " px window");
                mc.revealEditorBesideAgent();
                mc.stage.getScene().getRoot().layout();
                double beside = mc.agentCoordinator.panel().getWidth();
                org.junit.jupiter.api.Assertions.assertTrue(
                        beside < window * 0.85 && beside > 50, "back beside the editor: " + beside + " px");
            });
        }
    }
}
