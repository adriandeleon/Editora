package com.editora.ui;

import java.util.List;

import com.editora.session.TranscriptEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What a closed session's agent said last, from its log (C13): the one an objective is handed to reads it. */
class AdeChatLogsTest {

    @Test
    void theLastReplyIsTheNewestTurnsAlone() {
        TranscriptEvent ask = new TranscriptEvent.UserPrompt("go on", null, false);
        TranscriptEvent first = new TranscriptEvent.AgentText("first");
        TranscriptEvent last = new TranscriptEvent.AgentText("last");
        TranscriptEvent line = new TranscriptEvent.Line("Handed the objective off");

        assertEquals("last", AdeChatLogs.lastReply(List.of(ask, first, ask, last, line)));
        assertEquals("", AdeChatLogs.lastReply(List.of(ask, first, ask, line)), "it said nothing in its last turn");
        assertEquals("", AdeChatLogs.lastReply(List.of()));
    }
}
