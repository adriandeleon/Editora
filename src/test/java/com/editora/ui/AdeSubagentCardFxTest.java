package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.session.SubagentRun;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The subagent card (docs/ade-side-sessions.md, A2): a run takes its call's place in the ADE transcript, folded, with
 * its latest step on its line; it opens and folds by mouse and keys, its steps then following it as entries of their
 * own; Stop asks the agent to stop it; ended, it shows its report. The IDE panel shows the folded card only, with Show
 * steps in the ADE. Every control of it has a name (ACC-01).
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeSubagentCardFxTest {

    private static final String CHILD = "chat/a1";

    private TranscriptModel model;
    private AdeTranscript view;
    private Stage stage;
    private final List<String> stopped = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void close() throws Exception {
        if (stage != null) {
            FxTestSupport.runOnFx(stage::close);
        }
    }

    /** A transcript shown in a window, with Stop on its cards recorded. */
    private void show(boolean stops) throws Exception {
        model = new TranscriptModel();
        view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setAlwaysExpandWork(true); // the turn's work open, its subagent card in it (P2)
            if (stops) {
                t.setOnStopSubagent(id -> stopped.add(id));
            }
            stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            t.attach();
            return t;
        });
    }

    private static AcpJson.ToolCall call(String id, String title, String status) {
        return new AcpJson.ToolCall(id, title, "read", status, List.of(), "", null);
    }

    private static AcpJson.SubagentPatch running(String title) {
        return new AcpJson.SubagentPatch(CHILD, title, "Explore", true, "running", null, null, true, null);
    }

    /** Starts the parent's Agent call and its subagent, linked as the Claude Code CLI does: call, run, link. */
    private void startRun() {
        model.add(new TranscriptEvent.UserPrompt("Look around", null, false));
        model.add(new TranscriptEvent.ToolCall(call("task-1", "Agent: Explore the code", "in_progress")));
        model.subagent(running("Explore the code"));
        model.linkSubagent(CHILD, "task-1");
    }

    private AdeTranscriptEntry.Run runEntry() {
        return view.entries().stream()
                .filter(e -> e instanceof AdeTranscriptEntry.Run)
                .map(e -> (AdeTranscriptEntry.Run) e)
                .findFirst()
                .orElseThrow();
    }

    /** The card's node, laid out. */
    private AgentSubagentCard card() throws Exception {
        OnFx.pulses(1);
        return FxTestSupport.callOnFx(() -> {
            view.flow().layout();
            return assertInstanceOf(AgentSubagentCard.class, runEntry().node);
        });
    }

    /** The model's entries the transcript holds: no work line or footer of its own (P2). */
    private static long shown(AdeTranscript t) {
        return t.entries().size();
    }

    private long rows() throws Exception {
        return FxTestSupport.callOnFx(() -> view.entries().stream()
                .filter(e -> e instanceof AdeTranscriptEntry.RunRow)
                .count());
    }

    private void step(String id, String title, String status) {
        model.subagentStep(CHILD, new TranscriptEvent.ToolCall(call(id, title, status)));
    }

    private void press(Node target, KeyCode code) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    @Test
    void aRunTakesItsCallsPlaceFoldedWithItsLatestStepOnItsLine() throws Exception {
        show(true);
        FxTestSupport.runOnFx(() -> {
            startRun();
            step("r1", "Read Foo.java", "in_progress");
        });
        FxTestSupport.runOnFx(() -> {
            List<AdeTranscriptEntry> entries = view.entries();
            assertTrue(
                    entries.stream().noneMatch(e -> e instanceof AdeTranscriptEntry.Tool),
                    "the Agent call's row is the card");
            assertEquals(2L, shown(view), "the prompt and one card: " + entries);
            assertEquals("task-1", runEntry().run.toolCallId());
        });
        AgentSubagentCard card = card();
        FxTestSupport.runOnFx(() -> {
            assertEquals("Read Foo.java", card.line().getText(), "the latest step, folded");
            assertFalse(card.open());
        });

        // Its next step changes the line, and the card stays one entry.
        FxTestSupport.runOnFx(() -> {
            step("r1", null, "completed");
            step("r2", "Read Bar.java", "in_progress");
        });
        FxTestSupport.runOnFx(() -> {
            assertEquals("Read Bar.java", card.line().getText());
            assertEquals(2L, shown(view));
            assertTrue(card.getChildren().contains(card.line()));
        });

        // The call's updates are the card's: its result, once the run ended, is the report.
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                    "task-1", null, null, "completed", List.of(), "Found the catalog code.\nMore.", null)));
            model.subagent(new AcpJson.SubagentPatch(CHILD, null, null, true, "idle", "end_turn", null, null, null));
        });
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    tr("agent.subagent.report", "Found the catalog code. …"),
                    card.line().getText());
            assertTrue(card.getStyleClass().contains("completed"));
            assertFalse(card.stopButton().isVisible(), "an ended run has no Stop");
            assertEquals(2L, shown(view), "still no row for the call");
        });
    }

    /**
     * A run streaming its steps redrew its card once per step (perf A/B against feat/ade: 1,000 step events took 13-20
     * ms with the card on screen, 1.1 ms with no card). The card is redrawn once per pulse, showing the latest step,
     * and keeps its style class instead of taking it off and putting it back.
     */
    @Test
    void manyStepsInOnePulseRedrawTheFoldedCardOnce() throws Exception {
        show(true);
        FxTestSupport.runOnFx(() -> {
            startRun();
            step("r0", "Read First.java", "in_progress");
        });
        AgentSubagentCard card = card();
        int[] lines = {0};
        int[] styles = {0};
        FxTestSupport.runOnFx(() -> {
            card.line().textProperty().addListener((o, was, now) -> lines[0]++);
            card.getStyleClass().addListener((javafx.collections.ListChangeListener<String>) c -> styles[0]++);
            for (int i = 1; i <= 200; i++) {
                step("r" + i, "Read File" + i + ".java", "in_progress");
                step("r" + i, null, "completed");
            }
            assertEquals("Read First.java", card.line().getText(), "not redrawn per step");
            assertEquals(201, card.run().calls(), "though the card knows the run as it is now");
        });
        FxTestSupport.runOnFx(() -> {
            assertEquals("Read File200.java", card.line().getText(), "the latest step, on the next pulse");
            assertEquals(1, lines[0], "its line changed once");
            assertEquals(0, styles[0], "still running: its style class untouched");
        });
    }

    @Test
    void itOpensAndFoldsByMouseAndByKeysItsStepsFollowingIt() throws Exception {
        show(true);
        FxTestSupport.runOnFx(() -> {
            startRun();
            step("r1", "Read Foo.java", "completed");
            step("r2", "Run mvn test", "in_progress");
            model.subagentStep(CHILD, new TranscriptEvent.AgentText("Looking at the catalog."));
        });
        AgentSubagentCard card = card();
        assertEquals(0, rows());

        // Mouse: the head opens it; its two calls and one messages row follow it, in order.
        FxTestSupport.runOnFx(() -> card.head().fire());
        assertEquals(3, rows());
        FxTestSupport.runOnFx(() -> {
            List<AdeTranscriptEntry> e = view.entries();
            int at = e.indexOf(runEntry());
            assertInstanceOf(AdeTranscriptEntry.RunCall.class, e.get(at + 1));
            assertInstanceOf(AdeTranscriptEntry.RunCall.class, e.get(at + 2));
            assertInstanceOf(AdeTranscriptEntry.RunMessages.class, e.get(at + 3));
            assertTrue(card.open());
            assertTrue(
                    card.head().getAccessibleText().endsWith(", open"),
                    card.head().getAccessibleText());
        });

        // A new step while open goes after its calls, before its messages; the line follows it.
        FxTestSupport.runOnFx(() -> step("r3", "Read Baz.java", "in_progress"));
        FxTestSupport.runOnFx(() -> {
            List<AdeTranscriptEntry> e = view.entries();
            int at = e.indexOf(runEntry());
            assertEquals("r3", ((AdeTranscriptEntry.RunCall) e.get(at + 3)).id());
            assertInstanceOf(AdeTranscriptEntry.RunMessages.class, e.get(at + 4));
            assertEquals("Read Baz.java", card.line().getText(), "while it runs, open too");
        });
        FxTestSupport.runOnFx(() -> card.head().fire());
        assertEquals(0, rows(), "folded: its rows leave the flow");

        // Keys on the head: Right opens, Left folds; Left on a folded card does nothing.
        FxTestSupport.runOnFx(() -> press(card.head(), KeyCode.RIGHT));
        assertEquals(4, rows());
        FxTestSupport.runOnFx(() -> press(card.head(), KeyCode.LEFT));
        assertEquals(0, rows());
        FxTestSupport.runOnFx(() -> press(card.head(), KeyCode.LEFT));
        assertEquals(0, rows());

        // Keys on the transcript, with the keyboard's place on the card (Alt+↑): Enter, then Left.
        Node scroll = FxTestSupport.callOnFx(() -> view.lookup(".ade-transcript-scroll"));
        FxTestSupport.runOnFx(() -> {
            while (view.cursor() != runEntry() && view.moveCursor(false)) {
                // up to the card
            }
            assertEquals(runEntry(), view.cursor());
            press(scroll, KeyCode.ENTER);
        });
        assertEquals(4, rows());
        FxTestSupport.runOnFx(() -> press(scroll, KeyCode.LEFT));
        assertEquals(0, rows());
        FxTestSupport.runOnFx(() -> press(scroll, KeyCode.RIGHT));
        assertEquals(4, rows());

        // The messages row opens to the subagent's words.
        OnFx.pulses(1);
        FxTestSupport.runOnFx(() -> {
            view.flow().layout();
            AdeTranscriptEntry.RunMessages m = view.entries().stream()
                    .filter(e -> e instanceof AdeTranscriptEntry.RunMessages)
                    .map(e -> (AdeTranscriptEntry.RunMessages) e)
                    .findFirst()
                    .orElseThrow();
            assertEquals("Looking at the catalog.", m.copyText());
            javafx.scene.layout.VBox row = (javafx.scene.layout.VBox) m.node;
            assertNotNull(row);
            ((com.editora.editor.PressableBox) row.getChildren().get(0)).fire();
            assertTrue(row.getChildren().get(1).isVisible(), "its words show");
        });
    }

    @Test
    void anOpenCardKeepsItsRowsUpToDateAndMovesOpenToItsCall() throws Exception {
        show(true);
        // Announced before its call names it: a card of its own, which the user opens.
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Look around", null, false));
            model.subagent(running("Explore the code"));
            step("r1", "Read Foo.java", "in_progress");
            model.add(new TranscriptEvent.ToolCall(call("task-1", "Agent: Explore the code", "in_progress")));
        });
        FxTestSupport.runOnFx(() -> view.toggleRun(runEntry()));
        card(); // its rows built
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    1,
                    view.entries().stream()
                            .filter(e -> e instanceof AdeTranscriptEntry.RunRow)
                            .count());
            // Its first words add the messages row; a thought joins it.
            model.subagentStep(CHILD, new TranscriptEvent.AgentText("Reading."));
            model.subagentStep(CHILD, new TranscriptEvent.Thought("Hm."));
            // A step it already shows is updated in place.
            step("r1", null, "completed");
        });
        OnFx.pulses(1);
        FxTestSupport.runOnFx(() -> {
            view.flow().layout();
            List<AdeTranscriptEntry> e = view.entries();
            int at = e.indexOf(runEntry());
            AdeTranscriptEntry.RunCall r1 = assertInstanceOf(AdeTranscriptEntry.RunCall.class, e.get(at + 1));
            assertEquals("completed", r1.state.status());
            assertEquals("Read Foo.java", r1.copyText());
            AdeTranscriptEntry.RunMessages m = assertInstanceOf(AdeTranscriptEntry.RunMessages.class, e.get(at + 2));
            assertEquals("Reading.\n\nHm.", m.copyText());
            assertEquals(0, m.chars() + r1.chars(), "a run's steps are counted by the model, not twice");
        });
        // Linked now: it moves, open, to its call's place, and the call's row goes.
        FxTestSupport.runOnFx(() -> model.linkSubagent(CHILD, "task-1"));
        FxTestSupport.runOnFx(() -> {
            List<AdeTranscriptEntry> e = view.entries();
            assertTrue(e.stream().noneMatch(x -> x instanceof AdeTranscriptEntry.Tool), "the call's row is the card");
            int at = e.indexOf(runEntry());
            assertTrue(runEntry().open);
            assertInstanceOf(AdeTranscriptEntry.RunCall.class, e.get(at + 1));
            assertInstanceOf(AdeTranscriptEntry.RunMessages.class, e.get(at + 2));
            assertEquals(
                    1,
                    e.stream().filter(x -> x instanceof AdeTranscriptEntry.Run).count());
        });
    }

    @Test
    void aKeyWithAModifierOrAnotherKeyIsNotTheCards() throws Exception {
        show(true);
        FxTestSupport.runOnFx(() -> {
            startRun();
            step("r1", "Read Foo.java", "completed");
        });
        card();
        Node scroll = FxTestSupport.callOnFx(() -> view.lookup(".ade-transcript-scroll"));
        FxTestSupport.runOnFx(() -> {
            while (view.cursor() != runEntry() && view.moveCursor(false)) {
                // up to the card
            }
            // Control and Command are both modifiers on every OS: on macOS ⌃↩ opened the card, as Control is not the
            // shortcut there, and Meta+Enter did on Windows and Linux (CI's macOS lane, 2026-12-13).
            KeyEvent ctrlEnter = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, true, false, false);
            Event.fireEvent(scroll, ctrlEnter);
            assertFalse(runEntry().open, "Ctrl+Enter does not open it");
            KeyEvent metaEnter = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, true);
            Event.fireEvent(scroll, metaEnter);
            assertFalse(runEntry().open, "Meta+Enter does not open it");
            press(scroll, KeyCode.TAB);
            assertFalse(runEntry().open, "neither opens it");
            press(scroll, KeyCode.LEFT); // folded already: Left is the card's, and does nothing
            assertFalse(runEntry().open);
        });
    }

    @Test
    void aRunPastTheBoundsGoesWithItsRows() throws Exception {
        show(true);
        FxTestSupport.runOnFx(() -> {
            startRun();
            step("r1", "Read Foo.java", "completed");
            model.subagent(new AcpJson.SubagentPatch(CHILD, null, null, true, "idle", "end_turn", null, null, null));
        });
        FxTestSupport.runOnFx(() -> view.toggleRun(runEntry()));
        FxTestSupport.runOnFx(() -> AdeTranscriptCostFxTest.fill(model, 0, TranscriptModel.MAX_ENTRIES / 4 + 10));
        FxTestSupport.runOnFx(() -> {
            assertTrue(view.entries().stream()
                    .noneMatch(e -> e instanceof AdeTranscriptEntry.Run || e instanceof AdeTranscriptEntry.RunRow));
            assertEquals(TranscriptModel.MAX_ENTRIES + 1, view.entries().size(), "and the earlier-turns line (C11)");
            assertTrue(view.chars() <= TranscriptModel.MAX_CHARS);
        });
    }

    @Test
    void stopAsksTheAgentOnceAndAPastChatOffersNoStop() throws Exception {
        show(true);
        FxTestSupport.runOnFx(this::startRun);
        AgentSubagentCard card = card();
        FxTestSupport.runOnFx(() -> {
            assertTrue(card.stopButton().isVisible());
            card.stopButton().fire();
            assertEquals(List.of(CHILD), stopped);
            assertTrue(card.stopButton().isDisabled(), "asked: not again until the agent answers");
            assertFalse(card.open(), "Stop does not open the card");
        });
        close();

        show(false); // a past chat: nothing to stop with
        FxTestSupport.runOnFx(this::startRun);
        AgentSubagentCard past = card();
        FxTestSupport.runOnFx(() -> assertFalse(past.getChildren().get(0) instanceof javafx.scene.layout.HBox h
                && h.getChildren().contains(past.stopButton())));
    }

    @Test
    void aRunLinkedFirstOrNeverHasItsCardWhereItBelongs() throws Exception {
        show(true);
        // Linked before it is announced, as FakeAcpAgent's second subagent is: it takes the call's place too.
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.ToolCall(call("task-2", "Agent: Check the tests", "in_progress")));
            model.linkSubagent(CHILD, "task-2");
            model.subagent(running("Check the tests"));
            model.add(new TranscriptEvent.AgentText("Meanwhile."));
        });
        FxTestSupport.runOnFx(() -> {
            assertInstanceOf(AdeTranscriptEntry.Run.class, view.entries().get(0));
            assertTrue(view.entries().stream().noneMatch(e -> e instanceof AdeTranscriptEntry.Tool));
        });
        // One that no call names is a card of its own, where it was announced.
        FxTestSupport.runOnFx(() -> model.subagent(
                new AcpJson.SubagentPatch("chat/lone", "Lone", "", true, "running", null, null, null, null)));
        FxTestSupport.runOnFx(() -> {
            AdeTranscriptEntry last = view.entries().getLast();
            assertInstanceOf(AdeTranscriptEntry.Run.class, last);
            assertEquals("chat/lone", ((AdeTranscriptEntry.Run) last).id);
        });
    }

    @Test
    void aViewAttachedLaterShowsTheRunFoldedAndOpensItFromTheModel() throws Exception {
        show(true);
        FxTestSupport.runOnFx(() -> {
            startRun();
            for (int i = 0; i < 30; i++) {
                step("r" + i, "Read File" + i + ".java", "completed");
            }
        });
        AdeTranscript late = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.attach();
            return t;
        });
        FxTestSupport.runOnFx(() -> {
            AdeTranscriptEntry.Run run = (AdeTranscriptEntry.Run) late.entries().stream()
                    .filter(e -> e instanceof AdeTranscriptEntry.Run)
                    .findFirst()
                    .orElseThrow();
            assertEquals(2L, shown(late), "folded: one entry for 30 steps");
            assertEquals(30, run.run.calls());
            late.toggleRun(run);
            assertEquals(32L, shown(late), "open: its 30 calls from the model");
        });
    }

    /** V8 (ADE UI/UX review 2026-12-11): the type shows once, not again after a title that begins with it. */
    @Test
    void theHeadDropsTheTypeWhenTheTitleBeginsWithIt() {
        assertFalse(AgentSubagentCard.showsRole("Explore the code", "Explore"));
        assertFalse(AgentSubagentCard.showsRole("explore: the code", "Explore"), "case and a colon");
        assertFalse(AgentSubagentCard.showsRole("Explore", "Explore"));
        assertTrue(AgentSubagentCard.showsRole("Explorer of code", "Explore"), "another word");
        assertTrue(AgentSubagentCard.showsRole("Fix the tests", "general-purpose"));
        assertFalse(AgentSubagentCard.showsRole("Fix the tests", " "), "no type: none shown");
    }

    @Test
    void everyControlOfTheCardHasAName() throws Exception {
        show(true);
        FxTestSupport.runOnFx(() -> {
            startRun();
            step("r1", "Read Foo.java", "completed");
            model.subagentStep(CHILD, new TranscriptEvent.AgentText("Words."));
        });
        AgentSubagentCard card = card();
        FxTestSupport.runOnFx(() -> card.head().fire());
        OnFx.pulses(1);
        FxTestSupport.runOnFx(() -> {
            String name = card.head().getAccessibleText();
            assertTrue(name.contains("Explore the code"), name);
            assertTrue(name.contains(tr("agent.subagent.state.running")), name);
            assertTrue(name.contains(tr("agent.subagent.steps", 1)), name);
            AccessibleNames names = new AccessibleNames();
            names.scene(stage.getScene(), "subagent card");
            assertTrue(names.unnamed().isEmpty(), "unnamed: " + names.unnamed());
        });
    }

    @Test
    void inTheIdePanelTheCardTakesItsCallsPlaceOnItsOwnOrAfterItsQuietLine() throws Exception {
        AgentPanel panel = FxTestSupport.callOnFx(
                () -> new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {}));
        TranscriptModel m = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            m.attach(new AgentPanelView(panel, m));
            // A call of its own (not quiet): the card is in its place.
            m.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall("task-1", "Agent: Plan", "think", "in_progress", List.of(), "", null)));
            m.subagent(running("Plan"));
            m.linkSubagent(CHILD, "task-1");
            // A quiet one after another quiet step: it leaves their line, and the card follows the line.
            m.add(new TranscriptEvent.ToolCall(call("r0", "Read A.java", "completed")));
            m.add(new TranscriptEvent.ToolCall(call("task-2", "Agent: Look", "in_progress")));
            m.linkSubagent("chat/a2", "task-2");
            m.subagent(new AcpJson.SubagentPatch("chat/a2", "Look", "", true, "running", null, null, false, null));
        });
        FxTestSupport.runOnFx(() -> {
            List<Node> entries = transcriptOf(panel);
            assertEquals(3, entries.size(), entries.toString());
            assertEquals(panel.subagentCards().get(CHILD), entries.get(0));
            AgentStepGroup line = assertInstanceOf(AgentStepGroup.class, entries.get(1));
            assertEquals(1, line.cards().size(), "the Agent call left the quiet line");
            assertEquals(panel.subagentCards().get("chat/a2"), entries.get(2));
            assertFalse(panel.subagentCards().get("chat/a2").stopButton().isVisible(), "not cancellable: no Stop");
        });
    }

    private static List<Node> transcriptOf(AgentPanel panel) {
        javafx.scene.layout.VBox box = FxTestSupport.field(panel, "transcriptBox");
        return box.getChildren();
    }

    @Test
    void theIdePanelShowsTheFoldedCardWithShowStepsInTheAde() throws Exception {
        int[] shown = {0};
        AgentPanel panel = FxTestSupport.callOnFx(() -> {
            AgentPanel p = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
            p.setOnShowInAde(() -> shown[0]++);
            p.setOnStopSubagent(id -> stopped.add(id));
            return p;
        });
        TranscriptModel m = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            m.attach(new AgentPanelView(panel, m));
            m.add(new TranscriptEvent.ToolCall(call("task-1", "Agent: Explore the code", "in_progress")));
            m.subagent(running("Explore the code"));
            m.linkSubagent(CHILD, "task-1");
            m.subagentStep(CHILD, new TranscriptEvent.ToolCall(call("r1", "Read Foo.java", "in_progress")));
        });
        FxTestSupport.runOnFx(() -> {
            AgentSubagentCard card = panel.subagentCards().get(CHILD);
            assertNotNull(card);
            assertEquals("Read Foo.java", card.line().getText());
            card.head().fire();
            assertFalse(card.open(), "the panel's card does not open: its steps are the ADE's");
            assertFalse(card.head().getAccessibleText().endsWith(", open"));
            com.editora.editor.PressableLabel showInAde =
                    (com.editora.editor.PressableLabel) card.getChildren().getLast();
            assertEquals(tr("agent.subagent.showInAde"), showInAde.getText());
            showInAde.fire();
            assertEquals(1, shown[0]);
            card.stopButton().fire();
            assertEquals(List.of(CHILD), stopped);
            SubagentRun run = card.run();
            assertNotNull(run);
            assertEquals(1, run.calls());
            assertEquals(
                    List.of(card),
                    transcriptOf(panel),
                    "the Agent call's card (its quiet line's only step) is the subagent's");
        });
        // The call's result is the card's report once the run ended.
        FxTestSupport.runOnFx(() -> {
            m.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall("task-1", null, null, "completed", List.of(), "All read.", null)));
            m.subagent(new AcpJson.SubagentPatch(CHILD, null, null, true, "idle", "end_turn", null, null, null));
        });
        FxTestSupport.runOnFx(() -> {
            AgentSubagentCard card = panel.subagentCards().get(CHILD);
            assertEquals(tr("agent.subagent.report", "All read."), card.line().getText());
            assertFalse(card.stopButton().isVisible());
            panel.clearTranscript();
            assertTrue(panel.subagentCards().isEmpty());
        });
    }
}
