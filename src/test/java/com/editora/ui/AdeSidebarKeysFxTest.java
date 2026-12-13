package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.event.Event;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.WindowEvent;

import com.editora.editor.MenuChords;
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
 * The ADE sidebar and composer from the keyboard and the mouse (docs/ade-sessions.md): Enter opens, F2 renames,
 * Delete archives (or deletes an archived chat), Up/Down skip the headings, a letter goes to the filter, a double-click
 * opens, every right-click row names its command; in the composer Enter sends, Shift+Enter adds a line, Esc stops.
 */
@Tag("fx")
class AdeSidebarKeysFxTest {

    private static final long NOW = 1_800_000_000_000L;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Every action the list asks for, as "verb title". */
    private static final class Recorded implements AdeSessionList.Actions {
        final List<String> calls = new ArrayList<>();

        @Nullable
        SessionRecord selected;

        @Override
        public void selected(@Nullable SessionRecord record) {
            selected = record;
        }

        @Override
        public void open(SessionRecord record) {
            calls.add("open " + record.title());
        }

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
        public void newSideSession(SessionRecord record) {
            calls.add("side " + record.title());
        }

        @Override
        public void toggleUnread(SessionRecord record) {
            calls.add("unread " + record.title());
        }

        @Override
        public void toggleDone(SessionRecord record) {
            calls.add("done " + record.title());
        }

        @Override
        public void openBeside(SessionRecord record) {
            calls.add("beside " + record.title());
        }

        @Override
        public void newSession() {
            calls.add("new");
        }
    }

    private static SessionRecord chat(String folder, String title, long minutesAgo) {
        return SessionRecord.create("claude", folder, title, NOW - minutesAgo * 60_000L);
    }

