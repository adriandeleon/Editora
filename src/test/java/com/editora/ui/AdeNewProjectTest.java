package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.editora.base.PathDisplay;
import com.editora.build.BuildTool;
import com.editora.build.SpringBootRun;
import com.editora.config.ConfigManager;
import com.editora.config.Project;
import com.editora.config.ProjectManager;
import com.editora.config.RunConfiguration;
import com.editora.config.Settings;
import com.editora.config.WorkspaceState;
import com.editora.maven.GeneratedProject;
import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The deciding parts of the ADE's New Project (docs/ade-projects.md, "New Project"): what a name and a location may
 * be, which folder may become a project, when {@code git init} runs, what the echo area says, and a generated project
 * registered and seeded with no IDE window opened.
 */
class AdeNewProjectTest {

    @TempDir
    Path work;

    @Test
    void aNameMustBeThereAndUsableAsAFolderName() {
        assertEquals(tr("ade.newProject.nameRequired"), AdeNewProject.nameProblem("  "));
        assertEquals(tr("ade.newProject.nameInvalid", "a/b"), AdeNewProject.nameProblem("a/b"));
        assertNull(AdeNewProject.nameProblem(" demo "));
    }

    @Test
    void theLocationIsAnAbsoluteFolderAndTheLastOneComesFirst() {
        assertNull(AdeNewProject.parentOf("relative/dir"));
        assertNull(AdeNewProject.parentOf(" "));
        assertEquals(work, AdeNewProject.parentOf(work.toString()));
        assertEquals(work, AdeNewProject.startFolder(work, Path.of("/elsewhere")));
        assertEquals(Path.of("/elsewhere"), AdeNewProject.startFolder(null, Path.of("/elsewhere")));
    }

    @Test
    void mavenIsOfferedOnlyWithMavenSupportOn() {
        Settings s = new Settings();
        s.setMavenSupport(false);
        assertTrue(!AdeNewProject.available(AdeNewProject.Kind.MAVEN, s));
        assertTrue(AdeNewProject.available(AdeNewProject.Kind.SPRING_BOOT, s));
        s.setMavenSupport(true);
        assertTrue(AdeNewProject.available(AdeNewProject.Kind.MAVEN, s));
    }

    @Test
    void anEmptyOrMissingFolderIsUsedAndOneWithFilesRefused() throws Exception {
        Path fresh = work.resolve("a/b/new");
        assertNull(AdeNewProject.createFolder(fresh));
        assertTrue(Files.isDirectory(fresh), "made with its parents");
        assertNull(AdeNewProject.createFolder(fresh), "an empty folder that is there is used");
        Files.writeString(fresh.resolve("x.txt"), "x");
        assertEquals(
                tr("ade.newProject.exists", PathDisplay.collapseHome(fresh.toString())),
                AdeNewProject.createFolder(fresh));
        Path file = Files.writeString(work.resolve("plain"), "x");
        assertEquals(
                tr("ade.newProject.exists", PathDisplay.collapseHome(file.toString())),
                AdeNewProject.createFolder(file));
    }

    @Test
    void gitInitRunsOnlyOutsideARepository() {
        List<String> ran = new ArrayList<>();
        AdeWorktrees.Git inRepo = (dir, slow, env, args) -> {
            ran.add(String.join(" ", args));
            return new ProcessRunner.Result(0, "/top\n", "");
        };
        assertEquals(AdeNewProject.GitOutcome.ALREADY, AdeNewProject.startGit(inRepo, work));
        assertEquals(List.of("rev-parse --show-toplevel"), ran, "no repository inside another");

        ran.clear();
        AdeWorktrees.Git outside = (dir, slow, env, args) -> {
            ran.add(String.join(" ", args));
            return new ProcessRunner.Result(args[0].equals("init") ? 0 : 128, "", "not a git repository");
        };
        assertEquals(AdeNewProject.GitOutcome.STARTED, AdeNewProject.startGit(outside, work));
        assertEquals(List.of("rev-parse --show-toplevel", "init --quiet"), ran);

        AdeWorktrees.Git broken = (dir, slow, env, args) -> new ProcessRunner.Result(127, "", "git: not found");
        assertEquals(AdeNewProject.GitOutcome.FAILED, AdeNewProject.startGit(broken, work));
    }

