package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.event.Event;
import javafx.scene.control.Button;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.mcp.McpChats;
import com.editora.objective.Budget;
import com.editora.objective.Criterion;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.RecipeLoader;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a glance should tell, end to end in the ADE window with the fake ACP agent (C3,
 * docs/design/ade/comparison-plan.md): the card's branch, changed files and context; criteria the lead's agent
 * suggests, each added or dropped on the card; the composer's Budget chip, and its Recipe chip with none to choose,
 * which creates one; and Mission Control's rows with the files changed, the decision that waits and how an objective
 * ended.
 */
@Tag("fx")
class AdeObjectiveGlanceFxTest {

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
        Dialogs.answerWith(null);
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
        git(project, "init", "-q");
        git(project, "config", "user.email", "t@example.com");
        git(project, "config", "user.name", "T");
        git(project, "config", "commit.gpgsign", "false");
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("src/Retry.java"), "v0\n");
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

    /** Starts a session for objective {@code outcome} (no criteria), its first prompt {@code prompt}. */
    private String startFor(AdeSessions sessions, String outcome, String prompt, boolean worktree, String branch)
            throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt, worktree, branch)
                            .withObjective(new AdeObjectives.Draft(outcome, List.of())));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(
                        () -> sessions.shownId() != null && !sessions.shownId().equals(before)),
                "the session for '" + outcome + "' shows");
        return FxTestSupport.callOnFx(sessions::shownId);
    }

    /** Waits until chat {@code id}'s turn of {@code prompt} is done. */
    private static void awaitTurn(AdeSessions sessions, String id, String prompt) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    AdeChat chat = sessions.chat(id);
                    return r != null
                            && r.status() == SessionRecord.Status.DONE
                            && chat != null
                            && !chat.transcript().busy()
                            && chat.transcript().entries().stream()
                                    .anyMatch(e -> e instanceof com.editora.session.TranscriptEvent.UserPrompt p
                                            && p.text().equals(prompt));
                }),
                "the turn of '" + prompt + "' is done");
    }

    /** Sends {@code prompt} to the shown session and waits for its turn. */
    private static void send(AdeSessions sessions, String id, String prompt) throws Exception {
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

    private Objective objectiveOf(String chatId) throws Exception {
        Await.until(() -> store().openFor(chatId).isPresent(), "the objective of " + chatId + " stored");
        return store().openFor(chatId).orElseThrow();
    }

    private void awaitState(String objectiveId, ObjectiveState state, String what) throws InterruptedException {
        Await.until(() -> store().find(objectiveId).orElseThrow().state() == state, what);
    }

    @Test
    void theCardTellsTheBranchTheFilesChangedAndTheContext() throws Exception {
        AdeSessions sessions = openAde();
        String chat = startFor(sessions, "Retry payments", "first #echo", true, "obj-glance");
        awaitTurn(sessions, chat, "first #echo");
        String id = objectiveOf(chat).id();
        AdeObjectiveCard card = fxGet(sessions::objectiveCard);
        assertNotNull(card);
        Await.until(() -> onFx(() -> card.glanceText().contains("obj-glance")), "the card names its branch");

        send(sessions, chat, "fix #steps[Fix it=completed] #disk[src/Retry.java=v1]");
        Await.until(
                () -> store().find(id).orElseThrow().review().files().equals(List.of("src/Retry.java")),
                "its turn's file recorded");
        Await.until(
                () -> onFx(() -> card.glanceText().contains(tr("ade.objective.changes.files", 1))),
                "the card counts the file changed");

        send(sessions, chat, "how full #usage");
        Await.until(
                () -> onFx(() -> card.glanceText().contains(tr("ade.objective.glance.context", 90))),
                "the card says how full its lead's context is: " + fxGet(card::glanceText));
        assertEquals(
                String.join(
                        " · ",
                        fxGet(() -> sessions.catalog().find(chat).orElseThrow().branch()),
                        tr("ade.objective.changes.files", 1),
                        tr("ade.objective.glance.context", 90)),
                fxGet(card::glanceText));
    }

    @Test
    void theLeadSuggestsCriteriaAndTheDeveloperAddsOrDropsEach() throws Exception {
        AdeSessions sessions = openAde();
        String chat = startFor(sessions, "Retry payments", "first #echo", false, "");
        awaitTurn(sessions, chat, "first #echo");
        String id = objectiveOf(chat).id();
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools(chat));
        assertNotNull(tools);

        McpChats.Reply<Integer> said = tools.suggestCriteria(
                List.of("Retries are logged", "A failed retry is reported", "Retries are logged"));
        assertEquals(2, said.value(), "two new suggestions, the repeat skipped");
        assertEquals(
                List.of("Retries are logged", "A failed retry is reported"),
                store().find(id).orElseThrow().suggested());
        assertEquals(0, tools.suggestCriteria(List.of("Retries are logged")).value(), "nothing new the second time");
        assertTrue(store().find(id).orElseThrow().criteria().isEmpty(), "a suggestion is not a criterion yet");

        AdeObjectiveCard card = fxGet(sessions::objectiveCard);
        Await.until(() -> onFx(() -> card.suggestionRows().size() == 2), "the card lists both, to add or drop");
        assertTrue(fxGet(() -> card.suggestionRows().getFirst().isVisible()));

        int revision = store().find(id).orElseThrow().revision();
        FxTestSupport.runOnFx(() -> button(card.suggestionRows().getFirst(), tr("ade.objective.suggested.add"))
                .fire());
        Await.until(() -> !store().find(id).orElseThrow().criteria().isEmpty(), "the added one is a criterion");
        Objective added = store().find(id).orElseThrow();
        assertEquals(
                List.of("Retries are logged"),
                added.criteria().stream().map(Criterion::text).toList());
        assertEquals(Criterion.Kind.MANUAL, added.criteria().getFirst().kind());
        assertEquals(revision + 1, added.revision(), "adding one revises the objective, as an edit does");
        assertEquals(List.of("A failed retry is reported"), added.suggested());
        Await.until(() -> onFx(() -> card.suggestionRows().size() == 1), "one left on the card");

        FxTestSupport.runOnFx(() -> button(card.suggestionRows().getFirst(), tr("ade.objective.suggested.drop"))
                .fire());
        Await.until(() -> store().find(id).orElseThrow().suggested().isEmpty(), "the dropped one is gone");
        assertEquals(1, store().find(id).orElseThrow().criteria().size(), "dropping adds nothing");
        Await.until(() -> onFx(() -> card.suggestionRows().isEmpty()), "the card has none left to show");
        List<ObjectiveEvent.Kind> kinds =
                store().events(id).stream().map(ObjectiveEvent::kind).toList();
        assertTrue(
                kinds.containsAll(List.of(
                        ObjectiveEvent.Kind.SUGGESTED,
                        ObjectiveEvent.Kind.SUGGESTION_ADDED,
                        ObjectiveEvent.Kind.SUGGESTION_DROPPED)),
                kinds.toString());

        // Its next prompt carries the brief again, the added criterion in it.
        send(sessions, chat, "go on #echo");
        assertTrue(
                fxGet(() -> sessions.chat(chat).transcript().lastReply()).contains("c1: Retries are logged"),
                "the agent got the added criterion in its brief");
    }

    @Test
    void theComposerSetsABudgetAndCreatesARecipeWhenThereIsNone() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = null;
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            AdeObjectiveComposer composer = sessions.startScreen().objective;
            assertNotNull(composer);
            composer.toggle.fire();
        });
        AdeObjectiveComposer composer = fxGet(() -> sessions.startScreen().objective);
        // No recipe in the project: the chip shows anyway, offering to create one.
        Await.until(
                () -> onFx(() -> composer.recipeChip.isVisible()
                        && composer.recipeChip.getItems().stream()
                                .anyMatch(i -> tr("ade.recipe.createOne").equals(i.getText()))),
                "the Recipe chip offers to create one");
        assertTrue(fxGet(() -> composer.budgetChip.isVisible()), "the Budget chip beside it");
        assertEquals(tr("ade.objective.budget.chip"), fxGet(composer.budgetChip::getText), "no limits yet");

        // No IDE window open, as when the ADE was started alone (--harness), and a new window's session read on a
        // thread, as the app reads it: the file still opens, once that window is built.
        FxTestSupport.runOnFx(() -> {
            assertTrue(fx.windowManager.requestClose(fx.controller));
            fx.windowManager.sessionReads = read -> Thread.ofVirtual().start(read);
        });
        assertEquals(
                0,
                fxGet(() -> FxTestSupport.<List<?>>field(fx.windowManager, "windows")
                        .size()));
        FxTestSupport.runOnFx(() -> {
            MenuItem create = composer.recipeChip.getItems().stream()
                    .filter(i -> tr("ade.recipe.createOne").equals(i.getText()))
                    .findFirst()
                    .orElseThrow();
            create.fire();
        });
        Path starter = project.resolve(RecipeLoader.FOLDER).resolve("feature.json");
        Await.until(() -> Files.isRegularFile(starter), "a starter recipe written in the project");
        Await.until(
                () -> onFx(() -> composer.recipeChip.getItems().stream()
                        .anyMatch(i -> "feature.json".equals(i.getProperties().get("editora.recipe.file")))),
                "the chip lists it once written");
        assertTrue(
                fxGet(() -> composer.recipeChip.getItems().stream()
                        .noneMatch(i -> tr("ade.recipe.createOne").equals(i.getText()))),
                "no create row once the project has one");
        // Opened to be edited, in an IDE window on its project (found by hand: the window opened, the file did not).
        Await.until(
                () -> onFx(() -> FxTestSupport.<List<?>>field(fx.windowManager, "windows").stream()
                        .map(h -> FxTestSupport.<MainController>field(h, "controller"))
                        .anyMatch(c -> c.tabForPath(starter) != null)),
                "the starter open in the IDE");

        FxTestSupport.runOnFx(() -> {
            composer.askBudget = was -> Optional.of(new double[] {20, 0, 5});
            composer.budgetChip.fire();
        });
        assertEquals(
                tr("ade.objective.budget.chipSet", tr("ade.objective.budget.chip.turns", 20) + " · $5.00"),
                fxGet(composer.budgetChip::getText));

        String before = fxGet(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            screen.input.setText("Retry card payments #echo");
            Event.fireEvent(screen.input, enter());
        });
        Await.until(
                () -> onFx(() -> sessions.shownId() != null
                        && !sessions.shownId().equals(before)
                        && sessions.chat(sessions.shownId()) != null),
                "the session started and shows");
        String chat = fxGet(sessions::shownId);
        Objective o = objectiveOf(chat);
        Budget b = o.budget();
        assertEquals(20, b.maxTurns());
        assertEquals(0, b.maxMinutes());
        assertEquals(5.0, b.maxCost());
        assertTrue(
                store().events(o.id()).stream().anyMatch(e -> e.kind() == ObjectiveEvent.Kind.BUDGET_SET),
                "its limits are in its log from the start");
        assertEquals(
                tr("ade.objective.budget.chip"),
                fxGet(composer.budgetChip::getText),
                "the next objective starts with no limits");
    }

    @Test
    void missionControlTellsTheFilesTheDecisionAndHowItEnded() throws Exception {
        AdeSessions sessions = openAde();
        String a = startFor(
                sessions, "Retry payments", "fix #steps[Fix it=completed] #disk[src/Retry.java=v1]", false, "");
        awaitTurn(sessions, a, "fix #steps[Fix it=completed] #disk[src/Retry.java=v1]");
        String idA = objectiveOf(a).id();
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools(a));
        assertNotNull(tools);
        String question = "Should a retry keep its state in the database, or in a cache that a restart loses?";
        McpChats.Reply<String> asked = tools.requestDecision(new McpChats.DecisionAsk(
                question,
                "",
                List.of(new McpChats.DecisionOption("Database", ""), new McpChats.DecisionOption("Cache", "")),
                0,
                ""));
        assertNotNull(asked.value());

        String b = startFor(sessions, "Log retries", "first #echo", true, "obj-pr");
        awaitTurn(sessions, b, "first #echo");
        String idB = objectiveOf(b).id();
        awaitState(idB, ObjectiveState.REVIEW_READY, "its run finished");
        store().apply(
                        idB,
                        new ObjectiveCommand.Integrate(ObjectiveCommand.Integration.PR, false),
                        System.currentTimeMillis());
        awaitState(idB, ObjectiveState.INTEGRATING, "integrating while the pull request is opened");
        FxTestSupport.runOnFx(() -> sessions.update(b, x -> x.withPullRequest(12, "github")));
        awaitState(idB, ObjectiveState.COMPLETED, "completed once the pull request exists");
        assertEquals(
                Objective.Reasons.PR_OPENED, store().find(idB).orElseThrow().stateReason());

        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.MISSION_CONTROL));
        AdeMissionControl mission = fxGet(sessions::missionControl);
        assertNotNull(mission);
        String files = tr("ade.objective.changes.files", 1);
        String decision = tr("ade.mission.decision", AdeMissionControl.shortQuestion(question));
        Await.until(
                () -> onFx(() -> rowOf(mission, "Retry payments").contains(files)
                        && rowOf(mission, "Retry payments").contains(decision)),
                "A's row counts its file and says what it waits on: " + fxGet(() -> rowOf(mission, "Retry payments")));
        assertTrue(decision.endsWith("…"), "a long question is cut: " + decision);
        String ended = tr("ade.objective.state.COMPLETED") + " · " + tr("ade.objective.reason.prOpened") + " · "
                + tr("ade.mission.pr", 12);
        Await.until(
                () -> onFx(() -> rowOf(mission, "Log retries").startsWith(ended)),
                "B's row says how it ended: " + fxGet(() -> rowOf(mission, "Log retries")));
        // However long a row, the list is as wide as the window: it never scrolls sideways.
        FxTestSupport.runOnFx(() -> fx.ade().stage().setWidth(900));
        FxTestSupport.drainFx();
        FxTestSupport.drainFx();
        assertTrue(
                fxGet(() -> mission.list().lookupAll(".scroll-bar").stream()
                        .noneMatch(n -> n instanceof javafx.scene.control.ScrollBar bar
                                && bar.getOrientation() == javafx.geometry.Orientation.HORIZONTAL
                                && bar.isVisible())),
                "no sideways scroll in Mission Control");
    }

    /** The detail line of Mission Control's row for {@code outcome}, or "" while it is not listed. */
    private static String rowOf(AdeMissionControl mission, String outcome) {
        for (Objective o : mission.list().getItems()) {
            if (o.outcome().equals(outcome)) {
                return mission.detailOf(o);
            }
        }
        return "";
    }

    /** The button of {@code row} that says {@code text}. */
    private static Button button(javafx.scene.layout.HBox row, String text) {
        return row.getChildren().stream()
                .filter(n -> n instanceof Button b && text.equals(b.getText()))
                .map(Button.class::cast)
                .findFirst()
                .orElseThrow();
    }

    private static KeyEvent enter() {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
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
