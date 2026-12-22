package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Files put back to a point of an objective's timeline (C10), in real repositories. */
class AdeTimelineTreesTest {

    @TempDir
    Path dir;

    private Path repo;
    private AdeTimelineTrees trees;

    @BeforeEach
    void setUp() throws Exception {
        repo = Files.createDirectories(dir.resolve("repo")).toRealPath();
        git("init", "-q", "-b", "main");
        git("config", "core.autocrlf", "false");
        git("config", "user.email", "editora-test@example.invalid");
        git("config", "user.name", "Editora Test");
        git("config", "commit.gpgsign", "false");
        write("a.txt", "a\n");
        write("sub/b.txt", "b\n");
        write(".gitignore", "*.log\n");
        git("add", "-A");
        git("commit", "-q", "-m", "first");
        trees = new AdeTimelineTrees(AdeWorktrees.SYSTEM);
    }

    private void write(String name, String text) throws IOException {
        Path f = repo.resolve(name);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text, StandardCharsets.UTF_8);
    }

    private String read(String name) throws IOException {
        return Files.readString(repo.resolve(name), StandardCharsets.UTF_8);
    }

    private String git(String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process p = new ProcessBuilder(command)
                .directory(repo.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, p.waitFor(), out);
        return out.strip();
    }

    @Test
    void theFilesGoBackAndThoseThereBeforeAreKeptAndComeBack() throws Exception {
        String then = trees.now(repo);
        write("a.txt", "agent\n");
        write("new dir/néw.txt", "new\n");
        Files.delete(repo.resolve("sub/b.txt"));
        write("run.log", "ignored\n");
        write("staged.txt", "yours, staged\n");
        git("add", "staged.txt");
        String index = git("ls-files", "-s");
        String head = git("rev-parse", "HEAD");

        assertEquals(
                List.of("a.txt", "new dir/néw.txt", "staged.txt", "sub/b.txt"),
                trees.changes(repo, then),
                "named before anything is written");
        assertEquals("agent\n", read("a.txt"));

        AdeTimelineTrees.Outcome out = trees.restore(repo, then, "o-1");
        assertNull(out.failure());
        assertEquals(4, out.files());
        assertEquals("a\n", read("a.txt"));
        assertEquals("b\n", read("sub/b.txt"));
        assertFalse(Files.exists(repo.resolve("new dir")), "a file made since goes, its empty folder too");
        assertFalse(Files.exists(repo.resolve("staged.txt")));
        assertEquals("ignored\n", read("run.log"));
        assertEquals(index, git("ls-files", "-s"), "the repository's own index is left");
        assertEquals(head, git("rev-parse", "HEAD"));
        assertEquals("", git("stash", "list"));

        git("gc", "--prune=now", "--quiet");
        AdeTimelineTrees.Outcome back = trees.restore(repo, out.before(), "o-1");
        assertNull(back.failure());
        assertEquals("agent\n", read("a.txt"));
        assertEquals("new\n", read("new dir/néw.txt"));
        assertEquals("yours, staged\n", read("staged.txt"));
        assertFalse(Files.exists(repo.resolve("sub/b.txt")));
    }

    @Test
    void aFolderBelowTheTopIsTheOnlyOneWritten() throws Exception {
        String then = trees.now(repo);
        write("a.txt", "someone else\n");
        write("sub/b.txt", "agent\n");
        write("sub/c.txt", "agent\n");
        Path sub = repo.resolve("sub");
        assertEquals(List.of("sub/b.txt", "sub/c.txt"), trees.changes(sub, then));
        AdeTimelineTrees.Outcome out = trees.restore(sub, then, "o-1");
        assertEquals(2, out.files());
        assertEquals("someone else\n", read("a.txt"));
        assertEquals("b\n", read("sub/b.txt"));
        assertFalse(Files.exists(sub.resolve("c.txt")));
    }

    @Test
    void aRepositoryWithNoCommitYetWorksToo() throws Exception {
        repo = Files.createDirectories(dir.resolve("unborn")).toRealPath();
        git("init", "-q", "-b", "main");
        git("config", "core.autocrlf", "false"); // Git for Windows' default would restore CRLF
        write("a.txt", "one\n");
        String then = trees.now(repo);
        write("a.txt", "two\n");
        assertNull(trees.restore(repo, then, "o-1").failure());
        assertEquals("one\n", read("a.txt"));
    }

    @Test
    void filesNoLongerKeptChangeNothing() throws Exception {
        write("a.txt", "agent\n");
        String gone = "0123456789012345678901234567890123456789";
        assertEquals(AdeTimelineTrees.GONE, trees.restore(repo, gone, "o-1").failure());
        assertEquals(
                AdeTimelineTrees.GONE,
                trees.restore(repo, "--help", "o-1").failure(),
                "no option is taken from a store");
        assertThrows(IOException.class, () -> trees.changes(repo, gone));
        assertEquals("agent\n", read("a.txt"));
    }

    @Test
    void aFileWrittenWhileItIsPutBackStopsItBeforeAnythingIsWritten() throws Exception {
        String then = trees.now(repo);
        write("a.txt", "agent\n");
        write("sub/b.txt", "agent\n");
        AdeTimelineTrees racing = new AdeTimelineTrees((folder, slow, env, args) -> {
            if (List.of(args).contains("-u")) {
                try {
                    write("sub/b.txt", "typed just now, longer\n");
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }
            return AdeWorktrees.SYSTEM.run(folder, slow, env, args);
        });
        assertNotNull(racing.restore(repo, then, "o-1").failure());
        assertEquals("agent\n", read("a.txt"));
        assertEquals("typed just now, longer\n", read("sub/b.txt"));
    }

    @Test
    void theKeptFilesOfRestoresNoLongerListedAreForgotten() throws Exception {
        String then = trees.now(repo);
        write("a.txt", "one\n");
        String first = trees.restore(repo, then, "o-1").before();
        write("a.txt", "two\n");
        String second = trees.restore(repo, then, "o-1").before();
        String other = trees.restore(repo, second, "o-12").before();
        trees.keepOnly(repo, "o-1", List.of(second));
        String refs = git("for-each-ref", "--format=%(refname)", "refs/editora");
        assertFalse(refs.contains(first), refs);
        assertTrue(refs.contains(second) && refs.contains(AdeTimelineTrees.refs("o-12") + other), refs);
    }
}
