package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.editora.git.GitChanges;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Untested changes (T2 of docs/ade-ide-tools.md): a session's added lines against the folder's coverage report, read
 * from LCOV, Cobertura and JaCoCo reports where their tools write them; a report older than a file's change marked
 * stale, not hidden; a file the report never mentions; where a report would come from when there is none; and a report
 * that did not change not parsed again.
 */
class AdeUntestedChangesTest {

    @TempDir
    Path dir;

    /** When the reports were written: the files' changes are told against it. */
    private static final long REPORT_TIME = 1_000_000_000_000L;

    @AfterEach
    void forget() {
        AdeUntestedChanges.forget();
    }

    private static GitChanges.Result diff(String patch) {
        return new GitChanges.Result(GitChanges.parse(patch), false, "");
    }

    private Path report(String rel, String text) throws Exception {
        Path p = dir.resolve(rel);
        Files.createDirectories(p.getParent());
        Files.writeString(p, text);
        Files.setLastModifiedTime(p, FileTime.fromMillis(REPORT_TIME));
        return p;
    }

    /** {@link AdeUntestedChanges#compute} with every file changed {@code fileTime}, and no hint. */
    private AdeUntestedChanges.Result compute(GitChanges.Result diff, long fileTime) {
        return AdeUntestedChanges.compute(
                dir, diff, AdeUntestedChanges.coverage(dir), file -> fileTime, AdeUntestedChanges.hint(dir));
    }

    private static final String TS_DIFF = """
            diff --git a/src/math.ts b/src/math.ts
            --- a/src/math.ts
            +++ b/src/math.ts
            @@ -1,3 +1,6 @@
             export function add(a, b) {
            +  if (a < 0) {
            +    throw new Error("negative");
            +  }
               return a + b;
            +  // a comment no report counts
             }
            """;

    @Test
    void lcovAnAddedLineWithNoHitsIsUntestedOneThatRanOrRanInPartIsNot() throws Exception {
        report("coverage/lcov.info", """
                TN:
                SF:src/math.ts
                DA:1,4
                DA:2,4
                DA:3,0
                DA:4,4
                DA:5,4
                BRDA:2,0,0,4
                BRDA:2,0,1,0
                end_of_record
                """);
        AdeUntestedChanges.Result r = compute(diff(TS_DIFF), REPORT_TIME - 1);
        assertTrue(r.changed());
        assertTrue(r.hasReport());
        assertEquals(List.of(dir.resolve("coverage/lcov.info")), r.reports());
        assertEquals(REPORT_TIME, r.written().toEpochMilli(), "the report's age");
        assertEquals(1, r.files().size());
        AdeUntestedChanges.FileLines f = r.files().get(0);
        assertEquals(dir.resolve("src/math.ts"), f.file());
        // line 2 ran in part (a branch never taken): it ran; line 4 ran; line 6 (a comment) the report does not count
        assertEquals(List.of(3), f.lines());
        assertEquals("throw new Error(\"negative\");", f.misses().get(0).text(), "stripped");
        assertFalse(f.stale(), "the report is newer than the file");
        assertTrue(f.inReport());
        assertEquals(1, r.untested());
        assertEquals(Map.of(dir.resolve("src/math.ts"), Set.of(3)), r.byFile());
    }

    @Test
    void coberturaFromCoveragePy() throws Exception {
        report("coverage.xml", """
                <?xml version="1.0" ?>
                <coverage line-rate="0.5" version="7.4">
                  <sources><source>%s</source></sources>
                  <packages><package name="pkg"><classes>
                    <class name="a.py" filename="pkg/a.py">
                      <lines>
                        <line number="1" hits="3"/>
                        <line number="2" hits="0"/>
                        <line number="3" hits="0"/>
                      </lines>
                    </class>
                  </classes></package></packages>
                </coverage>
                """.formatted(dir));
        AdeUntestedChanges.Result r = compute(diff("""
                diff --git a/pkg/a.py b/pkg/a.py
                --- a/pkg/a.py
                +++ b/pkg/a.py
                @@ -1,2 +1,3 @@
                 import os
                +x = 1
                 y = 2
                """), REPORT_TIME);
        assertEquals(List.of(2), r.files().get(0).lines(), "line 3 is missed too, but the session did not change it");
    }

