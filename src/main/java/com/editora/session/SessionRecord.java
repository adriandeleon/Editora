package com.editora.session;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * One chat in the {@link SessionCatalog}: what the sessions sidebar shows and what resuming it needs, but not what
 * was said (that is the chat's transcript, {@link SessionCatalog#transcriptFile}). Immutable; change one with the
 * {@code with…} methods and {@link SessionCatalog#update}.
 *
 * @param id this catalog's own id for the chat: a file-name-safe token ({@link #isValidId}), also the name of its
 *     transcript file. Never the agent's session id, which is not known before the agent answers and may change
 *     when a chat is resumed under another agent.
 * @param agentId the agent client that runs the chat ({@code claude}, {@code editora}, …)
 * @param acpSessionId the agent's own session id once it has one, used to resume; null before the first turn
 * @param projectFolder the project folder the chat belongs to (the sidebar groups by it)
 * @param worktreeFolder the worktree the chat works in when it has its own; null when it works in the project
 * @param branch the worktree's branch, if any
 * @param baseBranch the branch the worktree was cut from, if any
 * @param title the chat's title; may be empty, and the view then shows a placeholder
 * @param status what the chat is doing (the sidebar's glyph)
 * @param model the model picked for the chat, if one was
 * @param mode the agent mode picked for the chat, if one was
 * @param pinned kept at the top of its group
 * @param archived hidden from the sidebar's main list until unarchived or deleted
 * @param unread something happened in the chat since it was last shown (a bold title)
 * @param createdAt when the chat was created, epoch milliseconds
 * @param updatedAt when the chat last had a turn, epoch milliseconds (the list's order)
 * @param lastRecap the recap of the chat's last wrap-up, if any
 * @param prNumber the pull request the chat opened, or 0
 * @param forge the forge that pull request is on ({@code github}, {@code gitlab}), if any
 * @param reviewedFiles the files marked as reviewed in the ADE's Diff pane: each file's path (relative to the chat's
 *     folder, forward slashes) to the fingerprint of its text when it was marked ({@code AdeReviewed}). A file whose
 *     text changes since is no longer reviewed. Never null; empty for none
 * @param worktreeSnapshot the ref ({@code refs/editora/snapshots/<id>}) that keeps the chat's worktree as it was
 *     when the worktree was removed, uncommitted and new files included; reopening the chat makes the worktree again
 *     from it. Null when there is none
 * @param baseTyped the user typed {@code baseBranch} in the New session dialog; false when it was left blank and is
 *     the branch (or commit) the project had checked out then. Only a typed base is offered again for the project's
 *     next session (ADE review round 2, W5)
 * @param merged how the worktree's branch went back into its base from the ADE ({@code merge}, {@code squash} or
 *     {@code cherry-pick}, {@link WayBack}); null while it has not. "Ready to merge" no longer applies to a chat whose
 *     branch is still at {@code mergedHead}
 * @param mergedHead the branch's commit that went back, when {@code merged} is set
 * @param parentId the catalog id of the chat that started this one as a side session; null for a top-level chat.
 *     {@link SessionCatalog} keeps the links whole: the parent exists, no chat is its own ancestor, and a family is
 *     at most two levels below its top chat (docs/ade-side-sessions.md, D6). A blank or invalid id reads as null
 * @param startedBy who started the chat: the user, or the parent's agent through {@code start_session}. Never null;
 *     {@link StartedBy#USER} when not stored
 * @param notesSeenAt on a parent: the newest child turn end (epoch milliseconds) its agent has been told about; 0
 *     for none
 * @param autofix the chat's Auto-fix (docs/ade-autofix.md, "Stored"); null when it has none, which is off. Optional,
 *     with no schema bump (D10): an older build drops it on its next write, which turns Auto-fix off
 * @param markedDone the user marked the chat done (docs/ade-sessions.md, "Marking a session done"): its sidebar row is
 *     dimmed with a ✓ and sorts after its group's other chats. Not archived and not stopped; a turn that starts or a
 *     question that waits on the user clears it ({@link #withStatus}). Schema 3 of the catalog
 * @param extraFolders more folders the chat's agent works in beside its own (absolute paths; G16): Claude Code gets
 *     each as {@code --add-dir}. Never null, empty for none. Optional, with no schema bump (as {@code autofix}): an
 *     older build drops them on its next write
 * @param extras what the agent's window tools keep ({@link SessionExtras}): whether the user named the chat by hand,
 *     how its transcript is shown, and the side sessions its agent proposed. Never null; optional in the catalog, with
 *     no schema bump
 */
public record SessionRecord(
        String id,
        String agentId,
        @Nullable String acpSessionId,
        String projectFolder,
        @Nullable String worktreeFolder,
        @Nullable String branch,
        @Nullable String baseBranch,
        String title,
        Status status,
        @Nullable String model,
        @Nullable String mode,
        boolean pinned,
        boolean archived,
        boolean unread,
        long createdAt,
        long updatedAt,
        @Nullable String lastRecap,
        int prNumber,
        @Nullable String forge,
        Map<String, String> reviewedFiles,
        @Nullable String worktreeSnapshot,
        boolean baseTyped,
        @Nullable String merged,
        @Nullable String mergedHead,
        @Nullable String parentId,
        StartedBy startedBy,
        long notesSeenAt,
        @Nullable AutofixRecord autofix,
        boolean markedDone,
        List<String> extraFolders,
        SessionExtras extras) {

    /** Who started a chat ({@link #startedBy}). */
    public enum StartedBy {
        /** The user: New session, or New Side Session on a chat. */
        USER,
        /** The parent chat's agent, through {@code start_session}. */
        AGENT;

        /** The value stored as {@code name}, case-insensitively; {@link #USER} for anything else. */
        static StartedBy parse(@Nullable String name) {
            return name != null && name.strip().equalsIgnoreCase(AGENT.name()) ? AGENT : USER;
        }
    }

    /** What a chat is doing. Each has its own glyph in the sidebar (docs/ade-ui-design.md, "Status of a session"). */
    public enum Status {
        /** Nothing running: a new chat, a resumed one, or one whose agent was released. */
        IDLE,
        /** A turn is running. */
        WORKING,
        /** The chat waits on the user: a permission card or a question. */
        NEEDS_YOU,
        /** The last turn finished. */
        DONE,
        /** The last turn ended in an error. */
        FAILED;

        /** The status stored as {@code name}, case-insensitively; {@link #IDLE} for anything else. */
        static Status parse(@Nullable String name) {
            if (name != null) {
                try {
                    return valueOf(name.strip().toUpperCase(Locale.ROOT).replace('-', '_'));
                } catch (IllegalArgumentException unknown) {
                    // A status a newer build added: show the chat as idle rather than drop it.
                }
            }
            return IDLE;
        }
    }

    /** Letters, digits, {@code .}, {@code _} and {@code -}; not starting with a dot. Safe as a file name everywhere. */
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9._-]{0,127}");

    public SessionRecord {
        Objects.requireNonNull(id, "id");
        if (!isValidId(id)) {
            throw new IllegalArgumentException("Not a session id: " + id);
        }
        Objects.requireNonNull(agentId, "agentId");
        Objects.requireNonNull(projectFolder, "projectFolder");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(status, "status");
        prNumber = Math.max(0, prNumber);
        reviewedFiles = reviewedFiles == null ? Map.of() : Map.copyOf(reviewedFiles);
        if (worktreeSnapshot != null && worktreeSnapshot.isBlank()) {
            worktreeSnapshot = null;
        }
        if (!isValidId(parentId)) {
            parentId = null;
        }
        startedBy = startedBy == null ? StartedBy.USER : startedBy;
        notesSeenAt = Math.max(0, notesSeenAt);
        if (autofix != null && !autofix.worthKeeping()) {
            autofix = null;
        }
        extras = extras == null ? SessionExtras.NONE : extras;
        extraFolders = extraFolders == null ? List.of() : List.copyOf(extraFolders);
    }

    /** A record with nothing in {@link #extras}: the shape before it (the catalog's older readers and tests). */
    public SessionRecord(
            String id,
            String agentId,
            @Nullable String acpSessionId,
            String projectFolder,
            @Nullable String worktreeFolder,
            @Nullable String branch,
            @Nullable String baseBranch,
            String title,
            Status status,
            @Nullable String model,
            @Nullable String mode,
            boolean pinned,
            boolean archived,
            boolean unread,
            long createdAt,
            long updatedAt,
            @Nullable String lastRecap,
            int prNumber,
            @Nullable String forge,
            Map<String, String> reviewedFiles,
            @Nullable String worktreeSnapshot,
            boolean baseTyped,
            @Nullable String merged,
            @Nullable String mergedHead,
            @Nullable String parentId,
            StartedBy startedBy,
            long notesSeenAt,
            @Nullable AutofixRecord autofix,
            boolean markedDone,
            List<String> extraFolders) {
        this(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                SessionExtras.NONE);
    }

    /**
     * A record with no extra folders: the shape before {@link #extraFolders} (older readers and tests), marked done
     * or not.
     */
    public SessionRecord(
            String id,
            String agentId,
            @Nullable String acpSessionId,
            String projectFolder,
            @Nullable String worktreeFolder,
            @Nullable String branch,
            @Nullable String baseBranch,
            String title,
            Status status,
            @Nullable String model,
            @Nullable String mode,
            boolean pinned,
            boolean archived,
            boolean unread,
            long createdAt,
            long updatedAt,
            @Nullable String lastRecap,
            int prNumber,
            @Nullable String forge,
            Map<String, String> reviewedFiles,
            @Nullable String worktreeSnapshot,
            boolean baseTyped,
            @Nullable String merged,
            @Nullable String mergedHead,
            @Nullable String parentId,
            StartedBy startedBy,
            long notesSeenAt,
            @Nullable AutofixRecord autofix,
            boolean markedDone) {
        this(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                List.of());
    }

    /** A record not marked done: the shape before {@link #markedDone} (the catalog's older readers and tests). */
    public SessionRecord(
            String id,
            String agentId,
            @Nullable String acpSessionId,
            String projectFolder,
            @Nullable String worktreeFolder,
            @Nullable String branch,
            @Nullable String baseBranch,
            String title,
            Status status,
            @Nullable String model,
            @Nullable String mode,
            boolean pinned,
            boolean archived,
            boolean unread,
            long createdAt,
            long updatedAt,
            @Nullable String lastRecap,
            int prNumber,
            @Nullable String forge,
            Map<String, String> reviewedFiles,
            @Nullable String worktreeSnapshot,
            boolean baseTyped,
            @Nullable String merged,
            @Nullable String mergedHead,
            @Nullable String parentId,
            StartedBy startedBy,
            long notesSeenAt,
            @Nullable AutofixRecord autofix) {
        this(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                false);
    }

    /** A record with no Auto-fix: the shape before {@link #autofix} (the catalog's older readers and tests). */
    public SessionRecord(
            String id,
            String agentId,
            @Nullable String acpSessionId,
            String projectFolder,
            @Nullable String worktreeFolder,
            @Nullable String branch,
            @Nullable String baseBranch,
            String title,
            Status status,
            @Nullable String model,
            @Nullable String mode,
            boolean pinned,
            boolean archived,
            boolean unread,
            long createdAt,
            long updatedAt,
            @Nullable String lastRecap,
            int prNumber,
            @Nullable String forge,
            Map<String, String> reviewedFiles,
            @Nullable String worktreeSnapshot,
            boolean baseTyped,
            @Nullable String merged,
            @Nullable String mergedHead,
            @Nullable String parentId,
            StartedBy startedBy,
            long notesSeenAt) {
        this(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                null,
                false);
    }

    /** True when {@code id} can name a chat: a file-name-safe token, and not the catalog's own index. */
    public static boolean isValidId(@Nullable String id) {
        return id != null && ID.matcher(id).matches() && !id.equalsIgnoreCase(SessionCatalog.INDEX_FILE_NAME);
    }

    /** A fresh id for a new chat. */
    public static String newId() {
        return UUID.randomUUID().toString();
    }

    /** A new, idle chat with a fresh id, created and updated at {@code now} (epoch milliseconds). */
    public static SessionRecord create(String agentId, String projectFolder, String title, long now) {
        return new SessionRecord(
                newId(),
                agentId,
                null,
                projectFolder,
                null,
                null,
                null,
                title,
                Status.IDLE,
                null,
                null,
                false,
                false,
                false,
                now,
                now,
                null,
                0,
                null,
                Map.of(),
                null,
                false,
                null,
                null,
                null,
                StartedBy.USER,
                0L);
    }

    public SessionRecord withTitle(String value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                value,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /**
     * This chat with status {@code value}. A turn that starts ({@link Status#WORKING}) or a question that waits on the
     * user ({@link Status#NEEDS_YOU}) is new activity: it clears {@link #markedDone}.
     */
    public SessionRecord withStatus(Status value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                value,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone && value != Status.WORKING && value != Status.NEEDS_YOU,
                extraFolders,
                extras);
    }

    public SessionRecord withAcpSessionId(@Nullable String value) {
        return new SessionRecord(
                id,
                agentId,
                value,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /** The chat in its own worktree {@code folder} on {@code branch}, cut from {@code base}; all null for none. */
    public SessionRecord withWorktree(@Nullable String folder, @Nullable String newBranch, @Nullable String base) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                folder,
                newBranch,
                base,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    public SessionRecord withModelAndMode(@Nullable String newModel, @Nullable String newMode) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                newModel,
                newMode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    public SessionRecord withPinned(boolean value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                value,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    public SessionRecord withArchived(boolean value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                value,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    public SessionRecord withUnread(boolean value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                value,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /** The chat as of a turn at {@code now} (epoch milliseconds). */
    public SessionRecord withUpdatedAt(long now) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                now,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    public SessionRecord withLastRecap(@Nullable String value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                value,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /** The pull request {@code number} on {@code newForge}; 0 and null for none. */
    public SessionRecord withPullRequest(int number, @Nullable String newForge) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                number,
                newForge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /** The files marked as reviewed in the Diff pane, path to fingerprint; empty for none. */
    public SessionRecord withReviewedFiles(Map<String, String> value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                value,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /** The ref that keeps the removed worktree's state; null for none. */
    public SessionRecord withWorktreeSnapshot(@Nullable String value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                value,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /** Whether the user typed the base the worktree was cut from ({@link #baseTyped}). */
    public SessionRecord withBaseTyped(boolean value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                value,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /**
     * The worktree's branch went back into its base as {@code way}, at commit {@code head} of the branch; null and
     * null: it has not (or the chat left its worktree).
     */
    public SessionRecord withMerged(@Nullable WayBack way, @Nullable String head) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                way == null ? null : way.id(),
                way == null ? null : head,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /**
     * A side session of chat {@code parent}, started by {@code by}; a null {@code parent} makes it a top-level chat
     * (and keeps who started it). Only {@link SessionCatalog#add} and {@link SessionCatalog#update} check the link.
     */
    public SessionRecord withParent(@Nullable String parent, StartedBy by) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parent,
                by,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /** The newest child turn end, epoch milliseconds, the chat's agent has been told about ({@link #notesSeenAt}). */
    public SessionRecord withNotesSeenAt(long value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                value,
                autofix,
                markedDone,
                extraFolders,
                extras);
    }

    /** This chat's Auto-fix, {@code null} for none (off). */
    public SessionRecord withAutofix(@Nullable AutofixRecord value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                value,
                markedDone,
                extraFolders,
                extras);
    }

    public SessionRecord withExtras(SessionExtras value) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                extraFolders,
                value);
    }

    /**
     * This chat with {@code folders} as its extra folders (G16): absolute paths the agent may also read and write,
     * beside its own folder. Claude Code takes them as {@code --add-dir} when it next starts.
     */
    public SessionRecord withExtraFolders(List<String> folders) {
        return new SessionRecord(
                id,
                agentId,
                acpSessionId,
                projectFolder,
                worktreeFolder,
                branch,
                baseBranch,
                title,
                status,
                model,
                mode,
                pinned,
                archived,
                unread,
                createdAt,
                updatedAt,
                lastRecap,
                prNumber,
                forge,
                reviewedFiles,
                worktreeSnapshot,
                baseTyped,
                merged,
                mergedHead,
                parentId,
                startedBy,
                notesSeenAt,
                autofix,
                markedDone,
                folders,
                extras);
    }

    /** This chat marked done, or not ({@link #markedDone}). */
    public SessionRecord withMarkedDone(boolean value) {
        return value == markedDone
                ? this
                : new SessionRecord(
                        id,
                        agentId,
                        acpSessionId,
                        projectFolder,
                        worktreeFolder,
                        branch,
                        baseBranch,
                        title,
                        status,
                        model,
                        mode,
                        pinned,
                        archived,
                        unread,
                        createdAt,
                        updatedAt,
                        lastRecap,
                        prNumber,
                        forge,
                        reviewedFiles,
                        worktreeSnapshot,
                        baseTyped,
                        merged,
                        mergedHead,
                        parentId,
                        startedBy,
                        notesSeenAt,
                        autofix,
                        value,
                        extraFolders,
                        extras);
    }

    /** Whether the user named the chat by hand (Rename): its agent's {@code set_title} then leaves it alone. */
    public boolean titleSetByUser() {
        return extras.titleSetByUser();
    }

    /** Whether the chat's Auto-fix switch is on. */
    public boolean autofixOn() {
        AutofixRecord a = autofix;
        return a != null && a.on();
    }

    /** True for a side session: a chat with a parent ({@link #parentId}). */
    public boolean hasParent() {
        return parentId != null;
    }

    /** How the branch went back, or null ({@link #merged}); an unknown word reads as null. */
    public @Nullable WayBack wayBack() {
        return WayBack.of(merged);
    }

    /** How a worktree's branch goes back into its base from the ADE (docs/ade-worktrees.md, "Ways back"). */
    public enum WayBack {
        /** A merge commit on the base, never a fast-forward ({@code --no-ff}). */
        MERGE("merge"),
        /** One commit on the base with every change of the branch. */
        SQUASH("squash"),
        /** The branch's commits copied onto the base, one by one. */
        CHERRY_PICK("cherry-pick");

        private final String id;

        WayBack(String id) {
            this.id = id;
        }

        /** The word stored in the catalog. */
        public String id() {
            return id;
        }

        /** The way stored as {@code id}, or null for none or an unknown word. */
        public static @Nullable WayBack of(@Nullable String id) {
            for (WayBack w : values()) {
                if (w.id.equals(id)) {
                    return w;
                }
            }
            return null;
        }
    }
}
