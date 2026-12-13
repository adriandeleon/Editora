package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.agent.AcpQuestions;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The decision dock (P3 of docs/ade-redesign-proposals-2026-12-12.md): a permission, a question or a plan waiting for
 * approval docks on top of the composer until answered, and the transcript keeps one line where it was asked. Enter in
 * the empty composer allows once, text sent from it rejects with that text as the reason, several waiting show "1 of
 * N" and step with ↑ and ↓. Every test here fails before the dock: the card was in the transcript.
 */
@Tag("fx")
class AdeDecisionDockFxTest {

    private static final List<AcpJson.PermissionOption> OPTIONS = List.of(
            new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
            new AcpJson.PermissionOption("reject", "Reject", "reject_once"));

    /** 14:02 on a day, in the system's zone: when the request is answered. */
    private static final long AT = java.time.LocalDate.of(2026, 12, 13)
            .atTime(14, 2)
            .atZone(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli();

    private static final PseudoClass DOCKED = PseudoClass.getPseudoClass("docked");

    private final List<Stage> stages = new ArrayList<>();
    private final AtomicLong clock = new AtomicLong(1_000_000_000L);

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void closeStages() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    private static AcpJson.PermissionRequest run(String command) {
        return new AcpJson.PermissionRequest(
                "Run " + command,
                OPTIONS,
                new AcpJson.ToolCall("call-" + command, command, "execute", "pending", List.of(), "", command));
    }

    /** A transcript of {@code model} over a composer holding its dock, as a side of the ADE window lays them out. */
    private record Side(AdeTranscript transcript, AdeComposer composer, List<AgentPanel.Outgoing> sent) {
        AdeDecisionDock dock() {
            return transcript.dock();
        }

        TextArea input() {
            return FxTestSupport.field(composer, "input");
        }

        void key(KeyCode code) {
            Event.fireEvent(input(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
        }

        void type(String text) {
            input().setText(text);
        }

        boolean docked() {
            return composer.getPseudoClassStates().contains(DOCKED);
        }
    }

    private Side side(TranscriptModel model, AdeTurnCardsFxTest.Host host) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setPermissionClock(clock::get);
            t.setWallClock(() -> AT);
            t.setPlanHost(host);
            List<AgentPanel.Outgoing> sent = new ArrayList<>();
            AdeComposer composer = new AdeComposer(sent::add, () -> {});
            VBox.setVgrow(t, javafx.scene.layout.Priority.ALWAYS);
            Stage stage = new Stage();
            stage.setScene(new Scene(new VBox(t, composer), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            composer.setDock(t.dock());
            // The dock's scroll pane takes the content only once it has a skin, which the first CSS pass makes. A
            // test's next block may run before any pulse (a loaded full run): the plan's actions set as its content
            // were then in no scene ("Implement is shown, in the dock" failed). Skin it here, as that pulse would.
            stage.getScene().getRoot().applyCss();
            return new Side(t, composer, sent);
        });
    }

    private void pastGrace() {
        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
    }

    @Test
    void aRequestDocksOnTheComposerAndTheTranscriptKeepsOneLine() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Side side = side(model, new AdeTurnCardsFxTest.Host());
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(run("mvn test"), a -> {});
            side.transcript().applyCss();
            side.transcript().layout();

            // In the transcript: one line, no card, no buttons.
            AdeTranscriptEntry entry = side.transcript().entries().getLast();
            AdeDecisionRecord line =
                    assertInstanceOf(AdeDecisionRecord.class, side.transcript().nodeFor(entry));
            assertEquals("! " + tr("ade.dock.record.waiting", "mvn test"), line.text());
            assertTrue(side.transcript().lookupAll(".agent-permission").isEmpty(), "no card in the transcript");

            // On the composer: the dock, joined to the field, with the request's card as one row.
            assertTrue(side.dock().waits());
            assertSame(side.composer(), side.dock().getParent().getParent(), "in the composer, over the field");
            assertTrue(side.docked(), "the composer draws the dock and the field as one");
            AgentPermissionCard card = side.dock().card();
            assertNotNull(card);
            assertTrue(card.docked());
            assertEquals(tr("ade.dock.allowCommand", "mvn test"), card.dockQuestionText());
            assertEquals(tr("ade.dock.placeholder.permission"), side.composer().placeholder());
            assertEquals("", side.dock().metaText(), "one waiting, the agent's own: nothing to add");
        });
    }

    @Test
    void enterInTheEmptyComposerAllowsOnceAndTheLineSaysWhen() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AtomicReference<@Nullable String> heard = new AtomicReference<>("none");
        Side side = side(model, new AdeTurnCardsFxTest.Host());
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(run("mvn test"), heard::set);
            side.key(KeyCode.ENTER);
            assertEquals("none", heard.get(), "within the grace period an Enter is not an answer");
            pastGrace();
            side.key(KeyCode.ENTER);
            assertEquals("allow", heard.get(), "Enter allowed it once");
            assertTrue(side.sent().isEmpty(), "and sent nothing");

            assertFalse(side.dock().waits());
            assertFalse(side.dock().isVisible());
            assertFalse(side.docked());
            assertEquals(tr("ade.composer.prompt"), side.composer().placeholder());
            AdeTranscriptEntry.Permission entry =
                    (AdeTranscriptEntry.Permission) side.transcript().entries().getLast();
            AdeDecisionRecord line = (AdeDecisionRecord) side.transcript().nodeFor(entry);
            assertEquals("✓ " + tr("ade.dock.record.allowedOnce", "mvn test"), line.text());
            assertEquals("· " + AdeDecisionRecord.clock(AT), line.timeText());
        });
    }

    @Test
    void textSentFromTheComposerRejectsWithThatReason() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTurnCardsFxTest.Host host = new AdeTurnCardsFxTest.Host();
        AtomicReference<@Nullable String> heard = new AtomicReference<>("none");
        Side side = side(model, host);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(run("mvn test"), heard::set);
            side.type("Use Gradle instead");
            side.key(KeyCode.ENTER);
            assertEquals("none", heard.get(), "within the grace period");
            assertEquals("Use Gradle instead", side.composer().text(), "the reason is kept for the next Enter");
            pastGrace();
            side.key(KeyCode.ENTER);
            assertEquals("reject", heard.get());
            assertEquals(List.of("send " + tr("ade.permission.reasonPrompt", "Use Gradle instead")), host.did);
            assertTrue(side.sent().isEmpty(), "not sent as a prompt of its own, nor queued");
            assertEquals("", side.composer().text());
            AdeTranscriptEntry.Permission entry =
                    (AdeTranscriptEntry.Permission) side.transcript().entries().getLast();
            assertEquals(
                    "✗ " + tr("ade.dock.record.rejectedReason", "mvn test", "Use Gradle instead"), entry.recordText());

            // With nothing docked, Enter sends the text as a prompt again.
            model.add(new TranscriptEvent.Busy(false));
            side.type("Next");
            side.key(KeyCode.ENTER);
            assertEquals(1, side.sent().size());
        });
    }

    @Test
    void severalWaitingShowTheOldestWithOneOfNAndStepWithTheArrows() throws Exception {
        TranscriptModel model = new TranscriptModel();
        List<String> heard = new ArrayList<>();
        Side side = side(model, new AdeTurnCardsFxTest.Host());
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(run("ls"), a -> heard.add("ls " + a));
            model.askPermission(run("mvn test"), a -> heard.add("mvn " + a));
            model.askPermission(run("git status"), a -> heard.add("git " + a));
            AdeDecisionDock dock = side.dock();
            assertEquals(3, dock.waiting().size());
            assertSame(dock.waiting().getFirst(), dock.shown(), "the oldest first");
            assertEquals(tr("ade.dock.count", 1, 3), dock.metaText());
            assertTrue(dock.stepperShown());

            // ↓ on the row steps to the next one.
            AgentPermissionCard first = dock.card();
            assertNotNull(first);
            side.dock().applyCss();
            side.dock().layout();
            first.dockButtons().getFirst().requestFocus();
            Node focus = side.dock().getScene().getFocusOwner();
            assertNotNull(focus);
            Event.fireEvent(
                    focus, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
            assertSame(dock.waiting().get(1), dock.shown());
            assertEquals(tr("ade.dock.count", 2, 3), dock.metaText());
            AgentPermissionCard second = dock.card();
            assertNotNull(second);
            assertEquals(tr("ade.dock.allowCommand", "mvn test"), second.dockQuestionText());
            assertSame(
                    second.dockButtons().getFirst(), side.dock().getScene().getFocusOwner(), "the keyboard came along");
            assertTrue(dock.step(-1));
            assertTrue(dock.step(1));
            assertFalse(dock.step(5), "nothing that far");

            // The chord answers the one the dock shows, not the oldest.
            pastGrace();
            assertTrue(side.transcript().answerPermission("allow_once"));
            assertEquals(List.of("mvn allow"), heard);
            assertEquals(2, dock.waiting().size());
            assertSame(dock.waiting().getFirst(), dock.shown(), "back to the oldest");
            assertEquals(tr("ade.dock.count", 1, 2), dock.metaText());
            assertSame(side.input(), side.dock().getScene().getFocusOwner(), "the keyboard went to the composer");
        });
    }

    @Test
    void aQuestionDocksWithItsCompactFormAndTheLineSaysWhatWasAnswered() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AtomicReference<@Nullable String> heard = new AtomicReference<>("none");
        Side side = side(model, new AdeTurnCardsFxTest.Host());
        FxTestSupport.runOnFx(() -> {
            AcpQuestions.Question color = new AcpQuestions.Question(
                    "Color",
                    "Which color?",
                    List.of(new AcpQuestions.Option("Red", "", null), new AcpQuestions.Option("Blue", "", null)),
                    false);
            model.askPermission(
                    new AcpJson.PermissionRequest(
                            "Which color?",
                            List.of(
                                    new AcpJson.PermissionOption(AcpQuestions.ANSWER_OPTION, "Answer", "allow_once"),
                                    new AcpJson.PermissionOption(
                                            AcpQuestions.DECLINE_OPTION, "Decline", "reject_once")),
                            null,
                            null,
                            List.of(color)),
                    heard::set);
            AgentPermissionCard card = side.dock().card();
            assertNotNull(card);
            AgentQuestionForm form = card.questionForm();
            assertNotNull(form);
            assertTrue(form.compacted(), "the dock's compact form");
            assertTrue(card.dockButtons().contains(form.submitButton()), "Answer is in the dock's row");
            assertEquals(tr("ade.dock.placeholder.question"), side.composer().placeholder());

            // Enter in the empty composer takes the keyboard to the first option; it answers nothing by itself.
            side.dock().applyCss();
            side.dock().layout();
            side.key(KeyCode.ENTER);
            assertSame(form.choices(0).getFirst(), side.dock().getScene().getFocusOwner());
            assertEquals("none", heard.get());

            pastGrace();
            ((javafx.scene.control.RadioButton) form.choices(0).get(1)).setSelected(true);
            form.submitButton().setDisable(false);
            form.submitButton().fire();
            assertEquals(Map.of("Which color?", "Blue"), AcpQuestions.answersOf(heard.get()));
            assertFalse(side.dock().waits());
            AdeTranscriptEntry.Permission entry =
                    (AdeTranscriptEntry.Permission) side.transcript().entries().getLast();
            assertEquals("✓ " + tr("ade.dock.record.answered", "Color: Blue"), entry.recordText());
        });
    }

    @Test
    void aPlanWaitingForApprovalDocksItsActions() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTurnCardsFxTest.Host host = new AdeTurnCardsFxTest.Host();
        AtomicReference<@Nullable String> heard = new AtomicReference<>("none");
        Side side = side(model, host);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(AdePlanApprovalTest.planRequest(AdePlanApprovalTest.CLAUDE, "1. Read"), heard::set);
            AdeTurnCards cards = side.transcript().turnCards();
            assertTrue(side.dock().waits());
            // The dock's scroll pane parents the plan only once it has its skin, which a CSS pass gives it (the next
            // pulse in the app); without this the test hung on whether a pulse came between two runOnFx calls.
            side.composer().applyCss();
            assertNotNull(cards.implementButton().getScene(), "Implement is shown, in the dock");
            boolean inDock = false;
            for (Node n = cards.implementButton(); n != null; n = n.getParent()) {
                inDock |= n == side.dock();
            }
            assertTrue(inDock, "the plan's actions wait in the dock");
            AdePlanCard card = cards.currentPlanCard();
            assertNotNull(card);
            assertTrue(card.lookupAll(".button").stream().noneMatch(b -> b == cards.implementButton()));
            assertEquals(tr("ade.dock.placeholder.plan"), side.composer().placeholder());

            pastGrace();
            cards.implementButton().fire();
            assertFalse(side.dock().waits(), "answered: the dock goes");
            assertFalse(side.docked());
            assertEquals(tr("ade.planCard.implementing"), card.titleText(), "the card stays as the plan approved");
        });
    }

    @Test
    void theIdePanelStillShowsTheRequestAsItsInlineCard() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AgentPanel panel = FxTestSupport.callOnFx(() -> {
            AgentPanel p = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
            p.setPermissionClock(clock::get);
            model.attach(new AgentPanelView(p, model));
            Stage stage = new Stage();
            stage.setScene(new Scene(p, 600, 700));
            stage.show();
            stages.add(stage);
            return p;
        });
        Side side = side(model, new AdeTurnCardsFxTest.Host());
        FxTestSupport.runOnFx(() -> {
            model.askPermission(run("mvn test"), a -> {});
            AgentPermissionCard inline = panel.pendingPermissions().getFirst();
            assertFalse(inline.docked(), "the panel's card is not the dock's");
            assertTrue(inline.dockButtons().isEmpty());
            assertEquals(
                    List.of("Allow", "Reject"),
                    inline.buttons().stream().map(ButtonBase::getText).toList(),
                    "its buttons, one under another, as before");
            boolean inPanel = false;
            for (Node n = inline; n != null; n = n.getParent()) {
                inPanel |= n == panel;
            }
            assertTrue(inPanel, "inline, in the panel's transcript");
            assertTrue(side.dock().waits(), "while the ADE docks the same request");
        });
    }
}
