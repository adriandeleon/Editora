package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.perf.OffFx;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Clean Up Worktrees… (G15 of docs/ade-ccd-gaps-2026-12-11.md; docs/ade-worktrees.md, "Cleaning up"): a list of every
 * agent worktree Editora made, across projects, with its session, state, branch, last change, what it holds and its
 * size, and a tick for each one to remove. Those whose session is archived or gone and that hold nothing to lose are
 * ticked when the list opens; one that holds work is never ticked for you and says what would go; one whose session is
 * pinned or running, or that an IDE window holds, cannot be ticked, and its tooltip says why. The list is read off the
 * FX thread: the worktrees first, then each one's git state, then each one's size, every row filled in as its answer
 * arrives; closing the dialog stops the reading. Remove goes through {@link AdeWorktreeFlow#removeEach}, one worktree
 * at a time with a progress line; Cancel then stops after the one under way. The footer says the total size. FX
 * thread.
 */
final class AdeWorktreeCleanupDialog {

    /** Where the listing and measuring run, off the FX thread. */
    static final String SITE = "AdeWorktreeCleanup.read";

    /** What the dialog needs of the window. FX thread. */
    interface Host {
        /** Every session record of the catalog, archived ones too. */
        List<SessionRecord> records();

        /** The roots of the IDE's local projects: their repositories' worktrees are listed too. */
        List<Path> roots();

        /** The ids of the chats whose agent runs in a window. */
        Set<String> live();

        /** A session's record as a removal left it (no worktree folder, its snapshot ref). */
        void changed(SessionRecord now);

        /** The echo area. */
        AdeWindow.Echo echo();

        /** The window the dialog belongs to. */
        @Nullable
        Window window();
    }

    /** One worktree's row: found, then read, then measured; ticked or not; removed or why not. */
    static final class Row {
        final AdeWorktreeCleanup.Found found;
        final AdeWorktreeCleanup.Session session;
        final BooleanProperty ticked = new SimpleBooleanProperty();

        AdeWorktreeCleanup.@Nullable Read read;
        /** Bytes, -1 while not measured. */
        long size = -1;

        AdeWorktreeCleanup.@Nullable Blocked blocked;
        /** What happened when it was removed, or why it was not; "" before. */
        String outcome = "";

        Row(AdeWorktreeCleanup.Found found, AdeWorktreeCleanup.Session session) {
            this.found = found;
            this.session = session;
        }

        /** Whether it may be ticked: read, and nothing stops it. */
        boolean tickable() {
            return read != null && blocked == null;
        }

        /** Whether removing it loses work its snapshot keeps (uncommitted files, commits only it has, …). */
        boolean holdsWork() {
            AdeWorktreeCleanup.Read r = read;
            return r != null && !r.state().gone() && !r.state().clean();
        }

        /** The session column: its title, or "no session". */
        String sessionText() {
            SessionRecord r = found.record();
            if (r == null) {
                return tr("ade.cleanup.noSession");
            }
            return r.title().isBlank() ? tr("ade.session.untitled") : r.title();
        }

        String branchText() {
            String b = found.branch();
            return b == null ? tr("ade.cleanup.detached") : b;
        }

        /** What goes with it, or "nothing to lose"; "…" while not read. */
        String holdsText() {
            AdeWorktreeCleanup.Read r = read;
            if (r == null) {
                return "…";
            }
            String go = AdeWorktreeCleanup.wouldGo(r.state());
            return go.isEmpty() ? tr("ade.cleanup.nothingToLose") : go;
        }
    }

    private final Host host;
    private final AdeWorktreeFlow flow;
    private final ObservableList<Row> rows = FXCollections.observableArrayList();
    private final TableView<Row> table = new TableView<>(rows);
    private final Label footer = new Label();
    private final Label progress = new Label();
    private final VBox content;
    /** Set when the dialog closes: the reading in the background stops at its next file or worktree. */
    final AtomicBoolean cancelled = new AtomicBoolean();
    /** Whether the listing (worktrees and states) is done; sizes may still come. */
    private boolean listed;

    private boolean removing;
    /** Cancel was pressed during a removal: it stops after the worktree under way. */
    private boolean stopAsked;
    /** How many went, once a removal finished; -1 before. */
    private int removedCount = -1;
    /** Runs once a removal has finished: the dialog closes. */
    Runnable onFinished = () -> {};
    /** The action button's text and whether it can act change with the ticks: it hears them. */
    Runnable onTicks = () -> {};

    /** Builds the list and starts reading it. */
    AdeWorktreeCleanupDialog(Host host, AdeWorktreeFlow flow) {
        this.host = host;
        this.flow = flow;
        Label intro = new Label(tr("ade.cleanup.intro"));
        intro.setWrapText(true);
        intro.getStyleClass().add("ade-cleanup-intro");
        table.getStyleClass().add("ade-cleanup-table");
        table.setAccessibleText(tr("ade.cleanup.table"));
        table.setPlaceholder(new Label(tr("ade.cleanup.reading")));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns()
                .setAll(List.of(
                        tickColumn(),
                        column("ade.cleanup.col.session", Row::sessionText, 180),
                        column("ade.cleanup.col.state", r -> r.session.label(), 90),
                        column("ade.cleanup.col.branch", Row::branchText, 150),
                        column("ade.cleanup.col.lastChange", AdeWorktreeCleanupDialog::lastChange, 110),
                        column("ade.cleanup.col.size", r -> AdeWorktreeCleanup.bytes(r.size), 80),
                        column("ade.cleanup.col.holds", Row::holdsText, 220)));
        table.setRowFactory(t -> new TableRow<>() {
            @Override
            protected void updateItem(@Nullable Row item, boolean empty) {
                super.updateItem(item, empty);
                setAccessibleText(empty || item == null ? null : said(item));
                AdeWorktreeCleanup.Blocked b = item == null ? null : item.blocked;
                ControlNames.tip(this, empty || b == null ? null : b.reason());
            }
        });
        // Space ticks the selected row, as a check box does (KBD: every tick has a key).
        table.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.SPACE) {
                Row r = table.getSelectionModel().getSelectedItem();
                if (r != null) {
                    setTicked(r, !r.ticked.get());
                }
                e.consume();
            }
        });
        UiZoom.prefSize(table, 940, 360);
        VBox.setVgrow(table, Priority.ALWAYS);
        footer.getStyleClass().add("ade-cleanup-footer");
        footer.setAccessibleRole(AccessibleRole.TEXT);
        progress.getStyleClass().add("ade-cleanup-progress");
        progress.setWrapText(true);
        content = UiZoom.spacing(new VBox(intro, table, footer, progress), 8);
        content.setAlignment(Pos.TOP_LEFT);
        drawFooter();
        start();
    }

    private TableColumn<Row, Row> tickColumn() {
        TableColumn<Row, Row> c = new TableColumn<>("");
        c.setText("");
        c.setGraphic(null);
        c.setSortable(false);
        c.setReorderable(false);
        c.setPrefWidth(UiZoom.px(36));
        c.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyObjectWrapper<>(cell.getValue()));
        c.setCellFactory(col -> new TableCell<>() {
            private final CheckBox box = new CheckBox();
            private @Nullable Row bound;

            {
                box.setOnAction(e -> {
                    Row r = bound;
                    if (r != null) {
                        setTicked(r, box.isSelected());
                    }
                });
            }

            @Override
            protected void updateItem(@Nullable Row item, boolean empty) {
                super.updateItem(item, empty);
                Row was = bound;
                if (was != null) {
                    box.selectedProperty().unbindBidirectional(was.ticked);
                }
                bound = empty ? null : item;
                if (item == null || empty) {
                    setGraphic(null);
                    return;
                }
                box.setSelected(item.ticked.get());
                box.setDisable(!item.tickable() || removing);
                box.setAccessibleText(tr("ade.cleanup.tick", item.sessionText(), item.branchText()));
                AdeWorktreeCleanup.Blocked b = item.blocked;
                ControlNames.tip(box, b == null ? null : b.reason());
                setGraphic(box);
            }
        });
        return c;
    }

    private static TableColumn<Row, String> column(
            String key, java.util.function.Function<Row, String> text, double width) {
        TableColumn<Row, String> c = new TableColumn<>(tr(key));
        c.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(text.apply(cell.getValue())));
        c.setPrefWidth(UiZoom.px(width));
        return c;
    }

    private static String lastChange(Row r) {
        AdeWorktreeCleanup.Read read = r.read;
        if (read == null) {
            return "…";
        }
        return read.lastChange() <= 0
                ? ""
                : AgentCoordinator.relativeTimeLabel(read.lastChange() / 1000, System.currentTimeMillis() / 1000);
    }

    /** What a row says to a screen reader: each column's words, and whether it is ticked or why it cannot be. */
    static String said(Row r) {
        String s = tr(
                "ade.cleanup.rowSaid",
                r.sessionText(),
                r.session.label(),
                r.branchText(),
                AdeWorktreeCleanup.bytes(r.size),
                r.holdsText());
        AdeWorktreeCleanup.Blocked b = r.blocked;
        if (b != null) {
            return s + ", " + b.reason();
        }
        return r.ticked.get() ? s + ", " + tr("ade.cleanup.ticked") : s;
    }

    /** Lists the worktrees, then reads each one's git state, then each one's size, off the FX thread. */
    private void start() {
        List<SessionRecord> records = host.records();
        List<Path> roots = host.roots();
        AdeWorktrees.Git git = flow.git;
        OffFx.start(SITE, () -> {
            List<AdeWorktreeCleanup.Found> found;
            try {
                found = AdeWorktreeCleanup.find(git, records, roots, cancelled::get);
            } catch (RuntimeException e) {
                found = List.of();
            }
            List<AdeWorktreeCleanup.Found> all = found;
            OffFx.onFx(() -> listed(all));
            for (AdeWorktreeCleanup.Found f : all) {
                if (cancelled.get()) {
                    return;
                }
                AdeWorktreeCleanup.Read read = AdeWorktreeCleanup.read(git, f);
                OffFx.onFx(() -> read(f, read));
            }
            OffFx.onFx(() -> {
                listed = true;
                drawFooter();
            });
            for (AdeWorktreeCleanup.Found f : all) {
                if (cancelled.get()) {
                    return;
                }
                long size = AdeWorktreeCleanup.size(f.top(), cancelled::get);
                OffFx.onFx(() -> measured(f, size));
            }
        });
    }

    private void listed(List<AdeWorktreeCleanup.Found> found) {
        Set<String> live = host.live();
        List<Row> made = new ArrayList<>();
        for (AdeWorktreeCleanup.Found f : found) {
            Row r = new Row(f, AdeWorktreeCleanup.sessionOf(f.record(), live));
            r.blocked = AdeWorktreeCleanup.blocked(f, live, flow.uses, flow.busy());
            made.add(r);
        }
        rows.setAll(made);
        if (made.isEmpty()) {
            table.setPlaceholder(new Label(tr("ade.cleanup.none")));
        }
        drawFooter();
    }

    private void read(AdeWorktreeCleanup.Found f, AdeWorktreeCleanup.Read read) {
        Row r = rowOf(f);
        if (r == null) {
            return;
        }
        r.read = read;
        r.ticked.set(AdeWorktreeCleanup.preselected(f, read, r.blocked));
        table.refresh();
        drawFooter();
    }

    private void measured(AdeWorktreeCleanup.Found f, long size) {
        Row r = rowOf(f);
        if (r != null) {
            r.size = size;
            table.refresh();
            drawFooter();
        }
    }

    private @Nullable Row rowOf(AdeWorktreeCleanup.Found f) {
        for (Row r : rows) {
            if (r.found.equals(f)) {
                return r;
            }
        }
        return null;
    }

    /** Ticks or unticks {@code r}, when it may be ticked and no removal runs. */
    void setTicked(Row r, boolean on) {
        if (removing || (on && !r.tickable())) {
            table.refresh();
            return;
        }
        r.ticked.set(on);
        table.refresh();
        drawFooter();
    }

    /** The rows ticked now. */
    List<Row> ticked() {
        return rows.stream().filter(r -> r.ticked.get()).toList();
    }

    /** The footer: how many worktrees and their total size, the ticked ones' too, and whether sizes still come. */
    private void drawFooter() {
        long total = 0;
        long tickedBytes = 0;
        boolean pending = false;
        for (Row r : rows) {
            if (r.size < 0) {
                pending = true;
            } else {
                total += r.size;
                if (r.ticked.get()) {
                    tickedBytes += r.size;
                }
            }
        }
        String text = tr("ade.cleanup.total", rows.size(), AdeWorktreeCleanup.bytes(total));
        int n = ticked().size();
        if (n > 0) {
            text = text + " · " + tr("ade.cleanup.tickedTotal", n, AdeWorktreeCleanup.bytes(tickedBytes));
        }
        if (!listed || pending) {
            text = text + " · " + tr("ade.cleanup.measuring");
        }
        footer.setText(text);
        onTicks.run();
    }

    /** The footer's words (tests). */
    String footerText() {
        return footer.getText();
    }

    /** The progress line's words (tests). */
    String progressText() {
        return progress.getText();
    }

    /** The rows (tests). */
    List<Row> rows() {
        return List.copyOf(rows);
    }

    /** The dialog's content. */
    VBox content() {
        return content;
    }

    /** The table (tests). */
    TableView<Row> table() {
        return table;
    }

    /** Whether a removal runs now. */
    boolean removing() {
        return removing;
    }

    /** How many worktrees the last removal took; -1 before one finished. */
    int removedCount() {
        return removedCount;
    }

    /**
     * Remove: asks first when a ticked worktree holds work (naming each and what goes, the red button not the
     * default), then removes the ticked ones one by one. False when nothing started (nothing ticked, or No).
     */
    boolean remove() {
        List<Row> picked = ticked();
        if (picked.isEmpty() || removing) {
            return false;
        }
        List<Row> work = picked.stream().filter(Row::holdsWork).toList();
        if (!work.isEmpty() && !Confirm.ask(host.window(), workQuestion(work))) {
            return false;
        }
        removing = true;
        stopAsked = false;
        table.refresh();
        List<AdeWorktreeCleanup.Found> found = picked.stream().map(r -> r.found).toList();
        flow.removeEach(found, host::live, () -> stopAsked, new AdeWorktreeFlow.Progress() {
            @Override
            public void removing(int index, int count, AdeWorktreeCleanup.Found f) {
                progress.setText(tr(
                        stopAsked ? "ade.cleanup.stopping" : "ade.cleanup.removing",
                        index + 1,
                        count,
                        f.branch() == null ? f.top().toString() : f.branch()));
            }

            @Override
            public void removed(AdeWorktreeFlow.Cleaned c) {
                Row r = rowOf(c.found());
                if (c.error() != null) {
                    host.echo().error(c.error());
                    if (r != null) {
                        r.outcome = c.error();
                        r.ticked.set(false);
                    }
                } else {
                    if (c.found().record() != null) {
                        host.changed(c.record());
                    }
                    if (!c.said().isEmpty()) {
                        host.echo().say(c.said());
                    }
                    if (r != null) {
                        rows.remove(r);
                    }
                }
                drawFooter();
            }

            @Override
            public void finished(int gone, boolean stopped) {
                removing = false;
                removedCount = gone;
                String said = tr(stopped ? "ade.cleanup.stopped" : "ade.cleanup.done", gone, picked.size());
                progress.setText(said);
                host.echo().say(said);
                table.refresh();
                drawFooter();
                onFinished.run();
            }
        });
        return true;
    }

    /**
     * Cancel: during a removal, stops after the worktree under way and says so (false: the dialog stays open until
     * then); otherwise stops the reading (true: the dialog may close).
     */
    boolean cancel() {
        if (removing) {
            stopAsked = true;
            progress.setText(tr("ade.cleanup.stopAsked"));
            return false;
        }
        cancelled.set(true);
        return true;
    }

    /** The question before removing ticked worktrees that hold work: each one, and what would go. Pure. */
    static Confirm.Question workQuestion(List<Row> work) {
        StringBuilder names = new StringBuilder();
        for (Row r : work) {
            names.append("\n• ")
                    .append(r.sessionText())
                    .append(" (")
                    .append(r.branchText())
                    .append(") — ")
                    .append(r.holdsText());
        }
        return new Confirm.Question(
                tr("ade.cleanup.title"),
                null,
                tr("ade.cleanup.work.message", work.size()) + "\n" + names,
                tr("ade.cleanup.work.action"));
    }

    /** Shows Clean Up Worktrees… for {@code host}'s window. FX thread. */
    static AdeWorktreeCleanupDialog show(Host host, AdeWorktreeFlow flow) {
        AdeWorktreeCleanupDialog list = new AdeWorktreeCleanupDialog(host, flow);
        Dialog<ButtonType> dialog = dialogFor(list);
        Dialogs.show(dialog, result -> list.cancel()); // closed: the reading in the background stops
        return list;
    }

    /**
     * The dialog around {@code list}, not shown: Remove (its count on it, enabled while something is ticked) keeps it
     * open while the worktrees go; Cancel, the default, stops the reading, or during a removal stops after the one under
     * way and keeps it open until then. FX thread.
     */
    static Dialog<ButtonType> dialogFor(AdeWorktreeCleanupDialog list) {
        Host host = list.host;
        Dialog<ButtonType> dialog = Dialogs.styled(new Dialog<>());
        Window owner = host.window();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle(tr("ade.cleanup.title"));
        dialog.setResizable(true);
        ButtonType remove = new ButtonType(tr("ade.cleanup.remove"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = Dialogs.cancel();
        dialog.getDialogPane().getButtonTypes().addAll(remove, cancel);
        dialog.getDialogPane().setContent(list.content());
        Button act = (Button) dialog.getDialogPane().lookupButton(remove);
        Dialogs.defaultTo(dialog, cancel); // CONF-02: Cancel is the default
        Supplier<String> label = () -> {
            int n = list.ticked().size();
            return n == 0 ? tr("ade.cleanup.remove") : tr("ade.cleanup.removeCount", n);
        };
        list.onTicks = () -> {
            act.setText(label.get());
            act.setDisable(list.ticked().isEmpty() || list.removing());
        };
        list.onTicks.run();
        act.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume(); // the dialog stays open while the worktrees go
            if (list.remove()) {
                act.setDisable(true);
            }
        });
        dialog.getDialogPane().lookupButton(cancel).addEventFilter(ActionEvent.ACTION, e -> {
            if (!list.cancel()) {
                e.consume();
            }
        });
        dialog.setOnCloseRequest(e -> {
            if (!list.cancel()) {
                e.consume(); // the window's close button during a removal: stops after the one under way
            }
        });
        list.onFinished = dialog::close;
        return dialog;
    }
}
