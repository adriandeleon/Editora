package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The turn's task list and wrap-up card (docs/ade-transcript.md): where each shows, their states as a turn runs and
 * ends, the live plan, the plan actions for an agent that asks in a permission request and for one with a plan mode,
 * the recap's hook, and that they do no work per event while folded or hidden.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeTurnCardsFxTest {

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

    /** What the plan actions did, in order. */
    static final class Host implements AdeTurnCards.PlanHost {
        final List<String> did = new ArrayList<>();
        List<AcpJson.ModeInfo> modes = List.of();

        @Nullable
        String mode;

        @Override
        public List<AcpJson.ModeInfo> modes() {
            return modes;
        }

        @Override
        public @Nullable String modeId() {
            return mode;
        }

        @Override
        public void switchMode(AcpJson.ModeInfo to, Runnable then) {
            did.add("mode " + to.id());
            mode = to.id();
            then.run();
        }

        @Override
        public void sendAfterTurn(String prompt) {
            did.add("send " + prompt);
        }

        @Override
        public void stopTurn() {
            did.add("stop");
        }

        @Override
        public void openPlan() {
            did.add("open plan");
        }

        int composerFocused;

        @Override
        public void focusComposer() {
            composerFocused++;
        }
    }

    private AdeTranscript shown(TranscriptModel model, Host host) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setPermissionClock(clock::get);
            t.setPlanHost(host);
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    private static List<AcpJson.PlanEntry> plan(String... statuses) {
        List<AcpJson.PlanEntry> out = new ArrayList<>();
        for (int i = 0; i < statuses.length; i++) {
            out.add(new AcpJson.PlanEntry("Task " + (i + 1), statuses[i]));
        }
        return out;
    }

    private void pastGrace() {
        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
    }

    @Test
    void itShowsTheLivePlanWhileTheTurnRunsThenFoldsToTheRecap() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model, new Host());
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            assertEquals(AdeTurnCards.State.HIDDEN, box.state(), "no turn yet");
            assertFalse(box.taskCard().isVisible());
            assertFalse(box.wrapUpShown());

            model.add(new TranscriptEvent.UserPrompt("Fix the build", null, false));
            model.add(new TranscriptEvent.Busy(true));
            assertEquals(AdeTurnCards.State.HIDDEN, box.state(), "working with no plan: the working row says it");

            model.add(new TranscriptEvent.Plan(plan("in_progress", "pending", "pending")));
            assertEquals(AdeTurnCards.State.WORKING, box.state());
            assertTrue(box.taskCard().isVisible() && box.open());
            assertFalse(box.wrapUpShown(), "no wrap-up while the turn works");
            assertEquals(tr("ade.plan.title", 0, 3), box.titleText());
            assertEquals(List.of("◐ Task 1", "☐ Task 2", "☐ Task 3"), box.rowTexts());

            // Live: each plan the agent sends replaces the rows.
            model.add(new TranscriptEvent.Plan(plan("completed", "in_progress", "pending")));
            assertEquals(tr("ade.plan.title", 1, 3), box.titleText());
            assertEquals(List.of("☑ Task 1", "◐ Task 2", "☐ Task 3"), box.rowTexts());

            // Its head folds and opens it, by keyboard as by mouse.
            box.toggle().fire();
            assertFalse(box.open());
            box.toggle().fire();
            assertTrue(box.open());

            model.add(new TranscriptEvent.Busy(false));
            assertEquals(AdeTurnCards.State.DONE, box.state());
            assertFalse(box.open(), "done: the task list folds to its line");
            assertTrue(box.taskCard().isVisible(), "and stays pinned");
            assertEquals(tr("ade.plan.title", 1, 3), box.titleText());
            assertTrue(box.wrapUpShown() && view.wrapUpLast(), "the wrap-up card ends the transcript");
            assertEquals(tr("ade.box.done") + " · " + tr("ade.box.tasks", 1, 3), box.wrapUpText());
            assertTrue(box.askButtons().isEmpty(), "no files changed: nothing to ask");
            assertNull(box.questionText());

            // A new prompt starts over: the last turn's plan and recap go.
            model.add(new TranscriptEvent.UserPrompt("Again", null, false));
            model.add(new TranscriptEvent.Busy(true));
            assertEquals(AdeTurnCards.State.HIDDEN, box.state());
            assertFalse(box.taskCard().isVisible() || box.wrapUpShown() || view.wrapUpLast());
            model.add(new TranscriptEvent.Failure("Rate limited", null));
            model.add(new TranscriptEvent.Busy(false));
            assertEquals(AdeTurnCards.State.DONE, box.state());
            assertEquals(tr("ade.box.failed"), box.wrapUpText());
            assertFalse(box.taskCard().isVisible(), "no plan: no task list");

            model.clear();
            assertEquals(AdeTurnCards.State.HIDDEN, box.state(), "a cleared chat has no recap");
        });
    }

    @Test
    void theRecapCarriesTheTurnsFilesAndAtMostOneQuestionAndTwoButtons() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model, new Host());
        AtomicInteger reviewed = new AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            model.add(new TranscriptEvent.UserPrompt("Fix it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.Busy(false));
            long id = model.turnSummary(
                    2, new TranscriptEvent.TurnActions(() -> {}, reviewed::incrementAndGet, () -> {}, () -> {}));
            assertEquals(tr("ade.box.done") + " · " + tr("agent.summary.files", 2), box.wrapUpText());
            List<Button> buttons = box.askButtons();
            assertEquals(
                    List.of(tr("agent.summary.review"), tr("agent.summary.undo")),
                    buttons.stream().map(Button::getText).toList());
            assertTrue(buttons.getFirst().getStyleClass().contains("accent"), "the first button is the main one");
            buttons.getFirst().fire();
            assertEquals(1, reviewed.get());

            int asks = box.asks();
            model.turnFiles(
                    id,
                    List.of(
                            new TranscriptEvent.FileChange(Path.of("A.java"), false, 3, 1),
                            new TranscriptEvent.FileChange(Path.of("B.java"), true, 9, 0)));
            assertEquals(asks + 1, box.asks(), "the recap changed (its counts): asked once more");
            model.add(new TranscriptEvent.AgentText("late text"));
            assertEquals(asks + 1, box.asks(), "a reply chunk asks nothing");
            assertFalse(box.filesOpen());
            box.wrapUpToggle().fire();
            assertTrue(box.filesOpen(), "the files fold under the recap");

            // M5's hook: a question and two buttons.
            AtomicReference<AdeTurnCards.Recap> seen = new AtomicReference<>();
            box.setAsker(recap -> {
                seen.set(recap);
                return new AdeTurnCards.Ask("Run the tests?", List.of(new AdeTurnCards.Action("Run", () -> {})));
            });
            assertEquals("Run the tests?", box.questionText());
            assertEquals(1, box.askButtons().size());
            assertEquals(12, seen.get().added());
            assertEquals(1, seen.get().removed());
            assertEquals(2, seen.get().files());
        });
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdeTurnCards.Ask(
                        null,
                        List.of(
                                new AdeTurnCards.Action("a", () -> {}),
                                new AdeTurnCards.Action("b", () -> {}),
                                new AdeTurnCards.Action("c", () -> {}))),
                "a recap offers at most two buttons");
    }

    @Test
    void foldedOrHiddenItBuildsNoRowsPerPlanAndNothingForReplyChunks() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model, new Host());
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            model.add(new TranscriptEvent.UserPrompt("Go", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.Plan(plan("in_progress", "pending")));
            int open = box.rowBuilds();
            assertEquals(1, open);

            box.toggle().fire(); // folded by the user
            for (int i = 0; i < 50; i++) {
                model.add(new TranscriptEvent.Plan(plan(i % 2 == 0 ? "completed" : "in_progress", "pending")));
                model.add(new TranscriptEvent.AgentText("chunk " + i));
            }
            assertEquals(open, box.rowBuilds(), "folded: a plan updates the head line only");
            assertEquals(tr("ade.plan.title", 0, 2), box.titleText());
            box.toggle().fire();
            assertEquals(open + 1, box.rowBuilds(), "opened: the rows are built once, for the latest plan");
            assertEquals(List.of("◐ Task 1", "☐ Task 2"), box.rowTexts());

            int asks = box.asks();
            for (int i = 0; i < 50; i++) {
                model.add(new TranscriptEvent.AgentText("more " + i));
                model.add(new TranscriptEvent.Thought("hmm " + i));
            }
            assertEquals(open + 1, box.rowBuilds(), "reply and thought chunks never reach the box");
            assertEquals(asks, box.asks());

            // Done, folded to its line: the last plans of a turn build nothing either.
            model.add(new TranscriptEvent.Busy(false));
            int done = box.rowBuilds();
            model.add(new TranscriptEvent.Plan(plan("completed", "completed")));
            assertEquals(done, box.rowBuilds());
            assertEquals(tr("ade.box.done") + " · " + tr("ade.box.tasks", 2, 2), box.wrapUpText());

            // Hidden (a new turn, no plan yet): nothing is worked out at all.
            model.add(new TranscriptEvent.UserPrompt("Next", null, false));
            model.add(new TranscriptEvent.Busy(true));
            String before = box.titleText();
            model.add(new TranscriptEvent.AgentText("x"));
            assertEquals(AdeTurnCards.State.HIDDEN, box.state());
            assertEquals(before, box.titleText());
            assertEquals(done, box.rowBuilds());
        });
    }

    @Test
    void aPlanAskedForInAPermissionRequestIsAnsweredFromTheBox() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Host host = new Host();
        AdeTranscript view = shown(model, host);
        AtomicReference<String> answered = new AtomicReference<>("none");
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(
                    AdePlanApprovalTest.planRequest(AdePlanApprovalTest.CLAUDE, "1. Read\n2. Fix"), answered::set);
            assertEquals(AdeTurnCards.State.PLAN, box.state());
            assertInstanceOf(AdePlanApproval.Asked.class, box.waiting());
            assertEquals(tr("ade.box.planReady"), box.planTitleText());
            assertFalse(box.implementButton().isDisabled());

            assertFalse(box.implement(), "a stray click in the grace period counts for nothing");
            assertEquals("none", answered.get());
            pastGrace();
            box.openPlanButton().fire();
            assertEquals(List.of("open plan"), host.did);

            box.implementButton().fire();
            assertEquals("default", answered.get(), "allow once: edits still ask as the user set up");
            assertNull(box.waiting());
            assertEquals(AdeTurnCards.State.HIDDEN, box.state(), "the agent works on, with no plan sent yet");
            assertFalse(view.permissionPending(), "the card in the transcript is settled too");
        });

        // Approve only: the same answer, and the turn is stopped so the work does not start.
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            host.did.clear();
            model.askPermission(AdePlanApprovalTest.planRequest(AdePlanApprovalTest.CLAUDE, "1. Read"), answered::set);
            pastGrace();
            box.approveOnlyButton().fire();
            assertEquals("default", answered.get());
            assertEquals(List.of("stop"), host.did);
            model.add(new TranscriptEvent.Busy(false));
            assertEquals(tr("ade.box.done") + " · " + tr("ade.box.approved"), box.wrapUpText());
        });

        // Reject, with a comment: "keep planning", and the comment goes once the turn ends.
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            host.did.clear();
            model.add(new TranscriptEvent.UserPrompt("Plan again", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.askPermission(AdePlanApprovalTest.planRequest(AdePlanApprovalTest.CLAUDE, "1. Read"), answered::set);
            pastGrace();
            box.rejectButton().fire();
            assertTrue(box.rejecting() && box.commentField().isVisible(), "Reject asks for an optional comment");
            box.commentField().setText("Add a test first");
            box.commentField().fireEvent(new javafx.event.ActionEvent()); // Enter
            assertEquals("plan", answered.get());
            assertEquals(List.of("send " + tr("ade.plan.rejectPrompt", "Add a test first")), host.did);
            assertNull(box.waiting());
        });

        // Answered on the card in the transcript instead: the box stops waiting too.
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            model.askPermission(AdePlanApprovalTest.planRequest(AdePlanApprovalTest.CLAUDE, "1."), answered::set);
            assertEquals(AdeTurnCards.State.PLAN, box.state());
            pastGrace();
            assertTrue(view.answerPermission("allow_always"));
            assertEquals("acceptEdits", answered.get());
            assertNull(box.waiting());
        });
    }

    @Test
    void aTurnEndedInPlanModeWaitsAndItsActionsSwitchModeAndPrompt() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Host host = new Host();
        host.modes = List.of(
                new AcpJson.ModeInfo("default", "Default", ""),
                new AcpJson.ModeInfo("plan", "Plan", ""),
                new AcpJson.ModeInfo("bypassPermissions", "Bypass", ""));
        host.mode = "plan";
        AdeTranscript view = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            // Implement: the implementing mode, then "Implement the plan."
            planTurn(model, host);
            assertEquals(AdeTurnCards.State.PLAN, box.state());
            assertEquals(tr("ade.box.planReady.tasks", 2), box.planTitleText());
            assertTrue(box.open(), "the plan's tasks show while it waits");
            assertFalse(box.wrapUpShown(), "a plan that waits is the task list's, not a wrap-up");
            pastGrace();
            assertTrue(box.implement());
            assertEquals(List.of("mode default", "send " + tr("ade.plan.implementPrompt")), host.did);
            assertNull(box.waiting());

            // Approve only: the mode, nothing sent.
            host.did.clear();
            host.mode = "plan";
            planTurn(model, host);
            pastGrace();
            box.approveOnlyButton().fire();
            assertEquals(List.of("mode default"), host.did);
            assertEquals(AdeTurnCards.State.DONE, box.state());
            assertTrue(box.wrapUpText().endsWith(tr("ade.box.approved")), box.wrapUpText());

            // Reject with no comment: the plan mode stays, nothing is sent.
            host.did.clear();
            host.mode = "plan";
            planTurn(model, host);
            pastGrace();
            assertTrue(box.reject("  "));
            assertEquals(List.of(), host.did);
            assertTrue(box.wrapUpText().endsWith(tr("ade.box.rejected")), box.wrapUpText());

            // The user leaves plan mode by the composer: the session says so, and the plan no longer waits.
            planTurn(model, host);
            assertEquals(AdeTurnCards.State.PLAN, box.state());
            host.mode = "default";
            model.add(new TranscriptEvent.ModeLabel("Default"));
            model.answerPlan(model.waitingPlan(), TranscriptEvent.PlanOutcome.LEFT);
            assertEquals(AdeTurnCards.State.DONE, box.state());

            // A failed turn in plan mode has no plan to approve.
            host.mode = "plan";
            model.add(new TranscriptEvent.UserPrompt("Plan", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.Failure("boom", null));
            model.add(new TranscriptEvent.Busy(false));
            endInPlanMode(model, host);
            assertEquals(AdeTurnCards.State.DONE, box.state());
            assertFalse(model.planWaits(), "a failed turn leaves no plan waiting, so its agent can be released");

            // Live, the turn's end comes before its failure (review round 2, A3): the plan wait it started is
            // dropped, and the box says Failed, not Plan ready with an Implement that cannot work.
            model.add(new TranscriptEvent.UserPrompt("Plan", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.Busy(false));
            endInPlanMode(model, host);
            model.add(new TranscriptEvent.Failure("boom", null));
            assertFalse(model.planWaits());
            assertEquals(AdeTurnCards.State.DONE, box.state());
            assertNull(box.waiting());
            assertTrue(box.wrapUpText().contains(tr("ade.box.failed")), box.wrapUpText());
            assertNull(box.currentPlanCard(), "no plan waits: no Implement that cannot work");
        });
    }

    @Test
    void anAgentWithNoModeToImplementInOffersOnlyRejectAndOpenPlan() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Host host = new Host();
        host.modes = List.of(new AcpJson.ModeInfo("plan", "Plan", ""), new AcpJson.ModeInfo("yolo", "YOLO", ""));
        host.mode = "plan";
        AdeTranscript view = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            planTurn(model, host);
            assertEquals(AdeTurnCards.State.PLAN, box.state());
            assertTrue(box.implementButton().isDisabled());
            assertTrue(box.approveOnlyButton().isDisabled());
            assertEquals(tr("ade.box.noImplementMode"), box.implementButton().getAccessibleHelp());
            assertFalse(box.rejectButton().isDisabled());
            pastGrace();
            assertFalse(box.implement());
            assertEquals(List.of(), host.did, "never a mode that acts without asking");
        });
    }

    @Test
    void anAgentWithNeitherAPlanModeNorAPlanRequestGoesStraightToTheRecap() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Host host = new Host();
        host.modes = List.of(new AcpJson.ModeInfo("ask", "Ask", ""), new AcpJson.ModeInfo("code", "Code", ""));
        host.mode = "ask";
        AdeTranscript view = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            planTurn(model, host);
            assertEquals(AdeTurnCards.State.DONE, view.turnCards().state());
            assertNull(view.turnCards().waiting());
        });
    }

    @Test
    void itsButtonsAreNamedAndReachable() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Host host = new Host();
        host.modes = List.of(new AcpJson.ModeInfo("code", "Code", ""), new AcpJson.ModeInfo("plan", "Plan", ""));
        host.mode = "plan";
        AdeTranscript view = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            planTurn(model, host);
            assertEquals(tr("ade.tasks.name"), box.taskCard().getAccessibleText());
            assertEquals(tr("ade.wrapUp.name"), box.wrapUp().getAccessibleText());
            assertTrue(box.toggle().isFocusTraversable());
            assertEquals(box.titleText(), box.toggle().getAccessibleText());
            assertEquals(tr("ade.box.fold"), box.toggle().getAccessibleHelp());
            for (Button b :
                    List.of(box.implementButton(), box.approveOnlyButton(), box.rejectButton(), box.openPlanButton())) {
                assertTrue(b.isFocusTraversable() && b.isVisible(), b.getText());
                assertFalse(b.getText().isBlank());
            }
            assertEquals(tr("ade.plan.rejectComment"), box.commentField().getAccessibleText());
        });
    }

    /** ADE full review 2026-12-10, T10: a wrap-up with no files to fold is text, not a Tab stop that does nothing. */
    @Test
    void aWrapUpWithNoFilesIsNotATabStop() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model, new Host());
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            model.add(new TranscriptEvent.UserPrompt("Explain it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.Busy(false));
            assertTrue(box.wrapUpShown());
            assertFalse(box.wrapUpToggle().isFocusTraversable(), "nothing to fold");
            assertEquals(javafx.scene.AccessibleRole.TEXT, box.wrapUpToggle().getAccessibleRole());

            model.add(new TranscriptEvent.UserPrompt("Fix it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.Busy(false));
            long id = model.turnSummary(1, new TranscriptEvent.TurnActions(() -> {}, () -> {}, () -> {}, () -> {}));
            model.turnFiles(id, List.of(new TranscriptEvent.FileChange(Path.of("Main.java"), false, 3, 1)));
            assertTrue(box.wrapUpToggle().isFocusTraversable(), "its files fold");
            assertEquals(javafx.scene.AccessibleRole.BUTTON, box.wrapUpToggle().getAccessibleRole());
        });
    }

    @Test
    void theTaskListIsPinnedOverTheTranscriptAndTheWrapUpCardEndsIt() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model, new Host());
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = view.turnCards();
            assertEquals(box.taskCard(), view.getChildren().getFirst(), "pinned over the scrolling list");

            model.add(new TranscriptEvent.UserPrompt("Fix it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.Plan(plan("completed", "in_progress")));
            model.add(new TranscriptEvent.AgentText("Done."));
            model.add(new TranscriptEvent.Busy(false));
            assertTrue(view.wrapUpLast(), "the turn ended: its wrap-up card is the last entry");

            // What the turn says after its end (the files it changed, a line) goes above the card.
            model.turnSummary(1, new TranscriptEvent.TurnActions(() -> {}, () -> {}, () -> {}, () -> {}));
            model.add(new TranscriptEvent.Line("note"));
            assertTrue(view.wrapUpLast(), "still last");
            assertEquals(
                    tr("ade.box.done") + " · " + tr("ade.box.tasks", 1, 2) + " · " + tr("agent.summary.files", 1),
                    box.wrapUpText());

            // The next turn takes it away; the turn's line of history stays.
            model.add(new TranscriptEvent.UserPrompt("Again", null, false));
            model.add(new TranscriptEvent.Busy(true));
            assertFalse(view.wrapUpLast());
            assertEquals(
                    1,
                    view.entries().stream()
                            .filter(e -> e instanceof AdeTranscriptEntry.Summary)
                            .count());
            assertFalse(box.wrapUpShown());
            assertFalse(box.taskCard().isVisible(), "a new turn starts with no plan");
        });

        // A view attached after the turn ended (a replay) ends with the card too.
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.Busy(false));
        });
        AdeTranscript late = shown(model, new Host());
        FxTestSupport.runOnFx(() -> {
            assertTrue(late.turnCards().wrapUpShown());
            assertTrue(late.wrapUpLast());
            model.clear();
            assertFalse(late.wrapUpLast(), "a cleared chat has no wrap-up");
        });
    }

    /** A turn in plan mode that sent a two-task plan and ended. */
    private static void planTurn(TranscriptModel model, Host host) {
        model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
        model.add(new TranscriptEvent.Busy(true));
        model.add(new TranscriptEvent.Plan(plan("pending", "pending")));
        model.add(new TranscriptEvent.AgentText("1. Read\n2. Fix"));
        model.add(new TranscriptEvent.Busy(false));
        endInPlanMode(model, host);
    }

    /** What the session does as a turn ends ({@code AgentSession.planWaitAfterTurn}): a plan mode leaves a plan. */
    private static void endInPlanMode(TranscriptModel model, Host host) {
        AcpJson.ModeInfo planMode = AdePlanApproval.planMode(host.modes, host.mode);
        if (planMode != null) {
            String reply = model.lastReply();
            model.planWait(planMode, AdePlanApproval.implementMode(host.modes), reply == null ? "" : reply);
        }
    }
}
