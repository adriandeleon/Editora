package com.editora.ui;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javafx.scene.Scene;
import javafx.scene.TraversalDirection;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

import com.editora.agent.AcpAgentRegistry;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE sidebar's rows (docs/ade-sessions.md, "The sidebar"): chats grouped by project folder, the group used last
 * first, pinned chats first in a group, the filter, the archived view, a distinct glyph per state and the second line.
 * Its pure parts; {@link AdeSessionsFxTest} drives the list itself.
 */
@Tag("fx") // AdeSessionList is a VBox: the toolkit is up before its class is loaded
class AdeSessionListFxTest {

    private static final long NOW = 1_800_000_000_000L;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static SessionRecord chat(String folder, String title, long minutesAgo) {
        return SessionRecord.create("claude", folder, title, NOW - minutesAgo * 60_000L);
    }

    private static List<String> labels(List<AdeSessionList.Row> rows) {
        return rows.stream()
                .map(row -> switch (row) {
                    case AdeSessionList.Group g -> "# " + g.name();
                    case AdeSessionList.Item i -> i.record().title();
                })
                .toList();
    }

    @Test
    void chatsAreGroupedByFolderTheGroupUsedLastFirstAndPinnedFirstInAGroup() {
        List<SessionRecord> all = List.of(
                chat("/src/alpha", "old alpha", 50),
                chat("/src/beta", "beta", 5),
                chat("/src/alpha", "new alpha", 10),
                chat("/src/alpha", "pinned alpha", 90).withPinned(true));
        assertEquals(
                List.of("# beta", "beta", "# alpha", "pinned alpha", "new alpha", "old alpha"),
                labels(AdeSessionList.rows(all, null, false)));
    }

    @Test
    void theFilterMatchesTitleFolderOrBranchInAnyCase() {
        List<SessionRecord> all = List.of(
                chat("/src/alpha", "Fix the parser", 1),
                chat("/src/beta", "docs", 2),
                chat("/src/gamma", "other", 3).withWorktree("/w/g", "feat/Parser-speed", "master"));
        assertEquals(
                List.of("# alpha", "Fix the parser", "# gamma", "other"),
                labels(AdeSessionList.rows(all, "  PARSER ", false)));
        assertEquals(List.of("# beta", "docs"), labels(AdeSessionList.rows(all, "beta", false)));
        assertTrue(AdeSessionList.rows(all, "nothing like it", false).isEmpty());
    }

    @Test
    void archivedChatsShowOnlyInTheArchivedView() {
        List<SessionRecord> all = List.of(
                chat("/src/alpha", "live", 1), chat("/src/alpha", "gone", 2).withArchived(true));
        assertEquals(List.of("# alpha", "live"), labels(AdeSessionList.rows(all, null, false)));
        assertEquals(List.of("# alpha", "gone"), labels(AdeSessionList.rows(all, null, true)));
    }

    @Test
    void aChatWithNoFolderIsUnderItsOwnHeading() {
        List<AdeSessionList.Row> rows = AdeSessionList.rows(List.of(chat("", "scratch", 1)), null, false);
        AdeSessionList.Group heading = (AdeSessionList.Group) rows.get(0);
        assertEquals("", heading.folder());
        assertFalse(heading.name().isBlank());
        assertEquals("alpha", AdeSessionList.folderName("/src/alpha"));
    }

    @Test
    void eachBusyStateHasItsOwnGlyph() {
        Set<String> seen = new HashSet<>();
        for (SessionRecord.Status s : EnumSet.complementOf(EnumSet.of(SessionRecord.Status.IDLE))) {
            String glyph = AdeSessionList.glyph(s);
            assertFalse(glyph.isEmpty(), s + " shows a glyph");
            assertTrue(seen.add(glyph), s + " has a glyph of its own, not colour alone");
        }
        assertEquals("", AdeSessionList.glyph(SessionRecord.Status.IDLE));
    }

