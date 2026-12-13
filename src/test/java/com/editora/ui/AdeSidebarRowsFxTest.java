package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import com.editora.agent.AcpAgentRegistry;
import com.editora.config.Project;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sidebar's rows and switches after the ADE UI/UX review of 2026-12-11: the Go to Session digits while their
 * modifiers are held (W13), the agent named only when it is not the default one (W12), the Active / Archived switch
 * (W9), a new session selected through a filter that hid it (V4), and All projects folded by the user staying folded
 * (V5).
 */
@Tag("fx")
class AdeSidebarRowsFxTest {

    private static final long NOW = 1_800_000_000_000L;
    private static final Path ROOT = Path.of(System.getProperty("java.io.tmpdir"), "ade-rows-test");

    @org.junit.jupiter.api.io.TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static class Quiet implements AdeSessionList.Actions {
        @Nullable
        SessionRecord selected;

        @Override
        public void selected(@Nullable SessionRecord record) {
            selected = record;
        }

        @Override
        public void open(SessionRecord record) {}

        final List<String> calls = new java.util.ArrayList<>();

        @Override
        public void rename(SessionRecord record) {
            calls.add("rename " + record.title());
        }

        @Override
        public void archive(SessionRecord record, boolean archived) {
            calls.add((archived ? "archive " : "unarchive ") + record.title());
        }

        @Override
        public void delete(SessionRecord record) {
            calls.add("delete " + record.title());
        }

        @Override
        public void togglePin(SessionRecord record) {
            calls.add("pin " + record.title());
        }

        @Override
        public void toggleUnread(SessionRecord record) {}

        @Override
        public void newSession() {}
    }

    private static SessionRecord chat(String folder, String title, long minutesAgo) {
        return SessionRecord.create("claude", folder, title, NOW - minutesAgo * 60_000L);
    }

