package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import javafx.scene.Node;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.test.TestCounts;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The chat panel as the agent layout redesign left it (docs/harness-view-review-2026-12-06.md): calls that only look
 * fold into one quiet line, a change shows open for its turn, the composer's prompt grows with its lines, and in the
 * agent layout what the chat used moves to the status bar's line.
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class AgentPanelLayoutFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private final AtomicLong now = new AtomicLong();

    private AgentPanel panel() {
        AgentPanel panel = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
        panel.setNanoClock(now::get);
        return panel;
    }

    private static List<Node> entries(AgentPanel panel) {
        VBox box = FxTestSupport.field(panel, "transcriptBox");
        return box.getChildren();
    }

    private static AcpJson.ToolCall call(String id, String title, String kind, String status) {
        return new AcpJson.ToolCall(id, title, kind, status, List.of(), "", null);
    }

    private static AcpJson.ToolCall edit(String id, String path) {
        DiffPreview diff = DiffPreview.of(path, "a\nb\n", "a\nB\nc\n");
        return new AcpJson.ToolCall(
                id,
                "Edit " + path,
                "edit",
                "completed",
                List.of(),
                "",
                null,
                List.of(diff),
                new AcpJson.Problems(0, 0));
    }

    /**
     * Agent: Show Every Step (docs/harness-ui-comparison-2026-12-06.md, item 4): every quiet line, card and thought
     * opens, including those still to come, and turning it off puts each back as it was.
     */
    @Test
    void showEveryStepOpensEveryStepAndOffPutsEachBack() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.toolCall(call("r1", "Read Foo.java", "read", "completed"));
            panel.toolCall(call("r2", "Read Bar.java", "read", "completed"));
            panel.toolCall(call("x1", "mvn test", "execute", "completed"));
            AgentStepGroup group =
                    assertInstanceOf(AgentStepGroup.class, entries(panel).get(0));
            AgentToolCard command =
                    assertInstanceOf(AgentToolCard.class, entries(panel).get(1));
            assertFalse(group.expanded());
            assertFalse(command.expanded());

            panel.setStepDetail(true);
            assertTrue(group.expanded(), "the quiet line opens");
            assertTrue(group.cards().stream().allMatch(AgentToolCard::expanded), "and each of its steps");
            assertTrue(command.expanded());
            panel.toolCall(call("r3", "Read Baz.java", "read", "completed"));
            AgentStepGroup later =
                    assertInstanceOf(AgentStepGroup.class, entries(panel).get(2));
            assertTrue(later.cards().get(0).expanded(), "a step that comes later shows open too");

            panel.setStepDetail(false);
            assertFalse(group.expanded(), "each back as it was");
            assertFalse(command.expanded());
            assertFalse(later.cards().get(0).expanded());
        });
    }

    @Test
    void callsThatOnlyLookFoldIntoOneQuietLineAndAnEditKeepsItsCard() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.toolCall(call("r1", "Read Foo.java", "read", "completed"));
            panel.toolCall(call("s1", "Find references to Bar", "search", "completed"));
            panel.toolCall(call("r2", "Read FooTest.java", "read", "completed"));
            assertEquals(1, entries(panel).size(), "three looks are one line");
            AgentStepGroup group =
                    assertInstanceOf(AgentStepGroup.class, entries(panel).get(0));
            assertEquals("Read Foo.java · Find references to Bar · Read FooTest.java", group.summaryText());
            assertFalse(group.expanded(), "closed: one line");
            assertTrue(panel.toolCard("r1").getStyleClass().contains("quiet"));

            panel.toolCall(edit("e1", "/p/Foo.java"));
            assertEquals(2, entries(panel).size());
            assertSame(panel.toolCard("e1"), entries(panel).get(1), "a change keeps its card");
            assertFalse(panel.toolCard("e1").getStyleClass().contains("quiet"));

            panel.toolCall(call("r3", "Read Bar.java", "read", "completed"));
            assertEquals(3, entries(panel).size(), "a look after the change starts a new line");
        });
    }

    @Test
    void aLookThatFailsOpensItsLine() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.toolCall(call("r1", "Read A", "read", "completed"));
            panel.toolCall(call("r2", "Read B", "read", "in_progress"));
            AgentStepGroup group = (AgentStepGroup) entries(panel).get(0);
            assertFalse(group.expanded());
            panel.toolCall(new AcpJson.ToolCall("r2", null, null, "failed", List.of(), "no such file", null));
            assertTrue(group.expanded(), "the failure shows");
            assertTrue(group.getStyleClass().contains("failed"));
            panel.toolCall(call("r3", "Read C", "read", "completed"));
            assertEquals(2, entries(panel).size(), "a line with a failure takes no more steps");
        });
    }

    @Test
    void aChangeShowsOpenForItsTurnAndClosesWhenTheNextOneStarts() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            List<String> reviewed = new ArrayList<>();
            panel.setOnReviewDiff(reviewed::add);
            panel.appendUserPrompt("Change Foo", null);
            panel.toolCall(edit("e1", "/p/Foo.java"));
            AgentToolCard card = panel.toolCard("e1");
            assertTrue(card.expanded(), "the change is shown, not one click away");
            com.editora.editor.PressableLabel review =
                    (com.editora.editor.PressableLabel) card.lookup(".agent-diff-review");
            assertEquals(tr("agent.diff.openDiff"), review.getText());
            review.fire();
            assertEquals(List.of("/p/Foo.java"), reviewed);

            panel.appendUserPrompt("Now Bar", null);
            assertFalse(card.expanded(), "the last turn's change closes as the next turn starts");
        });
    }

    @Test
    void aChangeTheUserClosedStaysClosed() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.toolCall(edit("e1", "/p/Foo.java"));
            AgentToolCard card = panel.toolCard("e1");
            ((com.editora.editor.PressableBox) card.lookup(".agent-tool-head")).fire();
            assertFalse(card.expanded());
            panel.appendUserPrompt("Again", null);
            assertFalse(card.expanded());
        });
    }

    /** Regression (found running the real app): the edited lines the tool told the model showed again under the diff. */
    @Test
    void aShownChangeIsItsDiffNotTheToolsOutputAgain() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            DiffPreview diff = DiffPreview.of("/p/Foo.java", "a\n", "b\n");
            panel.toolCall(new AcpJson.ToolCall(
                    "e1",
                    "Edit Foo.java",
                    "edit",
                    "completed",
                    List.of(),
                    "Edited Foo.java: 1 replacement.\n1| b",
                    null,
                    List.of(diff),
                    null));
            AgentToolCard card = panel.toolCard("e1");
            assertTrue(card.expanded());
            assertNull(findShownOutput(card), "the diff is the change");
            panel.toolCall(new AcpJson.ToolCall("e1", null, null, "failed", List.of(), "", null));
            assertTrue(findShownOutput(card) != null, "a failed change says what the tool said");
        });
    }

    private static @org.jspecify.annotations.Nullable Node findShownOutput(AgentToolCard card) {
        VBox body = (VBox) card.lookup(".agent-tool-body");
        return body.getChildren().stream()
                .filter(n -> n.getStyleClass().contains("agent-tool-output"))
                .findFirst()
                .orElse(null);
    }

    /** Regression (found running the real app): the status line said the context twice. */
    @Test
    void theStatusLineSaysTheContextOnce() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            List<String> line = new ArrayList<>();
            panel.setOnLayoutSummary(text -> line.add(text == null ? "<none>" : text));
            panel.setLayoutState(true, true);
            panel.setContextUse(32_000, 128_000);
            assertEquals(tr("agent.layout.status") + " · 32k / 128k", line.get(line.size() - 1));
            panel.setUsage("$0.03 · 32k / 128k tokens");
            assertEquals(tr("agent.layout.status") + " · $0.03 · 32k / 128k tokens", line.get(line.size() - 1));
        });
    }

    @Test
    void theInlineDiffShowsItsFirstLinesAndCountsTheRest() throws Exception {
        FxTestSupport.runOnFx(() -> {
            StringBuilder before = new StringBuilder();
            StringBuilder after = new StringBuilder();
            for (int i = 0; i < 30; i++) {
                before.append("line ").append(i).append('\n');
                after.append("LINE ").append(i).append('\n');
            }
            DiffPreview diff = DiffPreview.of("/p/Big.java", before.toString(), after.toString());
            VBox view = (VBox) AgentDiffView.of(diff, l -> {}, null, AgentToolCard.INLINE_DIFF_LINES);
            long rows = view.getChildren().stream()
                    .filter(n -> n.getStyleClass().contains("agent-diff-line"))
                    .count();
            assertEquals(AgentToolCard.INLINE_DIFF_LINES, rows);
            assertNull(view.lookup(".agent-diff-review"), "no link without a way to review");
            assertTrue(view.lookup(".agent-diff-more") != null, "the rest is counted");
        });
    }

    @Test
    void inTheAgentLayoutWhatTheChatUsedIsTheStatusBarsLine() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            List<String> line = new ArrayList<>();
            panel.setOnLayoutSummary(text -> line.add(text == null ? "<none>" : text));
            panel.setModeLabel("Edit");
            panel.setUsage("41.2k tokens · $0.03");
            assertEquals("<none>", line.get(line.size() - 1), "off: no line");
            assertEquals("41.2k tokens · $0.03", panel.usageText());

            panel.setLayoutState(true, true);
            assertEquals(tr("agent.layout.status") + " · Edit · 41.2k tokens · $0.03", line.get(line.size() - 1));
            assertFalse(panel.backToChatShown(), "the chat is alone");
            panel.setLayoutState(true, false);
            assertTrue(panel.backToChatShown(), "something is beside it: the way back shows");
            panel.setLayoutState(false, false);
            assertEquals("<none>", line.get(line.size() - 1));
            assertFalse(panel.backToChatShown());
        });
    }

    @Test
    void theWorkspaceLinksSayWhatTheyHoldAndOpenTheirWindow() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            List<String> openedIds = new ArrayList<>();
            panel.setWorkspaceLinks(List.of(
                    new AgentPanel.WorkspaceLink("commit", "Commit", "2", () -> openedIds.add("commit")),
                    new AgentPanel.WorkspaceLink("terminal", "Terminal", "", () -> openedIds.add("terminal"))));
            assertEquals(List.of("Commit, 2", "Terminal"), panel.chats().workspaceLinks());
            panel.chats().openWorkspaceLink(1);
            assertEquals(List.of("terminal"), openedIds);
        });
    }

    /** Regression (found running the real app): the Workspace counts stayed as they were before the turn. */
    @Test
    void theEndOfATurnIsHeardSoTheCountsFollowIt() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            int[] ended = {0};
            panel.setOnTurnEnded(() -> ended[0]++);
            panel.setBusy(true);
            assertEquals(0, ended[0]);
            panel.setBusy(false);
            assertEquals(1, ended[0]);
        });
    }

    @Test
    void thePromptIsOneLineThatGrowsWithItsLines() {
        assertEquals(1, AgentPanel.promptRows(null));
        assertEquals(1, AgentPanel.promptRows("one line"));
        assertEquals(3, AgentPanel.promptRows("a\nb\nc"));
        assertEquals(AgentPanel.MAX_PROMPT_ROWS, AgentPanel.promptRows("\n".repeat(40)));
    }

    @Test
    void whatCountsAsAQuietStep() {
        assertTrue(AgentToolCard.quiet("read", "completed", false));
        assertTrue(AgentToolCard.quiet("search", "in_progress", false));
        assertFalse(AgentToolCard.quiet("read", "failed", false), "a failure is never quiet");
        assertFalse(AgentToolCard.quiet("edit", "completed", true));
        assertFalse(AgentToolCard.quiet("execute", "completed", false));
        assertFalse(AgentToolCard.quiet(null, "completed", false), "unknown keeps its card");
        assertEquals("completed", AgentStepGroup.statusOf(List.of("completed", "completed")));
        assertEquals("in_progress", AgentStepGroup.statusOf(List.of("completed", "pending")));
        assertEquals("failed", AgentStepGroup.statusOf(List.of("in_progress", "failed")));
    }

    @Test
    void theWorkspaceCountsReadAtAGlance() {
        assertEquals("6 ✓", AgentLayout.testsText(new TestCounts(6, 6, 0, 0, 0, 0)));
        assertEquals("2 ✗", AgentLayout.testsText(new TestCounts(6, 4, 1, 1, 0, 0)));
        assertEquals("…", AgentLayout.testsText(new TestCounts(6, 2, 0, 0, 0, 4)));
        assertEquals("", AgentLayout.testsText(new TestCounts(0, 0, 0, 0, 0, 0)));
    }
}
