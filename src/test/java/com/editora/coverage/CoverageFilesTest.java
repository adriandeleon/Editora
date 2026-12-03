package com.editora.coverage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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

    @Test
    void aBrokenReportLeavesTheOthers(@TempDir Path root) throws Exception {
        write(root.resolve("coverage.xml"), "<coverage><packages><package><classes><class filename=");
        write(root.resolve("lcov.info"), "SF:a.py\nDA:3,0\nend_of_record\n");
        CoverageReport r = CoverageFiles.read(root, CoverageFiles.find(root));
        assertEquals(1, r.files().size());
    }
}
