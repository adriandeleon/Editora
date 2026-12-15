package com.editora.ui;

import java.util.List;

import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fork from here (H10): where a copied conversation ends, and the note an agent that copies none gets instead. */
class AdeForkAtTest {

    private static final String M1 = "11111111-1111-1111-1111-111111111111";
    private static final String M2 = "22222222-2222-2222-2222-222222222222";

    @Test
    void aTurnEndsAtTheLastMessageBeforeTheNextPromptAndTheLatestAtTheLastOneOnceItEnds() {
        TranscriptModel model = new TranscriptModel();
        model.add(new TranscriptEvent.UserPrompt("one", null, false));
        model.add(new TranscriptEvent.MessageMark(M1));
        model.add(new TranscriptEvent.UserPrompt("two", null, false));
        model.add(new TranscriptEvent.Busy(true));
        model.add(new TranscriptEvent.MessageMark(M2));

        assertEquals(M1, model.endPoint(1));
        assertNull(model.endPoint(2), "turn 2 still runs");
        model.add(new TranscriptEvent.Busy(false));
        assertEquals(M2, model.endPoint(2));
        assertNull(model.endPoint(3), "no such turn");
        assertNull(model.endPoint(0));
    }

    @Test
    void aTurnWithNoMessageNamedHasNoEndPoint() {
        TranscriptModel model = new TranscriptModel();
        model.add(new TranscriptEvent.UserPrompt("one", null, false)); // an ACP agent names none
        model.add(new TranscriptEvent.UserPrompt("two", null, false));
        assertNull(model.endPoint(1));
        assertNull(model.endPoint(2));
    }

    private static List<TranscriptEvent> chat() {
        TranscriptModel model = new TranscriptModel();
        model.add(new TranscriptEvent.UserPrompt("Fix A", null, false));
        model.add(new TranscriptEvent.AgentText("Fixed "));
        model.add(new TranscriptEvent.AgentText("A."));
        model.add(new TranscriptEvent.UserPrompt("Fix B", null, false));
        model.add(new TranscriptEvent.AgentText("Fixed B."));
        model.add(new TranscriptEvent.UserPrompt("Fix C", null, false));
        model.add(new TranscriptEvent.AgentText("Fixed C."));
        return model.entries();
    }

    @Test
    void theNoteHoldsThePromptsAndRepliesUpToTheTurnOldestFirst() {
        String note = AdeForkAt.note(chat(), 2, "Fixes");
        assertEquals(
                tr("ade.fork.agent.note", "Fixes", 2) + "\n"
                        + "<user>Fix A</user>\n<agent>Fixed A.</agent>\n<user>Fix B</user>\n<agent>Fixed B.</agent>",
                note);
        assertFalse(note.contains("Fix C"), "the turn after the fork is not the fork's");
    }

    @Test
    void turnsARewindTookBackAreLeftOut() {
        TranscriptModel model = new TranscriptModel();
        model.add(new TranscriptEvent.UserPrompt("Fix A", null, false));
        model.add(new TranscriptEvent.AgentText("Fixed A."));
        model.add(new TranscriptEvent.UserPrompt("Wrong turn", null, false));
        model.add(new TranscriptEvent.AgentText("Oops."));
        model.add(new TranscriptEvent.Rewound(2, 2, "rewound"));
        model.add(new TranscriptEvent.UserPrompt("Fix B", null, false));
        model.add(new TranscriptEvent.AgentText("Fixed B."));
        String text = AdeForkAt.conversation(model.entries(), 3);
        assertEquals("<user>Fix A</user>\n<agent>Fixed A.</agent>\n<user>Fix B</user>\n<agent>Fixed B.</agent>", text);
    }

    @Test
    void aLongConversationKeepsItsEndFromAWholeLine() {
        TranscriptModel model = new TranscriptModel();
        for (int i = 1; i <= 200; i++) {
            model.add(new TranscriptEvent.UserPrompt("Prompt number " + i, null, false));
            model.add(new TranscriptEvent.AgentText("Reply number " + i + " " + "x".repeat(40)));
        }
        String note = AdeForkAt.note(model.entries(), 200, "Long");
        assertTrue(note.startsWith(tr("ade.fork.agent.noteCut", "Long", 200) + "\n<"), note.substring(0, 200));
        assertTrue(note.endsWith("</agent>"), "the end is kept");
        assertTrue(note.contains("Prompt number 200"));
        assertFalse(note.contains("Prompt number 1</user>"), "the start is cut");
        assertTrue(note.length() <= AdeForkAt.NOTE_CHARS + 400, "capped: " + note.length());
    }

    @Test
    void anEmptyTranscriptGivesNoNote() {
        assertEquals("", AdeForkAt.note(List.of(), 1, "Empty"));
    }
}
