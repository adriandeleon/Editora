package com.editora.session;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Attention counts (H12 of docs/ade-harness-wants.md): per ISO week, one file each, read and written on their own
 * thread, nothing lost when counts arrive before the week's file is read, and old weeks pruned.
 */
class AttentionStatsTest {

    @TempDir
    Path dir;

    /** A clock fixed at noon UTC on {@code day}. */
    private static Clock at(LocalDate day) {
        return Clock.fixed(day.atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    }

    /** An executor that holds its work until {@link #runAll}, as the writer thread would run it later. */
    private static final class Held implements Executor {
        final List<Runnable> work = new ArrayList<>();

        @Override
        public void execute(Runnable r) {
            work.add(r);
        }

        void runAll() {
            while (!work.isEmpty()) {
                work.remove(0).run();
            }
        }
    }

    @Test
    void weeksAreIsoWeeksAcrossTheYearsEdge() {
        assertEquals("2026-W51", AttentionStats.weekOf(LocalDate.of(2026, 12, 14)));
        assertEquals("2026-W53", AttentionStats.weekOf(LocalDate.of(2027, 1, 1)), "the week-based year, not 2027");
        assertEquals("2026-W01", AttentionStats.weekOf(LocalDate.of(2025, 12, 29)));
        assertEquals("2025-W52", AttentionStats.previous("2026-W01"));
        assertEquals("2026-W52", AttentionStats.previous("2026-W53"));
        assertEquals(LocalDate.of(2026, 12, 14), AttentionStats.monday("2026-W51"));
    }

    @Test
    void countsGoToThisWeekAndAreWrittenToItsFile() throws Exception {
        AttentionStats stats = new AttentionStats(dir, at(LocalDate.of(2026, 12, 16)), Runnable::run);
        stats.add(AttentionStats.Kind.ASKED);
        stats.add(AttentionStats.Kind.ASKED);
        stats.add(AttentionStats.Kind.WAITED_MILLIS, 90_000);
        stats.add(AttentionStats.Kind.STOPPED, 0); // nothing
        AttentionStats.Week week = stats.thisWeek();
        assertEquals("2026-W51", week.week());
        assertEquals(2, week.get(AttentionStats.Kind.ASKED));
        assertEquals(90_000, week.get(AttentionStats.Kind.WAITED_MILLIS));
        assertEquals(0, week.get(AttentionStats.Kind.STOPPED));
        assertTrue(stats.lastWeek().isEmpty());
        String json = Files.readString(dir.resolve("2026-W51.json"), StandardCharsets.UTF_8);
        assertTrue(json.contains("\"asked\":2"), json);
        assertTrue(json.contains("\"waitedMillis\":90000"), json);
    }

    @Test
    void aNewInstanceReadsThisWeekAndLastWeekBack() {
        AttentionStats before = new AttentionStats(dir, at(LocalDate.of(2026, 12, 9)), Runnable::run); // 2026-W50
        before.add(AttentionStats.Kind.REWOUND, 3);
        AttentionStats now = new AttentionStats(dir, at(LocalDate.of(2026, 12, 16)), Runnable::run);
        now.add(AttentionStats.Kind.NOT_VERIFIED);
        assertEquals(3, now.lastWeek().get(AttentionStats.Kind.REWOUND));
        assertEquals(1, now.thisWeek().get(AttentionStats.Kind.NOT_VERIFIED));
    }

    @Test
    void countsAddedBeforeTheFileIsReadAreAddedToWhatItHolds() throws Exception {
        new AttentionStats(dir, at(LocalDate.of(2026, 12, 16)), Runnable::run).add(AttentionStats.Kind.LOOKS_STUCK, 2);
        Held io = new Held();
        AttentionStats stats = new AttentionStats(dir, at(LocalDate.of(2026, 12, 16)), io);
        stats.add(AttentionStats.Kind.LOOKS_STUCK); // the read has not run yet
        assertEquals(1, stats.thisWeek().get(AttentionStats.Kind.LOOKS_STUCK), "what is known so far");
        io.runAll(); // the read, then the write
        assertEquals(3, stats.thisWeek().get(AttentionStats.Kind.LOOKS_STUCK));
        String json = Files.readString(dir.resolve("2026-W51.json"), StandardCharsets.UTF_8);
        assertTrue(json.contains("\"looksStuck\":3"), "the file keeps both: " + json);
    }

    @Test
    void manyCountsQueueOneWriteAtATime() {
        Held io = new Held();
        AttentionStats stats = new AttentionStats(dir, at(LocalDate.of(2026, 12, 16)), io);
        io.runAll(); // the reads
        for (int i = 0; i < 5; i++) {
            stats.add(AttentionStats.Kind.ASKED);
        }
        assertEquals(1, io.work.size(), "one write queued for five counts");
        io.runAll();
        stats.add(AttentionStats.Kind.ASKED);
        assertEquals(1, io.work.size(), "a count after the write queues the next");
    }

    @Test
    void anUnreadableFileCountsAsEmptyAndOldWeeksArePruned() throws Exception {
        Files.writeString(dir.resolve("2026-W51.json"), "{not json");
        Files.writeString(dir.resolve("2026-W01.json"), "{\"asked\":4}"); // 50 weeks back
        Files.writeString(dir.resolve("2026-W30.json"), "{\"asked\":4}"); // 21 weeks back: kept
        Files.writeString(dir.resolve("notes.txt"), "not ours");
        AttentionStats stats = new AttentionStats(dir, at(LocalDate.of(2026, 12, 16)), Runnable::run);
        assertTrue(stats.thisWeek().isEmpty());
        stats.add(AttentionStats.Kind.ASKED);
        assertEquals(1, stats.thisWeek().get(AttentionStats.Kind.ASKED));
        assertFalse(Files.exists(dir.resolve("2026-W01.json")), "more than 26 weeks old");
        assertTrue(Files.exists(dir.resolve("2026-W30.json")));
        assertTrue(Files.exists(dir.resolve("notes.txt")), "a file not ours is left");
    }
}
