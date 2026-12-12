package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AgentGuards;
import com.editora.agent.FakeAcpAgent;
import com.editora.github.Forge;
import com.editora.github.PrWatchAnswer;
import com.editora.session.AutofixRecord;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Auto-fix waking real chats in an ADE window (docs/ade-autofix.md, AF3 "Done when"): a fake agent
 * ({@link FakeAcpAgent}) and a fake forge ({@link FakePrHost}), never GitHub. A failed check wakes an idle chat once;
 * a busy chat is woken after its turn and after the prompt the user queued; a released chat is resumed and woken; a
 * dirty worktree holds until Fix anyway; a fourth event in an hour pauses; the same check failing on three pushed
 * heads stops; a non-fast-forward push stops and tells the user. The failing check's name holds {@code #echo}, so the
 * fake agent's reply shows the prompt it got.
 */
@Tag("fx")
class AdeAutofixScenarioFxTest {

    private static final String CHECK = "build #echo";

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private final FakePrHost host = new FakePrHost();
    private com.editora.config.SharedConfig shared;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        AdeSessions.prHostForTest = null;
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
        project = Files.createDirectories(dir.resolve("project")).toRealPath();
        fx = FxWindowFixture.create(dir.resolve("config"), config -> {
            shared = config;
            var s = config.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            config.getTrustStore().trust(project);
        });
        AdeSessions.prHostForTest = w -> host;
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> sessions.prWatch.delayForTest = 60_000); // the shown chat's own watch is quiet
        return sessions;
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

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        return ListedChats.recordOf(sessions, id);
    }

    private static void awaitIdle(AdeSessions sessions, String id) throws Exception {
        Await.until(
                () -> onFx(() -> sessions.chat(id) != null
                        && !sessions.chat(id).transcript().busy()
                        && recordOf(sessions, id).status() != SessionRecord.Status.WORKING),
                id + " is idle");
    }

    /** Turns the switch on for chat {@code id}'s pull request #12, once the catalog knows it. */
    private void autofixOn(AdeSessions sessions, String id) throws Exception {
        FxTestSupport.runOnFx(() -> sessions.update(id, r -> r.withPullRequest(12, "github")));
        Await.until(() -> recordOf(sessions, id).prNumber() == 12, "the record names the pull request");
        FxTestSupport.runOnFx(() -> {
            SessionRecord r = recordOf(sessions, id);
            sessions.autofix().turnOn(r, project, Forge.GITHUB, "https://github.com/o/r/pull/12", 12);
        });
        Await.until(() -> recordOf(sessions, id).autofixOn(), "the switch is kept in the record");
    }

    /** Whether the fake forge was asked for the pull request after the last failing log it gave. */
    static boolean readAfterTheLog(List<String> calls) {
        List<String> seen = List.copyOf(calls);
        int log = -1;
        for (int i = 0; i < seen.size(); i++) {
            if (seen.get(i).startsWith("log ")) {
                log = i;
            }
        }
        for (int i = log + 1; log >= 0 && i < seen.size(); i++) {
            if (seen.get(i).startsWith("watch ")) {
                return true;
            }
        }
        return false;
    }

    @Test
    void aReadAfterTheLogIsWhatAReadAfterTheTurnIs() {
        assertFalse(readAfterTheLog(List.of("watch 12", "watch 12")), "no log: no turn yet");
        assertFalse(readAfterTheLog(List.of("watch 12", "log 1")), "the turn's own reads end with its log");
        assertTrue(readAfterTheLog(List.of("watch 12", "log 1", "worktree", "watch 12")));
        assertFalse(readAfterTheLog(List.of("watch 12", "log 1", "watch 12", "log 1")), "the last log counts");
    }

    private static long woke(AdeSessions sessions, String id) {
        try {
            return FxTestSupport.callOnFx(() -> {
                AdeChat chat = sessions.chat(id);
                return chat == null
                        ? 0L
                        : chat.transcript().entries().stream()
                                .filter(e -> e instanceof TranscriptEvent.Line l
                                        && l.text().equals(tr("ade.autofix.woke")))
                                .count();
            });
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static String replies(AdeSessions sessions, String id) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            StringBuilder out = new StringBuilder();
            for (TranscriptEvent e : sessions.chat(id).transcript().entries()) {
                if (e instanceof TranscriptEvent.AgentText t) {
                    out.append(t.text());
                }
            }
            return out.toString();
        });
    }

    private static PrWatchAnswer.Pr pr(String head, PrWatchAnswer.CheckState state) {
        return new PrWatchAnswer.Pr(
                Forge.GITHUB,
                12,
                "https://github.com/o/r/pull/12",
                "Fix the parser",
                "me",
                3,
                1,
                PrWatchAnswer.State.OPEN,
                false,
                "agent/fix",
                "main",
                head,
                "base1",
                false,
                PrWatchAnswer.Mergeable.MERGEABLE,
                false,
                List.of(new PrWatchAnswer.Check(CHECK, "CI", state, "https://github.com/o/r/actions/runs/1/job/2")),
                List.of(),
                "me",
                "2026-12-11T10:00:00Z");
    }

    private static PrWatchAnswer failing(String head) {
        return PrWatchAnswer.ok(pr(head, PrWatchAnswer.CheckState.FAIL));
    }

    private static PrWatchAnswer passing(String head) {
        return PrWatchAnswer.ok(pr(head, PrWatchAnswer.CheckState.PASS));
    }

    private static AdeAutofix engine(AdeSessions sessions) throws Exception {
        AdeAutofix e = FxTestSupport.callOnFx(() -> sessions.autofix().engine());
        assertNotNull(e);
        return e;
    }

    private static int fires(AdeSessions sessions) {
        try {
            return FxTestSupport.callOnFx(() -> engine(sessions).fires());
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void aFailedCheckWakesAnIdleChatOnce() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "fix the parser");
        awaitIdle(sessions, id);
        host.watchAnswer = failing("h1");
        host.log = "[ERROR] FooTest.parses expected <1> but was <2>";
        autofixOn(sessions, id);
        assertTrue(AgentGuards.guarded(recordOf(sessions, id).acpSessionId()), "the agent is guarded (D5)");
        Await.until(() -> woke(sessions, id) == 1, "the failed check started a turn");
        awaitIdle(sessions, id);
        String reply = replies(sessions, id);
        assertTrue(reply.contains("[Editora Auto-fix] Pull request #12"), reply);
        assertTrue(reply.contains("FooTest.parses"), "the log went in: " + reply);
        // The turn's failing log is read just before it fires; the check after the turn is a watch read after that.
        // Counting reads from here raced: the turn's end reads the pull request as it ends, often before the chat is
        // seen idle, and then no later read comes for minutes.
        Await.until(() -> readAfterTheLog(host.calls), "the pull request was read after the turn");
        FxTestSupport.runOnFx(() -> {}); // that answer's work has run
        assertEquals(1, woke(sessions, id), "once: the same head's failure is handled");
        assertEquals(1, fires(sessions));
        assertEquals("h1", recordOf(sessions, id).autofix().checksHead());
        FxTestSupport.runOnFx(() -> sessions.autofix().turnOffAll());
        assertFalse(AgentGuards.guarded(recordOf(sessions, id).acpSessionId()), "off: the guard goes");
    }

    @Test
    void aBusyChatIsWokenAfterItsTurnAndAfterTheQueuedPrompt() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "first");
        awaitIdle(sessions, id);
        FxTestSupport.runOnFx(() -> sessions.send("#hang")); // the user's turn runs on
        Await.until(() -> onFx(() -> sessions.chat(id).transcript().busy()), "the user's turn runs");
        host.watchAnswer = failing("h1");
        autofixOn(sessions, id);
        Await.until(
                () -> recordOf(sessions, id).autofix() != null
                        && recordOf(sessions, id).autofix().state() == AutofixRecord.State.WAITING,
                "Auto-fix waits for the turn");
        assertEquals(0, woke(sessions, id));
        FxTestSupport.runOnFx(() -> sessions.queueForTest(id, "the user's next prompt"));
        FxTestSupport.runOnFx(sessions::stop);
        // Stop pauses the queue (#2347): its prompt waits for the user, and so does Auto-fix, which never goes first.
        Await.until(() -> !onFx(() -> sessions.chat(id).transcript().busy()), "the stopped turn ends");
        assertTrue(onFx(() -> sessions.queuePausedForTest(id)), "Stop paused the queue");
        AdeAutofix engine = engine(sessions);
        FxTestSupport.runOnFx(() -> engine.pollNow(id)); // a read after the turn: still nothing fires
        Await.until(() -> recordOf(sessions, id).autofix().state() == AutofixRecord.State.WAITING, "still waiting");
        assertEquals(0, woke(sessions, id), "a paused queue holds Auto-fix too");
        FxTestSupport.runOnFx(() -> sessions.sendQueuedForTest(id));
        Await.until(() -> woke(sessions, id) == 1, "woken once the queued prompt's turn ended");
        awaitIdle(sessions, id);
        List<TranscriptEvent> entries = FxTestSupport.callOnFx(
                () -> List.copyOf(sessions.chat(id).transcript().entries()));
        int queued = -1;
        int wake = -1;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i) instanceof TranscriptEvent.UserPrompt p
                    && p.text().equals("the user's next prompt")) {
                queued = i;
            } else if (entries.get(i) instanceof TranscriptEvent.Line l
                    && l.text().equals(tr("ade.autofix.woke"))) {
                wake = i;
            }
        }
        assertTrue(queued >= 0 && wake > queued, "the user's prompt went first: " + queued + " < " + wake);
    }

    @Test
    void aReleasedChatIsResumedAndWoken() throws Exception {
        AdeSessions sessions = openAde();
        String first = startChat(sessions, "first");
        awaitIdle(sessions, first);
        String second = startChat(sessions, "second"); // the first is no longer shown
        awaitIdle(sessions, second);
        FxTestSupport.runOnFx(() -> {
            sessions.idleForTest(() -> Long.MAX_VALUE / 2, 0, 6);
            sessions.releaseIdle();
        });
        assertTrue(FxTestSupport.callOnFx(() -> sessions.releasedIdle(first)), "released while idle");
        host.watchAnswer = failing("h1");
        autofixOn(sessions, first);
        Await.until(() -> woke(sessions, first) == 1, "resumed and woken");
        awaitIdle(sessions, first);
        assertTrue(replies(sessions, first).contains("[Editora Auto-fix]"), "its agent ran the turn");
    }

    @Test
    void aResumeThatFailsDropsThePromptAndCountsAsAFailedTurn() throws Exception {
        AdeSessions sessions = openAde();
        String first = startChat(sessions, "first");
        awaitIdle(sessions, first);
        String second = startChat(sessions, "second");
        awaitIdle(sessions, second);
        FxTestSupport.runOnFx(() -> {
            sessions.idleForTest(() -> Long.MAX_VALUE / 2, 0, 6);
            sessions.releaseIdle();
            shared.getSettings().setAgentCommand(FakeAcpAgent.commandLine("resumefail")); // the next start fails
        });
        host.watchAnswer = failing("h1");
        long polls = host.watchCalls();
        autofixOn(sessions, first);
        Await.until(() -> fires(sessions) == 1, "Auto-fix tried");
        Await.until(() -> recordOf(sessions, first).status() == SessionRecord.Status.FAILED, "the resume failed");
        Await.until(() -> host.watchCalls() >= polls + 2, "read again after the failed try");
        FxTestSupport.runOnFx(() -> {
            assertEquals(null, sessions.chat(first).autofix, "nothing waits: the next event may try again");
            AdeComposer composer = sessions.composer();
            assertFalse(composer.text().contains("[Editora Auto-fix]"), "never given to a composer");
        });
        assertEquals(0, woke(sessions, first));
    }

    @Test
    void aDirtyWorktreeHoldsUntilFixAnyway() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "first");
        awaitIdle(sessions, id);
        host.worktree = new AdePrHost.Worktree("agent/fix", List.of("src/Draft.java"), "");
        host.watchAnswer = failing("h1");
        autofixOn(sessions, id);
        Await.until(
                () -> recordOf(sessions, id).autofix() != null
                        && recordOf(sessions, id).autofix().state() == AutofixRecord.State.HELD,
                "held for the uncommitted changes");
        assertEquals(0, woke(sessions, id));
        FxTestSupport.runOnFx(() -> sessions.autofix().fixAnyway(id));
        Await.until(() -> woke(sessions, id) == 1, "Fix anyway fired");
        awaitIdle(sessions, id);
        assertTrue(replies(sessions, id).contains("src/Draft.java"), "the agent was told which files");
    }

    @Test
    void aFourthEventInAnHourPausesAndTheSameCheckOnThreePushedHeadsStops() throws Exception {
        AdeSessions sessions = openAde();
        String paused = startChat(sessions, "paused");
        awaitIdle(sessions, paused);
        String stopped = startChat(sessions, "stopped");
        awaitIdle(sessions, stopped);
        host.watchAnswer = PrWatchAnswer.ok(pr("h0", PrWatchAnswer.CheckState.PENDING)); // nothing to do yet
        autofixOn(sessions, paused);
        autofixOn(sessions, stopped);
        long t = System.currentTimeMillis();
        FxTestSupport.runOnFx(() -> {
            sessions.update(
                    paused,
                    r -> r.withAutofix(
                            r.autofix().withTurns(List.of(t - 30 * 60_000L, t - 20 * 60_000L, t - 60_000L), "", 0)));
            sessions.update(stopped, r -> r.withAutofix(r.autofix().withTurns(List.of(), CHECK, 3)));
        });
        Await.until(
                () -> recordOf(sessions, paused).autofix().turns().size() == 3
                        && recordOf(sessions, stopped).autofix().sameFailureCount() == 3,
                "the history is kept");
        host.watchAnswer = failing("h4");
        FxTestSupport.runOnFx(() -> {
            sessions.autofix().turnEnded(paused);
            sessions.autofix().turnEnded(stopped);
        });
        Await.until(
                () -> recordOf(sessions, paused).autofix().state() == AutofixRecord.State.PAUSED,
                "the fourth event pauses");
        assertEquals(
                "ade.autofix.paused.perHour",
                recordOf(sessions, paused).autofix().reason());
        assertTrue(recordOf(sessions, paused).autofixOn(), "a pause keeps the switch on");
        Await.until(() -> !recordOf(sessions, stopped).autofixOn(), "the same check again stops");
        assertEquals(
                "ade.autofix.stopped.sameFailure",
                recordOf(sessions, stopped).autofix().reason());
        assertEquals(0, woke(sessions, paused) + woke(sessions, stopped));
    }

    @Test
    void aNonFastForwardPushStopsAndTellsTheUser() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "first");
        awaitIdle(sessions, id);
        host.watchAnswers.add(failing("h1")); // the first read: the turn starts
        host.watchAnswer = passing("h9"); // after it: a head that does not descend from h1
        host.ancestor = false;
        autofixOn(sessions, id);
        Await.until(() -> !recordOf(sessions, id).autofixOn(), "the check after the turn stopped it");
        assertEquals(1, woke(sessions, id));
        assertEquals(
                "ade.autofix.stopped.forcePush",
                recordOf(sessions, id).autofix().reason());
        assertTrue(host.calls.contains("ancestor h1 h9"), host.calls.toString());
        String told = tr(
                "ade.autofix.notify.stopped",
                AdeSessionList.titleOf(recordOf(sessions, id)),
                tr("ade.autofix.stopped.forcePush"));
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().entries().stream()
                        .anyMatch(e ->
                                e instanceof TranscriptEvent.Line l && l.text().equals(told))),
                "the chat says why");
        TranscriptModel t = FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        assertNotNull(t);
    }
}
