package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Left behind (T8 of docs/ade-ide-tools.md): the markers a session's change added, read from its Git diff, not the ones
 * already there; and what the diff is read against.
 */
class AdeLeftBehindTest {

    /** Absolute, as the folder a session works in is: on Windows {@code /w} alone has no drive (D:\w). */
    private static final Path FOLDER = Path.of("/w").toAbsolutePath();

    private static final Path FILE = FOLDER.resolve("src/App.java");

    private static List<String> markers(List<AdeLeftBehind.Item> items) {
        return items.stream().map(i -> i.marker() + "@" + i.line()).toList();
    }

    /** A reading of {@link #FOLDER} holding {@code patch}'s files, as Git gives them. */
    private static GitChanges.Result diff(String patch) {
        return new GitChanges.Result(GitChanges.parse(patch), false, "");
    }

    @Test
    void onlyTheLinesTheDiffAddedCountNotTheOnesAlreadyThere() {
        List<AdeLeftBehind.Item> items = AdeLeftBehind.fromDiff(FOLDER, diff("""
                diff --git a/src/App.java b/src/App.java
                --- a/src/App.java
                +++ b/src/App.java
                @@ -1,4 +1,6 @@
                 class App {
                     // TODO old one
                     void a() {}
                +    // FIXME new one
                +    void b() {}
                 }
                """));
        assertEquals(List.of("FIXME@4"), markers(items), "the context line's TODO was there before");
        AdeLeftBehind.Item item = items.get(0);
        assertEquals(FILE, item.file(), "the path read against the folder");
        assertEquals(8, item.col(), "the keyword's column, 1-based");
        assertEquals("// FIXME new one", item.text(), "stripped");
    }

    /**
     * The paths stay under the folder as given, not against the working directory or drive: a folder with no root (a
     * relative one, or "/w" on Windows, which has no drive) still reads back as "src/App.java:2" in a row. Failed on
     * Windows when fromDiff made the path absolute (D:\w\src\App.java under \w).
     */
    @Test
    void thePathsStayUnderTheFolderAsGivenNotTheWorkingDirectory() {
        Path relative = Path.of("w");
        List<AdeLeftBehind.Item> items = AdeLeftBehind.fromDiff(relative, diff("""
                diff --git a/src/App.java b/src/App.java
                --- a/src/App.java
                +++ b/src/App.java
                @@ -1 +1,2 @@
                 class App {
                +    // TODO here
                """));
        assertEquals(Path.of("w", "src", "App.java"), items.get(0).file());
        assertEquals("src/App.java:2", AdeLeftBehind.where(items.get(0), relative));
    }

    @Test
    void aRemovedMarkerIsNotLeftBehind() {
        assertEquals(List.of(), markers(AdeLeftBehind.fromDiff(FOLDER, diff("""
                diff --git a/a.py b/a.py
                --- a/a.py
                +++ b/a.py
                @@ -1,2 +1,1 @@
                -# TODO gone
                 x = 1
                """))));
    }

    @Test
    void aMovedOrReIndentedMarkerIsNotNew() {
        String moved = """
                diff --git a/a.js b/a.js
                --- a/a.js
                +++ b/a.js
                @@ -1,4 +1,5 @@
                 a
                -// TODO keep me
                 b
                 c
                +        // TODO keep me
                +// TODO keep me
                """;
        assertEquals(List.of("TODO@5"), markers(AdeLeftBehind.fromDiff(FOLDER, diff(moved))), "one moved, one new");
    }

    @Test
    void aChangedLineThatGainsAMarkerCounts() {
        assertEquals(List.of("TODO@1"), markers(AdeLeftBehind.fromDiff(FOLDER, diff("""
                diff --git a/A.java b/A.java
                --- a/A.java
                +++ b/A.java
                @@ -1 +1 @@
                -int x = 1;
                +int x = 1; // TODO make it 2
                """))));
    }

