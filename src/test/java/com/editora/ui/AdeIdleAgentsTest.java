package com.editora.ui;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Which ADE chats let go of their agent: the idle delay, and the cap on live external agents (docs/ade-sessions.md). */
class AdeIdleAgentsTest {

    private final AtomicLong now = new AtomicLong(1_000);
    private final AdeIdleAgents idle = new AdeIdleAgents(now::get, 100, 2);

    private static AdeIdleAgents.ChatState live(String id) {
        return new AdeIdleAgents.ChatState(id, true, true, false, false, false);
    }

    @Test
    void anIdleChatIsReleasedOnceItsDelayRunsOut() {
        idle.touch("a");
        List<AdeIdleAgents.ChatState> chats = List.of(live("a"));
        now.addAndGet(99);
        assertEquals(List.of(), idle.toRelease(chats), "not before the delay");
        assertEquals(1, idle.untilNext(chats));
        now.addAndGet(1);
        assertEquals(List.of("a"), idle.toRelease(chats));
        assertEquals(0, idle.untilNext(chats));
    }

    @Test
    void aBusyWaitingShownOrStoppedChatIsNeverReleased() {
        List<AdeIdleAgents.ChatState> chats = List.of(
                new AdeIdleAgents.ChatState("busy", true, true, true, false, false),
                new AdeIdleAgents.ChatState("pending", true, true, false, true, false),
                new AdeIdleAgents.ChatState("viewed", true, true, false, false, true),
                new AdeIdleAgents.ChatState("stopped", false, true, false, false, false));
        idle.toRelease(chats); // first heard of now
        now.addAndGet(10_000);
        assertEquals(List.of(), idle.toRelease(chats));
        assertEquals(-1, idle.untilNext(chats), "nothing to wait for");
    }

    @Test
    void theDelayCountsFromWhenTheLastViewWent() {
        idle.seen(Set.of("a"));
        now.addAndGet(500); // shown all this time
        idle.seen(Set.of()); // hidden now
        now.addAndGet(50);
        assertEquals(List.of(), idle.toRelease(List.of(live("a"))), "hidden for 50 of 100");
        now.addAndGet(50);
        assertEquals(List.of("a"), idle.toRelease(List.of(live("a"))));
    }

    @Test
    void overTheCapTheLeastRecentlyUsedIdleExternalAgentsGoFirst() {
        idle.touch("old");
        now.addAndGet(10);
        idle.touch("mid");
        now.addAndGet(10);
        idle.touch("new");
        now.addAndGet(10);
        idle.touch("busy");
        idle.touch("editora");
        List<AdeIdleAgents.ChatState> chats = List.of(
                live("new"),
                live("old"),
                new AdeIdleAgents.ChatState("busy", true, true, true, false, false),
                live("mid"),
                new AdeIdleAgents.ChatState("editora", true, false, false, false, false));
        // Four external agents live, cap two: the two least recently used idle ones go; the busy one stays, and the
        // in-process Editora Agent is not counted.
        assertEquals(List.of("old", "mid"), idle.toRelease(chats));
    }

    @Test
    void theCapIsPassedRatherThanReleasingABusyChat() {
        List<AdeIdleAgents.ChatState> chats = List.of(
                new AdeIdleAgents.ChatState("a", true, true, true, false, false),
                new AdeIdleAgents.ChatState("b", true, true, false, true, false),
                new AdeIdleAgents.ChatState("c", true, true, false, false, true));
        assertEquals(List.of(), idle.toRelease(chats), "three live over a cap of two, none of them idle");
    }

    @Test
    void aChatReleasedForItsDelayCountsAgainstTheCapNoMore() {
        idle.touch("a");
        idle.touch("b");
        idle.touch("c");
        now.addAndGet(100);
        idle.touch("c"); // used again: only a and b are past the delay
        List<AdeIdleAgents.ChatState> chats = List.of(live("a"), live("b"), live("c"));
        assertEquals(List.of("a", "b"), idle.toRelease(chats), "c stays: one live is under the cap");
        idle.forget("c");
        assertEquals(List.of("a", "b"), idle.toRelease(chats), "a forgotten chat starts its delay again");
    }
}
