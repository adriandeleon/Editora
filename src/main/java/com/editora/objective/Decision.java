package com.editora.objective;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * A decision an objective's agent put to the developer (docs/design/ade/objectives.md, O3): the question, what the
 * agent knows, the options with their trade-offs, the one it recommends and the risk, and the developer's answer. It is
 * the objective's own, kept in the index with it, so a pending one survives a restart; nothing but the developer
 * answers it, and no time limit does. A tool permission is never one: the agent's permission requests stay on their
 * own cards.
 *
 * @param id {@code d1}, {@code d2}, … in the order asked, unique within the objective
 * @param runId the chat that asked: the answer goes to it, and to no other
 * @param question what is to be decided
 * @param context what the agent knows that bears on it; empty for none
 * @param options the alternatives, in the agent's order; none for an open question
 * @param recommended the index in {@code options} of the agent's recommendation; -1 for none
 * @param risk what could go wrong, in the agent's words; empty for none
 * @param status pending, or how the developer answered
 * @param answer the option chosen, the developer's own answer or reason; empty for none
 * @param askedAt when the agent asked (epoch ms)
 * @param answeredAt when the developer answered (epoch ms); 0 while pending
 */
public record Decision(
        String id,
        String runId,
        String question,
        String context,
        List<Option> options,
        int recommended,
        String risk,
        Status status,
        String answer,
        long askedAt,
        long answeredAt) {

    /** One alternative: a short label and its trade-offs. */
    public record Option(String label, String tradeoffs) {
        public Option {
            label = label.strip();
            tradeoffs = tradeoffs.strip();
        }
    }

    /** What the agent asks: everything but the id, the status and the answer. */
    public record Ask(
            String runId, String question, String context, List<Option> options, int recommended, String risk) {
        public Ask {
            question = question.strip();
            context = context.strip();
            options = List.copyOf(options);
            risk = risk.strip();
            if (recommended < -1 || recommended >= options.size()) {
                recommended = -1;
            }
        }
    }

    /** Where a decision is. Only {@link #PENDING} holds the objective. */
    public enum Status {
        /** Asked, not answered. */
        PENDING,
        /** The developer chose one of the options ({@code answer} is its label). */
        CHOSEN,
        /** The developer refused every option ({@code answer}: why, or empty). */
        REJECTED,
        /** The developer answered in their own words. */
        ANSWERED,
        /** The developer set it aside for now; it can be answered later. */
        DEFERRED;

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
                Status.PENDING,
                "",
                at,
                0);
    }

    /** Whether it waits on the developer. */
    public boolean pending() {
        return status == Status.PENDING;
    }

    /** Whether the developer may still answer it: pending, or set aside. */
    public boolean open() {
        return status == Status.PENDING || status == Status.DEFERRED;
    }

    /** The recommended option, or null. */
    public @Nullable Option recommendation() {
        return recommended < 0 ? null : options.get(recommended);
    }

    Decision answered(Status value, String text, long at) {
        return new Decision(id, runId, question, context, options, recommended, risk, value, text, askedAt, at);
    }

    /** Whether {@code ask} is this decision asked again: the same chat and question, while this one is open. */
    boolean sameAs(Ask ask) {
        return open() && runId.equals(ask.runId()) && question.equals(ask.question());
    }
}
