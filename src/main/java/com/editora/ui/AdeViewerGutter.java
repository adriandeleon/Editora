package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

import org.jspecify.annotations.Nullable;

/**
 * The gutter of the ADE Files pane's read-only viewer (T4 of docs/ade-ide-tools.md): the line numbers, and the columns
 * other features add beside them. It is built of columns so that the debugger's later phase can add its breakpoint
 * column here (docs/ade-debugger.md) without touching the viewer: {@link #add} a column, and {@link #redraw} when what
 * it shows changes. Each visible line's cell is built as the viewer lays it out, never for lines off screen. FX thread.
 */
final class AdeViewerGutter implements IntFunction<Node> {

    /** One column of the gutter: the node it shows beside 0-based {@code paragraph}, or null for nothing there. */
    @FunctionalInterface
    interface Column {
        @Nullable
        Node cell(int paragraph);
    }

    private final List<Column> columns = new ArrayList<>();
    private final org.fxmisc.richtext.GenericStyledArea<?, ?, ?> area;

    AdeViewerGutter(org.fxmisc.richtext.GenericStyledArea<?, ?, ?> area) {
        this.area = area;
        columns.add(this::lineNumber);
    }

    /** Puts {@code column} after the columns already there (the line numbers come first). */
    void add(Column column) {
        columns.add(column);
        redraw();
    }

    /** Removes {@code column}; nothing when it is not there. */
    void remove(Column column) {
        if (columns.remove(column)) {
            redraw();
        }
    }

    /** How many columns the gutter has, line numbers included (tests). */
    int columns() {
        return columns.size();
    }

    /** Builds every visible line's cell again: a column's content changed. */
    void redraw() {
        area.setParagraphGraphicFactory(null);
        area.setParagraphGraphicFactory(this);
    }

    @Override
    public Node apply(int paragraph) {
        HBox box = new HBox();
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("ade-file-gutter");
        for (Column c : columns) {
            Node cell = c.cell(paragraph);
            if (cell != null) {
                box.getChildren().add(cell);
            }
        }
        return box;
    }

    /** The 1-based line number, as wide as the file's last one, so the text does not shift as it scrolls. */
    private Node lineNumber(int paragraph) {
        Label number = new Label(pad(paragraph + 1, area.getParagraphs().size()));
        number.getStyleClass().add("lineno");
        number.setMouseTransparent(true);
        return number;
    }

    /** {@code line} right-aligned to the width of {@code lines}, the last line's number. Pure. */
    static String pad(int line, int lines) {
        String n = Integer.toString(line);
        int width = Integer.toString(Math.max(1, lines)).length();
        return n.length() >= width ? n : " ".repeat(width - n.length()) + n;
    }
}
