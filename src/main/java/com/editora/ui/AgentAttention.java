package com.editora.ui;

import org.jspecify.annotations.Nullable;

/**
 * When a window's AI Agent is worth a desktop notification: it starts waiting for your answer, or its turn ends,
 * while you are using another window (a chat in a worktree's window, a long turn you left). One per window, fed every
 * change of what its agent is doing. FX thread.
 */
final class AgentAttention {

    /** What a notification says. */
    enum Notice {
        /** The agent asks you something (a permission). */
        NEEDS_YOU,
        /** The agent's turn ended. */
        DONE
    }

    private AgentActivity.@Nullable State last;

    /** The agent is doing {@code now} (null: idle); the notice it is worth, if any, and remembers {@code now}. */
    @Nullable
    Notice next(AgentActivity.@Nullable State now, boolean windowFocused) {
        Notice n = notice(last, now, windowFocused);
        last = now;
        return n;
    }

    /**
     * Pure: the notice a change from {@code before} to {@code after} is worth. None while the window has the focus
     * (you see it happen); a question once, when it is first asked; the end of a turn once, when it goes idle.
     */
    static @Nullable Notice notice(
            AgentActivity.@Nullable State before, AgentActivity.@Nullable State after, boolean windowFocused) {
        if (windowFocused || before == after) {
            return null;
        }
        if (after == AgentActivity.State.NEEDS_YOU) {
            return Notice.NEEDS_YOU;
        }
        return after == null ? Notice.DONE : null;
    }
}
