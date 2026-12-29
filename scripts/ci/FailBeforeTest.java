package ci;

import static lib.Assert.assertContains;
import static lib.Assert.assertEquals;
import static lib.Assert.assertFalse;
import static lib.Assert.assertNull;
import static lib.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import lib.TempDir;
import lib.Test;

class FailBeforeTest implements AutoCloseable {

    private final TempDir dir = new TempDir();
    private final Path reports = dir.resolve("reports");

    FailBeforeTest() throws IOException {
        Files.createDirectory(reports);
    }

    @Override
    public void close() {
        dir.close();
    }

    private void report(String cases) throws IOException {
        Files.writeString(reports.resolve("TEST-a.BTest.xml"), """
                <?xml version="1.0"?>
                <testsuite name="a.BTest">
                %s
                </testsuite>
                """.formatted(cases));
    }

    @Test
    void aFixTitleOrBranchMakesTheCheckApply() {
        assertNull(FailBefore.exemption("fix(vim): dot repeat", "feat/x", Set.of()), "scoped fix title");
        assertNull(FailBefore.exemption("fix: crash", "x", Set.of()), "plain fix title");
        assertNull(FailBefore.exemption("Fix!: breaking", "x", Set.of()), "case and bang");
        assertNull(FailBefore.exemption("chore: x", "fix/thing", Set.of()), "fix branch");
    }

    @Test
    void otherPullRequestsAndTheLabelAreExempt() {
        assertContains(FailBefore.exemption("feat(vim): sneak", "feat/vim", Set.of()), "not a fix");
        assertContains(FailBefore.exemption("fixture: data", "feat/x", Set.of()), "not a fix");
        assertContains(FailBefore.exemption("fix: x", "fix/x", Set.of(FailBefore.EXEMPT_LABEL)), "labelled");
    }

    @Test
    void testClassesAreAddedOrEditedTestSources() {
        var lines = List.of(
                "M\tsrc/test/java/com/editora/vim/VimDotTest.java",
                "A\tsrc/test/java/com/editora/io/SaveFxTest.java",
                "D\tsrc/test/java/com/editora/OldTest.java",
                "M\tsrc/test/java/com/editora/testkit/FxTestSupport.java",
                "M\tsrc/main/java/com/editora/vim/Vim.java",
                "M\tscripts/ci/ShardTestsTest.java");
        assertEquals(List.of("com.editora.io.SaveFxTest", "com.editora.vim.VimDotTest"), FailBefore.testClasses(lines));
    }

    /**
     * #1963 fixed the screenshot scripts and its ShotScriptTest failed on the old scripts, but the check rolled back
     * only src/main, so the test ran on the fixed scripts and "passed before".
     */
    @Test
    void scriptsWorkflowsAndTheGuideGoBackToTheBaseCommitToo() {
        // src/native: #2558 fixed the native image's metadata, and its test read the fixed file
        for (String root : List.of("src/main/", "src/native/", "scripts/", ".github/", "user-docs/")) {
            assertTrue(FailBefore.CODE_ROOTS.contains(root), root + " is rolled back");
        }
        assertFalse(FailBefore.CODE_ROOTS.stream().anyMatch("src/test/java/a/BTest.java"::startsWith), "tests stay");
        assertFalse(FailBefore.CODE_ROOTS.stream().anyMatch("pom.xml"::startsWith), "the build stays");
    }

    /** #2557 fixed a version in pom.xml; its test read the fixed pom and "passed before". */
    @Test
    void anEditedRootPomIsRolledBackForASecondRun() {
        assertTrue(FailBefore.editsBuild(List.of("M\tdocs/a.md", "M\tpom.xml")), "edited pom");
        assertFalse(FailBefore.editsBuild(List.of("M\tm2-repo/a/b/pom.xml", "M\tsrc/main/A.java")), "another pom");
    }

    @Test
    void filesTheChangeAddsInTheCodeRootsAreRemoved() {
        var lines = List.of(
                "A\tscripts/screenshots/docs4/new.txt",
                "A\tsrc/main/java/com/editora/New.java",
                "A\t.github/workflows/new.yml",
                "M\tscripts/screenshots/Shoot.java",
                "D\tscripts/old.sh",
                "A\tsrc/test/java/com/editora/NewTest.java",
                "A\tdocs/notes.md");
        assertEquals(
                List.of(".github/workflows/new.yml", "scripts/screenshots/docs4/new.txt", "src/main/java/com/editora/New.java"),
                FailBefore.addedCode(lines));
    }

    @Test
    void aFailingTestMeansItFailsBefore() throws IOException {
        report("""
                <testcase name="ok" classname="a.BTest"/>
                <testcase name="showsBug" classname="a.BTest"><failure message="x"/></testcase>
                <testcase name="throws" classname="a.BTest"><error message="x"/></testcase>
                """);
        var outcome = FailBefore.verdict(reports, true, false);
        assertEquals(FailBefore.Verdict.FAILS_BEFORE, outcome.verdict());
        assertEquals(List.of("a.BTest#showsBug", "a.BTest#throws"), outcome.failed());
        assertEquals(0, FailBefore.report(outcome, sink()));
    }

    @Test
    void everyTestPassingFailsTheCheck() throws IOException {
        report("""
                <testcase name="ok" classname="a.BTest"/>
                <testcase name="skips" classname="a.BTest"><skipped/></testcase>
                """);
        var outcome = FailBefore.verdict(reports, true, false);
        assertEquals(FailBefore.Verdict.PASSES_BEFORE, outcome.verdict());
        assertEquals(1, outcome.ran());
        var out = new ByteArrayOutputStream();
        assertEquals(1, FailBefore.report(outcome, new PrintStream(out, true, StandardCharsets.UTF_8)));
        assertContains(out.toString(StandardCharsets.UTF_8), "::error");
    }

    @Test
    void noCompileOrNothingRanIsInconclusive() throws IOException {
        assertEquals(FailBefore.Verdict.INCONCLUSIVE, FailBefore.verdict(reports, false, false).verdict());
        report("<testcase name=\"skips\" classname=\"a.BTest\"><skipped/></testcase>");
        var outcome = FailBefore.verdict(reports, true, false);
        assertEquals(FailBefore.Verdict.INCONCLUSIVE, outcome.verdict());
        assertEquals(0, FailBefore.report(outcome, sink()));
    }

    @Test
    void aPassWithSomeOfTheChangesTestsLeftOutIsInconclusive() throws IOException {
        report("<testcase name=\"ok\" classname=\"a.BTest\"/>");
        assertEquals(FailBefore.Verdict.INCONCLUSIVE, FailBefore.verdict(reports, true, true).verdict());
        report("<testcase name=\"bug\" classname=\"a.BTest\"><failure/></testcase>");
        assertEquals(FailBefore.Verdict.FAILS_BEFORE, FailBefore.verdict(reports, true, true).verdict());
    }

    private static PrintStream sink() {
        return new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
    }
}
