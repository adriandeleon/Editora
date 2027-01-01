package com.editora.dap;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Continue and the steps go to the adapter after the breakpoint changes made before them are answered. js-debug works
 * on both at once and told V8 to resume before it told it to remove a cleared breakpoint, which ended Electron 45 with
 * SIGTRAP when the breakpoint was on a {@code return} ({@code ElectronDebugProbeFxTest}, 2026-12-27).
 */
class DapClientBreakpointsBeforeRunTest {

    private static final int THREAD = 1;

    private static final DapModels.FileBreakpoints CLEARED =
            new DapModels.FileBreakpoints(Path.of("/work/main.js"), List.of());

    private static class SilentHost implements DapClient.Host {
        @Override
        public void onStopped(int threadId, String reason) {}

        @Override
        public void onContinued() {}

        @Override
        public void onOutput(String text, String category) {}

        @Override
        public void onTerminated() {}

        @Override
        public void onError(String message) {}
    }

    private static FakeDebugAdapter.Session connect(FakeDebugAdapter adapter, DapClient client) throws Exception {
        client.connect(adapter.port(), "java").get(10, TimeUnit.SECONDS);
        FakeDebugAdapter.Session session = adapter.awaitSession();
        assertTrue(session.configured.await(10, TimeUnit.SECONDS));
        return session;
    }

    /** {@code run} right after clearing a breakpoint the adapter is still working on: sent only once it answered. */
    private static void waitsForTheAnswer(String request, Function<DapClient, CompletableFuture<?>> run)
            throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            DapClient client = new DapClient(new SilentHost());
            FakeDebugAdapter.Session session = connect(adapter, client);
            CompletableFuture<Void> held = new CompletableFuture<>();
            session.breakpointAnswerHeld = held;
            client.sendSetBreakpoints(CLEARED);
            CompletableFuture<?> ran = run.apply(client);
            // Answered in the order sent: once this is back, a request sent before it has reached the adapter.
            client.threads().get(10, TimeUnit.SECONDS);
            assertFalse(session.requests.contains(request), request + " overtook the breakpoint change");

            held.complete(null);
            ran.get(10, TimeUnit.SECONDS);
            assertTrue(session.requests.contains(request));
            client.dispose();
        }
    }

    @Test
    void continueWaitsForTheBreakpointChangeBeforeIt() throws Exception {
        waitsForTheAnswer("continue", c -> c.resume(THREAD));
    }

    @Test
    void theStepsWaitForTheBreakpointChangeBeforeThem() throws Exception {
        waitsForTheAnswer("next", c -> c.next(THREAD));
        waitsForTheAnswer("stepIn", c -> c.stepIn(THREAD));
        waitsForTheAnswer("stepOut", c -> c.stepOut(THREAD));
    }

    /**
     * Regression (Stop right after Continue, on GDB and a debug server): the Continue still waited for its breakpoints
     * when Stop asked whether the program was stopped, and was sent after the answer. GDB cannot quit while the
     * program runs, so it was killed, and gdbserver and the program were left behind.
     */
    @Test
    void aContinueStillWaitingIsNotSentOnceTheSessionIsEnding() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            CountDownLatch stopped = new CountDownLatch(1);
            DapClient client = new DapClient(new SilentHost() {
                @Override
                public void onStopped(int threadId, String reason) {
                    stopped.countDown();
                }
            });
            client.setEndsProgramByQuitting(true);
            FakeDebugAdapter.Session session = connect(adapter, client);
            session.stop(THREAD, "breakpoint");
            assertTrue(stopped.await(10, TimeUnit.SECONDS));
            CompletableFuture<Void> held = new CompletableFuture<>();
            session.breakpointAnswerHeld = held;
            client.sendSetBreakpoints(CLEARED);
            CompletableFuture<?> ran = client.resume(THREAD);
            // The breakpoints are answered while Stop waits to hear whether the program is stopped.
            session.beforeStackTraceAnswer = () -> held.complete(null);

            client.dispose();

            assertTrue(session.disconnected.await(10, TimeUnit.SECONDS));
            assertTrue(session.requests.contains("stackTrace"), "Stop asked: " + session.requests);
            assertFalse(session.requests.contains("continue"), "the program stays stopped: " + session.requests);
            assertTrue(ran.isCompletedExceptionally());
        }
    }

    @Test
    void anAdapterThatNeverAnswersDoesNotHoldTheProgram() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            DapClient client = new DapClient(new SilentHost());
            FakeDebugAdapter.Session session = connect(adapter, client);
            session.breakpointAnswerHeld = new CompletableFuture<>();
            client.sendSetBreakpoints(CLEARED);
            client.resume(THREAD).get(10, TimeUnit.SECONDS);
            assertTrue(session.requests.contains("continue"));
            client.dispose();
        }
    }
}
