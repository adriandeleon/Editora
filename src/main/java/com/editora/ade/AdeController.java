package com.editora.ade;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringProperty;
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

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.config.AdeWindowState;
import com.editora.config.SharedConfig;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.UiZoom;
import com.editora.ui.AdeChrome;
import com.editora.ui.CodeSheets;
import com.editora.ui.CommandPalette;
import com.editora.ui.MessageLog;
import com.editora.ui.OverlayHost;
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
public final class AdeController {

    private static final Logger LOG = Logger.getLogger(AdeController.class.getName());

    /** What the ADE window asks of the app around it: the IDE, the quit, and its own lifecycle. */
    public interface Host {
        /** Shows an IDE window: the one on {@code project} when given, else the one used last (or a new one). */
        void showIde(@Nullable Path project);

        /**
         * Zooms the whole interface, in every window: {@code >0} in, {@code <0} out, {@code 0} back to the default
         * (WIN-12). Saved with the settings. Answers what the echo area says.
         */
        String uiZoom(int direction);

        /** Quits the app, asking about every IDE window's unsaved files as the IDE's own Quit does. */
        void quit();

        /** The window is on screen (its first frame is queued). */
        void shown(AdeController window);

        /** The window was closed by the user; it has saved its state already. */
        void closed(AdeController window);

        /** What fills {@code window}'s sessions sidebar and middle column; asked once, as the window is built. */
        Content content(AdeController window);
    }

    /**
     * What fills the window's sessions sidebar and its middle column: the agent chats (docs/ade-sessions.md). It lives
     * where the agent sessions are; the window only places it, runs its commands and lists them in its menu.
     */
    public interface Content {
        /** The sessions sidebar. */
        Region sidebar();

        /** The middle column: the open chat's transcript and composer, or the empty state. */
        Region center();

        /** The title of the chat shown, for the header and the title bar; empty for none. */
        ReadOnlyStringProperty title();

        /**
         * Where the chat shown works, for the title bar, the header and Show IDE window; null for no chat. Set before
         * {@link #title} changes, so a title change reads the new place (ADE review 2026-12-10, U12).
         */
        default javafx.beans.property.ReadOnlyObjectProperty<@Nullable Place> place() {
            return new javafx.beans.property.SimpleObjectProperty<>();
        }

        /** Adds the content's commands to the window's registry; {@code echo} is the window's echo area. */
        void register(CommandRegistry registry, Echo echo);

        /**
         * The rows of the window's Session menu, by command id; {@code null} is a separator, {@link AdeChrome#submenu}
         * places one of {@link #menuSubmenus}.
         */
        List<@Nullable String> menuRows();

        /** The Session menu's submenus, placed by its {@link #menuRows}. */
        default List<AdeChrome.MenuDef> menuSubmenus() {
            return List.of();
        }

        /** The side panes, which follow the chat shown; asked once, as the window is built. */
        Panes panes();

        /**
         * The task list pinned over the chat shown, a region of its own in the region cycle between the transcript and
         * the side pane (ACC-06); null while none shows.
         */
        default @Nullable Region taskCard() {
            return null;
        }

        /**
         * The middle column's regions in the region cycle, in order (ACC-06): the transcript column and the task list
         * pinned over it, or, with the split view open, each side followed by its own task list. Hidden or null ones are
         * skipped.
         */
        default List<@Nullable Region> centerRegions() {
            List<@Nullable Region> out = new ArrayList<>();
            out.add(center());
            out.add(taskCard());
            return out;
        }

        /** The part of the middle column the keyboard goes back to: with the split view open, the focused side. */
        default Region focusedCenter() {
            return center();
        }

        /** Puts what the content keeps in {@code ade-state.json} (the split view) into {@code state}. */
        default void saveState(AdeWindowState state) {}

        /** Shows what {@code state} kept of the content (the split view), as the window is built. */
        default void restoreState(AdeWindowState state) {}

        /**
         * Shows {@code project} in the sessions sidebar, as an IDE window's Open ADE or {@code editora --ade --project}
         * asks: its heading unfolded and its newest chat selected, or the heading when it has none.
         */
        default void openOnProject(Path project) {}

        /**
         * Where in region {@code target} of {@link #centerRegions} the region cycle enters: a side's transcript, past
         * the session header over it; null for the region's first control.
         */
        default @Nullable Region centerEntry(Region target) {
            return null;
        }

