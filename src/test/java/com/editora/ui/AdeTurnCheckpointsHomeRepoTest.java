package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Turn checkpoints keep out of a home folder kept in Git (a dotfiles repository), as OpenCode 2.6.0 does for its own
 * snapshots: before, every chat in a folder of the home folder with no repository of its own ran {@code git add -A}
 * over the whole home folder at each turn's start and end, hashing caches, downloads and Editora's own data into it.
 * The home folder is the JVM's {@code user.home}, pointed at a temp folder for each test.
 */
class AdeTurnCheckpointsHomeRepoTest {

    @TempDir
    Path dir;

    private Path home;
    private String realHome = "";

    @BeforeEach
    void pointHomeHere() throws Exception {
        home = Files.createDirectories(dir.resolve("home")).toRealPath();
        realHome = System.getProperty("user.home", "");
        System.setProperty("user.home", home.toString());
    }

    @AfterEach
    void restoreHome() {
        System.setProperty("user.home", realHome);
    }

    @Test
    void aChatInAFolderOfAHomeKeptInGitTakesNoSnapshot() throws Exception {
        init(home);
        Files.writeString(home.resolve(".bashrc"), "export A=1\n");
        git(home, "add", ".bashrc");
        git(home, "commit", "-q", "-m", "dotfiles");
        Path notes = Files.createDirectories(home.resolve("notes")); // no repository of its own
        Files.writeString(notes.resolve("todo.md"), "- one\n");
        Files.writeString(Files.createDirectories(home.resolve(".cache")).resolve("big.bin"), "cache\n");
        String objectsBefore = git(home, "count-objects");

        AdeTurnCheckpoints checkpoints = new AdeTurnCheckpoints(AdeWorktrees.SYSTEM, notes, "chat-1");

        assertNull(checkpoints.snapshot(1, false), "no snapshot of the whole home folder");
        assertTrue(checkpoints.changes("HEAD^{tree}", null).isEmpty(), "nor one to compare with");
        assertEquals("", git(home, "for-each-ref", AdeTurnCheckpoints.PREFIX).strip(), "no turn ref");
        assertEquals(objectsBefore, git(home, "count-objects"), "nothing hashed into the repository");
    }

    @Test
    void aChatInAProjectOfItsOwnStillTakesSnapshots() throws Exception {
        Path project = Files.createDirectories(home.resolve("src/app"));
        init(project);
        Files.writeString(project.resolve("A.txt"), "a\n");

        AdeTurnCheckpoints checkpoints = new AdeTurnCheckpoints(AdeWorktrees.SYSTEM, project, "chat-2");

        assertNotNull(checkpoints.snapshot(1, false));
        assertFalse(git(project, "for-each-ref", AdeTurnCheckpoints.PREFIX).isBlank(), "the turn's ref");
    }

    private static void init(Path repo) throws Exception {
        git(repo, "init", "-q");
        git(repo, "config", "user.email", "t@example.com");
        git(repo, "config", "user.name", "T");
        git(repo, "config", "commit.gpgsign", "false");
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
