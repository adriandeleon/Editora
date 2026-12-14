package com.editora.session;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A plan the agent wrote in Markdown ({@link TranscriptEvent.PlanText}, from {@code plan_update}): one entry where it
 * first came, its text the latest; kept in the chat's log and its history as that one plan, however many times the
 * agent rewrote it.
 */
class TranscriptPlanTextTest {

    private static final TranscriptEvent.PlanText FIRST = new TranscriptEvent.PlanText("p1", "# Fix\n\n1. Read");
    private static final TranscriptEvent.PlanText WHOLE =
            new TranscriptEvent.PlanText("p1", "# Fix\n\n1. Read\n2. Fix the bug");

    /** Records what a view is told, in order. */
    private static final class Seen implements TranscriptView {
        final java.util.ArrayList<TranscriptEvent> events = new java.util.ArrayList<>();

        @Override
        public void apply(TranscriptEvent event) {
            events.add(event);
        }
    }

    @Test
    void aRewrittenPlanIsOneEntryInItsFirstPlaceWithItsLatestText() {
        TranscriptModel model = new TranscriptModel();
        Seen live = new Seen();
        model.attach(live);
        model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
        model.add(FIRST);
        model.add(new TranscriptEvent.AgentText("Planned."));
        model.add(WHOLE);

        List<TranscriptEvent> entries = model.entries();
        assertEquals(3, entries.size(), "the prompt, the plan, the reply: " + entries);
        assertEquals(WHOLE, entries.get(1), "the plan, rewritten, in its first place");
        assertTrue(live.events.contains(FIRST) && live.events.contains(WHOLE), "a view hears each rewrite");

        Seen late = new Seen();
        model.attach(late);
        assertEquals(
                1,
                late.events.stream()
                        .filter(e -> e instanceof TranscriptEvent.PlanText)
                        .count());
        assertTrue(late.events.contains(WHOLE), "a view attached later hears the plan once, as it is now");

        model.add(new TranscriptEvent.PlanRemoved("p1"));
        assertTrue(model.entries().contains(new TranscriptEvent.PlanRemoved("p1")));

        model.clear();
        model.add(new TranscriptEvent.PlanText("p1", "Again"));
        assertEquals(List.of(new TranscriptEvent.PlanText("p1", "Again")), model.entries(), "a clear forgets the plan");
    }

    @Test
    void theLogKeepsAPlanAndItsRemovalAndReadsThemBack() {
        String line = TranscriptLog.line(WHOLE, s -> s);
        assertNotNull(line);
        assertEquals(WHOLE, TranscriptLog.parse(line));
        String removed = TranscriptLog.line(new TranscriptEvent.PlanRemoved("p1"), s -> s);
        assertNotNull(removed);
        assertEquals(new TranscriptEvent.PlanRemoved("p1"), TranscriptLog.parse(removed));
        assertTrue(TranscriptLog.keeps(WHOLE));
        assertFalse(TranscriptLog.keeps(new TranscriptEvent.PlanText("p1", "  ")), "an empty plan is not kept");
        assertNull(TranscriptLog.parse("{\"type\":\"planText\",\"text\":\"no id\"}"));

        String redacted =
                TranscriptLog.line(new TranscriptEvent.PlanText("p", "token sk-123"), s -> s.replace("sk-123", "***"));
        assertNotNull(redacted);
        assertFalse(redacted.contains("sk-123"), "a plan's text goes through the redaction as a reply's does");
    }

    @Test
    void theHistoryListsARewrittenPlanOnceAsItIsNow() {
        ChatHistory history = ChatHistory.of(List.of(
                new TranscriptEvent.UserPrompt("Plan it", null, false),
                FIRST,
                WHOLE,
                new TranscriptEvent.PlanText("p2", "# Another")));
        List<ChatHistory.Artifact> plans = history.snapshot().artifacts().stream()
                .filter(a -> a.kind() == ChatHistory.Kind.PLAN)
                .toList();
        assertEquals(2, plans.size(), plans.toString());
        assertEquals("Fix", plans.get(0).name());
        assertEquals(WHOLE.markdown(), plans.get(0).text());
        assertEquals(1, plans.get(0).turn());
        assertEquals("Another", plans.get(1).name());
    }
}
