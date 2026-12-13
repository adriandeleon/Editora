package com.editora.ui;

import java.util.List;

import javafx.scene.input.KeyCode;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Plan pane mirrors the plan card (ADE full review 2026-12-10, B5): the plan that waits, then the approved one
 * while it is carried out; a task selected stays selected through plan updates (T9); a comment being written is
 * kept per chat (round 2, K3).
 */
@Tag("fx")
class AdePlanPaneFxTest {

    private static final AcpJson.ModeInfo PLAN = new AcpJson.ModeInfo("plan", "Plan", "");
    private static final AcpJson.ModeInfo CODE = new AcpJson.ModeInfo("code", "Code", "");

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static List<AcpJson.PlanEntry> plan(String... statuses) {
        return List.of(
                new AcpJson.PlanEntry("Read", statuses[0]),
                new AcpJson.PlanEntry("Fix", statuses[1]),
                new AcpJson.PlanEntry("Test", statuses[2]));
    }

    @Test
    void anApprovedPlanStaysWhileItIsCarriedOutAndARejectedOneGoes() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel();
            AdePlanPane pane = new AdePlanPane();
            pane.follow(model);
            assertEquals(tr("ade.planPane.empty"), pane.placeholderText());

            model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
            long id = model.planWait(PLAN, CODE, "1. Read\n2. Fix");
            assertEquals("1. Read\n2. Fix", pane.waitingPlan());
            assertEquals(tr("ade.planPane.waiting"), pane.waitingHeadText());

            model.answerPlan(id, TranscriptEvent.PlanOutcome.IMPLEMENT);
            assertEquals("1. Read\n2. Fix", pane.waitingPlan(), "approved: it stays");
            assertEquals(tr("ade.planPane.approved", 1), pane.waitingHeadText());
            model.add(new TranscriptEvent.UserPrompt(tr("ade.plan.implementPrompt"), null, false));
            assertEquals("1. Read\n2. Fix", pane.waitingPlan(), "and stays while the next turn carries it out");

            // A view that follows the chat later is told the same.
            AdePlanPane late = new AdePlanPane();
            late.follow(model);
            assertEquals("1. Read\n2. Fix", late.waitingPlan());
            assertEquals(tr("ade.planPane.approved", 1), late.waitingHeadText());

            // The next plan replaces it; a rejected one goes.
            long next = model.planWait(PLAN, CODE, "1. Again");
            assertEquals("1. Again", pane.waitingPlan());
            assertEquals(tr("ade.planPane.waiting"), pane.waitingHeadText());
            model.answerPlan(next, TranscriptEvent.PlanOutcome.REJECT);
            assertEquals("", pane.waitingPlan());

            model.clear();
            assertEquals("", late.waitingPlan());
        });
    }

    @Test
    void aSelectedTaskStaysSelectedThroughAPlanUpdate() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel();
            AdePlanPane pane = new AdePlanPane();
            pane.follow(model);
            model.add(new TranscriptEvent.UserPrompt("Fix it", null, false));
            model.add(new TranscriptEvent.Plan(plan("in_progress", "pending", "pending")));
            pane.list().getSelectionModel().select(1);
            model.add(new TranscriptEvent.Plan(plan("completed", "in_progress", "pending")));
            assertEquals(1, pane.list().getSelectionModel().getSelectedIndex());
            assertEquals(
                    "Fix", pane.list().getSelectionModel().getSelectedItem().content());
            assertEquals(
                    "in_progress",
                    pane.list().getSelectionModel().getSelectedItem().status());
        });
    }

    @Test
    void aCommentBeingWrittenIsKeptPerChat() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel one = new TranscriptModel();
            TranscriptModel two = new TranscriptModel();
            AdePlanPane pane = new AdePlanPane();
            pane.follow(one);
            pane.commentArea().setText("Use JUnit 5");
            pane.follow(two);
            assertEquals("", pane.commentArea().getText(), "another chat: not its comment");
            pane.commentArea().setText("   ");
            pane.follow(one);
            assertEquals("Use JUnit 5", pane.commentArea().getText(), "back: the comment is still there");
            pane.follow(two);
            assertEquals("", pane.commentArea().getText(), "a blank comment is not kept");
        });
    }

    private static void key(javafx.scene.Node target, KeyCode code, boolean shift) {
        javafx.event.Event.fireEvent(
                target,
                new javafx.scene.input.KeyEvent(
                        javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", code, shift, false, false, false));
    }

    /**
     * ADE UI/UX review 2026-12-11, V9: with no plan the pane is its sentence alone, no empty list and no comment
     * field; a task list brings both, and the sentence goes.
     */
    @Test
    void withNothingToShowThePaneIsItsSentenceAlone() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel();
            AdePlanPane pane = new AdePlanPane();
            assertFalse(pane.commentBox().isVisible() || pane.commentBox().isManaged(), "no session: no comment field");
            pane.follow(model);
            assertFalse(pane.list().isVisible() || pane.list().isManaged(), "no tasks: no empty list");
            assertFalse(pane.commentBox().isVisible(), "nothing to comment on");
            assertTrue(pane.placeholder().isVisible());
            assertTrue(pane.placeholder().isFocusTraversable(), "the sentence takes the focus the list would");

            model.add(new TranscriptEvent.UserPrompt("Fix it", null, false));
            model.add(new TranscriptEvent.Plan(plan("in_progress", "pending", "pending")));
            assertTrue(pane.list().isVisible() && pane.list().isManaged());
            assertTrue(pane.commentBox().isVisible());
            assertFalse(pane.placeholder().isVisible(), "the list says it now");

            model.clear();
            assertFalse(pane.list().isVisible());
            assertFalse(pane.commentBox().isVisible());
        });
    }

    /** C24: Enter in the comment field sends it, as the composer's Enter does; Shift+Enter starts a new line. */
    @Test
    void enterSendsTheCommentAndShiftEnterStartsANewLine() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<String> sent = new java.util.ArrayList<>();
            TranscriptModel model = new TranscriptModel();
            AdePlanPane pane = new AdePlanPane(sent::add);
            pane.follow(model);
            model.add(new TranscriptEvent.UserPrompt("Fix it", null, false));
            model.add(new TranscriptEvent.Plan(plan("in_progress", "pending", "pending")));
            pane.commentArea().setText("Use JUnit 5");
            pane.commentArea().positionCaret(pane.commentArea().getLength());
            key(pane.commentArea(), KeyCode.ENTER, true);
            assertEquals("Use JUnit 5\n", pane.commentArea().getText(), "Shift+Enter: a new line, nothing sent");
            assertTrue(sent.isEmpty());
            pane.commentArea().appendText("please");
            key(pane.commentArea(), KeyCode.ENTER, false);
            assertEquals(List.of(AdePlanPane.commentPrompt(null, "Use JUnit 5\nplease")), sent, "Enter sends it");
            assertEquals("", pane.commentArea().getText());
            key(pane.commentArea(), KeyCode.ENTER, false);
            assertEquals(1, sent.size(), "an empty field sends nothing");
        });
    }
}
