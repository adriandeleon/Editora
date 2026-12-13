package com.editora.ui;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * MANUAL PROBE (opt-in, {@code @Tag("probe")}): what Compact density costs the transcript (P12 of
 * docs/ade-redesign-proposals-2026-12-12.md); the numbers are in docs/ade-ui-design.md ("Density and reading width").
 * A 5,000-entry chat in a 900×700 window with the ADE's sheets, its root in Comfortable or in Compact
 * ({@code ade-compact}): 1,000 reply chunks streamed into it (P2's stream probe), then 200 scroll steps from its start.
 * Prints the median of 7 rounds after 3 warm-up rounds, the modes alternating: wall time, FX-thread CPU and allocation, and layout time in
 * pulses. Run against the base branch too (the class is ignored there, so both rows read as Comfortable).
 *
 * <p>Run: {@code mvn test -Dtest=AdeDensityProbeTest -Dgroups=probe -Dade.density.probe=true}
 */
@Tag("probe")
@Tag("fx")
class AdeDensityProbeTest {

    private static final int ROUNDS = 7;
    private static final int WARM = 3;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    @Timeout(1200)
    void streamAndScrollInComfortableAndCompact() throws Exception {
        Assumptions.assumeTrue(Boolean.getBoolean("ade.density.probe"), "opt-in: -Dade.density.probe=true");
        // The two modes alternate round by round, so the JIT's warm-up and the machine's load fall on both alike.
        List<List<long[]>> stream = List.of(new ArrayList<>(), new ArrayList<>());
        List<List<long[]>> scroll = List.of(new ArrayList<>(), new ArrayList<>());
        for (int round = 0; round < WARM + ROUNDS; round++) {
            for (int mode = 0; mode < 2; mode++) {
                long[][] r = round(mode == 1);
                if (round >= WARM) {
                    stream.get(mode).add(r[0]);
                    scroll.get(mode).add(r[1]);
                }
            }
        }
        for (int mode = 0; mode < 2; mode++) {
            String name = mode == 1 ? "compact" : "comfortable";
            print(name + " stream 1,000 chunks", stream.get(mode));
            print(name + " scroll 200 steps", scroll.get(mode));
        }
    }

    private static void print(String what, List<long[]> runs) {
        System.out.printf(
                "PROBE %-32s wall %4d ms  cpu %4d ms  alloc %4d MB  layout %4d / %3d ms%n",
                what,
                median(runs, 0) / 1_000_000,
                median(runs, 1) / 1_000_000,
                median(runs, 2) / (1024 * 1024),
                median(runs, 3) / 1_000_000,
                median(runs, 4) / 1_000_000);
    }

    private static long median(List<long[]> runs, int i) {
        long[] v = runs.stream().mapToLong(r -> r[i]).toArray();
        Arrays.sort(v);
        return v[v.length / 2];
    }

    /** One round in a fresh window: {stream, scroll}, each {wall, cpu, alloc, layout sum, longest layout} in ns/bytes. */
    private long[][] round(boolean compact) throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscriptCostFxTest.fill(model, 0, 1_250);
        AtomicLong fxThread = new AtomicLong();
        long[] layoutSum = {0};
        long[] layoutMax = {0};
        long[] layoutStart = {0};
        Object[] holder = new Object[2];
        FxTestSupport.runOnFx(() -> {
            fxThread.set(Thread.currentThread().threadId());
            AdeTranscript t = new AdeTranscript(model, location -> {});
            StackPane root = new StackPane(t);
            root.getStyleClass().add("ade-window");
            if (compact) {
                root.getStyleClass().add("ade-compact");
            }
            Scene scene = new Scene(root, 900, 700);
            scene.getStylesheets()
                    .addAll(
                            css("/com/editora/styles/ui-font.css"),
                            css("/com/editora/styles/app.css"),
                            css(AdeChrome.ADE_CSS));
            scene.addPreLayoutPulseListener(() -> layoutStart[0] = System.nanoTime());
            scene.addPostLayoutPulseListener(() -> {
                long d = System.nanoTime() - layoutStart[0];
                layoutSum[0] += d;
                layoutMax[0] = Math.max(layoutMax[0], d);
            });
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();
            t.attach();
            holder[0] = t;
            holder[1] = stage;
        });
        AdeTranscript view = (AdeTranscript) holder[0];
        OnFx.pulses(3);
        FxTestSupport.awaitFxCondition(() -> !view.rendering(), "the chat's renders");

        long[] stream = measure(fxThread.get(), layoutSum, layoutMax, () -> {
            FxTestSupport.runOnFx(() -> {
                model.add(new TranscriptEvent.Busy(true));
                model.add(new TranscriptEvent.UserPrompt("Stream a long answer", null, false));
            });
            for (int i = 0; i < 1_000; i += 10) {
                int from = i;
                FxTestSupport.runOnFx(() -> {
                    for (int k = from; k < from + 10; k++) {
                        model.add(new TranscriptEvent.AgentText(
                                (k % 40 == 39 ? "\n\n" : "") + "chunk " + k + " of the answer, with `code` in it. "));
                    }
                });
                OnFx.pulses(1);
            }
            FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Busy(false)));
            FxTestSupport.awaitFxCondition(() -> !view.rendering(), "the last render");
            OnFx.pulses(2);
        });

        FxTestSupport.runOnFx(() -> view.flow().showAsFirst(0));
        OnFx.pulses(3);
        long[] scroll = measure(fxThread.get(), layoutSum, layoutMax, () -> {
            for (int i = 0; i < 200; i++) {
                FxTestSupport.runOnFx(() -> view.flow().scrollYBy(120));
                OnFx.pulses(1);
            }
        });
        FxTestSupport.runOnFx(() -> ((Stage) holder[1]).close());
        return new long[][] {stream, scroll};
    }

    private interface Work {
        void run() throws Exception;
    }

    private static long[] measure(long fx, long[] layoutSum, long[] layoutMax, Work work) throws Exception {
        com.sun.management.ThreadMXBean mx = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        layoutSum[0] = 0;
        layoutMax[0] = 0;
        long cpu0 = mx.getThreadCpuTime(fx);
        long alloc0 = mx.getThreadAllocatedBytes(fx);
        long t0 = System.nanoTime();
        work.run();
        long wall = System.nanoTime() - t0;
        return new long[] {
            wall, mx.getThreadCpuTime(fx) - cpu0, mx.getThreadAllocatedBytes(fx) - alloc0, layoutSum[0], layoutMax[0]
        };
    }

    private static String css(String path) {
        return Objects.requireNonNull(AdeDensityProbeTest.class.getResource(path))
                .toExternalForm();
    }
}
