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

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final class Quiet implements AdeSessionList.Actions {
        @Nullable
        SessionRecord selected;

        @Override
        public void selected(@Nullable SessionRecord record) {
            selected = record;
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

    /** W12: every row repeated the agent's name; it shows only for a session of another agent than the default. */
    @Test
    void aRowNamesItsAgentOnlyWhenItIsNotTheDefault() {
        SessionRecord claude = chat("/src/alpha", "t", 3);
        String agent = AcpAgentRegistry.AgentDef.CLAUDE.displayName();
        assertFalse(AdeSessionList.detail(claude, NOW, "claude").contains(agent), "the default agent goes unsaid");
        assertTrue(AdeSessionList.detail(claude, NOW, "gemini").endsWith(agent), "another default: it is named");
        assertTrue(AdeSessionList.detail(claude, NOW, null).endsWith(agent), "no default known: named");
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
}
