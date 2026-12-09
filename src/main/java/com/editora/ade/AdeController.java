package com.editora.ade;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.config.AdeWindowState;
import com.editora.config.SharedConfig;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.MenuTitles;
import com.editora.editor.UiZoom;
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

        /** Adds the content's commands to the window's registry; {@code echo} is the window's echo area. */
        void register(CommandRegistry registry, Echo echo);

        /** The rows of the window's Session menu, by command id; {@code null} is a separator. */
        List<@Nullable String> menuRows();

        /** The side panes, which follow the chat shown; asked once, as the window is built. */
        Panes panes();

        /** Whether the window may close now: {@code false} keeps it open (the user kept chats that work). */
        boolean mayClose();

        /** The window closed or the app quits: every chat the content runs ends. */
        void dispose();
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
    }

    /** The window's echo area, at the left of its status bar (WIN-16). */
    public interface Echo {
        /** Says {@code text} (null clears it). */
        void say(@Nullable String text);

        /** Says {@code text} with a link labelled {@code action} that runs {@code run} once (Undo, CONF-07). */
        void sayWithAction(String text, String action, Runnable run);
    }

    /** Command ids of the window's own commands; their titles are {@code command.<id>} in the catalogs. */
    public static final String SHOW_IDE = "ade.showIde";

    public static final String CLOSE_WINDOW = "ade.closeWindow";
    /** The IDE's Open ADE; its chord flips between the two windows, so here it shows the IDE. */
    public static final String OPEN_ADE = "window.openAde";

    public static final String QUIT = "app.quit";

    /** The IDE's Show/Hide Chats: here it shows or hides the sessions sidebar. */
    public static final String TOGGLE_SIDEBAR = "agent.toggleChats";

    /** The IDE's region cycle (ACC-06): here sidebar → transcript → side pane, and back. */
    public static final String NEXT_REGION = "window.other";

    public static final String PREVIOUS_REGION = "window.otherReverse";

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
    private final Label echo = new Label();
    private final Hyperlink echoAction = new Hyperlink();
    private final Label headerTitle = new Label();
    private @Nullable Content content;
    private final Label projectLabel = new Label();
    private @Nullable SplitPane columns;
    private @Nullable Region sidebar;
    private @Nullable Region sidePane;
    private @Nullable Panes panes;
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
        MenuChords.setChords(keymap::displayChords); // an ADE-only launch has no IDE window to set it

        Region sessions = filled.sidebar();
        sessions.getStyleClass().add("ade-sidebar");
        Region transcript = filled.center();
        transcript.getStyleClass().add("ade-transcript-column");
        filled.title().addListener((o, was, now) -> showProject());
        Panes sides = filled.panes();
        Region pane = sides.view();
        pane.getStyleClass().add("ade-side-pane");
        SplitPane split = new SplitPane(sessions, transcript, pane);
        split.getStyleClass().add("ade-columns");
        SplitPane.setResizableWithParent(sessions, false);
        SplitPane.setResizableWithParent(pane, false);
        sessions.setMinWidth(UiZoom.px(AdeWindowState.MIN_SIDEBAR_WIDTH));
        pane.setMinWidth(UiZoom.px(AdeWindowState.MIN_PANE_WIDTH));
        sessions.setVisible(read.sidebarVisible);
        sessions.setManaged(read.sidebarVisible);
        pane.setVisible(read.paneVisible);
        pane.setManaged(read.paneVisible);
        this.columns = split;
        this.sidebar = sessions;
        this.sidePane = pane;
        this.panes = sides;
        sides.show(read.paneVisible ? read.pane : null);
        Region stripe = sides.stripe(id -> registry.run(paneCommand(id)));
        stripe.getStyleClass().add("ade-pane-stripe");

        echo.getStyleClass().add("ade-echo");
        echo.setText(tr("ade.echo.ready"));
        echoAction.getStyleClass().add("ade-echo-action");
        echoAction.setVisible(false);
        echoAction.setManaged(false);
        HBox status = UiZoom.spacing(UiZoom.padding(new HBox(echo, echoAction), 2, 10, 2, 10), 6);
        status.setAlignment(Pos.CENTER_LEFT);
        status.getStyleClass().add("ade-status-bar");
        status.setAccessibleRole(AccessibleRole.TEXT);
        status.setAccessibleText(tr("ade.statusBar"));

        BorderPane root = new BorderPane(split);
        root.setRight(stripe);
        root.setTop(new VBox(menuBar(), header()));
        root.setBottom(status);
        root.getStyleClass().add("ade-window");

        Scene scene = new Scene(root, UiZoom.px(read.width), UiZoom.px(read.height));
        scene.setFill(Themes.backgroundFor(shared.getSettings().getTheme()));
        scene.getStylesheets()
                .add(UiZoom.sheet(AdeController.class
                        .getResource("/com/editora/styles/app.css")
                        .toExternalForm()));
        new KeyDispatcher(registry, keymap, this::say).install(scene);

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
        // The divider positions are fractions of the width the split has once it is laid out.
        split.setDividerPositions(dividers(split.getWidth() > 0 ? split.getWidth() : stage.getWidth(), read));
        host.shown(this);
    }

    /** The two divider positions that give the sidebar and the pane their saved widths in {@code width}. Pure. */
    static double[] dividers(double width, AdeWindowState s) {
        double w = Math.max(1, width);
        double left = Math.min(0.45, UiZoom.px(s.sidebarWidth) / w);
        double right = Math.max(left + 0.1, 1 - UiZoom.px(s.paneWidth) / w);
        return new double[] {left, Math.min(0.95, right)};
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
        String chord = keymap.displayChord(OPEN_ADE);
        String tip = chord == null ? tr("command." + SHOW_IDE) : tr("ade.showIde.tooltip", chord);
        ControlNames.tip(showIde, tip);
        showIde.setAccessibleText(tip); // TBAR-01: the name says the chord too
        showIde.setFocusTraversable(false);
        HBox header = UiZoom.spacing(new HBox(title, alpha, projectLabel, headerTitle, spacer, showIde), 8);
        UiZoom.padding(header, 4, 10, 4, 10);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("ade-header");
        return header;
    }

    /** The menu bar: File (Close Window, Quit) and Window (Show IDE Window). Every row is a command. */
    private MenuBar menuBar() {
        Menu file = new Menu(tr("menubar.file"));
        file.getItems().addAll(row(CLOSE_WINDOW, CLOSE_WINDOW), new SeparatorMenuItem(), row(QUIT, QUIT));
        Menu session = new Menu(tr("ade.menu.session"));
        Content filled = content;
        if (filled != null) {
            for (String id : filled.menuRows()) {
                session.getItems().add(id == null ? new SeparatorMenuItem() : row(id, id));
            }
        }
        Menu window = new Menu(tr("menubar.window"));
        Menu sides = new Menu(tr("ade.menu.panes"));
        for (String pane : AdeWindowState.PANES) {
            MenuItem item = row(paneCommand(pane), paneCommand(pane));
            item.setText(tr("ade.pane." + pane)); // in the Side Panes menu the pane's name says it all
            sides.getItems().add(item);
        }
        // The row shows the shared chord: in this window it is the IDE's Open ADE that shows the IDE.
        window.getItems()
                .addAll(
                        row(TOGGLE_SIDEBAR, TOGGLE_SIDEBAR),
                        sides,
                        new SeparatorMenuItem(),
                        row(NEXT_REGION, NEXT_REGION),
                        row(PREVIOUS_REGION, PREVIOUS_REGION),
                        new SeparatorMenuItem(),
                        row(SHOW_IDE, OPEN_ADE));
        MenuBar bar = new MenuBar(file, session, window);
        bar.getStyleClass().add("ade-menu-bar");
        return bar;
    }

    /** A menu row titled as command {@code id}'s menu title, running and showing the chord of {@code chordOf}. */
    private MenuItem row(String id, String chordOf) {
        String title =
                registry.get(id).map(c -> MenuTitles.forCommand(id, c.title())).orElse(id);
        MenuItem item = MenuChords.tag(new MenuItem(title), chordOf);
        item.setOnAction(e -> registry.run(id));
        return item;
    }

    private void registerCommands() {
        registry.register(Command.of(TOGGLE_SIDEBAR, this::toggleSidebar));
        registry.register(Command.of(SHOW_IDE, () -> host.showIde(project)));
        registry.register(Command.of(OPEN_ADE, () -> host.showIde(project)));
        registry.register(Command.of(CLOSE_WINDOW, this::close));
        registry.register(Command.of(QUIT, host::quit));
        registry.register(Command.of(NEXT_REGION, () -> cycleRegion(1)));
        registry.register(Command.of(PREVIOUS_REGION, () -> cycleRegion(-1)));
        for (String pane : AdeWindowState.PANES) {
            registry.register(Command.of(paneCommand(pane), () -> togglePane(pane)));
        }
    }

    /** The window's title and header name the project it is on. */
    private void showProject() {
        Path p = project;
        String name =
                p == null || p.getFileName() == null ? null : p.getFileName().toString();
        projectLabel.setText(name == null ? "" : name);
        Content filled = content;
        String chat = filled == null ? "" : filled.title().get();
        headerTitle.setText(chat == null || chat.isEmpty() ? "" : "· " + chat);
        if (chat != null && !chat.isEmpty()) {
            stage.setTitle(tr("ade.windowTitle.project", chat));
        } else {
            stage.setTitle(name == null ? tr("ade.windowTitle") : tr("ade.windowTitle.project", name));
        }
    }

    /**
     * Puts the window where it was: the saved place when it is still on a screen, else centred on the primary
     * screen. Maximized when it was.
     */
    private void place(AdeWindowState s) {
        stage.setWidth(UiZoom.px(s.width));
        stage.setHeight(UiZoom.px(s.height));
        Double x = s.x;
        Double y = s.y;
        if (x != null && y != null && onSomeScreen(x, y)) {
            stage.setX(x);
            stage.setY(y);
        } else {
            stage.centerOnScreen();
        }
        stage.setMaximized(s.maximized);
    }

    private static boolean onSomeScreen(double x, double y) {
        for (Screen screen : Screen.getScreens()) {
            Rectangle2D b = screen.getVisualBounds();
            if (b.contains(x + 40, y + 20)) { // its title bar can be grabbed there
                return true;
            }
        }
        return false;
    }

    /** What the window looks like now, as {@code ade-state.json} keeps it. */
    AdeWindowState currentState() {
        AdeWindowState s = new AdeWindowState();
        s.pane = state.pane;
        s.sidebarVisible = state.sidebarVisible;
        s.paneVisible = state.paneVisible;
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
        Region left = sidebar;
        Region right = sidePane;
        s.sidebarWidth =
                left != null && left.isVisible() && left.getWidth() > 0 ? left.getWidth() / zoom : state.sidebarWidth;
        s.paneWidth =
                right != null && right.isVisible() && right.getWidth() > 0 ? right.getWidth() / zoom : state.paneWidth;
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
        closedByUser();
        stage.close();
    }

    /** The user closed the window (its close button, or its Close command). */
    private void closedByUser() {
        if (closed) {
            return;
        }
        saveState();
        closed = true;
        Content filled = content;
        if (filled != null) {
            filled.dispose();
        }
        host.closed(this);
    }

    /**
     * The app is quitting with this window open ({@code app.quit} in any window, the system's Quit): saves the
     * window's state, which the config writer makes durable before the app exits. The window is left to the exit.
     */
    public void saveForQuit() {
        if (!closed) {
            saveState();
            closed = true;
            Content filled = content;
            if (filled != null) {
                filled.dispose();
            }
        }
    }

    /** Says {@code text} in the echo area (null clears it), dropping a link an earlier message offered. */
    private void say(@Nullable String text) {
        echo.setText(text == null ? "" : text);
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

    /** Shows or hides the sessions sidebar; the choice is kept in {@code ade-state.json}. */
    void toggleSidebar() {
        Region left = sidebar;
        SplitPane split = columns;
        if (left == null || split == null) {
            return;
        }
        boolean show = !left.isVisible();
        double[] at = split.getDividerPositions();
        left.setVisible(show);
        left.setManaged(show);
        state.sidebarVisible = show;
        if (show) {
            split.setDividerPositions(dividers(split.getWidth(), state));
        } else if (at.length > 0) {
            state.sidebarWidth = Math.max(AdeWindowState.MIN_SIDEBAR_WIDTH, left.getWidth() / UiZoom.px(1));
        }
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
        if (column.isVisible() && pane.equals(state.pane)) {
            boolean focused = contains(column, focusOwner());
            state.paneWidth = Math.max(AdeWindowState.MIN_PANE_WIDTH, column.getWidth() / UiZoom.px(1));
            column.setVisible(false);
            column.setManaged(false);
            state.paneVisible = false;
            sides.show(null);
            Content filled = content;
            if (focused && filled != null) {
                focusInto(filled.center());
            }
            return;
        }
        boolean wasHidden = !column.isVisible();
        state.pane = pane;
        state.paneVisible = true;
        column.setVisible(true);
        column.setManaged(true);
        sides.show(pane);
        if (wasHidden) {
            split.setDividerPositions(dividers(split.getWidth(), state));
        }
        sides.focus();
    }

    /** The side pane on screen, or {@code null} when the column is hidden. */
    public @Nullable String paneShown() {
        Region column = sidePane;
        return column != null && column.isVisible() ? state.pane : null;
    }

    /**
     * Moves the focus to the next ({@code step} 1) or previous (-1) region of the window — the sessions sidebar, the
     * transcript column, the side pane — skipping hidden ones and wrapping (ACC-06).
     */
    void cycleRegion(int step) {
        List<Region> regions = new ArrayList<>();
        for (Region r : new Region[] {sidebar, content == null ? null : content.center(), sidePane}) {
            if (r != null && r.isVisible()) {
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
        if (target == sidePane && panes != null) {
            panes.focus();
        } else {
            focusInto(target);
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

    /** Focuses the first control in {@code region} that takes the focus; the region itself when none does. */
    private static void focusInto(Region region) {
        Node first = firstFocusable(region);
        (first != null ? first : region).requestFocus();
    }

    private static @Nullable Node firstFocusable(Node node) {
        if (!node.isVisible() || node.isDisabled()) {
            return null;
        }
        if (node.isFocusTraversable()) {
            return node;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Node found = firstFocusable(child);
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
        return echo.getText();
    }

    /** The split holding the three columns; {@code null} until the window is built. For tests. */
    @Nullable
    SplitPane columns() {
        return columns;
    }
}
