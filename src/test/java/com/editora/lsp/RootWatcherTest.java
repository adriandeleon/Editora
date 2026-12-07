package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.Watchable;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a build-file watcher covers: its own folders, not a build's output. */
class RootWatcherTest {

    @Test
    void aBuildFileWatcherSkipsOutputsAndSaysWhichFoldersItWatches(@TempDir Path dir) throws Exception {
        Path root = dir.toAbsolutePath().normalize();
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Path app = Files.createDirectories(root.resolve("app"));
        Files.writeString(app.resolve("pom.xml"), "<project/>");
        Path classes = Files.createDirectories(app.resolve("target/classes"));
        Path plainBuild = Files.createDirectories(root.resolve("docs/build")); // no build file beside it
        assertTrue(RootWatcher.buildOutput(app.resolve("target")));
        assertFalse(RootWatcher.buildOutput(plainBuild));
        try (RootWatcher w = RootWatcher.start(root, batch -> {}, LspFileWatching::modelFile)) {
            assertNotNull(w);
            assertTrue(w.watches(root));
            assertTrue(w.watches(app));
            assertTrue(w.watches(plainBuild));
            assertFalse(w.watches(app.resolve("target")));
            assertFalse(w.watches(classes));
            assertFalse(w.watches(root.resolve("elsewhere")), "a folder never registered");
        }
    }
    /** A folder the project's {@code .gitignore} files leave out is not watched, at any depth. */
    @Test
    void foldersTheGitignoreLeavesOutAreNotWatched(@TempDir Path dir) throws Exception {
        Path root = dir.toAbsolutePath().normalize();
        Files.writeString(root.resolve(".gitignore"), "dist/\n*.log\n");
        Path dist = Files.createDirectories(root.resolve("dist/assets"));
        Path pkg = Files.createDirectories(root.resolve("packages/a"));
        Files.writeString(pkg.resolve(".gitignore"), "cache/\n");
        Path cache = Files.createDirectories(pkg.resolve("cache"));
        Path lib = Files.createDirectories(root.resolve("lib"));
        try (RootWatcher w = RootWatcher.start(root, batch -> {})) {
            assertNotNull(w);
            assertTrue(w.watches(root));
            assertTrue(w.watches(lib));
            assertTrue(w.watches(pkg));
            assertFalse(w.watches(root.resolve("dist")));
            assertFalse(w.watches(dist));
            assertFalse(w.watches(cache), "a nested .gitignore counts for its own folder");
        }
    }

    /** Past the folder cap, a module's own folder is watched before a deep asset tree (fourteenth check CJ6). */
    @Test
    void aBuildFileWatcherReachesModulesBeforeDeepTrees(@TempDir Path dir) throws Exception {
        Path root = dir.toAbsolutePath().normalize();
        Path assets = Files.createDirectories(root.resolve("a/src/main/resources/assets"));
        for (int i = 0; i < RootWatcher.MAX_DIRS + 50; i++) {
            Files.createDirectory(assets.resolve("d" + i));
        }
        Path module = Files.createDirectories(root.resolve("z"));
        Files.writeString(module.resolve("pom.xml"), "<project/>");
        try (RootWatcher w = RootWatcher.start(root, batch -> {}, LspFileWatching::modelFile)) {
            assertNotNull(w);
            assertTrue(w.watches(module), "the module's folder");
        }
    }

    /**
     * Regression (LSP/DAP review 2026-12-06, L11): an OVERFLOW (events lost) was dropped silently, so a module added
     * during the burst stayed unknown to the server. The root's files are reported as changed instead.
     */
    @Test
    void lostEventsAreReportedAsTheRootsFilesChanging(@TempDir Path dir) throws Exception {
        Path root = dir.toAbsolutePath().normalize();
        Path pom = Files.writeString(root.resolve("pom.xml"), "<project/>");
        try (RootWatcher w = RootWatcher.start(root, batch -> {})) {
            assertNotNull(w);
            Path late = Files.createDirectories(root.resolve("late"));
            Map<Path, LspManager.WatchedKind> batch = new LinkedHashMap<>();

            w.drain(new OverflowKey(root), batch);

            assertEquals(LspManager.WatchedKind.CHANGED, batch.get(pom), String.valueOf(batch));
            assertTrue(w.watches(late), "a folder made during the burst is watched");
        }
    }

    /**
     * Regression (LSP/DAP review 2026-12-06, L11): a folder created after the watcher started was registered with the
     * root's {@code .gitignore} alone, so a nested one above it (a monorepo package's) no longer counted.
     */
    @Test
    void aFolderMadeLaterKeepsItsAncestorsGitignoreRules(@TempDir Path dir) throws Exception {
        Path root = Files.createDirectories(dir.toAbsolutePath().normalize().resolve("root"));
        Path staging = Files.createDirectories(dir.resolve("staging"));
        Path pkg = Files.createDirectories(root.resolve("packages/a"));
        Files.writeString(pkg.resolve(".gitignore"), "gen/\n");
        Path made = staging.resolve("feature");
        Files.createDirectories(made.resolve("gen"));
        Files.createDirectories(made.resolve("keep")); // after gen in the walk: once it is watched, gen was decided
        try (RootWatcher w = RootWatcher.start(root, batch -> {})) {
            assertNotNull(w);
            Path feature = Files.move(made, pkg.resolve("feature")); // one event, its folders already inside

            Await.until(() -> w.watches(feature.resolve("keep")), "the new folder is watched", Duration.ofSeconds(10));
            assertFalse(w.watches(feature.resolve("gen")), "packages/a/.gitignore still leaves gen/ out");
        }
    }

    /** A key that reports one OVERFLOW, as a native watcher does when its queue overflowed. */
    private record OverflowKey(Path dir) implements WatchKey {
        @Override
        public boolean isValid() {
            return true;
        }

        @Override
        public List<WatchEvent<?>> pollEvents() {
            return List.of(new WatchEvent<Object>() {
                @Override
                public Kind<Object> kind() {
                    return StandardWatchEventKinds.OVERFLOW;
                }

                @Override
                public int count() {
                    return 1;
                }

                @Override
                public Object context() {
                    return null;
                }
            });
        }

        @Override
        public boolean reset() {
            return true;
        }

        @Override
        public void cancel() {}

        @Override
        public Watchable watchable() {
            return dir;
        }
    }
}
