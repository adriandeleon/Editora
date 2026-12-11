package com.editora.autofix;

import java.util.List;

import org.junit.jupiter.api.Test;

import static com.editora.autofix.AutofixFixtures.failed;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Whether Auto-fix starts a turn now (docs/ade-autofix.md, "Waking the chat", "Caps"): one test per row of the table
 * and per cap, and the order the rules apply in.
 */
class AutofixGateTest {

    private static final long NOW = 1_765_459_200_000L;
    private static final long MIN = 60_000L;
    private static final AutofixGate.Caps CAPS = AutofixGate.Caps.DEFAULT;
    private static final List<AutofixEvents.Event> BUILD = List.of(failed("h1", "build"));

    private static AutofixGate.Chat idle() {
        return new AutofixGate.Chat(false, false, false, false, false, false, false, "agent/fix", "agent/fix");
    }

    private static AutofixGate.Decision decide(AutofixGate.Chat c, AutofixGate.History h) {
        return AutofixGate.decide(c, BUILD, h, CAPS, NOW);
    }

    @Test
    void anIdleChatFires() {
        assertEquals(
                AutofixGate.Kind.FIRE, decide(idle(), AutofixGate.History.NONE).kind());
    }

    @Test
    void nothingReadyWaits() {
        assertEquals(
                AutofixGate.Kind.WAIT,
                AutofixGate.decide(idle(), List.of(), AutofixGate.History.NONE, CAPS, NOW)
                        .kind());
    }

    @Test
    void aBusyOrAskingChatWaits() {
        AutofixGate.Chat busy = new AutofixGate.Chat(false, true, false, false, false, false, false, "", "agent/fix");
        AutofixGate.Chat asking = new AutofixGate.Chat(false, false, true, false, false, false, false, "", "agent/fix");
        assertEquals(
                AutofixGate.Kind.WAIT, decide(busy, AutofixGate.History.NONE).kind());
        assertEquals(
                "ade.autofix.waiting.turn",
                decide(asking, AutofixGate.History.NONE).reason());
    }

    @Test
    void anArchivedChatStops() {
        AutofixGate.Chat archived =
                new AutofixGate.Chat(true, true, false, false, false, false, false, "", "agent/fix");
        AutofixGate.Decision d = decide(archived, AutofixGate.History.NONE);
        assertEquals(AutofixGate.Kind.STOP, d.kind());
        assertEquals("ade.autofix.stopped.archived", d.reason());
    }

    @Test
    void aDirtyWorktreeHoldsUntilFixAnyway() {
        AutofixGate.Chat dirty =
                new AutofixGate.Chat(false, false, false, false, false, true, false, "agent/fix", "agent/fix");
        AutofixGate.Decision d = decide(dirty, AutofixGate.History.NONE);
        assertEquals(AutofixGate.Kind.HOLD, d.kind());
        assertEquals("ade.autofix.held.dirty", d.reason());
        AutofixGate.Chat anyway =
                new AutofixGate.Chat(false, false, false, false, false, true, true, "agent/fix", "agent/fix");
        assertEquals(
                AutofixGate.Kind.FIRE, decide(anyway, AutofixGate.History.NONE).kind());
    }

    @Test
    void aFolderOnAnotherBranchHolds() {
        AutofixGate.Chat moved =
                new AutofixGate.Chat(false, false, false, false, false, false, false, "main", "agent/fix");
        AutofixGate.Decision d = decide(moved, AutofixGate.History.NONE);
        assertEquals(AutofixGate.Kind.HOLD, d.kind());
        assertEquals("ade.autofix.held.branch", d.reason());
        assertEquals(List.of("main", "agent/fix"), d.args());
        AutofixGate.Chat unknown =
                new AutofixGate.Chat(false, false, false, false, false, false, false, "", "agent/fix");
        assertEquals(
                AutofixGate.Kind.FIRE, decide(unknown, AutofixGate.History.NONE).kind(), "detached: no hold");
    }

    @Test
    void aReleasedChatFiresUnlessTheLiveCapIsFull() {
        AutofixGate.Chat released =
                new AutofixGate.Chat(false, false, false, true, false, false, false, "agent/fix", "agent/fix");
        assertEquals(
                AutofixGate.Kind.FIRE,
                decide(released, AutofixGate.History.NONE).kind());
        AutofixGate.Chat full =
                new AutofixGate.Chat(false, false, false, true, true, false, false, "agent/fix", "agent/fix");
        AutofixGate.Decision d = decide(full, AutofixGate.History.NONE);
        assertEquals(AutofixGate.Kind.WAIT, d.kind());
        assertEquals("ade.autofix.waiting.cap", d.reason());
        AutofixGate.Chat liveButFull =
                new AutofixGate.Chat(false, false, false, false, true, false, false, "agent/fix", "agent/fix");
        assertEquals(
                AutofixGate.Kind.FIRE,
                decide(liveButFull, AutofixGate.History.NONE).kind(),
                "its agent runs");
    }

