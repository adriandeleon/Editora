package com.editora.ui;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.claudecli.ClaudePlanUsage;
import com.editora.claudecli.ClaudeStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The plan usage footer and the composers' warning ({@link AdePlanUsage}): hidden until a CLI said the limits, one
 * line folded, a row per window unfolded, and a warning over the field past a threshold. A store of the test's own.
 */
@Tag("fx")
class AdePlanUsageFxTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static ClaudeStream.RateLimit event(String status, double session, String sessionStatus, double week) {
        long later = NOW.plusSeconds(2 * 3600).getEpochSecond();
        return new ClaudeStream.RateLimit(
                status,
                "five_hour",
                List.of(
                        new ClaudeStream.LimitWindow("five_hour", session, later, sessionStatus, Double.NaN),
                        new ClaudeStream.LimitWindow("seven_day", week, later, "allowed", Double.NaN)),
                true,
                "rejected",
                false);
    }

    @Test
    void theFooterShowsOnceTheCliSaidTheLimitsAndUnfoldsIntoRows() throws Exception {
        ClaudePlanUsage store = new ClaudePlanUsage(Clock.fixed(NOW, ZoneOffset.UTC));
        List<String> warnings = new ArrayList<>();
        AtomicReference<AdePlanUsage> usage = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> usage.set(new AdePlanUsage(
                store, () -> NOW, (text, refused) -> warnings.add(text + (refused ? " (refused)" : "")))));
        AdePlanUsage u = usage.get();
        assertFalse(FxTestSupport.callOnFx(() -> u.view().isVisible()), "nothing known: no footer");

        store.observe(event("allowed", 0.34, "allowed", 0.59)); // off the FX thread, as a CLI's reader does
        FxTestSupport.awaitFxCondition(() -> u.view().isVisible(), "the footer shows");
        String folded = FxTestSupport.callOnFx(u::text);
        assertEquals(
                tr("ade.planUsage.share", tr("ade.planUsage.short.session"), tr("ade.context.percent", 34L)) + " · "
                        + tr("ade.planUsage.share", tr("ade.planUsage.short.week"), tr("ade.context.percent", 59L)),
                folded);
        assertTrue(
                FxTestSupport.callOnFx(() -> u.toggle().getAccessibleText())
                        .contains(tr("ade.planUsage.window.session")),
                "a screen reader hears every window");

        FxTestSupport.runOnFx(() -> u.toggle().fire());
        assertTrue(FxTestSupport.callOnFx(u::isOpen));
        String open = FxTestSupport.callOnFx(u::text);
        assertTrue(open.contains(tr("ade.planUsage.window.session")), open);
        assertTrue(open.contains(tr("ade.planUsage.window.week")), open);
        assertTrue(open.contains(tr("ade.planUsage.resetsInHours", 2L, 0L)), open);
        assertTrue(open.contains(tr("ade.planUsage.extra.off")), open);
        assertTrue(open.contains(tr("ade.planUsage.updated", tr("agent.time.now"))), open);
        assertEquals("null", warnings.get(warnings.size() - 1), "under every threshold: no warning");

        store.observe(event("rejected", 1.0, "rejected", 0.6));
        FxTestSupport.awaitFxCondition(
                () -> u.view().getStyleClass().contains("plan-danger"), "the footer turns red at the limit");
        assertEquals(
                tr("ade.planUsage.warn.reached", tr("ade.planUsage.limit.fiveHour")) + " · "
                        + tr("ade.planUsage.resetsInHours", 2L, 0L) + " (refused)",
                warnings.get(warnings.size() - 1));

        FxTestSupport.runOnFx(u::dispose);
        int told = warnings.size();
        store.observe(event("allowed", 0.1, "allowed", 0.1));
        FxTestSupport.drainFx();
        assertEquals(told, warnings.size(), "a closed window's footer hears no more");
    }

    @Test
    void theComposerSaysTheWarningOverTheField() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(out -> {}, () -> {});
            composer.setPlanLimited(true); // a Claude Code session's composer
            assertEquals("", composer.limitWarning());
            composer.setLimitWarning("Current week (all models): 91% of your plan used", false);
            assertEquals("⚠ Current week (all models): 91% of your plan used", composer.limitWarning());
            Object line = FxTestSupport.field(composer, "limitLine");
            assertFalse(((javafx.scene.Node) line).getStyleClass().contains("ade-composer-limit-danger"));
            composer.setLimitWarning("Plan limit reached: Current session", true);
            assertTrue(((javafx.scene.Node) line).getStyleClass().contains("ade-composer-limit-danger"));
            composer.setLimitWarning(null, false);
            assertEquals("", composer.limitWarning());
        });
    }
}
