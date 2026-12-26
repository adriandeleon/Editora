package com.editora.objective;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * The attempts at one objective (C13): itself, and those started from it or from each other, each an objective of its
 * own in a folder of its own ({@link ObjectiveHistory.Origin}). They are compared by what each has to show, and one is
 * kept. Pure.
 */
public final class Attempts {

    private Attempts() {}

    /**
     * What an attempt has to show. Nothing here is a claim of its agent's: a test run counts only when Editora observed
     * it.
     *
     * @param met the criteria met, of {@code criteria}
     * @param tests the newest observed run of tests at the files it was run on, stale or not; null for none
     * @param files the files it changed, those to merge left out
     * @param worked how long its runs worked, in ms
     * @param cost what its runs cost in US dollars, as their agents report it; 0 when none does
     */
    public record Score(
            int met, int criteria, @Nullable Evidence tests, int files, int turns, long worked, double cost) {}

    /** {@code o}'s score. */
    public static Score score(Objective o) {
        Evidence tests = null;
        for (Evidence e : o.evidence()) {
            if (e.source() == Evidence.Source.OBSERVED
                    && e.kind() == Evidence.Kind.TEST
                    && e.failBefore() == null
                    && (tests == null || e.finishedAt() >= tests.finishedAt())) {
                tests = e;
            }
        }
        Budget b = o.budget();
        return new Score(
                o.metCount(), o.criteria().size(), tests, o.landed().files().size(), b.turns(), b.workedMs(), b.cost());
    }

    /** The id of the first attempt {@code o} goes back to through {@code all}; its own when it is the first. */
    static String root(Objective o, Collection<Objective> all) {
        Map<String, Objective> byId = new HashMap<>();
        all.forEach(x -> byId.put(x.id(), x));
        return root(o, byId);
    }

    private static String root(Objective o, Map<String, Objective> byId) {
        Set<String> seen = new HashSet<>();
        Objective at = o;
        while (seen.add(at.id())) {
            ObjectiveHistory.Origin from = at.history().origin();
            if (from == null) {
                return at.id();
            }
            Objective up = byId.get(from.objectiveId());
            if (up == null) {
                return from.objectiveId(); // gone from the store: those started from it are still attempts at one
            }
            at = up;
        }
        return at.id(); // a circle no build writes
    }

    /** The attempts at {@code o}'s objective among {@code all}, the first made first: itself alone when it has none. */
    public static List<Objective> of(Objective o, Collection<Objective> all) {
        if (o.history().origin() == null
                && all.stream().allMatch(x -> x.history().origin() == null)) {
            return List.of(o);
        }
        Map<String, Objective> byId = new HashMap<>();
        all.forEach(x -> byId.put(x.id(), x));
        byId.put(o.id(), o);
        String root = root(o, byId);
        List<Objective> out = new ArrayList<>();
        for (Objective x : byId.values()) {
            if (root(x, byId).equals(root)) {
                out.add(x);
            }
        }
        out.sort(Comparator.comparingLong(Objective::createdAt).thenComparing(Objective::id));
        return out;
    }

    /** The attempts at {@code kept}'s objective among {@code all} that end when it is kept: the others still open. */
    public static List<Objective> givenUpFor(Objective kept, Collection<Objective> all) {
        return of(kept, all).stream()
                .filter(x -> !x.id().equals(kept.id()) && !x.state().terminal())
                .toList();
    }
}
