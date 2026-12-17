package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.build.BuildTool;
import com.editora.command.KeymapManager;
import com.editora.config.Project;
import com.editora.config.ProjectManager;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.maven.GeneratedProject;
import com.editora.process.ProcessRunner;
import com.editora.template.TemplateRegistry;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's New Project form and its wizard hosts away from a window of the app's: what each kind and each refusal
 * does, the wizard of a kind started with its folder and its project's Git, and the hosts the IDE's wizards see over the
 * ADE window (its echo area, its overlay, Maven's output window, the project handed back once registered).
 */
@Tag("fx")
class AdeNewProjectFlowFxTest {

    @TempDir
    Path dir;

    private SharedConfig shared;
    private Stage stage;
    private OverlayHost overlay;
    private final List<String> echoed = new ArrayList<>();
    private final List<String> created = new ArrayList<>();
    private final List<String> wizards = new ArrayList<>();
    private final AtomicReference<@Nullable Consumer<Project>> made = new AtomicReference<>();
    private final List<String> gitRan = new ArrayList<>();
    private @Nullable Path chooserAnswer;
    private Consumer<Runnable> realBackground;
    private AdeWorktrees.Git realGit;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        shared = new SharedConfig(dir.resolve("config"), false);
        realBackground = AdeNewProject.background;
        realGit = AdeNewProject.git;
        AdeNewProject.background = Runnable::run; // the folder work and git in place
        AdeNewProject.git = (at, slow, env, args) -> {
            gitRan.add(String.join(" ", args));
            return new ProcessRunner.Result(args[0].equals("init") ? 0 : 128, "", "");
        };
        AdeNewProject.forgetLastChoices();
        FxTestSupport.runOnFx(() -> {
            StackPane root = new StackPane();
            overlay = new OverlayHost();
            overlay.install(root);
            stage = new Stage();
            stage.setScene(new Scene(root, 900, 700));
            stage.show();
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        AdeNewProject.background = realBackground;
        AdeNewProject.git = realGit;
        AdeNewProject.forgetLastChoices();
        FxTestSupport.runOnFx(() -> stage.close());
    }

    private final AdeWindow.Echo echo = new AdeWindow.Echo() {
        @Override
        public void say(@Nullable String text) {
            echoed.add(String.valueOf(text));
        }

        @Override
        public void sayWithAction(String text, String action, Runnable run) {
            echoed.add(text);
        }
    };

    private AdeNewProject form(@Nullable OverlayHost on) {
        return new AdeNewProject(new AdeNewProject.Host() {
            @Override
            public @Nullable OverlayHost overlay() {
                return on;
            }

            @Override
            public KeymapManager keymap() {
                return new KeymapManager();
            }

            @Override
            public Settings settings() {
                return shared.getSettings();
            }

            @Override
            public ProjectManager projects() {
                return shared.projects();
            }

            @Override
            public void saveProjects() {
                shared.saveProjectsQueued();
            }

            @Override
            public Path suggestedParent() {
                return dir;
            }

            @Override
            public java.io.@Nullable File chooseFolder(Path start) {
                return chooserAnswer == null ? null : chooserAnswer.toFile();
            }

            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public void startWizard(AdeNewProject.Kind kind, Path parent, Consumer<Project> done) {
                wizards.add(kind + " " + parent);
                made.set(done);
            }

            @Override
            public void created(Project project, String note) {
                created.add(project.name() + ": " + note);
            }
        });
    }

    /** What a submission reported: "done" or its failure. */
    private static final class Outcome implements OverlayInput.Submission {
        final List<String> said = new ArrayList<>();

        @Override
        public void done() {
            said.add("done");
        }

        @Override
        public void failed(String message) {
            said.add(message);
        }
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** The windows on screen that the test's stage owns. */
    private List<Window> owned() {
        return Window.getWindows().stream()
                .filter(w -> w instanceof Stage s && s.getOwner() == stage && s.isShowing())
                .toList();
    }

    private <T extends Node> List<T> inStage(Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(stage.getScene().getRoot(), type, out);
        return out;
    }

    private static <T extends Node> void collect(Node node, Class<T> type, List<T> out) {
        if (type.isInstance(node)) {
            out.add(type.cast(node));
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, type, out);
            }
        }
    }

    private RadioButton radio(AdeNewProject.Kind kind) {
        String text = tr("ade.newProject.kind." + AdeNewProject.key(kind));
        return inStage(RadioButton.class).stream()
                .filter(r -> text.equals(r.getText()))
                .findFirst()
                .orElseThrow();
    }

    private TextField byId(String id) {
        return inStage(TextField.class).stream()
                .filter(f -> id.equals(f.getId()))
                .findFirst()
                .orElseThrow();
    }

    private Button create() {
        return inStage(Button.class).stream()
                .filter(b -> tr("ade.newProject.create").equals(b.getText()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void theFormFollowsTheKindAndRemembersWhatWasChosen() throws Exception {
        shared.getSettings().setMavenSupport(false);
        FxTestSupport.runOnFx(() -> {
            form(null).show(); // no overlay yet: nothing to show on
            assertFalse(overlay.isShowing());
            form(overlay).show();
            assertTrue(radio(AdeNewProject.Kind.EMPTY).isSelected(), "an empty folder first");
            assertTrue(radio(AdeNewProject.Kind.MAVEN).isDisabled(), "Maven support is off");
            TextField name = byId("ade-new-project-name");
            TextField location = byId("ade-new-project-location");
            assertEquals(dir.toString(), location.getText());
            assertTrue(create().isDisabled(), "no name");
            name.setText("x");
            assertFalse(create().isDisabled());
            location.setText(" ");
            assertTrue(create().isDisabled(), "no location");
            location.setText("relative");
            radio(AdeNewProject.Kind.SPRING_BOOT).fire();
            assertFalse(name.isVisible(), "Spring Boot's form asks the name");
            assertFalse(create().isDisabled(), "a wizard needs no name here");
            chooserAnswer = dir.resolve("picked");
            inStage(Button.class).stream()
                    .filter(b -> tr("ade.newProject.browse").equals(b.getText()))
                    .findFirst()
                    .orElseThrow()
                    .fire();
            assertEquals(dir.resolve("picked").toString(), location.getText(), "Browse… fills Location");
            chooserAnswer = null;
            inStage(Button.class).stream()
                    .filter(b -> tr("ade.newProject.browse").equals(b.getText()))
                    .findFirst()
                    .orElseThrow()
                    .fire();
            assertEquals(dir.resolve("picked").toString(), location.getText(), "cancelled: Location kept");
            overlay.hide();
        });
        Outcome outcome = new Outcome();
        FxTestSupport.runOnFx(
                () -> form(overlay).submit(AdeNewProject.Kind.TEMPLATE, "", dir.toString(), false, outcome));
        FxTestSupport.drainFx();
        assertEquals(List.of("done"), outcome.said);
        FxTestSupport.runOnFx(() -> {
            form(overlay).show();
            assertTrue(radio(AdeNewProject.Kind.TEMPLATE).isSelected(), "the kind chosen last");
            assertEquals(dir.toString(), byId("ade-new-project-location").getText());
            overlay.hide();
        });
        // Maven chosen last, then Maven support turned off: the form starts on an empty folder.
        FxTestSupport.runOnFx(() -> form(overlay).submit(AdeNewProject.Kind.MAVEN, "", dir.toString(), false, outcome));
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            form(overlay).show();
            assertTrue(radio(AdeNewProject.Kind.EMPTY).isSelected(), "Maven is off: not offered first");
            overlay.hide();
        });
    }

    @Test
    void eachRefusalSaysWhy() throws Exception {
        Path file = Files.writeString(dir.resolve("plain.txt"), "x");
        Outcome outcome = new Outcome();
        FxTestSupport.runOnFx(() -> {
            AdeNewProject f = form(overlay);
            f.submit(AdeNewProject.Kind.EMPTY, "x", "relative", true, outcome);
            f.submit(AdeNewProject.Kind.EMPTY, " ", dir.toString(), true, outcome);
            f.submit(AdeNewProject.Kind.MAVEN, "", dir.resolve("missing").toString(), true, outcome);
            f.submit(AdeNewProject.Kind.EMPTY, "child", file.toString(), true, outcome);
        });
        FxTestSupport.drainFx();
        assertEquals(tr("ade.newProject.locationRelative"), outcome.said.get(0));
        assertEquals(tr("ade.newProject.nameRequired"), outcome.said.get(1));
        assertEquals(
                tr(
                        "ade.newProject.noLocation",
                        com.editora.base.PathDisplay.collapseHome(
                                dir.resolve("missing").toString())),
                outcome.said.get(2));
        assertTrue(
                outcome.said
                        .get(3)
                        .startsWith(tr(
                                        "ade.newProject.createFailed",
                                        com.editora.base.PathDisplay.collapseHome(
                                                file.resolve("child").toString()),
                                        "")
                                .strip()),
                outcome.said.get(3));
        assertTrue(wizards.isEmpty());
        assertTrue(created.isEmpty());
    }

    @Test
    void aWizardStartsInTheFolderAndItsProjectGetsGitWhenAsked() throws Exception {
        Outcome outcome = new Outcome();
        FxTestSupport.runOnFx(() -> form(overlay).submit(AdeNewProject.Kind.MAVEN, "", dir.toString(), true, outcome));
        FxTestSupport.drainFx();
        assertEquals(List.of("done"), outcome.said);
        assertEquals(List.of("MAVEN " + dir), wizards);
        Project p = new Project("id", "calc", dir.resolve("calc").toString());
        FxTestSupport.runOnFx(() -> made.get().accept(p));
        FxTestSupport.drainFx();
        assertEquals(List.of("calc: " + tr("ade.newProject.createdGit", "calc")), created);
        assertEquals(List.of("rev-parse --show-toplevel", "init --quiet"), gitRan);

        // The Git switch off: no git, the plain note; a project with no folder gets none either.
        created.clear();
        gitRan.clear();
        FxTestSupport.runOnFx(
                () -> form(overlay).submit(AdeNewProject.Kind.SPRING_BOOT, "", dir.toString(), false, outcome));
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> made.get().accept(p));
        FxTestSupport.runOnFx(
                () -> form(overlay).submit(AdeNewProject.Kind.TEMPLATE, "", dir.toString(), true, outcome));
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> made.get().accept(new Project("id2", "nowhere", "")));
        FxTestSupport.drainFx();
        assertEquals(
                List.of(
                        "calc: " + tr("ade.newProject.created", "calc"),
                        "nowhere: " + tr("ade.newProject.created", "nowhere")),
                created);
        assertTrue(gitRan.isEmpty());
    }

    // --- the wizards' hosts ---------------------------------------------------------------------------------------

    private AdeProjectWizards wizards(@Nullable OverlayHost on, @Nullable Stage over) {
        return new AdeProjectWizards(new AdeProjectWizards.Host() {
            @Override
            public SharedConfig shared() {
                return shared;
            }

            @Override
            public KeymapManager keymap() {
                return new KeymapManager();
            }

            @Override
            public @Nullable OverlayHost overlay() {
                return on;
            }

            @Override
            public @Nullable Stage stage() {
                return over;
            }

            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public @Nullable TemplateRegistry openTemplates() {
                return null;
            }

            @Override
            public void openUrl(String url) {
                echoed.add("url " + url);
            }
        });
    }

    @Test
    void theWizardHostIsTheAdeWindowWithNoEditor() throws Exception {
        Path file = Files.writeString(dir.resolve("f.txt"), "abc");
        FxTestSupport.runOnFx(() -> {
            AdeProjectWizards w = wizards(overlay, stage);
            CoordinatorHost host = w.wizardHost();
            assertSame(shared.getSettings(), host.settings());
            assertEquals(shared.getConfigDir(), host.configDir());
            assertFalse(host.simpleModeActive());
            host.appThemeDark();
            host.forEachBuffer(b -> {
                throw new AssertionError("no buffers");
            });
            assertNull(host.activeBuffer());
            host.setStatus("working");
            host.setError("broken");
            host.setError(null);
            assertEquals(List.of("working", "broken", "null"), echoed);
            assertEquals(3, host.fileSize(file));
            assertEquals(-1, host.fileSize(dir.resolve("gone")));
            assertSame(overlay, host.overlayHost());
            assertSame(stage, host.window());
            host.openExternalUrl("https://example.org");
            assertTrue(echoed.contains("url https://example.org"));
            host.syncSettingsWindow();
            host.applyAutocomplete();
            host.requestSave();
            try {
                host.startBackgroundTask("t").close();
            } catch (Exception e) {
                throw new AssertionError(e);
            }
            assertTrue(host.removalUndo() != null);

            CoordinatorHost unbuilt = wizards(null, null).wizardHost();
            assertThrows(IllegalStateException.class, unbuilt::overlayHost, "no window yet");
            assertThrows(IllegalStateException.class, unbuilt::window);
            assertThrows(
                    IllegalArgumentException.class,
                    () -> w.start(AdeNewProject.Kind.EMPTY, dir, p -> {}),
                    "an empty folder has no wizard");
        });
    }

    @Test
    void aGeneratedProjectIsHandedBackAndMavenOutputHasAWindow() throws Exception {
        Path root = Files.createDirectories(dir.resolve("gen"));
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        List<Project> handed = new ArrayList<>();
        AdeProjectWizards w = FxTestSupport.callOnFx(() -> wizards(overlay, stage));
        FxTestSupport.runOnFx(() -> {
            MavenProjectCoordinator.Ops maven = w.mavenOps();
            assertNull(maven.defaultParentDir());
            assertNull(maven.openBuffer(root.resolve("pom.xml")));
            assertTrue(maven.projectsEnabled());
            maven.openPath(root.resolve("pom.xml"));
            maven.refreshProjectTree();
            maven.keymap();
            maven.openConsole(); // before the wizard is built: no output to show
            assertTrue(owned().isEmpty());
            MavenProjectCoordinator built = w.maven(); // the wizard, built
            assertSame(built, w.maven(), "built once");
            maven.openConsole();
            Window out = owned().getFirst();
            assertTrue(out.isShowing(), "Maven's output in a window of its own");
            maven.openConsole(); // shown: brought forward
            assertEquals(1, owned().size());
            w.handTo(handed::add);
            maven.openProject(root, "gen", null);

            SpringInitializrCoordinator.Ops spring = w.springOps();
            assertNull(spring.projectRoot());
            assertTrue(spring.projectsEnabled());
            spring.openPath(root);
            spring.refreshProjectTree();
            spring.keymap();
            assertSame(w.spring(), w.spring(), "built once");
            spring.openProject(
                    root, "gen", new GeneratedProject.MainClass("a.App", root.resolve("App.java")), BuildTool.MAVEN);
        });
        Await.until(() -> onFx(() -> handed.size() == 2), "both projects handed back");
        assertEquals("gen", handed.getFirst().name());
        assertTrue(shared.projects().list().stream().anyMatch(p -> p.name().equals("gen")), "registered");
        FxTestSupport.runOnFx(() -> {
            w.shutdown();
            assertTrue(owned().isEmpty(), "the output window goes with the window");
            wizards(overlay, stage).shutdown(); // nothing built: nothing to stop
            AdeProjectWizards unbuilt = wizards(null, null);
            unbuilt.maven();
            unbuilt.mavenOps().openConsole(); // no ADE window yet: no output window either
            assertTrue(owned().isEmpty());
            // Maven support off: the Maven wizard says so and starts nothing.
            shared.getSettings().setMavenSupport(false);
            echoed.clear();
            w.start(AdeNewProject.Kind.MAVEN, dir, p -> {});
            assertEquals(List.of(tr("status.mavenProject.disabled")), echoed);
        });
    }

    @Test
    void fromTemplateWithNoIdeWindowListsTheTemplatesOverTheAdeWindow() throws Exception {
        AdeProjectWizards w = FxTestSupport.callOnFx(() -> wizards(overlay, stage));
        FxTestSupport.runOnFx(() -> w.start(AdeNewProject.Kind.TEMPLATE, dir, p -> {}));
        Await.until(() -> onFx(() -> overlay.isShowing()), "the template picker in the overlay");
        FxTestSupport.runOnFx(() -> {
            assertTrue(w.templates().templates != null, "a list of the ADE's own: bundled and yours");
            overlay.hide();
        });
    }
}
