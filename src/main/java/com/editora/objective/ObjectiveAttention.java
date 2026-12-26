package com.editora.objective;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What of the objectives needs the developer first (O7, Mission Control; docs/design/ade/objectives.md): each one's
 * {@link Group}, the order the list shows them in, what a search matches, the counts its heading says, and the
 * notifications a change of the objectives is worth. Counts only, never a percentage: an objective's progress is the
 * steps and criteria it can show done. Pure.
 */
public final class ObjectiveAttention {

    private ObjectiveAttention() {}

    /** Where an objective is listed, most pressing first. */
    public enum Group {
        /** A decision waits on the developer, or it was paused (the app quit while it worked): it needs them. */
        NEEDS_YOU,
        /** Its run says it is done: the developer reviews and accepts it, or asks for more. */
        REVIEW,
        /** It works, or is about to. */
        RUNNING,
        /** Completed, failed or cancelled. */
        ENDED
    }

    /** {@code o}'s group. A decision waiting puts it in {@link Group#NEEDS_YOU} whatever its state says. */
    public static Group group(Objective o) {
        if (o.state().terminal()) {
            return Group.ENDED;
        }
        if (!o.holdingDecisions().isEmpty()) {
            return Group.NEEDS_YOU;
        }
        return switch (o.state()) {
            case WAITING_FOR_DECISION, PAUSED, DRAFT -> Group.NEEDS_YOU; // a draft waits for them to start it (C2)
            case PLANNING -> Objective.Reasons.ASKED.equals(o.stateReason()) ? Group.NEEDS_YOU : Group.RUNNING;
            case REVIEW_READY, INTEGRATING -> Group.REVIEW;
            // Verifying on stale evidence waits for a test run someone starts; one that runs is work going on (C2).
            case VERIFYING -> Objective.Reasons.STALE.equals(o.stateReason()) ? Group.REVIEW : Group.RUNNING;
            default -> Group.RUNNING;
        };
    }

    /** {@code objectives} as Mission Control lists them: by group, then the latest changed first, then by id. */
    public static List<Objective> sorted(Collection<Objective> objectives) {
        List<Objective> out = new ArrayList<>(objectives);
        out.sort(Comparator.comparing(ObjectiveAttention::group)
                .thenComparing(Comparator.comparingLong(Objective::updatedAt).reversed())
                .thenComparing(Objective::id));
        return out;
    }

    /** One decision the developer can answer, with the objective it is of (C6). */
    public record Waiting(Objective objective, Decision decision) {

        /** What tells it from every other: a decision's id is its objective's own. */
        public String key() {
            return objective.id() + "/" + decision.id();
        }
    }

    /**
     * Every decision of {@code objectives} that something waits for (C6, Mission Control's inbox): the pending first,
     * the one whose time limit passes soonest on top, then the longest asked; then the expired; then those kept
     * blocked. One the agent went on without is not among them, nor any of an objective that has ended.
     */
    public static List<Waiting> inbox(Collection<Objective> objectives) {
        List<Waiting> out = new ArrayList<>();
        for (Objective o : objectives) {
            if (!o.state().terminal()) {
                o.holdingDecisions().forEach(d -> out.add(new Waiting(o, d)));
            }
        }
        out.sort(Comparator.<Waiting>comparingInt(w -> switch (w.decision().status()) {
                    case PENDING -> 0;
                    case EXPIRED -> 1;
                    default -> 2;
                })
                .thenComparingLong(w -> w.decision().expiresAt() == 0
                        ? Long.MAX_VALUE
                        : w.decision().expiresAt())
                .thenComparingLong(w -> w.decision().askedAt())
                .thenComparing(Waiting::key));
        return out;
    }

    /** How many objectives each group has, every group present (zero when it has none). */
    public static Map<Group, Integer> counts(Collection<Objective> objectives) {
        Map<Group, Integer> out = new EnumMap<>(Group.class);
        for (Group g : Group.values()) {
            out.put(g, 0);
        }
        for (Objective o : objectives) {
            out.merge(group(o), 1, Integer::sum);
        }
        return out;
    }

    /**
     * Whether {@code o} matches {@code query}: each of its words, case ignored, is in its outcome, its id, a
     * criterion's text, the question of a decision it waits for (C6), or one of {@code also} (its project's name, its run's branch). A blank query matches all.
     */
    public static boolean matches(Objective o, String query, String... also) {
        String q = query.strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return true;
        }
        StringBuilder text = new StringBuilder(o.outcome()).append('\n').append(o.id());
        for (Criterion c : o.criteria()) {
            text.append('\n').append(c.text());
        }
        for (Decision d : o.holdingDecisions()) {
            text.append('\n').append(d.question());
        }
        for (String a : also) {
            text.append('\n').append(a);
        }
        String hay = text.toString().toLowerCase(Locale.ROOT);
        for (String word : q.split("\\s+")) {
            if (!hay.contains(word)) {
                return false;
            }
        }
        return true;
    }

    /** What a notification tells: a decision asked, or an objective ready for review. */
    public enum NoticeKind {
        DECISION,
        REVIEW
    }

    /**
     * A notification worth posting.
     *
     * @param key what makes it the same notification as one posted before: the objective and the decision, or the
     *     objective and the change that made it ready for review
     * @param decisionId the decision it tells of; empty for {@link NoticeKind#REVIEW}
     * @param runId the run that asked, or the objective's lead run
     */
    public record Notice(NoticeKind kind, String objectiveId, String key, String decisionId, String runId) {}

    /**
     * The notifications going from {@code before} to {@code after} is worth: a decision that waits now and did not
     * then, and an objective ready for review now that was not then. Each at most once: none whose key is in
     * {@code told}, to which the keys returned are added. An objective {@code before} does not list (it is new to this
     * window, as after a restart) tells nothing: what it waits for was told when it began to.
     */
    public static List<Notice> notices(List<Objective> before, List<Objective> after, Set<String> told) {
        Map<String, Objective> was = new HashMap<>();
        for (Objective o : before) {
            was.put(o.id(), o);
        }
        List<Notice> out = new ArrayList<>();
        for (Objective o : after) {
            Objective then = was.get(o.id());
            if (then == null || o.state().terminal()) {
                continue;
            }
            Set<String> waited = new HashSet<>();
            for (Decision d : then.pendingDecisions()) {
                waited.add(d.id());
            }
            for (Decision d : o.pendingDecisions()) {
                String key = o.id() + "/decision/" + d.id() + "/" + d.askedAt(); // asked again once expired: told again
                if (!waited.contains(d.id()) && told.add(key)) {
                    out.add(new Notice(NoticeKind.DECISION, o.id(), key, d.id(), d.runId()));
                }
            }
            if (o.state() == ObjectiveState.REVIEW_READY && then.state() != ObjectiveState.REVIEW_READY) {
                String key = o.id() + "/review/" + o.seq();
                if (told.add(key)) {
                    out.add(new Notice(NoticeKind.REVIEW, o.id(), key, "", leadRun(o)));
                }
            }
        }
        return out;
    }

    /**
     * The run that leads {@code o}: its newest run that is no role, or empty when it has none. Where the developer is
     * sent and a revision goes: a role's run is newer than the lead's once one is added (O10), but a tester or a held
     * reviewer is not who answers for the objective.
     */
    public static String leadRun(Objective o) {
        List<String> runs = o.runIds();
        for (int i = runs.size() - 1; i >= 0; i--) {
            if (o.role(runs.get(i)).isEmpty()) {
                return runs.get(i);
            }
        }
        return "";
    }
}
