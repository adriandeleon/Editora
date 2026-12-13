package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.editora.config.Settings;
import com.editora.git.GitWorktrees;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The branch prefix of a new session's worktree (ADE vs Claude Code Desktop, G14; docs/ade-worktrees.md, "The branch
 * prefix"), against real repositories: worktrees made on a custom or empty prefix; and, with the prefix changed since,
 * a session still found by its record, not by a prefix: its branch deleted with its clean worktree, its snapshot
 * restored and its worktree made again, Hand Off refused on its branch, and the IDE's Chats column finding its
 * worktree. A snapshot or record naming the base is refused.
 */
class AdeSetupWorktreesTest {

    @TempDir
    Path dir;

    @Test
    void theSettingInForceIsAValidPrefixOrTheDefault() {
        Settings s = new Settings();
        assertEquals("agent/", AgentWorktrees.prefixOf(s));
        s.setAdeBranchPrefix("me/");
        assertEquals("me/", AgentWorktrees.prefixOf(s));
        s.setAdeBranchPrefix("");
        assertEquals("", AgentWorktrees.prefixOf(s), "none");
        s.setAdeBranchPrefix("a..b/"); // a hand-edited settings.json
        assertEquals("agent/", AgentWorktrees.prefixOf(s), "a bad one falls back");
    }

    @Test
    void theNameOfABranchIsAfterThePrefixInForceElseAfterAgentElseAfterTheLastSlash() {
        assertEquals("fix", AgentWorktrees.nameOf("me/fix", "me/"));
        assertEquals("fix", AgentWorktrees.nameOf("agent/fix", "me/"), "made before the prefix changed");
        assertEquals("fix", AgentWorktrees.nameOf("team/x/fix", "me/"));
        assertEquals("fix", AgentWorktrees.nameOf("fix", ""));
        assertEquals("fix", AgentWorktrees.nameOf("fix", "me/"));
        assertEquals("a/fix", AgentWorktrees.nameOf("me/a/fix", "me/"));
    }

    @Test
    void aPlaceTakesThePrefixButItsFolderOnlyTheName() {
        Path root = dir.resolve("repo");
        AgentWorktrees.Place mine = AgentWorktrees.place(root, "Fix the parser", "me/", p -> false);
        assertEquals("me/fix-the-parser", mine.branch());
        assertEquals(dir.resolve("repo-agent-fix-the-parser"), mine.folder());
        AgentWorktrees.Place none = AgentWorktrees.placeNamed(root, "login", "", p -> false);
        assertEquals("login", none.branch());
        assertEquals(dir.resolve("repo-agent-login"), none.folder());
    }

