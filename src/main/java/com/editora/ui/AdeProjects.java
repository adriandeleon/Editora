package com.editora.ui;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.editora.Os;
import com.editora.config.Project;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

/**
 * Which of the IDE's projects an ADE chat belongs to (docs/ade-projects.md, "Which project a chat belongs to"): the
 * project whose root is the chat's folder, else the one whose root is the folder's longest parent. A chat whose folder
 * is no project's goes under Other folders; one with no folder under No project. Nothing is written to the record: a
 * renamed project only renames its heading, and a removed one leaves its chats under Other folders.
 *
 * <p>Folders are compared as real paths ({@code toRealPath}, so a symlinked root matches), falling back to the
 * normalized absolute path for a folder that is gone, and in any case on a file system that ignores it (Windows,
 * macOS). A {@link Matcher} resolves each project root once and each chat folder once, so a sidebar rebuild costs a
 * disk look only for a folder it has not seen. Pure but for those looks.
 */
final class AdeProjects {

    private AdeProjects() {}

    /** The project {@code record} belongs to among {@code projects}, or {@code null} (Other folders, No project). */
    static @Nullable Project projectOf(SessionRecord record, List<Project> projects) {
        return new Matcher(projects).projectOf(record.projectFolder());
    }

    /**
     * {@code projects}' roots, resolved once, and the folders already matched against them: made again when the project
     * list changes, kept while only the catalog does. Not thread-safe; the sidebar's, on the FX thread.
     */
    static final class Matcher {
        private final List<Project> projects;
        private final List<Root> roots = new ArrayList<>();
        private final Map<String, Optional<Project>> byFolder = new HashMap<>();
        /** How many folders were resolved on the disk (tests: the mapping runs once per change). */
        private int resolved;

        Matcher(List<Project> projects) {
            this.projects = List.copyOf(projects);
            for (Project p : this.projects) {
                Path root = localRoot(p);
                if (root != null) {
                    String plain = key(root.toAbsolutePath().normalize());
                    roots.add(new Root(p, key(real(root)), plain));
                }
            }
            // The longest root first: a project nested in another takes the chats in its folder.
            roots.sort(Comparator.comparingInt((Root r) -> r.real().length()).reversed());
        }

        /** The projects this matcher was made for, in the IDE's order. */
        List<Project> projects() {
            return projects;
        }

        /** The project whose root is {@code folder} or its longest parent; {@code null} for none or a blank folder. */
        @Nullable
        Project projectOf(String folder) {
            if (folder.isBlank()) {
                return null;
            }
            Optional<Project> known = byFolder.get(folder);
            if (known == null) {
                known = Optional.ofNullable(match(folder));
                byFolder.put(folder, known);
            }
            return known.orElse(null);
        }

        /** How many chat folders this matcher has looked up on the disk. */
        int resolved() {
            return resolved;
        }

        private @Nullable Project match(String folder) {
            Path path;
            try {
                path = Path.of(folder.strip());
            } catch (RuntimeException notAPath) {
                return null;
            }
            resolved++;
            String real = key(real(path));
            String plain = key(path.toAbsolutePath().normalize());
            for (Root r : roots) {
                if (within(real, r.real()) || within(plain, r.plain()) || within(real, r.plain())) {
                    return r.project();
                }
            }
            return null;
        }
    }

    /** A project's root as the matcher compares it: its real path, and its path as stored. */
    private record Root(Project project, String real, String plain) {}

    /** A local project's root; {@code null} for none or a remote one (no chat folder is on a remote host). */
    private static @Nullable Path localRoot(Project p) {
        if (p.remote()) {
            return null;
        }
        Path root = p.rootPath();
        return root == null || root.getFileSystem() != FileSystems.getDefault() ? null : root;
    }

    /** {@code path}'s real path, or its normalized absolute path when it cannot be resolved (it is gone). */
    static Path real(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException | RuntimeException gone) {
            return path.toAbsolutePath().normalize();
        }
    }

    /** {@code path} as compared: case folded where the file system ignores case. */
    private static String key(Path path) {
        String s = path.toString();
        return Os.isWindows() || Os.isMac() ? s.toLowerCase(Locale.ROOT) : s;
    }

    /** Whether {@code folder} is {@code root} or inside it. Pure. */
    static boolean within(String folder, String root) {
        if (folder.equals(root)) {
            return true;
        }
        String sep = FileSystems.getDefault().getSeparator();
        String prefix = root.endsWith(sep) ? root : root + sep;
        return folder.startsWith(prefix);
    }
}
