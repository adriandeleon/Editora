package com.editora.ui;

import java.util.HashSet;
import java.util.Set;

import com.editora.power.SleepInhibitor;

/**
 * Keeps the machine awake while any agent session works (docs/ade-plan.md, UX item 14). Every place that runs a turn
 * says so here; the {@link #inhibitor} is asked to hold the machine awake when the first turn starts and to let it go
 * when the last one ends.
 *
 * <p>The inhibitor is the OS's ({@link SleepInhibitor#forCurrentOs}): a logind inhibitor lock on Linux, an IOKit
 * power assertion on macOS, {@code SetThreadExecutionState} on Windows (docs/ade-sessions.md, "Keeping the machine
 * awake"). It returns at once and never throws: the OS call runs on its own thread, and a failed one holds nothing.
 * FX thread.
 */
final class KeepAwake {

    private KeepAwake() {}

    /** What holds the machine awake: {@code hold(true)} as the first turn starts, {@code hold(false)} as all end. */
    @FunctionalInterface
    interface Inhibitor {
        void hold(boolean awake);
    }

    /** The platform's inhibitor (see the class comment). A test swaps it to see the calls. */
    static Inhibitor inhibitor = SleepInhibitor.forCurrentOs()::hold;

    private static final Set<Object> WORKING = new HashSet<>();
    private static boolean held;

    /** {@code who} (a session, a window) works now, or no longer does. */
    static void set(Object who, boolean working) {
        boolean changed = working ? WORKING.add(who) : WORKING.remove(who);
        if (!changed) {
            return;
        }
        boolean now = !WORKING.isEmpty();
        if (now != held) {
            held = now;
            inhibitor.hold(now);
        }
    }

    /** Whether the machine is held awake now. */
    static boolean held() {
        return held;
    }
}
