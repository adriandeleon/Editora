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
 * The Spring Boot tool window: a toolbar (Refresh, New HTTP Request: both act on the active tab; Add Starters), a line that says
 * what is going on or why there is nothing to show (with Install when the server is missing), and the project's
 * structure as a tree, with a filter field above it. A double click or Enter opens what a row stands for; the row
 * menu's New HTTP Request (and the toolbar button) turns a request mapping into an HTTP Client request. Both rows are
 * commands.
 */
final class SpringBootPanel extends BorderPane {

    private final TreeView<SpringBootStructure.Node> tree = new TreeView<>();
    private final Label message = new Label();
    private final Button install = new Button(tr("springBoot.install"));
    private final Button httpRequest;
    private final VBox messageBox = new VBox(6, message, install);
    /** The Structure tab's content: the tree, or a message in its place. */
    private final javafx.scene.layout.StackPane structure = new javafx.scene.layout.StackPane();
    /** Narrows the tree to the rows whose text has it (with their ancestors). */
    private final javafx.scene.control.TextField filter = new javafx.scene.control.TextField();
    /** The structure as the server last gave it, unfiltered. */
    private List<SpringBootStructure.Node> nodes = List.of();
    /** The user's folding of the unfiltered tree, by each row's path of texts: kept while a filter shows all. */
    private java.util.Map<List<String>, Boolean> folding = new java.util.HashMap<>();

