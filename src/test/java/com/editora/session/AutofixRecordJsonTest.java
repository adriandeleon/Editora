package com.editora.session;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A chat's optional {@code autofix} field in the session index (docs/ade-autofix.md, "Stored", D10): written only when
 * it holds something, read back as written, left out by an older reader's record with no harm, and the switch's
 * transitions.
 */
class AutofixRecordJsonTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static SessionRecord chat() {
        return SessionRecord.create("claude", "/work/p", "Fix the parser", 1L).withPullRequest(12, "github");
    }

    @Test
    void aSwitchThatIsOnRoundTripsWithEverythingHandled() throws Exception {
        AutofixRecord a = AutofixRecord.OFF
                .withIgnoredChecks(List.of("codecov/*"))
                .turnedOn(1_700_000_000_000L)
                .withHandled("abc", List.of("build", "spotless"), "def", "base1", "c7", "2026-12-11T09:00:00Z")
                .withTurns(List.of(1L, 2L), "build", 2)
                .withState(AutofixRecord.State.HELD, "ade.autofix.held.dirty", List.of("3"));
        SessionRecord r = chat().withAutofix(a);
        ObjectNode written = SessionCatalogJson.writeRecord(r);
        JsonNode json = MAPPER.readTree(MAPPER.writeValueAsString(written));
        assertTrue(json.has("autofix"));
        assertEquals("held", json.path("autofix").path("state").asText());
        SessionRecord back = SessionCatalogJson.readRecord(json);
        assertNotNull(back);
        assertEquals(a, back.autofix());
        assertTrue(back.autofixOn());
        assertEquals(r, back);
    }

    @Test
    void nothingWorthKeepingIsLeftOut() {
        SessionRecord r = chat().withAutofix(
                        AutofixRecord.OFF.turnedOn(5).turnedOff(AutofixRecord.State.WATCHING, "", List.of()));
        assertNull(r.autofix(), "off by hand, nothing kept");
        assertFalse(SessionCatalogJson.writeRecord(r).has("autofix"));
        assertFalse(SessionCatalogJson.writeRecord(chat()).has("autofix"));
    }

    @Test
    void aStopKeepsItsReasonAndTheIgnoredChecksStay() throws Exception {
        AutofixRecord stopped = AutofixRecord.OFF
                .turnedOn(5)
                .turnedOff(AutofixRecord.State.STOPPED, "ade.autofix.stopped.merged", List.of());
        SessionRecord r = chat().withAutofix(stopped);
        SessionRecord back = SessionCatalogJson.readRecord(
                MAPPER.readTree(MAPPER.writeValueAsString(SessionCatalogJson.writeRecord(r))));
        assertNotNull(back);
        assertEquals("ade.autofix.stopped.merged", back.autofix().reason());
        assertFalse(back.autofixOn());

        AutofixRecord ignoring = AutofixRecord.OFF.withIgnoredChecks(List.of("lint"));
        assertTrue(ignoring.worthKeeping());
        assertEquals(List.of("lint"), ignoring.turnedOn(9).ignoredChecks(), "turning it on keeps what is ignored");
    }

    @Test
    void aMalformedOrUnknownFieldReadsAsOff() throws Exception {
        assertNull(SessionCatalogJson.readAutofix(null));
        assertNull(SessionCatalogJson.readAutofix(MAPPER.readTree("\"on\"")));
        assertNull(SessionCatalogJson.readAutofix(MAPPER.readTree("{\"on\":false}")));
        AutofixRecord a = SessionCatalogJson.readAutofix(MAPPER.readTree(
                "{\"on\":true,\"state\":\"sleeping\",\"turns\":[\"x\",-1,3],\"reasonArgs\":[1,\"a\"]}"));
        assertNotNull(a);
        assertEquals(AutofixRecord.State.WATCHING, a.state(), "an unknown state reads as watching");
        assertEquals(List.of(3L), a.turns());
        assertEquals(List.of("a"), a.reasonArgs());
    }

    @Test
    void anIndexWithTheFieldStillReadsWhereItIsMissing() throws Exception {
        // An older build's chat has no autofix: it reads as off. A newer build's index read by an older one drops the
        // field, which turns Auto-fix off (D10): nothing else of the chat changes.
        ObjectNode written = SessionCatalogJson.writeRecord(chat().withAutofix(AutofixRecord.OFF.turnedOn(5)));
        written.remove("autofix");
        SessionRecord back = SessionCatalogJson.readRecord(written);
        assertNotNull(back);
        assertNull(back.autofix());
        assertEquals(12, back.prNumber());
    }

    @Test
    void theStatesHaveTheirIds() {
        for (AutofixRecord.State s : AutofixRecord.State.values()) {
            assertEquals(s, AutofixRecord.State.parse(s.id()));
        }
        assertEquals(AutofixRecord.State.WATCHING, AutofixRecord.State.parse(null));
    }
}
