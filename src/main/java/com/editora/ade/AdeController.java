package com.editora.ade;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import com.editora.badge.AppBadge;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.config.AdeWindowState;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.UiZoom;
import com.editora.ui.AdeChrome;
import com.editora.ui.AdeRailLayout;
import com.editora.ui.AdeWindow;
import com.editora.ui.CodeSheets;
import com.editora.ui.CommandPalette;
import com.editora.ui.MessageLog;
import com.editora.ui.OverlayHost;
import com.editora.ui.PaletteJump;
import com.editora.ui.Themes;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * One ADE window (docs/ade-plan.md, M3): the three columns of docs/ade-ui-design.md — the sessions sidebar, the open
 * chat's transcript and composer, and one side pane beside a stripe of pane buttons — under a header bar with the
 * menu, the window's title, an Alpha pill and Show IDE window, over a status bar whose left side is the echo area. The
 * sidebar, middle column and panes are its {@link Content} (the agent sessions, docs/ade-sessions.md, and the side
 * panes, docs/ade-side-panes.md); the window decides which pane shows ({@code tool.ade*}, kept in
 * {@code ade-state.json}).
 *
 * <p>Its chrome is the IDE window's, from {@link AdeChrome} (docs/ade-pauta-audit-2026-12.md, Pauta 6.2.0): the menu
 * bar's rows are command rows laid out with their chords (MENU-01, MENU-02), in the title bar on Windows and Linux and
 * on the system menu bar on macOS (WIN-03); the echo area colours errors and warnings and opens the window's Message
 * Log (WIN-16, DIAG-01); the Command Palette lists the window's commands, Quit among them (KBD-05, WIN-14); the UI
 * zoom has its three commands (WIN-12) and the status bar can be hidden (WIN-01).
 *
 * <p>The window has its own command registry and key dispatcher over the app's one keymap, so the IDE's chords
 * mean the same here. Its size, place and column widths are kept in {@code ade-state.json}
 * ({@link AdeWindowState}), read off the FX thread before the window is built and written when it closes or the
 * app quits. The window does not decide when the app quits: {@link Host#closed} tells the window manager, which
 * quits when no window of either kind is left (docs/ade-launch.md).
 */
public final class AdeController implements AdeWindow {

    private static final Logger LOG = Logger.getLogger(AdeController.class.getName());

    /** Command ids of the window's own commands; their titles are {@code command.<id>} in the catalogs. */
    public static final String SHOW_IDE = "ade.showIde";

    /** Show IDE window on the shown chat's project, not its worktree (U12): one row under Show IDE window. */
    public static final String SHOW_IDE_PROJECT = "ade.showIdeProject";

    public static final String CLOSE_WINDOW = "ade.closeWindow";
    /** The IDE's Open ADE; its chord flips between the two windows, so here it shows the IDE. */
    public static final String OPEN_ADE = "window.openAde";

    public static final String QUIT = "app.quit";

    /** The content's New Project… (docs/ade-projects.md, "New Project"): the File menu's first row. */
    public static final String NEW_PROJECT = "ade.newProject";

    /** The IDE's Show/Hide Chats: here it shows or hides the sessions sidebar. */
    public static final String TOGGLE_SIDEBAR = "agent.toggleChats";

    /** The window's Command Palette (KBD-05, PAL-01). */
    public static final String PALETTE = "palette.show";

    /** Opens the window's Message Log, as a click on the echo area does (WIN-16, MLOG-02). */
    public static final String MESSAGE_LOG = "view.messageLog";

    /** Shows or hides the status bar (WIN-01). */
    public static final String TOGGLE_STATUS_BAR = "view.toggleStatusBar";

    /** The UI zoom's three commands, the IDE's own (WIN-12). */
    public static final String UI_ZOOM_IN = "view.uiZoomIn";

    public static final String UI_ZOOM_OUT = "view.uiZoomOut";
    public static final String UI_ZOOM_RESET = "view.uiZoomReset";

    /**
     * The keymap's text zoom (Ctrl+= / Ctrl+- / Ctrl+0, ⌘= / ⌘- / ⌘0): the editor's text in an IDE window. The ADE
     * has no editor text, so here those keys run the UI zoom's commands, which zoom the window's content (P12 of
     * docs/ade-redesign-proposals-2026-12-12.md). The IDE window's keys keep their meaning: the aliases are this
     * window's dispatcher's alone.
     */
    public static final String TEXT_ZOOM_IN_ALIAS = "view.textZoomIn";

    public static final String TEXT_ZOOM_OUT_ALIAS = "view.textZoomOut";
    public static final String TEXT_ZOOM_RESET_ALIAS = "view.textZoomReset";

    /**
     * Switches the window between Comfortable and Compact density, Settings' "Density" (P12): the {@link #COMPACT}
     * style class on the window's root tightens the sidebar's rows, the transcript, the header, the composer and the
     * rail ({@code ade.css}, "P12 density").
     */
    public static final String TOGGLE_DENSITY = "ade.toggleDensity";

    /** The window root's style class while the density is Compact. */
    public static final String COMPACT = "ade-compact";

    /** The IDE's region cycle (ACC-06): here sidebar → transcript → side pane, and back. */
    public static final String NEXT_REGION = "window.other";

    public static final String PREVIOUS_REGION = "window.otherReverse";

    /** Lists every command that has a key, with its key (UX item 16; the IDE's Keyboard Shortcuts command). */
    public static final String SHOW_KEYS = "help.keyboardShortcuts";

    /**
     * The command whose key lists the keys in this window: the keymap's Toggle Comment (Ctrl+/, ⌘/), which has nothing
     * to comment here. One keymap entry serves both windows, as the sidebar toggle's does.
     */
    public static final String SHOW_KEYS_ALIAS = "edit.toggleComment";

    /** The content's Find in Transcript: run on the keymap's Find, wherever the focus is (ADE UI/UX review, W6). */
    public static final String FIND_IN_TRANSCRIPT = "ade.transcript.find";

    /** The keymap's Find (Ctrl+F, ⌘F, C-s): the key Find in Transcript runs on here. */
    public static final String FIND_ALIAS = "find.show";

    /** The content's Search Sessions: run on the keymap's Find in Files (Ctrl+Shift+F, ⌘⇧F). */
    public static final String SEARCH_SESSIONS = "ade.searchSessions";

    /** The keymap's Find in Files: the key Search Sessions runs on here. */
    public static final String SEARCH_ALIAS = "search.inFiles";

    /**
     * Jump To…: the Command Palette opened on the sessions, the projects, the commands and the transcripts' text,
     * ranked together (P10 of docs/ade-redesign-proposals-2026-12-12.md). Ctrl+K (⌘K) in the CUA keymaps; the keymaps
     * whose Ctrl+K is the IDE's (Emacs, IntelliJ, VS Code, Sublime) reach it on their Search Everywhere key.
     */
    public static final String JUMP = "ade.jump";

    /** The keymap's Search Everywhere: in this window it opens Jump To…, the window's search of everything. */
    public static final String JUMP_ALIAS = "search.everywhere";

    /**
     * The keymap's commands whose key runs one of this window's in its stead, from anywhere in the window, the
     * composer included: the IDE's command means the same here, on its own key (W6). Each alias's key shows on the
     * command's menu row and palette line. A terminal pane keeps the keys it takes (KeyDispatcher's shell keys).
     */
    static final Map<String, String> KEY_ALIASES = Map.of(
            SHOW_KEYS_ALIAS,
            SHOW_KEYS,
            FIND_ALIAS,
            FIND_IN_TRANSCRIPT,
            SEARCH_ALIAS,
            SEARCH_SESSIONS,
            JUMP_ALIAS,
            JUMP,
            TEXT_ZOOM_IN_ALIAS,
            UI_ZOOM_IN,
            TEXT_ZOOM_OUT_ALIAS,
            UI_ZOOM_OUT,
            TEXT_ZOOM_RESET_ALIAS,
            UI_ZOOM_RESET);

    /**
     * The IDE's Settings: here the Settings window on AI Agent ▸ ADE sessions, an IDE window's; with no IDE window
     * open, the ADE's own settings in a picker ({@code ade.changeSetting}), and a link to the whole window (W4).
     */
    public static final String SETTINGS = "view.settings";

    /** The ADE's own settings in a picker, as the IDE's palette has them: the content registers it (W4). */
    public static final String CHANGE_SETTING = "ade.changeSetting";

    /** The ADE's page of the user guide, in the copy bundled with this build when there is one (W7). */
    public static final String HELP_GUIDE = "ade.help.guide";

    /** The IDE's Report a Problem, over this window (W7). */
    public static final String REPORT_PROBLEM = "help.reportProblem";

    /** The content's Go to Next Waiting, which the header's waiting pill runs (W5). */
    public static final String NEXT_WAITING = "ade.nextWaiting";

    private final Host host;
    private final SharedConfig shared;
    private final KeymapManager keymap;
    private final Stage stage;
    private final Consumer<Stage> decorate;
    private @Nullable Path project;

    private final CommandRegistry registry = new CommandRegistry();
    /** The scene root's overlay layer: the Command Palette and the Message Log are cards in it (KBD-07). */
    private final OverlayHost overlay = new OverlayHost();

    /** The overlay layer cards are shown in: pickers a content's commands open go there too. */
    @Override
    public OverlayHost overlay() {
        return overlay;
    }

    private final AdeChrome.EchoArea echo = new AdeChrome.EchoArea(() -> registry.run(MESSAGE_LOG), () -> overlay);
    private final Hyperlink echoAction = new Hyperlink();
    private @Nullable CommandPalette palette;
    private AdeChrome.@Nullable Menus menus;
    private @Nullable Region statusBar;
    private @Nullable Button showIdeButton;
    /** "⚠ 2 waiting": the sessions waiting on you, in the header; runs Go to Next Waiting. Hidden at none (W5). */
    private final Button waitingPill = new Button();

    private @Nullable Content content;
    private @Nullable SplitPane columns;
    private @Nullable Region sidebar;
    private @Nullable Region sidePane;
    /** The middle column: the content's centre. */
    private @Nullable Region center;

    /** The rail of side pane buttons, at the window's right edge or its left ({@link AdeRailLayout#left}). */
    private @Nullable Region rail;

    /** The window's frame: the menu and header on top, the columns, the rail at one edge, the status bar. */
    private @Nullable BorderPane frame;

    private @Nullable Panes panes;

    /**
     * The split's place in the window, with the side pane laid over it from the right while the window is narrower
     * than {@link AdeWindowState#OVERLAY_BELOW} (P7 of docs/ade-redesign-proposals-2026-12-12.md).
     */
    private @Nullable StackPane middle;

    /** Whether the side pane lies over the transcript now (a narrow window), rather than in the split. */
    private boolean overlaid;

    /** The session whose side pane shows, by record id; null before the first (P7). */
    private @Nullable String paneSession;

    /** Whether review mode shows over the middle column (P8): the side pane column is then closed. */
    private boolean reviewing;

    /**
     * The side pane that was open as review mode opened, which comes back as it closes; null for none (P8). Switching
     * sessions meanwhile sets it to the new session's own.
     */
    private @Nullable String paneBeforeReview;

    /**
     * Whether the user has dragged a divider. Until then the side columns are set from the saved widths whenever the
     * split's width changes: on Windows at 200 % the split is first laid out narrower than the window it ends up in.
     */
    private boolean dividerMoved;
    /** The state the window was built from; what is not measured from the window is written back as read. */
    private AdeWindowState state = new AdeWindowState();

    private boolean built;
    private boolean closed;

    /** The window's root, {@code .ade-window}: it carries {@link #COMPACT} while the density is Compact (P12). */
    private @Nullable Region windowRoot;

    private AdeController(
            Host host,
            SharedConfig shared,
            KeymapManager keymap,
            Stage stage,
            @Nullable Path project,
            Consumer<Stage> decorate) {
        this.host = host;
        this.shared = shared;
        this.keymap = keymap;
        this.stage = stage;
        this.project = project;
        this.decorate = decorate;
    }

    /**
     * Opens an ADE window on {@code stage}: its saved state is read on a thread of its own and the window is built
     * and shown on the FX thread when it lands. {@code project} (may be {@code null}) is the folder it opens on;
     * {@code decorate} gives the stage the app's icons.
     */
    public static AdeController open(
            Host host,
            SharedConfig shared,
            KeymapManager keymap,
            Stage stage,
            @Nullable Path project,
            Consumer<Stage> decorate) {
        AdeController window = new AdeController(host, shared, keymap, stage, project, decorate);
        shared.readAdeStateAsync()
                .whenComplete((read, failure) -> Platform.runLater(() -> {
                    if (failure != null) {
                        LOG.log(Level.WARNING, "Could not read the ADE window's state; using the defaults", failure);
                    }
                    window.build(read != null ? read : new AdeWindowState());
                }));
        return window;
    }

    /** The window's stage. */
    @Override
    public Stage stage() {
        return stage;
    }

    /** The folder the window was opened on, or {@code null}. */
    @Override
    public @Nullable Path project() {
        return project;
    }

    /** Whether the window has been built and shown (its state was read). */
    public boolean isBuilt() {
        return built;
    }

    /** Whether the window was closed (by the user, its Close command, or a quit). */
    @Override
    public boolean isClosed() {
        return closed;
    }

    /** The window's command registry: its menu rows and chords run through it. */
    public CommandRegistry registry() {
        return registry;
    }

    /**
     * Brings the window to the front, on {@code project} when one is given (an IDE's Open ADE, a second {@code
     * editora --ade --project X}). Before it is built, the project is kept for the build.
     */
    @Override
    public void focus(@Nullable Path project) {
        if (project != null) {
            this.project = project;
            showProject();
            Content filled = content;
            if (built && !closed && filled != null) {
                filled.openOnProject(project);
            }
        }
        if (built && !closed) {
            if (!stage.isShowing()) {
                stage.show(); // hidden in the tray (docs/ade-tray.md)
            }
            if (stage.isIconified()) {
                stage.setIconified(false);
            }
            stage.toFront();
            stage.requestFocus();
        }
    }

    private void build(AdeWindowState read) {
        if (closed || built) {
            return;
        }
        state = read;
        Content filled = host.content(this);
        this.content = filled;
        registerCommands();
        filled.register(registry, echoArea());
        filled.restoreState(read);
        Path on = project;
        if (on != null) {
            filled.openOnProject(on); // after the restore: the project asked for wins over the chat kept
        }
        MenuChords.setChords(keymap::displayChords); // an ADE-only launch has no IDE window to set it

        Region sessions = filled.sidebar();
        sessions.getStyleClass().add("ade-sidebar");
        Region transcript = filled.center();
        transcript.getStyleClass().add("ade-transcript-column");
        filled.title().addListener((o, was, now) -> showProject());
        filled.place().addListener((o, was, now) -> showProject());
        filled.waiting().addListener((o, was, now) -> showWaiting());
        Panes sides = filled.panes();
        Region pane = sides.view();
        pane.getStyleClass().add("ade-side-pane");
        // A hidden column is out of the split: an unmanaged item would still have its slot and its divider.
        Columns split = new Columns(transcript);
        if (read.sidebarVisible) {
            if (read.panesLeft) {
                split.getItems().addLast(sessions); // the side panes have the left edge (docs/ade-side-panes.md)
            } else {
                split.getItems().addFirst(sessions);
            }
        }
        // The column starts closed: the transcript gets the width, and each session shows its own pane as it was left
        // (P7; the pane never opens by itself, decision D3).
        state.paneVisible = false;
        split.getStyleClass().add("ade-columns");
        SplitPane.setResizableWithParent(sessions, false);
        SplitPane.setResizableWithParent(pane, false);
        sessions.setMinWidth(UiZoom.px(AdeWindowState.MIN_SIDEBAR_WIDTH));
        pane.setMinWidth(UiZoom.px(AdeWindowState.MIN_PANE_WIDTH));
        split.resized = () -> {
            if (!dividerMoved) {
                applyDividers();
            }
        };
        split.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            if (onDivider(e.getTarget())) {
                dividerMoved = true;
            }
        });
        // The middle column asking for more room (the split view opened) takes it from the side columns.
        transcript
                .minWidthProperty()
                .addListener((o, was, now) -> centerMinChanged(was.doubleValue(), now.doubleValue()));
        this.columns = split;
        this.center = transcript;
        this.sidebar = sessions;
        this.sidePane = pane;
        this.panes = sides;
        sides.show(null);
        // Below 1,100 px the pane lies over the transcript: Esc, or a click outside it, closes it (P7).
        // A list or tree takes Esc for itself, so the pane hears it first; the Terminal and Preview panes keep it for
        // the shell and the page, and close on an Esc nothing in them took.
        pane.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (plainEscape(e) && !KEEPS_ESCAPE.contains(state.pane)) {
                hidePane();
                e.consume();
            }
        });
        pane.addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (plainEscape(e)) {
                hidePane();
                e.consume();
            }
        });
        StackPane over = new StackPane(split);
        over.getStyleClass().add("ade-pane-layer");
        over.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            if (overlaid && !(e.getTarget() instanceof Node n && contains(pane, n))) {
                hidePane(); // a click outside the pane laid over the transcript closes it, and still acts
            }
        });
        over.widthProperty().addListener((o, was, now) -> sizeOverlay());
        this.middle = over;
        Region stripe = sides.stripe(id -> registry.run(AdeWindow.paneCommand(id)));
        sides.setOnHide(this::hidePane); // the column's hide button and the open pane's stripe button (W21)
        sides.arrange(AdeRailLayout.of(read)); // its order, hidden buttons and edge, as the user left them
        sides.setOnArrange(this::arrangeRail); // a drag along it, or a row of its right-click menus
        stripe.getStyleClass().add("ade-pane-stripe");
        this.rail = stripe;

        echo.say(tr("ade.echo.ready"));
        echoAction.getStyleClass().add("ade-echo-action");
        echoAction.setVisible(false);
        echoAction.setManaged(false);
        HBox status = UiZoom.spacing(UiZoom.padding(new HBox(echo.node(), echoAction), 2, 10, 2, 10), 6);
        status.setAlignment(Pos.CENTER_LEFT);
        status.getStyleClass().add("ade-status-bar");
        status.setAccessibleRole(AccessibleRole.TEXT);
        status.setAccessibleText(tr("ade.statusBar"));
        status.setVisible(read.statusBarVisible);
        status.setManaged(read.statusBarVisible);
        this.statusBar = status;

        java.util.function.Supplier<Map<String, String>> chords = AdeChrome.chordsWithAliases(
                keymap::displayChords,
                Map.of(
                        SHOW_IDE,
                        OPEN_ADE,
                        SHOW_KEYS,
                        SHOW_KEYS_ALIAS,
                        FIND_IN_TRANSCRIPT,
                        FIND_ALIAS,
                        SEARCH_SESSIONS,
                        SEARCH_ALIAS,
                        JUMP,
                        JUMP_ALIAS,
                        UI_ZOOM_IN,
                        TEXT_ZOOM_IN_ALIAS,
                        UI_ZOOM_OUT,
                        TEXT_ZOOM_OUT_ALIAS,
                        UI_ZOOM_RESET,
                        TEXT_ZOOM_RESET_ALIAS));
        AdeChrome.Menus bar = AdeChrome.menus(registry, chords, menuDefs(filled), filled::unavailable);
        bar.sayUnavailableIn(echo::say);
        bar.node().getStyleClass().add("ade-menu-bar");
        this.menus = bar;
        filled.setOnAvailabilityChanged(bar::refreshEnablement);
        filled.setOnReviewMode(this::reviewMode);
        HBox header = header(filled);
        BorderPane root = new BorderPane(over);
        this.frame = root;
        placeRail();
        // On Windows and Linux the menu bar is in the title bar (WIN-03); on macOS it is the system's, and the bar
        // node draws nothing in the window.
        Node showIde = header.getChildren().getLast(); // the button, or the switch in its place
        root.setTop(
                stage.getStyle() == StageStyle.EXTENDED
                        ? AdeChrome.titleBar(bar.node(), header, showIde)
                        : new VBox(bar.node(), header));
        root.setBottom(status);
        root.getStyleClass().add("ade-window");
        this.windowRoot = root;
        applyDensity();
        StackPane sceneRoot = new StackPane(root);
        overlay.install(sceneRoot);
        // A card's command is grayed while its card does not show, a header command while the session shown does not
        // suit it, each saying why (KBD-04).
        CommandPalette commands = new CommandPalette(registry, keymap, () -> c -> filled.unavailable(c.id()) == null);
        commands.setDisabledReason(c -> filled.unavailable(c.id()));
        commands.setOverlayHost(overlay);
        // One name and one key per command, as the menu bar shows them (W1, W6).
        commands.setOwnTitles(AdeChrome::ownTitle);
        commands.setChords(chords);
        PaletteJump.Source jumps = filled.jumpSource();
        if (jumps != null) {
            commands.setJumpSource(jumps, JUMP); // Ctrl+K: sessions, projects and transcript text too (P10)
        }
        this.palette = commands;

        Scene scene = new Scene(sceneRoot, UiZoom.px(read.width), UiZoom.px(read.height));
        scene.widthProperty().addListener((o, was, now) -> placeColumn());
        scene.setFill(Themes.backgroundFor(shared.getSettings().getTheme()));
        for (String sheet : AdeChrome.sheets()) { // app.css, then the ADE's own ade.css
            scene.getStylesheets().add(UiZoom.sheet(sheet));
        }
        CodeSheets.apply(scene, shared.getSettings().getEditorTheme()); // syntax colours, as the IDE window has them
        KeyDispatcher keys = new KeyDispatcher(registry, keymap, this::say);
        // The keymap's Toggle Comment key lists the keys here, its Find finds in the transcript and its Find in Files
        // searches the sessions, wherever the focus is (the composer too, which a text command's key is otherwise left
        // to): KEY_ALIASES.
        keys.setPreDispatch((token, target) -> runAlias(keymap.commandFor(token)));
        keys.install(scene);

        stage.setScene(scene);
        decorate.accept(stage);
        showProject();
        place(read);
        stage.setOnCloseRequest(e -> {
            if (host.hideToTray(this)) {
                e.consume(); // hidden in the tray: its sessions go on (docs/ade-tray.md)
                saveState();
                return;
            }
            if (!filled.mayClose()) {
                e.consume(); // the user kept the chats that work
                return;
            }
            closedByUser();
        });
        stage.show();
        built = true;
        sides.setOnSession(this::sessionShown); // told at once of a session shown already
        hidePaneWithoutRoom(); // a split view restored before the window had a width
        applyDividers();
        host.shown(this);
    }

    /** Sets the dividers so the shown side columns have the widths in {@link #state}, at the split's width now. */
    private void applyDividers() {
        SplitPane split = columns;
        if (split == null || split.getWidth() <= 0) {
            return;
        }
        Region middle = center;
        double centerMin = middle == null ? 0 : Math.max(0, middle.minWidth(-1));
        // A pane laid over the transcript is no column of the split: it has no divider and takes no width there.
        split.setDividerPositions(
                dividers(contentWidth(split), dividerWidth(split), state, centerMin, inColumns(sidePane)));
    }

    /** {@code split}'s width inside its insets. */
    private static double contentWidth(SplitPane split) {
        return split.getWidth()
                - split.getInsets().getLeft()
                - split.getInsets().getRight();
    }

    /** The width of {@code split}'s dividers; 0 when it has none. */
    private static double dividerWidth(SplitPane split) {
        Node divider = split.lookup(".split-pane-divider");
        if (divider instanceof Region r) {
            r.applyCss(); // a divider the skin has just made (the sidebar shown again) has no padding yet
            return r.prefWidth(-1);
        }
        return 0;
    }

    /**
     * Hides the side pane, saying so, when the middle column's minimum width does not fit beside it even with the
     * side columns at their minimum widths: the split view opened in a narrow window (M6 smoke S2). The pane's
     * stripe button shows it again.
     */
    private void hidePaneWithoutRoom() {
        SplitPane split = columns;
        Region column = sidePane;
        Region middle = center;
        Panes sides = panes;
        if (split == null
                || column == null
                || middle == null
                || sides == null
                || split.getWidth() <= 0
                || !split.getItems().contains(column)) {
            return;
        }
        double divider = dividerWidth(split);
        double needed = Math.max(0, middle.minWidth(-1)) + UiZoom.px(AdeWindowState.MIN_PANE_WIDTH) + divider;
        if (inColumns(sidebar)) {
            needed += UiZoom.px(AdeWindowState.MIN_SIDEBAR_WIDTH) + divider;
        }
        if (needed <= contentWidth(split)) {
            return;
        }
        boolean focused = contains(column, focusOwner());
        split.getItems().remove(column);
        state.paneVisible = false;
        sides.show(null);
        Content filled = content;
        if (focused && filled != null) {
            focusInto(filled.focusedCenter(), filled.taskCard());
        }
        say(tr("ade.split.paneHidden"));
    }

    /**
     * The middle column's minimum width went from {@code was} to {@code now}: the side columns are set again, so it
     * gets that room (M6 smoke S2). Growing, the widths shown now are kept first, so the columns go back to them when
     * it shrinks again.
     */
    private void centerMinChanged(double was, double now) {
        if (now > was) {
            state.sidebarWidth = shownWidth(sidebar, state.sidebarWidth);
            state.paneWidth = shownWidth(sidePane, state.paneWidth);
            hidePaneWithoutRoom();
        }
        applyDividers();
    }

    /**
     * The divider positions that give the shown side columns of {@code s} their widths in a split whose content is
     * {@code size} wide, with dividers {@code divider} wide: none, one, or two. A position is where the divider's
     * centre goes (JavaFX's SplitPane), so the column before it ends half a divider earlier. Pure.
     */
    static double[] dividers(double size, double divider, AdeWindowState s) {
        return dividers(size, divider, s, 0);
    }

    /**
     * As {@link #dividers(double, double, AdeWindowState)}, leaving the middle column at least {@code centerMin}
     * wide: the side pane narrows first, then the sidebar, neither below its minimum width (M6 smoke S2). Pure.
     */
    static double[] dividers(double size, double divider, AdeWindowState s, double centerMin) {
        return dividers(size, divider, s, centerMin, true);
    }

    /**
     * As {@link #dividers(double, double, AdeWindowState, double)}, the side pane counted as a column only while it is
     * {@code docked} in the split: one laid over the transcript (a narrow window) has no divider there. With the side
     * panes at the left edge its position would otherwise be taken for the sidebar's. Pure.
     */
    static double[] dividers(double size, double divider, AdeWindowState s, double centerMin, boolean docked) {
        double[] right = sidebarLeftDividers(size, divider, s, centerMin, s.paneVisible && docked);
        if (!s.panesLeft) {
            return right;
        }
        // The side panes at the left edge, the sidebar at the right: the same widths, mirrored.
        double[] mirrored = new double[right.length];
        for (int i = 0; i < right.length; i++) {
            mirrored[i] = 1 - right[right.length - 1 - i];
        }
        return mirrored;
    }

    /** {@link #dividers(double, double, AdeWindowState, double)} with the sidebar at the left, the side pane at the right. */
    private static double[] sidebarLeftDividers(
            double size, double divider, AdeWindowState s, double centerMin, boolean paneShown) {
        double w = Math.max(1, size);
        double half = Math.max(0, divider) / 2;
        double sidebarWidth = s.sidebarVisible ? UiZoom.px(s.sidebarWidth) : 0;
        double paneWidth = paneShown ? UiZoom.px(s.paneWidth) : 0;
        int dividers = (s.sidebarVisible ? 1 : 0) + (paneShown ? 1 : 0);
        double missing =
                centerMin <= 0 ? 0 : centerMin + sidebarWidth + paneWidth + dividers * Math.max(0, divider) - w;
        if (missing > 0 && paneShown) {
            double give = Math.max(0, Math.min(missing, paneWidth - UiZoom.px(AdeWindowState.MIN_PANE_WIDTH)));
            paneWidth -= give;
            missing -= give;
        }
        if (missing > 0 && s.sidebarVisible) {
            sidebarWidth -= Math.max(0, Math.min(missing, sidebarWidth - UiZoom.px(AdeWindowState.MIN_SIDEBAR_WIDTH)));
        }
        double left = s.sidebarVisible ? Math.min(0.45, (sidebarWidth + half) / w) : 0;
        double right = Math.min(0.95, Math.max(left + 0.1, 1 - (paneWidth + half) / w));
        if (s.sidebarVisible && paneShown) {
            return new double[] {left, right};
        }
        if (s.sidebarVisible) {
            return new double[] {left};
        }
        return paneShown ? new double[] {right} : new double[0];
    }

    /**
     * The window's columns: a split that calls {@link #resized} once its own resize pass is done. When a split's
     * width changes, {@code SplitPaneSkin} keeps the columns that are not resizable with it (the sidebar and the side
     * pane) at the widths they had and gives the change to the transcript, over any divider positions set before the
     * pass. So the saved widths, set from a width listener, were lost: a split laid out narrower first (Windows at
     * 200 %) kept its narrow side columns once wide. {@link #resized} may set the dividers; the split is then laid
     * out again, in the same pass, with them.
     */
    private static final class Columns extends SplitPane {
        Runnable resized = () -> {};
        private double laidOutWidth = -1;

        Columns(Node... items) {
            super(items);
        }

        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            double width = getWidth();
            if (width > 0 && width != laidOutWidth) {
                laidOutWidth = width;
                resized.run();
                super.layoutChildren();
            }
        }
    }

    /** Whether {@code target} is a split pane's divider, or inside one. */
    private static boolean onDivider(@Nullable Object target) {
        for (Node n = target instanceof Node node ? node : null; n != null; n = n.getParent()) {
            if (n.getStyleClass().contains("split-pane-divider")) {
                return true;
            }
        }
        return false;
    }

    /**
     * The header bar: the ADE mark with its Alpha pill, the sessions waiting on you, and Show IDE window, beside the
     * menu bar (WIN-03). The session shown is not repeated here: its title, branch and state are the session header's,
     * the one place for the session (P9 of docs/ade-redesign-proposals-2026-12-12.md). The window's own title still
     * names it, for the taskbar.
     */
    private HBox header(Content filled) {
        Label title = new Label(tr("ade.title"));
        title.getStyleClass().add("ade-title");
        Label alpha = new Label(tr("settings.alpha"));
        alpha.getStyleClass().addAll("settings-stage-pill", "settings-alpha-pill", "ade-alpha-pill");
        alpha.setAccessibleText(tr("ade.alpha.accessible"));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        // An icon with its chord in the tooltip, not a large text button (P1 of
        // docs/ade-redesign-proposals-2026-12-12.md).
        Button showIde = AdeChrome.showIdeButton(() -> registry.run(SHOW_IDE));
        String tip = showIdeTip();
        ControlNames.tip(showIde, tip);
        showIde.setAccessibleText(tip); // TBAR-01: the name says the chord too
        showIdeButton = showIde;
        waitingPill.getStyleClass().add("ade-needs-you-pill");
        waitingPill.setOnAction(e -> registry.run(NEXT_WAITING));
        waitingPill.setFocusTraversable(false); // Go to Next Waiting, its menu row and the palette reach it (KBD-15)
        waitingPill.setVisible(false);
        waitingPill.setManaged(false);
        Region views = filled.perspectives(() -> registry.run(SHOW_IDE)); // C12 of docs/design/ade/comparison-plan.md
        HBox header = UiZoom.spacing(new HBox(title, alpha, spacer, waitingPill, views == null ? showIde : views), 8);
        UiZoom.padding(header, 4, 8, 4, 12);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("ade-header");
        return header;
    }

    /**
     * Runs the window's command that {@code bound} (the command the keymap binds to the key pressed) stands for here
     * ({@link #KEY_ALIASES}); false, leaving the key alone, when it stands for none. Find and Find in Files are left to
     * a card in the overlay layer (the palette, a picker): their keys are typing there.
     */
    public boolean runAlias(@Nullable String bound) {
        String standsFor = bound == null ? null : KEY_ALIASES.get(bound);
        if (standsFor == null || !SHOW_KEYS.equals(standsFor) && overlay.isShowing()) {
            return false;
        }
        return registry.run(standsFor);
    }

    /**
     * The sessions waiting on you, in the header's pill and the title bar: "⚠ 2 waiting" and "(2 waiting) …", so a
     * session that needs you shows with the sidebar hidden and from the taskbar (W5). Nothing at none.
     */
    private void showWaiting() {
        Content filled = content;
        int count = filled == null ? 0 : filled.waiting().get();
        boolean any = count > 0;
        waitingPill.setText(tr("ade.waiting.pill", count));
        String tip = waitingTip(count);
        ControlNames.tip(waitingPill, tip);
        waitingPill.setAccessibleText(tip);
        waitingPill.setVisible(any);
        waitingPill.setManaged(any);
        showProject();
        // The app icon's count, every ADE window's together; a window behind others asks for attention on Windows.
        AppBadge.get().waiting(this, closed ? 0 : count, stage.isFocused(), stage.getTitle());
    }

    /** The waiting pill's tooltip and name: how many wait, and Go to Next Waiting with its chord (TBAR-01). */
    private String waitingTip(int count) {
        String chord = keymap.displayChord(NEXT_WAITING);
        String go = AdeChrome.withChord(tr("ade.waiting.go"), chord);
        return tr("ade.waiting.tooltip", count, go);
    }

    /** The number of sessions waiting on you the header shows; 0 when the pill is hidden (tests). */
    public int waitingShown() {
        return waitingPill.isVisible() ? waitingCount() : 0;
    }

    private int waitingCount() {
        Content filled = content;
        return filled == null ? 0 : filled.waiting().get();
    }

    /** Runs what a click on the header's waiting pill runs (tests). */
    public void pressWaitingPill() {
        waitingPill.fire();
    }

    /** Show IDE window's tooltip and name: its words and the shared chord that shows the IDE (TBAR-01, TBAR-03). */
    private String showIdeTip() {
        String chord = keymap.displayChord(OPEN_ADE);
        return chord == null ? tr("command." + SHOW_IDE) : tr("ade.showIde.tooltip", chord);
    }

    /**
     * The menu bar's menus: File (New Project, Close Window, Quit), the content's Session menu, View (the palette, Settings, the
     * status bar, the Message Log and the UI zoom), Window (the sidebar, the Side Panes, the region cycle, Show IDE
     * Window) and Help (the ADE's guide, Report a Problem, Keyboard Shortcuts; W7). Every row is a command (MENU-01).
     */
    private static List<AdeChrome.MenuDef> menuDefs(Content filled) {
        return List.of(
                new AdeChrome.MenuDef("menubar.file", rows(NEW_PROJECT, null, CLOSE_WINDOW, null, QUIT)),
                new AdeChrome.MenuDef("ade.menu.session", filled.menuRows(), filled.menuSubmenus()),
                new AdeChrome.MenuDef(
                        "menubar.view",
                        rows(
                                PALETTE,
                                JUMP,
                                SETTINGS,
                                null,
                                TOGGLE_STATUS_BAR,
                                MESSAGE_LOG,
                                null,
                                UI_ZOOM_IN,
                                UI_ZOOM_OUT,
                                UI_ZOOM_RESET,
                                TOGGLE_DENSITY)),
                new AdeChrome.MenuDef(
                        "menubar.window",
                        rows(
                                TOGGLE_SIDEBAR,
                                AdeChrome.submenu(PANES_MENU),
                                null,
                                NEXT_REGION,
                                PREVIOUS_REGION,
                                null,
                                SHOW_IDE,
                                SHOW_IDE_PROJECT),
                        List.of(new AdeChrome.MenuDef(PANES_MENU, paneRows()))),
                new AdeChrome.MenuDef("menubar.help", rows(HELP_GUIDE, SHOW_KEYS, null, REPORT_PROBLEM)));
    }

    /** The Side Panes submenu's title: its rows are the panes' {@code tool.ade*} commands (TABS-13). */
    private static final String PANES_MENU = "ade.menu.panes";

    /**
     * One row per side pane, in their default order, each reading as the pane's name; then the layout's rows: the other
     * edge, the rail shown or hidden, the shown pane's rail button, and Reset Layout (docs/ade-side-panes.md, "Moving
     * and hiding").
     */
    private static List<@Nullable String> paneRows() {
        List<@Nullable String> rows = new java.util.ArrayList<>();
        for (String pane : AdeWindowState.PANES) {
            rows.add(AdeWindow.paneCommand(pane));
        }
        rows.add(null);
        rows.add(AdeWindow.PANES_OTHER_SIDE);
        rows.add(AdeWindow.TOGGLE_RAIL);
        rows.add(AdeWindow.TOGGLE_RAIL_BUTTON);
        rows.add(AdeWindow.RESET_PANE_LAYOUT);
        return rows;
    }

    /** A menu's rows: command ids, {@code null} for a separator. */
    private static List<@Nullable String> rows(@Nullable String... ids) {
        return java.util.Arrays.asList(ids);
    }

    /**
     * The sessions sidebar's toggle. It keeps the IDE's command id ({@code agent.toggleChats}), so one chord and one
     * keymap entry serve both windows, but here it is named for what it shows, as the sidebar's heading is:
     * "Toggle Sessions List", not the IDE's "Toggle Chats List" (smoke F5). Titled lazily: it follows the language.
     */
    static Command sidebarCommand(Runnable toggle) {
        return new Command() {
            @Override
            public String id() {
                return TOGGLE_SIDEBAR;
            }

            @Override
            public String title() {
                return tr("ade.command.toggleSessions");
            }

            @Override
            public String description() {
                return tr("ade.command.toggleSessions.desc");
            }

            @Override
            public void run() {
                toggle.run();
            }
        };
    }

    private void registerCommands() {
        registry.register(sidebarCommand(this::toggleSidebar));
        registry.register(Command.of(SHOW_IDE, () -> host.showIde(ideFolder())));
        registry.register(Command.of(SHOW_IDE_PROJECT, () -> host.showIde(ideProject())));
        registry.register(Command.of(OPEN_ADE, () -> host.showIde(ideFolder())));
        registry.register(Command.of(CLOSE_WINDOW, this::close));
        registry.register(Command.of(QUIT, host::quit));
        registry.register(Command.of(PALETTE, this::showPalette));
        registry.register(Command.of(JUMP, this::showJump));
        registry.register(Command.of(SHOW_KEYS, this::showKeys));
        registry.register(Command.of(MESSAGE_LOG, echo::toggleLog));
        registry.register(Command.of(TOGGLE_STATUS_BAR, this::toggleStatusBar));
        registry.register(Command.of(UI_ZOOM_IN, () -> echo.say(host.uiZoom(1))));
        registry.register(Command.of(UI_ZOOM_OUT, () -> echo.say(host.uiZoom(-1))));
        registry.register(Command.of(UI_ZOOM_RESET, () -> echo.say(host.uiZoom(0))));
        registry.register(Command.of(TOGGLE_DENSITY, this::toggleDensity));
        registry.register(Command.of(NEXT_REGION, () -> cycleRegion(1)));
        registry.register(Command.of(PREVIOUS_REGION, () -> cycleRegion(-1)));
        registry.register(Command.of(SETTINGS, this::showSettings));
        registry.register(Command.of(HELP_GUIDE, () -> host.openUrl(guideUrl())));
        registry.register(Command.of(REPORT_PROBLEM, () -> host.reportProblem(stage)));
        for (String pane : AdeWindowState.PANES) {
            registry.register(Command.of(AdeWindow.paneCommand(pane), () -> togglePane(pane)));
        }
        // The Tasks pane is the Plan pane's now (W19): its command stays, so a key a user bound to it still works.
        registry.register(Command.of(AdeWindow.paneCommand(AdeWindowState.OLD_TASKS_PANE), () -> togglePane("plan")));
        registry.register(Command.of(
                AdeWindow.PANES_OTHER_SIDE, () -> arrangeRail(railLayout().withLeft(!state.panesLeft))));
        registry.register(
                Command.of(AdeWindow.TOGGLE_RAIL, () -> arrangeRail(railLayout().withVisible(!state.railVisible))));
        registry.register(Command.of(AdeWindow.RESET_PANE_LAYOUT, () -> arrangeRail(AdeRailLayout.DEFAULT)));
        registry.register(Command.of(
                AdeWindow.TOGGLE_RAIL_BUTTON,
                () -> onShownPane(pane -> {
                    AdeRailLayout now = railLayout();
                    arrangeRail(now.withButton(pane, !now.onRail(pane)));
                })));
        registry.register(Command.of(AdeWindow.RAIL_BUTTON_UP, () -> moveRailButton(-1)));
        registry.register(Command.of(AdeWindow.RAIL_BUTTON_DOWN, () -> moveRailButton(1)));
    }

    /** The ADE's page of the user guide for this build (W7). */
    public static String guideUrl() {
        return com.editora.base.AppInfo.docsUrl() + "/ade";
    }

    /**
     * View ▸ Settings… (W4): an open IDE window's Settings on AI Agent ▸ ADE sessions. With no IDE window open, the
     * ADE's own settings in a picker, at once, and the echo area's link opens an IDE window on the whole Settings.
     */
    private void showSettings() {
        if (host.showAdeSettings(stage)) {
            return;
        }
        registry.run(CHANGE_SETTING);
        echoArea().sayWithAction(tr("ade.settings.noIde"), tr("ade.settings.openInIde"), host::showAdeSettingsInIde);
    }

    private void showPalette() {
        CommandPalette shown = palette;
        if (shown != null) {
            if (shown.isShown()) {
                shown.hide();
            } else {
                shown.show();
            }
        }
    }

    /**
     * Jump To… (P10): the palette opened on the sessions, projects, commands and transcript text; its key again closes
     * it. Open on the commands alone, the palette turns to the jump.
     */
    private void showJump() {
        CommandPalette shown = palette;
        if (shown != null) {
            if (shown.showsJump()) {
                shown.hide();
                return;
            }
            if (shown.isShown()) {
                shown.hide(); // open on the commands alone: closed first, so the focus it gives back is the window's
            }
            shown.showJump();
        }
    }

    /** Whether the palette is open to jump (tests). */
    public boolean jumpShown() {
        CommandPalette shown = palette;
        return shown != null && shown.showsJump();
    }

    /** Lists every command of the window that has a key, with the key: the palette, narrowed to them. */
    private void showKeys() {
        CommandPalette shown = palette;
        if (shown != null) {
            if (shown.isShown()) {
                shown.hide();
            } else {
                shown.showKeys();
            }
        }
    }

    /** Whether the Command Palette is open. */
    public boolean paletteShown() {
        CommandPalette shown = palette;
        return shown != null && shown.isShown();
    }

    /** Whether the Message Log is open. */
    public boolean messageLogShown() {
        return echo.logShown();
    }

    /** The Command Palette's line for command {@code id} while it is open: its title and key, or null (tests). */
    public @Nullable String paletteLine(String id) {
        CommandPalette shown = palette;
        if (shown == null || !shown.isShown()) {
            return null;
        }
        String title = shown.listedTitle(id);
        if (title == null) {
            return null;
        }
        String key = shown.listedKey(id);
        return key.isEmpty() ? title : title + " | " + key;
    }

    /** The messages the echo area said, newest first: the Message Log's entries. */
    public List<MessageLog.Entry> messages() {
        return echo.entries();
    }

    /** Shows or hides the status bar, and with it the echo area (WIN-01); the choice is kept in ade-state.json. */
    void toggleStatusBar() {
        Region bar = statusBar;
        if (bar == null) {
            return;
        }
        boolean show = !bar.isVisible();
        bar.setVisible(show);
        bar.setManaged(show);
        state.statusBarVisible = show;
    }

    /** Whether the status bar shows. */
    public boolean statusBarShown() {
        Region bar = statusBar;
        return bar != null && bar.isVisible();
    }

    /**
     * Settings were applied in some window (a keymap, locale or theme change): the menu rows' titles and chords, the
     * palette's chords, the pane stripe's names and chords and the Show IDE window tooltip are read again, and the
     * scene is filled with the theme's ground.
     */
    @Override
    public void settingsApplied() {
        if (!built || closed) {
            return;
        }
        AdeChrome.Menus bar = menus;
        if (bar != null) {
            bar.refresh();
        }
        Content filled = content;
        if (filled != null) {
            filled.settingsApplied();
        }
        Panes sides = panes;
        if (sides != null) {
            sides.settingsApplied();
        }
        CommandPalette shown = palette;
        if (shown != null) {
            shown.refreshBindings();
        }
        Button showIde = showIdeButton;
        if (showIde != null) {
            String tip = showIdeTip();
            ControlNames.tip(showIde, tip);
            showIde.setAccessibleText(tip);
        }
        showWaiting(); // the pill's chord, and its words in a new language
        applyDensity(); // Settings' "Density" (P12)
        Scene scene = stage.getScene();
        if (scene != null) {
            scene.setFill(Themes.backgroundFor(shared.getSettings().getTheme()));
            CodeSheets.apply(scene, shared.getSettings().getEditorTheme());
        }
    }

    /** Whether the window is compact: its root carries {@link #COMPACT} (tests). */
    public boolean compact() {
        Region root = windowRoot;
        return root != null && root.getStyleClass().contains(COMPACT);
    }

    /** The window's root, {@code .ade-window} (tests). */
    @Nullable
    public Region windowRoot() {
        return windowRoot;
    }

    /**
     * View ▸ Toggle Compact Density: Settings' "Density" flips, the window takes it at once, and it is saved and applied
     * in every window, as the Settings row's change is (P12). The echo area says which it is now.
     */
    private void toggleDensity() {
        Settings settings = shared.getSettings();
        boolean compact = !Settings.ADE_DENSITY_COMPACT.equals(settings.getAdeDensity());
        settings.setAdeDensity(compact ? Settings.ADE_DENSITY_COMPACT : Settings.ADE_DENSITY_COMFORTABLE);
        applyDensity();
        host.settingChanged();
        echo.say(tr(compact ? "ade.density.compact" : "ade.density.comfortable"));
    }

    /**
     * Puts {@link #COMPACT} on the window's root while Settings' "Density" is Compact, and takes it off otherwise: one
     * style class, whose rules in {@code ade.css} tighten the window's spacing (P12). Nothing else changes per node.
     */
    private void applyDensity() {
        Region root = windowRoot;
        if (root == null) {
            return;
        }
        boolean compact =
                Settings.ADE_DENSITY_COMPACT.equals(shared.getSettings().getAdeDensity());
        if (compact != root.getStyleClass().contains(COMPACT)) {
            if (compact) {
                root.getStyleClass().add(COMPACT);
            } else {
                root.getStyleClass().remove(COMPACT);
            }
        }
    }

    /** The window's menu bar. For tests. */
    AdeChrome.@Nullable Menus menus() {
        return menus;
    }

    /** The place of the chat shown, or null for none. */
    private @Nullable Place shownPlace() {
        Content filled = content;
        String chat = filled == null ? null : filled.title().get();
        return filled == null || chat == null || chat.isEmpty()
                ? null
                : filled.place().get();
    }

    /**
     * Where Show IDE window goes: the shown chat's folder (its worktree when it has one), else the window's project
     * (U12). Null: the IDE window used last.
     */
    public @Nullable Path ideFolder() {
        Place shown = shownPlace();
        return shown != null && shown.folder() != null ? shown.folder() : project;
    }

    /** Where Show IDE window on the project goes: the shown chat's project, else the window's (U12). */
    public @Nullable Path ideProject() {
        Place shown = shownPlace();
        return shown != null && shown.project() != null ? shown.project() : project;
    }

    /**
     * The window's title names the chat shown and its project ("hello — calc", "hello — No project"); with no chat
     * shown, the project the window was opened on (ADE review 2026-12-10, U12). The header bar does not: the session
     * header shows the session (P9).
     */
    private void showProject() {
        Content filled = content;
        String chat = filled == null ? "" : filled.title().get();
        Place shown = shownPlace();
        String name;
        if (shown != null) {
            Path p = shown.project();
            name = p == null || p.getFileName() == null
                    ? tr("ade.sessions.noProject")
                    : p.getFileName().toString();
        } else {
            Path p = project;
            name = p == null || p.getFileName() == null ? null : p.getFileName().toString();
        }
        stage.setTitle(windowTitle(chat, name, waitingCount()));
    }

    /**
     * As {@link #windowTitle(String, String)}, led by how many sessions wait on you when any do: "(2 waiting) fix —
     * calc — Editora ADE", so the taskbar says it with the window behind others (W5). Pure.
     */
    public static String windowTitle(@Nullable String chat, @Nullable String project, int waiting) {
        String title = windowTitle(chat, project);
        return waiting > 0 ? tr("ade.windowTitle.waiting", waiting, title) : title;
    }

    /** The title bar's text for chat {@code chat} (empty for none) on project {@code project} (null for none). Pure. */
    public static String windowTitle(@Nullable String chat, @Nullable String project) {
        boolean hasChat = chat != null && !chat.isEmpty();
        if (hasChat && project != null) {
            return tr("ade.windowTitle.chat", chat, project);
        }
        if (hasChat) {
            return tr("ade.windowTitle.project", chat);
        }
        return project == null ? tr("ade.windowTitle") : tr("ade.windowTitle.project", project);
    }

    /**
     * Puts the window where it was: the saved place when it is still on a screen, else centred on the primary
     * screen. Maximized when it was. It never comes out larger than its screen: a saved size grows with the UI zoom.
     */
    private void place(AdeWindowState s) {
        Double x = s.x;
        Double y = s.y;
        Rectangle2D saved = x != null && y != null ? screenAt(x, y) : null;
        double[] at = fit(
                UiZoom.px(s.width),
                UiZoom.px(s.height),
                saved != null ? x : null,
                saved != null ? y : null,
                saved != null ? saved : Screen.getPrimary().getVisualBounds());
        stage.setWidth(at[0]);
        stage.setHeight(at[1]);
        if (Double.isNaN(at[2])) {
            stage.centerOnScreen();
        } else {
            stage.setX(at[2]);
            stage.setY(at[3]);
        }
        stage.setMaximized(s.maximized);
    }

    /**
     * The window's width, height, x and y: no larger than {@code visual}, and moved back inside it when its saved
     * place ({@code x}, {@code y}) would put part of it off the edge. x and y are NaN when it has no place (centred).
     * Pure.
     */
    static double[] fit(double width, double height, @Nullable Double x, @Nullable Double y, Rectangle2D visual) {
        double w = Math.min(width, visual.getWidth());
        double h = Math.min(height, visual.getHeight());
        if (x == null || y == null) {
            return new double[] {w, h, Double.NaN, Double.NaN};
        }
        double left = Math.max(visual.getMinX(), Math.min(x, visual.getMaxX() - w));
        double top = Math.max(visual.getMinY(), Math.min(y, visual.getMaxY() - h));
        return new double[] {w, h, left, top};
    }

    /** The visual bounds of the screen whose area has ({@code x}, {@code y}) near its title bar, or null for none. */
    private static @Nullable Rectangle2D screenAt(double x, double y) {
        for (Screen screen : Screen.getScreens()) {
            Rectangle2D b = screen.getVisualBounds();
            if (b.contains(x + 40, y + 20)) { // its title bar can be grabbed there
                return b;
            }
        }
        return null;
    }

    /** What the window looks like now, as {@code ade-state.json} keeps it. */
    AdeWindowState currentState() {
        AdeWindowState s = new AdeWindowState();
        String session = paneSession;
        if (session != null) {
            rememberPane(session);
        }
        String before = paneBeforeReview;
        s.pane = reviewing && before != null ? before : state.pane;
        s.sidebarVisible = state.sidebarVisible;
        s.paneVisible = reviewing ? before != null : paneOpen(); // review mode is not kept (P8)
        s.sessionPanes = state.sessionPanes == null ? null : new java.util.LinkedHashMap<>(state.sessionPanes);
        s.statusBarVisible = state.statusBarVisible;
        AdeRailLayout.of(state).writeTo(s);
        s.maximized = stage.isMaximized();
        double zoom = UiZoom.px(1);
        if (s.maximized || !Double.isFinite(stage.getWidth()) || stage.getWidth() <= 0) {
            // A maximized window's size is the screen's: keep the size it goes back to.
            s.x = state.x;
            s.y = state.y;
            s.width = state.width;
            s.height = state.height;
        } else {
            s.x = stage.getX();
            s.y = stage.getY();
            s.width = stage.getWidth() / zoom;
            s.height = stage.getHeight() / zoom;
        }
        s.sidebarWidth = shownWidth(sidebar, state.sidebarWidth);
        s.paneWidth = shownWidth(sidePane, state.paneWidth);
        Content filled = content;
        if (filled != null) {
            filled.saveState(s);
        }
        return s.sanitize();
    }

    /** Queues the window's state for {@code ade-state.json}. Nothing when it was never built. */
    private void saveState() {
        if (built) {
            state = currentState();
            shared.saveAdeState(state);
        }
    }

    /** The window's Close command: saves its state and closes it, or hides it in the tray as its close button does. */
    public void close() {
        if (closed) {
            return;
        }
        if (built && host.hideToTray(this)) {
            saveState();
            return;
        }
        Content filled = content;
        if (filled != null && !filled.mayClose()) {
            return;
        }
        try {
            closedByUser();
        } finally {
            stage.close(); // a step that threw leaves no window open on nothing (K4)
        }
    }

    /** The user closed the window (its close button, or its Close command). */
    private void closedByUser() {
        if (closed) {
            return;
        }
        // Told the window manager even when a step throws: else an ADE-only app would not quit (round 2, K4).
        try {
            saveState();
        } finally {
            closed = true;
            try {
                Content filled = content;
                if (filled != null) {
                    filled.dispose();
                }
            } finally {
                AppBadge.get().gone(this);
                host.closed(this);
            }
        }
    }

    /**
     * The app is quitting with this window open ({@code app.quit} in any window, the system's Quit): saves the
     * window's state, which the config writer makes durable before the app exits. The window is left to the exit.
     */
    @Override
    public void saveForQuit() {
        if (!closed) {
            try {
                saveState();
            } finally {
                closed = true;
                Content filled = content;
                if (filled != null) {
                    filled.dispose(); // its agents stop even when the state could not be queued (K4)
                }
                AppBadge.get().gone(this);
            }
        }
    }

    /** Says {@code text} in the echo area (null clears it), dropping a link an earlier message offered. */
    private void say(@Nullable String text) {
        echo.say(text);
        echoAction.setOnAction(null);
        echoAction.setVisible(false);
        echoAction.setManaged(false);
    }

    /** Says {@code text} as {@code severity}, dropping a link an earlier message offered. */
    private void say(String text, MessageLog.Severity severity) {
        echo.say(text, severity);
        echoAction.setOnAction(null);
        echoAction.setVisible(false);
        echoAction.setManaged(false);
    }

    /** The echo area as the content speaks to it. */
    private Echo echoArea() {
        return new Echo() {
            @Override
            public void say(@Nullable String text) {
                AdeController.this.say(text);
            }

            @Override
            public void error(String text) {
                AdeController.this.say(text, MessageLog.Severity.ERROR);
            }

            @Override
            public void warn(String text) {
                AdeController.this.say(text, MessageLog.Severity.WARN);
            }

            @Override
            public void unsay(String text) {
                if (text.equals(echo.text())) {
                    AdeController.this.say(null);
                }
            }

            @Override
            public void note(String text) {
                echo.note(text); // the header shows it: the Message Log keeps it, the line does not repeat it (P9)
            }

            @Override
            public void sayWithAction(String text, String action, Runnable run) {
                AdeController.this.say(text);
                echoAction.setText(action);
                echoAction.setOnAction(e -> {
                    AdeController.this.say(null);
                    run.run();
                });
                echoAction.setVisible(true);
                echoAction.setManaged(true);
            }
        };
    }

    /** {@code column}'s width in unzoomed pixels while it is in the split, else {@code otherwise}. */
    private double shownWidth(@Nullable Region column, double otherwise) {
        SplitPane split = columns;
        if (column == null || split == null || !split.getItems().contains(column) || column.getWidth() <= 0) {
            return otherwise;
        }
        return column.getWidth() / UiZoom.px(1);
    }

    /**
     * Shows or hides the sessions sidebar; the choice is kept in {@code ade-state.json}. A hidden sidebar leaves the
     * split, so the transcript takes its room.
     */
    void toggleSidebar() {
        Region left = sidebar;
        SplitPane split = columns;
        if (left == null || split == null) {
            return;
        }
        // The columns keep the widths they have now, dragged or not.
        state.sidebarWidth = shownWidth(left, state.sidebarWidth);
        state.paneWidth = shownWidth(sidePane, state.paneWidth);
        boolean show = !split.getItems().contains(left);
        if (show) {
            addSidebar(split, left);
        } else {
            split.getItems().remove(left);
        }
        state.sidebarVisible = show;
        applyDividers();
    }

    /** Puts sidebar {@code left} in {@code split} at the edge the side panes leave it. */
    private void addSidebar(SplitPane split, Region left) {
        if (state.panesLeft) {
            split.getItems().addLast(left);
        } else {
            split.getItems().addFirst(left);
        }
    }

    /** The side panes' layout now: the rail's order, its hidden buttons, whether it shows, and its edge. */
    public AdeRailLayout railLayout() {
        return AdeRailLayout.of(state);
    }

    /**
     * Lays the side panes out as {@code next} says and keeps it in {@code ade-state.json}: the rail's buttons, the rail
     * shown or hidden, and the column and rail moved to the other edge, the sidebar taking the one they leave
     * (docs/ade-side-panes.md, "Moving and hiding"). Hiding a button or the rail says where the pane is still reached,
     * with Undo (CONF-07).
     */
    void arrangeRail(AdeRailLayout next) {
        AdeRailLayout was = railLayout();
        if (next.equals(was)) {
            return;
        }
        next.writeTo(state);
        Panes sides = panes;
        if (sides != null) {
            sides.arrange(next);
        }
        if (next.left() != was.left()) {
            swapEdges();
        }
        if (next.visible() != was.visible()) {
            placeRail();
        }
        Runnable undo = () -> arrangeRail(was);
        if (!next.visible() && was.visible()) {
            echoArea().sayWithAction(tr("ade.rail.hidden", menuPath(AdeWindow.TOGGLE_RAIL)), tr("ade.undo"), undo);
            return;
        }
        for (String pane : next.hidden()) {
            if (was.onRail(pane)) {
                String chord = keymap.displayChord(AdeWindow.paneCommand(pane));
                echoArea()
                        .sayWithAction(
                                tr(
                                        "ade.rail.buttonHidden",
                                        paneTitle(pane),
                                        chord != null ? chord : paneMenuPath(pane)),
                                tr("ade.undo"),
                                undo);
                return;
            }
        }
    }

    /** "Window ▸ Side Panes ▸ Show or Hide Rail": where the menu bar lists command {@code id}. */
    private static String menuPath(String id) {
        String title = AdeChrome.ownTitle(id);
        return tr(
                "ade.rail.menuPath", tr("menubar.window"), tr(PANES_MENU), title != null ? title : tr("command." + id));
    }

    /** "Window ▸ Side Panes ▸ Debug": where the menu bar lists side pane {@code pane}. */
    private static String paneMenuPath(String pane) {
        return tr("ade.rail.menuPath", tr("menubar.window"), tr(PANES_MENU), paneTitle(pane));
    }

    /** Side pane {@code pane}'s title, as its rail button and column name it. */
    private static String paneTitle(String pane) {
        return tr("ade.pane." + pane);
    }

    /** Runs {@code act} on the side pane on screen; says to open one first when none is. */
    private void onShownPane(java.util.function.Consumer<String> act) {
        String pane = paneShown();
        if (pane == null) {
            say(tr("ade.rail.noPane"));
            return;
        }
        act.accept(pane);
    }

    /** Moves the shown pane's rail button one place up ({@code step} -1) or down (1), saying why it cannot. */
    private void moveRailButton(int step) {
        onShownPane(pane -> {
            AdeRailLayout now = railLayout();
            if (!now.onRail(pane)) {
                say(tr("ade.rail.notOnRail", paneTitle(pane)));
            } else if (!now.canMove(pane, step)) {
                say(tr(step < 0 ? "ade.rail.alreadyFirst" : "ade.rail.alreadyLast", paneTitle(pane)));
            } else {
                arrangeRail(now.moved(pane, step));
            }
        });
    }

    /** Puts the rail at the side panes' edge of the window, or takes it out while it is hidden. */
    private void placeRail() {
        BorderPane root = frame;
        Region stripe = rail;
        if (root == null || stripe == null) {
            return;
        }
        root.setLeft(null);
        root.setRight(null);
        if (state.railVisible) {
            if (state.panesLeft) {
                root.setLeft(stripe);
            } else {
                root.setRight(stripe);
            }
        }
        root.getStyleClass().removeAll("ade-panes-left");
        if (state.panesLeft) {
            root.getStyleClass().add("ade-panes-left"); // a pane laid over the transcript casts its shadow rightwards
        }
    }

    /**
     * The side panes moved to the other edge ({@link AdeWindowState#panesLeft} says which now): the sidebar and the
     * column change places in the split at the widths they had, a pane laid over the transcript lies over from the
     * other side, and the rail goes with the column. The focus stays where it was.
     */
    private void swapEdges() {
        SplitPane split = columns;
        Region left = sidebar;
        Region column = sidePane;
        if (split == null || left == null || column == null) {
            placeRail();
            return;
        }
        state.sidebarWidth = shownWidth(left, state.sidebarWidth);
        state.paneWidth = shownWidth(column, state.paneWidth);
        Node focused = focusOwner();
        boolean sidebarIn = split.getItems().remove(left);
        boolean columnIn = split.getItems().remove(column);
        if (sidebarIn) {
            addSidebar(split, left);
        }
        if (columnIn) {
            if (state.panesLeft) {
                split.getItems().addFirst(column);
            } else {
                split.getItems().addLast(column);
            }
        }
        if (overlaid) {
            StackPane.setAlignment(column, state.panesLeft ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
        }
        placeRail();
        applyDividers();
        if (focused != null && focused.getScene() != null) {
            focused.requestFocus(); // a node taken out of the split and put back lost the focus
        }
    }

    /** Whether the side panes and their rail are at the window's left edge (tests). */
    public boolean panesLeft() {
        return state.panesLeft;
    }

    /** Whether the rail of side pane buttons shows (tests). */
    public boolean railShown() {
        Region stripe = rail;
        return stripe != null && stripe.getParent() != null;
    }

    /** The split's columns, left to right: "sidebar", "center", "pane" (tests). */
    public List<String> columnOrder() {
        List<String> out = new ArrayList<>();
        SplitPane split = columns;
        if (split != null) {
            for (Node n : split.getItems()) {
                out.add(n == sidebar ? "sidebar" : n == sidePane ? "pane" : "center");
            }
        }
        return out;
    }

    /** Whether the sessions sidebar is shown. */
    public boolean sidebarShown() {
        return inColumns(sidebar);
    }

    /** The side pane's width now, unzoomed; its kept width while it is hidden (tests). */
    public double paneWidthNow() {
        return shownWidth(sidePane, state.paneWidth);
    }

    /** Whether {@code column} is one of the split's columns now (a hidden one is out of the split). */
    private boolean inColumns(@Nullable Region column) {
        SplitPane split = columns;
        return split != null && column != null && split.getItems().contains(column);
    }

    /**
     * Shows side pane {@code pane}, focused; when that pane is already on screen, focuses it, or hides the column when
     * the focus is in it already (TABS-13, as the IDE's tool window keys do; ADE UI/UX review 2026-12-11, W21): the
     * focus then goes back to the transcript (TABS-19). The choice is kept in {@code ade-state.json}.
     */
    void togglePane(String pane) {
        Region column = sidePane;
        SplitPane split = columns;
        Panes sides = panes;
        if (column == null || split == null || sides == null || !AdeWindowState.PANES.contains(pane)) {
            return;
        }
        Content filled = content;
        if (reviewing && filled != null) {
            // A pane asked for in review mode: the review closes, and the pane asked for opens (P8).
            paneBeforeReview = null;
            filled.closeReviewMode();
        }
        boolean shown = paneOpen();
        // The columns keep the widths they have now, dragged or not.
        state.sidebarWidth = shownWidth(sidebar, state.sidebarWidth);
        state.paneWidth = shownWidth(column, state.paneWidth);
        if (shown && pane.equals(state.pane)) {
            if (contains(column, focusOwner())) {
                hidePane();
            } else {
                sides.focus(); // shown, not focused: the key reaches it, as the IDE's tool window keys do (W21)
            }
            return;
        }
        openPane(pane);
        sides.focus();
    }

    /** Shows the column on pane {@code pane}, at the width kept, without moving the focus. */
    private void openPane(String pane) {
        Panes sides = panes;
        if (sides == null) {
            return;
        }
        state.pane = pane;
        state.paneVisible = true;
        if (!paneOpen()) {
            attachColumn();
        } else if (overlaid) {
            sizeOverlay();
        } else {
            applyDividers();
        }
        sides.show(pane);
    }

    /**
     * Hides the side pane column: the pane column's hide button, a press of the open pane's stripe button, and the
     * pane's key with the focus in it (W21); Esc or a click outside a pane laid over the transcript (P7). The focus goes
     * back to the transcript when it was in the pane (TABS-19).
     */
    void hidePane() {
        Region column = sidePane;
        Panes sides = panes;
        if (column == null || sides == null || !paneOpen()) {
            return;
        }
        state.sidebarWidth = shownWidth(sidebar, state.sidebarWidth);
        state.paneWidth = shownWidth(column, state.paneWidth);
        boolean focused = contains(column, focusOwner());
        detachColumn(); // out of the split, so the transcript takes its room
        state.paneVisible = false;
        sides.show(null);
        applyDividers();
        Content filled = content;
        if (focused && filled != null) {
            focusInto(filled.focusedCenter(), filled.taskCard());
        }
    }

    /** The panes whose Esc is their content's: the shell's, the page's (P7). */
    private static final java.util.Set<String> KEEPS_ESCAPE = java.util.Set.of("terminal", "preview");

    /** Whether {@code e} is Esc with no modifier, while the pane lies over the transcript. */
    private boolean plainEscape(javafx.scene.input.KeyEvent e) {
        return overlaid
                && e.getCode() == javafx.scene.input.KeyCode.ESCAPE
                && !e.isShiftDown()
                && !e.isControlDown()
                && !e.isAltDown()
                && !e.isMetaDown();
    }

    /** Whether the side pane column shows: docked in the split, or laid over the transcript. */
    private boolean paneOpen() {
        Region column = sidePane;
        return inColumns(column) || (overlaid && column != null && column.getParent() != null);
    }

    /** Whether the window is narrower than {@link AdeWindowState#OVERLAY_BELOW}: the pane then lies over (P7). */
    private boolean narrow() {
        Scene scene = stage.getScene();
        double width = scene != null ? scene.getWidth() : stage.getWidth();
        return width > 0 && width < UiZoom.px(AdeWindowState.OVERLAY_BELOW);
    }

    /** Puts the column in the window: over the transcript when the window is narrow, else in the split. */
    private void attachColumn() {
        Region column = sidePane;
        SplitPane split = columns;
        StackPane over = middle;
        if (column == null || split == null || over == null) {
            return;
        }
        if (narrow()) {
            overlaid = true;
            if (!column.getStyleClass().contains("ade-pane-overlay")) {
                column.getStyleClass().add("ade-pane-overlay");
            }
            StackPane.setAlignment(column, state.panesLeft ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
            over.getChildren().add(column);
            sizeOverlay();
        } else {
            overlaid = false;
            if (state.panesLeft) {
                split.getItems().addFirst(column);
            } else {
                split.getItems().addLast(column);
            }
            applyDividers();
        }
    }

    /** Takes the column out of the window, wherever it is. */
    private void detachColumn() {
        Region column = sidePane;
        SplitPane split = columns;
        StackPane over = middle;
        if (column == null || split == null || over == null) {
            return;
        }
        if (overlaid) {
            over.getChildren().remove(column);
            column.getStyleClass().remove("ade-pane-overlay");
            column.setPrefWidth(Region.USE_COMPUTED_SIZE);
            column.setMaxWidth(Region.USE_COMPUTED_SIZE);
            overlaid = false;
        } else {
            split.getItems().remove(column);
        }
    }

    /** The width of the pane laid over the transcript: its kept width, leaving a strip of the transcript to click. */
    private void sizeOverlay() {
        Region column = sidePane;
        StackPane over = middle;
        if (!overlaid || column == null || over == null) {
            return;
        }
        double room = over.getWidth() > 0 ? over.getWidth() - UiZoom.px(48) : Double.MAX_VALUE;
        double width = Math.max(UiZoom.px(AdeWindowState.MIN_PANE_WIDTH), Math.min(UiZoom.px(state.paneWidth), room));
        column.setPrefWidth(width);
        column.setMaxWidth(width);
    }

    /**
     * The window's width changed: an open pane moves over the transcript below {@link AdeWindowState#OVERLAY_BELOW}
     * and back into the split at or above it, keeping the focus when it had it (P7).
     */
    private void placeColumn() {
        Region column = sidePane;
        Panes sides = panes;
        if (column == null || sides == null || !paneOpen() || narrow() == overlaid) {
            return;
        }
        boolean focused = contains(column, focusOwner());
        state.paneWidth = shownWidth(column, state.paneWidth);
        detachColumn();
        applyDividers();
        attachColumn();
        if (focused) {
            sides.focus();
        }
    }

    /** Whether the side pane lies over the transcript now (tests). */
    public boolean paneOverlaid() {
        return overlaid && paneOpen();
    }

    /**
     * The panes follow session {@code id} now (P7): the session before keeps its pane as it was left, and this one
     * shows its own, open or closed, at its width. A session the window has no memory of starts with the pane closed,
     * unless it is the window's first, which keeps what the user opened before it; nothing opens by itself (D3).
     */
    private void sessionShown(String id) {
        String was = paneSession;
        paneSession = id;
        if (was != null) {
            rememberPane(was);
        }
        AdeWindowState.SessionPane kept = state.paneOf(id);
        if (kept == null && was == null) {
            return; // the first session: the pane the user opened before any session stays as it is
        }
        if (reviewing) {
            // Review mode keeps the column closed: this session's own pane comes back as the review closes (P8).
            paneBeforeReview = kept != null && kept.open ? kept.pane : null;
            if (kept != null) {
                state.pane = kept.pane;
                state.paneWidth = kept.width;
            }
            return;
        }
        state.sidebarWidth = shownWidth(sidebar, state.sidebarWidth);
        if (kept != null && kept.open) {
            state.paneWidth = kept.width;
            openPane(kept.pane);
            SplitPane split = columns;
            if (split != null && !overlaid) {
                split.applyCss(); // laid out now, so a save before the next pulse reads this session's width
                split.layout();
            }
            return;
        }
        hidePane(); // keeps the width shown in the state: the session's own goes in after
        if (kept != null) {
            state.pane = kept.pane;
            state.paneWidth = kept.width;
        }
    }

    /** Keeps session {@code id}'s pane as it is now: which, whether open, and its width (P7). */
    private void rememberPane(String id) {
        String before = paneBeforeReview;
        if (reviewing) {
            // Closed for the review only: the session keeps the pane it had open (P8).
            state.rememberPane(
                    id, before != null ? before : state.pane, before != null, shownWidth(sidePane, state.paneWidth));
            return;
        }
        state.rememberPane(id, state.pane, paneOpen(), shownWidth(sidePane, state.paneWidth));
    }

    /**
     * Review mode opened ({@code on}) or closed over the middle column (P8, decision D4): the side pane column closes
     * while it shows, and the pane that was open comes back as it closes. The rail stays, to open a pane (which closes
     * the review).
     */
    private void reviewMode(boolean on) {
        if (on == reviewing) {
            return;
        }
        if (on) {
            paneBeforeReview = paneOpen() ? state.pane : null;
            hidePane();
            reviewing = true;
            return;
        }
        reviewing = false;
        String back = paneBeforeReview;
        paneBeforeReview = null;
        if (back != null) {
            state.sidebarWidth = shownWidth(sidebar, state.sidebarWidth);
            openPane(back);
        }
    }

    /** Whether review mode shows over the middle column (tests). */
    public boolean reviewing() {
        return reviewing;
    }

    /** The side pane on screen, or {@code null} when the column is hidden. */
    public @Nullable String paneShown() {
        return paneOpen() ? state.pane : null;
    }

    /**
     * Moves the focus to the next ({@code step} 1) or previous (-1) region of the window — the sessions sidebar, the
     * transcript column and the task list pinned over it (with the split view open, each side and its task list), the
     * side pane — skipping hidden ones and wrapping (ACC-06).
     */
    void cycleRegion(int step) {
        List<Region> regions = new ArrayList<>();
        List<@Nullable Region> middle = content == null ? List.of() : content.centerRegions();
        // A side's task list is inside it: moving to the side itself skips the list, its own region.
        java.util.Map<Region, Region> cardOf = new java.util.HashMap<>();
        for (int i = 0; i + 1 < middle.size(); i += 2) {
            Region side = middle.get(i);
            Region card = middle.get(i + 1);
            if (side != null && card != null) {
                cardOf.put(side, card);
            }
        }
        List<@Nullable Region> candidates = new ArrayList<>();
        candidates.add(sidebar);
        candidates.addAll(middle);
        candidates.add(sidePane);
        if (state.panesLeft) {
            candidates.remove(sidebar);
            candidates.remove(sidePane);
            candidates.addFirst(sidePane); // left to right, as the columns sit: side pane, middle, sidebar
            candidates.addLast(sidebar);
        }
        for (@Nullable Region r : candidates) {
            boolean placed = r == sidebar ? inColumns(r) : r != sidePane || paneOpen();
            if (r != null && r.isVisible() && r.isManaged() && placed) {
                regions.add(r);
            }
        }
        if (regions.isEmpty()) {
            return;
        }
        Node owner = focusOwner();
        int at = -1;
        for (int i = 0; i < regions.size(); i++) {
            if (contains(regions.get(i), owner)) {
                at = i;
            }
        }
        int next = at < 0 ? 0 : Math.floorMod(at + step, regions.size());
        Region target = regions.get(next);
        Region entry = content == null ? null : content.centerEntry(target);
        if (target == sidePane && panes != null) {
            panes.focus();
        } else if (entry != null && entry.isVisible()) {
            focusInto(entry, cardOf.get(target));
        } else {
            focusInto(target, cardOf.get(target));
        }
    }

    private @Nullable Node focusOwner() {
        Scene scene = stage.getScene();
        return scene == null ? null : scene.getFocusOwner();
    }

    /** Whether {@code node} is {@code region} or inside it. */
    private static boolean contains(Region region, @Nullable Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == region) {
                return true;
            }
        }
        return false;
    }

    /**
     * Focuses the first control of {@code region}, or the region itself, never one inside {@code skip}: the task list
     * sits inside the transcript column yet is a region of its own.
     */
    private static void focusInto(Region region, @Nullable Node skip) {
        Node first = firstFocusable(region, skip);
        (first != null ? first : region).requestFocus();
    }

    private static @Nullable Node firstFocusable(Node node, @Nullable Node skip) {
        if (node == skip || !node.isVisible() || node.isDisabled()) {
            return null;
        }
        if (node.isFocusTraversable()) {
            return node;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Node found = firstFocusable(child, skip);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** The echo area's link, when the last message offered one ("" when none). */
    public String echoActionText() {
        return echoAction.isVisible() ? echoAction.getText() : "";
    }

    /** Follows the echo area's link, as a click does; nothing when there is none. */
    public void fireEchoAction() {
        if (echoAction.isVisible()) {
            echoAction.fire();
        }
    }

    /** What fills the sidebar and the middle column; {@code null} until the window is built. */
    @Override
    public @Nullable Content content() {
        return content;
    }

    /** The echo area's text: what the last command said. */
    public String echoText() {
        return echo.text();
    }

    /** The split holding the three columns; {@code null} until the window is built. For tests. */
    @Nullable
    SplitPane columns() {
        return columns;
    }
}
