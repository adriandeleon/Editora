package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.editor.LazyTooltip;
import com.editora.editor.PressableLabel;
import com.editora.editor.UiZoom;

import static com.editora.i18n.Messages.tr;

/**
 * The bar that ends a turn that changed files: how many, the lines added and removed, a link per file, and
 * <b>Review</b> (the turn's files, before the turn against now, in one diff tab) and <b>Undo</b> (put them back as
 * they were before the turn, after asking).
 */
final class AgentTurnSummary extends VBox {

    /** One file the turn changed: its lines added and removed ({@code created}: the turn made it). */
    record FileChange(Path file, boolean created, int added, int removed) {}

    private final Label countsLabel = new Label();
    private final HBox countBadges = new HBox();
    private final FlowPane files = new FlowPane();
    /** Keep All, Save All, Review, Undo, beside the counts when they fit... */
    private final HBox beside = new HBox();
    /** ...else on a row of their own, wrapping. */
    private final FlowPane below = new FlowPane();

    AgentTurnSummary(int fileCount, Runnable onReview, Runnable onUndo, Consumer<AcpJson.Location> onOpen) {
        this(fileCount, () -> {}, onReview, onUndo, onOpen);
    }

    /** As above, with <b>Keep All</b>: the turn's changes are taken into what you have reviewed. */
    AgentTurnSummary(
            int fileCount, Runnable onKeepAll, Runnable onReview, Runnable onUndo, Consumer<AcpJson.Location> onOpen) {
        getStyleClass().add("agent-turn-summary");
        // Takes the panel's width, however narrow: the buttons move below the counts rather than widen the bar.
        setMinWidth(0);
        UiZoom.spacing(this, 4);
        countsLabel.setText(tr("agent.summary.files", fileCount));
        countsLabel.getStyleClass().add("agent-turn-summary-title");
        UiZoom.spacing(countBadges, 4);
        countBadges.setAlignment(Pos.CENTER_LEFT);
        Button keepAll = new Button(tr("agent.summary.keepAll"));
        keepAll.getStyleClass().addAll("small", "accent");
        keepAll.setOnAction(e -> {
            keepAll.setDisable(true);
            onKeepAll.run();
        });
        Button review = new Button(tr("agent.summary.review"));
        review.getStyleClass().add("small");
        review.setOnAction(e -> onReview.run());
        Button undo = new Button(tr("agent.summary.undo"));
        undo.getStyleClass().add("small");
        undo.setOnAction(e -> onUndo.run());
        // The buttons never shrink below their text (AGENTUI-2: in a dock every label and button ellipsized to
        // "Kee… Sav… Re… U…"); they sit after the counts when there is room, else on a row of their own, wrapping.
        for (Button b : List.of(keepAll, review, undo)) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        countsLabel.setMinWidth(Region.USE_PREF_SIZE);
        countBadges.setMinWidth(Region.USE_PREF_SIZE);
        beside.getChildren().addAll(keepAll, review, undo);
        UiZoom.spacing(beside, 6);
        beside.setAlignment(Pos.CENTER_RIGHT);
        beside.setMinWidth(Region.USE_PREF_SIZE);
        below.setHgap(UiZoom.px(6));
        below.setVgap(UiZoom.px(4));
        below.setAlignment(Pos.CENTER_LEFT);
        below.getStyleClass().add("agent-turn-summary-actions");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox head = UiZoom.spacing(new HBox(countsLabel, countBadges, spacer, beside), 6);
        this.head = head;
        this.keepAllButton = keepAll;
        head.setAlignment(Pos.CENTER_LEFT);
        files.setHgap(10);
        files.setVgap(2);
        files.getStyleClass().add("agent-turn-summary-files");
        getChildren().addAll(head, files);
        this.onOpen = onOpen;
    }

    private final Consumer<AcpJson.Location> onOpen;
    private final HBox head;
    private final Button keepAllButton;

    /**
     * Adds <b>Save All</b> after Keep All: the turn's edits to open files, unsaved until now, are written to disk.
     * Pressed once; a turn that saved nothing says so on the status line.
     */
    AgentTurnSummary withSaveAll(Runnable onSaveAll) {
        Button save = new Button(tr("agent.summary.saveAll"));
        save.getStyleClass().add("small");
        save.setOnAction(e -> {
            save.setDisable(true);
            onSaveAll.run();
        });
        save.setMinWidth(Region.USE_PREF_SIZE);
        List<javafx.scene.Node> row = actionsWrapped() ? below.getChildren() : beside.getChildren();
        row.add(row.indexOf(keepAllButton) + 1, save);
        return this;
    }

