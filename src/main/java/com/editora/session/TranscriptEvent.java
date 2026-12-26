package com.editora.session;

import java.nio.file.Path;
import java.util.List;

import com.editora.agent.AcpJson;
import com.editora.agent.TranscriptImage;
import org.jspecify.annotations.Nullable;

/**
 * One thing a chat's transcript shows, as {@link TranscriptModel} hands it to its views. Two kinds:
 *
 * <ul>
 *   <li><em>Entries</em> are the transcript itself, in order: prompts, the agent's reply and thoughts, tool calls,
 *       lines, failures, permission requests, turn summaries. A view that attaches late is given all of them.
 *   <li><em>State</em> ({@link #isState()}) is what the header and composer show now: the title, the agent, model
 *       and mode, usage, the plan, whether a turn runs. Only the latest of each matters, so a late view is given
 *       only that.
 * </ul>
 */
public sealed interface TranscriptEvent {

    /** Whether this is state (only its latest value is kept) rather than an entry of the transcript. */
    default boolean isState() {
        return false;
    }

    /** Characters it holds, for the model's memory bound. */
    default int chars() {
        return 0;
    }

    // --- entries ------------------------------------------------------------------------------------

    /**
     * When an entry was shown first, as {@link UserPrompt#at} and {@link AgentText#at} hold it: not known (a chat its
     * agent played again, or a log written before times were kept). The hover row then shows no time.
     */
    long UNKNOWN_TIME = -1;

    /** When an entry was shown first: now, which {@link TranscriptModel#add} fills in from its clock. */
    long NOW = 0;

    /**
     * What one picture counts toward the model's memory bound: its bytes are not the model's (a log's file, or the
     * pictures' own budget, {@link TranscriptImage#MEMORY_BUDGET}), only its card.
     */
    int IMAGE_CHARS = 256;

    /**
     * The user's prompt, starting a turn. {@code context} is what the editor sent along with it (null for none);
     * {@code recall}: the view's Up key should offer it again (a reopened chat replaying its prompts). {@code turn}
     * is the turn it starts, counted by the model from 1 ({@link TranscriptModel#turn()}); 0 until the model numbers
     * it. Rewind to here names a prompt by it (docs/ade-transcript.md). {@code at} is when it was sent, in epoch
     * milliseconds: {@link #NOW} until the model stamps it, {@link #UNKNOWN_TIME} when not known (the hover row of a
     * message, docs/agent-message-hover.md). {@code images} are the pictures the user attached to it, shown as
     * thumbnails on its card (docs/ade-transcript.md, "Images"). {@code autofix} is null for the user's own prompt; for
     * one Auto-fix sent (docs/ade-autofix.md, "The transcript card"), what it was about: the pull request and the
     * events, which head its card. An older build reads such a prompt from the log as the user's. {@code messageId} is
     * the uuid the message was sent under, for an agent that keeps it (the Claude Code CLI), else null;
     * {@code duringTurn}: it was sent while a turn ran, into that turn (G4), so it starts no turn of its own and takes
     * the number of the turn it joined.
     */
    record UserPrompt(
            String text,
            @Nullable String context,
            boolean recall,
            int turn,
            long at,
            List<TranscriptImage> images,
            @Nullable String autofix,
            @Nullable String messageId,
            boolean duringTurn)
            implements TranscriptEvent {
        public UserPrompt {
            images = List.copyOf(images);
        }

        /** The user's prompt as turn {@code turn}, sent at {@code at}, with no pictures, sent between turns. */
        public UserPrompt(String text, @Nullable String context, boolean recall, int turn, long at) {
            this(text, context, recall, turn, at, List.of(), null, null, false);
        }

        /** A prompt with {@code images}, from Auto-fix when {@code autofix} is set, with no message id. */
        public UserPrompt(
                String text,
                @Nullable String context,
                boolean recall,
                int turn,
                long at,
                List<TranscriptImage> images,
                @Nullable String autofix) {
            this(text, context, recall, turn, at, images, autofix, null, false);
        }

        /** A prompt the model has not numbered or stamped yet: {@link TranscriptModel#add} does both. */
        public UserPrompt(String text, @Nullable String context, boolean recall) {
            this(text, context, recall, 0, NOW);
        }

        /**
         * A prompt sent at {@code at} (a log read back, a replay), not numbered yet. A factory, not a constructor: a
         * fourth number would read as the turn, which the record's constructors took fourth before.
         */
        public static UserPrompt sentAt(String text, @Nullable String context, boolean recall, long at) {
            return new UserPrompt(text, context, recall, 0, at);
        }

        /** A prompt numbered {@code turn}, not stamped yet (tests, a replay that knows its turns). */
        public UserPrompt(String text, @Nullable String context, boolean recall, int turn) {
            this(text, context, recall, turn, NOW);
        }

        /** This prompt as turn {@code number}. */
        public UserPrompt numbered(int number) {
            return new UserPrompt(text, context, recall, number, at, images, autofix, messageId, duringTurn);
        }

        /** This prompt as sent at {@code millis}. */
        public UserPrompt stamped(long millis) {
            return new UserPrompt(text, context, recall, turn, millis, images, autofix, messageId, duringTurn);
        }

        /** This prompt sent under uuid {@code id} (null: none), during a turn when {@code during}. */
        public UserPrompt sentAs(@Nullable String id, boolean during) {
            return new UserPrompt(text, context, recall, turn, at, images, autofix, id, during);
        }

        /** This prompt with {@code pictures} attached. */
        public UserPrompt withImages(List<TranscriptImage> pictures) {
            return new UserPrompt(text, context, recall, turn, at, pictures, autofix, messageId, duringTurn);
        }

        /** This prompt as one Auto-fix sent, about {@code about}. */
        public UserPrompt byAutofix(String about) {
            return new UserPrompt(text, context, recall, turn, at, images, about, messageId, duringTurn);
        }

        /** Whether Auto-fix sent it rather than the user. */
        public boolean fromAutofix() {
            return autofix != null;
        }

        @Override
        public int chars() {
            return text.length() + (context == null ? 0 : context.length()) + images.size() * IMAGE_CHARS;
        }
    }

