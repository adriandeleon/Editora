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

    private static final String ASKED = "# Plan\n\n1. Read\n2. Fix\n";

    @Test
    void aWrittenPlanWhoseApprovalIsAskedAfterIsMarkedAskedInItsPlace() {
        // Codex: the plan as a plan_update, then "Implement this plan?" with the same plan.
        TranscriptModel model = new TranscriptModel();
        Seen live = new Seen();
        model.attach(live);
        model.add(new TranscriptEvent.PlanText("p1", ASKED));
        model.add(new TranscriptEvent.PlanText("p2", "# Another plan"));
        model.planAsked(ASKED.strip()); // the request's text, as AdePlanApproval.planText gives it

        TranscriptEvent.PlanText asked = new TranscriptEvent.PlanText("p1", ASKED, true);
        assertEquals(List.of(asked, new TranscriptEvent.PlanText("p2", "# Another plan")), model.entries());
        assertEquals(asked, live.events.getLast(), "every view hears it is the request's now (before: shown twice)");
    }

    @Test
    void aPlanWrittenAfterItsApprovalWasAskedComesMarkedAsked() {
        // Claude Code: "Approve Plan" with the plan, then the plan approved as a plan_update, same text.
        TranscriptModel model = new TranscriptModel();
        model.planAsked(ASKED);
        model.add(new TranscriptEvent.PlanText("plan-mode", ASKED.strip() + "\r\n"));
        assertEquals(
                List.of(new TranscriptEvent.PlanText("plan-mode", ASKED.strip() + "\r\n", true)),
                model.entries(),
                "line ends and outer blank space do not make it another plan");

        // A plan nobody asked about, under the same id (Claude Code keeps one id), shows again.
        model.add(new TranscriptEvent.PlanText("plan-mode", "# Something else"));
        assertEquals(List.of(new TranscriptEvent.PlanText("plan-mode", "# Something else")), model.entries());

        model.clear();
        model.add(new TranscriptEvent.PlanText("p", ASKED));
        assertFalse(((TranscriptEvent.PlanText) model.entries().getFirst()).asked(), "a clear forgets what was asked");
    }

    @Test
    void anAskedPlanIsLoggedAsAskedAndTheHistoryListsItOnlyAsTheRequestsPlan() {
        TranscriptEvent.PlanText asked = new TranscriptEvent.PlanText("p1", ASKED, true);
        String line = TranscriptLog.line(asked, s -> s);
        assertNotNull(line);
        assertEquals(asked, TranscriptLog.parse(line));
        String plain = TranscriptLog.line(new TranscriptEvent.PlanText("p1", ASKED), s -> s);
        assertNotNull(plain);
        assertFalse(plain.contains("asked"), "a plan not asked about is written as before");

        ChatHistory history = ChatHistory.of(List.of(
                new TranscriptEvent.UserPrompt("Plan it", null, false),
                new TranscriptEvent.PlanText("p1", ASKED),
                asked));
        assertTrue(
                history.snapshot().artifacts().stream().noneMatch(a -> a.kind() == ChatHistory.Kind.PLAN),
                "its plan is listed as the request's");
    }
}
