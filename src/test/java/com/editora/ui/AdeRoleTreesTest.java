package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A role's worktree and its lead's folder brought together (C8, {@link AdeRoleTrees}), on real repositories: the role
 * starts from the lead's uncommitted files; a merge lands uncommitted, leaving what is staged, the branch and the
 * commits alone; a conflict writes nothing; a file changed meanwhile is never overwritten.
 */
class AdeRoleTreesTest {

    private static final AdeWorktrees.Git GIT = AdeWorktrees.SYSTEM;
    private static final String REF = AdeRoleTrees.ref("o-1", "run-1");

    @TempDir
    Path dir;

    private final AdeRoleTrees trees = new AdeRoleTrees(GIT);
    private Path lead;
    private Path role;

    @BeforeEach
    void setUp() throws Exception {
        lead = Files.createDirectories(dir.resolve("repo"));
        git(lead, "init", "-q", "-b", "main");
        git(lead, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        git(lead, "config", "user.email", "editora-test@example.invalid");
        git(lead, "config", "user.name", "Editora Test");
        git(lead, "config", "commit.gpgsign", "false");
        write(lead, "a.txt", "one\ntwo\nthree\nfour\nfive\nsix\nseven\n");
        write(lead, "gone.txt", "old\n");
        write(lead, ".gitignore", "build/\n");
        git(lead, "add", ".");
        git(lead, "commit", "-q", "-m", "first");
        AdeWorktrees.Made made =
                AdeWorktrees.create(GIT, lead, "tester", "tester", null).made();
        assertNotNull(made);
        role = made.folder();
    }

    private static String git(Path at, String... args) throws Exception {
        return AdeWaysBackTest.git(at, args);
    }

    private static void write(Path at, String file, String text) throws Exception {
        Path f = at.resolve(file);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text, StandardCharsets.UTF_8);
    }

    private static String read(Path at, String file) throws Exception {
        return Files.readString(at.resolve(file), StandardCharsets.UTF_8);
    }

    private static void ok(AdeRoleTrees.Outcome out) {
        assertNull(out.failure(), out.failure());
        assertEquals(List.of(), out.conflicts());
        assertTrue(out.done());
    }

    @Test
    void aRoleStartsFromTheLeadsUncommittedFilesAndAMergeLandsUncommitted() throws Exception {
        write(lead, "a.txt", "ONE\ntwo\nthree\nfour\nfive\nsix\nseven\n");
        write(lead, "new.txt", "untracked\n");
        write(lead, "build/out.txt", "ignored\n");
        Files.delete(lead.resolve("gone.txt"));
        AdeRoleTrees.Outcome begun = trees.begin(lead, role, REF);
        ok(begun);
        assertEquals("ONE\ntwo\nthree\nfour\nfive\nsix\nseven\n", read(role, "a.txt"));
        assertEquals("untracked\n", read(role, "new.txt"));
        assertFalse(Files.exists(role.resolve("gone.txt")));
        assertFalse(Files.exists(role.resolve("build")), "ignored files stay where they are");

        // Both go on: the lead stages a change and leaves another unstaged; the role adds, edits, deletes, commits.
        write(lead, "staged.txt", "staged\n");
        git(lead, "add", "staged.txt");
        String index = git(lead, "diff", "--cached", "--name-status");
        String head = git(lead, "rev-parse", "HEAD");
        write(role, "ATest.java", "test\n");
        write(role, "a.txt", "ONE\ntwo\nthree\nfour\nfive\nsix\nSEVEN\n");
        Files.delete(role.resolve("new.txt")); // untracked in both: the merge takes it away in the lead's too
        git(role, "add", "ATest.java");
        git(role, "commit", "-q", "-m", "a test");
        write(lead, "b.txt", "the lead's\n");

        AdeRoleTrees.Outcome merged = trees.merge(lead, role, begun.base(), REF);
        ok(merged);
        assertEquals(3, merged.files(), "ATest.java, a.txt and new.txt");
        assertEquals("ONE\ntwo\nthree\nfour\nfive\nsix\nSEVEN\n", read(lead, "a.txt"));
        assertEquals("test\n", read(lead, "ATest.java"));
        assertFalse(Files.exists(lead.resolve("new.txt")));
        assertEquals("ignored\n", read(lead, "build/out.txt"));
        assertEquals("the lead's\n", read(role, "b.txt"), "the role has the lead's files too");
        assertEquals(index, git(lead, "diff", "--cached", "--name-status"), "what was staged stays staged, no more");
        assertEquals(head, git(lead, "rev-parse", "HEAD"), "no commit made");
        assertEquals("main", git(lead, "symbolic-ref", "--short", "HEAD").strip());
        assertEquals(merged.base(), git(lead, "rev-parse", REF).strip(), "kept from Git's collection");

        // The next merge takes only what came after.
        write(role, "ATest.java", "test\nmore\n");
        AdeRoleTrees.Outcome again = trees.merge(lead, role, merged.base(), REF);
        ok(again);
        assertEquals(1, again.files());
        assertEquals("test\nmore\n", read(lead, "ATest.java"));
    }

