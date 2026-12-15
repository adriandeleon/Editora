package com.editora.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code plan_update} and {@code plan_removed}, unstable in ACP v1 (docs/ade-acp-v2.md, V1): Editora says it shows
 * them, and reads each kind of plan an agent may send.
 */
class AcpPlanUpdateTest {

    private static final ObjectMapper M = new ObjectMapper();

    private static AcpJson.Update parse(String update) {
        JsonNode params;
        try {
            params = M.readTree("{\"sessionId\":\"s\",\"update\":" + update + "}");
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        return AcpJson.parseUpdate(params);
    }

    @Test
    void theClientSaysItShowsPlans() {
        assertTrue(AcpJson.initializeParams(M, false)
                .path("clientCapabilities")
                .path("plan")
                .isObject());
        assertTrue(AcpJson.initializeParams(M, true)
                .path("clientCapabilities")
                .path("plan")
                .isObject());
    }

    @Test
    void aMarkdownPlanIsItsTextUnderItsId() {
        AcpJson.Update u = parse("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"markdown\",\"planId\":\"p1\","
                + "\"content\":\"# Fix\\n\\n1. Read\"}}");
        assertEquals(AcpJson.UpdateKind.PLAN_TEXT, u.kind());
        assertEquals("p1", u.planId());
        assertEquals("# Fix\n\n1. Read", u.text());
        assertEquals("s", u.sessionId());
    }

    @Test
    void anItemsPlanIsATaskListUnderItsId() {
        AcpJson.Update u = parse("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"items\",\"planId\":\"t1\","
                + "\"entries\":[{\"content\":\"Read\",\"status\":\"completed\",\"priority\":\"high\"},"
                + "{\"content\":\"Fix\",\"status\":\"pending\",\"priority\":\"low\"}]}}");
        assertEquals(AcpJson.UpdateKind.PLAN, u.kind());
        assertEquals("t1", u.planId());
        assertEquals(
                java.util.List.of(
                        new AcpJson.PlanEntry("Read", "completed", "high"),
                        new AcpJson.PlanEntry("Fix", "pending", "low")),
                u.planEntries());
        assertEquals("Read\nFix", u.text());
    }

    @Test
    void aFilePlanIsALinkToItsFile() {
        AcpJson.Update u = parse("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"file\",\"planId\":\"f\","
                + "\"uri\":\"file:///home/me/plans/fix%20it.md\"}}");
        assertEquals(AcpJson.UpdateKind.PLAN_TEXT, u.kind());
        assertEquals("[fix%20it.md](file:///home/me/plans/fix%20it.md)", u.text());
    }

    @Test
    void aRemovedPlanIsItsId() {
        AcpJson.Update u = parse("{\"sessionUpdate\":\"plan_removed\",\"planId\":\"p1\"}");
        assertEquals(AcpJson.UpdateKind.PLAN_REMOVED, u.kind());
        assertEquals("p1", u.planId());
    }

    @Test
    void aPlanWithNoIdOrOfATypeNotKnownIsIgnoredAndAnOldPlanHasNoId() {
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                parse("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"markdown\",\"content\":\"x\"}}")
                        .kind());
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                parse("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"diagram\",\"planId\":\"d\"}}")
                        .kind());
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                parse("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"file\",\"planId\":\"f\"}}")
                        .kind());
        assertEquals(
                AcpJson.UpdateKind.OTHER,
                parse("{\"sessionUpdate\":\"plan_removed\"}").kind());
        AcpJson.Update old =
                parse("{\"sessionUpdate\":\"plan\",\"entries\":[{\"content\":\"A\",\"status\":\"pending\"}]}");
        assertEquals(AcpJson.UpdateKind.PLAN, old.kind());
        assertEquals(null, old.planId());
    }

    @Test
    void aVeryLongPlanIsCut() {
        String big = "x".repeat(AcpJson.MAX_PLAN_TEXT + 500);
        AcpJson.Update u = parse("{\"sessionUpdate\":\"plan_update\",\"plan\":{\"type\":\"markdown\",\"planId\":\"p\","
                + "\"content\":\"" + big + "\"}}");
        assertTrue(u.text().length() < big.length());
        assertTrue(u.text().endsWith("…"));
    }

    @Test
    void aPlanRequestThatCarriesItsPlanAsInputShowsThatPlan() throws Exception {
        // Codex asks to implement the plan it wrote with a switch_mode request whose plan is only in rawInput.
        JsonNode params = M.readTree("{\"sessionId\":\"s\",\"toolCall\":{\"toolCallId\":\"plan-review:p1\","
                + "\"title\":\"Implement this plan?\",\"kind\":\"switch_mode\",\"status\":\"pending\","
                + "\"rawInput\":{\"plan\":\"1. Read\\n2. Fix\\n\"}},\"options\":["
                + "{\"optionId\":\"implement_plan\",\"name\":\"Yes, implement this plan\",\"kind\":\"allow_once\"},"
                + "{\"optionId\":\"revise_plan\",\"name\":\"No\",\"kind\":\"reject_once\"}]}");
        AcpJson.PermissionRequest request = AcpJson.parsePermissionRequest(params);
        AcpJson.ToolCall call = request.toolCall();
        assertTrue(call != null);
        assertEquals("1. Read\n2. Fix\n", call.output(), "before: empty, so its card showed only the title");

        // Any other call's input stays out of its output.
        JsonNode edit = M.readTree("{\"toolCallId\":\"e\",\"kind\":\"edit\",\"rawInput\":{\"plan\":\"x\"}}");
        AcpJson.ToolCall other = AcpJson.toolCall(edit);
        assertTrue(other != null);
        assertEquals("", other.output());
    }
}
