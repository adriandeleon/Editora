package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import javafx.event.Event;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.agent.FakeAcpAgent;
import com.editora.objective.Criterion;
import com.editora.objective.Objective;
import com.editora.objective.ObjectivePolicy;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The objective composer end to end (docs/design/ade/gap-analysis.md §9, O2), with the fake ACP agent in its plan
 * scenario (modes Ask, Code, Locked and Plan; each reply names the mode it ran in and the prompt it got) and Ask as the
 * mode the developer picked. A session started from the start screen for an objective carries its brief with the first
 * prompt. Plan only starts in Plan mode and never leaves it: the mode picker is refused, the agent's own switch is put
 * back, and its request to leave is answered "keep planning". Collaborative starts in Plan mode, its plan implemented
 * in the mode picked; autonomous starts in the mode picked. The autonomy and the mode are kept apart. Switched off, the
 * start screen has no composer.
 */
@Tag("fx")
class AdeObjectiveComposerFxTest {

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

    private AdeSessions openAde(boolean objectives) throws Exception {
        if (objectives) {
            System.setProperty(ObjectiveStores.SWITCH, "true");
        }
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("plan"));
            // The modes the agent offered when it last ran, and the one the developer picked for a new session.
            Map<String, String> modes = new LinkedHashMap<>();
            modes.put("ask", "Ask");
            modes.put("code", "Code");
            modes.put("plan", "Plan");
            s.getAdeKnownModes().put(AcpAgentRegistry.AgentDef.CLAUDE.id(), modes);
            s.getAdeStartModes().put(AcpAgentRegistry.AgentDef.CLAUDE.id(), "ask");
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

    private static KeyEvent enter() {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
    }

