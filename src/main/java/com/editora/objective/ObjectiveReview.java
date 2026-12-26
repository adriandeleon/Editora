package com.editora.objective;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What review knows of an objective (O8): the turns that changed its files, and what the developer said of its groups.
 *
 * @param turns the turns that changed files, oldest first, one per {@link TurnRecord#key}, at most {@link #MAX_TURNS}
 * @param marks what the developer said of each group, one per {@link GroupReview#key}
 */
public record ObjectiveReview(List<TurnRecord> turns, List<GroupReview> marks) {

    /** No turn recorded, nothing said. */
    public static final ObjectiveReview NONE = new ObjectiveReview(List.of(), List.of());

    /** Most turns kept: past it the oldest go first, and their files with them. */
    public static final int MAX_TURNS = 100;

    public ObjectiveReview {
        turns = List.copyOf(turns);
        marks = List.copyOf(marks);
        if (turns.stream().map(TurnRecord::key).distinct().count() != turns.size()) {
            throw new IllegalArgumentException("Turns repeat");
        }
        if (marks.stream().map(GroupReview::key).distinct().count() != marks.size()) {
            throw new IllegalArgumentException("Group marks repeat");
        }
    }

    /** The files its turns changed, each once, sorted (C3: what the card and Mission Control count). */
    public List<String> files() {
        java.util.TreeSet<String> files = new java.util.TreeSet<>();
        turns.forEach(t -> files.addAll(t.files()));
        return List.copyOf(files);
    }

    /** Whether any turn changed a file. */
    public boolean exists() {
        return !turns.isEmpty();
    }

    /** What the developer said of group {@code key}, if anything. */
    public Optional<GroupReview> mark(String key) {
        return marks.stream().filter(m -> m.key().equals(key)).findFirst();
    }

    /** With {@code turn} recorded: in place of the same turn, else last; the oldest dropped past {@link #MAX_TURNS}. */
    ObjectiveReview withTurn(TurnRecord turn) {
        List<TurnRecord> list = new ArrayList<>(turns);
        int at = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).key().equals(turn.key())) {
                at = i;
            }
        }
        if (at >= 0) {
            list.set(at, turn);
        } else {
            list.add(turn);
        }
        while (list.size() > MAX_TURNS) {
            list.removeFirst();
        }
        return new ObjectiveReview(list, marks);
    }

    /** With {@code mark} in place of what was said of its group before. */
    ObjectiveReview withMark(GroupReview mark) {
        List<GroupReview> list = new ArrayList<>(marks);
        list.removeIf(m -> m.key().equals(mark.key()));
        list.add(mark);
        return new ObjectiveReview(turns, list);
    }
}
