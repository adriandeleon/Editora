package com.editora.ui;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import javafx.scene.control.Tab;

import com.editora.build.BuildTool;
import com.editora.command.KeymapManager;
import com.editora.maven.GeneratedProject;
import org.jspecify.annotations.Nullable;

/** The window hooks New Spring Boot Project and Add Starters need, over one {@link MainController}. */
final class SpringInitializrWindowOps implements SpringInitializrCoordinator.Ops, SpringStartersCoordinator.Ops {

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
    public void whenLoaded(Path file, Runnable action) {
        c.fileWorkflows.whenLoaded(file, action);
    }

    @Override
    public void reviewEdit(
            Path file, String before, String after, String why, CompletableFuture<ProposalPane.Decision> decided) {
        ProposalPane pane = ProposalTabs.build(
                String.valueOf(file.getFileName()),
                file,
                before,
                after,
                com.editora.diff.DiffEngine.compute(before, after, com.editora.diff.DiffEngine.DiffOptions.DEFAULT),
                why,
                SpringStartersCoordinator.PROPOSER,
                decided,
                c.config.getSettings());
        pane.hideReason(); // no one to tell why
        Tab tab = c.addContentTab(pane, true);
        ProposalTabs.closeWhenDecided(tab, pane, c.editorArea::contains, c::closeTab);
    }

    @Override
    public void refreshProjectTree() {
        if (c.projectPanel != null) {
            c.projectPanel.refreshTree();
        }
    }
}
