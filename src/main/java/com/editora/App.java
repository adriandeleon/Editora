package com.editora;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.base.AppInfo;
import com.editora.base.Os;
import com.editora.base.PautaConformance;
import com.editora.command.KeymapManager;
import com.editora.config.ConfigManager;
import com.editora.config.Project;
import com.editora.config.SessionScan;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.config.WorkspaceState;
import com.editora.config.migration.ConfigSchema;
import com.editora.container.ContainerBindings;
import com.editora.editor.UiZoom;
import com.editora.http.HttpCli;
import com.editora.http.HttpClientService;
import com.editora.i18n.Messages;
import com.editora.ipc.HeldLaunch;
import com.editora.ipc.SingleInstance;
import com.editora.mcp.McpStdio;
import com.editora.perf.AfterFirstPaint;
import com.editora.perf.BlockingSites;
import com.editora.perf.Startup;
import com.editora.plugin.PluginManager;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRegistry;
import com.editora.process.Relaunch;
import com.editora.report.ReportCommand;
import com.editora.secrets.SecretStore;
import com.editora.secrets.SecretStores;
import com.editora.terminal.TerminalImageCheck;
import com.editora.ui.ContextMenuDismissal;
import com.editora.ui.DebugLog;
import com.editora.ui.Fonts;
import com.editora.ui.MacAppMenu;
import com.editora.ui.MainController;
import com.editora.ui.MenuRowLayout;
import com.editora.ui.PipedInput;
import com.editora.ui.SaveBackupRecovery;
import com.editora.ui.SystemTheme;
import com.editora.ui.Themes;
import com.editora.ui.UserKeys;
import com.editora.ui.WindowColorScheme;
import com.editora.ui.WindowManager;
import com.editora.vfs.Vfs;
import com.editora.wsl.WslTargets;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * The JavaFX {@link Application} entry point. {@link #main} runs before the toolkit starts: it sets
 * {@code java.awt.headless=true} (the macOS SVG/Java2D guard), installs the debug-log + uncaught-exception
 * handlers, handles {@code --version}/{@code --help}, and otherwise launches the FX application. {@link #start}
 * parses the remaining CLI arguments, loads the shared config and localized UI, and hands off to
 * {@code ui.WindowManager} to build the window(s). The non-{@link Application} {@code com.editora.Launcher}
 * is the fat-jar/classpath entry point and routes through {@link #main}.
 */
public class App extends Application {

    private @Nullable SharedConfig sharedConfig;

    /** The app's windows, for {@link #stop} to close the folder services no window owns (ADE M2). */
    private @Nullable WindowManager windowManager;

    // Quiet tm4e/Oniguruma grammar-compile WARNINGs ("']' without escape", "No grammar source for
    // scope …") — benign noise from bundled-grammar regex quirks. Held in a static field so the JUL
    // logger isn't garbage-collected (which would silently drop the configured level). SEVERE still
    // surfaces real errors.
    private static final Logger LOG = Logger.getLogger(App.class.getName());
    private static final Logger TM4E_LOG = Logger.getLogger("org.eclipse.tm4e");

    // Quiet LSP4J's "Unsupported notification method" WARNINGs — language servers (e.g. JDT LS) send
    // vendor extension notifications (language/status, language/eventNotification, …) that the standard
    // LanguageClient doesn't define; LSP4J logs+ignores them, which would spam during project indexing.
    // Held in a static field so the JUL logger isn't garbage-collected; SEVERE still surfaces real errors.
    private static final Logger LSP4J_LOG = Logger.getLogger("org.eclipse.lsp4j");

    // MINA SSHD logs every session's key exchange and channel at INFO through SLF4J, which now reaches JUL (the
    // slf4j-jdk14 provider); its warnings and errors are what a failed SFTP connection needs in the debug log.
    private static final Logger SSHD_LOG = Logger.getLogger("org.apache.sshd");

    static {
        TM4E_LOG.setLevel(Level.SEVERE);
        LSP4J_LOG.setLevel(Level.SEVERE);
        SSHD_LOG.setLevel(Level.WARNING);
    }

    @Override
    public void start(Stage stage) throws IOException {
        Startup.mark(Startup.FX_START);
        Startup.startSampler(Thread.currentThread()); // inert unless EDITORA_PERF_SAMPLE=1

        // On macOS the JavaFX/AppKit (FX application) thread's context classloader can be null, which
        // breaks loading FXML-referenced classes (and other lazy class loads) when building windows at
        // runtime — the single-window app loaded its FXML once at startup and never hit this, but
        // multi-window builds a window per project. Pin a real classloader as the FXMLLoader default and
        // as this thread's context classloader so every runtime window build (and lazy load) resolves.
        FXMLLoader.setDefaultClassLoader(App.class.getClassLoader());
        Thread.currentThread().setContextClassLoader(App.class.getClassLoader());

        // Config dir precedence: --config-dir CLI arg > EDITORA_CONFIG_DIR env var > default
        // (~/.editora, or ~/.editora-dev with --dev so a dev instance can't disturb production). The
        // bootstrap ConfigManager loads the shared config once; per-window ConfigManagers reuse it.
        var rawArgs = getParameters().getRaw();
        // One shared resolver, so this can never disagree with the single-instance claim in main() about
        // which directory (and therefore which instance) this launch belongs to.
        Path configDir = ConfigManager.configDirFor(configDirArg(rawArgs), devFlag(rawArgs));
        // The window icons are decoded on a thread of their own while this one waits for the config (startup R3).
        WindowManager.readAppIconsAhead();
        // The fonts the first frame shows whatever the settings say are registered while this thread would
        // otherwise only wait for them (startup R3); startWith then reads the configured editor family at most.
        Fonts.loadSettingsIndependent();
        Bootstrap boot = takeBootstrap(configDir);
        if (boot != null) {
            startWith(stage, rawArgs, boot);
            return;
        }
        // The prefetch failed, or main() was bypassed: the same load runs on a config-prefetch thread of its own,
        // which start() does not wait for (PERF-01, Pauta 6.2.0), and the first window is built when it lands. The
        // FX thread touches nothing in the config dir meanwhile; that thread claims the instance lock first, before
        // the settings are loaded or anything is written, as the prefetch does (loadForFirstWindow).
        fallbackBootstrap(configDir, rawArgs, landed -> {
            try {
                startWith(stage, rawArgs, landed);
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.SEVERE, "Could not build the first window", e);
                Platform.exit();
            }
        });
    }

    /**
     * Builds and drops one text area on a thread of its own, so the first editor the window opens finds the text
     * component's classes loaded and its call sites linked (startup R3: about 50 ms of the first file's open on the
     * FX thread, in a fat-jar launch). A node not in a scene may be built on any thread. Best-effort: a failure
     * only leaves that work to the first editor, as before.
     */
    private static void warmEditorClassesAsync() {
        Thread.ofPlatform().daemon().name("editor-warm").start(() -> {
            try {
                CodeArea area = new CodeArea("warm\nup\n");
                new VirtualizedScrollPane<>(area);
                area.selectRange(0, 2); // what a file's open does to the caret, first used here
                area.moveTo(0);
            } catch (RuntimeException | LinkageError e) {
                LOG.log(Level.FINE, "Editor warm-up failed", e);
            }
        });
    }

    /**
     * The fallback load: {@link #loadForFirstWindow} on a {@code config-prefetch} thread (the instance lock first),
     * then {@code then} on the FX thread with its result. A load that fails is logged and the app exits, as a failed
     * {@code start()} did.
     */
    static void fallbackBootstrap(Path configDir, List<String> args, Consumer<Bootstrap> then) {
        prefetchConfig(configDir, args, new CountDownLatch(0))
                .thenApplyAsync(
                        App::readForFirstWindow,
                        task -> Thread.ofVirtual()
                                .name("config-prefetch-first-window")
                                .start(task))
                .whenComplete((landed, failure) -> Platform.runLater(() -> {
                    if (failure != null || landed == null) {
                        LOG.log(Level.SEVERE, "Could not load the configuration", failure);
                        Platform.exit();
                    } else {
                        then.accept(landed);
                    }
                }));
    }

    /** {@link com.editora.perf.BlockingSites} name of the fallback's reads for the first window, off the FX thread. */
    static final String FALLBACK_FIRST_WINDOW_SITE = "App.fallbackFirstWindow";

    /**
     * The bundled resources the first window is built from, read on the fallback's own thread before the window is
     * built in a {@code runLater} (PERF-01, Pauta 6.2.0: the rule lets {@code start()} read them, not a later FX
     * task): the first frame's fonts, the catalog of the language the settings pick, the keymap, and the frame,
     * which is then built from {@code MainView} (its copy of {@code main.fxml} in code) so no XML is parsed.
     * {@link #startWith} then finds each one read, and reads nothing.
     */
    private static Bootstrap readForFirstWindow(Bootstrap boot) {
        BlockingSites.enter(FALLBACK_FIRST_WINDOW_SITE);
        Settings settings = boot.settings();
        Fonts.loadForFirstPaint(settings.getFontFamily());
        String language = uiLanguage(settings);
        if (!language.equals(boot.language())) {
            Messages.init(language);
        }
        new KeymapManager().loadNamed(settings.getKeymap()); // parsed once and kept for the window's own
        WindowManager.firstFrameFromCode();
        return new Bootstrap(boot.manager(), settings, language, boot.plugins(), boot.projectWindow());
    }

    /** The rest of {@link #start}, once the first window's bootstrap is loaded. */
    private void startWith(Stage stage, List<String> rawArgs, Bootstrap boot) throws IOException {
        ConfigManager bootstrap = boot.manager();
        Settings settings = boot.settings();
        SharedConfig shared = bootstrap.shared();
        sharedConfig = shared;
        Startup.mark(Startup.CONFIG_LOADED);
        // Register the bundled fonts the first frame can show (the UI chrome's, app.css's monospace default
        // and the configured editor family) before any UI/CSS uses them; the other families load after the
        // first painted frame (see the afterNextPaint below) — about 4 MB of TrueType that nothing on screen
        // needs yet.
        Fonts.loadForFirstPaint(settings.getFontFamily());
        // Flush any pending off-thread settings/session writes on exit, covering paths where persistSession()
        // doesn't run (the normal quit's last save is stop() -> SharedConfig.shutdown(), which waits for the writer).
        Runtime.getRuntime().addShutdownHook(new Thread(shared::flushWrites, "config-flush"));
        // The session log, the instance claim, the orphan reaping, the stale MCP endpoint, the user's themes and
        // the rest of the disk work for the first window were done by the config-prefetch thread (StartupPrep).

        // Commands for a remote folder run on its host only while the user's setting allows it.
        ExecTargets.setRemoteEnabled(() -> shared.getSettings().isRemoteExecution());
        ExecTargets.setRemoteHostAllowed(shared::remoteExecAllowed); // once per host
        ExecTargets.setRemoteTools(shared::remoteTool);
        // Folders bind-mounted into a container the user works in: their tools run there once allowed.
        ExecTargets.registerMapped(ContainerBindings.shared());
        // Folders inside a WSL distribution (\\wsl.localhost\…): their tools run in it once allowed. Registered on
        // every OS: the resolver only reads a path's text, and only Windows has paths that begin that way.
        ExecTargets.registerMapped(WslTargets.shared());

        // Localize the UI: pick the language (explicit setting, else system, else English) and load the
        // message catalog before any UI text is created. A change takes effect on the next launch.
        // The prefetch thread normally parsed the catalog already (it has the settings that pick the
        // language); this is the inline fallback for when it did not, or picked differently.
        String language = uiLanguage(settings);
        if (!language.equals(boot.language())) {
            Messages.init(language);
        }
        // Dates and numbers keep the system's region (Messages.locale): the JVM's default changes only when a
        // language other than the system's own was chosen, and then to that bare language, which also makes
        // JavaFX word its own controls in it.
        Locale locale = Messages.locale(settings.getUiLanguage(), SYSTEM_LOCALE, SYSTEM_FORMAT_LOCALE);
        if (!locale.equals(Locale.getDefault(Locale.Category.FORMAT))) {
            Locale.setDefault(locale);
        }

        // The user-defined themes (<configDir>/themes + /editor-themes) were read by the prefetch thread, so a
        // user theme saved as the active one resolves here. The UI zoom is set before any sheet is named: every
        // window built from here on is built at it (the zoomed copies of its sheets were made by that thread).
        UiZoom.init(settings.getUiZoom());
        // What the OS asks of the theme, read before the first sheet is named: a saved "System" theme is its light
        // or dark Caret & Ink theme, and Windows' high-contrast mode gives the high-contrast pair (ICON-16, ACC-09).
        SystemTheme.install();
        Application.setUserAgentStylesheet(Themes.userAgentStylesheetFor(settings.getTheme()));
        // Once the theme's stylesheet is named (a control's first use would otherwise load the default one).
        warmEditorClassesAsync();
        // Each window is told whether that theme is light or dark as it opens, so the frame and the window
        // buttons JavaFX draws follow the app theme rather than the desktop's. See WindowColorScheme.
        WindowColorScheme.install(Themes.isDark(settings.getTheme()));

        KeymapManager keymap = new KeymapManager();
        keymap.loadNamed(settings.getKeymap());
        keymap.applyOverrides(UserKeys.overrides(settings));

        // Render the UI chrome in Inter on every platform (UI Kit v1). A listener on the live window
        // list covers windows opened later, so each project window, dialog and popup picks it up.
        // See installUiFont.
        installUiFont();
        // A press anywhere outside an open right-click menu closes it, including inside the control it was
        // opened on, which JavaFX's own auto-hide leaves alone. See ContextMenuDismissal.
        ContextMenuDismissal.install();
        // Every menu keeps the menu bar's icon column, even one whose rows have no glyph. See MenuRowLayout.
        MenuRowLayout.install();

        // Hold back the probes nothing on screen needs (login-shell PATH, rg, gh, the release check, the spell
        // dictionary) until the first content has painted; see AfterFirstPaint. Only a real launch holds —
        // a window built by a test or a later New Window runs them at once.
        AfterFirstPaint.hold();
        // WindowManager builds each window (reusing the primary stage for the first) and, with projects
        // enabled, restores every window that was open at last quit. CLI targets go to the first window.
        // The plugin manifests were read by the prefetch thread; a discover() on FX is skipped.
        WindowManager windows = new WindowManager(shared, keymap, getHostServices(), boot.plugins());
        windowManager = windows;
        WindowManager.DiffUiRequest diffUi = diffUiArg(rawArgs);
        LaunchWindows open = launchWindows(rawArgs, settings.getStartWith());
        if (diffUi != null) {
            windows.launchDiffUi(stage, diffUi);
            if (open.ade()) {
                windows.openAde(null, adeProject(rawArgs), minimizedFlag(rawArgs)); // --ade --diff-ui: beside the diff
            }
        } else if (!open.ide()) {
            // The ADE only (--ade, or "Start with" ADE): built on the primary stage once its state is read. No IDE
            // window is built, so none of the IDE's session is read; the ADE's classes load only now.
            windows.onAdeShown(shown -> SaveBackupRecovery.offerAtStartup(shared, shown));
            windows.openAde(stage, adeProject(rawArgs), minimizedFlag(rawArgs));
        } else {
            // Its session is already parsed (and, for the project window the launch will focus, that
            // project's); neither is re-read on FX.
            windows.adoptBootstrapConfig(bootstrap, boot.projectWindow());
            windows.launch(
                    stage,
                    projectArg(rawArgs),
                    fileTargets(rawArgs),
                    zenFlag(rawArgs),
                    expertFlag(rawArgs),
                    newFileArg(rawArgs),
                    simpleFlag(rawArgs),
                    singleWindowArg(rawArgs),
                    noSessionFlag(rawArgs));
            applyAgentRequest(windows, rawArgs, Path.of("").toAbsolutePath());
            // A save that was killed while overwriting a file in place left the previous bytes in a backup.
            SaveBackupRecovery.offerAtStartup(shared, stage);
            if (open.ade()) {
                // "Start with" Both, or --ade with files: beside the IDE
                windows.openAde(null, adeProject(rawArgs), minimizedFlag(rawArgs));
            }
        }
        // The bundled families the first frame did not need: parsed on a daemon thread once a frame has
        // painted, so the font picker and a font-setting change find them registered (they wait if not).
        Fonts.loadRemainingAfterNextPaint();

        // macOS: receive files opened via Finder's "Open With" (a CFBundleDocumentTypes association added by
        // the packaged app — written by scripts/aot_build.java's fixMacDocumentTypes, NOT jpackage's
        // --file-associations, whose per-extension custom UTIs Launch Services never offers). Finder
        // delivers the path as an AppKit "openFiles" Apple Event, NOT a command-line argument, so the
        // argv path (fileTargets) never sees it. Registered after the window(s) are built so a
        // cold-launch's buffered event lands in a real window. (Windows and Linux pass the file as argv,
        // already handled by fileTargets; their installers register the association — see
        // packaging/windows/file-associations.properties and packaging/linux/postinst.)
        // The handler lives in the standalone MacOpenFiles class (not nested here) so the FX launcher's
        // reflection over App never eager-loads a com.sun.glass.ui subclass before start() runs.
        // The same handler takes over macOS's own Quit (the application menu's, Cmd-Q there, the Dock's):
        // it runs app.quit, as File → Quit does (WIN-13). MacAppMenu adds About and Settings to the
        // application menu (ABOUT-01, WIN-15).
        if (isMac()) {
            MacOpenFiles.install(windows);
            String appMenu = MacAppMenu.install(windows);
            Logger.getLogger(App.class.getName()).fine(() -> "Application menu: " + appMenu);
        }

        // Serve launches forwarded by a second process (see SingleInstance). Wired here, after the windows
        // exist, for the same reason the macOS handler is: a launch can arrive while this process is still
        // starting, and SingleInstance buffers those until now rather than dropping them. The request lands
        // on the accept thread, so hop to the FX thread before touching any window.
        if (singleInstance != null && singleInstance.instance() != null) {
            singleInstance.instance().setHeldListener((args, held) -> receiveLaunch(windows, shared, args, held));
        }
    }

    @Override
    public void stop() {
        WindowManager windows = windowManager;
        windowManager = null;
        if (windows != null) {
            windows.projectServices().closeAll(); // an agent session's language servers stop with the app
            windows.dispose();
        }
        if (sharedConfig != null) {
            if (!sharedConfig.shutdown()) {
                LOG.warning("Timed out while making configuration writes durable during shutdown");
            }
            sharedConfig = null;
        }
        // The last of the session log, written by its own thread (PERF-01 allows this wait at the quit).
        DebugLog.flushWrites(1000);
    }

    /**
     * A launch from another process, on the thread it arrived on. One that is {@code held} waits for an answer
     * ({@link HeldCommand}); its piped input is read before anything opens, off the FX thread.
     */
    private static void receiveLaunch(
            WindowManager windows, SharedConfig shared, List<String> args, @Nullable HeldLaunch held) {
        if (held == null) {
            Platform.runLater(() -> openForwardedLaunch(windows, shared, args));
            return;
        }
        if (!args.contains(FORWARDED_STDIN)) {
            Platform.runLater(() -> openHeldLaunch(windows, shared, args, held));
            return;
        }
        Thread.ofVirtual().name("piped-input").start(() -> {
            try {
                PipedInput input = PipedInput.read(held);
                Platform.runLater(() -> openHeldInput(windows, shared, args, input, held));
            } catch (IOException e) {
                LOG.log(Level.FINE, "The piped input ended early", e);
                held.done(false);
            }
        });
    }

    /** {@code --wait}: opens the launch as any other and answers it once what it opened is closed. */
    private static void openHeldLaunch(WindowManager windows, SharedConfig shared, List<String> args, HeldLaunch held) {
        try {
            WindowManager.DiffUiRequest diff = diffUiArg(args);
            if (diff != null) {
                windows.openExternalDiffUi(diff, held::done);
                return;
            }
            windows.whenClosed(fileTargets(args), held::done);
            openForwardedLaunch(windows, shared, args);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Could not open a launch that waits", e);
            held.done(false);
        }
    }

    /** {@code -}, alone or beside files: the files as any launch's, then the input in a window of its own. */
    private static void openHeldInput(
            WindowManager windows, SharedConfig shared, List<String> args, PipedInput input, HeldLaunch held) {
        try {
            boolean wait = waitFlag(args);
            List<MainController.OpenTarget> files = fileTargets(args);
            // Answered when both are over; without --wait only the input counts.
            AtomicInteger left = new AtomicInteger(wait && !files.isEmpty() ? 2 : 1);
            Consumer<Boolean> done = ok -> {
                if (!ok || left.decrementAndGet() == 0) {
                    held.done(ok);
                }
            };
            if (!files.isEmpty()) {
                if (wait) {
                    windows.whenClosed(files, done);
                }
                openForwardedLaunch(windows, shared, args);
            }
            windows.openExternalInput(input, wait, done);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Could not open the piped input", e);
            held.done(false);
        }
    }

    /**
     * Applies a launch that arrived from another process: open its files, its new buffer or its diff in the
     * running editor, honouring a focus-mode flag if it carried one.
     *
     * <p>Routed through the very same {@code WindowManager.openExternalFiles} that Finder's Apple Event uses
     * on macOS, so a forwarded launch and an OS-delivered one cannot behave differently — the two paths
     * having drifted is exactly the bug class that produced "opens the file but reports it failed" before.
     */
    private static void openForwardedLaunch(WindowManager windows, SharedConfig shared, List<String> args) {
        if (adeFlag(args)) {
            try {
                // A second `editora --ade [--project X]`: the ADE window, opened or brought forward (CLI-07). Its
                // files, if it named any, still open in the IDE; "Start with" is for a start, not a hand-off. A
                // second `--minimized` (a login start while Editora runs) leaves an open ADE where it is.
                windows.openAde(null, adeProject(args), minimizedFlag(args));
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Could not open the ADE for a forwarded launch", e);
            }
            if (!explicitIdeRequest(args)) {
                return;
            }
        }
        openForwardedFiles(windows, shared, args);
        try {
            // Its paths were made absolute by the forwarding process (forwardArgs), so the cwd here is not used.
            applyAgentRequest(windows, args, Path.of("").toAbsolutePath());
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Could not apply a forwarded agent request", e);
        }
    }

    private static void openForwardedFiles(WindowManager windows, SharedConfig shared, List<String> args) {
        try {
            // fileTargets, not a second parser: these are the argv the forwarding process would itself have
            // parsed, so they must resolve identically here.
            WindowManager.DiffUiRequest diff = diffUiArg(args);
            if (diff != null) {
                windows.openExternalDiffUi(diff); // its own window, as a launch of its own would have had
                return;
            }
            List<MainController.OpenTarget> targets = fileTargets(args);
            String newFile = newFileArg(args);
            Project project = forwardedProject(shared, projectArg(args));
            if (project != null) {
                // --project DIR: that project's window, and the files in it — what the launch would have
                // shown had it started its own process.
                windows.openOrFocus(project);
                for (MainController.OpenTarget t : targets) {
                    windows.openInWindow(project.id(), t.file(), Math.max(0, t.line() - 1));
                }
                windows.presentForExternalLaunch();
                return;
            }
            if (targets.isEmpty() && newFile == null) {
                // The launcher clicked again, or `editora` with no file: nothing to open, so show the editor.
                windows.presentForExternalLaunch();
                return;
            }
            // In a NEW window: had this launch not been forwarded it would have started its own process, and
            // so its own window. Reusing the process is the point of the handoff; reusing the window was not,
            // and it silently took over whatever the user was working in. Two exceptions, decided there: a
            // window that has the file open already, and the open project window whose folder holds the files.
            windows.openExternalLaunchInNewWindow(targets, zenFlag(args), expertFlag(args), simpleFlag(args), newFile);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Could not apply a forwarded launch", e);
        }
    }

    /**
     * The project a forwarded {@code --project DIR} names, created in the index when it is new — exactly what
     * {@code WindowManager.launch} does for a cold start. {@code null} when the launch named none, or Projects
     * are switched off (the option is then ignored, as it is at startup).
     */
    private static com.editora.config.@Nullable Project forwardedProject(
            SharedConfig shared, @Nullable String projectDir) {
        if (projectDir == null || !shared.getSettings().isProjectSupport()) {
            return null;
        }
        Path root = Path.of(projectDir).toAbsolutePath().normalize();
        String name = root.getFileName() == null
                ? root.toString()
                : root.getFileName().toString();
        Project project = shared.projects().createOrGet(name, root);
        shared.projects().save();
        return project;
    }

    /** True when running on macOS (Finder "Open With" delivers files via an Apple Event, not argv). */
    private static boolean isMac() {
        return Os.isMac();
    }

    /**
     * Render every window's UI chrome in Inter (UI Kit v1). Dialogs and popups (alerts, the Settings
     * window, the command palette, context menus, tooltips) each live in their own scene that doesn't
     * share {@code app.css}, so the rule is added as a small author-level <em>scene</em> stylesheet on
     * each window's scene. A scene stylesheet overrides the AtlantaFX user-agent stylesheet and — unlike
     * an inline style on the root — is re-applied cleanly when the theme is switched at runtime
     * ({@code setUserAgentStylesheet}), which is exactly how {@code app.css} already behaves. The editor
     * surface keeps its own monospace font because {@code .editor-area} sets {@code -fx-font-family}
     * explicitly. A listener on the live window list covers windows opened later.
     */
    private static void installUiFont() {
        Fonts.loadUiFamily(); // the language is known by now; the first-paint load may have run before it was
        // First, so a window's sheets are at the UI zoom before the font sheet joins them.
        UiZoom.install();
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window w : change.getAddedSubList()) {
                    hookWindowFont(w);
                }
            }
        });
        for (Window w : Window.getWindows()) {
            hookWindowFont(w);
        }
    }

    /** Attaches the UI-font stylesheet to a window's scene now and whenever its scene changes. */
    private static void hookWindowFont(Window window) {
        if (window == null) {
            return;
        }
        addFontStylesheet(window.getScene());
        window.sceneProperty().addListener((obs, old, scene) -> addFontStylesheet(scene));
    }

    /** Adds the UI-font stylesheet to a scene (idempotent). */
    private static void addFontStylesheet(Scene scene) {
        if (scene == null) {
            return;
        }
        for (String css : Fonts.uiFontSheets()) {
            String sheet = UiZoom.sheet(css);
            if (!scene.getStylesheets().contains(sheet)) {
                scene.getStylesheets().add(sheet);
            }
        }
    }

    /**
     * Extracts the {@code --config-dir} program argument (supporting both {@code --config-dir=PATH} and
     * {@code --config-dir PATH}); returns the trimmed path, or {@code null} when not given. Pure +
     * unit-testable.
     */
    static @Nullable String configDirArg(List<String> args) {
        if (args == null) {
            return null;
        }
        String prefix = "--config-dir=";
        args = options(args);
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if (a == null) {
                continue;
            }
            if (a.startsWith(prefix)) {
                String v = a.substring(prefix.length()).trim();
                return v.isEmpty() ? null : v;
            }
            if (a.equals("--config-dir") && i + 1 < args.size() && args.get(i + 1) != null) {
                String v = args.get(i + 1).trim();
                return v.isEmpty() ? null : v;
            }
        }
        return null;
    }

    public static void main(String[] args) {
        Relaunch.awaitPreviousInstance(); // a "Restart now": let the editor being replaced finish quitting first
        // Run AWT/Java2D headless. The Markdown preview rasterizes SVG badges via JSVG, which uses
        // java.awt (BufferedImage/Graphics2D). On macOS, AWT's native toolkit (the AppKit/Metal Java2D
        // pipeline) contends with JavaFX's Glass/Prism for the single AppKit run loop — an intermittent
        // deadlock/hang that grows more likely the more SVGs get rasterized (i.e. the more Markdown
        // previews are open). Headless Java2D rasterizes to a BufferedImage purely in software with no
        // AppKit, so SVG rendering still works while the AWT↔JavaFX conflict disappears. Must be set
        // before any AWT class loads; main() is the first app code, so this is safe for every entry point.
        System.setProperty("java.awt.headless", "true");
        // A .http request may set its own Host header (a virtual host tested by IP). The JDK reads this once, when
        // its HTTP classes first load — before any window exists — so it must be set here, ahead of everything.
        // The property is process-wide: every java.net.http client in Editora (plugins, updates, GitHub) could now
        // send a Host header. Only the HTTP Client takes headers from user content; RestrictedHostHeaderTest keeps
        // every other caller from setting Host.
        HttpClientService.allowHostHeader();
        // `editora http FILE...` runs .http files from the command line (like JetBrains' ijhttp) and exits: no window,
        // no JavaFX toolkit, no single-instance hand-off. Only as the first argument, so `editora -- http` or
        // `editora ./http` still opens a file named http.
        if (args.length > 0 && HttpCli.COMMAND.equals(args[0])) {
            System.exit(HttpCli.main(List.of(args).subList(1, args.length)));
        }
        // `editora mcp` serves the MCP tools over standard input and output, relaying to the running editor's
        // endpoint, so an agent is set up once (`claude mcp add editora -- editora mcp`) and survives restarts.
        // Like `http`: first argument only, no window, no hand-off, nothing but JSON-RPC on standard output.
        // `editora hook`: what Claude Code's hooks run, so Editora sees a terminal session's changes. Never blocks it.
        if (args.length > 0 && com.editora.mcp.McpHook.COMMAND.equals(args[0])) {
            System.exit(com.editora.mcp.McpHook.main(List.of(args).subList(1, args.length)));
        }
        if (args.length > 0 && McpStdio.COMMAND.equals(args[0])) {
            System.exit(McpStdio.main(List.of(args).subList(1, args.length)));
        }
        Startup.mark(Startup.MAIN);
        // Capture java.util.logging output + uncaught exceptions in-memory so a packaged build (no
        // visible stderr) can show them via the Debug Log window. Cheap; safe before launch.
        DebugLog.install();
        // --version / --help print and exit BEFORE the GUI launches (works for every entry point,
        // since the fat-jar Launcher and the jpackage module both run this main). Use System.exit, not
        // a bare return: when this Application subclass is launched in module mode (the jpackage app,
        // mvn javafx:run), the Java/FX launcher pre-starts the JavaFX toolkit, whose non-daemon
        // keep-alive thread keeps the JVM alive after main() returns — so a plain return would print
        // the text and then hang until killed. (The fat-jar Launcher path has no toolkit and is
        // unaffected, but exit(0) is correct there too.)
        for (String a : options(List.of(args))) {
            if ("--help".equals(a) || "-h".equals(a)) {
                System.out.println(helpText());
                System.exit(0);
            }
            if ("--version".equals(a) || "-V".equals(a) || "-v".equals(a)) {
                System.out.println(AppInfo.versionLine());
                System.exit(0);
            }
            // Diagnostic, not in --help: starts a shell on a pseudo-terminal and checks what the emulator saw.
            // CI runs it inside the jlink image, the one build where the terminal's natives can fail to load.
            if ("--check-terminal".equals(a)) {
                System.exit(TerminalImageCheck.runAndReport(System.out));
            }
            // A problem report from the session logs, without starting the editor — which may be the problem.
            if ("--report".equals(a)) {
                System.exit(report(List.of(args)));
            }
        }
        // An option Editora does not define stops the launch, before the GUI and before the launch can be
        // handed to a running editor: ignored, a mistyped --config-dir would start on the real settings.
        String unknown = unknownOption(List.of(args));
        if (unknown != null) {
            System.err.println(AppInfo.NAME + ": unknown option: " + unknown);
            System.err.println("Run 'editora --help' for usage.");
            System.exit(2);
        }
        // Force-kill any LSP/DAP server we spawn if the JVM exits without going through a window-close
        // teardown — a plain `kill`/SIGTERM, an OS quit, or most crashes. Without this, killing the app
        // orphaned the external servers (e.g. jdtls), which then pile up and hold their workspace locks.
        ProcessRegistry.installShutdownHook();
        // Hand a plain "open these files" launch to an already-running Editora instead of starting a second
        // one. This has to happen HERE, before launch(): the whole point is to skip building a second
        // editor, and once the FX toolkit is up the cost has already been paid. On macOS the equivalent
        // routing is done by the OS (Finder's openFiles Apple Event → MacOpenFiles), so this covers the
        // platforms where a file manager can only pass argv.
        // `editora DIR` opens DIR as a project: rewritten once here, so the hand-off and the window see the same.
        List<String> given = List.of(args);
        args = folderAsProject(given, Files::isDirectory).toArray(String[]::new);
        List<String> argList = List.of(args);
        if (disablePluginsFlag(argList)) {
            PluginManager.disableForSession(); // before the prefetch thread discovers them
        }
        try {
            diffUiArg(argList); // validate the two operands before starting JavaFX
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.err.println("Run 'editora --help' for usage.");
            System.exit(2);
        }
        Path configDir = ConfigManager.configDirFor(configDirArg(argList), devFlag(argList));
        // --wait and - (standard input): this process stays connected to an editor, started when none runs.
        if (HeldCommand.asked(argList)) {
            String problem = HeldCommand.problem(argList);
            if (problem != null) {
                System.err.println(AppInfo.NAME + ": " + problem);
                System.err.println("Run 'editora --help' for usage.");
                System.exit(2);
            }
            System.exit(
                    HeldCommand.run(given, argList, configDir, Path.of("").toAbsolutePath(), System.in, System.err));
        }
        boolean forward = shouldForwardLaunch(argList);
        // What is sent is not argv: a relative FILE means "relative to where I was run", and the running
        // editor has a working directory of its own. See forwardArgs.
        // A launch that is more than "open these files" needs a running editor that knows what to do with it;
        // one from before that (still running across an upgrade) would acknowledge it and show nothing.
        boolean filesOnly = !fileTargets(argList).isEmpty() && projectArg(argList) == null;
        // A new buffer or a diff window is asked of a running editor only if it says it opens them.
        SingleInstance.Needs needs = forwardNeeds(argList, filesOnly);
        // The config prefetch starts before the single-instance probe so the two overlap: a stale endpoint
        // (a crash left the file behind, and something else now holds the port) costs the probe up to its
        // connect timeout. Only the read-only warm-up runs meanwhile; the load itself waits at loadGate,
        // because loading can move files (a migration backup, a restored set-aside copy, the TOML
        // conversion) and a launch about to be handed to the running editor must not touch its directory.
        CountDownLatch loadGate = new CountDownLatch(1);
        configPrefetch = prefetchConfig(configDir, argList, loadGate);
        singleInstance = SingleInstance.start(
                configDir, forward ? forwardArgs(argList, Path.of("").toAbsolutePath()) : argList, forward, needs);
        if (singleInstance.forwarded()) {
            if (fileTargets(argList).isEmpty() && needs != SingleInstance.Needs.NEW_WINDOWS) {
                // Nothing visible happens in this terminal, so say where the launch went.
                System.err.println(AppInfo.NAME + " is already running with this configuration (" + configDir
                        + "); this launch was handed to it. Use --new-instance to start a separate editor.");
            }
            System.exit(0); // delivered; exiting now is the entire saving (no second window, no second JVM)
        }
        if (singleInstance.instance() != null) {
            // Drop the endpoint on the way out so the next launch claims it immediately rather than paying a
            // connect timeout to discover we're gone. A crash skips this, which is why an unreachable
            // endpoint is treated as stale rather than trusted.
            SingleInstance owned = singleInstance.instance();
            Runtime.getRuntime().addShutdownHook(new Thread(owned::close, "single-instance-close"));
        }
        // Load the shared config on a background thread, then start the toolkit, so the two overlap.
        // This is the whole reason com.editora.Launcher — not this class — is the module main class: when
        // an Application subclass is the main class the FX launcher starts the toolkit BEFORE main(), so by
        // the time we reach this line there is nothing left to overlap with. Entering through Launcher moves
        // toolkit startup after main(), which measured (Linux app image) as a ~135 ms window; the config
        // load is ~85 ms of file I/O and Jackson with no toolkit involvement, so it now finishes inside that
        // window instead of running after it. start() takes whatever is ready. (The prefetch thread was
        // started above, ahead of the single-instance probe; this process is now known to be the one that
        // will run, so the load may go ahead.)
        loadGate.countDown();
        launch(args);
        // The windows are gone and stop() has flushed the configuration. Exit now rather than when the last
        // non-daemon thread ends: plugin code runs with full trust and can leave one running (a task runner's
        // process reader), which kept a window-less JVM alive holding the single-instance endpoint, so the next
        // launch was "handed to" an editor nobody could see. Shutdown hooks (process reaping, the endpoint,
        // a "Restart now") still run.
        System.exit(0);
    }

    /**
     * What the prefetch thread loaded, consumed once by {@link #start}: the shared config with the default
     * session; the plugin manifests ({@code null} when not discovered off-thread); and, when the launch will
     * focus a project or untitled window, that window's session ({@code null} otherwise) — all parsed while
     * the toolkit started, so the first window builds without reading them on the FX thread.
     */
    record Bootstrap(
            ConfigManager manager,
            Settings settings,
            @Nullable String language,
            com.editora.plugin.@Nullable PluginManager plugins,
            @Nullable ConfigManager projectWindow) {}

    /** The UI language to load: the explicit setting, else the system language, else English. */
    private static String uiLanguage(Settings settings) {
        return Messages.resolve(settings.getUiLanguage(), Messages.available().keySet(), SYSTEM_LOCALE.getLanguage());
    }

    /** The locale the JVM started with, read before {@link #start} can change the default. */
    private static final Locale SYSTEM_LOCALE = Locale.getDefault();

    /** The locale the JVM started with for dates and numbers, which the system can set apart from its language. */
    private static final Locale SYSTEM_FORMAT_LOCALE = Locale.getDefault(Locale.Category.FORMAT);

    private static volatile @Nullable CompletableFuture<Bootstrap> configPrefetch;

    /**
     * Loads the config on a daemon thread while the caller probes the single-instance endpoint and starts the
     * FX toolkit. Never throws: a failure is handed to {@link #takeBootstrap}, and start() loads again on a thread
     * of its own, so the prefetch can only ever make startup faster, never introduce a failure mode of its own.
     *
     * <p>Two stages. Until {@code loadGate} opens only {@link #warmConfigLoad} runs — reads with no side
     * effect — so a launch that is then forwarded (and exits) has changed nothing in a directory another
     * process owns. After it, the load proper, plus everything else the first window used to read on the FX
     * thread: the plugin manifests, the session of the project window the launch will focus, and the
     * readability of every saved session entry ({@link com.editora.config.SessionScan}).
     */
    static CompletableFuture<Bootstrap> prefetchConfig(Path configDir, List<String> args, CountDownLatch loadGate) {
        CompletableFuture<Bootstrap> future = new CompletableFuture<>();
        Thread t = new Thread(
                () -> {
                    try {
                        // The read-only warm-up that needs no JSON mapper, on a second thread (startup R3).
                        Thread.ofPlatform()
                                .daemon()
                                .name("config-prefetch-warm")
                                .start(App::warmBundledForLoad);
                        warmConfigLoad(configDir);
                        loadGate.await();
                        future.complete(loadForFirstWindow(configDir, args));
                    } catch (Throwable e) { // NOSONAR: deliberately broad — see takeBootstrap
                        future.completeExceptionally(e);
                    }
                },
                "config-prefetch");
        t.setDaemon(true);
        t.start();
        return future;
    }

    /**
     * Everything the first window needs read, written or decided before it is shown, in order: the
     * config-prefetch thread's work, which {@code start()} waits for once (PERF-01, PERF-16, Pauta 6.2.0).
     * Blocking, never on the FX thread: {@link #fallbackBootstrap} runs it on a thread of its own when the prefetch
     * failed.
     */
    static Bootstrap loadForFirstWindow(Path configDir, List<String> args) {
        ConfigManager manager = new ConfigManager(configDir);
        SharedConfig shared = manager.shared();
        // Claim the config dir before anything is loaded or written in it. A launch that is not forwarded
        // (--new-instance, --disable-plugins, or one that could not reach the running editor) is a second
        // process on the same directory; only the first may garbage-collect shared data, and WindowManager
        // tells the user of a later one about the other.
        shared.claimInstance();
        try {
            // What the first window reads that depends on neither the settings nor the shared config (the build
            // information, the user's themes, the bundled tables, the folders Editora keeps here) is read on a
            // thread of its own while this one loads the settings (startup R3). After the claim: it creates folders.
            FutureTask<@Nullable Void> apart = new FutureTask<>(() -> StartupPrep.apartForFirstWindow(configDir), null);
            Thread.ofPlatform().daemon().name("config-prefetch-apart").start(apart);
            // The keychain's client is made beside the settings load too (loading its native library is most of
            // the keys' wait); it is asked for the keys once the settings are in, below.
            FutureTask<SecretStore> keychain = new FutureTask<>(SecretStores::forThisMachine);
            Thread.ofPlatform().daemon().name("config-prefetch-keychain").start(keychain);
            Settings settings;
            String language;
            try {
                settings = manager.load();
                StartupPrep.beforeAnyServer(shared);
                language = uiLanguage(settings);
                // The AI keys live in the system keychain; asking it may block (a round trip per provider), so it
                // happens here, on a thread of its own while this one does the pieces that read neither the
                // settings nor the shared config, which the keys may change (startup R3: it was ~70 ms of the wait
                // in start()).
                FutureTask<@Nullable Void> keys =
                        new FutureTask<>(() -> shared.useSecretStore(awaitRethrowing(keychain)), null);
                Thread.ofPlatform().daemon().name("config-prefetch-keys").start(keys);
                try {
                    // The message catalog (a few hundred KB of properties) is parsed here too rather than on the
                    // FX thread: this thread already has the setting that selects the language. Completing the
                    // future publishes it — start() reads no message before join().
                    Messages.init(language);
                    // The bundled pauta.json is parsed here as well (if the warm-up has not), so About and the
                    // Pauta window read no resource on the FX thread.
                    PautaConformance.exceptions();
                } finally {
                    awaitRethrowing(keys); // what the keys' thread threw is this load's failure, as it was inline
                }
            } catch (RuntimeException | Error e) {
                awaitQuietly(apart); // it writes in the directory whose claim the handler below lets go of
                awaitQuietly(keychain);
                throw e;
            }
            awaitRethrowing(apart); // what it threw is this load's failure, as it was inline
            PluginManager plugins = WindowManager.discoverPlugins(shared);
            manager.setStartupSessionScan(
                    SessionScan.of(manager.getWorkspaceState().getOpenFiles(), Vfs::parseStorable));
            ConfigManager projectWindow = prefetchProjectWindow(shared, args);
            StartupPrep.forFirstWindow(shared, Fonts.uiFontSheets());
            return new Bootstrap(manager, settings, language, plugins, projectWindow);
        } catch (RuntimeException | Error e) {
            // A failed prefetch is loaded again by the fallback, on a config of its own: let go of this
            // one's claim (and its writer), or that config would take itself for a second instance.
            try {
                shared.shutdown();
            } catch (RuntimeException ignored) {
                // the inline load reports what is wrong
            }
            throw e;
        }
    }

    /** Waits for {@code task}, whatever it ends with: a load already failing reports its own failure. */
    static void awaitQuietly(Future<?> task) {
        try {
            task.get();
        } catch (ExecutionException | CancellationException e) {
            // the load's own failure is the one reported
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Waits for {@code task} and throws what it threw, unwrapped: a load step moved to a thread of its own fails the
     * load as it did inline. A wait interrupted is a failure too, with the interrupt kept.
     */
    static <T extends @Nullable Object> T awaitRethrowing(Future<T> task) {
        try {
            return task.get();
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(cause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while loading the configuration", e);
        }
    }

    /**
     * The read-only part of loading: the JSON mapper and the store classes are initialized and the main
     * files' bytes parsed and dropped, which pulls Jackson and the page cache in without creating, moving or
     * writing anything. What the load proper then does is mostly already resident.
     */
    static void warmConfigLoad(Path configDir) {
        try {
            var mapper = new ObjectMapper();
            for (String name : List.of("settings.json", "workspace-state.json", "projects.json")) {
                Path file = configDir.resolve(name);
                if (Files.isRegularFile(file)) {
                    mapper.readTree(Files.readAllBytes(file));
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // A warm-up only; the load proper reports what is wrong with the files.
        }
    }

    /**
     * The rest of the read-only warm-up, beside {@link #warmConfigLoad} on a thread of its own: the schema tables and
     * the store classes the load needs, and the bundled files the first window reads whatever the settings say (the
     * English message catalog, {@code pauta.json}). Reads bundled resources only, so it may run before the
     * single-instance probe has decided anything; what it leaves half done the load finishes itself.
     */
    static void warmBundledForLoad() {
        try {
            ConfigSchema.SETTINGS.currentVersion();
            new Settings();
            new WorkspaceState();
            Messages.warmBase();
            PautaConformance.exceptions();
        } catch (RuntimeException | LinkageError ignored) {
            // A warm-up only; the load proper does the same work and reports what fails.
        }
    }

    /**
     * The session of the project (or untitled) window this launch will build first and focus, read here so
     * {@code WindowManager.buildWindow} does not read, migrate and serialize it on the FX thread; {@code null}
     * when that window is the default one (its session is the bootstrap's) or has no session file yet.
     */
    private static @Nullable ConfigManager prefetchProjectWindow(SharedConfig shared, List<String> args) {
        if (!launchWindows(args, shared.getSettings().getStartWith()).ide()) {
            return null; // the launch opens only the ADE: no IDE window's session to read
        }
        boolean single = singleWindowArg(args) != null;
        Path stateFile = WindowManager.primaryWindowStateFile(shared, projectArg(args), single);
        if (stateFile == null) {
            return null;
        }
        // With its project's settings, so the window's project scope reads no file on the FX thread either.
        Project project = WindowManager.primaryWindowProject(shared, projectArg(args), single);
        return WindowManager.readWindowConfig(shared, stateFile, project == null ? null : project.rootPath());
    }

    /**
     * The prefetched config when {@link #main} started one for this same directory and it succeeded, else null:
     * {@link #start} then loads it on a thread of its own ({@link #fallbackBootstrap}). The one wait {@code start()}
     * makes (PERF-01, PERF-16, Pauta 6.2.0).
     *
     * <p>The fallback is what keeps this an optimization rather than a second code path: a prefetch that
     * failed surfaces its error where the fallback load raises it again, and an entry point that does not
     * run our {@code main} (a test harness constructing the app directly) still works. The directory is
     * re-derived from the FX parameters and compared rather than assumed — both sides use the same resolver
     * on the same arguments, so a mismatch should be impossible, and if it ever were possible, silently
     * using another directory's settings is the worst outcome available.
     */
    private static @Nullable Bootstrap takeBootstrap(Path configDir) {
        CompletableFuture<Bootstrap> future = configPrefetch;
        configPrefetch = null; // one-shot: a second window must not reuse the first launch's load
        if (future != null) {
            try {
                Bootstrap boot = future.join();
                if (boot.manager().getConfigDir().equals(configDir)) {
                    return boot;
                }
            } catch (RuntimeException ignored) {
                // Prefetch failed; the fallback load raises it again.
            }
        }
        return null;
    }

    /**
     * This process's single-instance endpoint when it is the primary — held statically because it is claimed
     * in {@link #main} (before any {@code Application} instance exists) and wired to the UI in
     * {@link #start}. Null when the claim did not happen or was declined.
     */
    private static SingleInstance.@Nullable Result singleInstance;

    /** {@code --report}: the problem report for this launch's config dir, written to the current folder. */
    private static int report(List<String> args) {
        Path configDir = ConfigManager.configDirFor(configDirArg(args), devFlag(args));
        return ReportCommand.run(
                configDir,
                Objects.requireNonNull(DebugLog.sessionFile(configDir)),
                Objects.requireNonNull(DebugLog.previousSessionFile(configDir)),
                Path.of(""),
                true,
                System.out);
    }

    static String helpText() {
        return """
                %s — a keyboard-driven, cross-platform programmer's text editor.

                Usage: editora [options] [FILE[:LINE[:COLUMN]] ...]
                       editora --diff-ui LEFT RIGHT
                       command | editora -
                       editora http [options] FILE.http ...   (run requests; see 'editora http --help')
                       editora mcp [--config-dir <path>] [--dev]   (MCP over stdio for an agent; see 'editora mcp --help')

                Options:
                  --config-dir <path>   Use <path> as the config directory (or set EDITORA_CONFIG_DIR)
                  --dev                 Dev mode: use ~/.editora-dev (separate from production config)
                  --project[=]<dir>     Open <dir> as a project (only when Projects are enabled)
                  --new-file[=name]     Open a new buffer instead of the Welcome page (optionally named)
                  --single-window[=project]  Open just one window (the named project, else no-project)
                                        instead of restoring all windows; doesn't change the saved layout
                  --no-session          Open only the files given here; don't restore the saved session
                  --new-instance        Start a separate editor process instead of handing this launch
                                        to the one already running with the same config directory
                  --diff-ui LEFT RIGHT  Compare two files or directories in a standalone diff window
                  --wait, -w            Return only when the files given are closed (with --diff-ui, its
                                        window), for git's core.editor and $EDITOR
                  --zen                 Start in Zen (distraction-free) mode (session only)
                  --expert              Start in Expert mode: like Zen, but keeps the editor
                                        view (line numbers, status bar) (session only)
                  --simple              Start in Simple UI mode (minimal chrome; session only)
                  --agent               Open the AI Agent in the agent layout: the chat has the window,
                                        files open beside it (with a project, e.g. editora --agent .)
                  --prompt[=]<text>     Send <text> to the AI Agent once the window is open (implies --agent)
                  --resume              Reopen the project's last AI Agent chat (implies --agent)
                  --ade                 Open the ADE, the agent sessions window (alpha), instead of the
                                        IDE; with --project, on that project. Files given open in the IDE
                  --harness             Another name for --ade
                  --minimized           Start the ADE behind its tray icon (minimized when the icon is
                                        off or none comes); implies --ade. What start at login runs
                  --disable-plugins     Start with every plugin switched off (session only): a way out
                                        of a plugin that hangs or breaks Editora at startup
                  --report              Write a problem report (system details and the last two session
                                        logs, redacted) to the current folder and open a GitHub issue for it
                  --version, -v, -V     Print the version and exit
                  --help, -h            Print this help and exit

                An option not listed here is an error: nothing starts and the exit status is 2.

                Arguments:
                  FILE                  Open FILE (a folder opens as a project, like --project)
                  FILE:LINE             Open FILE and jump to LINE
                  FILE:LINE:COLUMN      Open FILE and jump to LINE and COLUMN
                  -                     Read standard input into a new tab; a command that keeps running
                                        is followed as a log (a file called - is ./-)
                  -- FILE ...           Every argument after -- is a file, also one whose name starts
                                        with a dash""".formatted(AppInfo.NAME);
    }

    /**
     * {@code editora DIR} — {@code code .}'s habit, and what a file manager's "Open with" passes for a folder —
     * opens {@code DIR} as a project: the first target that is a folder becomes {@code --project=DIR}. It used to
     * be opened as a file and reported "Failed to open". Not when {@code --project} is given (that names the
     * project; a folder beside it stays a target), nor for {@code --diff-ui}, whose operands may be folders.
     */
    static List<String> folderAsProject(List<String> args, Predicate<Path> isDirectory) {
        if (args == null || projectArg(args) != null || diffUiFlag(args)) {
            return args;
        }
        for (MainController.OpenTarget t : fileTargets(args)) {
            if (t.line() > 0 || !isDirectory.test(t.file())) {
                continue;
            }
            for (int i = 0; i < args.size(); i++) {
                String a = args.get(i);
                if (a != null && !a.startsWith("--") && !a.isEmpty() && pathOf(a, t.file())) {
                    List<String> out = new ArrayList<>(args);
                    out.remove(i);
                    out.add(0, "--project=" + a);
                    return List.copyOf(out);
                }
            }
        }
        return args;
    }

    /** Whether the token {@code a} names {@code file}, as {@link #fileTargets} parsed it. */
    private static boolean pathOf(String a, Path file) {
        try {
            return Path.of(a).normalize().equals(file.normalize());
        } catch (RuntimeException notAPath) {
            return false;
        }
    }

    /** The {@code --project=DIR} / {@code --project DIR} value, or {@code null} when not given. */
    static @Nullable String projectArg(List<String> args) {
        return optionValue(args, "--project");
    }

    /** True if {@code --dev} is present (dev mode: separate ~/.editora-dev config; future: more logging). */
    static boolean devFlag(List<String> args) {
        return args != null && options(args).contains("--dev");
    }

    /** True if {@code --new-instance} is present: start a separate editor rather than reusing a running one. */
    static boolean newInstanceFlag(List<String> args) {
        return args != null && options(args).contains("--new-instance");
    }

    /** {@code --wait} or {@code -w}: the launch ends when what it opened is closed ({@link HeldCommand}). */
    static boolean waitFlag(List<String> args) {
        return options(args).contains("--wait") || options(args).contains("-w");
    }

    /** The argument that stands for standard input. After {@code --}, or as {@code ./-}, it is a file's name. */
    static final String STDIN = "-";

    /** How a forwarded launch says that its standard input follows; refused on a command line, like any unknown one. */
    static final String FORWARDED_STDIN = "--stdin";

    /** Whether {@code -} is among the files: read standard input. */
    static boolean stdinArg(List<String> args) {
        List<String> options = options(args);
        for (int i = 0; i < options.size(); i++) {
            String a = options.get(i);
            if (VALUE_OPTIONS.contains(a)) {
                i++;
            } else if ("--diff-ui".equals(a)) {
                i += 2;
            } else if (STDIN.equals(a)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether this launch should be handed to an already-running instance rather than starting a second
     * editor. Pure, so the policy is unit-tested rather than inferred from behaviour.
     *
     * <p><b>Every launch is, unless it says otherwise.</b> The running instance is the one that uses the same
     * config directory (the endpoint file lives in it — see {@code ipc.SingleInstance}), so {@code --dev} and
     * {@code --config-dir} select <em>which</em> editor a launch can reach rather than opting out. A second
     * process on the same directory is what has to be avoided: each one holds its own copy of the
     * preferences, the session files and every store, and although a process now writes only what it changed
     * ({@code config.StoreSync}), neither sees the other's changes until it restarts and both restore the same
     * windows. This used to forward only a launch that named files, so clicking the launcher a second time —
     * or running {@code editora} or {@code editora --project X} in a terminal — started exactly that second
     * process.
     *
     * <p>What a forwarded launch does in the running editor is decided by {@link #openForwardedLaunch}: files
     * open in a new window (or focus the window that has them), {@code --project} opens that project's
     * window, and a launch with nothing to open brings the editor forward. ({@code --no-session} and
     * {@code --single-window} only make a cold start cheap; forwarding makes both moot.)
     *
     * <p>Not forwarded: {@code --new-instance}, the explicit request for a separate process, and
     * {@code --disable-plugins}, the way out of a plugin that hangs Editora at startup: the editor it would be
     * handed to is the one that hangs, with its plugins loaded. {@code --new-file} and {@code --diff-ui} are
     * forwarded: each opens its window in the running editor.
     */
    static boolean shouldForwardLaunch(List<String> args) {
        if (args == null || newInstanceFlag(args)) {
            return false;
        }
        return !disablePluginsFlag(args); // the running editor has its plugins loaded
    }

    /**
     * The arguments to send to a running instance in place of this launch's own: the focus-mode flags, a
     * {@code --project} directory made <b>absolute</b>, {@code --new-file}, {@code --diff-ui} with its two
     * sides made absolute, then every file target as an absolute path with its {@code :line[:column]} suffix
     * re-attached.
     *
     * <p>Raw argv used to be forwarded, and the receiving process resolved it against <em>its</em> working
     * directory — so {@code cd ~/projB && editora README.md} reported "Failed to open", or opened the
     * same-named file of whatever directory the first editor happened to be started from. The targets are
     * therefore decided here, by {@link #fileTargets}, in the process whose working directory they were
     * typed in: that also keeps the "is this token a leaked flag value" test on the right filesystem view.
     * A token that test rejects is not forwarded at all, nor is the foreign option that introduced it.
     */
    static List<String> forwardArgs(List<String> args, Path cwd) {
        return forwardArgs(args, cwd, Files::exists);
    }

    static List<String> forwardArgs(List<String> args, Path cwd, Predicate<Path> exists) {
        List<String> out = new ArrayList<>();
        if (zenFlag(args)) {
            out.add("--zen");
        }
        if (expertFlag(args)) {
            out.add("--expert");
        }
        if (simpleFlag(args)) {
            out.add("--simple");
        }
        if (agentFlag(args)) {
            out.add("--agent");
        }
        if (adeFlag(args)) {
            out.add("--ade");
        }
        if (minimizedFlag(args)) {
            out.add("--minimized");
        }
        if (resumeFlag(args)) {
            out.add("--resume");
        }
        String prompt = promptArg(args);
        if (prompt != null) {
            out.add("--prompt=" + prompt);
        }
        String project = projectArg(args);
        if (project != null) {
            out.add("--project=" + cwd.resolve(project).normalize());
        }
        String newFile = newFileArg(args);
        if (newFile != null) {
            out.add(newFile.isEmpty() ? "--new-file" : "--new-file=" + newFile);
        }
        WindowManager.DiffUiRequest diff = diffUiArg(args); // validated by main before this
        if (diff != null) {
            out.add("--diff-ui");
            out.add(cwd.resolve(diff.left()).normalize().toString());
            out.add(cwd.resolve(diff.right()).normalize().toString());
        }
        for (MainController.OpenTarget t : fileTargets(args, p -> exists.test(cwd.resolve(p)))) {
            String position = t.line() <= 0 ? "" : ":" + t.line() + (t.column() > 0 ? ":" + t.column() : "");
            out.add(cwd.resolve(t.file()).normalize() + position);
        }
        if (waitFlag(args)) {
            out.add("--wait");
        }
        if (stdinArg(args)) {
            out.add(FORWARDED_STDIN);
        }
        return out;
    }

    /**
     * {@code --ade}, or its other name {@code --harness} (BLUEPRINT.md §1): open the ADE window instead of the IDE
     * (docs/ade-launch.md); {@code --minimized} implies it.
     */
    static boolean adeFlag(List<String> args) {
        if (args == null) {
            return false;
        }
        List<String> given = options(args);
        return given.contains("--ade") || given.contains("--harness") || minimizedFlag(args);
    }

    /**
     * {@code --minimized}: the ADE starts with no window in front, behind its tray icon, or minimized when the icon is
     * off or none comes (docs/ade-tray.md; Pauta TRAY-05). What the start-at-login entry runs.
     */
    static boolean minimizedFlag(List<String> args) {
        return args != null && options(args).contains("--minimized");
    }

    /**
     * Whether the launch asks for something only the IDE window shows: files, a new buffer, a diff, a single named
     * window or the AI Agent. Such a launch opens the IDE whatever "Start with" says, and {@code --ade} opens the ADE
     * beside it.
     */
    static boolean explicitIdeRequest(List<String> args) {
        return !fileTargets(args).isEmpty()
                || newFileArg(args) != null
                || diffUiFlag(args)
                || singleWindowArg(args) != null
                || agentRequested(args);
    }

    /** Which windows a launch opens: the IDE (its usual windows), the ADE window, or both. */
    record LaunchWindows(boolean ide, boolean ade) {}

    /**
     * The windows a launch with {@code args} opens, given the "Start with" setting {@code startWith}
     * ({@link Settings#getStartWith}). {@code --ade} opens the ADE whatever the setting says, and the IDE only for
     * what only it shows ({@link #explicitIdeRequest}); without it, the setting decides, and such a request adds the
     * IDE to an ADE-only start. A standalone diff ({@code --diff-ui}) opens the ADE only when {@code --ade} asks. Pure.
     */
    static LaunchWindows launchWindows(List<String> args, String startWith) {
        boolean explicitIde = explicitIdeRequest(args);
        if (adeFlag(args)) {
            return new LaunchWindows(explicitIde, true);
        }
        if (diffUiFlag(args) || singleWindowArg(args) != null) {
            return new LaunchWindows(true, false); // a window of its own, as asked: no second window beside it
        }
        boolean ide = explicitIde || !Settings.START_WITH_ADE.equals(startWith);
        boolean ade = Settings.START_WITH_ADE.equals(startWith) || Settings.START_WITH_BOTH.equals(startWith);
        return new LaunchWindows(ide, ade);
    }

    /** The folder the ADE opens on: {@code --project}'s, made absolute; {@code null} when none was given. */
    static @Nullable Path adeProject(List<String> args) {
        String project = projectArg(args);
        return project == null ? null : Path.of(project).toAbsolutePath().normalize();
    }

    /**
     * What a running editor must understand to be handed this launch ({@code ipc.SingleInstance}): an older one
     * would acknowledge an {@code --ade} launch and open no ADE, so it is handed only to one that says it opens one.
     */
    static SingleInstance.Needs forwardNeeds(List<String> args, boolean filesOnly) {
        if (adeFlag(args)) {
            return SingleInstance.Needs.ADE;
        }
        if (newFileArg(args) != null || diffUiFlag(args)) {
            return SingleInstance.Needs.NEW_WINDOWS;
        }
        return filesOnly ? SingleInstance.Needs.FILES : SingleInstance.Needs.ANY;
    }

    /** True if {@code --agent} is present: open the AI Agent in the agent layout. */
    static boolean agentFlag(List<String> args) {
        return args != null && options(args).contains("--agent");
    }

    /** True if {@code --resume} is present: reopen the project's last AI Agent chat. */
    static boolean resumeFlag(List<String> args) {
        return args != null && options(args).contains("--resume");
    }

    /** The {@code --prompt=TEXT} / {@code --prompt TEXT} value, or {@code null} when not given. */
    static @Nullable String promptArg(List<String> args) {
        return optionValue(args, "--prompt");
    }

    /** Whether the launch asks anything of the AI Agent ({@code --agent}, {@code --prompt}, {@code --resume}). */
    static boolean agentRequested(List<String> args) {
        return agentFlag(args) || resumeFlag(args) || promptArg(args) != null;
    }

    /**
     * The project an agent request is for: the {@code --project} folder, else the first folder among the targets,
     * made absolute against {@code cwd}; null when the launch names none (the focused window takes it then).
     */
    static @Nullable Path agentProject(List<String> args, Path cwd, Predicate<Path> isDirectory) {
        String project = projectArg(args);
        if (project != null) {
            return cwd.resolve(project).toAbsolutePath().normalize();
        }
        for (MainController.OpenTarget t : fileTargets(args)) {
            Path p = cwd.resolve(t.file()).toAbsolutePath().normalize();
            if (isDirectory.test(p)) {
                return p;
            }
        }
        return null;
    }

    /** Hands a launch's agent request, if it made one, to the window it is for. FX thread. */
    private static void applyAgentRequest(WindowManager windows, List<String> args, Path cwd) {
        if (agentRequested(args)) {
            windows.applyAgentLaunch(
                    agentProject(args, cwd, Files::isDirectory), true, promptArg(args), resumeFlag(args));
        }
    }

    /** True if {@code --zen} is present (a session-only Zen override — the saved session is untouched). */
    static boolean zenFlag(List<String> args) {
        return args != null && options(args).contains("--zen");
    }

    /** True if {@code --expert} is present (session-only Expert mode override, like {@code --zen}). */
    static boolean expertFlag(List<String> args) {
        return args != null && options(args).contains("--expert");
    }

    /** True if {@code --disable-plugins} is present (this session loads no plugin; nothing is saved). */
    static boolean disablePluginsFlag(List<String> args) {
        return args != null && options(args).contains("--disable-plugins");
    }

    /** True if {@code --simple} is present (session-only Simple UI mode override). */
    static boolean simpleFlag(List<String> args) {
        return args != null && options(args).contains("--simple");
    }

    /** True when the standalone two-file diff viewer was requested. */
    static boolean diffUiFlag(List<String> args) {
        return args != null && options(args).contains("--diff-ui");
    }

    /**
     * Parses {@code --diff-ui LEFT RIGHT}. The option consumes exactly two raw file-or-directory operands:
     * unlike normal editor targets, diff sides do not accept a line/column suffix. A malformed request is rejected in
     * {@link #main} before the JavaFX toolkit starts.
     */
    static WindowManager.@Nullable DiffUiRequest diffUiArg(List<String> args) {
        if (args == null) {
            return null;
        }
        args = options(args);
        int index = args.indexOf("--diff-ui");
        if (index < 0) {
            return null;
        }
        if (index + 2 >= args.size()) {
            throw new IllegalArgumentException("--diff-ui requires LEFT and RIGHT paths");
        }
        String left = args.get(index + 1);
        String right = args.get(index + 2);
        if (left == null || left.isBlank() || right == null || right.isBlank()) {
            throw new IllegalArgumentException("--diff-ui requires LEFT and RIGHT paths");
        }
        try {
            return new WindowManager.DiffUiRequest(Path.of(left), Path.of(right));
        } catch (InvalidPathException e) {
            throw new IllegalArgumentException("--diff-ui received an invalid path: " + e.getInput(), e);
        }
    }

    /**
     * True if {@code --no-session} is present: open only what the command line asks for, skipping the saved
     * session's files entirely.
     *
     * <p>Meant for a file-manager "Open With" launch, where restoring the last session's tabs is pure cost —
     * each restored file is a buffer to highlight and (on first view) a language server to run, for files the
     * user didn't ask to see. Session-only: the saved session is left untouched, so the next normal launch
     * restores everything as usual.
     */
    static boolean noSessionFlag(List<String> args) {
        return args != null && options(args).contains("--no-session");
    }

    /**
     * The {@code --new-file[=NAME]} request, or {@code null} when not given. Opens a fresh buffer at
     * startup instead of the Welcome page: {@code ""} (bare {@code --new-file}) ⇒ a blank untitled buffer;
     * {@code NAME} ({@code --new-file=foo.txt}) ⇒ an unsaved buffer titled NAME (highlighted by its
     * extension). Pure + unit-testable.
     */
    static @Nullable String newFileArg(List<String> args) {
        if (args == null) {
            return null;
        }
        String prefix = "--new-file=";
        for (String a : options(args)) {
            if (a == null) {
                continue;
            }
            if (a.startsWith(prefix)) {
                return a.substring(prefix.length()).trim();
            }
            if (a.equals("--new-file")) {
                return "";
            }
        }
        return null;
    }

    /**
     * The {@code --single-window[=NAME]} request, or {@code null} when not given. Opens exactly one window at
     * startup instead of restoring the whole saved set: {@code ""} (bare {@code --single-window}) ⇒ the
     * no-project window; {@code NAME} ({@code --single-window=MyProj}) ⇒ that project's window (falling back
     * to the no-project window if no project matches). Session-only — it doesn't change the saved layout.
     * Pure + unit-testable.
     */
    static @Nullable String singleWindowArg(List<String> args) {
        if (args == null) {
            return null;
        }
        String prefix = "--single-window=";
        for (String a : options(args)) {
            if (a == null) {
                continue;
            }
            if (a.startsWith(prefix)) {
                return a.substring(prefix.length()).trim();
            }
            if (a.equals("--single-window")) {
                return "";
            }
        }
        return null;
    }

    private static @Nullable String optionValue(List<String> args, String name) {
        if (args == null) {
            return null;
        }
        String prefix = name + "=";
        args = options(args);
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if (a == null) {
                continue;
            }
            if (a.startsWith(prefix)) {
                String v = a.substring(prefix.length()).trim();
                return v.isEmpty() ? null : v;
            }
            if (a.equals(name) && i + 1 < args.size() && args.get(i + 1) != null) {
                String v = args.get(i + 1).trim();
                return v.isEmpty() ? null : v;
            }
        }
        return null;
    }

    /** The end-of-options separator: every argument after it is a file, whatever it starts with. */
    static final String END_OF_OPTIONS = "--";

    /**
     * The part of {@code args} where options are read: everything before {@code --}. Every option scanner
     * goes through this, so {@code editora -- --zen} opens a file called {@code --zen} and does not enter Zen
     * mode.
     */
    static List<String> options(List<String> args) {
        int end = args.indexOf(END_OF_OPTIONS);
        return end < 0 ? args : args.subList(0, end);
    }

    /**
     * JVM options a launcher can leave among the program's arguments: the module-system options Editora's own
     * launchers pass ({@code pom.xml}'s {@code javaOptions}). They are skipped by name, each with its value
     * (the next argument, or after {@code =} in the same one): never refused, since they are not the user's
     * mistake, and the value is never opened as a file.
     */
    private static final Set<String> LAUNCHER_OPTIONS =
            Set.of("--add-exports", "--add-opens", "-p", "--enable-native-access");

    /** Whether {@code a} is a launcher's JVM option, alone or with its value after {@code =}. */
    static boolean isLauncherOption(String a) {
        int eq = a.indexOf('=');
        return LAUNCHER_OPTIONS.contains(eq < 0 ? a : a.substring(0, eq));
    }

    /**
     * The first option Editora does not define, or {@code null} when every argument is an option it knows, a
     * launcher's JVM option, or a file. {@link #main} refuses such a launch before the GUI starts: a mistyped
     * {@code --config-dir} that is ignored starts the editor on the real settings, which is the one thing the
     * flag was typed to avoid. One dash or two makes no difference. A lone {@code -} is standard input, and
     * everything after {@code --} is a file.
     */
    static @Nullable String unknownOption(List<String> args) {
        if (args == null) {
            return null;
        }
        List<String> options = options(args);
        for (int i = 0; i < options.size(); i++) {
            String a = options.get(i);
            if (a == null || !a.startsWith("-") || a.equals(STDIN)) {
                continue;
            }
            if (VALUE_OPTIONS.contains(a)) {
                i++; // its value, which may start with a dash
            } else if ("--diff-ui".equals(a)) {
                i += Math.min(2, options.size() - i - 1); // its two operands
            } else if (isLauncherOption(a)) {
                if (a.indexOf('=') < 0) {
                    i++;
                }
            } else if (!isEditoraOption(a)) {
                return a;
            }
        }
        return null;
    }

    /** Editora's own two-token options — the token after one of these is its value, never a file. */
    private static final Set<String> VALUE_OPTIONS = Set.of("--config-dir", "--project", "--prompt");

    /** Editora's own options that consume no separate value token (the bare forms of the optional-value ones
     *  included: {@code --new-file} / {@code --single-window} mean "blank" / "no project" on their own). */
    private static final Set<String> KNOWN_FLAGS = Set.of(
            "--dev",
            "--zen",
            "--expert",
            "--simple",
            "--agent",
            "--resume",
            "--ade",
            "--harness",
            "--minimized",
            "--disable-plugins",
            "--diff-ui",
            "--no-session",
            "--new-file",
            "--new-instance",
            "--wait",
            "-w",
            "--single-window",
            "--report",
            "--check-terminal",
            "--version",
            "-V",
            "-v",
            "--help",
            "-h");

    /** Prefixes of Editora's own single-token {@code --option=value} spellings. */
    private static final List<String> KNOWN_PREFIXES =
            List.of("--config-dir=", "--project=", "--new-file=", "--single-window=", "--prompt=");

    /** Whether {@code a} is an option Editora itself defines (any spelling). Anything else starting with a
     *  dash is foreign — a JVM/launcher flag whose arity we cannot know. */
    static boolean isEditoraOption(String a) {
        if (a == null) {
            return false;
        }
        if (VALUE_OPTIONS.contains(a) || KNOWN_FLAGS.contains(a)) {
            return true;
        }
        for (String p : KNOWN_PREFIXES) {
            if (a.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Positional file arguments (parsed for an optional {@code :LINE[:COLUMN]} suffix), skipping option
     * flags and the value tokens consumed by {@code --config-dir} / {@code --project}.
     *
     * <p>The rule is <b>not</b> "anything that doesn't start with a dash is a file". A two-token flag Editora
     * doesn't define — {@code --add-exports javafx.graphics/com.sun.glass.ui=com.editora}, any JVM flag that
     * leaks into the program arguments — has a <em>value</em> that starts with no dash, so it used to be
     * resolved against the working directory and opened, surfacing as a bogus {@code Failed to open:} for a
     * path the user never typed (#791). So a token directly after a <b>foreign</b> option is admitted only if
     * it exists on disk. A token after one of <em>our</em> flags, or after no flag at all, is admitted
     * regardless — {@code editora typo.txt} must still report that the file is missing rather than silently
     * do nothing, which is why a blanket must-exist rule (the obvious fix) is the wrong one.
     *
     * <p>Deliberately keyed on Editora's own option set rather than a list of JVM flags to skip: that list
     * would go stale the way {@code commandsForAllServers} did (#723), whereas this one we own — and if it
     * <em>does</em> drift, the cost is one missing-file message, not a broken feature.
     *
     * <p>A launcher's JVM options ({@code --add-exports}, {@code --add-opens}, {@code -p}) are skipped by name
     * with their value, and {@link #main} refuses any other option Editora does not define
     * ({@link #unknownOption}), so the foreign-option test above only still matters for arguments that reach
     * this method some other way.
     *
     * <p>After {@code --} every argument is a file: that is how a file whose name starts with a dash is opened at
     * all. Before it a lone {@code -} is standard input ({@link #stdinArg}), never a file. The option scanners all stop at {@code --}
     * ({@link #options}), so {@code editora -- --zen} opens a file and does not enter Zen mode.
     */
    static List<MainController.OpenTarget> fileTargets(List<String> args) {
        return fileTargets(args, Files::exists);
    }

    /** {@link #fileTargets(java.util.List)} with the on-disk check injected, so the decision stays pure and
     *  unit-testable (the {@code NoteKeys.findKeyByIdentity} idiom). */
    static List<MainController.OpenTarget> fileTargets(List<String> args, Predicate<Path> exists) {
        List<MainController.OpenTarget> out = new ArrayList<>();
        if (args == null) {
            return out;
        }
        boolean afterForeignOption = false;
        boolean filesOnly = false; // after "--": every argument is a file, whatever it starts with
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if (a == null || a.isEmpty()) {
                continue;
            }
            if (!filesOnly && a.equals(END_OF_OPTIONS)) {
                filesOnly = true;
                afterForeignOption = false;
                continue;
            }
            if (!filesOnly && VALUE_OPTIONS.contains(a)) {
                i++; // skip the value token
                afterForeignOption = false;
                continue;
            }
            if (!filesOnly && isLauncherOption(a)) {
                if (a.indexOf('=') < 0) {
                    i++; // its value: never a file, whether or not something by that name exists
                }
                afterForeignOption = false;
                continue;
            }
            if (!filesOnly && "--diff-ui".equals(a)) {
                // Its two operands belong to the comparison, not to the ordinary editor-tab target list.
                i += Math.min(2, args.size() - i - 1);
                afterForeignOption = false;
                continue;
            }
            if (!filesOnly && a.startsWith("-")) {
                afterForeignOption = !a.equals(STDIN) && !isEditoraOption(a);
                continue;
            }
            MainController.OpenTarget target;
            try {
                target = parseTarget(a);
            } catch (InvalidPathException e) {
                // A leaked flag value need not be representable as a path at all (illegal characters on
                // Windows). Skipping beats propagating out of start() and failing the launch outright.
                afterForeignOption = false;
                continue;
            }
            boolean leakedValue = afterForeignOption && !exists.test(target.file());
            afterForeignOption = false;
            if (!leakedValue) {
                out.add(target);
            }
        }
        return out;
    }

    /**
     * The target for a file the <em>OS</em> handed us (the macOS {@code openFiles} Apple Event), which arrives
     * as one string and may carry a {@code :line[:column]} suffix exactly as a command-line argument does.
     *
     * <p>Existence decides, and in that order, because <b>a colon is a legal character in a filename</b> on
     * macOS: a file really called {@code notes:1} must open as itself rather than as line 1 of {@code notes}.
     * Only when nothing is there by that name is the suffix read as a position.
     *
     * <p>Split from {@link #parseTarget} rather than folded into it: a command line is typed by someone who
     * meant the suffix, while an Apple Event delivers whatever was passed to the launcher, so only this side
     * needs the check — and paying for a filesystem probe on every command-line argument would be worse.
     */
    static MainController.@Nullable OpenTarget externalTarget(String arg, Predicate<Path> exists) {
        Path literal;
        try {
            literal = Path.of(arg);
        } catch (InvalidPathException e) {
            // Not a legal filename on this platform (a colon, on Windows), so no file is called that: the
            // suffix can only be a position.
            try {
                return parseTarget(arg);
            } catch (InvalidPathException stillNotAPath) {
                return null;
            }
        }
        if (exists.test(literal)) {
            return new MainController.OpenTarget(literal, 0, 0);
        }
        return parseTarget(arg);
    }

    static MainController.@Nullable OpenTarget externalTarget(String arg) {
        return externalTarget(arg, Files::exists);
    }

    /**
     * Parses {@code PATH}, {@code PATH:LINE}, or {@code PATH:LINE:COLUMN} into an {@link
     * com.editora.ui.MainController.OpenTarget} (line/column 1-based, 0 = unspecified). A trailing
     * {@code :digits[:digits]} is the position; everything before it is the path, so Windows paths like
     * {@code C:\dir} (no trailing {@code :digits}) and {@code C:\dir:10} parse correctly.
     */
    static MainController.OpenTarget parseTarget(String arg) {
        Matcher m = Pattern.compile("^(.+?):(\\d+)(?::(\\d+))?$").matcher(arg);
        if (m.matches()) {
            int line = boundedInt(m.group(2));
            int col = m.group(3) != null ? boundedInt(m.group(3)) : 0;
            return new MainController.OpenTarget(Path.of(m.group(1)), line, col);
        }
        return new MainController.OpenTarget(Path.of(arg), 0, 0);
    }

    /**
     * A run of digits as an int, saturating instead of throwing. The pattern accepts any number of digits, so
     * {@code editora f:99999999999} used to raise {@code NumberFormatException} out of {@code start()} and
     * the launch failed; the caret jump clamps to the last line anyway.
     */
    private static int boundedInt(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException tooLarge) {
            return Integer.MAX_VALUE;
        }
    }
}
