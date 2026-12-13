package com.editora.autofix;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Collection;

import com.editora.github.PrWatchAnswer;

/**
 * When Auto-fix asks the forge about a watched pull request again (docs/ade-autofix.md, "Poll cadence and the API
 * budget", D15). Unlike the PR pane's {@code ChecksPoll} it never gives up while the switch is on, since a review
 * comment can come days later, and it does not wait for the window's focus. Pure, apart from {@link Budget}'s count;
 * unit-tested.
 *
 * <ul>
 *   <li>After the switch is turned on, the head moves, or an Auto-fix turn ends ({@link Cadence#start}): 30 s, 1 min,
 *       2 min, then every 3 min while a check of the head is pending.
 *   <li>While GitHub has not worked out mergeability: 30 s, at most {@value #MAX_UNKNOWN_ASKS} times.
 *   <li>All checks finished, nothing new: every 5 min; after an hour with nothing new every 10 min, after six every
 *       30 min. A check pending for over an hour (one that never reports) no longer holds the 3-minute pace.
 *   <li>Any change: back to the top.
 * </ul>
 *
 * <p>All watches together stay under {@value #HOURLY_CEILING} requests an hour: {@link #stretch} lengthens every
 * interval by the same factor when the planned rate would pass it, and {@link Budget} holds the next poll back when
 * the past hour already did. A host that refused or failed waits ({@link HostWait}).
 */
public final class AutofixPoll {

    /** The most requests an hour all of Auto-fix makes, every watch and host together. */
    public static final int HOURLY_CEILING = 300;

    /** How many quick re-asks an {@code UNKNOWN} mergeability gets. */
    public static final int MAX_UNKNOWN_ASKS = 3;

    static final Duration[] LADDER = {Duration.ofSeconds(30), Duration.ofMinutes(1), Duration.ofMinutes(2)};

    static final Duration UNKNOWN_RETRY = Duration.ofSeconds(30);

    static final Duration PENDING = Duration.ofMinutes(3);

    static final Duration IDLE = Duration.ofMinutes(5);

    static final Duration QUIET_HOUR = Duration.ofMinutes(10);

    static final Duration QUIET_SIX_HOURS = Duration.ofMinutes(30);

    static final long HOUR = Duration.ofHours(1).toMillis();

    /** The back-off of a host that failed: 1, 2, 4, 8, 16, then 30 minutes. */
    static final Duration[] BACKOFF = {
        Duration.ofMinutes(1),
        Duration.ofMinutes(2),
        Duration.ofMinutes(4),
        Duration.ofMinutes(8),
        Duration.ofMinutes(16),
        Duration.ofMinutes(30)
    };

    /** How long past a primary limit's reset the host waits, so the first poll does not race it. */
    static final Duration RESET_MARGIN = Duration.ofSeconds(30);

    private AutofixPoll() {}

    /**
     * Where one watch is in the cadence.
     *
     * @param quietSince when the pull request last changed (epoch milliseconds)
     * @param step polls made since the last {@link #start} or change
     * @param unknownAsks quick re-asks spent on an unknown mergeability
     */
    public record Cadence(long quietSince, int step, int unknownAsks) {

        /** The top of the cadence: the switch turned on, the head moved, or an Auto-fix turn ended. */
        public static Cadence start(long now) {
            return new Cadence(now, 0, 0);
        }

        /**
         * The cadence after a poll: back to the top when it found a change, else one step on, counting a quick
         * re-ask when mergeability was {@code unknown}.
         */
        public Cadence after(boolean changed, boolean unknown, long now) {
            if (changed) {
                return start(now);
            }
            return new Cadence(quietSince, step + 1, unknown ? unknownAsks + 1 : unknownAsks);
        }

