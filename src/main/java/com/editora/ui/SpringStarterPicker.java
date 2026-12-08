package com.editora.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.editora.build.SpringInitializr;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The starters part of New Spring Boot Project: a search, the starters the Boot version chosen offers grouped
 * under their categories (each with its description), and the picks as chips that remove them.
 *
 * <p>Keys: in the search, Enter picks or unpicks the highlighted match (the first after each search) and Down
 * goes into the list; in the list, Space or Enter picks, Up from the first starter goes back to the search. The
 * form's Create stays on Ctrl/Cmd+Enter and its button.
 */
final class SpringStarterPicker {

    /** A row of the list: a category's header ({@code starter} null) or a starter under it. */
    record Row(String group, SpringInitializr.@Nullable Starter starter) {
        boolean header() {
            return starter == null;
        }
    }

    final TextField search = new TextField();
    final ListView<Row> list = new ListView<>();
    final Set<String> chosen = new LinkedHashSet<>();
    /** The starters the build has already (Add Starters): shown ticked, and not picked again. */
    final Set<String> present = new LinkedHashSet<>();
    /** The picks, one removable chip each. */
    final FlowPane chips = new FlowPane();
    /** "No starters chosen." while there are none. */
    final Label none = new Label(tr("dialog.springInitializr.noStarters"));
    /** What a Boot version change dropped, until the next change. */
    final Label dropped = new Label();

    private final List<SpringInitializr.Starter> all;
    private String boot = "";
    /** Every starter given is listed, whatever its version range (Add Starters: Initializr chose them for the build). */
    private boolean anyVersion;
    /** Told when the picks change. */
    private Runnable onChange = () -> {};

    private List<String> shownChips = List.of();

    SpringStarterPicker(KeymapManager keymap, List<SpringInitializr.Starter> starters) {
        this.all = starters;
        TextInputKeymap.install(search, keymap);
        search.setPromptText(tr("dialog.springInitializr.search"));
        search.setAccessibleText(tr("dialog.springInitializr.search"));
        search.getProperties().put(OverlayInput.OWNS_ENTER, Boolean.TRUE);
        search.addEventFilter(KeyEvent.KEY_PRESSED, this::searchKey);
        search.textProperty().addListener((o, a, b) -> filter());

        list.setAccessibleText(tr("dialog.springInitializr.starters"));
        list.getProperties().put(OverlayInput.OWNS_ENTER, Boolean.TRUE);
        list.setPrefHeight(UiZoom.px(240));
        list.setCellFactory(v -> new StarterCell());
        list.addEventFilter(KeyEvent.KEY_PRESSED, this::listKey);
        // A category's header is never the highlighted row: the selection steps over it.
        list.getSelectionModel().selectedIndexProperty().addListener((o, was, now) -> {
            int i = now.intValue();
            if (i >= 0 && i < list.getItems().size() && list.getItems().get(i).header()) {
                int step = was.intValue() > i ? -1 : 1;
                int next = starterFrom(i + step, step);
                if (next < 0) {
                    next = starterFrom(i - step, -step);
                }
                int target = next;
                if (target >= 0) {
                    javafx.application.Platform.runLater(
                            () -> list.getSelectionModel().select(target));
                } else {
                    list.getSelectionModel().clearSelection();
                }
            }
        });

        UiZoom.follow(chips, () -> {
            chips.setHgap(UiZoom.px(6));
            chips.setVgap(UiZoom.px(6));
        });
        none.getStyleClass().add("settings-hint");
        dropped.getStyleClass().add("settings-hint");
        dropped.setWrapText(true);
        show(dropped, false);
    }

    /**
     * For Add Starters: every starter given is offered (Initializr already chose them for the build's Spring Boot),
     * and {@code inBuild} are shown as there already. {@code changed} is told when the picks change.
     */
    void forBuild(Set<String> inBuild, Runnable changed) {
        anyVersion = true;
        present.addAll(inBuild);
        onChange = changed;
        filter();
        refreshChosen();
    }