        /**
         * Why command {@code id} cannot run now, as the sentence to show, or null when it can or is not the content's.
         * The Session menu grays its row and the palette its line, each saying why (KBD-04): the commands of the
         * transcript's cards, which act only while their card shows (KBD-01), and the session header's, which act only
         * on a session they suit.
         */
        default @Nullable String unavailable(String id) {
            return null;
        }

        /** Sets what runs when an answer of {@link #unavailable} may have changed: the menu bar reads them again. */
        default void setOnAvailabilityChanged(Runnable changed) {}

        /** Whether the window may close now: {@code false} keeps it open (the user kept chats that work). */
        boolean mayClose();

        /** The window closed or the app quits: every chat the content runs ends. */
        void dispose();

        /** The settings or the keymap changed: what the content shows from them follows. */
        default void settingsApplied() {}
    }

    /**
     * The side panes (docs/ade-side-panes.md): the column showing one pane, and the stripe of pane buttons. The window
     * says which pane is on screen; only that one does any work.
     */
    public interface Panes {
        /** The side pane column: the pane shown under its title, named for a screen reader. */
        Region view();

        /**
         * The stripe of pane buttons, one per pane of {@link AdeWindowState#PANES}; {@code press} is given the pane a
         * button names (the window runs that pane's {@code tool.ade*} command).
         */
        Region stripe(Consumer<String> press);

        /** {@code pane} is on screen now; {@code null}: the column is hidden. Only the pane shown follows the chat. */
        void show(@Nullable String pane);

        /** Moves the keyboard focus into the pane shown. */
        void focus();

        /** The keymap or the language changed: the stripe's names and chords follow (TBAR-03, TBAR-12). */
        default void settingsApplied() {}
    }

    /** The window's echo area, at the left of its status bar (WIN-16). */
    public interface Echo {
        /** Says {@code text} (null clears it). */
        void say(@Nullable String text);

        /** Says {@code text} with a link labelled {@code action} that runs {@code run} once (Undo, CONF-07). */
        void sayWithAction(String text, String action, Runnable run);

        /** Says {@code text} as an error: in red, and counted in the Message Log (WIN-16). */
        default void error(String text) {
            say(text);
        }

        /** Says {@code text} as a warning: in amber (WIN-16). */
        default void warn(String text) {
            say(text);
        }
    }

    /**
     * Where a chat works: {@code folder}, its worktree when it has one, else its project; {@code project}, its project
     * folder. Either is null for a chat with none.
     */
    public record Place(@Nullable Path folder, @Nullable Path project) {}

    /** Command ids of the window's own commands; their titles are {@code command.<id>} in the catalogs. */
    public static final String SHOW_IDE = "ade.showIde";

    /** Show IDE window on the shown chat's project, not its worktree (U12): one row under Show IDE window. */
    public static final String SHOW_IDE_PROJECT = "ade.showIdeProject";

    public static final String CLOSE_WINDOW = "ade.closeWindow";
    /** The IDE's Open ADE; its chord flips between the two windows, so here it shows the IDE. */
    public static final String OPEN_ADE = "window.openAde";

    public static final String QUIT = "app.quit";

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

    /** The command that shows or hides side pane {@code pane} ({@code tool.adePlan} for {@code plan}; TABS-13). */
    public static String paneCommand(String pane) {
        return "tool.ade" + Character.toUpperCase(pane.charAt(0)) + pane.substring(1);
    }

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
    public OverlayHost overlay() {
        return overlay;
    }

    private final AdeChrome.EchoArea echo = new AdeChrome.EchoArea(() -> registry.run(MESSAGE_LOG), () -> overlay);
    private final Hyperlink echoAction = new Hyperlink();
    private @Nullable CommandPalette palette;
    private AdeChrome.@Nullable Menus menus;
    private @Nullable Region statusBar;
    private @Nullable Button showIdeButton;
    private final Label headerTitle = new Label();
    private @Nullable Content content;
    private final Label projectLabel = new Label();
    private @Nullable SplitPane columns;
    private @Nullable Region sidebar;
    private @Nullable Region sidePane;
    /** The middle column: the content's centre. */
    private @Nullable Region center;

