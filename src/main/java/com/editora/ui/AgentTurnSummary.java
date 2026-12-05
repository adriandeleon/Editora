package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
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

    AgentTurnSummary(int fileCount, Runnable onReview, Runnable onUndo, Consumer<AcpJson.Location> onOpen) {
        this(fileCount, () -> {}, onReview, onUndo, onOpen);
    }

    /** As above, with <b>Keep All</b>: the turn's changes are taken into what you have reviewed. */
    AgentTurnSummary(
            int fileCount, Runnable onKeepAll, Runnable onReview, Runnable onUndo, Consumer<AcpJson.Location> onOpen) {
        getStyleClass().add("agent-turn-summary");
        UiZoom.spacing(this, 4);
        countsLabel.setText(tr("agent.summary.files", fileCount));
        countsLabel.getStyleClass().add("agent-turn-summary-title");
        UiZoom.spacing(countBadges, 4);
        countBadges.setAlignment(Pos.CENTER_LEFT);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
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
        HBox head = UiZoom.spacing(new HBox(countsLabel, countBadges, spacer, keepAll, review, undo), 6);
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
        head.getChildren().add(head.getChildren().indexOf(keepAllButton) + 1, save);
        return this;
    }

    /** Shows each file with its counts, once they are worked out (off the FX thread). */
    void setFiles(List<FileChange> changes) {
        int added = 0;
        int removed = 0;
        files.getChildren().clear();
        for (FileChange c : changes) {
            added += c.added();
            removed += c.removed();
            PressableLabel link = new PressableLabel(
                    () -> onOpen.accept(new AcpJson.Location(c.file().toString(), null)));
            link.setText(
                    AgentToolCard.locationText(new AcpJson.Location(c.file().toString(), null)));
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
            files.getChildren().add(row);
        }
        countBadges.getChildren().setAll(AgentDiffView.counts(added, removed));
    }
}
