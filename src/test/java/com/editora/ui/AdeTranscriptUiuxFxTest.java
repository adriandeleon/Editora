package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.editor.ControlNames;
import com.editora.session.SessionRecord;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE transcript after the 2026-12-11 UI/UX review, batch F4: long prompts fold (C1), "↓ Latest" (C2), a
 * subagent's report (C3), file links to the Diff pane (C4), capped file links (C5), ↶ only where it works (C7), the
 * working row (C9), the ADE's empty state (C10), the earlier-turns line (C11), a subagent's Markdown and Stop name
 * (C13), and answered side-session notes (C29).
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class) // the Markdown parses land in place
class AdeTranscriptUiuxFxTest {

    private static final String CHILD = "chat/a1";

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void closeStages() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    private AdeTranscript shown(TranscriptModel model, java.util.function.Consumer<AdeTranscript> setUp)
            throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setAlwaysExpandWork(true); // these are about the cards in a turn's open work (P2)
            setUp.accept(t);
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 500));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    private AdeTranscript shown(TranscriptModel model) throws Exception {
        return shown(model, t -> {});
    }

    /** The entry of {@code type}, the first or the last, laid out. */
    private static <E extends AdeTranscriptEntry> E entry(AdeTranscript view, Class<E> type, boolean last)
            throws Exception {
        OnFx.pulses(1);
        return FxTestSupport.callOnFx(() -> {
            view.flow().layout();
            List<AdeTranscriptEntry> shown = view.shownEntries();
            List<E> found =
                    shown.stream().filter(type::isInstance).map(type::cast).toList();
            assertFalse(found.isEmpty(), "no " + type.getSimpleName());
            E e = last ? found.getLast() : found.getFirst();
            view.flow().show(shown.indexOf(e));
            view.flow().layout();
            return e;
        });
    }

    private static List<Labeled> texts(Node root) {
        List<Labeled> out = new ArrayList<>();
        collect(root, out);
        return out;
    }

    private static void collect(Node n, List<Labeled> out) {
        if (n instanceof Labeled l) {
            out.add(l);
        }
        if (n instanceof Parent p) {
            for (Node c : p.getChildrenUnmodifiable()) {
                collect(c, out);
            }
        }
    }

    // --- C1 --------------------------------------------------------------------------------------------------

    @Test
    void aLongPromptIsFoldedAndShowsWholeAndFoldsAgainRememberingWhichAcrossARebuild() throws Exception {
        TranscriptModel model = new TranscriptModel();
        StringBuilder long40 = new StringBuilder();
        for (int i = 1; i <= 40; i++) {
            long40.append("line ").append(i).append('\n');
        }
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.UserPrompt(long40.toString(), null, false)));
        AdeTranscript view = shown(model);
        AdeTranscriptEntry.Prompt prompt = entry(view, AdeTranscriptEntry.Prompt.class, false);
        FxTestSupport.runOnFx(() -> {
            AdeFoldedText body = assertInstanceOf(AdeFoldedText.class, prompt.node.lookup(".ade-folded-text"));
            assertTrue(body.folds(), "40 lines fold");
            assertFalse(body.wholeShown());
            assertFalse(body.shownText().contains("line 40"), "folded: the end is not shown");
            assertEquals(tr("ade.fold.prompt.show", 41), body.toggle().getText());
            body.toggle().fire();
            assertTrue(body.wholeShown());
            assertTrue(body.shownText().contains("line 40"));
            assertEquals(tr("ade.fold.prompt.fold"), body.toggle().getText());
            assertTrue(prompt.whole, "the entry remembers it, for its next build");
            body.toggle().fire();
            assertFalse(body.wholeShown(), "and it folds again");
            assertFalse(prompt.whole);
        });
    }

    @Test
    void aShortPromptHasNoFoldLink() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.UserPrompt("Fix the build", null, false)));
        AdeTranscript view = shown(model);
        AdeTranscriptEntry.Prompt prompt = entry(view, AdeTranscriptEntry.Prompt.class, false);
        FxTestSupport.runOnFx(() -> {
            assertNull(prompt.node.lookup(".ade-folded-text"), "a short prompt is one label, as before");
            assertNotNull(prompt.node.lookup(".agent-user-text"));
        });
    }

    // --- C2 --------------------------------------------------------------------------------------------------

    @Test
    void readingFurtherUpShowsLatestAndAWaitingCardTurnsItAmberWithoutMovingTheView() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> AdeTranscriptCostFxTest.fill(model, 0, 30));
        AdeTranscript view = shown(model);
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> assertNull(view.latestPill(), "at the end: no pill, not even a hidden one"));
        // The user goes to the top (Ctrl+Home, ⌘Home on macOS): the transcript no longer follows its end.
        boolean mac = com.editora.command.KeymapManager.isMac();
        FxTestSupport.runOnFx(() -> Event.fireEvent(
                view.flow(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.HOME, false, !mac, false, mac)));
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            assertFalse(view.following());
            model.add(new TranscriptEvent.Line("more"));
            javafx.scene.control.Button pill = java.util.Objects.requireNonNull(view.latestPill());
            assertTrue(pill.isVisible(), "something arrived below");
            assertEquals(tr("ade.transcript.latest"), pill.getText());
            assertNotNull(ControlNames.tipText(pill), "its tooltip names the chord");
            model.askPermission(
                    new AcpJson.PermissionRequest("Edit Main.java", AdeTranscriptFxTest.OPTIONS, null), a -> {});
            assertFalse(view.following(), "a request no longer yanks the view while the user reads further up");
            assertEquals(tr("ade.transcript.latestWaiting"), pill.getText());
            assertTrue(pill.getPseudoClassStates().stream()
                    .anyMatch(p -> p.getPseudoClassName().equals("needs-you")));
            pill.fire();
            assertTrue(view.following(), "the pill goes to the end, which is followed again");
            assertFalse(pill.isVisible());
        });
    }

    // --- C3, C13 ---------------------------------------------------------------------------------------------

    private static AcpJson.ToolCall call(String id, String title, String status, String output) {
        return new AcpJson.ToolCall(id, title, "read", status, List.of(), output, null);
    }

    private static void startRun(TranscriptModel model) {
        model.add(new TranscriptEvent.UserPrompt("Look around", null, false));
        model.add(new TranscriptEvent.ToolCall(call("task-1", "Agent: Explore the code", "in_progress", "")));
        model.subagent(new AcpJson.SubagentPatch(
                CHILD, "Explore the code", "Explore", true, "running", null, null, true, null));
        model.linkSubagent(CHILD, "task-1");
    }

    @Test
    void anEndedRunsOpenCardEndsWithItsReportAndCopiesIt() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            startRun(model);
            model.subagentStep(CHILD, new TranscriptEvent.ToolCall(call("r1", "Read Foo.java", "completed", "")));
        });
        AdeTranscriptEntry.Run run = entry(view, AdeTranscriptEntry.Run.class, false);
        FxTestSupport.runOnFx(() -> {
            view.toggleRun(run);
            assertTrue(view.entries().stream().noneMatch(e -> e instanceof AdeTranscriptEntry.RunReport), "running");
            assertEquals(run.run.title(), run.copyText(), "a run at work copies its title");
            model.add(new TranscriptEvent.ToolCall(call("task-1", null, "completed", "Found **three** modules.")));
            model.subagent(new AcpJson.SubagentPatch(CHILD, null, null, true, "idle", "end_turn", null, null, null));
        });
        FxTestSupport.runOnFx(() -> {
            List<AdeTranscriptEntry> e = view.entries();
            int at = e.indexOf(run);
            AdeTranscriptEntry last = e.get(at + run.rows.size());
            AdeTranscriptEntry.RunReport report = assertInstanceOf(AdeTranscriptEntry.RunReport.class, last);
            assertEquals("Found **three** modules.", report.text);
            assertEquals("Found **three** modules.", run.copyText(), "Copy copies the report once it ended");
            view.toggleRun(run);
            assertTrue(
                    view.entries().stream().noneMatch(x -> x instanceof AdeTranscriptEntry.RunRow),
                    "folded: its rows go");
            view.toggleRun(run);
            List<AdeTranscriptEntry> again = view.entries();
            assertInstanceOf(
                    AdeTranscriptEntry.RunReport.class,
                    again.get(again.indexOf(run) + run.rows.size()),
                    "opened again: it still ends with the report");
        });
    }

    @Test
    void aRunsMessagesAreMarkdownAndItsStopNamesIt() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model, t -> t.setOnStopSubagent(id -> true));
        FxTestSupport.runOnFx(() -> {
            startRun(model);
            model.subagentStep(CHILD, new TranscriptEvent.AgentText("It has **two** parts."));
        });
        AdeTranscriptEntry.Run run = entry(view, AdeTranscriptEntry.Run.class, false);
        FxTestSupport.runOnFx(() -> view.toggleRun(run));
        AdeTranscriptEntry.RunMessages messages = entry(view, AdeTranscriptEntry.RunMessages.class, false);
        FxTestSupport.runOnFx(() -> ((com.editora.editor.PressableBox)
                        ((VBox) messages.node).getChildren().getFirst())
                .fire()); // Messages (1): open
        OnFx.pulses(1);
        FxTestSupport.runOnFx(() -> {
            AdeFoldedText text = assertInstanceOf(AdeFoldedText.class, messages.node.lookup(".ade-folded-text"));
            assertTrue(text.renders() > 0, "rendered as Markdown");
            assertTrue(
                    texts(messages.node).stream().noneMatch(l -> l.getText().contains("**")), "no raw Markdown shows");
            AgentSubagentCard card = assertInstanceOf(AgentSubagentCard.class, run.node);
            assertEquals(
                    tr("agent.subagent.stopNamed", "Explore the code"),
                    card.stopButton().getAccessibleText());
        });
    }

    // --- C4 --------------------------------------------------------------------------------------------------

    @Test
    void aFileLinkShowsItsChangeFirstAndShiftClickOpensItInTheIde() throws Exception {
        TranscriptModel model = new TranscriptModel();
        List<String> ide = new ArrayList<>();
        List<String> diff = new ArrayList<>();
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, loc -> ide.add(loc.path()));
            t.setOnShowChange(loc -> loc.path().endsWith("A.java") && diff.add(loc.path()));
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 500));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
        FxTestSupport.runOnFx(() -> {
            view.onOpenLocation().accept(new AcpJson.Location("/p/A.java", 3));
            assertEquals(List.of("/p/A.java"), diff, "a changed file: the Diff pane on it");
            assertTrue(ide.isEmpty());
            view.onOpenLocation().accept(new AcpJson.Location("/p/B.java", 1));
            assertEquals(List.of("/p/B.java"), ide, "one with no change opens in the IDE");
            Event.fireEvent(
                    view,
                    new MouseEvent(
                            MouseEvent.MOUSE_CLICKED,
                            0,
                            0,
                            0,
                            0,
                            MouseButton.PRIMARY,
                            1,
                            true,
                            false,
                            false,
                            false,
                            true,
                            false,
                            false,
                            false,
                            false,
                            true,
                            null));
            view.onOpenLocation().accept(new AcpJson.Location("/p/A.java", 3));
            assertEquals(List.of("/p/B.java", "/p/A.java"), ide, "Shift+click: the IDE");
            view.onOpenLocation().accept(new AcpJson.Location("/p/A.java", 3));
            assertEquals(2, diff.size(), "the next plain click: the Diff pane again");
        });
    }

    // --- C5 --------------------------------------------------------------------------------------------------

    @Test
    void aTurnFooterShowsTheFirstFileChipsThenMore() throws Exception {
        TranscriptModel model = new TranscriptModel();
        List<TranscriptEvent.FileChange> files = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            files.add(new TranscriptEvent.FileChange(Path.of("/p/F" + i + ".java"), false, 1, 0));
        }
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Rename", null, false));
            long id = model.turnSummary(20, AdeTranscriptFxTest.actions(() -> {}));
            model.turnFiles(id, files);
            model.add(new TranscriptEvent.UserPrompt("Next", null, false)); // the turn before ends here
        });
        AdeTranscriptEntry.Footer footer = entry(view, AdeTranscriptEntry.Footer.class, false);
        FxTestSupport.runOnFx(() -> {
            assertEquals(AgentTurnSummary.LINKS, AdeTurnsFxTest.chips(footer).size(), "8 files");
            Button more = AdeTurnsFxTest.more(footer);
            assertEquals(tr("agent.summary.moreFiles", 12), more.getText());
            more.fire();
            assertEquals(20, AdeTurnsFxTest.chips(footer).size(), "every file");
        });
    }

    // --- C7 --------------------------------------------------------------------------------------------------

    @Test
    void rewindShowsOnlyForTurnsTheBookKnowsAndIsGreyedWithAReasonWhileATurnRuns() throws Exception {
        TranscriptModel model = new TranscriptModel();
        List<Integer> rewound = new ArrayList<>();
        AdeTranscript view = shown(model, t -> {
            t.setOnRewind(rewound::add);
            t.setRewindable(turn -> turn == 2);
        });
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Replayed from the log", null, false));
            model.add(new TranscriptEvent.UserPrompt("Run here", null, false));
        });
        AdeTranscriptEntry.Prompt first = entry(view, AdeTranscriptEntry.Prompt.class, false);
        AdeTranscriptEntry.Prompt second = entry(view, AdeTranscriptEntry.Prompt.class, true);
        FxTestSupport.runOnFx(() -> {
            Button unknown = AdeTranscriptEntry.Prompt.rewindButton(first.node);
            assertTrue(unknown == null || !unknown.isVisible(), "a turn the book does not know offers no ↶");
            Button known = assertInstanceOf(Button.class, AdeTranscriptEntry.Prompt.rewindButton(second.node));
            assertTrue(known.isVisible());
            assertEquals(tr("ade.rewind.button"), ControlNames.tipText(known));
            model.add(new TranscriptEvent.Busy(true));
            assertTrue(known.getPseudoClassStates().stream()
                    .anyMatch(p -> p.getPseudoClassName().equals("unavailable")));
            assertEquals(tr("ade.rewind.busy"), ControlNames.tipText(known), "greyed, and says why");
            model.add(new TranscriptEvent.Busy(false));
            assertEquals(tr("ade.rewind.button"), ControlNames.tipText(known));
        });
    }

    // --- C9 --------------------------------------------------------------------------------------------------

    @Test
    void theWorkingRowSaysHowLongTheTurnRanAndWaitingOnYouWhileACardWaits() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AtomicLong now = new AtomicLong(1_000_000);
        AdeTranscript view = shown(model, t -> t.setWallClock(now::get));
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Fix", null, false));
            model.add(new TranscriptEvent.Busy(true));
            assertEquals(tr("ade.ticker.working") + " · 0:00", view.busyText());
        });
        now.addAndGet(72_000);
        String later = tr("ade.ticker.working") + " · 1:12";
        FxTestSupport.awaitFxCondition(() -> view.busyText().equals(later), "the row ticks once a second");
        FxTestSupport.runOnFx(() -> {
            model.askPermission(
                    new AcpJson.PermissionRequest("Edit Main.java", AdeTranscriptFxTest.OPTIONS, null), a -> {});
            assertEquals(tr("ade.busy.waiting"), view.busyText(), "a card waits on the user");
        });
    }

    @Test
    void elapsedIsWholeSecondsThenMinutes() {
        assertEquals("0 s", AdeTranscript.elapsed(-5));
        assertEquals("12 s", AdeTranscript.elapsed(12_900));
        assertEquals("1 min 0 s", AdeTranscript.elapsed(60_000));
        assertEquals("Working", AdeTranscript.tickerText("Working", -1, 0), "no start known, no step yet");
        assertEquals("Reading A.java · 1:05 · 3 steps", AdeTranscript.tickerText("Reading A.java", 65_000, 3));
    }

    // --- C10 -------------------------------------------------------------------------------------------------

    @Test
    void anEmptyTranscriptSpeaksOfTheDiffPaneAndTheComposersKeys() throws Exception {
        AdeTranscript view = shown(new TranscriptModel());
        FxTestSupport.runOnFx(() -> {
            List<String> words = texts(view).stream().map(Labeled::getText).toList();
            assertTrue(words.contains(tr("ade.transcript.empty.lead")), words.toString());
            assertTrue(words.contains(tr("ade.transcript.empty.hint")), words.toString());
            assertFalse(words.contains(tr("agent.empty.lead")), "not the IDE panel's words");
        });
    }

    // --- C11 -------------------------------------------------------------------------------------------------

    @Test
    void aTranscriptPastItsBoundSaysEarlierTurnsAreNotShownLiveAndAttachedLate() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript live = shown(model);
        FxTestSupport.runOnFx(() -> {
            assertFalse(live.earlierShown());
            AdeTranscriptCostFxTest.fill(model, 0, TranscriptModel.MAX_ENTRIES / 4 + 5);
            assertTrue(live.earlierShown(), "the oldest went: the first line says so");
            assertInstanceOf(AdeTranscriptEntry.Earlier.class, live.entries().getFirst());
            assertEquals(tr("ade.transcript.earlier"), live.entries().getFirst().copyText());
            assertTrue(model.droppedEarlier());
        });
        AdeTranscript late = shown(model);
        FxTestSupport.runOnFx(() -> {
            assertTrue(late.earlierShown(), "a view attached after the model dropped some says so too");
            model.clear();
            assertFalse(model.droppedEarlier());
            assertFalse(live.earlierShown(), "cleared: it starts from the start");
        });
    }

    // --- C29 -------------------------------------------------------------------------------------------------

    private static TranscriptEvent.SideNote note(SessionRecord.Status status, long at) {
        return new TranscriptEvent.SideNote(CHILD, "Fix tests", status, "Done.", null, -1, -1, at);
    }

    @Test
    void aNeedsYouNoteIsAnsweredByTheSideSessionsNextNoteAndShowsAClockTime() throws Exception {
        TranscriptModel model = new TranscriptModel();
        long at = System.currentTimeMillis() - 3 * 60_000;
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> model.add(note(SessionRecord.Status.NEEDS_YOU, at)));
        AdeTranscriptEntry.SideNote waiting = entry(view, AdeTranscriptEntry.SideNote.class, false);
        FxTestSupport.runOnFx(() -> {
            VBox card = assertInstanceOf(VBox.class, waiting.node);
            assertTrue(card.getStyleClass().contains("ade-side-note-needs-you"));
            Label status = assertInstanceOf(Label.class, card.lookup(".ade-side-note-status"));
            assertFalse(status.getText().contains("ago"), "a clock time, not \"3 minutes ago\" for good");
            assertTrue(status.getText()
                    .endsWith(ChatMessageBar.timeText(
                            at,
                            System.currentTimeMillis(),
                            java.time.ZoneId.systemDefault(),
                            java.util.Locale.getDefault(java.util.Locale.Category.FORMAT))));
            model.add(note(SessionRecord.Status.DONE, at + 60_000));
            assertTrue(waiting.answered);
            assertFalse(card.getStyleClass().contains("ade-side-note-needs-you"), "no longer amber");
            assertTrue(card.getStyleClass().contains("ade-side-note-answered"));
            assertTrue(
                    status.getText().startsWith(tr("ade.sideNote.state", "✓", tr("ade.sideNote.answered"))),
                    status.getText());
            assertEquals(tr("ade.sideNote.answeredLine", "Fix tests"), waiting.copyText());
        });
    }

    /** UI/UX review 2026-12-11, C31: the status line is the catalog's patterns, not glyph, words and time glued. */
    @Test
    void theStatusLineIsTheCatalogsPatterns() {
        long at = 1_765_000_000_000L;
        String when = ChatMessageBar.timeText(
                at,
                at,
                java.time.ZoneId.systemDefault(),
                java.util.Locale.getDefault(java.util.Locale.Category.FORMAT));
        assertEquals(
                tr("ade.sideNote.statusLine", tr("ade.sideNote.state", "✓", tr("ade.sideNote.answered")), when),
                AdeSideNoteCard.statusText(note(SessionRecord.Status.NEEDS_YOU, at), true, at));
    }

    @Test
    void aNoteThatDidNotWaitIsNeverMarkedAnswered() {
        String text = AdeSideNoteCard.statusText(note(SessionRecord.Status.DONE, 0), true, 0);
        assertFalse(text.contains(tr("ade.sideNote.answered")), text);
        assertFalse(text.contains("·"), "no time known: none shown");
    }
}
