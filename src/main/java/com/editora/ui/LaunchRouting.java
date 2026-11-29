package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.config.PathKeys;
import org.jspecify.annotations.Nullable;

/**
 * Where a forwarded launch's files go when no window has them open yet. A file inside the folder of an open project
 * window goes to that window, as {@code code FILE} and {@code idea FILE} do: opened in a new no-project window it
 * lost the project's build, run configurations and trust, and asked to trust the folder again (the r/java review,
 * 2026-11-28). Files outside every open project still get a window of their own, so a launch never takes over the
 * window the user is working in for an unrelated file.
 */
final class LaunchRouting {

    private LaunchRouting() {}

    /**
     * The key of the open project window whose root holds every one of {@code files} (the innermost root, for nested
     * projects), or null when there is none or the files span several. Decided from the paths as written, with no
     * disk or network access: it runs on the FX thread, and a project's root may be on a remote host. Paths of
     * different file systems never contain one another ({@link PathKeys#isUnder}).
     *
     * @param openRoots each open project window's key and root folder
     */
    static @Nullable String projectWindowFor(List<Path> files, Map<String, Path> openRoots) {
        if (files.isEmpty() || openRoots.isEmpty()) {
            return null;
        }
        String chosen = null;
        for (Path file : files) {
            String key = innermost(file, openRoots);
            if (key == null || (chosen != null && !chosen.equals(key))) {
                return null;
            }
            chosen = key;
        }
        return chosen;
    }

    private static @Nullable String innermost(Path file, Map<String, Path> openRoots) {
        Path target = file.toAbsolutePath().normalize();
        String best = null;
        int depth = -1;
        for (var e : openRoots.entrySet()) {
            Path root = e.getValue().toAbsolutePath().normalize();
            if (PathKeys.isUnder(target, root) && root.getNameCount() > depth) {
                best = e.getKey();
                depth = root.getNameCount();
            }
        }
        return best;
    }
}
