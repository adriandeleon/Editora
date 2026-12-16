package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Tab;
import javafx.scene.control.TextInputDialog;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.base.PathDisplay;
import com.editora.build.BuildTool;
import com.editora.command.KeymapManager;
import com.editora.config.ConfigManager;
import com.editora.config.Project;
import com.editora.config.ProjectManager;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.maven.GeneratedProject;
import com.editora.maven.MavenArchetype;
import com.editora.template.TemplateRegistry;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The IDE's three New Project wizards run over the ADE window (docs/ade-projects.md, "New Project"): From Template, Maven
 * archetype and Spring Boot, each by the coordinator an IDE window runs it with, given hosts of the ADE's own. Their
 * pickers and forms are cards in the ADE window's overlay, their status lines its echo area, and Maven's output a window
 * of its own. Where an IDE window opens the project a wizard made in a new IDE window, these register it (seeded with
 * the run configuration an IDE window would get) and hand it to the caller, which starts a session in it. The wizards
 * are built on first use: an ADE window that never makes a project loads none of them. FX thread.
 */
final class AdeProjectWizards {

    /** What the wizards need of the ADE window. */
    interface Host {
        SharedConfig shared();

        KeymapManager keymap();

        /** The window's overlay layer, where the pickers and forms show; null before the window is built. */
        @Nullable
        OverlayHost overlay();

        /** The ADE window; null before it is built. */
        @Nullable
        Stage stage();

        AdeWindow.Echo echo();

        /** An IDE window's templates (the running plugins' with them), or null when no IDE window is open. */
        @Nullable
        TemplateRegistry openTemplates();

        /** Opens {@code url} as the window's links do. */
        void openUrl(String url);
    }

    private final Host host;

    private @Nullable TemplateCoordinator templates;
    private @Nullable MavenProjectCoordinator maven;
    private @Nullable SpringInitializrCoordinator spring;
    private @Nullable BuildOutput mavenOutput;
    private @Nullable Stage mavenOutputWindow;

    /** Told of the project the wizard running now made; each start replaces it. */
    private Consumer<Project> created = p -> {};

    AdeProjectWizards(Host host) {
        this.host = host;
    }

    /**
     * Starts {@code kind}'s wizard, generating into {@code parent}; {@code done} gets the project it made. An empty
     * folder has no wizard: {@link AdeNewProject} makes it.
     */
    void start(AdeNewProject.Kind kind, Path parent, Consumer<Project> done) {
        switch (kind) {
            case TEMPLATE -> fromTemplate(parent, done);
            case MAVEN -> maven(parent, done);
            case SPRING_BOOT -> springBoot(parent, done);
            case EMPTY -> throw new IllegalArgumentException("an empty folder has no wizard");
        }
    }

    /** New Project from Template, its Location starting at {@code parent}; {@code done} gets the project it made. */
    void fromTemplate(Path parent, Consumer<Project> done) {
        handTo(done);
        TemplateCoordinator t = templates();
        TemplateRegistry open = host.openTemplates();
        // An IDE window's list holds the plugins' templates too; without one, the bundled and your own.
        t.templates = open != null ? open : new TemplateRegistry(new ConfigManager(host.shared()));
        t.newProjectFromTemplate(parent);
    }

    /** New Maven Project, generated into {@code parent}; {@code done} gets the project it made. */
    void maven(Path parent, Consumer<Project> done) {
        handTo(done);
        maven().newProject(parent);
    }

    /** New Spring Boot Project, generated into {@code parent}; {@code done} gets the project it made. */
    void springBoot(Path parent, Consumer<Project> done) {
        handTo(done);
        spring().newProject(parent);
    }

    /** The window is closing: a Maven generation still running is stopped. */
    void shutdown() {
        MavenProjectCoordinator m = maven;
        if (m != null) {
            m.shutdown();
        }
        Stage out = mavenOutputWindow;
        if (out != null) {
            out.close();
        }
    }

    /** The window a wizard's coordinator sees (tests). */
    CoordinatorHost wizardHost() {
        return new WizardHost();
    }

    /** New Maven Project's window hooks (tests). */
    MavenProjectCoordinator.Ops mavenOps() {
        return new MavenOps();
    }

    /** New Spring Boot Project's window hooks (tests). */
    SpringInitializrCoordinator.Ops springOps() {
        return new SpringOps();
    }

    /** Sets who is told of the project the wizard running now makes. */
    void handTo(Consumer<Project> done) {
        created = done;
    }

    /** {@code future}'s project, once it is registered and seeded, to {@link #created} on the FX thread. */
    private void whenRegistered(CompletableFuture<Project> future) {
        Consumer<Project> to = created;
        future.thenAccept(p -> Platform.runLater(() -> to.accept(p)));
    }

    private ProjectManager projects() {
        return host.shared().projects();
    }

    private Settings settings() {
        return host.shared().getSettings();
    }