    @Test
    void aWorktreeIsMadeOnACustomOrEmptyPrefix() throws Exception {
        Path repo = repo();
        AdeWorktrees.Made mine = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "Fix the parser", null, null, "me/")
                .made();
        assertNotNull(mine);
        assertEquals("me/fix-the-parser", mine.branch());
        assertEquals(
                "me/fix-the-parser",
                git(mine.folder(), "branch", "--show-current").strip());
        AdeWorktrees.Made none = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "x", "bare", null, "")
                .made();
        assertNotNull(none);
        assertEquals("bare", none.branch());
        assertEquals("main", none.base());
    }

    @Test
    void aSessionsOwnBranchGoesWithItsCleanWorktreeWhateverItsPrefix() throws Exception {
        Path repo = repo();
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "x", "clean", null, "me/")
                .made();
        assertNotNull(made);
        AdeWorktrees.State state = AdeWorktrees.state(AdeWorktrees.SYSTEM, made.folder(), made.branch(), "main");
        AdeWorktrees.Removed removed =
                AdeWorktrees.remove(AdeWorktrees.SYSTEM, made.folder(), made.branch(), false, state);
        assertTrue(removed.ok(), removed.detail());
        assertTrue(removed.branchDeleted(), "not agent/…, and still the session's: deleted");
        assertEquals("", git(repo, "branch", "--list", "me/clean").strip());
    }

    @Test
    void aSnapshotIsRestoredAfterThePrefixChanged() throws Exception {
        Path repo = repo();
        SessionRecord record = session(repo, "snap", "me/");
        Path tree = Path.of(record.worktreeFolder());
        Files.writeString(tree.resolve("new.txt"), "new\n");
        AdeWorktrees.State state = AdeWorktrees.state(AdeWorktrees.SYSTEM, tree, record.branch(), record.baseBranch());
        AdeWorktreeFlow.Gone gone =
                AdeWorktreeFlow.removeNow(AdeWorktrees.SYSTEM, record, tree, record.branch(), state, (r, s) -> {});
        assertNull(gone.error(), gone.said());

        // The user changed the prefix since: the session's branch is found by its record.
        AdeWorktreeSnapshots.Restored back = AdeWorktreeSnapshots.restore(AdeWorktrees.SYSTEM, gone.record(), "you/");
        assertNull(back.problem(), back.detail());
        assertEquals("me/snap", back.branch());
        assertEquals(tree, back.folder());
        assertEquals("new\n", Files.readString(tree.resolve("new.txt")));
        assertEquals("me/snap", git(tree, "branch", "--show-current").strip());
    }

    @Test
    void aWorktreeIsMadeAgainFromItsRecordedBranchOnAnyPrefix() throws Exception {
        Path repo = repo();
        SessionRecord record = session(repo, "again", "me/");
        Path tree = Path.of(record.worktreeFolder());
        Files.writeString(tree.resolve("c.txt"), "c\n");
        git(tree, "add", "c.txt");
        git(tree, "commit", "-q", "-m", "own"); // a commit of its own: the branch stays when the worktree goes
        git(repo, "worktree", "remove", "--force", tree.toString());
        assertFalse(Files.exists(tree));

        AdeWorktreeSnapshots.Restored back = AdeWorktreeSnapshots.remake(AdeWorktrees.SYSTEM, record, "");
        assertNull(back.problem(), back.detail());
        assertEquals("me/again", back.branch());
        // Beside the repository as git names it, by its real path (macOS: /private/var for /var; Windows: the long name
        // for a short 8.3 one), as the worktree was made the first time: where it was, named after its first prefix.
        assertEquals(tree, back.folder(), "made again where it was");
        assertEquals(
                repo.toRealPath().resolveSibling("repo-agent-again"),
                back.folder(),
                "named after the prefix it was made with");
        assertEquals("c\n", Files.readString(back.folder().resolve("c.txt")));
    }

    @Test
    void aRecordNamingItsBaseIsNeverTakenForTheSessionsBranch() {
        SessionRecord r = SessionRecord.create("claude", dir.toString(), "t", 1L)
                .withWorktree(dir.resolve("t").toString(), "me/t", "main");
        assertTrue(AdeWorktreeSnapshots.sessionBranch("me/t", r));
        assertFalse(AdeWorktreeSnapshots.sessionBranch("main", r), "its base");
        assertFalse(AdeWorktreeSnapshots.sessionBranch("me/other", r), "another session's");
        assertFalse(AdeWorktreeSnapshots.sessionBranch("", r));
        SessionRecord onBase = SessionRecord.create("claude", dir.toString(), "t", 1L)
                .withWorktree(dir.resolve("t").toString(), "main", "main");
        assertFalse(AdeWorktreeSnapshots.sessionBranch("main", onBase));
        assertEquals(
                AdeWorktreeSnapshots.Problem.NO_BRANCH,
                AdeWorktreeSnapshots.remake(AdeWorktrees.SYSTEM, onBase, "me/").problem());
    }

    @Test
    void handOffIsRefusedOnASessionsRecordedBranchWhateverItsPrefix() throws Exception {
        Path repo = repo();
        git(repo, "checkout", "-q", "-b", "me/fix");
        AdeHandOff.ToWorktree plain = AdeHandOff.planToWorktree(AdeWorktrees.SYSTEM, repo, "t", "me/", b -> false);
        assertNull(plain.refusal(), "a branch no session names: moved");
        assertNotNull(plain.place());
        assertTrue(plain.place().branch().startsWith("me/"), plain.place().branch());

        AdeHandOff.ToWorktree refused =
                AdeHandOff.planToWorktree(AdeWorktrees.SYSTEM, repo, "t", "you/", Set.of("me/fix")::contains);
        assertEquals(tr("status.agent.moveAlready", "me/fix"), refused.refusal());
    }

    @Test
    void theIdesChatsColumnFindsASessionWorktreeOnAnyPrefix() {
        Path mine = dir.resolve("repo-agent-mine").toAbsolutePath().normalize();
        List<GitWorktrees.Worktree> trees = List.of(
                tree(dir.resolve("repo").toString(), "main", true),
                tree(dir.resolve("repo-agent-ide").toString(), "agent/ide", false),
                tree(mine.toString(), "me/mine", false),
                tree(dir.resolve("other").toString(), "feature", false));
        Map<Path, GitWorktrees.Worktree> before = AgentCoordinator.agentWorktrees(trees);
        assertEquals(1, before.size(), "agent/… only");
        Map<Path, GitWorktrees.Worktree> found = AgentCoordinator.agentWorktrees(trees, Set.of(mine));
        assertEquals(2, found.size());
        assertEquals("me/mine", found.get(mine).branch());
    }

    @Test
    void aSessionThatNeverHadAFirstPromptSaysNothingOfWhatTheProjectChose() {
        Path project = dir.resolve("p");
        SessionRecord chose = SessionRecord.create("claude", project.toString(), "t", 1L)
                .withWorktree(project.resolve("w").toString(), "me/t", "develop")
                .withBaseTyped(true);
        SessionRecord blank = SessionRecord.create("claude", project.toString(), "", 5L);
        assertTrue(AdeWorktreeChoice.neverPrompted(blank));
        assertFalse(AdeWorktreeChoice.neverPrompted(chose));
        assertFalse(AdeWorktreeChoice.neverPrompted(blank.withAcpSessionId("s")));
        AdeWorktreeChoice.Remembered r = AdeWorktreeChoice.remembered(List.of(chose, blank), project);
        assertTrue(r.worktree());
        assertEquals("develop", r.base(), "the newer blank session does not count");
        assertEquals("agent/", r.prefix());
        assertEquals("me/", r.withPrefix("me/").prefix());
    }

    private static GitWorktrees.Worktree tree(String path, String branch, boolean main) {
        return new GitWorktrees.Worktree(path, "abc", branch, main, false, false, false, false);
    }

    private SessionRecord session(Path repo, String name, String prefix) {
        AdeWorktrees.Made made = AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, name, name, null, prefix)
                .made();
        assertNotNull(made);
        return SessionRecord.create("claude", repo.toString(), name, 1L)
                .withWorktree(made.folder().toString(), made.branch(), made.base());
    }

    /**
     * A repository under the temp folder reached through a link, as macOS names its own (/var is /private/var) and
     * Windows by a short 8.3 name: git answers with the real path, the test spells the other.
     */
    private Path repo() throws Exception {
        Path real = Files.createDirectories(dir.resolve("real"));
        Path base;
        try {
            base = Files.createSymbolicLink(dir.resolve("via"), real);
        } catch (UnsupportedOperationException | java.io.IOException | SecurityException noLinks) {
            base = real; // Windows without the right to make links
        }
        Path repo = Files.createDirectories(base.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "a\n");
        git(repo, "add", "a.txt");
        git(repo, "commit", "-q", "-m", "first");
        return repo;
    }

    private static String git(Path at, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(at.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
