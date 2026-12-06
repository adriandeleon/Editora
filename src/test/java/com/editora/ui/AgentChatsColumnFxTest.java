package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.ListCell;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.config.AgentSessionHistory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The AI Agent panel's Chats column: when it shows, what it lists, the open chat, and its empty state. */
@Tag("fx")
class AgentChatsColumnFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static AgentSessionHistory.Entry entry(String id, String label, long at) {
        return new AgentSessionHistory.Entry(id, "/p", label, at, "editora");
    }

    @Test
    void theColumnFollowsThePanelsWidthUntilTheUserChooses() throws Exception {
        AtomicInteger allChats = new AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = new AgentPanel(
                    () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, allChats::incrementAndGet, path -> {});
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(panel), 500, 600));
            stage.show();
            try {
                panel.applyCss();
                panel.layout();
                assertFalse(panel.chatsShown(), "a narrow dock keeps the room for the chat");
                panel.resize(AgentPanel.CHATS_AUTO_WIDTH + 200, 600);
                assertTrue(panel.chatsShown(), "a wide panel (the agent layout) shows it by itself");

                panel.toggleChats();
                assertFalse(panel.chatsShown());
                panel.resize(AgentPanel.CHATS_AUTO_WIDTH + 300, 600);
                assertFalse(panel.chatsShown(), "the user's choice sticks");

                // Empty: it says so, and All chats… opens the picker over every project's.
                AgentSessionsSidebar chats = panel.chats();
                Hyperlink all = (Hyperlink) chats.lookup(".agent-chats-all");
                assertTrue(all.isVisible());
                all.fire();
                assertEquals(1, allChats.get());
            } finally {
                stage.hide();
            }
        });
    }

    @Test
    void chatsAreNewestFirstFilteredByTheirTitlesWithTheOpenOneMarked() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentSessionsSidebar chats = new AgentSessionsSidebar();
            List<String> opened = new ArrayList<>();
            chats.setActions(new AgentSessionsSidebar.Actions() {
                @Override
                public void open(AgentSessionHistory.Entry e) {
                    opened.add(e.sessionId());
                }

                @Override
                public void rename(AgentSessionHistory.Entry e) {}

                @Override
                public void delete(AgentSessionHistory.Entry e) {}

                @Override
                public void allChats() {}
            });
            chats.setDetail(e -> "detail " + e.sessionId());
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(chats), 240, 400));
            stage.show();
            try {
                chats.setEntries(
                        List.of(entry("a", "Fix the parser", 1), entry("b", "Add a cache", 3), entry("c", "", 2)));
                assertEquals(
                        List.of("b", "c", "a"),
                        chats.shown().stream()
                                .map(AgentSessionHistory.Entry::sessionId)
                                .toList());
                chats.setCurrent("c");
                chats.applyCss();
                chats.layout();
                boolean marked = false;
                for (Node n : chats.list().lookupAll(".list-cell")) {
                    if (n instanceof ListCell<?> cell
                            && cell.getItem() instanceof AgentSessionHistory.Entry e
                            && e.sessionId().equals("c")) {
                        marked = cell.getPseudoClassStates().contains(PseudoClass.getPseudoClass("current"));
                        assertTrue(cell.getAccessibleText().contains(tr("agent.untitledSession")), "untitled");
                    }
                }
                assertTrue(marked, "the open chat is marked");

                chats.search().setText("cache add");
                assertEquals(
                        List.of("b"),
                        chats.shown().stream()
                                .map(AgentSessionHistory.Entry::sessionId)
                                .toList());
                chats.list().getSelectionModel().select(0);
                chats.list()
                        .fireEvent(new javafx.scene.input.KeyEvent(
                                javafx.scene.input.KeyEvent.KEY_PRESSED,
                                "",
                                "",
                                javafx.scene.input.KeyCode.ENTER,
                                false,
                                false,
                                false,
                                false));
                assertEquals(List.of("b"), opened);

                chats.search().setText("nothing like it");
                assertTrue(chats.shown().isEmpty());
                javafx.scene.control.Label empty = (javafx.scene.control.Label) chats.lookup(".agent-chats-empty");
                assertEquals(tr("agent.chats.noMatch"), empty.getText());
            } finally {
                stage.hide();
            }
        });
    }

    @Test
    void onlyTheProjectsChatsAreListed() {
        Path root = Path.of("/work/p").toAbsolutePath();
        List<AgentSessionHistory.Entry> history = List.of(
                new AgentSessionHistory.Entry("a", root.toString(), "A", 1, "claude"),
                new AgentSessionHistory.Entry(
                        "b", Path.of("/work/q").toAbsolutePath().toString(), "B", 2, "claude"));
        assertEquals(1, AgentCoordinator.chatsFor(history, root).size());
        assertEquals(2, AgentCoordinator.chatsFor(history, null).size(), "no project: every chat");
        assertTrue(AgentCoordinator.sessionDetailShort(history.get(0), 1).endsWith("Claude Code"));
    }
}
