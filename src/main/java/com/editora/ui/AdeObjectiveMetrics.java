package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import com.editora.objective.ObjectiveMetrics;

import static com.editora.i18n.Messages.tr;

/**
 * How an objective's metrics and the store's baseline read (C14; {@link ObjectiveMetrics}): one line each, the parts
 * joined by a middle dot, counts as counts and times in minutes and hours. Never a percentage, never good or bad. Pure
 * but for the catalog's language.
 */
final class AdeObjectiveMetrics {

    private AdeObjectiveMetrics() {}

    /** {@code m} on one line: interruptions, first review, time in review, revisions, criteria, what it spent. */
    static String line(ObjectiveMetrics m) {
        List<String> parts = new ArrayList<>();
        parts.add(tr("ade.metrics.interruptions", m.interruptions(), m.decisions(), m.prompts()));
        if (m.reviewed()) {
            parts.add(tr("ade.metrics.firstReview", duration(m.firstReviewMs())));
            parts.add(tr("ade.metrics.inReview", duration(m.reviewMs())));
        } else {
            parts.add(tr("ade.metrics.noReview"));
        }
        parts.add(tr("ade.metrics.revisions", m.revisions()));
        if (m.judged() > 0) {
            parts.add(tr("ade.metrics.metFirstTime", m.metFirstTime(), m.judged()));
        }
        parts.add(spent(m.turns(), m.workedMs(), m.cost()));
        return String.join(" · ", parts);
    }

    /** The baseline on one line, after how many ended objectives it is taken from; its own words when there is none. */
    static String baseline(ObjectiveMetrics.Baseline b) {
        if (b.objectives() == 0) {
            return tr("ade.metrics.noBaseline");
        }
        List<String> parts = new ArrayList<>();
        parts.add(tr("ade.metrics.interruptionsMedian", b.interruptions()));
        if (b.firstReviewMs() >= 0) {
            parts.add(tr("ade.metrics.firstReview", duration(b.firstReviewMs())));
            parts.add(tr("ade.metrics.inReview", duration(b.reviewMs())));
        }
        parts.add(tr("ade.metrics.revisions", b.revisions()));
        if (b.judged() > 0) {
            parts.add(tr("ade.metrics.metFirstTime", b.metFirstTime(), b.judged()));
        }
        parts.add(spent(b.turns(), b.workedMs(), b.cost()));
        return tr("ade.metrics.baseline", b.objectives(), String.join(" · ", parts));
    }

    private static String spent(double turns, long workedMs, double cost) {
        return cost > 0
                ? tr("ade.metrics.spentCost", turns, duration(workedMs), AdeObjectiveCard.money(cost))
                : tr("ade.metrics.spent", turns, duration(workedMs));
    }

    /**
     * {@code ms} as minutes, hours and minutes, or from a day on days and hours (an objective left in review for days);
     * under a minute as its own words.
     */
    static String duration(long ms) {
        long minutes = Math.max(0, ms) / 60_000;
        if (minutes < 1) {
            return tr("ade.metrics.duration.under");
        }
        if (minutes < 60) {
            return tr("ade.metrics.duration.minutes", minutes);
        }
        long hours = minutes / 60;
        return hours < 24
                ? tr("ade.metrics.duration.hours", hours, minutes % 60)
                : tr("ade.metrics.duration.days", hours / 24, hours % 24);
    }
}
