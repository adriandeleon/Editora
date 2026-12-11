package com.editora.github;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

/**
 * What an Auto-fix watch remembers between polls so a poll asks the forge less: GitLab's signed-in username (its own
 * notes are never events) and each note author's access to the project, read once (a member lookup per new author).
 * GitHub's one query carries both, so its polls leave this empty. One per watched pull request; safe across threads.
 */
public final class PrWatchMemo {

    private volatile @Nullable String viewer;

    private final Map<Long, PrWatchAnswer.Access> access = new ConcurrentHashMap<>();

    /** The signed-in login, or {@code null} before it was read. */
    public @Nullable String viewer() {
        return viewer;
    }

    void viewer(String login) {
        viewer = login;
    }

    /** User {@code id}'s access as read before, or {@code null}. */
    PrWatchAnswer.@Nullable Access access(long id) {
        return access.get(id);
    }

    void access(long id, PrWatchAnswer.Access a) {
        if (a != PrWatchAnswer.Access.UNKNOWN) { // a failed lookup is asked again next time
            access.put(id, a);
        }
    }

    /** How many authors' access is known. */
    public int knownAuthors() {
        return access.size();
    }
}