    @Test
    void aFourthEventInAnHourPausesUntilTheOldestLeavesIt() {
        AutofixGate.History three =
                new AutofixGate.History(List.of(NOW - 50 * MIN, NOW - 20 * MIN, NOW - 5 * MIN), "", 0, 0, "");
        AutofixGate.Decision d = decide(idle(), three);
        assertEquals(AutofixGate.Kind.PAUSE, d.kind());
        assertEquals("ade.autofix.paused.perHour", d.reason());
        assertEquals(NOW + 10 * MIN, d.until());
        assertEquals(List.of("3"), d.args());
        AutofixGate.History oneOld =
                new AutofixGate.History(List.of(NOW - 61 * MIN, NOW - 20 * MIN, NOW - 5 * MIN), "", 0, 0, "");
        assertEquals(AutofixGate.Kind.FIRE, decide(idle(), oneOld).kind(), "a rolling hour");
    }

    @Test
    void theSameCheckFailingOnThreePushedHeadsStops() {
        AutofixGate.History twice = new AutofixGate.History(List.of(), "build", 2, 0, "");
        assertEquals(AutofixGate.Kind.FIRE, decide(idle(), twice).kind(), "the third fix may go");
        AutofixGate.History thrice = new AutofixGate.History(List.of(), "build", 3, 0, "");
        AutofixGate.Decision d = decide(idle(), thrice);
        assertEquals(AutofixGate.Kind.STOP, d.kind());
        assertEquals("ade.autofix.stopped.sameFailure", d.reason());
        assertEquals(List.of("build", "3"), d.args());
        AutofixGate.History other = new AutofixGate.History(List.of(), "lint", 3, 0, "");
        assertEquals(AutofixGate.Kind.FIRE, decide(idle(), other).kind(), "another check starts over");
    }

    @Test
    void aStopGoesBeforeWaiting() {
        AutofixGate.Chat busy = new AutofixGate.Chat(false, true, false, false, false, false, false, "", "agent/fix");
        AutofixGate.History thrice = new AutofixGate.History(List.of(), "build", 3, 0, "");
        assertEquals(AutofixGate.Kind.STOP, decide(busy, thrice).kind());
    }

    @Test
    void twoFailedTurnsInARowStop() {
        AutofixGate.History once = new AutofixGate.History(List.of(), "", 0, 1, "");
        assertEquals(AutofixGate.Kind.FIRE, decide(idle(), once).kind());
        AutofixGate.History twice = new AutofixGate.History(List.of(), "", 0, 2, "");
        assertEquals("ade.autofix.stopped.failedTurns", decide(idle(), twice).reason());
    }

    @Test
    void aConflictOnTheSameBaseAfterAMergeStops() {
        List<AutofixEvents.Event> conflict = List.of(new AutofixEvents.Conflict("h2", "b1", "main"));
        AutofixGate.History merged = new AutofixGate.History(List.of(), "", 0, 0, "b1");
        AutofixGate.Decision d = AutofixGate.decide(idle(), conflict, merged, CAPS, NOW);
        assertEquals(AutofixGate.Kind.STOP, d.kind());
        assertEquals("ade.autofix.stopped.conflict", d.reason());
        assertEquals(List.of("main"), d.args());
        AutofixGate.History moved = new AutofixGate.History(List.of(), "", 0, 0, "b0");
        assertEquals(
                AutofixGate.Kind.FIRE,
                AutofixGate.decide(idle(), conflict, moved, CAPS, NOW).kind(),
                "the base moved on: a new conflict");
    }

    @Test
    void firingCountsTheTurnAndTheSameFailure() {
        AutofixGate.History h = AutofixGate.fired(AutofixGate.History.NONE, BUILD, NOW, "");
        assertEquals(List.of(NOW), h.turns());
        assertEquals("build", h.sameFailureName());
        assertEquals(1, h.sameFailureCount());
        h = AutofixGate.fired(h, List.of(failed("h2", "lint", "build")), NOW + MIN, "");
        assertEquals("build", h.sameFailureName(), "the one that failed before is followed");
        assertEquals(2, h.sameFailureCount());
        h = AutofixGate.fired(h, List.of(failed("h3", "lint")), NOW + 2 * MIN, "");
        assertEquals("lint", h.sameFailureName());
        assertEquals(1, h.sameFailureCount());
        h = AutofixGate.fired(
                h, List.of(new AutofixEvents.Comments(List.of(), "c1", "2026-12-11T10:00:00Z")), NOW + 3 * MIN, "b9");
        assertEquals("lint", h.sameFailureName(), "comments alone keep the count");
        assertEquals(1, h.sameFailureCount());
        assertEquals("b9", h.mergedConflictBase());
        assertEquals(4, h.turns().size());
        h = AutofixGate.fired(h, List.of(), NOW + 70 * MIN, "");
        assertEquals(1, h.turns().size(), "turns older than an hour are dropped");
    }

    @Test
    void recentKeepsTheLastHourInOrder() {
        assertEquals(
                List.of(NOW - 30 * MIN, NOW - MIN),
                AutofixGate.recent(List.of(NOW - MIN, NOW - 90 * MIN, NOW - 30 * MIN, NOW + MIN), NOW));
    }
}
