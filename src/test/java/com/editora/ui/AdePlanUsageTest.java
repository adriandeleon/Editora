package com.editora.ui;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

import com.editora.agent.AcpAgentRegistry;
import com.editora.claudecli.ClaudePlanUsage;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link AdePlanUsage}'s words: names, shares, resets and the composers' warning. Pure. */
class AdePlanUsageTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z"); // a Friday
    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final Locale US = Locale.US;

    private static ClaudePlanUsage.Window window(String id, double used, Instant resets, String status) {
        return new ClaudePlanUsage.Window(id, used, resets, status, Double.NaN);
    }

    private static ClaudePlanUsage.Snapshot snapshot(String status, ClaudePlanUsage.Window... windows) {
        return new ClaudePlanUsage.Snapshot(NOW.minusSeconds(180), status, "", List.of(windows), "", false);
    }

    @Test
    void windowsAreNamedAsClaudeCodeNamesThem() {
        assertEquals(tr("ade.planUsage.window.session"), AdePlanUsage.title(ClaudePlanUsage.FIVE_HOUR));
        assertEquals(tr("ade.planUsage.window.week"), AdePlanUsage.title(ClaudePlanUsage.SEVEN_DAY));
        assertEquals(tr("ade.planUsage.window.weekModel", "Sonnet"), AdePlanUsage.title("seven_day_sonnet"));
        assertEquals(tr("ade.planUsage.window.weekModel", "Fable"), AdePlanUsage.title("seven_day_overage_included"));
        assertEquals(tr("ade.planUsage.window.other", "monthly"), AdePlanUsage.title("monthly"));
        assertEquals(tr("ade.planUsage.short.session"), AdePlanUsage.shortTitle(ClaudePlanUsage.FIVE_HOUR));
        assertEquals(AdePlanUsage.title("seven_day_opus"), AdePlanUsage.shortTitle("seven_day_opus"));
    }

    @Test
    void aResetWithinADayIsCountedDownAndOneLaterIsDated() {
        assertEquals(
                tr("ade.planUsage.resetsInMinutes", 45L), AdePlanUsage.resets(NOW.plusSeconds(45 * 60), NOW, UTC, US));
        assertEquals(
                tr("ade.planUsage.resetsInMinutes", 1L),
                AdePlanUsage.resets(NOW.plusSeconds(5), NOW, UTC, US),
                "seconds round up to a minute");
        assertEquals(
                tr("ade.planUsage.resetsInHours", 2L, 13L),
                AdePlanUsage.resets(NOW.plusSeconds(2 * 3600 + 13 * 60), NOW, UTC, US));
        String monday = AdePlanUsage.resets(Instant.parse("2026-12-14T10:00:00Z"), NOW, UTC, US);
        assertTrue(monday.contains("Mon 10:00"), monday);
        assertTrue(
                AdePlanUsage.resetTime(Instant.parse("2026-12-11T18:30:00Z"), NOW, UTC, US)
                        .startsWith("6:30"),
                "today: the time alone");
    }

    @Test
    void theFoldedLineNamesTheSessionAndTheWeek() {
        Instant later = NOW.plusSeconds(3600);
        ClaudePlanUsage.Snapshot both = snapshot(
                "allowed",
                window(ClaudePlanUsage.SEVEN_DAY, 0.59, later, "allowed"),
                window(ClaudePlanUsage.FIVE_HOUR, 0.344, later, "allowed"));
        // Each share is the catalog's pattern, not a name and a figure glued in code (UI/UX review 2026-12-11, C31).
        assertEquals(
                tr("ade.planUsage.share", tr("ade.planUsage.short.session"), tr("ade.context.percent", 34L)) + " · "
                        + tr("ade.planUsage.share", tr("ade.planUsage.short.week"), tr("ade.context.percent", 59L)),
                AdePlanUsage.summary(both, NOW),
                "the session first, whatever the CLI's order");
        ClaudePlanUsage.Snapshot other = snapshot("allowed", window("seven_day_sonnet", 0.2, later, "allowed"));
        assertEquals(
                tr("ade.planUsage.share", AdePlanUsage.title("seven_day_sonnet"), tr("ade.context.percent", 20L)),
                AdePlanUsage.summary(other, NOW));
        ClaudePlanUsage.Snapshot reset =
                snapshot("allowed", window(ClaudePlanUsage.FIVE_HOUR, 0.9, NOW.minusSeconds(1), "allowed"));
        assertEquals(
                tr("ade.planUsage.share", tr("ade.planUsage.short.session"), "—"), AdePlanUsage.summary(reset, NOW));
    }

    /** UI/UX review 2026-12-11, C31: a weekday and a time are the catalog's pattern, in the language's order. */
    @Test
    void aDatedResetIsTheCatalogsPattern() {
        Instant monday = Instant.parse("2026-12-14T10:00:00Z");
        String clock = AdePlanUsage.resetTime(Instant.parse("2026-12-11T10:00:00Z"), NOW, UTC, US);
        assertEquals(tr("ade.planUsage.dayTime", "Mon", clock), AdePlanUsage.resetTime(monday, NOW, UTC, US));
    }

    /**
     * UI/UX review 2026-12-11, W14 and C23: Claude's 5-hour window is not called a "session" (the ADE's word for an agent
     * conversation), and its limits are "Claude usage", not "plan", which names plan mode.
     */
    @Test
    void claudesWindowsAreLimitsNotSessions() {
        assertEquals("5-hour limit", AdePlanUsage.title(ClaudePlanUsage.FIVE_HOUR));
        assertEquals("Weekly limit (all models)", AdePlanUsage.title(ClaudePlanUsage.SEVEN_DAY));
        assertEquals("5 h", AdePlanUsage.shortTitle(ClaudePlanUsage.FIVE_HOUR));
        assertEquals("Claude usage", tr("ade.planUsage.title"));
    }

    @Test
    void aWindowLineSaysItsShareAndReset() {
        Instant soon = NOW.plusSeconds(30 * 60);
        assertEquals(
                tr("ade.planUsage.used", tr("ade.context.percent", 34L)) + " · "
                        + tr("ade.planUsage.resetsInMinutes", 30L),
                AdePlanUsage.figure(window("five_hour", 0.34, soon, "allowed"), NOW, UTC, US));
        assertEquals(
                tr("ade.planUsage.reached") + " · " + tr("ade.planUsage.resetsInMinutes", 30L),
                AdePlanUsage.figure(window("five_hour", 1.0, soon, "rejected"), NOW, UTC, US));
        assertEquals(
                tr("ade.planUsage.used", tr("ade.context.percent", 10L)),
                AdePlanUsage.figure(new ClaudePlanUsage.Window("x", 0.1, null, "", Double.NaN), NOW, UTC, US),
                "no reset time: none said");
        Instant past = Instant.parse("2026-12-11T11:00:00Z");
        assertEquals(
                tr("ade.planUsage.wasReset", AdePlanUsage.resetTime(past, NOW, UTC, US)),
                AdePlanUsage.figure(window("five_hour", 0.9, past, "allowed"), NOW, UTC, US));
    }

    @Test
    void theComposersAreWarnedNearALimitAndAtIt() {
        Instant later = NOW.plusSeconds(3600);
        assertNull(AdePlanUsage.warning(snapshot("allowed", window("five_hour", 0.5, later, "allowed")), NOW, UTC, US));
        assertEquals(
                tr("ade.planUsage.warn.near", tr("ade.planUsage.limit.week"), tr("ade.context.percent", 91L)) + " · "
                        + tr("ade.planUsage.resetsInHours", 1L, 0L),
                AdePlanUsage.warning(
                        snapshot(
                                "allowed_warning",
                                window("five_hour", 0.5, later, "allowed"),
                                window("seven_day", 0.91, later, "allowed_warning")),
                        NOW,
                        UTC,
                        US));
        assertEquals(
                tr("ade.planUsage.warn.reached", tr("ade.planUsage.limit.fiveHour")) + " · "
                        + tr("ade.planUsage.resetsInHours", 1L, 0L),
                AdePlanUsage.warning(snapshot("rejected", window("five_hour", 1.0, later, "rejected")), NOW, UTC, US));
        assertNull(
                AdePlanUsage.warning(
                        snapshot("rejected", window("five_hour", 1.0, NOW.minusSeconds(60), "rejected")), NOW, UTC, US),
                "a window that has started over warns no more");
    }

    /**
     * UI/UX review 2026-12-11, C16: the composer's line read "Plan limit reached: Current session", which beside the
     * ADE's own session (and its "This session: $0.01") read as that session's limit. It names Claude's limit.
     */
    @Test
    void theWarningNamesClaudesLimitNotTheSession() {
        Instant later = NOW.plusSeconds(3600);
        String reached =
                AdePlanUsage.warning(snapshot("rejected", window("five_hour", 1.0, later, "rejected")), NOW, UTC, US);
        assertEquals("Claude plan: 5-hour limit reached · " + tr("ade.planUsage.resetsInHours", 1L, 0L), reached);
        String near = AdePlanUsage.warning(
                snapshot("allowed_warning", window("seven_day", 0.91, later, "allowed_warning")), NOW, UTC, US);
        assertEquals("Claude plan: 91% of the weekly limit used · " + tr("ade.planUsage.resetsInHours", 1L, 0L), near);
        assertEquals("weekly Opus limit", AdePlanUsage.limitName("seven_day_opus"));
        assertEquals("weekly Sonnet limit", AdePlanUsage.limitName("seven_day_sonnet"));
        assertEquals("weekly Fable limit", AdePlanUsage.limitName("seven_day_overage_included"));
        assertEquals(AdePlanUsage.title("odd"), AdePlanUsage.limitName("odd"));
    }

    /** C16: the warning concerns Claude Code sessions only, over ACP or as the CLI; not Codex, Gemini and the rest. */
    @Test
    void onlyClaudeCodeBillsTheClaudePlan() {
        for (AcpAgentRegistry.AgentDef agent : AcpAgentRegistry.AgentDef.values()) {
            boolean claude = agent == AcpAgentRegistry.AgentDef.CLAUDE || agent == AcpAgentRegistry.AgentDef.CLAUDE_CLI;
            assertEquals(claude, AdePlanUsage.billsClaudePlan(agent), agent.id());
        }
    }

    @Test
    void extraUsageIsSaidOnlyWhenTheCliSaidIt() {
        Instant later = NOW.plusSeconds(3600);
        ClaudePlanUsage.Window w = window("five_hour", 0.5, later, "allowed");
        assertNull(AdePlanUsage.extraUsage(snapshot("allowed", w)));
        assertEquals(
                tr("ade.planUsage.extra.off"),
                AdePlanUsage.extraUsage(
                        new ClaudePlanUsage.Snapshot(NOW, "allowed", "", List.of(w), "rejected", false)));
        assertEquals(
                tr("ade.planUsage.extra.on"),
                AdePlanUsage.extraUsage(
                        new ClaudePlanUsage.Snapshot(NOW, "allowed", "", List.of(w), "allowed", false)));
        assertEquals(
                tr("ade.planUsage.extra.inUse"),
                AdePlanUsage.extraUsage(new ClaudePlanUsage.Snapshot(NOW, "allowed", "", List.of(w), "allowed", true)));
    }

    @Test
    void theUpdateTimeIsRelative() {
        ClaudePlanUsage.Snapshot s = new ClaudePlanUsage.Snapshot(
                Clock.fixed(NOW.minusSeconds(180), UTC).instant(), "allowed", "", List.of(), "", false);
        assertEquals(tr("ade.planUsage.updated", tr("agent.time.minutesAgo", 3L)), AdePlanUsage.updated(s, NOW));
    }
}
