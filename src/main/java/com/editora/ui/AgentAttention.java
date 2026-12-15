package com.editora.ui;

import org.jspecify.annotations.Nullable;

/**
 * When an agent is worth a desktop notification. An IDE window's AI Agent is, when it starts waiting for your answer or
 * its turn ends while you are using another window (a chat in a worktree's window, a long turn you left): one per
 * window, fed every change of what its agent is doing. An ADE session is by {@link #posts}, per kind of notice. FX
 * thread.
 */
final class AgentAttention {

    /** What a notification says. */
    enum Notice {
        /** The agent asks you something (a permission). */
        NEEDS_YOU,
        /** The agent's turn ended. */
        DONE,
        /** The agent's turn failed (the ADE's sessions; an IDE window says it as DONE). */
        FAILED,
        /** The agent's turn looks stuck (H7; the ADE's sessions only), posted as Settings say for NEEDS_YOU. */
        LOOKS_STUCK
    }

    /** When the ADE posts a notice of a kind (Settings ▸ AI ▸ ADE notifications; docs/ade-sessions.md). */
    enum Mode {
        /** Never. */
        OFF,
        /** Unless you are looking at that session in the ADE window: the default. */
        NOT_VIEWING,
        /** Always. */
        ALWAYS;

        /** The mode a setting's value names ({@code off}, {@code notViewing}, {@code always}); NOT_VIEWING else. */
        static Mode of(@Nullable String value) {
            if ("off".equals(value)) {
                return OFF;
            }
            return "always".equals(value) ? ALWAYS : NOT_VIEWING;
        }
    }

    /**
     * Pure: whether the ADE posts a notice in {@code mode} for a session, {@code viewing} when the ADE window has the
     * focus and shows that session.
     */
    static boolean posts(Mode mode, boolean viewing) {
        return mode == Mode.ALWAYS || (mode == Mode.NOT_VIEWING && !viewing);
    }

    /**
     * Pure: whether the agent's last reply {@code reply} ends by asking you something (H12: a finished turn is worth a
     * notification, when you are not looking, only then): its last line, markdown emphasis, quotes and brackets taken
     * off its end, ends with a question mark ({@code ?}, the full-width {@code ？} or the Arabic {@code ؟}).
     */
    static boolean asksSomething(@Nullable String reply) {
        if (reply == null) {
            return false;
        }
        String text = reply.strip();
        int end = text.length();
        while (end > 0 && "*_`\"'”’)]»」』 \t".indexOf(text.charAt(end - 1)) >= 0) {
            end--;
        }
        if (end == 0) {
            return false;
        }
        char last = text.charAt(end - 1);
        return last == '?' || last == '？' || last == '؟';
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
