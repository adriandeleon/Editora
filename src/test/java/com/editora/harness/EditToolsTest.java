package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditToolsTest {

    @TempDir
    Path root;

    private final FakeBridge bridge = new FakeBridge();
    /** What the client was asked to write, by path. */
    private final Map<Path, String> written = new ConcurrentHashMap<>();

    private final ToolRegistry tools = new ToolRegistry(EditTools.all());
    private volatile String refuse;
    private Tool.Context ctx;

    @BeforeEach
    void setUp() throws Exception {
        root = root.toRealPath();
        ctx = new Tool.Context() {
            @Override
            public Path root() {
                return root;
            }

            @Override
            public McpBridge bridge() {
                return bridge;
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                String w = written.get(file);
                if (w != null) {
                    return w;
                }
                try {
                    return Files.readString(file);
                } catch (Exception e) {
                    throw new Tool.Failure("no such file");
                }
            }

            @Override
            public void writeFile(Path file, String content) {
                written.put(file, content);
            }

            @Override
            public void allowChange(String title) throws Tool.Failure {
                if (refuse != null) {
                    throw new Tool.Failure(refuse);
                }
            }
        };
    }

    private Path file(String name, String text) throws Exception {
        return Files.writeString(root.resolve(name), text);
    }

    private ToolRegistry.Outcome call(String name, String json) {
        return tools.call(name, json, ctx);
    }

    @Test
    void anEditReplacesTheOneMatchShowsTheLinesAndTheFreshDiagnostics() throws Exception {
        Path f = file("A.java", "class A {\n    int x = 1;\n}\n");
        bridge.afterEdit = List.of(new McpBridge.Diagnostic(2, 13, "ERROR", "incompatible types", "jdtls"));
        ToolRegistry.Outcome r = call(
                "edit_file", "{\"path\":\"A.java\",\"old_text\":\"int x = 1;\",\"new_text\":\"int x = \\\"one\\\";\"}");
        assertTrue(r.ok(), r.text());
        assertEquals("class A {\n    int x = \"one\";\n}\n", written.get(f));
        assertTrue(
                r.text().startsWith("Edited A.java: 1 replacement.\n1| class A {\n2|     int x = \"one\";"), r.text());
        assertTrue(r.text().endsWith("Diagnostics now:\n2:13 error: incompatible types"), r.text());
        assertEquals("Edit A.java", r.title());
    }

    @Test
    void anAmbiguousEditNamesTheLinesAndReplaceAllChangesThemAll() throws Exception {
        Path f = file("B.txt", "a\nb\na\n");
        ToolRegistry.Outcome r = call("edit_file", "{\"path\":\"B.txt\",\"old_text\":\"a\",\"new_text\":\"c\"}");
        assertFalse(r.ok());
        assertTrue(r.text().contains("matches 2 places (lines 1, 3)"), r.text());
        assertTrue(call("edit_file", "{\"path\":\"B.txt\",\"old_text\":\"a\",\"new_text\":\"c\",\"replace_all\":true}")
                .text()
                .startsWith("Edited B.txt: 2 replacements."));
        assertEquals("c\nb\nc\n", written.get(f));
    }

    @Test
    void aNearMissPointsAtTheLineWithOtherWhitespace() throws Exception {
        file("C.java", "class C {\n\tvoid f() {}\n}\n");
        ToolRegistry.Outcome r =
                call("edit_file", "{\"path\":\"C.java\",\"old_text\":\"    void f() {}\",\"new_text\":\"x\"}");
        assertFalse(r.ok());
        assertTrue(r.text().contains("Line 2 has the same text with other whitespace"), r.text());
        assertTrue(written.isEmpty());
    }

    @Test
    void aWindowsFileKeepsItsLineEndings() throws Exception {
        Path f = file("D.txt", "one\r\ntwo\r\n");
        assertTrue(call("edit_file", "{\"path\":\"D.txt\",\"old_text\":\"one\\ntwo\",\"new_text\":\"uno\\ndos\"}")
                .ok());
        assertEquals("uno\r\ndos\r\n", written.get(f));
    }

    @Test
    void nothingIsWrittenWhenTheChangeIsRefused() throws Exception {
        file("E.txt", "x\n");
        refuse = "Plan mode: changes are off.";
        ToolRegistry.Outcome r = call("edit_file", "{\"path\":\"E.txt\",\"old_text\":\"x\",\"new_text\":\"y\"}");
        assertEquals("Plan mode: changes are off.", r.text());
        assertTrue(written.isEmpty());
    }

    @Test
    void writeFileCreatesNewFilesButNotWholeRewritesOfLongOnes() throws Exception {
        assertTrue(call("write_file", "{\"path\":\"src/New.java\",\"content\":\"class New {}\\n\"}")
                .text()
                .startsWith("Created src/New.java (1 lines)."));
        assertEquals("class New {}\n", written.get(root.resolve("src/New.java")));
        file("Long.txt", "x\n".repeat(EditTools.MAX_REWRITE_LINES + 1));
        ToolRegistry.Outcome r = call("write_file", "{\"path\":\"Long.txt\",\"content\":\"y\"}");
        assertFalse(r.ok());
        assertTrue(r.text().contains("edit_file"), r.text());
        assertFalse(
                call("write_file", "{\"path\":\"../out.txt\",\"content\":\"y\"}")
                        .ok(),
                "never outside the project");
    }

    @Test
    void renameGoesThroughTheLanguageServerAtTheSymbolsColumn() throws Exception {
        Path f = file("F.java", "class F {\n    int count;\n}\n");
        ToolRegistry.Outcome r =
                call("rename_symbol", "{\"path\":\"F.java\",\"line\":2,\"symbol\":\"count\",\"new_name\":\"total\"}");
        assertEquals("Renamed to total: 3 edits in 2 files.", r.text());
        assertEquals(List.of(f + ":2:9 -> total"), bridge.renames);
    }

    @Test
    void withoutAFreshPublishTheDiagnosticsSayTheyMayBeOld() throws Exception {
        file("G.txt", "a\n");
        bridge.diagnostics.add(new McpBridge.Diagnostic(1, 1, "WARNING", "old warning", "x"));
        String r = call("edit_file", "{\"path\":\"G.txt\",\"old_text\":\"a\",\"new_text\":\"b\"}")
                .text();
        assertTrue(r.endsWith("Diagnostics (may be from before the change):\n1:1 warning: old warning"), r);
    }

    @Test
    void helpers() {
        assertEquals(List.of(0, 4), EditTools.occurrences("abc abc", "abc"));
        assertEquals(List.of(0), EditTools.occurrences("aaa", "aa"), "no overlaps");
        assertEquals(3, EditTools.lineOf("a\nb\nc", 4));
        assertEquals("", EditTools.closest("x\n", "nothing like it"));
    }

    @Test
    void saveFileSavesOpenFilesAndSaysClosedOnesAreOnDiskAlready() throws Exception {
        Path a = file("A.txt", "a");
        Path b = file("B.txt", "b");
        bridge.openBuffers.add(a.toString());
        ToolRegistry.Outcome out = call("save_file", "{\"paths\":\"A.txt, B.txt\"}");
        assertTrue(out.ok(), out.text());
        assertEquals(List.of(a.toString()), bridge.saved);
        assertTrue(out.text().contains("Saved A.txt."), out.text());
        assertTrue(out.text().contains("B.txt is not open"), out.text());
        assertTrue(call("save_file", "{\"paths\":\"../outside.txt\"}").text().contains("outside"));
        refuse = "Plan mode: changes are off.";
        assertEquals(
                "Plan mode: changes are off.",
                call("save_file", "{\"paths\":\"A.txt\"}").text());
        assertEquals(1, bridge.saved.size(), "a refused save saves nothing");
    }
}
