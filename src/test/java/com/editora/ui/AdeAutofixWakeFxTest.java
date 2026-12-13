package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;

import com.editora.agent.AgentGuards;
import com.editora.autofix.AutofixEvents;
import com.editora.github.Forge;
import com.editora.github.PrWatchAnswer;
import com.editora.session.AutofixRecord;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Auto-fix waking a chat (docs/ade-autofix.md, AF3) with a fake window and forge and a fake clock: each way the gate
 * goes (fire, wait, hold, pause, stop), what fires counting as handled, the check after a turn, the agent guard kept
 * with the switch, and the poll budget with ten pull requests watched (the ten-PR measurement).
 */
@Tag("fx")
class AdeAutofixWakeFxTest {

    private static final long T0 = 1_765_000_000_000L;
    private static final long MIN = 60_000L;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private final FakePrHost forge = new FakePrHost();
    private final AtomicLong clock = new AtomicLong(T0);
    private final Map<String, SessionRecord> records = new LinkedHashMap<>();
    private final List<String> fired = new ArrayList<>();
    /** What a stop told the user. */
    private final List<String> notices = new ArrayList<>();
    /** Every notice, as "KIND text" (AF4). */
    private final List<String> told = new ArrayList<>();
    /** What each fired turn was about, heading its card. */
    private final List<String> abouts = new ArrayList<>();

    private AdeAutofix.ChatNow now = new AdeAutofix.ChatNow(false, false, false, false);
    private boolean refuse;
    private AdeAutofix engine;

    private AdeAutofix build() {
        engine = new AdeAutofix(
                new AdeAutofix.Host() {
                    @Override
                    public AdePrHost forge() {
                        return forge;
                    }

                    @Override
                    public Optional<SessionRecord> record(String id) {
                        return Optional.ofNullable(records.get(id));
                    }

                    @Override
                    public void update(String id, UnaryOperator<SessionRecord> change) {
                        records.computeIfPresent(id, (k, r) -> change.apply(r));
                    }

                    @Override
                    public AutofixEvents.Rules rules() {
                        return AutofixEvents.Rules.DEFAULT;
                    }

                    @Override
                    public AdeAutofix.ChatNow chatNow(String id) {
                        return records.containsKey(id) ? now : null;
                    }

                    @Override
                    public boolean fire(String id, String prompt, String about) {
                        if (refuse) {
                            return false;
                        }
                        fired.add(prompt);
                        abouts.add(about);
                        return true;
                    }

                    @Override
                    public void notice(String id, AdeAutofix.Notice kind, String text) {
                        told.add(kind + " " + text);
                        if (kind == AdeAutofix.Notice.STOPPED) {
                            notices.add(text);
                        }
                    }

                    @Override
                    public String redact(String text) {
                        return text.replace("hunter2", "[REDACTED]");
                    }
                },
                clock::get);
        return engine;
    }

    private SessionRecord chat(String title) {
        SessionRecord r = SessionRecord.create("claude", "/work/p", title, 1L)
                .withWorktree("/work/" + title, "agent/fix", "main")
                .withPullRequest(12, "github")
                .withAcpSessionId("acp-" + title);
        records.put(r.id(), r);
        return r;
    }

    private SessionRecord rec(SessionRecord r) {
        return records.get(r.id());
    }

    private void on(SessionRecord r) {
        engine.turnOn(r, Path.of("/work/p"), Forge.GITHUB, "https://github.com/o/r/pull/12", 12);
    }

    private static PrWatchAnswer.Check check(String name, PrWatchAnswer.CheckState state) {
        return new PrWatchAnswer.Check(name, "CI", state, "https://github.com/o/r/actions/runs/1/job/2");
    }

