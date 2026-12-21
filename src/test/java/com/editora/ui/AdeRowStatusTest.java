package com.editora.ui;

import com.editora.agent.AcpJson;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The status a chat's row shows once a prompt's turn ended ({@link AdeChatLifecycle#rowStatus}). */
class AdeRowStatusTest {

    @Test
    void aTurnThatEndsWithABackgroundCommandRunningStillShowsWorking() {
        AcpJson.Background command = new AcpJson.Background(1, false);
        assertEquals(SessionRecord.Status.WORKING, AdeChatLifecycle.rowStatus(SessionRecord.Status.DONE, command));
        assertEquals(
                SessionRecord.Status.DONE,
                AdeChatLifecycle.rowStatus(SessionRecord.Status.DONE, AcpJson.Background.NONE));
        assertEquals(
                SessionRecord.Status.FAILED,
                AdeChatLifecycle.rowStatus(SessionRecord.Status.FAILED, command),
                "a failure says so");
        assertEquals(
                SessionRecord.Status.IDLE,
                AdeChatLifecycle.rowStatus(SessionRecord.Status.IDLE, command),
                "a stopped turn too");
    }
}
