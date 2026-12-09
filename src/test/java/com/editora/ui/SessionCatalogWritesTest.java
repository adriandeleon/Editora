package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.editora.config.SharedConfig;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every write to the session catalog goes through one ordered chain ({@link SharedConfig#sessionCatalog(
 * java.util.function.Consumer)}), the IDE's and the ADE's alike (docs/ade-sessions.md, "The catalog is the list"):
 * remembering a chat is one find-or-add, so two quick remembers of the same chat add one record, and the quit waits
 * for the writes still queued.
 */
class SessionCatalogWritesTest {

    @TempDir
    Path dir;

    @Test
    void rememberingAChatTwiceBackToBackRecordsItOnce() throws Exception {
        SharedConfig shared = new SharedConfig(dir.resolve("config"), false);
        Path folder = Files.createDirectories(dir.resolve("project"));
        // As a resume's completion and the first prompt's send both remember the chat, one after the other.
        for (int i = 0; i < 40; i++) {
            AgentOpsHost.rememberInCatalog(shared, "acp-" + i, folder.toString(), "chat " + i, "claude");
            AgentOpsHost.rememberInCatalog(shared, "acp-" + i, folder.toString(), "chat " + i, "claude");
        }
        SessionCatalog catalog = shared.sessionCatalog().get(30, TimeUnit.SECONDS);
        Await.until(
                () -> catalog.list().stream()
                                .map(SessionRecord::acpSessionId)
                                .distinct()
                                .count()
                        == 40,
                "every chat recorded");
        shared.sessionCatalog(c -> {}).get(30, TimeUnit.SECONDS); // and every write queued before it done
        assertEquals(40, catalog.list().size(), "one record per chat, not one per remember");
        assertTrue(shared.shutdown());
    }

    @Test
    void theQuitWaitsForTheCatalogWritesStillQueued() throws Exception {
        Path config = dir.resolve("config");
        SharedConfig shared = new SharedConfig(config, false);
        Path folder = Files.createDirectories(dir.resolve("project"));
        CountDownLatch disk = new CountDownLatch(1); // a slow disk ahead of the write in the chain
        shared.sessionCatalog(catalog -> {
            try {
                disk.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        shared.sessionCatalog(catalog -> catalog.add(
                SessionRecord.create("claude", folder.toString(), "written at the quit", System.currentTimeMillis())
                        .withStatus(SessionRecord.Status.DONE)));
        CompletableFuture<Boolean> quit = CompletableFuture.supplyAsync(
                shared::shutdown, r -> Thread.ofVirtual().start(r));
        assertThrows(
                TimeoutException.class,
                () -> quit.get(300, TimeUnit.MILLISECONDS),
                "the quit waits for the catalog writes still queued");
        disk.countDown();
        assertTrue(quit.get(30, TimeUnit.SECONDS));

        SessionCatalog reread = SessionCatalog.open(config);
        assertEquals(1, reread.list().size(), "the last write reached the disk before the quit returned");
        assertEquals("written at the quit", reread.list().getFirst().title());
    }
}