    @Test
    void aNewOrUntrackedFileCountsEveryLineAndABinaryOneNone() {
        GitChanges.Result result = GitChanges.merge(
                List.of(new GitChanges.FileDiff("bin.dat", 'M', List.of(), List.of(), 1, 0, true, false)),
                List.of(GitChanges.untracked("test/app.test.js", "xit('adds', f)\n// XXX later\n", false)),
                false);
        assertEquals(List.of("xit(@1", "XXX@2"), markers(AdeLeftBehind.fromDiff(FOLDER, result)));
        assertEquals(
                FOLDER.resolve("test/app.test.js"),
                AdeLeftBehind.fromDiff(FOLDER, result).get(0).file());
    }

    @Test
    void filesAreInPathOrderAndAFailedReadingHasNone() {
        List<AdeLeftBehind.Item> items = AdeLeftBehind.fromDiff(FOLDER, diff("""
                diff --git a/a.py b/a.py
                --- a/a.py
                +++ b/a.py
                @@ -1 +1,2 @@
                 x = 1
                +# TODO y
                diff --git a/b.go b/b.go
                --- a/b.go
                +++ b/b.go
                @@ -1 +1,2 @@
                 func T(t *testing.T) {
                +\tt.Skip("later")
                """));
        assertEquals(List.of("TODO@2", "t.Skip(@2"), markers(items));
        assertTrue(AdeLeftBehind.fromDiff(FOLDER, GitChanges.Result.UNAVAILABLE).isEmpty());
    }

