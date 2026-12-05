package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;

import com.editora.command.KeyDispatcher;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Structure column of one Project Map file card: the file's declarations, as the Map's own Structure column
 * lists them, stuck beside the card. It belongs to the card — it moves, resizes and zooms with it and closes with
 * it — so it works wherever the file's row is, filtered or scrolled off the map included. A declaration clicked
 * (or Enter on it) opens its own declaration card beside the column, as a row of the Map's Structure column does;
 * Shift+click or Shift+Enter scrolls the card to its lines and marks them instead. The outline is the Map's
 * ({@link ProjectMapStructure}); nothing is read here.
 */
final class ProjectMapCardStructure implements CardAttachment {

    /** The column fits its longest shown row between these widths; a longer one is cut at the far edge. */
    static final double MIN_WIDTH = 200;

    static final double MAX_WIDTH = 360;
    /** Between the card's edge and the column. */
    static final double GAP = 8;

    /** A row of the column: a declaration, or a line that says why there are none or how many were left out. */
    record Row(ProjectMapStructure.@Nullable Node node, String message) {
        static Row of(ProjectMapStructure.Node node) {
            return new Row(node, "");
        }

        static Row message(String text) {
            return new Row(null, text);
        }
    }

    private final ProjectMapPreview card;
    private final Pane host;
    private final Consumer<ProjectMapStructure.Node> onPreview;
    private final Consumer<ProjectMapStructure.Node> onReveal;
    private final Function<ProjectMapStructure.Node, @Nullable ContextMenu> menuFor;
    private final Runnable onActivate;
    private final Runnable onMoved;
    private final Runnable onResized;

    /** The column: its tint and border over the card's background, the header and the list on top. */
    private final StackPane column = new StackPane();

    private final Label title = new Label(tr("project.map.cardStructure.title"), Icons.structure());
    private final TreeView<Row> tree = new TreeView<>(new TreeItem<>(Row.message("")));
    /** How many times each declaration is used (gap 11); null: none shown. */
    private @Nullable MapUsageCounts usages;

    private final Scale zoom = new Scale(1, 1, 0, 0);
    private final ChangeListener<Object> follow = (obs, old, now) -> layout();
    /** Declarations whose members are listed, by path: kept across outlines, as the Map keeps its open columns. */
    private final Set<Path> expanded = new HashSet<>();
    /** A lone top-level declaration with members was opened for the user (once, as the Map's column does). */
    private boolean autoExpanded;
    /** Measures labels in the rows' font, for the column's width. */
    private final Text measure = new Text();
    /** Bumped when the card's colours change: every row takes its label's colours again. */
    private long styles;

    private double width = MIN_WIDTH;
    /** {@link #update} is bringing the rows in line: their expansions refit once, after it. */
    private boolean syncing;

    private ProjectMapStructure.View view = ProjectMapStructure.View.LOADING;
    private boolean movePending;

    private boolean shown;
    private Side side = Side.RIGHT;

