package com.editora.objective;

import java.util.function.UnaryOperator;

/**
 * The objective as its agent is told it: the outcome, the constraints and the criteria, in a short Markdown block that
 * goes with the next prompt and again after a compaction. It says that the developer marks the criteria: the agent is
 * asked to say how it checked each, not to mark them. Pure.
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
        sb.append("\nWork toward this outcome. When you finish, say for each criterion whether you believe it is met")
                .append(" and how you checked it (the command you ran and what it showed). Do not claim a check you")
                .append(" did not run.\n");
        return sb.toString();
    }
}
