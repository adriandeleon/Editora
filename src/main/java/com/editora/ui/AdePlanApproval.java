package com.editora.ui;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

/**
 * How an ACP agent asks for its plan to be approved, and what the ADE's plan actions map to (docs/ade-transcript.md,
 * "Plan actions"). ACP has no plan-approval message of its own; agents use one of two things it does have:
 *
 * <ul>
 *   <li><b>A permission request</b> whose tool call is a {@code switch_mode} (Claude Code's {@code ExitPlanMode}: "Ready
 *       to code?", with "Yes, and auto-accept edits", "Yes, and manually approve edits" and "No, keep planning"). The
 *       agent waits, mid-turn, for the answer. {@link Asked}.
 *   <li><b>A plan mode</b> among the session's modes. The turn ends with the plan written, and the agent stays in that
 *       mode until the client switches it ({@code session/set_mode}). {@link InPlanMode}.
 * </ul>
 *
 * An agent with neither never has a plan waiting: its plan shows live, and the wrap-up card follows. Pure.
 */
final class AdePlanApproval {

    private AdePlanApproval() {}

    /** A plan that waits for the user. */
    sealed interface Waiting permits Asked, InPlanMode {}

    /** The agent asks in permission request {@code id} of the chat's model; the plan is {@link #planText}. */
    record Asked(long id, AcpJson.PermissionRequest request) implements Waiting {}

    /**
     * The turn ended in plan mode {@code planMode}, as the chat's model keeps it ({@link TranscriptEvent.PlanWait}
     * {@code id}); {@code implement} is the mode Implement and Approve only switch to, null when the agent offers none
     * that is safe to pick; {@code text} is the plan the agent wrote ("" for none).
     */
    record InPlanMode(long id, AcpJson.ModeInfo planMode, AcpJson.@Nullable ModeInfo implement, String text)
            implements Waiting {
        /** The plan that waits as {@code event} says. */
        static InPlanMode of(TranscriptEvent.PlanWait event) {
            return new InPlanMode(event.id(), event.planMode(), event.implement(), event.text());
        }
    }

    /** The id the chat's model knows the waiting plan by: its request's, or its plan wait's. */
    static long idOf(Waiting waiting) {
        return switch (waiting) {
            case Asked a -> a.id();
            case InPlanMode p -> p.id();
        };
    }

    /** The plan's text, as its card and the Plan pane show it: the request's, or the agent's last reply. */
    static String textOf(Waiting waiting) {
        return switch (waiting) {
            case Asked a -> planText(a.request());
            case InPlanMode p -> p.text();
        };
    }

    /** What answering a plan request with {@code option} does to the plan: its allows approve it, the rest reject. */
    static TranscriptEvent.PlanOutcome outcomeOf(AcpJson.PermissionOption option) {
        return option.kind().startsWith("allow")
                ? TranscriptEvent.PlanOutcome.IMPLEMENT
                : TranscriptEvent.PlanOutcome.REJECT;
    }

    /** "plan", "planning", "Plan mode" — a word of its own, so "explain" is no plan mode. */
    private static final Pattern PLAN_WORD = Pattern.compile("(^|[^a-z])plan(ning)?([^a-z]|$)");

    /** Modes Implement never picks by itself: they would let the agent act without asking. */
    private static final Pattern UNASKED = Pattern.compile("bypass|yolo|danger|full|auto|trust");

    /** Modes Implement prefers, best first: the ones that edit but keep asking as the user set up. */
    private static final List<String> PREFERRED = List.of("default", "code", "edit", "agent", "build", "write", "act");

    /** Whether {@code request} asks to leave plan mode: its tool call switches mode, and it can be allowed. */
    static boolean isPlanRequest(AcpJson.PermissionRequest request) {
        AcpJson.ToolCall call = request.toolCall();
        return call != null && "switch_mode".equals(call.kind()) && approveOption(request.options()) != null;
    }

    /**
     * The answer Implement and Approve only give: the first {@code allow_once} (Claude Code: "Yes, and manually
     * approve edits", so edits still ask as they did), else the first {@code allow_always}; null when none allows.
     */
    static AcpJson.@Nullable PermissionOption approveOption(List<AcpJson.PermissionOption> options) {
        AcpJson.PermissionOption once = AgentPermissionCard.optionOf(options, "allow_once");
        return once != null ? once : AgentPermissionCard.optionOf(options, "allow_always");
    }

    /** The answer Reject gives: {@code reject_once} ("No, keep planning"), else {@code reject_always}. */
    static AcpJson.@Nullable PermissionOption rejectOption(List<AcpJson.PermissionOption> options) {
        AcpJson.PermissionOption once = AgentPermissionCard.optionOf(options, "reject_once");
        return once != null ? once : AgentPermissionCard.optionOf(options, "reject_always");
    }

    /** The plan a request carries: its tool call's text (Claude Code sends the plan as Markdown), else its title. */
    static String planText(AcpJson.PermissionRequest request) {
        AcpJson.ToolCall call = request.toolCall();
        String text = call == null ? "" : call.output().strip();
        return text.isEmpty() ? request.title() : text;
    }

    /** Whether {@code mode} is a plan mode, by its id or its name. */
    static boolean isPlanMode(AcpJson.ModeInfo mode) {
        return PLAN_WORD.matcher(mode.id().toLowerCase(Locale.ROOT)).find()
                || PLAN_WORD.matcher(mode.name().toLowerCase(Locale.ROOT)).find();
    }

    /** The mode the agent is in, when it is a plan mode; null otherwise (none, unknown, or not a plan mode). */
    static AcpJson.@Nullable ModeInfo planMode(List<AcpJson.ModeInfo> modes, @Nullable String currentId) {
        if (currentId == null) {
            return null;
        }
        for (AcpJson.ModeInfo m : modes) {
            if (m.id().equals(currentId)) {
                return isPlanMode(m) ? m : null;
            }
        }
        return null;
    }

    /**
     * The mode to implement a plan in: the first of {@link #PREFERRED} the agent offers, else its first mode that is
     * neither a plan mode nor one that acts without asking. Null when there is none.
     */
    static AcpJson.@Nullable ModeInfo implementMode(List<AcpJson.ModeInfo> modes) {
        for (String wanted : PREFERRED) {
            for (AcpJson.ModeInfo m : modes) {
                if (m.id().toLowerCase(Locale.ROOT).equals(wanted) && !isPlanMode(m)) {
                    return m;
                }
            }
        }
        for (AcpJson.ModeInfo m : modes) {
            String id = m.id().toLowerCase(Locale.ROOT);
            if (!isPlanMode(m) && !UNASKED.matcher(id).find() && !"ask".equals(id)) {
                return m;
            }
        }
        return null;
    }
}
