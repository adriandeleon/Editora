package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpAgentRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.UiZoom;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's sessions sidebar (docs/ade-ui-design.md, "Layout"): every chat in the session catalog, grouped by
 * project folder, each row with its status glyph (its own shape and colour, ACC-05), its title — bold while unread —
 * and when it was used, by which agent. Pinned chats lead their group. A filter box narrows the list (FIND-03);
 * archived chats show only when asked.
 *
 * <p>Keys in the list (KBD-13): Enter opens, F2 renames, Delete archives (or, for an archived chat, deletes it after
 * asking), the Menu key or Shift+F10 opens the row menu (MENU-09), and typing goes to the filter box. FX thread.
 */
final class AdeSessionList extends VBox {

    /** The chords the list keeps from the keymap ({@link KeyDispatcher#CLAIMED_KEYS}): F2 renames the chat. */
    static final Set<String> CLAIMED_KEYS = Set.of("f2");

    /** What the list's rows and keys do. */
    interface Actions {
        /** {@code record} is selected: the middle column shows it (or {@code null}: nothing). */
        void selected(@Nullable SessionRecord record);

        /** Opens {@code record}: its chat resumes when it is not running. */
        void open(SessionRecord record);

        void rename(SessionRecord record);

        void archive(SessionRecord record, boolean archived);

        void delete(SessionRecord record);

        void togglePin(SessionRecord record);

        void toggleUnread(SessionRecord record);

        void newSession();
    }

    /** A row of the list: a project's heading or a chat. */
    sealed interface Row permits Group, Item {}

    /** A project's heading: {@code folder} as the catalog keeps it, {@code name} as shown. */
    record Group(String folder, String name) implements Row {}

    /** A chat. */
    record Item(SessionRecord record) implements Row {}

    private final Actions actions;
    private final TextField filter = new TextField();
    private final ListView<Row> list = new ListView<>();
    private final CheckBox archived = new CheckBox(tr("ade.sessions.showArchived"));
    private final Label empty = new Label(tr("ade.sessions.none"));
    private List<SessionRecord> records = List.of();
    private boolean refilling;
    /**
     * The chat selected before the filter or the archived view hid it: still the chat shown, and selected again once
     * the list shows it (ADE review 2026-12, L2). Null when nothing is hidden.
     */
    private @Nullable String hiddenSelection;

