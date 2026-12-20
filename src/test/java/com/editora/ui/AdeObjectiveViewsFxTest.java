package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.scene.Node;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.ObjectiveViewState;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The objective's own views (C1, docs/design/ade/comparison-plan.md, E1): the Plan, Diff, Run and History panes each
 * show the objective's part at their top while the session shown belongs to an objective, and none for a session that
 * has none; the card keeps its header, the views, one status line and the actions, and no criteria, plan, review or
 * events of its own; the Changes view counts the lines since the base; the open card and Mission Control's filter and
 * dense list are kept across a restart of the window.
 */
@Tag("fx")
class AdeObjectiveViewsFxTest {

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

    private void start() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q");
        git(project, "config", "user.email", "t@example.com");
        git(project, "config", "user.name", "T");
        git(project, "config", "commit.gpgsign", "false");
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("src/Retry.java"), "v0\n");
        Files.writeString(project.resolve("README.md"), "readme\n");
        git(project, "add", "-A");
        git(project, "commit", "-q", "-m", "init");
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

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static <T> T fxGet(Callable<T> get) {
        try {
            return FxTestSupport.callOnFx(get);
        } catch (Exception e) {
            throw new AssertionError(e);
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

    private static void turn(AdeSessions sessions, String id, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(prompt);
            sessions.composer().submit();
        });
        awaitTurn(sessions, id, prompt);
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

    /** Makes an objective of chat {@code id}, with two criteria; returns its id. */
    private String makeObjective(AdeSessions sessions, String id) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask = (draft, making) ->
                    Optional.of(new AdeObjectives.Draft("Retry payments", List.of("retries work", "docs updated")));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        return FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
    }

    @Test
    void eachPaneShowsTheObjectivesPartTheCardKeepsOnlyItsLineAndAChatWithoutOneShowsNone() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String plain = startChat(sessions, "plain #echo");
        awaitTurn(sessions, plain, "plain #echo");
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        String oid = makeObjective(sessions, id);
        FxTestSupport.runOnFx(() -> sessions.objectives().setExpanded(oid, true));
        turn(
                sessions,
                id,
                "go #steps[Add a retry=in_progress|Write the docs] #disk[src/Retry.java=v1|src/RetryTest.java=t1]");
        Await.until(() -> find(oid).review().turns().size() == 1, "the turn kept for review");

        // Each view is its pane's objective part, at the pane's top, over what the pane shows of the session.
        for (AdeObjectiveWorkspace.View v : List.of(
                AdeObjectiveWorkspace.View.PLAN,
                AdeObjectiveWorkspace.View.CHANGES,
                AdeObjectiveWorkspace.View.TESTS,
                AdeObjectiveWorkspace.View.CONTEXT,
                AdeObjectiveWorkspace.View.ACTIVITY)) {
            FxTestSupport.runOnFx(() -> {
                AdeObjectiveCard card = sessions.objectiveCard();
                card.workspace().button(v).fire(); // the card's views bar
            });
            Await.until(() -> onFx(() -> v.pane.equals(sessions.sidePanes().shown())), v + "'s pane shows");
            AdeObjectiveSection part = fxGet(() -> sessions.objectiveSection(v));
            Await.until(
                    () -> onFx(() -> part.getScene() != null && part.isVisible() && part.shown() != null),
                    v + "'s objective part shows in its pane");
            assertEquals(oid, fxGet(() -> part.shown().id()));
            assertTrue(
                    fxGet(() -> part.lookupAll(".ade-objective-outcome").stream()
                            .anyMatch(n -> n instanceof javafx.scene.control.Label l
                                    && l.getText().equals("Retry payments"))),
                    v + " names the objective");
            assertTrue(
                    fxGet(() -> {
                        Node parent = part.getParent();
                        return parent instanceof javafx.scene.layout.BorderPane b && b.getTop() == part;
                    }),
                    v + "'s part is over the pane's own view");
        }
        AdeObjectiveSection plan = fxGet(() -> sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN));
        Await.until(() -> onFx(() -> plan.stepRows().size() == 2), "the Plan view lists the steps");
        AdeObjectiveSection tests = fxGet(() -> sessions.objectiveView(AdeObjectiveWorkspace.View.TESTS));
        Await.until(
                () -> onFx(() -> tests.lookupAll(".ade-objective-criterion").size() == 2),
                "the Tests view lists the criteria");
        AdeObjectiveSection activity = fxGet(() -> sessions.objectiveView(AdeObjectiveWorkspace.View.ACTIVITY));
        Await.until(() -> onFx(() -> !activity.eventLines().isEmpty()), "the Activity view lists the events");
        assertTrue(
                fxGet(() -> activity.eventLines().getLast()).endsWith(tr("ade.objective.event.created")),
                "newest first: the objective's making is the last line");

        // The Changes view's header: files, lines since the base, the newest test run.
        AdeObjectiveSection changes = fxGet(() -> sessions.objectiveView(AdeObjectiveWorkspace.View.CHANGES));
        assertNotNull(find(oid).base().tree(), "the base kept as its first brief went");
        Await.until(
                () -> onFx(() -> changes.changesText()
                        .equals(String.join(
                                " · ",
                                tr("ade.objective.changes.files", 2),
                                tr("ade.objective.changes.lines", 2, 1),
                                tr("ade.objective.changes.noTests")))),
                "the Changes header counts 2 files, +2 −1 (src/Retry.java +1 −1, the new test +1)");
        Await.until(
                () -> onFx(() ->
                        changes.review().countText("step:s1").equals(tr("ade.objective.review.filesLines", 2, 2, 1))),
                "the group counts its lines too");

        // The card: its line, the views, one status line and the actions; nothing the panes show.
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveCard card = sessions.objectiveCard();
            for (String moved : List.of(
                    ".ade-objective-criterion",
                    ".ade-objective-step-row",
                    ".ade-objective-review",
                    ".ade-objective-event",
                    ".ade-objective-evidence")) {
                assertTrue(card.lookupAll(moved).isEmpty(), "the card has no " + moved + " now");
            }
            assertTrue(
                    card.statusText()
                            .startsWith(tr(
                                    "ade.objective.policy",
                                    AdeObjectives.autonomyName(
                                            find(oid).policy().autonomy()))),
                    "one status line: " + card.statusText());
        });

        // A session that has no objective: the panes show none.
        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(plain)));
        Await.until(
                () -> onFx(() -> !sessions.objectiveSection(AdeObjectiveWorkspace.View.CHANGES)
                        .isVisible()),
                "a session with no objective: no objective part");
        assertNull(fxGet(
                () -> sessions.objectiveSection(AdeObjectiveWorkspace.View.PLAN).shown()));
    }

    @Test
    void theOpenCardAndMissionControlsFilterAndDenseListAreKeptAcrossARestart() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        String oid = makeObjective(sessions, id);
        FxTestSupport.runOnFx(() -> {
            if (!sessions.objectives().expanded(oid)) {
                sessions.objectives().setExpanded(oid, true);
            }
            sessions.showMissionControl();
        });
        AdeMissionControl mission = fxGet(() -> sessions.missionControl());
        FxTestSupport.runOnFx(() -> {
            mission.choose(AdeMissionControl.Filter.REVIEW);
            mission.denseSwitch().setSelected(true);
        });
        Path config = dir.resolve("config");
        Await.until(
                () -> {
                    ObjectiveViewState.View kept = new ObjectiveViewState(config).get(); // read from the disk
                    return kept.open().contains(oid) && kept.filter().equals("REVIEW") && kept.dense();
                },
                "the open card, the filter and the dense list written");

        // The window closed and opened again: a new window reads them back.
        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.ade();
            ade.saveForQuit();
            ade.stage().close();
        });
        Await.until(() -> onFx(() -> fx.ade() == null || !fx.ade().stage().isShowing()), "the window closed");
        AdeSessions again = openAde();
        assertTrue(again != sessions, "a new window");
        Await.until(() -> onFx(() -> again.objectives().expanded(oid)), "the card open again");
        FxTestSupport.runOnFx(again::showMissionControl);
        AdeMissionControl reopened = fxGet(() -> again.missionControl());
        assertEquals(AdeMissionControl.Filter.REVIEW, fxGet(reopened::filter));
        assertTrue(fxGet(() -> reopened.denseSwitch().isSelected()), "the dense list kept");
        assertFalse(mission == reopened, "Mission Control made anew");
    }

    private static String git(Path dir, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
