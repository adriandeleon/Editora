package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The composer card (P4 of docs/ade-redesign-proposals-2026-12-12.md; docs/ade-ui-design.md, "Composer"): one rounded
 * card holding the field and a bar of chips, the context ring and one round button that is Send, Stop or Queue; the
 * queued prompts over it as compact rows; a short placeholder with the keys in the field's tooltip; and the decision
 * dock (P3) joined to the card. Every test here fails before P4: the field, its chips and Send and Stop were separate
 * rows under a bar of text buttons and a progress bar.
 */
@Tag("fx")
class AdeComposerCardFxTest {

    private static final PseudoClass DOCKED = PseudoClass.getPseudoClass("docked");

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void closeStages() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    private static boolean inside(Node node, Parent parent) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    private static AdeAgentChoices.State choice(AdeAgentChoices.Kind kind, String name) {
        List<AdeAgentChoices.Option> options = List.of(new AdeAgentChoices.Option(name, name, ""));
        return AdeAgentChoices.state(kind, "Claude Code", true, options, name, true, List.of(), null);
    }

    /** The field, the agent, model, mode and effort chips, the add button, the ring and the one button: in the card. */
    @Test
    void theChipsTheRingAndTheButtonAreInsideTheCard() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setAgent("Claude Code");
            composer.setChoices(choice(AdeAgentChoices.Kind.MODEL, "Opus"), choice(AdeAgentChoices.Kind.MODE, "Ask"));
            composer.setEffort(
                    AdeAgentChoices.effortState(true, List.of(new AdeAgentChoices.Option("high", "High", "")), "high"));
            composer.follow("one", new TranscriptModel());
            VBox card = composer.card();
            assertTrue(card.getStyleClass().contains("ade-composer-card"));
            Node field = FxTestSupport.field(composer, "input");
            Label agent = FxTestSupport.field(composer, "agent");
            assertTrue(inside(field, card), "the field");
            HBox bar = composer.bar();
            assertSame(card, bar.getParent(), "the bar of chips is in the card, under the field");
            assertTrue(card.getChildren().indexOf(field) < card.getChildren().indexOf(bar));
            for (Node part : List.of(
                    composer.addButton(),
                    agent,
                    composer.modelChip(),
                    composer.modeChip(),
                    composer.effortChip(),
                    composer.ring(),
                    composer.actionButton())) {
                assertTrue(inside(part, bar), part + " is on the card's bar");
            }
            assertTrue(agent.isVisible() && agent.getStyleClass().contains("ade-composer-agent"), "the agent chip");
            assertEquals(tr("ade.choice.agent.accessible", "Claude Code"), agent.getAccessibleText());
            List<Node> bars = new ArrayList<>(composer.lookupAll(".ade-composer-bar"));
            assertEquals(1, bars.size(), "one bar, in the card");
        });
    }

    /** What is attached shows as chips in the card, over the field. */
    @Test
    void whatIsAttachedShowsAsChipsInTheCardOverTheField() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.addMention(new AgentMention(
                    AgentMention.Kind.FILE, "Foo.java", "src", java.nio.file.Path.of("/p/src/Foo.java"), 0, null));
            Node chips = composer.card().lookup(".ade-composer-chips");
            assertNotNull(chips, "in the card");
            assertTrue(chips.isVisible());
            Node field = FxTestSupport.field(composer, "input");
            assertTrue(composer.card().getChildren().indexOf(chips)
                    < composer.card().getChildren().indexOf(field));
        });
    }

    /**
     * The one round button: Send while no turn runs (sends, and the paused queue goes on); Stop while one runs and the
     * field is empty (stops); Queue once something is written during the turn (queues, as Send while busy did). It
     * flips back to Stop when the field empties, and is Send again when the turn ends.
     */
    @Test
    void theOneButtonIsSendStopAndQueueWithTheirEffects() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<AgentPanel.Outgoing> sent = new ArrayList<>();
            List<AgentPanel.Outgoing> queued = new ArrayList<>();
            List<String> stops = new ArrayList<>();
            List<String> resumed = new ArrayList<>();
            AdeComposer composer = new AdeComposer(sent::add, () -> stops.add("stop"));
            composer.setOnQueue(queued::add);
            composer.setAfterSend(() -> resumed.add("on"));
            Button button = composer.actionButton();

            assertEquals(AdeComposer.Action.SEND, composer.actionState());
            assertTrue(button.getStyleClass().contains("ade-composer-action-send"));
            assertTrue(button.getAccessibleText().startsWith(tr("ade.composer.send.tooltip")), "named with its key");
            composer.setText("first");
            button.fire();
            assertEquals(
                    List.of("first"),
                    sent.stream().map(AgentPanel.Outgoing::text).toList(),
                    "Send sends");
            assertEquals(List.of("on"), resumed, "and the queue goes on");
            assertEquals("", composer.text());

            composer.setBusy(true);
            assertEquals(AdeComposer.Action.STOP, composer.actionState(), "a turn runs, nothing written: Stop");
            assertTrue(button.getStyleClass().contains("ade-composer-action-stop"));
            assertEquals(tr("ade.composer.stop"), button.getText());
            assertEquals(tr("ade.composer.stop.tooltip"), button.getAccessibleText());
            button.fire();
            assertEquals(List.of("stop"), stops, "Stop stops");
            assertEquals(1, sent.size());

            composer.setText("  ");
            assertEquals(AdeComposer.Action.STOP, composer.actionState(), "blank is nothing written");
            composer.setText("then this");
            assertEquals(AdeComposer.Action.QUEUE, composer.actionState(), "written during the turn: Queue");
            assertTrue(button.getStyleClass().contains("ade-composer-action-queue"));
            assertEquals(tr("ade.composer.queue"), button.getText());
            assertTrue(button.getAccessibleText().startsWith(tr("ade.composer.queue.tooltip")), "named with its key");
            button.fire();
            assertEquals(
                    List.of("then this"),
                    queued.stream().map(AgentPanel.Outgoing::text).toList(),
                    "queued");
            assertEquals(1, sent.size(), "not sent");
            assertEquals(1, stops.size(), "not stopped");
            assertEquals(AdeComposer.Action.STOP, composer.actionState(), "the field emptied: Stop again");

            composer.setStopping(true);
            assertTrue(button.isDisabled(), "a Stop that waits");
            assertEquals(tr("ade.composer.stopping"), button.getText());
            composer.setText("more");
            assertEquals(AdeComposer.Action.QUEUE, composer.actionState());
            assertFalse(button.isDisabled(), "Queue still queues while Stop waits");

            composer.setBusy(false);
            assertEquals(AdeComposer.Action.SEND, composer.actionState(), "the turn ended: Send");
            assertFalse(button.isDisabled());
        });
    }

    /** G4: with the setting on, the button typed into during a turn sends into it, and says so. */
    @Test
    void aSteeringSessionsButtonSendsIntoTheTurn() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setSteersOnEnter(() -> true);
            composer.setBusy(true);
            composer.setText("steer");
            assertEquals(AdeComposer.Action.QUEUE, composer.actionState());
            assertEquals(tr("ade.composer.send"), composer.actionButton().getText());
            assertTrue(composer.actionButton().getAccessibleText().startsWith(tr("ade.composer.steer.tooltip")));
        });
    }

    /** The round button keeps one node and one size; typing does not relayout the bar unless Stop and Queue flip. */
    @Test
    void typingLaysTheBarOutOnlyWhenTheButtonFlips() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            new Scene(composer, 800, 300);
            composer.setBusy(true);
            composer.setText("a");
            composer.applyCss();
            composer.layout();
            composer.layout(); // what the first pass changed (the field's rows) is laid out in the second
            Node glyph = composer.actionButton().getGraphic();
            HBox bar = composer.bar();
            assertFalse(bar.isNeedsLayout(), "laid out");
            composer.setText("ab");
            composer.setText("abc");
            assertSame(glyph, composer.actionButton().getGraphic(), "the same glyph while Queue stays Queue");
            assertFalse(bar.isNeedsLayout(), "the bar is not laid out again per key");
        });
    }

    /** The queued prompts sit over the card as compact rows: the prompt on one line, Send now · Edit · Remove. */
    @Test
    void queuedPromptsAreCompactRowsOverTheCardWithTheirActions() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            List<String> acted = new ArrayList<>();
            AgentPanel.Outgoing waiting = new AgentPanel.Outgoing("line one\nline two", List.of(), false);
            composer.showQueue(List.of(waiting), true, new AdeComposer.QueueActions() {
                @Override
                public void sendNow(AgentPanel.Outgoing prompt) {
                    acted.add("now");
                }

                @Override
                public void edit(AgentPanel.Outgoing prompt) {
                    acted.add("edit");
                }

                @Override
                public void remove(AgentPanel.Outgoing prompt) {
                    acted.add("remove");
                }
            });
            HBox row = composer.queueRows().getFirst();
            Node rows = row.getParent();
            Node stack = composer.card().getParent();
            assertTrue(
                    composer.getChildren().indexOf(rows)
                            < composer.getChildren().indexOf(stack),
                    "the rows are over the card");
            assertFalse(inside(row, composer.card()), "not in it");
            Label text = (Label) row.getChildren().getFirst();
            assertFalse(text.isWrapText(), "one line");
            assertEquals(tr("ade.queue.row", 1, "line one line two"), text.getText());
            List<Button> buttons = row.getChildren().stream()
                    .filter(Button.class::isInstance)
                    .map(Button.class::cast)
                    .toList();
            assertEquals(
                    List.of(tr("ade.queue.sendNow"), tr("ade.queue.edit"), tr("ade.queue.remove")),
                    buttons.stream().map(Button::getText).toList());
            buttons.forEach(Button::fire);
            assertEquals(List.of("now", "edit", "remove"), acted);
            assertEquals(tr("ade.queue.paused"), composer.queuePausedText(), "the paused note stays");
        });
    }

    /** The ring: the accent below 80 %, amber (context-warn) from 80 %, red (context-danger) from 95 %. */
    @Test
    void theRingWarnsAndTurnsRedAtTheThresholds() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            TranscriptModel model = new TranscriptModel();
            composer.follow("one", model);
            AdeComposer.ContextRing ring = composer.ring();
            assertFalse(ring.isVisible(), "nothing before the agent says");
            model.add(new TranscriptEvent.ContextUse(79_999, 100_000));
            assertTrue(ring.isVisible());
            assertEquals(-360 * 0.79999, ring.arcLength(), 0.01, "filled clockwise by the share");
            assertFalse(ring.getStyleClass().contains("context-warn"));
            assertFalse(ring.getStyleClass().contains("context-danger"));
            model.add(new TranscriptEvent.ContextUse(80_000, 100_000));
            assertTrue(ring.getStyleClass().contains("context-warn"), "warns at 80 %");
            assertFalse(ring.getStyleClass().contains("context-danger"));
            model.add(new TranscriptEvent.ContextUse(94_999, 100_000));
            assertTrue(ring.getStyleClass().contains("context-warn"));
            model.add(new TranscriptEvent.ContextUse(95_000, 100_000));
            assertTrue(ring.getStyleClass().contains("context-danger"), "red at 95 %");
            assertFalse(ring.getStyleClass().contains("context-warn"));
            String tip = composer.meterText();
            assertTrue(tip.contains(tr("ade.context.warn")), tip);
            assertTrue(ring.getAccessibleText().contains("95"), "the share in words: " + ring.getAccessibleText());
            model.add(new TranscriptEvent.ContextUse(10_000, 100_000));
            assertFalse(ring.getStyleClass().contains("context-danger"), "back below: the accent");
        });
    }

    /** The plan limit line stays over the card. */
    @Test
    void thePlanLimitLineStaysOverTheCard() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            composer.setPlanLimited(true);
            composer.setLimitWarning("Near the weekly limit", false);
            assertEquals("⚠ Near the weekly limit", composer.limitWarning());
            Node line = composer.lookup(".ade-composer-limit-warn");
            assertFalse(inside(line, composer.card()));
        });
    }

    /** The placeholder is short; the keys moved into the field's tooltip. */
    @Test
    void thePlaceholderIsShortAndTheKeysAreInTheTooltip() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            assertEquals(tr("ade.composer.prompt"), composer.placeholder());
            assertFalse(composer.placeholder().contains("Enter"), composer.placeholder());
            if (java.util.Locale.getDefault().getLanguage().equals("en")) {
                assertEquals("Ask the agent, or type @ for a file…", composer.placeholder());
            }
            javafx.scene.control.TextArea field = FxTestSupport.field(composer, "input");
            String tip = String.valueOf(com.editora.editor.ControlNames.tipText(field));
            assertEquals(tr("ade.composer.input.tooltip"), tip);
            assertTrue(tip.contains("Shift+Enter"), tip);
        });
    }

    /**
     * P3 still holds on the card: while a permission waits the dock sits on top of the card, the composer is {@code
     * :docked}, the card's top corners go square and the dock's round ones join it; answered, the card is round again.
     */
    @Test
    void theDockJoinsTheCard() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setPlanHost(new AdeTurnCardsFxTest.Host());
            AdeComposer composer = new AdeComposer(p -> {}, () -> {});
            Stage stage = new Stage();
            Scene scene = new Scene(new VBox(t, composer), 900, 700);
            scene.getStylesheets().setAll(AdeChrome.sheets());
            stage.setScene(scene);
            stage.show();
            stages.add(stage);
            t.attach();
            composer.setDock(t.dock());
            VBox card = composer.card();
            composer.applyCss();
            CornerRadii round = radii(card);
            assertTrue(round.getTopLeftHorizontalRadius() > 0, "a round card");
            assertEquals(round.getTopLeftHorizontalRadius(), round.getBottomLeftHorizontalRadius(), 0.01);

            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(
                    new AcpJson.PermissionRequest(
                            "Run mvn test",
                            List.of(new AcpJson.PermissionOption("allow", "Allow", "allow_once")),
                            new AcpJson.ToolCall("c1", "mvn test", "execute", "pending", List.of(), "", "mvn test")),
                    a -> {});
            composer.applyCss();
            assertTrue(composer.getPseudoClassStates().contains(DOCKED));
            AdeDecisionDock dock = composer.dock();
            assertNotNull(dock);
            assertSame(card.getParent(), dock.getParent(), "the dock and the card in one stack");
            assertEquals(0, dock.getParent().getChildrenUnmodifiable().indexOf(dock), "the dock on top");
            CornerRadii joined = radii(card);
            assertEquals(0, joined.getTopLeftHorizontalRadius(), 0.01, "the card's top corners go square");
            assertEquals(0, joined.getTopRightHorizontalRadius(), 0.01);
            assertTrue(joined.getBottomLeftHorizontalRadius() > 0, "its foot stays round");
            CornerRadii dockRadii = radii(dock);
            assertEquals(
                    round.getTopLeftHorizontalRadius(),
                    dockRadii.getTopLeftHorizontalRadius(),
                    0.01,
                    "the dock's top as round as the card");
            assertEquals(0, dockRadii.getBottomLeftHorizontalRadius(), 0.01, "square where it meets the card");
        });
    }

    private static CornerRadii radii(Region region) {
        return region.getBackground().getFills().getFirst().getRadii();
    }
}
