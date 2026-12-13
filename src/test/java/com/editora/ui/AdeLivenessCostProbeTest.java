package com.editora.ui;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.sun.management.ThreadMXBean;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * What the ADE's liveness costs an idle window (P11 of docs/ade-redesign-proposals-2026-12-12.md; docs/ade-ui-design.md,
 * "Motion"): the sessions sidebar, a session header and a transcript, like the window's three regions, with 1 or 10
 * sessions working and nobody typing. For ten seconds of pulses it prints the FX thread's CPU time and allocation, the
 * frames with a scene change, the frames rendered and the pulses, each per 10 s, as {@code PERF-ADE-LIVENESS} lines.
 *
 * <p>It uses only what the window had before P11, so the same file measures the commit before it: an A/B is this
 * probe run on both. Opt-in, a timing probe: {@code -Dade.liveness.probe=true -Dtest=AdeLivenessCostProbeTest}.
 */
@Tag("probe")
@Tag("fx")
class AdeLivenessCostProbeTest {

    private static final long NOW = System.currentTimeMillis();

    /** Ten seconds at 60 pulses a second. */
    private static final int PULSES = 600;

    @BeforeAll
    static void boot() throws Exception {
        assumeTrue(Boolean.getBoolean("ade.liveness.probe"), "opt-in: -Dade.liveness.probe=true");
        FxTestSupport.bootToolkit();
    }

    private static final class Quiet implements AdeSessionList.Actions {
        @Override
        public void selected(@Nullable SessionRecord record) {}

        @Override
        public void open(SessionRecord record) {}

        @Override
        public void rename(SessionRecord record) {}

        @Override
        public void archive(SessionRecord record, boolean archived) {}

        @Override
        public void delete(SessionRecord record) {}

        @Override
        public void togglePin(SessionRecord record) {}

        @Override
        public void toggleUnread(SessionRecord record) {}

        @Override
        public void newSession() {}
    }

    private static final class StillHost implements AdeSessionHeader.Host {
        @Override
        public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {}

        @Override
        public void branchOf(Path folder, Consumer<String> done) {}

        @Override
        public void run(String id) {}
    }

    @Test
    @Timeout(300)
    void oneWorkingSessionShown() throws Exception {
        measure("one_working_shown", 1, true);
    }

    @Test
    @Timeout(300)
    void tenWorkingSessionsOneShown() throws Exception {
        measure("ten_working_shown", 10, true);
    }

    /** The case P11 adds most to: the chat shown is idle (no ticker spinner), ten others work in the background. */
    @Test
    @Timeout(300)
    void tenWorkingSessionsInTheBackground() throws Exception {
        measure("ten_working_background", 10, false);
    }

