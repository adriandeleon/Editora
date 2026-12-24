package com.editora.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.DosFileAttributeView;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Stream;

import javafx.application.Platform;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.base.Os;
import com.editora.command.KeymapManager;
import com.editora.config.ConfigManager;
import com.editora.config.Project;
import com.editora.config.SharedConfig;
import com.editora.plugin.PluginManager;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessRegistry;
import com.editora.testkit.Await;

/**
 * Builds a real, fully-wired {@link MainController} window headlessly for {@code ui/} tests, against an
 * isolated temp config dir. Goes through the production boot path ({@link WindowManager#buildWindowForTest})
 * so tests exercise the same construction the app uses — if that path changes, this fixture tracks it.
 *
 * <p>Usage: {@code FxTestSupport.bootToolkit()} once, then {@code FxWindowFixture.create()} per test class
 * (the build is ~100–300 ms), and {@link #dispose()} after.
 */
final class FxWindowFixture implements AutoCloseable {

    final Path configDir;
    final SharedConfig shared;
    final WindowManager windowManager;

    /**
     * The open ADE window as its class: {@link WindowManager#ade()} hands {@code ui} an {@link AdeWindow}, since no
     * {@code ui} class names {@code com.editora.ade}; tests may.
     */
    com.editora.ade.@org.jspecify.annotations.Nullable AdeController ade() {
        return (com.editora.ade.AdeController) windowManager.ade();
    }

    final MainController controller;
    /** This window's own folder for Export Configuration's zip, deleted on {@link #dispose()}. */
    final Path exportDir;

    /** Set to leave the config directory in place on {@link #dispose()} — for a test that starts again on it. */
    boolean keepConfigDir;

    /**
     * {@link #dispose} leaves the SharedConfig running, as a test that built its own and never shut it down did: for
     * the test that a window is released all the same (WindowReleasedOnCloseFxTest).
     */
    boolean keepSharedConfigRunning;

    private boolean disposed;

    /** The agents running when this fixture was built: another fixture's, never stopped by this one's disposal. */
    private final Set<Process> agentsBefore = agents();

    private FxWindowFixture(Path configDir, SharedConfig shared, WindowManager wm, MainController controller) {
        this.configDir = configDir;
        this.shared = shared;
        this.windowManager = wm;
        this.controller = controller;
        this.exportDir = shared.exportDirectory();
    }

    /** Boot a window on the FX thread, isolated to a fresh temp config dir. */
    static FxWindowFixture create() throws Exception {
        return create(false, false, false, c -> {});
    }

    /**
     * Boot a window with the session-only CLI chrome flags ({@code --zen}/{@code --expert}/{@code --simple}).
     *
     * <p>{@code onBuilt} runs on the FX thread <em>inside the same runnable as the build</em>, so no queued
     * {@code Platform.runLater} has had a chance to run yet. That lets a test assert what the window looked
     * like on its <b>first frame</b> rather than after the deferred startup work settles — the distinction
     * that separates "chrome applied before show()" from "chrome fixed up a moment later".
     */
    static FxWindowFixture create(boolean zen, boolean expert, boolean simple, Consumer<MainController> onBuilt)
            throws Exception {
        return create(Files.createTempDirectory("editora-fx-test"), zen, expert, simple, List.of(), onBuilt);
    }

    /**
     * Boot a window against a caller-supplied config dir (so a test can seed {@code workspace-state.json}
     * first) and with command-line {@code FILE} targets, as {@code editora FILE} does.
     */
    static FxWindowFixture create(
            Path dir,
            boolean zen,
            boolean expert,
            boolean simple,
            List<MainController.OpenTarget> targets,
            Consumer<MainController> onBuilt)
            throws Exception {
        return create(dir, zen, expert, simple, targets, false, onBuilt);
    }

