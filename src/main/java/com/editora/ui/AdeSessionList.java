package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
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
 * project. Each chat row has its title — bold while unread — when it was used, by which agent, and a trailing cluster
 * ({@link AdeRowIndicators}): its pull request's icon by state, and a dot for unread, working, waiting on you or failed
 * (each its own shape and colour, ACC-05), which "…" replaces under the pointer; pinned chats lead their project. Headings fold, and the folds are kept in
 * {@code ade-state.json}. A filter box narrows the list by title, folder, branch or project name (FIND-03); an Active /
 * Archived switch at the top lists the archived chats instead, Needs you staying in both. While the window's
 * modifiers for Go to Session 1…9 are held, the first nine rows show their digit. There is no status grouping (decision 3 of docs/ade-projects.md): Needs you does its job,
 * and a chat ready to merge says so with a check badge on its pull request's icon.
 *
 * <p>Keys in the list (KBD-13): Enter opens a chat or folds a heading, F2 renames, Delete (⌘⌫ on macOS) archives
 * (or, for an archived chat, deletes it after asking), Up and Down step over open headings, Left and Right fold and
 * unfold one, the Menu key or Shift+F10 opens the row menu (MENU-09), and typing goes to the filter box, Backspace
 * too. FX thread.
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

        /** New session in {@code group}'s project or folder: its +, or New Session Here on it. */
        default void newSessionIn(Group group) {}

        /** New Side Session on {@code record} (docs/ade-side-sessions.md, "Starting a side session"). */
        default void newSideSession(SessionRecord record) {}

        /** Opens {@code group}'s project or folder in an IDE window. */
        default void openInIde(Group group) {}

        /** Adds {@code group}'s folder to the IDE's projects (an Other folders heading). */
        default void addAsProject(Group group) {}

        /** A heading was folded or unfolded: the folds are kept in {@code ade-state.json}. */
        default void foldsChanged() {}

        /** The pull request icon of {@code record}'s row was clicked: the row is selected; the PR pane shows. */
        default void showPr(SessionRecord record) {}

        /**
         * A proposal's row was selected (docs/ade-side-sessions.md, "Proposals"): {@code parent}, the chat whose agent
         * proposed it, shows, at the proposal's card.
         */
        default void showProposal(SessionRecord parent, String proposalId) {
            selected(parent);
        }

        /** Start on a proposal's row: the side session starts, as the card's Start does. */
        default void startProposal(SessionRecord parent, String proposalId) {}

        /** Dismiss on a proposal's row. */
        default void dismissProposal(SessionRecord parent, String proposalId) {}

        /** Marks {@code record} done, or not done again (G11 of docs/ade-ccd-gaps-2026-12-11.md). */
        default void toggleDone(SessionRecord record) {}

        /** Opens {@code record} on the split view's other side, the split opening if it is closed (G11). */
        default void openBeside(SessionRecord record) {}

        /** The Hide done switch changed: kept in {@code ade-state.json}. */
        default void hideDoneChanged() {}

        /**
         * The row menu's Auto-fix item (docs/ade-autofix.md, "The sidebar row"): {@code record}'s switch flipped. The
         * row was selected, so the chat is shown and its PR pane's switch is the one flipped, with its reasons.
         */
        default void toggleAutofix(SessionRecord record) {}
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
        NO_PROJECT(true);

        /** Whether the heading folds (Left and Right, its chevron, its menu's Collapse or Expand). */
        final boolean folds;

        Kind(boolean folds) {
            this.folds = folds;
        }
    }

    /** A row of the list: a heading, a chat, or a side session a chat's agent proposed. */
    sealed interface Row permits Group, Item, Proposed {}

    /**
     * A side session {@code parent}'s agent proposed and the user has neither started nor dismissed
     * (docs/ade-side-sessions.md, "Proposals"): a dim "Proposed" row under its chat, one step in.
     */
    record Proposed(SessionRecord parent, com.editora.session.SessionExtras.Proposal proposal) implements Row {}

    /** Adds the open proposals of {@code r} under its row (its side sessions' rows come first). */
    private static void addProposals(List<Row> out, SessionRecord r) {
        List<com.editora.session.SessionExtras.Proposal> open = r.extras().proposals();
        if (open.isEmpty()) {
            return; // nearly every chat: no iterator for nothing
        }
        for (com.editora.session.SessionExtras.Proposal p : open) {
            out.add(new Proposed(r, p));
        }
    }

    /**
     * A heading. {@code key} names it among the folds ({@code p:<project id>}, {@code f:<folder>}, {@code none},
     * {@code all}); {@code name} as shown; {@code count} the chats under it (the projects, for All projects);
     * {@code projectId} the IDE project's id for a project's; {@code folder} the project's root or the folder,
     * {@code ""} for the others; {@code nested} for a project listed under All projects.
     */
    record Group(
            Kind kind,
            String key,
            String name,
            int count,
            boolean collapsed,
            @Nullable String projectId,
            String folder,
            boolean nested)
            implements Row {

        /** A heading of a kind that never folds. */
        static Group title(Kind kind, String name, int count) {
            return new Group(kind, kind.name(), name, count, false, null, "", false);
        }
    }

    /**
     * A chat; {@code place} names its project or folder when it is listed apart from them (Needs you); {@code nest}
     * where it sits in its family of side sessions.
     */
    record Item(SessionRecord record, @Nullable String place, Nest nest) implements Row {
        Item(SessionRecord record) {
            this(record, null, Nest.NONE);
        }

        Item(SessionRecord record, @Nullable String place) {
            this(record, place, Nest.NONE);
        }
    }

    /**
     * Where a chat row sits among side sessions (docs/ade-side-sessions.md, "The sidebar"). {@code depth} 1 for a side
     * session listed under its family's top chat (a grandchild too: the tree is never deeper than one indent);
     * {@code children} on a top chat, its family's other chats listed in this view (0: no family, so no chevron and no
     * badge); {@code working} how many of them run a turn; {@code folded} whether they are hidden under it;
     * {@code urgent} the dot a folded family shows for its most urgent member (null: the chat's own); {@code parent}
     * the title of the chat that started it, when its row does not stand under that chat (lifted into Needs you, or
     * kept after its parent was archived); {@code lifted} for a side session in Needs you; {@code muted} for a top chat
     * shown only because a side session under it matches the filter.
     */
    record Nest(
            int depth,
            int children,
            int working,
            boolean folded,
            AdeRowMarks.@Nullable Dot urgent,
            @Nullable String parent,
            boolean lifted,
            boolean muted) {

        /** A chat with no family. */
        static final Nest NONE = new Nest(0, 0, 0, false, null, null, false, false);

        /** Whether the row heads a family: a chevron and a badge. */
        boolean heads() {
            return depth == 0 && children > 0;
        }
    }

    /**
     * The catalog's chats placed under the IDE's projects: each chat's project by record id (absent: none), worked out
     * once per catalog or project-list change and kept while the filter, the folds or the archived view change.
     * {@code open} names the projects an IDE window shows.
     */
    record Placed(
            List<SessionRecord> records,
            Map<String, Project> projectOf,
            List<Project> projects,
            Set<String> open,
            Map<String, SessionRecord> byId) {

        static final Placed EMPTY = new Placed(List.of(), Map.of(), List.of(), Set.of(), Map.of());

        @Nullable
        Project of(SessionRecord r) {
            return projectOf.get(r.id());
        }

        /** Whether any chat is a side session: else the tree has no family to make. */
        boolean families() {
            return !byId.isEmpty();
        }

        /**
         * The top chat {@code r} is listed under: its highest ancestor listed in the same view ({@code archived} or
         * not) through listed parents; {@code r} itself for a top-level chat, or one whose parent is not listed.
         */
        SessionRecord topOf(SessionRecord r, boolean archived) {
            SessionRecord top = r;
            for (int i = 0; i < SessionCatalog.MAX_DEPTH && top.parentId() != null; i++) {
                SessionRecord up = byId.get(top.parentId());
                if (up == null || up.archived() != archived) {
                    break;
                }
                top = up;
            }
            return top;
        }

        /** The title of the chat that started {@code r}, when the catalog has it; null for none. */
        @Nullable
        String parentTitle(SessionRecord r) {
            String id = r.parentId();
            SessionRecord parent = id == null ? null : byId.get(id);
            return parent == null ? null : titleOf(parent);
        }
    }

    /**
     * Places {@code records} under {@code matcher}'s projects: one {@link AdeProjects} look-up per chat. When any chat
     * is a side session, each chat is also kept by id, for its family's look-ups. Pure.
     */
    static Placed place(List<SessionRecord> records, AdeProjects.Matcher matcher, Set<String> open) {
        Map<String, Project> of = new HashMap<>();
        boolean families = false;
        for (SessionRecord r : records) {
            Project p = matcher.projectOf(r.projectFolder());
            if (p != null) {
                of.put(r.id(), p);
            }
            families |= r.hasParent();
        }
        Map<String, SessionRecord> byId = Map.of();
        if (families) {
            Map<String, SessionRecord> ids = HashMap.newHashMap(records.size());
            for (SessionRecord r : records) {
                ids.put(r.id(), r);
            }
            byId = java.util.Collections.unmodifiableMap(ids);
        }
        return new Placed(List.copyOf(records), Map.copyOf(of), matcher.projects(), Set.copyOf(open), byId);
    }

    private final Actions actions;
    private final TextField filter = new TextField();
    private final ListView<Row> list = new ListView<>();
    /**
     * The Active / Archived switch at the top of the list (decision 5 of the ADE UI/UX review 2026-12-11, W9): which
     * sessions are listed. A check box read as "add the archived ones" and hid every active session, those waiting on
     * you too; Needs you now stays in both views.
     */
    private final ToggleButton active = new ToggleButton(tr("ade.sessions.view.active"));

    private final ToggleButton archived = new ToggleButton(tr("ade.sessions.view.archived"));
    private final Label empty = new Label(tr("ade.sessions.none"));
    private List<SessionRecord> records = List.of();
    /** The IDE's projects as last given, resolved for matching: made again only when they change. */
    private AdeProjects.Matcher matcher = AdeProjects.Matcher.plain(List.of());
    /**
     * Where the real paths of the projects' roots and the chats' folders are looked up: a thread of its own, never the
     * FX thread (#2255 review, P5). A test may run them in place.
     */
    java.util.concurrent.Executor resolveOn = com.editora.process.BlockingTasks.named("ade-projects");
    /** Where a resolved matcher comes back: the FX thread. A test may run it in place. */
    java.util.concurrent.Executor fxThread = javafx.application.Platform::runLater;
    /** Whether a look-up is under way, and whether another is wanted after it. */
    private boolean resolving;

    private boolean resolveAgain;
    /** The ids of the projects an IDE window shows. */
    private Set<String> openProjects = Set.of();
    /** The chats placed under the projects: worked out on a catalog or project-list change, never per row. */
    private Placed placed = Placed.EMPTY;
    /** How many times the chats were placed (tests: once per change). */
    private int placings;
    /** The folded headings, by key; All projects is folded unless {@link #allProjectsOpen}. */
    private final Set<String> collapsed = new LinkedHashSet<>(); // the oldest fold first: ade-state.json cuts there

    private boolean allProjectsOpen;
    /**
     * Whether the user folded All projects while it was open because no project had a session (V5): it stays folded.
     * Not kept in {@code ade-state.json}.
     */
    private boolean allProjectsShut;
    /** The chats that are ready to merge (done, with unmerged commits), by id: worked out off the FX thread. */
    private Set<String> readyToMerge = Set.of();
    /**
     * The chats' pull requests as this window's watch last read them ({@link AdePrWatch}: the shown chat's only, on its
     * own back-off), by chat id. Nothing is asked of a forge for a row; a chat whose record names a pull request not
     * read here yet shows it as not known ({@link AdeRowMarks#unread}).
     */
    private final Map<String, AdeRowMarks.Pr> prs = new HashMap<>();
    /** The cells made, so a change to one chat draws only the row that shows it. */
    private final Set<Cell> cells = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    /** Chat rows drawn by the list (a refill, a scroll, a refresh), and rows drawn again alone (tests). */
    private int rowsDrawn;

    private int rowsRedrawn;
    /** The rows' menu: right-click, the Menu key, Shift+F10 and a row's "…". */
    private final ContextMenu menu = new ContextMenu();
    /** The chats whose folder's trust question is open: they wait on you though their record says otherwise (S9). */
    private Set<String> asking = Set.of();

    private boolean refilling;
    /**
     * The chat selected before the filter or the archived view hid it: still the chat shown, and selected again once
     * the list shows it (ADE review 2026-12, L2). Null when nothing is hidden.
     */
    private @Nullable String hiddenSelection;

    /**
     * The New session button: a + icon button in the accent, the sidebar's one main action; its tooltip and accessible
     * name say New session and the chord ({@link #setNewSessionChord}).
     */
    private final Button add = Icons.button(
            Icons.plus(), tr("command.agent.newSession"), null, "accent", "button-icon", AdeChrome.ICON_BUTTON);

    /** The filter row's Hide done switch (G11): sessions marked done leave the list while it is on and no filter is typed. */
    private final ToggleButton hideDone = new ToggleButton("✓");

    /** Dragging a row onto a side of the split view (G11). */
    final AdeSessionDrag drag = new AdeSessionDrag();

    /** How often the rows' ages ("3 minutes ago") are drawn again while the list is on screen. */
    static final javafx.util.Duration AGE_TICK = javafx.util.Duration.minutes(1);

    /**
     * Draws the rows again every {@link #AGE_TICK} while the window shows, so their ages tick: "3 minutes ago" stayed
     * for a quarter of an hour, until the list was rebuilt (ADE review 2026-12-10). Only the rows on screen are drawn;
     * nothing is placed again.
     */
    private final javafx.animation.Timeline ages =
            new javafx.animation.Timeline(new javafx.animation.KeyFrame(AGE_TICK, e -> tickAges()));

    /** The time the rows' ages are worked out from (a test seam). */
    java.util.function.LongSupplier clock = System::currentTimeMillis;

    /** The agent new sessions start with: a row names its agent only when it is another (W12). */
    java.util.function.Supplier<@Nullable String> defaultAgent = () -> null;

    /**
     * The modifiers of the keymap's Go to Session 1…9 chords ({@code Ctrl}, {@code ⌘} on macOS), or null when they
     * are unbound or not one modifier set and a digit: held alone, the first nine rows show their digit (ADE UI/UX
     * review 2026-12-11, W13).
     */
    private @Nullable Hold hold;

    /** The first nine chats as listed, by id: the digit each shows while {@link #hold} is held. */
    private final Map<String, Integer> digitOf = new HashMap<>();

    /** Whether the rows show their digit now. */
    private boolean digitsShown;

    /**
     * How long the modifiers are held alone before the digits show: a chord typed at once (Ctrl+C) shows none, so the
     * rows do not flicker (a test seam).
     */
    javafx.util.Duration digitDelay = javafx.util.Duration.millis(400);

    private final javafx.animation.PauseTransition digitWait = new javafx.animation.PauseTransition();

    /**
     * The modifiers a chord needs, as keymap tokens say ({@code C-} Ctrl, {@code M-} Alt, {@code Cmd-} ⌘ or Meta,
     * {@code S-} Shift).
     */
    record Hold(boolean ctrl, boolean alt, boolean meta, boolean shift) {

        /**
         * The modifiers of {@code chord}, a keymap chord such as {@code C-1}, when it is one stroke of at least one
         * modifier and a key; null otherwise (unbound, a sequence, or a bare key). Pure.
         */
        static @Nullable Hold of(@Nullable String chord) {
            if (chord == null || chord.isBlank() || chord.strip().contains(" ")) {
                return null;
            }
            String rest = chord.strip();
            boolean ctrl = false;
            boolean alt = false;
            boolean meta = false;
            boolean shift = false;
            while (true) {
                if (rest.startsWith("C-")) {
                    ctrl = true;
                    rest = rest.substring(2);
                } else if (rest.startsWith("M-")) {
                    alt = true;
                    rest = rest.substring(2);
                } else if (rest.startsWith("Cmd-")) {
                    meta = true;
                    rest = rest.substring(4);
                } else if (rest.startsWith("S-")) {
                    shift = true;
                    rest = rest.substring(2);
                } else {
                    break;
                }
            }
            return rest.isEmpty() || !(ctrl || alt || meta || shift) ? null : new Hold(ctrl, alt, meta, shift);
        }

        /** Whether {@code e} has these modifiers down, and no other. */
        boolean heldIn(KeyEvent e) {
            return e.isControlDown() == ctrl
                    && e.isAltDown() == alt
                    && e.isMetaDown() == meta
                    && e.isShiftDown() == shift;
        }
    }

    AdeSessionList(Actions actions, @Nullable String newSessionChord) {
        this.actions = actions;
        getStyleClass().add("ade-session-list");
        setAccessibleRole(AccessibleRole.PARENT);
        setAccessibleText(tr("ade.sessions"));

        ages.setCycleCount(javafx.animation.Animation.INDEFINITE);
        sceneProperty()
                .flatMap(javafx.scene.Scene::windowProperty)
                .flatMap(javafx.stage.Window::showingProperty)
                .orElse(false)
                .subscribe(showing -> {
                    if (showing) {
                        ages.play();
                    } else {
                        ages.stop(); // a closed window's list ticks no more
                    }
                });
        // The digits of the Go to Session chords show while their modifiers are held (W13), anywhere in the window.
        digitWait.setOnFinished(e -> showDigits(true));
        sceneProperty().addListener((o, was, now) -> {
            if (was != null) {
                was.removeEventFilter(KeyEvent.KEY_PRESSED, this::onHoldKey);
                was.removeEventFilter(KeyEvent.KEY_RELEASED, this::onHoldKey);
            }
            if (now != null) {
                now.addEventFilter(KeyEvent.KEY_PRESSED, this::onHoldKey);
                now.addEventFilter(KeyEvent.KEY_RELEASED, this::onHoldKey);
            }
        });
        sceneProperty()
                .flatMap(javafx.scene.Scene::windowProperty)
                .flatMap(javafx.stage.Window::focusedProperty)
                .orElse(false)
                .subscribe(focused -> {
                    if (!focused) {
                        stopDigits(); // the modifier's release goes to another window
                    }
                });

        Label heading = new Label(tr("ade.sessions"));
        heading.getStyleClass().add("ade-column-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        add.getStyleClass().add("ade-new-session");
        setNewSessionChord(newSessionChord);
        add.setOnAction(e -> actions.newSession());
        HBox top = UiZoom.spacing(new HBox(heading, spacer, add), 8);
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
        // Centred in the list, as the middle column's empty state is: wrapped, it filled the width flush left (U11).
        empty.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        empty.setAlignment(javafx.geometry.Pos.CENTER);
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
            if (now instanceof Proposed p) {
                actions.showProposal(p.parent(), p.proposal().id()); // its chat, at the proposal's card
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
                } else if (list.getSelectionModel().getSelectedItem() instanceof Group g && g.kind().folds) {
                    toggle(g); // a heading folds on a double-click, as Enter does
                }
            }
        });
        // JavaFX shows no menu that has no rows yet (ContextMenu.show returns at once), so the rows are made as the
        // menu is asked for, before the list shows it; an empty menu filled only on showing never opened.
        list.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, e -> fillMenu(menu));
        menu.setOnShowing(e -> fillMenu(menu));
        list.setContextMenu(menu);
        RowContextMenu.anchor(list, menu); // the Menu key and Shift+F10 open it at the selected row (MENU-09)
        VBox.setVgrow(list, Priority.ALWAYS);

        HBox views = views();

        hideDone.getStyleClass().addAll("flat", "ade-hide-done");
        hideDone.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(hideDone, tr("ade.sessions.hideDone.tooltip"));
        hideDone.setAccessibleText(tr("ade.sessions.hideDone"));
        // Out of the Tab order, as the rows' "…" is: Tab goes from the filter to the list; the keyboard's way is
        // Session: Hide or Show Done Sessions (the palette).
        hideDone.setFocusTraversable(false);
        hideDone.selectedProperty().addListener((o, was, now) -> {
            refill();
            actions.hideDoneChanged();
        });
        HBox.setHgrow(filter, Priority.ALWAYS);
        filter.setMaxWidth(Double.MAX_VALUE);
        HBox filterRow = UiZoom.spacing(new HBox(filter, hideDone), 4);
        filterRow.setAlignment(Pos.CENTER_LEFT);
        filterRow.getStyleClass().add("ade-session-filter-row");

        getChildren().addAll(top, views, filterRow, list);
        UiZoom.spacing(this, 8);
        UiZoom.padding(this, 8);
    }

    /**
     * The Active / Archived switch (W9): two segments, one always selected; a click on the one selected keeps it.
     * Each says what it lists to a screen reader, and its state, as a toggle does.
     */
    private HBox views() {
        ToggleGroup group = new ToggleGroup();
        for (ToggleButton b : List.of(active, archived)) {
            b.setToggleGroup(group);
            b.getStyleClass().addAll("flat", "ade-sessions-view");
            b.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(b, Priority.ALWAYS);
        }
        ControlNames.tip(active, tr("ade.sessions.view.active.tooltip"));
        ControlNames.tip(archived, tr("ade.sessions.view.archived.tooltip"));
        active.setSelected(true);
        group.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) {
                was.setSelected(true); // a switch, not a check box: one side is always on
            } else {
                refill();
            }
        });
        HBox row = UiZoom.spacing(new HBox(active, archived), 2);
        row.getStyleClass().add("ade-sessions-views");
        row.setAccessibleRole(AccessibleRole.PARENT);
        row.setAccessibleText(tr("ade.sessions.view"));
        return row;
    }

    /** Puts {@code footer} at the sidebar's foot: the plan usage limits ({@link AdePlanUsage}). */
    void setFooter(javafx.scene.Node footer) {
        getChildren().add(footer);
    }

    /** Whether the Hide done switch is on. */
    boolean hidesDone() {
        return hideDone.isSelected();
    }

    /** Turns the Hide done switch on or off ({@code ade.toggleHideDone}, and the state read back). */
    void setHideDone(boolean on) {
        hideDone.setSelected(on);
    }

    /** The Hide done switch (tests). */
    ToggleButton hideDoneSwitch() {
        return hideDone;
    }

    /** Lists the archived sessions, or the active ones again: the Active / Archived switch, as {@code ade.showArchived}. */
    void toggleArchived() {
        setArchivedView(!archived.isSelected());
    }

    /** Lists the archived sessions ({@code on}) or the active ones; Needs you shows in both (W9). */
    void setArchivedView(boolean on) {
        (on ? archived : active).setSelected(true);
    }

    /** A chat's title as the ADE shows it: its own, or Untitled. */
    static String titleOf(SessionRecord r) {
        return r.title().isBlank() ? tr("ade.session.untitled") : r.title();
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

    /**
     * The keymap's chord for Go to Session 1 is {@code chord} (raw tokens, null: unbound): holding its modifiers shows
     * the first nine rows' digits (W13). Set again on a keymap change.
     */
    void setDigitChord(@Nullable String chord) {
        hold = Hold.of(chord);
        stopDigits();
    }

    /**
     * A key went down or up anywhere in the window: the modifiers of {@link #hold} pressed alone start the wait for
     * the digits; any other key, or a release, ends them. Never consumes the event.
     */
    private void onHoldKey(KeyEvent e) {
        Hold h = hold;
        if (h != null && e.getEventType() == KeyEvent.KEY_PRESSED && e.getCode().isModifierKey() && h.heldIn(e)) {
            if (!digitsShown && digitWait.getStatus() != javafx.animation.Animation.Status.RUNNING) {
                digitWait.setDuration(digitDelay);
                digitWait.playFromStart();
            }
            return;
        }
        stopDigits();
    }

    /** The digits go, and any wait for them stops. */
    private void stopDigits() {
        digitWait.stop();
        showDigits(false);
    }

    /** Shows or hides the rows' digits: only the digit of each row on screen is drawn again. */
    private void showDigits(boolean on) {
        if (digitsShown == on) {
            return;
        }
        digitsShown = on;
        for (Cell c : cells) {
            c.drawDigit();
        }
    }

    /** Whether the rows show their Go to Session digits now (tests). */
    boolean digitsShown() {
        return digitsShown;
    }

    /** The digit chat {@code id}'s row on screen shows, "" for none or no row (tests). */
    String digitOf(String id) {
        for (Cell c : cells) {
            if (!c.isEmpty()
                    && c.getParent() != null
                    && c.getItem() instanceof Item it
                    && it.record().id().equals(id)) {
                return c.digit.isVisible() ? c.digit.getText() : "";
            }
        }
        return "";
    }

    /** The rows' ages tick: the rows on screen are drawn again, nothing is placed or regrouped. */
    void tickAges() {
        list.refresh();
    }

    /** Whether the rows' ages tick now: while the list's window shows (tests). */
    boolean agesTicking() {
        return ages.getStatus() == javafx.animation.Animation.Status.RUNNING;
    }

    /**
     * Whether an Auto-fix turn runs in chat {@code id} (docs/ade-autofix.md, "The sidebar row"): its row rings
     * Auto-fix's wrench. Only that row is drawn again.
     */
    void setAutofixFixing(String id, boolean fixing) {
        if (fixing ? autofixFixing.add(id) : autofixFixing.remove(id)) {
            redraw(Set.of(id));
        }
    }

    /** Whether chat {@code id}'s row shows an Auto-fix turn running (tests). */
    boolean autofixFixing(String id) {
        return autofixFixing.contains(id);
    }

    /** The chats an Auto-fix turn runs in now, whose rows ring Auto-fix's wrench. */
    private final Set<String> autofixFixing = new HashSet<>();

    /**
     * The chats that are ready to merge now, by id: their rows say so with a check badge on the pull request's icon
     * (decision 3 of docs/ade-projects.md). Only the rows of chats that changed are drawn again; nothing is regrouped.
     */
    void setReadyToMerge(Set<String> ids) {
        if (!ids.equals(readyToMerge)) {
            Set<String> changed = new HashSet<>(ids);
            changed.addAll(readyToMerge);
            for (String id : ids) {
                if (readyToMerge.contains(id)) {
                    changed.remove(id);
                }
            }
            readyToMerge = Set.copyOf(ids);
            redraw(changed);
        }
    }

    /**
     * What the window's pull-request watch read for the chat it follows ({@link AdePrWatch#listen}): kept for that
     * chat's row, which alone is drawn again when it changed. A read still under way, or one that failed, keeps what
     * the row showed.
     */
    void prSeen(AdePrWatch.Snapshot s) {
        SessionRecord r = s.record();
        if (r == null
                || s.reading()
                || (!s.status().error().isEmpty() && s.status().pr() == null)) {
            return;
        }
        setPr(r.id(), AdeRowMarks.of(s));
    }

    /** Chat {@code id}'s pull request is {@code pr} now (null: none): its row alone is drawn again, if it changed. */
    void setPr(String id, AdeRowMarks.@Nullable Pr pr) {
        if (java.util.Objects.equals(prs.get(id), pr)) {
            return;
        }
        if (pr == null) {
            prs.remove(id);
        } else {
            prs.put(id, pr);
        }
        redraw(Set.of(id));
    }

    /**
     * The pull request chat {@code r}'s row shows: the one read for it, else the one its record names, not read yet
     * here; null for none.
     */
    AdeRowMarks.@Nullable Pr prOf(SessionRecord r) {
        AdeRowMarks.Pr seen = prs.get(r.id());
        if (seen != null && (r.prNumber() == 0 || seen.number() == r.prNumber())) {
            return seen;
        }
        return r.prNumber() > 0 ? AdeRowMarks.unread(r) : null;
    }

    /** Draws again the rows on screen that show one of {@code ids}, and no other. */
    private void redraw(Set<String> ids) {
        if (ids.isEmpty()) {
            return;
        }
        for (Cell c : cells) {
            if (c.getItem() instanceof Item it && ids.contains(it.record().id()) && !c.isEmpty()) {
                c.drawChat(it);
                rowsRedrawn++;
            }
        }
    }

    /** The trailing cluster of chat {@code id}'s row on screen; null when no row shows it (tests). */
    @Nullable
    AdeRowIndicators marksOf(String id) {
        for (Cell c : cells) {
            if (!c.isEmpty()
                    && c.getParent() != null
                    && c.getItem() instanceof Item it
                    && it.record().id().equals(id)) {
                return c.marks();
            }
        }
        return null;
    }

    /** Chat rows drawn by the list itself (a refill, a scroll, a refresh), for tests. */
    int rowsDrawn() {
        return rowsDrawn;
    }

    /** Chat rows drawn again alone, for a change to their own chat, for tests. */
    int rowsRedrawn() {
        return rowsRedrawn;
    }

    /** Selects row {@code index} and opens its menu at {@code anchor}: a row's "…". */
    private void openMenuAt(javafx.scene.Node anchor, int index) {
        if (index < 0 || index >= list.getItems().size()) {
            return;
        }
        list.getSelectionModel().select(index);
        list.getFocusModel().focus(index);
        fillMenu(menu);
        menu.show(anchor, javafx.geometry.Side.BOTTOM, 0, 0);
    }

    /** Selects {@code row} as a click does, and fills the rows' menu for it (tests). */
    void selectForTest(Row row) {
        list.getSelectionModel().select(row);
        fillMenu(menu);
    }

    /** The rows' menu, for tests. */
    ContextMenu menu() {
        return menu;
    }

    /** Whether chat {@code r}'s row shows it ready to merge: done or stopped, with its branch ahead of its base. */
    boolean readyToMerge(SessionRecord r) {
        return readyToMerge.contains(r.id())
                && (r.status() == SessionRecord.Status.DONE || r.status() == SessionRecord.Status.IDLE);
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
        if (!prs.isEmpty()) {
            Set<String> ids = new HashSet<>();
            for (SessionRecord r : records) {
                ids.add(r.id());
            }
            prs.keySet().retainAll(ids); // a deleted chat's pull request is not kept
        }
        placed = place(records, matcher, openProjects);
        placings++;
        refill();
        resolveIfNew();
    }

    /**
     * Looks up, off the FX thread, the real paths of the projects' roots and of any chat folder not looked up yet;
     * the chats are placed again with them once they come back, if that moves one. Until then they are placed by the
     * paths as written, which is where they belong but for a symlink.
     */
    private void resolveIfNew() {
        if (matcher.projects().isEmpty()) {
            return; // no root to match: the paths as written place every chat
        }
        List<String> folders = new ArrayList<>(records.size());
        for (SessionRecord r : records) {
            folders.add(r.projectFolder());
        }
        if (matcher.knowsAll(folders) && matcher.resolvedRoots()) {
            return;
        }
        if (resolving) {
            resolveAgain = true;
            return;
        }
        resolving = true;
        List<Project> projects = matcher.projects();
        try {
            resolveOn.execute(() -> {
                AdeProjects.Matcher real = AdeProjects.Matcher.resolve(projects, folders);
                fxThread.execute(() -> resolved(real));
            });
        } catch (java.util.concurrent.RejectedExecutionException closing) {
            resolving = false; // the app is quitting: the paths as written do
        }
    }

    /** {@code real} came back: used if the project list is still the one it was made for. FX thread. */
    private void resolved(AdeProjects.Matcher real) {
        resolving = false;
        if (real.projects().equals(matcher.projects())) {
            matcher = real;
            Placed next = place(records, matcher, openProjects);
            boolean moved = !next.projectOf().equals(placed.projectOf());
            placed = next;
            if (moved) {
                refill();
            }
        }
        if (resolveAgain) {
            resolveAgain = false;
            resolveIfNew();
        }
    }

    /**
     * Shows the chats under {@code all}, the IDE's project list (its local projects: a remote one is left out), with
     * {@code open} (project ids) shown in an IDE window: the chats are placed again only when either changed. Keeps
     * the selection.
     */
    void setProjects(List<Project> all, Set<String> open) {
        List<Project> projects = AdeProjects.local(all);
        boolean listChanged = !projects.equals(matcher.projects());
        if (!listChanged && open.equals(openProjects)) {
            return;
        }
        if (listChanged) {
            matcher = AdeProjects.Matcher.plain(projects); // no disk on the FX thread: the real paths follow (P5)
        }
        openProjects = Set.copyOf(open);
        placed = place(records, matcher, openProjects);
        placings++;
        refill();
        resolveIfNew();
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

    /**
     * The folded headings' keys, the oldest fold first: what {@code ade-state.json} keeps, with
     * {@link #allProjectsOpen}; the store keeps the newest when it cuts the list (#2255 review, P6).
     */
    List<String> collapsedKeys() {
        return List.copyOf(collapsed);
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
            allProjectsShut = fold;
        } else if (fold) {
            collapsed.remove(group.key()); // folded again: now the newest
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
            return new Group(Kind.NO_PROJECT, NO_PROJECT_KEY, tr("ade.sessions.noProject"), 0, false, null, "", false);
        }
        return new Group(Kind.FOLDER, folderKey(folder), folderLabel(folder), 0, false, null, folder, false);
    }

    /**
     * The heading {@code folder}'s chats list under: its IDE project's (the longest root holding it), else an Other
     * folders heading of its own.
     */
    Group headingAt(Path folder) {
        String f = folder.toString();
        Project p = matcher.projectOf(f);
        if (p != null) {
            return projectGroup(p, 0, false, false);
        }
        return new Group(Kind.FOLDER, folderKey(f), folderLabel(f), 0, false, null, f, false);
    }

    /**
     * Unfolds heading {@code key}, and All projects when that is where the project waits; true when the list shows
     * the heading (a filter may hide it, or it may have no chat to list).
     */
    boolean reveal(String key) {
        boolean changed = collapsed.remove(key);
        if (changed) {
            refill();
        }
        if (!showsHeading(key) && key.startsWith("p:") && !allProjectsOpen) {
            allProjectsOpen = true;
            changed = true;
            refill();
        }
        if (changed) {
            actions.foldsChanged();
        }
        return showsHeading(key);
    }

    private boolean showsHeading(String key) {
        for (Row row : list.getItems()) {
            if (row instanceof Group g && g.key().equals(key)) {
                return true;
            }
        }
        return false;
    }

    /** The newest chat, not archived, under heading {@code key}; null for none. */
    @Nullable
    SessionRecord newestIn(String key) {
        SessionRecord best = null;
        for (SessionRecord r : records) {
            if (!r.archived()
                    && (best == null || r.updatedAt() > best.updatedAt())
                    && groupOf(r).key().equals(key)) {
                best = r;
            }
        }
        return best;
    }

    private static Group projectGroup(Project p, int count, boolean collapsed, boolean nested) {
        return new Group(
                Kind.PROJECT, projectKey(p), p.name(), count, collapsed, p.id(), AdeProjects.folderOf(p), nested);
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
        for (SessionRecord r : records) {
            if (r.id().equals(id)) {
                SessionRecord top = placed.topOf(r, r.archived());
                boolean opened = collapsed.remove(groupOf(top).key());
                opened |= top != r && collapsed.remove(familyKey(top.id()));
                if (opened) {
                    refill();
                    actions.foldsChanged();
                    return selectShown(id);
                }
                return false;
            }
        }
        return false;
    }

    /**
     * Selects chat {@code id}, which just started or is brought from outside the list, as {@link #select} does; when
     * the filter or the archived view hides it, the filter is cleared and the view changed first, so the new session
     * is listed and selected, not the one selected before (ADE UI/UX review 2026-12-11, V4). True when the list shows
     * it.
     */
    boolean selectNew(String id) {
        if (select(id)) {
            return true;
        }
        SessionRecord r = null;
        for (SessionRecord each : records) {
            if (each.id().equals(id)) {
                r = each;
                break;
            }
        }
        if (r == null) {
            return false; // not listed yet: the caller asks again once it is
        }
        hiddenSelection = null; // the new one is selected, not the one the filter hid
        boolean refilled = false;
        if (!filter.getText().isEmpty()) {
            filter.clear(); // refills
            refilled = true;
        }
        if (r.archived() != archived.isSelected()) {
            setArchivedView(r.archived()); // refills
            refilled = true;
        }
        return refilled && select(id);
    }

    /**
     * Folds ({@code fold}) or unfolds the family top chat {@code topId} heads (docs/ade-side-sessions.md, "The
     * sidebar"). A side session selected under it gives the selection to the top chat.
     */
    void setFamilyFolded(String topId, boolean fold) {
        String key = familyKey(topId);
        if (collapsed.contains(key) == fold) {
            return;
        }
        collapsed.remove(key);
        if (fold) {
            collapsed.add(key); // folded again: now the newest
        }
        SessionRecord inside = selected();
        boolean underIt = fold
                && inside != null
                && !inside.id().equals(topId)
                && placed.topOf(inside, inside.archived()).id().equals(topId);
        refill();
        if (underIt) {
            selectShown(topId);
        }
        actions.foldsChanged();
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
        List<Row> rows = tree(
                placed,
                filter.getText(),
                archived.isSelected(),
                asking,
                collapsed,
                allProjectsOpen,
                allProjectsShut,
                hideDone.isSelected());
        boolean gone = false;
        refilling = true;
        try {
            list.getItems().setAll(rows);
            digitOf.clear(); // the first nine chats as listed: Go to Session's order (AdeAttention#goToSession)
            for (Row row : rows) {
                if (row instanceof Item item) {
                    digitOf.put(item.record().id(), digitOf.size() + 1);
                    if (digitOf.size() == AdeSessions.GO_TO_COUNT) {
                        break;
                    }
                }
            }
            empty.setText(
                    records.isEmpty()
                            ? tr("ade.sessions.none")
                            : filter.getText().isBlank() && archived.isSelected()
                                    ? tr("ade.sessions.noneArchived")
                                    : filter.getText().isBlank() && hideDone.isSelected()
                                            ? tr("ade.sessions.allDone")
                                            : tr("ade.sessions.noMatch"));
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
     * The rows for {@code all} when the IDE has no project: the chats {@code filter} matches (title, folder or branch,
     * any case), archived ones only when {@code withArchived}, under Other folders by folder (see {@link #tree}). Pure
     * but for resolving the folders.
     */
    static List<Row> rows(List<SessionRecord> all, @Nullable String filter, boolean withArchived) {
        return tree(
                place(all, AdeProjects.Matcher.plain(List.of()), Set.of()),
                filter,
                withArchived,
                Set.of(),
                Set.of(),
                false);
    }

    /**
     * A heading's chats while the tree is made: the project or folder, its chats listed at the top level (top chats of
     * families among them), each family's other chats by its top chat's id, and the latest activity under it.
     */
    private static final class Bucket {
        final @Nullable Project project;
        final String folder;
        final List<SessionRecord> chats = new ArrayList<>();
        /**
         * The families of the top chats in {@link #chats} that have side sessions listed, by top chat id. Made at the
         * first, so a tree with no side sessions allocates what it did before them.
         */
        Map<String, Family> families = Map.of();
        /** Chats listed at the top level though they have a parent: by id, the title of that parent ("from …"). */
        Map<String, String> from = Map.of();

        void family(String topId, Family f) {
            if (families.isEmpty()) {
                families = new HashMap<>();
            }
            families.put(topId, f);
        }

        void from(String id, String parentTitle) {
            if (from.isEmpty()) {
                from = new HashMap<>();
            }
            from.put(id, parentTitle);
        }

        int count;
        long activity;

        Bucket(@Nullable Project project, String folder) {
            this.project = project;
            this.folder = folder;
        }
    }

    /** A top chat's family while the tree is made (docs/ade-side-sessions.md, "The sidebar"). */
    private static final class Family {
        /** Its side sessions listed under it in this view (not lifted into Needs you), in the catalog's order. */
        final List<SessionRecord> under = new ArrayList<>();
        /** Its side sessions listed in this view, lifted ones too: the badge's number. */
        int size;
        /** How many of those run a turn, and whether any waits on you: a folded family's dot. */
        int working;

        boolean wants;
        /** The newest activity in the family: a working child lifts its parent. */
        long activity;
        /** The top chat does not match the filter: it shows only for a side session that does. */
        boolean muted;
    }

    /** The fold key of a family, by its top chat's id (kept with the headings' folds in {@code ade-state.json}). */
    static String familyKey(String topId) {
        return "c:" + topId;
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
     * chats here, those lifted into Needs you too. The archived view keeps Needs you, the active sessions waiting on you
     * (ADE UI/UX review 2026-12-11, W9), and has no project without chats. While no project has a session, All projects
     * is open (V5), unless the user folded it. Pure.
     */
    static List<Row> tree(
            Placed placed,
            @Nullable String filter,
            boolean withArchived,
            Set<String> asking,
            Set<String> collapsed,
            boolean allOpen) {
        return tree(placed, filter, withArchived, asking, collapsed, allOpen, false);
    }

    /**
     * {@link #tree(Placed, String, boolean, Set, Set, boolean)}, with {@code allShut} when the user folded All projects
     * while it was open because no project had a session: it stays folded then. Pure.
     */
    static List<Row> tree(
            Placed placed,
            @Nullable String filter,
            boolean withArchived,
            Set<String> asking,
            Set<String> collapsed,
            boolean allOpen,
            boolean allShut) {
        return tree(placed, filter, withArchived, asking, collapsed, allOpen, allShut, false);
    }

    /**
     * {@link #tree(Placed, String, boolean, Set, Set, boolean, boolean)}, leaving out the chats marked done when
     * {@code hideDone} (the filter row's Hide done switch, G11), unless a filter is typed: the filter finds them. Only
     * in the active view. A top chat marked done stays, muted, for a side session that is not. Pure.
     */
    static List<Row> tree(
            Placed placed,
            @Nullable String filter,
            boolean withArchived,
            Set<String> asking,
            Set<String> collapsed,
            boolean allOpen,
            boolean allShut,
            boolean hideDone) {
        String needle = filter == null ? "" : filter.strip().toLowerCase(Locale.ROOT);
        boolean filtering = !needle.isEmpty();
        boolean hiding = hideDone && !filtering && !withArchived;
        List<SessionRecord> needsYou = new ArrayList<>();
        Map<String, Bucket> buckets = new LinkedHashMap<>();
        // A side session listed in this view goes with its top chat: its family's rows follow that chat's.
        Map<String, List<SessionRecord>> members = placed.families() ? new HashMap<>() : Map.of();
        if (placed.families()) {
            for (SessionRecord r : placed.records()) {
                if (r.archived() == withArchived) {
                    SessionRecord top = placed.topOf(r, withArchived);
                    if (top != r) {
                        members.computeIfAbsent(top.id(), k -> new ArrayList<>())
                                .add(r);
                    }
                }
            }
        }
        if (withArchived) {
            // Needs you stays in the archived view (W9): a switch to the archived sessions hid the ones waiting on you.
            for (SessionRecord r : placed.records()) {
                Project p = placed.of(r);
                if (!r.archived()
                        && wantsYou(r, asking)
                        && (matches(r, needle) || (p != null && nameMatches(p, needle)))) {
                    needsYou.add(r);
                }
            }
        }
        for (SessionRecord r : placed.records()) {
            if (r.archived() != withArchived || (!members.isEmpty() && placed.topOf(r, withArchived) != r)) {
                continue; // a side session: placed with its family below
            }
            Project p = placed.of(r);
            List<SessionRecord> family = members.getOrDefault(r.id(), List.of());
            boolean self = !(hiding && r.markedDone()) && (matches(r, needle) || (p != null && nameMatches(p, needle)));
            List<SessionRecord> shown = family;
            if (!family.isEmpty() && ((filtering && !self) || hiding)) {
                shown = new ArrayList<>();
                for (SessionRecord m : family) {
                    if ((self || !filtering || matches(m, needle)) && !(hiding && m.markedDone())) {
                        shown.add(m);
                    }
                }
            }
            if (!self && shown.isEmpty()) {
                continue;
            }
            String folder = r.projectFolder();
            String key = p != null ? projectKey(p) : folder.isBlank() ? NO_PROJECT_KEY : folderKey(folder);
            Bucket b = buckets.computeIfAbsent(key, k -> new Bucket(p, folder));
            b.count += 1 + shown.size();
            b.activity = Math.max(b.activity, r.updatedAt());
            boolean topLifted = !withArchived && wantsYou(r, asking);
            if (topLifted) {
                needsYou.add(r);
            } else {
                b.chats.add(r);
                if (r.hasParent()) {
                    String parent = placed.parentTitle(r);
                    if (parent != null) {
                        b.from(r.id(), parent); // its parent is archived, or listed in the other view
                    }
                }
            }
            if (shown.isEmpty()) {
                continue;
            }
            Family f = new Family();
            f.muted = !self;
            f.activity = r.updatedAt();
            f.size = shown.size();
            for (SessionRecord m : shown) {
                b.activity = Math.max(b.activity, m.updatedAt());
                f.activity = Math.max(f.activity, m.updatedAt());
                if (m.status() == SessionRecord.Status.WORKING) {
                    f.working++;
                }
                if (!withArchived && wantsYou(m, asking)) {
                    f.wants = true;
                    needsYou.add(m);
                } else if (topLifted) {
                    b.chats.add(m); // its top chat waits in Needs you: it lists apart, saying whose it is
                    String parent = placed.parentTitle(m);
                    if (parent != null) {
                        b.from(m.id(), parent);
                    }
                } else {
                    f.under.add(m);
                }
            }
            if (!topLifted) {
                b.family(r.id(), f);
            }
        }
        List<Row> out = new ArrayList<>();
        if (!needsYou.isEmpty()) {
            out.add(Group.title(Kind.NEEDS_YOU, tr("ade.sessions.needsYou"), needsYou.size()));
            needsYou.sort(IN_GROUP);
            for (SessionRecord r : needsYou) {
                Project p = placed.of(r);
                String parent = r.hasParent() ? placed.parentTitle(r) : null;
                out.add(new Item(
                        r,
                        p != null ? p.name() : placeOf(r.projectFolder()),
                        parent == null ? Nest.NONE : new Nest(0, 0, 0, false, null, parent, true, false)));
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
                inUse.add(new Bucket(p, AdeProjects.folderOf(p)));
                used.add(p.id());
            }
        }
        inUse.sort(Comparator.comparingLong((Bucket b) -> -b.activity)
                .thenComparing(b -> !placed.open().contains(projectIdOf(b)))
                .thenComparing(b -> nameOf(b).toLowerCase(Locale.ROOT)));
        for (Bucket b : inUse) {
            Project p = b.project;
            if (p != null) {
                addGroup(
                        out,
                        projectGroup(p, b.count, shut(projectKey(p), collapsed, filtering), false),
                        b,
                        collapsed,
                        filtering);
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
                // No project has a session yet (a first launch): the projects are where a session starts, so they
                // show, not folded under All projects (V5).
                boolean open = allOpen || filtering || (inUse.isEmpty() && !allShut);
                out.add(new Group(
                        Kind.ALL_PROJECTS,
                        ALL_PROJECTS_KEY,
                        tr("ade.sessions.allProjects", rest.size()),
                        rest.size(),
                        !open,
                        null,
                        "",
                        false));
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
                                false),
                        b,
                        collapsed,
                        filtering);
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
                            false),
                    none,
                    collapsed,
                    filtering);
        }
        return out;
    }

    /**
     * Pinned chats first, then the newest, the chats marked done after the others of their kind (G11): the order in
     * every heading.
     */
    private static final Comparator<SessionRecord> IN_GROUP = Comparator.comparing((SessionRecord r) -> !r.pinned())
            .thenComparing(SessionRecord::markedDone)
            .thenComparing(SessionCatalog.RECENT_FIRST);

    /**
     * Adds {@code heading} and, unless it is folded, its chats: pinned first, then the newest. A family sorts by its
     * newest member and follows its top chat's pin; its side sessions follow the top chat, newest first, each followed
     * by its own, unless the family is folded (its key in {@code collapsed}, and no filter typed).
     */
    private static void addGroup(List<Row> out, Group heading, Bucket b, Set<String> collapsed, boolean filtering) {
        out.add(heading);
        if (heading.collapsed()) {
            return;
        }
        if (b.families.isEmpty() && b.from.isEmpty()) {
            b.chats.sort(IN_GROUP);
            for (SessionRecord r : b.chats) {
                out.add(new Item(r));
                addProposals(out, r);
            }
            return;
        }
        b.chats.sort(Comparator.comparing((SessionRecord r) -> !r.pinned())
                .thenComparing(SessionRecord::markedDone)
                .thenComparing(r -> {
                    Family f = b.families.get(r.id());
                    return -(f == null ? r.updatedAt() : f.activity);
                })
                .thenComparing(SessionCatalog.RECENT_FIRST));
        for (SessionRecord r : b.chats) {
            Family f = b.families.get(r.id());
            String from = b.from.get(r.id());
            if (f == null) {
                out.add(new Item(
                        r, null, from == null ? Nest.NONE : new Nest(0, 0, 0, false, null, from, false, false)));
                addProposals(out, r);
                continue;
            }
            boolean folded = !filtering && collapsed.contains(familyKey(r.id()));
            AdeRowMarks.Dot urgent = !folded
                    ? null
                    : f.wants ? AdeRowMarks.Dot.NEEDS_YOU : f.working > 0 ? AdeRowMarks.Dot.WORKING : null;
            out.add(new Item(r, null, new Nest(0, f.size, f.working, folded, urgent, from, false, f.muted)));
            if (!folded) {
                addUnder(out, r.id(), f.under);
                addProposals(out, r);
            }
        }
    }

    /**
     * {@code under}'s rows below top chat {@code topId}: its children newest first, each followed by its own; one whose
     * parent is not listed here (lifted into Needs you, or filtered out) goes under the top chat itself.
     */
    private static void addUnder(List<Row> out, String topId, List<SessionRecord> under) {
        Map<String, List<SessionRecord>> byParent = new HashMap<>();
        Set<String> listed = new HashSet<>();
        for (SessionRecord m : under) {
            listed.add(m.id());
        }
        for (SessionRecord m : under) {
            String parent = m.parentId();
            String at = parent != null && listed.contains(parent) ? parent : topId;
            byParent.computeIfAbsent(at, k -> new ArrayList<>()).add(m);
        }
        for (List<SessionRecord> siblings : byParent.values()) {
            siblings.sort(SessionCatalog.RECENT_FIRST);
        }
        addChildren(out, topId, byParent, 0);
    }

    private static void addChildren(
            List<Row> out, String parentId, Map<String, List<SessionRecord>> byParent, int depth) {
        if (depth >= SessionCatalog.MAX_DEPTH) {
            return;
        }
        for (SessionRecord child : byParent.getOrDefault(parentId, List.of())) {
            out.add(new Item(child, null, new Nest(1, 0, 0, false, null, null, false, false)));
            addChildren(out, child.id(), byParent, depth + 1);
            addProposals(out, child);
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

    /**
     * Whether {@code r} waits on you: an answer, its folder's trust question, or a look at a failed turn not seen yet.
     * A failed chat that was shown (no longer unread) lists under its project with its red × dot, so an old failure does
     * not stay on top for good (#2255 review, P2). Pure.
     */
    static boolean wantsYou(SessionRecord r, Set<String> asking) {
        return asking.contains(r.id())
                || r.status() == SessionRecord.Status.NEEDS_YOU
                || (r.status() == SessionRecord.Status.FAILED && r.unread());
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

    /** {@link #detail(SessionRecord, long, String)} naming the agent always. Pure. */
    static String detail(SessionRecord r, long nowMillis) {
        return detail(r, nowMillis, null);
    }

    /** The longest a branch is in a row's second line; a longer one is cut in the middle (W12). */
    static final int BRANCH_MAX = 28;

    /**
     * A chat row's second line: how long ago it was used, pinned, its branch cut in the middle past
     * {@link #BRANCH_MAX}, and its agent unless that is {@code defaultAgent} (null: always). The age comes first, as it
     * is what the eye looks for: a long branch pushed it past the "…", and every row named the same agent (ADE UI/UX
     * review 2026-12-11, W12). Pure.
     */
    static String detail(SessionRecord r, long nowMillis, @Nullable String defaultAgent) {
        StringBuilder out =
                new StringBuilder(AgentCoordinator.relativeTimeLabel(r.updatedAt() / 1000, nowMillis / 1000));
        if (r.pinned()) {
            out.append(" · ").append(tr("ade.session.pinned"));
        }
        if (r.branch() != null && !r.branch().isBlank()) {
            out.append(" · ⎇ ").append(middleCut(r.branch(), BRANCH_MAX));
        }
        AcpAgentRegistry.AgentDef agent = AcpAgentRegistry.from(r.agentId());
        if (defaultAgent == null
                || !agent.id().equals(AcpAgentRegistry.from(defaultAgent).id())) {
            out.append(" · ").append(agent.displayName());
        }
        return out.toString();
    }

    /**
     * {@code text} cut to {@code max} characters with "…" in the middle, its start and its end kept (a branch's prefix
     * and its last words tell it apart); as it is when it fits. Never splits a character. Pure.
     */
    static String middleCut(String text, int max) {
        int length = text.codePointCount(0, text.length());
        if (length <= max) {
            return text;
        }
        int head = (max - 1) / 2;
        int tail = max - 1 - head;
        return text.substring(0, text.offsetByCodePoints(0, head))
                + "…"
                + text.substring(text.offsetByCodePoints(text.length(), -tail));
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
        } else if (code == KeyCode.BACK_SPACE && plain && !e.isShiftDown()) {
            // Backspace follows the letters typed, which went to the filter: it edits the filter while that has
            // text, and never archives (ADE UI/UX review 2026-12-11, W10). Delete does.
            String typed = filter.getText();
            if (!typed.isEmpty()) {
                filter.requestFocus();
                filter.setText(typed.substring(0, typed.offsetByCodePoints(typed.length(), -1)));
                filter.end();
            }
            e.consume();
        } else if ((code == KeyCode.DELETE && plain || code == KeyCode.BACK_SPACE && macDelete(e)) && r != null) {
            if (r.archived()) {
                actions.delete(r);
            } else {
                actions.archive(r, true);
            }
            e.consume();
        } else if (plain && !e.isShiftDown() && (code == KeyCode.UP || code == KeyCode.DOWN)) {
            move(code == KeyCode.DOWN ? 1 : -1); // over the open headings
            e.consume();
        } else if (plain
                && !e.isShiftDown()
                && (code == KeyCode.LEFT || code == KeyCode.RIGHT)
                && row instanceof Item it
                && familyKey(it, code == KeyCode.LEFT)) {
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
     * Whether {@code e} is ⌘⌫ on macOS, Finder's Move to Trash: a Mac keyboard's Delete key is Backspace, so that is
     * how a Mac archives, as the Delete key does elsewhere (W10).
     */
    private static boolean macDelete(KeyEvent e) {
        return com.editora.base.Os.isMac() && e.isMetaDown() && !e.isControlDown() && !e.isAltDown();
    }

    /**
     * Left or Right ({@code left}) on chat row {@code it}, as in a tree: on a family's top chat Right unfolds it and
     * Left folds it; Left on a side session goes to the chat it stands under. False when the key does nothing here.
     */
    private boolean familyKey(Item it, boolean left) {
        Nest n = it.nest();
        if (n.heads() && n.folded() != left) {
            setFamilyFolded(it.record().id(), left);
            return true;
        }
        if (!left || n.depth() == 0) {
            return false;
        }
        int at = list.getItems().indexOf(it);
        for (int i = at - 1; i >= 0; i--) {
            if (list.getItems().get(i) instanceof Item up && up.nest().depth() == 0) {
                list.getSelectionModel().select(i);
                list.scrollTo(i);
                return true;
            }
        }
        return false;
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

    /** The row menu's rows for the selected row, as a right-click makes them (tests). */
    List<MenuItem> menuRowsForTest() {
        fillMenu(menu);
        return List.copyOf(menu.getItems());
    }

    private void fillMenu(ContextMenu menu) {
        menu.getItems().clear();
        if (list.getSelectionModel().getSelectedItem() instanceof Proposed p) {
            MenuItem start = new MenuItem(tr("ade.proposal.start"));
            start.setOnAction(
                    e -> actions.startProposal(p.parent(), p.proposal().id()));
            MenuItem dismiss = new MenuItem(tr("ade.proposal.dismiss"));
            dismiss.setOnAction(
                    e -> actions.dismissProposal(p.parent(), p.proposal().id()));
            menu.getItems().addAll(start, dismiss);
            return;
        }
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
        menu.getItems().add(open);
        if (!r.archived()) {
            MenuItem beside = MenuChords.tag(new MenuItem(tr("ade.session.openBeside")), AdeSessions.OPEN_BESIDE);
            beside.setOnAction(e -> actions.openBeside(r));
            menu.getItems().add(beside);
            MenuItem side =
                    MenuChords.tag(new MenuItem(tr("ade.session.newSideSession")), AdeSessions.NEW_SIDE_SESSION);
            side.setOnAction(e -> actions.newSideSession(r));
            menu.getItems().add(side);
        }
        // A family's top chat: show or hide its side sessions from the menu too, as Left and Right do.
        if (list.getSelectionModel().getSelectedItem() instanceof Item it
                && it.nest().heads()) {
            MenuItem fold = new MenuItem(tr(
                    it.nest().folded() ? "ade.sessions.menu.showSideSessions" : "ade.sessions.menu.hideSideSessions"));
            fold.setOnAction(e -> setFamilyFolded(r.id(), !it.nest().folded()));
            menu.getItems().add(fold);
        }
        menu.getItems().addAll(rename, pin, unread);
        if (r.prNumber() > 0 && !r.archived()) {
            CheckMenuItem fix = MenuChords.tag(new CheckMenuItem(tr("ade.autofix.switch")), AdeSessions.AUTOFIX_TOGGLE);
            fix.setSelected(r.autofixOn());
            fix.setOnAction(e -> actions.toggleAutofix(r));
            menu.getItems().add(fix);
        }
        if (!r.archived()) {
            MenuItem done = MenuChords.tag(
                    new MenuItem(tr(r.markedDone() ? "ade.session.markNotDone" : "ade.session.markDone")),
                    AdeSessions.TOGGLE_DONE);
            done.setOnAction(e -> actions.toggleDone(r));
            menu.getItems().add(done);
        }
        menu.getItems().addAll(new SeparatorMenuItem(), archive);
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
        };
    }

    /**
     * {@code first} and {@code then} as one accessible text, joined as the language joins a list ("a, b"; "a，b" in
     * Chinese), not glued in code (ADE UI/UX review 2026-12-11, W15). Pure.
     */
    static String joined(String first, String then) {
        return tr("ade.accessible.join", first, then);
    }

    /** The width a chat's project name keeps before it ends in "…" (Needs you), at 100 %. */
    static final double PLACE_MIN = 64;

    /** A heading or a chat row. */
    private final class Cell extends ListCell<Row> {
        private final Label title = new Label();
        private final Label sub = new Label();
        private final Label place = new Label();
        /** A family's top chat: folds its side sessions. */
        private final Button fold = new Button();
        /** A family's top chat: "⑂ N", its side sessions. */
        private final Label badge = new Label();

        private final VBox text = new VBox(title, sub);
        /** The pull request's icon and the dot, or "…" under the pointer. */
        private final AdeRowIndicators marks = new AdeRowIndicators(hoverProperty(), this::showPr, this::more);

        /** The Go to Session digit, 1–9, while its modifiers are held (W13). */
        private final Label digit = new Label();

        /** A chat marked done: ✓ before its title, the row dimmed (G11). */
        private final Label doneMark = new Label("✓");

        private final HBox row = new HBox(digit, fold, doneMark, text, place, badge, marks);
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
            cells.add(this);
            title.getStyleClass().add("ade-session-title");
            title.setTextOverrun(OverrunStyle.ELLIPSIS);
            title.setMinWidth(0);
            sub.getStyleClass().add("ade-session-detail");
            sub.setTextOverrun(OverrunStyle.ELLIPSIS);
            sub.setMinWidth(0);
            place.getStyleClass().add("ade-session-place");
            // A short project name stays whole and the title gives way first; a long one ends in "…" past PLACE_MIN.
            place.minWidthProperty()
                    .bind(javafx.beans.binding.Bindings.createDoubleBinding(
                            () -> Math.min(place.prefWidth(-1), UiZoom.px(PLACE_MIN)),
                            place.textProperty(),
                            place.fontProperty(),
                            UiZoom.factorProperty()));
            place.setTextOverrun(OverrunStyle.ELLIPSIS);
            place.managedProperty().bind(place.visibleProperty());
            fold.getStyleClass().addAll("flat", "ade-group-chevron", "ade-family-chevron");
            fold.setFocusTraversable(false);
            fold.setMinWidth(Region.USE_PREF_SIZE);
            fold.managedProperty().bind(fold.visibleProperty());
            fold.setOnAction(e -> {
                if (getItem() instanceof Item it && !isEmpty()) {
                    setFamilyFolded(it.record().id(), !it.nest().folded());
                }
            });
            badge.getStyleClass().add("ade-family-badge");
            badge.setMinWidth(Region.USE_PREF_SIZE);
            badge.managedProperty().bind(badge.visibleProperty());
            digit.getStyleClass().add("ade-session-digit");
            digit.setMinWidth(Region.USE_PREF_SIZE);
            digit.managedProperty().bind(digit.visibleProperty());
            digit.setVisible(false);
            doneMark.getStyleClass().add("ade-session-done-mark");
            doneMark.setMinWidth(Region.USE_PREF_SIZE);
            doneMark.managedProperty().bind(doneMark.visibleProperty());
            doneMark.setVisible(false);
            ControlNames.tip(doneMark, tr("ade.sessions.markedDone"));
            drag.install(
                    this,
                    () -> getItem() instanceof Item it && !isEmpty()
                            ? it.record().id()
                            : null);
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
            getStyleClass()
                    .removeAll(
                            "ade-session-group-cell",
                            "ade-session-heading-cell",
                            "ade-session-nested",
                            "ade-session-child",
                            "ade-session-muted",
                            "ade-session-done");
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
                    group.setText(
                            g.kind() == Kind.NEEDS_YOU
                                    ? tr("ade.sessions.needsYouCount", g.name(), g.count())
                                    : g.name());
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
                // A folder's heading is its path: cut at the front, so its own name, the part that tells it from the
                // others, stays (Windows smoke 2026-12-11). Other headings are a name, cut at the end.
                name.setTextOverrun(g.kind() == Kind.FOLDER ? OverrunStyle.LEADING_ELLIPSIS : OverrunStyle.ELLIPSIS);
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
            rowsDrawn++;
            if (item instanceof Proposed p) {
                drawProposal(p);
                return;
            }
            drawChat((Item) item);
        }

        /** Draws proposal row {@code p}: dim, one step in, "Proposed: title" and how long it waits. */
        private void drawProposal(Proposed p) {
            getStyleClass().addAll("ade-session-child", "ade-session-muted");
            title.setText(tr("ade.proposal.row", p.proposal().title()));
            sub.setText(tr("ade.proposal.rowDetail"));
            place.setVisible(false);
            fold.setVisible(false);
            badge.setVisible(false);
            digit.setVisible(false);
            marks.setVisible(false);
            marks.setManaged(false);
            setAccessibleText(tr("ade.proposal.rowAccessible", p.proposal().title(), titleOf(p.parent())));
            setGraphic(row);
        }

        /**
         * Draws chat row {@code it}: its title, its second line, its project when listed apart, and its trailing
         * cluster. Run by the list, and alone when only this chat's pull request or readiness changed.
         */
        void drawChat(Item it) {
            SessionRecord r = it.record();
            Nest n = it.nest();
            marks.setVisible(true); // a proposal's row drawn in this cell before hid them
            marks.setManaged(true);
            SessionRecord.Status shownStatus = shownStatus(r);
            boolean ready = shownStatus == r.status() && readyToMerge(r);
            String parent = n.parent();
            title.setText(n.lifted() && parent != null ? tr("ade.sessions.lifted", parent, titleOf(r)) : titleOf(r));
            getStyleClass().removeAll("ade-session-child", "ade-session-muted", "ade-session-done");
            doneMark.setVisible(r.markedDone());
            if (r.markedDone()) {
                getStyleClass().add("ade-session-done");
            }
            if (n.depth() > 0) {
                getStyleClass().add("ade-session-child");
            }
            if (n.muted()) {
                getStyleClass().add("ade-session-muted");
            }
            fold.setVisible(n.heads());
            badge.setVisible(n.heads());
            String family = null;
            if (n.heads()) {
                fold.setText(n.folded() ? "▸" : "▾");
                String foldSaid =
                        tr(n.folded() ? "ade.sessions.expandFamily" : "ade.sessions.collapseFamily", titleOf(r));
                ControlNames.tip(fold, foldSaid);
                fold.setAccessibleText(foldSaid);
                badge.setText(tr("ade.sessions.familyBadge", n.children()));
                family = n.working() > 0
                        ? tr("ade.sessions.familyWorking", n.children(), n.working())
                        : tr("ade.sessions.family", n.children());
                ControlNames.tip(badge, family);
                if (n.folded()) {
                    family = joined(family, tr("ade.sessions.familyFolded"));
                }
            }
            title.getStyleClass().remove("ade-session-unread");
            if (r.unread()) {
                title.getStyleClass().add("ade-session-unread");
            }
            String line = detail(r, clock.getAsLong(), defaultAgent.get());
            sub.setText(
                    !n.lifted() && parent != null
                            ? tr("ade.sessions.fromLine", tr("ade.sessions.from", parent), line)
                            : line);
            String branch = r.branch();
            // The whole branch, when the line cuts it (W12).
            ControlNames.tip(
                    sub,
                    branch != null && branch.codePointCount(0, branch.length()) > BRANCH_MAX ? "⎇ " + branch : null);
            drawDigit();
            String where = it.place();
            place.setVisible(where != null);
            place.setText(where == null ? "" : where);
            AdeRowMarks.Pr pull = prOf(r);
            AdeRowMarks.Dot dot = AdeRowMarks.dotOf(shownStatus, r.unread());
            AdeRowMarks.Dot urgent = n.urgent();
            if (urgent != null && (dot == AdeRowMarks.Dot.NONE || dot == AdeRowMarks.Dot.UNREAD)) {
                dot = urgent; // a folded family shows its most urgent side session's dot
            }
            AdeRowMarks.Autofix fix = AdeRowMarks.Autofix.of(r, autofixFixing.contains(r.id()));
            marks.show(pull, ready, fix, dot, title.getText());
            setGraphic(row);
            // Unread is said, not only drawn bold; pinned is in the second line (M6 check P6, Pauta ACC-02). The dot's
            // state is said too, and the pull request: neither is colour alone (ACC-05).
            String said = tr(
                    r.unread() ? "ade.session.accessibleUnread" : "ade.session.accessible",
                    title.getText(),
                    ready
                            ? tr("ade.sessions.readyToMerge")
                            : tr("ade.status." + shownStatus.name().toLowerCase(Locale.ROOT)),
                    sub.getText());
            if (pull != null) {
                said = joined(said, pull.tooltip());
                if (fix != AdeRowMarks.Autofix.NONE) {
                    said = joined(said, fix.words());
                }
            }
            if (n.depth() > 0) {
                said = joined(tr("ade.sessions.sideSession"), said);
            }
            if (family != null) {
                said = joined(said, family);
            }
            if (r.markedDone()) {
                said = joined(said, tr("ade.sessions.markedDone"));
            }
            setAccessibleText(where == null ? said : joined(said, where));
        }

        /** The pull request's icon was clicked: the row is selected, and the PR pane shows its chat's. */
        private void showPr() {
            if (getItem() instanceof Item it && !isEmpty()) {
                list.getSelectionModel().select(getIndex());
                actions.showPr(it.record());
            }
        }

        /** "…" was clicked: the row's menu, at the button. */
        private void more(javafx.scene.Node anchor) {
            if (!isEmpty()) {
                openMenuAt(anchor, getIndex());
            }
        }

        /** The row's trailing cluster, for tests. */
        AdeRowIndicators marks() {
            return marks;
        }

        /** Shows the row's Go to Session digit while the digits show and the row is one of the first nine chats. */
        void drawDigit() {
            Integer n = digitsShown && !isEmpty() && getItem() instanceof Item it
                    ? digitOf.get(it.record().id())
                    : null;
            digit.setVisible(n != null);
            digit.setText(n == null ? "" : String.valueOf(n));
        }
    }
}
