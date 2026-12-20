package com.editora.objective;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * An objective's timeline (C10, docs/design/ade/objectives.md): its events and the points its files can be read,
 * compared, put back or forked at, in the order they happened, each with the plan step it belongs to. Made of the
 * objective and its event log; nothing of its own is stored. Pure.
 *
 * @param entries oldest first
 */
public record Timeline(List<Entry> entries) {

    /** The id of the point before the first turn. */
    public static final String START = "start";

    public Timeline {
        entries = List.copyOf(entries);
    }

    /** One thing on the timeline. */
    public sealed interface Entry {
        /** When (epoch ms). */
        long at();

        /** The id of the plan step it belongs to; empty for none. */
        String step();
    }

    /** Something that happened. */
    public record Happened(ObjectiveEvent event, String step) implements Entry {
        @Override
        public long at() {
            return event.at();
        }
    }

    /** Files kept. */
    public record Kept(Point point, String step) implements Entry {
        @Override
        public long at() {
            return point.at();
        }
    }

    /** What the files of a point are. */
    public enum Kind {
        /** Those before the objective's first turn: its base (O5). */
        START,
        /** Those a turn left. */
        TURN,
        /** Those there before the developer put others back. */
        BEFORE_RESTORE
    }

    /**
     * The repository's files at one moment, kept as a Git tree.
     *
     * @param id {@link #START}, a turn's {@link TurnRecord#key}, or a restore's id
     * @param kind what they are
     * @param runId the run whose turn left them; empty for the others
     * @param turn its turn's number; 0 for the others
     * @param at when (epoch ms)
     * @param tree the files
     * @param before the files as that turn began; empty when not kept, and for the others
     * @param files how many files the turn changed; 0 for the others
     * @param steps the plan steps the turn worked on
     */
    public record Point(
            String id,
            Kind kind,
            String runId,
            int turn,
            long at,
            String tree,
            String before,
            int files,
            List<String> steps) {
        public Point {
            steps = List.copyOf(steps);
        }
    }

    /** {@code o}'s points, oldest first: where its files can be gone back to. */
    public static List<Point> points(Objective o) {
        List<Point> out = new ArrayList<>();
        if (o.base().known()) {
            out.add(new Point(START, Kind.START, "", 0, 0, o.base().tree(), "", 0, List.of()));
        }
        for (TurnRecord t : o.review().turns()) {
            if (!t.endTree().isEmpty()) {
                out.add(new Point(
                        t.key(),
                        Kind.TURN,
                        t.runId(),
                        t.turn(),
                        t.endedAt(),
                        t.endTree(),
                        t.startTree(),
                        t.files().size(),
                        t.steps()));
            }
        }
        for (ObjectiveHistory.Restore r : o.history().restores()) {
            out.add(new Point(r.id(), Kind.BEFORE_RESTORE, "", 0, r.at(), r.tree(), "", r.files(), List.of()));
        }
        out.sort(Comparator.comparingLong(Point::at));
        return List.copyOf(out);
    }

    /** Point {@code id} of {@code o}, if its files are kept. */
    public static Optional<Point> point(Objective o, String id) {
        return points(o).stream().filter(p -> p.id().equals(id)).findFirst();
    }

    /** {@code o}'s timeline, {@code events} its log, oldest first. */
    public static Timeline of(Objective o, List<ObjectiveEvent> events) {
        Map<String, Point> points = new LinkedHashMap<>();
        points(o).forEach(p -> points.put(p.id(), p));
        Map<String, Integer> lastTurnEvent = new LinkedHashMap<>();
        for (int i = 0; i < events.size(); i++) {
            if (events.get(i).kind() == ObjectiveEvent.Kind.TURN) {
                lastTurnEvent.put(key(events.get(i)), i); // a turn told again is where it was told last
            }
        }
        Set<String> turns = new HashSet<>();
        points.values().stream().filter(p -> p.kind() == Kind.TURN).forEach(p -> turns.add(String.valueOf(p.turn())));
        List<Entry> out = new ArrayList<>();
        String now = ""; // the step being done
        for (int i = 0; i < events.size(); i++) {
            ObjectiveEvent e = events.get(i);
            String key = key(e);
            switch (e.kind()) {
                case BASE -> {
                    Point start = points.remove(START);
                    if (start == null) {
                        out.add(new Happened(e, now));
                    } else {
                        out.add(new Kept(at(start, e.at()), ""));
                    }
                }
                case TURN -> {
                    Point turn = points.get(key);
                    if (turn == null) {
                        out.add(new Happened(e, now)); // its files are not kept, or no more
                    } else if (Integer.valueOf(i).equals(lastTurnEvent.get(key))) {
                        out.add(new Kept(
                                turn,
                                turn.steps().isEmpty() ? now : turn.steps().getLast()));
                        points.remove(key);
                    }
                }
                case CHECKPOINT -> {
                    // the turn's own point says which steps its files were kept for
                    if (!turns.contains(value(e))) {
                        out.add(new Happened(e, lastOf(key)));
                    }
                }
                case RESTORED -> {
                    Point kept = points.remove(value(e));
                    if (kept != null) {
                        out.add(new Kept(kept, ""));
                    }
                    out.add(new Happened(e, "")); // the whole objective's, whichever step was being done
                }
                case FORKED, FORK_OF, CONTEXT, TAKEN_OVER, GIVEN_BACK ->
                    out.add(new Happened(e, "")); // no step's either
                default -> {
                    String step = stepOf(o, e);
                    if (e.kind() == ObjectiveEvent.Kind.STEP) {
                        if (PlanStep.Status.IN_PROGRESS.name().equals(value(e))) {
                            now = key;
                        } else if (now.equals(key)) {
                            now = "";
                        }
                    }
                    out.add(new Happened(e, step.isEmpty() ? now : step));
                }
            }
        }
        // points the log does not tell of (it could not be read): where their time puts them
        for (Point p : points.values()) {
            int place = out.size();
            while (place > 0 && out.get(place - 1).at() > p.at()) {
                place--;
            }
            out.add(place, new Kept(p, p.steps().isEmpty() ? "" : p.steps().getLast()));
        }
        return new Timeline(out);
    }