    // --- the coordinators, built on first use ----------------------------------------------------------------------

    /** New Project from Template's coordinator over this window (tests drive its form). */
    TemplateCoordinator templates() {
        TemplateCoordinator t = templates;
        if (t == null) {
            t = new TemplateCoordinator(new TemplateWizardHost());
            // The project the template made: registered by the coordinator; here it starts no IDE window.
            t.openProject = (project, primary) -> created.accept(project);
            templates = t;
        }
        return t;
    }

    /** New Maven Project's coordinator over this window, built now if this is its first use (tests). */
    MavenProjectCoordinator maven() {
        MavenProjectCoordinator m = maven;
        if (m == null) {
            BuildOutput out = new BuildOutput();
            mavenOutput = out;
            m = new MavenProjectCoordinator(new WizardHost(), mavenOps(), out);
            maven = m;
        }
        return m;
    }

    /** New Spring Boot Project's coordinator over this window, built now if this is its first use (tests). */
    SpringInitializrCoordinator spring() {
        SpringInitializrCoordinator s = spring;
        if (s == null) {
            s = new SpringInitializrCoordinator(new WizardHost(), springOps());
            spring = s;
        }
        return s;
    }

    /** Shows Maven's output in a window of its own over the ADE window: the IDE shows it in its Output tool window. */
    private void showMavenOutput() {
        BuildOutput out = mavenOutput;
        Stage owner = host.stage();
        if (out == null || owner == null) {
            return;
        }
        Stage w = mavenOutputWindow;
        if (w == null) {
            w = new Stage();
            w.initOwner(owner);
            w.setTitle(tr("ade.newProject.mavenOutput.title"));
            Scene scene = new Scene(out.panel(), UiZoom.px(820), UiZoom.px(420));
            scene.getStylesheets().setAll(owner.getScene().getStylesheets()); // the ADE window's theme
            w.setScene(scene);
            WindowPlacement.centerOnOwner(w, owner, UiZoom.px(820), UiZoom.px(420));
            mavenOutputWindow = w;
        }
        if (w.isShowing()) {
            w.toFront();
        } else {
            w.show();
        }
    }

    // --- the hosts -------------------------------------------------------------------------------------------------

    /** The window a wizard's coordinator sees: the ADE's echo area, overlay and window, and no editor. */
    private final class WizardHost implements CoordinatorHost {
        private final RemovalUndo removals = new RemovalUndo(text -> host.echo().say(text));

        @Override
        public Settings settings() {
            return AdeProjectWizards.this.settings();
        }

        @Override
        public Path configDir() {
            return host.shared().getConfigDir();
        }

        @Override
        public boolean simpleModeActive() {
            return false;
        }

        @Override
        public boolean appThemeDark() {
            return Themes.isDark(settings().getTheme());
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            // the ADE window has no editor tabs
        }

        @Override
        public @Nullable EditorBuffer activeBuffer() {
            return null;
        }

        @Override
        public boolean isLocalBuffer(EditorBuffer buffer) {
            return true;
        }

        @Override
        public void setStatus(@Nullable String message) {
            host.echo().say(message);
        }

        @Override
        public RemovalUndo removalUndo() {
            return removals;
        }

        @Override
        public void setError(@Nullable String message) {
            if (message == null) {
                host.echo().say(null);
            } else {
                host.echo().error(message);
            }
        }

        @Override
        public AutoCloseable startBackgroundTask(String label) {
            return () -> {}; // the echo area says what runs; the ADE window has no task indicator
        }

        @Override
        public long fileSize(Path file) {
            try {
                return Files.size(file);
            } catch (java.io.IOException | RuntimeException e) {
                return -1;
            }
        }

        @Override
        public String bufferBaseName(EditorBuffer buffer) {
            return "";
        }

        @Override
        public void requestSave() {
            host.shared().saveSettings();
        }

        @Override
        public void save() {
            host.shared().saveSettings();
        }

        @Override
        public void syncSettingsWindow() {
            // no Settings window of its own
        }

        @Override
        public void applyAutocomplete() {
            // no editor buffers
        }

        @Override
        public void ensurePreviewControls(EditorBuffer buffer) {
            // no editor buffers
        }

        @Override
        public void restoreMarkdownMode(EditorBuffer buffer) {
            // no editor buffers
        }

        @Override
        public void openExternalUrl(String url) {
            host.openUrl(url);
        }

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            AdeProjectWizards.this.promptText(title, label, initial, onAccept);
        }

        @Override
        public OverlayHost overlayHost() {
            OverlayHost o = host.overlay();
            if (o == null) {
                throw new IllegalStateException("the ADE window is not built");
            }
            return o;
        }