    @Test
    void aReadingStopsAtTheMostRows() {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < AdeLeftBehind.MAX_ITEMS + 50; i++) {
            lines.add("// TODO " + i);
        }
        GitChanges.Result many = GitChanges.merge(
                List.of(), List.of(GitChanges.untracked("A.java", String.join("\n", lines) + "\n", false)), false);
        assertEquals(
                AdeLeftBehind.MAX_ITEMS, AdeLeftBehind.fromDiff(FOLDER, many).size());
    }

    @Test
    void aWorktreeSessionIsReadAgainstItsBranchsForkAProjectFolderOneAgainstHead() {
        SessionRecord tree = SessionRecord.create("claude", "/p/shop", "Task", 1L)
                .withWorktree("/p/shop-agent-x", "agent/x", "main");
        assertEquals(new GitService.ChangesBase("main", true, true), AdeLeftBehind.baseOf(tree));
        assertEquals(AdeSessionHeader.countedFrom(tree), AdeLeftBehind.baseOf(tree), "the header's own counts");
        SessionRecord project = SessionRecord.create("claude", "/p/shop", "Task", 1L);
        assertEquals(GitService.ChangesBase.HEAD, AdeLeftBehind.baseOf(project), "what its Commit takes");
    }

    @Test
    void keywordsAreWholeWordsAndCaseSensitiveTodoFixmeXxxHackAndNote() {
        assertNull(AdeLeftBehind.find("// todo lower case"));
        assertNull(AdeLeftBehind.find("String TODOS = \"\";"));
        assertNull(AdeLeftBehind.find("// note: lower case"));
        assertNull(AdeLeftBehind.find("// DONE: marked done in the tool window"), "DONE is a state, not a marker");
        assertEquals("XXX", AdeLeftBehind.find("/* XXX */").marker());
        assertEquals(
                "HACK",
                AdeLeftBehind.find("x = y; // HACK until the API is fixed").marker());
        AdeLeftBehind.Found note = AdeLeftBehind.find("# NOTE the order matters");
        assertEquals("NOTE", note.marker());
        assertEquals(3, note.col());
    }

    /** The pre-check that spares a plain line the regexes never turns away a line that holds a marker. */
    @Test
    void thePreCheckPassesEveryMarkerAndSkipsPlainLines() {
        assertTrue(!AdeLeftBehind.mayHold("    int value = compute(1, other);"));
        assertNull(AdeLeftBehind.find("    int value = compute(1, other);"));
        for (String line : List.of(
                "// TODO a",
                "// FIXME b",
                "/* XXX */",
                "# HACK c",
                "-- NOTE d",
                "@Disabled(\"x\")",
                "@DisabledOnOs(OS.MAC)",
                "@Ignore",
                "@pytest.mark.skipif(True, reason=\"x\")",
                "@unittest.expectedFailure",
                "pytest.skip(\"x\")",
                "self.skipTest(\"x\")",
                "describe.skip('x', f)",
                "xspecify('x', f)",
                "xcontext('x', f)",
                "t.SkipNow()",
                "#[ignore]")) {
            assertTrue(AdeLeftBehind.mayHold(line), line);
            assertTrue(AdeLeftBehind.find(line) != null, line);
        }
    }

    @Test
    void javaTestSkipsCount() {
        assertEquals("@Disabled", AdeLeftBehind.find("    @Disabled(\"flaky\")").marker());
        assertEquals(
                "@DisabledOnOs", AdeLeftBehind.find("@DisabledOnOs(OS.WINDOWS)").marker());
        assertEquals("@Ignore", AdeLeftBehind.find("@Ignore").marker());
        assertNull(AdeLeftBehind.find("@IgnoreForBinding"), "a word that only starts with Ignore");
        assertNull(AdeLeftBehind.find("@Test void disabledWhenOff() {}"));
    }

    @Test
    void pythonTestSkipsCount() {
        assertEquals(
                "@pytest.mark.skip",
                AdeLeftBehind.find("@pytest.mark.skip(reason=\"later\")").marker());
        assertEquals(
                "@pytest.mark.skipif",
                AdeLeftBehind.find("@pytest.mark.skipif(sys.platform == 'win32')")
                        .marker());
        assertEquals(
                "@unittest.skip",
                AdeLeftBehind.find("@unittest.skip(\"later\")").marker());
        assertEquals(
                "pytest.skip(",
                AdeLeftBehind.find("    pytest.skip (\"no db\")").marker());
        assertEquals(
                ".skipTest(",
                AdeLeftBehind.find("        self.skipTest(\"no db\")").marker());
        assertEquals("TODO", AdeLeftBehind.find("x = 1  # TODO tidy").marker());
    }

    @Test
    void javaScriptTestSkipsCount() {
        assertEquals("it.skip(", AdeLeftBehind.find("  it.skip('adds', () => {").marker());
        assertEquals(
                "describe.skip(",
                AdeLeftBehind.find("describe.skip(\"suite\", () => {").marker());
        assertEquals("xit(", AdeLeftBehind.find("  xit('adds', () => {").marker());
        assertEquals(
                "test.skip(", AdeLeftBehind.find("test.skip('x', () => {})").marker());
        assertNull(AdeLeftBehind.find("const exit = () => {};"));
        assertNull(AdeLeftBehind.find("  it('adds', () => {"));
    }

    @Test
    void goAndRustTestSkipsCount() {
        assertEquals("t.Skip(", AdeLeftBehind.find("\tt.Skip(\"later\")").marker());
        assertEquals("t.Skipf(", AdeLeftBehind.find("\tt.Skipf(\"%s\", x)").marker());
        assertEquals("#[ignore", AdeLeftBehind.find("#[ignore]").marker());
    }

    @Test
    void aCommentKeywordWinsOverASkipOnTheSameLine() {
        AdeLeftBehind.Found found = AdeLeftBehind.find("@Disabled // TODO enable");
        assertEquals("TODO", found.marker());
    }

    @Test
    void rowsAndThePromptSayWhereEachIsFromTheSessionsFolder() {
        Path root = FOLDER;
        AdeLeftBehind.Item item = new AdeLeftBehind.Item(FILE, 12, 8, "TODO", "// TODO handle null");
        assertEquals("src/App.java:12", AdeLeftBehind.where(item, root));
        assertEquals(FILE + ":12", AdeLeftBehind.where(item, Path.of("/elsewhere")));
        assertEquals("TODO · src/App.java:12 · // TODO handle null", AdeLeftBehind.row(item, root));
        assertEquals(
                tr("ade.leftBehind.prompt") + "\n\n```\nsrc/App.java:12  // TODO handle null\n```",
                AdeLeftBehind.prompt(List.of(item), root));
    }
}
