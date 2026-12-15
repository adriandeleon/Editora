package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.control.Button;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.agent.LoopWatch;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Looks stuck (H7 of docs/ade-harness-wants.md) in a real ADE window: an agent that makes the same call three times
 * ({@link FakeAcpAgent}'s {@code #loop}) has its row wait on you, "Looks stuck", and its decision dock offers Nudge,
 * Let it run and Stop. Nudge steers an agent that takes a message during a turn (the {@code steer} scenario, as the
 * Claude Code CLI) and queues the note for any other ACP agent; Let it run hides the card; Stop ends the turn.
 */
@Tag("fx")
class AdeLooksStuckFxTest {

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

    /** An ADE window whose agent is the fake one in {@code scenario}. */
    private AdeSessions openAde(String scenario) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine(scenario));
            s.setMcpSupport(false);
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

    private static String replies(TranscriptModel transcript) {
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : transcript.entries()) {
            if (e instanceof TranscriptEvent.AgentText text) {
                out.append(text.text());
            }
        }
        return out.toString();
    }

    private static SessionRecord record(AdeSessions sessions, String id) {
        return sessions.catalog().find(id).orElseThrow();
    }

    /** Waits for chat {@code id} to look stuck, then checks its row, the waiting count and its dock's card. */
    private static void awaitStuck(AdeSessions sessions, String id) throws Exception {
        Await.until(() -> onFx(() -> sessions.list().looksStuck(id)), "the chat looks stuck");
        FxTestSupport.runOnFx(() -> {
            assertEquals(LoopWatch.Rule.SAME_CALL, sessions.looksStuck.stuck(id));
            assertTrue(sessions.chat(id).transcript().busy(), "the ADE stops nothing by itself");
            SessionRecord r = record(sessions, id);
            assertEquals(SessionRecord.Status.NEEDS_YOU, sessions.list().shownStatus(r), "its row waits on you");
            assertTrue(sessions.attention.waiting().get() >= 1, "counted as waiting on you");
            AdeDecisionDock dock = sessions.composer().dock();
            assertNotNull(dock);
            assertTrue(dock.stuckShown(), "the dock shows the card");
            assertTrue(dock.waits());
            assertFalse(dock.blocks(), "a stuck card blocks nothing: text still goes to the agent");
            assertEquals(
                    AdeLooksStuck.title(LoopWatch.Rule.SAME_CALL), dock.stuck().title());
            assertEquals(tr("ade.dock.placeholder.stuck"), sessions.composer().placeholder());
            List<String> labels =
                    dock.stuckButtons().stream().map(Button::getText).toList();
            assertEquals(List.of(tr("ade.stuck.nudge"), tr("ade.stuck.letRun"), tr("ade.stuck.stop")), labels);
        });
    }

    /** Whether chat {@code id} no longer looks stuck anywhere: its row, the watch and the dock. */
    private static boolean notStuck(AdeSessions sessions, String id) {
        return !sessions.list().looksStuck(id)
                && sessions.looksStuck.stuck(id) == null
                && !sessions.composer().dock().stuckShown();
    }

    /** The Claude Code CLI's way (the {@code steer} scenario): Nudge goes into the turn that runs. */
    @Test
    void aCliTurnLooksStuckAndNudgeSteersTheNoteIntoIt() throws Exception {
        AdeSessions sessions = openAde("steer");
        String id = startChat(sessions, "work #loop");
        awaitStuck(sessions, id);
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(() -> onFx(() -> sessions.chat(id).session.canSteer()), "the agent can take a message");

        FxTestSupport.runOnFx(() -> {
            sessions.composer().dock().stuckButtons().getFirst().fire(); // Nudge
            assertTrue(notStuck(sessions, id), "the card goes at once");
            assertTrue(sessions.chatActions.queued(id).isEmpty(), "sent into the turn, not queued");
        });
        String note = LoopWatch.note(LoopWatch.Rule.SAME_CALL);
        Await.until(() -> onFx(() -> replies(transcript).contains("STEERED[[" + note + "|")), "the agent got the note");
        Await.until(() -> onFx(() -> !transcript.busy()), "the turn the note went into ended");
        FxTestSupport.runOnFx(() -> assertTrue(notStuck(sessions, id)));
    }

    /** An ACP agent that takes no message during a turn: Let it run, Nudge (queued) and Stop. */
    @Test
    void anAcpTurnLooksStuckAndLetItRunNudgeAndStopEachAnswerIt() throws Exception {
        AdeSessions sessions = openAde("ok");

        // Let it run: the card goes, the turn runs on, the watch starts again.
        String first = startChat(sessions, "work #loop");
        awaitStuck(sessions, first);
        FxTestSupport.runOnFx(() -> {
            sessions.composer().dock().stuckButtons().get(1).fire();
            assertTrue(notStuck(sessions, first));
            assertTrue(sessions.chat(first).transcript().busy(), "still running");
            assertFalse(sessions.composer().dock().isVisible(), "nothing else waits: the dock goes");
            assertEquals(tr("ade.composer.prompt"), sessions.composer().placeholder());
        });

        // Nudge: this agent takes no message during a turn, so the note waits in the queue as the next prompt.
        String second = startChat(sessions, "again #loop");
        awaitStuck(sessions, second);
        FxTestSupport.runOnFx(() -> {
            assertFalse(sessions.chat(second).session.canSteer());
            sessions.composer().dock().stuckButtons().getFirst().fire();
            assertTrue(notStuck(sessions, second));
            List<AgentPanel.Outgoing> queued = sessions.chatActions.queued(second);
            assertEquals(1, queued.size(), "queued");
            assertEquals(
                    LoopWatch.note(LoopWatch.Rule.SAME_CALL), queued.getFirst().text());
        });

        // Stop: the turn ends, and the card with it.
        String third = startChat(sessions, "once more #loop");
        awaitStuck(sessions, third);
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(third).transcript());
        FxTestSupport.runOnFx(
                () -> sessions.composer().dock().stuckButtons().get(2).fire());
        Await.until(() -> onFx(() -> !transcript.busy()), "the turn stopped");
        FxTestSupport.runOnFx(() -> {
            assertTrue(notStuck(sessions, third));
            assertNull(sessions.looksStuck.stuck(third));
            assertNotEquals(SessionRecord.Status.NEEDS_YOU, sessions.list().shownStatus(record(sessions, third)));
        });
    }
}
