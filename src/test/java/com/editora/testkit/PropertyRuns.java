package com.editora.testkit;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

/**
 * Runs a randomized model-based ("property") test: many generated cases, each a starting state and a list of
 * operations, checked against a plain model of what the code should do. No library: each case comes from one
 * {@link SplittableRandom} seed, so a failure is replayed from its seed alone.
 *
 * <p>Deterministic by default: the seeds are derived from a fixed base, so CI runs the same cases every time.
 *
 * <ul>
 *   <li>{@code -Deditora.propertySeed=<n>} runs only the case with seed {@code n} (the seed a failure printed);
 *   <li>{@code -Deditora.propertyCases=<k>} runs {@code k} cases instead of the test's default, to explore longer;
 *   <li>{@code -Deditora.propertyBase=<n>} derives the seeds from another base, for a different set of cases.
 * </ul>
 *
 * <p>A failing case is shrunk before it is reported: operations are dropped one at a time while the case still
 * fails, so the message shows the seed and the shortest operation list this simple pass finds.
 */
public final class PropertyRuns {

    /** The system property that replays one case by its seed. */
    public static final String SEED = "editora.propertySeed";

    /** The system property that sets how many cases each property runs. */
    public static final String CASES = "editora.propertyCases";

    /** The system property that moves the default seeds, to run cases CI never runs. */
    public static final String BASE = "editora.propertyBase";

    private static final long DEFAULT_BASE = 20261129L;

    private PropertyRuns() {}

    /**
     * One generated case.
     *
     * @param setup the starting state, as the failure message shows it
     * @param ops the operations, in order; the run must accept any sub-list of them (shrinking drops some)
     * @param run checks a list of operations against the model: null when they pass, else what went wrong
     */
    public record Case<T>(String setup, List<T> ops, Function<List<T>, @Nullable String> run) {}

    /**
     * Runs {@code defaultCases} cases (or the count {@link #CASES} gives, or the single case {@link #SEED} names),
     * each built by {@code generate} from its own random source, and fails with the first case that fails.
     */
    public static <T> void check(String property, int defaultCases, Function<SplittableRandom, Case<T>> generate) {
        String replay = System.getProperty(SEED);
        if (replay != null && !replay.isBlank()) {
            runCase(property, Long.parseLong(replay.trim()), generate);
            return;
        }
        int cases = Integer.getInteger(CASES, defaultCases);
        long base = Long.getLong(BASE, DEFAULT_BASE) ^ property.hashCode();
        SplittableRandom seeds = new SplittableRandom(base);
        for (int i = 0; i < cases; i++) {
            runCase(property, seeds.nextLong(), generate);
        }
    }

    private static <T> void runCase(String property, long seed, Function<SplittableRandom, Case<T>> generate) {
        Case<T> c = generate.apply(new SplittableRandom(seed));
        String failure = safely(c, c.ops());
        if (failure == null) {
            return;
        }
        List<T> shortest = shrink(c, c.ops());
        String shortFailure = safely(c, shortest);
        throw new AssertionError(property
                + " failed for seed " + seed
                + " (replay: -D" + SEED + "=" + seed + ")"
                + "\n  setup: " + c.setup()
                + "\n  ops (" + c.ops().size() + "): " + c.ops()
                + "\n  shortest failing ops (" + shortest.size() + "): " + shortest
                + "\n  failure: " + (shortFailure != null ? shortFailure : failure));
    }

    /** Runs the ops, turning an exception from the code under test into a failure. */
    private static <T> @Nullable String safely(Case<T> c, List<T> ops) {
        try {
            return c.run().apply(ops);
        } catch (RuntimeException | AssertionError e) {
            return e.toString();
        }
    }

    /** Drops one operation at a time while the case still fails, until no single drop keeps it failing. */
    private static <T> List<T> shrink(Case<T> c, List<T> ops) {
        List<T> current = new ArrayList<>(ops);
        boolean progress = true;
        while (progress) {
            progress = false;
            for (int i = current.size() - 1; i >= 0; i--) {
                List<T> candidate = new ArrayList<>(current);
                candidate.remove(i);
                if (safely(c, candidate) != null) {
                    current = candidate;
                    progress = true;
                }
            }
        }
        return current;
    }
}
