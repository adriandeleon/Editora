package com.editora.http;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A run of {@link HttpClientService} hands its result to the callbacks executor <em>before</em> it stops counting as
 * in flight. The FX tests wait for no run to be in flight and then drain the FX thread; with the result posted after
 * the run left {@code active}, that drain could come first and find no exchange in the panel
 * ({@code HttpSecretGateRound3FxTest}, CI run 46288468313). The executor here records, at the moment the result is
 * posted, whether the run is still in flight: always "no" before the fix, so the test failed every time.
 */
class HttpClientServiceIdleAfterResultTest {

    /** A request that ends at once: nothing listens on port 1. */
    private static final String REFUSED = "GET http://127.0.0.1:1/x\n";

    @Test
    void aRunsResultIsPostedWhileItStillCountsAsInFlight(@TempDir Path dir) throws Exception {
        CompletableFuture<Boolean> inFlightWhenPosted = new CompletableFuture<>();
        Set<?>[] active = new Set<?>[1];
        Executor callbacks = r -> {
            inFlightWhenPosted.complete(!active[0].isEmpty());
            r.run();
        };
        HttpClientService svc = new HttpClientService(callbacks);
        try {
            active[0] = activeOf(svc);
            svc.run(HttpFile.parseRequest(REFUSED), Map.of(), dir, null, SecretGate.UNCHECKED, ex -> {});
            assertEquals(true, inFlightWhenPosted.get(20, TimeUnit.SECONDS), "posted before it left `active`");
        } finally {
            svc.shutdown();
        }
    }

    @Test
    void aWholeFileRunsResultIsPostedWhileItStillCountsAsInFlight(@TempDir Path dir) throws Exception {
        CompletableFuture<Boolean> inFlightWhenPosted = new CompletableFuture<>();
        Set<?>[] active = new Set<?>[1];
        CompletableFuture<Void> started = new CompletableFuture<>();
        Executor callbacks = r -> {
            if (started.isDone()) { // the first callback is onStart, the next the result
                inFlightWhenPosted.complete(!active[0].isEmpty());
            }
            started.complete(null);
            r.run();
        };
        HttpClientService svc = new HttpClientService(callbacks);
        try {
            active[0] = activeOf(svc);
            svc.runAll(
                    List.of(HttpFile.parseRequest(REFUSED)),
                    Map.of(),
                    dir,
                    null,
                    SecretGate.UNCHECKED,
                    i -> {},
                    exchanges -> {});
            assertEquals(true, inFlightWhenPosted.get(20, TimeUnit.SECONDS), "posted before it left `active`");
        } finally {
            svc.shutdown();
        }
    }

    private static Set<?> activeOf(HttpClientService svc) throws ReflectiveOperationException {
        Field f = HttpClientService.class.getDeclaredField("active");
        f.setAccessible(true);
        return (Set<?>) f.get(svc);
    }
}
