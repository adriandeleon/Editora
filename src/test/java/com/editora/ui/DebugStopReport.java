package com.editora.ui;

import java.time.Duration;

import com.editora.dap.DapManager;
import com.editora.testkit.Await;
import org.fxmisc.richtext.CodeArea;

/**
 * What a probe's window says when a stop it waited for never came: the session's state, the call stack's lines, the
 * Debug console and the status bar's messages. A launch that failed says why on the status bar (DapManager's
 * onError), a session that ran to its end leaves its program's output in the console, and one that stopped elsewhere
 * shows the stack: a bare "timed out" told none of these apart. Read on the FX thread.
 */
final class DebugStopReport {

    private DebugStopReport() {}

    /**
     * Waits up to {@code seconds} for {@code dap}'s session to be paused with the call stack's top on 0-based
     * {@code line}; fails with {@link #of} when it is not.
     */
    static void awaitStop(MainController c, DebugCoordinator debug, DapManager dap, int line, int seconds)
            throws InterruptedException {
        try {
            Await.until(
                    () -> {
                        try {
                            return FxTestSupport.callOnFx(() -> dap.state() == DapManager.State.SUSPENDED
                                    && !debug.panel().callStack().isEmpty()
                                    && debug.panel().callStack().getFirst().line() == line);
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                    },
                    "a stop on line " + (line + 1),
                    Duration.ofSeconds(seconds));
        } catch (AssertionError e) {
            throw new AssertionError(e.getMessage() + ": " + of(c, debug, dap), e);
        }
    }

    /** The report for {@code c}'s window, its coordinator {@code debug} and manager {@code dap}. */
    static String of(MainController c, DebugCoordinator debug, DapManager dap) {
        try {
            return FxTestSupport.callOnFx(() -> {
                String console =
                        FxTestSupport.<CodeArea>field(debug.panel(), "console").getText();
                MessageLog log = FxTestSupport.field(FxTestSupport.field(c, "statusBar"), "messageLog");
                return "state " + dap.state()
                        + ", stack "
                        + debug.panel().callStack().stream()
                                .map(f -> f.name() + ":" + (f.line() + 1))
                                .toList()
                        + "\nconsole:\n" + console
                        + "\nstatus: "
                        + String.join(
                                " | ",
                                log.entries().stream()
                                        .map(MessageLog.Entry::text)
                                        .toList());
            });
        } catch (Exception e) {
            return "(no report: " + e + ")";
        }
    }
}
