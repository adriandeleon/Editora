package com.editora.github;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link PrWatchAnswer}: how a client's error is read, and the limits on what a snapshot keeps. */
class PrWatchAnswerTest {

    @Test
    void errorsAreClassified() {
        assertEquals(
                PrWatchAnswer.Outcome.PRIMARY_LIMIT,
                PrWatchAnswer.classify("GraphQL: API rate limit exceeded for user ID 123."));
        assertEquals(
                PrWatchAnswer.Outcome.PRIMARY_LIMIT,
                PrWatchAnswer.classify("HTTP 403: API rate limit exceeded for user ID 1. (https://api.github.com/x)"));
        assertEquals(
                PrWatchAnswer.Outcome.SECONDARY_LIMIT,
                PrWatchAnswer.classify("HTTP 403: You have exceeded a secondary rate limit."));
        assertEquals(PrWatchAnswer.Outcome.SECONDARY_LIMIT, PrWatchAnswer.classify("HTTP 429: Too Many Requests"));
        assertEquals(
                PrWatchAnswer.Outcome.SECONDARY_LIMIT,
                PrWatchAnswer.classify("glab: 429 Too Many Requests (HTTP 429)"));
        assertEquals(
                PrWatchAnswer.Outcome.FAILED,
                PrWatchAnswer.classify("run 42900 failed"),
                "a 429 inside another number is no limit");
        assertEquals(PrWatchAnswer.Outcome.GONE, PrWatchAnswer.classify("glab: 404 Not Found (HTTP 404)"));
        assertEquals(PrWatchAnswer.Outcome.FAILED, PrWatchAnswer.classify("dial tcp: lookup api.github.com"));
        assertEquals(PrWatchAnswer.Outcome.FAILED, PrWatchAnswer.classify(null));
    }

    @Test
    void aFailureAlwaysSaysSomething() {
        PrWatchAnswer a = PrWatchAnswer.failed("  ");
        assertEquals(PrWatchAnswer.Outcome.FAILED, a.outcome());
        assertEquals("no answer", a.error());
        assertNull(a.pr());
        assertEquals(0, a.resetAtMillis());
        assertEquals(
                42,
                PrWatchAnswer.failed("API rate limit exceeded").withReset(42).resetAtMillis());
        assertEquals(PrWatchAnswer.Outcome.GONE, PrWatchAnswer.gone("gone").outcome());
    }

    @Test
    void bodiesAreCut() {
        assertEquals("", PrWatchAnswer.cut(null));
        assertEquals("short", PrWatchAnswer.cut("short"));
        String cut = PrWatchAnswer.cut("x".repeat(PrWatchAnswer.MAX_BODY + 50));
        assertEquals(PrWatchAnswer.MAX_BODY, cut.length());
        assertTrue(cut.endsWith("…"));
    }

    @Test
    void aSnapshotIsImmutable() {
        PrWatchAnswer.Pr pr = new PrWatchAnswer.Pr(
                Forge.GITHUB,
                1,
                "",
                "Fix the parser",
                "me",
                3,
                1,
                PrWatchAnswer.State.MERGED,
                false,
                "a",
                "b",
                "h",
                "b",
                false,
                PrWatchAnswer.Mergeable.MERGEABLE,
                false,
                new java.util.ArrayList<>(),
                new java.util.ArrayList<>(),
                "me",
                "");
        assertThrows(UnsupportedOperationException.class, () -> pr.checks().add(null));
        assertEquals(false, pr.open(), "merged is not open");
        assertEquals(List.of(), pr.comments());
    }
}
