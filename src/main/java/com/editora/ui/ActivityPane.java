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

import javafx.beans.property.ReadOnlyObjectWrapper;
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
import javafx.scene.control.TreeTableRow;
import javafx.scene.control.TreeTableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;

import com.editora.activity.ActivitySnapshot;
import com.editora.activity.ActivityText;
import com.editora.activity.JvmStats;
import com.editora.activity.UiLag;
import com.editora.editor.RowReasons;
import com.editora.editor.TabContent;
import com.editora.editor.UiZoom;
import com.editora.process.ProcessKind;
import com.editora.session.AttentionStats;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Activity tab: what Editora is running and what it costs — its own JVM, the processes it started, the
 * background work of every window, and the time each plugin takes. A row of figure cards (the last two minutes
 * drawn under CPU, memory and the UI thread's delay; the heap as a meter) over one tree table whose rows carry
 * their kind's icon and a bar behind CPU and Memory. Rows keep their tree items across refreshes, so what is
 * expanded and selected stays put while the numbers change.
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

    private final TilePane figures = new TilePane();
    private final ActivityGraphics.Sparkline cpuSpark = new ActivityGraphics.Sparkline();
    private final ActivityGraphics.Sparkline memorySpark = new ActivityGraphics.Sparkline();
    private final ActivityGraphics.Sparkline uiSpark = new ActivityGraphics.Sparkline();
    private final ActivityGraphics.Meter heapMeter = new ActivityGraphics.Meter();
    private final ActivityGraphics.Card cpu = new ActivityGraphics.Card(tr("activity.column.cpu"), cpuSpark);
    private final ActivityGraphics.Card memory = new ActivityGraphics.Card(tr("activity.column.memory"), memorySpark);
    private final ActivityGraphics.Card heap = new ActivityGraphics.Card(tr("activity.card.heap"), heapMeter);
    private final ActivityGraphics.Card uiThread = new ActivityGraphics.Card(tr("activity.card.uiThread"), uiSpark);
    private final ActivityGraphics.Card gc = new ActivityGraphics.Card(tr("activity.card.gc"), null);
    private final ActivityGraphics.Card threads = new ActivityGraphics.Card(tr("activity.card.threads"), null);
    private final ActivityGraphics.Card buffers = new ActivityGraphics.Card(tr("activity.card.buffers"), null);
    /** The Attention row (H12): this week's counts against last week's, local only; hidden while both are empty. */
    private final VBox attention = new VBox();

    private final TilePane attentionCards = new TilePane();
    private final Map<AttentionStats.Kind, ActivityGraphics.Card> attentionCard =
            new java.util.EnumMap<>(AttentionStats.Kind.class);
    private @Nullable AttentionStats attentionStats;
    private final ActivityHistory cpuHistory = new ActivityHistory();
    private final ActivityHistory memoryHistory = new ActivityHistory();
    private final ActivityHistory uiHistory = new ActivityHistory();
    /** The figures as the report and a screen reader word them ("Heap: 160 MB of 2.00 GB"), in card order. */
    private List<String> figureLines = List.of();

    private final Label updated = new Label();

    /** What a full CPU or Memory bar stands for, stepped so the bars move only when the numbers do. */
    private double cpuScale = MIN_CPU_SCALE;

    private double memoryScale = MIN_MEMORY_SCALE;
    private static final double MIN_CPU_SCALE = 100; // one core
    private static final double MIN_MEMORY_SCALE = 256.0 * 1024 * 1024;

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
        figures.getChildren().addAll(cpu, memory, heap, uiThread, gc, threads, buffers);
        figures.setPrefColumns(figures.getChildren().size());
        figures.setTileAlignment(Pos.TOP_LEFT);
        UiZoom.follow(figures, () -> {
            figures.setHgap(UiZoom.px(10));
            figures.setVgap(UiZoom.px(10));
        });

        stop.setGraphic(Icons.stopSquare());
        restart.setGraphic(Icons.refresh());
        cancel.setGraphic(Icons.closeSmall());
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
        Region live = new Region();
        live.getStyleClass().add("activity-live-dot");
        updated.setGraphic(live);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(stop, restart, cancel, spacer, updated, copyReport);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("activity-bar");
        UiZoom.follow(bar, () -> bar.setSpacing(UiZoom.px(8)));

        attentionRow();
        VBox header = new VBox(title, caption, figures, attention, bar);
        header.getStyleClass().add("activity-header");
        VBox.setMargin(figures, UiZoom.insets(8, 0, 6, 0));
        UiZoom.follow(header, () -> {
            header.setSpacing(UiZoom.px(6));
            header.setPadding(UiZoom.insets(16, 16, 10, 16));
            VBox.setMargin(figures, UiZoom.insets(8, 0, 6, 0));
        });
        return header;
    }

    /** Builds the Attention row: its heading, what it is, and one card per count. */
    private void attentionRow() {
        Label heading = new Label(tr("activity.attention.title"));
        heading.getStyleClass().add("activity-attention-title");
        Label about = new Label(tr("activity.attention.caption"));
        about.getStyleClass().add("activity-caption");
        about.setWrapText(true);
        attentionCards.getStyleClass().add("activity-figures");
        for (AttentionStats.Kind kind : AttentionStats.Kind.values()) {
            ActivityGraphics.Card card = new ActivityGraphics.Card(tr(attentionKey(kind)), null);
            card.getStyleClass().add("activity-attention-card");
            attentionCard.put(kind, card);
            attentionCards.getChildren().add(card);
        }
        attentionCards.setPrefColumns(attentionCards.getChildren().size());
        attentionCards.setTileAlignment(Pos.TOP_LEFT);
        UiZoom.follow(attentionCards, () -> {
            attentionCards.setHgap(UiZoom.px(10));
            attentionCards.setVgap(UiZoom.px(10));
        });
        attention.getChildren().addAll(heading, about, attentionCards);
        attention.getStyleClass().add("activity-attention");
        UiZoom.follow(attention, () -> attention.setSpacing(UiZoom.px(4)));
        attention.setVisible(false);
        attention.setManaged(false);
    }

    /** The message key of {@code kind}'s card title. */
    static String attentionKey(AttentionStats.Kind kind) {
        return switch (kind) {
            case ASKED -> "activity.attention.asked";
            case WAITED_MILLIS -> "activity.attention.waited";
            case STOPPED -> "activity.attention.stopped";
            case REWOUND -> "activity.attention.rewound";
            case NOT_VERIFIED -> "activity.attention.notVerified";
            case LOOKS_STUCK -> "activity.attention.looksStuck";
        };
    }

    /** Pure: {@code kind}'s count as its card shows it: a time for {@link AttentionStats.Kind#WAITED_MILLIS}. */
    static String attentionValue(AttentionStats.Kind kind, long n) {
        return kind == AttentionStats.Kind.WAITED_MILLIS ? ActivityText.elapsed(n) : Long.toString(n);
    }

    /** The Attention counts to show (H12), read on each sample; null hides the row. */
    void setAttention(@Nullable AttentionStats stats) {
        attentionStats = stats;
        showAttention();
    }

    /** Shows this week's counts over last week's, or hides the row while neither week counted anything. */
    private void showAttention() {
        AttentionStats stats = attentionStats;
        AttentionStats.Week now = stats == null ? AttentionStats.Week.NONE : stats.thisWeek();
        AttentionStats.Week before = stats == null ? AttentionStats.Week.NONE : stats.lastWeek();
        boolean any = !(now.isEmpty() && before.isEmpty());
        attention.setVisible(any);
        attention.setManaged(any);
        if (!any) {
            return;
        }
        for (AttentionStats.Kind kind : AttentionStats.Kind.values()) {
            String value = attentionValue(kind, now.get(kind));
            String last = attentionValue(kind, before.get(kind));
            ActivityGraphics.Card card = attentionCard.get(kind);
            if (card != null) {
                card.show(
                        value,
                        tr("activity.attention.lastWeek", last),
                        tr("activity.attention.spoken", tr(attentionKey(kind)), value, last),
                        ActivityGraphics.Level.OK);
            }
        }
    }

    /** The Attention row, for tests. */
    VBox attentionForTest() {
        return attention;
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
                        column(tr("activity.column.name"), ActivityRows.Row::name, 220, CellKind.NAME),
                        column(tr("activity.column.details"), ActivityRows.Row::details, 260, CellKind.TEXT),
                        column(tr("activity.column.pid"), ActivityRows.Row::pid, 70, CellKind.NUMBER),
                        column(tr("activity.column.cpu"), ActivityRows.Row::cpu, 90, CellKind.CPU),
                        column(tr("activity.column.memory"), ActivityRows.Row::memory, 100, CellKind.MEMORY),
                        column(tr("activity.column.time"), ActivityRows.Row::time, 90, CellKind.NUMBER)));
        // A group row reads as a section heading; every other row is a process, a task or a plugin.
        table.setRowFactory(t -> new TreeTableRow<>() {
            @Override
            protected void updateItem(ActivityRows.@Nullable Row item, boolean empty) {
                super.updateItem(item, empty);
                boolean group = !empty && item != null && item.type() == ActivityRows.Type.GROUP;
                getStyleClass().remove("activity-group-row");
                if (group) {
                    getStyleClass().add("activity-group-row");
                }
            }
        });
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

    /** What a column's cells show: the name with its kind's icon, text, a right-aligned number, or a usage bar. */
    private enum CellKind {
        NAME,
        TEXT,
        NUMBER,
        CPU,
        MEMORY
    }

    private TreeTableColumn<ActivityRows.Row, ActivityRows.Row> column(
            String title, Function<ActivityRows.Row, String> text, double width, CellKind kind) {
        TreeTableColumn<ActivityRows.Row, ActivityRows.Row> c = new TreeTableColumn<>(title);
        c.setSortable(false); // the groups keep their order; each group is busiest first
        c.setCellFactory(col -> new ActivityCell(text, kind));
        // The row itself, not its text: a bar's length needs the number behind the text.
        c.setCellValueFactory(cell -> {
            TreeItem<ActivityRows.Row> item = cell.getValue();
            return new ReadOnlyObjectWrapper<>(item == null ? null : item.getValue());
        });
        if (kind == CellKind.NUMBER || kind == CellKind.CPU || kind == CellKind.MEMORY) {
            c.getStyleClass().add("activity-number-column");
        }
        UiZoom.follow(table, c, () -> c.setPrefWidth(UiZoom.px(width))); // keyed: one follower per column
        return c;
    }

    /**
     * One cell. A cell that a screen reader can always name: a blank one (a group row's other columns, a task's PID)
     * reads as its row's name rather than as nothing (NamedControlsSweepFxTest), and a bar cell reads its number.
     */
    private final class ActivityCell extends TreeTableCell<ActivityRows.Row, ActivityRows.Row> {

        private final Function<ActivityRows.Row, String> text;
        private final CellKind kind;
        private ActivityGraphics.@Nullable UsageBar bar;
        /** What the icon now shown stands for, so a refresh that keeps the kind keeps the node. */
        private @Nullable Object iconFor;

        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            ActivityGraphics.UsageBar b = bar;
            if (b != null && getGraphic() == b) {
                // A Labeled gives its graphic only its preferred width; the bar spans the cell.
                double l = snappedLeftInset();
                double t = snappedTopInset();
                b.resizeRelocate(l, t, getWidth() - l - snappedRightInset(), getHeight() - t - snappedBottomInset());
            }
        }

        ActivityCell(Function<ActivityRows.Row, String> text, CellKind kind) {
            this.text = text;
            this.kind = kind;
            getStyleClass().add("activity-cell-" + kind.name().toLowerCase(java.util.Locale.ROOT));
        }

        @Override
        protected void updateItem(ActivityRows.@Nullable Row row, boolean empty) {
            super.updateItem(row, empty);
            if (empty || row == null) {
                setText(null);
                setGraphic(null);
                iconFor = null;
                setAccessibleText(null);
                return;
            }
            String value = text.apply(row);
            double share = switch (kind) {
                case CPU -> ActivityGraphics.share(row.cpuValue(), cpuScale);
                case MEMORY -> ActivityGraphics.share((double) row.memoryValue(), memoryScale);
                default -> -1;
            };
            if (share >= 0 && !value.isBlank()) {
                ActivityGraphics.UsageBar b = bar;
                if (b == null) {
                    b = new ActivityGraphics.UsageBar();
                    bar = b;
                }
                b.set(value, share);
                setText(null);
                setGraphic(b);
                setAccessibleText(value);
                return;
            }
            setText(value);
            if (kind == CellKind.NAME) {
                Object key = iconKey(row);
                if (key != iconFor || getGraphic() == null) {
                    setGraphic(key == ActivityRows.Type.GROUP ? null : icon(row));
                    iconFor = key;
                }
            } else {
                setGraphic(null);
            }
            if (!value.isBlank()) {
                setAccessibleText(null);
                return;
            }
            String column = getTableColumn() == null ? "" : getTableColumn().getText();
            setAccessibleText(row.name() + ", " + column);
        }
    }

    /** What decides a row's icon: its kind for a started process, else its type. */
    private static Object iconKey(ActivityRows.Row row) {
        ProcessKind kind = row.kind();
        return kind != null ? kind : row.type();
    }

    /** The icon a row's name carries: Editora's mark, the kind of program, a task's clock, a plugin's piece. */
    static Node icon(ActivityRows.Row row) {
        ProcessKind kind = row.kind();
        if (kind != null) {
            return switch (kind) {
                case LANGUAGE_SERVER -> Icons.symbolGraph();
                case DEBUG_ADAPTER -> Icons.debug();
                case TERMINAL -> Icons.terminal();
                case RUN -> Icons.run();
                case BUILD -> Icons.tools();
                case AGENT -> Icons.agent();
                case WATCHER -> Icons.watch();
                case OTHER -> Icons.process();
            };
        }
        return switch (row.type()) {
            case SELF -> Icons.editora();
            case REMOTE -> Icons.remote();
            case TASK -> Icons.history();
            case PLUGIN -> Icons.plugin();
            case GROUP, TRACKED, PROCESS -> Icons.process();
        };
    }

    // --- content ---

    /** Shows a new sample with the windows' tasks and the plugins, and the UI thread's latest lag. */
    void show(ActivitySnapshot snapshot, List<ActivityRows.Node> groups, UiLag lag) {
        last = snapshot;
        lastGroups = groups;
        showFigures(snapshot, lag);
        showAttention();
        boolean rescaled = rescale(groups);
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
        if (rescaled) {
            table.refresh(); // the bars' lengths changed though the numbers may not have
        }
        updated.setText(tr("activity.updated", LocalTime.now().format(CLOCK)));
    }

    /** Sets what a full CPU and Memory bar stand for from the rows shown; true when either changed. */
    private boolean rescale(List<ActivityRows.Node> groups) {
        double[] peaks = new double[2];
        peaks(groups, peaks);
        double cpuNow = stepScale(peaks[0], MIN_CPU_SCALE);
        double memoryNow = stepScale(peaks[1], MIN_MEMORY_SCALE);
        boolean changed = cpuNow != cpuScale || memoryNow != memoryScale;
        cpuScale = cpuNow;
        memoryScale = memoryNow;
        return changed;
    }

    private static void peaks(List<ActivityRows.Node> nodes, double[] peaks) {
        for (ActivityRows.Node n : nodes) {
            peaks[0] = Math.max(peaks[0], n.row().cpuValue());
            peaks[1] = Math.max(peaks[1], (double) n.row().memoryValue());
            peaks(n.children(), peaks);
        }
    }

    /**
     * The smallest of {@code min}, twice it, four times it… that holds {@code peak}: bars rescale in steps, so a
     * figure that moves a little does not shrink every other bar with it.
     */
    static double stepScale(double peak, double min) {
        double scale = min;
        while (scale < peak && scale < Double.MAX_VALUE / 2) {
            scale *= 2;
        }
        return scale;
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
            for (ActivityGraphics.Card c : cards()) {
                c.show(ActivityText.UNKNOWN, "", "", ActivityGraphics.Level.OK);
            }
            figureLines = List.of();
            return;
        }
        JvmStats jvm = s.jvm();
        List<String> lines = new ArrayList<>(7);

        double cpuPercent = s.self().cpuPercent();
        cpuHistory.add(cpuPercent);
        cpuSpark.setValues(cpuHistory.values(), 10); // a quiet process draws low, not as a full box of noise
        String cpuLine = tr("activity.figure.cpu", ActivityText.percent(cpuPercent));
        cpu.show(ActivityText.percent(cpuPercent), tr("activity.card.history"), cpuLine, ActivityGraphics.Level.OK);
        lines.add(cpuLine);

        long rss = s.self().sample().rssBytes();
        memoryHistory.add((double) rss);
        memorySpark.setRange(memoryHistory.values(), 64.0 * 1024 * 1024); // a 64 MB swing fills the box
        String memoryLine = tr("activity.figure.memory", ActivityText.bytes(rss));
        memory.show(ActivityText.bytes(rss), tr("activity.card.history"), memoryLine, ActivityGraphics.Level.OK);
        lines.add(memoryLine);

        long heapLimit = jvm.heapMax() < 0 ? jvm.heapCommitted() : jvm.heapMax();
        heapMeter.setShare(ActivityGraphics.share((double) jvm.heapUsed(), (double) heapLimit));
        String heapLine = tr("activity.figure.heap", ActivityText.bytes(jvm.heapUsed()), ActivityText.bytes(heapLimit));
        heap.show(
                ActivityText.bytes(jvm.heapUsed()),
                tr("activity.card.heapOf", ActivityText.bytes(heapLimit)),
                heapLine,
                ActivityGraphics.heapLevel(jvm.heapUsed(), heapLimit));
        lines.add(heapLine);

        if (lag == null || lag.latestNanos() < 0) {
            String measuring = tr("activity.figure.uiThreadMeasuring");
            uiThread.show(ActivityText.UNKNOWN, tr("activity.sampling"), measuring, ActivityGraphics.Level.OK);
            lines.add(measuring);
        } else {
            uiHistory.add(lag.latestNanos() / 1e6);
            uiSpark.setValues(uiHistory.values(), 50); // 50 ms: below it the line stays near the floor
            String uiLine = tr(
                    "activity.figure.uiThread",
                    ActivityText.millis(lag.latestNanos() / 1e6),
                    ActivityText.millis(lag.worstRecentNanos() / 1e6),
                    ActivityText.millis(lag.longestNanos() / 1e6));
            uiThread.show(
                    ActivityText.millis(lag.latestNanos() / 1e6),
                    tr("activity.card.uiThreadSub", ActivityText.millis(lag.worstRecentNanos() / 1e6)),
                    uiLine,
                    ActivityGraphics.uiDelayLevel(lag.worstRecentNanos()));
            lines.add(uiLine);
        }

        String gcValue = ActivityText.millis((double) s.gcMillisLastMinute());
        String gcLine = tr("activity.figure.gc", gcValue);
        gc.show(gcValue, tr("activity.card.gcSub"), gcLine, ActivityGraphics.gcLevel(s.gcMillisLastMinute()));
        lines.add(gcLine);

        String threadsLine = tr("activity.figure.threads", jvm.threads());
        threads.show(Integer.toString(jvm.threads()), "", threadsLine, ActivityGraphics.Level.OK);
        lines.add(threadsLine);

        String buffersValue = ActivityText.bytes(jvm.directBytes() + jvm.mappedBytes());
        String buffersLine = tr("activity.figure.buffers", buffersValue);
        buffers.show(buffersValue, tr("activity.card.buffersSub"), buffersLine, ActivityGraphics.Level.OK);
        lines.add(buffersLine);

        figureLines = List.copyOf(lines);
    }

    private List<ActivityGraphics.Card> cards() {
        return List.of(cpu, memory, heap, uiThread, gc, threads, buffers);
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
        for (String line : figureLines) {
            out.append("  ").append(line).append('\n');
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

    List<ActivityGraphics.Card> cardsForTest() {
        return cards();
    }
}
