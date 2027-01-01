package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.collections.FXCollections;
import javafx.scene.control.Label;

import com.editora.config.Settings;
import com.editora.io.DocumentWriteSequencer;
import com.editora.search.LineMatch;
import com.editora.search.Ripgrep;
import com.editora.search.SearchQuery;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Find in Files, the panel-facing half: Replace All acts on the result set <em>with the query that produced
 * it</em>, and a search that a newer one supersedes still closes its background-task handle.
 */
@Tag("fx")
class SearchCoordinatorSnapshotFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Counts background-task handles and lets a test wait for a particular status line. */
    private static final class RecordingHost extends CoordinatorHostStub {
        final AtomicInteger opened = new AtomicInteger();
        final AtomicInteger closed = new AtomicInteger();
        final List<String> statuses = new CopyOnWriteArrayList<>();
        private volatile CountDownLatch results;

        @Override
        public AutoCloseable startBackgroundTask(String label) {
            opened.incrementAndGet();
            return closed::incrementAndGet;
        }

        @Override
        public void setStatus(String message) {
            statuses.add(message);
            CountDownLatch latch = results;
            if (latch != null && !message.equals(tr("search.searching"))) {
                latch.countDown(); // a search's result (or a replace's verdict) has been reported
            }
        }

        CountDownLatch expectResult() {
            results = new CountDownLatch(1);
            return results;
        }

        String last() {
            return statuses.get(statuses.size() - 1);
        }
    }

    private static SearchCoordinator coordinator(CoordinatorHostStub host, Path root) throws Exception {
        DocumentWriteSequencer sequencer = new DocumentWriteSequencer();
        SearchCoordinator.Ops ops = SearchCoordinator.ops(
                new SearchCoordinator.Navigation(
                        () -> root, (file, line, col, focus) -> {}, () -> true, () -> {}, () -> {}),
                new SearchCoordinator.ReplaceSupport(
                        file -> null, buffer -> false, (file, content, done) -> done.accept(true), sequencer::begin),
                new SearchCoordinator.Persistence(query -> {}, FXCollections::observableArrayList, found -> {}));
        SearchCoordinator coordinator = FxTestSupport.callOnFx(
                () -> new SearchCoordinator(host, ops, Executors.newSingleThreadExecutor(), count -> true));
        coordinator.service().setBackend(false, List.of(), false); // the built-in walker: no rg on CI
        return coordinator;
    }

    private static void search(SearchCoordinator coordinator, SearchQuery query, String include, String exclude) {
        FxTestSupport.call(
                coordinator,
                "runFileSearch",
                new Class[] {SearchQuery.class, String.class, String.class},
                query,
                include,
                exclude);
    }

    private static List<Path> shownFiles(SearchCoordinator coordinator) throws Exception {
        return FxTestSupport.callOnFx(
                () -> FxTestSupport.<List<com.editora.search.FileResult>>field(coordinator.panel(), "results").stream()
                        .map(com.editora.search.FileResult::file)
                        .toList());
    }

    // --- B6: the background-task handle of a superseded search ------------------------------------------

    @Test
    void aSupersededSearchClosesItsBackgroundTaskHandle(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("a.txt"), "needle");
        RecordingHost host = new RecordingHost();
        try (AsyncTestScope async = new AsyncTestScope()) {
            SearchCoordinator coordinator = coordinator(host, dir);
            async.onClose(coordinator::shutdown);
            CountDownLatch done = host.expectResult();

            // Three searches before the first can answer: only the last one ever reaches its result callback,
            // which was the only place a handle was closed — so "Searching… (N)" counted up for good.
            FxTestSupport.runOnFx(() -> {
                search(coordinator, new SearchQuery("one", false, false, false), "", "");
                search(coordinator, new SearchQuery("two", false, false, false), "", "");
                search(coordinator, new SearchQuery("needle", false, false, false), "", "");
            });
            async.await(done, "the last search's result");
            async.awaitFx();

            assertEquals(3, host.opened.get());
            assertEquals(3, host.closed.get(), "every search released its handle, superseded or not");
            assertEquals(tr("search.summary", 1, 1), host.last());
        }
    }

    @Test
    void shutdownClosesTheHandleOfASearchStillInFlight(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("a.txt"), "needle");
        RecordingHost host = new RecordingHost();
        try (AsyncTestScope async = new AsyncTestScope()) {
            SearchCoordinator coordinator = coordinator(host, dir);
            FxTestSupport.runOnFx(() -> {
                search(coordinator, new SearchQuery("needle", false, false, false), "", "");
                coordinator.shutdown(); // the window closes before the result can be delivered
            });
            async.awaitFx();

            assertEquals(1, host.opened.get());
            assertEquals(1, host.closed.get());
        }
    }

    // --- B4(c): Replace All uses the query the shown results came from -----------------------------------

    @Test
    void replaceAllWithEditedFieldsRefreshesInsteadOfRewritingTheOldResults(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("a.txt"), "a.c abc\n");
        RecordingHost host = new RecordingHost();
        try (AsyncTestScope async = new AsyncTestScope()) {
            SearchCoordinator coordinator = coordinator(host, dir);
            async.onClose(coordinator::shutdown);
            SearchQuery literal = new SearchQuery("a.c", true, false, false);

            CountDownLatch first = host.expectResult();
            FxTestSupport.runOnFx(() -> search(coordinator, literal, "", ""));
            async.await(first, "the literal search");
            async.awaitFx();
            assertEquals(tr("search.summary", 1, 1), host.last(), "the preview shows the one literal match");
            List<Path> shown = shownFiles(coordinator);
            assertEquals(List.of(file), shown);

            // The user toggles .* and presses Replace All without searching again. As a regex "a.c" also
            // matches "abc", which the preview never showed.
            SearchQuery regex = new SearchQuery("a.c", true, true, false);
            CountDownLatch refreshed = host.expectResult();
            SearchCoordinator.ReplaceResult refused = async.await(
                    FxTestSupport.callOnFx(() -> coordinator.replaceShownResults(regex, "", "", "X", shown)));
            async.await(refreshed, "the refreshed search");
            async.awaitFx();

            assertEquals(0, refused.count());
            assertTrue(refused.cancelled(), "nothing is replaced under semantics the preview did not show");
            assertEquals("a.c abc\n", Files.readString(file));
            assertEquals(tr("search.replaceStale", tr("search.summary", 2, 1)), host.last(), "and the status says why");

            // The results now belong to the regex query: the same press replaces exactly what is shown.
            CountDownLatch replaced = host.expectResult();
            SearchCoordinator.ReplaceResult applied = async.await(FxTestSupport.callOnFx(
                    () -> coordinator.replaceShownResults(regex, "", "", "X", shownFiles(coordinator))));
            async.await(replaced, "the replace verdict");
            assertEquals(2, applied.count());
            assertFalse(applied.cancelled());
            assertEquals("X X\n", Files.readString(file));
        }
    }

    @Test
    void aMatchLeftOutStaysOnDiskAndAFileWhereItMovedIsReported(@TempDir Path dir) throws Exception {
        Path kept = Files.writeString(dir.resolve("a.txt"), "old old\n");
        Path moved = Files.writeString(dir.resolve("b.txt"), "old\nold\n");
        RecordingHost host = new RecordingHost();
        try (AsyncTestScope async = new AsyncTestScope()) {
            SearchCoordinator coordinator = coordinator(host, dir);
            async.onClose(coordinator::shutdown);
            SearchQuery query = new SearchQuery("old", true, false, false);
            CountDownLatch first = host.expectResult();
            FxTestSupport.runOnFx(() -> search(coordinator, query, "", ""));
            async.await(first, "the search");
            async.awaitFx();
            Files.writeString(moved, "new line\nold\nold\n");

            SearchCoordinator.ReplaceResult result =
                    async.await(FxTestSupport.callOnFx(() -> coordinator.replaceShownResults(
                            query,
                            "",
                            "",
                            "new",
                            shownFiles(coordinator),
                            Map.of(
                                    kept, List.of(new LineMatch(1, 1, 3, "old old")),
                                    moved, List.of(new LineMatch(1, 1, 3, "old"))))));
            assertEquals("old new\n", Files.readString(kept));
            assertEquals("new line\nold\nold\n", Files.readString(moved));
            assertEquals(List.of(moved), result.failedFiles());
        }
    }

    @Test
    void replaceAllWithEditedGlobsRefreshesToo(@TempDir Path dir) throws Exception {
        Path kept = Files.writeString(dir.resolve("keep.txt"), "old");
        Path other = Files.writeString(dir.resolve("other.md"), "old");
        RecordingHost host = new RecordingHost();
        try (AsyncTestScope async = new AsyncTestScope()) {
            SearchCoordinator coordinator = coordinator(host, dir);
            async.onClose(coordinator::shutdown);
            SearchQuery query = new SearchQuery("old", true, false, false);

            CountDownLatch first = host.expectResult();
            FxTestSupport.runOnFx(() -> search(coordinator, query, "", ""));
            async.await(first, "the unfiltered search");
            async.awaitFx();
            List<Path> shown = shownFiles(coordinator);
            assertEquals(2, shown.size());

            // Narrowing the include field does not narrow what an old result set would rewrite.
            CountDownLatch refreshed = host.expectResult();
            SearchCoordinator.ReplaceResult refused = async.await(
                    FxTestSupport.callOnFx(() -> coordinator.replaceShownResults(query, "*.txt", "", "new", shown)));
            async.await(refreshed, "the refreshed search");
            async.awaitFx();

            assertTrue(refused.cancelled());
            assertEquals("old", Files.readString(other), "the file the new include excludes is untouched");
            assertEquals("old", Files.readString(kept));
            assertEquals(List.of(kept), shownFiles(coordinator), "and the preview now matches the fields");
        }
    }

    @Test
    void theSnapshotComparesTheParsedGlobsNotTheirSpelling() {
        SearchCoordinator.SearchSnapshot snapshot = new SearchCoordinator.SearchSnapshot(
                new SearchQuery("x", true, false, false), List.of("*.{js,ts}", "src/**"), List.of("target"));
        SearchQuery same = new SearchQuery("x", true, false, false);

        assertTrue(
                snapshot.matches(same, " *.{js,ts} ,src/**", "target,"), "whitespace and a stray comma are not edits");
        assertFalse(snapshot.matches(new SearchQuery("x", false, false, false), "*.{js,ts},src/**", "target"));
        assertFalse(snapshot.matches(new SearchQuery("x", true, true, false), "*.{js,ts},src/**", "target"));
        assertFalse(snapshot.matches(new SearchQuery("x", true, false, true), "*.{js,ts},src/**", "target"));
        assertFalse(snapshot.matches(new SearchQuery("y", true, false, false), "*.{js,ts},src/**", "target"));
        assertFalse(snapshot.matches(same, "*.js", "target"));
        assertFalse(snapshot.matches(same, "*.{js,ts},src/**", ""));
    }

    // --- round two ------------------------------------------------------------------------------------------

    /** Collects what the coordinator reports through {@code setError}. */
    private static final class ErrorHost extends CoordinatorHostStub {
        final List<String> errors = new CopyOnWriteArrayList<>();
        final List<String> statuses = new CopyOnWriteArrayList<>();
        final AtomicInteger opened = new AtomicInteger();

        @Override
        public AutoCloseable startBackgroundTask(String label) {
            opened.incrementAndGet();
            return () -> {};
        }

        @Override
        public void setStatus(String message) {
            statuses.add(message);
        }

        @Override
        public void setError(String message) {
            errors.add(message);
        }
    }

    /** A12-17: the tool window reported an invalid regex as "No results". */
    @Test
    void anInvalidRegexIsReportedInsteadOfSearched(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("a.txt"), "toString(\n");
        ErrorHost host = new ErrorHost();
        try (AsyncTestScope async = new AsyncTestScope()) {
            SearchCoordinator coordinator = coordinator(host, dir);
            async.onClose(coordinator::shutdown);
            FxTestSupport.runOnFx(() -> FxTestSupport.call(
                    coordinator,
                    "runFileSearch",
                    new Class[] {SearchQuery.class, String.class, String.class},
                    new SearchQuery("toString(", true, true, false),
                    "",
                    ""));
            async.awaitFx();

            assertEquals(1, host.errors.size(), "the syntax error is shown: " + host.statuses);
            assertEquals(0, host.opened.get(), "nothing was searched");
            assertFalse(host.statuses.contains(tr("search.none")));
            String summary = FxTestSupport.callOnFx(() ->
                    FxTestSupport.<Label>field(coordinator.panel(), "summary").getText());
            assertEquals(host.errors.get(0), summary, "and in the panel, where the result count would be");
        }
    }

    /** A12-16: "$cost" in regex mode made every file answer "nothing replaced", reported as a success. */
    @Test
    void anInvalidRegexReplacementIsRefusedBeforeAnyFileIsTouched(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("a.txt"), "cost\n");
        ErrorHost host = new ErrorHost();
        try (AsyncTestScope async = new AsyncTestScope()) {
            SearchCoordinator coordinator = coordinator(host, dir);
            async.onClose(coordinator::shutdown);
            // The replacement is checked off the FX thread (PERF-01): the answer lands there, so wait off it.
            SearchCoordinator.ReplaceResult result = FxTestSupport.callOnFx(() -> coordinator.replaceInFiles(
                            new SearchQuery("cost", true, true, false), "$cost", List.of(file)))
                    .get(10, TimeUnit.SECONDS);

            assertEquals(0, result.count());
            assertEquals(1, host.errors.size(), "statuses: " + host.statuses);
            assertTrue(host.errors.get(0).startsWith(tr("find.badReplacement", "")), host.errors.get(0));
            assertFalse(host.statuses.contains(tr("search.replaced", 0, 0)), "not reported as a clean run");
            assertEquals("cost\n", Files.readString(file));
        }
    }

    /** A12-3: the rewrite renames a temp file over the target, which a read-only target does not stop. */
    @Test
    void aReadOnlyClosedFileIsReportedNotRewritten(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("generated.txt"), "old value\nkeep\n");
        Assumptions.assumeTrue(file.toFile().setWritable(false) && !Files.isWritable(file));
        try {
            SearchCoordinator.ClosedReplace result = SearchCoordinator.replaceClosedFile(
                    file, new SearchQuery("old", true, false, false), "NEW", original -> {});
            assertTrue(result.failed(), "listed among the files that could not be changed");
            assertFalse(result.changed());
            assertEquals("old value\nkeep\n", Files.readString(file));

            SearchCoordinator.ClosedReplace noMatch = SearchCoordinator.replaceClosedFile(
                    file, new SearchQuery("absent", true, false, false), "NEW", original -> {});
            assertFalse(noMatch.failed(), "a read-only file with nothing to replace is not a failure");
        } finally {
            file.toFile().setWritable(true);
        }
    }

    /** A12-23: the first (asynchronous) ripgrep detection told the panel and forgot the popup's badge. */
    @Test
    void theFirstRipgrepDetectionIsRecordedForThePopupToo(@TempDir Path dir) throws Exception {
        Assumptions.assumeTrue(Ripgrep.detect(List.of("rg")), "ripgrep is not installed");
        Settings settings = new Settings();
        settings.setRipgrepSearch(true);
        settings.setRipgrepCommand("");
        CoordinatorHostStub host = new CoordinatorHostStub() {
            @Override
            public Settings settings() {
                return settings;
            }
        };
        try (AsyncTestScope async = new AsyncTestScope()) {
            SearchCoordinator coordinator = coordinator(host, dir);
            async.onClose(coordinator::shutdown);
            FxTestSupport.runOnFx(coordinator::applyRipgrepSupport);
            boolean recorded = Await.holdsWithin(
                    () -> onFx(() -> FxTestSupport.<Boolean>field(coordinator, "backendRipgrep")),
                    Duration.ofSeconds(10));
            assertTrue(recorded, "the value the popup's badge is set from when it is shown");
        }
    }

    /** {@code probe}'s answer, read on the FX thread, for a condition {@link Await} checks. */
    private static <T> T onFx(Callable<T> probe) {
        try {
            return FxTestSupport.callOnFx(probe);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
