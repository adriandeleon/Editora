package com.editora.objective;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * One group of an objective's changes to review (O8, docs/design/ade/objectives.md): the files the turns that worked on
 * one plan step changed, or on the steps one criterion checks, or the rest. A group is made of whole files, every file
 * of every turn in it: a change and what depends on it in that turn are reviewed together, never split. A file two
 * steps touched is in both groups, whole. Pure.
 *
 * @param key {@code step:<id>}, {@code criterion:<id>}, or {@code step:-} and {@code criterion:-} for the rest
 * @param kind a step's, a criterion's, or the rest
 * @param ref the step's or criterion's id; empty for the rest
 * @param files its files, as {@link TurnRecord#files} names them, sorted
 * @param turns how many turns changed them
 */
public record ReviewGroup(String key, Kind kind, String ref, List<String> files, int turns) {

    /** Which ids a group can be keyed by. */
    private static final Pattern KEY = Pattern.compile("(step|criterion):([A-Za-z0-9_-]{1,32}|-)");

    /** What a group gathers. */
    public enum Kind {
        /** The turns that worked on a plan step. */
        STEP,
        /** The turns that worked on the steps a criterion checks. */
        CRITERION,
        /** The turns, or files, in no group of the other kind. */
        OTHER
    }

    /** How the groups are made. */
    public enum By {
        /** One group per plan step, and the turns that worked on none. */
        STEP,
        /** One group per criterion, through the steps it checks, and the files no criterion checks. */
        CRITERION
    }

    /** Where a group stands in review. */
    public enum Status {
        /** Nothing said of it yet. */
        TO_REVIEW,
        /** Accepted, and its files are as they were then. */
        ACCEPTED,
        /** Accepted, but a file changed since, or one joined it: to review again. */
        CHANGED,
        /** A revision asked, and nothing changed since. */
        REVISION_ASKED,
        /** A revision asked, and its files changed since: to review again. */
        REVISED
    }

    public ReviewGroup {
        Objects.requireNonNull(kind, "kind");
        files = List.copyOf(files);
    }

    /** Whether {@code key} names a group: a step's, a criterion's or the rest, by its form. */
    public static boolean validKey(String key) {
        return KEY.matcher(key).matches();
    }

    /**
     * {@code o}'s groups, made {@code by} steps or criteria: in the plan's or the criteria's order, then the rest;
     * groups with no file left out.
     */
    public static List<ReviewGroup> of(Objective o, By by) {
        return by == By.STEP ? bySteps(o) : byCriteria(o);
    }

    private static List<ReviewGroup> bySteps(Objective o) {
        Map<String, Gather> steps = new LinkedHashMap<>();
        for (PlanStep s : o.plan().steps()) {
            steps.put(s.id(), new Gather());
        }
        Gather rest = new Gather();
        for (TurnRecord t : o.review().turns()) {
            boolean placed = false;
            for (String id : t.steps()) {
                Gather g = steps.get(id);
                if (g != null) {
                    g.add(t);
                    placed = true;
                }
            }
            if (!placed) {
                rest.add(t);
            }
        }
        List<ReviewGroup> out = new ArrayList<>();
        steps.forEach((id, g) -> g.into(out, "step:" + id, Kind.STEP, id));
        rest.into(out, "step:-", Kind.OTHER, "");
        return out;
    }

    private static List<ReviewGroup> byCriteria(Objective o) {
        Map<String, Gather> stepFiles = new LinkedHashMap<>();
        for (ReviewGroup g : bySteps(o)) {
            if (g.kind() == Kind.STEP) {
                Gather files = new Gather();
                files.files.addAll(g.files());
                files.turns = g.turns();
                stepFiles.put(g.ref(), files);
            }
        }
        Set<String> covered = new TreeSet<>();
        List<ReviewGroup> out = new ArrayList<>();
        for (Criterion c : o.criteria()) {
            Gather g = new Gather();
            for (PlanStep s : o.plan().steps()) {
                Gather of = stepFiles.get(s.id());
                if (of != null && s.criterion().equals(c.id())) {
                    g.files.addAll(of.files);
                    g.turns += of.turns;
                }
            }
            covered.addAll(g.files);
            g.into(out, "criterion:" + c.id(), Kind.CRITERION, c.id());
        }
        Gather rest = new Gather();
        for (TurnRecord t : o.review().turns()) {
            if (!covered.containsAll(t.files())) {
                rest.turns++;
                t.files().stream().filter(f -> !covered.contains(f)).forEach(rest.files::add);
            }
        }
        rest.into(out, "criterion:-", Kind.OTHER, "");
        return out;
    }

    /** The files and turns gathered for one group. */
    private static final class Gather {
        final Set<String> files = new TreeSet<>();
        int turns;

        void add(TurnRecord t) {
            files.addAll(t.files());
            turns++;
        }

        void into(List<ReviewGroup> out, String key, Kind kind, String ref) {
            if (!files.isEmpty()) {
                out.add(new ReviewGroup(key, kind, ref, List.copyOf(files), turns));
            }
        }
    }

    /**
     * Where group {@code g} of {@code o} stands, its files' fingerprints being {@code now} ({@code AdeReviewed}'s; a
     * file not in it is taken as unchanged, not read yet). A file that joined the group since, or whose fingerprint
     * moved, makes an accepted group {@link Status#CHANGED} and an asked one {@link Status#REVISED}.
     */
    public static Status status(Objective o, ReviewGroup g, Map<String, String> now) {
        GroupReview mark = o.review().mark(g.key()).orElse(null);
        if (mark == null) {
            return Status.TO_REVIEW;
        }
        boolean same = true;
        for (String f : g.files()) {
            String then = mark.fingerprints().get(f);
            String current = now.get(f);
            if (then == null || (current != null && !current.equals(then))) {
                same = false;
                break;
            }
        }
        return switch (mark.status()) {
            case ACCEPTED -> same ? Status.ACCEPTED : Status.CHANGED;
            case REVISION -> same ? Status.REVISION_ASKED : Status.REVISED;
        };
    }

    /**
     * The steps a turn worked on, its plan being {@code before} as it began and {@code after} as it ended: those in
     * progress then or now, and those whose status it changed (a new step counts as pending before), in the plan's
     * order. Dropped steps are left out.
     */
    public static List<String> stepsWorked(Plan before, Plan after) {
        return stepsWorked(before, after, "", false);
    }

    /**
     * As {@link #stepsWorked(Plan, Plan)}, for a turn of {@code runId}: with owners (C5), a role's turn worked on its
     * own steps when it has any, and the lead's on those no role owns.
     */
    public static List<String> stepsWorked(Plan before, Plan after, String runId, boolean role) {
        boolean owns = role && after.live().stream().anyMatch(s -> s.owner().equals(runId));
        List<String> out = new ArrayList<>();
        for (PlanStep s : after.live()) {
            if (role ? owns && !s.owner().equals(runId) : !s.owner().isEmpty()) {
                continue;
            }
            PlanStep.Status was = before.step(s.id())
                    .filter(p -> !p.dropped())
                    .map(PlanStep::status)
                    .orElse(PlanStep.Status.PENDING);
            if (s.status() == PlanStep.Status.IN_PROGRESS || s.status() != was) {
                out.add(s.id());
            }
        }
        return out;
    }
}
