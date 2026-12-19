package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.mcp.McpChats;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.Plan;
import com.editora.objective.PlanStep;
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
 * The durable plan end to end (O6, docs/design/ade/objectives.md), with the fake agent's plan lists: the steps keep
 * their ids as the agent rewords them, a step not done that it drops is said as a change of scope, the card lists the
 * steps, and a plan set with {@code objective_plan} (called as the MCP server's workers call it) is not replaced by the
 * agent's list after, its step checked by a criterion not done until that criterion is met.
 */
@Tag("fx")
class AdeObjectivePlanFxTest {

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

    private static List<String> live(Objective o) {
        return o.plan().live().stream().map(s -> s.id() + ":" + s.text()).toList();
    }

    private static List<String> rows(AdeSessions sessions) {
        return sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN).stepRows().stream()
                .map(r -> ((Label) r.getChildren().getFirst()).getText())
                .toList();
    }

    @Test
    void theAgentsListKeepsItsStepsIdsAChangeOfScopeIsSaidAndTheToolsPlanIsKeptOverIt() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask = (draft, making) ->
                    Optional.of(new AdeObjectives.Draft("Retry payments", List.of("tests pass", "docs updated")));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        String oid =
                FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
        FxTestSupport.runOnFx(() -> sessions.objectives().setExpanded(oid, true));
        assertEquals(
                "",
                FxTestSupport.callOnFx(() ->
                        sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN).planHeadingText()),
                "no plan yet");

        turn(
                sessions,
                id,
                "go #steps[Read the code=completed|Add a retry to the payment client=in_progress|Write the docs]");
        Await.until(() -> find(oid).plan().revision() == 1, "the agent's list kept as the plan");
        assertEquals(
                List.of("s1:Read the code", "s2:Add a retry to the payment client", "s3:Write the docs"),
                live(find(oid)));
        Await.until(
                () -> onFx(() -> tr("ade.objective.plan.heading", 1, 1, 3)
                        .equals(sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN)
                                .planHeadingText())),
                "the Plan view's heading: revision 1, 1 of 3 done");
        assertEquals(
                List.of("✓  s1  Read the code", "▸  s2  Add a retry to the payment client", "○  s3  Write the docs"),
                FxTestSupport.callOnFx(() -> rows(sessions)));

        // Reworded and done: the same step.
        turn(
                sessions,
                id,
                "on #steps[Read the code=completed|Add retries to the payment client=completed|Write the docs]");
        Await.until(() -> find(oid).plan().revision() == 2, "a rewording is a revision");
        assertEquals(
                List.of("s1:Read the code", "s2:Add retries to the payment client", "s3:Write the docs"),
                live(find(oid)),
                "s2 kept its id");
        assertFalse(find(oid).plan().change().material());

        // A step not done dropped: a change of scope, said and shown.
        turn(sessions, id, "cut #steps[Read the code=completed|Add retries to the payment client=completed]");
        Await.until(() -> find(oid).plan().revision() == 3, "dropped");
        assertTrue(find(oid).plan().change().material());
        assertTrue(find(oid).plan().step("s3").orElseThrow().dropped());
        Await.until(
                () -> onFx(() ->
                        tr("ade.objective.plan.scopeSaid", 3).equals(fx.ade().echoText())),
                "the change of scope is said");
        String scope = tr("ade.objective.plan.scope", 3, 0, 1);
        Await.until(
                () -> onFx(() ->
                        sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN).lookupAll(".plan-scope-warn").stream()
                                .anyMatch(
                                        n -> n instanceof Label l && l.getText().equals(scope))),
                "the Plan view says what changed, in amber");
        List<String> logged = store().events(oid).stream()
                .filter(e -> e.kind() == ObjectiveEvent.Kind.PLAN || e.kind() == ObjectiveEvent.Kind.STEP)
                .map(e -> e.kind() + " " + e.detail())
                .toList();
        assertEquals(
                List.of(
                        "PLAN r1 +3 -0 ~0",
                        "STEP s1=DONE",
                        "STEP s2=IN_PROGRESS",
                        "PLAN r2 +0 -0 ~1",
                        "STEP s2=DONE",
                        "PLAN r3 +0 -1 ~0 scope"),
                logged);

        // The agent's tool: dependencies and a check; its list never replaces that plan after.
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools(id));
        assertNotNull(tools);
        McpChats.Reply<McpChats.ObjectiveView> set = tools.setPlan(List.of(
                new McpChats.PlanStepAsk("s1", "Read the code", "completed", "", List.of(), ""),
                new McpChats.PlanStepAsk("", "Add retries to the payment client", "completed", "", List.of(1), "c1"),
                new McpChats.PlanStepAsk("", "Ship it", "pending", "high", List.of(2), "")));
        McpChats.ObjectiveView view = set.value();
        assertNotNull(view, String.valueOf(set.refusal()));
        assertEquals(4, view.planRevision());
        assertEquals(
                List.of("s1", "s2", "s4"),
                view.plan().stream().map(McpChats.PlanStepView::id).toList(),
                "s2 by its text; a new step a new id");
        assertEquals("claimed", view.plan().get(1).done(), "c1 is not met: done by its word only");
        assertEquals(List.of("s2"), view.plan().get(2).dependsOn());
        assertTrue(tools.setPlan(List.of(new McpChats.PlanStepAsk("", "a", "pending", "", List.of(), "c9")))
                .refusal()
                .contains("objective_get lists"));
        Await.until(
                () -> onFx(() ->
                        sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN).lookupAll(".step-claimed-warn").stream()
                                .anyMatch(n -> n instanceof Label l
                                        && l.getText()
                                                .equals(tr("ade.objective.plan.after", "s1") + " · "
                                                        + tr("ade.objective.plan.claimed", "c1")))),
                "the Plan view says s2 waits for c1");

        turn(sessions, id, "list #steps[Something else entirely]");
        Plan kept = find(oid).plan();
        assertEquals(4, kept.revision(), "the agent's list after the tool changes nothing");
        assertEquals(Plan.Source.TOOL, kept.source());
        assertEquals(PlanStep.Status.DONE, kept.step("s2").orElseThrow().status());
        VBox row = FxTestSupport.callOnFx(() -> sessions.objectiveView(AdeObjectiveWorkspace.View.PLAN)
                .stepRows()
                .get(1));
        assertTrue(
                FxTestSupport.callOnFx(row::getAccessibleText).contains(tr("ade.objective.plan.status.CLAIMED")),
                "a screen reader hears it too");
    }
}
