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
    /** #2255 review, P1: a remote project ({@code sftp://} root) is no project the ADE can run a chat in. */
    @Test
    void aRemoteProjectIsLeftOutAndTakesNoChat() throws IOException {
        Path root = Files.createDirectories(dir.resolve("editora"));
        Project editora = project("Editora", root);
        Project remote = new Project("remote", "remote", "sftp://dev@example.invalid:22/srv/app");
        AdeProjects.Matcher m = new AdeProjects.Matcher(List.of(remote, editora));
        assertEquals(List.of(editora), m.projects(), "only the local project");
        assertNull(m.projectOf("/srv/app"), "a local /srv/app is not the remote host's");
        assertEquals(List.of(editora), AdeProjects.local(List.of(remote, editora)));
        assertEquals("", AdeProjects.folderOf(remote));
        assertEquals(root.toAbsolutePath().toString(), AdeProjects.folderOf(editora));
        assertNull(AdeProjects.pathOf("  "));
    }

    /**
     * #2255 review, P5: a plain matcher looks at no disk, so the FX thread never waits on a network root; one resolved
     * off it places a symlinked root's chats and then looks at the disk for no other folder.
     */
    @Test
    void aPlainMatcherLooksAtNoDiskAndAResolvedOneLooksOnlyAtWhatItWasGiven() throws IOException {
        Path real = Files.createDirectories(dir.resolve("real/torrenta"));
        Path link = dir.resolve("link");
        try {
            Files.createSymbolicLink(link, real);
        } catch (IOException | UnsupportedOperationException e) {
            assumeTrue(false, "no symlinks here: " + e);
        }
        Project byLink = project("Torrenta", link);
        AdeProjects.Matcher plain = AdeProjects.Matcher.plain(List.of(byLink));
        assertNull(plain.projectOf(real.toString()), "as written, the real folder is not under the link");
        assertEquals(byLink, plain.projectOf(link.resolve("sub").toString()), "a folder written under the link is");
        assertEquals(0, plain.resolved(), "no disk look");
        assertEquals(false, plain.resolvedRoots());
        assertEquals(false, plain.knowsAll(List.of(real.toString())));

        AdeProjects.Matcher resolved = AdeProjects.Matcher.resolve(List.of(byLink), List.of(real.toString(), ""));
        assertEquals(byLink, resolved.projectOf(real.toString()), "resolved: the real folder is the link's");
        assertEquals(true, resolved.knowsAll(List.of(real.toString(), "")));
        int looked = resolved.resolved();
        resolved.projectOf(dir.resolve("elsewhere").toString());
        assertEquals(looked, resolved.resolved(), "a folder it was not given is compared as written");
    }

    /**
     * #2255 review, P3: the IDE's "N in ADE" counts as the ADE's heading does: the project's chats, a nested project's
     * aside, a chat not run yet too, an archived one not; a window on a folder that is no project counts that folder.
     */
    @Test
    void countInCountsAsTheSidebarsHeadingDoes() throws IOException {
        Path root = Files.createDirectories(dir.resolve("editora"));
        Path nested = Files.createDirectories(root.resolve("plugins/vim"));
        Path loose = Files.createDirectories(dir.resolve("loose"));
        Project editora = project("Editora", root);
        Project vim = project("Vim", nested);
        List<SessionRecord> records = List.of(
                chatIn(root),
                chatIn(root.resolve("docs")),
                chatIn(nested),
                chatIn(root).withArchived(true),
                chatIn(loose),
                chatIn(loose.resolve("sub")),
                chatIn(""));
        AdeProjects.Matcher m = new AdeProjects.Matcher(List.of(editora, vim));
        assertEquals(2, AdeProjects.countIn(m, root, records), "the root and a subfolder; vim's and the archived not");
        assertEquals(1, AdeProjects.countIn(m, nested, records));
        assertEquals(1, AdeProjects.countIn(m, loose, records), "a folder heading counts that folder only");
    }
}
