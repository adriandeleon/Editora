package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import com.editora.build.BuildTool;
import com.editora.build.SpringBootRun;
import com.editora.config.ConfigManager;
import com.editora.config.Project;
import com.editora.config.ProjectManager;
import com.editora.config.RunConfiguration;
import com.editora.config.WorkspaceState;
import com.editora.maven.GeneratedProject;
import com.editora.run.BuildBeforeLaunch;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A project New Spring Boot Project made opens on its application class with a Spring Boot run configuration,
 * built first by the project's own build tool: Gradle's for a Gradle project, where the Maven wizard's seeding
 * always said Maven.
 */
class NewSpringBootProjectSessionTest {

    @TempDir
    Path work;

    @Test
    void aGradleProjectIsSeededWithASpringBootConfigurationBuiltByGradle() throws Exception {
        Path config = work.resolve("config");
        Path root = Files.createDirectories(work.resolve("shop"));
        Files.writeString(root.resolve("build.gradle.kts"), "");
        Path app = root.resolve("src/main/java/com/acme/shop/ShopApplication.java");
        Files.createDirectories(app.getParent());
        Files.writeString(app, "");
        ProjectManager projects = new ProjectManager(config);
        ConfigManager configManager = new ConfigManager(config);

        NewMavenProjectSession.openSpringBoot(
                projects,
                configManager,
                null,
                root,
                "shop",
                new GeneratedProject.MainClass("com.acme.shop.ShopApplication", app),
                BuildTool.GRADLE);

        Project project = projects.createOrGet("shop", root);
        Path stateFile = projects.stateFile(project);
        Await.until(() -> Files.isRegularFile(stateFile), "the session written");
        ConfigManager reread = new ConfigManager(configManager.shared(), stateFile);
        reread.load();
        WorkspaceState state = reread.getWorkspaceState();
        RunConfiguration run = state.getRunConfigurations().get(0);
        assertEquals(SpringBootRun.TYPE, run.type());
        assertEquals("com.acme.shop.ShopApplication", run.mainClass());
        assertEquals(BuildBeforeLaunch.seededStep(BuildTool.GRADLE), run.beforeLaunch());
        assertEquals("shop", state.getSelectedRunConfig());
        assertEquals(app.toString(), state.getActiveFile());
        assertEquals(
                root.resolve("build.gradle.kts").toString(),
                state.getOpenFiles().get(1).getPath(),
                "the Kotlin DSL build file beside it");
    }
}