    @Test
    void theSecondLineSaysPinnedBranchAgeAndAgent() {
        SessionRecord r = chat("/src/alpha", "t", 3).withPinned(true).withWorktree("/w/a", "feat/x", "master");
        String line = AdeSessionList.detail(r, NOW);
        assertTrue(line.contains("⎇ feat/x"), line);
        assertTrue(line.endsWith(AcpAgentRegistry.AgentDef.CLAUDE.displayName()), line);
        String plain = AdeSessionList.detail(chat("/src/alpha", "t", 3), NOW);
        assertFalse(plain.contains("⎇"), plain);
        assertTrue(line.length() > plain.length(), "pinned and the branch add to the line");
    }

    /** Actions that only record what the list selected: {@code null} for "nothing". */
    private static final class Heard implements AdeSessionList.Actions {
        final List<@Nullable String> selected = new ArrayList<>();

        @Override
        public void selected(@Nullable SessionRecord record) {
            selected.add(record == null ? null : record.title());
        }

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
    }

    @Test
    void aFilterThatHidesTheShownChatKeepsItAndClearingTheFilterSelectsItAgain() throws Exception {
        // ADE review 2026-12, L2: the filter hid the shown chat, the list said "nothing selected" and the middle
        // column went empty; clearing the filter never brought the chat back.
        SessionRecord parser = chat("/src/alpha", "Fix the parser", 1);
        SessionRecord docs = chat("/src/alpha", "docs", 2);
        FxTestSupport.runOnFx(() -> {
            Heard heard = new Heard();
            AdeSessionList list = new AdeSessionList(heard, null);
            list.setRecords(List.of(parser, docs));
            assertTrue(list.select(parser.id()));
            heard.selected.clear();
            TextField filter = (TextField) list.lookup(".ade-session-filter");
            filter.setText("docs");
            assertTrue(heard.selected.isEmpty(), "a chat only filtered out stays shown: " + heard.selected);
            assertNull(list.selected());
            filter.setText("");
            assertNotNull(list.selected());
            assertEquals(parser.id(), list.selected().id(), "it comes back selected");

            // A chat that leaves the catalog does clear the middle column.
            heard.selected.clear();
            list.setRecords(List.of(docs));
            assertEquals(java.util.Collections.singletonList(null), heard.selected);
        });
    }

    @Test
    void tabIntoTheListOutlinesTheFirstChatNotAHeading() throws Exception {
        // Smoke F1: Tab from the filter put the focus in the list with nothing to show it.
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(chat("/src/alpha", "one", 1), chat("/src/alpha", "two", 2)));
            Scene scene = new Scene(list, 320, 400);
            scene.getStylesheets()
                    .add(AdeSessionListFxTest.class
                            .getResource("/com/editora/styles/app.css")
                            .toExternalForm());
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();
            try {
                TextField filter = (TextField) list.lookup(".ade-session-filter");
                filter.requestFocus();
                assertTrue(filter.requestFocusTraversal(TraversalDirection.NEXT));
                javafx.scene.control.ListView<?> view = (javafx.scene.control.ListView<?>) list.lookup(".ade-sessions");
                assertTrue(view.isFocused(), "Tab reaches the list");
                assertTrue(view.isFocusVisible());
                assertEquals(1, list.focusedIndex(), "the first chat, past its project heading");
                assertNull(list.selected(), "focus alone shows no chat");
                list.applyCss();
                list.layout();
                ListCell<?> focused = null;
                for (javafx.scene.Node n : view.lookupAll(".list-cell")) {
                    if (n instanceof ListCell<?> cell && cell.getIndex() == 1) {
                        focused = cell;
                    }
                }
                assertNotNull(focused);
                assertTrue(hasOutline(focused), "the focused row is outlined from the keyboard");
            } finally {
                stage.hide();
            }
        });
    }

    private static boolean hasOutline(Region region) {
        return region.getBorder() != null
                && !region.getBorder().getStrokes().isEmpty()
                && region.getBorder().getStrokes().get(0).getTopStroke() instanceof Color c
                && c.getOpacity() == 1
                && region.getBorder().getStrokes().get(0).getWidths().getTop() >= 1;
    }
}
