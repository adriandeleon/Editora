package com.editora.config;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.session.SessionCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADE full review 2026-12-10, L8: a failed first open of the session catalog was kept, so the ADE's New session said
 * "still loading" for good. An open that failed is tried again the next time the catalog is asked for.
 */
class SessionCatalogOpenRetryTest {

    @TempDir
    Path dir;

    @Test
    void aFailedOpenIsTriedAgainAndAGoodOneIsKept() throws Exception {
        SharedConfig shared = new SharedConfig(dir.resolve("config"), false);
        try {
            CompletableFuture<SessionCatalog> failed =
                    CompletableFuture.failedFuture(new IllegalStateException("could not open"));
            var field = SharedConfig.class.getDeclaredField("sessionCatalogOpen");
            field.setAccessible(true);
            field.set(shared, failed);

            CompletableFuture<SessionCatalog> again = shared.sessionCatalog();
            assertNotSame(failed, again, "the failure is not handed out again");
            SessionCatalog opened = again.get(30, TimeUnit.SECONDS);
            assertNotNull(opened);
            assertSame(again, shared.sessionCatalog(), "an open that worked is kept");
            assertSame(opened, shared.sessionCatalogIfOpen());
        } finally {
            assertTrue(shared.shutdown());
        }
    }
}
