package com.editora.ui;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableCell;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.activity.ActivitySnapshot;
import com.editora.activity.ActivityText;
import com.editora.activity.JvmStats;
import com.editora.activity.UiLag;
import com.editora.editor.RowReasons;
import com.editora.editor.TabContent;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Activity tab: what Editora is running and what it costs — its own JVM, the processes it started, the
 * background work of every window, and the time each plugin takes. A header of figures over one tree table;
 * rows keep their tree items across refreshes, so what is expanded and selected stays put while the numbers
 * change.
 *
 * <p>Its actions act on the selected row (Stop, Restart, Cancel, Copy Command Line) or on the whole view (Copy
 * Report). Each is also a command ({@link PanelCommands#ACTIVITY}), so the keyboard and the palette reach it.
 * The buttons are never disabled — a focused button that is disabled loses the keyboard focus — and say in the
 * status line why they did nothing.
 */
final class ActivityPane extends BorderPane implements TabContent {

    /** What the buttons and rows do, implemented by {@link ActivityCoordinator}. */
    interface Actions {
        void stop(ActivityRows.Row row);

        void restart(ActivityRows.Row row);

        void cancel(ActivityRows.Row row);

        void copyReport(String report);

        void copyCommandLine(ActivityRows.Row row);

        /** Says in the status line that the selected row does not offer {@code what}. */
        void notOffered(String messageKey);
    }

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Actions actions;
    private final TreeTableView<ActivityRows.Row> table = new TreeTableView<>();
    private final TreeItem<ActivityRows.Row> root = new TreeItem<>(ActivityRows.Row.group("root", ""));
    /** Every row's tree item by key, kept across refreshes. */
    private final Map<String, TreeItem<ActivityRows.Row>> items = new HashMap<>();
    /** Groups the user collapsed; every other group starts and stays open. */
    private final Set<String> collapsedGroups = new HashSet<>();

    private final FlowPane figures = new FlowPane();
    private final Label heap = figure();
    private final Label memory = figure();
    private final Label cpu = figure();
    private final Label gc = figure();
    private final Label threads = figure();
    private final Label buffers = figure();
    private final Label uiThread = figure();
    private final Label updated = new Label();

    private final Button stop = new Button(tr("activity.action.stop"));
    private final Button restart = new Button(tr("activity.action.restart"));
    private final Button cancel = new Button(tr("activity.action.cancel"));
    private final Button copyReport = new Button(tr("activity.action.copyReport"));

    private @Nullable ActivitySnapshot last;
    private List<ActivityRows.Node> lastGroups = List.of();

    ActivityPane(Actions actions) {
        this.actions = actions;
        getStyleClass().add("activity-pane");
        setTop(header());
        setCenter(table());
        showFigures(null, null);
    }

    // --- TabContent ---

    @Override
    public Node node() {
        return this;
    }

    @Override
    public String title() {
        return tr("activity.tab");
    }

    @Override
    public Node icon() {
        return Icons.metrics();
    }

    /** Scales the tab's text to the editor text zoom, as Welcome and Doctor do. */
    void setFontScale(double zoom) {
        setStyle("-fx-font-size: " + Math.max(0.5, zoom) + "em;");
    }

    // --- layout ---

    private Node header() {
        Label title = new Label(tr("activity.title"));
        title.getStyleClass().add("activity-title");
        Label caption = new Label(tr("activity.caption"));
        caption.getStyleClass().add("activity-caption");
        caption.setWrapText(true);

        figures.getStyleClass().add("activity-figures");
        figures.getChildren().addAll(heap, memory, cpu, gc, threads, buffers, uiThread);
        UiZoom.follow(figures, () -> {
            figures.setHgap(UiZoom.px(18));
            figures.setVgap(UiZoom.px(4));
        });

        stop.setOnAction(e -> withSelected(ActivityRows.Row::stoppable, actions::stop, "activity.notOffered.stop"));
        restart.setOnAction(
                e -> withSelected(ActivityRows.Row::restartable, actions::restart, "activity.notOffered.restart"));
        cancel.setOnAction(
                e -> withSelected(ActivityRows.Row::cancellable, actions::cancel, "activity.notOffered.cancel"));
        copyReport.setGraphic(Icons.copy());
        copyReport.setOnAction(e -> actions.copyReport(report()));
        for (Button b : List.of(stop, restart, cancel, copyReport)) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        FocusCommands.press(this, "activity.stopSelected", stop);
        FocusCommands.press(this, "activity.restartSelected", restart);
        FocusCommands.press(this, "activity.cancelSelected", cancel);
        FocusCommands.press(this, "activity.copyReport", copyReport);

        updated.getStyleClass().add("activity-updated");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(stop, restart, cancel, spacer, updated, copyReport);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("activity-bar");
        UiZoom.follow(bar, () -> bar.setSpacing(UiZoom.px(8)));

        VBox header = new VBox(title, caption, figures, bar);
        header.getStyleClass().add("activity-header");
        UiZoom.follow(header, () -> {
            header.setSpacing(UiZoom.px(6));
            header.setPadding(UiZoom.insets(16, 16, 10, 16));
        });
        return header;
    }

    private Node table() {
        table.getStyleClass().add("activity-table");
        table.setRoot(root);
        table.setShowRoot(false);
        table.setColumnResizePolicy(TreeTableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label(tr("activity.sampling")));
        table.setAccessibleText(tr("activity.title"));
        table.getColumns()
                .setAll(List.of(
                        column(tr("activity.column.name"), ActivityRows.Row::name, 220),
                        column(tr("activity.column.details"), ActivityRows.Row::details, 260),
                        column(tr("activity.column.pid"), ActivityRows.Row::pid, 70),
                        column(tr("activity.column.cpu"), ActivityRows.Row::cpu, 70),
                        column(tr("activity.column.memory"), ActivityRows.Row::memory, 90),
                        column(tr("activity.column.time"), ActivityRows.Row::time, 90)));
        // The pointer's menu and the Menu key's (Shift+F10): the selected row's actions, opened under that row from
        // the keyboard. The same rows answer the activity.* commands while the keyboard is in the table.
        table.setOnContextMenuRequested(event -> {
            List<MenuItem> rows = rowMenu();
            if (rows != null) {
                ContextMenu menu = new ContextMenu(rows.toArray(MenuItem[]::new));
                Point2D at = RowContextMenu.menuPoint(table, event);
                menu.show(table, at.getX(), at.getY());
            }
            event.consume();
        });
        FocusCommands.menu(table, this::rowMenu);
        return table;
    }

    private TreeTableColumn<ActivityRows.Row, String> column(
            String title, Function<ActivityRows.Row, String> value, double width) {
        TreeTableColumn<ActivityRows.Row, String> c = new TreeTableColumn<>(title);
        c.setSortable(false); // the groups keep their order; each group is busiest first
        c.setCellFactory(col -> new ActivityCell());
        c.setCellValueFactory(cell -> {
            TreeItem<ActivityRows.Row> item = cell.getValue();
            ActivityRows.Row row = item == null ? null : item.getValue();
            return new ReadOnlyStringWrapper(row == null ? "" : value.apply(row));
        });
        UiZoom.follow(table, c, () -> c.setPrefWidth(UiZoom.px(width))); // keyed: one follower per column
        return c;
    }

    /**
     * A cell that a screen reader can always name: a blank one (a group row's other columns, a task's PID) reads as
     * its row's name rather than as nothing (NamedControlsSweepFxTest).
     */
    private static final class ActivityCell extends TreeTableCell<ActivityRows.Row, String> {
        @Override
        protected void updateItem(@Nullable String item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : item);
            if (empty || item != null && !item.isBlank()) {
                setAccessibleText(null);
                return;
            }
            ActivityRows.Row row = getTableRow() == null ? null : getTableRow().getItem();
            String column = getTableColumn() == null ? "" : getTableColumn().getText();
            setAccessibleText(row != null ? row.name() + ", " + column : column);
        }
    }

    private static Label figure() {
        Label l = new Label();
        l.getStyleClass().add("activity-figure");
        return l;
    }

    // --- content ---

    /** Shows a new sample with the windows' tasks and the plugins, and the UI thread's latest lag. */
    void show(ActivitySnapshot snapshot, List<ActivityRows.Node> groups, UiLag lag) {
        last = snapshot;
        lastGroups = groups;
        showFigures(snapshot, lag);
        ActivityRows.Row selected = selectedRow();
        List<TreeItem<ActivityRows.Row>> top = itemsFor(groups, new HashSet<>());
        if (!top.equals(root.getChildren())) {
            root.getChildren().setAll(top);
        }
        items.keySet().retainAll(liveKeys(groups));
        if (selected != null) {
            TreeItem<ActivityRows.Row> again = items.get(selected.key());
            if (again != null) {
                table.getSelectionModel().select(again);
            }
        }
        updated.setText(tr("activity.updated", LocalTime.now().format(CLOCK)));
    }

    private List<TreeItem<ActivityRows.Row>> itemsFor(List<ActivityRows.Node> nodes, Set<String> seen) {
        List<TreeItem<ActivityRows.Row>> out = new ArrayList<>(nodes.size());
        for (ActivityRows.Node n : nodes) {
            String key = n.row().key();
            if (!seen.add(key)) {
                continue; // a key twice in one sample (a racing pid): the first wins
            }
            TreeItem<ActivityRows.Row> item = items.get(key);
            if (item == null) {
                item = new TreeItem<>(n.row());
                boolean group = n.row().type() == ActivityRows.Type.GROUP;
                item.setExpanded(group && !collapsedGroups.contains(key));
                if (group) {
                    item.expandedProperty().addListener((o, was, now) -> {
                        if (now) {
                            collapsedGroups.remove(key);
                        } else {
                            collapsedGroups.add(key);
                        }
                    });
                }
                items.put(key, item);
            } else if (!item.getValue().equals(n.row())) {
                item.setValue(n.row());
            }
            List<TreeItem<ActivityRows.Row>> children = itemsFor(n.children(), seen);
            if (!children.equals(item.getChildren())) {
                item.getChildren().setAll(children);
            }
            out.add(item);
        }
        return out;
    }

    private static Set<String> liveKeys(List<ActivityRows.Node> nodes) {
        Set<String> keys = new HashSet<>();
        collectKeys(nodes, keys);
        return keys;
    }

    private static void collectKeys(List<ActivityRows.Node> nodes, Set<String> keys) {
        for (ActivityRows.Node n : nodes) {
            keys.add(n.row().key());
            collectKeys(n.children(), keys);
        }
    }

    private void showFigures(@Nullable ActivitySnapshot s, @Nullable UiLag lag) {
        if (s == null) {
            for (Label l : List.of(heap, memory, cpu, gc, threads, buffers, uiThread)) {
                l.setText("");
            }
            return;
        }
        JvmStats jvm = s.jvm();
        heap.setText(tr(
                "activity.figure.heap",
                ActivityText.bytes(jvm.heapUsed()),
                ActivityText.bytes(jvm.heapMax() < 0 ? jvm.heapCommitted() : jvm.heapMax())));
        memory.setText(tr(
                "activity.figure.memory", ActivityText.bytes(s.self().sample().rssBytes())));
        cpu.setText(tr("activity.figure.cpu", ActivityText.percent(s.self().cpuPercent())));
        gc.setText(tr("activity.figure.gc", ActivityText.millis((double) s.gcMillisLastMinute())));
        threads.setText(tr("activity.figure.threads", jvm.threads()));
        buffers.setText(tr("activity.figure.buffers", ActivityText.bytes(jvm.directBytes() + jvm.mappedBytes())));
        uiThread.setText(
                lag == null || lag.latestNanos() < 0
                        ? tr("activity.figure.uiThreadMeasuring")
                        : tr(
                                "activity.figure.uiThread",
                                ActivityText.millis(lag.latestNanos() / 1e6),
                                ActivityText.millis(lag.worstRecentNanos() / 1e6),
                                ActivityText.millis(lag.longestNanos() / 1e6)));
    }

    // --- actions ---

    private ActivityRows.@Nullable Row selectedRow() {
        TreeItem<ActivityRows.Row> item = table.getSelectionModel().getSelectedItem();
        return item == null ? null : item.getValue();
    }

    private void withSelected(
            java.util.function.Predicate<ActivityRows.Row> offered,
            java.util.function.Consumer<ActivityRows.Row> act,
            String notOfferedKey) {
        ActivityRows.Row row = selectedRow();
        if (row != null && offered.test(row)) {
            act.accept(row);
        } else {
            actions.notOffered(notOfferedKey);
        }
    }

    private @Nullable List<MenuItem> rowMenu() {
        ActivityRows.Row row = selectedRow();
        if (row == null || row.type() == ActivityRows.Type.GROUP) {
            return null;
        }
        MenuItem stopRow = FocusCommands.row(new MenuItem(tr("activity.action.stop")), "activity.stopSelected");
        stopRow.setOnAction(e -> actions.stop(row));
        RowReasons.when(stopRow, row.stoppable(), "activity.notOffered.stop");
        MenuItem restartRow =
                FocusCommands.row(new MenuItem(tr("activity.action.restart")), "activity.restartSelected");
        restartRow.setOnAction(e -> actions.restart(row));
        RowReasons.when(restartRow, row.restartable(), "activity.notOffered.restart");
        MenuItem cancelRow = FocusCommands.row(new MenuItem(tr("activity.action.cancel")), "activity.cancelSelected");
        cancelRow.setOnAction(e -> actions.cancel(row));
        RowReasons.when(cancelRow, row.cancellable(), "activity.notOffered.cancel");
        MenuItem copyLine =
                FocusCommands.row(new MenuItem(tr("activity.action.copyCommandLine")), "activity.copyCommandLine");
        copyLine.setOnAction(e -> actions.copyCommandLine(row));
        RowReasons.when(copyLine, !row.commandLine().isBlank(), "activity.notOffered.copyCommandLine");
        return List.of(stopRow, restartRow, cancelRow, new SeparatorMenuItem(), copyLine);
    }

    /** The whole view as text, for a bug report. */
    String report() {
        StringBuilder out = new StringBuilder(tr("activity.title")).append('\n');
        for (Label l : List.of(heap, memory, cpu, gc, threads, buffers, uiThread)) {
            if (!l.getText().isEmpty()) {
                out.append("  ").append(l.getText()).append('\n');
            }
        }
        for (ActivityRows.Node group : lastGroups) {
            out.append('\n').append(group.row().name()).append('\n');
            appendRows(out, group.children(), 1);
        }
        return out.toString();
    }

    private static void appendRows(StringBuilder out, List<ActivityRows.Node> nodes, int depth) {
        for (ActivityRows.Node n : nodes) {
            ActivityRows.Row r = n.row();
            out.append("  ".repeat(depth)).append(r.name());
            for (String part : List.of(r.details(), r.pid(), r.cpu(), r.memory(), r.time())) {
                if (!part.isBlank()) {
                    out.append(" | ").append(part);
                }
            }
            out.append('\n');
            appendRows(out, n.children(), depth + 1);
        }
    }

    // --- test seams ---

    TreeTableView<ActivityRows.Row> tableForTest() {
        return table;
    }

    @Nullable
    ActivitySnapshot lastForTest() {
        return last;
    }
}
