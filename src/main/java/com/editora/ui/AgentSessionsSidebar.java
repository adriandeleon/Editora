package com.editora.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.config.AgentSessionHistory;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The AI Agent panel's Chats column: this project's chats, newest first, the one open marked. A click (or Enter)
 * reopens one; its menu (or F2 and Delete) renames or deletes it; the field above filters by words in the titles.
 * "All chats…" under an empty list opens the picker over every project's. It shows by itself when the panel is wide
 * (the agent layout) and is toggled from the panel's header.
 */
final class AgentSessionsSidebar extends VBox {

    /** What the column's choices do. */
    interface Actions {
        void open(AgentSessionHistory.Entry entry);

        void rename(AgentSessionHistory.Entry entry);

        void delete(AgentSessionHistory.Entry entry);

        /** The picker over every project's chats. */
        void allChats();

        /** Whether {@code entry} ran in a worktree of its own (an {@code agent/…} branch): it can be merged. */
        default boolean inWorktree(AgentSessionHistory.Entry entry) {
            return false;
        }

        /** The words of the merge row for a worktree chat ("Merge into main"). */
        default String mergeLabel(AgentSessionHistory.Entry entry) {
            return tr("agent.chats.merge", "");
        }

        /** Commits a worktree chat's changes and merges its branch into this window's. */
        default void merge(AgentSessionHistory.Entry entry) {}

        /** Closes a worktree chat's window and removes its worktree (asking first). */
        default void removeWorktree(AgentSessionHistory.Entry entry) {}

        /** Starts a chat in a new worktree of its own. */
        default void newInWorktree() {}

        /** Opens the ADE on this window's project: the heading's "N in ADE" (docs/ade-projects.md, section 5). */
        default void openInAde() {}
    }

    /** The column's width. */
    static final double WIDTH = 220;

    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");

    private final TextField search = new TextField();
    private final ListView<AgentSessionHistory.Entry> list = new ListView<>();
    private final Label empty = new Label();
    private final Hyperlink allChats = new Hyperlink(tr("agent.chats.all"));
    /** "N in ADE": the ADE's chats in this window's project; opens the ADE on it. Hidden when there are none. */
    private final Hyperlink inAde = new Hyperlink();

    private List<AgentSessionHistory.Entry> entries = List.of();
    private @Nullable String current;
    private Actions actions = new Actions() {
        @Override
        public void open(AgentSessionHistory.Entry entry) {}

        @Override
        public void rename(AgentSessionHistory.Entry entry) {}

        @Override
        public void delete(AgentSessionHistory.Entry entry) {}

        @Override
        public void allChats() {}
    };
    private Function<AgentSessionHistory.Entry, String> detail = e -> "";

