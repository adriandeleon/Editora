package com.editora.dap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The one record of how a debug session ended ({@link SessionEnd}). */
class SessionEndTest {

    @Test
    void theFirstReasonRecordedWins() {
        SessionEnd end = new SessionEnd();
        assertFalse(end.ended());
        assertTrue(end.record(SessionEnd.Reason.TERMINATED));
        assertFalse(end.record(SessionEnd.Reason.LOST, new IllegalStateException("closed")));
        assertEquals(SessionEnd.Reason.TERMINATED, end.outcome().reason());
        assertNull(end.outcome().error());
    }

    @Test
    void theEndIsHandedOutOnce() {
        SessionEnd end = new SessionEnd();
        assertNull(end.claimDelivery(), "nothing recorded yet");
        end.record(SessionEnd.Reason.LOST, new IllegalStateException("reset"));
        SessionEnd.Outcome told = end.claimDelivery();
        assertNotNull(told);
        assertEquals(SessionEnd.Reason.LOST, told.reason());
        assertEquals("reset", told.error().getMessage());
        assertNull(end.claimDelivery(), "told once");
    }

    @Test
    void aStoppedSessionIsNeverReportedAndNothingLaterIs() {
        SessionEnd end = new SessionEnd();
        end.record(SessionEnd.Reason.STOPPED);
        assertFalse(end.record(SessionEnd.Reason.LOST), "a transport closing after Stop is not the adapter lost");
        assertNull(end.claimDelivery());
    }
}