        @Override
        public Window window() {
            return stage();
        }
    }

    private Stage stage() {
        Stage s = host.stage();
        if (s == null) {
            throw new IllegalStateException("the ADE window is not built");
        }
        return s;
    }

    private void promptText(String title, String label, String initial, Consumer<String> onAccept) {
        TextInputDialog dialog = Dialogs.styled(new TextInputDialog(initial));
        dialog.initOwner(stage());
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setContentText(label);
        Dialogs.showAndWait(dialog).ifPresent(onAccept);
    }

    /** New Project from Template's window: the ADE's, with no editor, the project registered and handed on. */
    private final class TemplateWizardHost implements TemplateCoordinator.Host {
        private final WizardHost window = new WizardHost();
        private @Nullable ConfigManager config;

        @Override
        public FileWorkflowCoordinator fileWorkflows() {
            throw new UnsupportedOperationException("the ADE window opens no files");
        }

        @Override
        public Stage stage() {
            return AdeProjectWizards.this.stage();
        }

        @Override
        public ConfigManager config() {
            ConfigManager c = config;
            if (c == null) {
                c = new ConfigManager(host.shared());
                config = c;
            }
            return c;
        }

        @Override
        public KeymapManager keymap() {
            return host.keymap();
        }

        @Override
        public OverlayHost overlayHost() {
            return window.overlayHost();
        }

        @Override
        public @Nullable ProjectPanel projectPanel() {
            return null;
        }

        @Override
        public ProjectManager projects() {
            return AdeProjectWizards.this.projects();
        }

        @Override
        public @Nullable Project windowProject() {
            return null; // the wizard's Location is given
        }

        @Override
        public @Nullable WindowManager windowManager() {
            return null;
        }

        @Override
        public boolean projectsEnabled() {
            return true; // the ADE's sidebar lists projects whatever the IDE's Projects setting says
        }

        @Override
        public String homeCollapsed(String full) {
            return PathDisplay.collapseHome(full);
        }

        @Override
        public void setStatus(String message) {
            window.setStatus(message);
        }

        @Override
        public void setError(String message) {
            window.setError(message);
        }

        @Override
        public @Nullable EditorBuffer activeBuffer() {
            return null;
        }

        @Override
        public Tab addBuffer(EditorBuffer buffer) {
            throw new UnsupportedOperationException("the ADE window opens no files");
        }

        @Override
        public Tab addBuffer(EditorBuffer buffer, boolean select) {
            throw new UnsupportedOperationException("the ADE window opens no files");
        }

        @Override
        public Tab addBuffer(EditorBuffer buffer, boolean select, boolean resolvePathSettings) {
            throw new UnsupportedOperationException("the ADE window opens no files");
        }

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            AdeProjectWizards.this.promptText(title, label, initial, onAccept);
        }
    }

    /** New Maven Project's window hooks: no editor, the project registered and handed on, the output in a window. */
    private final class MavenOps implements MavenProjectCoordinator.Ops {
        @Override
        public @Nullable Path defaultParentDir() {
            return null; // the ADE names the folder
        }

        @Override
        public @Nullable EditorBuffer openBuffer(Path file) {
            return null;
        }

        @Override
        public void openProject(Path root, String name, GeneratedProject.@Nullable MainClass main) {
            whenRegistered(NewMavenProjectSession.register(projects(), host.shared(), root, name, main));
        }

        @Override
        public boolean projectsEnabled() {
            return true; // its pom is seeded into the project's session, not opened here
        }

        @Override
        public void openPath(Path file) {
            // the ADE window opens no files: the project's session opens it in the IDE
        }

        @Override
        public void openConsole() {
            showMavenOutput();
        }

        @Override
        public KeymapManager keymap() {
            return host.keymap();
        }

        @Override
        public boolean confirmArchetype(MavenArchetype archetype) {
            return consentFor(archetype) != MavenProjectCoordinator.Consent.CANCEL;
        }

        @Override
        public MavenProjectCoordinator.Consent consentFor(MavenArchetype archetype) {
            return NewMavenProjectSession.confirmArchetype(stage(), archetype);
        }

        @Override
        public void refreshProjectTree() {
            // no project tree in the ADE window
        }
    }

    /** New Spring Boot Project's window hooks: no editor, the project registered and handed on. */
    private final class SpringOps implements SpringInitializrCoordinator.Ops {
        @Override
        public @Nullable Path projectRoot() {
            return null; // the ADE names the folder
        }

        @Override
        public KeymapManager keymap() {
            return host.keymap();
        }

        @Override
        public void openProject(Path root, String name, GeneratedProject.@Nullable MainClass main, BuildTool tool) {
            whenRegistered(
                    NewMavenProjectSession.registerSpringBoot(projects(), host.shared(), root, name, main, tool));
        }

        @Override
        public boolean projectsEnabled() {
            return true; // its files are seeded into the project's session, not opened here
        }

        @Override
        public void openPath(Path file) {
            // the ADE window opens no files
        }

        @Override
        public void refreshProjectTree() {
            // no project tree in the ADE window
        }
    }
}
