package com.editora.ui;

import java.nio.file.Path;
import java.util.Objects;

import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

/**
 * One chat an ADE window shows (docs/ade-sessions.md): run here, as an {@link AgentSession} in an
 * {@link AdeChatPlace} ({@code session}), or by an IDE window's AI Agent panel ({@code ide}). {@link AdeSessions}
 * holds them by catalog record id. FX thread.
 */
final class AdeChat {
    final String id;
    final @Nullable AgentSession session;
    final @Nullable AgentCoordinator ide;
    final @Nullable AdeChatPlace place;
    /** Whether it waits on you now, as far as its notification goes: the first ask posts, the rest do not. */
    boolean waiting;
    /** What the agent is told with the next prompt after a rewind (Rewind to here), or null. */
    @Nullable
    String rewindNote;

    /**
     * Fork from here for an agent that cannot copy a conversation (H10): the parent's conversation up to the fork, sent
     * once, with the first prompt. Not shown under the prompt: a line in the transcript says it went. Null when none.
     */
    @Nullable
    String forkNote;

    /**
     * The prompt a side session's note started on this chat as its parent (docs/ade-side-sessions.md, D7), until it is
     * sent: it carries the notes alone, and is never given back to the composer. Null when none waits.
     */
    AgentPanel.@Nullable Outgoing wake;

    /**
     * The prompt Auto-fix started on this chat (docs/ade-autofix.md, "Waking the chat"), until it is sent: not the
     * user's, never given back to the composer. Null when none waits.
     */
    AgentPanel.@Nullable Outgoing autofix;

    /** What {@link #autofix} is about (the pull request and its events), heading its card. */
    String autofixAbout = "";

    /** Whether the turn running now is Auto-fix's: its end does not wake a parent (D13). */
    boolean autofixTurn;

    /**
     * Where the chat will run, chosen in the composer until its first prompt (G18): the project folder or a new
     * worktree, which the first prompt makes and names. Null once the first prompt went, or for a chat that started
     * with one.
     */
    AdePlaceChip.@Nullable Choice runsIn;

    /** Whether the worktree its first prompt asked for is being made: another prompt waits in the composer. */
    boolean placing;

    /**
     * The prompt turn the chat was at when it stopped being shown (Since you left, H12), or -1 while it is shown or
     * was never left.
     */
    int awayTurn = -1;

    /** Whether {@link #awayTurn} still ran when the chat stopped being shown. */
    boolean awayBusy;

    /** When it began waiting on you ({@link #waiting}), by the wall clock in milliseconds; for the Attention counts. */
    long waitingSince;

    AdeChat(String id, AgentSession session, AdeChatPlace place) {
        this.id = id;
        this.session = session;
        this.ide = null;
        this.place = place;
    }

    AdeChat(String id, AgentCoordinator ide) {
        this.id = id;
        this.session = null;
        this.ide = ide;
        this.place = null;
    }

    TranscriptModel transcript() {
        AgentCoordinator window = ide;
        AgentSession own = session;
        return window != null
                ? window.transcript()
                : Objects.requireNonNull(own).transcript();
    }

    /** The agent session the chat runs as, or null before it started. */
    @Nullable
    String acpSessionId() {
        AgentCoordinator window = ide;
        AgentSession own = session;
        return window != null ? window.session().sessionId() : own == null ? null : own.sessionId();
    }

    String agentName() {
        AgentCoordinator window = ide;
        AgentSession own = session;
        return window != null
                ? window.session().agent().displayName()
                : Objects.requireNonNull(own).agent().displayName();
    }

    /**
     * The session the chat's agent runs as: its own, or the IDE window's. Its change sets record the chat's turns
     * (Rewind to here), and its modes are the plan actions'.
     */
    AgentSession agentSession() {
        AgentCoordinator window = ide;
        return window != null ? window.session() : Objects.requireNonNull(session);
    }

    /**
     * Whether this chat, made here, has to resume its agent session to go on: it has one ({@code record} names it),
     * but its agent is gone (a resume that failed or was declined, an agent that ended) and nothing is starting. Its
     * next prompt would otherwise open a new agent session in its place (ADE review 2026-12, H2).
     */
    boolean needsResume(SessionRecord record) {
        AgentSession own = session;
        return own != null
                && record.acpSessionId() != null
                && !own.isLive()
                && !own.transcript().busy();
    }

    /** What the side panes know of this chat: its transcript, the folder it works in, its session, its record. */
    AdePane.Context context(SessionRecord record) {
        AgentSession own = session != null ? session : ide == null ? null : ide.session();
        Path folder = place != null ? place.folder() : folderOf(record);
        return new AdePane.Context(transcript(), folder, own, record);
    }

    /** Whether {@code ide}'s window still runs agent session {@code acpSessionId}, live or starting. */
    static boolean runsInIde(AgentCoordinator ide, @Nullable String acpSessionId) {
        return acpSessionId != null && ide.session().runsOrStarts(acpSessionId);
    }

    /** The folder a chat works in: its worktree, else its project; null for a chat with no folder. */
    static @Nullable Path folderOf(SessionRecord r) {
        String folder =
                r.worktreeFolder() != null && !r.worktreeFolder().isBlank() ? r.worktreeFolder() : r.projectFolder();
        if (folder.isBlank()) {
            return null;
        }
        try {
            return Path.of(folder);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
