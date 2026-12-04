package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Where a path typed at Vim's {@code :e} / {@code :r} lands: absolute, home, the file's folder, then the project. */
class VimResolvePathTest {

    @Test
    void anAbsolutePathIsTakenAsTyped(@TempDir Path dir) {
        Path abs = dir.resolve("x.txt").toAbsolutePath();
        assertEquals(abs, VimSupport.resolvePath(abs.toString(), dir.resolve("own.txt"), dir));
    }

    @Test
    void aHomePathStartsInTheHomeFolder() {
        assertEquals(
                Path.of(System.getProperty("user.home"), "notes", "todo.md"),
                VimSupport.resolvePath("~/notes/todo.md", null, null));
    }

    @Test
    void aRelativePathIsBesideTheFileThenInTheProjectThenBesideTheFileAgain(@TempDir Path dir) throws Exception {
        Path root = Files.createDirectories(dir.resolve("project"));
        Path src = Files.createDirectories(root.resolve("src"));
        Path own = Files.writeString(src.resolve("Main.java"), "");
        Path beside = Files.writeString(src.resolve("Util.java"), "");
        Path inRoot = Files.writeString(root.resolve("README.md"), "");

        assertEquals(beside, VimSupport.resolvePath("Util.java", own, root), "the file's own folder first");
        assertEquals(inRoot, VimSupport.resolvePath("README.md", own, root), "then the project");
        assertEquals(
                src.resolve("New.java"),
                VimSupport.resolvePath("New.java", own, root),
                "a file that is nowhere yet: beside the file, where :e creates it");
        assertEquals(inRoot, VimSupport.resolvePath("README.md", null, root), "an unsaved buffer: the project");
        assertEquals(
                Path.of("nowhere.txt").toAbsolutePath(),
                VimSupport.resolvePath("nowhere.txt", null, null),
                "no file and no project: the working folder");
    }

    @Test
    void textThatIsNoPathResolvesToNothing() {
        assertNull(VimSupport.resolvePath("bad\u0000path", null, null));
    }
}
