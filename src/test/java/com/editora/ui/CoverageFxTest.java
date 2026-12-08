package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.scene.Node;
import javafx.scene.Parent;

import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.perf.OffFx;
import com.editora.testkit.Await;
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
 * Coverage in an editor buffer: a project's LCOV report marks the file's lines in the gutter and gives the status
 * bar its percentage; the marks follow an inserted line, fade once the file is newer than the report, follow a
 * rewritten report, and go when the setting is turned off. Next Uncovered Line moves the caret.
 */
@Tag("fx")
class CoverageFxTest {

    @TempDir
    Path root;

    private final Settings settings = new Settings();
    private final List<String> echoes = new ArrayList<>();
    private @Nullable String segment;
    private @Nullable EditorBuffer buffer;
    private @Nullable CoverageCoordinator coverage;
    private @Nullable Path report;
    private @Nullable Path source;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        OffFx.runnerForTest((name, task) -> task.run()); // a look's answer lands before refresh() returns
        source = root.resolve("src/a.py");
        Files.createDirectories(source.getParent());
        Files.writeString(source, "def f(x):\n    if x:\n        return 1\n    return 2\n");
        report = root.resolve("coverage/lcov.info");
        Files.createDirectories(report.getParent());
        Files.writeString(
                report, "SF:src/a.py\nDA:1,1\nDA:2,1\nBRDA:2,0,0,1\nBRDA:2,0,1,0\nDA:3,1\nDA:4,0\nend_of_record\n");
        Path sourceFile = source;
        String content = Files.readString(sourceFile);
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent(content);
            b.setPath(sourceFile);
            buffer = b;
            coverage = new CoverageCoordinator(new Host(), (text, tip) -> segment = text);
        });
    }

    @AfterEach
    void tearDown() {
        OffFx.runnerForTest(null);
    }

    private final class Host extends CoordinatorHostStub {
        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public Path projectRoot() {
            return root;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            if (buffer != null) {
                action.accept(buffer);
            }
        }

        @Override
        public EditorBuffer activeBuffer() {
            return buffer;
        }

        @Override
        public void setStatus(String message) {
            echoes.add(message);
        }
    }

    private EditorBuffer b() {
        assertTrue(buffer != null);
        return buffer;
    }

    private CoverageCoordinator c() {
        assertTrue(coverage != null);
        return coverage;
    }

    /** The coverage mark's style classes in the gutter graphic of area {@code line}, or null when it has none. */
    private @Nullable List<String> gutterMark(int line) {
        Node row = b().getFoldManager().gutterFactory(true).apply(line);
        return find(row);
    }

    private static @Nullable List<String> find(Node n) {
        if (n.getStyleClass().contains("coverage-mark")) {
            return List.copyOf(n.getStyleClass());
        }
        if (n instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                List<String> found = find(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Test
    void marksFollowEditsFadeAndFollowANewReport() throws Exception {
        FxTestSupport.runOnFx(() -> {
            c().reload();
            assertEquals(tr("status.coverage.loaded", 1, 1, 75), echoes.getLast());
            assertEquals("coverage-covered", b().coverageAt(0));
            assertEquals("coverage-partial", b().coverageAt(1), "one of line 2's branches never ran");
            assertEquals("coverage-missed", b().coverageAt(3));
            assertEquals(tr("statusbar.coverage", 75), segment);
            List<String> mark = gutterMark(3);
            assertTrue(mark != null && mark.contains("coverage-missed") && !mark.contains("coverage-stale"), "" + mark);

            c().nextUncoveredLine();
            assertEquals(1, b().getFocusedArea().getCurrentParagraph(), "the partial line first");
            c().nextUncoveredLine();
            assertEquals(3, b().getFocusedArea().getCurrentParagraph());

            b().getArea().insertText(0, "import os\n");
        });
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(() -> "coverage-missed".equals(b().coverageAt(4)));
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                "the marks to follow the inserted line");
        FxTestSupport.runOnFx(() -> {
            assertNull(b().coverageAt(0), "a line typed since the report has no mark");
            assertEquals("coverage-covered", b().coverageAt(1));
        });

        // Saved after the report was written: the marks fade until the tests run again.
        Path src = source;
        assertTrue(src != null && report != null);
        Files.setLastModifiedTime(
                src, FileTime.fromMillis(Files.getLastModifiedTime(report).toMillis() + 60_000));
        FxTestSupport.runOnFx(() -> {
            c().refresh();
            List<String> mark = gutterMark(4);
            assertTrue(mark != null && mark.contains("coverage-stale"), "" + mark);
        });

        // The tests ran again and rewrote the report: every line ran now, and nothing is faded.
        Files.writeString(report, "SF:src/a.py\nDA:1,1\nDA:2,1\nDA:3,1\nDA:4,1\nDA:5,1\nend_of_record\n");
        Files.setLastModifiedTime(
                report, FileTime.fromMillis(Files.getLastModifiedTime(src).toMillis() + 60_000));
        FxTestSupport.runOnFx(() -> {
            c().refresh();
            assertEquals(tr("statusbar.coverage", 100), segment);
            List<String> mark = gutterMark(4);
            assertTrue(
                    mark != null && mark.contains("coverage-covered") && !mark.contains("coverage-stale"), "" + mark);
            int before = echoes.size();
            c().nextUncoveredLine();
            assertEquals(tr("status.coverage.allCovered"), echoes.get(before));
        });
    }

    /** The Project Map is told each report shown, and an empty one when coverage goes off (round 3, item 8). */
    @Test
    void theMapIsToldEachReportAndNoneWhenCoverageGoesOff() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<com.editora.coverage.CoverageReport> told = new java.util.ArrayList<>();
            c().setOnReport(told::add);
            assertEquals(1, told.size(), "told at once what is shown: nothing yet");
            assertTrue(told.getLast().isEmpty());
            c().reload();
            assertEquals(2, told.size());
            assertEquals(1, told.getLast().files().size());
            c().refresh(); // the same reports: not read again, not told again
            assertEquals(2, told.size());
            settings.setCoverage(false);
            c().settingsChanged();
            assertTrue(told.getLast().isEmpty(), "off: the Map shows none");
        });
    }

    @Test
    void turnedOffThereAreNoMarksAndNoSlot() throws Exception {
        FxTestSupport.runOnFx(() -> {
            c().refresh();
            assertTrue(b().hasCoverage());
            settings.setCoverage(false);
            c().settingsChanged();
            assertFalse(b().hasCoverage());
            assertNull(gutterMark(0), "no slot is kept");
            assertNull(segment);
            c().reload();
            assertEquals(tr("status.coverage.off"), echoes.getLast());
        });
    }

    @Test
    void aFileNoReportSpeaksOfHasNoSlot() throws Exception {
        Path other = root.resolve("src/b.py");
        Files.writeString(other, "x = 1\n");
        FxTestSupport.runOnFx(() -> {
            b().setPath(other);
            c().refresh();
            assertFalse(b().hasCoverage());
            assertNull(gutterMark(0));
            assertNull(segment);
            c().nextUncoveredLine();
            assertEquals(tr("status.coverage.noneForFile"), echoes.getLast());
        });
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Release review RUN-4: lines inserted, then saved. The map goes back to the identity, but the report still
     * describes the file before the save: the marks stay on the lines theirs went to and fade at once, through a
     * look that reads the same report again, until a newer report is written.
     */
    @Test
    void aSaveKeepsTheMarksOnTheirLinesFaded() throws Exception {
        FxTestSupport.runOnFx(() -> {
            c().reload();
            b().getArea().insertText(0, "import os\nimport sys\n");
        });
        Await.until(
                () -> onFx(() -> "coverage-missed".equals(b().coverageAt(5))),
                "the marks to follow the inserted lines");
        Path src = source;
        assertTrue(src != null && report != null);
        Files.writeString(src, FxTestSupport.callOnFx(() -> b().getArea().getText()));
        Files.setLastModifiedTime(
                src, FileTime.fromMillis(Files.getLastModifiedTime(report).toMillis() + 60_000));
        FxTestSupport.runOnFx(() -> b().markClean()); // saved
        Await.until(
                () -> onFx(() -> {
                    List<String> mark = gutterMark(5);
                    return mark != null && mark.contains("coverage-stale");
                }),
                "the marks faded at once after the save");
        FxTestSupport.runOnFx(() -> {
            assertEquals("coverage-missed", b().coverageAt(5), "line 4 of the report is buffer line 6 now");
            assertEquals("coverage-covered", b().coverageAt(2));
            assertNull(b().coverageAt(0), "the inserted lines have none");
            assertNull(b().coverageAt(1));

            c().refresh(); // the same report, looked at again (a tab switch, a refocus)
            assertEquals("coverage-missed", b().coverageAt(5), "still where the lines went");
            assertNull(b().coverageAt(0));
        });

        // The tests ran again: the new report's lines are the saved file's, taken as they are.
        Files.writeString(report, "SF:src/a.py\nDA:1,0\nDA:3,1\nDA:6,1\nend_of_record\n");
        Files.setLastModifiedTime(
                report, FileTime.fromMillis(Files.getLastModifiedTime(src).toMillis() + 60_000));
        FxTestSupport.runOnFx(() -> {
            c().refresh();
            assertEquals("coverage-missed", b().coverageAt(0));
            assertEquals("coverage-covered", b().coverageAt(5));
            List<String> mark = gutterMark(5);
            assertTrue(mark != null && !mark.contains("coverage-stale"), "" + mark);
        });
    }
}
