package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.Region;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.AdeWindowState;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The side panes in the ADE window (docs/ade-side-panes.md): the {@code tool.ade*} commands show and hide them and
 * the choice is kept in {@code ade-state.json}; the Window menu lists them; the region cycle reaches them; and the pane
 * on screen follows the chat the sidebar shows.
 */
@Tag("fx")
class AdeSidePanesFxTest {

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

    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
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
                () -> onFx(() -> {
                    AdeController ade = fx.windowManager.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.windowManager.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private AdeController ade() {
        return fx.windowManager.ade();
    }

    private @Nullable Node focusOwner() {
        return ade().stage().getScene().getFocusOwner();
    }

    private static boolean inside(Region region, @Nullable Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == region) {
                return true;
            }
        }
        return false;
    }

    @Test
    void thePaneCommandsShowAndHideAPaneAndTheChoiceIsKept() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            AdeController ade = ade();
            assertEquals("diff", ade.paneShown(), "the default pane");
            assertEquals("diff", sessions.sidePanes().shown());
            for (String pane : AdeWindowState.PANES) {
                assertTrue(ade.registry().get(AdeController.paneCommand(pane)).isPresent(), pane);
            }
            assertEquals("tool.adeRunTest", AdeController.paneCommand("runTest"));

            ade.registry().run("tool.adePlan");
            assertEquals("plan", ade.paneShown());
            assertEquals("plan", sessions.sidePanes().shown());
            assertTrue(inside(sessions.sidePanes().view(), focusOwner()), "the pane shown takes the focus");

            ade.registry().run("tool.adePlan");
            assertNull(ade.paneShown(), "its command again hides the column");
            assertNull(sessions.sidePanes().shown(), "and the pane stops following the chat");
            assertTrue(
                    inside((Region) ade.content().center(), focusOwner()),
                    "the focus goes back to the transcript column (TABS-19)");

            ade.registry().run("tool.adeTasks");
            assertEquals("tasks", ade.paneShown());
            ade.close();
        });
        assertTrue(fx.shared.flushWrites());
        AdeWindowState saved = fx.shared.readAdeState();
        assertEquals("tasks", saved.pane);
        assertTrue(saved.paneVisible);
    }

    @Test
    void aHiddenColumnStaysHiddenOnTheNextOpen() throws Exception {
        openAde();
        FxTestSupport.runOnFx(() -> {
            ade().registry().run("tool.adeTasks");
            ade().registry().run("tool.adeTasks");
            ade().close();
        });
        assertTrue(fx.shared.flushWrites());
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(() -> onFx(() -> ade() != null && ade().isBuilt()), "the ADE opened again");
        FxTestSupport.runOnFx(() -> {
            assertNull(ade().paneShown());
            AdeSessions sessions = (AdeSessions) ade().content();
            assertNull(sessions.sidePanes().shown(), "no pane works while the column is hidden");
            ade().registry().run("tool.adeTasks");
            assertEquals("tasks", ade().paneShown(), "the pane last chosen");
        });
    }

    @Test
    void theWindowMenuListsEveryPane() throws Exception {
        openAde();
        FxTestSupport.runOnFx(() -> {
            MenuBar bar = (MenuBar) ade().stage().getScene().getRoot().lookup(".ade-menu-bar");
            assertNotNull(bar);
            Menu window = bar.getMenus().getLast();
            if (window.getOnShowing() != null) {
                window.getOnShowing().handle(new Event(Menu.ON_SHOWING)); // what opening it does: rows built
            }
            Menu panes = window.getItems().stream()
                    .filter(i -> i instanceof Menu m && m.getText().equals(tr("ade.menu.panes")))
                    .map(Menu.class::cast)
                    .findFirst()
                    .orElseThrow();
            // A row's title, without the chord the shared menu bar lays out beside it (MENU-02).
            List<String> rows = panes.getItems().stream()
                    .map(i -> MainMenuBar.displayTextOf(i).split(" {3}")[0])
                    .toList();
            assertEquals(
                    AdeWindowState.PANES.stream().map(p -> tr("ade.pane." + p)).toList(), rows);
            panes.getItems().get(1).fire();
            assertEquals("plan", ade().paneShown(), "a row runs its pane's command (TBAR-08)");
        });
    }

    @Test
    void theRegionCycleReachesThePaneAndSkipsItWhenHidden() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            AdeController ade = ade();
            ade.registry().run("tool.adePlan");
            Region sidebar = sessions.sidebar();
            Region center = sessions.center();
            Region pane = sessions.sidePanes().view();

            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(sidebar, focusOwner()), "from the pane, the cycle wraps to the sidebar");
            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(center, focusOwner()), "then the transcript column");
            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(pane, focusOwner()), "then the side pane");
            ade.registry().run(AdeController.PREVIOUS_REGION);
            assertTrue(inside(center, focusOwner()), "and back");

            ade.registry().run("tool.adePlan"); // hidden
            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(sidebar, focusOwner()), "a hidden pane is skipped");
            assertEquals(tr("ade.pane.plan"), pane.getAccessibleText(), "the column is named for its pane");
        });
    }

    @Test
    void thePaneFollowsTheChatTheSidebarShows() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adePlan"));
        String first = startChat(sessions, "first");
        TranscriptModel firstModel =
                FxTestSupport.callOnFx(() -> sessions.chat(first).transcript());
        AdePlanPane pane =
                FxTestSupport.callOnFx(() -> (AdePlanPane) sessions.sidePanes().pane("plan"));
        assertNotNull(pane);
        FxTestSupport.runOnFx(() -> {
            firstModel.add(new TranscriptEvent.Plan(List.of(new AcpJson.PlanEntry("first's task", "in_progress"))));
            assertEquals("first's task", pane.plan().getFirst().content(), "the shown chat's plan, live");
        });

        String second = startChat(sessions, "second");
        TranscriptModel secondModel =
                FxTestSupport.callOnFx(() -> sessions.chat(second).transcript());
        FxTestSupport.runOnFx(() -> {
            assertTrue(
                    pane.plan().isEmpty() || !pane.plan().getFirst().content().equals("first's task"),
                    "the pane switched to the second chat");
            firstModel.add(new TranscriptEvent.Plan(List.of(new AcpJson.PlanEntry("stale", "pending"))));
            assertTrue(pane.plan().stream().noneMatch(e -> e.content().equals("stale")), "no stale update");
            secondModel.add(new TranscriptEvent.Plan(List.of(new AcpJson.PlanEntry("second's task", "pending"))));
            assertEquals("second's task", pane.plan().getFirst().content());

            sessions.show(sessions.catalog().find(first).orElseThrow());
            assertEquals("stale", pane.plan().getFirst().content(), "back on the first chat, its plan as it is now");
        });
    }

    /** Starts a chat in the project through the New session command; returns its record id. */
    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(() -> onFx(() -> sessions.chat(id) != null), "the chat runs");
        return id;
    }
}
