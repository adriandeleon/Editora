package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import com.editora.config.Project;
import com.editora.editor.MenuChords;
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
 * The sidebar's project headings at work (docs/ade-projects.md, section 1): folded and unfolded from the keyboard and
 * the chevron, a folded heading as a stop for Up and Down, Needs you while a project is folded, the heading's name for
 * a screen reader, its + and its menu, every row of which is a command's.
 */
@Tag("fx")
class AdeSidebarProjectsFxTest {

    private static final long NOW = 1_800_000_000_000L;
    private static final Path ROOT = Path.of(System.getProperty("java.io.tmpdir"), "ade-sidebar-projects");

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Every action the list asks for, as "verb name". */
    private static final class Recorded implements AdeSessionList.Actions {
        final List<String> calls = new ArrayList<>();
        int folds;

        @Override
        public void selected(@Nullable SessionRecord record) {}

        @Override
        public void open(SessionRecord record) {
            calls.add("open " + record.title());
        }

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
        public void newSession() {
            calls.add("new");
        }

        @Override
        public void newSessionIn(AdeSessionList.Group group) {
            calls.add("new in " + group.name());
        }

        @Override
        public void openInIde(AdeSessionList.Group group) {
            calls.add("ide " + group.name());
        }

        @Override
        public void addAsProject(AdeSessionList.Group group) {
            calls.add("add " + group.folder());
        }

        @Override
        public void foldsChanged() {
            folds++;
        }
    }

    private static Project project(String name) {
        return new Project("id-" + name, name, ROOT.resolve(name).toString());
    }

    private static SessionRecord chat(Project p, String title, long minutesAgo) {
        return SessionRecord.create("claude", p.root(), title, NOW - minutesAgo * 60_000L);
    }

