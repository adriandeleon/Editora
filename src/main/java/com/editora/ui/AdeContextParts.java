package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import com.editora.agent.AcpJson;
import com.editora.editor.UiZoom;
import com.editora.ui.AdeContextPopover.Row;

import static com.editora.i18n.Messages.tr;

/**
 * How full a context window is and what fills it: a line with the totals, a stacked bar, a row for each part and a note.
 * The composer's context popover shows one ({@link AdeContextPopover}), and an objective's Context view another ({@link
 * AdeObjectiveContext}). FX thread.
 */
final class AdeContextParts extends VBox {

    private final Label summary = new Label();
    private final HBox bar = new HBox();
    private final VBox rows = new VBox();
    private final Label note = new Label();
    private List<Row> shownRows = List.of();

    AdeContextParts() {
        for (Label l : List.of(summary, note)) {
            l.setWrapText(true);
            l.setFocusTraversable(true); // a screen reader reaches each line
            l.setAccessibleRole(AccessibleRole.TEXT);
        }
        note.getStyleClass().add("ade-placeholder");
        bar.getStyleClass().add("ade-context-bar");
        bar.setMinHeight(Region.USE_PREF_SIZE);
        UiZoom.prefHeight(bar, 8);
        bar.setFillHeight(true);
        bar.setMinWidth(0);
        bar.setPrefWidth(0); // the column's width, not its segments' (which follow that width)
        bar.setMaxWidth(Double.MAX_VALUE);
        Rectangle round = new Rectangle(); // the segments take the bar's rounded ends
        round.widthProperty().bind(bar.widthProperty());
        round.heightProperty().bind(bar.heightProperty());
        round.arcWidthProperty().bind(bar.heightProperty());
        round.arcHeightProperty().bind(bar.heightProperty());
        bar.setClip(round);
        rows.setAccessibleRole(AccessibleRole.PARENT);
        rows.setAccessibleText(tr("ade.context.heading"));
        UiZoom.spacing(rows, 2);
        UiZoom.spacing(this, 8);
        getChildren().addAll(summary, bar, rows, note);
    }

    /**
     * Shows {@code used} of {@code size} tokens in use, made of {@code parts}, which add up to
     * {@code partsUsed} (they were reported at the end of a turn; the totals move during the next one). No size: the
     * agent has not said, and it says so.
     */
    void set(long used, long size, List<AcpJson.ContextPart> parts, long partsUsed) {
        if (size <= 0) {
            summary.setText(tr("ade.context.none"));
            shownRows = List.of();
            bar.getChildren().clear();
            rows.getChildren().clear();
            showBar(false);
            showNote("");
            return;
        }
        double fill = Math.min(1, (double) used / size);
        String line = tr(
                "agent.contextMeter",
                AgentCoordinator.compactCount(used),
                AgentCoordinator.compactCount(size),
                Math.round(100 * fill));
        summary.setText(fill >= AdeComposer.CONTEXT_WARN ? line + " " + tr("ade.context.warn") : line);
        shownRows = AdeContextPopover.rows(size, parts);
        if (shownRows.isEmpty()) {
            drawBar(List.of(new Row("used", "", used, fill, "ade-context-messages")));
            rows.getChildren().clear();
            showNote(tr("ade.context.noParts"));
            return;
        }
        drawBar(shownRows);
        List<Node> out = new ArrayList<>();
        for (Row r : shownRows) {
            out.add(row(r));
        }
        rows.getChildren().setAll(out);
        boolean moved = Math.abs(used - partsUsed) > size / 100;
        showNote(moved ? tr("ade.context.stale") : "");
    }

    private void drawBar(List<Row> parts) {
        List<Node> out = new ArrayList<>();
        double total = 0;
        for (Row r : parts) {
            if (r.tone().equals("ade-context-free")) {
                continue; // the bar's own track is the free space
            }
            Region seg = new Region();
            seg.getStyleClass().addAll("ade-context-segment", r.tone());
            // A share of the bar's width: a bound width follows the popover's zoom and size without a layout pass.
            seg.prefWidthProperty().bind(bar.widthProperty().multiply(r.share()));
            seg.setMinWidth(0);
            seg.setMaxHeight(Double.MAX_VALUE);
            out.add(seg);
            total += r.share();
            if (total >= 1) {
                break;
            }
        }
        bar.getChildren().setAll(out);
        showBar(true);
    }

    private Node row(Row r) {
        Region swatch = new Region();
        swatch.getStyleClass().addAll("ade-context-swatch", r.tone());
        UiZoom.prefWidth(swatch, 8);
        UiZoom.prefHeight(swatch, 8);
        swatch.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        swatch.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        Label name = new Label(r.name());
        name.setMinWidth(0);
        HBox.setHgrow(name, Priority.ALWAYS);
        name.setMaxWidth(Double.MAX_VALUE);
        Label tokens = new Label(AgentCoordinator.compactCount(r.tokens()));
        tokens.getStyleClass().add("ade-placeholder");
        tokens.setMinWidth(Region.USE_PREF_SIZE);
        Label share = new Label(AdeContextPopover.percent(r.share()));
        share.getStyleClass().add("ade-context-share");
        share.setMinWidth(Region.USE_PREF_SIZE);
        UiZoom.prefWidth(share, 40);
        share.setAlignment(Pos.CENTER_RIGHT);
        HBox row = UiZoom.spacing(new HBox(swatch, name, tokens, share), 8);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("ade-context-row");
        row.setFocusTraversable(true);
        row.setAccessibleRole(AccessibleRole.TEXT);
        row.setAccessibleText(AdeContextPopover.text(r));
        return row;
    }

    private void showBar(boolean on) {
        AdeFolderPane.shown(bar, on);
    }

    private void showNote(String text) {
        note.setText(text);
        AdeFolderPane.shown(note, !text.isEmpty());
    }

    /** Puts the keyboard, and a screen reader, on its first line. */
    void focusFirst() {
        summary.requestFocus();
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    /** The summary line as shown. */
    String summaryText() {
        return summary.getText();
    }

    /** The rows as shown, in words ({@link AdeContextPopover#text}). */
    List<String> rowsText() {
        return shownRows.stream().map(AdeContextPopover::text).toList();
    }

    /** The note under the rows, or "" when none shows. */
    String noteText() {
        return note.isVisible() ? note.getText() : "";
    }

    /** The bar's segments' style tones, in order (the free space is the track, not a segment). */
    List<String> barTones() {
        return bar.getChildren().stream().map(n -> n.getStyleClass().get(1)).toList();
    }
}
