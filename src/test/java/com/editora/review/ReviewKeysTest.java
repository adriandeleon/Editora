package com.editora.review;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** {@link ReviewKeys}: a repository and its files as {@code reviews.json} names them. */
class ReviewKeysTest {

    @TempDir
    Path dir;

    @Test
    void aFileIsNamedRelativeToItsRepositoryWithForwardSlashes() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        Path file = Files.createDirectories(repo.resolve("src/main")).resolve("A.java");
        Files.writeString(file, "x");
        assertEquals("src/main/A.java", ReviewKeys.relativePath(repo, file));
        assertNull(ReviewKeys.relativePath(repo, dir.resolve("elsewhere.txt")), "outside the repository");
        assertNull(ReviewKeys.relativePath(repo, repo), "the root is not a file in it");
        assertEquals(file, ReviewKeys.resolve(repo, "src/main/A.java"));
        assertEquals(ReviewKeys.repoKey(repo), ReviewKeys.repoKey(repo.resolve("src/..")), "one key per repository");
    }
    /**
     * MCP review 2026-11-29, finding 21: a thread's path is data in {@code reviews.json} (a clone's, or one an agent
     * wrote), so one that leaves the repository names no file: not an absolute path, not {@code ..} out of it, and
     * (for a reader of the file) not a link that leads out of it.
     */
    @Test
    void aPathThatLeavesTheRepositoryNamesNoFile() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        Files.writeString(Files.createDirectories(repo.resolve("src")).resolve("A.java"), "x");
        Files.writeString(dir.resolve("outside.txt"), "secret");
        assertEquals(repo.resolve("src/A.java"), ReviewKeys.resolve(repo, "src/A.java"));
        assertEquals(repo.resolve("A.java"), ReviewKeys.resolve(repo, "src/../A.java"), "inside after all");
        for (String out : new String[] {
            "../outside.txt",
            "src/../../outside.txt",
            "/dev/zero",
            dir.resolve("outside.txt").toString(),
            "",
            "."
        }) {
            assertNull(ReviewKeys.resolve(repo, out), out);
            assertNull(ReviewKeys.resolveWithin(repo, out), out);
        }
        assertEquals(repo.resolve("src/A.java"), ReviewKeys.resolveWithin(repo, "src/A.java"));
        Path link = repo.resolve("link.txt");
        try {
            Files.createSymbolicLink(link, dir.resolve("outside.txt"));
        } catch (java.io.IOException | UnsupportedOperationException noLinks) {
            org.junit.jupiter.api.Assumptions.abort("symbolic links cannot be created here");
        }
        assertEquals(link, ReviewKeys.resolve(repo, "link.txt"), "by its spelling it is inside");
        assertNull(ReviewKeys.resolveWithin(repo, "link.txt"), "but it leads out");
    }

    /** Review 2026-11-29: the path of a file that is gone (renamed away), from the canonical keys. */
    @Test
    void aRelativeKeyIsThePathUnderTheRepositoryOrNone() {
        assertEquals("src/A.java", ReviewKeys.relativeKey("/r", "/r/src/A.java", "/"));
        assertEquals("src/A.java", ReviewKeys.relativeKey("C:\\r", "C:\\r\\src\\A.java", "\\"));
        assertNull(ReviewKeys.relativeKey("/r", "/rest/A.java", "/"), "a sibling with the same prefix");
        assertNull(ReviewKeys.relativeKey("/r", "/r", "/"), "the root itself");
        assertEquals("a", ReviewKeys.relativeKey("/", "/a", "/"));
    }
}