    private @Nullable Panes panes;
    /**
     * Whether the user has dragged a divider. Until then the side columns are set from the saved widths whenever the
     * split's width changes: on Windows at 200 % the split is first laid out narrower than the window it ends up in.
     */
    private boolean dividerMoved;
    /** The state the window was built from; what is not measured from the window is written back as read. */
    private AdeWindowState state = new AdeWindowState();

    private boolean built;
    private boolean closed;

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
    public Stage stage() {
        return stage;
    }

    /** The folder the window was opened on, or {@code null}. */
    public @Nullable Path project() {
        return project;
    }

    /** Whether the window has been built and shown (its state was read). */
    public boolean isBuilt() {
        return built;
    }

    /** Whether the window was closed (by the user, its Close command, or a quit). */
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
        Panes sides = filled.panes();
        Region pane = sides.view();
        pane.getStyleClass().add("ade-side-pane");
        // A hidden column is out of the split: an unmanaged item would still have its slot and its divider.
        Columns split = new Columns(transcript);
        if (read.sidebarVisible) {
            split.getItems().addFirst(sessions);
        }
        if (read.paneVisible) {
            split.getItems().add(pane);
        }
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
        sides.show(read.paneVisible ? read.pane : null);
        Region stripe = sides.stripe(id -> registry.run(paneCommand(id)));
        stripe.getStyleClass().add("ade-pane-stripe");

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

        AdeChrome.Menus bar = AdeChrome.menus(
                registry,
                AdeChrome.chordsWithAliases(
                        keymap::displayChords, Map.of(SHOW_IDE, OPEN_ADE, SHOW_KEYS, SHOW_KEYS_ALIAS)),
                menuDefs(filled),
                filled::unavailable);
        bar.sayUnavailableIn(echo::say);
        bar.node().getStyleClass().add("ade-menu-bar");
        this.menus = bar;
        filled.setOnAvailabilityChanged(bar::refreshEnablement);
        HBox header = header();
        BorderPane root = new BorderPane(split);
        root.setRight(stripe);
        // On Windows and Linux the menu bar is in the title bar (WIN-03); on macOS it is the system's, and the bar
        // node draws nothing in the window.
        Button showIde = java.util.Objects.requireNonNull(showIdeButton);
        root.setTop(
                stage.getStyle() == StageStyle.EXTENDED
                        ? AdeChrome.titleBar(bar.node(), header, showIde)
                        : new VBox(bar.node(), header));
        root.setBottom(status);
        root.getStyleClass().add("ade-window");
        StackPane sceneRoot = new StackPane(root);
        overlay.install(sceneRoot);
        // A card's command is grayed while its card does not show, a header command while the session shown does not
        // suit it, each saying why (KBD-04).
        CommandPalette commands = new CommandPalette(registry, keymap, () -> c -> filled.unavailable(c.id()) == null);
        commands.setDisabledReason(c -> filled.unavailable(c.id()));
        commands.setOverlayHost(overlay);
        this.palette = commands;

        Scene scene = new Scene(sceneRoot, UiZoom.px(read.width), UiZoom.px(read.height));
        scene.setFill(Themes.backgroundFor(shared.getSettings().getTheme()));
        scene.getStylesheets()
                .add(UiZoom.sheet(AdeController.class
                        .getResource("/com/editora/styles/app.css")
                        .toExternalForm()));
        CodeSheets.apply(scene, shared.getSettings().getEditorTheme()); // syntax colours, as the IDE window has them
        KeyDispatcher keys = new KeyDispatcher(registry, keymap, this::say);
        // The keymap's Toggle Comment key lists the keys here, wherever the focus is (the composer too, which a text
        // command's key is otherwise left to).
        keys.setPreDispatch(
                (token, target) -> SHOW_KEYS_ALIAS.equals(keymap.commandFor(token)) && registry.run(SHOW_KEYS));
        keys.install(scene);