    private static PrWatchAnswer.Pr pr(String head, PrWatchAnswer.State state, PrWatchAnswer.Check... checks) {
        return new PrWatchAnswer.Pr(
                Forge.GITHUB,
                12,
                "https://github.com/o/r/pull/12",
                "Fix the parser",
                "me",
                3,
                1,
                state,
                false,
                "agent/fix",
                "main",
                head,
                "base1",
                false,
                PrWatchAnswer.Mergeable.MERGEABLE,
                false,
                List.of(checks),
                List.of(),
                "me",
                "2026-12-11T10:00:00Z");
    }

    private static PrWatchAnswer failing(String head) {
        return PrWatchAnswer.ok(pr(head, PrWatchAnswer.State.OPEN, check("build", PrWatchAnswer.CheckState.FAIL)));
    }

    private void fireTimer() {
        long at = engine.timerAt();
        assertTrue(at > 0, "a timer is set");
        clock.set(Math.max(clock.get(), at));
        engine.runDue();
    }

    private AutofixRecord a(SessionRecord r) {
        AutofixRecord a = rec(r).autofix();
        assertNotNull(a);
        return a;
    }

    @Test
    void aFailedCheckWakesAnIdleChatOnceWithItsLogRedacted() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("fix");
            forge.log = "[ERROR] FooTest failed, password=hunter2";
            forge.watchAnswer = failing("h1");
            on(r);
            assertTrue(AgentGuards.guarded("acp-fix"), "the switch on guards the agent (D5)");
            fireTimer();
            assertEquals(1, fired.size(), "fired once");
            String prompt = fired.get(0);
            assertTrue(prompt.startsWith("[Editora Auto-fix] Pull request #12 (agent/fix → main) on GitHub"), prompt);
            assertTrue(prompt.contains("FooTest failed"));
            assertFalse(prompt.contains("hunter2"), "the log went through the redactor");
            assertTrue(forge.calls.contains("worktree"), "the folder was read before the turn");
            assertEquals("h1", a(r).checksHead(), "handled: never again for this head");
            assertEquals(List.of("build"), a(r).checkNames());
            assertEquals(1, a(r).turns().size());
            assertEquals("build", a(r).sameFailureName());
            assertEquals(1, a(r).sameFailureCount());
            assertEquals(1, engine.fires());
            fireTimer(); // the same head, still failing
            fireTimer();
            assertEquals(1, fired.size(), "once per head");
            engine.turnOff(r.id(), "");
            assertFalse(AgentGuards.guarded("acp-fix"), "off: the guard goes too");
        });
    }

    @Test
    void aBusyChatWaitsAndIsWokenAfterItsTurn() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("busy");
            forge.watchAnswer = failing("h1");
            now = new AdeAutofix.ChatNow(true, false, false, false);
            on(r);
            fireTimer();
            assertTrue(fired.isEmpty());
            assertEquals(AutofixRecord.State.WAITING, a(r).state());
            assertEquals(tr("ade.autofix.waiting.turn"), statusOf(r));
            assertFalse(forge.calls.contains("worktree"), "busy: git is not even asked");
            now = new AdeAutofix.ChatNow(false, false, false, false);
            engine.turnEnded(r.id());
            fireTimer();
            assertEquals(1, fired.size(), "the turn ended: it fires");
            assertEquals(AutofixRecord.State.WATCHING, a(r).state());
            engine.dispose();
            assertFalse(AgentGuards.guarded("acp-busy"));
        });
    }

    @Test
    void aChatThatCannotTakeTheTurnNowWaits() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("held");
            forge.watchAnswer = failing("h1");
            refuse = true;
            on(r);
            fireTimer();
            assertEquals(AutofixRecord.State.WAITING, a(r).state());
            assertEquals("", a(r).checksHead(), "nothing was handled");
            refuse = false;
            engine.turnEnded(r.id());
            fireTimer();
            assertEquals(1, fired.size());
        });
    }

    @Test
    void aReleasedChatWithTheLiveCapFullWaits() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("released");
            forge.watchAnswer = failing("h1");
            now = new AdeAutofix.ChatNow(false, false, true, true);
            on(r);
            fireTimer();
            assertTrue(fired.isEmpty());
            assertEquals("ade.autofix.waiting.cap", a(r).reason());
            now = new AdeAutofix.ChatNow(false, false, true, false);
            engine.turnEnded(r.id());
            fireTimer();
            assertEquals(1, fired.size(), "a slot is free: resumed and woken");
        });
    }

    @Test
    void aDirtyWorktreeHoldsUntilFixAnyway() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("dirty");
            forge.watchAnswer = failing("h1");
            forge.worktree = new AdePrHost.Worktree("agent/fix", List.of("src/A.java"), "");
            on(r);
            fireTimer();
            assertTrue(fired.isEmpty());
            assertEquals(AutofixRecord.State.HELD, a(r).state());
            assertEquals(tr("ade.autofix.held.dirty"), statusOf(r));
            engine.fixAnyway(r.id());
            assertEquals(1, fired.size(), "Fix anyway fires");
            assertTrue(fired.get(0).contains("the user said Fix anyway):\n   src/A.java"), fired.get(0));
            engine.fixAnyway("nobody"); // a chat not watched: nothing
            assertEquals(1, fired.size());
        });
    }

    @Test
    void aFolderOnAnotherBranchHolds() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("moved");
            forge.watchAnswer = failing("h1");
            forge.worktree = new AdePrHost.Worktree("main", List.of(), "");
            on(r);
            fireTimer();
            assertEquals(AutofixRecord.State.HELD, a(r).state());
            assertEquals(List.of("main", "agent/fix"), a(r).reasonArgs());
            // Fixed by hand meanwhile: the next read finds nothing, and the hold goes.
            forge.watchAnswer =
                    PrWatchAnswer.ok(pr("h2", PrWatchAnswer.State.OPEN, check("build", PrWatchAnswer.CheckState.PASS)));
            engine.turnEnded(r.id());
            fireTimer();
            assertEquals(AutofixRecord.State.WATCHING, a(r).state());
        });
    }

    @Test
    void aFourthEventInAnHourPausesThenResumes() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("capped");
            records.put(
                    r.id(),
                    r.withAutofix(AutofixRecord.OFF
                            .turnedOn(T0)
                            .withTurns(List.of(T0 - 50 * MIN, T0 - 20 * MIN, T0 - MIN), "", 0)));
            forge.watchAnswer = failing("h1");
            engine.restore(rec(r), Path.of("/work/p"), Forge.GITHUB, null, 12);
            fireTimer();
            assertTrue(fired.isEmpty());
            assertEquals(AutofixRecord.State.PAUSED, a(r).state());
            assertEquals("ade.autofix.paused.perHour", a(r).reason());
            assertEquals(T0 + 10 * MIN, engine.timerAt(), "asks again once the oldest turn leaves the hour");
            fireTimer();
            assertEquals(1, fired.size(), "resumed by itself");
        });
    }

    @Test
    void theSameCheckFailingOnThreePushedHeadsStopsAndAPassStartsOver() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("again");
            records.put(r.id(), r.withAutofix(AutofixRecord.OFF.turnedOn(T0).withTurns(List.of(), "build", 3)));
            forge.watchAnswer = failing("h4");
            engine.restore(rec(r), Path.of("/work/p"), Forge.GITHUB, null, 12);
            fireTimer();
            assertTrue(fired.isEmpty());
            assertFalse(engine.watching(r.id()));
            assertEquals("ade.autofix.stopped.sameFailure", a(r).reason());
            assertEquals(1, notices.size(), "stopped: the user is told");
            assertTrue(notices.get(0).contains("build"), notices.get(0));

            SessionRecord b = chat("passes");
            records.put(b.id(), b.withAutofix(AutofixRecord.OFF.turnedOn(T0).withTurns(List.of(), "build", 2)));
            forge.watchAnswer =
                    PrWatchAnswer.ok(pr("h5", PrWatchAnswer.State.OPEN, check("build", PrWatchAnswer.CheckState.PASS)));
            engine.restore(rec(b), Path.of("/work/p"), Forge.GITHUB, null, 12);
            fireTimer();
            assertEquals(0, a(b).sameFailureCount(), "it passed: the count starts over");
        });
    }

    @Test
    void aNonFastForwardPushStopsAndNotifies() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("forced");
            forge.watchAnswer = failing("h1");
            on(r);
            fireTimer();
            assertEquals(1, fired.size());
            forge.watchAnswer = PrWatchAnswer.ok(pr("h9", PrWatchAnswer.State.OPEN));
            forge.ancestor = false;
            engine.autofixTurnEnded(r.id(), SessionRecord.Status.DONE);
            fireTimer();
            assertTrue(forge.calls.contains("ancestor h1 h9"), forge.calls.toString());
            assertFalse(engine.watching(r.id()));
            assertEquals("ade.autofix.stopped.forcePush", a(r).reason());
            // The engine says why; the window titles it, in the echo area and the notification (AF4).
            assertEquals(List.of(tr("ade.autofix.stopped.forcePush")), notices);
        });
    }

    @Test
    void aFastForwardPushKeepsWatching() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("pushed");
            forge.watchAnswer = failing("h1");
            on(r);
            fireTimer();
            forge.watchAnswer = PrWatchAnswer.ok(
                    pr("h2", PrWatchAnswer.State.OPEN, check("build", PrWatchAnswer.CheckState.PENDING)));
            forge.ancestor = true;
            engine.autofixTurnEnded(r.id(), SessionRecord.Status.DONE);
            fireTimer();
            assertTrue(engine.watching(r.id()));
            assertTrue(notices.isEmpty());
            assertTrue(told.contains("STARTED " + tr("ade.autofix.notify.started", abouts.get(0))), told.toString());
            assertTrue(
                    told.contains("PUSHED "
                            + tr(
                                    "ade.autofix.result",
                                    tr("ade.autofix.result.fastForward", "h2", "h1"),
                                    tr("ade.autofix.result.hour", 1, 3))),
                    "the result: a fast-forward, 1 of 3 this hour: " + told);
        });
    }

    @Test
    void mergingClosingOrArmingAutoMergeInTheTurnStops() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord m = chat("merges");
            forge.watchAnswer = failing("h1");
            on(m);
            fireTimer();
            forge.watchAnswer = PrWatchAnswer.ok(pr("h1", PrWatchAnswer.State.MERGED));
            engine.autofixTurnEnded(m.id(), SessionRecord.Status.DONE);
            fireTimer();
            assertEquals("ade.autofix.stopped.mergedByTurn", a(m).reason());

            SessionRecord armed = chat("arms");
            forge.watchAnswer = failing("h1");
            on(armed);
            fireTimer();
            PrWatchAnswer.Pr auto = pr("h1", PrWatchAnswer.State.OPEN);
            forge.watchAnswer = PrWatchAnswer.ok(new PrWatchAnswer.Pr(
                    auto.forge(),
                    auto.number(),
                    auto.url(),
                    auto.title(),
                    auto.author(),
                    3,
                    1,
                    auto.state(),
                    false,
                    auto.headBranch(),
                    auto.baseBranch(),
                    auto.head(),
                    auto.base(),
                    false,
                    auto.mergeable(),
                    true,
                    auto.checks(),
                    auto.comments(),
                    auto.viewer(),
                    auto.updatedAt()));
            engine.autofixTurnEnded(armed.id(), SessionRecord.Status.DONE);
            fireTimer();
            assertEquals("ade.autofix.stopped.autoMerge", a(armed).reason());
            assertEquals(2, notices.size());
        });
    }

    @Test
    void twoFailedTurnsInARowStop() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("fails");
            forge.watchAnswer = failing("h1");
            on(r);
            fireTimer();
            forge.watchAnswer = failing("h2");
            forge.ancestor = true;
            engine.autofixTurnEnded(r.id(), SessionRecord.Status.FAILED);
            fireTimer();
            assertEquals(2, fired.size(), "one failed turn: it tries again");
            forge.watchAnswer = failing("h3");
            engine.autofixTurnEnded(r.id(), SessionRecord.Status.FAILED);
            fireTimer();
            assertEquals(2, fired.size());
            assertEquals("ade.autofix.stopped.failedTurns", a(r).reason());
        });
    }

    @Test
    void aConflictNamesItsFilesAndStopsWhenAMergeDidNotSolveIt() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("conflict");
            forge.conflicts = List.of("src/Foo.java");
            forge.watchAnswer = PrWatchAnswer.ok(conflicting("h1"));
            on(r);
            fireTimer();
            assertEquals(1, fired.size());
            assertTrue(fired.get(0).contains("Merge conflict with main (now at base1), in:\n   src/Foo.java"));
            assertTrue(forge.calls.contains("conflicts main"));
            forge.watchAnswer = PrWatchAnswer.ok(conflicting("h2")); // merged and pushed, still conflicting
            engine.autofixTurnEnded(r.id(), SessionRecord.Status.DONE);
            fireTimer();
            assertEquals(1, fired.size());
            assertEquals("ade.autofix.stopped.conflict", a(r).reason());
        });
    }

    @Test
    void anEventMadeStaleWhileTheLogsWereReadDoesNotFire() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("stale");
            forge.watchAnswer = failing("h1");
            forge.holdLog = true;
            on(r);
            fireTimer();
            assertNotNull(forge.heldLog, "the log is being read");
            engine.turnOff(r.id(), ""); // turned off meanwhile
            forge.heldLog.run();
            assertTrue(fired.isEmpty());
        });
    }

    @Test
    void anArchivedChatStopsInsteadOfFiring() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            SessionRecord r = chat("archived");
            forge.watchAnswer = failing("h1");
            forge.holdWorktree = true;
            on(r);
            fireTimer();
            records.put(r.id(), rec(r).withArchived(true)); // archived while git was asked
            forge.heldWorktree.run();
            assertTrue(fired.isEmpty());
            assertEquals("ade.autofix.stopped.archived", a(r).reason());
        });
    }

    @Test
    void tenWatchedPullRequestsStayUnderTheHourlyBudget() throws Exception {
        FxTestSupport.runOnFx(() -> {
            build();
            forge.watchAnswer = PrWatchAnswer.ok(
                    pr("h1", PrWatchAnswer.State.OPEN, check("build", PrWatchAnswer.CheckState.PENDING)));
            for (int i = 0; i < 10; i++) {
                on(chat("pr" + i));
            }
            long end = T0 + 60 * MIN;
            while (engine.timerAt() > 0 && engine.timerAt() <= end) {
                fireTimer();
            }
            int calls = engine.calls();
            assertTrue(calls <= com.editora.autofix.AutofixPoll.HOURLY_CEILING, "under the ceiling: " + calls);
            assertTrue(calls >= 10, "each was read: " + calls);
            assertTrue(fired.isEmpty(), "pending checks wake nothing");
            System.out.println("ten-PR measurement: " + calls + " polls in the first hour, pending checks");
        });
    }

    private PrWatchAnswer.Pr conflicting(String head) {
        PrWatchAnswer.Pr p = pr(head, PrWatchAnswer.State.OPEN);
        return new PrWatchAnswer.Pr(
                p.forge(),
                p.number(),
                p.url(),
                p.title(),
                p.author(),
                3,
                1,
                p.state(),
                false,
                p.headBranch(),
                p.baseBranch(),
                p.head(),
                p.base(),
                false,
                PrWatchAnswer.Mergeable.CONFLICTING,
                false,
                p.checks(),
                p.comments(),
                p.viewer(),
                p.updatedAt());
    }

    private String statusOf(SessionRecord r) {
        return AdeAutofixSwitch.statusLine(engine, rec(r), clock.get());
    }
}