    /** As above, with {@code --no-session} (open only {@code targets}, skipping the saved session's files). */
    static FxWindowFixture create(
            Path dir,
            boolean zen,
            boolean expert,
            boolean simple,
            List<MainController.OpenTarget> targets,
            boolean noSession,
            Consumer<MainController> onBuilt)
            throws Exception {
        return FxTestSupport.callOnFx(() -> {
            boolean fresh = !savesLanguageServers(dir);
            ConfigManager bootstrap = new ConfigManager(dir);
            bootstrap.load();
            SharedConfig shared = bootstrap.shared();
            quietRemoteExecution(shared);
            quietLanguageServers(shared, fresh);
            isolateExports(shared);
            KeymapManager keymap = new KeymapManager();
            keymap.loadNamed(shared.getSettings().getKeymap());
            keymap.applyOverrides(UserKeys.overrides(shared.getSettings()));
            WindowManager wm = new WindowManager(shared, keymap, null);
            wm.decoratedForTest = !defaultWindowStyle;
            // A window a command opens has its session read in place here, so a test gets it back at once; the
            // read off the FX thread is StoresOffFxThreadFxTest's.
            wm.sessionReads = FxWindowFixture::readAndWait;
            wm.builtForTest = FxWindowFixture::readInPlace;
            MainController controller = wm.buildWindowForTest(zen, expert, simple, targets, noSession);
            onBuilt.accept(controller);
            return new FxWindowFixture(dir, shared, wm, controller);
        });
    }

    /**
     * Remote execution starts off in a test window, as it did before it became the default: mounting a remote
     * folder with it on puts the one-time host question, a modal dialog nobody here answers. A test about
     * running on a host switches it on itself.
     */
    private static void quietRemoteExecution(SharedConfig shared) {
        shared.getSettings().setRemoteExecution(false);
    }

    /**
     * Whether a fixture's windows are built decorated, the menu bar their first row, as before the extended
     * window became the default (Pauta WIN-03): the tests that look for the menu bar or the window's first row
     * were written against that. Only the window build is told ({@link WindowManager#decoratedForTest}); the
     * {@code extendedWindow} setting keeps what was stored, so a round trip of the settings sees it unchanged.
     * {@link #createWithDefaultWindowStyle} builds the window the app would.
     */
    private static volatile boolean defaultWindowStyle;

    /** As {@link #create(Path, Consumer)}, with the window built in the style the settings ask for, as the app does. */
    static FxWindowFixture createWithDefaultWindowStyle(Path dir, Consumer<SharedConfig> beforeWindows)
            throws Exception {
        defaultWindowStyle = true;
        try {
            return create(dir, beforeWindows);
        } finally {
            defaultWindowStyle = false;
        }
    }

    /** Whether {@code dir}'s settings file already says whether language servers are on. */
    private static boolean savesLanguageServers(Path dir) throws IOException {
        Path file = dir.resolve("settings.json");
        return Files.exists(file) && Files.readString(file).contains("\"lspSupport\"");
    }

    /**
     * Language servers and debugging start off in a fresh test window, as before they became the default: with them on,
     * every code file a test opens would start whatever server this machine has installed. A test about them switches
     * them on itself. A window on a config folder whose settings already say (a test that starts again on it) keeps
     * what was saved there.
     */
    private static void quietLanguageServers(SharedConfig shared, boolean fresh) {
        if (fresh) {
            shared.getSettings().setLspSupport(false);
            // Debugging too: on, a window detects the debug adapters in the background, and that detection could
            // overwrite what a test set up by hand.
            shared.getSettings().setDebugSupport(false);
        }
    }

    /**
     * Export Configuration writes its zip to the home directory; a test window writes it to a temporary folder
     * of its own, so the command sweep (which runs {@code config.export}) leaves nothing in the real home.
     */
    private static void isolateExports(SharedConfig shared) throws IOException {
        shared.setExportDirectory(Files.createTempDirectory(EXPORT_DIR_PREFIX));
    }

