package com.editora.ui;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javafx.scene.Scene;
import javafx.scene.TraversalDirection;
import javafx.scene.control.Label;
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
     * Decision 3 of docs/ade-projects.md: the By status grouping went. A chat waiting on you or failed leads in Needs
     * you, over the projects; a done chat whose worktree branch has commits its base does not ({@code ready}, worked out
     * by {@link AdeReadyToMerge}) says so with its glyph and its spoken status, in its project.
     */
    @Test
    void needsYouLeadsAndReadyToMergeIsTheRowsGlyph() throws Exception {
        SessionRecord waiting = chat("/src/alpha", "waiting", 5).withStatus(SessionRecord.Status.NEEDS_YOU);
        SessionRecord failed = chat("/src/beta", "failed", 1)
                .withStatus(SessionRecord.Status.FAILED)
                .withUnread(true);
        SessionRecord merge = chat("/src/alpha", "merge me", 8)
                .withStatus(SessionRecord.Status.DONE)
                .withWorktree("/w/a", "agent/a", "main");
        SessionRecord working = chat("/src/alpha", "working", 3).withStatus(SessionRecord.Status.WORKING);
        List<SessionRecord> all = List.of(waiting, failed, merge, working);
        assertEquals(
                List.of(
                        "# " + tr("ade.sessions.needsYou"),
                        "failed",
                        "waiting",
                        OTHER,
                        "# /src/beta", // its failed chat is the newest: its heading stays, its count keeps it
                        "# /src/alpha",
                        "working",
                        "merge me"),
                labels(AdeSessionList.rows(all, null, false)));
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            assertNull(list.lookup(".ade-session-sort"), "no sort button: one way to read the sidebar");
            list.setRecords(all);
            list.setReadyToMerge(Set.of(merge.id(), working.id()));
            assertTrue(list.readyToMerge(merge));
            assertFalse(list.readyToMerge(working), "ready only counts for a done chat; this one works again");
            Stage stage = styledStage(list, 320, 800); // every row drawn
            try {
                list.applyCss();
                list.layout();
                assertTrue(
                        cellText(list, "merge me").contains(tr("ade.sessions.readyToMerge")),
                        "said, not only drawn: " + cellText(list, "merge me"));
                assertTrue(cellText(list, "working").contains(tr("ade.status.working")));
                Label glyph = (Label) cellOf(list, "merge me").lookup(".ade-session-status");
                assertEquals(AdeSessionList.READY_TO_MERGE_GLYPH, glyph.getText());
                assertTrue(glyph.getStyleClass().contains("ade-status-ready-to-merge"));
                list.setReadyToMerge(Set.of());
                list.layout();
                glyph = (Label) cellOf(list, "merge me").lookup(".ade-session-status"); // the rows are drawn again
                assertEquals(AdeSessionList.glyph(SessionRecord.Status.DONE), glyph.getText(), "not ready: plain done");
            } finally {
                stage.hide();
            }
        });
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

    /**
     * ADE review 2026-12-10: the rows' ages did not tick ("3 minutes ago" for a quarter of an hour, until the list was
     * rebuilt). They are drawn again on a timer while the list's window shows, and the timer stops once it is hidden.
     */
    @Test
    void theRowsAgesTickWhileTheListShows() throws Exception {
        SessionRecord hello = chat("/src/alpha", "hello", 3);
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            long[] now = {NOW};
            list.clock = () -> now[0];
            list.setRecords(List.of(hello));
            assertFalse(list.agesTicking(), "not on screen: no timer");
            Stage stage = styledStage(list, 320);
            try {
                assertTrue(list.agesTicking(), "on screen: the ages tick");
                String before = cellText(list, "hello");
                assertTrue(before.contains(AdeSessionList.detail(hello, NOW)), before);
                now[0] = NOW + 15 * 60_000L;
                list.tickAges();
                list.applyCss();
                list.layout();
                String after = cellText(list, "hello");
                assertTrue(after.contains(AdeSessionList.detail(hello, now[0])), after);
                assertFalse(before.equals(after), "the age moved on: " + after);
            } finally {
                stage.hide();
            }
            assertFalse(list.agesTicking(), "hidden: the timer stops");
        });
    }

    /** ADE review 2026-12-10, U11: "No sessions yet" sat mid-height against the left edge. */
    @Test
    void theEmptyListsTextIsCentred() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            javafx.scene.control.ListView<?> view = (javafx.scene.control.ListView<?>) list.lookup(".ade-sessions");
            Label empty = (Label) view.getPlaceholder();
            assertNotNull(empty);
            assertEquals(javafx.scene.text.TextAlignment.CENTER, empty.getTextAlignment());
            assertEquals(javafx.geometry.Pos.CENTER, empty.getAlignment());
        });
    }

    /**
     * #2255 review, P6: the folds are kept in the order folded, so the store's cut to the newest
     * {@link com.editora.config.AdeWindowState#MAX_COLLAPSED_GROUPS} keeps the newest, not the alphabetically first.
     */
    @Test
    void theFoldsAreKeptInTheOrderFoldedAndTheStoreKeepsTheNewest() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            int max = com.editora.config.AdeWindowState.MAX_COLLAPSED_GROUPS;
            List<String> folded = new ArrayList<>();
            for (int i = max; i >= 0; i--) { // the oldest fold sorts last
                folded.add(String.format("f:/src/k%04d", i));
            }
            list.setFolds(folded, false);
            assertEquals(folded, list.collapsedKeys(), "in the order folded");
            com.editora.config.AdeWindowState state = new com.editora.config.AdeWindowState();
            state.collapsedGroups = list.collapsedKeys();
            state.sanitize();
            assertEquals(max, state.collapsedGroups.size());
            assertTrue(state.collapsedGroups.contains("f:/src/k0000"), "the newest fold is kept");
            assertFalse(state.collapsedGroups.contains(String.format("f:/src/k%04d", max)), "the oldest is cut");
        });
    }

    /**
     * #2255 review, P5: the sidebar looks at no disk on the FX thread. A project list is placed by the paths as
     * written at once; the real paths are looked up on a thread of their own, and a chat whose folder is the real path
     * of a symlinked root moves under the project when they come back.
     */
    @Test
    void theRealPathsAreLookedUpOffTheFxThreadAndPlaceTheChatsWhenTheyComeBack(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        java.nio.file.Path real = java.nio.file.Files.createDirectories(dir.resolve("real/torrenta"));
        java.nio.file.Path link = dir.resolve("link");
        try {
            java.nio.file.Files.createSymbolicLink(link, real);
        } catch (java.io.IOException | UnsupportedOperationException e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "no symlinks here: " + e);
        }
        com.editora.config.Project torrenta = new com.editora.config.Project("t", "Torrenta", link.toString());
        SessionRecord inReal = chat(real.toString(), "in the real folder", 1);
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            List<Runnable> held = new ArrayList<>();
            list.resolveOn = held::add;
            List<Runnable> back = new ArrayList<>();
            list.fxThread = back::add;
            list.setRecords(List.of(inReal));
            list.setProjects(List.of(torrenta), Set.of());
            assertEquals(1, held.size(), "the look-up waits on its own thread");
            assertEquals(null, list.projectOf(inReal), "placed by the path as written meanwhile");
            Thread lookUp = new Thread(held.removeFirst());
            lookUp.start();
            try {
                lookUp.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            assertEquals(null, list.projectOf(inReal), "not swapped in off the FX thread");
            assertEquals(1, back.size(), "handed back to the FX thread");
            back.removeFirst().run();
            assertEquals(torrenta, list.projectOf(inReal), "the real path came back: under the project");
            assertEquals("# Torrenta", labels(list.rows()).getFirst());
            list.setRecords(List.of(inReal));
            assertTrue(held.isEmpty(), "a folder already looked up is not looked up again");
        });
    }

    /** M6 check S9: while its folder's trust question is open, a new chat sat under Done. */
    @Test
    void aChatAskingForTrustWaitsOnYou() throws Exception {
        SessionRecord fresh = chat("/src/alpha", "new one", 1);
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(fresh));
            list.setAsking(Set.of(fresh.id()));
            assertEquals(SessionRecord.Status.NEEDS_YOU, list.shownStatus(fresh));
            assertEquals(AdeSessionList.Kind.NEEDS_YOU, groupOf(list.rows()));
            list.setAsking(Set.of());
            assertEquals(AdeSessionList.Kind.OTHER_FOLDERS, groupOf(list.rows()), "answered: back in its folder");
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

    private static AdeSessionList.@Nullable Kind groupOf(List<AdeSessionList.Row> rows) {
        return rows.stream()
                .filter(r -> r instanceof AdeSessionList.Group)
                .map(r -> ((AdeSessionList.Group) r).kind())
                .findFirst()
                .orElse(null);
    }

    private static Stage styledStage(AdeSessionList list, double width) {
        return styledStage(list, width, 400);
    }

    private static Stage styledStage(AdeSessionList list, double width, double height) {
        Scene scene = new Scene(list, width, height);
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

    private static ListCell<?> cellOf(AdeSessionList list, String title) {
        for (javafx.scene.Node n : list.lookup(".ade-sessions").lookupAll(".list-cell")) {
            if (n instanceof ListCell<?> cell
                    && cell.getItem() instanceof AdeSessionList.Item i
                    && i.record().title().equals(title)) {
                return cell;
            }
        }
        throw new AssertionError("no row " + title);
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
