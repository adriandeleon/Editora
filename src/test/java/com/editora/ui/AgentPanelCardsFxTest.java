package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;

import com.editora.agent.AcpJson;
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

/** The transcript shows tool calls as cards kept up to date, thoughts closed to a line, and prompts as turns. */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class AgentPanelCardsFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private final AtomicLong now = new AtomicLong();
    private final List<AcpJson.Location> opened = new ArrayList<>();

    private AgentPanel panel() {
        AgentPanel panel = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
        panel.setNanoClock(now::get);
        panel.setOnOpenLocation(opened::add);
        return panel;
    }

    private static VBox transcript(AgentPanel panel) {
        return FxTestSupport.field(panel, "transcriptBox");
    }

    private static AcpJson.ToolCall call(String id, String title, String kind, String status) {
        return new AcpJson.ToolCall(id, title, kind, status, List.of(), "", null);
    }

    private static AcpJson.ToolCall status(String id, String status) {
        return new AcpJson.ToolCall(id, null, null, status, List.of(), "", null);
    }

    @Test
    void aToolCallIsOneCardUpdatedInPlaceWithItsStatusAndTime() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.toolCall(call("t1", "Read Foo.java", "read", "in_progress"));
            AgentToolCard card = panel.toolCard("t1");
            assertNotNull(card);
            assertEquals("running", AgentToolCard.styleOf(card.status()));
            assertTrue(card.getStyleClass().contains("running"));

            now.set(400_000_000L);
            panel.toolCall(new AcpJson.ToolCall(
                    "t1", null, null, "completed", List.of(new AcpJson.Location("/p/Foo.java", 3)), "class Foo", null));
            assertEquals(1, transcript(panel).getChildren().size(), "the update changed the card, added nothing");
            assertSame(card, panel.toolCard("t1"));
            assertTrue(card.getStyleClass().contains("completed"));
            assertFalse(card.getStyleClass().contains("running"));
            assertTrue(textOf(card).contains("Read Foo.java"), textOf(card));
            assertTrue(textOf(card).contains("✓ 0.4 s"), textOf(card));
            assertFalse(card.expanded(), "a call that worked stays one line");
            assertEquals(
                    tr("agent.tool.accessibleClosed", "Read Foo.java", tr("agent.tool.status.completed")),
                    card.accessibleName());
        });
    }

    @Test
    void openingACardShowsItsFilesAsLinksAndItsOutput() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            AcpJson.Location where = new AcpJson.Location("/p/src/Foo.java", 12);
            panel.toolCall(
                    new AcpJson.ToolCall("t", "Find Foo", "search", "completed", List.of(where), "3 hits", null));
            AgentToolCard card = panel.toolCard("t");
            assertFalse(textOf(card).contains("3 hits"), "closed: the output is not laid out");
            card.setExpanded(true);
            assertTrue(textOf(card).contains("Foo.java:12"), textOf(card));
            assertTrue(textOf(card).contains("3 hits"), textOf(card));
            com.editora.editor.PressableLabel link =
                    (com.editora.editor.PressableLabel) card.lookup(".agent-tool-location");
            assertNotNull(link);
            link.fire();
            assertEquals(List.of(where), opened);
        });
    }

    @Test
    void aFailedCallOpensByItself() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.toolCall(call("t", "Edit Foo.java", "edit", "in_progress"));
            panel.toolCall(new AcpJson.ToolCall("t", null, null, "failed", List.of(), "no match for old_text", null));
            AgentToolCard card = panel.toolCard("t");
            assertTrue(card.expanded());
            assertTrue(card.getStyleClass().contains("failed"));
            assertTrue(textOf(card).contains("no match for old_text"));
        });
    }

    @Test
    void anUpdateForACallNotSeenStartsItsCard() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.toolCall(status("late", "completed"));
            assertNotNull(panel.toolCard("late"));
            assertTrue(textOf(panel.toolCard("late")).contains(tr("agent.tool.untitled")));
        });
    }

    @Test
    void anExecuteCallShowsItsCommand() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.toolCall(new AcpJson.ToolCall("t", "Terminal", "execute", "in_progress", List.of(), "", "ls -la"));
            assertTrue(textOf(panel.toolCard("t")).contains("ls -la"), textOf(panel.toolCard("t")));
        });
    }

    /**
     * A command wider than the panel stays one line in its card's head, cut at the edge: it used to wrap inside the
     * head's one-line height and its lines were drawn over the cards above and below.
     */
    @Test
    void aLongCommandStaysOneLineInsideItsCard() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            String command = "grep -rln \"AiAction\\|aiAction\" src/main/java | head -30; echo ---; "
                    + "grep -rn \"class .*Provider\\b\\|implements .*AiProvider\" src/main/java --include=*.java";
            panel.toolCall(new AcpJson.ToolCall("t", "Terminal", "execute", "completed", List.of(), "", command));
            AgentToolCard card = panel.toolCard("t");
            VBox box = new VBox(card);
            Scene scene = new Scene(box, 300, 200);
            box.applyCss();
            box.layout();
            javafx.scene.text.TextFlow flow = FxTestSupport.field(card, "commandFlow");
            javafx.scene.Node head = FxTestSupport.field(card, "head");
            javafx.geometry.Bounds flowInHead = head.sceneToLocal(flow.localToScene(flow.getLayoutBounds()));
            double oneLine = new Text("grep").getLayoutBounds().getHeight();
            assertTrue(
                    flow.getHeight() < oneLine * 1.5,
                    "one line, not wrapped: " + flow.getHeight() + " vs a line of " + oneLine);
            assertTrue(
                    flowInHead.getMinY() >= -0.5
                            && flowInHead.getMaxY() <= head.getLayoutBounds().getHeight() + 0.5,
                    "inside the head: " + flowInHead + " in " + head.getLayoutBounds());
            assertTrue(card.getWidth() <= 300.5, "the card keeps to the panel's width: " + card.getWidth());
            javafx.scene.control.Label title = FxTestSupport.field(card, "title");
            javafx.scene.control.Label statusLabel = FxTestSupport.field(card, "statusLabel");
            javafx.scene.Node line = title.getGraphic();
            double lineEnd = line.localToScene(line.getLayoutBounds()).getMaxX();
            assertTrue(
                    lineEnd
                            <= statusLabel
                                            .localToScene(statusLabel.getLayoutBounds())
                                            .getMinX()
                                    + 0.5,
                    "the command is cut before the status: ends at " + lineEnd);
            assertNotNull(scene);
        });
    }

    /**
     * A Copy menu takes the window's keys while it shows: a press in the panel (the prompt) and a move to another
     * window close it, or the prompt could not be typed into.
     */
    @Test
    void theCopyMenuClosesOnAPressInThePanelAndWhenThePanelMovesWindow() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.appendUserPrompt("explain this", null);
            javafx.stage.Stage stage = new javafx.stage.Stage();
            stage.setScene(new Scene(new javafx.scene.layout.StackPane(panel), 600, 500));
            stage.show();
            try {
                Node turn = transcript(panel).getChildren().get(0);
                javafx.scene.control.TextArea input = FxTestSupport.field(panel, "input");
                Runnable rightClick = () -> javafx.event.Event.fireEvent(
                        turn,
                        new javafx.scene.input.ContextMenuEvent(
                                javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                                5,
                                5,
                                stage.getX() + 20,
                                stage.getY() + 20,
                                false,
                                null));
                rightClick.run();
                assertTrue(panel.copyMenuShowing());

                javafx.event.Event.fireEvent(
                        input,
                        new javafx.scene.input.MouseEvent(
                                javafx.scene.input.MouseEvent.MOUSE_PRESSED,
                                5,
                                5,
                                5,
                                5,
                                javafx.scene.input.MouseButton.PRIMARY,
                                1,
                                false,
                                false,
                                false,
                                false,
                                true,
                                false,
                                false,
                                true,
                                false,
                                false,
                                null));
                assertFalse(panel.copyMenuShowing(), "a press in the prompt gives the keys back");

                rightClick.run();
                assertTrue(panel.copyMenuShowing());
                stage.setScene(new Scene(new javafx.scene.layout.StackPane(), 10, 10)); // the panel leaves the window
                assertFalse(panel.copyMenuShowing(), "the menu goes with the window the panel left");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void theEndOfATurnStopsCallsLeftRunning() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.setBusy(true);
            panel.toolCall(call("a", "Read A", "read", "in_progress"));
            panel.toolCall(call("b", "Read B", "read", "completed"));
            panel.setBusy(false);
            assertEquals("cancelled", panel.toolCard("a").status());
            assertEquals("completed", panel.toolCard("b").status());
        });
    }

    @Test
    void aThoughtIsOneClosedLineThatSaysHowLongItTookOnceTheAnswerStarts() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.appendThought("Let me look ");
            panel.appendThought("at Foo first.");
            List<Node> entries = transcript(panel).getChildren();
            assertEquals(1, entries.size(), "the chunks share one thought");
            AgentThoughtBlock thought = (AgentThoughtBlock) entries.get(0);
            assertEquals(tr("agent.thinking"), thought.titleText());
            assertFalse(textOf(thought).contains("Let me look"), "closed: the text is not laid out");

            now.set(2_000_000_000L);
            panel.appendChunk("Foo is a class.");
            assertEquals(tr("agent.thoughtFor", "2.0 s"), thought.titleText());
            assertEquals("Let me look at Foo first.", thought.text());
            thought.setExpanded(true);
            assertTrue(textOf(thought).contains("Let me look at Foo first."));

            panel.appendThought("Now Bar.");
            assertEquals(3, entries.size(), "a thought after the answer is a new one");
        });
    }

    @Test
    void aPromptIsATurnWithTheContextUnderIt() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.appendUserPrompt("Rename Foo", "Active file: Foo.java (line 3)");
            Node turn = transcript(panel).getChildren().get(0).lookup(".agent-user-turn");
            assertNotNull(turn, "the entry holds the prompt's card (and its hover row, under it)");
            assertEquals(tr("agent.you") + "Rename Foo" + "Active file: Foo.java (line 3)", textOf(turn));
            panel.appendUserPrompt("Again", null);
            assertEquals(
                    tr("agent.you") + "Again",
                    textOf(transcript(panel).getChildren().get(1).lookup(".agent-user-turn")));
        });
    }

    /** The buttons of a message's hover row, by their names. */
    private static List<String> buttonNames(Node bar) {
        List<String> out = new ArrayList<>();
        for (Node n : ((javafx.scene.Parent) bar).getChildrenUnmodifiable()) {
            if (n instanceof javafx.scene.control.Button b) {
                out.add(b.getAccessibleText());
            }
        }
        return out;
    }

    private static javafx.scene.control.Button button(Node bar, String name) {
        for (Node n : ((javafx.scene.Parent) bar).getChildrenUnmodifiable()) {
            if (n instanceof javafx.scene.control.Button b && name.equals(b.getAccessibleText())) {
                return b;
            }
        }
        throw new AssertionError("no " + name + " on " + buttonNames(bar));
    }

    /**
     * As in Claude Code Desktop, a prompt and a reply have a row under them that shows while the pointer is over them:
     * when they were sent, Copy, and Edit (a prompt) or Open in a New Tab (a reply) (docs/agent-message-hover.md).
     */
    @Test
    void aPromptAndAReplyHaveAHoverRowWithTheirTimeAndButtons() throws Exception {
        long at = System.currentTimeMillis() - 60_000;
        String time = ChatMessageBar.timeText(
                at,
                System.currentTimeMillis(),
                java.time.ZoneId.systemDefault(),
                java.util.Locale.getDefault(java.util.Locale.Category.FORMAT));
        List<String> toTab = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.setOnCodeToTab((code, language) -> toTab.add(language + ":" + code));
            panel.appendUserPrompt("Rename Foo", null, at);
            Node prompt = transcript(panel).getChildren().get(0);
            Node bar = prompt.lookup("." + ChatMessageBar.STYLE);
            assertNotNull(bar, "the prompt has a hover row");
            assertEquals(0.0, bar.getOpacity(), "hidden until the pointer is over the prompt");
            assertEquals(
                    time,
                    java.util.Objects.requireNonNull(ChatMessageBar.time(bar)).getText());
            assertEquals(List.of(tr("agent.copyMessage"), tr("agent.message.edit")), buttonNames(bar));
            javafx.scene.control.TextArea input = FxTestSupport.field(panel, "input");
            input.setText("first draft");
            button(bar, tr("agent.message.edit")).fire();
            assertEquals(
                    "first draft\n\nRename Foo", input.getText(), "Edit adds to what is written, never in its place");

            panel.appendChunk("**Done**", at);
            Node reply = transcript(panel).getChildren().get(1);
            Node replyBar = reply.lookup("." + ChatMessageBar.STYLE);
            assertNotNull(replyBar, "the reply has a hover row");
            assertEquals(
                    time,
                    java.util.Objects.requireNonNull(ChatMessageBar.time(replyBar))
                            .getText());
            assertEquals(List.of(tr("agent.copyMessage"), tr("agent.message.newTab")), buttonNames(replyBar));
            button(replyBar, tr("agent.message.newTab")).fire();
            assertEquals(List.of("md:**Done**"), toTab, "the reply's Markdown, in a new tab");

            panel.appendUserPrompt("From a replay", null, com.editora.session.TranscriptEvent.UNKNOWN_TIME);
            Node unknown = transcript(panel).getChildren().getLast().lookup("." + ChatMessageBar.STYLE);
            assertNull(ChatMessageBar.time(java.util.Objects.requireNonNull(unknown)), "no time when it is not known");
        });
    }

    @Test
    void theLastAnswerIsItsMarkdownWhileStreamingAndOnceFinished() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            assertNull(panel.lastAnswer());
            panel.appendUserPrompt("Hi", null);
            panel.appendChunk("**Hello** ");
            assertEquals("**Hello** ", panel.lastAnswer(), "while it streams");
            panel.appendChunk("there");
            panel.toolCall(call("t", "Read", "read", "completed"));
            assertEquals("**Hello** there", panel.lastAnswer(), "finished, past a tool card");
            panel.appendChunk("Second.");
            panel.setBusy(false);
            assertEquals("Second.", panel.lastAnswer());
        });
    }

    @Test
    void scrollingUpStopsFollowingTheEndAndJumpBringsItBack() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            Scene scene = new Scene(panel, 400, 300);
            for (int i = 0; i < 60; i++) {
                panel.appendLine("line " + i);
            }
            panel.applyCss();
            panel.layout();
            javafx.scene.control.ScrollPane scroll = FxTestSupport.field(panel, "transcriptScroll");
            assertTrue(panel.followsTail());
            assertFalse(panel.jumpShown());

            scroll.setVvalue(0.2); // the layout moves the view, the user did nothing
            assertTrue(panel.followsTail(), "only the user's own scrolling stops following the end");
            panel.appendLine("one more");
            panel.applyCss();
            panel.layout();
            assertEquals(scroll.getVmax(), scroll.getVvalue(), "new text brings the end back into view");

            scroll.setVvalue(0.2);
            panel.userScrolled(); // the user scrolls up to read
            assertFalse(panel.followsTail());
            assertTrue(panel.jumpShown());
            double reading = scroll.getVvalue();
            panel.appendLine("arrives while reading");
            assertFalse(panel.followsTail(), "reading back is not interrupted");
            assertTrue(scroll.getVvalue() <= reading + 1e-9, "the view did not jump to the end");

            panel.scrollToEnd();
            assertTrue(panel.followsTail());
            assertFalse(panel.jumpShown());
            assertEquals(scroll.getVmax(), scroll.getVvalue());
            assertNotNull(scene);
        });
    }

    @Test
    void cardsTrimmedFromTheTranscriptAreForgotten() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.toolCall(call("old", "Read", "read", "completed"));
            for (int i = 0; i < 2_100; i++) {
                panel.appendLine("l" + i);
            }
            assertNull(panel.toolCard("old"), "its card was trimmed, so an update for it starts a new one");
        });
    }

    @Test
    void aCardThatChangedFilesSaysTheLinesAndProblemsInItsHeadAndShowsTheChangeOpen() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            com.editora.agent.DiffPreview diff = com.editora.agent.DiffPreview.of("/p/Foo.java", "a\nb\n", "a\nB\nc\n");
            panel.toolCall(new AcpJson.ToolCall(
                    "e",
                    "Edit Foo.java",
                    "edit",
                    "completed",
                    List.of(),
                    "Edited.",
                    null,
                    List.of(diff),
                    new AcpJson.Problems(0, 0)));
            AgentToolCard card = panel.toolCard("e");
            String head = textOf(card);
            assertTrue(head.contains("+2") && head.contains("−1"), head);
            assertTrue(head.contains(tr("agent.problems.none")), head);
            assertTrue(card.accessibleName().contains(tr("agent.problems.none")), card.accessibleName());
            card.setExpanded(true);
            String open = textOf(card);
            assertTrue(open.contains("- b") && open.contains("+ B") && open.contains("+ c"), open);
            ((com.editora.editor.PressableLabel) card.lookup(".agent-diff .agent-tool-location")).fire();
            assertEquals(List.of(new AcpJson.Location("/p/Foo.java", 2)), opened, "opens at the first change");
        });
    }

    @Test
    void problemsSayErrorsWarningsOrNone() {
        assertEquals(tr("agent.problems.none"), AgentToolCard.problemsText(new AcpJson.Problems(0, 0)));
        assertEquals(tr("agent.problems.errors", 2), AgentToolCard.problemsText(new AcpJson.Problems(2, 0)));
        assertEquals(tr("agent.problems.warnings", 1), AgentToolCard.problemsText(new AcpJson.Problems(0, 1)));
        assertEquals(tr("agent.problems.both", 1, 3), AgentToolCard.problemsText(new AcpJson.Problems(1, 3)));
        assertEquals("errors", AgentToolCard.problemsStyle(new AcpJson.Problems(1, 3)));
        assertEquals("warnings", AgentToolCard.problemsStyle(new AcpJson.Problems(0, 3)));
        assertEquals("clear", AgentToolCard.problemsStyle(new AcpJson.Problems(0, 0)));
    }

    @Test
    void theTurnSummaryReviewsUndoesAndListsEachFile() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            int[] review = {0};
            int[] undo = {0};
            AgentTurnSummary summary = panel.appendTurnSummary(2, () -> review[0]++, () -> undo[0]++);
            summary.setFiles(List.of(
                    new AgentTurnSummary.FileChange(java.nio.file.Path.of("/p/A.java"), false, 3, 1),
                    new AgentTurnSummary.FileChange(java.nio.file.Path.of("/p/B.java"), true, 10, 0)));
            String shown = textOf(summary);
            assertTrue(shown.contains(tr("agent.summary.files", 2)), shown);
            assertTrue(shown.contains("+13") && shown.contains("−1"), "the totals: " + shown);
            assertTrue(shown.contains("A.java") && shown.contains("B.java") && shown.contains(tr("agent.diff.new")));
            for (javafx.scene.Node n : summary.lookupAll(".button")) {
                ((javafx.scene.control.Button) n).fire();
            }
            assertEquals(1, review[0]);
            assertEquals(1, undo[0]);
        });
    }

    @Test
    void aTurnsFileChangesCountAgainstTheOpenTextOrTheDisk(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        java.nio.file.Path open = dir.resolve("Open.java");
        java.nio.file.Path closed = dir.resolve("Closed.java");
        java.nio.file.Path made = dir.resolve("Made.java");
        java.nio.file.Files.writeString(closed, "x\ny\nz\n");
        java.nio.file.Files.writeString(made, "new\n");
        java.util.Map<java.nio.file.Path, String> before = new java.util.LinkedHashMap<>();
        before.put(open, "a\n");
        before.put(closed, "x\n");
        before.put(made, null);
        List<AgentTurnSummary.FileChange> changes =
                AgentCoordinator.fileChanges(before, java.util.Map.of(open, "a\nb\n"));
        assertEquals(
                List.of(
                        new AgentTurnSummary.FileChange(open, false, 1, 0),
                        new AgentTurnSummary.FileChange(closed, false, 2, 0),
                        new AgentTurnSummary.FileChange(made, true, 1, 0)),
                changes);
    }

    @Test
    void pureHelpersSayStatusDurationAndPlace() {
        assertEquals("✓", AgentToolCard.glyphFor("completed"));
        assertEquals("✗", AgentToolCard.glyphFor("failed"));
        assertEquals("…", AgentToolCard.glyphFor("in_progress"));
        assertEquals("○", AgentToolCard.glyphFor("pending"));
        assertEquals("running", AgentToolCard.styleOf("whatever"));
        assertEquals("0.0 s", AgentToolCard.duration(0));
        assertEquals("9.5 s", AgentToolCard.duration(9_500_000_000L));
        assertEquals("12 s", AgentToolCard.duration(12_000_000_000L));
        assertEquals("2 min 5 s", AgentToolCard.duration(125_000_000_000L));
        assertEquals("Foo.java:4", AgentToolCard.locationText(new AcpJson.Location("/a/b/Foo.java", 4)));
        assertEquals("Foo.java", AgentToolCard.locationText(new AcpJson.Location("Foo.java", null)));
    }

    private static String textOf(Node node) {
        StringBuilder out = new StringBuilder();
        collect(node, out);
        return out.toString();
    }

    private static void collect(Node node, StringBuilder out) {
        if (node.getStyleClass().contains(ChatMessageBar.STYLE)) {
            return; // the message's hover row (its time, its buttons): not its text
        }
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof Text text) {
            out.append(text.getText());
        } else if (node instanceof Labeled labeled) {
            if (labeled.getText() != null) {
                out.append(labeled.getText());
            }
            if (labeled.getGraphic() != null) {
                collect(labeled.getGraphic(), out);
            }
        } else if (node instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collect(child, out);
            }
        }
    }
}
