package com.editora.ui;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

/**
 * The cap on a project's session worktrees (docs/ade-worktrees.md, "The cap"): at most {@link #CAP} sessions of one
 * project hold a worktree. A new session that would go over offers to remove the worktrees of the oldest sessions that
 * are done with: not pinned, not running, and archived, idle or done. Nothing is removed without asking, and each one
 * removed keeps a snapshot, so reopening its session makes it again. Pure.
 */
final class AdeWorktreeCap {

    /** How many session worktrees a project keeps before a new one offers to remove the oldest. */
    static final int CAP = 15;

    /**
     * A new worktree would make {@code count} for the project, over the cap: {@code remove} are the sessions whose
     * worktrees it offers to remove, oldest first (fewer than it takes to get under the cap, or none, when the rest
     * are pinned or running).
     */
    record Over(int count, List<SessionRecord> remove) {}

    private AdeWorktreeCap() {}

    /**
     * Whether a new worktree for {@code project} goes over {@code cap}, given the catalog's {@code records} and the
     * {@code live} sessions (ids of chats whose agent runs in a window: never offered); null when it does not.
     */
    static @Nullable Over over(List<SessionRecord> records, Path project, Set<String> live, int cap) {
        Path p = project.toAbsolutePath().normalize();
        List<SessionRecord> holding = records.stream()
                .filter(r -> hasWorktree(r) && sameFolder(r.projectFolder(), p))
                .toList();
        int count = (int) holding.stream()
                        .map(SessionRecord::worktreeFolder)
                        .distinct() // C13: an objective handed on has two sessions in one
                        .count()
                + 1;
        if (count <= cap) {
            return null;
        }
        List<SessionRecord> offered = holding.stream()
                .filter(r -> removable(r, live) && !shared(r, holding))
                .sorted(Comparator.comparingLong(SessionRecord::updatedAt).thenComparing(SessionRecord::id))
                .limit(count - cap)
                .toList();
        return new Over(count, offered);
    }

    /** Whether another session of {@code all} that is not archived works in {@code r}'s worktree too (C13). */
    static boolean shared(SessionRecord r, List<SessionRecord> all) {
        return hasWorktree(r)
                && all.stream()
                        .anyMatch(x -> !x.id().equals(r.id())
                                && !x.archived()
                                && java.util.Objects.equals(x.worktreeFolder(), r.worktreeFolder()));
    }

    /** Whether {@code r}'s worktree may be offered: not pinned, not running, and archived, idle or done. */
    static boolean removable(SessionRecord r, Set<String> live) {
        if (r.pinned() || running(r, live)) {
            return false;
        }
        return r.archived() || r.status() == SessionRecord.Status.IDLE || r.status() == SessionRecord.Status.DONE;
    }

    /** Whether {@code r} runs: a turn going or waiting on you, or its agent live in a window. */
    static boolean running(SessionRecord r, Set<String> live) {
        return live.contains(r.id())
                || r.status() == SessionRecord.Status.WORKING
                || r.status() == SessionRecord.Status.NEEDS_YOU;
    }

    static boolean hasWorktree(SessionRecord r) {
        return r.worktreeFolder() != null && !r.worktreeFolder().isBlank();
    }

    private static boolean sameFolder(String folder, Path project) {
        if (folder.isBlank()) {
            return false;
        }
        try {
            return Path.of(folder).toAbsolutePath().normalize().equals(project);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