    /**
     * @param onReveal scrolls the card to a declaration and marks its lines (Shift+click, Shift+Enter)
     * @param onPreview opens (or brings up) the card of a declaration (a click, Enter, the menu)
     * @param menuFor a declaration's menu, as its row's in the Map's Structure column
     * @param onActivate the column was used: it is use of the card
     * @param onMoved the column moved, showed or hid, or its list scrolled (connectors must follow)
     * @param onResized the column took another width (what stands beside the card must make room)
     */
    ProjectMapCardStructure(
            ProjectMapPreview card,
            Pane host,
            Consumer<ProjectMapStructure.Node> onReveal,
            Consumer<ProjectMapStructure.Node> onPreview,
            Function<ProjectMapStructure.Node, @Nullable ContextMenu> menuFor,
            Runnable onActivate,
            Runnable onMoved,
            Runnable onResized) {
        this.card = card;
        this.host = host;
        this.onReveal = onReveal;
        this.onPreview = onPreview;
        this.menuFor = menuFor;
        this.onActivate = onActivate;
        this.onMoved = onMoved;
        this.onResized = onResized;

        column.getStyleClass().add("project-map-card-structure");
        column.getProperties().put("editora.ownsKeys", Boolean.TRUE);
        // The Structure command typed here goes back to the card's text, as typed in the card it came here.
        column.getProperties().put(KeyDispatcher.HANDLED_COMMANDS, (Predicate<String>) command -> {
            if (!ProjectMapPreview.STRUCTURE_COMMAND.equals(command)) {
                return false;
            }
            card.focusContent();
            return true;
        });
        column.setManaged(false);
        zoom.xProperty().bind(card.mapScaleProperty());
        zoom.yProperty().bind(card.mapScaleProperty());
        column.getTransforms().add(zoom);

        title.getStyleClass().add("project-map-card-structure-title");
        title.setMinWidth(0);
        title.setMaxWidth(Double.MAX_VALUE);
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        HBox.setHgrow(title, Priority.ALWAYS);
        Button close = new Button("×");
        close.getStyleClass().add("project-map-preview-button");
        MapButtonCommands.bind( // its own words: the column goes, the card stays
                column,
                close,
                "projectMap.cardClose",
                () -> tr("project.map.preview.hideStructure"),
                () -> card.setStructureShown(false));
        MapButtonCommands.stuckOn(column, card);
        HBox header = UiZoom.spacing(new HBox(title, close), 6);
        header.getStyleClass().add("project-map-card-structure-header");
        header.setAlignment(Pos.CENTER_LEFT);

        tree.setShowRoot(false);
        tree.getStyleClass().add("project-map-card-structure-tree");
        tree.setCellFactory(view -> new RowCell());
        relabel();
        tree.setAccessibleHelp(tr("project.map.cardStructure.help"));
        VBox.setVgrow(tree, Priority.ALWAYS);
        // The Map's Structure columns lean toward violet; so does this one, over an opaque background.
        Region tint = new Region();
        tint.getStyleClass().add("project-map-card-structure-tint");
        tint.setMouseTransparent(true);
        Region border = new Region();
        border.getStyleClass().add("project-map-card-structure-border");
        border.setMouseTransparent(true);
        VBox content = new VBox(header, tree);
        measure.getStyleClass().add("project-map-card-structure-measure");
        measure.setManaged(false);
        measure.setVisible(false);
        column.getChildren().setAll(tint, content, border, measure);
        // A row scrolled or expanded moves under its card's connector, which is drawn after the list's layout.
        tree.expandedItemCountProperty().addListener((obs, old, now) -> moved());
        tree.skinProperty().addListener((obs, old, skin) -> {
            if (tree.lookup(".virtual-flow") instanceof VirtualFlow<?> flow) {
                flow.positionProperty().addListener((o, was, now) -> moved());
            }
        });
        // So does one the list's own layout moves or first draws (taller rows; rows drawn after the connectors were,
        // which then started at the Map's row): once the list is laid out, they are drawn again.
        tree.needsLayoutProperty().addListener((obs, was, needs) -> {
            if (!needs) {
                moved();
            }
        });

        column.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            raise();
            onActivate.run();
        });
        // Reading the column by keyboard is use of its card as much as a press is: the card must not be the one
        // evicted when a declaration opened from here needs room.
        column.focusWithinProperty().addListener((obs, was, within) -> {
            if (within) {
                onActivate.run();
            }
        });
        column.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            onActivate.run();
            if (event.getCode() == KeyCode.ESCAPE) {
                card.setStructureShown(false);
                card.focusContent();
                event.consume();
            }
        });
        tree.addEventFilter(KeyEvent.KEY_PRESSED, this::emacsKeys);
        tree.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER && !event.isShortcutDown() && !event.isAltDown()) {
                ProjectMapStructure.Node node = selectedNode();
                if (node != null) {
                    // Enter opens the declaration's own card beside the column, as the Map's Structure column
                    // does; Shift+Enter moves the card itself to it instead (Map Structure previews).
                    (event.isShiftDown() ? onReveal : onPreview).accept(node);
                    event.consume();
                }
            }
        });
        // The pointer's menu and the Menu key's (Shift+F10) both reach the tree: the selected declaration's menu.
        tree.setOnContextMenuRequested(event -> {
            ProjectMapStructure.Node node = selectedNode();
            ContextMenu menu = node == null ? null : menuFor.apply(node);
            if (menu != null) {
                // From the keyboard it opens under the selected row, scrolled into view first.
                Point2D at = RowContextMenu.menuPoint(tree, event);
                menu.show(tree, at.getX(), at.getY());
            }
            event.consume();
        });
        // The Map's row commands fire the selected declaration's menu rows while the keyboard is in the column.
        MapButtonCommands.menu(tree, () -> {
            ProjectMapStructure.Node node = selectedNode();
            ContextMenu menu = node == null ? null : menuFor.apply(node);
            return menu == null ? null : menu.getItems();
        });
    }

    /**
     * The Structure window's Emacs moves, which the column owns as that window does ({@code editora.ownsKeys} leaves
     * them to it): Ctrl+N / Ctrl+P down and up, Ctrl+F opens a declaration or steps into it, Ctrl+B closes it or
     * steps out. The arrows are the list's own.
     */
    private void emacsKeys(KeyEvent event) {
        if (!event.isControlDown() || event.isAltDown() || event.isMetaDown() || event.isShiftDown()) {
            return;
        }
        var selection = tree.getSelectionModel();
        int rows = tree.getExpandedItemCount();
        int index = selection.getSelectedIndex();
        TreeItem<Row> item = selection.getSelectedItem();
        switch (event.getCode()) {
            case N, P -> {
                if (rows > 0) {
                    int step = event.getCode() == KeyCode.N ? 1 : -1;
                    int next = index < 0 ? 0 : Math.max(0, Math.min(rows - 1, index + step));
                    selection.select(next);
                    tree.scrollTo(Math.max(0, next - 2));
                }
            }
            case F -> {
                if (item != null && !item.isLeaf() && !item.isExpanded()) {
                    item.setExpanded(true);
                } else if (item != null && !item.isLeaf()) {
                    selection.select(index + 1);
                }
            }
            case B -> {
                if (item != null && item.isExpanded()) {
                    item.setExpanded(false);
                } else if (item != null && item.getParent() != null && item.getParent() != tree.getRoot()) {
                    selection.select(item.getParent());
                }
            }
            default -> {
                return;
            }
        }
        event.consume();
    }

    /** Names the card's file again (it was renamed): the title's tooltip and the list's spoken name. */
    void relabel() {
        Path file = card.path();
        Path fileName = file == null ? null : file.getFileName();
        String text = tr("project.map.column.structure", fileName == null ? "" : fileName.toString());
        ControlNames.tip(title, text);
        tree.setAccessibleText(text);
    }

    /**
     * The side of a card, drawn from {@code cardLeft} to {@code cardRight} in a panel {@code panelWidth} wide, that
     * has room for a column {@code width} wide: {@code preferLeft} picks which side is tried first; on the card when
     * neither has room. Pure.
     */
    static Side side(double cardLeft, double cardRight, double width, double panelWidth, boolean preferLeft) {
        return CardAttachment.side(cardLeft, cardRight, width, panelWidth, preferLeft);
    }

    @Override
    public ProjectMapPreview card() {
        return card;
    }

    /** The column's rows tie to their declaration cards from MapCards; the column itself draws no connector. */
    @Override
    public void drawConnectors(GraphicsContext g) {}

    /**
     * The rows for {@code nodes}, the top level of {@code view} or a declaration's members: one per declaration, at
     * most {@link ProjectMapStructure#MAX_ROWS} and then one saying how many were left out. The top level says why
     * it has none, and that the outline stops at the read cap when it does. Pure.
     */
    static List<Row> rows(ProjectMapStructure.View view, List<ProjectMapStructure.Node> nodes) {
        boolean top = nodes == view.roots();
        if (top
                && (view.problem() != ProjectMapStructure.Problem.NONE
                        || view.roots().isEmpty())) {
            return List.of(Row.message(
                    switch (view.problem()) {
                        case LOADING -> tr("project.map.structure.loading");
                        case UNREADABLE -> tr("project.map.structure.unreadable");
                        case NONE -> tr("project.map.structure.none");
                    }));
        }
        int shown = Math.min(nodes.size(), ProjectMapStructure.MAX_ROWS);
        List<Row> rows = new ArrayList<>(shown + 2);
        for (ProjectMapStructure.Node node : nodes.subList(0, shown)) {
            rows.add(Row.of(node));
        }
        if (nodes.size() > shown) {
            rows.add(Row.message(tr("project.map.structure.more", nodes.size() - shown)));
        }
        if (top && view.partial()) {
            rows.add(Row.message(tr("project.map.structure.partial")));
        }
        return rows;
    }

    boolean shown() {
        return shown;
    }

    /** The side the column went on when it was shown. */
    Side side() {
        return side;
    }

    /**
     * What the column takes beside the card on {@code which} side, in unzoomed units: its width and gap there,
     * nothing on the other side or while it stands over the card. Sticky notes go past it.
     */
    @Override
    public double reserved(Side which) {
        return shown && side == which && which != Side.OVER ? width + GAP : 0;
    }

    /** The column's width, unzoomed: what its longest row needs, within {@link #MIN_WIDTH}–{@link #MAX_WIDTH}. */
    double width() {
        return width;
    }

    /**
     * The width a row needs: its indent and disclosure arrow at {@code depth}, the kind's glyph, the label
     * {@code labelWidth} wide and the line number {@code lineWidth} wide, and the list's own padding and scroll bar,
     * within {@link #MIN_WIDTH}–{@link #MAX_WIDTH}. Pure.
     */
    static double fit(int depth, double labelWidth, double lineWidth) {
        // Indent 10 a level, arrow 18, glyph 16 + gap 5, gap 5, cell padding 6, list padding 4, scroll bar 14,
        // border 2, and room for a bold keyword run the measure did not see.
        double needed = UiZoom.px(depth * 10 + 18 + 21)
                + labelWidth * 1.06
                + UiZoom.px(5)
                + lineWidth
                + UiZoom.px(6)
                + UiZoom.px(4)
                + UiZoom.px(14)
                + UiZoom.px(2)
                + UiZoom.px(8);
        return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, Math.ceil(needed)));
    }

    /** The width the column's longest shown row needs, measured in the rows' font; members of closed rows do not count. */
    private double fittedWidth() {
        if (column.getScene() == null) {
            return width;
        }
        measure.applyCss();
        double[] widest = {MIN_WIDTH};
        measureRows(view.roots(), 0, widest, new int[] {0});
        return widest[0];
    }

    private void measureRows(List<ProjectMapStructure.Node> nodes, int depth, double[] widest, int[] budget) {
        for (ProjectMapStructure.Node node : nodes) {
            if (++budget[0] > ProjectMapStructure.MAX_ROWS || widest[0] >= MAX_WIDTH) {
                return; // enough measured: a huge outline must not cost a pass over every row
            }
            ProjectMapModel.Symbol symbol = node.symbol();
            measure.setText(symbol.label());
            double label = measure.getLayoutBounds().getWidth();
            measure.setText(tr("structure.line", symbol.line() + 1));
            double line = measure.getLayoutBounds().getWidth() * 10 / 12; // the line number is 10px, the label 12px
            widest[0] = Math.max(widest[0], fit(depth, label, line));
            if (expanded.contains(node.path())) {
                measureRows(node.children(), depth + 1, widest, budget);
            }
        }
    }

    /** Takes the width the rows need, and tells the card's side neighbours when it changed. */
    private void refit() {
        double fitted = fittedWidth();
        if (Math.abs(fitted - width) < 0.5) {
            return;
        }
        width = fitted;
        layout();
        onResized.run();
    }

    /** The card's text or colours changed: each row takes its label's colours from it again. */
    void restyle() {
        styles++;
        tree.refresh();
    }

    /**
     * The runs of a declaration's label, coloured as the card colours its declaration line — a whole-file card's
     * text is the file's, line for line. A declaration on a line the card does not colour (past the highlighting
     * cap) takes its kind's colour, as the Structure window does.
     */
    private List<StructureNode.SyntaxRun> runsOf(ProjectMapModel.Symbol symbol) {
        int line = card.range() == null ? symbol.line() : -1;
        return StructurePanel.labelRuns(card.editor(), line, symbol.label(), symbol.kind());
    }

    private void moved() {
        if (!shown || movePending) {
            return;
        }
        movePending = true;
        Platform.runLater(() -> {
            movePending = false;
            if (shown) {
                onMoved.run();
            }
        });
    }

    /** Sticks the column on the card, on the side with room — {@code preferLeft} first. */
    void show(boolean preferLeft) {
        show(null, preferLeft);
    }

    /**
     * Sticks the column on the card on {@code chosen} — its owner weighs the sides by what each covers —
     * or, when null, on the side with room, {@code preferLeft} first.
     */
    void show(@Nullable Side chosen, boolean preferLeft) {
        if (!shown) {
            shown = true;
            card.layoutXProperty().addListener(follow);
            card.layoutYProperty().addListener(follow);
            card.widthProperty().addListener(follow);
            card.heightProperty().addListener(follow);
            card.mapScaleProperty().addListener(follow);
            card.visibleProperty().addListener(follow);
            host.getChildren().add(column);
        }
        double scale = card.mapScale();
        double left = card.getLayoutX();
        double right = left + card.getWidth() * scale;
        width = fittedWidth();
        side = chosen != null ? chosen : side(left, right, (width + GAP) * scale, host.getWidth(), preferLeft);
        layout();
    }

    /**
     * Moves the column to the other side of its card, or onto it (the card moved, or what the side covers changed):
     * what else stands beside the card makes room again.
     */
    void setSide(Side next) {
        if (!shown || next == null || next == side) {
            return;
        }
        side = next;
        layout();
        onResized.run();
    }

    /** Where the column would be drawn on {@code which} side of its card now, {@code {x, y, w, h}} in the host's pixels. */
    double[] boundsAt(Side which) {
        double scale = card.mapScale();
        double dx = switch (which) {
            case RIGHT -> card.getWidth() + GAP;
            case LEFT -> -(width + GAP);
            case OVER -> card.getWidth() - width;
        };
        return new double[] {card.getLayoutX() + dx * scale, card.getLayoutY(), width * scale, card.getHeight() * scale
        };
    }

    /** Lists {@code view}'s declarations, keeping what was expanded and selected where it still is. */
    void update(ProjectMapStructure.View view) {
        this.view = view;
        if (!autoExpanded
                && view.problem() == ProjectMapStructure.Problem.NONE
                && !view.roots().isEmpty()) {
            autoExpanded = true;
            ProjectMapStructure.Node lone = ProjectMapStructure.loneBranch(view.roots());
            if (lone != null) {
                expanded.add(lone.path()); // most Java files: one class, its members are the point
            }
        }
        ProjectMapStructure.Node was = selectedNode();
        Path selected = was == null ? null : was.path();
        syncRows();
        Path waiting = pendingSelect;
        if (waiting != null && view.problem() != ProjectMapStructure.Problem.LOADING) {
            if (select(waiting)) {
                selected = null; // selected just now
            }
            pendingSelect = null; // not in the outline that came: nothing more to wait for
        }
        if (selected == null && tree.isFocused() && tree.getSelectionModel().isEmpty()) {
            focus(); // put there by key before the outline arrived: the first row is where reading starts
        }
        if (selected != null) {
            TreeItem<Row> item = find(tree.getRoot(), selected);
            if (item != null && tree.getSelectionModel().getSelectedItem() != item) {
                tree.getSelectionModel().select(item);
            }
        }
        if (shown) {
            refit();
        }
    }

    /** {@link #sync} from the top, with the expansions it sets left to one refit after it. */
    private void syncRows() {
        syncing = true;
        try {
            sync(tree.getRoot(), view, view.roots());
        } finally {
            syncing = false;
        }
    }

    /**
     * Brings {@code parent}'s items in line with {@code nodes}: items whose path is unchanged take the new
     * declaration in place, so an edit that only moves lines neither scrolls the list nor loses its selection.
     */
    private void sync(TreeItem<Row> parent, ProjectMapStructure.View view, List<ProjectMapStructure.Node> nodes) {
        List<Row> rows = rows(view, nodes);
        ObservableList<TreeItem<Row>> items = parent.getChildren();
        boolean same = items.size() == rows.size();
        for (int i = 0; same && i < rows.size(); i++) {
            same = samePlace(items.get(i).getValue(), rows.get(i));
        }
        if (!same) {
            List<TreeItem<Row>> built = new ArrayList<>(rows.size());
            for (Row row : rows) {
                built.add(item(row));
            }
            items.setAll(built);
        }
        for (int i = 0; i < rows.size(); i++) {
            TreeItem<Row> item = items.get(i);
            Row row = rows.get(i);
            if (!row.equals(item.getValue())) {
                item.setValue(row);
            }
            ProjectMapStructure.Node node = row.node();
            if (node != null && node.symbol().branches()) {
                sync(item, view, node.children());
                item.setExpanded(expanded.contains(node.path()));
            } else if (!item.getChildren().isEmpty()) {
                item.getChildren().clear();
            }
        }
    }

    private static boolean samePlace(Row a, Row b) {
        ProjectMapStructure.Node x = a.node();
        ProjectMapStructure.Node y = b.node();
        return x == null
                ? y == null && a.message().equals(b.message())
                : y != null && x.path().equals(y.path());
    }

    private TreeItem<Row> item(Row row) {
        TreeItem<Row> item = new TreeItem<>(row);
        item.expandedProperty().addListener((obs, was, now) -> {
            ProjectMapStructure.Node node = item.getValue().node();
            if (node == null) {
                return;
            }
            if (now) {
                expanded.add(node.path());
            } else {
                expanded.remove(node.path());
            }
            if (shown && !syncing) {
                refit(); // the rows shown changed: the column fits them again
            }
        });
        return item;
    }

    private static @Nullable TreeItem<Row> find(TreeItem<Row> parent, Path path) {
        for (TreeItem<Row> item : parent.getChildren()) {
            ProjectMapStructure.Node node = item.getValue().node();
            if (node != null && node.path().equals(path)) {
                return item;
            }
            if (node != null && path.startsWith(node.path())) {
                TreeItem<Row> below = find(item, path);
                if (below != null) {
                    return below;
                }
            }
        }
        return null;
    }

    private ProjectMapStructure.@Nullable Node selectedNode() {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        return item == null ? null : item.getValue().node();
    }

    /** Puts the column above its card, which was just raised above the others. */
    @Override
    public void raise() {
        column.toFront();
    }

    /** The column as drawn, in the host's pixels: {@code x, y, width, height}; null while it is not in sight. */
    @Override
    public double @Nullable [] bounds() {
        if (!shown || !column.isVisible()) {
            return null;
        }
        double scale = card.mapScale(); // its own box: the bounds in its parent take its shadow in too
        return new double[] {
            column.getLayoutX(), column.getLayoutY(), column.getWidth() * scale, column.getHeight() * scale
        };
    }

    /**
     * The row of the declaration at {@code path} as drawn, in the host's pixels, when it is scrolled into sight;
     * else null. A declaration card opened from the column is placed beside it.
     */
    double @Nullable [] rowBounds(Path path) {
        if (!shown || !column.isVisible()) {
            return null;
        }
        for (Node node : tree.lookupAll(".tree-cell")) {
            Row row = node instanceof RowCell cell && !cell.isEmpty() ? cell.getItem() : null;
            ProjectMapStructure.Node shownNode = row == null ? null : row.node();
            if (shownNode != null && shownNode.path().equals(path) && node.isVisible()) {
                RowCell cell = (RowCell) node;
                Bounds drawn = host.sceneToLocal(cell.localToScene(cell.getBoundsInLocal()));
                return new double[] {drawn.getMinX(), drawn.getMinY(), drawn.getWidth(), drawn.getHeight()};
            }
        }
        return null;
    }

    /** Whether the keyboard is in the column. */
    @Override
    public boolean contains(@Nullable Node node) {
        for (Node current = node; current != null; current = current.getParent()) {
            if (current == column) {
                return true;
            }
        }
        return false;
    }

    /** A declaration to select once the outline that lists it arrives (see {@link #select}). */
    private @Nullable Path pendingSelect;

    /**
     * Selects the declaration at {@code path}, expanding the rows that hold it, scrolls it into sight and puts the
     * keyboard there: a declaration card's Show in Structure (Map explore round, position 8). Before the outline is in
     * it waits for it. Whether the row was found.
     */
    boolean select(Path path) {
        for (Path holder = path.getParent(); holder != null; holder = holder.getParent()) {
            if (ProjectMapStructure.isSymbolPath(holder)) {
                expanded.add(holder);
            }
        }
        syncRows();
        if (shown) {
            refit(); // the rows expanded to reach it count now
        }
        TreeItem<Row> item = find(tree.getRoot(), path);
        if (item == null) {
            pendingSelect = path;
            return false;
        }
        pendingSelect = null;
        for (TreeItem<Row> holder = item.getParent(); holder != null; holder = holder.getParent()) {
            holder.setExpanded(true);
        }
        tree.getSelectionModel().select(item);
        int row = tree.getRow(item);
        if (row >= 0) {
            tree.scrollTo(Math.max(0, row - 2));
        }
        tree.requestFocus();
        return true;
    }

    /** Puts the keyboard on the list. */
    void focus() {
        tree.requestFocus();
        if (tree.getSelectionModel().isEmpty() && !tree.getRoot().getChildren().isEmpty()) {
            tree.getSelectionModel().selectFirst();
        }
    }

    /** The rows listed now, depth-first through what is expanded. For tests. */
    List<Row> visibleRows() {
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < tree.getExpandedItemCount(); i++) {
            TreeItem<Row> item = tree.getTreeItem(i);
            if (item != null) {
                rows.add(item.getValue());
            }
        }
        return rows;
    }

    /** Where the rows' usage counts come from (gap 11); null shows none. */
    void setUsages(@Nullable MapUsageCounts counts) {
        if (usages != counts) {
            usages = counts;
            tree.refresh();
        }
    }

    /** The counts came or went: the rows say them. */
    void usagesChanged() {
        tree.refresh();
    }

    /** The list itself. For tests. */
    TreeView<Row> tree() {
        return tree;
    }

    Region node() {
        return column;
    }

    @Override
    public void dispose() {
        if (!shown) {
            return;
        }
        shown = false;
        card.layoutXProperty().removeListener(follow);
        card.layoutYProperty().removeListener(follow);
        card.widthProperty().removeListener(follow);
        card.heightProperty().removeListener(follow);
        card.mapScaleProperty().removeListener(follow);
        card.visibleProperty().removeListener(follow);
        zoom.xProperty().unbind();
        zoom.yProperty().unbind();
        host.getChildren().remove(column);
        onMoved.run();
    }

    /** Follows the card: beside its edge on the column's side, as tall as the card, at the card's zoom. */
    private void layout() {
        if (!shown) {
            return;
        }
        double scale = card.mapScale();
        double dx = switch (side) {
            case RIGHT -> card.getWidth() + GAP;
            case LEFT -> -(width + GAP);
            case OVER -> card.getWidth() - width;
        };
        column.resize(width, card.getHeight());
        column.relocate(card.getLayoutX() + dx * scale, card.getLayoutY());
        column.setVisible(card.isVisible());
        onMoved.run();
    }

    /** A declaration's row: its kind's glyph, its label and its line, as the Map's Structure column draws it. */
    private final class RowCell extends TreeCell<Row> {
        /** The label's runs, coloured as the card colours them; cut at the far edge when the column is too narrow. */
        private final HBox name = new HBox();

        private final Label line = new Label();
        /** How many times the declaration is used, before its line (gap 11). */
        private final Label uses = new Label();

        private final HBox box = UiZoom.spacing(new HBox(name, uses, line), 5);
        private final Rectangle nameClip = new Rectangle();
        private @Nullable String kind;
        private boolean hasKind;
        /** What the runs were built for: the row and the card's colours then. */
        private @Nullable Row shownRow;

        private long shownStyles = -1;

        private final Tooltip tip = ControlNames.tooltip();

        RowCell() {
            getStyleClass().add("project-map-card-structure-row");
            // As wide as the list, never wider: a long signature is cut short, its line still in sight.
            setPrefWidth(0);
            name.getStyleClass().add("project-map-card-structure-name");
            name.setMinWidth(0);
            name.setAlignment(Pos.CENTER_LEFT);
            nameClip.widthProperty().bind(name.widthProperty());
            nameClip.heightProperty().bind(name.heightProperty());
            name.setClip(nameClip); // the line number follows the name, as in the Structure window
            line.getStyleClass().add("project-map-card-structure-line");
            line.setMinWidth(Region.USE_PREF_SIZE);
            uses.getStyleClass().addAll("project-map-card-structure-line", "project-map-usages");
            uses.setMinWidth(Region.USE_PREF_SIZE);
            uses.managedProperty().bind(uses.visibleProperty());
            box.setAlignment(Pos.CENTER_LEFT);
            addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
                Row row = isEmpty() ? null : getItem();
                ProjectMapStructure.Node node = row == null ? null : row.node();
                if (event.getButton() != MouseButton.PRIMARY
                        || event.getClickCount() != 1
                        || !event.isStillSincePress()
                        || node == null
                        || onDisclosure(event)) {
                    return;
                }
                (event.isShiftDown() ? onReveal : onPreview).accept(node);
                event.consume();
            });
        }

        private boolean onDisclosure(MouseEvent event) {
            Node disclosure = getDisclosureNode();
            if (disclosure == null || !disclosure.isVisible()) {
                return false;
            }
            for (Node current = event.getPickResult().getIntersectedNode();
                    current != null;
                    current = current.getParent()) {
                if (current == disclosure) {
                    return true;
                }
                if (current == this) {
                    return false;
                }
            }
            return false;
        }

        @Override
        protected void updateItem(Row item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
                pseudoClassStateChanged(MESSAGE, false);
                setTooltip(null);
                shownRow = null;
                return;
            }
            ProjectMapStructure.Node node = item.node();
            pseudoClassStateChanged(MESSAGE, node == null);
            if (node == null) {
                setText(item.message());
                setGraphic(null);
                setTooltip(null);
                shownRow = null;
                return;
            }
            setText(null);
            ProjectMapModel.Symbol symbol = node.symbol();
            if (!hasKind || !Objects.equals(kind, symbol.kind())) {
                hasKind = true;
                kind = symbol.kind();
                Node icon = StructureIcons.forKind(kind);
                icon.getStyleClass().add("project-map-card-structure-icon");
                box.getChildren().setAll(icon, name, uses, line);
            }
            if (item != shownRow || shownStyles != styles) {
                // Rebuilt only when the row or the card's colours changed: a selection change runs this again
                // from layout, after the CSS pass, and fresh runs would paint unstyled for a frame.
                shownRow = item;
                shownStyles = styles;
                List<Text> runs = new ArrayList<>();
                for (StructureNode.SyntaxRun run : runsOf(symbol)) {
                    Text text = new Text(run.text());
                    // `text` + the token classes are what syntax.css and every editor theme colour, as in an editor.
                    text.getStyleClass()
                            .addAll(
                                    run.styles().isEmpty()
                                            ? List.of("project-map-card-structure-plain")
                                            : List.of("project-map-card-structure-run", "text"));
                    text.getStyleClass().addAll(run.styles());
                    runs.add(text);
                }
                name.getChildren().setAll(runs);
                name.applyCss();
            }
            line.setText(tr("structure.line", symbol.line() + 1));
            MapUsageCounts counts = usages;
            Integer count = counts == null ? null : counts.count(symbol.file(), symbol.line());
            int marks = counts == null ? 0 : counts.markers(symbol.file(), symbol.line());
            String glyphs = MapUsageCounts.glyphs(marks); // ↑ overrides, ↓ overridden (round 3, item 4)
            String countText = count == null ? "" : MapUsageCounts.text(count);
            uses.setVisible(count != null || marks != 0);
            uses.setText(glyphs.isEmpty() ? countText : countText.isEmpty() ? glyphs : glyphs + " " + countText);
            pseudoClassStateChanged(UNUSED, count != null && count == 0);
            String tipText = count == null ? symbol.label() : symbol.label() + " · " + countText;
            String marked = MapUsageCounts.markersText(marks);
            tip.setText(marked.isEmpty() ? tipText : tipText + " · " + marked);
            setTooltip(tip);
            setGraphic(box);
        }
    }

    private static final PseudoClass MESSAGE = PseudoClass.getPseudoClass("message");
    /** A declaration nothing uses (gap 11). */
    private static final PseudoClass UNUSED = PseudoClass.getPseudoClass("unused");
}
