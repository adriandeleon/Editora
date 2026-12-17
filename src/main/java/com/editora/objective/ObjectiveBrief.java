package com.editora.objective;

import java.util.function.UnaryOperator;

/**
 * The objective as its agent is told it: the outcome, the constraints and the criteria, in a short Markdown block that
 * goes with the next prompt and again after a compaction. It says that the developer marks the criteria: the agent is
 * asked to say how it checked each, not to mark them. It says how much the agent may do alone ({@link
 * ObjectivePolicy.Autonomy}). Pure.
 */
public final class ObjectiveBrief {

    private ObjectiveBrief() {}

    /** The brief for {@code objective}, its texts through {@code redact}. */
    public static String of(Objective objective, UnaryOperator<String> redact) {
        StringBuilder sb = new StringBuilder();
        sb.append("## Objective (revision ").append(objective.revision()).append(")\n\n");
        sb.append("Outcome: ").append(redact.apply(objective.outcome())).append('\n');
        if (!objective.constraints().isEmpty()) {
            sb.append("\nConstraints: ")
                    .append(redact.apply(objective.constraints()))
                    .append('\n');
        }
        if (!objective.criteria().isEmpty()) {
            sb.append("\nAcceptance criteria (the developer marks them):\n");
            for (Criterion c : objective.criteria()) {
                sb.append("- [")
                        .append(c.met() ? 'x' : ' ')
                        .append("] ")
                        .append(c.id())
                        .append(": ")
                        .append(redact.apply(c.text()))
                        .append('\n');
            }
        }
        sb.append('\n').append(autonomy(objective.policy().autonomy())).append('\n');
        sb.append("\nWork toward this outcome. When you finish, say for each criterion whether you believe it is met")
                .append(" and how you checked it (the command you ran and what it showed). Do not claim a check you")
                .append(" did not run.\n");
        return sb.toString();
    }

    /** What {@code autonomy} lets the agent do, as the brief says it. */
    static String autonomy(ObjectivePolicy.Autonomy autonomy) {
        return switch (autonomy) {
            case PLAN_ONLY ->
                "Autonomy: plan only. Investigate and write a plan; do not edit files or run anything that changes"
                        + " them. The session stays in Plan mode: asking to leave it is answered no.";
            case COLLABORATIVE ->
                "Autonomy: collaborative. Present your plan and wait for the developer's approval before you edit, and"
                        + " ask before any major decision.";
            case AUTONOMOUS ->
                "Autonomy: autonomous. Work within the permissions you have; ask only when a permission asks you to.";
        };
    }
}
