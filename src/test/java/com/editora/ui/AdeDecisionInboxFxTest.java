package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.Settings;
import com.editora.mcp.McpChats;
import com.editora.objective.Decision;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveStores;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import com.editora.tray.Trays;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C6: Mission Control's <em>Needs you</em> lists the decisions of every objective and answers them there; one set aside
 * stays blocked or lets its agent go on; a time limit approves nothing; one made is saved as an ADR.
 */
@Tag("fx")
class AdeDecisionInboxFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private AdeAttention.Poster realPoster;
    private final List<String> posted = new CopyOnWriteArrayList<>();
    private final List<Runnable> clicks = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void switchOn() {
        System.setProperty(ObjectiveStores.SWITCH, "true");
        realPoster = AdeAttention.poster;
        AdeAttention.poster = (title, body, action, clicked) -> {
            posted.add(title + " | " + body);
            clicks.add(clicked);
        };
    }

    @AfterEach
    void tearDown() throws Exception {
        System.clearProperty(ObjectiveStores.SWITCH);
        AdeAttention.poster = realPoster;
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
            s.setAdeNotifyNeedsYou(Settings.ADE_NOTIFY_ALWAYS);
            s.setAdeNotifyDone(Settings.ADE_NOTIFY_ALWAYS); // every turn's end would post one: an objective's do not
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
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> sessions.attention.windowFocused = () -> false);
        return sessions;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        assertFalse(id.equals(before), "a new session shows");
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

    private static <T> T fx(Callable<T> read) {
        try {
            return FxTestSupport.callOnFx(read);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Objective now(AdeSessions sessions, String id) {
        return fx(() -> sessions.objectives().every().stream()
                .filter(o -> o.id().equals(id))
                .findFirst()
                .orElseThrow());
    }

    private static AdeDecisionInbox inbox(AdeSessions sessions) {
        return fx(() -> sessions.missionControl().inbox());
    }

    private static List<String> questions(AdeSessions sessions) {
        return fx(() -> sessions.missionControl().inbox().questions());
    }

    private static McpChats.DecisionAsk ask(String question, List<String> blocks, int minutes) {
        return new McpChats.DecisionAsk(
                question,
                "",
                List.of(new McpChats.DecisionOption("Yes #echo", "")),
                0,
                "",
                List.of("Schema", "tests"),
                blocks,
                minutes);
    }

    private static int turns(AdeSessions sessions, String id) {
        return fx(() -> (int) sessions.chat(id).transcript().entries().stream()
                .filter(com.editora.session.TranscriptEvent.UserPrompt.class::isInstance)
                .count());
    }

    @Test
    void needsYouListsTheDecisionsOfEveryObjectiveAndAnswersThemThere() throws Exception {
        AdeSessions sessions = openAde();
        String a = startChat(sessions, "look around #echo");
        Objective payments = make(sessions, a, "Retry payments");
        String b = startChat(sessions, "tidy up #echo");
        Objective docs = make(sessions, b, "Tidy the docs");
        McpChats.Sessions toolsA = fx(() -> sessions.sessionTools(a));
        McpChats.Sessions toolsB = fx(() -> sessions.sessionTools(b));
        toolsA.setPlan(List.of(
                new McpChats.PlanStepAsk("", "Read the code", "pending", "", List.of(), ""),
                new McpChats.PlanStepAsk("", "Write the store", "pending", "", List.of(), "")));
        assertEquals(
                "d1",
                toolsA.requestDecision(ask("Keep the cache?", List.of("s2"), 0)).value());
        assertEquals(
                "d1",
                toolsB.requestDecision(ask("Rename the guide?", List.of(), 60)).value());
        McpChats.Reply<String> unknown = toolsA.requestDecision(ask("Other?", List.of("s9"), 0));
        assertTrue(unknown.refusal().contains("'blocks'"), unknown.refusal());
        assertEquals(
                List.of("no", "blocked"),
                toolsA.objective().value().plan().stream()
                        .map(McpChats.PlanStepView::done)
                        .toList(),
                "only the step it names waits");

        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.MISSION_CONTROL));
        AdeMissionControl mission = fx(sessions::missionControl);
        assertFalse(fx(() -> inbox(sessions).isVisible()), "All lists objectives");
        FxTestSupport.runOnFx(() -> mission.choose(AdeMissionControl.Filter.NEEDS_YOU));
        Await.until(
                () -> questions(sessions).equals(List.of("Rename the guide?", "Keep the cache?")),
                "both, the one with a time limit first");
        assertEquals(tr("ade.mission.decisions", 2), fx(() -> inbox(sessions).titleText()));
        assertEquals(2, (int) fx(() -> mission.list().getItems().size()), "the objectives under them");

        // Seen in the app: a row as tall as half the window, its question measured as if it had no width.
        double row = fx(() -> {
            fx.ade().stage().setWidth(1280);
            fx.ade().stage().setHeight(800);
            mission.getScene().getRoot().layout();
            mission.applyCss();
            mission.layout();
            return inbox(sessions)
                    .rowButtons()
                    .get(1)
                    .getParent()
                    .getParent()
                    .getLayoutBounds()
                    .getHeight();
        });
        assertTrue(row > 20 && row < 80, "a row is its question and the line under it: " + row);

        // ↓ from the search goes to the decisions, then past them to the objectives, and ↑ back.
        press(fx(mission::search), KeyCode.DOWN);
        assertSame(fx(() -> inbox(sessions).rowButtons().get(0)), focusOwner(sessions));
        press(focusOwner(sessions), KeyCode.DOWN);
        assertSame(fx(() -> inbox(sessions).rowButtons().get(1)), focusOwner(sessions));
        press(focusOwner(sessions), KeyCode.DOWN);
        assertSame(fx(mission::list), focusOwner(sessions));
        press(focusOwner(sessions), KeyCode.UP);
        assertSame(fx(() -> inbox(sessions).rowButtons().get(1)), focusOwner(sessions));

        // The second, opened: what it touches and what waits for it; words typed stay through a refresh.
        FxTestSupport.runOnFx(() -> inbox(sessions).rowButtons().get(1).fire());
        AdeObjectiveDecision open = fx(() -> inbox(sessions).openView());
        assertEquals(
                List.of(
                        tr("ade.objective.decision.affects", "Schema, tests"),
                        tr("ade.objective.decision.blocks", "s2 Write the store")),
                fx(open::facts));
        FxTestSupport.runOnFx(() -> {
            open.own.setText("Only for a day #echo");
            mission.refresh();
        });
        assertSame(open, fx(() -> inbox(sessions).openView()), "the same view, its words kept");
        int before = turns(sessions, a);
        Decision d1 = now(sessions, payments.id()).decision("d1").orElseThrow();
        FxTestSupport.runOnFx(() -> open.answer.fire());
        Await.until(() -> questions(sessions).equals(List.of("Rename the guide?")), "answered: it is gone");
        assertTrue(fx(mission::covering), "answered from here: Mission Control stays");
        String prompt = AdeObjectives.answerPrompt(d1, Decision.Status.ANSWERED, "Only for a day #echo");
        assertTrue(prompt.endsWith("Only the steps it blocked may start now: s2."), prompt);
        Await.until(() -> turns(sessions, a) == before + 1, "the run that asked hears it");
        assertEquals(
                "Only for a day #echo",
                now(sessions, payments.id()).decision("d1").orElseThrow().answer());

        // Open Session goes to where it was asked, the keyboard on its answer.
        Button go = fx(() -> (Button) inbox(sessions).lookupAll(".ade-objective-action").stream()
                .filter(n -> n instanceof Button x && x.getText().equals(tr("ade.mission.decision.show")))
                .findFirst()
                .orElseThrow());
        FxTestSupport.runOnFx(go::fire);
        Await.until(() -> onFx(() -> b.equals(sessions.shownId())), "B shows");
        Await.until(
                () -> onFx(() -> fx.ade().stage().getScene().getFocusOwner() instanceof Button x
                        && x.getText().startsWith("Yes")),
                "the keyboard on the answer");
        assertEquals(docs.id(), fx(() -> sessions.objectiveCard().shown().id()));
    }

    @Test
    void keptBlockedPromptsNobodyAndATimeLimitApprovesNothing() throws Exception {
        AdeSessions sessions = openAde();
        String a = startChat(sessions, "look around #echo");
        Objective made = make(sessions, a, "Retry payments");
        McpChats.Sessions tools = fx(() -> sessions.sessionTools(a));
        assertEquals(
                "d1",
                tools.requestDecision(ask("Keep the cache #echo?", List.of(), 0))
                        .value());
        Await.until(() -> onFx(() -> sessions.objectiveCard().decisionViews().size() == 1), "the card shows it");
        int before = turns(sessions, a);
        FxTestSupport.runOnFx(
                () -> sessions.objectiveCard().decisionViews().getFirst().hold.fire());
        Await.until(
                () -> now(sessions, made.id()).decision("d1").orElseThrow().status() == Decision.Status.HELD,
                "kept blocked");
        assertEquals(
                ObjectiveState.WAITING_FOR_DECISION, now(sessions, made.id()).state());
        assertTrue(fx(() -> sessions.objectiveCard().acceptButton().isDisabled()), "nor accepted past it");
        Await.until(
                () -> onFx(() -> {
                    List<AdeObjectiveDecision> views = sessions.objectiveCard().decisionViews();
                    return views.size() == 1
                            && !views.getFirst().hold.isVisible()
                            && views.getFirst().defer.isVisible();
                }),
                "still on the open card, with Defer, go on");
        FxTestSupport.drainFx();
        assertEquals(before, turns(sessions, a), "its agent is not set to work");

        // The second has an hour. The window waits for its limit, then says it passed; nothing is approved.
        assertEquals(
                "d2", tools.requestDecision(ask("Ship today?", List.of(), 60)).value());
        Await.until(() -> onFx(() -> sessions.objectives().decisionsDue() > 0), "the window waits for the time limit");
        long due = fx(() -> sessions.objectives().decisionsDue());
        assertEquals(now(sessions, made.id()).decision("d2").orElseThrow().expiresAt(), due);
        FxTestSupport.runOnFx(() -> {
            long later = System.currentTimeMillis() + 3_600_000L;
            sessions.objectives().clock = () -> later;
            sessions.objectives().decisionTick();
        });
        Await.until(
                () -> now(sessions, made.id()).decision("d2").orElseThrow().status() == Decision.Status.EXPIRED,
                "its time passed");
        Await.until(() -> fx(() -> sessions.objectives().decisionsDue() == 0), "no limit left to wait for");
        String said = tr("ade.objective.notify.expired", "Ship today?");
        Await.until(
                () -> posted.contains(tr("ade.objective.notify.title", "Retry payments") + " | " + said),
                "a notification says so");
        assertTrue(fx(() -> fx.ade().messages().stream().anyMatch(e -> e.text().equals(said))), "and the window");
        assertEquals(before, turns(sessions, a), "nothing went to the agent");
        assertEquals(
                ObjectiveState.WAITING_FOR_DECISION, now(sessions, made.id()).state(), "d1 is kept blocked");

        // Going on without d1 leaves only the expired one: paused, and Resume asks for the answer instead.
        FxTestSupport.runOnFx(() -> sessions.objectives()
                .answer(
                        now(sessions, made.id()),
                        now(sessions, made.id()).decision("d1").orElseThrow(),
                        Decision.Status.DEFERRED,
                        ""));
        Await.until(
                () -> Objective.Reasons.DECISION_EXPIRED.equals(
                        now(sessions, made.id()).stateReason()),
                "paused: a decision expired");
        Await.until(() -> turns(sessions, a) == before + 1, "told to go on without d1");
        awaitTurn(
                sessions,
                a,
                AdeObjectives.answerPrompt(
                        now(sessions, made.id()).decision("d1").orElseThrow(), Decision.Status.DEFERRED, ""));
        Await.until(
                () -> now(sessions, made.id()).state() == ObjectiveState.PAUSED, "paused again once that turn ends");
        FxTestSupport.runOnFx(() -> sessions.objectives().resume(now(sessions, made.id())));
        assertTrue(
                fx(() -> fx.ade().messages().stream()
                        .anyMatch(e -> e.text().equals(tr("ade.objective.resume.decision")))),
                "Resume asks for the answer");
        FxTestSupport.drainFx();
        assertEquals(before + 1, turns(sessions, a), "and prompts nobody");
    }

    /** Found while reading the app: what was typed went when another decision came, or the limit passed meanwhile. */
    @Test
    void anAnswerBeingTypedStaysWhenAnotherIsAskedOrTheLimitPasses() throws Exception {
        AdeSessions sessions = openAde();
        String a = startChat(sessions, "look around #echo");
        make(sessions, a, "Retry payments");
        McpChats.Sessions tools = fx(() -> sessions.sessionTools(a));
        assertEquals(
                "d1", tools.requestDecision(ask("Ship today?", List.of(), 60)).value());
        Await.until(
                () -> onFx(() -> sessions.objectiveCard().decisionViews().size() == 1
                        && sessions.objectiveCard()
                                        .decisionViews()
                                        .getFirst()
                                        .own
                                        .getScene()
                                != null),
                "the card shows it, its field in the window: it takes no keyboard before");
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveDecision view = sessions.objectiveCard().decisionViews().getFirst();
            view.own.setText("Only if");
            view.own.applyCss();
            view.own.requestFocus();
            view.own.end();
        });
        FxTestSupport.drainFx();
        assertEquals(
                new AdeObjectiveDecision.Typed("Only if", 7, true),
                fx(() -> sessions.objectiveCard().decisionViews().getFirst().typed()),
                "being typed");
        assertEquals(
                "d2",
                tools.requestDecision(ask("Keep the cache?", List.of(), 0)).value());
        Await.until(() -> onFx(() -> sessions.objectiveCard().decisionViews().size() == 2), "and the second");
        assertEquals(
                new AdeObjectiveDecision.Typed("Only if", 7, true),
                fx(() -> sessions.objectiveCard().decisionViews().getFirst().typed()),
                "the words, the caret and the keyboard, on the card");

        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeObjectives.MISSION_CONTROL);
            sessions.missionControl().choose(AdeMissionControl.Filter.NEEDS_YOU);
        });
        Await.until(
                () -> onFx(() -> inbox(sessions).openView().own.getScene() != null),
                "its field shows: the scroll area has its content from the next layout on, and takes no keyboard before");
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveDecision view = inbox(sessions).openView();
            assertEquals("d1", view.decisionId, "the one with a limit first, open");
            view.own.setText("Not before");
            view.own.applyCss();
            view.own.requestFocus();
            view.own.end();
        });
        FxTestSupport.drainFx();
        assertEquals(
                new AdeObjectiveDecision.Typed("Not before", 10, true),
                fx(() -> inbox(sessions).openView().typed()),
                "being typed, the keyboard on " + focusOwner(sessions));
        assertEquals(
                "d3", tools.requestDecision(ask("Which store?", List.of(), 0)).value());
        Await.until(() -> questions(sessions).size() == 3, "a third comes while typing");
        assertEquals(
                new AdeObjectiveDecision.Typed("Not before", 10, true),
                fx(() -> inbox(sessions).openView().typed()),
                "the list changed around it, the keyboard on " + focusOwner(sessions));
        FxTestSupport.runOnFx(() -> {
            long later = System.currentTimeMillis() + 3_600_000L;
            sessions.objectives().clock = () -> later;
            sessions.objectives().decisionTick();
        });
        Await.until(
                () -> questions(sessions).equals(List.of("Keep the cache?", "Which store?", "Ship today?")),
                "expired: it is second");
        assertEquals("d1", fx(() -> inbox(sessions).openView().decisionId), "still the one being answered");
        assertEquals(
                new AdeObjectiveDecision.Typed("Not before", 10, true),
                fx(() -> inbox(sessions).openView().typed()));
    }

    /** Seen in the app: a turn ending in the session under it put Mission Control, or a prompt being typed, away. */
    @Test
    void aChangeOfTheSessionUnderneathPutsNeitherScreenAway() throws Exception {
        AdeSessions sessions = openAde();
        String a = startChat(sessions, "look around #echo");
        SessionCatalog catalog = fx(sessions::catalog);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = null; // New Session shows the start screen
            fx.ade().registry().run(AdeObjectives.MISSION_CONTROL);
        });
        Node mission = fx(sessions::missionControl);
        touch(sessions, catalog, a, 1);
        assertTrue(fx(() -> sessions.missionControl().covering() && mission.getScene() != null), "Mission Control");
        FxTestSupport.runOnFx(() -> {
            sessions.missionControl().goBack();
            assertEquals(a, sessions.shownId());
            assertSame(null, mission.getScene(), "put back");
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        AdeStartScreen start = fx(sessions::startScreen);
        assertTrue(fx(start::covering));
        touch(sessions, catalog, a, 2);
        assertTrue(fx(() -> start.covering() && start.getScene() != null), "the start screen");
        FxTestSupport.runOnFx(() -> {
            start.goBack();
            assertSame(null, start.getScene(), "put back");
            assertEquals(a, sessions.shownId());
        });
    }

    /** Changes {@code id}'s record as a turn's end does, and waits until the sidebar lists it so. */
    private static void touch(AdeSessions sessions, SessionCatalog catalog, String id, int by) throws Exception {
        long at = catalog.find(id).orElseThrow().updatedAt() + by * 1000L;
        FxTestSupport.runOnFx(() -> sessions.update(id, r -> r.withUpdatedAt(at)));
        Await.until(
                () -> onFx(() -> {
                    SessionRecord listed = sessions.list().selected();
                    return listed != null && listed.id().equals(id) && listed.updatedAt() == at;
                }),
                "the list has the changed record");
        FxTestSupport.drainFx();
    }

    /** Seen in the app: with its session closed (after a restart) the limit passed and nobody was told. */
    @Test
    void aTimeLimitThatPassesWithTheSessionClosedIsSaidToo() throws Exception {
        AdeSessions sessions = openAde();
        String a = startChat(sessions, "look around #echo");
        Objective made = make(sessions, a, "Retry payments");
        McpChats.Sessions tools = fx(() -> sessions.sessionTools(a));
        assertEquals(
                "d1", tools.requestDecision(ask("Ship today?", List.of(), 60)).value());
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the window closed");
        posted.clear();

        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null
                        && s.objectives().decisionsDue() > 0),
                "a new window waits for the limit");
        AdeSessions second = fx(() -> (AdeSessions) fx.ade().content());
        assertTrue(fx(() -> second.chat(a) == null), "the session is closed");
        FxTestSupport.runOnFx(() -> {
            second.attention.windowFocused = () -> false;
            long later = System.currentTimeMillis() + 3_600_000L;
            second.objectives().clock = () -> later;
            second.objectives().decisionTick();
        });
        String said = tr("ade.objective.notify.expired", "Ship today?");
        String notice = tr("ade.objective.notify.title", "Retry payments") + " | " + said;
        Await.until(() -> posted.contains(notice), "a notification says so");
        assertTrue(fx(() -> fx.ade().messages().stream().anyMatch(e -> e.text().equals(said))), "and the window");
        assertEquals(1, posted.stream().filter(notice::equals).count(), "once");
        assertEquals(Objective.Reasons.DECISION_EXPIRED, now(second, made.id()).stateReason());

        // Answered from Mission Control, its session still closed: it is opened to hear it, and Mission Control stays.
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeObjectives.MISSION_CONTROL);
            second.missionControl().choose(AdeMissionControl.Filter.NEEDS_YOU);
            assertEquals(1, second.missionControl().inbox().questions().size());
            AdeObjectiveDecision view = second.missionControl().inbox().openView();
            view.own.setText("Yes #echo");
            view.answer.fire();
        });
        Await.until(() -> questions(second).isEmpty(), "answered");
        Decision d1 = now(second, made.id()).decision("d1").orElseThrow();
        awaitTurn(second, a, AdeObjectives.answerPrompt(d1, Decision.Status.ANSWERED, "Yes #echo"));
        assertTrue(fx(() ->
                second.missionControl().covering() && second.missionControl().getScene() != null));
    }

    @Test
    void aDecisionMadeIsSavedAsAnAdrFromActivityAndLinksToIt() throws Exception {
        AdeSessions sessions = openAde();
        String a = startChat(sessions, "look around #echo");
        Objective made = make(sessions, a, "Retry payments");
        McpChats.Sessions tools = fx(() -> sessions.sessionTools(a));
        assertEquals(
                "d1",
                tools.requestDecision(ask("Keep the cache?", List.of(), 0)).value());
        Await.until(() -> onFx(() -> sessions.objectiveCard().decisionViews().size() == 1), "the card shows it");
        FxTestSupport.runOnFx(
                () -> sessions.objectives().showView(now(sessions, made.id()), AdeObjectiveWorkspace.View.ACTIVITY));
        Await.until(
                () -> onFx(() -> !sessions.objectiveView(AdeObjectiveWorkspace.View.ACTIVITY)
                        .eventLines()
                        .isEmpty()),
                "Activity shows");
        assertEquals(
                List.of(),
                fx(() -> sessions.objectiveView(AdeObjectiveWorkspace.View.ACTIVITY)
                        .madeRows()),
                "none made yet");
        FxTestSupport.runOnFx(() -> sessions.objectives()
                .answer(
                        now(sessions, made.id()),
                        now(sessions, made.id()).decision("d1").orElseThrow(),
                        Decision.Status.CHOSEN,
                        "Yes #echo"));
        Await.until(
                () -> onFx(() -> sessions.objectiveView(AdeObjectiveWorkspace.View.ACTIVITY)
                                .madeRows()
                                .size()
                        == 1),
                "the decision made");
        FxTestSupport.runOnFx(() -> ((Button) last(sessions)).fire());
        Await.until(
                () -> !now(sessions, made.id())
                        .decision("d1")
                        .orElseThrow()
                        .adr()
                        .isEmpty(),
                "it is recorded");
        assertEquals(
                "docs/adr/0001-keep-the-cache.md",
                now(sessions, made.id()).decision("d1").orElseThrow().adr());
        String text = Files.readString(project.resolve("docs/adr/0001-keep-the-cache.md"));
        assertTrue(text.contains("## Decision\n\nYes #echo"), text);
        Await.until(() -> onFx(() -> last(sessions) instanceof javafx.scene.control.Hyperlink), "its link instead");
        FxTestSupport.runOnFx(() -> ((javafx.scene.control.Hyperlink) last(sessions)).fire());
        assertEquals("files", fx(() -> sessions.sidePanes().shown()), "the record, in Files");
    }

    private static Node last(AdeSessions sessions) {
        return sessions.objectiveView(AdeObjectiveWorkspace.View.ACTIVITY)
                .madeRows()
                .getFirst()
                .getChildren()
                .getLast();
    }

    /** The tray (docs/ade-tray.md) hides the window: an objective's notification brings it back, as a session's does. */
    @Test
    void aDecisionsNotificationShowsAWindowHiddenInTheTray() throws Exception {
        AdeTrayFxTest.FakeTray tray = new AdeTrayFxTest.FakeTray();
        FxTestSupport.runOnFx(() -> AdeTray.factory = tray::make);
        try {
            AdeSessions sessions = openAde();
            String a = startChat(sessions, "look around #echo");
            make(sessions, a, "Retry payments");
            Await.until(() -> onFx(() -> AdeTray.get().available()), "the tray icon is up");
            Stage stage = fx(() -> fx.ade().stage());
            FxTestSupport.runOnFx(() -> {
                fx.shared.getSettings().setAdeCloseToTray(true);
                fx.ade().close();
                assertFalse(stage.isShowing(), "closed to the tray");
            });
            posted.clear();
            clicks.clear();

            McpChats.Sessions tools = fx(() -> sessions.sessionTools(a));
            assertEquals(
                    "d1",
                    tools.requestDecision(ask("Ship today?", List.of(), 0)).value());
            Await.until(() -> clicks.size() == 1, "one notification asks for the decision");
            assertTrue(posted.getFirst().startsWith(tr("ade.objective.notify.title", "Retry payments")));

            clicks.getFirst().run();
            Await.until(() -> onFx(stage::isShowing), "a click on it brings the window out of the tray");
            FxTestSupport.runOnFx(() -> assertFalse(AdeTray.get().hidden()));
        } finally {
            FxTestSupport.runOnFx(() -> {
                fx.shared.getSettings().setAdeCloseToTray(false);
                AdeTray.get().detach();
                AdeTray.factory = Trays::create;
            });
        }
    }

    private Node focusOwner(AdeSessions sessions) throws Exception {
        return FxTestSupport.callOnFx(() -> fx.ade().stage().getScene().getFocusOwner());
    }

    private static void press(Node target, KeyCode code) throws Exception {
        FxTestSupport.runOnFx(
                () -> target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)));
    }
}
