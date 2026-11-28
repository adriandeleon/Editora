package com.editora.config;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * Pure, unit-tested path-identity + store-keying helpers extracted from {@code MainController}. These decide
 * when two paths refer to the same file and produce the string keys the per-project stores (notes, history)
 * are indexed by. The logic is bug-prone — a past defect compared a server-reported <em>canonical</em> path
 * ({@code /private/tmp/…}) against a buffer's as-opened path ({@code /tmp/…}) with plain {@code normalize()}
 * and silently dropped diagnostics — so it's worth isolating and testing.
 *
 * <p>Touches the filesystem ({@code toRealPath}) but is otherwise dependency-light; verify with a temp dir.
 * Holds one piece of state: the bounded canonical-path cache (#680), invalidated by the window on
 * filesystem-shifting events.
 */
public final class PathKeys {

    private PathKeys() {}

    /**
     * {@link #resolveUserInput} for a path on {@code baseDir}'s own file system (a folder on a remote host,
     * where an absolute {@code /srv/app} names the host's folder, not this machine's). {@code userHome} is
     * the home folder there.
     */
    public static @Nullable Path resolveUserInputOn(String input, @Nullable Path baseDir, @Nullable String userHome) {
        if (baseDir == null || baseDir.getFileSystem() == FileSystems.getDefault()) {
            return resolveUserInput(input, baseDir, userHome);
        }
        if (input == null || input.isBlank()) {
            return null;
        }
        String s = input.strip();
        if (s.equals("~") || s.startsWith("~/")) {
            if (userHome == null) {
                return null;
            }
            s = userHome + s.substring(1);
        }
        try {
            Path p = baseDir.getFileSystem().getPath(s);
            return (p.isAbsolute() ? p : baseDir.resolve(p)).normalize();
        } catch (InvalidPathException e) {
            return null;
        }
    }

    /**
     * Resolves a user-typed Save-As target (from the keyboard prompt) to an absolute path, or {@code null}
     * when it's blank or not a valid path. A leading {@code ~} (alone or {@code ~/…}) expands to
     * {@code userHome}; a relative path resolves against {@code baseDir} (the current file's folder, else the
     * project root / home); the result is normalized. Pure so it's unit-tested without the toolkit.
     */
    public static @Nullable Path resolveUserInput(String input, @Nullable Path baseDir, @Nullable String userHome) {
        if (input == null) {
            return null;
        }
        String s = input.trim();
        if (s.isEmpty()) {
            return null;
        }
        if (s.equals("~") || s.startsWith("~/") || s.startsWith("~\\")) {
            s = userHome + s.substring(1);
        }
        try {
            Path p = Path.of(s);
            if (!p.isAbsolute()) {
                p = (baseDir == null ? Path.of("").toAbsolutePath() : baseDir).resolve(p);
            }
            return p.normalize();
        } catch (InvalidPathException e) {
            return null;
        }
    }

    /**
     * Bound on the canonical-path cache (entries are a string key + a Path — a few hundred bytes each, so about 3 MB
     * when full). Above the files of a large project: a workspace build publishes problems for every file, and with
     * 2048 the cache evicted each file before its next publish asked for it again.
     */
    private static final int CANONICAL_CACHE_MAX = 8192;

    /**
     * Successful {@code toRealPath} resolutions, LRU-bounded. {@code toRealPath} is a per-component stat
     * syscall chain, and the LSP diagnostics path runs {@link #key} for <b>every open tab per publish</b> —
     * jdtls bursts project-wide publishes on workspace open, so a cold multi-tab open paid
     * N_publishes × N_tabs syscall chains on the FX thread (#680). Access-ordered so hot paths stay.
     * Invalidated wholesale on rename/delete/external-change/focus-regain (see
     * {@link #invalidateCanonicalCache}); only <em>successful</em> resolutions are cached — see below.
     */
    private static final Map<String, Path> CANONICAL_CACHE =
            Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Path> eldest) {
                    return size() > CANONICAL_CACHE_MAX;
                }
            });

    /**
     * A path for cross-source identity comparison: the real (symlink-resolved) path when it exists. Matching
     * by {@code normalize()} alone misses a symlinked path that a tool reports under its real URI.
     *
     * <p>A path that does not exist (yet, or any more) is answered with the real path of its nearest existing
     * folder plus the names below it — the path it has once it is created, and the one it had before it was
     * deleted. The plain absolute-normalized form is only that when no folder on the way is a link: a Save As
     * target in a folder reached through one ({@code /home} on some Linux systems, {@code /tmp} and
     * {@code /var} on macOS) was keyed under one spelling before its first write and another after it, so
     * what was stored for it in between — the notes Save As copies — was never found again.
     *
     * <p>Cached ({@link #CANONICAL_CACHE}) — but the not-exists <b>fallback is deliberately never cached</b>:
     * a file that doesn't exist yet resolves to its normalized form, and once created (Save-As) its real
     * form can differ (macOS {@code /tmp} → {@code /private/tmp}); a cached fallback would re-introduce the
     * exact identity mismatch that silently dropped diagnostics (#470).
     */
    public static Path canonical(Path p) {
        if (Vfs.isRemote(p)) {
            // Not asked of the server (a round trip per lookup, often on the FX thread) and never cached: the
            // cache is keyed by the path's text, which a remote /etc/hosts shares with the local one — the
            // local file would then be answered with a path on the server, and the other way round.
            return p.toAbsolutePath().normalize();
        }
        String cacheKey = p.toString();
        Path hit = CANONICAL_CACHE.get(cacheKey);
        if (hit != null) {
            return hit;
        }
        if (onFx()) {
            // Never resolved on the FX thread (PERF-01, Pauta 6.2.0): what was known before the last invalidation,
            // else the plain absolute form (a real path, as a server reports it, is its own), resolved behind.
            Path before = STALE.get(cacheKey);
            resolveBehind(cacheKey, p);
            Path landed = CANONICAL_CACHE.get(cacheKey); // a test that runs OffFx in place has it already
            if (landed != null) {
                return landed;
            }
            if (before != null) {
                return before;
            }
            Path abs = p.toAbsolutePath().normalize();
            Path viaAncestor = viaKnownAncestor(abs);
            return viaAncestor != null ? viaAncestor : abs;
        }
        return resolveNow(cacheKey, p);
    }

    /** What was resolved before the last {@link #invalidateCanonicalCache}: the FX thread's answer meanwhile. */
    private static final Map<String, Path> STALE = new ConcurrentHashMap<>();

    private static final Set<String> RESOLVING = ConcurrentHashMap.newKeySet();

    private static void resolveBehind(String cacheKey, Path p) {
        if (!RESOLVING.add(cacheKey)) {
            return;
        }
        OffFx.then(
                "PathKeys.canonical",
                () -> {
                    try {
                        return resolveNow(cacheKey, p);
                    } finally {
                        RESOLVING.remove(cacheKey);
                    }
                },
                done -> {});
    }

    /**
     * The nearest ancestor of {@code abs} already resolved, with the names below it: a Save As target in a folder
     * reached through a link is keyed as it will be once written, without a look on the FX thread.
     */
    private static @Nullable Path viaKnownAncestor(Path abs) {
        for (Path dir = abs.getParent(); dir != null; dir = dir.getParent()) {
            Path known = CANONICAL_CACHE.get(dir.toString());
            if (known == null) {
                known = STALE.get(dir.toString());
            }
            if (known != null) {
                return known.resolve(dir.relativize(abs)).normalize();
            }
        }
        return null;
    }

    /**
     * Resolves {@code p} and its folder on this thread, off the FX thread, so a later FX ask answers from memory —
     * for the file, and for a new file beside it (a Save As target).
     */
    public static void warm(Path p) {
        if (Vfs.isRemote(p)) {
            return;
        }
        if (!CANONICAL_CACHE.containsKey(p.toString())) {
            resolveNow(p.toString(), p);
        }
        Path parent = p.toAbsolutePath().getParent();
        if (parent != null && !CANONICAL_CACHE.containsKey(parent.toString())) {
            resolveNow(parent.toString(), parent);
        }
    }

    private static boolean onFx() {
        try {
            return Platform.isFxApplicationThread();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static Path resolveNow(String cacheKey, Path p) {
        BlockingSites.enter("PathKeys.canonical");
        try {
            Path real = p.toRealPath();
            CANONICAL_CACHE.put(cacheKey, real);
            STALE.remove(cacheKey);
            return real;
        } catch (IOException | RuntimeException e) {
            return unresolved(p); // NOT cached — see the javadoc
        }
    }

    /** {@link #canonical} for a path {@code toRealPath} refused: its nearest existing folder's real path. */
    private static Path unresolved(Path p) {
        Path abs = p.toAbsolutePath().normalize();
        try {
            if (!abs.equals(p)) {
                try {
                    return abs.toRealPath(); // "missing/../file": not a path the OS resolves, but the file is there
                } catch (IOException e) {
                    // not there either: resolve its folder below
                }
            }
            Path parent = abs.getParent();
            Path name = abs.getFileName();
            return parent == null || name == null ? abs : canonical(parent).resolve(name);
        } catch (RuntimeException e) {
            return abs;
        }
    }

    /** Drops every cached canonical resolution — called when the filesystem may have shifted under us
     *  (rename/delete/external change/window focus regain). Cheap: the next lookups re-resolve + re-warm. */
    public static void invalidateCanonicalCache() {
        synchronized (CANONICAL_CACHE) {
            if (STALE.size() + CANONICAL_CACHE.size() > CANONICAL_CACHE_MAX) {
                STALE.clear(); // a bound, like the cache's own
            }
            STALE.putAll(CANONICAL_CACHE);
            CANONICAL_CACHE.clear();
        }
    }

    /**
     * A provider-safe string identity key: the {@code sftp://} URI for a remote path, the canonical string
     * for a local one. Avoids {@code Path.equals} across filesystems (a MINA SFTP path throws
     * {@link java.nio.file.ProviderMismatchException} when compared to a local path) and a network
     * {@code toRealPath()} for remote files.
     */
    public static String key(Path p) {
        return Vfs.isRemote(p) ? Vfs.toStorableString(p) : canonical(p).toString();
    }

    /**
     * The key one file's Local History belongs under whichever way the file was reached: {@link #key} — the
     * real path with links resolved (and, on a case-insensitive volume, in the case the volume stores), the
     * same identity notes and breakpoints use. The index is still keyed by {@link #normalizedKey}, the path
     * as it was spelled, so {@code link/a.txt} and {@code real/a.txt} are two histories of one file; moving
     * to this key takes the recorder and the stored index together ({@code HistoryMoves.rekey}).
     */
    public static String historyKey(Path p) {
        return key(p);
    }

    /** The absolute-normalized string (the Local File History index key — never symlink-resolved). */
    public static String normalizedKey(Path p) {
        return p.toAbsolutePath().normalize().toString();
    }

    /** The canonical string key for a buffer path, or {@code ""} for a null path (the notes-store key). */
    public static String canonicalKey(@Nullable Path p) {
        return p == null ? "" : canonical(p).toString();
    }

    /**
     * Whether two paths are the same file by absolute-normalized form. Paths on different file systems are
     * never the same file — and must not be handed to {@code Path.equals}, which a MINA SFTP path answers
     * with {@link java.nio.file.ProviderMismatchException} when the other side is a local path.
     */
    public static boolean sameNormalized(Path a, Path b) {
        if (a == null || b == null || !sameFileSystem(a, b)) {
            return false;
        }
        try {
            return a.toAbsolutePath().normalize().equals(b.toAbsolutePath().normalize());
        } catch (RuntimeException e) {
            return samePath(a, b);
        }
    }

    /** Whether both paths belong to the same {@code FileSystem} (so they may be compared or relativized). */
    public static boolean sameFileSystem(Path a, Path b) {
        return a != null && b != null && a.getFileSystem() == b.getFileSystem();
    }

    /**
     * A null-safe, provider-safe {@code Path.equals}: {@code Objects.equals(a, b)} that answers {@code false}
     * instead of throwing when the two paths are on different file systems (a remote tab next to a local one).
     */
    public static boolean samePath(@Nullable Path a, @Nullable Path b) {
        if (a == null || b == null) {
            return a == b;
        }
        try {
            return sameFileSystem(a, b) && a.equals(b);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * A provider-safe {@code path.startsWith(ancestor)}: whether {@code path} is {@code ancestor} or lies
     * below it. Paths on different file systems never contain one another; asking {@code startsWith}
     * directly throws when the receiver is a remote path and the argument a local one.
     */
    public static boolean isAtOrUnder(Path path, Path ancestor) {
        try {
            return sameFileSystem(path, ancestor) && path.startsWith(ancestor);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** {@link #isAtOrUnder} without the folder itself: {@code path} is somewhere below {@code ancestor}. */
    public static boolean isUnder(Path path, Path ancestor) {
        return isAtOrUnder(path, ancestor) && !samePath(path, ancestor);
    }

    /**
     * The bucket key holding the notes that belong to {@code id}'s file, when it is keyed under a different
     * path — i.e. the file was renamed or moved outside Editora. Returns {@code null} for a null {@code id}
     * or no match. The caller re-keys the notes onto the new path, so a wrong answer here <b>moves a note
     * off the file it was written on</b>.
     *
     * <p>A canonical-path match is identity. A <b>content-hash match is not</b>: two files can hold the same
     * bytes without being the same file — a {@code cp config.yaml config.backup.yaml}, a duplicated
     * {@code LICENSE}, the boilerplate {@code index.ts} in each package of a monorepo. Accepting it meant
     * merely *opening* such a file moved the other file's notes onto it and deleted them from the original.
     * So a hash match is only trusted when the candidate's own file is <b>gone</b> from disk, which is what
     * a rename actually looks like; {@code stillExists} decides that (injected so this stays pure).
     */
    public static @Nullable String findKeyByIdentity(
            Map<String, List<PersonalNote>> map, FileIdentity id, Predicate<String> stillExists) {
        return findKeyByIdentity(map, id, id == null ? () -> "" : id::hash, stillExists);
    }

    /**
     * As {@link #findKeyByIdentity(Map, FileIdentity, Predicate)}, with {@code id}'s content hash asked of
     * {@code hash} (at most once) instead of read from {@code id}. Hashing reads the whole file, and almost every
     * lookup — a file opened while notes exist for others — never needs it: it is asked for only when a stored
     * note's file is gone and had the same size (equal bytes have equal sizes) and a hash to compare with.
     */
    public static @Nullable String findKeyByIdentity(
            Map<String, List<PersonalNote>> map,
            FileIdentity id,
            Supplier<String> hash,
            Predicate<String> stillExists) {
        if (id == null) {
            return null;
        }
        String hashCandidate = null;
        String ours = null;
        for (var entry : map.entrySet()) {
            for (PersonalNote n : entry.getValue()) {
                FileIdentity theirs = n.file();
                if (theirs == null) {
                    continue;
                }
                if (!theirs.canonicalPath().isBlank() && theirs.canonicalPath().equals(id.canonicalPath())) {
                    return entry.getKey(); // the same file — no ambiguity
                }
                if (hashCandidate == null
                        && !theirs.hash().isBlank()
                        && theirs.size() == id.size()
                        && !stillExists.test(theirs.canonicalPath())
                        && !stillExists.test(theirs.path())) {
                    if (ours == null) {
                        String computed = hash.get();
                        ours = computed == null ? "" : computed;
                    }
                    if (!ours.isBlank() && ours.equals(theirs.hash())) {
                        hashCandidate = entry.getKey(); // same bytes AND the original is gone ⇒ a rename
                    }
                }
            }
        }
        return hashCandidate;
    }
}
