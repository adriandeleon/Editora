package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.editora.lsp.SpringBootLive;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Spring Boot tool window's <b>Running app</b> tab: what the app Editora started says about itself while it runs,
 * read over JMX by the Spring Boot server: its request mappings, its beans or its environment, one at a time, with a
 * line that says whether it is connected. A request mapping's row menu (New HTTP Request, a command) makes it an HTTP
 * Client request.
 */
final class SpringBootLivePane extends VBox {

    private final Label status = new Label();
    private final ComboBox<SpringBootLive.Endpoint> view = new ComboBox<>();
    private final ListView<String> list = new ListView<>();
    private final Consumer<SpringBootLive.Mapping> onHttpRequest;
    private final Runnable onRefresh;
    private List<SpringBootLive.Mapping> mappings = List.of();

    SpringBootLivePane(
            Consumer<SpringBootLive.Endpoint> onShow,
            Runnable onRefresh,
            Consumer<SpringBootLive.Mapping> onHttpRequest) {
        super(6);
        this.onHttpRequest = onHttpRequest;
        this.onRefresh = onRefresh;
        getStyleClass().add("spring-boot-live");
        setPadding(new Insets(6));
        status.setWrapText(true);
        view.getItems().setAll(SpringBootLive.Endpoint.values());
        view.setValue(SpringBootLive.Endpoint.MAPPINGS);
        view.setButtonCell(new EndpointCell());
        view.setCellFactory(v -> new EndpointCell());
        view.valueProperty().addListener((o, was, now) -> {
            if (now != null) {
                onShow.accept(now);
            }
        });
        Button refresh = new Button(tr("springBoot.refresh"));
        refresh.setOnAction(e -> onRefresh.run());
        HBox bar = new HBox(6, view, refresh);
        // The row's menu: a command's, so the palette and a key binding reach it too.
        RowMenus.install(
                list,
                () -> selectedMapping() != null,
                RowMenus.row("springBoot.httpRequest", null, this::httpRequestSelected));
        VBox.setVgrow(list, Priority.ALWAYS);
        getChildren().addAll(status, bar, list);
        showStatus(tr("springBoot.live.none"));
    }

    /** The endpoint the view shows. */
    SpringBootLive.Endpoint endpoint() {
        SpringBootLive.Endpoint e = view.getValue();
        return e == null ? SpringBootLive.Endpoint.MAPPINGS : e;
    }

    /** Says {@code text} and empties the list: not connected, connecting, or why it cannot read. */
    void showStatus(String text) {
        status.setText(text);
        mappings = List.of();
        list.getItems().clear();
    }

    /** Says the app is connected ({@code text}) and lists {@code rows} of the endpoint shown. */
    void showRows(String text, List<String> rows, List<SpringBootLive.Mapping> mappings) {
        status.setText(text);
        this.mappings = List.copyOf(mappings);
        list.getItems().setAll(rows);
    }

    private SpringBootLive.@Nullable Mapping selectedMapping() {
        int i = list.getSelectionModel().getSelectedIndex();
        return i >= 0 && i < mappings.size() ? mappings.get(i) : null;
    }

    /** Makes the selected request mapping an HTTP Client request; false when no mapping row is selected. */
    boolean httpRequestSelected() {
        SpringBootLive.Mapping m = selectedMapping();
        if (m != null) {
            onHttpRequest.accept(m);
        }
        return m != null;
    }

    /** The status line and the rows, for a test. */
    String statusForTest() {
        return status.getText();
    }

    List<String> rowsForTest() {
        return new ArrayList<>(list.getItems());
    }

    /** Presses Refresh, for a test. */
    void refreshForTest() {
        onRefresh.run();
    }

    void selectForTest(SpringBootLive.Endpoint endpoint, int row) {
        view.setValue(endpoint);
        list.getSelectionModel().select(row);
    }

    private static final class EndpointCell extends ListCell<SpringBootLive.Endpoint> {
        @Override
        protected void updateItem(SpringBootLive.@Nullable Endpoint item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : tr("springBoot.live.endpoint." + item.id));
        }
    }
}
