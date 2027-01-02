package com.editora.mcp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An ADE chat's proposals (2026-12-13). A proposal used to be a tab in an IDE window: the Claude Code CLI in an ADE
 * session had its {@code propose_edit} calls routed to the IDE window holding the file, where the tab opened out of
 * sight, and nine proposals in a row timed out after 4 minutes each. Now an ADE chat's proposal is a card in its own
 * transcript ({@link McpChats.Sessions#reviewEdit}), applied only on Accept and only where the text has not moved; a
 * chat with no ADE window to ask in is not offered {@code propose_edit} and is refused at once. Every other client
 * keeps the IDE window's tab.
 */
class McpAdeChatProposalTest {

    private static final ObjectMapper M = new ObjectMapper();

    /** The chat's card, as a fake: records what it was asked and answers {@link #answer}. */
    static final class FakeCard implements McpChats.Sessions {
        String answer = McpChats.EDIT_ACCEPTED;

        @Nullable
        String refusal;

        @Nullable
        Runnable meanwhile;

        final List<String> asked = new ArrayList<>();

        /** The chat's permission mode ({@link McpChats.Sessions#mode}); null: unknown. */
        @Nullable
        String mode;

        @Override
        public @Nullable String mode() {
            return mode;
        }

        @Override
        public McpChats.Reply<McpChats.Started> start(McpChats.Start request, java.util.function.BooleanSupplier c) {
            return McpChats.Reply.refused("no");
        }

        @Override
        public McpChats.Reply<String> send(String session, String message) {
            return McpChats.Reply.refused("no");
        }

        @Override
        public McpChats.Reply<List<McpChats.Member>> list() {
            return McpChats.Reply.refused("no");
        }

        @Override
        public McpChats.Reply<String> reviewEdit(String path, String before, String after, @Nullable String why) {
            asked.add(path + "|" + before + "|" + after + "|" + why);
            if (meanwhile != null) {
                meanwhile.run();
            }
            return refusal != null ? McpChats.Reply.refused(refusal) : McpChats.Reply.ok(answer);
        }
    }

    private final McpToolsTest.StubBridge bridge = new McpToolsTest.StubBridge();
    private final McpTools ide = new McpTools(bridge, M);
    /** A chat with no ADE window to ask in. */
    private final McpTools windowless = ide.forChat(new McpChats.Chat("p", null), null);

    private final FakeCard card = new FakeCard();
    private final McpTools ade = ide.forChat(new McpChats.Chat("p", card), null);

    private static List<String> names(ObjectNode list) {
        List<String> out = new ArrayList<>();
        list.get("tools").forEach(t -> out.add(t.get("name").asText()));
        return out;
    }

    private static ObjectNode call(String tool, String arguments) throws Exception {
        return (ObjectNode) M.readTree("{\"name\":\"" + tool + "\",\"arguments\":" + arguments + "}");
    }

    private static final String EDIT = "{\"path\":\"/p/User.java\",\"old_text\":\"a\",\"new_text\":\"b\"}";
    private static final String EDIT_WHY =
            "{\"path\":\"/p/User.java\",\"old_text\":\"a\",\"new_text\":\"b\",\"reason\":\"rename\"}";

    private static String text(ObjectNode result) {
        return result.at("/content/0/text").asText();
    }

    private static JsonNode body(ObjectNode result) throws Exception {
        return M.readTree(text(result));
    }

    // --- a chat with its ADE window: the card ---------------------------------------------------------------

    @Test
    void anAdeChatWithItsWindowIsOfferedProposeEditAndWaitsForTheUser() throws Exception {
        assertTrue(names(ade.listToolsResult()).contains("propose_edit"));
        assertTrue(ade.waitsForUser(call("propose_edit", EDIT)));
    }

    @Test
    void anAcceptedCardAppliesTheChangeWhereTheFileIsAndNoTabOpens() throws Exception {
        bridge.bufferText = "x a y";
        ObjectNode r = ade.callTool(call("propose_edit", EDIT_WHY));

        assertEquals(List.of("/p/User.java|x a y|x b y|rename"), card.asked, "the card shows the whole change");
        assertEquals("accepted", body(r).get("outcome").asText());
        assertEquals("/p/User.java", bridge.replacedPath);
        assertEquals("x b y", bridge.replacedNew, "applied where the edits go, as one change");
        assertNull(bridge.lastProposal, "no proposal tab in an IDE window");
    }

    @Test
    void aRejectedOrUnansweredCardChangesNothing() throws Exception {
        bridge.bufferText = "x a y";
        card.answer = McpChats.EDIT_REJECTED;
        assertEquals(
                "rejected",
                body(ade.callTool(call("propose_edit", EDIT))).get("outcome").asText());
        card.answer = McpChats.EDIT_UNANSWERED;
        assertEquals(
                "timeout",
                body(ade.callTool(call("propose_edit", EDIT))).get("outcome").asText());
        assertEquals(0, bridge.replacements);
    }

    @Test
    void aFileThatChangedWhileTheCardWasUpIsNotOverwritten() throws Exception {
        bridge.bufferText = "x a y";
        card.meanwhile = () -> bridge.bufferText = "x a y z"; // the user typed while the card was up
        ObjectNode r = ade.callTool(call("propose_edit", EDIT));
        assertTrue(r.get("isError").asBoolean());
        assertEquals(McpTools.CHANGED_MEANWHILE, text(r));
        assertEquals(0, bridge.replacements);
    }

    @Test
    void whatCannotBeProposedIsRefusedBeforeAnyCard() throws Exception {
        bridge.bufferText = "x a a y";
        assertTrue(text(ade.callTool(call("propose_edit", EDIT))).contains("more than once"));
        assertEquals(
                McpTools.NAME_THE_FILE,
                text(ade.callTool(call("propose_edit", "{\"old_text\":\"a\",\"new_text\":\"b\"}"))));
        bridge.bufferText = null;
        assertTrue(text(ade.callTool(call("propose_edit", EDIT))).startsWith("No open buffer or file for"));
        card.refusal = "This chat does not run in the ADE window any more.";
        bridge.bufferText = "x a y";
        assertEquals(card.refusal, text(ade.callTool(call("propose_edit", EDIT))));
        assertEquals(1, card.asked.size(), "only the last one reached the card");
        assertEquals(0, bridge.replacements);
    }

    @Test
    void editBufferWhileEditsNeedApprovalAsksOnTheCardToo() throws Exception {
        bridge.needApproval = true;
        bridge.bufferText = "x a y";
        ObjectNode params = call("edit_buffer", EDIT);
        assertTrue(ade.waitsForUser(params));
        assertTrue(body(ade.callTool(params)).get("applied").asBoolean());
        assertEquals("x b y", bridge.replacedNew);
        card.answer = McpChats.EDIT_REJECTED;
        assertTrue(text(ade.callTool(params)).startsWith("The user rejected the edit"));
        assertEquals(1, bridge.replacements);
        assertEquals(0, bridge.edits, "never applied unasked");
        assertNull(bridge.lastProposal);
    }

    /**
     * 2026-12-14: a Claude Code chat on Auto got an "Allow" card for each of its edit_buffer calls, five in a row,
     * because every agent edit needing approval ignored the chat's mode. A mode that edits without asking applies them
     * at once now, as the agent's own Write does.
     */
    @Test
    void editBufferOfAChatWhoseModeEditsWithoutAskingAppliesAtOnce() throws Exception {
        bridge.needApproval = true;
        bridge.bufferText = "x a y";
        ObjectNode params = call("edit_buffer", EDIT);
        for (String mode : List.of("auto", "edit", "acceptEdits", "bypassPermissions", "autoEdit", "yolo")) {
            card.mode = mode;
            assertFalse(ade.waitsForUser(params), mode + ": nothing waits for the user");
            assertTrue(body(ade.callTool(params)).get("applied").asBoolean(), mode);
        }
        assertEquals(List.of(), card.asked, "no card for any of them");
        assertEquals(6, bridge.edits, "each applied where the edits go");
        assertNull(bridge.lastProposal);
    }

    @Test
    void editBufferOfAChatThatAsksOrPlansStillAsksOnTheCard() throws Exception {
        bridge.needApproval = true;
        bridge.bufferText = "x a y";
        ObjectNode params = call("edit_buffer", EDIT);
        for (String mode : Arrays.asList("ask", "default", "plan", "dontAsk", "read-only", null)) {
            card.mode = mode;
            assertTrue(ade.waitsForUser(params), String.valueOf(mode));
            ade.callTool(params);
        }
        assertEquals(6, card.asked.size(), "a card each time");
        assertEquals(0, bridge.edits, "never applied unasked");
    }

    @Test
    void withoutTheSettingEveryModeAppliesAtOnceAsBefore() throws Exception {
        bridge.bufferText = "x a y";
        card.mode = "ask";
        ObjectNode params = call("edit_buffer", EDIT);
        assertFalse(ade.waitsForUser(params));
        assertTrue(body(ade.callTool(params)).get("applied").asBoolean());
        assertEquals(List.of(), card.asked);
    }

    @Test
    void theModesThatEditWithoutAsking() {
        for (String yes : List.of(
                "edit", "auto", "acceptEdits", "autoEdit", "bypassPermissions", "yolo", "full-access", "AUTO")) {
            assertTrue(McpChats.editsUnasked(yes), yes);
        }
        for (String no : List.of("ask", "default", "manual", "plan", "dontAsk", "read-only", "", "editor")) {
            assertFalse(McpChats.editsUnasked(no), no);
        }
        assertFalse(McpChats.editsUnasked(null));
    }

    /** What the agent's own permission card is skipped for: the calls Editora asks about itself, as above. */
    @Test
    void theCallsEditoraAsksAboutItself() {
        assertTrue(McpChats.asksItself("propose_edit", false, false, true, "auto"), "a proposal always asks");
        assertTrue(McpChats.asksItself("edit_buffer", false, true, true, "ask"));
        assertTrue(McpChats.asksItself("edit_buffer", false, true, true, null));
        assertTrue(
                McpChats.asksItself("edit_buffer", false, true, false, "auto"), "outside the ADE the setting decides");
        assertFalse(
                McpChats.asksItself("edit_buffer", false, true, true, "auto"),
                "applied at once: the agent's card asks");
        assertFalse(McpChats.asksItself("edit_buffer", false, false, true, "ask"));
        assertFalse(McpChats.asksItself("save_buffer", false, true, true, "ask"));
        assertFalse(
                McpChats.asksItself("execute_command", false, true, true, "ask"), "its own prompt is not a diff card");
    }

    @Test
    void theRelayOfAChatWaitsForTheCardAsLongAsForAStartCard() {
        JsonNode propose = M.valueToTree(Map.of("name", "propose_edit"));
        assertEquals(McpStdio.TASK_RESULT_TIMEOUT, McpStdio.timeout("tools/call", propose, true));
        assertEquals(McpStdio.timeout("tools/call"), McpStdio.timeout("tools/call", propose, false));
    }

    // --- a chat with no ADE window, and every other client --------------------------------------------------

    @Test
    void aChatWithNoWindowIsNotOfferedProposeEditAndEveryOtherClientIs() {
        assertTrue(names(ide.listToolsResult()).contains("propose_edit"));
        List<String> tools = names(windowless.listToolsResult());
        assertFalse(tools.contains("propose_edit"), tools.toString());
        assertTrue(tools.contains("edit_buffer"), "its other edit tools stay");
    }

    @Test
    void aChatWithNoWindowIsRefusedAtOnceAndAnIdeClientStillGetsItsTab() throws Exception {
        JsonNode params = call("propose_edit", EDIT);
        assertFalse(windowless.waitsForUser(params), "no task: nothing waits for the user");
        ObjectNode r = windowless.callTool(params);
        assertTrue(r.get("isError").asBoolean());
        assertEquals(McpTools.NO_PROPOSALS_IN_ADE, text(r));
        assertNull(bridge.lastProposal, "the bridge opened no proposal tab");

        assertTrue(ide.waitsForUser(params));
        ide.callTool(params);
        assertEquals("/p/User.java|a|b|false|false|null", bridge.lastProposal, "an IDE client still proposes");
    }

    @Test
    void aChatWithNoWindowHasItsApprovedEditBufferRefusedAndItsPlainOneApplied() throws Exception {
        bridge.needApproval = true;
        JsonNode params = call("edit_buffer", EDIT);
        assertFalse(windowless.waitsForUser(params));
        assertTrue(text(windowless.callTool(params)).contains(McpTools.NO_PROPOSALS_IN_ADE));
        assertNull(bridge.lastProposal, "the bridge opened no proposal tab");
        assertEquals(0, bridge.edits);

        bridge.needApproval = false;
        assertFalse(windowless.callTool(params).path("isError").asBoolean(false));
        assertEquals(1, bridge.edits, "without approval its edit applies as before");
    }
}
