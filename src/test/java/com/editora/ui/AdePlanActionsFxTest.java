package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.layout.Region;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The end-of-transcript box's plan actions against a real ACP agent ({@link FakeAcpAgent}) in the ADE window: a plan
 * mode left by Implement, a Claude Code style plan request answered by Reject with a comment and by Implement, Open
 * plan, a comment written on the Plan pane reaching the agent, and the task list in the region cycle.
 */
@Tag("fx")
class AdePlanActionsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.windowManager.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private AdeSessions openAde(String scenario) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine(scenario));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.windowManager.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.windowManager.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        return FxTestSupport.callOnFx(sessions::shownId);
    }

    /** How far the box's clock runs ahead of the real one: moved on past the grace period before each action. */
    private static final java.util.concurrent.atomic.AtomicLong AHEAD = new java.util.concurrent.atomic.AtomicLong();

    /** The box of the chat shown, its grace period over: an action counts at once. */
    private static AdeTurnCards box(AdeSessions sessions) {
        AdeTranscript view = sessions.view();
        assertNotNull(view);
        AHEAD.addAndGet(2 * AgentCoordinator.PERMISSION_GRACE_NANOS);
        view.setPermissionClock(() -> System.nanoTime() + AHEAD.get());
        return view.turnCards();
    }

    private static void awaitState(AdeSessions sessions, AdeTurnCards.State state) throws InterruptedException {
        Await.until(
                () -> onFx(() -> sessions.view() != null
                        && sessions.view().turnCards().state() == state
                        && !sessions.view().busy()),
                "the box shows " + state);
    }

    private static String replies(TranscriptModel transcript) {
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : transcript.entries()) {
            if (e instanceof TranscriptEvent.AgentText text) {
                out.append(text.text());
            }
        }
        return out.toString();
    }

    private static boolean prompted(TranscriptModel transcript, String text) {
        return transcript.entries().stream()
                .anyMatch(e ->
                        e instanceof TranscriptEvent.UserPrompt p && p.text().equals(text));
    }

    @Test
    void implementLeavesThePlanModeAndAsksTheAgentToCarryThePlanOut() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = startChat(sessions, "Plan a fix #plan");
        awaitState(sessions, AdeTurnCards.State.PLAN);
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = box(sessions);
            assertEquals(tr("ade.box.planReady.tasks", 2), box.titleText());
            assertInstanceOf(AdePlanApproval.InPlanMode.class, box.waiting());
            box.implementButton().fire();
        });
        String implement = "MODE[code] PROMPT[[" + tr("ade.plan.implementPrompt") + "]]";
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains(implement)),
                "the agent switched to Code, then got the prompt to implement the plan");
        awaitState(sessions, AdeTurnCards.State.DONE);
    }

    /**
     * Review round 2, A3: a turn in plan mode whose agent crashes showed "Plan ready", and Implement then did
     * nothing, silently. It shows Failed with no plan waiting, the ended agent's modes are forgotten, and a mode
     * switch with no agent says why it did nothing.
     */
    @Test
    void aCrashedTurnInPlanModeIsFailedAndAModeSwitchSaysTheAgentIsNotRunning() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = startChat(sessions, "Plan a fix #die");
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().entries().stream()
                        .anyMatch(e -> e instanceof TranscriptEvent.Failure)),
                "the turn failed as the agent died");
        awaitState(sessions, AdeTurnCards.State.DONE);
        AgentSession session = FxTestSupport.callOnFx(() -> sessions.chat(id).session);
        assertNotNull(session);
        Await.until(() -> onFx(() -> session.modes().isEmpty()), "the ended agent's modes are forgotten");
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = box(sessions);
            assertNull(box.waiting(), "no plan waits on a failed turn");
            assertTrue(box.wrapUpText().contains(tr("ade.box.failed")), box.wrapUpText());
            assertNull(session.modeId());

            boolean[] ran = {false};
            session.setMode(new AcpJson.ModeInfo("code", "Code", ""), () -> ran[0] = true);
            assertFalse(ran[0], "nothing to switch");
            assertEquals(tr("agent.mode.noSession"), fx.windowManager.ade().echoText());
        });
    }

    @Test
    void aPlanRequestIsRejectedWithACommentThenImplemented() throws Exception {
        AdeSessions sessions = openAde("ok");
        String id = startChat(sessions, "Plan it #planask");
        Await.until(
                () -> onFx(() ->
                        sessions.view() != null && sessions.view().turnCards().state() == AdeTurnCards.State.PLAN),
                "the plan request waits in the box");
        FxTestSupport.runOnFx(() -> {
            AdeTurnCards box = box(sessions);
            assertInstanceOf(AdePlanApproval.Asked.class, box.waiting());

            // Open plan: the Plan pane shows the plan the agent sent as text.
            box.openPlanButton().fire();
            assertEquals("plan", fx.windowManager.ade().paneShown());
            AdePlanPane pane =
                    assertInstanceOf(AdePlanPane.class, sessions.sidePanes().pane("plan"));
            assertEquals("1. Read the code\n2. Fix the bug", pane.waitingPlan());

            box.rejectButton().fire();
            box.commentField().setText("Write the test first");
            box.commentField().fireEvent(new ActionEvent());
        });
        String revise = tr("ade.plan.rejectPrompt", "Write the test first");
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains("\"optionId\":\"plan\"")
                        && prompted(sessions.chat(id).transcript(), revise)),
                "'keep planning' answered, then the comment sent as the turn ended");
        awaitState(sessions, AdeTurnCards.State.DONE);
        FxTestSupport.runOnFx(() -> {
            AdePlanPane pane = (AdePlanPane) sessions.sidePanes().pane("plan");
            assertEquals("", pane.waitingPlan(), "nothing waits any more");
        });

        FxTestSupport.runOnFx(() -> sessions.send("Plan it again #planask"));
        Await.until(
                () -> onFx(() -> sessions.view().turnCards().state() == AdeTurnCards.State.PLAN),
                "the second plan request waits");
        FxTestSupport.runOnFx(() -> box(sessions).implementButton().fire());
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains("\"optionId\":\"default\"")),
                "allowed once: the agent goes on, its edits still asking");
        awaitState(sessions, AdeTurnCards.State.DONE);
        FxTestSupport.runOnFx(
                () -> assertEquals("default", sessions.chat(id).session.modeId()));
    }

    @Test
    void aCommentOnThePlanPaneReachesTheAgentAsAPrompt() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = startChat(sessions, "Plan a fix #plan");
        awaitState(sessions, AdeTurnCards.State.PLAN);
        FxTestSupport.runOnFx(() -> {
            fx.windowManager.ade().registry().run("tool.adePlan");
            AdePlanPane pane =
                    assertInstanceOf(AdePlanPane.class, sessions.sidePanes().pane("plan"));
            assertEquals(2, pane.plan().size());
            assertTrue(pane.sendButton().isDisabled(), "nothing written yet");
            pane.list().getSelectionModel().select(1);
            pane.commentArea().setText("Use JUnit 5");
            pane.sendButton().fire();
            assertEquals(tr("ade.planPane.comment.sent"), pane.commentStatus());
            assertEquals("", pane.commentArea().getText());
        });
        String sent =
                tr("ade.plan.commentPrompt.task", "Fix the bug", "Use JUnit 5").replace("\n", "⏎");
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains("PROMPT[[" + sent + "]]")),
                "the agent got the comment, about the task selected");
    }

    @Test
    void aPromptHeldForTheTurnsEndWaitsForATurnThatStartsBeforeItGoes() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = startChat(sessions, "Plan a fix #plan");
        awaitState(sessions, AdeTurnCards.State.PLAN);
        FxTestSupport.runOnFx(() -> {
            AdeSessions.Chat chat = sessions.chat(id);
            TranscriptModel model = chat.transcript();
            model.add(new TranscriptEvent.Busy(true));
            sessions.sendAfterTurn(chat, "Held for later");
            // The turn ends and the next starts before the held prompt's runLater: it must not go mid-turn.
            model.add(new TranscriptEvent.Busy(false));
            model.add(new TranscriptEvent.Busy(true));
        });
        FxTestSupport.runOnFx(() -> {}); // the held prompt's runLater has run
        FxTestSupport.runOnFx(() -> assertFalse(
                prompted(sessions.chat(id).transcript(), "Held for later"), "never a second prompt while a turn runs"));
        FxTestSupport.runOnFx(() -> sessions.chat(id).transcript().add(new TranscriptEvent.Busy(false)));
        Await.until(
                () -> onFx(() -> prompted(sessions.chat(id).transcript(), "Held for later")),
                "the held prompt went once that turn ended too");
    }

    @Test
    void theRegionCycleReachesTheTaskListBetweenTheTranscriptAndTheSidePane() throws Exception {
        AdeSessions sessions = openAde("plan");
        startChat(sessions, "Plan a fix #plan");
        awaitState(sessions, AdeTurnCards.State.PLAN);
        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.windowManager.ade();
            AdeTurnCards cards = sessions.view().turnCards();
            Region box = cards.taskCard();
            sessions.list().focusList();
            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(
                    inside(sessions.view(), focusOwner()) && !inside(box, focusOwner()),
                    "the transcript first, never the task list pinned inside it: " + focusOwner());
            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(box, focusOwner()), "then the task list: " + focusOwner());
            assertEquals(cards.toggle(), focusOwner(), "its head, named by its state");
            ade.registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(sessions.sidePanes().view(), focusOwner()), "then the side pane: " + focusOwner());
            ade.registry().run(AdeController.PREVIOUS_REGION);
            assertTrue(inside(box, focusOwner()), "and back: " + focusOwner());
        });
    }

    private @Nullable Node focusOwner() {
        return fx.windowManager.ade().stage().getScene().getFocusOwner();
    }

    private static boolean inside(Region region, @Nullable Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == region) {
                return true;
            }
        }
        return false;
    }
}
