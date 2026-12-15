package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A plan the agent writes in Markdown ({@code plan_update}, unstable in ACP v1; docs/ade-transcript.md, "Plans an
 * agent writes"): one card in the ADE transcript and one message in the AI Agent panel, each rewritten in place as the
 * agent rewrites the plan, and the Plan pane's plan; a plan the agent takes back says so. Against a real ACP agent
 * ({@link FakeAcpAgent}), the plan comes as a plan, not as the agent's reply.
 */
@Tag("fx")
class AgentPlanTextFxTest {

    private static final String FIRST = "# Fix\n\n1. Read";
    private static final String WHOLE = "# Fix\n\n1. Read\n2. Fix the bug";

    @TempDir
    Path dir;

    private final List<Stage> stages = new ArrayList<>();
    private @Nullable FxWindowFixture fx;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
        FxWindowFixture f = fx;
        if (f != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = f.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            f.dispose();
        }
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** The written-plan cards {@code view} shows. FX thread. */
    private static List<AdePlanCard> writtenCards(AdeTranscript view) {
        return view.lookupAll(".ade-plan-written").stream()
                .map(n -> (AdePlanCard) n)
                .toList();
    }

    @Test
    void aWrittenPlanIsOneCardRewrittenInPlaceInEachViewAndThePlanPaneShowsIt() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdePlanPane pane = FxTestSupport.callOnFx(() -> {
            AdePlanPane p = new AdePlanPane();
            p.follow(model);
            return p;
        });
        AgentPanel panel = FxTestSupport.callOnFx(() -> {
            AgentPanel p = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
            model.attach(new AgentPanelView(p, model));
            return p;
        });
        AdeTranscript ade = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            model.add(new TranscriptEvent.UserPrompt("Plan the fix", null, false));
            model.add(new TranscriptEvent.PlanText("p1", FIRST));
            return t;
        });
        FxTestSupport.awaitFxCondition(() -> writtenCards(ade).size() == 1, "the plan's card");
        FxTestSupport.runOnFx(() -> {
            AdePlanCard card = writtenCards(ade).getFirst();
            assertEquals(FIRST, card.planText());
            assertEquals(tr("ade.planCard.written"), card.titleText());
            assertFalse(card.getStyleClass().contains("ade-plan-needs-you"), "nothing to approve: not amber");
            assertEquals(FIRST, pane.waitingPlan());
            assertEquals(tr("ade.planCard.written"), pane.waitingHeadText());

            model.add(new TranscriptEvent.AgentText("Planned."));
            model.add(new TranscriptEvent.PlanText("p1", WHOLE));
            assertEquals(1, writtenCards(ade).size(), "rewritten in place, not a card more");
            assertEquals(WHOLE, writtenCards(ade).getFirst().planText());
            assertEquals(WHOLE, pane.waitingPlan());
            assertEquals(WHOLE, panel.planTextShown("p1"));
            assertEquals(
                    1,
                    ade.shownEntries().stream()
                            .filter(e -> e instanceof AdeTranscriptEntry.PlanText)
                            .count());

            // A new prompt keeps the plan the agent wrote: it is the plan until the agent rewrites or takes it back.
            model.add(new TranscriptEvent.UserPrompt("Go on", null, false));
            assertEquals(WHOLE, pane.waitingPlan());

            model.add(new TranscriptEvent.PlanRemoved("p1"));
            assertEquals("", pane.waitingPlan(), "taken back: the pane shows it no more");
            assertEquals(
                    tr("ade.planCard.removed"), writtenCards(ade).getFirst().titleText());
            assertEquals(WHOLE, writtenCards(ade).getFirst().planText(), "its text stays to be read");
        });

        // A pane that follows the chat later is told the same: the plan was taken back.
        FxTestSupport.runOnFx(() -> {
            AdePlanPane late = new AdePlanPane();
            late.follow(model);
            assertEquals("", late.waitingPlan());
            model.add(new TranscriptEvent.PlanText("p2", "# Next"));
            assertEquals("# Next", late.waitingPlan());
            model.clear();
            assertEquals("", late.waitingPlan());
        });
    }

    @Test
    void anAgentSendsItsPlanAsAPlanAndTakesItBack() throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
        FxWindowFixture f = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        fx = f;
        FxTestSupport.runOnFx(() -> f.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> f.ade() != null
                        && f.ade().isBuilt()
                        && f.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) f.ade().content());
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "#planwrite"));
            f.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains("Planned.")
                        && !sessions.view().busy()),
                "the agent planned");
        FxTestSupport.runOnFx(() -> {
            TranscriptModel transcript = sessions.chat(id).transcript();
            assertFalse(replies(transcript).contains("PLAN-AS-REPLY"), "Editora offered plans: not sent as the reply");
            List<TranscriptEvent> plans = transcript.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.PlanText)
                    .toList();
            assertEquals(List.of(new TranscriptEvent.PlanText("p1", WHOLE)), plans, "one plan, as last written");
            fx.ade().registry().run(AdeWindow.paneCommand("plan"));
            AdePlanPane pane =
                    assertInstanceOf(AdePlanPane.class, sessions.sidePanes().pane("plan"));
            assertEquals(WHOLE, pane.waitingPlan());
            assertEquals(
                    List.of(
                            new AcpJson.PlanEntry("Read", "completed", "high"),
                            new AcpJson.PlanEntry("Fix the bug", "pending", "high")),
                    pane.plan(),
                    "the items plan is the task list");
            sessions.send("#planremove");
        });
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains("Removed.")
                        && !sessions.view().busy()),
                "the agent took its plans back");
        FxTestSupport.runOnFx(() -> {
            AdePlanPane pane = (AdePlanPane) sessions.sidePanes().pane("plan");
            assertEquals("", pane.waitingPlan());
            assertTrue(pane.plan().isEmpty(), "the task list it took back goes");
        });
    }

    /** The written-plan cards {@code view} shows, leaving out any hidden. FX thread. */
    private static List<AdePlanCard> shownWrittenCards(AdeTranscript view) {
        return writtenCards(view).stream().filter(c -> c.isVisible()).toList();
    }

    /** The plan approval cards {@code view} shows: amber, the plan on them. FX thread. */
    private static List<AdePlanCard> approvalCards(AdeTranscript view) {
        return view.lookupAll(".ade-plan-card").stream()
                .map(n -> (AdePlanCard) n)
                .filter(c -> !c.getStyleClass().contains("ade-plan-written") && c.isVisible())
                .toList();
    }

    @Test
    void aWrittenPlanWhoseApprovalIsAskedShowsOnceInEachViewOnItsApprovalCard() throws Exception {
        String plan = FakeAcpAgent.ASKED_PLAN;
        TranscriptModel model = new TranscriptModel();
        AgentPanel panel = FxTestSupport.callOnFx(() -> {
            AgentPanel p = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
            model.attach(new AgentPanelView(p, model));
            return p;
        });
        AdeTranscript ade = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
            model.add(new TranscriptEvent.PlanText("p1", plan)); // Codex: written first
            return t;
        });
        FxTestSupport.awaitFxCondition(() -> shownWrittenCards(ade).size() == 1, "the plan as written");
        FxTestSupport.runOnFx(() -> {
            assertEquals(plan.strip(), panel.planTextShown("p1"));
            model.planAsked(plan.strip()); // then asked: "Implement this plan?"
            assertEquals(List.of(), shownWrittenCards(ade), "the approval card shows it: no second card");
            assertEquals(null, panel.planTextShown("p1"), "nor a second message in the panel");

            // Claude Code: asked first, then the plan approved comes as a plan_update.
            model.add(new TranscriptEvent.UserPrompt("Next", null, false));
            model.planAsked("# Second\n\n1. Ship");
            model.add(new TranscriptEvent.PlanText("plan-mode", "# Second\n\n1. Ship"));
            assertEquals(List.of(), shownWrittenCards(ade));
            assertEquals(null, panel.planTextShown("plan-mode"));

            // A plan nobody asks about shows as before.
            model.add(new TranscriptEvent.PlanText("plan-mode", "# Third"));
            assertEquals("# Third", panel.planTextShown("plan-mode"));
        });
        FxTestSupport.awaitFxCondition(
                () -> shownWrittenCards(ade).size() == 1
                        && "# Third".equals(shownWrittenCards(ade).getFirst().planText()),
                "a plan nobody asks about, as a card of its own");
    }

    @Test
    void anAgentThatWritesItsPlanThenAsksShowsItOnce() throws Exception {
        agentAsksForItsPlan("#planthenask");
    }

    @Test
    void anAgentThatAsksThenSendsThePlanApprovedShowsItOnce() throws Exception {
        agentAsksForItsPlan("#askthenplan");
    }

    /** A real ACP agent writes {@link FakeAcpAgent#ASKED_PLAN} and asks for its approval, in {@code prompt}'s order. */
    private void agentAsksForItsPlan(String prompt) throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
        FxWindowFixture f = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        fx = f;
        FxTestSupport.runOnFx(() -> f.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> f.ade() != null
                        && f.ade().isBuilt()
                        && f.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) f.ade().content());
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            f.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().pendingPermissions() == 1),
                "the agent asks for its plan's approval");
        long asked = FxTestSupport.callOnFx(() -> sessions.chat(id).transcript().entries().stream()
                .filter(e -> e instanceof TranscriptEvent.Permission)
                .mapToLong(e -> ((TranscriptEvent.Permission) e).id())
                .max()
                .orElseThrow());
        FxTestSupport.runOnFx(() -> sessions.chat(id).transcript().settlePermission(asked, "implement"));
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains("ANSWER:")
                        && !sessions.view().busy()),
                "the plan approved");
        FxTestSupport.runOnFx(() -> {
            TranscriptModel transcript = sessions.chat(id).transcript();
            List<TranscriptEvent> plans = transcript.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.PlanText)
                    .toList();
            assertEquals(1, plans.size(), plans.toString());
            assertTrue(((TranscriptEvent.PlanText) plans.getFirst()).asked(), "before: shown as a card of its own");
            AdeTranscript view = sessions.view();
            assertEquals(List.of(), shownWrittenCards(view), "the plan once: on its approval card");
            assertEquals(1, approvalCards(view).size());
            assertEquals(
                    FakeAcpAgent.ASKED_PLAN.strip(),
                    approvalCards(view).getFirst().planText());
        });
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
}
