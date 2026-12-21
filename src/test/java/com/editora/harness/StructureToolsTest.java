package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Editora Agent's structure tools (docs/mcp-refactor-tools.md, R7) over the fake bridge: a symbol named on its
 * line becomes a place, a hierarchy reads as a tree, a code action is picked by its title, and a change asks the
 * harness's permission before it is applied.
 */
class StructureToolsTest {

    @TempDir
    Path root;

    private final FakeBridge bridge = new FakeBridge();
    private final ToolRegistry tools = new ToolRegistry(StructureTools.all());
    private volatile String refuse;
    private final List<String> allowed = new java.util.concurrent.CopyOnWriteArrayList<>();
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
                try {
                    return Files.readString(file);
                } catch (Exception e) {
                    throw new Tool.Failure("no such file");
                }
            }

            @Override
            public void allowChange(String title) throws Tool.Failure {
                allowed.add(title);
                if (refuse != null) {
                    throw new Tool.Failure(refuse);
                }
            }
        };
        Files.writeString(root.resolve("A.java"), "class A {\n    int total() { return 1; }\n}\n");
    }

    private ToolRegistry.Outcome call(String name, String json) {
        return tools.call(name, json, ctx);
    }

    @Test
    void aCallHierarchyIsAskedAtTheSymbolAndReadsAsATree() {
        String a = root.resolve("A.java").toString();
        bridge.hierarchy = List.of(
                new McpBridge.HierarchyItem(0, "total", "()", "method", a, 2, 9, 0),
                new McpBridge.HierarchyItem(
                        1, "main", "", "method", root.resolve("B.java").toString(), 5, 3, 4));
        ToolRegistry.Outcome r = call("call_hierarchy", "{\"path\":\"A.java\",\"line\":2,\"symbol\":\"total\"}");
        assertTrue(r.ok(), r.text());
        assertEquals("total () (method) — A.java:2\n  main (method) — B.java:5  …and 4 more", r.text());
        assertEquals(List.of("calls " + a + ":2:9 up=true depth=1"), bridge.structure);
    }

    @Test
    void aTypeHierarchyWithNoDirectionLeavesItToTheDefaultAndABadOneIsRefused() {
        String a = root.resolve("A.java").toString();
        assertTrue(call("type_hierarchy", "{\"path\":\"A.java\",\"line\":1,\"symbol\":\"A\"}")
                .ok());
        assertEquals("types " + a + ":1:7 up=null depth=2", bridge.structure.getFirst());
        ToolRegistry.Outcome bad =
                call("type_hierarchy", "{\"path\":\"A.java\",\"line\":1,\"symbol\":\"A\",\"direction\":\"left\"}");
        assertFalse(bad.ok());
        assertTrue(bad.text().contains("supertypes or subtypes"), bad.text());
    }

    @Test
    void aCodeActionIsAppliedByItsTitleAfterThePermission() {
        String a = root.resolve("A.java").toString();
        bridge.actions = List.of(
                new McpBridge.CodeActionInfo("Add import", "quickfix", true, "h1"),
                new McpBridge.CodeActionInfo("Organize imports", "source", false, "h2"));
        ToolRegistry.Outcome listed = call("code_actions", "{\"path\":\"A.java\",\"line\":2}");
        assertEquals("- Add import [quickfix] (preferred)\n- Organize imports [source]", listed.text());
        assertTrue(bridge.structure.contains("actions " + a + ":2:1-2:30 null"), bridge.structure.toString());
        ToolRegistry.Outcome applied =
                call("apply_code_action", "{\"path\":\"A.java\",\"line\":2,\"title\":\"Organize imports\"}");
        assertTrue(applied.ok(), applied.text());
        assertEquals("h2: 1 edit in 1 file.", applied.text());
        assertEquals(List.of("h2"), allowed);
    }

    @Test
    void anUnknownTitleOrARefusedPermissionChangesNothing() {
        bridge.actions = List.of(new McpBridge.CodeActionInfo("Add import", "quickfix", true, "h1"));
        assertFalse(call("apply_code_action", "{\"path\":\"A.java\",\"line\":2,\"title\":\"Nope\"}")
                .ok());
        refuse = "Plan mode: changes are off.";
        ToolRegistry.Outcome r = call("apply_code_action", "{\"path\":\"A.java\",\"line\":2,\"title\":\"Add import\"}");
        assertEquals("Plan mode: changes are off.", r.text());
        assertFalse(bridge.structure.stream().anyMatch(s -> s.startsWith("apply")), bridge.structure.toString());
    }

    @Test
    void formatFileFormatsTheLinesAsked() {
        String a = root.resolve("A.java").toString();
        ToolRegistry.Outcome r = call("format_file", "{\"path\":\"A.java\",\"start_line\":2,\"end_line\":3}");
        assertTrue(r.ok(), r.text());
        assertTrue(bridge.structure.contains("format " + a + " 2-3"), bridge.structure.toString());
        assertTrue(bridge.openedForLsp.contains(a), "the file is opened on its server first");
    }

    @Test
    void aFailedApplyIsTheToolsFailure() {
        bridge.applyRefusal = "The file changed since it was formatted; nothing was applied.";
        ToolRegistry.Outcome r = call("format_file", "{\"path\":\"A.java\"}");
        assertFalse(r.ok());
        assertEquals("The file changed since it was formatted; nothing was applied.", r.text());
    }
}
