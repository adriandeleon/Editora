package com.editora.objective;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * A decision an objective's agent put to the developer (docs/design/ade/objectives.md, O3): the question, what the
 * agent knows, the options with their trade-offs, the one it recommends and the risk, and the developer's answer. It is
 * the objective's own, kept in the index with it, so a pending one survives a restart; nothing but the developer
 * answers it: a time limit that passes ({@link Status#EXPIRED}) approves nothing. A tool permission is never one: the
 * agent's permission requests stay on their own cards.
 *
 * @param id {@code d1}, {@code d2}, … in the order asked, unique within the objective
 * @param runId the chat that asked: the answer goes to it, and to no other
 * @param question what is to be decided
 * @param context what the agent knows that bears on it; empty for none
 * @param options the alternatives, in the agent's order; none for an open question
 * @param recommended the index in {@code options} of the agent's recommendation; -1 for none
 * @param risk what could go wrong, in the agent's words; empty for none
 * @param affects the components it touches, in the agent's words; none when not said (C6)
 * @param blocks the ids of the plan's steps that wait for it; none when the whole objective does (C6)
 * @param expiresAt when its time limit passes (epoch ms); 0 for none (C6)
 * @param status pending, or how the developer answered
 * @param answer the option chosen, the developer's own answer or reason; empty for none
 * @param askedAt when the agent asked (epoch ms)
 * @param answeredAt when the developer answered (epoch ms); 0 while pending
 * @param adr the file it was written to as an architecture decision record, under the folder its run works in; empty
 *     for none (C6)
 */
public record Decision(
        String id,
        String runId,
        String question,
        String context,
        List<Option> options,
        int recommended,
        String risk,
        List<String> affects,
        List<String> blocks,
        long expiresAt,
        Status status,
        String answer,
        long askedAt,
        long answeredAt,
        String adr) {

    /** One alternative: a short label and its trade-offs. */
    public record Option(String label, String tradeoffs) {
        public Option {
            label = label.strip();
            tradeoffs = tradeoffs.strip();
        }
    }

    /**
     * What the agent asks: everything but the id, the status and the answer.
     *
     * @param limitMs how long the developer has, from when it is asked (C6); 0 for no limit
     */
    public record Ask(
            String runId,
            String question,
            String context,
            List<Option> options,
            int recommended,
            String risk,
            List<String> affects,
            List<String> blocks,
            long limitMs) {

        /** One that holds the whole objective, with no time limit. */
        public Ask(String runId, String question, String context, List<Option> options, int recommended, String risk) {
            this(runId, question, context, options, recommended, risk, List.of(), List.of(), 0);
        }

        public Ask {
            affects = named(affects);
            blocks = named(blocks);
            limitMs = Math.max(0, limitMs);
            question = question.strip();
            context = context.strip();
            options = List.copyOf(options);
            risk = risk.strip();
            if (recommended < -1 || recommended >= options.size()) {
                recommended = -1;
            }
        }
    }

    /** {@code names} stripped, the blank ones and the repeated ones left out. */
    private static List<String> named(List<String> names) {
        return names.stream()
                .map(String::strip)
                .filter(n -> !n.isEmpty())
                .distinct()
                .toList();
    }

    /** Where a decision is. {@link Decision#holds} says which of them hold the objective, or the steps it blocks. */
    public enum Status {
        /** Asked, not answered. */
        PENDING,
        /** The developer chose one of the options ({@code answer} is its label). */
        CHOSEN,
        /** The developer refused every option ({@code answer}: why, or empty). */
        REJECTED,
        /** The developer answered in their own words. */
        ANSWERED,
        /** The developer set it aside for now and let the agent go on without it; it can be answered later. */
        DEFERRED,
        /** The developer set it aside for now and keeps what it blocks blocked until they answer it (C6). */
        HELD,
        /** Its time limit passed with no answer: what it blocks stays blocked, and the developer may still answer (C6). */
        EXPIRED;

        static Status parse(@Nullable String name) {
            if (name != null) {
                try {
                    return valueOf(name.strip().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException unknown) {
                    // a newer build's status: kept open, never read as an answer
                }
            }
            return PENDING;
        }
    }

    public Decision {
        Objects.requireNonNull(status, "status");
        question = question.strip();
        context = context.strip();
        options = List.copyOf(options);
        risk = risk.strip();
        affects = named(affects);
        blocks = named(blocks);
        adr = adr.strip();
        answer = answer.strip();
        if (recommended < -1 || recommended >= options.size()) {
            recommended = -1;
        }
    }

    /** Decision {@code id} as {@code ask} puts it, pending. */
    static Decision asked(String id, Ask ask, long at) {
        return new Decision(
                id,
                ask.runId(),
                ask.question(),
                ask.context(),
                ask.options(),
                ask.recommended(),
                ask.risk(),
                ask.affects(),
                ask.blocks(),
                ask.limitMs() == 0 ? 0 : at + ask.limitMs(),
                Status.PENDING,
                "",
                at,
                0,
                "");
    }

    /** Whether it waits on the developer. */
    public boolean pending() {
        return status == Status.PENDING;
    }

    /** Whether what it blocks waits for its answer: pending, kept blocked, or expired (C6). Never approved by that. */
    public boolean holds() {
        return status == Status.PENDING || status == Status.HELD || status == Status.EXPIRED;
    }

    /** Whether the developer may still answer it: pending, set aside, or expired. */
    public boolean open() {
        return holds() || status == Status.DEFERRED;
    }

    /** Whether the developer decided it: an option, their own words, or a rejection. */
    public boolean decided() {
        return !open();
    }

    /** Whether it waits past its time limit at {@code now}: a decision set aside has no limit any more. */
    public boolean overdue(long now) {
        return status == Status.PENDING && expiresAt > 0 && now >= expiresAt;
    }

    /** The recommended option, or null. */
    public @Nullable Option recommendation() {
        return recommended < 0 ? null : options.get(recommended);
    }

    Decision answered(Status value, String text, long at) {
        return new Decision(
                id,
                runId,
                question,
                context,
                options,
                recommended,
                risk,
                affects,
                blocks,
                expiresAt,
                value,
                text,
                askedAt,
                at,
                adr);
    }

    /** Written as an architecture decision record to {@code file} (C6). */
    Decision withAdr(String file) {
        return new Decision(
                id,
                runId,
                question,
                context,
                options,
                recommended,
                risk,
                affects,
                blocks,
                expiresAt,
                status,
                answer,
                askedAt,
                answeredAt,
                file);
    }

    /** Whether {@code ask} is this decision asked again: the same chat and question, while this one is open. */
    boolean sameAs(Ask ask) {
        return open() && runId.equals(ask.runId()) && question.equals(ask.question());
    }
}