    AdeSessionList(Actions actions, @Nullable String newSessionChord) {
        this.actions = actions;
        getStyleClass().add("ade-session-list");
        setAccessibleRole(AccessibleRole.PARENT);
        setAccessibleText(tr("ade.sessions"));

        Label heading = new Label(tr("ade.sessions"));
        heading.getStyleClass().add("ade-column-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button add = new Button(tr("ade.session.new.button"));
        add.getStyleClass().addAll("flat", "ade-new-session");
        String tip = newSessionChord == null
                ? tr("command.agent.newSession")
                : tr("ade.session.new.tooltip", newSessionChord);
        ControlNames.tip(add, tip);
        add.setAccessibleText(tip);
        add.setOnAction(e -> actions.newSession());
        HBox top = UiZoom.spacing(new HBox(heading, spacer, add), 6);
        top.setAlignment(Pos.CENTER_LEFT);

        filter.setPromptText(tr("ade.sessions.filter"));
        filter.setAccessibleText(tr("ade.sessions.filter"));
        filter.getStyleClass().add("ade-session-filter");
        filter.textProperty().addListener((o, was, now) -> refill());
        filter.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.DOWN || e.getCode() == KeyCode.ENTER) {
                list.requestFocus();
                if (list.getSelectionModel().getSelectedIndex() < 0) {
                    move(1);
                }
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE && !filter.getText().isEmpty()) {
                filter.clear();
                e.consume();
            }
        });

        list.getStyleClass().add("ade-sessions");
        list.setAccessibleText(tr("ade.sessions"));
        list.setCellFactory(v -> new Cell());
        list.setPlaceholder(empty);
        empty.getStyleClass().add("ade-placeholder");
        empty.setWrapText(true);
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> {
            if (refilling) {
                return;
            }
            hiddenSelection = null; // the user chose: the hidden chat is no longer the one to come back to
            if (now instanceof Group) {
                // A heading is not a chat: step over it, the way the arrow was going.
                int at = list.getSelectionModel().getSelectedIndex();
                int from = was == null ? -1 : list.getItems().indexOf(was);
                move(at > from ? 1 : -1);
                return;
            }
            actions.selected(now instanceof Item item ? item.record() : null);
        });
        // Tab into a list with no chat selected: the keyboard's place is the first chat, not a project heading, and
        // app.css outlines it from the keyboard (smoke F1; Pauta 6.2.0 visible focus).
        list.focusedProperty().addListener((o, was, now) -> {
            if (now && list.getSelectionModel().isEmpty()) {
                focusFirstChat();
            }
        });
        list.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        // F2 renames here, though most keymaps bind it (Rename Symbol, Next Problem): the window's key dispatcher
        // would otherwise take it before the list sees it.
        list.getProperties().put(KeyDispatcher.CLAIMED_KEYS, CLAIMED_KEYS);
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                SessionRecord r = selected();
                if (r != null) {
                    actions.open(r);
                }
            }
        });
        ContextMenu menu = new ContextMenu();
        // JavaFX shows no menu that has no rows yet (ContextMenu.show returns at once), so the rows are made as the
        // menu is asked for, before the list shows it; an empty menu filled only on showing never opened.
        list.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, e -> fillMenu(menu));
        menu.setOnShowing(e -> fillMenu(menu));
        list.setContextMenu(menu);
        RowContextMenu.anchor(list, menu); // the Menu key and Shift+F10 open it at the selected row (MENU-09)
        VBox.setVgrow(list, Priority.ALWAYS);

        archived.getStyleClass().add("ade-show-archived");
        archived.selectedProperty().addListener((o, was, now) -> refill());

        getChildren().addAll(top, filter, list, archived);
        UiZoom.spacing(this, 6);
        UiZoom.padding(this, 8);
    }

    /** Shows the archived chats too, or hides them again: the Show archived box, as {@code ade.showArchived}. */
    void toggleArchived() {
        archived.setSelected(!archived.isSelected());
    }

    /** Shows {@code all}, the catalog's chats as they are now, keeping the selection. */
    void setRecords(List<SessionRecord> all) {
        records = List.copyOf(all);
        refill();
    }

    /** The chat selected, or {@code null}. */
    @Nullable
    SessionRecord selected() {
        return list.getSelectionModel().getSelectedItem() instanceof Item item ? item.record() : null;
    }

    /** Selects the chat {@code id} when the list shows it; true when it does. */
    boolean select(String id) {
        List<Row> items = list.getItems();
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof Item item && item.record().id().equals(id)) {
                list.getSelectionModel().select(i);
                list.scrollTo(i);
                return true;
            }
        }
        return false;
    }

    /** Selects no chat (the split view's focused side shows none). */
    void clearSelection() {
        list.getSelectionModel().clearSelection();
    }

    /** Moves the selection to the next ({@code step} 1) or previous (-1) chat, over the headings. */
    void move(int step) {
        List<Row> items = list.getItems();
        if (items.isEmpty()) {
            return;
        }
        int at = list.getSelectionModel().getSelectedIndex();
        int i = at;
        for (int n = 0; n < items.size(); n++) {
            i = Math.floorMod(i + step, items.size());
            if (items.get(i) instanceof Item) {
                list.getSelectionModel().select(i);
                list.scrollTo(i);
                return;
            }
        }
    }

    /** Moves the list's keyboard focus (not its selection) to the first chat row, if any. */
    private void focusFirstChat() {
        List<Row> items = list.getItems();
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof Item) {
                list.getFocusModel().focus(i);
                return;
            }
        }
    }

    /** The row the list's keyboard focus is on, -1 for none (tests). */
    int focusedIndex() {
        return list.getFocusModel().getFocusedIndex();
    }

    /** Puts the keyboard in the list. */
    void focusList() {
        list.requestFocus();
    }

    /** The rows shown, for tests. */
    List<Row> rows() {
        return List.copyOf(list.getItems());
    }

    /** Whether archived chats are listed. */
    boolean showsArchived() {
        return archived.isSelected();
    }

    private void refill() {
        SessionRecord keep = selected();
        String keepId = keep != null ? keep.id() : hiddenSelection;
        List<Row> rows = rows(records, filter.getText(), archived.isSelected());
        boolean gone = false;
        refilling = true;
        try {
            list.getItems().setAll(rows);
            empty.setText(records.isEmpty() ? tr("ade.sessions.none") : tr("ade.sessions.noMatch"));
            hiddenSelection = null;
            if (keepId != null && !select(keepId)) {
                list.getSelectionModel().clearSelection();
                if (records.stream().anyMatch(r -> r.id().equals(keepId))) {
                    hiddenSelection = keepId; // only filtered out: the middle column keeps showing it
                } else {
                    gone = true; // deleted from the catalog
                }
            }
        } finally {
            refilling = false;
        }
        SessionRecord now = selected();
        boolean restored = keep == null && keepId != null && now != null;
        if (gone || restored || (keep != null && now != null && !now.equals(keep))) {
            actions.selected(now); // the chat went from the catalog, came back into view, or changed
        }
    }

    /**
     * The rows for {@code all}: the chats {@code filter} matches (title, folder or branch, any case), archived ones only
     * when {@code withArchived}, grouped by project folder — the group used last first — with pinned chats first in
     * their group, then the newest. Pure.
     */
    static List<Row> rows(List<SessionRecord> all, @Nullable String filter, boolean withArchived) {
        String needle = filter == null ? "" : filter.strip().toLowerCase(Locale.ROOT);
        Map<String, List<SessionRecord>> groups = new LinkedHashMap<>();
        List<SessionRecord> sorted = new ArrayList<>(all);
        sorted.sort(SessionCatalog.RECENT_FIRST);
        for (SessionRecord r : sorted) {
            if (r.archived() != withArchived || !matches(r, needle)) {
                continue;
            }
            groups.computeIfAbsent(r.projectFolder(), k -> new ArrayList<>()).add(r);
        }
        List<Row> out = new ArrayList<>();
        groups.forEach((folder, chats) -> {
            out.add(new Group(folder, folderName(folder)));
            chats.sort(
                    Comparator.comparing((SessionRecord r) -> !r.pinned()).thenComparing(SessionCatalog.RECENT_FIRST));
            chats.forEach(r -> out.add(new Item(r)));
        });
        return out;
    }

    private static boolean matches(SessionRecord r, String needle) {
        if (needle.isEmpty()) {
            return true;
        }
        return r.title().toLowerCase(Locale.ROOT).contains(needle)
                || r.projectFolder().toLowerCase(Locale.ROOT).contains(needle)
                || (r.branch() != null && r.branch().toLowerCase(Locale.ROOT).contains(needle));
    }

    /** A project folder as a heading: its last name; a chat with no folder is under "No project". Pure. */
    static String folderName(String folder) {
        if (folder.isBlank()) {
            return tr("ade.sessions.noProject");
        }
        try {
            Path name = Path.of(folder).getFileName();
            return name == null ? folder : name.toString();
        } catch (RuntimeException e) {
            return folder;
        }
    }

    /** The glyph that says what a chat is doing: its own shape for each state (ACC-05). Pure. */
    static String glyph(SessionRecord.Status status) {
        return switch (status) {
            case WORKING -> "◌";
            case NEEDS_YOU -> "!";
            case DONE -> "✓";
            case FAILED -> "⊗";
            case IDLE -> "";
        };
    }

    /** A chat row's second line: pinned, its branch, how long ago it was used, and its agent. Pure. */
    static String detail(SessionRecord r, long nowMillis) {
        StringBuilder out = new StringBuilder();
        if (r.pinned()) {
            out.append(tr("ade.session.pinned")).append(" · ");
        }
        if (r.branch() != null && !r.branch().isBlank()) {
            out.append("⎇ ").append(r.branch()).append(" · ");
        }
        out.append(AgentCoordinator.relativeTimeLabel(r.updatedAt() / 1000, nowMillis / 1000))
                .append(" · ")
                .append(AcpAgentRegistry.from(r.agentId()).displayName());
        return out.toString();
    }

    private void onKey(KeyEvent e) {
        SessionRecord r = selected();
        KeyCode code = e.getCode();
        boolean plain = !e.isControlDown() && !e.isAltDown() && !e.isMetaDown();
        if (code == KeyCode.ENTER && plain && r != null) {
            actions.open(r);
            e.consume();
        } else if (code == KeyCode.F2 && plain && r != null) {
            actions.rename(r);
            e.consume();
        } else if ((code == KeyCode.DELETE || code == KeyCode.BACK_SPACE) && plain && r != null) {
            if (r.archived()) {
                actions.delete(r);
            } else {
                actions.archive(r, true);
            }
            e.consume();
        } else if (plain && !e.isShiftDown() && (code == KeyCode.UP || code == KeyCode.DOWN)) {
            move(code == KeyCode.DOWN ? 1 : -1); // over the headings
            e.consume();
        } else if (plain
                && !e.getText().isEmpty()
                && Character.isLetterOrDigit(e.getText().charAt(0))) {
            filter.requestFocus(); // type-to-filter: the key goes to the filter box
            filter.appendText(e.getText());
            e.consume();
        }
    }

    private void fillMenu(ContextMenu menu) {
        menu.getItems().clear();
        SessionRecord r = selected();
        if (r == null) {
            MenuItem add = MenuChords.tag(new MenuItem(tr("command.agent.newSession")), AdeSessions.NEW_SESSION);
            add.setOnAction(e -> actions.newSession());
            menu.getItems().add(add);
            return;
        }
        MenuItem open = MenuChords.tag(new MenuItem(tr("ade.session.open")), AdeSessions.OPEN_SESSION);
        open.setOnAction(e -> actions.open(r));
        MenuItem rename = MenuChords.tag(new MenuItem(tr("ade.session.rename")), AdeSessions.RENAME_SESSION);
        rename.setOnAction(e -> actions.rename(r));
        MenuItem pin = MenuChords.tag(
                new MenuItem(tr(r.pinned() ? "ade.session.unpin" : "ade.session.pin")), AdeSessions.TOGGLE_PIN);
        pin.setOnAction(e -> actions.togglePin(r));
        MenuItem unread = MenuChords.tag(
                new MenuItem(tr(r.unread() ? "ade.session.markRead" : "ade.session.markUnread")),
                AdeSessions.TOGGLE_UNREAD);
        unread.setOnAction(e -> actions.toggleUnread(r));
        MenuItem archive = MenuChords.tag(
                new MenuItem(tr(r.archived() ? "ade.session.unarchive" : "ade.session.archive")),
                AdeSessions.ARCHIVE_SESSION);
        archive.setOnAction(e -> actions.archive(r, !r.archived()));
        menu.getItems().addAll(open, rename, pin, unread, new SeparatorMenuItem(), archive);
        if (r.archived()) {
            MenuItem delete = MenuChords.tag(new MenuItem(tr("ade.session.delete")), AdeSessions.DELETE_SESSION);
            delete.setOnAction(e -> actions.delete(r));
            menu.getItems().add(delete);
        }
    }

    /** A heading or a chat row. */
    private static final class Cell extends ListCell<Row> {
        private final Label status = new Label();
        private final Label title = new Label();
        private final Label sub = new Label();
        private final VBox text = new VBox(title, sub);
        private final HBox row = new HBox(status, text);
        private final Label group = new Label();

        Cell() {
            status.getStyleClass().add("ade-session-status");
            status.setMinWidth(Region.USE_PREF_SIZE);
            title.getStyleClass().add("ade-session-title");
            title.setTextOverrun(OverrunStyle.ELLIPSIS);
            title.setMinWidth(0);
            sub.getStyleClass().add("ade-session-detail");
            sub.setTextOverrun(OverrunStyle.ELLIPSIS);
            sub.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            text.setMinWidth(0);
            UiZoom.spacing(row, 8);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("ade-session-row");
            group.getStyleClass().add("ade-session-group");
            setPrefWidth(0); // a long title ends in "…": no row is wider than the list
        }

        @Override
        protected void updateItem(@Nullable Row item, boolean emptyRow) {
            super.updateItem(item, emptyRow);
            getStyleClass().removeAll("ade-session-group-cell");
            if (emptyRow || item == null) {
                setGraphic(null);
                setText(null);
                setAccessibleText(null);
                return;
            }
            setText(null);
            if (item instanceof Group g) {
                group.setText(g.name());
                getStyleClass().add("ade-session-group-cell");
                setGraphic(group);
                setAccessibleText(tr("ade.sessions.group", g.name()));
                return;
            }
            SessionRecord r = ((Item) item).record();
            status.setText(glyph(r.status()));
            status.getStyleClass().removeIf(c -> c.startsWith("ade-status-"));
            status.getStyleClass()
                    .add("ade-status-"
                            + r.status().name().toLowerCase(Locale.ROOT).replace('_', '-'));
            title.setText(r.title().isBlank() ? tr("ade.session.untitled") : r.title());
            title.getStyleClass().remove("ade-session-unread");
            if (r.unread()) {
                title.getStyleClass().add("ade-session-unread");
            }
            sub.setText(detail(r, System.currentTimeMillis()));
            setGraphic(row);
            setAccessibleText(tr(
                    "ade.session.accessible",
                    title.getText(),
                    tr("ade.status." + r.status().name().toLowerCase(Locale.ROOT)),
                    sub.getText()));
        }
    }
}
