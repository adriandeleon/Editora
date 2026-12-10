package com.editora.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Which of an ADE window's chats let go of their agent (docs/ade-sessions.md, "Idle release"; ade-plan.md, "One
 * {@code AcpClient} per live session; idle sessions release their agent and resume from the log").
 *
 * <p>A chat may be released when its agent runs, no turn runs, no permission request waits and neither side of the
 * middle column shows it. It is released once it has been so for {@link #IDLE_DELAY_NANOS}. Over {@link
 * #LIVE_EXTERNAL_CAP} live external agents (an agent the editor runs as a process of its own, not the in-process
 * Editora Agent), the least recently used releasable ones go at once, until the count is back under the cap or none is
 * left to release: a busy, waiting or shown chat is never released, so the cap may be passed while they are.
 *
 * <p>The IDE has no idle machinery for agents to reuse (its one chat per window runs until it is replaced); the
 * language servers' idle eviction ({@code com.editora.lsp.SessionTable}) is per server and per window. Pure apart from
 * {@code clock}, so a test drives it with a clock of its own. FX thread.
 */
final class AdeIdleAgents {

    /** How long a chat stays idle, unseen, before its agent is released. A constant: the plan names no setting. */
    static final long IDLE_DELAY_NANOS = TimeUnit.MINUTES.toNanos(10);

    /**
     * The most external agents a window keeps live while some are idle. Six covers the plan's "five sessions on two
     * projects" with all of them live; the sixth is the one just opened.
     */
    static final int LIVE_EXTERNAL_CAP = 6;

    /** What a chat is now, as far as releasing its agent goes. */
    record ChatState(String id, boolean live, boolean external, boolean busy, boolean pending, boolean viewed) {
        /** Whether its agent may be released now: it runs, and nothing needs it. */
        boolean releasable() {
            return live && !busy && !pending && !viewed;
        }
    }

    private final LongSupplier clock;
    private final long delayNanos;
    private final int cap;
    /** When each chat was last used: shown, hidden, a turn begun or ended, a request answered. */
    private final Map<String, Long> lastUsed = new HashMap<>();
    /** The chats shown when {@link #seen} was last told: a chat that leaves the screen is used as it goes. */
    private Set<String> viewed = Set.of();

    AdeIdleAgents(LongSupplier clock) {
        this(clock, IDLE_DELAY_NANOS, LIVE_EXTERNAL_CAP);
    }

    AdeIdleAgents(LongSupplier clock, long delayNanos, int cap) {
        this.clock = clock;
        this.delayNanos = delayNanos;
        this.cap = cap;
    }

    /** Chat {@code id} was used now: its idle delay starts again. */
    void touch(String id) {
        lastUsed.put(id, clock.getAsLong());
    }

    /** Chat {@code id} left the window (archived, deleted): nothing is kept of it. */
    void forget(String id) {
        lastUsed.remove(id);
    }

    /**
     * The chats shown now are {@code shown}: each of them, and each that was shown and is not any more, is used now.
     * The idle delay of a chat therefore counts from when the last view of it went.
     */
    void seen(Set<String> shown) {
        for (String id : shown) {
            touch(id);
        }
        for (String id : viewed) {
            if (!shown.contains(id)) {
                touch(id);
            }
        }
        viewed = Set.copyOf(shown);
    }

    private long usedAt(String id, long now) {
        return lastUsed.computeIfAbsent(id, k -> now); // first heard of now: its delay starts now
    }

    /**
     * The chats whose agents go now, in the order to release them: each releasable one idle for the delay, then,
     * while more than the cap of external agents would stay live, the least recently used releasable external ones.
     */
    List<String> toRelease(List<ChatState> chats) {
        long now = clock.getAsLong();
        List<String> out = new ArrayList<>();
        Set<String> going = new HashSet<>();
        int external = 0;
        for (ChatState c : chats) {
            boolean expired = c.releasable() && now - usedAt(c.id(), now) >= delayNanos;
            if (expired) {
                out.add(c.id());
                going.add(c.id());
            } else if (c.live() && c.external()) {
                external++;
            }
        }
        if (external <= cap) {
            return out;
        }
        List<ChatState> lru = new ArrayList<>();
        for (ChatState c : chats) {
            if (c.releasable() && c.external() && !going.contains(c.id())) {
                lru.add(c);
            }
        }
        lru.sort(Comparator.comparingLong(c -> usedAt(c.id(), now)));
        for (ChatState c : lru) {
            if (external <= cap) {
                break;
            }
            out.add(c.id());
            external--;
        }
        return out;
    }

    /** Nanoseconds until the next releasable chat's idle delay runs out (0: now); -1 when none is releasable. */
    long untilNext(List<ChatState> chats) {
        long now = clock.getAsLong();
        long next = -1;
        for (ChatState c : chats) {
            if (c.releasable()) {
                long left = Math.max(0, delayNanos - (now - usedAt(c.id(), now)));
                next = next < 0 ? left : Math.min(next, left);
            }
        }
        return next;
    }
}
