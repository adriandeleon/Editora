package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The plan card (ADE full review 2026-12-10, B5): one card in the transcript per plan, holding the plan and its
 * actions, that stays after the plan is answered and says how (U2); a plan that waits survives a new view of the chat,
 * and an answered one does not come back (T5, L3); the focus goes to the composer when the card's buttons go (T15).
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdePlanCardFxTest {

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

    private AdeTranscript shown(TranscriptModel model, AdeTurnCardsFxTest.Host host) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setPermissionClock(clock::get);
            t.setPlanHost(host);
            Stage stage = new Stage();
            // The decision dock under the transcript, where the composer holds it in the window (P3).
            stage.setScene(new Scene(new javafx.scene.layout.VBox(t, t.dock()), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    private void pastGrace() {
        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
    }

    private static AdeTurnCardsFxTest.Host planModeHost() {
        AdeTurnCardsFxTest.Host host = new AdeTurnCardsFxTest.Host();
        host.modes = List.of(new AcpJson.ModeInfo("default", "Default", ""), new AcpJson.ModeInfo("plan", "Plan", ""));
        host.mode = "plan";
        return host;
    }

    /** The entry of the transcript that shows a plan, newest first. */
    private static AdeTranscriptEntry planEntry(AdeTranscript view) {
        List<AdeTranscriptEntry> all = view.entries();
        for (int i = all.size() - 1; i >= 0; i--) {
            AdeTranscriptEntry e = all.get(i);
            if (e instanceof AdeTranscriptEntry.PlanWait || (e instanceof AdeTranscriptEntry.Permission p && p.plan)) {
                return e;
            }
        }
        throw new AssertionError("no plan in the transcript");
    }

    private static boolean inside(Node node, Parent parent) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == parent) {
                return true;
            }
        }
        return false;
    }

    /** A plan mode turn that ended, as the session leaves it: its reply, then the plan's wait. */
    private static long planModeTurn(TranscriptModel model, String reply) {
        model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
        model.add(new TranscriptEvent.Busy(true));
        model.add(new TranscriptEvent.AgentText(reply));
        model.add(new TranscriptEvent.Busy(false));
        return model.planWait(
                new AcpJson.ModeInfo("plan", "Plan", ""), new AcpJson.ModeInfo("default", "Default", ""), reply);
    }

    @Test
    void aPlanRequestIsOneCardInTheTranscriptHoldingThePlanItsActionsInTheDock() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTurnCardsFxTest.Host host = new AdeTurnCardsFxTest.Host();
        AdeTranscript view = shown(model, host);
        AtomicReference<String> answered = new AtomicReference<>("none");
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(
                    AdePlanApprovalTest.planRequest(AdePlanApprovalTest.CLAUDE, "1. Read\n2. Fix"), answered::set);

            // One card: the plan request is the plan card, not a permission card with the plan's buttons elsewhere.
            AdeTranscriptEntry entry = planEntry(view);
            Node node = view.nodeFor(entry);
            AdePlanCard card = assertInstanceOf(AdePlanCard.class, node);
            assertSame(box.currentPlanCard(), card);
            assertEquals("1. Read\n2. Fix", card.planText());
            assertEquals(tr("ade.box.planReady"), card.titleText());
            assertFalse(inside(box.implementButton(), card), "the actions are not on the card");
            assertTrue(inside(box.implementButton(), view.dock()), "Implement waits in the decision dock (P3)");
            assertSame(entry, view.dock().shown());
            assertFalse(inside(box.implementButton(), box.taskCard()), "never on the task list too");
            assertEquals(
                    0,
                    view.entries().stream()
                            .filter(e -> view.nodeFor(e) instanceof AgentPermissionCard)
                            .count(),
                    "no second card for the same plan");
            assertEquals("1. Read\n2. Fix", entry.copyText(), "its menu copies the plan");

            // More: the agent's own answers, in its own words.
            assertTrue(box.moreButton().isVisible());
            assertEquals(
                    List.of("Yes, and auto-accept edits", "Yes, and manually approve edits", "No, keep planning"),
                    box.moreButton().getItems().stream().map(MenuItem::getText).toList());

            // Implement: the plan stays on the card, which says what became of it.
            pastGrace();
            box.implementButton().fire();
            assertEquals("default", answered.get());
            assertNull(box.currentPlanCard());
            assertTrue(card.answered());
            assertEquals(tr("ade.planCard.implementing"), card.titleText());
            assertEquals("1. Read\n2. Fix", card.planText(), "the plan is still there to read");
            assertFalse(inside(box.implementButton(), card), "nothing left to press");
            assertSame(card, view.nodeFor(planEntry(view)));
        });

        // A view of the chat opened later shows the same card, answered.
        AdeTranscript late = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            AdePlanCard card = assertInstanceOf(AdePlanCard.class, late.nodeFor(planEntry(late)));
            assertTrue(card.answered());
            assertEquals(tr("ade.planCard.implementing"), card.titleText());
            assertEquals("1. Read\n2. Fix", card.planText());
            assertNull(late.turnCards().waiting());
        });
    }

    @Test
    void theAgentsOwnAnswerUnderMoreAnswersThePlan() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model, new AdeTurnCardsFxTest.Host());
        AtomicReference<String> answered = new AtomicReference<>("none");
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(AdePlanApprovalTest.planRequest(AdePlanApprovalTest.CLAUDE, "1."), answered::set);
            AdePlanCard card = box.currentPlanCard();
            assertNotNull(card);
            MenuItem keepPlanning = box.moreButton().getItems().getLast();
            keepPlanning.fire();
            assertEquals("none", answered.get(), "a stray press in the grace period counts for nothing");
            pastGrace();
            keepPlanning.fire();
            assertEquals("plan", answered.get());
            assertEquals(tr("ade.box.rejected"), card.titleText());
        });
    }

    @Test
    void aPlanModePlanWaitsOnACardUnderTheReplyAndANewViewStillOffersItsActions() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTurnCardsFxTest.Host host = planModeHost();
        AdeTranscript view = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            planModeTurn(model, "1. Read\n2. Fix");
            AdePlanCard card = assertInstanceOf(AdePlanCard.class, view.nodeFor(planEntry(view)));
            assertEquals("", card.planText(), "the plan is the reply just above: not shown twice");
            assertEquals("1. Read\n2. Fix", planEntry(view).copyText());
            assertTrue(model.planWaits());
        });

        // L3/T5: the chat is shown again (a new view): the plan still waits, with working buttons.
        AdeTranscript again = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = again.turnCards();
            assertInstanceOf(AdePlanApproval.InPlanMode.class, box.waiting());
            assertSame(box.currentPlanCard(), again.nodeFor(planEntry(again)));
            assertFalse(box.implementButton().isDisabled());
            pastGrace();
            box.approveOnlyButton().fire();
            assertEquals(List.of("mode default"), host.did);
            assertFalse(model.planWaits());
        });

        // The first view heard it too: its card is answered, its buttons gone.
        FxTestSupport.runOnFx(() -> {
            assertNull(view.turnCards().waiting());
            AdePlanCard card = assertInstanceOf(AdePlanCard.class, view.nodeFor(planEntry(view)));
            assertTrue(card.answered());
            assertEquals(tr("ade.box.approved"), card.titleText());
        });
    }

    /** T5: a plan rejected in one view does not wait again in the next one. */
    @Test
    void aRejectedPlanDoesNotComeBackInANewView() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTurnCardsFxTest.Host host = planModeHost();
        AdeTranscript view = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            planModeTurn(model, "1. Read");
            pastGrace();
            assertTrue(view.turnCards().reject(""));
        });
        AdeTranscript again = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            assertNull(again.turnCards().waiting(), "rejected: nothing waits");
            assertEquals(AdeTurnCards.State.DONE, again.turnCards().state());
            AdePlanCard card = assertInstanceOf(AdePlanCard.class, again.nodeFor(planEntry(again)));
            assertEquals(tr("ade.box.rejected"), card.titleText());
            assertTrue(again.turnCards().wrapUpText().endsWith(tr("ade.box.rejected")));
        });
    }

    /** T15: the focus was on a plan button that went away: it goes to the composer, not to nowhere. */
    @Test
    void theFocusGoesToTheComposerWhenThePlanButtonsGo() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTurnCardsFxTest.Host host = planModeHost();
        AdeTranscript view = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            planModeTurn(model, "1. Read");
            view.applyCss();
            view.layout();
            AdeTurnCards box = view.turnCards();
            box.approveOnlyButton().requestFocus();
            assertSame(box.approveOnlyButton(), view.getScene().getFocusOwner());
            pastGrace();
            box.approveOnlyButton().fire();
            assertEquals(1, host.composerFocused);
        });
        FxTestSupport.runOnFx(() -> {
            // Answered with the focus elsewhere: it stays where it was. The test's host takes no focus for the
            // composer, and the dock shows the same plan buttons again for the next plan (P3). The scene lets go of
            // a focus owner taken out of it only at its next pulse; with no pulse between the two blocks (a loaded
            // full run) the reused Approve only button still held the focus once docked again. So the focus is put
            // elsewhere here, as the composer would have taken it.
            view.requestFocus();
            assertNotSame(view.turnCards().approveOnlyButton(), view.getScene().getFocusOwner());
            planModeTurn(model, "1. Read");
            pastGrace();
            assertTrue(view.turnCards().reject(""));
            assertEquals(1, host.composerFocused);
        });
    }

    @Test
    void aLongPlanFoldsToItsFirstLinesUntilShownWhole() throws Exception {
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= AdePlanCard.FOLD_LINES + 5; i++) {
            text.append(i).append(". Step ").append(i).append('\n');
        }
        FxTestSupport.runOnFx(() -> {
            AdePlanCard card = new AdePlanCard(text.toString(), "Plan ready", null);
            assertFalse(card.wholeShown());
            card.showWhole();
            assertTrue(card.wholeShown());
            AdePlanCard small = new AdePlanCard("1. Read", "Plan ready", null);
            assertTrue(small.wholeShown());
            card.answered(null);
            assertEquals(tr("ade.planCard.unanswered"), card.titleText());
        });
        assertEquals(0, AdePlanCard.lines(""));
        assertEquals(3, AdePlanCard.lines("a\nb\nc"));
        assertEquals("a\nb", AdePlanCard.head("a\nb\nc", 2));
        assertEquals("a", AdePlanCard.head("a", 5));
        assertEquals(tr("ade.planCard.left"), AdePlanCard.outcomeText(TranscriptEvent.PlanOutcome.LEFT));
    }

    /** C26: a plan shown whole folds again, and a fold that cuts a code fence closes it. */
    @Test
    void aLongPlanShownWholeFoldsAgainAndItsCutClosesTheFenceItCuts() throws Exception {
        StringBuilder text = new StringBuilder("Change the parser:\n\n```java\n");
        for (int i = 1; i <= AdePlanCard.FOLD_LINES + 5; i++) {
            text.append("int x").append(i).append(" = ").append(i).append(";\n");
        }
        text.append("```\n");
        FxTestSupport.runOnFx(() -> {
            AdePlanCard card = new AdePlanCard(text.toString(), "Plan ready", null);
            AdeFoldedText folded = java.util.Objects.requireNonNull(card.folded());
            assertFalse(card.wholeShown());
            String shown = folded.shownText();
            assertTrue(shown.contains("int x10"), "no block ends in the second half: cut at line 20");
            assertEquals(2, shown.split("```", -1).length - 1, "and the fence it cut is closed: " + shown);
            card.showWhole();
            assertTrue(card.wholeShown());
            assertEquals(tr("ade.fold.plan.fold"), folded.toggle().getText());
            folded.toggle().fire();
            assertFalse(card.wholeShown(), "Fold the plan folds it again");
            assertEquals(
                    tr(
                            "ade.planCard.showWhole",
                            AdeFoldedText.lines(text.toString().strip())),
                    folded.toggle().getText());
        });
    }

    /** The composer left plan mode: the card says so, and its buttons go. */
    @Test
    void leavingPlanModeAnswersThePlanAsLeft() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model, planModeHost());
        FxTestSupport.runOnFx(() -> {
            long id = planModeTurn(model, "1. Read");
            AdePlanCard card = view.turnCards().currentPlanCard();
            assertNotNull(card);
            assertTrue(model.answerPlan(id, TranscriptEvent.PlanOutcome.LEFT));
            assertFalse(model.answerPlan(id, TranscriptEvent.PlanOutcome.IMPLEMENT), "the first answer wins");
            assertEquals(tr("ade.planCard.left"), card.titleText());
            assertNull(view.turnCards().waiting());
            AdePlanCard rebuilt = assertInstanceOf(
                    AdePlanCard.class, view.turnCards().planCard(id, "", true, TranscriptEvent.PlanOutcome.LEFT));
            assertNotSame(card, rebuilt);
            assertEquals(tr("ade.planCard.left"), rebuilt.titleText());
        });
    }

    /**
     * Reject run as a command in the same pulse the plan arrives in, before the decision dock that holds the actions is
     * shown: the comment field is not in the scene yet, and a requestFocus then is lost. It takes the focus once it is
     * shown (AdeCardCommandsFxTest's Reject timed out on this under load, 2026-12-10).
     */
    @Test
    void rejectRightAsThePlanArrivesFocusesTheCommentOnceTheCardIsShown() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model, new AdeTurnCardsFxTest.Host());
        FxTestSupport.runOnFx(() -> {
            // The dock is not in the scene yet, as before the composer takes it (AdeComposer.setDock).
            javafx.scene.layout.VBox root =
                    (javafx.scene.layout.VBox) view.getScene().getRoot();
            root.getChildren().remove(view.dock());
            model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(AdePlanApprovalTest.planRequest(AdePlanApprovalTest.CLAUDE, "1. Read"), id -> {});
            AdeTurnCards box = view.turnCards();
            assertNull(box.commentField().getScene(), "the dock is not shown yet");
            box.startReject();
            assertTrue(box.rejecting());
            root.getChildren().add(view.dock());
        });
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(
                                () -> view.turnCards().commentField().isFocused());
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the comment field takes the focus once its card is shown");
    }
}
