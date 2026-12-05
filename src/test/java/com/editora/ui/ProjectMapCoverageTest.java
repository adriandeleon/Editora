package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.editora.coverage.CoverageReport;
import com.editora.coverage.FileCoverage;
import com.editora.coverage.LineHit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The coverage the Project Map shows (Map gaps round 3, item 8): report files found in the project, added up. */
class ProjectMapCoverageTest {

    @TempDir
    Path temp;

    private static FileCoverage coverage(String path, LineHit... hits) {
        TreeMap<Integer, LineHit> lines = new TreeMap<>();
        for (int i = 0; i < hits.length; i++) {
            lines.put(i + 1, hits[i]);
        }
        return new FileCoverage(path, lines);
    }

    @Test
    void filesAreAddedUpIntoTheirFoldersBelowTheRoot() {
        Path root = temp.toAbsolutePath();
        Map<Path, FileCoverage> files = Map.of(
                root.resolve("src/a/A.java"), coverage("A.java", LineHit.COVERED, LineHit.PARTIAL, LineHit.MISSED),
                root.resolve("src/B.java"), coverage("B.java", LineHit.COVERED),
                temp.getParent().resolve("Outside.java"), coverage("Outside.java", LineHit.MISSED));
        ProjectMapCoverage shown = new ProjectMapCoverage(files, root);
        assertEquals(new ProjectMapCoverage.Lines(2, 1, 3), shown.of(root.resolve("src/a/A.java")));
        assertEquals(66, shown.of(root.resolve("src/a/A.java")).percent(), "a partial line ran: 2 of 3");
        assertEquals(new ProjectMapCoverage.Lines(3, 1, 4), shown.of(root.resolve("src")));
        assertEquals(75, shown.of(root).percent());
        assertFalse(shown.of(temp.getParent()).any(), "nothing above the root");
        assertFalse(shown.of(root.resolve("docs")).any());
        assertTrue(ProjectMapCoverage.NONE.isEmpty());
        assertEquals(0, ProjectMapCoverage.Lines.ZERO.percent());
    }

    @Test
    void aReportsRelativeAndAbsoluteFilesAreFoundInTheProjectAndBuildOutputIsLeftOut() throws Exception {
        Path root = temp.toRealPath();
        Path foo = write(root.resolve("src/main/java/com/acme/Foo.java"));
        Path bar = write(root.resolve("web/bar.js"));
        write(root.resolve("target/classes/com/acme/Foo.java")); // build output, gitignored
        write(root.resolve("src/main/java/com/acme/Other.java")); // the report says nothing of it
        Files.writeString(root.resolve(".gitignore"), "target/\n");
        CoverageReport report = new CoverageReport(List.of(
                coverage("com/acme/Foo.java", LineHit.COVERED, LineHit.MISSED), // JaCoCo: package-relative
                coverage(bar.toString(), LineHit.COVERED))); // LCOV: absolute
        Map<Path, FileCoverage> found = ProjectMapCoverage.resolve(report, root, () -> false);
        assertEquals(Map.of(foo, report.files().get(0), bar, report.files().get(1)), found);
        ProjectMapCoverage shown = new ProjectMapCoverage(found, root);
        assertEquals(new ProjectMapCoverage.Lines(2, 0, 3), shown.of(root));
        assertEquals(Map.of(), ProjectMapCoverage.resolve(CoverageReport.EMPTY, root, () -> false));
        assertEquals(Map.of(), ProjectMapCoverage.resolve(report, root, () -> true), "cancelled: nothing");
    }

    private static Path write(Path file) throws Exception {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, "x\n");
    }
}
