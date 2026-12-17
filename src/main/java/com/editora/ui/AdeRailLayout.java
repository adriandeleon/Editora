package com.editora.ui;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.editora.config.AdeWindowState;

/**
 * How the ADE window lays out its side panes (docs/ade-side-panes.md, "Moving and hiding"): the rail's buttons top to
 * bottom, the ones the user hid, whether the rail shows, and whether the column and its rail are at the window's left
 * edge. Every change makes a new layout, so the window computes first and applies once. Pure.
 *
 * @param order every pane of {@link AdeWindowState#PANES}, each once, in the rail's order
 * @param hidden the panes whose rail button is hidden; each still opens by its key, the menu and the palette
 * @param visible whether the rail shows
 * @param left whether the column and its rail are at the window's left edge (the sessions sidebar at its right)
 */
public record AdeRailLayout(List<String> order, Set<String> hidden, boolean visible, boolean left) {

    /** Every pane in its default order, every button shown, the rail on the right. */
    public static final AdeRailLayout DEFAULT = new AdeRailLayout(AdeWindowState.PANES, Set.of(), true, false);

    public AdeRailLayout {
        order = AdeWindowState.railOrder(order);
        LinkedHashSet<String> known = new LinkedHashSet<>();
        for (String pane : order) {
            if (hidden.contains(pane)) {
                known.add(pane);
            }
        }
        hidden = java.util.Collections.unmodifiableSet(known);
    }

    /** The layout {@code s} keeps. */
    public static AdeRailLayout of(AdeWindowState s) {
        return new AdeRailLayout(s.railOrder, new LinkedHashSet<>(s.railHidden), s.railVisible, s.panesLeft);
    }

    /** Writes this layout into {@code s}. */
    public void writeTo(AdeWindowState s) {
        s.railOrder = order;
        s.railHidden = List.copyOf(hidden);
        s.railVisible = visible;
        s.panesLeft = left;
    }

    /** The panes whose button shows on the rail, top to bottom. */
    public List<String> shown() {
        List<String> out = new ArrayList<>();
        for (String pane : order) {
            if (!hidden.contains(pane)) {
                out.add(pane);
            }
        }
        return out;
    }

    /** Whether {@code pane}'s button shows on the rail. */
    public boolean onRail(String pane) {
        return !hidden.contains(pane);
    }

    /** Whether this is {@link #DEFAULT}: Reset Layout would change nothing. */
    public boolean isDefault() {
        return equals(DEFAULT);
    }

    /**
     * Whether {@code pane}'s button can move one place up ({@code step} -1) or down (1) among the buttons shown: not
     * the first going up, not the last going down, not a hidden one.
     */
    public boolean canMove(String pane, int step) {
        List<String> shown = shown();
        int i = shown.indexOf(pane);
        int to = i + Integer.signum(step);
        return i >= 0 && step != 0 && to >= 0 && to < shown.size();
    }

    /**
     * {@code pane}'s button one place up ({@code step} -1) or down (1), past the shown button next to it, so a hidden
     * button in between never makes a move look like nothing happened. This layout when it cannot move.
     */
    public AdeRailLayout moved(String pane, int step) {
        if (!canMove(pane, step)) {
            return this;
        }
        List<String> shown = shown();
        String neighbour = shown.get(shown.indexOf(pane) + Integer.signum(step));
        return dropped(pane, neighbour, step > 0);
    }

    /** {@code pane}'s button dropped just before ({@code after} false) or after {@code target}'s: a drag on the rail. */
    public AdeRailLayout dropped(String pane, String target, boolean after) {
        return new AdeRailLayout(ToolWindowDock.dropOnto(order, pane, target, after), hidden, visible, left);
    }

    /** {@code pane}'s button dropped on the rail's empty space: last. */
    public AdeRailLayout droppedAtEnd(String pane) {
        return new AdeRailLayout(ToolWindowDock.dropAtEnd(order, pane), hidden, visible, left);
    }

    /** {@code pane}'s button shown on the rail ({@code on}) or hidden from it. */
    public AdeRailLayout withButton(String pane, boolean on) {
        Set<String> next = new LinkedHashSet<>(hidden);
        if (on) {
            next.remove(pane);
        } else {
            next.add(pane);
        }
        return new AdeRailLayout(order, next, visible, left);
    }

    /** The rail shown ({@code on}) or hidden. */
    public AdeRailLayout withVisible(boolean on) {
        return new AdeRailLayout(order, hidden, on, left);
    }

    /** The column and its rail at the window's left edge ({@code on}) or its right. */
    public AdeRailLayout withLeft(boolean on) {
        return new AdeRailLayout(order, hidden, visible, on);
    }
}
