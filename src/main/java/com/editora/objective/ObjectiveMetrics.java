package com.editora.objective;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * What one objective cost the developer and its agents (C14, blueprint §16), read from its own event log and budget on
 * this computer: nothing is sent anywhere. Each is a count or a time the log shows, never a score:
 *
 * <ul>
 *   <li><b>Decisions</b>: how many decisions its agents put to the developer ({@link ObjectiveEvent.Kind#DECISION_ASKED}).
 *   <li><b>Prompts</b>: how many times a run stopped to wait on the developer for a permission, a question or a plan
 *       (a {@link ObjectiveEvent.Kind#STATE} into {@link ObjectiveState#WAITING_FOR_DECISION} for {@link
 *       Objective.Reasons#ASKED}). Decisions and prompts together are its interruptions.
 *   <li><b>First review</b>: from its start (made, or a draft started) to the first time it was ready for review.
 *   <li><b>In review</b>: how long it was ready for review, every time added up, until now when it still is.
 *   <li><b>Revisions</b>: how many review groups the developer sent back ({@link GroupReview.Status#REVISION}).
 *   <li><b>Criteria met the first time</b>: of its criteria judged met or not met, how many were met when first judged
 *       (a stale mark is not a judgement).
 *   <li><b>Spent</b>: its budget's turns, worked time and cost, limited or not.
 * </ul>
 *
 * The blueprint's other measures are not here: recovery and escaped regressions are not in the log, and a regression
 * found later is not tied back to the objective that let it through.
 *
 * @param decisions decisions asked
 * @param prompts times a run waited on a permission, a question or a plan
 * @param firstReviewMs from its start to its first review (ms); -1 when it never was ready for review
 * @param reviewMs how long it was ready for review (ms); -1 when it never was
 * @param revisions review groups sent back
 * @param judged criteria judged met or not met at least once
 * @param metFirstTime of those, met when first judged
 * @param turns turns its runs took
 * @param workedMs how long its runs worked (ms)
 * @param cost what its runs cost, as the agents report it
 */
public record ObjectiveMetrics(
        int decisions,
        int prompts,
        long firstReviewMs,
        long reviewMs,
        int revisions,
        int judged,
        int metFirstTime,
        int turns,
        long workedMs,
        double cost) {

    /** Nothing measured. */
    public static final ObjectiveMetrics NONE = new ObjectiveMetrics(0, 0, -1, -1, 0, 0, 0, 0, 0, 0);

    /** Interruptions: decisions and prompts. */
    public int interruptions() {
        return decisions + prompts;
    }

    /** Whether it was ever ready for review. */
    public boolean reviewed() {
        return firstReviewMs >= 0;
    }

    /** {@code o}'s metrics from {@code events}, its log oldest first; {@code now} closes a review still open. Pure. */
    public static ObjectiveMetrics of(Objective o, List<ObjectiveEvent> events, long now) {
        int decisions = 0;
        int prompts = 0;
        int revisions = 0;
        long start = -1;
        long firstReview = -1;
        long inReview = 0;
        long reviewSince = -1;
        boolean everReview = false;
        Map<String, Boolean> firstJudged = new LinkedHashMap<>();
        for (ObjectiveEvent e : events) {
            switch (e.kind()) {
                case CREATED -> {
                    if (start < 0) {
                        start = e.at();
                    }
                }
                case STARTED -> start = e.at(); // a draft's time to review counts from its start, not its making
                case DECISION_ASKED -> decisions++;
                case STATE -> {
                    if (e.to() == ObjectiveState.WAITING_FOR_DECISION && Objective.Reasons.ASKED.equals(e.detail())) {
                        prompts++;
                    }
                    if (e.from() == ObjectiveState.REVIEW_READY && reviewSince >= 0) {
                        inReview += Math.max(0, e.at() - reviewSince);
                        reviewSince = -1;
                    }
                    if (e.to() == ObjectiveState.REVIEW_READY) {
                        everReview = true;
                        if (reviewSince < 0) {
                            reviewSince = e.at();
                        }
                        if (firstReview < 0 && start >= 0) {
                            firstReview = Math.max(0, e.at() - start);
                        }
                    }
                }
                case REVIEW -> {
                    if (e.detail()
                            .endsWith("=" + GroupReview.Status.REVISION.name().toLowerCase(java.util.Locale.ROOT))) {
                        revisions++;
                    }
                }
                case CRITERION -> {
                    int eq = e.detail().lastIndexOf('=');
                    if (eq > 0) {
                        String id = e.detail().substring(0, eq);
                        Criterion.Status s = Criterion.Status.parse(e.detail().substring(eq + 1));
                        if ((s == Criterion.Status.MET || s == Criterion.Status.NOT_MET)
                                && !firstJudged.containsKey(id)) {
                            firstJudged.put(id, s == Criterion.Status.MET);
                        }
                    }
                }
                default -> {}
            }
        }
        if (reviewSince >= 0 && o.state() == ObjectiveState.REVIEW_READY) {
            inReview += Math.max(0, now - reviewSince);
        }
        int met = 0;
        for (boolean b : firstJudged.values()) {
            if (b) {
                met++;
            }
        }
        Budget b = o.budget();
        return new ObjectiveMetrics(
                decisions,
                prompts,
                firstReview,
                everReview ? inReview : -1,
                revisions,
                firstJudged.size(),
                met,
                b.turns(),
                b.workedMs(),
                b.cost());
    }

    /**
     * The usual of what the store's ended objectives measured (C14): each metric's median over those that have it, so
     * one long objective does not move it far. A baseline, not a target: nothing is called good or bad.
     *
     * @param objectives how many ended objectives it is taken from
     * @param interruptions median interruptions
     * @param firstReviewMs median time to first review (ms); -1 when none was ever ready for review
     * @param reviewMs median time in review (ms); -1 when none was ever ready for review
     * @param revisions median revisions asked
     * @param judged criteria judged met or not met, over every ended objective
     * @param metFirstTime of those, met when first judged
     * @param turns median turns
     * @param workedMs median worked time (ms)
     * @param cost median cost
     */
    public record Baseline(
            int objectives,
            double interruptions,
            long firstReviewMs,
            long reviewMs,
            double revisions,
            int judged,
            int metFirstTime,
            double turns,
            long workedMs,
            double cost) {

        /** No ended objective to take it from. */
        public static final Baseline NONE = new Baseline(0, 0, -1, -1, 0, 0, 0, 0, 0, 0);

        /** The baseline of {@code ended}: the metrics of the objectives that ended. Pure. */
        public static Baseline of(Collection<ObjectiveMetrics> ended) {
            if (ended.isEmpty()) {
                return NONE;
            }
            List<ObjectiveMetrics> reviewed = new ArrayList<>();
            int judged = 0;
            int met = 0;
            for (ObjectiveMetrics m : ended) {
                if (m.reviewed()) {
                    reviewed.add(m);
                }
                judged += m.judged();
                met += m.metFirstTime();
            }
            return new Baseline(
                    ended.size(),
                    median(ended, ObjectiveMetrics::interruptions),
                    reviewed.isEmpty() ? -1 : Math.round(median(reviewed, m -> m.firstReviewMs())),
                    reviewed.isEmpty() ? -1 : Math.round(median(reviewed, m -> m.reviewMs())),
                    median(ended, ObjectiveMetrics::revisions),
                    judged,
                    met,
                    median(ended, ObjectiveMetrics::turns),
                    Math.round(median(ended, m -> m.workedMs())),
                    median(ended, ObjectiveMetrics::cost));
        }

        /** The median of {@code f} over {@code all}, which is not empty: the middle one, or the two middle ones' mean. */
        static double median(Collection<ObjectiveMetrics> all, ToDoubleFunction<ObjectiveMetrics> f) {
            double[] v = all.stream().mapToDouble(f).sorted().toArray();
            int n = v.length;
            return n % 2 == 1 ? v[n / 2] : (v[n / 2 - 1] + v[n / 2]) / 2;
        }
    }
}
