package com.editora.session;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.config.SharedConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The session catalog kept with a {@link SharedConfig} ({@link SessionCatalogs}): one per config, opened only when
 * asked for, retried after a failed open, and waited for by the quit at the point the config always waited for it.
 * The quit's wait for queued writes is {@code ui.SessionCatalogWritesTest}.
 */
class SessionCatalogsTest {

    @TempDir
    Path dir;

    @Test
    void eachConfigKeepsOneCatalog() {
        SharedConfig one = new SharedConfig(dir.resolve("one"), false);
        SharedConfig two = new SharedConfig(dir.resolve("two"), false);
        try {
            assertSame(SessionCatalogs.of(one), SessionCatalogs.of(one));
            assertNotSame(SessionCatalogs.of(one), SessionCatalogs.of(two));
        } finally {
            assertTrue(one.shutdown());
            assertTrue(two.shutdown());
        }
    }

    @Test
    void aQuitThatNeverAskedForTheCatalogDoesNotOpenIt() {
        Path config = dir.resolve("config");
        SharedConfig shared = new SharedConfig(config, false);
        assertTrue(shared.shutdown());
        assertFalse(Files.exists(config.resolve("sessions")), "an IDE-only run leaves sessions/ alone");
    }

    /** ADE full review 2026-12-10, L8: a failed first open was kept, so New session said "still loading" for good. */
    @Test
    void aFailedOpenIsTriedAgainAndAGoodOneIsKept() throws Exception {
        SharedConfig shared = new SharedConfig(dir.resolve("config"), false);
        try {
            SessionCatalogs catalogs = SessionCatalogs.of(shared);
            CompletableFuture<SessionCatalog> failed =
                    CompletableFuture.failedFuture(new IllegalStateException("could not open"));
            var field = SessionCatalogs.class.getDeclaredField("opening");
            field.setAccessible(true);
            field.set(catalogs, failed);

            CompletableFuture<SessionCatalog> again = catalogs.open();
            assertNotSame(failed, again, "the failure is not handed out again");
            SessionCatalog opened = again.get(30, TimeUnit.SECONDS);
            assertNotNull(opened);
            assertSame(again, catalogs.open(), "an open that worked is kept");
            assertSame(opened, catalogs.ifOpen());
        } finally {
            assertTrue(shared.shutdown());
        }
    }

    @Test
    void theCatalogIsNotOpenUntilAskedFor() throws Exception {
        SharedConfig shared = new SharedConfig(dir.resolve("config"), false);
        try {
            SessionCatalogs catalogs = SessionCatalogs.of(shared);
            assertNull(catalogs.ifOpen(), "making the holder opens nothing");
            catalogs.run(c -> {}).get(30, TimeUnit.SECONDS);
            assertNotNull(catalogs.ifOpen());
        } finally {
            assertTrue(shared.shutdown());
        }
    }

    /**
     * The quit's order is the one {@code SharedConfig.shutdown} had when it owned the catalog: the catalog's queued
     * writes are waited for while the config writer still runs, so a config save made meanwhile still reaches the
     * disk, and the waits registered run in the order they were registered, the catalog's first.
     */
    @Test
    void theQuitWaitsForTheCatalogWhileTheWriterStillRuns() throws Exception {
        Path config = dir.resolve("config");
        SharedConfig shared = new SharedConfig(config, false);
        List<String> order = new ArrayList<>();
        Path project = Files.createDirectories(dir.resolve("project"));
        SessionCatalogs.of(shared).run(c -> {
            c.add(SessionRecord.create("claude", project.toString(), "kept", 1L));
            synchronized (order) {
                order.add("catalog write");
            }
        });
        shared.awaitAtQuit(() -> {
            synchronized (order) {
                order.add("after the catalog's wait");
            }
            shared.getTrustStore().trust(project);
            shared.saveTrust(); // queued on the writer: it must still be running
        });
        assertTrue(shared.shutdown());

        assertEquals(List.of("catalog write", "after the catalog's wait"), order);
        assertTrue(
                Files.readString(shared.getTrustFile())
                        .contains(project.getFileName().toString()),
                "a save queued during the quit's waits was written before the writer stopped");
        assertEquals(1, SessionCatalog.open(config).list().size(), "the catalog's write landed before the quit");
    }
}