        /** The wait before the next poll, before {@link #stretch}. */
        public Duration delay(boolean pending, boolean unknown, long now) {
            if (unknown && unknownAsks < MAX_UNKNOWN_ASKS) {
                return UNKNOWN_RETRY;
            }
            if (step < LADDER.length) {
                return LADDER[step];
            }
            long quiet = Math.max(0, now - quietSince);
            if (pending && quiet < HOUR) {
                return PENDING;
            }
            if (quiet >= 6 * HOUR) {
                return QUIET_SIX_HOURS;
            }
            return quiet >= HOUR ? QUIET_HOUR : IDLE;
        }
    }

    /**
     * The factor every planned interval is multiplied by so that, polled at those intervals, all watches together
     * stay under {@link #HOURLY_CEILING} requests an hour; {@code 1} when they already do.
     */
    public static double stretch(Collection<Duration> planned) {
        double perHour = 0;
        for (Duration d : planned) {
            perHour += (double) HOUR / Math.max(1_000, d.toMillis());
        }
        return perHour <= HOURLY_CEILING ? 1 : perHour / HOURLY_CEILING;
    }

    /** {@code d} lengthened by {@code factor} (at least 1). */
    public static Duration stretched(Duration d, double factor) {
        return factor <= 1 ? d : Duration.ofMillis((long) Math.ceil(d.toMillis() * factor));
    }

    /**
     * The requests Auto-fix made in the last hour, across every watch: the hard bound under {@link #stretch}'s
     * estimate. Not thread-safe; kept on the FX thread.
     */
    public static final class Budget {

        private final ArrayDeque<Long> sent = new ArrayDeque<>();

        /** Counts one request made at {@code now}. */
        public void record(long now) {
            drop(now);
            sent.addLast(now);
        }

        /** How many requests the last hour holds. */
        public int lastHour(long now) {
            drop(now);
            return sent.size();
        }

        /** The earliest time a request may be made: {@code now}, or when the oldest of a full hour falls out. */
        public long nextAllowed(long now) {
            drop(now);
            if (sent.size() < HOURLY_CEILING) {
                return now;
            }
            return sent.peekFirst() + HOUR;
        }

        private void drop(long now) {
            while (!sent.isEmpty() && sent.peekFirst() <= now - HOUR) {
                sent.removeFirst();
            }
        }
    }

    /** Why a host's watches are waiting. */
    public enum WaitReason {
        NONE,
        /** GitHub's primary rate limit, until its reset. */
        RATE_LIMIT,
        /** A secondary limit, a 429, or no answer: backing off. */
        BACKOFF
    }

    /**
     * What every watch on one forge host waits for after a poll there failed.
     *
     * @param until when polling the host may start again (epoch milliseconds); {@code 0} when it need not wait
     * @param failures failed polls in a row
     * @param reason why it waits
     */
    public record HostWait(long until, int failures, WaitReason reason) {

        public static final HostWait NONE = new HostWait(0, 0, WaitReason.NONE);

        /** Whether the host's watches must still wait at {@code now}. */
        public boolean waiting(long now) {
            return reason != WaitReason.NONE && now < until;
        }

        /**
         * The wait after a poll with {@code outcome}: none after an answer (or a pull request that is gone); until
         * {@code resetAt} plus a margin after GitHub's primary limit when its reset is known; else the next step of
         * the back-off.
         */
        public HostWait after(PrWatchAnswer.Outcome outcome, long resetAt, long now) {
            return switch (outcome) {
                case OK, GONE -> NONE;
                case PRIMARY_LIMIT ->
                    resetAt > 0
                            ? new HostWait(
                                    Math.max(resetAt, now) + RESET_MARGIN.toMillis(),
                                    failures + 1,
                                    WaitReason.RATE_LIMIT)
                            : backoff(now);
                case SECONDARY_LIMIT, FAILED -> backoff(now);
            };
        }

        private HostWait backoff(long now) {
            Duration d = BACKOFF[Math.min(failures, BACKOFF.length - 1)];
            return new HostWait(now + d.toMillis(), failures + 1, WaitReason.BACKOFF);
        }
    }
}