    @Test
    void theNoteSaysWhatGitDid() {
        assertEquals(tr("ade.newProject.created", "p"), AdeNewProject.note("p", false, null));
        assertEquals(tr("ade.newProject.created", "p"), AdeNewProject.note("p", true, null), "git never ran");
        assertEquals(
                tr("ade.newProject.createdGit", "p"), AdeNewProject.note("p", true, AdeNewProject.GitOutcome.STARTED));
        assertEquals(
                tr("ade.newProject.createdInRepo", "p"),
                AdeNewProject.note("p", true, AdeNewProject.GitOutcome.ALREADY));
        assertEquals(
                tr("ade.newProject.createdGitFailed", "p"),
                AdeNewProject.note("p", true, AdeNewProject.GitOutcome.FAILED));
    }

    @Test
    void everyKindHasItsLabelAndTip() {
        for (AdeNewProject.Kind k : AdeNewProject.Kind.values()) {
            String key = "ade.newProject.kind." + AdeNewProject.key(k);
            assertTrue(!tr(key).equals(key), key);
            assertTrue(!tr(key + ".tip").equals(key + ".tip"), key + ".tip");
        }
    }

    @Test
    void aGeneratedSpringBootProjectIsRegisteredAndSeededWithNoWindow() throws Exception {
        Path config = work.resolve("config");
        Path root = Files.createDirectories(work.resolve("shop"));
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Path app = root.resolve("src/main/java/com/acme/shop/ShopApplication.java");
        Files.createDirectories(app.getParent());
        Files.writeString(app, "");
        ProjectManager projects = new ProjectManager(config);
        ConfigManager configManager = new ConfigManager(config);

        Project project = NewMavenProjectSession.registerSpringBoot(
                        projects,
                        configManager.shared(),
                        root,
                        "shop",
                        new GeneratedProject.MainClass("com.acme.shop.ShopApplication", app),
                        BuildTool.MAVEN)
                .get(30, TimeUnit.SECONDS);

        assertEquals("shop", project.name());
        assertTrue(projects.list().contains(project), "listed in the IDE's projects");
        Path stateFile = projects.stateFile(project);
        assertTrue(Files.isRegularFile(stateFile), "seeded before the future completes");
        ConfigManager reread = new ConfigManager(configManager.shared(), stateFile);
        reread.load();
        WorkspaceState state = reread.getWorkspaceState();
        RunConfiguration run = state.getRunConfigurations().get(0);
        assertEquals(SpringBootRun.TYPE, run.type());
        assertEquals("com.acme.shop.ShopApplication", run.mainClass());
        assertEquals(app.toString(), state.getActiveFile());
    }

    @Test
    void aGeneratedMavenProjectIsRegisteredAndSeededWithNoWindow() throws Exception {
        Path config = work.resolve("config");
        Path root = Files.createDirectories(work.resolve("calc"));
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Path app = root.resolve("src/main/java/com/acme/App.java");
        Files.createDirectories(app.getParent());
        Files.writeString(app, "");
        ProjectManager projects = new ProjectManager(config);
        ConfigManager configManager = new ConfigManager(config);

        Project project = NewMavenProjectSession.register(
                        projects,
                        configManager.shared(),
                        root,
                        "calc",
                        new GeneratedProject.MainClass("com.acme.App", app))
                .get(30, TimeUnit.SECONDS);

        Path stateFile = projects.stateFile(project);
        assertTrue(Files.isRegularFile(stateFile), "seeded before the future completes");
        ConfigManager reread = new ConfigManager(configManager.shared(), stateFile);
        reread.load();
        WorkspaceState state = reread.getWorkspaceState();
        assertEquals("com.acme.App", state.getRunConfigurations().get(0).mainClass());
        assertEquals(
                root.resolve("pom.xml").toString(), state.getOpenFiles().get(1).getPath());
    }
}
