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
 * @param owner the run that does it: a role's id, or empty for the lead (C5)
 * @param mark what the developer did to it that its lead's list must not undo (C5)
 * @param checkpoint the files as the turn that completed it left them; null until then, or with no Git (C5)
 * @param intent what it is for, in a few words several steps may share (C7: review groups its changes by it); empty for
 *     none; at most {@link #MAX_INTENT} characters
 * @param why why it is done this way, as its agent says; empty for none; at most {@link #MAX_WHY} characters (C7)
 * @param files the files it is expected to change ({@link FilePatterns}); empty when not said (C8)
 * @param stage the recipe's stage it belongs to, from 1; 0 when not said (C9)
 */
public record PlanStep(
        String id,
        String text,
        Status status,
        String priority,
        List<String> dependsOn,
        String criterion,
        boolean dropped,
        long changedAt,
        String owner,
        Mark mark,
        @Nullable Checkpoint checkpoint,
        String intent,
        String why,
        List<String> files,
        int stage) {

    /** A step of no stage. */
    public PlanStep(
            String id,
            String text,
            Status status,
            String priority,
            List<String> dependsOn,
            String criterion,
            boolean dropped,
            long changedAt,
            String owner,
            Mark mark,
            @Nullable Checkpoint checkpoint,
            String intent,
            String why,
            List<String> files) {
        this(
                id,
                text,
                status,
                priority,
                dependsOn,
                criterion,
                dropped,
                changedAt,
                owner,
                mark,
                checkpoint,
                intent,
                why,
                files,
                0);
    }

    /** A step that names no files. */
    public PlanStep(
            String id,
            String text,
            Status status,
            String priority,
            List<String> dependsOn,
            String criterion,
            boolean dropped,
            long changedAt,
            String owner,
            Mark mark,
            @Nullable Checkpoint checkpoint,
            String intent,
            String why) {
        this(
                id,
                text,
                status,
                priority,
                dependsOn,
                criterion,
                dropped,
                changedAt,
                owner,
                mark,
                checkpoint,
                intent,
                why,
                List.of());
    }

    /** A step its agent gave no intent and no reason for. */
    public PlanStep(
            String id,
            String text,
            Status status,
            String priority,
            List<String> dependsOn,
            String criterion,
            boolean dropped,
            long changedAt,
            String owner,
            Mark mark,
            @Nullable Checkpoint checkpoint) {
        this(id, text, status, priority, dependsOn, criterion, dropped, changedAt, owner, mark, checkpoint, "", "");
    }

    /** A step of the lead's, as its agent gave it: no mark, no checkpoint. */
    public PlanStep(
            String id,
            String text,
            Status status,
            String priority,
            List<String> dependsOn,
            String criterion,
            boolean dropped,
            long changedAt) {
        this(id, text, status, priority, dependsOn, criterion, dropped, changedAt, "", Mark.NONE, null);
    }

    /** What the developer did to a step, held against its lead's list (C5). */
    public enum Mark {
        /** Nothing. */
        NONE,
        /** Added it: it stays until the lead's plan lists it. */
        ADDED,
        /** Cancelled it: the lead's plan never brings it back. */
        CANCELLED;

        static Mark parse(@Nullable String name) {
            for (Mark m : values()) {
                if (m.name().equals(name)) {
                    return m;
                }
            }
            return NONE;
        }
    }

    /**
     * The files as a turn left them, kept as a Git tree under the turn's own ref (C5).
     *
     * @param runId the chat whose turn it was
     * @param turn the turn's number in that chat
     * @param tree the tree
     */
    public record Checkpoint(String runId, int turn, String tree) {
        public Checkpoint {
            Objects.requireNonNull(runId, "runId");
            Objects.requireNonNull(tree, "tree");
        }
    }

    /** The longest step text kept; a longer one is cut there. */
    public static final int MAX_TEXT = 300;

    /** The longest intent kept; a longer one is cut there. */
    public static final int MAX_INTENT = 60;

    /** The longest reason kept; a longer one is cut there. */
    public static final int MAX_WHY = 500;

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
        Objects.requireNonNull(mark, "mark");
        owner = owner.strip();
        text = oneLine(text);
        priority = switch (priority.strip().toLowerCase(Locale.ROOT)) {
            case "high", "medium", "low" -> priority.strip().toLowerCase(Locale.ROOT);
            default -> "";
        };
        dependsOn = List.copyOf(dependsOn);
        criterion = criterion.strip();
        intent = oneLine(intent, MAX_INTENT);
        why = oneLine(why, MAX_WHY);
        files = FilePatterns.normal(files);
    }

    /** {@code s} on one line, white space folded, cut at {@link #MAX_TEXT}. */
    static String oneLine(String s) {
        return oneLine(s, MAX_TEXT);
    }

    private static String oneLine(String s, int most) {
        String folded = s.strip().replaceAll("\\s+", " ");
        return folded.length() <= most ? folded : folded.substring(0, most).stripTrailing();
    }

    /** As its lead's plan lists it now: a step the developer added is the plan's as any other from here. */
    PlanStep with(
            String newText,
            Status newStatus,
            String newPriority,
            List<String> deps,
            String crit,
            String newOwner,
            String newIntent,
            String newWhy,
            List<String> newFiles,
            int newStage,
            long now) {
        String t = oneLine(newText);
        boolean moved = !t.equals(text) || newStatus != status || dropped;
        return new PlanStep(
                id,
                t,
                newStatus,
                newPriority,
                deps,
                crit,
                false,
                moved ? now : changedAt,
                newOwner,
                Mark.NONE,
                newStatus == Status.DONE ? checkpoint : null,
                newIntent,
                newWhy,
                newFiles,
                newStage);
    }

    PlanStep drop() {
        return dropped
                ? this
                : new PlanStep(
                        id,
                        text,
                        status,
                        priority,
                        List.of(),
                        criterion,
                        true,
                        changedAt,
                        owner,
                        Mark.NONE,
                        checkpoint,
                        intent,
                        why,
                        files,
                        stage);
    }

    /** Cancelled by the developer. */
    PlanStep cancel(long now) {
        return new PlanStep(
                id,
                text,
                status,
                priority,
                List.of(),
                criterion,
                true,
                now,
                owner,
                Mark.CANCELLED,
                checkpoint,
                intent,
                why,
                files,
                stage);
    }

    PlanStep withStatus(Status value, long at) {
        return new PlanStep(
                id,
                text,
                value,
                priority,
                dependsOn,
                criterion,
                dropped,
                at,
                owner,
                mark,
                value == Status.DONE ? checkpoint : null,
                intent,
                why,
                files,
                stage);
    }

    PlanStep withOwner(String runId) {
        return new PlanStep(
                id,
                text,
                status,
                priority,
                dependsOn,
                criterion,
                dropped,
                changedAt,
                runId,
                mark,
                checkpoint,
                intent,
                why,
                files,
                stage);
    }

    PlanStep withCheckpoint(@Nullable Checkpoint value) {
        return new PlanStep(
                id, text, status, priority, dependsOn, criterion, dropped, changedAt, owner, mark, value, intent, why,
                files, stage);
    }

    PlanStep withoutCriterion() {
        return new PlanStep(
                id,
                text,
                status,
                priority,
                dependsOn,
                "",
                dropped,
                changedAt,
                owner,
                mark,
                checkpoint,
                intent,
                why,
                files,
                stage);
    }

    PlanStep withDependsOn(List<String> deps) {
        return new PlanStep(
                id,
                text,
                status,
                priority,
                deps,
                criterion,
                dropped,
                changedAt,
                owner,
                mark,
                checkpoint,
                intent,
                why,
                files,
                stage);
    }

    PlanStep withFiles(List<String> value) {
        return new PlanStep(
                id,
                text,
                status,
                priority,
                dependsOn,
                criterion,
                dropped,
                changedAt,
                owner,
                mark,
                checkpoint,
                intent,
                why,
                value,
                stage);
    }

    PlanStep withStage(int value) {
        return new PlanStep(
                id,
                text,
                status,
                priority,
                dependsOn,
                criterion,
                dropped,
                changedAt,
                owner,
                mark,
                checkpoint,
                intent,
                why,
                files,
                value);
    }
}
