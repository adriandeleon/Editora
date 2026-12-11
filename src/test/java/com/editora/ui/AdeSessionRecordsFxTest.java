package com.editora.ui;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import com.editora.config.SharedConfig;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AdeSessionRecords}, the session catalog as an ADE window hears it: a failed open is said and tried again by
 * New session (ADE full review 2026-12-10, L8), nothing is said or heard once the window has gone, and the records
 * read as put before the catalog lists them back.
 */
@Tag("fx")
class AdeSessionRecordsFxTest {

    @TempDir
    Path dir;

    private SharedConfig shared;
    private final List<String> errors = new ArrayList<>();
    private final List<List<SessionRecord>> heard = new ArrayList<>();
    private final AtomicBoolean disposed = new AtomicBoolean();

    private final AdeWindow.Echo echo = new AdeWindow.Echo() {
        @Override
        public void say(@Nullable String text) {}

        @Override
        public void sayWithAction(String text, String action, Runnable run) {}

        @Override
        public void error(String text) {
            errors.add(text);
        }
    };

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() {
        shared = new SharedConfig(dir.resolve("config"), false);
    }

    @AfterEach
    void tearDown() {
        shared.shutdown();
    }

    private AdeSessionRecords records(Supplier<CompletableFuture<SessionCatalog>> opener) {
        return new AdeSessionRecords(shared, opener, () -> echo, disposed::get, heard::add);
    }

    @Test
    void aFailedOpenIsSaidOnceAndNewSessionTriesItAgain() throws Exception {
        AtomicInteger opens = new AtomicInteger();
        AdeSessionRecords records = records(() -> opens.incrementAndGet() == 1
                ? CompletableFuture.failedFuture(new IllegalStateException("no catalog"))
                : SessionCatalogs.of(shared).open());
        FxTestSupport.runOnFx(records::open);
        FxTestSupport.awaitFxCondition(() -> !errors.isEmpty(), "the failed open said", Duration.ofSeconds(10));
        assertEquals(List.of(tr("ade.catalog.failed")), errors);
        assertFalse(FxTestSupport.callOnFx(records::isOpen));
        assertNull(FxTestSupport.callOnFx(records::catalog));

        FxTestSupport.runOnFx(records::retryIfFailed);
        FxTestSupport.awaitFxCondition(records::isOpen, "opened on the retry", Duration.ofSeconds(10));
        assertEquals(List.of(List.of()), FxTestSupport.callOnFx(() -> List.copyOf(heard)), "listed once, from none");

        FxTestSupport.runOnFx(records::retryIfFailed); // open now: nothing to try again
        FxTestSupport.drainFx();
        assertEquals(2, opens.get());
        assertEquals(1, errors.size());
    }

    @Test
    void afterTheWindowHasGoneAFailedOpenIsNotSaidAndAnOpenOneIsNotAdopted() throws Exception {
        disposed.set(true);
        AdeSessionRecords failing =
                records(() -> CompletableFuture.failedFuture(new IllegalStateException("no catalog")));
        FxTestSupport.runOnFx(failing::open);
        CompletableFuture<SessionCatalog> later = new CompletableFuture<>();
        AdeSessionRecords opening = records(() -> later);
        FxTestSupport.runOnFx(opening::open);
        later.complete(SessionCatalogs.of(shared).open().get()); // its runLater is queued as this returns
        FxTestSupport.drainFx();
        assertTrue(errors.isEmpty(), "nothing said for a window that has gone");
        assertFalse(FxTestSupport.callOnFx(opening::isOpen));
        assertTrue(heard.isEmpty());
    }