    @Test
    void aConflictWritesNothingAndTheRoleResolvesItInItsOwnWorktree() throws Exception {
        AdeRoleTrees.Outcome begun = trees.begin(lead, role, REF);
        ok(begun);
        write(lead, "a.txt", "lead\ntwo\nthree\nfour\nfive\nsix\nseven\n");
        write(lead, "b.txt", "b\n");
        write(role, "a.txt", "role\ntwo\nthree\nfour\nfive\nsix\nseven\n");
        write(role, "ATest.java", "test\n");

        AdeRoleTrees.Outcome merged = trees.merge(lead, role, begun.base(), REF);
        assertFalse(merged.done());
        assertEquals(List.of("a.txt"), merged.conflicts());
        assertTrue(read(lead, "a.txt").startsWith("lead\n"));
        assertFalse(Files.exists(lead.resolve("ATest.java")), "nothing merged");
        assertFalse(Files.exists(role.resolve("b.txt")));
        assertFalse(trees.update(lead, role, begun.base(), REF, false).done(), "an update neither");
        assertTrue(read(role, "a.txt").startsWith("role\n"));

        AdeRoleTrees.Outcome marked = trees.update(lead, role, begun.base(), REF, true);
        assertTrue(marked.done());
        assertEquals(List.of("a.txt"), marked.conflicts());
        String both = read(role, "a.txt");
        assertTrue(both.contains("<<<<<<<") && both.contains("role\n") && both.contains("lead\n"), both);
        assertTrue(both.indexOf("role\n") < both.indexOf("lead\n"), "the role's side first, as it is told: " + both);
        assertEquals("b\n", read(role, "b.txt"), "the lead's other files came in");
        assertTrue(read(lead, "a.txt").startsWith("lead\n"), "the lead's folder is left alone");

        write(role, "a.txt", "both\ntwo\nthree\nfour\nfive\nsix\nseven\n");
        ok(trees.merge(lead, role, marked.base(), REF));
        assertTrue(read(lead, "a.txt").startsWith("both\n"), "resolved: it merges");
        assertEquals("test\n", read(lead, "ATest.java"));
    }

    /** Runs {@code then} once, right before Git writes files with {@code read-tree -m -u} for the {@code nth} time. */
    private static AdeWorktrees.Git before(int nth, Then then) {
        int[] seen = {0};
        return new AdeWorktrees.Git() {
            @Override
            public com.editora.process.ProcessRunner.Result run(
                    Path folder, boolean write, java.util.Map<String, String> env, String... args) {
                if (List.of(args).contains("-u") && ++seen[0] == nth) {
                    try {
                        then.run();
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                }
                return GIT.run(folder, write, env, args);
            }
        };
    }

    private interface Then {
        void run() throws Exception;
    }

    @Test
    void aFileTheLeadChangesMeanwhileIsNeverOverwritten() throws Exception {
        AdeRoleTrees.Outcome begun = trees.begin(lead, role, REF);
        ok(begun);
        write(role, "a.txt", "role\n");
        write(role, "ATest.java", "test\n");
        AdeRoleTrees racing =
                new AdeRoleTrees(before(1, () -> write(lead, "a.txt", "typed just now, and longer than it was\n")));
        AdeRoleTrees.Outcome out = racing.merge(lead, role, begun.base(), REF);
        assertNotNull(out.failure());
        assertFalse(out.done());
        assertEquals("typed just now, and longer than it was\n", read(lead, "a.txt"));
        assertFalse(Files.exists(lead.resolve("ATest.java")), "none of it written");
        assertEquals("role\n", read(role, "a.txt"));
    }

    @Test
    void aRoleThatChangesMeanwhileKeepsItsFilesAndTheNextMergeTakesThem() throws Exception {
        AdeRoleTrees.Outcome begun = trees.begin(lead, role, REF);
        ok(begun);
        write(lead, "b.txt", "b\n");
        write(lead, "a.txt", "LEAD\ntwo\nthree\nfour\nfive\nsix\nseven\n");
        write(role, "ATest.java", "test\n");
        String now = "one\ntwo\nthree\nfour\nfive\nsix\nthe role, just now\n";
        AdeRoleTrees racing = new AdeRoleTrees(before(2, () -> write(role, "a.txt", now)));
        AdeRoleTrees.Outcome out = racing.merge(lead, role, begun.base(), REF);
        ok(out);
        assertEquals("test\n", read(lead, "ATest.java"), "merged");
        assertEquals(now, read(role, "a.txt"), "its edit stays");
        assertFalse(Files.exists(role.resolve("b.txt")));

        ok(trees.merge(lead, role, out.base(), REF));
        assertEquals(
                "LEAD\ntwo\nthree\nfour\nfive\nsix\nthe role, just now\n",
                read(lead, "a.txt"),
                "the lead's change was not undone by a role that had not seen it");
        assertEquals("b\n", read(lead, "b.txt"));
        assertEquals("b\n", read(role, "b.txt"), "and the role has it all now");
    }

    @Test
    void aRolesFirstFilesAreKeptUnderItsRunsNameAlone() throws Exception {
        String first = AdeRoleTrees.ref("o-1", "tester-1");
        AdeRoleTrees.Outcome begun = trees.begin(lead, role, first);
        ok(begun);
        trees.rename(role, first, REF, begun.base());
        assertEquals(
                REF + " " + begun.base(),
                git(lead, "for-each-ref", "--format=%(refname) %(objectname)", "refs/editora/objectives")
                        .strip());
    }

    @Test
    void aFolderInNoRepositorySaysSo() throws Exception {
        Path plain = Files.createDirectories(dir.resolve("plain"));
        AdeRoleTrees.Outcome out = trees.begin(plain, role, REF);
        assertFalse(out.done());
        assertNotNull(out.failure());
    }
}
