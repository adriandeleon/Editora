package com.editora.project;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.git.GitService;
import org.jspecify.annotations.Nullable;

/**
 * One per app: hands out ref-counted {@link Lease}s on the {@link ProjectServices} of a folder. The key is the
 * canonical folder ({@link #key}), so a symlinked path and its target share one set, and a worktree inside a project
 * is a folder of its own with its own set (decision 2 of {@code docs/ade-m2-project-services.md}).
 *
 * <p>When the last lease on a set is closed, the set stays for {@link #IDLE_CLOSE} and is then closed, unless it is
 * acquired again first (decision 7: a constant, not a setting). Language servers evict themselves sooner, after
 * three minutes with no document open, while leases are still held.
 *
 * <p>Thread-safe: an IDE window acquires on the FX thread, an agent session from its worker.
 */
public final class ProjectServicesRegistry {

    private static final Logger LOG = Logger.getLogger(ProjectServicesRegistry.class.getName());

    /** How long a set outlives its last lease (decision 7). */
    public static final Duration IDLE_CLOSE = Duration.ofMinutes(10);

    /** Runs a task later; the handle cancels it. Injectable so tests drive the idle close by hand. */
    public interface Scheduler {
        Runnable schedule(Duration delay, Runnable task);
    }

    /** A holder's claim on a folder's services. {@link #close} releases it; a second close does nothing. */
    public final class Lease implements AutoCloseable {
        private final Entry entry;
        private final String holder;
        private boolean released;

        private Lease(Entry entry, String holder) {
            this.entry = entry;
            this.holder = holder;
        }

        /**
         * The leased set.
         *
         * @throws IllegalStateException once the lease is released: the set may be closed, or kept alive by another
         *     holder, and is no longer this holder's to use
         */
        public ProjectServices services() {
            synchronized (ProjectServicesRegistry.this) {
                if (released) {
                    throw new IllegalStateException(
                            "The lease of " + holder + " on " + entry.services.root() + " was released");
                }
            }
            return entry.services;
        }

        /** Who holds it, for logs: {@code "window:<project id>"}, {@code "session:<id>"}. */
        public String holder() {
            return holder;
        }

        @Override
        public void close() {
            release(this);
        }
    }

    private static final class Entry {
        final ProjectServices services;
        final List<Lease> leases = new ArrayList<>();

        @Nullable
        Runnable pendingClose;

        /**
         * Which scheduled idle close may still run: bumped by every acquire and every schedule, so a close task that
         * was cancelled too late (already waiting for the registry's lock) finds a newer token and does nothing.
         */
        long closeToken;

        Entry(ProjectServices services) {
            this.services = services;
        }
    }

    private final Function<Path, ProjectServices> factory;
    private final Scheduler scheduler;
    private final Map<Path, Entry> sets = new HashMap<>();

    /** A registry of Git-only sets (no language servers), idle close on a daemon timer. */
    public ProjectServicesRegistry() {
        this(root -> new ProjectServices(root, GitService::new), defaultScheduler());
    }

    /** A registry that builds sets with {@code factory} and closes idle ones through {@code scheduler} (tests). */
    public ProjectServicesRegistry(Function<Path, ProjectServices> factory, Scheduler scheduler) {
        this.factory = factory;
        this.scheduler = scheduler;
    }

    /** The plain set factory, for tests that pass their own scheduler: {@code GitService} parts are real. */
    public static ProjectServices newServices(Path root) {
        return new ProjectServices(root, GitService::new);
    }

    /**
     * The registry key of {@code folder}: its real path (symlinks resolved), else, when it cannot be resolved (it
     * is gone, or unreadable), its absolute normalized path.
     */
    public static Path key(Path folder) {
        try {
            return folder.toRealPath();
        } catch (IOException | SecurityException e) {
            return folder.toAbsolutePath().normalize();
        }
    }

    /**
     * A lease on {@code folder}'s services, building the set if none is held or idle. Cancels a pending idle
     * close.
     */
    public Lease acquire(Path folder, String holder) {
        Path key = key(folder);
        synchronized (this) {
            Entry entry = sets.get(key);
            if (entry == null || entry.services.isClosed()) {
                entry = new Entry(factory.apply(key));
                sets.put(key, entry);
            }
            Runnable pending = entry.pendingClose;
            if (pending != null) {
                entry.pendingClose = null;
                pending.run();
            }
            entry.closeToken++;
            Lease lease = new Lease(entry, holder);
            entry.leases.add(lease);
            return lease;
        }
    }

    /**
     * The services of {@code folder} if someone holds a lease on them, else {@code null}. Never builds a set: an
     * outside MCP client asking about a folder is no reason to start its services (§2a of the design).
     */
    public @Nullable ProjectServices live(Path folder) {
        Path key = key(folder);
        synchronized (this) {
            Entry entry = sets.get(key);
            return entry == null || entry.leases.isEmpty() || entry.services.isClosed() ? null : entry.services;
        }
    }

    /** Every set someone holds a lease on, for routing by the deepest folder (§2a). */
    public synchronized List<ProjectServices> liveSets() {
        List<ProjectServices> out = new ArrayList<>();
        for (Entry entry : sets.values()) {
            if (!entry.leases.isEmpty() && !entry.services.isClosed()) {
                out.add(entry.services);
            }
        }
        return out;
    }

    /** How many leases {@code folder}'s set has (tests and logs); 0 when it has none or no set. */
    public synchronized int leaseCount(Path folder) {
        Entry entry = sets.get(key(folder));
        return entry == null ? 0 : entry.leases.size();
    }

    /** Closes every set now (app exit): leases still held keep a closed set. */
    public void closeAll() {
        List<ProjectServices> toClose = new ArrayList<>();
        synchronized (this) {
            for (Entry entry : sets.values()) {
                Runnable pending = entry.pendingClose;
                if (pending != null) {
                    pending.run();
                    entry.pendingClose = null;
                }
                toClose.add(entry.services);
            }
            sets.clear();
        }
        toClose.forEach(ProjectServicesRegistry::closeQuietly);
    }

    private void release(Lease lease) {
        synchronized (this) {
            if (lease.released) {
                return;
            }
            lease.released = true;
            Entry entry = lease.entry;
            entry.leases.remove(lease);
            if (!entry.leases.isEmpty() || sets.get(entry.services.root()) != entry) {
                return;
            }
            long token = ++entry.closeToken;
            entry.pendingClose = scheduler.schedule(IDLE_CLOSE, () -> idleClose(entry, token));
        }
    }

    private void idleClose(Entry entry, long token) {
        synchronized (this) {
            if (token != entry.closeToken || !entry.leases.isEmpty() || sets.get(entry.services.root()) != entry) {
                return; // acquired again (and maybe released again: a newer close is due), or already gone
            }
            entry.pendingClose = null;
            sets.remove(entry.services.root());
        }
        closeQuietly(entry.services);
    }

    private static void closeQuietly(ProjectServices services) {
        try {
            services.close();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Closing the services of " + services.root() + " failed", e);
        }
    }

    /** The app's idle-close timer: one daemon thread, started on the first idle set. */
    public static Scheduler defaultScheduler() {
        ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "project-services-idle");
            t.setDaemon(true);
            return t;
        });
        return (delay, task) -> {
            ScheduledFuture<?> f = timer.schedule(task, delay.toMillis(), TimeUnit.MILLISECONDS);
            return () -> f.cancel(false);
        };
    }
}
