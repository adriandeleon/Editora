package com.editora.claudecli;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link ClaudePlanUsage}: how events become the snapshot the ADE shows. Pure. */
class ClaudePlanUsageTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

    private final ClaudePlanUsage store = new ClaudePlanUsage(Clock.fixed(NOW, ZoneOffset.UTC));

    private static ClaudeStream.LimitWindow window(String id, double used, long resetsAt, String status) {
        return new ClaudeStream.LimitWindow(id, used, resetsAt, status, Double.NaN);
    }

    private static ClaudeStream.RateLimit complete(ClaudeStream.LimitWindow... windows) {
        return new ClaudeStream.RateLimit("allowed", "five_hour", List.of(windows), true, "", false);
    }

    @Test
    void nothingIsKnownBeforeAnEvent() {
        assertNull(store.latest());
    }

    @Test
    void aCompleteEventReplacesEveryWindow() {
        long reset = NOW.plusSeconds(3600).getEpochSecond();
        store.observe(complete(window("five_hour", 0.3, reset, "allowed"), window("seven_day", 0.5, reset, "")));
        store.observe(complete(window("seven_day", 0.6, reset, "allowed")));
        ClaudePlanUsage.Snapshot s = store.latest();
        assertNotNull(s);
        assertEquals(NOW, s.observedAt());
        assertEquals(
                List.of("seven_day"),
                s.windows().stream().map(ClaudePlanUsage.Window::id).toList(),
                "a window the account no longer has is gone");
        assertEquals(0.6, s.window("seven_day").used(), 1e-9);
        assertEquals(Instant.ofEpochSecond(reset), s.window("seven_day").resetsAt());
    }

    @Test
    void anEventWithOnlyTheLimitingWindowKeepsTheOthers() {
        store.observe(complete(window("five_hour", 0.3, 100, "allowed"), window("seven_day", 0.5, 200, "allowed")));
        store.observe(new ClaudeStream.RateLimit(
                "allowed_warning",
                "seven_day",
                List.of(window("seven_day", 0.8, 200, "allowed_warning")),
                false,
                "",
                false));
        ClaudePlanUsage.Snapshot s = store.latest();
        assertNotNull(s);
        assertEquals(
                List.of("five_hour", "seven_day"),
                s.windows().stream().map(ClaudePlanUsage.Window::id).toList());
        assertEquals(0.3, s.window("five_hour").used(), 1e-9);
        assertEquals(0.8, s.window("seven_day").used(), 1e-9);
        assertTrue(s.window("seven_day").warning());
    }

    @Test
    void theHeadlineIsTheWindowNearestItsLimit() {
        long later = NOW.plusSeconds(600).getEpochSecond();
        long earlier = NOW.minusSeconds(600).getEpochSecond();
        store.observe(complete(
                window("five_hour", 0.95, earlier, "allowed_warning"), // already started over
                window("seven_day", 0.4, later, "allowed"),
                window("seven_day_overage_included", 0.7, later, "allowed")));
        ClaudePlanUsage.Snapshot s = store.latest();
        assertNotNull(s);
        assertEquals("seven_day_overage_included", s.headline(NOW).id(), "the most used of those not yet reset");

        store.observe(complete(
                window("five_hour", 0.2, later, "allowed_warning"), window("seven_day", 0.7, later, "allowed")));
        assertEquals("five_hour", store.latest().headline(NOW).id(), "a warning ranks over a larger share");

        store.observe(complete(
                window("five_hour", 0.95, later, "allowed_warning"), window("seven_day", 0.5, later, "rejected")));
        assertEquals("seven_day", store.latest().headline(NOW).id(), "a reached limit ranks first");
    }

    @Test
    void aWindowSaysWhetherItWarnsOrRefuses() {
        ClaudePlanUsage.Window plain = new ClaudePlanUsage.Window("x", 0.5, null, "allowed", Double.NaN);
        ClaudePlanUsage.Window warned = new ClaudePlanUsage.Window("x", 0.9, null, "allowed_warning", 0.9);
        ClaudePlanUsage.Window thresholdOnly = new ClaudePlanUsage.Window("x", 0.9, null, "", 0.75);
        ClaudePlanUsage.Window refused = new ClaudePlanUsage.Window("x", 1, null, "rejected", 1);
        assertFalse(plain.warning());
        assertTrue(warned.warning());
        assertFalse(warned.rejected());
        assertTrue(thresholdOnly.warning(), "no status but a threshold passed");
        assertTrue(refused.warning());
        assertTrue(refused.rejected());
        assertFalse(plain.resetBy(NOW), "no reset time: never known to have reset");
    }

    @Test
    void listenersAreToldUntilTheyStop() {
        List<ClaudePlanUsage.Snapshot> told = new ArrayList<>();
        Runnable stop = store.listen(told::add);
        store.listen(s -> {
            throw new IllegalStateException("a failing listener does not stop the others");
        });
        store.observe(complete(window("five_hour", 0.1, 100, "allowed")));
        assertEquals(1, told.size());
        stop.run();
        store.observe(complete(window("five_hour", 0.2, 100, "allowed")));
        assertEquals(1, told.size());
        assertEquals(0.2, store.latest().window("five_hour").used(), 1e-9);
    }

    @Test
    void aNegativeShareReadsAsNone() {
        store.observe(complete(window("five_hour", -0.1, 0, "allowed")));
        ClaudePlanUsage.Window w = store.latest().window("five_hour");
        assertEquals(0, w.used(), 1e-9);
        assertNull(w.resetsAt(), "0: no reset time said");
    }
}
