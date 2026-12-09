package com.editora.activity;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginTimingsTest {

    @BeforeEach
    @AfterEach
    void reset() {
        PluginTimings.resetForTest();
    }

    @Test
    void nothingIsTimedWhileNobodyWatches() {
        long started = PluginTimings.start();
        assertEquals(0, started, "a closed Activity tab costs a plugin call one volatile read");
        PluginTimings.end("p", "Plugin", started, false);
        assertTrue(PluginTimings.snapshot().isEmpty());
        assertNull(PluginTimings.since());
    }

    @Test
    void aFailureCountsEvenUnwatched() {
        PluginTimings.end("p", "Plugin", PluginTimings.start(), true);
        List<PluginTimings.Stats> stats = PluginTimings.snapshot();
        assertEquals(1, stats.size());
        assertEquals(1, stats.get(0).failures());
        assertEquals(0, stats.get(0).calls());
    }

    @Test
    void watchedCallsAreTimedUntilTheLastWatcherCloses() throws Exception {
        AutoCloseable first = PluginTimings.watch();
        AutoCloseable second = PluginTimings.watch();
        PluginTimings.end("p", "Plugin", PluginTimings.start(), false);
        first.close();
        first.close(); // closing twice does not end the other watcher's measuring
        assertNotEquals(0, PluginTimings.start(), "still watched by the second");
        second.close();
        assertEquals(0, PluginTimings.start());

        PluginTimings.Stats s = PluginTimings.snapshot().get(0);
        assertEquals(1, s.calls());
        assertTrue(s.totalNanos() >= 0 && s.slowestNanos() == s.totalNanos());
        assertNotNull(PluginTimings.since());
    }

    @Test
    void theSlowestPluginInTotalIsFirst() throws Exception {
        try (AutoCloseable w = PluginTimings.watch()) {
            PluginTimings.end("fast", "Fast", System.nanoTime(), false);
            PluginTimings.end("slow", "Slow", System.nanoTime() - 50_000_000L, false);
        }
        assertEquals(
                List.of("slow", "fast"),
                PluginTimings.snapshot().stream()
                        .map(PluginTimings.Stats::pluginId)
                        .toList());
    }
}
