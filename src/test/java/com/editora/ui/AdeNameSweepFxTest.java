package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.stage.WindowEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.AdeWindowState;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * M6 audit P3 (ACC-01, Pauta 6.2.0): the accessible-name sweep reaches what a chat brings to the ADE window, not only
 * the empty window {@link AdePautaChromeFxTest} walks: the session header, each of the eight side panes with a chat
 * shown, the stripe buttons' menus, the split view's second side with its own header and composer, and the New session
 * dialog. {@link AdeTranscriptFxTest} sweeps the transcript's cards and recap.
 */
@Tag("fx")
class AdeNameSweepFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.windowManager.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private AdeController ade() {
        return fx.windowManager.ade();
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void everyControlAChatBringsToTheWindowHasAName() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        new ProcessBuilder("git", "init", "-q", "-b", "main")
                .directory(project.toFile())
                .inheritIO()
                .start()
                .waitFor();
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> ade() != null
                        && ade().isBuilt()
                        && ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        AdeSessions sessions = FxTestSupport.callOnFx(() -> (AdeSessions) ade().content());
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "#echo hi"));
            ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> {
                    SessionCatalog catalog = sessions.catalog();
                    return catalog != null
                            && catalog.find(id)
                                    .map(r -> r.status() == SessionRecord.Status.DONE)
                                    .orElse(false);
                },
                "the chat's first turn done");

        AccessibleNames names = new AccessibleNames();
        FxTestSupport.runOnFx(() -> {
            Scene scene = ade().stage().getScene();
            names.scene(scene, "the ADE window with a chat and its header");
            // The composer's mode and model chips, and their menus (docs/ade-sessions.md, "Mode and model").
            assertTrue(sessions.composer().modeChip().isVisible());
            names.rows(sessions.composer().modeChip().button.getItems(), "the mode chip's menu");
            names.rows(sessions.composer().modelChip().button.getItems(), "the model chip's menu");
            AdePanes panes = sessions.sidePanes();
            for (String pane : AdeWindowState.PANES) {
                if (!pane.equals(panes.shown())) {
                    ade().registry().run(AdeController.paneCommand(pane));
                }
                assertEquals(pane, panes.shown(), "the " + pane + " pane shows");
                names.scene(scene, "the " + pane + " pane");
                Button button = panes.button(pane);
                assertNotNull(button);
                ContextMenu menu = button.getContextMenu();
                assertNotNull(menu, "the " + pane + " stripe button's menu");
                menu.getOnShowing().handle(new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
                names.rows(menu.getItems(), "the " + pane + " stripe button's menu");
            }
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertTrue(sessions.splitOpen());
            names.scene(scene, "the split view, its second side empty");
            assertTrue(sessions.list().select(id));
            names.scene(scene, "the split view, the chat on its second side");
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);

            Dialog<Void> dialog = Dialogs.styled(new Dialog<>());
            dialog.getDialogPane().getButtonTypes().addAll(Dialogs.cancel());
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(project),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                    () -> null);
            dialog.getDialogPane().setContent(form.grid);
            dialog.show();
            try {
                names.scene(dialog.getDialogPane().getScene(), "the New session dialog");
            } finally {
                dialog.close();
            }
        });
        assertTrue(names.scenes >= AdeWindowState.PANES.size() + 3, "every view was walked: " + names.scenes);
        assertEquals(Map.of(), names.unnamed(), "every control has an accessible name (ACC-01)");
    }
}
