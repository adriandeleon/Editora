package com.editora.ui;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.stream.Stream;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.util.StringConverter;

import com.editora.build.BuildTool;
import com.editora.build.SpringInitializr;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.maven.GeneratedProject;
import com.editora.maven.MavenCoordinates;
import com.editora.plugin.Unzip;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The <b>New Spring Boot Project</b> wizard, on Spring Initializr (start.spring.io): it reads what Initializr
 * offers (once a run, shared by every window), asks for the project's build, versions, coordinates and starters,
 * downloads the project Initializr makes, unpacks it and opens it in its own window with a Spring Boot run
 * configuration. Online only: without the Initializr it says so and stops. The choices are sent to the
 * Initializr, and the form says which one: start.spring.io, or the one set in Settings (a company's own,
 * {@code springInitializrUrl}).
 */
final class SpringInitializrCoordinator {

    /** Window hooks beyond {@link CoordinatorHost}. */
    interface Ops {
        /** The window's project root, or null: a new project goes beside it, never inside it. */
        @Nullable
        Path projectRoot();

        KeymapManager keymap();

        /**
         * Registers {@code root} as a project and opens it in its own window, on {@code main} (its application
         * class, or null) and its build file, with a run configuration for {@code main} built by {@code tool}.
         */
        void openProject(Path root, String name, GeneratedProject.@Nullable MainClass main, BuildTool tool);

        /** Whether {@link #openProject} opens a window of its own; when not, the build file opens here. */
        boolean projectsEnabled();

        void openPath(Path file);

        void refreshProjectTree();
    }

    /** One answer from Initializr: its status and body. */
    record Response(int status, byte[] body) {}

    /** Fetches a URL; blocking (off the FX thread). The test seam that keeps a test off the network. */
    @FunctionalInterface
    interface Fetcher {
        Response get(URI uri, String accept, long maxBytes) throws IOException, InterruptedException;
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    /** What an Initializr offers, read once a run from {@code url}: shared by every window. */
    private record Read(String url, SpringInitializr.Metadata metadata) {}

    /** The last Initializr read: set another in Settings and the next wizard reads that one. */
    private static volatile @Nullable Read cached;

    private final CoordinatorHost host;
    private final Ops ops;
    private final Executor background;
    private Fetcher fetcher = SpringInitializrCoordinator::httpGet;
    private boolean loading;

    SpringInitializrCoordinator(CoordinatorHost host, Ops ops) {
        this(host, ops, task -> Thread.ofVirtual().name("spring-initializr").start(task));
    }

    SpringInitializrCoordinator(CoordinatorHost host, Ops ops, Executor background) {
        this.host = host;
        this.ops = ops;
        this.background = background;
    }

    void registerCommands(CommandRegistry registry) {
        registry.register(Command.of("springBoot.newProject", () -> newProject(null)));
    }

    /** Opens the wizard, generating into {@code parentDir} (a folder's New menu) or the default folder. */
    void newProject(@Nullable Path parentDir) {
        Path start = parentDir != null ? parentDir : defaultLocation(ops.projectRoot(), userHome());
        String url = host.settings().getSpringInitializrUrl();
        withMetadata(url, m -> showForm(m, url, start));
    }

