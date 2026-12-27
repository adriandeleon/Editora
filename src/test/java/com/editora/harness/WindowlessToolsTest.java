package com.editora.harness;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADE M2 §4: a chat on a folder no window has is offered no tool that needs a window, and its system prompt names
 * none of them; a window's chat is offered every tool, with the prompt it had.
 */
class WindowlessToolsTest {

    @TempDir
    Path dir;

    private static Set<String> names(List<Tool> tools) {
        return tools.stream().map(Tool::name).collect(java.util.stream.Collectors.toSet());
    }

    @Test
    void theWindowOnlyToolsAreHiddenWithNoWindow() {
        Set<String> windowless = names(EditoraAgent.tools(false));
        for (String hidden : Tool.NEEDS_WINDOW) {
            assertFalse(windowless.contains(hidden), hidden);
        }
        for (String kept : List.of(
                "debug_test",
                "debug_state",
                "evaluate",
                "debug_step",
                "debug_stop",
                "apply_changes",
                "breakpoints",
                "read_file",
                "edit_file",
                "write_file",
                "save_file",
                "rename_symbol",
                "diagnostics",
                "workspace_symbols",
                "run_shell",
                "run_tests",
                "test_results",
                "git_status",
                "add_review_comment",
                "open_project")) {
            assertTrue(windowless.contains(kept), kept);
        }
        Set<String> window = names(EditoraAgent.tools(true));
        assertTrue(window.containsAll(Tool.NEEDS_WINDOW), "a window's chat has them all");
        assertEquals(window.size(), windowless.size() + Tool.NEEDS_WINDOW.size());
    }

    @Test
    void theWindowlessPromptNamesNoHiddenTool() {
        String windowless = SystemPrompt.build(dir, "Linux", false);
        for (String hidden : Tool.NEEDS_WINDOW) {
            assertFalse(windowless.contains(hidden), hidden + " in: " + windowless);
        }
        assertFalse(windowless.contains("<editor_state>"), "no editor, no editor state");
        assertTrue(windowless.contains("written to disk at once"));
        assertTrue(windowless.contains("open_project"));
        for (String named :
                List.of("debug_test", "evaluate", "debug_step", "debug_stop", "breakpoints", "apply_changes")) {
            assertTrue(windowless.contains(named), "the folder's own debugger: " + named);
        }

        String window = SystemPrompt.build(dir, "Linux", true);
        assertEquals(SystemPrompt.build(dir, "Linux"), window, "a window's prompt is as it was");
        for (String named : List.of("show_file", "propose_edit", "debug_test", "spring_beans", "run_command")) {
            assertTrue(window.contains(named), named);
        }
    }
}
