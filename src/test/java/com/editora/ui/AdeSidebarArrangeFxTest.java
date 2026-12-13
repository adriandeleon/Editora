package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.ListCell;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.AdeWindowState;
import com.editora.editor.MenuChords;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sidebar's arrangement in the window (G11 of docs/ade-ccd-gaps-2026-12-11.md): a session row dragged onto a side
 * of the split view shows there (the split opening onto the half dropped on), with a highlight while it is over one,
 * Esc cancelling and the rows never moving; Open Beside does the same from the keyboard; Mark Done dims a row with a ✓,
 * moves it down, and a new turn clears it; Hide done leaves done rows out and is kept in {@code ade-state.json}.
 */
@Tag("fx")
class AdeSidebarArrangeFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private Path other;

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

    private void start() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        other = Files.createDirectories(dir.resolve("other"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
            shared.getTrustStore().trust(other);
        });
    }

    private AdeController ade() {
        return fx.ade();
    }

    private AdeSessions openAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> ade() != null
                        && ade().isBuilt()
                        && ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String startChat(AdeSessions sessions, Path folder, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(folder, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> {
                    SessionRecord r = ListedChats.recordOf(sessions, id);
                    return r.status() == SessionRecord.Status.DONE && r.acpSessionId() != null;
                },
                "the chat's first turn done");
        return id;
    }

    /** Lays the window out now, as the next pulse would. FX thread. */
    private void layOut() {
        Scene scene = ade().stage().getScene();
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    /** The chat the side {@code pane} shows, or null. FX thread. */
    private static @Nullable String on(AdeSessions s, BorderPane pane) {
        boolean focused = s.split().leftFocused() == (pane == s.split().left());
        return focused ? s.shownId() : s.otherShownId();
    }

    private static ListCell<?> cellOf(AdeSessionList list, String id) {
        for (Node n : list.lookup(".ade-sessions").lookupAll(".list-cell")) {
            if (n instanceof ListCell<?> cell
                    && cell.getItem() instanceof AdeSessionList.Item i
                    && i.record().id().equals(id)) {
                return cell;
            }
        }
        throw new AssertionError("no row " + id);
    }

    private static List<String> rowIds(AdeSessionList list) {
        return list.rows().stream()
                .map(r -> r instanceof AdeSessionList.Item i ? i.record().id() : "#")
                .toList();
    }

    private static void mouse(Node target, EventType<MouseEvent> type, Point2D at) {
        Event.fireEvent(
                target,
                new MouseEvent(
                        type,
                        at.getX(),
                        at.getY(),
                        at.getX(),
                        at.getY(),
                        MouseButton.PRIMARY,
                        1,
                        false,
                        false,
                        false,
                        false,
                        type != MouseEvent.MOUSE_RELEASED,
                        false,
                        false,
                        false,
                        false,
                        false,
                        null));
    }

    private static Point2D centre(Node n) {
        Bounds b = n.localToScene(n.getLayoutBounds());
        return new Point2D(b.getCenterX(), b.getCenterY());
    }

    /** The middle of the left (or right) half of the middle column, in the scene. */
    private static Point2D half(AdeSessions s, boolean left) {
        Bounds b = s.split().localToScene(s.split().getLayoutBounds());
        return new Point2D(b.getMinX() + b.getWidth() * (left ? 0.25 : 0.75), b.getCenterY());
    }

    /** Presses row {@code id}, drags it to {@code to} (over it twice), and returns the cell, the button still down. */
    private static ListCell<?> pressAndDrag(AdeSessions s, String id, Point2D to) {
        ListCell<?> cell = cellOf(s.list(), id);
        Point2D from = centre(cell);
        mouse(cell, MouseEvent.MOUSE_PRESSED, from);
        mouse(cell, MouseEvent.MOUSE_DRAGGED, from.add(2, 1)); // under the threshold: no drag yet
        assertFalse(s.list().drag.dragging(), "a press that barely moves is a click");
        mouse(cell, MouseEvent.MOUSE_DRAGGED, to);
        mouse(cell, MouseEvent.MOUSE_DRAGGED, to.add(1, 1));
        return cell;
    }

    @Test
    void aRowDroppedOnAHalfOfTheClosedSplitOpensItThereAndTheRowsNeverMove() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, other, "second #echo"); // shown, on the left
        FxTestSupport.runOnFx(() -> {
            Scene scene = ade().stage().getScene();
            List<String> rows = rowIds(sessions.list());
            String folder = ListedChats.recordOf(sessions, first).projectFolder();

            ListCell<?> cell = pressAndDrag(sessions, first, half(sessions, false));
            assertTrue(sessions.list().drag.dragging());
            assertSame(sessions.split().right(), sessions.split().dropShown(), "the right half is highlighted");
            assertTrue(scene.getRoot().lookupAll(".ade-drop-target").size() == 1);
            mouse(cell, MouseEvent.MOUSE_RELEASED, half(sessions, false));

            assertTrue(sessions.splitOpen(), "the split opened onto the side dropped on");
            assertEquals(first, on(sessions, sessions.split().right()));
            assertEquals(second, on(sessions, sessions.split().left()), "the session shown stays where it was");
            assertFalse(sessions.split().leftFocused(), "the side dropped on has the focus");
            assertEquals(first, sessions.list().selected().id());
            assertNull(sessions.split().dropShown(), "the highlight is gone");
            assertTrue(scene.getRoot().lookupAll(".ade-drop-target").isEmpty());
            assertEquals(rows, rowIds(sessions.list()), "a drag never reorders the list");
            assertEquals(folder, ListedChats.recordOf(sessions, first).projectFolder(), "nor moves a session");
        });
    }

    @Test
    void ontoTheHalfTheShownSessionFillsItMovesToTheNewSide() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, other, "second #echo");
        FxTestSupport.runOnFx(() -> {
            ListCell<?> cell = pressAndDrag(sessions, first, half(sessions, true));
            assertSame(sessions.split().left(), sessions.split().dropShown());
            mouse(cell, MouseEvent.MOUSE_RELEASED, half(sessions, true));
            assertTrue(sessions.splitOpen());
            assertEquals(first, on(sessions, sessions.split().left()), "shown on the half dropped on");
            assertEquals(second, on(sessions, sessions.split().right()), "the one it held moved beside it");
            assertTrue(sessions.split().leftFocused());
        });
    }

    @Test
    void escCancelsADragAndAReleaseOffTheMiddleColumnDropsNothing() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, other, "second #echo");
        FxTestSupport.runOnFx(() -> {
            Scene scene = ade().stage().getScene();
            ListCell<?> cell = pressAndDrag(sessions, first, half(sessions, false));
            assertNotNull(sessions.split().dropShown());
            Event.fireEvent(
                    scene.getRoot(),
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertNull(sessions.split().dropShown(), "Esc takes the highlight away");
            assertFalse(sessions.list().drag.dragging());
            mouse(cell, MouseEvent.MOUSE_DRAGGED, half(sessions, false));
            assertNull(sessions.split().dropShown(), "and the drag stays cancelled");
            mouse(cell, MouseEvent.MOUSE_RELEASED, half(sessions, false));
            assertFalse(sessions.splitOpen(), "nothing was dropped");

            // Back over the sidebar: released there, nothing is dropped either.
            ListCell<?> again =
                    pressAndDrag(sessions, second, centre(sessions.list()).add(0, 40));
            assertNull(sessions.split().dropShown());
            mouse(again, MouseEvent.MOUSE_RELEASED, centre(sessions.list()).add(0, 40));
            assertFalse(sessions.splitOpen());
            assertEquals(second, sessions.shownId(), "a press selects, as a click does");
        });
    }

    @Test
    void withTheSplitOpenARowDroppedOnASideShowsThereAndLeavesTheOther() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, other, "second #echo");
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT); // second on the left, the right empty and focused
            layOut();
            BorderPane left = sessions.split().left();
            BorderPane right = sessions.split().right();
            ListCell<?> cell = pressAndDrag(sessions, first, centre(left));
            assertSame(left, sessions.split().dropShown(), "the side under the pointer");
            mouse(cell, MouseEvent.MOUSE_RELEASED, centre(left));
            assertEquals(first, on(sessions, left));
            assertNull(on(sessions, right), "the side the press showed it on goes back to what it showed: none");
            assertTrue(sessions.split().leftFocused());

            // The session on the left, dragged onto the right: it moves, and the left goes back to its last one.
            layOut();
            ListCell<?> back = pressAndDrag(sessions, first, centre(right));
            mouse(back, MouseEvent.MOUSE_RELEASED, centre(right));
            assertEquals(first, on(sessions, right));
            assertEquals(second, on(sessions, left), "the left shows the session it showed before");
        });
    }

    @Test
    void openBesideShowsTheSelectedSessionOnTheOtherSideFromTheMenus() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, other, "second #echo");
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.allMenuCommands().contains(AdeSessions.OPEN_BESIDE), "a Session menu row");
            assertTrue(sessions.allMenuCommands().contains(AdeSessions.TOGGLE_DONE));
            assertTrue(sessions.allMenuCommands().contains(AdeSessions.CLEANUP_WORKTREES));
            ContextMenu menu = sessions.list().menu();
            menu.getOnShowing().handle(null);
            List<String> tags = menu.getItems().stream()
                    .map(MenuChords::commandOf)
                    .filter(java.util.Objects::nonNull)
                    .toList();
            assertTrue(tags.contains(AdeSessions.OPEN_BESIDE), "the row menu's Open Beside: " + tags);
            assertTrue(tags.contains(AdeSessions.TOGGLE_DONE), "and Mark as done: " + tags);

            ade().registry().run(AdeSessions.OPEN_BESIDE); // second is selected and shown
            assertTrue(sessions.splitOpen());
            assertEquals(second, on(sessions, sessions.split().right()), "beside, on the new side");
            assertEquals(first, on(sessions, sessions.split().left()), "the side it left shows its last session");
            assertEquals(second, sessions.list().selected().id());
        });
    }

    @Test
    void markDoneDimsTheRowMovesItDownAndANewTurnClearsIt() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, project, "second #echo");
        FxTestSupport.runOnFx(() -> {
            assertEquals(second, sessions.list().selected().id());
            ade().registry().run(AdeSessions.TOGGLE_DONE);
            assertEquals(tr("ade.session.markedDone", "second #echo"), ade().echoText());
        });
        Await.until(() -> ListedChats.recordOf(sessions, second).markedDone(), "marked done in the catalog");
        // The catalog is written off the FX thread and the list hears it back later: wait for the list, not a pulse.
        Await.until(
                () -> onFx(() -> {
                    List<String> listed = rowIds(sessions.list());
                    return listed.indexOf(second) > listed.indexOf(first);
                }),
                "after the project's other session");
        FxTestSupport.runOnFx(() -> {
            assertFalse(ListedChats.recordOf(sessions, second).archived(), "done is not archived");
            sessions.list().layout();
            ListCell<?> cell = cellOf(sessions.list(), second);
            assertTrue(cell.getStyleClass().contains("ade-session-done"), "dimmed");
            assertEquals(
                    AdeRowMarks.Lead.DONE,
                    sessions.list().marksOf(second).shownLead(),
                    "with its ✓ as the row's glyph (P6)");
            assertTrue(String.valueOf(cell.getAccessibleText()).endsWith(tr("ade.sessions.markedDone")));

            ade().registry().run(AdeSessions.TOGGLE_HIDE_DONE);
            assertTrue(sessions.list().hidesDone());
            assertFalse(rowIds(sessions.list()).contains(second), "Hide done leaves it out");
            AdeWindowState state = new AdeWindowState();
            sessions.saveState(state);
            assertTrue(state.hideDoneSessions, "kept in ade-state.json");
            ade().registry().run(AdeSessions.TOGGLE_HIDE_DONE);
            assertTrue(rowIds(sessions.list()).contains(second));

            assertTrue(sessions.list().select(second));
            sessions.composer().setText("again #echo");
            sessions.composer().submit();
        });
        Await.until(() -> !ListedChats.recordOf(sessions, second).markedDone(), "a new turn clears done");
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(first));
            ade().registry().run(AdeSessions.TOGGLE_DONE);
        });
        Await.until(() -> ListedChats.recordOf(sessions, first).markedDone(), "first marked done");
        // The toggle reads the list's record, which hears the catalog back later: wait for it there too.
        Await.until(() -> onFx(() -> sessions.list().selected().markedDone()), "the list has it done");
        FxTestSupport.runOnFx(() -> ade().registry().run(AdeSessions.TOGGLE_DONE));
        Await.until(() -> !ListedChats.recordOf(sessions, first).markedDone(), "Mark as not done");
        FxTestSupport.runOnFx(() -> assertEquals(tr("ade.session.markedNotDone", "first #echo"), ade().echoText()));
    }

    /** Session: Clean Up Worktrees… hands the dialog this window's catalog, projects, running chats and echo area. */
    @Test
    void cleanUpWorktreesListsThisWindowsSessions() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        List<AdeWorktreeCleanupDialog.Host> hosts = new java.util.ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            sessions.showCleanup = host -> {
                hosts.add(host);
                return new AdeWorktreeCleanupDialog(host, sessions.worktrees);
            };
            ade().registry().run(AdeSessions.CLEANUP_WORKTREES);
            assertEquals(1, hosts.size());
            AdeWorktreeCleanupDialog.Host host = hosts.getFirst();
            assertTrue(host.records().stream().anyMatch(r -> r.id().equals(first)), "every catalog record");
            assertTrue(host.live().contains(first), "its agent runs in this window");
            assertSame(ade().stage(), host.window());
            host.echo().say("heard");
            assertEquals("heard", ade().echoText());
            host.changed(ListedChats.recordOf(sessions, first).withWorktreeSnapshot("refs/editora/snapshots/x"));
        });
        Await.until(
                () -> "refs/editora/snapshots/x"
                        .equals(ListedChats.recordOf(sessions, first).worktreeSnapshot()),
                "a removal's record (its worktree and snapshot) reaches the catalog");
    }
}
