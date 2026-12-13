package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Left behind (T8 of docs/ade-ide-tools.md): the markers a session's change added, not the ones already there. */
class AdeLeftBehindTest {

    private static final Path FILE = Path.of("/w/src/App.java");

    private static List<String> markers(List<AdeLeftBehind.Item> items) {
        return items.stream().map(i -> i.marker() + "@" + i.line()).toList();
    }

    @Test
    void onlyTheLinesTheChangeAddedCountNotTheOnesAlreadyThere() {
        String before = "class App {\n    // TODO old one\n    void a() {}\n}\n";
        String now = "class App {\n    // TODO old one\n    void a() {}\n    // FIXME new one\n    void b() {}\n}\n";
        List<AdeLeftBehind.Item> items = AdeLeftBehind.added(FILE, before, now);
        assertEquals(List.of("FIXME@4"), markers(items));
        AdeLeftBehind.Item item = items.get(0);
        assertEquals(FILE, item.file());
        assertEquals(8, item.col(), "the keyword's column, 1-based");
        assertEquals("// FIXME new one", item.text(), "stripped");
    }

    @Test
    void aFileTheSessionCreatedCountsEveryLine() {
        String now = "// TODO one\nx = 1\n# XXX two\n";
        assertEquals(List.of("TODO@1", "XXX@3"), markers(AdeLeftBehind.added(FILE, null, now)));
    }

    @Test
    void aMovedOrReIndentedMarkerIsNotNew() {
        String before = "a\n// TODO keep me\nb\nc\n";
        String now = "a\nb\nc\n        // TODO keep me\n";
        assertEquals(List.of(), markers(AdeLeftBehind.added(FILE, before, now)));
        String twice = "a\nb\nc\n// TODO keep me\n// TODO keep me\n";
        assertEquals(List.of("TODO@5"), markers(AdeLeftBehind.added(FILE, before, twice)), "one moved, one new");
    }

    @Test
    void aChangedLineThatGainsAMarkerCounts() {
        String before = "int x = 1;\n";
        String now = "int x = 1; // TODO make it 2\n";
        assertEquals(List.of("TODO@1"), markers(AdeLeftBehind.added(FILE, before, now)));
    }

    @Test
    void keywordsAreWholeWordsAndCaseSensitiveAndOnlyTodoFixmeXxx() {
        assertNull(AdeLeftBehind.find("// todo lower case"));
        assertNull(AdeLeftBehind.find("String TODOS = \"\";"));
        assertNull(AdeLeftBehind.find("// NOTE and HACK are not left behind"));
        assertEquals("XXX", AdeLeftBehind.find("/* XXX */").marker());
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
    void scanReadsEachFileNowAndSkipsAGoneOne() {
        Map<Path, @Nullable String> before = new LinkedHashMap<>();
        Path a = Path.of("/w/a.py");
        Path gone = Path.of("/w/gone.js");
        Path b = Path.of("/w/b.js");
        before.put(a, "x = 1\n");
        before.put(gone, "");
        before.put(b, null);
        Map<Path, String> now = Map.of(a, "x = 1\n# TODO y\n", b, "xit('a', f)\n");
        List<AdeLeftBehind.Item> items = AdeLeftBehind.scan(before, now::get);
        assertEquals(List.of("TODO@2", "xit(@1"), markers(items));
        assertEquals(a, items.get(0).file());
        assertEquals(b, items.get(1).file());
    }

    @Test
    void scanStopsAtTheMostRows() {
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < AdeLeftBehind.MAX_ITEMS + 50; i++) {
            many.append("// TODO ").append(i).append('\n');
        }
        Map<Path, @Nullable String> before = new LinkedHashMap<>();
        before.put(FILE, null);
        assertEquals(
                AdeLeftBehind.MAX_ITEMS,
                AdeLeftBehind.scan(before, f -> many.toString()).size());
    }

    @Test
    void readLeavesOutAGoneFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("A.java");
        Files.writeString(file, "// TODO\n");
        assertEquals("// TODO\n", AdeLeftBehind.read(file));
        assertNull(AdeLeftBehind.read(dir.resolve("none.java")));
        assertNull(AdeLeftBehind.read(dir), "a folder");
    }

    @Test
    void theChangeSetsGiveEachFilesTextBeforeTheFirstTurnThatWroteIt(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("App.java");
        AgentChangeSets changes = new AgentChangeSets(() -> 0L);
        changes.beginTurn("AI Agent");
        changes.beforeAgentWrite(file, "// TODO old\n", false);
        changes.endTurn();
        changes.beginTurn("AI Agent");
        changes.beforeAgentWrite(file, "// TODO old\n// FIXME turn one\n", false);
        changes.endTurn();
        changes.keep(file, "// TODO old\n// FIXME turn one\n"); // a keep does not move the session's start
        Files.writeString(file, "// TODO old\n// FIXME turn one\n// XXX turn two\n");
        List<AdeLeftBehind.Item> items = AdeLeftBehind.scan(changes);
        assertEquals(List.of("FIXME@2", "XXX@3"), markers(items));
        assertTrue(AdeLeftBehind.scan(null).isEmpty());
    }

    @Test
    void rowsAndThePromptSayWhereEachIsFromTheSessionsFolder() {
        Path root = Path.of("/w");
        AdeLeftBehind.Item item = new AdeLeftBehind.Item(FILE, 12, 8, "TODO", "// TODO handle null");
        assertEquals("src/App.java:12", AdeLeftBehind.where(item, root));
        assertEquals(FILE + ":12", AdeLeftBehind.where(item, Path.of("/elsewhere")));
        assertEquals("TODO · src/App.java:12 · // TODO handle null", AdeLeftBehind.row(item, root));
        assertEquals(
                tr("ade.leftBehind.prompt") + "\n\n```\nsrc/App.java:12  // TODO handle null\n```",
                AdeLeftBehind.prompt(List.of(item), root));
    }
}
