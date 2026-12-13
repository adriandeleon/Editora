package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import com.editora.agent.PermissionScopes;
import com.editora.config.Settings;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Settings → AI Agent's list of the requests answered "Always allow in this project" ({@link
 * Settings#getAgentAllowRules}): one row per rule, what it covers and its project. Remove (the button, the list's
 * Remove key or its right-click menu) takes one back, and the agent asks again the next time.
 */
final class AgentRulesEditor extends VBox {

    /** One kept rule: its project's key and the rule's. */
    record Row(String project, String rule) {

        /** The row as the list shows it: "commands starting with “git status” — /home/me/app". */
        String text() {
            return tr("settings.agent.rules.row", PermissionScopes.describe(rule), project);
        }
    }

    private final Supplier<Settings> settings;
    private final Runnable apply;
    private final ListView<Row> list = new ListView<>();
    private final Button remove = new Button(tr("settings.agent.rules.remove"));

    AgentRulesEditor(Supplier<Settings> settings, Runnable apply) {
        UiZoom.spacing(this, 6);
        this.settings = settings;
        this.apply = apply;
        list.getStyleClass().add("agent-rules-list");
        list.setAccessibleText(tr("settings.agent.rules.title"));
        list.setPlaceholder(new Label(tr("settings.agent.rules.empty")));
        UiZoom.prefSize(list, 420, 140);
        list.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(@Nullable Row row, boolean empty) {
                super.updateItem(row, empty);
                setText(empty || row == null ? null : row.text());
            }
        });
        remove.setAccessibleText(tr("settings.agent.rules.remove"));
        remove.disableProperty()
                .bind(list.getSelectionModel().selectedItemProperty().isNull());
        remove.setOnAction(e -> removeSelected());
        // Its right-click menu: Copy, and the Remove button's action, which the list's Remove key does too (MENU-05).
        ListRowCommands.install(
                list,
                ListRowCommands.copyRow(list, () -> ListRowCommands.selectedText(list, Row::text)),
                new SeparatorMenuItem(),
                ListRowCommands.danger(ListRowCommands.buttonRow(list, ListRowCommands.REMOVE, remove, null)));
        getChildren().addAll(list, new HBox(remove));
        sync();
    }

    /** Shows the rules as they are stored. */
    void sync() {
        list.getItems().setAll(rows(settings.get()));
    }

    /** Takes back the selected rule. */
    void removeSelected() {
        Row row = list.getSelectionModel().getSelectedItem();
        if (row == null) {
            return;
        }
        int at = list.getSelectionModel().getSelectedIndex();
        if (settings.get().removeAgentAllowRule(row.project(), row.rule())) {
            apply.run();
        }
        sync();
        if (!list.getItems().isEmpty()) {
            list.getSelectionModel().select(Math.min(at, list.getItems().size() - 1));
        }
    }

    /** Every kept rule, project by project, in the order kept. Pure. */
    static List<Row> rows(Settings settings) {
        List<Row> rows = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : settings.getAgentAllowRules().entrySet()) {
            if (e.getValue() != null) {
                for (String rule : e.getValue()) {
                    rows.add(new Row(e.getKey(), rule));
                }
            }
        }
        return rows;
    }

    /** The list, for tests. */
    ListView<Row> list() {
        return list;
    }
}
