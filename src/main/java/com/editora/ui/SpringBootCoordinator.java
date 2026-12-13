package com.editora.ui;

import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.scene.layout.Region;

import com.editora.build.SpringBoot;
import com.editora.build.SpringBootRun;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.config.RunConfiguration;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspManager;
import com.editora.lsp.RootResolver;
import com.editora.lsp.SpringBootBeans;
import com.editora.lsp.SpringBootLive;
import com.editora.lsp.SpringBootServer;
import com.editora.lsp.SpringBootStructure;
import com.editora.run.SpringBootLaunch;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Spring Boot in the window, beyond its language server: the <b>Spring Boot</b> tool window (the project's request
 * mappings, beans, configuration classes and the other groups the Spring Boot server finds, each opening its source;
 * a request mapping becomes an HTTP Client request), and converting a configuration file between
 * {@code .properties} and {@code .yml} through the server.
 *
 * <p>The tool window is available in a Spring Boot project (looked for off the FX thread when the window's build
 * tools are detected). Its structure comes from the Spring Boot server ({@code sts/spring-boot/structure}), started
 * for the project when it is not running: never in a folder that is not trusted, nor when the server is switched off
 * or not installed, which the window then says, with Install for the last.
 */
final class SpringBootCoordinator {

    /** What the coordinator needs from its window. */
    interface Ops {
        /**
         * Runs the project's Spring Boot app: its first Spring Boot configuration, else one made for its application
         * class (the Running app tab's Run Spring Boot App).
         */
        default void runSpringBootApp() {}

        /** The Spring Boot configuration this window runs its app with, or null. On the FX thread. */
        default @Nullable RunConfiguration springBootRunConfig() {
            return null;
        }

        /**
         * The environment that app inherits where it runs, read when asked, off the FX thread: this machine's, a
         * remote project's host's, or a deployment's host's while its connection is open (none, rather than this
         * machine's, while it is not). Chosen on the FX thread.
         */
        default Supplier<Map<String, String>> springBootEnvironment() {
            return Map::of;
        }

        LspManager lspManager();

        /** Whether the Spring Boot server is switched on in Settings. */
        boolean serverEnabled();

        /** Whether the Spring Boot server is known to be missing (detected, and not found). */
        boolean serverMissing();

        /** Installs the Spring Boot server, as its banner's Install does. */
        void installServer();

        /** The window's project folder, or null. */
        @Nullable
        Path projectRoot();

        /** Whether {@code folder} is trusted. */
        boolean trusted(Path folder);

        /** Opens {@code file} with the caret at 1-based {@code line} and {@code column}. */
        void openAt(Path file, int line, int column);

        /** Adds an HTTP Client request; true when it went into the active {@code .http} file. */
        boolean addHttpRequest(String request);

        void setToolWindowAvailable(boolean available);

        boolean isToolWindowOpen();

        void toggleToolWindow();

        /**
         * Opens {@code file} in the editor and replaces its text with {@code edit}'s answer (undoable, not saved);
         * {@code done} hears whether it changed: false when the file did not open or {@code edit} answered null.
         */
        void editInEditor(
                Path file, java.util.function.Function<String, @Nullable String> edit, Consumer<Boolean> done);
    }

    /** How long the structure may take: the first one indexes the project. */
    static final Duration STRUCTURE_TIMEOUT = Duration.ofSeconds(120);

    private final CoordinatorHost host;
    private final Ops ops;
    private final Executor background;
    private @Nullable SpringBootPanel panel;

    /** The project the tool window shows, once one was found. */
    private @Nullable Path project;

    /** Bumped by each refresh: an older one's answer is dropped. */
    private long generation;

    SpringBootCoordinator(CoordinatorHost host, Ops ops) {
        this(host, ops, task -> Thread.ofVirtual().name("spring-boot").start(task));
    }

