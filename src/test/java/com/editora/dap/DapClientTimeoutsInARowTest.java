package com.editora.dap;

import java.net.Socket;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.editora.testkit.Await;
import jdk.net.ExtendedSocketOptions;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A remote attach whose network dropped (LSP/DAP review 2026-12-06, M14): the socket to another machine keeps itself
 * alive, and an adapter that answers none of {@link DapClient#TIMEOUTS_IN_A_ROW_LOST} requests in a row ends the
 * session as lost instead of showing it as live forever.
 */
class DapClientTimeoutsInARowTest {

    /** A short wait for the requests the adapter is holding: they are never answered, so it only bounds the test. */
    private static final Duration SHORT_WAIT = Duration.ofMillis(200);

    private static final class EndsHost implements DapClient.Host {
        /** How the session ended, as the host was told: "terminated" or "lost". */
        final BlockingQueue<String> ends = new LinkedBlockingQueue<>();

        @Override
        public void onStopped(int threadId, String reason) {}

        @Override
        public void onContinued() {}

        @Override
        public void onOutput(String text, String category) {}

        @Override
        public void onTerminated() {
            ends.add("terminated");
        }

        @Override
        public void onTransportClosed(@Nullable Throwable error) {
            ends.add("lost");
        }

        @Override
        public void onError(String message) {}
    }

    /** Sends {@code threads}, held by the adapter, and waits for it to run out of the short wait. */
    private static void timesOut(DapClient client) {
        client.setRemoteTransportForTest(true); // the rule is for an adapter on another machine
        client.setRequestWait(SHORT_WAIT);
        CompletableFuture<?> threads = client.threads();
        ExecutionException e = assertThrows(ExecutionException.class, () -> threads.get(10, TimeUnit.SECONDS));
        assertTrue(e.getCause() instanceof java.util.concurrent.TimeoutException, "expected a timeout, got " + e);
    }

    @Test
    void anAdapterThatAnswersNothingThreeTimesInARowIsLost() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            EndsHost host = new EndsHost();
            DapClient client = new DapClient(host);
            try {
                client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
                adapter.threadsGate = new CompletableFuture<>(); // the network dropped: nothing is answered again

                timesOut(client);
                timesOut(client);
                assertTrue(host.ends.isEmpty(), "two timeouts are not yet a lost adapter");
                timesOut(client);

                assertEquals("lost", host.ends.poll(10, TimeUnit.SECONDS), "the session must end as the adapter lost");
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void anAnswerBetweenTimeoutsStartsTheCountAgain() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            EndsHost host = new EndsHost();
            DapClient client = new DapClient(host);
            try {
                client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
                CompletableFuture<Void> gate = new CompletableFuture<>();
                adapter.threadsGate = gate;

                timesOut(client);
                timesOut(client);
                Await.until(() -> client.timeoutsInARow() == 2, "two timeouts counted");

                adapter.threadsGate = null; // the adapter answers one: it is alive after all
                client.setRequestWait(null);
                client.threads().get(10, TimeUnit.SECONDS);
                Await.until(() -> client.timeoutsInARow() == 0, "an answer resets the count");

                adapter.threadsGate = gate;
                timesOut(client);
                timesOut(client);
                Await.until(() -> client.timeoutsInARow() == 2, "two more timeouts counted");
                assertTrue(host.ends.isEmpty(), "timeouts with an answer between them are not three in a row");
            } finally {
                client.dispose();
            }
        }
    }

    @Test
    void aLocalAdapterIsNotCutOffForBeingSlow() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            var lost = new java.util.concurrent.atomic.AtomicBoolean();
            DapClient client = new DapClient(new DapClient.Host() {
                @Override
                public void onStopped(int threadId, String reason) {}

                @Override
                public void onContinued() {}

                @Override
                public void onOutput(String text, String category) {}

                @Override
                public void onTerminated() {}

                @Override
                public void onTransportClosed(@Nullable Throwable error) {
                    lost.set(true);
                }

                @Override
                public void onError(String message) {}
            });
            client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
            adapter.threadsGate = new CompletableFuture<>(); // the adapter is busy: threads is not answered
            client.setRequestWait(SHORT_WAIT);
            for (int i = 0; i < DapClient.TIMEOUTS_IN_A_ROW_LOST + 1; i++) {
                CompletableFuture<?> threads = client.threads();
                assertThrows(ExecutionException.class, () -> threads.get(10, TimeUnit.SECONDS));
            }
            assertFalse(lost.get(), "a slow local adapter keeps its session");
            client.dispose();
        }
    }

    @Test
    void aSocketToAnotherMachineKeepsItselfAlive() throws Exception {
        try (Socket remote = DapClient.newSocket("192.0.2.10")) {
            assertTrue(remote.getKeepAlive(), "a remote attach must notice a dropped network");
            if (remote.supportedOptions().contains(ExtendedSocketOptions.TCP_KEEPIDLE)) {
                assertEquals(DapClient.KEEPALIVE_IDLE_SECONDS, remote.getOption(ExtendedSocketOptions.TCP_KEEPIDLE));
            }
            if (remote.supportedOptions().contains(ExtendedSocketOptions.TCP_KEEPINTERVAL)) {
                assertEquals(
                        DapClient.KEEPALIVE_INTERVAL_SECONDS, remote.getOption(ExtendedSocketOptions.TCP_KEEPINTERVAL));
            }
            if (remote.supportedOptions().contains(ExtendedSocketOptions.TCP_KEEPCOUNT)) {
                assertEquals(DapClient.KEEPALIVE_PROBES, remote.getOption(ExtendedSocketOptions.TCP_KEEPCOUNT));
            }
        }
        try (Socket local = DapClient.newSocket("127.0.0.1")) {
            assertFalse(local.getKeepAlive(), "a local adapter needs no keepalive");
        }
    }
}
