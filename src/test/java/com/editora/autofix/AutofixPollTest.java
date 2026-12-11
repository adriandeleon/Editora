package com.editora.autofix;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

import com.editora.github.PrWatchAnswer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link AutofixPoll}: each row of the plan's cadence table, the hourly ceiling, and the hosts' waits. */
class AutofixPollTest {

    private static final long T0 = 1_765_459_200_000L;
    private static final long MIN = 60_000L;
    private static final long HOUR = 60 * MIN;

    /** The delays of {@code n} polls in a row that find nothing new. */
    private static List<Duration> quietRun(AutofixPoll.Cadence start, int n, boolean pending, long now) {
        AutofixPoll.Cadence c = start;
        List<Duration> out = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(c.delay(pending, false, now));
            c = c.after(false, false, now);
        }
        return out;
    }

    @Test
    void afterAKickItAsksAt30s1min2minThenEvery3minWhilePending() {
        assertEquals(
                List.of(
                        Duration.ofSeconds(30),
                        Duration.ofMinutes(1),
                        Duration.ofMinutes(2),
                        Duration.ofMinutes(3),
                        Duration.ofMinutes(3)),
                quietRun(AutofixPoll.Cadence.start(T0), 5, true, T0 + 10 * MIN));
    }

    @Test
    void theLadderRunsEvenWithNoCheckPending() {
        // Right after a push the head may have no checks yet: the ladder runs before the idle pace.
        assertEquals(
                List.of(Duration.ofSeconds(30), Duration.ofMinutes(1), Duration.ofMinutes(2), Duration.ofMinutes(5)),
                quietRun(AutofixPoll.Cadence.start(T0), 4, false, T0 + 10 * MIN));
    }

    @Test
    void allChecksFinishedNothingNewIsEvery5min() {
        AutofixPoll.Cadence c = new AutofixPoll.Cadence(T0, 9, 0);
        assertEquals(Duration.ofMinutes(5), c.delay(false, false, T0 + 59 * MIN));
    }

    @Test
    void anHourQuietIs10minAndSixHoursIs30min() {
        AutofixPoll.Cadence c = new AutofixPoll.Cadence(T0, 9, 0);
        assertEquals(Duration.ofMinutes(10), c.delay(false, false, T0 + HOUR));
        assertEquals(Duration.ofMinutes(10), c.delay(false, false, T0 + 6 * HOUR - 1));
        assertEquals(Duration.ofMinutes(30), c.delay(false, false, T0 + 6 * HOUR));
        assertEquals(Duration.ofMinutes(30), c.delay(false, false, T0 + 72 * HOUR), "it never gives up while on");
    }

    @Test
    void aCheckPendingForOverAnHourNoLongerHoldsTheQuickPace() {
        AutofixPoll.Cadence c = new AutofixPoll.Cadence(T0, 9, 0);
        assertEquals(Duration.ofMinutes(3), c.delay(true, false, T0 + 59 * MIN));
        assertEquals(Duration.ofMinutes(10), c.delay(true, false, T0 + HOUR));
    }

    @Test
    void unknownMergeabilityIsReaskedAt30sThreeTimes() {
        AutofixPoll.Cadence c = new AutofixPoll.Cadence(T0, 9, 0);
        for (int i = 0; i < AutofixPoll.MAX_UNKNOWN_ASKS; i++) {
            assertEquals(Duration.ofSeconds(30), c.delay(false, true, T0 + 10 * MIN), "ask " + i);
            c = c.after(false, true, T0 + 10 * MIN);
        }
        assertEquals(Duration.ofMinutes(5), c.delay(false, true, T0 + 10 * MIN), "then the normal cadence");
    }

    @Test
    void anyChangeGoesBackToTheTop() {
        AutofixPoll.Cadence late = new AutofixPoll.Cadence(T0, 40, 3);
        AutofixPoll.Cadence c = late.after(true, false, T0 + 8 * HOUR);
        assertEquals(AutofixPoll.Cadence.start(T0 + 8 * HOUR), c);
        assertEquals(Duration.ofSeconds(30), c.delay(false, false, T0 + 8 * HOUR));
        assertEquals(Duration.ofSeconds(30), c.delay(false, true, T0 + 8 * HOUR), "unknown asks start over too");
    }

    @Test
    void tenWatchedPullRequestsStayUnderTheCeiling() {
        // The plan's estimate: ten idle pull requests at 5 min are 120 an hour, ten in CI at 3 min 200 — no stretch.
        assertEquals(1.0, AutofixPoll.stretch(Collections.nCopies(10, Duration.ofMinutes(5))));
        assertEquals(1.0, AutofixPoll.stretch(Collections.nCopies(10, Duration.ofMinutes(3))));
    }

    @Test
    void theCeilingStretchesEveryIntervalByTheSameFactor() {
        // Twenty pull requests all just pushed: 20 × 120 = 2,400 an hour planned, eight times the ceiling.
        List<Duration> planned = Collections.nCopies(20, Duration.ofSeconds(30));
        double f = AutofixPoll.stretch(planned);
        assertEquals(8.0, f, 1e-9);
        assertEquals(Duration.ofMinutes(4), AutofixPoll.stretched(Duration.ofSeconds(30), f));
        double perHour = planned.stream()
                .mapToDouble(d -> (double) HOUR / AutofixPoll.stretched(d, f).toMillis())
                .sum();
        assertTrue(perHour <= AutofixPoll.HOURLY_CEILING + 1e-9, "stretched: " + perHour);
        assertEquals(Duration.ofSeconds(30), AutofixPoll.stretched(Duration.ofSeconds(30), 1.0));
        assertEquals(1.0, AutofixPoll.stretch(List.of()));
    }

    @Test
    void theBudgetHoldsAFullHourBack() {
        AutofixPoll.Budget b = new AutofixPoll.Budget();
        for (int i = 0; i < AutofixPoll.HOURLY_CEILING; i++) {
            assertEquals(T0 + i * 1000L, b.nextAllowed(T0 + i * 1000L));
            b.record(T0 + i * 1000L);
        }
        long now = T0 + 400_000L;
        assertEquals(AutofixPoll.HOURLY_CEILING, b.lastHour(now));
        assertEquals(T0 + HOUR, b.nextAllowed(now), "the next waits until the oldest falls out");
        assertEquals(AutofixPoll.HOURLY_CEILING - 1, b.lastHour(T0 + HOUR));
        assertEquals(T0 + HOUR, b.nextAllowed(T0 + HOUR));
        assertEquals(0, b.lastHour(T0 + 3 * HOUR));
    }

    @Test
    void aPrimaryLimitWaitsForTheResetPlus30s() {
        AutofixPoll.HostWait w =
                AutofixPoll.HostWait.NONE.after(PrWatchAnswer.Outcome.PRIMARY_LIMIT, T0 + 20 * MIN, T0);
        assertEquals(AutofixPoll.WaitReason.RATE_LIMIT, w.reason());
        assertEquals(T0 + 20 * MIN + 30_000, w.until());
        assertTrue(w.waiting(T0 + 20 * MIN));
        assertFalse(w.waiting(T0 + 21 * MIN));
        AutofixPoll.HostWait past = AutofixPoll.HostWait.NONE.after(PrWatchAnswer.Outcome.PRIMARY_LIMIT, T0 - MIN, T0);
        assertEquals(T0 + 30_000, past.until(), "a reset already past waits only the margin");
    }

    @Test
    void aPrimaryLimitWithNoKnownResetBacksOff() {
        AutofixPoll.HostWait w = AutofixPoll.HostWait.NONE.after(PrWatchAnswer.Outcome.PRIMARY_LIMIT, 0, T0);
        assertEquals(AutofixPoll.WaitReason.BACKOFF, w.reason());
        assertEquals(T0 + MIN, w.until());
    }

    @Test
    void aSecondaryLimitOrNoAnswerBacksOff1to30min() {
        for (PrWatchAnswer.Outcome o : List.of(PrWatchAnswer.Outcome.SECONDARY_LIMIT, PrWatchAnswer.Outcome.FAILED)) {
            AutofixPoll.HostWait w = AutofixPoll.HostWait.NONE;
            List<Long> waits = new java.util.ArrayList<>();
            for (int i = 0; i < 8; i++) {
                w = w.after(o, 0, T0);
                waits.add((w.until() - T0) / MIN);
            }
            assertEquals(List.of(1L, 2L, 4L, 8L, 16L, 30L, 30L, 30L), waits, o.name());
            assertEquals(AutofixPoll.WaitReason.BACKOFF, w.reason());
            AutofixPoll.HostWait back = w.after(PrWatchAnswer.Outcome.OK, 0, T0);
            assertEquals(AutofixPoll.HostWait.NONE, back, "an answer starts it over");
            assertFalse(back.waiting(T0));
        }
    }

    @Test
    void aGonePullRequestIsNoHostFailure() {
        AutofixPoll.HostWait w = new AutofixPoll.HostWait(T0 + MIN, 2, AutofixPoll.WaitReason.BACKOFF);
        assertEquals(AutofixPoll.HostWait.NONE, w.after(PrWatchAnswer.Outcome.GONE, 0, T0));
    }
}