    private static KeyEvent key(javafx.event.EventType<KeyEvent> type, KeyCode code, boolean ctrl, boolean meta) {
        return new KeyEvent(type, "", "", code, false, ctrl, false, meta);
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** The sidebar on a shown stage, so its rows are cells. */
    private static Stage shown(AdeSessionList sidebar) {
        Stage stage = new Stage();
        stage.setScene(new Scene(sidebar, 320, 900));
        stage.show();
        sidebar.applyCss();
        sidebar.layout();
        return stage;
    }

    /**
     * W13: holding the Go to Session modifiers alone shows 1–9 on the first nine chat rows, in the order the chords
     * count them; a tenth row shows none. Another key, or the release, hides them; a chord typed at once (Ctrl+C) shows
     * none.
     */
    @Test
    void holdingTheChordsModifiersShowsTheFirstNineRowsDigits() throws Exception {
        AdeSessionList sidebar = FxTestSupport.callOnFx(() -> new AdeSessionList(new Quiet(), null));
        Stage stage = FxTestSupport.callOnFx(() -> {
            sidebar.digitDelay = javafx.util.Duration.millis(1);
            sidebar.setDigitChord("C-1");
            List<SessionRecord> chats = new java.util.ArrayList<>();
            for (int i = 1; i <= 10; i++) {
                chats.add(chat("/src/alpha", "chat " + i, i));
            }
            sidebar.setRecords(chats);
            return shown(sidebar);
        });
        try {
            FxTestSupport.runOnFx(() -> {
                assertFalse(sidebar.digitsShown());
                Scene scene = stage.getScene();
                Event.fireEvent(scene, key(KeyEvent.KEY_PRESSED, KeyCode.CONTROL, true, false));
            });
            Await.until(() -> onFx(sidebar::digitsShown), "the digits show once Ctrl is held");
            FxTestSupport.runOnFx(() -> {
                List<SessionRecord> shownChats = sidebar.shownChats();
                for (int i = 0; i < 9; i++) {
                    assertEquals(
                            String.valueOf(i + 1),
                            sidebar.digitOf(shownChats.get(i).id()),
                            "row " + (i + 1));
                }
                assertEquals("", sidebar.digitOf(shownChats.get(9).id()), "no tenth digit");

                Event.fireEvent(stage.getScene(), key(KeyEvent.KEY_PRESSED, KeyCode.DIGIT3, true, false));
                assertFalse(sidebar.digitsShown(), "a chord's key hides them");
                assertEquals("", sidebar.digitOf(shownChats.getFirst().id()));

                Event.fireEvent(stage.getScene(), key(KeyEvent.KEY_PRESSED, KeyCode.CONTROL, true, false));
            });
            Await.until(() -> onFx(sidebar::digitsShown), "held again");
            FxTestSupport.runOnFx(() -> {
                Event.fireEvent(stage.getScene(), key(KeyEvent.KEY_RELEASED, KeyCode.CONTROL, false, false));
                assertFalse(sidebar.digitsShown(), "the release hides them");

                // ⌘ is not the chord's modifier under this keymap: holding it shows nothing.
                sidebar.digitDelay = javafx.util.Duration.ZERO;
                Event.fireEvent(stage.getScene(), key(KeyEvent.KEY_PRESSED, KeyCode.COMMAND, false, true));
            });
            FxTestSupport.runOnFx(() -> assertFalse(sidebar.digitsShown(), "another modifier shows none"));
        } finally {
            FxTestSupport.runOnFx(stage::hide);
        }
    }

    @Test
    void theHeldModifiersComeFromTheKeymapsChord() {
        assertEquals(new AdeSessionList.Hold(true, false, false, false), AdeSessionList.Hold.of("C-1"));
        assertEquals(new AdeSessionList.Hold(false, false, true, false), AdeSessionList.Hold.of("Cmd-1"));
        assertEquals(new AdeSessionList.Hold(true, true, false, true), AdeSessionList.Hold.of("C-M-S-1"));
        assertNull(AdeSessionList.Hold.of(null), "unbound");
        assertNull(AdeSessionList.Hold.of("1"), "a bare key cannot be held");
        assertNull(AdeSessionList.Hold.of("C-x 1"), "a sequence");
    }

    /**
     * P6 (after W12): a row names its agent only while the rows listed use more than one; a list of one agent, even one
     * that is not the default, says it on no row.
     */
    @Test
    void aRowNamesItsAgentOnlyWhileTheRowsUseMoreThanOne() throws Exception {
        SessionRecord gemini = SessionRecord.create("gemini", "/src/alpha", "by gemini", NOW - 60_000L);
        SessionRecord gemini2 = SessionRecord.create("gemini", "/src/alpha", "by gemini too", NOW - 120_000L);
        SessionRecord claude = chat("/src/alpha", "by claude", 3);
        String geminiName = AcpAgentRegistry.AgentDef.GEMINI.displayName();
        String claudeName = AcpAgentRegistry.AgentDef.CLAUDE.displayName();
        AdeSessionList sidebar = FxTestSupport.callOnFx(() -> new AdeSessionList(new Quiet(), null));
        Stage stage = FxTestSupport.callOnFx(() -> {
            sidebar.clock = () -> NOW;
            sidebar.setRecords(List.of(gemini, gemini2));
            return styled(sidebar);
        });
        try {
            FxTestSupport.runOnFx(() -> {
                assertFalse(
                        metaOf(sidebar, gemini).contains(geminiName), "one agent: unsaid " + metaOf(sidebar, gemini));
                assertFalse(metaOf(sidebar, gemini2).contains(geminiName));
                sidebar.setRecords(List.of(gemini, gemini2, claude));
                sidebar.applyCss();
                sidebar.layout();
                assertTrue(metaOf(sidebar, gemini).endsWith(geminiName), "two agents: " + metaOf(sidebar, gemini));
                assertTrue(metaOf(sidebar, claude).endsWith(claudeName), metaOf(sidebar, claude));
                assertTrue(String.valueOf(sidebar.rowOf(claude.id()).getAccessibleText())
                        .contains(claudeName));
                // The agent counts among the rows listed: filtered down to one agent's, it goes unsaid again.
                TextField filter = FxTestSupport.field(sidebar, "filter");
                filter.setText("gemini");
                sidebar.applyCss();
                sidebar.layout();
                assertFalse(metaOf(sidebar, gemini).contains(geminiName), metaOf(sidebar, gemini));
            });
        } finally {
            FxTestSupport.runOnFx(stage::hide);
        }
        assertEquals("abc", AdeSessionList.middleCut("abc", 5));
        assertEquals("ab…yz", AdeSessionList.middleCut("abcdefghijklmnopqrstuvwxyz", 5));
        assertEquals("a…😀", AdeSessionList.middleCut("abc😀😀😀😀😀", 3), "never splits a character");
    }

    /** W12: the row's second line keeps the whole branch in its tooltip when it cuts it. */
    @Test
    void aCutBranchIsWholeInTheTooltip() throws Exception {
        String branch = "agent/trim-the-spaces-in-the-cart-totals-and-taxes";
        AdeSessionList sidebar = FxTestSupport.callOnFx(() -> new AdeSessionList(new Quiet(), null));
        Stage stage = FxTestSupport.callOnFx(() -> {
            sidebar.setRecords(List.of(chat("/src/alpha", "t", 3).withWorktree("/w/a", branch, "main")));
            return shown(sidebar);
        });
        try {
            FxTestSupport.runOnFx(() -> {
                javafx.scene.control.Label sub = (javafx.scene.control.Label) sidebar.lookup(".ade-session-detail");
                assertNotNull(sub);
                assertEquals("⎇ " + branch, com.editora.editor.ControlNames.tipText(sub));
            });
        } finally {
            FxTestSupport.runOnFx(stage::hide);
        }
    }

    /** W9: the switch is two segments, one always selected; the command flips it. */
    @Test
    void theArchivedSwitchIsTwoSegmentsOneAlwaysOn() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeSessionList sidebar = new AdeSessionList(new Quiet(), null);
            sidebar.setRecords(List.of(
                    chat("/src/alpha", "live", 1), chat("/src/alpha", "gone", 2).withArchived(true)));
            ToggleButton active = FxTestSupport.field(sidebar, "active");
            ToggleButton archived = FxTestSupport.field(sidebar, "archived");
            assertEquals(tr("ade.sessions.view.active"), active.getText());
            assertTrue(active.isSelected());
            archived.fire();
            assertTrue(sidebar.showsArchived());
            archived.fire(); // a click on the one on keeps it on
            assertTrue(archived.isSelected(), "a switch, not a check box");
            assertTrue(sidebar.showsArchived());
            sidebar.toggleArchived();
            assertFalse(sidebar.showsArchived());
            assertTrue(active.isSelected());

            sidebar.setRecords(List.of(chat("/src/alpha", "live", 1)));
            sidebar.setArchivedView(true);
            javafx.scene.control.Label empty = FxTestSupport.field(sidebar, "empty");
            assertEquals(tr("ade.sessions.noneArchived"), empty.getText());
        });
    }

    /**
     * V4: a session started while the filter hid it was not listed, and clearing the filter then showed the one
     * selected before. Selecting a new session clears a filter or a view that hides it.
     */
    @Test
    void aNewSessionIsSelectedThoughTheFilterHidIt() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Quiet actions = new Quiet();
            AdeSessionList sidebar = new AdeSessionList(actions, null);
            TextField filter = FxTestSupport.field(sidebar, "filter");
            SessionRecord old = chat("/src/alpha", "parser", 2);
            sidebar.setRecords(List.of(old));
            assertTrue(sidebar.select(old.id()));
            filter.setText("pars");
            SessionRecord fresh = chat("/src/alpha", "new work", 1);
            sidebar.setRecords(List.of(old, fresh));
            assertFalse(sidebar.select(fresh.id()), "select alone keeps the filter");
            assertTrue(sidebar.selectNew(fresh.id()));
            assertEquals("", filter.getText(), "the filter that hid it is cleared");
            assertEquals(fresh.id(), sidebar.selected().id());
            assertEquals(fresh.id(), actions.selected.id(), "the new one, not the one selected before");

            sidebar.setArchivedView(true);
            assertTrue(sidebar.selectNew(old.id()), "an active session: the view goes back to Active");
            assertFalse(sidebar.showsArchived());
            assertFalse(sidebar.selectNew("no-such-id"));
        });
    }

    /** V5: All projects opened by itself folds when asked, and stays folded while no project has a session. */
    @Test
    void allProjectsFoldedByTheUserStaysFolded() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeSessionList sidebar = new AdeSessionList(new Quiet(), null);
            sidebar.resolveOn = Runnable::run;
            sidebar.fxThread = Runnable::run;
            Project shop = new Project("id-shop", "shop", ROOT.resolve("shop").toString());
            sidebar.setProjects(List.of(shop), Set.of());
            AdeSessionList.Group all = (AdeSessionList.Group) sidebar.rows().getFirst();
            assertFalse(all.collapsed(), "open while no project has a session");
            sidebar.toggle(all);
            assertTrue(((AdeSessionList.Group) sidebar.rows().getFirst()).collapsed(), "folded when asked");
            sidebar.setRecords(List.of());
            assertTrue(((AdeSessionList.Group) sidebar.rows().getFirst()).collapsed(), "and it stays folded");
        });
    }

    /** The sidebar on a shown stage with the ADE's sheets, so its rows are cells laid out as in the window. */
    private static Stage styled(AdeSessionList sidebar) {
        Stage stage = new Stage();
        Scene scene = new Scene(sidebar, 300, 900);
        scene.getStylesheets().addAll(AdeChrome.sheets());
        stage.setScene(scene);
        stage.show();
        sidebar.applyCss();
        sidebar.layout();
        return stage;
    }

    /** The meta line chat {@code r}'s row on screen says. */
    private static String metaOf(AdeSessionList sidebar, SessionRecord r) {
        javafx.scene.control.ListCell<?> cell = sidebar.rowOf(r.id());
        assertNotNull(cell, r.title());
        StringBuilder out = new StringBuilder();
        javafx.scene.layout.HBox meta = (javafx.scene.layout.HBox) cell.lookup(".ade-session-meta");
        for (javafx.scene.Node n : meta.getChildren()) {
            if (n.isVisible()
                    && n instanceof javafx.scene.control.Label l
                    && !l.getText().isEmpty()) {
                out.append(out.isEmpty() ? "" : " ").append(l.getText());
            }
        }
        return out.toString();
    }

    private static AdeRowMarks.Pr pr(AdeRowMarks.PrState state, AdeRowMarks.Checks checks) {
        return new AdeRowMarks.Pr(state, 12, com.editora.github.Forge.GITHUB, checks);
    }

    /**
     * P6: one glyph leads a row, the most important state winning, in the order docs/ade-ui-design.md gives: waiting on
     * you, failed, working, failing checks, ready to merge, the pull request's state, unread, done, idle.
     */
    @Test
    void theRowsGlyphIsItsMostImportantState() {
        AdeRowMarks.Pr failing = pr(AdeRowMarks.PrState.OPEN, AdeRowMarks.Checks.FAILING);
        AdeRowMarks.Pr passing = pr(AdeRowMarks.PrState.OPEN, AdeRowMarks.Checks.PASSING);
        AdeRowMarks.Pr merged = pr(AdeRowMarks.PrState.MERGED, AdeRowMarks.Checks.FAILING);
        record Case(AdeRowMarks.Dot dot, AdeRowMarks.Pr pull, boolean ready, AdeRowMarks.Lead lead) {}
        for (Case c : List.of(
                new Case(AdeRowMarks.Dot.NEEDS_YOU, failing, true, AdeRowMarks.Lead.NEEDS_YOU),
                new Case(AdeRowMarks.Dot.FAILED, failing, true, AdeRowMarks.Lead.FAILED),
                new Case(AdeRowMarks.Dot.WORKING, failing, true, AdeRowMarks.Lead.WORKING),
                new Case(AdeRowMarks.Dot.UNREAD, failing, true, AdeRowMarks.Lead.CHECKS_FAILING),
                new Case(AdeRowMarks.Dot.DONE, passing, true, AdeRowMarks.Lead.READY),
                new Case(AdeRowMarks.Dot.DONE, null, true, AdeRowMarks.Lead.READY),
                new Case(AdeRowMarks.Dot.UNREAD, passing, false, AdeRowMarks.Lead.PR),
                new Case(AdeRowMarks.Dot.IDLE, merged, false, AdeRowMarks.Lead.PR),
                new Case(AdeRowMarks.Dot.UNREAD, null, false, AdeRowMarks.Lead.UNREAD),
                new Case(AdeRowMarks.Dot.DONE, null, false, AdeRowMarks.Lead.DONE),
                new Case(AdeRowMarks.Dot.IDLE, null, false, AdeRowMarks.Lead.IDLE))) {
            assertEquals(c.lead(), AdeRowMarks.leadOf(c.dot(), c.pull(), c.ready()), c.toString());
        }
        assertEquals(
                List.of(AdeRowMarks.Lead.CHECKS_FAILING, AdeRowMarks.Lead.READY, AdeRowMarks.Lead.PR),
                java.util.Arrays.stream(AdeRowMarks.Lead.values())
                        .filter(AdeRowMarks.Lead::pullRequest)
                        .toList(),
                "the pull request's icon draws these");
    }

    /**
     * P6: the glyph comes first in the row, before the title; a merged pull request's checks do not make it red, and a
     * done chat shows a check where it showed nothing.
     */
    @Test
    void theGlyphComesFirstInTheRow() throws Exception {
        SessionRecord done = chat("/src/alpha", "done", 1).withStatus(SessionRecord.Status.DONE);
        SessionRecord failing = chat("/src/alpha", "failing", 2).withPullRequest(12, "github");
        AdeSessionList sidebar = FxTestSupport.callOnFx(() -> new AdeSessionList(new Quiet(), null));
        Stage stage = FxTestSupport.callOnFx(() -> {
            sidebar.setRecords(List.of(done, failing));
            sidebar.setPr(failing.id(), pr(AdeRowMarks.PrState.OPEN, AdeRowMarks.Checks.FAILING));
            return styled(sidebar);
        });
        try {
            FxTestSupport.runOnFx(() -> {
                for (SessionRecord r : List.of(done, failing)) {
                    javafx.scene.control.ListCell<?> cell = sidebar.rowOf(r.id());
                    javafx.scene.layout.HBox row = (javafx.scene.layout.HBox) cell.lookup(".ade-session-row");
                    javafx.scene.Node first = row.getChildren().stream()
                            .filter(javafx.scene.Node::isManaged)
                            .filter(javafx.scene.Node::isVisible)
                            .findFirst()
                            .orElseThrow();
                    assertTrue(first instanceof AdeRowIndicators, r.title() + ": the glyph leads, not " + first);
                }
                assertEquals(AdeRowMarks.Lead.DONE, sidebar.marksOf(done.id()).shownLead());
                assertEquals("✓", sidebar.marksOf(done.id()).dot.getText());
                AdeRowIndicators marks = sidebar.marksOf(failing.id());
                assertEquals(AdeRowMarks.Lead.CHECKS_FAILING, marks.shownLead());
                assertTrue(marks.failingBadge(), "a red × badge on the pull request's icon");
                assertFalse(marks.readyBadge());
                sidebar.setPr(failing.id(), pr(AdeRowMarks.PrState.MERGED, AdeRowMarks.Checks.FAILING));
                assertEquals(AdeRowMarks.Lead.PR, marks.shownLead(), "merged: its checks are history");
                assertFalse(marks.failingBadge());
            });
        } finally {
            FxTestSupport.runOnFx(stage::hide);
        }
    }

    /**
     * P6: the meta line follows the state. Working: branch, +/− once read, and how long the turn has run, ticking on one
     * shared timer; a pull request: its number and checks or state; otherwise branch and age.
     */
    @Test
    void theMetaLineFollowsTheState() throws Exception {
        long started = NOW - 41_000L;
        SessionRecord working = SessionRecord.create("claude", "/src/alpha", "working", started)
                .withWorktree("/w/a", "trim-spaces", "main")
                .withStatus(SessionRecord.Status.WORKING);
        SessionRecord withPr = chat("/src/alpha", "with pr", 2)
                .withWorktree("/w/b", "bump-gradle", "main")
                .withPullRequest(12, "github");
        SessionRecord idle = chat("/src/alpha", "idle", 5).withWorktree("/w/c", "plan-cart", "main");
        String age = AgentCoordinator.relativeTimeLabel(idle.updatedAt() / 1000, NOW / 1000);

        // Pure: each state's line.
        assertEquals(
                "trim-spaces · +1 −3 · 0:41",
                AdeSessionList.meta(working, SessionRecord.Status.WORKING, null, new int[] {1, 3}, NOW, null, null)
                        .text());
        assertEquals(
                "trim-spaces · 0:41",
                AdeSessionList.meta(working, SessionRecord.Status.WORKING, null, null, NOW, null, null)
                        .text(),
                "counts not read yet: none shown");
        assertEquals(
                "trim-spaces · 0:41",
                AdeSessionList.meta(working, SessionRecord.Status.WORKING, null, new int[] {0, 0}, NOW, null, null)
                        .text(),
                "nothing changed yet: no \"+0 −0\"");
        String passing = tr("ade.sessions.pr.tooltip", "#12", tr("ade.sessions.pr.checks.passing"));
        assertEquals(
                passing,
                AdeSessionList.meta(
                                withPr,
                                SessionRecord.Status.IDLE,
                                pr(AdeRowMarks.PrState.OPEN, AdeRowMarks.Checks.PASSING),
                                null,
                                NOW,
                                null,
                                null)
                        .text());
        assertEquals(
                tr("ade.sessions.pr.tooltip", "#12", tr("ade.sessions.pr.checks.failing")),
                AdeSessionList.prWords(pr(AdeRowMarks.PrState.OPEN, AdeRowMarks.Checks.FAILING)));
        assertEquals(
                tr("ade.sessions.pr.tooltip", "#12", tr("ade.sessions.pr.merged")),
                AdeSessionList.prWords(pr(AdeRowMarks.PrState.MERGED, AdeRowMarks.Checks.PASSING)));
        assertEquals(
                tr("ade.sessions.meta.pr", "#12"),
                AdeSessionList.prWords(pr(AdeRowMarks.PrState.UNKNOWN, AdeRowMarks.Checks.NONE)),
                "not read in this window: its number alone");
        assertEquals(
                "plan-cart · " + age,
                AdeSessionList.meta(idle, SessionRecord.Status.IDLE, null, null, NOW, null, null)
                        .text());
        assertEquals(
                "shop · plan-cart · " + age + " · Codex CLI",
                AdeSessionList.meta(idle, SessionRecord.Status.NEEDS_YOU, null, null, NOW, "Codex CLI", "shop")
                        .text(),
                "the place first, the agent last");
        assertEquals("0:00", AdeSessionList.elapsed(-5));
        assertEquals("12:41", AdeSessionList.elapsed((12 * 60 + 41) * 1000L));
        assertEquals("1:02:03", AdeSessionList.elapsed((3600 + 2 * 60 + 3) * 1000L));

        // On screen: the counts read off the FX thread for the working row, and one shared tick for its time.
        AdeSessionList sidebar = FxTestSupport.callOnFx(() -> new AdeSessionList(new Quiet(), null));
        List<String> read = new java.util.concurrent.CopyOnWriteArrayList<>();
        long[] now = {NOW};
        Stage stage = FxTestSupport.callOnFx(() -> {
            sidebar.clock = () -> now[0];
            sidebar.countsQuiet = javafx.util.Duration.millis(1);
            sidebar.countsOn = Runnable::run;
            sidebar.fxThread = Runnable::run;
            sidebar.countsReader = r -> {
                read.add(r.title());
                return new int[] {1, 3};
            };
            sidebar.setRecords(List.of(working, withPr, idle));
            sidebar.setPr(withPr.id(), pr(AdeRowMarks.PrState.OPEN, AdeRowMarks.Checks.PASSING));
            return styled(sidebar);
        });
        try {
            Await.until(() -> onFx(() -> sidebar.countsOf(working.id()) != null), "the working row's counts read");
            FxTestSupport.runOnFx(() -> {
                assertEquals(List.of("working"), read, "only the working chat's counts are read");
                sidebar.applyCss();
                sidebar.layout();
                assertEquals("trim-spaces · +1 −3 · 0:41", metaOf(sidebar, working));
                javafx.scene.control.ListCell<?> cell = sidebar.rowOf(working.id());
                assertTrue(cell.lookup(".ade-session-added").isVisible(), "+1 in its own colour");
                assertTrue(cell.lookup(".ade-session-removed").isVisible(), "−3 in its own colour");
                assertEquals(passing, metaOf(sidebar, withPr));
                assertEquals("plan-cart · " + age, metaOf(sidebar, idle));
                assertTrue(sidebar.liveTicking(), "a chat works and the list shows: the shared tick runs");
                int drawn = sidebar.liveDrawn();
                int rows = sidebar.rowsDrawn();
                now[0] = NOW + 1_000L;
                sidebar.tickLive();
                assertEquals(drawn + 1, sidebar.liveDrawn(), "the tick draws the one working row");
                assertEquals(rows, sidebar.rowsDrawn(), "and no row whole");
                assertEquals("trim-spaces · +1 −3 · 0:42", metaOf(sidebar, working));
                sidebar.setRecords(List.of(working.withStatus(SessionRecord.Status.DONE), withPr, idle));
                assertFalse(sidebar.liveTicking(), "no chat works: the tick stops");
            });
        } finally {
            FxTestSupport.runOnFx(stage::hide);
        }
    }

    /**
     * P6: Pin, Rename, Archive and "…" show on the keyboard's row while the list shows its focus, not only under the
     * pointer, and each does what it says. Backspace still never archives (W10), nor does any key but Delete.
     */
    @Test
    void theRowActionsShowOnTheKeyboardsRowAndDoWhatTheySay() throws Exception {
        SessionRecord first = chat("/src/alpha", "first", 1);
        SessionRecord second = chat("/src/alpha", "second", 2).withPinned(true);
        Quiet actions = new Quiet();
        AdeSessionList sidebar = FxTestSupport.callOnFx(() -> new AdeSessionList(actions, null));
        Stage stage = FxTestSupport.callOnFx(() -> {
            sidebar.chordOf = id -> id.equals(AdeSessions.ARCHIVE_SESSION) ? "Ctrl+Alt+Shift+A" : null;
            sidebar.setRecords(List.of(first, second));
            return styled(sidebar);
        });
        try {
            FxTestSupport.runOnFx(() -> {
                assertFalse(sidebar.rowActionsShown(second.id()), "no pointer, no focus: hidden");
                TextField filter = FxTestSupport.field(sidebar, "filter");
                filter.requestFocus();
                assertTrue(filter.requestFocusTraversal(javafx.scene.TraversalDirection.NEXT), "Tab into the list");
            });
            // The pinned chat is listed first: Tab puts the keys on it.
            Await.until(() -> onFx(() -> sidebar.rowActionsShown(second.id())), "the keyboard's row shows its actions");
            FxTestSupport.runOnFx(() -> {
                assertFalse(sidebar.rowActionsShown(first.id()), "only the keyboard's row");
                List<javafx.scene.control.Button> b = sidebar.rowActionsOf(second.id());
                assertEquals(
                        tr("ade.sessions.action.chord", tr("ade.sessions.action.archive"), "Ctrl+Alt+Shift+A"),
                        b.get(2).getAccessibleText(),
                        "its chord in its name (TBAR-03)");
                assertEquals(
                        tr("ade.sessions.action.unpin"), b.get(0).getAccessibleText(), "a pinned row's Pin unpins");
                assertEquals(
                        tr("ade.sessions.action.pin"),
                        sidebar.rowActionsOf(first.id()).get(0).getAccessibleText());
                b.get(0).fire();
                b.get(1).fire();
                b.get(2).fire();
                assertEquals(List.of("pin second", "rename second", "archive second"), actions.calls);
                actions.calls.clear();

                javafx.scene.control.ListView<?> list = FxTestSupport.field(sidebar, "list");
                assertTrue(sidebar.select(first.id()));
                list.requestFocus();
                for (KeyCode code : List.of(KeyCode.BACK_SPACE, KeyCode.SPACE, KeyCode.A)) {
                    Event.fireEvent(list, key(KeyEvent.KEY_PRESSED, code, false, false));
                }
                assertEquals(List.of(), actions.calls, "Backspace archives nothing (W10)");
                Event.fireEvent(list, key(KeyEvent.KEY_PRESSED, KeyCode.DELETE, false, false));
                assertEquals(List.of("archive first"), actions.calls, "Delete still does");
            });
        } finally {
            FxTestSupport.runOnFx(stage::hide);
        }
    }

    /**
     * P6: a pinned session sorts first in its project, its row shows a pin, and the pin is in the catalog, so a reload
     * (a new catalog on the same folder, as the next launch reads it) keeps it first.
     */
    @Test
    void pinnedRowsSortFirstAndSurviveAReload() throws Exception {
        Path config = temp.resolve("ade-pin");
        com.editora.session.SessionCatalog catalog = new com.editora.session.SessionCatalog(config);
        SessionRecord newest = chat("/src/alpha", "newest", 1);
        SessionRecord older = chat("/src/alpha", "older", 9);
        catalog.add(newest);
        catalog.add(older);
        AdeSessionList sidebar = FxTestSupport.callOnFx(() -> new AdeSessionList(
                new Quiet() {
                    @Override
                    public void togglePin(SessionRecord record) {
                        catalog.update(record.id(), r -> r.withPinned(!r.pinned()));
                    }
                },
                null));
        Stage stage = FxTestSupport.callOnFx(() -> {
            sidebar.setRecords(catalog.list());
            return styled(sidebar);
        });
        try {
            FxTestSupport.runOnFx(() -> {
                assertEquals(List.of("newest", "older"), titles(sidebar));
                sidebar.rowActionsOf(older.id()).get(0).fire(); // its row's Pin
            });
            com.editora.session.SessionCatalog reloaded = new com.editora.session.SessionCatalog(config);
            assertTrue(reloaded.find(older.id()).orElseThrow().pinned(), "the pin is in the catalog");
            FxTestSupport.runOnFx(() -> {
                sidebar.setRecords(reloaded.list());
                sidebar.applyCss();
                sidebar.layout();
                assertEquals(List.of("older", "newest"), titles(sidebar), "pinned first, after a reload too");
                javafx.scene.Node mark = sidebar.rowOf(older.id()).lookup(".ade-row-pinned");
                assertTrue(mark.isVisible(), "the row shows its pin");
                assertTrue(
                        String.valueOf(sidebar.rowOf(older.id()).getAccessibleText())
                                .endsWith(tr("ade.session.pinned")),
                        "and says it");
                assertFalse(sidebar.rowOf(newest.id()).lookup(".ade-row-pinned").isVisible());
            });
        } finally {
            FxTestSupport.runOnFx(stage::hide);
        }
    }

    /**
     * P6: each project's heading has a colour dot, the same for the same path in every list and every run (and with a
     * trailing separator), from a small palette of theme tokens; other folders have one too, No project none.
     */
    @Test
    void aProjectsDotColourIsStableForItsPath() throws Exception {
        String shopRoot = ROOT.resolve("shop").toString();
        assertEquals(AdeSessionList.colourOf(shopRoot), AdeSessionList.colourOf(shopRoot + "/"));
        assertEquals(
                Math.floorMod(shopRoot.hashCode(), AdeSessionList.PROJECT_COLOURS), AdeSessionList.colourOf(shopRoot));
        Set<Integer> seen = new java.util.HashSet<>();
        for (int i = 0; i < 40; i++) {
            int c = AdeSessionList.colourOf("/src/project-" + i);
            assertTrue(c >= 0 && c < AdeSessionList.PROJECT_COLOURS);
            seen.add(c);
        }
        assertEquals(AdeSessionList.PROJECT_COLOURS, seen.size(), "the palette is used");
        String[] drawn = new String[2];
        for (int run = 0; run < 2; run++) {
            int at = run;
            AdeSessionList sidebar = FxTestSupport.callOnFx(() -> new AdeSessionList(new Quiet(), null));
            Stage stage = FxTestSupport.callOnFx(() -> {
                sidebar.resolveOn = Runnable::run;
                sidebar.fxThread = Runnable::run;
                Project shop = new Project("id-shop", "shop", shopRoot);
                sidebar.setProjects(List.of(shop), Set.of());
                sidebar.setRecords(List.of(
                        chat(shopRoot, "in shop", 1),
                        chat("/elsewhere/notes", "elsewhere", 2),
                        chat("", "nowhere", 3)));
                return styled(sidebar);
            });
            try {
                FxTestSupport.runOnFx(() -> {
                    javafx.scene.Node dot = null;
                    int dots = 0;
                    for (javafx.scene.Node n : sidebar.lookupAll(".ade-project-dot")) {
                        if (n.isVisible()
                                && n.getParent() != null
                                && n.getParent().isVisible()) {
                            dots++;
                            javafx.scene.Node heading = n.getParent();
                            javafx.scene.control.Label name =
                                    (javafx.scene.control.Label) heading.lookup(".ade-group-name");
                            if (name.getText().equals("shop")) {
                                dot = n;
                            }
                        }
                    }
                    assertNotNull(dot, "the project's heading has a dot");
                    assertEquals(2, dots, "the project and the other folder; No project has none");
                    String colour = dot.getStyleClass().stream()
                            .filter(c -> c.startsWith("ade-project-dot-"))
                            .findFirst()
                            .orElseThrow();
                    assertEquals("ade-project-dot-" + AdeSessionList.colourOf(shopRoot), colour);
                    drawn[at] = colour;
                });
            } finally {
                FxTestSupport.runOnFx(stage::hide);
            }
        }
        assertEquals(drawn[0], drawn[1], "the same colour in another list");
    }

    /**
     * P6: a title is cut to what fits two lines once per words and width, the cut ending in "…" and never in half a
     * character; a title that fits shows whole.
     */
    @Test
    void aTitleIsCutToTwoLinesOnceAndNeverMidCharacter() throws Exception {
        FxTestSupport.runOnFx(() -> {
            javafx.scene.text.Font font = javafx.scene.text.Font.font(14);
            assertEquals(
                    "Short", AdeSessionList.TitleLabel.fit("Short", 200, font).shown());
            String longTitle = "Make the FindBar test wait for the highlight pass, not a fixed time, on every platform";
            String shown = AdeSessionList.TitleLabel.fit(longTitle, 200, font).shown();
            assertTrue(shown.endsWith("…") && shown.length() < longTitle.length(), shown);
            assertTrue(
                    longTitle.startsWith(shown.substring(0, shown.length() - 1).strip()), shown);
            assertSame(
                    AdeSessionList.TitleLabel.fit(longTitle, 200, font),
                    AdeSessionList.TitleLabel.fit(longTitle, 200, font),
                    "remembered, not measured again");
            String emoji = "😀".repeat(80);
            String cut = AdeSessionList.TitleLabel.fit(emoji, 120, font).shown();
            assertTrue(cut.endsWith("…"), cut);
            assertTrue(
                    cut.chars().filter(c -> Character.isHighSurrogate((char) c)).count()
                            == cut.chars()
                                    .filter(c -> Character.isLowSurrogate((char) c))
                                    .count(),
                    "never half a pair: " + cut);
        });
    }

    private static List<String> titles(AdeSessionList sidebar) {
        return sidebar.shownChats().stream().map(SessionRecord::title).toList();
    }
}
