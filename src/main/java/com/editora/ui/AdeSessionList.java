package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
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
 * lifecycle (Needs you, Working, Ready to merge, Done; decision 8 in docs/ade-plan.md) or by project folder, each row with its status glyph (its own shape and colour, ACC-05), its title — bold while unread —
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

        /** The user switched how the list groups its chats: the choice is kept. */
        default void sortChanged(Sort sort) {}
    }

    /** How the list groups its chats (decision 8, docs/ade-plan.md). */
    enum Sort {
        /** By lifecycle: Needs you, Working, Ready to merge, Done. */
        STATUS,
        /** By project folder, the folder used last first. */
        PROJECT;

        /** The setting's value for this sort. */
        String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The sort a setting names; {@link #PROJECT} (the default) for anything else. Pure. */
        static Sort of(@Nullable String id) {
            return "status".equals(id) ? STATUS : PROJECT;
        }
    }

    /** A lifecycle group of the status sort, in the order the list shows them. */
    enum Lifecycle {
        /** Waiting on an answer, or failed: either wants you. */
        NEEDS_YOU("ade.sessions.lifecycle.needsYou"),
        /** A turn is running. */
        WORKING("ade.sessions.lifecycle.working"),
        /** Done, on a worktree branch with commits its base does not have. */
        READY_TO_MERGE("ade.sessions.lifecycle.readyToMerge"),
        /** Done, stopped, or not started. */
        DONE("ade.sessions.lifecycle.done");

        final String key;

        Lifecycle(String key) {
            this.key = key;
        }
    }

    /** A row of the list: a heading (a project's or a lifecycle group's) or a chat. */
    sealed interface Row permits Group, Item {}

    /**
     * A heading: a project's ({@code folder} as the catalog keeps it, {@code lifecycle} null) or, sorted by status, a
     * lifecycle group's ({@code folder} empty). {@code name} as shown.
     */
    record Group(String folder, String name, @Nullable Lifecycle lifecycle) implements Row {
        Group(String folder, String name) {
            this(folder, name, null);
        }
    }

    /** A chat. */
    record Item(SessionRecord record) implements Row {}

    private final Actions actions;
    private final TextField filter = new TextField();
    private final ListView<Row> list = new ListView<>();
    private final CheckBox archived = new CheckBox(tr("ade.sessions.showArchived"));
    private final Label empty = new Label(tr("ade.sessions.none"));
    private final Button sortButton = new Button();
    private List<SessionRecord> records = List.of();
    private Sort sort = Sort.PROJECT;
    /** The chats that are ready to merge (done, with unmerged commits), by id: worked out off the FX thread. */
    private Set<String> readyToMerge = Set.of();
    /** The chats whose folder's trust question is open: they wait on you though their record says otherwise (S9). */
    private Set<String> asking = Set.of();

    private boolean refilling;
    /**
     * The chat selected before the filter or the archived view hid it: still the chat shown, and selected again once
     * the list shows it (ADE review 2026-12, L2). Null when nothing is hidden.
     */
    private @Nullable String hiddenSelection;

    /** The New session button. */
    private final Button add = new Button(tr("ade.session.new.button"));

    AdeSessionList(Actions actions, @Nullable String newSessionChord) {
        this.actions = actions;
        getStyleClass().add("ade-session-list");
        setAccessibleRole(AccessibleRole.PARENT);
        setAccessibleText(tr("ade.sessions"));

        Label heading = new Label(tr("ade.sessions"));
        heading.getStyleClass().add("ade-column-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        add.getStyleClass().addAll("flat", "ade-new-session");
        setNewSessionChord(newSessionChord);
        add.setOnAction(e -> actions.newSession());
        // An icon, its meaning in the tooltip and accessible name: "By status" beside "Sessions" and "New session"
        // cut all three short at the sidebar's default width (M6 check S4).
        sortButton.setGraphic(Icons.sort());
        sortButton.getStyleClass().addAll("flat", "ade-session-sort");
        sortButton.setOnAction(e -> toggleSort());
        showSort();
        HBox top = UiZoom.spacing(new HBox(heading, spacer, sortButton, add), 6);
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
        list.addEventFilter(KeyEvent.KEY_TYPED, this::onTyped);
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

    /** Groups the list by status or by project, keeping the selection. */
    void setSort(Sort next) {
        if (next != sort) {
            sort = next;
            showSort();
            refill();
        }
    }

    /** Flips the list between the status and the project grouping; {@code sortChanged} keeps the choice. */
    void toggleSort() {
        setSort(sort == Sort.STATUS ? Sort.PROJECT : Sort.STATUS);
        actions.sortChanged(sort);
    }

    /** A chat's title as the ADE shows it: its own, or Untitled. */
    static String titleOf(SessionRecord r) {
        return r.title().isBlank() ? tr("ade.session.untitled") : r.title();
    }

    /** How the list groups its chats. */
    Sort sort() {
        return sort;
    }

    /**
     * The New session button's tooltip and accessible name say {@code chord}, or none; set again on a keymap change
     * (TBAR-03, M6 Pauta check P15).
     */
    void setNewSessionChord(@Nullable String chord) {
        String tip = chord == null ? tr("command.agent.newSession") : tr("ade.session.new.tooltip", chord);
        ControlNames.tip(add, tip);
        add.setAccessibleText(tip);
    }

    /** The sort button says how the list is grouped now; its tooltip and name say what a press does. */
    private void showSort() {
        String tip = tr(sort == Sort.STATUS ? "ade.sessions.sort.toProject" : "ade.sessions.sort.toStatus");
        Icons.name(sortButton, tip);
    }

    /** The chats that are ready to merge now, by id; the list regroups when the status sort shows them. */
    void setReadyToMerge(Set<String> ids) {
        if (!ids.equals(readyToMerge)) {
            readyToMerge = Set.copyOf(ids);
            if (sort == Sort.STATUS) {
                refill();
            }
        }
    }

    /**
     * The chats waiting on the answer to their folder's trust question, by id. That question is a dialog, not part of
     * the record, so the list shows them as waiting on you until it is answered (M6 check S9).
     */
    void setAsking(Set<String> ids) {
        if (!ids.equals(asking)) {
            asking = Set.copyOf(ids);
            refill();
        }
    }

    /** The status a row shows for {@code r}: waiting on you while its trust question is open, else its own. */
    SessionRecord.Status shownStatus(SessionRecord r) {
        return asking.contains(r.id()) ? SessionRecord.Status.NEEDS_YOU : r.status();
    }

    /** The chats shown, in the list's order (headings left out). */
    List<SessionRecord> shownChats() {
        List<SessionRecord> out = new ArrayList<>();
        for (Row row : list.getItems()) {
            if (row instanceof Item item) {
                out.add(item.record());
            }
        }
        return out;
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
        List<Row> rows = rows(records, filter.getText(), archived.isSelected(), sort, readyToMerge, asking);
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
        return rows(all, filter, withArchived, Sort.PROJECT, Set.of());
    }

    /**
     * The rows for {@code all}, grouped by {@code sort}. By project as {@link #rows(List, String, boolean)}; by status
     * in the lifecycle groups that have chats, in {@link Lifecycle}'s order ({@code ready}: the ids of the chats
     * ready to merge), with pinned chats first in their group, then the newest. Pure.
     */
    static List<Row> rows(
            List<SessionRecord> all, @Nullable String filter, boolean withArchived, Sort sort, Set<String> ready) {
        return rows(all, filter, withArchived, sort, ready, Set.of());
    }

    /** As {@link #rows(List, String, boolean, Sort, Set)}, with {@code asking} in Needs you (see {@link #setAsking}). */
    static List<Row> rows(
            List<SessionRecord> all,
            @Nullable String filter,
            boolean withArchived,
            Sort sort,
            Set<String> ready,
            Set<String> asking) {
        if (sort == Sort.PROJECT) {
            return byProject(all, filter, withArchived);
        }
        String needle = filter == null ? "" : filter.strip().toLowerCase(Locale.ROOT);
        Map<Lifecycle, List<SessionRecord>> groups = new EnumMap<>(Lifecycle.class);
        for (SessionRecord r : all) {
            if (r.archived() == withArchived && matches(r, needle)) {
                Lifecycle stage = asking.contains(r.id()) ? Lifecycle.NEEDS_YOU : lifecycleOf(r, ready);
                groups.computeIfAbsent(stage, k -> new ArrayList<>()).add(r);
            }
        }
        List<Row> out = new ArrayList<>();
        groups.forEach((stage, chats) -> {
            out.add(new Group("", tr(stage.key), stage));
            chats.sort(
                    Comparator.comparing((SessionRecord r) -> !r.pinned()).thenComparing(SessionCatalog.RECENT_FIRST));
            chats.forEach(r -> out.add(new Item(r)));
        });
        return out;
    }

    /**
     * The lifecycle group {@code r} is in: Needs you while it waits on an answer or failed, Working while a turn runs,
     * Ready to merge when it is done and {@code ready} has it, else Done. Pure.
     */
    static Lifecycle lifecycleOf(SessionRecord r, Set<String> ready) {
        return switch (r.status()) {
            case NEEDS_YOU, FAILED -> Lifecycle.NEEDS_YOU;
            case WORKING -> Lifecycle.WORKING;
            case DONE -> ready.contains(r.id()) ? Lifecycle.READY_TO_MERGE : Lifecycle.DONE;
            case IDLE -> Lifecycle.DONE;
        };
    }

    private static List<Row> byProject(List<SessionRecord> all, @Nullable String filter, boolean withArchived) {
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
        }
    }

    /**
     * Type-to-filter: a character typed in the list goes to the filter box, and the focus with it. Done on KEY_TYPED,
     * not KEY_PRESSED: moved on the press, the focus took the typed event that follows to the filter too, so "smoke"
     * came out "ssmoke" (M6 check S14).
     */
    private void onTyped(KeyEvent e) {
        String c = e.getCharacter();
        if (e.isControlDown()
                || e.isAltDown()
                || e.isMetaDown()
                || c.isEmpty()
                || c.equals(KeyEvent.CHAR_UNDEFINED)
                || Character.isISOControl(c.charAt(0))
                || Character.isWhitespace(c.charAt(0))) {
            return;
        }
        filter.requestFocus();
        filter.appendText(c);
        filter.end();
        e.consume();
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
            menu.getItems().add(ListRowCommands.danger(delete)); // MENU-12 (M6 audit P8); Archive can be undone
        }
    }

    /** A heading or a chat row. */
    private final class Cell extends ListCell<Row> {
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
                setAccessibleText(tr(g.lifecycle() == null ? "ade.sessions.group" : "ade.sessions.stage", g.name()));
                return;
            }
            SessionRecord r = ((Item) item).record();
            SessionRecord.Status shown = shownStatus(r);
            status.setText(glyph(shown));
            status.getStyleClass().removeIf(c -> c.startsWith("ade-status-"));
            status.getStyleClass()
                    .add("ade-status-" + shown.name().toLowerCase(Locale.ROOT).replace('_', '-'));
            title.setText(titleOf(r));
            title.getStyleClass().remove("ade-session-unread");
            if (r.unread()) {
                title.getStyleClass().add("ade-session-unread");
            }
            sub.setText(detail(r, System.currentTimeMillis()));
            setGraphic(row);
            // Unread is said, not only drawn bold; pinned is in the second line (M6 check P6, Pauta ACC-02).
            setAccessibleText(tr(
                    r.unread() ? "ade.session.accessibleUnread" : "ade.session.accessible",
                    title.getText(),
                    tr("ade.status." + shown.name().toLowerCase(Locale.ROOT)),
                    sub.getText()));
        }
    }
}
