package com.editora.objective;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** C6: a decision as an architecture decision record: where it goes, its number and name, and what it says. */
class DecisionRecordTest {

    @TempDir
    Path project;

    private static final Objective OBJECTIVE = ObjectiveTransitions.create(
                    "o", "/p", "Retry payments", List.of(), "chat-1", 0)
            .objective();

    private static Decision decision(Decision.Status status, String answer) {
        Decision.Ask ask = new Decision.Ask(
                "chat-1",
                "Keep the cache in Redis?",
                "It is 2 GB on disk",
                List.of(new Decision.Option("Redis", "fast,\nbig"), new Decision.Option("Drop it", "")),
                0,
                "cold starts",
                List.of("Schema", "tests"),
                List.of(),
                0);
        return Decision.asked("d1", ask, 0).answered(status, answer, 86_400_000L);
    }

    private Path write() throws IOException {
        return DecisionRecord.write(project, OBJECTIVE, decision(Decision.Status.CHOSEN, "Redis"), s -> s);
    }

    @Test
    void theFirstGoesToDocsAdrAndTheNextIsNumberedAfterItNeverOverIt() throws IOException {
        Path first = write();
        assertEquals(project.resolve("docs/adr/0001-keep-the-cache-in-redis.md"), first);
        Files.writeString(first, "mine");
        assertEquals(project.resolve("docs/adr/0002-keep-the-cache-in-redis.md"), write());
        assertEquals("mine", Files.readString(first));
    }

    @Test
    void theProjectsOwnFolderAndItsNumbersAreFollowed() throws IOException {
        Path own = Files.createDirectories(project.resolve("docs/decisions"));
        Files.writeString(own.resolve("README.md"), "");
        Files.writeString(own.resolve("007-use-git.md"), "");
        Files.writeString(own.resolve("012-use-toml.md"), "");
        Files.createDirectories(project.resolve("docs/adr")); // there, and empty: not the one it uses
        assertEquals(own.resolve("013-keep-the-cache-in-redis.md"), write());
    }

    @Test
    void aFolderLinkedOutOfTheProjectIsNotWrittenTo(@TempDir Path elsewhere) throws IOException {
        Files.createDirectories(project.resolve("docs"));
        try {
            Files.createSymbolicLink(project.resolve("docs/adr"), elsewhere);
        } catch (IOException | UnsupportedOperationException e) {
            org.junit.jupiter.api.Assumptions.abort("no symbolic links here");
        }
        assertThrows(IOException.class, this::write);
        try (var files = Files.list(elsewhere)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void itSaysTheOptionsTheChoiceAndWhatFollows() {
        assertEquals(
                """
                # 0001 — Keep the cache in Redis?

                **Status:** Accepted

                **Date:** 1970-01-02

                ## Context

                It is 2 GB on disk

                ## Options

                - **Redis** (the agent’s recommendation): fast, big
                - **Drop it**

                ## Decision

                Redis

                ## Consequences

                - Affects: Schema, tests
                - Risk: cold starts

                Asked by the agent and decided by the developer in Editora (decision d1 of the objective “Retry payments”).
                """,
                DecisionRecord.text(
                        "0001", OBJECTIVE, decision(Decision.Status.CHOSEN, "Redis"), s -> s, ZoneOffset.UTC));
        String rejected = DecisionRecord.text(
                "0001",
                OBJECTIVE,
                decision(Decision.Status.REJECTED, "too slow, token=abc"),
                s -> s.replace("abc", "***"),
                ZoneOffset.UTC);
        assertTrue(rejected.contains("**Status:** Rejected"));
        assertTrue(rejected.contains("None of the options: too slow, token=***"), rejected);
        assertFalse(rejected.contains("abc"), "through the redaction");
    }

    @Test
    void aFileNameIsTheTitlesLettersCutAtAWord() {
        assertEquals("decision", DecisionRecord.slug("???"));
        assertEquals("какую-базу-взять", DecisionRecord.slug("Какую базу взять?"));
        assertEquals("a-b", DecisionRecord.slug("../a/..\\b\n"));
        String cut = DecisionRecord.slug("word ".repeat(40));
        assertTrue(cut.length() <= 60 && cut.endsWith("word"), cut);
    }
}
