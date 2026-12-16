package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;

import com.editora.build.BuildTool;
import com.editora.build.SpringBootRun;
import com.editora.config.ConfigManager;
import com.editora.config.Project;
import com.editora.config.ProjectManager;
import com.editora.config.RunConfiguration;
import com.editora.config.SharedConfig;
import com.editora.config.WorkspaceState;
import com.editora.editor.UiZoom;
import com.editora.maven.GeneratedProject;
import com.editora.maven.MavenArchetype;
import com.editora.process.BlockingTasks;
import com.editora.run.BuildBeforeLaunch;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What a window does for a project the New Maven Project wizard just generated: the consent prompt for an
 * archetype Editora did not vet, and the seeded session (a ready-to-run configuration, the main class open)
 * the new window starts on. Pulled out of {@code MainController} so it stays under the source-size limit.
 */
final class NewMavenProjectSession {

    private static final Logger LOG = Logger.getLogger(NewMavenProjectSession.class.getName());

    private NewMavenProjectSession() {}

    /** Registers the generated project, seeds its session and opens (or focuses) its window. */
    static void open(
            ProjectManager projects,
            ConfigManager config,
            @Nullable WindowManager windows,
            Path root,
            String name,
            GeneratedProject.@Nullable MainClass main) {
        open(projects, windows, root, name, project -> seed(projects, config, project, root, name, main));
    }

    /**
     * As {@link #open}, for a project New Spring Boot Project made: seeded with a Spring Boot run configuration
     * for its application class, built by {@code tool} before it launches, and opened on that class and its build
     * file.
     */
    static void openSpringBoot(
            ProjectManager projects,
            ConfigManager config,
            @Nullable WindowManager windows,
            Path root,
            String name,
            GeneratedProject.@Nullable MainClass main,
            BuildTool tool) {
        open(
                projects,
                windows,
                root,
                name,
                project -> seedSpringBoot(projects, config, project, root, name, main, tool));
    }

    /** Seeds a Spring Boot project's session: a Spring Boot run configuration for {@code main}, built by {@code tool}. */
    private static void seedSpringBoot(
            ProjectManager projects,
            ConfigManager config,
            Project project,
            Path root,
            String name,
            GeneratedProject.@Nullable MainClass main,
            BuildTool tool) {
        Path build = tool == BuildTool.MAVEN ? root.resolve("pom.xml") : SpringInitializrCoordinator.buildGradle(root);
        GeneratedProject.MainClass launch =
                main != null && main.fqn() != null && !main.fqn().isBlank() ? main : null;
        seed(projects, config, project, name, launch, true, build, SpringBootRun.TYPE, tool);
    }

    /**
     * Registers the generated project and seeds its session as {@link #open} does, opening no window: the ADE's New
     * Project, which starts a session in it instead. The future completes, off the FX thread, with the project once
     * its session is written (also when seeding it failed: the project is registered either way).
     */
    static CompletableFuture<Project> register(
            ProjectManager projects,
            SharedConfig shared,
            Path root,
            String name,
            GeneratedProject.@Nullable MainClass main) {
        ConfigManager config = new ConfigManager(shared);
        Project project = registered(projects, root, name);
        return seeded(project, BlockingTasks.named("maven-seed"), p -> seed(projects, config, p, root, name, main));
    }

    /** As {@link #register}, for a project New Spring Boot Project made (seeded as {@link #openSpringBoot} seeds it). */
    static CompletableFuture<Project> registerSpringBoot(
            ProjectManager projects,
            SharedConfig shared,
            Path root,
            String name,
            GeneratedProject.@Nullable MainClass main,
            BuildTool tool) {
        ConfigManager config = new ConfigManager(shared);
        Project project = registered(projects, root, name);
        return seeded(
                project,
                BlockingTasks.named("maven-seed"),
                p -> seedSpringBoot(projects, config, p, root, name, main, tool));
    }

    /** Registers {@code root} as project {@code name} (the one already listed for it, if any) and saves the list. */
    private static Project registered(ProjectManager projects, Path root, String name) {
        Project project = projects.createOrGet(name, root);
        projects.save();
        return project;
    }