    /** The picker's nodes, under its title. */
    Node view() {
        Label title = new Label(tr("dialog.springInitializr.starters"));
        return UiZoom.spacing(new VBox(title, search, list, none, chips, dropped), 8);
    }

    /**
     * The Boot version chosen changed: a pick that does not work with it is dropped (it would fail the request),
     * and the form says which.
     */
    void bootChanged(String bootId, String bootName) {
        boot = bootId;
        List<String> gone = new ArrayList<>();
        for (SpringInitializr.Starter s : all) {
            if (chosen.contains(s.id()) && !s.worksWith(bootId)) {
                chosen.remove(s.id());
                gone.add(s.name());
            }
        }
        dropped.setText(gone.isEmpty() ? "" : tr("dialog.springInitializr.dropped", String.join(", ", gone), bootName));
        show(dropped, !gone.isEmpty());
        filter();
        refreshChosen();
    }

    /** Lists the starters for the Boot version that match the search, under their categories. */
    void filter() {
        List<SpringInitializr.Starter> works = new ArrayList<>();
        for (SpringInitializr.Starter s : all) {
            if (anyVersion || s.worksWith(boot)) {
                works.add(s);
            }
        }
        // Best match first (so Enter takes H2 Database for "h2", not OAuth2 Client), each category once: the
        // categories in the order of their best match, the starters in each in rank order.
        Map<String, List<SpringInitializr.Starter>> byGroup = new LinkedHashMap<>();
        for (SpringInitializr.Starter s : SpringInitializr.search(works, search.getText())) {
            byGroup.computeIfAbsent(s.group(), g -> new ArrayList<>()).add(s);
        }
        List<Row> rows = new ArrayList<>();
        byGroup.forEach((group, starters) -> {
            rows.add(new Row(group, null));
            starters.forEach(s -> rows.add(new Row(group, s)));
        });
        list.getItems().setAll(rows);
        int first = starterFrom(0, 1);
        if (first >= 0) {
            list.getSelectionModel().select(first);
            list.scrollTo(Math.max(0, first - 1)); // the category's header too
        } else {
            list.getSelectionModel().clearSelection();
        }
    }

    /** The starters listed, in order (headers left out). */
    List<SpringInitializr.Starter> listed() {
        List<SpringInitializr.Starter> out = new ArrayList<>();
        for (Row r : list.getItems()) {
            if (r.starter() != null) {
                out.add(r.starter());
            }
        }
        return out;
    }

    void toggle(String id) {
        if (present.contains(id)) {
            return; // in the build already
        }
        if (!chosen.remove(id)) {
            chosen.add(id);
        }
        list.refresh();
        refreshChosen();
    }

    /** Shows the picks as chips; rebuilt only when they changed. */
    void refreshChosen() {
        List<String> now = List.copyOf(chosen);
        onChange.run();
        show(none, now.isEmpty());
        show(chips, !now.isEmpty());
        if (now.equals(shownChips)) {
            return;
        }
        shownChips = now;
        chips.getChildren().clear();
        for (String id : now) {
            String name = nameOf(id);
            Button chip = new Button(name + "  ×");
            chip.getStyleClass().add("spring-starter-chip");
            chip.setAccessibleText(tr("dialog.springInitializr.remove", name));
            chip.setOnAction(e -> {
                int at = chips.getChildren().indexOf(chip);
                boolean hadFocus = chip.isFocused();
                chosen.remove(id);
                list.refresh();
                refreshChosen();
                if (hadFocus) { // keep the keyboard on the chips, else back to the search
                    if (chips.getChildren().isEmpty()) {
                        search.requestFocus();
                    } else {
                        chips.getChildren()
                                .get(Math.min(at, chips.getChildren().size() - 1))
                                .requestFocus();
                    }
                }
            });
            chips.getChildren().add(chip);
        }
    }

    private String nameOf(String id) {
        for (SpringInitializr.Starter s : all) {
            if (s.id().equals(id)) {
                return s.name();
            }
        }
        return id;
    }

