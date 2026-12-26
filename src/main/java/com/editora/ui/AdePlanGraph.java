package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import javafx.scene.control.Control;
import javafx.scene.layout.Pane;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Polygon;

import com.editora.objective.PlanGraph;

/**
 * A plan's steps as a graph (C5): a box per step, an arrow from each step to those that wait for it, top to bottom.
 * The boxes share the width there is; a row that would squeeze them goes on under itself. Their words and menus are
 * the caller's, the same as the list's. FX thread.
 */
final class AdePlanGraph extends Pane {

    static final String STYLE = "ade-objective-graph";

    /** The narrowest a box gets before its row goes on under itself, and the widest. */
    static final double MIN_BOX = 120;

    static final double MAX_BOX = 220;

    private static final double GAP = 12;
    private static final double ROW_GAP = 26;
    private static final double HEAD = 5;

    private final List<List<Control>> rows = new ArrayList<>();
    private final List<Arrow> arrows = new ArrayList<>();

    private record Arrow(Control from, Control to, CubicCurve line, Polygon head) {}

    /** {@code graph} drawn, each step's box as {@code box} makes it from the step's id. */
    AdePlanGraph(PlanGraph graph, Function<String, Control> box) {
        getStyleClass().add(STYLE);
        Map<String, Control> boxes = new HashMap<>();
        for (List<String> ids : graph.rows()) {
            List<Control> row = new ArrayList<>();
            for (String id : ids) {
                Control c = box.apply(id);
                boxes.put(id, c);
                row.add(c);
            }
            rows.add(row);
        }
        for (PlanGraph.Edge e : graph.edges()) {
            Control from = boxes.get(e.from());
            Control to = boxes.get(e.to());
            if (from != null && to != null) {
                CubicCurve line = new CubicCurve();
                line.getStyleClass().add("ade-objective-graph-line");
                Polygon head = new Polygon(0, 0, -HEAD, -HEAD * 1.6, HEAD, -HEAD * 1.6);
                head.getStyleClass().add("ade-objective-graph-head");
                for (var shape : List.of(line, head)) {
                    shape.setManaged(false);
                    shape.setMouseTransparent(true);
                }
                arrows.add(new Arrow(from, to, line, head));
                getChildren().addAll(line, head); // under the boxes: an arrow past a row goes behind it
            }
        }
        rows.forEach(r -> getChildren().addAll(r)); // the Tab key goes row by row
    }

    /** The boxes, row by row (tests). */
    List<List<Control>> boxes() {
        return rows;
    }

    /** How many arrows are drawn (tests). */
    int arrowCount() {
        return arrows.size();
    }

    @Override
    public javafx.geometry.Orientation getContentBias() {
        return javafx.geometry.Orientation.HORIZONTAL;
    }

    @Override
    protected double computeMinWidth(double height) {
        return MIN_BOX;
    }

    @Override
    protected double computePrefWidth(double height) {
        return MIN_BOX * 3;
    }

    @Override
    protected double computePrefHeight(double width) {
        return place(width <= 0 ? computePrefWidth(-1) : width, false);
    }

    @Override
    protected void layoutChildren() {
        place(getWidth(), true);
        for (Arrow a : arrows) {
            double x1 = a.from().getLayoutX() + a.from().getWidth() / 2;
            double y1 = a.from().getLayoutY() + a.from().getHeight();
            double x2 = a.to().getLayoutX() + a.to().getWidth() / 2;
            double y2 = a.to().getLayoutY();
            double bend = Math.max(8, (y2 - y1) / 2);
            a.line().setStartX(x1);
            a.line().setStartY(y1);
            a.line().setControlX1(x1);
            a.line().setControlY1(y1 + bend);
            a.line().setControlX2(x2);
            a.line().setControlY2(y2 - bend);
            a.line().setEndX(x2);
            a.line().setEndY(y2 - HEAD);
            a.head().setLayoutX(x2);
            a.head().setLayoutY(y2);
        }
    }

    /** Places the boxes in {@code width}, when {@code move}, and says how high they come to. */
    private double place(double width, boolean move) {
        int most = (int) Math.max(1, Math.floor((width + GAP) / (MIN_BOX + GAP)));
        double y = 0;
        for (List<Control> row : rows) {
            for (int from = 0; from < row.size(); from += most) {
                List<Control> line = row.subList(from, Math.min(row.size(), from + most));
                double each = Math.min(MAX_BOX, (width - GAP * (line.size() - 1)) / line.size());
                double high = 0;
                for (Control c : line) {
                    high = Math.max(high, c.prefHeight(each));
                }
                if (move) {
                    double x = (width - each * line.size() - GAP * (line.size() - 1)) / 2;
                    for (Control c : line) {
                        c.resizeRelocate(snapPositionX(x), snapPositionY(y), snapSizeX(each), snapSizeY(high));
                        x += each + GAP;
                    }
                }
                y += high + ROW_GAP;
            }
        }
        return y == 0 ? 0 : y - ROW_GAP;
    }
}
