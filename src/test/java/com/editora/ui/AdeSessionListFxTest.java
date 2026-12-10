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

import static com.editora.i18n.Messages.tr;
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

    private static final String OTHER = "# " + tr("ade.sessions.otherFolders");

    @Test
    void withNoIdeProjectTheFoldersAreOtherFoldersTheOneUsedLastFirstAndPinnedFirstInAFolder() {
        List<SessionRecord> all = List.of(
                chat("/src/alpha", "old alpha", 50),
                chat("/src/beta", "beta", 5),
                chat("/src/alpha", "new alpha", 10),
                chat("/src/alpha", "pinned alpha", 90).withPinned(true));
        assertEquals(
                List.of(OTHER, "# /src/beta", "beta", "# /src/alpha", "pinned alpha", "new alpha", "old alpha"),
                labels(AdeSessionList.rows(all, null, false)));
    }

    @Test
    void theFilterMatchesTitleFolderOrBranchInAnyCase() {
        List<SessionRecord> all = List.of(
                chat("/src/alpha", "Fix the parser", 1),
                chat("/src/beta", "docs", 2),
                chat("/src/gamma", "other", 3).withWorktree("/w/g", "feat/Parser-speed", "master"));
        assertEquals(
                List.of(OTHER, "# /src/alpha", "Fix the parser", "# /src/gamma", "other"),
                labels(AdeSessionList.rows(all, "  PARSER ", false)));
        assertEquals(List.of(OTHER, "# /src/beta", "docs"), labels(AdeSessionList.rows(all, "beta", false)));
        assertTrue(AdeSessionList.rows(all, "nothing like it", false).isEmpty());
    }

    @Test
    void archivedChatsShowOnlyInTheArchivedView() {
        List<SessionRecord> all = List.of(
                chat("/src/alpha", "live", 1), chat("/src/alpha", "gone", 2).withArchived(true));
        assertEquals(List.of(OTHER, "# /src/alpha", "live"), labels(AdeSessionList.rows(all, null, false)));
        assertEquals(List.of(OTHER, "# /src/alpha", "gone"), labels(AdeSessionList.rows(all, null, true)));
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

    /**
     * Decision 8: sorted by status, the chats are grouped Needs you, Working, Ready to merge, Done, in that order and
     * only the groups that have chats. Ready to merge is a done chat whose worktree branch has commits its base does
     * not ({@code ready}, worked out by {@link AdeReadyToMerge}); a failed chat wants you too; pinned lead a group.
     */
    @Test
    void sortedByStatusTheChatsAreInLifecycleGroups() {
        SessionRecord waiting = chat("/src/alpha", "waiting", 5).withStatus(SessionRecord.Status.NEEDS_YOU);
        SessionRecord failed = chat("/src/beta", "failed", 1).withStatus(SessionRecord.Status.FAILED);
        SessionRecord working = chat("/src/beta", "working", 3).withStatus(SessionRecord.Status.WORKING);
        SessionRecord merge = chat("/src/alpha", "merge me", 8)
                .withStatus(SessionRecord.Status.DONE)
                .withWorktree("/w/a", "agent/a", "main");
        SessionRecord done = chat("/src/alpha", "done", 2).withStatus(SessionRecord.Status.DONE);
        SessionRecord idle = chat("/src/beta", "idle", 9);
        SessionRecord pinned = chat("/src/beta", "pinned", 20)
                .withStatus(SessionRecord.Status.DONE)
                .withPinned(true);
        List<SessionRecord> all = List.of(waiting, failed, working, merge, done, idle, pinned);
        assertEquals(
                List.of(
                        "# " + tr("ade.sessions.lifecycle.needsYou"),
                        "failed",
                        "waiting",
                        "# " + tr("ade.sessions.lifecycle.working"),
                        "working",
                        "# " + tr("ade.sessions.lifecycle.readyToMerge"),
                        "merge me",
                        "# " + tr("ade.sessions.lifecycle.done"),
                        "pinned",
                        "done",
                        "idle"),
                labels(AdeSessionList.rows(all, null, false, AdeSessionList.Sort.STATUS, Set.of(merge.id()))));
        // Not ready (no unmerged commits, or not worked out yet): it is plain Done.
        List<String> notReady = labels(AdeSessionList.rows(all, null, false, AdeSessionList.Sort.STATUS, Set.of()));
        assertFalse(notReady.contains("# " + tr("ade.sessions.lifecycle.readyToMerge")), notReady.toString());
        // Ready only counts for a done chat: one listed ready while it works again is Working.
        assertEquals(
                AdeSessionList.Lifecycle.WORKING,
                AdeSessionList.lifecycleOf(merge.withStatus(SessionRecord.Status.WORKING), Set.of(merge.id())));
        // Sorted by project, today's grouping is kept.
        assertEquals(
                labels(AdeSessionList.rows(all, null, false)),
                labels(AdeSessionList.rows(all, null, false, AdeSessionList.Sort.PROJECT, Set.of(merge.id()))));
        // The filter and the archived view apply as they do by project.
        assertEquals(
                List.of("# " + tr("ade.sessions.lifecycle.working"), "working"),
                labels(AdeSessionList.rows(all, "WORK", false, AdeSessionList.Sort.STATUS, Set.of())));
    }

    @Test
    void theSortButtonFlipsTheGroupingAndSaysSo() throws Exception {
        SessionRecord waiting = chat("/src/alpha", "waiting", 5).withStatus(SessionRecord.Status.NEEDS_YOU);
        SessionRecord done = chat("/src/beta", "done", 1).withStatus(SessionRecord.Status.DONE);
        FxTestSupport.runOnFx(() -> {
            List<AdeSessionList.Sort> heard = new ArrayList<>();
            Heard actions = new Heard() {
                @Override
                public void sortChanged(AdeSessionList.Sort sort) {
                    heard.add(sort);
                }
            };
            AdeSessionList list = new AdeSessionList(actions, null);
            list.setSort(AdeSessionList.Sort.STATUS);
            list.setRecords(List.of(waiting, done));
            assertEquals(List.of("waiting", "done"), titles(list.shownChats()), "Needs you first");
            javafx.scene.control.Button sort = (javafx.scene.control.Button) list.lookup(".ade-session-sort");
            assertEquals(tr("ade.sessions.sort.toProject"), sort.getAccessibleText());
            sort.fire();
            assertEquals(AdeSessionList.Sort.PROJECT, list.sort());
            assertEquals(List.of(AdeSessionList.Sort.PROJECT), heard, "the choice is handed on to be kept");
            assertEquals(List.of("waiting", "done"), titles(list.shownChats()), "Needs you on top of the projects");
            assertEquals(tr("ade.sessions.sort.toStatus"), sort.getAccessibleText());
            // Who is ready to merge matters only to the status sort, and regroups it.
            list.setSort(AdeSessionList.Sort.STATUS);
            list.setReadyToMerge(Set.of(done.id()));
            assertTrue(list.rows().stream()
                    .anyMatch(r -> r instanceof AdeSessionList.Group g
                            && g.lifecycle() == AdeSessionList.Lifecycle.READY_TO_MERGE));
        });
    }

    @Test
    void theSortSettingIsReadLeniently() {
        assertEquals(AdeSessionList.Sort.PROJECT, AdeSessionList.Sort.of("project"));
        assertEquals(AdeSessionList.Sort.STATUS, AdeSessionList.Sort.of("status"));
        assertEquals(AdeSessionList.Sort.PROJECT, AdeSessionList.Sort.of(null), "project is the default");
        assertEquals(AdeSessionList.Sort.PROJECT, AdeSessionList.Sort.of("by-mood"));
        assertEquals("project", AdeSessionList.Sort.PROJECT.id());
    }

    private static List<String> titles(List<SessionRecord> records) {
        return records.stream().map(SessionRecord::title).toList();
    }

    /** Actions that only record what the list selected: {@code null} for "nothing". */
    private static class Heard implements AdeSessionList.Actions {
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

    /** M6 check P6 (Pauta ACC-02): unread was drawn bold and never said. */
    @Test
    void anUnreadRowSaysSoToAScreenReader() throws Exception {
        SessionRecord unread = chat("/src/alpha", "fresh news", 1).withUnread(true);
        SessionRecord read = chat("/src/alpha", "old news", 2).withPinned(true);
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(unread, read));
            Stage stage = styledStage(list, 320);
            try {
                String said = cellText(list, "fresh news");
                assertEquals(
                        said,
                        tr(
                                "ade.session.accessibleUnread",
                                "fresh news",
                                tr("ade.status.idle"),
                                AdeSessionList.detail(unread, System.currentTimeMillis())));
                String other = cellText(list, "old news");
                assertTrue(
                        other.startsWith("old news, " + tr("ade.status.idle") + ", " + tr("ade.session.pinned")),
                        "a read row is not called unread; pinned is said: " + other);
            } finally {
                stage.hide();
            }
        });
    }

    /** M6 check S9: while its folder's trust question is open, a new chat sat under Done. */
    @Test
    void aChatAskingForTrustWaitsOnYou() throws Exception {
        SessionRecord fresh = chat("/src/alpha", "new one", 1);
        assertEquals(
                List.of("# " + tr("ade.sessions.lifecycle.needsYou"), "new one"),
                labels(AdeSessionList.rows(
                        List.of(fresh), null, false, AdeSessionList.Sort.STATUS, Set.of(), Set.of(fresh.id()))));
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setSort(AdeSessionList.Sort.STATUS);
            list.setRecords(List.of(fresh));
            list.setAsking(Set.of(fresh.id()));
            assertEquals(SessionRecord.Status.NEEDS_YOU, list.shownStatus(fresh));
            assertEquals(AdeSessionList.Lifecycle.NEEDS_YOU, groupOf(list.rows()));
            list.setAsking(Set.of());
            assertEquals(AdeSessionList.Lifecycle.DONE, groupOf(list.rows()), "answered: back to what it is");
        });
    }

    /** M6 check S14: typing in the list doubled the first key ("smoke" → "ssmoke") and dropped "#". */
    @Test
    void typingInTheListFiltersWithEveryKeyOnce() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(chat("/src/alpha", "smoke test", 1), chat("/src/alpha", "#echo", 2)));
            Stage stage = styledStage(list, 320);
            try {
                javafx.scene.control.ListView<?> view = (javafx.scene.control.ListView<?>) list.lookup(".ade-sessions");
                TextField filter = (TextField) list.lookup(".ade-session-filter");
                view.requestFocus();
                type(list.getScene(), "smoke");
                assertEquals("smoke", filter.getText());
                assertTrue(filter.isFocused(), "the focus went to the filter");
                assertEquals(List.of("smoke test"), titles(list.shownChats()));
                filter.setText("");
                view.requestFocus();
                type(list.getScene(), "#echo");
                assertEquals("#echo", filter.getText());
            } finally {
                stage.hide();
            }
        });
    }

    /** Types {@code text} as a keyboard does: press, typed, release, each to the focus owner of the moment. */
    private static void type(Scene scene, String text) {
        for (char ch : text.toCharArray()) {
            String s = String.valueOf(ch);
            javafx.scene.input.KeyCode code =
                    javafx.scene.input.KeyCode.getKeyCode(s.toUpperCase(java.util.Locale.ROOT));
            if (code == null) {
                code = javafx.scene.input.KeyCode.UNDEFINED;
            }
            boolean shift = ch == '#';
            javafx.event.Event.fireEvent(
                    scene.getFocusOwner(),
                    new javafx.scene.input.KeyEvent(
                            javafx.scene.input.KeyEvent.KEY_PRESSED,
                            javafx.scene.input.KeyEvent.CHAR_UNDEFINED,
                            s,
                            code,
                            shift,
                            false,
                            false,
                            false));
            javafx.event.Event.fireEvent(
                    scene.getFocusOwner(),
                    new javafx.scene.input.KeyEvent(
                            javafx.scene.input.KeyEvent.KEY_TYPED,
                            s,
                            "",
                            javafx.scene.input.KeyCode.UNDEFINED,
                            shift,
                            false,
                            false,
                            false));
            javafx.event.Event.fireEvent(
                    scene.getFocusOwner(),
                    new javafx.scene.input.KeyEvent(
                            javafx.scene.input.KeyEvent.KEY_RELEASED,
                            javafx.scene.input.KeyEvent.CHAR_UNDEFINED,
                            s,
                            code,
                            shift,
                            false,
                            false,
                            false));
        }
    }

    private static AdeSessionList.@Nullable Lifecycle groupOf(List<AdeSessionList.Row> rows) {
        return rows.stream()
                .filter(r -> r instanceof AdeSessionList.Group)
                .map(r -> ((AdeSessionList.Group) r).lifecycle())
                .findFirst()
                .orElse(null);
    }

    private static Stage styledStage(AdeSessionList list, double width) {
        Scene scene = new Scene(list, width, 400);
        scene.getStylesheets()
                .add(AdeSessionListFxTest.class
                        .getResource("/com/editora/styles/app.css")
                        .toExternalForm());
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        list.applyCss();
        list.layout();
        return stage;
    }

    private static String cellText(AdeSessionList list, String title) {
        for (javafx.scene.Node n : list.lookup(".ade-sessions").lookupAll(".list-cell")) {
            if (n instanceof ListCell<?> cell
                    && cell.getItem() instanceof AdeSessionList.Item i
                    && i.record().title().equals(title)) {
                return String.valueOf(cell.getAccessibleText());
            }
        }
        throw new AssertionError("no row " + title);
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
                assertEquals(2, list.focusedIndex(), "the first chat, past Other folders and its folder's heading");
                assertNull(list.selected(), "focus alone shows no chat");
                list.applyCss();
                list.layout();
                ListCell<?> focused = null;
                for (javafx.scene.Node n : view.lookupAll(".list-cell")) {
                    if (n instanceof ListCell<?> cell && cell.getIndex() == 2) {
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
