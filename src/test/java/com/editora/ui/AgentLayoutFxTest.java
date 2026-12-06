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
}
