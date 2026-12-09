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
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.lsp.SpringBootLive;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Spring Boot tool window's <b>Running app</b> tab: what the app Editora started says about itself while it runs,
 * read over JMX by the Spring Boot server: its request mappings, its beans or its environment, one at a time, with a
 * line that says whether it is connected (and, for an app with no actuator, a button that adds it). A request
 * mapping's row menu (New HTTP Request, a command) makes it an HTTP Client request; Enter or a double click opens its
 * source. The tool window's toolbar Refresh reads it again.
 */
final class SpringBootLivePane extends VBox {

    private final Label status = new Label();
    private final Button addActuator = new Button(tr("springBoot.live.addActuator"));
    /** Runs the project's Spring Boot app (made first when it has no configuration): offered while none runs. */
    private final Button runApp = new Button(tr("springBoot.live.runApp"));

    private final ComboBox<SpringBootLive.Endpoint> view = new ComboBox<>();
    private final ListView<String> list = new ListView<>();
    private final Consumer<SpringBootLive.Mapping> onHttpRequest;
    private final Consumer<SpringBootLive.Mapping> onOpen;
    private final Runnable onRefresh;
    private List<SpringBootLive.Mapping> mappings = List.of();

    SpringBootLivePane(
            Consumer<SpringBootLive.Endpoint> onShow,
            Runnable onRefresh,
            Consumer<SpringBootLive.Mapping> onHttpRequest,
            Consumer<SpringBootLive.Mapping> onOpen,
            Runnable onAddActuator,
            Runnable onRunApp) {
        super(6);
        this.onHttpRequest = onHttpRequest;
        this.onOpen = onOpen;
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
        view.setMaxWidth(Double.MAX_VALUE);
        Icons.name(view, tr("springBoot.live.view"));
        addActuator.setOnAction(e -> onAddActuator.run());
        addActuator.setTooltip(ControlNames.tooltip(tr("springBoot.live.addActuator.tooltip")));
        runApp.setOnAction(e -> onRunApp.run());
        runApp.setTooltip(ControlNames.tooltip(tr("springBoot.live.runApp.tooltip")));
        list.setAccessibleText(tr("springBoot.tab.live"));
        list.setCellFactory(v -> new RowCell());
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSelected();
            }
        });
        list.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && openSelected()) {
                e.consume();
            }
        });
        // The row's menu: a command's, so the palette and a key binding reach it too.
        RowMenus.install(
                list,
                () -> selectedMapping() != null,
                RowMenus.row("springBoot.openSelected", Icons.openInTab(), this::openSelected),
                RowMenus.row("springBoot.httpRequest", null, this::httpRequestSelected));
        VBox.setVgrow(list, Priority.ALWAYS);
        getChildren().addAll(status, addActuator, runApp, view, list);
        showStatus(tr("springBoot.live.none"));
    }

    /** The endpoint the view shows. */
    SpringBootLive.Endpoint endpoint() {
        SpringBootLive.Endpoint e = view.getValue();
        return e == null ? SpringBootLive.Endpoint.MAPPINGS : e;
    }

    /** Says {@code text} and empties the list: not connected, connecting, or why it cannot read. */
    void showStatus(String text) {
        showStatus(text, false);
    }

    /** As above; {@code offerActuator}: with the button that adds the actuator to the project's build. */
    void showStatus(String text, boolean offerActuator) {
        status.setText(text);
        offer(offerActuator);
        mappings = List.of();
        list.getItems().clear();
    }

    /** Offers Run Spring Boot App: while no app Editora started runs. */
    void offerRun(boolean offered) {
        runApp.setVisible(offered);
        runApp.setManaged(offered);
    }

    private void offer(boolean actuator) {
        addActuator.setVisible(actuator);
        addActuator.setManaged(actuator);
    }

    /** Says the app is connected ({@code text}) and lists {@code rows} of the endpoint shown. */
    void showRows(String text, List<String> rows, List<SpringBootLive.Mapping> mappings) {
        status.setText(text);
        offer(false);
        offerRun(false);
        this.mappings = List.copyOf(mappings);
        list.getItems().setAll(rows);
    }

    private SpringBootLive.@Nullable Mapping selectedMapping() {
        int i = list.getSelectionModel().getSelectedIndex();
        return i >= 0 && i < mappings.size() ? mappings.get(i) : null;
    }

    /** Whether a request mapping row is selected: what New HTTP Request and Open need. */
    boolean mappingSelected() {
        return selectedMapping() != null;
    }

    /** Runs {@code action} when the selected row changes. */
    void onSelectionChanged(Runnable action) {
        list.getSelectionModel().selectedIndexProperty().addListener((o, was, now) -> action.run());
    }

    /** Opens the selected request mapping's source; false when no mapping row is selected. */
    boolean openSelected() {
        SpringBootLive.Mapping m = selectedMapping();
        if (m != null) {
            onOpen.accept(m);
        }
        return m != null;
    }

    /** Reads the endpoint shown again (connects again first when not connected): the toolbar's Refresh. */
    void refresh() {
        onRefresh.run();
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
        refresh();
    }

    /** Whether the button that adds the actuator is offered; for a test. */
    boolean actuatorOfferedForTest() {
        return addActuator.isVisible();
    }

    /** Whether Run Spring Boot App is offered; for a test. */
    boolean runOfferedForTest() {
        return runApp.isVisible();
    }

    /** Presses Run Spring Boot App; for a test. */
    void runAppForTest() {
        runApp.fire();
    }

    /** Presses the button that adds the actuator; for a test. */
    void addActuatorForTest() {
        addActuator.fire();
    }

    /** The rows' list; for a test. */
    ListView<String> listForTest() {
        return list;
    }

    void selectForTest(SpringBootLive.Endpoint endpoint, int row) {
        view.setValue(endpoint);
        list.getSelectionModel().select(row);
    }

    /**
     * A row: a request mapping's methods as badges before its path and handler, as the Structure tab shows them; a
     * bean or a property as plain text. The screen reader says the whole row ({@code GET /greeting  →  ...}).
     */
    private final class RowCell extends ListCell<String> {
        @Override
        protected void updateItem(@Nullable String item, boolean empty) {
            super.updateItem(item, empty);
            int i = getIndex();
            SpringBootLive.Mapping m = empty || item == null || i < 0 || i >= mappings.size() ? null : mappings.get(i);
            setText(m == null ? item : m.target());
            setGraphic(m == null ? null : SpringBootPanel.methodBadges(m.methods()));
            setAccessibleText(item);
        }
    }

    private static final class EndpointCell extends ListCell<SpringBootLive.Endpoint> {
        @Override
        protected void updateItem(SpringBootLive.@Nullable Endpoint item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : tr("springBoot.live.endpoint." + item.id));
        }
    }
}
