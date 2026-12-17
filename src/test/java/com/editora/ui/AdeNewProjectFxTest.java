package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.ade.AdeController;
import com.editora.base.PathDisplay;
import com.editora.config.Project;
import com.editora.config.Settings;
import com.editora.template.Template;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's New Project at work (docs/ade-projects.md, "New Project"): an empty project made from the form, with its
 * Git repository, listed in the IDE's projects and the start screen then open on it; a folder in use refused with the
 * form kept; and From Template run over the ADE window, its project handed to the ADE rather than to a new IDE window.
 */
@Tag("fx")
class AdeNewProjectFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        AdeNewProject.forgetLastChoices(); // each test starts from the form's defaults
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private AdeSessions openAde() throws Exception {
        Path project = Files.createDirectories(dir.resolve("calc"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            Settings s = shared.getSettings();
            s.setKeymap("cua");
            s.setKeymapChosen(true);
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private <T extends Node> List<T> inAde(Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(fx.ade().stage().getScene().getRoot(), type, out);
        return out;
    }

    private static <T extends Node> void collect(Node node, Class<T> type, List<T> out) {
        if (type.isInstance(node) && node.isVisible()) {
            out.add(type.cast(node));
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, type, out);
            }
        }
    }

    private @Nullable Button button(String text) {
        return inAde(Button.class).stream()
                .filter(b -> text.equals(b.getText()))
                .findFirst()
                .orElse(null);
    }

    private @Nullable TextField field(String prompt) {
        return inAde(TextField.class).stream()
                .filter(f -> prompt.equals(f.getPromptText()))
                .findFirst()
                .orElse(null);
    }

    /** The New Project form's Location. */
    private TextField location() {
        return inAde(TextField.class).stream()
                .filter(f -> "ade-new-project-location".equals(f.getId()))
                .findFirst()
                .orElseThrow();
    }

    private String formError() {
        return inAde(Label.class).stream()
                .filter(l -> l.getStyleClass().contains("overlay-form-error"))
                .map(Label::getText)
                .findFirst()
                .orElse("");
    }

    private @Nullable AdeStartScreen startScreen(AdeSessions sessions) {
        List<AdeStartScreen> found = new ArrayList<>();
        collect(sessions.center(), AdeStartScreen.class, found);
        return found.isEmpty() ? null : found.getFirst();
    }

    private static @Nullable Project projectAt(com.editora.config.SharedConfig shared, Path root) {
        return shared.projects().list().stream()
                .filter(p -> root.toString().equals(p.root()))
                .findFirst()
                .orElse(null);
    }

    /** The windows of their own on screen (not owned by another): the IDE's and the ADE's. */
    private static long topWindows() {
        return Window.getWindows().stream()
                .filter(w -> w instanceof Stage s && s.isShowing() && s.getOwner() == null)
                .count();
    }

    @Test
    void anEmptyProjectIsMadeWithGitListedAndTheStartScreenOpensOnIt() throws Exception {
        AdeSessions sessions = openAde();
        long windowsBefore = FxTestSupport.callOnFx(AdeNewProjectFxTest::topWindows);
        Path parent = dir.resolve("work"); // not there yet: made with the project
        FxTestSupport.runOnFx(sessions::newProject);
        Await.until(() -> onFx(() -> field(tr("ade.newProject.namePrompt")) != null), "the New Project form");
        FxTestSupport.runOnFx(() -> {
            Button create = button(tr("ade.newProject.create"));
            assertNotNull(create);
            assertTrue(create.isDisabled(), "no name yet: Create waits for one");
            location().setText(parent.toString());
            field(tr("ade.newProject.namePrompt")).setText("demo");
            assertFalse(create.isDisabled());
            assertTrue(
                    inAde(Label.class).stream()
                            .anyMatch(l -> tr(
                                            "ade.newProject.willCreate",
                                            PathDisplay.collapseHome(
                                                    parent.resolve("demo").toString()))
                                    .equals(l.getText())),
                    "the form says which folder it makes");
            create.fire();
        });
        Path made = parent.resolve("demo");
        Await.until(
                () -> onFx(() -> {
                    AdeStartScreen start = startScreen(sessions);
                    return start != null && "demo".equals(start.project.getText());
                }),
                "the start screen on the new project");
        assertTrue(Files.isDirectory(made), "the folder is made");
        assertTrue(Files.isDirectory(made.resolve(".git")), "with a Git repository");
        Project p = FxTestSupport.callOnFx(() -> projectAt(fx.shared, made));
        assertNotNull(p, "listed in the IDE's projects");
        assertEquals("demo", p.name());
        assertEquals(windowsBefore, FxTestSupport.callOnFx(AdeNewProjectFxTest::topWindows), "no IDE window opened");
    }

    @Test
    void aFolderInUseIsRefusedAndTheFormKeepsWhatWasTyped() throws Exception {
        AdeSessions sessions = openAde();
        Path taken = Files.createDirectories(dir.resolve("taken"));
        Files.writeString(taken.resolve("README.md"), "mine");
        FxTestSupport.runOnFx(sessions::newProject);
        Await.until(() -> onFx(() -> field(tr("ade.newProject.namePrompt")) != null), "the New Project form");
        FxTestSupport.runOnFx(() -> {
            location().setText(dir.toString());
            field(tr("ade.newProject.namePrompt")).setText("taken");
            button(tr("ade.newProject.create")).fire();
        });
        Await.until(() -> onFx(() -> !formError().isEmpty()), "the refusal");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.newProject.exists", PathDisplay.collapseHome(taken.toString())), formError());
            assertEquals("taken", field(tr("ade.newProject.namePrompt")).getText(), "the name is kept");
        });
        assertEquals(null, FxTestSupport.callOnFx(() -> projectAt(fx.shared, taken)), "nothing listed");
        assertEquals("mine", Files.readString(taken.resolve("README.md")), "nothing touched");

        FxTestSupport.runOnFx(() -> {
            location().setText("relative/folder");
            button(tr("ade.newProject.create")).fire();
        });
        Await.until(
                () -> onFx(() -> tr("ade.newProject.locationRelative").equals(formError())),
                "a relative location refused");
    }

    @Test
    void fromTemplateRunsOverTheAdeWindowAndHandsItsProjectToTheAde() throws Exception {
        AdeSessions sessions = openAde();
        long windowsBefore = FxTestSupport.callOnFx(AdeNewProjectFxTest::topWindows);
        Path parent = Files.createDirectories(dir.resolve("templates"));
        FxTestSupport.runOnFx(sessions::newProject);
        Await.until(() -> onFx(() -> field(tr("ade.newProject.namePrompt")) != null), "the New Project form");
        FxTestSupport.runOnFx(() -> {
            RadioButton template = inAde(RadioButton.class).stream()
                    .filter(r -> tr("ade.newProject.kind.template").equals(r.getText()))
                    .findFirst()
                    .orElseThrow();
            template.fire();
            assertEquals(null, field(tr("ade.newProject.namePrompt")), "no Name: the template's form asks it");
            location().setText(parent.toString());
            button(tr("ade.newProject.create")).fire();
        });
        // The template picker shows in the ADE window, over its overlay.
        Await.until(
                () -> onFx(() -> inAde(Label.class).stream()
                        .anyMatch(l -> tr("template.project.title").equals(l.getText()))),
                "the template picker in the ADE window");
        // Pick the template as the picker would, then fill the template's own form.
        TemplateCoordinator templates =
                FxTestSupport.callOnFx(() -> sessions.wizards().templates());
        Template py = FxTestSupport.callOnFx(() -> templates.templates.all().stream()
                .filter(t -> t.id().equals("python-project"))
                .findFirst()
                .orElseThrow());
        FxTestSupport.runOnFx(() -> {
            sessions.overlayHost().hide();
            templates.beginProject(py, parent);
        });
        Await.until(() -> onFx(() -> button(tr("dialog.template.create")) != null), "the template's form");
        FxTestSupport.runOnFx(() -> {
            TextField name = field(tr("template.project.namePrompt"));
            assertNotNull(name);
            name.setText("shop");
            button(tr("dialog.template.create")).fire();
        });
        Path made = parent.resolve("shop");
        Await.until(
                () -> onFx(() -> {
                    AdeStartScreen start = startScreen(sessions);
                    return start != null && "shop".equals(start.project.getText());
                }),
                "the start screen on the template's project");
        assertNotNull(FxTestSupport.callOnFx(() -> projectAt(fx.shared, made)), "listed in the IDE's projects");
        assertTrue(Files.isDirectory(made.resolve(".git")), "the Git switch was on: a repository");
        assertEquals(windowsBefore, FxTestSupport.callOnFx(AdeNewProjectFxTest::topWindows), "no IDE window opened");
    }
}
