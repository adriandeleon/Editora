package com.editora.dap;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ending a socket transport never holds the caller, and frees the thread blocked reading it — what the reader
 * of every DAP session is doing when Stop is pressed. A plain close never returned on the macOS CI runner.
 */
class DapClientCloseTest {

    @Test
    void closingFreesTheBlockedReaderAndReturnsPromptly() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Socket client = new Socket(InetAddress.getLoopbackAddress(), server.getLocalPort());
            try (Socket peer = server.accept()) {
                // Its own thread, not the common pool: a read the close fails to free (slow on a loaded macOS
                // runner) must not starve the pool the next DAP tests' clients complete their futures on.
                CompletableFuture<Integer> read = new CompletableFuture<>();
                Thread reader = Thread.ofPlatform()
                        .daemon()
                        .name("close-test-reader")
                        .start(() -> {
                            try (InputStream in = client.getInputStream()) {
                                read.complete(in.read()); // blocks: the peer sends nothing
                            } catch (IOException e) {
                                read.complete(-2);
                            }
                        });
                // the reader is in its read: blocked in the socket's native read (or parked waiting for bytes)
                Await.until(
                        () -> {
                            StackTraceElement[] stack = reader.getStackTrace();
                            return stack.length > 0
                                    && (stack[0].isNativeMethod()
                                            || stack[0].getMethodName().startsWith("park"))
                                    && Arrays.stream(stack)
                                            .anyMatch(f -> f.getClassName().endsWith("NioSocketImpl")
                                                    && f.getMethodName().equals("implRead"));
                        },
                        "the reader to block in its read");
                long t0 = System.nanoTime();

                DapClient.closeSocket(client);

                long took = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
                assertTrue(took < DapClient.CLOSE_WAIT_MILLIS + 500, "returned in " + took + " ms");
                assertTrue(client.isClosed() || client.isOutputShutdown());
                assertTrue(peer.getInputStream().read() == -1, "the adapter was told: end of stream");
                int got = read.get(5, TimeUnit.SECONDS);
                assertTrue(got < 0, "the reader was freed: " + got);
                reader.join(1_000);
            }
        }
    }

    @Test
    void nothingToCloseIsNothing() {
        DapClient.closeSocket(null);
    }
}
