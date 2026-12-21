package com.editora.ui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

import javafx.animation.PauseTransition;
import javafx.util.Duration;

import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An ADE window's idle release (docs/ade-sessions.md, "Idle release"): which chats run here let go of their agent
 * while idle, and over the cap of live external agents; the timer that does it; and which chats it released, so they
 * resume keeping their transcript. The decisions are {@link AdeIdleAgents}'s. FX thread.
 */
final class AdeIdleRelease {
    /** Which chats let go of their agent while idle, and over the cap. */
    private AdeIdleAgents idle = new AdeIdleAgents(System::nanoTime);
    /** Runs {@link #release} when the next idle chat's delay runs out. */
    private final PauseTransition timer = new PauseTransition();
    /** The chats whose agent was released while idle: they resume keeping their transcript, and send what waits. */
    private final Set<String> released = new HashSet<>();

    private final Map<String, AdeChat> chats;

    /**
     * Whether a chat's agent has a debug session of its own alive (docs/ade-debugger.md, decision 8): such a chat is
     * not released, as its agent reads that session on its next turn. None by default.
     */
    private java.util.function.Predicate<AdeChat> debugging = c -> false;

    private final AdeSides sides;
    private final BooleanSupplier disposed;

    /** {@code chats} is the window's own map, by record id; {@code disposed} tells when the window has gone. */
    AdeIdleRelease(Map<String, AdeChat> chats, AdeSides sides, BooleanSupplier disposed) {
        this.chats = chats;
        this.sides = sides;
        this.disposed = disposed;
        timer.setOnFinished(e -> release());
    }

    /** Sets what says whether a chat's agent has a debug session of its own alive. */
    void setDebugging(java.util.function.Predicate<AdeChat> debugging) {
        this.debugging = debugging;
    }

    /** What the shown chats or a chat's turn changed: the shown ones are used now, and the timer is set again. */
    void changed() {
        if (disposed.getAsBoolean()) {
            return;
        }
        Set<String> shown = new HashSet<>();
        if (sides.focused.shownId != null) {
            shown.add(sides.focused.shownId);
        }
        String other = sides.otherShownId();
        if (other != null) {
            shown.add(other);
        }
        idle.seen(shown);
        arm();
    }

    /** Chat {@code id}'s turn (or resume) began or ended, or it asks you: it was used now. */
    void touch(String id) {
        idle.touch(id);
    }

    /** Chat {@code id} left the window, or runs elsewhere: nothing about it is kept. */
    void forget(String id) {
        idle.forget(id);
        released.remove(id);
    }

    /** Whether chat {@code id}'s agent was released while idle. */
    boolean isReleased(String id) {
        return released.contains(id);
    }

    /** Chat {@code id} counts as released again: a resume that failed still keeps what it shows. */
    void markReleased(String id) {
        released.add(id);
    }

    /** Chat {@code id} runs again, whoever started it; true when it had been released. */
    boolean unmarkReleased(String id) {
        return released.remove(id);
    }

    /** The window closes: the timer stops. */
    void stop() {
        timer.stop();
    }

    /** Sets the timer for the next idle chat whose delay runs out; stops it when none waits. */
    private void arm() {
        long wait = idle.untilNext(states());
        timer.stop();
        if (wait >= 0) {
            timer.setDuration(Duration.millis((double) Math.max(1, wait / 1_000_000)));
            timer.playFromStart();
        }
    }

