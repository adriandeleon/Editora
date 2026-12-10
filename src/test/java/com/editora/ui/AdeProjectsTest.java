package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.config.Project;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** {@link AdeProjects#projectOf}: which IDE project a chat belongs to (docs/ade-projects.md, step 2). */
class AdeProjectsTest {

    @TempDir
    Path dir;

    private static Project project(String name, Path root) {
        return new Project(
                name.toLowerCase(java.util.Locale.ROOT),
                name,
                root.toAbsolutePath().toString());
    }

    private static SessionRecord chatIn(Path folder) {
        return chatIn(folder.toString());
    }

    private static SessionRecord chatIn(String folder) {
        return SessionRecord.create("claude", folder, "a chat", 1L);
    }

    @Test
    void aChatInTheRootOrBelowItIsTheProjects() throws IOException {
        Path root = Files.createDirectories(dir.resolve("editora"));
        Path sub = Files.createDirectories(root.resolve("docs/guide"));
        Project editora = project("Editora", root);
        List<Project> projects = List.of(editora);
        assertEquals(editora, AdeProjects.projectOf(chatIn(root), projects), "the root itself");
        assertEquals(editora, AdeProjects.projectOf(chatIn(sub), projects), "a subfolder");
        assertEquals(editora, AdeProjects.projectOf(chatIn(root + "/docs/../docs/guide"), projects), "not normalized");
    }

    @Test
    void aSymlinkedRootMatchesTheRealFolderEitherWay() throws IOException {
        Path real = Files.createDirectories(dir.resolve("real/torrenta"));
        Path link = dir.resolve("link");
        try {
            Files.createSymbolicLink(link, real);
        } catch (IOException | UnsupportedOperationException e) {
            assumeTrue(false, "no symlinks here: " + e);
        }
        Project byLink = project("Torrenta", link);
        assertEquals(byLink, AdeProjects.projectOf(chatIn(real), List.of(byLink)), "root a link, chat the real folder");
        Project byReal = project("Torrenta", real);
        assertEquals(byReal, AdeProjects.projectOf(chatIn(link), List.of(byReal)), "root real, chat through the link");
    }

    @Test
    void aFolderThatIsGoneStillMatchesByItsPath() {
        Path root = dir.resolve("gone-project"); // never made: the root and the chat's folder are both missing
        Project p = project("Gone", root);
        assertEquals(p, AdeProjects.projectOf(chatIn(root.resolve("src")), List.of(p)));
    }

    @Test
    void aWorktreeChatIsUnderTheProjectItWasStartedIn() throws IOException {
        Path root = Files.createDirectories(dir.resolve("editora"));
        Path tree = Files.createDirectories(dir.resolve("worktrees/agent-x"));
        Project editora = project("Editora", root);
        SessionRecord inTree = chatIn(root).withWorktree(tree.toString(), "agent/x", "main");
        assertEquals(editora, AdeProjects.projectOf(inTree, List.of(editora)));
    }

    @Test
    void noFolderAndAnotherFolderAreNoProjects() throws IOException {
        Path root = Files.createDirectories(dir.resolve("editora"));
        Path scratch = Files.createDirectories(dir.resolve("scratch"));
        Path sibling = Files.createDirectories(dir.resolve("editora-old"));
        List<Project> projects = List.of(project("Editora", root));
        assertNull(AdeProjects.projectOf(chatIn(""), projects), "No project");
        assertNull(AdeProjects.projectOf(chatIn("  "), projects));
        assertNull(AdeProjects.projectOf(chatIn(scratch), projects), "Other folders");
        assertNull(AdeProjects.projectOf(chatIn(sibling), projects), "a name that only starts like the root");
        assertNull(AdeProjects.projectOf(chatIn(root), List.of()), "no projects at all");
    }

    @Test
    void ofTwoNestedProjectsTheLongerRootWins() throws IOException {
        Path outer = Files.createDirectories(dir.resolve("mono"));
        Path inner = Files.createDirectories(outer.resolve("apps/web"));
        Project mono = project("Mono", outer);
        Project web = project("Web", inner);
        for (List<Project> order : List.of(List.of(mono, web), List.of(web, mono))) {
            assertEquals(web, AdeProjects.projectOf(chatIn(inner.resolve("src")), order), "inner, in " + order);
            assertEquals(mono, AdeProjects.projectOf(chatIn(outer.resolve("apps")), order), "outer, in " + order);
        }
    }

    @Test
    void aRemoteProjectTakesNoLocalChat() throws IOException {
        Path root = Files.createDirectories(dir.resolve("srv"));
        Project remote = new Project("remote", "Remote", "sftp://host" + root.toAbsolutePath());
        assertNull(AdeProjects.projectOf(chatIn(root), List.of(remote)));
    }

    @Test
    void theMatcherLooksEachFolderUpOnce() throws IOException {
        Path root = Files.createDirectories(dir.resolve("editora"));
        AdeProjects.Matcher matcher = new AdeProjects.Matcher(List.of(project("Editora", root)));
        for (int i = 0; i < 50; i++) {
            matcher.projectOf(root.toString());
            matcher.projectOf(root.resolve("sub").toString());
            matcher.projectOf("");
        }
        assertEquals(2, matcher.resolved(), "two folders, each resolved once; a blank one never");
    }
}
