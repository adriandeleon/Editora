package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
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
     * projects), or null when there is none or the files span several.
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
        String found = innermostByName(file.toAbsolutePath().normalize(), openRoots, false);
        // A symlinked checkout: the launch names one spelling of the path, the project the other.
        return found != null ? found : innermostByName(real(file), openRoots, true);
    }

    private static @Nullable String innermostByName(Path file, Map<String, Path> openRoots, boolean real) {
        String best = null;
        int depth = -1;
        for (var e : openRoots.entrySet()) {
            Path root =
                    real ? real(e.getValue()) : e.getValue().toAbsolutePath().normalize();
            if (PathKeys.isUnder(file, root) && root.getNameCount() > depth) {
                best = e.getKey();
                depth = root.getNameCount();
            }
        }
        return best;
    }

    private static Path real(Path p) {
        try {
            return Files.exists(p) ? p.toRealPath() : p.toAbsolutePath().normalize();
        } catch (IOException | RuntimeException e) {
            return p.toAbsolutePath().normalize();
        }
    }
}
