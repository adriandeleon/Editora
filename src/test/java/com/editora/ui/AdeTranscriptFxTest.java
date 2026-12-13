package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE window's transcript shows what a {@link TranscriptModel} holds: every kind of entry, a view attached
 * part-way through, and one chat in the ADE transcript and the AI Agent panel at once.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class) // the reply parses land in place
class AdeTranscriptFxTest {

    static final List<AcpJson.PermissionOption> OPTIONS = List.of(
            new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
            new AcpJson.PermissionOption("reject", "Reject", "reject_once"));

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void closeStages() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    /** A transcript of {@code model} in a window of its own, attached. */
    private AdeTranscript shown(TranscriptModel model) throws Exception {
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            // These tests are about the cards: each turn's work shows open, as with the setting on (P2's own tests
            // are AdeTurnsFxTest).
            t.setAlwaysExpandWork(true);
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
        awaitBuilt(view);
        return view;
    }

    /** Waits for the flow to lay out a cell for every entry shown (each test's chat fits in its window). */
    private static void awaitBuilt(AdeTranscript view) throws InterruptedException {
        FxTestSupport.awaitFxCondition(
                () -> view.shownEntries().stream().allMatch(e -> e.node != null), "a cell for every entry shown");
    }

    static AcpJson.ToolCall call(String id, String title, String status) {
        return new AcpJson.ToolCall(id, title, "read", status, List.of(), "", null);
    }

    static TranscriptEvent.TurnActions actions(Runnable keepAll) {
        return new TranscriptEvent.TurnActions(keepAll, () -> {}, () -> {}, () -> {});
    }

