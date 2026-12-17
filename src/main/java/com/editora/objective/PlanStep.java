package com.editora.objective;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * One step of an objective's plan (O6, docs/design/ade/objectives.md): an id that stays while its text is reworded, the
 * status its agent gives it, and what it depends on and checks.
 *
 * @param id {@code s1}, {@code s2}, …: given once, never reused, kept across rewordings
 * @param text what the step does, in its agent's words, on one line, at most {@link #MAX_TEXT} characters
 * @param status what its agent says of it; a step that names a check is done only when that check is met ({@link
 *     Plan#verified})
 * @param priority {@code high}, {@code medium}, {@code low}, or empty when none was given
 * @param dependsOn the ids of the steps it waits for, as the agent's {@code objective_plan} gave them; empty for none
 * @param criterion the id of the criterion that checks it, as {@code objective_plan} gave it; empty for none
 * @param dropped whether the plan no longer has it: kept so its id is never given to another step and history can
 *     name it
 * @param changedAt when its text or status last changed (epoch ms)
 */
public record PlanStep(
        String id,
        String text,
        Status status,
        String priority,
        List<String> dependsOn,
        String criterion,
        boolean dropped,
        long changedAt) {

    /** The longest step text kept; a longer one is cut there. */
    public static final int MAX_TEXT = 300;

    /** What its agent says of a step. */
    public enum Status {
        /** Not started. */
        PENDING,
        /** Being done now. */
        IN_PROGRESS,
        /** Done, by its agent's word. */
        DONE;

        /** {@code name} as a status: an ACP plan entry's ({@code in_progress}, {@code completed}) or ours. */
        public static Status parse(@Nullable String name) {
            if (name == null) {
                return PENDING;
            }
            return switch (name.strip().toLowerCase(Locale.ROOT).replace('-', '_')) {
                case "in_progress", "active", "doing" -> IN_PROGRESS;
                case "completed", "done", "complete" -> DONE;
                default -> PENDING;
            };
        }
    }

    public PlanStep {
        Objects.requireNonNull(status, "status");
        text = oneLine(text);
        priority = switch (priority.strip().toLowerCase(Locale.ROOT)) {
            case "high", "medium", "low" -> priority.strip().toLowerCase(Locale.ROOT);
            default -> "";
        };
        dependsOn = List.copyOf(dependsOn);
        criterion = criterion.strip();
    }

    /** {@code s} on one line, white space folded, cut at {@link #MAX_TEXT}. */
    static String oneLine(String s) {
        String folded = s.strip().replaceAll("\\s+", " ");
        return folded.length() <= MAX_TEXT
                ? folded
                : folded.substring(0, MAX_TEXT).stripTrailing();
    }

    PlanStep with(String newText, Status newStatus, String newPriority, List<String> deps, String crit, long now) {
        String t = oneLine(newText);
        boolean moved = !t.equals(text) || newStatus != status || dropped;
        return new PlanStep(id, t, newStatus, newPriority, deps, crit, false, moved ? now : changedAt);
    }

    PlanStep drop() {
        return dropped ? this : new PlanStep(id, text, status, priority, List.of(), criterion, true, changedAt);
    }

    PlanStep withoutCriterion() {
        return new PlanStep(id, text, status, priority, dependsOn, "", dropped, changedAt);
    }

    PlanStep withDependsOn(List<String> deps) {
        return new PlanStep(id, text, status, priority, deps, criterion, dropped, changedAt);
    }
}