    /**
     * Runs {@code then} on the FX thread with what the Initializr at {@code url} offers: at once when it was read
     * this run, else once it is (the status bar says so); never when it cannot be read (the status bar says why).
     */
    void withMetadata(String url, Consumer<SpringInitializr.Metadata> then) {
        Read known = cached;
        if (known != null && known.url().equals(url)) {
            then.accept(known.metadata());
            return;
        }
        if (loading) {
            return;
        }
        loading = true;
        host.setStatus(tr("status.springInitializr.loading", hostOf(url)));
        background.execute(() -> {
            SpringInitializr.Metadata read = null;
            String problem = null;
            try {
                Response r = fetcher.get(
                        SpringInitializr.metadata(url),
                        SpringInitializr.METADATA_ACCEPT,
                        SpringInitializr.MAX_METADATA_BYTES);
                if (r.status() / 100 != 2) {
                    problem = "HTTP " + r.status();
                } else {
                    read = SpringInitializr.parse(new String(r.body(), StandardCharsets.UTF_8));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                problem = String.valueOf(e.getMessage());
            } catch (IOException | RuntimeException e) {
                problem = reason(e);
            }
            SpringInitializr.Metadata answer = read;
            String why = problem;
            Platform.runLater(() -> {
                loading = false;
                if (answer == null) {
                    host.setError(tr("status.springInitializr.offline", why, hostOf(url)));
                    return;
                }
                cached = new Read(url, answer);
                host.setStatus(null);
                then.accept(answer);
            });
        });
    }

    private static Path userHome() {
        return Path.of(System.getProperty("user.home", "."));
    }

    /**
     * Where a new project goes when no folder was named: beside the window's project (its parent folder), never
     * inside it (the file open there used to be the default, which put the project in {@code src/main/resources});
     * {@code home} without a project.
     */
    static Path defaultLocation(@Nullable Path projectRoot, Path home) {
        Path parent = projectRoot == null ? null : projectRoot.toAbsolutePath().getParent();
        return parent != null ? parent : home;
    }

    /** The files that make a folder a project's: a build file or a Git repository. */
    private static final List<String> PROJECT_MARKERS =
            List.of("pom.xml", "build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts", ".git");

    /**
     * The project {@code folder} is in (itself or the nearest folder above with a build file or {@code .git}), or
     * null. The user's home and the folders above it are not looked at: a home kept in Git is not a project.
     * Blocking (reads the disk).
     */
    static @Nullable Path enclosingProject(Path folder, @Nullable Path home) {
        Path stop = home == null ? null : home.toAbsolutePath().normalize();
        for (Path p = folder.toAbsolutePath().normalize(); p != null; p = p.getParent()) {
            if (stop != null && stop.startsWith(p)) {
                return null;
            }
            for (String marker : PROJECT_MARKERS) {
                if (Files.exists(p.resolve(marker))) {
                    return p;
                }
            }
        }
        return null;
    }

    /** How an Initializr is named to the user: its host ({@code start.spring.io}), with a port when it has one. */
    static String hostOf(String url) {
        try {
            URI uri = URI.create(url);
            String h = uri.getHost();
            if (h != null && !h.isBlank()) {
                return uri.getPort() < 0 ? h : h + ":" + uri.getPort();
            }
        } catch (IllegalArgumentException notAUri) {
            // named as written
        }
        return url;
    }

    /** Fetches {@code uri} from the Initializr; blocking (off the FX thread). */
    Response fetch(URI uri, String accept, long maxBytes) throws IOException, InterruptedException {
        return fetcher.get(uri, accept, maxBytes);
    }

    static String reason(Exception e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }

    // --- The form ------------------------------------------------------------------------------------

    /** The form's state, for a test. */
    @Nullable
    Form form;

    /** The wizard's fields, kept so a test can fill them. */
    static final class Form {
        final TextField name;
        final TextField location;
        final TextField group;
        final TextField packageName;
        final ComboBox<SpringInitializr.Option> type;
        final ComboBox<SpringInitializr.Option> boot;
        final ComboBox<SpringInitializr.Option> java;
        final ComboBox<SpringInitializr.Option> language;
        final ComboBox<SpringInitializr.Option> packaging;
        final ComboBox<SpringInitializr.Option> config;
        final SpringStarterPicker picker;
        final TextField search;
        final ListView<SpringStarterPicker.Row> starters;
        final Set<String> chosen;
        final Label target = new Label();
        /** Warns that the folder chosen is inside another project; the project can still be made there. */
        final Label nested = new Label();

        final Button browse = new Button(tr("dialog.mavenProject.browse"));
        final BooleanProperty valid = new SimpleBooleanProperty(false);
        /** The Initializr the form was read from, which makes the project too. */
        final String url;

        final SpringInitializr.Metadata metadata;

        /** Create: downloads the project, the form staying open until it is there or the reason is shown. */
        @Nullable
        Consumer<OverlayInput.Submission> submit;

        Form(KeymapManager keymap, SpringInitializr.Metadata m, String url) {
            this.url = url;
            this.metadata = m;
            name = field(keymap);
            location = field(keymap);
            group = field(keymap);
            packageName = field(keymap);
            type = combo(m.types());
            boot = combo(m.bootVersions());
            java = combo(m.javaVersions());
            language = combo(m.languages());
            packaging = combo(m.packagings());
            config = combo(m.configFormats());
            picker = new SpringStarterPicker(keymap, m.starters());
            search = picker.search;
            starters = picker.list;
            chosen = picker.chosen;
        }

        private static TextField field(KeymapManager keymap) {
            TextField f = new TextField();
            TextInputKeymap.install(f, keymap);
            return f;
        }

        String id(ComboBox<SpringInitializr.Option> combo) {
            SpringInitializr.Option o = combo.getValue();
            return o == null ? "" : o.id();
        }
    }

    private static ComboBox<SpringInitializr.Option> combo(SpringInitializr.Choice choice) {
        ComboBox<SpringInitializr.Option> combo = new ComboBox<>();
        combo.getItems().setAll(choice.values());
        combo.setValue(choice.initial());
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(SpringInitializr.@Nullable Option o) {
                return o == null ? "" : o.name();
            }

            @Override
            public SpringInitializr.@Nullable Option fromString(String s) {
                return null;
            }
        });
        combo.setMaxWidth(Double.MAX_VALUE);
        return combo;
    }

