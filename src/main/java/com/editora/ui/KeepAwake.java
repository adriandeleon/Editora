package com.editora.ui;

import java.util.HashSet;
import java.util.Set;

/**
 * Keeps the machine awake while any agent session works (docs/ade-plan.md, UX item 14). Every place that runs a turn
 * says so here; the {@link #inhibitor} is asked to hold the machine awake when the first turn starts and to let it go
 * when the last one ends.
 *
 * <p>Editora has no way yet to ask the OS for that, so the inhibitor does nothing: docs/ade-sessions.md ("Keeping the
 * machine awake") says what each platform needs (an {@code org.freedesktop.login1} inhibitor lock on Linux,
 * {@code IOPMAssertionCreateWithName} on macOS, {@code SetThreadExecutionState} on Windows). FX thread.
 */
final class KeepAwake {

    private KeepAwake() {}

    /** What holds the machine awake: {@code hold(true)} as the first turn starts, {@code hold(false)} as all end. */
    @FunctionalInterface
    interface Inhibitor {
        void hold(boolean awake);
    }

    /** The platform's inhibitor; none yet (see the class comment). A test swaps it to see the calls. */
    static Inhibitor inhibitor = awake -> {};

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
