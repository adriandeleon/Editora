package com.editora.ui;

import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Plan pane (docs/ade-side-panes.md): the shown chat's current plan, live. A head line says how far it is
 * ("2 of 5 done") over a progress bar; one row per task shows its status as a glyph of its own shape (☐ ◐ ☑) as well
 * as a colour, and its priority as a word when the agent sent one. A plan is its turn's, as in the transcript: a new
 * prompt empties the pane until the agent sends the next one.
 */
final class AdePlanPane implements AdePane, TranscriptView {

    private final VBox root;
    private final Label progressText = new Label();
    private final ProgressBar progress = new ProgressBar(0);
    private final HBox head;
    private final ListView<AcpJson.PlanEntry> list = new ListView<>();
    private final Label placeholder = new Label();
    private @Nullable TranscriptModel model;
    private List<AcpJson.PlanEntry> plan = List.of();
    /** While attaching: the replay's last plan, shown once at its end instead of per replayed event. */
    private boolean replaying;

    private List<AcpJson.PlanEntry> replayed = List.of();

    AdePlanPane() {
        progressText.getStyleClass().add("ade-plan-pane-progress");
        progressText.setMinWidth(Region.USE_PREF_SIZE);
        progress.getStyleClass().add("ade-plan-progress");
        progress.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(progress, Priority.ALWAYS);
        head = UiZoom.spacing(new HBox(progressText, progress), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("ade-plan-pane-head");
        placeholder.getStyleClass().add("ade-placeholder");
        placeholder.setWrapText(true);
        list.setPlaceholder(placeholder);
        list.getStyleClass().add("ade-plan-list");
        list.setAccessibleText(tr("ade.planPane.list"));
        list.setCellFactory(v -> new Row(list));
        RowMenus.install(
                list,
                () -> list.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.COPY_TASK, "edit.copy", Icons.copy(), this::copySelected),
                RowMenus.row(AdePanes.COPY_PLAN, Icons.copy(), this::copyAll));
        RowMenus.onCopyKey(list, this::copySelected);
        VBox.setVgrow(list, Priority.ALWAYS);
        root = UiZoom.spacing(UiZoom.padding(new VBox(head, list), 0, 12, 12, 12), 8);
        root.getStyleClass().add("ade-plan-pane");
        show(List.of());
    }

    @Override
    public Region view() {
        return root;
    }

    @Override
    public void follow(@Nullable TranscriptModel next) {
        TranscriptModel old = model;
        if (old == next) {
            return;
        }
        if (old != null) {
            old.detach(this);
        }
        model = next;
        replayed = List.of();
        if (next != null) {
            replaying = true;
            try {
                next.attach(this);
            } finally {
                replaying = false;
            }
        }
        show(replayed);
        replayed = List.of();
    }

    @Override
    public void focus() {
        list.requestFocus();
    }

    @Override
    public void apply(TranscriptEvent event) {
        List<AcpJson.PlanEntry> next;
        switch (event) {
            case TranscriptEvent.UserPrompt _ -> next = List.of(); // a plan is its turn's
            case TranscriptEvent.Plan p -> next = p.entries();
            default -> {
                return;
            }
        }
        if (replaying) {
            replayed = next;
        } else {
            show(next);
        }
    }

    private void show(List<AcpJson.PlanEntry> entries) {
        plan = entries;
        list.getItems().setAll(ListCap.head(entries, AgentPanel.MAX_PLAN_ENTRIES));
        int done = done(entries);
        int total = entries.size();
        progressText.setText(tr("ade.planPane.progress", done, total));
        progress.setProgress(total == 0 ? 0 : (double) done / total);
        progress.setAccessibleText(progressText.getText());
        head.setVisible(total > 0);
        head.setManaged(total > 0);
        placeholder.setText(tr(model == null ? "ade.pane.noSession" : "ade.planPane.empty"));
    }

    /** Copies the selected task, as a Markdown checklist line. */
    boolean copySelected() {
        AcpJson.PlanEntry selected = list.getSelectionModel().getSelectedItem();
        return selected != null && RowMenus.copy(markdown(List.of(selected)));
    }

    /** Copies the whole plan, as a Markdown checklist. */
    boolean copyAll() {
        return RowMenus.copy(markdown(plan));
    }

