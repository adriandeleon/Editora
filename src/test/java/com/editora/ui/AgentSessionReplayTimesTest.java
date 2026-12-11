package com.editora.ui;

import java.util.ArrayDeque;
import java.util.List;

import com.editora.session.TranscriptEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * An agent's replay of a chat carries no times: a replayed prompt takes back the time of the prompt it replaced, so its
 * hover row still says when it was sent (docs/agent-message-hover.md).
 */
class AgentSessionReplayTimesTest {

    private static TranscriptEvent.UserPrompt sent(String text, long at) {
        return TranscriptEvent.UserPrompt.sentAt(text, null, true, at);
    }

    @Test
    void aReplayedPromptTakesTheTimeOfTheKeptPromptWithItsText() {
        ArrayDeque<TranscriptEvent.UserPrompt> kept =
                new ArrayDeque<>(List.of(sent("one", 100), sent("two", 200), sent("one", 300), sent("three", 400)));
        assertEquals(100, AgentSession.replayedPromptTime(kept, "one"));
        assertEquals(200, AgentSession.replayedPromptTime(kept, " two\n"), "matched as stripped");
        assertEquals(400, AgentSession.replayedPromptTime(kept, "three"), "the second one was not replayed: skipped");
        assertEquals(
                TranscriptEvent.UNKNOWN_TIME,
                AgentSession.replayedPromptTime(kept, "one"),
                "used up: a skipped prompt's time is not taken by a later one");
        assertEquals(TranscriptEvent.UNKNOWN_TIME, AgentSession.replayedPromptTime(kept, "four"));
    }
}
