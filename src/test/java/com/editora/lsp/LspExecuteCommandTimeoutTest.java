package com.editora.lsp;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.eclipse.lsp4j.ServerCapabilities;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code workspace/executeCommand} is bounded by the caller's timeout, not the shared 30 s request bound: Metals'
 * {@code debug-adapter-start} is given ten minutes because it compiles first, and the inner 30 s bound used to
 * cancel it regardless (LSP/DAP review 2026-12-06, H2).
 */
class LspExecuteCommandTimeoutTest {

    private static LanguageServerSession attached(FakeLanguageServer fake) {
        var spec = new LspServerRegistry.ServerSpec("scala", List.of("metals"), List.of());
        var s = new LanguageServerSession(spec, Path.of("/p"), d -> {}, (type, message) -> {});
        s.attachForTest(fake, new ServerCapabilities());
        return s;
    }

    @Test
    void aShortCallerTimeoutCancelsTheCommandAtThatBound() throws Exception {
        var fake = new FakeLanguageServer();
        var silent = new CompletableFuture<Object>();
        fake.executeCommandPending = silent;
        long t0 = System.nanoTime();
        var answer = attached(fake).executeCommand("debug-adapter-start", List.of(), Duration.ofMillis(200));
        var failure = assertThrows(ExecutionException.class, () -> answer.get(10, TimeUnit.SECONDS));
        long tookMs = (System.nanoTime() - t0) / 1_000_000;
        assertInstanceOf(TimeoutException.class, failure.getCause(), "it timed out on the caller's bound");
        assertTrue(tookMs < 10_000, "at the caller's 200 ms, not the shared 30 s: " + tookMs + " ms");
        assertTrue(silent.isCancelled(), "the request itself is cancelled, so the server hears $/cancelRequest");
    }

    @Test
    void aLongCallerTimeoutLetsASlowAnswerThrough() throws Exception {
        var fake = new FakeLanguageServer();
        var slow = new CompletableFuture<Object>();
        fake.executeCommandPending = slow;
        var answer = attached(fake).executeCommand("debug-adapter-start", List.of(), Duration.ofMinutes(10));
        CompletableFuture.delayedExecutor(300, TimeUnit.MILLISECONDS).execute(() -> slow.complete("tcp://port"));
        assertEquals("tcp://port", answer.get(10, TimeUnit.SECONDS));
    }
}
