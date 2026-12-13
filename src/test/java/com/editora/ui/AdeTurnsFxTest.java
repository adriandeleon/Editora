package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Turns, not logs (P2 of docs/ade-redesign-proposals-2026-12-12.md; docs/ade-transcript.md, "Turns"): each turn of
 * the ADE transcript is its prompt as a bubble at the column's end, its work as one line that opens to its steps, its
 * answer in a reading column, and one footer with the files it changed, Review, Undo, how long it took and Copy. While
 * the turn works the ticker under the transcript says what it does now, in place.
 */
@Tag("fx")
class AdeTurnsFxTest {

    private final List<Stage> stages = new ArrayList<>();
    /** The model's clock: how long a turn worked. */
    private final AtomicLong now = new AtomicLong(1_000_000L);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void close() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    private TranscriptModel model() {
        InstantSource clock = () -> Instant.ofEpochMilli(now.get());
        return new TranscriptModel(clock);
    }

    /** A transcript of {@code model} in a window {@code width} wide, with the ADE's stylesheets, attached. */
    private AdeTranscript shown(TranscriptModel model, double width) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setWallClock(now::get);
            Stage stage = new Stage();
            Scene scene = new Scene(new StackPane(t), width, 700);
            scene.getStylesheets()
                    .addAll(
                            css("/com/editora/styles/ui-font.css"),
                            css("/com/editora/styles/app.css"),
                            css(AdeChrome.ADE_CSS));
            stage.setScene(scene);
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    private static String css(String path) {
        return Objects.requireNonNull(AdeTurnsFxTest.class.getResource(path)).toExternalForm();
    }

    private static AcpJson.ToolCall call(String id, String kind, String status, @Nullable String file, String command) {
        List<AcpJson.Location> where = file == null ? List.of() : List.of(new AcpJson.Location(file, null));
        return new AcpJson.ToolCall(
                id,
                kind + " " + (file == null ? command : file),
                kind,
                status,
                where,
                "",
                command.isEmpty() ? null : command,
                List.of(),
                null,
                List.of());
    }

    /** A turn that read two files (one twice), ran {@code mvn test} and edited one file, 41 s long, then ended. */
    private void finishedTurn(TranscriptModel model) {
        model.add(new TranscriptEvent.Busy(true));
        model.add(new TranscriptEvent.UserPrompt("Fix the build", null, false));
        model.add(new TranscriptEvent.Thought("Look first."));
        steps(
                model,
                call("r1", "read", "completed", "/p/A.java", ""),
                call("r2", "read", "completed", "/p/B.java", ""),
                call("r3", "read", "completed", "/p/A.java", ""),
                call("x1", "execute", "completed", null, "mvn test"),
                call("e1", "edit", "completed", "/p/A.java", ""));
        model.add(new TranscriptEvent.AgentText("Fixed: the test now passes."));
        now.addAndGet(41_000);
        model.add(new TranscriptEvent.Busy(false));
    }

    private static void steps(TranscriptModel model, AcpJson.ToolCall... calls) {
        for (AcpJson.ToolCall c : calls) {
            model.add(new TranscriptEvent.ToolCall(c));
        }
    }

    private static void layout(AdeTranscript view) {
        view.applyCss();
        view.layout();
        view.flow().layout();
    }

    // --- helpers the other transcript tests use -------------------------------------------------------------

    /** The latest footer's Review and Undo, built if need be. */
    static List<Button> footerActions(AdeTranscript view) {
        AdeTranscriptEntry.Footer f = Objects.requireNonNull(view.latestFooter(), "no footer");
        view.nodeFor(f);
        return buttons(f, "ade-footer-action");
    }

    /** The latest footer's file chips, built if need be. */
    static List<Button> chips(AdeTranscript view) {
        AdeTranscriptEntry.Footer f = Objects.requireNonNull(view.latestFooter(), "no footer");
        view.nodeFor(f);
        return chips(f);
    }

    /** {@code footer}'s file chips, but "+N more". */
    static List<Button> chips(AdeTranscriptEntry.Footer footer) {
        return buttons(footer, "ade-file-chip").stream()
                .filter(b -> !b.getStyleClass().contains("ade-file-chip-more"))
                .toList();
    }

    /** {@code footer}'s "+N more". */
    static Button more(AdeTranscriptEntry.Footer footer) {
        return buttons(footer, "ade-file-chip-more").getFirst();
    }