    /** Runs {@code seeding} for {@code project} on {@code work}; completes with the project, seeded or not. */
    private static CompletableFuture<Project> seeded(
            Project project, Executor work, java.util.function.Consumer<Project> seeding) {
        return CompletableFuture.runAsync(() -> seeding.accept(project), work).handle((done, failure) -> {
            if (failure != null) {
                LOG.log(Level.WARNING, "could not seed the new project's session", failure);
            }
            return project;
        });
    }

    private static void open(
            ProjectManager projects,
            @Nullable WindowManager windows,
            Path root,
            String name,
            java.util.function.Consumer<Project> seeding) {
        // The seeding looks at the new folder and writes the project's session: off the FX thread (PERF-01, Pauta
        // 6.2.0), on the thread a window's session is read on, and the window opens once it is done.
        Project project = registered(projects, root, name);
        Executor work = windows != null ? windows.sessionReads : BlockingTasks.named("maven-seed");
        CompletableFuture<Project> seeded = seeded(project, work, seeding);
        if (windows == null) {
            return;
        }
        if (seeded.isDone() && Platform.isFxApplicationThread()) {
            windows.openOrFocus(project); // seeded before the executor returned (a test's seam)
        } else {
            seeded.whenComplete((done, failure) -> Platform.runLater(() -> windows.openOrFocus(project)));
        }
    }

    /**
     * Gives a freshly generated Maven project a run configuration named after it, so Run works on the first
     * click instead of sending the user to Edit Configurations — and opens it on its main class and its
     * {@code pom.xml}.
     *
     * <p>Written into the <b>new project's</b> session file before {@code openOrFocus} builds its window —
     * that window loads {@code projects/<id>.json} on construction, so seeding afterwards would be a race,
     * and writing it into <em>this</em> window's state would put the configuration in the wrong project.
     * <p><b>Deliberately does not call {@code ConfigManager.load()}.</b> That runs
     * {@code SharedConfig.load()}, which replaces the shared {@code Settings} instance every open window
     * holds <em>by reference</em> and re-reads every shared store from disk — corrupting live windows in
     * order to write one file. A brand-new project needs no load: {@code ConfigManager} starts with a fresh
     * {@code WorkspaceState}, which is exactly the right starting point, and an existing session file is
     * left strictly alone.
     *
     * <p>The open file matters as much as the configuration: a Java launch resolves its classpath through
     * jdtls routed via an <b>open Java file</b>, so a window that opens on {@code pom.xml} alone has nothing
     * to route through and Run reports "open a Java file from the project". The pom is opened beside it
     * (the main class stays the active tab) — it used to be opened in the window the wizard ran from,
     * as a foreign tab in the <em>old</em> project's session.
     *
     * <p>No main class means no configuration: a webapp or plugin archetype has nothing to launch, and a
     * configuration that fails at the click is worse than none at all. The same goes for a JavaFX
     * archetype's main: a plain classpath launch of it dies with "JavaFX runtime components are missing",
     * and the run-configuration model has no "Maven goal" type that could hold {@code javafx:run} — so no
     * configuration is seeded, and the wizard says to run it from the Maven tool window instead.
     *
     * <p>Blocking: it looks at the folder and writes the session file, so it runs off the FX thread.
     */
    static void seed(
            ProjectManager projects,
            ConfigManager config,
            Project project,
            Path root,
            String name,
            GeneratedProject.@Nullable MainClass main) {
        GeneratedProject.MainClass launch =
                main != null && main.fqn() != null && !main.fqn().isBlank() ? main : null;
        // A JavaFX archetype's main opens, but gets no configuration: see above.
        boolean configure = !GeneratedProject.needsMavenToRun(GeneratedProject.mavenRunGoal(root));
        seed(projects, config, project, name, launch, configure, root.resolve("pom.xml"), "java", BuildTool.MAVEN);
    }

