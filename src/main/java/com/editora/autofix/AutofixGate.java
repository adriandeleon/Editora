package com.editora.autofix;

import java.util.ArrayList;
import java.util.List;

import com.editora.github.PrWatchAnswer;

/**
 * Whether Auto-fix starts a turn now for the events that are ready (docs/ade-autofix.md, "Waking the chat", "Caps"):
 * {@link Kind#FIRE}, {@link Kind#WAIT} for the chat's turn or the live-agent cap, {@link Kind#HOLD} for the user (a
 * dirty worktree, the folder on another branch), {@link Kind#PAUSE} for the hourly cap (it resumes by itself), or
 * {@link Kind#STOP} (the switch goes off). Pure.
 */
public final class AutofixGate {

    private AutofixGate() {}

    /** One rolling hour, in milliseconds. */
    public static final long HOUR = 3_600_000L;

    /** What the gate decided. */
    public enum Kind {
        FIRE,
        WAIT,
        HOLD,
        PAUSE,
        STOP
    }

    /**
     * The chat as the window sees it now.
     *
     * @param archived archived (or gone)
     * @param busy a turn runs, the user's or Auto-fix's, or a prompt of the user's is queued
     * @param waitingOnUser a permission request or a question waits on the user
     * @param released its agent was let go while idle: a turn resumes it first
     * @param liveCapFull every live external agent slot is held by a busy chat
     * @param dirty its worktree has uncommitted changes
     * @param fixAnyway the user said Fix anyway for the dirty worktree
     * @param folderBranch the branch checked out in its folder ({@code ""}: not known)
     * @param prBranch the pull request's head branch
     */
    public record Chat(
            boolean archived,
            boolean busy,
            boolean waitingOnUser,
            boolean released,
            boolean liveCapFull,
            boolean dirty,
            boolean fixAnyway,
            String folderBranch,
            String prBranch) {}

    /** The caps (D6): turns per rolling hour, and the heads a check may fail on in a row before Auto-fix stops. */
    public record Caps(int perHour, int stopAfter) {
        public static final Caps DEFAULT = new Caps(3, 3);
    }

    /**
     * What Auto-fix did before, for the caps.
     *
     * @param turns when its turns started (epoch milliseconds)
     * @param sameFailureName the check that failed on the heads it pushed in a row ({@code ""}: none)
     * @param sameFailureCount on how many heads in a row
     * @param failedTurnsInRow its turns in a row that ended in the agent's error
     * @param mergedConflictBase the base commit of the conflict its last turn was asked to merge ({@code ""}: none)
     */
    public record History(
            List<Long> turns,
            String sameFailureName,
            int sameFailureCount,
            int failedTurnsInRow,
            String mergedConflictBase) {

        public static final History NONE = new History(List.of(), "", 0, 0, "");

        public History {
            turns = List.copyOf(turns);
        }
    }

    /** The decision, with its message key and arguments, and when a pause ends (epoch milliseconds, else 0). */
    public record Decision(Kind kind, String reason, List<String> args, long until) {
        public Decision {
            args = List.copyOf(args);
        }

        static Decision of(Kind kind, String reason, String... args) {
            return new Decision(kind, reason, List.of(args), 0);
        }
    }

    /** The decision for {@code events} in {@code chat}, with what Auto-fix did before. */
    public static Decision decide(Chat chat, List<AutofixEvents.Event> events, History history, Caps caps, long now) {
        if (chat.archived()) {
            return Decision.of(Kind.STOP, "ade.autofix.stopped.archived");
        }
        if (events.isEmpty()) {
            return Decision.of(Kind.WAIT, "");
        }
        // A stop goes first: it would stop on the next turn's events too.
        String again = sameFailure(events, history);
        if (!again.isEmpty() && nextCount(again, history) > caps.stopAfter()) {
            return Decision.of(Kind.STOP, "ade.autofix.stopped.sameFailure", again, String.valueOf(caps.stopAfter()));
        }
        if (history.failedTurnsInRow() >= 2) {
            return Decision.of(Kind.STOP, "ade.autofix.stopped.failedTurns");
        }
        for (AutofixEvents.Event e : events) {
            if (e instanceof AutofixEvents.Conflict c
                    && !history.mergedConflictBase().isEmpty()
                    && history.mergedConflictBase().equals(c.base())) {
                return Decision.of(Kind.STOP, "ade.autofix.stopped.conflict", c.baseBranch());
            }
        }
        if (chat.busy() || chat.waitingOnUser()) {
            return Decision.of(Kind.WAIT, "ade.autofix.waiting.turn");
        }
        if (!chat.folderBranch().isEmpty() && !chat.folderBranch().equals(chat.prBranch())) {
            return Decision.of(Kind.HOLD, "ade.autofix.held.branch", chat.folderBranch(), chat.prBranch());
        }
        if (chat.dirty() && !chat.fixAnyway()) {
            return Decision.of(Kind.HOLD, "ade.autofix.held.dirty");
        }
        List<Long> recent = recent(history.turns(), now);
        if (recent.size() >= caps.perHour()) {
            long until = recent.get(0) + HOUR;
            return new Decision(
                    Kind.PAUSE, "ade.autofix.paused.perHour", List.of(String.valueOf(caps.perHour())), until);
        }
        if (chat.released() && chat.liveCapFull()) {
            return Decision.of(Kind.WAIT, "ade.autofix.waiting.cap");
        }
        return Decision.of(Kind.FIRE, "");
    }

    /** The turns of the last hour, oldest first. */
    public static List<Long> recent(List<Long> turns, long now) {
        List<Long> out = new ArrayList<>();
        for (long t : turns) {
            if (t > now - HOUR && t <= now) {
                out.add(t);
            }
        }
        out.sort(Long::compare);
        return out;
    }

    /**
     * The failed check that failed on the heads before too ({@code history.sameFailureName}), or else the first failed
     * check of the events; {@code ""} with no failed check.
     */
    static String sameFailure(List<AutofixEvents.Event> events, History history) {
        String first = "";
        for (AutofixEvents.Event e : events) {
            if (e instanceof AutofixEvents.ChecksFailed c) {
                for (PrWatchAnswer.Check k : c.failed()) {
                    if (k.name().equals(history.sameFailureName())) {
                        return k.name();
                    }
                    if (first.isEmpty()) {
                        first = k.name();
                    }
                }
            }
        }
        return first;
    }

    /** How many heads in a row {@code name} will have failed on once this event fires. */
    static int nextCount(String name, History history) {
        return name.equals(history.sameFailureName()) ? history.sameFailureCount() + 1 : 1;
    }

    /**
     * The same-failure count after firing {@code events}: the check they share with the last run and its count, or the
     * first failed check at 1; {@code ("", 0)} when no check failed (a conflict or comments only keep the last).
     */
    public static History fired(History before, List<AutofixEvents.Event> events, long now, String conflictBase) {
        List<Long> turns = new ArrayList<>(recent(before.turns(), now));
        turns.add(now);
        String name = sameFailure(events, before);
        int count = name.isEmpty() ? before.sameFailureCount() : nextCount(name, before);
        return new History(
                turns,
                name.isEmpty() ? before.sameFailureName() : name,
                count,
                before.failedTurnsInRow(),
                conflictBase);
    }
}