    private static KeyEvent key(KeyCode code, String text, boolean shift) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, text, text, code, shift, false, false, false);
    }

    private static KeyEvent key(KeyCode code) {
        return key(code, "", false);
    }

    @Test
    void f2RenamesUnderAKeymapThatBindsIt() throws Exception {
        // Through the window's key dispatcher: these keymaps bind F2 (Rename Symbol, Next Problem), and the
        // dispatcher used to take it before the list saw it (ADE screenshot run, 2026-12-09).
        for (String name : List.of("cua", "vscode", "intellij", "sublime")) {
            FxTestSupport.runOnFx(() -> {
                Recorded actions = new Recorded();
                AdeSessionList sidebar = new AdeSessionList(actions, "Ctrl+Shift+U");
                ListView<AdeSessionList.Row> list = FxTestSupport.field(sidebar, "list");
                javafx.scene.Parent top = list.getParent();
                while (top.getParent() != null) {
                    top = top.getParent();
                }
                javafx.scene.Scene scene = new javafx.scene.Scene(top, 300, 400);
                List<String> ran = new ArrayList<>();
                com.editora.command.KeymapManager keymap = new com.editora.command.KeymapManager();
                keymap.loadNamed(name);
                String id = keymap.commandFor("f2");
                assertNotNull(id, name + " binds F2");
                com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
                registry.register(com.editora.command.Command.of(id, id, () -> ran.add(id)));
                new com.editora.command.KeyDispatcher(registry, keymap, text -> {}).install(scene);
                sidebar.setRecords(List.of(chat("/src/alpha", "first", 1)));
                Event.fireEvent(list, key(KeyCode.DOWN));

                Event.fireEvent(list, key(KeyCode.F2));
                assertEquals(List.of("rename first"), actions.calls, name);
                assertEquals(List.of(), ran, name + ": the keymap's F2 command never ran");
            });
        }
    }

    @Test
    void theListIsWorkedFromTheKeyboard() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Recorded actions = new Recorded();
            AdeSessionList sidebar = new AdeSessionList(actions, "Ctrl+Shift+U");
            ListView<AdeSessionList.Row> list = FxTestSupport.field(sidebar, "list");
            sidebar.setRecords(List.of(
                    chat("/src/alpha", "first", 1), chat("/src/beta", "second", 2), chat("/src/beta", "third", 3)));
            // alpha (first) · beta (second, third): Down from nothing lands on the first chat, not its heading.
            Event.fireEvent(list, key(KeyCode.DOWN));
            assertEquals("first", sidebar.selected().title());
            assertEquals("first", actions.selected.title(), "the column shows the chat selected");
            Event.fireEvent(list, key(KeyCode.DOWN));
            assertEquals("second", sidebar.selected().title(), "over the beta heading");
            Event.fireEvent(list, key(KeyCode.UP));
            assertEquals("first", sidebar.selected().title());
            Event.fireEvent(list, key(KeyCode.UP));
            assertEquals("third", sidebar.selected().title(), "it wraps round");

            Event.fireEvent(list, key(KeyCode.ENTER));
            Event.fireEvent(list, key(KeyCode.F2));
            Event.fireEvent(list, key(KeyCode.DELETE));
            assertEquals(List.of("open third", "rename third", "archive third"), actions.calls);

            Event.fireEvent(
                    list,
                    new MouseEvent(
                            MouseEvent.MOUSE_CLICKED,
                            5,
                            5,
                            5,
                            5,
                            MouseButton.PRIMARY,
                            2,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            false,
                            false,
                            false,
                            false,
                            null));
            assertEquals("open third", actions.calls.get(3), "a double-click opens");

            TextField filter = FxTestSupport.field(sidebar, "filter");
            Event.fireEvent(list, key(KeyCode.S, "s", false));
            assertEquals("", filter.getText(), "the press alone types nothing: its KEY_TYPED does (M6 check S14)");
            Event.fireEvent(
                    list, new KeyEvent(KeyEvent.KEY_TYPED, "s", "", KeyCode.UNDEFINED, false, false, false, false));
            assertEquals("s", filter.getText(), "a letter goes to the filter");
            filter.setText("second");
            assertEquals(3, sidebar.rows().size(), "Other folders, beta's heading and the one chat that matches");
            assertNull(sidebar.selected(), "the chat selected is filtered out");
            assertEquals("third", actions.selected.title(), "but the column keeps showing it (ADE review L2)");
            filter.setText("");

            // An archived chat: Delete deletes it for good.
            sidebar.setRecords(List.of(
                    chat("/src/alpha", "kept", 1), chat("/src/alpha", "old", 2).withArchived(true)));
            sidebar.setArchivedView(true);
            assertTrue(sidebar.showsArchived());
            assertTrue(sidebar.select(sidebar.rows().stream()
                    .filter(r -> r instanceof AdeSessionList.Item)
                    .map(r -> ((AdeSessionList.Item) r).record().id())
                    .findFirst()
                    .orElseThrow()));
            Event.fireEvent(list, key(KeyCode.DELETE));
            assertEquals("delete old", actions.calls.getLast());
        });
    }

    @Test
    void everyRightClickRowNamesTheCommandThatDoesTheSame() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Recorded actions = new Recorded();
            AdeSessionList sidebar = new AdeSessionList(actions, null);
            ListView<AdeSessionList.Row> list = FxTestSupport.field(sidebar, "list");
            ContextMenu menu = list.getContextMenu();

            sidebar.setRecords(List.of(chat("/src/alpha", "a", 1)));
            menu.getOnShowing().handle(new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
            assertEquals(1, menu.getItems().size(), "nothing selected: only New session");
            menu.getItems().getFirst().fire();
            assertEquals("new", actions.calls.getLast());

            sidebar.move(1);
            menu.getOnShowing().handle(new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
            List<String> commands = new ArrayList<>();
            for (MenuItem item : menu.getItems()) {
                Object command = MenuChords.commandOf(item);
                if (command != null) {
                    commands.add(String.valueOf(command));
                    item.fire();
                }
            }
            assertEquals(
                    List.of(
                            AdeSessions.OPEN_SESSION,
                            AdeSessions.OPEN_BESIDE,
                            AdeSessions.NEW_SIDE_SESSION,
                            AdeSessions.RENAME_SESSION,
                            AdeSessions.TOGGLE_PIN,
                            AdeSessions.TOGGLE_UNREAD,
                            AdeSessions.TOGGLE_DONE,
                            AdeSessions.ARCHIVE_SESSION),
                    commands);
            assertEquals(
                    List.of(
                            "new",
                            "open a",
                            "beside a",
                            "side a",
                            "rename a",
                            "pin a",
                            "unread a",
                            "done a",
                            "archive a"),
                    actions.calls);

            sidebar.setRecords(List.of(chat("/src/alpha", "gone", 1).withArchived(true)));
            sidebar.setArchivedView(true);
            sidebar.move(1);
            menu.getOnShowing().handle(new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
            MenuItem last = menu.getItems().getLast();
            assertEquals(AdeSessions.DELETE_SESSION, MenuChords.commandOf(last));
            last.fire();
            menu.getItems().stream()
                    .filter(i -> AdeSessions.ARCHIVE_SESSION.equals(MenuChords.commandOf(i)))
                    .findFirst()
                    .orElseThrow()
                    .fire();
            assertEquals(List.of("delete gone", "unarchive gone"), actions.calls.subList(9, 11));
        });
    }

    @Test
    void theComposerSendsOnEnterAddsALineOnShiftEnterAndStopsOnEscape() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<String> sent = new ArrayList<>();
            int[] stops = {0};
            List<String> queued = new ArrayList<>();
            AdeComposer composer = new AdeComposer(out -> sent.add(out.text()), () -> stops[0]++);
            composer.setOnQueue(out -> queued.add(out.text()));
            TextArea input = FxTestSupport.field(composer, "input");
            composer.setAgent("Claude Code");

            composer.setText("  ");
            Event.fireEvent(input, key(KeyCode.ENTER));
            assertTrue(sent.isEmpty(), "nothing blank is sent");

            composer.setText("one");
            input.positionCaret(3);
            Event.fireEvent(input, key(KeyCode.ENTER, "", true));
            assertEquals("one\n", composer.text(), "Shift+Enter adds a line");
            input.appendText("two ");
            Event.fireEvent(input, key(KeyCode.ENTER));
            assertEquals(List.of("one\ntwo"), sent);
            assertEquals("", composer.text(), "the box empties once sent");

            Event.fireEvent(input, key(KeyCode.ESCAPE));
            assertEquals(0, stops[0], "Esc stops only a running turn");
            composer.setBusy(true);
            assertTrue(composer.busy());
            composer.setText("while busy");
            composer.submit();
            assertEquals(1, sent.size(), "nothing is sent while a turn runs");
            assertEquals(List.of("while busy"), queued, "it waits in the chat's queue (decision 3, 2026-12-10)");
            Event.fireEvent(input, key(KeyCode.ESCAPE));
            assertEquals(1, stops[0]);
            composer.setBusy(false);
            assertFalse(composer.busy());

            KeyEvent ctrlEnter = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, true, false, false);
            Event.fireEvent(input, ctrlEnter);
            assertEquals(1, sent.size(), "Ctrl+Enter is left to the keymap");
        });
    }
    /**
     * M6 audit P8 (MENU-12): Delete in an archived chat's row menu reads as dangerous. Archive, which Undo brings back,
     * deletes nothing, so it does not.
     */
    @Test
    void deleteInTheRowMenuIsStyledAsDangerous() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeSessionList sidebar = new AdeSessionList(new Recorded(), null);
            ListView<AdeSessionList.Row> list = FxTestSupport.field(sidebar, "list");
            javafx.stage.Stage stage = new javafx.stage.Stage();
            try {
                stage.setScene(new javafx.scene.Scene(sidebar, 300, 400));
                stage.show();
                sidebar.setRecords(List.of(chat("/src/alpha", "live", 1)));
                sidebar.move(1);
                ContextMenu menu = list.getContextMenu();
                openMenu(list);
                for (MenuItem item : menu.getItems()) {
                    assertFalse(item.getStyleClass().contains("danger"), "nothing here deletes: " + item.getText());
                }
                menu.hide();

                sidebar.setRecords(List.of(chat("/src/alpha", "gone", 1).withArchived(true)));
                sidebar.setArchivedView(true);
                sidebar.move(1);
                openMenu(list);
                MenuItem delete = menu.getItems().stream()
                        .filter(i -> AdeSessions.DELETE_SESSION.equals(MenuChords.commandOf(i)))
                        .findFirst()
                        .orElseThrow();
                assertTrue(delete.getStyleClass().contains("danger"), "Delete reads as dangerous");
                menu.hide();
            } finally {
                stage.hide();
            }
        });
    }

    /** The Menu key on the list: the selected row's menu is filled and shown. */
    private static void openMenu(ListView<?> list) {
        javafx.geometry.Bounds whole = list.localToScreen(list.getBoundsInLocal());
        list.fireEvent(new javafx.scene.input.ContextMenuEvent(
                javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                10,
                10,
                whole.getMinX() + 10,
                whole.getMinY() + 10,
                true,
                null));
    }

    /**
     * MENU-05 and MENU-09 (Pauta 6.2.0): a right-click opens a row's menu, and the Menu key and Shift+F10 open the
     * selected row's menu under that row, not in the middle of the list.
     */
    @Test
    void theMenuKeyOpensTheSelectedRowsMenuAtThatRow() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeSessionList sidebar = new AdeSessionList(new Recorded(), "Ctrl+Shift+U");
            ListView<AdeSessionList.Row> list = FxTestSupport.field(sidebar, "list");
            List<SessionRecord> all = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                all.add(chat("/src/alpha", "chat " + i, i));
            }
            sidebar.setRecords(all);
            javafx.stage.Stage stage = new javafx.stage.Stage();
            try {
                stage.setScene(new javafx.scene.Scene(sidebar, 300, 600));
                stage.show();
                sidebar.applyCss();
                sidebar.layout();
                assertTrue(sidebar.select(all.get(9).id()));
                javafx.geometry.Bounds row = RowContextMenu.selectedRowOnScreen(list);
                javafx.geometry.Bounds whole = list.localToScreen(list.getBoundsInLocal());
                list.fireEvent(new javafx.scene.input.ContextMenuEvent(
                        javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                        list.getWidth() / 2,
                        list.getHeight() / 2,
                        whole.getCenterX(),
                        whole.getCenterY(),
                        true,
                        null));
                ContextMenu menu = list.getContextMenu();
                assertTrue(menu.isShowing(), "the keyboard opened the row menu");
                assertEquals(row.getMaxY(), menu.getAnchorY(), 1.0, "under the selected row");
                assertTrue(Math.abs(whole.getCenterY() - menu.getAnchorY()) > 5, "not in the middle of the list");
                menu.hide();

                // A right-click opens it too: the rows are made before JavaFX shows it, which it never does for a
                // menu with none.
                list.fireEvent(new javafx.scene.input.ContextMenuEvent(
                        javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                        10,
                        10,
                        whole.getMinX() + 10,
                        whole.getMinY() + 10,
                        false,
                        null));
                assertTrue(menu.isShowing(), "a right-click opened the row menu (MENU-05)");
                assertFalse(menu.getItems().isEmpty());
                menu.hide();
            } finally {
                stage.hide();
            }
        });
    }
}
