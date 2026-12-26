package com.editora.ui;

import java.util.List;

import com.editora.objective.ObjectiveMetrics;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How metrics read (C14): times in minutes, hours or days; counts as counts; no baseline in its own words. */
class AdeObjectiveMetricsTest {

    @Test
    void timesReadInMinutesHoursOrDays() {
        assertEquals(tr("ade.metrics.duration.under"), AdeObjectiveMetrics.duration(59_000));
        assertEquals(tr("ade.metrics.duration.minutes", 12), AdeObjectiveMetrics.duration(12 * 60_000 + 30_000));
        assertEquals(tr("ade.metrics.duration.hours", 2, 5), AdeObjectiveMetrics.duration(125 * 60_000));
        // Left in review for two days: days and hours, not 54 hours.
        assertEquals(tr("ade.metrics.duration.days", 2, 6), AdeObjectiveMetrics.duration(54 * 3_600_000L + 120_000));
    }

    @Test
    void aLineSaysEachMetricAndNeverAPercentage() {
        String line = AdeObjectiveMetrics.line(new ObjectiveMetrics(1, 2, 60_000, 120_000, 1, 2, 1, 4, 600_000, 0.5));
        assertTrue(line.startsWith(tr("ade.metrics.interruptions", 3, 1, 2)), line);
        assertTrue(line.contains(tr("ade.metrics.metFirstTime", 1, 2)), line);
        assertTrue(line.contains(AdeObjectiveCard.money(0.5)), line);
        assertFalse(line.contains("%"), line);
        String never = AdeObjectiveMetrics.line(ObjectiveMetrics.NONE);
        assertTrue(never.contains(tr("ade.metrics.noReview")), never);
        assertEquals(
                tr("ade.metrics.noBaseline"), AdeObjectiveMetrics.baseline(ObjectiveMetrics.Baseline.of(List.of())));
    }
}