    private final Runnable onRefresh;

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
        this.onRefresh = onRefresh;
        this.live = live;
        getStyleClass().add("spring-boot-panel");
        filter.setPromptText(tr("springBoot.filter"));
        Icons.name(filter, tr("springBoot.filter"));
        filter.textProperty().addListener((o, was, now) -> filterChanged(was));
        BorderPane structureContent = new BorderPane(structure);
        BorderPane.setMargin(filter, new Insets(4, 6, 4, 6));
        structureContent.setTop(filter);
        javafx.scene.control.Tab structureTab =
                new javafx.scene.control.Tab(tr("springBoot.tab.structure"), structureContent);
        liveTab = new javafx.scene.control.Tab(tr("springBoot.tab.live"), live);
        structureTab.setClosable(false);
        liveTab.setClosable(false);
        tabs.getTabs().setAll(structureTab, liveTab);
        tabs.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> updateHttpRequest());
        live.onSelectionChanged(this::updateHttpRequest);
        setCenter(tabs);

        // Icons with tooltips: at the tool window's width, text buttons read "R…" and "New HTTP R…".
        Button refresh = Icons.toolbarButton(Icons.refresh(), tr("springBoot.refresh"), this::refreshActive);
        httpRequest = Icons.toolbarButton(
                StructureIcons.forKind("request"), tr("springBoot.httpRequest"), this::httpRequestSelected);
        httpRequest.setTooltip(ControlNames.tooltip(tr("springBoot.httpRequest.tooltip")));
        httpRequest.setDisable(true);
        Button addStarters = Icons.toolbarButton(Icons.plus(), tr("springBoot.addStarters"), onAddStarters);
        addStarters.setTooltip(ControlNames.tooltip(tr("springBoot.addStarters.tooltip")));
        HBox toolbar = new HBox(4, refresh, httpRequest, addStarters);
        toolbar.setPadding(new Insets(4, 6, 4, 6));
        toolbar.getStyleClass().add("tool-window-toolbar");
        setTop(toolbar);

        message.setWrapText(true);
        install.setOnAction(e -> onInstall.run());
        messageBox.setPadding(new Insets(10));

        tree.setShowRoot(false);
        tree.setCellFactory(view -> new NodeCell());
        tree.setAccessibleText(tr("springBoot.tab.structure"));
        tree.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> updateHttpRequest());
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

    /** Whether the Running app tab is the one shown. */
    private boolean liveShown() {
        return tabs.getSelectionModel().getSelectedItem() == liveTab;
    }

    /** New HTTP Request is on when the active tab's selected row is a request mapping. */
    private void updateHttpRequest() {
        if (liveShown()) {
            httpRequest.setDisable(!live.mappingSelected());
        } else {
            SpringBootStructure.Node node = showingTree() ? selected() : null;
            httpRequest.setDisable(node == null || !node.isMapping());
        }
    }

    /** Refreshes the active tab: the structure, or the running app's live data. The toolbar's Refresh. */
    void refreshActive() {
        if (liveShown()) {
            live.refresh();
        } else {
            onRefresh.run();
        }
    }

    /**
     * Opens the selected row's source; false when no row is selected. The {@code springBoot.openSelected} command,
     * on the active tab.
     */
    boolean openSelected() {
        if (liveShown()) {
            return live.openSelected();
        }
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
        filter.setVisible(false);
        filter.setManaged(false);
        structure.getChildren().setAll(messageBox);
        updateHttpRequest();
    }

    /**
     * Shows {@code nodes}: projects, packages and the request mappings expanded, the other groups' elements folded
     * under them. When a tree is already shown (the index changed: a file was saved), the rows the user unfolded or
     * folded, the selected row and the scroll position are kept, by each row's path of texts. A filter typed above the
     * tree still applies.
     */
    void show(List<SpringBootStructure.Node> nodes) {
        boolean again = showingTree() && tree.getRoot() != null;
        List<String> selectedPath = null;
        int top = -1;
        if (again) {
            if (filterText().isEmpty()) {
                folding = new java.util.HashMap<>();
                remember(tree.getRoot(), new java.util.ArrayList<>(), folding);
            }
            TreeItem<SpringBootStructure.Node> sel = tree.getSelectionModel().getSelectedItem();
            selectedPath = sel == null ? null : path(sel);
            top = firstVisibleRow();
        }
        this.nodes = List.copyOf(nodes);
        filter.setVisible(true);
        filter.setManaged(true);
        render(selectedPath, top);
    }

    private String filterText() {
        String text = filter.getText();
        return text == null ? "" : text.strip().toLowerCase(java.util.Locale.ROOT);
    }

    /** The filter changed: the tree is shown again, narrowed; the user's folding is kept for when it is cleared. */
    private void filterChanged(@Nullable String was) {
        if (!showingTree() || tree.getRoot() == null) {
            return;
        }
        if (was == null || was.isBlank()) {
            folding = new java.util.HashMap<>();
            remember(tree.getRoot(), new java.util.ArrayList<>(), folding);
        }
        TreeItem<SpringBootStructure.Node> sel = tree.getSelectionModel().getSelectedItem();
        render(sel == null ? null : path(sel), -1);
    }

    /** Builds the tree from {@link #nodes}, filtered, and selects {@code selectedPath} and scrolls to {@code top}. */
    private void render(@Nullable List<String> selectedPath, int top) {
        String query = filterText();
        TreeItem<SpringBootStructure.Node> root = new TreeItem<>();
        for (SpringBootStructure.Node n : query.isEmpty() ? nodes : filtered(nodes, query)) {
            root.getChildren().add(item(n, 0, new java.util.ArrayList<>(), query.isEmpty() ? folding : null));
        }
        tree.setRoot(root);
        structure.getChildren().setAll(tree);
        if (selectedPath != null) {
            TreeItem<SpringBootStructure.Node> found = find(root, selectedPath, 0);
            if (found != null) {
                tree.getSelectionModel().select(found);
            }
        }
        if (top > 0) {
            tree.scrollTo(Math.min(top, Math.max(0, tree.getExpandedItemCount() - 1)));
        }
        updateHttpRequest();
    }

    /** The nodes whose text has {@code query}, each with its matching descendants, and their ancestors. Pure. */
    static List<SpringBootStructure.Node> filtered(List<SpringBootStructure.Node> nodes, String query) {
        List<SpringBootStructure.Node> out = new java.util.ArrayList<>();
        for (SpringBootStructure.Node n : nodes) {
            if (n.text().toLowerCase(java.util.Locale.ROOT).contains(query)) {
                out.add(n); // a match keeps all of its rows: a group's elements, a class's mappings
                continue;
            }
            List<SpringBootStructure.Node> children = filtered(n.children(), query);
            if (!children.isEmpty()) {
                out.add(new SpringBootStructure.Node(n.text(), n.icon(), n.uri(), n.line(), n.character(), children));
            }
        }
        return out;
    }

    /**
     * The row of the request mapping for one of {@code paths} that answers one of {@code methods} (any, when either
     * lists none): where a running app's mapping is declared. Null when the structure has none.
     */
    SpringBootStructure.@Nullable Node mappingNode(List<String> paths, List<String> methods) {
        java.util.ArrayDeque<SpringBootStructure.Node> todo = new java.util.ArrayDeque<>(nodes);
        while (!todo.isEmpty()) {
            SpringBootStructure.Node n = todo.poll();
            SpringBootStructure.Mapping m = SpringBootStructure.Mapping.parse(n.text());
            if (m != null
                    && n.file() != null
                    && paths.contains(m.path())
                    && (methods.isEmpty()
                            || m.methods().isEmpty()
                            || m.methods().stream().anyMatch(methods::contains))) {
                return n;
            }
            todo.addAll(n.children());
        }
        return null;
    }

    /** Whether the tree (not a message) is shown. */
    boolean showingTree() {
        return structure.getChildren().contains(tree);
    }

    /** The index of the first row in view, or -1 before the tree is laid out. */
    private int firstVisibleRow() {
        if (tree.lookup(".virtual-flow") instanceof javafx.scene.control.skin.VirtualFlow<?> flow) {
            javafx.scene.control.IndexedCell<?> cell = flow.getFirstVisibleCell();
            return cell == null ? -1 : cell.getIndex();
        }
        return -1;
    }

    private static void remember(
            TreeItem<SpringBootStructure.Node> item, List<String> at, java.util.Map<List<String>, Boolean> expanded) {
        for (TreeItem<SpringBootStructure.Node> child : item.getChildren()) {
            List<String> path = new java.util.ArrayList<>(at);
            path.add(child.getValue().text());
            if (!child.isLeaf()) {
                expanded.put(List.copyOf(path), child.isExpanded());
            }
            remember(child, path, expanded);
        }
    }

    private static List<String> path(TreeItem<SpringBootStructure.Node> item) {
        java.util.ArrayDeque<String> out = new java.util.ArrayDeque<>();
        for (TreeItem<SpringBootStructure.Node> i = item; i != null && i.getValue() != null; i = i.getParent()) {
            out.addFirst(i.getValue().text());
        }
        return List.copyOf(out);
    }

    private static @Nullable TreeItem<SpringBootStructure.Node> find(
            TreeItem<SpringBootStructure.Node> item, List<String> path, int depth) {
        for (TreeItem<SpringBootStructure.Node> child : item.getChildren()) {
            if (child.getValue().text().equals(path.get(depth))) {
                return depth == path.size() - 1 ? child : find(child, path, depth + 1);
            }
        }
        return null;
    }

    /** Unfolds every row; for a test. */
    void expandAllForTest() {
        java.util.ArrayDeque<TreeItem<SpringBootStructure.Node>> todo = new java.util.ArrayDeque<>();
        if (tree.getRoot() != null) {
            todo.add(tree.getRoot());
        }
        while (!todo.isEmpty()) {
            TreeItem<SpringBootStructure.Node> i = todo.poll();
            i.setExpanded(true);
            todo.addAll(i.getChildren());
        }
    }

    /** Scrolls row {@code row} to the top; for a test. */
    void scrollForTest(int row) {
        tree.scrollTo(row);
    }

    /** The first row in view; for a test. */
    int firstVisibleRowForTest() {
        return firstVisibleRow();
    }

    /** The selected row's text, or null; for a test. */
    @Nullable
    String selectedForTest() {
        SpringBootStructure.Node node = selected();
        return node == null ? null : node.text();
    }

    /** Selects and unfolds the row shown as {@code text}; for a test. */
    void selectForTest(String text, boolean expand) {
        for (int i = 0; i < tree.getExpandedItemCount(); i++) {
            TreeItem<SpringBootStructure.Node> item = tree.getTreeItem(i);
            if (item != null && item.getValue().text().equals(text)) {
                item.setExpanded(expand);
                tree.getSelectionModel().select(item);
                return;
            }
        }
        throw new IllegalArgumentException(text);
    }

    /** The tree's rows below its hidden root, as shown, for a test. */
    List<String> rowsForTest() {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (tree.getRoot() != null && structure.getChildren().contains(tree)) {
            collect(tree.getRoot(), out);
        }
        return out;
    }

    /** The rows in view (those under folded rows left out), for a test. */
    List<String> visibleRowsForTest() {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        for (int i = 0; showingTree() && i < tree.getExpandedItemCount(); i++) {
            TreeItem<SpringBootStructure.Node> item = tree.getTreeItem(i);
            if (item != null && item.getValue() != null) {
                out.add(item.getValue().text());
            }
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

    /** Shows the Running app tab ({@code live}) or the Structure tab; for a test. */
    void selectTabForTest(boolean live) {
        tabs.getSelectionModel().select(live ? 1 : 0);
    }

    /** Whether New HTTP Request is on; for a test. */
    boolean httpRequestEnabledForTest() {
        return !httpRequest.isDisabled();
    }

    /** Types {@code text} in the filter field; for a test. */
    void filterForTest(String text) {
        filter.setText(text);
    }

    /** Whether Install is offered; for a test. */
    boolean installOfferedForTest() {
        return structure.getChildren().contains(messageBox) && install.isVisible();
    }

    /** {@code expanded} null: a filtered tree, every row unfolded to show the matches. */
    private static TreeItem<SpringBootStructure.Node> item(
            SpringBootStructure.Node node,
            int depth,
            List<String> at,
            java.util.@Nullable Map<List<String>, Boolean> expanded) {
        TreeItem<SpringBootStructure.Node> item = new TreeItem<>(node);
        List<String> path = new java.util.ArrayList<>(at);
        path.add(node.text());
        for (SpringBootStructure.Node child : node.children()) {
            item.getChildren().add(item(child, depth + 1, path, expanded));
        }
        // As the user left it; else project, package and the request mappings open, the other groups folded.
        item.setExpanded(expanded == null || expanded.getOrDefault(path, depth < 2 || mappingGroup(node)));
        return item;
    }

    /** Whether {@code node} is a group of request mappings: every element is one. */
    static boolean mappingGroup(SpringBootStructure.Node node) {
        return !node.children().isEmpty() && node.children().stream().allMatch(SpringBootStructure.Node::isMapping);
    }

    /**
     * A row: the node's text, after an icon for what it is; a request mapping's methods as badges before its path
     * ({@code GET /orders}) rather than {@code @/orders -- GET}.
     */
    private static final class NodeCell extends TreeCell<SpringBootStructure.Node> {
        @Override
        protected void updateItem(SpringBootStructure.@Nullable Node node, boolean empty) {
            super.updateItem(node, empty);
            if (empty || node == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            SpringBootStructure.Mapping mapping = SpringBootStructure.Mapping.parse(node.text());
            if (mapping == null) {
                setText(node.text());
                setGraphic(icon(node.icon()));
                return;
            }
            setText(mapping.path());
            setGraphic(methodBadges(mapping.methods()));
        }
    }

    /**
     * A request mapping's HTTP methods as coloured badges ({@code ANY} when it takes every method), as the HTTP
     * Client's OpenAPI view shows them: the Structure tab's rows and the Running app tab's.
     */
    static HBox methodBadges(List<String> methods) {
        HBox badges = new HBox(2);
        for (String method : methods.isEmpty() ? List.of("ANY") : methods) {
            Label badge = new Label(method);
            badge.getStyleClass()
                    .addAll("openapi-method", "openapi-method-" + method.toLowerCase(java.util.Locale.ROOT));
            badges.getChildren().add(badge);
        }
        return badges;
    }

    /** The glyph for the Spring Boot server's icon name of a row. */
    static javafx.scene.Node icon(String serverIcon) {
        return switch (serverIcon) {
            case "project" -> Icons.project();
            case "globe" -> StructureIcons.forKind("request"); // the web groups: request mappings, controllers
            case "gear" -> Icons.settings(); // configuration classes
            case "library" -> StructureIcons.forKind("package");
            case "symbol-class" -> StructureIcons.forKind("class");
            case "symbol-method" -> StructureIcons.forKind("method");
            case "symbol-interface" -> StructureIcons.forKind("interface");
            case "symbol-field", "symbol-property" -> StructureIcons.forKind("field");
            default -> StructureIcons.forKind("module"); // a stereotype group: services, repositories, components
        };
    }
}
