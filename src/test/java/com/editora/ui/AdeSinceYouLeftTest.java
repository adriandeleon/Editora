package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TurnEvidence;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * H12's pure rules: what the Since you left line counts, and which finished turns are worth a notification (one whose
 * reply asks you something).
 */
class AdeSinceYouLeftTest {

    private static TranscriptEvent prompt(int turn) {
        return new TranscriptEvent.UserPrompt("prompt " + turn, null, false, turn, 0L);
    }

    private static TranscriptEvent files(String... names) {
        List<TranscriptEvent.FileChange> changes = new java.util.ArrayList<>();
        for (String n : names) {
            changes.add(new TranscriptEvent.FileChange(Path.of("/p", n), false, 1, 0));
        }
        return new TranscriptEvent.TurnFiles(1L, changes);
    }

    private static TranscriptEvent edit(String id) {
        return new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                id,
                "Edit Main.java",
                "edit",
                "completed",
                List.of(new AcpJson.Location("/p/Main.java", null)),
                "",
                null));
    }

    @Test
    void aChatNeverLeftOrUnchangedSaysNothing() {
        List<TranscriptEvent> entries = List.of(prompt(1), files("a"));
        assertNull(AdeSinceYouLeft.since(entries, -1, false, 1, false, "done", AdeSinceYouLeft.Waiting.NONE));
        assertNull(
                AdeSinceYouLeft.since(entries, 1, false, 1, false, "done", AdeSinceYouLeft.Waiting.NONE),
                "left after turn 1 ended, nothing since");
    }

    @Test
    void turnsThatEndedAndTheFilesTheyChangedAreCountedOnce() {
        List<TranscriptEvent> entries =
                List.of(prompt(1), files("old"), prompt(2), files("a", "b"), prompt(3), files("b", "c"));
        AdeSinceYouLeft.Summary s =
                AdeSinceYouLeft.since(entries, 1, false, 3, false, "done", AdeSinceYouLeft.Waiting.NONE);
        assertNotNull(s);
        assertEquals(2, s.ended());
        assertEquals(3, s.files(), "a, b and c; turn 1's file was before you left");
        assertFalse(s.working());
    }

    @Test
    void aTurnWhoseFilesAreStillBeingReadCountsByItsSummary() {
        // A turn's summary goes in as it ends; its TurnFiles only once its files were read off the FX thread. Shown
        // again in between, the line still says the turn changed files (the flake of AdeSinceYouLeftFxTest).
        TranscriptEvent.TurnActions none = new TranscriptEvent.TurnActions(() -> {}, () -> {}, () -> {}, () -> {});
        List<TranscriptEvent> unread = List.of(prompt(1), prompt(2), new TranscriptEvent.TurnSummary(7L, 2, none));
        AdeSinceYouLeft.Summary s =
                AdeSinceYouLeft.since(unread, 1, false, 2, false, "done", AdeSinceYouLeft.Waiting.NONE);
        assertNotNull(s);
        assertEquals(2, s.files(), "the summary's count while its files are read");
        assertTrue(AdeSinceYouLeft.text(s).contains(tr("ade.since.files", 2)));

        TranscriptEvent read = new TranscriptEvent.TurnFiles(
                7L,
                List.of(
                        new TranscriptEvent.FileChange(Path.of("/p", "a"), false, 1, 0),
                        new TranscriptEvent.FileChange(Path.of("/p", "a"), false, 1, 0)));
        List<TranscriptEvent> landed =
                List.of(prompt(1), prompt(2), new TranscriptEvent.TurnSummary(7L, 2, none), read);
        AdeSinceYouLeft.Summary after =
                AdeSinceYouLeft.since(landed, 1, false, 2, false, "done", AdeSinceYouLeft.Waiting.NONE);
        assertNotNull(after);
        assertEquals(1, after.files(), "once read, the distinct files replace the summary's count");
    }

    @Test
    void aTurnRunningWhenYouLeftCountsOnceItEnds() {
        List<TranscriptEvent> entries = List.of(prompt(1), files("a"));
        AdeSinceYouLeft.Summary s =
                AdeSinceYouLeft.since(entries, 1, true, 1, false, "done", AdeSinceYouLeft.Waiting.NONE);
        assertNotNull(s);
        assertEquals(1, s.ended());
        assertEquals(1, s.files());
        AdeSinceYouLeft.Summary still =
                AdeSinceYouLeft.since(entries, 1, true, 1, true, null, AdeSinceYouLeft.Waiting.NONE);
        assertNull(still, "still the same turn, still running: nothing new");
    }

    @Test
    void aNewTurnStillRunningOrSomethingWaitingIsWorthSaying() {
        List<TranscriptEvent> entries = List.of(prompt(1), prompt(2));
        AdeSinceYouLeft.Summary working =
                AdeSinceYouLeft.since(entries, 1, false, 2, true, null, AdeSinceYouLeft.Waiting.ANSWER);
        assertNotNull(working);
        assertEquals(0, working.ended());
        assertTrue(working.working());
        String text = AdeSinceYouLeft.text(working);
        assertTrue(text.contains(tr("ade.since.working")), text);
        assertTrue(text.contains(tr("ade.since.answer")), text);
    }

    @Test
    void theNewestTurnsChipIsNamed() {
        List<TranscriptEvent> entries = List.of(prompt(1), prompt(2), edit("e1"));
        AdeSinceYouLeft.Summary s =
                AdeSinceYouLeft.since(entries, 1, false, 2, false, "All done.", AdeSinceYouLeft.Waiting.NONE);
        assertNotNull(s);
        TurnEvidence.Verdict v = s.evidence();
        assertNotNull(v, "an edit with no check after it");
        assertEquals(TurnEvidence.Chip.NOT_VERIFIED, v.chip());
        assertTrue(AdeSinceYouLeft.text(s).contains(tr("ade.evidence.unverified")));
    }

    @Test
    void aFinishedTurnIsWorthANotificationOnlyWhenItAsksSomething() {
        assertTrue(AgentAttention.asksSomething("I changed it. Should I also update the tests?"));
        assertTrue(AgentAttention.asksSomething("Which one do you want: **A** or **B?**"));
        assertTrue(AgentAttention.asksSomething("Shall I go on?\n\n"));
        assertTrue(AgentAttention.asksSomething("要继续吗？"));
        assertTrue(AgentAttention.asksSomething("Did it say \"ready?\""));
        assertFalse(AgentAttention.asksSomething("Done. Tests pass."));
        assertFalse(AgentAttention.asksSomething("Why? Because it was broken. Fixed now."));
        assertFalse(AgentAttention.asksSomething(""));
        assertFalse(AgentAttention.asksSomething(null));
    }
}
