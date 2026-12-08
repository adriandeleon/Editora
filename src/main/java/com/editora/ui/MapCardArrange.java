package com.editora.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Where the Project Map's Tidy Cards and Gather Cards put the open cards (Map gaps round 4, item 2). Pure: a card is
 * its footprint as drawn, {@code {x, y, w, h}} in the map area's pixels — the card with what is stuck on it — and each
 * answer is the footprint's new corner, {@code {x, y}}, in the order the footprints were given.
 */
final class MapCardArrange {

    private MapCardArrange() {}

    /**
     * Tidy Cards: no card covers another. The cards are taken in order across the map's flow — top to bottom when it
     * flows across the panel, left to right when it flows down or up it — and one that covers a card already taken
     * moves on past it, the same way, {@code gap} clear of it: below it, or right of it. A card that covers nothing
     * stays where it is, so a tidy map is left as it was.
     */
    static double[][] tidy(List<double[]> footprints, boolean horizontalFlow, double gap) {
        int along = horizontalFlow ? 1 : 0; // the axis cards move on: down beside a column, or right along a row
        int across = 1 - along;
        List<Integer> order = new ArrayList<>(footprints.size());
        for (int i = 0; i < footprints.size(); i++) {
            order.add(i);
        }
        order.sort(Comparator.comparingDouble((Integer i) -> footprints.get(i)[along])
                .thenComparingDouble(i -> footprints.get(i)[across]));
        double[][] corners = new double[footprints.size()][];
        List<double[]> taken = new ArrayList<>(footprints.size());
        for (int i : order) {
            double[] box = footprints.get(i).clone();
            double[] covered = firstCovered(box, taken);
            while (covered != null) {
                box[along] = covered[along] + covered[along + 2] + gap;
                covered = firstCovered(box, taken);
            }
            taken.add(box);
            corners[i] = new double[] {box[0], box[1]};
        }
        return corners;
    }

    /**
     * Push aside: card {@code fixed} just opened, moved or grew, and stays where it is; the cards it covers move out of
     * its way across the map's flow — those that start level with it or after it on past it (down, or right), those
     * that start before it back (up, or left) — and so, in turn, do the cards a moved card now covers. A card that a
     * moved card lands on is jumped past, not pushed; a card that nothing moved onto stays, even if it covers another.
     */
    static double[][] pushAside(List<double[]> footprints, int fixed, boolean horizontalFlow, double gap) {
        return pushAside(footprints, fixed, horizontalFlow, gap, Double.NEGATIVE_INFINITY);
    }

    /**
     * As above, where a card pushed back would start before {@code start} along the flow (above the map area's top,
     * or left of its left edge, where its title bar could not be reached) is pushed on past instead.
     */
    static double[][] pushAside(
            List<double[]> footprints, int fixed, boolean horizontalFlow, double gap, double start) {
        int along = horizontalFlow ? 1 : 0;
        double[][] corners = new double[footprints.size()][];
        double[] anchor = footprints.get(fixed);
        corners[fixed] = new double[] {anchor[0], anchor[1]};
        List<Integer> after = new ArrayList<>();
        List<Integer> before = new ArrayList<>();
        for (int i = 0; i < footprints.size(); i++) {
            if (i != fixed) {
                (footprints.get(i)[along] >= anchor[along] ? after : before).add(i);
            }
        }
        after.sort(Comparator.comparingDouble((Integer i) -> footprints.get(i)[along]));
        before.sort(Comparator.comparingDouble((Integer i) -> -footprints.get(i)[along]));
        List<double[]> taken = new ArrayList<>(List.of(anchor));
        List<double[]> pushers = new ArrayList<>(List.of(anchor));
        for (int i : after) {
            corners[i] = pushed(footprints.get(i), taken, pushers, along, gap, true, start);
        }
        for (int i : before) {
            corners[i] = pushed(footprints.get(i), taken, pushers, along, gap, false, start);
        }
        return corners;
    }