        stage.setScene(scene);
        decorate.accept(stage);
        showProject();
        place(read);
        stage.setOnCloseRequest(e -> {
            if (!filled.mayClose()) {
                e.consume(); // the user kept the chats that work
                return;
            }
            closedByUser();
        });
        stage.show();
        built = true;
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
        split.setDividerPositions(dividers(contentWidth(split), dividerWidth(split), state, centerMin));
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
        double w = Math.max(1, size);
        double half = Math.max(0, divider) / 2;
        double sidebarWidth = s.sidebarVisible ? UiZoom.px(s.sidebarWidth) : 0;
        double paneWidth = s.paneVisible ? UiZoom.px(s.paneWidth) : 0;
        int dividers = (s.sidebarVisible ? 1 : 0) + (s.paneVisible ? 1 : 0);
        double missing =
                centerMin <= 0 ? 0 : centerMin + sidebarWidth + paneWidth + dividers * Math.max(0, divider) - w;
        if (missing > 0 && s.paneVisible) {
            double give = Math.max(0, Math.min(missing, paneWidth - UiZoom.px(AdeWindowState.MIN_PANE_WIDTH)));
            paneWidth -= give;
            missing -= give;
        }
        if (missing > 0 && s.sidebarVisible) {
            sidebarWidth -= Math.max(0, Math.min(missing, sidebarWidth - UiZoom.px(AdeWindowState.MIN_SIDEBAR_WIDTH)));
        }
        double left = s.sidebarVisible ? Math.min(0.45, (sidebarWidth + half) / w) : 0;
        double right = Math.min(0.95, Math.max(left + 0.1, 1 - (paneWidth + half) / w));
        if (s.sidebarVisible && s.paneVisible) {
            return new double[] {left, right};
        }
        if (s.sidebarVisible) {
            return new double[] {left};
        }
        return s.paneVisible ? new double[] {right} : new double[0];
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

    /** The header bar: the window's title and project, the Alpha pill, and Show IDE window (WIN-03). */
    private HBox header() {
        Label title = new Label(tr("ade.title"));
        title.getStyleClass().add("ade-title");
        headerTitle.getStyleClass().add("ade-chat-title");
        headerTitle.setMinWidth(0);
        Label alpha = new Label(tr("settings.alpha"));
        alpha.getStyleClass().addAll("settings-stage-pill", "settings-alpha-pill", "ade-alpha-pill");
        alpha.setAccessibleText(tr("ade.alpha.accessible"));
        projectLabel.getStyleClass().add("ade-project");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button showIde = new Button(tr("ade.showIde.button"));
        showIde.getStyleClass().add("ade-show-ide");
        showIde.setOnAction(e -> registry.run(SHOW_IDE));
        String tip = showIdeTip();
        ControlNames.tip(showIde, tip);
        showIde.setAccessibleText(tip); // TBAR-01: the name says the chord too
        showIde.setFocusTraversable(false); // ade.showIde, its menu row and the palette reach it (KBD-15)
        showIdeButton = showIde;
        HBox header = UiZoom.spacing(new HBox(title, alpha, projectLabel, headerTitle, spacer, showIde), 8);
        UiZoom.padding(header, 4, 10, 4, 10);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("ade-header");
        return header;
    }

    /** Show IDE window's tooltip and name: its words and the shared chord that shows the IDE (TBAR-01, TBAR-03). */
    private String showIdeTip() {
        String chord = keymap.displayChord(OPEN_ADE);
        return chord == null ? tr("command." + SHOW_IDE) : tr("ade.showIde.tooltip", chord);
    }

