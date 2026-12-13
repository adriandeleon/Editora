package com.editora.mcp;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.claudecli.ClaudeCli;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the Claude Code CLI agent is asked about Editora's tools ({@link ClaudeCli#EDITORA_TOOLS_PROMPT}) names only
 * tools this server lists, and stays short: it is sent with every session.
 */
class McpToolPromptTest {

    @Test
    void theNudgeNamesOnlyToolsTheServerListsAndStaysShort() {
        Set<String> listed = new HashSet<>();
        for (JsonNode tool :
                new McpToolCatalog(new ObjectMapper()).listToolsResult().get("tools")) {
            listed.add(tool.get("name").asText());
        }
        String prompt = ClaudeCli.EDITORA_TOOLS_PROMPT;
        Matcher names = Pattern.compile("\\b[a-z]+(?:_[a-z]+)+\\b").matcher(prompt);
        Set<String> named = new HashSet<>();
        while (names.find()) {
            named.add(names.group());
        }
        assertTrue(named.size() >= 8, "the tools it recommends: " + named);
        for (String name : named) {
            assertTrue(listed.contains(name), name + " is not one of Editora's MCP tools: " + listed);
        }
        int words = prompt.strip().split("\\s+").length;
        assertTrue(words <= 120, "every session pays for it: " + words + " words");
    }
}
