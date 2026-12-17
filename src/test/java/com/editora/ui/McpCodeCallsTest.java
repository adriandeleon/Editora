package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.editorconfig.EditorConfigProperties;
import com.editora.lsp.FormattingIndent;
import com.editora.lsp.LspManager;
import com.editora.lsp.WorkspaceEditMapper;
import com.editora.mcp.McpBridge;
import com.editora.text.LspTextEdit;
import com.google.gson.JsonPrimitive;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.Command;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The pure parts of {@link McpCodeCalls}: the hierarchy walk, the change list's answers, and a change's files. */
class McpCodeCallsTest {

    private static LspManager.HierarchyNode node(String name) {
        return new LspManager.HierarchyNode(name, "", "Method", Path.of("/p/" + name + ".java"), 2, 4, name);
    }

    @Test
    void theWalkGoesDepthFirstToTheDepthAskedAndNoFurther() {
        Map<String, List<LspManager.HierarchyNode>> tree = Map.of(
                "a", List.of(node("b"), node("c")),
                "b", List.of(node("d")),
                "c", List.of(),
                "d", List.of(node("e")));
        McpCodeCalls.Walk walk = new McpCodeCalls.Walk(n -> tree.getOrDefault(n.name(), List.of()), 2, 50);
        walk.visit(node("a"), 0);
        assertEquals(
                List.of("0a", "1b", "2d", "1c"),
                walk.out.stream().map(i -> i.depth() + i.name()).toList());
        McpBridge.HierarchyItem first = walk.out.getFirst();
        assertEquals(Path.of("/p/a.java").toString(), first.path(), "the OS's own separators");
        assertEquals(3, first.line(), "1-based");
        assertEquals(5, first.column(), "1-based");
        assertEquals("method", first.kind());
    }

    @Test
    void theCapCountsWhatItLeftOutOnTheParent() {
        List<LspManager.HierarchyNode> many = List.of(node("b"), node("c"), node("d"), node("e"));
        McpCodeCalls.Walk walk = new McpCodeCalls.Walk(n -> n.name().equals("a") ? many : List.of(), 1, 3);
        walk.visit(node("a"), 0);
        assertEquals(3, walk.out.size());
        assertEquals(2, walk.out.getFirst().more(), "d and e left out");
    }

    @Test
    void aJdkNodeKeepsItsLibraryUri() {
        LspManager.HierarchyNode lib = new LspManager.HierarchyNode("List", "", "Interface", null, 0, 0, "x");
        assertEquals("", McpCodeCalls.item(lib, 1, 0).path(), "no file and no jdt: URI: an empty path, not a crash");
    }

    private static McpBridge.PlannedChange change(String command) {
        return new McpBridge.PlannedChange(
                "Rename to sum",
                "/p/A.java",
                List.of(
                        new McpBridge.ChangedFile("/p/A.java", 2, null, null, "a", "b"),
                        new McpBridge.ChangedFile("/p/B.java", 1, "/p/C.java", null, "c", "d")),
                true,
                command,
                "h");
    }

    @Test
    void everyRowTickedIsAllOfIt() {
        McpBridge.ChangeReview r = McpCodeCalls.reviewed(change(null), List.of("/p/A.java", "/p/B.java"), "cmd");
        assertEquals("accepted", r.outcome());
        assertNull(r.kept());
    }

    @Test
    void aRowUntickedLeavesThatFileOut() {
        McpBridge.ChangeReview r = McpCodeCalls.reviewed(change(null), List.of("/p/B.java"), "cmd");
        assertEquals("accepted", r.outcome());
        assertEquals(List.of("/p/B.java"), r.kept());
    }

    @Test
    void theCommandsRowUntickedRejectsTheWhole() {
        McpBridge.ChangeReview r =
                McpCodeCalls.reviewed(change("Add import"), List.of("/p/A.java", "/p/B.java"), "cmd");
        assertEquals("rejected", r.outcome());
        assertEquals(
                "accepted",
                McpCodeCalls.reviewed(change("Add import"), List.of("/p/A.java", "/p/B.java", "cmd"), "cmd")
                        .outcome());
    }

