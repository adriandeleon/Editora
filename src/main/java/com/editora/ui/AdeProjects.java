package com.editora.ui;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.editora.base.Os;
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
 * macOS). A {@link Matcher} resolves each project root once and each chat folder once, off the FX thread, so a
 * sidebar rebuild costs no disk look. Pure but for those looks.
 */
final class AdeProjects {

    private AdeProjects() {}

    /** The project {@code record} belongs to among {@code projects}, or {@code null} (Other folders, No project). */
    static @Nullable Project projectOf(SessionRecord record, List<Project> projects) {
        return new Matcher(projects).projectOf(record.projectFolder());
    }

    /**
     * {@code projects}' roots, resolved once, and the folders already matched against them: made again when the project
     * list changes, kept while only the catalog does. Not thread-safe: one is made and filled off the FX thread
     * ({@link #resolve}), then handed to the sidebar, which only reads it.
     *
     * <p>A matcher made with {@link #plain} looks at no disk at all: roots and folders are compared as written. The
     * sidebar uses one on the FX thread until the real paths come back from a thread of its own (#2255 review, P5: a
     * root on a network file system could hold a {@code toRealPath} for seconds); one from {@link #resolve} looks at
     * the disk for no folder it was not given.
     */
    static final class Matcher {
        private final List<Project> projects;
        private final List<Root> roots = new ArrayList<>();
        private final Map<String, Optional<Project>> byFolder = new HashMap<>();
        /** The folders looked up on the disk. */
        private final Set<String> onDisk = new HashSet<>();
        /** Whether a folder not seen yet is looked up on the disk. */
        private boolean disk;
        /** Whether the roots are as written, not their real paths ({@link #plain}). */
        private final boolean plainRoots;
        /** How many folders were resolved on the disk (tests: the mapping runs once per change). */
        private int resolved;

        /** A matcher that looks at the disk: its roots now, each folder when first asked. Off the FX thread. */
        Matcher(List<Project> projects) {
            this(projects, true);
        }

        private Matcher(List<Project> projects, boolean disk) {
            this.projects = List.copyOf(local(projects));
            this.disk = disk;
            this.plainRoots = !disk;
            for (Project p : this.projects) {
                Path root = localRoot(p);
                if (root != null) {
                    String plain = key(root.toAbsolutePath().normalize());
                    roots.add(new Root(p, disk ? key(real(root)) : plain, plain));
                }
            }
            // The longest root first: a project nested in another takes the chats in its folder.
            roots.sort(Comparator.comparingInt((Root r) -> r.real().length()).reversed());
        }

        /** A matcher that looks at no disk: roots and folders compared as written. Pure; for the FX thread. */
        static Matcher plain(List<Project> projects) {
            return new Matcher(projects, false);
        }

        /**
         * {@code projects}' roots and {@code folders} resolved on the disk, off the FX thread; the matcher returned
         * compares any other folder as written, for the FX thread to use.
         */
        static Matcher resolve(List<Project> projects, Collection<String> folders) {
            Matcher m = new Matcher(projects, true);
            for (String f : folders) {
                m.projectOf(f);
            }
            m.disk = false;
            return m;
        }

        /** Whether the roots were looked up on the disk: false for a {@link #plain} matcher with any root. */
        boolean resolvedRoots() {
            return !plainRoots || roots.isEmpty();
        }

        /** Whether each of {@code folders} (blank ones aside) was looked up on the disk. */
        boolean knowsAll(Collection<String> folders) {
            for (String f : folders) {
                if (!f.isBlank() && !onDisk.contains(f)) {
                    return false;
                }
            }
            return true;
        }

        /** The local projects of those this matcher was made for, in the IDE's order. */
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
            Path path = pathOf(folder);
            if (path == null) {
                return null;
            }
            String plain = key(path.toAbsolutePath().normalize());
            String real = plain;
            if (disk) {
                resolved++;
                onDisk.add(folder);
                real = key(real(path));
            }
            for (Root r : roots) {
                if (within(real, r.real())
                        || within(plain, r.plain())
                        || within(real, r.plain())
                        || within(plain, r.real())) {
                    return r.project();
                }
            }
            return null;
        }
    }

    /**
     * How many of {@code records} (not archived) the ADE lists under the project of {@code root}, an IDE window's
     * folder: its project's chats when {@code root} is in one, else the chats in exactly that folder, as its Other
     * folders heading counts them. What the IDE's "N in ADE" says (#2255 review, P3).
     */
    static int countIn(Matcher matcher, Path root, List<SessionRecord> records) {
        Project project = matcher.projectOf(root.toString());
        String folder = key(root.toAbsolutePath().normalize());
        int n = 0;
        for (SessionRecord r : records) {
            if (r.archived()) {
                continue;
            }
            Project p = matcher.projectOf(r.projectFolder());
            if (project != null) {
                if (p != null && p.id().equals(project.id())) {
                    n++;
                }
            } else if (p == null) {
                Path f = pathOf(r.projectFolder());
                if (f != null && key(f.toAbsolutePath().normalize()).equals(folder)) {
                    n++;
                }
            }
        }
        return n;
    }

    /** A project's root as the matcher compares it: its real path, and its path as stored. */
    private record Root(Project project, String real, String plain) {}

    /**
     * {@code projects} the ADE can run a chat in: the local ones, in their order. A remote project ({@code sftp://}
     * root) or one whose root this OS cannot read is left out of the sidebar and New session (#2255 review, P1).
     */
    static List<Project> local(List<Project> projects) {
        List<Project> out = new ArrayList<>(projects.size());
        for (Project p : projects) {
            if (localRoot(p) != null) {
                out.add(p);
            }
        }
        return out;
    }

    /** A local project's root folder as a path string ({@link Project#rootPath()}); "" for a remote one. */
    static String folderOf(Project p) {
        Path root = localRoot(p);
        return root == null ? "" : root.toString();
    }

    /** {@code folder} as a local path; {@code null} for a blank one or one this OS cannot parse. Pure. */
    static @Nullable Path pathOf(String folder) {
        if (folder.isBlank()) {
            return null;
        }
        try {
            return Path.of(folder.strip());
        } catch (RuntimeException notAPath) {
            return null;
        }
    }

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
    static String key(Path path) {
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