    private void showForm(SpringInitializr.Metadata m, String url, Path parentDir) {
        Form f = new Form(ops.keymap(), m, url);
        form = f;
        f.name.setText(m.artifactId());
        f.group.setText(m.groupId());
        f.location.setText(parentDir.toString());
        f.packageName.setText(SpringInitializr.defaultPackage(m.groupId(), m.artifactId()));
        boolean[] packageEdited = {false};
        boolean[] autoFilling = {false};
        f.packageName.textProperty().addListener((o, a, b) -> {
            if (!autoFilling[0]) {
                packageEdited[0] = true;
            }
        });
        Runnable autoPackage = () -> {
            if (!packageEdited[0]) {
                autoFilling[0] = true;
                f.packageName.setText(SpringInitializr.defaultPackage(f.group.getText(), f.name.getText()));
                autoFilling[0] = false;
            }
        };

        Button browse = f.browse;
        browse.setOnAction(e -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle(tr("dialog.mavenProject.locationTitle"));
            File picked = chooser.showDialog(host.window());
            if (picked != null) {
                f.location.setText(picked.toPath().toString());
            }
        });

        GridPane grid = new GridPane();
        UiZoom.gaps(grid, 8, 8);
        int row = 0;
        grid.add(new Label(tr("dialog.mavenProject.name")), 0, row);
        grid.add(f.name, 1, row++, 3, 1);
        grid.add(new Label(tr("dialog.mavenProject.location")), 0, row);
        grid.add(f.location, 1, row, 2, 1);
        grid.add(browse, 3, row++);
        grid.add(new Label(tr("dialog.mavenProject.groupId")), 0, row);
        grid.add(f.group, 1, row++, 3, 1);
        grid.add(new Label(tr("dialog.mavenProject.packageName")), 0, row);
        grid.add(f.packageName, 1, row++, 3, 1);
        grid.add(new Label(tr("dialog.springInitializr.build")), 0, row);
        grid.add(f.type, 1, row);
        grid.add(new Label(tr("dialog.springInitializr.language")), 2, row);
        grid.add(f.language, 3, row++);
        grid.add(new Label(tr("dialog.springInitializr.boot")), 0, row);
        grid.add(f.boot, 1, row);
        grid.add(new Label(tr("dialog.springInitializr.java")), 2, row);
        grid.add(f.java, 3, row++);
        grid.add(new Label(tr("dialog.springInitializr.packaging")), 0, row);
        grid.add(f.packaging, 1, row);
        grid.add(new Label(tr("dialog.springInitializr.config")), 2, row);
        grid.add(f.config, 3, row++);
        for (TextField t : List.of(f.name, f.location, f.group, f.packageName)) {
            GridPane.setHgrow(t, Priority.ALWAYS);
        }