    /**
     * Turns {@code fromTurn} to {@code toTurn} were rewound (Rewind to here): the files they changed were put back as
     * they were before {@code fromTurn}. {@code note} is the line the transcript shows. The agent's own context is not
     * rewound: ACP has no message for it (docs/ade-transcript.md, "Rewind to here").
     */
    record Rewound(int fromTurn, int toTurn, String note) implements TranscriptEvent {
        @Override
        public int chars() {
            return note.length();
        }
    }

    /**
     * The uuid of a message of the agent's conversation, shown just before (a reply, a tool's result), for an agent
     * that names them (the Claude Code CLI): Rewind to here resumes the conversation at the last one before the prompt
     * it rewinds to (docs/ade-sessions.md, "Rewinding the conversation"). An entry nothing draws; the log keeps it.
     */
    record MessageMark(String id) implements TranscriptEvent {}

    /**
     * A chunk of the agent's reply. The model joins neighbouring chunks into one entry, which keeps the first chunk's
     * {@code at}: when the reply began, in epoch milliseconds ({@link #NOW} until the model stamps it,
     * {@link #UNKNOWN_TIME} when not known).
     */
    record AgentText(String text, long at) implements TranscriptEvent {
        /** A chunk arriving now: the model stamps it. */
        public AgentText(String text) {
            this(text, NOW);
        }

        /** This chunk as begun at {@code millis}. */
        public AgentText stamped(long millis) {
            return new AgentText(text, millis);
        }

        @Override
        public int chars() {
            return text.length();
        }
    }

    /** A chunk of what the agent is thinking. The model joins neighbouring chunks into one entry. */
    record Thought(String text) implements TranscriptEvent {
        @Override
        public int chars() {
            return text.length();
        }
    }

    /** A tool call, new or updated (views update the call with the same id in place). */
    record ToolCall(AcpJson.ToolCall call) implements TranscriptEvent {
        /**
         * What the call holds: its title, command and output, and its diff previews' lines. Its output (up to 20 KB)
         * and diffs (up to 20 previews) count toward a transcript's memory bound as a reply's text does (ADE review
         * 2026-12-10, T4).
         */
        @Override
        public int chars() {
            return chars(call);
        }

        /** The characters {@code call} holds (see {@link #chars()}). */
        public static int chars(AcpJson.ToolCall call) {
            int n = call.output().length();
            n += call.title() == null ? 0 : call.title().length();
            n += call.command() == null ? 0 : call.command().length();
            for (com.editora.agent.DiffPreview d : call.diffs()) {
                n += d.path().length();
                for (com.editora.agent.DiffPreview.Line line : d.lines()) {
                    n += line.text().length() + 1;
                }
            }
            return n + call.images().size() * IMAGE_CHARS;
        }

