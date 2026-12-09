package com.editora.lsp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.process.ExecTargets;
import com.editora.process.TargetCache;
import org.jspecify.annotations.Nullable;

/**
 * The jdtls {@code -data} workspaces of this process: which are claimed by a live session in any window (#668), the
 * repair of one a failed handshake left behind, the remote folder a jdtls on another host keeps its index in, and
 * the {@code lsp.clearJavaIndexCaches} sweep. Process-wide state, so it is static.
 */
final class JdtlsWorkspaces {

    private static final Logger LOG = Logger.getLogger(LspManager.class.getName());

    private JdtlsWorkspaces() {}

    /**
     * A remote jdtls's {@code -data}: {@code jdtls-workspaces/<root hash>} in the host's cache folder, so its
     * index outlives the session as a local one's does. Not claimed across windows like a local workspace (a
     * remote project has one window); a folder that cannot be made leaves jdtls its own default.
     */
    static LspServerRegistry.ServerSpec withRemoteJdtlsWorkspace(LspServerRegistry.ServerSpec spec, Path root) {
        try {
            TargetCache cache = ExecTargets.forPath(root).cache();
            if (cache == null) {
                return spec;
            }
            return LspServerRegistry.withDataDir(
                    spec, cache.makeDirectories("jdtls-workspaces/" + LspServerRegistry.workspaceDirName(root)));
        } catch (IOException | RuntimeException e) {
            return spec;
        }
    }

    /**
     * jdtls {@code -data} dirs currently claimed by a live session in <b>any</b> window. {@code LspManager} is
     * per-window, so two windows opening files under the same Java root would otherwise fork two jdtls against
     * <b>one</b> Eclipse workspace — whose {@code .metadata/.lock} admits a single process, wedging the second
     * at {@code initialize} until its 60 s timeout, and every retry the same way (#668). Static so the claim
     * spans windows; released when the owning session drops. Another Editora <i>process</i> is seen through the
     * Eclipse lock instead ({@link #lockedElsewhere}), when the claim is made off the FX thread.
     */
    static final Set<String> claimedJdtlsWorkspaces = ConcurrentHashMap.newKeySet();

    /**
     * The folder every local jdtls keeps its library indexes in ({@code -Djdt.core.sharedIndexLocation}), next to
     * the workspaces: {@code <config>/jdtls-shared-index}. The JDK's and the Maven and Gradle dependencies' indexes
     * are 127 of a workspace's 153 MB, the same in every worktree of a project; shared, a worktree's workspace is
     * 18 MB (docs/ade-lsp-memory-2026-12.md). Pure.
     */
    static Path sharedIndexDir(Path workspaceBase) {
        return workspaceBase.toAbsolutePath().resolveSibling(SHARED_INDEX_DIR_NAME);
    }