        // The starters: a starter that does not work with the Boot version chosen is neither listed nor sent.
        Runnable bootChanged = () -> {
            SpringInitializr.Option b = f.boot.getValue();
            f.picker.bootChanged(f.id(f.boot), b == null ? "" : b.name());
        };
        f.boot.valueProperty().addListener((o, a, b) -> bootChanged.run());
        bootChanged.run();

        Label privacy = new Label(tr("dialog.springInitializr.privacy", hostOf(url)));
        privacy.getStyleClass().add("settings-hint");
        privacy.setWrapText(true);
        f.target.getStyleClass().add("settings-hint");
        f.target.setWrapText(true);
        f.nested.getStyleClass().addAll("settings-hint", "spring-initializr-nested-warning");
        f.nested.setWrapText(true);
        f.nested.setVisible(false);
        f.nested.setManaged(false);

        Runnable[] recheck = {() -> {}};
        DiskFacts<Path, Boolean> occupied = new DiskFacts<Path, Boolean>(
                        "SpringInitializrCoordinator.revalidate", MavenProjectCoordinator::isOccupied)
                .onLearned(() -> recheck[0].run());
        Path home = userHome();
        DiskFacts<Path, String> inProject = new DiskFacts<Path, String>(
                        "SpringInitializrCoordinator.inProject", folder -> {
                            Path p = enclosingProject(folder, home);
                            return p == null ? "" : p.toString();
                        })
                .onLearned(() -> recheck[0].run());
        Runnable revalidate = () -> {
            revalidate(f, occupied, parentDir);
            Path dir = projectDir(f, parentDir);
            String project = dir == null || dir.getParent() == null ? "" : inProject.get(dir.getParent());
            boolean nested = project != null && !project.isEmpty();
            f.nested.setText(nested ? tr("dialog.springInitializr.insideProject", project) : "");
            f.nested.setVisible(nested);
            f.nested.setManaged(nested);
        };
        recheck[0] = revalidate;
        for (TextField t : List.of(f.name, f.location, f.group, f.packageName)) {
            t.textProperty().addListener((o, a, b) -> {
                if (t == f.name || t == f.group) {
                    autoPackage.run();
                }
                revalidate.run();
            });
        }
        revalidate.run();