    SpringBootCoordinator(CoordinatorHost host, Ops ops, Executor background) {
        this(
                host,
                ops,
                background,
                (delay, task) -> Thread.ofVirtual().name("spring-boot-wait").start(() -> {
                    try {
                        Thread.sleep(delay);
                        Platform.runLater(task);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }));
    }

    /** As above, with how a task runs again a little later (a test runs it at once). */
    SpringBootCoordinator(
            CoordinatorHost host,
            Ops ops,
            Executor background,
            java.util.function.BiConsumer<Duration, Runnable> later) {
        this.host = host;
        this.ops = ops;
        this.background = background;
        this.later = later;
    }

    /** Runs a task again on the FX thread after a while: looking for the app, or for its live data, once more. */
    private final java.util.function.BiConsumer<Duration, Runnable> later;

    // --- The running app (live data) ------------------------------------------------------------------------------

    /**
     * The Spring Boot app Editora started, while it runs: its project, the root of the Spring Boot server that serves
     * it (its build's: a reactor's, so the same server whose live notes its Java files show), its pid, and whether it
     * is connected.
     */
    private record Live(Path project, Path server, long pid, boolean connected, boolean actuator) {}

    private @Nullable Live live;

    /** The port the app that started as {@link #livePortPid} says its web server took (0: not said yet). */
    private int livePort;

    private long livePortPid;

    /**
     * What the Running app tab says of the app now: kept, so a tab first shown later says it too (it said
     * "connecting" forever when the connect had already failed, or was never tried).
     */
    private String liveStatus = "";

    /** Whether the Running app tab offers to add the actuator, with {@link #liveStatus}. */
    private boolean offerActuator;

    /**
     * Which connect, and which read of live data, is the current one: a Refresh starts another and the older one's
     * retries stop, rather than running beside it.
     */
    private int connectRun;

    private int fetchRun;

    /** Says {@code text} on the Running app tab, now and when it is first shown. */
    private void liveStatus(String text) {
        liveStatus(text, false);
    }

    /** As above; {@code offer}: with a button that adds the actuator to the project's build. */
    private void liveStatus(String text, boolean offer) {
        liveStatus = text;
        offerActuator = offer;
        SpringBootLivePane pane = livePane();
        if (pane != null) {
            pane.showStatus(text, offer);
            pane.offerRun(live == null);
        }
    }

    /** How long, at most, the app is looked for among the local JVMs, and its live data waited for. */
    static final int LIVE_TRIES = 30;

    static final Duration LIVE_WAIT = Duration.ofSeconds(2);

    /**
     * The tries for an app whose build has no actuator: a few, in case the server reads it anyway, rather than a
     * minute of "Waiting…" before an error.
     */
    static final int NO_ACTUATOR_TRIES = 3;

    private static int tries(Live l) {
        return l.actuator() ? LIVE_TRIES : NO_ACTUATOR_TRIES;
    }

    /** The project whose build the Running app tab offers to add the actuator to. */
    private @Nullable Path actuatorProject;

    /**
     * The connect ({@link #connectRun}) in which Add actuator answered (-1: none yet): a later "no actuator" in the
     * same connect (its last try, a failed connect or read) keeps that answer, the line to add or what was added,
     * rather than putting the offer back over it. A new connect says "no actuator" again.
     */
    private int actuatorAnsweredRun = -1;

    /** Says the app has no actuator, with the button that adds it; not over Add actuator's answer in this connect. */
    private void noActuator(Live l) {
        actuatorProject = l.project();
        if (actuatorAnsweredRun == connectRun) {
            return;
        }
        liveStatus(tr("springBoot.live.noActuator", projectName(l.project()), String.valueOf(l.pid())), true);
    }

    /**
     * A Spring Boot app of {@code project} started as {@code pid}, from a Spring Boot app run configuration: the
     * Spring Boot server is asked to find it among this user's JVMs and connect to it, and its live data then fills
     * the Running app tab. Only that app: the server connects to no other process. FX thread.
     */
    void appStarted(Path project, long pid) {
        live = new Live(project, project, pid, false, true);
        if (!ops.serverEnabled() || ops.serverMissing() || !ops.trusted(project)) {
            liveStatus(tr(
                    !ops.serverEnabled()
                            ? "springBoot.disabled"
                            : ops.serverMissing() ? "springBoot.missing" : "springBoot.untrusted"));
            return;
        }
        Path window = ops.projectRoot();
        background.execute(
                () -> { // the build's root is read off the FX thread (PERF-01, Pauta 6.2.0)
                    Path server = serverRoot(project, window);
                    boolean actuator = SpringBootRun.hasActuator(project);
                    Platform.runLater(() -> {
                        Live l = live;
                        if (l != null && l.pid() == pid && !l.connected()) {
                            live = new Live(project, server, pid, false, actuator);
                            connect(pid);
                        }
                    });
                });
    }

    /**
     * The app that started as {@code pid} says its web server took {@code port} (its console's {@code Tomcat started
     * on port}): HTTP requests for its mappings go there, not to the configured {@code server.port}, which a
     * profile's file, {@code --server.port} or port 0 can make wrong. FX thread.
     */
    void appPort(long pid, int port) {
        livePortPid = pid;
        livePort = port;
    }

    /**
     * The running app's own port for a request to the project at {@code root} (null: the running app's), when the app
     * Editora started belongs to it and has said its port; else 0, and the configured one is read instead.
     */
    private int livePortFor(@Nullable Path root) {
        Live l = live;
        return l != null
                        && livePort > 0
                        && livePortPid == l.pid()
                        && (root == null || l.project().startsWith(root))
                ? livePort
                : 0;
    }

    /** The app that started as {@code pid} ended: the server lets it go, and the Running app tab says so. FX thread. */
    void appStopped(long pid) {
        Live was = live;
        if (was == null || was.pid() != pid) {
            return;
        }
        live = null;
        if (was.connected()) {
            ops.lspManager()
                    .projectCommand(
                            was.server(),
                            SpringBootServer.PROPERTIES_LANGUAGE_ID,
                            SpringBootLive.DISCONNECT,
                            SpringBootLive.process(pid),
                            Duration.ofSeconds(10),
                            (r, e) -> {});
        }
        // Still offered once the app ended: it is what the next run needs for live data.
        liveStatus(tr("springBoot.live.ended", projectName(was.project()), String.valueOf(pid)), !was.actuator());
    }

    /**
     * Adds the actuator starter to the build of the app that has none, in the editor (undoable, for the user to
     * save); a build it cannot place it in gets the line to add instead. The build file is found off the FX thread.
     */
    void addActuator() {
        Path p = actuatorProject;
        if (p == null) {
            return;
        }
        background.execute(() -> {
            Path build = SpringBootRun.buildFile(p);
            Platform.runLater(() -> {
                Path fileName = build == null ? null : build.getFileName();
                if (build == null || fileName == null) {
                    actuatorAnswer(
                            tr("springBoot.live.actuatorManual", "pom.xml", SpringBootRun.actuatorLine("pom.xml")));
                    return;
                }
                String name = fileName.toString();
                ops.editInEditor(
                        build,
                        text -> SpringBootRun.withActuator(name, text),
                        changed -> actuatorAnswer(
                                changed
                                        ? tr("springBoot.live.actuatorAdded", name)
                                        : tr(
                                                "springBoot.live.actuatorManual",
                                                name,
                                                SpringBootRun.actuatorLine(name))));
            });
        });
    }

    /** Says Add actuator's answer, which the current connect's later "no actuator" leaves in place. */
    private void actuatorAnswer(String text) {
        actuatorAnsweredRun = connectRun;
        liveStatus(text);
    }

    /**
     * Opens the source of the running app's request mapping {@code m}: the Structure tab's row for the same path and
     * method (the live data names a handler, not a file). Says so when the structure has none.
     */
    void openLive(SpringBootLive.Mapping m) {
        SpringBootPanel p = panel;
        SpringBootStructure.Node node = p == null ? null : p.mappingNode(m.paths(), m.methods());
        if (node != null && node.file() != null) {
            open(node);
        } else {
            host.setStatus(tr("status.springBoot.noSource", m.handler()));
        }
    }

    private boolean current(long pid) {
        return live != null && live.pid() == pid;
    }

    /** Starts looking for the app that started as {@code pid}, and connecting to it; an earlier look stops. */
    private void connect(long pid) {
        Live l = live;
        if (l == null || l.pid() != pid) {
            return;
        }
        int run = ++connectRun; // first: a new connect says "no actuator" again, after an earlier one's answer
        if (l.actuator()) {
            liveStatus(tr("springBoot.live.connecting", projectName(l.project()), String.valueOf(pid)));
        } else {
            noActuator(l); // said at once, while the few tries run
        }
        findAndConnect(pid, 0, run);
    }

    private void findAndConnect(long pid, int attempt, int run) {
        Live l = live;
        if (l == null || l.pid() != pid || run != connectRun) {
            return;
        }
        LspManager lsp = ops.lspManager();
        lsp.projectCommand(
                l.server(),
                SpringBootServer.PROPERTIES_LANGUAGE_ID,
                SpringBootLive.LIST,
                List.of(),
                Duration.ofSeconds(30),
                (found, error) -> {
                    if (!current(pid) || run != connectRun) {
                        return;
                    }
                    if (error != null || !SpringBootLive.lists(found, pid)) {
                        if (attempt + 1 < tries(l)) {
                            later.accept(LIVE_WAIT, () -> findAndConnect(pid, attempt + 1, run));
                        } else if (!l.actuator()) {
                            noActuator(l);
                        } else {
                            liveFailed(pid, error == null ? tr("springBoot.live.notFound") : firstLine(error));
                        }
                        return;
                    }
                    lsp.projectCommand(
                            l.server(),
                            SpringBootServer.PROPERTIES_LANGUAGE_ID,
                            SpringBootLive.CONNECT,
                            SpringBootLive.process(pid),
                            Duration.ofSeconds(30),
                            (r, failed) -> {
                                if (!current(pid) || run != connectRun) {
                                    return;
                                }
                                if (failed != null) {
                                    if (l.actuator()) {
                                        liveFailed(pid, firstLine(failed));
                                    } else {
                                        noActuator(l);
                                    }
                                    return;
                                }
                                live = new Live(l.project(), l.server(), pid, true, l.actuator());
                                fetchLive(pid);
                            });
                });
    }

    private void liveFailed(long pid, String why) {
        liveStatus(tr("springBoot.live.failed", String.valueOf(pid), why));
    }

    /** Starts reading the endpoint the Running app tab shows; an earlier read's retries stop. */
    private void fetchLive(long pid) {
        fetchLive(pid, 0, ++fetchRun);
    }

    /** Reads the endpoint the Running app tab shows; the app's live data may take a few seconds to be there. */
    private void fetchLive(long pid, int attempt, int run) {
        Live l = live;
        SpringBootLivePane pane = livePane();
        if (l == null || l.pid() != pid || !l.connected() || pane == null || run != fetchRun) {
            return;
        }
        SpringBootLive.Endpoint endpoint = pane.endpoint();
        ops.lspManager()
                .projectCommand(
                        l.server(),
                        SpringBootServer.PROPERTIES_LANGUAGE_ID,
                        SpringBootLive.GET,
                        SpringBootLive.get(pid, endpoint),
                        Duration.ofSeconds(30),
                        (answer, error) -> {
                            if (!current(pid) || pane.endpoint() != endpoint || run != fetchRun) {
                                return;
                            }
                            if (error != null) {
                                if (attempt + 1 < tries(l)) {
                                    if (l.actuator()) {
                                        liveStatus(tr(
                                                "springBoot.live.waiting",
                                                projectName(l.project()),
                                                String.valueOf(pid)));
                                    }
                                    later.accept(LIVE_WAIT, () -> fetchLive(pid, attempt + 1, run));
                                } else if (!l.actuator()) {
                                    noActuator(l);
                                } else {
                                    liveFailed(pid, firstLine(error));
                                }
                                return;
                            }
                            String running =
                                    tr("springBoot.live.connected", projectName(l.project()), String.valueOf(pid));
                            liveStatus = running;
                            offerActuator = false;
                            switch (endpoint) {
                                case MAPPINGS -> {
                                    List<SpringBootLive.Mapping> mappings = SpringBootLive.mappings(answer);
                                    pane.showRows(
                                            running,
                                            mappings.stream()
                                                    .map(SpringBootLive.Mapping::label)
                                                    .toList(),
                                            mappings);
                                }
                                case BEANS -> pane.showRows(running, SpringBootLive.beans(answer), List.of());
                                case PROPERTIES ->
                                    pane.showRows(
                                            running,
                                            SpringBootLive.properties(answer).stream()
                                                    .map(SpringBootLive.Property::label)
                                                    .toList(),
                                            List.of());
                            }
                        });
    }

    /**
     * Adds an HTTP Client request for the running app's request mapping {@code m}, on the port the app said it took
     * (its project's configured one until it says).
     */
    void createLiveHttpRequest(SpringBootLive.Mapping m) {
        Live l = live;
        String path = m.paths().isEmpty() ? "/" : m.paths().get(0);
        SpringBootStructure.Mapping mapping = new SpringBootStructure.Mapping(path, m.methods());
        createHttpRequest(mapping, l == null ? project : l.project());
    }

    private @Nullable SpringBootLivePane livePane() {
        return panel == null ? null : panel.live();
    }

    private static String projectName(Path project) {
        Path name = project.getFileName();
        return name == null ? project.toString() : name.toString();
    }

    void registerCommands(CommandRegistry registry) {
        registry.register(Command.of("tool.springBoot", ops::toggleToolWindow));
        registry.register(Command.of("springBoot.refresh", () -> {
            SpringBootPanel p = panel;
            if (!ops.isToolWindowOpen()) {
                ops.toggleToolWindow(); // its first show refreshes it
            } else if (p != null) {
                p.refreshActive();
            } else {
                refresh();
            }
        }));
        registry.register(Command.of("springBoot.openSelected", () -> onSelected(SpringBootPanel::openSelected)));
        registry.register(Command.of("springBoot.httpRequest", () -> onSelected(SpringBootPanel::httpRequestSelected)));
        registry.register(Command.of("springBoot.propertiesToYaml", () -> convert(true)));
        registry.register(Command.of("springBoot.yamlToProperties", () -> convert(false)));
    }

    /** Runs a row command on the tool window's selected row, or says to select one first. */
    private void onSelected(java.util.function.Predicate<SpringBootPanel> action) {
        SpringBootPanel p = panel;
        if (p == null || !action.test(p)) {
            host.setStatus(tr("status.rows.selectFirst", tr("toolwindow.springBoot")));
        }
    }

    /** The tool window's content, made on its first show; showing it asks for the structure. */
    Region panel() {
        if (panel == null) {
            SpringBootLivePane livePane = new SpringBootLivePane(
                    endpoint -> {
                        Live l = live;
                        if (l != null && l.connected()) {
                            fetchLive(l.pid());
                        }
                    },
                    () -> {
                        Live l = live;
                        if (l != null && ops.serverEnabled() && !ops.serverMissing() && ops.trusted(l.project())) {
                            if (l.connected()) {
                                fetchLive(l.pid());
                            } else {
                                connect(l.pid()); // the look under way stops: one at a time
                            }
                        }
                    },
                    this::createLiveHttpRequest,
                    this::openLive,
                    this::addActuator,
                    ops::runSpringBootApp);
            panel = new SpringBootPanel(
                    this::refresh,
                    this::open,
                    this::createHttpRequest,
                    ops::installServer,
                    () -> onAddStarters.run(),
                    livePane);
            refresh();
            Live l = live;
            if (l != null || !liveStatus.isEmpty()) { // an app started (or ended) before the window was first shown
                livePane.showStatus(liveStatus, offerActuator);
                livePane.offerRun(l == null);
                if (l != null && l.connected()) {
                    fetchLive(l.pid());
                }
            }
        }
        return panel;
    }

    /**
     * Makes the tool window available when the window's project is a Spring Boot project. Its build files are read
     * off the FX thread.
     */
    void refreshAvailability() {
        Path root = ops.projectRoot();
        if (root == null) {
            ops.setToolWindowAvailable(false);
            return;
        }
        background.execute(() -> {
            // An aggregator (its own build only lists the modules) is one when a module is.
            boolean boot;
            try {
                boot = SpringBoot.inSpringBootProject(root.resolve("pom.xml")) || SpringBoot.modulesUseSpringBoot(root);
            } catch (UncheckedIOException unreadable) {
                // A remote project whose connection closed meanwhile (the window closing): its SFTP file system
                // throws from Files.exists. Not one, rather than an uncaught exception on this thread.
                boot = false;
            }
            boolean available = boot;
            Platform.runLater(() -> ops.setToolWindowAvailable(available));
        });
    }

    /**
     * Asks the Spring Boot server for the project's structure: the active file's project when it has one (a module
     * of a reactor), else the window's. Says why when it cannot be asked.
     */
    void refresh() {
        refresh(false);
    }

    /**
     * As {@link #refresh()}; {@code quietly} (the index changed) keeps a tree already shown, with its folding,
     * selection and scroll, until the new answer replaces it, rather than "Loading…" on every save.
     */
    private void refresh(boolean quietly) {
        SpringBootPanel p = panel;
        if (p == null) {
            return;
        }
        long asked = ++generation;
        EditorBuffer active = host.activeBuffer();
        Path from = active == null || active.getPath() == null ? ops.projectRoot() : active.getPath();
        Path fallback = ops.projectRoot();
        if (!quietly || !p.showingTree()) {
            p.showMessage(tr("springBoot.loading"), false);
        }
        background.execute(() -> {
            Path found = bootProject(from, fallback);
            Path server = found == null ? null : serverRoot(found, fallback);
            Platform.runLater(() -> {
                if (asked == generation) {
                    ask(p, found, server, asked);
                }
            });
        });
    }

    /**
     * The Spring Boot project of {@code from} (a file or folder in it: a module of a reactor), else {@code fallback}
     * (the window's project) when that is one; null when neither is. Reads build files: off the FX thread.
     */
    private static @Nullable Path bootProject(@Nullable Path from, @Nullable Path fallback) {
        Path root = from == null ? null : SpringBoot.projectRoot(from);
        if (root != null && SpringBoot.inSpringBootProject(root.resolve("pom.xml"))) {
            return root;
        }
        return fallback != null && SpringBoot.inSpringBootProject(fallback.resolve("pom.xml")) ? fallback : null;
    }

    /**
     * The root of the Spring Boot server that serves {@code project}: its build's (the reactor or Gradle build it is
     * a module of), as {@link LspCoordinator} roots the server for the project's files. One server on that root
     * models every module; a module's own root started a second one, whose live data the Java files' notes never
     * saw. Reads build files: off the FX thread.
     */
    static Path serverRoot(Path project, @Nullable Path window) {
        return RootResolver.javaBuildRoot(project, window);
    }

    private void ask(SpringBootPanel p, @Nullable Path root, @Nullable Path server, long asked) {
        if (root == null) {
            p.showMessage(tr("springBoot.noProject"), false);
            return;
        }
        if (!ops.serverEnabled()) {
            p.showMessage(tr("springBoot.disabled"), false);
            return;
        }
        if (ops.serverMissing()) {
            p.showMessage(tr("springBoot.missing"), true);
            return;
        }
        if (!ops.trusted(root)) {
            p.showMessage(tr("springBoot.untrusted"), false);
            return;
        }
        project = root;
        ops.lspManager()
                .projectCommand(
                        server != null ? server : root,
                        SpringBootServer.PROPERTIES_LANGUAGE_ID,
                        SpringBootStructure.COMMAND,
                        SpringBootStructure.arguments(),
                        STRUCTURE_TIMEOUT,
                        (result, error) -> {
                            if (asked != generation) {
                                return;
                            }
                            if (error != null) {
                                p.showMessage(tr("springBoot.failed", firstLine(error)), false);
                                return;
                            }
                            List<SpringBootStructure.Node> nodes = SpringBootStructure.parse(result);
                            if (nodes.isEmpty()) {
                                p.showMessage(tr("springBoot.empty"), false);
                            } else {
                                p.show(nodes);
                            }
                        });
    }

    private static String firstLine(Throwable error) {
        Throwable cause = error.getCause() != null ? error.getCause() : error;
        String message = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
        int nl = message.indexOf('\n');
        return nl < 0 ? message : message.substring(0, nl);
    }

    // --- The bean index (the Map's Spring layer, the spring_* agent and MCP tools) ---------------------------------

    /**
     * A project's bean index as asked: the project, its beans, or why there are none (English, for an agent).
     * {@code waiting}: none yet, as the server running for the project has not read it yet (it tells when it has).
     */
    record Index(
            @Nullable Path project,
            List<SpringBootBeans.Bean> beans,
            @Nullable String problem,
            boolean waiting) {
        Index {
            beans = List.copyOf(beans);
        }

        Index(@Nullable Path project, List<SpringBootBeans.Bean> beans) {
            this(project, beans, null, false);
        }

        static Index failed(@Nullable Path project, String problem) {
            return new Index(project, List.of(), problem, false);
        }
    }

    /**
     * Asks the Spring Boot server for the bean index of {@code from}'s Spring Boot project (a file or folder in it;
     * else the window's project). {@code start}: start the server when it is not running, as an explicit question
     * does; else (the Map) only a server already running is asked. Answered on the FX thread. FX thread.
     */
    void index(@Nullable Path from, boolean start, Consumer<Index> answer) {
        Path fallback = ops.projectRoot();
        background.execute(() -> {
            Path found = bootProject(from, fallback);
            Path server = found == null ? null : serverRoot(found, fallback);
            Platform.runLater(() -> askIndex(found, server, start, answer));
        });
    }

    private void askIndex(@Nullable Path root, @Nullable Path server, boolean start, Consumer<Index> answer) {
        LspManager lsp = ops.lspManager();
        if (root == null) {
            answer.accept(
                    Index.failed(null, "Not a Spring Boot project (no Spring Boot in its pom.xml or Gradle build)."));
            return;
        }
        Path serverOf = server != null ? server : root;
        String problem = !ops.serverEnabled()
                ? "The Spring Boot language server is switched off in Settings."
                : ops.serverMissing()
                        ? "The Spring Boot language server is not installed."
                        : !ops.trusted(root)
                                ? "The project folder is not trusted, so no language server runs for it."
                                : !start && !lsp.projectServerRunning(serverOf, SpringBootServer.PROPERTIES_LANGUAGE_ID)
                                        ? "The Spring Boot language server is not running for this project."
                                        : null;
        if (problem != null) {
            answer.accept(Index.failed(root, problem));
            return;
        }
        lsp.projectCommand(
                serverOf,
                SpringBootServer.PROPERTIES_LANGUAGE_ID,
                SpringBootBeans.PROJECT_INFO,
                SpringBootBeans.projectInfoArguments(LspManager.documentUri(root)),
                STRUCTURE_TIMEOUT,
                (info, error) -> {
                    String name = SpringBootBeans.projectName(info);
                    if (name != null) {
                        projectNames.put(root, name); // what spring/index/updated will call it
                    }
                    if (error != null) {
                        answer.accept(
                                Index.failed(root, "The Spring Boot language server failed: " + firstLine(error)));
                        return;
                    }
                    if (name == null) { // still reading the build: spring/index/updated says when it is done
                        answer.accept(new Index(
                                root,
                                List.of(),
                                "The Spring Boot language server does not know this project yet.",
                                true));
                        return;
                    }
                    lsp.projectRequest(
                            serverOf,
                            SpringBootServer.PROPERTIES_LANGUAGE_ID,
                            SpringBootBeans.REQUEST,
                            SpringBootBeans.params(name),
                            STRUCTURE_TIMEOUT,
                            (beans, failed) -> answer.accept(
                                    failed != null
                                            ? Index.failed(
                                                    root,
                                                    "The Spring Boot language server failed: " + firstLine(failed))
                                            : new Index(root, SpringBootBeans.parse(beans))));
                });
    }

    /** Each project whose bean index was asked for, by folder: the name the server gave it. FX thread. */
    private final Map<Path, String> projectNames = new HashMap<>();

    /**
     * Told of a project folder whose bean index changed: the window's Project Map and the editors' Spring gutter marks
     * ask again. FX thread.
     */
    private final List<Consumer<Path>> indexListeners = new ArrayList<>();

    /** Adds {@code listener} to those told of a project folder whose bean index changed. FX thread. */
    void addIndexListener(Consumer<Path> listener) {
        indexListeners.add(listener);
    }

    /** How long index updates are gathered before anyone is told: a save sends a burst of them. */
    static final Duration INDEX_UPDATE_QUIET = Duration.ofMillis(300);

    /** The project names of index updates not passed on yet. FX thread. */
    private final Set<String> pendingUpdates = new java.util.LinkedHashSet<>();

    /** What the tool window's Add Starters runs: Spring Boot: Add Starters… */
    private Runnable onAddStarters = () -> {};

    void setOnAddStarters(Runnable handler) {
        onAddStarters = handler;
    }

    /**
     * The server says its index of {@code projects} (by name) changed ({@code spring/index/updated}): its first index
     * is done, a Java file was saved, a file came or went. Updates are gathered for {@link #INDEX_UPDATE_QUIET}, then
     * passed on at once. FX thread.
     */
    void indexUpdated(Set<String> projects) {
        boolean waiting = !pendingUpdates.isEmpty();
        pendingUpdates.addAll(projects);
        if (!waiting && !pendingUpdates.isEmpty()) {
            later.accept(INDEX_UPDATE_QUIET, () -> {
                Set<String> names = Set.copyOf(pendingUpdates);
                pendingUpdates.clear();
                indexUpdatedNow(names);
            });
        }
    }

    /**
     * The Map is told of each updated project it asked about by name, and of the window's project while the server
     * has not named that one yet (it had not started when the Map asked): an update of some other project (a module
     * the Map never asked about) is not the window's. An open Spring Boot tool window shows the structure again,
     * keeping the tree until the answer comes. FX thread.
     */
    private void indexUpdatedNow(Set<String> projects) {
        List<Path> changed = new ArrayList<>();
        projectNames.forEach((root, name) -> {
            if (projects.contains(name)) {
                changed.add(root);
            }
        });
        Path window = ops.projectRoot();
        if (changed.isEmpty()
                && window != null
                && !projectNames.containsKey(window.toAbsolutePath().normalize())) {
            changed.add(window);
        }
        for (Path p : changed) {
            for (Consumer<Path> listener : List.copyOf(indexListeners)) {
                listener.accept(p);
            }
        }
        Path shown = project;
        if (panel != null && ops.isToolWindowOpen() && (shown == null || changed.contains(shown))) {
            refresh(true);
        }
    }

    /** The running app's live data, read now: the app, and the rows the Running app tab would list. */
    record LiveRows(Path project, long pid, List<String> rows) {
        LiveRows {
            rows = List.copyOf(rows);
        }
    }

    /**
     * Reads {@code endpoint} of the Spring Boot app Editora started and is connected to; {@code failed} hears why not
     * (none runs, it is not connected yet, the server failed). Answered on the FX thread. FX thread.
     */
    void liveData(SpringBootLive.Endpoint endpoint, Consumer<LiveRows> rows, Consumer<String> failed) {
        Live l = live;
        if (l == null) {
            failed.accept("No Spring Boot app is running from Editora in this window."
                    + " Start one with a Spring Boot app run configuration.");
            return;
        }
        if (!l.connected()) {
            failed.accept(
                    "The Spring Boot app (pid " + l.pid() + ") is not connected yet. Try again in a few seconds.");
            return;
        }
        ops.lspManager()
                .projectCommand(
                        l.server(),
                        SpringBootServer.PROPERTIES_LANGUAGE_ID,
                        SpringBootLive.GET,
                        SpringBootLive.get(l.pid(), endpoint),
                        Duration.ofSeconds(30),
                        (answer, error) -> {
                            if (error != null) {
                                failed.accept("The running app did not answer: " + firstLine(error));
                                return;
                            }
                            List<String> out = switch (endpoint) {
                                case MAPPINGS ->
                                    SpringBootLive.mappings(answer).stream()
                                            .map(SpringBootLive.Mapping::label)
                                            .toList();
                                case BEANS -> SpringBootLive.beans(answer);
                                case PROPERTIES ->
                                    SpringBootLive.properties(answer).stream()
                                            .map(SpringBootLive.Property::label)
                                            .toList();
                            };
                            rows.accept(new LiveRows(l.project(), l.pid(), out));
                        });
    }

    /** Opens what {@code node} stands for, when it stands for a place in a file. */
    void open(SpringBootStructure.Node node) {
        Path file = node.file();
        if (file != null) {
            ops.openAt(file, node.line() + 1, node.character() + 1);
        }
    }

    /**
     * Adds a request for the request mapping {@code node} to the HTTP Client, on {@code http://localhost:<port>}
     * where the port is the running app's own, or else the project's {@code server.port} (8080 when it sets none).
     */
    void createHttpRequest(SpringBootStructure.Node node) {
        SpringBootStructure.Mapping mapping = SpringBootStructure.Mapping.parse(node.text());
        if (mapping == null) {
            host.setStatus(tr("status.springBoot.notMapping"));
            return;
        }
        createHttpRequest(mapping, project);
    }

    /**
     * Adds a request for {@code mapping} of the project at {@code root} to the HTTP Client: on the running app's own
     * port when the app Editora started is that project's and has said it ({@link #appPort}), else on the port its
     * Spring Boot configuration sets, else on the project's {@code server.port} for the profiles that configuration
     * (or else the project's files) activates (8080 when it sets none, or without a project), read off the FX thread.
     */
    void createHttpRequest(SpringBootStructure.Mapping mapping, @Nullable Path root) {
        int running = livePortFor(root);
        RunConfiguration cfg = ops.springBootRunConfig();
        Supplier<Map<String, String>> environment = ops.springBootEnvironment();
        background.execute(() -> {
            SpringBootLaunch launch = SpringBootLaunch.of(cfg, environment.get());
            Integer set = launch.port();
            int port = running > 0
                    ? running
                    : set != null
                            ? set
                            : SpringBoot.serverPort(root, launch.profiles(), launch.include(), launch::lookup);
            String request = mapping.httpRequest("http://localhost:" + port);
            Platform.runLater(() -> {
                boolean appended = ops.addHttpRequest(request);
                String first = request.lines().findFirst().orElse(request);
                host.setStatus(tr(appended ? "status.springBoot.httpAdded" : "status.springBoot.httpNew", first));
            });
        });
    }

    /**
     * Converts the active configuration file through the Spring Boot server ({@code sts/boot/props-to-yaml} or
     * {@code yaml-to-props}): the server writes the other file beside it, in its place, as one workspace edit (so
     * Undo takes it back), and opens it. Only for a file the Spring Boot server serves.
     */
    void convert(boolean toYaml) {
        EditorBuffer b = host.activeBuffer();
        Path file = b == null ? null : b.getPath();
        String name = file == null || file.getFileName() == null
                ? ""
                : file.getFileName().toString();
        String route = SpringBootServer.routeLanguageId(name);
        String wanted = toYaml ? SpringBootServer.PROPERTIES_LANGUAGE_ID : SpringBootServer.YAML_LANGUAGE_ID;
        if (file == null
                || !wanted.equals(route)
                || !SpringBootServer.SERVER_ID.equals(ops.lspManager().managedServerId(file))) {
            host.setStatus(tr(toYaml ? "status.springBoot.notProperties" : "status.springBoot.notYaml"));
            return;
        }
        Path target = file.resolveSibling(convertedName(name, toYaml));
        String command = toYaml ? "sts/boot/props-to-yaml" : "sts/boot/yaml-to-props";
        List<Object> args =
                List.of(LspManager.documentUri(file), LspManager.documentUri(target), Boolean.TRUE); // replace it
        ops.lspManager().executeCommand(file, command, args, (result, error) -> {
            if (error != null) {
                host.setStatus(tr("status.springBoot.convertFailed", firstLine(error)));
            } else {
                Path targetName = target.getFileName();
                host.setStatus(tr("status.springBoot.converted", targetName == null ? "" : targetName.toString()));
            }
        });
    }

    /** {@code application-dev.properties} → {@code application-dev.yml}, and back. Pure. */
    static String convertedName(String name, boolean toYaml) {
        int dot = name.lastIndexOf('.');
        String base = dot < 0 ? name : name.substring(0, dot);
        return base + (toYaml ? ".yml" : ".properties");
    }
}
