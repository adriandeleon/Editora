package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Turn checkpoints (docs/ade-harness-wants.md, H4) on a real repository: a file the change sets never saw (written as
 * an agent's shell writes it) is rewound from the checkpoint, a file made in the turn is removed, an ignored file is
 * left alone, the Diff pane's turn scope lists both, the repository's own index is unchanged, and the refs and the
 * chat's index go with the chat.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeTurnCheckpointTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private Path repo() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo")).toRealPath();
        git(repo, "init", "-q");
        git(repo, "config", "user.email", "t@example.com");
        git(repo, "config", "user.name", "T");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("A.txt"), "a0\n");
        Files.writeString(repo.resolve("gone.txt"), "g0\n");
        Files.writeString(repo.resolve(".gitignore"), "*.log\n");
        git(repo, "add", "-A");
        git(repo, "commit", "-q", "-m", "init");
        return repo;
    }

    @Test
    void aShellEditIsRewoundANewFileRemovedAndAnIgnoredFileLeft() throws Exception {
        Path repo = repo();
        Path index = repo.resolve(".git/index");
        byte[] theirs = Files.readAllBytes(index);
        DiskChat chat = new DiskChat(new AdeTurnCheckpoints(AdeWorktrees.SYSTEM, repo, "chat.1/x"));

        chat.turn(
                () -> { // what a shell does: the change sets see none of it
                    Files.writeString(repo.resolve("A.txt"), "a1\n");
                    Files.writeString(repo.resolve("N.txt"), "new\n");
                    Files.delete(repo.resolve("gone.txt"));
                    Files.writeString(repo.resolve("build.log"), "log\n");
                });

        // The Diff pane's turn scope: the files the turn changed, each against its text at the turn's start.
        Map<Path, @Nullable String> scope = AdeDiffPane.checkpointed(chat.checkpoints, 1, Map.of());
        assertEquals("a0\n", scope.get(repo.resolve("A.txt")));
        assertTrue(scope.containsKey(repo.resolve("N.txt")));
        assertNull(scope.get(repo.resolve("N.txt")), "made in the turn");
        assertEquals("g0\n", scope.get(repo.resolve("gone.txt")));
        assertFalse(scope.containsKey(repo.resolve("build.log")), "ignored files are not covered");

        FxTestSupport.runOnFx(() -> AdeRewind.rewind(chat, 1));

        assertEquals(1, chat.asked.size(), "asked first");
        String message = chat.asked.get(0).message();
        assertTrue(message.contains("A.txt — " + tr("ade.rewind.step.checkpoint", 1)), message);
        assertTrue(message.contains("N.txt — " + tr("ade.rewind.step.checkpointNew", 1)), message);
        assertEquals("a0\n", Files.readString(repo.resolve("A.txt")));
        assertFalse(Files.exists(repo.resolve("N.txt")), "a file made in the turn is removed");
        assertEquals("g0\n", Files.readString(repo.resolve("gone.txt")), "a file deleted in the turn comes back");
        assertEquals("log\n", Files.readString(repo.resolve("build.log")), "an ignored file is left alone");
        assertArrayEquals(theirs, Files.readAllBytes(index), "the repository's index is untouched");
        assertEquals("", git(repo, "status", "--porcelain"), "the working tree is as it was");
        assertEquals("", git(repo, "stash", "list"), "no stash");

        assertFalse(git(repo, "for-each-ref", AdeTurnCheckpoints.PREFIX).isBlank(), "the turn's refs");
        Path own = repo.resolve(".git/editora-turns/" + AdeTurnCheckpoints.safe("chat.1/x") + ".index");
        assertTrue(Files.exists(own), "the chat's own index");
        chat.checkpoints.removeAll();
        assertEquals("", git(repo, "for-each-ref", AdeTurnCheckpoints.PREFIX), "the refs go with the chat");
        assertFalse(Files.exists(own), "and its index");
    }

    @Test
    void aFileTheChangeSetsKnowIsLeftToThemAndAFolderOutsideAnyRepositoryKeepsNothing() throws Exception {
        Path repo = repo();
        DiskChat chat = new DiskChat(new AdeTurnCheckpoints(AdeWorktrees.SYSTEM, repo, "c2"));
        Path a = repo.resolve("A.txt");
        chat.turn(() -> {
            chat.changes.beforeAgentWrite(a, Files.readString(a), false); // written through Editora: the change set
            Files.writeString(a, "a1\n");
        });
        Map<Path, @Nullable String> scope = AdeDiffPane.checkpointed(chat.checkpoints, 1, Map.of(a, "a0\n"));
        assertEquals(Map.of(a, "a0\n"), scope, "the change set's own entry is kept, not doubled");

        Path plain = Files.createDirectories(dir.resolve("plain"));
        AdeTurnCheckpoints none = new AdeTurnCheckpoints(AdeWorktrees.SYSTEM, plain, "c3");
        assertNull(none.snapshot(1, false), "no repository: nothing kept");
        assertNull(none.tree(1, false));
        none.removeAll();
    }

    /** Fork from here (H10): a fork's worktree gets the files a turn's end left, its index at its own commit. */
    @Test
    void aTurnsCheckpointIsRestoredIntoAnotherWorktreeAsUncommittedChanges() throws Exception {
        Path repo = repo();
        DiskChat chat = new DiskChat(new AdeTurnCheckpoints(AdeWorktrees.SYSTEM, repo, "c4"));
        chat.turn(() -> {
            Files.writeString(repo.resolve("A.txt"), "a1\n");
            Files.writeString(repo.resolve("N.txt"), "new\n");
            Files.delete(repo.resolve("gone.txt"));
        });
        Files.writeString(repo.resolve("A.txt"), "a2\n"); // after the turn: not the fork's
        Path fork = dir.resolve("fork");
        git(repo, "worktree", "add", "-q", "-b", "fork", fork.toString());
        Files.writeString(fork.resolve("own.log"), "ignored\n");

        String tree = chat.checkpoints.tree(1, true);
        assertNotNull(tree);
        assertNull(AdeTurnCheckpoints.restoreInto(AdeWorktrees.SYSTEM, fork, tree));

        assertEquals("a1\n", Files.readString(fork.resolve("A.txt")), "as the turn left it");
        assertEquals("new\n", Files.readString(fork.resolve("N.txt")));
        assertFalse(Files.exists(fork.resolve("gone.txt")), "deleted in the turn");
        assertEquals("ignored\n", Files.readString(fork.resolve("own.log")), "an ignored file is left");
        String status = git(fork, "status", "--porcelain");
        assertTrue(status.contains(" M A.txt"), "unstaged, against the fork's commit: " + status);
        assertTrue(status.contains(" D gone.txt"), status);
        assertTrue(status.contains("?? N.txt"), status);
        assertNotNull(
                AdeTurnCheckpoints.restoreInto(AdeWorktrees.SYSTEM, fork, "0000000000000000000000000000000000000000"),
                "an unknown tree is refused with git's reason");
    }

    /**
     * Before: Git names its top folder by the real path, so for a folder reached through a link (any temporary folder
     * on macOS: {@code /var} is {@code /private/var}) no file a turn changed was under the folder, and the turn
     * changed nothing: no objective kept it for review. Now the files are under the folder as it is spelled.
     */
    @Test
    void aFolderReachedThroughALinkHasItsChangesUnderItsOwnName() throws Exception {
        Path repo = repo();
        Path link = dir.resolve("link");
        try {
            Files.createSymbolicLink(link, repo);
        } catch (java.io.IOException | UnsupportedOperationException e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "no symbolic links here: " + e);
        }
        String from = git(repo, "rev-parse", "HEAD^{tree}").strip();
        Files.writeString(repo.resolve("A.txt"), "a1\n");
        git(repo, "add", "-A");
        String to = git(repo, "write-tree").strip();
        AdeTurnCheckpoints checkpoints = new AdeTurnCheckpoints(AdeWorktrees.SYSTEM, link, "c6");
        assertEquals(
                List.of(new AdeTurnCheckpoints.Change(link.resolve("A.txt"), AdeTurnCheckpoints.Kind.MODIFIED)),
                checkpoints.changes(from, to));
        assertEquals(link, AdeWorktrees.topAsFolderSpells(link, repo), "the top in the folder's spelling");
        assertEquals(
                link, AdeWorktrees.topAsFolderSpells(link.resolve("sub"), repo), "a folder below it, not there yet");
        assertEquals(repo, AdeWorktrees.topAsFolderSpells(repo, repo), "already spelled so");
    }

    @Test
    void refNamesAreSafeAndTheDiffIsParsedUnderTheFolder() {
        assertEquals("refs/editora/turns/a_b_c/3-end", AdeTurnCheckpoints.ref("a.b/c", 3, true));
        Path top = Path.of("/r").toAbsolutePath();
        List<AdeTurnCheckpoints.Change> changes =
                AdeTurnCheckpoints.parse(top, top.resolve("sub"), "M\0sub/x.txt\0A\0other/y.txt\0D\0sub/z.txt\0");
        assertEquals(
                List.of(
                        new AdeTurnCheckpoints.Change(top.resolve("sub/x.txt"), AdeTurnCheckpoints.Kind.MODIFIED),
                        new AdeTurnCheckpoints.Change(top.resolve("sub/z.txt"), AdeTurnCheckpoints.Kind.DELETED)),
                changes,
                "a file outside the chat's folder is not the chat's");
    }

    /** What a turn does in the test: writes files on disk. */
    interface Writes {
        void run() throws Exception;
    }

    /** A chat whose files are on disk, with the real change sets, book, model and checkpoints. */
    static final class DiskChat implements AdeRewind.Host {
        final AtomicLong clock = new AtomicLong(1_000);
        final TranscriptModel model = new TranscriptModel();
        final AgentChangeSets changes = new AgentChangeSets(clock::get);
        final AgentRewindBook book = new AgentRewindBook(clock::get);
        final AdeTurnCheckpoints checkpoints;
        final List<Confirm.Question> asked = new ArrayList<>();
        final List<String> said = new ArrayList<>();

        DiskChat(AdeTurnCheckpoints checkpoints) {
            this.checkpoints = checkpoints;
        }

        /** One turn, as AgentSession runs it: the checkpoint at its start, the writes, the checkpoint at its end. */
        void turn(Writes writes) throws Exception {
            model.add(new TranscriptEvent.UserPrompt("Do it", null, false));
            clock.addAndGet(10);
            book.begin(model.turn(), changes.beginTurn("Agent"));
            assertNotNull(checkpoints.snapshotLater(model.turn(), false).get());
            writes.run();
            clock.addAndGet(10);
            AgentChangeSets.Turn done = changes.endTurn();
            AgentRewindBook.Mark mark = book.end(done == null ? Map.of() : done.before());
            if (mark != null && done != null) {
                Map<Path, Long> after = new java.util.HashMap<>();
                for (Path f : done.before().keySet()) {
                    after.put(f, AgentRewindBook.hash(Files.readString(f)));
                }
                mark.after.complete(after);
            }
            assertNotNull(checkpoints.snapshotLater(model.turn(), true).get());
            model.add(new TranscriptEvent.AgentText("done"));
        }

        @Override
        public TranscriptModel transcript() {
            return model;
        }

        @Override
        public AgentChangeSets changes() {
            return changes;
        }

        @Override
        public AgentRewindBook book() {
            return book;
        }

        @Override
        public @Nullable AdeTurnCheckpoints checkpoints() {
            return checkpoints;
        }

        @Override
        public @Nullable String textNow(Path file) throws Exception {
            return Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
        }

        @Override
        public CompletableFuture<@Nullable String> putBack(Path file, String expected, String text) {
            try {
                String now = textNow(file);
                if (!(now == null ? "" : now).equals(expected)) {
                    return CompletableFuture.completedFuture(file.getFileName() + " changed since");
                }
                Files.writeString(file, text);
                return CompletableFuture.completedFuture(null);
            } catch (Exception e) {
                return CompletableFuture.completedFuture(e.toString());
            }
        }

        @Override
        public CompletableFuture<@Nullable String> remove(Path file, String expected) {
            try {
                if (!expected.equals(textNow(file))) {
                    return CompletableFuture.completedFuture(file.getFileName() + " changed since");
                }
                Files.delete(file);
                return CompletableFuture.completedFuture(null);
            } catch (Exception e) {
                return CompletableFuture.completedFuture(e.toString());
            }
        }

        @Override
        public AdeRewind.History history() {
            return AdeRewind.History.NONE;
        }

        @Override
        public boolean confirm(Confirm.Question question) {
            asked.add(question);
            return true;
        }

        @Override
        public void say(String text) {
            said.add(text);
        }

        @Override
        public void rewound(@Nullable String prompt, @Nullable String agentNote) {}
    }

    private static String git(Path dir, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
