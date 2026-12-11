package com.editora.session;

import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * A chat's Auto-fix, kept in its {@link SessionRecord} (docs/ade-autofix.md, "Stored"): whether the switch is on, where
 * it stands, and what it has already acted on, so a relaunch fires only what is newer. An optional field with no
 * schema bump (D10): absent means off, and an older build drops it on its next write, which turns Auto-fix off.
 *
 * @param on whether the switch is on
 * @param since when it was turned on (epoch milliseconds), 0 when off
 * @param state where it stands
 * @param reason why it is held, paused or stopped: a message key, {@code ""} for none
 * @param reasonArgs the key's arguments
 * @param checksHead the head whose failed checks were handled
 * @param checkNames the checks of {@code checksHead} handled
 * @param conflictHead the head of the last conflict handled
 * @param conflictBase its base
 * @param commentId the newest comment handled
 * @param commentAt its time (ISO-8601)
 * @param turns the start times of Auto-fix turns in the last hour (epoch milliseconds), for the cap (D6)
 * @param sameFailureName the check that failed on the last heads Auto-fix pushed
 * @param sameFailureCount on how many of them it failed in a row
 * @param ignoredChecks check names (globs) this chat's Auto-fix never acts on (D12)
 */
public record AutofixRecord(
        boolean on,
        long since,
        State state,
        String reason,
        List<String> reasonArgs,
        String checksHead,
        List<String> checkNames,
        String conflictHead,
        String conflictBase,
        String commentId,
        String commentAt,
        List<Long> turns,
        String sameFailureName,
        int sameFailureCount,
        List<String> ignoredChecks) {

    /** Where Auto-fix stands. */
    public enum State {
        /** Polling, nothing to do. */
        WATCHING,
        /** Events are ready and wait for the chat's turn to end. */
        WAITING,
        /** Needs the user (a dirty worktree, a folder on another branch). */
        HELD,
        /** A cap was reached; it resumes by itself. */
        PAUSED,
        /** The switch went off by itself; the reason says why. */
        STOPPED;

        /** The state stored as {@code name}, case-insensitively; {@link #WATCHING} for anything else. */
        static State parse(@Nullable String name) {
            if (name != null) {
                for (State s : values()) {
                    if (s.name().equalsIgnoreCase(name.strip())) {
                        return s;
                    }
                }
            }
            return WATCHING;
        }

        /** The word stored in the catalog. */
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Off, holding nothing. */
    public static final AutofixRecord OFF = new AutofixRecord(
            false, 0, State.WATCHING, "", List.of(), "", List.of(), "", "", "", "", List.of(), "", 0, List.of());

    public AutofixRecord {
        state = state == null ? State.WATCHING : state;
        reason = reason == null ? "" : reason;
        reasonArgs = reasonArgs == null ? List.of() : List.copyOf(reasonArgs);
        checksHead = checksHead == null ? "" : checksHead;
        checkNames = checkNames == null ? List.of() : List.copyOf(checkNames);
        conflictHead = conflictHead == null ? "" : conflictHead;
        conflictBase = conflictBase == null ? "" : conflictBase;
        commentId = commentId == null ? "" : commentId;
        commentAt = commentAt == null ? "" : commentAt;
        turns = turns == null ? List.of() : List.copyOf(turns);
        sameFailureName = sameFailureName == null ? "" : sameFailureName;
        sameFailureCount = Math.max(0, sameFailureCount);
        ignoredChecks = ignoredChecks == null ? List.of() : List.copyOf(ignoredChecks);
        since = Math.max(0, since);
    }

    /** Whether it holds anything worth writing: on, a stop's reason, or ignored checks. Else the field is left out. */
    public boolean worthKeeping() {
        return on || state == State.STOPPED && !reason.isEmpty() || !ignoredChecks.isEmpty();
    }

    /**
     * The switch turned on at {@code now}: watching, with nothing handled yet. The ignored checks are kept. The caller
     * sets the baseline ({@link #withHandled}) from the first poll.
     */
    public AutofixRecord turnedOn(long now) {
        return new AutofixRecord(
                true,
                now,
                State.WATCHING,
                "",
                List.of(),
                "",
                List.of(),
                "",
                "",
                "",
                "",
                List.of(),
                "",
                0,
                ignoredChecks);
    }

    /** The switch off: {@code state} and {@code reason} say why ({@link State#STOPPED}) or not ({@code ""}). */
    public AutofixRecord turnedOff(State s, String why, List<String> args) {
        return new AutofixRecord(
                false,
                0,
                s,
                why,
                args,
                checksHead,
                checkNames,
                conflictHead,
                conflictBase,
                commentId,
                commentAt,
                turns,
                sameFailureName,
                sameFailureCount,
                ignoredChecks);
    }

    /** In {@code s} for {@code why}. */
    public AutofixRecord withState(State s, String why, List<String> args) {
        return new AutofixRecord(
                on,
                since,
                s,
                why,
                args,
                checksHead,
                checkNames,
                conflictHead,
                conflictBase,
                commentId,
                commentAt,
                turns,
                sameFailureName,
                sameFailureCount,
                ignoredChecks);
    }

    /** What was handled. */
    public AutofixRecord withHandled(
            String newChecksHead,
            List<String> newCheckNames,
            String newConflictHead,
            String newConflictBase,
            String newCommentId,
            String newCommentAt) {
        return new AutofixRecord(
                on,
                since,
                state,
                reason,
                reasonArgs,
                newChecksHead,
                newCheckNames,
                newConflictHead,
                newConflictBase,
                newCommentId,
                newCommentAt,
                turns,
                sameFailureName,
                sameFailureCount,
                ignoredChecks);
    }

    /** The check names this chat's Auto-fix ignores. */
    public AutofixRecord withIgnoredChecks(List<String> names) {
        return new AutofixRecord(
                on,
                since,
                state,
                reason,
                reasonArgs,
                checksHead,
                checkNames,
                conflictHead,
                conflictBase,
                commentId,
                commentAt,
                turns,
                sameFailureName,
                sameFailureCount,
                names);
    }

    /** The turns for the cap and the same-failure count (AF3). */
    public AutofixRecord withTurns(List<Long> newTurns, String failureName, int failureCount) {
        return new AutofixRecord(
                on,
                since,
                state,
                reason,
                reasonArgs,
                checksHead,
                checkNames,
                conflictHead,
                conflictBase,
                commentId,
                commentAt,
                newTurns,
                failureName,
                failureCount,
                ignoredChecks);
    }
}