        VBox body = UiZoom.spacing(new VBox(grid, f.picker.view(), f.target, f.nested, privacy), 8);
        UiZoom.prefWidth(body, 640);
        f.submit = submission -> create(f, parentDir, submission);
        OverlayInput.showSubmitting(
                host.overlayHost(),
                tr("dialog.springInitializr.title"),
                body,
                f.name,
                tr("dialog.mavenProject.create"),
                f.valid,
                f.submit,
                false);
    }

    /**
     * A starter's row: a box that picks it into {@code chosen}, its name and group, its description as the tooltip.
     * One in {@code present} (a build has it already) is shown ticked, and cannot be unticked. Add Starters' list;
     * New Spring Boot Project's is {@link SpringStarterPicker}'s, grouped by category.
     */
    static final class StarterCell extends ListCell<SpringInitializr.Starter> {
        private final Set<String> chosen;
        private final Set<String> present;
        private final Runnable changed;
        private final CheckBox box = new CheckBox();

        StarterCell(Set<String> chosen, Set<String> present, Runnable changed) {
            this.chosen = chosen;
            this.present = present;
            this.changed = changed;
            box.setFocusTraversable(false);
        }

        @Override
        protected void updateItem(SpringInitializr.@Nullable Starter item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
                setTooltip(null);
                return;
            }
            box.setOnAction(null);
            boolean there = present.contains(item.id());
            box.setSelected(there || chosen.contains(item.id()));
            box.setDisable(there);
            box.setOnAction(e -> {
                if (box.isSelected()) {
                    chosen.add(item.id());
                } else {
                    chosen.remove(item.id());
                }
                changed.run();
            });
            setGraphic(box);
            setText(item.name()
                    + "   ·   "
                    + item.group()
                    + (there ? "   ·   " + tr("dialog.springStarters.present") : ""));
            setTooltip(item.description().isEmpty() ? null : ControlNames.tooltip(item.description()));
        }
    }

    private SpringInitializr.Request request(Form f) {
        return new SpringInitializr.Request(
                f.id(f.type),
                f.id(f.boot),
                f.id(f.java),
                f.id(f.language),
                f.id(f.packaging),
                f.id(f.config),
                f.group.getText().strip(),
                f.name.getText().strip(),
                f.packageName.getText().strip(),
                new ArrayList<>(f.chosen));
    }

    private @Nullable Path projectDir(Form f, Path parentDir) {
        Path base =
                MavenCoordinates.resolveLocation(f.location.getText(), parentDir, System.getProperty("user.home", "."));
        String name = f.name.getText().strip();
        return base == null || name.isEmpty() ? null : MavenCoordinates.projectDir(base, name);
    }

    private void revalidate(Form f, DiskFacts<Path, Boolean> occupiedFolders, Path parentDir) {
        f.picker.refreshChosen();
        String problem = request(f).firstProblem();
        Path dir = projectDir(f, parentDir);
        Boolean occupiedNow = dir == null ? Boolean.FALSE : occupiedFolders.get(dir);
        boolean checking = occupiedNow == null;
        boolean occupied = Boolean.TRUE.equals(occupiedNow);
        f.valid.set(problem == null && dir != null && !checking && !occupied);
        f.target.getStyleClass().remove("overlay-form-error");
        if (problem != null) {
            f.target.setText(tr("status.mavenProject.invalid", MavenProjectCoordinator.fieldLabel(problem)));
            f.target.getStyleClass().add("overlay-form-error");
        } else if (dir == null) {
            f.target.setText("");
        } else if (occupied) {
            f.target.setText(tr("dialog.mavenProject.exists", dir));
            f.target.getStyleClass().add("overlay-form-error");
        } else if (checking) {
            f.target.setText(tr("dialog.mavenProject.checking", dir));
        } else {
            f.target.setText(tr("dialog.mavenProject.willCreate", dir));
        }
    }

    // --- Making the project --------------------------------------------------------------------------

    private void create(Form f, Path parentDir, OverlayInput.Submission submission) {
        SpringInitializr.Request request = request(f);
        Path dir = projectDir(f, parentDir);
        BuildTool tool = SpringInitializr.buildOf(request.type());
        if (dir == null || request.firstProblem() != null || tool == null) {
            submission.failed("");
            return;
        }
        host.setStatus(tr("status.springInitializr.creating", request.artifactId(), hostOf(f.url)));
        background.execute(() -> {
            String problem = null;
            GeneratedProject.MainClass main = null;
            try {
                problem = download(f.url, request, dir);
                main = problem == null ? GeneratedProject.findMain(dir) : null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                problem = String.valueOf(e.getMessage());
            } catch (IOException | RuntimeException e) {
                problem = reason(e);
            }
            String why = problem;
            GeneratedProject.MainClass found = main;
            Platform.runLater(() -> {
                if (why != null) {
                    // Said in the form, which stays open with everything typed: fix it and Create again.
                    host.setStatus(null);
                    submission.failed(tr("status.springInitializr.failed", why));
                    return;
                }
                submission.done();
                created(dir, request.artifactId(), found, tool);
            });
        });
    }

    /**
     * Downloads the project and unpacks it at {@code dir}. Null when it is there; else why not. Blocking.
     *
     * <p>Unpacked into a scratch folder first and moved into place, so a failure half-way leaves nothing at
     * {@code dir}; the wrappers ({@code mvnw}, {@code gradlew}) are made executable, which a zip unpacked by
     * Java does not keep.
     */
    @Nullable
    String download(String url, SpringInitializr.Request request, Path dir) throws IOException, InterruptedException {
        Response r = fetcher.get(
                SpringInitializr.starterZip(url, request), "application/zip", SpringInitializr.MAX_ZIP_BYTES);
        if (r.status() / 100 != 2) {
            String message = SpringInitializr.errorMessage(new String(r.body(), StandardCharsets.UTF_8));
            return message != null ? message : "HTTP " + r.status();
        }
        Path scratch = Files.createTempDirectory("editora-initializr");
        try {
            try (InputStream in = new ByteArrayInputStream(r.body())) {
                Unzip.extract(in, scratch);
            }
            Path made = scratch.resolve(request.artifactId());
            if (!Files.isDirectory(made)) {
                return tr("status.springInitializr.empty", hostOf(url));
            }
            Files.createDirectories(dir.getParent());
            // A file there (made after the form looked) is occupied too: never deleted to make room.
            if (MavenProjectCoordinator.isOccupied(dir)) {
                return tr("dialog.mavenProject.exists", dir);
            }
            Files.deleteIfExists(dir); // an empty folder made ahead of time
            try {
                Files.move(made, dir);
            } catch (FileSystemException crossDevice) {
                try {
                    copy(made, dir);
                } catch (IOException failed) {
                    delete(dir); // a failure half-way leaves nothing at dir, as the move would
                    throw failed;
                }
            }
            executable(dir.resolve("mvnw"));
            executable(dir.resolve("gradlew"));
            return null;
        } finally {
            delete(scratch);
        }
    }

    private static void executable(Path wrapper) {
        try {
            if (Files.isRegularFile(wrapper)) {
                Set<PosixFilePermission> perms = EnumSet.copyOf(Files.getPosixFilePermissions(wrapper));
                perms.addAll(EnumSet.of(
                        PosixFilePermission.OWNER_EXECUTE,
                        PosixFilePermission.GROUP_EXECUTE,
                        PosixFilePermission.OTHERS_EXECUTE));
                Files.setPosixFilePermissions(wrapper, perms);
            }
        } catch (IOException | UnsupportedOperationException e) {
            // Windows runs mvnw.cmd and gradlew.bat, which need no bit
        }
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> walk = Files.walk(from)) {
            for (Path p : walk.toList()) {
                Path target = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(p, target);
                }
            }
        }
    }

    private static void delete(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    // best effort: a temporary folder
                }
            });
        } catch (IOException e) {
            // best effort
        }
    }

    private void created(Path dir, String name, GeneratedProject.@Nullable MainClass main, BuildTool tool) {
        // A Kotlin or Groovy project has no Java main for a run configuration: say how to run it instead.
        host.setStatus(
                main != null
                        ? tr("status.springInitializr.created", name)
                        : tr(
                                "status.springInitializr.createdNoMain",
                                name,
                                tr("command.debug.viaBuild"),
                                tool == BuildTool.MAVEN ? "spring-boot:run" : "bootRun"));
        ops.refreshProjectTree();
        ops.openProject(dir, name, main, tool);
        if (!ops.projectsEnabled()) {
            Path build = tool == BuildTool.MAVEN ? dir.resolve("pom.xml") : buildGradle(dir);
            ops.openPath(main != null ? main.file() : build);
        }
    }

    /** The project's Gradle build file: {@code build.gradle.kts} for the Kotlin DSL, else {@code build.gradle}. */
    static Path buildGradle(Path dir) {
        Path kts = dir.resolve("build.gradle.kts");
        return Files.isRegularFile(kts) ? kts : dir.resolve("build.gradle");
    }

    private static Response httpGet(URI uri, String accept, long maxBytes) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        try (client) {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(TIMEOUT)
                    .header("Accept", accept)
                    .header("User-Agent", "Editora")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = response.body()) {
                byte[] body = in.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, maxBytes + 1));
                if (body.length > maxBytes) {
                    throw new IOException("answer too large");
                }
                return new Response(response.statusCode(), body);
            }
        }
    }

    /** Test seam: where Initializr's answers come from. */
    void setFetcherForTest(Fetcher fetcher) {
        this.fetcher = fetcher;
    }

    /** Test seam: forgets the metadata read, so the next wizard reads it again. */
    static void forgetMetadataForTest() {
        cached = null;
    }
}
