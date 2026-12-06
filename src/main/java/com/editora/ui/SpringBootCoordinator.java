package com.editora.ui;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executor;

import javafx.application.Platform;
import javafx.scene.layout.Region;

import com.editora.build.SpringBoot;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspManager;
import com.editora.lsp.SpringBootServer;
import com.editora.lsp.SpringBootStructure;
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
        this.host = host;
        this.ops = ops;
        this.background = background;
    }

    void registerCommands(CommandRegistry registry) {
        registry.register(Command.of("tool.springBoot", ops::toggleToolWindow));
        registry.register(Command.of("springBoot.refresh", () -> {
            if (!ops.isToolWindowOpen()) {
                ops.toggleToolWindow(); // its first show refreshes it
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
            panel = new SpringBootPanel(this::refresh, this::open, this::createHttpRequest, ops::installServer);
            refresh();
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
            boolean boot = SpringBoot.inSpringBootProject(root.resolve("pom.xml"));
            Platform.runLater(() -> ops.setToolWindowAvailable(boot));
        });
    }

    /**
     * Asks the Spring Boot server for the project's structure: the active file's project when it has one (a module
     * of a reactor), else the window's. Says why when it cannot be asked.
     */
    void refresh() {
        SpringBootPanel p = panel;
        if (p == null) {
            return;
        }
        long asked = ++generation;
        EditorBuffer active = host.activeBuffer();
        Path from = active == null || active.getPath() == null ? ops.projectRoot() : active.getPath();
        Path fallback = ops.projectRoot();
        p.showMessage(tr("springBoot.loading"), false);
        background.execute(() -> {
            Path root = from == null ? null : SpringBoot.projectRoot(from);
            if (root == null || !SpringBoot.inSpringBootProject(root.resolve("pom.xml"))) {
                root = fallback != null && SpringBoot.inSpringBootProject(fallback.resolve("pom.xml"))
                        ? fallback
                        : null;
            }
            Path found = root;
            Platform.runLater(() -> {
                if (asked == generation) {
                    ask(p, found, asked);
                }
            });
        });
    }

    private void ask(SpringBootPanel p, @Nullable Path root, long asked) {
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
                        root,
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

    /** Opens what {@code node} stands for, when it stands for a place in a file. */
    void open(SpringBootStructure.Node node) {
        Path file = node.file();
        if (file != null) {
            ops.openAt(file, node.line() + 1, node.character() + 1);
        }
    }

    /**
     * Adds a request for the request mapping {@code node} to the HTTP Client, on {@code http://localhost:<port>}
     * where the port is the project's {@code server.port} (8080 when it sets none). Read off the FX thread.
     */
    void createHttpRequest(SpringBootStructure.Node node) {
        SpringBootStructure.Mapping mapping = SpringBootStructure.Mapping.parse(node.text());
        if (mapping == null) {
            host.setStatus(tr("status.springBoot.notMapping"));
            return;
        }
        Path root = project;
        background.execute(() -> {
            int port = SpringBoot.serverPort(root);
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
