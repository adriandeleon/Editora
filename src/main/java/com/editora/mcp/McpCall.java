package com.editora.mcp;

/**
 * One tool call that the client may cancel ({@code tasks/cancel}, or {@code notifications/cancelled} for a plain
 * call), and the point after which it no longer may: once the user has accepted a proposed edit or a command, the
 * call {@link #commit commits} and runs to its real outcome, which is what the client is told.
 *
 * <p>Before this, a cancel that landed after the user's Accept interrupted the apply step: the edit was applied on
 * the FX thread anyway, and the client was told "cancelled; nothing was changed" (MCP review 2026-11-29, finding
 * 3). The two now exclude each other: a cancel before the commit stops the call (its thread is interrupted, its tab
 * closes, nothing changes); a cancel after it is refused.
 *
 * <p>Thread-safe. The call's thread is the one interrupted; it binds the call as {@link McpBridge#CALL}.
 */
public final class McpCall {

    private enum State {
        RUNNING,
        CANCELLED,
        COMMITTED,
        DONE
    }

    private final Thread thread;
    private State state = State.RUNNING;

    /** A call that runs on {@code thread} (started or not). */
    public McpCall(Thread thread) {
        this.thread = thread;
    }

    /**
     * Cancels the call, unless it has committed or ended: its thread is interrupted. True when it was cancelled by
     * this (or earlier) request; false when it is past the point of no return or done.
     */
    public synchronized boolean cancel() {
        if (state == State.CANCELLED) {
            return true;
        }
        if (state != State.RUNNING) {
            return false;
        }
        state = State.CANCELLED;
        thread.interrupt();
        return true;
    }

    /**
     * The point of no return, asked by the call itself just before it changes something the user approved: true
     * when it may go on (it can no longer be cancelled), false when it was cancelled first and must change nothing.
     */
    public synchronized boolean commit() {
        if (state == State.CANCELLED) {
            return false;
        }
        if (state == State.RUNNING) {
            state = State.COMMITTED;
        }
        return true;
    }

    /** The call has returned: no cancel interrupts its thread from now on. True when it had been cancelled. */
    public synchronized boolean finish() {
        boolean cancelled = state == State.CANCELLED;
        state = State.DONE;
        return cancelled;
    }

    /** Whether the call was cancelled. */
    public synchronized boolean cancelled() {
        return state == State.CANCELLED;
    }

    /** Whether the call has passed its point of no return. */
    public synchronized boolean committed() {
        return state == State.COMMITTED;
    }
}