    @Test
    void theSummaryCountsOnlyTheFilesKept() {
        assertEquals("Rename to sum: 3 edits in 2 files, 1 file moved.", McpCodeCalls.summary(change(null), null));
        assertEquals("Rename to sum: 2 edits in 1 file.", McpCodeCalls.summary(change(null), List.of("/p/A.java")));
        assertEquals(
                "Rename to sum: 3 edits in 2 files, 1 file moved, and ran Add import.",
                McpCodeCalls.summary(change("Add import"), null));
    }

    @Test
    void agentsGetTheServersActionsButNotThoseTheEditorDrivesWithADialog() {
        CodeAction fix = new CodeAction("Import List");
        assertTrue(McpCodeCalls.forAgents(fix));
        assertTrue(McpCodeCalls.forAgents(new Command("Organize", "java.edit.organizeImports")));
        CodeAction generate = new CodeAction("Generate toString()...");
        generate.setCommand(new Command(
                "Generate toString()...", "java.action.generateToStringPrompt", List.of(new JsonPrimitive("{}"))));
        assertFalse(McpCodeCalls.forAgents(generate), "a jdtls generator asks the user which fields");
        assertFalse(
                McpCodeCalls.forAgents(new Command("Bind", com.editora.lsp.XmlServer.BINDING_WIZARD)),
                "lemminx's wizard is a dialog");
        assertFalse(McpCodeCalls.forAgents("an ESLint fix of the editor's own"));
        assertFalse(McpCodeCalls.forAgents(null));
    }

    @Test
    void aFolderFileIsFormattedWithItsEditorConfigElseItsOwnTabs() {
        FormattingIndent ec = McpCodeCalls.folderIndent(
                "\tx\n", new EditorConfigProperties(true, 2, null, null, null, true, null, null));
        assertEquals(2, ec.tabSize());
        assertTrue(ec.insertSpaces(), "the EditorConfig says spaces, whatever the text has");
        FormattingIndent tabs = McpCodeCalls.folderIndent("a\n\tb\n", EditorConfigProperties.EMPTY);
        assertFalse(tabs.insertSpaces());
        assertEquals(4, tabs.tabSize());
        assertTrue(McpCodeCalls.folderIndent("a\n  b\n", EditorConfigProperties.EMPTY)
                .insertSpaces());
    }

    @Test
    void aChangesFilesCarryTheirTextBeforeAndAfterAndWhereTheyMove() {
        Path a = Path.of("/p/A.java");
        Path b = Path.of("/p/B.java");
        WorkspaceEditMapper.Mapped mapped = new WorkspaceEditMapper.Mapped(
                List.of(new WorkspaceEditMapper.FileEdit(a, List.of(new LspTextEdit(0, 6, 0, 7, "B")))),
                List.of(new WorkspaceEditMapper.FileRename(a, b, false)));
        List<McpBridge.ChangedFile> files = McpCodeCalls.files(mapped, p -> "class A {}\n");
        assertEquals(1, files.size(), "the edit and the move are one row");
        McpBridge.ChangedFile f = files.getFirst();
        assertEquals("class A {}\n", f.before());
        assertEquals("class B {}\n", f.after());
        assertEquals(b.toString(), f.movesTo());
        assertTrue(McpCodeCalls.movesFiles(mapped));
    }

    @Test
    void keepingSomeFilesDropsTheOthersEditsAndMoves() {
        Path a = Path.of("/p/A.java");
        Path c = Path.of("/p/C.java");
        WorkspaceEditMapper.Mapped mapped = new WorkspaceEditMapper.Mapped(
                List.of(
                        new WorkspaceEditMapper.FileEdit(a, List.of(new LspTextEdit(0, 0, 0, 1, "x"))),
                        new WorkspaceEditMapper.FileEdit(c, List.of(new LspTextEdit(0, 0, 0, 1, "y")))),
                List.of(new WorkspaceEditMapper.FileRename(c, Path.of("/p/D.java"), false)));
        WorkspaceEditMapper.Mapped kept = McpCodeCalls.keep(mapped, List.of(a.toString()));
        assertEquals(1, kept.edits().size());
        assertEquals(a, kept.edits().getFirst().file());
        assertTrue(kept.renames().isEmpty());
        assertEquals(mapped, McpCodeCalls.keep(mapped, null));
    }
}
