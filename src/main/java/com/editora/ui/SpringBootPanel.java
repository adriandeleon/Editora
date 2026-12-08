package com.editora.ui;

import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.lsp.SpringBootStructure;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Spring Boot tool window: a toolbar (Refresh, New HTTP Request, Add Starters), a line that says what is going on or why
 * there is nothing to show (with Install when the server is missing), and the project's structure as a tree. A
 * double click or Enter opens what a row stands for; the row menu's New HTTP Request (and the toolbar button) turns a
 * request mapping into an HTTP Client request. Both rows are commands.
 */
final class SpringBootPanel extends BorderPane {

    private final TreeView<SpringBootStructure.Node> tree = new TreeView<>();
    private final Label message = new Label();
    private final Button install = new Button(tr("springBoot.install"));
    private final Button httpRequest = new Button(tr("springBoot.httpRequest"));
    private final VBox messageBox = new VBox(6, message, install);
    /** The Structure tab's content: the tree, or a message in its place. */
    private final javafx.scene.layout.StackPane structure = new javafx.scene.layout.StackPane();

    private final SpringBootLivePane live;
    private final javafx.scene.control.TabPane tabs = new javafx.scene.control.TabPane();
    private final javafx.scene.control.Tab liveTab;
    private final Consumer<SpringBootStructure.Node> onOpen;
    private final Consumer<SpringBootStructure.Node> onHttpRequest;

    SpringBootPanel(
            Runnable onRefresh,
            Consumer<SpringBootStructure.Node> onOpen,
            Consumer<SpringBootStructure.Node> onHttpRequest,
            Runnable onInstall,
            Runnable onAddStarters,
            SpringBootLivePane live) {
        this.onOpen = onOpen;
        this.onHttpRequest = onHttpRequest;
        this.live = live;
        getStyleClass().add("spring-boot-panel");
        javafx.scene.control.Tab structureTab = new javafx.scene.control.Tab(tr("springBoot.tab.structure"), structure);
        liveTab = new javafx.scene.control.Tab(tr("springBoot.tab.live"), live);
        structureTab.setClosable(false);
        liveTab.setClosable(false);
        tabs.getTabs().setAll(structureTab, liveTab);
        setCenter(tabs);

        Button refresh = new Button(tr("springBoot.refresh"));
        refresh.setOnAction(e -> onRefresh.run());
        httpRequest.setOnAction(e -> httpRequestSelected());
        httpRequest.setTooltip(ControlNames.tooltip(tr("springBoot.httpRequest.tooltip")));
        httpRequest.setDisable(true);
        Button addStarters = new Button(tr("springBoot.addStarters"));
        addStarters.setOnAction(e -> onAddStarters.run());
        addStarters.setTooltip(ControlNames.tooltip(tr("springBoot.addStarters.tooltip")));
        HBox toolbar = new HBox(6, refresh, httpRequest, addStarters);
        toolbar.setPadding(new Insets(4, 6, 4, 6));
        toolbar.getStyleClass().add("tool-window-toolbar");
        setTop(toolbar);

        message.setWrapText(true);
        install.setOnAction(e -> onInstall.run());
        messageBox.setPadding(new Insets(10));

        tree.setShowRoot(false);
        tree.setCellFactory(view -> new NodeCell());
        tree.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> {
            SpringBootStructure.Node node = now == null ? null : now.getValue();
            httpRequest.setDisable(node == null || !node.isMapping());
        });
        tree.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSelected();
            }
        });
        tree.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && openSelected()) {
                e.consume();
            }
        });
        // The row's menu: each row is a command's, so the palette and a key binding reach it too.
        RowMenus.install(
                tree,
                () -> selected() != null,
                RowMenus.row("springBoot.openSelected", Icons.openInTab(), this::openSelected),
                RowMenus.row("springBoot.httpRequest", null, this::httpRequestSelected));
        VBox.setVgrow(tree, Priority.ALWAYS);
        showMessage("", false);
    }

    /** Opens the selected row's source; false when no row is selected. The {@code springBoot.openSelected} command. */
    boolean openSelected() {
        SpringBootStructure.Node node = selected();
        if (node != null) {
            onOpen.accept(node);
        }
        return node != null;
    }

    /**
     * Makes the selected request mapping an HTTP Client request; false when no row is selected. The
     * {@code springBoot.httpRequest} command.
     */
    boolean httpRequestSelected() {
        if (tabs.getSelectionModel().getSelectedItem() == liveTab) {
            return live.httpRequestSelected();
        }
        SpringBootStructure.Node node = selected();
        if (node != null) {
            onHttpRequest.accept(node);
        }
        return node != null;
    }

    private SpringBootStructure.@Nullable Node selected() {
        TreeItem<SpringBootStructure.Node> item = tree.getSelectionModel().getSelectedItem();
        return item == null ? null : item.getValue();
    }

    /** Shows {@code text} in place of the tree, with Install under it when {@code offerInstall}. */
    void showMessage(String text, boolean offerInstall) {
        message.setText(text);
        install.setVisible(offerInstall);
        install.setManaged(offerInstall);
        httpRequest.setDisable(true);
        structure.getChildren().setAll(messageBox);
    }

    /** Shows {@code nodes}: projects and packages expanded, the groups' elements folded under them. */
    void show(List<SpringBootStructure.Node> nodes) {
        TreeItem<SpringBootStructure.Node> root = new TreeItem<>();
        for (SpringBootStructure.Node n : nodes) {
            root.getChildren().add(item(n, 0));
        }
        tree.setRoot(root);
        structure.getChildren().setAll(tree);
    }

    /** The tree's rows below its hidden root, as shown, for a test. */
    List<String> rowsForTest() {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (tree.getRoot() != null && structure.getChildren().contains(tree)) {
            collect(tree.getRoot(), out);
        }
        return out;
    }

    private static void collect(TreeItem<SpringBootStructure.Node> item, List<String> out) {
        for (TreeItem<SpringBootStructure.Node> child : item.getChildren()) {
            out.add(child.getValue().text());
            collect(child, out);
        }
    }

    /** The message shown in place of the tree, or null while the tree is shown; for a test. */
    @Nullable
    String messageForTest() {
        return structure.getChildren().contains(messageBox) ? message.getText() : null;
    }

    /** The Running app tab. */
    SpringBootLivePane live() {
        return live;
    }

    /** Shows the Running app tab. */
    void showLive() {
        tabs.getSelectionModel().select(liveTab);
    }

    /** Whether Install is offered; for a test. */
    boolean installOfferedForTest() {
        return structure.getChildren().contains(messageBox) && install.isVisible();
    }

    private static TreeItem<SpringBootStructure.Node> item(SpringBootStructure.Node node, int depth) {
        TreeItem<SpringBootStructure.Node> item = new TreeItem<>(node);
        for (SpringBootStructure.Node child : node.children()) {
            item.getChildren().add(item(child, depth + 1));
        }
        item.setExpanded(depth < 2); // project and package open; each group shows its elements
        return item;
    }

    /** A row: the node's text. */
    private static final class NodeCell extends TreeCell<SpringBootStructure.Node> {
        @Override
        protected void updateItem(SpringBootStructure.@Nullable Node node, boolean empty) {
            super.updateItem(node, empty);
            setText(empty || node == null ? null : node.text());
        }
    }
}
