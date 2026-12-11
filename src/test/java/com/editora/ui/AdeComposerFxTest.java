package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextArea;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;

import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE composer as the IDE's panel has it (ADE review 2026-12-10, U4 and U5): {@code @} and {@code /}, attachments,
 * Up and Down through the chat's prompts, a queue while a turn runs, and the context meter. A composer on its own,
 * following a transcript model the test writes.
 */
@Tag("fx")
class AdeComposerFxTest {

    private static final AgentMention FOO =
            new AgentMention(AgentMention.Kind.FILE, "Foo.java", "src", Path.of("/p/src/Foo.java"), 0, null);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static TextArea input(AdeComposer composer) {
        return FxTestSupport.field(composer, "input");
    }

    private static void type(AdeComposer composer, String text) {
        TextArea in = input(composer);
        in.insertText(in.getCaretPosition(), text);
    }

    private static void key(AdeComposer composer, KeyCode code) {
        Event.fireEvent(input(composer), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static TranscriptModel promptsOf(String... prompts) {
        TranscriptModel model = new TranscriptModel();
        for (String p : prompts) {
            model.add(new TranscriptEvent.UserPrompt(p, null, false));
        }
        return model;
    }

    /** Before: the ADE composer had no @ list, and Send took the text alone. */
    @Test
    void anAtWordAttachesAFileAndSendTakesItWithThePrompt() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<AgentPanel.Outgoing> sent = new ArrayList<>();
            AdeComposer composer = new AdeComposer(sent::add, () -> {});
            composer.setMentionSource((q, then) -> then.accept(q.startsWith("fo") ? List.of(FOO) : List.of()));
            type(composer, "look at @fo");
            assertTrue(composer.suggestions().showing(), "the @ list shows");
            assertEquals("Foo.java", composer.suggestions().items().get(0).title());
            key(composer, KeyCode.ENTER);
            assertFalse(composer.suggestions().showing());
            assertEquals(List.of(FOO), composer.mentions(), "a chip, not text");
            assertEquals("look at ", composer.text());
            key(composer, KeyCode.ENTER);
            assertEquals(1, sent.size());
            assertEquals("look at", sent.get(0).text());
            assertEquals(List.of(FOO), sent.get(0).mentions());
            assertTrue(composer.mentions().isEmpty(), "the chips went with the prompt");
        });
    }

    /** Before: no / list in the ADE. The agent's own commands are offered and typed out. */
    @Test
    void aSlashAtTheStartOffersTheAgentsOwnCommands() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setSlashSource(() -> List.of(
                    new AgentPanel.SlashCommand("compact", "Summarize", null),
                    new AgentPanel.SlashCommand("review", "Review", null)));
            type(composer, "/co");
            assertTrue(composer.suggestions().showing());
            assertEquals(
                    List.of("/compact"),
                    composer.suggestions().items().stream()
                            .map(AgentSuggestions.Suggestion::title)
                            .toList());
            key(composer, KeyCode.TAB);
            assertEquals("/compact ", composer.text(), "the agent's command is typed out, to send with its input");
        });
    }

    /** Before: Up did nothing in the ADE. It walks the chat's own prompts; another chat has its own. */
    @Test
    void upAndDownInAnEmptyComposerWalkTheChatsPrompts() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            TranscriptModel one = promptsOf("first", "second");
            composer.follow("one", one);
            key(composer, KeyCode.UP);
            assertEquals("second", composer.text());
            key(composer, KeyCode.UP);
            assertEquals("first", composer.text());
            input(composer).positionCaret(composer.text().length());
            key(composer, KeyCode.DOWN);
            assertEquals("second", composer.text());
            input(composer).positionCaret(composer.text().length());
            key(composer, KeyCode.DOWN);
            assertEquals("", composer.text(), "past the newest: the empty draft again");
            one.add(new TranscriptEvent.UserPrompt("third", null, false)); // sent now, from anywhere
            key(composer, KeyCode.UP);
            assertEquals("third", composer.text());

            composer.setText("");
            composer.follow("two", promptsOf("other chat"));
            assertEquals(List.of("other chat"), composer.history(), "each chat its own prompts");
            composer.unfollow();
            assertTrue(composer.history().isEmpty());
            assertNull(composer.followed());
        });
    }

    /** Before: a file was attached to whatever chat the composer showed next. */
    @Test
    void whatIsAttachedStaysWithTheChatItWasAttachedFor() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.follow("one", new TranscriptModel());
            composer.addMention(FOO);
            composer.follow("two", new TranscriptModel());
            assertTrue(composer.mentions().isEmpty(), "not on the other chat's prompt");
            TranscriptModel back = new TranscriptModel();
            composer.follow("one", back);
            assertEquals(List.of(FOO), composer.mentions(), "back with its chat");
            assertEquals(1, back.viewCount());
            composer.follow("two", new TranscriptModel());
            assertEquals(0, back.viewCount(), "the chat left is no longer followed");
        });
    }

    /** Before: AdeChatPlace attached nothing; a pasted or dropped file is now a chip, a pasted picture too. */
    @Test
    void aPastedOrDroppedFileIsAttached(@TempDir Path dir) throws Exception {
        Path a = Files.writeString(dir.resolve("notes.txt"), "hello");
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            ClipboardContent files = new ClipboardContent();
            files.putFiles(List.of(a.toFile()));
            javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
            clipboard.setContent(files);
            assertTrue(composer.assist().pasteAttachments(clipboard));
            assertEquals(List.of(AgentMention.upload(a)), composer.mentions());
            ClipboardContent text = new ClipboardContent();
            text.putString("just text");
            clipboard.setContent(text);
            assertFalse(composer.assist().pasteAttachments(clipboard), "text is the field's own paste");
            key(composer, KeyCode.BACK_SPACE);
            assertTrue(composer.mentions().isEmpty(), "Backspace in an empty field takes the chip off");
            composer.assist().attachFiles(List.of(a.toFile()));
            assertEquals(1, composer.mentions().size(), "a drop attaches as well");
        });
    }

    /** Before: Send was refused while a turn ran (AdeComposer.java:151). It queues; each row has its three buttons. */
    @Test
    void whileATurnRunsSendQueuesAndEachRowHasSendNowEditAndRemove() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<AgentPanel.Outgoing> sent = new ArrayList<>();
            List<AgentPanel.Outgoing> queued = new ArrayList<>();
            AdeComposer composer = new AdeComposer(sent::add, () -> {});
            composer.setOnQueue(queued::add);
            composer.setBusy(true);
            Button stop = FxTestSupport.field(composer, "stopButton");
            assertTrue(stop.isVisible(), "Stop beside Send while a turn runs");
            composer.addMention(FOO);
            composer.setText("then do this");
            composer.submit();
            assertTrue(sent.isEmpty());
            assertEquals(1, queued.size());
            assertEquals(List.of(FOO), queued.get(0).mentions(), "with what it attached");
            assertEquals("", composer.text());

            List<String> acted = new ArrayList<>();
            composer.showQueue(queued, new AdeComposer.QueueActions() {
                @Override
                public void sendNow(AgentPanel.Outgoing prompt) {
                    acted.add("now " + prompt.text());
                }

                @Override
                public void edit(AgentPanel.Outgoing prompt) {
                    acted.add("edit " + prompt.text());
                }

                @Override
                public void remove(AgentPanel.Outgoing prompt) {
                    acted.add("remove " + prompt.text());
                }
            });
            List<HBox> rows = composer.queueRows();
            assertEquals(1, rows.size());
            List<Button> buttons = rows.get(0).getChildren().stream()
                    .filter(Button.class::isInstance)
                    .map(Button.class::cast)
                    .toList();
            assertEquals(
                    List.of(tr("ade.queue.sendNow"), tr("ade.queue.edit"), tr("ade.queue.remove")),
                    buttons.stream().map(Button::getText).toList());
            buttons.forEach(Button::fire);
            assertEquals(List.of("now then do this", "edit then do this", "remove then do this"), acted);
            assertTrue(rows.get(0).getAccessibleText().contains("then do this"));

            composer.takeBack(queued.get(0));
            assertEquals("then do this", composer.text(), "Edit puts it back to change");
            assertEquals(List.of(FOO), composer.mentions());
            composer.setBusy(false);
            assertFalse(stop.isVisible());
        });
    }

    /**
     * ADE re-check 2026-12-11, F1: at the default window size Send and the chips stayed whole while a turn ran, but
     * Stop, beside them, shrank to "…". Stop stays whole as Send does; the agent's name and Attach give way.
     */
    @Test
    void stopStaysWholeBesideSendWhenTheBarIsShort() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setBusy(true);
            new javafx.scene.Scene(composer, 120, 200); // shorter than the bar: each part gets its minimum
            composer.applyCss();
            composer.layout();
            Button stop = FxTestSupport.field(composer, "stopButton");
            Button send = FxTestSupport.field(composer, "action");
            assertFalse(send.isTextTruncated(), "Send stays whole (U3)");
            assertFalse(stop.isTextTruncated(), "and so does Stop beside it");
        });
    }

    /** Before: the ADE dropped Usage and ContextUse (U5). The meter shows them and warns from 80 %. */
    @Test
    void theMeterShowsTheContextAndTheSessionsUsageAndWarnsFromEightyPercent() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            TranscriptModel model = new TranscriptModel();
            composer.follow("one", model);
            assertEquals("", composer.meterText(), "nothing before the agent says");
            model.add(new TranscriptEvent.Usage("$0.01 · 40k / 100k tokens"));
            model.add(new TranscriptEvent.ContextUse(40_000, 100_000));
            String shown = composer.meterText();
            assertTrue(shown.startsWith(tr("ade.context.percent", 40)), shown);
            assertTrue(shown.contains(tr("ade.context.usage", "$0.01 · 40k / 100k tokens")), shown);
            assertFalse(composer.meterWarns());
            model.add(new TranscriptEvent.ContextUse(85_000, 100_000));
            assertTrue(composer.meterWarns(), "warns at 85 %");
            assertTrue(composer.meterText().contains(tr("ade.context.warn")));

            TranscriptModel other = new TranscriptModel();
            composer.follow("two", other);
            assertEquals("", composer.meterText(), "another chat: its own usage, none yet");
            composer.follow("one", model);
            assertTrue(composer.meterText().startsWith(tr("ade.context.percent", 85)), "replayed as it is followed");
            model.clear();
            assertEquals("", composer.meterText(), "a cleared chat starts again");
        });
    }

    /** The effort chip hides until the agent offers levels, then names the one in force. */
    @Test
    void theEffortChipShowsOnlyWhereTheAgentOffersALevel() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setEffort(null);
            assertFalse(composer.effortChip().isVisible());
            List<AdeAgentChoices.Option> levels = List.of(
                    new AdeAgentChoices.Option("low", "Low", "answers fast"),
                    new AdeAgentChoices.Option("high", "High", ""));
            composer.setEffort(AdeAgentChoices.effortState(true, levels, "high"));
            assertTrue(composer.effortChip().isVisible());
            assertEquals("High", composer.effortChip().button.getText());
            assertEquals(
                    List.of(tr("ade.choice.item", "Low", "answers fast"), "High"),
                    composer.effortChip().itemTexts(),
                    "the agent's own words after each level");
        });
    }

    /**
     * Windows smoke 2026-12-11, L3: with a side pane open or in a split view side, the bar cut the agent's name and
     * Attach files short ("Claude C…", "Attach f…"). Now Attach files shows its clip alone first, then the agent's
     * name goes, and nothing on the bar is cut short; each comes back once there is room.
     */
    @Test
    void aShortBarShowsTheClipAloneThenDropsTheAgentsNameCuttingNothingShort() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setAgent("Claude Code");
            List<AdeAgentChoices.Option> models = List.of(
                    new AdeAgentChoices.Option("one", "Model One", ""),
                    new AdeAgentChoices.Option("two", "Model Two", ""));
            List<AdeAgentChoices.Option> modes = List.of(
                    new AdeAgentChoices.Option("ask", "Ask", ""), new AdeAgentChoices.Option("code", "Code", ""));
            composer.setChoices(
                    AdeAgentChoices.state(
                            AdeAgentChoices.Kind.MODEL, "Claude Code", true, models, "two", true, List.of(), null),
                    AdeAgentChoices.state(
                            AdeAgentChoices.Kind.MODE, "Claude Code", true, modes, "code", true, List.of(), null));
            new Scene(new StackPane(composer));
            Label agent = FxTestSupport.field(composer, "agent");
            Button attach = FxTestSupport.field(composer, "attach");
            HBox bar = (HBox) attach.getParent();

            layOut(composer, 2000);
            assertEquals(tr("agent.attachFiles"), attach.getText(), "room for all: the words");
            assertTrue(agent.isVisible());
            assertEquals(List.of(), cut(bar));
            double whole = bar.prefWidth(-1);

            layOut(composer, whole - 20);
            assertEquals("📎", attach.getText(), "a little short: the clip alone");
            assertEquals(tr("agent.attachFilesTip"), attach.getAccessibleText(), "still named");
            assertTrue(agent.isVisible(), "the agent's name stays");
            assertEquals(List.of(), cut(bar), "nothing cut short");
            double clip = bar.prefWidth(-1);

            layOut(composer, clip - 20);
            assertEquals("📎", attach.getText());
            assertFalse(agent.isVisible(), "shorter: the agent's name goes");
            assertEquals(List.of(), cut(bar), "nothing cut short");

            layOut(composer, whole + 1);
            assertEquals(tr("agent.attachFiles"), attach.getText(), "room again: the words come back");
            assertTrue(agent.isVisible(), "and the agent's name");
            assertEquals(List.of(), cut(bar));
        });
    }

    /** Lays {@code composer} out with its bar {@code barWidth} wide. */
    private static void layOut(AdeComposer composer, double barWidth) {
        composer.applyCss();
        double width = barWidth + composer.snappedLeftInset() + composer.snappedRightInset();
        composer.resize(width, composer.prefHeight(width));
        composer.layout();
        composer.layout(); // a step taken in the first pass is laid out in the second
    }

    /** The texts on {@code bar} that show cut short, as the user sees them. */
    private static List<String> cut(HBox bar) {
        List<String> cut = new ArrayList<>();
        for (Node n : bar.lookupAll(".text")) {
            if (n instanceof Text t && shown(t, bar)) {
                Labeled owner = owner(t);
                if (owner != null && !owner.getText().equals(t.getText())) {
                    cut.add(t.getText());
                }
            }
        }
        return cut;
    }

    private static boolean shown(Node n, Node upTo) {
        for (Node at = n; at != null && at != upTo; at = at.getParent()) {
            if (!at.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static @Nullable Labeled owner(Node n) {
        for (Node at = n.getParent(); at != null; at = at.getParent()) {
            if (at instanceof Labeled l) {
                return l;
            }
        }
        return null;
    }
}