        /**
         * One call's state after {@code next} follows {@code prev}, as a card applies them: each field the update
         * gives replaces the one before, and one it leaves empty keeps it. A view shown the merge looks as one shown
         * both updates in turn.
         */
        public static AcpJson.ToolCall merged(AcpJson.ToolCall prev, AcpJson.ToolCall next) {
            return new AcpJson.ToolCall(
                    prev.id(),
                    next.title() != null && !next.title().isEmpty() ? next.title() : prev.title(),
                    next.kind() != null && !next.kind().isEmpty() ? next.kind() : prev.kind(),
                    next.status() != null && !next.status().isEmpty() ? next.status() : prev.status(),
                    next.locations().isEmpty() ? prev.locations() : next.locations(),
                    next.output().isEmpty() ? prev.output() : next.output(),
                    next.command() != null && !next.command().isBlank() ? next.command() : prev.command(),
                    next.diffs().isEmpty() ? prev.diffs() : next.diffs(),
                    next.problems() != null ? next.problems() : prev.problems(),
                    next.images().isEmpty() ? prev.images() : next.images());
        }
    }

    /** A tool line from an agent that names no call id. */
    record ToolLine(String command) implements TranscriptEvent {
        @Override
        public int chars() {
            return command.length();
        }
    }

    /** A plain line (a note, "the agent stopped", a skipped attachment). */
    record Line(String text) implements TranscriptEvent {
        @Override
        public int chars() {
            return text.length();
        }
    }

    /**
     * How an Auto-fix turn ended, read from the pull request after it (docs/ade-autofix.md, "The transcript card"): the
     * head it pushed or no push, with the turns this hour; or why Auto-fix stopped ({@code stopped}).
     */
    record AutofixResult(String text, boolean stopped) implements TranscriptEvent {
        @Override
        public int chars() {
            return text.length();
        }
    }

    /**
     * A debug session in the chat's folder paused (docs/ade-debugger.md §2e, "The Paused card"): why ({@code reason}:
     * breakpoint, step, exception…), where ({@code where}, "src/Shelf.java:42") and in which method. The card opens the
     * Debug pane on the stop; the transcript log keeps {@code logLine} alone ("Paused at Shelf.java:42", decision 12),
     * as the card's action means nothing after a restart.
     */
    record Paused(String reason, String where, String method, String logLine) implements TranscriptEvent {
        @Override
        public int chars() {
            return logLine.length();
        }
    }

    /**
     * A side session's turn ended, or it waits on you (docs/ade-side-sessions.md, "The note back to the parent"): one
     * note card in its parent's transcript, made once per child turn. {@code childId} is the side session's catalog id
     * and {@code title} its title then; {@code status} its status then, as {@link SessionRecord.Status} names it;
     * {@code quote} the start of its last message ("" for none); {@code branch} its worktree's branch (null: none);
     * {@code added} and {@code removed} the lines its branch changed against its base (-1: not known); {@code at} when
     * it ended, in epoch milliseconds.
     */
    record SideNote(
            String childId,
            String title,
            SessionRecord.Status status,
            String quote,
            @Nullable String branch,
            int added,
            int removed,
            long at)
            implements TranscriptEvent {
        @Override
        public int chars() {
            return title.length() + quote.length();
        }

        /** Whether the side session waits on you, rather than having ended its turn. */
        public boolean needsYou() {
            return status == SessionRecord.Status.NEEDS_YOU;
        }
    }

    /**
     * A chapter begins here (docs/ade-transcript.md, "Chapters"): its agent called {@code mark_chapter} with
     * {@code title}; {@code at} is when, in epoch milliseconds ({@link #UNKNOWN_TIME}: not known).
     */
    record Chapter(String title, long at) implements TranscriptEvent {
        @Override
        public int chars() {
            return title.length();
        }
    }

