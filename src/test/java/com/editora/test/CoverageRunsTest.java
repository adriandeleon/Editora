package com.editora.test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.editora.build.BuildTool;
import com.editora.coverage.CoverageFiles;
import com.editora.coverage.CoverageReport;
import com.editora.coverage.FileCoverage;
import com.editora.coverage.LineHit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Run Tests with Coverage: each tool's task, still read as a test run (its results fill Test Results), and a real
 * {@code go test} with Go's task writing the report the coverage marks read.
 */
class CoverageRunsTest {

    @Test
    void eachToolsTaskIsATestRun() {
        List<String> maven = CoverageRuns.taskArgs(BuildTool.MAVEN, null);
        assertEquals(
                List.of(
                        "-Dmaven.test.failure.ignore=true",
                        "org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent",
                        "test",
                        "org.jacoco:jacoco-maven-plugin:0.8.16:report"),
                maven,
                "the agent before test, the report after: Maven runs goals in the order given; a failing test does"
                        + " not stop it before the report (release review RUN-5)");
        assertTrue(TestRunRecognizer.isTestRun(BuildTool.MAVEN, maven));

        Path script = Path.of("/cfg/coverage", CoverageRuns.GRADLE_INIT_NAME);
        List<String> gradle = CoverageRuns.taskArgs(BuildTool.GRADLE, script);
        assertEquals(List.of("--init-script", script.toString(), "test"), gradle);
        assertTrue(TestRunRecognizer.isTestRun(BuildTool.GRADLE, gradle));
        assertNull(CoverageRuns.taskArgs(BuildTool.GRADLE, null), "no script written: Gradle cannot");
        assertTrue(CoverageRuns.GRADLE_INIT_SCRIPT.contains("withPlugin('java')"), "only where JaCoCo can apply");

        List<String> go = CoverageRuns.taskArgs(BuildTool.GO, null);
        assertTrue(TestRunRecognizer.isTestRun(BuildTool.GO, go));
        assertEquals(
                List.of("test", "-json", "./...", "-coverprofile=coverage.out"),
                TestRunRecognizer.augmentArgv(BuildTool.GO, go),
                "-json still goes in for the results");

        List<String> npm = CoverageRuns.taskArgs(BuildTool.NPM, null);
        assertEquals(List.of("run", "test", "--", "--coverage"), npm);
        assertTrue(TestRunRecognizer.isTestRun(BuildTool.NPM, npm));

        for (BuildTool other : List.of(BuildTool.CARGO, BuildTool.SBT, BuildTool.MILL, BuildTool.LEIN)) {
            assertNull(CoverageRuns.taskArgs(other, null), other.name());
        }
    }

    @Test
    void goWritesTheProfileTheMarksRead(@TempDir Path dir) throws Exception {
        assumeTrue(onPath("go"), "go is not installed");
        Files.writeString(dir.resolve("go.mod"), "module example.com/cov\n\ngo 1.21\n");
        Files.writeString(
                dir.resolve("calc.go"),
                "package cov\n\nfunc Abs(x int) int {\n\tif x < 0 {\n\t\treturn -x\n\t}\n\treturn x\n}\n");
        Files.writeString(
                dir.resolve("calc_test.go"),
                "package cov\n\nimport \"testing\"\n\nfunc TestAbs(t *testing.T) {\n\tif Abs(3) != 3 {\n\t\tt.Fatal(\"abs\")\n\t}\n}\n");
        List<String> argv = new ArrayList<>(List.of("go"));
        argv.addAll(TestRunRecognizer.augmentArgv(BuildTool.GO, CoverageRuns.taskArgs(BuildTool.GO, null)));
        ProcessBuilder pb = new ProcessBuilder(argv).directory(dir.toFile()).redirectErrorStream(true);
        pb.environment().put("GOFLAGS", "-mod=mod");
        pb.environment().put("GOCACHE", dir.resolve(".gocache").toString());
        Process p = pb.start();
        String out = new String(p.getInputStream().readAllBytes());
        assertTrue(p.waitFor(120, TimeUnit.SECONDS), "go test finished");
        assertEquals(0, p.exitValue(), out);

        CoverageReport report = CoverageFiles.read(dir, CoverageFiles.find(dir));
        FileCoverage calc = report.forFile(dir.resolve("calc.go"));
        assertNotNull(calc, "coverage.out names calc.go by its import path, under go.mod's module");
        assertEquals(LineHit.MISSED, calc.hit(5), "return -x never ran");
        assertEquals(LineHit.COVERED, calc.hit(7), "return x ran");
    }

    private static boolean onPath(String program) {
        String path = System.getenv("PATH");
        if (path == null) {
            return false;
        }
        for (String dir : path.split(java.io.File.pathSeparator)) {
            if (Files.isExecutable(Path.of(dir, program))) {
                return true;
            }
        }
        return false;
    }
}
