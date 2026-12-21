package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;

import javafx.collections.ObservableList;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.BorderPane;
import javafx.stage.WindowEvent;

import com.editora.ade.AdeController;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.AdeWindowState;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Moving and hiding the ADE window's side panes (docs/ade-side-panes.md, "Moving and hiding"), in the real window: a
 * rail button dragged to another place, hidden from the rail and brought back, the rail hidden, the column and rail
 * moved to the left edge with the sidebar going right, Reset Layout, and all of it kept in {@code ade-state.json} and
 * laid out again by the next window (TABS-15).
 */
@Tag("fx")
class AdeRailArrangeFxTest {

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
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private AdeSessions openAde() throws Exception {
        if (fx == null) {
            project = Files.createDirectories(dir.resolve("project"));
            fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
                var s = shared.getSettings();
                s.setKeymap("cua");
                s.setAiEnabled(true);
                s.setAgentSupport(true);
                s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
                shared.getTrustStore().trust(project);
            });
        }
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().stage().isShowing()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private AdeController ade() {
        return fx.ade();
    }

    /** The rows of pane {@code pane}'s rail button's right-click menu, as it would open now. FX thread. */
    private static ObservableList<MenuItem> menuOf(AdeSessions sessions, String pane) {
        Button button = sessions.sidePanes().button(pane);
        assertNotNull(button, pane);
        ContextMenu menu = button.getContextMenu();
        assertNotNull(menu, pane + " has a right-click menu");
        menu.getOnShowing().handle(new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
        return menu.getItems();
    }

    /** The row titled {@code text} in {@code rows}, or in one of their submenus. */
    private static MenuItem row(List<MenuItem> rows, String text) {
        for (MenuItem item : rows) {
            if (text.equals(item.getText())) {
                return item;
            }
            if (item instanceof Menu sub) {
                for (MenuItem inner : sub.getItems()) {
                    if (text.equals(inner.getText())) {
                        return inner;
                    }
                }
            }
        }
        throw new AssertionError(
                "no row " + text + " in " + rows.stream().map(MenuItem::getText).toList());
    }

    @Test
    void aButtonHiddenFromTheRailStillOpensItsPaneAndUndoBringsItBack() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = sessions.sidePanes();
            assertEquals(AdeWindowState.PANES, panes.railButtons(), "every button, in the default order");
            row(menuOf(sessions, "debug"), tr("ade.rail.menu.hideButton")).fire();
            assertFalse(panes.railButtons().contains("debug"), "off the rail");
            assertTrue(ade().echoText().startsWith(tr("ade.pane.debug")), ade().echoText());
            assertEquals(tr("ade.undo"), ade().echoActionText());

            ade().registry().run(AdeWindow.paneCommand("debug"));
            assertEquals("debug", ade().paneShown(), "its command still opens it");

            ade().fireEchoAction();
            assertEquals(AdeWindowState.PANES, panes.railButtons(), "Undo put it back");

            // The rail's own menu: a check per pane takes a button off and puts it back.
            CheckMenuItem files = (CheckMenuItem) row(menuOf(sessions, "diff"), tr("ade.pane.files"));
            assertTrue(files.isSelected());
            files.setSelected(false);
            files.fire();
            assertFalse(panes.railButtons().contains("files"));
            CheckMenuItem back = (CheckMenuItem) row(menuOf(sessions, "diff"), tr("ade.pane.files"));
            assertFalse(back.isSelected());
            back.setSelected(true);
            back.fire();
            assertTrue(panes.railButtons().contains("files"));
        });
    }

    @Test
    void aButtonMovesByDragByItsMenuAndByCommand() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = sessions.sidePanes();
            panes.dropOnRail("git", "diff", false); // what a drag of Git onto Diff's top half does
            assertEquals(List.of("git", "diff", "plan"), panes.railButtons().subList(0, 3));
            assertEquals("git", ade().railLayout().order().get(0), "the window keeps it");

            List<MenuItem> gitRows = menuOf(sessions, "git");
            assertTrue(row(gitRows, tr("ade.rail.menu.moveUp")).isDisable(), "the first cannot go up");
            row(gitRows, tr("ade.rail.menu.moveDown")).fire();
            assertEquals(List.of("diff", "git", "plan"), panes.railButtons().subList(0, 3));

            // The commands act on the pane on screen, and say so when there is none.
            ade().registry().run(AdeWindow.RAIL_BUTTON_UP);
            assertEquals(tr("ade.rail.noPane"), ade().echoText());
            ade().registry().run(AdeWindow.paneCommand("plan"));
            ade().registry().run(AdeWindow.RAIL_BUTTON_UP);
            ade().registry().run(AdeWindow.RAIL_BUTTON_UP);
            assertEquals(List.of("plan", "diff", "git"), panes.railButtons().subList(0, 3));
            ade().registry().run(AdeWindow.RAIL_BUTTON_UP);
            assertEquals(tr("ade.rail.alreadyFirst", tr("ade.pane.plan")), ade().echoText());
            ade().registry().run(AdeWindow.TOGGLE_RAIL_BUTTON);
            assertFalse(panes.railButtons().contains("plan"));
            assertEquals("plan", ade().paneShown(), "hiding its button leaves the pane open");
            ade().registry().run(AdeWindow.TOGGLE_RAIL_BUTTON);
            assertEquals("plan", panes.railButtons().get(0), "back in its place");
        });
    }

    @Test
    void theSidePanesMoveToTheLeftEdgeAndTheSidebarToTheRight() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> ade().stage().setWidth(1400));
        // The scene takes the stage's width once the window system says so, a turn or more later under load: a pane
        // opened before that opened over the transcript, narrow, and was no column (a flake, 2026-12-20).
        FxTestSupport.awaitFxCondition(
                () -> ade().stage().getScene().getWidth() >= 1300, "the window is wide: the pane is a column");
        FxTestSupport.runOnFx(() -> ade().registry().run(AdeWindow.paneCommand("files")));
        FxTestSupport.runOnFx(() -> {
            assertEquals(List.of("sidebar", "center", "pane"), ade().columnOrder());
            BorderPane frame = (BorderPane) ade().windowRoot();
            assertNotNull(frame.getRight(), "the rail at the right edge");

            row(menuOf(sessions, "files"), tr("ade.rail.menu.moveLeft")).fire();
            assertTrue(ade().panesLeft());
            assertEquals(List.of("pane", "center", "sidebar"), ade().columnOrder());
            assertSame(null, frame.getRight());
            assertNotNull(frame.getLeft(), "the rail went with the column");
            assertTrue(frame.getLeft().getStyleClass().contains("tool-stripe-left"));
            assertEquals("files", ade().paneShown(), "the pane stays open");

            ade().registry().run(AdeController.TOGGLE_SIDEBAR);
            assertEquals(List.of("pane", "center"), ade().columnOrder());
            ade().registry().run(AdeController.TOGGLE_SIDEBAR);
            assertEquals(List.of("pane", "center", "sidebar"), ade().columnOrder(), "the sidebar comes back right");
            sessions.sidePanes().hideButton().fire(); // the column's ×
            assertEquals(List.of("center", "sidebar"), ade().columnOrder());
            ade().registry().run(AdeWindow.paneCommand("plan"));
            assertEquals(List.of("pane", "center", "sidebar"), ade().columnOrder(), "a pane opens at the left");

            ade().registry().run(AdeWindow.PANES_OTHER_SIDE);
            assertFalse(ade().panesLeft());
            assertEquals(List.of("sidebar", "center", "pane"), ade().columnOrder());
            assertNotNull(frame.getRight());
        });
        // Narrow, the pane lies over the transcript from its own edge.
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeWindow.PANES_OTHER_SIDE);
            ade().stage().setWidth(900);
        });
        FxTestSupport.awaitFxCondition(() -> ade().paneOverlaid(), "the pane lies over the transcript");
        FxTestSupport.runOnFx(() -> {
            BorderPane frame = (BorderPane) ade().windowRoot();
            assertTrue(frame.getStyleClass().contains("ade-panes-left"), "its shadow falls to the right");
            assertEquals(
                    javafx.geometry.Pos.CENTER_LEFT,
                    javafx.scene.layout.StackPane.getAlignment(
                            sessions.sidePanes().view()));
            // The pane laid over is no column: the sidebar at the right keeps its own width.
            ade().stage().getScene().getRoot().applyCss();
            ade().stage().getScene().getRoot().layout();
            assertEquals(
                    com.editora.editor.UiZoom.px(AdeWindowState.DEFAULT_SIDEBAR_WIDTH),
                    sessions.sidebar().getWidth(),
                    4,
                    "the sidebar's width with the pane laid over from the left");
        });
    }

    @Test
    void withThePanesAtTheLeftTheRegionCycleGoesLeftToRight() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeWindow.PANES_OTHER_SIDE);
            ade().registry().run("tool.adePlan");
            javafx.scene.layout.Region pane = sessions.sidePanes().view();
            assertTrue(inside(pane, focusOwner()), "the pane shown takes the focus");
            ade().registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(sessions.center(), focusOwner()), "from the pane at the left, the transcript");
            ade().registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(sessions.sidebar(), focusOwner()), "then the sidebar at the right");
            ade().registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(pane, focusOwner()), "and round to the pane");
        });
    }

    private javafx.scene.@org.jspecify.annotations.Nullable Node focusOwner() {
        return ade().stage().getScene().getFocusOwner();
    }

    private static boolean inside(
            javafx.scene.layout.Region region, javafx.scene.@org.jspecify.annotations.Nullable Node node) {
        for (javafx.scene.Node n = node; n != null; n = n.getParent()) {
            if (n == region) {
                return true;
            }
        }
        return false;
    }

    @Test
    void theRailHidesAndResetLayoutPutsEverythingBack() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = sessions.sidePanes();
            row(menuOf(sessions, "diff"), tr("ade.rail.menu.hideRail")).fire();
            assertFalse(ade().railShown());
            assertEquals(tr("ade.undo"), ade().echoActionText(), "Undo offered");
            ade().registry().run(AdeWindow.paneCommand("terminal"));
            assertEquals("terminal", ade().paneShown(), "a pane still opens with the rail hidden");
            ade().registry().run(AdeWindow.TOGGLE_RAIL);
            assertTrue(ade().railShown());

            panes.dropOnRail("debug", "diff", false);
            ade().registry().run(AdeWindow.PANES_OTHER_SIDE);
            ade().registry().run(AdeWindow.TOGGLE_RAIL);
            row(menuOf(sessions, "pr"), tr("ade.rail.menu.hideButton")).fire();
            assertFalse(ade().railLayout().isDefault());

            ade().registry().run(AdeWindow.RESET_PANE_LAYOUT);
            assertTrue(ade().railLayout().isDefault());
            assertTrue(ade().railShown());
            assertFalse(ade().panesLeft());
            assertEquals(AdeWindowState.PANES, panes.railButtons());
            assertTrue(row(menuOf(sessions, "diff"), tr("ade.rail.menu.reset")).isDisable(), "nothing to reset");
        });
    }

    @Test
    void theLayoutIsKeptAndTheNextWindowLaysItOut() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = sessions.sidePanes();
            panes.dropOnRail("history", "diff", false);
            row(menuOf(sessions, "debug"), tr("ade.rail.menu.hideButton")).fire();
            ade().registry().run(AdeWindow.PANES_OTHER_SIDE);
            ade().close();
        });
        assertTrue(fx.shared.flushWrites());
        AdeWindowState saved = fx.shared.readAdeState();
        assertEquals("history", saved.railOrder.get(0));
        assertEquals(List.of("debug"), saved.railHidden);
        assertTrue(saved.panesLeft);
        assertTrue(saved.railVisible);

        AdeSessions again = openAde();
        FxTestSupport.runOnFx(() -> {
            assertTrue(ade().panesLeft());
            AdePanes panes = again.sidePanes();
            assertEquals("history", panes.railButtons().get(0));
            assertFalse(panes.railButtons().contains("debug"));
            assertEquals(List.of("center", "sidebar"), ade().columnOrder(), "the sidebar opens at the right");
            BorderPane frame = (BorderPane) ade().windowRoot();
            assertNotNull(frame.getLeft(), "the rail at the left edge");
        });
    }
}
