package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.activity.ActivitySampler;
import com.editora.activity.ActivityText;
import com.editora.activity.ProcessTree;
import com.editora.browser.ChatBrowsers;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What each session of an ADE window costs (T6 of docs/ade-ide-tools.md, D5): the window's sampler of Editora's
 * processes, grouped by session ({@link AdeSessionActivity}), and the last result.
 *
 * <p>The sampler runs only while something shows it: a session's Activity popover or the window's list of all
 * sessions ({@link #watch}). Then it is one virtual thread, {@value #THREAD_NAME}, which samples every
 * {@link ActivityCoordinator#SAMPLE_MILLIS} (the Activity tab's rate) and hands the sample to the FX thread, where it is
 * grouped. With nothing shown there is no thread and no timer. A sidebar row's tooltip ({@link #rowTip}) never starts
 * it: it says the last figure while that is fresh, else asks for one sample (at most one at a time, and none while one
 * is fresh), which costs one walk of the process table off the FX thread. FX thread.
 */
final class AdeSessionCosts {

    private static final Logger LOG = Logger.getLogger(AdeSessionCosts.class.getName());

    /** Opens the shown session's Activity popover, from the header's ⋯ menu. */
    static final String SESSION = "ade.session.activity";

    /** Opens the window's list of every session by memory, heaviest first (in Jump To…'s commands). */
    static final String ALL = "ade.activity.all";

    /** The sampling thread's name, which a test looks for to see that nothing samples while nothing shows. */
    static final String THREAD_NAME = "ade-activity-sample";

    /** What the window gives: its sessions and their folders, the Terminal pane's shells, and Release. FX thread. */
    interface Host {
        /** The sessions run in this window, the shown ones included, each with the folder it works in. */
        List<AdeSessionActivity.Session> sessions();

        /** The Terminal pane's local shells by pid, with the folder each was opened for. */
        Map<Long, Path> shellPids();

        /** A session's title, as the sidebar lists it. */
        String titleOf(String id);

        /** Why session {@code id} has nothing to release now, or null when Release can act. */
        @Nullable
        String whyNotRelease(String id);

        /** Releases what session {@code id} holds while idle: null when done, else why not. */
        @Nullable
        String release(String id);

        /** Shows session {@code id} and selects its row (a row of the window's list). */
        void show(String id);
    }

    private final Host host;
    /** Takes one sample of the process tree; any thread, one call at a time. */
    private final Supplier<ProcessTree> sampler;

    private final LongSupplier clock;
    private final long rateMillis;

    /** What shows the figures now; the sampler runs while it holds any. */
    private final Set<Object> viewers = new HashSet<>();

    private final List<Consumer<AdeSessionActivity.Result>> listeners = new ArrayList<>();
    private @Nullable Thread sampling;
    /** Bumped whenever sampling stops, so a sample already on its way to the FX thread is dropped. */
    private long generation;
    /** Whether a single sample for a row's tooltip is on its way. */
    private boolean once;

    private AdeSessionActivity.@Nullable Result last;
    /** When {@link #last} was sampled ({@link #clock}, nanoseconds). */
    private long lastAt;

    private boolean disposed;
    /** Samples taken (tests). */
    private int samples;

    AdeSessionCosts(Host host) {
        this(host, appSampler(), System::nanoTime, ActivityCoordinator.SAMPLE_MILLIS);
    }

    AdeSessionCosts(Host host, Supplier<ProcessTree> sampler, LongSupplier clock, long rateMillis) {
        this.host = host;
        this.sampler = sampler;
        this.clock = clock;
        this.rateMillis = rateMillis;
    }

    /** The Activity tab's sampler, made on the first sample, one call at a time. */
    private static Supplier<ProcessTree> appSampler() {
        return new Supplier<>() {
            private @Nullable ActivitySampler made;

            @Override
            public synchronized ProcessTree get() {
                ActivitySampler s = made;
                if (s == null) {
                    s = ActivitySampler.forThisProcess();
                    made = s;
                }
                return s.sample().processes();
            }
        };
    }

    // --- who shows it --------------------------------------------------------------------------------------------

    /** {@code viewer} shows the figures: the sampler runs, and the last result reaches {@code listener} now. */
    void watch(Object viewer, Consumer<AdeSessionActivity.Result> listener) {
        if (disposed) {
            return;
        }
        viewers.add(viewer);
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
        AdeSessionActivity.Result known = last;
        if (known != null) {
            listener.accept(known);
        }
        if (sampling == null) {
            long gen = ++generation;
            sampling = Thread.ofVirtual().name(THREAD_NAME).start(() -> loop(gen));
        }
    }

    /** {@code viewer} no longer shows them: with none left the sampler stops. */
    void unwatch(Object viewer, Consumer<AdeSessionActivity.Result> listener) {
        viewers.remove(viewer);
        listeners.remove(listener);
        if (viewers.isEmpty()) {
            stop();
        }
    }

    private void stop() {
        Thread t = sampling;
        if (t != null) {
            generation++;
            sampling = null;
            t.interrupt();
        }
    }

    /** The window closes: sampling stops for good. */
    void dispose() {
        disposed = true;
        viewers.clear();
        listeners.clear();
        stop();
    }

    private void loop(long gen) {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                ProcessTree tree = sampleOrNull();
                if (tree != null) {
                    Platform.runLater(() -> {
                        if (gen == generation) {
                            landed(tree);
                        }
                    });
                }
                Thread.sleep(rateMillis);
            }
        } catch (InterruptedException e) {
            // stopped: nothing shows the figures any more
        }
    }

    private @Nullable ProcessTree sampleOrNull() {
        try {
            return sampler.get();
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "ADE activity sample failed", e);
            return null;
        }
    }

    /** One sample, grouped by this window's sessions as they are now, and shown. FX thread. */
    void landed(ProcessTree tree) {
        if (disposed) {
            return;
        }
        samples++;
        AdeSessionActivity.Result result =
                AdeSessionActivity.group(tree, host.sessions(), host.shellPids(), ChatBrowsers.chatsWithTabs());
        last = result;
        lastAt = clock.getAsLong();
        for (Consumer<AdeSessionActivity.Result> l : List.copyOf(listeners)) {
            l.accept(result);
        }
    }

    // --- the sidebar row's tooltip -------------------------------------------------------------------------------

    /**
     * What a row's tooltip says of session {@code id}'s cost: the last figure, given to {@code show} now. When there is
     * none or it is older than the sampling rate, one sample is asked for off the FX thread (unless one is on its way
     * or the sampler runs) and {@code show} gets the new words when it lands. It never starts the sampler.
     */
    void rowTip(String id, Consumer<String> show) {
        AdeSessionActivity.Result known = last;
        boolean fresh = known != null && clock.getAsLong() - lastAt < rateMillis * 1_000_000L;
        show.accept(known == null ? tr("ade.activity.tip.measuring") : tipWords(known.of(id)));
        if (fresh || sampling != null || disposed) {
            if (sampling != null && !fresh) {
                listenOnce(id, show); // the running sampler's next sample says it
            }
            return;
        }
        listenOnce(id, show);
        if (once) {
            return;
        }
        once = true;
        Thread.ofVirtual().name(THREAD_NAME + "-once").start(() -> {
            ProcessTree tree = sampleOrNull();
            Platform.runLater(() -> {
                once = false;
                if (tree != null) {
                    landed(tree);
                }
            });
        });
    }

    /** {@code show} gets session {@code id}'s words from the next result, once. */
    private void listenOnce(String id, Consumer<String> show) {
        listeners.add(new Consumer<>() {
            @Override
            public void accept(AdeSessionActivity.Result r) {
                listeners.remove(this);
                show.accept(tipWords(r.of(id)));
            }
        });
    }

    /** A session's cost in a line, for its row's tooltip and the window's list. */
    static String tipWords(AdeSessionActivity.Usage u) {
        if (!u.holds()) {
            return tr("ade.activity.tip.none");
        }
        String own = u.ownBytes() < 0
                ? tr("ade.activity.tip.sharedOnly", ActivityText.bytes(u.sharedBytes()))
                : tr("ade.activity.tip.uses", ActivityText.bytes(u.ownBytes()), ActivityText.percent(u.ownCpu()));
        return u.ownBytes() >= 0 && u.sharedBytes() >= 0
                ? tr("ade.activity.tip.andShared", own, ActivityText.bytes(u.sharedBytes()))
                : own;
    }

    // --- for the popovers ----------------------------------------------------------------------------------------

    Host host() {
        return host;
    }

    /** The last result, or null before any sample. */
    AdeSessionActivity.@Nullable Result last() {
        return last;
    }

    /** Whether the sampling thread is running (tests). */
    boolean samplingForTest() {
        Thread t = sampling;
        return t != null && t.isAlive();
    }

    /** Samples grouped so far (tests). */
    int samplesForTest() {
        return samples;
    }
}
