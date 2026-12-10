package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import com.editora.base.Os;
import com.editora.collab.CollabCodec;
import com.editora.collab.SessionMessage;
import com.editora.search.GitignoreFilter;
import com.editora.web.LivePreviewServer;
import org.jspecify.annotations.Nullable;

/**
 * What of a shared project guests may see: every file and folder under the root, except
 *
 * <ul>
 *   <li>what Git ignores (the project's {@code .gitignore} files, and {@code node_modules}),
 *   <li>{@code .git} and the other version-control and key folders ({@code .hg}, {@code .svn}, {@code .ssh},
 *       {@code .gnupg}),
 *   <li>{@code .env} and every {@code .env.*},
 *   <li>files that look like keys, credential stores or state files, and encrypted files (the Live Preview server's
 *       rule, {@link LivePreviewServer#isSecretName}),
 *   <li>anything a link takes outside the root,
 *   <li>on Windows, a name that ends in a dot or a space (Windows drops them: {@code id_rsa.} is {@code id_rsa}).
 * </ul>
 *
 * <p>A path a guest names is checked as they spelled it and again as it is on disk ({@code toRealPath}): on a file
 * system that ignores letter case, {@code CONFIG/local.properties} is the ignored {@code config/local.properties},
 * and a link inside the project may lead to an ignored or secret file.
 *
 * <p>Every path a guest names is checked here, name by name and then on disk, before anything is listed or
 * opened. The disk checks block: call them off the FX thread.
 */
final class CollabShareRules {

    private static final List<String> NEVER = List.of(".git", ".hg", ".svn", ".ssh", ".gnupg");

    /** Whether names are Windows names: a trailing dot or space is dropped when the file is opened. */
    private static final boolean WINDOWS = Os.isWindows();

    private final Path root;
    private final @Nullable Path realRoot;
    private final GitignoreFilter rootFilter;
    /** Each listed folder's filter, its own {@code .gitignore} and those above it. */
    private final Map<String, GitignoreFilter> filters = new ConcurrentHashMap<>();

    CollabShareRules(Path root) {
        this.root = root;
        this.realRoot = real(root);
        this.rootFilter = GitignoreFilter.load(root);
    }

    Path root() {
        return root;
    }

    /** Whether one name may be shared at all, wherever it is: the checks that need no disk. */
    static boolean nameShared(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (NEVER.contains(lower) || lower.equals(".env") || lower.startsWith(".env.")) {
            return false;
        }
        return !LivePreviewServer.isSecretName(name);
    }

    /** Whether the path {@code rel} (a document id: names joined by {@code /}) passes the name checks. */
    static boolean pathShared(String rel) {
        return pathShared(rel, WINDOWS);
    }

    /** As {@link #pathShared(String)}, with Windows' names ({@code windows}) or not. */
    static boolean pathShared(String rel, boolean windows) {
        if (rel.isEmpty()) {
            return true;
        }
        for (String name : rel.split("/", -1)) {
            if (!CollabCodec.isName(name) || !nameShared(name)) {
                return false;
            }
            if (windows && (name.endsWith(".") || name.endsWith(" "))) {
                return false; // Windows opens "id_rsa." as id_rsa, ".git." as .git: past every name rule
            }
            if (windows && !windowsName(name)) {
                return false; // "a:b" is no Windows path: resolving it throws
            }
        }
        return true;
    }