    /**
     * Where {@code footprint} goes when {@link #pushAside} reaches it: past everything of {@code taken} it covers,
     * on ({@code forward}) or back along {@code along}, if it covers one of {@code pushers}; else where it is. Back
     * past {@code start} it goes on instead.
     */
    private static double[] pushed(
            double[] footprint,
            List<double[]> taken,
            List<double[]> pushers,
            int along,
            double gap,
            boolean forward,
            double start) {
        double[] box = footprint.clone();
        if (firstCovered(box, pushers) != null) {
            past(box, taken, along, gap, forward);
            if (!forward && box[along] < start) {
                box = footprint.clone();
                past(box, taken, along, gap, true);
            }
            pushers.add(box);
        }
        taken.add(box);
        return new double[] {box[0], box[1]};
    }

    /** Moves {@code box} along {@code along}, on or back, until it covers nothing of {@code taken}. */
    private static void past(double[] box, List<double[]> taken, int along, double gap, boolean forward) {
        double[] covered = firstCovered(box, taken);
        while (covered != null) {
            box[along] = forward ? covered[along] + covered[along + 2] + gap : covered[along] - box[along + 2] - gap;
            covered = firstCovered(box, taken);
        }
    }

    /**
     * Gather Cards: every card in rows from the top left of the map area ({@code margin} in from its edges), in the
     * order given, {@code gap} apart; a row ends where the next card would pass the area's right edge ({@code width}),
     * and the next row starts below the tallest card of the one before. A card that would cover something of {@code
     * avoid} ({@code {x, y, w, h}}: the zoom bar and the overview) moves on past it along its row first. Rows that do
     * not fit go on below the area, where panning reaches them.
     */
    static double[][] gather(List<double[]> footprints, double width, double margin, double gap, List<double[]> avoid) {
        return gather(footprints, width, margin, gap, avoid, java.util.Set.of());
    }

    /**
     * As above, where each index of {@code breaks} starts a row of its own: a card group's first card (round 4, item
     * 5), so each group's cards stay together, a row apart from the next group's.
     */
    static double[][] gather(
            List<double[]> footprints,
            double width,
            double margin,
            double gap,
            List<double[]> avoid,
            java.util.Set<Integer> breaks) {
        double[][] corners = new double[footprints.size()][];
        double x = margin;
        double y = margin;
        double rowHeight = 0;
        for (int i = 0; i < footprints.size(); i++) {
            double[] box = footprints.get(i);
            double w = box[2];
            double h = box[3];
            if (breaks.contains(i) && x > margin) { // a new group: a row of its own
                y += rowHeight + gap;
                rowHeight = 0;
                x = margin;
            }
            double[] spot = {x, y, w, h};
            while (true) {
                if (spot[0] + w > width - margin && spot[0] > margin) { // the row is full: the next one
                    y += rowHeight + gap;
                    rowHeight = 0;
                    spot = new double[] {margin, y, w, h};
                }
                double[] covered = firstCovered(spot, avoid);
                if (covered == null) {
                    break;
                }
                if (covered[0] + covered[2] + gap + w > width - margin) {
                    spot[0] = width; // nothing past it on this row: wraps above
                    if (margin + w > width - margin) {
                        break; // wider than the area: it stays at the row's start
                    }
                    continue;
                }
                spot[0] = covered[0] + covered[2] + gap;
            }
            corners[i] = new double[] {spot[0], spot[1]};
            x = spot[0] + w + gap;
            rowHeight = Math.max(rowHeight, h);
        }
        return corners;
    }

    /** The first of {@code boxes} that {@code box} covers (by more than half a pixel each way), or null. */
    private static double @Nullable [] firstCovered(double[] box, List<double[]> boxes) {
        for (double[] other : boxes) {
            double wide = Math.min(box[0] + box[2], other[0] + other[2]) - Math.max(box[0], other[0]);
            double high = Math.min(box[1] + box[3], other[1] + other[3]) - Math.max(box[1], other[1]);
            if (wide > 0.5 && high > 0.5) {
                return other;
            }
        }
        return null;
    }
}
