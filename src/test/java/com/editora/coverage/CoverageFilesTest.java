package com.editora.coverage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Reports found where the tools write them, at the root and in a module right under it, and read together. */
class CoverageFilesTest {

    private static void write(Path p, String text) throws Exception {
        Files.createDirectories(p.getParent());
        Files.writeString(p, text);
    }

    @Test
    void foundAtTheRootAndInModulesNotInSkippedFolders(@TempDir Path root) throws Exception {
        write(root.resolve("coverage/lcov.info"), "SF:web/a.ts\nDA:1,1\nend_of_record\n");
        write(
                root.resolve("core/target/site/jacoco/jacoco.xml"),
                "<report name=\"r\"><package name=\"com/x\"><sourcefile name=\"A.java\">"
                        + "<line nr=\"2\" mi=\"1\" ci=\"0\" mb=\"0\" cb=\"0\"/></sourcefile></package></report>");
        write(root.resolve("node_modules/dep/coverage/lcov.info"), "SF:dep.js\nDA:1,0\nend_of_record\n");
        write(root.resolve("coverage.txt"), "Our coverage goals: 80%.\n"); // a coverage.txt that is no report
        write(root.resolve("go.mod"), "module example.com/m\n");
        write(root.resolve("coverage.out"), "mode: set\nexample.com/m/pkg/g.go:1.1,1.9 1 1\n");

        List<CoverageFiles.Found> found = CoverageFiles.find(root);
        assertEquals(
                List.of("core/target/site/jacoco/jacoco.xml", "coverage.out", "coverage.txt", "coverage/lcov.info"),
                found.stream()
                        .map(f -> root.relativize(f.file()).toString().replace('\\', '/'))
                        .sorted()
                        .toList());

        CoverageReport r = CoverageFiles.read(root, found);
        assertEquals(3, r.files().size(), "the notes are skipped, node_modules is never looked in");
        FileCoverage java = r.forFile(root.resolve("core/src/main/java/com/x/A.java"));
        assertNotNull(java);
        assertEquals(LineHit.MISSED, java.hit(2));
        FileCoverage go = r.forFile(root.resolve("pkg/g.go"));
        assertNotNull(go, "the Go profile's import path is a path under go.mod's module");
        assertEquals(LineHit.COVERED, go.hit(1));
    }

    /**
     * Release review RUN-12: every report was read whole (up to 128 MB each, any number of them), and a file that is
     * no report too, before it was told apart.
     */
    @Test
    void oneLookReadsAtMostItsBudgetAndTellsANonReportFromItsStart(@TempDir Path root) throws Exception {
        write(root.resolve("a/coverage/lcov.info"), "SF:src/a.ts\nDA:1,1\nend_of_record\n");
        write(root.resolve("b/coverage/lcov.info"), "SF:src/b.ts\nDA:1,0\nend_of_record\n");
        List<CoverageFiles.Found> found = CoverageFiles.find(root).stream()
                .sorted(java.util.Comparator.comparing(f -> f.file().toString()))
                .toList();
        long first = Files.size(found.get(0).file());
        CoverageReport within = CoverageFiles.read(root, found, first);
        assertEquals(1, within.files().size(), "the second would pass the budget: left out");
        assertNotNull(within.forFile(root.resolve("a/src/a.ts")));
        assertEquals(2, CoverageFiles.read(root, found, first * 2).files().size());

        // A big file of notes is told apart by its first few KB.
        Path notes = root.resolve("coverage.txt");
        write(notes, "Coverage goals\n" + "x".repeat(CoverageFiles.SNIFF_BYTES * 4) + "\nSF:not/at/the/start\n");
        assertNull(CoverageFiles.sniff(notes));
        assertEquals(
                CoverageReport.Format.LCOV, CoverageFiles.sniff(found.get(0).file()));
    }

    @Test
    void aBrokenReportLeavesTheOthers(@TempDir Path root) throws Exception {
        write(root.resolve("coverage.xml"), "<coverage><packages><package><classes><class filename=");
        write(root.resolve("lcov.info"), "SF:a.py\nDA:3,0\nend_of_record\n");
        CoverageReport r = CoverageFiles.read(root, CoverageFiles.find(root));
        assertEquals(1, r.files().size());
    }

    /**
     * Release review RUN-3: two packages' LCOV reports both name {@code src/index.ts}; each is its own package's file,
     * not one merged file, and a root report's {@code index.js} is the root's file only. A JaCoCo path stays a
     * source root's, but only under the module that wrote it.
     */
    @Test
    void aReportsRelativePathsBelongToItsOwnFolder(@TempDir Path root) throws Exception {
        write(root.resolve("frontend/coverage/lcov.info"), "SF:src/index.ts\nDA:1,1\nDA:2,1\nend_of_record\n");
        write(root.resolve("backend/coverage/lcov.info"), "SF:src/index.ts\nDA:1,0\nend_of_record\n");
        write(root.resolve("lcov.info"), "SF:index.js\nDA:1,1\nend_of_record\n");
        String jacoco = "<report name=\"r\"><package name=\"com/x\"><sourcefile name=\"A.java\">"
                + "<line nr=\"2\" mi=\"%d\" ci=\"%d\" mb=\"0\" cb=\"0\"/></sourcefile></package></report>";
        write(root.resolve("core/target/site/jacoco/jacoco.xml"), jacoco.formatted(0, 1));
        write(root.resolve("api/target/site/jacoco/jacoco.xml"), jacoco.formatted(1, 0));

        CoverageReport r = CoverageFiles.read(root, CoverageFiles.find(root));
        assertEquals(5, r.files().size(), "each package's file its own: " + r.files());

        FileCoverage front = r.forFile(root.resolve("frontend/src/index.ts"));
        FileCoverage back = r.forFile(root.resolve("backend/src/index.ts"));
        assertNotNull(front);
        assertNotNull(back);
        assertEquals(LineHit.COVERED, front.hit(1));
        assertEquals(2, front.total(), "not merged with the backend's");
        assertEquals(LineHit.MISSED, back.hit(1));
        assertEquals(1, back.total());

        assertNotNull(r.forFile(root.resolve("index.js")));
        assertNull(r.forFile(root.resolve("lib/index.js")), "the root's index.js only");
        assertNull(r.forFile(root.resolve("other/src/index.ts")), "no report was written for this package");

        FileCoverage core = r.forFile(root.resolve("core/src/main/java/com/x/A.java"));
        FileCoverage api = r.forFile(root.resolve("api/src/main/java/com/x/A.java"));
        assertNotNull(core);
        assertNotNull(api);
        assertEquals(LineHit.COVERED, core.hit(2));
        assertEquals(LineHit.MISSED, api.hit(2), "each module's own A.java");
    }

    @Test
    void aReportsFolderIsTheModuleItWasWrittenFor() {
        Path root = Path.of("/w");
        assertEquals(root.resolve("frontend"), CoverageFiles.folderOf(root.resolve("frontend/coverage/lcov.info")));
        assertEquals(root.resolve("core"), CoverageFiles.folderOf(root.resolve("core/target/site/jacoco/jacoco.xml")));
        assertEquals(root, CoverageFiles.folderOf(root.resolve("lcov.info")));
        assertEquals(root.resolve("x/y"), CoverageFiles.folderOf(root.resolve("x/y/other.xml")));
    }
}
