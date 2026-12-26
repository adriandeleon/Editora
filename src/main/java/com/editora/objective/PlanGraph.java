package com.editora.objective;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A plan's steps as a graph of what waits for what (C5, the blueprint's plan mockup): each step one row under the last
 * of the steps it waits for, so every arrow goes down; in a row, the steps near those they wait for, to cross fewer
 * arrows. Pure.
 *
 * @param rows the steps' ids, row by row from the top
 * @param edges one arrow for each step another waits for
 */
public record PlanGraph(List<List<String>> rows, List<Edge> edges) {

    /** {@code to} waits for {@code from}. */
    public record Edge(String from, String to) {}

    public PlanGraph {
        rows = rows.stream().map(List::copyOf).toList();
        edges = List.copyOf(edges);
    }

    /** Whether any step of {@code plan} waits for another: without one, the list says as much as a graph. */
    public static boolean worthwhile(Plan plan) {
        return plan.live().stream().anyMatch(s -> !s.dependsOn().isEmpty());
    }

    /** {@code plan}'s live steps as a graph. A circle, which no tool may set, is cut where it is met. */
    public static PlanGraph of(Plan plan) {
        Map<String, PlanStep> live = new HashMap<>();
        List<PlanStep> steps = plan.live();
        steps.forEach(s -> live.put(s.id(), s));
        Map<String, Integer> row = new HashMap<>();
        Set<String> onPath = new HashSet<>();
        steps.forEach(s -> rowOf(s, live, row, onPath));
        List<List<String>> rows = new ArrayList<>();
        for (PlanStep s : steps) {
            int at = row.getOrDefault(s.id(), 0);
            while (rows.size() <= at) {
                rows.add(new ArrayList<>());
            }
            rows.get(at).add(s.id());
        }
        // A step sits by the middle of those it waits for; steps with the same middle keep the plan's order.
        Map<String, Double> place = new HashMap<>();
        for (List<String> r : rows) {
            Map<String, Double> middle = new HashMap<>();
            for (int i = 0; i < r.size(); i++) {
                PlanStep s = live.get(r.get(i));
                double own = (i + 0.5) / r.size();
                middle.put(
                        r.get(i),
                        s == null
                                ? own
                                : s.dependsOn().stream()
                                        .filter(place::containsKey)
                                        .mapToDouble(place::get)
                                        .average()
                                        .orElse(own));
            }
            r.sort((a, b) -> Double.compare(middle.getOrDefault(a, 0.0), middle.getOrDefault(b, 0.0)));
            for (int i = 0; i < r.size(); i++) {
                place.put(r.get(i), (i + 0.5) / r.size());
            }
        }
        List<Edge> edges = new ArrayList<>();
        for (PlanStep s : steps) {
            for (String d : s.dependsOn()) {
                if (row.getOrDefault(d, Integer.MAX_VALUE) < row.getOrDefault(s.id(), 0)) {
                    edges.add(new Edge(d, s.id()));
                }
            }
        }
        rows.removeIf(List::isEmpty);
        return new PlanGraph(rows, edges);
    }

    private static int rowOf(PlanStep s, Map<String, PlanStep> live, Map<String, Integer> row, Set<String> onPath) {
        Integer known = row.get(s.id());
        if (known != null) {
            return known;
        }
        onPath.add(s.id());
        int at = 0;
        for (String d : s.dependsOn()) {
            PlanStep before = live.get(d);
            if (before != null && !onPath.contains(d)) {
                at = Math.max(at, rowOf(before, live, row, onPath) + 1);
            }
        }
        onPath.remove(s.id());
        row.put(s.id(), at);
        return at;
    }
}
