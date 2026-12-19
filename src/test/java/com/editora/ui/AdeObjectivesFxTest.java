package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.scene.Node;
import javafx.scene.control.CheckBox;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.objective.Criterion;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveEvent;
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
 * Objectives end to end in the ADE (docs/design/ade/gap-analysis.md §8, O1), with the fake ACP agent: made from a
 * session, the objective's brief goes with the next prompt once and a line says so; the run's turn moves it to Ready
 * for review; a criterion is marked on its card; Accept with criteria unmet asks, and a yes is recorded as such. After
 * a restart, what the quit cut off is paused with its reason, and a brief never sent goes with the next prompt. With
 * the switch off, the window has no objectives at all.
 */
@Tag("fx")
class AdeObjectivesFxTest {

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

    private void closeAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the ADE window closed");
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

    /** Waits until chat {@code id}'s turn that ends with {@code prompt} is done. */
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
                            && lastReply(chat.transcript()).endsWith(prompt + "]]");
                }),
                "the turn of '" + prompt + "' is done");
    }

    private static List<TranscriptEvent.UserPrompt> prompts(TranscriptModel transcript) {
        return transcript.entries().stream()
                .filter(TranscriptEvent.UserPrompt.class::isInstance)
                .map(TranscriptEvent.UserPrompt.class::cast)
                .toList();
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

    private ObjectiveStore store() {
        try {
            return ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Makes the shown chat {@code id} an objective with two criteria, as the Make Objective dialog would. */
    private String make(AdeSessions sessions, String id) throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeObjectives objectives = sessions.objectives();
            assertNotNull(objectives, "switched on: the window has objectives");
            assertNull(sessions.objectiveCard(), "no objective, no card");
            objectives.ask = (draft, making) -> {
                assertTrue(making);
                assertFalse(draft.outcome().isBlank(), "the outcome starts as the session's title");
                return Optional.of(
                        new AdeObjectives.Draft("Ship the parser", List.of("tests pass", " ", "docs updated")));
            };
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows over the transcript");
        Await.until(() -> onFx(() -> tr("ade.objective.made").equals(fx.ade().echoText())), "said made");
        return FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
    }

    private Objective find(String objectiveId) {
        return store().find(objectiveId).orElseThrow();
    }

    @Test
    void anObjectiveGoesToTheAgentOnceMovesWithItsRunAndIsAcceptedUnmetOnlyWhenSaid() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");

        String oid = make(sessions, id);
        Objective made = find(oid);
        assertEquals(ObjectiveState.READY, made.state(), "the session's turn before it did not work on it");
        assertEquals(
                List.of("tests pass", "docs updated"),
                made.criteria().stream().map(Criterion::text).toList());
        assertEquals(List.of(id), made.runIds());
        assertTrue(Files.isRegularFile(store().eventLog(oid)));

        // The next prompt carries the brief, once; a line under the prompt says so.
        submit(sessions, "go on #echo");
        awaitTurn(sessions, id, "go on #echo");
        FxTestSupport.runOnFx(() -> {
            TranscriptModel t = sessions.chat(id).transcript();
            String reply = lastReply(t);
            assertTrue(reply.contains("## Objective (revision 1)"), reply);
            assertTrue(reply.contains("Outcome: Ship the parser"), reply);
            assertTrue(reply.contains("c1: tests pass"), reply);
            TranscriptEvent.UserPrompt shown = prompts(t).getLast();
            assertEquals("go on #echo", shown.text(), "the prompt shows as typed");
            assertEquals(tr("ade.objective.briefSent"), shown.context());
        });
        Await.until(() -> find(oid).state() == ObjectiveState.REVIEW_READY, "the run's turn ended: Ready for review");

        submit(sessions, "and more #echo");
        awaitTurn(sessions, id, "and more #echo");
        FxTestSupport.runOnFx(() -> assertFalse(
                lastReply(sessions.chat(id).transcript()).contains("## Objective"),
                "once: the next prompt goes alone"));
        Await.until(() -> find(oid).state() == ObjectiveState.REVIEW_READY, "and back to Ready for review");

        // A criterion is marked in the Tests view, the Run pane's objective part (C1).
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveSection tests = sessions.objectiveView(AdeObjectiveWorkspace.View.TESTS);
            List<Node> boxes = List.copyOf(tests.lookupAll(".ade-objective-criterion"));
            assertEquals(2, boxes.size());
            CheckBox first = (CheckBox) boxes.getFirst();
            assertTrue(first.isVisible() && first.getText().contains("tests pass"));
            first.fire();
        });
        Await.until(() -> find(oid).criterion("c1").orElseThrow().met(), "c1 marked met");
        Await.until(
                () -> onFx(() -> {
                    Objective shown = sessions.objectiveCard().shown();
                    return shown != null && shown.metCount() == 1;
                }),
                "the card shows it");

        // Accept with c2 unmet asks; a no leaves it, a yes completes it and says it was accepted unmet.
        AtomicInteger asked = new AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().confirmUnmet = o -> {
                asked.incrementAndGet();
                return false;
            };
            fx.ade().registry().run(AdeObjectives.ACCEPT);
        });
        FxTestSupport.drainFx();
        assertEquals(1, asked.get());
        assertEquals(ObjectiveState.REVIEW_READY, find(oid).state(), "a no leaves it as it was");
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().confirmUnmet = o -> {
                asked.incrementAndGet();
                return true;
            };
            fx.ade().registry().run(AdeObjectives.ACCEPT);
        });
        Await.until(() -> find(oid).state() == ObjectiveState.COMPLETED, "accepted");
        assertEquals(2, asked.get());
        assertEquals(Objective.Reasons.ACCEPTED_UNMET, find(oid).stateReason());
        Await.until(
                () -> onFx(() -> {
                    AdeObjectiveCard card = sessions.objectiveCard();
                    return card != null
                            && card.shown().state() == ObjectiveState.COMPLETED
                            && !card.lookup(".ade-objective-action").getParent().isVisible();
                }),
                "the card shows it ended, without its actions");

        // Ended: the commands say the session has none open.
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeObjectives.CANCEL);
            assertEquals(tr("ade.objective.none"), fx.ade().echoText());
        });

        // The history, in order, and no free text in it.
        List<ObjectiveEvent> events = store().events(oid);
        assertEquals(ObjectiveEvent.Kind.CREATED, events.getFirst().kind());
        assertTrue(events.stream().anyMatch(e -> e.kind() == ObjectiveEvent.Kind.BRIEF_SENT));
        assertTrue(events.stream()
                .anyMatch(e -> e.kind() == ObjectiveEvent.Kind.STATE && e.to() == ObjectiveState.RUNNING));
        assertTrue(events.stream().anyMatch(e -> e.kind() == ObjectiveEvent.Kind.CRITERION));
        // Each of the two turns ran once: the previous turn's Done, still in the catalog as a prompt goes, never
        // bounced it back to Ready for review before the turn began (seen in the app, 2026-12-16).
        assertEquals(
                2,
                events.stream()
                        .filter(e -> e.kind() == ObjectiveEvent.Kind.STATE && e.to() == ObjectiveState.RUNNING)
                        .count(),
                "Running once per turn: " + events);
        assertEquals(
                2,
                events.stream()
                        .filter(e -> e.kind() == ObjectiveEvent.Kind.STATE && e.to() == ObjectiveState.REVIEW_READY)
                        .count(),
                "Ready for review once per turn: " + events);
        ObjectiveEvent last = events.getLast();
        assertEquals(ObjectiveState.COMPLETED, last.to());
        assertEquals(Objective.Reasons.ACCEPTED_UNMET, last.detail());
        for (int i = 0; i < events.size(); i++) {
            assertEquals(i + 1, events.get(i).seq(), "numbered without a gap");
            assertFalse(events.get(i).detail().contains("parser"), "the log holds no outcome text");
        }
    }

    @Test
    void aRestartPausesWhatTheQuitCutOffAndABriefNeverSentGoesWithTheNextPrompt() throws Exception {
        start();
        AdeSessions first = openAde();
        String id = startChat(first, "look around #echo");
        awaitTurn(first, id, "look around #echo");
        String oid = make(first, id);
        closeAde();

        // As if the app had quit mid-turn: the store says the objective runs; the catalog, that nothing does.
        store().apply(oid, new ObjectiveCommand.RunWorking(), System.currentTimeMillis());
        assertEquals(ObjectiveState.RUNNING, find(oid).state());

        AdeSessions second = openAde();
        Await.until(
                () -> find(oid).state() == ObjectiveState.PAUSED
                        && Objective.Reasons.INTERRUPTED.equals(find(oid).stateReason()),
                "the first look after the launch paused it, saying why");
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        Await.until(
                () -> onFx(() -> {
                    AdeObjectiveCard card = second.objectiveCard();
                    return card != null
                            && card.shown().state() == ObjectiveState.PAUSED
                            && AdeObjectiveCard.stateText(card.shown())
                                    .contains(tr("ade.objective.reason.interrupted"));
                }),
                "the card says it was interrupted");

        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.OPEN_SESSION));
        Await.until(() -> onFx(() -> second.chat(id) != null), "the chat is open again");
        submit(second, "carry on #echo");
        awaitTurn(second, id, "carry on #echo");
        FxTestSupport.runOnFx(() -> assertTrue(
                lastReply(second.chat(id).transcript()).contains("Outcome: Ship the parser"),
                "the brief never sent went with the first prompt after the restart"));
        Await.until(() -> find(oid).state() == ObjectiveState.REVIEW_READY, "it ran again, then Ready for review");
    }

    @Test
    void switchedOffTheWindowHasNoObjectivesNorTheirCommands() throws Exception {
        System.clearProperty(ObjectiveStores.SWITCH);
        start();
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            assertNull(sessions.objectives());
            assertNull(sessions.objectiveCard());
            assertFalse(fx.ade().registry().get(AdeObjectives.MAKE).isPresent(), "no command");
            assertFalse(sessions.menuRows().contains(AdeObjectives.MAKE), "no menu row");
        });
        assertFalse(
                Files.exists(dir.resolve("config").resolve(ObjectiveStore.DIRECTORY_NAME)),
                "nothing written: no objectives folder");
    }
}
