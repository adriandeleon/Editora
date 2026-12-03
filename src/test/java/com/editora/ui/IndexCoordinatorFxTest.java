package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

import com.editora.config.Settings;
import com.editora.i18n.Messages;
import com.editora.index.SymbolIndex;
import com.editora.search.FuzzyMatch;
import com.editora.search.ProjectFileList;
import com.editora.search.SearchEverywhere;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The index coordinator's contract with the window: it indexes only on demand, it says so rather than
 * silently doing nothing when there is no project, and a project switch does not leave the previous
 * project's symbols answering queries.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IndexCoordinatorFxTest {

    private FxWindowFixture fx;

    @TempDir
    Path project;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    /** A coordinator over {@code project}, with the statuses it emits captured. */
    private record Harness(IndexCoordinator coordinator, List<String> statuses, List<Path> opened) {}

    private Harness harness(Path root) throws Exception {
        List<String> statuses = new ArrayList<>();
        List<Path> opened = new ArrayList<>();
        Settings settings = new Settings();
        CoordinatorHostStub host = new CoordinatorHostStub() {
            @Override
            public Settings settings() {
                return settings; // the stub's default is null, and isEnabled() reads the feature flag
            }

            @Override
            public void setStatus(String message) {
                statuses.add(message);
            }
        };
        IndexCoordinator c = FxTestSupport.callOnFx(() -> new IndexCoordinator(host, new IndexCoordinator.Ops() {
            @Override
            public Path projectRoot() {
                return root;
            }

            @Override
            public void openAndGoto(Path file, int line, int column) {
                opened.add(file);
            }

            @Override
            public boolean respectGitignore() {
                return false;
            }
        }));
        return new Harness(c, statuses, opened);
    }

    private static SymbolIndex indexOf(IndexCoordinator c) throws Exception {
        return FxTestSupport.field(c, "index");
    }

    /**
     * Rebuilds and waits for that walk to land: a caller queued behind the walk in the same FX turn is answered in
     * the runnable that applies it. A wait on {@code symbolCount() > 0} saw the first file of the apply, read off the
     * FX thread while the rest were still being put.
     */
    private static void buildAndSettle(IndexCoordinator c) throws Exception {
        CountDownLatch landed = new CountDownLatch(1);
        FxTestSupport.runOnFx(() -> {
            FxTestSupport.invoke(c, "rebuild");
            c.ensureBuilt(landed::countDown);
        });
        assertTrue(landed.await(30, TimeUnit.SECONDS), "the walk landed");
        FxTestSupport.drainFx(); // the rest of the runnable that applied it (the truncation status)
    }

    /** The index's symbol names for {@code query}, read on the FX thread that writes the index. */
    private static List<String> symbolNames(IndexCoordinator c, String query) throws Exception {
        return FxTestSupport.callOnFx(() -> indexOf(c).search(query).stream()
                .map(hit -> hit.symbol().name())
                .toList());
    }

    @Test
    void nothingIsIndexedUntilSomethingAsks() throws Exception {
        Files.writeString(project.resolve("A.java"), "class Alpha { void go() {} }\n");
        Harness h = harness(project);
        assertEquals(0, indexOf(h.coordinator()).symbolCount(), "indexing at construction would tax every window");
    }

    @Test
    void aBuildFindsTheProjectsSymbols() throws Exception {
        Files.writeString(project.resolve("B.java"), "class Beta {\n    void run() {\n    }\n}\n");
        Harness h = harness(project);
        buildAndSettle(h.coordinator());
        List<String> names = symbolNames(h.coordinator(), "beta");
        assertTrue(names.contains("Beta"), "expected Beta in " + names);
    }

    @Test
    void switchingProjectDropsThePreviousOnesSymbols() throws Exception {
        Files.writeString(project.resolve("C.java"), "class Gamma {}\n");
        Harness h = harness(project);
        buildAndSettle(h.coordinator());
        assertFalse(symbolNames(h.coordinator(), "gamma").isEmpty());
        FxTestSupport.runOnFx(() -> FxTestSupport.invoke(h.coordinator(), "onProjectChanged"));
        assertTrue(
                symbolNames(h.coordinator(), "gamma").isEmpty(),
                "answering with the previous project's symbols would send the user to another repository");
    }

    /**
     * A walk the cap cut short says so in the status bar, after whatever the build itself reports — a
     * partial index that looks complete sends the user hunting for a symbol that was simply never read.
     */
    @Test
    void anIndexCutShortByTheCapSaysSoInTheStatusBar() throws Exception {
        Files.createDirectories(project.resolve("cap"));
        for (String name : List.of("One", "Two", "Three")) {
            Files.writeString(project.resolve("cap").resolve(name + ".java"), "class Cap" + name + " {}\n");
        }
        Harness h = harness(project.resolve("cap"));
        h.coordinator().maxFiles = 2;

        buildAndSettle(h.coordinator());
        FxTestSupport.runOnFx(() -> {});

        String truncated = Messages.tr("status.index.truncated", 2);
        assertEquals(truncated, h.statuses().get(h.statuses().size() - 1), "statuses: " + h.statuses());
        assertEquals(
                2, (int) FxTestSupport.callOnFx(() -> indexOf(h.coordinator()).fileCount()));
    }

    @Test
    void aCompleteIndexDoesNotClaimToBePartial() throws Exception {
        Files.createDirectories(project.resolve("whole"));
        Files.writeString(project.resolve("whole").resolve("Whole.java"), "class Whole {}\n");
        Harness h = harness(project.resolve("whole"));

        buildAndSettle(h.coordinator());
        FxTestSupport.runOnFx(() -> {});

        String built = Messages.tr("status.index.built", 1, 1);
        assertEquals(built, h.statuses().get(h.statuses().size() - 1), "statuses: " + h.statuses());
    }

    @Test
    void withNoProjectItSaysSoRatherThanDoingNothing() throws Exception {
        Harness h = harness(null);
        FxTestSupport.runOnFx(() -> FxTestSupport.invoke(h.coordinator(), "gotoSymbol"));
        assertFalse(h.statuses().isEmpty(), "a command that silently no-ops reads as broken");
    }

    /**
     * {@code ensureBuilt} promises "then runs {@code then}". It dropped the callback when there was nothing
     * to build, which left Search Everywhere showing the previous query's rows for ever.
     */
    @Test
    void ensureBuiltSettlesAtOnceWhenThereIsNothingToBuild() throws Exception {
        int[] ran = {0};
        Harness noProject = harness(null);
        FxTestSupport.runOnFx(() -> noProject.coordinator().ensureBuilt(() -> ran[0]++));
        assertEquals(1, ran[0], "no project: the caller is still answered");

        Harness off = harness(project);
        FxTestSupport.runOnFx(() -> {
            FxTestSupport.<CoordinatorHost>field(off.coordinator(), "host")
                    .settings()
                    .setSymbolIndex(false);
            off.coordinator().ensureBuilt(() -> ran[0]++);
        });
        assertEquals(2, ran[0], "index switched off: the caller is still answered");
        assertFalse(off.coordinator().isBuilt(), "and nothing was walked on its behalf");
    }

    /** A second caller during a walk used to be dropped; every caller is answered when the walk lands. */
    @Test
    void everyCallerWaitingOnAWalkInFlightIsAnswered() throws Exception {
        Files.writeString(project.resolve("Waited.java"), "class Waited {}\n");
        Harness h = harness(project);
        List<String> order = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> {
            // One FX runnable: the walk cannot land between the two calls.
            h.coordinator()
                    .ensureBuilt(() -> order.add("first:" + h.coordinator().isBuilt()));
            h.coordinator()
                    .ensureBuilt(() -> order.add("second:" + h.coordinator().isBuilt()));
            assertTrue(order.isEmpty(), "neither runs before the walk lands");
        });
        Await.until(() -> order.size() >= 2, "both callers answered");
        FxTestSupport.drainFx();
        assertEquals(List.of("first:true", "second:true"), order);
    }

    @Test
    void disposeDoesNotThrow() throws Exception {
        Harness h = harness(project);
        FxTestSupport.runOnFx(() -> FxTestSupport.invoke(h.coordinator(), "dispose"));
    }

    /**
     * {@code searchFiles} selects the top {@code limit} with a bounded heap over cached relative paths
     * instead of relativizing everything and sorting every match (#876). As with the symbol side, the case
     * for the swap is that the output is unchanged — so this compares it against the algorithm it replaced.
     *
     * <p>The tree is built so that scores collide heavily: the same base names repeated under several
     * directories, which is exactly the shape a real project has and the shape where an eviction rule that
     * is subtly wrong about ties will diverge. A tree of distinct names would pass regardless.
     */
    @Test
    void fileSelectionReturnsExactlyWhatSortingEverythingWouldHave() throws Exception {
        String[] dirs = {"ui", "editor", "index", "ui/inner", "editor/deep"};
        String[] names = {"Main", "MainController", "Index", "Indexer", "Editor", "Search"};
        for (String d : dirs) {
            Files.createDirectories(project.resolve(d));
            for (String n : names) {
                Files.writeString(project.resolve(d).resolve(n + ".java"), "class " + n + " { void go() {} }\n");
            }
        }
        Harness h = harness(project);
        buildAndSettle(h.coordinator());

        List<String> rels = relativePathsOf(h.coordinator());
        assertFalse(rels.isEmpty(), "the walk found the tree");

        for (String q : List.of("m", "i", "e", "main", "index", "ui", "ui main", "editor", "zzz", "s")) {
            for (int limit : new int[] {1, 3, 5, 12, 40, 1000}) {
                List<String> actual = FxTestSupport.callOnFx(() -> hitPaths(h.coordinator(), q, limit));
                assertEquals(referenceFiles(rels, q, limit), actual, "query '" + q + "' limit " + limit);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> hitPaths(IndexCoordinator c, String query, int limit) {
        List<?> hits =
                (List<?>) FxTestSupport.call(c, "searchFiles", new Class[] {String.class, int.class}, query, limit);
        return hits.stream()
                .map(hit -> (String) FxTestSupport.call(hit, "relativePath", new Class[] {}))
                .toList();
    }

    @SuppressWarnings("unchecked")
    private static List<String> relativePathsOf(IndexCoordinator c) throws Exception {
        return FxTestSupport.callOnFx(() -> (List<String>) FxTestSupport.field(c, "projectRelPaths"));
    }

    /** The pre-#876 algorithm for the file source: score everything, sort it all, truncate. */
    private static List<String> referenceFiles(List<String> rels, String query, int limit) {
        record H(String rel, int score) {}
        List<H> hits = new ArrayList<>();
        for (String rel : rels) {
            FuzzyMatch.Match m = FuzzyMatch.ofPath(rel, query);
            if (m != null) {
                hits.add(new H(rel, m.score()));
            }
        }
        hits.sort(Comparator.comparingInt(H::score).reversed().thenComparing(H::rel));
        return hits.subList(0, Math.min(limit, hits.size())).stream()
                .map(H::rel)
                .toList();
    }

    /**
     * Search Everywhere's file rows come from the Project panel's project index once it is wired (Map refactor
     * stage 2): the Map's list and order — source, then vendored source, then tests — with scores that keep that order
     * through {@link com.editora.search.SearchEverywhere#merge}; {@code ensureSearchable} has the list there first.
     */
    @Test
    void withAProjectIndexTheFileRowsAreTheMapsListInItsOrder() throws Exception {
        Path root = project.resolve("shared");
        Files.createDirectories(root.resolve("src/test/app"));
        Files.createDirectories(root.resolve("src/main/app"));
        Files.createDirectories(root.resolve("vendor/app"));
        Files.writeString(root.resolve("vendor/app/Widget.java"), "class Widget {}\n");
        Files.writeString(root.resolve("src/test/app/Widget.java"), "class Widget {}\n");
        Files.writeString(root.resolve("src/main/app/Widget.java"), "class Widget {}\n");
        Harness h = harness(root);
        ExecutorService thread = Executors.newSingleThreadExecutor();
        try {
            ProjectFileIndex index = new ProjectFileIndex(
                    thread,
                    Platform::runLater,
                    () -> new ProjectFileList.Settings(false, false),
                    () -> false,
                    relisted -> {});
            CountDownLatch ready = new CountDownLatch(1);
            FxTestSupport.runOnFx(() -> {
                h.coordinator().setFileIndex(index);
                h.coordinator().ensureSearchable(ready::countDown);
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS), "ensureSearchable ran its callback");
            List<SearchEverywhere.Item> rows =
                    FxTestSupport.callOnFx(() -> h.coordinator().fileItems("Widget.java"));
            assertEquals(
                    List.of("src/main/app", "vendor/app", "src/test/app"),
                    rows.stream().map(SearchEverywhere.Item::detail).toList());
            for (int i = 1; i < rows.size(); i++) {
                assertTrue(rows.get(i - 1).score() > rows.get(i).score(), "scores keep the order: " + rows);
            }
            List<SearchEverywhere.Item> merged = SearchEverywhere.flatten(SearchEverywhere.merge(rows));
            assertEquals(rows, merged, "the merge keeps the index's order");
            assertEquals(
                    root.resolve("src/main/app/Widget.java").toAbsolutePath().normalize(),
                    rows.getFirst().payload());
        } finally {
            thread.shutdownNow();
        }
    }

    /**
     * Regression: in a project with no {@code .gitignore}, Go to File offered
     * {@code target/classes/demo/HelloApp.class} above {@code src/main/java/demo/HelloApp.java}. Build output comes
     * after the sources.
     */
    @Test
    void buildOutputIsListedAfterTheSources() throws Exception {
        Path root = project.resolve("nogitignore");
        Files.createDirectories(root.resolve("src/main/java/demo"));
        Files.createDirectories(root.resolve("target/classes/demo"));
        Files.writeString(root.resolve("src/main/java/demo/HelloApp.java"), "class HelloApp {}\n");
        Files.write(root.resolve("target/classes/demo/HelloApp.class"), new byte[] {(byte) 0xCA, (byte) 0xFE});
        Harness h = harness(root);
        ExecutorService thread = Executors.newSingleThreadExecutor();
        try {
            ProjectFileIndex index = new ProjectFileIndex(
                    thread,
                    Platform::runLater,
                    () -> new ProjectFileList.Settings(false, false),
                    () -> false,
                    relisted -> {});
            CountDownLatch ready = new CountDownLatch(1);
            FxTestSupport.runOnFx(() -> {
                h.coordinator().setFileIndex(index);
                h.coordinator().ensureSearchable(ready::countDown);
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS), "ensureSearchable ran its callback");
            List<SearchEverywhere.Item> rows =
                    FxTestSupport.callOnFx(() -> h.coordinator().fileItems("HelloApp"));
            assertEquals(
                    List.of("HelloApp.java", "HelloApp.class"),
                    rows.stream().map(SearchEverywhere.Item::label).toList(),
                    "the source first");
        } finally {
            thread.shutdownNow();
        }
    }
}
