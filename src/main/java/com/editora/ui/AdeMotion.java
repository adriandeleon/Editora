package com.editora.ui;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.LongSupplier;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import org.jspecify.annotations.Nullable;

/**
 * The ADE window's motion (P11 of docs/ade-redesign-proposals-2026-12-12.md, "Liveness you can feel";
 * docs/ade-ui-design.md, "Motion"): one calm pulse on what works, a flash on a background session's row when it finishes
 * or starts waiting, and a short fade as something new appears. It is the one place the window's motion starts from,
 * so that all of it follows one switch: under reduced motion (the ADE's own setting, {@link #setReduceMotion}, or the
 * system's, {@link Motion#reduced}) nothing moves, fades or flashes, and the end state shows at once.
 *
 * <p>What runs while the agent works shares one {@link Clock} per window: a single {@link Timeline} at {@link #FRAME},
 * whatever the number of rows that pulse or flash. It runs only while something pulses or flashes and the window shows,
 * not iconified; it stops by itself otherwise. A one-off arrival ({@link #appear}) is a {@link Motion.Animation} of at
 * most {@link #APPEAR}, which ends on its own. FX thread.
 */
final class AdeMotion {

    /**
     * How often the window's clock writes the pulse and the flashes: 12.5 a second. A slow pulse needs no more (each step
     * moves the opacity by at most 0.07), and each frame it writes is one the window renders: at 20 a second, a window
     * whose only motion was the pulse spent 2.6 times the FX thread's idle time (AdeLivenessCostProbeTest).
     */
    static final Duration FRAME = Duration.millis(80);

    /** One beat of the pulse: dim and back, calm. */
    static final long PULSE_MILLIS = 2_400;

    /** The pulse's dimmest opacity; its brightest is 1. */
    static final double PULSE_LOW = 0.35;

    /** A flash rises for this long, holds for {@link #FLASH_HOLD_MILLIS}, then fades for {@link #FLASH_FALL_MILLIS}. */
    static final long FLASH_RISE_MILLIS = 150;

    static final long FLASH_HOLD_MILLIS = 450;
    static final long FLASH_FALL_MILLIS = 900;

    /** A flash's whole length. */
    static final long FLASH_MILLIS = FLASH_RISE_MILLIS + FLASH_HOLD_MILLIS + FLASH_FALL_MILLIS;

    /** How long something new takes to appear: under the 150 ms the proposal allows. */
    static final Duration APPEAR = Duration.millis(140);

    /** How far, in pixels, a rising arrival (the decision dock) comes up from. */
    static final double RISE = 6;

    /** The steps a pulse or a flash level is rounded to: a write that would not change what shows is not made. */
    private static final double STEPS = 64;

    /** Settings' "Reduce motion in the ADE" (adeReduceMotion). */
    private static boolean reduceSetting;

    /** A test's answer for the system's reduced-motion setting; null: ask the system. */
    private static @Nullable Boolean systemForTest;

    /** Every live clock, held weakly: a change to reduced motion stops them all at once. */
    private static final Set<Clock> CLOCKS = Collections.newSetFromMap(new WeakHashMap<>());

    /** The arrivals running now, held weakly: reduced motion turned on ends them where they end. */
    private static final Set<Arrival> ARRIVING = Collections.newSetFromMap(new WeakHashMap<>());

    private static boolean listening;

    /** Arrivals started, for tests: under reduced motion none starts. */
    private static int appearsStarted;

    private AdeMotion() {}

    /** Whether the ADE's motion is off: its own setting is on, or the system asks for reduced motion. */
    static boolean reduced() {
        if (reduceSetting) {
            return true;
        }
        Boolean forTest = systemForTest;
        return forTest != null ? forTest : Motion.reduced();
    }

    /** Settings' "Reduce motion in the ADE" changed (or was read): turned on, what moves now stops, settled. FX thread. */
    static void setReduceMotion(boolean on) {
        if (on == reduceSetting) {
            return;
        }
        reduceSetting = on;
        motionChanged();
    }

    /** The setting as last given (tests). */
    static boolean reduceMotionSetting() {
        return reduceSetting;
    }

    /** A test's stand-in for the system's reduced-motion setting (null: ask the system again). FX thread. */
    static void setSystemReducedForTest(@Nullable Boolean reduced) {
        systemForTest = reduced;
        motionChanged();
    }

