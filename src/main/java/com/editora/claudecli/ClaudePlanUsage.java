package com.editora.claudecli;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * The user's Claude plan usage limits, as the newest {@code rate_limit_event} of any Claude Code CLI Editora runs said
 * (an agent chat's or an AI action's; docs/ade-plan-usage.md). The limits are the account's, whichever chat asked, so
 * there is one store for the process ({@link #global}). Kept in memory only: until a CLI has answered once in this run,
 * {@link #latest} is null.
 *
 * <p>The figures come from the API's answer headers through the CLI, never from a second request: Editora reads no
 * token and calls no usage endpoint of its own. Thread-safe; listeners are told on the thread that observed the event
 * (a CLI's reader), so a UI listener hands the work to its own thread.
 */
public final class ClaudePlanUsage {

    private static final Logger LOG = Logger.getLogger(ClaudePlanUsage.class.getName());

    /** The 5-hour session window. */
    public static final String FIVE_HOUR = "five_hour";

    /** The weekly window over all models. */
    public static final String SEVEN_DAY = "seven_day";

    /** The server's status once a warning threshold is passed. */
    public static final String WARNING = "allowed_warning";

    /** The server's status at or past a limit. */
    public static final String REJECTED = "rejected";

    private static final ClaudePlanUsage GLOBAL = new ClaudePlanUsage(Clock.systemUTC());

    /**
     * One window of the plan's limits: {@code used} is the share used (0–1, past 1 when usage ran on over the cap),
     * {@code resetsAt} when the window starts over (null when not said), {@code status} the server's for it (empty
     * when not said), {@code threshold} the highest warning threshold passed (NaN for none).
     */
    public record Window(String id, double used, @Nullable Instant resetsAt, String status, double threshold) {

        /** Whether a warning threshold is passed (or the limit reached). */
        public boolean warning() {
            return status.equals(WARNING) || rejected() || (status.isEmpty() && !Double.isNaN(threshold));
        }

        /** Whether the window is at or past its limit. */
        public boolean rejected() {
            return status.equals(REJECTED);
        }

        /** Whether the window has started over by {@code now}: its figure no longer says what is used. */
        public boolean resetBy(Instant now) {
            Instant at = resetsAt;
            return at != null && !now.isBefore(at);
        }
    }

    /**
     * What the newest event said, when it was seen ({@code observedAt}): the {@code windows} in the CLI's order, the
     * {@code status} and the {@code limiting} window of the request that carried it, and the account's extra usage.
     */
    public record Snapshot(
            Instant observedAt,
            String status,
            String limiting,
            List<Window> windows,
            String overageStatus,
            boolean usingOverage) {

        /** The window {@code id}, or null when the account has none. */
        public @Nullable Window window(String id) {
            for (Window w : windows) {
                if (w.id().equals(id)) {
                    return w;
                }
            }
            return null;
        }

        /** Whether requests are refused now: the limit binding them is reached and no extra usage pays. */
        public boolean refused() {
            return status.equals(REJECTED);
        }

        /**
         * The window to name first: a refused one, else one past a warning, else the most used; among equals, the
         * first. Windows already reset by {@code now} come last. Null when there is none.
         */
        public @Nullable Window headline(Instant now) {
            Window best = null;
            for (Window w : windows) {
                if (best == null || rank(w, now) > rank(best, now)) {
                    best = w;
                }
            }
            return best;
        }

        private static double rank(Window w, Instant now) {
            if (w.resetBy(now)) {
                return -1;
            }
            return (w.rejected() ? 20 : w.warning() ? 10 : 0) + Math.min(w.used(), 9);
        }
    }

    private final Clock clock;
    private final List<Consumer<Snapshot>> listeners = new CopyOnWriteArrayList<>();
    private volatile @Nullable Snapshot latest;

    /** A store of its own (tests); the app uses {@link #global}. */
    public ClaudePlanUsage(Clock clock) {
        this.clock = clock;
    }

    /** The process's store. */
    public static ClaudePlanUsage global() {
        return GLOBAL;
    }

    /** The newest figures, or null before any CLI said them. */
    public @Nullable Snapshot latest() {
        return latest;
    }

    /**
     * Takes in an event: a complete one replaces every window; one with only the limiting window keeps the others
     * known. Listeners are told after.
     */
    public void observe(ClaudeStream.RateLimit e) {
        Snapshot next;
        synchronized (this) {
            List<Window> windows = new ArrayList<>();
            Snapshot before = latest;
            if (!e.complete() && before != null) {
                windows.addAll(before.windows());
            }
            for (ClaudeStream.LimitWindow w : e.windows()) {
                Window window = new Window(
                        w.id(),
                        Math.max(0, w.utilization()),
                        w.resetsAt() > 0 ? Instant.ofEpochSecond(w.resetsAt()) : null,
                        w.status(),
                        w.surpassedThreshold());
                int at = indexOf(windows, w.id());
                if (at >= 0) {
                    windows.set(at, window);
                } else {
                    windows.add(window);
                }
            }
            next = new Snapshot(
                    clock.instant(),
                    e.status(),
                    e.limiting(),
                    List.copyOf(windows),
                    e.overageStatus(),
                    e.usingOverage());
            latest = next;
        }
        for (Consumer<Snapshot> l : listeners) {
            try {
                l.accept(next);
            } catch (RuntimeException ex) {
                LOG.log(Level.WARNING, "plan usage listener failed", ex);
            }
        }
    }

    /** Tells {@code listener} each new snapshot; the returned action stops that. */
    public Runnable listen(Consumer<Snapshot> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    private static int indexOf(List<Window> windows, String id) {
        for (int i = 0; i < windows.size(); i++) {
            if (windows.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }
}
