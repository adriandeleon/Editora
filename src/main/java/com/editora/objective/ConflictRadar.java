package com.editora.objective;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.UnaryOperator;

/**
 * The files two pieces of work both touch (C13): two open objectives of one project, or two runs of one objective in
 * folders of their own. Nothing stops either; the developer sees it before the changes meet. The attempts at one
 * objective are left out among themselves, as one of them is kept ({@link Attempts}). Pure.
 */
public final class ConflictRadar {

    private ConflictRadar() {}

    /** How sure it is that the two meet, the surest first. */
    public enum Kind {
        /** Both changed the files. */
        CHANGED,
        /** One plans to change what the other changed, or plans to. */
        PLANNED
    }

    /**
     * Files objective {@code of} and another piece of work both touch.
     *
     * @param objectiveId the other objective; {@code of} itself for two of its runs
     * @param runId the run of {@code of} whose files they are, for two of its runs; empty for another objective
     * @param withRun the other run, for two of its runs; empty for another objective
     * @param sameFolder whether both work in one folder: no merge is between them, each sees the other's changes
     * @param files the files, or for {@link Kind#PLANNED} also the patterns of them
     */
    public record Overlap(
            String objectiveId, String runId, String withRun, Kind kind, boolean sameFolder, List<String> files) {
        public Overlap {
            files = List.copyOf(files);
        }

        /** Whether the other is a run of the same objective. */
        public boolean within() {
            return !withRun.isEmpty();
        }
    }

    /** What one open objective changed, and what its steps not done yet name. */
    private record Touched(Objective objective, TreeSet<String> changed, List<String> planned, String folder) {}

    /**
     * What each of the {@code open} objectives shares with another, by objective id, those that share nothing left out.
     * {@code folderOf} says which folder a run works in, empty when not known.
     */
    public static Map<String, List<Overlap>> of(Collection<Objective> open, UnaryOperator<String> folderOf) {
        Map<String, List<Overlap>> out = new LinkedHashMap<>();
        Map<String, List<Touched>> projects = new LinkedHashMap<>();
        Map<String, String> roots = new HashMap<>();
        for (Objective o : open) {
            if (o.state().terminal()) {
                continue;
            }
            List<Overlap> within = within(o);
            if (!within.isEmpty()) {
                out.computeIfAbsent(o.id(), k -> new ArrayList<>()).addAll(within);
            }
            Touched t = touched(o, folderOf);
            if (!o.projectFolder().isBlank()
                    && (!t.changed().isEmpty() || !t.planned().isEmpty())) {
                projects.computeIfAbsent(o.projectFolder(), k -> new ArrayList<>())
                        .add(t);
                roots.put(o.id(), Attempts.root(o, open));
            }
        }
        for (List<Touched> there : projects.values()) {
            for (int i = 0; i < there.size(); i++) {
                for (int j = i + 1; j < there.size(); j++) {
                    Touched a = there.get(i);
                    Touched b = there.get(j);
                    String root = roots.getOrDefault(a.objective().id(), "");
                    if (!root.equals(roots.get(b.objective().id()))) {
                        meet(a, b, out);
                    }
                }
            }
        }
        out.values().forEach(list -> list.sort(java.util.Comparator.comparing(Overlap::kind)));
        return out;
    }

    /** How many files of {@code overlaps} both sides changed, each once. */
    public static int changed(List<Overlap> overlaps) {
        TreeSet<String> files = new TreeSet<>();
        overlaps.stream().filter(o -> o.kind() == Kind.CHANGED).forEach(o -> files.addAll(o.files()));
        return files.size();
    }

    private static Touched touched(Objective o, UnaryOperator<String> folderOf) {
        TreeSet<String> changed = new TreeSet<>();
        o.review().turns().forEach(t -> changed.addAll(t.files()));
        List<String> planned = o.plan().live().stream()
                .filter(s -> s.status() != PlanStep.Status.DONE)
                .flatMap(s -> s.files().stream())
                .distinct()
                .toList();
        return new Touched(o, changed, planned, folderOf.apply(ObjectiveAttention.leadRun(o)));
    }

    private static void meet(Touched a, Touched b, Map<String, List<Overlap>> out) {
        TreeSet<String> both = new TreeSet<>(a.changed());
        both.retainAll(b.changed());
        TreeSet<String> planned = new TreeSet<>();
        a.changed().stream().filter(f -> FilePatterns.match(b.planned(), f)).forEach(planned::add);
        b.changed().stream().filter(f -> FilePatterns.match(a.planned(), f)).forEach(planned::add);
        for (String p : a.planned()) {
            for (String q : b.planned()) {
                if (FilePatterns.matches(p, q)) { // the narrower of the two is what they share
                    planned.add(q);
                } else if (FilePatterns.matches(q, p)) {
                    planned.add(p);
                }
            }
        }
        planned.removeAll(both);
        boolean same = !a.folder().isEmpty() && a.folder().equals(b.folder());
        add(a, b, Kind.CHANGED, same, both, out);
        add(a, b, Kind.PLANNED, same, planned, out);
    }

    private static void add(
            Touched a, Touched b, Kind kind, boolean same, TreeSet<String> files, Map<String, List<Overlap>> out) {
        if (files.isEmpty()) {
            return;
        }
        List<String> list = List.copyOf(files);
        String one = a.objective().id();
        String other = b.objective().id();
        out.computeIfAbsent(one, k -> new ArrayList<>()).add(new Overlap(other, "", "", kind, same, list));
        out.computeIfAbsent(other, k -> new ArrayList<>()).add(new Overlap(one, "", "", kind, same, list));
    }

    /**
     * The files a role changed in its own worktree since they were last merged, and the lead's folder or another such
     * role too: its merge has both to bring together.
     */
    private static List<Overlap> within(Objective o) {
        List<Role> apart = o.roles().stream().filter(Role::apart).toList();
        List<Overlap> out = new ArrayList<>();
        for (int i = 0; i < apart.size(); i++) {
            Role role = apart.get(i);
            List<String> own = o.unmerged(role.runId());
            if (own.isEmpty()) {
                continue;
            }
            long since = Math.max(role.addedAt(), role.mergedAt());
            TreeSet<String> lead = new TreeSet<>();
            o.review().turns().stream()
                    .filter(t -> t.endedAt() > since
                            && o.role(t.runId()).filter(Role::apart).isEmpty())
                    .forEach(t -> lead.addAll(t.files()));
            lead.retainAll(own);
            if (!lead.isEmpty()) {
                out.add(new Overlap(
                        o.id(), role.runId(), ObjectiveAttention.leadRun(o), Kind.CHANGED, false, List.copyOf(lead)));
            }
            for (Role other : apart.subList(i + 1, apart.size())) {
                TreeSet<String> both = new TreeSet<>(own);
                both.retainAll(o.unmerged(other.runId()));
                if (!both.isEmpty()) {
                    out.add(new Overlap(o.id(), role.runId(), other.runId(), Kind.CHANGED, false, List.copyOf(both)));
                }
            }
        }
        return out;
    }
}