    @Test
    void jacocoFromMavenUnderItsSourceRoot() throws Exception {
        report("target/site/jacoco/jacoco.xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <report name="demo">
                  <package name="com/x">
                    <sourcefile name="A.java">
                      <line nr="3" mi="0" ci="4" mb="0" cb="0"/>
                      <line nr="4" mi="3" ci="0" mb="0" cb="0"/>
                      <line nr="5" mi="3" ci="0" mb="0" cb="0"/>
                    </sourcefile>
                  </package>
                </report>
                """);
        AdeUntestedChanges.Result r = compute(diff("""
                diff --git a/src/main/java/com/x/A.java b/src/main/java/com/x/A.java
                --- a/src/main/java/com/x/A.java
                +++ b/src/main/java/com/x/A.java
                @@ -1,3 +1,5 @@
                 package com.x;
                 class A {
                +  int a() { return 1; }
                +  int b() { return 2; }
                +  int c() { return 3; }
                 }
                """), REPORT_TIME);
        assertEquals(dir.resolve("src/main/java/com/x/A.java"), r.files().get(0).file());
        assertEquals(List.of(4, 5), r.files().get(0).lines());
        assertEquals("4–5", AdeUntestedChanges.ranges(r.files().get(0).lines()));
    }

    @Test
    void aReportOlderThanAFilesChangeMarksItStaleButStillListsIt() throws Exception {
        report("coverage/lcov.info", "SF:src/math.ts\nDA:3,0\nend_of_record\n");
        AdeUntestedChanges.Result r = compute(diff(TS_DIFF), REPORT_TIME + 60_000);
        assertEquals(1, r.files().size(), "stale, not hidden");
        assertTrue(r.files().get(0).stale());
        assertEquals(List.of(3), r.files().get(0).lines());
        assertTrue(AdeUntestedChanges.prompt(r).contains(tr("ade.untested.promptStale")));
        assertTrue(AdeUntestedChanges.prompt(r).contains("src/math.ts: 3 (" + tr("ade.untested.stale") + ")"));
    }

    @Test
    void eachModulesReportAgesItsOwnFiles() throws Exception {
        report("api/coverage/lcov.info", "SF:a.ts\nDA:1,0\nend_of_record\n");
        Path web = report("web/coverage/lcov.info", "SF:b.ts\nDA:1,0\nend_of_record\n");
        Files.setLastModifiedTime(web, FileTime.fromMillis(REPORT_TIME + 120_000)); // web's tests ran later
        AdeUntestedChanges.Result r = compute(diff("""
                diff --git a/api/a.ts b/api/a.ts
                --- a/api/a.ts
                +++ b/api/a.ts
                @@ -0,0 +1 @@
                +let a = 1;
                diff --git a/web/b.ts b/web/b.ts
                --- a/web/b.ts
                +++ b/web/b.ts
                @@ -0,0 +1 @@
                +let b = 1;
                """), REPORT_TIME + 60_000);
        assertTrue(r.files().get(0).stale(), "api's report was written before the change");
        assertFalse(r.files().get(1).stale(), "web's after it");
    }

    @Test
    void aSourceTheReportNeverMentionsIsSaidSoButTestsAndOtherFilesAreNot() throws Exception {
        report("coverage/lcov.info", "SF:src/math.ts\nDA:1,1\nend_of_record\n");
        AdeUntestedChanges.Result r = compute(diff("""
                diff --git a/README.md b/README.md
                --- a/README.md
                +++ b/README.md
                @@ -0,0 +1 @@
                +# Hello
                diff --git a/src/fresh.ts b/src/fresh.ts
                --- /dev/null
                +++ b/src/fresh.ts
                @@ -0,0 +1 @@
                +export const x = 1;
                diff --git a/src/math.test.ts b/src/math.test.ts
                --- a/src/math.test.ts
                +++ b/src/math.test.ts
                @@ -0,0 +1 @@
                +test("adds", () => {});
                """), REPORT_TIME);
        assertEquals(1, r.files().size(), r.files().toString());
        AdeUntestedChanges.FileLines f = r.files().get(0);
        assertEquals(dir.resolve("src/fresh.ts"), f.file());
        assertFalse(f.inReport());
        assertEquals(0, r.untested(), "not counted as lines: the report says nothing of which run");
        assertEquals(Map.of(), r.byFile());
    }

    @Test
    void deletedAndBinaryFilesAndAFailedReadingAreLeftOut() throws Exception {
        report("coverage/lcov.info", "SF:a.ts\nDA:1,0\nend_of_record\n");
        assertFalse(compute(GitChanges.Result.UNAVAILABLE, 0).changed());
        AdeUntestedChanges.Result removedOnly = compute(diff("""
                diff --git a/a.ts b/a.ts
                --- a/a.ts
                +++ b/a.ts
                @@ -1,2 +1,1 @@
                -let gone = 1;
                 let a = 1;
                """), 0);
        assertFalse(removedOnly.changed(), "a change that adds no line has nothing to test");
        assertEquals(List.of(), removedOnly.files());
    }

    @Test
    void withNoReportTheHintSaysWhereOneWouldComeFrom() throws Exception {
        GitChanges.Result change = diff("""
                diff --git a/a.py b/a.py
                --- a/a.py
                +++ b/a.py
                @@ -0,0 +1 @@
                +x = 1
                """);
        AdeUntestedChanges.Result none = AdeUntestedChanges.read(dir, change);
        assertTrue(none.changed());
        assertFalse(none.hasReport());
        assertNotNull(none.hint());
        assertEquals(AdeUntestedChanges.Tool.OTHER, none.hint().tool());
        Files.writeString(dir.resolve("pom.xml"), "<project/>");
        AdeUntestedChanges.Hint maven = AdeUntestedChanges.read(dir, change).hint();
        assertNotNull(maven);
        assertEquals(AdeUntestedChanges.Tool.MAVEN, maven.tool());
        assertEquals("target/site/jacoco/jacoco.xml", maven.place());
        assertTrue(AdeUntestedChanges.hintText(maven).contains("target/site/jacoco/jacoco.xml"));
        assertTrue(AdeUntestedChanges.hintText(maven).contains("mvn verify"));
        assertTrue(AdeUntestedChanges.hintForAgent(maven).contains("mvn verify"));
        Files.delete(dir.resolve("pom.xml"));
        Files.writeString(dir.resolve("package.json"), "{}");
        assertEquals(AdeUntestedChanges.Tool.NODE, AdeUntestedChanges.hint(dir).tool());
        Files.delete(dir.resolve("package.json"));
        Files.writeString(dir.resolve("pyproject.toml"), "");
        assertEquals(
                AdeUntestedChanges.Tool.PYTHON, AdeUntestedChanges.hint(dir).tool());
        Files.writeString(dir.resolve("go.mod"), "module m\n");
        assertEquals(
                AdeUntestedChanges.Tool.PYTHON, AdeUntestedChanges.hint(dir).tool(), "the first build file wins");

        report("coverage.out", "mode: set\nm/a.py:1.1,1.5 1 0\n"); // any report: no hint
        assertNull(AdeUntestedChanges.read(dir, change).hint());
    }

    @Test
    void aReportThatDidNotChangeIsNotParsedAgain() throws Exception {
        Path lcov = report("coverage/lcov.info", "SF:src/math.ts\nDA:3,0\nend_of_record\n");
        int before = AdeUntestedChanges.PARSES.get();
        AdeUntestedChanges.Coverage first = AdeUntestedChanges.coverage(dir);
        AdeUntestedChanges.Coverage second = AdeUntestedChanges.coverage(dir);
        assertEquals(before + 1, AdeUntestedChanges.PARSES.get(), "read once");
        assertTrue(first == second, "the same reading");
        Files.writeString(lcov, "SF:src/math.ts\nDA:3,1\nend_of_record\n");
        Files.setLastModifiedTime(lcov, FileTime.fromMillis(REPORT_TIME + 1_000));
        AdeUntestedChanges.Coverage third = AdeUntestedChanges.coverage(dir);
        assertEquals(before + 2, AdeUntestedChanges.PARSES.get(), "a new report is read");
        assertEquals(
                List.of(),
                AdeUntestedChanges.compute(dir, diff(TS_DIFF), third, f -> 0L, null)
                        .files());
    }

    @Test
    void testsAreToldFromSources() {
        for (String test : List.of(
                "src/test/java/com/x/ATest.java",
                "core/AIT.java",
                "tests/test_a.py",
                "pkg/a_test.py",
                "pkg/a_test.go",
                "src/a.test.ts",
                "src/a.spec.js",
                "src/__tests__/a.js")) {
            assertTrue(AdeUntestedChanges.isTest(test), test);
        }
        for (String source : List.of("src/main/java/com/x/Testing.java", "src/latest.ts", "app/contest.py")) {
            assertFalse(AdeUntestedChanges.isTest(source), source);
        }
    }

    @Test
    void rangesAndThePromptNameTheLines() {
        assertEquals("", AdeUntestedChanges.ranges(List.of()));
        assertEquals("3", AdeUntestedChanges.ranges(List.of(3)));
        assertEquals("1–3, 5, 7–8", AdeUntestedChanges.ranges(List.of(1, 2, 3, 5, 7, 8)));
        AdeUntestedChanges.Result r = new AdeUntestedChanges.Result(
                dir,
                List.of(
                        new AdeUntestedChanges.FileLines(
                                dir.resolve("src/A.java"),
                                List.of(new AdeUntestedChanges.Miss(12, "return x;")),
                                false,
                                true),
                        new AdeUntestedChanges.FileLines(dir.resolve("src/B.java"), List.of(), false, false)),
                List.of(dir.resolve("coverage/lcov.info")),
                null,
                null,
                true);
        String prompt = AdeUntestedChanges.prompt(r);
        assertTrue(prompt.startsWith(tr("ade.untested.prompt")), prompt);
        assertTrue(prompt.contains("src/A.java: 12\n  12  return x;"), prompt);
        assertFalse(prompt.contains("B.java"), "a file with no lines named is not in the prompt");
        assertFalse(prompt.contains(tr("ade.untested.promptStale")));
    }
}