    /** Whether Windows can name a file {@code name}: none of {@code <>:"|?*} and no control characters. */
    private static boolean windowsName(String name) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 0x20 || "<>:\"|?*".indexOf(c) >= 0) {
                return false;
            }
        }
        return true;
    }

    /** The document id of {@code file} under the root, or null when it is not under it or not shared by name. */
    @Nullable
    String idOf(@Nullable Path file) {
        if (file == null || !file.getFileSystem().equals(root.getFileSystem())) {
            return null;
        }
        Path abs = file.toAbsolutePath().normalize();
        Path base = root.toAbsolutePath().normalize();
        if (!abs.startsWith(base) || abs.equals(base)) {
            return null;
        }
        String rel = base.relativize(abs).toString().replace('\\', '/');
        return pathShared(rel) ? rel : null;
    }

    /**
     * The document id of {@code file} if guests may open it — {@link #idOf} and {@link #resolve} both pass: shared by
     * name, not ignored, a regular file still under the root once links are followed — else null. Blocking.
     */
    @Nullable
    String sharedIdOf(Path file) {
        String id = idOf(file);
        return id != null && resolve(id, false) != null ? id : null;
    }

    /**
     * The file or folder {@code rel} names, if guests may have it: it passes the name checks, Git does not ignore
     * it, it exists and is what was asked for (a folder or a regular file), and it is still under the root once
     * links are followed. Blocking.
     */
    @Nullable
    Path resolve(String rel, boolean folder) {
        if (!pathShared(rel)) {
            return null;
        }
        Path p;
        try {
            p = rel.isEmpty() ? root : root.resolve(rel).normalize();
        } catch (RuntimeException notAPath) { // InvalidPathException: a name this file system cannot have
            return null;
        }
        if (!p.startsWith(root)) {
            return null;
        }
        if (!rel.isEmpty() && ignored(rel, folder)) {
            return null;
        }
        if (folder ? !Files.isDirectory(p) : !Files.isRegularFile(p)) {
            return null;
        }
        Path real = real(p);
        if (realRoot == null || real == null || !real.startsWith(realRoot)) {
            return null;
        }
        // The same checks on the path as it is on disk: another spelling (letter case on macOS and Windows, a
        // trailing dot on Windows) or a link inside the project may name an ignored or secret file.
        String realRel = realRoot.relativize(real).toString().replace('\\', '/');
        if (!realRel.equals(rel) && (!pathShared(realRel) || (!realRel.isEmpty() && ignored(realRel, folder)))) {
            return null;
        }
        return p;
    }

    /** What guests may see in folder {@code rel}, folders first, then by name; null if they may not list it. */
    @Nullable
    List<SessionMessage.Entry> list(String rel) throws IOException {
        Path dir = resolve(rel, true);
        if (dir == null) {
            return null;
        }
        GitignoreFilter filter = filterFor(rel);
        List<SessionMessage.Entry> entries = new ArrayList<>();
        try (Stream<Path> children = Files.list(dir)) {
            for (Path child : (Iterable<Path>) children::iterator) {
                String name = child.getFileName().toString();
                if (!CollabCodec.isName(name) || !nameShared(name)) {
                    continue;
                }
                boolean isDir = Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS);
                boolean isFile = Files.isRegularFile(child, LinkOption.NOFOLLOW_LINKS);
                if (!isDir && !isFile) {
                    continue; // links and special files: never listed (a link may lead out of the root)
                }
                String childRel = rel.isEmpty() ? name : rel + "/" + name;
                if (filter.ignored(childRel, isDir)) {
                    continue;
                }
                entries.add(new SessionMessage.Entry(name, isDir));
                if (entries.size() >= SessionMessage.MAX_ENTRIES) {
                    break;
                }
            }
        }
        entries.sort(Comparator.comparing((SessionMessage.Entry e) -> !e.folder())
                .thenComparing(e -> e.name().toLowerCase(Locale.ROOT))
                .thenComparing(SessionMessage.Entry::name));
        return entries;
    }

    private boolean ignored(String rel, boolean folder) {
        int slash = rel.lastIndexOf('/');
        String parent = slash < 0 ? "" : rel.substring(0, slash);
        // Each folder on the way must not be ignored either (a file in target/ is in an ignored folder).
        if (!parent.isEmpty() && ignored(parent, true)) {
            return true;
        }
        return filterFor(parent).ignored(rel, folder);
    }

    private GitignoreFilter filterFor(String relDir) {
        if (relDir.isEmpty()) {
            return rootFilter;
        }
        GitignoreFilter known = filters.get(relDir);
        if (known != null) {
            return known;
        }
        int slash = relDir.lastIndexOf('/');
        GitignoreFilter above = filterFor(slash < 0 ? "" : relDir.substring(0, slash)); // not inside a compute
        GitignoreFilter own = above.nested(root.resolve(relDir), relDir);
        GitignoreFilter raced = filters.putIfAbsent(relDir, own);
        return raced != null ? raced : own;
    }

    private static @Nullable Path real(Path p) {
        try {
            return p.toRealPath();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
