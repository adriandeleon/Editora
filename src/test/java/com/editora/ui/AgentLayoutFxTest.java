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

/** View: Agent Layout — the chat takes the window; a file shown for the user brings the editor back beside it. */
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
    void theLayoutGivesTheChatTheWindowAndAShownFileComesBackBesideIt() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            agentOn(fx);
            Path file = Files.writeString(dir.resolve("A.txt"), "a\n");
            FxTestSupport.runOnFx(() -> {
                MainController mc = fx.controller;
                assertFalse(mc.agentLayoutOn());
                mc.toggleAgentLayout();
                assertTrue(mc.toolWindows.isOpen(mc.agentToolWindow), "the chat is open");
                assertTrue(mc.agentLayoutOn(), "and holds the window");

                new AgentOpsHost(mc).openPath(file); // a tool card's file link
                assertFalse(mc.agentLayoutOn(), "the editor came back beside the chat");
                assertTrue(mc.toolWindows.isOpen(mc.agentToolWindow), "the chat stays open");

                mc.toggleAgentLayout();
                assertTrue(mc.agentLayoutOn());
                mc.toggleAgentLayout();
                assertFalse(mc.agentLayoutOn(), "run again, it hands the room back");
            });
        }
    }

    @Test
    void withTheAgentOffTheLayoutSaysSo() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            FxTestSupport.runOnFx(() -> {
                fx.controller.toggleAgentLayout();
                assertFalse(fx.controller.agentLayoutOn());
            });
            assertEquals(tr("status.agentLayout.agentOff"), SaveDecisionsFxTest.echo(fx));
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
            for (int i = 0; i < 4; i++) {
                FxTestSupport.drainFx(); // the open's deferred divider settings run on the pulses after it
            }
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
            for (int i = 0; i < 4; i++) {
                FxTestSupport.drainFx();
            }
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
