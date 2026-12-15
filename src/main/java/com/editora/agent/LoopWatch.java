package com.editora.agent;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Whether an agent's turn looks stuck, from the tool calls it made (H7 of docs/ade-harness-wants.md): the same call
 * (the same tool with the same arguments) {@link #SAME_CALLS} times, the same call failing {@link #SAME_FAILURES}
 * times, or {@link #NO_PROGRESS} calls in a row that changed no file and read no file not read before. It is the
 * rule the Editora Agent's own guard keeps ({@code harness/Endurance}), shared so the ADE can watch every agent.
 *
 * <p>It keeps a small ring of the last {@link #RING} calls, so each call costs a fixed amount however long the turn
 * runs, and the paths read since the last {@link #reset} (at most {@link #MAX_READS}). It decides; it stops nothing.
 * Not thread-safe: one owner feeds it. Unit-tested ({@code LoopWatchTest}).
 */
public final class LoopWatch {

    /** The same call this many times among the recent ones looks stuck. */
    public static final int SAME_CALLS = 3;

    /** The same call failing this many times among the recent ones looks stuck. */
    public static final int SAME_FAILURES = 3;

    /** This many calls in a row that changed no file and read no new one look stuck. */
    public static final int NO_PROGRESS = 20;

    /** How many recent calls the ring keeps: the window the repeat rules look in. */
    static final int RING = 20;

    /** The most paths kept as read; past it every read counts as new (no false alarm, a bounded set). */
    static final int MAX_READS = 4096;

    /** Which rule a turn tripped. */
    public enum Rule {
        /** The same call, again and again. */
        SAME_CALL,
        /** The same call failing, again and again. */
        SAME_FAILURE,
        /** Many calls that changed nothing and read nothing new. */
        NO_PROGRESS
    }

    /** The recent calls' keys, oldest overwritten first; null for an empty slot or a call that changed a file. */
    private final @Nullable String[] keys = new String[RING];

    /** Whether each recent call failed. */
    private final boolean[] failed = new boolean[RING];

    /** The slot the next call goes in. */
    private int next;

    /** Calls since the last that changed a file or read a new one. */
    private int sinceProgress;

    private final Set<String> read = new HashSet<>();

    /**
     * A call ended: {@code key} names it ({@link #callKey}), {@code ok} says whether it succeeded, {@code changed}
     * whether it changed a file, and {@code reads} the files it read. Returns the rule this call trips, or null. A
     * call that changed a file is progress and never counts as a repeat (editing one file several times is work).
     */
    public @Nullable Rule ended(String key, boolean ok, boolean changed, Collection<String> reads) {
        boolean progress = changed && ok;
        if (ok && !progress) {
            for (String path : reads) {
                if (read.size() >= MAX_READS || read.add(path)) {
                    progress = true;
                }
            }
        }
        int slot = next;
        keys[slot] = changed && ok ? null : key;
        failed[slot] = !ok;
        next = (slot + 1) % RING;
        sinceProgress = progress ? 0 : sinceProgress + 1;
        if (keys[slot] != null) {
            int same = 0;
            for (int i = 0; i < RING; i++) {
                if (key.equals(keys[i]) && failed[i] == !ok) {
                    same++;
                }
            }
            if (!ok && same >= SAME_FAILURES) {
                return Rule.SAME_FAILURE;
            }
            if (ok && same >= SAME_CALLS) {
                return Rule.SAME_CALL;
            }
        }
        return sinceProgress >= NO_PROGRESS ? Rule.NO_PROGRESS : null;
    }

    /** Starts again from nothing: a new turn, or the user let a turn that looked stuck run on. */
    public void reset() {
        java.util.Arrays.fill(keys, null);
        java.util.Arrays.fill(failed, false);
        next = 0;
        sinceProgress = 0;
        read.clear();
    }

    /** Calls since the last that changed a file or read a new one (tests). */
    int sinceProgress() {
        return sinceProgress;
    }

    /** The key two calls share when they are the same call: the tool and its arguments, spacing aside. Pure. */
    public static String callKey(String name, @Nullable String arguments) {
        return name + " "
                + (arguments == null ? "" : arguments.strip().replaceAll("\\s+", " ")).toLowerCase(Locale.ROOT);
    }

    /**
     * The words the agent is told when it repeats a call it made {@code count} times already: the Editora Agent puts
     * them in front of the result, and Nudge sends them in brackets ({@link #note}). Pure.
     */
    public static String repeatNote(int count) {
        return "You have made this same call " + count + " times this turn and the answer is the one you had."
                + " Use it, or try something else";
    }

    /** The note Nudge sends an agent whose turn tripped {@code rule}: what it is doing, and what to do instead. Pure. */
    public static String note(Rule rule) {
        return switch (rule) {
            case SAME_CALL -> "[" + repeatNote(SAME_CALLS) + ".]";
            case SAME_FAILURE ->
                "[The same call has failed " + SAME_FAILURES + " times this turn. Read its error and change the"
                        + " approach rather than run it again.]";
            case NO_PROGRESS ->
                "[" + NO_PROGRESS + " calls this turn changed no file and read no new one. Say what you found and what"
                        + " is in the way, or try another approach.]";
        };
    }
}