    private static KeyEvent key(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    private static Stage show(AdeSessionList list) {
        Scene scene = new Scene(list, 320, 500);
        scene.getStylesheets()
                .add(AdeSidebarProjectsFxTest.class
                        .getResource("/com/editora/styles/app.css")
                        .toExternalForm());
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        list.applyCss();
        list.layout();
        return stage;
    }

    private static @Nullable String selectedHeading(AdeSessionList list) {
        AdeSessionList.Group g = list.selectedGroup();
        return g == null ? null : g.name();
    }

    @Test
    void headingsFoldFromTheKeyboardAndAFoldedOneIsAStop() throws Exception {
        Project a = project("A");
        Project b = project("B");
        Project c = project("C");
        FxTestSupport.runOnFx(() -> {
            Recorded actions = new Recorded();
            AdeSessionList list = new AdeSessionList(actions, null);
            ListView<AdeSessionList.Row> view = FxTestSupport.field(list, "list");
            list.setProjects(List.of(a, b, c), Set.of(c.id()));
            list.setRecords(List.of(chat(a, "a1", 1), chat(a, "a2", 2), chat(b, "b1", 3)));
            // A (a1, a2) · B (b1) · C, open in an IDE window, with no chat.
            Event.fireEvent(view, key(KeyCode.DOWN));
            assertEquals("a1", list.selected().title(), "Down lands on the first chat, not on its heading");

            Event.fireEvent(view, key(KeyCode.LEFT));
            assertEquals("A", selectedHeading(list), "Left on a chat goes up to its heading");
            Event.fireEvent(view, key(KeyCode.LEFT));
            assertTrue(list.selectedGroup().collapsed(), "Left on the heading folds it");
            assertEquals(List.of("p:" + a.id()), list.collapsedKeys());
            assertEquals(1, actions.folds, "the fold is handed on to be kept");
            assertEquals(
                    List.of("b1"),
                    list.shownChats().stream().map(SessionRecord::title).toList());

            Event.fireEvent(view, key(KeyCode.DOWN));
            assertEquals("b1", list.selected().title(), "over B's open heading");
            Event.fireEvent(view, key(KeyCode.DOWN));
            assertEquals("C", selectedHeading(list), "a heading with no chat under it is a stop");
            Event.fireEvent(view, key(KeyCode.DOWN));
            assertEquals("A", selectedHeading(list), "and so is a folded one, the only way to its project");

            Event.fireEvent(view, key(KeyCode.RIGHT));
            assertFalse(list.selectedGroup().collapsed(), "Right unfolds it");
            assertEquals(List.of(), list.collapsedKeys());
            Event.fireEvent(view, key(KeyCode.ENTER));
            assertTrue(list.selectedGroup().collapsed(), "Enter folds a heading");
            assertEquals(List.of(), actions.calls, "and opens nothing");

            // A chat asked for by id unfolds its project.
            String a2 = list.rows().isEmpty() ? "" : idOf(list, a, "a2");
            assertTrue(list.select(a2));
            assertEquals("a2", list.selected().title());
            assertEquals(List.of(), list.collapsedKeys());
        });
    }

    private static String idOf(AdeSessionList list, Project p, String title) {
        list.setFolds(List.of(), false);
        String id = list.shownChats().stream()
                .filter(r -> r.title().equals(title))
                .findFirst()
                .orElseThrow()
                .id();
        list.setFolds(List.of("p:" + p.id()), false);
        return id;
    }

    @Test
    void tabLandsOnTheFirstChatAndAFoldHidingTheChosenChatSelectsItsHeading() throws Exception {
        Project a = project("A");
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Recorded(), null);
            list.setProjects(List.of(a), Set.of());
            list.setRecords(List.of(chat(a, "one", 1), chat(a, "two", 2)));
            Stage stage = show(list);
            try {
                TextField filter = (TextField) list.lookup(".ade-session-filter");
                filter.requestFocus();
                assertTrue(filter.requestFocusTraversal(javafx.scene.TraversalDirection.NEXT));
                assertEquals(1, list.focusedIndex(), "Tab puts the keys on the first chat, past its project's heading");

                AdeSessionList.Item one = (AdeSessionList.Item) list.rows().get(1);
                assertTrue(list.select(one.record().id()));
                list.toggle((AdeSessionList.Group) list.rows().getFirst());
                assertEquals("A", selectedHeading(list), "the folded heading takes the selection");
                assertNull(list.selected());
            } finally {
                stage.hide();
            }
        });
    }

    @Test
    void aChatWaitingOnYouShowsWhileItsProjectIsFolded() throws Exception {
        Project a = project("A");
        SessionRecord waiting = chat(a, "approve the plan", 1).withStatus(SessionRecord.Status.NEEDS_YOU);
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Recorded(), null);
            list.setProjects(List.of(a), Set.of());
            list.setFolds(List.of("p:" + a.id()), false);
            list.setRecords(List.of(waiting, chat(a, "quiet", 5)));
            assertEquals(
                    List.of("approve the plan"),
                    list.shownChats().stream().map(SessionRecord::title).toList());
            AdeSessionList.Item row = (AdeSessionList.Item) list.rows().get(1);
            assertEquals("A", row.place(), "Needs you names the chat's project");
            assertTrue(list.select(waiting.id()));
            assertEquals(List.of("p:" + a.id()), list.collapsedKeys(), "selecting it unfolds nothing");
        });
    }

    @Test
    void aHeadingSaysItsNameCountAndFoldAndItsPlusStartsASessionThere() throws Exception {
        Project a = project("Editora");
        FxTestSupport.runOnFx(() -> {
            Recorded actions = new Recorded();
            AdeSessionList list = new AdeSessionList(actions, null);
            list.setProjects(List.of(a), Set.of());
            list.setRecords(List.of(chat(a, "one", 1), chat(a, "two", 2)));
            Stage stage = show(list);
            try {
                ListCell<?> heading = cellAt(list, 0);
                assertEquals(
                        tr("ade.sessions.heading.project", "Editora", 2, tr("ade.sessions.expanded")),
                        heading.getAccessibleText());
                Button plus = (Button) heading.lookup(".ade-group-new");
                assertNotNull(plus);
                assertEquals(tr("ade.sessions.newHere", "Editora"), plus.getAccessibleText());
                plus.fire();
                assertEquals(List.of("new in Editora"), actions.calls);

                Button chevron = (Button) heading.lookup(".ade-group-chevron");
                assertEquals(tr("ade.sessions.collapseGroup", "Editora"), chevron.getAccessibleText());
                chevron.fire();
                list.layout();
                assertEquals(
                        tr("ade.sessions.heading.project", "Editora", 2, tr("ade.sessions.collapsed")),
                        cellAt(list, 0).getAccessibleText(),
                        "the fold is said, not only drawn (ACC-01)");
            } finally {
                stage.hide();
            }
        });
    }

    @Test
    void everyRowOfAHeadingsMenuIsACommand() throws Exception {
        Project a = project("Editora");
        String scratch = ROOT.resolve("scratch").toString();
        FxTestSupport.runOnFx(() -> {
            Recorded actions = new Recorded();
            AdeSessionList list = new AdeSessionList(actions, null);
            ListView<AdeSessionList.Row> view = FxTestSupport.field(list, "list");
            ContextMenu menu = view.getContextMenu();
            list.setProjects(List.of(a), Set.of());
            list.setRecords(
                    List.of(chat(a, "one", 1), SessionRecord.create("claude", scratch, "demo", NOW - 120_000L)));

            assertTrue(list.selectGroup("p:" + a.id()));
            assertEquals(
                    List.of(AdeSessions.NEW_SESSION_HERE, AdeSessions.OPEN_GROUP_IN_IDE, AdeSessions.TOGGLE_GROUP),
                    fire(menu));
            assertEquals(List.of("new in Editora", "ide Editora"), actions.calls);
            assertTrue(list.selectedGroup().collapsed(), "Collapse folded it");

            actions.calls.clear();
            assertTrue(list.selectGroup("f:" + scratch));
            assertEquals(
                    List.of(
                            AdeSessions.NEW_SESSION_HERE,
                            AdeSessions.OPEN_GROUP_IN_IDE,
                            AdeSessions.ADD_AS_PROJECT,
                            AdeSessions.TOGGLE_GROUP),
                    fire(menu));
            assertEquals(
                    List.of(
                            "new in " + AdeSessionList.folderLabel(scratch),
                            "ide " + AdeSessionList.folderLabel(scratch),
                            "add " + scratch),
                    actions.calls);
        });
    }

    /**
     * Windows smoke 2026-12-11: an Other folders heading is its whole path, and in the sidebar beside "Add as project"
     * it was cut at the end, "~\ade-s…", hiding the folder's own name. It is cut at the front now, so the name stays;
     * a project heading, whose name is that name already, is still cut at the end.
     */
    @Test
    void aLongOtherFolderHeadingKeepsTheFoldersOwnName() throws Exception {
        Project a = project("A project whose name is long enough to be cut in a sidebar");
        String deep = ROOT.resolve("a-folder-with-a-long-name")
                .resolve("and-another-one-inside-it")
                .resolve("proj")
                .toString();
        FxTestSupport.runOnFx(() -> {
            AdeSessionList list = new AdeSessionList(new Recorded(), null);
            list.setProjects(List.of(a), Set.of());
            list.setRecords(List.of(chat(a, "one", 1), SessionRecord.create("claude", deep, "demo", NOW - 120_000L)));
            Scene scene = new Scene(list, 260, 500);
            scene.getStylesheets()
                    .add(AdeSidebarProjectsFxTest.class
                            .getResource("/com/editora/styles/app.css")
                            .toExternalForm());
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();
            try {
                list.applyCss();
                list.layout();
                Label folder = headingName(list, AdeSessionList.folderLabel(deep));
                String shown = ((Text) folder.lookup(".text")).getText();
                assertTrue(
                        shown.endsWith("proj") && shown.startsWith(folder.getEllipsisString()),
                        "the folder's own name shows: " + shown);
                Label project = headingName(list, a.name());
                String projectShown = ((Text) project.lookup(".text")).getText();
                assertTrue(
                        projectShown.startsWith("A project") && projectShown.endsWith(project.getEllipsisString()),
                        "a project's name is cut at the end: " + projectShown);
            } finally {
                stage.hide();
            }
        });
    }

    private static Label headingName(AdeSessionList list, String name) {
        for (javafx.scene.Node n : list.lookup(".ade-sessions").lookupAll(".ade-group-name")) {
            if (n instanceof Label l && name.equals(l.getText())) {
                return l;
            }
        }
        throw new AssertionError("no heading " + name);
    }

    /** Fills {@code menu} as it opens, fires each row and returns the commands they are tagged with. */
    private static List<String> fire(ContextMenu menu) {
        menu.getOnShowing().handle(new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
        List<String> commands = new ArrayList<>();
        for (MenuItem item : List.copyOf(menu.getItems())) {
            if (item instanceof javafx.scene.control.SeparatorMenuItem) {
                continue;
            }
            String command = MenuChords.commandOf(item);
            assertNotNull(command, "a command's row: " + item.getText());
            commands.add(command);
            item.fire();
        }
        return commands;
    }

    private static ListCell<?> cellAt(AdeSessionList list, int index) {
        for (javafx.scene.Node n : list.lookup(".ade-sessions").lookupAll(".list-cell")) {
            if (n instanceof ListCell<?> cell && cell.getIndex() == index && !cell.isEmpty()) {
                return cell;
            }
        }
        throw new AssertionError("no row " + index);
    }
}