    /**
     * The menu bar's menus: File (Close Window, Quit), the content's Session menu, View (the palette, the status bar,
     * the Message Log and the UI zoom) and Window (the sidebar, the Side Panes, the region cycle, Show IDE Window).
     * Every row is a command (MENU-01).
     */
    private static List<AdeChrome.MenuDef> menuDefs(Content filled) {
        return List.of(
                new AdeChrome.MenuDef("menubar.file", rows(CLOSE_WINDOW, null, QUIT)),
                new AdeChrome.MenuDef("ade.menu.session", filled.menuRows(), filled.menuSubmenus()),
                new AdeChrome.MenuDef(
                        "menubar.view",
                        rows(
                                PALETTE,
                                SHOW_KEYS,
                                null,
                                TOGGLE_STATUS_BAR,
                                MESSAGE_LOG,
                                null,
                                UI_ZOOM_IN,
                                UI_ZOOM_OUT,
                                UI_ZOOM_RESET)),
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
                        List.of(new AdeChrome.MenuDef(PANES_MENU, paneRows()))));
    }

    /** The Side Panes submenu's title: its rows are the panes' {@code tool.ade*} commands (TABS-13). */
    private static final String PANES_MENU = "ade.menu.panes";

    /** One row per side pane, in stripe order; in the submenu each reads as the pane's name. */
    private static List<@Nullable String> paneRows() {
        List<@Nullable String> rows = new java.util.ArrayList<>();
        for (String pane : AdeWindowState.PANES) {
            rows.add(paneCommand(pane));
        }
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
        registry.register(Command.of(SHOW_KEYS, this::showKeys));
        registry.register(Command.of(MESSAGE_LOG, echo::toggleLog));
        registry.register(Command.of(TOGGLE_STATUS_BAR, this::toggleStatusBar));
        registry.register(Command.of(UI_ZOOM_IN, () -> echo.say(host.uiZoom(1))));
        registry.register(Command.of(UI_ZOOM_OUT, () -> echo.say(host.uiZoom(-1))));
        registry.register(Command.of(UI_ZOOM_RESET, () -> echo.say(host.uiZoom(0))));
        registry.register(Command.of(NEXT_REGION, () -> cycleRegion(1)));
        registry.register(Command.of(PREVIOUS_REGION, () -> cycleRegion(-1)));
        for (String pane : AdeWindowState.PANES) {
            registry.register(Command.of(paneCommand(pane), () -> togglePane(pane)));
        }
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
        Scene scene = stage.getScene();
        if (scene != null) {
            scene.setFill(Themes.backgroundFor(shared.getSettings().getTheme()));
            CodeSheets.apply(scene, shared.getSettings().getEditorTheme());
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
     * The window's title and header name the chat shown and its project ("hello — calc", "hello — No project"); with
     * no chat shown, the project the window was opened on (ADE review 2026-12-10, U12).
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
        projectLabel.setText(name == null ? "" : name);
        headerTitle.setText(headerChat(name, chat));
        stage.setTitle(windowTitle(chat, name));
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

    /** The header's chat title after the project name: "· chat" beside a project, "chat" alone, "" for none. Pure. */
    static String headerChat(@Nullable String project, @Nullable String chat) {
        if (chat == null || chat.isEmpty()) {
            return "";
        }
        return project == null || project.isEmpty() ? chat : "· " + chat;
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
        s.pane = state.pane;
        s.sidebarVisible = state.sidebarVisible;
        s.paneVisible = state.paneVisible;
        s.statusBarVisible = state.statusBarVisible;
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

    /** The window's Close command: saves its state and closes it. */
    public void close() {
        if (closed) {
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
                host.closed(this);
            }
        }
    }

    /**
     * The app is quitting with this window open ({@code app.quit} in any window, the system's Quit): saves the
     * window's state, which the config writer makes durable before the app exits. The window is left to the exit.
     */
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
            split.getItems().addFirst(left);
        } else {
            split.getItems().remove(left);
        }
        state.sidebarVisible = show;
        applyDividers();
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
     * Shows side pane {@code pane}, focused, or hides the column when that pane is already on screen (TABS-13): the
     * focus then goes back to the transcript when it was in the pane (TABS-19). The choice is kept in
     * {@code ade-state.json}.
     */
    void togglePane(String pane) {
        Region column = sidePane;
        SplitPane split = columns;
        Panes sides = panes;
        if (column == null || split == null || sides == null || !AdeWindowState.PANES.contains(pane)) {
            return;
        }
        boolean shown = split.getItems().contains(column);
        // The columns keep the widths they have now, dragged or not.
        state.sidebarWidth = shownWidth(sidebar, state.sidebarWidth);
        state.paneWidth = shownWidth(column, state.paneWidth);
        if (shown && pane.equals(state.pane)) {
            boolean focused = contains(column, focusOwner());
            split.getItems().remove(column); // out of the split, so the transcript takes its room
            state.paneVisible = false;
            sides.show(null);
            applyDividers();
            Content filled = content;
            if (focused && filled != null) {
                focusInto(filled.focusedCenter(), filled.taskCard());
            }
            return;
        }
        state.pane = pane;
        state.paneVisible = true;
        if (!shown) {
            split.getItems().add(column);
            applyDividers();
        }
        sides.show(pane);
        sides.focus();
    }

    /** The side pane on screen, or {@code null} when the column is hidden. */
    public @Nullable String paneShown() {
        return inColumns(sidePane) ? state.pane : null;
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
        for (@Nullable Region r : candidates) {
            if (r != null && r.isVisible() && r.isManaged() && (r != sidebar && r != sidePane || inColumns(r))) {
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
