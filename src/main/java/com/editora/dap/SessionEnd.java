package com.editora.dap;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.jspecify.annotations.Nullable;

/**
 * How one debug session (a {@link DapClient}, root or child) ended: the one place that decides it. A session's end
 * used to be decided in three places that raced — the adapter's {@code terminated} event (deferred while child
 * sessions drained), the transport closing, and a child session ending — so a {@code terminated} followed at once by
 * the connection closing could read as "adapter lost", and a child whose connection crashed read as a normal end (LSP/DAP
 * review 2026-12-06, D8 and D9).
 *
 * <p>Every path records its {@link Reason}; the first one recorded wins ({@link #record}, atomic), and the later ones
 * change nothing. Recording and telling the host are separate steps: a root that has terminated while its children
 * still speak records the end at once and tells it once they are done ({@link #claimDelivery}, which hands the
 * outcome out once). Thread-safe; pure of JavaFX.
 */
public final class SessionEnd {

    /** Why a session ended. */
    public enum Reason {
        /** The adapter said so: its {@code terminated} event (for a root with children: and then the children's). */
        TERMINATED,
        /** The connection closed, or the adapter process exited, with no {@code terminated} before it: it crashed. */
        LOST,
        /** Editora ended it (Stop, a restart, the window closing): the host that asked is not told again. */
        STOPPED,
        /** A child session could not connect, or its {@code launch}/{@code attach} was refused (said by itself). */
        CHILD_FAILED
    }

    /** The recorded end: its reason, and for {@link Reason#LOST} what closed the transport (null: closed cleanly). */
    public record Outcome(Reason reason, @Nullable Throwable error) {}

    private final AtomicReference<@Nullable Outcome> outcome = new AtomicReference<>();
    private final AtomicBoolean delivered = new AtomicBoolean();

    /** Records that the session ended for {@code reason}; true when it is the first end recorded (the one that counts). */
    boolean record(Reason reason, @Nullable Throwable error) {
        return outcome.compareAndSet(null, new Outcome(reason, error));
    }

    /** As {@link #record(Reason, Throwable)} with no error. */
    boolean record(Reason reason) {
        return record(reason, null);
    }

    /** The end recorded, or null while the session lives. */
    @Nullable
    Outcome outcome() {
        return outcome.get();
    }

    /** Whether an end has been recorded. */
    boolean ended() {
        return outcome.get() != null;
    }

    /**
     * The recorded end, for the one caller that tells the host: null when none is recorded yet, when it was handed out
     * already, or when it is {@link Reason#STOPPED} (whoever stopped the session knows).
     */
    @Nullable
    Outcome claimDelivery() {
        Outcome o = outcome.get();
        if (o == null || o.reason() == Reason.STOPPED || !delivered.compareAndSet(false, true)) {
            return null;
        }
        return o;
    }
}
