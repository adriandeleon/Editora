package com.editora.coverage;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.editora.coverage.CoverageReport.Format;
import org.junit.jupiter.api.Test;

import static com.editora.coverage.LineHit.COVERED;
import static com.editora.coverage.LineHit.MISSED;
import static com.editora.coverage.LineHit.PARTIAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The four report formats read into lines, and an open file found again in a report by its path. */
class CoverageParsersTest {

    private static Map<Integer, LineHit> lines(CoverageReport r, String path) {
        for (FileCoverage f : r.files()) {
            if (f.path().equals(path)) {
                return f.lines();
            }
        }
        throw new AssertionError("no " + path + " in " + r.files());
    }

    @Test
    void lcovLinesAndBranches() {
        String lcov = """
                TN:
                SF:src/math.ts
                FN:1,add
                DA:1,4
                DA:2,4
                DA:3,0
                BRDA:2,0,0,4
                BRDA:2,0,1,0
                BRDA:1,1,0,-
                LF:3
                LH:2
                end_of_record
                SF:/abs/other.js
                DA:7,1
                end_of_record
                """;
        assertEquals(Format.LCOV, CoverageParsers.detect(lcov));
        CoverageReport r = CoverageParsers.parse(lcov, null);
        // line 1 ran, but a branch on it was never taken ("-"): partial; line 2 took one of two branches
        assertEquals(Map.of(1, PARTIAL, 2, PARTIAL, 3, MISSED), lines(r, "src/math.ts"));
        assertEquals(Map.of(7, COVERED), lines(r, "/abs/other.js"));
    }

    @Test
    void coberturaLinesConditionsAndSplitClasses() {
        String xml = """
                <?xml version="1.0" ?>
                <!DOCTYPE coverage SYSTEM "http://cobertura.sourceforge.net/xml/coverage-04.dtd">
                <coverage line-rate="0.5" version="7.4">
                  <sources><source>/home/u/proj</source></sources>
                  <packages><package name="pkg"><classes>
                    <class name="a.py" filename="pkg/a.py">
                      <methods><method name="f"><lines><line number="1" hits="0"/></lines></method></methods>
                      <lines>
                        <line number="1" hits="3"/>
                        <line number="2" hits="3" branch="true" condition-coverage="50% (1/2)"/>
                        <line number="3" hits="0"/>
                        <line number="4" hits="1.0" branch="true" condition-coverage="100% (2/2)"/>
                      </lines>
                    </class>
                    <class name="a.py#2" filename="pkg/a.py">
                      <lines><line number="3" hits="2"/><line number="9" hits="0"/></lines>
                    </class>
                  </classes></package></packages>
                </coverage>
                """;
        assertEquals(Format.COBERTURA, CoverageParsers.detect(xml));
        CoverageReport r = CoverageParsers.parse(xml, null);
        assertEquals(1, r.files().size());
        // the <methods> line repeats line 1 and is not counted twice; line 3 ran in the second class
        assertEquals(Map.of(1, COVERED, 2, PARTIAL, 3, COVERED, 4, COVERED, 9, MISSED), lines(r, "pkg/a.py"));
    }

