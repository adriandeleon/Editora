package com.editora.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.io.AtomicFileWrite;
import com.editora.perf.BlockingSites;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * Performs config-file writes off the JavaFX thread. Callers hand it immutable bytes or an immutable
 * snapshot supplier; one daemon thread performs deferred serialization and disk I/O.
 *
 * <p>Writes to the same file coalesce — the latest bytes win — and a single writer thread keeps them
 * ordered, so an async (non-blocking) write can never land after and clobber a later durable one.
 * {@link #enqueue} is the non-blocking, coalesced path (a frequent in-session save); {@link #flush} blocks
 * until everything queued has been written (a durable save, an export, or app exit). Every write is a
 * temp-file-plus-atomic-move, so a crash mid-write never leaves a half-written config file.
 */
public final class ConfigWriter {

    /**
     * Produces the bytes to write, on the writer thread. May return {@code null}: there is nothing for this
     * writer to do — the snapshot is already what the file holds, or the supplier wrote it itself (a store
     * that merges with what is on disk, see {@link StoreSync}). That counts as written. {@link #UNCHANGED}
     * says the same and, in addition, that nothing touched the disk.
     */
    @FunctionalInterface
    interface BytesSupplier {
        byte @Nullable [] get() throws IOException;
    }

    /** Where a store hands the snapshot it wants persisted: the shared queue, or {@link #DIRECT}. */
    interface Sink {
        void write(Path file, BytesSupplier bytes);

        /**
         * Told once, after the store was read from {@code file}, what that store serializes to — the baseline
         * a later {@link #write} is compared with, so a store nobody changed is not written back over a file
         * another process has changed since. Ignored by default.
         */
        default void loaded(Path file, BytesSupplier bytes) {}

        /** Deletes {@code file}, dropping a write of it still queued. By default on the calling thread. */
        default void delete(Path file) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                Logger.getLogger(ConfigWriter.class.getName()).log(Level.WARNING, "Failed to delete " + file, e);
            }
        }
    }

    /** A {@link BytesSupplier} result: the file already holds this snapshot, so no write was attempted. */
    static final byte[] UNCHANGED = new byte[0];

    /**
     * Writes on the calling thread. For a store used on its own (a test, a tool) with no shared writer to
     * queue on; inside the app every store goes through {@link #enqueue} so the FX thread never does the I/O.
     */
    static final Sink DIRECT = (file, bytes) -> {
        try {
            byte[] snapshot = bytes.get();
            if (snapshot != null && snapshot != UNCHANGED) {
                writeAtomicOrThrow(file, snapshot);
            }
        } catch (IOException e) {
            Logger.getLogger(ConfigWriter.class.getName()).log(Level.SEVERE, "Failed to write config file " + file, e);
        }
    };

    enum WriteOutcome {
        WRITTEN,
        SUPERSEDED,
        FAILED
    }

    private record PendingWrite(BytesSupplier bytes, Consumer<WriteOutcome> completion) {
        /** The same snapshot for a later attempt; its owner was already told the first one failed. */
        PendingWrite retry() {
            return new PendingWrite(bytes, ignored -> {});
        }
    }

    private static final Logger LOG = Logger.getLogger(ConfigWriter.class.getName());

    private static final AtomicFileWrite.FileOperations FILES = AtomicFileWrite.systemFileOperations();

    /** Config files can hold credentials + private content, so they are owner-only (0600). */
    private static final Set<PosixFilePermission> OWNER_ONLY = PosixFilePermissions.fromString("rw-------");

    private final ExecutorService io;
    /** Serializes the executor drain with the post-shutdown synchronous fallback. */
    private final Object writerLock = new Object();

    /** A write was refused outright (the writer had shut down) since the last {@link #flush}. */
    private final AtomicBoolean failureSinceFlush = new AtomicBoolean();

    /**
     * The latest snapshot of each file whose write failed, kept so it is written again rather than dropped:
     * a store is only queued when it changes, so a write lost to a full disk or a briefly read-only folder
     * used to stay lost — the change lived in memory until quit and was gone after it. Retried by the next
     * drain that writes anything successfully, and by {@link #flush}. Guarded by {@link #lock}.
     */
    private final Map<Path, PendingWrite> failed = new LinkedHashMap<>();

    public ConfigWriter() {
        this.io = Executors.newSingleThreadExecutor(writerThreads(writerThread));
    }

    /**
     * The production writer's thread factory, which must not hold the writer. The executor's live thread holds its
     * pool and the pool its factory; a factory that captured the writer (to note its thread) made the thread hold
     * the writer, and through its write-error handler the WindowManager and its windows, for as long as the thread
     * lived: forever, for a SharedConfig nobody shut down, since the JDK stops a single-thread executor's thread only
     * once the executor itself is unreachable. It notes the thread in {@code made} instead.
     */
    private static ThreadFactory writerThreads(AtomicReference<@Nullable Thread> made) {
        return r -> {
            Thread t = new Thread(r, "config-writer");
            t.setDaemon(true);
            made.set(t);
            return t;
        };
    }

    /** The thread the production executor runs on, once it exists; unset for an injected executor. */
    private final AtomicReference<@Nullable Thread> writerThread = new AtomicReference<>();

    /** Whether the calling thread is this writer's own thread (a wait for itself there would never end). */
    boolean onWriterThread() {
        return Thread.currentThread() == writerThread.get();
    }

    /**
     * Set once the app is quitting ({@link #shutdown}, or {@link #quitting()} from the quit path): from then on
     * the FX thread may wait for the writer (PERF-01, Pauta 6.2.0: the last save at quit). Before that, a wait
     * on the FX thread is a bug, and {@link #flush} says so.
     */
    private volatile boolean quitting;

    /** The app is quitting: the FX thread may now make the last save and wait for it. */
    public void quitting() {
        quitting = true;
    }

    /**
     * Runs {@code task} on the writer thread after everything queued before it (writes and tasks alike), in the
     * order tasks are handed over. For work that belongs with the writes but is not a write of its own: a
     * comparison made against the settings last written, a read that must see the writes queued before it. Once
     * the writer has shut down the task runs on the calling thread, as the only writer left (on a thread of its
     * own when that is the FX thread).
     */
    public void run(Runnable task) {
        Runnable guarded = () -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Config writer task failed", e);
            }
        };
        try {
            io.execute(() -> {
                synchronized (writerLock) {
                    guarded.run();
                }
            });
        } catch (RejectedExecutionException shutDown) {
            // The writer is gone (the app quit): run it as the only writer left, never on the FX thread.
            Runnable late = () -> {
                synchronized (writerLock) {
                    guarded.run();
                }
            };
            if (Platform.isFxApplicationThread()) {
                Thread.ofVirtual().name("config-writer-late").start(late);
            } else {
                late.run();
            }
        }
    }

    /**
     * Test seam: supply the executor that runs the drains. Production uses the no-arg constructor's single
     * daemon thread. A test can inject a controllable executor to make the {@code enqueue}→{@code cancel}
     * ordering deterministic — otherwise the real writer thread may drain a queued write <em>before</em> a
     * following {@code cancel} runs (a race that flaked {@code ConfigDurabilityTest} on loaded CI runners).
     */
    ConfigWriter(ExecutorService io) {
        this.io = io;
    }

    /**
     * Sets the write-failure handler (see {@link #onWriteError}) and hands it the failures that happened
     * before it was installed; {@code null} removes it.
     */
    public void setOnWriteError(BiConsumer<Path, IOException> handler) {
        Map<Path, IOException> earlier;
        synchronized (unreported) {
            this.onWriteError = handler;
            earlier = new LinkedHashMap<>(unreported);
            if (handler != null) {
                unreported.clear();
            }
        }
        if (handler != null) {
            earlier.forEach((file, failure) -> notifyWriteError(handler, file, failure));
        }
    }

    /**
     * Hands a failed write to the handler — or, while none is installed, keeps it for the one that will be.
     * The config is loaded (and a store may be written) before any window exists to install a handler, so a
     * read-only config folder at startup used to be logged and never shown.
     */
    private void surfaceWriteError(Path file, IOException failure) {
        BiConsumer<Path, IOException> handler;
        synchronized (unreported) {
            handler = onWriteError;
            if (handler == null) {
                if (unreported.size() < MAX_UNREPORTED || unreported.containsKey(file)) {
                    unreported.put(file, failure);
                }
                return;
            }
        }
        notifyWriteError(handler, file, failure);
    }

    private static void notifyWriteError(BiConsumer<Path, IOException> handler, Path file, IOException failure) {
        try {
            handler.accept(file, failure);
        } catch (RuntimeException handlerFailure) {
            LOG.log(Level.WARNING, "Config write failure handler failed", handlerFailure);
        }
    }

    private final Object lock = new Object();
    private final Map<Path, PendingWrite> pending = new LinkedHashMap<>();

    /**
     * Notified (on the writer thread) when an atomic config-file write fails. Lets a durable save on quit /
     * Settings-apply <em>surface</em> the failure instead of it being silently swallowed — a full disk or a
     * read-only {@code ~/.editora} otherwise loses the setting/session with no sign (#418). The handler must
     * marshal to the FX thread itself. {@code null} until one is installed: failures are then kept in
     * {@link #unreported} and replayed to the first handler.
     */
    private volatile java.util.function.@Nullable BiConsumer<Path, IOException> onWriteError;

    /** How many distinct files' failures are kept while no handler is installed. */
    private static final int MAX_UNREPORTED = 16;
    /** Failed writes (latest per file) nobody could be told about yet; guarded by itself. */
    private final Map<Path, IOException> unreported = new LinkedHashMap<>();

    /** Files whose write is revoked: dropped from {@code pending} AND suppressed if a drain already claimed
     *  the bytes but hasn't written them yet. Cleared for a file by a fresh {@link #enqueue}. */
    private final Set<Path> cancelled = new HashSet<>();

    /** Test seam: run right after {@link #drain} claims a batch (pending cleared), before it writes — lets a
     *  test slip a {@link #cancel} in between to exercise the "claimed but not yet written" race (#491). */
    volatile @Nullable Runnable afterBatchClaimedForTest;

    /**
     * Drops any queued bytes for {@code file} and suppresses a write a drain has <b>already claimed</b> but
     * not yet performed. Used when the file is being <b>deleted</b> — a coalesced write still in the queue (or
     * mid-drain) would otherwise land afterwards and re-create it. {@code drain} clears {@code pending} under
     * the lock and writes outside it, so removing from {@code pending} alone couldn't stop a claimed write;
     * the {@code cancelled} set, re-checked per file just before each write, closes that race (#491).
     */
    public void cancel(Path file) {
        PendingWrite removed;
        synchronized (lock) {
            removed = pending.remove(file);
            failed.remove(file); // the file is going away: nothing of it is left to retry
            cancelled.add(file);
        }
        complete(removed, WriteOutcome.SUPERSEDED);
    }

    /** Queues {@code bytes} to be written to {@code file} off-thread; a newer write to the same file wins. */
    public void enqueue(Path file, byte[] bytes) {
        enqueue(file, () -> bytes);
    }

    /** Queues off-thread serialization plus writing of an immutable snapshot. */
    void enqueue(Path file, BytesSupplier bytes) {
        enqueue(file, bytes, ignored -> {});
    }

    /** Queues an immutable snapshot and reports whether this exact snapshot became durable. */
    void enqueue(Path file, BytesSupplier bytes, Consumer<WriteOutcome> completion) {
        PendingWrite requested = new PendingWrite(bytes, completion);
        PendingWrite superseded;
        synchronized (lock) {
            superseded = pending.put(file, requested);
            cancelled.remove(file); // a fresh, legitimate write un-cancels the file
        }
        complete(superseded, WriteOutcome.SUPERSEDED);
        try {
            io.execute(this::drain);
        } catch (RejectedExecutionException shuttingDown) {
            PendingWrite rejected = null;
            synchronized (lock) {
                if (pending.get(file) == requested) {
                    rejected = pending.remove(file);
                }
            }
            if (rejected != null) {
                failureSinceFlush.set(true);
                complete(rejected, WriteOutcome.FAILED);
            }
        }
    }

    /**
     * Blocks until every queued write has been performed (a durable save, an export, or app exit). Not for the
     * FX thread, except while the app quits (PERF-01, Pauta 6.2.0); a wait there at any other time is logged as
     * the bug it is, and fails an assertion in a test. Called on the writer thread itself it does not wait (it
     * could not end): what it would wait for runs after the task in progress.
     */
    public boolean flush() {
        if (onWriterThread()) {
            return true;
        }
        if (!quitting && Platform.isFxApplicationThread()) {
            IllegalStateException where = new IllegalStateException("waited for the config writer on the FX thread");
            LOG.log(Level.SEVERE, "A config write was waited for on the FX thread outside the quit", where);
            assert false : where.getMessage();
        }
        try {
            // Wait for all queued drains, then give every write that failed earlier one more attempt: this is
            // the durable path (quit, export), and the disk may have recovered since.
            io.submit(this::retryFailed).get(flushTimeoutMillis, TimeUnit.MILLISECONDS);
            return settled();
        } catch (RejectedExecutionException shuttingDown) {
            try {
                if (!io.awaitTermination(flushTimeoutMillis, TimeUnit.MILLISECONDS)) {
                    return false;
                }
                synchronized (writerLock) {
                    retryFailed(); // the executor is gone: this thread is now the only writer
                }
                synchronized (lock) {
                    return pending.isEmpty() && settled();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            // The writer may still own a claimed batch. A synchronous drain here would introduce a second
            // writer and allow that older batch to land after a newer one. Leave the single owner intact.
            return false;
        }
    }

    /**
     * Waits until everything queued so far has been tried, without trying again what failed earlier (each failure
     * is reported once, by the write that met it): how a caller that is not the FX thread waits for its own save.
     * Returns whether no write is left failed. On the writer thread, or once the writer is gone, it does not wait.
     */
    boolean awaitQueued() {
        if (onWriterThread()) {
            return !hasFailedWrites();
        }
        if (!quitting && Platform.isFxApplicationThread()) {
            IllegalStateException where = new IllegalStateException("waited for the config writer on the FX thread");
            LOG.log(Level.SEVERE, "A config write was waited for on the FX thread outside the quit", where);
            assert false : where.getMessage();
        }
        try {
            io.submit(() -> {}).get(flushTimeoutMillis, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException shutDown) {
            return flush(); // the writer is gone: flush's fallback writes what is left on this thread
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
        return !hasFailedWrites();
    }

    /** True when no file's latest write is still failed and none was refused since the last flush. */
    private boolean settled() {
        boolean refused = failureSinceFlush.getAndSet(false);
        synchronized (lock) {
            return failed.isEmpty() && !refused;
        }
    }

    /** Writes again every snapshot whose last attempt failed and that nothing newer has replaced. */
    private void retryFailed() {
        synchronized (lock) {
            if (failed.isEmpty()) {
                return;
            }
            failed.forEach(pending::putIfAbsent);
            failed.clear();
        }
        drain();
    }

    /** Whether any write failed and is still waiting to be retried. */
    boolean hasFailedWrites() {
        synchronized (lock) {
            return !failed.isEmpty();
        }
    }

    /** Whether a write of {@code file} failed and is still waiting to be retried. */
    boolean hasFailedWrite(Path file) {
        synchronized (lock) {
            return failed.containsKey(file);
        }
    }

    /** Production durability wait; package-private and mutable only so timeout ordering is testable. */
    volatile long flushTimeoutMillis = TimeUnit.SECONDS.toMillis(10);

    private void drain() {
        synchronized (writerLock) {
            drainOwned();
        }
    }

    private void drainOwned() {
        Map<Path, PendingWrite> batch;
        synchronized (lock) {
            if (pending.isEmpty()) {
                return;
            }
            batch = new LinkedHashMap<>(pending);
            pending.clear();
        }
        Runnable hook = afterBatchClaimedForTest;
        if (hook != null) {
            hook.run(); // test-only: a window for a racing cancel() (#491); null in production
        }
        boolean[] wroteSomething = {false};
        batch.forEach((file, write) -> {
            synchronized (lock) {
                if (cancelled.contains(file)) {
                    complete(write, WriteOutcome.SUPERSEDED);
                    return; // cancelled after this drain claimed the bytes — don't write (#491)
                }
            }
            try {
                byte[] bytes = write.bytes().get();
                if (bytes != null && bytes != UNCHANGED) {
                    writeAtomicOrThrow(file, bytes);
                }
                synchronized (lock) {
                    failed.remove(file); // a newer snapshot of it is on disk now
                }
                if (bytes != UNCHANGED) {
                    wroteSomething[0] = true; // a skipped write says nothing about whether the disk works
                }
                complete(write, WriteOutcome.WRITTEN);
            } catch (IOException | RuntimeException e) {
                IOException failure = e instanceof IOException ioFailure
                        ? ioFailure
                        : new IOException("Failed to serialize configuration snapshot", e);
                LOG.log(Level.SEVERE, "Failed to write config file " + file, failure);
                synchronized (lock) {
                    if (!cancelled.contains(file)) {
                        failed.put(file, write.retry());
                    }
                }
                complete(write, WriteOutcome.FAILED);
                surfaceWriteError(file, failure); // surface it (#418) — no longer a silent swallow
            }
        });
        if (wroteSomething[0]) {
            // The disk takes writes again: retry what failed before this batch. What failed in this batch
            // waits for the next success, so a write that keeps failing cannot make this spin.
            boolean retry = false;
            synchronized (lock) {
                var earlier = failed.entrySet().iterator();
                while (earlier.hasNext()) {
                    Map.Entry<Path, PendingWrite> entry = earlier.next();
                    if (!batch.containsKey(entry.getKey())) {
                        pending.putIfAbsent(entry.getKey(), entry.getValue());
                        earlier.remove();
                        retry = true;
                    }
                }
            }
            if (retry) {
                drainOwned();
            }
        }
    }

    /**
     * Logs and surfaces a write that failed <em>outside</em> the queue — a store written synchronously on the
     * caller's thread — through the same handler as a queued one, so every lost config write is reported the
     * same way. Never throws.
     */
    void reportWriteError(Path file, IOException failure) {
        LOG.log(Level.SEVERE, "Failed to write config file " + file, failure);
        surfaceWriteError(file, failure);
    }

    private static void complete(@Nullable PendingWrite write, WriteOutcome outcome) {
        if (write == null) {
            return;
        }
        try {
            write.completion().accept(outcome);
        } catch (RuntimeException completionFailure) {
            LOG.log(Level.WARNING, "Config write completion handler failed", completionFailure);
        }
    }

    /** Writes {@code bytes} to {@code file} via a temp file + atomic move (a crash never leaves a partial file). */
    static void writeAtomic(Path file, byte[] bytes) {
        try {
            writeAtomicOrThrow(file, bytes);
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "Failed to write config file " + file, e);
        }
    }

    /**
     * Serializes {@code value} with {@code mapper} and writes it to {@code file} atomically — <b>use this
     * instead of {@code mapper.writeValue(file.toFile(), value)}</b> for any config store.
     *
     * <p>Jackson's {@code writeValue(File, …)} <b>truncates the target first</b> and streams into it. A crash,
     * a full disk, or an I/O error partway through therefore leaves a <em>torn</em> file — and the read path
     * ({@code ConfigMigrations.readVersioned}) treats an unparseable file as "absent" and loads an
     * <em>empty</em> store, which the next save then writes back over the remains. One bad write and every
     * bookmark, note, breakpoint, or the whole project index is gone, with nothing to recover from.
     *
     * <p>Temp-file-plus-atomic-move means the target is only ever replaced by a complete file.
     */
    public static void writeAtomic(Path file, ObjectMapper mapper, Object value) throws IOException {
        writeAtomicOrThrow(file, mapper.writeValueAsBytes(value));
    }

    private static void writeAtomicOrThrow(Path file, byte[] bytes) throws IOException {
        writeAtomicOrThrow(file, bytes, FILES);
    }

    /** As {@link #writeAtomic(Path, byte[])}, but a failure is the caller's to report. */
    static void writeAtomicChecked(Path file, byte[] bytes) throws IOException {
        writeAtomicOrThrow(file, bytes, FILES);
    }

    /** Atomic config replacement with an injectable filesystem boundary. */
    static void writeAtomic(Path file, byte[] bytes, AtomicFileWrite.FileOperations files) throws IOException {
        writeAtomicOrThrow(file, bytes, files);
    }

    private static void writeAtomicOrThrow(Path file, byte[] bytes, AtomicFileWrite.FileOperations files)
            throws IOException {
        BlockingSites.enter("config write " + file.getFileName());
        Path parent = file.getParent();
        if (parent != null) {
            files.createDirectories(parent);
        }
        // Remove the fixed-name temporary file used by older Editora versions. New writes use a unique
        // owner-only file below, so independent atomic writers cannot truncate or move each other's temp.
        files.deleteIfExists(file.resolveSibling(file.getFileName() + ".tmp"));
        // A config file kept as a symlink into a dotfiles repository (stow, chezmoi) is written through the
        // link: a rename onto the link would replace the link itself and silently detach the repository copy.
        // The temp file is staged beside the real file so the move stays on one filesystem (atomic).
        file = resolveLink(file);
        Path tmp = createOwnerOnlyTemp(file, files);
        boolean replaced = false;
        try {
            files.write(tmp, bytes);
            // Durable before it is visible. A rename is only atomic against a process crash: after a power
            // cut, a filesystem that does not order data before the rename (XFS, ext4 with delayed allocation
            // tuned off, NTFS, most network mounts) brings the new name back with no content — a zero-length
            // settings.json, notes.json or projects.json. The document save path already does this.
            files.force(tmp);
            try {
                files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            replaced = true;
        } finally {
            if (!replaced) {
                files.deleteIfExists(tmp);
            }
        }
    }

    /** The real file behind a symlinked {@code file}; a broken link or a failed lookup yields the path as given. */
    private static Path resolveLink(Path file) {
        try {
            return Files.isSymbolicLink(file) ? file.toRealPath() : file;
        } catch (IOException brokenLink) {
            return file;
        }
    }

    private static Path createOwnerOnlyTemp(Path file, AtomicFileWrite.FileOperations files) throws IOException {
        Path parent = file.getParent();
        String prefix = "." + file.getFileName() + "-";
        if (parent != null
                && parent.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            try {
                return files.createTempFile(parent, prefix, ".tmp", PosixFilePermissions.asFileAttribute(OWNER_ONLY));
            } catch (UnsupportedOperationException ignored) {
                // No POSIX attributes after all — create with the filesystem's default mode.
            }
        }
        return parent == null ? files.createTempFile(prefix, ".tmp") : files.createTempFile(parent, prefix, ".tmp");
    }

    /**
     * (Re)creates {@code file} empty and readable only by its owner, ready to be written by any API whose
     * default options are CREATE+TRUNCATE_EXISTING ({@link Files#write}, {@link Files#newOutputStream}) —
     * those keep the mode of the file they find.
     *
     * <p><b>Use this for anything derived from the config dir.</b> Config data is not public:
     * {@code settings.json} holds the AI provider's <em>API key</em> — a billable credential — and
     * {@code notes.json} holds the user's private notes. The default umask leaves a new file world-readable
     * (0644) in a directory that is itself world-traversable (0755), so any other account on the machine can
     * simply read the key out. That applies just as much to a <em>copy</em>: the config export writes a zip of
     * the whole directory into the user's home, so it must be owner-only too — locking down the original and
     * not the export protects nothing.
     *
     * <p>The mode is applied as a <em>creation</em> attribute rather than set afterwards, so the file is never
     * briefly readable by anyone else, and it costs no extra syscall. A no-op on filesystems without POSIX
     * permissions (Windows).
     */
    public static void createOwnerOnly(Path file) throws IOException {
        Files.deleteIfExists(file); // a leftover file would keep its old, laxer mode
        if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            try {
                Files.createFile(file, PosixFilePermissions.asFileAttribute(OWNER_ONLY));
            } catch (UnsupportedOperationException ignored) {
                // No POSIX attributes after all — fall through and write with the default mode.
            }
        }
    }

    /**
     * Flushes pending writes and stops accepting executor work. Returns whether the bounded durability
     * barrier completed; on timeout the existing single writer is allowed to finish rather than being
     * interrupted or raced by a caller-thread drain.
     */
    public boolean shutdown() {
        quitting = true;
        io.shutdown();
        return flush();
    }
}
