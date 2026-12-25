package com.editora.ui;

import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.layout.Region;

import org.jspecify.annotations.Nullable;

/**
 * Holds a card in a cell of a list that scrolls sideways, and keeps the card in view: as wide as what the list shows,
 * not as the cell (which is as wide as the list's widest row), and in place while the rows scroll under it. A list's
 * cells are all as wide as its widest row, so a card that simply filled its cell had its right end off the pane.
 *
 * <p>The holder itself asks for no width, so a card never widens the list. A sideways scroll moves the card with a
 * translation, no layout; only a new list width lays it out again. It listens to the list only while it is in a scene,
 * so a card its cell dropped is not kept. The card's width always leaves the vertical scroll bar's room, so the text
 * does not wrap anew when that bar comes and goes.
 */
final class InViewCard extends Region {

    private final ListView<?> list;
    private final Region card;
    private final InvalidationListener onWidth = o -> requestLayout();
    private final InvalidationListener onScroll = o -> follow();
    private @Nullable ScrollBar sideways;

    InViewCard(ListView<?> list, Region card) {
        this.list = list;
        this.card = card;
        getChildren().add(card);
        setMinWidth(0);
        sceneProperty().addListener((o, was, now) -> {
            if (was == null && now != null) {
                attach();
            } else if (was != null && now == null) {
                detach();
            }
        });
    }

    private void attach() {
        list.widthProperty().addListener(onWidth);
        ScrollBar bar = bar(Orientation.HORIZONTAL);
        sideways = bar;
        if (bar != null) {
            bar.valueProperty().addListener(onScroll);
            bar.visibleProperty().addListener(onScroll);
        }
    }

    private void detach() {
        list.widthProperty().removeListener(onWidth);
        ScrollBar bar = sideways;
        sideways = null;
        if (bar != null) {
            bar.valueProperty().removeListener(onScroll);
            bar.visibleProperty().removeListener(onScroll);
        }
    }

    /** The list's own scroll bar: a direct child of its flow, so no search through the cells. */
    private @Nullable ScrollBar bar(Orientation way) {
        for (Node skinPart : list.getChildrenUnmodifiable()) {
            if (skinPart instanceof Parent flow && flow.getStyleClass().contains("virtual-flow")) {
                for (Node n : flow.getChildrenUnmodifiable()) {
                    if (n instanceof ScrollBar b && b.getOrientation() == way) {
                        return b;
                    }
                }
            }
        }
        return null;
    }

    /** The width that shows, less the insets of the list, of the cell and of what lies between it and this holder. */
    private double shownWidth() {
        Insets own = list.getInsets();
        double width = list.getWidth() - own.getLeft() - own.getRight();
        for (Parent p = getParent(); p instanceof Region r; p = p.getParent()) {
            width -= r.getInsets().getLeft() + r.getInsets().getRight();
            if (p instanceof ListCell<?>) {
                break;
            }
        }
        ScrollBar down = bar(Orientation.VERTICAL);
        return Math.max(0, snapSizeX(width - (down == null ? 0 : down.prefWidth(-1))));
    }

    private void follow() {
        ScrollBar bar = sideways;
        double scrolled = bar != null && bar.isVisible() ? bar.getValue() : 0;
        card.setTranslateX(Math.max(0, Math.min(scrolled, getWidth() - card.getWidth())));
    }

    @Override
    protected double computePrefWidth(double height) {
        return 0;
    }

    @Override
    protected double computePrefHeight(double width) {
        return card.prefHeight(shownWidth());
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    protected void layoutChildren() {
        card.resizeRelocate(0, 0, shownWidth(), getHeight());
        follow();
    }
}
