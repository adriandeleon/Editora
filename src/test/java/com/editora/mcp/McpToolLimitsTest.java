package com.editora.mcp;

import com.editora.agent.AgentLimits;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What each tool does, as a session's limits name it (C9): every tool that changes a file counts as an edit, so a run
 * held to no edits cannot change one through a tool added later. Master's refactoring tools (rename_symbol,
 * apply_code_action, format_buffer) were not counted when this branch took master in, and got past the limit.
 */
class McpToolLimitsTest {

    @Test
    void theRefactoringToolsAreEdits() {
        for (String name : new String[] {"rename_symbol", "apply_code_action", "format_buffer"}) {
            assertEquals(AgentLimits.Tool.EDIT, McpToolCatalog.does(name), name);
        }
    }

    @Test
    void everyToolThatWritesFilesIsAnEdit() {
        JsonNode tools = new McpToolCatalog(new ObjectMapper(), true, true)
                .listToolsResult()
                .get("tools");
        for (JsonNode tool : tools) {
            JsonNode a = tool.path("annotations");
            boolean writes = a.path("destructiveHint").asBoolean(false)
                    && !a.path("openWorldHint").asBoolean(false);
            String name = tool.get("name").asText();
            if (writes) {
                assertEquals(AgentLimits.Tool.EDIT, McpToolCatalog.does(name), name + " writes files");
            }
        }
    }
}
