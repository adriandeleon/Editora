package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.scene.Node;
import javafx.scene.control.Button;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.mcp.McpChats;
import com.editora.objective.Decision;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Decisions end to end (docs/design/ade/objectives.md, O3), with the fake ACP agent and the chat's own objective tools
 * as its agent reaches them ({@link McpChats.Sessions}, called off the FX thread as the MCP server's workers do): a
 * decision asked holds the objective in Waiting for you and shows on its card; the developer's answer is recorded,
 * then sent to the run that asked as its next prompt; a deferred one stops holding and can be answered later; a
 * pending one survives a restart, untouched, and is answered then, the closed session resumed for it. A chat with no
 * objective, or a window with objectives off, gets a refusal.
 */
@Tag("fx")
class AdeObjectiveDecisionsFxTest {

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
        System.clearProperty(ObjectiveStores.SWITCH);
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

    private void start(boolean objectives) throws Exception {
        if (objectives) {
            System.setProperty(ObjectiveStores.SWITCH, "true");
        }
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
    }

    private AdeSessions openAde() throws Exception {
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

    private void closeAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the ADE window closed");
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
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        return id;
    }

    /** Waits until chat {@code id}'s turn whose prompt was {@code prompt} (echoed back) is done. */
    private static void awaitTurn(AdeSessions sessions, String id, String prompt) throws InterruptedException {
        String echoed = prompt.replace("\n", "⏎") + "]]"; // after the brief, when one went with it
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    AdeChat chat = sessions.chat(id);
                    return r != null
                            && r.status() == SessionRecord.Status.DONE
                            && chat != null
                            && !chat.transcript().busy()
                            && lastReply(chat.transcript()).endsWith(echoed);
                }),
                "the turn of '" + prompt + "' is done");
    }

    private static String lastReply(TranscriptModel transcript) {
        String reply = transcript.lastReply();
        return reply == null ? "" : reply;
    }

    private static void submit(AdeSessions sessions, String text) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(text);
            sessions.composer().submit();
        });
    }

    private ObjectiveStore store() {
        try {
            return ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Objective find(String objectiveId) {
        return store().find(objectiveId).orElseThrow();
    }

    /** Makes the shown chat {@code id} an objective, as the Make Objective dialog would. */
    private String make(AdeSessions sessions, String id) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask =
                    (draft, making) -> Optional.of(new AdeObjectives.Draft("Ship the parser", List.of("tests pass")));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows over the transcript");
        return FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
    }

    /** Chat {@code id}'s own objective tools, as its agent's MCP requests reach them. */
    private static McpChats.Sessions tools(AdeSessions sessions, String id) throws Exception {
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools(id));
        assertNotNull(tools);
        return tools;
    }

    private static McpChats.DecisionAsk cacheQuestion() {
        return new McpChats.DecisionAsk(
                "Keep the cache?",
                "It is 2 GB on disk",
                List.of(
                        new McpChats.DecisionOption("Keep the cache #echo", "fast, big"),
                        new McpChats.DecisionOption("Drop it", "small, slow")),
                0,
                "cold starts after a deploy");
    }

    /** The open decisions the card shows. */
    private static List<AdeObjectiveDecision> shownDecisions(AdeSessions sessions) {
        AdeObjectiveCard card = sessions.objectiveCard();
        return card == null ? List.of() : card.decisionViews();
    }

    @Test
    void aDecisionHoldsTheObjectiveUntilTheDeveloperAnswersAndTheAnswerGoesToTheRunThatAsked() throws Exception {
        start(true);
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        String oid = make(sessions, id);
        submit(sessions, "go on #echo");
        awaitTurn(sessions, id, "go on #echo");
        Await.until(() -> find(oid).state() == ObjectiveState.REVIEW_READY, "Ready for review");

        McpChats.Sessions tools = tools(sessions, id);
        assertTrue(tools.objectives(), "switched on: the agent is offered the objective tools");
        McpChats.ObjectiveView view = tools.objective().value();
        assertNotNull(view);
        assertEquals("Ship the parser", view.outcome());
        assertEquals("tests pass", view.criteria().getFirst().text());
        assertEquals("COLLABORATIVE", view.autonomy());

        // Asked: stored before the agent hears its id; the same question again is the same decision.
        assertEquals("d1", tools.requestDecision(cacheQuestion()).value());
        assertEquals("d1", tools.requestDecision(cacheQuestion()).value(), "asked again: the same decision");
        Objective held = find(oid);
        assertEquals(1, held.decisions().size());
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, held.state());
        assertEquals(Objective.Reasons.DECISION, held.stateReason());
        Decision d1 = held.decision("d1").orElseThrow();
        assertEquals(id, d1.runId());
        assertEquals(0, d1.recommended());

        Await.until(() -> onFx(() -> shownDecisions(sessions).size() == 1), "the card shows the decision");
        FxTestSupport.runOnFx(() -> {
            TranscriptModel t = sessions.chat(id).transcript();
            assertTrue(
                    t.entries().stream()
                            .anyMatch(e -> e instanceof TranscriptEvent.Line l
                                    && l.text().equals(tr("ade.objective.decision.askedLine", "Keep the cache?"))),
                    "a line in the run's transcript says a decision was asked");
            assertFalse(
                    tr("ade.objective.decision.askedLine", "Keep the cache?").contains("?."),
                    "the question ends the line: no stop after its question mark (seen in the app)");
            Button accept = (Button) sessions.objectiveCard().lookupAll(".ade-objective-action").stream()
                    .filter(n -> n instanceof Button b && b.getText().equals(tr("ade.objective.accept")))
                    .findFirst()
                    .orElseThrow();
            assertTrue(
                    accept.isDisabled(), "Accept is refused while a decision waits, so it is grayed (seen in the app)");
            assertTrue(
                    AdeObjectiveCard.stateText(sessions.objectiveCard().shown())
                            .contains(tr("ade.objective.reason.decision")),
                    "the card says why it waits");
            AdeObjectiveDecision shown = shownDecisions(sessions).getFirst();
            List<Node> options = List.copyOf(shown.lookupAll(".ade-objective-decision-option"));
            assertEquals(2, options.size());
            assertEquals("Keep the cache #echo", ((Button) options.getFirst()).getText());
            assertTrue(options.getFirst().getStyleClass().contains("accent"), "the recommendation stands out");
            assertNotNull(shown.lookup(".ade-objective-decision-recommended"), "and says so in words");
            ((Button) options.getFirst()).fire();
        });

        // Recorded, then sent to the run that asked as its next prompt.
        String chosen = AdeObjectives.answerPrompt(d1, Decision.Status.CHOSEN, "Keep the cache #echo");
        awaitTurn(sessions, id, chosen);
        Decision answered = find(oid).decision("d1").orElseThrow();
        assertEquals(Decision.Status.CHOSEN, answered.status());
        assertEquals("Keep the cache #echo", answered.answer());
        Await.until(() -> find(oid).state() == ObjectiveState.REVIEW_READY, "it ran on the answer, then Ready");
        Await.until(() -> onFx(() -> shownDecisions(sessions).isEmpty()), "nothing left to answer on the card");
        assertEquals(
                "CHOSEN", tools.objective().value().decisions().getFirst().status(), "objective_get gives the answer");

        // Deferred: it stops holding, the agent is told, and it is answered later in the developer's words.
        McpChats.DecisionAsk store = new McpChats.DecisionAsk("Which store #echo?", "", List.of(), -1, "");
        assertEquals("d2", tools.requestDecision(store).value());
        Await.until(() -> find(oid).state() == ObjectiveState.WAITING_FOR_DECISION, "asked between turns: it waits");
        Await.until(() -> onFx(() -> shownDecisions(sessions).size() == 1), "the card shows d2");
        Decision d2 = find(oid).decision("d2").orElseThrow();
        FxTestSupport.runOnFx(() -> shownDecisions(sessions).getFirst().defer.fire());
        awaitTurn(sessions, id, AdeObjectives.answerPrompt(d2, Decision.Status.DEFERRED, ""));
        Await.until(() -> find(oid).state() == ObjectiveState.REVIEW_READY, "a deferred decision holds nothing");
        assertEquals(
                Decision.Status.DEFERRED, find(oid).decision("d2").orElseThrow().status());
        Await.until(
                () -> onFx(() -> shownDecisions(sessions).size() == 1
                        && !shownDecisions(sessions).getFirst().defer.isVisible()),
                "still on the open card, to answer later, without Defer");
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveDecision later = shownDecisions(sessions).getFirst();
            later.own.setText("Use SQLite #echo");
            later.answer.fire();
        });
        awaitTurn(sessions, id, AdeObjectives.answerPrompt(d2, Decision.Status.ANSWERED, "Use SQLite #echo"));
        assertEquals("Use SQLite #echo", find(oid).decision("d2").orElseThrow().answer());

        List<ObjectiveEvent> events = store().events(oid);
        assertEquals(
                List.of("d1", "d1=CHOSEN", "d2", "d2=DEFERRED", "d2=ANSWERED"),
                events.stream()
                        .filter(e -> e.kind() == ObjectiveEvent.Kind.DECISION_ASKED
                                || e.kind() == ObjectiveEvent.Kind.DECISION_ANSWERED)
                        .map(ObjectiveEvent::detail)
                        .toList());
        for (ObjectiveEvent e : events) {
            assertFalse(e.detail().contains("cache") || e.detail().contains("SQLite"), "no free text in the log");
        }
    }

    @Test
    void aPendingDecisionSurvivesARestartUntouchedAndIsAnsweredThen() throws Exception {
        start(true);
        AdeSessions first = openAde();
        String id = startChat(first, "look around #echo");
        awaitTurn(first, id, "look around #echo");
        String oid = make(first, id);
        assertEquals("d1", tools(first, id).requestDecision(cacheQuestion()).value());
        closeAde();
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, find(oid).state());

        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        Await.until(() -> onFx(() -> shownDecisions(second).size() == 1), "the card shows the decision again");
        // Once the first look after the launch has run and its command reached the store: nothing answered it, and
        // the objective is not paused as interrupted, since no live agent held it.
        Await.until(() -> onFx(() -> second.objectives().firstLookDone()), "the first look after the launch ran");
        ObjectiveStores.of(fx.shared).run(s -> {}).get(10, TimeUnit.SECONDS); // after the look's command
        FxTestSupport.drainFx();
        Objective after = find(oid);
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, after.state());
        assertEquals(Objective.Reasons.DECISION, after.stateReason());
        Decision d1 = after.decision("d1").orElseThrow();
        assertTrue(d1.pending(), "silence is never an answer");
        assertTrue(FxTestSupport.callOnFx(() -> second.chat(id) == null), "the chat is closed after the restart");

        FxTestSupport.runOnFx(() -> {
            AdeObjectiveDecision shown = shownDecisions(second).getFirst();
            shown.own.setText("Use SQLite #echo");
            shown.answer.fire();
        });
        awaitTurn(second, id, AdeObjectives.answerPrompt(d1, Decision.Status.ANSWERED, "Use SQLite #echo"));
        assertEquals(
                Decision.Status.ANSWERED, find(oid).decision("d1").orElseThrow().status());
        Await.until(() -> find(oid).state() == ObjectiveState.REVIEW_READY, "the resumed run worked on the answer");
    }

    /**
     * Regression (blueprint comparison 2026-12-18): with a decision waiting and the card open, the card was laid out
     * taller than a 1280×800 window and the window's content cut at both ends: the menu bar and the card's own toggle
     * were off the window, so the card could not be closed. The decision and the details share the part of the window
     * the card may take, and scroll past it.
     */
    @Test
    void anOpenCardWithADecisionWaitingFitsASmallWindowMenuBarAndToggleOnIt() throws Exception {
        start(true);
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask = (draft, making) -> Optional.of(new AdeObjectives.Draft(
                    "Add payment retries",
                    List.of(
                            "A failed charge is retried three times",
                            "The delay doubles between tries",
                            "RetryPolicyTest passes",
                            "PaymentServiceTest passes",
                            "No charge is made twice",
                            "The docs say how retries work"),
                    "Retry transient failures only; keep the public API as it is", // a long status line
                    com.editora.objective.ObjectivePolicy.DEFAULT.autonomy()));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows over the transcript");
        String oid =
                FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
        McpChats.DecisionAsk ask = new McpChats.DecisionAsk(
                "Where should a retry wait between tries?",
                "A retry must survive a restart of the service, and the payments team runs one database already.",
                List.of(
                        new McpChats.DecisionOption("Database", "durable, one more table, polled"),
                        new McpChats.DecisionOption("Redis", "fast, another service to run, lost on a flush"),
                        new McpChats.DecisionOption("Message broker", "delayed delivery built in, the most to run")),
                0,
                "a retry lost on a restart charges nobody, and the customer is never told");
        assertEquals("d1", tools(sessions, id).requestDecision(ask).value());
        Await.until(() -> onFx(() -> shownDecisions(sessions).size() == 1), "the card shows the decision");
        FxTestSupport.runOnFx(() -> {
            fx.ade().stage().setWidth(1280);
            fx.ade().stage().setHeight(800);
            sessions.objectives().setExpanded(oid, true);
        });
        FxTestSupport.drainFx();
        Await.until(() -> onFx(() -> sessions.objectiveCard().detailsHeight() > 0), "the details laid out");
        FxTestSupport.runOnFx(() -> {
            javafx.scene.Scene scene = fx.ade().stage().getScene();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            double height = scene.getHeight();
            Node menuBar = scene.lookup(".menu-bar");
            assertNotNull(menuBar);
            javafx.geometry.Bounds bar = menuBar.localToScene(menuBar.getBoundsInLocal());
            assertTrue(bar.getMinY() >= 0, "the menu bar on the window: " + bar);
            AdeObjectiveCard card = sessions.objectiveCard();
            Node toggle = card.lookup(".ade-objective-toggle");
            assertNotNull(toggle);
            javafx.geometry.Bounds t = toggle.localToScene(toggle.getBoundsInLocal());
            assertTrue(t.getMinY() >= 0 && t.getMaxY() <= height, "the card's toggle on the window: " + t);
            javafx.geometry.Bounds c = card.localToScene(card.getBoundsInLocal());
            assertTrue(c.getMaxY() <= height, "the card ends on the window: " + c + " in " + height);
            assertTrue(
                    c.getHeight() <= height * (AdeObjectiveCard.DETAILS_SHARE + 0.15),
                    "the card takes its part of the window, the session keeps the rest: " + c + " in " + height);
        });

        // Seen in the app: the card kept room under its buttons for rows it did not have, as if it were 400 px wide.
        tools(sessions, id).requestDecision(new McpChats.DecisionAsk("Ship it?", "", List.of(), 0, ""));
        FxTestSupport.runOnFx(() -> sessions.objectives()
                .answer(
                        sessions.objectiveCard().shown(),
                        sessions.objectiveCard().shown().decision("d1").orElseThrow(),
                        com.editora.objective.Decision.Status.CHOSEN,
                        "Redis"));
        Await.until(
                () -> onFx(() -> shownDecisions(sessions).size() == 1
                        && "d2".equals(shownDecisions(sessions).getFirst().decisionId)),
                "the short one is left");
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            fx.ade().stage().getScene().getRoot().applyCss();
            fx.ade().stage().getScene().getRoot().layout();
            assertEquals(0, sessions.objectiveCard().emptyUnderDetails(), 3, "no empty strip under the buttons");
        });

        // A side pane open narrows the middle column (C1: the views are the panes): the card's actions wrap and the
        // decision's field narrows; no button is cut, none runs past the card.
        FxTestSupport.runOnFx(() ->
                sessions.objectives().showView(sessions.objectiveCard().shown(), AdeObjectiveWorkspace.View.PLAN));
        Await.until(() -> onFx(() -> "plan".equals(sessions.sidePanes().shown())), "the Plan pane shows");
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            javafx.scene.Scene scene = fx.ade().stage().getScene();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            AdeObjectiveCard card = sessions.objectiveCard();
            AdeObjectiveSection pane = sessions.objectiveSection(AdeObjectiveWorkspace.View.PLAN);
            double paneLeft = pane.localToScene(pane.getLayoutBounds()).getMinX(); // the side pane's left edge
            List<javafx.scene.control.ButtonBase> buttons = new java.util.ArrayList<>();
            for (String style : List.of(".button", ".menu-button")) {
                for (Node n : card.lookupAll(style)) {
                    if (n instanceof javafx.scene.control.ButtonBase b
                            && b.isVisible()
                            && b.getParent() != null
                            && b.getParent().isVisible()
                            && b.isManaged()) {
                        buttons.add(b);
                    }
                }
            }
            assertTrue(buttons.stream().anyMatch(b -> b.getText().equals(tr("ade.objective.decision.defer"))));
            assertTrue(buttons.stream().anyMatch(b -> b.getText().equals(tr("ade.objective.accept"))));
            for (javafx.scene.control.ButtonBase b : buttons) {
                javafx.geometry.Bounds bb = b.localToScene(b.getBoundsInLocal());
                assertTrue(
                        b.getWidth() + 0.5 >= b.prefWidth(-1),
                        "'" + b.getText() + "' is cut: " + b.getWidth() + " of " + b.prefWidth(-1));
                assertTrue(
                        bb.getMaxX() <= paneLeft + 0.5,
                        "'" + b.getText() + "' runs under the side pane: " + bb + ", the pane at " + paneLeft);
            }
        });
    }

    @Test
    void theObjectiveToolsRefuseAChatWithNoObjective() throws Exception {
        start(true);
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        McpChats.Sessions tools = tools(sessions, id);
        assertTrue(tools.objectives());
        assertEquals(AdeObjectives.NO_OBJECTIVE, tools.objective().refusal());
        assertEquals(
                AdeObjectives.NO_OBJECTIVE,
                tools.requestDecision(cacheQuestion()).refusal());
    }

    @Test
    void switchedOffNoChatIsOfferedTheObjectiveTools() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        McpChats.Sessions tools = tools(sessions, id);
        assertFalse(tools.objectives());
        assertEquals(
                AdeSessionTools.NO_OBJECTIVES,
                tools.requestDecision(cacheQuestion()).refusal());
        assertFalse(
                Files.exists(dir.resolve("config").resolve(ObjectiveStore.DIRECTORY_NAME)),
                "nothing written: no objectives folder");
    }
}