    private void searchKey(KeyEvent e) {
        if (e.isShortcutDown() || e.isControlDown() || e.isAltDown()) {
            return;
        }
        if (e.getCode() == KeyCode.ENTER) {
            SpringInitializr.Starter s = highlighted();
            if (s != null) {
                toggle(s.id());
            }
            e.consume();
        } else if (e.getCode() == KeyCode.DOWN) {
            if (highlighted() == null) {
                int first = starterFrom(0, 1);
                if (first >= 0) {
                    list.getSelectionModel().select(first);
                }
            }
            list.requestFocus();
            e.consume();
        }
    }

    private void listKey(KeyEvent e) {
        SpringInitializr.Starter s = highlighted();
        if ((e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.ENTER)
                && !e.isShortcutDown()
                && !e.isControlDown()) {
            if (s != null) {
                toggle(s.id());
            }
            e.consume();
        } else if (e.getCode() == KeyCode.UP && list.getSelectionModel().getSelectedIndex() == starterFrom(0, 1)) {
            search.requestFocus();
            e.consume();
        }
    }

    private SpringInitializr.@Nullable Starter highlighted() {
        Row r = list.getSelectionModel().getSelectedItem();
        return r == null ? null : r.starter();
    }

    /** The first starter row from {@code i} stepping by {@code step}, or -1. */
    private int starterFrom(int i, int step) {
        for (int j = i; j >= 0 && j < list.getItems().size(); j += step) {
            if (!list.getItems().get(j).header()) {
                return j;
            }
        }
        return -1;
    }

    private static void show(Node n, boolean shown) {
        n.setVisible(shown);
        n.setManaged(shown);
    }

    /** What a screen reader says for a starter's row: its name, whether it is picked, what it is for. */
    static String accessibleText(SpringInitializr.Starter s, boolean picked) {
        return accessibleText(s, picked, false);
    }

    /** As above; a starter {@code inBuild} is said to be in the build already. */
    static String accessibleText(SpringInitializr.Starter s, boolean picked, boolean inBuild) {
        String state = tr(
                inBuild
                        ? "dialog.springStarters.present"
                        : picked ? "dialog.springInitializr.picked" : "dialog.springInitializr.notPicked");
        return s.description().isEmpty() ? s.name() + ", " + state : s.name() + ", " + state + ", " + s.description();
    }

    /** A category's header, or a starter's row: a box that picks it, its name, its description below. */
    private final class StarterCell extends ListCell<Row> {
        private final CheckBox box = new CheckBox();
        private final Label name = new Label();
        private final Label description = new Label();
        private final HBox row;

        StarterCell() {
            box.setFocusTraversable(false);
            description.getStyleClass().add("spring-starter-description");
            VBox text = new VBox(name, description);
            HBox.setHgrow(text, Priority.ALWAYS);
            text.setMinWidth(0);
            text.setPrefWidth(1); // the row fits the list's width; a long description ends in "…"
            row = UiZoom.spacing(new HBox(box, text), 8);
            row.setAlignment(Pos.TOP_LEFT);
        }

        @Override
        protected void updateItem(@Nullable Row item, boolean empty) {
            super.updateItem(item, empty);
            getStyleClass().remove("spring-starter-group");
            SpringInitializr.Starter s = item == null ? null : item.starter();
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
                setTooltip(null);
                setAccessibleText(null);
                return;
            }
            if (s == null) {
                getStyleClass().add("spring-starter-group");
                setText(item.group());
                setGraphic(null);
                setTooltip(null);
                setAccessibleText(item.group());
                return;
            }
            boolean there = present.contains(s.id());
            boolean picked = chosen.contains(s.id());
            box.setOnAction(null);
            box.setSelected(picked || there);
            box.setDisable(there);
            box.setOnAction(e -> toggle(s.id()));
            name.setText(there ? s.name() + "   ·   " + tr("dialog.springStarters.present") : s.name());
            description.setText(s.description());
            show(description, !s.description().isEmpty());
            setTooltip(s.description().isEmpty() ? null : ControlNames.tooltip(s.description()));
            setText(null);
            setGraphic(row);
            setAccessibleText(accessibleText(s, picked, there));
        }
    }
}
