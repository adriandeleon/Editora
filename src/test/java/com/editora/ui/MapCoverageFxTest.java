package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.coverage.CoverageReport;
import com.editora.coverage.FileCoverage;
import com.editora.coverage.LineHit;
import com.editora.perf.OffFx;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Test coverage on the Project Map (Map gaps round 3, item 8): the rows, their tooltip, and a card's gutter. */
@Tag("fx")
class MapCoverageFxTest {

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static FileCoverage coverage(String path, LineHit... hits) {
        TreeMap<Integer, LineHit> lines = new TreeMap<>();
        for (int i = 0; i < hits.length; i++) {
            lines.put(i + 1, hits[i]);
        }
        return new FileCoverage(path, lines);
    }

    @Test
    void theRowsShowTheReportAndANewRootOrAHiddenMapResolvesItAgain() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project")).toRealPath();
        Path a = Files.writeString(
                Files.createDirectories(project.resolve("src/com/acme")).resolve("A.java"), "class A {}\n");
        Files.writeString(Files.createDirectories(project.resolve("docs")).resolve("notes.md"), "# notes\n");
        CoverageReport report = new CoverageReport(List.of(
                coverage("com/acme/A.java", LineHit.COVERED, LineHit.COVERED, LineHit.PARTIAL, LineHit.MISSED)));
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(made), 1200, 800));
            stage[0].show();
            made.setRoot(project);
            return made;
        });
        try {
            Region surface = FxTestSupport.callOnFx(() -> FxTestSupport.field(view, "surface"));
            waitFor(() -> (boolean)
                    FxTestSupport.call(surface, "contains", new Class<?>[] {Path.class}, project.resolve("src")));
            FxTestSupport.runOnFx(() -> view.setCoverage(report));
            waitFor(() -> view.coverage().of(a).any());
            FxTestSupport.runOnFx(() -> {
                assertEquals(
                        new ProjectMapCoverage.Lines(3, 1, 4), view.coverage().of(project.resolve("src")));
                ProjectMapModel.Entry src = new ProjectMapModel.Entry(project.resolve("src"), project, 1, true);
                String tip = (String)
                        FxTestSupport.call(surface, "tooltipText", new Class<?>[] {ProjectMapModel.Entry.class}, src);
                assertTrue(tip.contains(tr("project.map.tooltip.coverage", 75, 3, 4)), tip);
                ProjectMapModel.Entry docs = new ProjectMapModel.Entry(project.resolve("docs"), project, 1, true);
                String plain = (String)
                        FxTestSupport.call(surface, "tooltipText", new Class<?>[] {ProjectMapModel.Entry.class}, docs);
                assertFalse(plain.contains("%"), plain);

                // Hidden: a new report waits for the show; no report clears at once on the show.
                view.setShowing(false);
                view.setCoverage(CoverageReport.EMPTY);
                assertTrue(view.coverage().of(a).any(), "nothing is done while nobody looks");
                view.setShowing(true);
                assertFalse(view.coverage().of(a).any(), "the show clears it");
                view.setCoverage(report);
            });
            waitFor(() -> view.coverage().of(a).any());
            // A new root finds the report's files below it again.
            // The old report, resolved for the old root, already counts src/com (and the project above it), so
            // what the new root's resolve brings is told apart by the coverage being another one, not by a path both
            // count. Its resolve is held until the new root is set, so every run takes the order CI hit by chance:
            // the old report still shown when the wait starts.
            List<Runnable> held = new CopyOnWriteArrayList<>();
            ProjectMapCoverage[] before = new ProjectMapCoverage[1];
            OffFx.runnerForTest((name, task) -> {
                if ("map-coverage".equals(name)) {
                    held.add(task);
                } else {
                    Thread.ofVirtual().name(name).start(task);
                }
            });
            try {
                FxTestSupport.runOnFx(() -> {
                    before[0] = view.coverage();
                    view.setRoot(project.resolve("src"));
                });
            } finally {
                OffFx.runnerForTest(null);
            }
            assertEquals(1, held.size(), "the new root resolves the report again");
            held.forEach(task -> Thread.ofVirtual().name("map-coverage").start(task));
            waitFor(() -> view.coverage() != before[0]);
            FxTestSupport.runOnFx(() -> {
                assertTrue(view.coverage().of(project.resolve("src/com")).any(), "below the new root");
                assertFalse(view.coverage().of(project).any(), "above the new root");
            });
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    @Test
    void aCardsGutterHasTheEditorsCoverageStripe() throws Exception {
        Path file = Files.writeString(temp.resolve("C.java"), "class C {\n  int x;\n  int y;\n}\n");
        MapCardGutter.Source source = path -> new MapCardGutter.Marks(
                false, Map.of(), java.util.Set.of(), false, false, Map.of(0, "coverage-covered", 2, "coverage-missed"));
        FxTestSupport.runOnFx(() -> {
            ProjectMapPreview card = new ProjectMapPreview(ignored -> {});
            card.setGutterSource(source);
            Stage stage = new Stage();
            stage.setScene(new Scene(new Pane(card), 900, 700));
            stage.show();
            try {
                card.showFile(
                        file,
                        new ProjectMapPreview.Content(Files.readString(file), false),
                        (w, h, pw, ph) -> new ProjectMapPreview.Placement(0, 0, 600, 400));
                assertEquals(List.of("coverage-mark", "coverage-covered"), mark(card, 0));
                assertEquals(List.of("coverage-mark"), mark(card, 1), "a line the report says nothing of");
                assertEquals(List.of("coverage-mark", "coverage-missed"), mark(card, 2));
                // MAP-5: the file changed after the report was written: faded, as the editor fades its own.
                card.setGutterSource(path -> new MapCardGutter.Marks(
                        false, Map.of(), java.util.Set.of(), false, false, Map.of(0, "coverage-covered"), true));
                assertEquals(List.of("coverage-mark", "coverage-covered", "coverage-stale"), mark(card, 0));
                assertEquals(List.of("coverage-mark"), mark(card, 1), "nothing to fade");
                card.setGutterSource(path -> MapCardGutter.Marks.NONE);
                assertEquals(null, mark(card, 0), "no report: no stripe column");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            } finally {
                card.dispose();
                stage.close();
            }
        });
    }

    /** The coverage stripe's classes on the card's gutter row {@code paragraph}, or null with none. */
    private static List<String> mark(ProjectMapPreview card, int paragraph) {
        HBox row = (HBox) card.editor().getParagraphGraphicFactory().apply(paragraph);
        for (Node child : row.getChildren()) {
            if (child.getStyleClass().contains("coverage-mark")) {
                return List.copyOf(child.getStyleClass());
            }
        }
        return null;
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        OnFx.until(condition::getAsBoolean, "the condition", Duration.ofSeconds(15));
    }
}
