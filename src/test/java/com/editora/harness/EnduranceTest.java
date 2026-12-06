package com.editora.harness;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnduranceTest {

    @Test
    void failuresThatPassAreToldFromOnesThatDoNot() {
        assertEquals(Endurance.Kind.TRANSIENT, Endurance.classify(429, "HTTP 429: Rate limit reached."));
        assertEquals(Endurance.Kind.TRANSIENT, Endurance.classify(503, "HTTP 503: Server overloaded."));
        assertEquals(Endurance.Kind.TRANSIENT, Endurance.classify(529, ""));
        assertEquals(Endurance.Kind.OTHER, Endurance.classify(401, "HTTP 401: Authentication failed."));
        assertEquals(Endurance.Kind.OTHER, Endurance.classify(400, "HTTP 400: Invalid tool schema."));
        assertEquals(
                Endurance.Kind.CONTEXT_FULL,
                Endurance.classify(400, "This model's maximum context length is 65536 tokens. However, you requested"));
        assertEquals(Endurance.Kind.CONTEXT_FULL, Endurance.classify(413, "prompt is too long"));
        assertEquals(Endurance.Kind.CONTEXT_FULL, Endurance.classify(400, "error: context_length_exceeded"));
    }

    @Test
    void theWaitDoublesFollowsRetryAfterAndIsCapped() {
        assertEquals(1_000, Endurance.waitMillis(1, null, 1_000));
        assertEquals(2_000, Endurance.waitMillis(2, null, 1_000));
        assertEquals(4_000, Endurance.waitMillis(3, null, 1_000));
        assertEquals(7_000, Endurance.waitMillis(1, 7_000L, 1_000), "the provider's Retry-After wins");
        assertEquals(Endurance.MAX_WAIT_MILLIS, Endurance.waitMillis(1, 600_000L, 1_000));
        assertEquals(Endurance.MAX_WAIT_MILLIS, Endurance.waitMillis(30, null, 1_000));
        assertEquals(2_500L, Endurance.retryAfterMillis("2.5"));
        assertNull(Endurance.retryAfterMillis("Wed, 21 Oct 2026 07:28:00 GMT"));
        assertNull(Endurance.retryAfterMillis(null));
    }

    @Test
    void theAgentsOwnNotesAreMarkedAndCallsKeyedBySubstance() {
        assertTrue(Endurance.isNote(Endurance.CONTINUE));
        assertTrue(Endurance.isNote(Endurance.ANSWER_NOW));
        assertFalse(Endurance.isNote("continue please"));
        assertEquals("", EditoraAgent.shownPrompt(Endurance.CONTINUE), "a replay does not show it as a prompt");
        assertEquals(
                Endurance.callKey("read_file", "{\"path\": \"A.java\"}"),
                Endurance.callKey("read_file", " {\"path\":  \"A.java\"} "));
        assertTrue(Endurance.loopNote(4).contains("4 times"));
    }
}
