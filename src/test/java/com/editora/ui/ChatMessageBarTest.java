package com.editora.ui;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Locale;

import com.editora.session.TranscriptEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What a chat message's hover row says about when it was sent (docs/agent-message-hover.md). */
class ChatMessageBarTest {

    private static final ZoneId UTC = ZoneOffset.UTC;

    private static long at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 12, day, hour, minute)
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli();
    }

    @Test
    void todaysMessageShowsItsTimeAndAnOlderOneItsDateToo() {
        long now = at(11, 18, 0);
        // CLDR puts a narrow no-break space before AM/PM.
        assertEquals("4:40\u202fPM", ChatMessageBar.timeText(at(11, 16, 40), now, UTC, Locale.US), "sent today");
        assertEquals(
                "16:40", ChatMessageBar.timeText(at(11, 16, 40), now, UTC, Locale.GERMANY), "in the locale's form");
        assertEquals(
                "12/9/26, 4:40\u202fPM", ChatMessageBar.timeText(at(9, 16, 40), now, UTC, Locale.US), "another day");
        assertEquals(
                "12/10/26, 11:59\u202fPM",
                ChatMessageBar.timeText(at(10, 23, 59), at(11, 0, 1), UTC, Locale.US),
                "yesterday is another day, however close");
    }

    @Test
    void aMessageWhoseTimeIsNotKnownShowsNone() {
        long now = at(11, 18, 0);
        assertEquals("", ChatMessageBar.timeText(TranscriptEvent.UNKNOWN_TIME, now, UTC, Locale.US));
        assertEquals("", ChatMessageBar.timeText(TranscriptEvent.NOW, now, UTC, Locale.US), "never stamped");
    }
}
