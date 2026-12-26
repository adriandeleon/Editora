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
import com.editora.objective.Budget;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectivePolicy;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Roles and budgets end to end (O10, docs/design/ade/objectives.md), with the fake ACP agent: a tester and a reviewer
 * are added from the objective's card, each a side session of the lead told its role with the brief, the reviewer in
 * Plan mode; their turns reach the lead as notes; a spent budget holds the lead's prompt in the composer until it is
 * raised, and a minute limit stops a running turn and says why.
 */
@Tag("fx")
class AdeObjectiveRolesFxTest {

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

    @Test
    void twoRolesWorkOnOneObjectiveAndASpentBudgetHoldsPromptsAndStopsATurn() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            AdeStartScreen screen = sessions.startScreen();
            AdeObjectiveComposer composer = screen.objective;
            assertNotNull(composer);
            composer.toggle.fire();
            composer.autonomy(ObjectivePolicy.Autonomy.AUTONOMOUS);
            composer.criteria.setText("Signs parse");
            screen.input.setText("Fix the parser");
            Event.fireEvent(screen.input, enter());
        });
        Await.until(
                () -> onFx(() -> sessions.shownId() != null && sessions.chat(sessions.shownId()) != null),
                "the lead started and shows");
        String lead = FxTestSupport.callOnFx(sessions::shownId);
        awaitReply(sessions, lead, r -> r.endsWith("Fix the parser]]"));
        String id =
                FxTestSupport.callOnFx(() -> sessions.objectives().openFor(lead).id());
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        FxTestSupport.runOnFx(() -> sessions.objectives().setExpanded(id, true));

        // A tester, with the lead's model: a side session of the lead, told its role with the brief.
        FxTestSupport.runOnFx(
                () -> addRow(sessions.objectiveCard(), Role.Kind.TESTER, "").fire());
        Await.until(() -> onFx(() -> childOf(sessions, lead, List.of()).isPresent()), "the tester started");
        String tester =
                FxTestSupport.callOnFx(() -> childOf(sessions, lead, List.of()).orElseThrow());
        String testerReply = awaitReply(sessions, tester, r -> r.contains("## Your role: tester"));
        assertTrue(testerReply.startsWith("MODE[ask]"), "the tester in the lead's mode: " + testerReply);
        assertTrue(testerReply.contains("Outcome: Fix the parser"), "with the brief: " + testerReply);
        assertTrue(testerReply.endsWith("as the brief above says.]]"), testerReply);

        // A reviewer, with another model the lead's agent offers: held in Plan mode from its first prompt.
        FxTestSupport.runOnFx(
                () -> addRow(sessions.objectiveCard(), Role.Kind.REVIEWER, "m2").fire());
        Await.until(() -> onFx(() -> childOf(sessions, lead, List.of(tester)).isPresent()), "the reviewer started");
        String reviewer = FxTestSupport.callOnFx(
                () -> childOf(sessions, lead, List.of(tester)).orElseThrow());
        String reviewerReply = awaitReply(sessions, reviewer, r -> r.contains("## Your role: reviewer"));
        assertTrue(reviewerReply.startsWith("MODE[plan]"), "the reviewer reads: " + reviewerReply);
        assertTrue(FxTestSupport.callOnFx(() -> sessions.objectives().planOnly(reviewer)));
        assertFalse(FxTestSupport.callOnFx(() -> sessions.objectives().planOnly(tester)));

        Objective o = objective(id, x -> x.roles().size() == 2, "both roles kept");
        assertEquals(List.of(lead, tester, reviewer), o.runIds());
        assertEquals(Role.Kind.TESTER, o.role(tester).orElseThrow().kind());
        assertEquals("m2", o.role(reviewer).orElseThrow().model());
        Await.until(() -> onFx(() -> sessions.objectiveCard().roleLines().size() == 2), "the card lists the roles");
        List<String> lines =
                FxTestSupport.callOnFx(() -> sessions.objectiveCard().roleLines());
        assertEquals(
                tr("ade.objective.role.row", tr("ade.objective.role.kind.reviewer"), "Model Two"),
                lines.get(1),
                "the model by the name its agent gives it");

        // Coordination: each role's turn reached the lead as a note.
        for (String child : List.of(tester, reviewer)) {
            Await.until(
                    () -> onFx(() -> sessions.chat(lead).transcript().entries().stream()
                            .anyMatch(e -> e instanceof TranscriptEvent.SideNote n
                                    && n.childId().equals(child))),
                    "the lead got a note from " + child);
        }

        // Every turn counted, the lead's woken by the notes too: a budget of that many turns is spent, and the lead's
        // prompt waits for it.
        // Settled, not only idle: a note the lead has not heard yet wakes it for one more turn, and a turn that ended
        // is counted on the store's chain after. Read too early, the limit was one turn short of what was spent, and
        // the card said 5 of 4 (a flake, 2026-12-20).
        Await.until(
                () -> onFx(() -> List.of(lead, tester, reviewer).stream()
                                .noneMatch(c -> sessions.chat(c).transcript().busy())
                        && sessions.sideSessions.notesFor(lead) == null),
                "all three idle, every note heard");
        java.util.concurrent.CountDownLatch counted = new java.util.concurrent.CountDownLatch(1);
        FxTestSupport.runOnFx(() -> sessions.objectives().events(id, e -> counted.countDown())); // after the chain
        assertTrue(counted.await(30, java.util.concurrent.TimeUnit.SECONDS), "the store's chain went past the turns");
        int turns = objective(id, x -> x.budget().turns() >= 3, "a turn of each counted")
                .budget()
                .turns();
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().askBudget = b -> Optional.of(new double[] {turns, 0, 0});
            sessions.objectives().editBudget(sessions.objectives().openFor(lead));
        });
        objective(id, x -> Budget.TURNS.equals(x.budget().overrun()), "the budget is spent");
        String held = tr("ade.objective.budget.held", AdeObjectives.limitName(Budget.TURNS));
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(lead));
            sessions.send("Keep going");
            assertEquals(held, fx.ade().echoText());
            assertEquals("Keep going", sessions.composer().text(), "the prompt waits in the composer");
            assertFalse(sessions.chat(lead).transcript().busy());
            assertTrue(sessions.objectiveCard().addRoleMenu().isDisable(), "no role while it is spent");
            assertEquals(
                    tr(
                            "ade.objective.budget.spentLine",
                            AdeObjectives.limitName(Budget.TURNS),
                            tr("ade.objective.budget.part.turns", turns, turns)),
                    sessions.objectiveCard().budgetText());
        });

        // Raised, with a minute limit: the prompt goes; a turn that runs past the minute is stopped, and said so.
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().askBudget = b -> Optional.of(new double[] {turns + 10, 1, 0});
            sessions.objectives().editBudget(sessions.objectives().openFor(lead));
        });
        objective(id, x -> x.budget().overrun() == null, "raised");
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("");
            sessions.send("#hang");
        });
        Await.until(
                () -> onFx(() -> sessions.chat(lead).transcript().busy()
                        && sessions.objectives().budgetTimed()),
                "the turn runs, timed");
        long[] later = {System.currentTimeMillis() + 61_000};
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().clock = () -> later[0];
            sessions.objectives().budgetTick();
        });
        Objective stopped = objective(id, x -> Budget.MINUTES.equals(x.budget().overrun()), "the minutes spent");
        Await.until(() -> onFx(() -> !sessions.chat(lead).transcript().busy()), "the turn was stopped");
        Await.until(
                () -> onFx(() -> tr("ade.objective.budget.stopped", AdeObjectives.limitName(Budget.MINUTES))
                        .equals(fx.ade().echoText())),
                "said why");
        Objective paused = objective(
                id,
                x -> x.state() == ObjectiveState.PAUSED && Objective.Reasons.BUDGET.equals(x.stateReason()),
                "paused for its budget");
        assertTrue(paused.budget().workedMs() >= 60_000, "the running turn's time counted: " + paused.budget());
        List<ObjectiveEvent> events = FxTestSupport.callOnFx(() -> {
            List<ObjectiveEvent> out = new java.util.concurrent.CopyOnWriteArrayList<>();
            sessions.objectives().events(id, out::addAll);
            return out;
        });
        Await.until(() -> !events.isEmpty(), "the events read");
        assertTrue(
                events.stream()
                        .anyMatch(e -> e.kind() == ObjectiveEvent.Kind.BUDGET
                                && e.detail().equals(Budget.MINUTES)),
                events.toString());
        assertTrue(
                events.stream()
                                .filter(e -> e.kind() == ObjectiveEvent.Kind.ROLE)
                                .count()
                        == 2,
                events.toString());
        assertEquals(stopped.id(), paused.id());

        // A cost limit: what the agent reports it cost ($0.42 here) spends one of $0.40.
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().askBudget = b -> Optional.of(new double[] {0, 0, 0.40});
            sessions.objectives().editBudget(sessions.objectives().openFor(lead));
        });
        objective(id, x -> x.budget().maxCost() == 0.40 && x.budget().overrun() == null, "a cost limit alone");
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("");
            sessions.send("#usage");
        });
        Objective spent = objective(id, x -> Budget.COST.equals(x.budget().overrun()), "the reported cost spent it");
        assertEquals(0.42, spent.budget().cost(), 1e-9);
        assertEquals(lead, spent.budget().costs().getFirst().runId());
    }

    /**
     * Regression (blueprint comparison 2026-12-18): a role's run is the objective's newest (O10), and opening the
     * objective showed the reviewer's session, and Request Revision sent the revision to the reviewer, held in Plan
     * mode. Both go to the lead.
     */
    @Test
    void openingTheObjectiveAndARevisionGoToTheLeadNotTheRoleAddedLast() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            AdeStartScreen screen = sessions.startScreen();
            AdeObjectiveComposer composer = screen.objective;
            assertNotNull(composer);
            composer.toggle.fire();
            composer.criteria.setText("Signs parse");
            screen.input.setText("Fix the parser");
            Event.fireEvent(screen.input, enter());
        });
        Await.until(
                () -> onFx(() -> sessions.shownId() != null && sessions.chat(sessions.shownId()) != null),
                "the lead started and shows");
        String lead = FxTestSupport.callOnFx(sessions::shownId);
        awaitReply(sessions, lead, r -> r.endsWith("Fix the parser]]"));
        String id =
                FxTestSupport.callOnFx(() -> sessions.objectives().openFor(lead).id());
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        FxTestSupport.runOnFx(() -> sessions.objectives().setExpanded(id, true));
        FxTestSupport.runOnFx(
                () -> addRow(sessions.objectiveCard(), Role.Kind.REVIEWER, "").fire());
        Await.until(() -> onFx(() -> childOf(sessions, lead, List.of()).isPresent()), "the reviewer started");
        String reviewer =
                FxTestSupport.callOnFx(() -> childOf(sessions, lead, List.of()).orElseThrow());
        awaitReply(sessions, reviewer, r -> r.contains("## Your role: reviewer"));
        assertEquals(
                List.of(lead, reviewer),
                objective(id, x -> x.roles().size() == 1, "the role kept").runIds());
        Await.until(
                () -> onFx(() -> sessions.chat(lead).transcript().entries().stream()
                                .anyMatch(e -> e instanceof TranscriptEvent.SideNote n
                                        && n.childId().equals(reviewer))
                        && !sessions.chat(lead).transcript().busy()
                        && !sessions.chat(reviewer).transcript().busy()),
                "the reviewer's note reached the lead, and both are idle");

        // Opened from the reviewer's session (as Mission Control, the jump palette or Done would): the lead's shows.
        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(reviewer)));
        Await.until(() -> onFx(() -> reviewer.equals(sessions.shownId())), "the reviewer shows");
        FxTestSupport.runOnFx(() -> sessions.objectives().open(id, AdeObjectives.Focus.OVERVIEW, ""));
        Await.until(() -> onFx(() -> lead.equals(sessions.shownId())), "the lead's session shows, not the reviewer's");

        // A revision of the lead's work goes to the lead as its next prompt; the reviewer is told nothing.
        ObjectiveStore store = ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
        long now = System.currentTimeMillis();
        store.apply(
                id,
                new com.editora.objective.ObjectiveCommand.RecordTurn(
                        new com.editora.objective.TurnRecord(lead, 1, now, List.of("src/Parser.java"), List.of())),
                now);
        Objective turned = objective(id, x -> !x.review().turns().isEmpty(), "the lead's turn kept for review");
        com.editora.objective.ReviewGroup group = com.editora.objective.ReviewGroup.of(
                        turned, com.editora.objective.ReviewGroup.By.STEP)
                .getFirst();
        String note = "Keep the minus sign";
        int reviewerEntries = FxTestSupport.callOnFx(
                () -> sessions.chat(reviewer).transcript().entries().size());
        FxTestSupport.runOnFx(
                () -> sessions.objectives().askRevision(turned, group, note, AdeReviewHunks.Changes.NONE, List.of()));
        awaitReply(sessions, lead, r -> r.contains(note));
        assertEquals(
                tr("ade.objective.review.sent"),
                FxTestSupport.callOnFx(() -> fx.ade().echoText()));
        assertEquals(
                reviewerEntries,
                FxTestSupport.callOnFx(
                        () -> sessions.chat(reviewer).transcript().entries().size()),
                "nothing sent to the reviewer");
    }

    /**
     * Regression (C5): a role's own to-do list was matched to the objective's plan as the lead's is, so a tester's first
     * list dropped the lead's steps; and a role could set the plan with the tool. The plan is the lead's.
     */
    @Test
    void aRolesOwnListAndToolNeverChangeTheLeadsPlan() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            AdeStartScreen screen = sessions.startScreen();
            AdeObjectiveComposer composer = screen.objective;
            assertNotNull(composer);
            composer.toggle.fire();
            composer.autonomy(ObjectivePolicy.Autonomy.AUTONOMOUS);
            screen.input.setText("Fix the parser #steps[Read the code=completed|Fix it=in_progress]");
            Event.fireEvent(screen.input, enter());
        });
        Await.until(
                () -> onFx(() -> sessions.shownId() != null && sessions.chat(sessions.shownId()) != null),
                "the lead started and shows");
        String lead = FxTestSupport.callOnFx(sessions::shownId);
        awaitReply(sessions, lead, r -> r.contains("Fix the parser"));
        String id =
                FxTestSupport.callOnFx(() -> sessions.objectives().openFor(lead).id());
        Objective planned = objective(id, x -> x.plan().live().size() == 2, "the lead's list is the plan");
        FxTestSupport.runOnFx(() -> sessions.objectives().setExpanded(id, true));
        FxTestSupport.runOnFx(
                () -> addRow(sessions.objectiveCard(), Role.Kind.TESTER, "").fire());
        Await.until(() -> onFx(() -> childOf(sessions, lead, List.of()).isPresent()), "the tester started");
        String tester =
                FxTestSupport.callOnFx(() -> childOf(sessions, lead, List.of()).orElseThrow());
        awaitReply(sessions, tester, r -> r.contains("## Your role: tester"));
        objective(id, x -> x.roles().size() == 1, "the role kept");

        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(tester));
            sessions.send("cases #steps[List the cases=in_progress|Write the tests]");
        });
        awaitReply(sessions, tester, r -> r.contains("cases #steps"));
        int turns = planned.budget().turns();
        Objective after = objective(id, x -> x.budget().turns() >= turns + 2, "the tester's turn heard to its end");
        assertEquals(
                List.of("Read the code", "Fix it"),
                after.plan().live().stream()
                        .map(com.editora.objective.PlanStep::text)
                        .toList());
        assertEquals(1, after.plan().revision(), "no revision by the tester's list");

        com.editora.mcp.McpChats.Reply<com.editora.mcp.McpChats.ObjectiveView> set = FxTestSupport.callOnFx(
                        () -> sessions.sessionTools(tester))
                .setPlan(List.of(
                        new com.editora.mcp.McpChats.PlanStepAsk("", "Write the tests", "pending", "", List.of(), "")));
        assertNotNull(set.refusal(), "the tool's plan is the lead's too");
        assertTrue(set.refusal().contains("lead"), set.refusal());
        assertEquals(1, objective(id, x -> true, "still there").plan().revision());
    }

    /** An objective led by a chat of its own, its card open: the lead's id and the objective's. */
    private record Led(String lead, String id) {}

    private Led lead(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            AdeStartScreen screen = sessions.startScreen();
            AdeObjectiveComposer composer = screen.objective;
            assertNotNull(composer);
            composer.toggle.fire();
            composer.autonomy(ObjectivePolicy.Autonomy.AUTONOMOUS);
            screen.input.setText(prompt);
            Event.fireEvent(screen.input, enter());
        });
        Await.until(
                () -> onFx(() -> sessions.shownId() != null && sessions.chat(sessions.shownId()) != null),
                "the lead started and shows");
        String lead = FxTestSupport.callOnFx(sessions::shownId);
        awaitReply(sessions, lead, r -> r.contains(prompt));
        String id =
                FxTestSupport.callOnFx(() -> sessions.objectives().openFor(lead).id());
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        FxTestSupport.runOnFx(() -> sessions.objectives().setExpanded(id, true));
        return new Led(lead, id);
    }

    /** Adds a role of {@code kind} from the card; its run once its first turn is done. */
    private static String add(AdeSessions sessions, String lead, Role.Kind kind, List<String> not) throws Exception {
        FxTestSupport.runOnFx(() -> addRow(sessions.objectiveCard(), kind, "").fire());
        Await.until(
                () -> onFx(() -> childOf(sessions, lead, not).isPresent()),
                "the " + kind.key() + " started; the window says "
                        + FxTestSupport.callOnFx(() -> String.valueOf(sessions.shownId())));
        String run = FxTestSupport.callOnFx(() -> childOf(sessions, lead, not).orElseThrow());
        awaitReply(sessions, run, r -> r.contains("## Your role: " + kind.key()));
        return run;
    }

    private static void idle(AdeSessions sessions, String... runs) throws Exception {
        Await.until(
                () -> onFx(() -> java.util.Arrays.stream(runs)
                        .allMatch(r -> !sessions.chat(r).transcript().busy()
                                && sessions.catalog().find(r).orElseThrow().status() != SessionRecord.Status.WORKING)),
                "idle: " + List.of(runs));
    }

    /** The refs that keep roles' files in {@code project}. */
    private static List<String> roleRefs(Path project) {
        try {
            return AdeWaysBackTest.git(project, "for-each-ref", "--format=%(refname)", "refs/editora/objectives")
                    .lines()
                    .filter(r -> r.contains("/role-"))
                    .toList();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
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

    /**
     * C8: a tester works in a worktree of its own, started from the lead's uncommitted files; the coordinator gives it
     * a step, which it begins; what it changed outside its step is named on the card; merged, its files are the lead's,
     * uncommitted, and its reports are kept.
     */
    @Test
    void theCoordinatorGivesATesterInItsOwnWorktreeAStepAndItsFilesAreMerged() throws Exception {
        Path project = gitProject();
        AdeSessions sessions = openAde();
        Led led = lead(sessions, "Fix the parser #steps[Fix it=in_progress|Test it]");
        objective(led.id(), x -> x.plan().live().size() == 2, "the lead's list is the plan");
        idle(sessions, led.lead());
        Path work = FxTestSupport.callOnFx(
                () -> AdeChat.folderOf(sessions.catalog().find(led.lead()).orElseThrow()));
        assertFalse(work.equals(project), "in a Git project the lead has a worktree too");
        Files.writeString(work.resolve("Parser.java"), "class Parser { int sign; }\n"); // uncommitted

        String tester = add(sessions, led.lead(), Role.Kind.TESTER, List.of());
        Objective o = objective(led.id(), x -> x.roles().size() == 1, "the tester kept");
        assertTrue(o.role(tester).orElseThrow().apart(), "a worktree of its own");
        Path own = FxTestSupport.callOnFx(
                () -> AdeChat.folderOf(sessions.catalog().find(tester).orElseThrow()));
        assertFalse(own.startsWith(project) || own.equals(work), own.toString());
        assertEquals("class Parser { int sign; }\n", Files.readString(own.resolve("Parser.java")), "uncommitted too");
        assertEquals(
                project.toString(),
                FxTestSupport.callOnFx(
                        () -> sessions.catalog().find(tester).orElseThrow().projectFolder()),
                "listed under the project");
        Await.until(
                () -> onFx(() -> sessions.objectiveCard().mergeMenu(tester) != null
                        && tr("ade.objective.role.merge.none")
                                .equals(sessions.objectiveCard()
                                        .mergeMenu(tester)
                                        .getText())),
                "nothing to merge yet");

        // Regression: the ref its first files were kept under before it had a run stayed for good.
        String mine = AdeRoleTrees.ref(led.id(), tester);
        Await.until(
                () -> roleRefs(project).equals(List.of(mine)), "its first files are kept under its run's name alone");

        String coordinator = add(sessions, led.lead(), Role.Kind.COORDINATOR, List.of(tester));
        assertTrue(FxTestSupport.callOnFx(() -> sessions.objectives().planOnly(coordinator)), "held in Plan mode");
        assertTrue(FxTestSupport.callOnFx(() -> {
            addRow(sessions.objectiveCard(), Role.Kind.TESTER, "");
            return sessions.objectiveCard().addRoleMenu().getItems().stream()
                    .filter(i -> i.getText().equals(AdeObjectiveCard.roleName(Role.Kind.COORDINATOR)))
                    .allMatch(MenuItem::isDisable);
        }));
        idle(sessions, led.lead(), tester, coordinator);

        // The tool's call, as the MCP server makes it: the tester begins the step, told its files.
        Files.writeString(work.resolve("Lexer.java"), "class Lexer {}\n");
        com.editora.mcp.McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools(coordinator));
        com.editora.mcp.McpChats.Reply<com.editora.mcp.McpChats.ObjectiveView> given =
                tools.assign(List.of(new com.editora.mcp.McpChats.AssignAsk("s2", "tester", List.of("src/test/"))));
        assertEquals(null, given.refusal());
        assertEquals("tester", given.value().plan().get(1).owner());
        assertNotNull(tools.assign(List.of(new com.editora.mcp.McpChats.AssignAsk("s2", "coordinator", null)))
                .refusal());
        assertNotNull(FxTestSupport.callOnFx(() -> sessions.sessionTools(led.lead()))
                .assign(List.of(new com.editora.mcp.McpChats.AssignAsk("s2", "lead", null)))
                .refusal());
        awaitReply(sessions, tester, r -> r.contains("The coordinator gave you this step"));
        assertTrue(Files.exists(own.resolve("Lexer.java")), "brought up to the lead's files first");
        idle(sessions, led.lead(), tester, coordinator);

        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(tester));
            sessions.send("cases #steps[Cases] #disk[src/test/ParserTest.java=test|Lexer.java=lexed]");
        });
        Objective worked = objective(led.id(), x -> x.unmerged(tester).size() == 2, "the tester's files to merge");
        assertEquals(List.of("Lexer.java", "src/test/ParserTest.java"), worked.unmerged(tester));
        assertFalse(worked.landed().files().contains("src/test/ParserTest.java"), "not the objective's yet");
        idle(sessions, led.lead(), tester, coordinator);
        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(led.lead())));
        Await.until(() -> onFx(() -> sessions.objectiveCard().outsideRows().size() == 1), "a file outside its steps");
        FxTestSupport.runOnFx(() -> {
            var row = sessions.objectiveCard().outsideRows().getFirst();
            assertEquals(
                    tr("ade.objective.role.outside", tr("ade.objective.role.kind.tester"), "Lexer.java"),
                    ((javafx.scene.control.Label) row.getChildren().getFirst()).getText());
            ((javafx.scene.control.Button) row.getChildren().getLast()).fire();
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard().outsideRows().isEmpty()), "allowed");

        FxTestSupport.runOnFx(() -> {
            var menu = sessions.objectiveCard().mergeMenu(tester);
            assertEquals(tr("ade.objective.role.merge.files", 2), menu.getText());
            menu.getItems().getFirst().fire();
        });
        Objective merged = objective(led.id(), x -> x.unmerged(tester).isEmpty(), "merged");
        assertTrue(merged.landed().files().contains("src/test/ParserTest.java"));
        assertEquals("lexed\n", Files.readString(work.resolve("Lexer.java")));
        assertEquals("test\n", Files.readString(work.resolve("src/test/ParserTest.java")));
        assertEquals(
                "1", AdeWaysBackTest.git(work, "rev-list", "--count", "HEAD").strip(), "nothing committed");
        idle(sessions, led.lead(), tester, coordinator);
        FxTestSupport.runOnFx(() -> sessions.send("Go on"));
        String next = awaitReply(sessions, led.lead(), r -> r.contains("Go on"));
        assertTrue(next.contains("merged the tester's changes into your folder"), next);

        // Each role's replies are kept, read whole by the tool.
        Objective reported = objective(
                led.id(),
                x -> x.artifacts().stream().anyMatch(a -> a.runId().equals(coordinator)),
                "the coordinator's report kept");
        String report = reported.artifacts().stream()
                .filter(a -> a.runId().equals(coordinator))
                .findFirst()
                .orElseThrow()
                .id();
        assertTrue(tools.report(report).value().contains("## Your role: coordinator"));
        assertNotNull(tools.report("a999").refusal());
    }
}
