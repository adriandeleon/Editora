package com.editora.objective;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

/**
 * One turn of a run that worked on an objective, as review sees it (O8, docs/design/ade/objectives.md): the files it
 * changed and the plan steps it worked on. Its review groups are made of these ({@link ReviewGroup}).
 *
 * @param runId the chat whose turn it was
 * @param turn the turn's number in that chat, 1 for its first prompt
 * @param endedAt when it ended (epoch ms)
 * @param files the files it changed, relative to the run's folder with {@code /}, sorted, distinct, at most {@link
 *     #MAX_FILES}
 * @param steps the ids of the plan steps it worked on, in the plan's order; empty when it worked on none or there was
 *     no plan
 */
public record TurnRecord(String runId, int turn, long endedAt, List<String> files, List<String> steps) {

    /** Most files kept for one turn: past it the rest are not grouped (a generated tree, a vendored folder). */
    public static final int MAX_FILES = 200;

    public TurnRecord {
        Objects.requireNonNull(runId, "runId");
        List<String> sorted = new ArrayList<>(new TreeSet<>(files.stream()
                .map(f -> f.replace('\\', '/').strip())
                .filter(f -> !f.isEmpty())
                .toList()));
        files = List.copyOf(sorted.size() > MAX_FILES ? sorted.subList(0, MAX_FILES) : sorted);
        steps = List.copyOf(new LinkedHashSet<>(steps));
    }

    /** {@code <run>#<turn>}: one turn of one run, recorded once. */
    public String key() {
        return runId + "#" + turn;
    }
}
