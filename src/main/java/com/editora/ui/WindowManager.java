package com.editora.ui;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.animation.PauseTransition;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Tab;
import javafx.scene.image.Image;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import com.editora.base.Os;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.config.ConfigManager;
import com.editora.config.Project;
import com.editora.config.ProjectManager;
import com.editora.config.ProjectSettings;
import com.editora.config.SessionScan;
import com.editora.config.Settings;
import com.editora.config.SettingsFileCheck;
import com.editora.config.SharedConfig;
import com.editora.config.WorkspaceState;
import com.editora.config.migration.ConfigLoadProblem;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.editor.highlight.GrammarRegistry;
import com.editora.git.GitService;
import com.editora.history.HistoryRevision;
import com.editora.i18n.Messages;
import com.editora.io.PathKeys;
import com.editora.maven.ArchetypeCatalog;
import com.editora.mcp.McpBridge;
import com.editora.perf.AfterFirstPaint;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.perf.Startup;
import com.editora.plugin.PluginDescriptor;
import com.editora.plugin.PluginManager;
import com.editora.plugin.RetiredPlugins;
import com.editora.process.BlockingTasks;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.project.TestRunTracker;
import com.editora.recovery.RecoveryService;
import com.editora.vfs.RemoteConnection;
import com.editora.vfs.RemoteFileSystems;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * Owns the set of top-level editor windows and the shared config behind them. In single-window terms
 * this replaces the per-window construction that used to live inline in {@code App.start}.
 *
 * <p>Multi-window behaviour is gated on the <em>Projects</em> feature: with projects disabled (the
 * default) the app opens exactly one global window, just like before. With projects enabled, each
 * project gets its own window — {@link #openOrFocus(Project)} focuses an already-open project window or
 * builds a new one — the no-project "global" session is itself a window, and the set of open windows is
 * restored on the next launch (persisted in {@code projects.json} as {@code openProjectIds}).
 */
public class WindowManager {

    /** The two paths requested by {@code editora --diff-ui LEFT RIGHT}. */
    public record DiffUiRequest(Path left, Path right) {
        public DiffUiRequest {
            Objects.requireNonNull(left, "left");
            Objects.requireNonNull(right, "right");
        }
    }

    private final SharedConfig shared;
    private final KeymapManager keymap; // shared, read-only across windows
    private final HostServices hostServices;
    /** Shared plugin manager: classes load once here; each window builds its own plugin instances/nodes. */
    private final PluginManager pluginManager;
    /** Settings sync for the whole process; see {@link SettingsSync}. */
    private final SettingsSync settingsSync;

    private final List<Holder> windows = new ArrayList<>();
    /** The JavaFX primary stage, reused for the first window built (then null — others get a new Stage). */
    private @Nullable Stage primaryStage;

    /** Set by {@code --single-window}: freezes the persisted open-window set this session (so quitting a
     *  one-window run never shrinks the saved multi-window layout). See {@link #reconcileOpenSet()}. */
    private boolean singleWindowSession;

    /**
     * Windows opened by an externally-delivered launch (a file-manager click routed here by
     * {@code ipc.SingleInstance}). They are live windows in every other respect, but are deliberately kept
     * out of the persisted restore set: before the single-instance handoff existed, such a launch was its own
     * {@code --single-window --no-session} process, which never touched the saved layout. Without this, every
     * file ever opened from the file manager would come back as a window on the next launch — and, since a
     * {@code --no-session} window never writes a session file, come back empty.
     */
    private final Set<String> transientWindows = new HashSet<>();

    /** Set by {@code --no-session}: open only the command line's files, skipping the saved session's.
     *  Session-only — the saved session is never rewritten from a {@code --no-session} run. */
    private boolean noSession;

    /**
     * Debounce for persisting the open-window restore set after a close. Each close calls {@code
     * playFromStart}, so a run of closes ending in the app quitting (an OS/Cmd-Q burst <em>or</em> the user
     * clicking each window's close button one after another) keeps resetting the timer; the last close
     * empties the live set and the JVM exits before it fires, so {@link #reconcileOpenSet()} never persists
     * a drained set and every window restores next launch. The delay must therefore comfortably exceed the
     * gap between successive manual window closes — 350 ms was shorter than a human's click-to-click cadence,
     * so closing two windows one at a time wrongly forgot the first. A genuine single close (the app keeps
     * running and the user works on past this delay) still persists the reduced set and forgets that window.
     */
    private final PauseTransition openSetReconcile = new PauseTransition(Duration.seconds(3));

    /**
     * Coalesces cross-window re-applies of a preference changed through one window's command (a palette
     * toggle, a key binding, a text zoom). The windows it reaches are not the one being used, so a short
     * delay is invisible there, and it turns a burst — a Ctrl+wheel zoom fires a save per pulse — into one
     * full re-apply per window instead of one per notch.
     */
    private final PauseTransition settingsRebroadcast = new PauseTransition(Duration.millis(200));
    /** True from a reported change until the windows it must reach have re-applied. */
    private boolean settingsChangePending;
    /**
     * The window that made the pending change; it applied the change itself and is skipped. Known only when
     * its own save carried the change with no other window's save waiting — see {@link #changerOf}.
     */
    private @Nullable ConfigManager settingsChangeOrigin;
    /** Set when the pending changes came from different (or unknown) windows: then none can be skipped. */
    private boolean settingsChangeFromSeveral;

    /** True while a refresh of the windows' recent-files menus / search dropdowns is queued for this pulse. */
    private boolean sharedHistoryBroadcastQueued;

    /** A live window: its project key ({@code ""} = the global session), its stage, controller and config. */
    private record Holder(String key, Stage stage, MainController controller, ConfigManager config) {}

    /** Crash recovery for every window of this process; does nothing on disk until a buffer is unsaved. */
    private final RecoveryService recovery;

    RecoveryService recovery() {
        return recovery;
    }

    public WindowManager(SharedConfig shared, KeymapManager keymap, HostServices hostServices) {
        this(shared, keymap, hostServices, null);
    }

    /**
     * As above, with the plugin manifests already discovered — by the launch's config-prefetch thread
     * ({@link #discoverPlugins}), so the directory listing and manifest reads are not done on the FX thread
     * here. {@code null} discovers inline, as a test fixture or a harness does.
     */
    public WindowManager(
            SharedConfig shared,
            KeymapManager keymap,
            HostServices hostServices,
            com.editora.plugin.@Nullable PluginManager discoveredPlugins) {
        this.shared = shared;
        warmBundledLater();
        RestartPending.captureStart(shared.getSettings()); // what this run uses of the restart-only settings
        this.keymap = keymap;
        this.hostServices = hostServices;
        this.recovery = new RecoveryService(shared.getConfigDir(), Platform::runLater);
        // Make the (single, shared) keymap available to plain text fields and consoles, so they can install
        // the configured caret/editing chords without threading it through their constructors (see
        // TextInputKeymap). Done here, by the keymap's owner, so every window this manager builds — including
        // the headless test fixture's — gets them, not only one launched through App.
        TextInputKeymap.setShared(keymap);
        // Discover plugins once (startup I/O + class loaders), unless the launch did so off-thread already.
        this.pluginManager = discoveredPlugins != null ? discoveredPlugins : discoverPlugins(shared);
        openSetReconcile.setOnFinished(e -> reconcileOpenSet());
        // Surface durable config-write failures (full disk, read-only ~/.editora) instead of silently
        // swallowing them — a setting/session change would otherwise vanish next launch with no sign (#418).
        shared.setOnWriteError((file, err) -> Platform.runLater(() -> notifyConfigWriteError(file)));
        // An uncaught exception goes to the Debug Log; say so in the window the user is in, or the action
        // they took just silently does nothing. Through a weak reference: the echo is held by a static, and a
        // strong one would keep this manager, and with it every window it has closed, reachable for good.
        WeakReference<WindowManager> self = new WeakReference<>(this);
        DebugLog.setUncaughtEcho(message -> {
            WindowManager manager = self.get();
            if (manager != null) {
                manager.announceUncaughtError(message);
            }
        });
        // The OS's light or dark setting and Windows' high-contrast mode (ICON-16, ACC-09): a theme they decide is
        // applied again when they change. Weak for the same reason; the last manager made holds the hook.
        SystemTheme.onChange((before, after) -> {
            WindowManager manager = self.get();
            if (manager != null) {
                manager.systemAppearanceChanged(before, after);
            }
        });
        // A second Editora process on this config dir (a launch that was not forwarded to the running editor)
        // works from its own in-memory copy of settings, notes, bookmarks, breakpoints, projects and recents.
        // Say so once, after the first window exists, instead of letting one editor silently undo the other.
        if (!shared.isPrimaryInstance()) {
            Platform.runLater(this::warnSecondaryInstance);
        }
        // Preferences are one object shared by every window, but each window applies them to its own buffers
        // and services. A save that carries a change no other window has applied yet re-applies it there.
        shared.setOnSettingsChanged(this::onSharedSettingsChanged);
        // Who made a change is told at the save, on the FX thread; whether there was one is found on the config
        // writer's thread after it (PERF-01, Pauta 6.2.0), and handed back here.
        shared.setSettingsChanger(this::changerOf);
        // A write of dictionary.txt that kept another process's words brings them into the shared set.
        shared.setOnUserDictionaryChanged(this::broadcastUserDictionaryChanged);
        shared.setOnStoreChanged(this::onSharedStoreChanged);
        settingsRebroadcast.setOnFinished(e -> flushPendingSettingsBroadcast());
        // The recent-files and search-history lists are single shared instances; a change made through any
        // window refreshes what every window shows. Registered once here (not per window) so a closed window
        // is never kept alive by — or called back from — a list that outlives it.
        shared.recentFiles().getList().addListener((ListChangeListener<Path>) c -> scheduleSharedHistoryBroadcast());
        shared.searchHistory().getList().addListener((ListChangeListener<String>)
                c -> scheduleSharedHistoryBroadcast());
        // The project list is one shared index too: a project added, removed or renamed in one window, or from the
        // ADE's sidebar, shows in every IDE window's project menu at once (docs/ade-projects.md, section 4). Weak, as
        // the hooks above: the index outlives a manager a test made.
        this.unlistenProjects = shared.projects().addListener(() -> {
            WindowManager manager = self.get();
            if (manager != null) {
                manager.projectListChanged();
            }
        });
        this.settingsSync = new SettingsSync(shared, this);
        HeadlessLspSetup headlessLsp = new HeadlessLspSetup(shared);
        WindowlessWriters writers = new WindowlessWriters(shared, this);
        // A folder's debugger leases its own set while a session lives: the registry is read when one starts.
        WindowlessDebugSetup debuggers = new WindowlessDebugSetup(
                shared, this::projectServices, change -> broadcastMarksChanged(null, change), this::listenMarks);
        this.projectServices = new ProjectServicesRegistry(
                root -> new ProjectServices(
                        root,
                        GitService::new,
                        headlessLsp,
                        writers,
                        folder -> new TestRunTracker(folder, TestRunTracker.buildService(), shared::getSettings),
                        debuggers),
                ProjectServicesRegistry.defaultScheduler());
    }

    SettingsSync settingsSync() {
        return settingsSync;
    }

    /**
     * The services of each project folder, shared by the window on it and the ADE's agent sessions there (ADE
     * M2). Building it costs nothing: a set is built on the first lease.
     */
    private final ProjectServicesRegistry projectServices;

    /** The build tools' runs of every IDE window, for the objectives that work in their folders (C4). */
    private final com.editora.project.ObservedRuns observedRuns = new com.editora.project.ObservedRuns();

    com.editora.project.ObservedRuns observedRuns() {
        return observedRuns;
    }

    /** The app's {@link ProjectServicesRegistry}. */
    public ProjectServicesRegistry projectServices() {
        return projectServices;
    }

    /**
     * The bridge an agent session working in {@code home}'s folder talks to (ADE M2 §2a): calls go to the window that
     * shows the file, else to the deepest folder, the session's own taking part; the rest go to {@code home}. It never
     * opens a window.
     */
    public McpBridge sessionBridge(WindowlessMcpBridge home) {
        return new McpWindowRouter(new McpWindowRouter.SessionWindows(home, this, shared.getConfigDir()));
    }

    /** The windowless bridge of each live folder set the MCP server answers from (ADE M2 §2a), by set. */
    private final Map<ProjectServices, WindowlessMcpBridge> windowlessBridges = new IdentityHashMap<>();

    /**
     * The windowless bridge of {@code services}, made once per set: what an external MCP client's call about a folder
     * an agent session works in (and no window has) is answered from. A closed set's bridge is closed and dropped.
     */
    WindowlessMcpBridge windowlessBridge(ProjectServices services) {
        List<WindowlessMcpBridge> gone = new ArrayList<>();
        WindowlessMcpBridge bridge;
        synchronized (windowlessBridges) {
            windowlessBridges.entrySet().removeIf(e -> {
                if (e.getKey().isClosed()) {
                    gone.add(e.getValue());
                    return true;
                }
                return false;
            });
            bridge = windowlessBridges.computeIfAbsent(services, this::windowlessBridgeOf);
        }
        gone.forEach(WindowlessMcpBridge::close);
        return bridge;
    }

    /** A new windowless bridge on {@code set}, whose debug calls go to an IDE window open on its folder (§2d). */
    WindowlessMcpBridge windowlessBridgeOf(ProjectServices set) {
        Path root = set.root();
        WindowlessMcpBridge made =
                new WindowlessMcpBridge(set, shared, shared::getSettings, () -> windowBridgeOn(root));
        made.setApps(appCalls);
        return made;
    }

    /** The running apps of any folder, for the agents' {@code apply_changes} (docs/ade-apply-changes.md). */
    final AdeAppCalls appCalls = new AdeAppCalls(this::appServices);

    /** What knows the apps while no ADE window is open: the IDE windows' runs only. Made on first use. */
    private @Nullable AdePaneServices windowRuns;

    /** The open ADE window's services, which know the runs it started too, else {@link #windowRuns}. FX thread. */
    private AdePaneServices appServices() {
        AdeWindows a = adeWindows;
        AdePaneServices ade = a == null ? null : a.paneServices();
        if (ade != null) {
            return ade;
        }
        AdePaneServices own = windowRuns;
        if (own == null) {
            own = new AdePaneServices(this, shared, java.util.Set::of, () -> null);
            windowRuns = own;
        }
        return own;
    }

    /** The bridge of the IDE window whose project is {@code folder}, or null when none is open on it. Any thread. */
    com.editora.mcp.@Nullable McpBridge windowBridgeOn(Path folder) {
        return WindowMcpBridge.mcpOnFx(() -> {
            MainController c = ideControllerOn(folder);
            return c == null ? null : c.mcpBridge;
        });
    }

    /**
     * Lists the plugins directory and reads every manifest (startup I/O + class loaders): the session's launch
     * set. The consent factors the master gate and {@code --disable-plugins}, so no untrusted code loads unless
     * plugins are enabled, and a plugin loads only with the capabilities the user enabled it with; the Settings
     * page still lists all of them. Then the store is brought in line with what is on disk ({@link
     * com.editora.config.PluginStore#reconcile}), unless the folder could not be listed. Safe off the FX thread: the launch runs it on the
     * config-prefetch thread, before any window exists.
     */
    public static PluginManager discoverPlugins(SharedConfig shared) {
        retirePlugins(shared);
        var manager = new PluginManager(
                shared.getPluginsDir(),
                (id, digest) -> shared.getSettings().isPluginSupport()
                        && !PluginManager.disabledForSession()
                        && shared.getPluginStore().allows(id, digest));
        manager.discover();
        if (manager.lastScanFailed()) {
            return manager; // an unreadable plugins folder lists nothing: forgetting every consent for it is wrong
        }
        Map<String, String> present = new HashMap<>();
        for (PluginDescriptor d : manager.descriptors()) {
            present.put(d.id(), d.loadError() == null ? d.digest() : null);
        }
        if (shared.getPluginStore().reconcile(present)) {
            shared.savePlugins();
        }
        installPluginLanguages(manager);
        return manager;
    }

    /**
     * Installs the languages and language servers {@code manager}'s enabled plugins bring, beside the user's own
     * ({@link UserLanguageFiles#installPlugins}), before the first window resolves a file's language. Off the FX thread
     * at launch. A plugin's problems are logged here and shown on its Settings row and in each window's Message Log.
     */
    static void installPluginLanguages(PluginManager manager) {
        try {
            UserLanguageFiles.installPlugins(UserLanguageFiles.readPlugins(manager));
            UserLanguageFiles.allPluginProblems()
                    .forEach((id, problems) -> Logger.getLogger(WindowManager.class.getName())
                            .warning("Plugin " + id + "'s languages: " + String.join("; ", problems)));
        } catch (RuntimeException e) {
            Logger.getLogger(WindowManager.class.getName())
                    .log(Level.WARNING, "Could not install the plugins' languages", e);
        }
    }

    /**
     * A plugin was enabled, disabled, installed, updated or removed: reads again what the enabled plugins bring (off
     * the FX thread), installs it, and, when that changed anything, has every window take its files' languages again
     * and start or stop the servers that came or went ({@link MainController#userLanguagesChanged}). {@code status}
     * gets the line naming a plugin whose languages have problems.
     */
    public void pluginLanguagesMayHaveChanged(Consumer<String> status) {
        PluginManager manager = pluginManager;
        if (manager == null) {
            return;
        }
        OffFx.then(
                "plugin-languages",
                () -> UserLanguageFiles.installPlugins(UserLanguageFiles.readPlugins(manager)),
                answer -> {
                    if (!Boolean.TRUE.equals(answer.value())) {
                        return; // nothing changed (or it could not be read: the languages stay as they were)
                    }
                    for (Holder h : new ArrayList<>(windows)) {
                        h.controller().userLanguagesChanged();
                        h.controller().settingsWindow().syncPluginsCheck(); // a row's problems follow
                    }
                    List<String> said = new ArrayList<>();
                    for (PluginDescriptor d : manager.descriptors()) {
                        List<String> problems = UserLanguageFiles.pluginProblems(d.id());
                        if (!problems.isEmpty()) {
                            said.add(Messages.tr(
                                    "status.plugins.languageProblems", d.displayName(), String.join("; ", problems)));
                        }
                    }
                    if (!said.isEmpty()) {
                        status.accept(String.join(" ", said));
                    }
                });
    }

    /**
     * Removes plugins whose feature is now built in ({@link com.editora.plugin.RetiredPlugins}), carrying over
     * what the built-in feature can use: the GnuPG plugin's gpg path and last recipient become the encrypted
     * files settings, unless those are already set.
     */
    static void retirePlugins(SharedConfig shared) {
        Settings settings = shared.getSettings();
        boolean[] settingsChanged = {false};
        List<String> removed = RetiredPlugins.retire(shared.getPluginsDir(), carried -> {
            if (settings.getEncryptionGpgPath().isEmpty() && !carried.gpgPath().isEmpty()) {
                settings.setEncryptionGpgPath(carried.gpgPath());
                settingsChanged[0] = true;
            }
            if (!carried.recipient().isEmpty()
                    && !settings.getEncryptionRecentRecipients().contains(carried.recipient())) {
                settings.rememberEncryptionRecipients(List.of(carried.recipient()));
                settingsChanged[0] = true;
            }
        });
        if (removed.isEmpty()) {
            return;
        }
        shared.getPluginStore().enabled.remove(RetiredPlugins.GPG_TOOLS);
        shared.savePlugins();
        if (settingsChanged[0]) {
            shared.saveSettings();
        }
    }

    /**
     * The session file of the window {@link #launch} will build first and focus — the same choice
     * {@code launch} makes ({@link WindowKeys#restoreKeys}, {@link WindowKeys#primaryKey}) — so the launch's
     * prefetch thread can read it ahead of time. {@code null} when that window is the default no-project one
     * (its session is the bootstrap config's), when a {@code --project} folder is not a project yet (its
     * session file does not exist), or for a {@code --single-window} launch.
     */
    public static @Nullable Path primaryWindowStateFile(
            SharedConfig shared, @Nullable String projectArg, boolean singleWindow) {
        String primary = primaryWindowKey(shared, projectArg, singleWindow);
        if (primary == null || primary.isEmpty()) {
            return null;
        }
        if (WindowKeys.isUntitled(primary)) {
            return shared.getConfigDir().resolve("windows").resolve(WindowKeys.untitledSessionFileName(primary));
        }
        Project p = primaryWindowProject(shared, projectArg, singleWindow);
        return p == null ? null : shared.projects().stateFile(p);
    }

    /** The project of the window {@link #primaryWindowStateFile} names, or {@code null} when it has none. */
    public static @Nullable Project primaryWindowProject(
            SharedConfig shared, @Nullable String projectArg, boolean singleWindow) {
        String primary = primaryWindowKey(shared, projectArg, singleWindow);
        if (primary == null || primary.isEmpty() || WindowKeys.isUntitled(primary)) {
            return null;
        }
        for (Project p : shared.projects().list()) {
            if (p.id().equals(primary)) {
                return p;
            }
        }
        return null;
    }

    /** The key of the window {@link #launch} builds first; {@code null} when it cannot be told ahead. */
    private static @Nullable String primaryWindowKey(
            SharedConfig shared, @Nullable String projectArg, boolean singleWindow) {
        if (singleWindow) {
            return null;
        }
        boolean projectsOn = shared.getSettings().isProjectSupport();
        ProjectManager pm = shared.projects();
        String cliId = null;
        if (projectsOn && projectArg != null) {
            Project cli = pm.find(Path.of(projectArg).toAbsolutePath().normalize());
            if (cli == null) {
                return null; // launch creates it; a new project has no session file to read
            }
            cliId = cli.id();
        }
        LinkedHashSet<String> toOpen = WindowKeys.restoreKeys(pm.openProjectIds(), projectsOn, cliId);
        return WindowKeys.primaryKey(
                cliId, toOpen, pm.active() == null ? null : pm.active().id());
    }

    // --- what settings sync needs of the windows ---

    boolean anyWindowFocused() {
        for (Holder h : windows) {
            if (h.stage() != null && h.stage().isFocused()) {
                return true;
            }
        }
        return false;
    }

    /** Shows or hides the failing-sync marker in every window's status bar. */
    void showSyncProblem(boolean problem) {
        for (Holder h : new ArrayList<>(windows)) {
            h.controller().statusBar().setSyncProblem(problem);
        }
    }

    /** A line about a sync in the window the user is in. */
    void syncStatus(String message, boolean error) {
        Holder h = focusedHolder();
        if (h == null) {
            return;
        }
        if (error) {
            h.controller().setError(message);
        } else {
            h.controller().setStatus(message);
        }
    }

    /** The background-activity indicator of the window the user is in; null when no window is open. */
    BackgroundTasks.@Nullable Handle startSyncTask(String label) {
        Holder h = focusedHolder();
        return h == null ? null : h.controller().backgroundTasks().start(label);
    }

    /** A sync wrote snippet or template files: an open Settings window re-reads those pages. */
    void refreshFileBackedSettings() {
        for (Holder h : new ArrayList<>(windows)) {
            h.controller().settingsWindow().syncFileBackedEditors();
        }
    }

    /** One-time notice, in the focused window, that another Editora process shares this configuration. Shown
     *  as an error so it stays flagged in the message log after routine startup messages replace the echo. */
    private void warnSecondaryInstance() {
        Logger.getLogger(WindowManager.class.getName())
                .warning("Another Editora instance is already using " + shared.getConfigDir());
        Holder h = focusedHolder();
        if (h != null && h.controller() != null) {
            h.controller().setError(Messages.tr("status.config.secondaryInstance"));
        }
    }

    /** Whether this session already said that JavaFX is drawing on the CPU (said once, in the first window). */
    private boolean softwareRenderingReported;

    /**
     * Says, once per session, that JavaFX fell back to software rendering ({@link RenderPipeline}): everything then
     * draws on the CPU and menus, scrolling and typing lag with no other sign of why. A warning, so it stays in the
     * message log; the Doctor's Graphics Rendering row says what to do about it.
     */
    private void reportSoftwareRendering(MainController controller) {
        if (softwareRenderingReported || !RenderPipeline.softwareFallback()) {
            return;
        }
        softwareRenderingReported = true;
        Logger.getLogger(WindowManager.class.getName())
                .warning("JavaFX fell back to software rendering (prism.order=" + System.getProperty("prism.order")
                        + "); run with -Dprism.verbose=true to see why");
        // Deferred past startup's own status messages, so the warning is the line left showing.
        Platform.runLater(() ->
                controller.statusBar().setMessage(Messages.tr("status.renderingSoftware"), MessageLog.Severity.WARN));
    }

    /**
     * Shows, once, what the shared config could not read as written when it loaded: values that were reset,
     * files that fell back to defaults, and files that will not be saved this session. Reported as errors so
     * they stay flagged in the message log after routine startup messages replace the status line.
     */
    private void reportConfigLoadProblems(MainController controller) {
        List<ConfigLoadProblem> problems = shared.takeLoadProblems();
        if (problems.isEmpty() && unshownWriteErrors.isEmpty()) {
            return;
        }
        // Deferred past startup's own status messages, so the report is the line left showing.
        Platform.runLater(() -> {
            for (ConfigLoadProblem problem : problems) {
                controller.setError(ConfigLoadMessages.describe(problem, shared.isWriteProtected(problem.file())));
            }
            List<Path> failed = new ArrayList<>(unshownWriteErrors);
            unshownWriteErrors.clear();
            for (Path file : failed) {
                controller.setError(Messages.tr(
                        "status.config.saveFailed", file.getFileName().toString()));
            }
        });
    }

    /**
     * Config files whose write failed before any window existed to say so (FX thread only). A read-only or
     * full config folder fails its first write while the config is still loading; the first window reports
     * these with the load problems.
     */
    private final Set<Path> unshownWriteErrors = new LinkedHashSet<>();

    /** Shows an uncaught exception's echo message in the focused window's status bar, as an error. */
    private void announceUncaughtError(String message) {
        Holder h = focusedHolder();
        if (h != null && h.controller() != null) {
            h.controller().setError(message);
        }
    }

    /** Shows a config-write failure in the focused window's status bar (best-effort; logged regardless). */
    private void notifyConfigWriteError(Path file) {
        Holder h = focusedHolder();
        if (h != null && h.controller() != null) {
            // A lost config write is exactly the failure that used to vanish: it happens in the background,
            // and the next routine status message replaced it a moment later (#418, #770).
            h.controller()
                    .setError(Messages.tr(
                            "status.config.saveFailed", file.getFileName().toString()));
        } else {
            unshownWriteErrors.add(file); // no window yet: the first one reports it
        }
    }

    /**
     * The abbreviations or the saved SFTP sites changed: every open Settings window re-reads them now. Each
     * edits them as a whole list, so one left showing the old list would write it back over the change.
     */
    private void onSharedStoreChanged() {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(this::onSharedStoreChanged);
            return;
        }
        for (Holder h : new ArrayList<>(windows)) {
            h.controller().settingsWindow().syncStoreBackedEditors();
            h.controller().remoteExecSettingsMayHaveChanged(); // a host's agreement or tools live in that store
        }
        settingsSync.markDirty();
    }

    /** The shared plugin manager (also read by the Settings → Plugins page to list installed plugins). */
    public PluginManager pluginManager() {
        return pluginManager;
    }

    private ProjectManager projects() {
        return shared.projects();
    }

    /** Stops hearing the project list: {@link #dispose}. */
    private final Runnable unlistenProjects;

    /**
     * Lets go of what this manager listens to in the shared config, which outlives it: the project list's listener
     * (#2255 review, P4), as the ADE's sidebar lets go of its own. At the app's stop.
     */
    public void dispose() {
        launchWaits.releaseAll(); // before the process ends: a terminal still waiting gets its answer
        unlistenProjects.run();
        WindowMcpSupport.stopUnowned(shared.getSettings(), true); // the ADE's MCP server ends with the app
    }

    /** The shared project list changed: every IDE window's project menu lists it again. FX thread (posted if not). */
    private void projectListChanged() {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(this::projectListChanged);
            return;
        }
        for (MainController mc : liveControllers()) {
            mc.refreshProjectPanelList();
        }
    }

    // --- startup ---

    /**
     * Opens the initial window(s) at launch. With projects disabled, opens one global window (carrying any
     * CLI targets). With projects enabled, restores every window that was open at last quit (plus a CLI
     * {@code --project}), routing the CLI targets to the primary window.
     */
    public void launch(
            Stage primaryStage,
            @Nullable String projectArg,
            List<MainController.OpenTarget> targets,
            boolean zen,
            boolean expert,
            @Nullable String newFile,
            boolean simple,
            @Nullable String singleWindow,
            boolean noSession) {
        this.primaryStage = primaryStage; // reused for the first window built
        this.noSession = noSession;
        // --single-window[=name]: open exactly one window (the named project, else the no-project window)
        // instead of restoring the whole saved set. Session-only — we don't touch the persisted open set.
        if (singleWindow != null) {
            launchSingleWindow(singleWindow, targets, zen, expert, newFile, simple);
            return;
        }
        Settings settings = shared.getSettings();
        boolean projectsOn = settings.isProjectSupport();
        ProjectManager pm = projects();
        Project cli = null;
        if (projectsOn && projectArg != null) {
            Path root = Path.of(projectArg).toAbsolutePath().normalize();
            String name = root.getFileName() == null
                    ? root.toString()
                    : root.getFileName().toString();
            cli = pm.createOrGet(name, root);
            shared.saveProjectsQueued(); // off the FX thread: the first frame is still to come
        }
        String cliId = cli == null ? null : cli.id();
        // The no-project windows (global "" + untitled "New Window"s) always restore; project windows only
        // when Projects are enabled. The restore set + primary-window choice are the pure, unit-tested
        // WindowKeys helpers (a quit-vs-close drain bug once lived in this logic).
        LinkedHashSet<String> toOpen = WindowKeys.restoreKeys(pm.openProjectIds(), projectsOn, cliId);
        String primary = WindowKeys.primaryKey(
                cliId, toOpen, pm.active() == null ? null : pm.active().id());

        // The window the user will be looking at is built first and alone: every window used to be built
        // in this one FX turn, so with several restored the first frame waited for all of them. The rest
        // follow one per painted frame (see buildNextRestoredWindow).
        List<String> order = new ArrayList<>(toOpen);
        if (order.remove(primary)) {
            order.add(0, primary);
        }
        for (String key : order) {
            boolean untitled = WindowKeys.isUntitled(key);
            Project project = (key.isEmpty() || untitled) ? null : findProject(key);
            if (!key.isEmpty() && !untitled && project == null) {
                continue; // a stale id (project deleted out from under the open set)
            }
            Path stateFile = untitled ? untitledStateFile(key) : (project == null ? null : pm.stateFile(project));
            pendingRestore.add(new PendingWindow(key, project, stateFile));
        }
        restoreFocusKey = primary;
        // The command line's targets and chrome flags go to the primary window, whenever it is built.
        primaryArgs = new PrimaryArgs(primary, targets, zen, expert, newFile, simple);
        // Until one window is on screen: normally just the primary, the next one if it failed to build. A window
        // whose session the launch did not read is not built here: it is read off the FX thread first and built
        // when it lands, by buildNextRestoredWindow (PERF-01, Pauta 6.2.0).
        while (windows.isEmpty() && !pendingRestore.isEmpty() && sessionReady(pendingRestore.peek())) {
            buildRestoredWindow(pendingRestore.poll());
        }
        // The windows still to come have their sessions read now, off the FX thread, while the first one paints.
        pendingRestore.forEach(this::readAhead);
        shared.saveProjectsQueued(); // the open set + active project; written on the config writer, not here
        // Against the whole restore set, and now rather than when the last window exists: a window the user
        // opens while the rest are still being built has a session file this set does not know about.
        gcOrphanWindowSessions(toOpen);
        if (pendingRestore.isEmpty()) {
            finishRestore();
        } else {
            focusKey(primary);
            restoreScheduler.accept(this::buildNextRestoredWindow);
        }
    }

    /** What the command line asked of the launch's primary window: given to it whenever it is built. */
    private record PrimaryArgs(
            String key,
            List<MainController.OpenTarget> targets,
            boolean zen,
            boolean expert,
            @Nullable String newFile,
            boolean simple) {}

    /** The launch's primary window's command-line asks, until that window is built. */
    private @Nullable PrimaryArgs primaryArgs;

    /** Builds a pending restored window, with the command line's asks when it is the launch's primary. */
    private void buildRestoredWindow(PendingWindow w) {
        PrimaryArgs args = primaryArgs;
        if (args != null && args.key().equals(w.key())) {
            primaryArgs = null;
            buildRestoredWindow(w, args.targets(), args.zen(), args.expert(), args.newFile(), args.simple());
        } else {
            buildRestoredWindow(w, List.of(), false, false, null, false);
        }
    }

    /**
     * Whether {@code w}'s session is in memory, so the window can be built without reading on the FX thread: the
     * launch's bootstrap read it, or {@link #readAhead} has. Starts that read when nothing has.
     */
    private boolean sessionReady(PendingWindow w) {
        Path stateFile = w.stateFile();
        if (stateFile == null ? bootstrapConfig != null : bootstrapMatches(stateFile)) {
            return true;
        }
        Path file = sessionFileOf(w);
        CompletableFuture<ConfigManager> read = readsAhead.get(file);
        if (read == null) {
            readAhead(w);
            read = readsAhead.get(file);
        }
        return read != null && read.isDone();
    }

    /** Whether the prefetched project-window session was read from {@code stateFile}. */
    private boolean bootstrapMatches(Path stateFile) {
        ConfigManager boot = bootstrapProjectConfig;
        return boot != null && boot.getWorkspaceStateFile().equals(stateFile);
    }

    /** The session file a pending window's session is read from: its own, or the default window's. */
    private Path sessionFileOf(PendingWindow w) {
        Path stateFile = w.stateFile();
        return stateFile != null ? stateFile : new ConfigManager(shared).getWorkspaceStateFile();
    }

    /**
     * The launch's bootstrap config: it already read {@code workspace-state.json} (off the FX thread, while
     * the toolkit started), so the default window built during this launch adopts it instead of parsing the
     * same file again on the FX thread. Only for the launch itself — a default window opened later must read
     * what is on disk then.
     */
    private @Nullable ConfigManager bootstrapConfig;

    /**
     * Likewise for the project (or untitled) window the launch focuses first: its session, read by the
     * prefetch thread against the file {@link #primaryWindowStateFile} named. Adopted only by the window
     * built for exactly that file.
     */
    private @Nullable ConfigManager bootstrapProjectConfig;

    /** Offers {@code bootstrap} to the default window of the launch that follows. */
    public void adoptBootstrapConfig(ConfigManager bootstrap) {
        adoptBootstrapConfig(bootstrap, null);
    }

    /** As above, plus the prefetched session of the first project window ({@code null}: none was read). */
    public void adoptBootstrapConfig(ConfigManager bootstrap, @Nullable ConfigManager projectWindow) {
        if (bootstrap != null && bootstrap.shared() == shared) {
            bootstrapConfig = bootstrap;
        }
        if (projectWindow != null && projectWindow.shared() == shared) {
            bootstrapProjectConfig = projectWindow;
        }
    }

    private @Nullable ConfigManager takeBootstrapConfig() {
        ConfigManager boot = bootstrapConfig;
        bootstrapConfig = null;
        return boot;
    }

    /** The prefetched project-window config when it was read from {@code stateFile}, else {@code null}. */
    private @Nullable ConfigManager takeBootstrapProjectConfig(Path stateFile) {
        ConfigManager boot = bootstrapProjectConfig;
        bootstrapProjectConfig = null;
        return boot != null && boot.getWorkspaceStateFile().equals(stateFile) ? boot : null;
    }

    /** A restored window waiting for its turn to be built; see {@link #launch}. */
    private record PendingWindow(
            String key, @Nullable Project project, @Nullable Path stateFile) {}

    /** Restored windows not built yet, in build order. Their saved sessions are untouched until they are. */
    private final ArrayDeque<PendingWindow> pendingRestore = new ArrayDeque<>();

    /** External launches that arrived while windows were still pending; run once every window exists. */
    private final List<Runnable> deferredExternalLaunches = new ArrayList<>();

    /** The window that ends up focused once the restore completes. */
    private @Nullable String restoreFocusKey;

    /** Set while a quit is asking its questions, so no window is built underneath the prompts. */
    private boolean restorePaused;

    /** How the next pending window's build is scheduled (a seam: tests step the queue by hand). */
    Consumer<Runnable> restoreScheduler = WindowSessionCoordinator::afterNextPaint;

    /**
     * The longest the probes a launch holds back ({@link com.editora.perf.AfterFirstPaint}) wait after the
     * first window is shown, when no content paint lets them go sooner.
     */
    static final Duration FIRST_PAINT_FALLBACK = Duration.millis(1500);

    /** True while restored windows are still waiting to be built. */
    boolean restorePending() {
        return !pendingRestore.isEmpty();
    }

    private void buildRestoredWindow(
            PendingWindow w,
            List<MainController.OpenTarget> targets,
            boolean zen,
            boolean expert,
            @Nullable String newFile,
            boolean simple) {
        try {
            buildWindow(w.key(), w.project(), w.stateFile(), targets, zen, expert, newFile, simple);
            projects().markOpen(w.key());
        } catch (RuntimeException | Error t) {
            // One window failing to build (corrupt session, etc.) must NOT abort restoring the rest —
            // launch runs in App.start with no catch, so an uncaught throw here would silently leave only
            // the windows built before it. Log and continue with the remaining windows.
            Logger.getLogger(WindowManager.class.getName())
                    .log(Level.WARNING, "Failed to build window for key '" + w.key() + "'", t);
        }
    }

    /**
     * Builds one pending restored window, then yields to the event loop until a frame has painted before the
     * next. Showing a window gives it the focus, so focus is handed back each time — to the window the user
     * has focused meanwhile, else to the one the restore is meant to end on.
     */
    private void buildNextRestoredWindow() {
        if (restorePaused || pendingRestore.isEmpty()) {
            return; // a cancelled quit reschedules; an emptied queue was finished by whoever emptied it
        }
        PendingWindow first = pendingRestore.peek();
        CompletableFuture<ConfigManager> read = sessionReady(first) ? null : readsAhead.get(sessionFileOf(first));
        if (read != null && !read.isDone()) {
            // Its session is still being read: carry on when it lands, rather than wait for it here.
            read.handle((config, error) -> null)
                    .thenRunAsync(() -> restoreScheduler.accept(this::buildNextRestoredWindow), Platform::runLater);
            return;
        }
        PendingWindow next = pendingRestore.poll();
        if (findHolder(next.key()) != null) {
            readsAhead.remove(sessionFileOf(next)); // opened by hand meanwhile: that window read its own
        }
        if (findHolder(next.key()) == null) { // else opened by hand while it was waiting
            Holder focused = actuallyFocusedHolder();
            buildRestoredWindow(next);
            Holder back = focused != null ? focused : findHolder(restoreFocusKey);
            if (back != null) {
                focus(back.stage());
            }
        }
        if (pendingRestore.isEmpty()) {
            finishRestore();
        } else {
            restoreScheduler.accept(this::buildNextRestoredWindow);
        }
    }

    /**
     * The sessions of the restored windows not built yet, being read (or read) off the FX thread by
     * {@link #readAhead}, by session file. {@link #buildWindow} takes a window's from here.
     */
    private final Map<Path, CompletableFuture<ConfigManager>> readsAhead = new HashMap<>();

    /**
     * Starts reading {@code w}'s session, and its project's settings, on a thread of their own: what
     * {@link #buildWindow} would otherwise read on the FX thread when the window's turn comes.
     */
    private void readAhead(PendingWindow w) {
        Path stateFile = w.stateFile();
        if (stateFile == null ? bootstrapConfig != null : bootstrapMatches(stateFile)) {
            return; // the launch's prefetch read it
        }
        Path file = sessionFileOf(w);
        if (readsAhead.containsKey(file)) {
            return;
        }
        Path root = w.project() == null ? null : w.project().rootPath();
        readsAhead.put(
                file,
                CompletableFuture.supplyAsync(
                        () -> readWindowConfigReporting(shared, file, root, w.key()),
                        BlockingTasks.named("window-session-read")));
    }

    /** {@link com.editora.perf.BlockingSites} name of a window's session read, off the FX thread. */
    static final String SESSION_READ_SITE = "WindowManager.sessionRead";

    /** {@link com.editora.perf.BlockingSites} name of a window's session read the way that reports what is wrong. */
    static final String REPORTING_READ_SITE = "WindowManager.fallbackSessionRead";

    /**
     * {@link #readWindowConfig}, and when that throws (rare), the session read the way a window built in place read
     * it, which reports what is wrong: off the FX thread either way. Blocking.
     */
    static ConfigManager readWindowConfigReporting(
            SharedConfig shared, Path stateFile, @Nullable Path projectRoot, String key) {
        try {
            return readWindowConfig(shared, stateFile, projectRoot);
        } catch (RuntimeException failure) {
            Logger.getLogger(WindowManager.class.getName())
                    .log(Level.WARNING, "Could not read the session of window '" + key + "'", failure);
            BlockingSites.enter(REPORTING_READ_SITE);
            ConfigManager c = new ConfigManager(shared, stateFile);
            c.setWorkspaceStateFile(stateFile);
            c.setStartupSessionScan(SessionScan.of(c.getWorkspaceState().getOpenFiles(), Vfs::parseStorable));
            return c;
        }
    }

    /**
     * A window's config over {@code stateFile}, its session read and scanned, and {@code projectRoot}'s project
     * settings attached when there is one: blocking, for a thread other than the FX thread. The launch's
     * prefetch reads its first window's this way too.
     */
    public static ConfigManager readWindowConfig(SharedConfig shared, Path stateFile, @Nullable Path projectRoot) {
        BlockingSites.enter(SESSION_READ_SITE);
        ConfigManager config = new ConfigManager(shared, stateFile);
        config.setWorkspaceStateFile(stateFile);
        config.setStartupSessionScan(SessionScan.of(config.getWorkspaceState().getOpenFiles(), Vfs::parseStorable));
        if (projectRoot != null) {
            config.setStartupProjectSettings(projectRoot, ProjectSettings.load(projectRoot));
        }
        return config;
    }

    /** The session {@link #readAhead} read for {@code stateFile}, when it read one and it is ready; else null. */
    private @Nullable ConfigManager takeReadAhead(Path stateFile) {
        CompletableFuture<ConfigManager> read = readsAhead.remove(stateFile);
        if (read == null || !read.isDone() || read.isCompletedExceptionally()) {
            return null; // not read ahead, or even the reporting read failed
        }
        return read.join(); // done: no wait
    }

    /** Runs what waits for the whole restore set to exist: the persisted open set, focus, queued launches. */
    private void finishRestore() {
        bootstrapConfig = null; // the launch is over; see the field
        bootstrapProjectConfig = null;
        readsAhead.clear();
        if (findHolder(restoreFocusKey) == null && !windows.isEmpty()) {
            restoreFocusKey = windows.get(0).key(); // the chosen primary failed to build — focus whatever opened
        }
        shared.saveProjectsQueued(); // the restore is still painting windows; no fsync on the FX thread
        if (actuallyFocusedHolder() == null) {
            focusKey(restoreFocusKey);
        }
        List<Runnable> deferred = new ArrayList<>(deferredExternalLaunches);
        deferredExternalLaunches.clear();
        deferred.forEach(Runnable::run);
    }

    /** The window that really has the focus, or {@code null} — unlike {@link #focusedHolder()}, no fallback. */
    private @Nullable Holder actuallyFocusedHolder() {
        for (Holder h : windows) {
            if (h.stage() != null && h.stage().isFocused()) {
                return h;
            }
        }
        return null;
    }

    /**
     * Opens one isolated, session-free window containing only a two-file diff. A fresh untitled-window key
     * keeps the normal no-project session (including its saved Zen/Expert state) out of this transient view.
     */
    public void launchDiffUi(Stage primaryStage, DiffUiRequest request) {
        this.primaryStage = primaryStage;
        this.noSession = true;
        this.singleWindowSession = true;
        String key = WindowKeys.UNTITLED_PREFIX + "diff-"
                + UUID.randomUUID().toString().substring(0, 8);
        try {
            readForBuild = freshConfig(key); // a new key: no session to read
            buildWindow(key, null, untitledStateFile(key), List.of(), false, false, null, false, request);
            readForBuild = null;
            transientWindows.add(key);
            focusKey(key);
        } catch (RuntimeException | Error t) {
            readForBuild = null;
            Logger.getLogger(WindowManager.class.getName())
                    .log(Level.WARNING, "Failed to build standalone diff window", t);
            throw t;
        }
    }

    /**
     * {@code --single-window[=name]}: open exactly one window and stop. {@code name} (blank ⇒ the no-project
     * window) selects the window: a matching project name opens that project's window, an unknown name (or
     * Projects disabled) falls back to the no-project window. Session-only — it deliberately does <b>not</b>
     * {@code markOpen}/{@code save}/GC the persisted open-window set (and {@link #reconcileOpenSet()} is
     * suppressed for the session), so quitting a one-window run never shrinks the saved multi-window layout.
     * The CLI targets / {@code --zen} / {@code --expert} / {@code --new-file} / {@code --simple} all apply to
     * this one window.
     */
    private void launchSingleWindow(
            String name,
            List<MainController.OpenTarget> targets,
            boolean zen,
            boolean expert,
            @Nullable String newFile,
            boolean simple) {
        singleWindowSession = true;
        boolean projectsOn = shared.getSettings().isProjectSupport();
        String key = "";
        Project project = null;
        Path stateFile = null;
        if (projectsOn && name != null && !name.isBlank()) {
            project = findProjectByName(name.trim());
            if (project == null) {
                Logger.getLogger(WindowManager.class.getName())
                        .warning("--single-window: no project named '" + name.trim()
                                + "'; opening the no-project window");
            } else {
                key = project.id();
                stateFile = projects().stateFile(project);
            }
        }
        // Its session is read off the FX thread first unless the launch's prefetch read it (PERF-01, Pauta 6.2.0).
        PendingWindow single = new PendingWindow(key, project, stateFile);
        String windowKey = key;
        Project windowProject = project;
        Path windowStateFile = stateFile;
        Runnable build = () -> {
            try {
                buildWindow(windowKey, windowProject, windowStateFile, targets, zen, expert, newFile, simple);
            } catch (RuntimeException | Error t) {
                Logger.getLogger(WindowManager.class.getName())
                        .log(Level.WARNING, "Failed to build single window for key '" + windowKey + "'", t);
            }
            focusKey(windowKey);
            bootstrapConfig = null; // the launch is over; see the field
            bootstrapProjectConfig = null;
        };
        if (sessionReady(single)) {
            build.run();
        } else {
            CompletableFuture<ConfigManager> read = readsAhead.get(sessionFileOf(single));
            if (read == null) {
                build.run(); // not expected: sessionReady starts the read
            } else {
                read.handle((config, error) -> null).thenRunAsync(build, Platform::runLater);
            }
        }
    }

    /** Finds a project by display name (exact first, then case-insensitive), or {@code null} if none match. */
    private @Nullable Project findProjectByName(String name) {
        for (Project p : projects().list()) {
            if (p.name().equals(name)) {
                return p;
            }
        }
        for (Project p : projects().list()) {
            if (p.name().equalsIgnoreCase(name)) {
                return p;
            }
        }
        return null;
    }

    // --- open / focus ---

    /**
     * Opens (or focuses) the global, no-project window. A window to build has its session read off the FX
     * thread first (see {@link #openWhenRead}): the stage is returned when the window exists by the time this
     * returns (it was open, or its session was read in place), else {@code null} and it is built when the read
     * lands.
     */
    public @Nullable Stage openOrFocusGlobal() {
        Holder existing = findHolder("");
        if (existing != null) {
            focus(existing.stage);
            setActiveAndSave("");
            return existing.stage;
        }
        AtomicReference<@Nullable Stage> stage = new AtomicReference<>();
        openWhenRead("", null, null, List.of(), (holder, built) -> {
            if (built) {
                projects().markOpen("");
            } else if (holder != null) {
                focus(holder.stage());
            }
            setActiveAndSave("");
            stage.set(holder == null ? null : holder.stage());
        });
        return stage.get();
    }

    // --- a window opened by a command: its session read off the FX thread ---

    /** Windows whose session is being read for a command, by key, with what waits for each (FX thread only). */
    private final Map<String, List<BiConsumer<@Nullable Holder, Boolean>>> opening = new HashMap<>();

    /** Where a command's window has its session read: a thread of its own (a seam: a test may read in place). */
    Executor sessionReads = BlockingTasks.named("window-session-read");

    /**
     * TEST SEAM — builds every window decorated whatever {@code extendedWindow} says, without touching the
     * setting, so a test window keeps the menu bar as its first row while the settings read back as stored.
     */
    boolean decoratedForTest;

    /** TEST SEAM — told of each window's controller right after its {@code init}; a test sets its own seams. */
    Consumer<MainController> builtForTest = controller -> {};

    /** The config a window about to be built was read into by {@link #openWhenRead}; taken by buildWindow. */
    private @Nullable ConfigManager readForBuild;

    /**
     * Builds the window for {@code key} once its session (and its project's settings) are read off the FX thread
     * (PERF-01, Pauta 6.2.0), then hands {@code then} the window and whether this call built it. The command
     * that asked returns at once. A second ask for the same key while its read is under way joins it rather
     * than building a second window: its {@code then} is told {@code false}. A window that was opened another
     * way meanwhile is used as it is. The read waits for the config writes queued before it, so a session just
     * saved (the same project closed a moment ago, a generated project's seeded session) is read as written.
     */
    private void openWhenRead(
            String key,
            @Nullable Project project,
            @Nullable Path stateFile,
            List<MainController.OpenTarget> targets,
            BiConsumer<@Nullable Holder, Boolean> then) {
        List<BiConsumer<@Nullable Holder, Boolean>> joined = opening.get(key);
        if (joined != null) {
            joined.add(then);
            return;
        }
        opening.put(key, new ArrayList<>());
        Path file = stateFile != null ? stateFile : new ConfigManager(shared).getWorkspaceStateFile();
        Path root = project == null ? null : project.rootPath();
        CompletableFuture<ConfigManager> read = CompletableFuture.supplyAsync(
                () -> {
                    if (!Platform.isFxApplicationThread()) {
                        shared.awaitWrites(); // never on the FX thread (a test's in-place read)
                    }
                    return readWindowConfig(shared, file, root);
                },
                sessionReads);
        if (read.isDone() && Platform.isFxApplicationThread()) {
            // Read before the executor returned (a test's seam): built now, so the command can hand it back.
            ConfigManager config = null;
            Throwable failure = null;
            try {
                config = read.join();
            } catch (CompletionException e) {
                failure = e.getCause() == null ? e : e.getCause();
            }
            landOpen(key, project, stateFile, targets, config, failure, then);
            return;
        }
        read.whenComplete((config, failure) ->
                Platform.runLater(() -> landOpen(key, project, stateFile, targets, config, failure, then)));
    }

    private void landOpen(
            String key,
            @Nullable Project project,
            @Nullable Path stateFile,
            List<MainController.OpenTarget> targets,
            @Nullable ConfigManager config,
            @Nullable Throwable failure,
            BiConsumer<@Nullable Holder, Boolean> then) {
        List<BiConsumer<@Nullable Holder, Boolean>> joined = opening.remove(key);
        Holder holder = findHolder(key);
        boolean built = false;
        if (holder == null && failure != null && config == null && !fallbackRead.contains(key)) {
            // The read threw (rare). The window reads its session as it was built before, reporting what is wrong,
            // but that read goes off the FX thread too (PERF-01, Pauta 6.2.0): read it again the reporting way on
            // the session reader, then land here with what it read (or build from the in-place fallback if even
            // that cannot be read).
            Logger.getLogger(WindowManager.class.getName())
                    .log(Level.WARNING, "Could not read the session of window '" + key + "'", failure);
            fallbackRead.add(key);
            opening.put(key, joined != null ? joined : new ArrayList<>()); // a second ask still joins this one
            Path file = stateFile;
            CompletableFuture.supplyAsync(
                            () -> {
                                BlockingSites.enter("WindowManager.fallbackSessionRead");
                                ConfigManager c =
                                        file == null ? new ConfigManager(shared) : new ConfigManager(shared, file);
                                c.setWorkspaceStateFile(c.getWorkspaceStateFile());
                                return c;
                            },
                            sessionReads)
                    .whenComplete((read, again) -> Platform.runLater(() -> {
                        try {
                            landOpen(key, project, stateFile, targets, read, again, then);
                        } finally {
                            fallbackRead.remove(key);
                        }
                    }));
            return;
        }
        if (holder == null) {
            if (failure != null) {
                // Rare (the read reports what it cannot read itself): the window then reads its session as it is
                // built, and reports what is wrong, rather than open over an empty one and save that.
                Logger.getLogger(WindowManager.class.getName())
                        .log(Level.WARNING, "Could not read the session of window '" + key + "'", failure);
            }
            // A session not read even the reporting way (both reads threw) is not read here either: buildWindow
            // refuses, which is logged below, rather than read on the FX thread (PERF-01, Pauta 6.2.0).
            readForBuild = failure == null ? config : null;
            try {
                buildWindow(key, project, stateFile, targets, false, false, null, false);
                built = true;
            } catch (RuntimeException | Error t) {
                Logger.getLogger(WindowManager.class.getName())
                        .log(Level.WARNING, "Failed to build window for key '" + key + "'", t);
            } finally {
                readForBuild = null;
            }
            holder = findHolder(key);
        }
        then.accept(holder, built);
        if (joined != null) {
            for (var waiting : joined) {
                waiting.accept(holder, false);
            }
        }
    }

    /**
     * The bytes of {@code main.fxml}, read with the first window (the rule allows reading what the first window is
     * built from). Every later window is built by {@link MainView}, the same frame in code, so neither reads nor
     * parses it on the FX thread (PERF-01, Pauta 6.2.0).
     */
    private static byte @Nullable [] mainFxmlBytes;

    /** Whether this process has built a window from {@code main.fxml} yet: only the first is. */
    private static final AtomicBoolean FIRST_FRAME_BUILT = new AtomicBoolean();

    private static byte[] mainFxml() throws IOException {
        byte[] kept = mainFxmlBytes;
        if (kept != null) {
            return kept;
        }
        BlockingSites.enter("WindowManager.mainFxml");
        try (InputStream in = WindowManager.class.getResourceAsStream("main.fxml")) {
            if (in == null) {
                throw new IOException("main.fxml is missing");
            }
            kept = in.readAllBytes();
        }
        mainFxmlBytes = kept;
        return kept;
    }

    private static final AtomicBoolean BUNDLED_WARMED = new AtomicBoolean();

    /**
     * Reads, once and on a thread of its own, the bundled resources a later window or dialog would otherwise read
     * on the FX thread (PERF-01, Pauta 6.2.0): the Settings window's table of controls, every bundled grammar (on
     * {@code grammars-warm}), New Maven Project's archetype catalog.
     */
    private static void warmBundledLater() {
        if (!BUNDLED_WARMED.compareAndSet(false, true)) {
            return;
        }
        Thread.ofVirtual().name("bundled-warm").start(() -> {
            try {
                SettingsModified.warm();
            } catch (RuntimeException | LinkageError e) {
                // the Settings window reads it itself
            }
            GrammarRegistry.warmAllLater(); // every bundled grammar, loaded once and kept
            try {
                Icons.warmEditora(); // the diff viewers' application mark, read and decoded once
            } catch (RuntimeException | LinkageError e) {
                // a viewer loads it in the background itself
            }
            try {
                ArchetypeCatalog.curated(); // New Maven Project's bundled catalog, parsed once
            } catch (RuntimeException e) {
                // the form reads it itself
            }
        });
    }

    /**
     * The first window is built by {@link MainView} too, not from {@code main.fxml}: for the start-up fallback, whose
     * first window is built in a {@code runLater}, where parsing XML is not one of the reads the rule allows
     * (PERF-01, Pauta 6.2.0). {@code MainViewFxTest} keeps the two frames equal.
     */
    public static void firstFrameFromCode() {
        FIRST_FRAME_BUILT.set(true);
    }

    /** TEST SEAM — whether {@code main.fxml} has been read and kept. */
    static boolean mainFxmlKeptForTest() {
        return mainFxmlBytes != null;
    }

    /** Window keys whose session is being read again the reporting way after the first read threw. */
    private final Set<String> fallbackRead = new HashSet<>();

    /** Whether a command's window is waiting for its session to be read (a test waits for none to be). */
    boolean openingWindows() {
        return !opening.isEmpty();
    }

    /**
     * Opens a brand-new editor window not tied to any project (the palette "New Window" command). Unlike
     * {@link #openOrFocusGlobal()} (which focuses the single global window), this always <em>builds</em> a
     * new window, so the user can have several side-by-side without loading a project. Each gets a unique
     * {@code untitled:<uuid>} key and its <b>own</b> session file ({@code windows/<uuid>.json}) — so windows
     * never clobber each other's open files/layout — and is restored on the next launch like a project
     * window (when Projects are enabled). Works whether or not Projects are enabled.
     */
    public Stage newWindow() {
        String uuid = UUID.randomUUID().toString().substring(0, 8);
        String key = WindowKeys.UNTITLED_PREFIX + uuid;
        // A key nobody has had: there is no session to read, so the window is built at once, from nothing.
        readForBuild = freshConfig(key);
        Stage stage;
        try {
            stage = buildWindow(key, null, untitledStateFile(key), List.of(), false, false, null, false);
        } finally {
            readForBuild = null;
        }
        projects().markOpen(key);
        setActiveAndSave(key);
        return stage;
    }

    /**
     * A new window kept out of the saved layout and writing no session of its own, so it never comes back on the
     * next launch: the copy Live Collab: Mirror into New Window opens, which lives only as long as its session.
     */
    public Stage newTransientWindow() {
        String key = WindowKeys.UNTITLED_PREFIX + UUID.randomUUID().toString().substring(0, 8);
        boolean restoreNoSession = noSession;
        noSession = true; // as an external launch's window: no session file of its own
        readForBuild = freshConfig(key);
        try {
            Stage stage = buildWindow(key, null, untitledStateFile(key), List.of(), false, false, null, false);
            transientWindows.add(key);
            return stage;
        } finally {
            readForBuild = null;
            noSession = restoreNoSession;
        }
    }

    /** The controller of the window {@code stage} shows, or null if it is not one of this manager's windows. */
    public @Nullable MainController controllerOf(Stage stage) {
        for (Holder h : windows) {
            if (h.stage() == stage) {
                return h.controller();
            }
        }
        return null;
    }

    /**
     * Opens OS-delivered files (macOS Finder "Open With" → the AppKit {@code openFiles} Apple Event) into the
     * focused window, building the no-project window if none is open. On macOS the path arrives via an Apple
     * Event rather than a command-line argument, so {@code App.installMacOpenFilesHandler} routes it here.
     */
    public void openExternalFiles(List<MainController.OpenTarget> files) {
        openExternalFiles(files, false, false, false);
    }

    /**
     * Opens an externally-delivered launch — a file-manager "Open With" click that {@code ipc.SingleInstance}
     * handed to this already-running process — in a <b>new window of its own</b>.
     *
     * <p>A new window, not a tab in whatever the user was working in. Before the single-instance handoff, such
     * a click started its own process and therefore its own window; the handoff was meant to stop duplicating
     * the <em>process</em> (a second JVM, a second set of language servers), not to change what the click
     * does. Landing the file as a tab in the current window silently took over the window the user was in the
     * middle of using — and, with a launcher entry like "Editora Expert Mode", restyled its chrome as well.
     * Giving the launch its own window also makes the requested focus mode unambiguous: it applies to the new
     * window, at build time (so the first frame is already correct), instead of being imposed on an existing one.
     *
     * <p><b>Unless the file is already open somewhere</b>, in which case that window is focused instead. Two
     * independent buffers over one file is an edit-loss hazard, not just clutter: save one and the other is
     * silently stale behind an external-change prompt. Re-clicking a file you already have open is a normal
     * thing to do, so this is the common case rather than a corner one.
     *
     * <p><b>Or when an open project window's folder holds every file</b> ({@link LaunchRouting}): the files go
     * there, as {@code code FILE} and {@code idea FILE} do, rather than to a window without the project's build,
     * run configurations and trust.
     *
     * <p>The macOS Apple-Event path keeps the existing-window behaviour ({@link #openExternalFiles(List)}):
     * that platform never duplicated a process, so nothing about it regressed and there is nothing to restore.
     */
    public void openExternalLaunchInNewWindow(
            List<MainController.OpenTarget> files, boolean zen, boolean expert, boolean simple) {
        openExternalLaunchInNewWindow(files, zen, expert, simple, null);
    }

    /**
     * As {@link #openExternalLaunchInNewWindow(List, boolean, boolean, boolean)}, for a launch that also asked
     * for a new buffer ({@code --new-file[=name]}; {@code ""} is an unnamed one): the buffer opens in the new
     * window, as it would have in a window of the launch's own process.
     */
    public void openExternalLaunchInNewWindow(
            List<MainController.OpenTarget> files,
            boolean zen,
            boolean expert,
            boolean simple,
            @Nullable String newFile) {
        if ((files == null || files.isEmpty()) && newFile == null) {
            return;
        }
        if (restorePending()) {
            // A window still to be built may be the one that has this file open; deciding now would open a
            // second buffer over it in a new window.
            deferredExternalLaunches.add(() -> openExternalLaunchInNewWindow(files, zen, expert, simple, newFile));
            return;
        }
        Holder holding = newFile == null ? holderWithAnyOf(files) : null; // a new buffer is in no window yet
        if (holding != null) {
            presentForExternalLaunch(holding.stage());
            holding.controller().openExternalFiles(files); // focuses the tab, honours a :line
            return;
        }
        Holder project = newFile == null ? projectWindowWithAllOf(files) : null;
        if (project != null) {
            presentForExternalLaunch(project.stage());
            project.controller().openExternalFiles(files);
            return;
        }
        String key = WindowKeys.UNTITLED_PREFIX + UUID.randomUUID().toString().substring(0, 8);
        boolean restoreNoSession = noSession;
        // This window shows the requested file and nothing else — restoring the saved session into it would
        // reproduce exactly the tab-pile the user is trying to get away from. It also keeps the window from
        // writing a session file of its own (persistSession returns early under --no-session).
        noSession = true;
        try {
            readForBuild = freshConfig(key); // a new key: no session to read
            Stage stage = buildWindow(key, null, untitledStateFile(key), files, zen, expert, newFile, simple);
            transientWindows.add(key);
            presentForExternalLaunch(stage);
        } catch (RuntimeException | Error t) {
            Logger.getLogger(WindowManager.class.getName())
                    .log(Level.WARNING, "Failed to open a window for an external launch", t);
            // Fall back to the old behaviour rather than dropping the user's file on the floor.
            openExternalFiles(files, zen, expert, simple);
        } finally {
            readForBuild = null;
            noSession = restoreNoSession;
        }
    }

    /**
     * A {@code --diff-ui LEFT RIGHT} launch handed over by another process: the two-file diff in a window of
     * its own in this editor, session-free like {@link #launchDiffUi}'s, without that launch's hold on the
     * primary stage or on how the session is saved.
     */
    public void openExternalDiffUi(DiffUiRequest request) {
        openExternalDiffUi(
                request,
                WindowKeys.UNTITLED_PREFIX + "diff-"
                        + UUID.randomUUID().toString().substring(0, 8));
    }

    private void openExternalDiffUi(DiffUiRequest request, String key) {
        if (restorePending()) {
            deferredExternalLaunches.add(() -> openExternalDiffUi(request, key));
            return;
        }
        boolean restoreNoSession = noSession;
        noSession = true; // the diff and nothing else: no saved tabs restored into it, no session written
        try {
            readForBuild = freshConfig(key); // a new key: no session to read
            Stage stage = buildWindow(key, null, untitledStateFile(key), List.of(), false, false, null, false, request);
            transientWindows.add(key);
            presentForExternalLaunch(stage);
        } catch (RuntimeException | Error t) {
            Logger.getLogger(WindowManager.class.getName())
                    .log(Level.WARNING, "Failed to open a diff window for an external launch", t);
            presentForExternalLaunch(); // the editor comes forward, so the launch is not silent
        } finally {
            readForBuild = null;
            noSession = restoreNoSession;
        }
    }

    /** Launches whose terminal waits for what they opened to be closed. */
    final LaunchWaits launchWaits = new LaunchWaits();

    /** {@code --wait} on files: {@code done} once none of them is open in any window. Call before opening them. */
    public void whenClosed(List<MainController.OpenTarget> files, Consumer<Boolean> done) {
        List<BooleanSupplier> parts = new ArrayList<>();
        for (MainController.OpenTarget t : files) {
            Path file = t.file().toAbsolutePath().normalize();
            parts.add(() -> windows.stream().anyMatch(h -> h.controller().hasFileOpen(file)));
        }
        launchWaits.add(parts, ok -> {
            done.accept(ok);
            closeEmptyLaunchWindows();
        });
    }

    /** {@code --wait --diff-ui}: opens the diff as {@link #openExternalDiffUi}; {@code done} when its window closes. */
    public void openExternalDiffUi(DiffUiRequest request, Consumer<Boolean> done) {
        String key = WindowKeys.UNTITLED_PREFIX + "diff-"
                + UUID.randomUUID().toString().substring(0, 8);
        whenWindowCloses(key, done);
        openExternalDiffUi(request, key);
    }

    private void whenWindowCloses(String key, Consumer<Boolean> done) {
        launchWaits.add(List.of(() -> findHolder(key) != null), done);
    }

    /**
     * {@code command | editora -}: the input in a window of its own, as text to edit when the command has ended, else
     * as a log that follows it. {@code done} answers the terminal: when the input has all been read, or with
     * {@code untilClosed} ({@code --wait}) when its tab is closed; closing the tab ends it either way.
     */
    public void openExternalInput(PipedInput input, boolean untilClosed, Consumer<Boolean> done) {
        if (restorePending()) {
            deferredExternalLaunches.add(() -> openExternalInput(input, untilClosed, done));
            return;
        }
        openExternalLaunchInNewWindow(List.of(), false, false, false, INPUT_NAME);
        Holder holder = windows.isEmpty() ? null : windows.get(windows.size() - 1);
        EditorBuffer buffer = holder == null ? null : holder.controller().activeBuffer();
        if (holder == null || buffer == null || !INPUT_NAME.equals(buffer.getDisplayName())) {
            done.accept(false);
            return;
        }
        MainController controller = holder.controller();
        String text = input.text();
        InputStream rest = input.rest();
        if (rest != null) {
            controller.logViewer.followInput(buffer, rest, () -> {
                if (!untilClosed) {
                    done.accept(true);
                }
            });
        } else if (text != null && !text.isEmpty()) {
            // An edit, not the buffer's first content: it is saved nowhere, so closing the tab has to ask.
            buffer.getArea().replaceText(text);
            buffer.goToStart();
        }
        if (rest == null && !untilClosed) {
            done.accept(true);
            return;
        }
        launchWaits.add(
                List.of(() -> windows.stream().anyMatch(h -> h.controller().tabForBuffer(buffer) != null)), ok -> {
                    done.accept(ok);
                    closeEmptyLaunchWindows();
                });
    }

    /** The name of the tab that shows piped input. */
    private static final String INPUT_NAME = "stdin";

    /**
     * Closes the windows opened for a launch whose last tab was the one a terminal waited for, so a day of
     * {@code git commit} leaves none behind. Never the last window, which would quit the app.
     */
    private void closeEmptyLaunchWindows() {
        for (Holder h : List.copyOf(windows)) {
            if (windows.size() > 1
                    && transientWindows.contains(h.key())
                    && h.controller().editorArea.isEmpty()) {
                requestClose(h.controller());
            }
        }
    }

    /** The open project window whose folder holds all of {@code files} ({@link LaunchRouting}), or null. */
    private @Nullable Holder projectWindowWithAllOf(List<MainController.OpenTarget> files) {
        Map<String, Path> roots = new HashMap<>();
        for (Holder h : windows) {
            Project p = h.controller() == null || h.key().isEmpty() ? null : findProject(h.key());
            Path root = p == null ? null : p.rootPath(); // a remote root is a path only while connected
            if (root != null) {
                roots.put(h.key(), root);
            }
        }
        List<Path> paths = new ArrayList<>();
        for (MainController.OpenTarget t : files) {
            if (t != null) {
                paths.add(t.file());
            }
        }
        String key = LaunchRouting.projectWindowFor(paths, roots);
        return key == null ? null : findHolder(key);
    }

    /** The live window that already has any of {@code files} open, or {@code null} if none does. */
    private @Nullable Holder holderWithAnyOf(List<MainController.OpenTarget> files) {
        for (Holder h : windows) {
            if (h.controller() == null) {
                continue;
            }
            for (MainController.OpenTarget t : files) {
                if (t != null && h.controller().hasFileOpen(t.file())) {
                    return h;
                }
            }
        }
        return null;
    }

    /**
     * {@code openExternalFiles(files)}, additionally applying a focus mode the delivering launch asked for — the
     * single-instance path
     * ({@code App.openForwardedLaunch}), where the user clicked a specific launcher entry such as "Editora
     * Expert Mode" and a window already exists to receive it.
     *
     * <p>The mode is applied rather than ignored because the user picked that entry deliberately; a launcher
     * named "Expert Mode" that silently opens a normal window is the more surprising outcome, and it is a
     * no-op in the common case where the running window is already in that mode. All three flags false (the
     * plain overload, and every OS-delivered event) leaves the window's chrome exactly as it was.
     */
    public void openExternalFiles(List<MainController.OpenTarget> files, boolean zen, boolean expert, boolean simple) {
        if (files == null || files.isEmpty()) {
            return;
        }
        if (restorePending()) {
            deferredExternalLaunches.add(() -> openExternalFiles(files, zen, expert, simple));
            return;
        }
        Holder target = focusedHolder();
        if (target == null) {
            // Nothing open (or nothing focused): land the files in the global window, once it is built.
            openWhenRead("", null, null, List.of(), (holder, built) -> {
                if (built) {
                    projects().markOpen("");
                }
                setActiveAndSave("");
                if (holder != null) {
                    deliverExternalFiles(holder, files, zen, expert, simple);
                }
            });
            return;
        }
        deliverExternalFiles(target, files, zen, expert, simple);
    }

    private void deliverExternalFiles(
            Holder target, List<MainController.OpenTarget> files, boolean zen, boolean expert, boolean simple) {
        // Raise BEFORE opening, not after. Two reasons: the window should come forward the instant the click
        // is delivered rather than after a file read, tab build and first highlight (on a busy FX thread that
        // is visibly late); and if opening throws, the user would otherwise be left with a window that never
        // came forward at all.
        presentForExternalLaunch(target.stage());
        if (zen || expert || simple) {
            target.controller().applyStartupChrome(zen, expert, simple);
        }
        target.controller().openExternalFiles(files);
    }

    /** How many times {@link #applyAgentLaunch} looks again for the project's window while it is being built. */
    static final int AGENT_LAUNCH_TRIES = 40;

    /**
     * Applies a launch's agent request ({@code --agent}, {@code --prompt}, {@code --resume}) to the window that
     * holds {@code project} (else the focused one), once the restored windows are built: the agent layout, then the
     * resumed chat and the first prompt. FX thread.
     */
    public void applyAgentLaunch(@Nullable Path project, boolean layout, @Nullable String prompt, boolean resume) {
        applyAgentLaunch(project, layout, prompt, resume, AGENT_LAUNCH_TRIES);
    }

    private void applyAgentLaunch(
            @Nullable Path project, boolean layout, @Nullable String prompt, boolean resume, int triesLeft) {
        if (restorePending()) {
            deferredExternalLaunches.add(() -> applyAgentLaunch(project, layout, prompt, resume, triesLeft));
            return;
        }
        Holder target = null;
        if (project != null) {
            Path want = project.toAbsolutePath().normalize();
            for (Holder h : windows) {
                Path root = h.controller() == null ? null : h.controller().projectRoot();
                if (root != null && root.toAbsolutePath().normalize().equals(want)) {
                    target = h;
                }
            }
            if (target == null && triesLeft > 0) {
                // The project's window may still be on its way (a forwarded launch opens it asynchronously).
                javafx.animation.PauseTransition wait = new javafx.animation.PauseTransition(Duration.millis(250));
                wait.setOnFinished(e -> applyAgentLaunch(project, layout, prompt, resume, triesLeft - 1));
                wait.play();
                return;
            }
        }
        if (target == null) {
            target = focusedHolder();
        }
        if (target != null && target.controller() != null) {
            MainController controller = target.controller();
            javafx.application.Platform.runLater(() -> controller.agentLaunch(layout, prompt, resume));
        }
    }

    /** The currently-focused window, else the most recently built one (null when no window is open). */
    private @Nullable Holder focusedHolder() {
        for (Holder h : windows) {
            if (h.stage() != null && h.stage().isFocused()) {
                return h;
            }
        }
        return windows.isEmpty() ? null : windows.get(windows.size() - 1);
    }

    /**
     * Any live window's controller other than {@code exclude}, or {@code null} if none — used to move MCP
     * server ownership to a surviving window when its owner closes (#463). Called from {@code disposeWindow},
     * which runs <em>before</em> {@link #onWindowClosed} removes the closing window, so {@code exclude} is
     * still in the list and must be skipped.
     */
    @Nullable
    MainController otherLiveController(MainController exclude) {
        for (Holder h : windows) {
            if (h.controller() != null && h.controller() != exclude) {
                return h.controller();
            }
        }
        return null;
    }

    /** The window that had focus last, for an MCP client's {@code get_selection}; FX thread. */
    private @Nullable MainController lastFocused;

    /** {@code controller}'s window gained focus. FX thread. */
    void windowFocused(MainController controller) {
        lastFocused = controller;
    }

    /** The live window that had focus last (or has it now); null when none has had it. FX thread. */
    @Nullable
    MainController lastFocusedController() {
        MainController c = lastFocused;
        return c != null && liveControllers().contains(c) ? c : null;
    }

    /** Every live window's controller, in the order the windows were built. FX thread. */
    List<MainController> liveControllers() {
        List<MainController> out = new ArrayList<>();
        for (Holder h : windows) {
            if (h.controller() != null) {
                out.add(h.controller());
            }
        }
        return out;
    }

    /**
     * {@link #openOrFocus(Project, Consumer)} for a caller outside this class: {@code then} hears the window's
     * controller once it is built and shown (or brought forward), or {@code null} when it could not be built.
     */
    void openProjectWindow(Project project, Consumer<@Nullable MainController> then) {
        openOrFocus(project, holder -> then.accept(holder == null ? null : holder.controller()));
    }

    /** All open document owners at or below a resource path, across every live window. */
    List<EditorBuffer> buffersAtOrUnder(Path path) {
        List<EditorBuffer> out = new ArrayList<>();
        for (Holder holder : windows) {
            out.addAll(holder.controller().buffersAtOrUnderLocal(path));
        }
        return List.copyOf(out);
    }

    /** Whether a window other than {@code asking} has {@code file} open in a tab. */
    boolean openInAnotherWindow(MainController asking, Path file) {
        for (Holder holder : windows) {
            if (holder.controller() != asking
                    && !holder.controller().buffersAtOrUnderLocal(file).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** A saved {@code .editorconfig} governs files in every window, not only the one it was saved from. */
    void editorConfigSavedAcrossWindows() {
        for (Holder holder : List.copyOf(windows)) {
            holder.controller().applyEditorConfigLocal();
        }
    }

    void fileRenamedAcrossWindows(MainController initiator, Path from, Path to, boolean initiatorAlreadyClosed) {
        for (Holder holder : List.copyOf(windows)) {
            holder.controller()
                    .remapProjectFileLocal(from, to, holder.controller() == initiator && initiatorAlreadyClosed);
        }
    }

    /**
     * Closes the tabs of a deleted file (or of everything under a deleted folder) in every window.
     *
     * @param discardApproved the buffers whose owner was asked and agreed to lose them; an unsaved buffer
     *     this does not accept stays open, wherever it is
     */
    void fileDeletedAcrossWindows(Path path, Predicate<EditorBuffer> discardApproved) {
        for (Holder holder : List.copyOf(windows)) {
            holder.controller().removeProjectFileLocal(path, discardApproved);
        }
    }

    /** The window that holds {@code buffer}, or null when none does. */
    @Nullable
    MainController ownerOf(EditorBuffer buffer) {
        for (Holder holder : windows) {
            if (holder.controller() != null && holder.controller().holdsBufferLocal(buffer)) {
                return holder.controller();
            }
        }
        return null;
    }

    /** The window whose tab holds {@code buffer}, or {@code fallback} when no live window does. */
    MainController ownerOf(EditorBuffer buffer, MainController fallback) {
        for (Holder holder : windows) {
            if (holder.controller() != null && holder.controller().holdsBufferLocal(buffer)) {
                return holder.controller();
            }
        }
        return fallback;
    }

    void invalidatePendingGitWrites(MainController initiator, Path root, List<String> pathspecs) {
        for (Holder holder : List.copyOf(windows)) {
            if (holder.controller() != initiator) {
                holder.controller().invalidatePendingGitWritesLocal(root, pathspecs);
            }
        }
    }

    /**
     * Reports {@code message}, a failure from the window of {@code from} that has closed since, in another open window
     * — the focused one when it is one of them — as an unread error on its status line and in its message log
     *. False when no other window is showing.
     */
    boolean errorInAnotherWindow(MainController from, String message) {
        Holder to = null;
        for (Holder holder : List.copyOf(windows)) {
            if (holder.controller() != from
                    && holder.stage().isShowing()
                    && (to == null || holder.stage().isFocused())) {
                to = holder;
            }
        }
        if (to == null) {
            return false;
        }
        to.controller().setError(message);
        return true;
    }

    void reloadAllFromDiskSilentlyAcrossWindows() {
        for (Holder holder : List.copyOf(windows)) {
            holder.controller().reloadAllFromDiskSilently();
        }
    }

    /**
     * The config of a window with a key just made up ({@code untitled:<random>}): a fresh session over a file no
     * window has written, so nothing is read for it (PERF-01, Pauta 6.2.0).
     */
    private ConfigManager freshConfig(String key) {
        return new ConfigManager(shared, untitledStateFile(key));
    }

    /** Directory holding per-window session files for untitled no-project windows ({@code windows/<uuid>.json}). */
    private Path windowsDir() {
        return shared.getConfigDir().resolve("windows");
    }

    /** The session file for an {@code untitled:<uuid>} window key. */
    private Path untitledStateFile(String key) {
        return windowsDir().resolve(WindowKeys.untitledSessionFileName(key));
    }

    /** Opens (or focuses) {@code project}'s window. A null/empty-id project routes to the global window. */
    public @Nullable Stage openOrFocus(@Nullable Project project) {
        AtomicReference<@Nullable Stage> stage = new AtomicReference<>();
        openOrFocus(project, holder -> stage.set(holder == null ? null : holder.stage()));
        return stage.get();
    }

    /**
     * Opens (or focuses) {@code project}'s window, then hands it to {@code then} ({@code null} when it could not
     * be built). An open window is focused at once; one to build has its session read off the FX thread first
     * ({@link #openWhenRead}), and a second ask while that read is under way joins it.
     */
    void openOrFocus(@Nullable Project project, Consumer<@Nullable Holder> then) {
        String key = project == null ? "" : project.id();
        Holder existing = findHolder(key);
        if (existing != null) {
            focus(existing.stage);
            setActiveAndSave(key);
            then.accept(existing);
            return;
        }
        Project p = key.isEmpty() ? null : project;
        Path stateFile = p == null ? null : projects().stateFile(p);
        openWhenRead(key, p, stateFile, List.of(), (holder, built) -> {
            if (built) {
                projects().markOpen(key);
            } else if (holder != null) {
                focus(holder.stage());
            }
            setActiveAndSave(key);
            then.accept(holder);
        });
    }

    /** The controller of {@code project}'s open window, or null when it has none. */
    @Nullable
    MainController controllerOf(Project project) {
        Holder holder = project == null ? null : findHolder(project.id());
        return holder == null ? null : holder.controller();
    }

    /**
     * Opens (or focuses) a remote {@code project}'s window and has it connect to its host with
     * {@code secret}, which is wiped either way. The window that shows a remote folder must hold the
     * connection itself.
     */
    void openRemoteProject(
            Project project,
            RemoteConnection conn,
            RemoteFileSystems.@Nullable LiveConnection live,
            char @Nullable [] secret) {
        openOrFocus(project, holder -> {
            MainController window = holder == null ? null : holder.controller();
            if (window != null && live != null) {
                window.remoteCoordinator().adoptForWindowProject(conn, live);
            } else if (window != null) {
                window.remoteCoordinator().connectForWindowProject(conn, secret);
            } else {
                if (live != null) {
                    live.close(); // no window to take it: don't leave a logged-in session behind
                }
                if (secret != null) {
                    Arrays.fill(secret, '\0');
                }
            }
        });
    }

    /**
     * Opens {@code file} at 0-based {@code line} in the window for {@code projectKey} ({@code ""} = the global
     * no-project window): focuses the window if it's already open and opens the file there now, else builds the
     * window and opens the file after its session restores (passing it as a startup target, like a CLI file).
     * Used when a bookmark/note belonging to another project is activated, so the user lands in that project's
     * window rather than having the file opened out of context in the current one. A deleted project falls back
     * to the global window.
     */
    public void openInWindow(String projectKey, Path file, int line) {
        String key = projectKey == null ? "" : projectKey;
        Project project = key.isEmpty() ? null : findProject(key);
        if (!key.isEmpty() && project == null) {
            key = ""; // the project was deleted — fall back to the global window
        }
        Holder existing = findHolder(key);
        if (existing != null && existing.controller() != null) {
            focus(existing.stage());
            setActiveAndSave(key);
            existing.controller().openAndNavigate(file, line);
            return;
        }
        // Not open — build it once its session is read (off the FX thread), passing the file as a startup target
        // (1-based line) so it opens + jumps after this window's own session restore, exactly like a command-line
        // FILE:line argument. Without a line (or when this ask joined a window already being built for another),
        // the file is opened in the built window instead.
        List<MainController.OpenTarget> targets =
                line < 0 ? List.of() : List.of(new MainController.OpenTarget(file, line + 1, 1));
        Path stateFile = project == null ? null : projects().stateFile(project);
        String windowKey = key;
        openWhenRead(windowKey, project, stateFile, targets, (created, built) -> {
            if (built) {
                projects().markOpen(windowKey);
            } else if (created != null) {
                focus(created.stage());
            }
            setActiveAndSave(windowKey);
            if (created != null && created.controller() != null && (line < 0 || !built)) {
                Platform.runLater(() -> created.controller().openAndNavigate(file, line));
            }
        });
    }

    /**
     * Opens {@code file} in the window for {@code projectKey} where it was last left (its remembered caret, no
     * jump): a file chosen from the recent-files list that belongs to another project. Focuses that window if it
     * is open, else builds it with the file as a start-up target. A deleted project falls back to the global
     * window, as in {@link #openInWindow}.
     */
    public void openRecentInWindow(String projectKey, Path file) {
        String key = projectKey == null ? "" : projectKey;
        Project project = key.isEmpty() ? null : findProject(key);
        if (!key.isEmpty() && project == null) {
            key = "";
        }
        Holder existing = findHolder(key);
        if (existing != null && existing.controller() != null) {
            focus(existing.stage());
            setActiveAndSave(key);
            existing.controller().openRecentHere(file);
            return;
        }
        Path stateFile = project == null ? null : projects().stateFile(project);
        String windowKey = key;
        openWhenRead(
                windowKey, project, stateFile, List.of(new MainController.OpenTarget(file, 0, 0)), (created, built) -> {
                    if (built) {
                        projects().markOpen(windowKey);
                    } else if (created != null) {
                        focus(created.stage());
                        created.controller().openRecentHere(file); // joined a window built for another ask
                    }
                    setActiveAndSave(windowKey);
                });
    }

    private void setActiveAndSave(String key) {
        projects().setActive(key);
        projects().save();
    }

    // --- lifecycle ---

    /**
     * Called from a window's close handler after its session has been persisted. Drops the window from the
     * live set and (re)starts the {@linkplain #openSetReconcile debounced reconcile} of the persisted restore
     * set. The reconcile — not an eager {@code markClosed} here — is what makes a quit restore every window:
     * a Cmd-Q / OS quit fires this for each window in one burst, the debounce timer can't elapse inside that
     * burst (the JVM exits first), so it never persists a half-drained set; only a genuine single close (the
     * app keeps running) lives long enough for the timer to fire and forget that one window.
     */
    public void onWindowClosed(MainController controller) {
        if (lastFocused == controller) {
            lastFocused = null; // never keeps a closed window alive
        }
        Holder holder = null;
        for (Holder h : windows) {
            if (h.controller == controller) {
                holder = h;
                break;
            }
        }
        if (holder == null) {
            return;
        }
        controller.disposePlugins(); // stop() the window's plugins
        windows.remove(holder);
        launchWaits.changed();
        transientWindows.remove(holder.key);
        ProjectManager pm = projects();
        Project temporary = pm.isTemporary(holder.key) ? pm.byId(holder.key) : null;
        if (temporary != null) {
            // An ADE worktree's project lives as long as its window (K5): its session, just written, goes with it.
            shared.cancelPendingWrite(pm.stateFile(temporary));
            pm.delete(temporary.id());
        }
        AdeWindows ade = adeWindows;
        if (ade != null) {
            ade.ideWindowClosed(controller.agentCoordinator); // the ADE keeps no closed window reachable (L13)
            ade.ideWindowsChanged(); // its sidebar's projects in use follow (#2255 review, P7)
        }
        if (windows.isEmpty() && !adeOpen()) {
            pluginManager.closeAll(); // last window gone — close every plugin class loader, freeing jar handles (#442)
            // Closed before the rest of the restore set was built: that is a quit, not a request to see the
            // other windows. They stay in the saved open set (reconcileOpenSet never writes an empty one)
            // with their sessions untouched, and come back next launch.
            pendingRestore.clear();
        }
        // With an ADE window open, closing the last IDE window is not a quit: the app runs on in the ADE, which
        // can show an IDE window again. The saved open set keeps the windows open before (reconcileOpenSet does
        // not write an empty set), so a later launch that starts with the IDE restores them.
        openSetReconcile.playFromStart();
    }

    // --- the ADE window (docs/ade-launch.md) ---

    /**
     * The ADE window's side of this manager, made when the first ADE window is asked for. Everything that works with
     * an {@link AdeWindow} lives in that class, so a launch that opens only the IDE never loads one (the verifier loads
     * an interface a method here hands a class to, which is why not even the host is here). No {@code ui} class names
     * {@code com.editora.ade}: the window comes through the {@link AdeWindowOpener} service.
     */
    private @Nullable AdeWindows adeWindows;

    /**
     * Run when the last window of either kind has closed: the app quits (docs/ade-launch.md). JavaFX's implicit
     * exit does the same for the last IDE window; this makes the ADE's side of the rule explicit. A test seam.
     */
    Runnable lastWindowClosed = Platform::exit;

    /** The ADE window holder, made on first use; package-private for tests. */
    AdeWindows adeWindows() {
        AdeWindows a = adeWindows;
        if (a == null) {
            a = new AdeWindows(this, shared, keymap);
            adeWindows = a;
        }
        return a;
    }

    /**
     * Opens the ADE window, or brings the open one to the front (on {@code project}, when given): {@code window.openAde}
     * in an IDE window, a forwarded {@code editora --ade}, and "Start with" ADE or Both.
     */
    public void openAde(@Nullable Path project) {
        openAde(null, project);
    }

    /**
     * As {@link #openAde(Path)}, on {@code stage} when one is given: a launch that opens only the ADE builds it on the
     * primary stage, as an IDE launch builds its first window there.
     */
    public void openAde(@Nullable Stage stage, @Nullable Path project) {
        openAde(stage, project, false);
    }

    /**
     * As {@link #openAde(Stage, Path)}; {@code minimized} ({@code --minimized}) starts a new ADE window behind its tray
     * icon, or minimized when there is none, and leaves an open one where it is (docs/ade-tray.md).
     */
    public void openAde(@Nullable Stage stage, @Nullable Path project, boolean minimized) {
        adeWindows().open(stage, project, minimized);
    }

    /**
     * {@code controller}'s window asks for the strip of the objective that works in its folder (C12): the ADE window,
     * which runs its agents, is opened first when it is not.
     */
    void askHybrid(MainController controller) {
        adeWindows().askHybrid(controller);
    }

    /** The open ADE window, or {@code null}. */
    public @Nullable AdeWindow ade() {
        AdeWindows a = adeWindows;
        return a == null ? null : a.window();
    }

    /** Whether an ADE window is open. */
    private boolean adeOpen() {
        AdeWindows a = adeWindows;
        return a != null && a.isOpen();
    }

    /** Whether an ADE window is open: the last IDE window's MCP server stays for its chats (WindowMcpSupport). */
    boolean adeIsOpen() {
        return adeOpen();
    }

    /** The app's config folder, where the MCP server writes its endpoint file. */
    Path sharedConfigDir() {
        return shared.getConfigDir();
    }

    /** Sets what runs once the ADE window is on screen: a launch that opens only the ADE offers its recovery there. */
    public void onAdeShown(Consumer<Stage> then) {
        adeWindows().onShown(then);
    }

    /**
     * The ADE's Show IDE window: the window on {@code project} (opened when Projects are on and none is), else the
     * IDE window used last, else the no-project window.
     */
    void showIde(@Nullable Path project) {
        if (project != null && shared.getSettings().isProjectSupport()) {
            openOrFocus(projectForIde(project));
            return;
        }
        Holder last = lastFocused != null ? findHolderOf(lastFocused) : focusedHolder();
        if (last != null) {
            focus(last.stage());
        } else {
            openOrFocusGlobal();
        }
    }

    /**
     * Shows the IDE window on {@code folder} as {@link #showIde} does (opened when none is) and hands it to
     * {@code then} once it is on screen: an ADE side pane's "open in the IDE" (docs/ade-side-panes.md). Without
     * Projects, or with no folder, it is the IDE window used last, else the no-project window. {@code then} is not run
     * when no window could be built. FX thread.
     */
    void inIdeOn(@Nullable Path folder, Consumer<MainController> then) {
        if (folder != null && shared.getSettings().isProjectSupport()) {
            openOrFocus(projectForIde(folder), holder -> {
                if (holder != null) {
                    then.accept(holder.controller());
                }
            });
            return;
        }
        Holder last = lastFocused != null ? findHolderOf(lastFocused) : focusedHolder();
        if (last != null) {
            focus(last.stage());
            then.accept(last.controller());
            return;
        }
        openOrFocus(null, holder -> {
            if (holder != null) {
                then.accept(holder.controller());
            }
        });
    }

    /**
     * The project an ADE window's "in the IDE" opens on {@code folder}: the project you have for it, else, for a folder
     * in an ADE session's worktree, a {@linkplain ProjectManager#createTemporary temporary} one, which your Projects
     * list never shows and which goes when its window closes ({@link #onWindowClosed}); else a new listed project, as
     * Open Folder makes. A worktree is the ADE's, made and removed with its chat: listing it kept a folder the ADE then
     * removed in your Projects list for good (ADE review round 2, K5). FX thread.
     */
    Project projectForIde(Path folder) {
        Path root = folder.toAbsolutePath().normalize();
        String name = root.getFileName() == null
                ? root.toString()
                : root.getFileName().toString();
        ProjectManager pm = projects();
        Project have = pm.find(root);
        if (have != null) {
            return have; // yours, or the temporary one its open window is on: opening it again does not list it
        }
        AdeWindows ade = adeWindows;
        if (ade != null && ade.inSessionWorktree(root)) {
            return pm.createTemporary(name, root);
        }
        Project p = pm.createOrGet(name, root);
        shared.saveProjectsQueued();
        return p;
    }

    /**
     * Whether an IDE window is open on {@code folder} or on a folder inside it (a module of a worktree): what an
     * ADE worktree's removal must ask about (W13). FX thread.
     */
    boolean ideWindowIn(Path folder) {
        Path key = folder.toAbsolutePath().normalize();
        for (Holder holder : windows) {
            Path root = holder.controller().windowProjectRoot();
            if (root != null && PathKeys.isAtOrUnder(root.toAbsolutePath().normalize(), key)) {
                return true;
            }
        }
        return false;
    }

    /** Whether an IDE window is open on {@code folder} as its project. FX thread. */
    boolean ideWindowOn(Path folder) {
        return ideControllerOn(folder) != null;
    }

    /**
     * The IDE window whose project is {@code folder}, without bringing it to the front, or null when none is open on
     * it: where the ADE's Run pane starts a configuration that needs one. FX thread.
     */
    @Nullable
    MainController ideControllerOn(Path folder) {
        Path key = folder.toAbsolutePath().normalize();
        for (Holder holder : windows) {
            Path root = holder.controller().windowProjectRoot();
            if (root != null && PathKeys.samePath(root.toAbsolutePath().normalize(), key)) {
                return holder.controller();
            }
        }
        return null;
    }

    /** Brings the window of {@code controller} to the front, if it is still open. FX thread. */
    void focusWindowOf(MainController controller) {
        Holder holder = findHolderOf(controller);
        if (holder != null) {
            focus(holder.stage());
        }
    }

    private @Nullable Holder findHolderOf(MainController controller) {
        for (Holder h : windows) {
            if (h.controller() == controller) {
                return h;
            }
        }
        return null;
    }

    /**
     * The buffer an IDE window holds {@code file} in (the same file by its canonical path), or {@code null}: where an
     * ADE chat's agent reads and writes a file a window shows. FX thread.
     */
    @Nullable
    EditorBuffer bufferAnywhere(Path file) {
        Path key = MainController.canonicalPath(file);
        for (EditorBuffer other : buffersAtOrUnder(file)) {
            Path path = other.getPath();
            if (path != null && !other.isDisposed() && PathKeys.samePath(MainController.canonicalPath(path), key)) {
                return other;
            }
        }
        return null;
    }

    /** {@code file} changed on disk under an ADE chat: an IDE window's clean buffer of it reloads. FX thread. */
    void reloadUnmodifiedAnywhere(Path file) {
        EditorBuffer buffer = bufferAnywhere(file);
        if (buffer == null || buffer.isDirty()) {
            return; // not open, or unsaved text: the window's external-change check asks, as for any other change
        }
        for (Holder holder : List.copyOf(windows)) {
            MainController owner = holder.controller();
            if (owner.holdsBufferLocal(buffer)) {
                owner.fileWorkflows.reloadFromDisk(
                        owner.tabFor(buffer), buffer, HistoryRevision.REASON_AGENT, applied -> {});
                return;
            }
        }
    }

    /**
     * Opens {@code file} in the IDE for the ADE (a link in a chat): in the window of the project that holds it, else
     * the one used last, else a new one; at {@code line} (1-based) when it is above 0. FX thread.
     */
    void openInIde(Path file, int line) {
        Path project = null;
        for (Project p : projects().list()) {
            Path root = p.rootPath();
            if (root != null && file.toAbsolutePath().normalize().startsWith(root)) {
                project = root;
                break;
            }
        }
        openInIdeOn(project, file, line);
    }

    /**
     * Opens {@code file} in the IDE window on {@code folder}, as {@link #inIdeOn} finds it (opened when none is), with
     * the caret on {@code line}: 1-based, 0 or less for the top. Every "open in the IDE" of the ADE comes here: a
     * window that is still being built gets the file once it is on screen, and the 1-based line becomes {@link
     * MainController#openAndNavigate}'s 0-based one. FX thread.
     */
    void openInIdeOn(@Nullable Path folder, Path file, int line) {
        inIdeOn(folder, mc -> mc.openAndNavigate(file, Math.max(0, line - 1)));
    }

    /**
     * The chat an IDE window's AI Agent panel runs as agent session {@code acpSessionId}, live, with the window that
     * runs it; {@code null} when no window does. The ADE shows such a chat from the window's own session, so one chat
     * is never run by two agents. FX thread.
     */
    @Nullable
    AgentCoordinator liveIdeChat(String acpSessionId) {
        for (Holder holder : windows) {
            AgentCoordinator coordinator = holder.controller().agentCoordinator;
            AgentSession session = coordinator.session();
            if (session.runsOrStarts(acpSessionId)) { // starting counts: a second agent must not start (A2)
                return coordinator;
            }
        }
        return null;
    }

    /**
     * Brings forward the place, other than {@code asking}'s window, that runs agent session {@code acpSessionId}
     * live: another IDE window's AI Agent panel, or the ADE window on that chat. False when none does. A window asks
     * before it resumes a chat, so one chat is never run by two agents (two writers on one session log, two
     * transcripts; ADE review 2026-12, O1). Loads no ADE type when no ADE window was opened. FX thread.
     */
    boolean showLiveChatElsewhere(String acpSessionId, @Nullable MainController asking) {
        for (Holder holder : windows) {
            if (holder.controller() == asking) {
                continue;
            }
            AgentSession session = holder.controller().agentCoordinator.session();
            if (session.runsOrStarts(acpSessionId)) {
                focus(holder.stage);
                return true;
            }
        }
        AdeWindows a = adeWindows;
        return a != null && a.showLiveChat(acpSessionId);
    }

    /**
     * The ADE's first-run keymap question answered (smoke F4): {@code id} becomes the keymap of every window, as the
     * IDE Welcome page's choice does; {@code null} keeps the one there is. Either way it is not asked again. FX
     * thread.
     */
    void chooseKeymapFromAde(@Nullable String id) {
        Settings settings = shared.getSettings();
        settings.setKeymapChosen(true);
        if (id == null) {
            shared.saveSettings();
            broadcastSettingsApplied();
            return;
        }
        KeymapManager.whenParsed(
                () -> { // the keymaps are parsed off the FX thread (PERF-01): the switch waits
                    KeymapLayers.switchKeymap(settings, id);
                    shared.saveSettings();
                    reloadSharedKeymapParsed();
                });
    }

    /**
     * The ADE's Turn on AI (ADE review 2026-12-10, U1; adl's decision 1): AI and the AI Agent on, as the IDE's two
     * Settings switches write them, saved, and applied in every window (their AI menus and agent panels follow). FX
     * thread.
     */
    void turnOnAiFromAde() {
        Settings settings = shared.getSettings();
        settings.setAiEnabled(true);
        settings.setAgentSupport(true);
        shared.saveSettings();
        broadcastSettingsApplied();
    }

    /**
     * The ADE's switch for Editora's tools in chats ({@code agent.toggleEditoraTools}, the IDE's id): {@code
     * agentEditoraTools} flipped, saved and applied in every window. No notice: with the MCP server off the tools are
     * open to the ADE's chats alone (docs/ade-harness-wants.md, H1). Returns the switch as it is now. FX thread.
     */
    boolean toggleAgentEditoraToolsFromAde() {
        boolean on = !shared.getSettings().isAgentEditoraTools();
        setAgentEditoraToolsFromAde(on);
        return on;
    }

    /**
     * The ADE first-run card's "Editora's tools" line, as AI goes on: {@code agentEditoraTools} saved as {@code on} and
     * applied in every window. With the MCP server off the tools are open to the ADE's chats alone, so no notice is
     * asked (docs/ade-harness-wants.md, H1). A chat reads it as its agent starts. FX thread.
     */
    void setAgentEditoraToolsFromAde(boolean on) {
        Settings settings = shared.getSettings();
        if (settings.isAgentEditoraTools() == on) {
            return;
        }
        settings.setAgentEditoraTools(on);
        shared.saveSettings();
        broadcastSettingsApplied(); // every window's switch follows; off, a server kept for the chats alone stops
    }

    /**
     * The ADE's switch for {@code agentPreferEditoraTools} ({@code agent.togglePreferEditoraTools}): saved and
     * applied in every window. A Claude Code CLI chat reads it as its agent starts. Returns the switch as it is now.
     * FX thread.
     */
    boolean togglePreferEditoraToolsFromAde() {
        Settings settings = shared.getSettings();
        boolean on = !settings.isAgentPreferEditoraTools();
        settings.setAgentPreferEditoraTools(on);
        shared.saveSettings();
        broadcastSettingsApplied();
        return on;
    }

    /**
     * The ADE's {@code theme.setAppTheme}: as the IDE's picker does, the app theme {@code name} with the editor theme
     * that goes with it, saved and applied in every window and the ADE. FX thread.
     */
    void setAppThemeFromAde(String name) {
        Settings settings = shared.getSettings();
        settings.setTheme(name);
        Themes.applyAppTheme(name);
        settings.setEditorTheme(EditorThemes.defaultFor(name)); // the app theme drives the editor theme
        settings.setEditorThemeUserSet(false);
        shared.saveSettings();
        themesChanged();
    }

    /** The ADE's {@code theme.setEditorTheme}: the editor theme {@code name} only, as the IDE's picker sets it. */
    void setEditorThemeFromAde(String name) {
        Settings settings = shared.getSettings();
        settings.setEditorTheme(name);
        settings.setEditorThemeUserSet(true);
        shared.saveSettings();
        themesChanged();
    }

    /** The ADE's {@code theme.reloadUserThemes}: the user theme folders read again, then {@code done}. FX thread. */
    void reloadUserThemesFromAde(Runnable done) {
        UserThemes.reload(shared.getConfigDir(), () -> {
            for (Holder h : new ArrayList<>(windows)) {
                h.controller.settingsWindow().syncThemes();
            }
            done.run();
        });
    }

    /** A theme was picked in the ADE: every window re-applies it, and their Settings windows show it. */
    private void themesChanged() {
        broadcastSettingsApplied();
        for (Holder h : new ArrayList<>(windows)) {
            h.controller.settingsWindow().syncThemes();
        }
    }

    /** Opens {@code url} for the ADE, as a window's links do. FX thread. */
    void openUrlFromAde(String url) {
        // No host services (a test's window manager): there is no browser to open it in.
        HostServices host = hostServices;
        ExternalLinks.open(
                url, null, null, host == null ? null : host::showDocument, file -> openInIde(file, 0), status -> {});
    }

    /** The settings the ADE's own setting commands read and write ({@code ade.changeSetting}). */
    Settings settingsForAde() {
        return shared.getSettings();
    }

    /**
     * A setting changed from the ADE's palette ({@code ade.changeSetting}, W4): saved, applied in every window and the
     * ADE, and shown in every open Settings window, as a Settings row's change is. FX thread.
     */
    void settingChangedFromAde() {
        shared.saveSettings();
        broadcastSettingsApplied();
        for (Holder h : new ArrayList<>(windows)) {
            SettingsWindow open = h.controller().settingsWindow;
            if (open != null) {
                open.syncAll();
            }
        }
    }

    /** The ADE's Report a Problem, made on first use; the IDE's own window, over the ADE's (ADE UI/UX review, W7). */
    private @Nullable ReportProblemWindow adeReportProblem;

    /** The ADE's Help ▸ Report a Problem…: the IDE's Report a Problem window over {@code owner}, no IDE window needed. */
    void reportProblemFromAde(javafx.stage.Window owner) {
        ReportProblemWindow window = adeReportProblem;
        if (window == null) {
            window = ReportProblemWindow.forConfigDir(
                    shared.getConfigDir(), () -> pluginManager, shared::getSettings, this::openUrlFromAde);
            adeReportProblem = window;
        }
        window.show(owner);
    }

    /**
     * The ADE's Edit Standing Instructions (docs/ade-harness-wants.md, H2): {@value
     * com.editora.agent.StandingInstructions#FILE} in Editora's config folder, made from a short template when it is
     * not there yet (off the FX thread), then opened in the IDE window used last, or the no-project window. Every
     * session's agent gets it as its session opens or resumes. FX thread.
     */
    void editInstructionsFromAde() {
        Path file = shared.getConfigDir().resolve(com.editora.agent.StandingInstructions.FILE);
        String template = com.editora.i18n.Messages.tr("ade.instructions.template");
        Thread.ofVirtual().name("ade-instructions").start(() -> {
            createIfMissing(file, template);
            Platform.runLater(() -> openInIdeOn(null, file, 0));
        });
    }

    /** Writes {@code text} to {@code file} when there is no such file yet; a failure leaves it to the open to say. */
    static void createIfMissing(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(
                    file, text, java.nio.charset.StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE_NEW);
        } catch (java.nio.file.FileAlreadyExistsException e) {
            // kept as it is
        } catch (java.io.IOException | RuntimeException e) {
            Logger.getLogger(WindowManager.class.getName()).log(Level.FINE, "Could not make " + file, e);
        }
    }

    /**
     * The ADE's View ▸ Settings… (ADE UI/UX review 2026-12-11, W4): the Settings window of the IDE window used last, on
     * AI Agent ▸ ADE sessions. False, opening nothing, when no IDE window is open: the ADE then offers its own settings.
     * The Settings window is the IDE window's, so it is placed over that window. FX thread.
     */
    boolean showAdeSettingsFromAde() {
        Holder last = lastFocused != null ? findHolderOf(lastFocused) : focusedHolder();
        if (last == null) {
            return false;
        }
        last.controller().settingsWindow().showAdeSessions(last.stage());
        return true;
    }

    /** As {@link #showAdeSettingsFromAde}, opening an IDE window first when none is open. FX thread. */
    void showAdeSettingsInIde() {
        inIdeOn(null, mc -> mc.settingsWindow().showAdeSessions(mc.stage));
    }

    /**
     * The ADE's Quit: an IDE window's own quit when one is open (one question, asked from the ADE window, then each
     * window's unsaved files, the ADE's state saved with them), else the ADE's state saved and the app ended.
     */
    void quitFromAde() {
        AdeWindows a = adeWindows;
        Holder target = focusedHolder();
        if (target != null) {
            AdeWindow ade = a != null ? a.window() : null;
            target.controller().onQuit(ade != null && !ade.isClosed() ? ade.stage() : null);
            return;
        }
        if (a != null && !a.mayQuit()) {
            return; // the ADE's turns or terminals were kept running (round 2, K1)
        }
        saveAdeForQuit();
        Platform.exit();
    }

    /**
     * The ADE's UI zoom commands (WIN-12): the zoom of every window, saved with the settings, as the IDE's own
     * commands set it. Answers what the ADE's echo area says.
     */
    String uiZoomFromAde(int direction) {
        Settings s = shared.getSettings();
        int now = s.getUiZoom();
        int next = WindowViewModes.nextUiZoom(now, direction);
        if (next == now) {
            return WindowViewModes.uiZoomUnchanged(now, direction);
        }
        s.setUiZoom(next);
        shared.saveSettings();
        Themes.applyUiZoom(next);
        for (Holder h : windows) {
            SettingsWindow open = h.controller().settingsWindow;
            if (open != null) {
                open.syncAll(); // an open Settings window shows the new zoom
            }
        }
        return Messages.tr("status.uiZoom", next);
    }

    /** At a quit: the ADE window, if open, queues its state for the config writer, which the exit waits for. */
    private void saveAdeForQuit() {
        AdeWindows a = adeWindows;
        if (a != null) {
            a.saveForQuit();
        }
    }

    /**
     * The ADE window was closed: the ADE's browser ends with it (docs/ade-browser.md). With no IDE window open (or
     * coming), that was the last window: quit.
     */
    void adeClosed() {
        com.editora.browser.ChatBrowsers.endAll();
        if (quitsWhenWindowCloses(windows.size(), adeOpen(), restorePending())) {
            pluginManager.closeAll();
            WindowMcpSupport.stopUnowned(shared.getSettings(), true); // the server the ADE kept: no window is left
            lastWindowClosed.run();
        }
    }

    /**
     * Whether the app quits now that a window has closed: when no IDE window and no ADE window is left, and no
     * IDE window is still waiting to be built. The rule for both kinds of window (docs/ade-launch.md). Pure.
     */
    static boolean quitsWhenWindowCloses(int ideWindows, boolean adeOpen, boolean idePending) {
        return ideWindows == 0 && !adeOpen && !idePending;
    }

    /**
     * An IDE window's template list, for the ADE's New Project: it holds the running plugins' templates, which a list of
     * the ADE's own would not. Null when no IDE window is open. FX thread.
     */
    com.editora.template.@Nullable TemplateRegistry openTemplates() {
        for (Holder h : windows) {
            com.editora.template.TemplateRegistry t = h.controller().templateActions.templates;
            if (t != null) {
                return t;
            }
        }
        return null;
    }

    /**
     * How many agents a quit stops mid-turn, for the quit question: each IDE window's chat with a turn running and the
     * ADE's chats with one. Counted whether or not an IDE window is open (ADE full review 2026-12-10, L7).
     */
    int workingAgents() {
        int n = 0;
        for (Holder h : windows) {
            if (h.controller().agentCoordinator.transcript().busy()) {
                n++;
            }
        }
        AdeWindows a = adeWindows;
        return a == null ? n : n + a.working();
    }

    /** Every window's terminals that are running something, the ADE's side panes' too, for the quit question. */
    List<String> busyTerminals() {
        List<String> busy = new ArrayList<>();
        for (Holder h : windows) {
            busy.addAll(h.controller().terminalCoordinator.busyTerminals());
        }
        AdeWindows a = adeWindows;
        if (a != null) {
            busy.addAll(a.busyTerminals()); // the ADE's side-pane terminals end with the quit too (round 2, K1)
        }
        return busy;
    }

    /**
     * Runs a command that macOS's application menu or Dock asked for: Quit (WIN-13), Settings (WIN-15) or About
     * (ABOUT-01). It runs as that window's own command, in the focused window, else the one built last, so the
     * system's Quit is {@code app.quit} — one question for the quit, then each window's unsaved files — and not
     * a close request sent to every window in turn. With no window open, Quit still ends the app.
     */
    public void runFromApplicationMenu(String commandId) {
        Holder target = focusedHolder();
        if (target != null) {
            target.controller().registry.run(commandId);
        } else if ("app.quit".equals(commandId)) {
            AdeWindows a = adeWindows;
            if (a != null && !a.mayQuit()) {
                return;
            }
            saveAdeForQuit();
            Platform.exit();
        }
    }

    /** The chord the shared keymap binds to {@code commandId}, in its display notation, or {@code null}. */
    @Nullable
    String chordOf(String commandId) {
        return DebugPanelText.chordOf(keymap.displayChords()::get, commandId);
    }

    /**
     * The in-app quit path ({@code app.quit} / the toolbar Quit button / {@code C-x C-c}) ends in
     * {@code Platform.exit()} — which fires <b>no</b> {@code Stage.onCloseRequest}, so the per-window close
     * handler that prompts for unsaved buffers and persists the window's session never runs. Quitting
     * therefore used to silently discard the dirty buffers <em>and</em> the whole session (tabs, carets,
     * bounds) of every window except the one quit from.
     *
     * <p>So walk them all here: bring each to the front, let it prompt for its own dirty buffers and persist
     * its session, then dispose its services (which also kills that window's Run/build subprocesses). Any
     * window's prompt can cancel the quit.
     *
     * <p>Deliberately does <b>not</b> call {@link #onWindowClosed} — that would drain the persisted
     * open-window set (see {@link #reconcileOpenSet}), and a quit must leave every window to reopen.
     *
     * @return false if the user cancelled at some window's save prompt (the quit is off).
     */
    boolean confirmCloseAllWindows() {
        // The prompts below run nested event loops; a pending restored window must not be built under them.
        // Left paused when the quit goes ahead: the unbuilt windows keep their saved sessions and their
        // place in the open set, exactly as if they had been open.
        restorePaused = true;
        boolean confirmed = confirmAndDisposeAllWindows();
        if (!confirmed) {
            restorePaused = false;
            if (restorePending()) {
                restoreScheduler.accept(this::buildNextRestoredWindow);
            }
        }
        return confirmed;
    }

    /**
     * Asks once about the unsaved files of every window in {@code closing} when there are several (the passes that
     * follow ask about what is left); false when the quit is off.
     */
    private static boolean settleAllUnsaved(
            List<Holder> closing, Map<MainController, CloseCoordinator.ApprovalState> approvals) {
        IdentityHashMap<Holder, List<Tab>> unsaved = new IdentityHashMap<>();
        List<String> titles = new ArrayList<>();
        Holder first = null;
        for (Holder h : closing) {
            CloseCoordinator closes = h.controller().closes;
            List<Tab> tabs = closes.unsavedTabs();
            unsaved.put(h, tabs);
            titles.addAll(closes.titles(tabs));
            first = first == null && !tabs.isEmpty() ? h : first;
        }
        if (first == null) {
            return true;
        }
        if (titles.size() > 1) {
            first.stage().toFront();
            first.stage().requestFocus();
        }
        CloseCoordinator.All all = CloseCoordinator.askAboutAll(first.stage(), titles);
        if (all == CloseCoordinator.All.CANCEL) {
            return false;
        }
        for (Holder h : closing) {
            CloseCoordinator closes = h.controller().closes;
            List<Tab> tabs = unsaved.getOrDefault(h, List.of());
            CloseCoordinator.ApprovalState approval = approvals.get(h.controller());
            if (all == CloseCoordinator.All.SAVE && !closes.saveAll(tabs, null)) {
                h.stage().toFront(); // the file that could not be saved is in front there
                return false;
            }
            if (all == CloseCoordinator.All.DISCARD && approval != null) {
                closes.discardAll(tabs, approval);
            }
        }
        return true;
    }

    private boolean confirmAndDisposeAllWindows() {
        List<Holder> closing = new ArrayList<>(windows);
        IdentityHashMap<MainController, CloseCoordinator.ApprovalState> approvals = new IdentityHashMap<>();
        for (Holder holder : closing) {
            approvals.put(holder.controller(), new CloseCoordinator.ApprovalState());
        }
        if (!settleAllUnsaved(closing, approvals)) {
            return false;
        }
        // A prompt runs a nested FX event loop. While a later window is asking, an earlier window can receive
        // another edit/callback, so repeat until one complete cross-window pass required no prompts.
        while (true) {
            boolean prompted = false;
            for (Holder h : closing) {
                h.stage().toFront(); // make it obvious which window is asking about unsaved changes
                h.stage().requestFocus();
                CloseCoordinator.ApprovalState approval =
                        approvals.computeIfAbsent(h.controller(), c -> new CloseCoordinator.ApprovalState());
                // The quit: a Save picked here may be waited for (PERF-01 leaves the last save to the quit).
                CloseCoordinator.Sweep sweep = h.controller().closes.confirmSweep(approval, null);
                if (!sweep.allowed()) {
                    return false; // cancelled — the app keeps running and nothing was disposed
                }
                prompted |= sweep.prompted();
            }
            if (!prompted) {
                break;
            }
        }
        for (Holder h : closing) {
            h.controller().persistSessionForClose();
        }
        for (Holder h : closing) {
            try {
                h.controller().disposePlugins();
            } catch (RuntimeException | Error t) {
                Logger.getLogger(WindowManager.class.getName())
                        .log(Level.WARNING, "plugin disposal failed during quit", t);
            }
            try {
                h.controller().disposeWindow(); // shut this window's services + kill its subprocesses
            } catch (RuntimeException | Error t) {
                Logger.getLogger(WindowManager.class.getName())
                        .log(Level.WARNING, "disposeWindow failed during quit", t);
            }
        }
        saveAdeForQuit(); // Platform.exit fires no close request: the ADE window keeps its state here
        pluginManager.closeAll();
        projectServices.closeAll(); // the folder services agent sessions held: their servers stop with the app
        List<WindowlessMcpBridge> bridges;
        synchronized (windowlessBridges) {
            bridges = List.copyOf(windowlessBridges.values());
            windowlessBridges.clear();
        }
        bridges.forEach(WindowlessMcpBridge::close);
        return true;
    }

    /**
     * Persists the set of currently-open windows as the restore set. Debounced (see {@link #openSetReconcile})
     * so a burst of closes settles to a single write, and — crucially — so it cannot run <em>during</em> a
     * quit. The two ends:
     *
     * <ul>
     *   <li><b>A genuine single-window close</b> (the app keeps running) outlives the debounce, which then
     *       persists the reduced live set, so the closed window is forgotten and won't reopen.
     *   <li><b>A quit</b> (Cmd-Q / OS quit fires every window's close handler in one fast burst; {@code
     *       app.quit} uses {@code Platform.exit()} and fires none) terminates the JVM before the debounce
     *       timer elapses — so the reduced set is never written and the full pre-quit set stays on disk,
     *       reopening every window next launch.
     * </ul>
     *
     * The guard against an empty live set is belt-and-suspenders for the unlikely case the timer does fire
     * after the last window closed: we persist nothing rather than an empty set.
     */
    private void reconcileOpenSet() {
        if (singleWindowSession) {
            return; // --single-window: never rewrite the saved set from this one-window session
        }
        if (windows.isEmpty()) {
            return; // quitting — keep the pre-quit open set so it's all restored next launch
        }
        if (restorePending()) {
            // The live set is not the open set yet: writing it now would forget every window still waiting
            // to be built. Try again once they exist.
            openSetReconcile.playFromStart();
            return;
        }
        List<String> keys = new ArrayList<>();
        for (Holder h : windows) {
            if (transientWindows.contains(h.key)) {
                continue; // a file-manager launch's window; see transientWindows
            }
            keys.add(h.key);
        }
        if (keys.isEmpty()) {
            return; // only transient windows are live — leave the saved layout as it is
        }
        projects().setOpenWindows(keys);
        projects().save();
    }

    /**
     * Programmatically closes {@code controller}'s window (the "Close Project" command). Returns
     * {@code true} if it closed (or wasn't tracked), {@code false} if the user cancelled the save prompt.
     */
    public boolean requestClose(MainController controller) {
        for (Holder h : windows) {
            if (h.controller == controller) {
                if (!controller.closeWindowProgrammatically()) {
                    return false; // user cancelled
                }
                onWindowClosed(controller);
                h.stage.close();
                return true;
            }
        }
        return true;
    }

    /** The window whose project folder is {@code root}, or null when none is open. FX thread. */
    public @Nullable MainController controllerFor(Path root) {
        Path want = root.toAbsolutePath().normalize();
        for (Holder h : List.copyOf(windows)) {
            Path at = h.controller() == null ? null : h.controller().projectRoot();
            if (at != null && at.toAbsolutePath().normalize().equals(want)) {
                return h.controller();
            }
        }
        return null;
    }

    /**
     * Closes the window whose project folder is {@code root}, if one is open; false when the user cancelled its
     * save question (true when there was none).
     */
    public boolean closeWindowFor(Path root) {
        Path want = root.toAbsolutePath().normalize();
        for (Holder h : List.copyOf(windows)) {
            Path at = h.controller() == null ? null : h.controller().projectRoot();
            if (at != null && at.toAbsolutePath().normalize().equals(want)) {
                return requestClose(h.controller());
            }
        }
        return true;
    }

    /**
     * Closes the window for {@code projectKey} if one is open (used before deleting a project). Returns
     * {@code true} if there was no open window or it closed; {@code false} if the user cancelled.
     */
    public boolean closeWindowForKey(String projectKey) {
        Holder h = findHolder(projectKey == null ? "" : projectKey);
        return h == null || requestClose(h.controller);
    }

    /** Re-applies view settings + the editor theme to every open window (after a Settings change). */
    public void broadcastSettingsApplied() {
        broadcastSettingsApplied(null);
    }

    /**
     * As {@link #broadcastSettingsApplied()}, for a change made in {@code origin}'s Settings window: every
     * other window's Settings window, if open, re-reads its controls too. Left showing the old values, its
     * next edit of any stale control would write that value back over this change.
     */
    public void broadcastSettingsApplied(@Nullable MainController origin) {
        settingsRebroadcast.stop(); // every window is about to apply everything, pending changes included
        settingsChangePending = false;
        settingsSync.settingsChanged(); // e.g. "Reset to defaults" switched sync off
        Settings settings = shared.getSettings();
        for (Holder h : new ArrayList<>(windows)) {
            h.controller.reapplyAfterSharedSettingsChange(settings);
            if (origin != null && h.controller != origin) {
                h.controller.settingsWindow().syncAll();
            }
        }
        MacAppMenu.refresh(); // Settings' chord in macOS's application menu follows the keymap (WIN-15)
        AdeWindows ade = adeWindows;
        if (ade != null) {
            ade.settingsApplied(); // the ADE window's menu, palette and tooltips follow the keymap and theme too
        }
        WindowMcpSupport.stopUnowned(settings, false); // MCP turned off: the server the ADE started stops too
        shared.markSettingsApplied();
    }

    /** Whether {@code file} is the shared {@code settings.json}. */
    public boolean isSettingsFile(Path file) {
        Path settings = shared.getSettingsFile();
        // A remote (SFTP) path is never the local settings file, and its equals() throws ProviderMismatchException
        // when handed a path of another provider, so compare only paths of the same file system.
        if (file.getFileSystem() != settings.getFileSystem()) {
            return false;
        }
        return file.toAbsolutePath()
                .normalize()
                .equals(settings.toAbsolutePath().normalize());
    }

    /**
     * {@code settings.json} was saved in an editor tab: re-reads it into the shared settings and applies it in
     * every window (theme, keymap, view settings, open Settings windows), then hands {@code status} the status
     * line saying so. The file is read and parsed off the FX thread (PERF-01, Pauta 6.2.0); the rest runs here
     * when it lands.
     */
    public void settingsFileSaved(Consumer<String> status) {
        shared.reloadSettings(issues -> status.accept(applyReloadedSettings(issues)));
    }

    /** Whether {@code file} is the user's {@code languages.json}, {@code language-servers.json} or one of their grammars. */
    public boolean isUserLanguageFile(Path file) {
        return UserLanguageFiles.isUserLanguageFile(shared.getConfigDir(), file);
    }

    /**
     * Reads the user's languages and language servers again (off the FX thread), installs them, and has every window
     * re-read its files' languages and restart what changed; hands {@code status} the line saying so, with what was
     * refused.
     */
    public void userLanguageFileSaved(Consumer<String> status) {
        Path configDir = shared.getConfigDir();
        OffFx.then(
                "user-languages-reload",
                () -> {
                    UserLanguageFiles.Loaded loaded = UserLanguageFiles.read(configDir);
                    UserLanguageFiles.install(loaded);
                    return loaded;
                },
                answer -> {
                    UserLanguageFiles.Loaded loaded = answer.value();
                    if (loaded == null) {
                        status.accept(Messages.tr("status.userLanguages.failed", answer.why()));
                        return;
                    }
                    for (Holder h : new ArrayList<>(windows)) {
                        h.controller().userLanguagesChanged();
                    }
                    status.accept(
                            loaded.problems().isEmpty()
                                    ? Messages.tr("status.userLanguages.reloaded")
                                    : Messages.tr(
                                            "status.userLanguages.problems", String.join("; ", loaded.problems())));
                });
    }

    /**
     * The OS switched between light and dark, or Windows' high-contrast mode went on or off (ICON-16, ACC-09).
     * When that changes the theme the app theme or the editor theme gives ("System", or any theme while high
     * contrast is on), the app theme is applied again and every window re-applies its editor theme.
     */
    void systemAppearanceChanged(SystemTheme.Appearance before, SystemTheme.Appearance after) {
        Settings settings = shared.getSettings();
        if (!Themes.followSystem(settings.getTheme(), settings.getEditorTheme(), before, after)) {
            return;
        }
        broadcastSettingsApplied(); // no setting changed, so each window re-applies everything, its editor theme too
        for (Holder h : new ArrayList<>(windows)) {
            h.controller().settingsWindow().syncThemes(); // the preview follows
        }
    }

    /** Applies settings just re-read everywhere; returns the status line saying so. */
    String applyReloadedSettings(@Nullable List<SettingsFileCheck.Issue> issues) {
        if (issues == null) {
            return Messages.tr("status.settings.reloadFailed");
        }
        Themes.applyUiZoom(shared.getSettings().getUiZoom());
        Themes.applyAppTheme(shared.getSettings().getTheme());
        reloadSharedKeymap(); // rebuilds the keymap the file may name, and re-applies everything everywhere
        for (Holder h : new ArrayList<>(windows)) {
            h.controller().settingsWindow().syncAll();
        }
        return issues.isEmpty()
                ? Messages.tr("status.settings.reloaded")
                : Messages.tr("status.settings.reloadedIssues", issues.size());
    }

    /**
     * A window saved preferences that the other windows have not applied — the change came from a palette
     * command or key binding, which applies it only in its own window. Schedules the others to catch up.
     */
    private void onSharedSettingsChanged(@Nullable ConfigManager changer) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> onSharedSettingsChanged(changer));
            return;
        }
        // Who made it was decided at the save (setSettingsChanger), when the windows' pending saves still said.
        ConfigManager origin = changer;
        if (!settingsChangePending) {
            settingsChangePending = true;
            settingsChangeOrigin = origin;
            settingsChangeFromSeveral = origin == null;
        } else if (origin != settingsChangeOrigin) {
            settingsChangeFromSeveral = true;
        }
        settingsRebroadcast.playFromStart();
    }

    /**
     * The window that made the change a save by {@code saver} just carried, or {@code null} when that can't
     * be told. Preferences are one shared object serialized at save time, so the first save after a change
     * carries it <em>whichever</em> window saves. The window that made the change always requests a save in
     * the same step, so the saver is that window only if no other window has a save waiting: with one
     * waiting, the saver may merely have saved first (its own save was queued before the command ran in the
     * other window), and skipping it would leave it on the old preferences for good.
     */
    private @Nullable ConfigManager changerOf(@Nullable ConfigManager saver) {
        if (saver == null) {
            return null;
        }
        for (Holder h : windows) {
            if (h.config() != saver && h.controller().saveRequestPending()) {
                return null;
            }
        }
        return saver;
    }

    /**
     * Runs a pending cross-window re-apply now: every window except the one that made the change re-applies
     * the shared preferences and refreshes its Settings window. A no-op when nothing is pending. Also the
     * seam tests use instead of waiting out the delay.
     */
    void flushPendingSettingsBroadcast() {
        settingsRebroadcast.stop();
        if (!settingsChangePending) {
            return;
        }
        settingsChangePending = false;
        ConfigManager skip = settingsChangeFromSeveral ? null : settingsChangeOrigin;
        settingsChangeOrigin = null;
        Settings settings = shared.getSettings();
        for (Holder h : new ArrayList<>(windows)) {
            if (h.config() != skip && h.stage().isShowing()) { // a window closed while this was pending is left alone
                h.controller().reapplyAfterSharedSettingsChange(settings);
                h.controller().settingsWindow().syncAll();
            }
        }
    }

    /**
     * Refreshes every window's recent-files menu and search-history dropdown from the shared lists, once per
     * pulse: restoring a session adds a recent file per opened tab, and each refresh rebuilds a menu in every
     * window.
     */
    private void scheduleSharedHistoryBroadcast() {
        if (sharedHistoryBroadcastQueued) {
            return;
        }
        sharedHistoryBroadcastQueued = true;
        Platform.runLater(() -> {
            sharedHistoryBroadcastQueued = false;
            for (Holder h : new ArrayList<>(windows)) {
                if (h.stage().isShowing()) {
                    h.controller().sharedHistoryChanged();
                }
            }
        });
    }

    private boolean localHistoryBroadcastQueued;
    /** The one window whose changes the queued broadcast carries; {@code null} once a second one made some. */
    private @Nullable MainController localHistoryOrigin;

    /** An ADE chat filed a Local History copy: every IDE window showing history refreshes. FX thread. */
    void localHistoryChangedFromAde() {
        for (Holder h : new ArrayList<>(windows)) {
            if (h.stage().isShowing()) {
                h.controller().localHistoryChanged();
            }
        }
    }

    /**
     * Local History's index is one shared object, and each window's panel lists a file from it. A window that
     * changed it (a save recorded, a label, a purge, a rename, the retention sweep) refreshes its own panel;
     * the others went on showing rows that were no longer there — or not the newest — until their tab was
     * switched. Refreshes them, once per pulse.
     */
    void localHistoryChanged(@Nullable MainController origin) {
        if (localHistoryBroadcastQueued) {
            if (origin != localHistoryOrigin) {
                localHistoryOrigin = null;
            }
            return;
        }
        localHistoryBroadcastQueued = true;
        localHistoryOrigin = origin;
        Platform.runLater(() -> {
            MainController changedBy = localHistoryOrigin;
            localHistoryBroadcastQueued = false;
            localHistoryOrigin = null;
            for (Holder h : new ArrayList<>(windows)) {
                if (h.controller() != changedBy && h.stage().isShowing()) {
                    h.controller().localHistoryChanged();
                }
            }
        });
    }

    /** A window saved, renamed or deleted a macro: every window follows, and settings sync sends it soon. */
    public void broadcastMacrosChanged() {
        if (shared.getSettings().isSyncMacros()) {
            settingsSync.markDirty();
        }
        registerSavedMacros();
    }

    /** Re-registers the synthetic {@code macro.run.*} commands in every window after the saved set changed. */
    void registerSavedMacros() {
        for (Holder h : new ArrayList<>(windows)) {
            h.controller.refreshSavedMacroCommands();
        }
    }

    /** A user snippet file changed in {@code origin}'s window: every other window drops its snippet cache. */
    public void broadcastSnippetsChanged(@Nullable MainController origin) {
        if (origin != null) {
            settingsSync.markDirty(); // a window changed a snippet (null: a sync brought it)
        }
        for (Holder h : new ArrayList<>(windows)) {
            if (h.controller != origin) {
                h.controller.snippetCoordinator().changedElsewhere();
            }
        }
    }

    /** Re-runs the spell pass over every window's tabs after the shared user dictionary changed (a word added
     *  via "Add to Dictionary"), so another window's stale squiggles on that word clear immediately (#443). */
    public void broadcastUserDictionaryChanged() {
        settingsSync.markDirty();
        for (Holder h : new ArrayList<>(windows)) {
            h.controller.refreshSpellAllTabs();
        }
    }

    /**
     * A folder-trust decision changed (granted or revoked, here or in Settings). Each window re-resolves the
     * project overrides it may honour: revoking only edited the trust store, so a manager configured while
     * the folder was trusted kept launching the project-supplied command.
     */
    public void broadcastTrustChanged() {
        for (Holder h : new ArrayList<>(windows)) {
            h.controller.trustChanged();
        }
    }

    /**
     * {@code origin} (null: an ADE chat's folder debugger) rewrote a file's notes, bookmarks or breakpoints. Each window holds its own buffer for a
     * file and each buffer its own copy of those marks, so every other window re-reads the store: a buffer
     * left with a stale copy showed marks that were gone and wrote them back over the other window's.
     */
    void broadcastMarksChanged(@Nullable MainController origin, MarkMerge.Change change) {
        for (Holder h : new ArrayList<>(windows)) {
            if (h.controller != origin) {
                h.controller.marksChangedElsewhere(change);
            }
        }
        for (Consumer<MarkMerge.Change> listener : markListeners) {
            listener.accept(change); // a folder debugger with a live session (docs/ade-debugger.md §2c)
        }
    }

    /** What hears {@link #broadcastMarksChanged} besides the windows: live folder debuggers. */
    private final List<Consumer<MarkMerge.Change>> markListeners = new CopyOnWriteArrayList<>();

    /** Has {@code listener} hear every change of notes, bookmarks or breakpoints (FX thread); the handle stops it. */
    Runnable listenMarks(Consumer<MarkMerge.Change> listener) {
        markListeners.add(listener);
        return () -> markListeners.remove(listener);
    }

    /** Re-registers the synthetic {@code externalTool.run.*} commands in every window after the set changed. */
    public void broadcastExternalToolsChanged() {
        for (Holder h : new ArrayList<>(windows)) {
            h.controller.refreshExternalToolCommands();
        }
    }

    /**
     * Rebuilds the shared keymap from scratch — base keymap ({@code Settings.keymap}, with the macOS
     * {@code .mac} variant when present) → user overrides → enabled plugins' keymap overrides → the user's
     * own bindings again, so a plugin cannot take back a chord the user bound (see {@link KeymapLayers}) —
     * the same result the startup order in {@code PluginCoordinator.applyPlugins} produces. The {@code KeymapManager} is a
     * single instance shared by every window's {@link KeyDispatcher}, so this switches the active keymap
     * live across all windows with no restart; a broadcast refreshes keymap-derived UI. A stale mid-chord
     * prefix in any dispatcher self-cancels on the next key, so no explicit reset is needed.
     */
    public void reloadSharedKeymap() {
        // Every bundled keymap is parsed off the FX thread first (PERF-01, Pauta 6.2.0): at once after the launch's
        // warm-up, else when it lands.
        KeymapManager.whenParsed(this::reloadSharedKeymapParsed);
    }

    private void reloadSharedKeymapParsed() {
        Settings settings = shared.getSettings();
        List<Map<String, String>> pluginKeymaps =
                KeymapLayers.pluginKeymaps(settings, pluginManager, KeymapManager.resolveName(settings.getKeymap()));
        KeymapLayers.rebuild(keymap, settings, pluginKeymaps);
        settingsSync.keymapReloaded(); // a changed key binding is synced like a changed snippet
        broadcastSettingsApplied();
        // Every open Settings window shows the keymap: its combo, the shortcut list, the chord chips and the
        // Macros key-binding row. The window that made the change refreshes itself; the others are told here.
        for (Holder h : new ArrayList<>(windows)) {
            h.controller().settingsWindow().syncKeymap();
        }
        Holder focused = focusedHolder();
        reportUnknownKeymap(focused != null ? focused.controller() : null);
    }

    /**
     * Tells the user — once per bad value — that {@code Settings.keymap} names no bundled keymap and the
     * default is in use instead. The setting itself is left as written: it may be a typo the user will fix,
     * or a keymap a newer build provides. Reported as an error so it stays in the message log, since the
     * startup status echo is overwritten almost immediately.
     */
    private void reportUnknownKeymap(@Nullable MainController controller) {
        if (controller == null) {
            return; // no window to tell yet; the name stays pending for the next one
        }
        String unknown = keymap.takeUnknownName();
        if (unknown != null) {
            controller.setError(
                    Messages.tr("status.keymap.unknown", unknown, KeymapManager.displayName(keymap.activeName())));
        }
    }

    // --- window construction (extracted from App.start) ---

    private Stage buildWindow(
            String key,
            @Nullable Project project,
            @Nullable Path stateFile,
            List<MainController.OpenTarget> targets,
            boolean zen,
            boolean expert,
            @Nullable String newFile,
            boolean simple) {
        return buildWindow(key, project, stateFile, targets, zen, expert, newFile, simple, null);
    }

    private Stage buildWindow(
            String key,
            @Nullable Project project,
            @Nullable Path stateFile,
            List<MainController.OpenTarget> targets,
            boolean zen,
            boolean expert,
            @Nullable String newFile,
            boolean simple,
            @Nullable DiffUiRequest diffUi) {
        try {
            Stage stage = primaryStage != null ? primaryStage : new Stage();
            primaryStage = null; // only the first window reuses the JavaFX primary stage
            // Before anything else touches the stage: initStyle throws once a stage has been shown, and
            // this is read per window at construction, which is why the setting applies on restart.
            if (!decoratedForTest && ExtendedWindow.enabled(shared.getSettings().isExtendedWindow(), Os.current())) {
                try {
                    stage.initStyle(StageStyle.EXTENDED);
                } catch (RuntimeException e) {
                    // A window is not something a chrome preference gets to prevent. Fall back to a
                    // decorated one if the platform rejects extended decorations despite the OS gate.
                    Logger.getLogger(WindowManager.class.getName())
                            .log(Level.WARNING, "Extended window unavailable; using a decorated window", e);
                }
            }
            CommandRegistry registry = new CommandRegistry();
            // A no-project window normally uses the default workspace-state.json (stateFile null); a project
            // OR an extra "untitled" no-project window passes its own session file so windows never clobber.
            ConfigManager config = readForBuild; // read off the FX thread by openWhenRead, or fresh
            readForBuild = null;
            if (config == null) {
                config = stateFile == null ? takeBootstrapConfig() : takeBootstrapProjectConfig(stateFile);
            }
            if (config == null) {
                // A restored window's (or --single-window's), read while the windows before it painted.
                config = takeReadAhead(
                        stateFile != null ? stateFile : new ConfigManager(shared).getWorkspaceStateFile());
            }
            if (config == null) {
                // Every window the app builds has its session read off the FX thread first (PERF-01, Pauta 6.2.0);
                // only a test's own window is built from a read made here.
                if (!sessionReadInPlaceForTest) {
                    throw new IllegalStateException("the session of window '" + key + "' was not read");
                }
                BlockingSites.enter(SESSION_READ_IN_PLACE_SITE);
                config = stateFile == null ? new ConfigManager(shared) : new ConfigManager(shared, stateFile);
                config.setWorkspaceStateFile(config.getWorkspaceStateFile()); // load this window's session
            }

            // The first window is built from main.fxml, which start-up may read; every later window from MainView,
            // its copy in code, so no window after the first parses XML on the FX thread (PERF-01, Pauta 6.2.0).
            MainController controller;
            BorderPane root;
            if (FIRST_FRAME_BUILT.compareAndSet(false, true)) {
                FXMLLoader loader = new FXMLLoader(WindowManager.class.getResource("main.fxml"));
                // Set the classloader explicitly: FXMLLoader otherwise falls back to the FX thread's context
                // classloader, which is non-null at launch but can become null later.
                loader.setClassLoader(WindowManager.class.getClassLoader());
                root = loader.load(new ByteArrayInputStream(mainFxml()));
                controller = loader.getController();
            } else {
                controller = new MainController();
                root = MainView.build(controller);
            }
            Startup.mark(Startup.FXML_LOADED);
            controller.setPluginManager(pluginManager); // before init: applyPlugins() runs inside init
            controller.init(stage, config, registry, keymap);
            builtForTest.accept(controller);
            Startup.mark(Startup.CONTROLLER_INIT);
            controller.setHostServices(hostServices);
            controller.setWindowContext(this, project);

            StackPane sceneRoot = new StackPane(root);
            if (RenderPipeline.softwareFallback()) {
                sceneRoot.getStyleClass().add(RenderPipeline.SOFTWARE_STYLE); // app.css: no popup shadows to redraw
            }
            controller.installZenOverlay(sceneRoot);
            controller.installPrefixHint(sceneRoot);
            Scene scene = new Scene(sceneRoot, UiZoom.px(1000), UiZoom.px(700));
            Settings settings = shared.getSettings();
            scene.setFill(Themes.backgroundFor(settings.getTheme()));
            scene.getStylesheets()
                    .addAll(
                            UiZoom.sheet(WindowManager.class
                                    .getResource("/com/editora/styles/app.css")
                                    .toExternalForm()),
                            UiZoom.sheet(WindowManager.class
                                    .getResource("/com/editora/styles/syntax.css")
                                    .toExternalForm()));

            KeyDispatcher keyDispatcher = new KeyDispatcher(registry, keymap, controller::setStatus);
            keyDispatcher.install(scene);
            controller.setKeyDispatcher(keyDispatcher);

            scene.addEventFilter(ScrollEvent.SCROLL, e -> {
                if (e.isControlDown() && e.getDeltaY() != 0) {
                    controller.zoomFromWheel(e);
                    e.consume();
                }
            });

            boolean secondary = !windows.isEmpty(); // another window is already open
            stage.setScene(scene);
            stage.setTitle("Editora");
            loadAppIcons(stage);
            controller.applyEditorTheme(settings.getEditorTheme());
            // --simple / --zen / --expert BEFORE show(): these only shape chrome, so applying them here makes
            // the very first frame correct. They used to ride the deferred CLI-target runnable, which fires
            // only after the pulse-paced session restore — so the window appeared in full chrome and then
            // visibly stripped itself, a flash that grew with the number of restored files. Must stay after
            // init() (which runs toolWindows.restore(), whose state a focus mode stashes) and after
            // setWindowContext (which selects this window's session).
            controller.applyStartupChrome(zen, expert, simple, diffUi != null);
            // Don't bury a secondary window full-screen on top of an existing one: it opens at its normal
            // (cascadable) bounds. (Projects carried identical saved bounds — incl. maximized — from the
            // single-window era, so otherwise every project window stacks exactly.)
            restoreWindowBounds(stage, config.getWorkspaceState(), !secondary, Os.isMac());
            Startup.mark(Startup.WINDOW_BUILT);
            stage.show();
            Startup.mark(Startup.WINDOW_SHOWN);
            if (!secondary && AfterFirstPaint.held()) {
                // The held startup probes are normally let go by the frame after the first content lands
                // (FileWorkflowCoordinator.firstPainted). A window that never loads content that way — the
                // standalone diff, a failed restore — must not hold them forever.
                PauseTransition fallback = new PauseTransition(FIRST_PAINT_FALLBACK);
                fallback.setOnFinished(e -> AfterFirstPaint.release());
                fallback.play();
            }
            // AOT-cache training hook (build-time only; see the dist profile in pom.xml). When
            // -Deditora.aotTrainExit is set, render the first window then exit, so a -XX:AOTCacheOutput
            // training run captures the real GUI startup classes (JavaFX scene/controls/CSS, the editor,
            // highlighting) — which a headless run can't — then terminates cleanly. The short settle
            // lets the initial layout + syntax highlight run so those classes are archived too. Inert
            // (zero cost) in every normal launch since the property is never set at runtime.
            if (System.getProperty("editora.aotTrainExit") != null) {
                Thread t = new Thread(
                        () -> {
                            try {
                                Thread.sleep(2500);
                            } catch (InterruptedException ignored) {
                                // cut short: exit now all the same, the training run is over either way
                            }
                            System.exit(0);
                        },
                        "aot-train-exit");
                t.setDaemon(true);
                t.start();
            }
            // Offset a new window so it doesn't land exactly on top of an existing one, then bring it
            // to the front so it's clearly a separate window rather than an in-place swap.
            cascadeIfOverlapping(stage);
            focus(stage);

            windows.add(new Holder(key, stage, controller, config));
            launchWaits.changed(); // a tab it was built with may be what a terminal waits for
            AdeWindows adeOpen = adeWindows;
            if (adeOpen != null) {
                adeOpen.ideWindowsChanged(); // the ADE's sidebar shows this window's project in use (P7)
            }
            controller.statusBar().setSyncProblem(settingsSync.state().phase() == SettingsSync.Phase.PROBLEM);
            if (windows.size() == 2) {
                // From here a preference changed in one window has another window to reach. Both reflect the
                // current preferences right now (this one was just built from them), so this is the baseline
                // later saves are compared against. A single window needs no detection at all.
                shared.markSettingsApplied();
            }
            if (diffUi != null) {
                controller.startupDiffUi(diffUi.left(), diffUi.right());
            } else {
                controller.startup(null, targets, newFile, noSession); // chrome flags already applied, pre-show()
            }
            reportUnknownKeymap(controller);
            reportConfigLoadProblems(controller);
            reportSoftwareRendering(controller);
            return stage;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to build a window for project '" + key + "'", e);
        }
    }

    /**
     * Visible for tests (the headless-FX harness): build a real, no-project ("global") window through the
     * normal {@link #buildWindow} path and return its controller, so {@code ui/} tests can assert real
     * controller behaviour (Zen/chrome/tab lifecycle) without an {@code Application} launch. Mirrors a
     * default global window: no project, default session file, no Zen/Simple/new-file. See {@code
     * FxWindowFixture} and the Tests note in CLAUDE.md.
     */
    MainController buildWindowForTest() {
        return buildWindowForTest(false, false, false);
    }

    /** As {@link #buildWindowForTest()}, with the session-only CLI chrome flags ({@code --zen}/{@code --expert}/
     *  {@code --simple}) — so a test can check the window's <em>first frame</em>, not its settled state. */
    MainController buildWindowForTest(boolean zen, boolean expert, boolean simple) {
        return buildWindowForTest(zen, expert, simple, List.of());
    }

    /** As above, with command-line {@code FILE} targets — so a test can check that the requested file is the
     *  one on screen from the first frame, ahead of whatever the session restores. */
    MainController buildWindowForTest(
            boolean zen, boolean expert, boolean simple, List<MainController.OpenTarget> targets) {
        return buildWindowForTest(zen, expert, simple, targets, false);
    }

    /** As above, with {@code --no-session} — the saved session's files are not restored. */
    MainController buildWindowForTest(
            boolean zen, boolean expert, boolean simple, List<MainController.OpenTarget> targets, boolean noSession) {
        this.noSession = noSession;
        sessionReadInPlaceForTest = true;
        try {
            buildWindow("", null, null, targets, zen, expert, null, simple);
        } finally {
            sessionReadInPlaceForTest = false;
        }
        return windows.get(windows.size() - 1).controller();
    }

    /** Builds the production standalone-diff path for headless JavaFX tests. */
    MainController buildDiffWindowForTest(DiffUiRequest request) {
        this.noSession = true;
        sessionReadInPlaceForTest = true;
        try {
            buildWindow("", null, null, List.of(), false, false, null, false, request);
        } finally {
            sessionReadInPlaceForTest = false;
        }
        return windows.get(windows.size() - 1).controller();
    }

    /** {@link com.editora.perf.BlockingSites} name of a session read on the calling thread: a test's window only. */
    static final String SESSION_READ_IN_PLACE_SITE = "WindowManager.sessionReadInPlace";

    /** TEST SEAM — set while a test's own window is built from a session read in place. */
    private boolean sessionReadInPlaceForTest;

    // --- helpers ---

    /**
     * Nudges {@code stage} down-right by a cascade step while its top-left would land on an already-open
     * window, so a newly-opened project window is visibly separate instead of stacking exactly on top.
     * Runs after {@code show()} so the bounds are realized. No-op for the first window / a maximized one.
     */
    private void cascadeIfOverlapping(Stage stage) {
        if (windows.isEmpty() || stage.isMaximized()) {
            return;
        }
        final double step = 32;
        double x = stage.getX();
        double y = stage.getY();
        if (Double.isNaN(x) || Double.isNaN(y)) {
            return;
        }
        int guard = 0;
        while (guard++ < 25 && overlapsExisting(stage, x, y, step)) {
            x += step;
            y += step;
        }
        Rectangle2D vis = visualBoundsFor(x, y);
        if (x + stage.getWidth() > vis.getMaxX() || y + stage.getHeight() > vis.getMaxY()) {
            x = vis.getMinX() + step; // cascaded off-screen — wrap back near the top-left
            y = vis.getMinY() + step;
        }
        stage.setX(x);
        stage.setY(y);
    }

    private boolean overlapsExisting(Stage stage, double x, double y, double step) {
        for (Holder h : windows) {
            if (h.stage == stage || !h.stage.isShowing()) {
                continue;
            }
            if (Math.abs(h.stage.getX() - x) < step && Math.abs(h.stage.getY() - y) < step) {
                return true;
            }
        }
        return false;
    }

    private static Rectangle2D visualBoundsFor(double x, double y) {
        var screens = Screen.getScreensForRectangle(x, y, 1, 1);
        Screen screen = screens.isEmpty() ? Screen.getPrimary() : screens.get(0);
        return screen.getVisualBounds();
    }

    /**
     * Deletes {@code windows/<uuid>.json} session files for untitled windows that are no longer in the
     * open set (i.e. closed in a previous session) — so they don't accumulate. Best-effort; a missing dir
     * or an unreadable file is ignored. Run once at launch against the set being restored.
     *
     * <p>Not when the projects index failed to load, or a copy of one that did is still kept
     * ({@link ProjectManager#openSetIsComplete()}): the open set is then the empty default, not "every
     * untitled window was closed", and sweeping against it deleted every untitled window's tabs, layout and
     * run configurations because {@code projects.json} was zero-length, truncated or written by a newer build.
     */
    private void gcOrphanWindowSessions(Collection<String> openKeys) {
        ProjectManager pm = projects();
        Path dir = windowsDir();
        Set<String> keys = Set.copyOf(openKeys);
        // The check for a set-aside index, the listing and the deletes are disk I/O with nothing on screen
        // waiting for them: a virtual thread, off the FX thread the first frame is about to be painted on. The
        // set is decided here, now.
        sessionGc = CompletableFuture.runAsync(
                () -> {
                    if (pm.openSetIsComplete()) {
                        sweepOrphanSessions(dir, keys);
                    }
                },
                r -> Thread.ofVirtual().name("session-gc").start(r));
    }

    /** The launch-time sweep in flight — a test joins it; already complete when nothing was swept. */
    CompletableFuture<Void> sessionGc = CompletableFuture.completedFuture(null);

    /** The sweep itself; {@code openKeys} is the restore set as it was when the launch decided it. */
    private static void sweepOrphanSessions(Path dir, Set<String> openKeys) {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (var stream = Files.list(dir)) {
            List<Path> files = stream.toList();
            List<String> names =
                    files.stream().map(p -> p.getFileName().toString()).toList();
            Set<String> orphans = WindowKeys.orphanSessionFiles(openKeys, names);
            for (Path p : files) {
                if (orphans.contains(p.getFileName().toString())) {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignored) {
                        // leave it; a later launch retries
                    }
                }
            }
        } catch (IOException ignored) {
            // best-effort cleanup
        }
    }

    private @Nullable Project findProject(String id) {
        return projects().byId(id); // a temporary project's window is found too (K5)
    }

    private @Nullable Holder findHolder(@Nullable String key) {
        for (Holder h : windows) {
            if (h.key.equals(key)) {
                return h;
            }
        }
        return null;
    }

    private void focusKey(@Nullable String key) {
        Holder h = findHolder(key);
        if (h != null) {
            focus(h.stage);
        }
    }

    private static void focus(Stage stage) {
        if (stage.isIconified()) {
            stage.setIconified(false);
        }
        stage.toFront();
        stage.requestFocus();
    }

    /**
     * Brings the editor forward for a launch that carried nothing to open — the launcher clicked again, or
     * {@code editora} run with no file while it is already running. That launch is handed to this process
     * instead of starting a second one on the same configuration ({@code App.shouldForwardLaunch}); showing
     * the window the user last worked in is all it asks for.
     */
    public void presentForExternalLaunch() {
        if (restorePending()) {
            deferredExternalLaunches.add(this::presentForExternalLaunch);
            return;
        }
        Holder target = focusedHolder();
        if (target == null) {
            openOrFocusGlobal();
            target = focusedHolder();
        }
        if (target != null) {
            presentForExternalLaunch(target.stage());
        }
    }

    /** How long the window is pinned above others while the compositor settles the raise; see below. */
    private static final Duration EXTERNAL_RAISE_PIN = Duration.millis(300);

    /**
     * Brings a window forward for a launch that arrived from <em>outside</em> the app — a file-manager click
     * handed over by {@code ipc.SingleInstance}, or an OS open-files event.
     *
     * <p>{@link #focus} alone is not enough here, and the reason is the compositor rather than JavaFX. When a
     * file manager launches a <b>new</b> process it hands it an activation token
     * ({@code XDG_ACTIVATION_TOKEN} / {@code DESKTOP_STARTUP_ID}), so the window that process maps counts as
     * user-initiated and is focused. A forwarded launch breaks that chain: the token goes to the forwarder,
     * which delivers its files and exits <em>without ever mapping a window</em>, while the process that does
     * own the window is an older one the user has not touched recently. Its {@code toFront()} is then an
     * unsolicited focus request from a background application, and GNOME/Mutter refuses it — raising
     * {@code _NET_WM_STATE_DEMANDS_ATTENTION} instead, which is the "click to bring it forward" notification,
     * with the window still sitting under the file manager.
     *
     * <p>The workaround asks for something the compositor does not arbitrate: {@code alwaysOnTop} maps to
     * {@code _NET_WM_STATE_ABOVE}, a window <em>state</em> rather than a focus request, so it is honoured from
     * a background app. Pinning briefly puts the window physically in front, then it is released so it does
     * not stay above everything else. {@code toFront}/{@code requestFocus} are still issued, because where
     * they are permitted (macOS, and X11 sessions that allow it) they additionally give keyboard focus, which
     * the ABOVE state alone does not.
     *
     * <p>Scoped deliberately to externally-delivered launches. Internal callers (switching project windows,
     * {@code focusKey}) run while Editora is already the active application, where a plain focus request is
     * granted and pinning a window above every other app would be an unpleasant surprise.
     */
    private static void presentForExternalLaunch(Stage stage) {
        focus(stage);
        try {
            stage.setAlwaysOnTop(true);
            PauseTransition release = new PauseTransition(EXTERNAL_RAISE_PIN);
            // Unconditionally cleared: a window left permanently above every other application would be a
            // far worse bug than the one this fixes.
            release.setOnFinished(e -> stage.setAlwaysOnTop(false));
            release.play();
        } catch (RuntimeException e) {
            stage.setAlwaysOnTop(false); // never leave it pinned
        }
    }

    /**
     * Restores a window's size/position/maximized state from its session (see {@code App} original), before
     * {@code show()}. {@code allowMaximized} false opens a saved-maximized window at its normal bounds. On macOS
     * a maximized window is opened at the screen's visual bounds ({@link MaximizedOpen}) instead of being
     * zoomed after it appears, which cost ~0.5 s of AppKit animation before the first frame.
     */
    static void restoreWindowBounds(Stage stage, WorkspaceState state, boolean allowMaximized, boolean mac) {
        double w = state.getWindowWidth();
        double h = state.getWindowHeight();
        Rectangle2D normal = null;
        boolean onScreen = false;
        if (w > 0 && h > 0) {
            double x = state.getWindowX();
            double y = state.getWindowY();
            normal = new Rectangle2D(x, y, w, h);
            onScreen = !Screen.getScreensForRectangle(x, y, w, h).isEmpty();
            if (onScreen) {
                stage.setX(x);
                stage.setY(y);
            }
            stage.setWidth(w);
            stage.setHeight(h);
        }
        if (!allowMaximized || !state.isWindowMaximized()) {
            return;
        }
        if (mac) {
            List<MaximizedOpen.ScreenArea> screens = Screen.getScreens().stream()
                    .map(s -> new MaximizedOpen.ScreenArea(s.getBounds(), s.getVisualBounds()))
                    .toList();
            Rectangle2D frame = MaximizedOpen.screenFor(
                    onScreen ? normal : null, screens, Screen.getPrimary().getVisualBounds());
            MaximizedOpen.open(stage, frame, normal, onScreen);
        } else {
            stage.setMaximized(true);
        }
    }

    /** Starts reading the window icons off the FX thread, for the first window ({@link AppIcons#readAhead}). */
    public static void readAppIconsAhead() {
        AppIcons.readAhead();
    }

    /** Adds the app icon (multiple sizes) so it shows in the title bar, dock, and taskbar. */
    static void loadAppIcons(Stage stage) {
        for (int size : AppIcons.WINDOW_SIZES) {
            Image icon = AppIcons.icon(size); // read for the first window, kept for the rest
            if (icon != null) {
                stage.getIcons().add(icon);
            }
        }
    }
}