    /** Reduced motion may have changed: every clock asks again whether it runs, every arrival ends if it must. */
    private static void motionChanged() {
        boolean reduced = reduced();
        if (reduced) {
            for (Arrival a : List.copyOf(ARRIVING)) {
                a.stop();
                Motion.ended(a);
                a.atEnd(); // where it ends: shown, in its place
            }
        }
        for (Clock clock : List.copyOf(CLOCKS)) {
            clock.update();
        }
    }

    /** Follows the system's reduced-motion setting from the first clock or arrival on. */
    private static void listen() {
        if (listening) {
            return;
        }
        listening = true;
        try {
            Platform.getPreferences().reducedMotionProperty().addListener((obs, was, now) -> motionChanged());
        } catch (RuntimeException | LinkageError noToolkit) {
            // No preferences on this platform: the setting never changes.
        }
    }

    /** Whether {@code window} can be seen: showing and, for a stage, not iconified. */
    static boolean visible(@Nullable Window window) {
        return window != null && window.isShowing() && !(window instanceof Stage s && s.isIconified());
    }

    /**
     * Shows {@code node}, new on screen, with a short fade (and, when {@code rise}, a rise of {@link #RISE} px); under
     * reduced motion, or in a window that cannot be seen, it shows at once. Never moves anything else: opacity and the
     * translate do not lay anything out. FX thread.
     */
    static void appear(Node node, boolean rise) {
        Scene scene = node.getScene();
        if (reduced() || (scene != null && !visible(scene.getWindow()))) {
            node.setOpacity(1);
            node.setTranslateY(0);
            return;
        }
        listen();
        appearsStarted++;
        Arrival arrival = new Arrival(node, rise);
        node.setOpacity(0);
        node.setTranslateY(rise ? RISE : 0);
        ARRIVING.add(arrival);
        Motion.start(arrival); // through Motion, so the system's reduced motion ends it too
    }

    /**
     * A node's short fade in (and rise): eased out over {@link #APPEAR}, ending shown in its place. A
     * {@link Motion.Animation}, as every animation of the app is, so it starts through {@link Motion#start}.
     */
    private static final class Arrival extends Motion.Animation {
        private final Node node;
        private final boolean rise;
        private long startNanos = -1;

        Arrival(Node node, boolean rise) {
            this.node = node;
            this.rise = rise;
        }

        @Override
        public void handle(long now) {
            if (startNanos < 0) {
                startNanos = now;
            }
            double t = Math.min(1, (now - startNanos) / 1e6 / APPEAR.toMillis());
            double eased = 1 - (1 - t) * (1 - t); // ease out
            node.setOpacity(eased);
            if (rise) {
                node.setTranslateY(RISE * (1 - eased));
            }
            if (t >= 1) {
                stop();
                Motion.ended(this);
                atEnd();
            }
        }

        @Override
        protected void atEnd() {
            node.setOpacity(1);
            node.setTranslateY(0);
            ARRIVING.remove(this);
        }
    }

    /** Arrivals started so far (tests). */
    static int appearsStarted() {
        return appearsStarted;
    }

    /** Arrivals running now (tests). */
    static int arriving() {
        return ARRIVING.size();
    }

    /** The pulse's opacity at {@code millis} into its clock: 1 at a beat's start, {@link #PULSE_LOW} halfway. Pure. */
    static double pulseLevel(long millis) {
        double phase = (Math.floorMod(millis, PULSE_MILLIS)) / (double) PULSE_MILLIS;
        double wave = 0.5 + 0.5 * Math.cos(2 * Math.PI * phase); // 1 → 0 → 1
        return round(PULSE_LOW + (1 - PULSE_LOW) * wave);
    }

    /**
     * A flash's strength {@code millis} after it began: up over {@link #FLASH_RISE_MILLIS}, held, then down to 0 at
     * {@link #FLASH_MILLIS}; 0 before and after. Pure.
     */
    static double flashLevel(long millis) {
        if (millis < 0 || millis >= FLASH_MILLIS) {
            return 0;
        }
        if (millis < FLASH_RISE_MILLIS) {
            return round(Math.sin(Math.PI / 2 * millis / FLASH_RISE_MILLIS));
        }
        long fall = millis - FLASH_RISE_MILLIS - FLASH_HOLD_MILLIS;
        if (fall <= 0) {
            return 1;
        }
        double t = fall / (double) FLASH_FALL_MILLIS;
        return round(0.5 + 0.5 * Math.cos(Math.PI * t));
    }