    /** What each chat run here is now, for {@link AdeIdleAgents}. */
    private List<AdeIdleAgents.ChatState> states() {
        List<AdeIdleAgents.ChatState> out = new ArrayList<>();
        for (AdeChat c : chats.values()) {
            AgentSession s = c.session;
            if (s != null) {
                TranscriptModel t = s.transcript();
                out.add(new AdeIdleAgents.ChatState(
                        c.id,
                        s.hasClient(),
                        !s.agent().inProcess(),
                        t.busy(),
                        // A plan waiting for Implement needs this agent too (ADE review 2026-12-10, L3), and so does a
                        // subagent still at work after its turn ended (a background one: docs/ade-side-sessions.md).
                        // A debug session the chat's agent started lives (decision 8): it reads it next turn. A
                        // background command, or a turn the agent started itself, ends with the agent: kept too.
                        t.pendingPermissions() > 0
                                || t.planWaits()
                                || t.activeRuns() > 0
                                || s.background().active()
                                || debugging.test(c),
                        sides.showing(c.id)));
            }
        }
        return out;
    }

    /**
     * Releases the agent of each chat idle past the delay, and over the cap of live external agents the least
     * recently used idle ones: the process ends, the transcript and the catalog record stay, and opening the chat or
     * sending it a prompt resumes it from the agent's log. A busy, waiting or shown chat is never released. FX thread.
     */
    void release() {
        if (disposed.getAsBoolean()) {
            return;
        }
        for (String id : idle.toRelease(states())) {
            AdeChat chat = chats.get(id);
            AgentSession s = chat == null ? null : chat.session;
            if (s != null && s.hasClient()) {
                released.add(id);
                s.dispose(); // the record keeps its status: an idle chat is not a failed one
                com.editora.browser.ChatBrowsers.chatEnded(id); // its browser tab closes too (docs/ade-browser.md)
                s.transcript().add(new TranscriptEvent.Line(tr("ade.session.released")));
            }
        }
        arm();
    }

    /**
     * Release in a session's Activity (T6 of docs/ade-ide-tools.md): what chat {@code id} holds while idle let go of
     * now, as {@link #release} does past the delay. Its agent ends and its browser tab closes; the transcript and the
     * catalog record stay, and a prompt resumes it from the agent's log. A shown chat may be released: the user asked.
     * Null when it was released, else why not: a turn running, a question or a plan waiting, its agent's debug session
     * live, or nothing held. FX
     * thread.
     */
    @Nullable
    String releaseNow(String id) {
        if (disposed.getAsBoolean()) {
            return tr("ade.activity.release.nothing");
        }
        String why = whyNotRelease(id);
        if (why != null) {
            return why;
        }
        AdeChat chat = chats.get(id);
        AgentSession s = chat == null ? null : chat.session;
        if (s != null && s.hasClient()) {
            released.add(id);
            s.dispose();
            s.transcript().add(new TranscriptEvent.Line(tr("ade.session.released")));
        }
        com.editora.browser.ChatBrowsers.chatEnded(id);
        arm();
        return null;
    }

    /** Why chat {@code id} cannot be released now ({@link #releaseNow}), or null when it can. FX thread. */
    @Nullable
    String whyNotRelease(String id) {
        AdeChat chat = chats.get(id);
        AgentSession s = chat == null ? null : chat.session;
        boolean agent = s != null && s.hasClient();
        if (!agent && !com.editora.browser.ChatBrowsers.chatsWithTabs().contains(id)) {
            return tr("ade.activity.release.nothing");
        }
        if (s != null && agent) {
            TranscriptModel t = s.transcript();
            if (t.busy()) {
                return tr("ade.activity.release.working");
            }
            if (t.pendingPermissions() > 0 || t.planWaits() || t.activeRuns() > 0) {
                return tr("ade.activity.release.waiting");
            }
            if (s.background().active()) {
                return tr("ade.activity.release.background"); // its background commands would end with it
            }
            if (chat != null && debugging.test(chat)) {
                return tr("ade.activity.release.debugging"); // its debug session would end with it
            }
        }
        return null;
    }

    /** Puts {@code clock} (nanoseconds), {@code delay} and {@code cap} into the idle release (tests). */
    void forTest(LongSupplier clock, long delayNanos, int cap) {
        idle = new AdeIdleAgents(clock, delayNanos, cap);
        changed();
    }
}
