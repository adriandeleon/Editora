package com.editora.ui;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableIntegerValue;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.InputMethodRequests;
import javafx.scene.input.InputMethodTextRun;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.base.Os;
import com.editora.browser.BrowserException;
import com.editora.browser.BrowserTab;
import com.editora.browser.ChatBrowsers;
import com.editora.browser.PageLog;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Preview pane (docs/ade-browser.md, "The Preview pane"; B2): the shown chat's tab of the ADE's browser,
 * drawn from its screencast, with an address row (Back, Forward, Reload, the address, a size), the user's mouse,
 * wheel, keys and input-method text sent back to the page, and an empty state for no chat, no page yet (with the
 * chat's running apps to open), no browser, and a browser that exited.
 *
 * <p>Nothing starts until an address is opened: following a chat that never opened a page starts no browser. Frames
 * come only while the pane is on screen and its window is not minimised ({@link #follow} with {@code null}, the
 * window's iconified state); the tab runs on, without frames, while hidden. The page takes the keyboard, as a terminal
 * does: the ADE's own commands ({@code tool.ade*}, {@code ade.*}, the palette, region cycling, the permission answers)
 * still reach the window, and Shift+Esc leaves the page for the address.
 *
 * <p>Under the page, the console strip ({@link AdePreviewConsole}, B4) lists the page's errors and failed requests and
 * counts them on the stripe button. Showing a tab is what asks for its console and network ({@link BrowserTab#log}): a
 * tab the pane never showed records none. Off screen, the pane still follows the chat shown ({@link #offScreenChat}),
 * so the count is that chat's, but it turns nothing on. FX thread unless a method says otherwise.
 */
final class AdePreviewPane implements AdePane {

    private static final Logger LOG = Logger.getLogger(AdePreviewPane.class.getName());

    static final String BACK = "ade.preview.back";
    static final String FORWARD = "ade.preview.forward";
    static final String RELOAD = "ade.preview.reload";
    static final String ADDRESS = "ade.preview.address";
    static final String CONSOLE = "ade.preview.console";
    /** Opens the page shown in the user's own browser (ADE UI/UX review 2026-12-11, W28). */
    static final String OPEN_EXTERNAL = "ade.preview.openInBrowser";

    static final String POP_OUT = "ade.preview.popOut";

    /** How long an address the user opened may take to load before the pane says so. */
    static final Duration LOAD = Duration.ofSeconds(30);

    /** How often the browser is told it is in use while the pane shows its frames. */
    static final javafx.util.Duration KEEP_ALIVE = javafx.util.Duration.minutes(1);

    /** How long the pane's size must stay put before the screencast is asked again at the new size. */
    static final javafx.util.Duration RESIZE_QUIET = javafx.util.Duration.millis(150);

    /** The page's size: the pane's own (Fit), or a phone's, a tablet's or a desktop's. */
    enum Preset {
        FIT(0, 0, false),
        MOBILE(375, 812, true),
        TABLET(768, 1024, true),
        DESKTOP(1280, 800, false);

        final int width;
        final int height;
        final boolean mobile;

        Preset(int width, int height, boolean mobile) {
            this.width = width;
            this.height = height;
            this.mobile = mobile;
        }

        String title() {
            return tr("ade.previewPane.size." + name().toLowerCase(Locale.ROOT));
        }
    }

    /**
     * The colour scheme the page is told the user prefers ({@code prefers-color-scheme}, gap G13): the system's (no
     * emulation), light or dark. Set on the chat's tab through CDP {@code Emulation.setEmulatedMedia} and kept by that
     * tab while it lives.
     */
    enum Scheme {
        SYSTEM(null),
        LIGHT("light"),
        DARK("dark");

        /** The media feature's value; null for none (the system's). */
        final @Nullable String value;

        Scheme(@Nullable String value) {
            this.value = value;
        }

        String title() {
            return tr("ade.previewPane.scheme." + name().toLowerCase(Locale.ROOT));
        }

        /** The scheme a tab reports ({@link BrowserTab#colorScheme}); the system's for any other value. */
        static Scheme of(@Nullable String value) {
            for (Scheme s : values()) {
                if (java.util.Objects.equals(s.value, value)) {
                    return s;
                }
            }
            return SYSTEM;
        }
    }

    /** The colour-scheme commands (Preview: Light, Dark, System Colour Scheme), by scheme. */
    static final String SCHEME_LIGHT = "ade.preview.schemeLight";

    static final String SCHEME_DARK = "ade.preview.schemeDark";
    static final String SCHEME_SYSTEM = "ade.preview.schemeSystem";

    /** What the page area says instead of a page. */
    enum Empty {
        NONE,
        NO_CHAT,
        NO_PAGE,
        NO_BROWSER,
        EXITED
    }

    private final AdePaneHost host;

    /** Tells the HTML preview's server of the agent's writes while the pane shows the chat (B5). */
    private final AdeHtmlReloads reloads;

    private final Supplier<@Nullable ChatBrowsers> browsers;
    private final Consumer<Runnable> fx;

    /** The tab's calls, in order: input, the screencast's start and stop, acknowledgements. */
    private final ExecutorService calls = Executors.newSingleThreadExecutor(
            Thread.ofVirtual().name("ade-preview-calls").factory());

    /** Where frames are decoded, one at a time. */
    private final ExecutorService decoder = Executors.newSingleThreadExecutor(
            Thread.ofVirtual().name("ade-preview-frames").factory());

    /** Where the browser is reached and pages load: each blocks, so each has its own (virtual) thread. */
    private final ExecutorService loads = Executors.newThreadPerTaskExecutor(
            Thread.ofVirtual().name("ade-preview-load-", 0).factory());

    private final AdePreviewFrames frames;

    /** The console strip under the page (B4). */
    private final AdePreviewConsole console;

    private final VBox root;
    private final Button back = new Button();
    private final Button forward = new Button();
    private final Button reload = new Button();
    /** Open in Your Browser, in the address row (W28): it was offered only once the browser was gone. */
    private final Button external = new Button();

    private final Button popOut = new Button();

    /** The page's own window while it is popped out (B5); null while the page is in the pane. */
    private @Nullable Stage popped;

    /** What the pane shows in the page's place while it is popped out. */
    private final VBox poppedNote = new VBox();

    private final TextField address = new TextField();
    /** The size list: the page's size, then its colour scheme (G13), each a group of radio rows. */
    private final MenuButton size = new MenuButton();

    private final ToggleGroup sizes = new ToggleGroup();
    private final ToggleGroup schemes = new ToggleGroup();
    private final Map<Preset, RadioMenuItem> sizeRows = new java.util.EnumMap<>(Preset.class);
    private final Map<Scheme, RadioMenuItem> schemeRows = new java.util.EnumMap<>(Scheme.class);
    /** The colour scheme the shown chat's tab has. */
    private Scheme scheme = Scheme.SYSTEM;

    private final Label status = new Label();

    /** "The agent is using this page", with Stop, while the chat's agent is in a browser tool call (B3). */
    private final HBox driving = new HBox();

    private final Label drivingText = new Label();
    private final Button takeOver = new Button();

    /** Whether the agent is driving the tab followed: the user's input to the page is dropped meanwhile. FX thread. */
    private boolean agentDriving;

    /** What stops hearing which chats' agents drive their tabs; null until a browser is there to hear. */
    private @Nullable Runnable stopDriving;

    private final StackPane stage = new StackPane();
    private final Pane page = new Pane();
    private final ImageView image = new ImageView();
    private final VBox empty = new VBox();
    private final Label emptyText = new Label();
    private final HBox emptyActions = new HBox();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper(false);
    private final PauseTransition resized = new PauseTransition(RESIZE_QUIET);

    /**
     * While frames are asked for, the browser is told now and then that it is in use, so a page being watched is not
     * ended as idle ({@link ChatBrowsers#IDLE}).
     */
    private final Timeline keepAlive = new Timeline(new KeyFrame(KEEP_ALIVE, e -> touchBrowser()));

    /** The chat followed (its record id), its folder, and its tab once it has one. */
    private @Nullable String chatId;

    private @Nullable Path folder;
    private @Nullable BrowserTab tab;
    private @Nullable Runnable stopNavigated;

    /** Bumped on each chat change: a reply for an earlier chat is dropped (PERF-03). */
    private long chatGeneration;

    /** The chat generation whose running apps were looked for; -1 for none. */
    private long offered = -1;

    /** Whether the pane is on screen, following a chat (not {@link #follow} with null). */
    private boolean shown;

    /** Whether frames are asked for now. */
    private boolean casting;

    private Preset preset = Preset.FIT;
    private Empty emptyState = Empty.NO_CHAT;

    /** The size of the page the last frame showed, in CSS pixels: the mouse's position is mapped onto it. */
    private double pageWidth;

    private double pageHeight;

    /** What the page last put in the address; text other than this in a focused address is the user's. */
    private String shownAddress = "";

    /** The address last asked for: the no-browser state offers it to the system browser. */
    private String lastUrl = "";

    /** A mouse move not yet sent: moves are coalesced, the latest wins. */
    private final AtomicReference<BrowserTab.@Nullable MouseEvent> move = new AtomicReference<>();

    /** The buttons held down, as {@link BrowserTab.Button#bit}s. */
    private int held;

    private @Nullable Window window;
    /** Stops the pane hearing the browser's exits; null until it first had a tab. */
    private @Nullable Runnable stopExit;

    private boolean disposed;

    private final ChangeListener<Boolean> windowState = (o, was, now) -> castIfShown();

    /** The window the pane is in, through its scene: kept, so its listener lives as long as the pane. */
    private final ObservableValue<@Nullable Window> windowOf =
            stage.sceneProperty().flatMap(Scene::windowProperty);

    AdePreviewPane(AdePaneHost host) {
        this(host, host::browsers, Platform::runLater);
    }

    /** {@code browsers} gives the app's browsers (null: none here); {@code fx} runs on the FX thread. */
    AdePreviewPane(AdePaneHost host, Supplier<@Nullable ChatBrowsers> browsers, Consumer<Runnable> fx) {
        this.host = host;
        this.reloads = new AdeHtmlReloads(host::htmlChanged);
        this.browsers = browsers;
        this.fx = fx;
        this.frames = new AdePreviewFrames(decoder, fx, this::showFrame);
        this.console = new AdePreviewConsole(fx);
        console.setSourceOpener(this::openSource);

        iconButton(back, Icons.chevronLeft(), BACK, () -> go(-1));
        iconButton(forward, Icons.chevronRight(), FORWARD, () -> go(1));
        iconButton(reload, Icons.refresh(), RELOAD, this::reloadPage);
        iconButton(external, Icons.openInTab(), OPEN_EXTERNAL, this::openExternally);
        iconButton(popOut, Icons.detach(), POP_OUT, this::popOut);
        address.setPromptText(tr("ade.previewPane.addressPrompt"));
        address.setAccessibleText(tr("ade.previewPane.address"));
        address.getStyleClass().add("ade-preview-address");
        address.setOnAction(e -> open(address.getText()));
        HBox.setHgrow(address, Priority.ALWAYS);
        address.setMinWidth(0);
        buildSizeList();
        HBox row = UiZoom.spacing(new HBox(back, forward, reload, address, external, size, popOut), 4);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("ade-preview-row");

        status.getStyleClass().addAll("ade-placeholder", "ade-preview-status");
        status.setWrapText(true);
        status.setAccessibleRole(AccessibleRole.TEXT);
        setStatus("");

        image.setPreserveRatio(true);
        image.setSmooth(true);
        page.getChildren().add(image);
        page.getStyleClass().add("ade-preview-page");
        page.setFocusTraversable(true);
        page.setAccessibleRole(AccessibleRole.IMAGE_VIEW);
        page.setAccessibleText(tr("ade.previewPane.page"));
        page.setMinSize(0, 0);
        keepAlive.setCycleCount(Animation.INDEFINITE);
        page.getProperties().put(KeyDispatcher.SHELL_KEYS, (BiPredicate<String, String>) AdePreviewPane::reachesWindow);
        wireInput();

        emptyText.getStyleClass().add("ade-placeholder");
        emptyText.setWrapText(true);
        emptyText.setFocusTraversable(true); // reachable, so a screen reader reads why it is empty
        emptyText.setAccessibleRole(AccessibleRole.TEXT);
        emptyActions.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(emptyActions, 6);
        emptyActions.getStyleClass().add("ade-preview-empty-actions");
        empty.getChildren().addAll(emptyText, emptyActions);
        UiZoom.spacing(empty, 8);
        empty.setAlignment(Pos.TOP_LEFT);
        empty.getStyleClass().add("ade-preview-empty");
        UiZoom.padding(empty, 12, 12, 12, 12);

        stage.getChildren().addAll(page, empty);
        stage.setMinSize(0, 0);
        stage.getStyleClass().add("ade-preview-stage");
        VBox.setVgrow(stage, Priority.ALWAYS);
        stage.widthProperty().addListener((o, was, now) -> areaChanged());
        stage.heightProperty().addListener((o, was, now) -> areaChanged());
        resized.setOnFinished(e -> {
            if (casting) {
                cast(); // the frames and the Fit page follow the new size
            }
        });
        windowOf.addListener((o, was, now) -> windowChanged(now));

        drivingText.setText(tr("ade.previewPane.driving"));
        drivingText.setAccessibleRole(AccessibleRole.TEXT);
        drivingText.getStyleClass().add("ade-preview-driving-text");
        drivingText.setMinWidth(0);
        HBox.setHgrow(drivingText, Priority.ALWAYS);
        drivingText.setMaxWidth(Double.MAX_VALUE);
        takeOver.setText(tr("ade.previewPane.stopAgent"));
        takeOver.setAccessibleText(tr("ade.previewPane.stopAgent.tip"));
        ControlNames.tip(takeOver, tr("ade.previewPane.stopAgent.tip"));
        takeOver.getStyleClass().addAll("small", "ade-preview-take-over");
        takeOver.setOnAction(e -> takeOver());
        driving.getChildren().addAll(drivingText, takeOver);
        driving.setAlignment(Pos.CENTER_LEFT);
        driving.getStyleClass().add("ade-preview-driving");
        UiZoom.spacing(driving, 6);
        driving.setVisible(false);
        driving.setManaged(false);

        Label poppedText = new Label(tr("ade.previewPane.poppedOut"));
        poppedText.getStyleClass().add("ade-placeholder");
        poppedText.setWrapText(true);
        poppedText.setFocusTraversable(true); // reachable, so a screen reader reads where the page went
        poppedText.setAccessibleRole(AccessibleRole.TEXT);
        Button bringBack = new Button(tr("ade.previewPane.bringBack"));
        bringBack.getStyleClass().add("small");
        bringBack.setOnAction(e -> bringBack());
        poppedNote.getChildren().addAll(poppedText, bringBack);
        poppedNote.getStyleClass().add("ade-preview-popped");
        UiZoom.spacing(poppedNote, 8);
        UiZoom.padding(poppedNote, 12, 12, 12, 12);
        VBox.setVgrow(poppedNote, Priority.ALWAYS);

        root = UiZoom.spacing(UiZoom.padding(new VBox(row, status, driving, stage, console.view()), 4, 8, 8, 8), 6);
        root.getStyleClass().add("ade-preview-pane");
        showEmpty(Empty.NO_CHAT);
        refreshButtons();
    }

    // --- pop out ----------------------------------------------------------------------------------------------------

    /**
     * Pop out (docs/ade-browser.md, B5): the page goes to a window of its own, which can be larger than the pane and
     * stays up when the pane does not show; the pane says so, with Bring back. The address row and the console stay in
     * the pane. Closing the window brings the page back. Already out, the window comes to the front.
     */
    void popOut() {
        Stage out = popped;
        if (out != null) {
            out.toFront();
            return;
        }
        Scene here = root.getScene();
        Window owner = here == null ? null : here.getWindow();
        double w = Math.max(UiZoom.px(800), stage.getWidth());
        double h = Math.max(UiZoom.px(600), stage.getHeight());
        int at = root.getChildren().indexOf(stage);
        root.getChildren().set(at, poppedNote);
        javafx.scene.layout.BorderPane holder = new javafx.scene.layout.BorderPane(stage);
        holder.getStyleClass().add("ade-preview-pane");
        Scene scene = new Scene(holder, w, h);
        if (here != null) {
            scene.getStylesheets().setAll(here.getStylesheets()); // the window's theme
            holder.getStyleClass().addAll(here.getRoot().getStyleClass());
        }
        Stage window = new Stage();
        window.titleProperty()
                .bind(address.textProperty().map(a -> tr("ade.previewPane.poppedTitle", a.isBlank() ? "" : a)));
        if (owner != null) {
            window.initOwner(owner);
        }
        window.setScene(scene);
        WindowPlacement.centerOnOwner(window, owner, w, h);
        window.setOnHidden(e -> returned(holder));
        popped = window;
        window.show();
        page.requestFocus();
    }

    /** Bring back: closes the page's own window, which puts the page back in the pane. */
    void bringBack() {
        Stage out = popped;
        if (out != null) {
            out.hide(); // → returned
        }
    }

    /** The page's window closed: the page is the pane's again, and frames follow the pane as before. */
    private void returned(javafx.scene.layout.BorderPane holder) {
        if (popped == null) {
            return;
        }
        popped = null;
        holder.setCenter(null);
        int at = root.getChildren().indexOf(poppedNote);
        if (at >= 0) {
            root.getChildren().set(at, stage);
        }
        castIfShown();
    }

    /** Whether the page is in its own window. */
    boolean poppedOut() {
        return popped != null;
    }

    private static void iconButton(Button b, javafx.scene.Node icon, String command, Runnable action) {
        b.setGraphic(icon);
        b.getStyleClass().addAll("flat", "ade-preview-button");
        b.setFocusTraversable(false); // the palette and the menus have them (TBAR-02, TBAR-08)
        Icons.name(b, tr("command." + command));
        b.setOnAction(e -> action.run());
    }

    // --- following the chat -------------------------------------------------------------------------------------

    @Override
    public Region view() {
        return root;
    }

    @Override
    public void follow(@Nullable TranscriptModel model) {
        if (model == null) {
            hide(); // off screen: no frames, the tab runs on
        }
    }

    @Override
    public void followChat(@Nullable Context chat) {
        String id = chat == null || chat.record() == null ? null : chat.record().id();
        if (chat == null) {
            hide();
            return;
        }
        shown = true;
        folder = chat.folder();
        reloads.follow(chat.transcript(), chat.folder()); // what the agent writes reloads a page the pane serves
        if (id == null) {
            leaveChat();
            showEmpty(Empty.NO_CHAT);
            return;
        }
        if (id.equals(chatId)) {
            if (emptyState == Empty.NO_PAGE && offered != chatGeneration) {
                offerRunningApps(chatGeneration); // followed off screen: not looked for yet
            }
            castIfShown(); // back on screen
            return;
        }
        leaveChat();
        chatId = id;
        long generation = ++chatGeneration;
        showEmpty(Empty.NO_PAGE);
        offerRunningApps(generation);
        ChatBrowsers b = browsers.get();
        if (b == null) {
            return;
        }
        hearDriving(b);
        refreshDriving();
        adoptTab(b, id, generation);
    }

    /**
     * The chat shown changed while the pane is off screen: it follows that chat for the stripe's count, without frames,
     * and turns on nothing (a log the chat's tab records already is counted). Shown again, it shows that chat.
     */
    @Override
    public void offScreenChat(@Nullable Context chat) {
        String id = chat == null || chat.record() == null ? null : chat.record().id();
        if (disposed || shown || java.util.Objects.equals(id, chatId)) {
            return;
        }
        leaveChat();
        folder = chat == null ? null : chat.folder();
        showEmpty(id == null ? Empty.NO_CHAT : Empty.NO_PAGE);
        if (id == null) {
            return;
        }
        chatId = id;
        long generation = ++chatGeneration;
        offered = -1; // the running apps are looked for once it shows
        ChatBrowsers b = browsers.get();
        if (b == null) {
            return;
        }
        hearDriving(b);
        refreshDriving();
        if (tab == null) {
            adoptTab(b, id, generation);
        }
    }

    /** Shows chat {@code id}'s tab if it has one: one the pane opened before, or the agent's. */
    private void adoptTab(ChatBrowsers b, String id, long generation) {
        run(loads, () -> {
            try {
                if (b.hasTab(id)) {
                    BrowserTab t = b.tab(id);
                    fx.accept(() -> {
                        if (generation == chatGeneration) {
                            adopt(t, true);
                        }
                    });
                }
            } catch (BrowserException e) {
                fx.accept(() -> failed(generation, e));
            }
        });
    }

    // --- the agent driving (B3) -----------------------------------------------------------------------------------

    private void hearDriving(ChatBrowsers b) {
        if (stopDriving != null) {
            return;
        }
        stopDriving = b.onDriving(id -> fx.accept(() -> {
            if (!disposed && id.equals(chatId)) {
                refreshDriving();
            }
        }));
    }

    /**
     * Shows whether the agent is driving the chat's tab; the first call of an agent that opened the tab itself has the
     * pane show it.
     */
    private void refreshDriving() {
        ChatBrowsers b = browsers.get();
        String id = chatId;
        boolean on = b != null && id != null && b.driving(id);
        agentDriving = on;
        driving.setVisible(on);
        driving.setManaged(on);
        if (b != null && id != null && tab == null) {
            adoptTab(b, id, chatGeneration);
        }
        watchLog(); // the agent's browser_console may have turned the log on
    }

    /** Stop: the agent's calls on the tab are cancelled, and the page is the user's again. */
    private void takeOver() {
        ChatBrowsers b = browsers.get();
        String id = chatId;
        if (b != null && id != null) {
            b.stopDriving(id);
        }
        page.requestFocus();
    }

    /** The pane left the screen: frames stop; the chat and its tab are kept for when it shows again. */
    private void hide() {
        shown = false;
        if (popped == null) { // a popped-out page still shows, in its own window
            stopCast();
        }
        reloads.follow(null, null);
    }

    /** Lets go of the chat followed: its frames stop and its navigations are no longer heard. */
    private void leaveChat() {
        stopCast();
        Runnable stop = stopNavigated;
        stopNavigated = null;
        if (stop != null) {
            stop.run();
        }
        chatGeneration++;
        chatId = null;
        tab = null;
        showScheme(Scheme.SYSTEM);
        console.follow(null);
        agentDriving = false;
        driving.setVisible(false);
        driving.setManaged(false);
        pageWidth = 0;
        pageHeight = 0;
        image.setImage(null);
        address.clear();
        shownAddress = "";
        setStatus("");
        busy.set(false);
        refreshButtons();
    }

    /**
     * {@code t} is the chat's tab: its navigations fill the address, and its frames show when the pane does. With
     * {@code showItsUrl} (a tab the pane did not open: the agent's, or one opened before) the address also shows the
     * page the tab is on. That is read after the pane hears the tab's navigations, not before: a page that loads in
     * between (the agent's first call, which made the tab, opening its app) would otherwise reach neither, and the
     * address would keep about:blank.
     */
    private void adopt(BrowserTab t, boolean showItsUrl) {
        if (tab == t) {
            castIfShown();
            return;
        }
        Runnable stop = stopNavigated;
        if (stop != null) {
            stop.run();
        }
        stopCast();
        tab = t;
        showScheme(Scheme.of(t.colorScheme())); // the tab keeps its scheme while it lives
        long generation = chatGeneration;
        run(calls, () -> {
            try {
                AtomicInteger heard = new AtomicInteger();
                Runnable off = t.onNavigated(url -> {
                    heard.incrementAndGet();
                    fx.accept(() -> {
                        if (generation == chatGeneration) {
                            showUrl(url);
                        }
                    });
                });
                int seen = heard.get();
                String now = null;
                BrowserException unread = null;
                if (showItsUrl) {
                    try {
                        now = t.url();
                    } catch (BrowserException e) {
                        unread = e;
                    }
                }
                String at = now;
                BrowserException why = unread;
                fx.accept(() -> {
                    if (generation == chatGeneration && tab == t) {
                        stopNavigated = off;
                        if (why != null) {
                            failed(generation, why);
                        } else if (at != null && heard.get() == seen) {
                            showUrl(at); // no navigation since it was read: a later one shows itself
                        }
                    } else {
                        off.run();
                    }
                });
            } catch (BrowserException e) {
                fx.accept(() -> failed(generation, e));
            }
        });
        hearExit();
        showEmpty(Empty.NONE);
        refreshButtons();
        castIfShown();
    }

    /** The page is at {@code url}: the address says so, unless the user is typing another there. */
    private void showUrl(String url) {
        if (!address.isFocused() || address.getText().equals(shownAddress)) {
            address.setText(url);
        }
        shownAddress = url;
        lastUrl = url;
    }

    // --- opening pages --------------------------------------------------------------------------------------------

    /**
     * Opens what the user typed: a full address, or a host, a {@code host:port} or a bare port (localhost). Starts
     * the browser and the chat's tab when there is none.
     */
    void open(String typed) {
        String id = chatId;
        if (id == null) {
            return;
        }
        String url = normalize(typed);
        if (url == null) {
            setStatus(typed.isBlank() ? "" : tr("ade.previewPane.badAddress", typed.strip()));
            return;
        }
        ChatBrowsers known = browsers.get();
        if (known != null) {
            known.openedByUser(id, url); // a site the user opens is the chat's: its agent may open it too (B5 rule)
        }
        address.setText(url);
        shownAddress = url;
        lastUrl = url;
        ChatBrowsers b = browsers.get();
        if (b == null) {
            showEmpty(Empty.NO_BROWSER);
            return;
        }
        long generation = chatGeneration;
        busy.set(true);
        setStatus(tr("ade.previewPane.loading", url));
        page.requestFocus(); // where the keys go once it shows
        run(loads, () -> {
            try {
                BrowserTab t = b.tab(id);
                t.log(); // before the page loads, so the strip has its first requests too (B4)
                fx.accept(() -> {
                    if (generation == chatGeneration) {
                        adopt(t, false);
                    }
                });
                t.navigate(url, LOAD);
                fx.accept(() -> {
                    if (generation == chatGeneration) {
                        busy.set(false);
                        setStatus("");
                    }
                });
            } catch (BrowserException e) {
                fx.accept(() -> failed(generation, e));
            }
        });
    }

    /**
     * The address {@code typed} stands for, or null for none: http, https and file addresses as they are, {@code
     * about:blank}; a bare port, a loopback host or {@code host:port} as {@code http://}; any other host as {@code
     * https://}. Browser-internal pages ({@code chrome://}) and other schemes are refused. Pure.
     */
    static @Nullable String normalize(String typed) {
        String t = typed.strip();
        if (t.isEmpty() || t.chars().anyMatch(Character::isWhitespace)) {
            return null;
        }
        if (t.equals("about:blank")) {
            return t;
        }
        if (t.matches("\\d{1,5}")) {
            return "http://localhost:" + t;
        }
        if (t.startsWith(":") && t.substring(1).matches("\\d{1,5}(/.*)?")) {
            return "http://localhost" + t;
        }
        int scheme = t.indexOf("://");
        if (scheme > 0) {
            String s = t.substring(0, scheme).toLowerCase(Locale.ROOT);
            if (!s.equals("http") && !s.equals("https") && !s.equals("file")) {
                return null;
            }
            String url = s + t.substring(scheme); // HTTP://x opens as http://x
            return valid(url) ? url : null;
        }
        if (t.matches("[A-Za-z][A-Za-z0-9+.-]*:[^0-9].*")) {
            return null; // another scheme: chrome:, javascript:, data:, view-source:
        }
        String host = t.replaceFirst("[:/?#].*$", "").toLowerCase(Locale.ROOT);
        boolean loopback = host.equals("localhost")
                || host.endsWith(".localhost")
                || host.equals("127.0.0.1")
                || host.startsWith("[");
        boolean port = t.matches("[^/]*:\\d{1,5}([/?#].*)?");
        String url = (loopback || port ? "http://" : "https://") + t;
        return valid(url) ? url : null;
    }

    private static boolean valid(String url) {
        try {
            URI u = URI.create(url);
            return u.getScheme() != null && (u.getHost() != null || "file".equalsIgnoreCase(u.getScheme()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void go(int delta) {
        BrowserTab t = tab;
        if (t != null) {
            run(calls, () -> {
                try {
                    t.go(delta);
                } catch (BrowserException e) {
                    LOG.log(Level.FINE, "Back or forward failed", e);
                }
            });
        }
    }

    private void reloadPage() {
        BrowserTab t = tab;
        if (t == null) {
            if (!lastUrl.isEmpty()) {
                open(lastUrl); // the browser exited: Reload opens the page again in a new one
            }
            return;
        }
        run(calls, () -> {
            try {
                t.reload();
            } catch (BrowserException e) {
                long generation = chatGeneration;
                fx.accept(() -> failed(generation, e));
            }
        });
    }

    /** Says {@code sentence} under the address row, as the pane's own status (a link it could not open). */
    void say(String sentence) {
        setStatus(sentence);
    }

    /**
     * Opens the file of the chat's folder where console line {@code line}'s error was thrown, at its line, in the IDE
     * window on the folder (docs/ade-browser.md, "Links to the rest of Editora"); says so under the address row when
     * the page's address is no file of the folder. The file is looked for off the FX thread.
     */
    private void openSource(AdePreviewConsole.Line line) {
        Path f = folder;
        if (f == null) {
            return;
        }
        long generation = chatGeneration;
        run(loads, () -> {
            AdePreviewSources.Source source = AdePreviewSources.of(line.where(), f);
            fx.accept(() -> {
                if (generation != chatGeneration) {
                    return;
                }
                if (source == null) {
                    setStatus(tr("ade.previewPane.console.noSource", AdePreviewConsole.shortWhere(line.where())));
                } else {
                    host.openInIde(f, source.file(), source.line());
                }
            });
        });
    }

    /** What went wrong in generation {@code generation}'s chat, said where it belongs. */
    private void failed(long generation, BrowserException e) {
        if (generation != chatGeneration) {
            return;
        }
        busy.set(false);
        switch (e.reason()) {
            case NOT_FOUND, BLOCKED_BY_POLICY -> {
                setStatus(e.userMessage());
                showEmpty(Empty.NO_BROWSER);
            }
            case EXITED -> exited();
            default -> setStatus(e.userMessage());
        }
    }

    /** The browser exited, or the chat's tab closed: the page is gone until it is opened again. */
    private void exited() {
        stopCast();
        tab = null;
        console.follow(null);
        image.setImage(null);
        showEmpty(Empty.EXITED);
        refreshButtons();
    }

    private void hearExit() {
        ChatBrowsers b = browsers.get();
        if (stopExit != null || b == null) {
            return;
        }
        stopExit = b.onExit(why -> fx.accept(() -> {
            if (!disposed && tab != null) {
                setStatus(why.userMessage());
                exited();
            }
        }));
    }

    // --- the screencast -------------------------------------------------------------------------------------------

    /** Asks for frames when the pane shows a tab on screen, in a window that is not minimised; stops them if not. */
    private void castIfShown() {
        watchLog();
        if ((shown || popped != null) && tab != null && windowOpen()) {
            if (!casting) {
                cast();
            }
        } else {
            stopCast();
        }
    }

    /**
     * The strip follows the tab's console and network. Shown on screen, the pane asks for them ({@link BrowserTab#log}:
     * the user is looking at the page); off screen it only reads a log something else asked for.
     */
    private void watchLog() {
        BrowserTab t = tab;
        if (t == null) {
            console.follow(null);
            return;
        }
        PageLog kept = t.loggedSoFar();
        if (kept != null || !shown) {
            console.follow(kept);
            return;
        }
        long generation = chatGeneration;
        run(calls, () -> {
            try {
                PageLog l = t.log();
                fx.accept(() -> {
                    if (generation == chatGeneration && tab == t) {
                        console.follow(l);
                    }
                });
            } catch (BrowserException e) {
                LOG.log(Level.FINE, "The preview's console could not start", e); // the page's own call says why
            }
        });
    }

    private boolean windowOpen() {
        Window w = window;
        return w != null && w.isShowing() && !(w instanceof Stage s && s.isIconified());
    }

    /** (Re)starts the frames at the page area's size, and lays the page out at the size picked. */
    private void cast() {
        BrowserTab t = tab;
        if (t == null) {
            return;
        }
        double w = Math.max(1, stage.getWidth());
        double h = Math.max(1, stage.getHeight());
        double scale = window == null ? 1 : Math.max(1, window.getOutputScaleX());
        int maxW = (int) Math.ceil(w * scale);
        int maxH = (int) Math.ceil(h * scale);
        Preset p = preset;
        int vw = p == Preset.FIT ? (int) w : p.width;
        int vh = p == Preset.FIT ? (int) h : p.height;
        long generation = frames.start();
        touchBrowser();
        keepAlive.play();
        casting = true;
        Consumer<BrowserTab.Frame> receiver = frames.receiver(t, generation);
        run(calls, () -> {
            try {
                t.viewport(vw, vh, p.mobile);
                t.screencast(maxW, maxH, receiver);
            } catch (BrowserException e) {
                long chat = chatGeneration;
                fx.accept(() -> failed(chat, e));
            }
        });
    }

    private void stopCast() {
        if (!casting) {
            return;
        }
        casting = false;
        frames.stop();
        keepAlive.stop();
        BrowserTab t = tab;
        if (t != null) {
            run(calls, t::stopScreencast);
        }
    }

    /** FX thread, from {@link AdePreviewFrames}: the frame is set, and nothing else is done. */
    private void showFrame(Image frame, double width, double height) {
        pageWidth = width;
        pageHeight = height;
        image.setImage(frame);
        if (emptyState != Empty.NONE) {
            showEmpty(Empty.NONE);
        }
        fitImage();
    }

    private void areaChanged() {
        fitImage();
        if (casting) {
            resized.playFromStart();
        }
    }

    private void fitImage() {
        image.setFitWidth(Math.max(1, stage.getWidth()));
        image.setFitHeight(Math.max(1, stage.getHeight()));
    }

    private void setPreset(Preset p) {
        RadioMenuItem row = sizeRows.get(p);
        if (row != null && !row.isSelected()) {
            row.setSelected(true);
        }
        if (p == preset) {
            return;
        }
        preset = p;
        refreshSizeText();
        if (casting) {
            cast();
        }
    }

    /**
     * The size list: Fit, Phone, Tablet and Desktop, then the colour scheme the page is told the user prefers (Light,
     * Dark, System; G13). One button, as before, naming the size and, when it is not the system's, the scheme.
     */
    private void buildSizeList() {
        size.getStyleClass().add("ade-preview-size");
        ControlNames.tip(size, tr("ade.previewPane.size"));
        for (Preset p : Preset.values()) {
            RadioMenuItem sizeRow = new RadioMenuItem(p.title());
            sizeRow.setToggleGroup(sizes);
            sizeRow.setSelected(p == preset);
            sizeRow.setOnAction(e -> setPreset(p));
            sizeRows.put(p, sizeRow);
            size.getItems().add(sizeRow);
        }
        MenuItem heading = RowReasons.placeholder(new MenuItem(tr("ade.previewPane.scheme")));
        size.getItems().addAll(new SeparatorMenuItem(), heading);
        for (Scheme sc : Scheme.values()) {
            RadioMenuItem row = new RadioMenuItem(sc.title());
            row.setToggleGroup(schemes);
            row.setSelected(sc == scheme);
            row.setOnAction(e -> chooseScheme(sc));
            MenuChords.tag(
                    row,
                    switch (sc) {
                        case LIGHT -> SCHEME_LIGHT;
                        case DARK -> SCHEME_DARK;
                        case SYSTEM -> SCHEME_SYSTEM;
                    });
            schemeRows.put(sc, row);
            size.getItems().add(row);
        }
        size.setOnShowing(e -> {
            boolean noTab = tab == null;
            for (RadioMenuItem row : schemeRows.values()) {
                RowReasons.because(row, noTab ? "ade.previewPane.schemeNoPage" : null);
            }
        });
        refreshSizeText();
    }

    /** The size button's words: the size, and the colour scheme unless it is the system's. */
    private void refreshSizeText() {
        String text = scheme == Scheme.SYSTEM
                ? preset.title()
                : tr("ade.previewPane.sizeAndScheme", preset.title(), scheme.title());
        size.setText(text);
        size.setAccessibleText(tr("ade.previewPane.sizeAccessible", preset.title(), scheme.title()));
    }

    /**
     * Tells the shown chat's tab the page's colour scheme ({@code prefers-color-scheme}), which the tab keeps while it
     * lives (G13). False with no tab: there is no page to tell.
     */
    boolean chooseScheme(Scheme next) {
        BrowserTab t = tab;
        if (t == null) {
            showScheme(scheme);
            return false;
        }
        showScheme(next);
        long generation = chatGeneration;
        run(calls, () -> {
            try {
                t.colorScheme(next.value);
            } catch (BrowserException e) {
                fx.accept(() -> failed(generation, e));
            }
        });
        return true;
    }

    /** The list shows {@code sc} as the tab's scheme. */
    private void showScheme(Scheme sc) {
        scheme = sc;
        RadioMenuItem row = schemeRows.get(sc);
        if (row != null && !row.isSelected()) {
            row.setSelected(true);
        }
        refreshSizeText();
    }

    /** The pane's window, once it has one: frames follow whether it shows and whether it is minimised. */
    private void windowChanged(@Nullable Window now) {
        Window was = window;
        if (was != null) {
            was.showingProperty().removeListener(windowState);
            if (was instanceof Stage s) {
                s.iconifiedProperty().removeListener(windowState);
            }
        }
        window = now;
        if (now != null) {
            now.showingProperty().addListener(windowState);
            if (now instanceof Stage s) {
                s.iconifiedProperty().addListener(windowState);
            }
        }
        castIfShown();
    }

    /** Tells the browser it is in use, off the FX thread: {@link ChatBrowsers#touch} waits for a start under way. */
    private void touchBrowser() {
        ChatBrowsers b = browsers.get();
        if (b != null) {
            run(loads, b::touch);
        }
    }

    // --- input ----------------------------------------------------------------------------------------------------

    /**
     * Whether a chord pressed in the page reaches the window rather than the page: the ADE's own commands, the
     * palette, region cycling and the permission answers. Every other key is the page's. Pure.
     */
    static boolean reachesWindow(String token, @Nullable String command) {
        if (command == null) {
            return false;
        }
        return command.startsWith("tool.ade")
                || command.startsWith("ade.")
                || command.equals("palette.show")
                || command.startsWith("window.other")
                || command.startsWith("agent.permission.");
    }

    private void wireInput() {
        page.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            page.requestFocus();
            mouse(e, BrowserTab.MouseAction.PRESSED);
        });
        page.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> mouse(e, BrowserTab.MouseAction.RELEASED));
        page.addEventHandler(MouseEvent.MOUSE_MOVED, e -> mouse(e, BrowserTab.MouseAction.MOVED));
        page.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> mouse(e, BrowserTab.MouseAction.MOVED));
        page.addEventHandler(ScrollEvent.SCROLL, this::wheel);
        page.addEventHandler(KeyEvent.KEY_PRESSED, this::keyPressed);
        page.addEventHandler(KeyEvent.KEY_RELEASED, this::keyReleased);
        page.addEventHandler(KeyEvent.KEY_TYPED, this::keyTyped);
        page.setInputMethodRequests(new InputMethodRequests() {
            @Override
            public Point2D getTextLocation(int offset) {
                Point2D at = page.localToScreen(0, page.getHeight());
                return at == null ? Point2D.ZERO : at;
            }

            @Override
            public int getLocationOffset(int x, int y) {
                return 0;
            }

            @Override
            public void cancelLatestCommittedText() {}

            @Override
            public String getSelectedText() {
                return "";
            }
        });
        page.setOnInputMethodTextChanged(this::inputMethod);
    }

    /** The page point under ({@code x}, {@code y}) of the page area, or null off the frame. */
    private @Nullable Point2D pagePoint(double x, double y) {
        double shownW = image.getLayoutBounds().getWidth();
        double shownH = image.getLayoutBounds().getHeight();
        if (image.getImage() == null || shownW <= 0 || shownH <= 0 || pageWidth <= 0 || pageHeight <= 0) {
            return null;
        }
        double px = Math.clamp(x / shownW, 0, 1) * pageWidth;
        double py = Math.clamp(y / shownH, 0, 1) * pageHeight;
        return new Point2D(px, py);
    }

    private static int modifiers(MouseEvent e) {
        return AdePreviewKeys.modifiers(e.isAltDown(), e.isControlDown(), e.isMetaDown(), e.isShiftDown());
    }

    private void mouse(MouseEvent e, BrowserTab.MouseAction action) {
        BrowserTab t = tab;
        Point2D at = pagePoint(e.getX(), e.getY());
        e.consume();
        if (t == null || at == null) {
            return;
        }
        BrowserTab.Button button = button(e.getButton());
        if (action == BrowserTab.MouseAction.PRESSED) {
            held |= button.bit;
        } else if (action == BrowserTab.MouseAction.RELEASED) {
            held &= ~button.bit;
        }
        BrowserTab.MouseEvent event = new BrowserTab.MouseEvent(
                action,
                at.getX(),
                at.getY(),
                action == BrowserTab.MouseAction.MOVED ? BrowserTab.Button.NONE : button,
                held,
                action == BrowserTab.MouseAction.MOVED ? 0 : Math.max(1, e.getClickCount()),
                modifiers(e));
        if (action == BrowserTab.MouseAction.MOVED) {
            if (agentDriving) {
                return;
            }
            if (move.getAndSet(event) == null) {
                run(calls, () -> {
                    BrowserTab.MouseEvent latest = move.getAndSet(null);
                    if (latest != null) {
                        send(t, () -> t.mouse(latest));
                    }
                });
            }
            return;
        }
        // A move not yet sent goes first: dropped, a fast drag's last moves never reached the page, which ended a
        // scrollbar's drag or a selection short of the release. Sent after, a press would land where it did not happen.
        BrowserTab.MouseEvent pending = move.getAndSet(null);
        if (pending != null) {
            input(t, () -> t.mouse(pending));
        }
        input(t, () -> t.mouse(event));
    }

    private static BrowserTab.Button button(MouseButton b) {
        return switch (b) {
            case PRIMARY -> BrowserTab.Button.LEFT;
            case SECONDARY -> BrowserTab.Button.RIGHT;
            case MIDDLE -> BrowserTab.Button.MIDDLE;
            default -> BrowserTab.Button.NONE;
        };
    }

    private void wheel(ScrollEvent e) {
        BrowserTab t = tab;
        Point2D at = pagePoint(e.getX(), e.getY());
        e.consume();
        if (t == null || at == null) {
            return;
        }
        double dx = -e.getDeltaX();
        double dy = -e.getDeltaY(); // JavaFX counts up as positive; the page, down
        int mods = AdePreviewKeys.modifiers(e.isAltDown(), e.isControlDown(), e.isMetaDown(), e.isShiftDown());
        input(t, () -> t.wheel(at.getX(), at.getY(), dx, dy, mods));
    }

    private static int modifiers(KeyEvent e) {
        return AdePreviewKeys.modifiers(e.isAltDown(), e.isControlDown(), e.isMetaDown(), e.isShiftDown());
    }

    private static boolean shortcut(KeyEvent e) {
        return Os.isMac() ? e.isMetaDown() && !e.isControlDown() : e.isControlDown() && !e.isMetaDown();
    }

    private void keyPressed(KeyEvent e) {
        e.consume(); // Tab, arrows and Enter are the page's, never focus traversal
        if (e.getCode() == KeyCode.ESCAPE && e.isShiftDown()) {
            address.requestFocus(); // the way out of the page (KBD-15)
            return;
        }
        BrowserTab t = tab;
        if (t == null) {
            return;
        }
        if (shortcut(e) && !e.isAltDown() && !e.isShiftDown()) {
            switch (e.getCode()) {
                case C -> {
                    copy(t, false);
                    return;
                }
                case X -> {
                    copy(t, true);
                    return;
                }
                case V -> {
                    paste(t);
                    return;
                }
                default -> {
                    // the page's own shortcut
                }
            }
        }
        BrowserTab.KeyEvent down = AdePreviewKeys.raw(e.getCode(), true, modifiers(e));
        if (down != null) {
            input(t, () -> t.key(down));
        }
    }

    private void keyReleased(KeyEvent e) {
        e.consume();
        BrowserTab t = tab;
        BrowserTab.KeyEvent up = AdePreviewKeys.raw(e.getCode(), false, modifiers(e));
        if (t != null && up != null) {
            input(t, () -> t.key(up));
        }
    }

    private void keyTyped(KeyEvent e) {
        e.consume();
        BrowserTab t = tab;
        if (t == null || e.isControlDown() || e.isMetaDown()) {
            return; // a shortcut went as a raw key
        }
        BrowserTab.KeyEvent typed = AdePreviewKeys.typed(e.getCharacter(), modifiers(e));
        if (typed != null) {
            input(t, () -> {
                t.key(typed);
                t.key(AdePreviewKeys.up(typed));
            });
        }
    }

    private void inputMethod(InputMethodEvent e) {
        BrowserTab t = tab;
        e.consume();
        if (t == null) {
            return;
        }
        String committed = e.getCommitted();
        StringBuilder composed = new StringBuilder();
        for (InputMethodTextRun run : e.getComposed()) {
            composed.append(run.getText());
        }
        String text = composed.toString();
        int caret = Math.clamp(e.getCaretPosition(), 0, text.length());
        input(t, () -> {
            if (!committed.isEmpty()) {
                t.insertText(committed);
            }
            t.compose(text, caret, caret);
        });
    }

    private void copy(BrowserTab t, boolean cut) {
        input(t, () -> {
            String text = t.selection();
            if (text.isEmpty()) {
                return;
            }
            fx.accept(() -> {
                ClipboardContent content = new ClipboardContent();
                content.putString(text);
                Clipboard.getSystemClipboard().setContent(content);
            });
            if (cut) {
                t.key(new BrowserTab.KeyEvent(true, "Backspace", "Backspace", 8, "", 0));
                t.key(new BrowserTab.KeyEvent(false, "Backspace", "Backspace", 8, "", 0));
            }
        });
    }

    private void paste(BrowserTab t) {
        String text = Clipboard.getSystemClipboard().getString();
        if (text != null && !text.isEmpty()) {
            input(t, () -> t.insertText(text));
        }
    }

    /** Runs {@code task} on {@code executor}; nothing once the pane was disposed and its executors shut down. */
    private static void run(ExecutorService executor, Runnable task) {
        try {
            executor.execute(task);
        } catch (RejectedExecutionException disposed) {
            LOG.log(Level.FINE, "The Preview pane was closed: a call to its page is dropped");
        }
    }

    /** A call to the tab, on {@link #calls}: a failure is logged, as input to a page that went is no loss. */
    private interface Call {
        void run() throws BrowserException;
    }

    /**
     * The user's input to the page, sent on {@link #calls}; dropped while the agent drives the page (read here, on the
     * FX thread, as the input happens, so an input from before Stop is never sent after it).
     */
    private void input(BrowserTab t, Call call) {
        if (agentDriving) {
            return;
        }
        run(calls, () -> send(t, call));
    }

    private void send(BrowserTab t, Call call) {
        if (t.closed()) {
            return;
        }
        try {
            call.run();
        } catch (BrowserException e) {
            LOG.log(Level.FINE, "Input to the preview's page failed", e);
        }
    }

    // --- empty states ---------------------------------------------------------------------------------------------

    private void showEmpty(Empty state) {
        emptyState = state;
        boolean none = state == Empty.NONE;
        empty.setVisible(!none);
        empty.setManaged(!none);
        page.setVisible(none);
        emptyActions.getChildren().clear();
        switch (state) {
            case NONE -> emptyText.setText("");
            case NO_CHAT -> emptyText.setText(tr("ade.previewPane.noChat"));
            case NO_PAGE -> emptyText.setText(tr("ade.previewPane.noPage"));
            case NO_BROWSER -> {
                emptyText.setText(tr("ade.previewPane.noBrowser"));
                if (!lastUrl.isEmpty()) {
                    Button system = new Button(tr("ade.previewPane.openInBrowser"));
                    String url = lastUrl;
                    system.setOnAction(e -> host.openUrl(url));
                    emptyActions.getChildren().add(system);
                }
            }
            case EXITED -> {
                emptyText.setText(tr("ade.previewPane.exited"));
                if (!lastUrl.isEmpty()) {
                    Button again = new Button(tr("ade.previewPane.openAgain"));
                    again.setOnAction(e -> open(lastUrl));
                    emptyActions.getChildren().add(again);
                }
            }
        }
        refreshButtons();
    }

    /** Lists the chat's running apps under the no-page state, each a button that opens it here. */
    private void offerRunningApps(long generation) {
        offered = generation;
        Path f = folder;
        if (f == null) {
            return;
        }
        AdeRunningApps.Ask ask = new AdeRunningApps.Ask(f, host.ideRuns(f), List.of());
        host.scans().execute(() -> {
            List<AdeRunningApps.App> apps;
            try {
                apps = AdeRunningApps.probe(host, ask);
            } catch (RuntimeException e) {
                LOG.log(Level.FINE, "The preview's look for running apps failed", e);
                return;
            }
            fx.accept(() -> {
                if (generation != chatGeneration || emptyState != Empty.NO_PAGE) {
                    return;
                }
                List<Button> buttons = new ArrayList<>();
                for (AdeRunningApps.App app : apps) {
                    for (int port : app.ports()) {
                        String url = AdeRunningSection.url(port);
                        Button b = new Button(tr("ade.previewPane.openApp", app.name(), "localhost:" + port));
                        b.getStyleClass().add("ade-preview-app");
                        b.setOnAction(e -> open(url));
                        buttons.add(b);
                    }
                }
                emptyActions.getChildren().setAll(buttons);
            });
        });
    }

    private void setStatus(String text) {
        status.setText(text);
        status.setVisible(!text.isEmpty());
        status.setManaged(!text.isEmpty());
    }

    private void refreshButtons() {
        boolean has = tab != null;
        back.setDisable(!has);
        forward.setDisable(!has);
        reload.setDisable(!has && lastUrl.isEmpty());
        external.setDisable(lastUrl.isEmpty());
        address.setDisable(chatId == null);
        size.setDisable(chatId == null);
    }

    @Override
    public void focus() {
        if (emptyState == Empty.NONE) {
            page.requestFocus();
        } else if (chatId != null) {
            address.requestFocus();
        } else {
            emptyText.requestFocus();
        }
    }

    @Override
    public ObservableBooleanValue busy() {
        return busy.getReadOnlyProperty();
    }

    /** The page's errors and failed requests, as the strip counts them: the stripe button's number (B4). */
    @Override
    public ObservableIntegerValue count() {
        return console.count();
    }

    @Override
    public void dispose() {
        bringBack();
        leaveChat();
        reloads.follow(null, null);
        disposed = true;
        Runnable stop = stopExit;
        stopExit = null;
        if (stop != null) {
            stop.run(); // the browser outlives the pane
        }
        Runnable deaf = stopDriving;
        stopDriving = null;
        if (deaf != null) {
            deaf.run();
        }
        console.dispose();
        windowChanged(null);
        calls.shutdown();
        decoder.shutdown();
        loads.shutdown();
    }

    // --- commands -------------------------------------------------------------------------------------------------

    /** Back, Forward, Reload and Open Address: each acts on the Preview pane when it shows. */
    static void register(CommandRegistry registry, Supplier<@Nullable AdePreviewPane> shown) {
        registry.register(Command.of(BACK, () -> on(shown, p -> p.go(-1))));
        registry.register(Command.of(FORWARD, () -> on(shown, p -> p.go(1))));
        registry.register(Command.of(RELOAD, () -> on(shown, AdePreviewPane::reloadPage)));
        registry.register(Command.of(SCHEME_LIGHT, () -> on(shown, p -> p.chooseScheme(Scheme.LIGHT))));
        registry.register(Command.of(SCHEME_DARK, () -> on(shown, p -> p.chooseScheme(Scheme.DARK))));
        registry.register(Command.of(SCHEME_SYSTEM, () -> on(shown, p -> p.chooseScheme(Scheme.SYSTEM))));
        registry.register(Command.of(CONSOLE, () -> on(shown, p -> p.console.toggle())));
        registry.register(Command.of(OPEN_EXTERNAL, () -> on(shown, AdePreviewPane::openExternally)));
        registry.register(Command.of(POP_OUT, () -> on(shown, AdePreviewPane::popOut)));
        registry.register(Command.of(AdePreviewConsole.COPY, () -> on(shown, p -> p.console.copySelected())));
        registry.register(Command.of(AdePreviewConsole.OPEN_SOURCE, () -> on(shown, p -> p.console.openSource())));
        registry.register(Command.of(
                ADDRESS,
                () -> on(shown, p -> {
                    p.address.requestFocus();
                    p.address.selectAll();
                })));
    }

    /** Opens the page shown, else the last one opened, in the user's own browser (W28); false with none. */
    boolean openExternally() {
        String url = lastUrl;
        if (url.isEmpty()) {
            return false;
        }
        host.openUrl(url);
        return true;
    }

    private static void on(Supplier<@Nullable AdePreviewPane> shown, Consumer<AdePreviewPane> action) {
        AdePreviewPane pane = shown.get();
        if (pane != null) {
            action.accept(pane);
        }
    }

    // --- for tests ------------------------------------------------------------------------------------------------

    Empty emptyState() {
        return emptyState;
    }

    Button externalButton() {
        return external;
    }

    String emptyText() {
        return emptyText.getText();
    }

    List<Button> emptyButtons() {
        return emptyActions.getChildren().stream()
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .toList();
    }

    String statusText() {
        return status.getText();
    }

    TextField address() {
        return address;
    }

    /** The size list (tests). */
    MenuButton sizeList() {
        return size;
    }

    /** Picks size {@code p}, as its row in the size list does (tests). */
    void choosePreset(Preset p) {
        setPreset(p);
    }

    /** The colour scheme the list shows for the shown chat's tab (tests). */
    Scheme scheme() {
        return scheme;
    }

    Pane page() {
        return page;
    }

    ImageView image() {
        return image;
    }

    boolean casting() {
        return casting;
    }

    boolean keepingAlive() {
        return keepAlive.getStatus() == Animation.Status.RUNNING;
    }

    @Nullable
    BrowserTab tab() {
        return tab;
    }

    AdePreviewFrames frames() {
        return frames;
    }

    /**
     * Runs {@code task} on the tab's calls thread, after every call queued before it: once it is done, a screencast's
     * stop has reached the tab, and no frame of it is counted any more.
     */
    Future<?> onCallsThread(Runnable task) {
        return calls.submit(task);
    }

    Button backButton() {
        return back;
    }

    /** Whether "the agent is using this page" shows (tests). */
    boolean drivingShown() {
        return driving.isVisible() && driving.isManaged();
    }

    Button takeOverButton() {
        return takeOver;
    }

    Button reloadButton() {
        return reload;
    }

    AdePreviewConsole console() {
        return console;
    }
}
