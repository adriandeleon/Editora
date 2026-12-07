package com.editora.ui;

import java.nio.file.Path;

import com.editora.build.BuildTool;
import com.editora.command.KeymapManager;
import com.editora.maven.GeneratedProject;
import org.jspecify.annotations.Nullable;

/** The window hooks New Spring Boot Project needs, over one {@link MainController}. */
final class SpringInitializrWindowOps implements SpringInitializrCoordinator.Ops {

    private final MainController c;

    SpringInitializrWindowOps(MainController controller) {
        this.c = controller;
    }

    @Override
    public @Nullable Path defaultParentDir() {
        return c.templateActions.defaultNewDir();
    }

    @Override
    public KeymapManager keymap() {
        return c.keymap;
    }

    @Override
    public void openProject(Path root, String name, GeneratedProject.@Nullable MainClass main, BuildTool tool) {
        if (projectsEnabled()) { // else it is on disk, not registered as a project
            NewMavenProjectSession.openSpringBoot(c.projects, c.config, c.windowManager, root, name, main, tool);
        }
    }

    @Override
    public boolean projectsEnabled() {
        return c.projectsEnabled() && c.windowManager != null;
    }

    @Override
    public void openPath(Path file) {
        c.fileWorkflows.openPath(file);
    }

    @Override
    public void refreshProjectTree() {
        if (c.projectPanel != null) {
            c.projectPanel.refreshTree();
        }
    }
}
