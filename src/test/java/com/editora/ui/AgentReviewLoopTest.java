package com.editora.ui;

import java.util.List;

import com.editora.config.AgentSessionHistory;
import com.editora.config.ReviewAuthor;
import com.editora.config.ReviewThread;
import com.editora.review.ReviewAnchors;
import com.editora.review.ReviewThreads;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The agent review loop and attention (docs/harness-ui-comparison-2026-12-06.md, items 1–3): which review threads
 * wait for the agent, when another window's agent is worth a notification, and which chat Next and Previous open.
 * Pure.
 */
class AgentReviewLoopTest {

    private final ReviewThreads ops = new ReviewThreads(() -> 1L);

    private List<ReviewThread> started(ReviewAuthor author) {
        return ops.start(
                List.of(),
                ReviewThreads.Start.onFile("A.java", ReviewAnchors.capture("a\nb\n", 0, 0)),
                author,
                "Why?",
                null);
    }

    @Test
    void aThreadWaitsForTheAgentWhileItIsOpenAndTheLastWordIsYours() {
        List<ReviewThread> yours = started(ReviewAuthor.user());
        assertTrue(ReviewCoordinator.waitsForAgent(yours.get(0)));
        String id = yours.get(0).id();
        List<ReviewThread> answered = ops.reply(yours, id, ReviewAuthor.agent("Editora Agent"), "Fixed.", null);
        assertFalse(ReviewCoordinator.waitsForAgent(answered.get(0)), "the agent had the last word");
        List<ReviewThread> again = ops.reply(answered, id, ReviewAuthor.user(), "Not quite.", null);
        assertTrue(ReviewCoordinator.waitsForAgent(again.get(0)), "you replied: it waits again");
        assertFalse(ReviewCoordinator.waitsForAgent(ops.resolve(again, id, null).get(0)), "resolved");
        assertFalse(
                ReviewCoordinator.waitsForAgent(
                        started(ReviewAuthor.agent("Claude Code")).get(0)),
                "an agent's own finding is not sent back to it");
    }

    @Test
    void anotherWindowsAgentIsWorthANoticeWhenItAsksOrFinishesAndOnlyThen() {
        var working = AgentActivity.State.WORKING;
        var needsYou = AgentActivity.State.NEEDS_YOU;
        assertEquals(AgentAttention.Notice.NEEDS_YOU, AgentAttention.notice(working, needsYou, false));
        assertEquals(AgentAttention.Notice.DONE, AgentAttention.notice(working, null, false));
        assertEquals(AgentAttention.Notice.DONE, AgentAttention.notice(needsYou, null, false));
        assertNull(AgentAttention.notice(null, working, false), "starting a turn is no news");
        assertNull(AgentAttention.notice(needsYou, working, false), "answered: back to work");
        assertNull(AgentAttention.notice(needsYou, needsYou, false), "asked once, said once");
        assertNull(AgentAttention.notice(null, null, false));
        assertNull(AgentAttention.notice(working, needsYou, true), "the window has the focus: you see it");
        assertNull(AgentAttention.notice(working, null, true));

        AgentAttention attention = new AgentAttention();
        assertNull(attention.next(working, false));
        assertEquals(AgentAttention.Notice.NEEDS_YOU, attention.next(needsYou, false));
        assertNull(attention.next(needsYou, false), "the same question again");
        assertNull(attention.next(working, true));
        assertEquals(AgentAttention.Notice.DONE, attention.next(null, false));
    }

    @Test
    void nextAndPreviousChatWalkTheListAsShownAndStopAtItsEnds() {
        List<AgentSessionHistory.Entry> rows = List.of(entry("c"), entry("b"), entry("a"));
        assertEquals("a", AgentSessionsSidebar.neighbour(rows, "b", 1).sessionId());
        assertEquals("c", AgentSessionsSidebar.neighbour(rows, "b", -1).sessionId());
        assertNull(AgentSessionsSidebar.neighbour(rows, "a", 1), "the oldest is the last");
        assertNull(AgentSessionsSidebar.neighbour(rows, "c", -1), "the newest is the first");
        assertEquals("c", AgentSessionsSidebar.neighbour(rows, null, 1).sessionId(), "from a new chat: the newest");
        assertEquals("c", AgentSessionsSidebar.neighbour(rows, "gone", 1).sessionId(), "filtered out: the newest");
        assertNull(AgentSessionsSidebar.neighbour(rows, null, -1));
        assertNull(AgentSessionsSidebar.neighbour(List.of(), null, 1));
    }

    private static AgentSessionHistory.Entry entry(String id) {
        return new AgentSessionHistory.Entry(id, "/p", id, 0L, "editora");
    }
}
