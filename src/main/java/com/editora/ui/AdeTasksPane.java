package com.editora.ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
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
 * The ADE's Tasks pane (docs/ade-side-panes.md): every task list the shown chat's agent has sent, newest first. One
 * row per turn that had a plan — the plan as it last stood in that turn ({@link TranscriptModel#plans()}) — says when
 * it arrived and how far it got: still working, finished, or stopped with tasks left, and "N of M done".
 */
final class AdeTasksPane implements AdePane, TranscriptView {

    /** Tasks a row lists under its head line; the rest are counted. */
    static final int ROW_TASKS = 8;

    /** How far a turn's task list got. */
    enum State {
        WORKING,
        FINISHED,
        STOPPED
    }

    private final VBox root;
    private final ListView<TranscriptModel.PlanRun> list = new ListView<>();
    private final Label placeholder = new Label();
    private @Nullable TranscriptModel model;

    /** Whether the chat shown is an unopened chat's preview (a record, no session). */
    private boolean previewing;

    private boolean replaying;
    private boolean busy;

    AdeTasksPane() {
        placeholder.getStyleClass().add("ade-placeholder");
        placeholder.setWrapText(true);
        list.setPlaceholder(placeholder);
        list.getStyleClass().add("ade-tasks-list");
        list.setAccessibleText(tr("ade.tasksPane.list"));
        list.setCellFactory(v -> new Row(this, list));
        RowMenus.install(
                list,
                () -> list.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.COPY_TASK_LIST, "edit.copy", Icons.copy(), this::copySelected));
        RowMenus.onCopyKey(list, this::copySelected);
        VBox.setVgrow(list, Priority.ALWAYS);
        root = UiZoom.padding(new VBox(list), 0, 12, 12, 12);
        root.getStyleClass().add("ade-tasks-pane");
        placeholder.setText(tr("ade.pane.noSession"));
    }

    @Override
    public Region view() {
        return root;
    }

    /**
     * An unopened chat's preview has no run to show (M6 Windows smoke W4): it says to open the session, not that none
     * is open while the chat shows (ADE review 2026-12-10, U14).
     */
    @Override
    public void followChat(@Nullable Context chat) {
        previewing = chat != null && chat.preview();
        follow(previewing || chat == null ? null : chat.transcript());
        if (model == null) {
            placeholder.setText(tr(emptyKey())); // follow does nothing when it already followed nothing
        }
    }

    /** The placeholder's key while no transcript is followed: a preview's, else no session's. */
    private String emptyKey() {
        return previewing ? "ade.pane.unopened" : "ade.pane.noSession";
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
        busy = false;
        if (next != null) {
            replaying = true; // what the model kept is read once, below, not event by event
            try {
                next.attach(this);
            } finally {
                replaying = false;
            }
            busy = next.busy();
            list.getItems().setAll(next.plans().reversed()); // one change, newest first
        } else {
            list.getItems().clear();
        }
        placeholder.setText(tr(next == null ? emptyKey() : "ade.tasksPane.empty"));
    }

    @Override
    public void focus() {
        list.requestFocus();
    }

    @Override
    public void apply(TranscriptEvent event) {
        TranscriptModel followed = model;
        if (replaying || followed == null) {
            return;
        }
        switch (event) {
            case TranscriptEvent.Plan _ -> {
                TranscriptModel.PlanRun last = followed.lastPlan();
                if (last != null) {
                    newest(last);
                }
            }
            case TranscriptEvent.Busy b -> {
                if (busy != b.busy()) {
                    busy = b.busy();
                    list.refresh(); // the newest row's state follows the turn
                }
            }
            case TranscriptEvent.Cleared _ -> list.getItems().clear();
            default -> {}
        }
    }

    /** Copies the selected task list: its head line over its tasks as a Markdown checklist. */
    boolean copySelected() {
        TranscriptModel.PlanRun selected = list.getSelectionModel().getSelectedItem();
        return selected != null && RowMenus.copy(head(selected) + "\n\n" + AdePlanPane.markdown(selected.entries()));
    }

    /** Puts {@code run} at the top: in place of its turn's row, or as a new one (the oldest past the bound drops). */
    private void newest(TranscriptModel.PlanRun run) {
        var items = list.getItems();
        if (!items.isEmpty() && items.get(0).turn() == run.turn()) {
            items.set(0, run);
            return;
        }
        items.add(0, run);
        if (items.size() > TranscriptModel.MAX_PLANS) {
            items.remove(TranscriptModel.MAX_PLANS, items.size());
        }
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

    /** The head line of {@code run}'s row: when, how far, and "N of M done". */
    String head(TranscriptModel.PlanRun run) {
        ZoneId zone = ZoneId.systemDefault();
        State state = state(run, current(run));
        return tr(
                "ade.tasksPane.head",
                when(run.arrived(), LocalDate.now(zone), zone, Locale.getDefault(Locale.Category.FORMAT)),
                tr("ade.tasksPane.state." + state.name().toLowerCase(Locale.ROOT)),
                run.done(),
                run.entries().size());
    }

    /** Whether {@code run} is the newest turn's and that turn still runs. */
    boolean current(TranscriptModel.PlanRun run) {
        TranscriptModel followed = model;
        if (!busy || followed == null) {
            return false;
        }
        TranscriptModel.PlanRun last = followed.lastPlan();
        return last != null && last.turn() == run.turn() && followed.turn() == run.turn();
    }

    /** The rows shown, newest first (tests). */
    List<TranscriptModel.PlanRun> runs() {
        return List.copyOf(list.getItems());
    }

    /** The text the empty pane shows (tests). */
    String placeholderText() {
        return placeholder.getText();
    }

    ListView<TranscriptModel.PlanRun> list() {
        return list;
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
            State state = state(run, pane.current(run));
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
