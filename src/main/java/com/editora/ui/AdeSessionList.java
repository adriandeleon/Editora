package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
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
import com.editora.config.PathDisplay;
import com.editora.config.Project;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.UiZoom;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's sessions sidebar (docs/ade-ui-design.md, "Layout"; docs/ade-projects.md): a tree of the IDE's projects
 * with every chat of the session catalog under the project it belongs to ({@link AdeProjects}). Chats waiting on you
 * are lifted into Needs you on top, across projects; the IDE's projects with no chat and no open window wait under a
 * collapsed All projects; folders that are no project are under Other folders, and chats with no folder under No
 * project. Each chat row has its status glyph (its own shape and colour, ACC-05), its title — bold while unread — and
 * when it was used, by which agent; pinned chats lead their project. Headings fold, and the folds are kept in
 * {@code ade-state.json}. A filter box narrows the list by title, folder, branch or project name (FIND-03); archived
 * chats show only when asked. The status grouping (decision 8 in docs/ade-plan.md) is still offered.
 *
 * <p>Keys in the list (KBD-13): Enter opens a chat or folds a heading, F2 renames, Delete archives (or, for an
 * archived chat, deletes it after asking), Up and Down step over open headings, Left and Right fold and unfold one,
 * the Menu key or Shift+F10 opens the row menu (MENU-09), and typing goes to the filter box. FX thread.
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

        /** New session in {@code group}'s project or folder: its +, or New Session Here on it. */
        default void newSessionIn(Group group) {}

        /** Opens {@code group}'s project or folder in an IDE window. */
        default void openInIde(Group group) {}

        /** Adds {@code group}'s folder to the IDE's projects (an Other folders heading). */
        default void addAsProject(Group group) {}

        /** A heading was folded or unfolded: the folds are kept in {@code ade-state.json}. */
        default void foldsChanged() {}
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

    /** What a heading heads (docs/ade-projects.md, section 1). */
    enum Kind {
        /** The chats waiting on you or failed, from every project; it never folds. */
        NEEDS_YOU(false),
        /** One of the IDE's projects. */
        PROJECT(true),
        /** The IDE's projects with no chat in the list and no open IDE window; folded until asked. */
        ALL_PROJECTS(true),
        /** The title over the folders that are no project; it never folds. */
        OTHER_FOLDERS(false),
        /** A folder chats work in that is no IDE project. */
        FOLDER(true),
        /** The chats with no folder. */
        NO_PROJECT(true),
        /** A lifecycle group of the status sort; it never folds. */
        STAGE(false);

        /** Whether the heading folds (Left and Right, its chevron, its menu's Collapse or Expand). */
        final boolean folds;

        Kind(boolean folds) {
            this.folds = folds;
        }
    }

    /** A row of the list: a heading or a chat. */
    sealed interface Row permits Group, Item {}

    /**
     * A heading. {@code key} names it among the folds ({@code p:<project id>}, {@code f:<folder>}, {@code none},
     * {@code all}); {@code name} as shown; {@code count} the chats under it (the projects, for All projects);
     * {@code projectId} the IDE project's id for a project's; {@code folder} the project's root or the folder,
     * {@code ""} for the others; {@code nested} for a project listed under All projects; {@code lifecycle} for a
     * group of the status sort.
     */
    record Group(
            Kind kind,
            String key,
            String name,
            int count,
            boolean collapsed,
            @Nullable String projectId,
            String folder,
            boolean nested,
            @Nullable Lifecycle lifecycle)
            implements Row {

        /** A heading of a kind that never folds. */
        static Group title(Kind kind, String name, int count) {
            return new Group(kind, kind.name(), name, count, false, null, "", false, null);
        }
    }

    /** A chat; {@code place} names its project or folder when it is listed apart from them (Needs you). */
    record Item(SessionRecord record, @Nullable String place) implements Row {
        Item(SessionRecord record) {
            this(record, null);
        }
    }

    /**
     * The catalog's chats placed under the IDE's projects: each chat's project by record id (absent: none), worked out
     * once per catalog or project-list change and kept while the filter, the folds or the archived view change.
     * {@code open} names the projects an IDE window shows.
     */
    record Placed(
            List<SessionRecord> records, Map<String, Project> projectOf, List<Project> projects, Set<String> open) {

        static final Placed EMPTY = new Placed(List.of(), Map.of(), List.of(), Set.of());

        @Nullable
        Project of(SessionRecord r) {
            return projectOf.get(r.id());
        }
    }

    /** Places {@code records} under {@code matcher}'s projects: one {@link AdeProjects} look-up per chat. Pure. */
    static Placed place(List<SessionRecord> records, AdeProjects.Matcher matcher, Set<String> open) {
        Map<String, Project> of = new HashMap<>();
        for (SessionRecord r : records) {
            Project p = matcher.projectOf(r.projectFolder());
            if (p != null) {
                of.put(r.id(), p);
            }
        }
        return new Placed(List.copyOf(records), Map.copyOf(of), matcher.projects(), Set.copyOf(open));
    }

    private final Actions actions;
    private final TextField filter = new TextField();
    private final ListView<Row> list = new ListView<>();
    private final CheckBox archived = new CheckBox(tr("ade.sessions.showArchived"));
    private final Label empty = new Label(tr("ade.sessions.none"));
    private final Button sortButton = new Button();
    private List<SessionRecord> records = List.of();
    /** The IDE's projects as last given, resolved for matching: made again only when they change. */
    private AdeProjects.Matcher matcher = new AdeProjects.Matcher(List.of());
    /** The ids of the projects an IDE window shows. */
    private Set<String> openProjects = Set.of();
    /** The chats placed under the projects: worked out on a catalog or project-list change, never per row. */
    private Placed placed = Placed.EMPTY;
    /** How many times the chats were placed (tests: once per change). */
    private int placings;
    /** The folded headings, by key; All projects is folded unless {@link #allProjectsOpen}. */
    private final Set<String> collapsed = new HashSet<>();

    private boolean allProjectsOpen;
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
            if (now instanceof Group) {
                // A heading is no chat: the middle column keeps what it shows, and the chat stays the one to select
                // again if the list hides it (a fold of its own project).
                if (was instanceof Item item) {
                    hiddenSelection = item.record().id();
                }
                return;
            }
            hiddenSelection = null; // the user chose: the hidden chat is no longer the one to come back to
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
                } else if (list.getSelectionModel().getSelectedItem() instanceof Group g && g.kind().folds) {
                    toggle(g); // a heading folds on a double-click, as Enter does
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
        placed = place(records, matcher, openProjects);
        placings++;
        refill();
    }

    /**
     * Shows the chats under {@code projects}, the IDE's project list, with {@code open} (project ids) shown in an IDE
     * window: the chats are placed again only when either changed. Keeps the selection.
     */
    void setProjects(List<Project> projects, Set<String> open) {
        boolean listChanged = !projects.equals(matcher.projects());
        if (!listChanged && open.equals(openProjects)) {
            return;
        }
        if (listChanged) {
            matcher = new AdeProjects.Matcher(projects);
        }
        openProjects = Set.copyOf(open);
        placed = place(records, matcher, openProjects);
        placings++;
        refill();
    }

    /** How many times the chats were placed under the projects (tests: once per catalog or project-list change). */
    int placings() {
        return placings;
    }

    /** The IDE project chat {@code r} belongs to, as last placed; {@code null} for an other folder or none. */
    @Nullable
    Project projectOf(SessionRecord r) {
        return placed.of(r);
    }

    /** The IDE's projects as last given, in their own order. */
    List<Project> projects() {
        return matcher.projects();
    }

    /** The folded headings' keys: what {@code ade-state.json} keeps, with {@link #allProjectsOpen}. */
    List<String> collapsedKeys() {
        return collapsed.stream().sorted().toList();
    }

    /** Whether All projects is unfolded. */
    boolean allProjectsOpen() {
        return allProjectsOpen;
    }

    /** Folds the headings {@code keys} name (as {@code ade-state.json} kept them), and opens All projects or not. */
    void setFolds(Collection<String> keys, boolean allOpen) {
        collapsed.clear();
        collapsed.addAll(keys);
        allProjectsOpen = allOpen;
        refill();
    }

    /** Folds {@code group} when it is open, else unfolds it. Nothing for a heading that does not fold. */
    void toggle(Group group) {
        setCollapsed(group, !group.collapsed());
    }

    /**
     * Folds ({@code fold}) or unfolds {@code group}. The heading keeps the selection when it had it, and takes it when
     * the fold hides the chat chosen under it.
     */
    void setCollapsed(Group group, boolean fold) {
        if (!group.kind().folds || group.nested() || group.collapsed() == fold) {
            return;
        }
        if (group.kind() == Kind.ALL_PROJECTS) {
            allProjectsOpen = !fold;
        } else if (fold) {
            collapsed.add(group.key());
        } else {
            collapsed.remove(group.key());
        }
        boolean headingSelected = list.getSelectionModel().getSelectedItem() instanceof Group g
                && g.key().equals(group.key());
        SessionRecord inside = selected();
        refill();
        if (headingSelected || (inside != null && fold && groupOf(inside).key().equals(group.key()))) {
            selectGroup(group.key());
        }
        actions.foldsChanged();
    }

    /** Selects the heading {@code key} names, when the list shows it; true when it does. */
    boolean selectGroup(String key) {
        List<Row> items = list.getItems();
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof Group g && g.key().equals(key)) {
                list.getSelectionModel().select(i);
                list.getFocusModel().focus(i);
                list.scrollTo(i);
                return true;
            }
        }
        return false;
    }

    /**
     * The heading the keyboard's row belongs to: the heading itself, else the chat's project, folder or No project
     * (for a chat lifted into Needs you, its own project's). {@code null} for no row, or a heading of no project.
     */
    @Nullable
    Group focusedGroup() {
        int at = list.getFocusModel().getFocusedIndex();
        Row row = at >= 0 && at < list.getItems().size() ? list.getItems().get(at) : null;
        if (row instanceof Group g) {
            return g.kind() == Kind.PROJECT || g.kind() == Kind.FOLDER || g.kind() == Kind.NO_PROJECT ? g : null;
        }
        return row instanceof Item item ? groupOf(item.record()) : null;
    }

    /**
     * Whether the list has the keys on a project's or folder's heading: New session from it puts the keys in First
     * prompt.
     */
    boolean headingFocused() {
        int at = list.getFocusModel().getFocusedIndex();
        return list.isFocused()
                && at >= 0
                && at < list.getItems().size()
                && list.getItems().get(at) instanceof Group g
                && g.kind().folds
                && g.kind() != Kind.ALL_PROJECTS;
    }

    /**
     * Every project's and folder's heading in the sidebar's order, as if none were folded and All projects open, no
     * filter typed: the New session dialog's Project combo lists them so (docs/ade-projects.md, section 3). One tree
     * build, per dialog opened.
     */
    List<Group> headings() {
        List<Group> out = new ArrayList<>();
        for (Row row : tree(placed, null, false, asking, Set.of(), true)) {
            if (row instanceof Group g && (g.kind() == Kind.PROJECT || g.kind() == Kind.FOLDER)) {
                out.add(g);
            }
        }
        return out;
    }

    /** The heading chat {@code r} is listed under in the project tree (its count and fold not filled in). */
    Group groupOf(SessionRecord r) {
        Project p = placed.of(r);
        String folder = r.projectFolder();
        if (p != null) {
            return projectGroup(p, 0, false, false);
        }
        if (folder.isBlank()) {
            return new Group(
                    Kind.NO_PROJECT, NO_PROJECT_KEY, tr("ade.sessions.noProject"), 0, false, null, "", false, null);
        }
        return new Group(Kind.FOLDER, folderKey(folder), folderLabel(folder), 0, false, null, folder, false, null);
    }

    private static Group projectGroup(Project p, int count, boolean collapsed, boolean nested) {
        return new Group(Kind.PROJECT, projectKey(p), p.name(), count, collapsed, p.id(), p.root(), nested, null);
    }

    /** The fold key of project {@code p}'s heading. */
    static String projectKey(Project p) {
        return "p:" + p.id();
    }

    /** The fold key of an other folder's heading. */
    static String folderKey(String folder) {
        return "f:" + folder;
    }

    /** The fold key of No project. */
    static final String NO_PROJECT_KEY = "none";

    /** The fold key of All projects (folded unless {@link #allProjectsOpen}). */
    static final String ALL_PROJECTS_KEY = "all";

    /** The chat selected, or {@code null}. */
    @Nullable
    SessionRecord selected() {
        return list.getSelectionModel().getSelectedItem() instanceof Item item ? item.record() : null;
    }

    /**
     * Selects the chat {@code id}, unfolding the heading it is under when that hides it; true when the list shows it
     * (the filter or the archived view may still hide it).
     */
    boolean select(String id) {
        if (selectShown(id)) {
            return true;
        }
        if (sort == Sort.PROJECT) {
            for (SessionRecord r : records) {
                if (r.id().equals(id) && collapsed.remove(groupOf(r).key())) {
                    refill();
                    actions.foldsChanged();
                    return selectShown(id);
                }
            }
        }
        return false;
    }

    /** Selects the chat {@code id} when the list shows it now, unfolding nothing; true when it does. */
    private boolean selectShown(String id) {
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

    /**
     * Moves the selection to the next ({@code step} 1) or previous (-1) chat, over the open headings: a folded heading,
     * or one with no chat row under it, is a stop of its own, the only way to reach its project.
     */
    void move(int step) {
        List<Row> items = list.getItems();
        if (items.isEmpty()) {
            return;
        }
        int at = list.getSelectionModel().getSelectedIndex();
        int i = at;
        for (int n = 0; n < items.size(); n++) {
            i = Math.floorMod(i + step, items.size());
            if (isStop(items, i)) {
                list.getSelectionModel().select(i);
                list.scrollTo(i);
                return;
            }
        }
    }

    /** Whether Up and Down stop at row {@code i}: a chat, or a heading that folds and shows no chat under it. Pure. */
    static boolean isStop(List<Row> rows, int i) {
        Row row = rows.get(i);
        if (row instanceof Item) {
            return true;
        }
        Group g = (Group) row;
        return g.kind().folds && (g.collapsed() || i + 1 >= rows.size() || !(rows.get(i + 1) instanceof Item));
    }

    /** Moves the list's keyboard focus (not its selection) to the first chat row, else the first stop, if any. */
    private void focusFirstChat() {
        List<Row> items = list.getItems();
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof Item) {
                list.getFocusModel().focus(i);
                return;
            }
        }
        for (int i = 0; i < items.size(); i++) {
            if (isStop(items, i)) {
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
        String keepGroup = list.getSelectionModel().getSelectedItem() instanceof Group g ? g.key() : null;
        List<Row> rows = sort == Sort.PROJECT
                ? tree(placed, filter.getText(), archived.isSelected(), asking, collapsed, allProjectsOpen)
                : rows(records, filter.getText(), archived.isSelected(), sort, readyToMerge, asking);
        boolean gone = false;
        refilling = true;
        try {
            list.getItems().setAll(rows);
            empty.setText(records.isEmpty() ? tr("ade.sessions.none") : tr("ade.sessions.noMatch"));
            hiddenSelection = null;
            if (keepGroup != null) {
                // A heading was selected: it keeps the selection, and the chat shown stays the one to come back to.
                if (!selectGroup(keepGroup)) {
                    list.getSelectionModel().clearSelection();
                }
                if (keepId != null) {
                    if (records.stream().anyMatch(r -> r.id().equals(keepId))) {
                        hiddenSelection = keepId;
                    } else {
                        gone = true;
                    }
                }
            } else if (keepId != null && !selectShown(keepId)) {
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
        boolean restored = keep == null && keepGroup == null && keepId != null && now != null;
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
            return tree(
                    place(all, new AdeProjects.Matcher(List.of()), Set.of()),
                    filter,
                    withArchived,
                    asking,
                    Set.of(),
                    false);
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
            out.add(new Group(Kind.STAGE, stage.name(), tr(stage.key), chats.size(), false, null, "", false, stage));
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

    /** A heading's chats while the tree is made: the project or folder, and the latest activity under it. */
    private static final class Bucket {
        final @Nullable Project project;
        final String folder;
        final List<SessionRecord> chats = new ArrayList<>();
        int count;
        long activity;

        Bucket(@Nullable Project project, String folder) {
            this.project = project;
            this.folder = folder;
        }
    }

    /**
     * The project tree for {@code placed} (docs/ade-projects.md, section 1), the chats {@code filter} matches (title,
     * folder, branch or project name, any case: a project whose name matches shows all its chats), archived ones only
     * when {@code withArchived}:
     *
     * <ol>
     *   <li><b>Needs you</b>: the chats waiting on you or failed ({@code asking}: those whose trust question is open),
     *       from every project, each naming its project; never folded, so a waiting chat is never hidden;
     *   <li>the projects in use, those with chats here or an open IDE window, the newest activity first and an open one
     *       first at equal activity, each with its other chats, pinned first, then the newest;
     *   <li><b>All projects (N)</b>: the IDE's other projects, by name, folded unless {@code allOpen} or filtering;
     *   <li><b>Other folders</b>: a heading per folder that is no project, the newest activity first;
     *   <li><b>No project</b>: the chats with no folder.
     * </ol>
     *
     * A heading whose key is in {@code collapsed} lists no chat, unless a filter is typed. A heading's count is all its
     * chats here, those lifted into Needs you too. The archived view has no Needs you and no project without chats.
     * Pure.
     */
    static List<Row> tree(
            Placed placed,
            @Nullable String filter,
            boolean withArchived,
            Set<String> asking,
            Set<String> collapsed,
            boolean allOpen) {
        String needle = filter == null ? "" : filter.strip().toLowerCase(Locale.ROOT);
        boolean filtering = !needle.isEmpty();
        List<SessionRecord> needsYou = new ArrayList<>();
        Map<String, Bucket> buckets = new LinkedHashMap<>();
        for (SessionRecord r : placed.records()) {
            if (r.archived() != withArchived) {
                continue;
            }
            Project p = placed.of(r);
            if (!matches(r, needle) && !(p != null && nameMatches(p, needle))) {
                continue;
            }
            String folder = r.projectFolder();
            String key = p != null ? projectKey(p) : folder.isBlank() ? NO_PROJECT_KEY : folderKey(folder);
            Bucket b = buckets.computeIfAbsent(key, k -> new Bucket(p, folder));
            b.count++;
            b.activity = Math.max(b.activity, r.updatedAt());
            if (!withArchived && wantsYou(r, asking)) {
                needsYou.add(r);
            } else {
                b.chats.add(r);
            }
        }
        List<Row> out = new ArrayList<>();
        if (!needsYou.isEmpty()) {
            out.add(Group.title(Kind.NEEDS_YOU, tr("ade.sessions.needsYou"), needsYou.size()));
            needsYou.sort(IN_GROUP);
            for (SessionRecord r : needsYou) {
                Project p = placed.of(r);
                out.add(new Item(r, p != null ? p.name() : placeOf(r.projectFolder())));
            }
        }

        // The projects in use: with chats here, or (not in the archived view) open in an IDE window.
        List<Bucket> inUse = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (Bucket b : buckets.values()) {
            if (b.project != null) {
                inUse.add(b);
                used.add(b.project.id());
            }
        }
        for (Project p : placed.projects()) {
            if (!withArchived
                    && !used.contains(p.id())
                    && placed.open().contains(p.id())
                    && (!filtering || nameMatches(p, needle))) {
                inUse.add(new Bucket(p, p.root()));
                used.add(p.id());
            }
        }
        inUse.sort(Comparator.comparingLong((Bucket b) -> -b.activity)
                .thenComparing(b -> !placed.open().contains(projectIdOf(b)))
                .thenComparing(b -> nameOf(b).toLowerCase(Locale.ROOT)));
        for (Bucket b : inUse) {
            Project p = b.project;
            if (p != null) {
                addGroup(out, projectGroup(p, b.count, shut(projectKey(p), collapsed, filtering), false), b);
            }
        }

        if (!withArchived) {
            List<Project> rest = new ArrayList<>();
            for (Project p : placed.projects()) {
                if (!used.contains(p.id()) && (!filtering || nameMatches(p, needle))) {
                    rest.add(p);
                }
            }
            if (!rest.isEmpty()) {
                rest.sort(Comparator.comparing((Project p) -> p.name().toLowerCase(Locale.ROOT)));
                boolean open = allOpen || filtering;
                out.add(new Group(
                        Kind.ALL_PROJECTS,
                        ALL_PROJECTS_KEY,
                        tr("ade.sessions.allProjects", rest.size()),
                        rest.size(),
                        !open,
                        null,
                        "",
                        false,
                        null));
                if (open) {
                    for (Project p : rest) {
                        out.add(projectGroup(p, 0, false, true));
                    }
                }
            }
        }

        List<Bucket> folders = new ArrayList<>();
        int inFolders = 0;
        for (Bucket b : buckets.values()) {
            if (b.project == null && !b.folder.isBlank()) {
                folders.add(b);
                inFolders += b.count;
            }
        }
        if (!folders.isEmpty()) {
            folders.sort(Comparator.comparingLong((Bucket b) -> -b.activity));
            out.add(Group.title(Kind.OTHER_FOLDERS, tr("ade.sessions.otherFolders"), inFolders));
            for (Bucket b : folders) {
                String key = folderKey(b.folder);
                addGroup(
                        out,
                        new Group(
                                Kind.FOLDER,
                                key,
                                folderLabel(b.folder),
                                b.count,
                                shut(key, collapsed, filtering),
                                null,
                                b.folder,
                                false,
                                null),
                        b);
            }
        }

        Bucket none = buckets.get(NO_PROJECT_KEY);
        if (none != null) {
            addGroup(
                    out,
                    new Group(
                            Kind.NO_PROJECT,
                            NO_PROJECT_KEY,
                            tr("ade.sessions.noProject"),
                            none.count,
                            shut(NO_PROJECT_KEY, collapsed, filtering),
                            null,
                            "",
                            false,
                            null),
                    none);
        }
        return out;
    }

    /** Pinned chats first, then the newest: the order in every heading. */
    private static final Comparator<SessionRecord> IN_GROUP =
            Comparator.comparing((SessionRecord r) -> !r.pinned()).thenComparing(SessionCatalog.RECENT_FIRST);

    private static void addGroup(List<Row> out, Group heading, Bucket b) {
        out.add(heading);
        if (!heading.collapsed()) {
            b.chats.sort(IN_GROUP);
            for (SessionRecord r : b.chats) {
                out.add(new Item(r));
            }
        }
    }

    private static boolean shut(String key, Set<String> collapsed, boolean filtering) {
        return !filtering && collapsed.contains(key);
    }

    private static String projectIdOf(Bucket b) {
        Project p = b.project;
        return p == null ? "" : p.id();
    }

    private static String nameOf(Bucket b) {
        Project p = b.project;
        return p == null ? b.folder : p.name();
    }

    private static boolean nameMatches(Project p, String needle) {
        return !needle.isEmpty() && p.name().toLowerCase(Locale.ROOT).contains(needle);
    }

    /** Whether {@code r} waits on you: an answer or a look at a failed turn, or its folder's trust question. Pure. */
    static boolean wantsYou(SessionRecord r, Set<String> asking) {
        return asking.contains(r.id())
                || r.status() == SessionRecord.Status.NEEDS_YOU
                || r.status() == SessionRecord.Status.FAILED;
    }

    /** Where a chat of no project works, as a Needs you row names it: its folder's last name, or No project. */
    private static String placeOf(String folder) {
        return folderName(folder);
    }

    /** An other folder as its heading says it: the path, with the home folder as {@code ~}. Pure. */
    static String folderLabel(String folder) {
        return PathDisplay.collapseHome(folder);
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
        Row row = list.getSelectionModel().getSelectedItem();
        KeyCode code = e.getCode();
        boolean plain = !e.isControlDown() && !e.isAltDown() && !e.isMetaDown();
        if (plain && !e.isShiftDown() && row instanceof Group g && g.kind().folds) {
            boolean handled = true;
            switch (code) {
                case LEFT -> setCollapsed(g, true);
                case RIGHT -> setCollapsed(g, false);
                case ENTER -> toggle(g);
                default -> handled = false;
            }
            if (handled) {
                e.consume();
                return;
            }
        }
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
            move(code == KeyCode.DOWN ? 1 : -1); // over the open headings
            e.consume();
        } else if (plain && !e.isShiftDown() && code == KeyCode.LEFT && r != null) {
            // Left on a chat goes up to its heading, as in a tree; a second Left folds it.
            int at = list.getSelectionModel().getSelectedIndex();
            for (int i = at - 1; i >= 0; i--) {
                if (list.getItems().get(i) instanceof Group g) {
                    if (g.kind().folds) {
                        list.getSelectionModel().select(i);
                        list.scrollTo(i);
                    }
                    break;
                }
            }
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
        if (r == null && list.getSelectionModel().getSelectedItem() instanceof Group g && g.kind().folds) {
            fillHeadingMenu(menu, g);
            return;
        }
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

    /**
     * A heading's menu (docs/ade-projects.md, section 1): New Session Here and Open in IDE for a project or folder,
     * Add as Project for an other folder, Collapse or Expand. Each row is its command's (MENU-05), acting on the
     * selected heading as this menu does.
     */
    private void fillHeadingMenu(ContextMenu menu, Group g) {
        boolean place = g.kind() == Kind.PROJECT || g.kind() == Kind.FOLDER || g.kind() == Kind.NO_PROJECT;
        if (place) {
            MenuItem here = MenuChords.tag(new MenuItem(tr("ade.sessions.menu.newHere")), AdeSessions.NEW_SESSION_HERE);
            here.setOnAction(e -> actions.newSessionIn(g));
            menu.getItems().add(here);
        }
        if (g.kind() == Kind.PROJECT || g.kind() == Kind.FOLDER) {
            MenuItem ide =
                    MenuChords.tag(new MenuItem(tr("ade.sessions.menu.openInIde")), AdeSessions.OPEN_GROUP_IN_IDE);
            ide.setOnAction(e -> actions.openInIde(g));
            menu.getItems().add(ide);
        }
        if (g.kind() == Kind.FOLDER) {
            MenuItem add =
                    MenuChords.tag(new MenuItem(tr("ade.sessions.menu.addAsProject")), AdeSessions.ADD_AS_PROJECT);
            add.setOnAction(e -> actions.addAsProject(g));
            menu.getItems().add(add);
        }
        if (!g.nested()) {
            if (!menu.getItems().isEmpty()) {
                menu.getItems().add(new SeparatorMenuItem());
            }
            MenuItem fold = MenuChords.tag(
                    new MenuItem(tr(g.collapsed() ? "ade.sessions.menu.expand" : "ade.sessions.menu.collapse")),
                    AdeSessions.TOGGLE_GROUP);
            fold.setOnAction(e -> toggle(g));
            menu.getItems().add(fold);
        }
    }

    /** The heading selected, for the heading commands; {@code null} when a chat or nothing is. */
    @Nullable
    Group selectedGroup() {
        return list.getSelectionModel().getSelectedItem() instanceof Group g ? g : null;
    }

    /** What a heading says to a screen reader: its name, its count and whether it is folded (ACC-01). Pure. */
    static String accessibleHeading(Group g) {
        String state = tr(g.collapsed() ? "ade.sessions.collapsed" : "ade.sessions.expanded");
        return switch (g.kind()) {
            case PROJECT -> tr("ade.sessions.heading.project", g.name(), g.count(), state);
            case FOLDER -> tr("ade.sessions.heading.folder", g.name(), g.count(), state);
            case NO_PROJECT -> tr("ade.sessions.heading.group", g.name(), g.count(), state);
            case ALL_PROJECTS -> tr("ade.sessions.heading.allProjects", g.count(), state);
            case NEEDS_YOU, OTHER_FOLDERS -> tr("ade.sessions.heading.section", g.name(), g.count());
            case STAGE -> tr("ade.sessions.stage", g.name());
        };
    }

    /** A heading or a chat row. */
    private final class Cell extends ListCell<Row> {
        private final Label status = new Label();
        private final Label title = new Label();
        private final Label sub = new Label();
        private final Label place = new Label();
        private final VBox text = new VBox(title, sub);
        private final HBox row = new HBox(status, text, place);
        /** A title heading's words (Needs you, Other folders, a status group). */
        private final Label group = new Label();
        /** A folding heading: its chevron, name, count, + and, for an other folder, Add as Project. */
        private final Button chevron = new Button();

        private final Label name = new Label();
        private final Label count = new Label();
        private final Button plus = new Button("+");
        private final Button addProject = new Button(tr("ade.sessions.addAsProject"));
        private final HBox heading;
        private @Nullable Group shown;

        Cell() {
            status.getStyleClass().add("ade-session-status");
            status.setMinWidth(Region.USE_PREF_SIZE);
            title.getStyleClass().add("ade-session-title");
            title.setTextOverrun(OverrunStyle.ELLIPSIS);
            title.setMinWidth(0);
            sub.getStyleClass().add("ade-session-detail");
            sub.setTextOverrun(OverrunStyle.ELLIPSIS);
            sub.setMinWidth(0);
            place.getStyleClass().add("ade-session-place");
            place.setMinWidth(0);
            place.setTextOverrun(OverrunStyle.ELLIPSIS);
            place.managedProperty().bind(place.visibleProperty());
            HBox.setHgrow(text, Priority.ALWAYS);
            text.setMinWidth(0);
            UiZoom.spacing(row, 8);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("ade-session-row");
            group.getStyleClass().add("ade-session-group");

            chevron.getStyleClass().addAll("flat", "ade-group-chevron");
            chevron.setFocusTraversable(false);
            chevron.setMinWidth(Region.USE_PREF_SIZE);
            chevron.setOnAction(e -> {
                Group g = shown;
                if (g != null) {
                    toggle(g);
                }
            });
            name.getStyleClass().add("ade-group-name");
            name.setTextOverrun(OverrunStyle.ELLIPSIS);
            name.setMinWidth(0);
            HBox.setHgrow(name, Priority.ALWAYS);
            name.setMaxWidth(Double.MAX_VALUE);
            count.getStyleClass().add("ade-group-count");
            count.setMinWidth(Region.USE_PREF_SIZE);
            plus.getStyleClass().addAll("flat", "ade-group-new");
            plus.setFocusTraversable(false);
            plus.setMinWidth(Region.USE_PREF_SIZE);
            plus.setOnAction(e -> {
                Group g = shown;
                if (g != null) {
                    actions.newSessionIn(g);
                }
            });
            // The + shows on the heading the pointer is over or the keyboard is on (docs/ade-projects.md); its row
            // of the menu and the New session chord on the heading do the same from the keys.
            plus.visibleProperty().bind(hoverProperty().or(selectedProperty()).or(focusedProperty()));
            addProject.getStyleClass().addAll("flat", "small", "ade-group-add-project");
            addProject.setFocusTraversable(false);
            addProject.setMinWidth(Region.USE_PREF_SIZE);
            addProject.managedProperty().bind(addProject.visibleProperty());
            addProject.setOnAction(e -> {
                Group g = shown;
                if (g != null) {
                    actions.addAsProject(g);
                }
            });
            heading = new HBox(chevron, name, count, plus, addProject);
            UiZoom.spacing(heading, 4);
            heading.setAlignment(Pos.CENTER_LEFT);
            heading.getStyleClass().add("ade-group-heading");
            setPrefWidth(0); // a long title ends in "…": no row is wider than the list
        }

        @Override
        protected void updateItem(@Nullable Row item, boolean emptyRow) {
            super.updateItem(item, emptyRow);
            getStyleClass().removeAll("ade-session-group-cell", "ade-session-heading-cell", "ade-session-nested");
            shown = null;
            if (emptyRow || item == null) {
                setGraphic(null);
                setText(null);
                setAccessibleText(null);
                return;
            }
            setText(null);
            if (item instanceof Group g) {
                setAccessibleText(accessibleHeading(g));
                if (!g.kind().folds) {
                    group.setText(g.kind() == Kind.NEEDS_YOU ? g.name() + " (" + g.count() + ")" : g.name());
                    getStyleClass().add("ade-session-group-cell");
                    setGraphic(group);
                    return;
                }
                shown = g;
                getStyleClass().add("ade-session-heading-cell");
                if (g.nested()) {
                    getStyleClass().add("ade-session-nested");
                }
                chevron.setText(g.collapsed() ? "▸" : "▾");
                chevron.setVisible(!g.nested());
                chevron.setManaged(!g.nested());
                String fold = tr(g.collapsed() ? "ade.sessions.expandGroup" : "ade.sessions.collapseGroup", g.name());
                ControlNames.tip(chevron, fold);
                chevron.setAccessibleText(fold);
                name.setText(g.name());
                if (g.kind() == Kind.FOLDER) {
                    ControlNames.tip(name, g.folder());
                }
                count.setText(g.kind() == Kind.ALL_PROJECTS || g.count() == 0 ? "" : String.valueOf(g.count()));
                boolean place = g.kind() == Kind.PROJECT || g.kind() == Kind.FOLDER || g.kind() == Kind.NO_PROJECT;
                plus.setManaged(place);
                plus.setOpacity(place ? 1 : 0);
                plus.setDisable(!place);
                String here = tr("ade.sessions.newHere", g.name());
                ControlNames.tip(plus, here);
                plus.setAccessibleText(here);
                addProject.setVisible(g.kind() == Kind.FOLDER);
                addProject.setAccessibleText(tr("ade.sessions.addAsProjectNamed", g.name()));
                setGraphic(heading);
                return;
            }
            Item it = (Item) item;
            SessionRecord r = it.record();
            SessionRecord.Status shownStatus = shownStatus(r);
            status.setText(glyph(shownStatus));
            status.getStyleClass().removeIf(c -> c.startsWith("ade-status-"));
            status.getStyleClass()
                    .add("ade-status-"
                            + shownStatus.name().toLowerCase(Locale.ROOT).replace('_', '-'));
            title.setText(titleOf(r));
            title.getStyleClass().remove("ade-session-unread");
            if (r.unread()) {
                title.getStyleClass().add("ade-session-unread");
            }
            sub.setText(detail(r, System.currentTimeMillis()));
            String where = it.place();
            place.setVisible(where != null);
            place.setText(where == null ? "" : where);
            setGraphic(row);
            // Unread is said, not only drawn bold; pinned is in the second line (M6 check P6, Pauta ACC-02).
            String said = tr(
                    r.unread() ? "ade.session.accessibleUnread" : "ade.session.accessible",
                    title.getText(),
                    tr("ade.status." + shownStatus.name().toLowerCase(Locale.ROOT)),
                    sub.getText());
            setAccessibleText(where == null ? said : said + ", " + where);
        }
    }
}
