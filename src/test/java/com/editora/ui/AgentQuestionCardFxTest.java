package com.editora.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.RadioButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.agent.AcpQuestions;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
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
 * The question card (G2: the agent's multiple-choice questions, Claude Code's {@code AskUserQuestion}) in the ADE's
 * transcript and the IDE's AI Agent panel: what it shows, its keys, the answer it settles with (which the client sends
 * on as the outcome's {@code _meta.answers}), how it folds, that it waits on the user as a permission does, that Alt+↓
 * reaches it, and that the ADE's log shows it answered again.
 */
@Tag("fx")
class AgentQuestionCardFxTest {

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

    static final String COLOR = "Which color should the button be?";
    static final String TESTS = "Which tests should I add?";

    static AcpJson.PermissionRequest questions() {
        List<AcpQuestions.Question> qs = List.of(
                new AcpQuestions.Question(
                        "Color",
                        COLOR,
                        List.of(
                                new AcpQuestions.Option("Red", "A warm button", null),
                                new AcpQuestions.Option("Blue", "A calm button", "<button class=blue>")),
                        false),
                new AcpQuestions.Question(
                        "Tests",
                        TESTS,
                        List.of(
                                new AcpQuestions.Option("Unit", "Fast", null),
                                new AcpQuestions.Option("FX", "Slow", null)),
                        true));
        return new AcpJson.PermissionRequest(
                COLOR,
                List.of(
                        new AcpJson.PermissionOption(AcpQuestions.ANSWER_OPTION, "Answer", "allow_once"),
                        new AcpJson.PermissionOption(AcpQuestions.DECLINE_OPTION, "Decline", "reject_once")),
                null,
                null,
                qs);
    }

    private AdeTranscript shown(TranscriptModel model) throws Exception {
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setPermissionClock(clock::get);
            Stage stage = new Stage();
            // The decision dock under the transcript, where the composer holds it in the window (P3).
            stage.setScene(new Scene(new javafx.scene.layout.VBox(t, t.dock()), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
        FxTestSupport.awaitFxCondition(
                () -> view.entries().stream().allMatch(e -> e.node != null), "a cell for every entry");
        return view;
    }

    /** The question card the decision dock shows (P3): in the ADE a question waits there, not in the transcript. */
    private static AgentPermissionCard cardOf(AdeTranscript view) {
        AgentPermissionCard card = view.dock().card();
        assertNotNull(card, "the dock shows the question card");
        return card;
    }

    /** Presses and lets go of {@code code} where the keyboard is, as a key would. FX thread. */
    private static void key(Node anywhere, KeyCode code) {
        Node owner = anywhere.getScene().getFocusOwner();
        assertNotNull(owner, "something has the focus");
        owner.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
        owner.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, false, false, false, false));
    }

    private static @Nullable Node focusOwner(Node anywhere) {
        return anywhere.getScene().getFocusOwner();
    }