    /**
     * Writes the new project's session: a run configuration of {@code type} for {@code launch} when it is not null
     * and {@code configure}, built by {@code tool} before it launches, and {@code launch}'s file and {@code
     * buildFile} open. Blocking.
     */
    private static void seed(
            ProjectManager projects,
            ConfigManager config,
            Project project,
            String name,
            GeneratedProject.@Nullable MainClass launch,
            boolean configure,
            Path buildFile,
            String type,
            BuildTool tool) {
        boolean runnable = launch != null;
        Path pom = buildFile;
        boolean hasPom = Files.isRegularFile(pom);
        if (!runnable && !hasPom) {
            return;
        }
        try {
            Path stateFile = projects.stateFile(project);
            if (Files.exists(stateFile)) {
                return; // an existing project reused by name keeps its own session
            }
            ConfigManager seeded = new ConfigManager(config.shared(), stateFile);
            WorkspaceState state = seeded.getWorkspaceState(); // fresh defaults; see the note above
            if (launch != null && configure) {
                // workingDir = blank, which already means the project root (RunConfigWorkingDirectory), so the
                // configuration survives the folder being moved or renamed; a relative path in the program
                // behaves as it would from a terminal at the root.
                // projectName = the artifactId, which is what jdtls names an imported Maven project. Blank
                // works too (Run falls back to jdtls's own enumeration), but naming it lets the very first
                // launch resolve directly instead of round-tripping an enumeration first.
                // beforeLaunch = compile. archetype:generate writes SOURCES only, and Editora runs jdtls with
                // autobuild disabled, so nothing has produced target/classes yet: the resolved classpath is
                // correct and the JVM still dies with ClassNotFoundException on the very first Run. A
                // before-launch step is the mechanism for exactly this — a non-zero exit aborts the launch,
                // so a failed compile never runs a stale binary. Symbolic (`maven:compile`) rather than a
                // command line: this is persisted, and Run resolves it through the Maven the tasks tree uses
                // (the project's wrapper once trusted, the command override, else PATH mvn), so nothing rots
                // when Maven moves.
                state.setRunConfigurations(List.of(new RunConfiguration(
                        name, type, "", launch.fqn(), name, "", "", "", "", BuildBeforeLaunch.seededStep(tool))));
                state.setSelectedRunConfig(name);
            }
            List<WorkspaceState.OpenFile> open = new ArrayList<>();
            if (launch != null) {
                open.add(new WorkspaceState.OpenFile(launch.file().toString(), 0, false));
            }
            if (hasPom) {
                open.add(new WorkspaceState.OpenFile(pom.toString(), 0, false));
            }
            state.setOpenFiles(open);
            state.setActiveFile(open.get(0).getPath());
            seeded.saveSession();
        } catch (RuntimeException e) {
            // The project is generated and open either way; a missing configuration is a papercut, not a
            // reason to fail the whole flow.
            LOG.log(Level.WARNING, "could not seed the new project's session", e);
        }
    }

    /**
     * Modal consent for an archetype Editora did not vet: third-party code that runs while it generates.
     * Names the repository it will be downloaded from when the catalog gave one — the one fact that
     * matters for trust — and offers to remember the answer for the rest of the session.
     *
     * <p>{@code archetype:generate} downloads and executes third-party Maven plugin code, and the workspace-trust
     * gate cannot cover it: that only fires when a repo ships an {@code mvnw}, and a brand-new empty directory
     * has none. Dismissing never grants consent.
     */
    static MavenProjectCoordinator.Consent confirmArchetype(Stage stage, MavenArchetype archetype) {
        ButtonType proceed = new ButtonType(tr("dialog.mavenProject.trustAccept"), ButtonBar.ButtonData.OK_DONE);
        ButtonType always = new ButtonType(tr("dialog.mavenProject.trustAlways"), ButtonBar.ButtonData.OTHER);
        StringBuilder body = new StringBuilder(tr("dialog.mavenProject.trustBody", archetype.gav()));
        if (archetype.hasRepository()) {
            body.append("\n\n").append(tr("dialog.mavenProject.trustFrom", archetype.repository()));
        }
        body.append("\n\n").append(tr("dialog.mavenProject.trustRemember"));
        ButtonType cancel = Dialogs.cancel();
        Alert confirm = Dialogs.styled(new Alert(Alert.AlertType.WARNING, body.toString(), cancel, always, proceed));
        confirm.initOwner(stage);
        confirm.setTitle(tr("dialog.mavenProject.trustTitle"));
        confirm.setHeaderText(tr("dialog.mavenProject.trustHeader", archetype.artifactId()));
        UiZoom.minWidth(confirm.getDialogPane(), 560);
        ButtonType answer = Dialogs.showAndWait(confirm).orElse(cancel);
        return answer == proceed
                ? MavenProjectCoordinator.Consent.ONCE
                : answer == always ? MavenProjectCoordinator.Consent.ALWAYS : MavenProjectCoordinator.Consent.CANCEL;
    }
}
