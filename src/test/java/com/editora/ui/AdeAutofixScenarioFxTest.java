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
    /** Settings a test changes before the window opens. */
    private java.util.function.Consumer<com.editora.config.Settings> settings = s -> {};
    /** Desktop notifications posted, as "title | body", once a test swaps the poster. */
    private final List<String> posted = new java.util.concurrent.CopyOnWriteArrayList<>();

    private AdeAttention.@org.jspecify.annotations.Nullable Poster realPoster;
    /** What a click on each posted notification runs. */
    private final List<Runnable> clicks = new java.util.concurrent.CopyOnWriteArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        AdeSessions.prHostForTest = null;
        if (realPoster != null) {
            AdeAttention.poster = realPoster;
        }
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
            settings.accept(s);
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

    /** Waits until chat {@code id}'s watch applied its first answer (and wrote the state that answer gives). */
    private static void awaitFirstRead(AdeSessions sessions, String id) throws Exception {
        Await.until(() -> onFx(() -> engine(sessions).last(id) != null), "the switch's first poll is in");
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
                                .filter(e -> e instanceof TranscriptEvent.UserPrompt p && p.fromAutofix())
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
        // That read then adds the result line (AF4): wait for the line too.
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().entries().stream()
                        .anyMatch(e -> e instanceof TranscriptEvent.AutofixResult)),
                "the Auto-fix result line after the turn");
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
            } else if (entries.get(i) instanceof TranscriptEvent.UserPrompt p && p.fromAutofix()) {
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
        String told = tr("ade.autofix.status.stopped", tr("ade.autofix.stopped.forcePush"));
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().entries().stream()
                        .anyMatch(e -> e instanceof TranscriptEvent.AutofixResult r
                                && r.stopped()
                                && r.text().equals(told))),
                "the chat says why, as the turn's result (AF4)");
        TranscriptModel t = FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        assertNotNull(t);
    }

    /**
     * AF4, "Notifications": an Auto-fix turn posts that it started and what it came to, never the "done" of an
     * ordinary turn, so the same turn is not told twice. A pause or a stop is posted and marks a chat not looked at
     * unread.
     */
    @Test
    void anAutofixTurnPostsItsStartAndResultNotDoneAndAPauseOrStopIsPosted() throws Exception {
        settings = s -> {
            s.setAdeNotifyDone(com.editora.config.Settings.ADE_NOTIFY_ALWAYS);
            s.setAdeNotifyAutofix(com.editora.config.Settings.ADE_NOTIFY_ALWAYS);
            s.setAdeNotifyAutofixStarted(com.editora.config.Settings.ADE_NOTIFY_ALWAYS);
        };
        realPoster = AdeAttention.poster;
        AdeAttention.poster = (title, body, action, clicked) -> {
            posted.add(title + " | " + body);
            clicks.add(clicked);
        };
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "fix the parser");
        awaitIdle(sessions, id);
        Await.until(() -> posted.size() == 1, "the user's own turn posted its end");
        assertTrue(posted.getFirst().endsWith(tr("agent.notify.done")), posted.toString());
        posted.clear();
        clicks.clear();

        host.watchAnswer = failing("h1");
        autofixOn(sessions, id);
        Await.until(() -> woke(sessions, id) == 1, "the failed check started a turn");
        awaitIdle(sessions, id);
        String noPush = tr("ade.autofix.result", tr("ade.autofix.result.noPush"), tr("ade.autofix.result.hour", 1, 3));
        Await.until(() -> posted.size() == 2, "its start and its result posted");
        assertTrue(posted.get(0).contains(tr("ade.autofix.event.checks", CHECK)), "what woke it: " + posted);
        assertTrue(posted.get(0).contains("#12"), "what it fixes: " + posted);
        assertTrue(posted.get(1).endsWith(noPush), posted.toString());
        FxTestSupport.drainFx();
        assertTrue(posted.stream().noneMatch(p -> p.endsWith(tr("agent.notify.done"))), "not told twice: " + posted);
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().entries().stream()
                        .anyMatch(e -> e instanceof TranscriptEvent.AutofixResult r
                                && !r.stopped()
                                && r.text().equals(noPush))),
                "the result line follows the card");

        posted.clear();
        clicks.clear();
        FxTestSupport.runOnFx(() -> {
            sessions.attention.windowFocused = () -> false; // you look elsewhere
            sessions.autofixNotice(id, AdeAutofix.Notice.PAUSED, "paused for an hour");
            sessions.autofixNotice(id, AdeAutofix.Notice.STOPPED, "the same check failed");
        });
        assertEquals(2, posted.size(), posted.toString());
        assertTrue(posted.get(0).endsWith("paused for an hour"));
        assertEquals(2, clicks.size(), "each Auto-fix notice can be clicked through to its chat");
        assertTrue(
                posted.get(1).endsWith(tr("ade.autofix.status.stopped", "the same check failed")), posted.toString());
        Await.until(() -> recordOf(sessions, id).unread(), "a stop you did not see waits for you");
        FxTestSupport.runOnFx(
                () -> fx.shared.getSettings().setAdeNotifyAutofix(com.editora.config.Settings.ADE_NOTIFY_OFF));
        FxTestSupport.runOnFx(() -> sessions.autofixNotice(id, AdeAutofix.Notice.PUSHED, "pushed h2"));
        assertEquals(2, posted.size(), "off: nothing posted");
    }

    /**
     * AF4, Settings' "Turn Auto-fix on for new pull requests" (D11): a pull request the ADE adopts for a chat starts
     * with Auto-fix on; with the setting off (the default) it does not.
     */
    @Test
    void withNewPrsOnAnAdoptedPullRequestStartsWithAutofixOn() throws Exception {
        settings = s -> s.setAdeAutofixNewPrs(true);
        host.status = FakePrHost.open(12, FakePrHost.check("build", "pass"));
        host.watchAnswer = passing("h1");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "fix the parser");
        onBranch(sessions, id);
        Await.until(() -> recordOf(sessions, id).prNumber() == 12, "the branch's pull request adopted");
        Await.until(() -> recordOf(sessions, id).autofixOn(), "Auto-fix turned on for it");
    }

    @Test
    void withNewPrsOffAnAdoptedPullRequestLeavesAutofixOff() throws Exception {
        host.status = FakePrHost.open(12, FakePrHost.check("build", "pass"));
        host.watchAnswer = passing("h1");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "fix the parser");
        onBranch(sessions, id);
        Await.until(() -> recordOf(sessions, id).prNumber() == 12, "the branch's pull request adopted");
        FxTestSupport.drainFx();
        assertFalse(recordOf(sessions, id).autofixOn());
    }

    /** Chat {@code id} on branch agent/fix, as a session in a worktree is: the watch asks for that branch's PR. */
    private static void onBranch(AdeSessions sessions, String id) throws Exception {
        FxTestSupport.runOnFx(() -> sessions.update(id, r -> r.withWorktree(r.worktreeFolder(), "agent/fix", "main")));
        Await.until(() -> "agent/fix".equals(recordOf(sessions, id).branch()), "the record names the branch");
    }

    /**
     * AF4's commands: Auto-fix Anyway says why not unless uncommitted changes hold it; Turn Off Auto-fix for Every
     * Session says how many it turned off; and the row menu's Auto-fix item flips the shown chat's switch.
     */
    @Test
    void theCommandsSayWhyNotTurnEverythingOffAndTheRowMenuTurnsItOnAgain() throws Exception {
        host.status = FakePrHost.open(12, FakePrHost.check("build", "pass"));
        host.watchAnswer = passing("h1");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "fix the parser");
        awaitIdle(sessions, id);
        autofixOn(sessions, id);
        // The switch's first poll goes at once, off the FX thread. Its answer (nothing to fix) puts the state back to
        // WATCHING, so it must be in before the state is set to HELD below, or it overwrites HELD; the next poll is
        // 30 s away, long enough for the rest of the test.
        awaitFirstRead(sessions, id);
        String why = tr("ade.autofix.fixAnyway.why");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.AUTOFIX_FIX_ANYWAY));
        assertEquals(1, said(why), "nothing holds it: says so");

        FxTestSupport.runOnFx(() -> sessions.update(
                id,
                r -> r.withAutofix(r.autofix()
                        .withState(AutofixRecord.State.HELD, "ade.autofix.held.dirty", List.of("src/A.java")))));
        Await.until(
                () -> recordOf(sessions, id).autofix().state() == AutofixRecord.State.HELD,
                "held on uncommitted changes");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.AUTOFIX_FIX_ANYWAY));
        assertEquals(1, said(why), "held on changes: it lets the turn go, nothing said");

        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.AUTOFIX_TURN_OFF_ALL));
        assertEquals(1, said(tr("ade.autofix.turnedOffAll", 1)));
        Await.until(() -> !recordOf(sessions, id).autofixOn(), "every switch off");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.AUTOFIX_TURN_OFF_ALL));
        assertEquals(1, said(tr("ade.autofix.turnedOffAll", 0)), "none on: says so");

        Await.until(
                () -> onFx(() -> sessions.prWatch.now().status().pr() != null),
                "the shown chat's watch read its pull request");
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(id));
            javafx.scene.control.CheckMenuItem item = sessions.list().menuRowsForTest().stream()
                    .filter(i -> i instanceof javafx.scene.control.CheckMenuItem)
                    .map(i -> (javafx.scene.control.CheckMenuItem) i)
                    .findFirst()
                    .orElseThrow();
            assertFalse(item.isSelected());
            item.fire();
        });
        Await.until(() -> recordOf(sessions, id).autofixOn(), "the row menu turned it on again");
    }

    /**
     * The row menu's Auto-fix tick and the row's wrench are the switch as it is now, which the tick's click flips, not
     * the record the list last heard: that comes back only after the catalog's write, off the FX thread (the flake of
     * 2026-12-14, where Turn Off Auto-fix for Every Session left the tick on). Each check runs in the FX runnable that
     * flipped the switch, so the list cannot have heard the change yet.
     */
    @Test
    void theRowShowsTheSwitchAsItIsNotAsTheListLastHeardIt() throws Exception {
        host.status = FakePrHost.open(12, FakePrHost.check("build", "pass"));
        host.watchAnswer = passing("h1");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "fix the parser");
        awaitIdle(sessions, id);
        autofixOn(sessions, id);
        awaitFirstRead(sessions, id);
        Await.until(
                () -> onFx(() ->
                        sessions.list().select(id) && sessions.list().selected().autofixOn()),
                "the list heard the switch on");
        Await.until(() -> onFx(() -> wrench(sessions, id) == AdeRowMarks.Autofix.ON), "the row's wrench shows");

        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.AUTOFIX_TURN_OFF_ALL);
            assertTrue(sessions.list().selected().autofixOn(), "the list has not heard it go off yet");
            assertFalse(rowAutofix(sessions).isSelected(), "turned off: the row menu does not tick it");
            assertEquals(AdeRowMarks.Autofix.NONE, wrench(sessions, id), "turned off: the row shows no wrench");
        });

        Await.until(() -> onFx(() -> !sessions.list().selected().autofixOn()), "the list heard the switch off");
        FxTestSupport.runOnFx(() -> {
            SessionRecord r = sessions.list().selected();
            sessions.autofix().turnOn(r, project, Forge.GITHUB, "https://github.com/o/r/pull/12", 12);
            assertFalse(sessions.list().selected().autofixOn(), "the list has not heard it come on yet");
            assertTrue(rowAutofix(sessions).isSelected(), "turned on: the row menu ticks it");
            assertEquals(AdeRowMarks.Autofix.ON, wrench(sessions, id), "turned on: the row shows the wrench");
        });
    }

    /** The selected row's menu's Auto-fix item, as a right-click makes it. FX thread. */
    private static javafx.scene.control.CheckMenuItem rowAutofix(AdeSessions sessions) {
        return sessions.list().menuRowsForTest().stream()
                .filter(i -> i instanceof javafx.scene.control.CheckMenuItem)
                .map(i -> (javafx.scene.control.CheckMenuItem) i)
                .findFirst()
                .orElseThrow();
    }

    /** The wrench chat {@code id}'s row shows. FX thread. */
    private static AdeRowMarks.Autofix wrench(AdeSessions sessions, String id) {
        AdeRowIndicators marks = sessions.list().marksOf(id);
        assertNotNull(marks, "a row shows chat " + id);
        return marks.shownAutofix();
    }

    /** How many times the echo area said {@code text}. */
    private long said(String text) {
        try {
            return FxTestSupport.callOnFx(() -> fx.ade().messages().stream()
                    .filter(e -> e.text().equals(text))
                    .count());
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