    @Test
    void showsEveryKindOfEntryTheModelHolds() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AtomicInteger retried = new AtomicInteger();
        AtomicInteger kept = new AtomicInteger();
        AtomicReference<String> answer = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Fix the build", "Main.java:12", false));
            model.add(new TranscriptEvent.Plan(List.of(
                    new AcpJson.PlanEntry("Read the log", "completed"),
                    new AcpJson.PlanEntry("Fix the test", "in_progress"))));
            model.add(new TranscriptEvent.Thought("The test is "));
            model.add(new TranscriptEvent.Thought("flaky."));
            model.add(new TranscriptEvent.ToolCall(call("t1", "Read pom.xml", "pending")));
            model.add(new TranscriptEvent.AgentText("The build **fails** "));
            model.add(new TranscriptEvent.AgentText("because of a test."));
            model.add(new TranscriptEvent.ToolCall(call("t1", null, "completed")));
            model.add(new TranscriptEvent.Line("note"));
            model.add(new TranscriptEvent.Failure("Rate limited", retried::incrementAndGet));
            model.askPermission(new AcpJson.PermissionRequest("Edit Main.java", OPTIONS, null), answer::set);
            long summary = model.turnSummary(1, actions(kept::incrementAndGet));
            model.turnFiles(summary, List.of(new TranscriptEvent.FileChange(Path.of("Main.java"), false, 3, 1)));
        });
        AdeTranscript view = shown(model);

        List<AdeTranscriptEntry> entries = FxTestSupport.callOnFx(view::entries);
        assertEquals(
                List.of(
                        AdeTranscriptEntry.Prompt.class,
                        AdeTranscriptEntry.Thought.class,
                        AdeTranscriptEntry.Tool.class,
                        AdeTranscriptEntry.Reply.class,
                        AdeTranscriptEntry.Line.class,
                        AdeTranscriptEntry.Failure.class,
                        AdeTranscriptEntry.Permission.class,
                        AdeTranscriptEntry.Summary.class),
                entries.stream().map(Object::getClass).toList(),
                "one entry per thing shown, the tool call's update applied to its own entry");

        FxTestSupport.runOnFx(() -> {
            // The reply, rendered as Markdown by the renderer the panel uses: no asterisks left, "fails" its own run.
            AdeTranscriptEntry.Reply reply = (AdeTranscriptEntry.Reply) entries.get(3);
            assertEquals("The build **fails** because of a test.".length(), reply.renderedChars);
            String shown = textOf(reply.node);
            assertTrue(shown.contains("fails") && !shown.contains("**"), shown);

            // The thought, closed to one line.
            AgentThoughtBlock thought = assertInstanceOf(AgentThoughtBlock.class, entries.get(1).node);
            assertFalse(thought.shown());
            assertEquals("The test is flaky.", thought.text());

            // The tool call, one compact row with its status.
            AgentToolCard tool = assertInstanceOf(AgentToolCard.class, entries.get(2).node);
            assertEquals("completed", tool.status());
            assertEquals("Read pom.xml", tool.titleText());

            // The failure's Retry sends it again, once.
            Button retry = button(entries.get(5).node, tr("agent.error.retry"));
            retry.fire();
            assertEquals(1, retried.get());
            assertTrue(retry.isDisabled());

            // The turn summary: data for the turn's footer, never shown itself (P2).
            assertFalse(view.shownEntries().contains(entries.get(7)));

            // The plan, live in the pinned task list, and the working row.
            AdeTurnCards box = view.turnCards();
            assertEquals(AdeTurnCards.State.WORKING, box.state());
            assertEquals(tr("ade.plan.title", 1, 2), box.titleText());
            assertTrue(box.taskCard().isVisible() && box.open(), "open while the turn works");
            assertTrue(view.busyShown());
            assertTrue(view.permissionPending());
        });

        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Busy(false)));
        FxTestSupport.runOnFx(() -> {
            assertFalse(view.busyShown());
            AdeTurnCards box = view.turnCards();
            assertEquals(AdeTurnCards.State.DONE, box.state());
            assertFalse(box.open(), "the task list folds to its line once the turn ends");
            assertTrue(view.footerLast(), "the turn's footer ends the transcript");
            // The footer's buttons are Review and Undo; Keep All stays on the IDE panel's card.
            assertEquals(
                    List.of(tr("agent.summary.review"), tr("agent.summary.undo")),
                    AdeTurnsFxTest.footerActions(view).stream()
                            .map(Button::getText)
                            .toList());
            assertEquals(
                    List.of("Main.java"),
                    AdeTurnsFxTest.chips(view).stream().map(Button::getText).toList());
            assertEquals(0, kept.get());
        });
    }

    @Test
    void aReplyStreamsIntoOneEntryAndEndsWithTheTurn() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Hi", null, false));
            model.add(new TranscriptEvent.AgentText("# Title\n\n"));
            model.add(new TranscriptEvent.AgentText("Some `code` here."));
        });
        FxTestSupport.awaitFxCondition(
                () -> view.entries().getLast() instanceof AdeTranscriptEntry.Reply r
                        && "# Title\n\nSome `code` here.".length() == r.renderedChars,
                "the streamed reply to render");
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Busy(false)));
        FxTestSupport.awaitFxCondition(() -> !view.rendering(), "the finished reply's render");
        FxTestSupport.runOnFx(() -> {
            assertEquals(2, view.entries().size(), "the prompt and the reply");
            assertTrue(view.footerLast(), "then the turn's footer");
            AdeTranscriptEntry.Reply reply =
                    (AdeTranscriptEntry.Reply) view.entries().get(1);
            assertFalse(reply.open, "the turn ended: the next chunk starts a new reply");
            model.add(new TranscriptEvent.AgentText("Next."));
            assertEquals(3, view.entries().size());
            assertInstanceOf(AdeTranscriptEntry.Reply.class, view.entries().get(2));
            assertTrue(view.footerLast(), "above the footer");
        });
    }

    @Test
    void aViewAttachedPartWayShowsWhatCameBeforeAndThenFollows() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AtomicReference<String> first = new AtomicReference<>();
        AtomicReference<String> second = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Title("Flaky test"));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Why does it fail?", null, false));
            model.add(new TranscriptEvent.ToolCall(call("t1", "Run tests", "in_progress")));
            long answered =
                    model.askPermission(new AcpJson.PermissionRequest("Run mvn test", OPTIONS, null), first::set);
            model.settlePermission(answered, "allow");
            model.add(new TranscriptEvent.ToolCall(call("t1", null, "completed")));
            model.askPermission(new AcpJson.PermissionRequest("Edit Main.java", OPTIONS, null), second::set);
            model.add(new TranscriptEvent.AgentText("It fails "));
        });
        AdeTranscript view = shown(model);

        FxTestSupport.runOnFx(() -> {
            assertEquals("Flaky test", view.title());
            assertTrue(view.busy() && view.busyShown());
            List<AdeTranscriptEntry> entries = view.entries();
            assertEquals(5, entries.size(), "prompt, tool, two requests, reply: " + entries);
            AgentToolCard tool = assertInstanceOf(AgentToolCard.class, entries.get(1).node);
            assertEquals("completed", tool.status());
            AdeDecisionRecord answeredLine = assertInstanceOf(AdeDecisionRecord.class, entries.get(2).node);
            assertEquals(
                    "✓ " + tr("ade.dock.record.allowedOnce", "Run mvn test"),
                    answeredLine.text(),
                    "the request answered before the view came shows answered");
            assertEquals("", answeredLine.timeText(), "when it was answered is not known to this view");
            assertInstanceOf(AdeDecisionRecord.class, entries.get(3).node);
            // The one still waiting is in the decision dock (P3).
            assertSame(entries.get(3), view.dock().shown());
            AgentPermissionCard waiting = view.dock().card();
            assertNotNull(waiting);
            assertFalse(waiting.answered());
            assertTrue(view.permissionPending());

            // The reply the replay ended on goes on growing with the next chunk.
            model.add(new TranscriptEvent.AgentText("because of a race."));
            assertEquals(5, view.entries().size());
            assertEquals(
                    "It fails because of a race.",
                    ((AdeTranscriptEntry.Reply) view.entries().getLast()).markdown());
        });
        assertNull(second.get());
        assertEquals("allow", first.get());
    }

    @Test
    void whatBeganBeforeTheViewCameSaysNoTimeItDidNotSee() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.Thought("Reading the log."));
            model.add(new TranscriptEvent.ToolCall(call("t1", "Run tests", "in_progress")));
        });
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setNanoClock(() -> 600_000_000_000_000L); // a machine up a week: a start of 0 read as a week-long call
            t.attach();
            return t;
        });
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.ToolCall(call("t1", null, "completed")));
            List<AdeTranscriptEntry> entries = view.entries();
            AgentThoughtBlock thought = (AgentThoughtBlock) entries.get(0).node(view);
            assertEquals(tr("agent.thought"), thought.titleText(), "no \"Thought for 0.0 s\" for a replayed thought");
            AgentToolCard card = (AgentToolCard) entries.get(1).node(view);
            assertEquals("completed", card.status());
            assertEquals(
                    0L, (long) FxTestSupport.<Long>field(card, "elapsedNanos"), "no duration: its start was not seen");
        });
    }

    @Test
    void aClearedChatEmptiesTheView() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("One", null, false));
            model.add(new TranscriptEvent.ToolCall(call("t1", "Read", "completed")));
            model.clear();
            assertEquals(List.of(), view.entries());
            assertEquals(0, view.chars());
            model.add(new TranscriptEvent.ToolCall(call("t1", "Read again", "pending")));
            assertEquals(1, view.entries().size(), "the old call's id starts a new entry after a clear");
        });
    }

    /**
     * MENU-09 (Pauta 6.2.0): the prompt cards take no focus, so the Menu key and Shift+F10 on the transcript open the
     * newest prompt's menu (Rewind to here) under its card; a right-click off the cards opens none.
     */
    @Test
    void theMenuKeyOnTheTranscriptOpensTheNewestPromptsMenuUnderItsCard() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        List<Integer> rewound = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            view.setOnRewind(rewound::add);
            for (String p : List.of("One", "Two", "Three")) {
                model.add(new TranscriptEvent.UserPrompt(p, null, false));
                model.add(new TranscriptEvent.AgentText("Reply to " + p));
            }
        });
        awaitBuilt(view);
        FxTestSupport.runOnFx(() -> {
            view.applyCss();
            view.layout();
            Node scroll = FxTestSupport.field(view, "scroll");
            javafx.geometry.Bounds whole = scroll.localToScreen(scroll.getBoundsInLocal());
            scroll.fireEvent(new javafx.scene.input.ContextMenuEvent(
                    javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                    5,
                    5,
                    whole.getMinX() + 5,
                    whole.getMaxY() - 5,
                    false,
                    null));
            assertNull(showingMenu(), "a right-click off the cards opens no menu");

            scroll.fireEvent(new javafx.scene.input.ContextMenuEvent(
                    javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                    scroll.getLayoutBounds().getWidth() / 2,
                    scroll.getLayoutBounds().getHeight() / 2,
                    whole.getCenterX(),
                    whole.getCenterY(),
                    true,
                    null));
            javafx.scene.control.ContextMenu menu = showingMenu();
            assertTrue(menu != null, "the keyboard opened a prompt's menu");
            Node newest = view.entries().stream()
                    .filter(e -> e instanceof AdeTranscriptEntry.Prompt)
                    .reduce((a, b) -> b)
                    .orElseThrow()
                    .node;
            javafx.geometry.Bounds card = newest.localToScreen(newest.getBoundsInLocal());
            assertEquals(card.getMaxY(), menu.getAnchorY(), 1.0, "under the newest prompt's card");
            assertEquals(tr("ade.rewind.menu"), menu.getItems().get(0).getText());
            // MENU-15: the row rewinds this prompt; the Rewind command opens a picker, so its chord is not this row's.
            assertNull(com.editora.editor.MenuChords.commandOf(menu.getItems().get(0)), "no other action's chord");
            menu.getItems().get(0).fire();
            menu.hide();
            assertEquals(List.of(3), rewound, "Rewind to here acts on that prompt");
        });
    }

    private static List<String> buttonNames(Node bar) {
        List<String> out = new ArrayList<>();
        for (Node n : ((Parent) bar).getChildrenUnmodifiable()) {
            if (n instanceof Button b) {
                out.add(b.getAccessibleText());
            }
        }
        return out;
    }

    /**
     * As in Claude Code Desktop, a prompt card and a reply have a row under them, shown on hover or focus: when they
     * were sent, Copy, and on a prompt Edit (into the composer) and Rewind to here (docs/agent-message-hover.md). The
     * times are the model's, so a chat opened again from its log still says when.
     */
    @Test
    void aPromptAndAReplyHaveAHoverRowWithTheirTimeAndButtons() throws Exception {
        long at = System.currentTimeMillis() - 60_000;
        TranscriptModel model = new TranscriptModel(() -> java.time.Instant.ofEpochMilli(at));
        AdeTranscript view = shown(model);
        List<String> edited = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            view.setOnRewind(turn -> {});
            view.setOnEditPrompt(edited::add);
            model.add(new TranscriptEvent.UserPrompt("Rename Foo", null, false));
            model.add(new TranscriptEvent.AgentText("Done."));
            model.add(new TranscriptEvent.Busy(false));
        });
        awaitBuilt(view);
        String time = ChatMessageBar.timeText(
                at,
                System.currentTimeMillis(),
                java.time.ZoneId.systemDefault(),
                java.util.Locale.getDefault(java.util.Locale.Category.FORMAT));
        FxTestSupport.runOnFx(() -> {
            Node prompt = view.entries().get(0).node;
            Node bar = prompt.lookup("." + ChatMessageBar.STYLE);
            assertNotNull(bar, "the prompt card has a hover row");
            assertEquals(0.0, bar.getOpacity(), "hidden until hovered or focused");
            assertEquals(
                    time,
                    java.util.Objects.requireNonNull(ChatMessageBar.time(bar)).getText());
            assertEquals(
                    List.of(tr("agent.copyMessage"), tr("ade.message.copyToComposer"), tr("ade.rewind.button")),
                    buttonNames(bar));
            for (Node n : ((Parent) bar).getChildrenUnmodifiable()) {
                if (n instanceof Button b && tr("ade.message.copyToComposer").equals(b.getAccessibleText())) {
                    b.fire();
                }
            }
            assertEquals(List.of("Rename Foo"), edited, "Edit gives the prompt's text to the composer");

            AdeTranscriptEntry.Reply reply =
                    (AdeTranscriptEntry.Reply) view.entries().get(1);
            assertNotNull(AdeTranscriptEntry.Reply.content(reply.node), "the reply renders inside its card");
            Node replyBar = reply.node.lookup("." + ChatMessageBar.STYLE);
            assertNotNull(replyBar, "the reply has a hover row");
            assertEquals(
                    time,
                    java.util.Objects.requireNonNull(ChatMessageBar.time(replyBar))
                            .getText());
            assertEquals(List.of(tr("agent.copyMessage")), buttonNames(replyBar));
        });
        FxTestSupport.awaitFxCondition(
                () -> ((AdeTranscriptEntry.Reply) view.entries().get(1)).renderedChars == "Done.".length(),
                "the reply rendered in its card");
    }

    /**
     * ADE full review 2026-12-10, U10: each prompt card has a ↶ button, shown on hover or focus, that rewinds to that
     * prompt; a prompt rewound already has none.
     */
    @Test
    void aPromptCardsRewindButtonRewindsToThatPromptAndGoesOnceRewound() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        List<Integer> rewound = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            view.setOnRewind(rewound::add);
            model.add(new TranscriptEvent.UserPrompt("One", null, false));
            model.add(new TranscriptEvent.AgentText("Reply"));
            model.add(new TranscriptEvent.UserPrompt("Two", null, false));
        });
        awaitBuilt(view);
        FxTestSupport.runOnFx(() -> {
            view.applyCss();
            view.layout();
            Node first = view.entries().get(0).node;
            Button button = AdeTranscriptEntry.Prompt.rewindButton(first);
            assertTrue(button != null, "the first prompt has a ↶ button");
            assertEquals(tr("ade.rewind.button"), button.getAccessibleText());
            Node bar = button.getParent(); // the prompt's hover row, which holds it (docs/agent-message-hover.md)
            assertTrue(bar.getStyleClass().contains(ChatMessageBar.STYLE), "on the prompt's hover row");
            assertEquals(0.0, bar.getOpacity(), "hidden until hovered or focused");
            assertTrue(button.isFocusTraversable(), "yet the keyboard finds it");
            button.requestFocus();
            assertEquals(1.0, bar.getOpacity(), "shown once it has the keyboard");
            button.fire();
            assertEquals(List.of(1), rewound);
            model.add(new TranscriptEvent.Rewound(1, 2, "Rewound"));
        });
        awaitBuilt(view);
        FxTestSupport.runOnFx(() -> {
            for (AdeTranscriptEntry e : view.entries()) {
                if (e instanceof AdeTranscriptEntry.Prompt) {
                    assertNull(AdeTranscriptEntry.Prompt.rewindButton(view.nodeFor(e)), "rewound: nothing to rewind");
                }
            }
        });
    }

    /**
     * ADE full review 2026-12-10, T11: Alt+↑ and Alt+↓ walk the keyboard over the cards that have a menu, the Menu key
     * opens the menu of the card it is on, and Esc lets go.
     */
    @Test
    void altArrowsWalkTheCardsAndTheMenuKeyOpensTheMenuOfTheCardReached() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        List<Integer> rewound = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            view.setOnRewind(rewound::add);
            for (String p : List.of("One", "Two")) {
                model.add(new TranscriptEvent.UserPrompt(p, null, false));
                model.add(new TranscriptEvent.AgentText("Reply to " + p));
            }
        });
        awaitBuilt(view);
        FxTestSupport.runOnFx(() -> {
            view.applyCss();
            view.layout();
            assertFalse(view.showCursorMenu(), "on no card yet");
            Node scroll = FxTestSupport.field(view, "scroll");
            scroll.fireEvent(key(javafx.scene.input.KeyCode.UP, true));
            AdeTranscriptEntry at = view.cursor();
            assertTrue(at instanceof AdeTranscriptEntry.Reply, "↑ from the screen: its newest card, the reply");
            assertTrue(at.node.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("cursor")));
            scroll.fireEvent(key(javafx.scene.input.KeyCode.UP, true));
            assertTrue(view.cursor() instanceof AdeTranscriptEntry.Prompt p && p.text.equals("Two"));
            assertFalse(at.node.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("cursor")));

            assertTrue(view.showCursorMenu());
            javafx.scene.control.ContextMenu menu = showingMenu();
            assertTrue(menu != null);
            menu.getItems().get(0).fire();
            menu.hide();
            assertEquals(List.of(2), rewound, "the menu of the card reached: Rewind to prompt two");

            scroll.fireEvent(key(javafx.scene.input.KeyCode.DOWN, true));
            assertSame(at, view.cursor());
            assertFalse(view.moveCursor(true), "nothing past the newest card");
            scroll.fireEvent(key(javafx.scene.input.KeyCode.ESCAPE, false));
            assertNull(view.cursor());
        });
    }

    private static javafx.scene.input.KeyEvent key(javafx.scene.input.KeyCode code, boolean alt) {
        return new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", code, false, false, alt, false);
    }

    /**
     * M6 Pauta P3 (ACC-01): the name sweep reaches a chat's transcript, not only the empty window: the cards, a
     * failed turn's Retry, the permission card, the recap's Review and Undo, the agent's own reply buttons and the
     * prompt card's menu (Rewind to here).
     */
    @Test
    void everyControlOfAChatsTranscriptAndItsRecapHasAName() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        AccessibleNames names = new AccessibleNames();
        FxTestSupport.runOnFx(() -> {
            view.setOnRewind(at -> {});
            view.turnCards().setAsker(new AdeRecapAsker(new AdeRecapAsker.Host() {
                @Override
                public @org.jspecify.annotations.Nullable String lastReply() {
                    return model.lastReply();
                }

                @Override
                public void reply(String text) {}

                @Override
                public boolean run(String id) {
                    return true;
                }
            }));
            model.add(new TranscriptEvent.UserPrompt("Fix the build", "Main.java:12", false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.Plan(List.of(new AcpJson.PlanEntry("Fix the test", "completed"))));
            model.add(new TranscriptEvent.Thought("The test is flaky."));
            model.add(new TranscriptEvent.ToolCall(call("t1", "Read pom.xml", "completed")));
            model.add(new TranscriptEvent.AgentText("Fixed."));
            model.add(new TranscriptEvent.Failure("Rate limited", () -> {}));
            model.askPermission(new AcpJson.PermissionRequest("Edit Main.java", OPTIONS, null), a -> {});
            long summary = model.turnSummary(1, actions(() -> {}));
            model.turnFiles(summary, List.of(new TranscriptEvent.FileChange(Path.of("Main.java"), false, 3, 1)));
            model.add(new TranscriptEvent.Busy(false));
        });
        awaitBuilt(view);
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    List.of(tr("agent.summary.review"), tr("agent.summary.undo")),
                    AdeTurnsFxTest.footerActions(view).stream()
                            .map(Button::getText)
                            .toList(),
                    "the turn's footer: Review and Undo (P2)");
            names.scene(view.getScene(), "a chat's transcript, its work line, footer, Review and Undo");
            AdeTranscriptEntry.Prompt prompt =
                    (AdeTranscriptEntry.Prompt) view.entries().get(0);
            names.rows(prompt.menu(view).getItems(), "a prompt card's menu");

            model.add(new TranscriptEvent.UserPrompt("Push it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.AgentText(
                    "Pushed. <!-- editora:ask {\"question\": \"Open a PR?\", \"buttons\": ["
                            + "{\"label\": \"Yes, open it\", \"reply\": \"Open the PR.\"},"
                            + "{\"label\": \"Open Settings\", \"command\": \"settings.show\"}]} -->"));
            model.add(new TranscriptEvent.Busy(false));
        });
        awaitBuilt(view);
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    List.of("Yes, open it"),
                    view.turnCards().askButtons().stream().map(Button::getText).toList(),
                    "the agent's reply button; its unknown command is text");
            names.scene(view.getScene(), "a chat's transcript, the agent's reply buttons");
        });
        assertTrue(names.controls > 8, "the walk found the cards' controls: " + names.controls);
        assertEquals(java.util.Map.of(), names.unnamed(), "every control has an accessible name (ACC-01)");
    }

    /**
     * M6 audit P4 (MENU-05): replies, thoughts, tool cards and failures have a right-click menu too, not only prompts.
     * Its Copy row copies that card's text; a prompt's menu has Copy after Rewind to here. The command
     * {@code ade.transcript.copyLastReply} does a reply's Copy from the keyboard and the palette.
     */
    @Test
    void everyCardWithTextHasARightClickMenuThatCopiesIt() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Fix the build", null, false));
            model.add(new TranscriptEvent.Thought("The test is flaky"));
            model.add(new TranscriptEvent.ToolCall(call("t1", "Read Main.java", "completed")));
            model.add(new TranscriptEvent.AgentText("It is **fixed** now."));
            model.add(new TranscriptEvent.Failure("The agent stopped.", null));
        });
        awaitBuilt(view);
        FxTestSupport.runOnFx(() -> {
            view.applyCss();
            view.layout();
            java.util.Map<Class<?>, String> copied = new java.util.LinkedHashMap<>();
            for (AdeTranscriptEntry e : view.entries()) {
                if (e.copyText() == null) {
                    continue; // the wrap-up card: its rows are buttons and commands of their own
                }
                Node card = e.node;
                assertNotNull(card);
                javafx.geometry.Bounds b = card.localToScreen(card.getBoundsInLocal());
                card.fireEvent(new javafx.scene.input.ContextMenuEvent(
                        javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                        2,
                        2,
                        b.getMinX() + 2,
                        b.getMinY() + 2,
                        false,
                        null));
                javafx.scene.control.ContextMenu menu = showingMenu();
                assertNotNull(menu, "a right-click on the " + e.getClass().getSimpleName() + " card opens its menu");
                javafx.scene.control.MenuItem copy = menu.getItems().getLast();
                assertEquals("Copy", copy.getText(), e.getClass().getSimpleName());
                javafx.scene.input.Clipboard.getSystemClipboard().clear();
                copy.fire();
                menu.hide();
                copied.put(
                        e.getClass(),
                        javafx.scene.input.Clipboard.getSystemClipboard().getString());
            }
            assertEquals("Fix the build", copied.get(AdeTranscriptEntry.Prompt.class));
            assertEquals("The test is flaky", copied.get(AdeTranscriptEntry.Thought.class));
            assertEquals("Read Main.java", copied.get(AdeTranscriptEntry.Tool.class));
            assertEquals("It is **fixed** now.", copied.get(AdeTranscriptEntry.Reply.class), "the Markdown");
            assertEquals("The agent stopped.", copied.get(AdeTranscriptEntry.Failure.class));
            assertEquals(5, copied.size(), "each kind of card was right-clicked: " + copied.keySet());
        });
    }

    /** The context menu showing, if any. */
    private static javafx.scene.control.@org.jspecify.annotations.Nullable ContextMenu showingMenu() {
        for (javafx.stage.Window w : javafx.stage.Window.getWindows()) {
            if (w instanceof javafx.scene.control.ContextMenu m && m.isShowing()) {
                return m;
            }
        }
        return null;
    }

    @Test
    void aRequestAnsweredInOneViewIsAnsweredInTheOther() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        AtomicReference<String> heard = new AtomicReference<>();
        AgentPanel panel = FxTestSupport.callOnFx(() -> {
            AgentPanel p = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
            p.setPermissionClock(clock::get);
            model.attach(new AgentPanelView(p, model));
            return p;
        });
        AdeTranscript ade = shown(model);
        FxTestSupport.runOnFx(() -> ade.setPermissionClock(clock::get));

        // Answered in the ADE: the panel's card is settled too, with the same answer.
        FxTestSupport.runOnFx(() -> {
            model.askPermission(new AcpJson.PermissionRequest("Edit Main.java", OPTIONS, null), heard::set);
        });
        awaitBuilt(ade);
        AgentPermissionCard panelCard =
                FxTestSupport.callOnFx(() -> panel.pendingPermissions().getFirst());
        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
        FxTestSupport.runOnFx(() -> {
            AgentPermissionCard adeCard = ade.dock().card(); // the ADE's request waits in the dock (P3)
            assertNotNull(adeCard);
            assertNotNull(adeCard.dockReject());
            adeCard.dockReject().fire();
            assertEquals("reject", heard.get());
            assertFalse(panel.permissionPending(), "the panel's card is settled by the ADE's answer");
            assertEquals("reject_once", panelCard.answeredKind());
            assertFalse(ade.permissionPending());
        });

        // Answered in the panel: the ADE's card is settled too.
        FxTestSupport.runOnFx(() -> {
            model.askPermission(new AcpJson.PermissionRequest("Run mvn test", OPTIONS, null), heard::set);
        });
        awaitBuilt(ade);
        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
        FxTestSupport.runOnFx(() -> {
            assertTrue(ade.permissionPending());
            AgentPermissionCard adeCard = ade.dock().card();
            assertNotNull(adeCard);
            assertTrue(panel.answerPermission("allow_once"));
            assertEquals("allow", heard.get());
            assertFalse(ade.permissionPending(), "the ADE's card is settled by the panel's answer");
            assertEquals("allow_once", adeCard.answeredKind());
            assertFalse(ade.dock().waits(), "the dock lets go of it");
            assertFalse(ade.answerPermission("reject_once"), "nothing left to answer");
            assertEquals(0, model.pendingPermissions());
        });
    }

    @Test
    void aCommandAnswersTheOldestRequestEvenWhenItsCardIsOffScreen() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AtomicReference<String> heard = new AtomicReference<>();
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setPermissionClock(clock::get);
            t.attach(); // never shown: no card built
            model.askPermission(new AcpJson.PermissionRequest("Edit", OPTIONS, null), heard::set);
            return t;
        });
        FxTestSupport.runOnFx(() -> {
            assertNull(view.entries().getFirst().node);
            // Review L6: with no card built, a chord within the card's grace period is no answer either.
            assertFalse(view.answerPermission("reject_once"), "asked too recently");
            assertNull(heard.get());
            assertTrue(view.permissionPending());
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            assertTrue(view.answerPermission("reject_once"));
            assertEquals("reject", heard.get());
            assertFalse(view.permissionPending());
        });
    }

    static Button button(Node root, String text) {
        List<Button> found = new ArrayList<>();
        collect(root, n -> {
            if (n instanceof Button b && text.equals(b.getText())) {
                found.add(b);
            }
        });
        assertFalse(found.isEmpty(), "no button " + text);
        return found.getFirst();
    }

    static String textOf(Node node) {
        StringBuilder out = new StringBuilder();
        collect(node, n -> {
            if (n instanceof Text t) {
                out.append(t.getText());
            } else if (n instanceof Labeled l) {
                out.append(l.getText());
            }
        });
        return out.toString();
    }

    private static void collect(Node node, java.util.function.Consumer<Node> visit) {
        visit.accept(node);
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collect(child, visit);
            }
        }
    }
}
