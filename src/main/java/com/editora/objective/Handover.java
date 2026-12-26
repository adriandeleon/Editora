package com.editora.objective;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Who has an objective's files (C12, docs/design/ade/objectives.md): its agents, or the developer, who took them over
 * to edit by hand. Taken over, its runs' turns are stopped, their prompts wait, and Editora refuses their agents' tools
 * that write or run; a program an agent left running in its own shell is out of its reach. Once every turn has ended the
 * files are kept as a Git tree, so that giving them back can say what the developer changed.
 *
 * @param taken the Take Over that is on; null while its agents have the files
 * @param returned the last time the developer gave them back; null for never
 */
public record Handover(@Nullable Taken taken, @Nullable Returned returned) {

    /** Never taken over. */
    public static final Handover NONE = new Handover(null, null);

    /** Most changed files named: past it only their number is kept. */
    public static final int MAX_FILES = 40;

    /**
     * The developer has the files.
     *
     * @param at when they took over (epoch ms)
     * @param ready whether every turn has ended and the files were read: from then on they are the developer's
     * @param tree the repository's files then, as a Git tree; empty until ready, and where none can be kept
     * @param goOn whether giving them back asks the lead to go on: it worked, or was paused, when they took over
     */
    public record Taken(long at, boolean ready, String tree, boolean goOn) {
        public Taken {
            Objects.requireNonNull(tree, "tree");
        }
    }

    /**
     * The developer gave the files back.
     *
     * @param at when (epoch ms)
     * @param known whether what they changed is known: no Git tree was kept otherwise
     * @param count how many files they changed
     * @param files those files, relative to the lead's folder with {@code /}, at most {@link #MAX_FILES}
     * @param untold the runs working in that folder that were not told yet
     */
    public record Returned(long at, boolean known, int count, List<String> files, List<String> untold) {
        public Returned {
            files = files.size() > MAX_FILES ? List.copyOf(files.subList(0, MAX_FILES)) : List.copyOf(files);
            untold = List.copyOf(untold);
        }
    }

    /** Whether the developer has the files, or is about to: its agents neither write nor are prompted. */
    public boolean on() {
        return taken != null;
    }

    /** Whether the developer has the files: every turn has ended. */
    public boolean ready() {
        Taken t = taken;
        return t != null && t.ready();
    }

    Handover take(long at, boolean goOn) {
        return new Handover(new Taken(at, false, "", goOn), returned);
    }

    /** Every turn ended, the files kept as {@code tree}; itself when nothing waits for that. */
    Handover settled(String tree) {
        Taken t = taken;
        return t == null || t.ready() ? this : new Handover(new Taken(t.at(), true, tree, t.goOn()), returned);
    }

    /**
     * Given back, {@code files} changed (null: not known) and {@code runs} to be told. What an earlier one changed is
     * added for a run that never heard of it.
     */
    Handover giveBack(long at, @Nullable List<String> files, List<String> runs) {
        Returned before = returned;
        boolean known = files != null;
        Set<String> all = new LinkedHashSet<>(files == null ? List.of() : files);
        int hidden = 0;
        Set<String> untold = new LinkedHashSet<>();
        if (before != null && !before.untold().isEmpty()) {
            all.addAll(before.files());
            hidden = before.count() - before.files().size();
            known &= before.known();
            untold.addAll(before.untold());
        }
        int count = all.size() + hidden;
        if (count > 0 || !known) {
            untold.addAll(runs);
        }
        return new Handover(null, new Returned(at, known, count, new ArrayList<>(all), List.copyOf(untold)));
    }

    /**
     * No longer taken over: {@code o} was accepted, or ended, as the files are. Were it to go on, its runs would hear
     * that the developer had them.
     */
    static Handover ended(Objective o, long at) {
        return o.handover().on() ? o.handover().giveBack(at, null, runsThere(o)) : o.handover();
    }

    /** The runs of {@code o} that work in its lead's folder: all but the roles with a worktree of their own. */
    public static List<String> runsThere(Objective o) {
        return o.runIds().stream()
                .filter(r -> o.role(r).filter(Role::apart).isEmpty())
                .toList();
    }

    Handover told(String runId) {
        Returned r = returned;
        return r == null || !r.untold().contains(runId)
                ? this
                : new Handover(
                        taken,
                        new Returned(
                                r.at(),
                                r.known(),
                                r.count(),
                                r.files(),
                                r.untold().stream()
                                        .filter(x -> !x.equals(runId))
                                        .toList()));
    }

    /** What the developer changed that run {@code runId} was not told of; null for nothing. */
    public @Nullable Returned untold(String runId) {
        Returned r = returned;
        return r != null && r.untold().contains(runId) ? r : null;
    }

    /**
     * The steps of {@code o} that are done and whose work is in {@code files}: those of a turn that changed one, and
     * those that name one. What the developer changed may undo them, so the lead is asked to check them.
     */
    public static List<String> touched(Objective o, List<String> files) {
        List<String> out = new ArrayList<>();
        for (PlanStep s : o.plan().live()) {
            if (s.status() != PlanStep.Status.DONE) {
                continue;
            }
            boolean named = files.stream().anyMatch(f -> s.files().stream().anyMatch(p -> FilePatterns.matches(p, f)));
            boolean worked = o.review().turns().stream()
                    .anyMatch(t ->
                            t.steps().contains(s.id()) && t.files().stream().anyMatch(files::contains));
            if (named || worked) {
                out.add(s.id());
            }
        }
        return out;
    }
}