    /** Whether the buttons are on a row of their own (the bar is too narrow for them beside the counts). */
    private boolean actionsWrapped() {
        return below.getParent() == this;
    }

    @Override
    protected void layoutChildren() {
        // Beside the counts when the whole head fits on one line, else below them. Decided from preferred widths
        // only, so it cannot flip back and forth.
        double gap = head.getSpacing();
        double oneLine = snappedLeftInset()
                + countsLabel.prefWidth(-1)
                + gap
                + countBadges.prefWidth(-1)
                + gap
                + actionsOneLineWidth()
                + snappedRightInset();
        boolean wrap = getWidth() > 0 && getWidth() < oneLine;
        if (wrap && !actionsWrapped()) {
            List<javafx.scene.Node> buttons = List.copyOf(beside.getChildren());
            beside.getChildren().clear();
            below.getChildren().setAll(buttons);
            getChildren().add(1, below);
        } else if (!wrap && actionsWrapped()) {
            List<javafx.scene.Node> buttons = List.copyOf(below.getChildren());
            below.getChildren().clear();
            getChildren().remove(below);
            beside.getChildren().setAll(buttons);
        }
        super.layoutChildren();
    }

    /** The buttons' width side by side. */
    private double actionsOneLineWidth() {
        double w = 0;
        List<javafx.scene.Node> buttons = actionsWrapped() ? below.getChildren() : beside.getChildren();
        for (javafx.scene.Node n : buttons) {
            w += n.prefWidth(-1);
        }
        return w + below.getHgap() * Math.max(0, buttons.size() - 1);
    }

    /** Shows each file with its counts, once they are worked out (off the FX thread); the first {@link #LINKS}. */
    void setFiles(List<FileChange> changes) {
        int added = 0;
        int removed = 0;
        for (FileChange c : changes) {
            added += c.added();
            removed += c.removed();
        }
        fillFiles(files, changes, onOpen);
        countBadges.getChildren().setAll(AgentDiffView.counts(added, removed));
    }

    /**
     * File links a turn's line or card shows before "+N more" (ADE UI/UX review 2026-12-11, C5): a turn that touched
     * 200 files put 200 links inline.
     */
    static final int LINKS = 8;

    /**
     * Puts in {@code into} a row per file of {@code changes}, the first {@link #LINKS}, then "+N more", which shows the
     * rest in its place.
     */
    static void fillFiles(Pane into, List<FileChange> changes, Consumer<AcpJson.Location> onOpen) {
        List<javafx.scene.Node> rows = into.getChildren();
        rows.clear();
        List<FileChange> head = ListCap.head(changes, LINKS);
        for (FileChange c : head) {
            rows.add(fileRow(c, onOpen));
        }
        int more = changes.size() - head.size();
        if (more > 0) {
            PressableLabel rest = new PressableLabel(() -> {});
            rest.setText(tr("agent.summary.moreFiles", more));
            rest.setAccessibleText(rest.getText());
            rest.getStyleClass().addAll("agent-tool-location", "agent-summary-more");
            rest.setAction(() -> {
                int at = rows.indexOf(rest);
                if (at < 0) {
                    return;
                }
                List<javafx.scene.Node> tail = new java.util.ArrayList<>(more);
                for (FileChange c : changes.subList(head.size(), changes.size())) {
                    tail.add(fileRow(c, onOpen));
                }
                rows.remove(at);
                rows.addAll(at, tail);
                if (!tail.isEmpty()
                        && tail.getFirst() instanceof HBox row
                        && !row.getChildren().isEmpty()) {
                    row.getChildren().getFirst().requestFocus(); // the keyboard was on "+N more", now gone
                }
            });
            rows.add(rest);
        }
    }

    /** One changed file: a link that opens it, "new" when the turn made it, and its lines added and removed. */
    static HBox fileRow(FileChange c, Consumer<AcpJson.Location> onOpen) {
        PressableLabel link = new PressableLabel(
                () -> onOpen.accept(new AcpJson.Location(c.file().toString(), null)));
        link.setText(AgentToolCard.locationText(new AcpJson.Location(c.file().toString(), null)));
        link.getStyleClass().add("agent-tool-location");
        link.setAccessibleHelp(tr("agent.openFileTooltip"));
        LazyTooltip.install(link, () -> c.file().toString());
        HBox row = UiZoom.spacing(new HBox(link), 4);
        row.setAlignment(Pos.CENTER_LEFT);
        if (c.created()) {
            Label created = new Label(tr("agent.diff.new"));
            created.getStyleClass().add("agent-diff-file-added");
            row.getChildren().add(created);
        }
        row.getChildren().addAll(AgentDiffView.counts(c.added(), c.removed()));
        return row;
    }
}
