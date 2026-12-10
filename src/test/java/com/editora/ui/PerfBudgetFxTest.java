package com.editora.ui;

import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.editor.EditorBuffer;
import com.sun.management.ThreadMXBean;
import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The per-pull-request performance gate: budgets for the hot paths that the November 2026 review found had
 * regressed unnoticed (rendered frames per keystroke +88 %, heap per tab ×2). {@code scripts/perf-ab.sh} measures
 * time, which is too noisy for a shared CI runner; everything asserted here is a <em>count</em> — frames the scene
 * had a change to draw for ({@link #changedFrameCounter}),
 * bytes the FX thread allocated, live heap and scene nodes per tab, buffers still reachable, timers still
 * registered — so it holds on any machine and fails the pull request that adds the work rather than the release
 * that ships it. Each value is printed as a {@code PERF-BUDGET} line; {@code -Dperf.budget.jfr=<directory>} also
 * records the typing window with JFR to find what a change added.
 *
 * <p>The suite runs many test classes in one JVM, and a window one of them leaves open keeps laying out and
 * rendering on the same FX thread. Each test here first hides every window that is not its own
 * ({@link #hideOtherWindows}), so the gate measures this window's work and not what an earlier class left behind.
 *
 * <p>Each budget is the value measured on master when it was set, plus headroom for run-to-run variation (noted
 * beside it). A change that needs a higher budget raises it in the same pull request and says why there, with the
 * {@code perf-ab.sh} table for the affected mode ({@code docs/performance.md}, "Per-change check"). Lowering a budget
 * after an improvement is welcome: it locks the gain in.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PerfBudgetFxTest {

    // ---------------------------------------------------------------- budgets (see the class comment)

    // Measured on master at 2026-11-24 (dcbd393f4), Linux, headless, two runs each: the ranges in the comments.

    /**
     * Frames with a scene change to draw, per paced keystroke in a 2,000-line Java file (measured 1.020–1.025 on Linux,
     * 1.045–1.080 on macOS CI). Rendered frames, which this counted until November 2026, measured 1.05 or 1.24–1.45 on
     * the same macOS commit depending on the runner: see {@link #changedFrameCounter}.
     */
    static final double TYPING_FRAMES_PER_KEY = 1.25;
    /**
     * Kilobytes the FX thread allocates per paced keystroke, warm JIT (measured 1,957–1,968 in December 2026, once the
     * caret position stopped laying out the window; 2,362–2,366 in November; 6,760–7,230 before the Flowless fork
     * 0.7.4-editora.1 stopped re-splicing the size tree of every dirty-but-unchanged cell on each layout pass). Most
     * of it is spent inside the key event itself, rebuilding the edited line's cell and applying CSS to its nodes.
     */
    static final double TYPING_FX_ALLOC_KB_PER_KEY = 2_400;
    /**
     * Layout passes of the window's root per paced keystroke (measured 0.000). Typing lays out the editor, whose
     * layout stops at the tab's content (an unmanaged node, so a layout root); nothing above it changes size. A
     * {@code Label.setText} anywhere else in the window asks every ancestor up to the root for a layout pass, size
     * change or not: the caret position did so on every key until it was given a {@link SteadyLabelBox}.
     */
    static final double TYPING_ROOT_LAYOUTS_PER_KEY = 0.05;
    /** Frames with a change a focused, untouched editor draws in 10 s: the caret blink, nothing else (measured 20–21). */
    static final double IDLE_FRAMES_PER_10S = 24;
    /** Live heap per open tab of a 20–60 KB Java source, in MB (measured 3.26–3.50). */
    static final double TABS_HEAP_MB_PER_TAB = 4.0;
    /** Scene-graph nodes per open tab (measured 319.75). */
    static final double TABS_SCENE_NODES_PER_TAB = 355;

    /** The idle window: 600 pulses, ten seconds at 60 a second. */
    private static final int IDLE_PULSES = 600;

    private static final Path SRC = Path.of("src/main/java/com/editora");

    /**
     * The Java text {@link #openJava} repeats: a frozen copy of v0.29.0's {@code EditorBuffer.java}, so a refactor of
     * that file no longer changes what these budgets measure (the split halved it).
     */
    static final Path FIXTURE = Path.of("src/perf/fixtures/EditorBuffer-v0.29.0.java.txt");

    private FxWindowFixture fx;
    private Path work;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        work = Files.createTempDirectory("editora-perf-budget");
        // Mermaid's tool probe and the Markdown linter answer on their own schedule; neither is a hot path here.
        fx = FxWindowFixture.create(Files.createTempDirectory("editora-fx-test"), shared -> {
            shared.getSettings().setMermaidSupport(false);
            shared.getSettings().setMarkdownLint(false);
        });
    }

    @BeforeEach
    void measureOnlyThisWindow() throws Exception {
        report("other_windows_hidden", hideOtherWindows(), Double.NaN);
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    // ---------------------------------------------------------------- typing

    @Test
    void typingStaysWithinItsFrameAndAllocationBudget() throws Exception {
        EditorBuffer b = openJava(2000);
        FxTestSupport.runOnFx(() -> {
            CodeArea a = b.getFocusedArea();
            a.requestFocus();
            int par = a.getParagraphs().size() / 2;
            a.moveTo(par, a.getParagraphLength(par));
            a.requestFollowCaret();
        });
        settle(1000);
        typeAndMeasure(b, "typing");
    }

    /**
     * Vim mode's insert mode is the editor's own typing: the layer in front of the keymap only notes each character
     * (for {@code .} and counts), so the same budget holds.
     */
    @Test
    void typingInVimsInsertModeKeepsTheSameBudget() throws Exception {
        EditorBuffer b = openJava(2000);
        com.editora.config.ConfigManager config = FxTestSupport.field(fx.controller, "config");
        FxTestSupport.runOnFx(() -> {
            config.getSettings().setVimMode(true);
            fx.controller.onSettingsApplied(config.getSettings());
            CodeArea a = b.getFocusedArea();
            a.requestFocus();
            int par = a.getParagraphs().size() / 2;
            a.moveTo(par, 0);
            a.requestFollowCaret();
            fireRaw(a, 'A'); // append at the line's end: insert mode
        });
        settle(1000);
        try {
            assertEquals(
                    com.editora.vim.VimMode.INSERT,
                    FxTestSupport.callOnFx(() -> fx.controller.vim.engine().mode()));
            typeAndMeasure(b, "vim_insert");
        } finally {
            FxTestSupport.runOnFx(() -> {
                config.getSettings().setVimMode(false);
                fx.controller.onSettingsApplied(config.getSettings());
            });
        }
    }

    /** Types 300 warm-up keys and 200 measured ones at a fast typist's pace, and holds them to the typing budgets. */
    private void typeAndMeasure(EditorBuffer b, String label) throws Exception {
        // Warm-up: the JIT, the first highlight of the edited region, the first completion probe.
        for (int i = 0; i < 300; i++) {
            char ch = (char) ('a' + (i % 26));
            FxTestSupport.runOnFx(() -> fireRaw(b.getFocusedArea(), ch));
        }
        settle(3000);
        // Measured before the JIT has compiled what the keys run, the allocation is the compiler's backlog, not the
        // editor's: interpreted or C1 code has no escape analysis. C1 alone measured 3.3 MB a key for these 2.0, and
        // a full test run on a loaded 24-core machine 9.6 MB, with the headless pixel copy (pixelCopyKbPerFrame)
        // still uncompiled at 38 MB a frame after 500 keys: C2's queue, starved of CPU, had not reached them.
        boolean jitCaughtUp = awaitJitCaughtUp(b, label);

        int keys = 200;
        AtomicInteger pulses = pulseCounter();
        AtomicInteger frames = changedFrameCounter();
        AtomicInteger rendered = frameCounter();
        AtomicInteger rootLayouts = rootLayoutCounter();
        long alloc0 = fxAllocated();
        Recording jfr = startJfr();
        for (int i = 0; i < keys; i++) {
            char ch = (i % 9 == 8) ? ' ' : (char) ('a' + (i % 26));
            FxTestSupport.runOnFx(() -> fireRaw(b.getFocusedArea(), ch));
            // Four pulses, ~60 ms: ~16 keys/s, a fast typist. Pacing by pulses, not by the clock, keeps each key
            // laid out and rendered before the next one on a runner of any speed.
            OnFx.pulses(4);
        }
        OnFx.pulses(90); // ~1.5 s: the debounced work of the last keys lands inside the window
        double framesPerKey = frames.get() / (double) keys;
        double pulsesPerKey = pulses.get() / (double) keys;
        long allocated = fxAllocated() - alloc0;
        // Not the editor's work: the headless platform's copy of each rendered frame to its screen (pixelCopyKb).
        double copyKbPerKey = rendered.get() * pixelCopyKbPerFrame() / keys;
        double allocKbPerKey = allocated / 1024.0 / keys - copyKbPerKey;
        double rootLayoutsPerKey = rootLayouts.get() / (double) keys;
        stopJfr(jfr, label);
        FxTestSupport.runOnFx(b::markClean); // so closing it later asks nothing
        report(label + ".frames_per_key", framesPerKey, TYPING_FRAMES_PER_KEY);
        // Reported, not budgeted: on a slow macOS runner JavaFX renders unchanged frames as well (changedFrameCounter).
        report(label + ".rendered_frames_per_key", rendered.get() / (double) keys, Double.NaN);
        // Pulses are reported, not budgeted: the caret blink keeps a focused editor pulsing at the display rate.
        report(label + ".pulses_per_key", pulsesPerKey, Double.NaN);
        report(label + ".fx_alloc_kb_per_key", allocKbPerKey, TYPING_FX_ALLOC_KB_PER_KEY);
        report(label + ".headless_pixel_copy_kb_per_key", copyKbPerKey, Double.NaN);
        report(label + ".root_layouts_per_key", rootLayoutsPerKey, TYPING_ROOT_LAYOUTS_PER_KEY);
        assertWithin("frames with a scene change per keystroke", framesPerKey, TYPING_FRAMES_PER_KEY);
        assertWithin(
                "layout passes of the window's root per keystroke (a node whose text changes on every key belongs in"
                        + " an unmanaged layout root, as SteadyLabelBox does for Ln/Col: fix that, do not raise this)",
                rootLayoutsPerKey,
                TYPING_ROOT_LAYOUTS_PER_KEY);
        Assumptions.assumeTrue(
                jitCaughtUp,
                "the JIT never caught up with the typing (see the " + label + ".jit line): the FX thread's allocation"
                        + " measured " + allocKbPerKey + " KB a key, the compiler's backlog rather than the editor's");
        assertWithin("KB the FX thread allocates per keystroke", allocKbPerKey, TYPING_FX_ALLOC_KB_PER_KEY);
    }

    /** How long {@link #awaitJitCaughtUp} types more warm-up keys for, at most. */
    private static final long JIT_WAIT_NANOS = 120_000_000_000L;

    /**
     * KB a frame's headless pixel copy allocates at most once C2 has compiled it: measured 0, and up to 56 just after
     * it was compiled; uncompiled, 38,000.
     */
    private static final double COMPILED_PIXEL_COPY_KB_PER_FRAME = 1024;

    /** Checks in a row with nothing queued after which C2 is taken to have compiled what the typing runs. */
    private static final int JIT_EMPTY_CHECKS = 5;

    /**
     * Types more warm-up keys, 30 at a time and taken out again so the measured line stays as it was, until the JIT
     * has caught up with them: nothing waits in its compile queues ({@link JitState}), and the headless pixel copy,
     * the hottest loop on the FX thread, is compiled. Usually at once. The pixel copy alone may stay slow with the
     * queues empty: in a JVM that ran other classes first (a full {@code ./mvnw test}), another byte order seen by
     * {@code asIntBuffer} keeps C2 from removing its allocation (docs/performance.md), and that cost is taken out of the
     * measurement, so {@link #JIT_EMPTY_CHECKS} empty checks in a row end the wait too. True when the JIT caught up;
     * false when this JVM never compiles with C2 (C1 only, a full code cache) or the queues did not drain in time.
     */
    private boolean awaitJitCaughtUp(EditorBuffer b, String label) throws Exception {
        long start = System.nanoTime();
        int rounds = 0;
        int empty = 0;
        while (true) {
            JitState jit = JitState.now();
            double copy = pixelCopyKbPerFrame();
            empty = jit.caughtUp() ? empty + 1 : 0;
            if (rounds == 0) {
                System.out.printf("PERF-BUDGET %s.jit_first %s pixel_copy_kb_per_frame=%.1f%n", label, jit, copy);
            }
            boolean compiled = jit.caughtUp() && copy <= COMPILED_PIXEL_COPY_KB_PER_FRAME;
            // Without C2 (-XX:TieredStopAtLevel=1) nothing will change: no use waiting.
            if (compiled
                    || empty >= JIT_EMPTY_CHECKS
                    || !jit.optimizing()
                    || System.nanoTime() - start > JIT_WAIT_NANOS) {
                report(label + ".jit_wait_rounds", rounds, Double.NaN);
                System.out.printf("PERF-BUDGET %s.jit %s pixel_copy_kb_per_frame=%.1f%n", label, jit, copy);
                return jit.caughtUp();
            }
            int round = 30;
            for (int i = 0; i < round; i++) {
                char ch = (i % 9 == 8) ? ' ' : (char) ('a' + (i % 26));
                FxTestSupport.runOnFx(() -> fireRaw(b.getFocusedArea(), ch));
                OnFx.pulses(1);
            }
            FxTestSupport.runOnFx(() -> {
                CodeArea a = b.getFocusedArea();
                a.deleteText(a.getCaretPosition() - round, a.getCaretPosition());
            });
            settle(500);
            rounds++;
        }
    }

    // ---------------------------------------------------------------- idle

    @Test
    void anIdleEditorDoesAlmostNothing() throws Exception {
        EditorBuffer b = openJava(2000);
        FxTestSupport.runOnFx(() -> b.getFocusedArea().requestFocus());
        settle(5000);
        AtomicInteger pulses = pulseCounter();
        AtomicInteger frames = changedFrameCounter();
        AtomicInteger rendered = frameCounter();
        AtomicInteger rootLayouts = rootLayoutCounter();
        long alloc0 = fxAllocated();
        long t0 = System.nanoTime();
        OnFx.pulses(IDLE_PULSES);
        // Per 10 s of the clock, not of pulses: the caret blinks on the clock, and a slow runner's pulses run late.
        double per10s = 10e9 / (System.nanoTime() - t0);
        double framesPer10s = frames.get() * per10s;
        double allocatedMb = (fxAllocated() - alloc0) / 1048576.0; // before the copy is measured: it allocates
        double copyMb = rendered.get() * pixelCopyKbPerFrame() / 1024.0;
        report("idle.fx_alloc_mb_per_10s", (allocatedMb - copyMb) * per10s, Double.NaN);
        report("idle.frames_per_10s", framesPer10s, IDLE_FRAMES_PER_10S);
        report("idle.rendered_frames_per_10s", rendered.get() * per10s, Double.NaN);
        // Pulses are reported, not budgeted: RichTextFX's caret blink keeps a focused CodeArea pulsing at the
        // display rate (a bare one does ~62 a second), so extra work would not show as extra pulses. Frames do.
        report("idle.pulses_per_10s", pulses.get() * per10s, Double.NaN);
        assertWithin("frames with a scene change an idle editor draws in 10 s", framesPer10s, IDLE_FRAMES_PER_10S);
    }

    // ---------------------------------------------------------------- tabs

    @Test
    void tabsKeepToTheirMemoryBudgetAndLeaveNothingBehindWhenClosed() throws Exception {
        // Open and close one file first, so what every Java tab shares (the grammar, caches, pools) is in the
        // baseline whichever test ran before this one.
        openJava(200);
        runCommand("buffer.closeAll");
        settle(2000);
        int receivers0 = pulseReceiverCount();
        double heap0 = liveMb();
        int nodes0 =
                FxTestSupport.callOnFx(() -> countNodes(tabPane().getScene().getRoot()));
        List<Path> files = new ArrayList<>();
        Path dir = Files.createTempDirectory(work, "tabs");
        for (Path p : mediumSources(8)) {
            Path dst = dir.resolve(p.getFileName());
            Files.copy(p, dst);
            files.add(dst);
        }
        List<WeakReference<EditorBuffer>> refs = new ArrayList<>();
        for (Path f : files) {
            openPath(f);
            waitLoaded();
            refs.add(new WeakReference<>(active()));
        }
        settle(3000);
        int tabs = files.size();
        double heapPerTab = (liveMb() - heap0) / tabs;
        double nodesPerTab =
                (FxTestSupport.callOnFx(() -> countNodes(tabPane().getScene().getRoot())) - nodes0) / (double) tabs;
        report("tabs.heap_mb_per_tab", heapPerTab, TABS_HEAP_MB_PER_TAB);
        report("tabs.scene_nodes_per_tab", nodesPerTab, TABS_SCENE_NODES_PER_TAB);
        runCommand("buffer.closeAll");
        settle(3000);
        liveMb();
        long alive = refs.stream().filter(r -> r.get() != null).count();
        int receivers = pulseReceiverCount();
        report("tabs.buffers_reachable_after_close", alive, 0);
        report("tabs.pulse_receivers_added", receivers - receivers0, 0);
        assertEquals(
                0,
                alive,
                "a closed tab's EditorBuffer is still reachable: something (a listener, a static cache, a timer)"
                        + " holds it, and every tab opened leaks its document and scene graph");
        assertWithin("MB of live heap per open tab", heapPerTab, TABS_HEAP_MB_PER_TAB);
        assertWithin("scene nodes per open tab", nodesPerTab, TABS_SCENE_NODES_PER_TAB);
        if (receivers0 >= 0) {
            assertTrue(
                    receivers <= receivers0,
                    "closing every tab left " + (receivers - receivers0) + " more AnimationTimer/pulse receivers"
                            + " registered than before they opened: each one runs on every pulse for good");
        }
    }

    // ---------------------------------------------------------------- isolation

    /**
     * A window another test class left open is not charged to this one. In CI's Linux shard, three main windows left
     * by earlier classes, one laying out a Settings page on every pulse, made the FX thread allocate 10–72 MB per
     * keystroke instead of 7 and failed the typing budget on every pull request whose shard put it after them.
     */
    @Test
    void aWindowAnotherTestLeftOpenIsNotCharged() throws Exception {
        Stage[] other = new Stage[1];
        FxTestSupport.runOnFx(() -> {
            other[0] = new Stage();
            other[0].setScene(new Scene(new StackPane(new ChurningRegion()), 200, 100));
            other[0].show();
        });
        try {
            OnFx.pulses(5);
            long a0 = fxAllocated();
            OnFx.pulses(30);
            double before = (fxAllocated() - a0) / 1048576.0;
            assertTrue(
                    before >= 15,
                    "the left-open window allocates a megabyte per pulse, so it would be charged: " + before + " MB");

            assertTrue(hideOtherWindows() >= 1, "the left-open window is hidden");
            OnFx.pulses(5);
            a0 = fxAllocated();
            OnFx.pulses(30);
            double after = (fxAllocated() - a0) / 1048576.0;
            report("isolation.other_window_mb_per_30_pulses", after, 3);
            assertTrue(after < 3, "a hidden window still costs the FX thread " + after + " MB in 30 pulses");
        } finally {
            FxTestSupport.runOnFx(() -> other[0].hide());
        }
    }

    /**
     * The frame budgets count pulses with a scene change, not rendered frames ({@link #changedFrameCounter}). That
     * count must still see real work: none while nothing changes, one per pulse while something changes every pulse.
     */
    @Test
    void theFrameCountSeesEveryChangeAndNothingElse() throws Exception {
        Stage[] stage = new Stage[1];
        Rectangle[] box = new Rectangle[1];
        FxTestSupport.runOnFx(() -> {
            box[0] = new Rectangle(20, 20);
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(box[0]), 200, 100));
            stage[0].show();
        });
        try {
            OnFx.pulses(10);
            AtomicInteger changes = changedFrameCounter(stage[0].getScene());
            OnFx.pulses(30);
            assertEquals(0, changes.get(), "an untouched scene has no change to draw");

            AnimationTimer grow = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    box[0].setWidth(box[0].getWidth() % 100 + 1);
                }
            };
            FxTestSupport.runOnFx(grow::start);
            int before = changes.get();
            OnFx.pulses(30);
            FxTestSupport.runOnFx(grow::stop);
            int counted = changes.get() - before;
            assertTrue(counted >= 28, "a scene changed on every pulse has a change to draw in each: " + counted);
        } finally {
            FxTestSupport.runOnFx(() -> stage[0].hide());
        }
    }

    /** Lays itself out again on every pulse and allocates a megabyte each time: a window that never settles. */
    private static final class ChurningRegion extends Region {
        @SuppressWarnings("unused")
        private byte[] sink = new byte[0];

        @Override
        protected void layoutChildren() {
            sink = new byte[1 << 20];
            Platform.runLater(this::requestLayout);
        }
    }

    /**
     * Hides every showing window that is neither this test's window nor owned by it (its popups stay), and says how
     * many it hid. A hidden window's scene leaves the pulse, so its layout and rendering stop costing the FX thread.
     */
    private int hideOtherWindows() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Window mine = tabPane().getScene().getWindow();
            List<Window> others = Window.getWindows().stream()
                    .filter(w -> w.isShowing() && !ownedBy(w, mine))
                    .toList();
            others.forEach(Window::hide);
            return others.size();
        });
    }

    private static boolean ownedBy(@org.jspecify.annotations.Nullable Window w, Window mine) {
        while (w != null) {
            if (w == mine) {
                return true;
            }
            w = w instanceof Stage s ? s.getOwner() : w instanceof PopupWindow p ? p.getOwnerWindow() : null;
        }
        return false;
    }

    // ---------------------------------------------------------------- helpers (as in src/perf's PerfProbe)

    /**
     * With {@code -Dperf.budget.jfr=<directory>}, records the measured window with JFR's "profile" settings (CPU and
     * allocation samples), to find what a change added: {@code jfr print --events jdk.ObjectAllocationSample}.
     */
    private static jdk.jfr.@org.jspecify.annotations.Nullable Recording startJfr() throws Exception {
        if (System.getProperty("perf.budget.jfr") == null) {
            return null;
        }
        Recording r = new Recording(Configuration.getConfiguration("profile"));
        r.start();
        return r;
    }

    private static void stopJfr(jdk.jfr.@org.jspecify.annotations.Nullable Recording r, String name) throws Exception {
        if (r == null) {
            return;
        }
        r.stop();
        Path dir = Path.of(System.getProperty("perf.budget.jfr"));
        Files.createDirectories(dir);
        Path out = dir.resolve(name + ".jfr");
        r.dump(out);
        r.close();
        System.out.println("PERF-BUDGET JFR recording: " + out.toAbsolutePath());
    }

    /**
     * The live heap: read straight after a collection. Read after pulses instead, it counted the garbage of the
     * frames they rendered, which on a JVM running the headless platform's pixel copy unoptimised is 37-40 MB a frame
     * ({@code PerfBudgetFxTest.pixelCopyKbPerFrame}).
     */
    private static double liveMb() throws Exception {
        for (int i = 0; i < 5; i++) {
            OnFx.pulses(10);
            System.gc();
        }
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() / 1048576.0;
    }

    private static int countNodes(Node n) {
        int c = 1;
        if (n instanceof Parent p) {
            for (Node k : p.getChildrenUnmodifiable()) {
                c += countNodes(k);
            }
        }
        return c;
    }

    private static void report(String key, double value, double budget) {
        System.out.printf("PERF-BUDGET %s=%.3f budget=%.3f%n", key, value, budget);
    }

    private static void assertWithin(String what, double value, double budget) {
        assertTrue(
                value <= budget,
                String.format(
                        "%s: %.3f, over its budget of %.3f. Find what the change added to this path (docs/performance.md,"
                                + " \"Per-change check\"); raise the budget in PerfBudgetFxTest only with the reason and"
                                + " the perf-ab.sh table in the pull request.",
                        what, value, budget));
    }

    private EditorBuffer openJava(int lines) throws Exception {
        List<String> unit = Files.readAllLines(FIXTURE);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines; i++) {
            sb.append(unit.get(i % unit.size())).append('\n');
        }
        Path f = Files.createTempDirectory(work, "doc").resolve("Sample" + lines + ".java");
        Files.writeString(f, sb.toString());
        openPath(f);
        waitLoaded();
        EditorBuffer b = active();
        OnFx.untilHighlightAndFoldsSettled(b);
        settle(2000);
        return b;
    }

    private static List<Path> mediumSources(int n) throws Exception {
        try (var st = Files.walk(SRC)) {
            return st.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> p.toFile().length() > 20_000 && p.toFile().length() < 60_000)
                    .sorted()
                    .limit(n)
                    .toList();
        }
    }

    private void openPath(Path f) throws Exception {
        FxTestSupport.runOnFx(() -> FxTestSupport.call(
                FxTestSupport.field(fx.controller, "fileWorkflows"), "openPath", new Class<?>[] {Path.class}, f));
    }

    private void runCommand(String id) throws Exception {
        FxTestSupport.runOnFx(() -> FxTestSupport.call(
                FxTestSupport.field(fx.controller, "registry"), "run", new Class<?>[] {String.class}, id));
    }

    private EditorBuffer active() throws Exception {
        return FxTestSupport.callOnFx(
                () -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {}));
    }

    private TabPane tabPane() {
        return FxTestSupport.field(fx.controller, "tabPane");
    }

    private void waitLoaded() throws Exception {
        FxTestSupport.awaitFxCondition(
                () -> {
                    EditorBuffer b =
                            (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {});
                    return b != null && !b.isLoading() && b.getFocusedArea().getLength() > 0;
                },
                "the opened file to load");
    }

    /** Lets roughly {@code ms} pass in FX pulses (60 a second), so what was debounced has run. */
    private static void settle(long ms) throws Exception {
        OnFx.pulses((int) (ms * 60 / 1000));
    }

    private static void fireRaw(CodeArea area, char ch) {
        Event.fireEvent(
                area, new KeyEvent(KeyEvent.KEY_TYPED, String.valueOf(ch), "", null, false, false, false, false));
    }

    /** Times the window's root is marked for a layout pass: once per pulse that lays it out. */
    private AtomicInteger rootLayoutCounter() throws Exception {
        AtomicInteger n = new AtomicInteger();
        FxTestSupport.runOnFx(() -> tabPane()
                .getScene()
                .getRoot()
                .needsLayoutProperty()
                .addListener((o, was, now) -> {
                    if (now) {
                        n.incrementAndGet();
                    }
                }));
        return n;
    }

    private AtomicInteger pulseCounter() throws Exception {
        AtomicInteger n = new AtomicInteger();
        FxTestSupport.runOnFx(() -> tabPane().getScene().addPostLayoutPulseListener(n::incrementAndGet));
        return n;
    }

    /**
     * Pulses that hand the render thread a change to draw: the scene has dirty nodes, or dirty bits of its own, once
     * layout is done. That is the work Editora asks for, and what the frame budgets count.
     *
     * <p>Not the frames JavaFX rendered ({@link #frameCounter}). On a slow macOS runner (an Apple M1 virtual machine,
     * three cores) JavaFX also renders frames with nothing in them changed. A trace of the dirty nodes in every pulse
     * of the typing window found about 700 pulses after the keys' own with nothing dirty. The rendered count still
     * came out 0.25–0.4 a key higher than on a quick runner, which rendered 1.05 a key on the same commit. A budget on
     * rendered frames failed or passed by runner. Changed frames measured 1.045–1.080 on both.
     *
     * <p>A scene whose dirty list overflowed drops it ({@code dirtyNodes == null}) and synchronizes the whole tree, so
     * that counts as a change too. By reflection: the fields are private, and the tests run on the classpath.
     */
    private AtomicInteger changedFrameCounter() throws Exception {
        return changedFrameCounter(FxTestSupport.callOnFx(() -> tabPane().getScene()));
    }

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
                        boolean changed = nodes.get(scene) == null
                                || size.getInt(scene) > 0
                                || !((Set<?>) bits.get(scene)).isEmpty();
                        if (changed) {
                            n.incrementAndGet();
                        }
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                });
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("cannot read the scene's dirty state on this JavaFX", e);
            }
        });
        return n;
    }

    /** Frames the scene actually rendered (the render pass, not just pulses), via JavaFX's PerformanceTracker. */
    private AtomicInteger frameCounter() throws Exception {
        AtomicInteger n = new AtomicInteger();
        // By reflection: the test compile sees javafx.graphics as a module that does not export com.sun.javafx.perf;
        // the tests run on the classpath, where it is reachable.
        FxTestSupport.runOnFx(() -> {
            try {
                Class<?> c = Class.forName("com.sun.javafx.perf.PerformanceTracker");
                Object tracker = c.getMethod("getSceneTracker", Scene.class)
                        .invoke(null, tabPane().getScene());
                Runnable count = n::incrementAndGet;
                c.getMethod("setOnRenderedFrameTask", Runnable.class).invoke(tracker, count);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("cannot count rendered frames on this JavaFX", e);
            }
        });
        return n;
    }

    /**
     * KB that JavaFX's headless platform allocates on the FX thread to copy one rendered frame of this window to its
     * screen, measured now, to take out of what the FX thread allocated. {@code HeadlessWindow.blit} calls
     * {@code ByteBuffer.asIntBuffer()} once per pixel: C2 optimises that away and it costs nothing, but a JVM whose
     * C2 has not compiled the method (or gave up on it) runs it allocating about 48 bytes a pixel, 37-40 MB a frame.
     * PR #2109's CI shard 1 met such a JVM and measured 41 MB per keystroke for typing it did not change; running
     * the method in the interpreter ({@code -XX:CompileCommand=exclude,com/sun/glass/ui/headless/HeadlessWindow.blit})
     * reproduces it. The copy is the test platform's, not the editor's, so it is not part of the budget. Measured
     * with the same method in the same JVM, after the window it corrects for: 0 elsewhere than the headless platform.
     */
    private double pixelCopyKbPerFrame() throws Exception {
        Scene scene = FxTestSupport.callOnFx(() -> tabPane().getScene());
        return FxTestSupport.callOnFx(() -> {
            Window window = scene.getWindow();
            int width = (int) Math.round(scene.getWidth() * window.getRenderScaleX());
            int height = (int) Math.round(scene.getHeight() * window.getRenderScaleY());
            // This window's own: the copy is of a whole frame, one call, as the platform's is. A smaller copy of
            // its own can run in another compiled state than the platform's long loop (measured: interpreted at
            // 48 bytes a pixel while the frames cost nothing).
            Object headless = null;
            for (Object w : (List<?>) Class.forName("com.sun.glass.ui.Window")
                    .getMethod("getWindows")
                    .invoke(null)) {
                if (!w.getClass().getName().equals("com.sun.glass.ui.headless.HeadlessWindow")) {
                    continue;
                }
                Object view = w.getClass().getMethod("getView").invoke(w);
                if (view != null
                        && (int) view.getClass().getMethod("getWidth").invoke(view) == width
                        && (int) view.getClass().getMethod("getHeight").invoke(view) == height) {
                    headless = w;
                    break;
                }
            }
            if (headless == null) {
                return 0.0; // a real platform: the frame goes to the screen without a copy on this thread
            }
            Object app = Class.forName("com.sun.glass.ui.Application")
                    .getMethod("GetApplication")
                    .invoke(null);
            Object pixels = app.getClass()
                    .getMethod("createPixels", int.class, int.class, IntBuffer.class)
                    .invoke(app, width, height, IntBuffer.allocate(width * height));
            Method blit = headless.getClass().getDeclaredMethod("blit", Class.forName("com.sun.glass.ui.Pixels"));
            blit.setAccessible(true);
            blit.invoke(headless, pixels); // its next frame draws over it
            ThreadMXBean mx = (ThreadMXBean) ManagementFactory.getThreadMXBean();
            long id = Thread.currentThread().threadId();
            int calls = 3;
            long a0 = mx.getThreadAllocatedBytes(id);
            for (int i = 0; i < calls; i++) {
                blit.invoke(headless, pixels);
            }
            return (mx.getThreadAllocatedBytes(id) - a0) / 1024.0 / calls;
        });
    }

    private static long fxAllocated() throws Exception {
        long id = FxTestSupport.callOnFx(() -> Thread.currentThread().threadId());
        return ((ThreadMXBean) ManagementFactory.getThreadMXBean()).getThreadAllocatedBytes(id);
    }

    /** AnimationTimers and other pulse receivers registered with the toolkit, or -1 where this JavaFX hides them. */
    private static int pulseReceiverCount() {
        try {
            Object tk = Class.forName("com.sun.javafx.tk.Toolkit")
                    .getMethod("getToolkit")
                    .invoke(null);
            Object primary = tk.getClass().getMethod("getPrimaryTimer").invoke(tk);
            Class<?> c = primary.getClass();
            while (c != null && !c.getName().endsWith("AbstractPrimaryTimer")) {
                c = c.getSuperclass();
            }
            if (c == null) {
                return -1;
            }
            Field n = c.getDeclaredField("receiversLength");
            n.setAccessible(true);
            return (int) n.get(primary);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }
}
