package com.editora.ui;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import com.editora.perf.OffFx;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

/**
 * Which ADE chats are ready to merge (decision 8, docs/ade-plan.md): done, on a worktree branch that has commits its
 * base branch does not. The status enum stays as it is; this is derived from it and from git.
 *
 * <p>Git is asked off the FX thread, once per state of a chat: again only when its record changes (a turn ends, the
 * branch or base changes), or when the window comes back to the front after a while ({@link #refresh}), where a merge
 * done outside may have emptied the branch. Never per frame. FX thread.
 */
final class AdeReadyToMerge {

    /** The off-FX work's thread name and blocking site. */
    static final String SITE = "AdeReadyToMerge.git";

    /** The least time between two {@link #refresh}es that ask git again. */
    static final long REFRESH_MILLIS = 30_000;

    /**
     * What git was asked about for a chat: asked again when any of it changes. {@code wentBack} is the branch's commit
     * that went back into the base from the session header (squash, cherry-pick or merge,
     * {@link SessionRecord#mergedHead}): the commits up to it are in the base in another shape, so only later ones count.
     */
    record Key(
            String folder,
            String branch,
            String base,
            @Nullable String wentBack,
            long updatedAt) {}

    private final Consumer<Set<String>> changed;
    private final Map<String, Key> asked = new HashMap<>();
    private final Set<String> ready = new HashSet<>();
    private List<SessionRecord> last = List.of();
    private long refreshedAt;
    private boolean disposed;

    /** Test seam: the git commands, the system's git by default. */
    AdeWorktrees.Git git = AdeWorktrees.SYSTEM;

    /** Test seam: the clock {@link #refresh} reads. */
    LongSupplier clock = System::currentTimeMillis;

    /** @param changed hears the ids of the chats ready to merge, each time that set changes (FX thread) */
    AdeReadyToMerge(Consumer<Set<String>> changed) {
        this.changed = changed;
    }

    /** The catalog's chats changed: git is asked about each done worktree chat whose state it has not seen. */
    void update(List<SessionRecord> records) {
        if (disposed) {
            return;
        }
        last = records;
        Set<String> candidates = new HashSet<>();
        for (SessionRecord r : records) {
            Key key = keyOf(r);
            if (key == null) {
                continue;
            }
            candidates.add(r.id());
            if (!key.equals(asked.get(r.id()))) {
                ask(r.id(), key);
            }
        }
        asked.keySet().retainAll(candidates);
        if (ready.retainAll(candidates)) {
            changed.accept(Set.copyOf(ready));
        }
    }

    /**
     * Asks git again about every done worktree chat, at most once per {@link #REFRESH_MILLIS}: the window came to the
     * front, and a merge or a commit made elsewhere may have changed a branch.
     */
    void refresh() {
        long now = clock.getAsLong();
        if (disposed || now - refreshedAt < REFRESH_MILLIS) {
            return;
        }
        refreshedAt = now;
        asked.clear();
        update(last);
    }

    /** The ids of the chats ready to merge now. */
    Set<String> ready() {
        return Set.copyOf(ready);
    }

    void dispose() {
        disposed = true;
        asked.clear();
    }

    private void ask(String id, Key key) {
        asked.put(id, key);
        AdeWorktrees.Git commands = git;
        OffFx.then(
                SITE,
                () -> AdeWorktrees.unmerged(commands, Path.of(key.folder()), key.branch(), key.base(), key.wentBack()),
                answer -> {
                    if (disposed || !key.equals(asked.get(id))) {
                        return; // the chat changed, or left, while git was asked: a newer answer is on its way
                    }
                    boolean now = answer.ok() && answer.or(0) > 0;
                    if (now ? ready.add(id) : ready.remove(id)) {
                        changed.accept(Set.copyOf(ready));
                    }
                });
    }

    /**
     * What git is asked about {@code r}: its worktree folder, branch and base when it is done and has all three; null
     * when it cannot be ready to merge. Pure.
     */
    static @Nullable Key keyOf(SessionRecord r) {
        String folder = r.worktreeFolder();
        String branch = r.branch();
        String base = r.baseBranch();
        if (r.status() != SessionRecord.Status.DONE
                || r.archived()
                || folder == null
                || folder.isBlank()
                || branch == null
                || branch.isBlank()
                || base == null
                || base.isBlank()) {
            return null;
        }
        String wentBack = r.wayBack() == null ? null : r.mergedHead();
        return new Key(folder, branch, base, wentBack == null || wentBack.isBlank() ? null : wentBack, r.updatedAt());
    }
}