    @Test
    void recordsReadAsPutAndChangesAreHeardUntilStopped() throws Exception {
        AdeSessionRecords records = records(SessionCatalogs.of(shared)::open);
        SessionRecord first = SessionRecord.create("claude", "", "First", 1_000L);
        FxTestSupport.runOnFx(() -> records.update(first.id(), r -> r.withTitle("Never"))); // not open: nothing
        FxTestSupport.runOnFx(records::open);
        FxTestSupport.awaitFxCondition(records::isOpen, "the catalog open", Duration.ofSeconds(10));

        SessionCatalogs.of(shared).run(c -> c.add(first));
        FxTestSupport.awaitFxCondition(
                () -> records.record(first.id()).isPresent(), "the added chat heard", Duration.ofSeconds(10));
        assertEquals(
                "First",
                FxTestSupport.callOnFx(
                        () -> records.record(first.id()).orElseThrow().title()));

        SessionRecord renamed = first.withTitle("Put");
        FxTestSupport.runOnFx(() -> records.put(renamed));
        assertEquals(
                "Put",
                FxTestSupport.callOnFx(
                        () -> records.record(first.id()).orElseThrow().title()));
        assertEquals(1, FxTestSupport.callOnFx(() -> records.all().size()), "put in place of the one with its id");

        FxTestSupport.runOnFx(() -> records.update(first.id(), r -> r.withTitle("Updated")));
        FxTestSupport.awaitFxCondition(
                () -> "Updated".equals(records.record(first.id()).orElseThrow().title()),
                "the update heard back",
                Duration.ofSeconds(10));

        int before = FxTestSupport.callOnFx(heard::size);
        FxTestSupport.runOnFx(() -> {
            CloseSteps steps = new CloseSteps();
            records.stop(steps);
            steps.rethrow();
        });
        SessionCatalogs.of(shared).run(c -> c.add(SessionRecord.create("claude", "", "Second", 2_000L)));
        SessionCatalogs.of(shared).run(c -> {}).get(); // the add is written
        FxTestSupport.drainFx();
        assertEquals(before, FxTestSupport.callOnFx(heard::size), "not heard once stopped");
    }

    /**
     * A chat put here as it starts stays listed through a listing made before its add: another chat's write, heard
     * late. It used to drop the new chat, and the window let it go as if deleted elsewhere: its agent ended before its
     * first turn (AdeIdleReleaseFxTest and AdeModePickerFxTest timed out under load). Once the catalog lists it, it
     * goes the catalog's way again.
     */
    @Test
    void aChatJustPutStaysListedThroughAListingFromBeforeItsAdd() throws Exception {
        AdeSessionRecords records = records(shared::sessionCatalog);
        FxTestSupport.runOnFx(records::open);
        FxTestSupport.awaitFxCondition(records::isOpen, "the catalog open", Duration.ofSeconds(10));
        SessionRecord busy = SessionRecord.create("claude", "", "Busy", 1_000L);
        shared.sessionCatalog(c -> c.add(busy));
        FxTestSupport.awaitFxCondition(
                () -> records.record(busy.id()).isPresent(), "the busy chat heard", Duration.ofSeconds(10));

        SessionCatalog catalog = FxTestSupport.callOnFx(records::catalog);
        java.util.concurrent.CountDownLatch written = new java.util.concurrent.CountDownLatch(1);
        Runnable unobserve = catalog.observe(all -> written.countDown()); // after the window's own listener
        SessionRecord started = SessionRecord.create("claude", "", "Started", 2_000L);
        FxTestSupport.runOnFx(() -> {
            records.update(busy.id(), r -> r.withTitle("Busy, still")); // listed without the chat about to start
            try {
                assertTrue(written.await(10, java.util.concurrent.TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            records.put(started); // the chat starts before that listing is heard
        });
        unobserve.run();
        FxTestSupport.drainFx();
        assertTrue(
                FxTestSupport.callOnFx(() -> records.record(started.id()).isPresent()),
                "the chat just started is still listed");
        assertEquals(
                "Busy, still",
                FxTestSupport.callOnFx(
                        () -> records.record(busy.id()).orElseThrow().title()));

        shared.sessionCatalog(c -> c.add(started.withTitle("Listed")));
        FxTestSupport.awaitFxCondition(
                () -> "Listed".equals(records.record(started.id()).orElseThrow().title()),
                "the catalog lists it",
                Duration.ofSeconds(10));
        shared.sessionCatalog(c -> c.delete(started.id()));
        FxTestSupport.awaitFxCondition(
                () -> records.record(started.id()).isEmpty(), "deleted, it goes", Duration.ofSeconds(10));
    }
}
