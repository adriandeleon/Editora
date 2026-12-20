package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.mcp.McpChats;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveStores;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C14 in a real window, with the fake agent: Mission Control's Metrics switch shows each objective's interruptions,
 * review times, revisions, criteria and what it spent, over the usual of the objectives that ended; the Activity view
 * says what the objective it shows measured. Read from the store on this computer.
 */
@Tag("fx")
class AdeMetricsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void switchOn() {
        System.setProperty(ObjectiveStores.SWITCH, "true");
    }

    @AfterEach
    void tearDown() throws Exception {
        System.clearProperty(ObjectiveStores.SWITCH);
        FxTestSupport.runOnFx(() -> Confirm.answerWith(null));
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static <T> T fx(Callable<T> read) {
        try {
            return FxTestSupport.callOnFx(read);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        awaitTurn(sessions, id, prompt);
        return id;
    }

    private static void awaitTurn(AdeSessions sessions, String id, String prompt) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    AdeChat chat = sessions.chat(id);
                    String reply = chat == null ? null : chat.transcript().lastReply();
                    return r != null
                            && r.status() == SessionRecord.Status.DONE
                            && !chat.transcript().busy()
                            && reply != null
                            && reply.endsWith(prompt + "]]");
                }),
                "the turn of '" + prompt + "' is done");
    }

    private Objective make(AdeSessions sessions, String chatId, String outcome) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask =
                    (draft, making) -> Optional.of(new AdeObjectives.Draft(outcome, List.of("tests pass")));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectives().openFor(chatId) != null), "the objective is made");
        return FxTestSupport.callOnFx(() -> sessions.objectives().openFor(chatId));
    }

    private static Objective now(AdeSessions sessions, String id) {
        return fx(() -> sessions.objectives().every().stream()
                .filter(o -> o.id().equals(id))
                .findFirst()
                .orElseThrow());
    }

    private void goOn(AdeSessions sessions, String chat, Objective o) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("go on #echo");
            sessions.composer().submit();
        });
        awaitTurn(sessions, chat, "go on #echo");
        Await.until(() -> now(sessions, o.id()).state() == ObjectiveState.REVIEW_READY, o.outcome() + " is in review");
    }

    private static List<String> labels(Node root) {
        return fx(() -> root.lookupAll(".label").stream()
                .filter(n -> n instanceof Labeled)
                .map(n -> ((Labeled) n).getText())
                .filter(t -> t != null)
                .toList());
    }

    @Test
    void metricsShowWhatEachObjectiveCostOverTheUsualOfTheEndedOnes() throws Exception {
        AdeSessions sessions = openAde();
        String a = startChat(sessions, "look around #echo");
        Objective payments = make(sessions, a, "Retry payments");
        goOn(sessions, a, payments);
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools(a));
        assertNotNull(tools);
        assertEquals(
                "d1",
                tools.requestDecision(new McpChats.DecisionAsk("Keep the cache?", "", List.of(), -1, ""))
                        .value());
        Await.until(() -> now(sessions, payments.id()).pendingDecisions().size() == 1, "A's decision waits");

        String b = startChat(sessions, "tidy up #echo");
        Objective docs = make(sessions, b, "Tidy the docs");
        goOn(sessions, b, docs);
        FxTestSupport.runOnFx(() -> {
            Objective d = now(sessions, docs.id());
            sessions.objectives().setCriterion(d, d.criteria().getFirst().id(), true);
        });
        Await.until(() -> now(sessions, docs.id()).metCount() == 1, "B's criterion met");
        FxTestSupport.runOnFx(() -> sessions.objectives().accept(now(sessions, docs.id())));
        Await.until(() -> now(sessions, docs.id()).state() == ObjectiveState.COMPLETED, "B is accepted: it ended");

        // Mission Control, Metrics on: each row its metrics; over them, the usual of the one that ended (B).
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.MISSION_CONTROL));
        AdeMissionControl mission = FxTestSupport.callOnFx(sessions::missionControl);
        assertNotNull(mission);
        String detail = fx(() -> mission.detailOf(now(sessions, payments.id())));
        FxTestSupport.runOnFx(() -> mission.metricsSwitch().setSelected(true));
        String measuredA = tr("ade.metrics.interruptions", 1, 1, 0); // the decision; no permission or question
        Await.until(
                () -> fx(() -> mission.metricsOf(now(sessions, payments.id()))).startsWith(measuredA),
                "A's metrics are read: " + fx(() -> mission.metricsOf(now(sessions, payments.id()))));
        String a1 = fx(() -> mission.metricsOf(now(sessions, payments.id())));
        assertTrue(a1.contains(tr("ade.metrics.firstReview", "")), a1);
        assertTrue(a1.contains(tr("ade.metrics.revisions", 0)), a1);
        assertFalse(a1.contains("%"), "never a percentage: " + a1);
        Await.until(() -> labels(mission).stream().anyMatch(t -> t.startsWith(measuredA)), "A's row shows its metrics");
        assertTrue(labels(mission).stream().noneMatch(t -> t.equals(detail)), "the metrics in place of the detail");
        String usual = fx(mission::baselineText);
        assertTrue(usual.startsWith(tr("ade.metrics.local")), usual);
        String from = tr("ade.metrics.baseline", 1, "");
        assertTrue(usual.contains(from), "the usual of the one ended objective: " + usual);
        assertTrue(usual.contains(tr("ade.metrics.interruptionsMedian", 0)), "B was never interrupted: " + usual);

        // Dense: the outcome keeps its words; the longer metrics line gives way (it cut the outcome to "Retry pa…").
        FxTestSupport.runOnFx(() -> {
            fx.ade().stage().setWidth(900); // the metrics line longer than the row, as in a window of most sizes
            mission.denseSwitch().setSelected(true);
        });
        Await.until(() -> fx(() -> mission.list().getWidth() < 700), "the window is narrow");
        Await.until(
                () -> fx(() -> mission.lookupAll(".ade-mission-outcome").stream()
                        .anyMatch(n -> n instanceof Label l
                                && l.getText().equals("Retry payments")
                                && l.getWidth() > 0
                                && l.getWidth() >= l.prefWidth(-1) - 0.5)),
                "the dense row shows A's whole outcome: "
                        + fx(() -> mission.lookupAll(".ade-mission-outcome").stream()
                                .filter(n -> n instanceof Label l && l.getText().equals("Retry payments"))
                                .map(n -> ((Label) n).getWidth() + " of " + ((Label) n).prefWidth(-1))
                                .toList()));
        FxTestSupport.runOnFx(() -> mission.denseSwitch().setSelected(false));

        // Metrics off: the rows say what they said before.
        FxTestSupport.runOnFx(() -> mission.metricsSwitch().setSelected(false));
        Await.until(() -> labels(mission).stream().anyMatch(t -> t.equals(detail)), "the detail is back");
        assertFalse(fx(() ->
                mission.lookupAll(".ade-mission-baseline").iterator().next().isVisible()));

        // The Activity view of A says what it measured, from its log.
        FxTestSupport.runOnFx(mission::goBack);
        FxTestSupport.runOnFx(() -> sessions.objectives().open(payments.id(), AdeObjectives.Focus.OVERVIEW, ""));
        Await.until(() -> onFx(() -> a.equals(sessions.shownId())), "A shows");
        FxTestSupport.runOnFx(() -> sessions.objectiveCard()
                .workspace()
                .button(AdeObjectiveWorkspace.View.ACTIVITY)
                .fire());
        AdeObjectiveSection activity = fx(() -> sessions.objectiveView(AdeObjectiveWorkspace.View.ACTIVITY));
        Await.until(
                () -> fx(() -> activity.lookupAll(".ade-objective-metrics").stream()
                        .anyMatch(n -> n instanceof Label l && l.getText().startsWith(measuredA))),
                "the Activity view says what A measured");
        assertTrue(labels(activity).contains(tr("ade.metrics.heading")));
    }
}
