package com.editora.ui;

import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextArea;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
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
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    /**
     * Before: a picture attached to the prompt was a "🖼 shot.png" chip like any file, and a picture dropped with no
     * file (dragged out of a web browser) was not taken. Now it is a tile above the chips, as Claude Code shows a
     * pasted screenshot: its thumbnail in a square, a × that takes it off, a file beside it still a chip.
     */
    @Test
    void aPictureIsATileAboveTheChipsAndADroppedPictureWithNoFileIsAttached(@TempDir Path dir) throws Exception {
        Path shot = dir.resolve("shot.png");
        Files.write(shot, AgentImagesFxTest.png(640, 400, 5));
        Path notes = Files.writeString(dir.resolve("notes.txt"), "hello");
        AdeComposer composer = FxTestSupport.callOnFx(() -> {
            AdeComposer c = new AdeComposer(p -> {}, () -> {});
            c.assist().setPictureSaver((image, then) -> then.accept(shot));
            ClipboardContent picture = new ClipboardContent();
            picture.putImage(new javafx.scene.image.WritableImage(4, 4));
            javafx.scene.input.Clipboard board = javafx.scene.input.Clipboard.getSystemClipboard();
            board.setContent(picture);
            assertTrue(AgentPromptAssist.dropsAttachments(board), "a picture with no file is taken");
            assertTrue(c.assist().dropAttachments(board));
            c.assist().attachFiles(List.of(notes.toFile()));
            return c;
        });
        FxTestSupport.runOnFx(() -> {
            assertEquals(List.of(AgentMention.upload(shot), AgentMention.upload(notes)), composer.mentions());
            javafx.scene.layout.FlowPane tiles = FxTestSupport.field(composer, "tiles");
            javafx.scene.layout.FlowPane chips = FxTestSupport.field(composer, "chips");
            assertTrue(tiles.isVisible());
            assertEquals(1, tiles.getChildren().size(), "the picture is a tile");
            Node tile = tiles.getChildren().getFirst();
            assertTrue(tile.getStyleClass().contains(AgentImages.TILE_CLASS));
            assertEquals("shot.png", tile.lookup(".agent-image-tile-open").getAccessibleText());
            List<String> chipText = new ArrayList<>();
            for (Node n : chips.lookupAll(".agent-chip-label")) {
                chipText.add(((Labeled) n).getText());
            }
            assertEquals(List.of("📎 notes.txt"), chipText, "the file is a chip, the picture is not");
        });
        FxTestSupport.awaitFxCondition(
                () -> {
                    javafx.scene.layout.FlowPane tiles = FxTestSupport.field(composer, "tiles");
                    return tiles.lookup(".image-view") instanceof javafx.scene.image.ImageView v
                            && v.getImage() != null;
                },
                "the tile's thumbnail");
        FxTestSupport.runOnFx(() -> {
            javafx.scene.layout.FlowPane tiles = FxTestSupport.field(composer, "tiles");
            ((Button) tiles.lookup(".agent-image-tile-remove")).fire();
            assertEquals(List.of(AgentMention.upload(notes)), composer.mentions(), "× takes the picture off");
            assertFalse(tiles.isVisible(), "no pictures: no row");
            ClipboardContent text = new ClipboardContent();
            text.putString("just text");
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(text);
            assertFalse(composer.assist().dropAttachments(javafx.scene.input.Clipboard.getSystemClipboard()));
        });
    }

    /**
     * A picture dragged out of Google Chrome on Linux, dropped on the composer through real drag events. Chrome offers
     * no {@code image/*} type: only the picture's own bytes as {@code application/octet-stream}, its address as text,
     * an {@code <img>} as HTML and its own types (recorded from Chrome 159 over XDND, 2026-12-13). Before: the drop was
     * refused (no file, and JavaFX sees no image), so nothing was attached. Now the bytes, a PNG by their header, are
     * saved as a file of their own and attached as a tile; the address is never fetched. Bytes that are no picture
     * are refused.
     */
    @Test
    void aPictureDraggedOutOfChromeIsAttachedByARealDrop() throws Exception {
        byte[] png = AgentImagesFxTest.png(640, 400, 11);
        String url = "https://example.invalid/mock.png";
        AdeComposer composer = FxTestSupport.callOnFx(() -> {
            AdeComposer c = new AdeComposer(p -> {}, () -> {});
            Scene scene = new Scene(c, 700, 300);
            c.applyCss();
            c.layout();
            Dragboard board = chromeDragboard(png, url);
            DragEvent over = drag(c, DragEvent.DRAG_OVER, board);
            Event.fireEvent(c, over);
            assertTrue(over.isAccepted(), "the drag is taken over the composer");
            assertEquals(TransferMode.COPY, over.getAcceptedTransferMode());
            DragEvent drop = drag(c, DragEvent.DRAG_DROPPED, board);
            Event.fireEvent(c, drop);
            assertTrue(drop.isDropCompleted(), "the drop attached something");
            assertNotNull(scene);
            return c;
        });
        FxTestSupport.awaitFxCondition(() -> composer.mentions().size() == 1, "the picture saved and attached");
        FxTestSupport.runOnFx(() -> {
            Path saved = composer.mentions().getFirst().path();
            assertNotNull(saved);
            assertTrue(saved.getFileName().toString().endsWith(".png"), "named by its header: " + saved);
            try {
                assertArrayEquals(png, Files.readAllBytes(saved), "the picture's own bytes, not re-encoded");
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
            javafx.scene.layout.FlowPane tiles = FxTestSupport.field(composer, "tiles");
            assertEquals(1, tiles.getChildren().size(), "a tile, as a pasted picture");
            // Bytes that are not a picture (Chrome's drag of some other thing) are refused.
            Dragboard notAPicture = chromeDragboard("not a picture".getBytes(StandardCharsets.UTF_8), url);
            DragEvent drop = drag(composer, DragEvent.DRAG_DROPPED, notAPicture);
            Event.fireEvent(composer, drop);
            assertFalse(drop.isDropCompleted());
            assertEquals(1, composer.mentions().size());
        });
    }

    private static DragEvent drag(Node target, javafx.event.EventType<DragEvent> type, Dragboard board) {
        return new DragEvent(null, target, type, board, 20, 20, 20, 20, TransferMode.COPY, null, null, null);
    }

    /** {@code mime} as a data format: the one known by that type, else a new one. */
    private static DataFormat format(String mime) {
        DataFormat known = DataFormat.lookupMimeType(mime);
        return known != null ? known : new DataFormat(mime);
    }

    /**
     * A drag board with the types Google Chrome 159 offers for a dragged picture over XDND on Linux (recorded with a
     * probe, 2026-12-13): no image type and no file, the picture's bytes as {@code application/octet-stream}.
     */
    static Dragboard chromeDragboard(byte[] bytes, String url) {
        Map<DataFormat, Object> content = new LinkedHashMap<>();
        content.put(DataFormat.PLAIN_TEXT, url);
        content.put(format("text/x-moz-url"), url);
        content.put(DataFormat.HTML, "<img src=\"" + url + "\">");
        content.put(format("chromium/x-renderer-taint"), ByteBuffer.wrap(new byte[7]));
        content.put(format(AgentPromptAssist.BYTES_TYPE), ByteBuffer.wrap(bytes));
        content.put(format("XdndDirectSave0"), ByteBuffer.wrap(new byte[1]));
        content.put(format("chromium/x-drag-id"), ByteBuffer.wrap(new byte[32]));
        try {
            Class<?> peerType = Class.forName("com.sun.javafx.tk.TKClipboard");
            Object peer = Proxy.newProxyInstance(
                    peerType.getClassLoader(),
                    new Class<?>[] {peerType},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "hasContent" -> content.containsKey(args[0]);
                        case "getContent" -> {
                            Object o = content.get(args[0]);
                            yield o instanceof ByteBuffer b ? b.duplicate() : o;
                        }
                        case "getContentTypes" -> content.keySet();
                        case "getTransferModes" -> Set.of(TransferMode.COPY, TransferMode.MOVE, TransferMode.LINK);
                        case "putContent" -> false;
                        case "getDragViewOffsetX", "getDragViewOffsetY" -> 0d;
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "toString" -> "Chrome's drag board";
                        default -> null;
                    });
            return (Dragboard) Class.forName("com.sun.javafx.scene.input.DragboardHelper")
                    .getMethod("createDragboard", peerType)
                    .invoke(null, peer);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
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
            assertEquals(AdeComposer.Action.STOP, composer.actionState(), "the round button is Stop while a turn runs");
            composer.addMention(FOO);
            composer.setText("then do this");
            composer.submit();
            assertTrue(sent.isEmpty());
            assertEquals(1, queued.size());
            assertEquals(List.of(FOO), queued.get(0).mentions(), "with what it attached");
            assertEquals("", composer.text());

            List<String> acted = new ArrayList<>();
            composer.showQueue(queued, false, new AdeComposer.QueueActions() {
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
            assertEquals(AdeComposer.Action.SEND, composer.actionState(), "no turn: Send");
        });
    }

    /**
     * ADE re-check 2026-12-11, F1: on a short bar Stop shrank to "…". Since P4 Send, Stop and Queue are one round button
     * of one size: on a bar shorter than the row it keeps its size, and its words are its name, never cut.
     */
    @Test
    void theRoundButtonKeepsItsSizeWhenTheBarIsShort() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setBusy(true);
            new javafx.scene.Scene(composer, 120, 200); // shorter than the bar: each part gets its minimum
            composer.getScene().getStylesheets().setAll(AdeChrome.sheets());
            composer.applyCss();
            composer.layout();
            Button button = composer.actionButton();
            assertFalse(button.isTextTruncated(), "its words are its name, not drawn");
            assertEquals(button.prefWidth(-1), button.getWidth(), 0.5, "whole on a short bar");
            composer.setText("more");
            composer.applyCss();
            composer.layout();
            assertEquals(AdeComposer.Action.QUEUE, composer.actionState());
            assertEquals(button.prefWidth(-1), button.getWidth(), 0.5, "Queue is as wide as Stop");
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
            assertEquals(
                    tr("ade.choice.effort.chip", "High"),
                    composer.effortChip().button.getText(),
                    "says what it is");
            assertEquals(
                    List.of(tr("ade.choice.item", "Low", "answers fast"), "High"),
                    composer.effortChip().itemTexts(),
                    "the agent's own words after each level");
        });
    }

    /**
     * Windows smoke 2026-12-11, L3: with a side pane open or in a split view side, the bar cut the agent's name short
     * ("Claude C…"). On the card's bar (P4) the agent's chip goes when the bar is short, nothing on it is cut short, and
     * it comes back once there is room.
     */
    @Test
    void aShortBarDropsTheAgentsChipCuttingNothingShort() throws Exception {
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
            HBox bar = composer.bar();

            layOut(composer, 2000);
            assertTrue(agent.isVisible(), "room for all: the agent's chip");
            assertEquals(List.of(), cut(bar));
            double whole = bar.prefWidth(-1);

            layOut(composer, whole - 20);
            assertFalse(agent.isVisible(), "short: the agent's chip goes");
            assertEquals(List.of(), cut(bar), "nothing cut short");
            assertTrue(composer.modelChip().isVisible() && composer.modeChip().isVisible(), "the pickers stay");

            layOut(composer, whole + 40);
            assertTrue(agent.isVisible(), "room again: the agent's chip comes back");
            assertEquals(List.of(), cut(bar));
        });
    }

    /**
     * P4: the add button (+) is an icon named by its tooltip, and its menu offers Attach files… (with its ellipsis and
     * the kit's clip, UI/UX review 2026-12-11, C21), Attach image… and Mention a file, which types {@code @} and opens
     * the {@code @} list.
     */
    @Test
    void theAddButtonsMenuAttachesFilesOrAnImageOrStartsAMention() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            List<String> asked = new ArrayList<>();
            composer.setMentionSource((q, then) -> {
                asked.add(q);
                then.accept(List.of(FOO));
            });
            Button add = composer.addButton();
            assertEquals(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY, add.getContentDisplay(), "an icon");
            assertFalse(add.getGraphic().lookupAll(".icon-line").isEmpty(), "the kit's line icon");
            assertEquals(tr("ade.composer.add"), add.getAccessibleText(), "named");
            List<javafx.scene.control.MenuItem> items = composer.addMenu().getItems();
            assertEquals(
                    List.of(tr("ade.composer.attach"), tr("ade.composer.attachImage"), tr("ade.composer.mention")),
                    items.stream().map(javafx.scene.control.MenuItem::getText).toList());
            assertTrue(items.get(0).getText().endsWith("…"), items.get(0).getText());
            assertFalse(items.get(0).getText().contains("📎"));
            assertFalse(items.get(0).getGraphic().lookupAll(".icon-line").isEmpty(), "the clip, not an emoji");
            type(composer, "look at");
            items.get(2).fire();
            assertEquals("look at @", composer.text(), "a space, then @");
            assertTrue(composer.suggestions().showing(), "the @ list opens");
            assertEquals(List.of(""), asked);
        });
    }

    /**
     * UI/UX review 2026-12-11, V3: a queued prompt longer than its row cut its own Send now, Edit and Remove to "…".
     * The prompt gives way; the buttons stay whole.
     */
    @Test
    void aLongQueuedPromptKeepsItsButtonsWhole() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            new Scene(composer, 360, 400);
            AgentPanel.Outgoing longOne = new AgentPanel.Outgoing("x ".repeat(200), List.of(), false);
            composer.showQueue(List.of(longOne), false, noQueueActions());
            composer.applyCss();
            composer.layout();
            HBox row = composer.queueRows().getFirst();
            row.layout();
            List<Button> buttons = row.getChildren().stream()
                    .filter(Button.class::isInstance)
                    .map(Button.class::cast)
                    .toList();
            assertEquals(3, buttons.size());
            for (Button b : buttons) {
                assertFalse(b.isTextTruncated(), b.getText() + " stays whole");
            }
        });
    }

    /**
     * UI/UX review 2026-12-11, C14 (decision 1): a paused queue says so over its rows, and Stop's tooltip says while
     * prompts wait that it pauses them. A prompt sent (not queued) runs what the window set to go on with the queue.
     */
    @Test
    void aPausedQueueSaysSoAndASentPromptGoesOnWithIt() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<AgentPanel.Outgoing> sent = new ArrayList<>();
            List<String> resumed = new ArrayList<>();
            AdeComposer composer = new AdeComposer(sent::add, () -> {});
            composer.setAfterSend(() -> resumed.add("on"));
            assertEquals(tr("ade.composer.stop.tooltip"), composer.stopTip());
            AgentPanel.Outgoing a = new AgentPanel.Outgoing("a", List.of(), false);
            composer.showQueue(List.of(a), false, noQueueActions());
            assertEquals("", composer.queuePausedText());
            assertEquals(tr("ade.composer.stop.queuedTooltip"), composer.stopTip(), "Stop says the queue waits");
            composer.showQueue(List.of(a), true, noQueueActions());
            assertEquals(tr("ade.queue.paused"), composer.queuePausedText());
            assertEquals(1, composer.queueRows().size(), "the row stays");
            composer.setText("go on");
            composer.submit();
            assertEquals(1, sent.size());
            assertEquals(List.of("on"), resumed, "sent: the queue goes on");
            composer.showQueue(List.of(), true, noQueueActions());
            assertEquals("", composer.queuePausedText(), "nothing waits: nothing paused");
            assertEquals(tr("ade.composer.stop.tooltip"), composer.stopTip());
            composer.setBusy(true);
            assertEquals(
                    tr("ade.composer.stop.tooltip"), composer.actionButton().getAccessibleText(), "Stop says it");
        });
    }

    /**
     * UI/UX review 2026-12-11, C17: the field stayed three rows tall and a long prompt scrolled inside them. It grows
     * with its text, up to about 40 % of its column, and shrinks back.
     */
    @Test
    void theFieldGrowsWithItsTextUpToAShareOfItsColumn() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            javafx.scene.layout.BorderPane column = new javafx.scene.layout.BorderPane();
            column.setBottom(composer);
            new Scene(column, 600, 800);
            column.applyCss();
            column.layout();
            assertEquals(AdeComposer.MIN_ROWS, composer.rows(), "short: three rows");
            composer.setText("1\n2\n3\n4\n5\n6\n7");
            column.applyCss();
            column.layout();
            assertEquals(7, composer.rows(), "seven lines: seven rows");
            composer.setText("line\n".repeat(200).strip());
            column.applyCss();
            column.layout();
            int most = composer.rows();
            assertTrue(most > 7 && most < 200, "capped: " + most);
            assertTrue(input(composer).getHeight() <= 800 * AdeComposer.MAX_COLUMN_SHARE, "within 40 % of the column");
            composer.setText("");
            column.applyCss();
            column.layout();
            assertEquals(AdeComposer.MIN_ROWS, composer.rows(), "and back");
        });
    }

    /** The rows for a text's height: its lines, from three up to 40 % of the column less a row. */
    @Test
    void rowsForCountsLinesBetweenThreeAndTheColumnsShare() {
        assertEquals(3, AdeComposer.rowsFor(16, 16, 800), "one line: the three rows");
        assertEquals(10, AdeComposer.rowsFor(160, 16, 800));
        assertEquals(19, AdeComposer.rowsFor(16_000, 16, 800), "800 × 0.4 / 16 = 20 rows, less one");
        assertEquals(AdeComposer.MAX_ROWS_UNSIZED, AdeComposer.rowsFor(16_000, 16, 0), "a column not laid out yet");
        assertEquals(3, AdeComposer.rowsFor(16_000, 16, 60), "a tiny column: never under three");
        assertEquals(3, AdeComposer.rowsFor(100, 0, 800), "no line height yet");
    }

    /**
     * UI/UX review 2026-12-11, C18 and C15: a list with nothing to offer yet says why, in a last row that closes the
     * list when chosen rather than attaching or running anything.
     */
    @Test
    void theAtAndSlashListsSayWhyTheyOfferNothingYet() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setMentionSource((q, then) -> then.accept(List.of()));
            composer.setMentionNote(() -> "Finding files in demo…");
            type(composer, "@");
            assertEquals(
                    List.of("Finding files in demo…"),
                    composer.suggestions().items().stream()
                            .map(AgentSuggestions.Suggestion::title)
                            .toList());
            key(composer, KeyCode.ENTER);
            assertFalse(composer.suggestions().showing(), "chosen: the list closes");
            assertTrue(composer.mentions().isEmpty(), "nothing attached");
            input(composer).clear();

            composer.setSlashSource(() -> List.of(new AgentPanel.SlashCommand("new", "New", null)));
            composer.setSlashNote(() -> "not yet");
            type(composer, "/");
            assertEquals(
                    List.of("/new", "not yet"),
                    composer.suggestions().items().stream()
                            .map(AgentSuggestions.Suggestion::title)
                            .toList(),
                    "the note last");
        });
    }

    /** Plan usage warning, C16: it shows only over a session that bills the Claude plan. */
    @Test
    void thePlanLimitLineShowsOnlyForAClaudePlanSession() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setLimitWarning("Claude plan: 5-hour limit reached", true);
            assertEquals("", composer.limitWarning(), "a session of another agent: no line");
            composer.setPlanLimited(true);
            assertEquals("⚠ Claude plan: 5-hour limit reached", composer.limitWarning());
            composer.unfollow();
            assertEquals("", composer.limitWarning(), "no session followed: no line");
        });
    }

    private static AdeComposer.QueueActions noQueueActions() {
        return new AdeComposer.QueueActions() {
            @Override
            public void sendNow(AgentPanel.Outgoing prompt) {}

            @Override
            public void edit(AgentPanel.Outgoing prompt) {}

            @Override
            public void remove(AgentPanel.Outgoing prompt) {}
        };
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

    /** G4: a Claude Code session's queued row offers Send during turn while a turn runs; Send now still stops it. */
    @Test
    void aSteeringSessionsRowOffersSendDuringTurnWhileATurnRuns() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setBusy(true);
            AgentPanel.Outgoing queued = new AgentPanel.Outgoing("and the tests", List.of(), false);
            List<String> acted = new ArrayList<>();
            composer.showQueue(List.of(queued), false, new AdeComposer.QueueActions() {
                @Override
                public void sendNow(AgentPanel.Outgoing prompt) {
                    acted.add("now");
                }

                @Override
                public void edit(AgentPanel.Outgoing prompt) {}

                @Override
                public void remove(AgentPanel.Outgoing prompt) {}

                @Override
                public void sendDuringTurn(AgentPanel.Outgoing prompt) {
                    acted.add("during " + prompt.text());
                }

                @Override
                public boolean steers() {
                    return true;
                }
            });
            List<Button> buttons = buttonsOf(composer.queueRows().getFirst());
            assertEquals(
                    List.of(
                            tr("ade.queue.sendDuringTurn"),
                            tr("ade.queue.sendNow"),
                            tr("ade.queue.edit"),
                            tr("ade.queue.remove")),
                    buttons.stream().map(Button::getText).toList());
            Button during = buttons.getFirst();
            assertTrue(during.isVisible());
            assertEquals(tr("ade.queue.sendDuringTurn.tip"), com.editora.editor.ControlNames.tipText(during));
            assertTrue(during.getAccessibleText().contains("and the tests"), "named with its prompt");
            during.fire();
            buttons.get(1).fire();
            assertEquals(List.of("during and the tests", "now"), acted, "Send now keeps stop-and-send");

            composer.setBusy(false);
            assertFalse(during.isVisible(), "into a turn only while one runs");
            assertFalse(during.isManaged());
            composer.setBusy(true);
            assertTrue(during.isVisible());
        });
    }

    /** G4: another agent's row has no Send during turn, and Send now says why. */
    @Test
    void anotherAgentsRowSaysItTakesPromptsOnlyBetweenTurns() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setBusy(true);
            AgentPanel.Outgoing queued = new AgentPanel.Outgoing("later", List.of(), false);
            composer.showQueue(List.of(queued), false, noQueueActions());
            List<Button> buttons = buttonsOf(composer.queueRows().getFirst());
            assertEquals(
                    List.of(tr("ade.queue.sendNow"), tr("ade.queue.edit"), tr("ade.queue.remove")),
                    buttons.stream().map(Button::getText).toList());
            assertEquals(
                    tr("ade.queue.sendNow.betweenTurns"), com.editora.editor.ControlNames.tipText(buttons.getFirst()));
        });
    }

    /** G4: with the setting on, Send while a turn runs says it goes into the turn. */
    @Test
    void sendsTooltipSaysWhereEnterPutsAPromptWhileATurnRuns() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            Button send = composer.actionButton();
            composer.setBusy(true);
            composer.setText("then this");
            assertTrue(String.valueOf(com.editora.editor.ControlNames.tipText(send))
                    .startsWith(tr("ade.composer.queue.tooltip")));
            composer.setSteersOnEnter(() -> true);
            assertTrue(String.valueOf(com.editora.editor.ControlNames.tipText(send))
                    .startsWith(tr("ade.composer.steer.tooltip")));
        });
    }

    private static List<Button> buttonsOf(HBox row) {
        return row.getChildren().stream()
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .toList();
    }
}
