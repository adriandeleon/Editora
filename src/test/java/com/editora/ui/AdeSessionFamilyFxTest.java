package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import com.editora.session.SessionRecord;
import com.editora.session.SessionRecord.StartedBy;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sidebar's families drawn and driven (docs/ade-side-sessions.md, "The sidebar"): the top chat's chevron and
 * "⑂ N" badge and what they say, a side session one indent in, Left and Right as in a tree, the chevron's click, the
 * dot a folded family shows, a hidden side session unfolded to select it, and the row menu's entries.
 */
@Tag("fx")
class AdeSessionFamilyFxTest {

    private static final long NOW = System.currentTimeMillis();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static SessionRecord chat(String title, long minutesAgo) {
        return SessionRecord.create("claude", "/src/alpha", title, NOW - minutesAgo * 60_000L);
    }

    /** The list's actions: which side sessions were asked for, and how often the folds changed. */
    private static final class Heard implements AdeSessionList.Actions {
        final List<String> sideSessions = new ArrayList<>();
        int folds;

        @Override
        public void selected(@Nullable SessionRecord record) {}

        @Override
        public void open(SessionRecord record) {}

        @Override
        public void rename(SessionRecord record) {}

        @Override
        public void archive(SessionRecord record, boolean archived) {}

        @Override
        public void delete(SessionRecord record) {}

        @Override
        public void togglePin(SessionRecord record) {}

        @Override
        public void toggleUnread(SessionRecord record) {}

        @Override
        public void newSession() {}

        @Override
        public void newSideSession(SessionRecord record) {
            sideSessions.add(record.title());
        }

        @Override
        public void foldsChanged() {
            folds++;
        }
    }

    private static Stage show(AdeSessionList list) {
        Scene scene = new Scene(list, 360, 500);
        scene.getStylesheets()
                .add(AdeSessionFamilyFxTest.class
                        .getResource("/com/editora/styles/app.css")
                        .toExternalForm());
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        list.applyCss();
        list.layout();
        return stage;
    }

    private static ListCell<?> cellOf(AdeSessionList list, String title) {
        list.applyCss();
        list.layout();
        for (Node n : list.lookup(".ade-sessions").lookupAll(".list-cell")) {
            if (n instanceof ListCell<?> cell
                    && cell.getItem() instanceof AdeSessionList.Item i
                    && i.record().title().equals(title)) {
                return cell;
            }
        }
        throw new AssertionError("no row " + title);
    }

    private static void press(AdeSessionList list, KeyCode code) {
        ListView<?> view = (ListView<?>) list.lookup(".ade-sessions");
        javafx.event.Event.fireEvent(
                view,
                new KeyEvent(KeyEvent.KEY_PRESSED, KeyEvent.CHAR_UNDEFINED, "", code, false, false, false, false));
    }

    private static List<String> titles(AdeSessionList list) {
        return list.rows().stream()
                .filter(r -> r instanceof AdeSessionList.Item)
                .map(r -> ((AdeSessionList.Item) r).record().title())
                .toList();
    }

