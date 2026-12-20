package com.editora.objective;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

/**
 * How an objective's files were moved through its timeline (C10, docs/design/ade/objectives.md): the times the
 * developer put them back, and the objective it was forked from.
 *
 * @param restores each time its files were put back to a point, oldest first, ids unique, at most {@link #MAX}
 * @param origin the objective it is a fork of; null for none
 */
public record ObjectiveHistory(
        List<Restore> restores, @Nullable Origin origin) {

    /** Nothing put back, forked from nothing. */
    public static final ObjectiveHistory NONE = new ObjectiveHistory(List.of(), null);

    /** Most restores kept: past it the oldest goes, and the files kept before it with it. */
    public static final int MAX = 20;

    /**
     * One time the files were put back. Those there before it are kept, so that it can be taken back too.
     *
     * @param id {@code k1}, {@code k2}, …: given once, never reused
     * @param at when (epoch ms)
     * @param target the id of the point they were put back to ({@link Timeline.Point#id})
     * @param tree the repository's files before it, as a Git tree
     * @param files how many files it changed
     * @param reopened the plan steps it reopened, as what they did was taken back
     * @param untold the runs working in that folder that were not told of it yet
     */
    public record Restore(
            String id, long at, String target, String tree, int files, List<Reopened> reopened, List<String> untold) {
        public Restore {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(tree, "tree");
            reopened = List.copyOf(reopened);
            untold = List.copyOf(untold);
        }

        Restore told(String runId) {
            return new Restore(
                    id,
                    at,
                    target,
                    tree,
                    files,
                    reopened,
                    untold.stream().filter(r -> !r.equals(runId)).toList());
        }
    }

    /** Step {@code step} to be done again, and the files it was done with: a reopened step itself has none. */
    public record Reopened(String step, PlanStep.Checkpoint by) {
        public Reopened {
            Objects.requireNonNull(step, "step");
            Objects.requireNonNull(by, "by");
        }
    }

    /**
     * What an objective is a fork of.
     *
     * @param objectiveId the objective
     * @param point the id of the point of its timeline it was forked at
     */
    public record Origin(String objectiveId, String point) {
        public Origin {
            Objects.requireNonNull(objectiveId, "objectiveId");
            Objects.requireNonNull(point, "point");
        }
    }

    public ObjectiveHistory {
        restores = List.copyOf(restores);
        if (restores.stream().map(Restore::id).distinct().count() != restores.size()) {
            throw new IllegalArgumentException("Restore ids repeat");
        }
    }

    /** Restore {@code id}, if it is kept. */
    public Optional<Restore> restore(String id) {
        return restores.stream().filter(r -> r.id().equals(id)).findFirst();
    }

    /** The newest restore run {@code runId} was not told of; what came before it no longer matters to it. */
    public Optional<Restore> untold(String runId) {
        return restores.reversed().stream()
                .filter(r -> r.untold().contains(runId))
                .findFirst();
    }

    /** The id the next restore gets. */
    String nextId() {
        return "k"
                + (restores.stream()
                                .mapToInt(r -> Integer.parseInt(r.id().substring(1)))
                                .max()
                                .orElse(0)
                        + 1);
    }

    ObjectiveHistory with(Restore restore) {
        List<Restore> list = new ArrayList<>(restores);
        list.add(restore);
        while (list.size() > MAX) {
            list.removeFirst();
        }
        return new ObjectiveHistory(list, origin);
    }

    ObjectiveHistory told(String runId) {
        return new ObjectiveHistory(restores.stream().map(r -> r.told(runId)).toList(), origin);
    }
}