    /**
     * On the start screen, with the composer on: {@code outcome} typed, {@code criteria} and {@code constraints} under
     * it, {@code autonomy} picked from its chip, and Enter. Returns the session started.
     */
    private String compose(
            AdeSessions sessions,
            String outcome,
            String criteria,
            String constraints,
            ObjectivePolicy.Autonomy autonomy)
            throws Exception {
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            AdeStartScreen screen = sessions.startScreen();
            AdeObjectiveComposer composer = screen.objective;
            assertNotNull(composer, "switched on: the card has the composer");
            if (!composer.on()) {
                composer.toggle.fire();
            }
            assertTrue(composer.fields().isVisible(), "on: criteria and constraints under the prompt");
            assertFalse(screen.moreOptions.isVisible(), "the dialog has no objective of its own");
            assertEquals(tr("ade.objective.composer.outcome"), screen.input.getPromptText());
            MenuItem row = composer.autonomyChip.getItems().stream()
                    .filter(i -> i.getText().equals(AdeObjectives.autonomyName(autonomy)))
                    .findFirst()
                    .orElseThrow();
            assertFalse(row.isDisable(), "the agent has a plan mode: every autonomy is offered");
            row.fire();
            assertEquals(AdeObjectives.autonomyName(autonomy), composer.autonomyChip.getText());
            composer.criteria.setText(criteria);
            composer.constraints.setText(constraints);
            screen.input.setText(outcome);
            Event.fireEvent(screen.input, enter());
            assertEquals("", composer.criteria.getText(), "the next objective starts empty");
        });
        Await.until(
                () -> onFx(() -> sessions.shownId() != null && sessions.chat(sessions.shownId()) != null),
                "the session started and shows");
        return FxTestSupport.callOnFx(sessions::shownId);
    }

    /** Waits until chat {@code id}'s turn is done with a reply {@code reply} accepts; returns the reply. */
    private static String awaitDone(AdeSessions sessions, String id, Predicate<String> reply, String what)
            throws Exception {
        awaitDone0(sessions, id, reply, what);
        return FxTestSupport.callOnFx(() -> lastReply(sessions.chat(id).transcript()));
    }

    private static void awaitDone0(AdeSessions sessions, String id, Predicate<String> reply, String what)
            throws Exception {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    AdeChat chat = sessions.chat(id);
                    return r != null
                            && r.status() == SessionRecord.Status.DONE
                            && chat != null
                            && !chat.transcript().busy()
                            && reply.test(lastReply(chat.transcript()));
                }),
                what);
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

    private static List<String> lines(TranscriptModel transcript) {
        return transcript.entries().stream()
                .filter(TranscriptEvent.Line.class::isInstance)
                .map(e -> ((TranscriptEvent.Line) e).text())
                .toList();
    }

    private static String mode(AdeSessions sessions, String id) throws Exception {
        return FxTestSupport.callOnFx(() -> sessions.chat(id).session.modeId());
    }

    private ObjectiveStore store() {
        try {
            return ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Objective objectiveOf(String chatId) {
        try {
            ObjectiveStore store = ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
            Await.until(() -> store.openFor(chatId).isPresent(), "the objective is written");
            return store.openFor(chatId).orElseThrow();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Before: a plan-only objective was only a word in the brief: the mode picker, the agent itself, or an allowed
     * "Ready to code?" took the session out of Plan mode. Now the session starts in Plan mode whatever mode was
     * picked, and stays there.
     */
    @Test
    void aPlanOnlyObjectiveStartsInPlanModeAndNeverLeavesIt() throws Exception {
        AdeSessions sessions = openAde(true);
        String id = compose(
                sessions,
                "Fix the parser",
                "Tests pass\nNo warnings",
                "No new dependency",
                ObjectivePolicy.Autonomy.PLAN_ONLY);

        String first = awaitDone(sessions, id, r -> r.endsWith("Fix the parser]]"), "the first turn is done");
        assertTrue(first.startsWith("MODE[plan]"), "started in Plan mode, though Ask was picked: " + first);
        assertTrue(first.contains("Outcome: Fix the parser"), "the brief goes with the first prompt: " + first);
        assertTrue(first.contains("Constraints: No new dependency"), first);
        assertTrue(first.contains("c2: No warnings"), first);
        assertTrue(first.contains("Autonomy: plan only"), first);
        Objective o = objectiveOf(id);
        assertEquals(ObjectivePolicy.Autonomy.PLAN_ONLY, o.policy().autonomy());
        assertEquals("No new dependency", o.constraints());
        assertEquals(
                List.of("Tests pass", "No warnings"),
                o.criteria().stream().map(Criterion::text).toList());
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows over the transcript");
        Await.until(
                () -> objectiveOf(id).state() == ObjectiveState.REVIEW_READY, "the turn moved it to Ready for review");
        FxTestSupport.runOnFx(() -> {
            TranscriptEvent.UserPrompt shown = sessions.chat(id).transcript().entries().stream()
                    .filter(TranscriptEvent.UserPrompt.class::isInstance)
                    .map(TranscriptEvent.UserPrompt.class::cast)
                    .findFirst()
                    .orElseThrow();
            assertEquals("Fix the parser", shown.text(), "the outcome shows as the first prompt");
            assertEquals(tr("ade.objective.briefSent"), shown.context());
            SessionRecord r = sessions.catalog().find(id).orElseThrow();
            assertEquals("ask", r.mode(), "the mode picked is kept apart from the autonomy");
        });

        // The mode picker: refused.
        FxTestSupport.runOnFx(() -> {
            AgentSession session = sessions.chat(id).session;
            session.setMode(new AcpJson.ModeInfo("code", "Code", "edits"));
            assertEquals("plan", session.modeId(), "a plan-only objective's session is not switched");
        });
        // A switch would reach the agent before this prompt: the prompt runs in Plan mode all the same.
        submit(sessions, "still planning");
        String after = awaitDone(sessions, id, r -> r.endsWith("still planning]]"), "the prompt after the pick");
        assertTrue(after.startsWith("MODE[plan]"), "the pick never reached the agent: " + after);
        assertEquals("plan", mode(sessions, id));

        // The agent leaves by itself: put back.
        submit(sessions, "#modeto code");
        awaitDone(sessions, id, r -> r.contains("SWITCHED[code]"), "the agent switched to Code");
        Await.until(() -> onFx(() -> "plan".equals(sessions.chat(id).session.modeId())), "put back in Plan mode");
        Await.until(
                () -> onFx(() -> lines(sessions.chat(id).transcript()).contains(tr("ade.objective.backToPlan"))),
                "said so");

        // The agent asks to leave ("Ready to code?"): kept planning, unasked.
        submit(sessions, "#planask");
        String asked = awaitDone(sessions, id, r -> r.contains("ANSWER:"), "the plan request was answered");
        assertTrue(asked.contains("\"optionId\":\"plan\""), "answered No, keep planning: " + asked);
        FxTestSupport.runOnFx(() -> {
            TranscriptModel t = sessions.chat(id).transcript();
            assertEquals(0, t.pendingPermissions(), "nothing left to answer");
            assertTrue(lines(t).contains(tr("ade.objective.keptPlanning")));
            assertTrue(
                    t.entries().stream()
                            .anyMatch(e -> e instanceof TranscriptEvent.PlanText p
                                    && p.markdown().contains("Fix the bug")),
                    "its plan shows as written");
        });
        assertEquals("plan", mode(sessions, id));

        submit(sessions, "go on");
        String next = awaitDone(sessions, id, r -> r.endsWith("go on]]"), "the next turn is done");
        assertTrue(next.startsWith("MODE[plan]"), next);
    }

    /**
     * Collaborative starts in Plan mode and its plan waits, to be implemented in the mode picked (Ask, which Implement
     * would not choose by itself); autonomous starts in the mode picked.
     */
    @Test
    void collaborativePlansFirstAndAutonomousStartsInTheModePicked() throws Exception {
        AdeSessions sessions = openAde(true);
        String collaborative = compose(sessions, "Add a cache", "", "", ObjectivePolicy.Autonomy.COLLABORATIVE);
        String first = awaitDone(sessions, collaborative, r -> r.endsWith("Add a cache]]"), "its first turn is done");
        assertTrue(first.startsWith("MODE[plan]"), first);
        assertTrue(first.contains("Autonomy: collaborative"), first);
        Await.until(
                () -> onFx(() -> sessions.chat(collaborative).transcript().planWaits()),
                "its plan waits for the developer");
        // C2: planning while its plan waits for approval, a wait on the developer.
        Await.until(
                () -> {
                    Objective o = store().openFor(collaborative).orElse(null);
                    return o != null
                            && o.state() == ObjectiveState.PLANNING
                            && Objective.Reasons.ASKED.equals(o.stateReason());
                },
                "the objective is planning while its plan waits");
        assertTrue(
                store().events(store().openFor(collaborative).orElseThrow().id()).stream()
                        .anyMatch(e ->
                                e.to() == ObjectiveState.PLANNING && e.detail().isEmpty()),
                "it planned while its lead worked in Plan mode");
        FxTestSupport.runOnFx(() -> {
            TranscriptModel t = sessions.chat(collaborative).transcript();
            TranscriptEvent.PlanWait waiting = t.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.PlanWait w && w.id() == t.waitingPlan())
                    .map(TranscriptEvent.PlanWait.class::cast)
                    .findFirst()
                    .orElse(null);
            assertNotNull(waiting);
            assertNotNull(waiting.implement());
            assertEquals("ask", waiting.implement().id(), "implemented in the mode picked");
            assertFalse(sessions.chat(collaborative).session.planLocked(), "not plan only: not held");
        });

        String autonomous = compose(sessions, "Rename the module", "", "", ObjectivePolicy.Autonomy.AUTONOMOUS);
        String reply = awaitDone(sessions, autonomous, r -> r.endsWith("Rename the module]]"), "its turn is done");
        assertTrue(reply.startsWith("MODE[ask]"), "started in the mode picked: " + reply);
        assertTrue(reply.contains("Autonomy: autonomous"), reply);
        assertEquals(
                ObjectivePolicy.Autonomy.AUTONOMOUS,
                objectiveOf(autonomous).policy().autonomy());
    }

    /** Plan only is not offered for an agent known to have no plan mode, and the choice falls back. */
    @Test
    void planOnlyIsNotOfferedForAnAgentWithNoPlanMode() throws Exception {
        AdeSessions sessions = openAde(true);
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveComposer composer = sessions.startScreen().objective;
            assertNotNull(composer);
            composer.autonomy(ObjectivePolicy.Autonomy.PLAN_ONLY);
            composer.modes(List.of(new AcpJson.ModeInfo("ask", "Ask", ""), new AcpJson.ModeInfo("code", "Code", "")));
            assertEquals(ObjectivePolicy.Autonomy.COLLABORATIVE, composer.autonomy(), "fell back");
            MenuItem planOnly = composer.autonomyChip.getItems().getFirst();
            assertTrue(planOnly.isDisable());
            assertEquals(
                    tr(
                            "ade.objective.autonomy.noPlanMode",
                            AdeObjectives.autonomyName(ObjectivePolicy.Autonomy.PLAN_ONLY)),
                    planOnly.getText());
            composer.modes(List.of());
            composer.autonomy(ObjectivePolicy.Autonomy.PLAN_ONLY);
            assertEquals(ObjectivePolicy.Autonomy.PLAN_ONLY, composer.autonomy(), "not known yet: offered");
        });
    }

    /**
     * Before: Send cleared the composer, so a worktree that could not be made (here a base that is not there) put the
     * outcome back in the field but not the rest: the criteria, constraints and budget typed were gone, and Start
     * without a worktree started an objective with none. Now they are back too, and go with that start.
     */
    @Test
    void aWorktreeThatCannotBeMadePutsTheObjectiveBack() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("project"));
        WindowMcpBridgeFxTest.git(repo, "init", "-q", "-b", "main");
        WindowMcpBridgeFxTest.git(repo, "config", "user.email", "editora-test@example.invalid");
        WindowMcpBridgeFxTest.git(repo, "config", "user.name", "Editora Test");
        WindowMcpBridgeFxTest.git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "a\n");
        WindowMcpBridgeFxTest.git(repo, "add", "a.txt");
        WindowMcpBridgeFxTest.git(repo, "commit", "-q", "-m", "first");
        AdeSessions sessions = openAde(true);
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.NEW_SESSION));
        AdeStartScreen screen = FxTestSupport.callOnFx(sessions::startScreen);
        Await.until(() -> onFx(() -> screen.model().git()), "the project's check read");
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveComposer composer = screen.objective;
            assertNotNull(composer);
            if (!composer.on()) {
                composer.toggle.fire();
            }
            assertTrue(screen.worktree.isSelected(), "a Git project: the session asks for a worktree");
            composer.criteria.setText("Spaces trimmed\nTests pass");
            composer.constraints.setText("Only the parser");
            composer.askBudget = was -> java.util.Optional.of(new double[] {20, 0, 5});
            composer.budgetChip.fire();
            screen.model().base("no-such-branch");
            screen.input.setText("Trim the spaces");
            Event.fireEvent(screen.input, enter());
        });
        Await.until(() -> onFx(screen.startWithout::isVisible), "the reason said under the card");
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveComposer composer = screen.objective;
            assertNull(sessions.shownId(), "nothing started");
            assertEquals("Trim the spaces", screen.input.getText(), "the outcome is back");
            assertTrue(composer.on(), "the composer still on");
            assertEquals("Spaces trimmed\nTests pass", composer.criteria.getText(), "the criteria are back");
            assertEquals("Only the parser", composer.constraints.getText(), "the constraints are back");
            assertEquals(20, composer.limits().maxTurns(), "the budget is back");
            screen.startWithout.fire();
        });
        Await.until(() -> onFx(() -> sessions.shownId() != null), "the session started without a worktree");
        String chat = FxTestSupport.callOnFx(sessions::shownId);
        Objective o = objectiveOf(chat);
        assertEquals(
                List.of("Spaces trimmed", "Tests pass"),
                o.criteria().stream().map(Criterion::text).toList());
        assertEquals("Only the parser", o.constraints());
        assertEquals(20, o.budget().maxTurns());
        FxTestSupport.runOnFx(() -> {
            assertEquals("", screen.input.getText(), "the outcome went with the session");
            assertEquals("", screen.objective.criteria.getText(), "the next objective starts empty");
        });
        awaitDone0(sessions, chat, r -> !r.isEmpty(), "the first turn answered");
    }

    /** Switched off, the start screen has no composer, and a start makes no objective. */
    @Test
    void switchedOffTheStartScreenHasNoComposer() throws Exception {
        AdeSessions sessions = openAde(false);
        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            assertNull(screen.objective);
            assertNull(sessions.objectives());
            assertTrue(screen.moreOptions.isVisible());
        });
        assertFalse(Files.exists(fx.shared.getConfigDir().resolve(ObjectiveStore.DIRECTORY_NAME)));
    }
}