    @Test
    void jacocoWithItsDoctypeNeverFetched() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <!DOCTYPE report PUBLIC "-//JACOCO//DTD Report 1.1//EN" "http://127.0.0.1:1/report.dtd">
                <report name="demo">
                  <sessioninfo id="x" start="1" dump="2"/>
                  <package name="com/x">
                    <class name="com/x/A" sourcefilename="A.java"><method name="f" desc="()V" line="3"/></class>
                    <sourcefile name="A.java">
                      <line nr="3" mi="0" ci="4" mb="0" cb="0"/>
                      <line nr="4" mi="0" ci="2" mb="1" cb="1"/>
                      <line nr="5" mi="3" ci="0" mb="0" cb="0"/>
                      <line nr="6" mi="2" ci="2" mb="0" cb="0"/>
                      <counter type="LINE" missed="1" covered="3"/>
                    </sourcefile>
                  </package>
                  <package name="">
                    <sourcefile name="Top.java"><line nr="1" mi="0" ci="1" mb="0" cb="0"/></sourcefile>
                  </package>
                </report>
                """;
        assertEquals(Format.JACOCO, CoverageParsers.detect(xml));
        CoverageReport r = CoverageParsers.parse(xml, null); // a fetched DTD would fail: port 1 refuses
        assertEquals(Map.of(3, COVERED, 4, PARTIAL, 5, MISSED, 6, PARTIAL), lines(r, "com/x/A.java"));
        assertEquals(Map.of(1, COVERED), lines(r, "Top.java"));
    }

    @Test
    void goProfileUnderTheModuleWithRepeatedAndMixedBlocks() {
        String profile = """
                mode: set
                example.com/m/pkg/a.go:3.14,5.2 2 1
                example.com/m/pkg/a.go:7.10,8.3 1 0
                example.com/m/pkg/a.go:8.3,9.2 1 1
                example.com/m/pkg/a.go:7.10,8.3 1 1
                example.com/m/pkg/b.go:1.1,2.2 1 0
                other.org/x/c.go:4.1,4.9 1 1
                """;
        assertEquals(Format.GO, CoverageParsers.detect(profile));
        CoverageReport r = CoverageParsers.parse(profile, "example.com/m");
        // 7–8 is listed twice (merged from two packages' profiles): it ran. Line 8 is in two blocks, both ran.
        assertEquals(
                Map.of(3, COVERED, 4, COVERED, 5, COVERED, 7, COVERED, 8, COVERED, 9, COVERED), lines(r, "pkg/a.go"));
        assertEquals(Map.of(1, MISSED, 2, MISSED), lines(r, "pkg/b.go"));
        assertEquals(Map.of(4, COVERED), lines(r, "other.org/x/c.go"), "outside the module: left as it is");

        CoverageReport mixed = CoverageParsers.parse("mode: count\nm/a.go:1.1,2.5 1 3\nm/a.go:2.5,3.2 1 0\n", "m");
        assertEquals(Map.of(1, COVERED, 2, PARTIAL, 3, MISSED), lines(mixed, "a.go"));
    }

    @Test
    void goModuleFromGoMod() {
        assertEquals(
                "example.com/m", CoverageParsers.goModule("// hi\nmodule example.com/m // the module\n\ngo 1.23\n"));
        assertEquals("q/r", CoverageParsers.goModule("module \"q/r\"\n"));
        assertNull(CoverageParsers.goModule("go 1.23\n"));
    }

    @Test
    void textThatIsNoReport() {
        assertNull(CoverageParsers.detect("Notes about our coverage goals.\n"));
        assertNull(CoverageParsers.detect("<html><body/></html>"));
        assertThrows(IllegalArgumentException.class, () -> CoverageParsers.parse("hello", null));
        assertThrows(IllegalArgumentException.class, () -> CoverageParsers.parse("<coverage><broken", null));
    }

    @Test
    void anOpenFileIsFoundByTheLongestPathItsOwnEndsWith(@org.junit.jupiter.api.io.TempDir Path dir) {
        Path a = dir.resolve("proj/src/main/java/com/x/A.java").toAbsolutePath();
        Path otherA = dir.resolve("proj/legacy/A.java").toAbsolutePath();
        Path abs = dir.resolve("proj/web/app.ts").toAbsolutePath();
        CoverageReport r = new CoverageReport(List.of(
                file("A.java", 1, MISSED),
                file("com/x/A.java", 1, COVERED),
                file(abs.toString(), 2, PARTIAL),
                file("./src/z.py", 5, COVERED)));
        assertEquals(COVERED, hit(r, a, 1), "com/x/A.java wins over A.java");
        assertEquals(MISSED, hit(r, otherA, 1));
        assertEquals(PARTIAL, hit(r, abs, 2));
        assertEquals(COVERED, hit(r, dir.resolve("proj/src/z.py"), 5));
        assertNull(r.forFile(dir.resolve("proj/web/other.ts")));
        assertNull(r.forFile(dir.resolve("elsewhere/web/app.ts")), "an absolute path matches itself only");
    }

    @Test
    void twoReportsOfOneFileTogether() {
        CoverageReport unit = new CoverageReport(List.of(file("a.py", 1, MISSED, 2, COVERED, 3, MISSED)));
        CoverageReport integration = new CoverageReport(List.of(file("a.py", 1, COVERED, 3, PARTIAL, 4, MISSED)));
        CoverageReport both = unit.plus(integration);
        assertEquals(1, both.files().size());
        assertEquals(Map.of(1, COVERED, 2, COVERED, 3, PARTIAL, 4, MISSED), lines(both, "a.py"));
        assertEquals(75, both.files().get(0).percent());
        assertEquals(1, both.files().get(0).partial());
    }

    @Test
    void nextUncoveredWrapsRound() {
        FileCoverage f = file("a", 2, COVERED, 4, MISSED, 6, COVERED, 8, PARTIAL);
        assertEquals(4, f.nextUncovered(0));
        assertEquals(8, f.nextUncovered(4));
        assertEquals(4, f.nextUncovered(8), "wraps to the top");
        assertEquals(-1, file("b", 1, COVERED).nextUncovered(0));
        assertEquals(100, file("c").percent());
    }

    private static LineHit hit(CoverageReport r, Path file, int line) {
        FileCoverage f = r.forFile(file);
        assertNotNull(f, file.toString());
        LineHit h = f.hit(line);
        assertNotNull(h);
        return h;
    }

    private static FileCoverage file(String path, Object... lineHits) {
        TreeMap<Integer, LineHit> lines = new TreeMap<>();
        for (int i = 0; i < lineHits.length; i += 2) {
            lines.put((Integer) lineHits[i], (LineHit) lineHits[i + 1]);
        }
        assertTrue(lineHits.length % 2 == 0);
        return new FileCoverage(path, lines);
    }
}
