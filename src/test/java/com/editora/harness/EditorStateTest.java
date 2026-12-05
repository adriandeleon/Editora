package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorStateTest {

    @Test
    void nothingRendersNothing() {
        assertEquals("", EditorState.NONE.render());
    }

    @Test
    void theBlockNamesFileCaretSymbolSelectionOpenFilesAndFrame() {
        EditorState s = new EditorState(
                "src/Foo.java",
                42,
                7,
                "method bar in class Foo",
                40,
                43,
                "int x = 1;",
                List.of("src/Foo.java", "README.md (unsaved)"),
                "Foo.bar (src/Foo.java:42)");
        String block = s.render();
        assertTrue(block.startsWith("<editor_state>\n"), block);
        assertTrue(block.endsWith("</editor_state>"), block);
        assertTrue(block.contains(
                "Active file: src/Foo.java, caret at line 42, column 7, inside method bar in class Foo"));
        assertTrue(block.contains("Selection (lines 40–43):\n```\nint x = 1;\n```"), block);
        assertTrue(block.contains("Open files: src/Foo.java, README.md (unsaved)"), block);
        assertTrue(block.contains("Debugger: paused in Foo.bar (src/Foo.java:42)"), block);
    }

    @Test
    void aLongSelectionIsCutAndManyOpenFilesAreCounted() {
        String big = "x".repeat(EditorState.MAX_SELECTION_CHARS + 50);
        List<String> files =
                java.util.stream.IntStream.range(0, 25).mapToObj(i -> "f" + i).toList();
        String block = new EditorState("a", 1, 1, null, 1, 9, big, files, null).render();
        assertTrue(block.contains("selection cut"), block);
        assertFalse(block.contains("x".repeat(EditorState.MAX_SELECTION_CHARS + 1)));
        assertTrue(block.contains("(and 5 more)"), block);
    }

    @Test
    void theEnclosingSymbolIsTheChainFromTheOutsideIn() {
        McpBridge.Symbol method = new McpBridge.Symbol("bar", "", "Method", 10, 20, List.of());
        McpBridge.Symbol other = new McpBridge.Symbol("baz", "", "Method", 22, 30, List.of());
        McpBridge.Symbol cls = new McpBridge.Symbol("Foo", "", "Class", 1, 40, List.of(method, other));
        assertEquals("method bar in class Foo", EditorState.enclosing(List.of(cls), 15));
        assertEquals("class Foo", EditorState.enclosing(List.of(cls), 21), "between methods");
        assertNull(EditorState.enclosing(List.of(cls), 50));
    }

    @Test
    void theSystemPromptReadsTheProjectsAgentInstructionsAndStaysTheSame(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("AGENTS.md"), "Run mvn spotless:apply.");
        String a = SystemPrompt.build(dir, "Linux");
        assertTrue(a.contains("<file name=\"AGENTS.md\">\nRun mvn spotless:apply.\n</file>"), a);
        assertTrue(a.contains("Project folder: " + dir), a);
        assertEquals(a, SystemPrompt.build(dir, "Linux"), "byte-identical, so the provider's cache serves it");
        Files.writeString(dir.resolve("CLAUDE.md"), "y".repeat(SystemPrompt.MAX_INSTRUCTIONS_CHARS));
        assertTrue(SystemPrompt.instructions(dir).length() <= SystemPrompt.MAX_INSTRUCTIONS_CHARS + 20);
        assertFalse(SystemPrompt.build(null, "Linux").contains("Project folder"));
    }
}
