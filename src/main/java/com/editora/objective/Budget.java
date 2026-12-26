package com.editora.objective;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * What an objective may spend and what its runs have spent (O10). A limit of zero is no limit. Turns count each turn
 * of any of its runs that ended; minutes are run time, each run's turns added up, so two runs working at once spend
 * twice as fast; cost is what the agents report ({@code usage_update}), each run's own total added up. Tokens are not
 * a limit: the agents report how full the context is, which a compaction lowers, not what was spent.
 *
 * <p>Spent, the objective's prompts wait in the composer, and a turn that is running is stopped. Raising the limit
 * lets them go again.
 *
 * @param maxTurns turns its runs may take; 0 for no limit
 * @param maxMinutes minutes its runs may work; 0 for no limit
 * @param maxCost what its runs may cost, in the agents' currency (US dollars for those known); 0 for no limit
 * @param turns turns its runs took
 * @param workedMs how long its runs worked, added up (ms)
 * @param costs what each run reported it cost
 */
public record Budget(int maxTurns, int maxMinutes, double maxCost, int turns, long workedMs, List<RunCost> costs) {

    /** No limits, nothing spent. */
    public static final Budget NONE = new Budget(0, 0, 0, 0, 0, List.of());

    /** Highest limits: a typo of a few more digits is refused, not kept. */
    public static final int MOST_TURNS = 1000;

    public static final int MOST_MINUTES = 24 * 60;
    public static final double MOST_COST = 1000;

    /** The limits, as {@link #overrun} names them and message keys end. */
    public static final String TURNS = "turns";

    public static final String MINUTES = "minutes";
    public static final String COST = "cost";

    /**
     * What one run reported it cost.
     *
     * @param runId the run
     * @param total its cost so far, every report added up
     * @param last what it last reported: its agent's own running total, which a new agent process starts again
     */
    public record RunCost(String runId, double total, double last) {
        public RunCost {
            Objects.requireNonNull(runId, "runId");
            total = clean(total);
            last = clean(last);
        }
    }

    public Budget {
        maxTurns = Math.clamp(maxTurns, 0, MOST_TURNS);
        maxMinutes = Math.clamp(maxMinutes, 0, MOST_MINUTES);
        maxCost = Math.min(clean(maxCost), MOST_COST);
        turns = Math.max(0, turns);
        workedMs = Math.max(0, workedMs);
        costs = List.copyOf(costs);
    }

    private static double clean(double v) {
        return Double.isFinite(v) && v > 0 ? v : 0;
    }

    /** Whether any limit is set. */
    public boolean limited() {
        return maxTurns > 0 || maxMinutes > 0 || maxCost > 0;
    }

    /** What its runs cost, added up. */
    public double cost() {
        double sum = 0;
        for (RunCost c : costs) {
            sum += c.total();
        }
        return sum;
    }

    /** The limit spent, first of {@link #TURNS}, {@link #MINUTES}, {@link #COST}; null while none is. */
    public @Nullable String overrun() {
        return overrun(workedMs);
    }

    /** {@link #overrun()} had its runs worked {@code worked} ms. */
    public @Nullable String overrun(long worked) {
        if (maxTurns > 0 && turns >= maxTurns) {
            return TURNS;
        }
        if (maxMinutes > 0 && worked >= maxMinutes * 60_000L) {
            return MINUTES;
        }
        if (maxCost > 0 && cost() >= maxCost) {
            return COST;
        }
        return null;
    }

    /** How long its runs may still work, added up (ms); {@link Long#MAX_VALUE} with no minute limit. */
    public long msLeft() {
        return maxMinutes == 0 ? Long.MAX_VALUE : Math.max(0, maxMinutes * 60_000L - workedMs);
    }

    /** These limits, what was spent kept. */
    public Budget limits(int turnsLimit, int minutesLimit, double costLimit) {
        return new Budget(turnsLimit, minutesLimit, costLimit, turns, workedMs, costs);
    }

    /**
     * {@code ended} more turns and {@code ms} more of run {@code runId}'s time spent, and, when not null, the cost its
     * agent now {@code reports} (its own running total).
     */
    public Budget spent(String runId, int ended, long ms, @Nullable Double reports) {
        List<RunCost> next = costs;
        if (reports != null && Double.isFinite(reports) && reports >= 0) {
            next = new ArrayList<>(costs);
            RunCost was = null;
            for (RunCost c : costs) {
                if (c.runId().equals(runId)) {
                    was = c;
                }
            }
            if (was == null) {
                next.add(new RunCost(runId, reports, reports));
            } else {
                // Lower than it last said: its agent counts again from nothing (a new process), so all of it is new.
                double added = reports >= was.last() ? reports - was.last() : reports;
                RunCost now = new RunCost(runId, was.total() + added, reports);
                RunCost old = was;
                next.replaceAll(c -> c == old ? now : c);
            }
        }
        return new Budget(maxTurns, maxMinutes, maxCost, turns + Math.max(0, ended), workedMs + Math.max(0, ms), next);
    }
}
