package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import javafx.event.Event;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AgentLimits.Tool;
import com.editora.agent.FakeAcpAgent;
import com.editora.mcp.McpChats;
import com.editora.objective.Criterion;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectivePolicy;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.RecipeLoader;
import com.editora.objective.Role;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Recipes worked in order, policies and agent files in the window (C9, docs/design/ade/objectives.md), with a fake
 * agent: what the composer offers and asks, what each run is held to, what is said when a file changed all the same, and
 * the stage the developer moves.
 */
@Tag("fx")
class AdeObjectiveStagesFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        Confirm.answerWith(null);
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

    private AdeSessions openAde() throws Exception {
        System.setProperty(ObjectiveStores.SWITCH, "true");
        Path project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("plan"));
            Map<String, String> modes = new LinkedHashMap<>();
            modes.put("ask", "Ask");
            modes.put("code", "Code");
            modes.put("plan", "Plan");
            s.getAdeKnownModes().put(AcpAgentRegistry.AgentDef.CLAUDE.id(), modes);
            s.getAdeStartModes().put(AcpAgentRegistry.AgentDef.CLAUDE.id(), "ask");
        });
        FxTestSupport.runOnFx(() -> {
            fx.shared.getTrustStore().trust(project); // trusted: the first prompt asks nothing
            com.editora.config.TrustStore.publish(fx.shared.getTrustStore());
            fx.windowManager.openAde(project);
        });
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

    private static KeyEvent enter() {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
    }

    /** Objective {@code id} once {@code accept} takes it, as the store has it. */
    private Objective objective(String id, Predicate<Objective> accept, String what) throws Exception {
        ObjectiveStore store = ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
        try {
            Await.until(() -> store.find(id).filter(accept).isPresent(), what);
        } catch (AssertionError e) {
            throw new AssertionError(what + "; the store has " + store.find(id).map(Objective::budget), e);
        }
        return store.find(id).orElseThrow();
    }

    /** Waits until chat {@code id}'s turn is done with a reply {@code accept} takes; returns it. */
    private static String awaitReply(AdeSessions sessions, String id, Predicate<String> accept) throws Exception {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    AdeChat chat = sessions.chat(id);
                    String reply = chat == null ? null : chat.transcript().lastReply();
                    return r != null
                            && r.status() != SessionRecord.Status.WORKING
                            && chat != null
                            && !chat.transcript().busy()
                            && reply != null
                            && accept.test(reply);
                }),
                "the turn of " + id + " is done");
        return FxTestSupport.callOnFx(() -> sessions.chat(id).transcript().lastReply());
    }

    private Path gitProject() throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
        AdeWaysBackTest.git(project, "init", "-q", "-b", "main");
        AdeWaysBackTest.git(project, "config", "core.autocrlf", "false");
        AdeWaysBackTest.git(project, "config", "user.email", "editora-test@example.invalid");
        AdeWaysBackTest.git(project, "config", "user.name", "Editora Test");
        AdeWaysBackTest.git(project, "config", "commit.gpgsign", "false");
        Files.writeString(project.resolve("Parser.java"), "class Parser {}\n");
        AdeWaysBackTest.git(project, "add", ".");
        AdeWaysBackTest.git(project, "commit", "-q", "-m", "first");
        return project;
    }

    /** Plan, held to reading; then a free build. */
    private static final String FEATURE = """
            {"version": 2, "name": "Feature", "stages": [
              {"title": "Agree on the plan", "tools": [], "artifacts": ["docs/plan.md"],
               "signOff": "The developer approved the plan"},
              {"title": "Build the change"}]}
            """;

    private static final String POLICY = """
            {"version": 1, "name": "Engineering", "autonomy": "collaborative", "protect": ["Parser.java"]}
            """;

    private static final String TESTER = """
            {"version": 1, "name": "Careful tester", "role": "tester", "instructions": "Write the failing case first.",
             "tools": ["run"]}
            """;

    private static final String LEAD = """
            {"version": 1, "name": "House style", "role": "implementer", "instructions": "Small commits."}
            """;

    private static MenuItem row(List<MenuItem> items, String file) {
        return items.stream()
                .filter(i -> file.equals(i.getProperties().get("editora.recipe.file")))
                .findFirst()
                .orElseThrow();
    }

    private static List<MenuItem> sub(AdeObjectiveComposer composer, String key) {
        return composer.recipeChip.getItems().stream()
                .filter(i -> i.getProperties().containsKey(key))
                .map(i -> ((Menu) i).getItems())
                .findFirst()
                .orElseThrow();
    }

    private static void write(Path project, String folder, String file, String text) throws Exception {
        Files.writeString(Files.createDirectories(project.resolve(folder)).resolve(file), text);
    }

    @Test
    void aRunIsHeldToItsStagePoliciesAndAgentFile() throws Exception {
        Path project = gitProject();
        write(project, RecipeLoader.FOLDER, "feature.json", FEATURE);
        write(project, RecipeLoader.POLICIES, "engineering.json", POLICY);
        write(project, RecipeLoader.AGENTS, "lead.json", LEAD);
        write(project, RecipeLoader.AGENTS, "tester.json", TESTER);
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return true;
        });
        AdeSessions sessions = openAde();
        AdeObjectiveComposer composer = FxTestSupport.callOnFx(() -> {
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            AdeObjectiveComposer c = sessions.startScreen().objective;
            assertNotNull(c);
            c.toggle.fire();
            return c;
        });
        Await.until(
                () -> onFx(() -> composer.recipeChip.getItems().stream()
                        .anyMatch(i -> i.getProperties().containsKey("editora.recipe.policies"))),
                "the project's policies listed");

        // Each is asked about once, with every word it holds the agents to.
        FxTestSupport.runOnFx(() -> {
            composer.autonomy(ObjectivePolicy.Autonomy.AUTONOMOUS);
            row(composer.recipeChip.getItems(), "feature.json").fire();
            CheckMenuItem policy = (CheckMenuItem) row(sub(composer, "editora.recipe.policies"), "engineering.json");
            assertFalse(policy.isSelected(), "not approved yet: not chosen by itself");
            policy.fire();
            List<MenuItem> leads = sub(composer, "editora.recipe.leads");
            assertEquals(2, leads.size(), "no agent file, and the implementer's: the tester's is for Add Role");
            row(leads, "lead.json").fire();
        });
        assertEquals(3, asked.size());
        assertTrue(asked.get(0).message().contains(tr("ade.recipe.ask.stagesOrdered")));
        assertTrue(asked.get(0).message().contains(tr("ade.recipe.ask.toolsNone")));
        assertTrue(asked.get(0).message().contains(tr("ade.recipe.ask.artifact", "docs/plan.md")));
        assertTrue(asked.get(1).message().contains(tr("ade.recipe.ask.protect", "Parser.java")));
        assertTrue(asked.get(2).message().contains("Small commits."));
        FxTestSupport.runOnFx(() -> {
            assertEquals(ObjectivePolicy.Autonomy.COLLABORATIVE, composer.autonomy(), "the policy caps it");
            assertEquals(
                    tr("ade.recipe.chipPolicies", tr("ade.recipe.chipChosen", "Feature"), 1),
                    composer.recipeChip.getText());
            composer.autonomy(ObjectivePolicy.Autonomy.COLLABORATIVE);
        });

        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            screen.input.setText("Fix the parser");
            Event.fireEvent(screen.input, enter());
        });
        Await.until(
                () -> onFx(() -> sessions.shownId() != null && sessions.chat(sessions.shownId()) != null),
                "the lead started and shows");
        String lead = FxTestSupport.callOnFx(sessions::shownId);
        String first = awaitReply(sessions, lead, r -> r.contains("Fix the parser"));
        assertTrue(first.contains("You are in stage 1 of 2, \"Agree on the plan\", now"), first);
        assertTrue(first.contains("no agent changes Parser.java"), first);
        assertTrue(first.contains("Small commits."), first);
        String id =
                FxTestSupport.callOnFx(() -> sessions.objectives().openFor(lead).id());
        Path work = FxTestSupport.callOnFx(
                () -> AdeChat.folderOf(sessions.catalog().find(lead).orElseThrow()));

        // Held: by its MCP tools, and where it writes a file through Editora.
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools(lead));
        String no = tools.limited(Tool.EDIT, work, work.resolve("New.java"));
        assertNotNull(no);
        assertTrue(no.contains("stage 1 of 2"), no);
        AgentSession session = FxTestSupport.callOnFx(() -> sessions.chat(lead).agentSession());
        IOException refused = assertThrows(
                IOException.class,
                () -> session.writeTextFile(work.resolve("New.java").toString(), "x"));
        assertTrue(refused.getMessage().contains("stage 1 of 2"), refused.getMessage());
        assertFalse(Files.exists(work.resolve("New.java")));

        // Its plan approved: the stage still waits for the developer's sign-off, which is said, not taken as given.
        Await.until(() -> onFx(() -> sessions.chat(lead).transcript().planWaits()), "its plan waits for an answer");
        Await.until(
                () -> onFx(() -> {
                    fx.ade().registry().run(AdeSessions.APPROVE_PLAN); // takes no answer in its first moments
                    return !sessions.chat(lead).transcript().planWaits();
                }),
                "the plan approved");
        Await.until(
                () -> onFx(() -> tr("ade.objective.limits.signOffWaits", 1, "The developer approved the plan")
                        .equals(fx.ade().echoText())),
                "what the stage still waits for is said");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.objective.limits.showCriteria"), fx.ade().echoActionText());
            fx.ade().fireEchoAction();
        });
        Await.until(
                () -> onFx(() -> AdeObjectiveWorkspace.View.TESTS.pane.equals(
                        sessions.sidePanes().shown())),
                "the criteria shown, to be marked there");
        assertFalse(FxTestSupport.callOnFx(() -> sessions.objectives()
                .openFor(lead)
                .criterion("c2")
                .orElseThrow()
                .met()));

        // Changed all the same, by its own shell: said and logged, and the file the stage asks for is looked for.
        FxTestSupport.runOnFx(() -> sessions.send("plan #steps[Plan] #disk[docs/plan.md=the plan]"));
        awaitReply(sessions, lead, r -> r.contains("plan #steps"));
        ObjectiveStore store = ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
        Await.until(
                () -> onFx(() -> store.events(id).stream().anyMatch(e -> e.kind() == ObjectiveEvent.Kind.BREACH)),
                "the change the stage does not permit is logged");
        Objective planned = objective(
                id, o -> o.criterion("c1").orElseThrow().met(), "the file the stage leaves is found as the turn ends");
        assertEquals(
                Criterion.Kind.ARTIFACT, planned.criterion("c1").orElseThrow().kind());
        assertEquals(0, planned.recipe().at(), "the sign-off is still to come");

        // Signed off: the next stage, told with the next prompt; the policy holds on.
        String waits = tr("ade.objective.limits.signOffWaits", 1, "The developer approved the plan");
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().heard(lead, new TranscriptEvent.PlanAnswered(1, TranscriptEvent.PlanOutcome.APPROVE));
            assertEquals(waits, fx.ade().echoText());
            sessions.objectives().setCriterion(sessions.objectives().openFor(lead), "c2", true);
        });
        objective(id, o -> o.recipe().at() == 1, "the gate is open");
        Await.until(
                () -> onFx(() -> !waits.equals(fx.ade().echoText())), "given, it is no longer said to be waited for");
        Await.until(
                () -> onFx(() -> tools.limited(Tool.EDIT, work, work.resolve("New.java")) == null),
                "the build stage limits no tool");
        String kept = tools.limited(Tool.EDIT, work, work.resolve("Parser.java"));
        assertNotNull(kept);
        assertTrue(kept.contains("Engineering"), kept);
        FxTestSupport.runOnFx(() -> sessions.send("Go on"));
        String next = awaitReply(sessions, lead, r -> r.contains("Go on"));
        assertTrue(next.contains("You are in stage 2 of 2, \"Build the change\", now"), next);

        // The developer sends it back from the Plan pane.
        FxTestSupport.runOnFx(() -> sessions.objectives().setExpanded(id, true));
        Await.until(
                () -> onFx(() -> !sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN)
                        .recipeLines()
                        .isEmpty()),
                "the Plan view shows the recipe");
        assertTrue(FxTestSupport.callOnFx(() ->
                        sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN).recipeLines())
                .containsAll(List.of(
                        "✓  1. Agree on the plan",
                        "▸  2. Build the change",
                        tr("ade.objective.recipe.policies", "Engineering"),
                        tr("ade.objective.recipe.lead", "House style"))));
        FxTestSupport.runOnFx(() -> {
            MenuButton stages = AdeObjectiveSection.recipeRows(
                            sessions.objectives().openFor(lead),
                            place -> sessions.objectives()
                                    .setStage(sessions.objectives().openFor(lead), place))
                    .getChildren()
                    .stream()
                    .filter(MenuButton.class::isInstance)
                    .map(MenuButton.class::cast)
                    .findFirst()
                    .orElseThrow();
            assertEquals(tr("ade.objective.recipe.stageOf", 2, 2), stages.getText());
            stages.getItems().getFirst().fire();
        });
        Objective back = objective(id, o -> o.recipe().at() == 0, "sent back");
        assertTrue(back.recipe().since() > 0);

        // A tester by the project's agent file: told its words, held to its tools whatever the stage permits.
        FxTestSupport.runOnFx(
                () -> sessions.objectives().setStage(sessions.objectives().openFor(lead), 1));
        objective(id, o -> o.recipe().at() == 1, "sent on again");
        AdeObjectiveCard card = FxTestSupport.callOnFx(sessions::objectiveCard);
        Callable<List<MenuItem>> testers = () -> ((Menu) card.addRoleMenu().getItems().stream()
                        .filter(i -> i.getText().equals(AdeObjectiveCard.roleName(Role.Kind.TESTER)))
                        .findFirst()
                        .orElseThrow())
                .getItems();
        FxTestSupport.runOnFx(() -> card.addRoleMenu().getOnShowing().handle(null));
        Await.until(
                () -> onFx(() -> testers.call().stream()
                        .anyMatch(i -> "tester.json".equals(i.getProperties().get("editora.recipe.file")))),
                "the project's tester offered");
        FxTestSupport.runOnFx(() -> {
            try {
                row(testers.call(), "tester.json").fire();
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        assertEquals(4, asked.size(), "asked once, as a recipe is");
        Objective staffed = objective(id, o -> o.roles().size() == 1, "the tester kept");
        String tester = staffed.roles().getFirst().runId();
        String told = awaitReply(sessions, tester, r -> r.contains("## Your role: tester"));
        assertTrue(told.contains("Write the failing case first."), told);
        McpChats.Sessions its = FxTestSupport.callOnFx(() -> sessions.sessionTools(tester));
        assertNotNull(its.limited(Tool.EDIT, null, null));
        assertNull(its.limited(Tool.RUN, null, null));
        assertNull(
                tools.limited(Tool.EDIT, work, work.resolve("New.java")), "the lead is not held to the tester's file");
    }
}
