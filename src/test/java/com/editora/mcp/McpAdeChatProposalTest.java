package com.editora.mcp;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An ADE chat's agent is offered no proposals (2026-12-13): a proposal is a tab in an IDE window, so the Claude Code
 * CLI in an ADE session had its {@code propose_edit} calls routed to the IDE window holding the file, where the tab
 * opened out of sight, and nine proposals in a row timed out after 4 minutes each. Now {@code propose_edit} is not
 * listed to such a client, a call is refused at once without reaching the bridge, and so is {@code edit_buffer} while
 * every agent edit needs approval. Every other client keeps both.
 */
class McpAdeChatProposalTest {

    private static final ObjectMapper M = new ObjectMapper();

    private final McpToolsTest.StubBridge bridge = new McpToolsTest.StubBridge();
    private final McpTools ide = new McpTools(bridge, M);
    private final McpTools ade = ide.forChat(new McpChats.Chat("p", null), null);

    private static List<String> names(ObjectNode list) {
        List<String> out = new ArrayList<>();
        list.get("tools").forEach(t -> out.add(t.get("name").asText()));
        return out;
    }

    private static ObjectNode call(String tool, String arguments) throws Exception {
        return (ObjectNode) M.readTree("{\"name\":\"" + tool + "\",\"arguments\":" + arguments + "}");
    }

    private static final String EDIT = "{\"path\":\"/p/User.java\",\"old_text\":\"a\",\"new_text\":\"b\"}";

    @Test
    void anAdeChatIsNotOfferedProposeEditAndEveryOtherClientIs() {
        assertTrue(names(ide.listToolsResult()).contains("propose_edit"));
        List<String> adeTools = names(ade.listToolsResult());
        assertFalse(adeTools.contains("propose_edit"), adeTools.toString());
        assertTrue(adeTools.contains("edit_buffer"), "its other edit tools stay");
    }

    @Test
    void anAdeChatsProposeEditIsRefusedAtOnceWithoutOpeningAProposal() throws Exception {
        JsonNode params = call("propose_edit", EDIT);
        assertFalse(ade.waitsForUser(params), "no task: nothing waits for the user");
        ObjectNode r = ade.callTool(params);
        assertTrue(r.get("isError").asBoolean());
        assertEquals(McpTools.NO_PROPOSALS_IN_ADE, r.at("/content/0/text").asText());
        assertNull(bridge.lastProposal, "the bridge opened no proposal tab");

        assertTrue(ide.waitsForUser(params));
        ide.callTool(params);
        assertEquals("/p/User.java|a|b|false|false|null", bridge.lastProposal, "an IDE client still proposes");
    }

    @Test
    void anAdeChatsEditBufferIsRefusedWhileEditsNeedApprovalAndAppliedOtherwise() throws Exception {
        bridge.needApproval = true;
        JsonNode params = call("edit_buffer", EDIT);
        assertFalse(ade.waitsForUser(params));
        ObjectNode r = ade.callTool(params);
        assertTrue(r.get("isError").asBoolean());
        assertEquals(McpTools.NO_PROPOSALS_IN_ADE, r.at("/content/0/text").asText());
        JsonNode whole =
                call("edit_buffer", "{\"path\":\"/p/User.java\",\"new_text\":\"b\",\"replace_whole_buffer\":true}");
        assertEquals(
                McpTools.NO_PROPOSALS_IN_ADE,
                ade.callTool(whole).at("/content/0/text").asText());
        assertNull(bridge.lastProposal, "the bridge opened no proposal tab");
        assertEquals(0, bridge.edits);

        bridge.needApproval = false;
        assertFalse(ade.callTool(params).path("isError").asBoolean(false));
        assertEquals(1, bridge.edits, "without approval an ADE chat's edit applies as before");
    }
}
