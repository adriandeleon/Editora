package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.scene.control.Tab;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.Stage;

import com.editora.activity.ActivitySampler;
import com.editora.activity.ActivitySnapshot;
import com.editora.activity.PluginTimings;
import com.editora.activity.UiLag;
import com.editora.plugin.PluginDescriptor;
import com.editora.plugin.PluginManager;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.process.RemoteProcess;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Owns a window's Activity tab: builds the {@link ActivityPane} the first time it is opened, samples only while
 * the tab is the one showing in a window that is not minimised, and carries out the pane's actions.
 *
 * <p>Sampling is one virtual thread, {@code activity-sample}: every {@link #SAMPLE_MILLIS} it takes an
 * {@link ActivitySnapshot} and hands it to the FX thread, which adds the windows' background tasks and the
 * plugins (FX-thread state) and updates the rows in place. Between samples it posts a heartbeat to the FX thread
 * every {@link #BEAT_MILLIS} to measure how late the UI thread answers. With the tab closed or hidden there is
 * no thread, no timer and no plugin timing at all.
 */
final class ActivityCoordinator {

    private static final Logger LOG = Logger.getLogger(ActivityCoordinator.class.getName());

    /** How often a sample is taken while the tab shows. */
    static final long SAMPLE_MILLIS = 2000;

    /** How often the UI thread's lag is measured while the tab shows. */
    static final long BEAT_MILLIS = 100;

    /** The thread name, which a test looks for to see that a hidden tab samples nothing. */
    static final String THREAD_NAME = "activity-sample";

    private final MainController mc;
    private final Supplier<ActivitySampler> samplers;
    private final UiLag lag = new UiLag();
    private @Nullable ActivityPane pane;
    private @Nullable Tab tab;
    private @Nullable Thread sampling;
    private @Nullable AutoCloseable pluginWatch;
    private boolean watchingStage;
    /** Bumped whenever sampling stops, so a sample already on its way to the FX thread is dropped. */
    private long generation;

    ActivityCoordinator(MainController mc) {
        this(mc, ActivitySampler::forThisProcess);
    }

    ActivityCoordinator(MainController mc, Supplier<ActivitySampler> samplers) {
        this.mc = mc;
        this.samplers = samplers;
    }

    /** The pane, built the first time it is asked for: a window that never opens Activity never builds it. */
    ActivityPane pane() {
        ActivityPane built = pane;
        if (built == null) {
            built = new ActivityPane(new PaneActions());
            built.setAttention(com.editora.session.AttentionStats.in(mc.config.getConfigDir())); // H12
            pane = built;
        }
        return built;
    }

    /**
     * {@code view.activity}: opens the window's Activity tab, or selects it. Sampling follows the tab: it runs
     * while the tab is selected and its window shown, and stops when the tab is closed.
     */
    void show() {
        Tab open = tab;
        if (open != null && mc.editorArea.contains(open)) {
            TabFocus.select(mc.editorArea, open);
            updateSampling();
            return;
        }
        pane().setFontScale(mc.config.getSettings().getFontZoom());
        Tab made = mc.addContentTab(pane(), true);
        made.getStyleClass().add("ui-surface-tab");
        tab = made;
        made.selectedProperty().addListener((o, was, now) -> updateSampling());
        made.tabPaneProperty().addListener((o, was, now) -> updateSampling());
        made.setOnClosed(e -> {
            if (tab == made) {
                tab = null;
            }
            updateSampling();
        });
        Stage stage = mc.stage;
        if (stage != null && !watchingStage) {
            watchingStage = true; // once per window, however often the tab is closed and opened again
            stage.iconifiedProperty().addListener((o, was, now) -> updateSampling());
            stage.showingProperty().addListener((o, was, now) -> updateSampling());
        }
        updateSampling();
    }

    /** Whether the tab is where the user can see it: open, selected, in a window that is shown and not minimised. */
    boolean visible() {
        Tab t = tab;
        Stage stage = mc.stage;
        return t != null
                && t.getTabPane() != null
                && t.isSelected()
                && (stage == null || (stage.isShowing() && !stage.isIconified()));
    }

    /** Starts or stops sampling to match {@link #visible()}. FX thread. */
    void updateSampling() {
        if (visible()) {
            startSampling();
        } else {
            stopSampling();
        }
    }

    /** Whether the sampling thread is running (tests). */
    boolean samplingForTest() {
        Thread t = sampling;
        return t != null && t.isAlive();
    }

    private void startSampling() {
        if (sampling != null) {
            return;
        }
        long gen = ++generation;
        pluginWatch = PluginTimings.watch();
        ActivitySampler sampler = samplers.get();
        sampling = Thread.ofVirtual().name(THREAD_NAME).start(() -> sampleLoop(sampler, gen));
    }

    private void stopSampling() {
        Thread t = sampling;
        if (t == null) {
            return;
        }
        generation++;
        sampling = null;
        t.interrupt();
        AutoCloseable watch = pluginWatch;
        pluginWatch = null;
        if (watch != null) {
            try {
                watch.close();
            } catch (Exception e) {
                LOG.log(Level.FINE, "plugin timing watch close", e);
            }
        }
    }

    private void sampleLoop(ActivitySampler sampler, long gen) {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                ActivitySnapshot snapshot;
                try {
                    snapshot = sampler.sample();
                } catch (RuntimeException e) {
                    LOG.log(Level.FINE, "Activity sample failed", e);
                    snapshot = null;
                }
                ActivitySnapshot landed = snapshot;
                if (landed != null) {
                    Platform.runLater(() -> {
                        if (gen == generation) {
                            apply(landed);
                        }
                    });
                }
                for (long waited = 0; waited < SAMPLE_MILLIS; waited += BEAT_MILLIS) {
                    long posted = System.nanoTime();
                    Platform.runLater(() -> {
                        long now = System.nanoTime();
                        lag.report(now - posted, now);
                    });
                    Thread.sleep(BEAT_MILLIS);
                }
            }
        } catch (InterruptedException e) {
            // stopped: the tab was hidden or closed
        }
    }

    /** Shows {@code snapshot} with the FX-thread state it leaves out: the windows' tasks and the plugins. */
    void apply(ActivitySnapshot snapshot) {
        List<ActivityRows.Node> groups = ActivityRows.build(
                snapshot,
                windowTasks(),
                runningPlugins(),
                PluginTimings.snapshot(),
                PluginTimings.since(),
                System.nanoTime(),
                System.currentTimeMillis());
        pane().show(snapshot, groups, lag);
    }

    private List<MainController> windows() {
        WindowManager wm = mc.windowManager;
        return wm == null ? List.of(mc) : wm.liveControllers();
    }

    private List<ActivityRows.WindowTasks> windowTasks() {
        List<ActivityRows.WindowTasks> out = new ArrayList<>();
        for (MainController window : windows()) {
            List<BackgroundTasks.Task> running = window.backgroundTasks().running();
            if (!running.isEmpty()) {
                out.add(new ActivityRows.WindowTasks(windowName(window), running));
            }
        }
        return out;
    }

    private static String windowName(MainController window) {
        Path root = window.projectRoot();
        Path folder = root == null ? null : root.getFileName();
        if (folder != null) {
            return folder.toString();
        }
        Stage stage = window.stage;
        String title = stage == null ? null : stage.getTitle();
        return title == null || title.isBlank() ? tr("activity.window") : title;
    }

    private List<ActivityRows.PluginName> runningPlugins() {
        PluginManager plugins = mc.pluginManager;
        if (plugins == null) {
            return List.of();
        }
        List<ActivityRows.PluginName> out = new ArrayList<>();
        for (PluginDescriptor d : plugins.descriptors()) {
            if (d.enabled() && plugins.running(d.id()) != null) {
                out.add(new ActivityRows.PluginName(d.id(), d.displayName()));
            }
        }
        return out;
    }

    // --- actions ---

    /** The question Stop asks before ending a process that can hold the user's work (CONF-12, Pauta 6.2.0). */
    static Confirm.Question stopQuestion(ActivityRows.Row row) {
        return new Confirm.Question(
                tr("activity.stop.title"), null, tr("activity.stop.message", row.name()), tr("activity.action.stop"));
    }

    private final class PaneActions implements ActivityPane.Actions {

        @Override
        public void stop(ActivityRows.Row row) {
            Process process = trackedProcess(row.pidValue());
            if (process == null) {
                mc.setStatus(tr("activity.status.gone", row.name()));
                return;
            }
            ProcessLabel label = row.label();
            boolean ask = label == null || label.kind().holdsUserWork();
            if (ask && !Confirm.ask(mc.stage, stopQuestion(row))) {
                return;
            }
            ProcessRegistry.killTree(process);
            mc.setStatus(tr("activity.status.stopped", row.name()));
        }

        @Override
        public void restart(ActivityRows.Row row) {
            ProcessLabel label = row.label();
            String serverId = label == null ? null : label.featureId();
            if (label == null || serverId == null || label.kind() != ProcessKind.LANGUAGE_SERVER) {
                notOffered("activity.notOffered.restart");
                return;
            }
            MainController owner = ownerOf(label.root());
            owner.lspCoordinator.restartServer(serverId);
            mc.setStatus(tr("activity.status.restarting", row.name()));
        }

        @Override
        public void cancel(ActivityRows.Row row) {
            BackgroundTasks.Task task = row.task();
            Runnable cancel = task == null ? null : task.cancel();
            if (cancel == null) {
                notOffered("activity.notOffered.cancel");
                return;
            }
            cancel.run();
            mc.setStatus(tr("activity.status.cancelled", row.name()));
        }

        @Override
        public void copyReport(String report) {
            copy(report);
            mc.setStatus(tr("activity.status.reportCopied"));
        }

        @Override
        public void copyCommandLine(ActivityRows.Row row) {
            if (row.commandLine().isBlank()) {
                return;
            }
            copy(row.commandLine());
            mc.setStatus(tr("activity.status.commandLineCopied"));
        }

        @Override
        public void notOffered(String messageKey) {
            mc.setStatus(tr(messageKey));
        }
    }

    /** The window whose project is {@code root}, else this one: the window that owns a language server. */
    private MainController ownerOf(@Nullable Path root) {
        if (root != null) {
            for (MainController window : windows()) {
                if (Objects.equals(window.projectRoot(), root)) {
                    return window;
                }
            }
        }
        return mc;
    }

    private static @Nullable Process trackedProcess(long pid) {
        for (ProcessRegistry.Tracked t : ProcessRegistry.tracked()) {
            if (t.process() instanceof RemoteProcess) {
                continue; // its pid is another machine's
            }
            try {
                if (t.process().pid() == pid) {
                    return t.process();
                }
            } catch (UnsupportedOperationException e) {
                // a remote process: never a local row
            }
        }
        return null;
    }

    private static void copy(String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }
}