    private static Point at(Point p, long at) {
        return new Point(p.id(), p.kind(), p.runId(), p.turn(), at, p.tree(), p.before(), p.files(), p.steps());
    }

    /** What an event's detail names, before its {@code =}. */
    private static String key(ObjectiveEvent e) {
        int eq = e.detail().lastIndexOf('=');
        return eq < 0 ? e.detail() : e.detail().substring(0, eq);
    }

    private static String value(ObjectiveEvent e) {
        int eq = e.detail().lastIndexOf('=');
        return eq < 0 ? "" : e.detail().substring(eq + 1);
    }

    private static String lastOf(String ids) {
        return ids.substring(ids.lastIndexOf(',') + 1);
    }

    /** The step {@code e} names, or the one its criterion checks; empty for neither. */
    private static String stepOf(Objective o, ObjectiveEvent e) {
        return switch (e.kind()) {
            case STEP, ASSIGNED -> key(e);
            case PLAN_EDIT -> e.detail().substring(e.detail().lastIndexOf(' ') + 1);
            case CRITERION, CHECK -> checkedBy(o, key(e));
            case EVIDENCE, FAIL_BEFORE ->
                o.evidence().stream()
                        .filter(v -> v.id().equals(key(e)))
                        .findFirst()
                        .flatMap(v -> o.criteria().stream()
                                .filter(c -> c.byEvidence() && v.covers(c))
                                .map(c -> checkedBy(o, c.id()))
                                .filter(s -> !s.isEmpty())
                                .findFirst())
                        .orElse("");
            default -> "";
        };
    }

    /** The one step criterion {@code id} checks; empty for none, or for several. */
    private static String checkedBy(Objective o, String id) {
        List<PlanStep> steps =
                o.plan().live().stream().filter(s -> s.criterion().equals(id)).toList();
        return steps.size() == 1 ? steps.getFirst().id() : "";
    }

    /**
     * The steps of {@code o} whose work going back to {@code point} takes out of the lead's folder: those done in a
     * turn whose files came there after it. One done in a turn that changed no file stays done.
     */
    public static List<String> undone(Objective o, Point point) {
        List<String> out = new ArrayList<>();
        for (PlanStep s : o.plan().live()) {
            PlanStep.Checkpoint kept = s.checkpoint();
            if (s.status() == PlanStep.Status.DONE && kept != null) {
                turnOf(o, kept).filter(t -> landedAt(o, t) > point.at()).ifPresent(t -> out.add(s.id()));
            }
        }
        return out;
    }

    /**
     * The steps of {@code o} to be done again since an earlier restore, whose work {@code point} has: each with the
     * files it was done with.
     */
    static Map<String, PlanStep.Checkpoint> doneThere(Objective o, Point point) {
        Map<String, PlanStep.Checkpoint> out = new LinkedHashMap<>();
        for (ObjectiveHistory.Restore r : o.history().restores()) {
            if (r.at() < point.at()) {
                continue; // the point is from after that work was taken back
            }
            for (ObjectiveHistory.Reopened was : r.reopened()) {
                boolean open = o.plan().live().stream()
                        .anyMatch(s -> s.id().equals(was.step()) && s.status() != PlanStep.Status.DONE);
                boolean there = turnOf(o, was.by())
                        .map(t -> landedAt(o, t))
                        .map(at -> at > 0 && at <= point.at())
                        .orElse(r.id().equals(point.id()));
                if (open && there) {
                    out.put(was.step(), was.by());
                }
            }
        }
        return out;
    }

    /** The turn that left {@code files}, if it is kept. */
    private static Optional<TurnRecord> turnOf(Objective o, PlanStep.Checkpoint files) {
        return o.review().turns().stream()
                .filter(t -> t.runId().equals(files.runId()) && t.turn() == files.turn())
                .findFirst();
    }

    /** The roles with a worktree of their own whose merge into the lead's folder came after {@code point}. */
    public static List<Role> mergedAfter(Objective o, Point point) {
        return o.roles().stream()
                .filter(r -> r.apart() && r.mergedAt() > point.at())
                .toList();
    }

    /** When turn {@code t}'s files came to the lead's folder; never for those of a role not merged yet. */
    private static long landedAt(Objective o, TurnRecord t) {
        Role role = o.role(t.runId()).filter(Role::apart).orElse(null);
        if (role == null) {
            return t.endedAt();
        }
        return t.endedAt() <= role.mergedAt() ? role.mergedAt() : 0;
    }
}
