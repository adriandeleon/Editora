package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.browser.PageLog;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Preview pane's console strip (docs/ade-browser.md, B4): the errors and failed requests of the page the chat's
 * tab shows now, folded under the page by default, with their count on its header and on the pane's stripe button
 * ({@link #count}), so the user sees what the agent's {@code browser_console} and {@code browser_network} will read.
 *
 * <p>It follows one tab's {@link PageLog}. The log tells it of each change on the browser's thread; it asks the FX
 * thread for at most one refresh at a time, so a page that throws a thousand errors a second costs a refresh per FX
 * turn, not a thousand. Folded, a refresh counts and lists nothing. Clear empties the strip and the count until the
 * page's next problem; the agent's readings are not touched. FX thread unless a method says otherwise.
 */
final class AdePreviewConsole {

    /** The command that opens the selected error's source in the IDE. */
    static final String OPEN_SOURCE = "ade.preview.console.openSource";

    /** The command that copies the selected rows. */
    static final String COPY = "ade.preview.console.copy";

    /** The most lines the list shows: the newest. */
    static final int LINES = 200;

    private final Consumer<Runnable> fx;
    private final VBox root = new VBox();
    private final ToggleButton toggle = new ToggleButton();
    private final Label summary = new Label();
    private final Button clear = new Button();
    private final ListView<Line> list = new ListView<>();
    private final ReadOnlyIntegerWrapper count = new ReadOnlyIntegerWrapper(0);

    /** A row of the list: an error or a failed request, and how a screen reader says it. */
    record Line(String text, String spoken, boolean request, String where) {
        Line(String text, String spoken, boolean request) {
            this(text, spoken, request, "");
        }
    }

    /** What opens a line's source in the IDE ({@link #openSource}); null: nothing does. */
    private @Nullable Consumer<Line> sourceOpener;

    private @Nullable PageLog log;
    private @Nullable Runnable stop;

    /** Whether a refresh was asked of the FX thread and has not run yet. Any thread. */
    private final AtomicBoolean queued = new AtomicBoolean();

    /** Bumped on each {@link #follow}: a queued refresh of an earlier log does nothing. */
    private long generation;

    AdePreviewConsole(Consumer<Runnable> fx) {
        this.fx = fx;
        toggle.setText(tr("ade.previewPane.console"));
        toggle.setGraphic(Icons.problems());
        ControlNames.tip(toggle, tr("ade.previewPane.console.tip"));
        toggle.getStyleClass().addAll("flat", "small", "ade-preview-console-toggle");
        toggle.selectedProperty().addListener((o, was, now) -> unfold(now));
        summary.getStyleClass().addAll("ade-placeholder", "ade-preview-console-summary");
        summary.setMinWidth(0);
        summary.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(summary, Priority.ALWAYS);
        clear.setText(tr("ade.previewPane.console.clear"));
        ControlNames.tip(clear, tr("ade.previewPane.console.clear.tip"));
        clear.getStyleClass().addAll("flat", "small", "ade-preview-console-clear");
        clear.setOnAction(e -> clear());
        HBox header = UiZoom.spacing(new HBox(toggle, summary, clear), 6);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("ade-preview-console-header");

        list.setAccessibleText(tr("ade.previewPane.console.list"));
        list.setPlaceholder(new Label(tr("ade.previewPane.console.empty")));
        list.getStyleClass().add("ade-preview-console-list");
        list.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(@Nullable Line item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("ade-preview-console-error", "ade-preview-console-failed-request");
                if (empty || item == null) {
                    setText(null);
                    setAccessibleText(null);
                    setTooltip(null);
                    return;
                }
                setText(item.text());
                setAccessibleText(item.spoken());
                getStyleClass()
                        .add(item.request() ? "ade-preview-console-failed-request" : "ade-preview-console-error");
            }
        });
        // A row's menu: Copy, the command Preview: Copy Console Lines, which the keymap's Copy chord also runs here.
        list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        RowMenus.install(
                list,
                () -> !list.getSelectionModel().getSelectedItems().isEmpty(),
                RowMenus.row(COPY, "edit.copy", Icons.copy(), this::copySelected),
                ListRowCommands.enabledWhen(
                        RowMenus.row(OPEN_SOURCE, Icons.open(), this::openSource),
                        () -> selectedSource() != null,
                        "row.unavailable.noConsoleSource"));
        RowMenus.onCopyKey(list, this::copySelected);
        // Enter or a double-click on an error opens where it was thrown, as a stack line opens in a terminal.
        list.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER && !e.isShortcutDown() && openSource()) {
                e.consume();
            }
        });
        list.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSource();
            }
        });
        UiZoom.prefSize(list, -1, 140);
        list.setMinHeight(0);
        list.setVisible(false);
        list.setManaged(false);

        root.getChildren().addAll(header, list);
        root.getStyleClass().add("ade-preview-console");
        root.setAccessibleRole(AccessibleRole.PARENT);
        root.setAccessibleText(tr("ade.previewPane.console"));
        UiZoom.spacing(root, 4);
        refresh();
    }

    /** What the pane lays out under the page. */
    Region view() {
        return root;
    }

    /** The current page's errors and failed requests, as the strip counts them: the stripe button's badge. */
    ReadOnlyIntegerProperty count() {
        return count.getReadOnlyProperty();
    }

    /** Follows {@code next} (null: no tab, so no strip): it stops hearing the log it followed. */
    void follow(@Nullable PageLog next) {
        if (next == log) {
            return;
        }
        Runnable was = stop;
        stop = null;
        if (was != null) {
            was.run();
        }
        log = next;
        long g = ++generation;
        if (next != null) {
            stop = next.onChange(() -> changed(g));
        }
        refresh();
    }

    /** The log changed: one refresh is queued on the FX thread unless one is already. Any thread. */
    private void changed(long g) {
        if (queued.compareAndSet(false, true)) {
            fx.accept(() -> {
                queued.set(false);
                if (g == generation) {
                    refresh();
                }
            });
        }
    }

    /** Reads the log again: the count and the summary, and the list when it is unfolded. */
    void refresh() {
        PageLog l = log;
        boolean on = l != null;
        root.setVisible(on);
        root.setManaged(on);
        if (l == null) {
            count.set(0);
            list.getItems().clear();
            return;
        }
        PageLog.View view = l.view();
        count.set(view.count());
        summary.setText(tr(
                "ade.previewPane.console.summary",
                view.errors().size(),
                view.failed().size()));
        clear.setDisable(view.count() == 0);
        if (toggle.isSelected()) {
            list.getItems().setAll(lines(view));
        }
    }

    /** {@code view}'s rows, oldest first, the newest {@link #LINES} of them. Pure. */
    static List<Line> lines(PageLog.View view) {
        List<Line> out = new ArrayList<>();
        List<PageLog.Message> errors = view.errors();
        List<PageLog.Request> failed = view.failed();
        int e = 0;
        int r = 0;
        while (e < errors.size() || r < failed.size()) { // by time, the two lists merged
            boolean takeError = r >= failed.size()
                    || (e < errors.size()
                            && errors.get(e).time() <= failed.get(r).time());
            if (takeError) {
                PageLog.Message m = errors.get(e++);
                String where = m.where().isEmpty() ? "" : "  " + shortWhere(m.where());
                String text = oneLine(m.text()) + where;
                out.add(new Line(text, tr("ade.previewPane.console.error", text), false, m.where()));
            } else {
                PageLog.Request q = failed.get(r++);
                String text = q.method() + " " + outcome(q) + " " + oneLine(q.url());
                out.add(new Line(text, tr("ade.previewPane.console.request", text), true));
            }
        }
        return out.size() > LINES ? List.copyOf(out.subList(out.size() - LINES, out.size())) : out;
    }

    /** A failed request's outcome: its status, or why it failed. */
    private static String outcome(PageLog.Request q) {
        String failure = q.failure();
        if (failure != null) {
            return failure;
        }
        return q.statusText().isBlank() ? String.valueOf(q.status()) : q.status() + " " + q.statusText();
    }

    /** {@code url:line:column} with the address cut to its last path segment, as a console shows it. */
    static String shortWhere(String where) {
        int query = where.indexOf('?');
        String path = query < 0 ? where : where.substring(0, query);
        int slash = path.lastIndexOf('/');
        return slash >= 0 && slash < path.length() - 1 ? where.substring(slash + 1) : where;
    }

    private static String oneLine(String s) {
        return s.replace('\n', ' ').replace('\r', ' ');
    }

    private void unfold(boolean open) {
        list.setVisible(open);
        list.setManaged(open);
        if (open) {
            refresh();
        } else {
            list.getItems().clear(); // folded, it keeps no rows
        }
    }

    /**
     * Copy: the selected rows' text, one per line, on the clipboard; false, and nothing copied, when no row is
     * selected.
     */
    boolean copySelected() {
        List<String> texts = new ArrayList<>();
        for (Line l : list.getSelectionModel().getSelectedItems()) {
            texts.add(l.text());
        }
        return RowMenus.copy(String.join("\n", texts));
    }

    /** Sets what opens a line's source in the IDE: the pane, which knows the chat's folder. */
    void setSourceOpener(@Nullable Consumer<Line> opener) {
        sourceOpener = opener;
    }

    /** The selected row when it is an error with a place in the page's code; else null. */
    private @Nullable Line selectedSource() {
        Line l = list.getSelectionModel().getSelectedItem();
        return l != null && !l.request() && !l.where().isEmpty() && sourceOpener != null ? l : null;
    }

    /**
     * Open Source in IDE: the selected error's file of the chat's folder, at its line ({@link AdePreviewSources});
     * false, and nothing done, when the row has no place in the page's code.
     */
    boolean openSource() {
        Line l = selectedSource();
        Consumer<Line> opener = sourceOpener;
        if (l == null || opener == null) {
            return false;
        }
        opener.accept(l);
        return true;
    }

    /** Clear: the strip starts again from now. */
    void clear() {
        PageLog l = log;
        if (l != null) {
            l.clear();
        }
        refresh();
    }

    /** Folds or unfolds the strip (the command and the toggle). */
    void toggle() {
        toggle.setSelected(!toggle.isSelected());
    }

    /** Lets go of the log: the pane closed. */
    void dispose() {
        follow(null);
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    boolean unfolded() {
        return toggle.isSelected();
    }

    List<Line> rows() {
        return List.copyOf(list.getItems());
    }

    String summaryText() {
        return summary.getText();
    }

    ToggleButton toggleButton() {
        return toggle;
    }

    ListView<Line> listView() {
        return list;
    }

    Button clearButton() {
        return clear;
    }
}
