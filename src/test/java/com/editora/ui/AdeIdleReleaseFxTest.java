package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Idle release in the ADE (docs/ade-sessions.md, "Idle release"): a chat nobody uses lets go of its agent after the
 * idle delay, never while busy, waiting or shown; over the cap the least recently used idle one goes; and a released
 * chat resumes from the agent's log as it is opened or sent a prompt, which is then sent. The clock is the test's.
 */
@Tag("fx")
class AdeIdleReleaseFxTest {

    private static final long DELAY = 1_000;

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private final AtomicLong now = new AtomicLong(1_000_000);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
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

    /** Opens an ADE window whose idle release runs on the test's clock, with {@code cap} live external agents. */
    private AdeSessions openAde(int cap) throws Exception {
        return openAde(cap, "ok");
    }

    /** As {@link #openAde(int)}, with the fake agent playing {@code scenario}. */
    private AdeSessions openAde(int cap, String scenario) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine(scenario));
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
        FxTestSupport.runOnFx(() -> sessions.idleForTest(now::get, DELAY, cap));
        return sessions;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Starts a chat with {@code prompt}, shown on the focused side; returns its record id. */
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

    private String startDone(AdeSessions sessions, String prompt) throws Exception {
        String id = startChat(sessions, prompt);
        awaitStatus(sessions, id, SessionRecord.Status.DONE);
        return id;
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        return ListedChats.recordOf(sessions, id);
    }

    private static void awaitStatus(AdeSessions sessions, String id, SessionRecord.Status status)
            throws InterruptedException {
        Await.until(
                () -> {
                    // Its add may still be queued on the catalog's write chain: not there yet is not yet.
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    return r != null && r.status() == status && r.acpSessionId() != null;
                },
                "the chat is " + status + " in the catalog");
    }

    private static boolean live(AdeSessions sessions, String id) {
        AdeChat chat = sessions.chat(id);
        return chat != null && chat.session != null && chat.session.hasClient();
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

    private static boolean saysReleased(TranscriptModel transcript) {
        return transcript.entries().stream()
                .anyMatch(e -> e instanceof TranscriptEvent.Line l && l.text().equals(tr("ade.session.released")));
    }

    /** Waits until every catalog change queued so far is written. */
    private static void awaitWrites(AdeSessions sessions) throws Exception {
        java.util.concurrent.CountDownLatch written = new java.util.concurrent.CountDownLatch(1);
        FxTestSupport.runOnFx(() -> sessions.afterWrites(written::countDown));
        assertTrue(written.await(10, java.util.concurrent.TimeUnit.SECONDS));
    }

    @Test
    void aChatNobodyUsesReleasesItsAgentAfterTheDelayAndStaysIdleNotFailed() throws Exception {
        AdeSessions sessions = openAde(6);
        String first = startDone(sessions, "first #echo");
        String second = startDone(sessions, "second #echo"); // shown: the first is not
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(DELAY - 1);
            sessions.releaseIdle();
            assertTrue(live(sessions, first), "not before the delay");
            now.addAndGet(1);
            sessions.releaseIdle();
            assertFalse(live(sessions, first), "the hidden idle chat's agent is released");
            assertTrue(sessions.releasedIdle(first));
            assertTrue(saysReleased(sessions.chat(first).transcript()), "its transcript says so, and stays");
            assertTrue(replies(sessions.chat(first).transcript()).contains("PROMPT[[first #echo]]"));
            assertTrue(live(sessions, second), "the shown chat keeps its agent");
        });
        awaitWrites(sessions);
        assertEquals(SessionRecord.Status.DONE, recordOf(sessions, first).status(), "released is not failed");
        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().rows().stream()
                .anyMatch(row -> row instanceof AdeSessionList.Item item
                        && item.record().id().equals(first)
                        && item.record().status() == SessionRecord.Status.DONE)));
    }

    @Test
    void aBusyWaitingOrShownChatIsNeverReleased() throws Exception {
        AdeSessions sessions = openAde(6);
        String hang = startChat(sessions, "#hang");
        Await.until(() -> onFx(() -> replies(sessions.chat(hang).transcript()).contains("working")), "a turn runs");
        String asks = startChat(sessions, "#planask");
        Await.until(() -> onFx(() -> sessions.chat(asks).transcript().pendingPermissions() == 1), "a permission waits");
        String shown = startDone(sessions, "shown #echo");
        FxTestSupport.runOnFx(() -> {
            assertEquals(shown, sessions.shownId());
            now.addAndGet(DELAY * 100);
            sessions.releaseIdle();
            assertTrue(live(sessions, hang), "a busy chat keeps its agent");
            assertTrue(live(sessions, asks), "so does one waiting on its permission card");
            assertTrue(live(sessions, shown), "and the one on screen");

            // With the split open, the chat on the other side is shown too.
            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            now.addAndGet(DELAY * 100);
            sessions.releaseIdle();
            assertTrue(live(sessions, shown), "shown on the other side");
            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            sessions.chat(hang).session.cancel();
        });
    }

    /**
     * A chat whose turn ended with a background subagent still at work keeps its agent: released, the subagent would
     * die with it (docs/ade-side-sessions.md, A1).
     */
    @Test
    void aChatWhoseSubagentStillRunsKeepsItsAgent() throws Exception {
        AdeSessions sessions = openAde(6);
        String bg = startDone(sessions, "Scan it #bgsubagent");
        Await.until(() -> onFx(() -> sessions.chat(bg).transcript().activeRuns() == 1), "its subagent still runs");
        String other = startDone(sessions, "other #echo");
        FxTestSupport.runOnFx(() -> {
            assertEquals(other, sessions.shownId());
            now.addAndGet(DELAY * 100);
            sessions.releaseIdle();
            assertTrue(live(sessions, bg), "a chat with a subagent at work keeps its agent");
        });
    }

    /**
     * A chat whose turn ended with a background command still running (the Claude Code CLI's {@code Bash} run in the
     * background) showed Done, and the idle release let its agent go, and the command with it (OpenCode 2.6.0's
     * "sessions with running background scripts shown as active, not idle"). It shows Working and keeps its agent.
     * Once the command ends, the turn the agent runs itself shows as a turn running; its end says Done, unread on a
     * chat not shown, and the agent may then go.
     */
    @Test
    void aChatWhoseBackgroundCommandRunsShowsWorkingAndKeepsItsAgent() throws Exception {
        AdeSessions sessions = openAde(6);
        String bg = startChat(sessions, "Serve it #bgshell");
        Await.until(
                () -> onFx(() -> replies(sessions.chat(bg).transcript()).contains("Started in the background.")
                        && !sessions.chat(bg).transcript().busy()),
                "its turn ended");
        awaitWrites(sessions);
        assertEquals(SessionRecord.Status.WORKING, recordOf(sessions, bg).status(), "its command still runs");
        String other = startDone(sessions, "other #echo");
        FxTestSupport.runOnFx(() -> {
            assertEquals(other, sessions.shownId());
            now.addAndGet(DELAY * 100);
            sessions.releaseIdle();
            assertTrue(live(sessions, bg), "a chat with a command at work keeps its agent");
        });

        Files.createFile(project.resolve(FakeAcpAgent.GATE)); // the command ends: the agent runs a turn of its own
        Await.until(
                () -> onFx(() -> replies(sessions.chat(bg).transcript()).contains("The command ended.")
                        && sessions.chat(bg).transcript().busy()),
                "the agent's own turn shows as a turn running");
        Files.createFile(project.resolve(FakeAcpAgent.OWN_TURN_END));
        Await.until(() -> onFx(() -> !sessions.chat(bg).transcript().busy()), "the agent's own turn ended");
        awaitStatus(sessions, bg, SessionRecord.Status.DONE);
        assertTrue(recordOf(sessions, bg).unread(), "not shown: its reply is unread");
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(DELAY * 100);
            sessions.releaseIdle();
            assertFalse(live(sessions, bg), "nothing runs any more: its agent goes");
        });
    }

    /** Review of #2288: a subagent whose agent exits ends with it, or its chat would be kept from release for good. */
    @Test
    void aSubagentEndsWhenItsAgentExits() throws Exception {
        AdeSessions sessions = openAde(6);
        String bg = startDone(sessions, "Scan it #bgsubagent");
        Await.until(() -> onFx(() -> sessions.chat(bg).transcript().activeRuns() == 1), "its subagent still runs");
        FxTestSupport.runOnFx(() -> sessions.send("go away #die"));
        Await.until(() -> onFx(() -> !sessions.chat(bg).session.isLive()), "the agent exited");
        Await.until(() -> onFx(() -> sessions.chat(bg).transcript().activeRuns() == 0), "its subagent ended with it");
        FxTestSupport.runOnFx(() -> {
            var run = sessions.chat(bg).transcript().runs().get(0);
            assertEquals("cancelled", run.stopReason());
        });
    }

    /**
     * ADE full review 2026-12-10, L3: a chat whose turn ended in plan mode, its plan waiting, kept its agent no more
     * than an idle one: hidden, it was released, and Implement then had no agent to switch the mode of. A plan that
     * waits keeps the agent, and the chat shown again still offers Implement, which works.
     */
    @Test
    void aChatWhosePlanWaitsKeepsItsAgentAndItsPlanButtons() throws Exception {
        AdeSessions sessions = openAde(6, "plan");
        String plan = startChat(sessions, "Plan a fix #plan");
        Await.until(
                () -> onFx(() -> sessions.chat(plan).transcript().planWaits()
                        && !sessions.chat(plan).transcript().entries().isEmpty()),
                "the plan waits");
        String other = startDone(sessions, "other #echo");
        FxTestSupport.runOnFx(() -> {
            assertEquals(other, sessions.shownId());
            now.addAndGet(DELAY * 100);
            sessions.releaseIdle();
            assertTrue(live(sessions, plan), "a plan that waits keeps its agent");
            assertTrue(sessions.list().select(plan));
        });
        Await.until(
                () -> onFx(() -> sessions.view() != null
                        && sessions.view().turnCards().waiting() instanceof AdePlanApproval.InPlanMode),
                "shown again, the plan still waits");
        FxTestSupport.runOnFx(() -> {
            AdeTranscript view = sessions.view();
            view.setPermissionClock(() -> System.nanoTime() + 2 * AgentCoordinator.PERMISSION_GRACE_NANOS);
            assertFalse(view.turnCards().implementButton().isDisabled());
            view.turnCards().implementButton().fire();
        });
        String implement = "MODE[code] PROMPT[[" + tr("ade.plan.implementPrompt") + "]]";
        Await.until(
                () -> onFx(() -> replies(sessions.chat(plan).transcript()).contains(implement)),
                "Implement switched the mode and sent the prompt");
        FxTestSupport.runOnFx(() -> assertFalse(sessions.chat(plan).transcript().planWaits()));
    }

    @Test
    void overTheCapTheLeastRecentlyUsedIdleChatIsReleasedAsAnotherStarts() throws Exception {
        AdeSessions sessions = openAde(2);
        String oldest = startDone(sessions, "oldest #echo");
        FxTestSupport.runOnFx(() -> now.addAndGet(10));
        String middle = startDone(sessions, "middle #echo");
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(10);
            assertTrue(live(sessions, oldest) && live(sessions, middle), "two live, at the cap");
        });
        String newest = startDone(sessions, "newest #echo");
        Await.until(() -> onFx(() -> !live(sessions, oldest)), "the third start released the oldest idle chat");
        FxTestSupport.runOnFx(() -> {
            assertTrue(live(sessions, middle), "the next one stays: two live, at the cap again");
            assertTrue(live(sessions, newest));
            assertTrue(sessions.releasedIdle(oldest));
        });
        assertEquals(SessionRecord.Status.DONE, recordOf(sessions, oldest).status());
    }

    /**
     * Merge rehearsal 2026-12-09, clash 14: a resume that failed gave the prompt that waited back to the focused
     * side's composer only, so it was lost when its chat sat on the split view's other side by then.
     */
    @Test
    void aPromptAFailedResumeGivesBackGoesToItsOwnSidesComposer() throws Exception {
        AdeSessions sessions = openAde(6);
        String first = startDone(sessions, "first #echo");
        startDone(sessions, "second #echo");
        AdeComposer[] firstSide = new AdeComposer[1];
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertFalse(live(sessions, first));
            assertTrue(sessions.list().select(first));
            fx.shared.getSettings().setAgentCommand(FakeAcpAgent.commandLine("resumefail"));
            sessions.send("again #echo");
            firstSide[0] = sessions.composer();
            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT); // the focus moves to a new side
            assertEquals(first, sessions.otherShownId());
        });
        Await.until(
                () -> onFx(() -> "again #echo".equals(firstSide[0].text())),
                "the prompt came back to the composer of the side that shows its chat");
        FxTestSupport.runOnFx(() -> {
            assertEquals("", sessions.composer().text(), "not the focused side's");
            assertTrue(sessions.releasedIdle(first), "still released, to be resumed again");
        });
    }

    @Test
    void aReleasedChatResumesFromTheLogAndSendsThePromptThatWaited() throws Exception {
        AdeSessions sessions = openAde(6);
        String first = startDone(sessions, "first #echo");
        String acp = recordOf(sessions, first).acpSessionId();
        String second = startDone(sessions, "second #echo");
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertFalse(live(sessions, first));

            assertTrue(sessions.list().select(first));
            assertFalse(live(sessions, first), "showing it starts no agent");
            sessions.send("again #echo");
            assertEquals(
                    tr("ade.session.resumingSend", "first #echo"),
                    fx.ade().echoText(),
                    "the status bar says it is resuming");
            assertTrue(
                    sessions.composer()
                            .agentText()
                            .contains(tr("ade.session.resumingAgent", "").strip()),
                    "so does the chat: " + sessions.composer().agentText());
        });
        Await.until(
                () -> onFx(() -> replies(sessions.chat(first).transcript()).contains("PROMPT[[again #echo]]")),
                "the prompt that waited is sent once the agent is back");
        FxTestSupport.runOnFx(() -> {
            TranscriptModel t = sessions.chat(first).transcript();
            assertTrue(replies(t).contains("PROMPT[[first #echo]]"), "what it showed stays");
            assertEquals(acp, sessions.chat(first).session.sessionId(), "the same agent session, resumed");
            assertFalse(sessions.releasedIdle(first));
            assertEquals(
                    AcpAgentRegistry.AgentDef.CLAUDE.displayName(),
                    sessions.composer().agentText());
            assertNotEquals(
                    tr("ade.session.resumingSend", "first #echo"),
                    fx.ade().echoText(),
                    "the status bar no longer says it is resuming (M6 S16)");
        });
        awaitStatus(sessions, first, SessionRecord.Status.DONE);

        // Released again, Open resumes it as well.
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(second));
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertFalse(live(sessions, first));
            sessions.open(recordOf(sessions, first));
            assertEquals(tr("ade.session.resuming", "first #echo"), fx.ade().echoText());
        });
        Await.until(() -> onFx(() -> sessions.chat(first).session.isLive()), "Open resumed it");
        Await.until(
                () -> onFx(() ->
                        tr("ade.session.resumed", "first #echo").equals(fx.ade().echoText())),
                "the status bar says it is back (M6 S16)");
        FxTestSupport.runOnFx(() -> assertTrue(
                replies(sessions.chat(first).transcript()).contains("PROMPT[[again #echo]]"), "still all there"));
        awaitWrites(sessions);
        assertEquals(SessionRecord.Status.DONE, recordOf(sessions, first).status(), "a resume is no turn");
    }

    @Test
    void stopWhileAReleasedChatResumesKeepsThePromptThatWaitedBack() throws Exception {
        AdeSessions sessions = openAde(6, "slowresume");
        String first = startDone(sessions, "first #echo");
        startDone(sessions, "second #echo");
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertFalse(live(sessions, first));
            assertTrue(sessions.list().select(first));
            sessions.send("again #echo"); // the agent resumes first, held until the gate opens
        });
        Await.until(() -> onFx(() -> sessions.chat(first).transcript().busy()), "the resume shows as working");
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.STOP);
            // Held until the agent is back: it says so, and Stop shows it waits (not as if ignored).
            assertEquals(tr("ade.session.stoppingOnceStarted"), fx.ade().echoText(), "Stop says it waits");
            assertTrue(sessions.composer().actionButton().isDisabled(), "Stop shows it is pending");
            assertEquals(
                    tr("ade.composer.stopping"),
                    sessions.composer().actionButton().getText());
        });
        Files.createFile(project.resolve(FakeAcpAgent.GATE)); // the resume goes on
        Await.until(() -> onFx(() -> sessions.chat(first).session.isLive()), "the agent is back");
        Await.until(() -> onFx(() -> !sessions.chat(first).transcript().busy()), "and idle");
        FxTestSupport.runOnFx(() -> {
            assertNotEquals(tr("ade.session.stoppingOnceStarted"), fx.ade().echoText(), "the line went with the turn");
            assertFalse(sessions.composer().actionButton().isDisabled(), "Stop is itself again");
            assertEquals(AdeComposer.Action.SEND, sessions.composer().actionState(), "the turn ended: Send");
            assertFalse(
                    replies(sessions.chat(first).transcript()).contains("PROMPT[[again #echo]]"),
                    "the prompt that waited did not go after Stop");
            assertEquals("again #echo", sessions.composer().text(), "it is back in the composer");
        });
    }

    @Test
    void anAgentThatReplaysTheChatReplacesWhatWasKeptOnce() throws Exception {
        AdeSessions sessions = openAde(6, "load");
        String first = startDone(sessions, "first #echo");
        String acp = recordOf(sessions, first).acpSessionId();
        startDone(sessions, "second #echo");
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertTrue(sessions.releasedIdle(first));
            sessions.open(recordOf(sessions, first));
        });
        Await.until(() -> onFx(() -> sessions.chat(first).session.isLive()), "Open resumed it");
        Await.until(
                () -> onFx(() ->
                        tr("ade.session.resumed", "first #echo").equals(fx.ade().echoText())),
                "the status bar says it is back (M6 S16)");
        Await.until(() -> onFx(() -> !sessions.chat(first).transcript().busy()), "the replay applied");
        FxTestSupport.runOnFx(() -> {
            TranscriptModel t = sessions.chat(first).transcript();
            String replies = replies(t);
            assertEquals("REPLAYED[[" + acp + "]]", replies, "the replay is the chat, shown once: " + replies);
            assertFalse(saysReleased(t), "what was kept went with the replay");
            assertEquals("first #echo", t.title());
        });
    }

    /**
     * Merge rehearsal 2026-12-09 (#2205 × #2207): the replay after an idle release cleared the transcript but kept
     * counting turns, so the chat's one prompt came back as turn 2 and Rewind to here found no record of it. The
     * replayed prompts keep the numbers the session's rewind book has.
     */
    @Test
    void aReplayedChatKeepsItsPromptsTurnNumbersForRewind() throws Exception {
        AdeSessions sessions = openAde(6, "load");
        String first = startDone(sessions, "first #echo");
        startDone(sessions, "second #echo");
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, sessions.chat(first).transcript().turn());
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertTrue(sessions.releasedIdle(first));
            sessions.open(recordOf(sessions, first));
        });
        Await.until(() -> onFx(() -> sessions.chat(first).session.isLive()), "Open resumed it");
        Await.until(() -> onFx(() -> !sessions.chat(first).transcript().busy()), "the replay applied");
        FxTestSupport.runOnFx(() -> {
            TranscriptModel t = sessions.chat(first).transcript();
            List<Integer> turns = t.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                    .map(e -> ((TranscriptEvent.UserPrompt) e).turn())
                    .toList();
            assertEquals(List.of(1), turns, "the replayed prompt is turn 1 again");
            assertEquals(1, t.turn());
        });
    }
    /**
     * ADE review 2026-12-10, L2: the Claude Code CLI wrapper replays a resumed chat without offering
     * {@code session/load}, so the kept transcript stayed and the replay was shown below it: the chat twice, and its
     * replayed prompt numbered as a new turn. An agent that replays a resume replaces what was kept, as a load does.
     */
    @Test
    void anAgentThatReplaysAResumeUnannouncedReplacesWhatWasKept() throws Exception {
        AdeSessions sessions = openAde(6, "resumereplay");
        String first = startDone(sessions, "first #echo");
        String acp = recordOf(sessions, first).acpSessionId();
        startDone(sessions, "second #echo");
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertTrue(sessions.releasedIdle(first));
            sessions.open(recordOf(sessions, first));
        });
        Await.until(() -> onFx(() -> sessions.chat(first).session.isLive()), "Open resumed it");
        Await.until(() -> onFx(() -> !sessions.chat(first).transcript().busy()), "the replay applied");
        FxTestSupport.runOnFx(() -> {
            TranscriptModel t = sessions.chat(first).transcript();
            String replies = replies(t);
            assertEquals("REPLAYED[[" + acp + "]]", replies, "the replay is the chat, shown once: " + replies);
            assertEquals("first #echo", t.title());
            List<Integer> turns = t.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                    .map(e -> ((TranscriptEvent.UserPrompt) e).turn())
                    .toList();
            assertEquals(List.of(1), turns, "the replayed prompt is turn 1 again, for Rewind");
        });
    }
}
