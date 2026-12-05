package com.editora.ui;

import java.util.List;

import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

/**
 * The list over the Agent prompt that offers what {@code @} or {@code /} can complete to. It never takes the focus:
 * the prompt keeps it, and its Up, Down, Enter, Tab and Esc are handed here while the list shows ({@link #move},
 * {@link #choose}, {@link #hide}). A click on a row chooses it too.
 */
final class AgentSuggestions {

    /** One row: its title, a muted detail after it, and what choosing it does. */
    record Suggestion(String title, String detail, Runnable onChoose) {}

    /** Most rows shown before the list scrolls. */
    static final int VISIBLE_ROWS = 8;

    private final ListView<Suggestion> list = new ListView<>();

    AgentSuggestions() {
        list.getStyleClass().add("agent-suggestions");
        list.setFocusTraversable(false);
        list.setFixedCellSize(UiZoom.size(28)); // rows of one height, so the list is sized to show them whole
        list.setCellFactory(v -> new ListCell<>() {
            private final Label title = new Label();
            private final Label detail = new Label();
            private final HBox row = UiZoom.spacing(new HBox(title, detail), 8);

            {
                title.getStyleClass().add("agent-suggestion-title");
                detail.getStyleClass().add("agent-suggestion-detail");
                detail.setMinWidth(0);
                HBox.setHgrow(detail, Priority.ALWAYS);
                title.setMinWidth(Region.USE_PREF_SIZE);
                setOnMouseClicked(e -> {
                    if (getItem() != null) {
                        getItem().onChoose().run();
                    }
                });
            }

            @Override
            protected void updateItem(@Nullable Suggestion item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setAccessibleText(null);
                } else {
                    title.setText(item.title());
                    detail.setText(item.detail());
                    setGraphic(row);
                    setAccessibleText(item.detail().isEmpty() ? item.title() : item.title() + ", " + item.detail());
                }
            }
        });
        hide();
    }

    ListView<Suggestion> view() {
        return list;
    }

    boolean showing() {
        return list.isVisible();
    }

    /** Shows {@code items} with the first selected; hides the list when there are none. */
    void show(List<Suggestion> items) {
        if (items.isEmpty()) {
            hide();
            return;
        }
        list.getItems().setAll(items);
        list.getSelectionModel().select(0);
        list.scrollTo(0);
        list.setPrefHeight(Math.min(items.size(), VISIBLE_ROWS) * list.getFixedCellSize() + 4);
        list.setVisible(true);
        list.setManaged(true);
    }

    void hide() {
        list.setVisible(false);
        list.setManaged(false);
        list.getItems().clear();
    }

    /** Moves the selection by {@code delta} rows, wrapping round. */
    void move(int delta) {
        int n = list.getItems().size();
        if (n == 0) {
            return;
        }
        int at = Math.floorMod(list.getSelectionModel().getSelectedIndex() + delta, n);
        list.getSelectionModel().select(at);
        list.scrollTo(at);
    }

    /** Chooses the selected row; false when the list shows nothing. */
    boolean choose() {
        Suggestion s = list.getSelectionModel().getSelectedItem();
        if (s == null) {
            return false;
        }
        s.onChoose().run();
        return true;
    }

    /** The rows shown (tests). */
    List<Suggestion> items() {
        return List.copyOf(list.getItems());
    }
}
