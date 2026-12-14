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
import com.editora.editor.ControlNames;
import com.editora.github.Forge;
import com.editora.github.PrViewParser;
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
                    case AdeSessionList.Proposed p -> "proposed " + p.proposal().title();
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

    /**
     * The row's dot (docs/ade-sessions.md, "The sidebar's rows"): waiting on you, failed, working, unread, done and
     * idle each have a dot of their own shape, its glyph or its fill (ACC-05), and a tooltip that names it. Waiting on
     * you, failed and working win over unread; a read done chat shows a check (P6), a read idle one a hollow dot.
     */
    @Test
    void eachStateHasADotOfItsOwnShape() {
        assertEquals(AdeRowMarks.Dot.NEEDS_YOU, AdeRowMarks.dotOf(SessionRecord.Status.NEEDS_YOU, true));
        assertEquals(AdeRowMarks.Dot.FAILED, AdeRowMarks.dotOf(SessionRecord.Status.FAILED, true));
        assertEquals(AdeRowMarks.Dot.WORKING, AdeRowMarks.dotOf(SessionRecord.Status.WORKING, true));
        assertEquals(AdeRowMarks.Dot.UNREAD, AdeRowMarks.dotOf(SessionRecord.Status.DONE, true));
        assertEquals(AdeRowMarks.Dot.UNREAD, AdeRowMarks.dotOf(SessionRecord.Status.IDLE, true));
        assertEquals(AdeRowMarks.Dot.DONE, AdeRowMarks.dotOf(SessionRecord.Status.DONE, false));
        assertEquals(AdeRowMarks.Dot.IDLE, AdeRowMarks.dotOf(SessionRecord.Status.IDLE, false));
        Set<String> classes = new HashSet<>();
        Set<String> tips = new HashSet<>();
        for (AdeRowMarks.Dot d : EnumSet.complementOf(EnumSet.of(AdeRowMarks.Dot.NONE))) {
            assertTrue(classes.add(d.styleClass()), d + " is drawn its own way");
            assertFalse(d.tooltip().isBlank(), d + " names itself");
            assertTrue(tips.add(d.tooltip()), d + " says its own name");
        }
        assertEquals("!", AdeRowMarks.Dot.NEEDS_YOU.glyph());
        assertEquals("×", AdeRowMarks.Dot.FAILED.glyph());
        assertEquals("✓", AdeRowMarks.Dot.DONE.glyph());
        assertEquals("", AdeRowMarks.Dot.NONE.tooltip());
    }

    /** P6: an idle row's meta line is its branch, then when it was used; pinned is a mark, not words in the line. */
    @Test
    void theMetaLineSaysBranchThenAge() {
        SessionRecord r = chat("/src/alpha", "t", 3).withPinned(true).withWorktree("/w/a", "feat/x", "master");
        String line = AdeSessionList.detail(r, NOW);
        String age = AgentCoordinator.relativeTimeLabel(r.updatedAt() / 1000, NOW / 1000);
        assertEquals("feat/x · " + age, line);
        assertFalse(line.contains(AcpAgentRegistry.AgentDef.CLAUDE.displayName()), line);
        assertEquals(age, AdeSessionList.detail(chat("/src/alpha", "t", 3), NOW), "no branch: the age alone");
    }

    /**
     * Decision 3 of docs/ade-projects.md: the By status grouping went. A chat waiting on you or failed leads in Needs
     * you, over the projects; a done chat whose worktree branch has commits its base does not ({@code ready}, worked out
     * by {@link AdeReadyToMerge}) says so with a check badge and its spoken status, in its project.
     */
    @Test
    void needsYouLeadsAndReadyToMergeIsTheRowsBadge() throws Exception {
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
                assertNull(list.lookup(".ade-session-status"), "one glyph: AdeRowIndicators says it");
                AdeRowIndicators marks = list.marksOf(merge.id());
                assertNotNull(marks);
                assertTrue(marks.readyBadge(), "ready to merge: the check badge");
                assertTrue(marks.pr.isVisible(), "with no pull request, a branch carries the badge");
                assertEquals(AdeRowIndicators.BRANCH, marks.iconPath());
                assertEquals(tr("ade.sessions.readyToMerge"), ControlNames.tipText(marks.pr));
                list.setReadyToMerge(Set.of());
                list.layout();
                assertFalse(marks.readyBadge(), "not ready: no badge");
                assertFalse(marks.pr.isVisible(), "and no pull request: no icon");
                assertTrue(cellText(list, "merge me").contains(tr("ade.status.done")), "plain done");
            } finally {
                stage.hide();
            }
        });
    }

    private static List<String> titles(List<SessionRecord> records) {
        return records.stream().map(SessionRecord::title).toList();
    }

    /**
     * Every row of the sidebar's right-click menus has an icon, as the IDE's menus do: a chat's, an archived chat's
     * and a heading's. A row that flips (Pin and Unpin, Mark as Read and Unread, Archive and Unarchive, Collapse and
     * Expand) draws the icon of what it does now. The Auto-fix check item has its tick instead.
     */
    @Test
    void everyRowOfTheSidebarsMenusHasAnIconThatFollowsWhatItDoes() throws Exception {
        SessionRecord plain = chat("/src/alpha", "plain", 1).withPullRequest(1, "github");
        SessionRecord flipped =
                chat("/src/alpha", "flipped", 2).withPinned(true).withUnread(true);
        SessionRecord archived = chat("/src/alpha", "archived", 3).withArchived(true);
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(plain, flipped, archived));
            Stage stage = styledStage(list, 320);
            try {
                list.applyCss();
                list.layout();
                assertTrue(list.select(plain.id()));
                List<javafx.scene.control.MenuItem> rows = list.menuRowsForTest();
                assertEveryRowHasAnIcon(rows);
                assertEquals(glyph(Icons.pin()), glyphOf(rows, "ade.session.pin"));
                assertEquals(glyph(Icons.markUnread()), glyphOf(rows, "ade.session.markUnread"));
                assertEquals(glyph(Icons.archive()), glyphOf(rows, "ade.session.archive"));
                assertEquals(glyph(Icons.markDone()), glyphOf(rows, "ade.session.markDone"));
                assertTrue(rows.stream().anyMatch(i -> i instanceof javafx.scene.control.CheckMenuItem));

                assertTrue(list.select(flipped.id()));
                rows = list.menuRowsForTest();
                assertEveryRowHasAnIcon(rows);
                assertEquals(glyph(Icons.unpin()), glyphOf(rows, "ade.session.unpin"));
                assertEquals(glyph(Icons.markRead()), glyphOf(rows, "ade.session.markRead"));

                AdeSessionList.Group heading = list.rows().stream()
                        .filter(r -> r instanceof AdeSessionList.Group g && g.kind().folds && !g.nested())
                        .map(r -> (AdeSessionList.Group) r)
                        .findFirst()
                        .orElseThrow();
                list.selectForTest(heading);
                rows = List.copyOf(list.menu().getItems());
                assertFalse(rows.isEmpty());
                assertEveryRowHasAnIcon(rows);
                assertEquals(glyph(Icons.collapse()), glyphOf(rows, "ade.sessions.menu.collapse"));

                list.setArchivedView(true);
                assertTrue(list.select(archived.id()));
                rows = list.menuRowsForTest();
                assertEveryRowHasAnIcon(rows);
                assertEquals(glyph(Icons.unarchive()), glyphOf(rows, "ade.session.unarchive"));
                assertEquals(glyph(Icons.trash()), glyphOf(rows, "ade.session.delete"));
            } finally {
                stage.hide();
            }
        });
    }

    private static void assertEveryRowHasAnIcon(List<javafx.scene.control.MenuItem> rows) {
        for (javafx.scene.control.MenuItem row : rows) {
            if (row instanceof javafx.scene.control.SeparatorMenuItem
                    || row instanceof javafx.scene.control.CheckMenuItem) {
                continue;
            }
            assertNotNull(row.getGraphic(), row.getText() + " has an icon");
        }
    }

    private static String glyphOf(List<javafx.scene.control.MenuItem> rows, String key) {
        return glyph(rows.stream()
                .filter(i -> tr(key).equals(i.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row " + key))
                .getGraphic());
    }

    /** The path an {@link Icons} glyph draws, to tell two icons apart. */
    static String glyph(javafx.scene.@Nullable Node icon) {
        assertNotNull(icon, "an icon");
        javafx.scene.Node path =
                icon instanceof javafx.scene.Group g ? g.getChildren().getFirst() : icon;
        return ((javafx.scene.shape.SVGPath) path).getContent();
    }

    /** Actions that only record what the list selected: {@code null} for "nothing". */
    private static class Heard implements AdeSessionList.Actions {
        final List<@Nullable String> selected = new ArrayList<>();
        final List<String> prs = new ArrayList<>();

        @Override
        public void showPr(SessionRecord record) {
            prs.add(record.title());
        }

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

        final List<String> autofix = new ArrayList<>();

        @Override
        public void toggleAutofix(SessionRecord record) {
            autofix.add(record.title());
        }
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
                        other.startsWith("old news, " + tr("ade.status.idle") + ", ")
                                && other.endsWith(", " + tr("ade.session.pinned")),
                        "a read row is not called unread; pinned is said, not only drawn: " + other);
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
        scene.getStylesheets().addAll(AdeChrome.sheets());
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
            scene.getStylesheets().addAll(AdeChrome.sheets());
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

    // --- the row's state glyph (docs/ade-sessions.md, "The sidebar's rows")
    // -------------------------------------

    /** What the window's watch read for {@code r}: {@code status}, the read done. */
    private static AdePrWatch.Snapshot read(SessionRecord r, AdePr.Status status) {
        return new AdePrWatch.Snapshot(
                r, java.nio.file.Path.of(r.projectFolder()), null, AdePr.Where.on(Forge.GITHUB), status, false);
    }

    private static AdePr.Status draft(int number) {
        PrViewParser.PrDetail pr = new PrViewParser.PrDetail(
                number, "Draft", "", "me", "main", "agent/fix", "OPEN", "", 0, 0, "abc", true);
        return new AdePr.Status(pr, List.of(), List.of(), "");
    }

    private static String prTip(int number, String state, @Nullable String checks) {
        String head = tr("ade.sessions.pr.tooltip", "#" + number, tr("ade.sessions.pr." + state));
        return checks == null ? head : tr("ade.pr.banner.checks", head, tr("ade.sessions.pr.checks." + checks));
    }

    /**
     * A row whose chat has an open, merged, closed or draft pull request shows that state's icon (a shape of its own),
     * its style class and its tooltip, "PR #1 · open · checks passing", which its accessible text says too.
     */
    @Test
    void aRowShowsItsPullRequestsStateAsItsIconStyleAndTooltip() throws Exception {
        SessionRecord open = chat("/src/alpha", "open one", 1).withPullRequest(1, "github");
        SessionRecord merged = chat("/src/alpha", "merged one", 2).withPullRequest(2, "github");
        SessionRecord closed = chat("/src/alpha", "closed one", 3).withPullRequest(3, "github");
        SessionRecord drafted = chat("/src/alpha", "draft one", 4).withPullRequest(4, "github");
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(open, merged, closed, drafted));
            Stage stage = styledStage(list, 320);
            try {
                list.prSeen(read(open, FakePrHost.open(1, FakePrHost.check("build", "pass"))));
                list.prSeen(read(merged, FakePrHost.withState(2, "MERGED")));
                list.prSeen(read(closed, FakePrHost.withState(3, "CLOSED", FakePrHost.check("build", "fail"))));
                list.prSeen(read(drafted, draft(4)));
                list.applyCss();
                list.layout();
                Set<String> shapes = new HashSet<>();
                record Want(SessionRecord r, AdeRowMarks.PrState state, String tip) {}
                for (Want w : List.of(
                        new Want(open, AdeRowMarks.PrState.OPEN, prTip(1, "open", "passing")),
                        new Want(merged, AdeRowMarks.PrState.MERGED, prTip(2, "merged", null)),
                        new Want(closed, AdeRowMarks.PrState.CLOSED, prTip(3, "closed", "failing")),
                        new Want(drafted, AdeRowMarks.PrState.DRAFT, prTip(4, "draft", null)))) {
                    AdeRowIndicators marks = list.marksOf(w.r().id());
                    assertNotNull(marks, w.r().title());
                    assertTrue(marks.pr.isVisible(), w.r().title() + " shows its pull request");
                    assertEquals(AdeRowIndicators.path(w.state()), marks.iconPath(), w.r().title());
                    assertTrue(shapes.add(marks.iconPath()), w.state() + " has a shape of its own");
                    javafx.scene.Node icon = marks.lookup(".ade-pr-icon");
                    assertTrue(
                            icon.getStyleClass().contains(w.state().styleClass()),
                            icon.getStyleClass().toString());
                    assertEquals(w.tip(), ControlNames.tipText(marks.pr));
                    assertEquals(w.tip(), marks.pr.getAccessibleText());
                    assertTrue(cellText(list, w.r().title()).endsWith(", " + w.tip()), cellText(list, w.r().title()));
                }
                list.setReadyToMerge(Set.of(open.id()));
                assertEquals(
                        tr("ade.pr.banner.checks", prTip(1, "open", "passing"), tr("ade.sessions.readyToMerge")),
                        ControlNames.tipText(list.marksOf(open.id()).pr),
                        "ready to merge, with its pull request: both said");
                assertTrue(list.marksOf(open.id()).readyBadge());
            } finally {
                stage.hide();
            }
        });
        assertEquals(
                AdeRowMarks.Checks.PENDING,
                AdeRowMarks.Checks.of(new com.editora.github.ChecksParser.ChecksSummary(2, 0, 1, 0)));
        assertEquals(
                AdeRowMarks.Checks.NONE,
                AdeRowMarks.Checks.of(new com.editora.github.ChecksParser.ChecksSummary(0, 0, 0, 3)));
        assertEquals(
                AdeRowMarks.PrState.DRAFT,
                AdeRowMarks.stateOf(new PrViewParser.PrDetail(1, "", "", "", "", "", "DRAFT", "", 0, 0)));
        assertEquals(Forge.GITLAB, AdeRowMarks.forge("gitlab"));
        assertNull(AdeRowMarks.forge("nowhere"));
        assertNull(AdeRowMarks.forge(null));
    }

    /**
     * Auto-fix's wrench on a row with a pull request (docs/ade-autofix.md, "The sidebar row", AF4): on, ringed while
     * an Auto-fix turn runs, struck through when paused or stopped, none when the user turned it off. The tooltip and
     * the row's accessible text say it (not colour alone), and a turn starting draws that row alone.
     */
    @Test
    void autofixsWrenchSaysOnFixingPausedOrStoppedAndOnlyItsRowIsDrawnAgain() throws Exception {
        com.editora.session.AutofixRecord on = com.editora.session.AutofixRecord.OFF.turnedOn(1);
        SessionRecord watching =
                chat("/src/alpha", "watching", 1).withPullRequest(1, "github").withAutofix(on);
        SessionRecord paused = chat("/src/alpha", "paused", 2)
                .withPullRequest(2, "github")
                .withAutofix(on.withState(
                        com.editora.session.AutofixRecord.State.PAUSED,
                        "ade.autofix.paused.perHour",
                        List.of("3", "10:00")));
        SessionRecord stopped = chat("/src/alpha", "stopped", 3)
                .withPullRequest(3, "github")
                .withAutofix(on.turnedOff(
                        com.editora.session.AutofixRecord.State.STOPPED, "ade.autofix.stopped.forcePush", List.of()));
        SessionRecord off = chat("/src/alpha", "off", 4)
                .withPullRequest(4, "github")
                .withAutofix(on.turnedOff(com.editora.session.AutofixRecord.State.STOPPED, "", List.of()));
        SessionRecord noPr = chat("/src/alpha", "no pr", 5).withAutofix(on);
        Heard heard = new Heard();
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(heard, null);
            list.setRecords(List.of(watching, paused, stopped, off, noPr));
            Stage stage = styledStage(list, 320);
            try {
                list.applyCss();
                list.layout();
                record Want(SessionRecord r, AdeRowMarks.Autofix fix, boolean struck) {}
                for (Want w : List.of(
                        new Want(watching, AdeRowMarks.Autofix.ON, false),
                        new Want(paused, AdeRowMarks.Autofix.PAUSED, true),
                        new Want(stopped, AdeRowMarks.Autofix.STOPPED, true),
                        new Want(off, AdeRowMarks.Autofix.NONE, false))) {
                    AdeRowIndicators marks = list.marksOf(w.r().id());
                    assertNotNull(marks, w.r().title());
                    assertEquals(w.fix(), marks.shownAutofix(), w.r().title());
                    assertEquals(w.struck(), marks.autofixStruck(), w.r().title());
                    AdeRowMarks.Pr pull = list.prOf(w.r());
                    assertEquals(AdeRowIndicators.tip(pull, false, w.fix()), ControlNames.tipText(marks.pr));
                    if (w.fix() == AdeRowMarks.Autofix.NONE) {
                        assertFalse(cellText(list, w.r().title()).contains("Auto-fix"), w.r().title());
                    } else {
                        assertTrue(
                                ControlNames.tipText(marks.pr).endsWith(w.fix().words()),
                                ControlNames.tipText(marks.pr));
                        assertTrue(
                                cellText(list, w.r().title())
                                        .endsWith(", " + w.fix().words()),
                                "said, not colour alone: " + cellText(list, w.r().title()));
                        assertTrue(marks.lookup(".ade-autofix-badge")
                                .getStyleClass()
                                .contains(w.fix().styleClass()));
                    }
                }
                assertEquals(
                        AdeRowMarks.Autofix.NONE, list.marksOf(noPr.id()).shownAutofix(), "no pull request: no wrench");

                int drawn = list.rowsDrawn();
                int redrawn = list.rowsRedrawn();
                AdeRowIndicators other = list.marksOf(paused.id());
                list.setAutofixFixing(watching.id(), true);
                assertEquals(redrawn + 1, list.rowsRedrawn(), "one row drawn again");
                assertEquals(drawn, list.rowsDrawn(), "the list drew no row");
                assertTrue(list.autofixFixing(watching.id()));
                assertEquals(
                        AdeRowMarks.Autofix.FIXING, list.marksOf(watching.id()).shownAutofix());
                assertEquals(AdeRowMarks.Autofix.PAUSED, other.shownAutofix(), "the other row is as it was");
                list.setAutofixFixing(watching.id(), true);
                assertEquals(redrawn + 1, list.rowsRedrawn(), "the same state draws nothing");
                list.setAutofixFixing(watching.id(), false);
                assertEquals(redrawn + 2, list.rowsRedrawn());
                assertEquals(AdeRowMarks.Autofix.ON, list.marksOf(watching.id()).shownAutofix());

                // The row's menu: an Auto-fix check item for a chat with a pull request, ticked while it is on.
                assertTrue(list.select(watching.id()));
                javafx.scene.control.CheckMenuItem item = list.menuRowsForTest().stream()
                        .filter(i -> i instanceof javafx.scene.control.CheckMenuItem)
                        .map(i -> (javafx.scene.control.CheckMenuItem) i)
                        .findFirst()
                        .orElseThrow();
                assertEquals(tr("ade.autofix.switch"), item.getText());
                assertTrue(item.isSelected());
                assertEquals(AdeSessions.AUTOFIX_TOGGLE, com.editora.editor.MenuChords.commandOf(item));
                item.fire();
                assertEquals(List.of("watching"), heard.autofix);
                assertTrue(list.select(off.id()));
                assertFalse(list.menuRowsForTest().stream()
                        .filter(i -> i instanceof javafx.scene.control.CheckMenuItem)
                        .map(i -> ((javafx.scene.control.CheckMenuItem) i).isSelected())
                        .findFirst()
                        .orElseThrow());
                assertTrue(list.select(noPr.id()));
                assertTrue(
                        list.menuRowsForTest().stream().noneMatch(i -> i instanceof javafx.scene.control.CheckMenuItem),
                        "no pull request: no Auto-fix row");
            } finally {
                stage.hide();
            }
        });
        assertEquals("", AdeRowMarks.Autofix.NONE.words());
        assertEquals(AdeRowIndicators.tip(null, false), AdeRowIndicators.tip(null, false, AdeRowMarks.Autofix.ON));
    }

    /**
     * No pull request, no icon. A pull request the record names that no watch of this window has read shows dashed,
     * "not read yet". A read under way, or one that failed, keeps what the row showed; a read that finds none takes it
     * away.
     */
    @Test
    void noPullRequestShowsNoIconAndOneNotReadYetShowsItSo() throws Exception {
        SessionRecord none = chat("/src/alpha", "no pr", 1);
        SessionRecord named = chat("/src/alpha", "named pr", 2).withPullRequest(9, "github");
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(none, named));
            Stage stage = styledStage(list, 320);
            try {
                AdeRowIndicators plain = list.marksOf(none.id());
                assertNotNull(plain);
                assertFalse(plain.pr.isVisible(), "no pull request: no icon");
                assertFalse(cellText(list, "no pr").contains("#"), cellText(list, "no pr"));
                list.prSeen(read(none, AdePr.Status.NONE));
                assertFalse(plain.pr.isVisible(), "the forge found none: still none");
                assertNull(list.prOf(none));

                AdeRowIndicators marks = list.marksOf(named.id());
                assertNotNull(marks);
                assertTrue(marks.pr.isVisible());
                assertTrue(marks.lookup(".ade-pr-icon").getStyleClass().contains("ade-pr-unknown"));
                assertEquals(prTip(9, "unknown", null), ControlNames.tipText(marks.pr));

                list.prSeen(read(named, FakePrHost.open(9)));
                assertEquals(AdeRowMarks.PrState.OPEN, marks.shownPr().state());
                list.prSeen(new AdePrWatch.Snapshot(named, null, null, null, AdePr.Status.NONE, true));
                assertEquals(AdeRowMarks.PrState.OPEN, marks.shownPr().state(), "a read under way keeps it");
                list.prSeen(read(named, AdePr.Status.failed("gh: offline")));
                assertEquals(AdeRowMarks.PrState.OPEN, marks.shownPr().state(), "a failed read keeps it");
                list.prSeen(new AdePrWatch.Snapshot(null, null, null, null, AdePr.Status.NONE, false));
                assertEquals(AdeRowMarks.PrState.OPEN, marks.shownPr().state(), "no chat followed: nothing changes");
                list.setRecords(List.of(none));
                list.setRecords(List.of(none, named));
                assertEquals(
                        AdeRowMarks.PrState.UNKNOWN,
                        list.prOf(named).state(),
                        "a chat that left the catalog takes its pull request with it");
            } finally {
                stage.hide();
            }
        });
    }

    /**
     * Unread shows the filled dot and the bold title, and the row still says "unread"; working shows a ring, waiting
     * on you "!", failed "×" and done a check (P6), each with a tooltip, and the row's accessible text names the state.
     */
    @Test
    void theDotSaysUnreadWorkingWaitingOrFailedAndTheRowSaysItToo() throws Exception {
        SessionRecord unread = chat("/src/alpha", "unread one", 1)
                .withStatus(SessionRecord.Status.DONE)
                .withUnread(true);
        SessionRecord working = chat("/src/alpha", "working one", 2).withStatus(SessionRecord.Status.WORKING);
        SessionRecord waiting = chat("/src/alpha", "waiting one", 3).withStatus(SessionRecord.Status.NEEDS_YOU);
        SessionRecord failed = chat("/src/alpha", "failed one", 4).withStatus(SessionRecord.Status.FAILED);
        SessionRecord done = chat("/src/alpha", "done one", 5).withStatus(SessionRecord.Status.DONE);
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.clock = () -> NOW;
            list.setRecords(List.of(unread, working, waiting, failed, done));
            Stage stage = styledStage(list, 320, 800);
            try {
                record Want(SessionRecord r, AdeRowMarks.Dot dot, String said) {}
                for (Want w : List.of(
                        new Want(unread, AdeRowMarks.Dot.UNREAD, tr("ade.status.done")),
                        new Want(working, AdeRowMarks.Dot.WORKING, tr("ade.status.working")),
                        new Want(waiting, AdeRowMarks.Dot.NEEDS_YOU, tr("ade.status.needs_you")),
                        new Want(failed, AdeRowMarks.Dot.FAILED, tr("ade.status.failed")),
                        new Want(done, AdeRowMarks.Dot.DONE, tr("ade.status.done")))) {
                    AdeRowIndicators marks = list.marksOf(w.r().id());
                    assertNotNull(marks, w.r().title());
                    assertEquals(w.dot(), marks.shownDot(), w.r().title());
                    assertTrue(marks.dot.getStyleClass().contains(w.dot().styleClass()), w.r().title());
                    assertEquals(w.dot().glyph(), marks.dot.getText());
                    assertEquals(
                            w.dot() == AdeRowMarks.Dot.NONE ? null : w.dot().tooltip(),
                            ControlNames.tipText(marks.dot),
                            w.r().title());
                    assertTrue(marks.dot.isVisible(), "the dot shows while the pointer is elsewhere");
                    String said = cellText(list, w.r().title());
                    assertTrue(said.startsWith(w.r().title() + ", "), said);
                    assertTrue(said.contains(w.said()), said);
                }
                assertEquals(
                        tr(
                                "ade.session.accessibleUnread",
                                "unread one",
                                tr("ade.status.done"),
                                AdeSessionList.detail(unread, NOW)),
                        cellText(list, "unread one"),
                        "unread is said");
                Label title = (Label) cellOf(list, "unread one").lookup(".ade-session-title");
                assertTrue(title.getStyleClass().contains("ade-session-unread"), "and drawn bold");
            } finally {
                stage.hide();
            }
        });
    }

    /**
     * P6: under the pointer the row's actions show over its end — Pin, Rename, Archive and "…" — out of the Tab order
     * (the keys do each from the list); the state glyph stays. "…" selects the row and opens the row's menu at itself.
     */
    @Test
    void underThePointerTheRowsActionsShowAndMoreOpensTheRowsMenu() throws Exception {
        SessionRecord first = chat("/src/alpha", "first", 1);
        SessionRecord second = chat("/src/alpha", "second", 2).withUnread(true);
        AdeSessionList[] made = new AdeSessionList[1];
        Stage[] shown = new Stage[1];
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(first, second));
            made[0] = list;
            shown[0] = styledStage(list, 320);
            assertFalse(list.rowActionsShown(second.id()), "no pointer: no actions");
            List<javafx.scene.control.Button> buttons = list.rowActionsOf(second.id());
            assertEquals(4, buttons.size());
            assertEquals(tr("ade.sessions.more", "second"), buttons.get(3).getAccessibleText());
            for (javafx.scene.control.Button b : buttons) {
                assertFalse(b.isFocusTraversable(), "the keys do each: F2, Delete, the pin chord, the Menu key");
                assertTrue(b.getStyleClass().contains(AdeChrome.ICON_BUTTON), "an icon button");
                assertFalse(b.getAccessibleText().isBlank(), "each says what it does");
            }
            ListCell<?> cell = cellOf(list, "second");
            javafx.geometry.Bounds b = cell.localToScreen(cell.getBoundsInLocal());
            new javafx.scene.robot.Robot().mouseMove(b.getCenterX(), b.getCenterY());
        });
        AdeSessionList list = made[0];
        try {
            com.editora.testkit.Await.until(
                    () -> {
                        try {
                            return FxTestSupport.callOnFx(() -> list.rowActionsShown(second.id()));
                        } catch (Exception e) {
                            return false;
                        }
                    },
                    "the pointer over the row shows its actions");
            FxTestSupport.runOnFx(() -> {
                AdeRowIndicators marks = list.marksOf(second.id());
                assertNotNull(marks);
                assertTrue(marks.dot.isVisible(), "the state glyph stays");
                assertFalse(list.rowActionsShown(first.id()), "only under the pointer");
                list.rowActionsOf(second.id()).get(3).fire();
                assertTrue(list.menu().isShowing(), "the row's menu opens");
                assertEquals(second.id(), list.selected().id(), "for that row");
                assertTrue(
                        list.menu().getItems().stream()
                                .anyMatch(i -> tr("ade.session.open").equals(i.getText())),
                        "the same menu as a right-click");
                list.menu().hide();
            });
        } finally {
            FxTestSupport.runOnFx(() -> shown[0].hide());
        }
    }

    /**
     * A pull request's state, or a chat's readiness, changing draws that chat's row alone: the list redraws no row,
     * and the same state again draws nothing.
     */
    @Test
    void aPullRequestOrReadinessChangeDrawsOnlyItsOwnRow() throws Exception {
        SessionRecord a = chat("/src/alpha", "a", 1).withPullRequest(5, "github");
        SessionRecord b = chat("/src/alpha", "b", 2);
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(a, b));
            Stage stage = styledStage(list, 320);
            try {
                int drawn = list.rowsDrawn();
                int redrawn = list.rowsRedrawn();
                AdeRowIndicators other = list.marksOf(b.id());
                AdeRowMarks.Pr open =
                        new AdeRowMarks.Pr(AdeRowMarks.PrState.OPEN, 5, Forge.GITHUB, AdeRowMarks.Checks.NONE);
                list.setPr(a.id(), open);
                assertEquals(drawn, list.rowsDrawn(), "the list drew no row");
                assertEquals(redrawn + 1, list.rowsRedrawn(), "one row drawn again");
                assertEquals(open, list.marksOf(a.id()).shownPr());
                assertNull(other.shownPr(), "the other row is as it was");
                list.setPr(a.id(), open);
                assertEquals(redrawn + 1, list.rowsRedrawn(), "the same state draws nothing");
                list.setPr(
                        a.id(),
                        new AdeRowMarks.Pr(AdeRowMarks.PrState.MERGED, 5, Forge.GITHUB, AdeRowMarks.Checks.NONE));
                assertEquals(redrawn + 2, list.rowsRedrawn());
                assertEquals(
                        AdeRowMarks.PrState.MERGED,
                        list.marksOf(a.id()).shownPr().state());
                list.setReadyToMerge(Set.of(b.id()));
                assertEquals(redrawn + 3, list.rowsRedrawn(), "readiness draws its row alone");
                assertTrue(other.readyBadge());
                list.setReadyToMerge(Set.of(b.id()));
                assertEquals(redrawn + 3, list.rowsRedrawn());
                list.setPr(b.id(), null);
                assertEquals(redrawn + 3, list.rowsRedrawn(), "none, and none before: nothing drawn");
                list.setPr(a.id(), null);
                assertEquals(redrawn + 4, list.rowsRedrawn());
                assertEquals(drawn, list.rowsDrawn(), "still no row drawn by the list");
                assertEquals(
                        AdeRowMarks.PrState.UNKNOWN,
                        list.marksOf(a.id()).shownPr().state(),
                        "the record's, not read");
            } finally {
                stage.hide();
            }
        });
    }

    /** A click on the pull request's icon selects its row and asks for the PR pane. */
    @Test
    void clickingThePullRequestIconSelectsTheRowAndAsksForThePrPane() throws Exception {
        SessionRecord a = chat("/src/alpha", "a", 1).withPullRequest(3, "github");
        SessionRecord b = chat("/src/alpha", "b", 2);
        FxTestSupport.runOnFx(() -> {
            Heard heard = new Heard();
            AdeSessionList list = new AdeSessionList(heard, null);
            list.setRecords(List.of(a, b));
            Stage stage = styledStage(list, 320);
            try {
                list.select(b.id());
                AdeRowIndicators marks = list.marksOf(a.id());
                assertNotNull(marks);
                assertFalse(marks.pr.isFocusTraversable(), "reached by its command, not by Tab");
                marks.pr.fire();
                assertEquals(List.of("a"), heard.prs);
                assertEquals(a.id(), list.selected().id(), "its row is selected: the chat shows");
            } finally {
                stage.hide();
            }
        });
    }

    /**
     * P6: the state glyph leads every row in a slot of one width, so the titles start at one place after it; a long
     * title takes two lines and then ends in "…", and its row is taller than a one-line row; one-line rows keep one
     * height whatever their glyph. At the sidebar's default width (260 px).
     */
    @Test
    void theGlyphLeadsTheTitlesStartAtOnePlaceAndALongTitleTakesTwoLines() throws Exception {
        SessionRecord plain = chat("/src/alpha", "plain", 1);
        String longTitle = "A very long title that runs on well past the width of the sessions sidebar, twice over and"
                + " more, so that two lines cannot hold it";
        SessionRecord full =
                chat("/src/alpha", longTitle, 2).withPullRequest(4, "github").withStatus(SessionRecord.Status.WORKING);
        SessionRecord waiting = chat("/src/alpha", "waiting", 3).withStatus(SessionRecord.Status.NEEDS_YOU);
        SessionRecord withPr = chat("/src/alpha", "with a pr", 4).withPullRequest(5, "github");
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(plain, full, waiting, withPr));
            list.setReadyToMerge(Set.of());
            Stage stage = styledStage(list, 260, 800);
            try {
                list.applyCss();
                list.layout();
                for (String t : List.of("plain", longTitle, "with a pr")) {
                    ListCell<?> cell = cellOf(list, t);
                    Label title = (Label) cell.lookup(".ade-session-title");
                    javafx.scene.Node glyph = cell.lookup(".ade-row-indicators");
                    double glyphX = glyph.localToScene(0, 0).getX();
                    double titleX = title.localToScene(0, 0).getX();
                    assertTrue(glyphX < titleX, t + ": the glyph comes first");
                    assertEquals(
                            com.editora.editor.UiZoom.px(AdeRowIndicators.WIDTH),
                            glyph.getLayoutBounds().getWidth(),
                            0.5,
                            "one width");
                    Label first = (Label) cellOf(list, "plain").lookup(".ade-session-title");
                    assertEquals(first.localToScene(0, 0).getX(), titleX, 0.5, t + ": the titles start at one place");
                }
                Label title = (Label) cellOf(list, longTitle).lookup(".ade-session-title");
                Label plainTitle = (Label) cellOf(list, "plain").lookup(".ade-session-title");
                double line = plainTitle.getHeight();
                assertTrue(title.getHeight() > line * 1.5, "two lines: " + title.getHeight() + " vs " + line);
                assertTrue(title.getHeight() < line * 2.5, "no third line: " + title.getHeight() + " vs " + line);
                javafx.scene.text.Text drawn = (javafx.scene.text.Text) title.lookup(".text");
                assertTrue(
                        drawn.getLayoutBounds().getHeight() > line * 1.5,
                        "the text itself takes two lines, not one line and \"…\" in a two-line box: "
                                + drawn.getText());
                assertTrue(
                        drawn.getText().strip().endsWith(title.getEllipsisString()),
                        "then ends in an ellipsis: " + drawn.getText());
                assertTrue(
                        cellOf(list, longTitle).getHeight()
                                > cellOf(list, "plain").getHeight(),
                        "the two-line row is taller");
                for (String t : List.of("waiting", "with a pr")) {
                    assertEquals(
                            cellOf(list, "plain").getHeight(),
                            cellOf(list, t).getHeight(),
                            0.5,
                            t + ": one row height");
                }
                assertEquals(AdeRowMarks.Lead.WORKING, list.marksOf(full.id()).shownLead(), "working wins its PR");
                assertFalse(list.marksOf(full.id()).pr.isVisible(), "one glyph a row");
                assertEquals(AdeRowMarks.Lead.PR, list.marksOf(withPr.id()).shownLead());
                assertFalse(list.marksOf(withPr.id()).dot.isVisible(), "one glyph a row");
            } finally {
                stage.hide();
            }
        });
    }

    /**
     * P6: a chat listed apart from its folder (Needs you) names it first in its meta line, so the title keeps the row's
     * width and the name stays whole.
     */
    @Test
    void aNeedsYouRowNamesItsPlaceFirstInItsMetaLine() throws Exception {
        String longTitle = "A very long title that runs on well past the width of the sessions sidebar";
        SessionRecord waiting = chat("/src/alpha", longTitle, 1).withStatus(SessionRecord.Status.NEEDS_YOU);
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Heard(), null);
            list.setRecords(List.of(waiting));
            Stage stage = styledStage(list, 260);
            try {
                Label sub = (Label) cellOf(list, longTitle).lookup(".ade-session-detail");
                assertTrue(sub.getText().startsWith("alpha · "), sub.getText());
                javafx.scene.text.Text drawn = (javafx.scene.text.Text) sub.lookup(".text");
                assertTrue(drawn.getText().startsWith("alpha"), "the folder's name is whole: " + drawn.getText());
                assertNull(cellOf(list, longTitle).lookup(".ade-session-place"), "no name beside the title");
            } finally {
                stage.hide();
            }
        });
    }
}
