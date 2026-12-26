package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.Settings;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mission Control and the objective workspace end to end (O7, docs/design/ade/objectives.md), with the fake agent: the
 * objectives listed by what needs the developer first, counted and never as a percentage, searched, filtered and dense;
 * Esc puts back the session it covers and Enter opens an objective; the jump palette lists them first; a decision asked
 * and a run ready for review each post one notification, whose click opens the objective at the decision or at Accept,
 * and the run's own turn-ended one is not posted beside it; the card's views show the panes. No real notification is
 * posted: {@link AdeAttention#poster} is a list.
 */
@Tag("fx")
class AdeMissionControlFxTest {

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

    private static List<String> labels(AdeMissionControl mission) {
        return fx(() -> mission.lookupAll(".label").stream()
                .filter(n -> n instanceof Labeled)
                .map(n -> ((Labeled) n).getText())
                .filter(t -> t != null)
                .toList());
    }

    private static List<String> listed(AdeMissionControl mission) {
        return fx(
                () -> mission.list().getItems().stream().map(Objective::outcome).toList());
    }

    private Node focusOwner(AdeSessions sessions) throws Exception {
        return FxTestSupport.callOnFx(() -> fx.ade().stage().getScene().getFocusOwner());
    }

    private static void key(Node target, KeyCode code) throws Exception {
        FxTestSupport.runOnFx(
                () -> target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)));
    }

    @Test
    void missionControlListsWhatNeedsYouFirstAndOpensItAndANotificationLinksToTheDecision() throws Exception {
        AdeSessions sessions = openAde();
        String a = startChat(sessions, "look around #echo");
        Objective payments = make(sessions, a, "Retry payments");
        String b = startChat(sessions, "tidy up #echo");
        Objective docs = make(sessions, b, "Tidy the docs");
        posted.clear();
        clicks.clear();

        // B works and is done: one notification, the objective's, not the turn's own.
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("go on #echo");
            sessions.composer().submit();
        });
        awaitTurn(sessions, b, "go on #echo");
        Await.until(() -> now(sessions, docs.id()).state() == ObjectiveState.REVIEW_READY, "B is ready for review");
        String review = tr("ade.objective.notify.title", "Tidy the docs") + " | " + tr("ade.objective.notify.review");
        Await.until(() -> posted.contains(review), "ready for review is told");
        assertEquals(List.of(review), posted, "one notification: the turn's own is not posted beside it");

        // A's agent asks: told once, with the question.
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools(a));
        assertNotNull(tools);
        McpChats.Reply<String> asked = tools.requestDecision(new McpChats.DecisionAsk(
                "Keep the cache?",
                "",
                List.of(new McpChats.DecisionOption("Keep it", ""), new McpChats.DecisionOption("Drop it", "")),
                1,
                ""));
        assertEquals("d1", asked.value());
        String decision = tr("ade.objective.notify.title", "Retry payments") + " | "
                + tr("ade.objective.notify.decision", "Keep the cache?");
        Await.until(() -> posted.contains(decision), "the decision is told");
        assertEquals(2, posted.size());

        // Mission Control, over B: A first (a decision waits), then B (review); counted, never a percentage.
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.MISSION_CONTROL));
        AdeMissionControl mission = FxTestSupport.callOnFx(sessions::missionControl);
        assertNotNull(mission);
        assertTrue(FxTestSupport.callOnFx(mission::covering));
        assertSame(FxTestSupport.callOnFx(mission::search), focusOwner(sessions), "the keyboard in the search");
        assertEquals(tr("ade.mission.summary", 1, 1, 0, 0), FxTestSupport.callOnFx(mission::summaryText));
        Await.until(() -> listed(mission).equals(List.of("Retry payments", "Tidy the docs")), "A, then B");
        // The rows' cells are made at the next layout pulse.
        Await.until(
                () -> labels(mission).stream().anyMatch(t -> t.contains(tr("ade.mission.decision", "Keep the cache?"))),
                "A's row says what decision waits (C3: its question)");
        List<String> texts = labels(mission);
        assertTrue(texts.stream().noneMatch(t -> t.contains("%")), "no percentages: " + texts);
        // A folder that is no project is named by its own name, not by its sidebar heading's whole path.
        assertTrue(
                texts.stream().anyMatch(t -> t.contains(" · project · "))
                        && texts.stream().noneMatch(t -> t.contains(project.toString())),
                "the folder's own name: " + texts);

        FxTestSupport.runOnFx(() -> mission.search().setText("docs"));
        assertEquals(List.of("Tidy the docs"), listed(mission));
        FxTestSupport.runOnFx(() -> mission.search().setText("no such words"));
        assertEquals(List.of(), listed(mission));
        assertEquals(tr("ade.mission.noMatch", "no such words"), FxTestSupport.callOnFx(mission::emptyText));
        FxTestSupport.runOnFx(() -> {
            mission.search().setText("");
            mission.choose(AdeMissionControl.Filter.REVIEW);
        });
        assertEquals(List.of("Tidy the docs"), listed(mission));
        FxTestSupport.runOnFx(() -> mission.choose(AdeMissionControl.Filter.ALL));
        FxTestSupport.runOnFx(() -> mission.denseSwitch().setSelected(true));
        assertTrue(FxTestSupport.callOnFx(() -> mission.getPseudoClassStates().stream()
                .anyMatch(p -> p.getPseudoClassName().equals("dense"))));

        // Esc puts B back as it was.
        key(FxTestSupport.callOnFx(mission::search), KeyCode.ESCAPE);
        assertFalse(FxTestSupport.callOnFx(mission::covering));
        assertEquals(b, FxTestSupport.callOnFx(sessions::shownId));
        assertNull(FxTestSupport.callOnFx(() -> mission.getScene()), "it is put away");

        // ↓ then Enter opens A: its session, its card open, the keyboard on the card.
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.MISSION_CONTROL));
        key(FxTestSupport.callOnFx(mission::search), KeyCode.DOWN);
        assertSame(FxTestSupport.callOnFx(mission::list), focusOwner(sessions));
        key(FxTestSupport.callOnFx(mission::list), KeyCode.ENTER);
        Await.until(() -> onFx(() -> a.equals(sessions.shownId())), "A shows");
        assertTrue(FxTestSupport.callOnFx(() -> sessions.objectives().expanded(payments.id())));
        Await.until(
                () -> onFx(() -> fx.ade().stage().getScene().getFocusOwner()
                        == sessions.objectiveCard().detailsToggle()),
                "the keyboard on A's card");

        // The card's views show the panes; Overview closes the side pane.
        FxTestSupport.runOnFx(() -> sessions.objectiveCard()
                .workspace()
                .button(AdeObjectiveWorkspace.View.CHANGES)
                .fire());
        assertEquals("diff", FxTestSupport.callOnFx(() -> sessions.sidePanes().shown()));
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectiveWorkspace.View.TESTS.command()));
        assertEquals(
                "runTest", FxTestSupport.callOnFx(() -> sessions.sidePanes().shown()));
        FxTestSupport.runOnFx(() -> sessions.objectiveCard()
                .workspace()
                .button(AdeObjectiveWorkspace.View.OVERVIEW)
                .fire());
        assertNull(FxTestSupport.callOnFx(() -> sessions.sidePanes().shown()), "the side pane closed");

        // The jump palette lists the objectives first, by what needs you; choosing B shows it.
        List<com.editora.ui.PaletteJump.Row> rows =
                FxTestSupport.callOnFx(() -> sessions.jumpSource().sessions());
        assertEquals("jump.objective." + payments.id(), rows.get(0).id());
        assertEquals("jump.objective." + docs.id(), rows.get(1).id());
        FxTestSupport.runOnFx(() -> rows.get(1).run());
        Await.until(() -> onFx(() -> b.equals(sessions.shownId())), "B shows");

        // The decision's notification, clicked: A shows, the keyboard on its recommended option.
        clicks.get(posted.indexOf(decision)).run();
        Await.until(() -> onFx(() -> a.equals(sessions.shownId())), "A shows again");
        Await.until(
                () -> onFx(() -> fx.ade().stage().getScene().getFocusOwner() instanceof Button button
                        && "Drop it".equals(button.getText())),
                "the keyboard on the recommended answer");
        assertTrue(FxTestSupport.callOnFx(() -> !(focusOwner(sessions) instanceof TextInputControl)));

        // B's notification, clicked: B shows, the keyboard on Accept.
        clicks.get(posted.indexOf(review)).run();
        Await.until(() -> onFx(() -> b.equals(sessions.shownId())), "B shows again");
        Await.until(
                () -> onFx(() -> fx.ade().stage().getScene().getFocusOwner()
                        == sessions.objectiveCard().acceptButton()),
                "the keyboard on Accept");
        assertEquals(2, posted.size(), "nothing told twice");

        // Settings say Needs you is off: a decision asked then is not posted.
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setAdeNotifyNeedsYou(Settings.ADE_NOTIFY_OFF));
        assertEquals(
                "d2",
                tools.requestDecision(new McpChats.DecisionAsk("Ship today?", "", List.of(), -1, ""))
                        .value());
        Await.until(() -> now(sessions, payments.id()).pendingDecisions().size() == 2, "the second decision waits");
        Await.until(() -> onFx(() -> sessions.missionControl() != null), "settled"); // one more FX turn
        assertEquals(2, posted.size(), "off: not posted");
    }
}
