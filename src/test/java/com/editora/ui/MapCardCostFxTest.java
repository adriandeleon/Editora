package com.editora.ui;

import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What an open Project Map code card costs, so ⋯ → Most Open Cards (Map gaps round 4, item 4) offers no bound whose
 * cost is unknown: live heap and scene nodes per card, and the frames an idle map draws, with the most cards it offers
 * open. Counts rather than times, as {@link PerfBudgetFxTest}'s budgets are, so it holds on a shared runner. Each value
 * is printed as a {@code PERF-BUDGET map_cards.*} line.
 */
@Tag("fx")
class MapCardCostFxTest {

    /** Live heap per open card of a 20–60 KB Java source, in MB (measured 2.273–2.277 on 2026-12-03, Linux, headless). */
    static final double HEAP_MB_PER_CARD = 2.6;
    /** Scene-graph nodes per open card (measured 275.1 on 2026-12-03). */
    static final double SCENE_NODES_PER_CARD = 310;
    /** Root layout passes an idle map with the most cards open asks for in 10 s: no card's caret blinks there. */
    static final double IDLE_FRAMES_PER_10S = 2; // measured 0

    private static final Path SRC = Path.of("src/main/java/com/editora");

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void theMostCardsOfferedStayWithinTheirBudgetAndLeaveNothingWhenClosed() throws Exception {
        int most = MapCards.CARD_LIMITS.getLast();
        Path project = Files.createDirectories(temp.resolve("project")).toRealPath();
        List<Path> files = new ArrayList<>();
        for (Path source : mediumSources(most + 1)) {
            files.add(Files.copy(source, project.resolve(source.getFileName())));
        }
        assertEquals(most + 1, files.size(), "enough sources to measure with");
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            stage[0] = new Stage();
            // 900 high, not 1000: JavaFX's headless screen is 1000 x 1000, and a window reaching past its last row
            // makes
            // HeadlessWindow.blit throw IndexOutOfBoundsException on the FX thread for every frame it copies.
            stage[0].setScene(new Scene(new StackPane(made), 1600, 900));
            stage[0].show();
            made.setRoot(project);
            made.setCardLimit(most);
            return made;
        });
        try {
            Region surface = FxTestSupport.callOnFx(() -> FxTestSupport.field(view, "surface"));
            waitFor(() -> (boolean) FxTestSupport.call(surface, "contains", new Class<?>[] {Path.class}, files.get(0)));
            // One card opened and closed first, so what every card shares (the grammar, caches) is in the baseline.
            ProjectMapPreview warm = FxTestSupport.callOnFx(() -> view.cards.openFileCard(files.getLast()));
            waitFor(() -> warm.editor().getLength() > 0);
            FxTestSupport.runOnFx(() -> view.cards.close(warm));
            OnFx.pulses(120);
            double heap0 = liveMb();
            int nodes0 =
                    FxTestSupport.callOnFx(() -> countNodes(stage[0].getScene().getRoot()));

            List<WeakReference<ProjectMapPreview>> refs = new ArrayList<>();
            for (int i = 0; i < most; i++) {
                Path file = files.get(i);
                ProjectMapPreview card = FxTestSupport.callOnFx(() -> view.cards.openFileCard(file));
                waitFor(() -> card.editor().getLength() > 0);
                refs.add(new WeakReference<>(card));
            }
            assertEquals(
                    most, FxTestSupport.callOnFx(() -> view.cards.openCards().size()));
            OnFx.pulses(180);
            double heapPerCard = (liveMb() - heap0) / most;
            double nodesPerCard =
                    (FxTestSupport.callOnFx(() -> countNodes(stage[0].getScene().getRoot())) - nodes0) / (double) most;

            AtomicInteger frames = new AtomicInteger();
            FxTestSupport.runOnFx(() -> {
                stage[0].getScene().getRoot().requestFocus(); // no card's caret blinks
                // Times the window's root is marked for a layout pass, as PerfBudgetFxTest counts them.
                stage[0].getScene().getRoot().needsLayoutProperty().addListener((obs, was, now) -> {
                    if (now) {
                        frames.incrementAndGet();
                    }
                });
            });
            OnFx.pulses(60);
            frames.set(0);
            long t0 = System.nanoTime();
            OnFx.pulses(600);
            double idleFramesPer10s = frames.get() * 10e9 / (System.nanoTime() - t0);

            report("heap_mb_per_card", heapPerCard, HEAP_MB_PER_CARD);
            report("scene_nodes_per_card", nodesPerCard, SCENE_NODES_PER_CARD);
            report("idle_root_layouts_per_10s_at_" + most, idleFramesPer10s, IDLE_FRAMES_PER_10S);

            FxTestSupport.runOnFx(() -> view.cards.closeAll());
            OnFx.pulses(120);
            // One look: a closed card has nothing left to wait for. (19 of 24 held here was the map's card area
            // dropped from its scene's dirty list by an icon snapshot inside a layout pass: MapIconSnapshotFxTest.)
            long alive = reachable(refs);
            report("cards_reachable_after_close", alive, 0);
            assertEquals(0, alive, "a closed card is still reachable: every card opened leaks its editor");
            assertWithin("MB of live heap per open Map card", heapPerCard, HEAP_MB_PER_CARD);
            assertWithin("scene nodes per open Map card", nodesPerCard, SCENE_NODES_PER_CARD);
            assertWithin(
                    "root layouts an idle map with " + most + " cards does in 10 s",
                    idleFramesPer10s,
                    IDLE_FRAMES_PER_10S);
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    /** How many of {@code refs} are still held, after collecting. */
    private static long reachable(List<WeakReference<ProjectMapPreview>> refs) throws Exception {
        liveMb();
        return refs.stream().filter(ref -> ref.get() != null).count();
    }

    private static List<Path> mediumSources(int n) throws Exception {
        try (var st = Files.walk(SRC)) {
            return st.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> p.toFile().length() > 20_000 && p.toFile().length() < 60_000)
                    .sorted()
                    .limit(n)
                    .toList();
        }
    }

    /**
     * The live heap: read straight after a collection. Read after pulses instead, it counted the garbage of the
     * frames they rendered, which on a JVM running the headless platform's pixel copy unoptimised is 37-40 MB a frame
     * ({@code PerfBudgetFxTest.pixelCopyKbPerFrame}).
     */
    private static double liveMb() throws Exception {
        for (int i = 0; i < 5; i++) {
            OnFx.pulses(10);
            System.gc();
        }
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() / 1048576.0;
    }

    private static int countNodes(Node n) {
        int c = 1;
        if (n instanceof Parent p) {
            for (Node k : p.getChildrenUnmodifiable()) {
                c += countNodes(k);
            }
        }
        return c;
    }

    private static void report(String key, double value, double budget) {
        System.out.printf("PERF-BUDGET map_cards.%s=%.3f budget=%.3f%n", key, value, budget);
    }

    private static void assertWithin(String what, double value, double budget) {
        assertTrue(
                value <= budget,
                String.format(
                        "%s: %.3f, over its budget of %.3f (docs/performance.md, \"Per-change check\")",
                        what, value, budget));
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        OnFx.until(condition::getAsBoolean, "the condition", Duration.ofSeconds(30));
    }
}