    AgentSessionsSidebar() {
        getStyleClass().add("agent-chats");
        UiZoom.spacing(this, 4);
        setMinWidth(WIDTH);
        setPrefWidth(WIDTH);
        setMaxWidth(WIDTH);

        Label title = new Label(tr("agent.chats.title"));
        title.getStyleClass().add("agent-chats-title");
        inAde.getStyleClass().add("agent-chats-in-ade");
        inAde.setOnAction(e -> actions.openInAde());
        inAde.setMinWidth(Region.USE_PREF_SIZE);
        inAde.managedProperty().bind(inAde.visibleProperty());
        setInAde(0);
        Region titleGap = new Region();
        HBox.setHgrow(titleGap, Priority.ALWAYS);
        HBox heading = new HBox(title, titleGap, inAde);
        heading.setAlignment(Pos.CENTER_LEFT);
        search.setPromptText(tr("agent.chats.search"));
        search.setAccessibleText(tr("agent.chats.search"));
        search.getStyleClass().add("agent-chats-search");
        search.textProperty().addListener((obs, was, now) -> show());
        search.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.DOWN && !list.getItems().isEmpty()) {
                list.requestFocus();
                list.getSelectionModel().selectFirst();
                e.consume();
            }
        });

        list.getStyleClass().add("agent-chats-list");
        list.setAccessibleText(tr("agent.chats.title"));
        list.setCellFactory(v -> new Cell());
        RowContextMenu.install(list); // the Menu key and Shift+F10 open the selected row's menu
        list.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            AgentSessionHistory.Entry chosen = list.getSelectionModel().getSelectedItem();
            if (chosen == null) {
                return;
            }
            switch (e.getCode()) {
                case ENTER -> actions.open(chosen);
                case F2 -> actions.rename(chosen);
                case DELETE, BACK_SPACE -> actions.delete(chosen);
                default -> {
                    return;
                }
            }
            e.consume();
        });
        VBox.setVgrow(list, Priority.ALWAYS);

        empty.getStyleClass().add("agent-chats-empty");
        empty.setWrapText(true);
        allChats.getStyleClass().add("agent-chats-all");
        allChats.setOnAction(e -> actions.allChats());
        VBox emptyBox = UiZoom.spacing(new VBox(empty, allChats), 2);
        emptyBox.setAlignment(Pos.TOP_LEFT);
        emptyBox.visibleProperty().bind(javafx.beans.binding.Bindings.isEmpty(list.getItems()));
        emptyBox.managedProperty().bind(emptyBox.visibleProperty());
        list.visibleProperty().bind(emptyBox.visibleProperty().not());
        list.managedProperty().bind(list.visibleProperty());

        workspaceTitle.getStyleClass().add("agent-chats-title");
        workspace.getStyleClass().add("agent-workspace");
        UiZoom.spacing(workspace, 0);
        workspaceTitle.visibleProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(workspace.getChildren()));
        workspaceTitle.managedProperty().bind(workspaceTitle.visibleProperty());

        javafx.scene.control.Button inWorktree = new javafx.scene.control.Button(tr("agent.chats.newInWorktree"));
        inWorktree.getStyleClass().addAll("flat", "small", "agent-chats-new-worktree");
        inWorktree.setMaxWidth(Double.MAX_VALUE);
        inWorktree.setOnAction(e -> actions.newInWorktree());
        CommandTips.name(inWorktree, "agent.newChatInWorktree");

        getChildren().addAll(heading, search, inWorktree, list, emptyBox, workspaceTitle, workspace);
        show();
    }

    private final Label workspaceTitle = new Label(tr("agent.workspace.title"));
    private final VBox workspace = new VBox();

    /**
     * The Workspace links under the chats: each opens its tool window beside the chat, and shows what it holds now.
     * Rebuilt only when what they say changed.
     */
    void setWorkspaceLinks(List<AgentPanel.WorkspaceLink> links) {
        List<String> said = links.stream()
                .map(l -> l.id() + "\t" + l.label() + "\t" + l.count())
                .toList();
        if (said.equals(workspace.getUserData())) {
            // Same rows: only the actions may be new.
            for (int i = 0; i < links.size(); i++) {
                Button b = (Button) workspace.getChildren().get(i);
                Runnable open = links.get(i).open();
                b.setOnAction(e -> open.run());
            }
            return;
        }
        workspace.setUserData(said);
        workspace.getChildren().clear();
        for (AgentPanel.WorkspaceLink l : links) {
            Label name = new Label(l.label());
            name.getStyleClass().add("agent-workspace-name");
            Label count = new Label(l.count());
            count.getStyleClass().add("agent-workspace-count");
            count.setMinWidth(Region.USE_PREF_SIZE);
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            HBox row = new HBox(name, gap, count);
            row.setAlignment(Pos.CENTER_LEFT);
            Button b = new Button();
            b.setGraphic(row);
            b.getStyleClass().addAll("flat", "agent-workspace-link");
            b.setMaxWidth(Double.MAX_VALUE);
            row.prefWidthProperty().bind(b.widthProperty().subtract(16));
            b.setAccessibleText(l.count().isEmpty() ? l.label() : l.label() + ", " + l.count());
            b.setOnAction(e -> l.open().run());
            workspace.getChildren().add(b);
        }
    }

    /** The Workspace links' names, as shown (tests). */
    List<String> workspaceLinks() {
        return workspace.getChildren().stream()
                .map(n -> ((Button) n).getAccessibleText())
                .toList();
    }

    /** Opens the Workspace link at {@code index} (tests). */
    void openWorkspaceLink(int index) {
        ((Button) workspace.getChildren().get(index)).fire();
    }

    void setActions(Actions actions) {
        this.actions = actions;
    }

    /** Shows "N in ADE" for {@code count} chats of this window's project in the ADE; none hides it. */
    void setInAde(int count) {
        inAde.setVisible(count > 0);
        String said = tr("agent.chats.inAde", count);
        if (!said.equals(inAde.getText())) {
            inAde.setText(said);
            ControlNames.tip(inAde, tr("agent.chats.inAdeTip", count));
            inAde.setAccessibleText(tr("agent.chats.inAdeTip", count));
        }
    }

    /** The "N in ADE" link (tests): shown when the ADE has chats in this window's project. */
    Hyperlink inAdeLink() {
        return inAde;
    }

    /** The second line of a chat's row: when it was used, and which agent ran it. */
    void setDetail(Function<AgentSessionHistory.Entry, String> detail) {
        this.detail = detail;
        list.refresh();
    }

    /** The second line of {@code entry}'s row (tests). */
    String detailOf(AgentSessionHistory.Entry entry) {
        return detail.apply(entry);
    }

    /** The chats to list (this project's); shown newest first, filtered by the search field. */
    void setEntries(List<AgentSessionHistory.Entry> entries) {
        this.entries = List.copyOf(entries);
        show();
    }

    /** The chat open in the panel, marked in the list; null for none. */
    void setCurrent(@Nullable String sessionId) {
        if (!Objects.equals(current, sessionId)) {
            current = sessionId;
            list.refresh();
        }
    }

    /**
     * Agent: Next Chat ({@code delta} 1) / Previous Chat (-1): opens the chat below or above the selected row (the
     * last one stepped to or clicked), else the open one, in the list as shown (newest first, filtered); from a new
     * chat, Next opens the newest. A worktree chat opens in its own window and this one's open chat stays, so the
     * selection is what moves. False when there is none.
     */
    boolean step(int delta) {
        AgentSessionHistory.Entry selected = list.getSelectionModel().getSelectedItem();
        AgentSessionHistory.Entry to =
                neighbour(list.getItems(), selected != null ? selected.sessionId() : current, delta);
        if (to == null) {
            return false;
        }
        list.getSelectionModel().select(to);
        list.scrollTo(to);
        actions.open(to);
        return true;
    }

    /**
     * Pure: the row {@code delta} away from the one whose session is {@code current} in {@code rows}; from none
     * (a new chat, or one filtered out), the first row going down and none going up. Null past either end.
     */
    static AgentSessionHistory.@Nullable Entry neighbour(
            List<AgentSessionHistory.Entry> rows, @Nullable String current, int delta) {
        int at = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).sessionId().equals(current)) {
                at = i;
                break;
            }
        }
        int to = at < 0 ? (delta > 0 ? 0 : -1) : at + delta;
        return to < 0 || to >= rows.size() ? null : rows.get(to);
    }

    /** The rows shown now. */
    List<AgentSessionHistory.Entry> shown() {
        return List.copyOf(list.getItems());
    }

    ListView<AgentSessionHistory.Entry> list() {
        return list;
    }

    TextField search() {
        return search;
    }

    private void show() {
        List<AgentSessionHistory.Entry> rows = filter(entries, search.getText());
        list.getItems().setAll(rows);
        empty.setText(entries.isEmpty() ? tr("agent.chats.none") : tr("agent.chats.noMatch"));
    }

    /**
     * {@code entries} newest first, keeping those whose title holds every word of {@code query} (any case). Pure.
     */
    static List<AgentSessionHistory.Entry> filter(List<AgentSessionHistory.Entry> entries, @Nullable String query) {
        String[] words = query == null
                ? new String[0]
                : query.toLowerCase(Locale.ROOT).strip().split("\\s+");
        List<AgentSessionHistory.Entry> out = new ArrayList<>();
        for (AgentSessionHistory.Entry e : entries) {
            String label = AgentCoordinator.displayLabel(e).toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String w : words) {
                all &= w.isEmpty() || label.contains(w);
            }
            if (all) {
                out.add(e);
            }
        }
        out.sort(Comparator.comparingLong(AgentSessionHistory.Entry::updatedAt).reversed());
        return out;
    }

    private final class Cell extends ListCell<AgentSessionHistory.Entry> {
        private final Label title = new Label();
        private final Label sub = new Label();
        private final VBox box = new VBox(title, sub);
        private final ContextMenu menu = new ContextMenu();
        private final MenuItem merge = new MenuItem();
        private final MenuItem removeTree = new MenuItem(tr("agent.chats.removeWorktree"));
        private final javafx.scene.control.SeparatorMenuItem worktreeLine =
                new javafx.scene.control.SeparatorMenuItem();

        Cell() {
            title.getStyleClass().add("agent-chat-title");
            title.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            sub.getStyleClass().add("agent-chat-detail");
            box.getStyleClass().add("agent-chat-row");
            // A long title ends in "…" inside the column: no row is wider than the list, so no sideways scroll.
            setPrefWidth(0);
            title.setMinWidth(0);
            sub.setMinWidth(0);
            sub.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            MenuItem open = new MenuItem(tr("agent.chats.open"));
            open.setOnAction(e -> act(actions::open));
            MenuItem rename = new MenuItem(tr("agent.chats.rename"));
            rename.setOnAction(e -> act(actions::rename));
            MenuItem delete = new MenuItem(tr("agent.chats.delete"));
            delete.setOnAction(e -> act(actions::delete));
            merge.setOnAction(e -> act(actions::merge));
            removeTree.setOnAction(e -> act(actions::removeWorktree));
            menu.getItems().addAll(open, rename, delete, worktreeLine, merge, removeTree);
            setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && getItem() != null) {
                    actions.open(getItem());
                }
            });
        }

        private void act(java.util.function.Consumer<AgentSessionHistory.Entry> action) {
            AgentSessionHistory.Entry e = getItem();
            if (e != null) {
                action.accept(e);
            }
        }

        @Override
        protected void updateItem(AgentSessionHistory.@Nullable Entry item, boolean emptyCell) {
            super.updateItem(item, emptyCell);
            if (emptyCell || item == null) {
                setGraphic(null);
                setContextMenu(null);
                pseudoClassStateChanged(CURRENT, false);
                setAccessibleText(null);
                return;
            }
            title.setText(AgentCoordinator.displayLabel(item));
            sub.setText(detail.apply(item));
            boolean tree = actions.inWorktree(item);
            merge.setText(actions.mergeLabel(item));
            merge.setVisible(tree);
            removeTree.setVisible(tree);
            worktreeLine.setVisible(tree);
            setGraphic(box);
            setContextMenu(menu);
            boolean isCurrent = item.sessionId().equals(current);
            pseudoClassStateChanged(CURRENT, isCurrent);
            String second = sub.getText();
            setAccessibleText(title.getText()
                    + (second == null || second.isBlank() ? "" : ", " + second)
                    + (isCurrent ? ", " + tr("agent.chats.currentChat") : ""));
        }
    }
}
