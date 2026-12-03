package com.editora;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

import com.editora.search.GitignoreFilter;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * No two paths in the project may differ only by letter case. Windows and (by default) macOS file systems are case
 * insensitive, so a checkout there keeps one of the pair and shows the other as a modification of it: the lost file
 * silently drops out of the build. {@code EditOpsCommandsFxTest} and {@code EditopsCommandsFxTest} did exactly that.
 * Only a case-sensitive file system can hold both, so this guard bites on the Linux lanes.
 *
 * <p>Only paths Git would commit count: the tracked ones plus untracked ones no ignore rule covers, as
 * {@code git ls-files} lists them. A walk of the folder also saw ignored trees, such as another session's
 * worktree under {@code .claude/worktrees/} (ignored through {@code .git/info/exclude}), and failed locally on a
 * case pair that no checkout would ever receive. Without Git (a source archive) the guard walks the folder and
 * honours the {@code .gitignore} files instead.
 */
@Tag("guard")
class PathCaseCollisionTest {
    /** Build output, VCS data, installed dependencies and agent worktrees: never part of the checkout. */
    private static final Set<String> SKIPPED_DIRS = Set.of(".git", "target", "node_modules", ".claude");

    @Test
    void noTwoPathsDifferOnlyByCase() throws IOException {
        Path root = Path.of("");
        assertTrue(Files.isRegularFile(root.resolve("pom.xml")), "Run from the Maven project root");
        List<String> collisions = collisions(projectPaths(root.toAbsolutePath()));
        assertTrue(
                collisions.isEmpty(),
                () -> "Paths that differ only by case break Windows and macOS checkouts; rename one of each pair:\n"
                        + String.join("\n", collisions));
    }

    @Test
    void anIgnoredSubtreeIsNotChecked(@TempDir Path repo) throws IOException {
        assertTrue(git(repo, "init", "-q").isPresent(), "git is needed for this test");
        Files.writeString(repo.resolve(".git/info/exclude"), ".claude/worktrees/\n");
        Files.writeString(repo.resolve(".gitignore"), "build/\n");
        writeCasePair(repo.resolve(".claude/worktrees/other/src"));
        writeCasePair(repo.resolve("build"));
        Files.writeString(repo.resolve("Readme.md"), "x");

        assertEquals(List.of(), collisions(projectPaths(repo)));
    }

    @Test
    void aTrackedOrUntrackedCasePairIsStillCaught(@TempDir Path repo) throws IOException {
        assumeCaseSensitive(repo);
        assertTrue(git(repo, "init", "-q").isPresent(), "git is needed for this test");
        writeCasePair(repo.resolve("tracked"));
        assertTrue(git(repo, "add", ".").isPresent());
        writeCasePair(repo.resolve("untracked"));
        Files.createDirectories(repo.resolve("Dir"));
        Files.writeString(repo.resolve("Dir/a.txt"), "x");
        Files.createDirectories(repo.resolve("dir"));
        Files.writeString(repo.resolve("dir/b.txt"), "x");

        assertEquals(
                List.of(
                        "Dir  <->  dir",
                        "tracked/EditOpsCommandsFxTest.java  <->  tracked/EditopsCommandsFxTest.java",
                        "untracked/EditOpsCommandsFxTest.java  <->  untracked/EditopsCommandsFxTest.java"),
                collisions(projectPaths(repo)).stream().sorted().toList());
    }

    @Test
    void withoutGitTheWalkSkipsIgnoredTrees(@TempDir Path folder) throws IOException {
        assumeCaseSensitive(folder);
        Files.writeString(folder.resolve(".gitignore"), "build/\n");
        writeCasePair(folder.resolve(".claude/worktrees/other"));
        writeCasePair(folder.resolve("build"));
        writeCasePair(folder.resolve("src"));

        assertEquals(
                List.of("src/EditOpsCommandsFxTest.java  <->  src/EditopsCommandsFxTest.java"),
                collisions(walkedPaths(folder)));
    }

    /**
     * Skips a test that writes a case pair where the file system cannot hold one: on Windows and macOS the second file
     * of {@link #writeCasePair} overwrote the first, so the pair the test expects was never there and the test failed
     * on every run of those lanes. Their checkouts cannot have such a pair either; the guard bites on Linux.
     */
    private static void assumeCaseSensitive(Path dir) throws IOException {
        Path probe = Files.writeString(dir.resolve("case-probe"), "x");
        boolean sensitive = !Files.exists(dir.resolve("CASE-PROBE"));
        Files.delete(probe);
        assumeTrue(sensitive, "a case-insensitive file system holds no two names that differ only by case");
    }

    private static void writeCasePair(Path dir) throws IOException {
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("EditOpsCommandsFxTest.java"), "a");
        Files.writeString(dir.resolve("EditopsCommandsFxTest.java"), "b");
    }

    /** Each pair of root-relative paths, files or folders, that differ only by case. */
    static List<String> collisions(Set<String> files) {
        var all = new TreeSet<String>();
        for (String file : files) {
            for (int slash = file.indexOf('/'); slash > 0; slash = file.indexOf('/', slash + 1)) {
                all.add(file.substring(0, slash));
            }
            all.add(file);
        }
        var byFolded = new TreeMap<String, String>();
        var collisions = new ArrayList<String>();
        for (String path : all) {
            String previous = byFolded.putIfAbsent(path.toLowerCase(Locale.ROOT), path);
            if (previous != null) {
                collisions.add(previous + "  <->  " + path);
            }
        }
        return collisions;
    }

    /** The files Git would commit, or, outside a Git work tree, the files a {@code .gitignore}-aware walk finds. */
    static Set<String> projectPaths(Path root) throws IOException {
        Optional<String> listed = git(root, "ls-files", "-z", "--cached", "--others", "--exclude-standard");
        if (listed.isEmpty()) {
            return walkedPaths(root);
        }
        var files = new TreeSet<String>();
        for (String file : listed.get().split("\0")) {
            if (!file.isEmpty()) {
                files.add(file);
            }
        }
        return files;
    }

    static Set<String> walkedPaths(Path root) throws IOException {
        GitignoreFilter ignore = GitignoreFilter.load(root);
        var files = new TreeSet<String>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (dir.equals(root)) {
                    return FileVisitResult.CONTINUE;
                }
                return SKIPPED_DIRS.contains(dir.getFileName().toString()) || ignore.ignored(relative(dir), true)
                        ? FileVisitResult.SKIP_SUBTREE
                        : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                String relative = relative(file);
                if (!ignore.ignored(relative, false)) {
                    files.add(relative);
                }
                return FileVisitResult.CONTINUE;
            }

            private String relative(Path path) {
                return root.relativize(path).toString().replace('\\', '/');
            }
        });
        return files;
    }

    /** Git's output, or empty when Git is missing, fails, or {@code dir} is not in a work tree. */
    private static Optional<String> git(Path dir, String... args) throws IOException {
        var command = new ArrayList<String>(List.of("git", "-c", "core.quotepath=off"));
        command.addAll(List.of(args));
        Process process;
        try {
            process = new ProcessBuilder(command)
                    .directory(dir.toFile())
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException noGit) {
            return Optional.empty();
        }
        process.getOutputStream().close();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (!process.waitFor(60, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return Optional.empty();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return Optional.empty();
        }
        return process.exitValue() == 0 ? Optional.of(out) : Optional.empty();
    }
}