    /**
     * {@link #sharedIndexDir} made if missing, for a local jdtls's command; null when there is no workspace base (no
     * config folder) or the folder cannot be made, and jdtls keeps its library indexes in each workspace as before.
     */
    static @Nullable Path sharedIndexFolder(@Nullable Path workspaceBase) {
        if (workspaceBase == null) {
            return null;
        }
        Path dir = sharedIndexDir(workspaceBase);
        try {
            return Files.createDirectories(dir);
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "Could not make " + dir, e);
            return null;
        }
    }

    /** The name of {@link #sharedIndexDir}. */
    static final String SHARED_INDEX_DIR_NAME = "jdtls-shared-index";

    /**
     * Held while a server start claims a workspace, and while {@link #clearJdtlsWorkspaces} decides to delete the
     * shared index and deletes it: no jdtls may start filling the folder while it goes.
     */
    private static final Object SHARED_INDEX_LOCK = new Object();

    /**
     * Session → the jdtls workspace dir name claimed for it, released when it is dropped or shut down. Kept per
     * process, not per window: a server two windows share (C12) holds its claim until the window that stops it
     * releases it, whichever window started it.
     */
    static final Map<LanguageServerSession, String> jdtlsWorkspaceBySession = new ConcurrentHashMap<>();

    /** Claims the first free workspace dir name for {@code baseName}: the canonical hash dir when free (so
     *  the persisted index is reused), else {@code <base>-2}, {@code -3}, … A suffixed dir costs a second
     *  jdtls index but unwedges the second window. Package-visible for tests. */
    static String claimJdtlsWorkspaceName(String baseName) {
        for (int i = 1; i <= 20; i++) {
            String candidate = workspaceCandidate(baseName, i);
            if (claimedJdtlsWorkspaces.add(candidate)) {
                return candidate;
            }
        }
        // 20 live same-root claims cannot happen in practice; hand out a unique last resort anyway.
        String unique = baseName + "-x" + Long.toHexString(System.nanoTime());
        claimedJdtlsWorkspaces.add(unique);
        return unique;
    }

    /**
     * Off-thread production claim. Sidecar markers identify caches whose previous session never completed
     * initialize and could not be safely removed (usually another process still held the Eclipse lock).
     *
     * <p>A marker is re-tested here rather than obeyed forever: once the lock is free the rebuildable cache
     * and its marker are removed and the name is reused. Nothing else ever deleted a marker, so one timed-out
     * handshake orphaned the canonical index for good and every later start burned another suffix.
     */
    static String claimUsableJdtlsWorkspaceName(Path base, String baseName) {
        synchronized (SHARED_INDEX_LOCK) {
            return claimUsable(base, baseName);
        }
    }

    private static String claimUsable(Path base, String baseName) {
        for (int i = 1; i <= 20; i++) {
            String candidate = workspaceCandidate(baseName, i);
            if (!claimedJdtlsWorkspaces.add(candidate)) {
                continue;
            }
            if (lockedElsewhere(base.resolve(candidate))) {
                // A second Editora process (--new-instance, another window's process) runs jdtls on this one: a
                // second jdtls on it would wait at initialize for the Eclipse lock until it timed out.
                claimedJdtlsWorkspaces.remove(candidate);
                continue;
            }
            Path marker = failedWorkspaceMarker(base, candidate);
            if (!Files.exists(marker)) {
                return candidate;
            }
            if (deleteUnlockedJdtlsWorkspace(base.resolve(candidate))) {
                try {
                    Files.deleteIfExists(marker);
                    return candidate;
                } catch (IOException e) {
                    LOG.log(Level.FINE, "Could not clear " + marker, e);
                }
            }
            claimedJdtlsWorkspaces.remove(candidate); // still locked by someone else: leave it alone
        }
        String unique = baseName + "-x" + Long.toHexString(System.nanoTime());
        claimedJdtlsWorkspaces.add(unique);
        return unique;
    }

    /**
     * Whether a jdtls of another process holds {@code workspace}'s Eclipse lock ({@code .metadata/.lock}). A
     * workspace with no lock file, or one whose lock is free, is not. The lock is only tested, never kept.
     */
    static boolean lockedElsewhere(Path workspace) {
        Path lockFile = workspace.resolve(".metadata/.lock");
        if (!Files.isRegularFile(lockFile)) {
            return false;
        }
        try (var channel = FileChannel.open(lockFile, StandardOpenOption.WRITE);
                var lock = channel.tryLock()) {
            return lock == null;
        } catch (OverlappingFileLockException e) {
            return true; // held through another channel of this JVM
        } catch (IOException e) {
            return false; // unreadable: let jdtls report what it finds
        }
    }

    static Path failedWorkspaceMarker(Path base, @Nullable String name) {
        return base.resolve("." + name + ".initialize-failed");
    }

    /** The {@code attempt}-th candidate dir name for {@code baseName} (1 = the canonical name). Pure. */
    static String workspaceCandidate(String baseName, int attempt) {
        return attempt <= 1 ? baseName : baseName + "-" + attempt;
    }

    /** Releases a claim taken by {@link #claimJdtlsWorkspaceName}. Package-visible for tests. */
    static void releaseJdtlsWorkspaceName(@Nullable String name) {
        if (name != null) {
            claimedJdtlsWorkspaces.remove(name);
        }
    }

    /** A jdtls data directory contains only rebuildable Eclipse indexes. After a failed handshake, remove it
     *  if its OS lock is free; otherwise mark it so this and future Editora processes choose a fresh suffix. */
    static void repairFailedJdtlsWorkspace(@Nullable Path jdtlsWorkspaceBase, @Nullable String workspaceName) {
        Path base = jdtlsWorkspaceBase;
        if (base == null) {
            return;
        }
        Path workspace = base.resolve(workspaceName);
        Path marker = failedWorkspaceMarker(base, workspaceName);
        if (deleteUnlockedJdtlsWorkspace(workspace)) {
            try {
                Files.deleteIfExists(marker);
            } catch (IOException ignored) {
                // A stale marker only costs a fresh suffix on the next launch.
            }
            return;
        }
        try {
            Files.createDirectories(base);
            Files.writeString(marker, "initialize failed " + Instant.now());
        } catch (IOException e) {
            LOG.log(Level.FINE, "Could not mark failed jdtls workspace " + workspace, e);
        }
    }

    static boolean deleteUnlockedJdtlsWorkspace(Path workspace) {
        if (!Files.exists(workspace)) {
            return true;
        }
        Path lockFile = workspace.resolve(".metadata/.lock");
        if (Files.exists(lockFile)) {
            try (var channel = FileChannel.open(lockFile, StandardOpenOption.WRITE);
                    var lock = channel.tryLock()) {
                if (lock == null) {
                    return false;
                }
            } catch (OverlappingFileLockException | IOException e) {
                return false;
            }
        }
        try (var paths = Files.walk(workspace)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
            return !Files.exists(workspace);
        } catch (IOException | UncheckedIOException e) {
            return false;
        }
    }

    /**
     * Deletes every jdtls workspace under {@code base} that no server is using ({@code lsp.clearJavaIndexCaches}),
     * and then the shared library index beside it ({@link #sharedIndexDir}) when no server uses that either.
     * Nothing else ever removes one: there is a workspace per Java folder ever opened, so the folder only grows.
     * jdtls rebuilds a deleted one on its next start for that project.
     *
     * <p>A workspace is kept when a session in this process has claimed it, or another process (a second
     * Editora) holds its Eclipse lock. The claim is taken here for the duration of the delete, so no session can
     * start on a half-deleted cache. Failure markers go with their workspace. Blocking I/O: call it off the FX
     * thread.
     *
     * <p>The shared index is every local jdtls's, so it goes only when the sweep kept no workspace and no session
     * of this process holds a claim; it counts as one more cache, deleted or kept. Its saved indexes are named in
     * the workspaces' own lists, so it never goes while a workspace that lists them stays.
     */
    public static LspManager.JdtlsCacheClearResult clearJdtlsWorkspaces(Path base) {
        if (base == null) {
            return new LspManager.JdtlsCacheClearResult(0, 0, 0);
        }
        LspManager.JdtlsCacheClearResult swept = sweepWorkspaces(base);
        Path shared = sharedIndexDir(base);
        if (!Files.isDirectory(shared, LinkOption.NOFOLLOW_LINKS)) {
            return swept;
        }
        synchronized (SHARED_INDEX_LOCK) {
            if (swept.kept() > 0 || !claimedJdtlsWorkspaces.isEmpty() || anyWorkspaceLeft(base)) {
                return new LspManager.JdtlsCacheClearResult(swept.deleted(), swept.bytesFreed(), swept.kept() + 1);
            }
            long size = treeSize(shared);
            if (deleteTree(shared)) {
                return new LspManager.JdtlsCacheClearResult(swept.deleted() + 1, swept.bytesFreed() + size, 0);
            }
            return new LspManager.JdtlsCacheClearResult(
                    swept.deleted(), swept.bytesFreed() + (size - treeSize(shared)), 1);
        }
    }

    /** Whether a workspace folder is under {@code base}: one made after the sweep looked, by a server starting. */
    private static boolean anyWorkspaceLeft(Path base) {
        try (var list = Files.list(base)) {
            return list.anyMatch(p -> Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS));
        } catch (IOException e) {
            return !(e instanceof NoSuchFileException);
        }
    }

    /** Deletes {@code dir} and everything under it, without following links; whether it is gone. */
    private static boolean deleteTree(Path dir) {
        try (var paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
            return !Files.exists(dir, LinkOption.NOFOLLOW_LINKS);
        } catch (IOException | UncheckedIOException e) {
            LOG.log(Level.FINE, "Could not delete all of " + dir, e);
            return false;
        }
    }

    private static LspManager.JdtlsCacheClearResult sweepWorkspaces(Path base) {
        if (!Files.isDirectory(base)) {
            return new LspManager.JdtlsCacheClearResult(0, 0, 0);
        }
        List<Path> entries;
        try (var list = Files.list(base)) {
            entries = list.sorted().toList();
        } catch (IOException e) {
            LOG.log(Level.FINE, "Could not list " + base, e);
            return new LspManager.JdtlsCacheClearResult(0, 0, 0);
        }
        int deleted = 0;
        int kept = 0;
        long freed = 0;
        for (Path dir : entries) {
            if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            String name = dir.getFileName().toString();
            if (!claimedJdtlsWorkspaces.add(name)) {
                kept++; // a live session in some window of this process
                continue;
            }
            try {
                long size = treeSize(dir);
                if (deleteUnlockedJdtlsWorkspace(dir)) {
                    deleted++;
                    freed += size;
                } else {
                    kept++;
                }
            } finally {
                claimedJdtlsWorkspaces.remove(name);
            }
        }
        deleteOrphanedFailureMarkers(base);
        return new LspManager.JdtlsCacheClearResult(deleted, freed, kept);
    }

    /** Deletes the {@code .<name>.initialize-failed} markers whose workspace no longer exists. */
    private static void deleteOrphanedFailureMarkers(Path base) {
        String suffix = ".initialize-failed";
        try (var list = Files.list(base)) {
            for (Path marker : list.toList()) {
                String file = marker.getFileName().toString();
                if (file.startsWith(".") && file.endsWith(suffix) && file.length() > suffix.length() + 1) {
                    String name = file.substring(1, file.length() - suffix.length());
                    if (!Files.exists(base.resolve(name), LinkOption.NOFOLLOW_LINKS)) {
                        Files.deleteIfExists(marker);
                    }
                }
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "Could not clear failure markers in " + base, e);
        }
    }

    /** Total size of the regular files under {@code dir}, without following links; 0 when unreadable. */
    private static long treeSize(Path dir) {
        try (var paths = Files.walk(dir)) {
            return paths.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .mapToLong(p -> {
                        try {
                            return Files.size(p);
                        } catch (IOException e) {
                            return 0;
                        }
                    })
                    .sum();
        } catch (IOException | UncheckedIOException e) {
            return 0;
        }
    }
}