    /**
     * The agent compacted its context here (docs/ade-transcript.md, "Compacted"; H9 of docs/ade-harness-wants.md): what
     * came before is a summary to it now. {@code trigger} is {@code auto}, {@code manual} ({@code /compact}) or "" when
     * not said; {@code preTokens} what the context held before, 0 when not known; {@code at} when, in epoch
     * milliseconds ({@link #UNKNOWN_TIME}: not known). The transcript shows a divider.
     */
    record Compacted(String trigger, long preTokens, long at) implements TranscriptEvent {
        /** Whether the user asked for it ({@code /compact}) rather than the agent doing it as its context filled. */
        public boolean manual() {
            return "manual".equals(trigger);
        }
    }

    /**
     * A side session started from this chat (docs/ade-side-sessions.md, "Linked side sessions"): one card in its
     * parent's transcript, where it started, that shows the side session's state as it changes, as Claude Code Desktop
     * shows a session it started. {@code childId} is its catalog id, {@code title} its title then, {@code at} when it
     * started, in epoch milliseconds. Its state is read from the catalog, never stored here.
     */
    record SideStarted(String childId, String title, long at) implements TranscriptEvent {
        @Override
        public int chars() {
            return title.length();
        }
    }

    /**
     * A side session the agent proposed with {@code propose_session} (docs/ade-side-sessions.md, "Proposals"): a card
     * with Start and Dismiss that starts nothing until the user presses Start. {@code id} names it in its chat's record
     * ({@link SessionExtras#proposals}), which says whether it is still open; {@code title}, {@code brief} and
     * {@code worktree} are what it would start with; {@code at} when it was proposed.
     */
    record Proposal(String id, String title, String brief, boolean worktree, long at) implements TranscriptEvent {
        @Override
        public int chars() {
            return title.length() + brief.length();
        }
    }

    /** A turn failed with {@code message}; {@code retry} sends it again (null: it cannot be). */
    record Failure(String message, @Nullable Runnable retry) implements TranscriptEvent {
        @Override
        public int chars() {
            return message.length();
        }
    }

    /** The agent asks permission; {@code id} names it to {@link TranscriptModel#settlePermission}. */
    record Permission(long id, AcpJson.PermissionRequest request) implements TranscriptEvent {
        @Override
        public int chars() {
            return request.title().length();
        }
    }

    /** Permission request {@code id} was answered with {@code optionId}, or ended unanswered (null). */
    record PermissionSettled(long id, @Nullable String optionId) implements TranscriptEvent {}

    /** What a finished turn changed: {@code fileCount} files, with what can be done about them. */
    record TurnSummary(long id, int fileCount, TurnActions actions) implements TranscriptEvent {}

    /** The per-file line counts of turn summary {@code summaryId}, once worked out. */
    record TurnFiles(long summaryId, List<FileChange> files) implements TranscriptEvent {
        public TurnFiles {
            files = List.copyOf(files);
        }
    }

    /** What a turn summary's buttons do. */
    record TurnActions(Runnable keepAll, Runnable review, Runnable undo, Runnable saveAll) {}

    /** One file a turn changed: {@code created} when it did not exist before. */
    record FileChange(Path file, boolean created, int added, int removed) {}

    /**
     * A plan waits for the user (docs/ade-transcript.md, "Plan actions"): the turn ended with the agent still in plan
     * mode {@code planMode}. {@code implement} is the mode Implement and Approve only switch to, null when the agent
     * offers none that is safe to pick; {@code text} is the plan as the agent wrote it (its last reply), "" for none.
     * {@code id} names it to {@link TranscriptModel#answerPlan}. Kept in the transcript, so a view shown later, or
     * after the agent was released while idle, still offers the plan's actions (ADE review 2026-12-10, L3).
     */
    record PlanWait(long id, AcpJson.ModeInfo planMode, AcpJson.@Nullable ModeInfo implement, String text)
            implements TranscriptEvent {
        @Override
        public int chars() {
            return text.length();
        }
    }

    /** How a plan was answered: what its card says afterwards. */
    enum PlanOutcome {
        /** Approved, and the agent carries it out. */
        IMPLEMENT,
        /** Approved; the work starts with the next prompt. */
        APPROVE,
        /** Rejected: the agent keeps planning. */
        REJECT,
        /** Left unanswered: the user left plan mode by hand. */
        LEFT
    }

    /**
     * Plan {@code id} (a {@link PlanWait}'s, or a plan permission request's) was answered with {@code outcome}. Kept,
     * so a chat shown again does not offer a rejected plan again (ADE review 2026-12-10, T5).
     */
    record PlanAnswered(long id, PlanOutcome outcome) implements TranscriptEvent {}

