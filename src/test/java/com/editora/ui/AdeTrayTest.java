package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import com.editora.i18n.Messages;
import com.editora.session.SessionRecord;
import com.editora.tray.TrayView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE tray icon's view of the sessions (docs/ade-tray.md): what the icon, its tooltip and its menu say for
 * sessions that wait on you, work, or neither, and which session each menu item opens.
 */
class AdeTrayTest {

    @BeforeAll
    static void english() {
        Messages.init("en");
    }

    private static AdeTray.Row row(String id, String title, boolean waits, boolean working) {
        return new AdeTray.Row(id, title, waits, working);
    }

    @Test
    void noSessionIsAnIdleIconWithShowAndQuit() {
        AdeTray.Menu menu = AdeTray.menu(List.of());
        TrayView view = menu.view();
        assertEquals(TrayView.State.IDLE, view.state());
        assertEquals("Editora ADE · No agent is working", view.tooltip());
        assertEquals(
                List.of(
                        TrayView.Item.note(AdeTray.STATUS, "No agent is working"),
                        TrayView.Item.divider(),
                        TrayView.Item.action(AdeTray.SHOW, "Show ADE"),
                        TrayView.Item.action(AdeTray.QUIT, "Quit Editora")),
                view.items());
        assertTrue(menu.sessions().isEmpty());
    }

    @Test
    void anAgentWorkingIsADot() {
        TrayView view = AdeTray.menu(List.of(row("a", "Build", false, true), row("b", "Docs", false, false)))
                .view();
        assertEquals(TrayView.State.WORKING, view.state());
        assertEquals(0, view.waiting());
        assertEquals("Editora ADE · One agent is working", view.tooltip());
    }

    @Test
    void sessionsWaitingAreCountedAndListedAndEachOpensItsOwn() {
        AdeTray.Menu menu = AdeTray.menu(List.of(
                row("a", "Fix the build", true, false),
                row("b", "Write docs", false, true),
                row("c", "", true, false)));
        TrayView view = menu.view();
        assertEquals(TrayView.State.WAITING, view.state(), "waiting on you wins over working");
        assertEquals(2, view.waiting());
        assertEquals(
                "2 sessions wait on you · One agent is working",
                view.items().getFirst().label());
        assertFalse(view.items().getFirst().enabled(), "the status line is a note");
        assertEquals(
                TrayView.Item.action(AdeTray.SESSION_BASE, "Fix the build"),
                view.items().get(2));
        assertEquals(
                TrayView.Item.action(AdeTray.SESSION_BASE + 1, "Untitled session"),
                view.items().get(3));
        assertEquals(List.of("a", "c"), menu.sessions());
    }

    @Test
    void manyWaitingAreListedNineAndCountedForTheRest() {
        List<AdeTray.Row> rows = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            rows.add(row("s" + i, "Session " + i, true, false));
        }
        AdeTray.Menu menu = AdeTray.menu(rows);
        assertEquals(AdeTray.MAX_SESSIONS, menu.sessions().size());
        assertTrue(menu.view().items().contains(TrayView.Item.note(AdeTray.MORE, "3 more wait")));
        assertEquals(12, menu.view().waiting());
    }

    @Test
    void aLongTitleIsCut() {
        String title = AdeTray.title("x".repeat(100));
        assertEquals(AdeTray.MAX_TITLE, title.length());
        assertTrue(title.endsWith("…"));
        assertEquals("Short", AdeTray.title("  Short "));
    }

    @Test
    void theTrayRowsAreTheSessionsNotArchived() {
        SessionRecord waiting =
                SessionRecord.create("claude", "/p", "Fix the build", 1).withStatus(SessionRecord.Status.NEEDS_YOU);
        SessionRecord working =
                SessionRecord.create("claude", "/p", "Write docs", 2).withStatus(SessionRecord.Status.WORKING);
        SessionRecord archived = SessionRecord.create("claude", "/p", "Old", 3)
                .withStatus(SessionRecord.Status.NEEDS_YOU)
                .withArchived(true);
        List<AdeTray.Row> rows = AdeAttention.trayRows(
                List.of(waiting, working, archived), r -> r.status() == SessionRecord.Status.NEEDS_YOU);
        assertEquals(
                List.of(
                        new AdeTray.Row(waiting.id(), "Fix the build", true, false),
                        new AdeTray.Row(working.id(), "Write docs", false, true)),
                rows);
    }
}
