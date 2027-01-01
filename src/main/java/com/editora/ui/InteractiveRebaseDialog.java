package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import com.editora.command.TextInputKeymap;
import com.editora.editor.UiZoom;
import com.editora.git.GitFormat;
import com.editora.git.RebasePlan;
import com.editora.git.RebasePlan.Action;
import com.editora.git.RebasePlan.Commit;
import com.editora.git.RebasePlan.Step;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The body of the Interactive Rebase form: the commits oldest first, each with what becomes of it. The keys {@code p},
 * {@code r}, {@code s}, {@code f} and {@code d} (or the action box) set the selected row's action, {@code Alt+Up} and
 * {@code Alt+Down} (or the arrow buttons) move it. The box below edits a reworded commit's message, and on a squashed
 * commit or the one it goes into, the message the two get together. {@link #steps} is the plan as it stands; {@link
 * #runnable} says whether it can run.
 */
final class InteractiveRebaseDialog {

    /** One row: a commit, its action, and the message a reword gives it. */
    static final class Row {
        final Commit commit;
        Action action = Action.PICK;
        final StringProperty message;
        /** The message the user wrote for this commit with others squashed into it; null: theirs put together. */
        @Nullable
        String combined;
        /** The commits squashed into it when {@link #combined} was written: one squashed later adds its message. */
        Set<Commit> inCombined = Set.of();

        Row(Commit commit) {
            this.commit = commit;
            this.message = new SimpleStringProperty(commit.message());
        }
    }

    private final List<Commit> original;
    final ObservableList<Row> rows = FXCollections.observableArrayList();
    final ListView<Row> list = new ListView<>(rows);
    final ComboBox<Action> action = new ComboBox<>(FXCollections.observableArrayList(Action.values()));
    final TextArea message = new TextArea();
    private final Label problem = new Label();
    /** Above the list when some of the commits are already pushed (empty, and not shown, otherwise). */
    final Label pushedWarning = new Label();

    private final BooleanProperty runnable = new SimpleBooleanProperty(true);
    private final VBox body;

    InteractiveRebaseDialog(List<Commit> commits) {
        this(commits, 0);
    }

    /**
     * The form for {@code commits}, of which the first {@code pushed} are already on the branch's upstream: the form
     * says so above the list, as rewriting them needs a force-push and rewrites what others may have.
     */
    InteractiveRebaseDialog(List<Commit> commits, int pushed) {
        this.original = List.copyOf(commits);
        commits.forEach(c -> rows.add(new Row(c)));
        list.setCellFactory(v -> new ListCell<>() {
            private final Label act = new Label();
            private final Label hash = new Label();
            private final Label subject = new Label();
            private final HBox line = UiZoom.spacing(new HBox(act, hash, subject), 12);

            {
                UiZoom.minWidth(act, 96); // the actions' names line up in a column, whatever their length
                hash.getStyleClass().add("rebase-hash");
                line.setAlignment(Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(@Nullable Row row, boolean empty) {
                super.updateItem(row, empty);
                setText(null);
                getStyleClass().remove("danger");
                if (empty || row == null) {
                    setGraphic(null);
                    setAccessibleText(null);
                    return;
                }
                act.setText(actionName(row.action));
                hash.setText(GitFormat.shortHash(row.commit.hash()));
                subject.setText(subjectOf(row));
                // The row is three labels in a graphic, which a screen reader does not read as the row's name.
                setAccessibleText(act.getText() + " " + hash.getText() + " " + subject.getText());
                if (row.action == Action.DROP) {
                    getStyleClass().add("danger"); // a dropped commit reads red, as destructive rows do
                }
                setGraphic(line);
            }
        });
        // every row in view, up to ten; a longer plan scrolls
        list.setPrefHeight(UiZoom.px(Math.min(10, Math.max(3, commits.size())) * 36.0 + 4));
        list.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        // The right-click menu: the actions and the moves the keys give, for the row under the pointer.
        ContextMenu menu = new ContextMenu();
        for (Action a : Action.values()) {
            MenuItem item = new MenuItem(actionName(a));
            item.setOnAction(e -> set(a));
            if (a == Action.DROP) {
                item.getStyleClass().add("danger");
            }
            menu.getItems().add(item);
        }
        MenuItem moveUp = new MenuItem(tr("dialog.rebase.moveUp"));
        moveUp.setOnAction(e -> move(-1));
        MenuItem moveDown = new MenuItem(tr("dialog.rebase.moveDown"));
        moveDown.setOnAction(e -> move(1));
        menu.getItems().addAll(new SeparatorMenuItem(), moveUp, moveDown);
        list.setContextMenu(menu);
        action.setConverter(new StringConverter<>() {
            @Override
            public String toString(@Nullable Action a) {
                return a == null ? "" : actionName(a);
            }

            @Override
            public Action fromString(String s) {
                return Action.PICK;
            }
        });
        action.setOnAction(e -> {
            if (action.getValue() != null) {
                set(action.getValue());
            }
        });
        message.setPrefRowCount(4);
        message.setWrapText(true);
        message.textProperty().addListener((obs, was, now) -> {
            Row row = list.getSelectionModel().getSelectedItem();
            if (row == null || !edits(row) || now.equals(messageOf(row))) {
                return;
            }
            Row kept = squashTarget(row);
            if (kept == null) {
                row.message.set(now);
            } else {
                kept.combined = now;
                kept.inCombined = Set.copyOf(squashedInto(kept));
            }
            list.refresh();
            check();
        });
        TextInputKeymap.installShared(message);
        list.getSelectionModel().selectedItemProperty().addListener((obs, was, now) -> showSelected());
        Button up = new Button("↑");
        Button down = new Button("↓");
        up.setOnAction(e -> move(-1));
        down.setOnAction(e -> move(1));
        up.setAccessibleText(tr("dialog.rebase.moveUp"));
        down.setAccessibleText(tr("dialog.rebase.moveDown"));
        HBox controls = UiZoom.spacing(new HBox(new Label(tr("dialog.rebase.action")), action, up, down), 6);
        controls.setAlignment(Pos.CENTER_LEFT);
        Label hint = new Label(tr("dialog.rebase.hint"));
        hint.setWrapText(true);
        problem.getStyleClass().add("rebase-problem");
        problem.setWrapText(true);
        VBox.setVgrow(list, Priority.ALWAYS);
        body = UiZoom.spacing(
                new VBox(hint, list, controls, new Label(tr("dialog.rebase.message")), message, problem), 6);
        if (pushed > 0) {
            pushedWarning.setText(tr("dialog.rebase.pushed", pushed));
            pushedWarning.getStyleClass().add("rebase-pushed-warning");
            pushedWarning.setWrapText(true);
            body.getChildren().add(1, pushedWarning);
        }
        UiZoom.prefWidth(body, 640);
        body.getStyleClass().add("rebase-dialog");
        list.getSelectionModel().select(0);
        showSelected();
        check();
    }

    VBox body() {
        return body;
    }

    BooleanProperty runnable() {
        return runnable;
    }

    /**
     * The plan as it stands: each row's commit and action, a reword with the message written for it, and the last
     * commit squashed into another with the message written for them together, when one was.
     */
    List<Step> steps() {
        List<Step> steps = new ArrayList<>();
        for (Row r : rows) {
            String written = r.action == Action.REWORD ? r.message.get() : null;
            if (r.action == Action.SQUASH) {
                Row kept = squashTarget(r);
                if (kept != null
                        && kept.combined != null
                        && r.commit.equals(squashedInto(kept).getLast())) {
                    written = combinedMessage(kept);
                }
            }
            steps.add(new Step(r.commit, r.action, written));
        }
        return steps;
    }

    /** The commit kept whose message {@code row} shares, its own or the one it is squashed into; null with no squash. */
    private @Nullable Row squashTarget(Row row) {
        if (row.action == Action.DROP || row.action == Action.FIXUP) {
            return null;
        }
        for (int i = rows.indexOf(row); i >= 0; i--) {
            Row r = rows.get(i);
            if (r.action == Action.PICK || r.action == Action.REWORD) {
                return squashedInto(r).isEmpty() ? null : r;
            }
        }
        return null;
    }

    /** The commits squashed into {@code kept}, in order. */
    private List<Commit> squashedInto(Row kept) {
        List<Commit> out = new ArrayList<>();
        for (Row r : rows.subList(rows.indexOf(kept) + 1, rows.size())) {
            if (r.action == Action.PICK || r.action == Action.REWORD) {
                break;
            }
            if (r.action == Action.SQUASH) {
                out.add(r.commit);
            }
        }
        return out;
    }

    /** What {@code kept} and the commits squashed into it get: what was written, else their messages one by one. */
    private String combinedMessage(Row kept) {
        String start = kept.combined;
        if (start == null) {
            start = kept.action == Action.REWORD ? kept.message.get() : kept.commit.message();
        }
        StringBuilder all = new StringBuilder(start);
        for (Commit c : squashedInto(kept)) {
            if ((kept.combined == null || !kept.inCombined.contains(c))
                    && !c.message().isBlank()) {
                all.append("\n\n").append(c.message().strip());
            }
        }
        return all.toString();
    }

    /** Whether the box edits {@code row}'s message: a reword's, or one shared with a squashed commit. */
    private boolean edits(Row row) {
        return row.action == Action.REWORD || squashTarget(row) != null;
    }

    /** The message the box shows for {@code row}. */
    private String messageOf(Row row) {
        Row kept = squashTarget(row);
        if (kept != null) {
            return combinedMessage(kept);
        }
        return row.action == Action.REWORD ? row.message.get() : row.commit.message();
    }

    /** The subject {@code row}'s commit will have; a commit that goes into another keeps its own in the list. */
    private String subjectOf(Row row) {
        boolean written = row.action == Action.REWORD || (row.action == Action.PICK && row.combined != null);
        return written && edits(row) ? firstLine(messageOf(row)) : row.commit.subject();
    }

    /** Whether the plan leaves the branch as it is. */
    boolean changesNothing() {
        return RebasePlan.changesNothing(steps(), original);
    }

    private void onKey(KeyEvent e) {
        if (e.isAltDown() && (e.getCode() == KeyCode.UP || e.getCode() == KeyCode.DOWN)) {
            move(e.getCode() == KeyCode.UP ? -1 : 1);
            e.consume();
            return;
        }
        if (e.isShortcutDown() || e.isAltDown() || e.isControlDown()) {
            return;
        }
        if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) {
            set(Action.DROP);
            e.consume();
            return;
        }
        String text = e.getText();
        Action a = text == null || text.length() != 1 ? null : Action.forKey(text.charAt(0));
        if (a != null) {
            set(a);
            e.consume();
        }
    }

    /** Sets the selected row's action. */
    void set(Action a) {
        Row row = list.getSelectionModel().getSelectedItem();
        if (row == null || row.action == a) {
            return;
        }
        row.action = a;
        list.refresh();
        showSelected();
        check();
    }

    /** Moves the selected row {@code by} places (-1 up, 1 down), keeping it selected. */
    void move(int by) {
        int i = list.getSelectionModel().getSelectedIndex();
        int j = i + by;
        if (i < 0 || j < 0 || j >= rows.size()) {
            return;
        }
        Row row = rows.remove(i);
        rows.add(j, row);
        list.getSelectionModel().clearAndSelect(j);
        list.scrollTo(j);
        showSelected(); // what it is squashed into may be another commit now
        check();
    }

    private void showSelected() {
        Row row = list.getSelectionModel().getSelectedItem();
        action.setValue(row == null ? null : row.action);
        message.setDisable(row == null || !edits(row));
        message.setText(row == null ? "" : messageOf(row));
    }

    private void check() {
        String key = RebasePlan.problem(steps());
        problem.setText(key == null ? "" : tr("status.git.rebasePlan." + key));
        runnable.set(key == null);
    }

    static String actionName(Action a) {
        return tr("dialog.rebase.action." + a.name().toLowerCase(java.util.Locale.ROOT));
    }

    private static String firstLine(String s) {
        int nl = s.indexOf('\n');
        return (nl < 0 ? s : s.substring(0, nl)).strip();
    }
}
