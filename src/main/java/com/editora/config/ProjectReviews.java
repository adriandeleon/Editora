package com.editora.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.config.migration.ConfigSchema;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * The review threads kept in repositories' own {@code .editora/reviews.json} ({@link ProjectReviewFile}), for the
 * whole app: one copy in memory per repository that every window reads and changes, so a thread added in one window
 * is not written away by another's older copy. Also tells every window when a repository's threads changed, in
 * either store.
 *
 * <p>Each write goes through the config writer and {@link StoreSync}, as {@code reviews.json} does: it lands before
 * the app quits, a failed one is retried and reported, and a file someone else changed since it was read (a
 * {@code git pull}, a branch switch, another Editora) is merged with, thread by thread and comment by comment, not
 * written over. A file that cannot be read (a merge left conflict markers in it) or that a newer Editora wrote is
 * never written: the threads changed meanwhile stay in memory, and {@link Listener#problem} says why they are not
 * saved, until a later read finds the file readable again and they are merged into it.
 *
 * <p>The memory is used on the FX thread; {@link #read} blocks and is called off it.
 */
public final class ProjectReviews {

    private static final Logger LOG = Logger.getLogger(ProjectReviews.class.getName());

    /** A window that shows review threads. */
    public interface Listener {
        /** {@code repoKey}'s threads changed somewhere else (another window, a merge with the file on disk). */
        void reviewsChanged(String repoKey);

        /** {@code repoKey}'s project file cannot be written: {@code problem} says why. */
        default void problem(String repoKey, Path file, String problem) {}
    }

    private static final class Repo {
        Path root;
        List<ReviewThread> threads;
        /** The threads as the file last held them (read, or written): what a later merge starts from. */
        List<ReviewThread> onDisk;
        /** The bytes of the first read, the baseline {@link StoreSync} is given before the first write. */
        byte @Nullable [] firstRaw;
        /** Bumped by every change made here; a read started before one is not adopted. */
        long version;
        /** The latest {@link #version} whose write has landed: a read is adopted only once every change has. */
        long written;
        /** Why the file must not be written now, or null. */
        @Nullable
        String problem;

        Repo(Path root, List<ReviewThread> threads, byte @Nullable [] raw, @Nullable String problem) {
            this.root = root;
            this.threads = threads;
            this.onDisk = threads;
            this.firstRaw = raw;
            this.problem = problem;
        }
    }

    private final SharedConfig shared;
    private final Map<String, Repo> repos = new HashMap<>();
    private final Set<Listener> listeners = Collections.newSetFromMap(new WeakHashMap<>());
    private volatile Executor fx;

    ProjectReviews(SharedConfig shared, Executor fx) {
        this.shared = shared;
        this.fx = fx;
    }

    /** Tells {@code listener} about changes; held weakly, so a closed window's listener goes with it. */
    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    /** Whether {@code repoKey}'s file has been read. */
    public boolean isLoaded(String repoKey) {
        return repos.containsKey(repoKey);
    }

    /** {@code repoKey}'s threads (none before its file is read). */
    public List<ReviewThread> threads(String repoKey) {
        Repo r = repos.get(repoKey);
        return r == null ? List.of() : r.threads;
    }

    /** The repositories whose files have been read. */
    public Set<String> repoKeys() {
        return Set.copyOf(repos.keySet());
    }

    /** What a read started now must be stamped with, for {@link #loaded}. */
    public long version(String repoKey) {
        Repo r = repos.get(repoKey);
        return r == null ? -1 : r.version;
    }

    /** Why {@code repoKey}'s file is not written now, or null. */
    public @Nullable String problem(String repoKey) {
        Repo r = repos.get(repoKey);
        return r == null ? null : r.problem;
    }

    /**
     * {@code root}'s file as it is now, once the writes already queued have landed (so it holds them). Blocking:
     * off the FX thread. Stamp it with {@link #version} taken before the call.
     */
    public ProjectReviewFile.Read read(Path root) {
        shared.settleUnlessFx(); // never waits on the FX thread (a test runs this there)
        return ProjectReviewFile.readChecked(root);
    }

    /**
     * {@code read}, a read of {@code root}'s file started at {@code version}: the first read is kept, a later one
     * replaces the threads when nothing was changed here since it started (another writer's changes show), and a
     * readable file after an unreadable one gets what was changed here meanwhile merged into it.
     */
    public void loaded(String repoKey, Path root, ProjectReviewFile.Read read, long version) {
        Repo r = repos.get(repoKey);
        if (r == null) {
            repos.put(repoKey, new Repo(root, read.threads(), read.raw(), read.problem()));
            if (read.problem() != null) {
                tellProblem(repoKey, root, read.problem());
            }
            return;
        }
        if (read.problem() != null) {
            if (r.problem == null) {
                r.problem = read.problem();
                tellProblem(repoKey, root, read.problem());
            }
            return;
        }
        if (r.problem != null) {
            // Readable again (the conflict was resolved): what was changed here meanwhile goes into it.
            r.problem = null;
            List<ReviewThread> merged = merge(r.onDisk, r.threads, read.threads());
            r.onDisk = read.threads();
            r.firstRaw = read.raw();
            r.version++;
            r.threads = merged;
            if (!merged.equals(read.threads())) {
                queueWrite(repoKey, r);
            }
            fire(repoKey, null);
            return;
        }
        if (version != r.version || r.written != r.version || read.threads().equals(r.threads)) {
            // Changed here since the read started, or a change is not on disk yet: the next write merges with the
            // file instead of this read undoing it.
            return;
        }
        r.threads = read.threads();
        r.onDisk = read.threads();
        r.firstRaw = read.raw();
        fire(repoKey, null);
    }

    /**
     * Replaces {@code repoKey}'s threads (its root is {@code root}) and queues the write; {@code origin}, the
     * listener that made the change, is not told about it.
     */
    public void set(String repoKey, Path root, List<ReviewThread> threads, @Nullable Listener origin) {
        Repo r = repos.computeIfAbsent(repoKey, k -> new Repo(root, List.of(), null, null));
        r.threads = List.copyOf(threads);
        r.version++;
        if (r.problem != null) {
            tellProblem(repoKey, r.root, r.problem); // kept in memory; saved once the file can be read
        } else {
            queueWrite(repoKey, r);
        }
        fire(repoKey, origin);
    }

    /** Tells every listener but {@code origin} that {@code repoKey}'s threads changed (in either store). */
    public void fire(String repoKey, @Nullable Listener origin) {
        for (Listener l : List.copyOf(listeners)) {
            if (l != origin) {
                l.reviewsChanged(repoKey);
            }
        }
    }

    private void tellProblem(String repoKey, Path root, String problem) {
        Path file = ProjectReviewFile.file(root);
        for (Listener l : List.copyOf(listeners)) {
            l.problem(repoKey, file, problem);
        }
    }

    /**
     * Queues the write of {@code r}'s threads as they are now. On the writer thread the file is looked at first: one
     * that cannot be read is left alone (and said so), one changed since is merged with, and the merge, when it
     * differs from what was written here, becomes the threads in memory unless they were changed again meanwhile.
     */
    private void queueWrite(String repoKey, Repo r) {
        Path root = r.root;
        Path file = ProjectReviewFile.file(root);
        List<ReviewThread> mine = r.threads;
        List<ReviewThread> baseline = r.onDisk;
        byte[] firstRaw = r.firstRaw;
        long version = r.version;
        shared.enqueueProjectReviews(file, () -> {
            ProjectReviewFile.Read now = ProjectReviewFile.readChecked(root);
            if (now.problem() != null) {
                String why = now.problem();
                fx.execute(() -> {
                    Repo at = repos.get(repoKey);
                    if (at != null && at.problem == null) {
                        at.problem = why;
                        tellProblem(repoKey, root, why);
                    }
                });
                return ConfigWriter.UNCHANGED; // never over a file that holds what this build cannot read
            }
            if (!shared.knowsStore(file)) {
                // The first write since the file was read: what it held then is the common ancestor.
                shared.storeBaseline(file, bytes(baseline), firstRaw == null ? null : firstRaw.clone());
            }
            JsonNode[] merged = new JsonNode[1];
            Set<PosixFilePermission> perms = permissionsOf(file);
            boolean wrote = shared.writeReviewsStore(file, bytes(mine), m -> merged[0] = m);
            if (wrote && perms != null) {
                // The atomic write's temp file is owner-only: a file meant to be shared keeps what it had (a new one
                // gets the usual rw-r--r--), not 0600.
                Files.setPosixFilePermissions(file, perms);
            }
            List<ReviewThread> written = mine;
            if (merged[0] != null) {
                written = ProjectReviewFile.threadsOf(merged[0]);
            }
            if (wrote && written.isEmpty()) {
                // Nothing left: no file to commit. A thread added elsewhere in the meantime was merged in above.
                Files.deleteIfExists(file);
                shared.forgetStore(file);
            }
            List<ReviewThread> settled = written;
            fx.execute(() -> {
                Repo at = repos.get(repoKey);
                if (at == null) {
                    return;
                }
                at.onDisk = settled;
                at.written = Math.max(at.written, version);
                if (at.version == version && !settled.equals(at.threads)) {
                    at.threads = settled; // another writer's threads, merged in
                    fire(repoKey, null);
                }
            });
            return wrote ? null : ConfigWriter.UNCHANGED;
        });
    }

    /** {@code file}'s POSIX permissions, rw-r--r-- when it is new; null where there are none (Windows). */
    static @Nullable Set<PosixFilePermission> permissionsOf(Path file) {
        if (!file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            return null;
        }
        try {
            return Files.exists(file)
                    ? Files.getPosixFilePermissions(file)
                    : PosixFilePermissions.fromString("rw-r--r--");
        } catch (IOException | UnsupportedOperationException e) {
            return null;
        }
    }

    /** {@code mine} (changed from {@code base}) with what changed from {@code base} to {@code theirs} kept. */
    static List<ReviewThread> merge(List<ReviewThread> base, List<ReviewThread> mine, List<ReviewThread> theirs) {
        ObjectMapper json = ProjectReviewFile.json();
        JsonNode merged = StoreMerge.merge(
                json.valueToTree(ProjectReviewFile.storeOf(base)),
                json.valueToTree(ProjectReviewFile.storeOf(mine)),
                json.valueToTree(ProjectReviewFile.storeOf(theirs)),
                StoreMerge.keysFor(ConfigSchema.REVIEWS));
        try {
            return merged == null ? List.of() : ProjectReviewFile.threadsOf(merged);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not merge review threads", e);
            return mine;
        }
    }

    private static byte[] bytes(List<ReviewThread> threads) {
        try {
            return ProjectReviewFile.json().writeValueAsBytes(ProjectReviewFile.storeOf(threads));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** TEST SEAM — where results worked out on the writer thread come back to. */
    void setFxForTest(Executor executor) {
        this.fx = executor;
    }
}
