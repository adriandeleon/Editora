package com.editora.project;

import java.util.function.Consumer;

import com.editora.dap.DapManager;
import org.jspecify.annotations.Nullable;

/**
 * How one session of a folder debugger is started (docs/ade-debugger.md §2f): the test at a line of a file, in Java,
 * Python or Node. It is planned off the FX thread (the disk, the build tool, the interpreter) before the debugger
 * starts it, so {@link #start} only tells the manager.
 */
public interface DebugLaunch {

    /** What the session is called: {@code ShelfTest.java:42}. */
    String label();

    /**
     * Starts the session on {@code dap}, whose listener and breakpoints are already set. FX thread. A launch that
     * waits for something first (a build that forks a suspended test JVM) calls {@code failed} with why, on the FX
     * thread, when it never gets as far as the manager.
     *
     * @return what ends what the launch started besides the adapter (the build), or null when there is nothing
     */
    @Nullable
    Runnable start(DapManager dap, Consumer<String> failed);
}
