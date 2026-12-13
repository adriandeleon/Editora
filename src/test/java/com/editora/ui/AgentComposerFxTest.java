package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Agent prompt: @ attaches, / runs, Up recalls, a prompt typed during a turn waits for it, chips show it all. */
@Tag("fx")
class AgentComposerFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final AgentMention FOO =
            new AgentMention(AgentMention.Kind.FILE, "Foo.java", "src/app", Path.of("/p/src/app/Foo.java"), 0, null);

    private final List<AgentPanel.Outgoing> sent = new ArrayList<>();
    private final List<String> queries = new ArrayList<>();

    private AgentPanel panel() {
        AgentPanel panel = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
        panel.setOnSend(
                text -> { // as the coordinator does
                    AgentPanel.Outgoing out = panel.takeOutgoing();
                    sent.add(out);
                    if (out != null) {
                        panel.turnStarted(out);
                    }
                });
        panel.setMentionSource((query, then) -> {
            queries.add(query);
            then.accept("foo".startsWith(query.toLowerCase()) ? List.of(FOO) : List.of());
        });
        new Scene(panel, 500, 600);
        input(panel).requestFocus();
        return panel;
    }

    private static TextArea input(AgentPanel panel) {
        return FxTestSupport.field(panel, "input");
    }

    private static void type(AgentPanel panel, String text) {
        TextArea in = input(panel);
        in.requestFocus();
        in.insertText(in.getCaretPosition(), text);
    }

    private static void key(AgentPanel panel, KeyCode code) {
        TextArea in = input(panel);
        Event.fireEvent(in, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static String chipsText(AgentPanel panel) {
        FlowPane chips = FxTestSupport.field(panel, "chips");
        StringBuilder sb = new StringBuilder();
        for (var n : chips.lookupAll(".agent-chip-label")) {
            sb.append(((javafx.scene.control.Label) n).getText()).append('|');
        }
        return sb.toString();
    }

    @Test
    void anAtWordOffersMentionsAndEnterAttachesOneAsAChip() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            type(panel, "explain @fo");
            assertEquals("fo", queries.get(queries.size() - 1));
            assertTrue(panel.suggestions().showing());
            assertEquals("Foo.java", panel.suggestions().items().get(0).title());
            key(panel, KeyCode.ENTER);
            assertFalse(panel.suggestions().showing());
            assertEquals("explain ", input(panel).getText(), "the @word is gone");
            assertEquals(List.of(FOO), panel.mentions());
            assertTrue(chipsText(panel).contains("Foo.java"), chipsText(panel));

            type(panel, "please");
            key(panel, KeyCode.ENTER);
            assertEquals(1, sent.size());
            assertEquals("explain please", sent.get(0).text());
            assertEquals(List.of(FOO), sent.get(0).mentions());
            assertTrue(panel.mentions().isEmpty(), "the chips went with the prompt");
        });
    }

    @Test
    void escClosesTheListAndAnUnmatchedWordShowsNone() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            type(panel, "@f");
            assertTrue(panel.suggestions().showing());
            key(panel, KeyCode.ESCAPE);
            assertFalse(panel.suggestions().showing());
            type(panel, "zz");
            assertFalse(panel.suggestions().showing(), "nothing matches @fzz");
        });
    }

    @Test
    void aSlashAtTheStartOffersCommandsAndEnterRunsALocalOne() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            int[] ran = {0};
            panel.setSlashSource(() -> List.of(
                    new AgentPanel.SlashCommand("new", "Start a new session", () -> ran[0]++),
                    new AgentPanel.SlashCommand("compact", "Compact the chat", null)));
            type(panel, "/n");
            assertEquals(
                    List.of("/new"),
                    panel.suggestions().items().stream()
                            .map(AgentSuggestions.Suggestion::title)
                            .toList());
            key(panel, KeyCode.ENTER);
            assertEquals(1, ran[0]);
            assertEquals("", input(panel).getText());
            assertTrue(sent.isEmpty(), "running a command sends nothing");

            type(panel, "/c");
            key(panel, KeyCode.TAB);
            assertEquals("/compact ", input(panel).getText(), "the agent's own command is typed out for it");
        });
    }

    @Test
    void upAndDownWalkThePromptsSentAndKeepTheDraft() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            type(panel, "first");
            key(panel, KeyCode.ENTER);
            type(panel, "second");
            key(panel, KeyCode.ENTER);
            type(panel, "draft");
            input(panel).positionCaret(0);
            key(panel, KeyCode.UP);
            assertEquals("second", input(panel).getText());
            input(panel).positionCaret(0);
            key(panel, KeyCode.UP);
            assertEquals("first", input(panel).getText());
            input(panel).positionCaret(input(panel).getLength());
            key(panel, KeyCode.DOWN);
            assertEquals("second", input(panel).getText());
            input(panel).positionCaret(input(panel).getLength());
            key(panel, KeyCode.DOWN);
            assertEquals("draft", input(panel).getText());
        });
    }

    @Test
    void aStoppedTurnGivesItsPromptBackWithWhatWasAttached() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.addMention(FOO);
            type(panel, "rename everything");
            key(panel, KeyCode.ENTER);
            panel.setBusy(true);
            panel.stopRequested();
            panel.setBusy(false);
            assertEquals("rename everything", input(panel).getText());
            assertEquals(input(panel).getLength(), input(panel).getCaretPosition());
            assertTrue(chipsText(panel).contains("Foo.java"), chipsText(panel));
        });
    }

    @Test
    void aTurnThatEndsByItselfLeavesTheComposerEmpty() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            type(panel, "explain this");
            key(panel, KeyCode.ENTER);
            panel.setBusy(true);
            panel.setBusy(false);
            assertEquals("", input(panel).getText());
        });
    }

    @Test
    void aStoppedPromptDoesNotReplaceWhatIsBeingWritten() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            type(panel, "first try");
            key(panel, KeyCode.ENTER);
            panel.setBusy(true);
            type(panel, "a better idea");
            panel.stopRequested();
            panel.setBusy(false);
            assertEquals("a better idea", input(panel).getText());
        });
    }

    @Test
    void upWalksThisChatsPromptsIncludingTheOnesAReopenedChatReplays() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            type(panel, "from the other chat");
            key(panel, KeyCode.ENTER);
            panel.clearTranscript(); // another chat opens
            key(panel, KeyCode.UP);
            assertEquals("", input(panel).getText());
            panel.rememberPrompt("asked before the restart");
            panel.rememberPrompt("and then this");
            assertEquals(List.of("asked before the restart", "and then this"), panel.history());
            key(panel, KeyCode.UP);
            assertEquals("and then this", input(panel).getText());
            input(panel).positionCaret(0);
            key(panel, KeyCode.UP);
            assertEquals("asked before the restart", input(panel).getText());
        });
    }

    @Test
    void aPromptSentDuringATurnWaitsForItsEnd() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.setBusy(true);
            type(panel, "and then this");
            key(panel, KeyCode.ENTER);
            assertTrue(sent.isEmpty());
            assertNotNull(panel.queued());
            assertTrue(chipsText(panel).contains(tr("agent.queued", "and then this")), chipsText(panel));
            panel.setBusy(false);
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, sent.size());
            assertEquals("and then this", sent.get(0).text());
        });
    }

    @Test
    void aSecondPromptSentDuringATurnWaitsAfterTheFirstWithItsOwnAttachments() throws Exception {
        // AGENTUI-3: the second replaced the first, whose attachments were lost.
        AgentPanel[] shown = new AgentPanel[1];
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            shown[0] = panel;
            panel.setBusy(true);
            panel.addMention(FOO);
            type(panel, "first");
            key(panel, KeyCode.ENTER);
            type(panel, "second");
            key(panel, KeyCode.ENTER);
            assertEquals(
                    List.of("first", "second"),
                    panel.queuedAll().stream().map(AgentPanel.Outgoing::text).toList());
            assertEquals(List.of(FOO), panel.queuedAll().get(0).mentions());
            String chips = chipsText(panel);
            assertTrue(
                    chips.contains(tr("agent.queued", "first")) && chips.contains(tr("agent.queued", "second")), chips);
            panel.setBusy(false);
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, sent.size(), "one turn at a time");
            assertEquals("first", sent.get(0).text());
            assertEquals(List.of(FOO), sent.get(0).mentions());
        });
        FxTestSupport.runOnFx(() -> {
            shown[0].setBusy(true); // the first one's turn
            shown[0].setBusy(false);
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertEquals(2, sent.size());
            assertEquals("second", sent.get(1).text());
        });
    }

    @Test
    void aPromptThatWasNotSentComesBackToTheComposer() throws Exception {
        // AGENTUI-4 (the panel's half): what the coordinator refuses goes back with its attachments.
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            assertTrue(panel.refused(new AgentPanel.Outgoing("explain this", List.of(FOO), false)));
            assertEquals("explain this", input(panel).getText());
            assertEquals(List.of(FOO), panel.mentions());
            assertFalse(panel.contextIncluded());
            assertFalse(
                    panel.refused(new AgentPanel.Outgoing("another", List.of(), true)),
                    "what is being written is not replaced");
            assertEquals("explain this", input(panel).getText());
        });
    }

    @Test
    void backspaceInAnEmptyPromptTakesTheLastChipOffAndTabReachesTheChips() throws Exception {
        // AGENTUI-7: a chip's × and Attach files were out of the Tab order, and nothing else took a chip off.
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            AgentMention bar = new AgentMention(
                    AgentMention.Kind.FILE, "Bar.java", "src/app", Path.of("/p/src/app/Bar.java"), 0, null);
            panel.addMention(FOO);
            panel.addMention(bar);
            key(panel, KeyCode.BACK_SPACE);
            assertEquals(List.of(FOO), panel.mentions());
            type(panel, "x");
            key(panel, KeyCode.BACK_SPACE); // not empty: an ordinary Backspace, the chip stays
            assertEquals(List.of(FOO), panel.mentions());
            FlowPane chips = FxTestSupport.field(panel, "chips");
            assertTrue(chips.lookup(".agent-chip.mention .agent-chip-remove").isFocusTraversable());
            javafx.scene.control.Button attach = FxTestSupport.field(panel, "attachButton");
            assertTrue(attach.isFocusTraversable());
        });
    }

    @Test
    void inANarrowDockTheModelAndUsageGetARowOfTheirOwn() throws Exception {
        // AGENTUI-8: the model, the usage and the meter shrank to nothing, with no "…".
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
            new Scene(panel, 320, 600);
            panel.setModelLabel("Claude Opus 4.5");
            panel.setUsage("$0.0312 · 41.2k / 200k tokens");
            panel.setContextUse(41_200, 200_000);
            panel.applyCss();
            panel.layout();
            panel.layout();
            assertTrue(panel.footerNarrow(), "320 px is too narrow for one row");
            javafx.scene.control.Labeled model = FxTestSupport.field(panel, "modelLabel");
            assertTrue(
                    model.getWidth() >= model.prefWidth(-1) - 1,
                    "the model is shown, not squeezed: " + model.getWidth() + " of " + model.prefWidth(-1));
            javafx.scene.control.Labeled usage = FxTestSupport.field(panel, "usageLabel");
            assertTrue(usage.getWidth() >= usage.prefWidth(-1) - 1, "the usage too: " + usage.getWidth());
            javafx.scene.control.ProgressBar meter = FxTestSupport.field(panel, "meter");
            assertTrue(meter.getWidth() >= meter.prefWidth(-1) - 1, "the meter keeps its width");
            panel.resize(1400, 600);
            panel.layout();
            panel.layout();
            javafx.scene.layout.HBox row = FxTestSupport.field(panel, "footer");
            assertFalse(
                    panel.footerNarrow(),
                    "wide again: one row; footer " + row.getWidth() + " panel " + panel.getWidth());
        });
    }

    @Test
    void anEarlierTurnsPlanIsNotPinnedOverTheNextTurn() throws Exception {
        // AGENTUI-10: the first turn's plan, all ticked, stayed over every later turn that sent none.
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.appendUserPrompt("plan it", null);
            panel.setPlan(List.of(new com.editora.agent.AcpJson.PlanEntry("Read the file", "completed")));
            javafx.scene.layout.VBox plan = FxTestSupport.field(panel, "planBox");
            assertTrue(plan.isVisible());
            panel.appendUserPrompt("now something else", null);
            assertFalse(plan.isVisible(), "a new turn starts with no plan");
        });
    }

    @Test
    void theContextChipCanKeepTheContextOutOfOnePrompt() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.setContextLabel("Foo.java:42");
            assertTrue(chipsText(panel).contains("Foo.java:42"));
            FlowPane chips = FxTestSupport.field(panel, "chips");
            ((javafx.scene.control.Button) chips.lookup(".agent-chip.context .agent-chip-remove")).fire();
            assertFalse(panel.contextIncluded());
            assertTrue(chipsText(panel).contains(tr("agent.contextOff", "Foo.java:42")), chipsText(panel));
            type(panel, "no context please");
            key(panel, KeyCode.ENTER);
            assertFalse(sent.get(0).context());
            assertTrue(panel.contextIncluded(), "the next prompt takes it again");
            panel.setContextLabel(null);
            assertFalse(chipsText(panel).contains("Foo.java"));
        });
    }

    @Test
    void theMeterAndTheTitleShowAndClearWithTheSession() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            javafx.scene.control.ProgressBar meter = FxTestSupport.field(panel, "meter");
            assertFalse(meter.isVisible());
            panel.setContextUse(96_000, 128_000);
            assertTrue(meter.isVisible());
            assertEquals(0.75, meter.getProgress(), 1e-9);
            assertTrue(meter.getStyleClass().contains("context-warn"));
            panel.setSessionTitle("Rename Foo");
            assertEquals("Rename Foo", panel.sessionTitle());
            panel.clearTranscript();
            assertFalse(meter.isVisible());
            assertEquals("", panel.sessionTitle());
        });
    }

    @Test
    void theChipSaysTheLineOrTheSelectedLines() {
        assertEquals("Foo.java:42", AgentCoordinator.contextChipText("Foo.java", 42, 0, 0));
        assertEquals("Foo.java:12–20", AgentCoordinator.contextChipText("Foo.java", 20, 12, 20));
        assertEquals("Foo.java:12", AgentCoordinator.contextChipText("Foo.java", 12, 12, 12), "one line selected");
        assertEquals("", AgentCoordinator.attachedLine(List.of()));
        assertEquals("\n" + tr("agent.attached", "Foo.java"), AgentCoordinator.attachedLine(List.of(FOO)));
    }

    @Test
    void filesAndSymbolsGoAsLinksAndASelectionAsText() throws Exception {
        AgentCoordinator coordinator = new AgentCoordinator(new CoordinatorHostStub(), new AgentPermissionFxTest.Ops());
        Path folder = Path.of("/p");
        List<com.editora.agent.AcpJson.Attachment> atts = coordinator.attachments(
                List.of(
                        FOO,
                        new AgentMention(
                                AgentMention.Kind.SYMBOL, "Foo.bar", "method", Path.of("/p/src/app/Foo.java"), 7, null),
                        new AgentMention(
                                AgentMention.Kind.SELECTION,
                                tr("agent.mention.selection"),
                                "Foo.java:3",
                                Path.of("/p/src/app/Foo.java"),
                                3,
                                "int x;"),
                        new AgentMention(AgentMention.Kind.PROBLEMS_PROJECT, "Problems", "", null, 0, null)),
                folder);
        assertEquals(
                Path.of("/p/src/app/Foo.java").toUri().toString(), atts.get(0).uri());
        assertEquals(Path.of("src/app/Foo.java").toString(), atts.get(0).name());
        assertNull(atts.get(0).text(), "a file is a link the agent reads");
        assertTrue(atts.get(1).uri().endsWith("#L7"), atts.get(1).uri());
        assertNull(atts.get(1).text());
        assertEquals("int x;", atts.get(2).text());
        assertEquals(tr("agent.mention.noProblems"), atts.get(3).text(), "no window: nothing reported");
    }

    @Test
    void pastedFilesAreAttachedAndPastedTextStaysText(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path a = java.nio.file.Files.writeString(dir.resolve("a.txt"), "a");
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
            javafx.scene.input.ClipboardContent files = new javafx.scene.input.ClipboardContent();
            files.putFiles(List.of(a.toFile()));
            clipboard.setContent(files);
            assertTrue(panel.pasteAttachments(clipboard));
            assertEquals(List.of(AgentMention.upload(a)), panel.mentions());
            assertTrue(chipsText(panel).contains("📎 a.txt"), chipsText(panel));
            javafx.scene.input.ClipboardContent text = new javafx.scene.input.ClipboardContent();
            text.putString("just text");
            clipboard.setContent(text);
            assertFalse(panel.pasteAttachments(clipboard), "text is the prompt's own paste");
            assertEquals(1, panel.mentions().size());
        });
    }

    @Test
    void aPastedPictureIsSavedAndAttached(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path saved = dir.resolve("pasted.png");
        java.nio.file.Files.write(saved, AgentImagesFxTest.png(320, 200, 6));
        FxTestSupport.runOnFx(() -> {
            AgentPanel panel = panel();
            panel.setPictureSaver((image, then) -> then.accept(saved));
            javafx.scene.input.ClipboardContent picture = new javafx.scene.input.ClipboardContent();
            picture.putImage(new javafx.scene.image.WritableImage(4, 4));
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(picture);
            assertTrue(panel.pasteAttachments(javafx.scene.input.Clipboard.getSystemClipboard()));
            assertEquals(List.of(AgentMention.upload(saved)), panel.mentions());
            // A tile above the chips, as Claude Code shows a pasted screenshot; not a "🖼 pasted.png" chip.
            FlowPane tiles = FxTestSupport.field(panel, "tiles");
            assertTrue(tiles.isVisible());
            assertEquals(1, tiles.getChildren().size());
            assertEquals("pasted.png", tiles.lookup(".agent-image-tile-open").getAccessibleText());
            assertFalse(chipsText(panel).contains("pasted.png"), chipsText(panel));
            ((javafx.scene.control.Button) tiles.lookup(".agent-image-tile-remove")).fire();
            assertTrue(panel.mentions().isEmpty(), "× takes it off");
            assertFalse(tiles.isVisible());
        });
    }

    private static void ctrl(AgentPanel panel, KeyCode code) {
        TextArea in = input(panel);
        Event.fireEvent(in, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, true, false, false));
    }

    @Test
    void theEmacsKeymapEditsThePromptAndDrivesTheListAndHistory() throws Exception {
        com.editora.command.KeymapManager before = com.editora.command.TextInputKeymap.sharedKeymap();
        com.editora.command.KeymapManager emacs = new com.editora.command.KeymapManager();
        emacs.loadNamed("emacs");
        com.editora.command.TextInputKeymap.setShared(emacs);
        try {
            FxTestSupport.runOnFx(() -> {
                AgentPanel panel = panel(); // installs the keymap on the prompt
                TextArea in = input(panel);
                type(panel, "hello world");
                ctrl(panel, KeyCode.A);
                assertEquals(0, in.getCaretPosition(), "C-a: line start");
                ctrl(panel, KeyCode.E);
                assertEquals(in.getLength(), in.getCaretPosition(), "C-e: line end");
                in.positionCaret(5);
                ctrl(panel, KeyCode.K);
                assertEquals("hello", in.getText(), "C-k: kill to the end of the line");

                in.clear();
                type(panel, "@f");
                panel.setMentionSource((q, then) -> then.accept(List.of(FOO, FOO)));
                type(panel, "o");
                assertTrue(panel.suggestions().showing());
                ctrl(panel, KeyCode.N);
                assertEquals(1, panel.suggestions().view().getSelectionModel().getSelectedIndex(), "C-n: next row");
                ctrl(panel, KeyCode.P);
                assertEquals(0, panel.suggestions().view().getSelectionModel().getSelectedIndex(), "C-p: previous");
                ctrl(panel, KeyCode.G);
                assertFalse(panel.suggestions().showing(), "C-g: closes the list");

                in.clear();
                type(panel, "sent before");
                key(panel, KeyCode.ENTER);
                ctrl(panel, KeyCode.P);
                assertEquals("sent before", in.getText(), "C-p at the start: the prompt sent before");
            });
        } finally {
            com.editora.command.TextInputKeymap.setShared(before);
        }
    }

    @Test
    void aTriggerIsAnAtWordAnywhereOrASlashAtTheStart() {
        assertEquals(new AgentPromptAssist.Trigger('@', 4, "fo"), AgentPromptAssist.trigger("see @fo", 7));
        assertEquals(new AgentPromptAssist.Trigger('@', 0, ""), AgentPromptAssist.trigger("@", 1));
        assertEquals(new AgentPromptAssist.Trigger('/', 0, "mo"), AgentPromptAssist.trigger("/mo", 3));
        assertNull(AgentPromptAssist.trigger("a/b", 3), "a slash inside a word is not a command");
        assertNull(AgentPromptAssist.trigger("x /mo", 5), "a command only at the start");
        assertNull(AgentPromptAssist.trigger("mail@host", 9), "an @ inside a word is not a mention");
        assertNull(AgentPromptAssist.trigger("@fo bar", 7), "the caret is past the word");
        assertNull(AgentPromptAssist.trigger("", 0));
    }
}
