package com.editora.ui;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.command.Command;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MANUAL PROBE (opt-in, {@code @Tag("probe")}): how long the jump palette's transcript search takes over a window with
 * 300 sessions and 50 MB of logs (P10 of docs/ade-redesign-proposals-2026-12-12.md); the numbers are in
 * docs/ade-sessions.md ("Jump"). Prints the median of five runs: a word no log holds (the whole scan), a common word
 * (the first batch, and the scan stopped at its bound), how long an interrupt takes to stop a scan, and the ranking of
 * 300 sessions and 600 commands that lands before it.
 *
 * <p>Run: {@code mvn test -Dtest=AdeTranscriptSearchProbeTest -Dgroups=probe -Dade.jump.probe=true}
 */
@Tag("probe")
class AdeTranscriptSearchProbeTest {

    @TempDir
    Path dir;

    private static final int SESSIONS = 300;
    private static final long BYTES = 50L * 1024 * 1024;

    @Test
    @Timeout(600)
    void searchThreeHundredSessionsAndFiftyMegabytes() throws Exception {
        Assumptions.assumeTrue(Boolean.getBoolean("ade.jump.probe"), "opt-in: -Dade.jump.probe=true");
        List<AdeTranscriptSearch.Target> targets = logs();
        long total = 0;
        for (AdeTranscriptSearch.Target t : targets) {
            total += Files.size(t.file());
        }
        System.out.printf("logs: %d sessions, %.1f MB%n", targets.size(), total / 1024.0 / 1024.0);
        SessionRecord markerRecord = SessionRecord.create("claude", dir.toString(), "Marker", SESSIONS);
        Path marker = dir.resolve(markerRecord.id() + ".jsonl");
        Files.writeString(marker, "{\"v\":1,\"type\":\"reply\",\"text\":\"a zebrafinch\"}\n");
        List<AdeTranscriptSearch.Target> withMarker = new ArrayList<>();
        withMarker.add(new AdeTranscriptSearch.Target(markerRecord, "Marker", marker));
        withMarker.addAll(targets);
        for (int warm = 0; warm < 2; warm++) {
            AdeTranscriptSearch.search(targets, "zebrafinch", f -> {});
        }
        long[] rare = new long[5];
        long[] firstBatch = new long[5];
        long[] common = new long[5];
        long[] stop = new long[5];
        long[] rank = new long[5];
        long[] output = new long[5];
        for (int run = 0; run < 5; run++) {
            long t0 = System.nanoTime();
            AdeTranscriptSearch.search(targets, "zebrafinch", f -> {});
            rare[run] = System.nanoTime() - t0;

            // A word only tool output holds: every tool line passes the cheap look and is parsed, for no place.
            long t4 = System.nanoTime();
            AdeTranscriptSearch.search(targets, "[buildlog]", f -> {});
            output[run] = System.nanoTime() - t4;

            AtomicLong first = new AtomicLong();
            AtomicInteger places = new AtomicInteger();
            long t1 = System.nanoTime();
            AdeTranscriptSearch.search(targets, "carpenter", f -> {
                first.compareAndSet(0, System.nanoTime() - t1);
                places.addAndGet(f.size());
            });
            common[run] = System.nanoTime() - t1;
            firstBatch[run] = first.get();

            // The marker session goes first and holds the word, so its batch says the scan is under way; the 300
            // others hold none of it, so the scan still has all of them to read when it is interrupted.
            CountDownLatch underWay = new CountDownLatch(1);
            Thread scan = Thread.ofVirtual()
                    .start(() -> AdeTranscriptSearch.search(withMarker, "zebrafinch", f -> underWay.countDown()));
            assertTrue(underWay.await(30, TimeUnit.SECONDS), "the marker session's batch");
            long t2 = System.nanoTime();
            scan.interrupt();
            scan.join();
            stop[run] = System.nanoTime() - t2;

            List<PaletteJump.Row> sessions = new ArrayList<>();
            for (AdeTranscriptSearch.Target t : targets) {
                sessions.add(PaletteJump.Row.of(
                        PaletteJump.Kind.SESSION, t.record().id(), t.title(), "editora · agent/x", false, () -> {}));
            }
            List<Command> commands = new ArrayList<>();
            for (int i = 0; i < 600; i++) {
                int n = i;
                commands.add(Command.of("probe.c" + n, "Probe: Command Number " + n, () -> {}));
            }
            long t3 = System.nanoTime();
            PaletteJump.rank(sessions, List.of(), commands, PaletteJump.scopeOf("fix log"));
            rank[run] = System.nanoTime() - t3;
            if (run == 0) {
                System.out.println("common word: " + places.get() + " places listed");
            }
        }
        System.out.printf(
                "median ms — whole scan (no match) %.0f | word only in tool output %.0f | first batch %.1f | common"
                        + " word %.1f | interrupt to stop %.1f | rank 300 sessions + 600 commands %.2f%n",
                median(rare), median(output), median(firstBatch), median(common), median(stop), median(rank));
    }

    private static double median(long[] nanos) {
        long[] sorted = nanos.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2] / 1e6;
    }

    /** 300 logs of about 170 KB: prompts, replies, thoughts and tool calls whose output is most of the bytes. */
    private List<AdeTranscriptSearch.Target> logs() throws Exception {
        Random random = new Random(42);
        String[] words = ("the walrus and carpenter were walking close at hand they wept like anything to see such"
                        + " quantities of sand if this were only cleared away build test maven java session agent"
                        + " login form fix release notes shelf sample oysters")
                .split(" ");
        List<AdeTranscriptSearch.Target> out = new ArrayList<>();
        long per = BYTES / SESSIONS;
        for (int s = 0; s < SESSIONS; s++) {
            SessionRecord r = SessionRecord.create("claude", dir.toString(), "Session " + s, s);
            Path file = dir.resolve(r.id() + ".jsonl");
            long written = 0;
            try (BufferedWriter w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                while (written < per) {
                    int kind = random.nextInt(10);
                    String line;
                    if (kind < 2) {
                        line = "{\"v\":1,\"type\":\"prompt\",\"text\":\"" + sentence(random, words, 25) + "\"}";
                    } else if (kind < 5) {
                        line = "{\"v\":1,\"type\":\"reply\",\"text\":\"" + sentence(random, words, 300) + "\"}";
                    } else if (kind < 6) {
                        line = "{\"v\":1,\"type\":\"thought\",\"text\":\"" + sentence(random, words, 120) + "\"}";
                    } else {
                        line = "{\"v\":1,\"type\":\"tool\",\"id\":\"t" + written + "\",\"title\":\"Run mvn\","
                                + "\"status\":\"completed\",\"output\":\"[buildlog] " + sentence(random, words, 900)
                                + "\"}";
                    }
                    w.write(line);
                    w.write('\n');
                    written += line.length() + 1;
                }
            }
            out.add(new AdeTranscriptSearch.Target(r, "Session " + s, file));
        }
        return out;
    }

    private static String sentence(Random random, String[] words, int count) {
        StringBuilder sb = new StringBuilder(count * 6);
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(i % 40 == 0 ? "\\n" : " ");
            }
            sb.append(words[random.nextInt(words.length)]);
        }
        return sb.toString();
    }
}