    @Test
    void theKeysAnswerTheQuestionsTheAnswerReachesBothViewsAndTheCardFolds() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AtomicReference<@Nullable String> heard = new AtomicReference<>("none");
        AgentPanel panel = FxTestSupport.callOnFx(() -> {
            AgentPanel p = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
            p.setPermissionClock(clock::get);
            model.attach(new AgentPanelView(p, model));
            return p;
        });
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(questions(), heard::set);
        });
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            // It waits on you, as a permission does: the model counts it, the working row says so.
            assertEquals(1, model.pendingPermissions());
            assertTrue(view.permissionPending());
            assertEquals(tr("ade.busy.waiting"), view.busyText());

            AgentPermissionCard card = cardOf(view);
            AgentPermissionCard panelCard = panel.pendingPermissions().getFirst();
            assertNotNull(panelCard.questionForm(), "the panel shows the same card");
            AgentQuestionForm form = card.questionForm();
            assertNotNull(form, "a question request is the question card");
            assertTrue(card.buttons().isEmpty(), "no Allow or Reject on it");
            assertTrue(card.getStyleClass().contains("agent-question-card"));
            List<ButtonBase> color = form.choices(0);
            List<ButtonBase> tests = form.choices(1);
            assertEquals(
                    List.of("Red", "Blue", tr("agent.question.other")),
                    color.stream().map(ButtonBase::getText).toList());
            assertTrue(color.stream().allMatch(RadioButton.class::isInstance), "one answer: radio buttons");
            assertTrue(tests.stream().allMatch(CheckBox.class::isInstance), "any number: check boxes");
            assertEquals("A calm button", color.get(1).getAccessibleHelp());
            assertTrue(card.lookupAll(".agent-question-chip").stream()
                    .map(n -> ((javafx.scene.control.Label) n).getText())
                    .toList()
                    .containsAll(List.of("Color", "Tests")));
            assertEquals(tr("agent.question.noPreview"), form.previewText(0), "Red has no preview");
            assertNull(form.previewText(1), "no option of the second question has one");
            assertTrue(form.submitButton().isDisabled(), "Answer waits for every question");
            assertFalse(card.answersTo("allow_once"), "no Allow command answers a question");

            // ↓ to Blue shows its preview; Enter picks it and goes on to the next question.
            color.getFirst().requestFocus();
            key(card, KeyCode.DOWN);
            assertSame(color.get(1), focusOwner(card));
            assertEquals("<button class=blue>", form.previewText(0));
            key(card, KeyCode.ENTER);
            assertTrue(((RadioButton) color.get(1)).isSelected());
            assertSame(tests.getFirst(), focusOwner(card), "on to the question with no answer");
            // Space ticks Unit; typing in Other picks it.
            key(card, KeyCode.SPACE);
            assertTrue(((CheckBox) tests.getFirst()).isSelected());
            form.otherField(1).setText("Snapshot");
            assertTrue(((CheckBox) tests.getLast()).isSelected(), "typing an answer of one's own picks Other");
            assertFalse(form.submitButton().isDisabled());

            // Enter in the field answers, once the grace period against a stray key has passed.
            form.otherField(1).requestFocus();
            key(card, KeyCode.ENTER);
            assertEquals(1, model.pendingPermissions(), "too soon after it appeared: not an answer");
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            key(card, KeyCode.ENTER);
            assertEquals(0, model.pendingPermissions());
            Map<String, String> sent = AcpQuestions.answersOf(heard.get());
            assertEquals(Map.of(COLOR, "Blue", TESTS, "Unit, Snapshot"), sent, "what the agent is sent");
            // The client sends it on as the answer option with the answers in _meta (ClaudeCodeAgentQuestionTest
            // checks what the CLI then gets).
            com.fasterxml.jackson.databind.node.ObjectNode outcome =
                    AcpJson.permissionOutcome(new com.fasterxml.jackson.databind.ObjectMapper(), heard.get());
            assertEquals(
                    AcpQuestions.ANSWER_OPTION,
                    outcome.path("outcome").path("optionId").asText());
            assertEquals(sent, AcpQuestions.answersOfOutcome(outcome));

            // Folded to one line saying what was chosen, here and in the panel.
            String line = tr("agent.question.answered", "Color: Blue · Tests: Unit, Snapshot");
            assertEquals(line, foldedLine(card));
            assertTrue(card.answered());
            assertFalse(panel.permissionPending(), "the panel's card is settled by the ADE's answer");
            assertEquals(line, foldedLine(panelCard));
            assertEquals("allow_once", panelCard.answeredKind());
            assertFalse(view.busyText().equals(tr("ade.busy.waiting")), "no longer waiting on you");
        });
    }

    private static String foldedLine(AgentPermissionCard card) {
        Node folded = card.lookup(".agent-question-folded");
        return folded instanceof javafx.scene.control.Label l ? l.getText() : "";
    }

    @Test
    void escDeclinesAnAllowCommandPassesItByAndARejectCommandDeclinesIt() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AtomicReference<@Nullable String> heard = new AtomicReference<>("none");
        FxTestSupport.runOnFx(() -> model.askPermission(questions(), heard::set));
        AdeTranscript view = shown(model);
        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
        FxTestSupport.runOnFx(() -> {
            assertFalse(view.answerPermission("allow_once"), "only its own form answers a question");
            assertFalse(view.answerPermission("allow_always"));
            assertEquals(1, model.pendingPermissions());

            AgentPermissionCard card = cardOf(view);
            AgentQuestionForm form = card.questionForm();
            assertNotNull(form);
            // Esc in the Other field with text goes back to Other first, keeping the text.
            form.otherField(0).setText("Green");
            form.otherField(0).requestFocus();
            key(card, KeyCode.ESCAPE);
            assertSame(form.choices(0).getLast(), focusOwner(card));
            assertEquals("Green", form.otherField(0).getText());
            assertEquals(1, model.pendingPermissions());
            key(card, KeyCode.ESCAPE);
            assertEquals(AcpQuestions.DECLINE_OPTION, heard.get());
            assertEquals(tr("agent.question.declined", COLOR), foldedLine(card));
            assertEquals("reject_once", card.answeredKind());
        });

        // A reject command declines the oldest question, its card built or not.
        FxTestSupport.runOnFx(() -> model.askPermission(questions(), heard::set));
        FxTestSupport.awaitFxCondition(
                () -> view.entries().stream().allMatch(e -> e.node != null), "a cell for every entry");
        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
        FxTestSupport.runOnFx(() -> {
            assertTrue(view.answerPermission("reject_once"));
            assertEquals(AcpQuestions.DECLINE_OPTION, heard.get());
            assertEquals(0, model.pendingPermissions());
        });
    }

    @Test
    void aQuestionTheTurnLeftUnansweredSaysSo() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AtomicReference<@Nullable String> heard = new AtomicReference<>("none");
        FxTestSupport.runOnFx(() -> model.askPermission(questions(), heard::set));
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            AgentPermissionCard card = cardOf(view);
            model.cancelPermissions();
            assertNull(heard.get());
            assertEquals(tr("agent.question.unanswered", COLOR), foldedLine(card));
            assertFalse(view.dock().waits(), "out of the dock");
            AdeTranscriptEntry.Permission entry =
                    (AdeTranscriptEntry.Permission) view.entries().getLast();
            assertEquals("· " + tr("ade.dock.record.unanswered", COLOR), entry.recordText());
        });
    }

    @Test
    void altDownReachesAWaitingQuestionAndPutsTheKeyboardOnItsFirstOption() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.AgentText("I need to know two things."));
            model.askPermission(questions(), a -> {});
        });
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            assertTrue(view.moveCursor(false), "from the screen's last card");
            AdeTranscriptEntry at = view.cursor();
            assertInstanceOf(AdeTranscriptEntry.Permission.class, at);
            assertEquals(COLOR + "\n" + TESTS, at.copyText(), "its text: the questions");
            AgentQuestionForm form = cardOf(view).questionForm();
            assertNotNull(form);
            assertSame(form.choices(0).getFirst(), focusOwner(view), "↑ ↓ Space Enter answer it from here");
        });
    }

    @Test
    void theLogKeepsTheQuestionAndItsAnswerAndAClosedSessionShowsTheAnsweredCard() throws Exception {
        List<String> lines = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel();
            AdeTranscriptLog log = new AdeTranscriptLog(model, s -> s.replace("sk-secret", "[hidden]"), batch -> {
                lines.addAll(batch.replayLines());
                lines.addAll(batch.liveLines());
            });
            model.add(new TranscriptEvent.Busy(true));
            Map<String, String> answers = new LinkedHashMap<>();
            answers.put(COLOR, "Blue");
            answers.put(TESTS, "FX, sk-secret");
            long first = model.askPermission(questions(), a -> {});
            model.settlePermission(first, AcpQuestions.answered(answers));
            model.askPermission(questions(), a -> {}); // the turn ends before it is answered
            model.cancelPermissions();
            long third = model.askPermission(questions(), a -> {});
            model.settlePermission(third, AcpQuestions.DECLINE_OPTION);
            model.add(new TranscriptEvent.Busy(false));
            log.close();
        });
        assertEquals(
                3,
                lines.stream().filter(l -> l.contains("\"type\":\"question\"")).count(),
                lines.toString());
        assertEquals(
                2,
                lines.stream().filter(l -> l.contains("\"type\":\"answered\"")).count(),
                lines.toString());
        assertTrue(lines.stream().noneMatch(l -> l.contains("sk-secret")), "answers are redacted too");

        List<Object> shown = lines.stream().map(TranscriptLog::parse).toList();
        AtomicReference<AdeTranscript> preview = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> {
            TranscriptModel closed = new TranscriptModel();
            AdeChatLogs.feed(closed, "Past", shown, true);
            assertEquals(0, closed.pendingPermissions(), "nothing waits in a closed session");
            AdeTranscript t = new AdeTranscript(closed, loc -> {});
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            preview.set(t);
        });
        AdeTranscript t = preview.get();
        FxTestSupport.awaitFxCondition(
                () -> t.entries().stream().allMatch(e -> e.node != null), "a cell for every entry");
        FxTestSupport.runOnFx(() -> {
            List<String> folded = t.entries().stream()
                    .filter(e -> e instanceof AdeTranscriptEntry.Permission)
                    .map(e -> ((AdeDecisionRecord) t.nodeFor(e)).text())
                    .toList();
            // The transcript keeps a line for each (P3): what was answered, that the turn ended first, a decline.
            assertEquals(
                    List.of(
                            "✓ " + tr("ade.dock.record.answered", "Color: Blue · Tests: FX, [hidden]"),
                            "· " + tr("ade.dock.record.unanswered", COLOR),
                            "✗ " + tr("ade.dock.record.declined", COLOR)),
                    folded);
        });
    }
}