    /** {@code entries} as a Markdown checklist: "- [x] done", "- [ ] to do", priority in parentheses. Pure. */
    static String markdown(List<AcpJson.PlanEntry> entries) {
        StringBuilder out = new StringBuilder();
        for (AcpJson.PlanEntry e : entries) {
            String status = status(e);
            out.append("completed".equals(status) ? "- [x] " : "- [ ] ").append(e.content());
            String priority = priority(e);
            if ("in_progress".equals(status) || priority != null) {
                out.append(" (");
                if ("in_progress".equals(status)) {
                    out.append(tr("ade.plan.status.in_progress"));
                }
                if (priority != null) {
                    out.append("in_progress".equals(status) ? ", " : "").append(priority);
                }
                out.append(')');
            }
            out.append('\n');
        }
        return out.toString();
    }

    /** Tasks done in {@code entries}. Pure. */
    static int done(List<AcpJson.PlanEntry> entries) {
        int n = 0;
        for (AcpJson.PlanEntry e : entries) {
            if ("completed".equals(e.status())) {
                n++;
            }
        }
        return n;
    }

    /** The status a row shows: {@code pending} for none or one the pane does not know. Pure. */
    static String status(AcpJson.PlanEntry entry) {
        String s = entry.status();
        return "completed".equals(s) || "in_progress".equals(s) ? s : "pending";
    }

    /** The priority as a word ("High"), or null when the agent sent none. Pure. */
    static @Nullable String priority(AcpJson.PlanEntry entry) {
        String p = entry.priority().strip();
        return switch (p) {
            case "" -> null;
            case "high", "medium", "low" -> tr("ade.plan.priority." + p);
            default -> p;
        };
    }

    /** What a screen reader says for a row: its status in words, its task, and its priority. Pure. */
    static String spoken(AcpJson.PlanEntry entry) {
        String status = tr("ade.plan.status." + status(entry));
        String priority = priority(entry);
        return priority == null
                ? tr("ade.planPane.row", status, entry.content())
                : tr("ade.planPane.row.priority", status, entry.content(), priority);
    }

    /** The head line's text (tests). */
    String progressText() {
        return head.isVisible() ? progressText.getText() : "";
    }

    /** The plan shown (tests). */
    List<AcpJson.PlanEntry> plan() {
        return plan;
    }

    /** The text the empty pane shows (tests). */
    String placeholderText() {
        return placeholder.getText();
    }

    ListView<AcpJson.PlanEntry> list() {
        return list;
    }

    /** One task: its glyph, its text, and its priority. */
    private static final class Row extends ListCell<AcpJson.PlanEntry> {
        private final Label glyph = new Label();
        private final Label text = new Label();
        private final Label priority = new Label();
        private final HBox box;
        private String statusClass = "";

        Row(ListView<AcpJson.PlanEntry> list) {
            glyph.setMinWidth(Region.USE_PREF_SIZE);
            text.setWrapText(true);
            text.setMinWidth(0);
            text.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(text, Priority.ALWAYS);
            priority.getStyleClass().add("ade-plan-priority");
            priority.setMinWidth(Region.USE_PREF_SIZE);
            box = UiZoom.spacing(new HBox(glyph, text, priority), 6);
            box.setAlignment(Pos.TOP_LEFT);
            // A row is as wide as the list, so a long task wraps rather than scrolling sideways.
            prefWidthProperty().bind(list.widthProperty().subtract(UiZoom.px(20)));
            setMaxWidth(Region.USE_PREF_SIZE);
            setAccessibleRole(AccessibleRole.LIST_ITEM);
        }

        @Override
        protected void updateItem(AcpJson.@Nullable PlanEntry item, boolean empty) {
            super.updateItem(item, empty);
            getStyleClass().remove(statusClass);
            if (empty || item == null) {
                setGraphic(null);
                setText(null);
                setAccessibleText(null);
                return;
            }
            String status = status(item);
            statusClass = "plan-entry-" + status;
            getStyleClass().add(statusClass);
            glyph.setText(AgentPanel.glyphFor(status));
            glyph.getStyleClass().setAll("label", "ade-plan-glyph", statusClass);
            text.setText(item.content());
            text.getStyleClass().setAll("label", "ade-plan-text", statusClass);
            String word = priority(item);
            priority.setText(word == null ? "" : word);
            priority.setVisible(word != null);
            priority.setManaged(word != null);
            priority.getStyleClass()
                    .setAll(
                            "label",
                            "ade-plan-priority",
                            "ade-plan-priority-" + item.priority().strip());
            setText(null);
            setGraphic(box);
            setAccessibleText(spoken(item));
        }
    }
}
