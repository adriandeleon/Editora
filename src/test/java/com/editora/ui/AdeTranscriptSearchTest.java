package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The search of the sessions' transcript logs behind the jump palette (P10), against logs on disk. */
class AdeTranscriptSearchTest {

    @TempDir
    Path dir;

    private int sessions;

    private static String line(String type, String text) {
        return "{\"v\":1,\"type\":\"" + type + "\",\"text\":" + json(text) + "}";
    }

    private static String json(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    private AdeTranscriptSearch.Target target(String title, String... lines) throws Exception {
        SessionRecord r = SessionRecord.create("claude", dir.toString(), title, 1000 - sessions++);
        Path file = dir.resolve(r.id() + ".jsonl");
        Files.write(file, List.of(lines));
        return new AdeTranscriptSearch.Target(r, title, file);
    }

    private static List<AdeTranscriptSearch.Place> search(List<AdeTranscriptSearch.Target> targets, String query) {
        List<AdeTranscriptSearch.Place> out = new ArrayList<>();
        List<Integer> batches = new ArrayList<>();
        AdeTranscriptSearch.search(targets, query, found -> {
            batches.add(found.size());
            out.addAll(found);
        });
        return out;
    }

    @Test
    void findsTheWordsInEachSessionsLogNewestFirstOneBatchPerSession() throws Exception {
        AdeTranscriptSearch.Target a = target(
                "Explain the shelf",
                line("prompt", "What does the walrus do?"),
                line("reply", "Shelf.java holds the stock.\nThe Walrus and the Carpenter count the oysters."),
                "{\"v\":1,\"type\":\"tool\",\"id\":\"t1\",\"title\":\"Read Shelf.java\",\"status\":\"completed\","
                        + "\"output\":\"walrus in the tool output\"}");
        AdeTranscriptSearch.Target b = target("Other", line("prompt", "nothing here"));
        AdeTranscriptSearch.Target c = target("Third", line("reply", "A walrus, again."));
        List<List<AdeTranscriptSearch.Place>> batches = new ArrayList<>();
        AdeTranscriptSearch.search(List.of(a, b, c), "WALRUS", batches::add);
        assertEquals(2, batches.size(), "one batch per session that holds the words");
        List<AdeTranscriptSearch.Place> first = batches.get(0);
        assertEquals(
                List.of("prompt", "reply"),
                first.stream().map(AdeTranscriptSearch.Place::kind).toList(),
                "a tool's output is not searched, its title is");
        AdeTranscriptSearch.Place reply = first.get(1);
        assertEquals("Walrus", reply.snippet().substring(reply.markFrom(), reply.markTo()));
        assertFalse(reply.snippet().contains("\n"), "the snippet is one line: " + reply.snippet());
        assertTrue(reply.snippet().startsWith("…"), "cut at its start: " + reply.snippet());
        assertEquals("The Walrus and the Carpenter count", reply.phrase(), "the phrase stays on its line");
        assertEquals("Third", batches.get(1).get(0).target().title());
    }

    @Test
    void wordsWithQuotesAndBackslashesAreFoundAsTheLogEscapesThem() throws Exception {
        AdeTranscriptSearch.Target a = target("Paths", line("reply", "Run \"C:\\tools\\mvn\" again"));
        assertEquals(1, search(List.of(a), "\"C:\\tools").size());
        assertEquals(0, search(List.of(a), "reply").size(), "the line's own keys are no match");
    }

    @Test
    void theScanIsBounded() throws Exception {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            many.add(line("prompt", "oyster number " + i));
        }
        List<AdeTranscriptSearch.Target> targets = new ArrayList<>();
        for (int s = 0; s < 40; s++) {
            targets.add(target("Session " + s, many.toArray(String[]::new)));
        }
        List<AdeTranscriptSearch.Place> found = search(targets, "oyster");
        assertEquals(AdeTranscriptSearch.MAX_PLACES, found.size());
        assertEquals(
                AdeTranscriptSearch.PER_SESSION,
                found.stream()
                        .filter(p -> p.target().title().equals("Session 0"))
                        .count());
        assertEquals(0, search(targets, "oy").size(), "fewer than three characters search nothing");
    }

    @Test
    void anInterruptedSearchEmitsNothingMore() throws Exception {
        AdeTranscriptSearch.Target a = target("A", line("prompt", "walrus"));
        AtomicReference<List<AdeTranscriptSearch.Place>> got = new AtomicReference<>();
        Thread t = Thread.ofVirtual().unstarted(() -> {
            Thread.currentThread().interrupt();
            AdeTranscriptSearch.search(List.of(a), "walrus", got::set);
        });
        t.start();
        t.join();
        assertEquals(null, got.get(), "a newer query interrupted it: nothing is handed on");
    }

    @Test
    void aMissingLogIsSkipped() throws Exception {
        SessionRecord r = SessionRecord.create("claude", dir.toString(), "No log", 1);
        AdeTranscriptSearch.Target gone = new AdeTranscriptSearch.Target(r, "No log", dir.resolve("gone.jsonl"));
        AdeTranscriptSearch.Target a = target("A", line("prompt", "walrus"));
        assertEquals(1, search(List.of(gone, a), "walrus").size());
    }
}
