package com.editora.ui;

import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.editor.PressableBox;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The turn's plan as a task list, pinned over the ADE transcript: "Tasks · 2 of 5", a progress bar, and one row per
 * task (☐ ◐ ☑). It shows open while a turn works and folds to its head line once every task is done or the turn
 * ends; its head opens and closes it. Hidden while there is no plan.
 */
final class AdePlanCard extends VBox {

    private final PressableBox head = new PressableBox(() -> {});
    private final Label chevron = new Label();
    private final Label title = new Label();
    private final ProgressBar progress = new ProgressBar(0);
    private final VBox rows = UiZoom.spacing(new VBox(), 2);
    private List<AcpJson.PlanEntry> entries = List.of();
    private boolean busy;
    /** The user opened (true) or closed (false) it; null: it follows the turn. */
    private @Nullable Boolean userOpen;

    AdePlanCard() {
        getStyleClass().add("ade-plan");
        UiZoom.spacing(this, 4);
        chevron.getStyleClass().add("agent-tool-chevron");
        title.getStyleClass().add("ade-plan-title");
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);
        progress.getStyleClass().add("ade-plan-progress");
        UiZoom.prefWidth(progress, 120);
        head.getChildren().addAll(chevron, title, progress);
        head.getStyleClass().add("ade-plan-head");
        head.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(head, 6);
        head.setAction(() -> {
            userOpen = !open();
            refresh();
        });
        rows.getStyleClass().add("ade-plan-rows");
        getChildren().addAll(head, rows);
        refresh();
    }

    /** Shows {@code plan} (empty: none), a full replacement of the one before. */
    void setPlan(List<AcpJson.PlanEntry> plan) {
        if (plan.isEmpty() || entries.isEmpty()) {
            userOpen = null; // a new plan follows the turn again
        }
        entries = List.copyOf(plan);
        rows.getChildren().clear();
        for (AcpJson.PlanEntry e : ListCap.head(entries, AgentPanel.MAX_PLAN_ENTRIES)) {
            String status = e.status() == null || e.status().isEmpty() ? "pending" : e.status();
            Label row = new Label(AgentPanel.glyphFor(status) + " " + e.content());
            row.getStyleClass().addAll("ade-plan-row", "plan-entry-" + status);
            row.setWrapText(true);
            rows.getChildren().add(row);
        }
        Label more = ListCap.label(entries.size(), AgentPanel.MAX_PLAN_ENTRIES, "plan-entry-more");
        if (more != null) {
            rows.getChildren().add(more);
        }
        refresh();
    }

    void setBusy(boolean on) {
        busy = on;
        refresh();
    }

    /** Tasks done. */
    int done() {
        return (int)
                entries.stream().filter(e -> "completed".equals(e.status())).count();
    }

    /** Whether its rows show. */
    boolean open() {
        if (userOpen != null) {
            return userOpen;
        }
        return busy && done() < entries.size();
    }

    /** The head's text (tests). */
    String titleText() {
        return title.getText();
    }

    private void refresh() {
        boolean show = !entries.isEmpty();
        setManaged(show);
        setVisible(show);
        int total = entries.size();
        int done = done();
        title.setText(tr("ade.plan.title", done, total));
        progress.setProgress(total == 0 ? 0 : (double) done / total);
        boolean open = open();
        chevron.setText(open ? "▾" : "▸");
        head.setAccessibleText(title.getText());
        rows.setManaged(open);
        rows.setVisible(open);
        pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("done"), total > 0 && done == total);
    }
}
