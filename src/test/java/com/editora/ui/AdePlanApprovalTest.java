package com.editora.ui;

import java.util.List;

import com.editora.agent.AcpJson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How a plan waiting for approval is recognised, and which answer or mode each plan action picks. */
class AdePlanApprovalTest {

    /** Claude Code's ExitPlanMode options, in the order it sends them. */
    static final List<AcpJson.PermissionOption> CLAUDE = List.of(
            new AcpJson.PermissionOption("acceptEdits", "Yes, and auto-accept edits", "allow_always"),
            new AcpJson.PermissionOption("default", "Yes, and manually approve edits", "allow_once"),
            new AcpJson.PermissionOption("plan", "No, keep planning", "reject_once"));

    static AcpJson.PermissionRequest planRequest(List<AcpJson.PermissionOption> options, String plan) {
        return new AcpJson.PermissionRequest(
                "Ready to code?",
                options,
                new AcpJson.ToolCall("exit-plan", "Ready to code?", "switch_mode", "pending", List.of(), plan, null));
    }

    private static AcpJson.ModeInfo mode(String id, String name) {
        return new AcpJson.ModeInfo(id, name, "");
    }

    @Test
    void aSwitchModeRequestThatCanBeAllowedIsAPlanWaiting() {
        assertTrue(AdePlanApproval.isPlanRequest(planRequest(CLAUDE, "1. Fix it")));
        // An edit's request is no plan, nor is a switch_mode with nothing to allow.
        assertFalse(AdePlanApproval.isPlanRequest(new AcpJson.PermissionRequest(
                "Edit",
                CLAUDE,
                new AcpJson.ToolCall("e", "Edit", "edit", "pending", List.of(), "", null))));
        assertFalse(AdePlanApproval.isPlanRequest(new AcpJson.PermissionRequest("Edit", CLAUDE, null)));
        assertFalse(AdePlanApproval.isPlanRequest(planRequest(List.of(CLAUDE.get(2)), "")));
    }

    @Test
    void implementAnswersAllowOnceSoEditsStillAskAndRejectKeepsPlanning() {
        assertEquals("default", AdePlanApproval.approveOption(CLAUDE).optionId());
        assertEquals("plan", AdePlanApproval.rejectOption(CLAUDE).optionId());
        // Only an "always" to allow: that is the answer.
        assertEquals(
                "acceptEdits",
                AdePlanApproval.approveOption(List.of(CLAUDE.get(0))).optionId());
        assertEquals(
                "never",
                AdePlanApproval.rejectOption(
                                List.of(new AcpJson.PermissionOption("never", "No", "reject_always")))
                        .optionId());
        assertNull(AdePlanApproval.rejectOption(List.of(CLAUDE.get(1))));
    }

    @Test
    void thePlanIsTheRequestsTextOrElseItsTitle() {
        assertEquals("1. Fix it", AdePlanApproval.planText(planRequest(CLAUDE, "  1. Fix it\n")));
        assertEquals("Ready to code?", AdePlanApproval.planText(planRequest(CLAUDE, "")));
    }

    @Test
    void aPlanModeIsTheWordPlanNotAWordThatHoldsIt() {
        assertTrue(AdePlanApproval.isPlanMode(mode("plan", "Plan")));
        assertTrue(AdePlanApproval.isPlanMode(mode("architect", "Planning")));
        assertTrue(AdePlanApproval.isPlanMode(mode("plan-mode", "Think first")));
        assertFalse(AdePlanApproval.isPlanMode(mode("explain", "Explain")));
        assertFalse(AdePlanApproval.isPlanMode(mode("planner2", "Code")));
    }

    @Test
    void aTurnEndedInPlanModeWaitsWithTheModeToImplementIn() {
        List<AcpJson.ModeInfo> claude = List.of(
                mode("default", "Default"),
                mode("acceptEdits", "Accept Edits"),
                mode("plan", "Plan Mode"),
                mode("bypassPermissions", "Bypass Permissions"));
        AdePlanApproval.InPlanMode waits = AdePlanApproval.afterTurn(claude, "plan");
        assertNotNull(waits);
        assertEquals("plan", waits.planMode().id());
        assertEquals("default", waits.implement().id(), "the mode that keeps asking, never bypass");
        assertNull(AdePlanApproval.afterTurn(claude, "default"), "not in plan mode: nothing waits");
        assertNull(AdePlanApproval.afterTurn(claude, null));
        assertNull(AdePlanApproval.afterTurn(List.of(), "plan"), "a mode the agent does not list");

        // The Editora Agent: Edit, Ask, Plan.
        assertEquals(
                "edit",
                AdePlanApproval.implementMode(List.of(mode("edit", "Edit"), mode("ask", "Ask"), mode("plan", "Plan")))
                        .id());
        // Nothing preferred: the first that neither plans nor acts unasked.
        assertEquals(
                "careful",
                AdePlanApproval.implementMode(
                                List.of(mode("plan", "Plan"), mode("yolo", "YOLO"), mode("careful", "Careful")))
                        .id());
        assertNull(
                AdePlanApproval.implementMode(List.of(mode("plan", "Plan"), mode("full-auto", "Full auto"))),
                "only modes that act unasked: Implement has nothing safe to pick");
    }
}