    /**
     * A side session whose parent is archived says which session it came from, as the catalog's pattern rather than
     * " · " glued in code (UI/UX review 2026-12-11, W15).
     */
    @Test
    void aSideSessionOfAnArchivedParentSaysWhereItCameFromInAPattern() throws Exception {
        SessionRecord top = chat("plan", 30).withArchived(true);
        SessionRecord child = chat("port", 5).withParent(top.id(), StartedBy.USER);
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(top, child));
            Stage stage = show(list);
            try {
                String line = ((Label) cellOf(list, "port").lookup(".ade-session-detail")).getText();
                assertTrue(line.startsWith(tr("ade.sessions.fromLine", tr("ade.sessions.from", "plan"), "")), line);
            } finally {
                stage.hide();
            }
        });
    }

    @Test
    void aFamilyIsDrawnFoldedByKeysAndItsChevronAndSaysWhatItHolds() throws Exception {
        SessionRecord top = chat("plan", 30);
        SessionRecord busy =
                chat("port", 5).withParent(top.id(), StartedBy.USER).withStatus(SessionRecord.Status.WORKING);
        SessionRecord quiet = chat("check", 6).withParent(top.id(), StartedBy.USER);
        FxTestSupport.runOnFx(() -> {
            Heard heard = new Heard();
            AdeSessionList list = new AdeSessionList(heard, null);
            list.setRecords(List.of(top, busy, quiet));
            Stage stage = show(list);
            try {
                assertEquals(List.of("plan", "port", "check"), titles(list));
                ListCell<?> head = cellOf(list, "plan");
                Button fold = (Button) head.lookup(".ade-family-chevron");
                Label badge = (Label) head.lookup(".ade-family-badge");
                assertTrue(fold.isVisible());
                assertEquals("▾", fold.getText());
                assertEquals(tr("ade.sessions.familyBadge", 2), badge.getText(), "a pattern (W15)");
                assertTrue(
                        head.getAccessibleText().endsWith(tr("ade.sessions.familyWorking", 2, 1)),
                        "the badge is said too: " + head.getAccessibleText());
                ListCell<?> child = cellOf(list, "port");
                assertTrue(child.getStyleClass().contains("ade-session-child"));
                assertTrue(child.getAccessibleText().startsWith(tr("ade.sessions.sideSession")));
                assertFalse(((Button) child.lookup(".ade-family-chevron")).isVisible(), "no chevron on a child");

                // Left on a side session goes to the chat it stands under; Left there folds the family.
                list.select(quiet.id());
                press(list, KeyCode.LEFT);
                assertEquals(top, list.selected());
                press(list, KeyCode.LEFT);
                assertEquals(List.of("plan"), titles(list));
                assertTrue(list.collapsedKeys().contains(AdeSessionList.familyKey(top.id())));
                assertEquals(1, heard.folds, "kept in ade-state.json");
                head = cellOf(list, "plan");
                assertEquals("▸", ((Button) head.lookup(".ade-family-chevron")).getText());
                assertEquals(AdeRowMarks.Dot.WORKING, list.marksOf(top.id()).shownDot(), "folded: its child works");
                assertTrue(head.getAccessibleText().endsWith(tr("ade.sessions.familyFolded")));

                // Right unfolds it; the chevron folds it again; selecting a hidden child unfolds it.
                press(list, KeyCode.RIGHT);
                assertEquals(List.of("plan", "port", "check"), titles(list));
                ((Button) cellOf(list, "plan").lookup(".ade-family-chevron")).fire();
                assertEquals(List.of("plan"), titles(list));
                assertTrue(list.select(busy.id()));
                assertEquals(busy, list.selected());
                assertEquals(List.of("plan", "port", "check"), titles(list));

                // Folding while a side session is selected gives the selection to the top chat.
                list.setFamilyFolded(top.id(), true);
                assertEquals(top, list.selected());
            } finally {
                stage.hide();
            }
        });
    }

    @Test
    void theRowMenuOffersNewSideSessionAndFoldingTheFamily() throws Exception {
        SessionRecord top = chat("plan", 30);
        SessionRecord kid = chat("port", 5).withParent(top.id(), StartedBy.USER);
        SessionRecord gone = chat("old", 50).withArchived(true);
        FxTestSupport.runOnFx(() -> {
            Heard heard = new Heard();
            AdeSessionList list = new AdeSessionList(heard, null);
            list.setRecords(List.of(top, kid, gone));
            Stage stage = show(list);
            try {
                list.select(top.id());
                list.menu().getOnShowing().handle(null);
                List<String> rows = list.menu().getItems().stream()
                        .map(MenuItem::getText)
                        .filter(t -> t != null)
                        .toList();
                assertEquals(tr("ade.session.openBeside"), rows.get(1), "after Open");
                assertEquals(tr("ade.session.newSideSession"), rows.get(2), "after Open Beside");
                assertTrue(rows.contains(tr("ade.sessions.menu.hideSideSessions")));
                list.menu().getItems().stream()
                        .filter(i -> tr("ade.session.newSideSession").equals(i.getText()))
                        .findFirst()
                        .orElseThrow()
                        .fire();
                assertEquals(List.of("plan"), heard.sideSessions);
                list.menu().getItems().stream()
                        .filter(i -> tr("ade.sessions.menu.hideSideSessions").equals(i.getText()))
                        .findFirst()
                        .orElseThrow()
                        .fire();
                assertEquals(List.of("plan"), titles(list));

                list.select(kid.id()); // unfolds it again
                list.menu().getOnShowing().handle(null);
                assertFalse(
                        list.menu().getItems().stream()
                                .anyMatch(i ->
                                        tr("ade.sessions.menu.hideSideSessions").equals(i.getText())),
                        "a side session heads no family");

                list.toggleArchived();
                list.select(gone.id());
                list.menu().getOnShowing().handle(null);
                assertFalse(
                        list.menu().getItems().stream()
                                .anyMatch(i -> tr("ade.session.newSideSession").equals(i.getText())),
                        "an archived chat starts no side session");
            } finally {
                stage.hide();
            }
        });
    }
}
