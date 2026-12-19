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
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveAttention;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.TurnRecord;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The lifecycle the blueprint draws, end to end in the ADE window with the fake ACP agent (C2,
 * docs/design/ade/comparison-plan.md): Pause and Stop make an objective pausing until its turn ends, then paused, and
 * Resume asks its lead to go on; Save as Draft keeps an objective with no session, which Mission Control starts from
 * the start screen; Accept and Commit is integrating until the commit is made, back to review when it is cancelled,
 * and Accept and Open PR is completed once the session has its pull request; and two objectives run at once, each in
 * its own worktree, neither seeing the other's files (the phase 2 gate).
 */
@Tag("fx")
class AdeObjectiveLifecycleFxTest {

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

    private ObjectiveStore store() {
        try {
            return ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Objective objectiveOf(AdeSessions sessions, String chatId) throws Exception {
        Await.until(() -> onFx(() -> store().openFor(chatId).isPresent()), "the objective of " + chatId + " stored");
        return store().openFor(chatId).orElseThrow();
    }

    private void awaitState(String objectiveId, ObjectiveState state, String what) throws InterruptedException {
        Await.until(() -> store().find(objectiveId).orElseThrow().state() == state, what);
    }

    /** The states objective {@code id} went through, from its event log, in order. */
    private List<ObjectiveState> statesOf(String id) {
        List<ObjectiveState> out = new ArrayList<>();
        List<ObjectiveEvent> events;
        try {
            events = store().events(id);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        for (ObjectiveEvent e : events) {
            if (e.kind() == ObjectiveEvent.Kind.STATE && e.to() != null) {
                out.add(e.to());
            }
        }
        return out;
    }

    @Test
    void pauseAndStopArePausingUntilTheTurnEndsAndResumeGoesOn() throws Exception {
        AdeSessions sessions = openAde();
        String chat = startFor(sessions, "Retry payments", "work on it #hang", false, "");
        String id = objectiveOf(sessions, chat).id();
        awaitState(id, ObjectiveState.RUNNING, "the objective runs");
        AdeObjectiveCard card = fxGet(sessions::objectiveCard);
        Await.until(() -> onFx(() -> card.pauseButton().isVisible()), "Pause shows while a run works");
        assertFalse(fxGet(() -> card.resumeButton().isVisible()), "Resume only once paused");

        FxTestSupport.runOnFx(() -> card.pauseButton().fire());
        awaitState(id, ObjectiveState.PAUSED, "paused once its turn ended");
        assertEquals(Objective.Reasons.STOPPED, store().find(id).orElseThrow().stateReason());
        List<ObjectiveState> states = statesOf(id);
        assertEquals(
                ObjectiveState.PAUSING,
                states.get(states.size() - 2),
                "pausing before paused: its turn was still running " + states);
        Await.until(() -> onFx(() -> card.resumeButton().isVisible()), "Resume shows once paused");
        assertFalse(fxGet(() -> card.pauseButton().isVisible()));

        String resume = tr("ade.objective.resume.prompt");
        FxTestSupport.runOnFx(() -> card.resumeButton().fire());
        Await.until(
                () -> onFx(() -> sessions.chat(chat).transcript().entries().stream()
                        .anyMatch(e -> e instanceof TranscriptEvent.UserPrompt p
                                && p.text().equals(resume))),
                "Resume asked the lead to go on");
        awaitState(id, ObjectiveState.REVIEW_READY, "resumed, it ran to the end of its turn");
        states = statesOf(id);
        assertEquals(
                List.of(ObjectiveState.PAUSED, ObjectiveState.RUNNING, ObjectiveState.REVIEW_READY),
                states.subList(states.size() - 3, states.size()),
                "it ran again after the pause");

        // Stop pressed on the session: the same path.
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("more #hang");
            sessions.composer().submit();
        });
        awaitState(id, ObjectiveState.RUNNING, "it runs again");
        FxTestSupport.runOnFx(sessions::stop);
        awaitState(id, ObjectiveState.PAUSED, "Stop paused it once its turn ended");
        states = statesOf(id);
        assertEquals(ObjectiveState.PAUSING, states.get(states.size() - 2), "Stop: pausing first " + states);

        // Pause is also a command, and refused when nothing runs.
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.PAUSE));
        assertEquals(ObjectiveState.PAUSED, store().find(id).orElseThrow().state(), "already paused: nothing");
    }

    @Test
    void aDraftHasNoSessionUntilMissionControlStartsItFromTheStartScreen() throws Exception {
        AdeSessions sessions = openAde();
        // A session for another objective shows first: the start screen covers it, its card with it.
        String other = startFor(sessions, "Retry payments", "look #echo", false, "");
        awaitTurn(sessions, other, "look #echo");
        FxTestSupport.runOnFx(() -> sessions.askNewSession = null);
        int records = fxGet(() -> sessions.catalog().list().size());
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            AdeStartScreen screen = sessions.startScreen();
            AdeObjectiveComposer composer = screen.objective;
            assertNotNull(composer);
            composer.toggle.fire();
            assertTrue(composer.saveDraft.isVisible(), "Save as Draft under the criteria");
            composer.criteria.setText("Retries are logged");
            composer.constraints.setText("Keep the API");
            screen.input.setText("Retry card payments");
            composer.saveDraft.fire();
            assertEquals("", screen.input.getText(), "the screen is cleared for the next one");
            assertEquals("", composer.criteria.getText());
        });
        Await.until(() -> store().list().stream().anyMatch(o -> o.state() == ObjectiveState.DRAFT), "the draft stored");
        Objective draft = store().list().stream()
                .filter(o -> o.state() == ObjectiveState.DRAFT)
                .findFirst()
                .orElseThrow();
        FxTestSupport.drainFx();
        assertEquals(
                null,
                fxGet(sessions::objectiveCard),
                "the covered session's card stays under the start screen when the draft is stored");
        assertEquals(ObjectiveState.DRAFT, draft.state());
        assertEquals(List.of(), draft.runIds(), "no session for a draft");
        assertEquals(project.toString(), draft.projectFolder());
        assertEquals("Keep the API", draft.constraints());
        assertEquals(records, fxGet(() -> sessions.catalog().list().size()), "nothing started");
        assertEquals(ObjectiveAttention.Group.NEEDS_YOU, ObjectiveAttention.group(draft));

        // Mission Control's row opens it: the start screen, filled; Send starts it.
        FxTestSupport.runOnFx(() -> sessions.objectives().open(draft.id(), AdeObjectives.Focus.OVERVIEW, ""));
        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            AdeObjectiveComposer composer = screen.objective;
            assertEquals("Retry card payments", screen.input.getText());
            assertTrue(composer.on());
            assertEquals("Retries are logged", composer.criteria.getText());
            assertEquals("Keep the API", composer.constraints.getText());
            assertEquals(draft.id(), composer.draftId());
            screen.input.setText("Retry card payments #echo");
            Event.fireEvent(screen.input, enter());
        });
        Await.until(
                () -> onFx(() -> sessions.shownId() != null
                        && !sessions.shownId().equals(other)
                        && sessions.chat(sessions.shownId()) != null),
                "the new session started and shows");
        String chat = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(
                () -> store().find(draft.id()).orElseThrow().runIds().equals(List.of(chat)),
                "the draft has the session as its lead");
        assertEquals(2, store().list().size(), "the draft itself started, not a third objective");
        awaitTurn(sessions, chat, "Retry card payments #echo");
        Objective started = store().find(draft.id()).orElseThrow();
        assertNotEquals(ObjectiveState.DRAFT, started.state());
        assertEquals("Retry card payments #echo", started.outcome(), "Send took what the screen said");
        List<ObjectiveEvent.Kind> kinds =
                store().events(draft.id()).stream().map(ObjectiveEvent::kind).toList();
        assertTrue(kinds.contains(ObjectiveEvent.Kind.STARTED), kinds.toString());
        assertTrue(kinds.contains(ObjectiveEvent.Kind.BRIEF_SENT), "its brief went with the first prompt " + kinds);
        assertTrue(
                fxGet(() -> sessions.chat(chat).transcript().lastReply()).contains("Retries are logged"),
                "the agent got the draft's criteria in its brief");
    }

    @Test
    void acceptAndCommitIsIntegratingUntilTheCommitAndAPullRequestCompletesIt() throws Exception {
        AdeSessions sessions = openAde();
        String chat = startFor(
                sessions, "Retry payments", "#steps[Fix it=completed] #disk[src/Retry.java=v1]", true, "retry");
        String id = objectiveOf(sessions, chat).id();
        awaitState(id, ObjectiveState.REVIEW_READY, "its run finished");
        AdeObjectiveCard card = fxGet(sessions::objectiveCard);
        Await.until(() -> onFx(() -> card.acceptAndMenu().isVisible()), "Accept and… on the card");
        MenuItem commit = fxGet(() -> card.acceptAndMenu().getItems().get(0));
        assertEquals(tr("ade.objective.integrate.commit"), commit.getText());

        // Cancelled: back to review.
        Dialogs.answerWith(asked -> null);
        FxTestSupport.runOnFx(commit::fire);
        Await.until(
                () -> statesOf(id).contains(ObjectiveState.INTEGRATING)
                        && store().find(id).orElseThrow().state() == ObjectiveState.REVIEW_READY,
                "integrating, then back to review when the commit was cancelled");

        // Made: completed.
        SessionRecord r = fxGet(() -> sessions.catalog().find(chat).orElseThrow());
        Path tree = Path.of(r.worktreeFolder());
        String head = git(tree, "rev-parse", "HEAD").strip();
        Dialogs.answerWith(asked -> asked.answer(tr("ade.commit.action")));
        FxTestSupport.runOnFx(commit::fire);
        awaitState(id, ObjectiveState.COMPLETED, "completed once the commit was made");
        assertNotEquals(head, git(tree, "rev-parse", "HEAD").strip(), "a commit was made");
        List<ObjectiveState> states = statesOf(id);
        assertEquals(ObjectiveState.INTEGRATING, states.get(states.size() - 2), states.toString());

        // Accept and Open PR: completed once the session has its pull request.
        String second =
                startFor(sessions, "Log retries", "#steps[Log it=completed] #disk[src/Log.java=v1]", true, "log");
        String prId = objectiveOf(sessions, second).id();
        awaitState(prId, ObjectiveState.REVIEW_READY, "its run finished");
        store().apply(
                        prId,
                        new ObjectiveCommand.Integrate(ObjectiveCommand.Integration.PR, false),
                        System.currentTimeMillis());
        awaitState(prId, ObjectiveState.INTEGRATING, "integrating while the pull request is opened");
        Await.until(
                () -> onFx(() ->
                        fxGet(sessions::objectiveCard).backToReviewButton().isVisible()),
                "Back to Review while integrating");
        FxTestSupport.runOnFx(() -> sessions.update(second, x -> x.withPullRequest(12, "github")));
        awaitState(prId, ObjectiveState.COMPLETED, "completed once the pull request exists");
    }

    @Test
    void twoObjectivesRunAtOnceEachInItsOwnWorktree() throws Exception {
        AdeSessions sessions = openAde();
        String a = startFor(sessions, "Retry payments", "first #gated", true, "obj-a");
        String b = startFor(sessions, "Log retries", "first #gated", true, "obj-b");
        String idA = objectiveOf(sessions, a).id();
        String idB = objectiveOf(sessions, b).id();
        Await.until(
                () -> store().find(idA).orElseThrow().state() == ObjectiveState.RUNNING
                        && store().find(idB).orElseThrow().state() == ObjectiveState.RUNNING,
                "both objectives run at the same time");
        Path treeA =
                Path.of(fxGet(() -> sessions.catalog().find(a).orElseThrow().worktreeFolder()));
        Path treeB =
                Path.of(fxGet(() -> sessions.catalog().find(b).orElseThrow().worktreeFolder()));
        assertNotEquals(treeA, treeB, "each in its own worktree");

        Files.writeString(treeA.resolve(FakeAcpAgent.GATE), "");
        awaitState(idA, ObjectiveState.REVIEW_READY, "the first finished");
        assertEquals(
                ObjectiveState.RUNNING,
                store().find(idB).orElseThrow().state(),
                "the other still runs: one's end is not the other's");
        Files.writeString(treeB.resolve(FakeAcpAgent.GATE), "");
        awaitState(idB, ObjectiveState.REVIEW_READY, "the second finished");

        turn(sessions, a, "#steps[Write a=completed] #disk[a.txt=one]");
        turn(sessions, b, "#steps[Write b=completed] #disk[b.txt=two]");
        Await.until(
                () -> files(store().find(idA).orElseThrow()).contains("a.txt")
                        && files(store().find(idB).orElseThrow()).contains("b.txt"),
                "each kept its turn for review");
        assertEquals(List.of("a.txt"), files(store().find(idA).orElseThrow()), "A's review has A's file only");
        assertEquals(List.of("b.txt"), files(store().find(idB).orElseThrow()), "B's review has B's file only");
        assertTrue(Files.exists(treeA.resolve("a.txt")) && !Files.exists(treeA.resolve("b.txt")));
        assertTrue(Files.exists(treeB.resolve("b.txt")) && !Files.exists(treeB.resolve("a.txt")));
        assertFalse(
                Files.exists(project.resolve("a.txt")) || Files.exists(project.resolve("b.txt")), "nor the project");
        assertNotEquals(
                store().find(idA).orElseThrow().runIds(),
                store().find(idB).orElseThrow().runIds(),
                "each its own run");
    }

    /** Sends {@code prompt} to session {@code id}, shown first, and waits for its turn's end. */
    private void turn(AdeSessions sessions, String id, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.open(sessions.catalog().find(id).orElseThrow());
            sessions.composer().setText(prompt);
            sessions.composer().submit();
        });
        awaitTurn(sessions, id, prompt);
    }

    private static List<String> files(Objective o) {
        List<String> out = new ArrayList<>();
        for (TurnRecord t : o.review().turns()) {
            for (String f : t.files()) {
                if (!f.equals(FakeAcpAgent.GATE)) { // the fake's own gate, written by the test to end a turn
                    out.add(f);
                }
            }
        }
        return out;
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
