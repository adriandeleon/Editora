package com.editora.ui;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * The small marks a Project Map row draws over its icon and along its edge: the problem dot, the TODO dot (round 3,
 * item 5) and the coverage stripe (round 3, item 8). Each is given the map's {@code zoom} and its colours, resolved by
 * {@link MapSurface} from the theme; the counts behind them are in the row's tooltip.
 */
final class MapRowMarks {

    private MapRowMarks() {}

    /**
     * A row's problems: a dot on its icon's lower corner in {@code ink} (red with an error, amber with only warnings),
     * ringed in the row's {@code ground} so it stands off the icon.
     */
    static void problemDot(GraphicsContext g, double iconX, double iconY, double zoom, Color ground, Color ink) {
        dot(g, iconX + 15 * zoom, iconY + 15 * zoom, 3.6 * zoom, zoom, ground, ink);
    }

    /** A row holding TODO comments: a smaller dot in the accent on its icon's top corner, clear of the problem dot. */
    static void todoDot(GraphicsContext g, double iconX, double iconY, double zoom, Color ground, Color accent) {
        dot(g, iconX + 15 * zoom, iconY + 1 * zoom, 3.2 * zoom, zoom, ground, accent);
    }

    /**
     * The TODO dot's ink: the accent, or {@code onAccent} (the selected row's label colour) on a row filled with the
     * accent, where an accent dot would not show. Pure.
     */
    static Color todoInk(boolean onAccentRow, Color accent, Color onAccent) {
        return onAccentRow ? onAccent : accent;
    }

    /**
     * The coverage stripe's "ran" ink: {@code ran} (green), or {@code onAccent} on a row filled with the accent, where
     * green on the accent cannot be told from it and only the missed part would show. Pure.
     */
    static Color ranInk(boolean onAccentRow, Color ran, Color onAccent) {
        return onAccentRow ? onAccent : ran;
    }

    /** A row declaring Spring beans: a dot in Spring's green on its icon's lower-left corner, clear of the others. */
    static void springDot(GraphicsContext g, double iconX, double iconY, double zoom, Color ground, Color green) {
        dot(g, iconX + 1 * zoom, iconY + 15 * zoom, 3.2 * zoom, zoom, ground, green);
    }

    /**
     * A row the coverage report speaks of: a thin stripe along its top edge ({@code x}, {@code y}, {@code width} of
     * the row as drawn), {@code ran} for the share of its lines the tests ran and {@code missed} for the rest (the heat
     * meter has the bottom edge). Nothing for a row with no lines counted.
     */
    static void coverageStripe(
            GraphicsContext g,
            double x,
            double y,
            double width,
            double zoom,
            ProjectMapCoverage.Lines lines,
            boolean onAccent,
            Color ran,
            Color missed) {
        if (!lines.any()) {
            return;
        }
        double inset = 8 * zoom;
        double length = width - inset * 2;
        double covered = length * lines.covered() / lines.total();
        double thickness = Math.max(1.5, 2 * zoom);
        double top = y + 1.5 * zoom;
        double alpha = g.getGlobalAlpha();
        g.setGlobalAlpha(alpha * (onAccent ? 0.95 : 0.8));
        g.setFill(ran);
        g.fillRect(x + inset, top, covered, thickness);
        g.setFill(missed);
        g.fillRect(x + inset + covered, top, length - covered, thickness);
        g.setGlobalAlpha(alpha);
    }

    private static void dot(GraphicsContext g, double cx, double cy, double r, double zoom, Color ground, Color ink) {
        double ring = r + 1.2 * zoom;
        g.setFill(ground);
        g.fillOval(cx - ring, cy - ring, 2 * ring, 2 * ring);
        g.setFill(ink);
        g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
    }
}
