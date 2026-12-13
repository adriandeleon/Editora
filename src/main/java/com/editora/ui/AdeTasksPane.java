package com.editora.ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Plan pane's <b>Earlier task lists</b> (docs/ade-side-panes.md): the task lists the shown session's agent sent in
 * the turns before the current one, newest first, folded under the current task list. It was the Tasks pane, which
 * showed the same lists as the Plan pane with the words swapped; the two are one pane now (ADE UI/UX review
 * 2026-12-11, W19). One row per earlier turn that had a task list — the list as it last stood in that turn
 * ({@link TranscriptModel#plans()}) — says when it arrived and how far it got: finished, or stopped with tasks left,
 * and "N of M done".
 *
 * <p>It listens to nothing of its own: the Plan pane, which follows the session's transcript only while it is on
 * screen, reads the model's lists once when it attaches ({@link #read}) and passes on the events that change them
 * ({@link #apply}). A list is earlier once its session's next prompt is sent, so only a prompt or a clear redraws it,
 * once each. Hidden while there is none (V9). FX thread.
 */
final class AdeTasksPane {

    /** Tasks a row lists under its head line; the rest are counted. */
    static final int ROW_TASKS = 8;

    /** How far a turn's task list got. */
    enum State {
        WORKING,
        FINISHED,
        STOPPED
    }

    private final TitledPane fold = new TitledPane();
    private final ListView<TranscriptModel.PlanRun> list = new ListView<>();
    private @Nullable TranscriptModel model;

    AdeTasksPane() {
        list.getStyleClass().add("ade-tasks-list");
        list.setAccessibleText(tr("ade.tasksPane.list"));
        list.setCellFactory(v -> new Row(this, list));
        list.setPrefHeight(UiZoom.px(220));
        RowMenus.install(
                list,
                () -> list.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.COPY_TASK_LIST, "edit.copy", Icons.copy(), this::copySelected));
        RowMenus.onCopyKey(list, this::copySelected);
        fold.setContent(list);
        fold.setExpanded(false); // folded: the current task list is what the pane is about
        fold.setAnimated(false);
        fold.getStyleClass().add("ade-tasks-fold");
        fold.setMaxWidth(Double.MAX_VALUE);
        AdeFolderPane.shown(fold, false);
    }

    /** The fold: "Earlier task lists (N)" over the list. */
    Region view() {
        return fold;
    }

    /**
     * Shows the task lists {@code next} kept of the turns before its current one, in one list change (null: none).
     * After the model is attached, so its replay is not read event by event.
     */
    void read(@Nullable TranscriptModel next) {
        model = next;
        show(next == null ? List.of() : earlier(next.plans(), next.turn()));
    }

    /** An event of the model followed, passed on by the Plan pane (not during its replay). */
    void apply(TranscriptEvent event) {
        TranscriptModel followed = model;
        if (followed == null) {
            return;
        }
        switch (event) {
            // The prompt starts turn p.turn(): the list of the turn before it is earlier now.
            case TranscriptEvent.UserPrompt p -> show(earlier(followed.plans(), p.turn()));
            case TranscriptEvent.Cleared _ -> show(List.of());
            // A full model drops its oldest list for the current turn's new one: the fold drops it too. Rare.
            case TranscriptEvent.Plan _
            when list.getItems().size() >= TranscriptModel.MAX_PLANS ->
                show(earlier(followed.plans(), followed.turn()));
            default -> {}
        }
    }

    /** The lists of the turns before {@code turn}, newest first, at most {@link TranscriptModel#MAX_PLANS}. Pure. */
    static List<TranscriptModel.PlanRun> earlier(List<TranscriptModel.PlanRun> oldestFirst, int turn) {
        List<TranscriptModel.PlanRun> out = new ArrayList<>();
        for (int i = oldestFirst.size() - 1; i >= 0 && out.size() < TranscriptModel.MAX_PLANS; i--) {
            TranscriptModel.PlanRun run = oldestFirst.get(i);
            if (run.turn() < turn) {
                out.add(run);
            }
        }
        return out;
    }

    private void show(List<TranscriptModel.PlanRun> runs) {
        if (!runs.equals(list.getItems())) {
            list.getItems().setAll(runs); // one change
        }
        fold.setText(tr("ade.planPane.earlier", runs.size()));
        fold.setAccessibleText(fold.getText());
        AdeFolderPane.shown(fold, !runs.isEmpty());
    }

    /** Copies the selected task list: its head line over its tasks as a Markdown checklist. */
    boolean copySelected() {
        TranscriptModel.PlanRun selected = list.getSelectionModel().getSelectedItem();
        return selected != null && RowMenus.copy(head(selected) + "\n\n" + AdePlanPane.markdown(selected.entries()));
    }

    /** How far {@code run} got; {@code current}: it is the newest turn's and that turn still runs. Pure. */
    static State state(TranscriptModel.PlanRun run, boolean current) {
        if (run.done() == run.entries().size()) {
            return State.FINISHED;
        }
        return current ? State.WORKING : State.STOPPED;
    }

    /** The glyph for {@code state}: a shape of its own, so colour is never the only signal (ACC-05). Pure. */
    static String glyph(State state) {
        return switch (state) {
            case WORKING -> "◐";
            case FINISHED -> "☑";
            case STOPPED -> "◌";
        };
    }

    /**
     * When {@code at} was, as the locale writes it briefly: the time alone on {@code today}'s date, else the date and
     * time. Pure.
     */
    static String when(Instant at, LocalDate today, ZoneId zone, Locale locale) {
        var time = at.atZone(zone);
        DateTimeFormatter format = time.toLocalDate().equals(today)
                ? DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                : DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT);
        return format.withLocale(locale).format(time);
    }

    /** The head line of {@code run}'s row: when, how far, and "N of M done". An earlier list no longer runs. */
    String head(TranscriptModel.PlanRun run) {
        ZoneId zone = ZoneId.systemDefault();
        State state = state(run, false);
        return tr(
                "ade.tasksPane.head",
                when(run.arrived(), LocalDate.now(zone), zone, Locale.getDefault(Locale.Category.FORMAT)),
                tr("ade.tasksPane.state." + state.name().toLowerCase(Locale.ROOT)),
                run.done(),
                run.entries().size());
    }

    /** The rows shown, newest first (tests). */
    List<TranscriptModel.PlanRun> runs() {
        return List.copyOf(list.getItems());
    }

    ListView<TranscriptModel.PlanRun> list() {
        return list;
    }

    /** The fold over the list (tests). */
    TitledPane fold() {
        return fold;
    }

    /** One turn's task list: its head line, a progress bar, and its first tasks. */
    private static final class Row extends ListCell<TranscriptModel.PlanRun> {
        private final AdeTasksPane pane;
        private final Label head = new Label();
        private final ProgressBar progress = new ProgressBar(0);
        private final Label tasks = new Label();
        private final VBox box;

        Row(AdeTasksPane pane, ListView<TranscriptModel.PlanRun> list) {
            this.pane = pane;
            head.getStyleClass().add("ade-tasks-head");
            head.setWrapText(true);
            progress.getStyleClass().add("ade-plan-progress");
            progress.setMaxWidth(Double.MAX_VALUE);
            tasks.getStyleClass().add("ade-tasks-entries");
            tasks.setWrapText(true);
            box = UiZoom.spacing(new VBox(head, progress, tasks), 4);
            box.setAlignment(Pos.TOP_LEFT);
            prefWidthProperty().bind(list.widthProperty().subtract(UiZoom.px(20)));
            setMaxWidth(Region.USE_PREF_SIZE);
            setAccessibleRole(AccessibleRole.LIST_ITEM);
        }

        @Override
        protected void updateItem(TranscriptModel.@Nullable PlanRun run, boolean empty) {
            super.updateItem(run, empty);
            if (empty || run == null) {
                setGraphic(null);
                setText(null);
                setAccessibleText(null);
                return;
            }
            State state = state(run, false);
            String line = pane.head(run);
            head.setText(glyph(state) + " " + line);
            head.getStyleClass()
                    .setAll(
                            "label",
                            "ade-tasks-head",
                            "ade-tasks-" + state.name().toLowerCase(Locale.ROOT));
            int total = run.entries().size();
            progress.setProgress(total == 0 ? 0 : (double) run.done() / total);
            StringBuilder text = new StringBuilder();
            for (AcpJson.PlanEntry e : ListCap.head(run.entries(), ROW_TASKS)) {
                if (!text.isEmpty()) {
                    text.append('\n');
                }
                text.append(AgentPanel.glyphFor(AdePlanPane.status(e)))
                        .append(' ')
                        .append(e.content());
            }
            String more = ListCap.note(total, ROW_TASKS);
            if (more != null) {
                text.append('\n').append(more);
            }
            tasks.setText(text.toString());
            setText(null);
            setGraphic(box);
            setAccessibleText(line);
        }
    }
}
