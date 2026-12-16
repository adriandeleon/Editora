package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.editora.base.PathDisplay;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.config.Project;
import com.editora.config.ProjectManager;
import com.editora.config.Settings;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.process.ProcessRunner;
import com.editora.template.PortableFileName;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's New Project (docs/ade-projects.md, "New Project"): one form in the window's overlay that asks what the
 * project starts from, where it goes and whether it gets a Git repository. An empty project is made here: its folder,
 * {@code git init}, and an entry in the IDE's projects. The other three are the IDE's wizards, run over the ADE window
 * ({@link AdeProjectWizards}) and starting in the folder chosen here: From Template, Maven archetype and Spring Boot.
 * Whichever made it, the new project is handed to {@link Host#created}, which starts a session in it. What was chosen
 * last (the kind, the folder, the Git switch) is offered again while the app runs. FX thread.
 */
final class AdeNewProject {

    /** What a project starts from. */
    enum Kind {
        /** An empty folder: the agent writes what goes in it. */
        EMPTY,
        /** A multi-file template, as Project: New Project From Template… makes it. */
        TEMPLATE,
        /** A Maven archetype, as Maven: New Maven Project… makes it. */
        MAVEN,
        /** A Spring Initializr project, as Spring Boot: New Project… makes it. */
        SPRING_BOOT
    }

    /** What the form needs of the ADE window. */
    interface Host {
        /** The window's overlay layer; null before the window is built. */
        @Nullable
        OverlayHost overlay();

        KeymapManager keymap();

        Settings settings();

        ProjectManager projects();

        /** Saves the IDE's project list (queued: every IDE window and the sidebar see it at once). */
        void saveProjects();

        /** Where a new project goes when none was chosen yet: beside the project in use, else the home folder. */
        Path suggestedParent();

        /** Asks for a folder, the chooser opening at {@code start}; null when none is picked. */
        java.io.@Nullable File chooseFolder(Path start);

        AdeWindow.Echo echo();

        /** The IDE's wizards over this window. */
        AdeProjectWizards wizards();

        /** {@code project} was made; {@code note} is what the echo area says of it. */
        void created(Project project, String note);
    }

    /** What was chosen last, offered again while the app runs. */
    private static Kind lastKind = Kind.EMPTY;

    private static boolean lastStartGit = true;
    private static @Nullable Path lastParent;

    /** Forgets what was chosen last (tests). */
    static void forgetLastChoices() {
        lastKind = Kind.EMPTY;
        lastStartGit = true;
        lastParent = null;
    }

    /** Runs git; a test answers in place. */
    static AdeWorktrees.Git git = AdeWorktrees.SYSTEM;

    /** Where the folder work and git run; a test runs them in place. */
    static Consumer<Runnable> background =
            task -> com.editora.process.BlockingTasks.named("ade-new-project").execute(task);

    private final Host host;

    AdeNewProject(Host host) {
        this.host = host;
    }

    /** Whether {@code kind} can be chosen with {@code settings}: Maven needs Maven support on. Pure. */
    static boolean available(Kind kind, Settings settings) {
        return kind != Kind.MAVEN || settings.isMavenSupport();
    }

    /** Why a typed project name cannot be used, or null when it can. Pure. */
    static @Nullable String nameProblem(String typed) {
        String name = typed == null ? "" : typed.strip();
        if (name.isEmpty()) {
            return tr("ade.newProject.nameRequired");
        }
        if (!PortableFileName.isPortable(name)) {
            return tr("ade.newProject.nameInvalid", name);
        }
        return null;
    }

    /** The typed location as an absolute folder, or null when it is blank or relative ({@code ~} is home). Pure. */
    static @Nullable Path parentOf(String typed) {
        return TemplateCoordinator.projectParent(typed);
    }

    /** Where it starts: the folder chosen last, else {@code suggested}. */
    static Path startFolder(@Nullable Path last, Path suggested) {
        return last != null ? last : suggested;
    }

    /** Shows the form. */
    void show() {
        OverlayHost overlay = host.overlay();
        if (overlay == null) {
            return;
        }
        Settings settings = host.settings();
        VBox body = UiZoom.spacing(new VBox(), 8);

        Label startLabel = new Label(tr("ade.newProject.startFrom"));
        ToggleGroup kinds = new ToggleGroup();
        RadioButton[] radios = new RadioButton[Kind.values().length];
        VBox kindBox = UiZoom.spacing(new VBox(), 4);
        for (Kind k : Kind.values()) {
            RadioButton r = new RadioButton(tr("ade.newProject.kind." + key(k)));
            r.setToggleGroup(kinds);
            r.setUserData(k);
            boolean on = available(k, settings);
            r.setDisable(!on);
            String tip = on ? tr("ade.newProject.kind." + key(k) + ".tip") : tr("ade.newProject.mavenOff");
            ControlNames.tip(r, tip);
            r.setAccessibleHelp(tip);
            radios[k.ordinal()] = r;
            kindBox.getChildren().add(r);
        }
        Kind first = available(lastKind, settings) ? lastKind : Kind.EMPTY;
        radios[first.ordinal()].setSelected(true);
        startLabel.setLabelFor(radios[first.ordinal()]);

        TextField nameField = new TextField();
        nameField.setId("ade-new-project-name");
        nameField.setPromptText(tr("ade.newProject.namePrompt"));
        nameField.setPrefColumnCount(28);
        TextInputKeymap.install(nameField, host.keymap());
        Label nameLabel = new Label(tr("ade.newProject.name"));
        nameLabel.setLabelFor(nameField);

        Path start = startFolder(lastParent, host.suggestedParent());
        TextField locationField = new TextField(start.toString());
        locationField.setId("ade-new-project-location");
        TextInputKeymap.install(locationField, host.keymap());
        HBox.setHgrow(locationField, Priority.ALWAYS);
        Label locationLabel = new Label(tr("ade.newProject.location"));
        locationLabel.setLabelFor(locationField);
        Button browse = new Button(tr("ade.newProject.browse"));
        browse.setOnAction(e -> {
            Path typed = parentOf(locationField.getText());
            java.io.File picked = host.chooseFolder(typed != null ? typed : start);
            if (picked != null) {
                locationField.setText(
                        picked.toPath().toAbsolutePath().normalize().toString());
            }
        });
        HBox locationRow = UiZoom.spacing(new HBox(locationField, browse), 6);
        locationRow.setAlignment(Pos.CENTER_LEFT);

        Label willCreate = new Label();
        willCreate.getStyleClass().add("text-muted");
        willCreate.setWrapText(true);

        CheckBox startGit = new CheckBox(tr("ade.newProject.git"));
        startGit.setSelected(lastStartGit);
        ControlNames.tip(startGit, tr("ade.newProject.git.tip"));

        body.getChildren()
                .addAll(startLabel, kindBox, nameLabel, nameField, locationLabel, locationRow, willCreate, startGit);

        Runnable sync = () -> {
            Kind k = chosen(kinds);
            boolean empty = k == Kind.EMPTY;
            nameLabel.setVisible(empty);
            nameLabel.setManaged(empty);
            nameField.setVisible(empty);
            nameField.setManaged(empty);
            Path parent = parentOf(locationField.getText());
            String name = nameField.getText() == null ? "" : nameField.getText().strip();
            if (!empty) {
                willCreate.setText(tr("ade.newProject.wizardNext"));
            } else if (parent == null || name.isEmpty()) {
                willCreate.setText("");
            } else {
                willCreate.setText(tr(
                        "ade.newProject.willCreate",
                        PathDisplay.collapseHome(parent.resolve(name).toString())));
            }
            boolean said = !willCreate.getText().isEmpty();
            willCreate.setVisible(said); // no blank line above the Git switch
            willCreate.setManaged(said);
        };
        kinds.selectedToggleProperty().addListener((o, was, now) -> sync.run());
        nameField.textProperty().addListener((o, was, now) -> sync.run());
        locationField.textProperty().addListener((o, was, now) -> sync.run());
        sync.run();

        BooleanBinding ready = Bindings.createBooleanBinding(
                () -> !locationField.getText().isBlank()
                        && (chosen(kinds) != Kind.EMPTY || !nameField.getText().isBlank()),
                kinds.selectedToggleProperty(),
                nameField.textProperty(),
                locationField.textProperty());

        OverlayInput.showSubmitting(
                overlay,
                tr("ade.newProject.title"),
                body,
                first == Kind.EMPTY ? nameField : radios[first.ordinal()],
                tr("ade.newProject.create"),
                ready,
                submission -> submit(
                        chosen(kinds), nameField.getText(), locationField.getText(), startGit.isSelected(), submission),
                false);
    }

    private static Kind chosen(ToggleGroup kinds) {
        return kinds.getSelectedToggle() != null && kinds.getSelectedToggle().getUserData() instanceof Kind k
                ? k
                : Kind.EMPTY;
    }

    /** The catalog key part of {@code kind}: {@code empty}, {@code template}, {@code maven}, {@code springBoot}. */
    static String key(Kind kind) {
        return switch (kind) {
            case EMPTY -> "empty";
            case TEMPLATE -> "template";
            case MAVEN -> "maven";
            case SPRING_BOOT -> "springBoot";
        };
    }

    /** The form's Create: checks what was typed, then makes the empty project or starts the wizard. */
    void submit(Kind kind, String name, String location, boolean startGit, OverlayInput.Submission submission) {
        Path parent = parentOf(location);
        if (parent == null) {
            submission.failed(tr("ade.newProject.locationRelative"));
            return;
        }
        if (kind == Kind.EMPTY) {
            String problem = nameProblem(name);
            if (problem != null) {
                submission.failed(problem);
                return;
            }
        }
        lastKind = kind;
        lastStartGit = startGit;
        lastParent = parent;
        if (kind == Kind.EMPTY) {
            makeEmpty(parent.resolve(name.strip()), name.strip(), startGit, submission);
            return;
        }
        background.accept(() -> {
            boolean there = Files.isDirectory(parent);
            Platform.runLater(() -> {
                if (!there) {
                    submission.failed(tr("ade.newProject.noLocation", PathDisplay.collapseHome(parent.toString())));
                    return;
                }
                submission.done();
                Consumer<Project> made = p -> finish(p, startGit);
                AdeProjectWizards wizards = host.wizards();
                switch (kind) {
                    case TEMPLATE -> wizards.fromTemplate(parent, made);
                    case MAVEN -> wizards.maven(parent, made);
                    case SPRING_BOOT -> wizards.springBoot(parent, made);
                    case EMPTY -> {
                        // made above
                    }
                }
            });
        });
    }

    /** Makes {@code dir} (refusing one that has anything in it), registers it as project {@code name}, then Git. */
    private void makeEmpty(Path dir, String name, boolean startGit, OverlayInput.Submission submission) {
        background.accept(() -> {
            String problem = createFolder(dir);
            Platform.runLater(() -> {
                if (problem != null) {
                    submission.failed(problem);
                    return;
                }
                submission.done();
                Project project = host.projects().createOrGet(name, dir);
                host.saveProjects();
                finish(project, startGit);
            });
        });
    }

    /** Creates {@code dir} and its parents; why it could not, or null. An empty folder that is there is used. Blocking. */
    static @Nullable String createFolder(Path dir) {
        try {
            if (Files.exists(dir)) {
                if (!Files.isDirectory(dir) || !isEmpty(dir)) {
                    return tr("ade.newProject.exists", PathDisplay.collapseHome(dir.toString()));
                }
                return null;
            }
            Files.createDirectories(dir);
            return null;
        } catch (IOException | RuntimeException e) {
            return tr(
                    "ade.newProject.createFailed",
                    PathDisplay.collapseHome(dir.toString()),
                    String.valueOf(e.getMessage()));
        }
    }

    private static boolean isEmpty(Path dir) throws IOException {
        try (var entries = Files.newDirectoryStream(dir)) {
            return !entries.iterator().hasNext();
        }
    }

    /** How {@code git init} went. */
    enum GitOutcome {
        /** A repository was made. */
        STARTED,
        /** The folder is already in a repository: none was made inside it. */
        ALREADY,
        /** Git failed or is not installed. */
        FAILED
    }

    /** Starts a Git repository in {@code dir} unless it is already in one. Blocking (runs git). */
    static GitOutcome startGit(AdeWorktrees.Git git, Path dir) {
        ProcessRunner.Result top = git.run(dir, false, "rev-parse", "--show-toplevel");
        if (top.ok()) {
            return GitOutcome.ALREADY; // a repository nested in another is nearly always a mistake
        }
        ProcessRunner.Result made = git.run(dir, false, "init", "--quiet");
        return made.ok() ? GitOutcome.STARTED : GitOutcome.FAILED;
    }

    /** What the echo area says of a project made, with the Git switch and what {@code git init} did. Pure. */
    static String note(String name, boolean askedGit, @Nullable GitOutcome git) {
        if (!askedGit || git == null) {
            return tr("ade.newProject.created", name);
        }
        return switch (git) {
            case STARTED -> tr("ade.newProject.createdGit", name);
            case ALREADY -> tr("ade.newProject.createdInRepo", name);
            case FAILED -> tr("ade.newProject.createdGitFailed", name);
        };
    }

    /** The project was made: Git when asked, then the host is told. */
    private void finish(Project project, boolean startGit) {
        Path root = project.rootPath();
        if (!startGit || root == null) {
            host.created(project, note(project.name(), false, null));
            return;
        }
        AdeWorktrees.Git g = git;
        background.accept(() -> {
            GitOutcome outcome = startGit(g, root);
            Platform.runLater(() -> host.created(project, note(project.name(), true, outcome)));
        });
    }
}