    private static final String EXPORT_DIR_PREFIX = "editora-fx-exports";

    /**
     * A window's session read on a thread of its own (so it waits for the config writes queued before it, as the
     * app's does) while the command waits for it: the window is built before the command returns.
     */
    static void readAndWait(Runnable read) {
        try {
            Thread.ofVirtual().name("window-session-read").start(read).join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Has a test window do in place, on the FX thread, the file work the app hands to threads of its own
     * (PERF-01, Pauta 6.2.0): snippet and template files, project settings, shared run configurations. A test
     * then sees the result as its step returns, as it did before the work left the FX thread; the work off the
     * FX thread itself is StoresOffFxThreadFxTest's.
     */
    static void readInPlace(MainController controller) {
        if (controller.snippetCoordinator != null) {
            controller.snippetCoordinator.manager().fileWork = Runnable::run;
        }
        if (controller.templateActions.templates != null) {
            controller.templateActions.templates.fileWork = Runnable::run;
        }
        controller.lspCoordinator.projectScope().reads = Runnable::run;
        controller.runConfigurations.sharedFiles = Runnable::run;
    }

    /**
     * Boot a default window after {@code beforeWindows} has prepared the shared config — the place where
     * {@code App.start} does its own pre-window wiring (claiming the config dir, for one).
     */
    static FxWindowFixture create(Path dir, Consumer<SharedConfig> beforeWindows) throws Exception {
        return create(dir, beforeWindows, true);
    }

    /**
     * As {@link #create(Path, Consumer)}, but the window does its file work where the app does it: off the FX
     * thread, on the threads that own it (StoresOffFxThreadFxTest).
     */
    static FxWindowFixture createWithFileWorkOffThread(Path dir, Consumer<SharedConfig> beforeWindows)
            throws Exception {
        return create(dir, beforeWindows, false);
    }

    private static FxWindowFixture create(Path dir, Consumer<SharedConfig> beforeWindows, boolean inPlace)
            throws Exception {
        return FxTestSupport.callOnFx(() -> {
            boolean fresh = !savesLanguageServers(dir);
            ConfigManager bootstrap = new ConfigManager(dir);
            bootstrap.load();
            SharedConfig shared = bootstrap.shared();
            quietRemoteExecution(shared);
            quietLanguageServers(shared, fresh);
            isolateExports(shared);
            beforeWindows.accept(shared);
            appTheme(shared);
            // What the launch's prefetch looks at for the first window (FirstWindowPrep): which servers run
            // Editora's own copy. Done here, in the fixture's own set-up, so the window applies its support at once.
            LspServerCommands.prepareOwnCopies(shared.getSettings(), bootstrap.getConfigDir());
            KeymapManager keymap = new KeymapManager();
            keymap.loadNamed(shared.getSettings().getKeymap());
            keymap.applyOverrides(UserKeys.overrides(shared.getSettings()));
            WindowManager wm = new WindowManager(shared, keymap, null);
            wm.decoratedForTest = !defaultWindowStyle;
            if (inPlace) {
                // A window a command opens has its session read in place here, so a test gets it back at once;
                // the read off the FX thread is StoresOffFxThreadFxTest's.
                wm.sessionReads = FxWindowFixture::readAndWait;
                wm.builtForTest = FxWindowFixture::readInPlace;
            }
            MainController controller = wm.buildWindowForTest();
            return new FxWindowFixture(dir, shared, wm, controller);
        });
    }

    /**
     * Applies the app theme of {@code shared}'s settings, as {@code App.start} does before the first window: the theme
     * is app-wide (the user-agent stylesheet), so without this a window took whichever theme an earlier test in the JVM
     * left (SettingsModifiedFxTest picks Editora Dark in its Settings window), and AdeVisualSystemFxTest's light
     * transcript came out dark on the CI shard that ran the two together. FX thread.
     */
    static void appTheme(SharedConfig shared) {
        Themes.applyAppTheme(shared.getSettings().getTheme());
    }

    /**
     * Makes this a project window on a plain folder of its own (under {@link #configDir}, so {@link #dispose()}
     * removes it), the way {@code WindowManager} builds one, and returns that folder. Run configurations exist
     * only in a project window. Idempotent: the same folder and project every time.
     */
    Path useProject() throws Exception {
        Path root = Files.createDirectories(configDir.resolve("project"));
        FxTestSupport.runOnFx(() -> {
            shared.getSettings().setProjectSupport(true); // a window has a project only while the feature is on
            controller.setWindowContext(windowManager, new Project("fx-test", "fx-test", root.toString()));
        });
        return root;
    }

    /**
     * Launches {@code --single-window} the way {@code App.start} does, but with no session read before the toolkit
     * (no bootstrap): the window's session is read off the FX thread and the window built when it lands.
     */
    static FxWindowFixture launchWithoutReadAhead(Path dir) throws Exception {
        Object[] made = FxTestSupport.callOnFx(() -> {
            ConfigManager bootstrap = new ConfigManager(dir);
            bootstrap.load();
            SharedConfig shared = bootstrap.shared();
            quietRemoteExecution(shared);
            quietLanguageServers(shared, !savesLanguageServers(dir));
            isolateExports(shared);
            appTheme(shared);
            KeymapManager keymap = new KeymapManager();
            keymap.loadNamed(shared.getSettings().getKeymap());
            keymap.applyOverrides(UserKeys.overrides(shared.getSettings()));
            WindowManager wm = new WindowManager(shared, keymap, null);
            wm.decoratedForTest = !defaultWindowStyle;
            wm.launch(new Stage(), null, List.of(), false, false, null, false, "", false);
            return new Object[] {shared, wm};
        });
        WindowManager wm = (WindowManager) made[1];
        SettingsRig.awaitFx(
                "the window built once its session was read",
                () -> !FxTestSupport.<List<?>>field(wm, "windows").isEmpty());
        MainController controller = FxTestSupport.callOnFx(() -> (MainController) FxTestSupport.call(
                FxTestSupport.<List<?>>field(wm, "windows").get(0), "controller", new Class<?>[] {}));
        return new FxWindowFixture(dir, (SharedConfig) made[0], wm, controller);
    }

    /** Boots the production {@code --diff-ui LEFT RIGHT} path against an isolated config directory. */
    static FxWindowFixture createDiff(Path dir, Path left, Path right, Consumer<MainController> onBuilt)
            throws Exception {
        return FxTestSupport.callOnFx(() -> {
            boolean fresh = !savesLanguageServers(dir);
            ConfigManager bootstrap = new ConfigManager(dir);
            bootstrap.load();
            SharedConfig shared = bootstrap.shared();
            quietRemoteExecution(shared);
            quietLanguageServers(shared, fresh);
            isolateExports(shared);
            KeymapManager keymap = new KeymapManager();
            keymap.loadNamed(shared.getSettings().getKeymap());
            keymap.applyOverrides(UserKeys.overrides(shared.getSettings()));
            WindowManager wm = new WindowManager(shared, keymap, null);
            wm.decoratedForTest = !defaultWindowStyle;
            // A window a command opens has its session read in place here, so a test gets it back at once; the
            // read off the FX thread is StoresOffFxThreadFxTest's.
            wm.sessionReads = FxWindowFixture::readAndWait;
            wm.builtForTest = FxWindowFixture::readInPlace;
            MainController controller = wm.buildDiffWindowForTest(new WindowManager.DiffUiRequest(left, right));
            onBuilt.accept(controller);
            return new FxWindowFixture(dir, shared, wm, controller);
        });
    }

    /** Hides every showing window {@code owner} owns, directly or through another, the deepest first. */
    static void closeOwnedWindows(Window owner) {
        List<Window> owned = new ArrayList<>();
        for (Window w : Window.getWindows()) {
            if (w != owner && w.isShowing() && depthBelow(w, owner) > 0) {
                owned.add(w);
            }
        }
        owned.sort(Comparator.comparingInt((Window w) -> depthBelow(w, owner)).reversed());
        RuntimeException failure = null;
        for (Window w : owned) {
            try {
                w.hide();
            } catch (RuntimeException e) {
                failure = combineRuntime(failure, e);
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    /** How many owners up from {@code w} {@code owner} is, or 0 if it is not one of them. */
    private static int depthBelow(Window w, Window owner) {
        int depth = 0;
        for (Window at = ownerOf(w); at != null; at = ownerOf(at)) {
            depth++;
            if (at == owner) {
                return depth;
            }
        }
        return 0;
    }

    private static @org.jspecify.annotations.Nullable Window ownerOf(Window w) {
        return w instanceof Stage s ? s.getOwner() : w instanceof PopupWindow p ? p.getOwnerWindow() : null;
    }

    /**
     * Force-dispose the test window without invoking user-facing close prompts, then stop every resource
     * owner created by this fixture before deleting its config directory.
     */
    synchronized void dispose() throws Exception {
        if (disposed) {
            return;
        }
        disposed = true;
        Exception failure = null;
        try {
            FxTestSupport.runOnFx(() -> {
                RuntimeException cleanupFailure = null;
                // The ADE window is not one of the IDE windows below. Left built, its sessions stayed subscribed to
                // app-wide state (ClaudePlanUsage.global()'s listeners), which held this window manager and every
                // window of it for the rest of the JVM: some 170 MB each time, and CommandSweepFxTest opens one in
                // every state. Disposed as a quit disposes it, which a test that already did so makes a no-op.
                AdeWindow ade = windowManager.ade();
                if (ade != null) {
                    try {
                        closeOwnedWindows(ade.stage());
                        ade.saveForQuit();
                        // As AdeWindows.saveForQuit does at a quit: the app-wide tray lets go of the window it
                        // attached to, which otherwise kept this window manager for the rest of the JVM.
                        AdeTray.get().detach();
                        ade.stage().close();
                    } catch (RuntimeException e) {
                        cleanupFailure = combineRuntime(cleanupFailure, e);
                    }
                }
                List<?> holders = List.copyOf(FxTestSupport.<List<?>>field(windowManager, "windows"));
                for (Object holder : holders) {
                    MainController ownedController =
                            (MainController) FxTestSupport.call(holder, "controller", new Class<?>[] {});
                    Stage ownedStage = (Stage) FxTestSupport.call(holder, "stage", new Class<?>[] {});
                    // Every window this one owns closes first, as a desktop closes them with their owner and
                    // the headless platform does not, and while this window's services still run: a close
                    // can do work (Settings commits the field being typed in, which re-applies every window).
                    // A prompt this window raised late (an external-change question after a focus check, say)
                    // would otherwise be the "next dialog" of whichever test runs after it, and a Settings
                    // window left showing was hidden by a later test, its commit then reaching this window's
                    // shut-down workers (RejectedExecutionException in PerfBudgetFxTest's hideOtherWindows).
                    try {
                        closeOwnedWindows(ownedStage);
                    } catch (RuntimeException e) {
                        cleanupFailure = combineRuntime(cleanupFailure, e);
                    }
                    try {
                        ownedController.disposePlugins();
                    } catch (RuntimeException e) {
                        cleanupFailure = combineRuntime(cleanupFailure, e);
                    }
                    try {
                        ownedController.disposeWindow();
                    } catch (RuntimeException e) {
                        cleanupFailure = combineRuntime(cleanupFailure, e);
                    }
                    try {
                        ownedStage.close();
                    } catch (RuntimeException e) {
                        cleanupFailure = combineRuntime(cleanupFailure, e);
                    }
                }
                try {
                    // The app theme is app-wide too: a theme this window's Settings applied must not reach the next
                    // test, which may make its window without this fixture.
                    Themes.applyAppTheme(Themes.DEFAULT);
                } catch (RuntimeException e) {
                    cleanupFailure = combineRuntime(cleanupFailure, e);
                }
                try {
                    // An MCP server no window owns (the ADE's) is app-wide state: it must not reach the next test.
                    WindowMcpSupport.stopUnowned(shared.getSettings(), true);
                } catch (RuntimeException e) {
                    cleanupFailure = combineRuntime(cleanupFailure, e);
                }
                try {
                    windowManager.projectServices().closeAll(); // folder services a test leased past its windows
                } catch (RuntimeException e) {
                    cleanupFailure = combineRuntime(cleanupFailure, e);
                }
                try {
                    FxTestSupport.<PluginManager>field(windowManager, "pluginManager")
                            .closeAll();
                } catch (RuntimeException e) {
                    cleanupFailure = combineRuntime(cleanupFailure, e);
                }
                if (cleanupFailure != null) {
                    throw cleanupFailure;
                }
            });
        } catch (Exception e) {
            failure = e;
        }
        try {
            // Controller shutdown can release worker completions that were already queued for the FX thread.
            // Let those callbacks observe sessionClosed before shutting down the shared config writer.
            FxTestSupport.drainFx();
        } catch (Exception e) {
            failure = combine(failure, e);
        }
        try {
            awaitServersGone(configDir);
        } catch (RuntimeException e) {
            failure = combine(failure, e);
        }
        try {
            awaitAgentsGone(agentsBefore);
        } catch (RuntimeException e) {
            failure = combine(failure, e);
        }
        try {
            if (!keepSharedConfigRunning) {
                shared.shutdown();
            }
        } catch (RuntimeException e) {
            failure = combine(failure, e);
        }
        try {
            windowManager.recovery().close(); // its worker thread and session lock; a no-op if never used
        } catch (RuntimeException e) {
            failure = combine(failure, e);
        }
        try {
            if (!keepConfigDir) {
                deleteRecursively(configDir);
            }
        } catch (IOException e) {
            failure = combine(failure, e);
        }
        try {
            // Only the folder isolateExports made: a test that moved the export elsewhere keeps that place.
            if (exportDir.getFileName().toString().startsWith(EXPORT_DIR_PREFIX)) {
                deleteRecursively(exportDir);
            }
        } catch (IOException e) {
            failure = combine(failure, e);
        }
        if (failure != null) {
            throw failure;
        }
    }

    /**
     * Waits for the programs this window started with its config folder on their command line (JDT LS's
     * {@code -data <configDir>/jdtls-workspaces/…}) to exit, and ends any still running after 30 s. Closing a window
     * asks its servers to stop without waiting for them; JDT LS goes on writing its workspace while it stops, and
     * the folder is deleted next (by {@link #dispose()} or by the test's {@code @TempDir}).
     */
    private static void awaitServersGone(Path configDir) {
        Set<String> names = new HashSet<>();
        names.add(configDir.toAbsolutePath().toString());
        try {
            names.add(configDir.toRealPath().toString()); // macOS: /var/folders/… is /private/var/folders/…
        } catch (IOException e) {
            // gone already: the absolute name is all there is
        }
        List<ProcessHandle> servers = ProcessHandle.current()
                .descendants()
                .filter(p -> p.info()
                        .commandLine()
                        .map(line -> names.stream().anyMatch(line::contains))
                        .orElse(false))
                .toList();
        if (servers.isEmpty()) {
            return;
        }
        try {
            CompletableFuture.allOf(servers.stream().map(ProcessHandle::onExit).toArray(CompletableFuture[]::new))
                    .get(30, TimeUnit.SECONDS);
        } catch (TimeoutException | ExecutionException e) {
            servers.forEach(ProcessHandle::destroyForcibly);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            servers.forEach(ProcessHandle::destroyForcibly);
        }
    }

    /** The agent programs running now ({@link ProcessKind#AGENT}, as {@link ProcessRegistry} tracks them). */
    private static Set<Process> agents() {
        Set<Process> found = new HashSet<>();
        for (ProcessRegistry.Tracked t : ProcessRegistry.tracked()) {
            if (t.label().kind() == ProcessKind.AGENT) {
                found.add(t.process());
            }
        }
        return found;
    }

    /**
     * Stops the agent programs started since this fixture was built and waits for them to end. Closing an ADE window
     * stops its agents ({@link ProcessRegistry#killTree}: asked first, forced {@link ProcessRegistry#GRACE_MS}
     * later) without waiting for them, and an agent works in the test's folder (a session's worktree): one still
     * ending after the test was a program in the {@code @TempDir} as JUnit deleted it, which Windows refuses while
     * it is the program's working folder. An agent no window stopped (a test that left its ADE open) is stopped here.
     */
    private static void awaitAgentsGone(Set<Process> before) {
        List<Process> started =
                agents().stream().filter(p -> !before.contains(p)).toList();
        if (started.isEmpty()) {
            return;
        }
        started.forEach(ProcessRegistry::killTree);
        try {
            CompletableFuture.allOf(started.stream().map(Process::onExit).toArray(CompletableFuture[]::new))
                    .get(30, TimeUnit.SECONDS);
        } catch (TimeoutException | ExecutionException e) {
            started.forEach(Process::destroyForcibly);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            started.forEach(Process::destroyForcibly);
        }
    }

    @Override
    public void close() throws Exception {
        dispose();
    }

    private static Exception combine(Exception first, Exception next) {
        if (first == null) {
            return next;
        }
        first.addSuppressed(next);
        return first;
    }

    private static RuntimeException combineRuntime(RuntimeException first, RuntimeException next) {
        if (first == null) {
            return next;
        }
        first.addSuppressed(next);
        return first;
    }

    private static void deleteRecursively(Path root) throws IOException {
        IOException[] failure = {null};
        BooleanSupplier deleted = () -> {
            failure[0] = deletePass(root);
            return !Files.exists(root);
        };
        // A language server asked to stop may still write its workspace under root for a moment (jdtls's .metadata),
        // and nothing tells when it is done: a failed pass is tried again after each FX pulse, for up to about five
        // seconds, rather than racing it (QUAL-07: no sleep).
        if (!deleted.getAsBoolean() && !Platform.isFxApplicationThread()) {
            try {
                if (Await.holdsWithin(deleted, Duration.ofSeconds(5))) {
                    return;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (Files.exists(root)) {
            throw failure[0] == null ? new IOException("Failed to delete test directory " + root) : failure[0];
        }
    }

    /** Deletes {@code path}; on Windows a read-only file (git's objects are) loses the flag first. */
    private static void deleteEvenIfReadOnly(Path path) throws IOException {
        try {
            Files.deleteIfExists(path);
        } catch (AccessDeniedException e) {
            DosFileAttributeView dos = Files.getFileAttributeView(path, DosFileAttributeView.class);
            if (dos == null || !Os.isWindows()) {
                throw e;
            }
            dos.setReadOnly(false);
            Files.deleteIfExists(path);
        }
    }

    /** One pass over the tree, deepest first; the failure that stopped it, or null. */
    private static IOException deletePass(Path root) {
        if (!Files.exists(root)) {
            return null;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                deleteEvenIfReadOnly(path);
            }
            return null;
        } catch (IOException e) {
            return e;
        } catch (UncheckedIOException e) {
            // Files.walk wraps a file disappearing during traversal. Retry the whole tree; a persistent
            // resource leak still fails when the root remains after the bounded attempts.
            return e.getCause();
        }
    }
}