    private static double round(double level) {
        return Math.round(level * STEPS) / STEPS;
    }

    /**
     * The one clock of an ADE window: a single {@link Timeline} that tells what moves ({@link Client}s: the sidebar's
     * working rows, the header's state pill, the rows that flash) where they are, every {@link #FRAME}. It runs while a
     * client wants it, the window it follows ({@link #follow}) can be seen and motion is not reduced; otherwise it stops,
     * so a hidden or minimised window, or one where nothing works, costs nothing. A client holds what it draws: the clock
     * holds no node, so a list cell let go is not kept. FX thread.
     */
    static final class Clock {

        /** Something that moves on the clock. */
        interface Client {
            /** One frame, {@code nowMillis} on the clock's time; false once it has nothing more to move. */
            boolean frame(long nowMillis);

            /** Motion stopped for it (reduced, taken off the clock, the clock disposed): its end state, now. */
            void settle();
        }

        private final Timeline timeline = new Timeline(new KeyFrame(FRAME, e -> frame()));

        private final Set<Client> clients = new LinkedHashSet<>();
        private final InvalidationListener windowState = o -> update();
        private @Nullable Window window;
        private boolean disposed;

        /** The time, in milliseconds (a test seam). */
        LongSupplier millis = () -> System.nanoTime() / 1_000_000;

        /** The time the clock shows while a shot is taken; null: it runs. */
        private @Nullable Long frozenAt;

        /** Frames written (tests). */
        private int frames;

        Clock() {
            timeline.setCycleCount(Timeline.INDEFINITE);
            CLOCKS.add(this);
            listen();
        }

        /** Follows {@code w}: the clock runs only while it can be seen. FX thread. */
        void follow(@Nullable Window w) {
            if (w == window) {
                return;
            }
            Window was = window;
            if (was != null) {
                was.showingProperty().removeListener(windowState);
                if (was instanceof Stage s) {
                    s.iconifiedProperty().removeListener(windowState);
                }
            }
            window = w;
            if (w != null) {
                w.showingProperty().addListener(windowState);
                if (w instanceof Stage s) {
                    s.iconifiedProperty().addListener(windowState);
                }
            }
            update();
        }

        /** The window it follows, or null (tests). */
        @Nullable
        Window window() {
            return window;
        }

        /**
         * Puts {@code c} on the clock, once however often it is asked; false, and {@code c} is settled at once, under
         * reduced motion or once the clock is disposed. FX thread.
         */
        boolean run(Client c) {
            if (disposed || reduced()) {
                c.settle();
                return false;
            }
            if (clients.add(c)) {
                if (running()) {
                    c.frame(now()); // drawn now, in step with the others
                }
                update();
            }
            return true;
        }

        /** Takes {@code c} off the clock, settled. FX thread. */
        void stop(Client c) {
            if (clients.remove(c)) {
                c.settle();
                update();
            }
        }

        /** Whether {@code c} is on the clock. */
        boolean runs(Client c) {
            return clients.contains(c);
        }

        /** How many clients the clock has (tests). */
        int clients() {
            return clients.size();
        }

        /** The pulse's opacity now. */
        double pulse() {
            return pulseLevel(now());
        }

        /** The clock's time now, in milliseconds. */
        long now() {
            Long frozen = frozenAt;
            return frozen != null ? frozen : millis.getAsLong();
        }

        /** Shows the clock at {@code at} (its time, in milliseconds) from now on, for a screenshot; null: runs again. */
        void freezeForShot(@Nullable Long at) {
            frozenAt = at;
            if (running()) {
                frame();
            }
        }

        /** Whether the timeline runs. */
        boolean running() {
            return timeline.getStatus() == javafx.animation.Animation.Status.RUNNING;
        }

        /** Frames written (tests). */
        int frames() {
            return frames;
        }

