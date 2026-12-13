package com.editora.mcp;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code terminal_read} (gap G12): offered only to an ADE chat's agent, read-only, with no tool to type into the
 * user's terminal; its arguments are checked, and it answers from the installed window's reader, or says no window
 * answers.
 */
class McpTerminalsTest {

    private static final ObjectMapper M = new ObjectMapper();

    private Runnable uninstall = () -> {};

    @AfterEach
    void tearDown() {
        uninstall.run();
    }

    private static List<String> names(ObjectNode list) {
        return java.util.stream.StreamSupport.stream(list.get("tools").spliterator(), false)
                .map(t -> t.get("name").asText())
                .toList();
    }

    @Test
    void onlyAChatsAgentIsOfferedItAndItOnlyReads() {
        assertFalse(names(new McpToolCatalog(M, false).listToolsResult(true)).contains(McpTerminals.TOOL));
        ObjectNode chat = new McpToolCatalog(M, true).listToolsResult(true);
        assertTrue(names(chat).contains(McpTerminals.TOOL));
        JsonNode tool = null;
        for (JsonNode t : chat.get("tools")) {
            if (t.get("name").asText().equals(McpTerminals.TOOL)) {
                tool = t;
            }
        }
        assertTrue(tool != null && tool.path("annotations").path("readOnlyHint").asBoolean(), "read-only");
        assertFalse(
                names(chat).stream().anyMatch(n -> n.startsWith("terminal_") && !n.equals(McpTerminals.TOOL)),
                "no tool types into the user's terminal");
    }

    @Test
    void itAnswersFromTheWindowsReaderWithTheArgumentsChecked() {
        assertTrue(text(McpTerminals.call(M, "c1", null)).contains("no ADE window"));

        AtomicReference<String> asked = new AtomicReference<>();
        uninstall = McpTerminals.install((chatId, lines, tab) -> {
            asked.set(chatId + " " + lines + " " + tab);
            return McpChats.Reply.ok(new McpTerminals.Read(
                    "/w",
                    List.of(new McpTerminals.Tab("bash", true), new McpTerminals.Tab("logs", false)),
                    "logs",
                    "boom",
                    2));
        });
        ObjectNode r =
                McpTerminals.call(M, "c1", M.createObjectNode().put("lines", 20).put("tab", "logs"));
        assertFalse(r.get("isError").asBoolean(), text(r));
        assertEquals("c1 20 logs", asked.get());
        assertTrue(text(r).contains("\"text\" : \"boom\"") && text(r).contains("2 secret values were hidden"), text(r));

        McpTerminals.call(M, "c1", M.createObjectNode());
        assertEquals("c1 " + McpTerminals.DEFAULT_LINES + " null", asked.get());
        assertTrue(McpTerminals.call(M, "c1", M.createObjectNode().put("lines", 0))
                .get("isError")
                .asBoolean());
        assertTrue(McpTerminals.call(M, "c1", M.createObjectNode().put("lines", 401))
                .get("isError")
                .asBoolean());
        assertTrue(McpTerminals.call(M, "c1", M.createObjectNode().put("lines", "x"))
                .get("isError")
                .asBoolean());

        uninstall.run();
        uninstall = McpTerminals.install((chatId, lines, tab) -> McpChats.Reply.refused("no terminal open"));
        ObjectNode refused = McpTerminals.call(M, "c1", null);
        assertTrue(refused.get("isError").asBoolean());
        assertEquals("no terminal open", text(refused));
    }

    private static String text(ObjectNode result) {
        return result.path("content").path(0).path("text").asText();
    }
}
