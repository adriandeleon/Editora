package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.control.Button;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stop on a chat whose agent is still starting (ADE Linux re-check 2026-12-11, observation 9): the turn showed as
 * working, but Stop did nothing and said nothing, because the session had no id to cancel yet. The Stop is held: the
 * prompt never goes, and the turn ends cancelled as soon as the session is up, as Stop does once the agent runs.
 */
@Tag("fx")
class AdeStopWhileStartingFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        AgentSession.beforePromptWrite = session -> {};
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

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static String transcriptText(TranscriptModel t) {
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : t.entries()) {
            if (e instanceof TranscriptEvent.AgentText text) {
                out.append(text.text());
            } else if (e instanceof TranscriptEvent.Line line) {
                out.append('\n').append(line.text()).append('\n');
            }
        }
        return out.toString();
    }

    /** Opens the ADE on {@code project} with an agent whose session/new waits for the gate file. */
    private AdeSessions openHeld(Path project) throws Exception {
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            // session/new answers only once the test creates the gate in the agent's folder.
            s.setAgentCommand(FakeAcpAgent.commandLine("slownew"));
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

    /** Starts a chat in {@code project} with {@code prompt}; its turn shows as working while the agent starts. */
    private String startHeld(AdeSessions sessions, Path project, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(() -> {
                    String shown = sessions.shownId();
                    return shown != null
                            && sessions.chat(shown) != null
                            && sessions.chat(shown).transcript().busy()
                            && sessions.chat(shown).transcript().entries().stream()
                                    .anyMatch(e -> e instanceof TranscriptEvent.UserPrompt p
                                            && p.text().equals(prompt));
                }),
                "the turn shows as working while the agent starts");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        return id;
    }

    @Test
    void stopWhileTheAgentStartsEndsTheTurnOnceItIsUpAndItsPromptNeverGoes() throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
        AdeSessions sessions = openHeld(project);
        String id = startHeld(sessions, project, "first #echo");
        TranscriptModel t = FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());

        // Stop before the agent has a session: held, and said.
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.STOP));
        assertTrue(FxTestSupport.callOnFx(t::busy), "still working until the session is up");

        assertEquals(
                tr("ade.session.stoppingOnceStarted"),
                FxTestSupport.callOnFx(() -> fx.ade().echoText()),
                "it says the Stop waits for the agent");

        Files.createFile(project.resolve(FakeAcpAgent.GATE)); // now its session comes up
        Await.until(() -> onFx(() -> !t.busy()), "the turn ends once the session is up");
        assertEquals("", FxTestSupport.callOnFx(() -> fx.ade().echoText()), "and that line goes with the turn");
        String shown = FxTestSupport.callOnFx(() -> transcriptText(t));
        assertTrue(shown.contains(tr("agent.turnCancelled")), "ended as stopped: " + shown);
        assertFalse(shown.contains("PROMPT[[first"), "the held prompt never went: " + shown);

        // The session it started is the chat's: the next prompt goes, and only that one.
        FxTestSupport.runOnFx(() -> sessions.send("second #echo"));
        Await.until(
                () -> onFx(() -> transcriptText(t).contains("PROMPT[[second #echo]]")), "the next prompt is answered");
        String after = FxTestSupport.callOnFx(() -> transcriptText(t));
        assertFalse(after.contains("PROMPT[[first"), "the stopped prompt never went later either: " + after);
    }

    /**
     * Review of #2288: the prompt went from waiting to sent off the FX thread, and only then was written; a Stop in
     * between sent {@code session/cancel} before the prompt, which the agent ignored, and the turn ran on. Stop now
     * waits for the write, so its cancel follows the prompt and ends the turn.
     */
    @Test
    void stopBetweenThePromptsDispatchAndItsWriteStillEndsTheTurn() throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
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
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        Thread fxThread = FxTestSupport.callOnFx(Thread::currentThread);
        java.util.concurrent.CountDownLatch stopped = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean offFx = new java.util.concurrent.atomic.AtomicBoolean();
        // Between the dispatch and the write: Stop on the FX thread, and wait until it ran or waits for the write.
        AgentSession.beforePromptWrite = session -> {
            if (Thread.currentThread() == fxThread || offFx.getAndSet(true)) {
                return;
            }
            javafx.application.Platform.runLater(() -> {
                fx.ade().registry().run(AdeSessions.STOP);
                stopped.countDown();
            });
            long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(20);
            try {
                while (!stopped.await(5, java.util.concurrent.TimeUnit.MILLISECONDS)
                        && fxThread.getState() != Thread.State.BLOCKED
                        && System.nanoTime() < deadline) {
                    // until Stop ran (it did not wait) or waits for this write
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "first #hang"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(() -> stopped.getCount() == 0, "Stop ran while the prompt was on its way");
        assertTrue(offFx.get(), "the prompt went off the FX thread, where the race was");
        TranscriptModel t = FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(() -> onFx(() -> !t.busy()), "the turn the agent would otherwise keep running ends");
        String shown = FxTestSupport.callOnFx(() -> transcriptText(t));
        assertTrue(shown.contains(tr("agent.turnCancelled")), "ended as stopped: " + shown);
    }
    /**
     * A Stop held until the agent is up said nothing more than a Stop that acts at once, and Stop stayed as it was, so
     * it looked ignored. While it waits, the status line says so and Stop reads "Stopping…", disabled; both go when
     * the turn ends. A chat shown again while its Stop waits shows Stop waiting; another chat shows Stop as usual.
     */
    @Test
    void aStopThatWaitsForTheAgentSaysSoAndShowsUntilTheTurnEnds() throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
        AdeSessions sessions = openHeld(project);
        String id = startHeld(sessions, project, "first #echo");
        TranscriptModel t = FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());

        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.STOP);
            assertEquals(tr("ade.session.stoppingOnceStarted"), fx.ade().echoText(), "it says Stop waits");
            Button stop = sessions.composer().actionButton();
            assertEquals(AdeComposer.Action.STOP, sessions.composer().actionState());
            assertTrue(stop.isVisible() && stop.isDisabled(), "Stop shows it is pending");
            assertEquals(tr("ade.composer.stopping"), stop.getText());
            assertEquals(tr("ade.session.stoppingOnceStarted"), stop.getAccessibleText());
        });

        // Another chat, still starting and not stopped, shows Stop as usual; back on the first, Stop waits again.
        String other = startHeld(sessions, project, "other #echo");
        FxTestSupport.runOnFx(() -> {
            Button stop = sessions.composer().actionButton();
            assertFalse(stop.isDisabled(), "the other chat's Stop is not pending");
            assertEquals(tr("ade.composer.stop"), stop.getText());
            assertTrue(sessions.list().select(id));
        });
        Await.until(() -> onFx(() -> id.equals(sessions.shownId())), "the first chat shown again");
        FxTestSupport.runOnFx(() -> {
            Button stop = sessions.composer().actionButton();
            assertTrue(stop.isDisabled(), "its Stop still waits");
            assertEquals(tr("ade.composer.stopping"), stop.getText());
        });

        Files.createFile(project.resolve(FakeAcpAgent.GATE)); // now the sessions come up
        Await.until(() -> onFx(() -> !t.busy()), "the turn ends once the session is up");
        FxTestSupport.runOnFx(() -> {
            assertNotEquals(tr("ade.session.stoppingOnceStarted"), fx.ade().echoText(), "the line went with the turn");
            Button stop = sessions.composer().actionButton();
            assertEquals(AdeComposer.Action.SEND, sessions.composer().actionState(), "no turn, no Stop: Send");
            assertFalse(stop.isDisabled(), "and Send works");
            assertEquals(
                    tr("ade.composer.stop.tooltip"), sessions.composer().stopTip(), "the next turn's Stop as usual");
        });
        Await.until(() -> onFx(() -> !sessions.chat(other).transcript().busy()), "the other chat answered");
    }
}