    /** As above under reduced motion (P11's setting): what is left is the commit before it. Skipped before P11. */
    @Test
    @Timeout(300)
    void tenWorkingSessionsInTheBackgroundReducedMotion() throws Exception {
        java.lang.reflect.Method set;
        try {
            set = Class.forName("com.editora.ui.AdeMotion").getDeclaredMethod("setReduceMotion", boolean.class);
        } catch (ReflectiveOperationException beforeP11) {
            return;
        }
        set.setAccessible(true);
        java.lang.reflect.Method reduce = set;
        FxTestSupport.runOnFx(() -> {
            try {
                reduce.invoke(null, true);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        try {
            measure("ten_working_background_reduced", 10, false);
        } finally {
            FxTestSupport.runOnFx(() -> {
                try {
                    reduce.invoke(null, false);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
        }
    }

    private static void measure(String name, int working, boolean shownWorks) throws Exception {
        TranscriptModel model = new TranscriptModel();
        Stage[] stage = new Stage[1];
        FxTestSupport.runOnFx(() -> {
            for (Window w : List.copyOf(Window.getWindows())) {
                w.hide(); // another class's window would charge its pulses to this one
            }
            List<SessionRecord> records = new ArrayList<>();
            for (int i = 1; i <= working; i++) {
                records.add(SessionRecord.create("claude", "/src/alpha", "working " + i, NOW - i * 60_000L)
                        .withStatus(SessionRecord.Status.WORKING));
            }
            for (int i = 1; i <= 5; i++) {
                records.add(SessionRecord.create("claude", "/src/alpha", "done " + i, NOW - (100 + i) * 60_000L)
                        .withStatus(SessionRecord.Status.DONE));
            }
            AdeSessionList list = new AdeSessionList(new Quiet(), null);
            list.setRecords(records);
            AdeSessionHeader header = new AdeSessionHeader(new StillHost());
            SessionRecord shown = shownWorks ? records.getFirst() : records.getLast();
            header.show(shown, Path.of("/src/alpha"));
            AdeTranscript transcript = new AdeTranscript(model, location -> {});
            BorderPane center = new BorderPane(transcript);
            center.setTop(header);
            BorderPane root = new BorderPane(center);
            list.setPrefWidth(320);
            root.setLeft(list);
            Scene scene = new Scene(root, 1100, 700);
            scene.getStylesheets().addAll(AdeChrome.sheets());
            stage[0] = new Stage();
            stage[0].setScene(scene);
            stage[0].show();
            transcript.attach();
            // The window's motion clock, where there is one (P11): the list's and the header's shared, as AdeSessions
            // gives them. By reflection, so the probe compiles on the commit before it.
            try {
                Object clock = AdeSessionList.class.getDeclaredMethod("motion").invoke(list);
                AdeSessionHeader.class
                        .getDeclaredMethod("setMotion", clock.getClass())
                        .invoke(header, clock);
            } catch (ReflectiveOperationException beforeP11) {
                // no clock: the commit before P11
            }
            AdeTranscriptCostFxTest.fill(model, 0, 6);
            if (shownWorks) {
                model.add(new TranscriptEvent.Busy(true));
                model.add(new TranscriptEvent.UserPrompt("Keep going", null, false));
            }
        });
        try {
            OnFx.pulses(180); // settle: the first renders, the CSS, the JIT's first look
            Scene scene = FxTestSupport.callOnFx(() -> stage[0].getScene());
            AtomicInteger pulses = new AtomicInteger();
            FxTestSupport.runOnFx(() -> scene.addPostLayoutPulseListener(pulses::incrementAndGet));
            AtomicInteger changed = changedFrameCounter(scene);
            AtomicInteger rendered = frameCounter(scene);
            long fx = FxTestSupport.callOnFx(() -> Thread.currentThread().threadId());
            ThreadMXBean mx = (ThreadMXBean) ManagementFactory.getThreadMXBean();
            long cpu0 = mx.getThreadCpuTime(fx);
            long alloc0 = mx.getThreadAllocatedBytes(fx);
            long t0 = System.nanoTime();
            OnFx.pulses(PULSES);
            double per10s = 10e9 / (System.nanoTime() - t0);
            long cpu = mx.getThreadCpuTime(fx) - cpu0;
            long alloc = mx.getThreadAllocatedBytes(fx) - alloc0;
            print(name + ".fx_cpu_ms_per_10s", cpu / 1e6 * per10s);
            print(name + ".fx_alloc_kb_per_10s", alloc / 1024.0 * per10s);
            print(name + ".changed_frames_per_10s", changed.get() * per10s);
            print(name + ".rendered_frames_per_10s", rendered.get() * per10s);
            print(name + ".pulses_per_10s", pulses.get() * per10s);
        } finally {
            FxTestSupport.runOnFx(() -> {
                model.add(new TranscriptEvent.Busy(false));
                stage[0].close();
            });
        }
    }

    private static void print(String name, double value) {
        System.out.printf(java.util.Locale.ROOT, "PERF-ADE-LIVENESS %s %.1f%n", name, value);
    }

    /** Pulses with a scene change: dirty nodes or dirty bits after layout (as {@code PerfBudgetFxTest} counts them). */
    private static AtomicInteger changedFrameCounter(Scene scene) throws Exception {
        AtomicInteger n = new AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            try {
                Field nodes = Scene.class.getDeclaredField("dirtyNodes");
                Field size = Scene.class.getDeclaredField("dirtyNodesSize");
                Field bits = Scene.class.getDeclaredField("dirtyBits");
                nodes.setAccessible(true);
                size.setAccessible(true);
                bits.setAccessible(true);
                scene.addPostLayoutPulseListener(() -> {
                    try {
                        if (nodes.get(scene) == null
                                || size.getInt(scene) > 0
                                || !((Set<?>) bits.get(scene)).isEmpty()) {
                            n.incrementAndGet();
                        }
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                });
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        return n;
    }

    /** Frames JavaFX rendered for {@code scene}. */
    private static AtomicInteger frameCounter(Scene scene) throws Exception {
        AtomicInteger n = new AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            try {
                Class<?> c = Class.forName("com.sun.javafx.perf.PerformanceTracker");
                Object tracker = c.getMethod("getSceneTracker", Scene.class).invoke(null, scene);
                Runnable count = n::incrementAndGet;
                c.getMethod("setOnRenderedFrameTask", Runnable.class).invoke(tracker, count);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        return n;
    }
}
