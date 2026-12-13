package com.editora.session;

import java.time.Duration;
import java.time.Instant;

import org.jspecify.annotations.Nullable;

/**
 * One subagent of a chat as the transcript shows it now: an ACP child session the agent announced
 * ({@code subagent_update}), the tool call that started it, its state, and what it has done so far. A snapshot,
 * made by {@link TranscriptModel} each time the run changes; the run's own steps (its tool calls and text) are given
 * to views as {@link TranscriptEvent.SubagentStep}s (docs/ade-side-sessions.md, part A).
 *
 * @param id the child session's id
 * @param toolCallId the parent's tool call that started it (its {@code session} content item names the child), or
 *     null while none does
 * @param title what the agent calls it ("Explore the catalog code")
 * @param description its role, as the agent describes it (for the Claude Code CLI, the subagent's type)
 * @param state {@link #RUNNING}, {@link #REQUIRES_ACTION}, {@link #IDLE}, {@link #UNKNOWN}, or another the agent
 *     names
 * @param stopReason why an idle run stopped ({@code end_turn}, {@code cancelled}, {@code error}), or null
 * @param error what went wrong, for a run that stopped with {@code error}; else null
 * @param cancellable whether the agent lets the user stop it ({@code session/cancel} on the child)
 * @param started when it was announced
 * @param ended when it went idle, or null while it has not
 * @param calls the tool calls it has made, including any no longer kept
 * @param running its tool calls not finished yet
 * @param failed its tool calls that failed
 * @param latestStep the title of its newest tool call, for a folded card's line; null before its first
 * @param messages how many replies and thoughts it has written
 * @param textChars the characters of those, including any past {@link TranscriptModel#SUBAGENT_TEXT_CHARS}
 * @param waited how long it waited on the user, its waits that ended (a permission it asked, or {@link
 *     #REQUIRES_ACTION}); left out of the time it worked ({@link #worked})
 * @param waitingSince when the wait it is in now began, or null while it waits on nobody
 */
public record SubagentRun(
        String id,
        @Nullable String toolCallId,
        String title,
        String description,
        String state,
        @Nullable String stopReason,
        @Nullable String error,
        boolean cancellable,
        Instant started,
        @Nullable Instant ended,
        int calls,
        int running,
        int failed,
        @Nullable String latestStep,
        int messages,
        int textChars,
        Duration waited,
        @Nullable Instant waitingSince) {

    public static final String RUNNING = "running";
    public static final String REQUIRES_ACTION = "requires_action";
    public static final String IDLE = "idle";
    public static final String UNKNOWN = "unknown";

    /** A run that has not waited on the user. */
    public SubagentRun(
            String id,
            @Nullable String toolCallId,
            String title,
            String description,
            String state,
            @Nullable String stopReason,
            @Nullable String error,
            boolean cancellable,
            Instant started,
            @Nullable Instant ended,
            int calls,
            int running,
            int failed,
            @Nullable String latestStep,
            int messages,
            int textChars) {
        this(
                id,
                toolCallId,
                title,
                description,
                state,
                stopReason,
                error,
                cancellable,
                started,
                ended,
                calls,
                running,
                failed,
                latestStep,
                messages,
                textChars,
                Duration.ZERO,
                null);
    }

    /** This run with {@code waited} and {@code waitingSince} as its waits. */
    public SubagentRun withWaits(Duration waited, @Nullable Instant waitingSince) {
        return new SubagentRun(
                id,
                toolCallId,
                title,
                description,
                state,
                stopReason,
                error,
                cancellable,
                started,
                ended,
                calls,
                running,
                failed,
                latestStep,
                messages,
                textChars,
                waited,
                waitingSince);
    }

    /** This run with the waits of {@code was}, the snapshot before it. */
    public SubagentRun waitsOf(SubagentRun was) {
        return withWaits(was.waited, was.waitingSince);
    }

    /**
     * How long it worked: from its start to its end (to {@code now} while it runs), less the time it waited on the
     * user (ADE UI/UX review 2026-12-11, V8). Never negative.
     */
    public Duration worked(Instant now) {
        Instant end = ended == null ? now : ended;
        Duration d = Duration.between(started, end).minus(waited);
        Instant since = waitingSince;
        if (since != null && since.isBefore(end)) {
            d = d.minus(Duration.between(since, end));
        }
        return d.isNegative() ? Duration.ZERO : d;
    }

    /** Whether it is still at work, or waits on the user: the chat must not be let go meanwhile. */
    public boolean active() {
        return RUNNING.equals(state) || REQUIRES_ACTION.equals(state);
    }

    /** Whether it stopped with an error. */
    public boolean failedRun() {
        return IDLE.equals(state) && "error".equals(stopReason);
    }

    /** The characters it holds for the model's memory bound: its title and description. */
    int chars() {
        return title.length() + description.length() + (error == null ? 0 : error.length());
    }
}
