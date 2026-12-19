package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import javafx.event.Event;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectivePolicy;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.Role;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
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
 * The developer's control of an objective's plan end to end (C5, docs/design/ade/comparison-plan.md), with the fake ACP
 * agent in a Git folder: a step is added, cancelled and moved from its menu, each a revision of theirs; Tell the Lead
 * has the lead hear of all of them at once; its tool is refused until it has; a step its turn completed keeps that
 * turn, shown in the Diff pane; and a plan whose steps wait for others shows as a graph with the same menus.
 */
@Tag("fx")
class AdeObjectivePlanEditsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;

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

    private AdeSessions openAde() throws Exception {
        System.setProperty(ObjectiveStores.SWITCH, "true");
        Path project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q");
        git(project, "config", "user.email", "t@example.com");
        git(project, "config", "user.name", "T");
        git(project, "config", "commit.gpgsign", "false");
        Files.writeString(project.resolve("Parser.java"), "class Parser {}\n");
        git(project, "add", "-A");
        git(project, "commit", "-q", "-m", "init");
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

    /** The card's Add Role row for {@code kind}, read as the menu opens: its first, the lead's model, or {@code model}. */
    private static MenuItem addRow(AdeObjectiveCard card, Role.Kind kind, String model) {
        card.addRoleMenu().getOnShowing().handle(null);
        Menu menu = (Menu) card.addRoleMenu().getItems().stream()
                .filter(i -> i.getText().equals(AdeObjectiveCard.roleName(kind)))
                .findFirst()
                .orElseThrow();
        return model.isEmpty()
                ? menu.getItems().getFirst()
                : menu.getItems().stream()
                        .filter(i -> model.equals(i.getProperties().get("editora.model")))
                        .findFirst()
                        .orElseThrow();
    }

    /** The side session of {@code lead} the window has, other than {@code not}. */
    private static Optional<String> childOf(AdeSessions sessions, String lead, List<String> not) {
        SessionCatalog catalog = sessions.catalog();
        if (catalog == null) {
            return Optional.empty();
        }
        return catalog.family(lead).stream()
                .filter(r -> lead.equals(r.parentId()) && !not.contains(r.id()))
                .map(SessionRecord::id)
                .findFirst();
    }

    private static String git(Path dir, String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }

    private AdeObjectivePlan plan(AdeSessions sessions) {
        return sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN).plan();
    }

    /** Runs step {@code id}'s menu row {@code key}. */
    private void choose(AdeSessions sessions, String id, String key) throws Exception {
        FxTestSupport.runOnFx(() -> row(sessions, id, key).fire());
    }

    private MenuItem row(AdeSessions sessions, String id, String key) {
        return plan(sessions).itemsOf(id).stream()
                .filter(i -> tr(key).equals(i.getText()))
                .findFirst()
                .orElseThrow();
    }

    private static List<String> live(Objective o) {
        return o.plan().live().stream().map(s -> s.id()).toList();
    }

    /** The texts of the labels shown in {@code view} with {@code style}. */
    private static List<String> texts(AdeObjectivePlan view, String style) {
        return view.lookupAll(style).stream()
                .map(n -> ((javafx.scene.control.Labeled) n).getText())
                .toList();
    }

    @Test
    void thePlanIsTheDevelopersToChangeAndTheLeadHearsOfIt() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            AdeStartScreen screen = sessions.startScreen();
            AdeObjectiveComposer composer = screen.objective;
            assertNotNull(composer);
            composer.toggle.fire();
            composer.autonomy(ObjectivePolicy.Autonomy.AUTONOMOUS);
            screen.input.setText("Fix it #steps[Read the code=completed|Write the test=in_progress|Fix it|Ship it]");
            Event.fireEvent(screen.input, enter());
        });
        Await.until(
                () -> onFx(() -> sessions.shownId() != null && sessions.chat(sessions.shownId()) != null),
                "the lead started and shows");
        String lead = FxTestSupport.callOnFx(sessions::shownId);
        awaitReply(sessions, lead, r -> r.contains("Fix it #steps"));
        String id =
                FxTestSupport.callOnFx(() -> sessions.objectives().openFor(lead).id());
        Objective first = objective(
                id,
                x -> x.plan().step("s1").filter(s -> s.checkpoint() != null).isPresent(),
                "the step the first turn completed keeps that turn's files");
        assertEquals(1, first.plan().step("s1").orElseThrow().checkpoint().turn());
        assertEquals(lead, first.plan().step("s1").orElseThrow().checkpoint().runId());
        assertEquals(
                40, first.plan().step("s1").orElseThrow().checkpoint().tree().length(), "a tree");
        Await.until(
                () -> onFx(() -> texts(plan(sessions), ".ade-objective-step-note")
                        .contains(tr("ade.objective.plan.checkpoint", 1))),
                "the step says so");

        FxTestSupport.runOnFx(() -> {
            plan(sessions).getScene().getRoot().applyCss();
            plan(sessions).getScene().getRoot().layout();
            for (String step : List.of("s2", "s3")) {
                javafx.scene.control.Control menu = plan(sessions).menuOf(step);
                javafx.scene.Node words = menu.getParent().lookup(".ade-objective-step");
                assertTrue(
                        menu.getHeight() <= words.getLayoutBounds().getHeight() + 4,
                        "the menu is on its step's line and makes no row taller: " + menu.getHeight() + " beside "
                                + words.getLayoutBounds().getHeight());
            }
        });

        // Added after s2, typed in the list; the plan changing under it loses nothing typed.
        choose(sessions, "s2", "ade.objective.plan.addAfter");
        FxTestSupport.runOnFx(() -> {
            assertTrue(plan(sessions).field().isFocused(), "the keyboard is in the field");
            plan(sessions).field().setText("Test the minus sign");
        });
        choose(sessions, "s4", "ade.objective.plan.up");
        objective(id, x -> live(x).equals(List.of("s1", "s2", "s4", "s3")), "moved up");
        Await.until(
                () -> onFx(() -> texts(plan(sessions), ".ade-objective-plan-untold")
                        .equals(List.of(tr("ade.objective.plan.untold", 1)))),
                "one change the lead has not heard of");
        FxTestSupport.runOnFx(() -> {
            assertEquals("Test the minus sign", plan(sessions).field().getText());
            assertTrue(plan(sessions).field().isFocused(), "and the keyboard stayed in it");
            Event.fireEvent(
                    plan(sessions).field(),
                    new javafx.event.ActionEvent(plan(sessions).field(), null));
        });
        objective(id, x -> live(x).equals(List.of("s1", "s2", "s5", "s4", "s3")), "added after s2");
        choose(sessions, "s4", "ade.objective.plan.cancel");
        Objective changed = objective(id, x -> live(x).equals(List.of("s1", "s2", "s5", "s3")), "cancelled");
        assertEquals(4, changed.plan().revision(), "each a revision");
        Await.until(
                () -> onFx(() -> tr("ade.objective.plan.heading.yours", 4, 1, 4)
                        .equals(sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN)
                                .planHeadingText())),
                "said to be theirs");
        FxTestSupport.runOnFx(() -> {
            assertTrue(plan(sessions).menuOf("s2").isFocused(), "the keyboard is back on the step it was added after");
            assertEquals(
                    tr("ade.objective.refused.stepNotDone"),
                    com.editora.editor.RowReasons.reasonOf(row(sessions, "s2", "ade.objective.plan.again")));
            assertTrue(
                    com.editora.editor.RowReasons.reasonOf(row(sessions, "s1", "ade.objective.plan.again")) == null,
                    "a done step can be done again");
        });

        // Its tool, not having heard: refused with what changed, and so told.
        com.editora.mcp.McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools(lead));
        // Told by the button instead: one prompt says all of it, and the lead goes on.
        FxTestSupport.runOnFx(
                () -> ((javafx.scene.control.Button) plan(sessions).lookup(".ade-objective-plan-tell")).fire());
        String heard = awaitReply(sessions, lead, r -> r.contains("The developer changed this objective's plan"));
        assertTrue(heard.contains("Added step s5 \"Test the minus sign\", after s2."), heard);
        assertTrue(heard.contains("Cancelled step s4 \"Ship it\": do not do it."), heard);
        assertFalse(heard.contains("Moved step"), "a cancelled step's move is no news: " + heard);
        assertFalse(heard.contains("## Objective (revision"), "the brief is not sent again: " + heard);
        assertTrue(heard.endsWith(com.editora.objective.ObjectiveBrief.PLAN_GO_ON + "]]"), heard);
        objective(id, x -> x.plan().untold().isEmpty(), "told once");
        Await.until(
                () -> onFx(() ->
                        texts(plan(sessions), ".ade-objective-plan-untold").isEmpty()),
                "nothing waits");

        // Its tool sets a plan with who waits for whom; changed since, it is refused with the change, which tells it.
        List<com.editora.mcp.McpChats.PlanStepAsk> steps = List.of(
                new com.editora.mcp.McpChats.PlanStepAsk("s1", "Read the code", "completed", "", List.of(), ""),
                new com.editora.mcp.McpChats.PlanStepAsk("s2", "Write the test", "in_progress", "", List.of(1), ""),
                new com.editora.mcp.McpChats.PlanStepAsk("s5", "Test the minus sign", "pending", "", List.of(1), ""),
                new com.editora.mcp.McpChats.PlanStepAsk("s3", "Fix it", "pending", "", List.of(2, 3), ""));
        assertNotNull(tools.setPlan(steps).value());
        choose(sessions, "s5", "ade.objective.plan.up");
        objective(id, x -> x.plan().untold().size() == 1, "moved");
        com.editora.mcp.McpChats.Reply<com.editora.mcp.McpChats.ObjectiveView> refused = tools.setPlan(steps);
        assertNotNull(refused.refusal());
        assertTrue(refused.refusal().contains("Moved step s5 \"Test the minus sign\": after s1."), refused.refusal());
        objective(id, x -> x.plan().untold().isEmpty(), "the refusal told it");
        assertNotNull(tools.setPlan(steps).value(), "sent again, knowing: kept");
        com.editora.mcp.McpChats.Reply<com.editora.mcp.McpChats.ObjectiveView> nobody =
                tools.setPlan(List.of(new com.editora.mcp.McpChats.PlanStepAsk(
                        "s1", "Read the code", "completed", "", List.of(), "", "tester")));
        assertTrue(nobody.refusal().contains("one of: lead"), nobody.refusal());

        // The graph: a box per step, an arrow per wait, the same menu.
        FxTestSupport.runOnFx(() -> plan(sessions).graphButton().fire());
        FxTestSupport.runOnFx(() -> {
            AdeObjectivePlan view = plan(sessions);
            view.getScene().getRoot().applyCss();
            view.getScene().getRoot().layout();
            AdePlanGraph graph = view.drawn();
            assertNotNull(graph);
            assertEquals(
                    List.of(1, 2, 1), graph.boxes().stream().map(List::size).toList());
            assertEquals(4, graph.arrowCount());
            javafx.scene.control.Control top = graph.boxes().get(0).get(0);
            javafx.scene.control.Control left = graph.boxes().get(1).get(0);
            javafx.scene.control.Control right = graph.boxes().get(1).get(1);
            assertTrue(left.getLayoutY() >= top.getLayoutY() + top.getHeight() + 10, "room for the arrow");
            assertTrue(right.getLayoutX() >= left.getLayoutX() + left.getWidth(), "side by side");
            assertTrue(right.getLayoutX() + right.getWidth() <= graph.getWidth() + 1, "within the pane");
            assertTrue(left.getAccessibleText().contains(tr("ade.objective.plan.after", "s1")));
        });

        // What the turn that completed s1 changed: the Diff pane on that turn.
        FxTestSupport.runOnFx(() -> plan(sessions).itemsOf("s1").stream()
                .filter(i -> tr("ade.objective.plan.turn", 1).equals(i.getText()))
                .findFirst()
                .orElseThrow()
                .fire());
        Await.until(() -> onFx(() -> "diff".equals(sessions.sidePanes().shown())), "the Diff pane shows");
        Await.until(
                () -> onFx(() -> fx.ade().messages().stream()
                        .anyMatch(e -> e.text().equals(tr("ade.objective.plan.turnNone", 1)))),
                "that turn changed no file: said, not another scope shown as if it were it");

        List<String> logged = ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS).events(id).stream()
                .filter(e -> e.kind() == ObjectiveEvent.Kind.PLAN_EDIT || e.kind() == ObjectiveEvent.Kind.CHECKPOINT)
                .map(e -> e.kind() + " " + e.detail())
                .toList();
        assertEquals("CHECKPOINT s1=1", logged.getFirst());
        assertEquals(
                List.of("r2 MOVE s4", "r3 INSERT s5", "r4 CANCEL s4"),
                logged.subList(1, 4).stream()
                        .map(e -> e.substring("PLAN_EDIT ".length()))
                        .toList());
        assertEquals(
                tr("ade.objective.event.planEdit.CANCEL", "s4"),
                AdeObjectiveCard.eventText(
                        ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS).events(id).stream()
                                .filter(e -> e.detail().equals("r4 CANCEL s4"))
                                .findFirst()
                                .orElseThrow()));
    }
}