    /**
     * Plan {@code planId} as the agent wrote it, in Markdown ({@code plan_update}; docs/ade-transcript.md, "Plans an
     * agent writes"): the whole plan, which replaces the one with the same id. The model keeps it where the plan first
     * came, as a tool call's updates, and a view shows the plan there, updated in place. {@code asked}: the agent asks
     * for this plan's approval too (a plan permission request with the same text, before or after it), so the
     * approval card is the plan and a view shows no card of its own for it ({@link TranscriptModel#planAsked}).
     */
    record PlanText(String planId, String markdown, boolean asked) implements TranscriptEvent {
        /** A plan written, its approval not asked for (yet). */
        public PlanText(String planId, String markdown) {
            this(planId, markdown, false);
        }

        @Override
        public int chars() {
            return markdown.length();
        }
    }

    /** The agent took plan {@code planId} back ({@code plan_removed}): it is no longer the plan to follow. */
    record PlanRemoved(String planId) implements TranscriptEvent {}

    /**
     * A subagent run was announced, or changed ({@link TranscriptModel#subagent}): {@code run} is its state now. Its
     * first event holds the run's place in the transcript; a view updates the run with the same id in place, and a
     * replay gives the run's latest state there, followed by its steps. A view that does not draw runs leaves this
     * out: the tool call that started the run is shown as before (docs/ade-side-sessions.md, part A).
     */
    record Subagent(SubagentRun run) implements TranscriptEvent {
        @Override
        public int chars() {
            return run.chars();
        }
    }

    /**
     * A step of subagent run {@code run} (its state after the step): {@code step} is one of its tool calls, new or
     * updated ({@link ToolCall}, merged into the run as a top-level call is), or a chunk of its reply or thinking
     * ({@link AgentText}, {@link Thought}). Never an entry of the transcript itself: the run keeps its steps, within
     * the model's bounds. A view that does not draw runs leaves it out, so a subagent's steps never show as the
     * parent's.
     */
    record SubagentStep(SubagentRun run, TranscriptEvent step) implements TranscriptEvent {
        @Override
        public int chars() {
            return step.chars();
        }
    }

    /** The transcript was emptied (a new chat, another agent, a chat reopened). */
    record Cleared() implements TranscriptEvent {}

    // --- state --------------------------------------------------------------------------------------

    /** The chat's title ("" for none yet). */
    record Title(String title) implements TranscriptEvent {
        @Override
        public boolean isState() {
            return true;
        }
    }

    /** The agent's name. */
    record AgentLabel(String name) implements TranscriptEvent {
        @Override
        public boolean isState() {
            return true;
        }
    }

    /** The model's name, or null for none shown. */
    record ModelLabel(@Nullable String name) implements TranscriptEvent {
        @Override
        public boolean isState() {
            return true;
        }
    }

    /** The mode's name, or null for none shown. */
    record ModeLabel(@Nullable String name) implements TranscriptEvent {
        @Override
        public boolean isState() {
            return true;
        }
    }

    /**
     * The usage line ("$0.01 · 12k / 128k tokens"), or null for none, and what the session cost so far as its agent
     * reports it, or null where it does not (an objective's budget, O10).
     */
    record Usage(@Nullable String text, @Nullable Double cost) implements TranscriptEvent {
        /** A usage line with no cost. */
        public Usage(@Nullable String text) {
            this(text, null);
        }

        @Override
        public boolean isState() {
            return true;
        }
    }

    /**
     * How much of the context window is used: {@code used} of {@code size} tokens, and the parts it comes to
     * ({@code parts}, empty when the agent did not say).
     */
    record ContextUse(long used, long size, List<AcpJson.ContextPart> parts) implements TranscriptEvent {
        public ContextUse {
            parts = List.copyOf(parts);
        }

        /** A context use that does not break the context down. */
        public ContextUse(long used, long size) {
            this(used, size, List.of());
        }

        @Override
        public boolean isState() {
            return true;
        }
    }

    /** The turn's plan (empty: none). */
    record Plan(List<AcpJson.PlanEntry> entries) implements TranscriptEvent {
        public Plan {
            entries = List.copyOf(entries);
        }

        @Override
        public boolean isState() {
            return true;
        }
    }

    /** Whether a turn runs. */
    record Busy(boolean busy) implements TranscriptEvent {
        @Override
        public boolean isState() {
            return true;
        }
    }
}
