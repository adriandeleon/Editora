package com.editora.ui;

import org.jspecify.annotations.Nullable;

/**
 * Runs the steps of a close path so that one that throws does not skip the rest: every step runs, and the first
 * failure is thrown at the end with the others suppressed in it. An ADE close that threw part way left agents and
 * terminals running and never told the window manager the window was gone (ADE review round 2, K4).
 */
public final class CloseSteps {

    private @Nullable RuntimeException failed;

    /** Runs {@code step}; a failure is kept for {@link #rethrow}. */
    public void run(Runnable step) {
        try {
            step.run();
        } catch (RuntimeException e) {
            RuntimeException first = failed;
            if (first == null) {
                failed = e;
            } else {
                first.addSuppressed(e);
            }
        }
    }

    /** Throws the first failure of the steps run, if any. */
    public void rethrow() {
        RuntimeException first = failed;
        if (first != null) {
            throw first;
        }
    }
}