    private static List<Button> buttons(AdeTranscriptEntry.Footer footer, String style) {
        List<Button> out = new ArrayList<>();
        collect(Objects.requireNonNull(footer.node, "the footer is not built"), style, out);
        return out;
    }

    private static void collect(Node node, String style, List<Button> out) {
        if (node instanceof Button b && b.getStyleClass().contains(style)) {
            out.add(b);
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, style, out);
            }
        }
    }

    private static boolean has(Node node, String style) {
        if (node.getStyleClass().contains(style)) {
            return true;
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                if (has(child, style)) {
                    return true;
                }
            }
        }
        return false;
    }

    // --- the prompt --------------------------------------------------------------------------------------------

    @Test
    void thePromptIsAQuietBubbleAtTheColumnsEnd() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 900);
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.UserPrompt("Short ask", null, false)));
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            AdeTranscriptEntry prompt = view.entries().getFirst();
            Node entry = view.nodeFor(prompt);
            Region card = Objects.requireNonNull(AdeTranscriptEntry.Prompt.card(entry), "the prompt's card");
            AdeTranscriptEntry.BubbleRow row = assertInstanceOf(AdeTranscriptEntry.BubbleRow.class, card.getParent());
            Bounds b = card.getBoundsInParent();
            assertTrue(b.getWidth() < row.getWidth() * 0.5, "a short prompt is a bubble, not the column: " + b);
            assertEquals(row.getWidth(), b.getMaxX(), 1, "at the column's end");
            CornerRadii radii = card.getBackground().getFills().getFirst().getRadii();
            assertEquals(4, radii.getBottomRightHorizontalRadius(), 0.01, "its smaller corner, at the bottom end");
            assertEquals(8, radii.getTopLeftHorizontalRadius(), 0.01);

            // The keyboard's ring (Alt+↑, T11) still finds the card inside its row.
            entry.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("cursor"), true);
            layout(view);
            assertTrue(
                    card.getBorder() != null
                            && card.getBorder().getStrokes().getFirst().getTopStroke()
                                    instanceof javafx.scene.paint.Color c
                            && c.getOpacity() > 0,
                    "the card the keyboard is on has its ring");

            // A long prompt takes at most four fifths of the column.
            model.add(new TranscriptEvent.UserPrompt("word ".repeat(400), null, false));
        });
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            Node entry = view.nodeFor(view.entries().getLast());
            Region card = Objects.requireNonNull(AdeTranscriptEntry.Prompt.card(entry));
            Region row = (Region) card.getParent();
            assertTrue(
                    card.getWidth() <= row.getWidth() * AdeTranscriptEntry.BubbleRow.BUBBLE_SHARE + 1,
                    card.getWidth() + " of " + row.getWidth());
            assertTrue(card.getWidth() > row.getWidth() * 0.7, "it wraps at its share");
            assertTrue(card.getHeight() >= card.prefHeight(card.getWidth()) - 1, "as tall as its text wraps");
        });
    }

    // --- the work line -----------------------------------------------------------------------------------------

    @Test
    void aFinishedTurnsWorkFoldsToOneLineWithItsCounts() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 900);
        FxTestSupport.runOnFx(() -> {
            finishedTurn(model);
            AdeTranscriptEntry.Work work = Objects.requireNonNull(view.currentWork());
            assertFalse(work.running);
            assertFalse(work.open, "folded once the turn ended (D1)");
            assertEquals("Worked 41 s · read 2 files · ran mvn test · edited 1 file", work.text());
            List<AdeTranscriptEntry> shown = view.shownEntries();
            assertEquals(
                    List.of(
                            AdeTranscriptEntry.Prompt.class,
                            AdeTranscriptEntry.Work.class,
                            AdeTranscriptEntry.Reply.class,
                            AdeTranscriptEntry.Footer.class),
                    shown.stream().map(Object::getClass).toList(),
                    "prompt, work line, answer, footer: the steps fold under the line");
            assertEquals(6, work.members.size(), "its thought and five calls");
        });
    }

    @Test
    void theTickerSaysWhatTheTurnDoesInPlace() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 900);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Tidy the readme", null, false));
            model.add(new TranscriptEvent.ToolCall(call("r1", "read", "in_progress", "/p/README.md", "")));
            assertTrue(view.busyShown());
            assertEquals("Reading README.md · 0:00 · 1 step", view.busyText());
        });
        Label words =
                FxTestSupport.callOnFx(() -> (Label) view.ticker().getChildren().getLast());
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(7_000);
            model.add(new TranscriptEvent.ToolCall(call("r1", "read", "completed", "/p/README.md", "")));
            model.add(new TranscriptEvent.ToolCall(call("e1", "edit", "in_progress", "/p/README.md", "")));
            assertEquals("Editing README.md · 0:07 · 2 steps", view.busyText());
            assertSame(words, view.ticker().getChildren().getLast(), "the same label, its words changed");
            assertEquals(
                    List.of(AdeTranscriptEntry.Prompt.class),
                    view.shownEntries().stream().map(Object::getClass).toList(),
                    "while it runs folded, the work is the ticker's: the flow holds the prompt alone");
            layout(view);
        });
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            int cells = view.flow().visibleCells().size();
            now.addAndGet(1_000);
            view.tick(); // the ticker's second
            assertEquals("Editing README.md · 0:08 · 2 steps", view.busyText());
            assertFalse(view.flow().isNeedsLayout(), "a tick lays out no entry of the transcript");
            assertEquals(cells, view.flow().visibleCells().size());

            // A reply chunk is no step: the ticker says the answer is being written.
            model.add(new TranscriptEvent.ToolCall(call("e1", "edit", "completed", "/p/README.md", "")));
            model.add(new TranscriptEvent.AgentText("Done"));
            assertEquals(tr("ade.ticker.writing") + " · 0:08 · 2 steps", view.busyText());
        });
    }

    @Test
    void theWorkLineOpensToItsCardsAndFoldsAgain() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 900);
        FxTestSupport.runOnFx(() -> finishedTurn(model));
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            AdeTranscriptEntry.Work work = Objects.requireNonNull(view.currentWork());
            com.editora.editor.PressableBox line =
                    assertInstanceOf(com.editora.editor.PressableBox.class, view.nodeFor(work));
            assertTrue(line.isFocusTraversable(), "a Tab stop: Enter or Space opens it");
            assertEquals(tr("ade.work.help.folded"), line.getAccessibleHelp());
            line.fire();
            assertTrue(work.open);
            List<AdeTranscriptEntry> shown = view.shownEntries();
            assertTrue(shown.containsAll(work.members), "its thought and calls show under it");
            assertEquals(1 + shown.indexOf(work), shown.indexOf(work.members.getFirst()), "right under its line");
            assertEquals(tr("ade.work.help.open"), line.getAccessibleHelp());
        });
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            AdeTranscriptEntry.Work work = Objects.requireNonNull(view.currentWork());
            AdeTranscriptEntry.Tool tool = (AdeTranscriptEntry.Tool) work.members.get(1);
            assertInstanceOf(AgentToolCard.class, view.nodeFor(tool), "a tool card");
            ((com.editora.editor.PressableBox) view.nodeFor(work)).fire();
            assertFalse(work.open);
            assertFalse(view.shownEntries().contains(tool), "folded again");
            assertTrue(work.chosen, "the user's choice: the setting leaves it as it is");
        });
    }

    /**
     * The work line the keyboard is on opens with Enter, and not with Control or Command held: on macOS ⌃↩ opened it, as
     * Control is not the shortcut there, and Meta+Enter did on Windows and Linux (CI's macOS lane, 2026-12-13).
     */
    @Test
    void aKeyWithAModifierIsNotTheWorkLines() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 900);
        FxTestSupport.runOnFx(() -> finishedTurn(model));
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            AdeTranscriptEntry.Work work = Objects.requireNonNull(view.currentWork());
            while (view.cursor() != work && view.moveCursor(false)) {
                // up to the work line
            }
            assertSame(work, view.cursor(), "the keyboard is on the work line");
            Node scroll = Objects.requireNonNull(view.lookup(".ade-transcript-scroll"));
            for (boolean control : new boolean[] {true, false}) {
                Event.fireEvent(
                        scroll,
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, control, false, !control));
                assertFalse(work.open, (control ? "Ctrl" : "Meta") + "+Enter does not open it");
            }
            Event.fireEvent(
                    scroll, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            assertTrue(work.open, "Enter alone does");
        });
    }

    @Test
    void alwaysExpandShowsTheWorkWhileItRunsAndAfter() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 900);
        FxTestSupport.runOnFx(() -> {
            view.setAlwaysExpandWork(true);
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Go", null, false));
            model.add(new TranscriptEvent.ToolCall(call("r1", "read", "in_progress", "/p/A.java", "")));
            AdeTranscriptEntry.Work work = Objects.requireNonNull(view.currentWork());
            assertTrue(work.open && work.running);
            assertTrue(view.shownEntries().contains(work), "its line shows while it runs open");
            assertTrue(view.shownEntries().contains(work.members.getFirst()), "and its calls");
            model.add(new TranscriptEvent.Busy(false));
            assertTrue(work.open, "still open once the turn ended");
            assertTrue(view.shownEntries().contains(work.members.getFirst()));

            view.setAlwaysExpandWork(false);
            assertFalse(work.open, "turned off: the finished turn's work folds");
            assertFalse(view.shownEntries().contains(work.members.getFirst()));
        });
    }

    @Test
    void aTurnWhoseCallFailedStaysOpenAtTheFailedCard() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 900);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Run the tests", null, false));
            steps(
                    model,
                    call("r1", "read", "completed", "/p/A.java", ""),
                    call("x1", "execute", "failed", null, "mvn test"));
            model.add(new TranscriptEvent.AgentText("The tests fail."));
            now.addAndGet(12_000);
            model.add(new TranscriptEvent.Busy(false));
        });
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            AdeTranscriptEntry.Work work = Objects.requireNonNull(view.currentWork());
            assertTrue(work.open, "a failed call keeps the work open");
            assertTrue(work.failed());
            assertTrue(work.text().endsWith(tr("ade.work.failed", 1)), work.text());
            Node line = view.nodeFor(work);
            assertTrue(line.getPseudoClassStates().contains(PseudoClass.getPseudoClass("failed")), "its ✗ mark");
            assertTrue(has(line, "ade-work-glyph"));
            AdeTranscriptEntry.Tool failed = Objects.requireNonNull(work.firstFailed());
            assertTrue(view.shownEntries().contains(failed));
            AgentToolCard card = assertInstanceOf(AgentToolCard.class, view.nodeFor(failed));
            assertTrue(card.expanded(), "the failed card is open");
            assertEquals("failed", card.status());
        });
    }

    // --- the footer --------------------------------------------------------------------------------------------

    @Test
    void oneFooterWithChipsReviewAndUndoAndNoSecondSummary() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 900);
        AtomicInteger reviewed = new AtomicInteger();
        AtomicInteger undone = new AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            finishedTurn(model);
            long id = model.turnSummary(
                    2,
                    new TranscriptEvent.TurnActions(
                            () -> {}, reviewed::incrementAndGet, undone::incrementAndGet, () -> {}));
            model.turnFiles(
                    id,
                    List.of(
                            new TranscriptEvent.FileChange(Path.of("/p/A.java"), false, 3, 1),
                            new TranscriptEvent.FileChange(Path.of("/p/B.java"), true, 9, 0)));
        });
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            assertTrue(view.footerLast());
            assertEquals(
                    1,
                    view.shownEntries().stream()
                            .filter(e -> e instanceof AdeTranscriptEntry.Footer)
                            .count(),
                    "one footer");
            assertFalse(
                    view.shownEntries().stream().anyMatch(e -> e instanceof AdeTranscriptEntry.Summary),
                    "no \"N files changed\" line besides it");
            Node footer = view.nodeFor(Objects.requireNonNull(view.latestFooter()));
            assertEquals(
                    List.of("A.java", "B.java"),
                    chips(view).stream().map(Button::getText).toList());
            assertTrue(chips(view).getFirst().getGraphic() != null, "its lines added and removed");
            List<Button> actions = footerActions(view);
            assertEquals(
                    List.of(tr("agent.summary.review"), tr("agent.summary.undo")),
                    actions.stream().map(Button::getText).toList());
            actions.get(0).fire();
            actions.get(1).fire();
            assertEquals(1, reviewed.get());
            assertEquals(1, undone.get());
            assertTrue(view.turnCards().askButtons().isEmpty(), "the recap draws no second Review or Undo");
            assertFalse(has(footer, "ade-box-head"), "and no wrap-up card");
            assertTrue(has(footer, "ade-footer-copy"));
            assertTrue(has(footer, "ade-footer-meta"), "how long it took");
        });
    }

    @Test
    void aChipShowsThatFilesChangeFromItsTurnInTheDiffPane() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 900);
        AtomicInteger firstReviewed = new AtomicInteger();
        AtomicInteger secondReviewed = new AtomicInteger();
        List<Path> selected = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            view.setOnSelectChange(selected::add);
            finishedTurn(model);
            long first = model.turnSummary(
                    1, new TranscriptEvent.TurnActions(() -> {}, firstReviewed::incrementAndGet, () -> {}, () -> {}));
            model.turnFiles(first, List.of(new TranscriptEvent.FileChange(Path.of("/p/A.java"), false, 3, 1)));
            finishedTurn(model);
            long second = model.turnSummary(
                    1, new TranscriptEvent.TurnActions(() -> {}, secondReviewed::incrementAndGet, () -> {}, () -> {}));
            model.turnFiles(second, List.of(new TranscriptEvent.FileChange(Path.of("/p/B.java"), false, 1, 0)));
        });
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            AdeTranscriptEntry.Footer older = view.shownEntries().stream()
                    .filter(e -> e instanceof AdeTranscriptEntry.Footer)
                    .map(e -> (AdeTranscriptEntry.Footer) e)
                    .findFirst()
                    .orElseThrow();
            view.nodeFor(older);
            Button chip = chips(older).getFirst();
            assertEquals("A.java", chip.getText());
            chip.fire();
            assertEquals(1, firstReviewed.get(), "the Diff pane on that turn: its own Review");
            assertEquals(0, secondReviewed.get());
            assertEquals(List.of(Path.of("/p/A.java")), selected, "with its file selected");
        });
    }

    // --- the answer --------------------------------------------------------------------------------------------

    @Test
    void theAnswerReadsInACentredColumn() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 1400);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Explain", null, false));
            model.add(new TranscriptEvent.AgentText("word ".repeat(300)));
            model.add(new TranscriptEvent.Busy(false));
        });
        FxTestSupport.awaitFxCondition(() -> !view.rendering(), "the reply's render");
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            AdeTranscriptEntry reply = view.entries().get(1);
            Region node = assertInstanceOf(Region.class, view.nodeFor(reply));
            double column = UiZoom.px(AdeTranscript.COLUMN_WIDTH);
            assertEquals(column, node.getMaxWidth(), 0.5);
            assertTrue(node.getWidth() <= column + 0.5, "at most the column: " + node.getWidth());
            Bounds b = node.localToScene(node.getLayoutBounds());
            double centre = (b.getMinX() + b.getMaxX()) / 2;
            assertEquals(view.getScene().getWidth() / 2, centre, 24, "centred in the window");
            assertEquals(column, view.ticker().getMaxWidth(), 0.5, "the ticker under it, in the same column");
        });
    }

    // --- the IDE panel -----------------------------------------------------------------------------------------

    /** P2 is the ADE's: the IDE's AI Agent panel keeps its own cards, width and turn summary card. */
    @Test
    void theIdePanelIsUnchanged() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
            Stage stage = new Stage();
            stage.setScene(new Scene(panel, 900, 700));
            stage.show();
            stages.add(stage);
            panel.appendUserPrompt("Fix it", null);
            panel.toolCall(call("r1", "read", "completed", "/p/A.java", ""));
            panel.appendChunk("Done.");
            AgentTurnSummary summary = panel.appendTurnSummary(1, () -> {}, () -> {});
            assertNotNull(summary);
            panel.applyCss();
            panel.layout();
            assertEquals(880, AgentPanel.COLUMN_WIDTH, "its own column");
            for (String ade : List.of("ade-work", "ade-turn-footer", "ade-bubble-row", "ade-ticker")) {
                assertFalse(has(panel, ade), ade + " is the ADE's alone");
            }
            assertTrue(has(panel, "agent-tool-card"), "its tool card shows as it did, not behind a work line");
        });
    }

    /** The work line's words, pure: counts by kind, the one command named, its time; "Worked" when not known. */
    @Test
    void theWorkSummaryCountsByKind() {
        AdeWorkSummary.Counts c = new AdeWorkSummary.Counts();
        c.call(call("a", "execute", "completed", null, "mvn -q test"));
        c.call(call("b", "execute", "completed", null, "git status"));
        c.call(call("c", "search", "completed", null, ""));
        c.call(call("d", "edit", "failed", "/p/A.java", ""));
        assertEquals(
                "Worked · searched once · ran 2 commands · edited 1 file · 1 step failed",
                AdeWorkSummary.text(AdeWorkSummary.summary(c, -1)));
        assertEquals("0:07", AdeWorkSummary.clock(7_400));
        assertEquals("1:02:03", AdeWorkSummary.clock(3_723_000));
        assertNull(AdeWorkSummary.file(call("e", "search", "completed", null, "")));
    }
}