        /** Starts or stops the timeline as its clients, the window and reduced motion now say. */
        void update() {
            boolean reduced = reduced();
            if ((reduced || disposed) && !clients.isEmpty()) {
                List<Client> all = List.copyOf(clients);
                clients.clear();
                for (Client c : all) {
                    c.settle();
                }
            }
            boolean want = !disposed && !reduced && !clients.isEmpty() && visible(window);
            if (want && !running()) {
                timeline.play();
                frame(); // the first frame now, not a frame later
            } else if (!want && running()) {
                timeline.stop();
            }
        }

        /** One frame: every client told the time; those done are taken off. */
        void frame() {
            frames++;
            long now = now();
            boolean ended = false;
            for (Client c : List.copyOf(clients)) {
                if (!c.frame(now)) {
                    clients.remove(c);
                    ended = true;
                }
            }
            if (ended) {
                update();
            }
        }

        /** The window closed: the clock stops for good, its clients settled. */
        void dispose() {
            disposed = true;
            update();
            follow(null);
            CLOCKS.remove(this);
        }
    }

    /** One node that pulses on a {@link Clock} while it is {@link #set} on: the header's state glyph. FX thread. */
    static final class Pulse implements Clock.Client {

        private final Node node;
        private @Nullable Clock clock;

        Pulse(Node node) {
            this.node = node;
        }

        /** Pulses on {@code on}'s clock, or stops; {@code clock} null: no clock, it never pulses. */
        void set(@Nullable Clock clock, boolean on) {
            Clock was = this.clock;
            if (was != null && (was != clock || !on)) {
                was.stop(this);
            }
            this.clock = clock;
            if (clock != null && on) {
                clock.run(this);
            }
        }

        /** Whether it pulses now (tests). */
        boolean on() {
            Clock c = clock;
            return c != null && c.runs(this);
        }

        @Override
        public boolean frame(long nowMillis) {
            node.setOpacity(pulseLevel(nowMillis));
            return true;
        }

        @Override
        public void settle() {
            node.setOpacity(1);
        }
    }

    /**
     * A set of keys (sessions, by id) that each flash once, on a {@link Clock}: when each began, and its strength now.
     * The owner draws them ({@code draw}) each frame and once more as they end. FX thread.
     */
    static final class FlashSet implements Clock.Client {

        private final Map<String, Long> began = new LinkedHashMap<>();
        private final Map<String, String> kinds = new LinkedHashMap<>();
        private final Runnable draw;
        private long now;

        /** A set whose owner draws its keys again with {@code draw}. */
        FlashSet(Runnable draw) {
            this.draw = draw;
        }

        /**
         * Flashes {@code key} once, in {@code kind} (a style class suffix), from now on {@code clock}; false, and nothing
         * flashes, under reduced motion.
         */
        boolean start(Clock clock, String key, String kind) {
            if (reduced()) {
                return false;
            }
            now = clock.now();
            began.put(key, now);
            kinds.put(key, kind);
            if (!clock.run(this)) {
                return false;
            }
            draw.run();
            return true;
        }

        /** {@code key}'s strength now, 0 to 1; 0 when it does not flash. */
        double level(String key) {
            Long at = began.get(key);
            return at == null ? 0 : flashLevel(now - at);
        }

        /** {@code key}'s kind while it flashes, else null. */
        @Nullable
        String kind(String key) {
            return kinds.get(key);
        }

        /** Whether {@code key} flashes now. */
        boolean flashes(String key) {
            return began.containsKey(key);
        }

        /** The keys that flash now (tests). */
        Set<String> keys() {
            return Set.copyOf(began.keySet());
        }

        /** When the newest flash began, on its clock's time; -1 for none (screenshots freeze a flash near its peak). */
        long newest() {
            long out = -1;
            for (long at : began.values()) {
                out = Math.max(out, at);
            }
            return out;
        }

        @Override
        public boolean frame(long nowMillis) {
            now = nowMillis;
            draw.run();
            began.values().removeIf(at -> nowMillis - at >= FLASH_MILLIS);
            kinds.keySet().retainAll(began.keySet());
            if (began.isEmpty()) {
                draw.run(); // the ended ones drawn without their flash
                return false;
            }
            return true;
        }

        @Override
        public void settle() {
            began.clear();
            kinds.clear();
            draw.run();
        }
    }
}
