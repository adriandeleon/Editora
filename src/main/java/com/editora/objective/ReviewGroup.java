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
 * @param key {@code step:<id>}, {@code criterion:<id>}, {@code intent:<words>}, {@code agent:<run>}, or one of the
 *     first three with {@code -} for the rest
 * @param kind a step's, a criterion's, an intent's, an agent's, or the rest
 * @param ref the step's or criterion's id, the intent as its first step has it, the run's id; empty for the rest
 * @param files its files, as {@link TurnRecord#files} names them, sorted
 * @param made the turns that changed them ({@link TurnRecord#key}), oldest first
 */
public record ReviewGroup(String key, Kind kind, String ref, List<String> files, List<String> made) {

    /** Which ids a group can be keyed by. */
    private static final Pattern KEY = Pattern.compile(
            "(step|criterion):([A-Za-z0-9_-]{1,32}|-)" + "|agent:[A-Za-z0-9._-]{1,100}|intent:[^\\p{Cntrl}]{1,"
                    + 2 * PlanStep.MAX_INTENT + "}"); // lower case may be longer

    /** What a group gathers. */
    public enum Kind {
        /** The turns that worked on a plan step. */
        STEP,
        /** The turns that worked on the steps a criterion checks. */
        CRITERION,
        /** The turns that worked on the steps of one intent (C7). */
        INTENT,
        /** The turns of one run (C7). */
        AGENT,
        /** The turns, or files, in no group of the other kind. */
        OTHER
    }

    /** How the groups are made. */
    public enum By {
        /** One group per intent its agent gave the steps, and the turns that worked on a step with none, or on none. */
        INTENT,
        /** One group per plan step, and the turns that worked on none. */
        STEP,
        /** One group per criterion, through the steps it checks, and the files no criterion checks. */
        CRITERION,
        /** One group per run: the lead's, then each role's. */
        AGENT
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
        made = List.copyOf(made);
    }

    /** How many turns changed its files. */
    public int turns() {
        return made.size();
    }

    /** Whether {@code key} names a group: a step's, a criterion's or the rest, by its form. */
    public static boolean validKey(String key) {
        return KEY.matcher(key).matches();
    }

    /**
     * {@code o}'s groups, made {@code by} intents, steps, criteria or runs: in the plan's, the criteria's or the runs'
     * order, then the rest; groups with no file left out.
     */
    public static List<ReviewGroup> of(Objective o, By by) {
        return switch (by) {
            case INTENT -> byIntents(o);
            case STEP -> bySteps(o);
            case CRITERION -> byCriteria(o);
            case AGENT -> byAgents(o);
        };
    }

    /** Whether {@code o}'s agent gave any of its steps an intent: only then do groups by intent say something. */
    public static boolean hasIntents(Objective o) {
        return o.plan().live().stream().anyMatch(s -> !s.intent().isEmpty());
    }

    /** {@code intent} as two steps' are compared: case aside. Empty for none. */
    private static String intentKey(String intent) {
        return intent.equals("-") ? "" : intent.toLowerCase(java.util.Locale.ROOT); // "-" is the rest's key
    }

    private static List<ReviewGroup> byIntents(Objective o) {
        Map<String, Gather> intents = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, String> stepIntent = new LinkedHashMap<>();
        for (PlanStep s : o.plan().steps()) {
            String key = intentKey(s.intent());
            stepIntent.put(s.id(), key);
            if (!key.isEmpty()) {
                intents.putIfAbsent(key, new Gather());
                names.putIfAbsent(key, s.intent());
            }
        }
        Gather rest = new Gather();
        for (TurnRecord t : o.review().turns()) {
            Set<String> of = new java.util.LinkedHashSet<>();
            t.steps().forEach(id -> of.add(stepIntent.getOrDefault(id, "")));
            if (of.isEmpty()) {
                of.add("");
            }
            of.forEach(key -> intents.getOrDefault(key, rest).add(t));
        }
        List<ReviewGroup> out = new ArrayList<>();
        intents.forEach((key, g) -> g.into(out, "intent:" + key, Kind.INTENT, names.getOrDefault(key, key)));
        rest.into(out, "intent:-", Kind.OTHER, "");
        return out;
    }

    private static List<ReviewGroup> byAgents(Objective o) {
        Map<String, Gather> runs = new LinkedHashMap<>();
        runs.put(ObjectiveAttention.leadRun(o), new Gather());
        o.roles().forEach(r -> runs.putIfAbsent(r.runId(), new Gather()));
        for (TurnRecord t : o.review().turns()) {
            runs.computeIfAbsent(t.runId(), id -> new Gather()).add(t);
        }
        List<ReviewGroup> out = new ArrayList<>();
        runs.forEach((id, g) -> g.into(out, "agent:" + id, Kind.AGENT, id));
        return out;
    }

    /** The plan steps of {@code o} whose changes group {@code g} holds, in the plan's order. */
    public static List<PlanStep> steps(Objective o, ReviewGroup g) {
        Set<String> worked = new java.util.HashSet<>();
        o.review().turns().stream().filter(t -> g.made().contains(t.key())).forEach(t -> worked.addAll(t.steps()));
        return o.plan().steps().stream()
                .filter(s -> worked.contains(s.id()))
                .filter(s -> switch (g.kind()) {
                    case STEP -> s.id().equals(g.ref());
                    case CRITERION -> s.criterion().equals(g.ref());
                    case INTENT -> intentKey(s.intent()).equals(intentKey(g.ref()));
                    case AGENT -> true;
                    case OTHER -> g.key().startsWith("intent:") && s.intent().isEmpty();
                })
                .toList();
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
                files.made.addAll(g.made());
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
                    g.made.addAll(of.made);
                }
            }
            covered.addAll(g.files);
            g.into(out, "criterion:" + c.id(), Kind.CRITERION, c.id());
        }
        Gather rest = new Gather();
        for (TurnRecord t : o.review().turns()) {
            if (!covered.containsAll(t.files())) {
                rest.made.add(t.key());
                t.files().stream().filter(f -> !covered.contains(f)).forEach(rest.files::add);
            }
        }
        rest.into(out, "criterion:-", Kind.OTHER, "");
        return out;
    }

    /** The files and turns gathered for one group. */
    private static final class Gather {
        final Set<String> files = new TreeSet<>();
        final Set<String> made = new java.util.LinkedHashSet<>();

        void add(TurnRecord t) {
            files.addAll(t.files());
            made.add(t.key());
        }

        void into(List<ReviewGroup> out, String key, Kind kind, String ref) {
            if (!files.isEmpty()) {
                out.add(new ReviewGroup(key, kind, ref, List.copyOf(files), List.copyOf(made)));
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
